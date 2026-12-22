// Automatic generation jobs in D1: create, list, read, run one stage, cancel. Owner routes only (see admin.js).
// Nothing here writes units or publishes: a finished job waits for the owner's review.
import { must, now, text, ident, uuid, parse, Problem } from '../util.js';
import { advance, pageRange, STAGES, AiError } from './pipeline.js';
import { makeChain, providerList, testProviders } from './providers.js';
import indiaBoard from '../../public/admin/india.json' with { type: 'json' };

const LEASE_S = 1800;                 // a stage may wait on several slow services
const MAX_PAGES = 1000, MAX_TEXT = 1_500_000;
const RIGHTS = ['own', 'open', 'licensed', 'reference'];

const LIST = 'id, status, stage, subject, chapter, subject_name, topic_name, title_en, title_hi, rights, source, error, created, updated';

function row(r, { full = false } = {}) {
  if (!r) return null;
  const out = { ...r, concepts: parse(r.concepts, []), report: parse(r.report, []) };
  if (full) {
    out.days = parse(r.days, []); out.log = parse(r.log, []);
    out.pageCount = parse(r.pages, []).length;
  } else { delete out.days; delete out.log; }
  delete out.pages; delete out.lease;
  return out;
}

export async function createJob(env, b) {
  const subject = ident(b.subject), chapter = ident(b.chapter);
  const ch = await env.DB.prepare('SELECT c.en topic, s.en subject FROM chapter c JOIN subject s ON s.id=c.subject WHERE c.id=? AND c.subject=?').bind(chapter, subject).first();
  must(ch, 'Choose a subject and topic from the list');
  must(RIGHTS.includes(b.rights), 'Say where the PDF is from');
  const pages = b.pdf?.pages;
  must(Array.isArray(pages) && pages.length >= 1 && pages.length <= MAX_PAGES && pages.every((p) => typeof p === 'string'), 'Add the PDF');
  const size = pages.reduce((n, p) => n + p.length, 0);
  must(size <= MAX_TEXT, 'This PDF has too much text for one pack. Choose fewer pages.', 413);
  must(pages.some((p) => p.trim().length >= 40), 'This PDF has no text that can be read');
  const pageSpec = text(b.pages ?? '', 60, { empty: true });
  must(pageRange(pageSpec, pages.length), 'Pages: write them like 12-40, 45');
  const concepts = Array.isArray(b.concepts) ? b.concepts.slice(0, 60).map((c) => text(c, 200)) : [];
  const id = 'g-' + uuid(), t = now();
  await env.DB.prepare(`INSERT INTO gen_job (id, status, stage, subject, chapter, subject_name, topic_name, title_en, title_hi, rights, source,
      concepts, page_spec, pages, created, updated) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`)
    .bind(id, 'queued', STAGES[0], subject, chapter, ch.subject, ch.topic, text(b.titleEn, 60), text(b.titleHi, 60), b.rights,
      text(b.pdf.name ?? 'PDF', 160).replace(/\.pdf$/i, ''), JSON.stringify(concepts), pageSpec, JSON.stringify(pages), t, t).run();
  return { id };
}

export async function listJobs(env) {
  return (await env.DB.prepare(`SELECT ${LIST}, report FROM gen_job ORDER BY updated DESC LIMIT 50`).all()).results.map((r) => row(r));
}

export async function getJob(env, id) {
  const r = await env.DB.prepare('SELECT * FROM gen_job WHERE id=?').bind(id).first();
  must(r, 'Not found', 404);
  return row(r, { full: true });
}

export async function cancelJob(env, id) {
  const r = await env.DB.prepare("UPDATE gen_job SET status='cancelled', lease=0, updated=? WHERE id=? AND status IN ('queued','running')").bind(now(), id).run();
  must(r.meta.changes === 1, 'Only a waiting or running job can be stopped', 409);
  return getJob(env, id);
}

const defaultDeps = (env) => ({ chain: makeChain(env), board: indiaBoard, now });

/**
 * Runs the job's next stage. Two runs of one job never overlap: the lease is taken with one conditional UPDATE.
 * When no AI service answers, the job goes back to 'queued' with the reason, so it can simply be run again later.
 */
export async function runStep(env, id, deps) {
  const t = now();
  const took = await env.DB.prepare(`UPDATE gen_job SET status='running', lease=?, updated=? WHERE id=? AND lease<? AND status IN ('queued','running') AND stage<>'done'`)
    .bind(t + LEASE_S, t, id, t).run();
  if (took.meta.changes !== 1) {
    const r = await env.DB.prepare('SELECT status FROM gen_job WHERE id=?').bind(id).first();
    must(r, 'Not found', 404);
    throw new Problem(r.status === 'running' ? 'This job is already running' : `This job is ${r.status}`, 409);
  }
  const raw = await env.DB.prepare('SELECT * FROM gen_job WHERE id=?').bind(id).first();
  const job = { ...raw, pages: parse(raw.pages, []), days: parse(raw.days, []), report: parse(raw.report, []), log: parse(raw.log, []), concepts: parse(raw.concepts, []) };
  let next, failed = null;
  try {
    next = await advance(job, deps || defaultDeps(env));
    if (next.status !== 'ready') next.status = 'queued';
  } catch (e) {
    failed = e;
    next = job;
    if (e instanceof AiError) { next.status = 'queued'; next.error = e.message; }
    else { next.status = 'failed'; next.error = `Stage ${job.stage} stopped: ${String(e?.message || e).slice(0, 300)}`; console.error(e?.stack || e); }
    for (const x of e?.tried || []) next.log.push({ at: now(), stage: job.stage, provider: x.provider, model: x.model, ok: false, kind: x.kind, note: x.note });
    next.log = next.log.slice(-200);
  }
  // Only the run that holds the lease may save, and a cancel during the stage wins.
  await env.DB.prepare(`UPDATE gen_job SET status=?, stage=?, plan=?, days=?, report=?, log=?, error=?, lease=0, updated=? WHERE id=? AND status='running'`)
    .bind(next.status, next.stage, next.plan, JSON.stringify(next.days), JSON.stringify(next.report), JSON.stringify(next.log), next.error, now(), id).run();
  const out = await getJob(env, id);
  return failed instanceof AiError ? { ...out, waiting: true } : out;
}

export const providers = (env) => providerList(env);

/**
 * One round for the background workflow: runs the next stage and says what to do next. Never throws for the
 * expected cases, so the workflow does not burn its retries on them:
 *   {status:'ready'|'cancelled'|'failed'|'gone'}  stop
 *   {waiting:true}   no AI service answered, or another run holds the job: sleep, then try again
 *   otherwise        go straight on to the next stage
 */
export async function runOnce(env, id, deps) {
  try {
    const j = await runStep(env, id, deps);
    return { status: j.status, stage: j.stage, waiting: Boolean(j.waiting) };
  } catch (e) {
    if (!(e instanceof Problem) || ![404, 409].includes(e.status)) throw e;
    const r = await env.DB.prepare('SELECT status, stage FROM gen_job WHERE id=?').bind(id).first();
    if (!r) return { status: 'gone' };
    if (r.status === 'running' || r.status === 'queued') return { status: r.status, stage: r.stage, waiting: true };
    return { status: r.status, stage: r.stage };
  }
}

/** Starts the background run. Without a workflow binding (tests, or before it is set up) the page drives the stages itself. */
export async function startJob(env, id) {
  const r = await env.DB.prepare('SELECT status FROM gen_job WHERE id=?').bind(id).first();
  must(r, 'Not found', 404);
  must(r.status === 'queued', `This job is ${r.status}`, 409);
  if (!env.GEN_WORKFLOW) return { id, background: false };
  // A new instance id each time, so a job whose earlier run gave up can be started again.
  await env.GEN_WORKFLOW.create({ id: `${id}-${now()}`, params: { id } });
  return { id, background: true };
}

/** Owner API under /admin/api/gen/. Returns a Response-ready object, or undefined when the path is not ours. */
export async function genRoute(env, method, path, readBody) {
  let m;
  if (path === '/admin/api/gen/providers' && method === 'GET') return providers(env);
  if (path === '/admin/api/gen/jobs' && method === 'GET') return listJobs(env);
  if (path === '/admin/api/gen/test' && method === 'POST') return testProviders(env);
  if (path === '/admin/api/gen/jobs' && method === 'POST') { const { id } = await createJob(env, await readBody(3_500_000)); return startJob(env, id); }
  if ((m = path.match(/^\/admin\/api\/gen\/jobs\/(g-[0-9a-f-]{36})\/start$/)) && method === 'POST') return startJob(env, m[1]);
  if ((m = path.match(/^\/admin\/api\/gen\/jobs\/(g-[0-9a-f-]{36})$/)) && method === 'GET') return getJob(env, m[1]);
  if ((m = path.match(/^\/admin\/api\/gen\/jobs\/(g-[0-9a-f-]{36})\/step$/)) && method === 'POST') return runStep(env, m[1]);
  if ((m = path.match(/^\/admin\/api\/gen\/jobs\/(g-[0-9a-f-]{36})\/cancel$/)) && method === 'POST') return cancelJob(env, m[1]);
  return undefined;
}

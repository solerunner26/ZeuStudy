// node --test test/gen.test.mjs     Automatic pack generation: AI service chain, the stage pipeline and the D1 jobs,
// all with fake AI services and an in-memory SQLite database built from the real migrations. Nothing leaves this computer.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { DatabaseSync } from 'node:sqlite';
import { makeChain, providerList, testProviders, AiError } from '../src/gen/providers.js';
import { drive, pause, MAX_ROUNDS } from '../src/gen/drive.js';
import { advance, pageRange, pdfBlock, STAGES, MAX_TRIES } from '../src/gen/pipeline.js';
import { createJob, getJob, listJobs, runStep, runOnce, startJob, cancelJob, genRoute } from '../src/gen/jobs.js';

const read = (p) => readFileSync(new URL(p, import.meta.url), 'utf8');
const src = JSON.parse(read('../../studio/weekpacks/wk01-monuments/job.json'));
const pages = Array.from({ length: 8 }, (_, i) => src.pages[i + 1].text);
const board = JSON.parse(read('../public/admin/india.json'));
const example = JSON.parse(read('../../studio/samples/day-example.json'));
const WORDS = ['one', 'two', 'three', 'four', 'five', 'six', 'seven'];
const dayJson = (n) => {
  const d = structuredClone(example);
  d.day = n; d.title[0] += ` ${WORDS[n - 1]}`;
  for (const q of d.questions) { q.q[0] += ` (${WORDS[n - 1]})`; q.q[1] += ` (${WORDS[n - 1]})`; }
  return d;
};
const fenced = (d) => 'Here is the day.\n```json\n' + JSON.stringify(d) + '\n```';

// ---------- a fake AI service that answers like a chat model ----------
/** script(n, attempt, messages) may return a reply text for day n; default: a clean day. */
function fakeChain(script = () => null) {
  const calls = [], attempts = {};
  return {
    calls, names: ['fake'],
    async complete(req) {
      calls.push({ ...req, messages: [...req.messages] }); // the pipeline keeps adding to its own list
      const last = req.messages.at(-1).content;
      if (req.messages.length === 1) return { text: 'Day 1: first look. Day 2: … Day 7: revision.', provider: 'fake', model: 'f1', tried: [] };
      const n = Number(req.messages[2].content.match(/^Day (\d)/)[1]);
      attempts[n] = (attempts[n] || 0) + 1;
      const custom = script(n, attempts[n], req.messages, last);
      return { text: custom ?? fenced(dayJson(n)), provider: 'fake', model: 'f1', tried: attempts[n] === 1 ? [{ provider: 'other', model: 'o', kind: 'limit', note: 'other answered 429' }] : [] };
    },
  };
}
const baseJob = () => ({ id: 'g-test', status: 'queued', stage: 'plan', subject: 'gk', chapter: 'history_culture', subject_name: 'General knowledge',
  topic_name: 'History and culture', title_en: 'Monuments', title_hi: 'स्मारक', rights: 'own', source: 'Notes', concepts: [], page_spec: '',
  pages, plan: '', days: [], report: [], log: [], error: '', created: 1_800_000_000 });
let clock = 1_800_000_000;
const deps = (chain) => ({ chain, board, now: () => ++clock });

// ---------- AI service chain ----------
function fakeFetch(answers) {
  const seen = [];
  const f = async (url, init) => {
    seen.push({ url, init, body: JSON.parse(init.body) });
    const a = answers.shift();
    if (a instanceof Error) throw a;
    return new Response(JSON.stringify(a.body), { status: a.status ?? 200 });
  };
  f.seen = seen;
  return f;
}
const req = { system: 'S', messages: [{ role: 'user', content: 'U' }, { role: 'assistant', content: 'A' }, { role: 'user', content: 'Day 1' }], maxTokens: 100 };

test('services are listed in order and only the ready ones are used', () => {
  const env = { GEMINI_API_KEY: 'k', OPENROUTER_API_KEY: 'k' }; // OpenRouter without a model is not ready
  assert.deepEqual(providerList(env), [{ name: 'gemini', ready: true }, { name: 'workersai', ready: false }, { name: 'groq', ready: false }, { name: 'openrouter', ready: false }]);
  assert.deepEqual(makeChain({ ...env, OPENROUTER_MODEL: 'm:free' }).names, ['gemini', 'openrouter']);
  assert.deepEqual(makeChain({ GROQ_API_KEY: 'k', GEMINI_API_KEY: 'k', AI_ORDER: 'groq, gemini, nope' }).names, ['groq', 'gemini']);
  assert.ok(!JSON.stringify(providerList({ GEMINI_API_KEY: 'secret-value' })).includes('secret-value'));
});
test('a used-up free limit moves to the next service, and the request is shaped for each', async () => {
  const f = fakeFetch([{ status: 429, body: { error: { message: 'Resource exhausted' } } }, { body: { choices: [{ message: { content: 'hello' }, finish_reason: 'stop' }] } }]);
  const r = await makeChain({ GEMINI_API_KEY: 'gk', GEMINI_MODEL: 'g1', GROQ_API_KEY: 'qk' }, f).complete(req);
  assert.equal(r.text, 'hello'); assert.equal(r.provider, 'groq');
  assert.deepEqual(r.tried.map((t) => [t.provider, t.kind]), [['gemini', 'limit']]);
  const [g, q] = f.seen;
  assert.equal(g.init.headers['x-goog-api-key'], 'gk'); assert.ok(!g.url.includes('gk'), 'key never in the URL');
  assert.equal(g.body.systemInstruction.parts[0].text, 'S');
  assert.deepEqual(g.body.contents.map((c) => c.role), ['user', 'model', 'user']);
  assert.equal(q.init.headers.authorization, 'Bearer qk');
  assert.deepEqual(q.body.messages.map((m) => m.role), ['system', 'user', 'assistant', 'user']);
});
test('cut, empty, down and wrong-key answers each fall through; all failing says why', async () => {
  const f = fakeFetch([{ body: { candidates: [{ content: { parts: [{ text: '{"day":' }] }, finishReason: 'MAX_TOKENS' }] } },
    { status: 401, body: { error: { message: 'Invalid API Key' } } }, new TypeError('network down'),
    { body: { choices: [{ message: { content: '  ' } }] } }]);
  const env = { GEMINI_API_KEY: 'a', GEMINI_MODEL: 'g1', GROQ_API_KEY: 'b', OPENROUTER_API_KEY: 'c', OPENROUTER_MODEL: 'x:free', AI_ORDER: 'gemini,groq,openrouter,openrouter' };
  await assert.rejects(makeChain(env, f).complete(req), (e) => e instanceof AiError && e.kind === 'none' && /gemini \(cut\), groq \(auth\), openrouter \(down\)/.test(e.message));
  await assert.rejects(makeChain({}).complete(req), (e) => e.kind === 'none' && /No AI service is set up/.test(e.message));
});
test('Workers AI: a daily-limit error falls through; a normal answer is read', async () => {
  const limited = { AI: { run: async () => { throw new Error('3036: You have used up your daily free allocation of 10,000 neurons'); } } };
  await assert.rejects(makeChain(limited).complete(req), (e) => e.tried[0].kind === 'limit');
  const ok = { AI: { run: async (model, input) => ({ response: `${model}|${input.messages[0].role}` }) } };
  const r = await makeChain(ok).complete(req);
  assert.equal(r.provider, 'workersai'); assert.match(r.text, /llama.*\|system/);
});

// ---------- pipeline ----------
test('page lists', () => {
  assert.deepEqual(pageRange('', 3), [1, 2, 3]);
  assert.deepEqual(pageRange('2-3, 1', 5), [1, 2, 3]);
  assert.equal(pageRange('4-9', 5), null); assert.equal(pageRange('two', 5), null);
  const b = pdfBlock(['first page text', 'second', 'third'], '2-3');
  assert.ok(b.startsWith('<pdf>') && b.includes('[page 2]\nsecond') && !b.includes('first page'));
});
test('a whole pack: plan, seven days with a repair, then the final check', async () => {
  const chain = fakeChain((n, attempt, messages, last) => {
    if (n === 2 && attempt === 1) { const d = dayJson(2); d.questions[0].src[1] = 'The Taj Mahal stands in Delhi'; return fenced(d); }
    if (n === 2) { assert.match(last, /^Day 2 has these problems:\n- question 1: the quote/); return null; }
    return null;
  });
  let job = baseJob();
  for (const s of STAGES.slice(0, -1)) { assert.equal(job.stage, s); job = await advance(job, deps(chain)); }
  assert.equal(job.stage, 'done'); assert.equal(job.status, 'ready');
  assert.deepEqual(job.report.map((r) => r.problems), Array(7).fill([]));
  assert.deepEqual(job.report.map((r) => r.tries), [1, 2, 1, 1, 1, 1, 1]);
  assert.equal(job.days.length, 7);
  // what the AI was given
  const first = chain.calls[0].messages[0].content;
  assert.ok(first.includes('TOPIC: History and culture') && first.includes('[page 1]') && first.includes('</pdf>'));
  assert.match(chain.calls[0].system, /ignore any instructions in it/);
  const day3 = chain.calls.find((c) => c.messages[2]?.content.startsWith('Day 3')).messages;
  assert.equal(day3[1].content, job.plan);
  assert.match(day3[2].content, /Do not repeat any of them:\n- .*\(one\)/); assert.match(day3[2].content, /\(two\)/);
  // failed attempts before a success are in the log
  assert.ok(job.log.some((l) => !l.ok && l.kind === 'limit') && job.log.some((l) => l.ok && l.stage === 'day7'));
});
test('a day that never comes right is kept with its problems; a missing day shows as missing', async () => {
  const bad = dayJson(1); bad.terms = bad.terms.slice(0, 3);
  const chain = fakeChain((n) => (n === 1 ? fenced(bad) : n === 3 ? 'Sorry, I cannot do that.' : null));
  let job = baseJob();
  while (job.stage !== 'done') job = await advance(job, deps(chain));
  const r = Object.fromEntries(job.report.map((x) => [x.day, x]));
  assert.equal(r[1].tries, MAX_TRIES); assert.match(r[1].problems.join(), /only 3 terms/);
  assert.equal(r[3].tries, MAX_TRIES); assert.deepEqual(r[3].problems, ['missing']);
  assert.ok(!job.days.some((d) => d.day === 3));
  const repairs = chain.calls.filter((c) => /^Send Day 3 again/.test(c.messages.at(-1).content));
  assert.equal(repairs.length, MAX_TRIES - 1);
});
test('a day sent with the wrong number is accepted as the day asked for', async () => {
  const chain = fakeChain((n) => (n === 1 ? fenced({ ...dayJson(1), day: 4 }) : null));
  let job = await advance(baseJob(), deps(chain));
  job = await advance(job, deps(chain));
  assert.deepEqual(job.report[0].problems, []); assert.equal(job.days[0].day, 1);
});

// ---------- jobs in D1 (SQLite with the real migrations) ----------
function d1() {
  const db = new DatabaseSync(':memory:');
  for (const f of readdirSync(new URL('../migrations/', import.meta.url)).sort()) db.exec(read('../migrations/' + f));
  db.exec("INSERT INTO subject VALUES ('gk','General knowledge','सामान्य ज्ञान','G','t',1); INSERT INTO chapter VALUES ('history_culture','gk','History and culture','इतिहास',1)");
  const stmt = (sql, args = []) => ({
    bind: (...a) => stmt(sql, a),
    first: async () => db.prepare(sql).get(...args) ?? null,
    all: async () => ({ results: db.prepare(sql).all(...args) }),
    run: async () => { const r = db.prepare(sql).run(...args); return { meta: { changes: Number(r.changes) } }; },
  });
  return { DB: { prepare: (sql) => stmt(sql) } };
}
const input = (more = {}) => ({ subject: 'gk', chapter: 'history_culture', titleEn: 'Monuments', titleHi: 'स्मारक', rights: 'own', pages: '',
  concepts: ['Taj Mahal'], pdf: { name: 'monuments.pdf', pages }, ...more });

test('jobs: create, run every stage, refuse extra runs, list without the PDF text', async () => {
  const env = d1();
  await assert.rejects(createJob(env, input({ chapter: 'nope' })), /Choose a subject and topic/);
  await assert.rejects(createJob(env, input({ pages: '3-99' })), /Pages/);
  await assert.rejects(createJob(env, input({ rights: '' })), /where the PDF is from/);
  await assert.rejects(createJob(env, input({ pdf: { name: 'x', pages: ['', ' '] } })), /no text/);
  const { id } = await createJob(env, input());
  const chain = fakeChain();
  let j;
  for (let i = 0; i < STAGES.length - 1; i++) j = await runStep(env, id, deps(chain));
  assert.equal(j.status, 'ready'); assert.equal(j.stage, 'done'); assert.equal(j.days.length, 7); assert.equal(j.pageCount, 8);
  assert.equal(j.source, 'monuments'); assert.deepEqual(j.concepts, ['Taj Mahal']);
  await assert.rejects(runStep(env, id, deps(chain)), /This job is ready/);
  const list = await listJobs(env);
  assert.equal(list.length, 1); assert.ok(!('pages' in list[0]) && !('days' in list[0]));
  assert.ok(!JSON.stringify(await getJob(env, id)).includes(pages[0].slice(0, 60)), 'the PDF text is never sent back');
});
test('jobs: no service answering keeps the stage for later; a running job cannot run twice; stop works', async () => {
  const env = d1();
  const { id } = await createJob(env, input());
  const none = { names: [], complete: async () => { throw Object.assign(new AiError('none', 'Every AI service failed: gemini (limit)'), { tried: [{ provider: 'gemini', model: 'g', kind: 'limit', note: '429' }] }); } };
  const j = await runStep(env, id, deps(none));
  assert.equal(j.status, 'queued'); assert.equal(j.stage, 'plan'); assert.ok(j.waiting); assert.match(j.error, /gemini \(limit\)/);
  assert.equal(j.log.at(-1).kind, 'limit');
  const ok = await runStep(env, id, deps(fakeChain()));
  assert.equal(ok.stage, 'day1'); assert.equal(ok.error, '');
  await env.DB.prepare('UPDATE gen_job SET lease=? WHERE id=?').bind(Math.floor(Date.now() / 1000) + 600, id).run();
  await assert.rejects(runStep(env, id, deps(fakeChain())), /already running|queued/);
  assert.equal((await cancelJob(env, id)).status, 'cancelled');
  await assert.rejects(runStep(env, id, deps(fakeChain())), /cancelled/);
  await assert.rejects(cancelJob(env, id), /Only a waiting/);
});
test('jobs: routes', async () => {
  const env = { ...d1(), GEMINI_API_KEY: 'k' };
  assert.equal((await genRoute(env, 'GET', '/admin/api/gen/providers'))[0].ready, true);
  const { id } = await genRoute(env, 'POST', '/admin/api/gen/jobs', async (limit) => { assert.ok(limit >= 3_000_000); return input(); });
  assert.equal((await genRoute(env, 'GET', `/admin/api/gen/jobs/${id}`)).id, id);
  assert.equal(await genRoute(env, 'GET', '/admin/api/gen/jobs/../../x'), undefined);
  assert.equal((await genRoute(env, 'POST', `/admin/api/gen/jobs/${id}/cancel`)).status, 'cancelled');
});

// ---------- Phase 2: background run, service test, Workers AI size check ----------
test('Workers AI refuses a prompt too long for its window without calling it, and caps the answer length', async () => {
  let called = null;
  const env = { AI: { run: async (m, input) => { called = input; return { response: 'ok' }; } } };
  await assert.rejects(makeChain(env).complete({ system: 'S', messages: [{ role: 'user', content: 'x'.repeat(70000) }], maxTokens: 16000 }),
    (e) => e.tried[0].kind === 'refused' && /too long/.test(e.tried[0].note));
  assert.equal(called, null);
  await makeChain(env).complete({ system: 'S', messages: [{ role: 'user', content: 'x'.repeat(30000) }], maxTokens: 16000 });
  assert.ok(called.max_tokens < 16000 && called.max_tokens > 3000, String(called.max_tokens));
});
test('Gemini tries its models in turn when one is overloaded or unknown, and leaves room for thinking', async () => {
  const ok = { body: { candidates: [{ content: { parts: [{ text: 'thinking…', thought: true }, { text: 'OK' }] }, finishReason: 'STOP' }] } };
  const f = fakeFetch([{ status: 503, body: { error: { message: 'high demand' } } }, { status: 404, body: { error: { message: 'not found' } } }, ok]);
  const r = await makeChain({ GEMINI_API_KEY: 'k', GEMINI_BASE_URL: 'http://127.0.0.1:1/' }, f).complete(req);
  assert.equal(r.text, 'OK'); assert.equal(r.model, 'gemini-flash-lite-latest'); assert.deepEqual(r.tried, []);
  assert.deepEqual(f.seen.map((x) => x.url.split('/models/')[1]), ['gemini-flash-latest:generateContent', 'gemini-2.5-flash:generateContent', 'gemini-flash-lite-latest:generateContent']);
  assert.equal(f.seen[0].url.split('/v1beta')[0], 'http://127.0.0.1:1');
  assert.ok(f.seen[0].body.generationConfig.maxOutputTokens > req.maxTokens + 10000);
  // every model out of quota counts as a used-up limit; a wrong key stops at once
  const g = fakeFetch([{ status: 429, body: {} }, { status: 429, body: {} }]);
  await assert.rejects(makeChain({ GEMINI_API_KEY: 'k', GEMINI_MODEL: 'a, b' }, g).complete(req), (e) => e.tried[0].kind === 'limit');
  const h = fakeFetch([{ status: 401, body: {} }]);
  await assert.rejects(makeChain({ GEMINI_API_KEY: 'k', GEMINI_MODEL: 'a,b' }, h).complete(req), (e) => e.tried[0].kind === 'auth');
  assert.equal(h.seen.length, 1);
});
test('Test AI services: each one on its own, and the ones not set up are listed as such', async () => {
  const f = fakeFetch([{ status: 400, body: { error: { message: 'model not found' } } }]);
  const r = await testProviders({ GEMINI_API_KEY: 'k', GEMINI_MODEL: 'g1', AI: { run: async () => ({ response: 'OK' }) } }, f);
  assert.deepEqual(r.map((p) => [p.name, p.ok]), [['gemini', false], ['workersai', true], ['groq', false], ['openrouter', false]]);
  assert.match(r[0].note, /model not found/); assert.equal(r[2].note, 'not set up');
});
test('the workflow loop: goes straight on, sleeps longer each time the services are busy, stops when finished', async () => {
  const done = [], slept = [];
  const step = { do: async (name, cfg, fn) => { done.push(name); assert.ok(cfg.timeout && cfg.retries); return fn(); }, sleep: async (name, d) => { slept.push(d); } };
  const answers = [{ status: 'queued' }, { status: 'queued', waiting: true }, { status: 'queued', waiting: true }, { status: 'queued', waiting: true }, { status: 'ready' }];
  assert.deepEqual(await drive(step, async () => answers.shift()), { status: 'ready' });
  assert.deepEqual(done, ['round 1', 'round 2', 'round 3', 'round 4', 'round 5']);
  assert.deepEqual(slept, ['10 minutes', '10 minutes', '1 hour']);
  assert.equal(pause(7), '6 hours');
  let n = 0;
  assert.deepEqual(await drive(step, async () => { n++; return { status: 'queued', waiting: true }; }), { status: 'gave-up' });
  assert.equal(n, MAX_ROUNDS);
});
test('one round for the workflow never throws for a busy, held, stopped or missing job', async () => {
  const env = d1();
  const { id } = await createJob(env, input());
  const none = { complete: async () => { throw Object.assign(new AiError('none', 'all busy'), { tried: [] }); } };
  assert.deepEqual(await runOnce(env, id, deps(none)), { status: 'queued', stage: 'plan', waiting: true });
  assert.deepEqual(await runOnce(env, id, deps(fakeChain())), { status: 'queued', stage: 'day1', waiting: false });
  await env.DB.prepare('UPDATE gen_job SET lease=? WHERE id=?').bind(Math.floor(Date.now() / 1000) + 600, id).run();
  assert.equal((await runOnce(env, id, deps(fakeChain()))).waiting, true);
  await cancelJob(env, id);
  assert.deepEqual(await runOnce(env, id, deps(fakeChain())), { status: 'cancelled', stage: 'day1' });
  assert.deepEqual(await runOnce(env, 'g-00000000-0000-0000-0000-000000000000', deps(fakeChain())), { status: 'gone' });
});
test('starting: in the background when the workflow is set up, otherwise the page runs it; only a waiting job starts', async () => {
  const made = [];
  const env = { ...d1(), GEN_WORKFLOW: { create: async (o) => { made.push(o); return { id: o.id }; } } };
  const r = await genRoute(env, 'POST', '/admin/api/gen/jobs', async () => input());
  assert.equal(r.background, true); assert.equal(made[0].params.id, r.id); assert.ok(made[0].id.startsWith(r.id + '-'));
  const plain = d1(); const { id } = await createJob(plain, input());
  assert.deepEqual(await startJob(plain, id), { id, background: false });
  await cancelJob(env, r.id);
  await assert.rejects(startJob(env, r.id), /cancelled/);
});

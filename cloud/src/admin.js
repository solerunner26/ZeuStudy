// Owner dashboard and CMS API (cookie session + CSRF), plus the content-studio API (bearer key).
import { must, now, dayKey, addDays, sha256, randomToken, inviteCode, text, int, ident, json, body, audit, parse, same,
  uuid, unb64, b64, bytes, Problem } from './util.js';
import { catalog, publish, saveUnit, checkUnit, markDirty, manifestVersion } from './content.js';
import { sendPush, pushConfigured } from './push.js';
import { saveLesson, setLessonStatus } from './lessons.js';
import { genRoute } from './gen/jobs.js';
import { sealCode, openCode } from './codes.js';

const OWNER_HOURS = 12;

// ---- owner authentication -------------------------------------------------

async function verifyPassword(stored, password) {
  // Format: pbkdf2$<iterations>$<salt b64>$<hash b64>  (created by `npm run setup`)
  const [kind, iter, salt, hash] = String(stored || '').split('$');
  if (kind !== 'pbkdf2' || !iter || !salt || !hash) return false;
  const key = await crypto.subtle.importKey('raw', bytes(password), 'PBKDF2', false, ['deriveBits']);
  const bits = await crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt: unb64(salt), iterations: Number(iter) }, key, 256);
  return same(b64(bits), hash);
}

function cookie(request, value, maxAge) {
  const secure = new URL(request.url).protocol === 'https:' ? '; Secure' : '';
  return `zs_owner=${value}; Path=/admin; HttpOnly; SameSite=Strict; Max-Age=${maxAge}${secure}`;
}

export async function ownerLogin(env, request) {
  const b = await body(request, 2000);
  const ip = request.headers.get('cf-connecting-ip') || 'local';
  const fails = await env.DB.prepare("SELECT count(*) n FROM audit WHERE actor=? AND action='owner-fail' AND at>?").bind(ip, now() - 900).first();
  must(fails.n < 6, 'Too many attempts. Wait 15 minutes.', 429);
  // The portal is on the internet: also cap wrong tries from all addresses together.
  const all = await env.DB.prepare("SELECT count(*) n FROM audit WHERE action='owner-fail' AND at>?").bind(now() - 3600).first();
  must(all.n < 30, 'Too many attempts. Wait an hour.', 429);
  must(env.ADMIN_PASSWORD_HASH, 'Owner password is not configured', 503);
  if (!(await verifyPassword(env.ADMIN_PASSWORD_HASH, text(b.password, 200)))) {
    await audit(env, ip, 'owner-fail');
    throw new Problem('Wrong PIN', 401);
  }
  const raw = randomToken(), csrf = randomToken(), t = now();
  await env.DB.prepare('INSERT INTO session VALUES (?,?,?,?,?,?)').bind(await sha256(raw), null, 'owner', csrf, t, t + OWNER_HOURS * 3600).run();
  await audit(env, 'owner', 'owner-login', ip);
  return json({ csrf }, 200, { 'set-cookie': cookie(request, raw, OWNER_HOURS * 3600) });
}

async function ownerSession(env, request, needCsrf) {
  const m = (request.headers.get('cookie') || '').match(/(?:^|;\s*)zs_owner=([A-Za-z0-9_-]+)/);
  must(m, 'Sign in', 401);
  const s = await env.DB.prepare("SELECT * FROM session WHERE hash=? AND kind='owner' AND expires>?").bind(await sha256(m[1]), now()).first();
  must(s, 'Sign in again', 401);
  if (needCsrf) must(same(request.headers.get('x-csrf') || '', s.csrf), 'Refresh the page and try again', 403);
  return s;
}

// ---- summaries --------------------------------------------------------------

function streaks(days, today) {
  const met = new Set(days.filter((d) => d.path_s + d.own_s >= 1800).map((d) => d.day));
  let current = 0;
  let d = met.has(today) ? today : addDays(today, -1);
  while (met.has(d)) { current++; d = addDays(d, -1); }
  let best = 0, run = 0, prev = null;
  for (const day of [...met].sort()) { run = prev && addDays(prev, 1) === day ? run + 1 : 1; best = Math.max(best, run); prev = day; }
  return { current, best, qualifying: met.size };
}

async function learnerSummary(env, l, today) {
  const days = (await env.DB.prepare('SELECT * FROM daily WHERE learner=? AND day>=? ORDER BY day').bind(l.id, addDays(today, -34)).all()).results;
  const td = days.find((d) => d.day === today);
  const week = [];
  for (let i = 6; i >= 0; i--) {
    const k = addDays(today, -i);
    const r = days.find((d) => d.day === k);
    week.push({ day: k, minutes: r ? Math.floor((r.path_s + r.own_s) / 60) : null });
  }
  const syncedToday = l.last_sync && dayKey(l.last_sync) === today;
  const mock = await env.DB.prepare('SELECT exam, taken, body FROM mock_result WHERE learner=? ORDER BY taken DESC LIMIT 1').bind(l.id).first();
  return {
    id: l.id, name: l.name, active: l.active === 1, enrolled: Boolean(l.enrolled), invitePending: Boolean(l.code_hash),
    exams: parse(l.exams, []), primary: l.primary_exam, lang: l.lang, lastSync: l.last_sync, appVersion: l.app_version,
    push: { on: l.push_on === 1, token: Boolean(l.push_token), quiet: [l.quiet_start, l.quiet_end] },
    today: td ? { pathMin: Math.floor(td.path_s / 60), ownMin: Math.floor(td.own_s / 60), lessons: td.lessons, practice: td.practice,
      correct: td.correct, goal: td.path_s + td.own_s >= 1800 } : null,
    status: !l.enrolled ? 'invited' : !syncedToday ? 'not-synced' : td && td.path_s + td.own_s >= 1800 ? 'goal' : td && td.path_s + td.own_s > 0 ? 'studying' : 'not-started',
    week, streak: streaks(days, today),
    lastMock: mock ? { exam: mock.exam, taken: mock.taken, ...parse(mock.body, {}) } : null,
  };
}

async function overview(env) {
  const today = dayKey();
  const learners = (await env.DB.prepare('SELECT * FROM learner ORDER BY active DESC, name').all()).results;
  const list = [];
  for (const l of learners) list.push(await learnerSummary(env, l, today));
  const reports = await env.DB.prepare("SELECT count(*) n FROM issue WHERE state='open'").first();
  const held = await env.DB.prepare("SELECT count(*) n FROM unit WHERE status='held'").first();
  return { today, learners: list, openReports: reports.n, heldUnits: held.n };
}

async function learnerDetail(env, id) {
  const l = await env.DB.prepare('SELECT * FROM learner WHERE id=?').bind(id).first();
  must(l, 'Not found', 404);
  const today = dayKey();
  const summary = await learnerSummary(env, l, today);
  const days = (await env.DB.prepare('SELECT * FROM daily WHERE learner=? ORDER BY day DESC LIMIT 35').bind(id).all()).results;
  const chapters = Object.fromEntries((await env.DB.prepare('SELECT id, en, subject FROM chapter').all()).results.map((c) => [c.id, c]));
  const topics = {};
  for (const d of days) {
    for (const [k, v] of Object.entries(parse(d.topics, {}))) {
      const t = (topics[k] ||= { id: k, name: chapters[k]?.en || k, subject: chapters[k]?.subject || '', opened: 0, finished: 0, seconds: 0, attempted: 0, correct: 0, last: d.day });
      for (const f of ['opened', 'finished', 'seconds', 'attempted', 'correct']) t[f] += v[f] || 0;
      if (d.day > t.last) t.last = d.day;
    }
  }
  const mocks = (await env.DB.prepare('SELECT * FROM mock_result WHERE learner=? ORDER BY taken DESC LIMIT 20').bind(id).all()).results
    .map((m) => ({ id: m.id, exam: m.exam, taken: m.taken, ...parse(m.body, {}) }));
  const messages = (await env.DB.prepare('SELECT * FROM message WHERE learner=? ORDER BY created DESC LIMIT 20').bind(id).all()).results;
  const units = Object.fromEntries((await env.DB.prepare('SELECT id, body FROM unit').all()).results.map((u) => [u.id, parse(u.body, {}).en?.title]));
  const sessions = (await env.DB.prepare('SELECT * FROM study_session WHERE learner=? ORDER BY started DESC LIMIT 60').bind(id).all()).results
    .map((s) => ({ ...s, title: s.unit ? units[s.unit] || s.unit : null, chapterName: s.chapter ? chapters[s.chapter]?.en || s.chapter : null }));
  return {
    sessions,
    ...summary,
    days: days.map((d) => ({ day: d.day, pathMin: Math.floor(d.path_s / 60), ownMin: Math.floor(d.own_s / 60), lessons: d.lessons,
      practice: d.practice, correct: d.correct })),
    topics: Object.values(topics).sort((a, b) => b.last.localeCompare(a.last)),
    mocks, messages, note: l.note || '',
    firstName: l.first_name || l.name, lastName: l.last_name || '', phone: l.phone || '', email: l.email || '', city: l.city || '',
    dob: l.dob || '', batch: l.batch || '', photo: l.photo ? 'data:image/jpeg;base64,' + l.photo : null,
    // Shown again until the student signs in with it; the code stops working after that.
    code: l.code_hash ? await openCode(env, l.id, l.code_enc) : null,
  };
}

// ---- learners and reminders ------------------------------------------------

const UNKIND = /(lazy|loser|shame|failed|failure|useless|behind everyone|rank|आलसी|शर्म|नालायक|फेल)/i;
const LINKS = ['today', 'learn', 'review', 'mock', 'progress'];

/** The owner's choice of exams for one student: 1 to 4 active exams, the main one among them. */
async function ownerProfile(env, b) {
  const valid = new Set((await env.DB.prepare('SELECT id FROM exam WHERE active=1').all()).results.map((r) => r.id));
  must(Array.isArray(b.exams) && b.exams.length >= 1 && b.exams.length <= 4, 'Choose 1 to 4 exams');
  const exams = [...new Set(b.exams.map((e) => text(e, 40)))];
  must(exams.every((e) => valid.has(e)), 'Unknown exam');
  const primary = text(b.primary ?? exams[0], 40);
  must(exams.includes(primary), 'The main exam must be one of the chosen exams');
  const lang = b.lang === 'en' ? 'en' : 'hi';
  const opt = (v, max) => text(v ?? '', max, { empty: true });
  // Older clients send only `name`; it becomes the first name.
  const firstName = text(b.firstName ?? b.name, 40);
  const lastName = opt(b.lastName, 40);
  const phone = opt(b.phone, 20);
  must(!phone || /^\+?[0-9][0-9 -]{6,18}$/.test(phone), 'Mobile number: digits only, with an optional + in front');
  const email = opt(b.email, 100).toLowerCase();
  must(!email || /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(email), 'Email address does not look right');
  const dob = opt(b.dob, 10);
  if (dob) {
    must(/^\d{4}-\d{2}-\d{2}$/.test(dob), 'Date of birth: YYYY-MM-DD');
    const d = new Date(dob + 'T00:00:00Z');
    must(!isNaN(d) && d.toISOString().slice(0, 10) === dob && d.getUTCFullYear() >= 1950 && d < new Date(), 'Date of birth is not a real date');
  }
  return { name: [firstName, lastName].filter(Boolean).join(' '), firstName, lastName, phone, email, city: opt(b.city, 60), dob,
    batch: opt(b.batch, 40), exams, primary, lang, note: opt(b.note, 300) };
}

const DETAIL_COLS = 'name=?, first_name=?, last_name=?, phone=?, email=?, city=?, dob=?, batch=?, exams=?, primary_exam=?, lang=?, note=?';
const detailArgs = (p) => [p.name, p.firstName, p.lastName, p.phone, p.email, p.city, p.dob, p.batch, JSON.stringify(p.exams), p.primary, p.lang, p.note];

/** A small JPEG from the portal (it resizes before upload), or null to remove the photo. */
async function setPhoto(env, id, b) {
  must(await env.DB.prepare('SELECT 1 FROM learner WHERE id=?').bind(id).first(), 'Not found', 404);
  if (b.remove === true) {
    await env.DB.prepare('UPDATE learner SET photo=NULL, photo_v=NULL WHERE id=?').bind(id).run();
  } else {
    must(typeof b.jpeg === 'string' && b.jpeg.length <= 200_000, 'Photo too large');
    let raw;
    try { raw = unb64(b.jpeg); } catch { must(false, 'Photo is not valid'); }
    must(raw.length >= 100 && raw[0] === 0xff && raw[1] === 0xd8 && raw[2] === 0xff, 'Photo must be a JPEG');
    const v = (await sha256(b.jpeg)).slice(0, 12);
    await env.DB.prepare('UPDATE learner SET photo=?, photo_v=? WHERE id=?').bind(b64(raw), v, id).run();
  }
  await audit(env, 'owner', 'photo', id);
  return { ok: true };
}

async function createLearner(env, b) {
  const p = await ownerProfile(env, b);
  const code = inviteCode();
  const id = 'l_' + randomToken(9);
  await env.DB.prepare('INSERT INTO learner (id, name, code_hash, code_enc, created) VALUES (?,?,?,?,?)')
    .bind(id, p.name, await sha256(code), await sealCode(env, id, code), now()).run();
  await env.DB.prepare(`UPDATE learner SET ${DETAIL_COLS} WHERE id=?`).bind(...detailArgs(p), id).run();
  await audit(env, 'owner', 'invite', id);
  return { id, code };
}

async function updateLearner(env, id, b) {
  const p = await ownerProfile(env, b);
  const r = await env.DB.prepare(`UPDATE learner SET ${DETAIL_COLS} WHERE id=?`).bind(...detailArgs(p), id).run();
  must(r.meta.changes === 1, 'Not found', 404);
  await audit(env, 'owner', 'profile', id);
  return { ok: true };
}

async function newCode(env, id) {
  const code = inviteCode();
  const r = await env.DB.prepare('UPDATE learner SET code_hash=?, code_enc=?, active=1 WHERE id=?')
    .bind(await sha256(code), await sealCode(env, id, code), id).run();
  must(r.meta.changes === 1, 'Not found', 404);
  // A new code signs the old phone out, so a lost phone cannot keep studying as this learner.
  await env.DB.prepare('DELETE FROM session WHERE learner=?').bind(id).run();
  await audit(env, 'owner', 'reissue-code', id);
  return { id, code };
}

async function message(env, id, b) {
  const l = await env.DB.prepare('SELECT * FROM learner WHERE id=? AND active=1').bind(id).first();
  must(l, 'Not found', 404);
  const msg = text(b.text, 160);
  must(!UNKIND.test(msg), 'Keep it encouraging: no shaming, ranks or blame.');
  const link = LINKS.includes(b.link) ? b.link : 'today';
  const sentToday = await env.DB.prepare('SELECT count(*) n FROM message WHERE learner=? AND created>? AND state!=?')
    .bind(id, now() - 86400, 'cancelled').first();
  must(sentToday.n < 3, 'Three reminders in a day is the limit for one student.');
  const mid = uuid();
  const t = now();
  let state = 'queued', channel = 'sync', note = 'Will arrive on the next background sync.';
  if (l.push_on && l.push_token) {
    const r = await sendPush(env, l.push_token, { type: 'reminder', id: mid, text: msg, link });
    if (r.sent) { state = 'pushed'; channel = 'push'; note = 'Sent as a push notification.'; }
    else if (r.stale) await env.DB.prepare('UPDATE learner SET push_token=NULL WHERE id=?').bind(id).run();
  } else if (!l.push_on) note = 'Notifications are off on this phone. It will show inside the app on next open.';
  await env.DB.prepare('INSERT INTO message VALUES (?,?,?,?,?,?,?,?)').bind(mid, id, msg, link, t, state, channel, null).run();
  await audit(env, 'owner', 'message-' + channel, id);
  return { id: mid, state, note };
}

// ---- catalog editing -------------------------------------------------------

async function upsertExam(env, b) {
  const id = ident(b.id, 40);
  const mock = b.mock || {};
  const m = { questions: int(mock.questions, 5, 200), minutes: int(mock.minutes, 1, 300), plus: Number(mock.plus), minus: Number(mock.minus) };
  must(m.plus > 0 && m.plus <= 10 && m.minus >= 0 && m.minus <= 5, 'Marks');
  const ord = Number.isInteger(b.order) ? b.order : ((await env.DB.prepare('SELECT max(ord) m FROM exam').first()).m ?? 0) + 1;
  await env.DB.prepare(`INSERT INTO exam VALUES (?,?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET en=excluded.en, hi=excluded.hi,
    detail_en=excluded.detail_en, detail_hi=excluded.detail_hi, mock=excluded.mock, ord=excluded.ord, active=excluded.active`)
    .bind(id, text(b.en, 60), text(b.hi, 60), text(b.detail_en ?? '', 120, { empty: true }), text(b.detail_hi ?? '', 120, { empty: true }),
      JSON.stringify(m), ord, b.active === false ? 0 : 1).run();
  await markDirty(env);
  return { id };
}

async function upsertSubject(env, b) {
  const id = ident(b.id, 40);
  const ord = Number.isInteger(b.order) ? b.order : ((await env.DB.prepare('SELECT max(ord) m FROM subject').first()).m ?? 0) + 1;
  await env.DB.prepare(`INSERT INTO subject VALUES (?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET en=excluded.en, hi=excluded.hi,
    glyph=excluded.glyph, tone=excluded.tone, ord=excluded.ord`)
    .bind(id, text(b.en, 60), text(b.hi, 60), text(b.glyph ?? '•', 4), ['pink', 'teal', 'amber', 'blue', 'green'].includes(b.tone) ? b.tone : 'blue', ord).run();
  await markDirty(env);
  return { id };
}

async function upsertChapter(env, b) {
  const id = ident(b.id, 60);
  const subject = ident(b.subject, 40);
  must(await env.DB.prepare('SELECT 1 FROM subject WHERE id=?').bind(subject).first(), 'Unknown subject');
  const exams = Array.isArray(b.exams) ? b.exams.map((e) => ident(e, 40)) : [];
  const ord = Number.isInteger(b.order) ? b.order : ((await env.DB.prepare('SELECT max(ord) m FROM chapter').first()).m ?? 0) + 1;
  const stmts = [env.DB.prepare(`INSERT INTO chapter VALUES (?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET subject=excluded.subject,
    en=excluded.en, hi=excluded.hi, ord=excluded.ord`).bind(id, subject, text(b.en, 80), text(b.hi, 80), ord),
    env.DB.prepare('DELETE FROM exam_chapter WHERE chapter=?').bind(id)];
  for (const e of exams) stmts.push(env.DB.prepare('INSERT INTO exam_chapter VALUES (?,?)').bind(e, id));
  await env.DB.batch(stmts);
  await markDirty(env);
  return { id };
}

async function cmsCatalog(env) {
  const cat = await catalog(env);
  const counts = (await env.DB.prepare('SELECT chapter, status, count(*) n FROM unit GROUP BY chapter, status').all()).results;
  const per = {};
  for (const c of counts) (per[c.chapter] ||= {})[c.status] = c.n;
  cat.chapters = cat.chapters.map((c) => ({ ...c, units: per[c.id] || {} }));
  const allExams = (await env.DB.prepare('SELECT * FROM exam ORDER BY ord').all()).results;
  cat.exams = allExams.map((e) => ({ ...(cat.exams.find((x) => x.id === e.id) || { id: e.id, en: e.en, hi: e.hi, detail_en: e.detail_en,
    detail_hi: e.detail_hi, mock: parse(e.mock, {}), subjects: [] }), active: e.active === 1 }));
  return cat;
}

// ---- units, reports, sources -------------------------------------------------

async function listUnits(env, url) {
  const q = url.searchParams;
  const where = [], args = [];
  for (const k of ['subject', 'chapter', 'status']) if (q.get(k)) { where.push(`${k}=?`); args.push(q.get(k)); }
  if (q.get('q')) { where.push('(id LIKE ? OR body LIKE ?)'); args.push(`%${q.get('q')}%`, `%${q.get('q')}%`); }
  const rows = (await env.DB.prepare(`SELECT id, subject, chapter, ord, version, status, body, source, page_ref, gate, updated FROM unit
    ${where.length ? 'WHERE ' + where.join(' AND ') : ''} ORDER BY subject, ord LIMIT 300`).bind(...args).all()).results;
  return rows.map((r) => {
    const b = parse(r.body, {});
    return { id: r.id, subject: r.subject, chapter: r.chapter, order: r.ord, version: r.version, status: r.status,
      title: b.en?.title, titleHi: b.hi?.title, questions: b.questions?.length ?? 0, source: r.source, pageRef: r.page_ref,
      problems: parse(r.gate, {}).problems ?? [], updated: r.updated };
  });
}

async function getUnit(env, id) {
  const r = await env.DB.prepare('SELECT * FROM unit WHERE id=?').bind(id).first();
  must(r, 'Not found', 404);
  const issues = (await env.DB.prepare('SELECT * FROM issue WHERE unit=? ORDER BY created DESC LIMIT 20').bind(id).all()).results;
  return { ...parse(r.body, {}), id: r.id, order: r.ord, version: r.version, status: r.status, source: r.source, pageRef: r.page_ref,
    problems: parse(r.gate, {}).problems ?? [], issues };
}

async function setStatus(env, id, status, actor = 'owner') {
  must(['draft', 'held', 'live', 'withdrawn'].includes(status), 'Status');
  const r = await env.DB.prepare('SELECT body, status FROM unit WHERE id=?').bind(id).first();
  must(r, 'Not found', 404);
  if (status === 'live') {
    const problems = checkUnit(parse(r.body, {}));
    must(problems.length === 0, 'Fix these first: ' + problems.join('; '));
  }
  await env.DB.prepare('UPDATE unit SET status=?, updated=? WHERE id=?').bind(status, now(), id).run();
  if (status === 'live' || r.status === 'live' || status === 'withdrawn') await markDirty(env);
  await audit(env, actor, 'status-' + status, id);
  return { id, status };
}

async function resolveReport(env, id, b) {
  const issue = await env.DB.prepare('SELECT * FROM issue WHERE id=?').bind(id).first();
  must(issue, 'Not found', 404);
  const action = b.action;
  must(['withdraw', 'fixed', 'close'].includes(action), 'Action');
  const note = text(b.note ?? '', 300, { empty: true });
  if (action === 'withdraw') await setStatus(env, issue.unit, 'withdrawn');
  await env.DB.prepare('UPDATE issue SET state=?, resolution=?, reviewed=? WHERE id=?')
    .bind(action === 'withdraw' ? 'withdrawn' : action === 'fixed' ? 'fixed' : 'closed', note, now(), id).run();
  await audit(env, 'owner', 'report-' + action, id);
  return { ok: true };
}

async function upsertSource(env, b, { owner }) {
  const id = ident(b.id, 80);
  const rights = b.rights;
  must(['own', 'licensed', 'open', 'reference'].includes(rights), 'Rights');
  const old = await env.DB.prepare('SELECT trusted FROM source WHERE id=?').bind(id).first();
  const trusted = owner ? (b.trusted ? 1 : 0) : (old?.trusted ?? 0);
  await env.DB.prepare(`INSERT INTO source VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET title=excluded.title, exam=excluded.exam,
    subject=excluded.subject, rights=excluded.rights, trusted=excluded.trusted, pages=excluded.pages, note=excluded.note`)
    .bind(id, text(b.title, 160), b.exam ? ident(b.exam, 40) : null, b.subject ? ident(b.subject, 40) : null, rights, trusted,
      Number.isInteger(b.pages) ? b.pages : null, text(b.note ?? '', 300, { empty: true }), now()).run();
  return { id, trusted: Boolean(trusted) };
}

// ---- routers ----------------------------------------------------------------

export async function ownerRoute(env, request, path, ctx) {
  const url = new URL(request.url);
  const method = request.method;
  if (path === '/admin/api/login' && method === 'POST') return ownerLogin(env, request);
  const session = await ownerSession(env, request, method !== 'GET');
  if (path === '/admin/api/me') return json({ csrf: session.csrf, push: pushConfigured(env), manifest: await manifestVersion(env),
    dirty: Boolean(await env.DB.prepare("SELECT 1 FROM setting WHERE k='dirty'").first()) });
  if (path === '/admin/api/logout') {
    await env.DB.prepare('DELETE FROM session WHERE hash=?').bind(session.hash).run();
    return json({ ok: true }, 200, { 'set-cookie': cookie(request, '', 0) });
  }
  if (path === '/admin/api/overview') return json(await overview(env));
  let m;
  if (path === '/admin/api/learners' && method === 'POST') return json(await createLearner(env, await body(request)));
  if ((m = path.match(/^\/admin\/api\/learners\/([\w-]+)$/))) return json(await learnerDetail(env, m[1]));
  if ((m = path.match(/^\/admin\/api\/learners\/([\w-]+)\/(code|revoke|restore|delete|message|rename|profile|photo)$/)) && method === 'POST') {
    const [, id, act] = m;
    if (act === 'code') return json(await newCode(env, id));
    if (act === 'profile') return json(await updateLearner(env, id, await body(request)));
    if (act === 'photo') return json(await setPhoto(env, id, await body(request, 250_000)));
    if (act === 'message') return json(await message(env, id, await body(request)));
    if (act === 'rename') {
      await env.DB.prepare('UPDATE learner SET name=? WHERE id=?').bind(text((await body(request)).name, 60), id).run();
      return json({ ok: true });
    }
    if (act === 'revoke') await env.DB.batch([env.DB.prepare('UPDATE learner SET active=0, code_hash=NULL, code_enc=NULL WHERE id=?').bind(id),
      env.DB.prepare('DELETE FROM session WHERE learner=?').bind(id)]);
    if (act === 'restore') await env.DB.prepare('UPDATE learner SET active=1 WHERE id=?').bind(id).run();
    if (act === 'delete') {
      // Study records go with the student (ON DELETE CASCADE); reports keep their text but lose the name.
      must(await env.DB.prepare('SELECT 1 FROM learner WHERE id=?').bind(id).first(), 'Not found', 404);
      await env.DB.prepare('DELETE FROM session WHERE learner=?').bind(id).run();
      await env.DB.prepare('DELETE FROM learner WHERE id=?').bind(id).run();
    }
    await audit(env, 'owner', act, id);
    return json({ ok: true });
  }
  if (path === '/admin/api/reports') {
    const state = url.searchParams.get('state') || 'open';
    return json((await env.DB.prepare(`SELECT issue.*, learner.name learner_name, unit.body unit_body FROM issue
      LEFT JOIN learner ON learner.id=issue.learner LEFT JOIN unit ON unit.id=issue.unit WHERE issue.state=? ORDER BY created DESC LIMIT 200`)
      .bind(state).all()).results.map((r) => ({ ...r, unit_title: parse(r.unit_body, {}).en?.title, unit_body: undefined })));
  }
  if ((m = path.match(/^\/admin\/api\/reports\/([\w-]+)$/)) && method === 'POST') return json(await resolveReport(env, m[1], await body(request)));
  if (path === '/admin/api/catalog') return json(await cmsCatalog(env));
  if (path === '/admin/api/exams' && method === 'POST') return json(await upsertExam(env, await body(request)));
  if (path === '/admin/api/subjects' && method === 'POST') return json(await upsertSubject(env, await body(request)));
  if (path === '/admin/api/chapters' && method === 'POST') return json(await upsertChapter(env, await body(request)));
  if ((m = path.match(/^\/admin\/api\/chapters\/([\w-]+)\/delete$/)) && method === 'POST') {
    const n = await env.DB.prepare('SELECT count(*) n FROM unit WHERE chapter=?').bind(m[1]).first();
    must(n.n === 0, 'Move or delete this chapter’s lessons first.');
    await env.DB.prepare('DELETE FROM chapter WHERE id=?').bind(m[1]).run();
    await markDirty(env);
    return json({ ok: true });
  }
  if (path === '/admin/api/units' && method === 'GET') return json(await listUnits(env, url));
  if (path === '/admin/api/units' && method === 'POST') {
    const b = await body(request);
    const status = ['draft', 'held', 'live', 'withdrawn'].includes(b.status) ? b.status : 'draft';
    return json(await saveUnit(env, b.unit, { status, actor: 'owner' }));
  }
  if (path === '/admin/api/units/check' && method === 'POST') return json({ problems: checkUnit((await body(request)).unit) });
  if ((m = path.match(/^\/admin\/api\/units\/([\w-]+)$/))) return json(await getUnit(env, m[1]));
  if ((m = path.match(/^\/admin\/api\/units\/([\w-]+)\/status$/)) && method === 'POST') return json(await setStatus(env, m[1], (await body(request)).status));
  if (path === '/admin/api/sources' && method === 'GET') return json((await env.DB.prepare('SELECT * FROM source ORDER BY created DESC').all()).results);
  if (path === '/admin/api/sources' && method === 'POST') return json(await upsertSource(env, await body(request), { owner: true }));
  if (path === '/admin/api/jobs') return json((await env.DB.prepare('SELECT * FROM job ORDER BY updated DESC LIMIT 100').all()).results);
  if (path === '/admin/api/publish' && method === 'POST') return json(await publish(env, 'owner'));
  // Typed-block lesson packages (owner only; CSRF-checked like every other write).
  if (path === '/admin/api/lessons' && method === 'GET') {
    return json((await env.DB.prepare('SELECT concept_id, revision, status, subject, chapter, sha256, gate, updated FROM lesson_pkg ORDER BY concept_id').all()).results);
  }
  if (path === '/admin/api/lessons' && method === 'POST') return json(await saveLesson(env, await body(request, 4_000_000)));
  if ((m = path.match(/^\/admin\/api\/lessons\/([A-Za-z0-9._-]+)\/status$/)) && method === 'POST') {
    return json(await setLessonStatus(env, m[1], (await body(request)).status));
  }
  // Automatic pack generation with outside AI services (nothing here reaches students).
  if (path.startsWith('/admin/api/gen/')) {
    const out = await genRoute(env, method, path, (limit) => body(request, limit));
    if (out !== undefined) return json(out);
  }
  throw new Problem('Not found', 404);
}

export async function studioRoute(env, request, path) {
  must(env.STUDIO_KEY && same((request.headers.get('authorization') || '').replace(/^Bearer /, ''), env.STUDIO_KEY), 'Studio key', 401);
  if (path === '/studio/catalog') {
    const sources = (await env.DB.prepare('SELECT * FROM source').all()).results;
    const units = (await env.DB.prepare("SELECT id, chapter, status, version, json_extract(body, '$.en.title') AS title FROM unit").all()).results;
    return json({ catalog: await catalog(env), sources, units });
  }
  if (path === '/studio/sources' && request.method === 'POST') return json(await upsertSource(env, await body(request), { owner: false }));
  if (path === '/studio/units' && request.method === 'POST') {
    const b = await body(request, 8_000_000);
    must(Array.isArray(b.units) && b.units.length <= 200, 'units');
    const src = b.source ? await env.DB.prepare('SELECT * FROM source WHERE id=?').bind(b.source).first() : null;
    if (b.source) must(src, 'Register the source first');
    const results = [];
    for (const entry of b.units) {
      const unit = entry.unit ?? entry;
      // Trusted sources skip the owner; anything that failed a studio check waits in the exception queue.
      const passed = entry.checks ? entry.checks.passed === true : true;
      const status = b.seed === true ? 'live' : src?.trusted && passed ? 'live' : 'held';
      const r = await saveUnit(env, unit, { status, source: b.source ?? null, pageRef: entry.pageRef ?? null, actor: 'studio' });
      if (entry.checks && !passed) {
        await env.DB.prepare('UPDATE unit SET gate=? WHERE id=?')
          .bind(JSON.stringify({ problems: [...r.problems, ...(entry.checks.problems || [])], checked: now() }), unit.id).run();
      }
      results.push(r);
    }
    return json({ results });
  }
  if (path === '/studio/jobs' && request.method === 'POST') {
    const b = await body(request);
    const id = text(b.id, 60), t = now();
    await env.DB.prepare(`INSERT INTO job VALUES (?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET state=excluded.state, detail=excluded.detail,
      updated=excluded.updated`).bind(id, b.source ?? null, text(b.label, 160), text(b.state, 30), text(b.detail ?? '', 1000, { empty: true }), t, t).run();
    return json({ ok: true });
  }
  if (path === '/studio/catalog/seed' && request.method === 'POST') {
    const b = await body(request, 4_000_000);
    const existing = await env.DB.prepare('SELECT count(*) n FROM exam').first();
    must(existing.n === 0 || b.force === true, 'Catalog already exists');
    for (const e of b.exams) await upsertExam(env, e);
    for (const s of b.subjects) await upsertSubject(env, s);
    for (const c of b.chapters) await upsertChapter(env, c);
    return json({ ok: true });
  }
  // Local content pipeline uploads typed-block lesson packages here. Same gate as the owner route: a failing package is held.
  if (path === '/studio/lessons' && request.method === 'POST') return json(await saveLesson(env, await body(request, 4_000_000), 'studio'));
  if (path === '/studio/publish' && request.method === 'POST') return json(await publish(env, 'studio'));
  // Student video links waiting for the laptop agents (oldest first), and their results.
  if (path === '/studio/videos' && request.method === 'GET') {
    return json((await env.DB.prepare(`SELECT id, video, title, state, created FROM video_request WHERE state IN ('new','working')
      ORDER BY created LIMIT 20`).all()).results);
  }
  const vm = path.match(/^\/studio\/videos\/([A-Za-z0-9_-]{1,40})$/);
  if (vm && request.method === 'POST') {
    const b = await body(request);
    must(['working', 'ready', 'failed'].includes(b.state), 'state');
    must(b.state !== 'ready' || typeof b.unit === 'string', 'unit');
    // 'working' may name the pack that is waiting for review; publishing then flips it to 'ready'.
    // Every learner who sent the same video gets the same answer.
    const row = await env.DB.prepare('SELECT video FROM video_request WHERE id=?').bind(vm[1]).first();
    must(row, 'Not found', 404);
    await env.DB.prepare("UPDATE video_request SET state=?, unit=?, detail=?, updated=? WHERE video=? AND state IN ('new','working')")
      .bind(b.state, b.unit ? text(b.unit, 90) : null, text(b.detail ?? '', 300, { empty: true }), now(), row.video).run();
    return json({ ok: true });
  }
  // Read published files so the app can ship them as its offline starter bundle.
  const obj = path.match(/^\/studio\/published\/(manifest\.json|packs\/[a-z0-9_-]+\/\d+\.json)$/);
  if (obj) {
    const o = await env.PACKS.get(obj[1]);
    must(o, 'Not published', 404);
    return new Response(o.body, { headers: { 'content-type': 'application/json' } });
  }
  throw new Problem('Not found', 404);
}

// Learner API: invite sign-in, profile (exam choice), sync, content download and reports.
import { must, now, dayKey, addDays, sha256, randomToken, normalizeCode, text, int, json, body, audit, parse, uuid, Problem, unb64 }
  from './util.js';
import { manifestVersion } from './content.js';

const SESSION_DAYS = 60;

export async function learnerFor(env, request) {
  const header = request.headers.get('authorization') || '';
  must(header.startsWith('Bearer '), 'Sign in required', 401);
  const s = await env.DB.prepare(`SELECT session.hash, session.expires, learner.* FROM session JOIN learner ON learner.id=session.learner
    WHERE session.hash=? AND session.kind='student' AND session.expires>?`).bind(await sha256(header.slice(7)), now()).first();
  must(s, 'Sign in again', 401);
  must(s.active === 1, 'Access has been removed', 401);
  return s;
}

function profileOf(l) {
  return { id: l.id, name: l.name, exams: parse(l.exams, []), primary: l.primary_exam, lang: l.lang,
    focus: l.focus_subject, consent: Boolean(l.consent),
    firstName: l.first_name || l.name || '', lastName: l.last_name || '', phone: l.phone || '', email: l.email || '',
    city: l.city || '', dob: l.dob || '', batch: l.batch || '', photo: l.photo_v || null };
}

// ---- app updates -----------------------------------------------------------
// The owner uploads a release with tools/release-app.mjs: app/latest.json plus app/apk/<versionCode>.
async function latestApp(env) {
  const o = await env.PACKS.get('app/latest.json');
  if (!o) return null;
  const a = await new Response(o.body).json();
  if (!Number.isInteger(a.versionCode) || !/^[0-9a-f]{64}$/.test(a.sha256 || '') || !Number.isInteger(a.size)) return null;
  return { versionCode: a.versionCode, versionName: String(a.versionName || ''), size: a.size, sha256: a.sha256, notes: String(a.notes || '') };
}

export async function appInfo(env) {
  const a = await latestApp(env);
  return a ? json(a) : new Response(null, { status: 204 });
}

export async function appApk(env) {
  const a = await latestApp(env);
  const o = a && await env.PACKS.get(`app/apk/${a.versionCode}`);
  if (!o) return json({ error: 'No app release' }, 404);
  return new Response(o.body, { headers: { 'content-type': 'application/vnd.android.package-archive', 'content-length': String(a.size),
    'content-disposition': `attachment; filename="ZeuStudy-${a.versionName || a.versionCode}.apk"`, 'cache-control': 'private, no-store' } });
}

/** The student's own photo, set by the owner. */
export async function photo(env, l) {
  const row = await env.DB.prepare('SELECT photo FROM learner WHERE id=?').bind(l.id).first();
  if (!row?.photo) return json({ error: 'No photo' }, 404);
  return new Response(unb64(row.photo), { headers: { 'content-type': 'image/jpeg', 'cache-control': 'private, no-store' } });
}

async function rateLimited(env, actor, action, max, windowS) {
  const row = await env.DB.prepare('SELECT count(*) n FROM audit WHERE actor=? AND action=? AND at>?')
    .bind(actor, action, now() - windowS).first();
  return row.n >= max;
}

export async function login(env, request) {
  const b = await body(request, 4000);
  const ip = request.headers.get('cf-connecting-ip') || 'local';
  must(!(await rateLimited(env, ip, 'login-fail', 10, 600)), 'Too many attempts. Wait 10 minutes.', 429);
  const code = normalizeCode(b.code);
  const learner = code && await env.DB.prepare('SELECT * FROM learner WHERE code_hash=? AND active=1')
    .bind(await sha256(code)).first();
  if (!learner) {
    await audit(env, ip, 'login-fail');
    throw new Problem('That invite code did not work. Check it with Admin.', 401);
  }
  const token = randomToken();
  const t = now();
  await env.DB.batch([
    env.DB.prepare('INSERT INTO session VALUES (?,?,?,?,?,?)').bind(await sha256(token), learner.id, 'student', null, t, t + SESSION_DAYS * 86400),
    // One code, one enrollment: the code stops working once used. The owner can issue a new one.
    env.DB.prepare('UPDATE learner SET code_hash=NULL, code_enc=NULL, enrolled=coalesce(enrolled, ?) WHERE id=?').bind(t, learner.id),
  ]);
  await audit(env, learner.id, 'login');
  return json({ token, expires: t + SESSION_DAYS * 86400, profile: profileOf(learner) });
}

// The owner sets name and exams in the portal. The phone may only send its language, its browsing focus
// and the privacy consent. Exams or a name sent by an older app are ignored.
export async function saveProfile(env, request, l) {
  const b = await body(request, 4000);
  must(['hi', 'en'].includes(b.lang), 'Language');
  must(b.consent === true, 'Privacy notice must be accepted');
  const focus = b.focus == null ? null : text(b.focus, 40);
  await env.DB.prepare('UPDATE learner SET lang=?, focus_subject=?, consent=coalesce(consent, ?) WHERE id=?')
    .bind(b.lang, focus, now(), l.id).run();
  await audit(env, l.id, 'profile');
  return json({ profile: profileOf({ ...l, lang: b.lang, focus_subject: focus, consent: l.consent || 1 }) });
}

const TOPIC_KEYS = new Set(['opened', 'finished', 'seconds', 'attempted', 'correct']);

export async function sync(env, request, l) {
  const b = await body(request);
  const t = now();
  const today = dayKey(t);
  const earliest = addDays(today, -34);
  const statements = [];
  const days = b.days ?? [];
  must(Array.isArray(days) && days.length <= 35, 'days');
  const seen = new Set();
  for (const d of days) {
    const day = text(d.day, 10);
    must(/^\d{4}-\d\d-\d\d$/.test(day) && !seen.has(day) && day >= earliest && day <= addDays(today, 1), 'day');
    seen.add(day);
    const seq = int(d.seq, 0, 2 ** 52);
    const pathS = int(d.pathS), ownS = int(d.ownS);
    must(pathS + ownS <= 86400, 'day total');
    const lessons = int(d.lessons, 0, 5000), practice = int(d.practice, 0, 20000), correct = int(d.correct, 0, 20000);
    must(correct <= practice, 'correct');
    const topics = d.topics ?? {};
    must(typeof topics === 'object' && Object.keys(topics).length <= 300, 'topics');
    for (const [k, v] of Object.entries(topics)) {
      text(k, 64);
      must(v && typeof v === 'object' && Object.keys(v).every((x) => TOPIC_KEYS.has(x)), 'topic fields');
      Object.values(v).forEach((n) => int(n, 0, 86400));
    }
    // Last writer by sequence wins; replaying an older checkpoint changes nothing.
    statements.push(env.DB.prepare(`INSERT INTO daily VALUES (?,?,?,?,?,?,?,?,?,?)
      ON CONFLICT(learner, day) DO UPDATE SET seq=excluded.seq, path_s=excluded.path_s, own_s=excluded.own_s, lessons=excluded.lessons,
        practice=excluded.practice, correct=excluded.correct, topics=excluded.topics, updated=excluded.updated
      WHERE excluded.seq > daily.seq`).bind(l.id, day, seq, pathS, ownS, lessons, practice, correct, JSON.stringify(topics), t));
  }
  for (const m of (b.mocks ?? []).slice(0, 50)) {
    const id = text(m.id, 40);
    const summary = {
      total: int(m.total, 1, 300), attempted: int(m.attempted, 0, 300), correct: int(m.correct, 0, 300),
      score: Number(m.score), max: Number(m.max), seconds: int(m.seconds, 0, 36000),
      subjects: typeof m.subjects === 'object' && m.subjects ? m.subjects : {},
    };
    must(Number.isFinite(summary.score) && Number.isFinite(summary.max), 'mock score');
    statements.push(env.DB.prepare('INSERT OR IGNORE INTO mock_result VALUES (?,?,?,?,?)')
      .bind(id, l.id, text(m.exam, 40), int(m.taken, 0, 2 ** 40), JSON.stringify(summary)));
  }
  for (const r of (b.reports ?? []).slice(0, 25)) {
    statements.push(env.DB.prepare(`INSERT OR IGNORE INTO issue (id, learner, unit, question, version, reason, note, created)
      VALUES (?,?,?,?,?,?,?,?)`).bind(text(r.id, 40), l.id, text(r.unit, 90), r.question ? text(r.question, 90) : null,
      int(r.version, 1, 2 ** 31), text(r.reason, 80), text(r.note ?? '', 500, { empty: true }), t));
  }
  for (const s of (b.sessions ?? []).slice(0, 300)) {
    const started = int(s.started, 1_600_000_000, 4_000_000_000), ended = int(s.ended, 1_600_000_000, 4_000_000_000);
    must(ended >= started && ended - started <= 86400, 'session times');
    statements.push(env.DB.prepare(`INSERT INTO study_session VALUES (?,?,?,?,?,?,?,?,?,?,?)
      ON CONFLICT(id) DO UPDATE SET ended=excluded.ended, active_s=excluded.active_s, video_s=excluded.video_s, received=excluded.received
      WHERE excluded.active_s >= study_session.active_s`)
      .bind(text(s.id, 40), l.id, text(s.kind, 20), s.unit ? text(s.unit, 90) : null, s.chapter ? text(s.chapter, 64) : null,
        s.origin === 'path' ? 'path' : 'own', started, ended, int(s.activeS, 0, 86400), int(s.videoS ?? 0, 0, 86400), t));
  }
  for (const v of (b.videos ?? []).slice(0, 20)) {
    const video = text(v.video, 11);
    must(/^[A-Za-z0-9_-]{11}$/.test(video), 'video');
    statements.push(env.DB.prepare(`INSERT OR IGNORE INTO video_request (id, learner, video, title, created, updated) VALUES (?,?,?,?,?,?)`)
      .bind(text(v.id, 40), l.id, video, v.title ? text(v.title, 200) : null, t, t));
  }
  for (const id of (b.delivered ?? []).slice(0, 50)) {
    statements.push(env.DB.prepare("UPDATE message SET state='delivered', delivered=coalesce(delivered, ?) WHERE id=? AND learner=?")
      .bind(t, text(id, 40), l.id));
  }
  statements.push(env.DB.prepare('UPDATE learner SET last_sync=?, app_version=? WHERE id=?')
    .bind(t, text(b.appVersion ?? 'unknown', 40), l.id));
  if (b.push && typeof b.push === 'object') {
    const push = b.push;
    const token = typeof push.token === 'string' && push.token.length <= 4096 ? push.token : null;
    statements.push(env.DB.prepare(`UPDATE learner SET push_on=?, push_token=coalesce(?, push_token), quiet_start=?, quiet_end=?
      WHERE id=?`).bind(push.on === true ? 1 : 0, token, int(push.quietStart ?? 22, 0, 23), int(push.quietEnd ?? 8, 0, 23), l.id));
  }
  // Keep the student session alive while the app keeps syncing.
  statements.push(env.DB.prepare('UPDATE session SET expires=? WHERE learner=? AND kind=? AND expires>?')
    .bind(t + SESSION_DAYS * 86400, l.id, 'student', t));
  await env.DB.batch(statements);
  const messages = (await env.DB.prepare(`SELECT id, text, link, created FROM message WHERE learner=? AND state IN ('queued','pushed')
    AND created>? ORDER BY created`).bind(l.id, t - 2 * 86400).all()).results;
  const fresh = await env.DB.prepare('SELECT * FROM learner WHERE id=?').bind(l.id).first();
  const videos = (await env.DB.prepare(`SELECT video, state, unit, detail FROM video_request WHERE learner=? AND updated>?
    ORDER BY updated DESC LIMIT 50`).bind(l.id, t - 30 * 86400).all()).results;
  return json({ profile: profileOf(fresh), messages, videos, manifest: await manifestVersion(env), app: await latestApp(env), serverTime: t });
}

export async function manifest(env) {
  const obj = await env.PACKS.get('manifest.json');
  must(obj, 'Content is not published yet', 503);
  return new Response(obj.body, { headers: { 'content-type': 'application/json', 'cache-control': 'no-store' } });
}

export async function pack(env, series, version) {
  must(/^[a-z0-9_-]{1,40}$/.test(series) && /^\d{1,9}$/.test(version), 'Not found', 404);
  const obj = await env.PACKS.get(`packs/${series}/${version}.json`);
  must(obj, 'Not found', 404);
  return new Response(obj.body, { headers: { 'content-type': 'application/json', 'cache-control': 'private, max-age=86400' } });
}

export async function logout(env, l) {
  await env.DB.prepare('DELETE FROM session WHERE hash=?').bind(l.hash).run();
  return json({ ok: true });
}

export { uuid };

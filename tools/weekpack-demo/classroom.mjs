// The whole weekly flow with 10 SIMULATED students against the real server code on an isolated port.
// Real here: server, database, signing, the two saved packs, the pack rules, sync. Simulated: the phones and the studying.
//   node tools/weekpack-demo/classroom.mjs [--keep]     --keep leaves the demo server running afterwards
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { createHash, webcrypto as crypto } from 'node:crypto';
import { mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { API, dir, root, secrets, seed, start } from './staging.mjs';

const WK1 = 'wk01-monuments', WK2 = 'wk02-percentages';
const log = [];
const step = (t) => { log.push(t); console.log('✓ ' + t); };
const section = (t) => { log.push('## ' + t); console.log('\n' + t); };
const studio = (...a) => {
  const r = spawnSync('python', [join(root, 'studio/weekpack.py'), ...a], { encoding: 'utf8', env: { ...process.env, PYTHONDONTWRITEBYTECODE: '1', PYTHONIOENCODING: 'utf8' } });
  assert.equal(r.status, 0, r.stdout + r.stderr);
  return r.stdout.trim();
};
const load = (f) => JSON.parse(readFileSync(f, 'utf8'));

let cookie = '', csrf = '';
async function owner(path, body) {
  const r = await fetch(API + path, { method: body ? 'POST' : 'GET', headers: { 'content-type': 'application/json', cookie, 'x-csrf': csrf }, body: body && JSON.stringify(body) });
  if (r.headers.get('set-cookie')) cookie = r.headers.get('set-cookie').split(';')[0];
  const d = await r.json(); assert.ok(r.ok, path + ' ' + JSON.stringify(d)); return d;
}

const today = new Date(Date.now() + 19800000).toISOString().slice(0, 10);
const phones = join(dir, 'phones');

/** Follows the same rules as the app's Sync.kt and Content.kt. Everything it knows is in one file on disk. */
class Phone {
  constructor(n) { this.n = n; this.file = join(phones, `student-${String(n).padStart(2, '0')}.json`); this.online = true; this.calls = 0; this.db = { manifest: 0, packs: {}, done: {}, day: null, sessions: [] }; }
  save() { writeFileSync(this.file, JSON.stringify(this.db)); }
  restart() { this.db = load(this.file); }
  async net(path, body) {
    if (!this.online) throw new Error('offline');
    this.calls++;
    return fetch(API + path, { method: body ? 'POST' : 'GET', headers: { 'content-type': 'application/json', authorization: 'Bearer ' + this.db.token }, body: body && JSON.stringify(body) });
  }
  async json(path, body) { const r = await this.net(path, body); const d = await r.json(); assert.ok(r.ok, path + ' ' + JSON.stringify(d)); return d; }
  async join(code) {
    this.db.token = (await this.json('/v1/login', { code })).token;
    await this.json('/v1/profile', { exams: ['ssc_cgl'], primary: 'ssc_cgl', lang: this.n % 2 ? 'hi' : 'en', consent: true }); this.save();
  }
  async sync() {
    const r = await this.json('/v1/sync', { appVersion: 'simulated', days: this.db.day ? [this.db.day] : [], sessions: this.db.sessions });
    const changed = r.manifest > this.db.manifest ? await this.update() : [];
    this.save(); return { ...r, changed };
  }
  async update(tamper = (x) => x) {
    const signed = tamper(await this.json('/v1/manifest'), 'manifest');
    const key = await crypto.subtle.importKey('spki', Buffer.from(secrets().publicSpki, 'base64'), { name: 'ECDSA', namedCurve: 'P-256' }, false, ['verify']);
    if (!await crypto.subtle.verify({ name: 'ECDSA', hash: 'SHA-256' }, key, Buffer.from(signed.sig, 'base64'), Buffer.from(signed.manifest))) throw new Error('bad signature');
    const m = JSON.parse(signed.manifest);
    if (m.version < this.db.manifest) throw new Error('older manifest');
    const next = {}, changed = [];
    for (const s of m.series) {
      if (this.db.packs[s.id]?.version === s.version) { next[s.id] = this.db.packs[s.id]; continue; }
      const text = tamper(await (await this.net(`/v1/packs/${s.id}/${s.version}`)).text(), 'pack');
      if (createHash('sha256').update(text).digest('hex') !== s.sha256) throw new Error('bad hash');
      next[s.id] = JSON.parse(text); changed.push(s.id);
    }
    this.db.packs = next; this.db.manifest = m.version; return changed;   // all or nothing, like the app
  }
  units() { return Object.values(this.db.packs).flatMap((p) => p.units); }
  weeks() {
    const by = {};
    for (const u of this.units()) if (u.day) (by[u.day.pack] ||= []).push(u);
    return Object.entries(by).filter(([, us]) => us.length === us[0].day.of).sort(([a], [b]) => a.localeCompare(b))
      .map(([id, us]) => ({ id, days: us.sort((a, b) => a.day.n - b.day.n) }));
  }
  now() { const w = this.weeks(), i = w.findIndex((p) => p.days.some((u) => !this.db.done[u.id])); return { current: w[i], next: w[i + 1] }; }
  study(days) {
    for (let k = 0; k < days; k++) {
      const { current } = this.now(); const u = current.days.find((x) => !this.db.done[x.id]);
      const d = (this.db.day ||= { day: today, seq: 0, pathS: 0, ownS: 0, lessons: 0, practice: 0, correct: 0, topics: {} });
      const t = (d.topics[u.chapter] ||= { opened: 0, finished: 0, seconds: 0, attempted: 0, correct: 0 });
      const places = u.activity.targets.filter((x) => Number.isFinite(x.x) && x.hi.label).length; assert.ok(places >= 3);
      // Student n gets about n in 12 wrong. Answers are marked with the key stored on the phone.
      const right = u.questions.filter((q, i) => { const pick = (i + k) % 12 < this.n ? (q.answer + 1) % q.en.options.length : q.answer; return pick === q.answer; }).length;
      const secs = u.day.minutes * 60;
      d.seq++; d.pathS += secs; d.lessons++; d.practice += u.questions.length; d.correct += right;
      t.opened++; t.finished++; t.seconds += secs; t.attempted += u.questions.length; t.correct += right;
      const end = Math.floor(Date.now() / 1000) - (days - k) * 60;
      this.db.sessions.push({ id: `sim-${this.n}-${u.id}`, kind: 'lesson', unit: u.id, chapter: u.chapter, origin: 'path', started: end - secs, ended: end, activeS: secs, videoS: 0 });
      this.db.done[u.id] = true;
    }
    this.save();
  }
}

const server = await start({ fresh: true });
try {
  rmSync(phones, { recursive: true, force: true }); mkdirSync(phones, { recursive: true });
  section('Before the push');
  step(`Isolated demo server on ${API} with the ${await seed()} lessons the app already has`);
  csrf = (await owner('/admin/api/login', { password: secrets().ownerPassword })).csrf;
  const class10 = Array.from({ length: 10 }, (_, i) => new Phone(i + 1));
  for (const p of class10) { const l = await owner('/admin/api/learners', { name: `Demo Student ${p.n}` }); p.id = l.id; await p.join(l.code); await p.sync(); }
  assert.ok(class10.every((p) => p.units().length > 100 && p.weeks().length === 0));
  step('10 simulated students signed in with one-time codes and have the old lessons; no weekly pack yet');

  section('Test push');
  studio('push', WK1, '--to', 'staging', '--hold');
  for (const p of class10) assert.deepEqual((await p.sync()).changed, []);
  step('Uploaded pack waits as “held”: all 10 students sync and receive nothing');
  const late = class10[9]; late.online = false;
  step(studio('push', WK1, '--to', 'staging').split('\n').pop());

  section('Automatic download');
  const careful = class10[0];
  const before = JSON.stringify(careful.db.packs);
  await assert.rejects(careful.update((x, kind) => (kind === 'pack' ? x.slice(0, -50) : x)), /bad hash/);
  await assert.rejects(careful.update((x, kind) => (kind === 'manifest' ? { ...x, manifest: x.manifest.replace('"version"', '"versiom"') } : x)), /bad signature/);
  assert.equal(JSON.stringify(careful.db.packs), before);
  step('A cut-off download and a changed manifest are both refused; the old lessons stay usable');
  for (const p of class10.slice(0, 9)) { const r = await p.sync(); assert.deepEqual(r.changed, ['gk']); assert.equal(p.now().current.id, WK1); assert.equal(p.now().current.days.length, 7); }
  step('9 connected students got all seven days on their next sync; only the changed subject was downloaded');
  await assert.rejects(late.sync(), /offline/); assert.equal(late.weeks().length, 0);
  step('Student 10 is offline: still on the old lessons, nothing broken');

  section('Offline study');
  for (const p of class10.slice(0, 9)) { p.online = false; p.restart(); p.calls = 0; p.study(p.n <= 3 ? 7 : p.n <= 6 ? 4 : 2); assert.equal(p.calls, 0); }
  step('9 students restart the app without internet and study 2, 4 or 7 days; 0 network calls');
  const seen0 = await owner('/admin/api/learners/' + class10[0].id); assert.equal(seen0.today?.lessons ?? 0, 0);
  step('The owner sees no progress yet, because nothing was sent');

  section('Next pack while week 1 is being studied');
  studio('push', WK2, '--to', 'staging', '--hold');
  step('Week 2 is built, checked and waiting for approval while students are on week 1');
  step(studio('push', WK2, '--to', 'staging').split('\n').pop());

  section('Reconnect');
  for (const p of class10) { p.online = true; const r = await p.sync(); assert.ok(r.changed.includes('quant')); }
  for (const p of class10.slice(0, 9)) {
    const d = await owner('/admin/api/learners/' + p.id), sent = p.db.day;
    const got = d.days.find((x) => x.day === today);
    assert.deepEqual([got.lessons, got.practice, got.correct, got.pathMin], [sent.lessons, sent.practice, sent.correct, Math.floor(sent.pathS / 60)]);
    assert.equal(d.sessions.length, p.db.sessions.length);
  }
  step('Progress of all 9 students arrived exactly: lessons, answers, right answers and minutes match the phones');
  for (const p of class10.slice(0, 9)) await p.sync();
  const again = await owner('/admin/api/learners/' + class10[0].id);
  assert.equal(again.days.find((x) => x.day === today).practice, class10[0].db.day.practice); assert.equal(again.sessions.length, class10[0].db.sessions.length);
  step('Sending the same progress twice changes nothing');
  assert.equal(late.now().current.id, WK1); assert.equal(late.now().next.id, WK2);
  step('Student 10 caught up in one sync and has both packs');
  assert.ok(class10.slice(0, 3).every((p) => p.now().current.id === WK2));
  assert.ok(class10.slice(3).every((p) => p.now().current.id === WK1 && p.now().next.id === WK2));
  step('Students 1–3 finished week 1 and moved to week 2; 4–10 stay on week 1 with week 2 ready behind it');
  for (const p of class10.slice(3)) { p.online = false; p.study(1); p.online = true; await p.sync(); }
  step('Students 4–10 keep going on week 1 after week 2 arrived; nothing was lost');

  const table = class10.map((p) => ({ student: p.n, weekOneDays: p.weeks()[0].days.filter((u) => p.db.done[u.id]).length, answered: p.db.day.practice, right: p.db.day.correct, now: p.now().current.id, next: p.now().next?.id ?? '' }));
  console.table(table);
  writeFileSync(join(dir, 'last-run.json'), JSON.stringify({ ran: new Date().toISOString(), simulatedStudents: 10, steps: log, table }, null, 1));
  console.log('All classroom checks passed. The 10 students and their answers are simulated; no real phone was involved.');
} finally {
  if (process.argv.includes('--keep')) console.log(`Demo server left running on ${API} (process ${server.child.pid}).`); else server.stop();
}
if (process.argv.includes('--keep')) server.child.unref();

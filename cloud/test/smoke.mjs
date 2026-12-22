// End-to-end check against a running server (local or staging). Uses only test data it creates.
//   ZEU_API=http://127.0.0.1:8788 ZEU_OWNER_PASSWORD=... node test/smoke.mjs
import assert from 'node:assert/strict';
import { webcrypto as crypto } from 'node:crypto';
import { readFileSync } from 'node:fs';

const API = process.env.ZEU_API || 'http://127.0.0.1:8788';
const PASSWORD = process.env.ZEU_OWNER_PASSWORD;
assert.ok(PASSWORD, 'Set ZEU_OWNER_PASSWORD');
let cookie = '', csrf = '';

async function call(path, body, { token, owner } = {}) {
  const headers = {};
  if (body !== undefined) headers['content-type'] = 'application/json';
  if (token) headers.authorization = 'Bearer ' + token;
  if (owner) { headers.cookie = cookie; if (csrf) headers['x-csrf'] = csrf; }
  const res = await fetch(API + path, { method: body === undefined ? 'GET' : 'POST', headers, body: body === undefined ? undefined : JSON.stringify(body) });
  const setCookie = res.headers.get('set-cookie');
  if (setCookie) cookie = setCookie.split(';')[0];
  return { status: res.status, data: await res.json() };
}

const RUN = Date.now().toString(36); // unique ids so the test can run again on the same server
const step = (name) => console.log('✓ ' + name);

// Owner signs in and invites a student.
let r = await call('/admin/api/login', { password: 'wrong-password' });
assert.equal(r.status, 401); step('wrong owner password rejected');
r = await call('/admin/api/login', { password: PASSWORD });
assert.equal(r.status, 200); csrf = r.data.csrf; step('owner signed in');
r = await call('/admin/api/learners', {}, { owner: true });
assert.equal(r.status, 400); step('validation on missing name');
const noCsrf = csrf; csrf = '';
r = await call('/admin/api/learners', { name: 'Test Student' }, { owner: true });
assert.equal(r.status, 403); csrf = noCsrf; step('CSRF required for owner changes');
r = await call('/admin/api/learners', { name: 'Smoke Test Student' }, { owner: true });
assert.equal(r.status, 400); step('a student needs exams chosen by the owner');
r = await call('/admin/api/learners', { name: 'Smoke Test Student', exams: ['banking', 'nope'] }, { owner: true });
assert.equal(r.status, 400); step('unknown exam rejected for the owner too');
r = await call('/admin/api/learners', { name: 'Smoke Test Student', exams: ['banking', 'ssc_cgl'], primary: 'banking', lang: 'hi', note: 'smoke' }, { owner: true });
assert.equal(r.status, 200); const { id, code } = r.data; step('invite created ' + code.slice(0, 3) + '…');
r = await call('/admin/api/learners/' + id, undefined, { owner: true });
assert.equal(r.data.code, code); assert.equal(r.data.note, 'smoke'); step('unused invite code is shown again on the student page');
r = await call('/admin/api/overview', undefined, { owner: true });
assert.ok(!JSON.stringify(r.data).includes(code)); step('the student list does not carry codes');

// Student signs in with a sloppy copy of the code (spaces, lower case).
r = await call('/v1/login', { code: '  ' + code.toLowerCase().replace(/-/g, ' ') + ' ' });
assert.equal(r.status, 200, JSON.stringify(r.data)); const token = r.data.token; step('student signed in with a messy code');
r = await call('/v1/login', { code });
assert.equal(r.status, 401); step('invite code works only once');

r = await call('/admin/api/learners/' + id, undefined, { owner: true });
assert.equal(r.data.code, null); step('code no longer shown once used');
for (const bad of [{ phone: 'call me' }, { email: 'nope@' }, { dob: '2031-02-30' }, { dob: '1890-01-01' }, { firstName: '' }]) {
  r = await call(`/admin/api/learners/${id}/profile`, { firstName: 'Smoke', exams: ['banking', 'ssc_cgl'], primary: 'banking', ...bad }, { owner: true });
  assert.equal(r.status, 400, JSON.stringify(bad));
}
step('bad mobile, email, date of birth and empty first name rejected');
r = await call(`/admin/api/learners/${id}/profile`, { firstName: 'Smoke', lastName: 'Student', phone: '+91 98765 43210', email: 'Smoke@Example.com',
  city: 'Ahmedabad', dob: '2004-05-17', batch: 'Morning', exams: ['banking', 'ssc_cgl'], primary: 'banking', lang: 'hi', note: 'private' }, { owner: true });
assert.equal(r.status, 200, JSON.stringify(r.data));
// A tiny valid JPEG (1x1).
const JPEG = '/9j/4AAQSkZJRgABAQEASABIAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////wgALCAABAAEBAREA/8QAFBABAAAAAAAAAAAAAAAAAAAAAP/aAAgBAQABPxA=';
r = await call(`/admin/api/learners/${id}/photo`, { jpeg: Buffer.from('not a jpeg at all, just text that is long enough to pass the size check........................................').toString('base64') }, { owner: true });
assert.equal(r.status, 400); step('a non-JPEG photo is refused');
r = await call(`/admin/api/learners/${id}/photo`, { jpeg: JPEG }, { owner: true });
assert.equal(r.status, 200, JSON.stringify(r.data)); step('photo saved');
r = await call('/admin/api/learners/' + id, undefined, { owner: true });
assert.deepEqual(r.data.exams, ['banking', 'ssc_cgl']); assert.ok(r.data.photo.startsWith('data:image/jpeg;base64,')); assert.equal(r.data.note, 'private');
r = await call('/v1/profile', { exams: ['ssc_chsl'], primary: 'ssc_chsl', name: 'Hacker', lang: 'hi', consent: true }, { token });
assert.equal(r.status, 200); assert.deepEqual(r.data.profile.exams, ['banking', 'ssc_cgl']); assert.equal(r.data.profile.name, 'Smoke Student');
step('the phone cannot change its exams or name');
const pr = r.data.profile;
assert.equal(pr.phone, '+91 98765 43210'); assert.equal(pr.email, 'smoke@example.com'); assert.equal(pr.city, 'Ahmedabad');
assert.equal(pr.dob, '2004-05-17'); assert.equal(pr.batch, 'Morning'); assert.equal(pr.lastName, 'Student'); assert.ok(pr.photo);
assert.ok(!('note' in pr)); step('the phone gets the details and photo version, never the private note');
let res = await fetch(API + '/v1/photo', { headers: { authorization: 'Bearer ' + token } });
assert.equal(res.status, 200); assert.equal(res.headers.get('content-type'), 'image/jpeg');
assert.equal(Buffer.from(await res.arrayBuffer()).toString('base64'), JPEG); step('the phone downloads its photo');
res = await fetch(API + '/v1/photo'); assert.equal(res.status, 401); step('the photo needs sign-in');
r = await call(`/admin/api/learners/${id}/photo`, { remove: true }, { owner: true });
r = await call('/v1/sync', { appVersion: 'smoke' }, { token }); assert.equal(r.data.profile.photo, null);
res = await fetch(API + '/v1/photo', { headers: { authorization: 'Bearer ' + token } }); assert.equal(res.status, 404); step('photo removed');
r = await call(`/admin/api/learners/${id}/profile`, { name: 'Smoke Renamed', exams: ['ssc_cgl'], primary: 'ssc_cgl', lang: 'en', note: '' }, { owner: true });
assert.equal(r.status, 200);
r = await call('/v1/sync', { appVersion: 'smoke' }, { token });
assert.deepEqual(r.data.profile.exams, ['ssc_cgl']); assert.equal(r.data.profile.name, 'Smoke Renamed'); assert.equal(r.data.profile.phone, '');
step('owner edit reaches the phone on sync');
r = await call(`/admin/api/learners/${id}/profile`, { name: 'x', exams: ['ssc_cgl'], primary: 'banking' }, { owner: true });
assert.equal(r.status, 400); step('main exam must be among the chosen ones');
r = await call(`/admin/api/learners/l_doesnotexist/profile`, { name: 'x', exams: ['ssc_cgl'] }, { owner: true });
assert.equal(r.status, 404); step('editing an unknown student is refused');
r = await call(`/admin/api/learners/${id}/profile`, { name: 'x', exams: ['ssc_cgl'] }, { token });
assert.ok([401, 403].includes(r.status)); step('a student token cannot use the owner API');

// Signed manifest verifies with the app's public key.
r = await call('/v1/manifest', undefined, { token });
assert.equal(r.status, 200);
const props = readFileSync(process.env.ZEU_APP_CONFIG || new URL('../../app/config/debug.properties', import.meta.url), 'utf8');
const spki = Buffer.from(props.match(/packPublicKey=(.+)/)[1].trim(), 'base64');
const key = await crypto.subtle.importKey('spki', spki, { name: 'ECDSA', namedCurve: 'P-256' }, false, ['verify']);
const ok = await crypto.subtle.verify({ name: 'ECDSA', hash: 'SHA-256' }, key, Buffer.from(r.data.sig, 'base64'), Buffer.from(r.data.manifest));
assert.ok(ok); step('manifest signature verifies');
const manifest = JSON.parse(r.data.manifest);
const quant = manifest.series.find((s) => s.id === 'quant');
const packRes = await fetch(`${API}/v1/packs/quant/${quant.version}`, { headers: { authorization: 'Bearer ' + token } });
const packText = await packRes.text();
const digest = Buffer.from(await crypto.subtle.digest('SHA-256', Buffer.from(packText))).toString('hex');
assert.equal(digest, quant.sha256); step(`quant pack v${quant.version} matches its hash (${JSON.parse(packText).units.length} lessons)`);
r = await fetch(`${API}/v1/packs/quant/${quant.version}`);
assert.equal(r.status, 401); step('packs need a signed-in student');

// Sync: activity, a mock and a report, then the owner sees it.
const today = new Date(Date.now() + 19800000).toISOString().slice(0, 10);
r = await call('/v1/sync', { appVersion: 'smoke', push: { on: true, quietStart: 22, quietEnd: 8 },
  days: [{ day: today, seq: 5, pathS: 1300, ownS: 600, lessons: 2, practice: 6, correct: 5, topics: { percentage: { opened: 1, finished: 1, seconds: 900, attempted: 3, correct: 3 } } }],
  mocks: [{ id: `m-smoke-${RUN}`, exam: 'banking', taken: Math.floor(Date.now() / 1000), total: 25, attempted: 20, correct: 16, score: 15, max: 25, seconds: 840, subjects: {} }],
  reports: [{ id: `rep-smoke-${RUN}`, unit: 'u-quant-percentage-growth', question: 'Maths-01-1', version: 1, reason: 'Answer looks wrong', note: 'smoke test' }] }, { token });
assert.equal(r.status, 200, JSON.stringify(r.data)); step('sync accepted');
r = await call('/v1/sync', { appVersion: 'smoke', days: [{ day: today, seq: 4, pathS: 10, ownS: 0, lessons: 0, practice: 0, correct: 0, topics: {} }] }, { token });
r = await call('/admin/api/learners/' + id, undefined, { owner: true });
assert.equal(r.data.today.pathMin + r.data.today.ownMin, 31); assert.equal(r.data.today.goal, true); step('older checkpoint ignored; owner sees 31 min, goal met');
assert.equal(r.data.mocks.length, 1); step('owner sees the mock');

r = await call(`/admin/api/learners/${id}/message`, { text: 'You are a loser', link: 'today' }, { owner: true });
assert.equal(r.status, 400); step('unkind reminder blocked');
r = await call(`/admin/api/learners/${id}/message`, { text: 'Aaj ka 2-minute warm-up ready hai 🙂', link: 'review' }, { owner: true });
assert.equal(r.status, 200); const msgId = r.data.id; step('reminder queued: ' + r.data.note);
r = await call('/v1/sync', { appVersion: 'smoke' }, { token });
assert.ok(r.data.messages.some((m) => m.id === msgId)); step('reminder delivered on sync');
r = await call('/v1/sync', { appVersion: 'smoke', delivered: [msgId] }, { token });
assert.ok(!r.data.messages.some((m) => m.id === msgId)); step('delivered reminder not repeated');

r = await call('/admin/api/reports', undefined, { owner: true });
assert.ok(r.data.some((x) => x.id === `rep-smoke-${RUN}`)); step('owner sees the report');
await call(`/admin/api/reports/rep-smoke-${RUN}`, { action: 'close', note: 'smoke test' }, { owner: true });

// A student's own YouTube link travels to the laptop studio and the answer comes back on sync.
r = await call('/v1/sync', { appVersion: 'smoke', videos: [{ id: 'vr-smoke-bad', video: 'not a video' }] }, { token });
assert.equal(r.status, 400); step('malformed video id rejected');
r = await call('/v1/sync', { appVersion: 'smoke', videos: [{ id: 'vr-smoke', video: '32w60JcJuUw', title: 'Percentage Tricks' }] }, { token });
assert.equal(r.status, 200); assert.equal(r.data.videos.find((v) => v.video === '32w60JcJuUw')?.state, 'new'); step('video link queued on sync');
if (process.env.ZEU_STUDIO_KEY) {
  const studio = (path, b) => fetch(API + path, { method: b ? 'POST' : 'GET',
    headers: { authorization: 'Bearer ' + process.env.ZEU_STUDIO_KEY, 'content-type': 'application/json' }, body: b && JSON.stringify(b) })
    .then((x) => x.json());
  assert.ok((await studio('/studio/videos')).some((v) => v.id === 'vr-smoke')); step('studio sees the video request');
  await studio('/studio/videos/vr-smoke', { state: 'ready', unit: 'u-quant-smoke', detail: 'smoke' });
  r = await call('/v1/sync', { appVersion: 'smoke' }, { token });
  const v = r.data.videos.find((x) => x.video === '32w60JcJuUw');
  assert.equal(v.state, 'ready'); assert.equal(v.unit, 'u-quant-smoke'); step('pack link returned to the phone');
}

// App updates: when a release exists (tools/release-app.mjs), the phone sees it and can download exactly that file.
res = await fetch(API + '/v1/app', { headers: { authorization: 'Bearer ' + token } });
if (res.status === 200) {
  const rel = await res.json();
  assert.ok(Number.isInteger(rel.versionCode) && /^[0-9a-f]{64}$/.test(rel.sha256));
  const apk = await fetch(API + '/v1/app/apk', { headers: { authorization: 'Bearer ' + token } });
  assert.equal(apk.headers.get('content-type'), 'application/vnd.android.package-archive');
  const buf = Buffer.from(await apk.arrayBuffer());
  const { createHash } = await import('node:crypto');
  assert.equal(buf.length, rel.size); assert.equal(createHash('sha256').update(buf).digest('hex'), rel.sha256);
  r = await call('/v1/sync', { appVersion: 'smoke' }, { token }); assert.equal(r.data.app.versionCode, rel.versionCode);
  step(`app ${rel.versionName} offered and its download matches the hash`);
} else { assert.equal(res.status, 204); step('no app release yet'); }
res = await fetch(API + '/v1/app/apk'); assert.equal(res.status, 401); step('app download needs sign-in');

// New code signs the old phone out. Then clean up.
r = await call(`/admin/api/learners/${id}/code`, {}, { owner: true });
const code2 = r.data.code;
r = await call('/admin/api/learners/' + id, undefined, { owner: true });
assert.equal(r.data.code, code2); step('a new code is saved too');
r = await call('/v1/sync', { appVersion: 'smoke' }, { token });
assert.equal(r.status, 401); step('new invite code signs the old phone out');
r = await call(`/admin/api/learners/${id}/delete`, {}, { owner: true });
assert.equal(r.status, 200); step('test student deleted');
r = await call('/admin/api/learners/' + id, undefined, { owner: true });
assert.equal(r.status, 404); step('deleted student is gone');
r = await call('/v1/login', { code: code2 });
assert.equal(r.status, 401); step('a deleted student’s code no longer works');
console.log('All smoke checks passed.');

// Automatic generation end to end on the isolated demo server (port 8789), with a FAKE Gemini on port 8790.
// Real here: the server, the database, the background Workflow, the checks. Fake: the AI answers (built from the sample day).
// Nothing is sent to any outside service and nothing is published.
//   node tools/gen-demo/e2e.mjs [--keep]
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { API, root, secrets, seed, start } from '../weekpack-demo/staging.mjs';

const read = (p) => JSON.parse(readFileSync(join(root, p), 'utf8'));
const src = read('studio/weekpacks/wk01-monuments/job.json');
const pages = Array.from({ length: 8 }, (_, i) => src.pages[i + 1].text);
const example = read('studio/samples/day-example.json');
const WORDS = ['one', 'two', 'three', 'four', 'five', 'six', 'seven'];
const dayJson = (n) => {
  const d = structuredClone(example); d.day = n; d.title[0] += ` ${WORDS[n - 1]}`;
  for (const q of d.questions) { q.q[0] += ` (${WORDS[n - 1]})`; q.q[1] += ` (${WORDS[n - 1]})`; }
  return d;
};

// ---- fake Gemini: answers generateContent like the real API. Day 4's first answer has a wrong quote, to exercise a repair.
const asked = [];
let busy = 0; // calls to refuse with 429 (used-up quota); with one service that makes the workflow sleep, so the unit tests cover it
const fake = createServer((req, res) => {
  let body = '';
  req.on('data', (c) => { body += c; });
  req.on('end', () => {
    const b = JSON.parse(body), key = req.headers['x-goog-api-key'];
    asked.push({ url: req.url, key, turns: b.contents.length });
    const send = (status, j) => { res.writeHead(status, { 'content-type': 'application/json' }); res.end(JSON.stringify(j)); };
    if (key !== 'fake-key') return send(401, { error: { message: 'bad key' } });
    if (busy-- > 0) return send(429, { error: { message: 'Resource exhausted' } });
    const text = (t) => send(200, { candidates: [{ content: { parts: [{ text: t }] }, finishReason: 'STOP' }] });
    if (b.contents.length === 1) return text(/Say OK/.test(b.contents[0].parts[0].text) ? 'OK' : 'Day 1 … Day 7 plan.');
    const n = Number(b.contents[2].parts[0].text.match(/^Day (\d)/)[1]);
    const d = dayJson(n);
    if (n === 4 && b.contents.length === 3) d.questions[0].src[1] = 'The Taj Mahal stands in Delhi';
    text('```json\n' + JSON.stringify(d) + '\n```');
  });
});
await new Promise((ok) => fake.listen(8790, '127.0.0.1', ok));

const server = await start({ fresh: true, vars: { GEMINI_API_KEY: 'fake-key', GEMINI_BASE_URL: 'http://127.0.0.1:8790', AI_ORDER: 'gemini' } });
try {
  console.log(`✓ demo server up, ${await seed()} lessons loaded`);
  let cookie = '', csrf = '';
  const owner = async (path, body) => {
    const r = await fetch(API + '/admin/api/' + path, { method: body ? 'POST' : 'GET', headers: { 'content-type': 'application/json', cookie, 'x-csrf': csrf }, body: body && JSON.stringify(body) });
    if (r.headers.get('set-cookie')) cookie = r.headers.get('set-cookie').split(';')[0];
    const d = await r.json(); assert.ok(r.ok, path + ' ' + JSON.stringify(d)); return d;
  };
  csrf = (await owner('login', { password: secrets().ownerPassword })).csrf;
  const before = (await owner('units?chapter=history_culture')).length;

  const t = await owner('gen/test', {});
  assert.equal(t[0].name, 'gemini'); console.log('✓ Test AI services:', t.map((p) => `${p.name} ${p.ok ? 'works' : p.note}`).join('; '));
  const job = await owner('gen/jobs', { subject: 'gk', chapter: 'history_culture', titleEn: 'Monuments auto test', titleHi: 'स्मारक जाँच', rights: 'own', pages: '', concepts: [], pdf: { name: 'monuments.pdf', pages } });
  assert.ok(job.background, 'the workflow should run it in the background'); console.log('✓ job created and started in the background');
  let j, seen = new Set();
  for (let i = 0; i < 240; i++) {
    j = await owner('gen/jobs/' + job.id);
    if (!seen.has(j.stage)) { seen.add(j.stage); console.log(`  ${j.status} · ${j.stage}${j.error ? ' · ' + j.error : ''}`); }
    if (['ready', 'failed', 'cancelled'].includes(j.status)) break;
    await new Promise((ok) => setTimeout(ok, 1000));
  }
  assert.equal(j.status, 'ready', JSON.stringify({ status: j.status, stage: j.stage, error: j.error }));
  assert.deepEqual(j.report.map((r) => r.problems), Array(7).fill([]));
  assert.equal(j.report.find((r) => r.day === 4).tries, 2); console.log('✓ all 7 days pass; day 4 was repaired after one fix request');
  assert.equal((await owner('units?chapter=history_culture')).length, before); console.log('✓ nothing was saved as lessons or published');
  assert.ok(asked.every((a) => !a.url.includes('fake-key'))); console.log(`✓ ${asked.length} calls to the fake Gemini, key only in the header`);
  console.log('\nPASSED');
} finally {
  // --keep leaves the demo server and the fake Gemini running, to try the Create page by hand (Ctrl+C stops both).
  if (process.argv.includes('--keep')) { console.log(`Demo server: ${API}/admin/ (PIN in tools/weekpack-demo/.staging/secrets.json)`); process.on('SIGINT', () => { server.stop(); fake.close(); process.exit(0); }); }
  else { server.stop(); fake.close(); }
}

// Staging client: package -> validate -> stage -> publish, through the worker's own owner/studio APIs.
// Usage:
//   node stage.mjs baseline <catalog.json>          seed catalog, add Computer Awareness (no exam links), publish
//   node stage.mjs lessons <package-dir>            validate the demo package, upload both lessons, publish
//   node stage.mjs upload <lesson.json> <assetsdir> <subject> <chapter>   upload one lesson revision, publish
//   node stage.mjs status                           list staged lessons
//   node stage.mjs learner <name>                   create a staging learner and print its invite code
import { readFileSync, readdirSync } from 'node:fs';
import { join, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { spawnSync } from 'node:child_process';

const here = dirname(fileURLToPath(import.meta.url));
const BASE = 'http://127.0.0.1:8789';
const s = JSON.parse(readFileSync(join(here, 'secrets.json'), 'utf8'));
const PLACEMENT = {
  'Q-026': { subject: 'quant', chapter: 'percentage' },
  'demo.cpu-cache-hits-misses': { subject: 'computer', chapter: 'computer_memory' },
};

let cookie = '', csrf = '';
async function owner(path, method = 'GET', payload) {
  if (!cookie) {
    const r = await fetch(`${BASE}/admin/api/login`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ password: s.ownerPassword }) });
    if (!r.ok) throw new Error(`owner login ${r.status} ${await r.text()}`);
    cookie = r.headers.get('set-cookie').split(';')[0];
    csrf = (await r.json()).csrf;
  }
  const r = await fetch(`${BASE}${path}`, { method, headers: { cookie, 'x-csrf': csrf, 'content-type': 'application/json' }, body: payload ? JSON.stringify(payload) : undefined });
  const t = await r.text();
  if (!r.ok) throw new Error(`${method} ${path} -> ${r.status} ${t}`);
  return JSON.parse(t);
}
async function studio(path, payload) {
  const r = await fetch(`${BASE}${path}`, { method: 'POST', headers: { authorization: `Bearer ${s.studioKey}`, 'content-type': 'application/json' }, body: JSON.stringify(payload) });
  const t = await r.text();
  if (!r.ok) throw new Error(`${path} -> ${r.status} ${t}`);
  return JSON.parse(t);
}
async function uploadLesson(lessonPath, assetsDir, placement) {
  const lesson = JSON.parse(readFileSync(lessonPath, 'utf8'));
  const assets = {};
  for (const a of lesson.assets) assets[a.path] = readFileSync(join(assetsDir, a.path)).toString('base64');
  const r = await owner('/admin/api/lessons', 'POST', { lesson, assets, ...placement });
  console.log(`staged ${r.id} revision ${r.revision}: ${r.status}${r.problems.length ? ' — ' + r.problems.join('; ') : ''}`);
  if (r.status !== 'live') throw new Error('gate held the package');
}

const [cmd, ...args] = process.argv.slice(2);
if (cmd === 'baseline') {
  const cat = JSON.parse(readFileSync(args[0], 'utf8'));
  await studio('/studio/catalog/seed', { exams: cat.exams, subjects: cat.subjects, chapters: cat.chapters });
  console.log('publish (baseline):', JSON.stringify(await owner('/admin/api/publish', 'POST', {})));
  // Test-only catalog addition on this staging server: a Computer Awareness subject and one chapter with NO exam links,
  // so nothing from the lessons' proposed exam tags reaches exam-filtered views.
  await owner('/admin/api/subjects', 'POST', { id: 'computer', en: 'Computer Awareness', hi: 'कंप्यूटर जागरूकता', glyph: 'C', tone: 'teal' });
  await owner('/admin/api/chapters', 'POST', { id: 'computer_memory', subject: 'computer', en: 'Memory and cache', hi: 'मेमोरी और कैश', exams: [] });
  console.log('publish (catalog + Computer Awareness):', JSON.stringify(await owner('/admin/api/publish', 'POST', {})));
} else if (cmd === 'lessons') {
  const dir = args[0];
  const v = spawnSync(process.execPath, ['checks/validate.mjs'], { cwd: dir, encoding: 'utf8' });
  console.log(v.stdout.trim().split('\n').pop());
  if (v.status !== 0) { console.log(v.stdout); process.exit(1); }
  for (const d of ['lessons/q-026', 'lessons/cpu-cache']) {
    const id = JSON.parse(readFileSync(join(dir, d, 'lesson.json'), 'utf8')).concept_id;
    await uploadLesson(join(dir, d, 'lesson.json'), join(dir, d), PLACEMENT[id]);
  }
  console.log('publish:', JSON.stringify(await owner('/admin/api/publish', 'POST', {})));
} else if (cmd === 'upload') {
  const [lessonPath, assetsDir, subject, chapter] = args;
  await uploadLesson(lessonPath, assetsDir, { subject, chapter });
  console.log('publish:', JSON.stringify(await owner('/admin/api/publish', 'POST', {})));
} else if (cmd === 'status') {
  console.log(JSON.stringify((await owner('/admin/api/lessons')).map(({ gate, ...r }) => r), null, 1));
} else if (cmd === 'learner') {
  const r = await owner('/admin/api/learners', 'POST', { name: args[0] || 'Lesson test' });
  console.log(`learner ${r.id} invite ${r.code}`);
} else {
  console.log('unknown command'); process.exit(2);
}

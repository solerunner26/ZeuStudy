// Publishes the two v0.2 demo lessons to the LOCAL dev server through the Studio API.
// Usage: node publish-dev.mjs <project-root> <package-dir>
// Reads the Studio key from studio/.studio.env and never prints it.
import { readFileSync } from 'node:fs';
import { join } from 'node:path';

const [root, pkgDir] = process.argv.slice(2);
const env = readFileSync(join(root, 'studio', '.studio.env'), 'utf8');
const BASE = (env.match(/^ZEUSTUDY_API=(.+)$/m)?.[1] || 'http://127.0.0.1:8788').trim();
const KEY = env.match(/^ZEUSTUDY_STUDIO_KEY=(.+)$/m)?.[1]?.trim();
if (!KEY) throw new Error('Studio key not found in studio/.studio.env');
if (!/^http:\/\/(127\.0\.0\.1|localhost):8788$/.test(BASE)) throw new Error('Refusing: this script only publishes to the local dev server');

async function studio(path, payload) {
  const r = await fetch(BASE + path, { method: 'POST', headers: { authorization: `Bearer ${KEY}`, 'content-type': 'application/json' }, body: JSON.stringify(payload) });
  const t = await r.text();
  if (!r.ok) throw new Error(`${path} -> ${r.status} ${t}`);
  return JSON.parse(t);
}

// Computer Awareness subject with one chapter and NO exam links: proposed exam tags never reach exam views.
await studio('/studio/catalog/seed', { force: true, exams: [], subjects: [{ id: 'computer', en: 'Computer Awareness', hi: 'कंप्यूटर जागरूकता', glyph: 'C', tone: 'teal' }],
  chapters: [{ id: 'computer_memory', subject: 'computer', en: 'Memory and cache', hi: 'मेमोरी और कैश', exams: [] }] });
console.log('catalog: Computer Awareness / Memory and cache added (no exam links)');

const PLACEMENT = { 'Q-026': ['quant', 'percentage'], 'demo.cpu-cache-hits-misses': ['computer', 'computer_memory'] };
for (const d of ['lessons/q-026', 'lessons/cpu-cache']) {
  const lesson = JSON.parse(readFileSync(join(pkgDir, d, 'lesson.json'), 'utf8'));
  const assets = Object.fromEntries(lesson.assets.map((a) => [a.path, readFileSync(join(pkgDir, d, a.path)).toString('base64')]));
  const [subject, chapter] = PLACEMENT[lesson.concept_id];
  const r = await studio('/studio/lessons', { lesson, assets, subject, chapter });
  console.log(`${r.id} r${r.revision} -> ${r.status}${r.problems.length ? ': ' + r.problems.join('; ') : ''}`);
}
console.log('publish:', JSON.stringify(await studio('/studio/publish', {})));

// Checks upgraded lessons against the server gate (checkUnit) and against the lesson they replace.
//   node tools/upgrade/check.mjs [ids...]      (default: every file in tools/upgrade/out)
import { readFileSync, readdirSync, existsSync } from 'node:fs';
import { checkUnit } from '../../cloud/src/content.js';

const dir = new URL('./', import.meta.url);
const ids = process.argv.slice(2).length ? process.argv.slice(2) : readdirSync(new URL('out/', dir)).filter((f) => f.endsWith('.json')).map((f) => f.slice(0, -5));
let bad = 0;
for (const id of ids) {
  const file = new URL(`out/${id}.json`, dir);
  if (!existsSync(file)) { console.log(`✗ ${id}: no file`); bad++; continue; }
  let u;
  try { u = JSON.parse(readFileSync(file, 'utf8')); } catch (e) { console.log(`✗ ${id}: not valid JSON (${e.message})`); bad++; continue; }
  const p = checkUnit(u);
  const oldFile = new URL(`live/${id}.json`, dir);
  if (existsSync(oldFile)) {
    const old = JSON.parse(readFileSync(oldFile, 'utf8'));
    for (const k of ['id', 'subject', 'chapter']) if (u[k] !== old[k]) p.push(`${k} changed`);
    const keep = new Set(u.questions?.map((q) => q.id));
    for (const q of old.questions) if (!keep.has(q.id)) p.push(`old question ${q.id} was dropped (keep every old question id)`);
  }
  if (!u.concept) p.push('no concept');
  if (p.length) { bad++; console.log(`✗ ${id}\n  - ` + p.join('\n  - ')); }
  else console.log(`✓ ${id}: ${u.concept.en.examples.length} examples, ${u.worked.length} worked, ${u.questions.length} questions${u.concept.picture ? ', picture ' + u.concept.picture.type : ''}`);
}
console.log(bad ? `${bad} lesson(s) need fixing.` : 'All lessons pass.');
process.exit(bad ? 1 : 0);

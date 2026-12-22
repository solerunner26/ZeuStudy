// Spreads the correct answer over A–D in the NEW questions (old ones keep their order).
// Error-spotting questions keep their (A)(B)(C)(D) order. Deterministic: same file → same result.
import { readFileSync, writeFileSync, readdirSync } from 'node:fs';
const dir = new URL('./', import.meta.url);
let n = 0; const tally = [0, 0, 0, 0];
for (const f of readdirSync(new URL('out/', dir)).filter((f) => f.endsWith('.json'))) {
  const id = f.slice(0, -5), file = new URL(`out/${f}`, dir);
  const u = JSON.parse(readFileSync(file, 'utf8'));
  const old = new Set(JSON.parse(readFileSync(new URL(`live/${f}`, dir), 'utf8')).questions.map((q) => q.id));
  u.questions.forEach((q, i) => {
    const fixed = old.has(q.id) || q.en.options.length !== 4 || /^\(A\)/.test(q.en.options[0]) || q.en.options.some((o) => /^(No error|No improvement)/i.test(o));
    if (!fixed) {
      const target = [...id + q.id].reduce((a, c) => a + c.charCodeAt(0), i) % 4;
      for (const l of ['en', 'hi']) {
        const o = q[l].options, [right] = o.splice(q.answer, 1);
        o.splice(target, 0, right);
      }
      q.answer = target; n++;
    }
    tally[q.answer]++;
  });
  writeFileSync(file, JSON.stringify(u, null, 1));
}
console.log(`shuffled ${n} questions; answers by position A-D:`, tally.join(' / '));

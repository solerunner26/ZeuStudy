// node --test test/weekpack.test.mjs      The Create page's checks, against the example day and deliberate faults.
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { buildPack, evaluate, makePrompt, newPackId, packTail, readDays, fixRequest } from '../public/admin/weekpack.js';
import { checkUnit } from '../src/content.js';
import { withStorage } from '../src/storage.js';

const read = (p) => readFileSync(new URL(p, import.meta.url), 'utf8');
const job = JSON.parse(read('../../studio/weekpacks/wk01-monuments/job.json'));
const pages = Array.from({ length: 8 }, (_, i) => job.pages[i + 1].text);
const board = JSON.parse(read('../public/admin/india.json'));
const example = JSON.parse(read('../../studio/samples/day-example.json'));
/** Seven days from one example: each day's questions get their own words so they do not repeat. */
export const seven = () => Array.from({ length: 7 }, (_, i) => {
  const d = structuredClone(example), w = ['one', 'two', 'three', 'four', 'five', 'six', 'seven'][i];
  d.day = i + 1; d.title[0] += ` ${w}`;
  for (const q of d.questions) { q.q[0] += ` (${w})`; q.q[1] += ` (${w})`; }
  return d;
});
const build = (days, more = {}) => buildPack({ id: 'phxy12-test-abc123', days, pages, subject: 'gk', chapter: 'history_culture', title: ['Test pack', 'जाँच पैक'], source: 'Notes', rights: 'own', board, ...more });
const faults = (change, more) => { const d = seven(); change(d[0], d); return build(d, more).report[0].problems.join(' | '); };

test('seven clean days pass here and at the server gate, and repeat exactly', () => {
  const r = build(seven());
  assert.deepEqual(r.report.map((x) => x.problems), Array(7).fill([]));
  for (const u of r.units) { assert.deepEqual(checkUnit(u), []); assert.ok(u.day.minutes >= 30 && u.day.minutes <= 60); }
  assert.deepEqual(build(seven()).units, r.units);
  const q = r.units[0].questions[0];
  assert.equal(q.en.options[q.answer], 'Shah Jahan'); assert.equal(q.hi.options[q.answer], 'शाहजहाँ');
  const spread = [0, 1, 2, 3].map((i) => r.units.flatMap((u) => u.questions).filter((x) => x.answer === i).length);
  assert.ok(Math.min(...spread) > 10, 'answers are spread: ' + spread);
});
test('deliberate faults are caught', () => {
  assert.match(faults((d) => { d.questions[0].src[1] = 'The Taj Mahal stands in Delhi'; }), /question 1: the quote .* not in the PDF/);
  assert.match(faults((d) => { d.questions[0].calc = '2*3'; }), /is not 2\*3 = 6/);
  assert.match(faults((d) => { d.questions[6].o[0][1] = '1925'; }), /numbers differ/);
  assert.match(faults((d) => { d.questions[1].q = d.questions[0].q; }), /repeats question 1/);
  assert.match(faults((d) => { d.activity.targets[0].x = 80.5; }), /80.5 is not in the quoted words/);
  assert.match(faults((d) => { d.activity.board = 'globe'; }), /board must be/);
  assert.match(faults((d) => { d.truths[0].a = 'true'; }), /must be true or false/);
  assert.match(faults((d) => { d.terms = d.terms.slice(0, 3); }), /only 3 terms/);
  assert.match(faults((d) => { delete d.idea; }), /idea/);
  assert.match(faults((d) => { d.questions = null; }), /questions is missing/);
  assert.match(faults((d) => { d.idea[0] = pages[0].slice(0, 900); }, { rights: 'reference' }), /word for word/);
  assert.equal(build(seven().slice(0, 6)).report[6].problems[0], 'missing');
});
test('a wrong page number is corrected from the quote', () => {
  const d = seven(); d[0].questions[0].src[0] = 6;
  const r = build(d);
  assert.deepEqual(r.report[0].problems, []); assert.equal(r.moved, 1);
  assert.match(r.units[0].questions[0].en.why, /PDF page 1\)/);
});
test('later packs sort after earlier ones, and the longest id is accepted', () => {
  const a = newPackId(packTail('zzz', 'Z'), 1e12), b = newPackId(packTail('a', 'A'), 1.8e12);
  assert.ok(a < b);
  const id = newPackId(packTail('a_very_long_chapter_name_that_goes_on_and_on', 'T'));
  assert.deepEqual(checkUnit(build(seven(), { id }).units[0]), []);
});
test('a timeline works', () => {
  const t = (y, n, s) => ({ label: [n, n], clue: ['When?', 'कब?'], x: y, src: [1, s] });
  const act = { board: 'scale', bounds: [1550, 1950], ticks: [1550, 1650, 1750, 1850, 1950], unit: ['Year', 'वर्ष'], title: ['Timeline', 'समयरेखा'],
    targets: [t(1591, 'Charminar', 'Qutb Shah built it in 1591'), t(1632, 'Taj', 'Work began about 1632'), t(1924, 'Gateway', 'It was completed in 1924')] };
  const d = seven(); d[0].activity = act;
  const r = build(d);
  assert.deepEqual(r.report[0].problems, []); assert.deepEqual(checkUnit(r.units[0]), []);
});
test('replies are read however the tool wraps them', () => {
  const one = JSON.stringify(seven()[0]), all = JSON.stringify({ days: seven() }), fence = '`'.repeat(3);
  assert.equal(readDays(`Here is Day 1:\n${fence}json\n${one}\n${fence}\nDone {ok}`).days.length, 1);
  assert.equal(readDays('\uFEFF' + all).days.length, 7);
  assert.equal(readDays(seven().map((d) => JSON.stringify(d)).join('\n\n')).days.length, 7);
  assert.match(readDays(one.slice(0, 3000)).errors[0], /stops in the middle/);
  assert.match(readDays('{"day":1,"title":["a" "b"]}').errors[0], /not valid JSON/);
  assert.match(readDays('hello').errors[0], /no day/);
});
test('calculator is exact about what it accepts', () => {
  assert.equal(evaluate('250*20/100'), 50); assert.equal(evaluate('-(2+3)*4'), -20);
  for (const x of ['alert(1)', '2**3', '1/0', '(2', '', '5 5']) assert.throws(() => evaluate(x));
});
test('prompt names the choices', () => {
  const p = makePrompt({ subject: 'General knowledge', topic: 'History', concepts: ['Guptas'], pages: '3-9' });
  for (const x of ['TOPIC: History', 'Guptas', 'PAGES TO USE: 3-9', 'exactly 16', '\\n\\n']) assert.ok(p.includes(x), x);
  assert.match(fixRequest(2, ['x']), /Day 2/);
});
test('every topic in the syllabus file is a real chapter', () => {
  const ids = new Set(JSON.parse(read('../../app/src/main/assets/content/catalog.json')).chapters.map((c) => c.id));
  for (const k of Object.keys(JSON.parse(read('../public/admin/syllabus.json')))) assert.ok(ids.has(k), k);
});
test('KV stands in for R2', async () => {
  const m = new Map();
  const kv = { put: async (k, v, o) => void m.set(k, [v, o.metadata]), getWithMetadata: async (k) => (m.has(k) ? { value: new Response(m.get(k)[0]).body, metadata: m.get(k)[1] } : { value: null, metadata: null }) };
  const { PACKS, X } = withStorage({ PACKS_KV: kv, X: 1 });
  assert.equal(X, 1); assert.equal(await PACKS.get('a'), null); assert.equal(await PACKS.head('a'), null);
  await PACKS.put('a', 'hi', { customMetadata: { content: 'c' } });
  assert.equal((await PACKS.head('a')).customMetadata.content, 'c');
  assert.equal(await new Response((await PACKS.get('a')).body).text(), 'hi');
});

test('lesson format v2: the concept is taught before practice (docs/LESSON-FORMAT.md)', () => {
  const u = build(seven()).units[0];
  assert.ok(u.concept.en.why.length >= 80 && u.concept.hi.why.length >= 80);
  assert.equal(u.concept.en.examples.length, 3); assert.equal(u.concept.hi.examples[0].text, 'ताजमहल आगरा में सफ़ेद संगमरमर का मक़बरा है।');
  assert.equal(u.concept.picture.type, 'compare'); assert.equal(u.concept.picture.hi.left.title, 'मक़बरा');
  assert.equal(u.worked.length, 4); assert.equal(u.worked[1].hi.steps.length, 2);
  assert.equal(u.en.example[0], u.worked[0].en.problem, 'older apps still get the first worked example');
  assert.ok(u.questions.every((q) => [1, 2, 3].includes(q.level)));
  assert.match(faults((d) => { delete d.why; }), /why: English and Hindi/);
  assert.match(faults((d) => { d.worked = d.worked.slice(0, 2); }), /4 to 7 worked examples/);
  assert.match(faults((d) => { d.examples = d.examples.slice(0, 1); }), /examples: 3 to 5/);
  assert.match(faults((d) => { d.worked[1].steps[0][1] = 'दिल्ली के 5 स्मारक सोचिए।'; }), /worked example 2: the numbers differ/);
  assert.match(faults((d) => { delete d.questions[3].level; }), /question 4: "level"/);
  assert.match(faults((d) => { d.questions.forEach((q) => { q.level = 2; }); }), /easy \(level 1\) and hard/);
  assert.match(faults((d) => { d.picture.type = 'cloud'; }), /picture type/);
  // The server gate refuses broken v2 units even when they did not come from a pack.
  const bad = structuredClone(u); bad.worked = bad.worked.slice(0, 1);
  assert.match(checkUnit(bad).join(' | '), /worked: 4 to 7/);
  const noWhy = structuredClone(u); noWhy.concept.hi.why = '';
  assert.match(checkUnit(noWhy).join(' | '), /concept.why/);
  const parts = structuredClone(u);
  parts.concept.picture = { type: 'parts', en: { caption: 'Parts', parts: [{ text: 'The key', tag: 'subject' }, { text: 'is', tag: 'verb' }] },
    hi: { caption: 'भाग', parts: [{ text: 'चाबी', tag: 'कर्ता' }] } };
  assert.match(checkUnit(parts).join(' | '), /part counts differ/);
  const old = structuredClone(u); delete old.concept; delete old.worked; old.questions.forEach((q) => delete q.level);
  assert.deepEqual(checkUnit(old), [], 'older units without a concept are still accepted');
});

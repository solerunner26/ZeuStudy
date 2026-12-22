// CMS content: unit validation (the automated gate), syllabus catalog and signed publishing.
import { must, now, sha256, b64, bytes, parse, numbers, Problem, audit } from './util.js';
import { lessonReleases } from './lessons.js';

const LANGS = ['en', 'hi'];
const DEVANAGARI = /[ऀ-ॿ]/;
const PLACEHOLDER = /\b(todo|tbd|placeholder|lorem ipsum|coming soon|xxx)\b/i;

function filled(v, max) {
  return typeof v === 'string' && v.trim().length > 0 && v.length <= max && !PLACEHOLDER.test(v);
}

// Returns a list of problems. Empty list means the unit may be published.
export function checkUnit(u) {
  const p = [];
  const add = (cond, msg) => { if (!cond) p.push(msg); };
  add(u && typeof u === 'object', 'unit must be an object');
  if (!u || typeof u !== 'object') return p;
  add(/^[a-z0-9][a-z0-9_-]{2,80}$/.test(u.id || ''), 'id format');
  add(typeof u.subject === 'string' && typeof u.chapter === 'string', 'subject and chapter required');
  for (const lang of LANGS) {
    const w = u[lang] || {};
    add(filled(w.title, 120), `${lang}.title`);
    add(filled(w.idea, u.concept != null ? 2500 : 1200), `${lang}.idea`);
    add(Array.isArray(w.example) && w.example.length >= 1 && w.example.length <= 12 &&
      w.example.every((l) => filled(l, 400)), `${lang}.example lines`);
  }
  add(DEVANAGARI.test(u.hi?.idea || ''), 'hi.idea must be in Hindi');
  add(JSON.stringify(numbers((u.en?.example || []).join(' '))) === JSON.stringify(numbers((u.hi?.example || []).join(' '))),
    'example numbers differ between English and Hindi');
  const qs = u.questions;
  add(Array.isArray(qs) && qs.length >= 1 && qs.length <= 40, 'between 1 and 40 questions');
  const ids = new Set();
  for (const [n, q] of (Array.isArray(qs) ? qs : []).entries()) {
    const at = `question ${n + 1}`;
    add(/^[A-Za-z0-9_-]{2,80}$/.test(q.id || '') && !ids.has(q.id), `${at}: id missing or duplicated`);
    ids.add(q.id);
    const size = q.en?.options?.length;
    add(Number.isInteger(size) && size >= 2 && size <= 6, `${at}: 2 to 6 options`);
    add(Number.isInteger(q.answer) && q.answer >= 0 && q.answer < size, `${at}: answer index`);
    for (const lang of LANGS) {
      const w = q[lang] || {};
      add(filled(w.stem, 2500), `${at}: ${lang}.stem`);
      add(filled(w.why, 2000), `${at}: ${lang}.why`);
      add(filled(w.alternate, 1200), `${at}: ${lang}.alternate`);
      add(filled(w.hint, 1200), `${at}: ${lang}.hint`);
      add(Array.isArray(w.options) && w.options.length === size && w.options.every((o) => filled(o, 300)),
        `${at}: ${lang}.options`);
      add(new Set((w.options || []).map((o) => String(o).trim().toLowerCase())).size === size, `${at}: ${lang} options repeat`);
    }
    for (let i = 0; i < (size || 0); i++) {
      add(JSON.stringify(numbers(q.en.options[i])) === JSON.stringify(numbers(q.hi?.options?.[i] ?? '')),
        `${at}: option ${i + 1} numbers differ between languages`);
    }
    add(JSON.stringify(numbers(q.en?.stem || '')) === JSON.stringify(numbers(q.hi?.stem || '')),
      `${at}: stem numbers differ between languages`);
    if (q.visual) {
      const v = q.visual;
      add(['bar', 'table', 'pie', 'line'].includes(v.type), `${at}: visual type`);
      add(Array.isArray(v.values) && v.values.length >= 1 && v.values.length <= 12 && v.values.every((x) => typeof x === 'number'),
        `${at}: visual values`);
      add(Array.isArray(v.en) && Array.isArray(v.hi) && v.en.length === v.values.length && v.hi.length === v.values.length,
        `${at}: visual labels`);
    }
  }
  checkExtras(u, add);
  checkConcept(u, add);
  checkDay(u, add);
  return p;
}

// Lesson format v2 (docs/LESSON-FORMAT.md): the concept is taught before practice.
const sameNums = (a, b) => JSON.stringify(numbers(a ?? '')) === JSON.stringify(numbers(b ?? ''));
const both = (x, f) => LANGS.every((l) => f(x?.[l], l));
const items = (v, lo, hi) => Array.isArray(v) && v.length >= lo && v.length <= hi;

function checkConcept(u, add) {
  const qs = Array.isArray(u.questions) ? u.questions : [];
  qs.forEach((q, i) => { if (q.level != null) add([1, 2, 3].includes(q.level), `question ${i + 1}: level must be 1, 2 or 3`); });
  if (u.concept == null) {
    add(u.worked == null, 'worked examples need a concept');
    return;
  }
  const c = u.concept;
  add(typeof c === 'object', 'concept must be an object');
  add(LANGS.every((l) => (u[l]?.idea || '').length >= 300), 'concept: the explanation (idea) needs at least 300 characters');
  add(both(c, (w) => filled(w?.why, 700) && w.why.length >= 80), 'concept.why: 80 to 700 characters in both languages');
  add(DEVANAGARI.test(c.hi?.why || ''), 'concept.hi.why must be in Hindi');
  const pairs = (key, lo, hi) => {
    add(both(c, (w) => items(w?.[key], lo, hi) && w[key].every((e) => filled(e?.text, 400) && filled(e?.note, 500))),
      `concept.${key}: ${lo} to ${hi} items, each with text and note, in both languages`);
    add(c.en?.[key]?.length === c.hi?.[key]?.length, `concept.${key}: English and Hindi have different counts`);
    (c.en?.[key] || []).forEach((e, i) => add(sameNums(e?.text, c.hi?.[key]?.[i]?.text), `concept.${key} ${i + 1}: numbers differ between languages`));
  };
  pairs('examples', 3, 5);
  if (c.en?.exceptions != null || c.hi?.exceptions != null) pairs('exceptions', 0, 3);
  if (c.picture != null) checkPicture(c.picture, add);
  const w = u.worked;
  add(items(w, 4, 7), 'worked: 4 to 7 worked examples');
  (Array.isArray(w) ? w : []).forEach((x, i) => {
    const at = `worked ${i + 1}`;
    add(both(x, (s) => filled(s?.problem, 600) && filled(s?.answer, 400) && items(s?.steps, 1, 6) && s.steps.every((t) => filled(t, 400))),
      `${at}: problem, 1 to 6 steps and answer in both languages`);
    add(x?.en?.steps?.length === x?.hi?.steps?.length, `${at}: English and Hindi have different step counts`);
    add(sameNums([x?.en?.problem, ...(x?.en?.steps || []), x?.en?.answer].join(' '), [x?.hi?.problem, ...(x?.hi?.steps || []), x?.hi?.answer].join(' ')),
      `${at}: numbers differ between languages`);
  });
  add(qs.length >= 5, 'a concept lesson needs at least 5 questions');
  add(qs.every((q) => [1, 2, 3].includes(q.level)), 'every question needs a level (1 easy, 2 medium, 3 hard)');
  add(qs.some((q) => q.level === 1) && qs.some((q) => q.level === 3), 'questions need at least one easy (1) and one hard (3)');
}

function checkPicture(pic, add) {
  const t = pic.type;
  add(['parts', 'flow', 'compare'].includes(t), 'picture type must be parts, flow or compare');
  add(both(pic, (w) => filled(w?.caption, 200)), 'picture caption in both languages');
  if (t === 'parts') {
    add(both(pic, (w) => items(w?.parts, 2, 6) && w.parts.every((x) => filled(x?.text, 80) && filled(x?.tag, 60))), 'picture: 2 to 6 parts with text and tag');
    add(pic.en?.parts?.length === pic.hi?.parts?.length, 'picture: part counts differ between languages');
  } else if (t === 'flow') {
    add(both(pic, (w) => items(w?.steps, 2, 6) && w.steps.every((x) => filled(x, 200))), 'picture: 2 to 6 steps');
    add(pic.en?.steps?.length === pic.hi?.steps?.length, 'picture: step counts differ between languages');
  } else if (t === 'compare') {
    add(both(pic, (w) => ['left', 'right'].every((k) => filled(w?.[k]?.title, 60) && items(w?.[k]?.items, 1, 5) && w[k].items.every((x) => filled(x, 200)))),
      'picture: left and right each need a title and 1 to 5 items');
    add(['left', 'right'].every((k) => pic.en?.[k]?.items?.length === pic.hi?.[k]?.items?.length), 'picture: item counts differ between languages');
  }
}

// Optional lesson parts: video, tricks, summary, flashcards and games. Same text must exist in both languages.
function pairOk(x, keys, max = 600) {
  return x && LANGS.every((l) => keys.every((k) => filled(x[l]?.[k], max)));
}
function checkExtras(u, add) {
  if (u.video != null) {
    add(typeof u.video === 'object', 'video must be an object');
    for (const [lang, v] of Object.entries(u.video || {})) {
      add(LANGS.includes(lang), 'video language');
      add(v && /^[A-Za-z0-9_-]{11}$/.test(v.id || ''), `video.${lang}.id must be an 11-character YouTube id`);
      add(filled(v?.title, 200), `video.${lang}.title`);
    }
  }
  if (u.tricks != null) {
    add(Array.isArray(u.tricks) && u.tricks.length <= 4, 'up to 4 tricks');
    (u.tricks || []).forEach((t, i) => {
      add(pairOk(t, ['name', 'steps', 'why', 'fails']), `trick ${i + 1}: name, steps, why and when-it-fails in both languages`);
      add(JSON.stringify(numbers(t.en?.steps ?? '')) === JSON.stringify(numbers(t.hi?.steps ?? '')), `trick ${i + 1}: numbers differ between languages`);
    });
  }
  if (u.summary != null) {
    add(LANGS.every((l) => Array.isArray(u.summary[l]) && u.summary[l].length >= 2 && u.summary[l].length <= 6 &&
      u.summary[l].every((s) => filled(s, 300))), 'summary needs 2-6 points in both languages');
    add(u.summary.en?.length === u.summary.hi?.length, 'summary point counts differ');
  }
  if (u.cards != null) {
    add(Array.isArray(u.cards) && u.cards.length >= 3 && u.cards.length <= 12, 'flashcards: 3 to 12');
    (u.cards || []).forEach((c, i) => add(pairOk(c, ['front', 'back'], 300), `flashcard ${i + 1}: front and back in both languages`));
  }
  if (u.pairs != null) {
    add(Array.isArray(u.pairs) && u.pairs.length >= 3 && u.pairs.length <= 6, 'match game: 3 to 6 pairs');
    (u.pairs || []).forEach((c, i) => add(pairOk(c, ['left', 'right'], 120), `match pair ${i + 1}: both sides in both languages`));
    const lefts = (u.pairs || []).map((x) => String(x.en?.right).trim().toLowerCase());
    add(new Set(lefts).size === lefts.length, 'match game answers repeat');
  }
  if (u.truths != null) {
    add(Array.isArray(u.truths) && u.truths.length >= 3 && u.truths.length <= 10, 'true/false sprint: 3 to 10 statements');
    (u.truths || []).forEach((c, i) => {
      add(typeof c.answer === 'boolean' && pairOk(c, ['statement', 'why'], 300), `true/false ${i + 1}: statement, answer and why`);
      add(JSON.stringify(numbers(c.en?.statement ?? '')) === JSON.stringify(numbers(c.hi?.statement ?? '')), `true/false ${i + 1}: numbers differ`);
    });
  }
}

// Weekly packs: which day a lesson belongs to, and one "place it on the board" activity (map or scale).
function checkDay(u, add) {
  if (u.day != null) {
    const d = u.day;
    add(/^[a-z0-9][a-z0-9-]{2,40}$/.test(d.pack || ''), 'day.pack id');
    add(Number.isInteger(d.n) && Number.isInteger(d.of) && d.of >= 1 && d.of <= 14 && d.n >= 1 && d.n <= d.of, 'day number');
    add(Number.isInteger(d.minutes) && d.minutes >= 5 && d.minutes <= 120, 'day minutes');
    add(LANGS.every((l) => filled(d[l], 120)), 'day pack title in both languages');
  }
  if (u.activity == null) return;
  const a = u.activity, b = a.board || {};
  const num = (x) => typeof x === 'number' && Number.isFinite(x);
  add(a.type === 'place' && a.v === 1, 'activity type');
  add(LANGS.every((l) => filled(a[l], 120) && filled(b[l], 200)), 'activity title and board note in both languages');
  const map = b.kind === 'map';
  add(map || b.kind === 'scale', 'activity board kind');
  const r = Array.isArray(b.bounds) ? b.bounds : [];
  add(r.length === (map ? 4 : 2) && r.every(num) && (map ? r[0] < r[2] && r[1] < r[3] : r[0] < r[1]), 'activity bounds');
  if (map) add(Array.isArray(b.outline) && b.outline.length >= 3 && b.outline.length <= 400 &&
    b.outline.every((p) => Array.isArray(p) && p.length === 2 && p.every(num)), 'activity outline');
  else add(Array.isArray(b.ticks) && b.ticks.length >= 2 && b.ticks.length <= 12 && b.ticks.every(num), 'activity ticks');
  const t = Array.isArray(a.targets) ? a.targets : [];
  add(t.length >= 3 && t.length <= 8 && new Set(t.map((x) => x?.id)).size === t.length, 'activity: 3 to 8 different places');
  for (const x of t) {
    add(num(x?.x) && num(x?.y) && (map ? x.x >= r[0] && x.x <= r[2] && x.y >= r[1] && x.y <= r[3] : x.x >= r[0] && x.x <= r[1]),
      `activity place ${x?.id}: outside the board`);
    add(LANGS.every((l) => filled(x?.[l]?.label, 60) && filled(x?.[l]?.clue, 160)), `activity place ${x?.id}: label and clue in both languages`);
  }
}

export async function catalog(env) {
  const [exams, subjects, chapters, links, version] = await Promise.all([
    env.DB.prepare('SELECT * FROM exam WHERE active=1 ORDER BY ord').all(),
    env.DB.prepare('SELECT * FROM subject ORDER BY ord').all(),
    env.DB.prepare('SELECT * FROM chapter ORDER BY ord').all(),
    env.DB.prepare('SELECT * FROM exam_chapter').all(),
    env.DB.prepare("SELECT version FROM pack WHERE series='catalog'").first(),
  ]);
  const byChapter = {};
  for (const l of links.results) (byChapter[l.chapter] ||= []).push(l.exam);
  const chapterList = chapters.results.map((c) => ({ id: c.id, subject: c.subject, en: c.en, hi: c.hi, order: c.ord,
    exams: (byChapter[c.id] || []).sort() }));
  const examList = exams.results.map((e) => {
    const subjects = [];
    for (const c of chapterList) if (c.exams.includes(e.id) && !subjects.includes(c.subject)) subjects.push(c.subject);
    return { id: e.id, en: e.en, hi: e.hi, detail_en: e.detail_en, detail_hi: e.detail_hi, order: e.ord,
      mock: parse(e.mock, {}), subjects };
  });
  return {
    format: 2,
    version: version?.version ?? 0,
    exams: examList,
    subjects: subjects.results.map((s) => ({ id: s.id, en: s.en, hi: s.hi, glyph: s.glyph, tone: s.tone, order: s.ord })),
    chapters: chapterList,
  };
}

async function importKey(env) {
  must(env.PACK_SIGNING_KEY, 'Pack signing key is not configured', 503);
  const jwk = JSON.parse(env.PACK_SIGNING_KEY);
  return crypto.subtle.importKey('jwk', jwk, { name: 'ECDSA', namedCurve: 'P-256' }, false, ['sign']);
}

// Rebuild packs from live units. A series gets a new version only when its bytes change.
/** Students waiting on a video pack hear about it on their next sync, once that pack is published. */
async function readyVideoRequests(env, t) {
  await env.DB.prepare(`UPDATE video_request SET state='ready', detail='', updated=? WHERE state='working'
    AND unit IN (SELECT id FROM unit WHERE status='live')`).bind(t).run();
}

export async function publish(env, actor = 'system') {
  const key = await importKey(env);
  const t = now();
  const current = Object.fromEntries((await env.DB.prepare('SELECT * FROM pack').all()).results.map((r) => [r.series, r]));
  const changes = [];
  const cat = await catalog(env);
  const outputs = [['catalog', { ...cat, version: undefined }, 0]];
  const subjects = (await env.DB.prepare("SELECT DISTINCT subject FROM unit WHERE status='live'").all()).results.map((r) => r.subject);
  for (const series of new Set([...subjects, ...Object.keys(current).filter((s) => s !== 'catalog')])) {
    const rows = (await env.DB.prepare("SELECT body, version, chapter, ord FROM unit WHERE subject=? AND status='live' ORDER BY ord, id")
      .bind(series).all()).results;
    const units = rows.map((r) => ({ ...parse(r.body, {}), version: r.version, chapter: r.chapter, order: r.ord }));
    outputs.push([series, { format: 2, series, units }, units.length]);
  }
  for (const [series, content, count] of outputs) {
    const draft = JSON.stringify(content);
    const digestBefore = await sha256(draft);
    const prev = current[series];
    if (prev && prev.units === count && (await env.PACKS.head(`packs/${series}/${prev.version}.json`))?.customMetadata?.content === digestBefore) continue;
    const version = (prev?.version ?? 0) + 1;
    const payload = JSON.stringify({ ...content, version });
    const hash = await sha256(payload);
    await env.PACKS.put(`packs/${series}/${version}.json`, payload, {
      httpMetadata: { contentType: 'application/json' }, customMetadata: { content: digestBefore, sha256: hash },
    });
    await env.DB.prepare('INSERT OR REPLACE INTO pack VALUES (?,?,?,?,?,?)')
      .bind(series, version, hash, bytes(payload).length, count, t).run();
    changes.push(`${series} v${version}`);
  }
  const packs = (await env.DB.prepare('SELECT * FROM pack ORDER BY series').all()).results;
  const withdrawn = (await env.DB.prepare("SELECT id FROM unit WHERE status='withdrawn' ORDER BY id").all()).results.map((r) => r.id);
  const prevManifest = parse((await env.DB.prepare("SELECT v FROM setting WHERE k='manifest'").first())?.v, { version: 0 });
  // Typed-block lesson packages ride in the same signed manifest. Their withdrawals join the shared withdrawn list.
  const lr = await lessonReleases(env);
  const content = { packs: packs.map((p) => [p.series, p.version, p.sha256]), withdrawn,
    lessons: lr.lessons.map((l) => [l.id, l.revision, l.sha256]), lessonsWithdrawn: lr.withdrawn };
  if (changes.length === 0 && JSON.stringify(prevManifest.content) === JSON.stringify(content)) {
    await env.DB.prepare("DELETE FROM setting WHERE k='dirty'").run();
    await readyVideoRequests(env, t);
    return { changed: [], version: prevManifest.version };
  }
  const manifest = {
    format: 2,
    version: prevManifest.version + 1,
    issued: new Date(t * 1000).toISOString(),
    catalog: packs.filter((p) => p.series === 'catalog').map((p) => ({ version: p.version, sha256: p.sha256, bytes: p.bytes }))[0],
    series: packs.filter((p) => p.series !== 'catalog')
      .map((p) => ({ id: p.series, version: p.version, sha256: p.sha256, bytes: p.bytes, units: p.units })),
    withdrawn: [...withdrawn, ...lr.withdrawn],
    lessons: lr.lessons,
  };
  const text = JSON.stringify(manifest);
  const sig = await crypto.subtle.sign({ name: 'ECDSA', hash: 'SHA-256' }, key, bytes(text));
  const signed = JSON.stringify({ manifest: text, sig: b64(sig) });
  await env.PACKS.put('manifest.json', signed, { httpMetadata: { contentType: 'application/json' } });
  await env.DB.batch([
    env.DB.prepare("INSERT OR REPLACE INTO setting VALUES ('manifest', ?)").bind(JSON.stringify({ version: manifest.version, content })),
    env.DB.prepare("DELETE FROM setting WHERE k='dirty'"),
  ]);
  await readyVideoRequests(env, t);
  await audit(env, actor, 'publish', changes.join(', ') || 'withdrawals');
  return { changed: changes, version: manifest.version };
}

export async function manifestVersion(env) {
  return parse((await env.DB.prepare("SELECT v FROM setting WHERE k='manifest'").first())?.v, { version: 0 }).version;
}

export async function markDirty(env) {
  await env.DB.prepare("INSERT OR REPLACE INTO setting VALUES ('dirty','1')").run();
}

// Insert or update one unit. Gate failures hold the unit for the owner instead of publishing it.
export async function saveUnit(env, unit, { status, source = null, pageRef = null, actor }) {
  const problems = checkUnit(unit);
  const chapter = await env.DB.prepare('SELECT subject FROM chapter WHERE id=?').bind(unit.chapter ?? '').first();
  if (!chapter) problems.push('unknown chapter');
  else if (chapter.subject !== unit.subject) problems.push('chapter belongs to another subject');
  if (problems.length && status === 'live') status = 'held';
  if (problems.length && !unit?.id) throw new Problem(problems.join('; '));
  const old = await env.DB.prepare('SELECT version, body, ord, status FROM unit WHERE id=?').bind(unit.id).first();
  const { version: _v, order: _o, status: _s, ...clean } = unit;
  const bodyText = JSON.stringify(clean);
  const changed = !old || old.body !== bodyText;
  const version = old ? old.version + (changed ? 1 : 0) : 1;
  let ord = Number.isInteger(unit.order) ? unit.order : old?.ord;
  if (!Number.isInteger(ord)) {
    ord = ((await env.DB.prepare('SELECT max(ord) m FROM unit WHERE subject=?').bind(unit.subject).first())?.m ?? 0) + 1;
  }
  const gate = JSON.stringify({ problems, checked: now() });
  await env.DB.prepare(`INSERT INTO unit (id, subject, chapter, ord, version, status, body, source, page_ref, gate, updated)
    VALUES (?,?,?,?,?,?,?,?,?,?,?)
    ON CONFLICT(id) DO UPDATE SET subject=excluded.subject, chapter=excluded.chapter, ord=excluded.ord, version=excluded.version,
      status=excluded.status, body=excluded.body, source=coalesce(excluded.source, unit.source),
      page_ref=coalesce(excluded.page_ref, unit.page_ref), gate=excluded.gate, updated=excluded.updated`)
    .bind(unit.id, unit.subject, unit.chapter, ord, version, status, bodyText, source, pageRef, gate, now()).run();
  if (status === 'live' || old?.status === 'live') await markDirty(env);
  await audit(env, actor, `unit-${status}`, unit.id);
  return { id: unit.id, version, status, problems };
}

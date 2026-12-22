// Typed-block lesson packages (schema_version 1): server gate, owner upload and student downloads.
// Packages travel through the same signed manifest as unit packs (see publish() in content.js).
import { must, now, sha256, unb64, parse, audit, ident, Problem } from './util.js';
import { markDirty } from './content.js';

const LANGS = ['en', 'hi'];
const BLOCK_TYPES = new Set(['text', 'steps', 'calc', 'table', 'image', 'prediction', 'recap_offer', 'deeper_offer', 'interaction']);
const RENDERERS = new Set(['successive_change_explorer', 'cache_path_sim']);
const UNSAFE = /<\s*\/?\s*[a-z!]|javascript:|on[a-z]+\s*=|https?:\/\/|data:[a-z]+\/|base64|style\s*=/i;
const MAX_ASSET = 1_000_000;

function* strings(v, path = '') {
  if (typeof v === 'string') yield [path, v];
  else if (Array.isArray(v)) for (let i = 0; i < v.length; i++) yield* strings(v[i], `${path}[${i}]`);
  else if (v && typeof v === 'object') for (const [k, x] of Object.entries(v)) yield* strings(x, path ? `${path}.${k}` : k);
}
function* localized(v, path = '') {
  if (Array.isArray(v)) { for (let i = 0; i < v.length; i++) yield* localized(v[i], `${path}[${i}]`); return; }
  if (v && typeof v === 'object') {
    if (typeof v.en === 'string' && 'hi' in v) { yield [path, v]; return; }
    for (const [k, x] of Object.entries(v)) yield* localized(x, path ? `${path}.${k}` : k);
  }
}
const numbers = (s) => (s.match(/\d+(?:\.\d+)?/g) || []).sort().join(',');

/** Returns a list of problems; empty means the package may go live. assetDigests: { path: sha256 } of the uploaded files. */
export function checkLesson(pkg, assetDigests, { allowDemo = false } = {}) {
  const p = [];
  const add = (ok, msg) => { if (!ok) p.push(msg); };
  add(pkg && typeof pkg === 'object' && !Array.isArray(pkg), 'package must be an object');
  if (!pkg || typeof pkg !== 'object') return p;
  add(pkg.schema_version === 1, 'schema_version must be 1');
  add(typeof pkg.concept_id === 'string' && /^[A-Za-z0-9][A-Za-z0-9._-]{1,80}$/.test(pkg.concept_id), 'concept_id format');
  add(Number.isInteger(pkg.revision) && pkg.revision >= 1, 'revision must be a positive integer');
  add(JSON.stringify(pkg.locales) === JSON.stringify(LANGS), 'locales must be ["en","hi"]');
  if (pkg.status === 'demo_unpublished') add(allowDemo, 'demo packages are allowed only on a staging server');
  for (const k of ['title', 'outcome']) add(pkg[k] && pkg[k].en && pkg[k].hi, `${k} needs English and Hindi`);
  add(Array.isArray(pkg.variants) && pkg.variants.length >= 1, 'at least one variant');
  add((pkg.variants || []).filter((v) => v.kind === 'primary').length === 1, 'exactly one primary variant');
  add(Array.isArray(pkg.prerequisites) && pkg.prerequisites.length === 0, 'no mandatory prerequisites');
  const containers = [...(pkg.variants || []), ...(pkg.recaps || []), ...(pkg.deeper || [])];
  const ids = new Set();
  const assetIds = new Map((pkg.assets || []).map((a) => [a.id, a]));
  for (const c of containers) {
    add(Array.isArray(c.blocks) && c.blocks.length > 0, `container ${c.id}: blocks`);
    const own = new Set((c.blocks || []).map((b) => b.id));
    for (const b of c.blocks || []) {
      add(typeof b.id === 'string' && !ids.has(b.id), `block id ${b.id} missing or duplicated`);
      ids.add(b.id);
      add(BLOCK_TYPES.has(b.type), `block ${b.id}: unsupported type ${b.type}`);
      if (b.type === 'image') add(assetIds.has(b.asset_id), `block ${b.id}: unknown asset`);
      if (b.type === 'recap_offer') add((pkg.recaps || []).some((r) => r.id === b.recap_id), `block ${b.id}: unknown recap`);
      if (b.type === 'deeper_offer') add((pkg.deeper || []).some((g) => g.id === b.deeper_id), `block ${b.id}: unknown deeper section`);
      if (b.type === 'interaction') {
        add(RENDERERS.has(b.renderer), `block ${b.id}: unknown renderer`);
        add(Array.isArray(b.static_fallback_block_ids) && b.static_fallback_block_ids.length > 0 &&
          b.static_fallback_block_ids.every((f) => own.has(f)), `block ${b.id}: static fallback must be in the same section`);
      }
    }
  }
  for (const [path, loc] of localized(pkg)) {
    add(loc.en.trim() && typeof loc.hi === 'string' && loc.hi.trim(), `${path}: English and Hindi required`);
    add(numbers(loc.en) === numbers(loc.hi || ''), `${path}: numbers differ between languages`);
  }
  for (const [path, s] of strings(pkg)) add(!UNSAFE.test(s), `${path}: markup, link or script is not allowed`);
  for (const a of pkg.assets || []) {
    add(/^assets\/[a-z0-9-]+\.png$/.test(a.path || '') && a.mime === 'image/png', `asset ${a.id}: PNG under assets/`);
    add(assetDigests[a.path] === a.sha256, `asset ${a.id}: uploaded file does not match its SHA-256`);
  }
  return p;
}

// Owner upload: { lesson, subject, chapter, assets: { "assets/x.png": base64 } }.
export async function saveLesson(env, b, actor = 'owner') {
  const pkg = b.lesson;
  must(pkg && typeof pkg === 'object', 'lesson is required');
  const subject = ident(b.subject, 40);
  const chapter = ident(b.chapter, 60);
  const ch = await env.DB.prepare('SELECT subject FROM chapter WHERE id=?').bind(chapter).first();
  must(ch, 'Unknown chapter');
  must(ch.subject === subject, 'Chapter belongs to another subject');
  const files = {};
  for (const [path, data] of Object.entries(b.assets || {})) {
    must(typeof data === 'string', 'asset data');
    const raw = unb64(data);
    must(raw.length > 0 && raw.length <= MAX_ASSET, 'asset size');
    files[path] = { raw, sha: await sha256(raw) };
  }
  const problems = checkLesson(pkg, Object.fromEntries(Object.entries(files).map(([k, v]) => [k, v.sha])),
    { allowDemo: env.ALLOW_DEMO_LESSONS === '1' });
  const old = await env.DB.prepare('SELECT revision FROM lesson_pkg WHERE concept_id=?').bind(pkg.concept_id ?? '').first();
  if (old && Number.isInteger(pkg.revision)) {
    if (pkg.revision < old.revision) problems.push(`revision ${pkg.revision} is older than the saved revision ${old.revision}`);
  }
  must(typeof pkg.concept_id === 'string', problems.join('; ') || 'concept_id required');
  const status = problems.length ? 'held' : 'live';
  const body = JSON.stringify(pkg);
  const assets = [];
  for (const a of pkg.assets || []) {
    const f = files[a.path];
    if (!f) continue;
    await env.PACKS.put(`assets/${f.sha}`, f.raw, { httpMetadata: { contentType: 'image/png' } });
    assets.push({ path: a.path, sha256: f.sha, bytes: f.raw.length, mime: 'image/png' });
  }
  await env.DB.prepare(`INSERT INTO lesson_pkg (concept_id, revision, status, subject, chapter, body, sha256, assets, gate, updated)
    VALUES (?,?,?,?,?,?,?,?,?,?) ON CONFLICT(concept_id) DO UPDATE SET revision=excluded.revision, status=excluded.status,
    subject=excluded.subject, chapter=excluded.chapter, body=excluded.body, sha256=excluded.sha256, assets=excluded.assets,
    gate=excluded.gate, updated=excluded.updated`)
    .bind(pkg.concept_id, pkg.revision ?? 0, status, subject, chapter, body, await sha256(body), JSON.stringify(assets),
      JSON.stringify({ problems, checked: now() }), now()).run();
  if (status === 'live') await markDirty(env);
  await audit(env, actor, `lesson-${status}`, pkg.concept_id);
  return { id: pkg.concept_id, revision: pkg.revision, status, problems };
}

export async function setLessonStatus(env, id, status, actor = 'owner') {
  must(['live', 'held', 'withdrawn'].includes(status), 'Unknown status');
  const row = await env.DB.prepare('SELECT gate FROM lesson_pkg WHERE concept_id=?').bind(id).first();
  must(row, 'Not found', 404);
  if (status === 'live') must(parse(row.gate, { problems: [] }).problems.length === 0, 'This package failed its checks');
  await env.DB.prepare('UPDATE lesson_pkg SET status=?, updated=? WHERE concept_id=?').bind(status, now(), id).run();
  await markDirty(env);
  await audit(env, actor, `lesson-${status}`, id);
  return { id, status };
}

/** Live packages for the manifest; writes each exact payload to storage once. */
export async function lessonReleases(env) {
  const rows = (await env.DB.prepare("SELECT * FROM lesson_pkg WHERE status='live' ORDER BY concept_id").all()).results;
  const out = [];
  for (const r of rows) {
    const key = `lessons/${encodeURIComponent(r.concept_id)}/${r.revision}.json`;
    const head = await env.PACKS.head(key);
    if (head?.customMetadata?.sha256 !== r.sha256) {
      await env.PACKS.put(key, r.body, { httpMetadata: { contentType: 'application/json' }, customMetadata: { sha256: r.sha256 } });
    }
    out.push({ id: r.concept_id, revision: r.revision, sha256: r.sha256, bytes: new TextEncoder().encode(r.body).length,
      subject: r.subject, chapter: r.chapter, assets: parse(r.assets, []) });
  }
  const withdrawn = (await env.DB.prepare("SELECT concept_id FROM lesson_pkg WHERE status='withdrawn' ORDER BY concept_id").all())
    .results.map((r) => r.concept_id);
  return { lessons: out, withdrawn };
}

export async function lessonFile(env, id, revision) {
  must(/^[A-Za-z0-9][A-Za-z0-9._-]{1,80}$/.test(id) && /^\d{1,6}$/.test(revision), 'Not found', 404);
  const obj = await env.PACKS.get(`lessons/${encodeURIComponent(id)}/${revision}.json`);
  must(obj, 'Not found', 404);
  return new Response(obj.body, { headers: { 'content-type': 'application/json', 'cache-control': 'private, max-age=86400' } });
}

export async function assetFile(env, digest) {
  must(/^[0-9a-f]{64}$/.test(digest), 'Not found', 404);
  const obj = await env.PACKS.get(`assets/${digest}`);
  must(obj, 'Not found', 404);
  return new Response(obj.body, { headers: { 'content-type': 'image/png', 'cache-control': 'private, max-age=31536000, immutable' } });
}

export { Problem };

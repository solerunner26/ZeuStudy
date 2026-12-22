// Upload corrected DI units to the LOCAL dev server via the Studio API, publish, then copy the exact published
// di pack into the APK's bundled content and update the bundled manifest entry.
// Usage: node push_di.mjs <project-root> <fixed-units.json>
import { readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { spawnSync } from 'node:child_process';
import { createHash } from 'node:crypto';

const [root, unitsPath] = process.argv.slice(2);
const env = readFileSync(join(root, 'studio', '.studio.env'), 'utf8');
const KEY = env.match(/^ZEUSTUDY_STUDIO_KEY=(.+)$/m)[1].trim();
const BASE = 'http://127.0.0.1:8788';
const post = async (p, b) => { const r = await fetch(BASE + p, { method: 'POST', headers: { authorization: `Bearer ${KEY}`, 'content-type': 'application/json' }, body: JSON.stringify(b) }); const t = await r.text(); if (!r.ok) throw new Error(`${p} ${r.status} ${t}`); return JSON.parse(t); };

const units = JSON.parse(readFileSync(unitsPath, 'utf8'));
const res = await post('/studio/units', { seed: true, units: units.map((u) => ({ unit: u })) });
const bad = res.results.filter((r) => r.status !== 'live' || r.problems.length);
console.log(`uploaded ${res.results.length} DI units; versions ${[...new Set(res.results.map((r) => r.version))].join(',')}; problems ${bad.length}`);
if (bad.length) { console.log(JSON.stringify(bad.slice(0, 3))); process.exit(1); }
const pub = await post('/studio/publish', {});
console.log('publish:', JSON.stringify(pub));
const di = pub.changed.find((c) => c.startsWith('di v'));
if (!di) throw new Error('di pack did not change');
const version = Number(di.slice(4));
const tmp = join(root, 'cloud', `.di-${version}.json`);
const r = spawnSync(process.execPath, [join(root, 'cloud', 'node_modules', 'wrangler', 'bin', 'wrangler.js'), 'r2', 'object', 'get', `zeustudy-packs/packs/di/${version}.json`, '--file', tmp, '--local'],
  { cwd: join(root, 'cloud'), encoding: 'utf8', env: { ...process.env, CI: '1' } });
if (r.status !== 0) throw new Error(r.stderr);
const bytes = readFileSync(tmp);
writeFileSync(join(root, 'app', 'src', 'main', 'assets', 'content', 'di.json'), bytes);
spawnSync(process.platform === 'win32' ? 'cmd' : 'rm', process.platform === 'win32' ? ['/c', 'del', tmp] : [tmp]);
const mpath = join(root, 'app', 'src', 'main', 'assets', 'content', 'manifest.json');
const m = JSON.parse(readFileSync(mpath, 'utf8'));
const s = m.series.find((x) => x.id === 'di');
Object.assign(s, { version, sha256: createHash('sha256').update(bytes).digest('hex'), bytes: bytes.length });
writeFileSync(mpath, JSON.stringify(m));
console.log(`bundled di.json = published pack v${version}, sha ${s.sha256.slice(0, 12)}…, ${s.bytes} bytes`);

// Publishes an app release so phones offer it as an in-app update.
//   node tools/release-app.mjs deliverables/ZeuStudy-live.apk --notes "What changed" [--target live|staging]
// Reads versionCode/versionName from the APK (aapt2), refuses a versionCode that is not higher than the current
// release, then stores app/apk/<versionCode> and app/latest.json where the server reads them
// (live: Workers KV binding PACKS_KV; staging: the local R2 bucket of tools/weekpack-demo).
import { createHash } from 'node:crypto';
import { readFileSync, writeFileSync, existsSync, readdirSync, mkdtempSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import { join, dirname, resolve } from 'node:path';
import { tmpdir } from 'node:os';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const cloud = join(root, 'cloud');
const wrangler = join(cloud, 'node_modules', 'wrangler', 'bin', 'wrangler.js');
const args = process.argv.slice(2);
const opt = (name, def) => { const i = args.indexOf('--' + name); return i >= 0 ? args[i + 1] : def; };
const apk = args.find((a, i) => !a.startsWith('--') && !args[i - 1]?.startsWith('--'));
const target = opt('target', 'live');
const notes = opt('notes', '');
if (!apk || !existsSync(apk)) { console.error('Usage: node tools/release-app.mjs <apk> --notes "..." [--target live|staging]'); process.exit(2); }
if (!['live', 'staging'].includes(target)) { console.error('target must be live or staging'); process.exit(2); }

function aapt2() {
  const sdk = process.env.ANDROID_HOME || join(process.env.LOCALAPPDATA || '', 'Android', 'Sdk');
  const tools = join(sdk, 'build-tools');
  const versions = readdirSync(tools).sort((a, b) => a.localeCompare(b, undefined, { numeric: true }));
  for (const v of versions.reverse()) for (const exe of ['aapt2.exe', 'aapt2']) if (existsSync(join(tools, v, exe))) return join(tools, v, exe);
  throw new Error('aapt2 not found in ' + tools);
}

const badging = spawnSync(aapt2(), ['dump', 'badging', apk], { encoding: 'utf8' }).stdout || '';
const m = badging.match(/package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'/);
if (!m) { console.error('Could not read the APK version.'); process.exit(1); }
const [, pkg, code, versionName] = m;
const bytes = readFileSync(apk);
const release = { versionCode: Number(code), versionName, size: bytes.length, sha256: createHash('sha256').update(bytes).digest('hex'),
  notes: notes.slice(0, 300), package: pkg, released: new Date().toISOString() };

function run(argv) {
  const cwd = target === 'live' ? cloud : join(root, 'tools', 'weekpack-demo', '.staging', 'worker');
  const r = spawnSync(process.execPath, [wrangler, ...argv], { cwd, encoding: 'utf8', env: { ...process.env, CI: '1' } });
  if (r.status !== 0) throw new Error((r.stderr || r.stdout).slice(-800));
  return r.stdout;
}
const where = target === 'live'
  ? (key) => ['kv', 'key', 'get', key, '--binding', 'PACKS_KV', '--remote', '-c', 'wrangler.live.toml']
  : (key) => ['r2', 'object', 'get', `zeustudy-packs/${key}`, '--pipe', '--local', '--persist-to', '../state'];
const put = target === 'live'
  ? (key, file) => ['kv', 'key', 'put', key, '--path', file, '--binding', 'PACKS_KV', '--remote', '-c', 'wrangler.live.toml']
  : (key, file) => ['r2', 'object', 'put', `zeustudy-packs/${key}`, '--file', file, '--local', '--persist-to', '../state'];

let current = null;
try { current = JSON.parse(run(where('app/latest.json'))); } catch { /* no release yet */ }
if (current?.versionCode >= release.versionCode) {
  console.error(`The ${target} release is already versionCode ${current.versionCode}. Bump versionCode in app/build.gradle first.`);
  process.exit(1);
}
const tmp = mkdtempSync(join(tmpdir(), 'zeu-release-'));
const meta = join(tmp, 'latest.json');
writeFileSync(meta, JSON.stringify(release));
run(put(`app/apk/${release.versionCode}`, resolve(apk)));   // the APK first, so latest.json never points at a missing file
run(put('app/latest.json', meta));
console.log(`Released ${pkg} ${versionName} (versionCode ${code}, ${(release.size / 1048576).toFixed(1)} MB) to ${target}.`);
console.log('sha256 ' + release.sha256);

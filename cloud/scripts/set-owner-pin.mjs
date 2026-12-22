// Sets the owner PIN for the LOCAL dashboard, restarts the local server so it is used at once, and checks that it works.
// Nothing else changes: the signing key, the studio key, accounts and lessons stay as they are.
//   node cloud/scripts/set-owner-pin.mjs
//   node cloud/scripts/set-owner-pin.mjs --live    for the portal on the internet instead (8 to 12 digits)
// (ZEU_CLOUD, ZEU_PORT and ZEU_PERSIST are only for testing it on another server.)
import { copyFileSync, readFileSync, writeFileSync } from 'node:fs';
import { spawn, spawnSync } from 'node:child_process';
import { webcrypto as crypto, randomBytes } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';

const home = join(dirname(fileURLToPath(import.meta.url)), '..');
const cloud = process.env.ZEU_CLOUD || home;
const port = Number(process.env.ZEU_PORT || 8788);
const file = join(cloud, '.dev.vars');
const line = /^ADMIN_PASSWORD_HASH=.*$/m;
const live = process.argv.includes('--live');
const LIVE_URL = 'https://zeustudy.specifly.in';
const least = live ? 8 : 6;
const stop = (m) => { console.error(m); process.exit(1); };

/** Typed characters show as dots. */
function ask(label) {
  return new Promise((done) => {
    const { stdin, stdout } = process;
    stdout.write(label);
    let v = '';
    stdin.setRawMode(true); stdin.resume(); stdin.setEncoding('utf8');
    const on = (chunk) => {
      for (const c of chunk) {
        if (c === '\u0003') { stdout.write('\nCancelled. Nothing was changed.\n'); process.exit(1); }
        if (c === '\r' || c === '\n') { stdin.setRawMode(false); stdin.pause(); stdin.off('data', on); stdout.write('\n'); done(v); return; }
        if (c === '\b' || c === '\u007f') { if (v) { v = v.slice(0, -1); stdout.write('\b \b'); } } else if (c >= ' ') { v += c; stdout.write('•'); }
      }
    };
    stdin.on('data', on);
  });
}

function weak(pin) {
  if (!/^\d+$/.test(pin) || pin.length < least || pin.length > 12) return `Use ${least} to 12 digits.`;
  const steps = new Set([...pin].slice(1).map((d, i) => d - pin[i]));
  if (steps.size === 1 && [0, 1, -1].includes([...steps][0])) return 'That PIN is too easy to guess, like 111111 or 123456.';
  return null;
}

const vars = live ? '' : readFileSync(file, 'utf8');
if (!live && !line.test(vars)) stop('ADMIN_PASSWORD_HASH not found. Nothing was changed.');
let pin;
if (process.stdin.isTTY) {
  for (;;) {
    pin = await ask(`New PIN${live ? ' for the live portal' : ''} (${least} to 12 digits): `);
    const bad = weak(pin) || (await ask('Type it again: ') !== pin ? 'The two PINs are different.' : null);
    if (!bad) break;
    console.log(bad);
  }
} else {
  pin = readFileSync(0, 'utf8').trim();
  if (weak(pin)) stop(weak(pin));
}

const salt = randomBytes(16);
const key = await crypto.subtle.importKey('raw', Buffer.from(pin), 'PBKDF2', false, ['deriveBits']);
const bits = await crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt, iterations: 100000 }, key, 256);
const hash = `pbkdf2$100000$${salt.toString('base64')}$${Buffer.from(bits).toString('base64')}`;
if (live) {
  console.log('Saving the PIN in Cloudflare…');
  const put = spawnSync(process.execPath, [join(home, 'node_modules', 'wrangler', 'bin', 'wrangler.js'), 'secret', 'put', 'ADMIN_PASSWORD_HASH', '-c', 'wrangler.live.toml'],
    { cwd: home, input: hash, encoding: 'utf8' });
  if (put.status !== 0) stop('Cloudflare did not accept it. Nothing was changed.\n' + (put.stderr || put.stdout).slice(-400));
  for (let i = 0; i < 4; i++) { // a new secret takes a few seconds to reach every server
    await new Promise((r) => setTimeout(r, 6000));
    if (await signsIn(LIVE_URL) === true) { console.log(`Done. I tested the PIN and it works. Sign in at ${LIVE_URL}/admin/`); process.exit(0); }
  }
  stop(`The PIN is saved, but the test sign-in did not work yet. Wait a minute, then sign in at ${LIVE_URL}/admin/`);
}
copyFileSync(file, file + '.bak');
writeFileSync(file, vars.replace(line, () => `ADMIN_PASSWORD_HASH='${hash}'`), { mode: 0o600 });

// The server reads .dev.vars only when it starts, so restart this project's server on this port, and no other process.
console.log('PIN saved. Restarting the local server…');
const find = `Get-CimInstance Win32_Process -Filter "name='node.exe'" | Where-Object { $_.CommandLine -match 'wrangler[\\\\/]bin[\\\\/]wrangler\\.js' -and $_.CommandLine -match '--port ${port}\\b' } | ForEach-Object { $_.ProcessId }`;
const pids = (spawnSync('powershell', ['-NoProfile', '-Command', find], { encoding: 'utf8' }).stdout || '').split(/\s+/).filter((x) => /^\d+$/.test(x));
for (const p of pids) spawnSync('taskkill', ['/pid', p, '/t', '/f'], { stdio: 'ignore' });
const url = `http://127.0.0.1:${port}`;
const up = () => fetch(url + '/health').then((r) => r.ok, () => false);
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
await wait(2000);
if (await up()) stop(`Another program still answers on port ${port}. The PIN is saved; restart the server to use it.`);
const args = [join(home, 'node_modules', 'wrangler', 'bin', 'wrangler.js'), 'dev', '--ip', '0.0.0.0', '--port', String(port)];
if (process.env.ZEU_PERSIST) args.push('--persist-to', process.env.ZEU_PERSIST);
spawn(process.execPath, args, { cwd: cloud, detached: true, stdio: 'ignore', windowsHide: true }).unref();
for (let i = 0; i < 60 && !(await up()); i++) await wait(1000);
if (!(await up())) stop('The PIN is saved, but the server did not start again.');

const ok = await signsIn(url);
if (ok === true) console.log(`Done. I tested the PIN and it works. Sign in at ${url}/admin/`);
else stop(ok === 429 ? 'The PIN is saved, but there were too many wrong tries. Wait 15 minutes, then sign in.' : `The PIN is saved, but the server refused it (${ok}).`);
process.exit(0);

/** Signs in once and straight out again. Returns true or the error status. */
async function signsIn(base) {
  const r = await fetch(base + '/admin/api/login', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ password: pin }) });
  const d = await r.json().catch(() => ({}));
  if (!r.ok) return r.status;
  await fetch(base + '/admin/api/logout', { method: 'POST', headers: { 'content-type': 'application/json', cookie: r.headers.get('set-cookie').split(';')[0], 'x-csrf': d.csrf }, body: '{}' });
  return true;
}

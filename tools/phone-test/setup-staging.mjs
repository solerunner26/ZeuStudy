// Isolated staging for the Android integration test. Usage: node setup-staging.mjs <project-root>
// Copies the current worker code into ./worker, generates FRESH staging-only keys (never reads the
// developer's .dev.vars), applies migrations into ./state, and writes the private build's config
// (app/config/lessontest.properties: staging API address + staging public key; no secrets).
import { cpSync, mkdirSync, writeFileSync, rmSync, existsSync } from 'node:fs';
import { join, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { spawnSync } from 'node:child_process';
import { webcrypto as crypto, randomBytes } from 'node:crypto';

const here = dirname(fileURLToPath(import.meta.url));
const root = process.argv[2];
const cloud = join(root, 'cloud');
const worker = join(here, 'worker');
const state = join(here, 'state');
const PORT = 8789;

rmSync(worker, { recursive: true, force: true });
mkdirSync(worker, { recursive: true });
for (const p of ['src', 'migrations', 'public', 'wrangler.toml', 'package.json']) cpSync(join(cloud, p), join(worker, p), { recursive: true });

const b64 = (buf) => Buffer.from(buf).toString('base64');
async function hash(pw) {
  const salt = randomBytes(16);
  const key = await crypto.subtle.importKey('raw', Buffer.from(pw), 'PBKDF2', false, ['deriveBits']);
  const bits = await crypto.subtle.deriveBits({ name: 'PBKDF2', hash: 'SHA-256', salt, iterations: 100000 }, key, 256);
  return `pbkdf2$100000$${b64(salt)}$${b64(bits)}`;
}
if (!existsSync(join(here, 'secrets.json'))) {
  const pair = await crypto.subtle.generateKey({ name: 'ECDSA', namedCurve: 'P-256' }, true, ['sign', 'verify']);
  const owner = 'staging-' + randomBytes(9).toString('base64url');
  const secrets = {
    ownerPassword: owner,
    studioKey: randomBytes(32).toString('base64url'),
    privateJwk: JSON.stringify(await crypto.subtle.exportKey('jwk', pair.privateKey)),
    publicSpki: b64(await crypto.subtle.exportKey('spki', pair.publicKey)),
    ownerHash: await hash(owner),
  };
  writeFileSync(join(here, 'secrets.json'), JSON.stringify(secrets), { mode: 0o600 });
}
const s = JSON.parse((await import('node:fs')).readFileSync(join(here, 'secrets.json'), 'utf8'));
writeFileSync(join(worker, '.dev.vars'),
  `ADMIN_PASSWORD_HASH='${s.ownerHash}'\nPACK_SIGNING_KEY='${s.privateJwk}'\nSTUDIO_KEY='${s.studioKey}'\nALLOW_DEMO_LESSONS='1'\n`, { mode: 0o600 });
mkdirSync(join(root, 'app', 'config'), { recursive: true });
writeFileSync(join(root, 'app', 'config', 'lessontest.properties'),
  `# Private lesson-integration build. Isolated staging worker, not the dev or production server.\napiBase=http://127.0.0.1:${PORT}\npackPublicKey=${s.publicSpki}\n`);

const wrangler = join(cloud, 'node_modules', 'wrangler', 'bin', 'wrangler.js');
const r = spawnSync(process.execPath, [wrangler, 'd1', 'migrations', 'apply', 'zeustudy', '--local', '--persist-to', state],
  { cwd: worker, stdio: 'inherit', env: { ...process.env, CI: '1' } });
if (r.status !== 0) process.exit(r.status);
console.log(`staging ready: start with  node ${wrangler.replace(root, '<project>')} dev --port ${PORT} --persist-to <state>  (cwd worker)`);

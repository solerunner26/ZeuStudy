// Shared helpers for the ZeuStudy Worker. No third-party code.

export class Problem extends Error {
  constructor(message, status = 400) { super(message); this.status = status; }
}

export function must(ok, message = 'Invalid request', status = 400) {
  if (!ok) throw new Problem(message, status);
}

export const IST_OFFSET = 19800; // seconds
export const now = () => Math.floor(Date.now() / 1000);
export const dayKey = (t = now()) => new Date((t + IST_OFFSET) * 1000).toISOString().slice(0, 10);
export const addDays = (key, n) => {
  const d = new Date(key + 'T00:00:00Z');
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
};

const enc = new TextEncoder();
export const bytes = (s) => enc.encode(s);

export function b64(buf) {
  let s = '';
  const a = new Uint8Array(buf);
  for (let i = 0; i < a.length; i += 0x8000) s += String.fromCharCode(...a.subarray(i, i + 0x8000));
  return btoa(s);
}
export const b64url = (buf) => b64(buf).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
export function unb64(s) {
  const bin = atob(s.replace(/-/g, '+').replace(/_/g, '/'));
  return Uint8Array.from(bin, (c) => c.charCodeAt(0));
}

export async function sha256(data) {
  const d = await crypto.subtle.digest('SHA-256', typeof data === 'string' ? bytes(data) : data);
  return [...new Uint8Array(d)].map((x) => x.toString(16).padStart(2, '0')).join('');
}

export function randomToken(n = 32) {
  return b64url(crypto.getRandomValues(new Uint8Array(n)));
}

export function uuid() { return crypto.randomUUID(); }

// Constant-time comparison of two strings.
export function same(a, b) {
  if (typeof a !== 'string' || typeof b !== 'string') return false;
  const x = bytes(a), y = bytes(b);
  let diff = x.length ^ y.length;
  for (let i = 0; i < Math.max(x.length, y.length); i++) diff |= (x[i] ?? 0) ^ (y[i] ?? 0);
  return diff === 0;
}

// Invite codes: ZS-XXXX-XXXX from an alphabet without look-alike characters.
const ALPHABET = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';
export function inviteCode() {
  const r = crypto.getRandomValues(new Uint8Array(8));
  const c = [...r].map((x) => ALPHABET[x % ALPHABET.length]).join('');
  return `ZS-${c.slice(0, 4)}-${c.slice(4)}`;
}
// Tolerate stray spaces, lower case and missing dashes without weakening the code itself.
export function normalizeCode(raw) {
  const s = String(raw ?? '').toUpperCase().replace(/[^A-Z0-9]/g, '');
  const body = s.startsWith('ZS') ? s.slice(2) : s;
  return body.length === 8 ? `ZS-${body.slice(0, 4)}-${body.slice(4)}` : '';
}

export function text(v, max = 200, { empty = false } = {}) {
  must(typeof v === 'string', 'Text expected');
  const s = v.normalize('NFC').trim();
  must(s.length <= max, 'Text too long');
  must(empty || s.length > 0, 'Text required');
  must(!/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/.test(s), 'Control characters are not allowed');
  return s;
}
export function int(v, min = 0, max = 86400) {
  must(Number.isInteger(v) && v >= min && v <= max, 'Number out of range');
  return v;
}
export const ident = (v, max = 64) => {
  const s = text(v, max);
  must(/^[a-z0-9][a-z0-9_-]*$/.test(s), 'Use lower-case letters, digits, - or _');
  return s;
};

export function json(data, status = 200, headers = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store', ...SECURITY, ...headers },
  });
}

export const SECURITY = {
  'x-content-type-options': 'nosniff',
  'x-frame-options': 'DENY',
  'referrer-policy': 'no-referrer',
};

export async function body(request, limit = 2_000_000) {
  must((request.headers.get('content-type') || '').startsWith('application/json'), 'JSON required', 415);
  const raw = await request.text();
  must(raw.length > 0 && raw.length <= limit, 'Request size', 413);
  const value = JSON.parse(raw);
  must(value && typeof value === 'object' && !Array.isArray(value), 'Object expected');
  return value;
}

export async function audit(env, actor, action, target = null) {
  await env.DB.prepare('INSERT INTO audit VALUES (?,?,?,?)').bind(now(), actor, action, target).run();
}

export const parse = (s, fallback) => { try { return JSON.parse(s); } catch { return fallback; } };

// Numbers written in Latin or Devanagari digits, used for Hindi/English parity checks.
export function numbers(s) {
  const t = String(s).normalize('NFKC').replace(/[०-९]/g, (d) => '०१२३४५६७८९'.indexOf(d)).replace(/(\d),(?=\d)/g, '$1');
  return (t.match(/\d+(?:\.\d+)?/g) || []).sort();
}

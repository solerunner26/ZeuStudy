// Invite codes kept for the owner until they are used. The database holds only a sealed copy:
// AES-GCM with a key derived (HKDF) from PACK_SIGNING_KEY, so a copy of the database alone does not reveal codes.
import { must, b64, unb64, bytes } from './util.js';

async function key(env) {
  must(env.PACK_SIGNING_KEY, 'Signing key is not configured', 503);
  const d = JSON.parse(env.PACK_SIGNING_KEY).d;
  must(typeof d === 'string' && d.length >= 32, 'Signing key is not usable', 503);
  const base = await crypto.subtle.importKey('raw', bytes(d), 'HKDF', false, ['deriveKey']);
  return crypto.subtle.deriveKey({ name: 'HKDF', hash: 'SHA-256', salt: bytes('zeustudy'), info: bytes('invite-code-v1') },
    base, { name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']);
}

/** Sealed text, bound to the learner id so a sealed code cannot be moved to another row. */
export async function sealCode(env, learnerId, code) {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = await crypto.subtle.encrypt({ name: 'AES-GCM', iv, additionalData: bytes(learnerId) }, await key(env), bytes(code));
  return `v1.${b64(iv)}.${b64(ct)}`;
}

/** The code, or null when there is none or it cannot be opened (for example after the signing key changed). */
export async function openCode(env, learnerId, sealed) {
  if (!sealed || !String(sealed).startsWith('v1.')) return null;
  try {
    const [, iv, ct] = String(sealed).split('.');
    const pt = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: unb64(iv), additionalData: bytes(learnerId) }, await key(env), unb64(ct));
    return new TextDecoder().decode(pt);
  } catch { return null; }
}

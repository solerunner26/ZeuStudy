// Firebase Cloud Messaging (HTTP v1) sender. Optional: without FCM secrets, reminders wait for the
// app's next background sync (WorkManager, about every 15 minutes while online).
import { b64url, bytes, now } from './util.js';

let cached = { token: null, expires: 0 };

export const pushConfigured = (env) => Boolean(env.FCM_PROJECT_ID && env.FCM_CLIENT_EMAIL && env.FCM_PRIVATE_KEY);

function pemToDer(pem) {
  const b = pem.replace(/-----[^-]+-----/g, '').replace(/\\n/g, '').replace(/\s+/g, '');
  return Uint8Array.from(atob(b), (c) => c.charCodeAt(0));
}

async function accessToken(env) {
  if (cached.token && cached.expires - 60 > now()) return cached.token;
  const key = await crypto.subtle.importKey('pkcs8', pemToDer(env.FCM_PRIVATE_KEY),
    { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['sign']);
  const t = now();
  const head = b64url(bytes(JSON.stringify({ alg: 'RS256', typ: 'JWT' })));
  const claim = b64url(bytes(JSON.stringify({
    iss: env.FCM_CLIENT_EMAIL, scope: 'https://www.googleapis.com/auth/firebase.messaging',
    aud: 'https://oauth2.googleapis.com/token', iat: t, exp: t + 3600,
  })));
  const sig = b64url(await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, bytes(`${head}.${claim}`)));
  const res = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'content-type': 'application/x-www-form-urlencoded' },
    body: `grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=${head}.${claim}.${sig}`,
  });
  if (!res.ok) throw new Error(`oauth ${res.status}`);
  const data = await res.json();
  cached = { token: data.access_token, expires: t + (data.expires_in || 3600) };
  return cached.token;
}

// Data-only message: the app decides whether to show it (quiet hours, goal already met, permission).
export async function sendPush(env, deviceToken, data) {
  if (!pushConfigured(env) || !deviceToken) return { sent: false, reason: 'not-configured' };
  const res = await fetch(`https://fcm.googleapis.com/v1/projects/${env.FCM_PROJECT_ID}/messages:send`, {
    method: 'POST',
    headers: { authorization: `Bearer ${await accessToken(env)}`, 'content-type': 'application/json' },
    body: JSON.stringify({ message: { token: deviceToken, data, android: { priority: 'high', ttl: '43200s' } } }),
  });
  if (res.ok) return { sent: true };
  return { sent: false, reason: `fcm ${res.status}`, stale: res.status === 404 || res.status === 400 };
}

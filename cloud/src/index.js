// ZeuStudy API on Cloudflare Workers. Static owner dashboard is served from /public by the assets binding.
import { Problem, json, SECURITY } from './util.js';
import { login, saveProfile, sync, manifest, pack, logout, learnerFor, photo, appInfo, appApk } from './student.js';
import { ownerRoute, studioRoute } from './admin.js';
import { publish } from './content.js';
import { lessonFile, assetFile } from './lessons.js';
import { withStorage } from './storage.js';
export { GenWorkflow } from './gen/workflow.js';

async function route(request, env, ctx) {
  const url = new URL(request.url);
  const path = url.pathname.replace(/\/+$/, '') || '/';
  const method = request.method;

  if (path === '/health') return json({ ok: true });
  if (path === '/v1/login' && method === 'POST') return login(env, request);
  if (path.startsWith('/v1/')) {
    const learner = await learnerFor(env, request);
    if (path === '/v1/profile' && method === 'POST') return saveProfile(env, request, learner);
    if (path === '/v1/sync' && method === 'POST') return sync(env, request, learner);
    if (path === '/v1/manifest' && method === 'GET') return manifest(env);
    if (path === '/v1/photo' && method === 'GET') return photo(env, learner);
    if (path === '/v1/app' && method === 'GET') return appInfo(env);
    if (path === '/v1/app/apk' && method === 'GET') return appApk(env);
    if (path === '/v1/logout' && method === 'POST') return logout(env, learner);
    const m = path.match(/^\/v1\/packs\/([^/]+)\/([^/]+)$/);
    if (m && method === 'GET') return pack(env, m[1], m[2]);
    const l = path.match(/^\/v1\/lessons\/([^/]+)\/([^/]+)$/);
    if (l && method === 'GET') return lessonFile(env, decodeURIComponent(l[1]), l[2]);
    const a = path.match(/^\/v1\/assets\/([^/]+)$/);
    if (a && method === 'GET') return assetFile(env, a[1]);
  }
  if (path.startsWith('/admin/api/')) {
    // Browser requests must come from this origin.
    const origin = request.headers.get('origin');
    if (origin && origin !== url.origin) throw new Problem('Origin rejected', 403);
    return ownerRoute(env, request, path, ctx);
  }
  if (path.startsWith('/studio/')) return studioRoute(env, request, path);
  if (path === '/') return Response.redirect(new URL('/admin/', url), 302);
  if (env.ASSETS) {
    const res = await env.ASSETS.fetch(request);
    const out = new Response(res.body, res);
    for (const [k, v] of Object.entries(SECURITY)) out.headers.set(k, v);
    out.headers.set('content-security-policy',
      "default-src 'self'; img-src 'self' data:; style-src 'self'; style-src-attr 'unsafe-inline'; script-src 'self'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'");
    return out;
  }
  throw new Problem('Not found', 404);
}

export default {
  async fetch(request, env, ctx) {
    env = withStorage(env);
    try {
      return await route(request, env, ctx);
    } catch (e) {
      if (e instanceof Problem) return json({ error: e.message }, e.status);
      if (e instanceof SyntaxError) return json({ error: 'Check the request format' }, 400);
      console.error(e && e.stack || e);
      return json({ error: 'Something went wrong on the server. Try again.' }, 500);
    }
  },
  // Daily at 06:00 IST: publish any content edits that were not published by hand.
  async scheduled(event, env) {
    env = withStorage(env);
    const dirty = await env.DB.prepare("SELECT 1 FROM setting WHERE k='dirty'").first();
    if (dirty) await publish(env, 'schedule');
  },
};

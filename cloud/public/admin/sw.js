// Caches only the dashboard shell so it opens instantly. API data is never cached:
// student records stay on the server and are fetched fresh on every view.
const SHELL = 'zeu-owner-v1';
const FILES = ['/admin/', '/admin/app.js', '/admin/style.css', '/admin/icon.svg', '/admin/manifest.webmanifest'];

self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(SHELL).then((c) => c.addAll(FILES)).then(() => self.skipWaiting()));
});
self.addEventListener('activate', (e) => {
  e.waitUntil(caches.keys().then((keys) => Promise.all(keys.filter((k) => k !== SHELL).map((k) => caches.delete(k))))
    .then(() => self.clients.claim()));
});
self.addEventListener('fetch', (e) => {
  const url = new URL(e.request.url);
  if (e.request.method !== 'GET' || url.pathname.startsWith('/admin/api/')) return;
  // Network first so a new dashboard version shows immediately; cache only when offline.
  e.respondWith(fetch(e.request).then((res) => {
    if (res.ok && FILES.includes(url.pathname)) caches.open(SHELL).then((c) => c.put(e.request, res.clone()));
    return res;
  }).catch(() => caches.match(e.request)));
});

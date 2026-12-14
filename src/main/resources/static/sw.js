// Cache only the public app shell, never API responses, quotes, user files or backups.
const CACHE = 'bitfolio-shell-v3';
const SHELL = ['./', './index.html', './app.css', './tokens.css', './app.js', './model.mjs', './storage.mjs', './market.mjs', './backend.mjs', './dashboard.mjs', './ledger.mjs', './benchmarks.mjs', './manifest.webmanifest', './icons/icon.svg', './icons/icon-192.png', './icons/icon-512.png', './icons/apple-touch-icon.png'];
const scope = self.registration.scope;
const allowed = new Set(SHELL.map(path => new URL(path, scope).href));
self.addEventListener('install', event => {
  event.waitUntil(caches.open(CACHE).then(cache => cache.addAll(SHELL.map(path => new Request(new URL(path, scope), { cache: 'reload' })))));
});
self.addEventListener('activate', event => {
  event.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(key => key.startsWith('bitfolio-shell-') && key !== CACHE).map(key => caches.delete(key)))).then(() => self.clients.claim()));
});
self.addEventListener('fetch', event => {
  const request = event.request;
  if (request.method !== 'GET' || !allowed.has(request.url)) return;
  event.respondWith(fetch(request).then(response => {
    if (response.ok && response.type !== 'opaque') {
      const copy = response.clone(); event.waitUntil(caches.open(CACHE).then(cache => cache.put(request, copy)));
    }
    return response;
  }).catch(() => caches.match(request).then(cached => cached || Response.error())));
});

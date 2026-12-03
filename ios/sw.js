// KORE Training · service worker: l'app funziona offline dopo la prima apertura.
const VERSION = 'kore-v7';
const SHELL = ['./', 'index.html', 'style.css', 'data.js', 'logic.js', 'figures.js', 'app.js', 'voice.js', 'tutorials.js', 'schede.js', 'avvio.js', 'corpo.js', 'salute.js', 'manifest.webmanifest',
  'icons/icon-192.png', 'icons/icon-512.png', 'icons/apple-touch-icon.png',
  'brand/logo1.png', 'brand/symbol1.png',
  'icons/icon-maskable-512.png', 'brand/lince-muso.png', 'brand/lince-saluto.gif', 'brand/lince-saluto-ferma.png', 'brand/lince-full.png', 'brand/lince-meta.png'];

self.addEventListener('install', e => {
  e.waitUntil(caches.open(VERSION).then(c => c.addAll(SHELL)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', e => {
  e.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(k => k !== VERSION).map(k => caches.delete(k)))).then(() => self.clients.claim()));
});

// stale-while-revalidate: risponde subito dalla cache e aggiorna in background
self.addEventListener('fetch', e => {
  const req = e.request;
  if (req.method !== 'GET' || new URL(req.url).origin !== location.origin) return;
  if (new URL(req.url).pathname.endsWith('.mp4')) return; // i video li gestisce il browser (richieste a intervalli)
  e.respondWith(caches.open(VERSION).then(async cache => {
    const cached = await cache.match(req, { ignoreSearch: true });
    const network = fetch(req).then(res => { if (res.ok) cache.put(req, res.clone()); return res; }).catch(() => null);
    if (cached) { e.waitUntil(network); return cached; }
    const res = await network;
    if (res) return res;
    if (req.mode === 'navigate') return cache.match('index.html');
    return new Response('', { status: 504 });
  }));
});

self.addEventListener('notificationclick', e => {
  e.notification.close();
  e.waitUntil(self.clients.matchAll({ type: 'window' }).then(list => list.length ? list[0].focus() : self.clients.openWindow('./')));
});

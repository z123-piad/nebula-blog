// Cache only the static fallback. Never persist documents, drafts or API responses.
const prefix = 'nebula-offline-'
const version = prefix + 'v1'
self.addEventListener('install', event => {
  event.waitUntil(caches.open(version).then(cache => cache.add('/offline.html')))
})
self.addEventListener('activate', event => {
  event.waitUntil(caches.keys().then(keys => Promise.all(keys
    .filter(key => key.startsWith(prefix) && key !== version)
    .map(key => caches.delete(key)))).then(() => self.clients.claim()))
})
self.addEventListener('fetch', event => {
  const request = event.request
  if (request.method !== 'GET' || request.mode !== 'navigate') return
  const url = new URL(request.url)
  if (url.origin !== self.location.origin || url.pathname.startsWith('/api/')) return
  event.respondWith(fetch(request).catch(async () => {
    const cache = await caches.open(version)
    return await cache.match('/offline.html') || Response.error()
  }))
})

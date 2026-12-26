// D Note service worker: keeps the app shell offline. Notes live in IndexedDB (local.ts), never here.
const BUILD = '__BUILD__'
const FILES = __FILES__
const CACHE = `dnote-${BUILD}`

// A new build waits for "Aggiorna" or for the next opening: a page that reloads by itself would cut a dictation.
self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(FILES)))
})

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k.startsWith('dnote-') && k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  )
})

/** The voice model goes to the worker of vosk-browser, which keeps it: here only how much has arrived. */
async function model(request) {
  const response = await fetch(request)
  const total = Number(response.headers.get('Content-Length'))
  if (!response.ok || !response.body || !total) return response
  let read = 0
  let shown = -1
  const count = new TransformStream({
    async transform(chunk, out) {
      out.enqueue(chunk)
      read += chunk.length
      const percent = Math.floor((read / total) * 100)
      if (percent === shown) return
      shown = percent
      for (const client of await self.clients.matchAll({ includeUncontrolled: true })) client.postMessage({ type: 'model', part: read / total })
    },
  })
  return new Response(response.body.pipeThrough(count), { headers: response.headers })
}

self.addEventListener('fetch', (event) => {
  const request = event.request
  const url = new URL(request.url)
  if (request.method !== 'GET' || url.origin !== self.location.origin) return
  if (url.pathname.startsWith('/api/')) return
  if (url.pathname.startsWith('/model/')) {
    event.respondWith(model(request))
    return
  }
  if (request.mode === 'navigate') {
    // The page itself always comes from the server when online, so updates show up at once.
    event.respondWith(fetch(request).catch(() => caches.match('/')))
    return
  }
  if (url.pathname.startsWith('/assets/') || FILES.includes(url.pathname)) {
    // Hashed assets never change: cache first.
    event.respondWith(
      caches.match(request).then((hit) => hit || fetch(request).then((response) => {
        if (response.ok) {
          const copy = response.clone()
          caches.open(CACHE).then((cache) => cache.put(request, copy))
        }
        return response
      })),
    )
  }
})

self.addEventListener('message', (event) => {
  if (event.data === 'skipWaiting') self.skipWaiting()
})

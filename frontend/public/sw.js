// Lets the app be installed and open without a connection. Only the app itself is cached: answers,
// results and pictures always come from the server, so nothing outdated or private is kept here.
const CACHE = 'quiz-v1'

self.addEventListener('install', (event) => {
  event.waitUntil(saveShell())
  self.skipWaiting()
})

// The page together with its scripts and styles: on the first visit they load before this worker starts,
// and a page without them would open empty.
async function saveShell() {
  const cache = await caches.open(CACHE)
  const response = await fetch('/', { cache: 'no-cache' })
  if (!response.ok) throw new Error(`The app page answered ${response.status}`)
  const html = await response.clone().text()
  await cache.put('/', response)
  await cache.addAll([...new Set(html.match(/\/(?:assets|icons)\/[^"'\s>]+/g) ?? [])])
}

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((names) => Promise.all(names.filter((name) => name !== CACHE).map((name) => caches.delete(name))))
      .then(() => self.clients.claim()),
  )
})

self.addEventListener('fetch', (event) => {
  const { request } = event
  const url = new URL(request.url)
  if (request.method !== 'GET' || url.origin !== self.location.origin) return

  // Pages: the network first, so a new version shows up at once; the saved shell when there is none.
  if (request.mode === 'navigate') {
    if (url.pathname.startsWith('/api/') || url.pathname.startsWith('/uploads/')) return
    event.respondWith(
      fetch(request)
        .then((response) => {
          if (response.ok) {
            const copy = response.clone()
            event.waitUntil(caches.open(CACHE).then((cache) => cache.put('/', copy)))
          }
          return response
        })
        .catch(() => caches.match('/')),
    )
    return
  }

  // Built files have a hash in the name and never change.
  if (url.pathname.startsWith('/assets/') || url.pathname.startsWith('/icons/')) {
    event.respondWith(
      caches.match(request).then(
        (saved) =>
          saved ??
          fetch(request).then((response) => {
            if (response.ok) {
              const copy = response.clone()
              event.waitUntil(caches.open(CACHE).then((cache) => cache.put(request, copy)))
            }
            return response
          }),
      ),
    )
  }
})

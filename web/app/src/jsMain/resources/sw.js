// Keeps a copy of the app itself, so that it opens without a connection. Group data is never in here.
const NAME = "sekera-VERSION"
const FILES = ["./", "app.js", "style.css", "manifest.webmanifest", "icon-192.png", "icon-512.png"]

self.addEventListener("install", event => {
  event.waitUntil(caches.open(NAME).then(cache => cache.addAll(FILES.map(file => new Request(file, { cache: "reload" })))).then(() => self.skipWaiting()))
})

self.addEventListener("activate", event => {
  const old = names => names.filter(name => name.startsWith("sekera-") && name !== NAME)
  event.waitUntil(caches.keys().then(names => Promise.all(old(names).map(name => caches.delete(name)))).then(() => self.clients.claim()))
})

self.addEventListener("fetch", event => {
  if (event.request.method !== "GET" || new URL(event.request.url).origin !== location.origin) return
  const options = { ignoreSearch: event.request.mode === "navigate" }
  event.respondWith(caches.open(NAME).then(cache => cache.match(event.request, options)).then(found => found || fetch(event.request)))
})

// A tap on a notification shows the group, in the window that is already open if there is one.
self.addEventListener("notificationclick", event => {
  event.notification.close()
  const group = event.notification.data.group
  event.waitUntil(clients.matchAll({ type: "window", includeUncontrolled: true }).then(windows => {
    const open = windows.find(window => window.url.startsWith(registration.scope))
    if (!open) return clients.openWindow("./#/g/" + group)
    open.postMessage({ group })
    return open.focus()
  }))
})

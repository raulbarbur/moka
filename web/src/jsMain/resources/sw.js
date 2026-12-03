// Service worker minimo de Moka: la app corre 100% en el navegador, asi que
// se guardan los archivos propios para abrirla sin conexion.
// Estrategia: cache primero; si hay conexion, se actualiza el cache en segundo
// plano (la nueva version se ve en la siguiente apertura).
const CACHE = "moka-v1";
const BASE = self.registration.scope;

self.addEventListener("install", (e) => {
  e.waitUntil(
    caches.open(CACHE).then(async (c) => {
      await c.addAll(["./", "index.html", "manifest.webmanifest", "icono-192.png", "icono-512.png"]);
      // El bundle se llama web.js o moka-web.js segun la version del plugin: se guarda el que exista.
      for (const f of ["web.js", "moka-web.js"]) {
        try { const r = await fetch(f); if (r.status === 200) await c.put(f, r); } catch (err) {}
      }
    }).then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (e) => {
  e.waitUntil(
    caches.keys()
      .then((ks) => Promise.all(ks.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

function guardable(resp) {
  // Solo respuestas normales y completas del mismo origen.
  return resp && resp.status === 200 && resp.type === "basic";
}

self.addEventListener("fetch", (e) => {
  const req = e.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin || !req.url.startsWith(BASE)) return;
  if (req.headers.has("range")) return;
  e.respondWith((async () => {
    const cache = await caches.open(CACHE);
    const hit = await cache.match(req, { ignoreSearch: req.mode === "navigate" });
    const red = fetch(req).then((resp) => {
      if (guardable(resp)) cache.put(req, resp.clone());
      return resp;
    });
    if (hit) { red.catch(() => {}); return hit; }
    try { return await red; }
    catch (err) {
      if (req.mode === "navigate") {
        const idx = await cache.match("index.html");
        if (idx) return idx;
      }
      throw err;
    }
  })());
});

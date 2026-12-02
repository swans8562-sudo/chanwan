const SW_VER = 'chanwan-sw-prime-v41';
const SB_OTA_URL = 'https://zdqkyftqogfgbfcxdmfh.supabase.co';
const SB_OTA_KEY = 'sb_publishable_iwXcMp6Fee8bJofcYC19bg_AvOMJewt';
const IMMUTABLE_VER_HTML = './index.html';
const CHINA_HTML_MIRRORS = [
  'https://testingcf.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html',
  'https://gcore.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html',
  'https://fastly.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html',
  './index.html'
];
const STATIC_ASSETS = [
  './manifest_clean.json?v=41',
  './icon-192.png?v=21',
  './badge-96.png?v=23'
];

function verifySwHtmlText(text) {
  // STRICT ANTI-POISON RULE: NEVER accept stale v12/older HTML — MUST contain exact SW_VER!
  if (!text || !text.includes('</html>') || !text.includes('APP_VER_NOW') || !text.includes(SW_VER)) {
    throw new Error('stale_or_unverified_html');
  }
  return text;
}

function swB64ToBytes(b64) {
  const bin = atob(b64);
  const len = bin.length;
  const bytes = new Uint8Array(len);
  for (let i = 0; i < len; i++) bytes[i] = bin.charCodeAt(i);
  return bytes;
}

async function fetchSeoulSupabaseGzipOtaHtml(ms) {
  if (typeof DecompressionStream === 'undefined') throw new Error('no_ds');
  const ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
  const timer = setTimeout(() => { if (ctrl) { try { ctrl.abort(); } catch (_) {} } }, ms);
  try {
    const keys = [0, 1, 2].map((i) => 'cw_ota_gz_' + SW_VER + '_' + i);
    const qUrl = SB_OTA_URL + '/rest/v1/couple_sync_state?room_id=in.(' + keys.map(encodeURIComponent).join(',') + ')&select=room_id,payload';
    const res = await fetch(qUrl, {
      cache: 'no-store',
      headers: {
        'apikey': SB_OTA_KEY,
        'Cache-Control': 'no-cache, no-store, max-age=0'
      },
      signal: ctrl ? ctrl.signal : undefined
    });
    if (!res || !res.ok) throw new Error('sb_ota_http_' + (res ? res.status : 0));
    const rows = await res.json();
    if (!Array.isArray(rows) || rows.length < 3) throw new Error('sb_ota_incomplete');
    const byIdx = {};
    for (const r of rows) {
      const p = r && r.payload;
      if (p && p.v === 'cw_ota_gz_v1' && p.swVer === SW_VER && typeof p.idx === 'number' && typeof p.data === 'string') {
        byIdx[p.idx] = p.data;
      }
    }
    if (!byIdx[0] || !byIdx[1] || !byIdx[2]) throw new Error('sb_ota_missing_part');
    const gzBytes = swB64ToBytes(byIdx[0] + byIdx[1] + byIdx[2]);
    const stream = new Blob([gzBytes]).stream().pipeThrough(new DecompressionStream('gzip'));
    const text = await new Response(stream).text();
    clearTimeout(timer);
    return verifySwHtmlText(text);
  } catch (err) {
    clearTimeout(timer);
    throw err;
  }
}

async function fetchOneVerifiedHtml(url, ms, delayMs) {
  if (delayMs > 0) await new Promise((r) => setTimeout(r, delayMs));
  const ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
  const timer = setTimeout(() => {
    if (ctrl) { try { ctrl.abort(); } catch (_) {} }
  }, ms);
  try {
    const sep = url.indexOf('?') === -1 ? '?' : '&';
    const bustUrl = url + sep + '_swv=' + encodeURIComponent(SW_VER) + '&_swcb=' + Date.now();
    const res = await fetch(bustUrl, {
      cache: 'reload',
      headers: { 'Cache-Control': 'no-cache, no-store, max-age=0', 'Pragma': 'no-cache' },
      signal: ctrl ? ctrl.signal : undefined
    });
    if (!res || !res.ok) throw new Error('bad_status');
    const text = await res.text();
    clearTimeout(timer);
    return verifySwHtmlText(text);
  } catch (err) {
    clearTimeout(timer);
    throw err;
  }
}

function racePromisesAny(promises) {
  return new Promise((resolve, reject) => {
    let pending = promises.length;
    if (!pending) return reject(new Error('empty_race'));
    let lastErr = null;
    promises.forEach((p) => {
      Promise.resolve(p).then(resolve, (e) => {
        lastErr = e;
        pending -= 1;
        if (pending === 0) reject(lastErr || new Error('all_failed'));
      });
    });
  });
}

let sharedVerifiedHtmlPromise = null;
function getDeduplicatedVerifiedHtmlText(msPrimary) {
  if (sharedVerifiedHtmlPromise) return sharedVerifiedHtmlPromise;
  const budget = Math.max(Number(msPrimary) || 0, 25000);
  sharedVerifiedHtmlPromise = (async () => {
    const runRaceWave = (waveMs) => {
      const tasks = [
        fetchSeoulSupabaseGzipOtaHtml(Math.min(waveMs, 14000)),
        fetchOneVerifiedHtml(CHINA_HTML_MIRRORS[0], Math.min(waveMs, 22000), 0),
        fetchOneVerifiedHtml(CHINA_HTML_MIRRORS[1], Math.min(waveMs, 22000), 90),
        fetchOneVerifiedHtml(CHINA_HTML_MIRRORS[2], Math.min(waveMs, 24000), 180),
        fetchOneVerifiedHtml('./index.html', waveMs, 260)
      ];
      return racePromisesAny(tasks);
    };
    try {
      return await runRaceWave(budget);
    } catch (_) {
      await new Promise((r) => setTimeout(r, 350));
      return await runRaceWave(45000);
    }
  })().finally(() => {
    setTimeout(() => { sharedVerifiedHtmlPromise = null; }, 1500);
  });
  return sharedVerifiedHtmlPromise;
}

async function pruneOldCachesSafely() {
  try {
    const keys = await caches.keys();
    await Promise.all(
      keys
        .filter((k) => k !== SW_VER && k !== 'chanwan-wx-emoji-v1')
        .map((k) => caches.delete(k).catch(() => {}))
    );
  } catch (_) {}
}

async function findAnyUsableFallbackHtmlResponse() {
  try {
    const keys = await caches.keys();
    const ordered = keys.filter((k) => k !== 'chanwan-wx-emoji-v1').sort().reverse();
    for (const k of ordered) {
      const c = await caches.open(k);
      const hit = (await c.match('./index.html')) || (await c.match('./'));
      if (hit) {
        const txt = await hit.clone().text().catch(() => '');
        if (txt && txt.includes('</html>') && txt.includes('APP_VER_NOW')) {
          return new Response(txt, { status: 200, headers: { 'Content-Type': 'text/html; charset=utf-8' } });
        }
      }
    }
  } catch (_) {}
  return null;
}

async function fetchBestCurrentSwHtml(msPrimary) {
  const txt = await getDeduplicatedVerifiedHtmlText(msPrimary);
  return new Response(txt, {
    status: 200,
    headers: { 'Content-Type': 'text/html; charset=utf-8' }
  });
}

self.addEventListener('install', (e) => {
  // 0ms skipWaiting: immediately preempts older SW the instant tiny sw.js arrives!
  self.skipWaiting();
  e.waitUntil(
    caches.open(SW_VER).then((cache) =>
      Promise.race([
        Promise.allSettled(STATIC_ASSETS.map((u) => cache.add(u))),
        new Promise((r) => setTimeout(r, 800))
      ])
    ).catch(() => {})
  );
});

self.addEventListener('activate', (e) => {
  e.waitUntil((async () => {
    await self.clients.claim();

    // ZERO-DOWNTIME ATOMIC SWAP: Download & verify Prime · v41 HTML FIRST (via 0.45s Seoul Cloud Gzip + China CDNs),
    // save into caches.open(SW_VER), ONLY THEN prune older caches and trigger instant 0.02s reload!
    try {
      const cache = await caches.open(SW_VER);
      const existing = (await cache.match('./index.html')) || (await cache.match('./'));
      let hasVerified = false;
      if (existing) {
        const exTxt = await existing.clone().text().catch(() => '');
        if (exTxt && exTxt.includes(SW_VER) && exTxt.includes('</html>')) hasVerified = true;
      }
      if (!hasVerified) {
        const freshHtml = await fetchBestCurrentSwHtml(35000);
        await cache.put('./index.html', freshHtml.clone());
        await cache.put('./', freshHtml.clone());
      }
      await pruneOldCachesSafely();

      const winClients = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
      winClients.forEach((c) => {
        try { c.postMessage({ type: 'SW_BG_HTML_UPDATED', ver: SW_VER }); } catch (_) {}
      });

      await new Promise((r) => setTimeout(r, 350));
      const stillOpen = await self.clients.matchAll({ type: 'window' });
      for (const c of stillOpen) {
        try {
          if (c && typeof c.navigate === 'function' && c.url && c.url.indexOf(self.location.origin) === 0) {
            if (c.url.indexOf(SW_VER) === -1) {
              const base = c.url.split('#')[0].split('?')[0];
              await c.navigate(base + '?_swup=' + encodeURIComponent(SW_VER) + '&_t=' + Date.now());
            }
          }
        } catch (_) {}
      }
    } catch (_) {}
  })());
});

self.addEventListener('fetch', (e) => {
  if (e.request.method !== 'GET') return;
  let url;
  try { url = new URL(e.request.url); } catch (_) { return; }
  if (url.hostname === 'res.wx.qq.com' && url.pathname.indexOf('/we-emoji/') !== -1) {
    e.respondWith(
      caches.open('chanwan-wx-emoji-v1').then((cache) =>
        cache.match(e.request).then((cached) => {
          if (cached) return cached;
          return fetch(e.request).then((res) => {
            if (res && (res.ok || res.type === 'opaque')) {
              cache.put(e.request, res.clone()).catch(() => {});
            }
            return res;
          });
        })
      )
    );
    return;
  }
  if (url.origin !== self.location.origin) return;
  if (url.pathname.endsWith('.apk')) return;
  if (url.pathname.endsWith('/sw.js')) return;

  const isNav = e.request.mode === 'navigate' || url.pathname.endsWith('/') || url.pathname.endsWith('/index.html');

  if (isNav) {
    e.respondWith((async () => {
      const cache = await caches.open(SW_VER);
      // 1) Instant 0.02s local hit whenever current SW_VER HTML is already verified in cache!
      const cached = (await cache.match('./index.html')) || (await cache.match('./'));
      if (cached) {
        const cachedTxt = await cached.clone().text().catch(() => '');
        if (cachedTxt && cachedTxt.includes(SW_VER) && cachedTxt.includes('</html>')) {
          return new Response(cachedTxt, { status: 200, headers: { 'Content-Type': 'text/html; charset=utf-8' } });
        } else {
          await cache.delete('./index.html').catch(() => {});
          await cache.delete('./').catch(() => {});
        }
      }

      // 2) Check if an older version is cached locally so we NEVER leave Jingchan on a frozen/blank screen!
      const fallbackOld = await findAnyUsableFallbackHtmlResponse();
      if (fallbackOld) {
        try {
          const fastRes = await Promise.race([
            fetchBestCurrentSwHtml(25000).then(async (res) => {
              await cache.put('./index.html', res.clone()).catch(() => {});
              await cache.put('./', res.clone()).catch(() => {});
              await pruneOldCachesSafely();
              return res;
            }),
            new Promise((_, rej) => setTimeout(() => rej(new Error('fast_window_exceeded')), 4800))
          ]);
          if (fastRes) return fastRes;
        } catch (_) {
          // Serve usable cached app immediately (ZERO downtime!) while finishing Prime · v41 download in background!
          e.waitUntil((async () => {
            try {
              const bgRes = await fetchBestCurrentSwHtml(45000);
              await cache.put('./index.html', bgRes.clone()).catch(() => {});
              await cache.put('./', bgRes.clone()).catch(() => {});
              await pruneOldCachesSafely();
              const list = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
              list.forEach((c) => { try { c.postMessage({ type: 'SW_BG_HTML_UPDATED', ver: SW_VER }); } catch (__) {} });
            } catch (__) {}
          })());
          return fallbackOld;
        }
      }

      // 3) Cold cache: race all 5 pipes (Seoul Supabase Gzip + 3 China jsDelivr CDNs + origin)
      try {
        const freshRes = await fetchBestCurrentSwHtml(45000);
        await cache.put('./index.html', freshRes.clone()).catch(() => {});
        await cache.put('./', freshRes.clone()).catch(() => {});
        await pruneOldCachesSafely();
        return freshRes;
      } catch (_) {
        try {
          const directRes = await fetch('./index.html?_direct=' + Date.now(), { cache: 'reload' });
          if (directRes && directRes.ok) {
            const dTxt = await directRes.clone().text();
            if (dTxt && dTxt.includes('</html>') && dTxt.includes('APP_VER_NOW')) {
              if (dTxt.includes(SW_VER)) {
                await cache.put('./index.html', directRes.clone()).catch(() => {});
                await cache.put('./', directRes.clone()).catch(() => {});
                await pruneOldCachesSafely();
              }
              return new Response(dTxt, { status: 200, headers: { 'Content-Type': 'text/html; charset=utf-8' } });
            }
          }
        } catch (__) {}
        return new Response(
          '<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta http-equiv="refresh" content="3"><title>灿完时光</title></head><body style="margin:0;height:100vh;display:flex;align-items:center;justify-content:center;background:#140e24;color:#f5e6ff;font-family:sans-serif;text-align:center;padding:24px;"><div><div style="font-size:20px;font-weight:700;margin-bottom:8px;">✨ 灿完时光 직통 고속 연결 중 ✨</div><div style="font-size:13px;opacity:0.85;">正在通过首尔直连云高速加载，请稍候...</div></div></body></html>',
          { status: 200, headers: { 'Content-Type': 'text/html; charset=utf-8' } }
        );
      }
    })());
    return;
  }

  e.respondWith(
    caches.open(SW_VER).then((cache) =>
      cache.match(e.request).then((cached) => {
        if (cached) {
          e.waitUntil(
            fetch(e.request).then((res) => {
              if (res && res.ok) cache.put(e.request, res.clone()).catch(() => {});
            }).catch(() => {})
          );
          return cached;
        }
        return fetch(e.request).then((res) => {
          if (res && res.ok) cache.put(e.request, res.clone()).catch(() => {});
          return res;
        });
      })
    )
  );
});

self.addEventListener('sync', (e) => {
  if (e && e.tag === 'cw-mars-outbox-sync') {
    e.waitUntil((async () => {
      const list = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
      list.forEach((c) => {
        try { c.postMessage({ type: 'SW_BG_SYNC_FLUSH' }); } catch (_) {}
      });
    })());
  }
});

self.addEventListener('notificationclick', (e) => {
  const clickedTitle = (e.notification && e.notification.title) || '';
  const clickedBody = (e.notification && e.notification.body) || '';
  e.notification.close();
  const data = (e.notification && e.notification.data) || {};
  const tab = data.tab || 'translator';
  const base = data.url || './';
  const targetUrl = base.includes('?') ? base : `${base}?tab=${encodeURIComponent(tab)}`;
  e.waitUntil((async () => {
    try {
      if (self.registration && self.registration.getNotifications) {
        const all = await self.registration.getNotifications();
        if (Array.isArray(all)) all.forEach((n) => { try { n.close(); } catch (_) {} });
      }
      if (self.registration && typeof self.registration.setAppBadge === 'function') await self.registration.setAppBadge(0);
      if (self.registration && typeof self.registration.clearAppBadge === 'function') await self.registration.clearAppBadge();
    } catch (_) {}
    const clientList = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    for (const client of clientList) {
      if ('focus' in client) {
        client.postMessage({ type: 'NOTIF_CLICK', tab, sub: data.sub || '', title: clickedTitle, body: clickedBody });
        return client.focus();
      }
    }
    if (self.clients.openWindow) return self.clients.openWindow(targetUrl);
  })());
});

self.addEventListener('message', (e) => {
  if (!e || !e.data) return;
  if (e.data.type === 'SHOW_OS_NOTIF' && e.data.title) {
    e.waitUntil((async () => {
      try {
        if (self.registration && typeof self.registration.showNotification === 'function') {
          await self.registration.showNotification(e.data.title, e.data.opts || {});
        }
      } catch (_) {}
    })());
    return;
  }
  if (e.data.type === 'CLEAR_APP_BADGE') {
    e.waitUntil((async () => {
      try {
        if (self.registration && typeof self.registration.setAppBadge === 'function') await self.registration.setAppBadge(0);
        if (self.registration && typeof self.registration.clearAppBadge === 'function') await self.registration.clearAppBadge();
        if (typeof navigator !== 'undefined' && typeof navigator.clearAppBadge === 'function') await navigator.clearAppBadge();
        if (self.registration && self.registration.getNotifications) {
          const list = await self.registration.getNotifications();
          if (Array.isArray(list)) list.forEach((n) => { try { n.close(); } catch (_) {} });
        }
      } catch (_) {}
    })());
  } else if (e.data.type === 'LIBRA_REPAIR_SW_CACHE') {
    e.waitUntil((async () => {
      try {
        const cache = await caches.open(SW_VER);
        const freshRes = await fetchBestCurrentSwHtml(45000);
        await cache.put('./index.html', freshRes.clone());
        await cache.put('./', freshRes.clone());
        await pruneOldCachesSafely();
      } catch (_) {}
    })());
  }
});

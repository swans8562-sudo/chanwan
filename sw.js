const SW_VER = 'chanwan-sw-prime-v31';
const IMMUTABLE_VER_HTML = './cw-app-v31.html';
const CHINA_HTML_MIRRORS = [
  './cw-app-v31.html',
  './index.html',
  'https://swans8562-sudo.github.io/chanwan/cw-app-v31.html',
  'https://swans8562-sudo.github.io/chanwan/index.html',
  'https://cdn.jsdelivr.net/gh/swans8562-sudo/chanwan@main/cw-app-v31.html',
  'https://fastly.jsdelivr.net/gh/swans8562-sudo/chanwan@main/cw-app-v31.html',
  'https://gcore.jsdelivr.net/gh/swans8562-sudo/chanwan@main/cw-app-v31.html',
  'https://cdn.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html'
];
const STATIC_ASSETS = [
  './manifest_clean.json?v=38',
  './icon-192.png?v=21',
  './badge-96.png?v=23'
];

async function fetchOneVerifiedHtml(url, ms) {
  const ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
  const timer = setTimeout(() => {
    if (ctrl) { try { ctrl.abort(); } catch (_) {} }
  }, ms);
  try {
    const isJsDelivrImmutable = url.indexOf('jsdelivr.net/') !== -1 && url.indexOf('cw-app-v31.html') !== -1;
    const sep = url.indexOf('?') === -1 ? '?' : '&';
    const bustUrl = isJsDelivrImmutable ? url : (url + sep + '_swcb=' + Date.now());
    const res = await fetch(bustUrl, { cache: isJsDelivrImmutable ? 'default' : 'reload', signal: ctrl ? ctrl.signal : undefined });
    if (!res || !res.ok) throw new Error('bad_status');
    const text = await res.text();
    clearTimeout(timer);
    // STRICT ANTI-POISON RULE: NEVER accept stale v12/older HTML from any CDN mirror — MUST contain exact SW_VER!
    if (!text || !text.includes('</html>') || !text.includes('APP_VER_NOW') || !text.includes(SW_VER)) {
      throw new Error('stale_or_unverified_html');
    }
    return text;
  } catch (err) {
    clearTimeout(timer);
    throw err;
  }
}

let sharedVerifiedHtmlPromise = null;
function getDeduplicatedVerifiedHtmlText(msPrimary) {
  if (sharedVerifiedHtmlPromise) return sharedVerifiedHtmlPromise;
  sharedVerifiedHtmlPromise = new Promise((resolve, reject) => {
    let settled = false;
    let pending = CHINA_HTML_MIRRORS.length;
    const onWin = (txt) => {
      if (settled) return;
      settled = true;
      resolve(txt);
    };
    const onFail = () => {
      pending--;
      if (!settled && pending <= 0) {
        reject(new Error('all_verified_mirrors_failed'));
      }
    };
    // Race China-peered Gcore/jsDelivr immutable `cw-app-v31.html` + GitHub Pages simultaneously!
    for (let i = 0; i < CHINA_HTML_MIRRORS.length; i++) {
      const u = CHINA_HTML_MIRRORS[i];
      const budget = (u.indexOf('./') === 0) ? msPrimary : 14000;
      fetchOneVerifiedHtml(u, budget).then(onWin).catch(onFail);
    }
  }).finally(() => {
    setTimeout(() => { sharedVerifiedHtmlPromise = null; }, 1500);
  });
  return sharedVerifiedHtmlPromise;
}

async function fetchBestCurrentSwHtml(msPrimary) {
  const txt = await getDeduplicatedVerifiedHtmlText(msPrimary);
  return new Response(txt, {
    status: 200,
    headers: { 'Content-Type': 'text/html; charset=utf-8' }
  });
}

self.addEventListener('install', (e) => {
  // Activate in 0ms without blocking so even a 2-second Huawei Browser open immediately starts evicting Prime · v12!
  self.skipWaiting();
  e.waitUntil(
    caches.open(SW_VER).then((cache) =>
      Promise.race([
        Promise.allSettled(STATIC_ASSETS.map((u) => cache.add(u))),
        new Promise((r) => setTimeout(r, 1000))
      ])
    ).catch(() => {})
  );
});

self.addEventListener('activate', (e) => {
  e.waitUntil((async () => {
    // 1) Destroy Prime · v12 and ALL older caches in 0.01s!
    const keys = await caches.keys();
    await Promise.all(
      keys
        .filter((k) => k !== SW_VER && k !== 'chanwan-wx-emoji-v1')
        .map((k) => caches.delete(k))
    );

    // 2) Pre-warm verified Prime · v31 HTML from zero-cache `cw-app-v31.html` CDN BEFORE `clients.claim()`
    //    (capped at 4.2s race so Huawei Browser never kills activate; download continues in background if >4.2s!)
    const cache = await caches.open(SW_VER);
    const warmJob = fetchBestCurrentSwHtml(35000).then(async (freshHtml) => {
      if (freshHtml) {
        await cache.put('./index.html', freshHtml.clone());
        await cache.put('./', freshHtml.clone());
        await cache.put(IMMUTABLE_VER_HTML, freshHtml.clone());
      }
      return true;
    }).catch(() => false);

    await Promise.race([warmJob, new Promise((r) => setTimeout(r, 4200))]);
    await self.clients.claim();

    const notifyAndNavigateClients = async () => {
      const winClients = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
      winClients.forEach((c) => {
        try { c.postMessage({ type: 'SW_BG_HTML_UPDATED', ver: SW_VER }); } catch (_) {}
      });
      await new Promise((r) => setTimeout(r, 220));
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
    };
    await notifyAndNavigateClients();
    warmJob.then((ok) => { if (ok) notifyAndNavigateClients().catch(() => {}); });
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

  const isNav = e.request.mode === 'navigate' || url.pathname.endsWith('/') || url.pathname.endsWith('/index.html') || url.pathname.endsWith('/cw-app-v31.html');
  const forcePurge = url.search.indexOf('_purge=') !== -1 || url.search.indexOf('force_ota=1') !== -1;

  if (isNav) {
    e.respondWith((async () => {
      const cache = await caches.open(SW_VER);
      if (!forcePurge) {
        const cached = (await cache.match('./index.html')) || (await cache.match('./')) || (await cache.match(IMMUTABLE_VER_HTML));
        if (cached) {
          const cachedTxt = await cached.clone().text().catch(() => '');
          if (cachedTxt && cachedTxt.includes(SW_VER)) {
            return cached;
          } else {
            await cache.delete('./index.html').catch(() => {});
            await cache.delete('./').catch(() => {});
          }
        }
      }
      try {
        const freshRes = await fetchBestCurrentSwHtml(35000);
        await cache.put('./index.html', freshRes.clone()).catch(() => {});
        await cache.put('./', freshRes.clone()).catch(() => {});
        await cache.put(IMMUTABLE_VER_HTML, freshRes.clone()).catch(() => {});
        return freshRes;
      } catch (_) {
        try {
          const directRes = await fetch('./cw-app-v31.html?_direct=' + Date.now(), { cache: 'reload' });
          if (directRes && directRes.ok) {
            const dTxt = await directRes.clone().text();
            if (dTxt && dTxt.includes('</html>') && dTxt.includes('APP_VER_NOW')) {
              if (dTxt.includes(SW_VER)) {
                await cache.put('./index.html', directRes.clone()).catch(() => {});
                await cache.put('./', directRes.clone()).catch(() => {});
              }
              return new Response(dTxt, { status: 200, headers: { 'Content-Type': 'text/html; charset=utf-8' } });
            }
          }
        } catch (__) {}
        return new Response(
          '<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta http-equiv="refresh" content="2"><title>灿完时光</title></head><body style="margin:0;height:100vh;display:flex;align-items:center;justify-content:center;background:#140e24;color:#f5e6ff;font-family:sans-serif;text-align:center;padding:24px;"><div><div style="font-size:20px;font-weight:700;margin-bottom:8px;">✨ 灿完时光 최신 버전 연결 중 ✨</div><div style="font-size:13px;opacity:0.85;">正在极速切换至最新版本 · 2秒后自动进入...</div></div></body></html>',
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
        const keys = await caches.keys();
        await Promise.all(keys.filter((k) => k !== SW_VER && k !== 'chanwan-wx-emoji-v1').map((k) => caches.delete(k)));
        const cache = await caches.open(SW_VER);
        const freshRes = await fetchBestCurrentSwHtml(35000);
        await cache.put('./index.html', freshRes.clone());
        await cache.put('./', freshRes.clone());
        await cache.put(IMMUTABLE_VER_HTML, freshRes.clone());
      } catch (_) {}
    })());
  }
});

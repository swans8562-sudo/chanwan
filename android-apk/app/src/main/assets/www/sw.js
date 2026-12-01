const SW_VER = 'chanwan-sw-prime-v19';
const CHINA_HTML_MIRRORS = [
  './index.html',
  'https://testingcf.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html',
  'https://gcore.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html',
  'https://fastly.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html'
];
const STATIC_ASSETS = [
  './manifest_clean.json?v=38',
  './icon-192.png?v=21',
  './badge-96.png?v=23'
];

async function fetchOneHtmlWithTimeout(url, ms, requireCurrentSwVer) {
  const ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
  const timer = setTimeout(() => {
    if (ctrl) { try { ctrl.abort(); } catch (_) {} }
  }, ms);
  try {
    const sep = url.indexOf('?') === -1 ? '?' : '&';
    const bustUrl = url + sep + '_swcb=' + Date.now();
    const res = await fetch(bustUrl, { cache: 'no-store', signal: ctrl ? ctrl.signal : undefined });
    if (!res || !res.ok) throw new Error('bad_status');
    const text = await res.text();
    clearTimeout(timer);
    if (!text || !text.includes('</html>') || !text.includes('APP_VER_NOW')) {
      throw new Error('unverified_html');
    }
    if (requireCurrentSwVer && !text.includes(SW_VER)) {
      throw new Error('stale_mirror_ver');
    }
    return new Response(text, {
      status: 200,
      headers: { 'Content-Type': 'text/html; charset=utf-8' }
    });
  } catch (err) {
    clearTimeout(timer);
    throw err;
  }
}

async function fetchBestVerifiedHtml(msTotal, requireCurrentSwVer) {
  // Race China-fast CDN mirrors just 400ms after primary origin so Qingdao Huawei Browser never waits on github.io!
  return await new Promise((resolve, reject) => {
    let settled = false;
    let pending = 1;
    let mirrorTimer = null;
    const onWin = (resp) => {
      if (settled) return;
      settled = true;
      if (mirrorTimer) clearTimeout(mirrorTimer);
      resolve(resp);
    };
    const onFail = () => {
      pending--;
      if (!settled && pending <= 0) {
        reject(new Error('all_html_mirrors_failed'));
      }
    };
    fetchOneHtmlWithTimeout(CHINA_HTML_MIRRORS[0], msTotal, requireCurrentSwVer).then(onWin).catch(onFail);
    mirrorTimer = setTimeout(() => {
      if (settled) return;
      for (let i = 1; i < CHINA_HTML_MIRRORS.length; i++) {
        pending++;
        fetchOneHtmlWithTimeout(CHINA_HTML_MIRRORS[i], Math.max(6500, msTotal - 400), true).then(onWin).catch(onFail);
      }
    }, 400);
  });
}

self.addEventListener('install', (e) => {
  e.waitUntil((async () => {
    const cache = await caches.open(SW_VER);
    // Bound pre-fetch tightly (8.5s) and static assets (2.2s) so slow github.io NEVER delays skipWaiting() when Jingchan opens tab briefly!
    try {
      const freshHtml = await fetchBestVerifiedHtml(8500, true).catch(() => fetchBestVerifiedHtml(6500, false));
      if (freshHtml) {
        await cache.put('./index.html', freshHtml.clone());
        await cache.put('./', freshHtml.clone());
      }
    } catch (_) {}
    await Promise.race([
      Promise.allSettled(STATIC_ASSETS.map((u) => cache.add(u))),
      new Promise((r) => setTimeout(r, 2200))
    ]);
    await self.skipWaiting();
  })());
});

self.addEventListener('activate', (e) => {
  e.waitUntil((async () => {
    const keys = await caches.keys();
    await Promise.all(
      keys
        .filter((k) => k !== SW_VER && k !== 'chanwan-wx-emoji-v1')
        .map((k) => caches.delete(k))
    );
    await self.clients.claim();
    const winClients = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    winClients.forEach((c) => {
      try { c.postMessage({ type: 'SW_BG_HTML_UPDATED', ver: SW_VER }); } catch (_) {}
    });
    // Guarantee stuck older tabs (like Prime · v12 with scoped RUNNING_SW_VER) auto-navigate into Prime · v19!
    await new Promise((r) => setTimeout(r, 650));
    const stillOpen = await self.clients.matchAll({ type: 'window' });
    for (const c of stillOpen) {
      try {
        if (c && typeof c.navigate === 'function' && c.url && c.url.indexOf(self.location.origin) === 0) {
          await c.navigate(c.url);
        }
      } catch (_) {}
    }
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
  const forcePurge = url.search.indexOf('_purge=') !== -1 || url.search.indexOf('force_ota=1') !== -1;

  if (isNav) {
    e.respondWith((async () => {
      const cache = await caches.open(SW_VER);
      if (!forcePurge) {
        const cached = (await cache.match('./index.html')) || (await cache.match('./'));
        if (cached) {
          e.waitUntil(
            fetchBestVerifiedHtml(20000, false).then(async (bgRes) => {
              const bgTxt = await bgRes.clone().text();
              await cache.put('./index.html', bgRes.clone()).catch(() => {});
              await cache.put('./', bgRes.clone()).catch(() => {});
              if (!bgTxt.includes(SW_VER)) {
                const wins = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
                wins.forEach((c) => { try { c.postMessage({ type: 'SW_BG_HTML_UPDATED', ver: 'newer' }); } catch (_) {} });
              }
            }).catch(() => {})
          );
          return cached;
        }
      }
      try {
        const freshRes = await fetchBestVerifiedHtml(14000, false);
        await cache.put('./index.html', freshRes.clone()).catch(() => {});
        await cache.put('./', freshRes.clone()).catch(() => {});
        return freshRes;
      } catch (_) {
        const fallbackCached = (await cache.match('./index.html')) || (await cache.match('./'));
        if (fallbackCached) return fallbackCached;
        return new Response(
          '<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta http-equiv="refresh" content="3"><title>灿完时光</title></head><body style="margin:0;height:100vh;display:flex;align-items:center;justify-content:center;background:#140e24;color:#f5e6ff;font-family:sans-serif;text-align:center;padding:24px;"><div><div style="font-size:20px;font-weight:700;margin-bottom:8px;">✨ 灿完时光 ✨</div><div style="font-size:13px;opacity:0.85;">네트워크 재연결 중 · 正在自动重连 (3초 후 자동 복구)...</div></div></body></html>',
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
        const freshRes = await fetchBestVerifiedHtml(14000, false);
        await cache.put('./index.html', freshRes.clone());
        await cache.put('./', freshRes.clone());
      } catch (_) {}
    })());
  }
});

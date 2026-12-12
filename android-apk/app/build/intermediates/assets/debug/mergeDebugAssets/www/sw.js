const __CW_ACTIVE_CACHE = 'chanwan-sw-royal-v1019';
const SW_VER = 'chanwan-sw-royal-v1019';
/* legacy-apk-ota-floor: Prime · v1019 */
const SB_OTA_URL = 'https://zdqkyftqogfgbfcxdmfh.supabase.co';
const SB_OTA_KEY = 'sb_publishable_iwXcMp6Fee8bJofcYC19bg_AvOMJewt';
const IMMUTABLE_VER_HTML = './index.html';
const CHINA_HTML_MIRRORS = [
  'https://chanwan.onrender.com/index.html',
  'https://testingcf.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html',
  'https://gcore.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html',
  'https://fastly.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html',
  './index.html'
];
const STATIC_ASSETS = [
  './manifest_clean.json?v=46',
  './icon-192.png?v=21',
  './badge-96.png?v=23'
];

function verifySwHtmlText(text, allowRecentModernFallback) {
  if (!text || !text.includes('</html>') || !text.includes('APP_VER_NOW')) {
    throw new Error('stale_or_unverified_html');
  }
  if (!text.includes(SW_VER)) {
    if (allowRecentModernFallback) {
      // STRICT ANTI-V12 GUARD: NEVER accept legacy Prime · v12 or pre-v100 HTML,
      // while allowing modern Prime · v100+ HTML during 1~2 min Render/jsDelivr deploy propagation so Jingchan is NEVER locked out!
      const m = text.match(/chanwan-sw-(?:royal|prime)-v(\d+)/);
      const verNum = m ? parseInt(m[1], 10) : 0;
      if (verNum >= 100 || /Royal\s*·\s*v\d+/i.test(text)) return text;
    }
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

async function fetchSbGzipForTargetVer(targetVer, ctrl) {
  const keys = [0, 1, 2].map((i) => 'cw_ota_gz_' + targetVer + '_' + i);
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
    if (p && p.v === 'cw_ota_gz_v1' && p.swVer === targetVer && typeof p.idx === 'number' && typeof p.data === 'string') {
      byIdx[p.idx] = p.data;
    }
  }
  if (!byIdx[0] || !byIdx[1] || !byIdx[2]) throw new Error('sb_ota_missing_part');
  const gzBytes = swB64ToBytes(byIdx[0] + byIdx[1] + byIdx[2]);
  const stream = new Blob([gzBytes]).stream().pipeThrough(new DecompressionStream('gzip'));
  return await new Response(stream).text();
}

async function fetchSeoulSupabaseGzipOtaHtml(ms, allowModernFallback) {
  if (typeof DecompressionStream === 'undefined') throw new Error('no_ds');
  const ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
  const timer = setTimeout(() => { if (ctrl) { try { ctrl.abort(); } catch (_) {} } }, ms);
  try {
    try {
      const exactTxt = await fetchSbGzipForTargetVer(SW_VER, ctrl);
      clearTimeout(timer);
      return verifySwHtmlText(exactTxt, false);
    } catch (exactErr) {
      if (!allowModernFallback) throw exactErr;
      // Fallback to latest seeded Seoul Cloud Gzip (`cw_ota_gz_latest`) if Suwan's phone hasn't seeded SW_VER yet!
      const metaRes = await fetch(SB_OTA_URL + '/rest/v1/couple_sync_state?room_id=eq.cw_ota_gz_latest&select=payload', {
        cache: 'no-store',
        headers: { 'apikey': SB_OTA_KEY },
        signal: ctrl ? ctrl.signal : undefined
      });
      if (!metaRes || !metaRes.ok) throw exactErr;
      const metaRows = await metaRes.json();
      const latestVer = metaRows && metaRows[0] && metaRows[0].payload && metaRows[0].payload.swVer;
      const mNum = String(latestVer || '').match(/chanwan-sw-(?:royal|prime)-v(\d+)/);
      if (!latestVer || !mNum || parseInt(mNum[1], 10) < 100) throw exactErr;
      const fbTxt = await fetchSbGzipForTargetVer(latestVer, ctrl);
      clearTimeout(timer);
      return verifySwHtmlText(fbTxt, true);
    }
  } catch (err) {
    clearTimeout(timer);
    throw err;
  }
}

async function fetchOneVerifiedHtml(url, ms, delayMs, allowModernFallback) {
  if (delayMs > 0) await new Promise((r) => setTimeout(r, delayMs));
  const ctrl = typeof AbortController !== 'undefined' ? new AbortController() : null;
  const timer = setTimeout(() => {
    if (ctrl) { try { ctrl.abort(); } catch (_) {} }
  }, ms);
  try {
    const isCrossOrigin = /^https?:\/\//i.test(url) && (!self.location || url.indexOf(self.location.origin) !== 0);
    const sep = url.indexOf('?') === -1 ? '?' : '&';
    const bustUrl = url + sep + '_swv=' + encodeURIComponent(SW_VER) + '&_swcb=' + Math.floor(Date.now() / 15000);
    const res = await fetch(bustUrl, {
      cache: 'no-cache',
      mode: isCrossOrigin ? 'cors' : 'same-origin',
      signal: ctrl ? ctrl.signal : undefined
    });
    if (!res || !res.ok) throw new Error('bad_status');
    const text = await res.text();
    clearTimeout(timer);
    return verifySwHtmlText(text, !!allowModernFallback);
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
let __swMemVerifiedHtmlTxt = '';
function getDeduplicatedVerifiedHtmlText(msPrimary, allowModernRescue) {
  if (sharedVerifiedHtmlPromise) return sharedVerifiedHtmlPromise;
  const budget = Math.max(Number(msPrimary) || 0, 32000);
  sharedVerifiedHtmlPromise = (async () => {
    // Royal · v19 (Qingdao Zero-Lockout & Render Cold-Wake Survival Engine):
    // 1) Give same-origin ./index.html up to 35s so Render free-tier wake/redeploy (25~32s) NEVER gets prematurely aborted at 9.5s!
    // 2) Simultaneously hedge at +450ms with 900KB Seoul Supabase Gzip (0.6s in Qingdao!) and +1100ms China mirrors (`chanwan.onrender.com` + `testingcf.jsdelivr.net`).
    // 3) If exact SW_VER is still propagating across CDNs/Render, rescue immediately with verified modern Prime · v100+ HTML so Jingchan's app ALWAYS opens!
    const runStaggeredLowBwWave = async (waveMs, allowFallbackNow) => {
      const isDirectFastHost = !!(self.location && self.location.hostname && self.location.hostname.indexOf('github.io') === -1);
      const staggeredGzip = (delayMs, budgetMs, allowFb) => new Promise((resolve, reject) => {
        setTimeout(() => { fetchSeoulSupabaseGzipOtaHtml(budgetMs, allowFb).then(resolve, reject); }, delayMs);
      });
      try {
        return await racePromisesAny(isDirectFastHost ? [
          fetchSeoulSupabaseGzipOtaHtml(Math.min(waveMs, 12000), allowFallbackNow),
          fetchOneVerifiedHtml('./index.html', Math.max(waveMs, 35000), 0, allowFallbackNow),
          fetchOneVerifiedHtml(CHINA_HTML_MIRRORS[1], Math.min(waveMs, 16000), 750, allowFallbackNow)
        ] : [
          fetchSeoulSupabaseGzipOtaHtml(Math.min(waveMs, 12000), allowFallbackNow),
          fetchOneVerifiedHtml(CHINA_HTML_MIRRORS[0], Math.max(waveMs, 32000), 200, allowFallbackNow),
          fetchOneVerifiedHtml('./index.html', Math.min(waveMs, 22000), 400, allowFallbackNow),
          fetchOneVerifiedHtml(CHINA_HTML_MIRRORS[1], Math.min(waveMs, 16000), 1100, allowFallbackNow)
        ]);
      } catch (_) {
        return await racePromisesAny([
          fetchSeoulSupabaseGzipOtaHtml(14000, true),
          fetchOneVerifiedHtml(CHINA_HTML_MIRRORS[0], 32000, 0, true),
          fetchOneVerifiedHtml(CHINA_HTML_MIRRORS[1], 18000, 200, true),
          fetchOneVerifiedHtml(CHINA_HTML_MIRRORS[2], 18000, 800, true)
        ]);
      }
    };
    try {
      return await runStaggeredLowBwWave(budget, false);
    } catch (_) {
      if (allowModernRescue === false) throw new Error('exact_ver_not_ready');
      return await runStaggeredLowBwWave(36000, true);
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

async function fetchBestCurrentSwHtml(msPrimary, allowModernRescue) {
  const txt = await getDeduplicatedVerifiedHtmlText(msPrimary, allowModernRescue);
  const exact = txt.includes(SW_VER);
  if (exact) __swMemVerifiedHtmlTxt = txt;
  return {
    isExactVer: exact,
    response: new Response(txt, {
      status: 200,
      headers: { 'Content-Type': 'text/html; charset=utf-8' }
    })
  };
}

const __cwClientVerAckMap = new Map();
const __cwNavigatedStaleClients = new Set();
let __cwLastRescueSweepTs = 0;

async function ensureSwMemVerifiedHtmlReady() {
  if (__swMemVerifiedHtmlTxt && __swMemVerifiedHtmlTxt.includes(SW_VER) && __swMemVerifiedHtmlTxt.includes('</html>')) {
    return true;
  }
  try {
    const cache = await caches.open(SW_VER);
    const hit = (await cache.match('./index.html')) || (await cache.match('./'));
    if (hit) {
      const txt = await hit.clone().text().catch(() => '');
      if (txt && txt.includes(SW_VER) && txt.includes('</html>')) {
        __swMemVerifiedHtmlTxt = txt;
        return true;
      }
    }
  } catch (_) {}
  return false;
}

async function rescueStaleWindowClientsIfReady() {
  const nowR = Date.now();
  if ((nowR - __cwLastRescueSweepTs) < 3500) return;
  const ready = await ensureSwMemVerifiedHtmlReady();
  if (!ready) return;
  __cwLastRescueSweepTs = nowR;
  try {
    const winClients = await self.clients.matchAll({ type: 'window', includeUncontrolled: false });
    const candidates = winClients.filter((c) => {
      if (!c || !c.id || !c.url || __cwNavigatedStaleClients.has(c.id)) return false;
      if (self.location && c.url.indexOf(self.location.origin) !== 0) return false;
      if (c.url.indexOf('.apk') !== -1) return false;
      const ack = __cwClientVerAckMap.get(c.id);
      if (ack && ack.swVer === SW_VER) return false;
      return true;
    });
    if (!candidates.length) return;
    candidates.forEach((c) => {
      try { c.postMessage({ type: 'SW_QUERY_CLIENT_VER', ver: SW_VER, clientId: c.id }); } catch (_) {}
    });
    await new Promise((r) => setTimeout(r, 550));
    candidates.forEach((c) => {
      const ack = __cwClientVerAckMap.get(c.id);
      if (!ack || ack.swVer !== SW_VER) {
        try { c.postMessage({ type: 'SW_QUERY_CLIENT_VER', ver: SW_VER, clientId: c.id }); } catch (_) {}
      }
    });
    await new Promise((r) => setTimeout(r, 850));
    for (const c of candidates) {
      if (__cwNavigatedStaleClients.has(c.id)) continue;
      const ack = __cwClientVerAckMap.get(c.id);
      if (ack && ack.swVer === SW_VER) continue;
      if (ack && ack.typingHot) continue;
      __cwNavigatedStaleClients.add(c.id);
      try {
        if (typeof c.navigate === 'function') {
          const navU = new URL(c.url);
          navU.searchParams.set('_swv', SW_VER);
          await c.navigate(navU.toString());
        }
      } catch (_) {}
    }
  } catch (_) {}
}

self.addEventListener('install', (e) => {
  self.skipWaiting();
});

self.addEventListener('activate', (e) => {
  // Royal · v19 Zero-Deadlock 0ms Activation:
  // Claim clients IMMEDIATELY without awaiting network fetches or client.navigate() inside e.waitUntil
  // (awaiting network/navigate inside activate blocks ALL browser navigation requests in Chromium/Huawei Browser!).
  e.waitUntil((async () => {
    await self.clients.claim();
    try {
      const winClients = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
      winClients.forEach((c) => {
        try { c.postMessage({ type: 'SW_BG_HTML_UPDATED', ver: SW_VER }); } catch (_) {}
      });
    } catch (_) {}
  })());

  // Warm verified HTML & static icons asynchronously in background AFTER activate has already completed in 0ms!
  (async () => {
    try {
      const cache = await caches.open(SW_VER);
      const existing = (await cache.match('./index.html')) || (await cache.match('./'));
      let hasVerified = false;
      if (existing) {
        const exTxt = await existing.clone().text().catch(() => '');
        if (exTxt && exTxt.includes(SW_VER) && exTxt.includes('</html>')) hasVerified = true;
      }
      if (!hasVerified) {
        const resObj = await fetchBestCurrentSwHtml(28000, false).catch(() => null);
        if (resObj && resObj.isExactVer && resObj.response) {
          await cache.put('./index.html', resObj.response.clone());
          await cache.put('./', resObj.response.clone());
          await pruneOldCachesSafely();
          await rescueStaleWindowClientsIfReady();
        }
      } else {
        await pruneOldCachesSafely();
        await rescueStaleWindowClientsIfReady();
      }
      Promise.allSettled(STATIC_ASSETS.map((u) => cache.add(u))).catch(() => {});
    } catch (_) {}
  })();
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
    if (__swMemVerifiedHtmlTxt) {
      e.respondWith(new Response(__swMemVerifiedHtmlTxt, {
        status: 200,
        headers: { 'Content-Type': 'text/html; charset=utf-8' }
      }));
      return;
    }
    e.respondWith((async () => {
      const cache = await caches.open(SW_VER);
      const cached = (await cache.match('./index.html')) || (await cache.match('./'));
      if (cached) {
        cached.clone().text().then((t) => { if (t && t.includes(SW_VER)) __swMemVerifiedHtmlTxt = t; }).catch(() => {});
        return cached;
      }

      const fallbackOld = await findAnyUsableFallbackHtmlResponse();
      if (fallbackOld) {
        e.waitUntil((async () => {
          try {
            const bgObj = await fetchBestCurrentSwHtml(32000, false);
            if (bgObj && bgObj.isExactVer && bgObj.response) {
              await cache.put('./index.html', bgObj.response.clone()).catch(() => {});
              await cache.put('./', bgObj.response.clone()).catch(() => {});
              await pruneOldCachesSafely();
              const list = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
              list.forEach((c) => { try { c.postMessage({ type: 'SW_BG_HTML_UPDATED', ver: SW_VER }); } catch (__) {} });
            }
          } catch (__) {}
        })());
        return fallbackOld;
      }

      try {
        const freshObj = await fetchBestCurrentSwHtml(38000, true);
        if (freshObj && freshObj.isExactVer && freshObj.response) {
          await cache.put('./index.html', freshObj.response.clone()).catch(() => {});
          await cache.put('./', freshObj.response.clone()).catch(() => {});
          await pruneOldCachesSafely();
        }
        return freshObj.response;
      } catch (_) {
        // Last-resort direct passthrough fetch without SW abort before showing gentle 15s retry screen
        try {
          const directPassthrough = await fetch('./index.html', { cache: 'default' });
          if (directPassthrough && directPassthrough.ok) return directPassthrough;
        } catch (__) {}
        return new Response(
          '<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta http-equiv="refresh" content="15"><title>灿完时光</title></head><body style="margin:0;height:100vh;display:flex;align-items:center;justify-content:center;background:#140e24;color:#f5e6ff;font-family:sans-serif;text-align:center;padding:24px;"><div><div style="font-size:20px;font-weight:700;margin-bottom:10px;">✨ 灿完时光 正在唤醒服务器 ✨</div><div style="font-size:13px;opacity:0.88;line-height:1.6;margin-bottom:16px;">服务器刚完成更新正在启动（约需15~30秒），将自动为您打开 💜</div><button onclick="location.reload()" style="background:#e85d9e;color:#fff;border:0;padding:10px 22px;border-radius:999px;font-size:13px;font-weight:700;">立即重试打开</button></div></body></html>',
          { status: 200, headers: { 'Content-Type': 'text/html; charset=utf-8' } }
        );
      }
    })());
    return;
  }

  if (__swMemVerifiedHtmlTxt && (Date.now() - __cwLastRescueSweepTs) > 12000) {
    rescueStaleWindowClientsIfReady().catch(() => {});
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
  if (e.data.type === 'CW_CLIENT_VER_ACK') {
    const cid = (e.source && e.source.id) || e.data.clientId || '';
    if (cid) {
      __cwClientVerAckMap.set(cid, {
        swVer: String(e.data.swVer || ''),
        typingHot: !!e.data.typingHot,
        ts: Date.now()
      });
    }
    return;
  }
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
        const freshObj = await fetchBestCurrentSwHtml(40000, false);
        if (freshObj && freshObj.isExactVer && freshObj.response) {
          await cache.put('./index.html', freshObj.response.clone());
          await cache.put('./', freshObj.response.clone());
          await pruneOldCachesSafely();
          await rescueStaleWindowClientsIfReady();
        }
      } catch (_) {}
    })());
  }
});

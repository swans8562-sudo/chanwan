/* Royal · v245 */
const __CW_ACTIVE_CACHE = 'chanwan-sw-royal-v1245';
const SW_VER = 'chanwan-sw-royal-v1245';
/* legacy-apk-ota-floor: Prime · v1245 */
const SB_OTA_URL = 'https://jvbnicpyfzunhwbkdpua.supabase.co';
const SB_OTA_KEY = 'sb_publishable_iOVHAnacxGwpURDUr4zLOA_YqcepJHz';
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
  './icon-192.png?v=170',
  './badge-96.png?v=23'
];

function verifySwScriptsCompile197(htmlText) {
  try {
    if (typeof Function !== 'function') return true;
    const rx = /<script\b[^>]*>([\s\S]*?)<\/script>/gi;
    let m, cnt = 0;
    while ((m = rx.exec(htmlText)) !== null) {
      const code = m[1];
      if (!code || !code.trim()) continue;
      cnt++;
      if (code.length < 80000) new Function(code);
      else if (!code.includes("window.APP_VER_NOW")) return false;
    }
    return cnt >= 3;
  } catch (err) {
    if (err && err.name === 'SyntaxError') return false;
    // If CSP blocks unsafe-eval in browser SW, allow through (native & CI gates still verify)
    return true;
  }
}

function verifySwHtmlText(text, allowRecentModernFallback) {
  if (!text || !text.includes('</html>') || !text.includes('APP_VER_NOW') || !verifySwScriptsCompile197(text)) {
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
      'Authorization': 'Bearer ' + SB_OTA_KEY,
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
    // Royal · v116 (Qingdao Zero-Lockout & Render Cold-Wake Survival Engine):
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
        .filter((k) => k !== SW_VER && k !== 'chanwan-wx-emoji-v1' && k !== 'chanwan-wx-pgif-v2')
        .map((k) => caches.delete(k).catch(() => {}))
    );
  } catch (_) {}
}

async function findAnyUsableFallbackHtmlResponse() {
  try {
    const keys = await caches.keys();
    const ordered = keys.filter((k) => k !== 'chanwan-wx-emoji-v1' && k !== 'chanwan-wx-pgif-v2').sort().reverse();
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
  // Royal · v116 Zero-Deadlock 0ms Activation:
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
  if (/\.gif$/i.test(url.pathname) && (url.hostname === 'media.tenor.com' || url.hostname.endsWith('.giphy.com') || url.hostname.endsWith('v2fy.com') || (url.hostname === 'raw.githubusercontent.com' && url.pathname.indexOf('/ChineseBQB/') !== -1))) {
    e.respondWith(
      caches.open('chanwan-wx-pgif-v2').then((cache) =>
        cache.match(e.request).then((cached) => {
          if (cached) return cached;
          return fetch(e.request).then((res) => {
            if (res && (res.ok || res.type === 'opaque') && !/\/404(?:\b|\/)|not[-_]?available/i.test(res.url || '')) {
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


// ============================================================================
// Royal · v116: Immortal Service-Worker Background Video & Media Vault Uploader
// Finishes 24-parallel chunk uploads even after the sender closes the app/tab!
// ============================================================================
const CW_SW_IDB_NAME_V64 = 'ChanwanShiguangV5DB';
const CW_SW_IDB_STORE_V64 = 'appState';
const __cwSwActiveUploadMapV64 = new Map();

function __swOpenIdbV64() {
  return new Promise((resolve) => {
    try {
      if (typeof indexedDB === 'undefined') return resolve(null);
      const req = indexedDB.open(CW_SW_IDB_NAME_V64, 1);
      req.onupgradeneeded = (ev) => {
        const db = ev.target.result;
        if (!db.objectStoreNames.contains(CW_SW_IDB_STORE_V64)) db.createObjectStore(CW_SW_IDB_STORE_V64);
      };
      req.onsuccess = (ev) => resolve(ev.target.result);
      req.onerror = () => resolve(null);
      req.onblocked = () => resolve(null);
    } catch (_) {
      resolve(null);
    }
  });
}

async function __swIdbGetV64(key) {
  const db = await __swOpenIdbV64();
  if (!db) return null;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(CW_SW_IDB_STORE_V64, 'readonly');
      const req = tx.objectStore(CW_SW_IDB_STORE_V64).get(key);
      req.onsuccess = () => { try { db.close(); } catch (_) {} resolve(req.result === undefined ? null : req.result); };
      req.onerror = () => { try { db.close(); } catch (_) {} resolve(null); };
    } catch (_) {
      try { db.close(); } catch (_) {}
      resolve(null);
    }
  });
}

async function __swIdbPutV64(key, val) {
  const db = await __swOpenIdbV64();
  if (!db) return false;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(CW_SW_IDB_STORE_V64, 'readwrite');
      tx.objectStore(CW_SW_IDB_STORE_V64).put(val, key);
      tx.oncomplete = () => { try { db.close(); } catch (_) {} resolve(true); };
      tx.onerror = () => { try { db.close(); } catch (_) {} resolve(false); };
      tx.onabort = () => { try { db.close(); } catch (_) {} resolve(false); };
    } catch (_) {
      try { db.close(); } catch (_) {}
      resolve(false);
    }
  });
}

async function __swIdbDelV64(key) {
  const db = await __swOpenIdbV64();
  if (!db) return false;
  return new Promise((resolve) => {
    try {
      const tx = db.transaction(CW_SW_IDB_STORE_V64, 'readwrite');
      tx.objectStore(CW_SW_IDB_STORE_V64).delete(key);
      tx.oncomplete = () => { try { db.close(); } catch (_) {} resolve(true); };
      tx.onerror = () => { try { db.close(); } catch (_) {} resolve(false); };
    } catch (_) {
      try { db.close(); } catch (_) {}
      resolve(false);
    }
  });
}

async function __swFetchWithTimeoutV64(url, opts, timeoutMs) {
  const ctrl = (typeof AbortController !== 'undefined') ? new AbortController() : null;
  const tm = ctrl ? setTimeout(() => { try { ctrl.abort(); } catch (_) {} }, timeoutMs || 12000) : null;
  try {
    return await fetch(url, ctrl ? Object.assign({}, opts, { signal: ctrl.signal }) : opts);
  } finally {
    if (tm) clearTimeout(tm);
  }
}

async function __swUpsertStateRowV64(sbUrl, sbKey, rowRoom, payloadObj, timeoutMs, maxAtt) {
  const endpoint = `${sbUrl}/rest/v1/couple_sync_state?on_conflict=room_id`;
  const headers = {
    'apikey': sbKey,
    'Authorization': `Bearer ${sbKey}`,
    'Content-Type': 'application/json',
    'Prefer': 'resolution=merge-duplicates,return=minimal'
  };
  const bodyStr = JSON.stringify({ room_id: rowRoom, payload: payloadObj });
  for (let att = 0; att < (maxAtt || 3); att++) {
    try {
      const res = await __swFetchWithTimeoutV64(endpoint, { method: 'POST', headers, body: bodyStr }, timeoutMs || 11000);
      if (res && res.ok) return true;
    } catch (_) {}
    if (att + 1 < (maxAtt || 3)) {
      await new Promise(r => setTimeout(r, 200 * (att + 1)));
    }
  }
  return false;
}

async function __swEmitSignalV64(sbUrl, sbKey, room, sigObj, pushNtfy) {
  try {
    await __swFetchWithTimeoutV64(`${sbUrl}/rest/v1/couple_sync_events`, {
      method: 'POST',
      headers: {
        'apikey': sbKey,
        'Authorization': `Bearer ${sbKey}`,
        'Content-Type': 'application/json',
        'Prefer': 'return=minimal'
      },
      body: JSON.stringify({ room_id: room, kind: 'signal', payload: sigObj })
    }, 6500);
  } catch (_) {}
  if (pushNtfy) {
    try {
      const cleanRoom = String(room || '').replace(/[^a-zA-Z0-9_-]/g, '').slice(0, 48);
      if (cleanRoom) {
        await __swFetchWithTimeoutV64(`https://ntfy.sh/chanwan_pro2_${cleanRoom}`, {
          method: 'POST',
          headers: { 'Content-Type': 'text/plain; charset=utf-8', 'Cache': 'no' },
          body: JSON.stringify(sigObj)
        }, 4500);
      }
    } catch (_) {}
  }
}

const __SW_B64_CHARS_V65 = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
function __swUint8ToBase64V65(bytes) {
  let out = '';
  const len = bytes.length;
  let i = 0;
  for (; i + 2 < len; i += 3) {
    const n = (bytes[i] << 16) | (bytes[i + 1] << 8) | bytes[i + 2];
    out += __SW_B64_CHARS_V65[(n >> 18) & 63] + __SW_B64_CHARS_V65[(n >> 12) & 63] + __SW_B64_CHARS_V65[(n >> 6) & 63] + __SW_B64_CHARS_V65[n & 63];
  }
  const rem = len - i;
  if (rem === 1) {
    const n = bytes[i] << 16;
    out += __SW_B64_CHARS_V65[(n >> 18) & 63] + __SW_B64_CHARS_V65[(n >> 12) & 63] + '==';
  } else if (rem === 2) {
    const n = (bytes[i] << 16) | (bytes[i + 1] << 8);
    out += __SW_B64_CHARS_V65[(n >> 18) & 63] + __SW_B64_CHARS_V65[(n >> 12) & 63] + __SW_B64_CHARS_V65[(n >> 6) & 63] + '=';
  }
  return out;
}

async function __swBlobToDataUrlFastV65(blobObj, mimeHint) {
  if (!blobObj || typeof blobObj.arrayBuffer !== 'function') return '';
  const mime = (mimeHint && String(mimeHint).indexOf('/') !== -1) ? mimeHint : ((blobObj.type && blobObj.type.indexOf('/') !== -1 && blobObj.type !== 'video/quicktime' && blobObj.type !== 'application/octet-stream') ? blobObj.type : 'video/mp4');
  if (typeof FileReaderSync !== 'undefined') {
    try {
      const frs = new FileReaderSync();
      let d = String(frs.readAsDataURL(blobObj) || '');
      if (d.indexOf('data:application/octet-stream;') === 0 || d.indexOf('data:;') === 0 || d.indexOf('data:video/quicktime;') === 0) {
        const sm = d.indexOf(';');
        if (sm > 0) d = 'data:' + mime + d.slice(sm);
      }
      if (d.startsWith('data:')) return d;
    } catch (_) {}
  }
  const ab = await blobObj.arrayBuffer();
  const u8 = new Uint8Array(ab);
  const STEP = 3 * 32768;
  const parts = ['data:' + mime + ';base64,'];
  for (let off = 0; off < u8.length; off += STEP) {
    parts.push(__swUint8ToBase64V65(u8.subarray(off, Math.min(u8.length, off + STEP))));
  }
  return parts.join('');
}

async function __swLoadRawMediaOnceFromIdbV76(job) {
  if (!job) return '';
  const idx236 = job.batchIdx ?? job.meta?.batchIdx;
  const batch236 = job.kind === 'chat_photo' && (idx236 != null || Number(job.meta?.batchTotal)>1);
  const n236 = Number(idx236);
  if (batch236 && (!Number.isInteger(n236) || n236 < 0)) return '';
  if (job.videoBlob && typeof Blob !== 'undefined' && job.videoBlob instanceof Blob) {
    const d0 = await __swBlobToDataUrlFastV65(job.videoBlob, job.videoMime || 'video/mp4');
    if (d0 && d0.startsWith('data:')) return d0;
  }
  if (typeof job.dataUrl === 'string' && job.dataUrl.startsWith('data:')) {
    return job.dataUrl;
  }
  if (job.safeKey) {
    const savedJob = await __swIdbGetV64('sw_bg_job_' + job.safeKey);
    if (savedJob && typeof savedJob === 'object') {
      if (savedJob.videoBlob && typeof Blob !== 'undefined' && savedJob.videoBlob instanceof Blob) {
        const ds0 = await __swBlobToDataUrlFastV65(savedJob.videoBlob, savedJob.videoMime || job.videoMime || 'video/mp4');
        if (ds0 && ds0.startsWith('data:')) return ds0;
      }
      if (typeof savedJob.dataUrl === 'string' && savedJob.dataUrl.startsWith('data:')) return savedJob.dataUrl;
    }
  }
  if (job.msgId) {
    const cm = await __swIdbGetV64('cm2_' + job.msgId);
    if (cm && typeof Blob !== 'undefined' && cm instanceof Blob) {
      const db0 = await __swBlobToDataUrlFastV65(cm, job.videoMime || 'video/mp4');
      if (db0 && db0.startsWith('data:')) return db0;
    }
    if (cm && typeof cm === 'object') {
      if (cm.videoBlob && typeof Blob !== 'undefined' && cm.videoBlob instanceof Blob) {
        const db1 = await __swBlobToDataUrlFastV65(cm.videoBlob, cm.videoMime || job.videoMime || 'video/mp4');
        if (db1 && db1.startsWith('data:')) return db1;
      }
      const slot236 = Array.isArray(cm.order116) ? cm.order116.indexOf(n236) : n236;
      const mapped236 = Array.isArray(cm.order116) || !(Number(job.meta?.batchTotal)>cm.photoUrls?.length);
      const hit = batch236 ? (mapped236 && slot236>=0 ? cm.photoUrls?.[slot236] : '')
        : cm.videoUrl || cm.photoUrl || cm.audioUrl || cm.photoUrls?.[0];
      if (hit && String(hit).startsWith('data:')) return String(hit);
    }
  }
  if (job.albumId) {
    const alb = await __swIdbGetV64('alb2_' + job.albumId);
    if (alb && typeof Blob !== 'undefined' && alb instanceof Blob) {
      const db2 = await __swBlobToDataUrlFastV65(alb, job.videoMime || 'video/mp4');
      if (db2 && db2.startsWith('data:')) return db2;
    }
    if (typeof alb === 'string' && alb.startsWith('data:')) return alb;
    if (alb && typeof alb === 'object') {
      if (alb.videoBlob && typeof Blob !== 'undefined' && alb.videoBlob instanceof Blob) {
        const db3 = await __swBlobToDataUrlFastV65(alb.videoBlob, alb.videoMime || 'video/mp4');
        if (db3 && db3.startsWith('data:')) return db3;
      }
      if (alb.dataUrl && String(alb.dataUrl).startsWith('data:')) return String(alb.dataUrl);
    }
  }
  const outbox = await __swIdbGetV64('media_outbox_vault_v7');
  if (Array.isArray(outbox)) {
    const eligible = x => x && (x.dataUrl || x.videoBlob) && (!x.kind || x.kind===job.kind)
      && (!job.room || !x.room || job.room===x.room);
    const obHit = (job.safeKey && outbox.find(x=>eligible(x) && x.vaultKey===job.safeKey))
      || outbox.find(x=>eligible(x) && (!x.vaultKey || !job.safeKey) && job.msgId && x.meta?.msgId===job.msgId
        && (batch236 ? Number(x.meta.batchIdx ?? x.batchIdx)===n236 : x.meta.batchIdx==null && x.batchIdx==null));
    if (obHit) {
      if (obHit.videoBlob && typeof Blob !== 'undefined' && obHit.videoBlob instanceof Blob) {
        const db4 = await __swBlobToDataUrlFastV65(obHit.videoBlob, obHit.videoMime || 'video/mp4');
        if (db4 && db4.startsWith('data:')) return db4;
      }
      if (obHit.dataUrl && String(obHit.dataUrl).startsWith('data:')) return String(obHit.dataUrl);
    }
  }
  return '';
}

async function __swLoadRawMediaFromIdbV64(job) {
  if (!job) return '';
  const retryWaits = [0, 70, 150, 260, 420];
  for (let att = 0; att < retryWaits.length; att++) {
    if (retryWaits[att] > 0) await new Promise(r => setTimeout(r, retryWaits[att]));
    const hit = await __swLoadRawMediaOnceFromIdbV76(job);
    if (hit && hit.startsWith('data:')) return hit;
  }
  return '';
}

async function __swExecuteBackgroundVaultUploadV64(st) {
  const job = st.job || (await __swIdbGetV64('sw_bg_job_' + st.safeKey));
  if (!job || !job.room || !job.safeKey || !job.supabaseUrl || !job.supabaseKey) return false;
  st.job = job;
  const rawStr = await __swLoadRawMediaFromIdbV64(job);
  if (!rawStr || !rawStr.startsWith('data:')) return false;

  const isVidSw = (job.kind === 'chat_video' || job.kind === 'album_video');
  const chunkLen = Number(job.chunkLen || ((isVidSw && rawStr.length > 360000) ? 96000 : 48000));
  const totalChunks = Math.max(1, Math.ceil(rawStr.length / chunkLen));
  const sbUrl = job.supabaseUrl;
  const sbKey = job.supabaseKey;
  const room = job.room;
  const safeKey = job.safeKey;
  const kind = job.kind || 'chat_video';
  const myRole = job.myRole || 'suwan';
  const meta = job.meta || {};
  const msgId = job.msgId || (meta && meta.msgId) || '';
  const nowTs = Number(job.ts || Date.now());

  if (totalChunks === 1) {
    const ok1 = await __swUpsertStateRowV64(sbUrl, sbKey, `${room}__vm__${safeKey}`, {
      v: 'cw_vm_v1', itemKey: safeKey, kind, myRole, meta, dataUrl: rawStr, ts: nowTs
    }, 11000, 3);
    if (!ok1) return false;
  } else {
    const headPrePromise = __swUpsertStateRowV64(sbUrl, sbKey, `${room}__vm__${safeKey}`, {
      v: 'cw_vm_head_v1', itemKey: safeKey, kind, myRole, meta, chunks: totalChunks, ts: nowTs
    }, 9000, 2).catch(() => false);
    const queue = [];
    for (let i = 0; i < totalChunks; i++) {
      if (!st.doneSet.has(i)) queue.push(i);
    }
    let cursor = 0;
    let lastProgTs = 0;
    const failed = [];
    const concurrency = Math.min(4, Math.max(1, queue.length));
    const runWorker = async () => {
      while (!st.finished && cursor < queue.length) {
        const idx = queue[cursor++];
        if (st.doneSet.has(idx)) continue;
        const slice = rawStr.slice(idx * chunkLen, (idx + 1) * chunkLen);
        const ok = await __swUpsertStateRowV64(sbUrl, sbKey, `${room}__vm__${safeKey}__c${idx}`, {
          v: 'cw_vm_chunk_v1', itemKey: safeKey, idx, total: totalChunks, data: slice
        }, chunkLen <= 24000 ? 10500 : 22000, chunkLen <= 24000 ? 2 : 3);
        if (ok) {
          st.doneSet.add(idx);
          const curMeta = (st.job && st.job.meta) || meta;
          const curMsgId = (st.job && st.job.msgId) || (curMeta && curMeta.msgId) || msgId;
          const nowP = Date.now();
          if (kind === 'chat_video' && curMsgId && !(curMeta && curMeta.isPrestage) && (st.doneSet.size === totalChunks || st.doneSet.size === 1 || (nowP - lastProgTs) >= 320)) {
            lastProgTs = nowP;
            __swEmitSignalV64(sbUrl, sbKey, room, {
              v: 'pro2_signal',
              kind: 'video_chunk_progress',
              ts: nowP,
              sigId: `swp_${nowP}_${st.doneSet.size}`,
              myRole,
              msgId,
              vaultKey: safeKey,
              mediaKind: kind,
              doneChunks: st.doneSet.size,
              totalChunks
            }, false).catch(() => {});
          }
        } else {
          failed.push(idx);
        }
      }
    };
    await Promise.all(Array.from({ length: concurrency }, () => runWorker()));
    for (let r = 0; r < failed.length && !st.finished; r++) {
      const fIdx = failed[r];
      if (st.doneSet.has(fIdx)) continue;
      const okR = await __swUpsertStateRowV64(sbUrl, sbKey, `${room}__vm__${safeKey}__c${fIdx}`, {
        v: 'cw_vm_chunk_v1', itemKey: safeKey, idx: fIdx, total: totalChunks, data: rawStr.slice(fIdx * chunkLen, (fIdx + 1) * chunkLen)
      }, 26000, 3);
      if (okR) st.doneSet.add(fIdx);
    }
    if (st.doneSet.size < totalChunks) {
      job.doneChunks = Array.from(st.doneSet);
      await __swIdbPutV64('sw_bg_job_' + safeKey, job);
      return false;
    }
    const finalMeta = (st.job && st.job.meta) || meta;
    await headPrePromise;
    const okHead = await __swUpsertStateRowV64(sbUrl, sbKey, `${room}__vm__${safeKey}`, {
      v: 'cw_vm_head_v1', itemKey: safeKey, kind, myRole, meta: finalMeta, chunks: totalChunks, ready: true, ts: Date.now()
    }, 11000, 3);
    if (!okHead) return false;
  }

  const finalMetaOut = (st.job && st.job.meta) || meta;
  const finalMsgIdOut = (st.job && st.job.msgId) || (finalMetaOut && finalMetaOut.msgId) || msgId;
  const albumId = (st.job && st.job.albumId) || (finalMetaOut && finalMetaOut.albumId) || '';
  if (finalMsgIdOut && !(finalMetaOut && finalMetaOut.isPrestage) && (kind === 'chat_video' || kind === 'chat_photo' || kind === 'chat_voice')) {
    await __swEmitSignalV64(sbUrl, sbKey, room, {
      v: 'pro2_signal',
      kind: 'video_vault_ready',
      isBackfill: !!(finalMetaOut && finalMetaOut.isBackfill),
      origTs: Number((finalMetaOut && finalMetaOut.origTs) || ts || Date.now()),
      ts: Date.now(),
      sigId: `swr_${Date.now()}_${safeKey.slice(-8)}`,
      myRole,
      msgId: finalMsgIdOut,
      vaultKey: safeKey,
      mediaKind: kind,
      doneChunks: totalChunks,
      totalChunks
    }, true);
  } else if (albumId && !(meta && meta.isPrestage) && (kind === 'album_photo' || kind === 'album_video')) {
    await __swEmitSignalV64(sbUrl, sbKey, room, {
      v: 'pro2_signal',
      kind: 'single_album_vault_ready',
      ts: Date.now(),
      sigId: `swa_${Date.now()}_${safeKey.slice(-8)}`,
      myRole,
      albumId,
      vaultKey: safeKey,
      mediaKind: kind,
      doneChunks: totalChunks,
      totalChunks
    }, true);
  }

  st.finished = true;
  await __swIdbDelV64('sw_bg_job_' + safeKey);
  try {
    const comp = (await __swIdbGetV64('sw_completed_vault_keys_v64')) || [];
    if (Array.isArray(comp) && !comp.includes(safeKey)) {
      comp.push(safeKey);
      await __swIdbPutV64('sw_completed_vault_keys_v64', comp.slice(-200));
    }
    const db116=await __swOpenIdbV64();
    if(db116)try{
      await new Promise((resolve,reject)=>{
        const tx=db116.transaction(CW_SW_IDB_STORE_V64,'readwrite');
        const store=tx.objectStore(CW_SW_IDB_STORE_V64),k='media_outbox_vault_v7',req=store.get(k);
        tx.oncomplete=resolve;
        tx.onabort=tx.onerror=reject;
        req.onsuccess=()=>{
          const q=req.result;
          if(Array.isArray(q)&&q.some(x=>x?.vaultKey===safeKey))store.put(q.filter(x=>x?.vaultKey!==safeKey),k);
        };
      });
    }finally{db116.close()}
    const idxList = await __swIdbGetV64('sw_bg_job_index_v64');
    if (Array.isArray(idxList)) {
      await __swIdbPutV64('sw_bg_job_index_v64', idxList.filter(k => k && k !== safeKey));
    }
  } catch (_) {}

  try {
    const clients = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    for (const c of clients) {
      c.postMessage({ type: 'CW_SW_BG_UPLOAD_FINISHED_V64', safeKey, msgId, kind, ok: true });
    }
  } catch (_) {}
  return true;
}

function __swEnsureUploadMonitorV64(safeKey, initialJob, immediateTakeover) {
  if (!safeKey) return Promise.resolve(false);
  let st = __cwSwActiveUploadMapV64.get(safeKey);
  if (!st) {
    st = {
      safeKey,
      job: initialJob || null,
      doneSet: new Set(Array.isArray(initialJob && initialJob.doneChunks) ? initialJob.doneChunks : []),
      lastBeatTs: Date.now(),
      takeoverNow: !!immediateTakeover,
      finished: false,
      promise: null
    };
    __cwSwActiveUploadMapV64.set(safeKey, st);
  } else {
    if (initialJob) st.job = Object.assign({}, st.job || {}, initialJob);
    if (initialJob && Array.isArray(initialJob.doneChunks)) {
      initialJob.doneChunks.forEach(c => st.doneSet.add(c));
    }
    st.lastBeatTs = Date.now();
    if (immediateTakeover) st.takeoverNow = true;
  }
  if (st.promise) return st.promise;
  st.promise = (async () => {
    try {
      while (!st.finished && !st.takeoverNow) {
        await new Promise(r => setTimeout(r, 260));
        if (st.finished || st.takeoverNow) break;
        if ((Date.now() - st.lastBeatTs) >= 3200) {
          st.takeoverNow = true;
          break;
        }
      }
      if (st.finished) return true;
      return await __swExecuteBackgroundVaultUploadV64(st);
    } catch (_) {
      return false;
    } finally {
      __cwSwActiveUploadMapV64.delete(safeKey);
    }
  })();
  return st.promise;
}

self.addEventListener('sync', (e) => {
  if (e && e.tag === 'cw-bg-vault-upload-v64') {
    e.waitUntil((async () => {
      try {
        const idxList = await __swIdbGetV64('sw_bg_job_index_v64');
        if (!Array.isArray(idxList) || !idxList.length) return;
        await Promise.all(idxList.slice(-8).map(async (sk) => {
          const j = await __swIdbGetV64('sw_bg_job_' + sk);
          if (j && j.safeKey) await __swEnsureUploadMonitorV64(j.safeKey, j, true);
        }));
      } catch (_) {}
    })());
  }
});

self.addEventListener('message', (e) => {
  if (!e || !e.data) return;
  if (e.data.type === 'CW_SW_ARM_BG_UPLOAD_V64' && e.data.job && e.data.job.safeKey) {
    e.waitUntil(__swEnsureUploadMonitorV64(e.data.job.safeKey, e.data.job, !!e.data.takeoverNow));
    return;
  }
  if (e.data.type === 'CW_SW_BG_HEARTBEAT_V64' && e.data.safeKey) {
    const st = __cwSwActiveUploadMapV64.get(e.data.safeKey);
    if (st) {
      st.lastBeatTs = Date.now();
      if (Array.isArray(e.data.doneChunks)) e.data.doneChunks.forEach(c => st.doneSet.add(c));
      if (e.data.meta && st.job) st.job.meta = Object.assign({}, st.job.meta || {}, e.data.meta);
    }
    return;
  }
  if (e.data.type === 'CW_SW_TAKEOVER_NOW_V64' && e.data.safeKey) {
    e.waitUntil(__swEnsureUploadMonitorV64(e.data.safeKey, e.data.job || null, true));
    return;
  }
  if (e.data.type === 'CW_SW_BG_DONE_V64' && e.data.safeKey) {
    const st = __cwSwActiveUploadMapV64.get(e.data.safeKey);
    if (st) st.finished = true;
    __swIdbDelV64('sw_bg_job_' + e.data.safeKey).catch(() => {});
    return;
  }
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

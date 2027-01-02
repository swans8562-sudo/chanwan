package com.chanwan.shiguang;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLEncoder;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.Future;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;
import java.util.List;
import java.util.Collections;
import java.util.ArrayList;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class ChanwanPushService extends Service {
    public static final int FG_NOTIF_ID = 1;
    public static final String CH_FG = "chanwan_fg_silent_v3";
    private static final String CH_FG_LEGACY = "chanwan_fg_channel";
    public static final String CH_MSG = "chanwan_msg_phone_sync_v5";
    private static final String CH_MSG_LEGACY_V4 = "chanwan_msg_instant_v4";
    private static final String CH_MSG_LEGACY_V3 = "chanwan_msg_instant_v3";
    private static final Object sChSyncLock = new Object();
    static final String CH_MSG_SILENT = "chanwan_msg_silent_v2";
    private static final String GRP_FG_DAEMON = "cw_fg_daemon_only";
    private static final String GRP_MSG_ALERTS = "cw_live_partner_msgs";
    public static final String ACTION_DIRECT_REPLY = "com.chanwan.shiguang.DIRECT_REPLY";
    public static final String ACTION_WATCHDOG_PING = "com.chanwan.shiguang.WATCHDOG_PING";
    public static final String KEY_DIRECT_REPLY = "cw_direct_reply_text";
    private static volatile ChanwanPushService activeServiceInstance = null;
    private final Object sbSleepLock = new Object();
    // Guarded by sbSleepLock. A wake received during HTTP work must survive until the next pass.
    private boolean pollPending242 = true;
    private volatile long streamLive242, mqttLive242;

    private void requestPoll242() {
        synchronized (sbSleepLock) {
            if (pollPending242) return;
            pollPending242 = true;
            sbSleepLock.notifyAll();
        }
    }

    private void waitForPoll242(long delay) throws InterruptedException {
        synchronized (sbSleepLock) {
            if (running && !pollPending242 && delay > 0L) sbSleepLock.wait(delay);
            pollPending242 = false;
        }
    }

    private static boolean stale242(long last, long now, long ttl) {
        return last > 0L && now >= last && now-last >= ttl;
    }

    private static boolean more242(long cursor, long maxId, int rows, int burst) {
        return cursor>0L && maxId>cursor && rows>=60 && burst<3;
    }

    // When the stream cursor may have expired, replay just the interrupted interval plus overlap.
    private static String replayParam242(String lastId, long lastSec, long nowSec) throws IOException {
        if (lastSec<=0L || lastSec>nowSec) return "?since=60s";
        long gap=nowSec-lastSec;
        if (!lastId.isEmpty() && gap<=1800L) return "?since="+URLEncoder.encode(lastId,"UTF-8");
        return "?since="+Math.min(43200L,Math.max(60L,gap+30L))+"s";
    }

    private static boolean scopeStillCurrent242(SharedPreferences p,String role,String room,String url) {
        String current=p.getString("room",DEFAULT_ROOM);
        if (current==null || current.trim().isEmpty()) current=DEFAULT_ROOM;
        return room.equals(current) && role.equals(p.getString("role","suwan")) && url.equals(SUPABASE_URL);
    }

    private static void recordDelay242(SharedPreferences prefs,String role,String room,long sentAt) {
        long now=System.currentTimeMillis();
        if(sentAt<=1000L || sentAt>now+600000L || now-sentAt>=43200000L) return;
        boolean sameScope=role.equals(prefs.getString("rx_role242","")) && room.equals(prefs.getString("rx_room242",""));
        SharedPreferences.Editor e=prefs.edit().putString("rx_role242",role).putString("rx_room242",room)
                .putLong("rx_time242",now).putLong("rx_age242",Math.max(0L,now-sentAt));
        if(now-sentAt>=60000L) e.putLong("rx_late242",now).putLong("rx_lag242",now-sentAt);
        else if(!sameScope)
            e.remove("rx_late242").remove("rx_lag242");
        e.apply();
    }

    private static final String DEFAULT_ROOM = "chanwan-suwan-jingchan-live2026";
    public static volatile String SUPABASE_URL = "https://jvbnicpyfzunhwbkdpua.supabase.co";
    public static volatile String SUPABASE_KEY = "sb_publishable_iOVHAnacxGwpURDUr4zLOA_YqcepJHz";
    private static final String RENDER_KEEPWARM_URL = "https://chanwan.onrender.com/sw.js";
    private volatile long lastRenderKeepWarmSec = 0L;

    private volatile boolean running = true;
    private volatile HttpURLConnection activeConn = null;
    private volatile SSLSocket activeMqttSocket = null;
    private volatile OutputStream activeMqttOut = null;
    private final Object mqttWriteLock = new Object();
    private static final Object bgQueueLock = new Object();
    private static volatile String lastEnqueuedPartnerPacketJson = "";
    private volatile String activeRole = "";
    private volatile String activeRoom = "";
    private Thread worker;
    private Thread mqttWorker;
    private Thread sbFallbackWorker;
    private WifiManager.WifiLock wifiLock = null;
    private ConnectivityManager.NetworkCallback netCallback;
    private BroadcastReceiver screenOffReceiver = null;

    private final Object dedupLock = new Object();
    private LinkedHashSet<String> notifiedEvIds205 = null;
    private String lastFp = "";
    private long lastFpMs = 0L;
    private long lastEventWhenMs = 0L;
    private String lastBody = "";
    private String lastEventId = "";
    private int lastNotifId = 0;
    // Guard against three or more deliveries in a single clock tick.
    private static int nextChatId233(long now, int previous) {
        int base = (int)((now & 0x3fffffffL) + 1000L);
        if (base > previous || previous >= 0x7ffffffe) return base;
        return previous + 1;
    }
    private static boolean allowFirstChat233(long now, long ts, long readThrough) {
        return ts > 1000L && ts > readThrough && ts <= now + 600000L && now - ts < 43200000L;
    }
    private static boolean fetchSnapshot233(String room, boolean seeded, int tick) {
        // Native code cannot consume private-room snapshots. The event poll runs before this.
        return !room.matches("cwe2e_[0-9a-f]{24}") && (!seeded || tick % 12 == 1);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        activeServiceInstance = this;
        MainActivity.applySavedSbPrefs173(getSharedPreferences("cw_prefs", MODE_PRIVATE));
        createChannels();
        promoteToForegroundSafely();
        acquireLowLatencyWifiLock();
        registerNetworkSwitchWatcher();
        schedulePeriodicKeepaliveAlarm();
        resumePendingNativeMediaOutbox(getApplicationContext());
        try {
            screenOffReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    String act = intent != null ? intent.getAction() : "";
                    if (Intent.ACTION_TIME_TICK.equals(act)) {
                        try { ChanwanCoupleWidgetProvider.updateAllWidgets(ChanwanPushService.this); } catch (Throwable ignoredT) {}
                        return;
                    }
                    if (Build.VERSION.SDK_INT >= 23 && PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED.equals(act)) {
                        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                        if (pm == null || pm.isDeviceIdleMode()) return;
                    }
                    if (Intent.ACTION_SCREEN_OFF.equals(act)) {
                        wake243.screenOff(System.currentTimeMillis());
                    } else if (Intent.ACTION_SCREEN_ON.equals(act) || Intent.ACTION_USER_PRESENT.equals(act)) {
                        wake243.wake(System.currentTimeMillis(),SystemClock.elapsedRealtime());
                    }
                    requestPoll242();
                    if (Intent.ACTION_SCREEN_ON.equals(act) || Intent.ACTION_USER_PRESENT.equals(act)) {
                        try { ChanwanCoupleWidgetProvider.triggerSilentAutoRefresh(ChanwanPushService.this, null); } catch (Throwable ignoredR) {}
                    }
                }
            };
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_SCREEN_OFF);
            f.addAction(Intent.ACTION_SCREEN_ON);
            f.addAction(Intent.ACTION_USER_PRESENT);
            f.addAction(Intent.ACTION_TIME_TICK);
            if (Build.VERSION.SDK_INT >= 23) f.addAction(PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenOffReceiver, f, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(screenOffReceiver, f);
        } catch (Throwable ignored) {}
    }

    private void registerNetworkSwitchWatcher() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) {
                    netCallback = new ConnectivityManager.NetworkCallback() {
                        private boolean validated242;
                        @Override public void onCapabilitiesChanged(Network n, android.net.NetworkCapabilities caps) {
                            boolean ready = caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                            if (running && ready && !validated242) requestPoll242();
                            validated242 = ready;
                        }
                        @Override public void onLost(Network n) {
                            validated242 = false;
                        }
                        @Override
                        public void onAvailable(Network network) {
                            validated242=false;
                            if(!running)return;
                            // Immediately break any stale half-open socket on Wi-Fi <-> LTE switch!
                            closeActiveMqttSocket();
                            HttpURLConnection c = activeConn;
                            if (c != null) {
                                new Thread(() -> {
                                    try { c.disconnect(); } catch (Exception ignored) {}
                                }).start();
                            }
                            wakeBackgroundPollNow();
                            flushOutgoingSignalsNativeAsync(getApplicationContext());
                            MainActivity.notifyNetworkHandoverToWebView();
                        }
                    };
                    cm.registerDefaultNetworkCallback(netCallback);
                }
            } catch (Throwable ignored) {}
        }
    }

    private volatile boolean fgPromotedOnce = false;

    private void promoteToForegroundSafely() {
        if (fgPromotedOnce) return;
        try {
            Notification n = buildForegroundNotif();
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(FG_NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING);
            } else {
                startForeground(FG_NOTIF_ID, n);
            }
            fgPromotedOnce = true;
        } catch (Throwable ignored) {}
    }

    private void acquireLowLatencyWifiLock() {
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null && wifiLock == null) {
                int lockMode = WifiManager.WIFI_MODE_FULL_HIGH_PERF;
                wifiLock = wm.createWifiLock(lockMode, "chanwan:push_wifi");
                wifiLock.setReferenceCounted(false);
                wifiLock.acquire();
            }
        } catch (Throwable ignored) {}
    }

    private void closeActiveMqttSocket() {
        final SSLSocket s = activeMqttSocket;
        activeMqttSocket = null;
        activeMqttOut = null;
        if (s != null) {
            new Thread(() -> {
                try { s.close(); } catch (Throwable ignored) {}
            }).start();
        }
    }

    private void enqueuePendingWebViewPacket(SharedPreferences prefs, String rawJson) {
        if (prefs == null || rawJson == null || rawJson.isEmpty() || rawJson.length() > 360000) return;
        String safeJson = rawJson;
        if (safeJson.length() > 42000) {
            try {
                JSONObject big = new JSONObject(safeJson);
                big.remove("__wsInlineMedia");
                JSONObject innerM = big.optJSONObject("msg");
                if (innerM != null) {
                    if (innerM.optString("photoUrl", "").length() > 4096) innerM.remove("photoUrl");
                    if (innerM.optString("videoUrl", "").length() > 4096) innerM.remove("videoUrl");
                    if (innerM.optString("audioUrl", "").length() > 4096) innerM.remove("audioUrl");
                    innerM.remove("photoUrls");
                }
                safeJson = big.toString();
            } catch (Throwable ignoredCompact) {}
            if (safeJson.length() > 65536) return;
        }
        synchronized (bgQueueLock) {
            try {
                JSONArray arr;
                String cur = prefs.getString("pending_bg_incoming_packets_json", "");
                if (cur != null && !cur.isEmpty()) {
                    arr = new JSONArray(cur);
                } else {
                    arr = new JSONArray();
                }
                if (arr.length() > 0 && safeJson.equals(arr.optString(arr.length() - 1, ""))) {
                    return;
                }
                JSONArray trimmed = new JSONArray();
                int startIdx = Math.max(0, arr.length() - 32);
                for (int i = startIdx; i < arr.length(); i++) {
                    String item = arr.optString(i, "");
                    if (!item.isEmpty() && !safeJson.equals(item)) trimmed.put(item);
                }
                trimmed.put(safeJson);
                SharedPreferences.Editor ed = prefs.edit().putString("pending_bg_incoming_packets_json", trimmed.toString());
                if (safeJson.contains("\"chat_msg_fast\"") || safeJson.contains("\"banner_guaranteed_msg\"")) {
                    lastEnqueuedPartnerPacketJson = safeJson;
                    ed.putString("last_notif_raw_packet_json", safeJson);
                }
                ed.apply();
            } catch (Throwable ignored) {}
        }
    }

    private void enqueueBannerGuaranteedPacket(SharedPreferences prefs, String senderRole, String mid, long msgTs, String origText, String bodyText) {
        if (prefs == null || bodyText == null || bodyText.trim().isEmpty()) return;
        try {
            String cleanMid = (mid != null && !mid.trim().isEmpty()) ? mid.trim() : ("msg_bg_" + (msgTs > 0L ? msgTs : System.currentTimeMillis()));
            if (cleanMid.startsWith("pev_") || cleanMid.startsWith("np_") || cleanMid.startsWith("hb_")) return;
            String trimBodyCheck = bodyText.trim();
            if (trimBodyCheck.contains("收到一个温暖的抱抱") || trimBodyCheck.contains("따뜻한 포옹이 도착했어요")
                    || trimBodyCheck.equals("现在好想你 💜") || trimBodyCheck.equals("지금 보고 싶어요 💜")
                    || trimBodyCheck.contains("我们的薰衣草正在长大") || trimBodyCheck.contains("우리 라벤더가 무럭무럭")) {
                return;
            }
            JSONObject g = new JSONObject();
            g.put("v", "pro2_signal");
            g.put("kind", "banner_guaranteed_msg");
            g.put("myRole", (senderRole != null && !senderRole.isEmpty()) ? senderRole : "jingchan");
            g.put("mid", cleanMid);
            g.put("ts", msgTs > 0L ? msgTs : System.currentTimeMillis());
            if (origText != null && !origText.trim().isEmpty()) g.put("orig", origText.trim());
            g.put("body", bodyText.trim());
            enqueuePendingWebViewPacket(prefs, g.toString());
        } catch (Throwable ignored) {}
    }

    private void enqueueSynthFastMsgPacket(SharedPreferences prefs, String senderRole, long msgTs, JSONObject msgObj) {
        if (prefs == null || msgObj == null) return;
        try {
            JSONObject synth = new JSONObject();
            synth.put("v", "pro2_signal");
            synth.put("kind", "chat_msg_fast");
            synth.put("myRole", senderRole);
            synth.put("ts", msgTs > 0L ? msgTs : System.currentTimeMillis());
            synth.put("msg", msgObj);
            enqueuePendingWebViewPacket(prefs, synth.toString());
        } catch (Throwable ignored) {}
    }

    private static volatile boolean sNativeOutboxFlushing106 = false;
    private static volatile boolean sNativeOutboxRearm106 = false;
    private static volatile long sLastNativeOutboxLoopCheckMs106 = 0L;

    public static void enqueueOutgoingSignalNative(final Context ctx, final String room, final String msgId, final String pktJson) {
        if (ctx == null || msgId == null || msgId.isEmpty() || pktJson == null || pktJson.isEmpty() || pktJson.length() > 64000) return;
        final Context appCtx = ctx.getApplicationContext();
        synchronized (bgQueueLock) {
            try {
                SharedPreferences prefs = appCtx.getSharedPreferences("cw_prefs", MODE_PRIVATE);
                String cur = prefs.getString("pending_native_outbox_v106", "");
                JSONArray arr = (cur != null && !cur.isEmpty()) ? new JSONArray(cur) : new JSONArray();
                JSONArray next = new JSONArray();
                int startIdx = 0;
                for (int i = startIdx; i < arr.length(); i++) {
                    JSONObject it = arr.optJSONObject(i);
                    if (it != null && !msgId.equals(it.optString("msgId", ""))) {
                        next.put(it);
                    }
                }
                JSONObject entry = new JSONObject();
                entry.put("room", (room != null && !room.trim().isEmpty()) ? room.trim() : DEFAULT_ROOM);
                entry.put("msgId", msgId);
                entry.put("pkt", pktJson);
                entry.put("ts", System.currentTimeMillis());
                next.put(entry);
                prefs.edit().putString("pending_native_outbox_v106", next.toString()).apply();
            } catch (Throwable ignored) {}
        }
        flushOutgoingSignalsNativeAsync(appCtx);
    }

    public static void ackOutgoingSignalNative(final Context ctx, final String msgId) {
        if (ctx == null || msgId == null || msgId.isEmpty()) return;
        synchronized (bgQueueLock) {
            try {
                SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences("cw_prefs", MODE_PRIVATE);
                String cur = prefs.getString("pending_native_outbox_v106", "");
                if (cur == null || cur.isEmpty() || !cur.contains(msgId)) return;
                JSONArray arr = new JSONArray(cur);
                JSONArray next = new JSONArray();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject it = arr.optJSONObject(i);
                    if (it != null && !msgId.equals(it.optString("msgId", ""))) {
                        next.put(it);
                    }
                }
                if (next.length() == 0) prefs.edit().remove("pending_native_outbox_v106").apply();
                else prefs.edit().putString("pending_native_outbox_v106", next.toString()).apply();
            } catch (Throwable ignored) {}
        }
    }

    public static String drainNativeAckedOutboxIds(final Context ctx) {
        if (ctx == null) return "";
        synchronized (bgQueueLock) {
            try {
                SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences("cw_prefs", MODE_PRIVATE);
                String cur = prefs.getString("acked_native_outbox_ids_v106", "");
                if (cur != null && !cur.isEmpty() && !"[]".equals(cur)) {
                    prefs.edit().remove("acked_native_outbox_ids_v106").apply();
                    return cur;
                }
            } catch (Throwable ignored) {}
            return "";
        }
    }

    public static void flushOutgoingSignalsNativeAsync(final Context ctx) {
        if (ctx == null) return;
        if (sNativeOutboxFlushing106) {
            sNativeOutboxRearm106 = true;
            return;
        }
        final Context appCtx = ctx.getApplicationContext();
        final String snapCheck;
        synchronized (bgQueueLock) {
            snapCheck = appCtx.getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("pending_native_outbox_v106", "");
        }
        if (snapCheck == null || snapCheck.isEmpty() || "[]".equals(snapCheck)) return;
        sNativeOutboxFlushing106 = true;
        new Thread(() -> {
            try {
                ChanwanPushService svc = activeServiceInstance;
                if (svc != null) svc.acquireShortDozeWakeLock(5000L);
                JSONArray batch;
                synchronized (bgQueueLock) {
                    String raw = appCtx.getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("pending_native_outbox_v106", "");
                    batch = (raw != null && !raw.isEmpty()) ? new JSONArray(raw) : new JSONArray();
                }
                long nowMs = System.currentTimeMillis();
                for (int i = 0; i < batch.length(); i++) {
                    JSONObject it = batch.optJSONObject(i);
                    if (it == null) continue;
                    String mid = it.optString("msgId", "");
                    String rm = it.optString("room", DEFAULT_ROOM);
                    String pktStr = it.optString("pkt", "");
                    long qTs = it.optLong("ts", nowMs);
                    if (mid.isEmpty() || pktStr.isEmpty() || (nowMs - qTs) > 604800000L) {
                        ackOutgoingSignalNative(appCtx, mid);
                        continue;
                    }
                    if (MainActivity.isActivelyVisibleOnScreen() && (nowMs - qTs) < 650L) {
                        try { Thread.sleep(650L - (nowMs - qTs)); } catch (InterruptedException ignoredIe) {}
                        synchronized (bgQueueLock) {
                            String reRaw = appCtx.getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("pending_native_outbox_v106", "");
                            if (reRaw == null || !reRaw.contains(mid)) continue;
                        }
                    }
                    JSONObject pktObj = new JSONObject(pktStr);
                    if (rm.startsWith("cwe2e_") && (pktObj.optInt("__e2ee",0)!=1 ||
                            pktObj.optString("ct","").isEmpty() || pktObj.optString("iv","").isEmpty())) continue;
                    SharedPreferences scope162=appCtx.getSharedPreferences("cw_prefs",MODE_PRIVATE);
                    if(!rm.equals(scope162.getString("room",DEFAULT_ROOM))
                            || !pktObj.optString("myRole","").equals(scope162.getString("role","suwan")))continue;
                    String cleanRoom = rm.replaceAll("[^a-zA-Z0-9_-]", "");
                    if (cleanRoom.length() > 48) cleanRoom = cleanRoom.substring(0, 48);
                    if (cleanRoom.isEmpty()) cleanRoom = DEFAULT_ROOM;
                    ChanwanPushService liveSvc = activeServiceInstance;
                    if (liveSvc != null && liveSvc.activeMqttOut!=null && due162(cleanRoom+"|"+mid,android.os.SystemClock.elapsedRealtime())) {
                        try { liveSvc.publishOverActiveMqtt(cleanRoom, pktStr); } catch (Throwable ignoredMq) {}
                    }
                    boolean ok = postSupabaseEventRowStatic(rm, "signal", pktObj, 6500);
                    if (ok) {
                        ackOutgoingSignalNative(appCtx, mid);
                        synchronized (bgQueueLock) {
                            try {
                                SharedPreferences prefs = appCtx.getSharedPreferences("cw_prefs", MODE_PRIVATE);
                                String ackCur = prefs.getString("acked_native_outbox_ids_v106", "");
                                JSONArray ackArr = (ackCur != null && !ackCur.isEmpty()) ? new JSONArray(ackCur) : new JSONArray();
                                JSONArray trimmedAck = new JSONArray();
                                int aStart = Math.max(0, ackArr.length() - 512);
                                for (int ai = aStart; ai < ackArr.length(); ai++) {
                                    String prevId = ackArr.optString(ai, "");
                                    if (!prevId.isEmpty() && !mid.equals(prevId)) trimmedAck.put(prevId);
                                }
                                trimmedAck.put(mid);
                                prefs.edit().putString("acked_native_outbox_ids_v106", trimmedAck.toString()).apply();
                            } catch (Throwable ignoredAck) {}
                        }
                        MainActivity.notifyNativeOutboxAckToWebView(mid);
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                boolean needRearm = sNativeOutboxRearm106;
                sNativeOutboxRearm106 = false;
                sNativeOutboxFlushing106 = false;
                if (needRearm) {
                    flushOutgoingSignalsNativeAsync(appCtx);
                }
            }
        }, "ChanwanNatOutbox106").start();
    }

    public static String drainPendingWebViewPackets(Context ctx) {
        if (ctx == null) return "";
        synchronized (bgQueueLock) {
            try {
                SharedPreferences prefs = ctx.getSharedPreferences("cw_prefs", MODE_PRIVATE);
                String cur = prefs.getString("pending_bg_incoming_packets_json", "");
                if (cur != null && !cur.isEmpty() && !"[]".equals(cur)) {
                    prefs.edit().remove("pending_bg_incoming_packets_json").apply();
                    return cur;
                }
            } catch (Throwable ignored) {}
            return "";
        }
    }

    private void acquireShortDozeWakeLock(long timeoutMs) {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "chanwan:push_wake");
                wl.setReferenceCounted(false);
                wl.acquire(Math.max(1500L, timeoutMs));
            }
        } catch (Throwable ignored) {}
    }

    private void schedulePeriodicKeepaliveAlarm() {
        try {
            Intent pingIntent = new Intent(getApplicationContext(), ChanwanPushService.class);
            pingIntent.setAction(ACTION_WATCHDOG_PING);
            int pFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            PendingIntent pi = PendingIntent.getService(getApplicationContext(), 7705, pingIntent, pFlags);
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am != null && pi != null) {
                long triggerAt = SystemClock.elapsedRealtime() + 300000L; // 5m responsive Doze watchdog
                if (Build.VERSION.SDK_INT >= 23) {
                    am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
                } else {
                    am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi);
                }
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        promoteToForegroundSafely();
        schedulePeriodicKeepaliveAlarm();
        if (intent != null && ACTION_DIRECT_REPLY.equals(intent.getAction())) {
            handleDirectReplyFromNotif(intent);
            // A reply can be the first start after process reclamation. Start the listeners as well.
        }
        if (intent != null && ACTION_WATCHDOG_PING.equals(intent.getAction())) {
            acquireShortDozeWakeLock(3000L);
            wakeBackgroundPollNow();
            flushOutgoingSignalsNativeAsync(getApplicationContext());
        }
        SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
        String desiredRole = prefs.getString("role", "suwan");
        String desiredRoom = prefs.getString("room", DEFAULT_ROOM);
        if (desiredRoom == null || desiredRoom.trim().isEmpty()) desiredRoom = DEFAULT_ROOM;

        boolean forceReconnect = intent != null && intent.getBooleanExtra("force_reconnect", false);
        boolean endpointChanged = forceReconnect || !desiredRole.equals(activeRole) || !desiredRoom.equals(activeRoom);
        if (endpointChanged && fgPromotedOnce) {
            try {
                NotificationManager nmFg = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nmFg != null) nmFg.notify(FG_NOTIF_ID, buildForegroundNotif());
            } catch (Throwable ignoredFg) {}
        }
        if (mqttWorker == null || !mqttWorker.isAlive()) {
            running = true;
            mqttWorker = new Thread(this::emqxMqttLoop, "ChanwanEmqxPush");
            mqttWorker.start();
        } else if (endpointChanged) {
            closeActiveMqttSocket();
        }

        if (worker == null || !worker.isAlive()) {
            running = true;
            worker = new Thread(this::streamLoop, "ChanwanNtfyStream");
            worker.start();
        } else if (endpointChanged) {
            HttpURLConnection c = activeConn;
            if (c != null) {
                new Thread(() -> {
                    try { c.disconnect(); } catch (Exception ignored) {}
                }).start();
            }
        }

        if (sbFallbackWorker == null || !sbFallbackWorker.isAlive()) {
            running = true;
            sbFallbackWorker = new Thread(this::supabaseFallbackLoop, "ChanwanSupabaseFallback");
            sbFallbackWorker.start();
        } else if (endpointChanged) {
            requestPoll242();
        }
        return START_STICKY;
    }

    public static void wakeBackgroundPollNow() {
        ChanwanPushService inst = activeServiceInstance;
        if (inst != null) {
            inst.requestPoll242();
        }
    }

    public static void postDirectFromWebView(Context ctx, String title, String body) {
        ChanwanPushService inst = activeServiceInstance;
        if (inst != null && ctx != null) {
            SharedPreferences prefs = ctx.getSharedPreferences("cw_prefs", MODE_PRIVATE);
            String role = prefs.getString("role", "suwan");
            String safeTitle = (title != null && !title.trim().isEmpty()) ? title.trim() : ("suwan".equals(role) ? "💜 징찬" : "💜 秀完");
            String safeBody = (body != null) ? body.trim() : "";
            if (safeBody.isEmpty()) return;
            long nowMs = System.currentTimeMillis();
            inst.acquireShortDozeWakeLock(4500L);
            inst.finalizeAndPostNotif(prefs, role, safeTitle, safeBody, nowMs, "translator", "messenger", "");
        }
    }

    public static void scheduleDelayedDirectNotif(final Context ctx, final String title, final String body, final int delayMs) {
        if (ctx == null) return;
        final String testKey156 = delayMs != 6000 ? "" : ctx.getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("req156","");
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            try {
                ChanwanPushService inst = activeServiceInstance;
                String safeT = (title != null && !title.isEmpty()) ? title : "💜 징찬 · 알림 테스트";
                String safeB = (body != null && !body.isEmpty()) ? body : "상단 OS 푸시 알림이 정상 연결되었어요 💜";
                int nid = (int) ((System.currentTimeMillis() & 0x3fffffffL) + 2000L);
                if (inst != null) {
                    inst.showMessageNotif(safeT, safeB, System.currentTimeMillis(), nid, false, "", "", testKey156);
                }
            } catch (Throwable ignored) {}
        }, Math.max(500L, (long) delayMs));
    }

    private static final LinkedHashSet<String> GLOBAL_SEEN_IDS_176 = new LinkedHashSet<>();

    private static void addGlobalSeenId176(String id) {
        if (id == null || id.isEmpty()) return;
        synchronized (GLOBAL_SEEN_IDS_176) {
            GLOBAL_SEEN_IDS_176.add(id);
            GLOBAL_SEEN_IDS_176.add(id + ":tr");
            while (GLOBAL_SEEN_IDS_176.size() > 2400) {
                Iterator<String> it = GLOBAL_SEEN_IDS_176.iterator();
                if (it.hasNext()) { it.next(); it.remove(); } else break;
            }
        }
    }

    private static boolean isGlobalSeenId176(String id) {
        if (id == null || id.isEmpty()) return false;
        synchronized (GLOBAL_SEEN_IDS_176) {
            return GLOBAL_SEEN_IDS_176.contains(id) || GLOBAL_SEEN_IDS_176.contains(id + ":tr");
        }
    }

    public static long extractTrueIdEpochMs176(String msgId) {
        if (msgId == null || msgId.length() < 13) return 0L;
        int run = 0;
        for (int i = 0; i < msgId.length(); i++) {
            char c = msgId.charAt(i);
            if (c >= '0' && c <= '9') {
                run++;
                if (run == 13) {
                    int start = i - 12;
                    char first = msgId.charAt(start);
                    if (first == '1' && (i + 1 >= msgId.length() || msgId.charAt(i + 1) < '0' || msgId.charAt(i + 1) > '9')) {
                        try {
                            long v = Long.parseLong(msgId.substring(start, i + 1));
                            if (v >= 1650000000000L && v <= 2100000000000L) return v;
                        } catch (Exception ignored) {}
                    }
                }
            } else {
                run = 0;
            }
        }
        return 0L;
    }

    public static void recordWebViewReadWatermark(Context ctx, long readUpToTs, String recentIdsCsv) {
        if (ctx == null) return;
        try {
            SharedPreferences prefs = ctx.getSharedPreferences("cw_prefs", MODE_PRIVATE);
            SharedPreferences.Editor ed = prefs.edit();
            if (readUpToTs > 0L) {
                // Always sync exact partner-message-ts watermark (auto-heals any prior clock-skewed value!)
                ed.putLong("my_read_upto_ts", readUpToTs);
            }
            if (recentIdsCsv != null && !recentIdsCsv.trim().isEmpty()) {
                String[] parts = recentIdsCsv.split(",");
                for (String key : new String[]{"seen_pro2_msg_ids", "seen_sb_msg_ids"}) {
                    LinkedHashSet<String> set = new LinkedHashSet<>();
                    String existing = prefs.getString(key, "");
                    if (existing != null && !existing.isEmpty()) {
                        for (String e : existing.split(",")) {
                            if (!e.trim().isEmpty()) set.add(e.trim());
                        }
                    }
                    for (String p : parts) {
                        String id = p.trim();
                        if (!id.isEmpty()) {
                            set.add(id);
                            set.add(id + ":tr");
                            addGlobalSeenId176(id);
                        }
                    }
                    while (set.size() > 1400) {
                        Iterator<String> it = set.iterator();
                        if (it.hasNext()) { it.next(); it.remove(); } else break;
                    }
                    StringBuilder sb = new StringBuilder();
                    for (String s : set) {
                        if (sb.length() > 0) sb.append(',');
                        sb.append(s);
                    }
                    ed.putString(key, sb.toString());
                }
            }
            ed.apply();
        } catch (Throwable ignored) {}
    }

    private boolean isStaleOrAlreadyRead(SharedPreferences prefs, String msgId, long msgTs) {
        return isStaleOrAlreadyRead(prefs, msgId, msgTs, false);
    }

    private boolean isStaleOrAlreadyRead(SharedPreferences prefs, String msgId, long msgTs, boolean isLiveArrival) {
        long idEpoch = extractTrueIdEpochMs176(msgId);
        long effTs = (idEpoch > 0L) ? idEpoch : msgTs;
        if (msgId != null && !msgId.isEmpty()) {
            if (isGlobalSeenId176(msgId)) return true;
            LinkedHashSet<String> s1 = loadSeenIds(prefs, "seen_pro2_msg_ids");
            if (s1.contains(msgId) || s1.contains(msgId + ":tr")) { addGlobalSeenId176(msgId); return true; }
            LinkedHashSet<String> s2 = loadSeenIds(prefs, "seen_sb_msg_ids");
            if (s2.contains(msgId) || s2.contains(msgId + ":tr")) { addGlobalSeenId176(msgId); return true; }
            long readWm = prefs.getLong("my_read_upto_ts", 0L);
            if (idEpoch > 0L && readWm > 0L && idEpoch <= readWm) return true;
            if (isLiveArrival) {
                long nowLive = System.currentTimeMillis();
                long age = (effTs > 0L) ? (nowLive - effTs) : 0L;
                if (effTs > 0L && age >= 43200000L) return true;
                if (age > 90000L && effTs > 0L && readWm > 0L && effTs <= readWm) return true;
                return false;
            }
        }
        long nowMs = System.currentTimeMillis();
        if (msgTs > 0L) {
            long readUpTo = prefs.getLong("my_read_upto_ts", 0L);
            if (!isLiveArrival && readUpTo > 0L && msgTs <= readUpTo) return true;
            long maxAgeMs = (msgId != null && !msgId.isEmpty()) ? 43200000L : 600000L;
            if ((nowMs - msgTs) > maxAgeMs) return true;
        }
        return false;
    }

    private void markSeenAcrossAllPipes(SharedPreferences prefs, String msgId, LinkedHashSet<String> memSet1, LinkedHashSet<String> memSet2) {
        if (msgId == null || msgId.isEmpty()) return;
        addGlobalSeenId176(msgId);
        LinkedHashSet<String> s1 = (memSet1 != null) ? memSet1 : loadSeenIds(prefs, "seen_pro2_msg_ids");
        LinkedHashSet<String> s2 = (memSet2 != null) ? memSet2 : loadSeenIds(prefs, "seen_sb_msg_ids");
        s1.add(msgId);
        s1.add(msgId + ":tr");
        s2.add(msgId);
        s2.add(msgId + ":tr");
        saveSeenIds(prefs, "seen_pro2_msg_ids", s1, null, 0L);
        saveSeenIds(prefs, "seen_sb_msg_ids", s2, null, 0L);
    }

    public static boolean hasAnyCjk(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u4E00' && c <= '\u9FFF') return true;
        }
        return false;
    }

    private static final String[][] CN_BRACKET_EMOJIS = new String[][]{
            {"[调皮]", "😜"}, {"[偷笑]", "🤭"}, {"[捂脸]", "🤦‍♀️"}, {"[破涕为笑]", "😂"}, {"[笑哭]", "😂"},
            {"[呲牙]", "😁"}, {"[害羞]", "☺️"}, {"[愉快]", "😊"}, {"[微笑]", "🙂"}, {"[憨笑]", "😄"},
            {"[坏笑]", "😏"}, {"[色]", "😍"}, {"[亲亲]", "😘"}, {"[嘴唇]", "💋"}, {"[爱心]", "❤️"},
            {"[心]", "❤️"}, {"[心碎]", "💔"}, {"[抱抱]", "🤗"}, {"[拥抱]", "🤗"}, {"[流泪]", "😢"},
            {"[大哭]", "😭"}, {"[委屈]", "🥺"}, {"[可怜]", "🥺"}, {"[快哭了]", "🥹"}, {"[发呆]", "😳"},
            {"[惊讶]", "😮"}, {"[惊恐]", "😱"}, {"[疑问]", "❓"}, {"[困]", "😪"}, {"[睡]", "😴"},
            {"[晕]", "😵"}, {"[生气]", "😠"}, {"[发怒]", "😡"}, {"[傲慢]", "😤"}, {"[白眼]", "🙄"},
            {"[叹气]", "😮‍💨"}, {"[旺柴]", "🐶"}, {"[doge]", "🐶"}, {"[吃瓜]", "🍉"}, {"[加油]", "💪"},
            {"[强]", "👍"}, {"[赞]", "👍"}, {"[弱]", "👎"}, {"[OK]", "👌"}, {"[ok]", "👌"},
            {"[合十]", "🙏"}, {"[握手]", "🤝"}, {"[玫瑰]", "🌹"}, {"[礼物]", "🎁"}, {"[月亮]", "🌙"},
            {"[太阳]", "☀️"}, {"[庆祝]", "🎉"}, {"[烟花]", "🎆"}, {"[猪头]", "🐷"}, {"[机智]", "🤓"},
            {"[耶]", "✌️"}, {"[胜利]", "✌️"}, {"[皱眉]", "😣"}, {"[尴尬]", "😅"}, {"[汗]", "😓"},
            {"[擦汗]", "😅"}, {"[得意]", "😎"}, {"[酷]", "😎"}, {"[抠鼻]", "🤏"}, {"[鼓掌]", "👏"},
            {"[勾引]", "😉"}, {"[眨眼]", "😉"}, {"[飞吻]", "😘"}, {"[比心]", "🫰"}, {"[爱你]", "🤟"},
            {"[撇嘴]", "😒"}, {"[翻白眼]", "🙄"}, {"[苦涩]", "🥹"}, {"[裂开]", "🫠"}, {"[脸红]", "😊"}, {"[无语]", "😑"},
            {"[抱拳]", "🙏"}, {"[鬼魂]", "👻"}, {"[吐舌]", "😛"}, {"[强壮]", "💪"}, {"[双手心]", "🫶"}, {"[贴贴]", "🥰"},
            {"[摸头]", "🫳"}, {"[托腮]", "🤔"}, {"[斜眼笑]", "😏"}, {"[卖萌]", "🥺"}, {"[暗中观察]", "👀"}, {"[沧桑]", "☕"},
            {"[星星眼]", "🤩"}, {"[花痴]", "😍"}, {"[感动]", "🥹"}, {"[狂笑]", "🤣"}, {"[思考]", "🤔"}, {"[敬礼脸]", "🫡"},
            {"[融化]", "🫠"}, {"[偷看]", "🫣"}, {"[捂嘴]", "🤭"}, {"[求抱抱]", "🤗"}, {"[流口水]", "🤤"}, {"[好热]", "🥵"},
            {"[好冷]", "🥶"}, {"[脑壳疼]", "🤕"}, {"[发烧]", "🤒"}, {"[受伤]", "🩹"}, {"[晕头]", "😵‍💫"}, {"[财迷]", "🤑"},
            {"[天使]", "😇"}, {"[小恶魔]", "😈"}, {"[无辜]", "🥺"}, {"[吃醋]", "😤"}, {"[捏脸]", "🤏"}, {"[晚安睡]", "😴"},
            {"[庆祝帽]", "🥳"}, {"[亲一口]", "😘"}, {"[想你]", "💗"}, {"[爱你哟]", "💖"}, {"[粉心]", "🩷"}, {"[紫心]", "💜"},
            {"[蓝心]", "💙"}, {"[黄心]", "💛"}, {"[双心]", "💕"}, {"[心动]", "💓"}, {"[火热心]", "❤️‍🔥"}, {"[礼盒心]", "💝"},
            {"[情书]", "💌"}, {"[钻戒]", "💍"}, {"[花束]", "💐"}, {"[樱花]", "🌸"}, {"[郁金香]", "🌷"}, {"[四叶草]", "🍀"},
            {"[100分]", "💯"}, {"[闪亮]", "✨"}, {"[拉勾]", "🤙"}, {"[击掌]", "🙌"}, {"[招手]", "👋"}, {"[鼓劲]", "✊"},
            {"[交叉指]", "🤞"}, {"[爱你手]", "🤟"}, {"[摇滚]", "🤘"}, {"[拿捏]", "🤏"}, {"[拜托]", "🙏"}, {"[摸摸]", "🫳"},
            {"[写字]", "✍️"}, {"[自拍]", "🤳"}, {"[金牌]", "🥇"}, {"[猫咪]", "🐱"}, {"[兔兔]", "🐰"}, {"[小熊]", "🐻"},
            {"[熊猫]", "🐼"}, {"[小狐狸]", "🦊"}, {"[小虎]", "🐯"}, {"[考拉]", "🐨"}, {"[青蛙]", "🐸"}, {"[企鹅]", "🐧"},
            {"[猴子]", "🐵"}, {"[独角兽]", "🦄"}, {"[蝴蝶]", "🦋"}, {"[蜜蜂]", "🐝"}, {"[肉垫]", "🐾"}, {"[奶茶]", "🧋"},
            {"[干杯]", "🍻"}, {"[烧酒]", "🍶"}, {"[红酒]", "🍷"}, {"[火锅]", "🍲"}, {"[拉面]", "🍜"}, {"[烤肉]", "🥩"},
            {"[炸鸡]", "🍗"}, {"[披萨]", "🍕"}, {"[饺子]", "🥟"}, {"[冰淇淋]", "🍦"}, {"[草莓]", "🍓"}, {"[桃子]", "🍑"},
            {"[樱桃]", "🍒"}, {"[飞机]", "✈️"}, {"[皇冠]", "👑"}, {"[表情]", "😊"}, {"[动图]", "🎞️"}
    };

    public static String convertChineseBracketEmojis(String raw) {
        if (raw == null || raw.isEmpty() || raw.indexOf('[') < 0) return raw == null ? "" : raw;
        String s = raw;
        for (String[] kv : CN_BRACKET_EMOJIS) {
            if (s.contains(kv[0])) {
                s = s.replace(kv[0], " " + kv[1]);
            }
        }
        s = s.replaceAll("\\[[\\u4E00-\\u9FFF]{1,4}\\]", "");
        return s.replace("  ", " ").trim();
    }

    public static String preNormalizeChineseSlangForKo(String raw) {
        if (raw == null) return "";
        String s = convertChineseBracketEmojis(raw).trim();
        if ("520".equals(s)) return "我爱你";
        if ("5201314".equals(s)) return "我爱你一生一世";
        if ("555".equals(s) || "5555".equals(s)) return "呜呜";
        s = s.replace("再干嘛", "在干嘛")
             .replace("木有", "没有")
             .replace("酱紫", "这样子")
             .replace("表生气", "不要生气")
             .replace("贴贴", "抱抱亲亲")
             .replace("我现打扫", "我现在正在打扫")
             .replace("给你答复宝贝", "给你答复，宝贝")
             .replace("这会不疼", "现在不疼")
             .replace("这会不忙", "现在不忙")
             .replace("打完牌了", "扑克牌打完结束了")
             .replace("秀完欧巴", "Suwan 欧巴").replace("你先忙吧", "你先去处理手头的事情吧").replace("刚忙完", "刚刚忙完手头的事情").replace("困死了", "特别困").replace("累死了", "特别累")
             .replace("秀完", "Suwan ")
             .replace("靖灿", "Jingchan ");
        // Prime · v151 (1000008017.jpg): Subjectless 1st-person Chinese '不说这样的话了 / 以后不说...了' MUST NEVER become rude 2nd-person command '그런 말 좀 그만해'!
        if (!s.contains("你别") && !s.contains("不要你") && !s.contains("请别")) {
            s = s.replaceFirst("^(以后|再也)?不说", "我$1不再说")
                 .replace("，以后不说", "，我以后不再说")
                 .replace(",以后不说", ",我以后不再说")
                 .replaceFirst("^太矫情了", "我太矫情了");
        }
        s = s.replace("确定不工作", "确定不用上班工作")
             .replace("确定不上班", "确定不用上班")
             .replace("和哥哥说好约会的呀", "明明已经和欧巴约定好要约会的呀")
             .replace("和欧巴说好约会的呀", "明明已经和欧巴约定好要约会的呀");
        return s;
    }

    public static String polishTranslatedKoreanForNotif(String origZh, String koRaw) {
        if (koRaw == null || koRaw.trim().isEmpty()) return "";
        String out = convertChineseBracketEmojis(koRaw).trim();
        String orig = origZh == null ? "" : origZh;
        out = out.replace("Suwan", "수완").replace("suwan", "수완").replace("Jingchan", "징찬").replace("jingchan", "징찬");
        if (orig.contains("秀完")) {
            out = out.replace("공연 끝나고 오빠", "수완 오빠").replace("공연이 끝나고 오빠", "수완 오빠").replace("공연 끝나고", "수완");
        }
        if (orig.contains("哥") || orig.contains("欧巴")) {
            out = out.replace("형제님", "오빠").replace("형님", "오빠").replace("오바마", "오빠");
        }
        if (orig.contains("打牌") || orig.contains("打完牌") || orig.contains("玩牌") || out.contains("카드 놀이")) {
            out = out.replace("카드 놀이 끝났어", "카드 다 쳤어")
                     .replace("카드 놀이가 끝났어", "카드 다 쳤어")
                     .replace("카드놀이 끝났어", "카드 다 쳤어")
                     .replace("카드 놀이", "카드게임");
        }
        if (orig.contains("百香果") || out.contains("백향과")) {
            out = out.replace("백향과", "패션프루트");
        }
        if (orig.contains("姑姑") && !orig.contains("姨")) {
            out = out.replace("이모", "고모");
        }
        if (orig.startsWith("嗯嗯") && out.startsWith("응, 응")) {
            out = "응응" + out.substring(4);
        }
        if (orig.contains("刮痧")) {
            out = out.replace("한의학 긁어내기", "한방 괄사").replace("긁어내기", "괄사");
        }
        if (orig.contains("晚上之前") || orig.contains("今晚之前")) {
            out = out.replace("밤이 되기 전에", "저녁 되기 전에").replace("밤 전에", "저녁 전에");
        }
        if (orig.contains("给你答复") || orig.contains("答复你")) {
            out = out.replace("대답해줄게", "답해줄게").replace("대답해 줄게", "답해줄게");
        }
        if (orig.contains("确定不工作") || out.contains("일하지 않을 것이라고 확신")) {
            out = out.replace("나는 일하지 않을 것이라고 확신합니다.", "확실히 일 안 해,")
                     .replace("일하지 않을 것이라고 확신합니다", "확실히 일 안 해")
                     .replace("나는 오빠랑 데이트하기로 약속했다.", "오빠랑 데이트하기로 약속했잖아~")
                     .replace("오빠랑 데이트하기로 약속했다", "오빠랑 데이트하기로 약속했잖아~");
        }
        if (orig.contains("不说") && orig.contains("了") && !orig.contains("你") && !orig.contains("别")) {
            out = out.replace("그런 말 좀 그만해", "그런 말 안 할래")
                     .replace("그런 말 그만해", "그런 말 안 할래")
                     .replace("그런 말 하지 마", "그런 말 안 할래");
        }
        if ((orig.contains("宝贝") || orig.contains("宝宝") || orig.contains("亲爱的"))
                && !orig.contains("婴儿") && !orig.contains("海绵宝宝") && !orig.contains("充电宝") && !orig.contains("支付宝")) {
            out = out.replaceAll("(?i)[,，]?\\s*\\b(baby|babe|darling|honey)\\b", ", 자기야")
                     .replace("친애하는", "자기야")
                     .replaceFirst("^,\\s*", "");
        }
        if ((orig.contains("喝醉了") || orig.contains("喝多了")) && orig.contains("就") && orig.contains("抱") && !orig.contains("昨天") && !orig.contains("上次") && !orig.contains("刚才")) {
            out = (orig.contains("哥哥") || orig.contains("欧巴")) ? "나 술 취하면 계속 오빠한테 안아달라고 해." : "나 술 취하면 계속 안아달라고 해.";
        }
        out = convertPlainDiaryKoreanToSpokenBanmal(out, orig);
        return out.trim();
    }

    public static String convertPlainDiaryKoreanToSpokenBanmal(String koIn, String origZh) {
        if (koIn == null || koIn.trim().isEmpty()) return "";
        String out = koIn.trim();
        // Preserve intentional single-register polite sentences & exclamations
        if ((out.endsWith("니다.") || out.endsWith("니다") || out.endsWith("세요.") || out.endsWith("세요") || out.endsWith("해요.") || out.endsWith("해요") || out.endsWith("가요.") || out.endsWith("가요") || out.endsWith("어요.") || out.endsWith("아요."))
                && !out.contains("했다") && !out.contains("있다.") && !out.contains("없다.") && !out.contains("이다.")) {
            return out;
        }
        if (out.startsWith("대단하다") || out.endsWith("맛있겠다!") || out.endsWith("맛있겠다.") || out.endsWith("좋겠다!") || out.endsWith("좋겠다.") || out.endsWith("재밌겠다!")) {
            return out;
        }
        // Mixed formal + diary repair (e.g. 1000008022.jpg)
        out = out.replace("확신합니다.", "확실해.").replace("확신합니다", "확실해")
                 .replace("결정했습니다.", "결정했어.").replace("약속했다.", "약속했잖아~").replace("약속했다", "약속했잖아~");

        // Split trailing punctuation (. ! ~)
        String trail = "";
        while (!out.isEmpty()) {
            char last = out.charAt(out.length() - 1);
            if (last == '.' || last == '!' || last == '~' || last == ' ') {
                trail = last + trail;
                out = out.substring(0, out.length() - 1);
            } else {
                break;
            }
        }
        trail = trail.trim();
        if (out.endsWith("다") && out.length() >= 2) {
            String converted = conjugateSingleDaTailJava(out);
            if (!converted.equals(out)) {
                out = converted;
                if (out.startsWith("나는 ")) {
                    String rest = out.substring(3).trim();
                    if (rest.startsWith("지금") || rest.startsWith("방금") || rest.startsWith("오늘") || rest.startsWith("이제") || rest.startsWith("벌써") || rest.startsWith("집에") || rest.startsWith("회사") || rest.startsWith("오빠") || rest.startsWith("밥")) {
                        out = rest;
                    }
                }
                String zh = origZh == null ? "" : origZh.trim();
                boolean warmZh = zh.endsWith("呀") || zh.endsWith("啦") || zh.endsWith("哦") || zh.endsWith("喔") || zh.endsWith("嘛") || zh.endsWith("哟") || zh.endsWith("~") || zh.endsWith("～");
                if (warmZh && !zh.contains("?") && !zh.contains("？") && !zh.contains("吗")) {
                    trail = "~";
                }
            }
        }
        // Also convert mid-sentence '다. ' or '다, ' clauses!
        out = out.replace("했다. ", "했어. ").replace("했다, ", "했어, ")
                 .replace("았다. ", "았어. ").replace("았다, ", "았어, ")
                 .replace("었다. ", "었어. ").replace("었다, ", "었어, ")
                 .replace("있다. ", "있어. ").replace("있다, ", "있어, ")
                 .replace("없다. ", "없어. ").replace("없다, ", "없어, ")
                 .replace("바빴다. ", "바빴어. ").replace("바빴다, ", "바빴어, ")
                 .replace("아팠다. ", "아팠어. ").replace("추웠다. ", "추웠어. ");
        return (out + trail).trim();
    }

    private static String conjugateSingleDaTailJava(String c) {
        if (c == null || !c.endsWith("다") || c.length() < 2) return c;
        if ((c.endsWith("니다") || c.endsWith("시다")) && !c.endsWith("아니다") && !c.endsWith("마시다")) return c;
        if (c.endsWith("대단하다") || c.endsWith("맛있겠다") || c.endsWith("좋겠다") || c.endsWith("재밌겠다") || c.equals("미쳤다")) return c;

        if (c.endsWith(" 것이다")) return c.substring(0, c.length() - 4) + " 거야";
        if (c.endsWith("것이다")) return c.substring(0, c.length() - 3) + "거야";
        if (c.endsWith("고 싶다")) return c.substring(0, c.length() - 4) + "고 싶어";
        if (c.endsWith("고싶다")) return c.substring(0, c.length() - 3) + "고싶어";
        if (c.endsWith("것 같다")) return c.substring(0, c.length() - 4) + "것 같아";
        if (c.endsWith("기 때문이다")) return c.substring(0, c.length() - 6) + "기 때문이야";
        if (c.endsWith("않는다")) return c.substring(0, c.length() - 3) + "않아";
        if (c.endsWith("않다")) return c.substring(0, c.length() - 2) + "않아";
        if (c.endsWith("못한다") || c.endsWith("못하다")) return c.substring(0, c.length() - 3) + "못해";

        // Unicode Hangul Jongseong ㅆ ((prev - 0xAC00) % 28 == 20): covers ALL past tense (-했다/-았다/-었다/-바빴다/-예뻤다/-고마웠다/-마셨다/-샀다) & -있다/-맛있다!
        char prev = c.charAt(c.length() - 2);
        if (prev >= 0xAC00 && prev <= 0xD7A3 && ((prev - 0xAC00) % 28) == 20) {
            return c.substring(0, c.length() - 1) + "어";
        }
        if (c.endsWith("한다") || c.endsWith("하다")) {
            return c.substring(0, c.length() - 2) + "해";
        }
        if (c.endsWith("는다") && c.length() >= 3) {
            char stem = c.charAt(c.length() - 3);
            String pre = c.substring(0, c.length() - 3);
            if (stem == '듣') return pre + "들어";
            if (stem == '걷') return pre + "걸어";
            if (stem == '묻') return pre + "물어";
            if (stem == '짓') return pre + "지어";
            if (stem == '붓') return pre + "부어";
            if (stem == '낫') return pre + "나아";
            if (stem == '눕') return pre + "누워";
            if (stem == '굽') return pre + "구워";
            if (stem == '돕') return pre + "도와";
            if (stem == '줍') return pre + "주워";
            if (stem >= 0xAC00 && stem <= 0xD7A3) {
                int jung = ((stem - 0xAC00) % 588) / 28;
                return pre + stem + ((jung == 0 || jung == 8) ? "아" : "어");
            }
        }
        String[][] irreg = new String[][]{
            {"배고프다", "배고파"}, {"고맙다", "고마워"}, {"귀엽다", "귀여워"}, {"그립다", "그리워"}, {"무섭다", "무서워"},
            {"어렵다", "어려워"}, {"가깝다", "가까워"}, {"반갑다", "반가워"}, {"부럽다", "부러워"}, {"아름답다", "아름다워"},
            {"외롭다", "외로워"}, {"즐겁다", "즐거워"}, {"차갑다", "차가워"}, {"뜨겁다", "뜨거워"}, {"아쉽다", "아쉬워"},
            {"아프다", "아파"}, {"슬프다", "슬퍼"}, {"바쁘다", "바빠"}, {"예쁘다", "예뻐"}, {"이쁘다", "이뻐"}, {"기쁘다", "기뻐"}, {"나쁘다", "나빠"}, {"고프다", "고파"},
            {"춥다", "추워"}, {"덥다", "더워"}, {"쉽다", "쉬워"}, {"맵다", "매워"},
            {"좋다", "좋아"}, {"싫다", "싫어"}, {"괜찮다", "괜찮아"}, {"맞다", "맞아"}, {"같다", "같아"}, {"많다", "많아"},
            {"힘들다", "힘들어"}, {"배부르다", "배불러"}, {"빠르다", "빨라"}, {"다르다", "달라"}, {"모르다", "몰라"},
            {"졸리다", "졸려"}, {"비싸다", "비싸"}, {"그렇다", "그래"}, {"어떻다", "어때"},
            {"빨갛다", "빨개"}, {"노랗다", "노래"}, {"파랗다", "파래"}, {"하얗다", "하얘"}, {"까맣다", "까매"},
            {"아니다", "아니야"}, {"없다", "없어"}, {"싶다", "싶어"},
            {"기다린다", "기다려"}, {"마신다", "마셔"}, {"모른다", "몰라"}, {"부른다", "불러"}, {"고른다", "골라"},
            {"만든다", "만들어"}, {"일어난다", "일어나"}, {"만난다", "만나"}, {"끝난다", "끝나"}, {"보낸다", "보내"}, {"지낸다", "지내"},
            {"들어간다", "들어가"}, {"돌아간다", "돌아가"}, {"나간다", "나가"}, {"간다", "가"},
            {"들어온다", "들어와"}, {"돌아온다", "돌아와"}, {"나온다", "나와"}, {"온다", "와"},
            {"잔다", "자"}, {"본다", "봐"}, {"준다", "줘"}, {"운다", "울어"}
        };
        for (String[] pair : irreg) {
            if (c.endsWith(pair[0])) {
                return c.substring(0, c.length() - pair[0].length()) + pair[1];
            }
        }
        if (c.endsWith("이다") && c.length() >= 3 && !c.endsWith("사이다")) {
            char nCh = c.charAt(c.length() - 3);
            if (nCh >= 0xAC00 && nCh <= 0xD7A3) {
                boolean hasB = ((nCh - 0xAC00) % 28) != 0;
                return c.substring(0, c.length() - 2) + (hasB ? "이야" : "야");
            }
        }
        if (c.endsWith("회사다") || c.endsWith("가게다") || c.endsWith("학교다") || c.endsWith("최고다") || c.endsWith("진짜다") || c.endsWith("농담이다")) {
            return c.substring(0, c.length() - 1) + "야";
        }
        return c;
    }

    public static String instantCouplePhraseTranslate(String text, boolean toChinese) {
        if (text == null) return "";
        String t = (!toChinese ? convertChineseBracketEmojis(text) : text).trim();
        if (t.isEmpty()) return "";
        if (!toChinese && !hasAnyCjk(t)) return t;
        // Strip trailing punctuation/spaces/hearts cleanly and reattach after lookup
        int endCore = t.length();
        while (endCore > 0) {
            char c = t.charAt(endCore - 1);
            if (Character.isLetterOrDigit(c) || (c >= '一' && c <= '鿿') || (c >= '가' && c <= '힣')) {
                break;
            }
            endCore--;
        }
        String core = endCore > 0 ? t.substring(0, endCore).trim() : t;
        String suffix = endCore < t.length() ? t.substring(endCore) : "";
        String mapped = null;
        if (!toChinese) {
            switch (core) {
                case "舒服": mapped = "편안해"; break;
                case "好舒服": mapped = "너무 편하고 좋아"; break;
                case "真舒服": mapped = "진짜 편하고 좋아"; break;
                case "很舒服": mapped = "아주 편해"; break;
                case "不舒服": mapped = "몸이 좀 안 좋아"; break;
                case "肚子不舒服": mapped = "배가 좀 불편해"; break;
                case "想你": mapped = "보고 싶어"; break;
                case "好想你": mapped = "너무 보고 싶어"; break;
                case "想你了": mapped = "보고 싶어졌어"; break;
                case "我也想你": mapped = "나도 보고 싶어"; break;
                case "爱你": mapped = "사랑해"; break;
                case "我爱你": mapped = "사랑해"; break;
                case "最爱你": mapped = "제일 사랑해"; break;
                case "亲亲": mapped = "뽀뽀"; break;
                case "么么哒": mapped = "쪽"; break;
                case "抱抱": mapped = "꼭 안아줄게"; break;
                case "抱抱亲亲": mapped = "안아주고 뽀뽀"; break;
                case "在干嘛": mapped = "뭐 해?"; break;
                case "你在干嘛": mapped = "자기 뭐 해?"; break;
                case "在做什么": mapped = "뭐 하고 있어?"; break;
                case "吃饭了吗": mapped = "밥 먹었어?"; break;
                case "吃了吗": mapped = "밥 먹었어?"; break;
                case "吃了": mapped = "먹었어"; break;
                case "吃过了": mapped = "다 먹었어"; break;
                case "吃饱了": mapped = "배부르게 먹었어"; break;
                case "还没吃": mapped = "아직 안 먹었어"; break;
                case "好吃": mapped = "맛있어"; break;
                case "真好吃": mapped = "진짜 맛있어"; break;
                case "好困": mapped = "너무 졸려"; break;
                case "困了": mapped = "졸려"; break;
                case "好累": mapped = "너무 피곤해"; break;
                case "累": mapped = "피곤해"; break;
                case "累了": mapped = "피곤해"; break;
                case "到家啦": mapped = "집 도착했어"; break;
                case "健身房不远": mapped = "헬스장 안 멀어"; break;
                case "我做了中医刮痧": mapped = "한방 괄사 받았어"; break;
                case "就我自己了": mapped = "이제 나 혼자야"; break;
                case "现在就我自己了": mapped = "이제 나 혼자야"; break;
                case "就我一个人了": mapped = "이제 나 혼자야"; break;
                case "只剩我自己了": mapped = "이제 나 혼자 남았어"; break;
                case "嗯嗯，就我自己了": mapped = "응응, 이제 나 혼자야"; break;
                case "嗯嗯,就我自己了": mapped = "응응, 이제 나 혼자야"; break;
                case "嗯，就我自己了": mapped = "응, 이제 나 혼자야"; break;
                case "我等一下洗漱好就回家，先去充电": mapped = "나 이따가 씻고 바로 집에 갈게, 일단 충전부터 좀 할게"; break;
                case "就是这么说的": mapped = "바로 그렇게 말한 거야"; break;
                case "那我们还不算再交往吧": mapped = "그럼 우리 아직 정식으로 사귀는 사이는 아닌 거지?"; break;
                case "那我们还不算在交往吧": mapped = "그럼 우리 아직 정식으로 사귀는 사이는 아닌 거지?"; break;
                case "先和哥哥抱抱": mapped = "일단 오빠랑 먼저 꼭 안자"; break;
                case "想": mapped = "응, 보고 싶어"; break;
                case "我还有一个朋友没定下来": mapped = "아직 일정 확정 못 한 친구가 한 명 더 있어"; break;
                case "哈哈洗漱好，现在出门运动": mapped = "하하 다 씻었어, 이제 운동하러 나가"; break;
                case "做了中医刮痧": mapped = "한방 괄사 받았어"; break;
                case "我做了刮痧": mapped = "괄사 마사지 받았어"; break;
                case "我去刮痧了": mapped = "괄사 받으러 갔어"; break;
                case "我做了拔罐": mapped = "부항 떴어"; break;
                case "我做了美甲": mapped = "네일아트 받았어"; break;
                case "辛苦了": mapped = "고생 많았어"; break;
                case "晚安": mapped = "잘 자"; break;
                case "早安": mapped = "좋은 아침"; break;
                case "早": mapped = "좋은 아침"; break;
                case "到了": mapped = "도착했어"; break;
                case "快到了": mapped = "거의 다 왔어"; break;
                case "到家了": mapped = "집에 도착했어"; break;
                case "到店里了": mapped = "가게에 도착했어"; break;
                case "出门了": mapped = "나왔어"; break;
                case "准备出门": mapped = "나갈 준비 중이야"; break;
                case "回家了": mapped = "집에 가는 중이야"; break;
                case "下班了": mapped = "퇴근했어"; break;
                case "我下课了": mapped = "나 수업 끝났어"; break;
                case "下课了": mapped = "수업 끝났어"; break;
                case "刚下课": mapped = "방금 수업 끝났어"; break;
                case "我刚下课": mapped = "나 방금 수업 끝났어"; break;
                case "好的哥哥，你打牌吧": mapped = "그래 오빠, 재밌게 카드 쳐~"; break;
                case "好的哥哥,你打牌吧": mapped = "그래 오빠, 재밌게 카드 쳐~"; break;
                case "你打牌吧": mapped = "재밌게 카드 쳐~"; break;
                case "打完牌了": mapped = "카드 다 쳤어"; break;
                case "哥哥打完牌了": mapped = "오빠 카드 다 쳤어"; break;
                case "哥哥，打完牌了": mapped = "오빠, 카드 다 쳤어"; break;
                case "欧巴打完牌了": mapped = "오빠 카드 다 쳤어"; break;
                case "欧巴，打完牌了": mapped = "오빠, 카드 다 쳤어"; break;
                case "还好": mapped = "괜찮아, 그 정도는 아니야"; break;
                case "还行": mapped = "그럭저럭 괜찮아"; break;
                case "还不饿": mapped = "아직 배 안 고파"; break;
                case "还不困": mapped = "아직 안 졸려"; break;
                case "上班了": mapped = "출근했어"; break;
                case "在忙": mapped = "지금 바빠"; break;
                case "忙完了": mapped = "바쁜 거 끝났어"; break;
                case "等一下": mapped = "잠깐만"; break;
                case "等会": mapped = "조금만 기다려줘"; break;
                case "马上": mapped = "금방 갈게"; break;
                case "没事": mapped = "괜찮아"; break;
                case "没关系": mapped = "괜찮아"; break;
                case "好的": mapped = "알겠어"; break;
                case "好呀": mapped = "좋아"; break;
                case "好哒": mapped = "좋아"; break;
                case "好": mapped = "응 좋아"; break;
                case "可以": mapped = "좋아 가능해"; break;
                case "嗯": mapped = "응"; break;
                case "嗯嗯": mapped = "응응"; break;
                case "哈哈": mapped = "하하"; break;
                case "哈哈哈": mapped = "하하하"; break;
                case "哈哈哈哈": mapped = "하하하하"; break;
                case "嘿嘿": mapped = "헤헤"; break;
                case "嘿嘿嘿": mapped = "헤헤헤"; break;
                case "嘿嘿嘿嘿": mapped = "헤헤헤헤"; break;
                case "嘻嘻": mapped = "히히"; break;
                case "嘻嘻嘻": mapped = "히히히"; break;
                case "呵呵": mapped = "허허"; break;
                case "对": mapped = "맞아"; break;
                case "对呀": mapped = "맞아"; break;
                case "对啊": mapped = "맞아"; break;
                case "对的": mapped = "맞아"; break;
                case "对啦": mapped = "맞아"; break;
                case "是的": mapped = "맞아"; break;
                case "是呀": mapped = "맞아"; break;
                case "是啊": mapped = "맞아"; break;
                case "不是": mapped = "아니야"; break;
                case "没有": mapped = "없어"; break;
                case "嗯呐": mapped = "응응"; break;
                case "嗯呢": mapped = "응응"; break;
                case "好嘞": mapped = "알겠어"; break;
                case "收到": mapped = "확인했어"; break;
                case "在吗": mapped = "자기 있어?"; break;
                case "干嘛呢": mapped = "뭐 하고 있어?"; break;
                case "呜呜": mapped = "흑흑"; break;
                case "去洗澡了": mapped = "씻으러 갈게"; break;
                case "洗澡了": mapped = "씻으러 갈게"; break;
                case "洗完了": mapped = "다 씻었어"; break;
                case "先睡了": mapped = "먼저 잘게"; break;
                case "睡了": mapped = "잘게"; break;
                case "醒了": mapped = "일어났어"; break;
                case "刚醒": mapped = "방금 일어났어"; break;
                case "好冷": mapped = "너무 추워"; break;
                case "冷": mapped = "추워"; break;
                case "好热": mapped = "너무 더워"; break;
                case "热": mapped = "더워"; break;
                case "小心点": mapped = "조심해"; break;
                case "注意安全": mapped = "안전 조심해"; break;
                case "知道了": mapped = "알겠어"; break;
                case "真的吗": mapped = "정말?"; break;
                case "为什么": mapped = "왜?"; break;
                case "谢谢": mapped = "고마워"; break;
                case "对不起": mapped = "미안해"; break;
                case "哥哥": mapped = "오빠"; break;
                case "老公": mapped = "자기야"; break;
                case "宝贝": mapped = "자기야"; break;
                case "你先忙吧": case "你先忙": case "你忙吧": mapped = "일단 바쁜 일 먼저 봐"; break;
                case "刚忙完": case "刚刚忙完": mapped = "방금 바쁜 일 끝났어"; break;
                case "困死了": mapped = "너무 졸려"; break;
                case "累死了": mapped = "너무 피곤해"; break;
                case "不说这样的话了": case "我不再说这样的话了": mapped = "그런 말 안 할래"; break;
                case "以后不说这样的话了": case "我以后不再说这样的话了": mapped = "앞으로는 그런 말 안 할래"; break;
                case "以后不说需要的话了": case "我以后不再说需要的话了": mapped = "앞으론 뭐 필요하다는 말 안 할래"; break;
                case "太矫情了，以后不说需要的话了": mapped = "너무 오글거렸네, 앞으론 뭐 필요하다는 말 안 할래"; break;
                case "是因为我不能滑雪吗": case "是因为我不能去滑雪吗": mapped = "내가 스키 타러 못 가게 돼서 그래?"; break;
                case "现在洗漱": case "我现在洗漱": mapped = "지금 씻는 중이야"; break;
                case "丢脸": case "好丢脸": case "真丢脸": mapped = "창피해"; break;
                case "确定不工作，和哥哥说好约会的呀": case "确定不工作,和哥哥说好约会的呀": mapped = "응, 확실히 일 안 해! 오빠랑 데이트하기로 약속했잖아~"; break;
                case "确定不工作": mapped = "확실히 일 안 해"; break;
                case "确定不上班": mapped = "확실히 출근 안 해"; break;
                default: break;
            }
        } else {
            switch (core) {
                case "보고 싶어": mapped = "好想你"; break;
                case "사랑해": mapped = "我爱你"; break;
                case "뭐 해": mapped = "在干嘛"; break;
                case "밥 먹었어": mapped = "吃饭了吗"; break;
                case "잘 자": mapped = "晚安"; break;
                case "좋은 아침": mapped = "早安"; break;
                case "도착했어": mapped = "到了"; break;
                case "괜찮아": mapped = "没事"; break;
                case "고생했어": mapped = "辛苦了"; break;
                case "조심해": mapped = "注意安全"; break;
                case "호 바빳다": case "호 바빴다": case "휴 바빴다": mapped = "呼，刚才好忙呀"; break;
                case "바빳다": case "바빴다": mapped = "刚才好忙呀"; break;
                default: break;
            }
        }
        if (mapped != null) {
            if (!toChinese && suffix.endsWith("？")) suffix = suffix.substring(0, suffix.length() - 1) + "?";
            else if (!toChinese && suffix.endsWith("！")) suffix = suffix.substring(0, suffix.length() - 1) + "!";
            else if (!toChinese && "。".equals(suffix)) suffix = "";
            if (!toChinese && mapped.endsWith("?") && suffix.startsWith("?")) suffix = suffix.substring(1);
            return mapped + suffix;
        }
        if (!toChinese && (t.contains("，") || t.contains(",") || t.contains("。"))) {
            String[] clauses = t.split("[，,。]+");
            if (clauses.length >= 2 && clauses.length <= 4) {
                StringBuilder joined = new StringBuilder();
                boolean allMatched = true;
                for (String cl : clauses) {
                    String sub = cl.trim();
                    if (sub.isEmpty()) continue;
                    String trSub = !hasAnyCjk(sub) ? sub : instantCouplePhraseTranslate(sub, false);
                    if (trSub.isEmpty() || hasAnyCjk(trSub)) {
                        allMatched = false;
                        break;
                    }
                    if (joined.length() > 0) joined.append(", ");
                    joined.append(trSub);
                }
                if (allMatched && joined.length() > 0) {
                    return joined.toString();
                }
            }
        }
        return "";
    }

    public static String ensureBodyTranslatedForRole(String role, String body) {
        if (body == null || body.trim().isEmpty()) return body;
        String clean = (!"jingchan".equals(role) ? convertChineseBracketEmojis(body) : body).trim();
        if (!"jingchan".equals(role) && hasAnyCjk(clean)) {
            String instantKo = instantCouplePhraseTranslate(clean, false);
            if (!instantKo.isEmpty() && !hasAnyCjk(instantKo)) return instantKo;
            String norm = preNormalizeChineseSlangForKo(clean);
            if (!hasAnyCjk(norm)) return norm;
            String instantNormKo = instantCouplePhraseTranslate(norm, false);
            if (!instantNormKo.isEmpty() && !hasAnyCjk(instantNormKo)) return instantNormKo;
            String ko = quickTranslateForReply(norm, false);
            if (ko != null && !ko.isEmpty() && (hasHangul(ko) || !hasAnyCjk(ko))) {
                return polishTranslatedKoreanForNotif(clean, ko);
            }
            String mmKo = translateViaMyMemoryFallback(norm, false);
            if (mmKo != null && !mmKo.isEmpty() && (hasHangul(mmKo) || !hasAnyCjk(mmKo))) {
                return polishTranslatedKoreanForNotif(clean, mmKo);
            }
            return norm;
        } else if ("jingchan".equals(role) && hasHangul(clean) && !hasCjkNoHangul(clean)) {
            String instantZh = instantCouplePhraseTranslate(clean, true);
            if (!instantZh.isEmpty()) return instantZh;
            String zh = quickTranslateForReply(clean, true);
            if (zh != null && !zh.isEmpty() && !hasHangul(zh)) {
                return zh;
            }
            String mmZh = translateViaMyMemoryFallback(clean, true);
            if (mmZh != null && !mmZh.isEmpty() && !hasHangul(mmZh)) {
                return mmZh;
            }
        }
        return clean;
    }

    public static void cancelAllMessageNotifs(Context ctx) {
        if (ctx == null) return;
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                StatusBarNotification[] active = nm.getActiveNotifications();
                if (active != null) {
                    for (StatusBarNotification sbn : active) {
                        if (sbn != null && sbn.getId() != FG_NOTIF_ID) {
                            String tag = sbn.getTag();
                            if (tag != null) {
                                try { nm.cancel(tag, sbn.getId()); } catch (Exception ignored) {}
                            }
                            try { nm.cancel(sbn.getId()); } catch (Exception ignored) {}
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
    }

    public static int resolveRawToneResId227(String key) {
        if (key == null) return 0;
        if ("chime".equals(key)) return R.raw.cw_tone_chime;
        if ("bubble".equals(key)) return R.raw.cw_tone_bubble;
        if ("musicbox".equals(key)) return R.raw.cw_tone_musicbox;
        if ("heart".equals(key)) return R.raw.cw_tone_heart;
        if ("sparkle".equals(key)) return R.raw.cw_tone_sparkle;
        if ("wechat".equals(key)) return R.raw.cw_tone_wechat;
        if ("guzheng".equals(key)) return R.raw.cw_tone_guzheng;
        if ("jade".equals(key)) return R.raw.cw_tone_jade;
        return 0;
    }

    public static boolean isBuiltInRawToneKey227(String key) {
        return resolveRawToneResId227(key) != 0;
    }

    public static String getBuiltInToneDisplayTitle227(String key, boolean isJc, SharedPreferences prefs) {
        if (key == null || key.isEmpty() || "system".equals(key)) return "";
        if ("chime".equals(key)) return isJc ? "浪漫风铃" : "로맨틱 차임";
        if ("bubble".equals(key)) return isJc ? "清脆水滴" : "톡톡 물방울";
        if ("musicbox".equals(key)) return isJc ? "八音盒" : "오르골";
        if ("heart".equals(key)) return isJc ? "心动双响" : "두근두근";
        if ("sparkle".equals(key)) return isJc ? "星光闪耀" : "스파클";
        if ("wechat".equals(key)) return isJc ? "微信叮咚" : "위챗 딩동";
        if ("guzheng".equals(key)) return isJc ? "古筝清音" : "고쟁 청음";
        if ("jade".equals(key)) return isJc ? "玉笛风铃" : "옥피리 풍경";
        if ("custom".equals(key)) {
            String cn = prefs != null ? prefs.getString("selected_app_tone_name", "").trim() : "";
            if (!cn.isEmpty()) return cn;
            return isJc ? "自定义语音铃声" : "내 목소리 알림음";
        }
        return "";
    }

    public static android.net.Uri resolveDesiredToneUri227(Context ctx, SharedPreferences prefs) {
        android.net.Uri defUri = android.provider.Settings.System.DEFAULT_NOTIFICATION_URI != null
                ? android.provider.Settings.System.DEFAULT_NOTIFICATION_URI
                : android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION);
        if (ctx == null || prefs == null) return defUri;
        String toneKey = prefs.getString("selected_app_tone_key", "system");
        if (toneKey == null || toneKey.trim().isEmpty()) toneKey = "system";
        toneKey = toneKey.trim();
        int rawResId = resolveRawToneResId227(toneKey);
        if (rawResId != 0) {
            return android.net.Uri.parse("android.resource://" + ctx.getPackageName() + "/" + rawResId);
        }
        if ("custom".equals(toneKey)) {
            String customUriStr = prefs.getString("selected_app_tone_uri", "").trim();
            if (!customUriStr.isEmpty()) {
                return android.net.Uri.parse(customUriStr);
            }
        }
        return defUri;
    }

    public static String resolveSyncedMsgChannelId(Context ctx) {
        if (ctx == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return CH_MSG;
        synchronized (sChSyncLock) {
            try {
                NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm == null) return CH_MSG;
                SharedPreferences prefs = ctx.getSharedPreferences("cw_prefs", Context.MODE_PRIVATE);
                boolean isJc = "jingchan".equals(prefs.getString("role", "suwan"));
                String activeId = prefs.getString("active_msg_ch_id_v96", CH_MSG);
                if (activeId == null || activeId.trim().isEmpty()) activeId = CH_MSG;

                String selectedToneKey = prefs.getString("selected_app_tone_key", "system");
                if (selectedToneKey == null || selectedToneKey.trim().isEmpty()) selectedToneKey = "system";
                selectedToneKey = selectedToneKey.trim();
                android.net.Uri desiredUri = resolveDesiredToneUri227(ctx, prefs);
                String desiredUriStr = desiredUri != null ? desiredUri.toString() : "";
                String desiredSig = selectedToneKey + "|" + desiredUriStr;
                String prevAppliedSig = prefs.getString("last_applied_tone_sig_v227", "");
                boolean appToneSelectionChanged = !prevAppliedSig.equals(desiredSig);

                android.net.Uri actualSysUri = null;
                try {
                    actualSysUri = android.media.RingtoneManager.getActualDefaultRingtoneUri(ctx, android.media.RingtoneManager.TYPE_NOTIFICATION);
                } catch (Throwable ignoredAct) {}
                String actualStr = actualSysUri != null ? actualSysUri.toString() : "";
                String prevGlobalStr = prefs.getString("last_phone_global_notif_uri_v96", "");
                boolean globalPhoneSoundChanged = "system".equals(selectedToneKey)
                        && !actualStr.isEmpty() && !prevGlobalStr.isEmpty() && !actualStr.equals(prevGlobalStr);

                NotificationChannel existing = nm.getNotificationChannel(activeId);
                boolean needRotate = false;
                boolean preserveBypassDnd = false;
                if (existing != null) {
                    preserveBypassDnd = existing.canBypassDnd();
                    android.net.Uri chSound = existing.getSound();
                    if (appToneSelectionChanged) {
                        if (chSound == null || desiredUri == null || !desiredUri.equals(chSound)) {
                            needRotate = true;
                        }
                    } else if (globalPhoneSoundChanged) {
                        if (chSound != null
                                && !android.provider.Settings.System.DEFAULT_NOTIFICATION_URI.equals(chSound)
                                && (actualSysUri == null || !actualSysUri.equals(chSound))) {
                            needRotate = true;
                        }
                    }
                }
                if (needRotate) {
                    String oldId = activeId;
                    int seq = prefs.getInt("active_msg_ch_seq_v96", 0) + 1;
                    activeId = CH_MSG + "_" + seq;
                    prefs.edit()
                            .putInt("active_msg_ch_seq_v96", seq)
                            .putString("active_msg_ch_id_v96", activeId)
                            .putString("last_phone_global_notif_uri_v96", actualStr)
                            .putString("last_applied_tone_sig_v227", desiredSig)
                            .apply();
                    try { nm.deleteNotificationChannel(oldId); } catch (Throwable ignoredDel) {}
                    try {
                        List<NotificationChannel> allChs = nm.getNotificationChannels();
                        if (allChs != null) {
                            for (NotificationChannel c : allChs) {
                                if (c == null) continue;
                                String cid = c.getId();
                                if (cid != null && (cid.equals(CH_MSG) || cid.startsWith(CH_MSG + "_")) && !cid.equals(activeId)) {
                                    try { nm.deleteNotificationChannel(cid); } catch (Throwable ignoredOld) {}
                                }
                            }
                        }
                    } catch (Throwable ignoredSweep) {}
                    existing = null;
                } else {
                    SharedPreferences.Editor edSync = prefs.edit();
                    boolean dirtySync = false;
                    if (!actualStr.isEmpty() && !actualStr.equals(prevGlobalStr)) {
                        edSync.putString("last_phone_global_notif_uri_v96", actualStr);
                        dirtySync = true;
                    }
                    if (!prevAppliedSig.equals(desiredSig)) {
                        edSync.putString("last_applied_tone_sig_v227", desiredSig);
                        dirtySync = true;
                    }
                    if (dirtySync) edSync.apply();
                }

                if (existing == null) {
                    String toneLbl = getBuiltInToneDisplayTitle227(selectedToneKey, isJc, prefs);
                    String baseChTitle = isJc ? "⚡ 实时消息 · 即时提醒" : "⚡ 실시간 메시지 · 즉시 알림";
                    String chTitle = (!toneLbl.isEmpty()) ? (baseChTitle + " (" + toneLbl + ")") : baseChTitle;
                    NotificationChannel msg = new NotificationChannel(activeId, chTitle, NotificationManager.IMPORTANCE_HIGH);
                    msg.enableLights(true);
                    msg.enableVibration(true);
                    msg.setShowBadge(true);
                    if (preserveBypassDnd) {
                        try { msg.setBypassDnd(true); } catch (Throwable ignoredDnd) {}
                    }
                    android.media.AudioAttributes notifAttrs = new android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build();
                    msg.setSound(desiredUri, notifAttrs);
                    msg.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
                    nm.createNotificationChannel(msg);
                }
                return activeId;
            } catch (Throwable ignored) {
                return CH_MSG;
            }
        }
    }

    private void createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm == null) return;
            try { nm.deleteNotificationChannel(CH_FG_LEGACY); } catch (Throwable ignored) {}
            try { nm.deleteNotificationChannel(CH_MSG_LEGACY_V3); } catch (Throwable ignored) {}
            try { nm.deleteNotificationChannel(CH_MSG_LEGACY_V4); } catch (Throwable ignored) {}
            boolean isJc = "jingchan".equals(getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan"));
            NotificationChannel fg = new NotificationChannel(
                    CH_FG,
                    isJc ? "顶部后台常驻栏（关闭即可永久隐藏）" : "상단 '대기 중' 고정바 (끄면 완전히 숨김)",
                    NotificationManager.IMPORTANCE_MIN
            );
            fg.setDescription(isJc ? "仅关闭此项即可隐藏常驻栏，实时消息通知 100% 正常弹窗响铃。" : "이 항목만 꺼도 실시간 메시지 푸시 알림은 100% 정상 작동해요.");
            fg.setShowBadge(false);
            fg.enableLights(false);
            fg.enableVibration(false);
            fg.setSound(null, null);
            fg.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
            nm.createNotificationChannel(fg);

            resolveSyncedMsgChannelId(this);

            NotificationChannel silentMsg = new NotificationChannel(
                    CH_MSG_SILENT,
                    isJc ? "静音消息 · 安静提醒" : "무음 메시지 · 조용한 알림",
                    NotificationManager.IMPORTANCE_LOW
            );
            silentMsg.enableVibration(false);
            silentMsg.setSound(null, null);
            silentMsg.setShowBadge(true);
            nm.createNotificationChannel(silentMsg);
        }
    }

    private Notification buildForegroundNotif() {
        Intent tapIntent;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            tapIntent = new Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
            tapIntent.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
            tapIntent.putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CH_FG);
            tapIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        } else {
            tapIntent = new Intent(this, MainActivity.class);
            tapIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        }
        int pFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(this, 107, tapIntent, pFlags);

        boolean isJcFg = false;
        try {
            isJcFg = "jingchan".equals(getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan"));
        } catch (Throwable ignoredRole) {}
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CH_FG)
                : new Notification.Builder(this);
        b.setContentTitle(isJcFg ? "灿完时光 后台实时连接" : "灿完时光 백그라운드 연결")
                .setContentText(isJcFg ? "点此关闭该通知开关即可永久隐藏此常驻栏（不影响消息提醒）" : "여기를 눌러 스위치만 끄면 이 고정바가 영구 숨김돼요")
                .setSmallIcon(R.drawable.ic_stat_heart)
                .setContentIntent(pi)
                .setGroup(GRP_FG_DAEMON)
                .setSortKey("zzzz_daemon")
                .setVisibility(Notification.VISIBILITY_SECRET)
                .setPriority(Notification.PRIORITY_MIN)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setNumber(0)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .setOngoing(true);
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFERRED);
        }
        return b.build();
    }

    public static boolean hasHangul(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\uAC00' && c <= '\uD7A3') return true;
        }
        return false;
    }

    public static boolean hasCjkNoHangul(String s) {
        if (s == null || hasHangul(s)) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u4E00' && c <= '\u9FFF') return true;
        }
        return false;
    }

    /**
     * Royal · v58 Cross-Device Role Collision Rescuer:
     * When Jingchan is staying in South Korea (Asia/Seoul) on an un-updated session whose myRole flipped to "suwan",
     * her outgoing packets still carry her distinct physical `clientId` (or pure-CJK Chinese text).
     * Never drop a partner packet from a different physical `clientId`: normalize it to `partnerRole` in-place!
     */
    private static String resolveEffectivePacketRoleV58(SharedPreferences prefs, String myRole, JSONObject pkt) {
        if (pkt == null) return "";
        String normMy = "jingchan".equals(myRole) ? "jingchan" : "suwan";
        String partnerRole = "suwan".equals(normMy) ? "jingchan" : "suwan";
        String pktRole = pkt.optString("myRole", "").trim();
        String myCid = (prefs != null) ? prefs.getString("device_client_id", "").trim() : "";
        String pktCid = pkt.optString("clientId", "").trim();
        if (!pktCid.isEmpty() && !myCid.isEmpty() && pktCid.equals(myCid)) {
            return normMy; // Proven same physical device -> self
        }
        if (!pktRole.isEmpty() && !pktRole.equals(normMy)) {
            return pktRole; // Already cleanly tagged as partner
        }
        boolean provenOtherDevice = (!pktCid.isEmpty() && !myCid.isEmpty() && !pktCid.equals(myCid));
        boolean cjkPartnerEvidence = false;
        if (!provenOtherDevice && "suwan".equals(normMy)) {
            JSONObject m = pkt.optJSONObject("msg");
            String orig = (m != null) ? m.optString("original", "") : pkt.optString("orig", pkt.optString("body", ""));
            String tgtL = (m != null) ? m.optString("tgtLang", "") : pkt.optString("tgtLang", "");
            if (hasCjkNoHangul(orig) && (tgtL.isEmpty() || "ko".equals(tgtL))) {
                cjkPartnerEvidence = true;
            }
        }
        if (provenOtherDevice || cjkPartnerEvidence) {
            String ver = pkt.optString("v", "");
            try {
                pkt.put("myRole", partnerRole);
                if ("pro2_signal".equals(ver) || "pro2_media".equals(ver)) {
                    if (normMy.equals(pkt.optString("sender", ""))) pkt.put("sender", partnerRole);
                    if (normMy.equals(pkt.optString("msgSender", ""))) pkt.put("msgSender", partnerRole);
                    JSONObject m = pkt.optJSONObject("msg");
                    if (m != null) {
                        String ms = m.optString("sender", "");
                        if (ms.isEmpty() || ms.equals(normMy)) m.put("sender", partnerRole);
                    }
                    JSONObject meta = pkt.optJSONObject("meta");
                    if (meta != null && normMy.equals(meta.optString("sender", ""))) {
                        meta.put("sender", partnerRole);
                    }
                    if ("suwan".equals(normMy)) {
                        String t = pkt.optString("title", "");
                        if ((t.contains("수완") || t.contains("秀完")) && !t.contains("징찬") && !t.contains("靖灿")) {
                            pkt.put("title", "💜 징찬");
                        }
                    }
                }
            } catch (Throwable ignoredMut) {}
            return partnerRole;
        }
        return pktRole;
    }

    private LinkedHashSet<String> loadSeenIds(SharedPreferences prefs, String key) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        String raw = prefs.getString(key, "");
        if (raw != null && !raw.isEmpty()) {
            String[] parts = raw.split(",");
            for (String p : parts) {
                String clean = p.trim();
                if (!clean.isEmpty()) {
                    set.add(clean);
                    if (!clean.endsWith(":tr")) addGlobalSeenId176(clean);
                }
            }
        }
        return set;
    }

    private void saveSeenIds(SharedPreferences prefs, String key, LinkedHashSet<String> set, String lastId, long streamSec) {
        while (set.size() > 1400) {
            Iterator<String> it = set.iterator();
            if (it.hasNext()) {
                it.next();
                it.remove();
            } else {
                break;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (String s : set) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        SharedPreferences.Editor ed = prefs.edit().putString(key, sb.toString());
        if (lastId != null && !lastId.isEmpty()) ed.putString("last_id", lastId);
        if (streamSec > 0L) ed.putLong("last_stream_sec", streamSec);
        ed.apply();
    }

    // IDs are already reserved by the transport. Recheck the read watermark, not seen IDs.
    private boolean dropDelayed159(SharedPreferences prefs,long ts,String id,String tab) {
        long idTs176 = extractTrueIdEpochMs176(id);
        long effTs = (idTs176 > 0L) ? idTs176 : ts;
        if(effTs<=0L)return false;
        long readWm176 = prefs.getLong("my_read_upto_ts",0L);
        if(idTs176 > 0L && readWm176 > 0L && idTs176 <= readWm176) return true;
        long age=System.currentTimeMillis()-effTs;
        if(age<=120000L)return false;
        if(id==null||id.trim().isEmpty()||id.startsWith("pev_")||!"translator".equals(tab))
            return age>1800000L;
        return age>=43200000L||(readWm176 > 0L && effTs <= readWm176);
    }

    private void dispatchIncomingPush(SharedPreferences prefs, String role, String title, String body, long whenMs) {
        dispatchIncomingPush(prefs, role, title, body, whenMs, null, "", "", "");
    }

    private void dispatchIncomingPush(SharedPreferences prefs, String role, String title, String body, long whenMs, String rawPro2Json) {
        dispatchIncomingPush(prefs, role, title, body, whenMs, rawPro2Json, "", "", "");
    }

    private void dispatchIncomingPush(final SharedPreferences prefs, final String role, final String title, final String body, final long whenMs, final String rawPro2Json, final String targetTab, final String targetSub) {
        dispatchIncomingPush(prefs, role, title, body, whenMs, rawPro2Json, targetTab, targetSub, "");
    }

    private void dispatchIncomingPush(final SharedPreferences prefs, final String role, final String title, final String body, final long whenMs, final String rawPro2Json, final String targetTab, final String targetSub, final String eventId) {
        dispatchIncomingPush(prefs,role,title,body,whenMs,rawPro2Json,targetTab,targetSub,eventId,whenMs);
    }
    private void dispatchIncomingPush(final SharedPreferences prefs, final String role, final String title, final String body, final long whenMs, final String rawPro2Json, final String targetTab, final String targetSub, final String eventId, final long widgetTs161) {
        if (body == null || body.isEmpty()) return;
        if (body.startsWith("⏳ 번역 중") || body.startsWith("⏳ 正在翻译")) return;

        // Block stale/already-read messages before ringing OS notification bar!
        if (dropDelayed159(prefs, whenMs, eventId, targetTab)) {
            return;
        }

        boolean needsBgTranslate = (!"jingchan".equals(role) && hasAnyCjk(body))
                || ("jingchan".equals(role) && hasHangul(body) && !hasCjkNoHangul(body));
        boolean fgVisibleNow = MainActivity.isForegroundActivityAlive218() || MainActivity.isActivelyVisibleOnScreen();
        boolean fgActivelyTouched = "translator".equals(targetTab) && MainActivity.reading159();
        if (fgVisibleNow) {
            MainActivity.deliverIncomingFromService(title, body, rawPro2Json);
            if (fgActivelyTouched) {
                return;
            }
        }

        acquireShortDozeWakeLock(4500L);
        // Guarantee BOTH widget & notification text are translated into recipient's language (Suwan = Korean, Jingchan = Chinese)!
        if (needsBgTranslate) {
            final java.util.concurrent.atomic.AtomicBoolean claimed = new java.util.concurrent.atomic.AtomicBoolean();
            final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
            final Runnable fallback = () -> {
                if (claimed.compareAndSet(false, true))
                    finalizeAndPostNotif(prefs, role, title, body, whenMs, targetTab, targetSub, eventId);
            };
            handler.postDelayed(fallback, 1200L);
            new Thread(() -> {
                String translated = body;
                try {
                    String result = ensureBodyTranslatedForRole(role, body);
                    if (result != null && !result.trim().isEmpty()) translated = result;
                } catch (Exception ignoredTranslation) {}
                if (claimed.compareAndSet(false, true)) {
                    handler.removeCallbacks(fallback);
                    finalizeAndPostNotif(prefs, role, title, translated, whenMs, targetTab, targetSub, eventId);
                }
                try { ChanwanCoupleWidgetProvider.onBackgroundMessageArrived(ChanwanPushService.this, title, translated, widgetTs161>0?widgetTs161:whenMs, eventId, "translator".equals(targetTab)); } catch (Throwable ignoredW) {}
            }, "ChanwanNotifTrans").start();
        } else {
            try { ChanwanCoupleWidgetProvider.onBackgroundMessageArrived(this, title, body, widgetTs161>0?widgetTs161:whenMs, eventId, "translator".equals(targetTab)); } catch (Throwable ignoredW) {}
            finalizeAndPostNotif(prefs, role, title, body, whenMs, targetTab, targetSub, eventId);
        }
    }

    private void finalizeAndPostNotif(SharedPreferences prefs, String role, String title, String finalBody, long whenMs, String targetTab, String targetSub) {
        finalizeAndPostNotif(prefs, role, title, finalBody, whenMs, targetTab, targetSub, "");
    }

    private void finalizeAndPostNotif(SharedPreferences prefs, String role, String title, String finalBody, long whenMs, String targetTab, String targetSub, String eventId) {
        if (finalBody == null || finalBody.isEmpty()) return;
        if ("translator".equals(targetTab) && MainActivity.reading159()) return;
        if (dropDelayed159(prefs, whenMs, eventId, targetTab)) return;

        prefs.edit()
                .putString("last_push_title", title)
                .putString("last_push_body", finalBody)
                .putLong("last_push_when", whenMs)
                .apply();

        long nowMs = System.currentTimeMillis();
        String cleanEvId = (eventId != null) ? eventId.trim() : "";
        int notifId;
        boolean silentInPlaceUpdate = false;
        synchronized (dedupLock) {
            if (notifiedEvIds205 == null) {
                notifiedEvIds205 = loadSeenIds(prefs, "notified_ev_ids_205");
            }
            String fp = title + "|" + finalBody;
            boolean provenDistinctIds = !cleanEvId.isEmpty() && !lastEventId.isEmpty() && !cleanEvId.equals(lastEventId);
            boolean provenSameId = !cleanEvId.isEmpty() && cleanEvId.equals(lastEventId);
            boolean canUpgradeSameRecent = provenSameId && "suwan".equals(role) && lastNotifId > FG_NOTIF_ID
                    && (nowMs - lastFpMs) < 12000L && hasHangul(finalBody) && !lastBody.equals(finalBody);
            if (!cleanEvId.isEmpty() && notifiedEvIds205.contains(cleanEvId) && !canUpgradeSameRecent) {
                return;
            }
            // Royal · v26: NEVER drop or silently overwrite distinct message/heart/hug IDs — even when the user sends "자기", "자기" 0.5s apart!
            if (!provenDistinctIds) {
                boolean samePipeBurst = provenSameId || ((nowMs - lastFpMs) < 4500L);
                if ((fp.equals(lastFp) || (provenSameId && !lastBody.isEmpty() && lastBody.equals(finalBody))) && samePipeBurst) {
                    return;
                }
            }
            if (!provenDistinctIds && "suwan".equals(role) && lastNotifId > FG_NOTIF_ID && (nowMs - lastFpMs) < 12000L
                    && (provenSameId || (hasCjkNoHangul(lastBody) && (nowMs - lastFpMs) < 3500L)) && hasHangul(finalBody) && !lastBody.equals(finalBody)) {
                // Coalesce ONLY raw-Chinese -> translated-Korean upgrade of the EXACT SAME message event!
                notifId = lastNotifId;
                silentInPlaceUpdate = true;
            } else {
                notifId = nextChatId233(nowMs, lastNotifId);
            }
            lastFp = fp;
            lastFpMs = nowMs;
            if (whenMs > 0L) lastEventWhenMs = whenMs;
            lastBody = finalBody;
            if (!cleanEvId.isEmpty()) {
                lastEventId = cleanEvId;
                if (notifiedEvIds205.add(cleanEvId)) {
                    while (notifiedEvIds205.size() > 800) {
                        Iterator<String> it205 = notifiedEvIds205.iterator();
                        if (it205.hasNext()) { it205.next(); it205.remove(); } else break;
                    }
                    saveSeenIds(prefs, "notified_ev_ids_205", notifiedEvIds205, null, 0L);
                }
            } else if (provenDistinctIds || (nowMs - lastFpMs) >= 1500L) lastEventId = "";
            lastNotifId = notifId;
        }

        if ("translator".equals(targetTab) && !silentInPlaceUpdate && !cleanEvId.isEmpty() && !cleanEvId.startsWith("pev_")) {
            long sentAt242=extractTrueIdEpochMs176(cleanEvId);
            if (sentAt242>0L) recordDelay242(prefs,role,prefs.getString("room",DEFAULT_ROOM),sentAt242);
        }
        showMessageNotif(title, finalBody, whenMs, notifId, silentInPlaceUpdate, targetTab, targetSub);
    }

    private void handlePro2SyncStreamPayload(SharedPreferences prefs, String role, String rawMsg, long fallbackWhenMs, LinkedHashSet<String> seenPro2Ids) {
        if (rawMsg == null || rawMsg.isEmpty() || !rawMsg.startsWith("{")) return;
        try {
            JSONObject pObj = new JSONObject(rawMsg);
            String pktRole = resolveEffectivePacketRoleV58(prefs, role, pObj);
            if (!pktRole.isEmpty() && pktRole.equals(role)) {
                return;
            }
            rawMsg = pObj.toString();
            if (pObj.optInt("__e2ee", 0) == 1 || pObj.optBoolean("__cw_e2ee", false)) {
                final String outerMid = pObj.optString("mid", "").trim();
                final String outerKind = pObj.optString("kind", "").trim();
                final long e2eeTs = pObj.optLong("ts", 0L);
                final boolean shouldNotify = pObj.optBoolean("notify", false) && e2eeTs > 1000L;
                final String e2eeDedupKey = "e2ee_" + (!outerMid.isEmpty() ? outerMid : String.valueOf(e2eeTs));
                boolean forwarded235 = MainActivity.isForegroundActivityAlive218() || MainActivity.isActivelyVisibleOnScreen();
                if (forwarded235) {
                    if (shouldNotify && "chat_msg_fast".equals(outerKind)) {
                        enqueuePendingWebViewPacket(prefs, rawMsg);
                    }
                    MainActivity.deliverIncomingFromService("", "", rawMsg);
                    if (shouldNotify && MainActivity.reading159()) {
                        markSeenAcrossAllPipes(prefs, e2eeDedupKey, seenPro2Ids, null);
                        if (!outerMid.isEmpty()) {
                            markSeenAcrossAllPipes(prefs, outerMid, seenPro2Ids, null);
                        }
                        return;
                    }
                }
                if (!shouldNotify) {
                    return;
                }
                if (!forwarded235 && "chat_msg_fast".equals(outerKind)) {
                    enqueuePendingWebViewPacket(prefs, rawMsg);
                }
                if ((!outerMid.isEmpty() && isStaleOrAlreadyRead(prefs, outerMid, e2eeTs, true))
                        || seenPro2Ids.contains(e2eeDedupKey)
                        || isStaleOrAlreadyRead(prefs, e2eeDedupKey, e2eeTs, true)) {
                    return;
                }
                if (MainActivity.reading159()) return;
                markSeenAcrossAllPipes(prefs, e2eeDedupKey, seenPro2Ids, null);
                if (!outerMid.isEmpty()) {
                    markSeenAcrossAllPipes(prefs, outerMid, seenPro2Ids, null);
                }
                acquireShortDozeWakeLock(4800L);
                String eTitle = "suwan".equals(role) ? "💜 징찬" : "💜 秀完";
                String eBody = "suwan".equals(role) ? "🔒 암호화된 새 메시지가 도착했어요 💌" : "🔒 收到一条加密新消息 💌";
                String evKey = !outerMid.isEmpty() ? outerMid : e2eeDedupKey;
                finalizeAndPostNotif(prefs, role, eTitle, eBody, e2eeTs > 1000L ? e2eeTs : System.currentTimeMillis(), "translator", "messenger", evKey);
                return;
            }
            String ver = pObj.optString("v", "");
            if ("pro2_signal".equals(ver)) {
                String kind = pObj.optString("kind", "");
                if ("remote_force_update".equals(kind)) {
                    MainActivity.prestageSeoulOtaInBackground(getApplicationContext());
                }
                boolean isImportantQueueKind = "chat_msg_fast".equals(kind) || "os_push_fast".equals(kind) || "ai_trans".equals(kind)
                        || "video_vault_ready".equals(kind) || "partner_event_push".equals(kind)
                        || "react".equals(kind) || "edit".equals(kind) || "delete".equals(kind)
                        || ("read".equals(kind) && pObj.optBoolean("humanVerified", false));
                if (MainActivity.isForegroundActivityAlive218() || MainActivity.isActivelyVisibleOnScreen()) {
                    if (isImportantQueueKind) enqueuePendingWebViewPacket(prefs, rawMsg);
                    MainActivity.deliverIncomingFromService("", "", rawMsg);
                    if (MainActivity.reading159()) {
                        return;
                    }
                }
                if ("chat_msg_fast".equals(kind)) {
                    enqueuePendingWebViewPacket(prefs, rawMsg);
                    JSONObject m = pObj.optJSONObject("msg");
                    if (m != null) {
                        String mid = m.optString("id", "");
                        String sender = m.optString("sender", "");
                        String normS = (sender.equals("jingchan") || sender.contains("靖灿")) ? "jingchan" : "suwan";
                        long fastTs = m.optLong("ts", fallbackWhenMs);
                        if (!mid.isEmpty() && !normS.equals(role) && !isStaleOrAlreadyRead(prefs, mid, fastTs, true)) {
                            String orig = m.optString("original", "").trim();
                            String tr = m.optString("translated", "").trim();
                            String dispBody = (!tr.isEmpty() && !tr.startsWith("⏳")) ? tr : orig;
                            if (dispBody.isEmpty()) {
                                if (m.optBoolean("hasVoice", false)) dispBody = "suwan".equals(role) ? "🎙️ 음성 메시지를 보냈어요" : "🎙️ 发送了一条语音";
                                else if (m.optBoolean("hasVideo", false)) dispBody = "suwan".equals(role) ? "🎬 동영상을 보냈어요" : "🎬 发送了一段视频";
                                else if (m.optBoolean("hasPhoto", false)) dispBody = "suwan".equals(role) ? "📷 사진을 보냈어요" : "📷 发送了一张照片";
                                else if (!m.optString("sticker", "").isEmpty()) dispBody = "suwan".equals(role) ? "😊 이모티콘을 보냈어요" : "😊 发送了一个表情";
                                else dispBody = "suwan".equals(role) ? "새 메시지가 도착했어요" : "发来了一条新消息";
                            }
                            markSeenAcrossAllPipes(prefs, mid, seenPro2Ids, null);
                            String dispTitle = "suwan".equals(role) ? "💜 징찬" : "💜 秀完";
                            dispatchIncomingPush(prefs, role, dispTitle, dispBody, System.currentTimeMillis(), rawMsg, "translator", "messenger", mid, fastTs);
                            if (!MainActivity.isActivelyVisibleOnScreen()) {
                                final String ackRoom191 = (activeRoom != null && !activeRoom.isEmpty()) ? activeRoom : prefs.getString("room", DEFAULT_ROOM);
                                final String ackRole191 = role;
                                final String ackMid191 = mid;
                                NATIVE_CHUNK_HTTP_POOL.execute(() -> {
                                    try {
                                        JSONObject ack191 = new JSONObject();
                                        ack191.put("v", "pro2_signal");
                                        ack191.put("kind", "msg_ack");
                                        ack191.put("ts", System.currentTimeMillis());
                                        ack191.put("sigId", "nbgack_" + ackMid191);
                                        ack191.put("myRole", ackRole191);
                                        ack191.put("msgId", ackMid191);
                                        ack191.put("inChatNow", false);
                                        ack191.put("humanVerified", false);
                                        ack191.put("bgServiceAlive", true);
                                        String cRm = (ackRoom191 != null ? ackRoom191 : DEFAULT_ROOM).replaceAll("[^a-zA-Z0-9_-]", "");
                                        if (cRm.length() > 48) cRm = cRm.substring(0, 48);
                                        try { publishOverActiveMqtt(cRm, ack191.toString()); } catch (Throwable ignoredMq) {}
                                        postSupabaseEventRowStatic(ackRoom191, "signal", ack191, 5500);
                                    } catch (Throwable ignoredAck) {}
                                });
                            }
                        }
                    }
                } else if ("os_push_fast".equals(kind)) {
                    enqueuePendingWebViewPacket(prefs, rawMsg);
                    String pMid = pObj.optString("mid", "");
                    long pTs = pObj.optLong("ts", fallbackWhenMs);
                    String pBody = pObj.optString("body", "").trim();
                    if (!pMid.isEmpty() && !pBody.isEmpty()) {
                        if (!pObj.optBoolean("isGame", false)) {
                            enqueueBannerGuaranteedPacket(prefs, "suwan".equals(role) ? "jingchan" : "suwan", pMid, pTs, pObj.optString("orig", ""), pBody);
                        }
                        if (!isStaleOrAlreadyRead(prefs, pMid, pTs, true)) {
                            markSeenAcrossAllPipes(prefs, pMid, seenPro2Ids, null);
                            String pTitle = pObj.optString("title", "suwan".equals(role) ? "💜 징찬" : "💜 秀完").trim();
                            String pTab = pObj.optBoolean("isGame", false) ? "space" : "translator";
                            dispatchIncomingPush(prefs, role, pTitle, pBody, System.currentTimeMillis(), rawMsg, pTab, "", pMid, pTs);
                        } else if ("suwan".equals(role) && hasHangul(pBody) && !hasAnyCjk(pBody)) {
                            ChanwanCoupleWidgetProvider.upgradeWidgetLastMessageTranslation(this, pBody, pMid);
                            if ((System.currentTimeMillis() - lastFpMs) < 20000L && hasAnyCjk(lastBody)) {
                                String pTitle = pObj.optString("title", "💜 징찬").trim();
                                finalizeAndPostNotif(prefs, role, pTitle, pBody, System.currentTimeMillis(), "translator", "messenger");
                            }
                        }
                    }
                } else if ("ai_trans".equals(kind)) {
                    enqueuePendingWebViewPacket(prefs, rawMsg);
                    String msgSender = pObj.optString("msgSender", "");
                    if (msgSender.isEmpty() || !msgSender.equals(role)) {
                        String tmid = pObj.optString("msgId", "");
                        String ttr = pObj.optString("translated", "").trim();
                        String tgtL = pObj.optString("tgtLang", "");
                        long origMsgTs = pObj.optLong("msgTs", pObj.optLong("ts", fallbackWhenMs));
                        boolean rightDir = !tgtL.isEmpty() && ("suwan".equals(role) ? "ko".equals(tgtL) : "zh".equals(tgtL));
                        if (rightDir && !tmid.isEmpty() && !ttr.isEmpty() && !ttr.startsWith("⏳")) {
                            enqueueBannerGuaranteedPacket(prefs, "suwan".equals(role) ? "jingchan" : "suwan", tmid, origMsgTs, pObj.optString("original", ""), ttr);
                            if (!isStaleOrAlreadyRead(prefs, tmid, origMsgTs, true)) {
                                markSeenAcrossAllPipes(prefs, tmid, seenPro2Ids, null);
                                dispatchIncomingPush(prefs, role, "suwan".equals(role) ? "💜 징찬" : "💜 秀完", ttr, System.currentTimeMillis(), rawMsg, "translator", "messenger", tmid, origMsgTs);
                            } else {
                                ChanwanCoupleWidgetProvider.upgradeWidgetLastMessageTranslation(this, ttr, tmid);
                                if ("suwan".equals(role) && (System.currentTimeMillis() - lastFpMs) < 20000L && !ttr.equals(lastBody) && hasHangul(ttr)) {
                                    finalizeAndPostNotif(prefs, role, "💜 징찬", ttr, System.currentTimeMillis(), "translator", "messenger");
                                }
                            }
                        }
                    }
                } else if ("video_vault_ready".equals(kind)) {
                    // Vault-chunk completion signal ONLY hydrates WebView media; real sends already notify via chat_msg_fast / pushTopic.
                    enqueuePendingWebViewPacket(prefs, rawMsg);
                } else if ("ping_partner_health".equals(kind) && !MainActivity.isActivelyVisibleOnScreen()) {
                    String pSender191 = pObj.optString("myRole", "");
                    if (!pSender191.isEmpty() && !pSender191.equals(role)) {
                        final String pongRoom191 = (activeRoom != null && !activeRoom.isEmpty()) ? activeRoom : prefs.getString("room", DEFAULT_ROOM);
                        final String pongRole191 = role;
                        final String pingId191 = pObj.optString("pingId", "");
                        final long reqTs191 = pObj.optLong("ts", System.currentTimeMillis());
                        NATIVE_CHUNK_HTTP_POOL.execute(() -> {
                            try {
                                long nowP191 = System.currentTimeMillis();
                                JSONObject h191 = new JSONObject();
                                h191.put("ts", nowP191);
                                h191.put("ver", "Royal · v242");
                                h191.put("isApk", true);
                                h191.put("visible", false);
                                h191.put("bgDaemonOnly", true);
                                h191.put("emqxOk", activeMqttOut != null);
                                h191.put("sbOk", true);
                                h191.put("errCnt", 0);
                                JSONObject pong191 = new JSONObject();
                                pong191.put("v", "pro2_signal");
                                pong191.put("kind", "pong_partner_health");
                                pong191.put("ts", nowP191);
                                pong191.put("sigId", "nbgpong_" + nowP191);
                                pong191.put("myRole", pongRole191);
                                pong191.put("pingId", pingId191);
                                pong191.put("reqTs", reqTs191);
                                pong191.put("bgHidden", true);
                                pong191.put("bgDaemonOnly", true);
                                pong191.put("health", h191);
                                String cRm = (pongRoom191 != null ? pongRoom191 : DEFAULT_ROOM).replaceAll("[^a-zA-Z0-9_-]", "");
                                if (cRm.length() > 48) cRm = cRm.substring(0, 48);
                                try { publishOverActiveMqtt(cRm, pong191.toString()); } catch (Throwable ignoredMq) {}
                                postSupabaseEventRowStatic(pongRoom191, "signal", pong191, 5500);
                            } catch (Throwable ignoredPong) {}
                        });
                    }
                } else if ("react".equals(kind) || "edit".equals(kind) || "delete".equals(kind) || ("read".equals(kind) && pObj.optBoolean("humanVerified", false))) {
                    enqueuePendingWebViewPacket(prefs, rawMsg);
                } else if ("partner_event_push".equals(kind)) {
                    enqueuePendingWebViewPacket(prefs, rawMsg);
                    String evId = pObj.optString("evId", "");
                    long pevTs = pObj.optLong("ts", fallbackWhenMs);
                    if (!evId.isEmpty() && !isStaleOrAlreadyRead(prefs, evId, pevTs, true)) {
                        markSeenAcrossAllPipes(prefs, evId, seenPro2Ids, null);
                        String ico = pObj.optString("icon", "💜");
                        String tStr = "suwan".equals(role) ? pObj.optString("titleKo", "새 소식") : pObj.optString("titleZh", "新动态");
                        String bStr = "suwan".equals(role) ? pObj.optString("bodyKo", "") : pObj.optString("bodyZh", "");
                        if (!bStr.isEmpty()) {
                            dispatchIncomingPush(prefs, role, ico + " " + tStr, bStr, System.currentTimeMillis(), rawMsg, pObj.optString("tab", ""), pObj.optString("sub", ""), evId);
                        }
                    }
                }
                return;
            }
            if (!"pro2".equals(ver) && !"cw_recent_msgs_ring_v20".equals(ver)) return;

            if (MainActivity.isActivelyVisibleOnScreen()) {
                if (rawMsg != null && rawMsg.length() <= 65536) {
                    MainActivity.deliverIncomingFromService("", "", rawMsg);
                }
                if (MainActivity.reading159()) {
                    return;
                }
            }

            JSONObject chat = pObj.optJSONObject("chat");
            JSONArray msgs = (chat != null) ? chat.optJSONArray("messages") : pObj.optJSONArray("messages");
            if (msgs == null || msgs.length() == 0) return;

            long nowMs = System.currentTimeMillis();
            boolean pro2Seeded = prefs.getBoolean("pro2_stream_seeded_v71", false);
            if (!pro2Seeded) {
                for (int i = 0; i < msgs.length(); i++) {
                    JSONObject m = msgs.optJSONObject(i);
                    if (m == null) continue;
                    String mid = m.optString("id", "");
                    long mts = m.optLong("ts", 0L);
                    if (!mid.isEmpty() && (mts <= 0L || (nowMs - mts) > 90000L)) {
                        seenPro2Ids.add(mid);
                    }
                }
                prefs.edit().putBoolean("pro2_stream_seeded_v71", true).apply();
                saveSeenIds(prefs, "seen_pro2_msg_ids", seenPro2Ids, null, 0L);
            }

            for (int i = 0; i < msgs.length(); i++) {
                JSONObject m = msgs.optJSONObject(i);
                if (m == null) continue;
                String mid = m.optString("id", "");
                if (mid.isEmpty()) continue;

                String sender = m.optString("sender", "");
                String normSender = (sender.equals("jingchan") || sender.contains("靖灿")) ? "jingchan" : "suwan";
                String myDevCid1 = prefs.getString("device_client_id", "").trim();
                String msgAuthCid1 = m.optString("authorClientId", "").trim();
                if (normSender.equals(role) && !myDevCid1.isEmpty() && !msgAuthCid1.isEmpty() && !msgAuthCid1.equals(myDevCid1)) {
                    normSender = "suwan".equals(role) ? "jingchan" : "suwan";
                    try { m.put("sender", normSender); } catch (Throwable ignoredS) {}
                }
                if (normSender.equals(role)) {
                    seenPro2Ids.add(mid);
                    continue;
                }

                long mts = m.optLong("ts", 0L);
                if (isStaleOrAlreadyRead(prefs, mid, mts)) {
                    markSeenAcrossAllPipes(prefs, mid, seenPro2Ids, null);
                    continue;
                }

                String orig = m.optString("original", "").trim();
                String tr = m.optString("translated", "").trim();
                boolean hasReadyTrans = !tr.isEmpty() && !tr.startsWith("⏳");
                String stateKey = hasReadyTrans ? (mid + ":tr") : mid;
                if (seenPro2Ids.contains(stateKey) || (seenPro2Ids.contains(mid + ":tr"))) continue;

                seenPro2Ids.add(mid);
                if (hasReadyTrans) seenPro2Ids.add(mid + ":tr");
                saveSeenIds(prefs, "seen_pro2_msg_ids", seenPro2Ids, null, 0L);

                String dispBody = hasReadyTrans ? tr : orig;
                if (dispBody.isEmpty()) {
                    if (m.optBoolean("hasVoice", false)) dispBody = "suwan".equals(role) ? "음성 메시지를 보냈어요 🎙️" : "发送了一条语音 🎙️";
                    else if (m.optBoolean("hasVideo", false)) dispBody = "suwan".equals(role) ? "동영상을 보냈어요 🎬" : "发送了一段视频 🎬";
                    else dispBody = "suwan".equals(role) ? "새 메시지가 도착했어요" : "发来了一条新消息";
                }
                enqueueSynthFastMsgPacket(prefs, normSender, mts > 0L ? mts : fallbackWhenMs, m);
                String dispTitle = "suwan".equals(role) ? "💜 징찬" : "💜 秀完";
                dispatchIncomingPush(prefs, role, dispTitle, dispBody, mts > 0L ? mts : fallbackWhenMs, rawMsg, "translator", "messenger", mid);
            }
        } catch (Exception ignored) {}
    }

    private static byte[] encodeMqttUtf8(String s) throws IOException {
        byte[] raw = s.getBytes("UTF-8");
        int len = Math.min(raw.length, 65535);
        byte[] out = new byte[2 + len];
        out[0] = (byte) ((len >> 8) & 0xFF);
        out[1] = (byte) (len & 0xFF);
        System.arraycopy(raw, 0, out, 2, len);
        return out;
    }

    private static byte[] buildMqttPacket(int fixedHeaderByte, byte[] body) {
        int rem = body.length;
        ByteArrayOutputStream bos = new ByteArrayOutputStream(5 + rem);
        bos.write(fixedHeaderByte & 0xFF);
        do {
            int enc = rem % 128;
            rem = rem / 128;
            if (rem > 0) enc = enc | 128;
            bos.write(enc);
        } while (rem > 0);
        bos.write(body, 0, body.length);
        return bos.toByteArray();
    }

    private static void readExactBytes(InputStream in, byte[] buf, int len) throws IOException {
        int off = 0;
        while (off < len) {
            int r = in.read(buf, off, len - off);
            if (r < 0) throw new EOFException("mqtt_stream_eof");
            off += r;
        }
    }

    private static final java.util.concurrent.ExecutorService FAST_MQTT_TX_EXEC =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "CwTurboMqttTx");
                t.setDaemon(true);
                return t;
            });

    public static boolean publishFastSignalFromWebView(Context ctx, final String jsonStr) {
        final ChanwanPushService svc = activeServiceInstance;
        if (svc == null || jsonStr == null || jsonStr.isEmpty() || jsonStr.length() > 220000) return false;
        String room = svc.activeRoom;
        if (room == null || room.trim().isEmpty()) {
            try {
                if (ctx != null) {
                    room = ctx.getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("room", DEFAULT_ROOM);
                }
            } catch (Throwable ignored) {}
        }
        if (room == null || room.trim().isEmpty()) room = DEFAULT_ROOM;
        if (room.startsWith("cwe2e_")) return false;
        String cleanR = room.replaceAll("[^a-zA-Z0-9_-]", "");
        if (cleanR.length() > 48) cleanR = cleanR.substring(0, 48);
        if (cleanR.isEmpty()) cleanR = DEFAULT_ROOM;
        final String finalCleanRoom = cleanR;
        final boolean hadLiveMqtt = (svc.activeMqttOut != null);
        final boolean isFgNow = MainActivity.isActivelyVisibleOnScreen();
        final boolean isFastChatMsg = jsonStr.contains("\"chat_msg_fast\"");
        FAST_MQTT_TX_EXEC.execute(() -> {
            if (!isFgNow) svc.acquireShortDozeWakeLock(3500L);
            boolean mqttSent = false;
            try { mqttSent = svc.publishOverActiveMqtt(finalCleanRoom, jsonStr); } catch (Throwable ignored) {}
            if (!mqttSent && isFastChatMsg) {
                try {
                    svc.postJsonToSupabaseSyncEvents(finalCleanRoom, "signal", new JSONObject(jsonStr));
                } catch (Throwable ignored) {}
            }
            if (isFastChatMsg) wakeBackgroundPollNow();
        });
        return hadLiveMqtt;
    }

    private static final String[] NATIVE_MQTT_BROKERS = new String[]{
            "broker.emqx.io",
            "broker.hivemq.com",
            "mqtt.eclipseprojects.io"
    };
    private volatile int nativeMqttBrokerIdx = 0;
    private volatile int nativeMqttPktId = 10;

    private boolean publishOverActiveMqtt(String cleanRoom, String jsonStr) {
        OutputStream os = activeMqttOut;
        if (os == null || cleanRoom == null || jsonStr == null || jsonStr.isEmpty()) return false;
        try {
            byte[] topicB = encodeMqttUtf8("chanwan/v16/" + cleanRoom + "/sync");
            byte[] payloadB = jsonStr.getBytes("UTF-8");
            if (payloadB.length > 240000) return false;
            int pid = (nativeMqttPktId >= 65000) ? 10 : (nativeMqttPktId + 1);
            nativeMqttPktId = pid;
            byte[] body = new byte[topicB.length + 2 + payloadB.length];
            System.arraycopy(topicB, 0, body, 0, topicB.length);
            body[topicB.length] = (byte) ((pid >> 8) & 0xFF);
            body[topicB.length + 1] = (byte) (pid & 0xFF);
            System.arraycopy(payloadB, 0, body, topicB.length + 2, payloadB.length);
            byte[] pkt = buildMqttPacket(0x32, body);
            synchronized (mqttWriteLock) {
                os.write(pkt);
                os.flush();
            }
            return true;
        } catch (Throwable t) {
            closeActiveMqttSocket();
            return false;
        }
    }

    // Zero-GFW-Lag Direct TLS 8883 MQTT Push & Live-Messenger Pipe: receives Qingdao Huawei Browser frames in ~45ms!
    private void emqxMqttLoop() {
        SharedPreferences initPrefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
        LinkedHashSet<String> seenPro2Ids = loadSeenIds(initPrefs, "seen_pro2_msg_ids");

        while (running) {
            SSLSocket sock = null;
            try {
                if ((System.currentTimeMillis() - sLastNativeOutboxLoopCheckMs106) >= 5500L) {
                    sLastNativeOutboxLoopCheckMs106 = System.currentTimeMillis();
                    flushOutgoingSignalsNativeAsync(getApplicationContext());
                }
                SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                String role = prefs.getString("role", "suwan");
                String room = prefs.getString("room", DEFAULT_ROOM);
                if (room == null || room.trim().isEmpty()) room = DEFAULT_ROOM;
                String cleanRoom = room.replaceAll("[^a-zA-Z0-9_-]", "");
                if (cleanRoom.length() > 48) cleanRoom = cleanRoom.substring(0, 48);
                if (cleanRoom.isEmpty()) cleanRoom = DEFAULT_ROOM;
                String partnerRole = "suwan".equals(role) ? "jingchan" : "suwan";

                String brokerHost = NATIVE_MQTT_BROKERS[Math.abs(nativeMqttBrokerIdx) % NATIVE_MQTT_BROKERS.length];
                SSLSocketFactory sf = (SSLSocketFactory) SSLSocketFactory.getDefault();
                sock = (SSLSocket) sf.createSocket();
                mqttLive242 = SystemClock.elapsedRealtime();
                activeMqttSocket = sock;
                sock.connect(new InetSocketAddress(brokerHost, 8883), 5500);
                sock.setTcpNoDelay(true);
                sock.setKeepAlive(true);
                sock.setSoTimeout(25000);
                sock.startHandshake();

                InputStream in = sock.getInputStream();
                OutputStream out = sock.getOutputStream();


                // 1) Send MQTT 3.1.1 CONNECT (CleanSession=1, KeepAlive=45s)
                String clientId = "cw_apk_" + role + "_" + (System.currentTimeMillis() % 1000000L);
                byte[] cidB = encodeMqttUtf8(clientId);
                byte[] varHdr = new byte[]{0x00, 0x04, 'M', 'Q', 'T', 'T', 0x04, 0x02, 0x00, 0x2D};
                byte[] connBody = new byte[varHdr.length + cidB.length];
                System.arraycopy(varHdr, 0, connBody, 0, varHdr.length);
                System.arraycopy(cidB, 0, connBody, varHdr.length, cidB.length);
                synchronized (mqttWriteLock) {
                    out.write(buildMqttPacket(0x10, connBody));
                    out.flush();
                }

                // 2) Verify CONNACK (0x20, len=2, rc=0)
                int caType = in.read();
                int caLen = in.read();
                if (caType != 0x20 || caLen != 2) {
                    throw new IOException("mqtt_bad_connack");
                }
                byte[] caBuf = new byte[caLen];
                readExactBytes(in, caBuf, caLen);
                if (caBuf[1] != 0) {
                    throw new IOException("mqtt_connack_rc_" + caBuf[1]);
                }

                nativeMqttBrokerIdx = 0; // Pin to primary broker whenever reachable
                // 3) SUBSCRIBE (QoS 1) to live sync topic + partner's retained lastchat & recentmsgs ring
                byte[] tSync = encodeMqttUtf8("chanwan/v16/" + cleanRoom + "/sync");
                byte[] tLast = encodeMqttUtf8("chanwan/v16/" + cleanRoom + "/lastchat_" + partnerRole);
                byte[] tRing = encodeMqttUtf8("chanwan/v16/" + cleanRoom + "/recentmsgs_" + partnerRole);
                byte[] tLastCollision = encodeMqttUtf8("chanwan/v16/" + cleanRoom + "/lastchat_" + role);
                byte[] tRingCollision = encodeMqttUtf8("chanwan/v16/" + cleanRoom + "/recentmsgs_" + role);
                ByteArrayOutputStream subBos = new ByteArrayOutputStream();
                subBos.write(0x00);
                subBos.write(0x01); // Packet ID 1
                subBos.write(tSync);
                subBos.write(0x01); // QoS 1
                subBos.write(tLast);
                subBos.write(0x01); // QoS 1
                subBos.write(tRing);
                subBos.write(0x01); // QoS 1
                subBos.write(tLastCollision);
                subBos.write(0x01); // QoS 1
                subBos.write(tRingCollision);
                subBos.write(0x01); // QoS 1
                synchronized (mqttWriteLock) {
                    out.write(buildMqttPacket(0x82, subBos.toByteArray()));
                    out.flush();
                }

                if(activeMqttSocket!=sock || !running)continue;
                activeMqttOut=out;
                flushOutgoingSignalsNativeAsync(getApplicationContext());
                long lastPingMs = System.currentTimeMillis();
                mqttLive242 = SystemClock.elapsedRealtime();
                prefs.edit().putLong("last_mqtt_sec", lastPingMs / 1000L).apply();

                // 4) Sub-50ms Real-Time Packet Read & Keepalive Loop
                while (running && activeMqttSocket == sock) {
                    int b1;
                    try {
                        b1 = in.read();
                    } catch (SocketTimeoutException ste) {
                        synchronized (mqttWriteLock) {
                            out.write(new byte[]{(byte) 0xC0, 0x00});
                            out.flush();
                        }
                        lastPingMs = System.currentTimeMillis();
                        continue;
                    }
                    if (b1 < 0) break;

                    int mult = 1;
                    int remLen = 0;
                    int eb;
                    do {
                        eb = in.read();
                        if (eb < 0) throw new EOFException("mqtt_rem_eof");
                        remLen += (eb & 127) * mult;
                        mult *= 128;
                        if (mult > 2097152) throw new IOException("mqtt_bad_remlen");
                    } while ((eb & 128) != 0);

                    if (remLen > 1048576) {
                        throw new IOException("mqtt_oversize_" + remLen);
                    }
                    byte[] body = new byte[remLen];
                    if (remLen > 0) {
                        readExactBytes(in, body, remLen);
                    }

                    long nowLoopMs = System.currentTimeMillis();
                    mqttLive242 = SystemClock.elapsedRealtime();
                    prefs.edit().putLong("last_mqtt_sec", nowLoopMs / 1000L).apply();

                    int pktType = (b1 & 0xF0);
                    if (pktType == 0x30 && remLen >= 2) {
                        boolean isRetained = (b1 & 0x01) != 0;
                        int qos = (b1 >> 1) & 0x03;
                        int tLen = ((body[0] & 0xFF) << 8) | (body[1] & 0xFF);
                        int payOff = 2 + tLen + (qos > 0 ? 2 : 0);
                        if (qos == 1 && (2 + tLen + 2) <= remLen) {
                            synchronized (mqttWriteLock) {
                                out.write(new byte[]{0x40, 0x02, body[2 + tLen], body[2 + tLen + 1]});
                                out.flush();
                            }
                        }
                        if (payOff < remLen) {
                            String rawPayload = new String(body, payOff, remLen - payOff, "UTF-8").trim();
                            if (!rawPayload.isEmpty() && rawPayload.charAt(0) == '{') {
                                SharedPreferences curPrefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                                String curRole = curPrefs.getString("role", "suwan");
                                if (isRetained) {
                                    // Always cache retained partner packet locally so OS notification tap has 0ms data!
                                    try {
                                        JSONObject rObj = new JSONObject(rawPayload);
                                        String rRole = resolveEffectivePacketRoleV58(curPrefs, curRole, rObj);
                                        if (!rRole.isEmpty() && rRole.equals(curRole)) {
                                            continue;
                                        }
                                        String rescuedPayload = rObj.toString();
                                        if (!rRole.isEmpty() && !rRole.equals(curRole) && ("chat_msg_fast".equals(rObj.optString("kind", "")) || "cw_recent_msgs_ring_v20".equals(rObj.optString("v", "")))) {
                                            enqueuePendingWebViewPacket(curPrefs, rescuedPayload);
                                        }
                                        if (MainActivity.isActivelyVisibleOnScreen()) {
                                            MainActivity.deliverIncomingFromService("", "", rescuedPayload);
                                            if (!MainActivity.reading159()) {
                                                long rTsIdle = rObj.optLong("ts", 0L);
                                                if (rTsIdle > 0L && Math.abs(nowLoopMs - rTsIdle) <= 90000L) {
                                                    handlePro2SyncStreamPayload(curPrefs, curRole, rescuedPayload, nowLoopMs, seenPro2Ids);
                                                }
                                            }
                                        } else {
                                            long rTs = rObj.optLong("ts", 0L);
                                            if (rTs > 0L && Math.abs(nowLoopMs - rTs) <= 90000L) {
                                                handlePro2SyncStreamPayload(curPrefs, curRole, rescuedPayload, nowLoopMs, seenPro2Ids);
                                            }
                                        }
                                    } catch (Exception ignored) {}
                                } else {
                                    handlePro2SyncStreamPayload(curPrefs, curRole, rawPayload, nowLoopMs, seenPro2Ids);
                                }
                            }
                        }
                    }

                    if ((nowLoopMs - lastPingMs) >= 23000L) {
                        synchronized (mqttWriteLock) {
                            out.write(new byte[]{(byte) 0xC0, 0x00});
                            out.flush();
                        }
                        lastPingMs = nowLoopMs;
                    }
                }
            } catch (Throwable ignored) {
                nativeMqttBrokerIdx = (nativeMqttBrokerIdx + 1) % NATIVE_MQTT_BROKERS.length;
                try { Thread.sleep(1100L); } catch (InterruptedException ie) { break; }
            } finally {
                if (activeMqttSocket == sock) {
                    activeMqttSocket = null;
                    activeMqttOut = null;
                }
                if (sock != null) {
                    try { sock.close(); } catch (Throwable ignored) {}
                }
            }
        }
    }

    private void streamLoop() {
        SharedPreferences initPrefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
        LinkedHashSet<String> seenIds = loadSeenIds(initPrefs, "seen_ids");
        LinkedHashSet<String> seenPro2Ids = loadSeenIds(initPrefs, "seen_pro2_msg_ids");

        while (running) {
            HttpURLConnection conn = null;
            try {
                SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                String role = prefs.getString("role", "suwan");
                String room = prefs.getString("room", DEFAULT_ROOM);
                if (room == null || room.trim().isEmpty()) room = DEFAULT_ROOM;
                activeRole = role;
                activeRoom = room;

                String request156 = prefs.getString("req156","");
                String lastId = prefs.getString("last_id", "");
                long lastStreamSec = prefs.getLong("last_stream_sec", 0L);
                long nowConnSec = System.currentTimeMillis() / 1000L;

                String streamScope242 = role+"|"+room;
                if (!streamScope242.equals(prefs.getString("ntfy_scope242",streamScope242))) {
                    lastId = "";
                    lastStreamSec = 0L;
                    prefs.edit().remove("last_id").remove("last_stream_sec").apply();
                }
                prefs.edit().putString("ntfy_scope242",streamScope242).apply();
                String sinceParam = replayParam242(lastId,lastStreamSec,nowConnSec);

                String cleanRoom = room.replaceAll("[^a-zA-Z0-9_-]", "");
                if (cleanRoom.length() > 48) cleanRoom = cleanRoom.substring(0, 48);
                if (cleanRoom.isEmpty()) cleanRoom = DEFAULT_ROOM;

                String pushTopic = room + "-" + role;
                String syncTopic = "chanwan_pro2_" + cleanRoom;
                String combinedTopics = pushTopic + "," + syncTopic;
                URL url = new URL("https://ntfy.sh/" + combinedTopics + "/json" + sinceParam);
                conn = (HttpURLConnection) url.openConnection();
                streamLive242 = SystemClock.elapsedRealtime();
                activeConn = conn;
                conn.setReadTimeout(75000);
                conn.setConnectTimeout(12000);
                conn.connect();
                int code = conn.getResponseCode();
                if (code == 429) {
                    try { conn.disconnect(); } catch (Exception ignored) {}
                    activeConn = null;
                    try { Thread.sleep(28000L); } catch (InterruptedException ie) { break; }
                    continue;
                }

                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                String line;
                while (running && (line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) continue;
                    if (!role.equals(prefs.getString("role","suwan")) || !room.equals(prefs.getString("room",DEFAULT_ROOM))) break;
                    streamLive242 = SystemClock.elapsedRealtime();
                    long recvSec = System.currentTimeMillis() / 1000L;
                    JSONObject obj = new JSONObject(line);
                    String ev = obj.optString("event", "");
                    String id = obj.optString("id", "");

                    if ("open".equals(ev) && !request156.isEmpty() && request156.equals(prefs.getString("req156",""))
                        && role.equals(prefs.getString("role156","")) && room.equals(prefs.getString("room156",""))) {
                        prefs.edit().putString("open156",request156).apply();
                    }
                    if ("open".equals(ev) || "keepalive".equals(ev)) {
                        prefs.edit().putLong("last_stream_sec", recvSec).apply();
                        continue;
                    }
                    if (!"message".equals(ev)) continue;

                    if (!id.isEmpty()) {
                        if (seenIds.contains(id)) {
                            prefs.edit().putLong("last_stream_sec", recvSec).apply();
                            continue;
                        }
                        seenIds.add(id);
                        saveSeenIds(prefs, "seen_ids", seenIds, id, recvSec);
                    }

                    long msgSec = obj.optLong("time", 0L);
                    boolean replay155 = msgSec > 0L && recvSec - msgSec > 120L;
                    if (replay155 && (recvSec - msgSec >= 43200L ||
                            msgSec * 1000L <= prefs.getLong("my_read_upto_ts", 0L))) continue;

                    String msgTopic = obj.optString("topic", "");
                    String rawMessage = obj.optString("message", "").trim();
                    long whenMs = (msgSec > 0L) ? (msgSec * 1000L) : System.currentTimeMillis();

                    if (syncTopic.equals(msgTopic)) {
                        if (replay155) {
                            // Only replay identifiable chat alerts, never old commands or status events.
                            JSONObject missed233;
                            try { missed233 = new JSONObject(rawMessage); } catch (Exception invalid233) { continue; }
                            String kind233 = missed233.optString("kind", "");
                            if (!"chat_msg_fast".equals(kind233) && !"os_push_fast".equals(kind233)) continue;
                            JSONObject inner233 = missed233.optJSONObject("msg");
                            String id233 = inner233 == null ? missed233.optString("mid", "") : inner233.optString("id", "");
                            if (id233.isEmpty() || isStaleOrAlreadyRead(prefs, id233, whenMs, true)) continue;
                        }
                        handlePro2SyncStreamPayload(prefs, role, rawMessage, whenMs, seenPro2Ids);
                        continue;
                    }

                    if (replay155 && !pushTopic.equals(msgTopic)) continue;
                    String title = obj.optString("title", "💜 灿完时光").trim();
                    if ("suwan".equals(role) && (title.contains("수완") || title.contains("秀完")) && !title.contains("징찬") && !title.contains("靖灿")) {
                        continue;
                    }
                    if ("jingchan".equals(role) && (title.contains("징찬") || title.contains("靖灿")) && !title.contains("수완") && !title.contains("秀完")) {
                        continue;
                    }
                    String pushMid = "";
                    org.json.JSONArray tagsArr = obj.optJSONArray("tags");
                    if (tagsArr != null) {
                        for (int ti = 0; ti < tagsArr.length(); ti++) {
                            String tg = tagsArr.optString(ti, "");
                            if (tg.startsWith("mid_") && tg.length() > 4) {
                                pushMid = tg.substring(4);
                                break;
                            }
                        }
                    }
                    if (replay155 && (pushMid.isEmpty() || pushMid.startsWith("pev_"))) continue;
                    if (!pushMid.isEmpty()) {
                        if (isStaleOrAlreadyRead(prefs, pushMid, whenMs, true)) {
                            continue;
                        }
                        markSeenAcrossAllPipes(prefs, pushMid, seenPro2Ids, null);
                    }
                    wakeBackgroundPollNow();
                    String body = rawMessage.isEmpty() ? "새 메시지가 도착했어요" : rawMessage;
                    boolean isPevEvent = !pushMid.isEmpty() && pushMid.startsWith("pev_");
                    boolean isNonChatNtfy = isPevEvent || title.contains("하트비트") || title.contains("心跳") || title.contains("공부") || title.contains("学习") || title.contains("커플기록") || title.contains("情侣记录") || title.contains("일정") || title.contains("纪念日") || title.contains("홈 케어") || title.contains("暖心互动") || title.contains("커플게임") || title.contains("情侣游戏") || title.contains("커플공간") || title.contains("情侣空间") || title.contains("음성우체통") || title.contains("语音信箱") || title.contains("커플앨범") || title.contains("情侣相册") || title.contains("기분") || title.contains("心情") || title.contains("상태") || title.contains("状态");
                    String ntfyBannerJson173 = null;
                    if (!isNonChatNtfy && !rawMessage.isEmpty()) {
                        String effMid173 = !pushMid.isEmpty() ? pushMid : ("msg_ntfy_" + whenMs);
                        String partnerRole173 = "suwan".equals(role) ? "jingchan" : "suwan";
                        enqueueBannerGuaranteedPacket(prefs, partnerRole173, effMid173, whenMs, "", body);
                        try {
                            JSONObject g173 = new JSONObject();
                            g173.put("v", "pro2_signal");
                            g173.put("kind", "banner_guaranteed_msg");
                            g173.put("myRole", partnerRole173);
                            g173.put("mid", effMid173);
                            g173.put("ts", whenMs > 0L ? whenMs : System.currentTimeMillis());
                            g173.put("body", body.trim());
                            ntfyBannerJson173 = g173.toString();
                        } catch (Exception ignoredG) {}
                    }
                    String ntfyTab = (title.contains("커플기록") || title.contains("情侣记录") || title.contains("커플공간") || title.contains("情侣空间") || title.contains("커플앨범") || title.contains("情侣相册") || title.contains("음성우체통") || title.contains("语音信箱") || title.contains("커플게임") || title.contains("情侣游戏") || title.contains("일정") || title.contains("纪念日")) ? "diary"
                            : ((title.contains("공부") || title.contains("学习")) ? "learn"
                            : ((title.contains("하트비트") || title.contains("心跳") || title.contains("홈 케어") || title.contains("暖心互动") || title.contains("기분") || title.contains("心情") || title.contains("상태") || title.contains("状态")) ? "home" : ""));
                    dispatchIncomingPush(prefs, role, title, body, whenMs, ntfyBannerJson173, isNonChatNtfy ? ntfyTab : "translator", isNonChatNtfy ? "" : "messenger", !pushMid.isEmpty() ? pushMid : id);
                }
            } catch (Exception ignored) {
                try { Thread.sleep(3000); } catch (InterruptedException ie) { break; }
            } finally {
                activeConn = null;
                if (conn != null) {
                    try { conn.disconnect(); } catch (Exception ignored) {}
                }
            }
        }
    }

    // Primary-Grade Mainland-China & Rate-Limit Proof Poll: checks Supabase Seoul couple_sync_state every 7s in background!
    private static final java.util.LinkedHashMap<String,Long> sent162=new java.util.LinkedHashMap<>();
    private static synchronized boolean due162(String key,long now){
        Long last=sent162.get(key);
        if(last!=null && now>=last && now-last<15000L)return false;
        sent162.remove(key);
        if(sent162.size()>=1024)sent162.remove(sent162.keySet().iterator().next());
        sent162.put(key,now);
        return true;
    }
    private static volatile long retryDb162;
    private static boolean paused162(){
        return android.os.SystemClock.elapsedRealtime()<retryDb162;
    }
    private static boolean limited162(int code){
        if(code!=402)return false;
        retryDb162=android.os.SystemClock.elapsedRealtime()+60000L;
        return true;
    }
    private static int eventIndex162(int count,int step,long cursor){
        return cursor>0 ? step : count-1-step;
    }
    // A screen cycle arms one metadata-only cross-check. The event worker owns HTTP.
    private boolean pollPendingForWake243() {
        synchronized (sbSleepLock) { return pollPending242; }
    }
    private static final class Wake243 {
        private long offAt, due, expires, since, lastArm;
        private int tries;
        synchronized void screenOff(long wall) {
            if (offAt == 0L) offAt = wall;
        }
        synchronized void wake(long wall, long tick) {
            long off = offAt;
            offAt = 0L;
            if (off <= 0 || wall-off < 8000L) return;
            if (lastArm > 0 && tick-lastArm < 15000L) return;
            since = Math.max(wall-43200000L, off-30000L);
            due = lastArm = tick;
            expires = tick+120000L;
            tries = 2;
        }
        synchronized long take(long tick) {
            if (tries <= 0 || tick < due || tick > expires) return 0L;
            tries--;
            due = tick+5000L;
            return since;
        }
        synchronized void done(long start) {
            if (start == since) tries = 0;
        }
    }
    private final Wake243 wake243 = new Wake243();

    private static boolean eligible243(long now,long since,long read,long ts,String id,
                                       String role,String sender,String ownDevice,String device) {
        if (!("suwan".equals(role) ? "jingchan".equals(sender) :
                "jingchan".equals(role) && "suwan".equals(sender))) return false;
        if (!ownDevice.isEmpty() && ownDevice.equals(device)) return false;
        if (id.isEmpty() || id.length()>160 || id.indexOf(',')>=0) return false;
        long t = extractTrueIdEpochMs176(id);
        if (t==0L) t=ts;
        return t>=since && allowFirstChat233(now,t,read);
    }

    // No message body, media, ciphertext or changes to the normal delivery cursor.
    private void checkWake243(SharedPreferences prefs,String role,String room,String base) {
        if (!running || paused162() || MainActivity.reading159() ||
                !room.matches("cwe2e_[0-9a-f]{24}") || !scopeStillCurrent242(prefs,role,room,base)) return;
        long since = wake243.take(SystemClock.elapsedRealtime());
        if (since<=0L) return;
        HttpURLConnection c=null;
        try {
            String peer="suwan".equals(role) ? "jingchan" : "suwan";
            String q=base+"/rest/v1/couple_sync_events?room_id=eq."+URLEncoder.encode(room,"UTF-8")
                +"&payload-%3E%3E__e2ee=eq.1&payload-%3E%3Enotify=eq.true"
                +"&payload-%3E%3Ekind=in.(chat_msg_fast,os_push_fast)&payload-%3E%3EmyRole=eq."+peer
                +"&select=mid:payload-%3E%3Emid,ts:payload-%3E%3Ets,myRole:payload-%3E%3EmyRole,clientId:payload-%3E%3EclientId"
                +"&order=id.desc&limit=24";
            c=(HttpURLConnection)new URL(q).openConnection();
            c.setUseCaches(false);
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(2000);
            c.setReadTimeout(2500);
            c.setRequestProperty("apikey",SUPABASE_KEY);
            c.setRequestProperty("Authorization","Bearer "+SUPABASE_KEY);
            int status=c.getResponseCode();
            if (limited162(status) || (status>=400 && status<500)) {wake243.done(since);return;}
            if (status!=200) return;
            StringBuilder body=new StringBuilder();
            try (InputStreamReader reader=new InputStreamReader(c.getInputStream(),"UTF-8")) {
                char[] buf=new char[2048];
                int n;
                while ((n=reader.read(buf))!=-1) {
                    if (body.length()+n>65536) {wake243.done(since);return;}
                    body.append(buf,0,n);
                }
            }
            JSONArray rows=new JSONArray(body.toString());
            for(int i=rows.length()-1;i>=0;i--) {
                if (!running || MainActivity.reading159() || !scopeStillCurrent242(prefs,role,room,base)) return;
                JSONObject row=rows.optJSONObject(i);
                if (row==null || row.isNull("mid")) continue;
                String id=row.optString("mid","").trim();
                long ts=row.optLong("ts",0L);
                if(!eligible243(System.currentTimeMillis(),since,prefs.getLong("my_read_upto_ts",0L),ts,id,
                    role,row.optString("myRole",""),prefs.getString("device_client_id",""),row.optString("clientId",""))) continue;
                if (isStaleOrAlreadyRead(prefs,id,ts,true) || isStaleOrAlreadyRead(prefs,"e2ee_"+id,ts,true)) continue;
                // Only the existing notification deduplicator records this ID. Do not mark the chat seen.
                boolean ko="suwan".equals(role);
                finalizeAndPostNotif(prefs,role,ko?"💜 징찬":"💜 秀完",
                    ko?"🔒 암호화된 새 메시지가 도착했어요 💌":"🔒 收到一条加密新消息 💌",
                    ts,"translator","messenger",id);
            }
            wake243.done(since);
        } catch (Exception ignored) {
            // One retry on the regular worker after network recovery.
        } finally {if (c!=null) try {c.disconnect();} catch (Exception ignored) {}}
    }

    private void supabaseFallbackLoop() {
        SharedPreferences initPrefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
        LinkedHashSet<String> seenMsgIds = loadSeenIds(initPrefs, "seen_sb_msg_ids");
        boolean baselineSeeded = initPrefs.getBoolean("sb_baseline_seeded", false);
        long lastCheckedUpdatedAt = initPrefs.getLong("sb_last_updated_at", 0L);
        int lastHeartCount = initPrefs.getInt("sb_last_heart_cnt", -1);
        int sbTick = 0;
        boolean useTimestampFilter233 = true;
        String scope233 = initPrefs.getString("sb_scope233", "");
        int burst242=0;

        while (running) {
            HttpURLConnection conn = null;
            try {
                boolean fgNow = MainActivity.isActivelyVisibleOnScreen();
                waitForPoll242(burst242>0 ? 0L : (fgNow ? 4500L : 1800L));
                int previousBurst242=burst242;
                burst242=0;
                if (!running) break;
                fgNow = MainActivity.isActivelyVisibleOnScreen();

                SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                String role = prefs.getString("role", "suwan");
                String room = prefs.getString("room", DEFAULT_ROOM);
                if (room == null || room.trim().isEmpty()) room = DEFAULT_ROOM;

                // Self-Heal Watchdog for BOTH Native MQTT (55s) and Ntfy Stream (65s) + 24/7 Qingdao Render Keep-Warm (510s)!
                long nowSecCheck = System.currentTimeMillis() / 1000L;
                if ((nowSecCheck - lastRenderKeepWarmSec) >= 510L) {
                    lastRenderKeepWarmSec = nowSecCheck;
                    final long kwSec = nowSecCheck;
                    new Thread(() -> {
                        HttpURLConnection kwConn = null;
                        try {
                            kwConn = (HttpURLConnection) new URL(RENDER_KEEPWARM_URL + "?_kw=" + kwSec).openConnection();
                            kwConn.setRequestMethod("HEAD");
                            kwConn.setConnectTimeout(6000);
                            kwConn.setReadTimeout(6000);
                            kwConn.setUseCaches(false);
                            kwConn.getResponseCode();
                        } catch (Throwable ignoredKw) {
                        } finally {
                            if (kwConn != null) {
                                try { kwConn.disconnect(); } catch (Throwable ignoredD) {}
                            }
                        }
                    }, "ChanwanRenderKeepWarm").start();
                }
                // Keep connection-attempt times separate from confirmed receipt timestamps.
                long nowElapsed242=SystemClock.elapsedRealtime();
                if (mqttWorker == null || !mqttWorker.isAlive()) {
                    mqttWorker = new Thread(this::emqxMqttLoop, "ChanwanEmqxPush");
                    mqttWorker.start();
                } else if (stale242(mqttLive242,nowElapsed242,55000L)) {
                    mqttLive242=0L;
                    closeActiveMqttSocket();
                }
                if (worker==null || !worker.isAlive()) {
                    worker=new Thread(this::streamLoop,"ChanwanNtfyStream");
                    worker.start();
                } else if (stale242(streamLive242,nowElapsed242,65000L)) {
                    streamLive242=0L;
                    HttpURLConnection staleC=activeConn;
                    if (staleC!=null) new Thread(()->{
                        try { staleC.disconnect(); } catch (Exception ignored) {}
                    },"ChanwanCloseStale").start();
                }

                if(paused162())continue;
                // Fast Path A: Ultra-light `<1KB` `couple_sync_events` (`&kind=neq.media` prevents multi-MB photo/voice rows from clogging background poll!)
                HttpURLConnection evConn = null;
                try {
                    MainActivity.applySavedSbPrefs173(prefs);
                    String url242=SUPABASE_URL;
                    String nextScope233 = url242 + "|" + room + "|" + role;
                    if (!scope233.isEmpty() && !nextScope233.equals(scope233)) {
                        lastCheckedUpdatedAt = 0L;
                        baselineSeeded = false;
                        lastHeartCount = -1;
                        sbTick = 0;
                        useTimestampFilter233 = true;
                        prefs.edit().putLong("sb_bg_last_ev_id",0L).putBoolean("sb_baseline_seeded",false)
                            .putLong("sb_last_updated_at",0L).putInt("sb_last_heart_cnt",-1).apply();
                    }
                    if (!nextScope233.equals(scope233)) {
                        scope233 = nextScope233;
                        prefs.edit().putString("sb_scope233",scope233).apply();
                    }
                    if (!SUPABASE_URL.equals(prefs.getString("sb_proj_url_v173", ""))) {
                        prefs.edit()
                                .putString("sb_proj_url_v173", SUPABASE_URL)
                                .putLong("sb_bg_last_ev_id", 0L)
                                .putBoolean("sb_no_kind_col", false)
                                .apply();
                    }
                    long lastEvId = prefs.getLong("sb_bg_last_ev_id", 0L);
                    if (!prefs.getBoolean("v58_rewound_ev_cursor", false)) {
                        long rewound = (lastEvId > 80L) ? (lastEvId - 80L) : 0L;
                        prefs.edit().putBoolean("v58_rewound_ev_cursor", true).putLong("sb_bg_last_ev_id", rewound).apply();
                        lastEvId = rewound;
                    }
                    boolean noKindCol = prefs.getBoolean("sb_no_kind_col", false);
                    String tailParams = (lastEvId > 0L ? ("&id=gt." + lastEvId + "&order=id.asc&limit=60") : "&order=id.desc&limit=60") + "&select=id,payload";
                    String fallbackFilter233 = "&or=(payload-%3E%3Ev.eq.pro2_signal,payload-%3E%3Enotify.eq.true)";
                    String kindOrJsonFilter = noKindCol ? fallbackFilter233 : "&kind=neq.media";
                    String evUrl = SUPABASE_URL + "/rest/v1/couple_sync_events?room_id=eq."
                            + URLEncoder.encode(room, "UTF-8")
                            + kindOrJsonFilter
                            + tailParams;
                    evConn = (HttpURLConnection) new URL(evUrl).openConnection();
                    evConn.setConnectTimeout(4500);
                    evConn.setReadTimeout(7500);
                    evConn.setRequestProperty("apikey", SUPABASE_KEY);
                    evConn.setRequestProperty("Authorization", "Bearer " + SUPABASE_KEY);
                    evConn.setRequestProperty("Accept", "application/json");
                    evConn.setRequestProperty("Connection", "keep-alive");
                    int evCode = evConn.getResponseCode();
                    if (evCode == 400 && !noKindCol) {
                        prefs.edit().putBoolean("sb_no_kind_col", true).apply();
                        try { evConn.disconnect(); } catch (Exception ignored) {}
                        String fbUrl = SUPABASE_URL + "/rest/v1/couple_sync_events?room_id=eq."
                                + URLEncoder.encode(room, "UTF-8") + fallbackFilter233 + tailParams;
                        evConn = (HttpURLConnection) new URL(fbUrl).openConnection();
                        evConn.setConnectTimeout(4500);
                        evConn.setReadTimeout(7500);
                        evConn.setRequestProperty("apikey", SUPABASE_KEY);
                        evConn.setRequestProperty("Authorization", "Bearer " + SUPABASE_KEY);
                        evConn.setRequestProperty("Accept", "application/json");
                        evCode = evConn.getResponseCode();
                    }
                    if(limited162(evCode))continue;
                    if (evCode == 200) {
                        BufferedReader ebr = new BufferedReader(new InputStreamReader(evConn.getInputStream(), "UTF-8"));
                        StringBuilder esb = new StringBuilder();
                        String eln;
                        while ((eln = ebr.readLine()) != null) esb.append(eln);
                        if(!running || !scopeStillCurrent242(prefs,role,room,url242)) continue;
                        JSONArray earr = new JSONArray(esb.toString());
                        long maxEvId = lastEvId;
                        for (int step162=0;step162<earr.length();step162++) {
                            if (!running || !scopeStillCurrent242(prefs,role,room,url242)) break;
                            int ei=eventIndex162(earr.length(),step162,lastEvId);
                            JSONObject erow = earr.optJSONObject(ei);
                            if (erow == null) continue;
                            long eid = erow.optLong("id", 0L);
                            if (eid > maxEvId) maxEvId = eid;
                            JSONObject ep = erow.optJSONObject("payload");
                            if (ep == null) continue;
                            if (lastEvId <= 0L) {
                                String firstKind233 = ep.optString("kind", "");
                                if (!"chat_msg_fast".equals(firstKind233) && !"os_push_fast".equals(firstKind233)) continue;
                                JSONObject initM = ep.optJSONObject("msg");
                                long initTs = initM != null ? initM.optLong("ts", 0L) : ep.optLong("ts", 0L);
                                if (!allowFirstChat233(System.currentTimeMillis(), initTs, prefs.getLong("my_read_upto_ts", 0L))) continue;
                            }
                            String eRole = resolveEffectivePacketRoleV58(prefs, role, ep);
                            if (!eRole.isEmpty() && eRole.equals(role)) continue;
                            String rescuedEpStr = ep.toString();
                            if (fgNow) {
                                String fgKind = ep.optString("kind", "");
                                if ("chat_msg_fast".equals(fgKind) || "os_push_fast".equals(fgKind) || "ai_trans".equals(fgKind)
                                        || "video_vault_ready".equals(fgKind) || "partner_event_push".equals(fgKind)
                                        || "react".equals(fgKind) || "edit".equals(fgKind) || "delete".equals(fgKind)
                                        || ("read".equals(fgKind) && ep.optBoolean("humanVerified", false))) {
                                    enqueuePendingWebViewPacket(prefs, rescuedEpStr);
                                }
                                MainActivity.deliverIncomingFromService("", "", rescuedEpStr);
                                if (MainActivity.reading159()) {
                                    continue;
                                }
                            }
                            if (ep.optInt("__e2ee", 0) == 1 || ep.optBoolean("__cw_e2ee", false)) {
                                String outerMid = ep.optString("mid", "").trim();
                                String outerKind = ep.optString("kind", "").trim();
                                long e2eeTs = ep.optLong("ts", 0L);
                                boolean shouldNotify = ep.optBoolean("notify", false) && e2eeTs > 1000L;
                                if (shouldNotify && "chat_msg_fast".equals(outerKind)) {
                                    enqueuePendingWebViewPacket(prefs, rescuedEpStr);
                                }
                                String e2eeDedupKey = "e2ee_" + (!outerMid.isEmpty() ? outerMid : String.valueOf(e2eeTs));
                                if (!MainActivity.reading159() && shouldNotify
                                        && (outerMid.isEmpty() || !isStaleOrAlreadyRead(prefs, outerMid, e2eeTs, true))
                                        && !seenMsgIds.contains(e2eeDedupKey)
                                        && !isStaleOrAlreadyRead(prefs, e2eeDedupKey, e2eeTs, true)) {
                                    markSeenAcrossAllPipes(prefs, e2eeDedupKey, null, seenMsgIds);
                                    if (!outerMid.isEmpty()) {
                                        markSeenAcrossAllPipes(prefs, outerMid, null, seenMsgIds);
                                    }
                                    acquireShortDozeWakeLock(4500L);
                                    String eTitle = "suwan".equals(role) ? "💜 징찬" : "💜 秀完";
                                    String eBody = "suwan".equals(role) ? "🔒 암호화된 새 메시지가 도착했어요 💌" : "🔒 收到一条加密新消息 💌";
                                    String evKey = !outerMid.isEmpty() ? outerMid : e2eeDedupKey;
                                    finalizeAndPostNotif(prefs, role, eTitle, eBody, e2eeTs > 1000L ? e2eeTs : System.currentTimeMillis(), "translator", "messenger", evKey);
                                }
                                continue;
                            }
                            String evVer = ep.optString("v", "");
                            if ("pro2_signal".equals(evVer)) {
                                String rawEpStr = rescuedEpStr;
                                String ek = ep.optString("kind", "");
                                if ("remote_force_update".equals(ek)) {
                                    enqueuePendingWebViewPacket(prefs, rawEpStr);
                                    MainActivity.prestageSeoulOtaInBackground(getApplicationContext());
                                }
                                if ("chat_msg_fast".equals(ek)) {
                                    enqueuePendingWebViewPacket(prefs, rawEpStr);
                                    JSONObject em = ep.optJSONObject("msg");
                                    if (em != null) {
                                        String emSender = em.optString("sender", "");
                                        String normEmS = (emSender.equals("jingchan") || emSender.contains("靖灿")) ? "jingchan" : "suwan";
                                        if (normEmS.equals(role)) continue;
                                        String emid = em.optString("id", "");
                                        long emTs = em.optLong("ts", System.currentTimeMillis());
                                        if (!emid.isEmpty() && !isStaleOrAlreadyRead(prefs, emid, emTs, true)) {
                                            String otr = em.optString("translated", "").trim();
                                            String oorig = em.optString("original", "").trim();
                                            boolean readyTr = !otr.isEmpty() && !otr.startsWith("⏳");
                                            String chosenBody = readyTr ? otr : oorig;
                                            if (chosenBody.isEmpty()) {
                                                if (em.optBoolean("hasVoice", false)) chosenBody = "suwan".equals(role) ? "🎙️ 음성 메시지를 보냈어요" : "🎙️ 发送了一条语音";
                                                else if (em.optBoolean("hasVideo", false)) chosenBody = "suwan".equals(role) ? "🎬 동영상을 보냈어요" : "🎬 发送了一段视频";
                                                else if (em.optBoolean("hasPhoto", false)) chosenBody = "suwan".equals(role) ? "📷 사진을 보냈어요" : "📷 发送了一张照片";
                                                else if (!em.optString("sticker", "").isEmpty()) chosenBody = "suwan".equals(role) ? "😊 이모티콘을 보냈어요" : "😊 发送了一个表情";
                                                else chosenBody = "suwan".equals(role) ? "새 메시지가 도착했어요" : "发来了一条新消息";
                                            }
                                            markSeenAcrossAllPipes(prefs, emid, null, seenMsgIds);
                                            dispatchIncomingPush(prefs, role, "suwan".equals(role) ? "💜 징찬" : "💜 秀完", chosenBody, System.currentTimeMillis(), rawEpStr, "translator", "messenger", emid, emTs);
                                        }
                                    }
                                } else if ("os_push_fast".equals(ek)) {
                                    enqueuePendingWebViewPacket(prefs, rawEpStr);
                                    String pMid = ep.optString("mid", "evp_" + eid);
                                    long pTs = ep.optLong("ts", System.currentTimeMillis());
                                    String sbPBody = ep.optString("body", "").trim();
                                    if (!ep.optBoolean("isGame", false) && !sbPBody.isEmpty()) {
                                        enqueueBannerGuaranteedPacket(prefs, "suwan".equals(role) ? "jingchan" : "suwan", pMid, pTs, ep.optString("orig", ""), sbPBody);
                                    }
                                    if (!isStaleOrAlreadyRead(prefs, pMid, pTs, true)) {
                                        String pBody = sbPBody;
                                        if (!pBody.isEmpty()) {
                                            markSeenAcrossAllPipes(prefs, pMid, null, seenMsgIds);
                                            String pTitle = ep.optString("title", "suwan".equals(role) ? "💜 징찬" : "💜 秀完").trim();
                                            String pTab = ep.optBoolean("isGame", false) ? "space" : "translator";
                                            dispatchIncomingPush(prefs, role, pTitle, pBody, System.currentTimeMillis(), rawEpStr, pTab, "", pMid, pTs);
                                        }
                                    }
                                } else if ("ai_trans".equals(ek)) {
                                    enqueuePendingWebViewPacket(prefs, rawEpStr);
                                    String msgSender = ep.optString("msgSender", "");
                                    if (!msgSender.isEmpty() && msgSender.equals(role)) continue;
                                    String tmid = ep.optString("msgId", "");
                                    String ttr = ep.optString("translated", "").trim();
                                    String tgtL = ep.optString("tgtLang", "");
                                    long origMsgTs = ep.optLong("msgTs", ep.optLong("ts", 0L));
                                    boolean rightDir = !tgtL.isEmpty() && ("suwan".equals(role) ? "ko".equals(tgtL) : "zh".equals(tgtL));
                                    if (rightDir && !tmid.isEmpty() && !ttr.isEmpty() && !ttr.startsWith("⏳")) {
                                        enqueueBannerGuaranteedPacket(prefs, "suwan".equals(role) ? "jingchan" : "suwan", tmid, origMsgTs, ep.optString("original", ""), ttr);
                                        if (!isStaleOrAlreadyRead(prefs, tmid, origMsgTs, true)) {
                                            markSeenAcrossAllPipes(prefs, tmid, null, seenMsgIds);
                                            dispatchIncomingPush(prefs, role, "suwan".equals(role) ? "💜 징찬" : "💜 秀完", ttr, System.currentTimeMillis(), rawEpStr, "translator", "messenger", tmid, origMsgTs);
                                        } else {
                                            ChanwanCoupleWidgetProvider.upgradeWidgetLastMessageTranslation(this, ttr, tmid);
                                            if ("suwan".equals(role) && (System.currentTimeMillis() - lastFpMs) < 20000L && !ttr.equals(lastBody) && hasHangul(ttr)) {
                                                finalizeAndPostNotif(prefs, role, "💜 징찬", ttr, System.currentTimeMillis(), "translator", "messenger");
                                            }
                                        }
                                    }
                                } else if ("partner_event_push".equals(ek)) {
                                    enqueuePendingWebViewPacket(prefs, rawEpStr);
                                    String pevId = ep.optString("evId", "ev_" + eid);
                                    long pevTs = ep.optLong("ts", 0L);
                                    if (!isStaleOrAlreadyRead(prefs, pevId, pevTs, true)) {
                                        markSeenAcrossAllPipes(prefs, pevId, null, seenMsgIds);
                                        String ico = ep.optString("icon", "💜");
                                        String tStr = "suwan".equals(role) ? ep.optString("titleKo", "새 소식") : ep.optString("titleZh", "新动态");
                                        String bStr = "suwan".equals(role) ? ep.optString("bodyKo", "") : ep.optString("bodyZh", "");
                                        if (!bStr.isEmpty()) {
                                            dispatchIncomingPush(prefs, role, ico + " " + tStr, bStr, System.currentTimeMillis(), rawEpStr, ep.optString("tab", ""), ep.optString("sub", ""), pevId);
                                        }
                                    }
                                } else if ("video_vault_ready".equals(ek)) {
                                    enqueuePendingWebViewPacket(prefs, rawEpStr);
                                } else if ("react".equals(ek) || "edit".equals(ek) || "delete".equals(ek) || ("read".equals(ek) && ep.optBoolean("humanVerified", false))) {
                                    enqueuePendingWebViewPacket(prefs, rawEpStr);
                                    try { ChanwanCoupleWidgetProvider.onBackgroundSignalFromPartner(this, ep); } catch (Throwable ignoredW) {}
                                } else if ("presence".equals(ek) || "typing".equals(ek)) {
                                    try { ChanwanCoupleWidgetProvider.onBackgroundSignalFromPartner(this, ep); } catch (Throwable ignoredW) {}
                                }
                            }
                        }
                        if(!running || !scopeStillCurrent242(prefs,role,room,url242)) continue;
                        if (maxEvId > lastEvId) {
                            prefs.edit().putLong("sb_bg_last_ev_id", maxEvId).apply();
                            if(more242(lastEvId,maxEvId,earr.length(),previousBurst242)) burst242=previousBurst242+1;
                        }
                    }
                } catch (Exception ignored) {
                } finally {
                    if (evConn != null) { try { evConn.disconnect(); } catch (Exception ignored) {} }
                }

                if (burst242==0 && !pollPendingForWake243()) checkWake243(prefs,role,room,SUPABASE_URL);
                if (fgNow || burst242>0) continue;
                sbTick++;
                if (!fetchSnapshot233(room, baselineSeeded, sbTick)) continue;
                boolean filtered233 = useTimestampFilter233 && lastCheckedUpdatedAt > 0L && baselineSeeded;

                String qUrl = SUPABASE_URL + "/rest/v1/couple_sync_state?room_id=eq."
                        + URLEncoder.encode(room, "UTF-8") + "&select=payload"
                        + (filtered233 ? "&or=(payload-%3E%3Ets.is.null,payload-%3E%3Ets.neq." + lastCheckedUpdatedAt + ")" : "");
                conn = (HttpURLConnection) new URL(qUrl).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("apikey", SUPABASE_KEY);
                conn.setRequestProperty("Authorization", "Bearer " + SUPABASE_KEY);
                conn.setRequestProperty("Accept", "application/json");
                int status162=conn.getResponseCode();
                if (filtered233 && status162 == 400) { useTimestampFilter233 = false; sbTick = 0; continue; }
                if(limited162(status162)||status162!=200)continue;

                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String ln;
                while ((ln = br.readLine()) != null) sb.append(ln);

                JSONArray arr = new JSONArray(sb.toString());
                if (arr.length() == 0) continue;
                JSONObject row = arr.getJSONObject(0);
                JSONObject payload = row.optJSONObject("payload");
                long updatedAt = (payload != null) ? payload.optLong("ts", 0L) : 0L;
                if (updatedAt > 0L && updatedAt == lastCheckedUpdatedAt && baselineSeeded) continue;
                if (payload == null || payload.optBoolean("__cw_e2ee", false) || payload.optInt("__e2ee", 0) == 1) {
                    lastCheckedUpdatedAt = updatedAt;
                    continue;
                }

                try { ChanwanCoupleWidgetProvider.onBackgroundStateSnapshot(this, role, payload); } catch (Throwable ignoredWs) {}
                int curHeart = payload.optInt("heartCount", 0);
                String writerRole = payload.optString("myRole", "");
                if (baselineSeeded && lastHeartCount >= 0 && curHeart > lastHeartCount && !writerRole.isEmpty() && !writerRole.equals(role)
                        && (System.currentTimeMillis() - lastFpMs) > 20000L) {
                    String hTitle = "suwan".equals(role) ? "💓 징찬 · 하트비트" : "💓 秀完 · 心跳";
                    String hBody = "suwan".equals(role) ? "지금 보고 싶어요 💜" : "现在好想你 💜";
                    dispatchIncomingPush(prefs, role, hTitle, hBody, System.currentTimeMillis(), null, "home", "", "hb_snap_" + curHeart);
                }
                lastHeartCount = curHeart;
                prefs.edit().putInt("sb_last_heart_cnt", curHeart).apply();

                JSONObject chat = payload.optJSONObject("chat");
                JSONArray msgs = (chat != null) ? chat.optJSONArray("messages") : null;
                if (msgs == null || msgs.length() == 0) {
                    lastCheckedUpdatedAt = updatedAt;
                    continue;
                }

                long nowMs = System.currentTimeMillis();
                if (!baselineSeeded || seenMsgIds.isEmpty()) {
                    for (int i = 0; i < msgs.length(); i++) {
                        JSONObject m = msgs.optJSONObject(i);
                        if (m == null) continue;
                        String mid = m.optString("id", "");
                        long mts = m.optLong("ts", 0L);
                        if (!mid.isEmpty() && (mts <= 0L || (nowMs - mts) > 10000L)) {
                            seenMsgIds.add(mid);
                        }
                    }
                    baselineSeeded = true;
                    prefs.edit().putBoolean("sb_baseline_seeded", true).apply();
                    saveSeenIds(prefs, "seen_sb_msg_ids", seenMsgIds, null, 0L);
                }

                boolean deferredPending = false;
                for (int i = Math.max(0, msgs.length() - 6); i < msgs.length(); i++) {
                    JSONObject m = msgs.optJSONObject(i);
                    if (m == null) continue;
                    String mid = m.optString("id", "");
                    if (mid.isEmpty() || seenMsgIds.contains(mid)) continue;
                    long mtsPeek = m.optLong("ts", 0L);
                    String trPeek = m.optString("translated", "").trim();
                    if ((trPeek.startsWith("⏳ 번역 중") || trPeek.startsWith("⏳ 正在翻译")) && mtsPeek > 0L && (nowMs - mtsPeek) < 8500L) {
                        deferredPending = true;
                        continue;
                    }
                    // Test for prior delivery before reserving the id.
                    String sender = m.optString("sender", "");
                    String normSender = (sender.equals("jingchan") || sender.contains("靖灿")) ? "jingchan" : "suwan";
                    String myDevCid2 = prefs.getString("device_client_id", "").trim();
                    String msgAuthCid2 = m.optString("authorClientId", "").trim();
                    if (normSender.equals(role) && !myDevCid2.isEmpty() && !msgAuthCid2.isEmpty() && !msgAuthCid2.equals(myDevCid2)) {
                        normSender = "suwan".equals(role) ? "jingchan" : "suwan";
                        try { m.put("sender", normSender); } catch (Throwable ignoredSnapS) {}
                    }
                    if (normSender.equals(role)) {
                        seenMsgIds.add(mid);
                        saveSeenIds(prefs, "seen_sb_msg_ids", seenMsgIds, null, 0L);
                        continue;
                    }

                    long mts = m.optLong("ts", 0L);
                    if (isStaleOrAlreadyRead(prefs, mid, mts)) {
                        markSeenAcrossAllPipes(prefs, mid, null, seenMsgIds);
                        continue;
                    }
                    markSeenAcrossAllPipes(prefs, mid, null, seenMsgIds);

                    String orig = m.optString("original", "").trim();
                    String tr = m.optString("translated", "").trim();
                    String dispBody = (!tr.isEmpty() && !tr.startsWith("⏳")) ? tr : orig;
                    if (dispBody.isEmpty()) dispBody = "suwan".equals(role) ? "새 메시지가 도착했어요" : "发来了一条新消息";
                    enqueueSynthFastMsgPacket(prefs, normSender, mts > 0L ? mts : nowMs, m);
                    String dispTitle = "suwan".equals(role) ? "💜 징찬" : "💜 秀完";

                    dispatchIncomingPush(prefs, role, dispTitle, dispBody, mts > 0L ? mts : nowMs, null, "translator", "messenger", mid);
                }
                if (!deferredPending) {
                    lastCheckedUpdatedAt = updatedAt;
                    prefs.edit().putLong("sb_last_updated_at", updatedAt).apply();
                }
            } catch (InterruptedException ie) {
                break;
            } catch (Exception ignored) {
            } finally {
                if (conn != null) {
                    try { conn.disconnect(); } catch (Exception ignored) {}
                }
            }
        }
    }

    private void showMessageNotif(String title, String body, long whenMs, int notifId, boolean onlyAlertOnce, String targetTab, String targetSub) {
        showMessageNotif(title,body,whenMs,notifId,onlyAlertOnce,targetTab,targetSub,null);
    }
    private void showMessageNotif(String title, String body, long whenMs, int notifId, boolean onlyAlertOnce, String targetTab, String targetSub, String testKey156) {
        Intent open = new Intent(this, MainActivity.class);
        open.putExtra("from_notif", true);
        open.putExtra("notif_title", title);
        open.putExtra("notif_body", body);
        open.putExtra("notif_when", whenMs);
        try {
            SharedPreferences rawPrefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
            String latestPkt = rawPrefs.getString("last_notif_raw_packet_json", lastEnqueuedPartnerPacketJson);
            if (latestPkt != null && !latestPkt.isEmpty() && latestPkt.length() <= 32768) {
                open.putExtra("notif_raw_json", latestPkt);
            }
        } catch (Throwable ignored) {}
        if (targetTab != null && !targetTab.isEmpty()) open.putExtra("notif_tab", targetTab);
        if (targetSub != null && !targetSub.isEmpty()) open.putExtra("notif_sub", targetSub);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        PendingIntent pi = PendingIntent.getActivity(this, notifId, open, flags);

        SharedPreferences nPrefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
        boolean soundOn = nPrefs.getBoolean("notif_sound_on", true);
        boolean hidePreview = nPrefs.getBoolean("notif_hide_preview", false);
        boolean isJcPref = "jingchan".equals(nPrefs.getString("role", "suwan"));
        String shownTitle = hidePreview ? (isJcPref ? "🔒 灿完时光" : "🔒 灿完时光") : title;
        String shownBody = hidePreview ? (isJcPref ? "收到一条新消息 💌" : "새 메시지가 도착했어요 💌") : body;
        boolean shouldRing = soundOn && !onlyAlertOnce;

        String activeMsgCh = resolveSyncedMsgChannelId(this);
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, shouldRing ? activeMsgCh : CH_MSG_SILENT)
                : new Notification.Builder(this);
        String preOreoToneKey227 = nPrefs.getString("selected_app_tone_key", "system");
        boolean hasCustomPreOreoTone227 = preOreoToneKey227 != null && !"system".equals(preOreoToneKey227);
        int compatDefaults = shouldRing
                ? ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.O || hasCustomPreOreoTone227)
                        ? (Notification.DEFAULT_VIBRATE | Notification.DEFAULT_LIGHTS)
                        : Notification.DEFAULT_ALL)
                : 0;
        b.setContentTitle(shownTitle)
                .setContentText(shownBody)
                .setTicker(shownTitle + ": " + shownBody)
                .setStyle(new Notification.BigTextStyle().bigText(shownBody))
                .setSmallIcon(R.drawable.ic_stat_heart)
                .setNumber(1)
                .setWhen(whenMs)
                .setShowWhen(true)
                .setAutoCancel(true)
                .setGroup(GRP_MSG_ALERTS)
                .setOnlyAlertOnce(onlyAlertOnce || !soundOn)
                .setCategory(Notification.CATEGORY_MESSAGE)
                .setVisibility(hidePreview ? Notification.VISIBILITY_SECRET : Notification.VISIBILITY_PUBLIC)
                .setPriority(shouldRing ? Notification.PRIORITY_HIGH : Notification.PRIORITY_LOW)
                .setDefaults(compatDefaults)
                .setContentIntent(pi);
        if (shouldRing && Build.VERSION.SDK_INT < Build.VERSION_CODES.O && hasCustomPreOreoTone227) {
            try { b.setSound(resolveDesiredToneUri227(this, nPrefs)); } catch (Throwable ignoredSnd) {}
        }

        // Attach Inline Direct Reply Action (Android 7.0+ / API 24+) so user can reply without leaving YouTube/games!
        final String replyRoom236 = nPrefs.getString("room", DEFAULT_ROOM);
        if (Build.VERSION.SDK_INT >= 24 && replyRoom236 != null && !replyRoom236.startsWith("cwe2e_") && (targetTab == null || targetTab.isEmpty() || "translator".equals(targetTab))) {
            try {
                SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                boolean isJc = "jingchan".equals(prefs.getString("role", "suwan"));
                String replyLbl = isJc ? "💬 直接回复" : "💬 바로 답장";
                String replyHint = isJc ? "输入回复内容（自动韩中翻译）..." : "앱 안 켜고 바로 답장 보내기 (자동 번역)...";
                RemoteInput ri = new RemoteInput.Builder(KEY_DIRECT_REPLY)
                        .setLabel(replyHint)
                        .build();
                Intent replyIntent = new Intent(this, ChanwanPushService.class);
                replyIntent.setAction(ACTION_DIRECT_REPLY);
                replyIntent.putExtra("notif_id", notifId);
                replyIntent.putExtra("reply_room236", replyRoom236);
                replyIntent.putExtra("reply_role236", isJc ? "jingchan" : "suwan");
                int mutFlag = (Build.VERSION.SDK_INT >= 31) ? 33554432 : 0; // PendingIntent.FLAG_MUTABLE on API 31+
                PendingIntent replyPi = PendingIntent.getService(
                        this,
                        (notifId & 0x0fffffff) + 7,
                        replyIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT | mutFlag
                );
                Notification.Action replyAction = new Notification.Action.Builder(
                        R.drawable.ic_stat_heart,
                        replyLbl,
                        replyPi
                ).addRemoteInput(ri).build();
                b.addAction(replyAction);
            } catch (Throwable ignored) {}
        }

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        long attempt137 = System.currentTimeMillis();
        String result137 = "unknown";
        try {
            String targetChannel242 = shouldRing ? activeMsgCh : CH_MSG_SILENT;
            NotificationChannel channel242 = Build.VERSION.SDK_INT>=26 ? nm.getNotificationChannel(targetChannel242) : null;
            if ((Build.VERSION.SDK_INT>=24 && !nm.areNotificationsEnabled()) ||
                    (channel242!=null && channel242.getImportance()==NotificationManager.IMPORTANCE_NONE)) result137 = "blocked";
            else {
                nm.notify(notifId, b.build());
                if (Build.VERSION.SDK_INT >= 23) for (android.service.notification.StatusBarNotification entry : nm.getActiveNotifications()) {
                    if (entry.getId() == notifId && entry.getTag() == null) {
                        result137 = "active";
                        break;
                    }
                }
            }
        } catch (SecurityException denied137) { result137 = "blocked"; }
          catch (RuntimeException failed137) { result137 = "unknown"; }
        synchronized (dedupLock) {
            if (testKey156 != null) {
                if (!testKey156.isEmpty() && testKey156.equals(nPrefs.getString("req156","")))
                    nPrefs.edit().putString("test156",testKey156).putString("testResult156",result137).apply();
            } else if (attempt137 >= nPrefs.getLong("push137_ts",0L))
                nPrefs.edit().putLong("push137_ts",attempt137).putString("push137_result",result137)
                    .putString("push137_role",nPrefs.getString("role","suwan"))
                    .putString("push137_room",nPrefs.getString("room","")).apply();
        }
    }

    public static String quickTranslateForReply(String text, boolean toChinese) {
        String cleanIn = !toChinese ? convertChineseBracketEmojis(text) : (text == null ? "" : text.trim());
        if (!toChinese && !hasAnyCjk(cleanIn)) return cleanIn;
        String instant = instantCouplePhraseTranslate(cleanIn, toChinese);
        if (!instant.isEmpty()) return instant;
        String sl = toChinese ? "ko" : "zh-CN";
        String tl = toChinese ? "zh-CN" : "ko";
        HttpURLConnection conn = null;
        try {
            String u = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=" + sl + "&tl=" + tl + "&dt=t&q=" + URLEncoder.encode(cleanIn, "UTF-8");
            conn = (HttpURLConnection) new URL(u).openConnection();
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; SM-S928N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36");
            conn.setRequestProperty("Accept", "application/json,text/plain,*/*");
            conn.setRequestProperty("Accept-Language", "ko-KR,ko;q=0.9,zh-CN;q=0.8,en;q=0.7");
            conn.setConnectTimeout(3500);
            conn.setReadTimeout(3800);
            if (conn.getResponseCode() == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String ln;
                while ((ln = br.readLine()) != null) sb.append(ln);
                br.close();
                JSONArray outer = new JSONArray(sb.toString());
                JSONArray segs = outer.optJSONArray(0);
                if (segs != null) {
                    StringBuilder out = new StringBuilder();
                    for (int i = 0; i < segs.length(); i++) {
                        JSONArray seg = segs.optJSONArray(i);
                        if (seg != null) out.append(seg.optString(0, ""));
                    }
                    String res = out.toString().trim();
                    if (!res.isEmpty()) {
                        if (!toChinese && (hasHangul(res) || !hasAnyCjk(res))) return res;
                        if (toChinese && !hasHangul(res)) return res;
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) { try { conn.disconnect(); } catch (Exception ignored) {} }
        }
        HttpURLConnection conn2 = null;
        try {
            String u2 = "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=" + sl + "&tl=" + tl + "&q=" + URLEncoder.encode(cleanIn, "UTF-8");
            conn2 = (HttpURLConnection) new URL(u2).openConnection();
            conn2.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; SM-S928N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36");
            conn2.setConnectTimeout(3200);
            conn2.setReadTimeout(3500);
            if (conn2.getResponseCode() == 200) {
                BufferedReader br2 = new BufferedReader(new InputStreamReader(conn2.getInputStream(), "UTF-8"));
                StringBuilder sb2 = new StringBuilder();
                String ln2;
                while ((ln2 = br2.readLine()) != null) sb2.append(ln2);
                br2.close();
                String raw2 = sb2.toString().trim();
                String res2 = "";
                if (raw2.startsWith("[")) {
                    JSONArray a2 = new JSONArray(raw2);
                    res2 = a2.optString(0, "").trim();
                } else if (raw2.startsWith("{")) {
                    JSONObject o2 = new JSONObject(raw2);
                    JSONArray sArr = o2.optJSONArray("sentences");
                    if (sArr != null) {
                        StringBuilder b2 = new StringBuilder();
                        for (int i = 0; i < sArr.length(); i++) {
                            JSONObject so = sArr.optJSONObject(i);
                            if (so != null) b2.append(so.optString("trans", ""));
                        }
                        res2 = b2.toString().trim();
                    }
                }
                if (!res2.isEmpty()) {
                    if (!toChinese && (hasHangul(res2) || !hasAnyCjk(res2))) return res2;
                    if (toChinese && !hasHangul(res2)) return res2;
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn2 != null) { try { conn2.disconnect(); } catch (Exception ignored) {} }
        }
        return translateViaMyMemoryFallback(cleanIn, toChinese);
    }

    public static String translateViaMyMemoryFallback(String text, boolean toChinese) {
        HttpURLConnection conn = null;
        try {
            String pair = toChinese ? "ko|zh-CN" : "zh-CN|ko";
            String u = "https://api.mymemory.translated.net/get?q=" + URLEncoder.encode(text, "UTF-8") + "&mt=1&langpair=" + URLEncoder.encode(pair, "UTF-8");
            conn = (HttpURLConnection) new URL(u).openConnection();
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14; SM-S928N) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36");
            conn.setConnectTimeout(3200);
            conn.setReadTimeout(3500);
            if (conn.getResponseCode() == 200) {
                BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String ln;
                while ((ln = br.readLine()) != null) sb.append(ln);
                br.close();
                JSONObject obj = new JSONObject(sb.toString());
                JSONObject data = obj.optJSONObject("responseData");
                if (data != null) {
                    String tr = data.optString("translatedText", "").trim();
                    if (!tr.isEmpty() && !tr.contains("MYMEMORY WARNING")) {
                        if (!toChinese && hasHangul(tr)) return tr;
                        if (toChinese && !hasHangul(tr)) return tr;
                    }
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) { try { conn.disconnect(); } catch (Exception ignored) {} }
        }
        return "";
    }

    private void postRawToNtfyTopic(String topic, String payload) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL("https://ntfy.sh/" + topic).openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            c.setRequestProperty("Content-Type", "text/plain; charset=utf-8");
            byte[] bytes = payload.getBytes("UTF-8");
            OutputStream os = c.getOutputStream();
            os.write(bytes);
            os.flush();
            os.close();
            c.getResponseCode();
        } catch (Throwable ignored) {
        } finally {
            if (c != null) { try { c.disconnect(); } catch (Exception ignored) {} }
        }
    }

    private void postJsonToNtfyRoot(String topic, String title, String message, String midId) {
        HttpURLConnection c = null;
        try {
            JSONObject root = new JSONObject();
            root.put("topic", topic);
            root.put("title", title);
            root.put("message", message);
            root.put("priority", 4);
            JSONArray tags = new JSONArray();
            tags.put("purple_heart");
            if (midId != null && !midId.isEmpty()) {
                tags.put("mid_" + midId.replaceAll("[^a-zA-Z0-9_-]", ""));
            }
            root.put("tags", tags);

            c = (HttpURLConnection) new URL("https://ntfy.sh").openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] bytes = root.toString().getBytes("UTF-8");
            OutputStream os = c.getOutputStream();
            os.write(bytes);
            os.flush();
            os.close();
            c.getResponseCode();
        } catch (Throwable ignored) {
        } finally {
            if (c != null) { try { c.disconnect(); } catch (Exception ignored) {} }
        }
    }

    private static final ExecutorService NATIVE_MEDIA_QUEUE_EXEC = Executors.newFixedThreadPool(4);
    private static final ExecutorService NATIVE_CHUNK_HTTP_POOL = Executors.newFixedThreadPool(4);
    private static final Set<String> sInFlightNativeUploads = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    public static void resumePendingNativeMediaOutbox(final Context ctx) {
        if (ctx == null) return;
        final Context appCtx = ctx.getApplicationContext();
        NATIVE_MEDIA_QUEUE_EXEC.execute(() -> {
            try {
                File dir = new File(appCtx.getFilesDir(), "cw_native_media_outbox");
                if (!dir.exists()) return;
                File[] files = dir.listFiles();
                if (files == null) return;
                for (File f : files) {
                    if (f != null && f.getName().endsWith(".meta.json")) {
                        String base = f.getName().substring(0, f.getName().length() - ".meta.json".length());
                        File dataF = new File(dir, base + ".data.txt");
                        if (dataF.exists()) {
                            enqueueNativeMediaVaultUpload(appCtx, f, dataF);
                        } else {
                            try { f.delete(); } catch (Throwable ignoredD) {}
                        }
                    }
                }
            } catch (Throwable ignored) {}
        });
    }

    public static void enqueueNativeMediaVaultUpload(final Context ctx, final File metaFile, final File dataFile) {
        if (ctx == null || metaFile == null || dataFile == null) return;
        final String lockKey = metaFile.getAbsolutePath();
        if (!sInFlightNativeUploads.add(lockKey)) return;
        final Context appCtx = ctx.getApplicationContext();
        try {
            Intent svc = new Intent(appCtx, ChanwanPushService.class);
            if (Build.VERSION.SDK_INT >= 26) appCtx.startForegroundService(svc);
            else appCtx.startService(svc);
        } catch (Throwable ignoredSvc) {}
        NATIVE_MEDIA_QUEUE_EXEC.execute(() -> {
            PowerManager.WakeLock wl = null;
            String cbUploadId = "";
            String cbVaultKey = "";
            String cbMsgId = "";
            String cbKind = "chat_photo";
            boolean notifiedJs = false;
            try {
                PowerManager pm = (PowerManager) appCtx.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "chanwan:NativeMediaUploadWl");
                    wl.setReferenceCounted(false);
                    wl.acquire(300000L);
                }
                String metaRaw = readUtf8FileFully(metaFile);
                final long dataFileLen = (dataFile != null && dataFile.exists()) ? dataFile.length() : 0L;
                if (metaRaw.isEmpty() || dataFileLen < 16L) {
                    try { metaFile.delete(); if (dataFile != null) dataFile.delete(); } catch (Throwable ignoredDel) {}
                    return;
                }
                JSONObject job = new JSONObject(metaRaw);
                final String uploadId = job.optString("uploadId", "");
                final String room = job.optString("room", DEFAULT_ROOM);
                final String vaultKey = job.optString("vaultKey", "");
                final String kind = job.optString("kind", "chat_photo");
                final String msgId = job.optString("msgId", "");
                final String myRole = job.optString("myRole", "suwan");
                cbUploadId = uploadId;
                cbVaultKey = vaultKey;
                cbMsgId = msgId;
                cbKind = kind;
                final Set<Integer> completedIdxSet = Collections.newSetFromMap(new ConcurrentHashMap<Integer, Boolean>());
                JSONArray prevDoneArr = job.optJSONArray("doneChunks");
                if (prevDoneArr != null) {
                    for (int di = 0; di < prevDoneArr.length(); di++) {
                        int dVal = prevDoneArr.optInt(di, -1);
                        if (dVal >= 0) completedIdxSet.add(dVal);
                    }
                }
                JSONObject metaObj;
                try { metaObj = new JSONObject(job.optString("metaJson", "{}")); } catch (Throwable t) { metaObj = new JSONObject(); }
                JSONArray jsDoneArr = metaObj.optJSONArray("__doneChunks");
                if (jsDoneArr != null) {
                    for (int jdi = 0; jdi < jsDoneArr.length(); jdi++) {
                        int jdVal = jsDoneArr.optInt(jdi, -1);
                        if (jdVal >= 0) completedIdxSet.add(jdVal);
                    }
                    metaObj.remove("__doneChunks");
                }
                final int explicitChunkLen = metaObj.optInt("__chunkLen", 0);
                metaObj.remove("__chunkLen");
                final JSONObject finalMeta = metaObj;
                final long nowTs = System.currentTimeMillis();

                if (explicitChunkLen > 0) finalMeta.put("__useChunkLen", explicitChunkLen);
                boolean ok = uploadMediaVaultParallelStatic(room, vaultKey, kind, msgId, myRole, finalMeta, dataFile, dataFileLen, nowTs, uploadId, completedIdxSet);
                if (ok) {
                    try { metaFile.delete(); } catch (Throwable ignoredM) {}
                    try { dataFile.delete(); } catch (Throwable ignoredD) {}
                    if (vaultKey != null && !vaultKey.isEmpty()) {
                        try {
                            synchronized (ChanwanPushService.class) {
                                SharedPreferences spDone = appCtx.getSharedPreferences("cw_prefs", Context.MODE_PRIVATE);
                                JSONArray prevVkArr;
                                try { prevVkArr = new JSONArray(spDone.getString("cw_native_done_vks", "[]")); } catch (Throwable t) { prevVkArr = new JSONArray(); }
                                JSONArray nextVkArr = new JSONArray();
                                int startIdx = Math.max(0, prevVkArr.length() - 79);
                                for (int vi = startIdx; vi < prevVkArr.length(); vi++) {
                                    String evk = prevVkArr.optString(vi, "");
                                    if (!evk.isEmpty() && !evk.equals(vaultKey)) nextVkArr.put(evk);
                                }
                                nextVkArr.put(vaultKey);
                                spDone.edit().putString("cw_native_done_vks", nextVkArr.toString()).apply();
                            }
                        } catch (Throwable ignoredSp) {}
                    }
                    notifiedJs = true;
                    MainActivity.notifyNativeMediaUploadFinished(uploadId, vaultKey, msgId, kind, true);
                } else {
                    int nextRetries = job.optInt("retries", 0) + 1;
                    if (nextRetries <= 10) {
                        try {
                            JSONArray saveDone = new JSONArray();
                            for (Integer cIdxDone : completedIdxSet) saveDone.put(cIdxDone.intValue());
                            job.put("doneChunks", saveDone);
                            job.put("retries", nextRetries);
                            FileOutputStream fosRetry = new FileOutputStream(metaFile);
                            fosRetry.write(job.toString().getBytes("UTF-8"));
                            fosRetry.flush();
                            fosRetry.close();
                        } catch (Throwable ignoredSave) {}
                        final long retryDelayMs = Math.min(25000L, 6000L * nextRetries);
                        new Thread(() -> {
                            try {
                                Thread.sleep(retryDelayMs);
                                resumePendingNativeMediaOutbox(appCtx);
                            } catch (Throwable ignoredRt) {}
                        }).start();
                    } else {
                        try { metaFile.delete(); dataFile.delete(); } catch (Throwable ignoredDrop) {}
                    }
                    notifiedJs = true;
                    MainActivity.notifyNativeMediaUploadFinished(uploadId, vaultKey, msgId, kind, false);
                }
            } catch (Throwable ignored) {
                if (!notifiedJs && !cbUploadId.isEmpty()) {
                    try { MainActivity.notifyNativeMediaUploadFinished(cbUploadId, cbVaultKey, cbMsgId, cbKind, false); } catch (Throwable ignoredCb) {}
                }
            } finally {
                sInFlightNativeUploads.remove(lockKey);
                if (wl != null) {
                    try { if (wl.isHeld()) wl.release(); } catch (Throwable ignoredWl) {}
                }
            }
        });
    }

    private static String readUtf8FileFully(File f) throws IOException {
        if (f == null || !f.exists()) return "";
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(f);
            ByteArrayOutputStream bos = new ByteArrayOutputStream((int) Math.min(f.length(), 16 * 1024 * 1024L));
            byte[] buf = new byte[32768];
            int r;
            while ((r = fis.read(buf)) != -1) {
                bos.write(buf, 0, r);
            }
            return new String(bos.toByteArray(), "UTF-8");
        } finally {
            if (fis != null) { try { fis.close(); } catch (Throwable ignored) {} }
        }
    }

    private static void drainHttpStreamForKeepAlive(HttpURLConnection c, int code) {
        if (c == null) return;
        InputStream is = null;
        try {
            is = (code >= 400) ? c.getErrorStream() : c.getInputStream();
            if (is != null) {
                byte[] buf = new byte[512];
                while (is.read(buf) != -1) {}
            }
        } catch (Throwable ignored) {
        } finally {
            if (is != null) { try { is.close(); } catch (Throwable ignoredClose) {} }
        }
    }

    private static boolean upsertSupabaseStateRowStatic(String rowRoom, JSONObject payloadObj, int timeoutMs, int maxAtt) {
        if(paused162())return false;
        for (int att = 0; att < maxAtt; att++) {
            HttpURLConnection c = null;
            try {
                JSONObject row = new JSONObject();
                row.put("room_id", rowRoom);
                row.put("payload", payloadObj);
                byte[] bytes = row.toString().getBytes("UTF-8");
                c = (HttpURLConnection) new URL(SUPABASE_URL + "/rest/v1/couple_sync_state?on_conflict=room_id").openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(bytes.length);
                c.setConnectTimeout(Math.min(7000, timeoutMs));
                c.setReadTimeout(timeoutMs);
                c.setRequestProperty("apikey", SUPABASE_KEY);
                c.setRequestProperty("Authorization", "Bearer " + SUPABASE_KEY);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                c.setRequestProperty("Prefer", "resolution=merge-duplicates,return=minimal");
                c.setRequestProperty("Connection", "keep-alive");
                OutputStream os = c.getOutputStream();
                os.write(bytes);
                os.flush();
                os.close();
                int code = c.getResponseCode();
                drainHttpStreamForKeepAlive(c, code);
                if(limited162(code))return false;
                if (code >= 200 && code < 300) return true;
            } catch (Throwable ignored) {
                if (c != null) { try { c.disconnect(); } catch (Throwable ignoredC) {} }
            }
            if (att + 1 < maxAtt) {
                try { Thread.sleep(160L * (att + 1)); } catch (Throwable ignoredSl) {}
            }
        }
        return false;
    }

    private static boolean postSupabaseEventRowStatic(String room, String kind, JSONObject payloadObj, int timeoutMs) {
        if(paused162())return false;
        for (int att = 0; att < 3; att++) {
            HttpURLConnection c = null;
            try {
                JSONObject row = new JSONObject();
                row.put("room_id", room);
                row.put("kind", kind);
                row.put("payload", payloadObj);
                byte[] bytes = row.toString().getBytes("UTF-8");
                c = (HttpURLConnection) new URL(SUPABASE_URL + "/rest/v1/couple_sync_events").openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setFixedLengthStreamingMode(bytes.length);
                c.setConnectTimeout(5500);
                c.setReadTimeout(timeoutMs);
                c.setRequestProperty("apikey", SUPABASE_KEY);
                c.setRequestProperty("Authorization", "Bearer " + SUPABASE_KEY);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                c.setRequestProperty("Prefer", "return=minimal");
                c.setRequestProperty("Connection", "keep-alive");
                OutputStream os = c.getOutputStream();
                os.write(bytes);
                os.flush();
                os.close();
                int code = c.getResponseCode();
                drainHttpStreamForKeepAlive(c, code);
                if(limited162(code))return false;
                if (code >= 200 && code < 300) return true;
            } catch (Throwable ignored) {
                if (c != null) { try { c.disconnect(); } catch (Throwable ignoredC) {} }
            }
            if (att + 1 < 3) {
                try { Thread.sleep(150L * (att + 1)); } catch (Throwable ignoredSl) {}
            }
        }
        return false;
    }

    private static void emitNativeMediaSignalStatic(String room, String myRole, String sigKind, String msgId, String vaultKey, String mediaKind, int doneChunks, int totalChunks) {
        try {
            JSONObject sig = new JSONObject();
            sig.put("v", "pro2_signal");
            sig.put("kind", sigKind);
            sig.put("ts", System.currentTimeMillis());
            sig.put("sigId", "nsg_" + System.currentTimeMillis() + "_" + Math.abs((vaultKey + sigKind + doneChunks).hashCode()));
            sig.put("myRole", myRole);
            if (msgId != null && !msgId.isEmpty()) {
                if ("single_album_vault_ready".equals(sigKind)) sig.put("albumId", msgId);
                else sig.put("msgId", msgId);
            }
            sig.put("vaultKey", vaultKey);
            sig.put("mediaKind", mediaKind);
            if (totalChunks > 0) {
                sig.put("doneChunks", doneChunks);
                sig.put("totalChunks", totalChunks);
            }
            String cleanRoom = (room != null ? room : DEFAULT_ROOM).replaceAll("[^a-zA-Z0-9_-]", "");
            if (cleanRoom.length() > 48) cleanRoom = cleanRoom.substring(0, 48);
            if (cleanRoom.isEmpty()) cleanRoom = DEFAULT_ROOM;
            ChanwanPushService svc = activeServiceInstance;
            String sigJson = sig.toString();
            if (svc != null) {
                try { svc.publishOverActiveMqtt(cleanRoom, sigJson); } catch (Throwable ignoredMq) {}
                // Do not post internal vault-ready signals to ntfy push stream
            }
            postSupabaseEventRowStatic(room, "signal", sig, 6500);
        } catch (Throwable ignored) {}
    }

    private static String readUtf8SliceFromFileStatic(final File f, final long offset, final int byteCount) throws IOException {
        if (f == null || byteCount <= 0) return "";
        RandomAccessFile raf = null;
        try {
            raf = new RandomAccessFile(f, "r");
            long fLen = raf.length();
            if (offset >= fLen) return "";
            int actual = (int) Math.min((long) byteCount, fLen - offset);
            byte[] buf = new byte[actual];
            raf.seek(offset);
            raf.readFully(buf);
            return new String(buf, "UTF-8");
        } finally {
            if (raf != null) { try { raf.close(); } catch (Throwable ignoredR) {} }
        }
    }

    private static boolean uploadMediaVaultParallelStatic(
            final String room, final String safeKey, final String kind, final String msgId,
            final String myRole, final JSONObject meta, final File dataFile, final long dataByteLen,
            final long nowTs, final String uploadId, final Set<Integer> completedIdxSet) {
        try {
            if (dataFile == null || dataByteLen <= 0L) return false;
            final int passedChunkLen = (meta != null) ? meta.optInt("__useChunkLen", 0) : 0;
            if (meta != null) meta.remove("__useChunkLen");
            final boolean isVidNative = "chat_video".equals(kind) || "album_video".equals(kind);
            final int chunkLen = (passedChunkLen >= 24000) ? passedChunkLen : ((isVidNative && dataByteLen > 360000L) ? 96000 : (dataByteLen > 360000L ? 48000 : 84000));
            final int totalChunks = (int) Math.max(1L, (dataByteLen + chunkLen - 1L) / chunkLen);

            // Fast parallel single-shot event row for <=360KB voices & photos!
            if (dataByteLen <= 360000L) {
                final String smallStr = readUtf8SliceFromFileStatic(dataFile, 0L, (int) dataByteLen);
                NATIVE_CHUNK_HTTP_POOL.execute(() -> {
                    try {
                        JSONObject evMedia = new JSONObject();
                        evMedia.put("v", "pro2_media");
                        evMedia.put("kind", kind);
                        evMedia.put("mediaId", kind + "_" + nowTs);
                        evMedia.put("ts", nowTs);
                        evMedia.put("myRole", myRole);
                        evMedia.put("dataUrl", smallStr);
                        evMedia.put("meta", meta);
                        postSupabaseEventRowStatic(room, "media", evMedia, 10000);
                    } catch (Throwable ignoredEv) {}
                });
            }

            if (totalChunks == 1) {
                String singleData = readUtf8SliceFromFileStatic(dataFile, 0L, (int) dataByteLen);
                JSONObject singleObj = new JSONObject();
                singleObj.put("v", "cw_vm_v1");
                singleObj.put("itemKey", safeKey);
                singleObj.put("kind", kind);
                singleObj.put("myRole", myRole);
                singleObj.put("meta", meta);
                singleObj.put("dataUrl", singleData);
                singleObj.put("ts", nowTs);
                boolean ok1 = upsertSupabaseStateRowStatic(room + "__vm__" + safeKey, singleObj, 12000, 3);
                if (!ok1) return false;
                MainActivity.notifyNativeMediaUploadProgress(uploadId, msgId, 1, 1);
            } else {
                final JSONObject headPre = new JSONObject();
                headPre.put("v", "cw_vm_head_v1");
                headPre.put("itemKey", safeKey);
                headPre.put("kind", kind);
                headPre.put("myRole", myRole);
                headPre.put("meta", meta);
                headPre.put("chunks", totalChunks);
                headPre.put("ts", nowTs);
                final Future<Boolean> headPreFuture = NATIVE_CHUNK_HTTP_POOL.submit(() ->
                        upsertSupabaseStateRowStatic(room + "__vm__" + safeKey, headPre, 9000, 2));
                MainActivity.notifyNativeMediaUploadProgress(uploadId, msgId, Math.max(1, totalChunks / 15), totalChunks);

                final Set<Integer> doneSet = (completedIdxSet != null)
                        ? completedIdxSet
                        : Collections.newSetFromMap(new ConcurrentHashMap<Integer, Boolean>());
                final AtomicInteger doneCounter = new AtomicInteger(doneSet.size());
                final long[] lastProgSigMs = new long[] { 0L };
                for (int pass = 0; pass < 3; pass++) {
                    if (doneSet.size() >= totalChunks) break;
                    final int passToMs = (pass == 0) ? 24000 : 28000;
                    final int passAtt = (pass == 0) ? 2 : 3;
                    List<Future<?>> futures = new ArrayList<>(totalChunks - doneSet.size());
                    for (int idx = 0; idx < totalChunks; idx++) {
                        if (doneSet.contains(idx)) continue;
                        final int cIdx = idx;
                        final long startOff = (long) cIdx * (long) chunkLen;
                        final int sliceBytes = (int) Math.min((long) chunkLen, dataByteLen - startOff);
                        futures.add(NATIVE_CHUNK_HTTP_POOL.submit(() -> {
                            try {
                                String sliceStr = readUtf8SliceFromFileStatic(dataFile, startOff, sliceBytes);
                                if (sliceStr.isEmpty()) return;
                                JSONObject chunkObj = new JSONObject();
                                chunkObj.put("v", "cw_vm_chunk_v1");
                                chunkObj.put("itemKey", safeKey);
                                chunkObj.put("idx", cIdx);
                                chunkObj.put("total", totalChunks);
                                chunkObj.put("data", sliceStr);
                                boolean cOk = upsertSupabaseStateRowStatic(room + "__vm__" + safeKey + "__c" + cIdx, chunkObj, passToMs, passAtt);
                                if (!cOk) return;
                                if (doneSet.add(cIdx)) {
                                    int curDone = doneCounter.incrementAndGet();
                                    MainActivity.notifyNativeMediaUploadProgress(uploadId, msgId, curDone, totalChunks);
                                    if ("chat_video".equals(kind) && !msgId.isEmpty()) {
                                        long nowP = System.currentTimeMillis();
                                        boolean shouldEmit = (curDone == totalChunks || curDone == 1);
                                        synchronized (lastProgSigMs) {
                                            if (!shouldEmit && (nowP - lastProgSigMs[0]) >= 360L) {
                                                lastProgSigMs[0] = nowP;
                                                shouldEmit = true;
                                            }
                                        }
                                        if (shouldEmit) {
                                            emitNativeMediaSignalStatic(room, myRole, "video_chunk_progress", msgId, safeKey, kind, curDone, totalChunks);
                                        }
                                    }
                                }
                            } catch (Throwable ignoredChunk) {}
                        }));
                    }
                    for (Future<?> f : futures) {
                        try { f.get(); } catch (Throwable ignoredF) {}
                    }
                }
                if (doneSet.size() < totalChunks) return false;
                try { headPreFuture.get(); } catch (Throwable ignoredHf) {}
                headPre.put("ready", true);
                headPre.put("ts", System.currentTimeMillis());
                if (!upsertSupabaseStateRowStatic(room + "__vm__" + safeKey, headPre, 11000, 3)) return false;
            }

            final String albumIdMeta = (meta != null) ? meta.optString("albumId", "") : "";
            if (!msgId.isEmpty() && ("chat_video".equals(kind) || "chat_photo".equals(kind) || "chat_voice".equals(kind))) {
                emitNativeMediaSignalStatic(room, myRole, "video_vault_ready", msgId, safeKey, kind, totalChunks, totalChunks);
            } else if (!albumIdMeta.isEmpty() && ("album_video".equals(kind) || "album_photo".equals(kind))) {
                emitNativeMediaSignalStatic(room, myRole, "single_album_vault_ready", albumIdMeta, safeKey, kind, totalChunks, totalChunks);
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void postJsonToSupabaseSyncEvents(String room, String kind, JSONObject payloadObj) {
        if(paused162())return;
        HttpURLConnection c = null;
        try {
            JSONObject row = new JSONObject();
            row.put("room_id", room);
            row.put("kind", kind);
            row.put("payload", payloadObj);

            c = (HttpURLConnection) new URL(SUPABASE_URL + "/rest/v1/couple_sync_events").openConnection();
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setConnectTimeout(6000);
            c.setReadTimeout(6000);
            c.setRequestProperty("apikey", SUPABASE_KEY);
            c.setRequestProperty("Authorization", "Bearer " + SUPABASE_KEY);
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setRequestProperty("Prefer", "return=minimal");
            byte[] bytes = row.toString().getBytes("UTF-8");
            OutputStream os = c.getOutputStream();
            os.write(bytes);
            os.flush();
            os.close();
            limited162(c.getResponseCode());
        } catch (Throwable ignored) {
        } finally {
            if (c != null) { try { c.disconnect(); } catch (Exception ignored) {} }
        }
    }

    private void handleDirectReplyFromNotif(Intent intent) {
        if (Build.VERSION.SDK_INT < 20 || intent == null) return;
        Bundle results = RemoteInput.getResultsFromIntent(intent);
        if (results == null) return;
        CharSequence cs = results.getCharSequence(KEY_DIRECT_REPLY);
        final String replyText = (cs != null) ? cs.toString().trim() : "";
        final int notifId = intent.getIntExtra("notif_id", 0);
        if (replyText.isEmpty()) return;

        final SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
        final String myRole = prefs.getString("role", "suwan");
        final boolean isJc = "jingchan".equals(myRole);

        final String replyRoom236 = prefs.getString("room", DEFAULT_ROOM);
        if (replyRoom236 == null || replyRoom236.startsWith("cwe2e_")
                || !replyRoom236.equals(intent.getStringExtra("reply_room236"))
                || !myRole.equals(intent.getStringExtra("reply_role236"))) {
            android.widget.Toast.makeText(this, isJc ? "请打开聊天窗口回复" : "채팅방을 열어 답장해 주세요", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && notifId != 0) {
                Notification.Builder ack = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        ? new Notification.Builder(this, resolveSyncedMsgChannelId(this))
                        : new Notification.Builder(this);
                ack.setSmallIcon(R.drawable.ic_stat_heart)
                        .setContentTitle(isJc ? "💌 正在发送回复" : "💌 답장 전송 중")
                        .setContentText(prefs.getBoolean("notif_hide_preview",false) ? "" : replyText)
                        .setOnlyAlertOnce(true)
                        .setAutoCancel(true);
                nm.notify(notifId, ack.build());
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                    try { nm.cancel(notifId); } catch (Exception ignored) {}
                }, 1100L);
            }
        } catch (Throwable ignored) {}

        // If WebView is alive in memory, delegate to full JS Messenger pipeline!
        if (MainActivity.dispatchBackgroundDirectReplyToWebView(replyText)) {
            return;
        }

        // Fallback when WebView process is asleep/killed: acquire WakeLock, translate, dual-post to Supabase 443 + ntfy JSON!
        acquireShortDozeWakeLock(6500L);
        new Thread(() -> {
            try {
                acquireShortDozeWakeLock(6500L);
                MainActivity.applySavedSbPrefs173(prefs);
                String room = prefs.getString("room", DEFAULT_ROOM);
                if (room == null || room.trim().isEmpty()) room = DEFAULT_ROOM;
                String cleanRoom = room.replaceAll("[^a-zA-Z0-9_-]", "");
                if (cleanRoom.length() > 48) cleanRoom = cleanRoom.substring(0, 48);
                if (cleanRoom.isEmpty()) cleanRoom = DEFAULT_ROOM;

                long nowTs = System.currentTimeMillis();
                String msgId = "msg_" + nowTs + "_nr";
                if (!replyRoom236.equals(room) || !myRole.equals(prefs.getString("role","suwan"))) return;
                String trText = quickTranslateForReply(replyText, !isJc);
                if (!room.equals(prefs.getString("room",DEFAULT_ROOM)) || !myRole.equals(prefs.getString("role","suwan"))) return;
                String myDevCid = prefs.getString("device_client_id", "").trim();
                String timeStr = "";
                try {
                    SimpleDateFormat tf = new SimpleDateFormat("a hh:mm", isJc ? Locale.CHINA : Locale.KOREA);
                    tf.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
                    timeStr = tf.format(new Date(nowTs));
                } catch (Throwable ignoredTf) {}

                JSONObject msgObj = new JSONObject();
                msgObj.put("id", msgId);
                msgObj.put("ts", nowTs);
                if (!timeStr.isEmpty()) msgObj.put("time", timeStr);
                msgObj.put("sender", myRole);
                if (!myDevCid.isEmpty()) msgObj.put("authorClientId", myDevCid);
                msgObj.put("deliveryStatus", "sent");
                msgObj.put("original", replyText);
                msgObj.put("translated", trText);
                msgObj.put("tgtLang", isJc ? "ko" : "zh");
                msgObj.put("accuracy", trText.isEmpty() ? 0 : 94);

                // Queue for local WebView hydration on next app open
                JSONArray queueArr;
                try {
                    queueArr = new JSONArray(prefs.getString("pending_native_replies_json", "[]"));
                } catch (Exception e) {
                    queueArr = new JSONArray();
                }
                queueArr.put(msgObj);
                prefs.edit().putString("pending_native_replies_json", queueArr.toString()).apply();

                // Broadcast pro2_signal fast message + partner push notification!
                JSONObject sig = new JSONObject();
                sig.put("v", "pro2_signal");
                sig.put("kind", "chat_msg_fast");
                sig.put("myRole", myRole);
                if (!myDevCid.isEmpty()) sig.put("clientId", myDevCid);
                sig.put("sigId", "sig_" + nowTs);
                sig.put("ts", nowTs);
                sig.put("msg", msgObj);
                try { publishOverActiveMqtt(cleanRoom, sig.toString()); } catch (Throwable ignoredMq) {}
                postJsonToSupabaseSyncEvents(room, "signal", sig);
                postRawToNtfyTopic("chanwan_pro2_" + cleanRoom, sig.toString());

                String partnerRole = isJc ? "suwan" : "jingchan";
                String pushBody = !trText.isEmpty() ? trText : replyText;
                String pushTitle = isJc ? "💜 징찬" : "💜 秀完";
                try {
                    JSONObject osPushSig = new JSONObject();
                    osPushSig.put("v", "pro2_signal");
                    osPushSig.put("kind", "os_push_fast");
                    osPushSig.put("myRole", myRole);
                    if (!myDevCid.isEmpty()) osPushSig.put("clientId", myDevCid);
                    osPushSig.put("targetRole", partnerRole);
                    osPushSig.put("title", pushTitle);
                    osPushSig.put("body", pushBody);
                    osPushSig.put("msgId", msgId);
                    osPushSig.put("sigId", "sig_osp_" + nowTs);
                    osPushSig.put("ts", nowTs);
                    postJsonToSupabaseSyncEvents(room, "signal", osPushSig);
                } catch (Throwable ignoredOsp) {}
                postJsonToNtfyRoot(room + "-" + partnerRole, pushTitle, pushBody, msgId);
            } catch (Throwable ignored) {}
        }, "ChanwanDirectReplyWorker").start();
    }

    @Override
    public void onDestroy() {
        running = false;
        if (activeServiceInstance == this) activeServiceInstance = null;
        synchronized (sbSleepLock) { sbSleepLock.notifyAll(); }
        if (screenOffReceiver != null) {
            try { unregisterReceiver(screenOffReceiver); } catch (Throwable ignored) {}
            screenOffReceiver = null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && netCallback != null) {
            try {
                ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
                if (cm != null) cm.unregisterNetworkCallback(netCallback);
            } catch (Throwable ignored) {}
        }
        closeActiveMqttSocket();
        if (wifiLock != null) {
            try { if (wifiLock.isHeld()) wifiLock.release(); } catch (Throwable ignored) {}
            wifiLock = null;
        }
        HttpURLConnection c = activeConn;
        if (c != null) {
            try { c.disconnect(); } catch (Exception ignored) {}
        }
        if (mqttWorker != null) mqttWorker.interrupt();
        if (worker != null) worker.interrupt();
        if (sbFallbackWorker != null) sbFallbackWorker.interrupt();
        super.onDestroy();
    }

    private void scheduleSelfReviveAlarm(long delayMs) {
        try {
            Intent restartIntent = new Intent(getApplicationContext(), ChanwanPushService.class);
            int flags = PendingIntent.FLAG_ONE_SHOT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getService(getApplicationContext(), 7701, restartIntent, flags);
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am != null && pi != null) {
                am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + Math.max(2500L, delayMs), pi);
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        scheduleSelfReviveAlarm(3500L);
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}

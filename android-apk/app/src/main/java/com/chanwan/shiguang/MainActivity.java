package com.chanwan.shiguang;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.assist.AssistContent;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.SystemClock;
import android.media.MediaScannerConnection;
import android.os.Environment;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.media.MediaRecorder;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import java.util.Locale;
import java.util.Set;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.net.wifi.WifiManager;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import android.util.Base64;
import android.view.Gravity;
import android.view.ScrollCaptureTarget;
import android.view.View;
import android.view.ViewStructure;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.ServiceWorkerClient;
import android.webkit.ServiceWorkerController;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class MainActivity extends Activity {
    private static final String APP_URL = "https://swans8562-sudo.github.io/chanwan/";
    private static final int APK_BUILD_VER = 829;
    private static final String APK_VER_NAME = "Royal · v236";
    private static final int MIN_BUNDLED_PRIME_SCORE = 52200;
    private static final Object HTML_PREWARM_LOCK = new Object();
    public static volatile String OTA_SB_URL = "https://jvbnicpyfzunhwbkdpua.supabase.co";
    public static volatile String OTA_SB_KEY = "sb_publishable_iOVHAnacxGwpURDUr4zLOA_YqcepJHz";
    private int lastInsetL173 = -1, lastInsetT173 = -1, lastInsetR173 = -1, lastInsetB173 = -1;

    public static void applySavedSbPrefs173(SharedPreferences sp) {
        try {
            if (sp == null) return;
            String u = sp.getString("dyn_sb_url", "");
            String k = sp.getString("dyn_sb_key", "");
            if (u != null && u.startsWith("https://") && u.contains(".supabase.co")) {
                OTA_SB_URL = u;
                ChanwanPushService.SUPABASE_URL = u;
                ChanwanCoupleWidgetProvider.SUPABASE_URL = u;
            }
            if (k != null && k.length() >= 24) {
                OTA_SB_KEY = k;
                ChanwanPushService.SUPABASE_KEY = k;
                ChanwanCoupleWidgetProvider.SUPABASE_KEY = k;
            }
        } catch (Exception ignored) {}
    }
    private volatile boolean mediaUploadInProgress = false;
    private volatile boolean wasPausedSinceLastFocus = true;
    private volatile long lastTransientFocusLostUptimeMs = 0L;
    private PowerManager.WakeLock mediaUploadWakeLock = null;
    private WifiManager.WifiLock mediaUploadWifiLock = null;
    private final Runnable mediaUploadTimeoutReleaseTask = () -> setMediaUploadActiveOnUi(false);
    private static volatile long sLastFgNudgeMs = 0L;
    private static volatile byte[] sCachedBestHtmlBytes = null;
    private static volatile int sCachedBestHtmlVer = 0;
    private static volatile long sLastOtaCheckMs = 0L;
    private static volatile boolean sSilentApkDownloadBusy = false;
    private static volatile long sLastPromptedAutoApkVer = 0L;
    private final Runnable periodicFgAutoOtaTask = new Runnable() {
        @Override
        public void run() {
            try {
                if (isAppInForeground && isDeviceUnlockedAndInteractive()) {
                    boolean autoOn = getSharedPreferences("cw_prefs", MODE_PRIVATE).getBoolean("auto_update_enabled", true);
                    if (autoOn) {
                        maybeTriggerForegroundOtaCheck();
                    }
                    uiHandler.postDelayed(this, 90000L);
                }
            } catch (Throwable ignored) {}
        }
    };
    private static final int FILE_CHOOSER_REQ = 1001;
    private static final int PERM_REQ = 1002;
    private static final int MIC_PERM_REQ = 1003;
    private static final int CAM_PERM_FOR_CAPTURE_REQ = 1004;
    private static final int SPEECH_REC_INTENT_REQ = 1005;

    public static volatile boolean isAppInForeground = false;
    private static volatile MainActivity activeInstance = null;

    private volatile boolean peakHzLockedForSession = false;
    private static java.lang.reflect.Method sSetRequestedFrameRateMethod = null;
    private static boolean sFrameRateMethodResolved = false;
    private static final java.util.concurrent.ExecutorService BRIDGE_BG_EXEC = java.util.concurrent.Executors.newSingleThreadExecutor();
    private FrameLayout rootLayout;
    private WebView webView;
    private FrameLayout splashOverlay;
    private View customVideoFsView = null;
    private WebChromeClient.CustomViewCallback customVideoFsCallback = null;

    private volatile String pendingSharedPayloadJson = null;
    private ValueCallback<Uri[]> filePathCallback;
    private volatile boolean fileChooserInFlight = false;
    private volatile long fileChooserOpenedAtMs = 0L;
    private Uri pendingCapturePhotoUri = null;
    private Uri pendingCaptureVideoUri = null;
    private volatile int pendingDirectCaptureMode = 0;
    private volatile long pendingDirectCaptureTs = 0L;
    private boolean waitingCapturePermGrant = false;
    private File pendingInstallApkAfterPerm = null;
    private boolean pendingCaptureIsVideo = false;
    private PermissionRequest pendingWebPermReq;
    private boolean waitingSettingsMicReturn = false;
    private boolean openDialogAfterPermGrant = false;

    private static final java.util.concurrent.ExecutorService VOICE_STOP_EXEC = java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile MediaRecorder nativeRecorder = null;
    private volatile File nativeRecFile = null;
    private volatile boolean nativeHoldToTalkArmed = false;
    private volatile long nativeRecStartedAtMs = 0L;
    private volatile long nativeRecPausedAtMs = 0L;
    private volatile SpeechRecognizer nativeSpeechRecognizer = null;
    private volatile long speechGeneration235 = 0L;
    private volatile String activeSpeechTargetId = "";
    private volatile String pendingSpeechLangAfterPerm = "";
    private volatile String pendingSpeechTargetAfterPerm = "";
    private volatile boolean waitingSpeechPermGrant = false;
    private volatile boolean speechFallbackLaunched = false;
    private TextToSpeech nativeTts = null;
    private volatile boolean nativeTtsReady = false;
    private TextToSpeech googleTts = null;
    private volatile boolean googleTtsReady = false;
    private volatile boolean jsBootHealthy = false;
    private volatile boolean loadedFromOtaFile = false;
    private volatile boolean useBundledAssets = false;
    private long nativeDialogStartMs = 0L;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private Runnable dialogTimerRunnable = null;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        activeInstance = this;
        installNativeBgCrashShield();
        updateForegroundState(isDeviceUnlockedAndInteractive() && hasWindowFocus());

        rootLayout = new FrameLayout(this);
        FrameLayout root = rootLayout;
        SharedPreferences bootPrefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
        applySavedSbPrefs173(bootPrefs);
        bootPrefs.edit().remove("native_fullscreen").apply();
        String savedBootTheme = bootPrefs.getString("widget_theme_id",bootPrefs.getString("widget_theme", "baby-pink"));
        boolean isBootDark = "velvet-dusk".equals(savedBootTheme) || "rose-noir".equals(savedBootTheme)
                || "pure-obsidian".equals(savedBootTheme) || "imperial-violet".equals(savedBootTheme)
                || "midnight-black".equals(savedBootTheme) || "midnight-navy".equals(savedBootTheme);
        String bootBgHex = "#FFF5F8";
        if ("cw-glass0".equals(savedBootTheme)) {bootBgHex="#fff6f4"; isBootDark=false;} else if ("cw-glass1".equals(savedBootTheme)) {bootBgHex="#21121c"; isBootDark=true;} else if ("cw-glass2".equals(savedBootTheme)) {bootBgHex="#fff7ee"; isBootDark=false;} else if ("cw-glass3".equals(savedBootTheme)) {bootBgHex="#211413"; isBootDark=true;} else if ("cw-glass4".equals(savedBootTheme)) {bootBgHex="#f9f6ff"; isBootDark=false;} else if ("cw-glass5".equals(savedBootTheme)) {bootBgHex="#160f2a"; isBootDark=true;} else if ("cw-glass6".equals(savedBootTheme)) {bootBgHex="#f2f6ff"; isBootDark=false;} else if ("cw-glass7".equals(savedBootTheme)) {bootBgHex="#100f29"; isBootDark=true;} else if ("cw-glass8".equals(savedBootTheme)) {bootBgHex="#fcfaf6"; isBootDark=false;} else if ("cw-glass9".equals(savedBootTheme)) {bootBgHex="#18171c"; isBootDark=true;} else if ("coral-pink".equals(savedBootTheme)) bootBgHex = "#FFF4F1";
        else if ("pastel-royal".equals(savedBootTheme)) bootBgHex = "#F9EAF6";
        else if ("pastel-lavender".equals(savedBootTheme)) bootBgHex = "#F5F0FF";
        else if ("violet-bloom".equals(savedBootTheme)) bootBgHex = "#FDF2F8";
        else if ("pastel-blue".equals(savedBootTheme)) bootBgHex = "#F0F7FF";
        else if ("velvet-dusk".equals(savedBootTheme)) bootBgHex = "#130F21";
        else if ("rose-noir".equals(savedBootTheme)) bootBgHex = "#160E16";
        else if ("pure-obsidian".equals(savedBootTheme)) bootBgHex = "#07080B";
        else if ("imperial-violet".equals(savedBootTheme)) bootBgHex = "#120B20";
        else if ("midnight-black".equals(savedBootTheme)) bootBgHex = "#0D0E12";
        else if ("midnight-navy".equals(savedBootTheme)) bootBgHex = "#0A1020";
        final int bootBgColor = Color.parseColor(bootBgHex);
        final int bootSplashTextColor = isBootDark ? Color.parseColor("#F5EEFF") : Color.parseColor("#9D3B68");
        try {
            android.view.Window wBoot219 = getWindow();
            wBoot219.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(bootBgColor));
            wBoot219.getDecorView().setBackgroundColor(bootBgColor);
            if (Build.VERSION.SDK_INT >= 21) {
                wBoot219.setStatusBarColor(bootBgColor);
                wBoot219.setNavigationBarColor(bootBgColor);
                applySystemBarAppearance233(bootBgColor, isBootDark);
            }
        } catch (Throwable ignored) {}
        root.setBackgroundColor(bootBgColor);
        root.setFitsSystemWindows(false);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (insets == null) return null;
            boolean fsNow = customVideoFsView != null;
            if (Build.VERSION.SDK_INT >= 30) {
                int sysL = fsNow ? 0 : insets.getInsets(WindowInsets.Type.systemBars()).left;
                int sysT = fsNow ? 0 : insets.getInsets(WindowInsets.Type.systemBars()).top;
                int sysR = fsNow ? 0 : insets.getInsets(WindowInsets.Type.systemBars()).right;
                int sysB = fsNow ? 0 : insets.getInsets(WindowInsets.Type.systemBars()).bottom;
                int imeB = fsNow ? 0 : insets.getInsets(WindowInsets.Type.ime()).bottom;
                int padB = Math.max(sysB, imeB);
                if (sysL != lastInsetL173 || sysT != lastInsetT173 || sysR != lastInsetR173 || padB != lastInsetB173) {
                    lastInsetL173 = sysL; lastInsetT173 = sysT; lastInsetR173 = sysR; lastInsetB173 = padB;
                    v.setPadding(sysL, sysT, sysR, padB);
                }
                return insets;
            }
            int legL = fsNow ? 0 : insets.getSystemWindowInsetLeft();
            int legT = fsNow ? 0 : insets.getSystemWindowInsetTop();
            int legR = fsNow ? 0 : insets.getSystemWindowInsetRight();
            int legB = fsNow ? 0 : insets.getSystemWindowInsetBottom();
            if (legL != lastInsetL173 || legT != lastInsetT173 || legR != lastInsetR173 || legB != lastInsetB173) {
                lastInsetL173 = legL; lastInsetT173 = legT; lastInsetR173 = legR; lastInsetB173 = legB;
                v.setPadding(legL, legT, legR, legB);
            }
            return insets.consumeSystemWindowInsets();
        });
        if (sCachedBestHtmlBytes == null) {
            prewarmBestHtmlBytesInMemory();
        }
        webView = new BgUploadSafeWebView(this);
        webView.postDelayed(() -> {
            try {
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null && webView != null) imm.isActive(webView);
            } catch (Exception ignored) {}
        }, 220L);
        try { getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED); } catch (Throwable ignored) {}
        enableHighRefreshRateDisplay();
        webView.setBackgroundColor(bootBgColor);
        webView.setLayerType(View.LAYER_TYPE_NONE, null);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                webView.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
            } catch (Throwable ignored) {}
        }
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        splashOverlay = new FrameLayout(this);
        splashOverlay.setBackgroundColor(bootBgColor);
        TextView splashText = new TextView(this);
        splashText.setText("✨ 灿完时光 ✨");
        splashText.setTextColor(bootSplashTextColor);
        splashText.setTextSize(22f);
        splashText.setGravity(Gravity.CENTER);
        splashOverlay.addView(splashText, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        root.addView(splashOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(root);
        root.post(this::enableHighRefreshRateDisplay);

        CookieManager.getInstance().setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                ServiceWorkerController swCtrl = ServiceWorkerController.getInstance();
                swCtrl.getServiceWorkerWebSettings().setAllowContentAccess(true);
                swCtrl.getServiceWorkerWebSettings().setAllowFileAccess(true);
                swCtrl.setServiceWorkerClient(new ServiceWorkerClient() {
                    @Override
                    public WebResourceResponse shouldInterceptRequest(WebResourceRequest request) {
                        return interceptChanwanWebRequest(request);
                    }
                });
            } catch (Exception ignored) {}
        }

        // One-time HTTP disk cache purge on APK version upgrade (keeps 100% of localStorage & IndexedDB intact!)
        SharedPreferences initPrefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
        if (initPrefs.getInt("last_apk_ver", 0) != APK_BUILD_VER) {
            try { webView.clearCache(true); } catch (Exception ignored) {}
            try {
                File oldOta = new File(getFilesDir(), "ota_latest_index.html");
                if (oldOta.exists()) oldOta.delete();
                sCachedBestHtmlBytes = null;
                sCachedBestHtmlVer = 0;
            } catch (Exception ignored) {}
            initPrefs.edit().putInt("last_apk_ver", APK_BUILD_VER).putLong("last_wv_junk_sweep_ms", System.currentTimeMillis()).apply();
            BRIDGE_BG_EXEC.execute(() -> autoSweepWebViewDiskJunkInternal(true));
        } else {
            long lastSwp = initPrefs.getLong("last_wv_junk_sweep_ms", 0L);
            if (System.currentTimeMillis() - lastSwp > 21600000L) {
                initPrefs.edit().putLong("last_wv_junk_sweep_ms", System.currentTimeMillis()).apply();
                BRIDGE_BG_EXEC.execute(() -> autoSweepWebViewDiskJunkInternal(false));
            }
        }

        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowContentAccess(true);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);
        ws.setTextZoom(100);
        ws.setMediaPlaybackRequiresUserGesture(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try { ws.setOffscreenPreRaster(false); } catch (Throwable ignored) {}
        }
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            if (url == null) return;
            if (url.contains(".apk")) {
                downloadAndInstallApkInApp(url);
            } else if (url.startsWith("data:")) {
                String tmpName = "chanwan_" + System.currentTimeMillis();
                if (mimeType != null && mimeType.contains("json")) tmpName += ".json";
                else if (mimeType != null && mimeType.contains("mp4")) tmpName += ".mp4";
                final String finalName = tmpName;
                final String finalDataUrl = url;
                BRIDGE_BG_EXEC.execute(() -> {
                    try { new NativeBridge().saveDataUrlToDownloads(finalDataUrl, finalName); } catch (Throwable ignored) {}
                });
            } else if (url.startsWith("blob:")) {
                final String safeBlob = url.replace("\\", "\\\\").replace("'", "\\'");
                final String extGuess = (mimeType != null && mimeType.contains("json")) ? ".json" : ((mimeType != null && mimeType.contains("video")) ? ".mp4" : ((mimeType != null && mimeType.contains("image")) ? ".jpg" : ".bin"));
                final String fName = "chanwan_" + System.currentTimeMillis() + extGuess;
                if (webView != null) {
                    webView.evaluateJavascript("(function(){fetch('" + safeBlob + "').then(function(r){return r.blob();}).then(function(b){var fr=new FileReader();fr.onload=function(){if(window.ChanwanNative&&window.ChanwanNative.saveDataUrlToDownloads)window.ChanwanNative.saveDataUrlToDownloads(String(fr.result||''),'" + fName + "');};fr.readAsDataURL(b);}).catch(function(){});})();", null);
                }
            } else {
                openUrlExternally(url);
            }
        });

        webView.addJavascriptInterface(new NativeBridge(), "ChanwanNative");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                if (request != null && request.getUrl() != null) {
                    String uStr = request.getUrl().toString();
                    if (uStr.contains(".apk")) {
                        downloadAndInstallApkInApp(uStr);
                        return true;
                    }
                }
                return false;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return interceptChanwanWebRequest(request);
            }

            @Override
            public void onPageCommitVisible(WebView view, String url) {
                super.onPageCommitVisible(view, url);
                if (jsBootHealthy) dismissSplashOverlayFast();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (jsBootHealthy) dismissSplashOverlayFast();
                else uiHandler.postDelayed(MainActivity.this::dismissSplashOverlayFast, 260L);
                String inject = "(function(){try{var wantSw='chanwan-sw-royal-v1222';var hasOldSw=!!(navigator.serviceWorker&&navigator.serviceWorker.controller);var isOlderSw=!!(window.RUNNING_SW_VER&&window.RUNNING_SW_VER!==wantSw&&(typeof window.__scoreChanwanVersion==='function'?window.__scoreChanwanVersion(window.RUNNING_SW_VER)<window.__scoreChanwanVersion(wantSw):true));if(isOlderSw){if(!sessionStorage.getItem('cw_apk_sw_purged_788')){sessionStorage.setItem('cw_apk_sw_purged_788','1');Promise.all([navigator.serviceWorker?navigator.serviceWorker.getRegistrations().then(function(rs){return Promise.all(rs.map(function(rg){return rg.unregister();}));}):Promise.resolve(),window.caches?caches.keys().then(function(ks){return Promise.all(ks.map(function(k){return caches.delete(k);}));}):Promise.resolve()]).then(function(){location.replace(location.pathname+'?_apk_fresh=690_'+Date.now());});return;}}var expR=(localStorage.getItem('cw_user_explicit_role_v58')||'').trim();var isJcDev=/Huawei|HarmonyOS|ArkWeb|HONOR|HMSCore|HUAWEI|ZhuoYiTong/i.test(navigator.userAgent||'')||(/^zh/i.test(navigator.language||'')&&!/^ko/i.test(navigator.language||''));var r=(expR==='suwan'||expR==='jingchan')?expR:(isJcDev?'jingchan':(localStorage.getItem('cw_my_role')||'').trim());var e2Rm=(localStorage.getItem('cw_e2ee_room_v1')||'').trim();var rm=e2Rm||(localStorage.getItem('cw_fast_sync_room')||'').trim();if(!r||!rm||isJcDev&&!expR){var rawC=localStorage.getItem('chanwan_shiguang_v6_core')||localStorage.getItem('chanwan_shiguang_core_v1')||'';var mR=rawC.match(/\"myRole\"\\s*:\\s*\"(suwan|jingchan)\"/);var mRm=rawC.match(/\"cloudSyncRoom\"\\s*:\\s*\"([^\"]+)\"/);r=(expR==='suwan'||expR==='jingchan')?expR:(isJcDev?'jingchan':(r||(mR&&mR[1])||'suwan'));rm=rm||(mRm&&mRm[1])||'chanwan-suwan-jingchan-live2026';try{localStorage.setItem('cw_my_role',r);localStorage.setItem('cw_fast_sync_room',rm);}catch(_e){}}var dcid=(localStorage.getItem('chanwan_sync_device_id_v1')||'').trim();if(window.ChanwanNative){if(dcid&&window.ChanwanNative.setDeviceClientId)window.ChanwanNative.setDeviceClientId(dcid);if(r)window.ChanwanNative.setRole(r);if(rm&&window.ChanwanNative.setRoom)window.ChanwanNative.setRoom(rm);}}catch(e){}})();";
                view.evaluateJavascript(inject, null);
                handleNotificationOpenIntent(getIntent());
                handleIncomingShareIntent(getIntent());
                if (pendingSharedPayloadJson != null) {
                    view.postDelayed(() -> {
                        try { view.evaluateJavascript("if(typeof window.__consumeNativeShareIfAny==='function')window.__consumeNativeShareIfAny();", null); } catch (Exception ignored) {}
                    }, 280);
                }
                if (loadedFromOtaFile && !jsBootHealthy) {
                    uiHandler.postDelayed(() -> {
                        if (loadedFromOtaFile && !jsBootHealthy) {
                            rollbackBrokenOtaImmediately();
                        }
                    }, 3500L);
                }
            }

            @android.annotation.TargetApi(Build.VERSION_CODES.O)
            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                uiHandler.post(() -> {
                    try {
                        recreate();
                    } catch (Throwable ignored) {}
                });
                return true;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                String[] accepts = (params != null && params.getAcceptTypes() != null) ? params.getAcceptTypes() : new String[0];
                String joined = "";
                for (String a : accepts) { if (a != null) joined += a.toLowerCase() + ","; }

                // NEVER open Samsung's empty '최근/항목 없음' audio file picker! Launch built-in Native Voice Recorder Dialog instead!
                if (joined.contains("audio")) {
                    if (callback != null) callback.onReceiveValue(null);
                    runOnUiThread(() -> launchBuiltInVoiceRecorderDialog());
                    return true;
                }

                if (filePathCallback != null) {
                    try { filePathCallback.onReceiveValue(null); } catch (Throwable ignoredCb) {}
                }
                filePathCallback = callback;
                fileChooserInFlight = true;
                fileChooserOpenedAtMs = System.currentTimeMillis();
                pendingCapturePhotoUri = null;
                pendingCaptureVideoUri = null;

                int forcedMode = ((System.currentTimeMillis() - pendingDirectCaptureTs) < 4000L) ? pendingDirectCaptureMode : 0;
                pendingDirectCaptureMode = 0;
                boolean isDirectCapture = (forcedMode > 0) || (params != null && params.isCaptureEnabled());
                boolean wantVideo = (forcedMode == 2) || (forcedMode == 0 && joined.contains("video") && !joined.contains("image"));

                if (isDirectCapture) {
                    if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                        pendingCaptureIsVideo = wantVideo;
                        waitingCapturePermGrant = true;
                        requestPermissions(new String[]{Manifest.permission.CAMERA}, CAM_PERM_FOR_CAPTURE_REQ);
                        return true;
                    }
                    return launchDirectCameraCapture(wantVideo);
                }

                try {
                    boolean allowMulti = params != null && params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE;
                    Intent getIntent = new Intent(Intent.ACTION_GET_CONTENT);
                    getIntent.addCategory(Intent.CATEGORY_OPENABLE);
                    if (joined.contains("image") && joined.contains("video")) {
                        getIntent.setType("*/*");
                        getIntent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
                    } else if (joined.contains("image")) {
                        getIntent.setType("image/*");
                    } else if (joined.contains("video")) {
                        getIntent.setType("video/*");
                    } else if (joined.contains("json")) {
                        getIntent.setType("application/json");
                    } else {
                        getIntent.setType("*/*");
                    }
                    if (allowMulti) {
                        getIntent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    }

                    getSharedPreferences("cw_prefs", MODE_PRIVATE).edit()
                            .remove("pending_cam_prov_seg_v108")
                            .remove("pending_cam_cache_fn_v108")
                            .apply();
                    try {
                        startActivityForResult(getIntent, FILE_CHOOSER_REQ);
                    } catch (Exception directGalleryErr) {
                        startActivityForResult(Intent.createChooser(getIntent, "사진 · 동영상 선택"), FILE_CHOOSER_REQ);
                    }
                } catch (Exception e) {
                    if (filePathCallback != null) {
                        filePathCallback.onReceiveValue(null);
                        filePathCallback = null;
                    }
                    return false;
                }
                return true;
            }

            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    boolean needsMic = false;
                    for (String res : request.getResources()) {
                        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(res)) {
                            needsMic = true;
                            break;
                        }
                    }
                    if (needsMic && Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        pendingWebPermReq = request;
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERM_REQ);
                    } else {
                        try { request.grant(request.getResources()); } catch (Exception ignored) {}
                    }
                });
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customVideoFsView != null) {
                    if (callback != null) callback.onCustomViewHidden();
                    return;
                }
                customVideoFsView = view;
                customVideoFsCallback = callback;
                if (rootLayout != null && view != null) {
                    view.setBackgroundColor(Color.BLACK);
                    rootLayout.addView(view, new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT));
                    if (webView != null) webView.setVisibility(View.INVISIBLE);
                }
                applyImmersiveSystemUi(true);
            }

            @Override
            public void onHideCustomView() {
                exitCustomVideoFullscreen();
            }

            @Override
            public boolean onConsoleMessage(android.webkit.ConsoleMessage cm) {
                try {
                    if (cm != null && loadedFromOtaFile && !jsBootHealthy
                            && cm.messageLevel() == android.webkit.ConsoleMessage.MessageLevel.ERROR) {
                        String msg = cm.message();
                        if (msg != null && (msg.contains("SyntaxError") || msg.contains("Unexpected token") || msg.contains("Unexpected end of input"))) {
                            uiHandler.post(() -> rollbackBrokenOtaImmediately());
                        }
                    }
                } catch (Throwable ignoredCm) {}
                return super.onConsoleMessage(cm);
            }

            @Override
            public boolean onJsAlert(WebView view, String url, String message, final JsResult result) {
                if (isFinishing() || isDestroyed()) { if (result != null) result.cancel(); return true; }
                final java.util.concurrent.atomic.AtomicBoolean settled = new java.util.concurrent.atomic.AtomicBoolean(false);
                try {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("灿完时光")
                            .setMessage(message != null ? message : "")
                            .setPositiveButton("확인", (d, w) -> { if (settled.compareAndSet(false, true) && result != null) result.confirm(); })
                            .setOnCancelListener(d -> { if (settled.compareAndSet(false, true) && result != null) result.cancel(); })
                            .setOnDismissListener(d -> { if (settled.compareAndSet(false, true) && result != null) result.cancel(); })
                            .show();
                } catch (Throwable t) {
                    if (settled.compareAndSet(false, true) && result != null) result.cancel();
                }
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, final JsResult result) {
                if (isFinishing() || isDestroyed()) { if (result != null) result.cancel(); return true; }
                final java.util.concurrent.atomic.AtomicBoolean settled = new java.util.concurrent.atomic.AtomicBoolean(false);
                try {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("灿完时光")
                            .setMessage(message != null ? message : "")
                            .setPositiveButton("확인", (d, w) -> { if (settled.compareAndSet(false, true) && result != null) result.confirm(); })
                            .setNegativeButton("취소", (d, w) -> { if (settled.compareAndSet(false, true) && result != null) result.cancel(); })
                            .setOnCancelListener(d -> { if (settled.compareAndSet(false, true) && result != null) result.cancel(); })
                            .setOnDismissListener(d -> { if (settled.compareAndSet(false, true) && result != null) result.cancel(); })
                            .show();
                } catch (Throwable t) {
                    if (settled.compareAndSet(false, true) && result != null) result.cancel();
                }
                return true;
            }

            @Override
            public boolean onJsPrompt(WebView view, String url, String message, String defaultValue, final JsPromptResult result) {
                if (isFinishing() || isDestroyed()) { if (result != null) result.cancel(); return true; }
                final java.util.concurrent.atomic.AtomicBoolean settled = new java.util.concurrent.atomic.AtomicBoolean(false);
                try {
                    final EditText input = new EditText(MainActivity.this);
                    input.setSingleLine(true);
                    if (defaultValue != null) {
                        input.setText(defaultValue);
                        input.setSelection(defaultValue.length());
                    }
                    int pad = (int) (18 * getResources().getDisplayMetrics().density);
                    FrameLayout wrap = new FrameLayout(MainActivity.this);
                    wrap.setPadding(pad, pad / 2, pad, 0);
                    wrap.addView(input);
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("灿完时光")
                            .setMessage(message != null ? message : "")
                            .setView(wrap)
                            .setPositiveButton("확인", (d, w) -> { if (settled.compareAndSet(false, true) && result != null) result.confirm(input.getText() != null ? input.getText().toString() : ""); })
                            .setNegativeButton("취소", (d, w) -> { if (settled.compareAndSet(false, true) && result != null) result.cancel(); })
                            .setOnCancelListener(d -> { if (settled.compareAndSet(false, true) && result != null) result.cancel(); })
                            .setOnDismissListener(d -> { if (settled.compareAndSet(false, true) && result != null) result.cancel(); })
                            .show();
                } catch (Throwable t) {
                    if (settled.compareAndSet(false, true) && result != null) result.cancel();
                }
                return true;
            }
        });


        uiHandler.postDelayed(() -> BRIDGE_BG_EXEC.execute(this::initNativeTtsEngine), 2800L);

        Intent launchIntent = getIntent();
        boolean launchedFromNotif = launchIntent != null && launchIntent.getBooleanExtra("from_notif", false);
        int verTag = sCachedBestHtmlVer > 0 ? sCachedBestHtmlVer : MIN_BUNDLED_PRIME_SCORE;
        String startUrl = launchedFromNotif
                ? (APP_URL + "?tab=translator&ver=" + verTag)
                : (APP_URL + "?ver=" + verTag);
        webView.loadUrl(startUrl);
        uiHandler.postDelayed(this::dismissSplashOverlayFast, 1200L);
        uiHandler.postDelayed(() -> {
            startPushService();
            requestRuntimePermissions();
        }, 520L);
    }

    private void dismissSplashOverlayFast() {
        if (splashOverlay != null && splashOverlay.getVisibility() == View.VISIBLE) {
            splashOverlay.animate().alpha(0f).setDuration(60L).withEndAction(() -> {
                if (splashOverlay != null) splashOverlay.setVisibility(View.GONE);
            }).start();
        }
    }

    private void rollbackBrokenOtaImmediately() {
        if (!loadedFromOtaFile || jsBootHealthy) return;
        loadedFromOtaFile = false;
        sCachedBestHtmlBytes = null;
        sCachedBestHtmlVer = 0;
        try {
            File badOta = new File(getFilesDir(), "ota_latest_index.html");
            if (badOta.exists()) badOta.delete();
        } catch (Throwable ignored) {}
        if (webView != null) {
            try { webView.reload(); } catch (Throwable ignored) {}
        }
    }

    private void prewarmBestHtmlBytesInMemory() {
        synchronized (HTML_PREWARM_LOCK) {
        try {
            if (sCachedBestHtmlBytes != null && sCachedBestHtmlVer > 0) return;
            byte[] bundledBytes = readAssetBytes("index.html");
            int bestVer = extractPrimeVer(bundledBytes);
            byte[] bestBytes = bundledBytes;
            File otaFile = new File(getFilesDir(), "ota_latest_index.html");
            if (otaFile.exists() && otaFile.length() > 100000) {
                try (InputStream fis = new FileInputStream(otaFile);
                     ByteArrayOutputStream fbos = new ByteArrayOutputStream()) {
                    byte[] fbuf = new byte[16384];
                    int fn;
                    while ((fn = fis.read(fbuf)) != -1) fbos.write(fbuf, 0, fn);
                    byte[] otaBytes = fbos.toByteArray();
                    int otaVer = extractPrimeVer(otaBytes);
                    String tailChk = (otaBytes != null && otaBytes.length > 200)
                            ? new String(otaBytes, otaBytes.length - 180, 180, "UTF-8") : "";
                    if (otaBytes != null && tailChk.contains("</html>") && otaVer > bestVer && otaVer >= MIN_BUNDLED_PRIME_SCORE) {
                        bestBytes = otaBytes;
                        bestVer = otaVer;
                        loadedFromOtaFile = true;
                    }
                } catch (Exception ignored) {}
            }
            if (bestBytes != null && bestVer > 0 && sCachedBestHtmlBytes == null) {
                sCachedBestHtmlBytes = bestBytes;
                sCachedBestHtmlVer = bestVer;
            }
        } catch (Throwable ignored) {}
        }
    }

    

            private String guessMime(String name) {
                if (name.endsWith(".html")) return "text/html";
                if (name.endsWith(".js")) return "application/javascript";
                if (name.endsWith(".json")) return "application/json";
                if (name.endsWith(".png")) return "image/png";
                return "application/octet-stream";
            }

            private byte[] readAssetBytes(String assetName) {
                InputStream is = null;
                try {
                    is = getAssets().open("www/" + assetName);
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
                    return bos.toByteArray();
                } catch (Exception e) {
                    return null;
                } finally {
                    if (is != null) { try { is.close(); } catch (Exception ignored) {} }
                }
            }

            private byte[] fetchHtmlBytes(String urlStr, int connTimeout, int readTimeout) {
                return fetchHtmlBytesStatic(urlStr, connTimeout, readTimeout);
            }

            private byte[] fetchSmallBytes(String urlStr, int connTimeout, int readTimeout) {
                HttpURLConnection conn = null;
                try {
                    URL netUrl = new URL(urlStr);
                    conn = (HttpURLConnection) netUrl.openConnection();
                    conn.setConnectTimeout(connTimeout);
                    conn.setReadTimeout(readTimeout);
                    conn.setRequestProperty("Cache-Control", "no-cache, no-store");
                    if (conn.getResponseCode() == 200) {
                        InputStream in = conn.getInputStream();
                        ByteArrayOutputStream bos = new ByteArrayOutputStream();
                        byte[] buf = new byte[4096];
                        int n;
                        int total = 0;
                        while ((n = in.read(buf)) != -1) {
                            bos.write(buf, 0, n);
                            total += n;
                            if (total > 65536) break;
                        }
                        return bos.toByteArray();
                    }
                } catch (Exception ignored) {
                } finally {
                    if (conn != null) { try { conn.disconnect(); } catch (Exception ignored) {} }
                }
                return null;
            }

            private int scanAsciiMarkerVer(byte[] bytes, byte[] pat) {
                if (bytes == null || pat == null || bytes.length <= pat.length) return 0;
                int limit = bytes.length - pat.length;
                for (int i = 0; i < limit; i++) {
                    if (bytes[i] != pat[0]) continue;
                    boolean match = true;
                    for (int j = 1; j < pat.length; j++) {
                        if (bytes[i + j] != pat[j]) {
                            match = false;
                            break;
                        }
                    }
                    if (match) {
                        int p = i + pat.length;
                        int num = 0;
                        boolean found = false;
                        while (p < bytes.length) {
                            int b = bytes[p] & 0xFF;
                            if (b >= '0' && b <= '9') {
                                num = num * 10 + (b - '0');
                                found = true;
                                p++;
                            } else {
                                break;
                            }
                        }
                        if (found) return num;
                    }
                }
                return 0;
            }

            private int extractPrimeVer(byte[] bytes) {
                if (bytes == null || bytes.length == 0) return 0;
                try {
                    int royalSwVer = scanAsciiMarkerVer(bytes, "chanwan-sw-royal-v".getBytes("UTF-8"));
                    if (royalSwVer > 0) {
                        int rNum = (royalSwVer >= 1000) ? (royalSwVer - 1000) : royalSwVer;
                        return 30000 + Math.max(1, rNum) * 100;
                    }
                    byte[] royalUtf8Marker = new byte[]{'R','o','y','a','l',' ',(byte)0xC2,(byte)0xB7,' ','v'};
                    int royalHtmlVer = scanAsciiMarkerVer(bytes, royalUtf8Marker);
                    if (royalHtmlVer > 0) return 30000 + royalHtmlVer * 100;
                    int newSwBuild = scanAsciiMarkerVer(bytes, "chanwan-sw-prime-v1b".getBytes("UTF-8"));
                    if (newSwBuild > 0) return 10100 + newSwBuild;
                    int newSwVer = scanAsciiMarkerVer(bytes, "chanwan-sw-prime-v".getBytes("UTF-8"));
                    if (newSwVer > 0) return 10000 + newSwVer * 100;
                    byte[] newUtf8Marker = new byte[]{'P','r','i','m','e',' ',(byte)0xC2,(byte)0xB7,' ','v'};
                    int newHtmlVer = scanAsciiMarkerVer(bytes, newUtf8Marker);
                    if (newHtmlVer > 0) return 10000 + newHtmlVer * 100;
                    int swVer = scanAsciiMarkerVer(bytes, "chanwan-sw-prime4-v".getBytes("UTF-8"));
                    if (swVer > 0) return swVer;
                    byte[] utf8Marker = new byte[]{'P','r','i','m','e',' ','4',' ',(byte)0xC2,(byte)0xB7,' ','v'};
                    return scanAsciiMarkerVer(bytes, utf8Marker);
                } catch (Exception e) {
                    return 0;
                }
            }

            private WebResourceResponse openAssetResp(String assetName) {
                try {
                    InputStream is = getAssets().open("www/" + assetName);
                    String mime = guessMime(assetName);
                    String enc = (mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json")) ? "UTF-8" : null;
                    return new WebResourceResponse(mime, enc, is);
                } catch (Exception e) {
                    return null;
                }
            }

            
    private WebResourceResponse interceptChanwanWebRequest(WebResourceRequest request) {
                if (request == null || !"GET".equalsIgnoreCase(request.getMethod())) return null;
                Uri u = request.getUrl();
                if (u != null && "cw-media-cache.chanwan.local".equalsIgnoreCase(u.getHost())) {
                    String rawSeg216 = u.getLastPathSegment();
                    if (rawSeg216 != null && !rawSeg216.isEmpty()) {
                        String safeSeg216 = rawSeg216.replaceAll("[^a-zA-Z0-9._-]", "");
                        File binF216 = new File(new File(getFilesDir(), "cw_media_bin_v216"), safeSeg216);
                        if (binF216.exists() && binF216.length() > 16L) {
                            try {
                                binF216.setLastModified(System.currentTimeMillis());
                                Map<String, String> hdrs216 = new HashMap<String, String>();
                                hdrs216.put("Access-Control-Allow-Origin", "*");
                                hdrs216.put("Cache-Control", "public, max-age=31536000, immutable");
                                String mime216 = "image/jpeg";
                                if (safeSeg216.endsWith(".png")) mime216 = "image/png";
                                else if (safeSeg216.endsWith(".webp")) mime216 = "image/webp";
                                else if (safeSeg216.endsWith(".gif")) mime216 = "image/gif";
                                else if (safeSeg216.endsWith(".mp4")) mime216 = "video/mp4";
                                else if (safeSeg216.endsWith(".m4a")) mime216 = "audio/mp4";
                                return new WebResourceResponse(mime216, null, 200, "OK", hdrs216, new FileInputStream(binF216));
                            } catch (Throwable ignoredMediaStream216) {}
                        }
                    }
                    return null;
                }
                if (u != null && "cw-local-cam.chanwan.local".equalsIgnoreCase(u.getHost())) {
                    String rawSeg = u.getLastPathSegment();
                    if (rawSeg != null && rawSeg.startsWith("cw_cam_") && (rawSeg.endsWith(".mp4") || rawSeg.endsWith(".jpg"))) {
                        String safeSeg = rawSeg.replaceAll("[^a-zA-Z0-9._-]", "");
                        File camF = new File(getCacheDir(), safeSeg);
                        if (camF.exists() && camF.length() > 0L) {
                            try {
                                Map<String, String> hdrs = new HashMap<String, String>();
                                hdrs.put("Access-Control-Allow-Origin", "*");
                                hdrs.put("Cache-Control", "no-store");
                                String mime = safeSeg.endsWith(".mp4") ? "video/mp4" : "image/jpeg";
                                return new WebResourceResponse(mime, null, 200, "OK", hdrs, new FileInputStream(camF));
                            } catch (Throwable ignoredCamStream) {}
                        }
                    }
                    return null;
                }
                if (u != null && "res.wx.qq.com".equalsIgnoreCase(u.getHost())) {
                    String wxPath = u.getPath();
                    if (wxPath != null && wxPath.startsWith("/t/wx_fed/we-emoji/") && wxPath.endsWith(".png")) {
                        try {
                            File wxDir = new File(getFilesDir(), "wx_emoji_v1");
                            if (!wxDir.exists()) wxDir.mkdirs();
                            String safeKey = wxPath.substring("/t/wx_fed/we-emoji/".length()).replaceAll("[^a-zA-Z0-9._-]", "_");
                            File cachedPng = new File(wxDir, safeKey);
                            if (cachedPng.exists() && cachedPng.length() > 64) {
                                return new WebResourceResponse("image/png", null, new FileInputStream(cachedPng));
                            }
                            HttpURLConnection conn = (HttpURLConnection) new URL(u.toString()).openConnection();
                            conn.setConnectTimeout(3500);
                            conn.setReadTimeout(3500);
                            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36");
                            conn.setRequestProperty("Accept", "image/png,image/*,*/*;q=0.8");
                            if (conn.getResponseCode() == 200) {
                                InputStream in = conn.getInputStream();
                                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                                byte[] buf = new byte[8192];
                                int r;
                                while ((r = in.read(buf)) != -1) bos.write(buf, 0, r);
                                in.close();
                                conn.disconnect();
                                byte[] pngBytes = bos.toByteArray();
                                if (pngBytes.length > 64) {
                                    File tmp = new File(wxDir, safeKey + ".tmp");
                                    FileOutputStream fos = new FileOutputStream(tmp);
                                    fos.write(pngBytes);
                                    fos.flush();
                                    fos.close();
                                    tmp.renameTo(cachedPng);
                                    return new WebResourceResponse("image/png", null, new ByteArrayInputStream(pngBytes));
                                }
                            } else {
                                conn.disconnect();
                            }
                        } catch (Throwable ignored) {}
                    }
                    return null;
                }
                if (u == null || !"swans8562-sudo.github.io".equalsIgnoreCase(u.getHost())) return null;
                String path = u.getPath();
                if (path == null) path = "/chanwan/";
                if (path.endsWith(".apk")) return null;
                String rel = path.startsWith("/chanwan/") ? path.substring("/chanwan/".length()) : (path.equals("/chanwan") ? "" : null);
                if (rel == null) return null;
                if (rel.isEmpty() || rel.equals("/")) rel = "index.html";
                String rawQuery = u.getQuery();
                boolean isLiveOtaNetworkProbe = rawQuery != null && rawQuery.contains("_ota_net_probe=1");
                if (isLiveOtaNetworkProbe && ("sw.js".equals(rel) || "index.html".equals(rel))) {
                    return null;
                }

                if ("sw.js".equals(rel)) {
                    // Inside Native APK, prevent ServiceWorker CacheStorage from ever trapping WebView on an older HTML version!
                    String unregSw = "self.addEventListener('install',function(){self.skipWaiting();});"
                            + "self.addEventListener('activate',function(e){e.waitUntil(caches.keys().then(function(ks){return Promise.all(ks.map(function(k){return caches.delete(k);}));}).then(function(){return self.registration.unregister();}));});";
                    try {
                        return new WebResourceResponse("application/javascript", "UTF-8", new ByteArrayInputStream(unregSw.getBytes("UTF-8")));
                    } catch (Exception ignored) {}
                }

                boolean isIndex = "index.html".equals(rel);
                boolean isBundleAsset = isIndex || rel.startsWith("cw-app-") || rel.equals("egressPatch.js") || rel.equals("manifest_clean.json") || rel.endsWith(".png");
                if (!isBundleAsset) return null;

                if (!isIndex && useBundledAssets) {
                    WebResourceResponse local = openAssetResp(rel);
                    if (local != null) return local;
                }

                if (isIndex) {
                    String qStr = u.getQuery();
                    boolean forcePurgeReq = qStr != null && (qStr.contains("_purge=") || qStr.contains("force_ota=1"));
                    if (forcePurgeReq) {
                        sCachedBestHtmlBytes = null;
                        sCachedBestHtmlVer = 0;
                        sLastOtaCheckMs = 0L;
                    }
                    // 0.005s Zero-GC Launch: Serve from RAM cache after first read, check both GitHub Pages & Raw sw.js with 28s gzip OTA!
                    if (sCachedBestHtmlBytes == null || sCachedBestHtmlVer <= 0) {
                        prewarmBestHtmlBytesInMemory();
                    }
                    byte[] bestBytes = sCachedBestHtmlBytes;
                    int bestVer = sCachedBestHtmlVer;
                    if (bestBytes == null || bestVer <= 0) {
                        byte[] bundledBytes = readAssetBytes("index.html");
                        bestVer = extractPrimeVer(bundledBytes);
                        bestBytes = bundledBytes;
                        File otaFile = new File(getFilesDir(), "ota_latest_index.html");
                        if (otaFile.exists() && otaFile.length() > 100000) {
                            InputStream fis = null;
                            try {
                                fis = new FileInputStream(otaFile);
                                ByteArrayOutputStream fbos = new ByteArrayOutputStream();
                                byte[] fbuf = new byte[16384];
                                int fn;
                                while ((fn = fis.read(fbuf)) != -1) fbos.write(fbuf, 0, fn);
                                byte[] otaBytes = fbos.toByteArray();
                                int otaVer = extractPrimeVer(otaBytes);
                                String otaTail = (otaBytes != null && otaBytes.length > 3200000)
                                        ? new String(otaBytes, otaBytes.length - 180, 180, "UTF-8") : "";
                                if (otaBytes != null && otaTail.contains("</html>") && otaVer > bestVer && otaVer >= MIN_BUNDLED_PRIME_SCORE) {
                                    bestBytes = otaBytes;
                                    bestVer = otaVer;
                                    loadedFromOtaFile = true;
                                } else {
                                    try { otaFile.delete(); } catch (Exception ignoredDel) {}
                                }
                            } catch (Exception ignored) {
                            } finally {
                                if (fis != null) { try { fis.close(); } catch (Exception ignored) {} }
                            }
                        }
                        if (bestBytes != null && bestVer > 0) {
                            sCachedBestHtmlBytes = bestBytes;
                            sCachedBestHtmlVer = bestVer;
                        }
                    }

                    final int loadedVerNow = bestVer;
                    long nowOtaMs = System.currentTimeMillis();
                    if (forcePurgeReq || (nowOtaMs - sLastOtaCheckMs) > 35000L) {
                        sLastOtaCheckMs = nowOtaMs;
                        final boolean immediatePull = forcePurgeReq;
                        new Thread(() -> {
                            try {
                                if (!immediatePull) Thread.sleep(2200L);
                                pullLatestOtaHtmlIfNewer(loadedVerNow, immediatePull);
                            } catch (Exception ignored) {}
                        }, "ChanwanBgOta").start();
                    }

                    useBundledAssets = true;
                    if (bestBytes != null) {
                        Map<String, String> htmlHdrs = new HashMap<String, String>();
                        htmlHdrs.put("Cache-Control", "private, max-age=31536000");
                        return new WebResourceResponse("text/html", "UTF-8", 200, "OK", htmlHdrs, new ByteArrayInputStream(bestBytes));
                    }
                    WebResourceResponse fallback = openAssetResp("index.html");
                    if (fallback != null) return fallback;
                }
                return null;
    }

    private static byte[] fetchHtmlBytesStatic(String urlStr, int connTimeout, int readTimeout) {
        HttpURLConnection conn = null;
        try {
            URL netUrl = new URL(urlStr);
            conn = (HttpURLConnection) netUrl.openConnection();
            conn.setConnectTimeout(connTimeout);
            conn.setReadTimeout(readTimeout);
            conn.setRequestProperty("Accept-Encoding", "gzip");
            conn.setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate");
            conn.setRequestProperty("Pragma", "no-cache");
            if (conn.getResponseCode() == 200) {
                InputStream rawIn = conn.getInputStream();
                String enc = conn.getContentEncoding();
                InputStream in = (enc != null && enc.toLowerCase(Locale.US).contains("gzip"))
                        ? new GZIPInputStream(rawIn)
                        : rawIn;
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
                in.close();
                byte[] bytes = bos.toByteArray();
                String checkEnd = new String(bytes, Math.max(0, bytes.length - 160), Math.min(160, bytes.length), "UTF-8");
                if (bytes.length > 3200000 && checkEnd.contains("</html>")) return bytes;
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) { try { conn.disconnect(); } catch (Exception ignored) {} }
        }
        return null;
    }

    private static byte[] fetchSmallBytesStatic(String urlStr, int connTimeout, int readTimeout) {
        HttpURLConnection conn = null;
        try {
            URL netUrl = new URL(urlStr);
            conn = (HttpURLConnection) netUrl.openConnection();
            conn.setConnectTimeout(connTimeout);
            conn.setReadTimeout(readTimeout);
            conn.setRequestProperty("Accept-Encoding", "gzip");
            conn.setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate");
            if (conn.getResponseCode() == 200) {
                InputStream rawIn = conn.getInputStream();
                String enc = conn.getContentEncoding();
                InputStream in = (enc != null && enc.toLowerCase(Locale.US).contains("gzip"))
                        ? new GZIPInputStream(rawIn)
                        : rawIn;
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                int total = 0;
                while ((n = in.read(buf)) != -1) {
                    bos.write(buf, 0, n);
                    total += n;
                    if (total > 65536) break;
                }
                in.close();
                return bos.toByteArray();
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) { try { conn.disconnect(); } catch (Exception ignored) {} }
        }
        return null;
    }

    private static int scanAsciiMarkerVerStatic(byte[] bytes, byte[] pat) {
        if (bytes == null || pat == null || bytes.length <= pat.length) return 0;
        int limit = bytes.length - pat.length;
        for (int i = 0; i < limit; i++) {
            if (bytes[i] != pat[0]) continue;
            boolean match = true;
            for (int j = 1; j < pat.length; j++) {
                if (bytes[i + j] != pat[j]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                int p = i + pat.length;
                int num = 0;
                boolean found = false;
                while (p < bytes.length) {
                    int b = bytes[p] & 0xFF;
                    if (b >= '0' && b <= '9') {
                        num = num * 10 + (b - '0');
                        found = true;
                        p++;
                    } else {
                        break;
                    }
                }
                if (found) return num;
            }
        }
        return 0;
    }

    private static int extractPrimeVerStatic(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return 0;
        try {
            int royalSwVer = scanAsciiMarkerVerStatic(bytes, "chanwan-sw-royal-v".getBytes("UTF-8"));
            if (royalSwVer > 0) {
                int rNum = (royalSwVer >= 1000) ? (royalSwVer - 1000) : royalSwVer;
                return 30000 + Math.max(1, rNum) * 100;
            }
            byte[] royalUtf8Marker = new byte[]{'R','o','y','a','l',' ',(byte)0xC2,(byte)0xB7,' ','v'};
            int royalHtmlVer = scanAsciiMarkerVerStatic(bytes, royalUtf8Marker);
            if (royalHtmlVer > 0) return 30000 + royalHtmlVer * 100;
            int newSwBuild = scanAsciiMarkerVerStatic(bytes, "chanwan-sw-prime-v1b".getBytes("UTF-8"));
            if (newSwBuild > 0) return 10100 + newSwBuild;
            int newSwVer = scanAsciiMarkerVerStatic(bytes, "chanwan-sw-prime-v".getBytes("UTF-8"));
            if (newSwVer > 0) return 10000 + newSwVer * 100;
            byte[] newUtf8Marker = new byte[]{'P','r','i','m','e',' ',(byte)0xC2,(byte)0xB7,' ','v'};
            int newHtmlVer = scanAsciiMarkerVerStatic(bytes, newUtf8Marker);
            if (newHtmlVer > 0) return 10000 + newHtmlVer * 100;
        } catch (Exception ignored) {}
        return 0;
    }

    private int getMinimumAllowedPrimeVer() {
        int cur = sCachedBestHtmlVer;
        if (cur >= MIN_BUNDLED_PRIME_SCORE) return cur;
        InputStream is = null;
        try {
            is = getAssets().open("www/index.html");
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
            int bVer = extractPrimeVerStatic(bos.toByteArray());
            return Math.max(MIN_BUNDLED_PRIME_SCORE, bVer);
        } catch (Exception ignored) {
            return MIN_BUNDLED_PRIME_SCORE;
        } finally {
            if (is != null) { try { is.close(); } catch (Exception ignored) {} }
        }
    }

    private static String fetchSbJsonStatic(String urlStr, int connTimeout, int readTimeout) {
        HttpURLConnection conn = null;
        InputStream in = null;
        try {
            URL netUrl = new URL(urlStr);
            conn = (HttpURLConnection) netUrl.openConnection();
            conn.setConnectTimeout(connTimeout);
            conn.setReadTimeout(readTimeout);
            conn.setRequestProperty("apikey", OTA_SB_KEY);
            conn.setRequestProperty("Authorization", "Bearer " + OTA_SB_KEY);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Accept-Encoding", "gzip");
            conn.setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate");
            if (conn.getResponseCode() == 200) {
                InputStream rawIn = conn.getInputStream();
                String enc = conn.getContentEncoding();
                in = (enc != null && enc.toLowerCase(Locale.US).contains("gzip")) ? new GZIPInputStream(rawIn) : rawIn;
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
                return new String(bos.toByteArray(), "UTF-8");
            }
        } catch (Throwable ignored) {
        } finally {
            if (in != null) { try { in.close(); } catch (Exception ignored) {} }
            if (conn != null) { try { conn.disconnect(); } catch (Exception ignored) {} }
        }
        return null;
    }

    private static final java.util.concurrent.atomic.AtomicBoolean sOtaPullInFlight = new java.util.concurrent.atomic.AtomicBoolean(false);

    public static void prestageSeoulOtaInBackground(final Context appCtx) {
        if (appCtx == null) return;
        if (!sOtaPullInFlight.compareAndSet(false, true)) return;
        new Thread(() -> {
            try {
                File otaFile = new File(appCtx.getFilesDir(), "ota_latest_index.html");
                int curFloor = Math.max(MIN_BUNDLED_PRIME_SCORE, sCachedBestHtmlVer);
                if (otaFile.exists() && otaFile.length() > 100000L) {
                    byte[] curB = new byte[(int) Math.min(otaFile.length(), 65536L)];
                    try (FileInputStream fis = new FileInputStream(otaFile)) {
                        int n = fis.read(curB);
                        if (n > 0) curFloor = Math.max(curFloor, extractPrimeVerStatic(curB));
                    } catch (Throwable ignoredRead) {}
                }
                byte[] freshHtml = pullSeoulCloudGzipOtaBytesStatic(curFloor);
                int freshVer = extractPrimeVerStatic(freshHtml);
                if (freshHtml != null && freshHtml.length > 100000 && freshVer > curFloor) {
                    File tmp = new File(appCtx.getFilesDir(), "ota_latest_index.html.bg_tmp");
                    try (FileOutputStream fos = new FileOutputStream(tmp)) {
                        fos.write(freshHtml);
                        fos.getFD().sync();
                    }
                    if (!tmp.renameTo(otaFile)) return;
                    sCachedBestHtmlBytes = freshHtml;
                    sCachedBestHtmlVer = freshVer;
                }
            } catch (Throwable ignoredBgOta) {
            } finally {
                sOtaPullInFlight.set(false);
            }
        }, "ChanwanBgPrestageOta").start();
    }

    private static byte[] pullSeoulCloudGzipOtaBytesStatic(int minFloorVer) {
        try {
            String metaJson = fetchSbJsonStatic(OTA_SB_URL + "/rest/v1/couple_sync_state?room_id=eq.cw_ota_gz_latest&select=payload", 3500, 4500);
            if (metaJson == null || metaJson.length() < 10) return null;
            JSONArray metaArr = new JSONArray(metaJson);
            if (metaArr.length() == 0) return null;
            JSONObject metaPayload = metaArr.getJSONObject(0).optJSONObject("payload");
            if (metaPayload == null) return null;
            String swVer = metaPayload.optString("swVer", "");
            if (swVer == null || swVer.isEmpty()) return null;
            int sbVer = extractPrimeVerStatic(swVer.getBytes("UTF-8"));
            if (sbVer <= minFloorVer) return null;
            String k0 = Uri.encode("cw_ota_gz_" + swVer + "_0");
            String k1 = Uri.encode("cw_ota_gz_" + swVer + "_1");
            String k2 = Uri.encode("cw_ota_gz_" + swVer + "_2");
            String chunksJson = fetchSbJsonStatic(OTA_SB_URL + "/rest/v1/couple_sync_state?room_id=in.(" + k0 + "," + k1 + "," + k2 + ")&select=room_id,payload", 5500, 14000);
            if (chunksJson == null || chunksJson.length() < 100) return null;
            JSONArray rows = new JSONArray(chunksJson);
            if (rows.length() < 3) return null;
            String[] parts = new String[3];
            for (int i = 0; i < rows.length(); i++) {
                JSONObject p = rows.getJSONObject(i).optJSONObject("payload");
                if (p != null && swVer.equals(p.optString("swVer", ""))) {
                    int idx = p.optInt("idx", -1);
                    if (idx >= 0 && idx < 3) parts[idx] = p.optString("data", null);
                }
            }
            if (parts[0] == null || parts[1] == null || parts[2] == null) return null;
            byte[] gzBytes = Base64.decode(parts[0] + parts[1] + parts[2], Base64.DEFAULT);
            GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(gzBytes));
            ByteArrayOutputStream htmlBos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int r;
            while ((r = gis.read(buf)) != -1) htmlBos.write(buf, 0, r);
            gis.close();
            byte[] htmlBytes = htmlBos.toByteArray();
            int htmlVer = extractPrimeVerStatic(htmlBytes);
            if (htmlBytes.length > 100000 && htmlVer > minFloorVer) return htmlBytes;
        } catch (Throwable ignored) {}
        return null;
    }

    private boolean pullLatestOtaHtmlIfNewer(int loadedVerNow, boolean forceReloadEvenIfSame) {
        if (!sOtaPullInFlight.compareAndSet(false, true)) {
            if (!forceReloadEvenIfSame) return false;
            try { Thread.sleep(350L); } catch (InterruptedException ignoredIe) {}
            if (!sOtaPullInFlight.compareAndSet(false, true)) return false;
        }
        try {
            // HARD ANTI-ROLLBACK FLOOR: NEVER accept stale gh-pages Prime · v12 (11200) or anything <= bundled APK!
            final int minFloorVer = Math.max(Math.max(loadedVerNow, MIN_BUNDLED_PRIME_SCORE), getMinimumAllowedPrimeVer());
            final long nowMs = System.currentTimeMillis();
            final boolean isJcOta = "jingchan".equals(getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan"));
            String tsQ = "?_t=" + nowMs + "&_r=" + (nowMs % 9973);

            // Priority #0 (GFW-Proof 0.6s Direct Port-443): Check Seoul Supabase 900KB Gzip OTA Mirror FIRST!
            byte[] seoulGzHtml = pullSeoulCloudGzipOtaBytesStatic(minFloorVer);
            int seoulGzVer = extractPrimeVerStatic(seoulGzHtml);

            int bestRemoteVer = (seoulGzHtml != null && seoulGzVer > minFloorVer) ? seoulGzVer : 0;
            if (bestRemoteVer <= minFloorVer) {
                String cfJsdSwUrl = "https://testingcf.jsdelivr.net/gh/swans8562-sudo/chanwan@main/sw.js" + tsQ;
                String gcoreSwUrl = "https://gcore.jsdelivr.net/gh/swans8562-sudo/chanwan@main/sw.js" + tsQ;
                int cfJsdSwVer = extractPrimeVerStatic(fetchSmallBytesStatic(cfJsdSwUrl, 2400, 3200));
                int gcoreSwVer = (cfJsdSwVer > minFloorVer) ? cfJsdSwVer : extractPrimeVerStatic(fetchSmallBytesStatic(gcoreSwUrl, 2400, 3200));
                int rawSwVer = 0;
                if (Math.max(cfJsdSwVer, gcoreSwVer) <= minFloorVer) {
                    String rawSwUrl = "https://raw.githubusercontent.com/swans8562-sudo/chanwan/main/sw.js" + tsQ;
                    rawSwVer = extractPrimeVerStatic(fetchSmallBytesStatic(rawSwUrl, 2800, 3600));
                }
                bestRemoteVer = Math.max(rawSwVer, Math.max(cfJsdSwVer, gcoreSwVer));
            }

            // Strictly require a genuinely NEWER version (> minFloorVer) to overwrite OTA HTML!
            if (bestRemoteVer <= minFloorVer) {
                return false;
            }

            byte[] netBytes = (seoulGzHtml != null && seoulGzVer > minFloorVer) ? seoulGzHtml : null;
            int netVer = (netBytes != null) ? seoulGzVer : 0;
            String[] htmlCandidates = isJcOta
                    ? new String[]{
                            "https://testingcf.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html?_ota=" + nowMs + "&_v=" + bestRemoteVer,
                            "https://gcore.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html?_ota=" + nowMs + "&_v=" + bestRemoteVer,
                            "https://chanwan.onrender.com/index.html?_ota=" + nowMs + "&_v=" + bestRemoteVer,
                            "https://raw.githubusercontent.com/swans8562-sudo/chanwan/main/index.html?_ota=" + nowMs + "&_v=" + bestRemoteVer
                    }
                    : new String[]{
                            "https://raw.githubusercontent.com/swans8562-sudo/chanwan/main/index.html?_ota=" + nowMs + "&_v=" + bestRemoteVer,
                            "https://testingcf.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html?_ota=" + nowMs + "&_v=" + bestRemoteVer,
                            "https://gcore.jsdelivr.net/gh/swans8562-sudo/chanwan@main/index.html?_ota=" + nowMs + "&_v=" + bestRemoteVer
                    };
            for (String candHtmlUrl : htmlCandidates) {
                if (netBytes != null && netVer > minFloorVer) break;
                byte[] candBytes = fetchHtmlBytesStatic(candHtmlUrl, isJcOta ? 4200 : 6500, isJcOta ? 16000 : 22000);
                int candVer = extractPrimeVerStatic(candBytes);
                if (candBytes != null && candVer > minFloorVer && candVer > netVer) {
                    netBytes = candBytes;
                    netVer = candVer;
                    break;
                }
            }
            if (netBytes != null && netVer > minFloorVer) {
                final boolean isNewerVersion = netVer > loadedVerNow;
                final boolean isRoyalGen = (netVer >= 30000);
                final int dispPrimeNum = isRoyalGen ? ((netVer - 30000) / 100) : ((netVer >= 10000) ? ((netVer - 10000) / 100) : netVer);
                File tmp = new File(getFilesDir(), "ota_latest_index.tmp");
                File dst = new File(getFilesDir(), "ota_latest_index.html");
                FileOutputStream fos = new FileOutputStream(tmp);
                fos.write(netBytes);
                fos.flush();
                fos.close();
                if (!tmp.renameTo(dst)) return false;
                sCachedBestHtmlBytes = netBytes;
                sCachedBestHtmlVer = netVer;
                final boolean shouldReloadNow = forceReloadEvenIfSame;
                uiHandler.post(() -> {
                    try {
                        final String reloadUrl = APP_URL + "?_ota_applied=" + System.currentTimeMillis();
                        final String verLbl = (isRoyalGen ? "Royal · v" : "Prime · v") + dispPrimeNum;
                        if (shouldReloadNow && webView != null && isAppInForeground) {
                            webView.clearCache(false);
                            Toast.makeText(MainActivity.this, "✨ " + verLbl + " 적용 중 · 다시 열린 화면에서 확인하세요", Toast.LENGTH_SHORT).show();
                            webView.evaluateJavascript(
                                    "(function(){var t=((document.querySelector('.tab-panel.active')||{}).id||'tab-home').replace('tab-','')||'home';try{sessionStorage.setItem('cw_preserve_tab_on_reload',t);}catch(_){}location.replace('" + reloadUrl + "&tab='+encodeURIComponent(t));})();",
                                    null);
                        } else if (isNewerVersion && webView != null) {
                            webView.evaluateJavascript(
                                    "(function(){if(typeof window.__applyNativeStagedOtaWhenIdle==='function'){window.__applyNativeStagedOtaWhenIdle('" + reloadUrl + "','" + verLbl + "');}})();",
                                    null);
                        }
                    } catch (Throwable ignored) {}
                });
                return true;
            }
        } catch (Exception ignored) {
        } finally {
            sOtaPullInFlight.set(false);
        }
        return false;
    }

    private static boolean isValidSignedApkArchive(File f) {
        if (f == null || !f.exists() || f.length() < 150000L) return false;
        FileInputStream fis = null;
        ZipFile zf = null;
        try {
            fis = new FileInputStream(f);
            byte[] magic = new byte[4];
            if (fis.read(magic) != 4) return false;
            if (magic[0] != 0x50 || magic[1] != 0x4B || magic[2] != 0x03 || magic[3] != 0x04) {
                return false;
            }
            fis.close();
            fis = null;
            zf = new ZipFile(f);
            ZipEntry manifestEntry = zf.getEntry("AndroidManifest.xml");
            ZipEntry dexEntry = zf.getEntry("classes.dex");
            return manifestEntry != null && dexEntry != null;
        } catch (Throwable t) {
            return false;
        } finally {
            if (fis != null) { try { fis.close(); } catch (Throwable ignored) {} }
            if (zf != null) { try { zf.close(); } catch (Throwable ignored) {} }
        }
    }

    private void silentAutoDownloadAndPromptApkIfNewer(final int expectedMinVer) {
        // Royal · v52: NEVER auto-pop Android Package Installer dialog mid-use! Explicit Setting button uses downloadAndInstallApkInApp.
        if (expectedMinVer >= 0) return;
        if (sSilentApkDownloadBusy || expectedMinVer <= APK_BUILD_VER) return;
        if (sLastPromptedAutoApkVer >= expectedMinVer) return;
        boolean autoOn = getSharedPreferences("cw_prefs", MODE_PRIVATE).getBoolean("auto_update_enabled", true);
        if (!autoOn) return;
        sSilentApkDownloadBusy = true;
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String role = getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan");
                final boolean isZh = "jingchan".equals(role);
                File tmpApk = new File(getCacheDir(), "chanwan-auto-update.tmp");
                File outApk = new File(getCacheDir(), "chanwan-update.apk");
                long instVer = (long) APK_BUILD_VER;
                try {
                    PackageInfo selfInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
                    if (selfInfo != null) {
                        instVer = Build.VERSION.SDK_INT >= 28 ? selfInfo.getLongVersionCode() : (long) selfInfo.versionCode;
                    }
                } catch (Throwable ignoredSelf) {}
                if (instVer >= expectedMinVer) return;
                // Check if outApk on disk was already downloaded & verified for expectedMinVer!
                if (outApk.exists() && isValidSignedApkArchive(outApk)) {
                    try {
                        PackageInfo exInfo = getPackageManager().getPackageArchiveInfo(outApk.getAbsolutePath(), 0);
                        if (exInfo != null && getPackageName().equals(exInfo.packageName)) {
                            long exVer = Build.VERSION.SDK_INT >= 28 ? exInfo.getLongVersionCode() : (long) exInfo.versionCode;
                            if (exVer > instVer && exVer >= expectedMinVer) {
                                sLastPromptedAutoApkVer = exVer;
                                uiHandler.post(() -> {
                                    if (!isAppInForeground) return;
                                    Toast.makeText(MainActivity.this, isZh ? "✨ 新版安装包已自动准备就绪，请点击安装！" : "✨ 새 버전 앱 자동 다운로드 완료! 업데이트 확인만 눌러주세요 💜", Toast.LENGTH_LONG).show();
                                    launchApkPackageInstaller(outApk);
                                });
                                return;
                            }
                        }
                    } catch (Throwable ignoredEx) {}
                }
                long cbNow = System.currentTimeMillis();
                String rawMainApk = "https://raw.githubusercontent.com/swans8562-sudo/chanwan/main/chanwan-shiguang.apk?_autoapk=" + cbNow;
                String pagesDirectApk = APP_URL + "chanwan-shiguang.apk?_autoapk=" + cbNow;
                String renderDirectApk = "https://chanwan.onrender.com/chanwan-shiguang.apk?_autoapk=" + cbNow;
                String ghRawApk227 = "https://github.com/swans8562-sudo/chanwan/raw/main/chanwan-shiguang.apk?_autoapk=" + cbNow;
                String[] tryUrls = isZh
                        ? new String[]{renderDirectApk, rawMainApk, ghRawApk227, pagesDirectApk}
                        : new String[]{rawMainApk, ghRawApk227, renderDirectApk, pagesDirectApk};
                for (String candidateUrl : tryUrls) {
                    InputStream in = null;
                    FileOutputStream fos = null;
                    try {
                        if (conn != null) { try { conn.disconnect(); } catch (Exception ignored) {} }
                        if (tmpApk.exists()) tmpApk.delete();
                        conn = (HttpURLConnection) new URL(candidateUrl).openConnection();
                        conn.setInstanceFollowRedirects(true);
                        conn.setConnectTimeout(12000);
                        conn.setReadTimeout(40000);
                        conn.setRequestProperty("Accept-Encoding", "identity");
                        conn.setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0");
                        conn.connect();
                        int code = conn.getResponseCode();
                        if (code != 200) continue;
                        int total = conn.getContentLength();
                        in = conn.getInputStream();
                        fos = new FileOutputStream(tmpApk);
                        byte[] buf = new byte[16384];
                        int read = 0;
                        int n;
                        while ((n = in.read(buf)) != -1) { fos.write(buf, 0, n); read += n; }
                        fos.flush(); fos.close(); fos = null;
                        in.close(); in = null;
                        if ((total <= 0 || read == total) && isValidSignedApkArchive(tmpApk)) {
                            PackageInfo archInfo = getPackageManager().getPackageArchiveInfo(tmpApk.getAbsolutePath(), 0);
                            if (archInfo != null && getPackageName().equals(archInfo.packageName)) {
                                long archVer = Build.VERSION.SDK_INT >= 28 ? archInfo.getLongVersionCode() : (long) archInfo.versionCode;
                                if (archVer > instVer && archVer >= expectedMinVer) {
                                    if (outApk.exists()) outApk.delete();
                                    if (!tmpApk.renameTo(outApk)) {
                                        try (FileInputStream cIn = new FileInputStream(tmpApk);
                                             FileOutputStream cOut = new FileOutputStream(outApk)) {
                                            byte[] cBuf = new byte[16384]; int cn;
                                            while ((cn = cIn.read(cBuf)) != -1) cOut.write(cBuf, 0, cn);
                                        }
                                        tmpApk.delete();
                                    }
                                    if (isValidSignedApkArchive(outApk)) {
                                        sLastPromptedAutoApkVer = archVer;
                                        uiHandler.post(() -> {
                                            if (!isAppInForeground) return;
                                            Toast.makeText(MainActivity.this, isZh ? "✨ 新版安装包已自动下载完成，请确认安装！" : "✨ 새 버전 앱 자동 다운로드 완료! 업데이트 확인만 눌러주세요 💜", Toast.LENGTH_LONG).show();
                                            launchApkPackageInstaller(outApk);
                                        });
                                        break;
                                    }
                                }
                            }
                        }
                    } catch (Throwable ignoredTry) {
                    } finally {
                        if (fos != null) { try { fos.close(); } catch (Throwable ignored) {} }
                        if (in != null) { try { in.close(); } catch (Throwable ignored) {} }
                    }
                }
            } catch (Throwable ignoredOuter) {
            } finally {
                if (conn != null) { try { conn.disconnect(); } catch (Throwable ignored) {} }
                sSilentApkDownloadBusy = false;
            }
        }, "ChanwanSilentAutoApk").start();
    }

    private void downloadAndInstallApkInApp(final String apkUrl) {
        if (apkUrl == null || apkUrl.isEmpty()) return;
        // Check for strictly newer @main HTML only (NEVER reset floor to 0 or pull stale v12!)
        try {
            final int safeFloor = getMinimumAllowedPrimeVer();
            new Thread(() -> { try { pullLatestOtaHtmlIfNewer(safeFloor, false); } catch (Throwable ignored) {} }, "ChanwanParallelOta").start();
        } catch (Throwable ignored) {}

        runOnUiThread(() -> {
            String role = getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan");
            final boolean isZh = "jingchan".equals(role);
            final TextView statusTv = new TextView(MainActivity.this);
            statusTv.setText(isZh ? "📲 正在下载并校验最新安装包... 0%" : "📲 최신 설치 파일 내려받기 및 무결성 검증 중... 0%");
            statusTv.setTextSize(15.0f);
            statusTv.setGravity(Gravity.CENTER);
            statusTv.setPadding(48, 56, 48, 48);

            final AlertDialog progDlg = new AlertDialog.Builder(MainActivity.this)
                    .setTitle(isZh ? "✨ 灿完时光应用内更新" : "✨ 灿完时光 인앱 업데이트")
                    .setView(statusTv)
                    .setCancelable(true)
                    .create();
            progDlg.show();

            new Thread(() -> {
                HttpURLConnection conn = null;
                try {
                    File tmpApk = new File(getCacheDir(), "chanwan-update.tmp");
                    File outApk = new File(getCacheDir(), "chanwan-update.apk");
                    if (tmpApk.exists()) tmpApk.delete();

                    long cbNow = System.currentTimeMillis();
                    String renderDirectApk = "https://chanwan.onrender.com/chanwan-shiguang.apk?_apkcb=" + cbNow;
                    String apiDirectApk = "https://api.github.com/repos/swans8562-sudo/chanwan/contents/chanwan-shiguang.apk?ref=main&_apkcb=" + cbNow;
                    String rawMainApk = "https://raw.githubusercontent.com/swans8562-sudo/chanwan/main/chanwan-shiguang.apk?_apkcb=" + cbNow;
                    String pagesDirectApk = APP_URL + "chanwan-shiguang.apk?_apkcb=" + cbNow;
                    String ghRawApk227 = "https://github.com/swans8562-sudo/chanwan/raw/main/chanwan-shiguang.apk?_apkcb=" + cbNow;
                    String[] tryUrls = isZh
                            ? new String[]{apiDirectApk, renderDirectApk, rawMainApk, ghRawApk227, apkUrl, pagesDirectApk}
                            : new String[]{apiDirectApk, rawMainApk, ghRawApk227, renderDirectApk, apkUrl, pagesDirectApk};
                    boolean downloadedValidApk = false;
                    boolean rejectedOlderCache = false;
                    boolean alreadySameLatestApk228 = false;

                    for (String candidateUrl : tryUrls) {
                        if (candidateUrl == null || candidateUrl.isEmpty()) continue;
                        InputStream in = null;
                        FileOutputStream fos = null;
                        try {
                            if (conn != null) { try { conn.disconnect(); } catch (Exception ignored) {} }
                            if (tmpApk.exists()) tmpApk.delete();
                            URL curUrl228 = new URL(candidateUrl);
                            int code = 0;
                            for (int hop228 = 0; hop228 < 5; hop228++) {
                                conn = (HttpURLConnection) curUrl228.openConnection();
                                conn.setInstanceFollowRedirects(false);
                                conn.setConnectTimeout(15000);
                                conn.setReadTimeout(45000);
                                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) ChanwanUpdater/228");
                                if (curUrl228.getHost() != null && curUrl228.getHost().contains("api.github.com")) { conn.setRequestProperty("Accept", "application/vnd.github.raw+json"); }
                                conn.setRequestProperty("Accept", "*/*");
                                conn.setRequestProperty("Accept-Encoding", "identity");
                                conn.setRequestProperty("Cache-Control", "no-cache, no-store, max-age=0");
                                conn.setRequestProperty("Pragma", "no-cache");
                                conn.connect();
                                code = conn.getResponseCode();
                                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                                    String loc = conn.getHeaderField("Location");
                                    conn.disconnect();
                                    if (loc == null || loc.isEmpty()) break;
                                    curUrl228 = new URL(curUrl228, loc);
                                    continue;
                                }
                                break;
                            }
                            if (code != 200) continue;

                            int total = conn.getContentLength();
                            InputStream rawIn = conn.getInputStream();
                            String enc = conn.getContentEncoding();
                            in = (enc != null && enc.toLowerCase(Locale.US).contains("gzip"))
                                    ? new GZIPInputStream(rawIn)
                                    : rawIn;
                            fos = new FileOutputStream(tmpApk);
                            byte[] buf = new byte[16384];
                            int read = 0;
                            int n;
                            while ((n = in.read(buf)) != -1) {
                                fos.write(buf, 0, n);
                                read += n;
                                if (total > 150000) {
                                    final int pct = Math.min(99, (int) ((read * 100L) / total));
                                    uiHandler.post(() -> statusTv.setText((isZh ? "📲 正在下载最新安装包... " : "📲 최신 앱 파일 내려받는 중... ") + pct + "%"));
                                }
                            }
                            fos.flush();
                            fos.close();
                            fos = null;
                            in.close();
                            in = null;

                            boolean completeStream = (total <= 0 || read == total || enc != null);
                            if (completeStream && isValidSignedApkArchive(tmpApk)) {
                                boolean archiveUpgradeOk = true;
                                try {
                                    PackageInfo archInfo = getPackageManager().getPackageArchiveInfo(tmpApk.getAbsolutePath(), 0);
                                    if (archInfo == null || !getPackageName().equals(archInfo.packageName)) {
                                        archiveUpgradeOk = false;
                                    } else {
                                        long archVer = Build.VERSION.SDK_INT >= 28 ? archInfo.getLongVersionCode() : (long) archInfo.versionCode;
                                        long instVer = (long) APK_BUILD_VER;
                                        try {
                                            PackageInfo selfInfo = getPackageManager().getPackageInfo(getPackageName(), 0);
                                            if (selfInfo != null) {
                                                instVer = Build.VERSION.SDK_INT >= 28 ? selfInfo.getLongVersionCode() : (long) selfInfo.versionCode;
                                            }
                                        } catch (Throwable ignoredSelf) {}
                                        if (archVer < instVer) {
                                            archiveUpgradeOk = false;
                                            rejectedOlderCache = true;
                                        } else if (archVer == instVer) {
                                            archiveUpgradeOk = false;
                                            alreadySameLatestApk228 = true;
                                            break;
                                        }
                                    }
                                } catch (Throwable ignoredArch) {}

                                if (archiveUpgradeOk) {
                                    if (outApk.exists()) outApk.delete();
                                    if (!tmpApk.renameTo(outApk)) {
                                        FileInputStream cIn = new FileInputStream(tmpApk);
                                        FileOutputStream cOut = new FileOutputStream(outApk);
                                        byte[] cBuf = new byte[16384];
                                        int cn;
                                        while ((cn = cIn.read(cBuf)) != -1) cOut.write(cBuf, 0, cn);
                                        cOut.flush();
                                        cOut.close();
                                        cIn.close();
                                        tmpApk.delete();
                                    }
                                    downloadedValidApk = isValidSignedApkArchive(outApk);
                                    if (downloadedValidApk) break;
                                }
                            }
                        } catch (Exception ignored) {
                        } finally {
                            if (fos != null) { try { fos.close(); } catch (Exception ignored) {} }
                            if (in != null) { try { in.close(); } catch (Exception ignored) {} }
                        }
                    }

                    final boolean okFinal = downloadedValidApk;
                    final boolean wasStale = rejectedOlderCache;
                    final boolean wasSameLatest = alreadySameLatestApk228;
                    uiHandler.post(() -> {
                        try { progDlg.dismiss(); } catch (Exception ignored) {}
                        if (okFinal) {
                            launchApkPackageInstaller(outApk);
                        } else if (wasSameLatest) {
                            Toast.makeText(
                                    MainActivity.this,
                                    isZh ? "✅ 当前安装的 APK 已是服务器最新版本 (" + APK_VER_NAME + ")！" : "✅ 현재 설치된 APK(" + APK_VER_NAME + ")가 이미 서버 최신 버전이에요!",
                                    Toast.LENGTH_LONG
                            ).show();
                        } else {
                            Toast.makeText(
                                    MainActivity.this,
                                    wasStale
                                            ? (isZh ? "⏳ 服务器仍在缓存旧版 APK，请等 GitHub Actions 编译完成后再点一次！" : "⏳ 아직 이전 버전 APK가 캐시되어 있어 오류 방지를 위해 차단했어요! GitHub Actions 초록 체크 후 다시 눌러주세요 💜")
                                            : (isZh ? "⏳ GitHub 服务器安装包正在编译中，完成后再点一次即可！" : "⏳ 서버에서 새 APK를 아직 빌드 중이에요! 약 1~2분 뒤 다시 눌러주세요 💜"),
                                    Toast.LENGTH_LONG
                            ).show();
                        }
                    });
                } catch (Exception e) {
                    uiHandler.post(() -> {
                        try { progDlg.dismiss(); } catch (Exception ignored) {}
                        Toast.makeText(MainActivity.this, "다운로드 연결이 지연되었어요. 잠시 후 다시 눌러주세요.", Toast.LENGTH_LONG).show();
                    });
                } finally {
                    if (conn != null) { try { conn.disconnect(); } catch (Exception ignored) {} }
                }
            }, "ChanwanInAppUpdater").start();
        });
    }

    private void launchApkPackageInstaller(File apkFile) {
        if (apkFile == null || !apkFile.exists()) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
                pendingInstallApkAfterPerm = apkFile;
                String role = getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan");
                Toast.makeText(
                        this,
                        "jingchan".equals(role)
                                ? "📲 请先开启「允许安装此来源的应用」，返回后自动开始安装！"
                                : "📲 '이 출처 허용' 스위치를 켜고 뒤로 돌아오면 새 앱 설치 창이 바로 열려요!",
                        Toast.LENGTH_LONG
                ).show();
                Intent permIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()));
                permIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(permIntent);
                return;
            }
            Uri apkUri = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
                    ? Uri.parse("content://com.chanwan.shiguang.apkprovider/chanwan-update-" + System.currentTimeMillis() + ".apk")
                    : Uri.fromFile(apkFile);
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(apkUri, "application/vnd.android.package-archive");
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                install.setClipData(ClipData.newRawUri("", apkUri));
            }
            install.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(install);
        } catch (Exception e) {
            Toast.makeText(this, "설치 창을 열지 못했어요. 알 수 없는 앱 설치 허용을 확인해 주세요.", Toast.LENGTH_LONG).show();
        }
    }

    private void openUrlExternally(String url) {
        if (url == null || url.isEmpty()) return;
        runOnUiThread(() -> {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception ignored) {}
        });
    }

    private void launchBuiltInVoiceRecorderDialog() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            openDialogAfterPermGrant = true;
            new NativeBridge().requestMicPermission();
            return;
        }
        String role = getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan");
        boolean isZh = "jingchan".equals(role);

        NativeBridge nb = new NativeBridge();
        if (!nb.startNativeAudioRecord()) {
            Toast.makeText(this, isZh ? "麦克风正忙，请稍后重试" : "마이크를 시작하지 못했어요. 잠시 후 다시 눌러주세요", Toast.LENGTH_SHORT).show();
            return;
        }

        nativeDialogStartMs = System.currentTimeMillis();
        final TextView timerView = new TextView(this);
        timerView.setText(isZh ? "🎙️ 正在录音... 00:00" : "🎙️ 목소리 녹음 중... 00:00");
        timerView.setTextSize(17f);
        timerView.setGravity(Gravity.CENTER);
        timerView.setPadding(48, 56, 48, 36);

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(isZh ? "💜 发送语音消息" : "💜 음성 메시지 녹음")
                .setView(timerView)
                .setCancelable(false)
                .setPositiveButton(isZh ? "完成并预览" : "녹음 완료 · 들어보기", (d, w) -> {
                    stopDialogTimer();
                    int sec = Math.max(1, (int) ((System.currentTimeMillis() - nativeDialogStartMs) / 1000L));
                    String dataUrl = nb.stopNativeAudioRecord();
                    if (dataUrl != null && dataUrl.startsWith("data:audio/") && webView != null) {
                        final String qUrl = JSONObject.quote(dataUrl);
                        webView.post(() -> {
                            String js = "(function(){if(typeof window.__receiveNativeRecordedVoice==='function')window.__receiveNativeRecordedVoice(" + qUrl + "," + sec + ");})();";
                            try { webView.evaluateJavascript(js, null); } catch (Exception ignored) {}
                        });
                    }
                })
                .setNegativeButton(isZh ? "取消" : "취소", (d, w) -> {
                    stopDialogTimer();
                    stopAndReleaseRecorder();
                })
                .create();

        dialogTimerRunnable = new Runnable() {
            @Override
            public void run() {
                long sec = Math.max(0L, (System.currentTimeMillis() - nativeDialogStartMs) / 1000L);
                String mm = String.format("%02d:%02d", sec / 60L, sec % 60L);
                timerView.setText((isZh ? "🎙️ 正在录音... " : "🎙️ 목소리 녹음 중... ") + mm);
                if (sec >= 45L && dlg.isShowing()) {
                    dlg.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                } else {
                    uiHandler.postDelayed(this, 500L);
                }
            }
        };
        dlg.show();
        uiHandler.postDelayed(dialogTimerRunnable, 500L);
    }

    private void stopDialogTimer() {
        if (dialogTimerRunnable != null) {
            uiHandler.removeCallbacks(dialogTimerRunnable);
            dialogTimerRunnable = null;
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        activeInstance = this;
        updateForegroundState(isDeviceUnlockedAndInteractive() && hasWindowFocus());
        startPushService();
    }

    private volatile float lastResolvedPeakHz = 120.0f;
    private volatile long lastTouchHzBoostMs = 0L;
    private static volatile long lastNativeHumanTouchEpochMs = 0L;
    private volatile long lastJsTouchBridgeMs = 0L;

    private boolean isDeviceUnlockedAndInteractive() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) return false;
        } catch (Throwable ignored) {}
        try {
            KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            if (km != null && km.isKeyguardLocked()) return false;
        } catch (Throwable ignored) {}
        return true;
    }

    private void pauseActiveRecorderImmediatelyOnRelease() {
        final MediaRecorder mr = nativeRecorder;
        if (mr != null && nativeRecPausedAtMs == 0L) {
            long nowT = System.currentTimeMillis();
            if (nativeRecStartedAtMs > 0L) {
                nativeRecPausedAtMs = nowT;
                if (Build.VERSION.SDK_INT >= 24) {
                    VOICE_STOP_EXEC.execute(() -> {
                        try { mr.pause(); } catch (Throwable ignoredPause) {}
                    });
                }
            }
        }
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (ev != null) {
            int act = ev.getActionMasked();
            if (act == android.view.MotionEvent.ACTION_DOWN) {
                lastNativeHumanTouchEpochMs = System.currentTimeMillis();
                long nowMs = android.os.SystemClock.uptimeMillis();
                if ((nowMs - lastTouchHzBoostMs) > 15000L) {
                    lastTouchHzBoostMs = nowMs;
                    enableHighRefreshRateDisplay();
                }
            } else if ((act == android.view.MotionEvent.ACTION_UP || act == android.view.MotionEvent.ACTION_CANCEL) && nativeHoldToTalkArmed) {
                nativeHoldToTalkArmed = false;
                pauseActiveRecorderImmediatelyOnRelease();
                final boolean wasCancel = (act == android.view.MotionEvent.ACTION_CANCEL);
                if (webView != null) {
                    webView.post(() -> {
                        try {
                            webView.evaluateJavascript(
                                    "if(window.__cwWcHoldPointerDown&&typeof window.__cwFinishHoldVoiceV44==='function')window.__cwFinishHoldVoiceV44(" + (wasCancel ? "true" : "false") + ");",
                                    null
                            );
                        } catch (Throwable ignoredEval) {}
                    });
                }
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (event != null && event.getAction() == android.view.KeyEvent.ACTION_DOWN) {
            lastNativeHumanTouchEpochMs = System.currentTimeMillis();
            long nowMs = android.os.SystemClock.uptimeMillis();
            if (!peakHzLockedForSession || (nowMs - lastTouchHzBoostMs) > 45000L) {
                lastTouchHzBoostMs = nowMs;
                enableHighRefreshRateDisplay();
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void enableHighRefreshRateDisplay() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return;
        try {
            android.view.Display display = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                    ? getDisplay()
                    : getWindowManager().getDefaultDisplay();
            float peakHz = 120.0f;
            if (display != null) {
                android.view.Display.Mode activeMode = display.getMode();
                android.view.Display.Mode[] modes = display.getSupportedModes();
                if (activeMode != null) {
                    android.view.Display.Mode exactBestMode = activeMode;
                    android.view.Display.Mode anyBestMode = activeMode;
                    if (modes != null && modes.length > 0) {
                        for (android.view.Display.Mode m : modes) {
                            if (m.getRefreshRate() > anyBestMode.getRefreshRate() + 0.2f) {
                                anyBestMode = m;
                            }
                            if (m.getPhysicalWidth() == activeMode.getPhysicalWidth()
                                    && m.getPhysicalHeight() == activeMode.getPhysicalHeight()
                                    && m.getRefreshRate() > exactBestMode.getRefreshRate() + 0.2f) {
                                exactBestMode = m;
                            }
                        }
                    }
                    // Match exact hardware peak Hz (120.0f on 120Hz Galaxy, 144.0f on 144Hz panels) so One UI DisplayModeDirector never rejects preferredRefreshRate!
                    boolean useExactMode = exactBestMode.getRefreshRate() >= 88.0f || exactBestMode.getRefreshRate() >= anyBestMode.getRefreshRate() - 0.5f;
                    float targetPrefHz = useExactMode ? exactBestMode.getRefreshRate() : anyBestMode.getRefreshRate();
                    if (targetPrefHz < 60.0f) targetPrefHz = 120.0f;
                    peakHz = targetPrefHz;
                    lastResolvedPeakHz = targetPrefHz;
                    android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
                    boolean lpChanged = false;
                    if (useExactMode && lp.preferredDisplayModeId != exactBestMode.getModeId()) {
                        lp.preferredDisplayModeId = exactBestMode.getModeId();
                        lpChanged = true;
                    }
                    if (Math.abs(lp.preferredRefreshRate - targetPrefHz) > 0.4f) {
                        lp.preferredRefreshRate = targetPrefHz;
                        lpChanged = true;
                    }
                    if (lpChanged) {
                        getWindow().setAttributes(lp);
                    }
                }
            }
            // Android 14/15+ (API 34+): Cached Method handle (zero per-call reflection) for LTPO Choreographer peak VSync!
            if (Build.VERSION.SDK_INT >= 34 && webView != null) {
                final float reqHz = peakHz >= 88.0f ? peakHz : 120.0f;
                try {
                    if (!sFrameRateMethodResolved) {
                        sFrameRateMethodResolved = true;
                        sSetRequestedFrameRateMethod = View.class.getMethod("setRequestedFrameRate", float.class);
                    }
                    if (sSetRequestedFrameRateMethod != null) {
                        sSetRequestedFrameRateMethod.invoke(webView, reqHz);
                        View decor = getWindow() != null ? getWindow().getDecorView() : null;
                        if (decor != null) sSetRequestedFrameRateMethod.invoke(decor, reqHz);
                    }
                } catch (Throwable ignored) {}
            }
            peakHzLockedForSession = true;
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onResume() {
        super.onResume();
        activeInstance = this;
        enableHighRefreshRateDisplay();
        final boolean unlockedNow = isDeviceUnlockedAndInteractive();
        if (webView != null && unlockedNow) {
            try { webView.onResume(); webView.resumeTimers(); } catch (Exception ignored) {}
        }
        if (filePathCallback != null) {
            final long checkOpenTs = fileChooserOpenedAtMs;
            uiHandler.postDelayed(() -> {
                if (filePathCallback != null && fileChooserOpenedAtMs == checkOpenTs && isAppInForeground) {
                    fileChooserInFlight = false;
                    ValueCallback<Uri[]> orphanCb = filePathCallback;
                    filePathCallback = null;
                    try { orphanCb.onReceiveValue(null); } catch (Throwable ignoredOrphan) {}
                }
            }, 2200L);
        }
        try { ChanwanPushService.resolveSyncedMsgChannelId(this); } catch (Throwable ignoredChSync) {}
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            SharedPreferences nPermPrefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
            if (!nPermPrefs.getBoolean("rechecked_post_notif_v96", false)) {
                nPermPrefs.edit().putBoolean("rechecked_post_notif_v96", true).apply();
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PERM_REQ);
            }
        }
        updateForegroundState(unlockedNow && hasWindowFocus());
        handleNotificationOpenIntent(getIntent());
        if (unlockedNow && hasWindowFocus()) {
            nudgeForegroundWebViewSync();
        }
        if (getSharedPreferences("cw_prefs", MODE_PRIVATE).getBoolean("auto_update_enabled", true)) {
            maybeTriggerForegroundOtaCheck();
            uiHandler.removeCallbacks(periodicFgAutoOtaTask);
            uiHandler.postDelayed(periodicFgAutoOtaTask, 90000L);
        }
        if (pendingInstallApkAfterPerm != null) {
            final File readyApk = pendingInstallApkAfterPerm;
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || getPackageManager().canRequestPackageInstalls()) {
                pendingInstallApkAfterPerm = null;
                uiHandler.postDelayed(() -> launchApkPackageInstaller(readyApk), 260L);
            }
        }
        if (waitingSettingsMicReturn) {
            waitingSettingsMicReturn = false;
            if (Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                if (openDialogAfterPermGrant) {
                    openDialogAfterPermGrant = false;
                    uiHandler.postDelayed(this::launchBuiltInVoiceRecorderDialog, 250L);
                } else if (webView != null) {
                    webView.postDelayed(() -> {
                        try { webView.evaluateJavascript("if(typeof window.__onNativeMicGranted==='function')window.__onNativeMicGranted();", null); } catch (Exception ignored) {}
                    }, 220);
                }
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        activeInstance = this;
        final boolean unlockedNow = isDeviceUnlockedAndInteractive();
        if (webView != null && unlockedNow) {
            try { webView.onResume(); webView.resumeTimers(); } catch (Exception ignored) {}
        }
        updateForegroundState(unlockedNow);
        handleNotificationOpenIntent(intent);
        handleIncomingShareIntent(intent);
    }

    @Override
    protected void onPause() {
        wasPausedSinceLastFocus = true;
        lastTransientFocusLostUptimeMs = 0L;
        try { uiHandler.removeCallbacks(periodicFgAutoOtaTask); } catch (Throwable ignored) {}
        updateForegroundState(false);
        if (webView != null) {
            try {
                webView.evaluateJavascript("(function(){try{if(typeof window.__onNativeAppVisibilityChanged==='function')window.__onNativeAppVisibilityChanged(false);if(typeof window.__pushWidgetStyleImmediateNow==='function')window.__pushWidgetStyleImmediateNow();if(typeof window.__syncNativeHomeWidgetNow==='function')window.__syncNativeHomeWidgetNow(true);}catch(e){}})();", null);
            } catch (Throwable ignored) {}
            if (!mediaUploadInProgress && !fileChooserInFlight) {
                try { webView.onPause(); } catch (Throwable ignored) {}
            }
        }
        try { ChanwanCoupleWidgetProvider.updateAllWidgets(this); } catch (Throwable ignored) {}
        super.onPause();
    }

    @Override
    protected void onStop() {
        updateForegroundState(false);
        try {
            if (!mediaUploadInProgress && !fileChooserInFlight) {
                SharedPreferences sp = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                long nowMs = System.currentTimeMillis();
                long lastSwp = sp.getLong("last_wv_junk_sweep_ms", 0L);
                boolean dueDisk = (nowMs - lastSwp) > 14400000L;
                if (webView != null) {
                    webView.clearCache(dueDisk);
                }
                if (dueDisk) {
                    sp.edit().putLong("last_wv_junk_sweep_ms", nowMs).apply();
                    BRIDGE_BG_EXEC.execute(() -> autoSweepWebViewDiskJunkInternal(false));
                }
            }
        } catch (Throwable ignored) {}
        super.onStop();
    }

    private synchronized void initNativeTtsEngine() {
        try {
            if (nativeTts == null) {
                nativeTts = new TextToSpeech(getApplicationContext(), status -> {
                    nativeTtsReady = (status == TextToSpeech.SUCCESS);
                });
            }
        } catch (Throwable ignored) {
            nativeTtsReady = false;
        }
        try {
            if (googleTts == null) {
                googleTts = new TextToSpeech(getApplicationContext(), status -> {
                    googleTtsReady = (status == TextToSpeech.SUCCESS);
                }, "com.google.android.tts");
            }
        } catch (Throwable ignored) {
            googleTtsReady = false;
        }
    }

    @Override
    protected void onDestroy() {
        setMediaUploadActiveOnUi(false);
        stopDialogTimer();
        stopAndReleaseRecorder();
        stopAndDestroySpeechRecognizer();
        if (nativeTts != null) {
            try { nativeTts.stop(); nativeTts.shutdown(); } catch (Throwable ignored) {}
            nativeTts = null;
            nativeTtsReady = false;
        }
        if (googleTts != null) {
            try { googleTts.stop(); googleTts.shutdown(); } catch (Throwable ignored) {}
            googleTts = null;
            googleTtsReady = false;
        }
        if (activeInstance == this) activeInstance = null;
        updateForegroundState(false);
        super.onDestroy();
    }

    private boolean checkNativeSpeechAvailableInternal() {
        try {
            if (SpeechRecognizer.isRecognitionAvailable(this)) return true;
        } catch (Throwable ignored) {}
        try {
            Intent ri = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            return !getPackageManager().queryIntentActivities(ri, 0).isEmpty();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void stopAndDestroySpeechRecognizer() {
        final SpeechRecognizer sr = nativeSpeechRecognizer;
        nativeSpeechRecognizer = null;
        if (sr != null) {
            Runnable destroyTask = () -> {
                try { sr.stopListening(); } catch (Throwable ignored) {}
                try { sr.cancel(); } catch (Throwable ignored) {}
                try { sr.destroy(); } catch (Throwable ignored) {}
            };
            if (Looper.myLooper() == Looper.getMainLooper()) {
                destroyTask.run();
            } else {
                runOnUiThread(destroyTask);
            }
        }
    }

    private void notifyJsSpeechResult(final String targetId, final String transcript, final boolean isFinal) {
        notifyJsSpeechResultWithAlts(targetId, transcript, isFinal, null);
    }

    private void notifyJsSpeechResultWithAlts(final String targetId, final String transcript, final boolean isFinal, final List<String> alts) {
        if (webView == null) return;
        final String safeTarget = JSONObject.quote(targetId != null ? targetId : "");
        final String safeText = JSONObject.quote(transcript != null ? transcript : "");
        JSONArray arr = new JSONArray();
        if (alts != null) {
            for (String s : alts) {
                if (s != null && !s.trim().isEmpty()) arr.put(s.trim());
            }
        }
        if (arr.length() == 0 && transcript != null && !transcript.trim().isEmpty()) arr.put(transcript.trim());
        final String js = "try{if(typeof window.__onNativeSpeechResult==='function')window.__onNativeSpeechResult(" + safeTarget + "," + safeText + "," + (isFinal ? "true" : "false") + "," + arr.toString() + ");}catch(e){}";
        uiHandler.post(() -> {
            try {
                if (webView != null) webView.evaluateJavascript(js, null);
            } catch (Throwable ignored) {}
        });
    }

    private void notifyJsSpeechEnd(final String targetId, final String errCode) {
        if (webView == null) return;
        final String safeTarget = JSONObject.quote(targetId != null ? targetId : "");
        final String safeErr = JSONObject.quote(errCode != null ? errCode : "");
        final String js = "try{if(typeof window.__onNativeSpeechEnd==='function')window.__onNativeSpeechEnd(" + safeTarget + "," + safeErr + ");}catch(e){}";
        uiHandler.post(() -> {
            try {
                if (webView != null) webView.evaluateJavascript(js, null);
            } catch (Throwable ignored) {}
        });
    }

    private boolean launchSpeechRecognizerIntentFallback(final Intent recIntent, final String targetId) {
        try {
            activeSpeechTargetId = (targetId != null) ? targetId : "";
            startActivityForResult(recIntent, SPEECH_REC_INTENT_REQ);
            return true;
        } catch (Throwable t) {
            notifyJsSpeechEnd(targetId, "service-not-allowed");
            return false;
        }
    }

    private void startNativeSpeechInternal(final String langTag, final String targetId) {
        startSpeech235(langTag,targetId,++speechGeneration235,false);
    }
    private void startSpeech235(final String langTag, final String targetId, final long generation, final boolean retry) {
        runOnUiThread(() -> {
            if (generation != speechGeneration235 || isFinishing() || isDestroyed()) return;
            final String cleanTarget = (targetId != null && !targetId.trim().isEmpty()) ? targetId.trim() : "chatInput";
            final String normLang = (langTag != null && langTag.toLowerCase(Locale.US).startsWith("zh")) ? "zh-CN" : "ko-KR";
            if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                waitingSpeechPermGrant = true;
                pendingSpeechLangAfterPerm = normLang;
                pendingSpeechTargetAfterPerm = cleanTarget;
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERM_REQ);
                return;
            }
            try { if (nativeTts != null) nativeTts.stop(); } catch (Throwable ignored) {}
            try {
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                if (am != null && am.getMode() != AudioManager.MODE_NORMAL) am.setMode(AudioManager.MODE_NORMAL);
            } catch (Throwable ignored) {}
            stopAndDestroySpeechRecognizer();
            activeSpeechTargetId = cleanTarget;
            speechFallbackLaunched = false;

            final Intent recIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            recIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            recIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, normLang);
            recIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, normLang);
            recIntent.putExtra("android.speech.extra.ONLY_RETURN_LANGUAGE_PREFERENCE", false);
            recIntent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            recIntent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
            recIntent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
            recIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1450L);
            recIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1150L);
            recIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L);
            recIntent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
            recIntent.putExtra(RecognizerIntent.EXTRA_PROMPT, "zh-CN".equals(normLang) ? "请清晰说出句子..." : "편안하게 말씀해 주세요...");

            boolean canDirect = false;
            try {
                canDirect = SpeechRecognizer.isRecognitionAvailable(MainActivity.this);
            } catch (Throwable ignored) {}

            if (!canDirect) {
                launchSpeechRecognizerIntentFallback(recIntent, cleanTarget);
                return;
            }
            try {
                final SpeechRecognizer sr = SpeechRecognizer.createSpeechRecognizer(MainActivity.this);
                nativeSpeechRecognizer = sr;
                sr.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle params) {}
                    @Override public void onBeginningOfSpeech() {}
                    @Override public void onRmsChanged(float rmsdB) {}
                    @Override public void onBufferReceived(byte[] buffer) {}
                    @Override public void onEndOfSpeech() {}
                    @Override public void onEvent(int eventType, Bundle params) {}

                    private String bestPartialSeen = "";
                    private boolean retriedBusyOnce = retry;

                    @Override
                    public void onPartialResults(Bundle partialResults) {
                        if (generation != speechGeneration235 || sr != nativeSpeechRecognizer) return;
                        if (partialResults == null) return;
                        ArrayList<String> list = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (list != null && !list.isEmpty() && list.get(0) != null && !list.get(0).trim().isEmpty()) {
                            String p = list.get(0).trim();
                            if (p.length() >= bestPartialSeen.length() || bestPartialSeen.isEmpty()) bestPartialSeen = p;
                            notifyJsSpeechResultWithAlts(cleanTarget, p, false, list);
                        }
                    }

                    @Override
                    public void onResults(Bundle results) {
                        if (generation != speechGeneration235 || sr != nativeSpeechRecognizer) return;
                        String best = "";
                        ArrayList<String> list = null;
                        if (results != null) {
                            list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                            if (list != null && !list.isEmpty() && list.get(0) != null) {
                                best = list.get(0).trim();
                            }
                        }
                        if (best.isEmpty() && !bestPartialSeen.isEmpty()) {
                            best = bestPartialSeen;
                        }
                        if (!best.isEmpty()) {
                            notifyJsSpeechResultWithAlts(cleanTarget, best, true, list);
                        }
                        stopAndDestroySpeechRecognizer();
                        notifyJsSpeechEnd(cleanTarget, best.isEmpty() ? "no-speech" : "");
                    }

                    @Override
                    public void onError(int error) {
                        if (generation != speechGeneration235 || sr != nativeSpeechRecognizer) return;
                        if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) && !bestPartialSeen.isEmpty()) {
                            String rescued = bestPartialSeen;
                            bestPartialSeen = "";
                            notifyJsSpeechResult(cleanTarget, rescued, true);
                            stopAndDestroySpeechRecognizer();
                            notifyJsSpeechEnd(cleanTarget, "");
                            return;
                        }
                        stopAndDestroySpeechRecognizer();
                        if (!retriedBusyOnce && (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT)) {
                            retriedBusyOnce = true;
                            uiHandler.postDelayed(() -> {
                                if (generation == speechGeneration235) startSpeech235(normLang, cleanTarget, generation, true);
                            }, 220L);
                            return;
                        }
                        String mfg = (Build.MANUFACTURER != null) ? Build.MANUFACTURER.toLowerCase(Locale.US) : "";
                        boolean isHuaweiNoGms = mfg.contains("huawei") || mfg.contains("honor");
                        if ((!isHuaweiNoGms || "chatInput".equals(cleanTarget)) && !speechFallbackLaunched && (error == SpeechRecognizer.ERROR_CLIENT || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_SERVER)) {
                            speechFallbackLaunched = true;
                            Intent probe = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                            if (!getPackageManager().queryIntentActivities(probe, 0).isEmpty()) {
                                if (launchSpeechRecognizerIntentFallback(recIntent, cleanTarget)) return;
                            }
                        }
                        String code = "network";
                        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) code = "not-allowed";
                        else if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) code = "no-speech";
                        notifyJsSpeechEnd(cleanTarget, code);
                    }
                });
                sr.startListening(recIntent);
            } catch (Throwable t) {
                stopAndDestroySpeechRecognizer();
                launchSpeechRecognizerIntentFallback(recIntent, cleanTarget);
            }
        });
    }

    private void stopAndReleaseRecorder() {
        final MediaRecorder oldMr = nativeRecorder;
        nativeRecorder = null;
        if (oldMr != null) {
            new Thread(() -> {
                try { oldMr.stop(); } catch (Exception ignored) {}
                try { oldMr.reset(); } catch (Exception ignored) {}
                try { oldMr.release(); } catch (Exception ignored) {}
            }, "cw-rec-cleanup").start();
        }
    }

    private void updateForegroundState(boolean inFg) {
        isAppInForeground = inFg;
        try {
            long nowMs = System.currentTimeMillis();
            SharedPreferences.Editor ed = getSharedPreferences("cw_prefs", MODE_PRIVATE)
                    .edit()
                    .putBoolean("fg_active", inFg)
                    .putLong("fg_ts", nowMs);
            if (!inFg) {
                ed.putLong("fg_exit_ts", nowMs);
            }
            ed.apply();
        } catch (Exception ignored) {}
        if (inFg) {
            if (reading159()) {
                ChanwanPushService.cancelAllMessageNotifs(this);
            }
        } else {
            ChanwanPushService.wakeBackgroundPollNow();
        }
    }

    private String readSharedImageAsDataUrl(Uri uri) {
        if (uri == null) return "";
        InputStream boundsIn = null;
        InputStream decodeIn = null;
        try {
            ContentResolver cr = getContentResolver();
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            boundsIn = cr.openInputStream(uri);
            if (boundsIn == null) return "";
            BitmapFactory.decodeStream(boundsIn, null, bounds);
            boundsIn.close();
            boundsIn = null;

            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            int sample = 1;
            while (maxDim / sample > 1280) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = Math.max(1, sample);
            decodeIn = cr.openInputStream(uri);
            if (decodeIn == null) return "";
            Bitmap bmp = BitmapFactory.decodeStream(decodeIn, null, opts);
            decodeIn.close();
            decodeIn = null;
            if (bmp == null) return "";

            int w = bmp.getWidth();
            int h = bmp.getHeight();
            int targetMax = 840;
            if (Math.max(w, h) > targetMax) {
                float ratio = (float) targetMax / (float) Math.max(w, h);
                int nw = Math.max(1, Math.round(w * ratio));
                int nh = Math.max(1, Math.round(h * ratio));
                Bitmap scaled = Bitmap.createScaledBitmap(bmp, nw, nh, true);
                if (scaled != bmp) bmp.recycle();
                bmp = scaled;
            }
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, bos);
            bmp.recycle();
            return "data:image/jpeg;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable t) {
            return "";
        } finally {
            if (boundsIn != null) { try { boundsIn.close(); } catch (Exception ignored) {} }
            if (decodeIn != null) { try { decodeIn.close(); } catch (Exception ignored) {} }
        }
    }

    private String readSharedVideoAsDataUrl(Uri uri) {
        if (uri == null) return "";
        InputStream in = null;
        try {
            in = getContentResolver().openInputStream(uri);
            if (in == null) return "";
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int total = 0;
            int maxBytes = 22 * 1024 * 1024;
            int r;
            while ((r = in.read(buf)) != -1) {
                total += r;
                if (total > maxBytes) return "";
                bos.write(buf, 0, r);
            }
            String mime = getContentResolver().getType(uri);
            if (mime == null || !mime.startsWith("video/")) mime = "video/mp4";
            return "data:" + mime + ";base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable t) {
            return "";
        } finally {
            if (in != null) { try { in.close(); } catch (Exception ignored) {} }
        }
    }

    private void handleIncomingShareIntent(final Intent intent) {
        if (intent == null) return;
        final String action = intent.getAction();
        if (!Intent.ACTION_SEND.equals(action) && !Intent.ACTION_SEND_MULTIPLE.equals(action)) return;
        if (intent.getBooleanExtra("cw_share_handled", false)) return;
        intent.putExtra("cw_share_handled", true);

        final String type = intent.getType() != null ? intent.getType().toLowerCase() : "";
        final String sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
        final List<Uri> uris = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri single = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (single != null) uris.add(single);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> multi = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (multi != null) {
                for (int i = 0; i < Math.min(6, multi.size()); i++) {
                    if (multi.get(i) != null) uris.add(multi.get(i));
                }
            }
        }
        if (uris.isEmpty() && intent.getClipData() != null) {
            ClipData cd = intent.getClipData();
            for (int i = 0; i < Math.min(6, cd.getItemCount()); i++) {
                ClipData.Item item = cd.getItemAt(i);
                if (item != null && item.getUri() != null) uris.add(item.getUri());
            }
        }
        if ((sharedText == null || sharedText.trim().isEmpty()) && uris.isEmpty()) return;

        new Thread(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("text", sharedText != null ? sharedText.trim() : "");
                JSONArray photos = new JSONArray();
                String videoDataUrl = "";
                for (Uri u : uris) {
                    String uMime = getContentResolver().getType(u);
                    String effMime = (uMime != null ? uMime.toLowerCase() : type);
                    if (effMime.startsWith("video/")) {
                        if (videoDataUrl.isEmpty()) videoDataUrl = readSharedVideoAsDataUrl(u);
                    } else {
                        String imgUrl = readSharedImageAsDataUrl(u);
                        if (imgUrl != null && !imgUrl.isEmpty()) photos.put(imgUrl);
                    }
                }
                payload.put("photos", photos);
                payload.put("video", videoDataUrl);
                pendingSharedPayloadJson = payload.toString();
                runOnUiThread(() -> {
                    if (webView != null) {
                        try {
                            webView.evaluateJavascript("if(typeof window.__consumeNativeShareIfAny==='function')window.__consumeNativeShareIfAny();", null);
                        } catch (Exception ignored) {}
                    }
                });
            } catch (Throwable ignored) {}
        }, "ChanwanShareIngest").start();
    }

    private void handleNotificationOpenIntent(Intent intent) {
        if (intent == null || !intent.getBooleanExtra("from_notif", false)) return;
        String nTitle = intent.getStringExtra("notif_title");
        String nBody = intent.getStringExtra("notif_body");
        String nTab = intent.getStringExtra("notif_tab");
        String nSub = intent.getStringExtra("notif_sub");
        String nRawJson = intent.getStringExtra("notif_raw_json");
        long nWhen = intent.getLongExtra("notif_when", System.currentTimeMillis());
        intent.removeExtra("from_notif");
        ChanwanPushService.cancelAllMessageNotifs(this);
        String drainedArrJson = ChanwanPushService.drainPendingWebViewPackets(this);

        final String safeTitle = JSONObject.quote(nTitle != null ? nTitle : "");
        final String safeBody = JSONObject.quote(nBody != null ? nBody : "");
        final String safeTab = JSONObject.quote(nTab != null ? nTab : "");
        final String safeSub = JSONObject.quote(nSub != null ? nSub : "");
        final String safeRawJson = JSONObject.quote(nRawJson != null ? nRawJson : "");
        final String safeDrained = JSONObject.quote(drainedArrJson != null ? drainedArrJson : "");
        final String js = "(function(){try{"
                + "window.__pendingNotifOpen={title:" + safeTitle + ",body:" + safeBody + ",when:" + nWhen + ",tab:" + safeTab + ",sub:" + safeSub + ",rawJson:" + safeRawJson + ",drained:" + safeDrained + "};"
                + "if(typeof window.__openChatFromNotification==='function'){window.__pendingNotifOpen=null;window.__openChatFromNotification(" + safeTitle + "," + safeBody + "," + nWhen + "," + safeTab + "," + safeSub + "," + safeRawJson + "," + safeDrained + ");}"
                + "else if(typeof window.switchTab==='function'){window.switchTab('translator');}"
                + "}catch(e){}})();";

        if (webView != null) {
            webView.post(() -> {
                try { webView.evaluateJavascript(js, null); } catch (Exception ignored) {}
            });
            webView.postDelayed(() -> {
                try {
                    webView.evaluateJavascript("if(typeof window.__openChatFromNotification==='function'&&window.__pendingNotifOpen){var p=window.__pendingNotifOpen;window.__pendingNotifOpen=null;window.__openChatFromNotification(p.title,p.body,p.when,p.tab||'',p.sub||'',p.rawJson||'',p.drained||'');}", null);
                } catch (Exception ignored) {}
            }, 300);
        }
    }

    public static boolean triggerWebViewHeartPokeFromWidget() {
        final MainActivity inst = activeInstance;
        if (inst == null || inst.webView == null) return false;
        inst.runOnUiThread(() -> {
            try {
                if (inst.webView != null) {
                    inst.webView.evaluateJavascript("(function(){var b=document.getElementById('heartbeatBtn');if(b){b.click();return true;}return false;})();", null);
                }
            } catch (Throwable ignored) {}
        });
        return true;
    }

    public static boolean isForegroundActivityAlive218() {
        final MainActivity act = activeInstance;
        if (act == null || act.isFinishing() || act.isDestroyed()) return false;
        if (!isAppInForeground && (android.os.SystemClock.uptimeMillis() - act.lastTransientFocusLostUptimeMs) > 1500L) return false;
        return act.isDeviceUnlockedAndInteractive();
    }

    public static boolean isActivelyVisibleOnScreen() {
        final MainActivity act = activeInstance;
        if (!isAppInForeground || act == null) return false;
        try {
            if (!act.hasWindowFocus() && (android.os.SystemClock.uptimeMillis() - act.lastTransientFocusLostUptimeMs) > 8000L) return false;
        } catch (Throwable ignored) {}
        return act.isDeviceUnlockedAndInteractive();
    }

    public static boolean isActivelyTouchedForegroundScreen(long maxIdleMs) {
        if (!isActivelyVisibleOnScreen()) return false;
        long ts = lastNativeHumanTouchEpochMs;
        if (ts <= 0L) return false;
        return (System.currentTimeMillis() - ts) < maxIdleMs;
    }

    private static final Map<String, JSONObject> sStagingMediaMeta = new ConcurrentHashMap<>();
    private static final Map<String, File> sStagingMediaPartFiles = new ConcurrentHashMap<>();
    private static final Map<String, FileOutputStream> sStagingMediaStreams = new ConcurrentHashMap<>();

    public static void notifyNativeMediaUploadProgress(final String uploadId, final String msgId, final int done, final int total) {
        final MainActivity act = activeInstance;
        if (act == null) return;
        final String qUid = JSONObject.quote(uploadId != null ? uploadId : "");
        final String qMid = JSONObject.quote(msgId != null ? msgId : "");
        act.runOnUiThread(() -> {
            try {
                if (act.webView != null) {
                    act.webView.evaluateJavascript(
                        "(function(){try{if(typeof window.__onNativeMediaUploadProgress==='function')window.__onNativeMediaUploadProgress(" + qUid + "," + qMid + "," + done + "," + total + ");}catch(e){}})();",
                        null
                    );
                }
            } catch (Throwable ignored) {}
        });
    }

    public static void notifyNativeMediaUploadFinished(final String uploadId, final String vaultKey, final String msgId, final String kind, final boolean ok) {
        final MainActivity act = activeInstance;
        if (act == null) return;
        final String qUid = JSONObject.quote(uploadId != null ? uploadId : "");
        final String qVk = JSONObject.quote(vaultKey != null ? vaultKey : "");
        final String qMid = JSONObject.quote(msgId != null ? msgId : "");
        final String qKind = JSONObject.quote(kind != null ? kind : "");
        act.runOnUiThread(() -> {
            try {
                if (act.webView != null) {
                    act.webView.evaluateJavascript(
                        "(function(){try{if(typeof window.__onNativeMediaUploadDone==='function')window.__onNativeMediaUploadDone(" + qUid + "," + qVk + "," + qMid + "," + qKind + "," + (ok ? "true" : "false") + ");}catch(e){}})();",
                        null
                    );
                }
            } catch (Throwable ignored) {}
        });
    }

    private static volatile long lastOversizedDeltaNudgeMs = 0L;

    public static void deliverIncomingFromService(final String title, final String body, final String rawPro2Json) {
        final MainActivity act = activeInstance;
        if (act == null) return;
        if (rawPro2Json != null && rawPro2Json.length() > 65536) {
            final long nowMs = System.currentTimeMillis();
            if ((nowMs - lastOversizedDeltaNudgeMs) < 2500L) return;
            lastOversizedDeltaNudgeMs = nowMs;
            act.runOnUiThread(() -> {
                try {
                    if (act.webView != null) {
                        act.webView.evaluateJavascript(
                            "(function(){try{if(typeof window.__pullFastChatDeltaNow==='function'){window.__pullFastChatDeltaNow(true,true);}}catch(e){}})();",
                            null
                        );
                    }
                } catch (Exception ignored) {}
            });
            return;
        }
        final String safeTitle = JSONObject.quote(title != null ? title : "");
        final String safeBody = JSONObject.quote(body != null ? body : "");
        final String safeJson = JSONObject.quote(rawPro2Json != null ? rawPro2Json : "");
        act.runOnUiThread(() -> {
            try {
                if (act.webView != null) {
                    act.webView.evaluateJavascript(
                        "(function(){try{if(typeof window.__onNativeServiceIncoming==='function'){window.__onNativeServiceIncoming(" + safeTitle + "," + safeBody + "," + safeJson + ");}else if(typeof window.__pullFastChatDeltaNow==='function'){window.__pullFastChatDeltaNow(true,true);}}catch(e){}})();",
                        null
                    );
                }
            } catch (Exception ignored) {}
        });
    }

    public static void notifyNativeOutboxAckToWebView(final String msgId) {
        if (!isActivelyVisibleOnScreen() || msgId == null || msgId.isEmpty()) return;
        final MainActivity act = activeInstance;
        if (act != null) {
            final String qMid = JSONObject.quote(msgId);
            act.runOnUiThread(() -> {
                try {
                    if (act.webView != null) {
                        act.webView.evaluateJavascript(
                                "(function(){try{if(typeof window.__ackReliableMsgWalFromNative106==='function')window.__ackReliableMsgWalFromNative106(" + qMid + ");}catch(e){}})();",
                                null
                        );
                    }
                } catch (Exception ignored) {}
            });
        }
    }

    public static void notifyNetworkHandoverToWebView() {
        if (!isActivelyVisibleOnScreen()) return;
        final MainActivity act = activeInstance;
        if (act != null) {
            act.runOnUiThread(() -> {
                try {
                    if (act.webView != null) {
                        act.webView.evaluateJavascript(
                                "(function(){try{if(typeof window.__onNativeNetworkHandover==='function')window.__onNativeNetworkHandover();else if(typeof window.__healAndVerifyAllTransportsNow==='function')window.__healAndVerifyAllTransportsNow(true);}catch(e){}})();",
                                null
                        );
                    }
                } catch (Exception ignored) {}
            });
        }
    }

    private void maybeTriggerForegroundOtaCheck() {
        long nowMs = System.currentTimeMillis();
        if ((nowMs - sLastOtaCheckMs) < 25000L) return;
        sLastOtaCheckMs = nowMs;
        final int curVer = (sCachedBestHtmlVer >= MIN_BUNDLED_PRIME_SCORE) ? sCachedBestHtmlVer : MIN_BUNDLED_PRIME_SCORE;
        new Thread(() -> {
            try {
                Thread.sleep(1200L);
                pullLatestOtaHtmlIfNewer(curVer, false);
            } catch (Throwable ignored) {}
        }, "ChanwanResumeOta").start();
    }

    public static void nudgeForegroundWebViewSync() {
        long nowNudge = android.os.SystemClock.uptimeMillis();
        if ((nowNudge - sLastFgNudgeMs) < 2600L) return;
        sLastFgNudgeMs = nowNudge;
        final MainActivity act = activeInstance;
        if (act != null) {
            act.runOnUiThread(() -> {
                try {
                    if (act.webView != null) {
                        act.webView.evaluateJavascript(
                                "(function(){try{if(typeof window.__consumePendingNativeIncomingNow==='function')window.__consumePendingNativeIncomingNow(false);if(typeof window.__runInstantZeroGapMessengerSyncV50==='function'){window.__runInstantZeroGapMessengerSyncV50('native_resume');}else{if(typeof window.__healAndVerifyAllTransportsNow==='function')window.__healAndVerifyAllTransportsNow(true);if(typeof window.__consumePendingNativeIncomingNow==='function')window.__consumePendingNativeIncomingNow();if(typeof window.__pullFastChatDeltaNow==='function')window.__pullFastChatDeltaNow(true);if(typeof window.__emitChatReadIfVisible==='function')window.__emitChatReadIfVisible(true);}}catch(e){}})();",
                                null
                        );
                    }
                } catch (Exception ignored) {}
            });
        }
    }

    public static boolean dispatchBackgroundDirectReplyToWebView(final String replyText) {
        final MainActivity act = activeInstance;
        if (act == null || act.webView == null || replyText == null || replyText.trim().isEmpty()) {
            return false;
        }
        final String safeTxt = JSONObject.quote(replyText.trim());
        act.runOnUiThread(() -> {
            try {
                act.webView.evaluateJavascript(
                        "(function(){try{if(typeof window.__sendSilentBackgroundReply==='function'){window.__sendSilentBackgroundReply(" + safeTxt + ");}}catch(e){}})();",
                        null
                );
            } catch (Exception ignored) {}
        });
        return true;
    }

    private void requestRuntimePermissions() {
        if (Build.VERSION.SDK_INT >= 23) {
            List<String> need = new ArrayList<>();
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                need.add(Manifest.permission.POST_NOTIFICATIONS);
            }
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                need.add(Manifest.permission.RECORD_AUDIO);
            }
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                need.add(Manifest.permission.CAMERA);
            }
            if (!need.isEmpty()) {
                requestPermissions(need.toArray(new String[0]), PERM_REQ);
            }
            uiHandler.postDelayed(this::maybeRequestBatteryExemptionOnce, 1800L);
        }
    }

    private void maybeRequestBatteryExemptionOnce() {
        if (Build.VERSION.SDK_INT < 23) return;
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                if (!prefs.getBoolean("asked_ignore_battery_v14", false)) {
                    prefs.edit().putBoolean("asked_ignore_battery_v14", true).apply();
                    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    i.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static volatile boolean sBgShieldInstalled = false;

    private void installNativeBgCrashShield() {
        if (sBgShieldInstalled) return;
        sBgShieldInstalled = true;
        final Thread.UncaughtExceptionHandler prevHandler = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                boolean isMain = (thread == Looper.getMainLooper().getThread());
                String msg = (throwable != null && throwable.getMessage() != null)
                        ? throwable.getMessage()
                        : (throwable != null ? throwable.getClass().getSimpleName() : "NativeError");
                getSharedPreferences("cw_prefs", MODE_PRIVATE)
                        .edit()
                        .putString("last_native_bg_err", "[" + (thread != null ? thread.getName() : "bg") + "] " + msg)
                        .apply();
                if (!isMain) {
                    // Absorb non-UI worker thread faults cleanly without crashing the Activity!
                    return;
                }
            } catch (Throwable ignored) {}
            if (prevHandler != null) prevHandler.uncaughtException(thread, throwable);
        });
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (!isAppInForeground && level >= TRIM_MEMORY_UI_HIDDEN) {
            uiHandler.post(() -> {
                try {
                    if (webView != null && !isAppInForeground) {
                        if (level >= TRIM_MEMORY_BACKGROUND) {
                            webView.clearCache(false);
                        }
                        webView.evaluateJavascript("if(typeof window.__runAppTurboSpeedUp==='function')window.__runAppTurboSpeedUp({autoLowMem:true});", null);
                    }
                } catch (Throwable ignored) {}
            });
        }
    }

    private void startPushService() {
        try {
            Intent svc = new Intent(this, ChanwanPushService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svc);
            } else {
                startService(svc);
            }
        } catch (Throwable ignored) {}
    }

    private void openSystemAppSettingsForMic() {
        waitingSettingsMicReturn = true;
        String role = getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan");
        String msg = "jingchan".equals(role)
                ? "请在「权限 → 麦克风」中点允许，返回即可录音 💜"
                : "「권한 → 마이크 → 허용」을 켜고 뒤로 돌아오면 바로 녹음돼요 💜";
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
        try {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.fromParts("package", getPackageName(), null));
            startActivity(intent);
        } catch (Exception ignored) {}
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == MIC_PERM_REQ) {
            boolean granted = grantResults != null && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (pendingWebPermReq != null) {
                final PermissionRequest req = pendingWebPermReq;
                pendingWebPermReq = null;
                runOnUiThread(() -> {
                    try {
                        if (granted) req.grant(req.getResources());
                        else req.deny();
                    } catch (Exception ignored) {}
                });
            }
            if (waitingSpeechPermGrant) {
                waitingSpeechPermGrant = false;
                final String sLang = pendingSpeechLangAfterPerm;
                final String sTarget = pendingSpeechTargetAfterPerm;
                pendingSpeechLangAfterPerm = "";
                pendingSpeechTargetAfterPerm = "";
                if (granted) {
                    startNativeSpeechInternal(sLang, sTarget);
                } else {
                    notifyJsSpeechEnd(sTarget, "not-allowed");
                    if (Build.VERSION.SDK_INT >= 23 && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
                        runOnUiThread(this::openSystemAppSettingsForMic);
                    }
                }
                return;
            }
            if (granted) {
                if (openDialogAfterPermGrant) {
                    openDialogAfterPermGrant = false;
                    runOnUiThread(this::launchBuiltInVoiceRecorderDialog);
                } else if (webView != null) {
                    webView.post(() -> {
                        try { webView.evaluateJavascript("if(typeof window.__onNativeMicGranted==='function')window.__onNativeMicGranted();", null); } catch (Exception ignored) {}
                    });
                }
            } else if (Build.VERSION.SDK_INT >= 23 && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
                runOnUiThread(this::openSystemAppSettingsForMic);
            }
        } else if (requestCode == CAM_PERM_FOR_CAPTURE_REQ) {
            boolean camGranted = grantResults != null && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (waitingCapturePermGrant) {
                waitingCapturePermGrant = false;
                if (camGranted) {
                    launchDirectCameraCapture(pendingCaptureIsVideo);
                } else {
                    if (filePathCallback != null) {
                        filePathCallback.onReceiveValue(null);
                        filePathCallback = null;
                    }
                    String role = getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan");
                    Toast.makeText(this, "jingchan".equals(role) ? "请允许相机权限后再拍摄 📸" : "카메라 권한을 허용하면 바로 사진·동영상을 촬영할 수 있어요 📸", Toast.LENGTH_LONG).show();
                }
            }
        }
    }

    private boolean targetCacheFileExists(String fn) {
        if (fn == null || fn.isEmpty()) return false;
        File f = new File(getCacheDir(), fn);
        return f.exists() && f.length() > 0L;
    }

    private static void deleteDirContentsSafe(File dir, long minAgeMs, long nowMs) {
        if (dir == null || !dir.exists()) return;
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            if (f == null) continue;
            if (f.isDirectory()) {
                deleteDirContentsSafe(f, minAgeMs, nowMs);
                if (minAgeMs <= 0L || (nowMs - f.lastModified()) >= minAgeMs) {
                    try { f.delete(); } catch (Throwable ignored) {}
                }
            } else if (minAgeMs <= 0L || (nowMs - f.lastModified()) >= minAgeMs) {
                try { f.delete(); } catch (Throwable ignored) {}
            }
        }
    }

    private void autoSweepWebViewDiskJunkInternal(boolean aggressiveUpgrade) {
        try {
            long now = System.currentTimeMillis();
            long ageFloor = aggressiveUpgrade ? 0L : 1800000L;
            // 1) Clean getCacheDir() temp camera, voice, APK download leftovers & WebView HTTP cache subfolders
            File cDir = getCacheDir();
            if (cDir != null && cDir.exists()) {
                File[] cFiles = cDir.listFiles();
                if (cFiles != null) {
                    for (File f : cFiles) {
                        if (f == null) continue;
                        String n = f.getName();
                        if (f.isDirectory()) {
                            String nl = n.toLowerCase();
                            if (nl.contains("webview") || nl.contains("org.chromium") || nl.contains("cache") || nl.contains("crash")) {
                                deleteDirContentsSafe(f, ageFloor, now);
                            }
                        } else if (n.endsWith(".tmp") || n.equals("cw_cam_photo.jpg") || n.equals("cw_cam_video.mp4")
                                || ((n.startsWith("cw_cam_photo_") || n.startsWith("cw_cam_video_") || n.startsWith("cw_voice_rec_") || n.equals("chanwan-update.apk"))
                                && (now - f.lastModified()) > (aggressiveUpgrade ? 600000L : 3600000L))) {
                            try { f.delete(); } catch (Throwable ignored) {}
                        }
                    }
                }
            }
            // 2) Clean getCodeCacheDir() stale V8/JIT bytecode cache
            if (Build.VERSION.SDK_INT >= 21) {
                deleteDirContentsSafe(getCodeCacheDir(), ageFloor, now);
            }
            // 3) Do NOT delete live app_webview internal folders directly from filesystem while Chromium holds file locks (webView.clearCache(true) handles internal HTTP/Code cache safely).
            // 4) Clean temp OTA files in getFilesDir()
            File fDir = getFilesDir();
            if (fDir != null && fDir.exists()) {
                File[] fList = fDir.listFiles();
                if (fList != null) {
                    for (File f : fList) {
                        if (f != null && f.isFile()) {
                            String fn = f.getName();
                            if ((fn.endsWith(".tmp") || fn.endsWith(".bg_tmp")) && (now - f.lastModified()) > 300000L) {
                                try { f.delete(); } catch (Throwable ignored) {}
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private void pruneOldCameraTempFiles() {
        autoSweepWebViewDiskJunkInternal(false);
    }

    private boolean copyContentUriToCacheFile(Uri srcUri, File dstFile) {
        if (srcUri == null || dstFile == null) return false;
        InputStream in = null;
        FileOutputStream out = null;
        try {
            in = getContentResolver().openInputStream(srcUri);
            if (in == null) return false;
            out = new FileOutputStream(dstFile);
            byte[] buf = new byte[65536];
            int n;
            long total = 0L;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                total += n;
            }
            out.flush();
            return total > 0L;
        } catch (Throwable ignored) {
            return false;
        } finally {
            if (in != null) { try { in.close(); } catch (Throwable ignoredI) {} }
            if (out != null) { try { out.close(); } catch (Throwable ignoredO) {} }
        }
    }

    private Intent buildCameraCaptureIntent(boolean isVideo) {
        try {
            pruneOldCameraTempFiles();
            long ts = System.currentTimeMillis();
            if (isVideo) {
                String cacheFn = "cw_cam_video_" + ts + ".mp4";
                String provSeg = "capture_video_" + ts + ".mp4";
                pendingCaptureVideoUri = Uri.parse("content://com.chanwan.shiguang.apkprovider/" + provSeg);
                pendingCapturePhotoUri = null;
                getSharedPreferences("cw_prefs", MODE_PRIVATE).edit()
                        .putString("pending_cam_cache_fn_v108", cacheFn)
                        .putString("pending_cam_prov_seg_v108", provSeg)
                        .putBoolean("pending_cam_is_vid_v108", true)
                        .putLong("pending_cam_ts_v108", ts)
                        .apply();
                Intent vIntent = new Intent(MediaStore.ACTION_VIDEO_CAPTURE);
                vIntent.putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 0);
                vIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                return vIntent;
            } else {
                String cacheFn = "cw_cam_photo_" + ts + ".jpg";
                String provSeg = "capture_photo_" + ts + ".jpg";
                File pf = new File(getCacheDir(), cacheFn);
                if (pf.exists()) pf.delete();
                pf.createNewFile();
                pendingCapturePhotoUri = Uri.parse("content://com.chanwan.shiguang.apkprovider/" + provSeg);
                pendingCaptureVideoUri = null;
                getSharedPreferences("cw_prefs", MODE_PRIVATE).edit()
                        .putString("pending_cam_cache_fn_v108", cacheFn)
                        .putString("pending_cam_prov_seg_v108", provSeg)
                        .putBoolean("pending_cam_is_vid_v108", false)
                        .putLong("pending_cam_ts_v108", ts)
                        .apply();
                Intent pIntent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                pIntent.putExtra(MediaStore.EXTRA_OUTPUT, pendingCapturePhotoUri);
                pIntent.setClipData(ClipData.newRawUri("", pendingCapturePhotoUri));
                pIntent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                return pIntent;
            }
        } catch (Exception e) {
            return null;
        }
    }

    private boolean launchDirectCameraCapture(boolean isVideo) {
        try {
            Intent camIntent = buildCameraCaptureIntent(isVideo);
            if (camIntent == null) throw new RuntimeException("cam_intent_null");
            startActivityForResult(camIntent, FILE_CHOOSER_REQ);
            return true;
        } catch (Exception e) {
            pendingCapturePhotoUri = null;
            pendingCaptureVideoUri = null;
            if (filePathCallback != null) {
                filePathCallback.onReceiveValue(null);
                filePathCallback = null;
            }
            String role = getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan");
            Toast.makeText(this, "jingchan".equals(role) ? "无法打开相机，请重试" : "카메라 앱을 열지 못했어요. 다시 시도해 주세요.", Toast.LENGTH_SHORT).show();
            return true;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_CHOOSER_REQ) {
            SharedPreferences camPrefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
            String savedCacheFn = camPrefs.getString("pending_cam_cache_fn_v108", "");
            String savedProvSeg = camPrefs.getString("pending_cam_prov_seg_v108", "");
            boolean savedIsVid = camPrefs.getBoolean("pending_cam_is_vid_v108", false);
            long savedCamTs = camPrefs.getLong("pending_cam_ts_v108", 0L);
            boolean wasDirectCam = savedCacheFn != null && !savedCacheFn.isEmpty() && (System.currentTimeMillis() - savedCamTs) < 900000L;
            if (wasDirectCam) {
                camPrefs.edit()
                        .remove("pending_cam_cache_fn_v108")
                        .remove("pending_cam_prov_seg_v108")
                        .apply();
            }

            Uri[] results = null;
            Uri rescuedProviderUri = null;

            if (resultCode == RESULT_OK && wasDirectCam) {
                File targetCacheFile = new File(getCacheDir(), savedCacheFn);
                Uri targetProvUri = Uri.parse("content://com.chanwan.shiguang.apkprovider/" + savedProvSeg);
                Uri returnedUri = null;
                if (data != null) {
                    if (data.getData() != null) returnedUri = data.getData();
                    else if (data.getClipData() != null && data.getClipData().getItemCount() > 0) {
                        returnedUri = data.getClipData().getItemAt(0).getUri();
                    }
                }
                if (targetCacheFile.exists() && targetCacheFile.length() > 0L) {
                    rescuedProviderUri = targetProvUri;
                } else if (returnedUri != null) {
                    if (copyContentUriToCacheFile(returnedUri, targetCacheFile) && targetCacheFile.length() > 0L) {
                        rescuedProviderUri = targetProvUri;
                    } else {
                        rescuedProviderUri = returnedUri;
                    }
                } else if (!savedIsVid && data != null && data.getExtras() != null) {
                    Object bmpObj = data.getExtras().get("data");
                    if (bmpObj instanceof Bitmap) {
                        FileOutputStream bmpOut = null;
                        try {
                            bmpOut = new FileOutputStream(targetCacheFile);
                            ((Bitmap) bmpObj).compress(Bitmap.CompressFormat.JPEG, 92, bmpOut);
                            bmpOut.flush();
                            if (targetCacheFile.length() > 0L) rescuedProviderUri = targetProvUri;
                        } catch (Throwable ignoredBmp) {
                        } finally {
                            if (bmpOut != null) { try { bmpOut.close(); } catch (Throwable ignoredBo) {} }
                        }
                    }
                }
                if (rescuedProviderUri != null) {
                    results = new Uri[]{rescuedProviderUri};
                }
            }

            if (resultCode == RESULT_OK && results == null && data != null) {
                if (data.getClipData() != null) {
                    ClipData clip = data.getClipData();
                    int cnt = clip.getItemCount();
                    results = new Uri[cnt];
                    long batchTs = System.currentTimeMillis();
                    for (int i = 0; i < cnt; i++) {
                        Uri rawU = clip.getItemAt(i).getUri();
                        Uri safeU = rawU;
                        if (rawU != null) {
                            try {
                                String mime = getContentResolver().getType(rawU);
                                String ext = ".jpg";
                                if (mime != null) {
                                    String ml = mime.toLowerCase();
                                    if (ml.contains("png")) ext = ".png";
                                    else if (ml.contains("gif")) ext = ".gif";
                                    else if (ml.contains("webp")) ext = ".webp";
                                    else if (ml.contains("heic") || ml.contains("heif")) ext = ".heic";
                                    else if (ml.contains("video") || ml.contains("mp4") || ml.contains("quicktime")) ext = ".mp4";
                                }
                                String cFn = "cw_pick_" + batchTs + "_" + i + ext;
                                File dstF = new File(getCacheDir(), cFn);
                                if (!".mp4".equals(ext) && copyContentUriToCacheFile(rawU, dstF) && dstF.length() > 0L) {
                                    safeU = Uri.parse("content://com.chanwan.shiguang.apkprovider/multi_pick_" + batchTs + "_" + i + ext);
                                }
                            } catch (Throwable ignoredCopy) {}
                        }
                        results[i] = safeU;
                    }
                } else if (data.getData() != null) {
                    results = new Uri[]{data.getData()};
                }
            }
            if (results == null) {
                results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            }

            pendingCapturePhotoUri = null;
            pendingCaptureVideoUri = null;
            fileChooserInFlight = false;
            if (webView != null) {
                try { webView.onResume(); webView.resumeTimers(); } catch (Throwable ignoredWr) {}
            }

            if (filePathCallback != null) {
                ValueCallback<Uri[]> cbNow = filePathCallback;
                filePathCallback = null;
                try { cbNow.onReceiveValue(results); } catch (Throwable ignoredDeliver) {}
            } else if (resultCode == RESULT_OK && wasDirectCam && targetCacheFileExists(savedCacheFn)) {
                try {
                    File rf = new File(getCacheDir(), savedCacheFn);
                    if (rf.length() > 0L && rf.length() <= 54000000L) {
                        JSONObject rj = new JSONObject();
                        rj.put("cacheFn", savedCacheFn);
                        rj.put("isVideo", savedIsVid);
                        rj.put("ts", System.currentTimeMillis());
                        camPrefs.edit().putString("rescued_cam_capture_v108", rj.toString()).apply();
                        if (webView != null) {
                            webView.postDelayed(() -> {
                                try {
                                    webView.evaluateJavascript("if(typeof window.__drainRescuedNativeCameraCapture108==='function')window.__drainRescuedNativeCameraCapture108();", null);
                                } catch (Throwable ignoredJs) {}
                            }, 650L);
                        }
                    }
                } catch (Throwable ignoredRes) {}
            }
        } else if (requestCode == SPEECH_REC_INTENT_REQ) {
            final String tId = activeSpeechTargetId;
            if (tId == null || tId.isEmpty()) return;
            activeSpeechTargetId = "";
            String bestText = "";
            if (resultCode == RESULT_OK && data != null) {
                ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if (matches != null && !matches.isEmpty() && matches.get(0) != null) {
                    bestText = matches.get(0).trim();
                }
            }
            if (!bestText.isEmpty()) {
                notifyJsSpeechResult(tId, bestText, true);
                notifyJsSpeechEnd(tId, "");
            } else {
                notifyJsSpeechEnd(tId, resultCode == RESULT_CANCELED ? "aborted" : "no-speech");
            }
        } else {
            super.onActivityResult(requestCode, resultCode, data);
        }
    }

    private void applySystemBarAppearance233(final int bgColor, final boolean isDark) {
        try {
            android.view.Window w = getWindow();
            if (w == null) return;
            if (Build.VERSION.SDK_INT >= 21) {
                w.setStatusBarColor(bgColor);
                w.setNavigationBarColor(bgColor);
            }
            View decor = w.getDecorView();
            if (decor == null) return;
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController ctrl = decor.getWindowInsetsController();
                if (ctrl != null) {
                    int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    ctrl.setSystemBarsAppearance(isDark ? 0 : mask, mask);
                }
            } else if (Build.VERSION.SDK_INT >= 23) {
                int vis = decor.getSystemUiVisibility();
                int lightStatus = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                int lightNav = (Build.VERSION.SDK_INT >= 26) ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0;
                if (isDark) {
                    vis &= ~(lightStatus | lightNav);
                } else {
                    vis |= (lightStatus | lightNav);
                }
                decor.setSystemUiVisibility(vis);
            }
        } catch (Throwable ignored) {}
    }

    private void applyImmersiveSystemUi(boolean enable) {
        try {
            if (rootLayout != null) {
                rootLayout.setFitsSystemWindows(false);
                rootLayout.requestApplyInsets();
            }
            View decor = getWindow().getDecorView();
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController ctrl = decor.getWindowInsetsController();
                if (ctrl != null) {
                    if (enable) {
                        ctrl.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                        ctrl.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    } else {
                        ctrl.show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    }
                    return;
                }
            }
            if (enable) {
                decor.setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_FULLSCREEN);
            } else {
                decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
            }
        } catch (Throwable ignored) {}
    }

    private volatile Ringtone activeSystemNotifRingtone = null;
    private volatile MediaPlayer activeSystemNotifPlayer = null;

    private void stopActiveSystemNotifAudioInternal() {
        MediaPlayer prevMp = activeSystemNotifPlayer;
        activeSystemNotifPlayer = null;
        if (prevMp != null) {
            try {
                if (prevMp.isPlaying()) prevMp.stop();
            } catch (Throwable ignoredMpStop) {}
            try {
                prevMp.release();
            } catch (Throwable ignoredMpRel) {}
        }
        Ringtone prevRt = activeSystemNotifRingtone;
        activeSystemNotifRingtone = null;
        if (prevRt != null) {
            try {
                if (prevRt.isPlaying()) prevRt.stop();
            } catch (Throwable ignoredRtStop) {}
        }
    }

    private boolean tryPlayUriWithNotificationStream(Uri targetUri) {
        if (targetUri == null) return false;
        MediaPlayer mp = null;
        try {
            mp = new MediaPlayer();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                AudioAttributes aa = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                mp.setAudioAttributes(aa);
            } else {
                mp.setAudioStreamType(AudioManager.STREAM_NOTIFICATION);
            }
            mp.setLooping(false);
            mp.setDataSource(MainActivity.this, targetUri);
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer player) {
                    try { player.release(); } catch (Throwable ignored) {}
                    if (activeSystemNotifPlayer == player) activeSystemNotifPlayer = null;
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer player, int what, int extra) {
                    try { player.release(); } catch (Throwable ignored) {}
                    if (activeSystemNotifPlayer == player) activeSystemNotifPlayer = null;
                    return true;
                }
            });
            mp.prepare();
            activeSystemNotifPlayer = mp;
            mp.start();
            return true;
        } catch (Throwable err) {
            if (mp != null) {
                try { mp.release(); } catch (Throwable ignoredRel) {}
            }
            return false;
        }
    }

    private int resolvePhoneRingerStateInternal() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm != null) {
                int filter = nm.getCurrentInterruptionFilter();
                if (filter == NotificationManager.INTERRUPTION_FILTER_NONE || filter == NotificationManager.INTERRUPTION_FILTER_ALARMS) {
                    return 0;
                }
                if (filter == NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        NotificationChannel ch = nm.getNotificationChannel(ChanwanPushService.resolveSyncedMsgChannelId(this));
                        if (ch == null || !ch.canBypassDnd()) {
                            return 0;
                        }
                    } else {
                        return 0;
                    }
                }
            }
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) {
                int rm = am.getRingerMode();
                if (rm == AudioManager.RINGER_MODE_SILENT) {
                    return 0;
                }
                if (rm == AudioManager.RINGER_MODE_VIBRATE) {
                    return 1;
                }
                int nVol = am.getStreamVolume(AudioManager.STREAM_NOTIFICATION);
                if (nVol <= 0) {
                    return 1;
                }
            }
        } catch (Throwable ignored) {}
        return 2;
    }

    private void triggerPhoneNotifVibrationInternal() {
        try {
            Vibrator vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vib == null || !vib.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                AudioAttributes aa = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                vib.vibrate(VibrationEffect.createWaveform(new long[]{0L, 130L, 65L, 130L}, -1), aa);
            } else {
                vib.vibrate(210L);
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void onProvideAssistContent(AssistContent outContent) {
        // Royal · v71: Instant 0ms no-op prevents Samsung Smart Capture / Bixby screenshot Assist IPC stall
    }

    @Override
    public void onProvideAssistData(Bundle data) {
        // Royal · v71: Instant 0ms no-op prevents screenshot Assist data bundle stall
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        final boolean unlockedNow = isDeviceUnlockedAndInteractive();
        if (!hasFocus) {
            if (unlockedNow && !wasPausedSinceLastFocus) {
                // Transient system overlay (Samsung Screenshot Toolbar / volume HUD) — keep app warm & zero IPC churn
                lastTransientFocusLostUptimeMs = SystemClock.uptimeMillis();
                return;
            }
            updateForegroundState(false);
            if (!unlockedNow && webView != null) {
                try { webView.evaluateJavascript("if(typeof window.__onNativeAppVisibilityChanged==='function')window.__onNativeAppVisibilityChanged(false);", null); } catch (Throwable ignored) {}
            }
            return;
        }
        final boolean isTransientOverlayReturn = !wasPausedSinceLastFocus
                && lastTransientFocusLostUptimeMs > 0L
                && (SystemClock.uptimeMillis() - lastTransientFocusLostUptimeMs) < 15000L;
        wasPausedSinceLastFocus = false;
        lastTransientFocusLostUptimeMs = 0L;
        final boolean trulyActiveNow = unlockedNow;
        updateForegroundState(trulyActiveNow);
        if (hasFocus && (customVideoFsView != null)) {
            applyImmersiveSystemUi(true);
        }
        if (isTransientOverlayReturn) {
            return;
        }
        if (trulyActiveNow) {
            if (webView != null) {
                try { webView.onResume(); webView.resumeTimers(); } catch (Exception ignored) {}
                try { webView.evaluateJavascript("if(typeof window.__onNativeAppVisibilityChanged==='function')window.__onNativeAppVisibilityChanged(true);", null); } catch (Throwable ignored) {}
            }
            enableHighRefreshRateDisplay();
            nudgeForegroundWebViewSync();
        }
        if (webView != null) {
            webView.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (webView != null) {
                            webView.evaluateJavascript("if(window.__syncPhoneNotifStatusUI)window.__syncPhoneNotifStatusUI();", null);
                        }
                    } catch (Throwable ignored) {}
                }
            });
        }
    }

    private void exitCustomVideoFullscreen() {
        if (customVideoFsView == null) return;
        if (rootLayout != null) {
            try { rootLayout.removeView(customVideoFsView); } catch (Exception ignored) {}
        }
        customVideoFsView = null;
        if (customVideoFsCallback != null) {
            try { customVideoFsCallback.onCustomViewHidden(); } catch (Exception ignored) {}
            customVideoFsCallback = null;
        }
        if (webView != null) webView.setVisibility(View.VISIBLE);
        applyImmersiveSystemUi(false);
    }

    private long lastRootBackPressMs = 0L;

    private void performSuperBackPress() {
        if (mediaUploadInProgress) {
            try {
                moveTaskToBack(true);
            } catch (Throwable ignored) {
                super.onBackPressed();
            }
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public void onBackPressed() {
        if (customVideoFsView != null) {
            exitCustomVideoFullscreen();
            return;
        }
        if (webView != null) {
            try {
                webView.evaluateJavascript(
                    "(typeof window.__handleSmartBackGestureV84==='function')?window.__handleSmartBackGestureV84('native'):'none'",
                    new android.webkit.ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String res) {
                            String q = String.valueOf((char) 34);
                            String r = (res == null) ? "" : res.replace(q, "").trim();
                            if ("handled".equals(r) || "warned".equals(r)) {
                                return;
                            }
                            if ("exit".equals(r)) {
                                performSuperBackPress();
                                return;
                            }
                            if (webView.canGoBack()) {
                                webView.goBack();
                                return;
                            }
                            long now = System.currentTimeMillis();
                            if (now - lastRootBackPressMs < 2200L) {
                                performSuperBackPress();
                            } else {
                                lastRootBackPressMs = now;
                                android.widget.Toast.makeText(MainActivity.this, "한 번 더 누르면 앱이 종료돼요 / 再按一次退出", android.widget.Toast.LENGTH_SHORT).show();
                            }
                        }
                    }
                );
                return;
            } catch (Throwable ignored) {
            }
        }
        performSuperBackPress();
    }

    private class BgUploadSafeWebView extends WebView {
        BgUploadSafeWebView(Context context) {
            super(context);
        }

        @Override
        protected void onWindowVisibilityChanged(int visibility) {
            if (visibility != View.VISIBLE && mediaUploadInProgress) {
                super.onWindowVisibilityChanged(View.VISIBLE);
                return;
            }
            super.onWindowVisibilityChanged(visibility);
        }

        @Override
        public void onProvideVirtualStructure(ViewStructure structure) {
            // Royal · v71: Block synchronous 1-2.5s Chromium full-DOM AXTree Binder dump during OS screenshot / Smart Capture
        }

        @Override
        public void onProvideContentCaptureStructure(ViewStructure structure, int flags) {
            // Royal · v71: Zero UI-thread ContentCapture DOM walk
        }

        @Override
        public void onScrollCaptureSearch(Rect localVisibleRect, Point windowOffset, Consumer<ScrollCaptureTarget> targets) {
            // Royal · v71: Block Android 12+ synchronous Chromium ScrollCapture compositor freeze on screenshot
        }
    }

    private void setMediaUploadActiveOnUi(boolean active) {
        try {
            uiHandler.removeCallbacks(mediaUploadTimeoutReleaseTask);
            if (active) {
                mediaUploadInProgress = true;
                try {
                    PowerManager pm = (PowerManager) getApplicationContext().getSystemService(Context.POWER_SERVICE);
                    if (pm != null) {
                        if (mediaUploadWakeLock == null) {
                            mediaUploadWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ChanwanShiguang:BgMediaUpload");
                            mediaUploadWakeLock.setReferenceCounted(false);
                        }
                        mediaUploadWakeLock.acquire(180000L);
                    }
                } catch (Throwable ignoredWl) {}
                try {
                    WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                    if (wm != null) {
                        if (mediaUploadWifiLock == null) {
                            mediaUploadWifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "ChanwanShiguang:BgMediaWifi");
                            mediaUploadWifiLock.setReferenceCounted(false);
                        }
                        if (!mediaUploadWifiLock.isHeld()) mediaUploadWifiLock.acquire();
                    }
                } catch (Throwable ignoredWf) {}
                if (webView != null) {
                    try { webView.onResume(); webView.resumeTimers(); } catch (Throwable ignoredWv) {}
                }
                uiHandler.postDelayed(mediaUploadTimeoutReleaseTask, 180000L);
            } else {
                boolean wasUploading = mediaUploadInProgress;
                mediaUploadInProgress = false;
                try {
                    if (mediaUploadWakeLock != null && mediaUploadWakeLock.isHeld()) mediaUploadWakeLock.release();
                } catch (Throwable ignoredRel1) {}
                try {
                    if (mediaUploadWifiLock != null && mediaUploadWifiLock.isHeld()) mediaUploadWifiLock.release();
                } catch (Throwable ignoredRel2) {}
                if (wasUploading && !isAppInForeground && webView != null) {
                    try { webView.dispatchWindowVisibilityChanged(View.GONE); } catch (Throwable ignoredVis) {}
                    try { webView.onPause(); } catch (Throwable ignoredPs) {}
                }
            }
        } catch (Throwable ignoredOuter) {}
    }

    private static volatile long chatScreenUntil159;
    public static boolean reading159() {
        return android.os.SystemClock.elapsedRealtime() < chatScreenUntil159 && isActivelyTouchedForegroundScreen(25000L);
    }
    public class NativeBridge {
        @JavascriptInterface
        public boolean plain160(){return true;}

        @JavascriptInterface
        public void syncSupabaseConfig(String url, String key) {
            try {
                if (url == null || key == null) return;
                String u = url.trim();
                String k = key.trim();
                if (!u.startsWith("https://") || !u.contains(".supabase.co") || k.length() < 24) return;
                if (u.endsWith("/")) u = u.substring(0, u.length() - 1);
                SharedPreferences sp = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                sp.edit().putString("dyn_sb_url", u).putString("dyn_sb_key", k).apply();
                applySavedSbPrefs173(sp);
            } catch (Exception ignored) {}
        }
        @JavascriptInterface
        public void chatVisible159(boolean reading) {
            chatScreenUntil159 = reading ? android.os.SystemClock.elapsedRealtime()+7500L : 0L;
        }

        @JavascriptInterface
        public void setMediaUploadActive(final boolean active) {
            uiHandler.post(() -> setMediaUploadActiveOnUi(active));
        }

        @JavascriptInterface
        public boolean isMediaUploadActive() {
            return mediaUploadInProgress;
        }

        @JavascriptInterface
        public void setDeviceClientId(String cid) {
            if (cid == null) return;
            String clean = cid.trim();
            if (clean.isEmpty() || clean.length() > 96) return;
            SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
            String prev = prefs.getString("device_client_id", "");
            if (!clean.equals(prev)) {
                prefs.edit().putString("device_client_id", clean).apply();
            }
        }

        @JavascriptInterface
        public void setRole(String role) {
            if (role == null) return;
            String clean = role.trim().equals("jingchan") ? "jingchan" : "suwan";
            SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
            String prev = prefs.getString("role", "");
            if (!clean.equals(prev)) {
                prefs.edit().putString("role", clean).apply();
                startPushService();
            }
        }

        @JavascriptInterface
        public void setRoom(String room) {
            if (room == null) return;
            String clean = room.trim().replaceAll("[^a-zA-Z0-9_-]", "");
            if (clean.isEmpty()) clean = "chanwan-suwan-jingchan-live2026";
            SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
            String prev = prefs.getString("room", "");
            if (!clean.equals(prev)) {
                prefs.edit().putString("room", clean).apply();
                startPushService();
            }
        }

        @JavascriptInterface
        public boolean checkPush156(String room, String role, String id) {
            if (id == null || !id.matches("[0-9]{13}") || room == null || room.isEmpty()
                || !("jingchan".equals(role) || "suwan".equals(role))) return false;
            return startRepair156(room, role, id);
        }

        @JavascriptInterface
        public boolean repairPushService(String room, String role) {
            return startRepair156(room, role, "");
        }

        private boolean startRepair156(String room, String role, String id) {
            try {
                SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                SharedPreferences.Editor ed = prefs.edit();
                if (role != null && !role.trim().isEmpty()) {
                    ed.putString("role", role.trim().equals("jingchan") ? "jingchan" : "suwan");
                }
                if (room != null) {
                    String cleanRoom = room.trim().replaceAll("[^a-zA-Z0-9_-]", "");
                    if (!cleanRoom.isEmpty()) ed.putString("room", cleanRoom);
                }
                if (!id.isEmpty()) ed.putString("req156",id).putString("room156",room).putString("role156",role)
                    .remove("open156").remove("test156").remove("testResult156");
                ed.apply();
                runOnUiThread(() -> {
                    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PERM_REQ);
                    }
                    try {
                        Intent svc = new Intent(MainActivity.this, ChanwanPushService.class);
                        svc.putExtra("force_reconnect", true);
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            startForegroundService(svc);
                        } else {
                            startService(svc);
                        }
                    } catch (Throwable ignored) {}
                });
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public void clearNotifications() {
            if (!reading159()) return;
            final Context appCtx = getApplicationContext();
            BRIDGE_BG_EXEC.execute(() -> {
                try { ChanwanPushService.cancelAllMessageNotifs(appCtx); } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public void enqueueNativeSignalOutbox(final String room, final String msgId, final String pktJson) {
            final Context appCtx = getApplicationContext();
            BRIDGE_BG_EXEC.execute(() -> {
                try { ChanwanPushService.enqueueOutgoingSignalNative(appCtx, room, msgId, pktJson); } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public void ackNativeSignalOutbox(final String msgId) {
            final Context appCtx = getApplicationContext();
            BRIDGE_BG_EXEC.execute(() -> {
                try { ChanwanPushService.ackOutgoingSignalNative(appCtx, msgId); } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public String consumeNativeAckedOutboxIdsJson() {
            return ChanwanPushService.drainNativeAckedOutboxIds(MainActivity.this);
        }

        @JavascriptInterface
        public String consumeRescuedCameraCaptureDataUrlJson() {
            try {
                SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                String raw = prefs.getString("rescued_cam_capture_v108", "");
                if (raw == null || raw.isEmpty()) return "";
                prefs.edit().remove("rescued_cam_capture_v108").apply();
                JSONObject rj = new JSONObject(raw);
                String fn = rj.optString("cacheFn", "").replaceAll("[^a-zA-Z0-9._-]", "");
                boolean isVid = rj.optBoolean("isVideo", false);
                long ts = rj.optLong("ts", 0L);
                if (fn.isEmpty() || (System.currentTimeMillis() - ts) > 600000L) return "";
                File f = new File(getCacheDir(), fn);
                if (!f.exists() || f.length() <= 0L || f.length() > 54000000L) return "";
                JSONObject out = new JSONObject();
                out.put("isVideo", isVid);
                out.put("name", fn);
                out.put("streamUrl", "https://cw-local-cam.chanwan.local/" + fn);
                return out.toString();
            } catch (Throwable ignored) {
                return "";
            }
        }

        @JavascriptInterface
        public void syncReadStateToNative(final long readUpToTs, final String recentMsgIdsCsv) {
            final Context appCtx = getApplicationContext();
            BRIDGE_BG_EXEC.execute(() -> {
                try { ChanwanPushService.recordWebViewReadWatermark(appCtx, readUpToTs, recentMsgIdsCsv); } catch (Throwable ignored) {}
            });
        }

        @JavascriptInterface
        public void setNotifPrefs(boolean soundOn, boolean hidePreview) {
            try {
                SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                prefs.edit()
                        .putBoolean("notif_sound_on", soundOn)
                        .putBoolean("notif_hide_preview", hidePreview)
                        .apply();
            } catch (Throwable ignored) {}
        }

        private Uri registerCustomToneForSystemUi227(String dataUrl, String rawName) {
            if (dataUrl == null || !dataUrl.startsWith("data:")) return null;
            int comma = dataUrl.indexOf(',');
            if (comma <= 4) return null;
            String header = dataUrl.substring(5, comma).toLowerCase(Locale.US);
            String b64 = dataUrl.substring(comma + 1);
            byte[] audioBytes;
            try {
                audioBytes = Base64.decode(b64, Base64.DEFAULT);
            } catch (Throwable t) {
                return null;
            }
            if (audioBytes == null || audioBytes.length < 64) return null;
            String mime = "audio/mpeg";
            String ext = ".mp3";
            if (header.contains("wav")) { mime = "audio/wav"; ext = ".wav"; }
            else if (header.contains("ogg")) { mime = "audio/ogg"; ext = ".ogg"; }
            else if (header.contains("mp4") || header.contains("m4a") || header.contains("aac")) { mime = "audio/mp4"; ext = ".m4a"; }

            String baseTitle = "chanwan_custom_tone";
            if (rawName != null && !rawName.trim().isEmpty()) {
                String stripped = rawName.trim().replaceAll("\\.[a-zA-Z0-9]{2,4}$", "").replaceAll("[^a-zA-Z0-9가-힣\\u4e00-\\u9fff_-]", "_");
                if (!stripped.isEmpty()) baseTitle = "cw_" + stripped;
            }

            File localFile = new File(getFilesDir(), "cw_custom_notif_sound" + ext);
            try (FileOutputStream fos = new FileOutputStream(localFile)) {
                fos.write(audioBytes);
                fos.flush();
            } catch (Throwable ignoredLocal) {}

            if (Build.VERSION.SDK_INT >= 29) {
                try {
                    ContentResolver cr = getContentResolver();
                    String dispFn = baseTitle + ext;
                    try {
                        cr.delete(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                                MediaStore.MediaColumns.DISPLAY_NAME + "=?",
                                new String[]{dispFn});
                    } catch (Throwable ignoredDel) {}
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, dispFn);
                    cv.put(MediaStore.MediaColumns.TITLE, baseTitle);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_NOTIFICATIONS + "/Chanwan");
                    cv.put(MediaStore.Audio.AudioColumns.IS_NOTIFICATION, 1);
                    cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    Uri ins = cr.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cv);
                    if (ins != null) {
                        try (OutputStream os = cr.openOutputStream(ins)) {
                            if (os != null) {
                                os.write(audioBytes);
                                os.flush();
                            }
                        }
                        ContentValues done = new ContentValues();
                        done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                        cr.update(ins, done, null, null);
                        return ins;
                    }
                } catch (Throwable ignoredMs) {}
            }

            Uri provUri = Uri.parse("content://com.chanwan.shiguang.apkprovider/custom_notif_tone_" + System.currentTimeMillis() + ext);
            try {
                grantUriPermission("com.android.systemui", provUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignoredGrant) {}
            return provUri;
        }

        @JavascriptInterface
        public boolean setAppNotificationTone(final String toneKeyRaw, final String customDataUrl, final String customName) {
            try {
                String cleanKey = (toneKeyRaw != null && !toneKeyRaw.trim().isEmpty()) ? toneKeyRaw.trim() : "system";
                if (!"system".equals(cleanKey) && !"custom".equals(cleanKey) && !ChanwanPushService.isBuiltInRawToneKey227(cleanKey)) {
                    cleanKey = "system";
                }
                SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                SharedPreferences.Editor ed = prefs.edit();
                ed.putString("selected_app_tone_key", cleanKey);
                if ("custom".equals(cleanKey)) {
                    String safeName = (customName != null && !customName.trim().isEmpty()) ? customName.trim() : "custom_voice";
                    ed.putString("selected_app_tone_name", safeName);
                    if (customDataUrl != null && customDataUrl.startsWith("data:")) {
                        Uri regUri = registerCustomToneForSystemUi227(customDataUrl, safeName);
                        if (regUri != null) {
                            ed.putString("selected_app_tone_uri", regUri.toString());
                        }
                    }
                }
                ed.commit();
                ChanwanPushService.resolveSyncedMsgChannelId(MainActivity.this);
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public int getPhoneRingerState() {
            return resolvePhoneRingerStateInternal();
        }

        private boolean tryPlayViaSystemRingtoneService(Uri targetUri) {
            if (targetUri == null) return false;
            try {
                Ringtone rt = RingtoneManager.getRingtone(MainActivity.this, targetUri);
                if (rt == null) return false;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    rt.setLooping(false);
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    AudioAttributes aa = new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build();
                    rt.setAudioAttributes(aa);
                } else {
                    rt.setStreamType(AudioManager.STREAM_NOTIFICATION);
                }
                activeSystemNotifRingtone = rt;
                rt.play();
                return true;
            } catch (Throwable ignoredRt) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean playSystemNotificationAlert(final boolean allowVibrate) {
            try {
                final String activeChId = ChanwanPushService.resolveSyncedMsgChannelId(MainActivity.this);
                final int rState = resolvePhoneRingerStateInternal();
                if (rState <= 0) {
                    stopActiveSystemNotifAudioInternal();
                    return false;
                }
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                NotificationChannel ch = null;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
                    ch = nm.getNotificationChannel(activeChId);
                }
                final boolean shouldVib = allowVibrate && (ch == null || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && ch.shouldVibrate()));
                if (rState == 1) {
                    stopActiveSystemNotifAudioInternal();
                    if (shouldVib) {
                        triggerPhoneNotifVibrationInternal();
                        return true;
                    }
                    return false;
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && ch != null && ch.getImportance() < NotificationManager.IMPORTANCE_DEFAULT) {
                    stopActiveSystemNotifAudioInternal();
                    if (shouldVib) {
                        triggerPhoneNotifVibrationInternal();
                        return true;
                    }
                    return false;
                }
                final Uri defaultSysUri = Settings.System.DEFAULT_NOTIFICATION_URI != null
                        ? Settings.System.DEFAULT_NOTIFICATION_URI
                        : RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                Uri resolvedActualUri = null;
                try {
                    resolvedActualUri = RingtoneManager.getActualDefaultRingtoneUri(MainActivity.this, RingtoneManager.TYPE_NOTIFICATION);
                } catch (Throwable ignoredAct) {}
                final Uri actualSysUri = resolvedActualUri;
                Uri customChannelUri = null;
                boolean channelExplicitlySilent = false;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && ch != null) {
                    Uri chUri = ch.getSound();
                    if (chUri == null) {
                        channelExplicitlySilent = true;
                    } else if (!Settings.System.DEFAULT_NOTIFICATION_URI.equals(chUri)
                            && (defaultSysUri == null || !defaultSysUri.equals(chUri))
                            && (actualSysUri == null || !actualSysUri.equals(chUri))) {
                        customChannelUri = chUri;
                    }
                }
                final boolean isMutedChannel = channelExplicitlySilent;
                final Uri customChTarget = customChannelUri;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            stopActiveSystemNotifAudioInternal();
                            if (!isMutedChannel) {
                                boolean played = false;
                                // 1) If user set a distinct custom per-app channel sound, try it first via privileged Ringtone service & MediaPlayer
                                if (customChTarget != null) {
                                    played = tryPlayViaSystemRingtoneService(customChTarget);
                                    if (!played) played = tryPlayUriWithNotificationStream(customChTarget);
                                }
                                // 2) Default 1:1 Phone Notification Sound: ALWAYS pass Settings.System.DEFAULT_NOTIFICATION_URI to
                                //    RingtoneManager first so Android SystemUI's privileged IRingtonePlayer plays custom/Samsung/external
                                //    phone notification tones without READ_MEDIA_AUDIO SecurityException or AOSP fallback beep!
                                if (!played) {
                                    played = tryPlayViaSystemRingtoneService(defaultSysUri);
                                }
                                if (!played && actualSysUri != null) {
                                    played = tryPlayUriWithNotificationStream(actualSysUri);
                                }
                                if (!played && defaultSysUri != null) {
                                    tryPlayUriWithNotificationStream(defaultSysUri);
                                }
                            }
                            if (shouldVib) {
                                triggerPhoneNotifVibrationInternal();
                            }
                        } catch (Throwable ignoredUi) {}
                    }
                });
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        @JavascriptInterface
        public String getSystemNotificationStatusJson() {
            org.json.JSONObject obj = new org.json.JSONObject();
            try {
                String activeChId = ChanwanPushService.resolveSyncedMsgChannelId(MainActivity.this);
                int rState = resolvePhoneRingerStateInternal();
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                boolean areEnabled = true;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && nm != null) {
                    areEnabled = nm.areNotificationsEnabled();
                }
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    areEnabled = false;
                }
                boolean battFree = true;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && pm != null) {
                    battFree = pm.isIgnoringBatteryOptimizations(getPackageName());
                }
                boolean isDnd = false;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm != null) {
                    int filter = nm.getCurrentInterruptionFilter();
                    isDnd = (filter != NotificationManager.INTERRUPTION_FILTER_ALL && filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN);
                }
                int nVol = am != null ? am.getStreamVolume(AudioManager.STREAM_NOTIFICATION) : 0;
                int mVol = am != null ? am.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION) : 7;
                String modeStr = (rState <= 0) ? "silent" : ((rState == 1) ? "vibrate" : "sound");
                String titleStr = "";
                boolean chMuted = false;
                Uri defaultSysUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
                Uri actualSysUri = null;
                try {
                    actualSysUri = RingtoneManager.getActualDefaultRingtoneUri(MainActivity.this, RingtoneManager.TYPE_NOTIFICATION);
                } catch (Throwable ignoredAct) {}
                Uri sUri = actualSysUri != null ? actualSysUri : defaultSysUri;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && nm != null) {
                    NotificationChannel ch = nm.getNotificationChannel(activeChId);
                    if (ch != null) {
                        if (ch.getImportance() < NotificationManager.IMPORTANCE_DEFAULT || ch.getSound() == null) {
                            chMuted = true;
                        } else if (!Settings.System.DEFAULT_NOTIFICATION_URI.equals(ch.getSound())
                                && (defaultSysUri == null || !defaultSysUri.equals(ch.getSound()))
                                && (actualSysUri == null || !actualSysUri.equals(ch.getSound()))) {
                            sUri = ch.getSound();
                        }
                    }
                }
                if (sUri != null) {
                    Ringtone rt = RingtoneManager.getRingtone(MainActivity.this, sUri);
                    if (rt != null) {
                        String rawTitle = rt.getTitle(MainActivity.this);
                        if (rawTitle != null) titleStr = rawTitle.trim();
                    }
                }
                if ((titleStr.isEmpty() || "Default ringtone".equalsIgnoreCase(titleStr)) && defaultSysUri != null) {
                    Ringtone rtDef = RingtoneManager.getRingtone(MainActivity.this, defaultSysUri);
                    if (rtDef != null) {
                        String defTitle = rtDef.getTitle(MainActivity.this);
                        if (defTitle != null && !defTitle.trim().isEmpty()) titleStr = defTitle.trim();
                    }
                }
                android.content.SharedPreferences p137 = MainActivity.this.getSharedPreferences("cw_prefs", MODE_PRIVATE);
                boolean sound137 = p137.getBoolean("notif_sound_on", true);
                obj.put("native137",true);
                obj.put("cap156",true);
                if (p137.getString("room","").equals(p137.getString("room156","-"))
                    && p137.getString("role","").equals(p137.getString("role156","-"))) {
                    for(String key:new String[]{"req156","open156","test156","testResult156"})
                        obj.put(key,p137.getString(key,""));
                }
                obj.put("appSound137",sound137);
                if (nm != null) {
                    obj.put("areNotifsEnabled", areEnabled);
                    if (Build.VERSION.SDK_INT >= 26) {
                        NotificationChannel c137 = nm.getNotificationChannel(sound137 ? activeChId : ChanwanPushService.CH_MSG_SILENT);
                        if (c137 != null) {
                            obj.put("level137",c137.getImportance());
                            obj.put("vib137",c137.shouldVibrate());
                            obj.put("channelMuted",c137.getSound()==null || c137.getImportance()<3);
                        }
                    } else obj.put("channelMuted",!sound137);
                }
                if (pm != null) obj.put("batteryUnrestricted", battFree);
                if (p137.getString("role","suwan").equals(p137.getString("push137_role",""))
                    && p137.getString("room","").equals(p137.getString("push137_room",""))) {
                    obj.put("post137",p137.getString("push137_result","unknown"));
                    obj.put("postTime137",p137.getLong("push137_ts",0L));
                }
                String selToneKey227 = p137.getString("selected_app_tone_key", "system");
                boolean isJcPref227 = "jingchan".equals(p137.getString("role", "suwan"));
                String builtInLbl227 = ChanwanPushService.getBuiltInToneDisplayTitle227(selToneKey227, isJcPref227, p137);
                if (!builtInLbl227.isEmpty() && !chMuted) {
                    titleStr = builtInLbl227;
                }
                obj.put("selectedToneKey", selToneKey227);
                obj.put("osToneSynced227", true);
                obj.put("activeChannelId", activeChId);
                obj.put("ringerState", rState);
                obj.put("ringerMode", modeStr);
                obj.put("dnd", isDnd);
                obj.put("notifVol", nVol);
                obj.put("maxVol", mVol);
                obj.put("soundTitle", titleStr);
            } catch (Throwable ignored) {}
            return obj.toString();
        }

        @JavascriptInterface
        public void openSystemNotificationSoundSettings() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        startPushService();
                        String activeChId = ChanwanPushService.resolveSyncedMsgChannelId(MainActivity.this);
                        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PERM_REQ);
                        }
                        NotificationManager nmCheck = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                        boolean appLevelEnabled = (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) || (nmCheck == null) || nmCheck.areNotificationsEnabled();
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            if (!appLevelEnabled) {
                                Intent appNotifIntent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                                appNotifIntent.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                                startActivity(appNotifIntent);
                                return;
                            }
                            Intent chIntent = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
                            chIntent.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                            chIntent.putExtra(Settings.EXTRA_CHANNEL_ID, activeChId);
                            startActivity(chIntent);
                            return;
                        }
                    } catch (Throwable ignoredCh) {}
                    try {
                        Intent appIntent = new Intent("android.settings.APP_NOTIFICATION_SETTINGS");
                        appIntent.putExtra("android.provider.extra.APP_PACKAGE", getPackageName());
                        appIntent.putExtra("app_package", getPackageName());
                        appIntent.putExtra("app_uid", getApplicationInfo().uid);
                        startActivity(appIntent);
                        return;
                    } catch (Throwable ignoredApp) {}
                    try {
                        startActivity(new Intent(Settings.ACTION_SOUND_SETTINGS));
                    } catch (Throwable ignoredSnd) {}
                }
            });
        }

        @JavascriptInterface
        public void showOsNotification(String title, String body) {
            ChanwanPushService.postDirectFromWebView(MainActivity.this, title, body);
        }

        @JavascriptInterface
        public boolean scheduleTestNotification(final String title, final String body, final int delayMs) {
            try {
                startPushService();
                ChanwanPushService.scheduleDelayedDirectNotif(getApplicationContext(), title, body, Math.max(500, delayMs));
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean isForeground() {
            return isActivelyVisibleOnScreen();
        }

        @JavascriptInterface
        public String getNativeRealtimeLocationJson() {
            return "";
        }

        @JavascriptInterface
        public String getZeroPermNetworkCountryIso() {
            try {
                TelephonyManager tm = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
                if (tm != null) {
                    String netIso = tm.getNetworkCountryIso();
                    if (netIso != null && netIso.trim().length() >= 2) {
                        return netIso.trim().toLowerCase(Locale.US);
                    }
                }
            } catch (Throwable ignored) {}
            return "";
        }

        @JavascriptInterface
        public long getLastHumanTouchAgeMs() {
            long ts = lastNativeHumanTouchEpochMs;
            if (ts <= 0L) return 999999999L;
            return Math.max(0L, System.currentTimeMillis() - ts);
        }

        @JavascriptInterface
        public boolean hasMicPermission() {
            if (Build.VERSION.SDK_INT < 23) return true;
            return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface
        public void requestMicPermission() {
            if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread(() -> {
                    SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                    boolean askedOnce = prefs.getBoolean("mic_asked_once", false);
                    boolean canShowRationale = shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO);
                    prefs.edit().putBoolean("mic_asked_once", true).apply();
                    if (askedOnce && !canShowRationale) {
                        openSystemAppSettingsForMic();
                    } else {
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERM_REQ);
                    }
                });
            }
        }

        @JavascriptInterface
        public void setHoldToTalkArmed(boolean armed) {
            nativeHoldToTalkArmed = armed;
        }

        @JavascriptInterface
        public synchronized boolean startNativeAudioRecord() {
            if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                nativeHoldToTalkArmed = false;
                return false;
            }
            stopAndReleaseRecorder();
            try {
                final File cacheDir = getCacheDir();
                File outF = new File(cacheDir, "cw_voice_rec_" + System.currentTimeMillis() + ".m4a");
                MediaRecorder mr = new MediaRecorder();
                mr.setAudioSource(MediaRecorder.AudioSource.MIC);
                mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                mr.setAudioSamplingRate(16000);
                mr.setAudioEncodingBitRate(32000);
                mr.setOutputFile(outF.getAbsolutePath());
                mr.prepare();
                mr.start();
                nativeRecStartedAtMs = System.currentTimeMillis();
                nativeRecPausedAtMs = 0L;
                nativeRecFile = outF;
                nativeRecorder = mr;
                BRIDGE_BG_EXEC.execute(() -> {
                    try {
                        File[] stale = cacheDir.listFiles();
                        if (stale != null) {
                            long nowClean = System.currentTimeMillis();
                            for (File sf : stale) {
                                if (sf != null && !sf.equals(outF) && sf.getName().startsWith("cw_voice_rec_") && (nowClean - sf.lastModified()) > 120000L) {
                                    try { sf.delete(); } catch (Exception ignored) {}
                                }
                            }
                        }
                    } catch (Throwable ignoredClean) {}
                });
                return true;
            } catch (Exception e) {
                nativeHoldToTalkArmed = false;
                stopAndReleaseRecorder();
                return false;
            }
        }

        private String readRecordedFileToBase64(File recF) {
            if (recF == null || !recF.exists() || recF.length() < 160) return "";
            FileInputStream fis = null;
            try {
                byte[] buf = new byte[(int) recF.length()];
                fis = new FileInputStream(recF);
                int off = 0;
                while (off < buf.length) {
                    int r = fis.read(buf, off, buf.length - off);
                    if (r <= 0) break;
                    off += r;
                }
                if (off != buf.length) return "";
                return "data:audio/mp4;base64," + Base64.encodeToString(buf, Base64.NO_WRAP);
            } catch (Exception e) {
                return "";
            } finally {
                if (fis != null) {
                    try { fis.close(); } catch (Exception ignored) {}
                }
            }
        }

        @JavascriptInterface
        public synchronized void stopNativeAudioRecordAsync(final String reqId) {
            nativeHoldToTalkArmed = false;
            final long startedSnapMs = nativeRecStartedAtMs;
            final boolean wasPausedSnap = (nativeRecPausedAtMs > 0L);
            if (!wasPausedSnap && startedSnapMs > 0L) {
                pauseActiveRecorderImmediatelyOnRelease();
            }
            final MediaRecorder mr = nativeRecorder;
            final File recF = nativeRecFile;
            nativeRecorder = null;
            nativeRecFile = null;
            nativeRecStartedAtMs = 0L;
            nativeRecPausedAtMs = 0L;
            final String safeReq = reqId != null ? reqId : "";
            VOICE_STOP_EXEC.execute(() -> {
                String dataUrl = "";
                if (mr != null) {
                    try {
                        mr.stop();
                        dataUrl = readRecordedFileToBase64(recF);
                    } catch (Exception ignored) {}
                }
                final String finalUrl = dataUrl;
                if (webView != null) {
                    final String qReq = JSONObject.quote(safeReq);
                    final String qUrl = JSONObject.quote(finalUrl);
                    webView.post(() -> {
                        try {
                            webView.evaluateJavascript("window.__onNativeVoiceStoppedAsync&&window.__onNativeVoiceStoppedAsync(" + qReq + "," + qUrl + ");", null);
                        } catch (Exception ignored) {}
                    });
                }
                if (mr != null) {
                    try { mr.reset(); } catch (Exception ignored) {}
                    try { mr.release(); } catch (Exception ignored) {}
                }
                if (recF != null) {
                    try { recF.delete(); } catch (Exception ignored) {}
                }
            });
        }

        @JavascriptInterface
        public synchronized String stopNativeAudioRecord() {
            nativeHoldToTalkArmed = false;
            pauseActiveRecorderImmediatelyOnRelease();
            final MediaRecorder mr = nativeRecorder;
            final File recF = nativeRecFile;
            nativeRecorder = null;
            nativeRecFile = null;
            nativeRecStartedAtMs = 0L;
            nativeRecPausedAtMs = 0L;
            if (mr == null) return "";
            String dataUrl = "";
            try {
                mr.stop();
                dataUrl = readRecordedFileToBase64(recF);
            } catch (Exception ignored) {}
            VOICE_STOP_EXEC.execute(() -> {
                try { mr.reset(); } catch (Exception ignored) {}
                try { mr.release(); } catch (Exception ignored) {}
                if (recF != null) {
                    try { recF.delete(); } catch (Exception ignored) {}
                }
            });
            return dataUrl;
        }

        @JavascriptInterface
        public void prepareDirectCapture(boolean isVideo) {
            pendingDirectCaptureMode = isVideo ? 2 : 1;
            pendingDirectCaptureTs = System.currentTimeMillis();
        }

        @JavascriptInterface
        public void notifyImeTypingPulse() {
            if (peakHzLockedForSession && lastResolvedPeakHz >= 88.0f) return;
            long nowMs = android.os.SystemClock.uptimeMillis();
            if ((nowMs - lastTouchHzBoostMs) > 4000L) {
                lastTouchHzBoostMs = nowMs;
                runOnUiThread(MainActivity.this::enableHighRefreshRateDisplay);
            }
        }

        @JavascriptInterface
        public boolean purgeWebViewJunkNow(final boolean includeDisk) {
            runOnUiThread(() -> {
                try {
                    if (webView != null) {
                        webView.clearHistory();
                        webView.clearCache(includeDisk);
                    }
                } catch (Throwable ignored) {}
            });
            if (includeDisk) {
                BRIDGE_BG_EXEC.execute(() -> autoSweepWebViewDiskJunkInternal(false));
            }
            return true;
        }

        @JavascriptInterface
        public boolean boostWebViewPerformance(final boolean clearDisk) {
            if (clearDisk) {
                BRIDGE_BG_EXEC.execute(() -> autoSweepWebViewDiskJunkInternal(false));
            }
            runOnUiThread(() -> {
                try {
                    if (webView != null) {
                        if (clearDisk) {
                            webView.clearHistory();
                            webView.clearCache(true);
                        }
                        if (webView.getLayerType() != View.LAYER_TYPE_NONE) {
                            webView.setLayerType(View.LAYER_TYPE_NONE, null);
                        }
                        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true);
                        }
                        enableHighRefreshRateDisplay();
                    }
                } catch (Throwable ignored) {}
            });
            return true;
        }

        private boolean trySpeakWithEngine(TextToSpeech engine, String cleanSpeak, String l, boolean wantZh, boolean slow, boolean isOnlineNow) {
            if (engine == null) return false;
            try {
                Locale targetLocale = Locale.KOREAN;
                if (wantZh) targetLocale = Locale.SIMPLIFIED_CHINESE;
                else if (l.startsWith("en")) targetLocale = Locale.US;
                int avail = engine.isLanguageAvailable(targetLocale);
                if (avail == TextToSpeech.LANG_MISSING_DATA || avail == TextToSpeech.LANG_NOT_SUPPORTED) {
                    if (wantZh) {
                        avail = engine.isLanguageAvailable(Locale.CHINESE);
                        if (avail == TextToSpeech.LANG_MISSING_DATA || avail == TextToSpeech.LANG_NOT_SUPPORTED) {
                            return false;
                        }
                        targetLocale = Locale.CHINESE;
                    } else {
                        return false;
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    try {
                        Set<Voice> voices = engine.getVoices();
                        if (voices != null && !voices.isEmpty()) {
                            Voice bestVoice = null;
                            int bestScore = -1;
                            for (Voice v : voices) {
                                if (v == null || v.getLocale() == null) continue;
                                Set<String> feats = v.getFeatures();
                                if (feats != null && feats.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                                if (v.isNetworkConnectionRequired() && !isOnlineNow) continue;
                                String vLang = v.getLocale().getLanguage() != null ? v.getLocale().getLanguage().toLowerCase() : "";
                                String vCountry = v.getLocale().getCountry() != null ? v.getLocale().getCountry().toUpperCase() : "";
                                String vName = v.getName() != null ? v.getName().toLowerCase() : "";
                                int qBonus = (v.getQuality() >= Voice.QUALITY_VERY_HIGH ? 28 : (v.getQuality() >= Voice.QUALITY_HIGH ? 16 : 0));
                                int neuralFemaleBonus = 0;
                                if (vName.contains("wavenet") || vName.contains("neural") || vName.contains("x-ccc") || vName.contains("x-ccd") || vName.contains("xiaoxiao") || vName.contains("female") || vName.contains("x-ism") || vName.contains("x-kob")) {
                                    neuralFemaleBonus += 18;
                                }
                                if (vName.contains("male") && !vName.contains("female")) {
                                    neuralFemaleBonus -= 10;
                                }
                                if (v.isNetworkConnectionRequired() && isOnlineNow) {
                                    neuralFemaleBonus += 8;
                                }
                                if (wantZh) {
                                    if (!vLang.startsWith("zh") && !vLang.startsWith("cmn")) continue;
                                    int sc = 10 + ("CN".equals(vCountry) ? 24 : ("TW".equals(vCountry) ? 8 : 14)) + qBonus + neuralFemaleBonus;
                                    if (sc > bestScore) { bestScore = sc; bestVoice = v; }
                                } else if (l.startsWith("ko")) {
                                    if (!vLang.startsWith("ko")) continue;
                                    int sc = 20 + qBonus + neuralFemaleBonus;
                                    if (sc > bestScore) { bestScore = sc; bestVoice = v; }
                                }
                            }
                            if (wantZh && bestVoice == null) {
                                return false;
                            }
                            if (bestVoice != null) {
                                engine.setVoice(bestVoice);
                            } else {
                                engine.setLanguage(targetLocale);
                            }
                        } else {
                            int setRes = engine.setLanguage(targetLocale);
                            if (setRes == TextToSpeech.LANG_MISSING_DATA || setRes == TextToSpeech.LANG_NOT_SUPPORTED) return false;
                        }
                    } catch (Throwable ignoredVoice) {
                        int setRes = engine.setLanguage(targetLocale);
                        if (setRes == TextToSpeech.LANG_MISSING_DATA || setRes == TextToSpeech.LANG_NOT_SUPPORTED) return false;
                    }
                } else {
                    engine.setLanguage(targetLocale);
                }
                engine.setSpeechRate(slow ? (wantZh ? 0.62f : 0.70f) : (wantZh ? 0.86f : 0.95f));
                engine.setPitch(wantZh ? 1.03f : 1.02f);
                Bundle params = new Bundle();
                params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC);
                params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f);
                int res = engine.speak(cleanSpeak, TextToSpeech.QUEUE_FLUSH, params, "cw_tts_" + System.currentTimeMillis());
                return res == TextToSpeech.SUCCESS;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean speakTts(String text, String lang, boolean slow) {
            if (text == null || text.trim().isEmpty()) return false;
            try {
                if ((nativeTts == null || !nativeTtsReady) && (googleTts == null || !googleTtsReady)) {
                    initNativeTtsEngine();
                    return false;
                }
                String l = (lang != null) ? lang.trim().toLowerCase() : "ko-kr";
                boolean wantZh = l.startsWith("zh");
                String cleanSpeak = text.trim()
                        .replace("Wi-Fi", "WiFi").replace("wi-fi", "WiFi")
                        .replace("T-money", "T money")
                        .replace("○○", wantZh ? "某某" : "무슨")
                        .replace("1+1", wantZh ? "买一送一" : "원플러스원")
                        .replaceAll("\\([^()]{1,8}\\)", "")
                        .replaceAll("([\\u4e00-\\u9fff]+)/[\\u4e00-\\u9fff]+", "$1")
                        .trim();
                if (cleanSpeak.isEmpty()) cleanSpeak = text.trim();
                try { if (nativeTts != null) nativeTts.stop(); } catch (Throwable ignored) {}
                try { if (googleTts != null) googleTts.stop(); } catch (Throwable ignored) {}
                boolean isOnlineNow = false;
                try {
                    android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
                    if (cm != null && cm.getActiveNetworkInfo() != null && cm.getActiveNetworkInfo().isConnected()) {
                        isOnlineNow = true;
                    }
                } catch (Throwable ignored) {}
                // For Chinese Mandarin on Samsung Galaxy, prioritize Google Neural Speech Services ('com.google.android.tts') first for natural 4-tone clarity!
                if (wantZh && googleTts != null && googleTtsReady) {
                    if (trySpeakWithEngine(googleTts, cleanSpeak, l, true, slow, isOnlineNow)) return true;
                }
                if (nativeTts != null && nativeTtsReady) {
                    if (trySpeakWithEngine(nativeTts, cleanSpeak, l, wantZh, slow, isOnlineNow)) return true;
                }
                if (!wantZh && googleTts != null && googleTtsReady) {
                    if (trySpeakWithEngine(googleTts, cleanSpeak, l, false, slow, isOnlineNow)) return true;
                }
                return false;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public void stopTts() {
            try { if (nativeTts != null) nativeTts.stop(); } catch (Throwable ignored) {}
            try { if (googleTts != null) googleTts.stop(); } catch (Throwable ignored) {}
        }

        @JavascriptInterface
        public boolean isNativeSpeechAvailable() {
            return checkNativeSpeechAvailableInternal();
        }

        @JavascriptInterface
        public boolean startNativeSpeechRecognition(String langTag, String targetId) {
            try {
                startNativeSpeechInternal(langTag, targetId);
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean finishChatDictation235() {
            final SpeechRecognizer recognizer = nativeSpeechRecognizer;
            if (recognizer == null || !"chatInput".equals(activeSpeechTargetId)) return false;
            final long gen = speechGeneration235;
            runOnUiThread(() -> {
                if (gen != speechGeneration235 || recognizer != nativeSpeechRecognizer) return;
                try { recognizer.stopListening(); } catch (Exception ignored) {}
                uiHandler.postDelayed(() -> {
                    if (gen != speechGeneration235 || recognizer != nativeSpeechRecognizer) return;
                    stopAndDestroySpeechRecognizer();
                    notifyJsSpeechEnd("chatInput", "no-speech");
                }, 5000L);
            });
            return true;
        }

        @JavascriptInterface
        public void stopNativeSpeechRecognition() {
            speechGeneration235++;
            try {
                final String prevTarget = activeSpeechTargetId;
                activeSpeechTargetId = "";
                stopAndDestroySpeechRecognizer();
                if (prevTarget != null && !prevTarget.isEmpty()) {
                    notifyJsSpeechEnd(prevTarget, "aborted");
                }
            } catch (Throwable ignored) {}
        }

        @JavascriptInterface
        public boolean repairAudioEngine() {
            try {
                if (nativeTts == null || !nativeTtsReady) {
                    if (nativeTts != null) {
                        try { nativeTts.shutdown(); } catch (Throwable ignored) {}
                        nativeTts = null;
                    }
                    initNativeTtsEngine();
                }
                return nativeTtsReady;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public int getApkVersion() {
            return APK_BUILD_VER;
        }

        @JavascriptInterface
        public String getApkVersionName() {
            return APK_VER_NAME;
        }

        @JavascriptInterface
        public void downloadAndInstallApk(String url) {
            downloadAndInstallApkInApp(url);
        }

        @JavascriptInterface
        public void silentAutoDownloadApkIfNewer(int expectedMinVer) {
            silentAutoDownloadAndPromptApkIfNewer(expectedMinVer);
        }

        @JavascriptInterface
        public void setAutoUpdateEnabled(boolean enabled) {
            try {
                getSharedPreferences("cw_prefs", MODE_PRIVATE).edit().putBoolean("auto_update_enabled", enabled).apply();
                uiHandler.post(() -> {
                    uiHandler.removeCallbacks(periodicFgAutoOtaTask);
                    if (enabled && isAppInForeground) {
                        uiHandler.postDelayed(periodicFgAutoOtaTask, 90000L);
                    }
                });
            } catch (Throwable ignored) {}
        }

        @JavascriptInterface
        public void openSystemBrowserDirect(String url) {
            openUrlExternally(url);
        }

        @JavascriptInterface
        public void openExternalUrl(String url) {
            if (url != null && url.contains(".apk")) {
                downloadAndInstallApkInApp(url);
            } else {
                openUrlExternally(url);
            }
        }

        @JavascriptInterface
        public boolean publishFastSignalJson(final String rawJson) {
            if (rawJson == null || rawJson.isEmpty()) return false;
            try {
                return ChanwanPushService.publishFastSignalFromWebView(getApplicationContext(), rawJson);
            } catch (Throwable ignored) {
                return false;
            }
        }

        @JavascriptInterface
        public float getDisplayRefreshRateHz() {
            if (lastResolvedPeakHz >= 88.0f) return lastResolvedPeakHz;
            try {
                android.view.Display d = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ? getDisplay() : getWindowManager().getDefaultDisplay();
                if (d != null && d.getSupportedModes() != null) {
                    float maxR = d.getRefreshRate();
                    for (android.view.Display.Mode m : d.getSupportedModes()) {
                        if (m != null && m.getRefreshRate() > maxR) maxR = m.getRefreshRate();
                    }
                    if (maxR > 0f) {
                        lastResolvedPeakHz = maxR;
                        return maxR;
                    }
                }
            } catch (Throwable ignored) {}
            return lastResolvedPeakHz > 0f ? lastResolvedPeakHz : 120.0f;
        }

        private volatile long lastNativePeakBoostCallMs = 0L;

        @JavascriptInterface
        public boolean boostPeakRefreshRateNow() {
            long nowMs = System.currentTimeMillis();
            if (lastResolvedPeakHz >= 88.0f && (nowMs - lastNativePeakBoostCallMs) < 30000L) {
                return true;
            }
            lastNativePeakBoostCallMs = nowMs;
            runOnUiThread(MainActivity.this::enableHighRefreshRateDisplay);
            return true;
        }

        @JavascriptInterface
        public boolean wakeRealtimeTurboNow() {
            ChanwanPushService.wakeBackgroundPollNow();
            return true;
        }

        @JavascriptInterface
        public String consumePendingIncomingPacketsJson() {
            return ChanwanPushService.drainPendingWebViewPackets(MainActivity.this);
        }

        @JavascriptInterface
        public String consumePendingNativeRepliesJson() {
            SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
            String cur = prefs.getString("pending_native_replies_json", "");
            if (cur != null && !cur.isEmpty() && !"[]".equals(cur)) {
                prefs.edit().remove("pending_native_replies_json").apply();
                return cur;
            }
            return "";
        }

        @JavascriptInterface
        public String consumePendingSharedJson() {
            String cur = pendingSharedPayloadJson;
            pendingSharedPayloadJson = null;
            return cur != null ? cur : "";
        }

        @JavascriptInterface
        public boolean saveDataUrlToDownloads(String dataUrl, String fileName) {
            if (dataUrl == null || !dataUrl.startsWith("data:")) return false;
            try {
                int commaIdx = dataUrl.indexOf(',');
                if (commaIdx <= 5) return false;
                String meta = dataUrl.substring(5, commaIdx);
                String b64 = dataUrl.substring(commaIdx + 1);
                String mime = meta.split(";")[0].trim();
                if (mime.isEmpty()) mime = "application/octet-stream";
                byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                if (bytes == null || bytes.length == 0) return false;

                String safeName = (fileName != null && !fileName.trim().isEmpty())
                        ? fileName.trim().replaceAll("[^a-zA-Z0-9._-]", "_")
                        : ("chanwan_" + System.currentTimeMillis());

                boolean savedOk = false;
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, safeName);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ChanwanShiguang");
                    Uri outUri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (outUri != null) {
                        OutputStream os = getContentResolver().openOutputStream(outUri);
                        if (os != null) {
                            os.write(bytes);
                            os.flush();
                            os.close();
                            savedOk = true;
                        }
                    }
                }
                if (!savedOk) {
                    File dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    if (!dlDir.exists()) dlDir.mkdirs();
                    File outFile = new File(dlDir, safeName);
                    FileOutputStream fos = new FileOutputStream(outFile);
                    fos.write(bytes);
                    fos.flush();
                    fos.close();
                    MediaScannerConnection.scanFile(MainActivity.this, new String[]{outFile.getAbsolutePath()}, new String[]{mime}, null);
                    savedOk = true;
                }
                final String role = getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan");
                runOnUiThread(() -> Toast.makeText(
                        MainActivity.this,
                        "jingchan".equals(role) ? "💾 已保存到手机「下载」文件夹 ✨" : "💾 휴대폰 다운로드 폴더에 저장했어요 ✨",
                        Toast.LENGTH_SHORT
                ).show());
                return savedOk;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean saveTextFileToDownloads(String textContent, String fileName, String mimeType) {
            if (textContent == null || textContent.isEmpty()) return false;
            try {
                byte[] bytes = textContent.getBytes("UTF-8");
                String mime = (mimeType != null && !mimeType.trim().isEmpty()) ? mimeType.trim() : "application/json";
                String safeName = (fileName != null && !fileName.trim().isEmpty())
                        ? fileName.trim().replaceAll("[^a-zA-Z0-9가-힣一-龥._-]", "_")
                        : ("chanwan_backup_" + System.currentTimeMillis() + ".json");
                boolean savedOk = false;
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, safeName);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ChanwanShiguang");
                    Uri outUri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (outUri != null) {
                        OutputStream os = getContentResolver().openOutputStream(outUri);
                        if (os != null) {
                            os.write(bytes);
                            os.flush();
                            os.close();
                            savedOk = true;
                        }
                    }
                }
                if (!savedOk) {
                    File dlDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                    if (!dlDir.exists()) dlDir.mkdirs();
                    File outFile = new File(dlDir, safeName);
                    FileOutputStream fos = new FileOutputStream(outFile);
                    fos.write(bytes);
                    fos.flush();
                    fos.close();
                    MediaScannerConnection.scanFile(MainActivity.this, new String[]{outFile.getAbsolutePath()}, new String[]{mime}, null);
                    savedOk = true;
                }
                final String role = getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan");
                final String toastMsg = "jingchan".equals(role)
                        ? ("💾 已保存备份到手机下载/ChanwanShiguang: " + safeName)
                        : ("💾 휴대폰 다운로드/ChanwanShiguang 폴더에 저장 완료: " + safeName);
                runOnUiThread(() -> Toast.makeText(MainActivity.this, toastMsg, Toast.LENGTH_SHORT).show());
                return savedOk;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public String consumeNativeCrashLog() {
            try {
                SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                String err = prefs.getString("last_native_bg_err", "");
                if (err != null && !err.isEmpty()) {
                    prefs.edit().remove("last_native_bg_err").apply();
                    return err;
                }
            } catch (Throwable ignored) {}
            return "";
        }

        @JavascriptInterface
        public void markJsBootHealthy() {
            jsBootHealthy = true;
            uiHandler.post(MainActivity.this::dismissSplashOverlayFast);
        }

        @JavascriptInterface
        public boolean stageVerifiedOtaHtmlFromJsAsync(final String htmlContent, final boolean manualReloadNow) {
            if (htmlContent == null || htmlContent.length() < 3200000 || !htmlContent.contains("</html>") || !htmlContent.contains("APP_VER_NOW")) return false;
            BRIDGE_BG_EXEC.execute(() -> {
                try {
                    byte[] netBytes = htmlContent.getBytes("UTF-8");
                    int netVer = extractPrimeVerStatic(netBytes);
                    int minFloor = Math.max(MIN_BUNDLED_PRIME_SCORE, getMinimumAllowedPrimeVer());
                    if (netVer <= minFloor) return;
                    File tmp = new File(getFilesDir(), "ota_latest_index.tmp");
                    File dst = new File(getFilesDir(), "ota_latest_index.html");
                    FileOutputStream fos = new FileOutputStream(tmp);
                    fos.write(netBytes);
                    fos.flush();
                    fos.close();
                    if (!tmp.renameTo(dst)) return;
                    sCachedBestHtmlBytes = netBytes;
                    sCachedBestHtmlVer = netVer;
                    final boolean isRoyalGen = (netVer >= 30000);
                    final int dispNum = isRoyalGen ? ((netVer - 30000) / 100) : ((netVer >= 10000) ? ((netVer - 10000) / 100) : netVer);
                    final String verLbl = (isRoyalGen ? "Royal · v" : "Prime · v") + dispNum;
                    final String reloadUrl = APP_URL + "?_ota_js=" + System.currentTimeMillis();
                    uiHandler.post(() -> {
                        try {
                            if (webView == null) return;
                            if (manualReloadNow && isAppInForeground) {
                                webView.clearCache(false);
                                Toast.makeText(MainActivity.this, "✨ " + verLbl + " 적용 중 · 다시 열린 화면에서 확인하세요", Toast.LENGTH_SHORT).show();
                                webView.evaluateJavascript(
                                        "(function(){var t=((document.querySelector('.tab-panel.active')||{}).id||'tab-home').replace('tab-','')||'home';try{sessionStorage.setItem('cw_preserve_tab_on_reload',t);}catch(_){}location.replace('" + reloadUrl + "&tab='+encodeURIComponent(t));})();",
                                        null);
                            } else {
                                webView.evaluateJavascript(
                                        "(function(){if(typeof window.__applyNativeStagedOtaWhenIdle==='function'){window.__applyNativeStagedOtaWhenIdle('" + reloadUrl + "','" + verLbl + "');}})();",
                                        null);
                            }
                        } catch (Throwable ignored) {}
                    });
                } catch (Throwable ignored) {}
            });
            return true;
        }

        @JavascriptInterface
        public boolean applyVerifiedOtaHtmlFromJs(final String htmlContent) {
            return stageVerifiedOtaHtmlFromJsAsync(htmlContent, true);
        }

        @JavascriptInterface
        public void stageBackgroundOtaSilently() {
            final int safeFloor = getMinimumAllowedPrimeVer();
            new Thread(() -> {
                try {
                    pullLatestOtaHtmlIfNewer(safeFloor, false);
                } catch (Throwable ignored) {}
            }, "ChanwanSilentStageOta").start();
        }

        @JavascriptInterface
        public void forceImmediateOtaUpdate() {
            sLastOtaCheckMs = 0L;
            final int safeFloor = getMinimumAllowedPrimeVer();
            new Thread(() -> {
                boolean updated = pullLatestOtaHtmlIfNewer(safeFloor, true);
                if (!updated) {
                    uiHandler.post(() -> {
                        try {
                            Toast.makeText(MainActivity.this, "화면 업데이트 적용 미확인 · 잠시 뒤 다시 확인해 주세요", Toast.LENGTH_SHORT).show();
                        } catch (Throwable ignored) {}
                    });
                }
            }, "ChanwanManualOta").start();
        }

        @JavascriptInterface
        public String nativeRepairSystemNow() {
            try {
                startPushService();
                ChanwanPushService.wakeBackgroundPollNow();
            } catch (Throwable ignored) {}
            try {
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                if (am != null && am.getMode() == AudioManager.MODE_IN_COMMUNICATION) {
                    am.setMode(AudioManager.MODE_NORMAL);
                }
            } catch (Throwable ignored) {}
            try {
                repairAudioEngine();
            } catch (Throwable ignored) {}
            sLastOtaCheckMs = 0L;
            runOnUiThread(() -> {
                try {
                    if (webView != null) webView.clearCache(false);
                } catch (Throwable ignored) {}
            });
            return "ok";
        }

        @JavascriptInterface
        public boolean isBatteryOptimizationIgnored() {
            if (Build.VERSION.SDK_INT < 23) return true;
            try {
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                return pm == null || pm.isIgnoringBatteryOptimizations(getPackageName());
            } catch (Throwable t) {
                return true;
            }
        }

        @JavascriptInterface
        public boolean requestIgnoreBatteryOptimization() {
            if (Build.VERSION.SDK_INT < 23) return true;
            runOnUiThread(() -> {
                try {
                    PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                    if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                        Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                        i.setData(Uri.parse("package:" + getPackageName()));
                        startActivity(i);
                    }
                } catch (Throwable ignored) {}
            });
            return true;
        }

        @JavascriptInterface
        public boolean isFgDaemonBarHidden() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false;
            try {
                NotificationManager nm = getSystemService(NotificationManager.class);
                if (nm == null) return false;
                NotificationChannel ch = nm.getNotificationChannel(ChanwanPushService.CH_FG);
                return ch != null && ch.getImportance() == NotificationManager.IMPORTANCE_NONE;
            } catch (Throwable t) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean openFgChannelHideSettings() {
            runOnUiThread(() -> {
                try {
                    String role = getSharedPreferences("cw_prefs", MODE_PRIVATE).getString("role", "suwan");
                    String msg = "jingchan".equals(role)
                            ? "关闭此开关即可永久隐藏「后台待命」提示，实时消息通知照常响铃 💜"
                            : "스위치를 끄면 '대기 중' 고정바만 완전히 사라지고 실시간 메시지 알림은 그대로 울려요 💜";
                    Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        Intent i = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
                        i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                        i.putExtra(Settings.EXTRA_CHANNEL_ID, ChanwanPushService.CH_FG);
                        startActivity(i);
                    } else {
                        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                        i.setData(Uri.fromParts("package", getPackageName(), null));
                        startActivity(i);
                    }
                } catch (Throwable ignored) {}
            });
            return true;
        }

        @JavascriptInterface
        public void openAppSettings() {
            runOnUiThread(MainActivity.this::openSystemAppSettingsForMic);
        }

        private String sanitizeLibraKey(String raw) {
            if (raw == null) return "";
            String clean = raw.replaceAll("[^a-zA-Z0-9_-]", "_");
            if (clean.length() > 80) clean = clean.substring(0, 80);
            return clean;
        }

        @JavascriptInterface
        public boolean saveLibraAutoBackupCore(final String json) {
            if (json == null || json.length() < 10) return false;
            BRIDGE_BG_EXEC.execute(() -> {
                synchronized (MainActivity.class) {
                    FileOutputStream fos = null;
                    try {
                        File dir = new File(getFilesDir(), "libra_vault");
                        if (!dir.exists()) dir.mkdirs();
                        File cur = new File(dir, "libra_core.json");
                        File prev = new File(dir, "libra_core.prev.json");
                        File tmp = new File(dir, "libra_core.tmp");
                        fos = new FileOutputStream(tmp);
                        fos.write(json.getBytes("UTF-8"));
                        fos.flush();
                        fos.close();
                        fos = null;
                        if (cur.exists()) {
                            if (prev.exists()) prev.delete();
                            cur.renameTo(prev);
                        }
                        tmp.renameTo(cur);
                    } catch (Throwable ignored) {
                    } finally {
                        if (fos != null) { try { fos.close(); } catch (Throwable ignored) {} }
                    }
                }
            });
            return true;
        }

        @JavascriptInterface
        public String loadLibraAutoBackupCore() {
            synchronized (MainActivity.class) {
                File dir = new File(getFilesDir(), "libra_vault");
                File[] cands = new File[]{ new File(dir, "libra_core.json"), new File(dir, "libra_core.prev.json") };
                for (File f : cands) {
                    if (f.exists() && f.length() > 10) {
                        FileInputStream fis = null;
                        try {
                            fis = new FileInputStream(f);
                            ByteArrayOutputStream bos = new ByteArrayOutputStream();
                            byte[] buf = new byte[16384];
                            int n;
                            while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
                            String s = bos.toString("UTF-8");
                            if (s != null && s.trim().startsWith("{")) return s;
                        } catch (Throwable ignored) {
                        } finally {
                            if (fis != null) { try { fis.close(); } catch (Throwable ignored) {} }
                        }
                    }
                }
                return "";
            }
        }

        @JavascriptInterface
        public boolean saveLibraMediaEntry(final String rawKey, final String dataUrl) {
            final String safeKey = sanitizeLibraKey(rawKey);
            if (safeKey.isEmpty() || dataUrl == null || !dataUrl.startsWith("data:") || dataUrl.length() > 2 * 1024 * 1024) {
                return false;
            }
            BRIDGE_BG_EXEC.execute(() -> {
                synchronized (MainActivity.class) {
                    FileOutputStream fos = null;
                    try {
                        File dir = new File(getFilesDir(), "libra_media_vault");
                        if (!dir.exists()) dir.mkdirs();
                        File dst = new File(dir, safeKey + ".dat");
                        if (dst.exists() && Math.abs(dst.length() - dataUrl.length()) < 16) return;
                        File tmp = new File(dir, safeKey + ".tmp");
                        fos = new FileOutputStream(tmp);
                        fos.write(dataUrl.getBytes("UTF-8"));
                        fos.flush();
                        fos.close();
                        fos = null;
                        if (dst.exists()) dst.delete();
                        tmp.renameTo(dst);
                        File[] all = dir.listFiles();
                        if (all != null && all.length > 180) {
                            java.util.Arrays.sort(all, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                            for (int i = 0; i < all.length - 160; i++) {
                                if (all[i].getName().endsWith(".dat")) all[i].delete();
                            }
                        }
                    } catch (Throwable ignored) {
                    } finally {
                        if (fos != null) { try { fos.close(); } catch (Throwable ignored) {} }
                    }
                }
            });
            return true;
        }

        @JavascriptInterface
        public String loadLibraMediaEntry(final String rawKey) {
            final String safeKey = sanitizeLibraKey(rawKey);
            if (safeKey.isEmpty()) return "";
            {
                File f = new File(new File(getFilesDir(), "libra_media_vault"), safeKey + ".dat");
                if (!f.exists() || f.length() < 16) return "";
                FileInputStream fis = null;
                try {
                    fis = new FileInputStream(f);
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = fis.read(buf)) != -1) bos.write(buf, 0, n);
                    return bos.toString("UTF-8");
                } catch (Throwable ignored) {
                    return "";
                } finally {
                    if (fis != null) { try { fis.close(); } catch (Throwable ignored) {} }
                }
            }
        }

        @JavascriptInterface
        public String consumeCompletedNativeVaultKeysJson() {
            try {
                android.content.SharedPreferences prefs = getApplicationContext().getSharedPreferences("cw_prefs", MODE_PRIVATE);
                synchronized (ChanwanPushService.class) {
                    String raw = prefs.getString("cw_native_done_vks", "[]");
                    if (raw != null && !raw.equals("[]") && !raw.isEmpty()) {
                        prefs.edit().putString("cw_native_done_vks", "[]").apply();
                        return raw;
                    }
                }
            } catch (Throwable ignored) {}
            return "[]";
        }

        @JavascriptInterface
        public boolean syncSystemBarTheme(final String bgHex, final boolean isDark) {
            try {
                final int col = Color.parseColor((bgHex != null && !bgHex.isEmpty()) ? bgHex : (isDark ? "#130F21" : "#F9EAF6"));
                runOnUiThread(() -> applySystemBarAppearance233(col, isDark));
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }



        @JavascriptInterface
        public boolean resumeNativeMediaOutboxNow() {
            try {
                ChanwanPushService.resumePendingNativeMediaOutbox(getApplicationContext());
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean beginNativeMediaUpload(final String uploadId, final String room, final String vaultKey, final String kind, final String msgId, final String myRole, final String metaJson) {
            try {
                if (uploadId == null || uploadId.isEmpty() || room == null || room.isEmpty() || vaultKey == null || vaultKey.isEmpty()) return false;
                File dir = new File(getApplicationContext().getFilesDir(), "cw_native_media_outbox");
                if (!dir.exists()) dir.mkdirs();
                String safeName = uploadId.replaceAll("[^a-zA-Z0-9._-]", "_");
                File partFile = new File(dir, safeName + ".part");
                FileOutputStream fos = new FileOutputStream(partFile);
                JSONObject job = new JSONObject();
                job.put("uploadId", uploadId);
                job.put("room", room);
                job.put("vaultKey", vaultKey);
                job.put("kind", kind != null ? kind : "chat_photo");
                job.put("msgId", msgId != null ? msgId : "");
                job.put("myRole", myRole != null && !myRole.isEmpty() ? myRole : "suwan");
                job.put("metaJson", metaJson != null && !metaJson.isEmpty() ? metaJson : "{}");
                job.put("createdAt", System.currentTimeMillis());
                sStagingMediaMeta.put(uploadId, job);
                sStagingMediaPartFiles.put(uploadId, partFile);
                sStagingMediaStreams.put(uploadId, fos);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean appendNativeMediaUploadChunk(final String uploadId, final String chunkStr) {
            try {
                if (uploadId == null || chunkStr == null) return false;
                FileOutputStream fos = sStagingMediaStreams.get(uploadId);
                if (fos == null) return false;
                byte[] chunkBytes = chunkStr.getBytes("UTF-8");
                synchronized (fos) {
                    fos.write(chunkBytes);
                }
                return true;
            } catch (Throwable t) {
                FileOutputStream badFos = sStagingMediaStreams.remove(uploadId);
                File badPart = sStagingMediaPartFiles.remove(uploadId);
                sStagingMediaMeta.remove(uploadId);
                if (badFos != null) { try { badFos.close(); } catch (Throwable ignoredC) {} }
                if (badPart != null) { try { badPart.delete(); } catch (Throwable ignoredD) {} }
                return false;
            }
        }

        @JavascriptInterface
        public boolean commitNativeMediaUpload(final String uploadId) {
            try {
                if (uploadId == null) return false;
                final JSONObject job = sStagingMediaMeta.remove(uploadId);
                final File partFile = sStagingMediaPartFiles.remove(uploadId);
                final FileOutputStream fos = sStagingMediaStreams.remove(uploadId);
                if (fos != null) {
                    try {
                        synchronized (fos) {
                            fos.flush();
                            fos.close();
                        }
                    } catch (Throwable ignoredClose) {}
                }
                if (job == null || partFile == null || !partFile.exists() || partFile.length() < 16L) {
                    if (partFile != null) { try { partFile.delete(); } catch (Throwable ignoredP) {} }
                    return false;
                }
                final Context appCtx = getApplicationContext();
                final String vKey = job.optString("vaultKey", "");
                final String mId = job.optString("msgId", "");
                final String knd = job.optString("kind", "chat_photo");
                try {
                    File dir = new File(appCtx.getFilesDir(), "cw_native_media_outbox");
                    if (!dir.exists()) dir.mkdirs();
                    String safeName = uploadId.replaceAll("[^a-zA-Z0-9._-]", "_");
                    File metaFile = new File(dir, safeName + ".meta.json");
                    File dataFile = new File(dir, safeName + ".data.txt");
                    if (dataFile.exists()) { try { dataFile.delete(); } catch (Throwable ignoredOld) {} }
                    if (!partFile.renameTo(dataFile)) {
                        notifyNativeMediaUploadFinished(uploadId, vKey, mId, knd, false);
                        return false;
                    }
                    FileOutputStream fosM = new FileOutputStream(metaFile);
                    fosM.write(job.toString().getBytes("UTF-8"));
                    fosM.flush();
                    fosM.close();
                    ChanwanPushService.enqueueNativeMediaVaultUpload(appCtx, metaFile, dataFile);
                    return true;
                } catch (Throwable ignoredE) {
                    notifyNativeMediaUploadFinished(uploadId, vKey, mId, knd, false);
                    return false;
                }
            } catch (Throwable ignored) {
                return false;
            }
        }

        @JavascriptInterface
        public boolean syncHomeWidgetData(final String rawJson) {
            if (rawJson == null || rawJson.isEmpty()) return false;
            final Context appCtx = getApplicationContext();
            BRIDGE_BG_EXEC.execute(() -> {
                try { ChanwanCoupleWidgetProvider.saveAndSyncFromWebJson(appCtx, rawJson); } catch (Throwable ignored) {}
            });
            return true;
        }

        @JavascriptInterface
        public boolean syncWidgetStyleImmediate(final String themeId, final String iconMode, final String fontId) {
            final Context appCtx = getApplicationContext();
            BRIDGE_BG_EXEC.execute(() -> {
                try { ChanwanCoupleWidgetProvider.syncStyleImmediate(appCtx, themeId, iconMode, fontId); } catch (Throwable ignored) {}
            });
            return true;
        }

        @JavascriptInterface
        public String requestPinHomeWidget() {
            try {
                return ChanwanCoupleWidgetProvider.requestPinToHomeScreen(MainActivity.this);
            } catch (Throwable ignored) {
                return "manual_guide";
            }
        }

        @JavascriptInterface
        public int consumePendingWidgetHeartDelta() {
            try {
                SharedPreferences prefs = getSharedPreferences("cw_prefs", MODE_PRIVATE);
                int d = prefs.getInt("pending_widget_heart_delta", 0);
                if (d > 0) {
                    prefs.edit().putInt("pending_widget_heart_delta", 0).apply();
                }
                return Math.max(0, d);
            } catch (Throwable ignored) {
                return 0;
            }
        }

        @JavascriptInterface
        public int getHomeWidgetCount() {
            try {
                return ChanwanCoupleWidgetProvider.getActiveWidgetCount(MainActivity.this);
            } catch (Throwable ignored) {
                return 0;
            }
        }

        @JavascriptInterface
        public String listLibraMediaKeys() {
            {
                try {
                    File dir = new File(getFilesDir(), "libra_media_vault");
                    JSONArray arr = new JSONArray();
                    if (dir.exists()) {
                        File[] files = dir.listFiles();
                        if (files != null) {
                            for (File f : files) {
                                String nm = f.getName();
                                if (nm.endsWith(".dat") && f.length() > 16) {
                                    arr.put(nm.substring(0, nm.length() - 4));
                                }
                            }
                        }
                    }
                    return arr.toString();
                } catch (Throwable t) {
                    return "[]";
                }
            }
        }

        private String extFromMime216(String head) {
            if (head == null) return ".jpg";
            String h = head.toLowerCase();
            if (h.contains("image/png")) return ".png";
            if (h.contains("image/webp")) return ".webp";
            if (h.contains("image/gif")) return ".gif";
            if (h.contains("video/")) return ".mp4";
            if (h.contains("audio/")) return ".m4a";
            return ".jpg";
        }

        @JavascriptInterface
        public String getNativeMediaFastUrl(final String rawKey, final String mimeHint) {
            try {
                String safeKey = sanitizeLibraKey(rawKey);
                if (safeKey.isEmpty()) return "";
                File dir = new File(getFilesDir(), "cw_media_bin_v216");
                if (!dir.exists()) return "";
                String[] exts = new String[]{ extFromMime216(mimeHint), ".jpg", ".png", ".webp", ".gif", ".mp4", ".m4a" };
                for (String ext : exts) {
                    File f = new File(dir, safeKey + ext);
                    if (f.exists() && f.length() > 16L) {
                        return "https://cw-media-cache.chanwan.local/" + safeKey + ext;
                    }
                }
            } catch (Throwable ignored) {}
            return "";
        }

        @JavascriptInterface
        public String cacheNativeMediaFastUrl(final String rawKey, final String dataUrl) {
            try {
                final String safeKey = sanitizeLibraKey(rawKey);
                if (safeKey.isEmpty() || dataUrl == null || !dataUrl.startsWith("data:") || dataUrl.length() > 4 * 1024 * 1024) {
                    return "";
                }
                final int comma = dataUrl.indexOf(',');
                if (comma <= 4) return "";
                final String head = dataUrl.substring(0, comma);
                final String ext = extFromMime216(head);
                final String fileName = safeKey + ext;
                final File dir = new File(getFilesDir(), "cw_media_bin_v216");
                final File dst = new File(dir, fileName);
                if (dst.exists() && dst.length() > 16L) {
                    return "https://cw-media-cache.chanwan.local/" + fileName;
                }
                // For images <= 520KB, decode & write synchronously (<2ms) so WebView gets zero-JS-heap native URL immediately!
                if (dataUrl.length() <= 520000 && !ext.equals(".mp4")) {
                    if (!dir.exists()) dir.mkdirs();
                    byte[] rawBytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT);
                    if (rawBytes != null && rawBytes.length > 16) {
                        File tmp = new File(dir, fileName + ".tmp");
                        FileOutputStream fos = new FileOutputStream(tmp);
                        fos.write(rawBytes);
                        fos.flush();
                        fos.close();
                        if (dst.exists()) dst.delete();
                        tmp.renameTo(dst);
                        return "https://cw-media-cache.chanwan.local/" + fileName;
                    }
                } else {
                    BRIDGE_BG_EXEC.execute(() -> {
                        try {
                            if (!dir.exists()) dir.mkdirs();
                            if (dst.exists() && dst.length() > 16L) return;
                            byte[] rawBytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT);
                            if (rawBytes != null && rawBytes.length > 16) {
                                File tmp = new File(dir, fileName + ".tmp");
                                FileOutputStream fos = new FileOutputStream(tmp);
                                fos.write(rawBytes);
                                fos.flush();
                                fos.close();
                                if (dst.exists()) dst.delete();
                                tmp.renameTo(dst);
                            }
                            File[] all = dir.listFiles();
                            if (all != null && all.length > 360) {
                                java.util.Arrays.sort(all, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
                                for (int i = 0; i < all.length - 320; i++) {
                                    try { all[i].delete(); } catch (Throwable ignoredD) {}
                                }
                            }
                        } catch (Throwable ignoredBg) {}
                    });
                }
            } catch (Throwable ignored) {}
            return "";
        }
    }
}

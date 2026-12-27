package com.chanwan.shiguang;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Base64;
import android.widget.RemoteViews;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ChanwanCoupleWidgetProvider extends AppWidgetProvider {

    private static final String PREFS_NAME = "cw_prefs";
    public static final String ACTION_HEART_POKE = "com.chanwan.shiguang.ACTION_WIDGET_HEART_POKE";
    public static final String ACTION_REFRESH = "com.chanwan.shiguang.ACTION_WIDGET_REFRESH";
    private static final String DEFAULT_ROOM = "chanwan-suwan-jingchan-live2026";
    public static volatile String SUPABASE_URL = "https://jvbnicpyfzunhwbkdpua.supabase.co";
    public static volatile String SUPABASE_KEY = "sb_publishable_iOVHAnacxGwpURDUr4zLOA_YqcepJHz";
    private static volatile long sLastPokeTapMs = 0L;

    private static final Map<String, Typeface> sTypefaceCache = new HashMap<>();
    private static final Map<Integer, Bitmap> sIconBmpCache = new HashMap<>();
    private static final Map<String, String> sWidgetTransCache = new HashMap<>();
    private static final Set<String> sPendingWidgetAsyncTrans = new HashSet<>();
    private static final Set<String> sDownloadingFonts = new HashSet<>();
    private static final ExecutorService WIDGET_BG_EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(() -> {
            try { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND); } catch (Throwable ignored) {}
            r.run();
        }, "ChanwanLibraWidgetBg");
        t.setDaemon(true);
        return t;
    });

    private static Bitmap getCachedIconBitmap(Context ctx, int symbol) {
        synchronized (sIconBmpCache) {
            Bitmap cached = sIconBmpCache.get(symbol);
            if (cached != null && !cached.isRecycled()) return cached;
            Bitmap bitmap = Bitmap.createBitmap(72,72,Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            canvas.scale(3f,3f);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(Color.WHITE);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.7f);
            paint.setStrokeJoin(Paint.Join.ROUND);
            android.graphics.Path path = new android.graphics.Path();
            if(symbol == 1) {
                path.moveTo(12,21);
                path.cubicTo(-6,9,6,-2,12,6);
                path.cubicTo(18,-2,30,9,12,21);
            } else {
                path.moveTo(12,2);path.quadTo(13,11,22,12);path.quadTo(13,13,12,22);
                path.quadTo(11,13,2,12);path.quadTo(11,11,12,2);
            }
            path.close();
            canvas.drawPath(path,paint);
            sIconBmpCache.put(symbol,bitmap);
            return bitmap;
        }
    }

    private static Paint glassIconPaint(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN));
        return p;
    }

    private static final class WidgetSkin {
        final boolean isDark;
        final int cardRes;
        final int cardStartColor;
        final int cardEndColor;
        final int cardBorderColor;
        final int msgBgColor;
        final int msgBorderColor;
        final int subPillBgColor;
        final int jewelBgColor;
        final int jewelBorderColor;
        final int titleColor;
        final int subColor;
        final int msgColor;
        final int timeColor;
        final int btnTextColor;
        final int cutoutRingColor;
        final int accentColor;

        WidgetSkin(boolean isDark, int cardRes,
                   String cardStartHex, String cardEndHex, String cardBdHex,
                   String msgBgHex, String msgBdHex, String subPillHex, String jewelBgHex, String jewelBdHex,
                   String titleHex, String subHex, String msgHex, String timeHex,
                   String btnTxtHex, String cutoutHex, String accentHex) {
            this.isDark = isDark;
            this.cardRes = cardRes;
            this.cardStartColor = Color.parseColor(cardStartHex);
            this.cardEndColor = Color.parseColor(cardEndHex);
            this.cardBorderColor = Color.parseColor(cardBdHex);
            this.msgBgColor = Color.parseColor(msgBgHex);
            this.msgBorderColor = Color.parseColor(msgBdHex);
            this.subPillBgColor = Color.parseColor(subPillHex);
            this.jewelBgColor = Color.parseColor(jewelBgHex);
            this.jewelBorderColor = Color.parseColor(jewelBdHex);
            this.titleColor = Color.parseColor(titleHex);
            this.subColor = Color.parseColor(subHex);
            this.msgColor = Color.parseColor(msgHex);
            this.timeColor = Color.parseColor(timeHex);
            this.btnTextColor = Color.parseColor(btnTxtHex);
            this.cutoutRingColor = Color.parseColor(cutoutHex);
            this.accentColor = Color.parseColor(accentHex);
        }
    }

    private static WidgetSkin resolveWidgetSkin(String themeId) {
        String t = themeId != null ? themeId.trim() : "";
        if ("cw-glass0".equals(t)) return new WidgetSkin(false,R.drawable.bg_cw_glass_0,
            "#fffafa", "#ffd8d3", "#ffd8d3", "#ffe4e0", "#ffd8d3", "#ffe4e0", "#fffafa", "#ffd8d3", "#441d29", "#79414b", "#441d29", "#803e51", "#ad304b", "#fffafa", "#922339");
        if ("cw-glass1".equals(t)) return new WidgetSkin(true,R.drawable.bg_cw_glass_1,
            "#351d29", "#4a1f2c", "#4a1f2c", "#542533", "#4a1f2c", "#542533", "#351d29", "#4a1f2c", "#fff5f4", "#fbdadb", "#fff5f4", "#f2bcc5", "#ffafbf", "#351d29", "#942951");
        if ("cw-glass2".equals(t)) return new WidgetSkin(false,R.drawable.bg_cw_glass_2,
            "#fffaf3", "#fddabf", "#fddabf", "#ffe6d1", "#fddabf", "#ffe6d1", "#fffaf3", "#fddabf", "#452113", "#713725", "#452113", "#834329", "#9f3820", "#fffaf3", "#923819");
        if ("cw-glass3".equals(t)) return new WidgetSkin(true,R.drawable.bg_cw_glass_3,
            "#3a2420", "#593528", "#593528", "#58362a", "#593528", "#58362a", "#3a2420", "#593528", "#fff6ef", "#ffebdc", "#fff6ef", "#f8cdb6", "#ffc791", "#3a2420", "#934327");
        if ("cw-glass4".equals(t)) return new WidgetSkin(false,R.drawable.bg_cw_glass_4,
            "#fffaff", "#e0d2ff", "#e0d2ff", "#eee4ff", "#e0d2ff", "#eee4ff", "#fffaff", "#e0d2ff", "#28143b", "#51327c", "#28143b", "#573b81", "#6331ad", "#fffaff", "#56219b");
        if ("cw-glass5".equals(t)) return new WidgetSkin(true,R.drawable.bg_cw_glass_5,
            "#2e2049", "#342059", "#342059", "#452965", "#342059", "#452965", "#2e2049", "#342059", "#fcf6ff", "#eaddee", "#fcf6ff", "#d4c4ff", "#dbbeff", "#2e2049", "#6930a2");
        if ("cw-glass6".equals(t)) return new WidgetSkin(false,R.drawable.bg_cw_glass_6,
            "#fcfcff", "#cdcffc", "#cdcffc", "#e6e8ff", "#cdcffc", "#e6e8ff", "#fcfcff", "#cdcffc", "#1e1a41", "#373269", "#1e1a41", "#47427b", "#4f40aa", "#fcfcff", "#493396");
        if ("cw-glass7".equals(t)) return new WidgetSkin(true,R.drawable.bg_cw_glass_7,
            "#28234b", "#393465", "#393465", "#383263", "#393465", "#383263", "#28234b", "#393465", "#faf8ff", "#e8e3ff", "#faf8ff", "#cfc9ff", "#cdbfff", "#28234b", "#5843a7");
        if ("cw-glass8".equals(t)) return new WidgetSkin(false,R.drawable.bg_cw_glass_8,
            "#ffffff", "#f7f4ee", "#f7f4ee", "#f3edfe", "#f7f4ee", "#f3edfe", "#ffffff", "#f7f4ee", "#2b242d", "#4c4050", "#2b242d", "#685c69", "#62458f", "#ffffff", "#62458f");
        if ("cw-glass9".equals(t)) return new WidgetSkin(true,R.drawable.bg_cw_glass_9,
            "#26252b", "#18171c", "#18171c", "#382f47", "#18171c", "#382f47", "#26252b", "#18171c", "#fffbf7", "#ece5ef", "#fffbf7", "#c9bfcd", "#d5bcff", "#26252b", "#503968");
        if ("pastel-royal".equals(t) || "pearl-silk".equals(t)) {
            return new WidgetSkin(false, R.drawable.bg_cw_wcard_pastel_royal,
                    "#FFF0F7", "#ECE4FF", "#DDAEEB",
                    "#F9E4F8", "#DFB6EE", "#F4D5F7", "#FBE8F7", "#E2BAEF",
                    "#211030", "#56386E", "#220E33", "#7A5496", "#88349E", "#FFF5FB", "#963CA8");
        }
        if ("violet-bloom".equals(t)) {
            return new WidgetSkin(false, R.drawable.bg_cw_wcard_violet_bloom,
                    "#FFF0FC", "#F3DCF9", "#E4A8E6",
                    "#FADDF6", "#E4B0E6", "#F7CEF2", "#FBE4F8", "#E6B4E8",
                    "#260F29", "#633269", "#260D29", "#884E90", "#A82B9A", "#FFF5FC", "#B02EA1");
        }
        if ("baby-pink".equals(t)) {
            return new WidgetSkin(false, R.drawable.bg_cw_wcard_baby_pink,
                    "#FFF2F7", "#FFDCEB", "#F5A6C8",
                    "#FFE0EC", "#F5B3CF", "#FFCEE2", "#FFE6F0", "#F7B8D2",
                    "#260D19", "#662E48", "#260B18", "#8F4868", "#C42564", "#FFF5F9", "#D42C6D");
        }
        if ("coral-pink".equals(t)) {
            return new WidgetSkin(false, R.drawable.bg_cw_wcard_coral_pink,
                    "#FFF4EF", "#FFE0D6", "#F5B2A2",
                    "#FFE3DA", "#F5BBA8", "#FFD4C6", "#FFEAE2", "#F7C0B2",
                    "#29100C", "#69362D", "#290E09", "#8F5044", "#C43827", "#FFF7F4", "#D6402E");
        }
        if ("pastel-blue".equals(t)) {
            return new WidgetSkin(false, R.drawable.bg_cw_wcard_pastel_blue,
                    "#F0F7FF", "#D9ECFF", "#9CC8F7",
                    "#DCEEFF", "#A6CEF7", "#CCE4FF", "#E3F1FF", "#AED2F7",
                    "#0D1C30", "#315075", "#0B192E", "#4D7099", "#1E5BB0", "#F4FAFF", "#2266C4");
        }
        if ("pastel-lavender".equals(t)) {
            return new WidgetSkin(false, R.drawable.bg_cw_wcard_pastel_lavender,
                    "#F5F0FF", "#E2D6FF", "#BBA6F7",
                    "#E6DCFF", "#C2AEF7", "#DDD0FF", "#ECE4FF", "#C8B6F7",
                    "#190E30", "#483475", "#180C33", "#69529E", "#5B30CC", "#F7F4FF", "#6438D9");
        }
        if ("midnight-navy".equals(t)) {
            return new WidgetSkin(true, R.drawable.bg_cw_wcard_midnight_navy,
                    "#1B2B47", "#0D1526", "#3B639C",
                    "#1D2F4F", "#3B639C", "#224070", "#16233B", "#4674B5",
                    "#F4F9FF", "#D2E3F7", "#FFFFFF", "#A3BDDD", "#DCEEFF", "#0D1526", "#3574CC");
        }
        if ("rose-noir".equals(t)) {
            return new WidgetSkin(true, R.drawable.bg_cw_wcard_rose_noir,
                    "#2E1B29", "#1A1018", "#7D3E5F",
                    "#331D2D", "#7D3E5F", "#4D2239", "#261622", "#8F486D",
                    "#FFF5F9", "#EDD4DF", "#FFFFFF", "#CCA8B9", "#FFDBED", "#1A1018", "#C9427D");
        }
        if ("midnight-black".equals(t)) {
            return new WidgetSkin(true, R.drawable.bg_cw_wcard_midnight_black,
                    "#221F2E", "#121118", "#664563",
                    "#262133", "#664563", "#3B2438", "#1B1926", "#785275",
                    "#FAF6F9", "#DFD4DE", "#FFFFFF", "#B8A8BA", "#FFD9EA", "#121118", "#B84B7C");
        }
        if ("pure-obsidian".equals(t)) {
            return new WidgetSkin(true, R.drawable.bg_cw_wcard_pure_obsidian,
                    "#14161D", "#060608", "#333947",
                    "#171920", "#383F4F", "#222630", "#101217", "#434C5E",
                    "#F8FAFC", "#CBD5E1", "#FFFFFF", "#94A3B8", "#F1F5F9", "#060608", "#3B4252");
        }
        if ("imperial-violet".equals(t)) {
            return new WidgetSkin(true, R.drawable.bg_cw_wcard_imperial_violet,
                    "#1A1033", "#0C0718", "#7B54B8",
                    "#1F143D", "#8C68C9", "#2E1A59", "#150D2A", "#A88764",
                    "#FAF7FF", "#E2D8F7", "#FFFFFF", "#CBBCEB", "#F6DCA8", "#0C0718", "#6328C7");
        }
        return new WidgetSkin(true, R.drawable.bg_cw_wcard_velvet_dusk,
                "#241D3F", "#130F24", "#5D4599",
                "#281F47", "#5D4599", "#362763", "#1E1736", "#6A50AD",
                "#F8F5FF", "#DED6F5", "#FFFFFF", "#B6A8DC", "#EADFFF", "#130F24", "#7B52E6");
    }

    private static boolean isValidFontHeader(byte[] data) {
        if (data == null || data.length < 1024) return false;
        int b0 = data[0] & 0xFF;
        int b1 = data[1] & 0xFF;
        int b2 = data[2] & 0xFF;
        int b3 = data[3] & 0xFF;
        if (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) return true;
        if (b0 == 'O' && b1 == 'T' && b2 == 'T' && b3 == 'O') return true;
        if (b0 == 't' && b1 == 'r' && b2 == 'u' && b3 == 'e') return true;
        return false;
    }

    private static byte[] fetchUrlBytes(String urlStr, String userAgent, int maxBytes) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(9500);
            conn.setInstanceFollowRedirects(true);
            if (userAgent != null && !userAgent.isEmpty()) {
                conn.setRequestProperty("User-Agent", userAgent);
            }
            if (conn.getResponseCode() != 200) return null;
            InputStream is = conn.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            int total = 0;
            while ((n = is.read(buf)) > 0) {
                total += n;
                if (total > maxBytes) {
                    is.close();
                    return null;
                }
                bos.write(buf, 0, n);
            }
            is.close();
            return bos.toByteArray();
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Exception ignored) {}
            }
        }
    }

    private static String extractFirstTtfUrlFromCss(String css) {
        if (css == null || css.isEmpty()) return "";
        int idx = css.indexOf("url(");
        while (idx >= 0) {
            int end = css.indexOf(')', idx + 4);
            if (end > idx) {
                String raw = css.substring(idx + 4, end).trim();
                if (raw.length() >= 2) {
                    char first = raw.charAt(0);
                    char last = raw.charAt(raw.length() - 1);
                    if ((first == '\'' && last == '\'') || (first == (char) 34 && last == (char) 34)) {
                        raw = raw.substring(1, raw.length() - 1).trim();
                    }
                }
                if (raw.startsWith("http") && (raw.contains(".ttf") || raw.contains(".otf") || raw.contains("gstatic.com"))) {
                    return raw;
                }
            }
            idx = css.indexOf("url(", idx + 4);
        }
        return "";
    }

    private static String[] getFontCandidateSources(String fontId) {
        if ("cute".equals(fontId)) {
            return new String[]{
                    "TTF:https://cdn.jsdelivr.net/gh/google/fonts@main/ofl/jua/Jua-Regular.ttf",
                    "TTF:https://raw.githubusercontent.com/google/fonts/main/ofl/jua/Jua-Regular.ttf",
                    "CSS:https://fonts.googleapis.com/css?family=Jua",
                    "CSS:https://fonts.loli.net/css?family=Jua"
            };
        }
        if ("hand".equals(fontId)) {
            return new String[]{
                    "TTF:https://cdn.jsdelivr.net/gh/google/fonts@main/ofl/gaegu/Gaegu-Bold.ttf",
                    "TTF:https://raw.githubusercontent.com/google/fonts/main/ofl/gaegu/Gaegu-Bold.ttf",
                    "CSS:https://fonts.googleapis.com/css?family=Gaegu:700",
                    "CSS:https://fonts.loli.net/css?family=Gaegu:700"
            };
        }
        if ("serif".equals(fontId)) {
            return new String[]{
                    "TTF:https://cdn.jsdelivr.net/gh/google/fonts@main/ofl/gowunbatang/GowunBatang-Bold.ttf",
                    "TTF:https://raw.githubusercontent.com/google/fonts/main/ofl/gowunbatang/GowunBatang-Bold.ttf",
                    "CSS:https://fonts.googleapis.com/css?family=Gowun+Batang:700",
                    "CSS:https://fonts.loli.net/css?family=Gowun+Batang:700"
            };
        }
        if ("modern".equals(fontId)) {
            return new String[]{
                    "TTF:https://cdn.jsdelivr.net/gh/google/fonts@main/ofl/ibmplexsanskr/IBMPlexSansKR-SemiBold.ttf",
                    "TTF:https://raw.githubusercontent.com/google/fonts/main/ofl/ibmplexsanskr/IBMPlexSansKR-SemiBold.ttf",
                    "CSS:https://fonts.googleapis.com/css?family=IBM+Plex+Sans+KR:600",
                    "CSS:https://fonts.loli.net/css?family=IBM+Plex+Sans+KR:600"
            };
        }
        if ("sans".equals(fontId)) {
            return new String[]{
                    "TTF:https://cdn.jsdelivr.net/gh/orioncactus/pretendard@v1.3.9/packages/pretendard/dist/public/static/Pretendard-Bold.otf",
                    "TTF:https://cdn.jsdelivr.net/gh/google/fonts@main/ofl/ibmplexsanskr/IBMPlexSansKR-Bold.ttf",
                    "CSS:https://fonts.googleapis.com/css?family=Noto+Sans+KR:700"
            };
        }
        return new String[0];
    }

    private static void triggerAsyncFontDownloadIfNeeded(final Context appCtx, final String fontId) {
        if (appCtx == null || fontId == null || "system".equals(fontId)) return;
        synchronized (sDownloadingFonts) {
            if (sDownloadingFonts.contains(fontId)) return;
            sDownloadingFonts.add(fontId);
        }
        new Thread(() -> {
            try {
                File dir = new File(appCtx.getFilesDir(), "cw_widget_fonts");
                if (!dir.exists()) dir.mkdirs();
                File outFile = new File(dir, fontId + ".ttf");
                if (outFile.exists() && outFile.length() > 1024L) {
                    Typeface tf = Typeface.createFromFile(outFile);
                    if (tf != null) {
                        synchronized (sTypefaceCache) {
                            sTypefaceCache.put(fontId, tf);
                        }
                        updateAllWidgets(appCtx);
                        return;
                    }
                }
                String legacyAndroidUa = "Mozilla/5.0 (Linux; U; Android 4.1.2; ko-kr) AppleWebKit/534.30 (KHTML, like Gecko) Version/4.0 Mobile Safari/534.30";
                String[] sources = getFontCandidateSources(fontId);
                for (String src : sources) {
                    byte[] fontBytes = null;
                    if (src.startsWith("CSS:")) {
                        byte[] cssBytes = fetchUrlBytes(src.substring(4), legacyAndroidUa, 65536);
                        if (cssBytes != null) {
                            String ttfUrl = extractFirstTtfUrlFromCss(new String(cssBytes, "UTF-8"));
                            if (!ttfUrl.isEmpty()) {
                                fontBytes = fetchUrlBytes(ttfUrl, legacyAndroidUa, 12 * 1024 * 1024);
                            }
                        }
                    } else if (src.startsWith("TTF:")) {
                        fontBytes = fetchUrlBytes(src.substring(4), "ChanwanWidget/1.0", 12 * 1024 * 1024);
                    }
                    if (isValidFontHeader(fontBytes)) {
                        File tmp = new File(dir, fontId + ".tmp");
                        FileOutputStream fos = new FileOutputStream(tmp);
                        fos.write(fontBytes);
                        fos.flush();
                        fos.close();
                        if (outFile.exists()) outFile.delete();
                        tmp.renameTo(outFile);
                        Typeface tf = Typeface.createFromFile(outFile);
                        if (tf != null) {
                            synchronized (sTypefaceCache) {
                                sTypefaceCache.put(fontId, tf);
                            }
                            updateAllWidgets(appCtx);
                            return;
                        }
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                synchronized (sDownloadingFonts) {
                    sDownloadingFonts.remove(fontId);
                }
            }
        }, "ChanwanWidgetFontFetch").start();
    }

    private static Typeface resolveWidgetTypeface(Context context, String rawFontId, boolean bold) {
        String fid = rawFontId != null ? rawFontId.trim() : "sans";
        if (fid.isEmpty() || "default".equals(fid)) fid = "sans";
        int style = bold ? Typeface.BOLD : Typeface.NORMAL;

        if ("system".equals(fid)) {
            return Typeface.create(Typeface.DEFAULT, style);
        }

        synchronized (sTypefaceCache) {
            Typeface mem = sTypefaceCache.get(fid);
            if (mem != null) {
                return Typeface.create(mem, style);
            }
        }

        try {
            File cachedFile = new File(new File(context.getFilesDir(), "cw_widget_fonts"), fid + ".ttf");
            if (cachedFile.exists() && cachedFile.length() > 1024L) {
                Typeface diskTf = Typeface.createFromFile(cachedFile);
                if (diskTf != null) {
                    synchronized (sTypefaceCache) {
                        sTypefaceCache.put(fid, diskTf);
                    }
                    return Typeface.create(diskTf, style);
                }
            }
        } catch (Throwable ignored) {}

        triggerAsyncFontDownloadIfNeeded(context.getApplicationContext(), fid);

        if ("serif".equals(fid)) return Typeface.create(Typeface.SERIF, style);
        if ("modern".equals(fid)) return Typeface.create("sans-serif-light", style);
        if ("cute".equals(fid) || "hand".equals(fid)) return Typeface.create("sans-serif-rounded", style);
        return Typeface.create("sans-serif-medium", style);
    }

    private static Bitmap decodeTinyAvatarB64(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        try {
            int comma = raw.indexOf(',');
            String b64 = comma >= 0 ? raw.substring(comma + 1) : raw;
            byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
            if (bytes == null || bytes.length < 32) return null;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void drawSingleAvatarCircle(Canvas cv, float cx, float cy, float radius,
                                               Bitmap srcBmp, String fallbackChar, Typeface tf,
                                               int gradC1, int gradC2, int borderColor, float borderWidth) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (srcBmp != null && srcBmp.getWidth() > 0 && srcBmp.getHeight() > 0) {
            BitmapShader shader = new BitmapShader(srcBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float scale = Math.max((radius * 2f) / srcBmp.getWidth(), (radius * 2f) / srcBmp.getHeight());
            Matrix m = new Matrix();
            m.setScale(scale, scale);
            m.postTranslate(cx - (srcBmp.getWidth() * scale) * 0.5f, cy - (srcBmp.getHeight() * scale) * 0.5f);
            shader.setLocalMatrix(m);
            p.setShader(shader);
            cv.drawCircle(cx, cy, radius, p);
        } else {
            p.setShader(new LinearGradient(cx - radius, cy - radius, cx + radius, cy + radius, gradC1, gradC2, Shader.TileMode.CLAMP));
            cv.drawCircle(cx, cy, radius, p);
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
            tp.setColor(Color.WHITE);
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTypeface(tf);
            tp.setFakeBoldText(true);
            tp.setTextSize(radius * 0.90f);
            Paint.FontMetrics fm = tp.getFontMetrics();
            float ty = cy - (fm.ascent + fm.descent) * 0.5f;
            cv.drawText(fallbackChar, cx, ty, tp);
        }
        if (borderWidth > 0f) {
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG);
            bp.setStyle(Paint.Style.STROKE);
            bp.setStrokeWidth(borderWidth);
            bp.setColor(borderColor);
            cv.drawCircle(cx, cy, radius, bp);
        }
    }

    private static Bitmap buildCoupleAvatarDuoBitmap(SharedPreferences prefs, WidgetSkin skin, int presStateKind) {
        int w = 148;
        int h = 92;
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Bitmap swBmp = decodeTinyAvatarB64(prefs.getString("widget_suwan_avatar_b64", ""));
        Bitmap jcBmp = decodeTinyAvatarB64(prefs.getString("widget_jingchan_avatar_b64", ""));
        drawSingleAvatarCircle(cv, 42f, 46f, 37f, swBmp, "完", Typeface.DEFAULT_BOLD,
                skin.accentColor, skin.subColor, skin.cutoutRingColor, 4.2f);
        int ringColor = (presStateKind == 1)
                ? Color.parseColor("#10B981")
                : (presStateKind == 2 ? Color.parseColor("#A78BFA") : (skin.isDark ? Color.parseColor("#64748B") : Color.parseColor("#CBD5E1")));
        drawSingleAvatarCircle(cv, 98f, 46f, 37f, jcBmp, "灿", Typeface.DEFAULT_BOLD,
                Color.parseColor("#D9688C"), skin.accentColor, ringColor, 4.0f);
        if (swBmp != null) swBmp.recycle();
        if (jcBmp != null) jcBmp.recycle();
        return out;
    }

    private static void drawCenteredTextY(Canvas cv, String txt, float x, float centerY, TextPaint tp) {
        if (txt == null || txt.isEmpty()) return;
        Paint.FontMetrics fm = tp.getFontMetrics();
        float baseline = centerY - (fm.ascent + fm.descent) * 0.5f;
        cv.drawText(txt, x, baseline, tp);
    }

    private static String normalizeSingleLine(String s) {
        if (s == null) return "";
        return s.replace((char) 10, ' ').replace((char) 13, ' ').trim();
    }

    private static String translateCoreForWidgetRole(String myRole, String rawCore) {
        return translateCoreForWidgetRole(myRole, rawCore, true);
    }

    private static String translateCoreForWidgetRole(String myRole, String rawCore, boolean allowNetwork) {
        if (rawCore == null || rawCore.trim().isEmpty()) return "";
        boolean isJc = "jingchan".equals(myRole);
        String c = (!isJc ? ChanwanPushService.convertChineseBracketEmojis(rawCore) : rawCore).trim();
        boolean needKo = !isJc && ChanwanPushService.hasAnyCjk(c);
        boolean needZh = isJc && ChanwanPushService.hasHangul(c);
        if (!needKo && !needZh) return c;

        String cacheKey = (isJc ? "zh:" : "ko:") + c;
        synchronized (sWidgetTransCache) {
            String hit = sWidgetTransCache.get(cacheKey);
            if (hit != null && !hit.isEmpty()) return hit;
        }

        // Fast 0ms offline dictionary & multi-clause lookup (safe on Main UI Thread!)
        String instant = ChanwanPushService.instantCouplePhraseTranslate(c, isJc);
        if (!instant.isEmpty() && (isJc ? !ChanwanPushService.hasHangul(instant) : !ChanwanPushService.hasAnyCjk(instant))) {
            synchronized (sWidgetTransCache) {
                if (sWidgetTransCache.size() > 160) sWidgetTransCache.clear();
                sWidgetTransCache.put(cacheKey, instant);
            }
            return instant;
        }
        if (!isJc) {
            String norm = ChanwanPushService.preNormalizeChineseSlangForKo(c);
            String instant2 = ChanwanPushService.instantCouplePhraseTranslate(norm, false);
            if (!instant2.isEmpty() && !ChanwanPushService.hasAnyCjk(instant2)) {
                synchronized (sWidgetTransCache) {
                    if (sWidgetTransCache.size() > 160) sWidgetTransCache.clear();
                    sWidgetTransCache.put(cacheKey, instant2);
                }
                return instant2;
            }
        }

        if (!allowNetwork) {
            return c;
        }

        String tr = ChanwanPushService.ensureBodyTranslatedForRole(myRole, c);
        if (tr != null && !tr.trim().isEmpty() && !tr.trim().equals(c)) {
            String cleanTr = tr.trim();
            boolean validTarget = isJc ? !ChanwanPushService.hasHangul(cleanTr) : !ChanwanPushService.hasAnyCjk(cleanTr);
            if (validTarget || (!isJc && ChanwanPushService.hasHangul(cleanTr))) {
                synchronized (sWidgetTransCache) {
                    if (sWidgetTransCache.size() > 160) sWidgetTransCache.clear();
                    sWidgetTransCache.put(cacheKey, cleanTr);
                }
                return cleanTr;
            }
        }
        return c;
    }

    private static String ensureWidgetLineInViewerLanguage(String myRole, String rawLine) {
        return ensureWidgetLineInViewerLanguage(myRole, rawLine, true);
    }

    private static String ensureWidgetLineInViewerLanguage(String myRole, String rawLine, boolean allowNetwork) {
        if (rawLine == null || rawLine.trim().isEmpty()) return "";
        String line = rawLine.trim();
        boolean isJc = "jingchan".equals(myRole);

        // CRITICAL FIX: Strip '💬 징찬: ' or '💜 징찬 · ' prefix FIRST!
        // Never test hasCjkNoHangul(line) on the full prefixed string because '징찬' IS Hangul!
        String prefix = "";
        String core = line;
        int colonIdx = line.indexOf(": ");
        if (colonIdx > 0 && colonIdx < 18) {
            prefix = line.substring(0, colonIdx + 2);
            core = line.substring(colonIdx + 2).trim();
        } else {
            int dotIdx = line.indexOf(" · ");
            if (dotIdx > 0 && dotIdx < 18) {
                prefix = line.substring(0, dotIdx + 3);
                core = line.substring(dotIdx + 3).trim();
            }
        }

        if (!isJc) {
            core = ChanwanPushService.convertChineseBracketEmojis(core);
        }
        boolean hasUntranslated = (!isJc && ChanwanPushService.hasAnyCjk(core))
                || (isJc && ChanwanPushService.hasHangul(core));
        if (!hasUntranslated) {
            return prefix + core;
        }
        return prefix + translateCoreForWidgetRole(myRole, core, allowNetwork);
    }

    private static boolean lineStillNeedsViewerTranslation(String myRole, String rawLine) {
        if (rawLine == null || rawLine.isEmpty()) return false;
        boolean isJc = "jingchan".equals(myRole);
        String core = rawLine.trim();
        int colonIdx = core.indexOf(": ");
        if (colonIdx > 0 && colonIdx < 18) {
            core = core.substring(colonIdx + 2).trim();
        } else {
            int dotIdx = core.indexOf(" · ");
            if (dotIdx > 0 && dotIdx < 18) {
                core = core.substring(dotIdx + 3).trim();
            }
        }
        return (!isJc && ChanwanPushService.hasAnyCjk(core)) || (isJc && ChanwanPushService.hasHangul(core));
    }

    private static void triggerAsyncWidgetHealTranslation(final Context context, final String myRole, final String untranslatedLine) {
        if (context == null || untranslatedLine == null || untranslatedLine.isEmpty()) return;
        final String key = myRole + "|" + untranslatedLine;
        synchronized (sPendingWidgetAsyncTrans) {
            if (sPendingWidgetAsyncTrans.contains(key)) return;
            sPendingWidgetAsyncTrans.add(key);
        }
        final Context appCtx = context.getApplicationContext();
        WIDGET_BG_EXEC.execute(() -> {
            try {
                String healed = ensureWidgetLineInViewerLanguage(myRole, untranslatedLine, true);
                if (!healed.isEmpty() && !healed.equals(untranslatedLine) && !lineStillNeedsViewerTranslation(myRole, healed)) {
                    SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                    SharedPreferences.Editor ed = prefs.edit();
                    String curMsg = prefs.getString("widget_last_msg", "");
                    if (untranslatedLine.equals(curMsg) || lineStillNeedsViewerTranslation(myRole, curMsg)) {
                        ed.putString("widget_last_msg", healed);
                    }
                    String curReal = prefs.getString("widget_last_real_partner_msg", "");
                    if (untranslatedLine.equals(curReal) || lineStillNeedsViewerTranslation(myRole, curReal)) {
                        ed.putString("widget_last_real_partner_msg", healed);
                    }
                    ed.apply();
                    updateAllWidgets(appCtx);
                }
            } catch (Throwable ignored) {
            } finally {
                synchronized (sPendingWidgetAsyncTrans) {
                    sPendingWidgetAsyncTrans.remove(key);
                }
            }
        });
    }

    public static void upgradeWidgetLastMessageTranslation(Context context, final String translatedBody, final String mid161) {
        if (context == null || translatedBody == null || translatedBody.trim().isEmpty()) return;
        final Context appCtx = context.getApplicationContext();
        WIDGET_BG_EXEC.execute(() -> {
            try {
                SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                String myRole = prefs.getString("role", "suwan");
                if(mid161==null || mid161.isEmpty() || !mid161.equals(prefs.getString("mid161","")))return;
                boolean isJc = "jingchan".equals(myRole);
                String pName = isJc ? "秀完" : "징찬";
                String clean = translatedBody.trim();
                if (isSelfAuthoredLine(clean, isJc)) return;
                String line = clean.startsWith("💬") ? clean : ("💬 " + pName + ": " + clean);
                String healed = sanitizeWidgetKoreanImperativeDrift(ensureWidgetLineInViewerLanguage(myRole, line, true), isJc);
                long curActTs = prefs.getLong("widget_partner_action_ts", 0L);
                SharedPreferences.Editor upEd = prefs.edit()
                        .putString("widget_last_msg", healed)
                        .putString("widget_last_real_partner_msg", healed);
                if (curActTs > 0L) upEd.putLong("widget_web_verified_partner_ts", curActTs);
                upEd.apply();
                updateAllWidgets(appCtx);
            } catch (Throwable ignored) {}
        });
    }

    private static boolean isSelfAuthoredLine(String line, boolean isJc) {
        if (line == null || line.isEmpty()) return false;
        String t = line.trim();
        if (!isJc) {
            return t.startsWith("수완:") || t.startsWith("수완(完)") || t.startsWith("나:");
        } else {
            return t.startsWith("靖灿:") || t.startsWith("징찬:") || t.startsWith("靖灿(灿)") || t.startsWith("我:");
        }
    }

    private static String computeFallbackPartnerBehaviorLine(SharedPreferences prefs, PresenceRenderInfo pres, boolean isJc) {
        String pName = isJc ? "秀完" : "징찬";
        long typingAt = prefs.getLong("widget_partner_typing_ms", 0L);
        long now = System.currentTimeMillis();
        if (typingAt > 0L && (now - typingAt) < 10000L) {
            return isJc ? ("✍️ " + pName + "正在输入消息...") : ("✍️ " + pName + "이가 지금 메시지를 입력 중이에요...");
        }
        boolean sleeping = prefs.getBoolean("widget_partner_sleeping", false);
        if (sleeping) {
            return isJc ? ("🌙 " + pName + "正在甜睡休息中") : ("🌙 " + pName + "이는 지금 꿈나라 수면 중이에요");
        }
        boolean inChat = prefs.getBoolean("widget_partner_in_chat", false);
        if (pres.stateKind == 1 && inChat) {
            return isJc ? ("💬 " + pName + "正在聊天室里看消息") : ("💬 " + pName + "이가 지금 대화방에 들어와 있어요");
        }
        String rawMood = stripLeadingSymbols(prefs.getString("widget_partner_mood_raw", ""));
        if (!rawMood.isEmpty()) {
            String cleanMood = rawMood.split("·")[0].trim();
            return isJc ? ("🌸 " + pName + "当前状态：" + cleanMood) : ("🌸 " + pName + " 현재 상태 · " + cleanMood);
        }
        if (pres.stateKind == 1) {
            return isJc ? ("✨ " + pName + "当前在线活动中") : ("✨ " + pName + "이가 지금 앱에 접속해 있어요");
        }
        return isJc ? ("💜 等待" + pName + "的新动态") : ("💜 " + pName + "이의 실시간 행동이 여기에 표시돼요");
    }

    private static Bitmap renderFullCoutureWidgetBitmap(
            Context context,
            SharedPreferences prefs,
            WidgetSkin skin,
            String fontId,
            int heartIconRes,
            int moodIconRes,
            String coupleTitle,
            String loveDDay,
            String meetupBadge,
            PresenceRenderInfo pres,
            String subMetaLine,
            String partnerActionLine,
            String updatedTime,
            int unreadCnt,
            String pokeLbl,
            boolean isJc,
            float wDp,
            float hDp
    ) {
        float safeWDp = Math.max(200f, Math.min(520f, wDp));
        float safeHDp = Math.max(76f, Math.min(340f, hDp));
        boolean isExpanded2Row = safeHDp >= 145f;

        String mfg220 = (Build.MANUFACTURER != null ? Build.MANUFACTURER : "") + " " + (Build.BRAND != null ? Build.BRAND : "");
        boolean isHuaweiOrHonor220 = mfg220.toUpperCase(Locale.US).contains("HUAWEI") || mfg220.toUpperCase(Locale.US).contains("HONOR");
        float scale = isHuaweiOrHonor220 ? 2.0f : 2.5f;
        while (scale > 1.25f && (Math.round(safeWDp * scale) * Math.round(safeHDp * scale) * 4L) > 580000L) {
            scale -= 0.15f;
        }
        int bmpW = Math.max(400, Math.round(safeWDp * scale));
        int bmpH = Math.max(160, Math.round(safeHDp * scale));
        Bitmap out = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);

        // Layer 0: Direct 135-deg Theme Card Gradient + Crisp 26dp Couture Border on Bitmap
        // (Guarantees 0ms atomic repaint across all 12 themes on Samsung One UI Launcher with zero XML drawable cache lag!)
        float outerInset = 0.75f * scale;
        float outerRad = (isExpanded2Row ? 25f : 22.5f) * scale;
        RectF outerRect = new RectF(outerInset, outerInset, bmpW - outerInset, bmpH - outerInset);
        Paint cardFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardFill.setShader(new LinearGradient(0f, 0f, (float) bmpW, (float) bmpH, new int[]{(skin.cardStartColor & 0x00ffffff)|0xee000000,(skin.cardEndColor & 0x00ffffff)|0xd6000000,(skin.cardStartColor & 0x00ffffff)|0xea000000}, new float[]{0f,0.60f,1f}, Shader.TileMode.CLAMP));
        cv.drawRoundRect(outerRect, outerRad, outerRad, cardFill);
        Paint sheen166 = new Paint(Paint.ANTI_ALIAS_FLAG);
        sheen166.setShader(new LinearGradient(0,0,bmpW*.35f,bmpH,
            new int[]{skin.isDark?0x40ffffff:0x9bffffff,0x04ffffff,0x00ffffff,0x20ffffff},
            new float[]{0f,.35f,.74f,1f},Shader.TileMode.CLAMP));
        cv.drawRoundRect(outerRect,outerRad,outerRad,sheen166);
        Paint cardBd = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardBd.setStyle(Paint.Style.STROKE);
        cardBd.setStrokeWidth(1.25f * scale);
        cardBd.setShader(new LinearGradient(0,0,0,bmpH,0xd9ffffff,skin.cardBorderColor,Shader.TileMode.CLAMP));
        cv.drawRoundRect(outerRect, outerRad, outerRad, cardBd);

        Typeface tfBold = resolveWidgetTypeface(context, fontId, true);
        Typeface tfReg = resolveWidgetTypeface(context, fontId, false);
        boolean needFakeBold = "cute".equals(fontId) || "hand".equals(fontId);

        float padX = (isExpanded2Row ? 14.5f : 11.5f) * scale;
        float padTop = (isExpanded2Row ? 13.5f : 10.5f) * scale;
        float padBot = (isExpanded2Row ? 13.5f : 10.5f) * scale;
        float headerH = (isExpanded2Row ? 40f : 28.5f) * scale;
        float headerCy = padTop + headerH * 0.5f;

        // 1. Overlapping Couple Medallions (`完` · `灿` or Custom Couple Photos)
        float medR = (isExpanded2Row ? 18f : 13.0f) * scale;
        float swCx = padX + medR;
        float jcCx = swCx + medR * 1.38f;

        Bitmap swBmp = decodeTinyAvatarB64(prefs.getString("widget_suwan_avatar_b64", ""));
        Bitmap jcBmp = decodeTinyAvatarB64(prefs.getString("widget_jingchan_avatar_b64", ""));

        drawSingleAvatarCircle(cv, swCx, headerCy, medR, swBmp, "完", tfBold,
                skin.accentColor, skin.subColor, skin.cutoutRingColor, 1.8f * scale);

        Paint cutP = new Paint(Paint.ANTI_ALIAS_FLAG);
        cutP.setColor(skin.cutoutRingColor);
        cv.drawCircle(jcCx, headerCy, medR + 1.9f * scale, cutP);

        int ringColor = (pres.stateKind == 1)
                ? Color.parseColor("#10B981")
                : (pres.stateKind == 2 ? Color.parseColor("#A78BFA") : (skin.isDark ? Color.parseColor("#64748B") : Color.parseColor("#CBD5E1")));
        drawSingleAvatarCircle(cv, jcCx, headerCy, medR, jcBmp, "灿", tfBold,
                Color.parseColor("#D9688C"), skin.accentColor, ringColor, 1.8f * scale);

        Paint dotBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotBg.setColor(skin.cutoutRingColor);
        cv.drawCircle(jcCx + medR * 0.72f, headerCy + medR * 0.72f, 3.8f * scale, dotBg);
        Paint dotFg = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotFg.setColor(ringColor);
        cv.drawCircle(jcCx + medR * 0.72f, headerCy + medR * 0.72f, 2.6f * scale, dotFg);

        if (swBmp != null) swBmp.recycle();
        if (jcBmp != null) jcBmp.recycle();

        // 2. Right Tactile Heart-Poke Jewel Capsule
        TextPaint pokeTp = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        pokeTp.setTypeface(tfBold);
        pokeTp.setFakeBoldText(needFakeBold);
        pokeTp.setColor(skin.btnTextColor);
        pokeTp.setTextSize((isExpanded2Row ? 12.5f : 11f) * scale);

        float icoPokeSz = (isExpanded2Row ? 15.5f : 13.5f) * scale;
        float pokePadH = (isExpanded2Row ? 13f : 10.5f) * scale;
        float pokeGap = 4.5f * scale;
        float pokeTxtW = pokeTp.measureText(pokeLbl);
        float pokeW = pokePadH * 2f + icoPokeSz + pokeGap + pokeTxtW;
        float pokeH = (isExpanded2Row ? 32f : 25.5f) * scale;
        float pokeRight = bmpW - padX;
        float pokeLeft = pokeRight - pokeW;
        RectF pokeRect = new RectF(pokeLeft, headerCy - pokeH * 0.5f, pokeRight, headerCy + pokeH * 0.5f);

        Paint pokeFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        pokeFill.setColor(skin.jewelBgColor);
        cv.drawRoundRect(pokeRect, pokeH * 0.5f, pokeH * 0.5f, pokeFill);

        Paint pokeStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        pokeStroke.setStyle(Paint.Style.STROKE);
        pokeStroke.setStrokeWidth(1.0f * scale);
        pokeStroke.setColor(skin.jewelBorderColor);
        cv.drawRoundRect(pokeRect, pokeH * 0.5f, pokeH * 0.5f, pokeStroke);

        Bitmap heartBmp = getCachedIconBitmap(context, heartIconRes);
        if (heartBmp != null) {
            RectF dst = new RectF(pokeLeft + pokePadH, headerCy - icoPokeSz * 0.5f, pokeLeft + pokePadH + icoPokeSz, headerCy + icoPokeSz * 0.5f);
            cv.drawBitmap(heartBmp, null, dst, glassIconPaint(pokeTp.getColor()));
        }
        drawCenteredTextY(cv, pokeLbl, pokeLeft + pokePadH + icoPokeSz + pokeGap, headerCy, pokeTp);

        // 3. Couple Names + Hero D+ + Optional Meetup D- Pill
        float titleX = jcCx + medR + (isExpanded2Row ? 10f : 8f) * scale;
        float maxTitleW = Math.max(40f, pokeLeft - titleX - 8f * scale);

        TextPaint nameTp = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        nameTp.setTypeface(tfBold);
        nameTp.setFakeBoldText(needFakeBold);
        nameTp.setColor(skin.subColor);
        nameTp.setTextSize((isExpanded2Row ? 12f : 10f) * scale);
        String safeTitle = TextUtils.ellipsize(coupleTitle != null && !coupleTitle.isEmpty() ? coupleTitle : "수완 ♥ 靖灿", nameTp, maxTitleW, TextUtils.TruncateAt.END).toString();
        drawCenteredTextY(cv, safeTitle, titleX, headerCy - (isExpanded2Row ? 10f : 7.5f) * scale, nameTp);

        TextPaint ddayTp = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        ddayTp.setTypeface(tfBold);
        ddayTp.setFakeBoldText(true);
        ddayTp.setColor(skin.titleColor);
        ddayTp.setTextSize((isExpanded2Row ? 21f : 16.2f) * scale);
        float ddayCy = headerCy + (isExpanded2Row ? 9.5f : 7.2f) * scale;
        drawCenteredTextY(cv, loveDDay, titleX, ddayCy, ddayTp);

        if (meetupBadge != null && !meetupBadge.isEmpty()) {
            float ddayW = ddayTp.measureText(loveDDay);
            TextPaint mpTp = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
            mpTp.setTypeface(tfBold);
            mpTp.setColor(skin.btnTextColor);
            mpTp.setTextSize((isExpanded2Row ? 10f : 8.8f) * scale);
            float mpTxtW = mpTp.measureText(meetupBadge);
            float mpPadH = 6.5f * scale;
            float mpH = (isExpanded2Row ? 18f : 15f) * scale;
            float mpLeft = titleX + ddayW + 6f * scale;
            if (mpLeft + mpTxtW + mpPadH * 2f < pokeLeft - 4f * scale) {
                RectF mpRect = new RectF(mpLeft, ddayCy - mpH * 0.5f, mpLeft + mpTxtW + mpPadH * 2f, ddayCy + mpH * 0.5f);
                Paint mpBg = new Paint(Paint.ANTI_ALIAS_FLAG);
                mpBg.setColor(skin.subPillBgColor);
                cv.drawRoundRect(mpRect, mpH * 0.5f, mpH * 0.5f, mpBg);
                drawCenteredTextY(cv, meetupBadge, mpLeft + mpPadH, ddayCy, mpTp);
            }
        }

        // 4. Lower Silk Partner-Action Lounge (100% Partner Behavior & Status!)
        float loungeGap = (isExpanded2Row ? 9.5f : 6.5f) * scale;
        float lTop = padTop + headerH + loungeGap;
        float lBot = bmpH - padBot;
        RectF lRect = new RectF(padX, lTop, bmpW - padX, lBot);
        float lRad = (isExpanded2Row ? 15.5f : 12.5f) * scale;

        Paint lFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        lFill.setShader(new LinearGradient(0,lTop,0,lBot,skin.msgBgColor,(skin.msgBgColor & 0x00ffffff)|0xe5000000,Shader.TileMode.CLAMP));
        cv.drawRoundRect(lRect, lRad, lRad, lFill);

        Paint lStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        lStroke.setStyle(Paint.Style.STROKE);
        lStroke.setStrokeWidth(1.0f * scale);
        lStroke.setShader(new LinearGradient(0,lTop,0,lBot,0x95ffffff,skin.msgBorderColor,Shader.TileMode.CLAMP));
        cv.drawRoundRect(lRect, lRad, lRad, lStroke);

        float inPadX = (isExpanded2Row ? 14f : 11.5f) * scale;
        float lHeight = lBot - lTop;
        float statusCy = isExpanded2Row ? (lTop + 17f * scale) : (lTop + lHeight * 0.34f);

        float curX = padX + inPadX;
        float dotR = (isExpanded2Row ? 3.5f : 3.0f) * scale;
        Paint pDot = new Paint(Paint.ANTI_ALIAS_FLAG);
        pDot.setColor(ringColor);
        cv.drawCircle(curX + dotR, statusCy, dotR, pDot);
        curX += dotR * 2f + 4.5f * scale;

        boolean isOnline = (pres.stateKind == 1);
        int presTxtColor = isOnline
                ? (skin.isDark ? Color.parseColor("#6EE7B7") : Color.parseColor("#059669"))
                : (pres.stateKind == 2
                    ? (skin.isDark ? Color.parseColor("#C4B5FD") : Color.parseColor("#6D28D9"))
                    : skin.subColor);

        TextPaint presTp = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        presTp.setTypeface(tfBold);
        presTp.setFakeBoldText(needFakeBold);
        presTp.setColor(presTxtColor);
        presTp.setTextSize((isExpanded2Row ? 11f : 9.8f) * scale);
        drawCenteredTextY(cv, pres.text, curX, statusCy, presTp);
        curX += presTp.measureText(pres.text) + 5.5f * scale;

        float rightEdge = bmpW - padX - inPadX;
        if (unreadCnt > 0) {
            String unrTxt = (isJc ? "未读 " : "안읽음 ") + unreadCnt;
            TextPaint uTp = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
            uTp.setTypeface(tfBold);
            uTp.setColor(Color.WHITE);
            uTp.setTextSize((isExpanded2Row ? 9.5f : 8.5f) * scale);
            float uW = uTp.measureText(unrTxt) + 11f * scale;
            float uH = (isExpanded2Row ? 16f : 14f) * scale;
            RectF uRect = new RectF(rightEdge - uW, statusCy - uH * 0.5f, rightEdge, statusCy + uH * 0.5f);
            Paint uBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            uBg.setColor(Color.parseColor("#F43F5E"));
            cv.drawRoundRect(uRect, uH * 0.5f, uH * 0.5f, uBg);
            drawCenteredTextY(cv, unrTxt, rightEdge - uW + 5.5f * scale, statusCy, uTp);
            rightEdge -= (uW + 5f * scale);
        }

        if (updatedTime != null && !updatedTime.isEmpty()) {
            TextPaint tmTp = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
            tmTp.setTypeface(tfReg);
            tmTp.setColor(skin.timeColor);
            tmTp.setTextSize((isExpanded2Row ? 10f : 9.2f) * scale);
            float tmW = tmTp.measureText(updatedTime);
            drawCenteredTextY(cv, updatedTime, rightEdge - tmW, statusCy, tmTp);
            rightEdge -= (tmW + 6f * scale);
        }

        float moodIcoSz = (isExpanded2Row ? 13f : 11.5f) * scale;
        if (curX + moodIcoSz + 20f * scale < rightEdge) {
            Bitmap moodBmp = getCachedIconBitmap(context, moodIconRes);
            if (moodBmp != null) {
                RectF mDst = new RectF(curX, statusCy - moodIcoSz * 0.5f, curX + moodIcoSz, statusCy + moodIcoSz * 0.5f);
                cv.drawBitmap(moodBmp, null, mDst, glassIconPaint(skin.subColor));
                curX += moodIcoSz + 3.5f * scale;
            }
            TextPaint stTp = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
            stTp.setTypeface(tfReg);
            stTp.setColor(skin.subColor);
            stTp.setTextSize((isExpanded2Row ? 10.8f : 9.8f) * scale);
            String safeSub = TextUtils.ellipsize(subMetaLine, stTp, Math.max(10f, rightEdge - curX), TextUtils.TruncateAt.END).toString();
            drawCenteredTextY(cv, safeSub, curX, statusCy, stTp);
        }

        TextPaint msgTp = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        msgTp.setTypeface(tfBold);
        msgTp.setFakeBoldText(needFakeBold);
        msgTp.setColor(skin.msgColor);
        msgTp.setTextSize((isExpanded2Row ? 14.2f : 12.6f) * scale);

        float msgLeft = padX + inPadX;
        float msgMaxW = Math.max(40f, (bmpW - padX - inPadX) - msgLeft);
        String cleanAction = normalizeSingleLine(partnerActionLine);

        if (!isExpanded2Row) {
            String oneLine = TextUtils.ellipsize(cleanAction, msgTp, msgMaxW, TextUtils.TruncateAt.END).toString();
            drawCenteredTextY(cv, oneLine, msgLeft, lTop + lHeight * 0.71f, msgTp);
        } else {
            float lineH = 19.5f * scale;
            float startY = statusCy + 24f * scale;
            int pos = 0;
            int len = cleanAction.length();
            for (int lineIdx = 0; lineIdx < 3 && pos < len; lineIdx++) {
                if (lineIdx == 2) {
                    String rem = TextUtils.ellipsize(cleanAction.substring(pos).trim(), msgTp, msgMaxW, TextUtils.TruncateAt.END).toString();
                    drawCenteredTextY(cv, rem, msgLeft, startY + lineIdx * lineH, msgTp);
                    break;
                }
                int cnt = msgTp.breakText(cleanAction, pos, len, true, msgMaxW, null);
                if (cnt <= 0) break;
                drawCenteredTextY(cv, cleanAction.substring(pos, pos + cnt).trim(), msgLeft, startY + lineIdx * lineH, msgTp);
                pos += cnt;
            }
        }

        return out;
    }

    @Override
    public void onReceive(final Context context, final Intent intent) {
        super.onReceive(context, intent);
        if (context == null || intent == null) return;
        MainActivity.applySavedSbPrefs173(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE));
        final String action = intent.getAction();
        if (ACTION_HEART_POKE.equals(action)) {
            handleWidgetHeartPoke(context.getApplicationContext(), goAsync());
        } else if (ACTION_REFRESH.equals(action)) {
            triggerSilentAutoRefresh(context.getApplicationContext(), goAsync());
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (context == null || appWidgetIds == null || appWidgetIds.length == 0) return;
        final Context appCtx = context.getApplicationContext();
        final int[] copyIds = appWidgetIds.clone();
        WIDGET_BG_EXEC.execute(() -> {
            try {
                AppWidgetManager mgr = AppWidgetManager.getInstance(appCtx);
                if (mgr == null) return;
                for (int appWidgetId : copyIds) {
                    updateSingleWidget(appCtx, mgr, appWidgetId);
                }
            } catch (Throwable ignored) {}
        });
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager appWidgetManager, int appWidgetId, Bundle newOptions) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions);
        if (context == null) return;
        final Context appCtx = context.getApplicationContext();
        WIDGET_BG_EXEC.execute(() -> {
            try {
                AppWidgetManager mgr = AppWidgetManager.getInstance(appCtx);
                if (mgr != null) updateSingleWidget(appCtx, mgr, appWidgetId);
            } catch (Throwable ignored) {}
        });
    }

    public static void updateAllWidgets(Context context) {
        if (context == null) return;
        final Context appCtx = context.getApplicationContext();
        WIDGET_BG_EXEC.execute(() -> {
            try {
                AppWidgetManager mgr = AppWidgetManager.getInstance(appCtx);
                if (mgr == null) return;
                ComponentName cn = new ComponentName(appCtx, ChanwanCoupleWidgetProvider.class);
                int[] ids = mgr.getAppWidgetIds(cn);
                if (ids != null && ids.length > 0) {
                    for (int id : ids) {
                        updateSingleWidget(appCtx, mgr, id);
                    }
                }
            } catch (Throwable ignored) {}
        });
    }

    public static int getActiveWidgetCount(Context context) {
        if (context == null) return 0;
        try {
            Context appCtx = context.getApplicationContext();
            AppWidgetManager mgr = AppWidgetManager.getInstance(appCtx);
            if (mgr == null) return 0;
            int[] ids = mgr.getAppWidgetIds(new ComponentName(appCtx, ChanwanCoupleWidgetProvider.class));
            return ids != null ? ids.length : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static String requestPinToHomeScreen(Context context) {
        if (context == null) return "error";
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                AppWidgetManager mgr = AppWidgetManager.getInstance(context);
                if (mgr != null && mgr.isRequestPinAppWidgetSupported()) {
                    ComponentName cn = new ComponentName(context, ChanwanCoupleWidgetProvider.class);
                    boolean ok = mgr.requestPinAppWidget(cn, null, null);
                    return ok ? "prompted" : "manual_guide";
                }
            }
            return "manual_guide";
        } catch (Throwable ignored) {
            return "manual_guide";
        }
    }

    // Called on the widget executor. Keep IDs and message timestamps only.
    private static int merge161(SharedPreferences p, SharedPreferences.Editor ed,
            JSONObject web, String id, long ts) {
        String scope = p.getString("role","suwan")+"|"+p.getString("room","");
        boolean same = scope.equals(p.getString("scope161",""));
        java.util.Set<String> empty = java.util.Collections.emptySet();
        java.util.Set<String> known = new java.util.HashSet<>(same ? p.getStringSet("known161",empty) : empty);
        long read = Math.max(same ? p.getLong("read161",0) : 0,p.getLong("my_read_upto_ts",0));
        int base = same ? p.getInt("base161",0) : p.contains("scope161") ? 0 : p.getInt("widget_unread_count",0);
        if (web != null) {
            long mark = web.optLong("read161",0);
            if (same && mark < p.getLong("read161",0)) return p.getInt("widget_unread_count",0);
            read = Math.max(read,mark);
            base = Math.max(0,web.optInt("unreadCount",0));
            JSONArray ids = web.optJSONArray("ids161");
            known.clear();
            if(ids!=null) for(int i=0;i<ids.length();i++) known.add(ids.optString(i,""));
            ed.putStringSet("known161",known);
        }
        java.util.Set<String> pending = new java.util.HashSet<>();
        boolean duplicate = known.contains(id);
        long nowMerge186 = System.currentTimeMillis();
        if(same) for(String row:p.getStringSet("pending161",empty)){
            int cut=row.indexOf(':');
            if(cut<1)continue;
            String k=row.substring(cut+1);
            if(known.contains(k))continue;
            long rowTs186;
            try { rowTs186 = Long.parseLong(row.substring(0,cut)); } catch (NumberFormatException invalid) { continue; }
            if (rowTs186 <= read) continue;
            // If WebView just synced its authoritative message list, drop any phantom pending ID older than 90s not present in WebView!
            if (web != null && (nowMerge186 - rowTs186) > 90000L) continue;
            pending.add(row);
            if(k.equals(id))duplicate=true;
        }
        if(!id.isEmpty() && ts>read && !duplicate)pending.add(ts+":"+id);
        int total=base+pending.size();
        ed.putString("scope161",scope).putInt("base161",base).putLong("read161",read)
          .putStringSet("pending161",pending).putInt("widget_unread_count",total);
        return total;
    }


    private static boolean isTestDiagLine226(String line) {
        if (line == null || line.isEmpty()) return false;
        return line.contains("이 폰의 알림 표시 테스트")
                || line.contains("本机通知显示测试")
                || line.contains("상단 OS 푸시 알림이 정상");
    }

    private static boolean isTransientJustNowActionLine(String line) {
        if (line == null || line.isEmpty()) return false;
        return line.contains("방금 내 메시지를 읽었어요")
                || line.contains("刚刚读了你的消息")
                || line.contains("방금 대화방에 들어왔어요")
                || line.contains("방금 앱에 접속했어요")
                || line.contains("지금 메시지를 입력 중")
                || line.contains("刚刚上线了")
                || line.contains("刚进入聊天室")
                || line.contains("正在输入消息");
    }

    private static String formatViewerTimeShort(long epochMs, boolean isJc) {
        long safeMs = epochMs > 1000000000000L ? epochMs : System.currentTimeMillis();
        SimpleDateFormat sdf = new SimpleDateFormat(isJc ? "HH:mm" : "a hh:mm", isJc ? Locale.CHINA : Locale.KOREA);
        sdf.setTimeZone(TimeZone.getTimeZone(isJc ? "Asia/Shanghai" : "Asia/Seoul"));
        return sdf.format(new Date(safeMs));
    }

    private static String sanitizeWidgetKoreanImperativeDrift(String line, boolean isJc) {
        if (isJc || line == null || line.isEmpty()) return line == null ? "" : line;
        String cleaned = line.replace("그런 말 좀 그만해", "그런 말 안 할래")
                             .replace("그런 말 그만해", "그런 말 안 할래");
        int colonIdx = cleaned.indexOf(": ");
        if (colonIdx > 0 && colonIdx < 18) {
            String pre = cleaned.substring(0, colonIdx + 2);
            String core = cleaned.substring(colonIdx + 2).trim();
            return pre + ChanwanPushService.convertPlainDiaryKoreanToSpokenBanmal(core, "");
        }
        return ChanwanPushService.convertPlainDiaryKoreanToSpokenBanmal(cleaned, "");
    }

    private static String nowKoreaTimeShort() {
        return formatViewerTimeShort(System.currentTimeMillis(), false);
    }

    public static void syncStyleImmediate(Context context, final String themeId, final String iconMode, final String fontId) {
        if (context == null) return;
        final Context appCtx = context.getApplicationContext();
        SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor ed = prefs.edit();
        boolean changed = false;
        if (themeId != null && !themeId.trim().isEmpty()) {
            String cleanT = themeId.trim();
            if (!cleanT.equals(prefs.getString("widget_theme_id", ""))) {
                ed.putString("widget_theme_id", cleanT);
                changed = true;
            }
        }
        if (iconMode != null && !iconMode.trim().isEmpty()) {
            String cleanI = iconMode.trim();
            if (!cleanI.equals(prefs.getString("widget_icon_mode", ""))) {
                ed.putString("widget_icon_mode", cleanI);
                changed = true;
            }
        }
        if (fontId != null && !fontId.trim().isEmpty()) {
            String cleanF = fontId.trim();
            if (!cleanF.equals(prefs.getString("widget_font_id", ""))) {
                ed.putString("widget_font_id", cleanF);
                changed = true;
            }
            triggerAsyncFontDownloadIfNeeded(appCtx, cleanF);
        }
        ed.putLong("widget_synced_at", System.currentTimeMillis());
        ed.apply();
        updateAllWidgets(appCtx);
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(appCtx);
            if (mgr != null) {
                int[] ids = mgr.getAppWidgetIds(new ComponentName(appCtx, ChanwanCoupleWidgetProvider.class));
                if (ids != null && ids.length > 0) {
                    Intent upd = new Intent(appCtx, ChanwanCoupleWidgetProvider.class);
                    upd.setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
                    upd.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids);
                    upd.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
                    appCtx.sendBroadcast(upd);
                }
            }
        } catch (Throwable ignored) {}
    }

    public static void saveAndSyncFromWebJson(Context context, final String rawJson) {
        if (context == null || rawJson == null || rawJson.isEmpty()) return;
        final Context appCtx = context.getApplicationContext();
        WIDGET_BG_EXEC.execute(() -> {
        try {
            JSONObject obj = new JSONObject(rawJson);
            SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String myRole = prefs.getString("role", "suwan");
            boolean isJc = "jingchan".equals(myRole);

            SharedPreferences.Editor ed = prefs.edit();
            if (obj.has("coupleTitle")) ed.putString("widget_couple_title", obj.optString("coupleTitle", "수완 ♥ 靖灿"));
            if (obj.has("startDate")) ed.putString("widget_start_date", obj.optString("startDate", ""));
            if (obj.has("ddayText")) ed.putString("widget_dday_text", obj.optString("ddayText", ""));
            if (obj.has("meetupDate")) ed.putString("widget_meetup_date", obj.optString("meetupDate", ""));
            if (obj.has("meetupTag")) ed.putString("widget_meetup_tag", obj.optString("meetupTag", ""));
            if (obj.has("partnerMood")) {
                String pmRaw = stripLeadingSymbols(obj.optString("partnerMood", ""));
                if (!pmRaw.isEmpty()) ed.putString("widget_partner_mood_raw", pmRaw);
            } else if (obj.has("partnerStatus")) {
                String psRaw = stripLeadingSymbols(obj.optString("partnerStatus", ""));
                if (!psRaw.isEmpty()) {
                    String derivedMood = psRaw.split("·")[0].trim();
                    if (!derivedMood.isEmpty()) ed.putString("widget_partner_mood_raw", derivedMood);
                }
            }
            if (obj.has("partnerStatus")) ed.putString("widget_partner_status", obj.optString("partnerStatus", ""));
            if (obj.has("partnerCity")) {
                String pcVal = obj.optString("partnerCity", "").trim();
                if (!pcVal.isEmpty()) ed.putString("widget_partner_city", pcVal);
            }
            if (obj.has("partnerTz")) {
                String ptzVal = obj.optString("partnerTz", "").trim();
                if (!ptzVal.isEmpty()) ed.putString("widget_partner_tz", ptzVal);
            }
            long incomingActTs = obj.optLong("partnerActionTs", 0L);
            long prevActTs = prefs.getLong("chatTs161", 0L);
            String incomingPartnerMid = obj.optString("lastPartnerMsgId", "").trim();
            if(obj.has("role161")&&!myRole.equals(obj.optString("role161","")))return;
            boolean hadStaleTestMsg226 = isTestDiagLine226(prefs.getString("widget_last_msg", "")) || isTestDiagLine226(prefs.getString("widget_last_real_partner_msg", ""));
            if(hadStaleTestMsg226 || incomingActTs>=prevActTs || (incomingActTs==0 && prefs.getInt("widget_unread_count",0)==0)){
            if(incomingActTs>0)ed.putLong("chatTs161",incomingActTs).putString("mid161",incomingPartnerMid);
            if (!incomingPartnerMid.isEmpty()) {
                ed.putString("widget_web_verified_msg_id", incomingPartnerMid);
            }
            if (incomingActTs > 0L) {
                long authoritativeLockTs = incomingActTs;
                ed.putLong("widget_partner_action_ts", incomingActTs);
                ed.putLong("widget_web_verified_partner_ts", authoritativeLockTs);
                ed.putLong("widget_web_verified_msg_ts", incomingActTs);
            }
            String strictViewerActTime = incomingActTs > 1000000000000L ? formatViewerTimeShort(incomingActTs, isJc) : "";
            if (obj.has("realPartnerMsg")) {
                String rMsg = obj.optString("realPartnerMsg", "").trim();
                if (!rMsg.isEmpty() && !isSelfAuthoredLine(rMsg, isJc) && !isTransientJustNowActionLine(rMsg)) {
                    String locReal = lineStillNeedsViewerTranslation(myRole, rMsg)
                            ? sanitizeWidgetKoreanImperativeDrift(ensureWidgetLineInViewerLanguage(myRole, rMsg), isJc)
                            : rMsg;
                    ed.putString("widget_last_real_partner_msg", locReal);
                    String rTime = !strictViewerActTime.isEmpty() ? strictViewerActTime : obj.optString("realPartnerTime", "").trim();
                    if (!rTime.isEmpty()) ed.putString("widget_last_real_partner_time", rTime);
                }
            }
            if (obj.has("lastMsg")) {
                String cand = obj.optString("lastMsg", "").trim();
                if (!cand.isEmpty() && !isSelfAuthoredLine(cand, isJc)) {
                    String locCand = lineStillNeedsViewerTranslation(myRole, cand)
                            ? sanitizeWidgetKoreanImperativeDrift(ensureWidgetLineInViewerLanguage(myRole, cand), isJc)
                            : cand;
                    ed.putString("widget_last_msg", locCand);
                    if (!isTransientJustNowActionLine(locCand) && !locCand.contains("현재 상태 ·") && !locCand.contains("当前状态")) {
                        ed.putString("widget_last_real_partner_msg", locCand);
                        String uTimeCand = !strictViewerActTime.isEmpty() ? strictViewerActTime : obj.optString("updatedTime", "").trim();
                        if (!uTimeCand.isEmpty() && !"방금".equals(uTimeCand) && !"刚刚".equals(uTimeCand) && !"실시간".equals(uTimeCand) && !"实时".equals(uTimeCand)) {
                            ed.putString("widget_last_real_partner_time", uTimeCand);
                        }
                    } else if (isTransientJustNowActionLine(locCand)) {
                        ed.putLong("widget_transient_just_now_ts", System.currentTimeMillis());
                    }
                } else if (isSelfAuthoredLine(cand, isJc)) {
                    ed.putString("widget_last_msg", "");
                }
            }
            if (obj.has("updatedTime")) {
                String rawUt = obj.optString("updatedTime", "").trim();
                boolean isEphemUt = "방금".equals(rawUt) || "刚刚".equals(rawUt) || "실시간".equals(rawUt) || "实时".equals(rawUt);
                ed.putString("widget_updated_time", (!isEphemUt && !strictViewerActTime.isEmpty()) ? strictViewerActTime : rawUt);
            }
            if (obj.has("themeId")) ed.putString("widget_theme_id", obj.optString("themeId", "velvet-dusk"));
            }
            if (obj.has("iconMode")) ed.putString("widget_icon_mode", obj.optString("iconMode", "pastel"));
            if (obj.has("fontId")) {
                String fid = obj.optString("fontId", "sans");
                ed.putString("widget_font_id", fid);
                triggerAsyncFontDownloadIfNeeded(appCtx, fid);
            }
            if (obj.has("partnerOnline")) ed.putBoolean("widget_partner_online", obj.optBoolean("partnerOnline", false));
            if (obj.has("partnerInChat")) ed.putBoolean("widget_partner_in_chat", obj.optBoolean("partnerInChat", false));
            if (obj.has("partnerSleeping")) ed.putBoolean("widget_partner_sleeping", obj.optBoolean("partnerSleeping", false));
            if (obj.has("partnerLastSeenMs")) {
                long ls = obj.optLong("partnerLastSeenMs", 0L);
                if (ls > 0L) ed.putLong("widget_partner_last_seen_ms", ls);
            }
            if (obj.has("partnerPresenceLabel")) ed.putString("widget_partner_presence_lbl", obj.optString("partnerPresenceLabel", ""));
            if (obj.has("heartCount")) ed.putInt("widget_heart_count", Math.max(0, obj.optInt("heartCount", 0)));
            if(obj.has("ids161"))merge161(prefs,ed,obj,"",0);
            else if(obj.has("unreadCount")) ed.putInt("widget_unread_count",Math.max(0,obj.optInt("unreadCount",0)));
            if (obj.has("suwanAvatarTiny")) {
                String swAv = obj.optString("suwanAvatarTiny", "");
                if (!swAv.isEmpty()) ed.putString("widget_suwan_avatar_b64", swAv);
            }
            if (obj.has("jingchanAvatarTiny")) {
                String jcAv = obj.optString("jingchanAvatarTiny", "");
                if (!jcAv.isEmpty()) ed.putString("widget_jingchan_avatar_b64", jcAv);
            }
            ed.putLong("widget_synced_at", System.currentTimeMillis());
            ed.apply();
            AppWidgetManager mgr = AppWidgetManager.getInstance(appCtx);
            if (mgr != null) {
                int[] ids = mgr.getAppWidgetIds(new ComponentName(appCtx, ChanwanCoupleWidgetProvider.class));
                if (ids != null) {
                    for (int id : ids) updateSingleWidget(appCtx, mgr, id);
                }
            }
        } catch (Throwable ignored) {}
        });
    }

    public static void onBackgroundSignalFromPartner(Context context, JSONObject ep) {
        if (context == null || ep == null) return;
        try {
            SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String myRole = prefs.getString("role", "suwan");
            boolean isJc = "jingchan".equals(myRole);
            String sigSender = ep.optString("myRole", ep.optString("sender", ep.optString("role", ""))).trim();
            if (!sigSender.isEmpty() && sigSender.equals(myRole)) {
                return;
            }

            String pName = isJc ? "秀完" : "징찬";
            String kind = ep.optString("kind", "");
            long nowMs = System.currentTimeMillis();
            long sigTs = ep.optLong("ts", 0L);
            boolean isStaleEphemeral = (sigTs <= 0L) || (Math.abs(nowMs - sigTs) > 120000L);
            if (isStaleEphemeral && ("presence".equals(kind) || "typing".equals(kind) || "read".equals(kind) || "chat_msg_fast".equals(kind))) {
                return;
            }
            SharedPreferences.Editor ed = prefs.edit();
            JSONObject sigCity = (!sigSender.isEmpty() && !sigSender.equals(myRole)) ? ep.optJSONObject("city") : null;
            if (sigCity != null) {
                String rawCN = sigCity.optString("name", "").trim();
                String rawCTz = sigCity.optString("tz", "").trim();
                boolean suspiciousKrOnJc = !isJc && "Asia/Seoul".equalsIgnoreCase(rawCTz) && !sigCity.optBoolean("manualPick", false) && !sigCity.optBoolean("isExactGps", false);
                if (!suspiciousKrOnJc) {
                    if (!rawCTz.isEmpty()) ed.putString("widget_partner_tz", rawCTz);
                    String shortCN = extractShortWidgetCityLabel(rawCN, isJc, rawCTz);
                    if (!shortCN.isEmpty()) ed.putString("widget_partner_city", shortCN);
                }
            }

            if ("presence".equals(kind)) {
                if (!ep.optBoolean("humanVerified", false)) return;
                boolean wasOn = prefs.getBoolean("widget_partner_online", false);
                boolean isOn = ep.optBoolean("online", true);
                boolean inChat = isOn && ep.optBoolean("inChatNow", false);
                ed.putBoolean("widget_partner_online", isOn);
                ed.putBoolean("widget_partner_in_chat", inChat);
                if (isOn) ed.putLong("widget_partner_last_seen_ms", nowMs);
                if (isOn && !wasOn && (nowMs - prefs.getLong("widget_partner_action_ts", 0L)) > 90000L) {
                    ed.putString("widget_last_msg", isJc
                            ? ("✨ " + pName + (inChat ? "刚进入聊天室" : "刚刚上线了"))
                            : ("✨ " + pName + (inChat ? "이가 방금 대화방에 들어왔어요" : "이가 방금 앱에 접속했어요")));
                    ed.putLong("widget_transient_just_now_ts", nowMs);
                    ed.putString("widget_updated_time", nowKoreaTimeShort());
                }
            } else if ("typing".equals(kind)) {
                boolean active = ep.optBoolean("active", true);
                ed.putBoolean("widget_partner_online", true);
                ed.putBoolean("widget_partner_in_chat", true);
                ed.putLong("widget_partner_last_seen_ms", nowMs);
                ed.putLong("widget_partner_typing_ms", active ? nowMs : 0L);
                if (active) {
                    ed.putString("widget_last_msg", isJc ? ("✍️ " + pName + "正在输入消息...") : ("✍️ " + pName + "이가 지금 메시지를 입력 중이에요..."));
                    ed.putLong("widget_transient_just_now_ts", nowMs);
                    ed.putString("widget_updated_time", isJc ? "刚刚" : "방금");
                }
            } else if ("read".equals(kind)) {
                if (!ep.optBoolean("humanVerified", false)) return;
                long readUpTo = ep.optLong("readUpToTs", 0L);
                long prevReadUpTo = prefs.getLong("widget_last_partner_read_upto_ts", 0L);
                ed.putBoolean("widget_partner_online", true);
                ed.putBoolean("widget_partner_in_chat", true);
                ed.putLong("widget_partner_last_seen_ms", nowMs);
                ed.putLong("widget_partner_typing_ms", 0L);
                if (readUpTo > prevReadUpTo) {
                    ed.putLong("widget_last_partner_read_upto_ts", readUpTo);
                    ed.putLong("widget_transient_just_now_ts", nowMs);
                    ed.putString("widget_last_msg", isJc ? ("👀 " + pName + "刚刚读了你的消息") : ("👀 " + pName + "이가 방금 내 메시지를 읽었어요"));
                    ed.putString("widget_updated_time", isJc ? "刚刚" : "방금");
                }
            } else if ("react".equals(kind)) {
                ed.putBoolean("widget_partner_online", true);
                ed.putLong("widget_partner_last_seen_ms", nowMs);
                ed.putLong("widget_partner_action_ts", nowMs);
                ed.putString("widget_last_msg", isJc ? ("💗 " + pName + "给你的消息点了爱心") : ("💗 " + pName + "이가 내 메시지에 공감했어요"));
                ed.putString("widget_updated_time", nowKoreaTimeShort());
            } else if ("partner_event_push".equals(kind)) {
                ed.putBoolean("widget_partner_online", true);
                ed.putLong("widget_partner_last_seen_ms", nowMs);
                ed.putLong("widget_partner_action_ts", nowMs);
                String ico = ep.optString("icon", "💜");
                String body = isJc ? ep.optString("bodyZh", ep.optString("titleZh", "")) : ep.optString("bodyKo", ep.optString("titleKo", ""));
                if (!body.isEmpty()) {
                    ed.putString("widget_last_msg", ico + " " + pName + " · " + body);
                    ed.putString("widget_updated_time", nowKoreaTimeShort());
                }
            } else if ("chat_msg_fast".equals(kind)) {
                ed.putBoolean("widget_partner_online", true);
                ed.putBoolean("widget_partner_in_chat", true);
                ed.putLong("widget_partner_last_seen_ms", nowMs);
                ed.putLong("widget_partner_typing_ms", 0L);
                JSONObject mObj = ep.optJSONObject("msg");
                if (mObj != null) {
                    long mTs = mObj.optLong("ts", sigTs > 0L ? sigTs : nowMs);
                    String mIdFast = mObj.optString("id", "").trim();
                    String webVerMidFast = prefs.getString("widget_web_verified_msg_id", "");
                    long webVerMsgTsFast = prefs.getLong("widget_web_verified_msg_ts", 0L);
                    String tr = mObj.optString("translated", "").trim();
                    String orig = mObj.optString("original", "").trim();
                    boolean trPend = tr.isEmpty() || tr.startsWith("⏳") || tr.startsWith("번역 중") || tr.startsWith("正在翻译");
                    String rawBody = !trPend ? tr : orig;
                    String locBody = translateCoreForWidgetRole(myRole, rawBody, false);
                    boolean alreadyWebLocked = (!mIdFast.isEmpty() && mIdFast.equals(webVerMidFast)) || (webVerMsgTsFast > 0L && mTs < webVerMsgTsFast);
                    if (!locBody.isEmpty() && !alreadyWebLocked && mTs>=prefs.getLong("chatTs161",0)) {
                        ed.putLong("chatTs161",mTs).putString("mid161",mIdFast);
                        String line = "💬 " + pName + ": " + sanitizeWidgetKoreanImperativeDrift(locBody, isJc);
                        String tFmt = formatViewerTimeShort(mTs, isJc);
                        ed.putLong("widget_partner_action_ts", Math.max(prefs.getLong("widget_partner_action_ts", 0L), mTs));
                        ed.putString("widget_last_msg", line);
                        ed.putString("widget_last_real_partner_msg", line);
                        ed.putString("widget_updated_time", tFmt);
                        ed.putString("widget_last_real_partner_time", tFmt);
                    }
                }
            } else if ("ai_trans".equals(kind)) {
                String msgSender = ep.optString("msgSender", "").trim();
                boolean fromPartner = !msgSender.isEmpty() && !msgSender.equals(myRole);
                String upTr = ep.optString("translated", "").trim();
                long mTs = ep.optLong("msgTs", sigTs > 0L ? sigTs : nowMs);
                long curActTs = prefs.getLong("widget_partner_action_ts", 0L);
                long webVerTs = prefs.getLong("widget_web_verified_partner_ts", 0L);
                String aiMid = ep.optString("msgId", "").trim();
                String curVerMid = prefs.getString("widget_web_verified_msg_id", "");
                long curVerMsgTs = prefs.getLong("widget_web_verified_msg_ts", 0L);
                boolean matchesLatestMsg = !aiMid.isEmpty() ? aiMid.equals(prefs.getString("mid161",curVerMid)) : mTs>0 && mTs==prefs.getLong("chatTs161",curVerMsgTs);
                if (fromPartner && !upTr.isEmpty() && !upTr.startsWith("⏳") && matchesLatestMsg) {
                    String locUp = lineStillNeedsViewerTranslation(myRole, upTr) ? translateCoreForWidgetRole(myRole, upTr, false) : upTr;
                    if (!locUp.isEmpty() && !lineStillNeedsViewerTranslation(myRole, locUp)) {
                        String line = "💬 " + pName + ": " + locUp;
                        ed.putString("widget_last_msg", line);
                        ed.putString("widget_last_real_partner_msg", line);
                        if (mTs > curActTs) ed.putLong("widget_partner_action_ts", mTs);
                    }
                } else {
                    return;
                }
            } else {
                return;
            }
            ed.apply();
            updateAllWidgets(context);
        } catch (Throwable ignored) {}
    }

    public static void onBackgroundStateSnapshot(final Context context, final String myRole, final JSONObject payload) {
        if (context == null || payload == null) return;
        final Context appCtx = context.getApplicationContext();
        WIDGET_BG_EXEC.execute(() -> {
        try {
            SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            SharedPreferences.Editor ed = prefs.edit();
            boolean isJc = "jingchan".equals(myRole);
            String partnerRole = isJc ? "suwan" : "jingchan";
            String pName = isJc ? "秀完" : "징찬";

            String sDate = payload.optString("startDate", "");
            if (!sDate.isEmpty()) ed.putString("widget_start_date", sDate);
            int hCnt = payload.optInt("heartCount", -1);
            if (hCnt >= 0) ed.putInt("widget_heart_count", hCnt);

            JSONObject nm = payload.optJSONObject("nextMeetup");
            if (nm != null) {
                ed.putString("widget_meetup_date", nm.optString("date", ""));
                ed.putString("widget_meetup_tag", nm.optString("place", ""));
            }

            JSONObject citiesObj = payload.optJSONObject("cities");
            if (citiesObj != null) {
                JSONObject pCityJson = citiesObj.optJSONObject(partnerRole);
                if (pCityJson != null) {
                    String pCityRaw = pCityJson.optString("name", "").trim();
                    String pTzRaw = pCityJson.optString("tz", "").trim();
                    if (!pTzRaw.isEmpty()) ed.putString("widget_partner_tz", pTzRaw);
                    String pShort = extractShortWidgetCityLabel(pCityRaw, isJc, pTzRaw);
                    if (!pShort.isEmpty()) ed.putString("widget_partner_city", pShort);
                }
            }
            JSONObject prof = payload.optJSONObject("profile");
            if (prof != null) {
                long humanLs = prof.optLong(partnerRole + "HumanLastSeen", 0L);
                long curLs = prefs.getLong("widget_partner_last_seen_ms", 0L);
                if (humanLs > curLs) {
                    ed.putLong("widget_partner_last_seen_ms", humanLs);
                    ed.putBoolean("widget_partner_online", (System.currentTimeMillis() - humanLs) < 35000L);
                }
                String pMood = prof.optString(partnerRole + "Mood", "").trim();
                JSONObject pSleep = prof.optJSONObject(partnerRole + "Sleep");
                boolean sleeping = pSleep != null && "sleep".equals(pSleep.optString("status", ""));
                ed.putBoolean("widget_partner_sleeping", sleeping);
                if (!pMood.isEmpty()) {
                    ed.putString("widget_partner_mood_raw", pMood);
                }
            }

            // STRICT PARTNER-ONLY SCAN: Find latest partner chat message OR partner notification (NEVER self!)
            // CRITICAL 1:1 MESSENGER PARITY LOCK: Never let a background snapshot overwrite a same-timestamp translation already verified by WebView Messenger!
            long bestPartnerTs = prefs.getLong("chatTs161", 0L);
            long webVerifiedTs = prefs.getLong("widget_web_verified_partner_ts", 0L);
            long webVerifiedMsgTs = prefs.getLong("widget_web_verified_msg_ts", 0L);
            String webVerifiedMid = prefs.getString("widget_web_verified_msg_id", "");
            String curSavedMsg = prefs.getString("widget_last_real_partner_msg", "");
            boolean hasWebVerifiedForCurTs = ((webVerifiedTs > 0L || !webVerifiedMid.isEmpty()) && curSavedMsg != null && !curSavedMsg.isEmpty() && !lineStillNeedsViewerTranslation(myRole, curSavedMsg));
            String bestPartnerLine = "";
            String bestPartnerTime = "";

            JSONObject chat = payload.optJSONObject("chat");
            JSONArray msgs = chat != null ? chat.optJSONArray("messages") : null;
            if (msgs != null) {
                for (int i = msgs.length() - 1; i >= 0; i--) {
                    JSONObject m = msgs.optJSONObject(i);
                    if (m == null) continue;
                    String sRaw = m.optString("sender", "");
                    boolean fromJc = "jingchan".equals(sRaw) || sRaw.contains("靖灿");
                    boolean fromPartner = isJc ? !fromJc : fromJc;
                    if (!fromPartner) continue;

                    long mTs = m.optLong("ts", 0L);
                    if(mTs<bestPartnerTs || m.optBoolean("deleted",false)||m.optBoolean("isDeleted",false))continue;
                    String tr = m.optString("translated", "").trim();
                    String orig = m.optString("original", "").trim();
                    String body;
                    if (!isJc) {
                        body = (!tr.isEmpty() && !tr.startsWith("⏳") && ChanwanPushService.hasHangul(tr)) ? tr
                                : (ChanwanPushService.hasHangul(orig) ? orig : ((!tr.isEmpty() && !tr.startsWith("⏳")) ? tr : orig));
                    } else {
                        body = (!tr.isEmpty() && !tr.startsWith("⏳") && !ChanwanPushService.hasHangul(tr)) ? tr
                                : (!ChanwanPushService.hasHangul(orig) && !orig.isEmpty() ? orig : ((!tr.isEmpty() && !tr.startsWith("⏳")) ? tr : orig));
                    }
                    String snapMid = m.optString("id", "").trim();
                    if (lineStillNeedsViewerTranslation(myRole, body)) {
                        body = sanitizeWidgetKoreanImperativeDrift(translateCoreForWidgetRole(myRole, body), isJc);
                    }
                    boolean isSameLockedMid = hasWebVerifiedForCurTs && ((!snapMid.isEmpty() && snapMid.equals(webVerifiedMid)) || (webVerifiedMsgTs > 0L && mTs < webVerifiedMsgTs));
                    boolean allowTakeSnapshotMsg = !isSameLockedMid && (mTs >= bestPartnerTs);
                    if (!body.isEmpty() && allowTakeSnapshotMsg) {
                        bestPartnerTs = mTs;
                        ed.putLong("chatTs161",mTs).putString("mid161",snapMid);
                        bestPartnerLine = "💬 " + pName + ": " + body;
                        bestPartnerTime = (mTs > 1000000000000L) ? formatViewerTimeShort(mTs, isJc) : m.optString("time", "").trim();
                    }
                }
            }

            JSONArray notifs = payload.optJSONArray("notifications");
            if (notifs != null && bestPartnerTs==0) {
                for (int i = 0; i < Math.min(notifs.length(), 15); i++) {
                    JSONObject n = notifs.optJSONObject(i);
                    if (n == null) continue;
                    String fRole = n.optString("fromRole", "").trim();
                    if (!partnerRole.equals(fRole)) continue;
                    long nTs = n.optLong("createdAt", 0L);
                    if (nTs > bestPartnerTs) {
                        String ico = n.optString("icon", "💜");
                        String bTxt = isJc ? n.optString("bodyZh", n.optString("bodyKo", "")).trim() : n.optString("bodyKo", n.optString("bodyZh", "")).trim();
                        if (!bTxt.isEmpty()) {
                            bestPartnerTs = nTs;
                            bestPartnerLine = ico + " " + pName + " · " + bTxt;
                            bestPartnerTime = (nTs > 1000000000000L) ? formatViewerTimeShort(nTs, isJc) : n.optString("time", "").trim();
                        }
                    }
                    break;
                }
            }

            if (!bestPartnerLine.isEmpty()) {
                ed.putLong("widget_partner_action_ts", bestPartnerTs);
                ed.putString("widget_last_msg", bestPartnerLine);
                ed.putString("widget_last_real_partner_msg", bestPartnerLine);
                if (!bestPartnerTime.isEmpty()) {
                    ed.putString("widget_updated_time", bestPartnerTime);
                    ed.putString("widget_last_real_partner_time", bestPartnerTime);
                }
            }
            ed.apply();
            updateAllWidgets(appCtx);
        } catch (Throwable ignored) {}
        });
    }

    public static void onBackgroundMessageArrived(Context context, final String title, final String body, final long whenMs, final String messageId, final boolean chat161) {
        if (context == null || body == null || body.isEmpty()) return;
        final Context appCtx = context.getApplicationContext();
        WIDGET_BG_EXEC.execute(() -> {
        try {
            SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String myRole = prefs.getString("role", "suwan");
            boolean isJc = "jingchan".equals(myRole);
            String pName = isJc ? "秀完" : "징찬";
            String cleanBody = body.trim();
            if (isSelfAuthoredLine(cleanBody, isJc) || isTestDiagLine226(cleanBody)) return;

            if(!chat161)return;

            String preview;
            if (cleanBody.startsWith("징찬") || cleanBody.startsWith("秀完") || cleanBody.startsWith("💬") || cleanBody.startsWith("💓")) {
                preview = cleanBody;
            } else {
                preview = "💬 " + pName + ": " + cleanBody;
            }

            long ts = whenMs > 0L ? whenMs : System.currentTimeMillis();
            long curActTs = prefs.getLong("chatTs161",0);
            String mid=messageId==null?"":messageId.trim();
            SharedPreferences.Editor change=prefs.edit();
            int nextUnread=merge161(prefs,change,null,mid,ts);
            change.apply();
            if(ts<=prefs.getLong("read161",0L) || ts<curActTs || (ts==curActTs && !mid.isEmpty() && mid.equals(prefs.getString("widget_web_verified_msg_id","")))){
                updateAllWidgets(appCtx);return;
            }
            String timeStr = formatViewerTimeShort(ts, isJc);

            String localizedPreview = sanitizeWidgetKoreanImperativeDrift(ensureWidgetLineInViewerLanguage(myRole, preview), isJc);
            long nowBgMs = System.currentTimeMillis();
            boolean isFreshLiveMsg186 = Math.abs(nowBgMs - ts) <= 45000L;
            long prevLs186 = prefs.getLong("widget_partner_last_seen_ms", 0L);
            SharedPreferences.Editor bgEd186 = prefs.edit().putString("mid161",mid).putLong("chatTs161",ts)
                    .putString("widget_last_msg", localizedPreview)
                    .putString("widget_last_real_partner_msg", localizedPreview)
                    .putString("widget_updated_time", timeStr)
                    .putString("widget_last_real_partner_time", timeStr)
                    .putLong("widget_partner_action_ts", ts)
                    .putLong("widget_partner_typing_ms", 0L)
                    .putInt("widget_unread_count", nextUnread);
            if (isFreshLiveMsg186 && ts >= prevLs186) {
                bgEd186.putBoolean("widget_partner_online", true)
                       .putBoolean("widget_partner_in_chat", true)
                       .putLong("widget_partner_last_seen_ms", ts);
            }
            bgEd186.apply();
            updateAllWidgets(appCtx);
        } catch (Throwable ignored) {}
        });
    }

    private static void handleWidgetHeartPoke(final Context appCtx, final PendingResult pr) {
        long now = System.currentTimeMillis();
        if ((now - sLastPokeTapMs) < 1800L) {
            if (pr != null) pr.finish();
            return;
        }
        sLastPokeTapMs = now;
        final SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        final String myRole = prefs.getString("role", "suwan");
        final boolean isJc = "jingchan".equals(myRole);

        if (MainActivity.triggerWebViewHeartPokeFromWidget()) {
            int nextCnt = Math.max(1, prefs.getInt("widget_heart_count", 0) + 1);
            prefs.edit().putInt("widget_heart_count", nextCnt).apply();
            updateAllWidgets(appCtx);
            if (pr != null) { try { pr.finish(); } catch (Throwable ignored) {} }
            return;
        }

        final int newHearts = Math.max(1, prefs.getInt("widget_heart_count", 0) + 1);
        final int pendingDelta = prefs.getInt("pending_widget_heart_delta", 0) + 1;
        prefs.edit()
                .putInt("widget_heart_count", newHearts)
                .putInt("pending_widget_heart_delta", pendingDelta)
                .apply();
        updateAllWidgets(appCtx);

        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                Toast.makeText(
                        appCtx,
                        isJc ? ("💓 已发送第 " + newHearts + " 次想你心动！") : ("💓 징찬이에게 " + newHearts + "번째 하트콕을 보냈어요!"),
                        Toast.LENGTH_SHORT
                ).show();
            } catch (Throwable ignored) {}
        });

        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                String room = prefs.getString("room", DEFAULT_ROOM);
                if (room == null || room.trim().isEmpty()) room = DEFAULT_ROOM;
                long tsNow = System.currentTimeMillis();
                String evId = "heartbeat_tap_" + tsNow;
                String hbName = isJc ? "靖灿(灿)" : "수완(完)";

                JSONObject sig = new JSONObject();
                sig.put("v", "pro2_signal");
                sig.put("kind", "partner_event_push");
                sig.put("evId", evId);
                sig.put("ts", tsNow);
                sig.put("myRole", myRole);
                sig.put("icon", "💓");
                sig.put("tab", "home");
                sig.put("titleKo", "💓 " + hbName + "님이 하트콕을 보냈어요");
                sig.put("titleZh", "💓 " + hbName + "发来想你的心跳！");
                sig.put("bodyKo", "지금 보고 싶어요 💜 (하트콕 " + newHearts + ")");
                sig.put("bodyZh", "现在好想你 💜 (心动 " + newHearts + ")");

                JSONObject row = new JSONObject();
                row.put("room_id", room);
                row.put("kind", "signal");
                row.put("payload", sig);

                c = (HttpURLConnection) new URL(SUPABASE_URL + "/rest/v1/couple_sync_events").openConnection();
                c.setRequestMethod("POST");
                c.setDoOutput(true);
                c.setConnectTimeout(5500);
                c.setReadTimeout(5500);
                c.setRequestProperty("apikey", SUPABASE_KEY);
                c.setRequestProperty("Authorization", "Bearer " + SUPABASE_KEY);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                c.setRequestProperty("Prefer", "return=minimal");
                byte[] bytes = row.toString().getBytes("UTF-8");
                OutputStream os = c.getOutputStream();
                os.write(bytes);
                os.flush();
                os.close();
                c.getResponseCode();
                ChanwanPushService.wakeBackgroundPollNow();
            } catch (Throwable ignored) {
            } finally {
                if (c != null) { try { c.disconnect(); } catch (Exception ignored) {} }
                if (pr != null) { try { pr.finish(); } catch (Throwable ignored) {} }
            }
        }, "ChanwanWidgetHeartPoke").start();
    }

    public static void triggerSilentAutoRefresh(final Context appCtx, final PendingResult pr) {
        final SharedPreferences prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        final String myRole = prefs.getString("role", "suwan");
        ChanwanPushService.wakeBackgroundPollNow();
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String room = prefs.getString("room", DEFAULT_ROOM);
                if (room == null || room.trim().isEmpty()) room = DEFAULT_ROOM;
                String qUrl = SUPABASE_URL + "/rest/v1/couple_sync_state?room_id=eq."
                        + URLEncoder.encode(room, "UTF-8") + "&select=payload";
                conn = (HttpURLConnection) new URL(qUrl).openConnection();
                conn.setConnectTimeout(4500);
                conn.setReadTimeout(5500);
                conn.setRequestProperty("apikey", SUPABASE_KEY);
                conn.setRequestProperty("Authorization", "Bearer " + SUPABASE_KEY);
                conn.setRequestProperty("Accept", "application/json");
                if (conn.getResponseCode() == 200) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String ln;
                    while ((ln = br.readLine()) != null) sb.append(ln);
                    br.close();
                    JSONArray arr = new JSONArray(sb.toString());
                    if (arr.length() > 0) {
                        JSONObject payload = arr.getJSONObject(0).optJSONObject("payload");
                        if (payload != null && !payload.optBoolean("__cw_e2ee", false) && payload.optInt("__e2ee", 0) != 1) {
                            onBackgroundStateSnapshot(appCtx, myRole, payload);
                        }
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) { try { conn.disconnect(); } catch (Exception ignored) {} }
                updateAllWidgets(appCtx);
                if (pr != null) { try { pr.finish(); } catch (Throwable ignored) {} }
            }
        }, "ChanwanAutoWidgetSync").start();
    }

    private static boolean isIsoDateYmd(String s) {
        if (s == null || s.length() != 10) return false;
        if (s.charAt(4) != '-' || s.charAt(7) != '-') return false;
        for (int i = 0; i < 10; i++) {
            if (i == 4 || i == 7) continue;
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static String stripLeadingSymbols(String s) {
        if (s == null) return "";
        int n = s.length();
        int i = 0;
        while (i < n) {
            char c = s.charAt(i);
            if (Character.isLetterOrDigit(c) || (c >= 0xAC00 && c <= 0xD7A3) || (c >= 0x4E00 && c <= 0x9FFF)) {
                break;
            }
            i++;
        }
        return s.substring(i).trim();
    }

    private static String computeLoveDDayOnly(SharedPreferences prefs) {
        String startStr = prefs.getString("widget_start_date", "");
        String fallbackDday = prefs.getString("widget_dday_text", "D+1");
        String ddayPart = fallbackDday != null && !fallbackDday.isEmpty() ? fallbackDday : "D+1";
        try {
            if (isIsoDateYmd(startStr)) {
                SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                df.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
                Date sDate = df.parse(startStr);
                Date tDate = df.parse(df.format(new Date()));
                if (sDate != null && tDate != null) {
                    long days = Math.max(1L, ((tDate.getTime() - sDate.getTime()) / 86400000L) + 1L);
                    ddayPart = "D+" + days;
                }
            }
        } catch (Throwable ignored) {}
        return ddayPart;
    }

    private static String computeMeetupBadgeOrEmpty(SharedPreferences prefs, boolean isJc) {
        return "";
    }

    private static final class PresenceRenderInfo {
        final int stateKind;
        final String text;

        PresenceRenderInfo(int stateKind, String text) {
            this.stateKind = stateKind;
            this.text = text;
        }
    }

    private static PresenceRenderInfo computeLivePartnerPresence(SharedPreferences prefs, boolean isJc) {
        String pName = isJc ? "秀完" : "징찬";
        boolean sleeping = prefs.getBoolean("widget_partner_sleeping", false);
        long lastSeenMs = prefs.getLong("widget_partner_last_seen_ms", 0L);
        boolean markedOnline = prefs.getBoolean("widget_partner_online", false);
        boolean inChat = prefs.getBoolean("widget_partner_in_chat", false);
        long now = System.currentTimeMillis();

        boolean freshOnline = markedOnline && lastSeenMs > 0L && (now - lastSeenMs) < 90000L;
        if (freshOnline) {
            if (inChat && (now - lastSeenMs) < 45000L) {
                return new PresenceRenderInfo(1, isJc ? (pName + "聊天中") : (pName + " 대화중"));
            }
            return new PresenceRenderInfo(1, isJc ? (pName + "在线") : (pName + " 온라인"));
        }
        if (sleeping) {
            return new PresenceRenderInfo(2, isJc ? (pName + "睡眠中") : (pName + " 수면중"));
        }
        if (lastSeenMs > 0L) {
            long mins = Math.max(0L, (now - lastSeenMs) / 60000L);
            if (mins < 1L) return new PresenceRenderInfo(0, isJc ? "刚刚在线" : "방금 전");
            if (mins < 60L) return new PresenceRenderInfo(0, isJc ? (mins + "分钟前") : (mins + "분 전"));
            long hrs = mins / 60L;
            if (hrs < 24L) return new PresenceRenderInfo(0, isJc ? (hrs + "小时前") : (hrs + "시간 전"));
        }
        String savedLbl = stripLeadingSymbols(prefs.getString("widget_partner_presence_lbl", ""));
        if (!savedLbl.isEmpty()) {
            return new PresenceRenderInfo(markedOnline ? 1 : 0, savedLbl);
        }
        return new PresenceRenderInfo(0, isJc ? "离线" : "오프라인");
    }

    private static String extractShortWidgetCityLabel(String rawName, boolean viewerIsJc, String tz) {
        if (rawName == null) return "";
        String s = rawName.trim();
        if (s.isEmpty()) return "";
        if (s.contains("칭다오") || s.contains("青岛") || s.toLowerCase(Locale.US).contains("qingdao")) return viewerIsJc ? "青岛" : "칭다오";
        if (s.contains("용인") || s.contains("龙仁") || s.toLowerCase(Locale.US).contains("yongin")) return viewerIsJc ? "龙仁" : "용인";
        if (s.contains("인천") || s.contains("仁川") || s.toLowerCase(Locale.US).contains("incheon")) return viewerIsJc ? "仁川" : "인천";
        if (s.contains("서울") || s.contains("首尔") || s.toLowerCase(Locale.US).contains("seoul")) return viewerIsJc ? "首尔" : "서울";
        if (s.contains("수원") || s.contains("水原") || s.toLowerCase(Locale.US).contains("suwon")) return viewerIsJc ? "水原" : "수원";
        if (s.contains("성남") || s.contains("판교") || s.toLowerCase(Locale.US).contains("seongnam")) return viewerIsJc ? "城南" : "성남";
        if (s.contains("화성") || s.contains("동탄") || s.toLowerCase(Locale.US).contains("hwaseong")) return viewerIsJc ? "华城" : "화성";
        if (s.contains("부산") || s.contains("釜山") || s.toLowerCase(Locale.US).contains("busan")) return viewerIsJc ? "釜山" : "부산";
        if (s.contains("제주") || s.contains("济州") || s.toLowerCase(Locale.US).contains("jeju")) return viewerIsJc ? "济州" : "제주";
        if (s.contains("상하이") || s.contains("上海") || s.toLowerCase(Locale.US).contains("shanghai")) return viewerIsJc ? "上海" : "상하이";
        if (s.contains("베이징") || s.contains("北京") || s.toLowerCase(Locale.US).contains("beijing")) return viewerIsJc ? "北京" : "베이징";
        String[] parts = s.split("·");
        String left = parts[0].trim();
        if (viewerIsJc && parts.length > 1) {
            String right = parts[1].trim();
            for (int i = 0; i < right.length(); i++) {
                char c = right.charAt(i);
                if (c >= 0x4E00 && c <= 0x9FFF) return right;
            }
        }
        return left;
    }

    private static String computeSubMetaLine(SharedPreferences prefs, boolean isJc) {
        String defTz = isJc ? "Asia/Seoul" : "Asia/Shanghai";
        String defCity = isJc ? "首尔" : "칭다오";
        String pTz = prefs.getString("widget_partner_tz", defTz);
        if (pTz == null || pTz.trim().isEmpty()) pTz = defTz;
        String pCity = prefs.getString("widget_partner_city", defCity);
        if (pCity == null || pCity.trim().isEmpty()) pCity = defCity;
        SimpleDateFormat qdFmt = new SimpleDateFormat("HH:mm", Locale.US);
        qdFmt.setTimeZone(TimeZone.getTimeZone(pTz.trim()));
        String partnerClock = pCity.trim() + " " + qdFmt.format(new Date());
        String rawMood = stripLeadingSymbols(prefs.getString("widget_partner_mood_raw", ""));
        if (!rawMood.isEmpty()) {
            String cleanMood = rawMood.split("·")[0].trim();
            return cleanMood + " · " + partnerClock;
        }
        String savedLine = stripLeadingSymbols(prefs.getString("widget_partner_status", ""));
        if (!savedLine.isEmpty()) {
            return savedLine;
        }
        return partnerClock;
    }

    private static PendingIntent buildTabPendingIntent(Context context, String targetTab, String targetSub, int reqCode) {
        Intent open = new Intent(context, MainActivity.class);
        open.putExtra("from_notif", true);
        open.putExtra("notif_tab", targetTab);
        if (targetSub != null && !targetSub.isEmpty()) {
            open.putExtra("notif_sub", targetSub);
        }
        open.putExtra("notif_when", System.currentTimeMillis());
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getActivity(context, reqCode, open, flags);
    }

    private static PendingIntent buildBroadcastActionIntent(Context context, String action, int reqCode) {
        Intent b = new Intent(context, ChanwanCoupleWidgetProvider.class);
        b.setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getBroadcast(context, reqCode, b, flags);
    }

    private static void updateSingleWidget(Context context, AppWidgetManager mgr, int appWidgetId) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String myRole = prefs.getString("role", "suwan");
            boolean isJc = "jingchan".equals(myRole);
            String themeId = prefs.getString("widget_theme_id", "velvet-dusk");
            String iconMode = prefs.getString("widget_icon_mode", "pastel");
            String fontId = prefs.getString("widget_font_id", "sans");

            WidgetSkin skin = resolveWidgetSkin(themeId);
            int heartIconRes = 1;
            int moodIconRes = 2;

            String coupleTitle = prefs.getString("widget_couple_title", "수완 ♥ 靖灿");
            String loveDDay = computeLoveDDayOnly(prefs);
            String meetupBadge = computeMeetupBadgeOrEmpty(prefs, isJc);
            PresenceRenderInfo pres = computeLivePartnerPresence(prefs, isJc);
            String subMetaLine = computeSubMetaLine(prefs, isJc);

            // STRICT PARTNER-ONLY LINE: Immediately purge any legacy self-authored line (e.g. "수완: ...")!
            long typingMs = prefs.getLong("widget_partner_typing_ms", 0L);
            String savedAction = prefs.getString("widget_last_msg", "");
            if (isTestDiagLine226(prefs.getString("widget_last_real_partner_msg", ""))) {
                prefs.edit().remove("widget_last_real_partner_msg").remove("widget_last_real_partner_time").apply();
            }
            if (isSelfAuthoredLine(savedAction, isJc) || isTestDiagLine226(savedAction)) {
                savedAction = "";
                prefs.edit().putString("widget_last_msg", "").apply();
            } else if (savedAction != null && !savedAction.isEmpty()) {
                String healedAction = ensureWidgetLineInViewerLanguage(myRole, savedAction, false);
                if (!healedAction.equals(savedAction)) {
                    savedAction = healedAction;
                    prefs.edit().putString("widget_last_msg", savedAction).apply();
                }
                if (lineStillNeedsViewerTranslation(myRole, savedAction)) {
                    triggerAsyncWidgetHealTranslation(context, myRole, savedAction);
                }
            }
            long nowRenderMs = System.currentTimeMillis();
            long transientTs = prefs.getLong("widget_transient_just_now_ts", 0L);
            boolean transientExpired = (pres.stateKind != 1)
                    || (transientTs > 0L && (nowRenderMs - transientTs) > 20000L)
                    || (transientTs == 0L && pres.stateKind != 1);
            if (savedAction != null && isTransientJustNowActionLine(savedAction) && transientExpired) {
                String realSavedMsg = prefs.getString("widget_last_real_partner_msg", "");
                String realSavedTime = prefs.getString("widget_last_real_partner_time", "");
                if (realSavedMsg != null && !realSavedMsg.isEmpty() && !isSelfAuthoredLine(realSavedMsg, isJc) && !isTransientJustNowActionLine(realSavedMsg)) {
                    savedAction = ensureWidgetLineInViewerLanguage(myRole, realSavedMsg, false);
                    if (lineStillNeedsViewerTranslation(myRole, savedAction)) {
                        triggerAsyncWidgetHealTranslation(context, myRole, savedAction);
                    }
                } else {
                    savedAction = "";
                }
                SharedPreferences.Editor healEd = prefs.edit().putString("widget_last_msg", savedAction);
                if (!realSavedTime.isEmpty()) {
                    healEd.putString("widget_updated_time", realSavedTime);
                } else {
                    String curUt = prefs.getString("widget_updated_time", "");
                    if ("방금".equals(curUt) || "刚刚".equals(curUt)) {
                        healEd.putString("widget_updated_time", "");
                    }
                }
                healEd.apply();
            }

            String partnerActionLine;
            if (pres.stateKind == 1 && typingMs > 0L && (nowRenderMs - typingMs) < 10000L) {
                partnerActionLine = isJc ? "✍️ 秀完正在输入消息..." : "✍️ 징찬이가 지금 메시지를 입력 중이에요...";
            } else if (savedAction != null && !savedAction.trim().isEmpty()) {
                partnerActionLine = savedAction.trim();
            } else {
                partnerActionLine = computeFallbackPartnerBehaviorLine(prefs, pres, isJc);
            }

            String updatedTime = prefs.getString("widget_updated_time", "");
            if (pres.stateKind != 1 && ("방금".equals(updatedTime) || "刚刚".equals(updatedTime))) {
                String fallbackRealTime = prefs.getString("widget_last_real_partner_time", "");
                updatedTime = (fallbackRealTime != null && !"방금".equals(fallbackRealTime) && !"刚刚".equals(fallbackRealTime))
                        ? fallbackRealTime
                        : "";
            }
            int unreadCnt = prefs.getInt("widget_unread_count", 0);
            if(unreadCnt>0 && !prefs.getString("widget_last_real_partner_msg","").isEmpty()){
                partnerActionLine=prefs.getString("widget_last_real_partner_msg","");
                updatedTime=prefs.getString("widget_last_real_partner_time",updatedTime);
            }
            int heartCnt = prefs.getInt("widget_heart_count", 0);
            String pokeLbl = isJc
                    ? (heartCnt > 0 ? ("心动 " + heartCnt) : "戳爱心")
                    : (heartCnt > 0 ? ("하트콕 " + heartCnt) : "하트콕");

            float wDp = 358f;
            float hDp = 94f;
            try {
                Bundle opts = mgr.getAppWidgetOptions(appWidgetId);
                if (opts != null) {
                    int minW = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
                    int maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
                    if (maxH <= 0) maxH = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
                    if (minW > 120) wDp = (float) minW;
                    if (maxH > 55) hDp = (float) maxH;
                }
            } catch (Throwable ignored) {}

            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_chanwan_couple);
            Bitmap cardBmp = null;
            try {
                cardBmp = renderFullCoutureWidgetBitmap(
                        context, prefs, skin, fontId, heartIconRes, moodIconRes,
                        coupleTitle, loveDDay, meetupBadge, pres, subMetaLine,
                        partnerActionLine, updatedTime, unreadCnt, pokeLbl, isJc, wDp, hDp
                );
            } catch (Throwable ignoredBmp) {}
            if (cardBmp != null) {
                views.setInt(R.id.widgetRootCard, "setBackgroundResource", android.R.color.transparent);
                views.setImageViewBitmap(R.id.widgetCanvasSurface, cardBmp);
            } else {
                views.setInt(R.id.widgetRootCard, "setBackgroundResource", skin.cardRes);
            }

            int slot = appWidgetId % 100;
            PendingIntent homePi = buildTabPendingIntent(context, "home", "", 9100 + slot);
            PendingIntent talkPi = buildTabPendingIntent(context, "translator", "messenger", 9300 + slot);
            PendingIntent heartPi = buildBroadcastActionIntent(context, ACTION_HEART_POKE, 9700 + slot);

            views.setOnClickPendingIntent(R.id.widgetHeaderBox, homePi);
            views.setOnClickPendingIntent(R.id.widgetMessageBox, talkPi);
            views.setOnClickPendingIntent(R.id.widgetHeartPokeBtn, heartPi);

            mgr.updateAppWidget(appWidgetId, views);
        } catch (Throwable ignored) {}
    }
}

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
import android.graphics.Shader;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class ChanwanCoupleWidgetProvider extends AppWidgetProvider {

    private static final String PREFS_NAME = "cw_prefs";
    public static final String ACTION_HEART_POKE = "com.chanwan.shiguang.ACTION_WIDGET_HEART_POKE";
    public static final String ACTION_REFRESH = "com.chanwan.shiguang.ACTION_WIDGET_REFRESH";
    private static final String DEFAULT_ROOM = "chanwan-suwan-jingchan-live2026";
    private static final String SUPABASE_URL = "https://zdqkyftqogfgbfcxdmfh.supabase.co";
    private static final String SUPABASE_KEY = "sb_publishable_iwXcMp6Fee8bJofcYC19bg_AvOMJewt";
    private static volatile long sLastPokeTapMs = 0L;

    private static final class WidgetSkin {
        final boolean isDark;
        final int cardRes;
        final int heroRes;
        final int subPillRes;
        final int msgRes;
        final int pillRes;
        final int btnRes;
        final int titleColor;
        final int subColor;
        final int msgColor;
        final int timeColor;
        final int btnTextColor;
        final int cutoutRingColor;
        final int accentColor;

        WidgetSkin(boolean isDark, int cardRes, int heroRes, int subPillRes, int msgRes, int pillRes, int btnRes,
                   String titleHex, String subHex, String msgHex, String timeHex, String btnTxtHex, String cutoutHex, String accentHex) {
            this.isDark = isDark;
            this.cardRes = cardRes;
            this.heroRes = heroRes;
            this.subPillRes = subPillRes;
            this.msgRes = msgRes;
            this.pillRes = pillRes;
            this.btnRes = btnRes;
            this.titleColor = Color.parseColor(titleHex);
            this.subColor = Color.parseColor(subHex);
            this.msgColor = Color.parseColor(msgHex);
            this.timeColor = Color.parseColor(timeHex);
            this.btnTextColor = Color.parseColor(btnTxtHex);
            this.cutoutRingColor = Color.parseColor(cutoutHex);
            this.accentColor = Color.parseColor(accentHex);
        }
    }

    private static final class WidgetIconPack {
        final int heartRes;
        final int chatRes;
        final int albumRes;
        final int sparkleRes;

        WidgetIconPack(int heartRes, int chatRes, int albumRes, int sparkleRes) {
            this.heartRes = heartRes;
            this.chatRes = chatRes;
            this.albumRes = albumRes;
            this.sparkleRes = sparkleRes;
        }
    }

    private static WidgetIconPack resolveWidgetIconPack(String iconMode) {
        String m = iconMode != null ? iconMode.trim() : "";
        if ("watercolor".equals(m)) {
            return new WidgetIconPack(R.drawable.ico_w_watercolor_heart, R.drawable.ico_w_watercolor_chat,
                    R.drawable.ico_w_watercolor_album, R.drawable.ico_w_watercolor_sparkle);
        }
        if ("sakura".equals(m)) {
            return new WidgetIconPack(R.drawable.ico_w_sakura_heart, R.drawable.ico_w_sakura_chat,
                    R.drawable.ico_w_sakura_album, R.drawable.ico_w_sakura_sparkle);
        }
        if ("soda".equals(m)) {
            return new WidgetIconPack(R.drawable.ico_w_soda_heart, R.drawable.ico_w_soda_chat,
                    R.drawable.ico_w_soda_album, R.drawable.ico_w_soda_sparkle);
        }
        if ("latte".equals(m)) {
            return new WidgetIconPack(R.drawable.ico_w_latte_heart, R.drawable.ico_w_latte_chat,
                    R.drawable.ico_w_latte_album, R.drawable.ico_w_latte_sparkle);
        }
        if ("moonlit".equals(m)) {
            return new WidgetIconPack(R.drawable.ico_w_moonlit_heart, R.drawable.ico_w_moonlit_chat,
                    R.drawable.ico_w_moonlit_album, R.drawable.ico_w_moonlit_sparkle);
        }
        if ("jelly".equals(m)) {
            return new WidgetIconPack(R.drawable.ico_w_jelly_heart, R.drawable.ico_w_jelly_chat,
                    R.drawable.ico_w_jelly_album, R.drawable.ico_w_jelly_sparkle);
        }
        if ("crystal".equals(m) || "line".equals(m)) {
            return new WidgetIconPack(R.drawable.ico_w_crystal_heart, R.drawable.ico_w_crystal_chat,
                    R.drawable.ico_w_crystal_album, R.drawable.ico_w_crystal_sparkle);
        }
        return new WidgetIconPack(R.drawable.ico_w_pastel_heart, R.drawable.ico_w_pastel_chat,
                R.drawable.ico_w_pastel_album, R.drawable.ico_w_pastel_sparkle);
    }

    private static WidgetSkin resolveWidgetSkin(String themeId) {
        String t = themeId != null ? themeId.trim() : "";
        if ("pastel-royal".equals(t)) {
            return new WidgetSkin(false, R.drawable.bg_cw_wcard_pastel_royal, R.drawable.bg_cw_whero_pastel_royal, R.drawable.bg_cw_wsubpill_pastel_royal,
                    R.drawable.bg_cw_wmsg_pastel_royal, R.drawable.bg_cw_wpill_pastel_royal, R.drawable.bg_cw_wbtn_pastel_royal,
                    "#24143C", "#6B4E90", "#2A1846", "#7C5BA6", "#5B21B6", "#F4ECFD", "#7C3AED");
        }
        if ("violet-bloom".equals(t)) {
            return new WidgetSkin(false, R.drawable.bg_cw_wcard_violet_bloom, R.drawable.bg_cw_whero_violet_bloom, R.drawable.bg_cw_wsubpill_violet_bloom,
                    R.drawable.bg_cw_wmsg_violet_bloom, R.drawable.bg_cw_wpill_violet_bloom, R.drawable.bg_cw_wbtn_violet_bloom,
                    "#2E1238", "#7A3E8A", "#341440", "#8B479E", "#7E22CE", "#F7E8FC", "#9333EA");
        }
        if ("coral-pink".equals(t)) {
            return new WidgetSkin(false, R.drawable.bg_cw_wcard_coral_pink, R.drawable.bg_cw_whero_coral_pink, R.drawable.bg_cw_wsubpill_coral_pink,
                    R.drawable.bg_cw_wmsg_coral_pink, R.drawable.bg_cw_wpill_coral_pink, R.drawable.bg_cw_wbtn_coral_pink,
                    "#3B1520", "#88394E", "#3F1622", "#9F425B", "#BE123C", "#FFECE9", "#E11D48");
        }
        if ("pastel-blue".equals(t)) {
            return new WidgetSkin(false, R.drawable.bg_cw_wcard_pastel_blue, R.drawable.bg_cw_whero_pastel_blue, R.drawable.bg_cw_wsubpill_pastel_blue,
                    R.drawable.bg_cw_wmsg_pastel_blue, R.drawable.bg_cw_wpill_pastel_blue, R.drawable.bg_cw_wbtn_pastel_blue,
                    "#0F2544", "#3B6291", "#122B4F", "#4773A8", "#1D4ED8", "#E7F2FF", "#2563EB");
        }
        if ("pastel-lavender".equals(t)) {
            return new WidgetSkin(false, R.drawable.bg_cw_wcard_pastel_lavender, R.drawable.bg_cw_whero_pastel_lavender, R.drawable.bg_cw_wsubpill_pastel_lavender,
                    R.drawable.bg_cw_wmsg_pastel_lavender, R.drawable.bg_cw_wpill_pastel_lavender, R.drawable.bg_cw_wbtn_pastel_lavender,
                    "#1E1642", "#584890", "#22194A", "#6857A6", "#5B21B6", "#EFEAFF", "#6D28D9");
        }
        if ("midnight-navy".equals(t)) {
            return new WidgetSkin(true, R.drawable.bg_cw_wcard_midnight_navy, R.drawable.bg_cw_whero_midnight_navy, R.drawable.bg_cw_wsubpill_midnight_navy,
                    R.drawable.bg_cw_wmsg_midnight_navy, R.drawable.bg_cw_wpill_midnight_navy, R.drawable.bg_cw_wbtn_midnight_navy,
                    "#F8FAFC", "#BAE6FD", "#F1F5F9", "#7DD3FC", "#E0F2FE", "#0E1B33", "#0284C7");
        }
        if ("rose-noir".equals(t)) {
            return new WidgetSkin(true, R.drawable.bg_cw_wcard_rose_noir, R.drawable.bg_cw_whero_rose_noir, R.drawable.bg_cw_wsubpill_rose_noir,
                    R.drawable.bg_cw_wmsg_rose_noir, R.drawable.bg_cw_wpill_rose_noir, R.drawable.bg_cw_wbtn_rose_noir,
                    "#FFF1F2", "#FBCFE8", "#FFF1F2", "#F9A8D4", "#FCE7F3", "#24101E", "#DB2777");
        }
        if ("midnight-black".equals(t)) {
            return new WidgetSkin(true, R.drawable.bg_cw_wcard_midnight_black, R.drawable.bg_cw_whero_midnight_black, R.drawable.bg_cw_wsubpill_midnight_black,
                    R.drawable.bg_cw_wmsg_midnight_black, R.drawable.bg_cw_wpill_midnight_black, R.drawable.bg_cw_wbtn_midnight_black,
                    "#FAFAFA", "#D4D4D8", "#F4F4F5", "#A1A1AA", "#E4E4E7", "#141419", "#6366F1");
        }
        return new WidgetSkin(true, R.drawable.bg_cw_wcard_velvet_dusk, R.drawable.bg_cw_whero_velvet_dusk, R.drawable.bg_cw_wsubpill_velvet_dusk,
                R.drawable.bg_cw_wmsg_velvet_dusk, R.drawable.bg_cw_wpill_velvet_dusk, R.drawable.bg_cw_wbtn_velvet_dusk,
                "#FFFFFF", "#E2CEFF", "#F8FAFC", "#C4B5FD", "#EDE9FE", "#22163D", "#7C3AED");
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
                                               Bitmap srcBmp, String fallbackChar, int gradC1, int gradC2,
                                               int borderColor, float borderWidth) {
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
            Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
            tp.setColor(Color.WHITE);
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setFakeBoldText(true);
            tp.setTextSize(radius * 0.92f);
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
        int w = 138;
        int h = 84;
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);

        Bitmap swBmp = decodeTinyAvatarB64(prefs.getString("widget_suwan_avatar_b64", ""));
        Bitmap jcBmp = decodeTinyAvatarB64(prefs.getString("widget_jingchan_avatar_b64", ""));

        // Left circle: Suwan
        drawSingleAvatarCircle(cv, 40f, 42f, 34f, swBmp, "完",
                skin.accentColor, Color.parseColor("#8B5CF6"), skin.cutoutRingColor, 4.5f);

        // Overlapping right circle: Jingchan + Live Presence Ring!
        Paint cutPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cutPaint.setColor(skin.cutoutRingColor);
        cv.drawCircle(92f, 42f, 38.5f, cutPaint);

        int ringColor = (presStateKind == 1)
                ? Color.parseColor("#10B981")
                : (presStateKind == 2 ? Color.parseColor("#A78BFA") : (skin.isDark ? Color.parseColor("#64748B") : Color.parseColor("#CBD5E1")));
        drawSingleAvatarCircle(cv, 92f, 42f, 34f, jcBmp, "灿",
                Color.parseColor("#EC4899"), skin.accentColor, ringColor, 4.2f);

        // Live corner indicator dot on Jingchan's portrait
        Paint dotBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotBg.setColor(skin.cutoutRingColor);
        cv.drawCircle(118f, 67f, 9.5f, dotBg);
        Paint dotFg = new Paint(Paint.ANTI_ALIAS_FLAG);
        dotFg.setColor(ringColor);
        cv.drawCircle(118f, 67f, 6.5f, dotFg);

        if (swBmp != null) swBmp.recycle();
        if (jcBmp != null) jcBmp.recycle();
        return out;
    }

    @Override
    public void onReceive(final Context context, final Intent intent) {
        super.onReceive(context, intent);
        if (context == null || intent == null) return;
        final String action = intent.getAction();
        if (ACTION_HEART_POKE.equals(action)) {
            handleWidgetHeartPoke(context.getApplicationContext(), goAsync());
        } else if (ACTION_REFRESH.equals(action)) {
            triggerSilentAutoRefresh(context.getApplicationContext(), goAsync());
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        if (context == null || appWidgetManager == null || appWidgetIds == null) return;
        for (int appWidgetId : appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId);
        }
    }

    public static void updateAllWidgets(Context context) {
        if (context == null) return;
        try {
            Context appCtx = context.getApplicationContext();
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

    public static void clearUnreadCountOnAppOpen(Context context) {
        if (context == null) return;
        try {
            SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            if (prefs.getInt("widget_unread_count", 0) != 0) {
                prefs.edit().putInt("widget_unread_count", 0).apply();
                updateAllWidgets(context);
            }
        } catch (Throwable ignored) {}
    }

    public static void saveAndSyncFromWebJson(Context context, String rawJson) {
        if (context == null || rawJson == null || rawJson.isEmpty()) return;
        try {
            JSONObject obj = new JSONObject(rawJson);
            SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            SharedPreferences.Editor ed = prefs.edit();
            if (obj.has("coupleTitle")) ed.putString("widget_couple_title", obj.optString("coupleTitle", "수완 ♥ 靖灿"));
            if (obj.has("startDate")) ed.putString("widget_start_date", obj.optString("startDate", ""));
            if (obj.has("ddayText")) ed.putString("widget_dday_text", obj.optString("ddayText", ""));
            if (obj.has("meetupDate")) ed.putString("widget_meetup_date", obj.optString("meetupDate", ""));
            if (obj.has("meetupTag")) ed.putString("widget_meetup_tag", obj.optString("meetupTag", ""));
            if (obj.has("partnerStatus")) ed.putString("widget_partner_status", obj.optString("partnerStatus", ""));
            if (obj.has("lastMsg")) ed.putString("widget_last_msg", obj.optString("lastMsg", ""));
            if (obj.has("updatedTime")) ed.putString("widget_updated_time", obj.optString("updatedTime", ""));
            if (obj.has("themeId")) ed.putString("widget_theme_id", obj.optString("themeId", "velvet-dusk"));
            if (obj.has("iconMode")) ed.putString("widget_icon_mode", obj.optString("iconMode", "pastel"));
            if (obj.has("partnerOnline")) ed.putBoolean("widget_partner_online", obj.optBoolean("partnerOnline", false));
            if (obj.has("partnerInChat")) ed.putBoolean("widget_partner_in_chat", obj.optBoolean("partnerInChat", false));
            if (obj.has("partnerSleeping")) ed.putBoolean("widget_partner_sleeping", obj.optBoolean("partnerSleeping", false));
            if (obj.has("partnerLastSeenMs")) {
                long ls = obj.optLong("partnerLastSeenMs", 0L);
                if (ls > 0L) ed.putLong("widget_partner_last_seen_ms", ls);
            }
            if (obj.has("partnerPresenceLabel")) ed.putString("widget_partner_presence_lbl", obj.optString("partnerPresenceLabel", ""));
            if (obj.has("heartCount")) ed.putInt("widget_heart_count", Math.max(0, obj.optInt("heartCount", 0)));
            if (obj.has("unreadCount")) ed.putInt("widget_unread_count", Math.max(0, obj.optInt("unreadCount", 0)));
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
            updateAllWidgets(context);
        } catch (Throwable ignored) {}
    }

    public static void onBackgroundSignalFromPartner(Context context, JSONObject ep) {
        if (context == null || ep == null) return;
        try {
            SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String kind = ep.optString("kind", "");
            long nowMs = System.currentTimeMillis();
            SharedPreferences.Editor ed = prefs.edit();
            if ("presence".equals(kind)) {
                boolean isOn = ep.optBoolean("online", true);
                boolean inChat = isOn && ep.optBoolean("inChatNow", false);
                ed.putBoolean("widget_partner_online", isOn);
                ed.putBoolean("widget_partner_in_chat", inChat);
                ed.putLong("widget_partner_last_seen_ms", nowMs);
            } else if ("typing".equals(kind) || "read".equals(kind) || "chat_msg_fast".equals(kind) || "partner_event_push".equals(kind)) {
                ed.putBoolean("widget_partner_online", true);
                if ("typing".equals(kind) || "chat_msg_fast".equals(kind)) {
                    ed.putBoolean("widget_partner_in_chat", true);
                }
                ed.putLong("widget_partner_last_seen_ms", nowMs);
            } else {
                return;
            }
            ed.apply();
            updateAllWidgets(context);
        } catch (Throwable ignored) {}
    }

    public static void onBackgroundStateSnapshot(Context context, String myRole, JSONObject payload) {
        if (context == null || payload == null) return;
        try {
            SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            SharedPreferences.Editor ed = prefs.edit();
            String partnerRole = "jingchan".equals(myRole) ? "suwan" : "jingchan";

            String sDate = payload.optString("startDate", "");
            if (!sDate.isEmpty()) ed.putString("widget_start_date", sDate);
            int hCnt = payload.optInt("heartCount", -1);
            if (hCnt >= 0) ed.putInt("widget_heart_count", hCnt);

            JSONObject nm = payload.optJSONObject("nextMeetup");
            if (nm != null) {
                ed.putString("widget_meetup_date", nm.optString("date", ""));
                ed.putString("widget_meetup_tag", nm.optString("place", ""));
            }

            JSONObject prof = payload.optJSONObject("profile");
            if (prof != null) {
                long pLs = prof.optLong(partnerRole + "LastSeen", 0L);
                long curLs = prefs.getLong("widget_partner_last_seen_ms", 0L);
                if (pLs > curLs) {
                    ed.putLong("widget_partner_last_seen_ms", pLs);
                    ed.putBoolean("widget_partner_online", (System.currentTimeMillis() - pLs) < 35000L);
                }
                String pMood = prof.optString(partnerRole + "Mood", "").trim();
                JSONObject pSleep = prof.optJSONObject(partnerRole + "Sleep");
                boolean sleeping = pSleep != null && "sleep".equals(pSleep.optString("status", ""));
                ed.putBoolean("widget_partner_sleeping", sleeping);
                if (!pMood.isEmpty()) {
                    ed.putString("widget_partner_mood_raw", pMood);
                }
            }

            JSONObject chat = payload.optJSONObject("chat");
            JSONArray msgs = chat != null ? chat.optJSONArray("messages") : null;
            if (msgs != null && msgs.length() > 0) {
                JSONObject lm = msgs.optJSONObject(msgs.length() - 1);
                if (lm != null) {
                    String sRaw = lm.optString("sender", "");
                    boolean fromJc = "jingchan".equals(sRaw) || sRaw.contains("靖灿");
                    String who = "jingchan".equals(myRole) ? (fromJc ? "我" : "秀完") : (fromJc ? "징찬" : "수완");
                    String tr = lm.optString("translated", "").trim();
                    String orig = lm.optString("original", "").trim();
                    String body = (!tr.isEmpty() && !tr.startsWith("⏳")) ? tr : orig;
                    if (!body.isEmpty()) {
                        ed.putString("widget_last_msg", who + ": " + body);
                    }
                    String tStr = lm.optString("time", "").trim();
                    if (!tStr.isEmpty()) ed.putString("widget_updated_time", tStr);
                }
            }
            ed.apply();
            updateAllWidgets(context);
        } catch (Throwable ignored) {}
    }

    public static void onBackgroundMessageArrived(Context context, String title, String body, long whenMs) {
        if (context == null || body == null || body.isEmpty()) return;
        try {
            SharedPreferences prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String cleanBody = body.trim();
            String prefix = (title != null && title.contains("징찬")) ? "징찬: " : ((title != null && title.contains("秀完")) ? "秀完: " : "");
            String preview = cleanBody.startsWith("징찬:") || cleanBody.startsWith("수완:") || cleanBody.startsWith("秀完:") ? cleanBody : (prefix + cleanBody);
            SimpleDateFormat sdf = new SimpleDateFormat("a h:mm", Locale.KOREA);
            sdf.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
            String timeStr = sdf.format(new Date(whenMs > 0L ? whenMs : System.currentTimeMillis()));
            int nextUnread = MainActivity.isActivelyVisibleOnScreen() ? 0 : Math.min(99, prefs.getInt("widget_unread_count", 0) + 1);
            prefs.edit()
                    .putString("widget_last_msg", preview)
                    .putString("widget_updated_time", timeStr)
                    .putBoolean("widget_partner_online", true)
                    .putBoolean("widget_partner_in_chat", true)
                    .putLong("widget_partner_last_seen_ms", System.currentTimeMillis())
                    .putInt("widget_unread_count", nextUnread)
                    .apply();
            updateAllWidgets(context);
        } catch (Throwable ignored) {}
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

        // If WebView is alive in memory, delegate directly to real #heartbeatBtn so XP, Thermometer & State sync 100%!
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
        String meetupDate = prefs.getString("widget_meetup_date", "");
        try {
            if (isIsoDateYmd(meetupDate)) {
                SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                df.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
                Date mDate = df.parse(meetupDate);
                Date tDate = df.parse(df.format(new Date()));
                if (mDate != null && tDate != null) {
                    long rem = (mDate.getTime() - tDate.getTime()) / 86400000L;
                    if (rem == 0L) return isJc ? "重逢 D-DAY" : "재회 D-DAY";
                    if (rem > 0L && rem <= 999L) return (isJc ? "重逢 D-" : "재회 D-") + rem;
                }
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private static final class PresenceRenderInfo {
        final int stateKind; // 1 = online, 2 = sleep, 0 = offline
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
                return new PresenceRenderInfo(1, isJc ? (pName + "聊天中") : (pName + " 대화방"));
            }
            return new PresenceRenderInfo(1, isJc ? (pName + "在线") : (pName + " 접속중"));
        }
        if (sleeping) {
            return new PresenceRenderInfo(2, isJc ? (pName + "睡着啦") : (pName + " 꿈나라"));
        }
        if (lastSeenMs > 0L) {
            long mins = Math.max(0L, (now - lastSeenMs) / 60000L);
            if (mins < 1L) {
                return new PresenceRenderInfo(0, isJc ? "刚刚在线" : "방금 전 접속");
            }
            if (mins < 60L) {
                return new PresenceRenderInfo(0, isJc ? (mins + "分钟前") : (mins + "분 전 접속"));
            }
            long hrs = mins / 60L;
            if (hrs < 24L) {
                return new PresenceRenderInfo(0, isJc ? (hrs + "小时前") : (hrs + "시간 전"));
            }
        }
        String savedLbl = stripLeadingSymbols(prefs.getString("widget_partner_presence_lbl", ""));
        if (!savedLbl.isEmpty()) {
            return new PresenceRenderInfo(markedOnline ? 1 : 0, savedLbl);
        }
        return new PresenceRenderInfo(0, isJc ? (pName + "离线") : (pName + " 오프라인"));
    }

    private static String computeContextLine(SharedPreferences prefs, boolean isJc) {
        String rawMood = stripLeadingSymbols(prefs.getString("widget_partner_mood_raw", ""));
        if (rawMood.isEmpty()) {
            String savedLine = stripLeadingSymbols(prefs.getString("widget_partner_status", ""));
            if (!savedLine.isEmpty()) return savedLine;
        }
        SimpleDateFormat qdFmt = new SimpleDateFormat("HH:mm", Locale.US);
        qdFmt.setTimeZone(TimeZone.getTimeZone(isJc ? "Asia/Seoul" : "Asia/Shanghai"));
        String partnerClock = (isJc ? "首尔 " : "칭다오 ") + qdFmt.format(new Date());

        if (!rawMood.isEmpty()) {
            String cleanMood = rawMood.split("·")[0].trim();
            return cleanMood + " · " + partnerClock;
        }
        return (isJc ? "实时连接 · " : "실시간 연결 · ") + partnerClock;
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
            WidgetSkin skin = resolveWidgetSkin(themeId);
            WidgetIconPack icons = resolveWidgetIconPack(iconMode);

            String coupleTitle = prefs.getString("widget_couple_title", "수완 ♥ 靖灿");
            String loveDDay = computeLoveDDayOnly(prefs);
            String meetupBadge = computeMeetupBadgeOrEmpty(prefs, isJc);
            PresenceRenderInfo pres = computeLivePartnerPresence(prefs, isJc);
            String contextLine = computeContextLine(prefs, isJc);
            String lastMsg = prefs.getString("widget_last_msg", isJc ? "轻触直接进入 CW Talk 聊天室" : "터치하면 CW Talk 대화방으로 바로 들어가요");
            String updatedTime = prefs.getString("widget_updated_time", "");
            int unreadCnt = prefs.getInt("widget_unread_count", 0);
            int heartCnt = prefs.getInt("widget_heart_count", 0);

            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_chanwan_couple);

            // 1. Overlapping Circular Couple Avatar Duo with Live Presence Ring!
            Bitmap duoBmp = buildCoupleAvatarDuoBitmap(prefs, skin, pres.stateKind);
            views.setImageViewBitmap(R.id.widgetAvatarDuo, duoBmp);

            // 2. Apply 8 Artisan Icon Mode PNGs
            views.setImageViewResource(R.id.widgetIcoHeart, icons.heartRes);
            views.setImageViewResource(R.id.widgetIcoMood, icons.sparkleRes);
            views.setImageViewResource(R.id.widgetIcoTalk, icons.chatRes);
            views.setImageViewResource(R.id.widgetIcoPoke, icons.heartRes);
            views.setImageViewResource(R.id.widgetIcoAlbum, icons.albumRes);

            // 3. Apply 9 Theme Skin Bento surfaces & typography colors
            views.setInt(R.id.widgetRootCard, "setBackgroundResource", skin.cardRes);
            views.setInt(R.id.widgetHeaderBox, "setBackgroundResource", skin.heroRes);
            views.setInt(R.id.widgetMeetupPill, "setBackgroundResource", skin.subPillRes);
            views.setInt(R.id.widgetMessageBox, "setBackgroundResource", skin.msgRes);
            views.setInt(R.id.widgetTalkActionBtn, "setBackgroundResource", skin.pillRes);
            views.setInt(R.id.widgetHeartPokeBtn, "setBackgroundResource", skin.btnRes);
            views.setInt(R.id.widgetAlbumActionBtn, "setBackgroundResource", skin.btnRes);

            views.setTextColor(R.id.widgetCoupleNames, skin.subColor);
            views.setTextColor(R.id.widgetDDayBadge, skin.titleColor);
            views.setTextColor(R.id.widgetMeetupPill, skin.btnTextColor);
            views.setTextColor(R.id.widgetPartnerStatus, skin.subColor);
            views.setTextColor(R.id.widgetLastMsg, skin.msgColor);
            views.setTextColor(R.id.widgetUpdatedTime, skin.timeColor);
            views.setTextColor(R.id.widgetTalkActionTxt, Color.WHITE);
            views.setTextColor(R.id.widgetHeartPokeTxt, skin.btnTextColor);
            views.setTextColor(R.id.widgetAlbumActionTxt, skin.btnTextColor);

            // 4. Live Partner Presence Capsule
            boolean isOnline = (pres.stateKind == 1);
            int dotRes = isOnline
                    ? R.drawable.dot_cw_online
                    : (pres.stateKind == 2 ? R.drawable.dot_cw_sleep : R.drawable.dot_cw_offline);
            int presBg = isOnline
                    ? (skin.isDark ? R.drawable.bg_cw_wpres_online_dark : R.drawable.bg_cw_wpres_online_light)
                    : (skin.isDark ? R.drawable.bg_cw_wpres_offline_dark : R.drawable.bg_cw_wpres_offline_light);
            int presTxtColor = isOnline
                    ? (skin.isDark ? Color.parseColor("#6EE7B7") : Color.parseColor("#047857"))
                    : (skin.isDark ? Color.parseColor("#CBD5E1") : Color.parseColor("#475569"));
            views.setImageViewResource(R.id.widgetPresenceDot, dotRes);
            views.setInt(R.id.widgetPresencePill, "setBackgroundResource", presBg);
            views.setTextColor(R.id.widgetPresenceText, presTxtColor);
            views.setTextViewText(R.id.widgetPresenceText, pres.text);

            // 5. Meetup D- Pill & Unread Counter Pill
            if (!meetupBadge.isEmpty()) {
                views.setViewVisibility(R.id.widgetMeetupPill, View.VISIBLE);
                views.setTextViewText(R.id.widgetMeetupPill, meetupBadge);
            } else {
                views.setViewVisibility(R.id.widgetMeetupPill, View.GONE);
            }

            if (unreadCnt > 0) {
                views.setViewVisibility(R.id.widgetUnreadBadge, View.VISIBLE);
                views.setTextViewText(R.id.widgetUnreadBadge, (isJc ? "未读 " : "안읽음 ") + unreadCnt);
            } else {
                views.setViewVisibility(R.id.widgetUnreadBadge, View.GONE);
            }

            // 6. Populate Editorial Text & 3-Capsule Labels
            views.setTextViewText(R.id.widgetCoupleNames, coupleTitle != null && !coupleTitle.isEmpty() ? coupleTitle : "수완 ♥ 靖灿");
            views.setTextViewText(R.id.widgetDDayBadge, loveDDay);
            views.setTextViewText(R.id.widgetPartnerStatus, contextLine);
            views.setTextViewText(R.id.widgetLastMsg, lastMsg != null && !lastMsg.isEmpty() ? lastMsg : "터치하면 CW Talk 대화방으로 바로 들어가요");
            views.setTextViewText(R.id.widgetUpdatedTime, updatedTime != null ? updatedTime : "");

            views.setTextViewText(R.id.widgetTalkActionTxt, isJc ? "聊天室" : "대화방");
            String pokeLbl = isJc
                    ? (heartCnt > 0 ? ("戳爱心 " + heartCnt) : "戳爱心")
                    : (heartCnt > 0 ? ("하트콕 " + heartCnt) : "하트콕");
            views.setTextViewText(R.id.widgetHeartPokeTxt, pokeLbl);
            views.setTextViewText(R.id.widgetAlbumActionTxt, isJc ? "情侣相册" : "추억앨범");

            // 7. Bind Click Intents (Tapping Presence Pill triggers silent instant check without cluttering UI!)
            int slot = appWidgetId % 100;
            PendingIntent homePi = buildTabPendingIntent(context, "home", "", 9100 + slot);
            PendingIntent talkPi = buildTabPendingIntent(context, "translator", "messenger", 9300 + slot);
            PendingIntent albumPi = buildTabPendingIntent(context, "diary", "album", 9500 + slot);
            PendingIntent heartPi = buildBroadcastActionIntent(context, ACTION_HEART_POKE, 9700 + slot);
            PendingIntent silentSyncPi = buildBroadcastActionIntent(context, ACTION_REFRESH, 9800 + slot);

            views.setOnClickPendingIntent(R.id.widgetHeaderBox, homePi);
            views.setOnClickPendingIntent(R.id.widgetMessageBox, talkPi);
            views.setOnClickPendingIntent(R.id.widgetTalkActionBtn, talkPi);
            views.setOnClickPendingIntent(R.id.widgetHeartPokeBtn, heartPi);
            views.setOnClickPendingIntent(R.id.widgetAlbumActionBtn, albumPi);
            views.setOnClickPendingIntent(R.id.widgetPresencePill, silentSyncPi);

            mgr.updateAppWidget(appWidgetId, views);
        } catch (Throwable ignored) {}
    }
}

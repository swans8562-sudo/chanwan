package com.chanwan.shiguang;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class ChanwanCoupleWidgetProvider extends AppWidgetProvider {

    private static final String PREFS_NAME = "cw_prefs";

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
            ed.putLong("widget_synced_at", System.currentTimeMillis());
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
            String preview = cleanBody.startsWith("징찬:") || cleanBody.startsWith("수완:") ? cleanBody : (prefix + cleanBody);
            SimpleDateFormat sdf = new SimpleDateFormat("a hh:mm", Locale.KOREA);
            sdf.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
            String timeStr = sdf.format(new Date(whenMs > 0L ? whenMs : System.currentTimeMillis()));
            prefs.edit()
                    .putString("widget_last_msg", preview)
                    .putString("widget_updated_time", timeStr)
                    .putString("widget_partner_status", "🟢 방금 새 메시지 도착")
                    .apply();
            updateAllWidgets(context);
        } catch (Throwable ignored) {}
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

    private static String computeLiveDDayBadge(SharedPreferences prefs) {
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

        String meetupDate = prefs.getString("widget_meetup_date", "");
        try {
            if (isIsoDateYmd(meetupDate)) {
                SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                df.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
                Date mDate = df.parse(meetupDate);
                Date tDate = df.parse(df.format(new Date()));
                if (mDate != null && tDate != null) {
                    long rem = (mDate.getTime() - tDate.getTime()) / 86400000L;
                    if (rem == 0L) return ddayPart + " · 재회 D-DAY";
                    if (rem > 0L && rem <= 999L) return ddayPart + " · 재회 D-" + rem;
                }
            }
        } catch (Throwable ignored) {}
        return ddayPart;
    }

    private static PendingIntent buildTabPendingIntent(Context context, String targetTab, int reqCode) {
        Intent open = new Intent(context, MainActivity.class);
        open.putExtra("from_notif", true);
        open.putExtra("notif_tab", targetTab);
        open.putExtra("notif_when", System.currentTimeMillis());
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        return PendingIntent.getActivity(context, reqCode, open, flags);
    }

    private static void updateSingleWidget(Context context, AppWidgetManager mgr, int appWidgetId) {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String coupleTitle = prefs.getString("widget_couple_title", "수완 ♥ 靖灿");
            String ddayBadge = computeLiveDDayBadge(prefs);
            String partnerStatus = prefs.getString("widget_partner_status", "💜 징찬 실시간 상태 연결됨");
            String lastMsg = prefs.getString("widget_last_msg", "터치하면 CW Talk 대화방으로 바로 들어가요 💜");
            String updatedTime = prefs.getString("widget_updated_time", "");

            RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_chanwan_couple);
            views.setTextViewText(R.id.widgetCoupleNames, coupleTitle != null && !coupleTitle.isEmpty() ? coupleTitle : "수완 ♥ 靖灿");
            views.setTextViewText(R.id.widgetDDayBadge, ddayBadge);
            views.setTextViewText(R.id.widgetPartnerStatus, partnerStatus != null && !partnerStatus.isEmpty() ? partnerStatus : "💜 징찬 실시간 상태 연결됨");
            views.setTextViewText(R.id.widgetLastMsg, lastMsg != null && !lastMsg.isEmpty() ? lastMsg : "터치하면 CW Talk 대화방으로 바로 들어가요 💜");
            views.setTextViewText(R.id.widgetUpdatedTime, updatedTime != null ? updatedTime : "");

            PendingIntent homePi = buildTabPendingIntent(context, "home", 9100 + (appWidgetId % 100));
            PendingIntent talkPi = buildTabPendingIntent(context, "translator", 9300 + (appWidgetId % 100));
            views.setOnClickPendingIntent(R.id.widgetHeaderBox, homePi);
            views.setOnClickPendingIntent(R.id.widgetMessageBox, talkPi);
            views.setOnClickPendingIntent(R.id.widgetTalkActionBtn, talkPi);

            mgr.updateAppWidget(appWidgetId, views);
        } catch (Throwable ignored) {}
    }
}

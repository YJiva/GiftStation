package com.giftstation.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

public final class SettingsStore {
    private static final String PREFS = "gift_station_settings";
    private static SharedPreferences prefs;

    private SettingsStore() {
    }

    public static void init(Context context) {
        if (prefs == null) {
            prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        }
    }

    private static SharedPreferences p() {
        if (prefs == null) {
            throw new IllegalStateException("SettingsStore has not been initialized");
        }
        return prefs;
    }

    // ---------------------------------------------------------------------
    // 当前宴会 / 首次教程 / 端口
    // ---------------------------------------------------------------------

    public static long getActiveBanquetId() {
        return p().getLong("active_banquet_id", 0L);
    }

    public static void setActiveBanquetId(long id) {
        p().edit().putLong("active_banquet_id", Math.max(0L, id)).apply();
    }

    public static boolean isOnboardingShown() {
        return p().getBoolean("onboarding_shown", false);
    }

    public static void setOnboardingShown(boolean shown) {
        p().edit().putBoolean("onboarding_shown", shown).apply();
    }

    public static int getAdminPort() {
        return p().getInt("admin_port", 8090);
    }

    public static void setAdminPort(int port) {
        p().edit().putInt("admin_port", port).apply();
    }

    // ---------------------------------------------------------------------
    // 以下宴会相关方法保留用于旧版本设置迁移到 BanquetStore；
    // 新代码请统一读写 BanquetStore 中的当前宴会。
    // ---------------------------------------------------------------------

    public static String getEventName() {
        return p().getString("event_name", "圣诞礼物宴会");
    }

    public static void setEventName(String name) {
        p().edit().putString("event_name", TextUtils.isEmpty(name) ? "圣诞礼物宴会" : name).apply();
    }

    public static String getEventTheme() {
        return p().getString("event_theme", ThemeRegistry.defaultThemeId());
    }

    public static void setEventTheme(String themeId) {
        p().edit().putString("event_theme",
                TextUtils.isEmpty(themeId) ? ThemeRegistry.defaultThemeId() : themeId).apply();
    }

    /** 可以开启礼物 / 查看祝福的时间点；0 表示尚未设置。 */
    public static long getOpenAt() {
        return p().getLong("event_open_at", 0L);
    }

    public static void setOpenAt(long openAt) {
        p().edit().putLong("event_open_at", Math.max(0L, openAt)).apply();
    }

    // ---------------------------------------------------------------------
    // 朋友布置礼物的窗口（channel_start / channel_end 复用为布置起止时间）
    // ---------------------------------------------------------------------

    public static long getPrepareStart() {
        return p().getLong("channel_start", 0L);
    }

    public static long getPrepareEnd() {
        return p().getLong("channel_end", 0L);
    }

    public static void setPrepareWindow(long start, long end) {
        p().edit()
                .putLong("channel_start", start)
                .putLong("channel_end", end)
                .apply();
    }

    // ---------------------------------------------------------------------
    // 二维码 / 本地服务通道
    // ---------------------------------------------------------------------

    public static boolean isChannelActive() {
        return p().getBoolean("channel_active", false);
    }

    public static void setChannelActive(boolean active) {
        p().edit().putBoolean("channel_active", active).apply();
    }

    public static void setChannel(boolean active, long start, long end) {
        p().edit()
                .putBoolean("channel_active", active)
                .putLong("channel_start", start)
                .putLong("channel_end", end)
                .apply();
    }

    public static int getChannelPort() {
        return p().getInt("channel_port", 8080);
    }

    public static void setChannelPort(int port) {
        p().edit().putInt("channel_port", port).apply();
    }

    public static long getChannelEventId() {
        return p().getLong("channel_event_id", 0L);
    }

    public static void setChannelEventId(long id) {
        p().edit().putLong("channel_event_id", Math.max(0L, id)).apply();
    }

    // ---------------------------------------------------------------------
    // 膜拜计数（保留给旧数据和状态接口）
    // ---------------------------------------------------------------------

    public static int getBowCount() {
        return p().getInt("bow_count", 0);
    }

    public static void setBowCount(int count) {
        p().edit().putInt("bow_count", Math.max(0, count)).apply();
    }
}

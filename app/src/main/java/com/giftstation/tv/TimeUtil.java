package com.giftstation.tv;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public final class TimeUtil {
    public static final String PATTERN = "yyyy-MM-dd HH:mm";

    private TimeUtil() {
    }

    public static String format(long millis) {
        return new SimpleDateFormat(PATTERN, Locale.CHINA).format(new Date(millis));
    }

    /**
     * 首页使用的好看时间格式：同年显示“12月25日 20:00”，跨年显示年份。
     */
    public static String formatFriendly(long millis) {
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(millis);
        Calendar now = Calendar.getInstance();
        String pattern = target.get(Calendar.YEAR) == now.get(Calendar.YEAR)
                ? "M月d日 HH:mm" : "yyyy年M月d日 HH:mm";
        return new SimpleDateFormat(pattern, Locale.CHINA).format(new Date(millis));
    }

    public static long parse(String text) {
        if (text == null) {
            return -1L;
        }
        try {
            SimpleDateFormat format = new SimpleDateFormat(PATTERN, Locale.CHINA);
            format.setLenient(false);
            Date date = format.parse(text.trim());
            return date == null ? -1L : date.getTime();
        } catch (Exception e) {
            return -1L;
        }
    }

    public static String remaining(long millis) {
        if (millis < 0) {
            millis = 0;
        }
        long totalSeconds = millis / 1000L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        return String.format(Locale.CHINA, "%02d:%02d:%02d", hours, minutes, seconds);
    }
}

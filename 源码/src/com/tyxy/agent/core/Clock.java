package com.tyxy.agent.core;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class Clock {

    static final String STAMP = "yyyy-MM-dd HH:mm";
    static final String MINUTE = "MM-dd HH:mm";
    static final String SEC = "MM-dd HH:mm:ss";
    static final String DAY = "yyyy-MM-dd";
    static final String TAG = "yyyyMMdd-HHmm";
    static final String HMS = "HH:mm:ss";
    static final String NAME = "yyyyMMdd-HHmmss";
    static final String SHORT_NAME = "MMdd-HHmmss";
    static final String MILLIS = "HH:mm:ss.SSS";
    static final String DATE = "yyyyMMdd";
    static final String YEAR = "yyyy";
    static final String HOUR = "HH";
    static final String HM = "HH:mm";
    static final String STAMP_SEC = "yyyy-MM-dd HH:mm:ss";
    static final String MINUTE_NAME = "MMdd-HHmm";
    static final String STAMP_WEEK = "yyyy-MM-dd HH:mm EEEE";

    static final ThreadLocal<SimpleDateFormat> T_STAMP = of(STAMP);
    static final ThreadLocal<SimpleDateFormat> T_MINUTE = of(MINUTE);
    static final ThreadLocal<SimpleDateFormat> T_SEC = of(SEC);
    static final ThreadLocal<SimpleDateFormat> T_DAY = of(DAY);
    static final ThreadLocal<SimpleDateFormat> T_TAG = of(TAG);
    static final ThreadLocal<SimpleDateFormat> T_HMS = of(HMS);
    static final ThreadLocal<SimpleDateFormat> T_NAME = of(NAME);
    static final ThreadLocal<SimpleDateFormat> T_SHORT_NAME = of(SHORT_NAME);
    static final ThreadLocal<SimpleDateFormat> T_MILLIS = of(MILLIS);
    static final ThreadLocal<SimpleDateFormat> T_DATE = of(DATE);
    static final ThreadLocal<SimpleDateFormat> T_YEAR = of(YEAR);
    static final ThreadLocal<SimpleDateFormat> T_HOUR = of(HOUR);
    static final ThreadLocal<SimpleDateFormat> T_HM = of(HM);
    static final ThreadLocal<SimpleDateFormat> T_STAMP_SEC = of(STAMP_SEC);
    static final ThreadLocal<SimpleDateFormat> T_MINUTE_NAME = of(MINUTE_NAME);

    private Clock() {
    }

    static ThreadLocal<SimpleDateFormat> of(final String p) {
        return new ThreadLocal<SimpleDateFormat>() {
            protected SimpleDateFormat initialValue() {
                return new SimpleDateFormat(p, Locale.ROOT);
            }
        };
    }

    static String fmt(ThreadLocal<SimpleDateFormat> t, long ms) {
        if (t == null) {
            return "";
        }
        try {
            SimpleDateFormat f = t.get();
            if (f == null) {
                return "";
            }
            return f.format(new Date(ms));
        } catch (Throwable x) {
            return "";
        }
    }

    public static String stamp(long ms) {
        return fmt(T_STAMP, ms);
    }

    public static String stamp() {
        return fmt(T_STAMP, System.currentTimeMillis());
    }

    public static String minute(long ms) {
        return fmt(T_MINUTE, ms);
    }

    public static String minute() {
        return fmt(T_MINUTE, System.currentTimeMillis());
    }

    public static String sec(long ms) {
        return fmt(T_SEC, ms);
    }

    public static String sec() {
        return fmt(T_SEC, System.currentTimeMillis());
    }

    public static String day(long ms) {
        return fmt(T_DAY, ms);
    }

    public static String day() {
        return fmt(T_DAY, System.currentTimeMillis());
    }

    public static String tag() {
        return fmt(T_TAG, System.currentTimeMillis());
    }

    public static String tag(long ms) {
        return fmt(T_TAG, ms);
    }

    public static String hms(long ms) {
        return fmt(T_HMS, ms);
    }

    public static String hms() {
        return fmt(T_HMS, System.currentTimeMillis());
    }

    public static String stampName() {
        return fmt(T_NAME, System.currentTimeMillis());
    }

    public static String stampName(long ms) {
        return fmt(T_NAME, ms);
    }

    public static String shortName() {
        return fmt(T_SHORT_NAME, System.currentTimeMillis());
    }

    public static String shortName(long ms) {
        return fmt(T_SHORT_NAME, ms);
    }

    public static String millis() {
        return fmt(T_MILLIS, System.currentTimeMillis());
    }

    public static String millis(long ms) {
        return fmt(T_MILLIS, ms);
    }

    public static String date() {
        return fmt(T_DATE, System.currentTimeMillis());
    }

    public static String date(long ms) {
        return fmt(T_DATE, ms);
    }

    public static String year() {
        return fmt(T_YEAR, System.currentTimeMillis());
    }

    public static String hour() {
        return fmt(T_HOUR, System.currentTimeMillis());
    }

    public static String hm() {
        return fmt(T_HM, System.currentTimeMillis());
    }

    public static String hm(long ms) {
        return fmt(T_HM, ms);
    }

    public static String stampSec() {
        return fmt(T_STAMP_SEC, System.currentTimeMillis());
    }

    public static String stampSec(long ms) {
        return fmt(T_STAMP_SEC, ms);
    }

    public static String minuteName() {
        return fmt(T_MINUTE_NAME, System.currentTimeMillis());
    }

    public static String week(long ms) {
        try {
            SimpleDateFormat f = new SimpleDateFormat(STAMP_WEEK, Locale.CHINA);
            return f.format(new Date(ms));
        } catch (Throwable t) {
            return "";
        }
    }

    public static String ago(long ms) {
        long d = System.currentTimeMillis() - ms;
        if (d < 0L) {
            d = 0L;
        }
        if (d < 60000L) {
            return "刚刚";
        }
        if (d < 3600000L) {
            return (d / 60000L) + " 分钟前";
        }
        if (d < 86400000L) {
            return (d / 3600000L) + " 小时前";
        }
        if (d < 30L * 86400000L) {
            return (d / 86400000L) + " 天前";
        }
        return day(ms);
    }

    public static String during(long ms) {
        long s = ms < 0L ? 0L : ms / 1000L;
        if (s < 60L) {
            return s + " 秒";
        }
        long m = s / 60L;
        long rs = s % 60L;
        if (m < 60L) {
            return rs > 0 ? (m + " 分 " + rs + " 秒") : (m + " 分");
        }
        long h = m / 60L;
        long rm = m % 60L;
        return rm > 0 ? (h + " 小时 " + rm + " 分") : (h + " 小时");
    }
}

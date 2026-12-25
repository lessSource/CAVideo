package com.github.catvod.crawler;

import android.util.Log;

/**
 * TVBox / CatVod 爬虫宿主日志类。影视仓专用。
 * 部分 spider 在 playerContent 里调用 SpiderDebug.log，宿主没有这个类会直接闪退。
 */
public class SpiderDebug {

    private static final String TAG = "SpiderLog";

    public static void log(Throwable th) {
        if (th == null) return;
        try {
            Log.d(TAG, th.getMessage() == null ? th.toString() : th.getMessage(), th);
        } catch (Throwable ignored) {
        }
    }

    public static void log(String msg) {
        try {
            Log.d(TAG, msg == null ? "" : msg);
        } catch (Throwable ignored) {
        }
    }

    public static void log(String tag, String msg) {
        try {
            Log.d(tag == null || tag.isEmpty() ? TAG : tag, msg == null ? "" : msg);
        } catch (Throwable ignored) {
        }
    }

    public static String ec(int i) {
        return "";
    }
}

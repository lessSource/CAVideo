package com.github.catvod.crawler;

import android.app.Activity;
import android.content.Context;

import com.github.catvod.net.OkHttp;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import okhttp3.Dns;
import okhttp3.OkHttpClient;

/**
 * TVBox / CatVod 爬虫宿主基类。影视仓专用，删掉 app/src/tvbox 即可移除。
 */
public class Spider {

    public String siteKey;

    private static volatile WeakReference<Activity> hostActivity = new WeakReference<>(null);

    /** 宿主在界面创建时登记当前 Activity，弱引用避免泄漏。 */
    public static void setHostActivity(Activity activity) {
        hostActivity = new WeakReference<>(activity);
    }

    /** 部分爬虫弹登录框或配置框时需要当前 Activity，可能为 null。 */
    public Activity getActivity() {
        Activity activity = hostActivity.get();
        return activity == null || activity.isFinishing() ? null : activity;
    }

    public void init(Context context) {
    }

    public void init(Context context, String extend) {
        init(context);
    }

    public String homeContent(boolean filter) {
        return "";
    }

    public String homeVideoContent() {
        return "";
    }

    public String categoryContent(String tid, String pg, boolean filter, HashMap<String, String> extend) {
        return "";
    }

    public String detailContent(List<String> ids) {
        return "";
    }

    public String searchContent(String key, boolean quick) {
        return "";
    }

    public String searchContent(String key, boolean quick, String pg) {
        return searchContent(key, quick);
    }

    public String playerContent(String flag, String id, List<String> vipFlags) {
        return "";
    }

    public boolean isVideoFormat(String url) {
        return false;
    }

    public boolean manualVideoCheck() {
        return false;
    }

    public String liveContent(String url) {
        return "";
    }

    public static Dns safeDns() {
        return OkHttp.dns();
    }

    public static OkHttpClient client() {
        return OkHttp.client();
    }

    public void cancelByTag() {
    }

    public void destroy() {
    }

    public Object[] proxyLocal(Map<String, String> params) {
        return null;
    }

    public Object[] proxy(Map<String, String> params) {
        return proxyLocal(params);
    }

    public String action(String action) {
        return null;
    }
}

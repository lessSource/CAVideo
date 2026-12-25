package com.github.catvod.net;

import java.util.concurrent.TimeUnit;

import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 爬虫可能调用的宿主 OkHttp。影视仓专用。
 */
public class OkHttp {

    private static final long TIMEOUT_MS = 30_000L;
    private static OkHttpClient client;

    public static synchronized Dns dns() {
        return Dns.SYSTEM;
    }

    public static synchronized OkHttpClient client() {
        if (client == null) {
            client = new OkHttpClient.Builder()
                    .connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    .readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    .writeTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    .dns(dns())
                    .build();
        }
        return client;
    }

    public static OkHttpClient player() {
        return client();
    }

    public static OkHttpClient client(long timeout) {
        return client().newBuilder()
                .connectTimeout(timeout, TimeUnit.MILLISECONDS)
                .readTimeout(timeout, TimeUnit.MILLISECONDS)
                .writeTimeout(timeout, TimeUnit.MILLISECONDS)
                .build();
    }

    public static OkHttpClient noRedirect() {
        return client().newBuilder().followRedirects(false).followSslRedirects(false).build();
    }

    public static synchronized void reset() {
        client = null;
    }

    public static String string(String url) {
        if (url == null || !url.startsWith("http")) return "";
        try (Response res = client().newCall(new Request.Builder().url(url).build()).execute()) {
            return res.body() != null ? res.body().string() : "";
        } catch (Exception e) {
            return "";
        }
    }
}

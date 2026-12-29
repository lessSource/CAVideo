package com.github.catvod.net;

import android.annotation.SuppressLint;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Collections;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Dns;
import okhttp3.Headers;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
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
            X509TrustManager trustManager = trustAllCertificates();
            client = new OkHttpClient.Builder()
                    .connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    .readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    .writeTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS)
                    .dns(dns())
                    .hostnameVerifier((hostname, session) -> true)
                    .sslSocketFactory(createSslSocketFactory(trustManager), trustManager)
                    .build();
        }
        return client;
    }

    private static SSLSocketFactory createSslSocketFactory(X509TrustManager trustManager) {
        try {
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, new TrustManager[]{trustManager}, new SecureRandom());
            return context.getSocketFactory();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Unable to initialize TLS", e);
        }
    }

    @SuppressLint({"TrustAllX509TrustManager", "CustomX509TrustManager"})
    private static X509TrustManager trustAllCertificates() {
        return new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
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

    // 以下补齐 CatVod 宿主 OkHttp 常见的方法签名，供依赖宿主网络层的爬虫调用。

    public static OkHttpClient client(boolean redirect) {
        return redirect ? client() : noRedirect();
    }

    public static OkHttpClient client(boolean redirect, long timeout) {
        return redirect ? client(timeout) : noRedirect(timeout);
    }

    public static OkHttpClient noRedirect(int timeout) {
        return noRedirect((long) timeout);
    }

    public static OkHttpClient noRedirect(long timeout) {
        return client(timeout).newBuilder().followRedirects(false).followSslRedirects(false).build();
    }

    public static String string(String url, Map<String, String> headers) {
        if (url == null || !url.startsWith("http")) return "";
        try (Response res = newCall(url, headers).execute()) {
            return res.body() != null ? res.body().string() : "";
        } catch (Exception e) {
            return "";
        }
    }

    public static Call newCall(String url) {
        return newCall(client(), url);
    }

    public static Call newCall(OkHttpClient client, String url) {
        return client.newCall(new Request.Builder().url(url).build());
    }

    public static Call newCall(String url, Map<String, String> headers) {
        return client().newCall(new Request.Builder().url(url).headers(toHeaders(headers)).build());
    }

    public static Call newCall(String url, Map<String, String> headers, RequestBody body) {
        return client().newCall(new Request.Builder().url(url).headers(toHeaders(headers)).post(body).build());
    }

    public static Call newCall(OkHttpClient client, String url, RequestBody body) {
        return client.newCall(new Request.Builder().url(url).post(body).build());
    }

    private static Headers toHeaders(Map<String, String> headers) {
        return Headers.of(headers == null ? Collections.<String, String>emptyMap() : headers);
    }
}

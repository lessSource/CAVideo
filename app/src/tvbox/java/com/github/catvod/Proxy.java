package com.github.catvod;

/**
 * 爬虫宿主本地代理入口。影视仓专用，与 TVBox / FongMi 的 com.github.catvod.Proxy 对齐。
 * AppV7 等 Guard 站点在 init 时会调用 getUrl / getPort。
 */
public class Proxy {

    private static int port = -1;

    public static void set(int port) {
        Proxy.port = port;
    }

    public static int getPort() {
        return port;
    }

    public static String getUrl(boolean local) {
        int p = getPort();
        if (p <= 0) return "";
        return "http://127.0.0.1:" + p + "/proxy";
    }
}

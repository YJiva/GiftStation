package com.giftstation.tv;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;
import java.util.Locale;

/**
 * 管理当前宴会的“二维码通道”：TV 端本地 HTTP 服务 + 朋友布置礼物的起止时间窗口。
 * 通道绑定到当前宴会 id；切换/删除当前宴会不会误用旧二维码窗口。
 */
public final class ChannelManager {
    private static Context appContext;
    private static BlessingServer server;
    private static int port = 8080;
    private static Handler handler;
    private static Runnable expiryRunnable;

    private ChannelManager() {
    }

    public static synchronized void init(Context context) {
        appContext = context.getApplicationContext();
        if (handler == null) {
            handler = new Handler(Looper.getMainLooper());
        }
        port = SettingsStore.getChannelPort();
        if (!SettingsStore.isChannelActive()) {
            return;
        }
        Banquet active = BanquetStore.getActive();
        if (active == null) {
            SettingsStore.setChannelActive(false);
            return;
        }
        long channelEventId = SettingsStore.getChannelEventId();
        if (channelEventId <= 0L) {
            // 从旧版本迁移过来的通道：当时只有一场宴会。
            SettingsStore.setChannelEventId(active.id);
            channelEventId = active.id;
        }
        if (channelEventId != active.id || System.currentTimeMillis() >= active.prepareEnd) {
            SettingsStore.setChannelActive(false);
            return;
        }
        if (!ensureServer()) {
            SettingsStore.setChannelActive(false);
            return;
        }
        scheduleExpiry();
    }

    private static boolean ensureServer() {
        if (server != null) {
            return true;
        }
        if (appContext == null) {
            return false;
        }
        for (int candidate = 8080; candidate <= 8089; candidate++) {
            BlessingServer newServer = new BlessingServer(appContext, candidate);
            try {
                newServer.start(5000, true);
                server = newServer;
                port = candidate;
                SettingsStore.setChannelPort(candidate);
                return true;
            } catch (IOException | RuntimeException e) {
                try {
                    newServer.stop();
                } catch (Exception ignored) {
                }
            }
        }
        return false;
    }

    /** 用当前宴会保存的布置窗口开启通道。 */
    public static synchronized boolean open(Context context) {
        if (appContext == null) {
            appContext = context.getApplicationContext();
        }
        Banquet active = BanquetStore.getActive();
        if (active == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (active.prepareStart <= 0L || active.prepareEnd <= active.prepareStart
                || active.prepareEnd <= now) {
            return false;
        }
        if (!ensureServer()) {
            return false;
        }
        SettingsStore.setChannelEventId(active.id);
        SettingsStore.setChannelActive(true);
        scheduleExpiry();
        return true;
    }

    public static synchronized void close() {
        cancelExpiry();
        if (server != null) {
            try {
                server.stop();
            } catch (Exception ignored) {
            }
            server = null;
        }
        SettingsStore.setChannelActive(false);
    }

    /**
     * 当前宴会的时间/名称等信息被修改后调用：如果通道开着，重新检查并刷新到期定时器。
     */
    public static synchronized void onEventChanged() {
        if (!SettingsStore.isChannelActive()) {
            return;
        }
        Banquet active = BanquetStore.getActive();
        long now = System.currentTimeMillis();
        if (active == null
                || SettingsStore.getChannelEventId() != active.id
                || active.prepareStart <= 0L
                || active.prepareEnd <= active.prepareStart
                || active.prepareEnd <= now) {
            close();
            return;
        }
        if (server == null && !ensureServer()) {
            SettingsStore.setChannelActive(false);
            return;
        }
        scheduleExpiry();
    }

    public static synchronized boolean isChannelActive() {
        if (!SettingsStore.isChannelActive()) {
            return false;
        }
        Banquet active = BanquetStore.getActive();
        if (active == null || SettingsStore.getChannelEventId() != active.id) {
            return false;
        }
        return System.currentTimeMillis() < active.prepareEnd;
    }

    public static boolean isOpenNow() {
        Banquet active = BanquetStore.getActive();
        if (active == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        return SettingsStore.isChannelActive()
                && SettingsStore.getChannelEventId() == active.id
                && now >= active.prepareStart
                && now < active.prepareEnd;
    }

    public static long getRemainingMs() {
        if (!isChannelActive()) {
            return 0L;
        }
        Banquet active = BanquetStore.getActive();
        if (active == null) {
            return 0L;
        }
        return Math.max(0L, active.prepareEnd - System.currentTimeMillis());
    }

    public static int getPort() {
        return port;
    }

    public static synchronized String getUrl() {
        String ip = getLocalIp();
        if (ip == null) {
            return null;
        }
        return "http://" + ip + ":" + port + "/";
    }

    public static String getLocalIp() {
        Context context = appContext;
        if (context != null) {
            try {
                ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
                if (manager != null) {
                    Network active = manager.getActiveNetwork();
                    if (active != null) {
                        LinkProperties properties = manager.getLinkProperties(active);
                        if (properties != null) {
                            for (LinkAddress linkAddress : properties.getLinkAddresses()) {
                                InetAddress address = linkAddress.getAddress();
                                if (address instanceof Inet4Address && !address.isLoopbackAddress()) {
                                    String ip = address.getHostAddress();
                                    if (ip != null && !ip.startsWith("169.254.")) {
                                        return ip;
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        String fallback = null;
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface networkInterface = interfaces.nextElement();
                if (!networkInterface.isUp() || networkInterface.isLoopback()) {
                    continue;
                }
                String name = networkInterface.getName() == null
                        ? "" : networkInterface.getName().toLowerCase(Locale.US);
                boolean preferred = name.startsWith("wlan") || name.startsWith("eth")
                        || name.startsWith("en") || name.startsWith("ap");
                Enumeration<InetAddress> addresses = networkInterface.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (address instanceof Inet4Address && !address.isLoopbackAddress()) {
                        String ip = address.getHostAddress();
                        if (ip == null || ip.startsWith("169.254.")) {
                            continue;
                        }
                        if (preferred) {
                            return ip;
                        }
                        if (fallback == null) {
                            fallback = ip;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private static void scheduleExpiry() {
        cancelExpiry();
        if (handler == null) {
            handler = new Handler(Looper.getMainLooper());
        }
        Banquet active = BanquetStore.getActive();
        if (active == null || !SettingsStore.isChannelActive()
                || SettingsStore.getChannelEventId() != active.id) {
            return;
        }
        long delay = active.prepareEnd - System.currentTimeMillis();
        if (delay <= 0L) {
            close();
            return;
        }
        final long eventId = active.id;
        expiryRunnable = new Runnable() {
            @Override
            public void run() {
                synchronized (ChannelManager.class) {
                    Banquet current = BanquetStore.getActive();
                    if (SettingsStore.isChannelActive()
                            && SettingsStore.getChannelEventId() == eventId
                            && current != null && current.id == eventId
                            && System.currentTimeMillis() >= current.prepareEnd) {
                        if (server != null) {
                            try {
                                server.stop();
                            } catch (Exception ignored) {
                            }
                            server = null;
                        }
                        SettingsStore.setChannelActive(false);
                    }
                }
            }
        };
        handler.postDelayed(expiryRunnable, delay + 50L);
    }

    private static void cancelExpiry() {
        if (handler != null && expiryRunnable != null) {
            handler.removeCallbacks(expiryRunnable);
        }
        expiryRunnable = null;
    }
}

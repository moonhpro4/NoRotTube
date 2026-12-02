package com.liskovsoft.smartyoutubetv2.common.norot;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;

public final class NetUtils {
    public static final int PORT = 6767;
    private NetUtils() {}

    /** Current LAN IPv4 address of this device (Wi-Fi or Ethernet), or null. */
    public static String getLanIp() {
        try {
            String fallback = null;
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress addr : Collections.list(ni.getInetAddresses())) {
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        String ip = addr.getHostAddress();
                        if (addr.isSiteLocalAddress()) return ip;
                        if (fallback == null) fallback = ip;
                    }
                }
            }
            return fallback;
        } catch (Exception e) {
            return null;
        }
    }

    public static String getDashboardUrl() {
        String ip = getLanIp();
        return "http://" + (ip != null ? ip : "<TV-IP>") + ":" + PORT;
    }
}

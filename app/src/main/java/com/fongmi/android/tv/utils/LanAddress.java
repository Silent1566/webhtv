package com.fongmi.android.tv.utils;

import android.text.TextUtils;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.Enumeration;

/**
 * 局域网地址探测。
 *
 * <p>不复用 catvod 的 {@code Util.getIp()}：它只过滤了回环地址，网卡刚 up 或 WiFi
 * 还在重连时接口会返回 0.0.0.0（接口存在但尚未拿到地址），这种地址写进二维码后
 * 手机扫码必然打不开；它也不会排除 VPN/热点这类虚拟网卡，可能取到手机访问不到的地址。
 *
 * <p>这里额外排除 any-local（0.0.0.0）、link-local（169.254.x）、组播地址与虚拟网卡，
 * 并在私有网段（10.x / 172.16-31.x / 192.168.x）里优先挑物理网卡（wlan / eth）的地址。
 */
public final class LanAddress {

    private LanAddress() {
    }

    /**
     * @return 可用于二维码的局域网 IPv4 地址，取不到时返回空串
     */
    public static String getIp() {
        String best = "";
        int bestScore = 0;
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface nif = interfaces.nextElement();
                if (nif.isLoopback()) continue;
                String name = nif.getName();
                for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                    if (!(addr instanceof Inet4Address)) continue;
                    if (addr.isLoopbackAddress() || addr.isAnyLocalAddress()) continue;
                    if (addr.isLinkLocalAddress() || addr.isMulticastAddress()) continue;
                    String ip = addr.getHostAddress();
                    if (TextUtils.isEmpty(ip)) continue;
                    int score = score(name, ip, nif.isUp());
                    if (score > bestScore) {
                        bestScore = score;
                        best = ip;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return best;
    }

    private static int score(String name, String ip, boolean up) {
        int score = 0;
        if (name != null && name.startsWith("wlan")) score += 100;
        else if (name != null && name.startsWith("eth")) score += 90;
        else if (isVirtual(name)) score -= 50;
        if (isPrivate(ip)) score += 10;
        // 网卡已 up 只是加分项：部分机型上已连接的 wlan 仍会报 isUp() == false，
        // 当成硬条件会把唯一可用的地址过滤掉。
        if (up) score += 5;
        return score;
    }

    /**
     * 虚拟网卡：VPN 隧道、热点、容器网络。手机通常连不到这些地址。
     */
    private static boolean isVirtual(String name) {
        if (name == null) return false;
        return name.startsWith("tun") || name.startsWith("ppp") || name.startsWith("vpn")
                || name.startsWith("rmnet") || name.startsWith("dummy") || name.startsWith("teql")
                || name.startsWith("ifb") || name.startsWith("veth") || name.startsWith("gre")
                || name.startsWith("sit") || name.startsWith("ip6tnl") || name.startsWith("ap");
    }

    private static boolean isPrivate(String ip) {
        if (ip.startsWith("10.")) return true;
        if (ip.startsWith("192.168.")) return true;
        if (!ip.startsWith("172.")) return false;
        try {
            int second = Integer.parseInt(ip.substring(4, ip.indexOf('.', 4)));
            return second >= 16 && second <= 31;
        } catch (Exception e) {
            return false;
        }
    }
}

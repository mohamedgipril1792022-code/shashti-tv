package com.shashti.tv;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

/**
 * بيخلّي الموبايل يلاقي التلفزيون لوحده على نفس الواي فاي، من غير ما حد يكتب IP:
 * 1) بيرد على أي بث UDP على المنفذ 47823 — الموبايل يبعت "SAJO؟" والتلفزيون يرد بعنوانه ورقمه.
 * 2) وبيسجّل نفسه في mDNS كخدمة _sajo._tcp عشان أي تطبيق يستخدم الاكتشاف القياسي.
 */
final class RemoteBeacon {

    static final int PORT = 47823;

    private DatagramSocket sock;
    private Thread th;
    private volatile boolean on;
    private NsdManager nsd;
    private NsdManager.RegistrationListener reg;

    void start(Context c, final int httpPort, final String pin, final String ip, final String name) {
        stop();
        on = true;
        final String reply = "{\"sajo\":1,\"port\":" + httpPort + ",\"pin\":\"" + pin + "\",\"ip\":\"" + ip
                + "\",\"name\":\"" + name + "\"}";
        try {
            sock = new DatagramSocket(null);
            sock.setReuseAddress(true);
            sock.setBroadcast(true);
            sock.bind(new InetSocketAddress(PORT));
            th = new Thread(new Runnable() {
                @Override public void run() {
                    byte[] buf = new byte[512];
                    while (on) {
                        try {
                            DatagramPacket p = new DatagramPacket(buf, buf.length);
                            sock.receive(p);
                            String s = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8).trim();
                            if (!s.toUpperCase().startsWith("SAJO")) continue;
                            byte[] out = ("SAJO " + reply).getBytes(StandardCharsets.UTF_8);
                            sock.send(new DatagramPacket(out, out.length, p.getAddress(), p.getPort()));
                        } catch (Exception e) {
                            if (!on) return;
                        }
                    }
                }
            }, "sajo-beacon");
            th.setDaemon(true);
            th.start();
        } catch (Exception e) {
            sock = null;
        }
        try {
            nsd = (NsdManager) c.getSystemService(Context.NSD_SERVICE);
            if (nsd == null) return;
            NsdServiceInfo info = new NsdServiceInfo();
            info.setServiceName("Sajo TV " + (pin.length() >= 4 ? pin.substring(pin.length() - 4) : pin));
            info.setServiceType("_sajo._tcp.");
            info.setPort(httpPort);
            info.setAttribute("pin", pin);
            info.setAttribute("name", name);
            reg = new NsdManager.RegistrationListener() {
                @Override public void onServiceRegistered(NsdServiceInfo i) { }
                @Override public void onRegistrationFailed(NsdServiceInfo i, int err) { }
                @Override public void onServiceUnregistered(NsdServiceInfo i) { }
                @Override public void onUnregistrationFailed(NsdServiceInfo i, int err) { }
            };
            nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, reg);
        } catch (Exception ignored) { }
    }

    void stop() {
        on = false;
        try { if (sock != null) sock.close(); } catch (Exception ignored) { }
        sock = null;
        try { if (nsd != null && reg != null) nsd.unregisterService(reg); } catch (Exception ignored) { }
        nsd = null;
        reg = null;
    }
}

package com.vinaykpro.ludoking;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/**
 * Tiny web server so a second phone on the same Wi-Fi/hotspot can set the dice.
 * Open http://PHONE-IP:8080 on the other phone and tap a number (0 = Random).
 */
public class RemoteDice {
    public interface Callback { void onDice(int n); }

    public static final int PORT = 8080;
    private static volatile Callback callback;
    private static boolean running = false;

    private static final String PAGE =
        "<!doctype html><meta name=viewport content='width=device-width,initial-scale=1'>"
        + "<title>Dice Remote</title>"
        + "<style>body{font-family:sans-serif;text-align:center;background:#111;color:#fff;margin:0;padding:16px}"
        + "h2{margin:8px}#s{font-size:22px;margin:14px}"
        + ".g{display:grid;grid-template-columns:1fr 1fr 1fr;gap:12px}"
        + "button{font-size:48px;padding:22px 0;border:0;border-radius:16px;background:#3a7bd5;color:#fff}"
        + ".r{grid-column:1/4;font-size:22px;padding:18px;background:#555}</style>"
        + "<h2>Dice Remote</h2><div id=s>Tap a number</div><div class=g>"
        + "<button onclick=d(1)>1</button><button onclick=d(2)>2</button><button onclick=d(3)>3</button>"
        + "<button onclick=d(4)>4</button><button onclick=d(5)>5</button><button onclick=d(6)>6</button>"
        + "<button class=r onclick=d(0)>Random</button></div>"
        + "<script>function d(n){var s=document.getElementById('s');"
        + "fetch('/d/'+n).then(function(r){return r.text()}).then(function(){"
        + "s.textContent=n?'Dice set to '+n:'Random'}).catch(function(){s.textContent='Not connected'})}</script>";

    public static synchronized void start(Callback cb) {
        callback = cb;
        if (running) return;
        running = true;
        Thread t = new Thread(new Runnable() {
            @Override public void run() {
                try (ServerSocket ss = new ServerSocket(PORT)) {
                    while (true) {
                        final Socket s = ss.accept();
                        new Thread(new Runnable() {
                            @Override public void run() { handle(s); }
                        }).start();
                    }
                } catch (Exception e) {
                    synchronized (RemoteDice.class) { running = false; }
                }
            }
        }, "remote-dice");
        t.setDaemon(true);
        t.start();
    }

    private static void handle(Socket s) {
        try {
            s.setSoTimeout(3000);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String line = in.readLine();               // e.g. "GET /d/6 HTTP/1.1"
            String[] p = line == null ? new String[0] : line.split(" ");
            String path = p.length > 1 ? p[1] : "/";
            int code = 200;
            String type = "text/plain", body = "ok";
            if (path.matches("/d/[0-6]")) {
                int n = path.charAt(3) - '0';
                Callback cb = callback;
                if (cb != null) cb.onDice(n);
            } else if (path.equals("/") || path.startsWith("/?")) {
                type = "text/html";
                body = PAGE;
            } else {
                code = 404;
                body = "not found";
            }
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            String head = "HTTP/1.1 " + code + (code == 200 ? " OK" : " Not Found") + "\r\n"
                + "Content-Type: " + type + "; charset=utf-8\r\n"
                + "Content-Length: " + b.length + "\r\n"
                + "Cache-Control: no-store\r\nConnection: close\r\n\r\n";
            OutputStream out = s.getOutputStream();
            out.write(head.getBytes(StandardCharsets.UTF_8));
            out.write(b);
            out.flush();
        } catch (Exception ignored) {
        } finally {
            try { s.close(); } catch (Exception ignored) {}
        }
    }

    /** This phone's Wi-Fi / hotspot address, e.g. 192.168.1.5 */
    public static String ip() {
        String fallback = null;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof Inet4Address && !a.isLoopbackAddress() && a.isSiteLocalAddress()) {
                        String n = ni.getName();
                        if (n.startsWith("wlan") || n.startsWith("ap") || n.startsWith("swlan")) return a.getHostAddress();
                        if (fallback == null) fallback = a.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {}
        return fallback == null ? "no-wifi" : fallback;
    }
}

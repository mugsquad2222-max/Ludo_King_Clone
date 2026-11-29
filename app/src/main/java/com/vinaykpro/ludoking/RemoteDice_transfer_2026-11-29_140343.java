package com.vinaykpro.ludoking;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Remote dice over the internet (no screen, no IP address).
 * The game listens quietly on a private ntfy.sh topic. On any other phone open
 *   https://ntfy.sh/$TOPIC/publish?message=6
 * and the next dice roll becomes 6 (message 0 = back to random).
 * Change TOPIC to your own secret text if you like; the topic works like a password.
 */
public class RemoteDice {
    public interface Callback { void onDice(int n); }

    static final String TOPIC = "ludo-ucq4pwsswyqv4u";
    static String base = "https://ntfy.sh/";   // package-private so it can be tested
    static long retryMs = 3000;

    private static final Pattern IS_MSG = Pattern.compile("\"event\"\\s*:\\s*\"message\"");
    private static final Pattern MSG = Pattern.compile("\"message\"\\s*:\\s*\"([^\"]*)\"");
    private static volatile Callback callback;
    private static boolean running = false;

    public static synchronized void start(Callback cb) {
        callback = cb;
        if (running) return;
        running = true;
        Thread t = new Thread(new Runnable() {
            @Override public void run() { loop(); }
        }, "remote-dice");
        t.setDaemon(true);
        t.start();
    }

    private static void loop() {
        while (true) {
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(base + TOPIC + "/json").openConnection();
                c.setConnectTimeout(10000);
                c.setReadTimeout(120000);   // ntfy sends a keepalive about every 45 s
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
                String line;
                while ((line = r.readLine()) != null) {
                    if (!IS_MSG.matcher(line).find()) continue;
                    Matcher m = MSG.matcher(line);
                    if (m.find()) handle(m.group(1).trim());
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.disconnect();
            }
            try { Thread.sleep(retryMs); } catch (InterruptedException e) { return; }
        }
    }

    private static void handle(String s) {
        if (s.matches("[0-6]")) {
            Callback cb = callback;
            if (cb != null) cb.onDice(s.charAt(0) - '0');
        }
    }
}

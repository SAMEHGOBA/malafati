package com.instinct.files;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/** Runs commands through `su -c` on a rooted device. Never used when root is unavailable. */
public class RootShell {
    private static int cached = -1; // -1 unknown, 0 no, 1 yes

    public static String q(String path) {
        return "'" + path.replace("'", "'\\''") + "'";
    }

    public static boolean available() {
        if (cached >= 0) return cached == 1;
        String out = exec("id", 12000);
        cached = (out != null && out.contains("uid=0")) ? 1 : 0;
        return cached == 1;
    }

    public static void reset() { cached = -1; }

    /** Returns the combined output, or null when the shell could not be started. */
    public static String exec(String cmd, int timeoutMs) {
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start();
            final Process fp = p;
            Thread killer = new Thread(new Runnable() {
                @Override public void run() {
                    try { Thread.sleep(20000); } catch (InterruptedException ignored) { return; }
                    try { fp.destroy(); } catch (Throwable ignored) { }
                }
            });
            killer.setDaemon(true);
            killer.start();

            StringBuilder sb = new StringBuilder();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));
            String line;
            long start = System.currentTimeMillis();
            while ((line = r.readLine()) != null) {
                sb.append(line).append('\n');
                if (System.currentTimeMillis() - start > timeoutMs) { p.destroy(); break; }
            }
            try { p.waitFor(); } catch (InterruptedException ignored) { }
            return sb.toString();
        } catch (Throwable t) {
            return null;
        } finally {
            if (p != null) { try { p.destroy(); } catch (Throwable ignored) { } }
        }
    }

    public static boolean ok(String cmd) {
        String out = exec(cmd, 15000);
        return out != null && !out.contains("Permission denied") && !out.contains("No such file")
                && !out.contains("Operation not permitted") && !out.contains("Read-only file system");
    }
}

package dev.profit.dashboard;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.ptr.IntByReference;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Spotify "Now Playing" card for Spotify on this PC. No login, no account, works with free Spotify. Windows only.
 *
 * Reads the Spotify window title ("Artist - Song"). Nothing else runs; no scripts, no internet.
 *
 * Read only: nothing here controls Spotify, and nothing touches Minecraft, your account, or the server.
 */
final class Spotify {
    private Spotify() { }

    static final int W = 190, H = 58;
    private static final int GREEN = 0xFF1DB954, GRAY = 0xFF9AA0A6;
    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");

    // what's playing (written by background threads, read when drawing)
    private static volatile String title = null, artist = "";
    private static volatile boolean running = false;      // Spotify is open
    private static volatile boolean playing = false;
    private static Thread windowThread;

    static synchronized void start() {
        if (!WINDOWS) return;
        if (windowThread == null || !windowThread.isAlive()) {
            windowThread = new Thread(Spotify::windowLoop, "Spotify window");
            windowThread.setDaemon(true);
            windowThread.start();
        }
    }

    // ---------- Spotify window title (song + artist) ----------

    private static void windowLoop() {
        while (true) {
            try {
                Thread.sleep(1000L);
                if (Settings.S.spotifyShow) readWindow();
            } catch (InterruptedException e) {
                return;
            } catch (Throwable ignored) { }
        }
    }

    private static void readWindow() {
        String[] found = {null};
        User32.INSTANCE.EnumWindows((hwnd, data) -> {
            int len = User32.INSTANCE.GetWindowTextLength(hwnd);
            if (len <= 0) return true;
            IntByReference pid = new IntByReference();
            User32.INSTANCE.GetWindowThreadProcessId(hwnd, pid);
            boolean isSpotify = ProcessHandle.of(pid.getValue())
                    .flatMap(p -> p.info().command())
                    .map(c -> c.toLowerCase(Locale.ROOT).endsWith("spotify.exe"))
                    .orElse(false);
            if (!isSpotify) return true;
            char[] buf = new char[len + 1];
            User32.INSTANCE.GetWindowText(hwnd, buf, buf.length);
            String t = Native.toString(buf).trim();
            if (t.isEmpty() || t.equals("Default IME") || t.equals("MSCTFIME UI")) return true;
            found[0] = t;
            return !t.contains(" - ");
        }, null);
        String t = found[0];
        running = t != null;
        int dash = t == null ? -1 : t.indexOf(" - ");
        if (dash > 0) {
            artist = t.substring(0, dash);
            title = t.substring(dash + 3);
            playing = true;
        } else {
            title = null;
        }
    }

    // ---------- drawing ----------

    static OverlayGeometry.Box bounds(Minecraft mc) {
        float f = Settings.S.spotifySize;
        return new OverlayGeometry.Box(Settings.S.spotifyX, Settings.S.spotifyY, Math.round(W * f), Math.round(H * f));
    }

    static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!Settings.S.spotifyShow || mc.options.hideGui || mc.player == null) return;
        draw(g, mc.font, Settings.S.spotifyX, Settings.S.spotifyY, Settings.S.spotifySize);
    }

    static void draw(GuiGraphicsExtractor g, Font font, int x, int y, float f) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(f, f);
        box(g, W, H);
        Fonts.draw(g, font, "Spotify", 8, 7, GREEN, 0.7f, true);
        String t = title;
        String state = t != null ? (playing ? "PLAYING" : "PAUSED") : running ? "PAUSED" : "";
        if (!state.isEmpty()) Fonts.draw(g, font, state, W - 8 - Fonts.width(font, state, 0.6f, true), 8, playing && t != null ? GREEN : GRAY, 0.6f, true);
        if (t == null) {
            String msg = !WINDOWS ? "Only works on Windows" : running ? "Paused" : "Open Spotify on this PC";
            Fonts.draw(g, font, msg, 8, 24, GRAY, 0.75f, false);
            g.pose().popMatrix();
            return;
        }
        Fonts.draw(g, font, fit(font, t, W - 16, 1.05f, true), 8, 18, 0xFFFFFFFF, 1.05f, true);
        Fonts.draw(g, font, fit(font, artist, W - 16, 0.75f, false), 8, 31, GRAY, 0.75f, false);
        int bw = W - 16;
        g.fill(8, 42, 8 + bw, 44, 0xFF2A2F36);
        String np = "NOW PLAYING";
        Fonts.draw(g, font, np, W - 8 - Fonts.width(font, np, 0.55f, false), 48, GRAY, 0.55f, false);
        g.pose().popMatrix();
    }

    /** Dark rounded box, with the Spotify outline color if one is picked. */
    private static void box(GuiGraphicsExtractor g, int w, int h) {
        int border = Panels.spotifyBorderColor();
        if (border != 0) {
            OverviewScreen.round(g, -1, -1, w + 2, h + 2, 7, border);
            OverviewScreen.round(g, 0, 0, w, h, 6, 0xFF0E1116);
        } else {
            OverviewScreen.round(g, 0, 0, w, h, 6, 0xEB0E1116);
        }
    }

    private static String fit(Font font, String s, int max, float scale, boolean bold) {
        if (Fonts.width(font, s, scale, bold) <= max) return s;
        while (!s.isEmpty() && Fonts.width(font, s + "…", scale, bold) > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

}
}

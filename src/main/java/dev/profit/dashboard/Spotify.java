package dev.profit.dashboard;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.ptr.IntByReference;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Spotify "Now Playing" card. Reads the song from the Spotify window title on this PC
 * ("Artist - Song" while playing, "Spotify ..." while paused). No login, no internet, no account.
 * Works with free Spotify. Windows only. Nothing here touches Minecraft, your account, or the server.
 */
final class Spotify {
    private Spotify() { }

    static final int W = 190, H = 44;
    private static final int GREEN = 0xFF1DB954, GRAY = 0xFF9AA0A6;
    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");

    // what's playing (written by the background thread, read when drawing)
    private static volatile String title = null, artist = "";
    private static volatile String lastTitle = null;
    private static volatile boolean running = false;   // Spotify is open
    // song timer for lyrics: starts when a new song starts, pauses when Spotify is paused
    private static volatile long playedMs = 0, resumedAt = 0;
    private static Thread poller;

    /** Checks the Spotify window once a second, only while the card is on. */
    static synchronized void start() {
        if (!WINDOWS || (poller != null && poller.isAlive())) return;
        poller = new Thread(() -> {
            while (true) {
                try {
                    if (Settings.S.spotifyShow) read();
                    Thread.sleep(1000L);
                } catch (InterruptedException e) {
                    return;
                } catch (Throwable ignored) { }
            }
        }, "Spotify now playing");
        poller.setDaemon(true);
        poller.start();
    }

    private static void read() {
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
            return !t.contains(" - ");   // keep looking until we find the "Artist - Song" window
        }, null);
        String t = found[0];
        running = t != null;
        int dash = t == null ? -1 : t.indexOf(" - ");
        long now = System.currentTimeMillis();
        if (dash > 0) {
            String newArtist = t.substring(0, dash), newTitle = t.substring(dash + 3);
            if (!newTitle.equals(lastTitle) || !newArtist.equals(artist)) {
                // new song: restart the timer and look up lyrics
                lastTitle = newTitle;
                playedMs = 0;
                resumedAt = now;
                Lyrics.load(newArtist, newTitle);
            } else if (title == null) {
                resumedAt = now;   // resumed after pause
            }
            artist = newArtist;
            title = newTitle;
        } else {
            if (title != null) playedMs += now - resumedAt;   // just paused
            title = null;   // paused (title is just "Spotify ...") or not open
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
        if (Settings.S.lyricsShow && title != null) {
            long pos = playedMs + (System.currentTimeMillis() - resumedAt);
            String line = Lyrics.lineAt(pos);
            if (line != null && !line.isBlank()) drawLyric(g, mc.font, line);
        }
    }

    /** One lyric line in a small pill right under the card. */
    private static void drawLyric(GuiGraphicsExtractor g, Font font, String line) {
        float f = Settings.S.spotifySize;
        g.pose().pushMatrix();
        g.pose().translate(Settings.S.spotifyX, Settings.S.spotifyY + Math.round((H + 4) * f));
        g.pose().scale(f, f);
        String s = fit(font, line, W - 16, 0.85f, true);
        OverviewScreen.round(g, 0, 0, W, 16, 6, 0xD90E1116);
        Fonts.draw(g, font, s, (W - Fonts.width(font, s, 0.85f, true)) / 2, 4, 0xFFFFFFFF, 0.85f, true);
        g.pose().popMatrix();
    }

    static void draw(GuiGraphicsExtractor g, Font font, int x, int y, float f) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(f, f);
        OverviewScreen.round(g, 0, 0, W, H, 6, 0xEB0E1116);
        Fonts.draw(g, font, "Spotify", 8, 7, GREEN, 0.7f, true);
        String t = title;
        String state = t != null ? "PLAYING" : running ? "PAUSED" : "";
        if (!state.isEmpty()) Fonts.draw(g, font, state, W - 8 - Fonts.width(font, state, 0.6f, true), 8, t != null ? GREEN : GRAY, 0.6f, true);
        if (t == null) {
            String msg = !WINDOWS ? "Only works on Windows" : running ? "Paused" : "Open Spotify on this PC";
            Fonts.draw(g, font, msg, 8, 22, GRAY, 0.75f, false);
        } else {
            Fonts.draw(g, font, fit(font, t, W - 16, 1.05f, true), 8, 18, 0xFFFFFFFF, 1.05f, true);
            Fonts.draw(g, font, fit(font, artist, W - 16, 0.75f, false), 8, 31, GRAY, 0.75f, false);
        }
        g.pose().popMatrix();
    }

    private static String fit(Font font, String s, int max, float scale, boolean bold) {
        if (Fonts.width(font, s, scale, bold) <= max) return s;
        while (!s.isEmpty() && Fonts.width(font, s + "…", scale, bold) > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }
}

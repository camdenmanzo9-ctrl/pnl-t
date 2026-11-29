package dev.profit.dashboard;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.ptr.IntByReference;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Spotify "Now Playing" card for Spotify on this PC. No login, no account, works with free Spotify. Windows only.
 *
 * Main source: Windows' own media info (the same thing the volume-key media popup shows), read by a
 * small hidden PowerShell script. That gives song, artist and the exact position in the song.
 * Backup: the Spotify window title ("Artist - Song"), if the media info isn't available.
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
    private static volatile boolean timed = false;        // true = exact position from Windows
    private static volatile long posMs = 0, posAt = 0, durationMs = 0;
    private static volatile long lastMedia = 0;           // last time Windows media info answered
    private static volatile String lastKey = null;

    private static Thread mediaThread, windowThread;
    private static volatile Process ps;

    /** Prints one line about Spotify about 3 times a second: S, status, position ms, updated-at ms, length ms, artist, title. */
    private static final String SCRIPT = String.join("\n",
            "$ErrorActionPreference = 'Stop'",
            "Add-Type -AssemblyName System.Runtime.WindowsRuntime",
            "$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]",
            "function Await($op, $type) { $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op)); $t.Wait(-1) | Out-Null; $t.Result }",
            "[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime] | Out-Null",
            "$mgr = Await ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]::RequestAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager])",
            "while ($true) {",
            "  try {",
            "    $s = $mgr.GetSessions() | Where-Object { $_.SourceAppUserModelId -like '*Spotify*' } | Select-Object -First 1",
            "    if ($s) {",
            "      $tl = $s.GetTimelineProperties(); $pb = $s.GetPlaybackInfo()",
            "      $p = Await ($s.TryGetMediaPropertiesAsync()) ([Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties])",
            "      $a = ($p.Artist -replace \"`t\", ' '); $n = ($p.Title -replace \"`t\", ' ')",
            "      [Console]::Out.WriteLine(\"S`t$($pb.PlaybackStatus)`t$([long]$tl.Position.TotalMilliseconds)`t$($tl.LastUpdatedTime.ToUnixTimeMilliseconds())`t$([long]$tl.EndTime.TotalMilliseconds)`t$a`t$n\")",
            "    } else { [Console]::Out.WriteLine('N') }",
            "  } catch { [Console]::Out.WriteLine('N') }",
            "  [Console]::Out.Flush(); Start-Sleep -Milliseconds 300",
            "}");

    static synchronized void start() {
        if (!WINDOWS) return;
        if (mediaThread == null || !mediaThread.isAlive()) {
            mediaThread = new Thread(Spotify::mediaLoop, "Spotify media info");
            mediaThread.setDaemon(true);
            mediaThread.start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> { Process p = ps; if (p != null) p.destroy(); }));
        }
        if (windowThread == null || !windowThread.isAlive()) {
            windowThread = new Thread(Spotify::windowLoop, "Spotify window");
            windowThread.setDaemon(true);
            windowThread.start();
        }
    }

    // ---------- main source: Windows media info ----------

    private static void mediaLoop() {
        while (true) {
            try {
                if (!Settings.S.spotifyShow) {
                    Thread.sleep(1000L);
                    continue;
                }
                String encoded = Base64.getEncoder().encodeToString(SCRIPT.getBytes(StandardCharsets.UTF_16LE));
                ps = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
                        "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded).redirectErrorStream(true).start();
                try (BufferedReader in = new BufferedReader(new InputStreamReader(ps.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = in.readLine()) != null) {
                        if (!Settings.S.spotifyShow) break;
                        handle(line.trim());
                    }
                }
                ps.destroy();
                Thread.sleep(3000L);   // script stopped: try again in a bit
            } catch (InterruptedException e) {
                return;
            } catch (Throwable t) {
                try { Thread.sleep(10000L); } catch (InterruptedException e) { return; }
            }
        }
    }

    private static void handle(String line) {
        if (line.equals("N")) {
            lastMedia = System.currentTimeMillis();
            running = false;
            title = null;
            return;
        }
        String[] p = line.split("\t", -1);
        if (p.length < 7 || !p[0].equals("S")) return;
        try {
            boolean isPlaying = p[1].equalsIgnoreCase("Playing");
            long pos = Long.parseLong(p[2]), updated = Long.parseLong(p[3]), end = Long.parseLong(p[4]);
            String a = p[5].trim(), n = p[6].trim();
            lastMedia = System.currentTimeMillis();
            running = true;
            if (n.isEmpty()) {   // ads or nothing loaded
                title = null;
                return;
            }
            String key = a + "\u0000" + n;
            if (!key.equals(lastKey)) {
                lastKey = key;
                Lyrics.load(a, n);
            }
            artist = a;
            title = n;
            playing = isPlaying;
            posMs = pos;
            posAt = updated > 0 ? updated : System.currentTimeMillis();
            durationMs = end;
            timed = true;
        } catch (NumberFormatException ignored) { }
    }

    /** Where the song is right now (exact when Windows media info is working). */
    static long position() {
        long p = playing ? posMs + (System.currentTimeMillis() - posAt) : posMs;
        return durationMs > 0 ? Math.max(0, Math.min(durationMs, p)) : Math.max(0, p);
    }

    // ---------- backup: Spotify window title (song + artist only) ----------

    private static void windowLoop() {
        while (true) {
            try {
                Thread.sleep(1000L);
                if (Settings.S.spotifyShow && System.currentTimeMillis() - lastMedia > 5000L) readWindow();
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
        timed = false;   // no position from the window title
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
        int h = H + 4 + 16;   // card + lyrics bar move together
        return new OverlayGeometry.Box(Settings.S.spotifyX, Settings.S.spotifyY, Math.round(W * f), Math.round(h * f));
    }

    static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!Settings.S.spotifyShow || mc.options.hideGui || mc.player == null) return;
        draw(g, mc.font, Settings.S.spotifyX, Settings.S.spotifyY, Settings.S.spotifySize);
        // lyrics only when we know exactly where the song is
        String line = title != null && timed ? Lyrics.lineAt(position()) : null;
        boolean editing = mc.screen instanceof OverlayEditorScreen;
        if (line != null && !line.isBlank()) drawLyric(g, mc.font, line);
        else if (editing) drawLyric(g, mc.font, "\u266a Lyrics show here \u266a");   // so you can see where it goes while moving it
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
        if (timed && durationMs > 0) {
            long pos = position();
            int fill = (int) (bw * Math.min(1.0, (double) pos / durationMs));
            if (fill > 0) g.fill(8, 42, 8 + fill, 44, GREEN);
            Fonts.draw(g, font, time(pos) + " / " + time(durationMs), 8, 48, GRAY, 0.55f, false);
        }
        String np = "NOW PLAYING";
        Fonts.draw(g, font, np, W - 8 - Fonts.width(font, np, 0.55f, false), 48, GRAY, 0.55f, false);
        g.pose().popMatrix();
    }

    /** One lyric line in a small pill right under the card. */
    private static void drawLyric(GuiGraphicsExtractor g, Font font, String line) {
        float f = Settings.S.spotifySize;
        g.pose().pushMatrix();
        g.pose().translate(Settings.S.spotifyX, Settings.S.spotifyY + Math.round((H + 4) * f));
        g.pose().scale(f, f);
        String s = fit(font, line, W - 16, 0.85f, true);
        box(g, W, 16);
        Fonts.draw(g, font, s, (W - Fonts.width(font, s, 0.85f, true)) / 2, 4, 0xFFFFFFFF, 0.85f, true);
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

    private static String time(long ms) {
        long sec = Math.max(0, ms / 1000L);
        return String.format(Locale.ROOT, "%d:%02d", sec / 60L, sec % 60L);
    }
}

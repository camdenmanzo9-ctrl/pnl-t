package dev.profit.dashboard;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.User32;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.sun.jna.ptr.IntByReference;
import java.io.InputStream;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Spotify "Now Playing" card for Spotify on this PC. No login, no account, works with free Spotify. Windows only.
 *
 * Reads the Spotify window title ("Artist - Song"). The song's length is looked up on lrclib.net and the album
 * cover on Apple's public iTunes search (free public sites; only the song name and artist are sent, no login). Time played is counted by the mod:
 * it starts when the song changes and pauses while Spotify is paused. No scripts run.
 *
 * Read only: nothing here controls Spotify, and nothing touches Minecraft, your account, or the server.
 */
final class Spotify {
    private Spotify() { }

    static final int W = 206, H = 58;   // cover on the left, song + buttons + bar on the right
    private static final int ART = 46;
    private static final int GREEN = 0xFF1DB954, GRAY = 0xFF9AA0A6;
    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");

    // what's playing (written by background threads, read when drawing)
    private static volatile String title = null, artist = "";
    private static volatile boolean running = false;      // Spotify is open
    private static volatile boolean playing = false;
    private static Thread windowThread;

    // timing: counted by the mod from when the song started
    private static volatile String songKey = null;
    private static volatile long elapsedMs = 0, lastTick = 0;
    private static volatile long lengthMs = 0;            // 0 = not known (yet)
    // album cover: downloaded in the background, turned into a texture on the render thread
    private static final Identifier ART_ID = Identifier.fromNamespaceAndPath("bettors_dashboard", "spotify_cover");
    private static volatile NativeImage pendingArt = null;
    private static volatile boolean hasArt = false;
    private static DynamicTexture artTex;
    private static int artSize = 0;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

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
        long now = System.currentTimeMillis();
        if (dash > 0) {
            artist = t.substring(0, dash);
            title = t.substring(dash + 3);
            playing = true;
            String key = artist + "\u0000" + title;
            if (!key.equals(songKey)) {   // new song: start the timer from 0 and look up its length
                songKey = key;
                elapsedMs = 0;
                lengthMs = 0;
                String a = artist, s = title;
                hasArt = false;
                Thread lookup = new Thread(() -> { lookUpLength(key, a, s); lookUpCover(key, a, s); }, "Spotify song info");
                lookup.setDaemon(true);
                lookup.start();
            } else if (lastTick > 0) {
                elapsedMs += Math.min(3000L, now - lastTick);
            }
            lastTick = now;
        } else {
            playing = false;  // paused (Spotify shows its own name as the title): keep the last song on the card
            if (!running) title = null;
            lastTick = 0;     // the timer stops
        }
    }

    /** Song length from lrclib.net (exact match first, then search). Only the song name and artist are sent. */
    private static void lookUpLength(String key, String artist, String title) {
        try {
            HttpResponse<String> r = get("https://lrclib.net/api/get?artist_name=" + enc(artist) + "&track_name=" + enc(title));
            double sec = 0;
            if (r.statusCode() == 200) sec = seconds(JsonParser.parseString(r.body()));
            if (sec <= 0) {
                r = get("https://lrclib.net/api/search?q=" + enc(artist + " " + title));
                if (r.statusCode() == 200) {
                    JsonElement e = JsonParser.parseString(r.body());
                    if (e.isJsonArray() && ((JsonArray) e).size() > 0) sec = seconds(((JsonArray) e).get(0));
                }
            }
            if (sec > 0 && key.equals(songKey)) lengthMs = (long) (sec * 1000);
        } catch (Throwable ignored) { }
    }

    /** Album cover from Apple's public iTunes search (64x64). Only the song name and artist are sent. */
    private static void lookUpCover(String key, String artist, String title) {
        try {
            HttpResponse<String> r = get("https://itunes.apple.com/search?entity=song&limit=1&term=" + enc(artist + " " + title));
            if (r.statusCode() != 200) return;
            JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
            JsonArray res = o.getAsJsonArray("results");
            if (res == null || res.size() == 0) return;
            JsonObject song = res.get(0).getAsJsonObject();
            if (!song.has("artworkUrl100")) return;
            String url = song.get("artworkUrl100").getAsString().replace("100x100bb.jpg", "300x300bb.png");
            HttpResponse<InputStream> img = HTTP.send(HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "DonutGambleTracker (Minecraft mod)")
                    .timeout(Duration.ofSeconds(10)).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            if (img.statusCode() != 200) return;
            NativeImage src;
            try (InputStream in = img.body()) { src = NativeImage.read(in); }
            if (!key.equals(songKey)) { src.close(); return; }
            NativeImage old = pendingArt;
            pendingArt = src;
            if (old != null) old.close();
        } catch (Throwable ignored) { }
    }

    /** Render thread: copy a freshly downloaded cover into the 64x64 texture. */
    private static void uploadArt() {
        NativeImage src = pendingArt;
        if (src == null) return;
        pendingArt = null;
        try {
            Minecraft mc = Minecraft.getInstance();
            int n = Math.max(32, Math.min(256, Math.round(ART * Settings.S.spotifySize) * Math.max(1, mc.getWindow().getGuiScale())));   // real screen pixels
            if (artTex == null || artSize != n) {
                if (artTex != null) mc.getTextureManager().release(ART_ID);
                artTex = new DynamicTexture("Spotify cover", n, n, true);
                mc.getTextureManager().register(ART_ID, artTex);
                artSize = n;
            }
            NativeImage dst = artTex.getPixels();
            int sw = src.getWidth(), sh = src.getHeight();
            for (int y = 0; y < n; y++) {
                int y0 = y * sh / n, y1 = Math.max(y0 + 1, (y + 1) * sh / n);
                for (int x = 0; x < n; x++) {   // average the source pixels under each target pixel (smooth, not blocky)
                    int x0 = x * sw / n, x1 = Math.max(x0 + 1, (x + 1) * sw / n);
                    long a = 0, b = 0, c = 0, cnt = 0;
                    for (int yy = y0; yy < y1; yy++) for (int xx = x0; xx < x1; xx++) {
                        int p = src.getPixel(xx, yy);
                        a += (p >> 16) & 255; b += (p >> 8) & 255; c += p & 255; cnt++;
                    }
                    dst.setPixel(x, y, 0xFF000000 | (int) (a / cnt) << 16 | (int) (b / cnt) << 8 | (int) (c / cnt));
                }
            }
            artTex.upload();
            hasArt = true;
        } catch (Throwable ignored) {
        } finally {
            src.close();
        }
    }

    private static double seconds(JsonElement e) {
        if (!e.isJsonObject()) return 0;
        JsonObject o = e.getAsJsonObject();
        return o.has("duration") && !o.get("duration").isJsonNull() ? o.get("duration").getAsDouble() : 0;
    }

    private static HttpResponse<String> get(String url) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create(url)).header("User-Agent", "DonutGambleTracker (Minecraft mod)")
                .timeout(Duration.ofSeconds(10)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String time(long ms) {
        long s = Math.max(0, ms / 1000);
        return (s / 60) + ":" + String.format(Locale.ROOT, "%02d", s % 60);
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
        uploadArt();
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(f, f);
        box(g, W, H);
        String t = title;
        if (t == null) {
            String msg = !WINDOWS ? "Only works on Windows" : "Open Spotify on this PC";
            Fonts.draw(g, font, msg, 10, 25, GRAY, 0.75f, false);
            g.pose().popMatrix();
            return;
        }
        // cover
        int ax = 6, ay = 6;
        if (hasArt) {
            g.pose().pushMatrix();
            g.pose().translate(ax, ay);
            g.pose().scale((float) ART / artSize, (float) ART / artSize);
            g.blit(RenderPipelines.GUI_TEXTURED, ART_ID, 0, 0, 0f, 0f, artSize, artSize, artSize, artSize);
            g.pose().popMatrix();
        } else {
            OverviewScreen.round(g, ax, ay, ART, ART, 5, 0xFF1C222B);
            Fonts.draw(g, font, "\u266a", ax + ART / 2 - 5, ay + ART / 2 - 8, GRAY, 1.6f, true);
        }
        int tx = ax + ART + 9;
        int right = W - 8;
        // top line: SPOTIFY ... PLAYING / PAUSED
        Fonts.draw(g, font, "SPOTIFY", tx, 7, GRAY, 0.5f, true);
        String state = playing ? "PLAYING" : "PAUSED";
        Fonts.draw(g, font, state, right - Fonts.width(font, state, 0.5f, true), 7, playing ? GREEN : GRAY, 0.5f, true);
        // round buttons (show play state; the card itself can't be clicked while you play)
        int bx2 = right - 15, bx1 = bx2 - 19, by = 17;
        OverviewScreen.round(g, bx1, by, 15, 15, 7, 0xFF6EE7A0);
        OverviewScreen.round(g, bx2, by, 15, 15, 7, 0xFF6EE7A0);
        int ink = 0xFF0E1116;
        if (playing) {   // pause bars
            g.fill(bx1 + 5, by + 4, bx1 + 7, by + 11, ink);
            g.fill(bx1 + 8, by + 4, bx1 + 10, by + 11, ink);
        } else {         // play triangle
            for (int i = 0; i < 4; i++) g.fill(bx1 + 6, by + 4 + i, bx1 + 7 + i, by + 5 + i, ink);
            for (int i = 0; i < 3; i++) g.fill(bx1 + 6, by + 8 + i, bx1 + 9 - i, by + 9 + i, ink);
        }
        for (int i = 0; i < 3; i++) g.fill(bx2 + 4, by + 4 + i, bx2 + 5 + i, by + 5 + i, ink);   // skip: triangle + bar
        for (int i = 0; i < 3; i++) g.fill(bx2 + 4, by + 7 + i, bx2 + 7 - i, by + 8 + i, ink);
        g.fill(bx2 + 9, by + 4, bx2 + 11, by + 11, ink);
        // song + artist
        int textMax = bx1 - 6 - tx;
        Fonts.draw(g, font, fit(font, t, textMax, 1.0f, true), tx, 16, 0xFFFFFFFF, 1.0f, true);
        Fonts.draw(g, font, fit(font, artist, textMax, 0.72f, false), tx, 28, GRAY, 0.72f, false);
        // progress bar with a knob
        int barY = 40, bw = right - tx;
        g.fill(tx, barY, tx + bw, barY + 2, 0xFF2A2F36);
        long pos = elapsedMs + (lastTick > 0 ? Math.min(3000L, System.currentTimeMillis() - lastTick) : 0);   // smooth between checks
        long len = lengthMs;
        if (len > 0) {
            pos = Math.min(pos, len);
            int fill = (int) (bw * (double) pos / len);
            if (fill > 0) g.fill(tx, barY, tx + fill, barY + 2, 0xFFE6E9EF);
            OverviewScreen.round(g, tx + fill - 2, barY - 1, 5, 5, 2, 0xFFFFFFFF);
            String left = "-" + time(len - pos);
            Fonts.draw(g, font, time(pos), tx, barY + 6, GRAY, 0.55f, false);
            Fonts.draw(g, font, left, right - Fonts.width(font, left, 0.55f, false), barY + 6, GRAY, 0.55f, false);
        } else {
            Fonts.draw(g, font, time(pos), tx, barY + 6, GRAY, 0.55f, false);
        }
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

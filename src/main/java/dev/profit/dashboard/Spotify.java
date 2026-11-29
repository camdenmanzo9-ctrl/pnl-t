package dev.profit.dashboard;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/**
 * Spotify "Now Playing" card. Only talks to Spotify (accounts.spotify.com / api.spotify.com) to ask
 * what song is playing. Login happens on Spotify's own page in your browser (PKCE: no password or
 * secret in the mod). Nothing here touches Minecraft, your Minecraft account, or the server.
 */
final class Spotify {
    private Spotify() { }

    static final int PORT = 43821;
    static final String REDIRECT = "http://127.0.0.1:" + PORT + "/callback";
    private static final String SCOPES = "user-read-currently-playing user-read-playback-state";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();

    static final int W = 190, H = 58;
    private static final int GREEN = 0xFF1DB954, GRAY = 0xFF9AA0A6;

    // what's playing (written by the background thread, read when drawing)
    private static volatile String title = null, artist = "";
    private static volatile boolean playing = false;
    private static volatile long progressMs = 0, durationMs = 0, fetchedAt = 0;
    private static volatile String status = "";

    private static volatile String accessToken = null;
    private static volatile long accessExpires = 0;
    private static Thread poller;

    // ---------- login ----------

    /** Opens Spotify's login page and waits for it to send you back. */
    static String login() {
        String id = Settings.S.spotifyClientId.trim();
        if (id.isEmpty()) return "First type /spotify id <your Client ID>";
        try {
            byte[] raw = new byte[48];
            new SecureRandom().nextBytes(raw);
            String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
            String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
            String url = "https://accounts.spotify.com/authorize?response_type=code"
                    + "&client_id=" + enc(id)
                    + "&redirect_uri=" + enc(REDIRECT)
                    + "&scope=" + enc(SCOPES)
                    + "&code_challenge_method=S256&code_challenge=" + challenge;
            Thread t = new Thread(() -> waitForCode(id, verifier), "Spotify login");
            t.setDaemon(true);
            t.start();
            Util.getPlatform().openUri(url);
            return "Your browser opened Spotify. Log in and press Agree.";
        } catch (Exception e) {
            return "Could not start Spotify login: " + e.getMessage();
        }
    }

    /** Tiny one-time page on your own computer (127.0.0.1 only) that catches Spotify's reply. */
    private static void waitForCode(String id, String verifier) {
        try (ServerSocket server = new ServerSocket(PORT, 1, InetAddress.getByName("127.0.0.1"))) {
            server.setSoTimeout(180_000);
            try (Socket s = server.accept()) {
                BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                String line = in.readLine();   // GET /callback?code=... HTTP/1.1
                String code = null;
                if (line != null && line.contains("?")) {
                    String q = line.split(" ")[1];
                    q = q.substring(q.indexOf('?') + 1);
                    for (String part : q.split("&")) {
                        if (part.startsWith("code=")) code = URLDecoder.decode(part.substring(5), StandardCharsets.UTF_8);
                    }
                }
                String page = code != null ? "Spotify is connected. You can close this tab and go back to Minecraft."
                        : "Spotify login was cancelled. Type /spotify login to try again.";
                byte[] body = ("<html><body style='font-family:sans-serif;background:#111;color:#eee;padding:40px'>" + page + "</body></html>")
                        .getBytes(StandardCharsets.UTF_8);
                OutputStream out = s.getOutputStream();
                out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + body.length
                        + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                out.write(body);
                out.flush();
                if (code == null) return;
                JsonObject tok = token("grant_type=authorization_code&code=" + enc(code) + "&redirect_uri=" + enc(REDIRECT)
                        + "&client_id=" + enc(id) + "&code_verifier=" + enc(verifier));
                if (tok == null) {
                    status = "Spotify login failed";
                    return;
                }
                Minecraft.getInstance().execute(() -> {
                    Settings.S.spotifyShow = true;
                    Settings.save();
                });
                status = "";
                start();
            }
        } catch (Exception e) {
            status = "Spotify login timed out";
        }
    }

    static void logout() {
        Settings.S.spotifyRefresh = "";
        Settings.save();
        accessToken = null;
        title = null;
    }

    /** Asks Spotify for a token and saves the new refresh token. Returns null on failure. */
    private static JsonObject token(String form) {
        try {
            HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create("https://accounts.spotify.com/api/token"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 200) return null;
            JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
            accessToken = o.get("access_token").getAsString();
            accessExpires = System.currentTimeMillis() + o.get("expires_in").getAsLong() * 1000L - 30_000L;
            if (o.has("refresh_token")) {
                String refresh = o.get("refresh_token").getAsString();
                Settings.S.spotifyRefresh = refresh;
                Minecraft.getInstance().execute(Settings::save);
            }
            return o;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean ensureToken() {
        if (accessToken != null && System.currentTimeMillis() < accessExpires) return true;
        String refresh = Settings.S.spotifyRefresh;
        if (refresh == null || refresh.isEmpty()) return false;
        return token("grant_type=refresh_token&refresh_token=" + enc(refresh) + "&client_id=" + enc(Settings.S.spotifyClientId.trim())) != null;
    }

    // ---------- polling ----------

    /** Asks Spotify every 2 seconds, only while the card is on and you're logged in. */
    static synchronized void start() {
        if (poller != null && poller.isAlive()) return;
        poller = new Thread(() -> {
            while (true) {
                try {
                    if (Settings.S.spotifyShow && !Settings.S.spotifyRefresh.isEmpty()) poll();
                    Thread.sleep(2000L);
                } catch (InterruptedException e) {
                    return;
                } catch (Exception ignored) { }
            }
        }, "Spotify now playing");
        poller.setDaemon(true);
        poller.start();
    }

    private static void poll() throws Exception {
        if (!ensureToken()) {
            status = "Type /spotify login";
            return;
        }
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create("https://api.spotify.com/v1/me/player/currently-playing"))
                .header("Authorization", "Bearer " + accessToken).GET().build(), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() == 401) {
            accessToken = null;
            return;
        }
        if (r.statusCode() == 204 || r.body() == null || r.body().isBlank()) {
            title = null;
            status = "";
            return;
        }
        if (r.statusCode() != 200) return;
        JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
        if (!o.has("item") || o.get("item").isJsonNull()) {
            title = null;
            return;
        }
        JsonObject item = o.getAsJsonObject("item");
        StringBuilder who = new StringBuilder();
        if (item.has("artists")) {
            JsonArray a = item.getAsJsonArray("artists");
            for (int i = 0; i < a.size(); i++) {
                if (i > 0) who.append(", ");
                who.append(a.get(i).getAsJsonObject().get("name").getAsString());
            }
        } else if (item.has("show")) {
            who.append(item.getAsJsonObject("show").get("name").getAsString());   // podcasts
        }
        artist = who.toString();
        durationMs = item.has("duration_ms") ? item.get("duration_ms").getAsLong() : 0;
        progressMs = o.has("progress_ms") && !o.get("progress_ms").isJsonNull() ? o.get("progress_ms").getAsLong() : 0;
        playing = o.has("is_playing") && o.get("is_playing").getAsBoolean();
        fetchedAt = System.currentTimeMillis();
        title = item.get("name").getAsString();
        status = "";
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
        OverviewScreen.round(g, 0, 0, W, H, 6, 0xEB0E1116);
        Fonts.draw(g, font, "Spotify", 8, 7, GREEN, 0.7f, true);
        String t = title;
        if (t != null) {
            String state = playing ? "PLAYING" : "PAUSED";
            Fonts.draw(g, font, state, W - 8 - Fonts.width(font, state, 0.6f, true), 8, playing ? GREEN : GRAY, 0.6f, true);
        }
        if (t == null) {
            String msg = !status.isEmpty() ? status
                    : Settings.S.spotifyRefresh.isEmpty() ? "Type /spotify to set up" : "Nothing playing";
            Fonts.draw(g, font, msg, 8, 24, GRAY, 0.75f, false);
            g.pose().popMatrix();
            return;
        }
        Fonts.draw(g, font, fit(font, t, W - 16, 1.05f, true), 8, 18, 0xFFFFFFFF, 1.05f, true);
        Fonts.draw(g, font, fit(font, artist, W - 16, 0.75f, false), 8, 31, GRAY, 0.75f, false);
        long pos = playing ? Math.min(durationMs, progressMs + (System.currentTimeMillis() - fetchedAt)) : progressMs;
        int bw = W - 16;
        g.fill(8, 42, 8 + bw, 44, 0xFF2A2F36);
        int fill = durationMs > 0 ? (int) (bw * Math.min(1.0, (double) pos / durationMs)) : 0;
        if (fill > 0) g.fill(8, 42, 8 + fill, 44, GREEN);
        Fonts.draw(g, font, time(pos) + " / " + time(durationMs), 8, 48, GRAY, 0.55f, false);
        String np = "NOW PLAYING";
        Fonts.draw(g, font, np, W - 8 - Fonts.width(font, np, 0.55f, false), 48, GRAY, 0.55f, false);
        g.pose().popMatrix();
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

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}

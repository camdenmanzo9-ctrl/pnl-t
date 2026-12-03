package dev.profit.dashboard;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Timed lyrics from LRCLIB (lrclib.net, free, no account). Only the song and artist name are sent.
 * Nothing here touches Minecraft, your account, or the server.
 */
final class Lyrics {
    private Lyrics() { }

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static final Pattern LINE = Pattern.compile("^\\[(\\d+):(\\d+(?:\\.\\d+)?)\\](.*)$");

    private record Line(long ms, String text) { }

    private static volatile List<Line> lines = List.of();
    private static volatile int request = 0;

    /** Looks up lyrics for a new song in the background. */
    static void load(String artist, String title) {
        int id = ++request;
        lines = List.of();
        Thread t = new Thread(() -> {
            List<Line> found = fetch(artist, title);
            if (id == request) lines = found;   // ignore answers for songs that already changed
        }, "Lyrics lookup");
        t.setDaemon(true);
        t.start();
    }

    /** The line being sung at this point of the song, or null. */
    static String lineAt(long ms) {
        List<Line> l = lines;
        String current = null;
        for (Line line : l) {
            if (line.ms() > ms) break;
            current = line.text();
        }
        return current;
    }

    private static List<Line> fetch(String artist, String title) {
        try {
            String synced = null;
            HttpResponse<String> r = get("https://lrclib.net/api/get?artist_name=" + enc(artist) + "&track_name=" + enc(title));
            if (r.statusCode() == 200) synced = synced(JsonParser.parseString(r.body()));
            if (synced == null) {
                r = get("https://lrclib.net/api/search?q=" + enc(artist + " " + title));
                if (r.statusCode() == 200) {
                    JsonArray arr = JsonParser.parseString(r.body()).getAsJsonArray();
                    for (JsonElement e : arr) {
                        synced = synced(e);
                        if (synced != null) break;
                    }
                }
            }
            return synced == null ? List.of() : parse(synced);
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String synced(JsonElement e) {
        if (e == null || !e.isJsonObject()) return null;
        JsonObject o = e.getAsJsonObject();
        if (!o.has("syncedLyrics") || o.get("syncedLyrics").isJsonNull()) return null;
        String s = o.get("syncedLyrics").getAsString();
        return s.isBlank() ? null : s;
    }

    private static List<Line> parse(String lrc) {
        List<Line> out = new ArrayList<>();
        for (String raw : lrc.split("\n")) {
            Matcher m = LINE.matcher(raw.trim());
            if (!m.matches()) continue;
            long ms = Long.parseLong(m.group(1)) * 60_000L + Math.round(Double.parseDouble(m.group(2)) * 1000.0);
            out.add(new Line(ms, m.group(3).trim()));
        }
        return out;
    }

    private static HttpResponse<String> get(String url) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", "DonutGambleTracker (Minecraft mod)")
                .timeout(Duration.ofSeconds(10)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}

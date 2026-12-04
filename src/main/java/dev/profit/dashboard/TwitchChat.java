package dev.profit.dashboard;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reads a Twitch channel's chat as an anonymous viewer. No login; it never sends chat. */
final class TwitchChat {
    private TwitchChat() { }

    record Msg(String name, int color, String text) { }

    static final List<Msg> MESSAGES = new ArrayList<>();
    static volatile String status = "";        // "", "Connecting...", "Connected to #x", or an error
    static volatile String joined = "";
    private static volatile Socket socket;
    private static Thread thread;

    /** "@name", "name" or a twitch.tv link -> "name". */
    static String clean(String input) {
        String s = input.trim().toLowerCase(Locale.ROOT);
        int i = s.indexOf("twitch.tv/");
        if (i >= 0) s = s.substring(i + 10);
        s = s.replace("@", "").replace("#", "");
        int slash = s.indexOf('/');
        if (slash >= 0) s = s.substring(0, slash);
        int q = s.indexOf('?');
        if (q >= 0) s = s.substring(0, q);
        return s.matches("[a-z0-9_]{2,25}") ? s : "";
    }

    static synchronized void connect(String input) {
        String ch = clean(input);
        if (ch.isEmpty()) { status = "That doesn't look like a channel name"; return; }
        disconnect();
        status = "Connecting...";
        thread = new Thread(() -> run(ch), "DonutGambleTracker Twitch chat");
        thread.setDaemon(true);
        thread.start();
    }

    static synchronized void disconnect() {
        Socket s = socket;
        socket = null;
        joined = "";
        status = "";
        if (s != null) try { s.close(); } catch (Exception ignored) { }
    }

    static boolean connected() { return !joined.isEmpty(); }

    private static void run(String ch) {
        try (Socket s = new Socket("irc.chat.twitch.tv", 6667)) {
            socket = s;
            OutputStream out = s.getOutputStream();
            int n = 10000 + (int) (Math.random() * 80000);
            send(out, "CAP REQ :twitch.tv/tags");
            send(out, "NICK justinfan" + n);
            send(out, "JOIN #" + ch);
            BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while (socket == s && (line = in.readLine()) != null) {
                if (line.startsWith("PING")) { send(out, "PONG" + line.substring(4)); continue; }
                if (line.contains(" JOIN #" + ch)) { joined = ch; status = "Connected to " + ch; continue; }
                handle(line);
            }
            if (socket == s) { status = "Disconnected"; joined = ""; }
        } catch (Exception e) {
            if (socket != null || status.equals("Connecting...")) status = "Couldn't connect to Twitch";
            joined = "";
        }
    }

    private static void send(OutputStream out, String line) throws Exception {
        out.write((line + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    // @badge-info=;color=#FF0000;display-name=Name;... :name!name@name.tmi.twitch.tv PRIVMSG #chan :hello
    private static void handle(String line) {
        int p = line.indexOf(" PRIVMSG #");
        if (p < 0) return;
        int colon = line.indexOf(" :", p);
        if (colon < 0) return;
        String text = line.substring(colon + 2);
        String name = null;
        int color = 0xFFB9A3E3;
        if (line.startsWith("@")) {
            for (String tag : line.substring(1, line.indexOf(' ')).split(";")) {
                if (tag.startsWith("display-name=") && tag.length() > 13) name = tag.substring(13);
                if (tag.startsWith("color=#") && tag.length() == 13) {
                    try { color = 0xFF000000 | Integer.parseInt(tag.substring(7), 16); } catch (Exception ignored) { }
                }
            }
        }
        if (name == null) {
            int bang = line.indexOf('!');
            int start = line.indexOf(" :") + 2;
            name = bang > start ? line.substring(start, bang) : "?";
        }
        if (text.startsWith("\u0001ACTION ")) text = text.substring(8).replace("\u0001", "");
        Msg m = new Msg(name, color, text);
        synchronized (MESSAGES) {
            MESSAGES.add(m);
            while (MESSAGES.size() > 100) MESSAGES.remove(0);
        }
    }

    static List<Msg> snapshot() {
        synchronized (MESSAGES) { return new ArrayList<>(MESSAGES); }
    }
}

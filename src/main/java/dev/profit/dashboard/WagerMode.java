package dev.profit.dashboard;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Wager mode (testing): its own session. While it's on, every /pay goes here instead of your
 * gambling stats. Everyone who paid shows up; click a name to give them a win.
 */
final class WagerMode {
    private WagerMode() { }

    private static final int GREEN = -13710223, RED = -41385, SUB = -7696482, MUTED = -9538685;
    private static final Gson GSON = new GsonBuilder().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("dgt-wagers.json");

    static final class Player {
        String name;
        long paidYou, youPaid;
        long stake;    // "You" only: what you put up for yourself (no /pay happens)
        int wins;
    }

    static final String YOU = "You";

    static final class Round {
        long start, end;
        LinkedHashMap<String, Player> players = new LinkedHashMap<>();

        long net() {
            long n = 0;
            for (Player p : players.values()) n += p.paidYou - p.youPaid;
            return n;
        }

        long volume() {
            long v = 0;
            for (Player p : players.values()) v += p.paidYou + p.youPaid;
            return v;
        }

        /** Money you're holding: everything paid to you + your own entry - what you've paid out. */
        long pot() {
            long t = 0;
            for (Player p : players.values()) t += p.paidYou + p.stake - p.youPaid;
            return Math.max(0, t);
        }

        /** Most common amount someone paid in (your entry when you click I'M IN). */
        long usualEntry() {
            Map<Long, Integer> count = new LinkedHashMap<>();
            for (Player p : players.values()) if (p.paidYou > 0) count.merge(p.paidYou, 1, Integer::sum);
            long best = 0;
            int n = 0;
            for (Map.Entry<Long, Integer> e : count.entrySet()) if (e.getValue() > n) { best = e.getKey(); n = e.getValue(); }
            return best;
        }

        Player topWinner() {
            Player best = null;
            for (Player p : players.values()) if (p.wins > 0 && (best == null || p.wins > best.wins)) best = p;
            return best;
        }
    }

    static final class Data {
        Round current;
        List<Round> history = new ArrayList<>();
    }

    private static Data data;

    static Data data() {
        if (data == null) {
            try {
                if (Files.exists(FILE)) data = GSON.fromJson(Files.readString(FILE), Data.class);
            } catch (Exception e) {
                System.err.println("[DGT] Could not read " + FILE + ": " + e);
            }
            if (data == null) data = new Data();
            if (data.history == null) data.history = new ArrayList<>();
        }
        return data;
    }

    private static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(data()));
        } catch (Exception e) {
            System.err.println("[DGT] Could not save " + FILE + ": " + e);
        }
    }

    static boolean active() {
        return data().current != null;
    }

    /** Start or end the wager session. */
    static void toggle() {
        Data d = data();
        if (d.current == null) {
            d.current = new Round();
            d.current.start = System.currentTimeMillis();
        } else {
            d.current.end = System.currentTimeMillis();
            if (!d.current.players.isEmpty()) d.history.add(0, d.current);
            while (d.history.size() > 200) d.history.remove(d.history.size() - 1);
            d.current = null;
        }
        save();
    }

    /** A /pay while wager mode is on. */
    static void onPayment(String player, long paidYou, long youPaid) {
        Round r = data().current;
        if (r == null) return;
        Player p = r.players.computeIfAbsent(player, k -> {
            Player n = new Player();
            n.name = k;
            return n;
        });
        p.paidYou += paidYou;
        p.youPaid += youPaid;
        save();
    }

    /** All wager sessions including the running one. */
    static List<Round> all() {
        List<Round> list = new ArrayList<>();
        if (data().current != null) list.add(data().current);
        list.addAll(data().history);
        return list;
    }

    /** {sessions, profit, volume} over every wager session. */
    static long[] stats() {
        long n = data().history.size(), net = 0, vol = 0;
        for (Round r : all()) {
            net += r.net();
            vol += r.volume();
        }
        return new long[]{n, net, vol};
    }

    /** Wager profit of one player from their side (what you paid them - what they paid you). "You" = your own wager profit. */
    static long profitOf(Round r, String name) {
        if (YOU.equals(name)) return r.net();
        Player p = r.players.get(name);
        return p == null ? 0L : p.youPaid - p.paidYou;
    }

    /** Most wins: in the running session if there is one, otherwise over every wager session. {name, wins, profit} or null. */
    static Object[] mostWins() {
        List<Round> scope = data().current != null ? List.of(data().current) : all();
        Map<String, Integer> wins = new LinkedHashMap<>();
        for (Round r : scope) for (Player p : r.players.values()) if (p.wins > 0) wins.merge(p.name, p.wins, Integer::sum);
        String best = null;
        for (Map.Entry<String, Integer> e : wins.entrySet()) if (best == null || e.getValue() > wins.get(best)) best = e.getKey();
        if (best == null) return null;
        long profit = 0;
        for (Round r : scope) profit += profitOf(r, best);
        return new Object[]{best, wins.get(best), profit};
    }

    // ---------- drawing ----------
    private record Hit(int x, int y, int w, int h, Player p, Runnable run) { }
    private static final List<Hit> HITS = new ArrayList<>();
    private static Round deleteAsk;       // past wager session waiting for the second click
    private static long deleteAskUntil;

    private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int c, float size, boolean bold) {
        Fonts.draw(g, f, s, x, y, c, size * 1.25f, bold);
    }

    private static int width(Font f, String s, float size, boolean bold) {
        return Fonts.width(f, s, size * 1.25f, bold);
    }

    private static String signed(long v) {
        return (v > 0 ? "+" : v < 0 ? "-" : "") + Money.format(Math.abs(v));
    }

    static void panel(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, int mx, int my, int accent) {
        HITS.clear();
        Round r = data().current;
        int lx = x + 12, ty = y + 10;
        if (r != null) {
            long mins = (System.currentTimeMillis() - r.start) / 60000L;
            text(g, f, "WAGER SESSION", lx, ty, -1, 0.76f, true);
            text(g, f, "running " + mins + "m · click a name to give a win, right-click to take one back", lx + width(f, "WAGER SESSION", 0.76f, true) + 8, ty + 1, accent, 0.66f, false);
            // pot + I'M IN / I'M OUT, top right
            boolean in = r.players.containsKey(YOU);
            String bl = in ? "I'M OUT" : "I'M IN";
            int bw = width(f, bl, 0.7f, true) + 16, bx = x + w - 12 - bw, by = ty - 3;
            boolean bo = mx >= bx && mx < bx + bw && my >= by && my < by + 16;
            float hv = OverviewScreen.hoverAmount(in ? "wager:out" : "wager:in", bo);
            OverviewScreen.round(g, bx, by, bw, 16, 3, OverviewScreen.mixColor(-14934485, accent, hv));
            OverviewScreen.round(g, bx + 1, by + 1, bw - 2, 14, 2, OverviewScreen.mixColor(-16053742, OverviewScreen.mixColor(-15526625, accent, 0.3f), hv));
            text(g, f, bl, bx + 8, by + 4, -1, 0.7f, true);
            HITS.add(new Hit(bx, by, bw, 16, null, () -> {
                if (r.players.containsKey(YOU)) {
                    r.players.remove(YOU);
                } else {
                    Player me = new Player();
                    me.name = YOU;
                    me.stake = r.usualEntry();
                    r.players.put(YOU, me);
                }
            }));
            String pot = "POT " + Money.format(r.pot());
            text(g, f, pot, bx - 10 - width(f, pot, 0.95f, true), ty - 1, GREEN, 0.95f, true);
            int cName = lx, cIn = x + w * 50 / 100, cOut = x + w * 64 / 100, cNet = x + w * 79 / 100, cWins = x + w - 16;
            int hy = ty + 18;
            text(g, f, "PLAYER", cName, hy, MUTED, 0.66f, true);
            text(g, f, "PAID YOU", cIn - width(f, "PAID YOU", 0.66f, true), hy, MUTED, 0.66f, true);
            text(g, f, "YOU PAID", cOut - width(f, "YOU PAID", 0.66f, true), hy, MUTED, 0.66f, true);
            text(g, f, "NET", cNet - width(f, "NET", 0.66f, true), hy, MUTED, 0.66f, true);
            text(g, f, "WINS", cWins - width(f, "WINS", 0.66f, true), hy, MUTED, 0.66f, true);
            g.fill(x + 1, hy + 11, x + w - 1, hy + 12, -14934485);
            int ry = hy + 17;
            if (r.players.isEmpty()) text(g, f, "Nobody yet. Everyone who /pays you (or you pay) shows up here.", lx, ry, MUTED, 0.75f, false);
            for (Player p : r.players.values()) {
                if (ry + 18 > y + h - 4) break;
                boolean over = mx >= x + 4 && mx < x + w - 4 && my >= ry - 4 && my < ry + 14;
                if (over) g.fill(x + 4, ry - 4, x + w - 4, ry + 14, 0x14FFFFFF);
                text(g, f, p.name, cName, ry, over ? accent : -1, 0.8f, true);
                if (p.name.equals(YOU)) {   // your own entry: no money moved, just shown
                    String e = "entry " + Money.format(p.stake);
                    text(g, f, e, cOut - width(f, e, 0.8f, false), ry, SUB, 0.8f, false);
                } else {
                    String pin = "+" + Money.format(p.paidYou), out = "-" + Money.format(p.youPaid), net = signed(p.paidYou - p.youPaid);
                    text(g, f, pin, cIn - width(f, pin, 0.8f, false), ry, GREEN, 0.8f, false);
                    text(g, f, out, cOut - width(f, out, 0.8f, false), ry, RED, 0.8f, false);
                    text(g, f, net, cNet - width(f, net, 0.8f, true), ry, p.paidYou - p.youPaid >= 0 ? GREEN : RED, 0.8f, true);
                }
                String wins = String.valueOf(p.wins);
                text(g, f, wins, cWins - width(f, wins, 0.9f, true), ry - 1, p.wins > 0 ? accent : MUTED, 0.9f, true);
                HITS.add(new Hit(x + 4, ry - 4, w - 8, 18, p, null));
                ry += 18;
            }
            return;
        }
        // not running: past wager sessions
        text(g, f, "PAST WAGER SESSIONS", lx, ty, -1, 0.76f, true);
        text(g, f, "turn on WAGER MODE at the top to start one", lx + width(f, "PAST WAGER SESSIONS", 0.76f, true) + 8, ty + 1, MUTED, 0.66f, false);
        int cDate = lx, cLen = x + w * 26 / 100, cPl = x + w * 38 / 100, cNet = x + w * 62 / 100, cTop = x + w * 66 / 100;
        int hy = ty + 18;
        text(g, f, "STARTED", cDate, hy, MUTED, 0.66f, true);
        text(g, f, "LENGTH", cLen, hy, MUTED, 0.66f, true);
        text(g, f, "PLAYERS", cPl, hy, MUTED, 0.66f, true);
        text(g, f, "NET", cNet - width(f, "NET", 0.66f, true), hy, MUTED, 0.66f, true);
        text(g, f, "MOST WINS", cTop, hy, MUTED, 0.66f, true);
        g.fill(x + 1, hy + 11, x + w - 1, hy + 12, -14934485);
        int ry = hy + 17;
        if (data().history.isEmpty()) text(g, f, "No wager sessions yet.", lx, ry, MUTED, 0.75f, false);
        boolean confirming = deleteAskUntil > System.currentTimeMillis();
        for (Round q : new ArrayList<>(data().history)) {
            if (ry + 18 > y + h - 4) break;
            boolean over = mx >= x + 4 && mx < x + w - 4 && my >= ry - 4 && my < ry + 14;
            if (over) g.fill(x + 4, ry - 4, x + w - 4, ry + 14, 0x14FFFFFF);
            // delete: hover a row, click x, then click ? to confirm
            int dx = x + w - 22;
            boolean ask = confirming && deleteAsk == q;
            if (over || ask) {
                boolean overX = mx >= dx && mx < dx + 12 && my >= ry - 2 && my < ry + 10;
                text(g, f, ask ? "?" : "x", dx + 3, ry, ask || overX ? RED : MUTED, 0.85f, true);
            }
            HITS.add(new Hit(dx, ry - 2, 12, 12, null, () -> {
                if (deleteAsk == q && deleteAskUntil > System.currentTimeMillis()) {
                    data().history.remove(q);
                    deleteAsk = null;
                    save();
                } else {
                    deleteAsk = q;
                    deleteAskUntil = System.currentTimeMillis() + 3000L;
                }
            }));
            String date = OverviewScreen.dayTime(q.start);
            text(g, f, date, cDate, ry, -1, 0.8f, false);
            text(g, f, PaymentLedger.formatDurationShort(q.end - q.start), cLen, ry, -4209196, 0.8f, false);
            text(g, f, String.valueOf(q.players.size()), cPl, ry, -4209196, 0.8f, false);
            long n = q.net();
            String net = signed(n);
            text(g, f, net, cNet - width(f, net, 0.85f, true), ry, n >= 0 ? GREEN : RED, 0.85f, true);
            Player top = q.topWinner();
            if (top == null) {
                text(g, f, "-", cTop, ry, MUTED, 0.8f, false);
            } else {
                String tw = top.name + " x" + top.wins;
                text(g, f, tw, cTop, ry, -1, 0.8f, false);
                long tp = profitOf(q, top.name);
                text(g, f, signed(tp), cTop + width(f, tw, 0.8f, false) + 6, ry, tp >= 0 ? GREEN : RED, 0.8f, true);
            }
            ry += 18;
        }
    }

    /** Left click = +1 win, right click = -1 win. */
    static boolean click(double mx, double my, int button) {
        for (Hit h : HITS) {
            if (mx >= h.x && mx < h.x + h.w && my >= h.y && my < h.y + h.h) {
                if (h.run != null) {
                    if (button != 0) return false;
                    h.run.run();
                } else if (button == 0) h.p.wins++;
                else if (button == 1) h.p.wins = Math.max(0, h.p.wins - 1);
                save();
                return true;
            }
        }
        return false;
    }
}

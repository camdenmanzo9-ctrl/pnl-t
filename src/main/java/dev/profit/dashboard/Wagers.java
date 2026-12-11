package dev.profit.dashboard;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Wagers tab (testing): group pots for Pillars of Fortune games with friends.
 * Open a pot, everyone /pays the entry (payments join the pot by themselves), lock it when the
 * game starts, then click the winner. Keeps your record and who wins the most.
 */
final class Wagers {
    private Wagers() { }

    static final String YOU = "You";
    private static final int GREEN = -13710223, RED = -41385, SUB = -7696482, MUTED = -9538685;
    private static final Gson GSON = new GsonBuilder().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("dgt-wagers.json");

    static final class Pot {
        long started, ended;
        boolean locked;
        LinkedHashMap<String, Long> entries = new LinkedHashMap<>();
        String winner;
        long total, myNet;
    }

    static final class Data {
        Pot open;
        List<Pot> history = new ArrayList<>();
    }

    private static Data data;
    private static String copied;      // "/pay ..." just copied, shown under the pot
    private static long copiedAt;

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

    /** Called for every /pay. While a pot is collecting, money in = that player's entry, money out = your entry. */
    static void onPayment(String player, long paidYou, long youPaid) {
        Pot p = data().open;
        if (p == null || p.locked) return;
        if (paidYou > 0) p.entries.merge(player, paidYou, Long::sum);
        if (youPaid > 0) p.entries.merge(YOU, youPaid, Long::sum);
        save();
    }

    private static long total(Pot p) {
        long t = 0;
        for (long v : p.entries.values()) t += v;
        return t;
    }

    private static void finish(String winner) {
        Pot p = data().open;
        if (p == null) return;
        p.winner = winner;
        p.total = total(p);
        long mine = p.entries.getOrDefault(YOU, 0L);
        p.myNet = winner.equals(YOU) ? p.total - mine : -mine;
        p.ended = System.currentTimeMillis();
        data.history.add(0, p);
        while (data.history.size() > 200) data.history.remove(data.history.size() - 1);
        data.open = null;
        // you collected the money: the winner gets the whole pot from you
        boolean holder = p.entries.keySet().stream().anyMatch(n -> !n.equals(YOU)) && !winner.equals(YOU);
        copied = null;
        if (holder) {
            copied = "/pay " + winner + " " + p.total;
            Minecraft.getInstance().keyboardHandler.setClipboard(copied);
            copiedAt = System.currentTimeMillis();
        }
        save();
    }

    // ---------- drawing ----------
    private record Hit(int x, int y, int w, int h, Runnable run) { }
    private static final List<Hit> HITS = new ArrayList<>();

    private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int c, float size, boolean bold) {
        Fonts.draw(g, f, s, x, y, c, size * 1.25f, bold);
    }

    private static int width(Font f, String s, float size, boolean bold) {
        return Fonts.width(f, s, size * 1.25f, bold);
    }

    private static String signed(long v) {
        return (v > 0 ? "+" : v < 0 ? "-" : "") + Money.format(Math.abs(v));
    }

    private static int button(GuiGraphicsExtractor g, Font f, String label, int x, int y, int mx, int my, int accent, Runnable run) {
        int w = width(f, label, 0.7f, true) + 16, h = 16;
        boolean over = mx >= x && mx < x + w && my >= y && my < y + h;
        float hv = OverviewScreen.hoverAmount(("wager:" + label).intern(), over);
        OverviewScreen.round(g, x, y, w, h, 3, OverviewScreen.mixColor(-14934485, accent, hv));
        OverviewScreen.round(g, x + 1, y + 1, w - 2, h - 2, 2, OverviewScreen.mixColor(-16053742, OverviewScreen.mixColor(-15526625, accent, 0.3f), hv));
        text(g, f, label, x + 8, y + 4, -1, 0.7f, true);
        HITS.add(new Hit(x, y, w, h, run));
        return w;
    }

    /** Totals for the stat boxes: games, wins, profit, biggest pot. */
    static long[] stats() {
        long games = 0, wins = 0, net = 0, biggest = 0;
        for (Pot p : data().history) {
            if (!p.entries.containsKey(YOU)) continue;
            games++;
            if (YOU.equals(p.winner)) wins++;
            net += p.myNet;
            biggest = Math.max(biggest, p.total);
        }
        return new long[]{games, wins, net, biggest};
    }

    static void panel(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, int mx, int my, int accent) {
        HITS.clear();
        Data d = data();
        int half = (w - 30) / 2;
        int lx = x + 10, ly = y + 10;

        // ----- left: the pot -----
        Pot p = d.open;
        if (p == null) {
            text(g, f, "No pot open", lx, ly, -1, 0.95f, true);
            text(g, f, "Start a pot, then everyone /pays their entry.", lx, ly + 16, SUB, 0.72f, false);
            text(g, f, "Payments join the pot by themselves.", lx, ly + 27, SUB, 0.72f, false);
            button(g, f, "NEW POT", lx, ly + 44, mx, my, accent, () -> {
                Pot np = new Pot();
                np.started = System.currentTimeMillis();
                data().open = np;
                copied = null;
                save();
            });
            if (copied != null && System.currentTimeMillis() - copiedAt < 120000L) {
                text(g, f, "Copied: " + copied, lx, ly + 68, GREEN, 0.72f, false);
                text(g, f, "Press T and Ctrl+V to pay the winner.", lx, ly + 79, SUB, 0.72f, false);
            }
        } else {
            text(g, f, "POT " + Money.format(total(p)), lx, ly, -1, 1.05f, true);
            text(g, f, p.locked ? "Game on - click the winner" : "Collecting - /pay joins the pot", lx, ly + 16, p.locked ? GREEN : SUB, 0.72f, false);
            int bx = lx, by = ly + 30;
            if (!p.locked && !p.entries.containsKey(YOU) && !p.entries.isEmpty()) {
                long entry = p.entries.values().iterator().next();
                bx += button(g, f, "I'M IN", bx, by, mx, my, accent, () -> { p.entries.put(YOU, entry); save(); }) + 4;
            }
            bx += button(g, f, p.locked ? "UNLOCK" : "LOCK", bx, by, mx, my, accent, () -> { p.locked = !p.locked; save(); }) + 4;
            button(g, f, "CANCEL", bx, by, mx, my, RED, () -> { data().open = null; save(); });
            int ry = by + 24;
            if (p.entries.isEmpty()) text(g, f, "Nobody yet.", lx, ry, MUTED, 0.75f, false);
            for (Map.Entry<String, Long> e : new ArrayList<>(p.entries.entrySet())) {
                if (ry + 16 > y + h - 6) break;
                String name = e.getKey();
                g.fill(lx, ry + 15, lx + half, ry + 16, 0x14FFFFFF);
                text(g, f, name, lx, ry + 3, name.equals(YOU) ? accent : -1, 0.8f, true);
                String amt = Money.format(e.getValue());
                int right = lx + half;
                if (p.locked) {
                    right -= button(g, f, "WIN", right - (width(f, "WIN", 0.7f, true) + 16), ry, mx, my, GREEN, () -> finish(name)) + 6;
                } else {
                    String x2 = "x";
                    int xw = width(f, x2, 0.7f, true) + 12;
                    right -= button(g, f, x2, right - xw, ry, mx, my, RED, () -> { p.entries.remove(name); save(); }) + 6;
                }
                text(g, f, amt, right - width(f, amt, 0.8f, false), ry + 3, SUB, 0.8f, false);
                ry += 18;
            }
        }

        // ----- right: who wins the most, then last games -----
        int rx = x + 20 + half;
        g.fill(rx - 10, y + 8, rx - 9, y + h - 8, 0x22FFFFFF);
        text(g, f, "MOST WINS", rx, ly, SUB, 0.7f, true);
        Map<String, int[]> rec = new LinkedHashMap<>();   // name -> {wins, games}
        for (Pot q : d.history) {
            for (String n : q.entries.keySet()) rec.computeIfAbsent(n, k -> new int[2])[1]++;
            if (q.winner != null) rec.computeIfAbsent(q.winner, k -> new int[2])[0]++;
        }
        List<Map.Entry<String, int[]>> top = new ArrayList<>(rec.entrySet());
        top.sort((a, b) -> b.getValue()[0] != a.getValue()[0] ? b.getValue()[0] - a.getValue()[0] : b.getValue()[1] - a.getValue()[1]);
        int ty = ly + 13;
        if (top.isEmpty()) text(g, f, "No games yet.", rx, ty, MUTED, 0.75f, false);
        for (int i = 0; i < Math.min(5, top.size()); i++) {
            Map.Entry<String, int[]> e = top.get(i);
            text(g, f, e.getKey(), rx, ty, e.getKey().equals(YOU) ? accent : -1, 0.75f, false);
            String s = e.getValue()[0] + " / " + e.getValue()[1] + " won";
            text(g, f, s, rx + half - width(f, s, 0.75f, false), ty, SUB, 0.75f, false);
            ty += 12;
        }
        ty += 8;
        text(g, f, "LAST GAMES", rx, ty, SUB, 0.7f, true);
        ty += 13;
        ZoneId zone = ZoneId.systemDefault();
        for (Pot q : d.history) {
            if (ty + 10 > y + h - 6) break;
            var date = Instant.ofEpochMilli(q.ended).atZone(zone).toLocalDate();
            String left = CalendarPage.shortDate(date) + "  " + q.winner + " won " + Money.format(q.total);
            text(g, f, left, rx, ty, -1, 0.72f, false);
            if (q.entries.containsKey(YOU)) {
                String s = signed(q.myNet);
                text(g, f, s, rx + half - width(f, s, 0.72f, true), ty, q.myNet >= 0 ? GREEN : RED, 0.72f, true);
            }
            ty += 12;
        }
        if (d.history.isEmpty()) text(g, f, "Nothing yet.", rx, ty, MUTED, 0.75f, false);
    }

    static boolean click(double mx, double my) {
        for (Hit h : new ArrayList<>(HITS)) {
            if (mx >= h.x && mx < h.x + h.w && my >= h.y && my < h.y + h.h) {
                h.run.run();
                return true;
            }
        }
        return false;
    }
}

package dev.profit.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Calendar tab: your profit for every day of a year as a grid (green = up, red = down),
 * the day you hover or click, and profit by month. Reads the payment log only.
 */
final class CalendarPage {
    private CalendarPage() { }

    static final int GREEN = -13710223, RED = -41385, MUTED = -9538685, SUB = -7696482, EMPTY = 0x18FFFFFF;
    private static final ZoneId ZONE = ZoneId.systemDefault();

    static int year = LocalDate.now().getYear();
    static LocalDate picked = LocalDate.now();

    // click areas from the last frame
    private static int[] prevBox = new int[4], nextBox = new int[4];
    private static int gridX, gridY, cell;
    private static LocalDate gridStart;

    /** Totals for one year: per day {net, bets, first time, last time}. */
    static final class Year {
        final Map<LocalDate, long[]> days = new HashMap<>();
        final long[] months = new long[12];
        long net, maxAbs = 1;
        int up, down;
        LocalDate best;
    }

    static Year load() {
        Year y = new Year();
        long from = LocalDate.of(year, 1, 1).atStartOfDay(ZONE).toInstant().toEpochMilli();
        long to = LocalDate.of(year + 1, 1, 1).atStartOfDay(ZONE).toInstant().toEpochMilli();
        for (PaymentLedger.Payment p : PaymentLedger.paymentsSince(from)) {
            if (p.ts >= to) continue;
            LocalDate d = Instant.ofEpochMilli(p.ts).atZone(ZONE).toLocalDate();
            long[] v = y.days.computeIfAbsent(d, k -> new long[]{0L, 0L, p.ts, p.ts});
            v[0] += p.paidYou - p.youPaid;
            v[1]++;
            v[2] = Math.min(v[2], p.ts);
            v[3] = Math.max(v[3], p.ts);
        }
        for (Map.Entry<LocalDate, long[]> e : y.days.entrySet()) {
            long n = e.getValue()[0];
            y.net += n;
            y.months[e.getKey().getMonthValue() - 1] += n;
            y.maxAbs = Math.max(y.maxAbs, Math.abs(n));
            if (n > 0) y.up++;
            if (n < 0) y.down++;
            if (y.best == null || n > y.days.get(y.best)[0]) y.best = e.getKey();
        }
        return y;
    }

    static String shortDate(LocalDate d) {
        return d.getMonth().getDisplayName(TextStyle.SHORT, Locale.US) + " " + d.getDayOfMonth();
    }

    private static String signed(long v) {
        return (v > 0 ? "+" : v < 0 ? "-" : "") + Money.format(Math.abs(v));
    }

    // same text sizes as the rest of the dashboard
    private static void text(GuiGraphicsExtractor g, Font f, String s, int x, int y, int c, float size, boolean bold) {
        Fonts.draw(g, f, s, x, y, c, size * 1.25f, bold);
    }

    private static int width(Font f, String s, float size, boolean bold) {
        return Fonts.width(f, s, size * 1.25f, bold);
    }

    private static void caps(GuiGraphicsExtractor g, Font f, String s, int x, int y, int c) {
        for (char ch : s.toCharArray()) {
            String one = String.valueOf(ch);
            text(g, f, one, x, y, c, 0.76f, true);
            x += width(f, one, 0.76f, true);
        }
    }

    private static int capsW(Font f, String s) {
        int w = 0;
        for (char ch : s.toCharArray()) w += width(f, String.valueOf(ch), 0.76f, true);
        return w;
    }

    /** level -4..-1 red, 1..4 green. */
    private static int shade(int level) {
        if (level == 0) return EMPTY;
        float t = Math.abs(level) / 4f;
        return mix(0xFF262A33, level > 0 ? GREEN : RED, 0.25f + 0.75f * t);
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int gr = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | r << 16 | gr << 8 | bl;
    }

    private static boolean in(double mx, double my, int[] b) {
        return mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
    }

    /** The calendar panel (the stat boxes above it are drawn by the dashboard). */
    static void panel(GuiGraphicsExtractor g, Font f, Year y, int x, int top, int w, int h, int mx, int my, int accent) {
        // header: title, legend, year picker
        caps(g, f, "CALENDAR", x + 12, top + 10, -1);
        int ax = x + w - 12 - 16;
        nextBox = new int[]{ax, top + 6, 16, 16};
        String yr = String.valueOf(year);
        int yw = width(f, yr, 0.8f, true);
        prevBox = new int[]{ax - yw - 12 - 16, top + 6, 16, 16};
        arrow(g, prevBox, true, mx, my, accent);
        arrow(g, nextBox, false, mx, my, accent);
        text(g, f, yr, ax - yw - 6, top + 10, -1, 0.8f, true);
        int lx = prevBox[0] - 16 - 8 * 9 - width(f, "Up", 0.66f, false);
        text(g, f, "Down", lx - width(f, "Down", 0.66f, false) - 5, top + 11, MUTED, 0.66f, false);
        for (int i = 0; i < 4; i++) OverviewScreen.round(g, lx + i * 9, top + 11, 7, 7, 1, shade(i - 4));
        for (int i = 0; i < 4; i++) OverviewScreen.round(g, lx + 36 + i * 9, top + 11, 7, 7, 1, shade(i + 1));
        text(g, f, "Up", lx + 75, top + 11, MUTED, 0.66f, false);

        // grid: weeks across, Monday to Sunday down
        int labelW = 20;
        int monthsH = 40;
        int availH = h - 32 - 14 - 16 - monthsH;
        cell = Math.max(4, Math.min(12, Math.min((w - 24 - labelW) / 54, Math.max(4, availH / 7))));
        gridX = x + 12 + labelW;
        gridY = top + 38;
        LocalDate jan1 = LocalDate.of(year, 1, 1);
        gridStart = jan1.minusDays(jan1.getDayOfWeek().getValue() - 1);
        String[] rows = {"Mon", "", "Wed", "", "Fri", "", ""};
        for (int r = 0; r < 7; r++) if (!rows[r].isEmpty()) text(g, f, rows[r], x + 12, gridY + r * cell + (cell - 6) / 2, MUTED, 0.6f, false);
        LocalDate hover = null;
        for (int wk = 0; wk < 54; wk++) {
            for (int r = 0; r < 7; r++) {
                LocalDate d = gridStart.plusDays(wk * 7L + r);
                if (d.getYear() != year) continue;
                int px = gridX + wk * cell, py = gridY + r * cell;
                if (d.getDayOfMonth() == 1) {
                    text(g, f, d.getMonth().getDisplayName(TextStyle.SHORT, Locale.US), px, gridY - 10, MUTED, 0.6f, false);
                }
                long[] v = y.days.get(d);
                int col = v == null ? EMPTY : v[0] == 0 ? 0x34FFFFFF
                        : shade((int) Math.signum(v[0]) * (1 + (int) Math.min(3, 4 * Math.abs(v[0]) / (y.maxAbs + 1))));
                g.fill(px, py, px + cell - 1, py + cell - 1, col);
                if (d.equals(picked)) {
                    int c = -1;
                    g.fill(px - 1, py - 1, px + cell, py, c);
                    g.fill(px - 1, py + cell - 1, px + cell, py + cell, c);
                    g.fill(px - 1, py, px, py + cell - 1, c);
                    g.fill(px + cell - 1, py, px + cell, py + cell - 1, c);
                }
                if (mx >= px && mx < px + cell && my >= py && my < py + cell) hover = d;
            }
        }

        // the hovered (or clicked) day
        LocalDate show = hover != null ? hover : picked;
        long[] v = y.days.get(show);
        int iy = gridY + 7 * cell + 8;
        String day = show.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.US) + ", "
                + show.getMonth().getDisplayName(TextStyle.FULL, Locale.US) + " " + show.getDayOfMonth();
        text(g, f, day, x + 12, iy, -1, 0.74f, true);
        int ix = x + 12 + width(f, day, 0.74f, true) + 10;
        if (v == null) {
            text(g, f, "no bets", ix, iy, MUTED, 0.74f, false);
        } else {
            String net = signed(v[0]);
            text(g, f, net, ix, iy, v[0] >= 0 ? GREEN : RED, 0.74f, true);
            ix += width(f, net, 0.74f, true) + 10;
            text(g, f, v[1] + (v[1] == 1 ? " bet" : " bets") + "  ·  " + PaymentLedger.formatDurationShort(v[3] - v[2]), ix, iy, SUB, 0.74f, false);
        }

        // profit by month
        int my0 = iy + 18;
        caps(g, f, "BY MONTH", x + 12, my0, SUB);
        long mMax = 1;
        for (long m : y.months) mMax = Math.max(mMax, Math.abs(m));
        int barsTop = my0 + 12, barsH = Math.max(12, top + h - 14 - barsTop), mid = barsTop + barsH / 2;
        int colW = (w - 24) / 12;
        g.fill(x + 12, mid, x + 12 + colW * 12, mid + 1, 0x22FFFFFF);
        for (int m = 0; m < 12; m++) {
            int bx = x + 12 + m * colW + colW / 4, bw = Math.max(2, colW / 2);
            int bh = (int) ((barsH / 2 - 1) * Math.abs(y.months[m]) / mMax);
            if (y.months[m] > 0) OverviewScreen.round(g, bx, mid - bh, bw, bh, 1, GREEN);
            else if (y.months[m] < 0) OverviewScreen.round(g, bx, mid + 1, bw, bh, 1, RED);
            String name = Month.of(m + 1).getDisplayName(TextStyle.SHORT, Locale.US);
            text(g, f, name, x + 12 + m * colW + (colW - width(f, name, 0.6f, false)) / 2, top + h - 11, MUTED, 0.6f, false);
        }
    }

    private static void arrow(GuiGraphicsExtractor g, int[] b, boolean left, int mx, int my, int accent) {
        boolean hov = in(mx, my, b);
        OverviewScreen.round(g, b[0], b[1], b[2], b[3], 3, hov ? accent : -14934485);
        OverviewScreen.round(g, b[0] + 1, b[1] + 1, b[2] - 2, b[3] - 2, 2, hov ? mix(0xFF16181D, accent, 0.3f) : -16053742);
        int cx = b[0] + 8, cy = b[1] + 8, c = hov ? -1 : SUB;
        for (int i = 0; i < 4; i++) {
            int px = left ? cx - 2 + i : cx + 1 - i;
            g.fill(px, cy - i, px + 1, cy + i + 1, c);
        }
    }

    /** True if the click was used (year arrows or a day). */
    static boolean click(double mx, double my) {
        if (in(mx, my, prevBox)) { year--; return true; }
        if (in(mx, my, nextBox)) { year++; return true; }
        if (gridStart == null || cell <= 0) return false;
        if (mx < gridX || my < gridY || my >= gridY + 7 * cell) return false;
        int wk = (int) ((mx - gridX) / cell), r = (int) ((my - gridY) / cell);
        if (wk < 0 || wk >= 54) return false;
        LocalDate d = gridStart.plusDays(wk * 7L + r);
        if (d.getYear() != year) return false;
        picked = d;
        return true;
    }
}

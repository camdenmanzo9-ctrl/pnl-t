package dev.profit.dashboard;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Streamer tab -> Stream tools: timer, text on screen, picture on screen, 3D text. */
final class StreamToolsScreen extends Screen {
    private static final String[] PAGES = {"Timer", "Text on screen", "Picture", "3D text"};
    private static final int BG = -15526625, BORDER = -14934485, FIELD = -16053742, SUB = -7696482, MUTED = -9538685,
            GREEN = -13710223, RED = -41385;
    private static int page = 0;
    private static float scale3d = 1f;
    private static String color3d = "FFFFFF";   // hex, or "rainbow"
    private static final int[] SWATCHES = {0xFFFFFF, 0xAAAAAA, 0x555555, 0x000000, 0xFF5555, 0xAA0000, 0xFF9F1C,
            0xFFD23F, 0xFFFF55, 0x55FF55, 0x00AA00, 0x55FFFF, 0x00AAAA, 0x5599FF, 0x0000AA, 0xB57BFF, 0xAA00AA, 0xFF77CC};

    private final Screen back;
    private int px, py, pw, ph, mx, my;
    private String armed = "";

    private record Hit(int x, int y, int w, int h, Runnable run) { }
    private final List<Hit> hits = new ArrayList<>();

    private static final class Field {
        String value;
        final String hint;
        final int max;
        final Predicate<Character> ok;
        Consumer<String> onChange = s -> { };
        Runnable onEnter = () -> { };
        Field(String value, String hint, int max, Predicate<Character> ok) {
            this.value = value; this.hint = hint; this.max = max; this.ok = ok;
        }
    }

    private Field focused;
    private final Field timerLabel = new Field(StreamTools.timerLabel, "Label (optional)", 24, c -> c >= 32);
    private final Field timerMin = new Field("" + StreamTools.timerDur / 60000, "5", 3, Character::isDigit);
    private final Field timerSec = new Field("" + StreamTools.timerDur / 1000 % 60, "0", 2, Character::isDigit);
    private final Field newText = new Field("", "Type a line, press Enter", 60, c -> c >= 32);
    private final Field new3d = new Field("", "Text to float in the world", 60, c -> c >= 32);
    private final Field hex3d = new Field("", "#hex", 7, c -> "0123456789abcdefABCDEF#".indexOf(c) >= 0);

    StreamToolsScreen(Screen back) {
        super(Component.literal("Stream tools"));
        this.back = back;
        timerLabel.onChange = s -> { StreamTools.timerLabel = s; StreamTools.save(); };
        newText.onEnter = () -> {
            if (!newText.value.isBlank()) { StreamTools.texts.add(newText.value.trim()); newText.value = ""; StreamTools.save(); }
        };
        new3d.onEnter = () -> {
            if (!new3d.value.isBlank()) { Text3D.placeHere(new3d.value.trim(), scale3d, color3d); new3d.value = ""; }
        };
        hex3d.onChange = s -> {
            String h = s.replace("#", "");
            if (h.matches("[0-9a-fA-F]{6}")) color3d = h.toUpperCase();
        };
    }

    @Override
    public boolean isPauseScreen() { return false; }

    // ---------- drawing helpers (same sizes as the dashboard) ----------

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int c, float size, boolean bold) {
        Fonts.draw(g, this.font, s, x, y, c, size * 1.25f, bold);
    }

    private int w(String s, float size, boolean bold) { return Fonts.width(this.font, s, size * 1.25f, bold); }

    private void caps(GuiGraphicsExtractor g, String s, int x, int y, int c) {
        for (char ch : s.toCharArray()) {
            String one = String.valueOf(ch);
            text(g, one, x, y, c, 0.76f, true);
            x += w(one, 0.76f, true);
        }
    }

    private String fit(String s, int max, float size) {
        if (w(s, size, false) <= max) return s;
        while (s.length() > 1 && w(s + "..", size, false) > max) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    private boolean hover(int x, int y, int ww, int hh) { return mx >= x && mx < x + ww && my >= y && my < y + hh; }

    private void hit(int x, int y, int ww, int hh, Runnable r) { hits.add(new Hit(x, y, ww, hh, r)); }

    private void box(GuiGraphicsExtractor g, int x, int y, int ww, int hh, int fill, int edge) {
        OverviewScreen.round(g, x, y, ww, hh, 3, edge);
        OverviewScreen.round(g, x + 1, y + 1, ww - 2, hh - 2, 2, fill);
    }

    private void button(GuiGraphicsExtractor g, String label, int x, int y, int ww, int hh, boolean primary, int fg, Runnable r) {
        int accent = OverviewScreen.accentColor();
        boolean hov = hover(x, y, ww, hh);
        if (primary) OverviewScreen.round(g, x, y, ww, hh, 3, hov ? mix(accent, -1, 0.15f) : accent);
        else box(g, x, y, ww, hh, hov ? mix(BG, accent, 0.3f) : FIELD, hov ? accent : BORDER);
        int c = primary ? onAccent(accent) : fg;
        text(g, label, x + (ww - w(label, 0.72f, true)) / 2, y + (hh - 7) / 2, c, 0.72f, true);
        hit(x, y, ww, hh, r);
    }

    private void toggle(GuiGraphicsExtractor g, int x, int y, boolean on, Runnable flip) {
        int accent = OverviewScreen.accentColor();
        boolean hov = hover(x, y, 36, 16);
        int track = on ? (hov ? mix(accent, -1, 0.15f) : accent) : (hov ? -13421773 : -14408668);
        OverviewScreen.round(g, x, y, 36, 16, 8, track);
        OverviewScreen.round(g, on ? x + 22 : x + 2, y + 2, 12, 12, 6, on ? -1 : -6250336);
        hit(x, y, 36, 16, flip);
    }

    private void field(GuiGraphicsExtractor g, Field f, int x, int y, int ww) {
        boolean foc = focused == f;
        box(g, x, y, ww, 18, FIELD, foc ? OverviewScreen.accentColor() : BORDER);
        int ty = y + 5;
        if (f.value.isEmpty() && !foc) {
            text(g, f.hint, x + 7, ty, MUTED, 0.74f, false);
        } else {
            String shown = f.value;
            while (shown.length() > 0 && w(shown, 0.74f, false) > ww - 16) shown = shown.substring(1);
            text(g, shown, x + 7, ty, -1, 0.74f, false);
            if (foc && System.currentTimeMillis() / 500L % 2L == 0L) {
                int cx = x + 8 + w(shown, 0.74f, false);
                g.fill(cx, ty - 1, cx + 1, ty + 9, -1);
            }
        }
        hit(x, y, ww, 18, () -> focused = f);
    }

    private void row(GuiGraphicsExtractor g, String label, int x, int y, int ww, boolean on, Runnable flip) {
        text(g, label, x, y + 4, SUB, 0.74f, false);
        toggle(g, x + ww - 36, y, on, flip);
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int gr = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | r << 16 | gr << 8 | bl;
    }

    private static int onAccent(int c) {
        return ((c >> 16 & 255) * 299 + (c >> 8 & 255) * 587 + (c & 255) * 114) / 1000 > 170 ? -15658735 : -1;
    }

    // ---------- screen ----------

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int x, int y, float f) {
        g.fill(0, 0, this.width, this.height, 0x99000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float f) {
        super.extractRenderState(g, mouseX, mouseY, f);
        mx = mouseX;
        my = mouseY;
        hits.clear();
        StreamTools.tickTimer();
        pw = Math.min(470, this.width - 30);
        ph = Math.min(290, this.height - 30);
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;
        box(g, px, py, pw, ph, BG, BORDER);
        text(g, "Stream tools", px + 12, py + 10, -1, 1.1f, true);
        text(g, "Only you and your stream see these. Nothing is sent to the server.", px + 12, py + 25, MUTED, 0.66f, false);

        // page switch
        int accent = OverviewScreen.accentColor();
        int sx = px + 12, sy = py + 40;
        for (int i = 0; i < PAGES.length; i++) {
            int ww = w(PAGES[i], 0.72f, true) + 18;
            boolean sel = page == i, hov = hover(sx, sy, ww, 16);
            g.fill(sx, sy, sx + ww, sy + 16, sel ? accent : hov ? mix(BG, accent, 0.3f) : FIELD);
            text(g, PAGES[i], sx + 9, sy + 5, sel ? onAccent(accent) : SUB, 0.72f, true);
            final int idx = i;
            hit(sx, sy, ww, 16, () -> { page = idx; armed = ""; focused = null; });
            sx += ww + 1;
        }
        g.fill(px + 12, py + 62, px + pw - 12, py + 63, BORDER);

        int cx = px + 12, cy = py + 72, cw = pw - 24;
        switch (page) {
            case 0 -> timer(g, cx, cy, cw);
            case 1 -> textPage(g, cx, cy, cw);
            case 2 -> picture(g, cx, cy, cw);
            default -> text3d(g, cx, cy, cw);
        }

        // bottom bar
        int by = py + ph - 26;
        g.fill(px + 12, by - 6, px + pw - 12, by - 5, BORDER);
        if (page != 3) button(g, "MOVE AND RESIZE", px + 12, by, 120, 16, false, -1, () -> this.minecraft.setScreen(new StreamToolsHud.EditScreen(this)));
        button(g, "DONE", px + pw - 12 - 70, by, 70, 16, true, -1, this::onClose);
    }

    private void timer(GuiGraphicsExtractor g, int x, int y, int cw) {
        int lw = Math.min(220, cw / 2 - 10);
        caps(g, "LABEL", x, y, SUB);
        field(g, timerLabel, x, y + 10, lw);
        caps(g, "MINUTES", x, y + 36, SUB);
        field(g, timerMin, x, y + 46, 54);
        caps(g, "SECONDS", x + 64, y + 36, SUB);
        field(g, timerSec, x + 64, y + 46, 54);
        int bw = (lw - 6) / 2;
        boolean paused = !StreamTools.timerRunning && StreamTools.timerLeft > 0 && StreamTools.timerLeft < StreamTools.timerDur;
        button(g, StreamTools.timerRunning ? "PAUSE" : paused ? "RESUME" : "START", x, y + 74, bw, 18, true, -1, this::startPause);
        button(g, "RESET", x + bw + 6, y + 74, bw, 18, false, -1, () -> {
            StreamTools.timerRunning = false;
            StreamTools.timerLeft = StreamTools.timerDur;
        });
        row(g, "Show on screen", x, y + 102, lw, StreamTools.timerShow, () -> { StreamTools.timerShow = !StreamTools.timerShow; StreamTools.save(); });

        // big preview
        int rx = x + lw + 24;
        if (!StreamTools.timerLabel.isEmpty()) caps(g, StreamTools.timerLabel.toUpperCase(), rx, y + 4, SUB);
        g.pose().pushMatrix();
        g.pose().translate(rx, y + 20 - 1.6f * Fonts.capTop(2.25f));
        g.pose().scale(1.6f, 1.6f);
        Fonts.draw(g, this.font, StreamTools.clock(StreamTools.timerLeft), 0, 0, StreamTools.timerLeft == 0 ? RED : -1, 2.25f, true);
        g.pose().popMatrix();
        text(g, "Shows on screen while it runs.", rx, y + 50, MUTED, 0.66f, false);
    }

    private void startPause() {
        if (StreamTools.timerRunning) {
            StreamTools.timerRunning = false;
            return;
        }
        if (StreamTools.timerLeft <= 0 || StreamTools.timerLeft >= StreamTools.timerDur) {
            long m = timerMin.value.isEmpty() ? 0 : Long.parseLong(timerMin.value);
            long s = timerSec.value.isEmpty() ? 0 : Long.parseLong(timerSec.value);
            StreamTools.timerDur = Math.max(1, m * 60 + s) * 1000L;
            StreamTools.timerLeft = StreamTools.timerDur;
            StreamTools.save();
        }
        StreamTools.timerEnd = System.currentTimeMillis() + StreamTools.timerLeft;
        StreamTools.timerRunning = true;
        focused = null;
    }

    private void textPage(GuiGraphicsExtractor g, int x, int y, int cw) {
        field(g, newText, x, y, cw - 60);
        button(g, "ADD", x + cw - 54, y, 54, 18, true, -1, newText.onEnter);
        int ly = y + 26;
        int bottom = py + ph - 60;
        for (int i = 0; i < StreamTools.texts.size() && ly < bottom; i++, ly += 18) {
            box(g, x, ly, cw, 16, FIELD, BORDER);
            text(g, fit(StreamTools.texts.get(i), cw - 70, 0.74f), x + 7, ly + 4, -1, 0.74f, false);
            final int idx = i;
            button(g, "REMOVE", x + cw - 56, ly + 1, 54, 14, false, RED, () -> { StreamTools.texts.remove(idx); StreamTools.save(); });
        }
        if (StreamTools.texts.isEmpty()) text(g, "No lines yet.", x, ly + 2, MUTED, 0.74f, false);
        row(g, "Show on screen", x, py + ph - 52, Math.min(220, cw), StreamTools.textShow, () -> { StreamTools.textShow = !StreamTools.textShow; StreamTools.save(); });
    }

    private void picture(GuiGraphicsExtractor g, int x, int y, int cw) {
        int lw = Math.min(220, cw / 2 - 10);
        List<String> files = StreamTools.imageFiles();
        int ly = y;
        int bottom = py + ph - 60;
        pick(g, "None", x, ly, lw, StreamTools.image.isEmpty(), () -> { StreamTools.image = ""; StreamTools.save(); });
        ly += 17;
        for (int i = 0; i < files.size() && ly < bottom - 16; i++, ly += 17) {
            String f = files.get(i);
            pick(g, f, x, ly, lw, f.equals(StreamTools.image), () -> { StreamTools.image = f; StreamTools.save(); });
        }
        if (files.isEmpty()) text(g, "Put .png or .jpg files in the folder.", x + 6, ly + 4, MUTED, 0.66f, false);
        button(g, "OPEN PICTURE FOLDER", x, bottom - 14, lw, 16, false, -1, StreamTools::openImageFolder);
        row(g, "Show on screen", x, py + ph - 52, lw, StreamTools.imageShow, () -> { StreamTools.imageShow = !StreamTools.imageShow; StreamTools.save(); });

        StreamTools.Tex t = StreamTools.picture(StreamTools.image);
        if (t != null) {
            int rx = x + lw + 24, maxW = x + cw - rx, maxH = bottom - y;
            float k = Math.min(maxW / (float) t.w(), maxH / (float) t.h());
            int dw = Math.max(1, Math.round(t.w() * k)), dh = Math.max(1, Math.round(t.h() * k));
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, t.id(), rx, y, 0f, 0f, dw, dh, t.w(), t.h(), t.w(), t.h());
        }
    }

    private void pick(GuiGraphicsExtractor g, String label, int x, int y, int ww, boolean sel, Runnable r) {
        int accent = OverviewScreen.accentColor();
        boolean hov = hover(x, y, ww, 15);
        if (sel) OverviewScreen.round(g, x, y, ww, 15, 3, mix(BG, accent, 0.35f));
        else if (hov) OverviewScreen.round(g, x, y, ww, 15, 3, mix(BG, accent, 0.15f));
        text(g, fit(label, ww - 12, 0.74f), x + 6, y + 4, sel ? -1 : SUB, 0.74f, sel);
        hit(x, y, ww, 15, r);
    }

    private void text3d(GuiGraphicsExtractor g, int x, int y, int cw) {
        field(g, new3d, x, y, cw);
        caps(g, "SIZE", x, y + 28, SUB);
        String[] names = {"Small", "Normal", "Big", "Huge"};
        float[] vals = {0.6f, 1f, 2f, 3.5f};
        int accent = OverviewScreen.accentColor();
        int sx = x + 40;
        for (int i = 0; i < names.length; i++) {
            int ww = w(names[i], 0.72f, true) + 16;
            boolean sel = scale3d == vals[i], hov = hover(sx, y + 24, ww, 15);
            g.fill(sx, y + 24, sx + ww, y + 39, sel ? accent : hov ? mix(BG, accent, 0.3f) : FIELD);
            text(g, names[i], sx + 8, y + 28, sel ? onAccent(accent) : SUB, 0.72f, true);
            final float v = vals[i];
            hit(sx, y + 24, ww, 15, () -> scale3d = v);
            sx += ww + 1;
        }
        // color: swatches, rainbow, or your own hex
        caps(g, "COLOR", x, y + 50, SUB);
        int cx0 = x + 40;
        for (int c : SWATCHES) {
            String hx = String.format("%06X", c);
            boolean sel = color3d.equalsIgnoreCase(hx), hov = hover(cx0, y + 47, 12, 12);
            if (sel || hov) OverviewScreen.round(g, cx0 - 1, y + 46, 14, 14, 3, sel ? -1 : 0x80FFFFFF);
            OverviewScreen.round(g, cx0, y + 47, 12, 12, 2, 0xFF000000 | c);
            hit(cx0, y + 47, 12, 12, () -> { color3d = hx; hex3d.value = ""; });
            cx0 += 14;
        }
        boolean rb = color3d.equalsIgnoreCase("rainbow"), rbHov = hover(cx0 + 2, y + 46, 56, 14);
        if (rb || rbHov) OverviewScreen.round(g, cx0 + 1, y + 45, 58, 16, 3, rb ? -1 : 0x80FFFFFF);
        float hue = (System.currentTimeMillis() % 3000L) / 3000f;
        for (int i = 0; i < 56; i++) g.fill(cx0 + 2 + i, y + 46, cx0 + 3 + i, y + 60, java.awt.Color.HSBtoRGB(hue + i / 56f, 0.75f, 1f) | 0xFF000000);
        text(g, "RAINBOW", cx0 + 2 + (56 - w("RAINBOW", 0.6f, true)) / 2, y + 50, -15658735, 0.6f, true);
        hit(cx0 + 2, y + 46, 56, 14, () -> { color3d = "rainbow"; hex3d.value = ""; });
        int hx = cx0 + 66, hw = Math.max(50, x + cw - hx - 20);
        if (hx + hw <= x + cw) {
            boolean foc = focused == hex3d;
            box(g, hx, y + 44, hw, 18, FIELD, foc ? accent : BORDER);
            String shown = hex3d.value.isEmpty() && !foc ? (rb ? "#hex" : "#" + color3d) : hex3d.value;
            text(g, shown, hx + 6, y + 49, hex3d.value.isEmpty() && !foc ? MUTED : -1, 0.74f, false);
            if (!rb) OverviewScreen.round(g, hx + hw + 4, y + 46, 14, 14, 2, 0xFF000000 | parseHex(color3d));
            hit(hx, y + 44, hw, 18, () -> focused = hex3d);
        }

        button(g, "PLACE WHERE I'M STANDING", x, y + 68, cw, 18, true, -1, new3d.onEnter);
        int ly = y + 94;
        int bottom = py + ph - 34;
        for (int i = 0; i < StreamTools.text3d.size() && ly < bottom - 16; i++, ly += 18) {
            Text3D.Entry en = Text3D.parse(StreamTools.text3d.get(i));
            String label = en == null ? StreamTools.text3d.get(i)
                    : en.text() + "   (" + Math.round(en.x()) + ", " + Math.round(en.y()) + ", " + Math.round(en.z()) + ")";
            box(g, x, ly, cw, 16, FIELD, BORDER);
            int dot = en == null ? -1 : en.color().equalsIgnoreCase("rainbow")
                    ? java.awt.Color.HSBtoRGB((System.currentTimeMillis() % 3000L) / 3000f, 0.75f, 1f) | 0xFF000000 : 0xFF000000 | parseHex(en.color());
            OverviewScreen.round(g, x + 6, ly + 4, 8, 8, 2, dot);
            text(g, fit(label, cw - 84, 0.74f), x + 19, ly + 4, -1, 0.74f, false);
            final int idx = i;
            button(g, "REMOVE", x + cw - 56, ly + 1, 54, 14, false, RED, () -> Text3D.remove(idx));
        }
        if (!Text3D.error.isEmpty()) text(g, Text3D.error, x, bottom - 12, RED, 0.66f, false);
        else if (StreamTools.text3d.isEmpty()) text(g, "Nothing placed yet. It stays where you put it in this world.", x, ly + 2, MUTED, 0.66f, false);
        if (!StreamTools.text3d.isEmpty()) {
            boolean sure = armed.equals("clear3d");
            button(g, sure ? "CLICK AGAIN" : "CLEAR ALL", px + 12, py + ph - 26, 100, 16, false, RED, () -> {
                if (armed.equals("clear3d")) { Text3D.clear(); armed = ""; } else armed = "clear3d";
            });
        }
    }

    private static int parseHex(String h) {
        try { return Integer.parseInt(h, 16) & 0xFFFFFF; } catch (Exception e) { return 0xFFFFFF; }
    }

    // ---------- input ----------

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (e.button() != 0) return super.mouseClicked(e, dbl);
        List<Hit> list = new ArrayList<>(hits);
        for (int i = list.size() - 1; i >= 0; i--) {
            Hit h = list.get(i);
            if (e.x() < h.x() || e.x() >= h.x() + h.w() || e.y() < h.y() || e.y() >= h.y() + h.h()) continue;
            String before = armed;
            focused = null;
            h.run().run();
            if (!before.isEmpty() && armed.equals(before)) armed = "";
            return true;
        }
        focused = null;
        armed = "";
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int key = e.key();
        if (focused != null) {
            Field f = focused;
            switch (key) {
                case 256 -> focused = null;
                case 259 -> {
                    if (!f.value.isEmpty()) {
                        f.value = f.value.substring(0, f.value.length() - 1);
                        f.onChange.accept(f.value);
                    }
                }
                case 257, 335 -> f.onEnter.run();
                case 86 -> {
                    if ((e.modifiers() & 2) != 0) for (char c : this.minecraft.keyboardHandler.getClipboard().toCharArray()) type(f, c);
                }
                default -> { }
            }
            return true;
        }
        if (key == 256) { onClose(); return true; }
        return super.keyPressed(e);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        if (focused == null) return super.charTyped(e);
        for (char c : Character.toString(e.codepoint()).toCharArray()) type(focused, c);
        return true;
    }

    private void type(Field f, char c) {
        if (f.value.length() >= f.max || !f.ok.test(c)) return;
        f.value += c;
        f.onChange.accept(f.value);
    }

    @Override
    public void onClose() {
        StreamTools.save();
        this.minecraft.setScreen(back);
    }
}

package dev.profit.dashboard;

import java.util.ArrayDeque;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * On-screen counters: CPS, FPS and a keyboard (WASD, mouse buttons, space).
 * Turned on in Settings > Counters, moved in the Overlay editor. Display only.
 */
final class Counters {
    private Counters() { }

    private static final int BG = 0xB0101318, BORDER = 0x60FFFFFF;
    private static final ArrayDeque<Long> LEFT = new ArrayDeque<>(), RIGHT = new ArrayDeque<>();
    private static boolean wasLeft, wasRight;

    /** Counts mouse presses in the last second. Called every frame. */
    private static void countClicks(Minecraft mc) {
        long now = System.currentTimeMillis();
        boolean l = mc.options.keyAttack.isDown(), r = mc.options.keyUse.isDown();
        if (l && !wasLeft) LEFT.add(now);
        if (r && !wasRight) RIGHT.add(now);
        wasLeft = l;
        wasRight = r;
        while (!LEFT.isEmpty() && now - LEFT.peek() > 1000L) LEFT.poll();
        while (!RIGHT.isEmpty() && now - RIGHT.peek() > 1000L) RIGHT.poll();
    }

    private static int color() { return 0xFF000000 | Settings.S.counterColor; }

    private static float size() { return OverlayGeometry.scale(Settings.S.counterSize); }

    static String cpsText() {
        return Settings.S.cpsRight ? LEFT.size() + " | " + RIGHT.size() + " CPS" : LEFT.size() + " CPS";
    }

    static String fpsText() { return Minecraft.getInstance().getFps() + " FPS"; }

    // ---------- where they are ----------

    private static OverlayGeometry.Box textBox(Minecraft mc, int x, int y, String sample) {
        float s = size();
        int w = Math.round((Fonts.width(mc.font, sample, 1.0f, true) + 14) * s);
        int h = Math.round(16 * s);
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        return new OverlayGeometry.Box(OverlayGeometry.clamp(x, w, sw), OverlayGeometry.clamp(y, h, sh), w, h);
    }

    static OverlayGeometry.Box cpsBounds(Minecraft mc) {
        return textBox(mc, Settings.S.cpsX, Settings.S.cpsY, Settings.S.cpsRight ? "88 | 88 CPS" : "88 CPS");
    }

    static OverlayGeometry.Box fpsBounds(Minecraft mc) {
        return textBox(mc, Settings.S.fpsX, Settings.S.fpsY, "888 FPS");
    }

    static final int KEY = 18, GAP = 2, FULL = KEY * 3 + GAP * 2;

    static OverlayGeometry.Box keysBounds(Minecraft mc) {
        float s = size();
        int w = Math.round(FULL * s), h = Math.round((KEY * 3 + 10 + GAP * 3) * s);
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        return new OverlayGeometry.Box(OverlayGeometry.clamp(Settings.S.keysX, w, sw), OverlayGeometry.clamp(Settings.S.keysY, h, sh), w, h);
    }

    // ---------- drawing ----------

    static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        countClicks(mc);
        if (mc.gui.hud.isHidden() || mc.player == null) return;
        Settings st = Settings.S;
        if (st.cpsShow) label(g, mc.font, cpsBounds(mc), cpsText(), st.cpsBg);
        if (st.fpsShow) label(g, mc.font, fpsBounds(mc), fpsText(), st.fpsBg);
        if (st.keysShow) keyboard(g, mc, keysBounds(mc), st.keysBg);
    }

    private static void label(GuiGraphicsExtractor g, Font f, OverlayGeometry.Box b, String text, boolean bg) {
        float s = size();
        g.pose().pushMatrix();
        g.pose().translate(b.x(), b.y());
        g.pose().scale(s, s);
        int w = Math.round(b.w() / s);
        if (bg) {
            OverviewScreen.round(g, 0, 0, w, 16, 3, BORDER);
            OverviewScreen.round(g, 1, 1, w - 2, 14, 2, BG);
        }
        int tw = Fonts.width(f, text, 1.0f, true);
        Fonts.draw(g, f, text, (w - tw) / 2, 4, color(), 1.0f, true);
        g.pose().popMatrix();
    }

    private static void keyboard(GuiGraphicsExtractor g, Minecraft mc, OverlayGeometry.Box b, boolean bg) {
        float s = size();
        g.pose().pushMatrix();
        g.pose().translate(b.x(), b.y());
        g.pose().scale(s, s);
        var o = mc.options;
        key(g, mc.font, o.keyUp, "W", KEY + GAP, 0, KEY, KEY, bg);
        key(g, mc.font, o.keyLeft, "A", 0, KEY + GAP, KEY, KEY, bg);
        key(g, mc.font, o.keyDown, "S", KEY + GAP, KEY + GAP, KEY, KEY, bg);
        key(g, mc.font, o.keyRight, "D", (KEY + GAP) * 2, KEY + GAP, KEY, KEY, bg);
        int half = (FULL - GAP) / 2, ry = (KEY + GAP) * 2;
        key(g, mc.font, o.keyAttack, "LMB", 0, ry, half, KEY, bg);
        key(g, mc.font, o.keyUse, "RMB", half + GAP, ry, FULL - half - GAP, KEY, bg);
        ry += KEY + GAP;
        boolean down = o.keyJump.isDown();
        box(g, 0, ry, FULL, 10, down, bg);
        g.fill(FULL / 2 - 8, ry + 5, FULL / 2 + 8, ry + 6, down ? 0xFF101318 : color());
        g.pose().popMatrix();
    }

    private static void key(GuiGraphicsExtractor g, Font f, KeyMapping k, String label, int x, int y, int w, int h, boolean bg) {
        boolean down = k.isDown();
        box(g, x, y, w, h, down, bg);
        float sc = label.length() > 1 ? 0.75f : 1.0f;
        int tw = Fonts.width(f, label, sc, true);
        Fonts.draw(g, f, label, x + (w - tw) / 2, y + (h - Math.round(8 * sc)) / 2, down ? 0xFF101318 : color(), sc, true);
    }

    private static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean down, boolean bg) {
        if (down) {
            OverviewScreen.round(g, x, y, w, h, 3, color());
        } else if (bg) {
            OverviewScreen.round(g, x, y, w, h, 3, BORDER);
            OverviewScreen.round(g, x + 1, y + 1, w - 2, h - 2, 2, BG);
        }
    }
}

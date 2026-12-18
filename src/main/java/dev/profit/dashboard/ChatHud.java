package dev.profit.dashboard;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The stream chat box: on your screen (moved in the Overlay editor) and in the Stream chat screen. */
final class ChatHud {
    private ChatHud() { }

    static final int W = 200, H = 110;
    private static final int BG = 0xB0101318, BORDER = -14934485, TEXT = -1052689, MUTED = -9538685;

    static OverlayGeometry.Box bounds(Minecraft mc) {
        float s = OverlayGeometry.scale(Settings.S.chatSize);
        int w = Math.round(W * s), h = Math.round(H * s);
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        return new OverlayGeometry.Box(OverlayGeometry.clamp(Settings.S.chatX, w, sw), OverlayGeometry.clamp(Settings.S.chatY, h, sh), w, h);
    }

    /** True when the box should be on screen (also while the Overlay editor is open, so you can move it). */
    static boolean active() {
        return Settings.S.chatOnScreen && (TwitchChat.connected() || !TwitchChat.snapshot().isEmpty());
    }

    static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.hud.isHidden() || mc.player == null) return;
        if (!Settings.S.chatOnScreen) return;
        boolean editing = mc.gui.screen() instanceof OverlayEditorScreen;
        if (!active() && !editing) return;
        OverlayGeometry.Box b = bounds(mc);
        float s = OverlayGeometry.scale(Settings.S.chatSize);
        g.pose().pushMatrix();
        g.pose().translate(b.x(), b.y());
        g.pose().scale(s, s);
        box(g, mc.font, 0, 0, W, H, TwitchChat.snapshot(), true);
        g.pose().popMatrix();
    }

    /** Newest message at the bottom, older ones above, long ones wrapped. */
    static void box(GuiGraphicsExtractor g, Font f, int x, int y, int w, int h, List<TwitchChat.Msg> msgs, boolean bg) {
        if (bg) {
            OverviewScreen.round(g, x, y, w, h, 4, BORDER);
            OverviewScreen.round(g, x + 1, y + 1, w - 2, h - 2, 3, BG);
        }
        int lh = 10;
        int bottom = y + h - 6 - lh + 2;
        g.enableScissor(x + 1, y + 3, x + w - 1, y + h - 3);
        if (msgs.isEmpty()) {
            Fonts.draw(g, f, "Chat shows here", x + 7, bottom, MUTED, 0.9f, false);
        }
        for (int i = msgs.size() - 1; i >= 0 && bottom > y - lh; i--) {
            TwitchChat.Msg m = msgs.get(i);
            String name = m.name() + ": ";
            int nameW = Fonts.width(f, name, 0.9f, true);
            List<String> lines = wrap(f, m.text(), w - 14, nameW);
            int top = bottom - (lines.size() - 1) * lh;
            Fonts.draw(g, f, name, x + 7, top, m.color(), 0.9f, true);
            for (int j = 0; j < lines.size(); j++) {
                Fonts.draw(g, f, lines.get(j), x + 7 + (j == 0 ? nameW : 0), top + j * lh, TEXT, 0.9f, false);
            }
            bottom = top - lh;
        }
        g.disableScissor();
    }

    private static List<String> wrap(Font f, String text, int width, int firstIndent) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int limit = width - firstIndent;
        for (String word : text.split(" ")) {
            String test = cur.length() == 0 ? word : cur + " " + word;
            if (Fonts.width(f, test, 0.9f, false) > limit && cur.length() > 0) {
                out.add(cur.toString());
                cur = new StringBuilder(word);
                limit = width;
            } else {
                cur = new StringBuilder(test);
            }
        }
        out.add(cur.toString());
        return out;
    }
}

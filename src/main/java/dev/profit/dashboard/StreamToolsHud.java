package dev.profit.dashboard;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

/** Draws the stream tools on your screen (timer, text, picture), and the screen to move / resize them. */
final class StreamToolsHud {
    private StreamToolsHud() { }

    static final int PANEL = 0xE6101318, BORDER = -14934485;
    static boolean preview = false;   // while moving: show every plate, even empty ones

    enum Plate { TIMER, TEXT, IMAGE }

    static Font font() { return Minecraft.getInstance().font; }

    /** x, y, w, h of a plate, or null if it's off. */
    static int[] bounds(Plate p) {
        Font f = font();
        switch (p) {
            case TIMER: {
                if (!StreamTools.timerShow) return null;
                float s = StreamTools.timerSize;
                int w = Math.round((Fonts.width(f, StreamTools.clock(Math.max(StreamTools.timerDur, 600_000L)), 2.25f, true) * 1.2f + 20) * s);
                if (!StreamTools.timerLabel.isEmpty()) w = Math.max(w, Math.round((Fonts.width(f, StreamTools.timerLabel.toUpperCase(), 0.9f, true) + 20) * s));
                int h = Math.round((StreamTools.timerLabel.isEmpty() ? 34 : 44) * s);
                return new int[]{StreamTools.timerX, StreamTools.timerY, w, h};
            }
            case TEXT: {
                if (!StreamTools.textShow) return null;
                float s = StreamTools.textSize;
                int w = 80;
                for (String line : StreamTools.texts) w = Math.max(w, Math.round((Fonts.width(f, line, 1.25f, true) + 16) * s));
                int h = Math.round((Math.max(1, StreamTools.texts.size()) * 13 + 8) * s);
                return new int[]{StreamTools.textX, StreamTools.textY, w, h};
            }
            case IMAGE: {
                if (!StreamTools.imageShow || StreamTools.image.isEmpty()) return null;
                StreamTools.Tex t = StreamTools.picture(StreamTools.image);
                int h = t == null ? StreamTools.imageW : Math.round(StreamTools.imageW * (float) t.h() / t.w());
                return new int[]{StreamTools.imageX, StreamTools.imageY, StreamTools.imageW, h};
            }
        }
        return null;
    }

    static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        StreamTools.tickTimer();
        if (mc.options.hideGui || mc.player == null) return;
        if (mc.screen instanceof EditScreen) return;   // the edit screen draws them itself
        draw(g);
    }

    static void draw(GuiGraphicsExtractor g) {
        Font f = font();
        int[] b = bounds(Plate.IMAGE);
        if (b != null) {
            StreamTools.Tex t = StreamTools.picture(StreamTools.image);
            if (t != null) g.blit(RenderPipelines.GUI_TEXTURED, t.id(), b[0], b[1], 0f, 0f, b[2], b[3], t.w(), t.h(), t.w(), t.h());
            else if (preview) OverviewScreen.round(g, b[0], b[1], b[2], b[3], 4, 0x60FFFFFF);
        }

        b = bounds(Plate.TIMER);
        boolean timerIdle = !StreamTools.timerRunning && StreamTools.timerLeft == StreamTools.timerDur;
        if (b != null && (!timerIdle || preview)) {
            panel(g, b);
            g.pose().pushMatrix();
            g.pose().translate(b[0], b[1]);
            g.pose().scale(StreamTools.timerSize, StreamTools.timerSize);
            boolean label = !StreamTools.timerLabel.isEmpty();
            if (label) Fonts.draw(g, f, StreamTools.timerLabel.toUpperCase(), 10, 7, -7696482, 0.9f, true);
            int color = StreamTools.timerLeft == 0 ? -41385 : -1;
            float clockTop = label ? 19f : 9f;   // where the digits' tops should sit
            g.pose().pushMatrix();
            g.pose().translate(10f, clockTop - 1.2f * Fonts.capTop(2.25f));
            g.pose().scale(1.2f, 1.2f);
            Fonts.draw(g, f, StreamTools.clock(StreamTools.timerLeft), 0, 0, color, 2.25f, true);
            g.pose().popMatrix();
            g.pose().popMatrix();
        }

        b = bounds(Plate.TEXT);
        if (b != null && (!StreamTools.texts.isEmpty() || preview)) {
            panel(g, b);
            List<String> lines = StreamTools.texts.isEmpty() ? List.of("Text on screen") : StreamTools.texts;
            g.pose().pushMatrix();
            g.pose().translate(b[0], b[1]);
            g.pose().scale(StreamTools.textSize, StreamTools.textSize);
            for (int i = 0; i < lines.size(); i++) Fonts.draw(g, f, lines.get(i), 8, 5 + i * 13, -1, 1.25f, true);
            g.pose().popMatrix();
        }
    }

    private static void panel(GuiGraphicsExtractor g, int[] b) {
        OverviewScreen.round(g, b[0], b[1], b[2], b[3], 4, BORDER);
        OverviewScreen.round(g, b[0] + 1, b[1] + 1, b[2] - 2, b[3] - 2, 3, PANEL);
    }

    /** Drag a plate to move it, drag the picture's corner to resize, scroll over one to change its size. */
    static final class EditScreen extends Screen {
        private final Screen back;
        private Plate dragging;
        private boolean resizing;
        private double offX, offY;

        EditScreen(Screen back) {
            super(Component.literal("Move stream tools"));
            this.back = back;
        }

        @Override
        public boolean isPauseScreen() { return false; }

        @Override
        public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float f) {
            g.fill(0, 0, this.width, this.height, 0x40000000);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float f) {
            super.extractRenderState(g, mx, my, f);
            preview = true;
            StreamTools.tickTimer();
            draw(g);
            for (Plate p : Plate.values()) {
                int[] b = bounds(p);
                if (b == null) continue;
                int c = Ui.inside(mx, my, b) || p == dragging ? -1 : 0x80FFFFFF;
                g.fill(b[0] - 1, b[1] - 1, b[0] + b[2] + 1, b[1], c);
                g.fill(b[0] - 1, b[1] + b[3], b[0] + b[2] + 1, b[1] + b[3] + 1, c);
                g.fill(b[0] - 1, b[1], b[0], b[1] + b[3], c);
                g.fill(b[0] + b[2], b[1], b[0] + b[2] + 1, b[1] + b[3], c);
                if (p == Plate.IMAGE) g.fill(b[0] + b[2] - 4, b[1] + b[3] - 4, b[0] + b[2] + 1, b[1] + b[3] + 1, c);
            }
            String hint = "Drag to move. Drag the picture's corner to resize. Scroll over the timer or text to resize. Esc when done.";
            Fonts.draw(g, this.font, hint, (this.width - Fonts.width(this.font, hint, 1f, false)) / 2, this.height - 16, -1, 1f, false);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
            if (e.button() != 0) return false;
            Plate[] all = Plate.values();
            for (int i = all.length - 1; i >= 0; i--) {
                int[] b = bounds(all[i]);
                if (b == null || !Ui.inside(e.x(), e.y(), new int[]{b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2})) continue;
                dragging = all[i];
                resizing = all[i] == Plate.IMAGE && e.x() >= b[0] + b[2] - 6 && e.y() >= b[1] + b[3] - 6;
                offX = resizing ? b[0] + b[2] - e.x() : e.x() - b[0];
                offY = resizing ? b[1] + b[3] - e.y() : e.y() - b[1];
                return true;
            }
            return false;
        }

        @Override
        public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
            if (dragging == null) return false;
            int[] b = bounds(dragging);
            if (b == null) return false;
            if (resizing) {
                StreamTools.imageW = Math.max(24, (int) (e.x() + offX - b[0]));
                return true;
            }
            int x = (int) Math.max(0, Math.min(this.width - b[2], e.x() - offX));
            int y = (int) Math.max(0, Math.min(this.height - b[3], e.y() - offY));
            switch (dragging) {
                case TIMER -> { StreamTools.timerX = x; StreamTools.timerY = y; }
                case TEXT -> { StreamTools.textX = x; StreamTools.textY = y; }
                case IMAGE -> { StreamTools.imageX = x; StreamTools.imageY = y; }
            }
            return true;
        }

        @Override
        public boolean mouseReleased(MouseButtonEvent e) {
            if (dragging != null) StreamTools.save();
            dragging = null;
            resizing = false;
            return true;
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double sx, double sy) {
            float step = sy > 0 ? 0.1f : -0.1f;
            for (Plate p : Plate.values()) {
                int[] b = bounds(p);
                if (b == null || !Ui.inside(mx, my, b)) continue;
                if (p == Plate.TIMER) StreamTools.timerSize = clamp(StreamTools.timerSize + step, 0.5f, 3f);
                else if (p == Plate.TEXT) StreamTools.textSize = clamp(StreamTools.textSize + step, 0.5f, 3f);
                else continue;
                StreamTools.save();
                return true;
            }
            return false;
        }

        private static float clamp(float v, float lo, float hi) {
            return Math.max(lo, Math.min(hi, Math.round(v * 10) / 10f));
        }

        @Override
        public boolean keyPressed(KeyEvent e) {
            if (e.key() == 256) { onClose(); return true; }
            return super.keyPressed(e);
        }

        @Override
        public void onClose() {
            preview = false;
            StreamTools.save();
            this.minecraft.setScreen(back);
        }
    }

    static final class Ui {
        private Ui() { }
        static boolean inside(double mx, double my, int[] b) {
            return mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
        }
    }
}

/*
 * Decompiled with CFR 0.153-local.
 * 
 * Could not load the following classes:
 *  net.minecraft.client.gui.GuiGraphicsExtractor
 */
package dev.profit.dashboard;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class Scenes {
    public static final String[] NAMES = new String[]{"Winter Pine & Lights"};
    private static int clipL = Integer.MIN_VALUE;
    private static int clipR = Integer.MAX_VALUE;

    private Scenes() {
    }

    private static double rnd(int i, int salt) {
        double v = Math.sin((double)i * 12.9898 + (double)salt * 78.233) * 43758.5453;
        return v - Math.floor(v);
    }

    private static int mix(int a, int b, double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        int r = (int)((double)(a >> 16 & 0xFF) + (double)((b >> 16 & 0xFF) - (a >> 16 & 0xFF)) * t);
        int g = (int)((double)(a >> 8 & 0xFF) + (double)((b >> 8 & 0xFF) - (a >> 8 & 0xFF)) * t);
        int bl = (int)((double)(a & 0xFF) + (double)((b & 0xFF) - (a & 0xFF)) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    private static int alpha(int c, int a) {
        return Math.max(0, Math.min(255, a)) << 24 | c & 0xFFFFFF;
    }

    /** Anything that can fill a rectangle: the screen, or the picture we draw the background into once. */
    public interface Painter {
        void fill(int x0, int y0, int x1, int y1, int argb);
    }

    // The background never moves, so it's drawn ONCE into a picture and that picture is shown every frame
    // (thousands of little rectangles per frame before; now one image). Redrawn only if the size changes.
    private static final net.minecraft.resources.Identifier BG_ID = net.minecraft.resources.Identifier.fromNamespaceAndPath("bettors_dashboard", "winter_bg");
    private static net.minecraft.client.renderer.texture.DynamicTexture bgTex;
    private static int bgW = -1, bgH = -1;

    public static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int idx, long now) {
        if (w <= 0 || h <= 0) {
            return;
        }
        try {
            if (bgTex == null || bgW != w || bgH != h) {
                int[] px = new int[w * h];
                final int W = w, H = h;
                Painter buf = (x0, y0, x1, y1, c) -> {
                    int a = c >>> 24;
                    if (a == 0) return;
                    x0 = Math.max(0, x0); y0 = Math.max(0, y0); x1 = Math.min(W, x1); y1 = Math.min(H, y1);
                    for (int yy = y0; yy < y1; yy++) {
                        int row = yy * W;
                        for (int xx = x0; xx < x1; xx++) {
                            if (a == 255) { px[row + xx] = c; continue; }
                            int d = px[row + xx];
                            int r = (((c >> 16) & 255) * a + ((d >> 16) & 255) * (255 - a)) / 255;
                            int gg = (((c >> 8) & 255) * a + ((d >> 8) & 255) * (255 - a)) / 255;
                            int b = ((c & 255) * a + (d & 255) * (255 - a)) / 255;
                            px[row + xx] = 0xFF000000 | r << 16 | gg << 8 | b;
                        }
                    }
                };
                Scenes.winterPine(buf, 0, 0, w, h, 0.0);
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                if (bgTex != null) mc.getTextureManager().release(BG_ID);
                bgTex = new net.minecraft.client.renderer.texture.DynamicTexture("Dashboard background", w, h, true);
                com.mojang.blaze3d.platform.NativeImage img = bgTex.getPixels();
                for (int yy = 0; yy < h; yy++) for (int xx = 0; xx < w; xx++) img.setPixel(xx, yy, px[yy * w + xx] | 0xFF000000);
                bgTex.upload();
                mc.getTextureManager().register(BG_ID, bgTex);
                bgW = w;
                bgH = h;
            }
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, BG_ID, x, y, 0f, 0f, w, h, w, h);
        } catch (Throwable t) {
            Scenes.winterPine(g::fill, x, y, w, h, 0.0);   // fallback: draw it the old way
        }
    }

    public static void stringLights(GuiGraphicsExtractor g, int x, int y, int w, double t) {
        Scenes.stringLights((Painter) g::fill, x, y, w, t);
    }


    private static void winterPine(Painter g, int x, int y, int w, int h, double t) {
        Scenes.sky(g, x, y, w, h, 1708608, 3878016);
        Scenes.stars(g, x, y, w, h * 2 / 3, 40, t, 0xFFFFFF);
        Scenes.sleigh(g, x, y, w, h, t);
        int ground = y + h * 82 / 100;
        Scenes.hills(g, x, ground - h / 14, w, y + h, -7435836, h / 30, 0.012, 1);
        Scenes.pineRow(g, x, w, ground, h * 30 / 100, 9, -14016160, -14016160, 2, t);
        Scenes.pineRow(g, x, w, ground + h / 30, h * 38 / 100, 7, -11910776, -11910776, 3, t);
        g.fill(x, ground + h / 12, x + w, y + h, -4672292);
        Scenes.pineRow(g, x, w, y + h, h * 48 / 100, 5, -3159066, -724230, 4, t);
        Scenes.treeLights(g, x, w, y + h, h * 48 / 100, 5, 4, t);
        Scenes.snow(g, x, y, w, h, 90, t, 1);
        Scenes.stringLights(g, x, y, w, t);
    }








    private static void sky(Painter g, int x, int y, int w, int h, int top, int bottom) {
        for (int i = 0; i < h; i += 3) {
            g.fill(x, y + i, x + w, y + Math.min(h, i + 3), Scenes.mix(top, bottom, (double)i / (double)Math.max(1, h)));
        }
    }

    private static void stars(Painter g, int x, int y, int w, int h, int n, double t, int color) {
        for (int i = 0; i < n; ++i) {
            int sx = x + (int)(Scenes.rnd(i, 1) * (double)w);
            int sy = y + (int)(Scenes.rnd(i, 2) * (double)h);
            double tw = 0.5 + 0.5 * Math.sin(t * (1.0 + Scenes.rnd(i, 5) * 2.0) + (double)i);
            g.fill(sx, sy, sx + 1, sy + 1, Scenes.alpha(color, (int)(60.0 + 160.0 * tw)));
        }
    }

    private static void hills(Painter g, int x, int base, int w, int bottom, int color, int amp, double freq, int seed) {
        for (int px = 0; px < w; px += 2) {
            double v = Math.sin((double)px * freq + (double)seed * 1.7) * 0.6 + Math.sin((double)px * freq * 2.3 + (double)seed) * 0.4;
            int top = base - (int)(v * (double)amp);
            g.fill(x + px, top, x + px + 2, bottom, color);
        }
    }

    private static void pineRow(Painter g, int x, int w, int baseY, int height, int count, int color, int snow, int seed, double t) {
        for (int i = 0; i < count; ++i) {
            double jitter = (Scenes.rnd(i, seed) - 0.5) * 0.5;
            int cx = x + (int)((double)w * (((double)i + 0.5 + jitter) / (double)count));
            int th = (int)((double)height * (0.75 + Scenes.rnd(i, seed + 1) * 0.25));
            Scenes.pine(g, cx, baseY, th, color, snow);
        }
    }

    private static void pine(Painter g, int cx, int baseY, int th, int color, int snow) {
        int top = baseY - th;
        int trunkH = Math.max(2, th / 10);
        g.fill(cx - Math.max(1, th / 30), baseY - trunkH, cx + Math.max(1, th / 30) + 1, baseY, color);
        int bodyH = th - trunkH;
        for (int tier = 0; tier < 3; ++tier) {
            int ty = top + tier * bodyH / 4;
            int tH = bodyH / 2;
            int maxHalf = (int)((double)th * (0.16 + (double)tier * 0.06));
            for (int r = 0; r < tH; r += 2) {
                int half = Math.max(1, maxHalf * r / Math.max(1, tH));
                int yy = ty + r;
                if (snow == color) {
                    g.fill(cx - half, yy, cx + half + 1, yy + 2, color);
                    continue;
                }
                g.fill(cx - half, yy, cx + half + 1, yy + 2, color);
                g.fill(cx - half, yy, cx + half / 3, yy + 2, snow);
            }
        }
    }

    private static void treeLights(Painter g, int x, int w, int baseY, int height, int count, int seed, double t) {
        int[] cols = new int[]{-42386, -11870592, -10777345, -11686};
        for (int i = 0; i < count; ++i) {
            double jitter = (Scenes.rnd(i, seed) - 0.5) * 0.5;
            int cx = x + (int)((double)w * (((double)i + 0.5 + jitter) / (double)count));
            int th = (int)((double)height * (0.75 + Scenes.rnd(i, seed + 1) * 0.25));
            for (int k = 0; k < 8; ++k) {
                double fy = 0.2 + (double)k * 0.09;
                int by = baseY - th + (int)((double)th * fy);
                int half = (int)((double)th * 0.2 * fy);
                int bx = cx + (int)((Scenes.rnd(i * 8 + k, 9) - 0.5) * 2.0 * (double)half);
                boolean on = Math.sin(t * 2.0 + (double)(i * 3) + (double)k) > -0.3;
                int c = cols[(i + k) % cols.length];
                if (on) {
                    g.fill(bx - 2, by - 2, bx + 3, by + 3, Scenes.alpha(c, 60));
                }
                g.fill(bx - 1, by - 1, bx + 2, by + 2, on ? c : Scenes.alpha(c, 120));
            }
        }
    }

    public static void stringLights(Painter g, int x, int y, int w, double t) {
        int[] cols = new int[]{-42386, -11870592, -10777345, -11686, -4158721};
        int span = 64;
        for (int px = 0; px < w; px += 2) {
            double f = (double)(px % span) / (double)span;
            int sag = (int)(Math.sin(f * Math.PI) * 3.0);
            g.fill(x + px, y + 1 + sag, x + px + 2, y + 2 + sag, -14015424);
        }
        int i = 0;
        while (i * 16 < w) {
            int bx = x + i * 16 + 8;
            double f = (double)((i * 16 + 8) % span) / (double)span;
            int by = y + 2 + (int)(Math.sin(f * Math.PI) * 3.0);
            double tw = 0.55 + 0.45 * Math.sin(t * 2.5 + (double)i * 1.9);
            int c = cols[i % cols.length];
            g.fill(bx - 3, by - 1, bx + 4, by + 6, Scenes.alpha(c, (int)(55.0 * tw)));
            g.fill(bx - 1, by, bx + 2, by + 4, Scenes.alpha(c, (int)(140.0 + 115.0 * tw)));
            g.fill(bx - 1, by - 1, bx + 2, by, -12962736);
            ++i;
        }
    }

    private static void snow(Painter g, int x, int y, int w, int h, int n, double t, int seed) {
        for (int i = 0; i < n; ++i) {
            double speed = 8.0 + Scenes.rnd(i, seed + 40) * 14.0;
            double sx = Scenes.rnd(i, seed + 41) * (double)w + Math.sin(t * 0.8 + (double)i) * 8.0;
            double sy = (Scenes.rnd(i, seed + 42) * (double)h + t * speed) % (double)h;
            int sz = Scenes.rnd(i, seed + 43) > 0.7 ? 2 : 1;
            int px = x + (int)((sx % (double)w + (double)w) % (double)w);
            int py = y + (int)sy;
            g.fill(px, py, px + sz, py + sz, Scenes.alpha(0xFFFFFF, 140 + (int)(Scenes.rnd(i, seed + 44) * 110.0)));
        }
    }

    private static void sleigh(Painter g, int x, int y, int w, int h, double t) {
        Scenes.sleighAcross(g, x, y + h / 8, w, t, -15462870, 40.0);
    }

    private static void cfill(Painter g, int x0, int y0, int x1, int y1, int c) {
        x0 = Math.max(x0, clipL);
        if ((x1 = Math.min(x1, clipR)) > x0) {
            g.fill(x0, y0, x1, y1, c);
        }
    }

    public static void sleighAcross(Painter g, int x, int y, int w, double t, int c, double cycle) {
        double p = t % cycle / 14.0;
        if (p > 1.0) {
            return;
        }
        clipL = x;
        clipR = x + w;
        int sx = x + w + 60 - (int)(p * (double)(w + 140));
        int sy = y + (int)(Math.sin(p * Math.PI * 2.0) * 6.0);
        Scenes.cfill(g, sx + 22, sy - 4, sx + 38, sy + 3, c);
        Scenes.cfill(g, sx + 20, sy - 1, sx + 23, sy + 3, c);
        Scenes.cfill(g, sx + 34, sy - 8, sx + 38, sy - 4, c);
        Scenes.cfill(g, sx + 20, sy + 5, sx + 40, sy + 6, c);
        Scenes.cfill(g, sx + 27, sy - 9, sx + 32, sy - 4, c);
        Scenes.cfill(g, sx + 28, sy - 12, sx + 31, sy - 9, c);
        for (int k = 0; k < 3; ++k) {
            int rx = sx - k * 16;
            int ry = sy - 2 + (int)(Math.sin(t * 6.0 + (double)k) * 1.5);
            Scenes.cfill(g, rx + 2, ry - 3, rx + 12, ry + 1, c);
            Scenes.cfill(g, rx, ry - 7, rx + 3, ry - 2, c);
            Scenes.cfill(g, rx - 1, ry - 10, rx, ry - 7, c);
            Scenes.cfill(g, rx + 2, ry - 10, rx + 3, ry - 7, c);
            boolean step = Math.sin(t * 10.0 + (double)k) > 0.0;
            Scenes.cfill(g, rx + 3, ry + 1, rx + 4, ry + (step ? 4 : 3), c);
            Scenes.cfill(g, rx + 10, ry + 1, rx + 11, ry + (step ? 3 : 4), c);
            Scenes.cfill(g, rx + 12, ry - 2, rx + 20, ry - 1, Scenes.alpha(c, 160));
        }
        clipL = Integer.MIN_VALUE;
        clipR = Integer.MAX_VALUE;
    }

}


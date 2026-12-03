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
    private static int bgW = -1, bgH = -1, bgTheme = -1;

    /** Dashboard themes (Settings \u2192 General \u2192 Dashboard theme). */
    public static final String[] THEMES = {"Winter Pine", "Aurora", "Sunset", "Deep Sea", "Midnight", "Plain"};

    public static void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int idx, long now) {
        if (w <= 0 || h <= 0) {
            return;
        }
        try {
            int theme = Math.floorMod(idx, THEMES.length);
            if (bgTex == null || bgW != w || bgH != h || bgTheme != theme) {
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
                Scenes.scene(buf, theme, 0, 0, w, h);
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                if (bgTex != null) mc.getTextureManager().release(BG_ID);
                bgTex = new net.minecraft.client.renderer.texture.DynamicTexture("Dashboard background", w, h, true);
                com.mojang.blaze3d.platform.NativeImage img = bgTex.getPixels();
                for (int yy = 0; yy < h; yy++) for (int xx = 0; xx < w; xx++) img.setPixel(xx, yy, px[yy * w + xx] | 0xFF000000);
                bgTex.upload();
                mc.getTextureManager().register(BG_ID, bgTex);
                bgW = w;
                bgH = h;
                bgTheme = theme;
            }
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, BG_ID, x, y, 0f, 0f, w, h, w, h);
        } catch (Throwable t) {
            Scenes.scene(g::fill, Math.floorMod(idx, THEMES.length), x, y, w, h);   // fallback: draw it the old way
        }
    }

    private static void scene(Painter g, int theme, int x, int y, int w, int h) {
        switch (theme) {
            case 1 -> aurora(g, x, y, w, h);
            case 2 -> sunset(g, x, y, w, h);
            case 3 -> deepSea(g, x, y, w, h);
            case 4 -> midnight(g, x, y, w, h);
            case 5 -> sky(g, x, y, w, h, 0x15171E, 0x0C0E12);
            default -> winterPine(g, x, y, w, h, 0.0);
        }
    }

    /** Filled circle (soft edge). */
    private static void disc(Painter g, int cx, int cy, int r, int rgb, int a) {
        for (int dy = -r; dy <= r; dy++) {
            double half = Math.sqrt(Math.max(0, r * r - dy * dy));
            int hw = (int) half;
            if (hw > 0) g.fill(cx - hw, cy + dy, cx + hw, cy + dy + 1, alpha(rgb, a));
            double frac = half - hw;   // soft edge pixel on each side
            if (frac > 0.05) {
                g.fill(cx - hw - 1, cy + dy, cx - hw, cy + dy + 1, alpha(rgb, (int) (a * frac)));
                g.fill(cx + hw, cy + dy, cx + hw + 1, cy + dy + 1, alpha(rgb, (int) (a * frac)));
            }
        }
    }

    private static void glow(Painter g, int cx, int cy, int r, int rgb, int a) {
        for (int i = 4; i >= 1; i--) disc(g, cx, cy, r + i * r / 3, rgb, a / (i + 2));
    }

    private static void aurora(Painter g, int x, int y, int w, int h) {
        sky(g, x, y, w, h, 0x050B1C, 0x0D2B3B);
        stars(g, x, y, w, h * 2 / 3, 70, 0.0, 0xFFFFFF);
        int[] cols = {0x3DFFA8, 0x4FD8FF, 0xB06CFF};
        for (int band = 0; band < 3; band++) {
            double freq = 0.011 + band * 0.004, phase = band * 2.1;
            for (int px = 0; px < w; px += 2) {
                int cy = y + (int) (h * (0.20 + band * 0.07) + Math.sin(px * freq + phase) * h * 0.06 + Math.sin(px * freq * 2.7) * h * 0.02);
                int len = (int) (h * (0.10 + 0.05 * (0.5 + 0.5 * Math.sin(px * 0.03 + band))));
                for (int k = 0; k < 6; k++) {   // fades upward
                    int y0 = cy - len * (k + 1) / 6, y1 = cy - len * k / 6;
                    g.fill(x + px, y0, x + px + 2, y1, alpha(cols[band], 70 - k * 11));
                }
            }
        }
        int ground = y + h * 84 / 100;
        hills(g, x, ground - h / 16, w, y + h, 0xFF1C3340, h / 26, 0.010, 3);
        pineRow(g, x, w, ground + h / 40, h * 26 / 100, 11, 0xFF0B1820, 0xFF0B1820, 5, 0.0);
        g.fill(x, ground + h / 14, x + w, y + h, 0xFFCFE3EC);
        pineRow(g, x, w, y + h, h * 40 / 100, 6, 0xFF0A141A, 0xFF0A141A, 7, 0.0);
    }

    private static void sunset(Painter g, int x, int y, int w, int h) {
        sky(g, x, y, w, h * 3 / 4, 0x2B1B4D, 0xFF8A4C);
        g.fill(x, y + h * 3 / 4, x + w, y + h, 0xFFFF8A4C);
        int sunY = y + h * 66 / 100;
        glow(g, x + w / 2, sunY, h / 9, 0xFFD27A, 120);
        disc(g, x + w / 2, sunY, h / 9, 0xFFE29A, 255);
        hills(g, x, y + h * 70 / 100, w, y + h, 0xFF8C3B5E, h / 24, 0.008, 2);
        hills(g, x, y + h * 78 / 100, w, y + h, 0xFF5A2547, h / 20, 0.012, 5);
        hills(g, x, y + h * 88 / 100, w, y + h, 0xFF2E1430, h / 18, 0.016, 9);
    }

    private static void deepSea(Painter g, int x, int y, int w, int h) {
        sky(g, x, y, w, h, 0x0E5A7A, 0x03182A);
        for (int i = 0; i < 7; i++) {   // light rays from the surface
            int sx = x + (int) (rnd(i, 61) * w);
            int width = 10 + (int) (rnd(i, 62) * 24);
            for (int yy = 0; yy < h * 3 / 4; yy += 2) {
                int off = yy * 2 / 5;
                g.fill(sx + off, y + yy, sx + off + width, y + yy + 2, alpha(0xBFF3FF, 26 - 26 * yy / (h * 3 / 4)));
            }
        }
        for (int i = 0; i < 40; i++) {   // bubbles
            int bx = x + (int) (rnd(i, 71) * w), by = y + (int) (rnd(i, 72) * h * 0.85);
            int r = 1 + (int) (rnd(i, 73) * 3);
            disc(g, bx, by, r, 0xCFF6FF, 70);
        }
        int bed = y + h * 86 / 100;
        hills(g, x, bed, w, y + h, 0xFF0C2F33, h / 22, 0.013, 4);
        for (int i = 0; i < 14; i++) {   // seaweed
            int sx = x + (int) (rnd(i, 81) * w);
            int len = h / 8 + (int) (rnd(i, 82) * h / 6);
            for (int k = 0; k < len; k += 2) {
                int wob = (int) (Math.sin(k * 0.12 + i) * 3);
                g.fill(sx + wob, bed - k, sx + wob + 2, bed - k + 2, i % 2 == 0 ? 0xFF2E8B7A : 0xFF1F6B5E);
            }
        }
        g.fill(x, y + h - h / 30, x + w, y + h, 0xFF0A2427);
    }

    private static void midnight(Painter g, int x, int y, int w, int h) {
        sky(g, x, y, w, h, 0x02040C, 0x111A38);
        stars(g, x, y, w, h * 3 / 4, 140, 0.0, 0xFFFFFF);
        int mx = x + w * 3 / 4, my = y + h / 5, mr = h / 12;
        glow(g, mx, my, mr, 0xDDE6FF, 90);
        disc(g, mx, my, mr, 0xEEF2FF, 255);
        disc(g, mx - mr / 3, my - mr / 4, mr / 5, 0xC9D1EA, 255);
        disc(g, mx + mr / 3, my + mr / 3, mr / 6, 0xC9D1EA, 255);
        int ground = y + h * 85 / 100;
        hills(g, x, ground - h / 14, w, y + h, 0xFF141C33, h / 22, 0.010, 6);
        pineRow(g, x, w, ground + h / 30, h * 30 / 100, 10, 0xFF070A14, 0xFF070A14, 8, 0.0);
        g.fill(x, ground + h / 12, x + w, y + h, 0xFF070A14);
        snow(g, x, y, w, h, 70, 0.0, 3);
    }

    public static void stringLights(GuiGraphicsExtractor g, int x, int y, int w, double t) {
        Scenes.stringLights((Painter) g::fill, x, y, w, t);
    }


    private static void winterPine(Painter g, int x, int y, int w, int h, double t) {
        Scenes.sky(g, x, y, w, h, 1708608, 3878016);
        Scenes.stars(g, x, y, w, h * 2 / 3, 40, t, 0xFFFFFF);
        int ground = y + h * 82 / 100;
        Scenes.hills(g, x, ground - h / 14, w, y + h, -7435836, h / 30, 0.012, 1);
        Scenes.pineRow(g, x, w, ground, h * 30 / 100, 9, -14016160, -14016160, 2, t);
        Scenes.pineRow(g, x, w, ground + h / 30, h * 38 / 100, 7, -11910776, -11910776, 3, t);
        g.fill(x, ground + h / 12, x + w, y + h, -4672292);
        Scenes.pineRow(g, x, w, y + h, h * 48 / 100, 5, -3159066, -724230, 4, t);
        Scenes.treeLights(g, x, w, y + h, h * 48 / 100, 5, 4, t);
        Scenes.snow(g, x, y, w, h, 90, t, 1);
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
        int[] cols = new int[]{0xFF3B3B, 0x2EE86B, 0x3D8BFF, 0xFFD23B, 0xFF5BD6};
        int span = 64;
        for (int px = 0; px < w; px += 2) {   // wire
            double f = (double)(px % span) / (double)span;
            int sag = (int)(Math.sin(f * Math.PI) * 3.0);
            g.fill(x + px, y + 1 + sag, x + px + 2, y + 2 + sag, 0xFF1F3A2A);
        }
        int i = 0;
        while (i * 16 < w) {
            int bx = x + i * 16 + 8;
            double f = (double)((i * 16 + 8) % span) / (double)span;
            int by = y + 2 + (int)(Math.sin(f * Math.PI) * 3.0);
            double tw = 0.5 + 0.5 * Math.sin(t * 2.2 + (double)i * 1.9);   // twinkle
            int c = cols[i % cols.length];
            g.fill(bx - 3, by - 1, bx + 4, by + 7, Scenes.alpha(c, (int)(40.0 + 70.0 * tw)));   // glow
            g.fill(bx - 1, by, bx + 2, by + 5, Scenes.alpha(c, (int)(205.0 + 50.0 * tw)));     // bulb
            g.fill(bx - 1, by + 1, bx, by + 2, Scenes.alpha(0xFFFFFF, (int)(120.0 + 100.0 * tw)));   // shine
            g.fill(bx - 1, by - 1, bx + 2, by, 0xFF4A4F57);                                       // cap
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


    private static void cfill(Painter g, int x0, int y0, int x1, int y1, int c) {
        x0 = Math.max(x0, clipL);
        if ((x1 = Math.min(x1, clipR)) > x0) {
            g.fill(x0, y0, x1, y1, c);
        }
    }

    /** Santa's sleigh and reindeer flying across the sky (drawn live on top of the Winter Pine picture). */
    public static void santa(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        double t = (double)(System.currentTimeMillis() % 2_400_000L) / 1000.0;
        Scenes.sleighAcross((Painter) g::fill, x, y + 19, w, t, 0, 22.0);   // fits inside the top bar
    }

    public static void sleighAcross(Painter g, int x, int y, int w, double t, int unused, double cycle) {
        double p = t % cycle / 16.0;   // flies for 16s, then a short break
        if (p > 1.0) {
            return;
        }
        clipL = x;
        clipR = x + w;
        int sx = x + w + 60 - (int)(p * (double)(w + 160));
        int sy = y + (int)(Math.sin(p * Math.PI * 2.0) * 2.0);
        int RED = 0xFFD7263D, GOLD = 0xFFF2C14E, BROWN = 0xFF8B5A2B, TAN = 0xFFD9B38C, WHITE = 0xFFF5F5F5, SKIN = 0xFFF1C27D;
        // sleigh
        Scenes.cfill(g, sx + 22, sy - 4, sx + 40, sy + 3, RED);
        Scenes.cfill(g, sx + 20, sy - 1, sx + 23, sy + 3, RED);
        Scenes.cfill(g, sx + 36, sy - 8, sx + 40, sy - 4, RED);
        Scenes.cfill(g, sx + 22, sy - 1, sx + 40, sy, GOLD);
        Scenes.cfill(g, sx + 19, sy + 5, sx + 42, sy + 6, GOLD);
        Scenes.cfill(g, sx + 20, sy + 3, sx + 21, sy + 5, GOLD);
        Scenes.cfill(g, sx + 39, sy + 3, sx + 40, sy + 5, GOLD);
        // Santa
        Scenes.cfill(g, sx + 27, sy - 10, sx + 33, sy - 4, RED);
        Scenes.cfill(g, sx + 28, sy - 13, sx + 32, sy - 10, SKIN);
        Scenes.cfill(g, sx + 28, sy - 11, sx + 32, sy - 9, WHITE);
        Scenes.cfill(g, sx + 28, sy - 16, sx + 32, sy - 13, RED);
        Scenes.cfill(g, sx + 32, sy - 16, sx + 34, sy - 14, WHITE);
        // sack
        Scenes.cfill(g, sx + 34, sy - 11, sx + 39, sy - 4, 0xFF7A5230);
        // reins
        Scenes.cfill(g, sx - 30, sy - 4, sx + 22, sy - 3, Scenes.alpha(GOLD, 170));
        for (int k = 0; k < 3; ++k) {   // reindeer
            int rx = sx - k * 16;
            int ry = sy - 2 + (int)(Math.sin(t * 6.0 + (double)k) * 1.5);
            Scenes.cfill(g, rx + 2, ry - 3, rx + 12, ry + 1, BROWN);   // body
            Scenes.cfill(g, rx, ry - 7, rx + 3, ry - 2, BROWN);        // head
            Scenes.cfill(g, rx - 1, ry - 11, rx, ry - 7, TAN);         // antlers
            Scenes.cfill(g, rx + 2, ry - 11, rx + 3, ry - 7, TAN);
            Scenes.cfill(g, rx - 2, ry - 10, rx - 1, ry - 9, TAN);
            Scenes.cfill(g, rx + 3, ry - 10, rx + 4, ry - 9, TAN);
            Scenes.cfill(g, rx - 1, ry - 5, rx, ry - 4, k == 2 ? 0xFFFF2B2B : 0xFF3A2414);   // nose (Rudolph leads)
            if (k == 2) Scenes.cfill(g, rx - 3, ry - 6, rx + 1, ry - 3, Scenes.alpha(0xFF2B2B, 70));
            boolean step = Math.sin(t * 10.0 + (double)k) > 0.0;
            Scenes.cfill(g, rx + 3, ry + 1, rx + 4, ry + (step ? 4 : 3), BROWN);
            Scenes.cfill(g, rx + 10, ry + 1, rx + 11, ry + (step ? 3 : 4), BROWN);
            Scenes.cfill(g, rx + 12, ry - 2, rx + 15, ry - 1, BROWN);  // tail
        }
        clipL = Integer.MIN_VALUE;
        clipR = Integer.MAX_VALUE;
    }

}


package dev.profit.dashboard;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.TextureResources;

/** A picture made from pixels, drawn on the GUI (26.4 replacement for DynamicTexture). */
final class GuiTex {
    final int w, h;
    private final NativeImage image;
    private final TextureResources res;

    private GuiTex(String label, NativeImage image) {
        this.image = image;
        this.w = image.getWidth();
        this.h = image.getHeight();
        this.res = TextureResources.from2dImage(() -> label, image);
    }

    /** From ARGB pixels (row by row). */
    static GuiTex of(String label, int w, int h, int[] argb) {
        NativeImage img = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) img.setPixel(x, y, argb[y * w + x]);
        return new GuiTex(label, img);
    }

    /** Takes over the image (closed with this texture). */
    static GuiTex of(String label, NativeImage img) {
        return new GuiTex(label, img);
    }

    /** Whole picture stretched into x, y, dw, dh. */
    void draw(GuiGraphicsExtractor g, int x, int y, int dw, int dh) {
        g.blit(res.textureView(), res.sampler(), x, y, x + dw, y + dh, 0f, 1f, 0f, 1f);
    }

    void close() {
        try { res.close(); } catch (Throwable ignored) { }
        try { image.close(); } catch (Throwable ignored) { }
    }
}

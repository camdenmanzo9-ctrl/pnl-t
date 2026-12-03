package dev.profit.dashboard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The auction item, big and 3D, floating in front of you while an auction runs (spins and bobs).
 * It stays in the same spot on your screen, so it follows your view. Only drawn on your screen.
 * Move or resize it in Overlay ("3D auction item").
 */
final class Auction3D {
    private Auction3D() {
    }

    static final int BASE = 80;   // size in GUI pixels at 100%

    static OverlayGeometry.Box bounds(Minecraft mc) {
        int size = Math.round(BASE * Settings.S.auction3dSize);
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        int x = Settings.S.auction3dX >= 0 ? Settings.S.auction3dX : w / 2 - size / 2;
        int y = Settings.S.auction3dY >= 0 ? Settings.S.auction3dY : Math.max(4, h / 2 - size - 30);
        return new OverlayGeometry.Box(x, y, size, size);
    }

    static void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (!Settings.S.auction3d || mc.options.hideGui || mc.player == null) return;
        boolean justEnded = Auction.ended && System.currentTimeMillis() - Auction.endAt < 6000L;
        boolean editing = mc.screen instanceof OverlayEditorScreen;
        if ((!Auction.running && !justEnded || Auction.item.isEmpty()) && !editing) return;
        OverlayGeometry.Box b = bounds(mc);
        if (Auction.item.isEmpty()) {   // in Overlay with no auction: show where it goes
            Fonts.draw(g, mc.font, "3D item", b.x() + b.w() / 2 - 14, b.y() + b.h() / 2 - 4, 0xAAFFFFFF, 0.8f, true);
            return;
        }
        AuctionItemPreview.draw(g, Auction.item, b.x(), b.y(), b.w());
    }
}

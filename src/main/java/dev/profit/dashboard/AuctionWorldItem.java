package dev.profit.dashboard;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The auction item as a real 3D item at eye level right in front of you (it turns with you),
 * spinning and bobbing. Drawn only on your screen; nothing is sent to the server.
 */
final class AuctionWorldItem {
    private AuctionWorldItem() {
    }

    private static ItemStack lastStack = ItemStack.EMPTY;
    private static ItemEntityRenderState state;
    private static ItemEntityRenderState podium;   // a stretched smooth quartz block under the items

    static void submit(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;
        boolean justEnded = Auction.ended && System.currentTimeMillis() - Auction.endAt < 6000L;
        if (!Auction.running && !justEnded || Auction.item.isEmpty()) return;
        try {
            if (state == null || !ItemStack.matches(lastStack, Auction.item)) {   // build the item's 3D model once per item
                ItemStack one = Auction.item.copy();
                one.setCount(1);
                ItemEntity e = new ItemEntity((Level) mc.level, 0.0, 0.0, 0.0, one, 0.0, 0.0, 0.0);
                state = (ItemEntityRenderState) mc.getEntityRenderDispatcher().extractEntity((Entity) e, 0.0f);
                lastStack = Auction.item.copy();
            }
            if (podium == null) {
                ItemEntity p = new ItemEntity((Level) mc.level, 0.0, 0.0, 0.0, new ItemStack(net.minecraft.world.item.Items.SMOOTH_QUARTZ), 0.0, 0.0, 0.0);
                podium = (ItemEntityRenderState) mc.getEntityRenderDispatcher().extractEntity((Entity) p, 0.0f);
            }
            float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            Vec3 look = mc.player.getViewVector(partial);
            double flat = Math.sqrt(look.x * look.x + look.z * look.z);
            double fx = flat < 1.0E-4 ? 0.0 : look.x / flat, fz = flat < 1.0E-4 ? 1.0 : look.z / flat;   // straight ahead, ignoring up/down
            double dist = 2.0;
            double time = (double) (System.currentTimeMillis() % 60_000L) / 1000.0;
            double eye = -0.4;   // centered on your eye line (the item model sits above its origin)
            PoseStack ps = ctx.poseStack();
            // one copy per item, up to 5, side by side
            int n = Math.max(1, Math.min(5, Auction.quantity));
            float scale = n == 1 ? 1.6f : 1.3f;
            double gapW = 0.42;
            double rx = -fz, rz = fx;   // sideways, across your view
            float yaw = (float) Math.toDegrees(Math.atan2(fx, fz));
            // podium: top sits just under the items, long side facing you (a block item is 0.25 wide on the ground, 0.0625..0.3125 high)
            double base = eye - 0.125 * scale - 0.04;
            double podW = Math.max(0.9, n * gapW + 0.35), podH = 0.18, podD = 0.6;
            ps.pushPose();
            ps.translate(fx * dist, base - 0.3125 * (podH / 0.25), fz * dist);
            ps.mulPose(Axis.YP.rotationDegrees(yaw));
            ps.scale((float) (podW / 0.25), (float) (podH / 0.25), (float) (podD / 0.25));
            podium.item.submit(ps, ctx.submitNodeCollector(), 0xF000F0, OverlayTexture.NO_OVERLAY, 0);
            ps.popPose();
            for (int i = 0; i < n; i++) {
                double off = (i - (n - 1) / 2.0) * gapW;
                float b = (float) Math.sin(time * Math.PI * 0.8 + i * 0.6) * 0.04f;   // each bobs a little out of step
                ps.pushPose();
                ps.translate(fx * dist + rx * off, eye + b, fz * dist + rz * off);   // camera is the origin here
                ps.mulPose(Axis.YP.rotationDegrees((float) (time * 90.0 % 360.0)));   // one turn every 4 seconds
                ps.scale(scale, scale, scale);
                state.item.submit(ps, ctx.submitNodeCollector(), 0xF000F0, OverlayTexture.NO_OVERLAY, 0);
                ps.popPose();
            }
        } catch (Throwable ignored) {
        }
    }
}

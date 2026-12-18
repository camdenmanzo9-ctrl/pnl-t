package dev.profit.dashboard;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The auction item as real 3D items at eye level right in front of you (they turn with you),
 * spinning and bobbing; one copy per item, up to 5. Shown only on your screen (client-side
 * display entities, like the 3D text); nothing is sent to the server.
 */
final class AuctionWorldItem {
    private AuctionWorldItem() {
    }

    private static final int FIRST_ID = -7_450_000;
    private static final List<Display.ItemDisplay> LIVE = new ArrayList<>();
    private static ItemStack shown = ItemStack.EMPTY;
    private static int shownCount;
    private static ClientLevel shownLevel;

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        boolean justEnded = Auction.ended && System.currentTimeMillis() - Auction.endAt < 6000L;
        boolean want = mc.player != null && level != null && (Auction.running || justEnded) && !Auction.item.isEmpty();
        int n = Math.max(1, Math.min(5, Auction.quantity));
        if (!want || level != shownLevel || n != shownCount || !ItemStack.matches(shown, Auction.item)) clear();
        if (!want) return;
        try {
            if (LIVE.isEmpty()) spawn(level, n);
            Vec3 look = mc.player.getViewVector(1.0f);
            double flat = Math.sqrt(look.x * look.x + look.z * look.z);
            double fx = flat < 1.0E-4 ? 0.0 : look.x / flat, fz = flat < 1.0E-4 ? 1.0 : look.z / flat;   // straight ahead, ignoring up/down
            double dist = 2.0 + 0.18 * (n - 1);   // more items: a bit further away and spaced out
            double gapW = 0.52;
            double rx = -fz, rz = fx;   // sideways, across your view
            double time = (double) (System.currentTimeMillis() % 60_000L) / 1000.0;
            Vec3 eye = mc.player.getEyePosition();
            for (int i = 0; i < LIVE.size(); i++) {
                Display.ItemDisplay e = LIVE.get(i);
                double off = (i - (n - 1) / 2.0) * gapW;
                double bob = Math.sin(time * Math.PI * 0.8 + i * 0.6) * 0.04;   // each bobs a little out of step
                e.setPos(eye.x + fx * dist + rx * off, eye.y - 0.1 + bob, eye.z + fz * dist + rz * off);
                e.setYRot((float) (time * 90.0 % 360.0));   // one turn every 4 seconds
            }
        } catch (Throwable ignored) {
        }
    }

    private static void spawn(ClientLevel level, int n) throws Exception {
        ItemStack one = Auction.item.copy();
        one.setCount(1);
        float scale = n == 1 ? 0.8f : 0.6f;
        for (int i = 0; i < n; i++) {
            Display.ItemDisplay e = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, level);
            e.setId(FIRST_ID - i);
            set(e, Display.ItemDisplay.class, "DATA_ITEM_STACK_ID", one.copy());
            set(e, Display.class, "DATA_SCALE_ID", new Vector3f(scale, scale, scale));
            set(e, Display.class, "DATA_BRIGHTNESS_OVERRIDE_ID", 15 << 4 | 15 << 20);   // full bright
            set(e, Display.class, "DATA_POS_ROT_INTERPOLATION_DURATION_ID", 1);          // smooth between ticks
            level.addEntity(e);
            LIVE.add(e);
        }
        shown = Auction.item.copy();
        shownCount = n;
        shownLevel = level;
    }

    private static void clear() {
        if (shownLevel != null) for (Display.ItemDisplay e : LIVE) {
            try { shownLevel.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED); } catch (Throwable ignored) { }
        }
        LIVE.clear();
        shown = ItemStack.EMPTY;
        shownCount = 0;
        shownLevel = null;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void set(Entity e, Class<?> owner, String field, Object value) throws Exception {
        Field f = owner.getDeclaredField(field);
        f.setAccessible(true);
        e.getEntityData().set((EntityDataAccessor) f.get(null), value);
    }
}

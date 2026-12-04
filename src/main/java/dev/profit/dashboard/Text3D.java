package dev.profit.dashboard;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.joml.Vector3f;

/**
 * Floating text in the world that only YOU (and your stream) can see.
 * Made of client-side text displays; nothing is placed on the server.
 */
final class Text3D {
    private Text3D() { }

    private static final int FIRST_ID = -7_350_000;
    private static final List<Integer> SPAWNED = new ArrayList<>();
    private static ClientLevel spawnedIn;
    static String error = "";

    /** Adds text where you're standing (a little above your head). */
    static void placeHere(String text, float scale) {
        var p = Minecraft.getInstance().player;
        if (p == null || text.isBlank()) return;
        StreamTools.text3d.add(String.format(Locale.ROOT, "%.2f,%.2f,%.2f,%.2f,%s", p.getX(), p.getY() + 2.2, p.getZ(), scale, text.replace("\u0001", "")));
        StreamTools.save();
        respawn();
    }

    static void remove(int i) {
        if (i < 0 || i >= StreamTools.text3d.size()) return;
        StreamTools.text3d.remove(i);
        StreamTools.save();
        respawn();
    }

    static void clear() {
        StreamTools.text3d.clear();
        StreamTools.save();
        respawn();
    }

    /** Called every tick: puts the text back after you join or change worlds. */
    static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != spawnedIn) {
            SPAWNED.clear();
            spawnedIn = level;
            if (level != null) respawn();
        }
    }

    static void respawn() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        for (int id : SPAWNED) level.removeEntity(id, Entity.RemovalReason.DISCARDED);
        SPAWNED.clear();
        error = "";
        for (int i = 0; i < StreamTools.text3d.size(); i++) {
            String[] p = StreamTools.text3d.get(i).split(",", 5);
            if (p.length < 5) continue;
            try {
                Display.TextDisplay e = new Display.TextDisplay(EntityType.TEXT_DISPLAY, level);
                e.setId(FIRST_ID - i);
                e.setPos(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]));
                float s = Float.parseFloat(p[3]);
                set(e, Display.TextDisplay.class, "DATA_TEXT_ID", Component.literal(p[4]));
                set(e, Display.TextDisplay.class, "DATA_BACKGROUND_COLOR_ID", 0x66000000);
                set(e, Display.class, "DATA_BILLBOARD_RENDER_CONSTRAINTS_ID", (byte) 3);   // always face you
                set(e, Display.class, "DATA_SCALE_ID", new Vector3f(s, s, s));
                set(e, Display.class, "DATA_BRIGHTNESS_OVERRIDE_ID", 15 << 4 | 15 << 20); // full bright
                level.addEntity(e);
                SPAWNED.add(e.getId());
            } catch (Throwable t) {
                error = "3D text couldn't be shown: " + t.getClass().getSimpleName();
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void set(Entity e, Class<?> owner, String field, Object value) throws Exception {
        Field f = owner.getDeclaredField(field);
        f.setAccessible(true);
        e.getEntityData().set((EntityDataAccessor) f.get(null), value);
    }
}

package dev.profit.dashboard;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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

    /** One placed text. color is a hex like "FFFFFF", or "rainbow". */
    record Entry(double x, double y, double z, float scale, String color, String text) { }

    /** Saved as "x,y,z,scale,c:COLOR,text" (older saves have no color and are white). */
    static Entry parse(String line) {
        try {
            String[] p = line.split(",", 6);
            String color = "FFFFFF";
            String text;
            if (p.length >= 6 && p[4].startsWith("c:")) {
                color = p[4].substring(2);
                text = p[5];
            } else {
                text = line.split(",", 5)[4];
            }
            return new Entry(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]), Float.parseFloat(p[3]), color, text);
        } catch (Exception e) {
            return null;
        }
    }

    /** The text in its color; rainbow shifts along the letters and moves over time. */
    static Component styled(String text, String color) {
        if (!color.equalsIgnoreCase("rainbow")) {
            int rgb = 0xFFFFFF;
            try { rgb = Integer.parseInt(color, 16) & 0xFFFFFF; } catch (Exception ignored) { }
            return Component.literal(text).withColor(rgb);
        }
        MutableComponent out = Component.empty();
        float start = (System.currentTimeMillis() % 3000L) / 3000f;
        for (int i = 0; i < text.length(); i++) {
            int rgb = java.awt.Color.HSBtoRGB(start + i * 0.06f, 0.75f, 1f) & 0xFFFFFF;
            out.append(Component.literal(String.valueOf(text.charAt(i))).withColor(rgb));
        }
        return out;
    }

    /** Adds text where you're standing (a little above your head). */
    static void placeHere(String text, float scale, String color) {
        var p = Minecraft.getInstance().player;
        if (p == null || text.isBlank()) return;
        StreamTools.text3d.add(String.format(Locale.ROOT, "%.2f,%.2f,%.2f,%.2f,c:%s,%s", p.getX(), p.getY() + 2.2, p.getZ(), scale, color, text.replace("\u0001", "")));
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

    private static final List<Display.TextDisplay> LIVE = new ArrayList<>();
    private static final List<Entry> LIVE_ENTRY = new ArrayList<>();
    private static int ticks;

    /** Called every tick: puts the text back after you join or change worlds, and moves rainbow colors. */
    static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != spawnedIn) {
            SPAWNED.clear();
            LIVE.clear();
            LIVE_ENTRY.clear();
            spawnedIn = level;
            if (level != null) respawn();
        }
        if (++ticks % 2 != 0) return;
        for (int i = 0; i < LIVE.size(); i++) {
            Entry en = LIVE_ENTRY.get(i);
            if (!en.color().equalsIgnoreCase("rainbow")) continue;
            try {
                set(LIVE.get(i), Display.TextDisplay.class, "DATA_TEXT_ID", styled(en.text(), en.color()));
            } catch (Throwable ignored) { }
        }
    }

    static void respawn() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        for (int id : SPAWNED) level.removeEntity(id, Entity.RemovalReason.DISCARDED);
        SPAWNED.clear();
        LIVE.clear();
        LIVE_ENTRY.clear();
        error = "";
        for (int i = 0; i < StreamTools.text3d.size(); i++) {
            Entry en = parse(StreamTools.text3d.get(i));
            if (en == null) continue;
            try {
                Display.TextDisplay e = new Display.TextDisplay(net.minecraft.world.entity.EntityTypes.TEXT_DISPLAY, level);
                e.setId(FIRST_ID - i);
                e.setPos(en.x(), en.y(), en.z());
                float s = en.scale();
                set(e, Display.TextDisplay.class, "DATA_TEXT_ID", styled(en.text(), en.color()));
                set(e, Display.TextDisplay.class, "DATA_BACKGROUND_COLOR_ID", 0x66000000);
                set(e, Display.class, "DATA_BILLBOARD_RENDER_CONSTRAINTS_ID", (byte) 3);   // always face you
                set(e, Display.class, "DATA_SCALE_ID", new Vector3f(s, s, s));
                set(e, Display.class, "DATA_BRIGHTNESS_OVERRIDE_ID", 15 << 4 | 15 << 20); // full bright
                level.addEntity(e);
                SPAWNED.add(e.getId());
                LIVE.add(e);
                LIVE_ENTRY.add(en);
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

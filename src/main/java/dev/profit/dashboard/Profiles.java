package dev.profit.dashboard;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Saved versions of your game text overlay: name, max bet line, games, and where it sits on screen.
 * Switch between them in the Profiles tab. Saved in config/bettors-profiles.json.
 */
public final class Profiles {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("bettors-profiles.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static List<Profile> list;

    public static final class Profile {
        public String name;
        public boolean show;
        public String ign;
        public String max;
        public List<Settings.BoardTier> tiers;
        public int x, y, pos, opacity;
        public float size;
    }

    private Profiles() {
    }

    public static List<Profile> all() {
        if (list == null) {
            list = new ArrayList<Profile>();
            try {
                if (Files.exists(FILE)) {
                    List<Profile> l = GSON.fromJson(Files.readString(FILE), new TypeToken<List<Profile>>() {}.getType());
                    if (l != null) list.addAll(l);
                }
            } catch (Exception e) {
                System.err.println("[Bettors] Could not read profiles: " + e);
            }
        }
        return list;
    }

    /** Saves what the overlay shows right now under this name (replaces one with the same name). */
    public static void saveCurrent(String name) {
        Settings s = Settings.S;
        Profile p = new Profile();
        p.name = name;
        p.show = s.boardShow;
        p.ign = s.boardIgn;
        p.max = s.boardMax;
        p.tiers = copy(s.boardTiers);
        p.x = s.boardX;
        p.y = s.boardY;
        p.pos = s.boardPos;
        p.opacity = s.boardOpacity;
        p.size = s.boardSize;
        all().removeIf(o -> o.name.equalsIgnoreCase(name));
        all().add(p);
        write();
    }

    /** Switches the overlay to this profile. */
    public static void apply(Profile p) {
        Settings s = Settings.S;
        s.boardShow = p.show;
        s.boardIgn = p.ign;
        s.boardMax = p.max;
        s.boardTiers = copy(p.tiers);
        s.boardX = p.x;
        s.boardY = p.y;
        s.boardPos = p.pos;
        s.boardOpacity = p.opacity;
        s.boardSize = p.size;
        Settings.save();
    }

    public static void delete(Profile p) {
        all().remove(p);
        write();
    }

    private static List<Settings.BoardTier> copy(List<Settings.BoardTier> tiers) {
        return GSON.fromJson(GSON.toJson(tiers), new TypeToken<List<Settings.BoardTier>>() {}.getType());
    }

    private static void write() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(all()));
        } catch (Exception e) {
            System.err.println("[Bettors] Could not save profiles: " + e);
        }
    }
}

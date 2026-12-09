/*
 * Decompiled with CFR 0.153-local.
 * 
 * Could not load the following classes:
 *  net.fabricmc.loader.api.FabricLoader
 */
package dev.profit.dashboard;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import net.fabricmc.loader.api.FabricLoader;

public final class Panels {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("snowy-panels.txt");
    public static boolean allHidden = false;
    public static boolean balance = true;
    public static boolean profit = true;
    public static boolean rakeback = true;

    public static final String[] BORDER_NAMES = {"Default", "Green", "Mint", "Pink", "Purple", "Blue", "Cyan", "Gold", "Orange", "Red", "White", "Rainbow"};
    private static final int[] BORDER_COLORS = {0xFF515A67, 0xFF4DF58C, 0xFF98FFD6, 0xFFF2557D, 0xFFA77BFF, 0xFF4C8DFF, 0xFF3FE0F0, 0xFFFFC83D, 0xFFFF8A3D, 0xFFFF4040, 0xFFFFFFFF, 0};

    // Spotify card outline (Streamer tab). 0 = no outline.
    public static int spotifyBorder = 0;

    /** Spotify outline color, or 0 for none. */
    public static int spotifyBorderColor() {
        return spotifyBorder == 0 ? 0 : colorOf(spotifyBorder, 0);
    }

    // ---- Balance HUD look (Streamer -> HUD STYLE), one set for all three panels; index 0 = how it looks now ----
    public static final String[] HUD_OPACITY_NAMES = {"Default", "100%", "90%", "80%", "70%", "60%", "50%", "40%", "30%", "20%", "10%", "0%"};
    public static final String[] HUD_BG_NAMES = {"Default", "Black", "Dark gray", "Navy", "Purple", "Green", "Red", "Pink", "Blue"};
    private static final int[] HUD_BGS = {0, 0x000000, 0x1E1F24, 0x0E1630, 0x1E1030, 0x0C2016, 0x2A0E12, 0x2A1020, 0x0E1C34};
    public static final String[] HUD_CORNER_NAMES = {"Round", "Square", "Small", "Extra round"};
    private static final int[] HUD_CORNERS = {6, 0, 3, 10};
    public static final String[] HUD_OUTLINE_NAMES = {"Default", "Off", "Green", "Mint", "Pink", "Purple", "Blue", "Cyan", "Gold", "Orange", "Red", "White", "Rainbow"};
    public static int hudOpacity = 0, hudBg = 0, hudCorners = 0, hudOutline = 0, hudTitle = 0;

    /** Read by Balance HUD each frame: 0 opacity (-1 default), 1 corner radius, 2 outline (0 off, 1 default, else color), 3 background (-1 default), 4 title color (0 default). */
    public static int hudStyle(int key) {
        switch (key) {
            case 0: { int i = Math.floorMod(hudOpacity, HUD_OPACITY_NAMES.length); return i == 0 ? -1 : Math.round((100 - (i - 1) * 10) * 2.55f); }
            case 1: return HUD_CORNERS[Math.floorMod(hudCorners, HUD_CORNERS.length)];
            case 2: { int i = Math.floorMod(hudOutline, HUD_OUTLINE_NAMES.length); return i == 0 ? 1 : i == 1 ? 0 : colorOf(i - 1, 1); }
            case 3: { int i = Math.floorMod(hudBg, HUD_BGS.length); return i == 0 ? -1 : HUD_BGS[i]; }
            case 4: { int i = Math.floorMod(hudTitle, BORDER_NAMES.length); return i == 0 ? 0 : colorOf(i, 0); }
            default: return 0;
        }
    }

    private static int num(String s) {
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return 0; }
    }

    private static int colorOf(int index, int defaultColor) {
        int i = Math.floorMod(index, BORDER_COLORS.length);
        if (i == 0) return defaultColor;
        if (BORDER_NAMES[i].equals("Rainbow")) {
            double h = (System.currentTimeMillis() % 4000L) / 4000.0 * 6.0;
            int r = (int) (255 * Math.max(0, Math.min(1, Math.abs(h - 3) - 1)));
            int g = (int) (255 * Math.max(0, Math.min(1, 2 - Math.abs(h - 2))));
            int b = (int) (255 * Math.max(0, Math.min(1, 2 - Math.abs(h - 4))));
            return 0xFF000000 | r << 16 | g << 8 | b;
        }
        return BORDER_COLORS[i];
    }

    private Panels() {
    }

    public static void load() {
        try {
            if (!Files.exists(FILE, new LinkOption[0])) {
                return;
            }
            for (String string : Files.readAllLines(FILE)) {
                String[] stringArray = string.split("=");
                if (stringArray.length < 2) continue;
                boolean bl = stringArray[1].trim().equalsIgnoreCase("on");
                switch (stringArray[0].trim().toLowerCase()) {
                    case "hide_all": {
                        allHidden = false;   // "Hide all overlays" button was removed
                        break;
                    }
                    case "balance": {
                        balance = bl;
                        break;
                    }
                    case "profit": {
                        profit = bl;
                        break;
                    }
                    case "rakeback": {
                        rakeback = bl;
                        break;
                    }
                    case "spotify_border": {
                        try { spotifyBorder = Integer.parseInt(stringArray[1].trim()); } catch (NumberFormatException e) { spotifyBorder = 0; }
                        break;
                    }
                    case "hud_opacity": hudOpacity = num(stringArray[1]); break;
                    case "hud_bg": hudBg = num(stringArray[1]); break;
                    case "hud_corners": hudCorners = num(stringArray[1]); break;
                    case "hud_outline": hudOutline = num(stringArray[1]); break;
                    case "hud_title": hudTitle = num(stringArray[1]); break;
                }
            }
        } catch (Exception exception) {}
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent(), new FileAttribute[0]);
            Files.writeString(FILE, (CharSequence)("hide_all=" + (allHidden ? "on" : "off") + "\nbalance=" + (balance ? "on" : "off") + "\nprofit=" + (profit ? "on" : "off") + "\nrakeback=" + (rakeback ? "on" : "off") + "\nspotify_border=" + spotifyBorder
                    + "\nhud_opacity=" + hudOpacity + "\nhud_bg=" + hudBg + "\nhud_corners=" + hudCorners + "\nhud_outline=" + hudOutline + "\nhud_title=" + hudTitle + "\n"), new OpenOption[0]);
        } catch (Exception exception) {}
    }
}


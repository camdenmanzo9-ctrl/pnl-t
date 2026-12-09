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

    // TEST: Balance HUD outline color (Streamer tab). 0 = default gray.
    public static int balBorder = 0;
    public static final String[] BORDER_NAMES = {"Default", "Green", "Mint", "Pink", "Purple", "Blue", "Cyan", "Gold", "Orange", "Red", "White", "Rainbow"};
    private static final int[] BORDER_COLORS = {0xFF515A67, 0xFF4DF58C, 0xFF98FFD6, 0xFFF2557D, 0xFFA77BFF, 0xFF4C8DFF, 0xFF3FE0F0, 0xFFFFC83D, 0xFFFF8A3D, 0xFFFF4040, 0xFFFFFFFF, 0};

    // Spotify card outline (Streamer tab). 0 = no outline.
    public static int spotifyBorder = 0;

    /** Spotify outline color, or 0 for none. */
    public static int spotifyBorderColor() {
        return spotifyBorder == 0 ? 0 : colorOf(spotifyBorder, 0);
    }

    /** Read by Balance HUD. */
    public static int balBorderColor() {
        return colorOf(balBorder, BORDER_COLORS[0]);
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

    // ---- Balance HUD look (Streamer -> Panels). One set for all three panels; index 0 = how it looks now. ----
    public static final String[] HUD_OPACITY_NAMES = {"Default", "100%", "90%", "80%", "70%", "60%", "50%", "40%", "30%", "20%", "10%", "0%"};
    public static final String[] HUD_CORNER_NAMES = {"Round", "Square", "Small", "Extra round"};
    private static final int[] HUD_CORNERS = {6, 0, 3, 10};
    public static final String[] HUD_THICK_NAMES = {"Thin", "Thick"};
    public static final String[] HUD_BG_NAMES = {"Default", "Black", "Dark gray", "Navy", "Purple", "Green", "Red", "Pink", "Blue"};
    private static final int[] HUD_BGS = {0, 0x000000, 0x1E1F24, 0x0E1630, 0x1E1030, 0x0C2016, 0x2A0E12, 0x2A1020, 0x0E1C34};
    public static final String[] HUD_COLOR_NAMES = {"Default", "White", "Gray", "Black", "Green", "Mint", "Pink", "Purple", "Blue", "Cyan", "Gold", "Orange", "Red", "Rainbow"};
    private static final int[] HUD_COLORS = {0, 0xFFFFFFFF, 0xFF9AA0AD, 0xFF111111, 0xFF4DF58C, 0xFF98FFD6, 0xFFF2557D, 0xFFA77BFF, 0xFF4C8DFF, 0xFF3FE0F0, 0xFFFFC83D, 0xFFFF8A3D, 0xFFFF4040, 0};
    public static int hudOpacity = 0, hudCorners = 0, hudThick = 0, hudBg = 0;
    public static int hudTitle = 0, hudText = 0, hudLabel = 0, hudUp = 0, hudDown = 0;
    public static boolean hudOutline = true;
    public static boolean showName = true, showBalLabel = true, showChange = true, showPlus = true, showBalLine = true,
            showChart = true, showTops = true, showRecent = true, showDots = true, showRakeRule = true;

    private static int hudColor(int index) {
        int i = Math.floorMod(index, HUD_COLORS.length);
        if (HUD_COLOR_NAMES[i].equals("Rainbow")) return rainbow();
        return HUD_COLORS[i];
    }

    private static int rainbow() {
        double h = (System.currentTimeMillis() % 4000L) / 4000.0 * 6.0;
        int r = (int) (255 * Math.max(0, Math.min(1, Math.abs(h - 3) - 1)));
        int g = (int) (255 * Math.max(0, Math.min(1, 2 - Math.abs(h - 2))));
        int b = (int) (255 * Math.max(0, Math.min(1, 2 - Math.abs(h - 4))));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /**
     * Read by Balance HUD every frame. Colors: 0 = keep its own color.
     * 0 opacity (-1 default, else 0-255), 1 corner radius, 2 outline (0 off, 1 default, else color), 3 outline px,
     * 4 background rgb (-1 default), 5 title, 6 text, 7 labels, 8 up/win, 9 down/loss, 10-19 show parts (1/0).
     */
    public static int hudStyle(int key) {
        switch (key) {
            case 0: { int i = Math.floorMod(hudOpacity, HUD_OPACITY_NAMES.length); return i == 0 ? -1 : Math.round((100 - (i - 1) * 10) * 2.55f); }
            case 1: return HUD_CORNERS[Math.floorMod(hudCorners, HUD_CORNERS.length)];
            case 2: return !hudOutline ? 0 : (Math.floorMod(balBorder, BORDER_COLORS.length) == 0 ? 1 : balBorderColor());
            case 3: return Math.floorMod(hudThick, 2) + 1;
            case 4: { int i = Math.floorMod(hudBg, HUD_BGS.length); return i == 0 ? -1 : HUD_BGS[i]; }
            case 5: return hudColor(hudTitle);
            case 6: return hudColor(hudText);
            case 7: return hudColor(hudLabel);
            case 8: return hudColor(hudUp);
            case 9: return hudColor(hudDown);
            case 10: return showName ? 1 : 0;
            case 11: return showBalLabel ? 1 : 0;
            case 12: return showChange ? 1 : 0;
            case 13: return showPlus ? 1 : 0;
            case 14: return showBalLine ? 1 : 0;
            case 15: return showChart ? 1 : 0;
            case 16: return showTops ? 1 : 0;
            case 17: return showRecent ? 1 : 0;
            case 18: return showDots ? 1 : 0;
            case 19: return showRakeRule ? 1 : 0;
            default: return 0;
        }
    }

    private static int num(String s) {
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return 0; }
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
                    case "bal_border": {
                        try { balBorder = Integer.parseInt(stringArray[1].trim()); } catch (NumberFormatException e) { balBorder = 0; }
                        break;
                    }
                    case "spotify_border": {
                        try { spotifyBorder = Integer.parseInt(stringArray[1].trim()); } catch (NumberFormatException e) { spotifyBorder = 0; }
                        break;
                    }
                    case "hud_opacity": hudOpacity = num(stringArray[1]); break;
                    case "hud_corners": hudCorners = num(stringArray[1]); break;
                    case "hud_thick": hudThick = num(stringArray[1]); break;
                    case "hud_bg": hudBg = num(stringArray[1]); break;
                    case "hud_title": hudTitle = num(stringArray[1]); break;
                    case "hud_text": hudText = num(stringArray[1]); break;
                    case "hud_label": hudLabel = num(stringArray[1]); break;
                    case "hud_up": hudUp = num(stringArray[1]); break;
                    case "hud_down": hudDown = num(stringArray[1]); break;
                    case "hud_outline": hudOutline = bl; break;
                    case "show_name": showName = bl; break;
                    case "show_bal_label": showBalLabel = bl; break;
                    case "show_change": showChange = bl; break;
                    case "show_plus": showPlus = bl; break;
                    case "show_bal_line": showBalLine = bl; break;
                    case "show_chart": showChart = bl; break;
                    case "show_tops": showTops = bl; break;
                    case "show_recent": showRecent = bl; break;
                    case "show_dots": showDots = bl; break;
                    case "show_rake_rule": showRakeRule = bl; break;
                }
            }
        } catch (Exception exception) {}
    }

    private static String onOff(boolean b) { return b ? "on" : "off"; }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent(), new FileAttribute[0]);
            Files.writeString(FILE, (CharSequence)("hide_all=" + (allHidden ? "on" : "off") + "\nbalance=" + (balance ? "on" : "off") + "\nprofit=" + (profit ? "on" : "off") + "\nrakeback=" + (rakeback ? "on" : "off") + "\nbal_border=" + balBorder + "\nspotify_border=" + spotifyBorder + "\n"
                    + "hud_opacity=" + hudOpacity + "\nhud_corners=" + hudCorners + "\nhud_thick=" + hudThick + "\nhud_bg=" + hudBg
                    + "\nhud_title=" + hudTitle + "\nhud_text=" + hudText + "\nhud_label=" + hudLabel + "\nhud_up=" + hudUp + "\nhud_down=" + hudDown
                    + "\nhud_outline=" + onOff(hudOutline) + "\nshow_name=" + onOff(showName) + "\nshow_bal_label=" + onOff(showBalLabel)
                    + "\nshow_change=" + onOff(showChange) + "\nshow_plus=" + onOff(showPlus) + "\nshow_bal_line=" + onOff(showBalLine)
                    + "\nshow_chart=" + onOff(showChart) + "\nshow_tops=" + onOff(showTops) + "\nshow_recent=" + onOff(showRecent)
                    + "\nshow_dots=" + onOff(showDots) + "\nshow_rake_rule=" + onOff(showRakeRule) + "\n"), new OpenOption[0]);
        } catch (Exception exception) {}
    }
}


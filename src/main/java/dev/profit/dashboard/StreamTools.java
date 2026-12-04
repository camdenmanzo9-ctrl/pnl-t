package dev.profit.dashboard;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Stream tools: an on-screen timer, text on screen, a picture on screen, and floating 3D text.
 * Settings are saved to config/bettors-dashboard-streamtools.properties. Display only.
 */
final class StreamTools {
    private StreamTools() { }

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("bettors-dashboard-streamtools.properties");
    static final Path IMAGES = FabricLoader.getInstance().getConfigDir().resolve("bettors-dashboard-images");

    // timer
    static String timerLabel = "";
    static long timerDur = 5 * 60_000L, timerEnd = 0, timerLeft = 5 * 60_000L;
    static boolean timerRunning = false, timerShow = true;
    static int timerX = 8, timerY = 40;
    static float timerSize = 1f;

    // text on screen
    static final List<String> texts = new ArrayList<>();
    static boolean textShow = true;
    static int textX = 8, textY = 90;
    static float textSize = 1f;

    // picture on screen
    static String image = "";
    static boolean imageShow = true;
    static int imageX = 8, imageY = 140, imageW = 96;

    // 3D text: "x,y,z,scale,text"
    static final List<String> text3d = new ArrayList<>();

    static void tickTimer() {
        if (!timerRunning) return;
        timerLeft = Math.max(0, timerEnd - System.currentTimeMillis());
        if (timerLeft == 0) timerRunning = false;
    }

    static String clock(long ms) {
        long s = Math.max(0, (ms + 999) / 1000);
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    // ---------- pictures ----------

    record Tex(Identifier id, int w, int h) { }

    private static final Map<String, Tex> LOADED = new HashMap<>();
    private static final Map<String, Long> FAILED = new HashMap<>();
    private static int counter;

    static List<String> imageFiles() {
        List<String> out = new ArrayList<>();
        try {
            Files.createDirectories(IMAGES);
            try (Stream<Path> s = Files.list(IMAGES)) {
                s.map(p -> p.getFileName().toString())
                        .filter(n -> n.toLowerCase(Locale.ROOT).matches(".*\\.(png|jpg|jpeg)$"))
                        .sorted(String.CASE_INSENSITIVE_ORDER).forEach(out::add);
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** A picture from the images folder, loaded once. Null if missing or broken. */
    static Tex picture(String name) {
        if (name == null || name.isEmpty()) return null;
        Tex t = LOADED.get(name);
        if (t != null) return t;
        Long failedAt = FAILED.get(name);
        if (failedAt != null && System.currentTimeMillis() - failedAt < 5000) return null;
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(Files.readAllBytes(IMAGES.resolve(name))));
            if (img == null) throw new IllegalArgumentException("not a picture");
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(img, "png", png);   // jpg -> png so Minecraft can read it
            NativeImage ni = NativeImage.read(new ByteArrayInputStream(png.toByteArray()));
            Identifier id = Identifier.fromNamespaceAndPath("bettors_dashboard", "stream_image_" + (counter++));
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "stream tools " + name, ni));
            t = new Tex(id, ni.getWidth(), ni.getHeight());
            LOADED.put(name, t);
            return t;
        } catch (Exception e) {
            FAILED.put(name, System.currentTimeMillis());
            return null;
        }
    }

    static void openImageFolder() {
        try { Files.createDirectories(IMAGES); } catch (Exception ignored) { }
        String target = IMAGES.toAbsolutePath().toString();
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        try {
            if (os.contains("win")) new ProcessBuilder("explorer", target).start();
            else if (os.contains("mac")) new ProcessBuilder("open", target).start();
            else new ProcessBuilder("xdg-open", target).start();
        } catch (Exception ignored) { }
    }

    // ---------- saving ----------

    static void save() {
        Properties p = new Properties();
        p.setProperty("timerLabel", timerLabel);
        p.setProperty("timerDur", "" + timerDur);
        p.setProperty("timerShow", "" + timerShow);
        p.setProperty("timer", timerX + "," + timerY);
        p.setProperty("timerSize", "" + timerSize);
        p.setProperty("texts", String.join("\u0001", texts));
        p.setProperty("textShow", "" + textShow);
        p.setProperty("text", textX + "," + textY);
        p.setProperty("textSize", "" + textSize);
        p.setProperty("image", image);
        p.setProperty("imageShow", "" + imageShow);
        p.setProperty("imagePos", imageX + "," + imageY + "," + imageW);
        p.setProperty("text3d", String.join("\u0001", text3d));
        try (Writer w = Files.newBufferedWriter(FILE)) {
            p.store(w, "DonutGambleTracker stream tools");
        } catch (Exception ignored) { }
    }

    static void load() {
        Properties p = new Properties();
        try {
            if (!Files.exists(FILE)) return;
            try (Reader r = Files.newBufferedReader(FILE)) { p.load(r); }
        } catch (Exception e) {
            return;
        }
        timerLabel = p.getProperty("timerLabel", timerLabel);
        try { timerDur = Long.parseLong(p.getProperty("timerDur", "" + timerDur)); } catch (Exception ignored) { }
        timerLeft = timerDur;
        timerShow = bool(p, "timerShow", timerShow);
        int[] t = ints(p, "timer", 2);
        if (t != null) { timerX = t[0]; timerY = t[1]; }
        timerSize = num(p, "timerSize", timerSize);
        split(p.getProperty("texts", ""), texts);
        textShow = bool(p, "textShow", textShow);
        int[] tx = ints(p, "text", 2);
        if (tx != null) { textX = tx[0]; textY = tx[1]; }
        textSize = num(p, "textSize", textSize);
        image = p.getProperty("image", image);
        imageShow = bool(p, "imageShow", imageShow);
        int[] im = ints(p, "imagePos", 3);
        if (im != null) { imageX = im[0]; imageY = im[1]; imageW = im[2]; }
        split(p.getProperty("text3d", ""), text3d);
    }

    private static void split(String s, List<String> into) {
        into.clear();
        if (s.isEmpty()) return;
        for (String x : s.split("\u0001")) if (!x.isEmpty()) into.add(x);
    }

    private static boolean bool(Properties p, String k, boolean d) {
        String v = p.getProperty(k);
        return v == null ? d : Boolean.parseBoolean(v);
    }

    private static float num(Properties p, String k, float d) {
        try { return Float.parseFloat(p.getProperty(k, "" + d)); } catch (Exception e) { return d; }
    }

    private static int[] ints(Properties p, String k, int n) {
        try {
            String[] s = p.getProperty(k).split(",");
            if (s.length < n) return null;
            int[] out = new int[n];
            for (int j = 0; j < n; j++) out[j] = Integer.parseInt(s[j].trim());
            return out;
        } catch (Exception e) {
            return null;
        }
    }
}

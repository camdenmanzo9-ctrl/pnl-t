package dev.profit.dashboard;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Streamer tab -> Stream chat: read a Twitch channel's chat (no login) and show it on screen. */
final class StreamChatScreen extends Screen {
    private static final int BG = -15526625, BORDER = -14934485, FIELD = -16053742, SUB = -7696482, MUTED = -9538685,
            GREEN = -13710223;
    private static int platform = 0;   // 0 Twitch, 1 TikTok

    private final Screen back;
    private int px, py, pw, ph, mx, my;
    private String channel = Settings.S.chatChannel;
    private boolean typing = false;
    private String note = "";

    private int[] mountAt;   // set when shown inside the dashboard's Streamer tab

    /** Show this panel inside the dashboard at x, y, w, h instead of as its own screen. */
    void mount(int x, int y, int w, int h) { this.mountAt = new int[]{x, y, w, h}; }

    boolean contains(double x, double y) {
        return mountAt != null && x >= mountAt[0] && x < mountAt[0] + mountAt[2] && y >= mountAt[1] && y < mountAt[1] + mountAt[3];
    }

    /** Where sub-screens (move and resize) go back to. */
    private Screen self() { return mountAt != null ? back : this; }

    private record Hit(int x, int y, int w, int h, Runnable run) { }
    private final List<Hit> hits = new ArrayList<>();

    StreamChatScreen(Screen back) {
        super(Component.literal("Stream chat"));
        this.back = back;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private void text(GuiGraphicsExtractor g, String s, int x, int y, int c, float size, boolean bold) {
        Fonts.draw(g, this.font, s, x, y, c, size * 1.25f, bold);
    }

    private int w(String s, float size, boolean bold) { return Fonts.width(this.font, s, size * 1.25f, bold); }

    private void caps(GuiGraphicsExtractor g, String s, int x, int y, int c) {
        for (char ch : s.toCharArray()) {
            String one = String.valueOf(ch);
            text(g, one, x, y, c, 0.76f, true);
            x += w(one, 0.76f, true);
        }
    }

    private boolean hover(int x, int y, int ww, int hh) { return mx >= x && mx < x + ww && my >= y && my < y + hh; }

    private void box(GuiGraphicsExtractor g, int x, int y, int ww, int hh, int fill, int edge) {
        OverviewScreen.round(g, x, y, ww, hh, 3, edge);
        OverviewScreen.round(g, x + 1, y + 1, ww - 2, hh - 2, 2, fill);
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int gr = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | r << 16 | gr << 8 | bl;
    }

    private static int onAccent(int c) {
        return ((c >> 16 & 255) * 299 + (c >> 8 & 255) * 587 + (c & 255) * 114) / 1000 > 170 ? -15658735 : -1;
    }

    private void button(GuiGraphicsExtractor g, String label, int x, int y, int ww, int hh, boolean primary, Runnable r) {
        int accent = OverviewScreen.accentColor();
        boolean hov = hover(x, y, ww, hh);
        if (primary) OverviewScreen.round(g, x, y, ww, hh, 3, hov ? mix(accent, -1, 0.15f) : accent);
        else box(g, x, y, ww, hh, hov ? mix(BG, accent, 0.3f) : FIELD, hov ? accent : BORDER);
        text(g, label, x + (ww - w(label, 0.72f, true)) / 2, y + (hh - 7) / 2, primary ? onAccent(accent) : -1, 0.72f, true);
        hits.add(new Hit(x, y, ww, hh, r));
    }

    private void toggle(GuiGraphicsExtractor g, int x, int y, boolean on, Runnable flip) {
        int accent = OverviewScreen.accentColor();
        boolean hov = hover(x, y, 36, 16);
        int track = on ? (hov ? mix(accent, -1, 0.15f) : accent) : (hov ? -13421773 : -14408668);
        OverviewScreen.round(g, x, y, 36, 16, 8, track);
        OverviewScreen.round(g, on ? x + 22 : x + 2, y + 2, 12, 12, 6, on ? -1 : -6250336);
        hits.add(new Hit(x, y, 36, 16, flip));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        int x = g.mouseX();
        int y = g.mouseY();
        float f = g.partialTicks();
        g.fill(0, 0, this.width, this.height, 0x99000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float f = g.partialTicks();
        if (mountAt == null) super.extractRenderState(g);
        mx = mouseX;
        my = mouseY;
        hits.clear();
        if (mountAt != null) {
            px = mountAt[0]; py = mountAt[1]; pw = mountAt[2]; ph = mountAt[3];
        } else {
            pw = Math.min(500, this.width - 30);
            ph = Math.min(280, this.height - 30);
            px = (this.width - pw) / 2;
            py = (this.height - ph) / 2;
        }
        box(g, px, py, pw, ph, BG, BORDER);
        int accent = OverviewScreen.accentColor();
        int lw = Math.round((pw - 36) * 0.46f);
        int x = px + 12, y = py + 10;

        text(g, "Stream chat", x, y, -1, 1.1f, true);
        caps(g, "PLATFORM", x, y + 22, SUB);
        String[] names = {"Twitch", "TikTok"};
        int sx = x;
        for (int i = 0; i < names.length; i++) {
            int ww = w(names[i], 0.72f, true) + 18;
            boolean sel = platform == i, hov = hover(sx, y + 32, ww, 16);
            g.fill(sx, y + 32, sx + ww, y + 48, sel ? accent : hov ? mix(BG, accent, 0.3f) : FIELD);
            text(g, names[i], sx + 9, y + 37, sel ? onAccent(accent) : SUB, 0.72f, true);
            final int idx = i;
            hits.add(new Hit(sx, y + 32, ww, 16, () -> { platform = idx; note = ""; }));
            sx += ww + 1;
        }

        caps(g, "CHANNEL", x, y + 58, SUB);
        int fy = y + 68;
        box(g, x, fy, lw, 18, FIELD, typing ? accent : BORDER);
        if (channel.isEmpty() && !typing) {
            text(g, "@name or link", x + 7, fy + 5, MUTED, 0.74f, false);
        } else {
            String shown = channel;
            while (shown.length() > 0 && w(shown, 0.74f, false) > lw - 16) shown = shown.substring(1);
            text(g, shown, x + 7, fy + 5, -1, 0.74f, false);
            if (typing && System.currentTimeMillis() / 500L % 2L == 0L) {
                int cx = x + 8 + w(shown, 0.74f, false);
                g.fill(cx, fy + 4, cx + 1, fy + 13, -1);
            }
        }
        hits.add(new Hit(x, fy, lw, 18, () -> typing = true));

        boolean on = TwitchChat.connected();
        button(g, on ? "DISCONNECT" : "CONNECT", x, fy + 24, lw, 18, !on, () -> {
            if (TwitchChat.connected()) TwitchChat.disconnect(); else connect();
        });
        String status = !note.isEmpty() ? note : TwitchChat.status.isEmpty() ? "Type their @ and press Enter." : TwitchChat.status;
        text(g, status, x, fy + 48, status.startsWith("Connected") ? GREEN : MUTED, 0.66f, false);

        // on screen
        int oy = py + ph - 64;
        g.fill(x, oy - 8, x + lw, oy - 7, BORDER);
        caps(g, "ON SCREEN", x, oy, -1);
        text(g, "Show chat on screen", x, oy + 18, SUB, 0.74f, false);
        toggle(g, x + lw - 36, oy + 14, Settings.S.chatOnScreen, () -> { Settings.S.chatOnScreen = !Settings.S.chatOnScreen; Settings.save(); });
        button(g, "MOVE AND RESIZE", x, oy + 36, 120, 16, false, () -> this.minecraft.gui.setScreen(new OverlayEditorScreen(self())));
        if (mountAt == null) button(g, "DONE", px + pw - 12 - 70, oy + 36, 70, 16, true, this::onClose);

        // chat preview
        int rx = x + lw + 12, rw = px + pw - 12 - rx;
        caps(g, "CHAT", rx, y + 22, SUB);
        int boxY = y + 32, boxH = oy - 14 - boxY;
        box(g, rx, boxY, rw, boxH, FIELD, BORDER);
        List<TwitchChat.Msg> msgs = TwitchChat.snapshot();
        if (!on && msgs.isEmpty()) {
            String t = "Connect to a channel to see its chat";
            text(g, t, rx + (rw - w(t, 0.7f, false)) / 2, boxY + boxH / 2 - 4, MUTED, 0.7f, false);
        } else {
            ChatHud.box(g, this.font, rx, boxY, rw, boxH, msgs, false);
        }
    }

    private void connect() {
        typing = false;
        if (platform == 1) {
            note = "TikTok chat isn't supported yet - use Twitch.";
            return;
        }
        note = "";
        Settings.S.chatChannel = channel.trim();
        Settings.save();
        TwitchChat.connect(channel);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent e, boolean dbl) {
        if (mountAt != null && (e.button() != 0 || !contains(e.x(), e.y()))) return false;
        if (e.button() != 0) return super.mouseClicked(e, dbl);
        List<Hit> list = new ArrayList<>(hits);
        for (int i = list.size() - 1; i >= 0; i--) {
            Hit h = list.get(i);
            if (e.x() < h.x() || e.x() >= h.x() + h.w() || e.y() < h.y() || e.y() >= h.y() + h.h()) continue;
            typing = false;
            h.run().run();
            return true;
        }
        typing = false;
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        int key = e.key();
        if (typing) {
            switch (key) {
                case 256 -> typing = false;
                case 259 -> { if (!channel.isEmpty()) channel = channel.substring(0, channel.length() - 1); }
                case 257, 335 -> connect();
                case 86 -> {
                    if ((e.modifiers() & 2) != 0) {
                        for (char c : this.minecraft.keyboardHandler.getClipboard().toCharArray()) type(c);
                    }
                }
                default -> { }
            }
            return true;
        }
        if (mountAt != null) return false;
        if (key == 256) { onClose(); return true; }
        return super.keyPressed(e);
    }

    @Override
    public boolean charTyped(CharacterEvent e) {
        if (!typing) return mountAt != null ? false : super.charTyped(e);
        for (char c : Character.toString(e.codepoint()).toCharArray()) type(c);
        return true;
    }

    private void type(char c) {
        if (c >= 32 && channel.length() < 80) channel += c;
    }

    @Override
    public void onClose() {
        Settings.save();
        this.minecraft.gui.setScreen(back);
    }
}

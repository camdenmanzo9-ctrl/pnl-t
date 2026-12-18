/*
 * Decompiled with CFR 0.153-local.
 * 
 * Could not load the following classes:
 *  net.minecraft.client.gui.GuiGraphicsExtractor
 *  net.minecraft.client.gui.components.Button
 *  net.minecraft.client.gui.components.events.GuiEventListener
 *  net.minecraft.client.gui.screens.ChatScreen
 *  net.minecraft.client.gui.screens.Screen
 *  net.minecraft.network.chat.Component
 */
package dev.profit.dashboard;

import dev.profit.dashboard.Alerts;
import dev.profit.dashboard.Money;
import dev.profit.dashboard.Settings;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class PayConfirmScreen
extends Screen {
    public static String approved = null;
    public static PayConfirmScreen pending = null;
    private final String command;
    private final String target;
    private final long amount;
    private final boolean test;
    private final long opened = System.currentTimeMillis();
    private Button confirm;
    private Button cancel;

    public PayConfirmScreen(String command, String target, long amount, boolean test) {
        super((Component)Component.literal((String)"Confirm payment"));
        this.command = command;
        this.target = target;
        this.amount = amount;
        this.test = test;
    }

    public boolean isPauseScreen() {
        return false;
    }

    private static final int W = 310, H = 196;

    protected void init() {
        int x = (this.width - W) / 2;
        int y = (this.height - H) / 2;
        int bw = (W - 44) / 2;
        // invisible click areas; the buttons are drawn in extractRenderState
        this.confirm = (Button)this.addRenderableWidget(Button.builder((Component)Component.literal((String)"Confirm"), b -> this.doConfirm()).bounds(x + 18, y + H - 42, bw, 28).build());
        this.cancel = (Button)this.addRenderableWidget(Button.builder((Component)Component.literal((String)"Cancel"), b -> this.onClose()).bounds(x + 26 + bw, y + H - 42, bw, 28).build());
        this.confirm.setAlpha(0.0f);
        this.cancel.setAlpha(0.0f);
    }

    private long waitLeft() {
        return Math.max(0L, (long)(Settings.S.payDelay * 1000.0f) - (System.currentTimeMillis() - this.opened));
    }

    private void doConfirm() {
        if (this.waitLeft() > 0L) {
            return;
        }
        if (this.test || this.minecraft == null) {
            this.onClose();
            return;
        }
        approved = this.command;
        this.minecraft.gui.setScreen((Screen)new ChatScreen("/" + this.command, false));
    }

    private static int argb(int rgb, int a) {
        return a << 24 | rgb & 0xFFFFFF;
    }

    private static int rainbow(double t) {
        double h = (t % 1.0 + 1.0) % 1.0 * 6.0;
        int i = (int)h;
        double fr = h - (double)i;
        int q = (int)(255.0 * (1.0 - fr));
        int tt = (int)(255.0 * fr);
        int r, g, b;
        switch (i) {
            case 0 -> { r = 255; g = tt; b = 0; }
            case 1 -> { r = q; g = 255; b = 0; }
            case 2 -> { r = 0; g = 255; b = tt; }
            case 3 -> { r = 0; g = q; b = 255; }
            case 4 -> { r = tt; g = 0; b = 255; }
            default -> { r = 255; g = 0; b = q; }
        }
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    public void extractBackground(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float delta = g.partialTicks();
        g.fill(0, 0, this.width, this.height, PayConfirmScreen.argb(0, Settings.S.payDim * 255 / 100));
    }

    private void face(GuiGraphicsExtractor g, int x, int y, int size) {
        try {
            if (Settings.S.skinFaces && this.minecraft != null && this.minecraft.getConnection() != null) {
                net.minecraft.client.multiplayer.PlayerInfo info = this.minecraft.getConnection().getPlayerInfo(this.target);
                net.minecraft.world.entity.player.PlayerSkin skin = info != null ? info.getSkin() : HistorySkinCache.get(this.minecraft, this.target);
                net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, skin, x, y, size);
                return;
            }
        } catch (Exception ignored) {
        }
        OverviewScreen.round(g, x, y, size, size, 3, PayConfirmScreen.argb(Settings.S.payAccent, 255));
        String l = this.target.isEmpty() ? "?" : this.target.substring(0, 1).toUpperCase(java.util.Locale.US);
        Fonts.draw(g, this.font, l, x + (size - Fonts.width(this.font, l, 1.3f, true)) / 2, y + size / 2 - 5, -1, 1.3f, true);
    }

    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX();
        int mouseY = g.mouseY();
        float delta = g.partialTicks();
        super.extractRenderState(g);
        Settings s = Settings.S;
        int x = (this.width - W) / 2;
        int y = (this.height - H) / 2;
        double t = (double)System.currentTimeMillis() / 1500.0;
        // pop in: 160ms ease-out (slides up a few pixels)
        float in = Math.min(1.0f, (System.currentTimeMillis() - this.opened) / 160.0f);
        in = 1.0f - (1.0f - in) * (1.0f - in) * (1.0f - in);
        int dy = Math.round((1.0f - in) * 8.0f);
        y += dy;
        int accent = PayConfirmScreen.argb(s.payAccent, 255);
        // card: soft shadow, thin border, filled body
        OverviewScreen.round(g, x - 2, y - 1, W + 4, H + 4, 8, 0x40000000);
        OverviewScreen.round(g, x, y, W, H, 7, OverviewScreen.mixColor(PayConfirmScreen.argb(s.payBg, 255), -1, 0.12f));
        OverviewScreen.round(g, x + 1, y + 1, W - 2, H - 2, 6, PayConfirmScreen.argb(s.payBg, 255));
        // accent line along the top (rainbow if turned on)
        int lx = x + 10, lw = W - 20;
        for (int px = 0; px < lw; px += 2) {
            int c = s.payRainbow ? PayConfirmScreen.rainbow(t + (double)px / (double)lw) : accent;
            g.fill(lx + px, y + 1, lx + px + 2, y + 3, c);
        }
        // header
        Fonts.draw(g, this.font, "CONFIRM PAYMENT", x + 18, y + 15, PayConfirmScreen.argb(s.payAccent, 220), 1.0f, true);
        if (this.test) {
            int tw = Fonts.width(this.font, "TEST", 0.85f, true) + 12;
            int tx = x + W - 18 - tw;
            OverviewScreen.round(g, tx, y + 11, tw, 16, 4, 0x33FFFFFF);
            Fonts.draw(g, this.font, "TEST", tx + 6, y + 15, -1, 0.85f, true);
        }
        // who
        this.face(g, x + 18, y + 36, 24);
        Fonts.draw(g, this.font, "Pay", x + 50, y + 36, -7696482, 0.95f, false);
        Fonts.draw(g, this.font, this.target, x + 50, y + 48, PayConfirmScreen.argb(s.payName, 255), 1.3f, true);
        // amount
        String amt = Money.format(this.amount);
        Fonts.draw(g, this.font, amt, x + 18, y + 70, PayConfirmScreen.argb(s.payAmount, 255), 2.4f, true);
        int ty = y + 106;
        if (s.payShowTax) {
            long tax = Math.round((double)this.amount * ((double)s.payTax / 100.0));
            Fonts.draw(g, this.font, "+" + Money.format(tax) + " tax (" + s.payTax + "%)", x + 18, ty, -6643539, 1.0f, false);
            String total = "Total " + Money.format(this.amount + tax);
            Fonts.draw(g, this.font, total, x + W - 18 - Fonts.width(this.font, total, 1.0f, true), ty, -1, 1.0f, true);
            ty += 15;
        }
        g.fill(x + 18, ty + 2, x + W - 18, ty + 3, 0x1AFFFFFF);
        Fonts.draw(g, this.font, "Confirm puts it in chat, then you press Enter", x + 18, ty + 9, -9538685, 0.9f, false);
        long left = this.waitLeft();
        this.confirm.setY(y + H - 42);
        this.cancel.setY(y + H - 42);
        float wait = s.payDelay <= 0.0f ? 0.0f : left / (s.payDelay * 1000.0f);
        this.drawButton(g, this.confirm, left > 0L ? "Wait " + String.format("%.1f", (double)left / 1000.0) + "s" : "Confirm", s.payConfirm, true, wait, mouseX, mouseY);
        this.drawButton(g, this.cancel, "Cancel", s.payCancel, false, 0.0f, mouseX, mouseY);
    }

    /** filled = solid button (Confirm); otherwise an outline button (Cancel). wait = part still waiting (0..1). */
    private void drawButton(GuiGraphicsExtractor g, Button b, String label, int color, boolean filled, float wait, int mx, int my) {
        int x = b.getX();
        int y = b.getY();
        int w = b.getWidth();
        int h = b.getHeight();
        boolean hover = wait <= 0.0f && mx >= x && mx < x + w && my >= y && my < y + h;
        float hv = OverviewScreen.hoverAmount(b, hover);
        int c = PayConfirmScreen.argb(color, 255);
        if (filled) {
            int body = wait > 0.0f ? OverviewScreen.mixColor(c, 0xFF2A2D35, 0.65f) : OverviewScreen.mixColor(c, -1, 0.15f * hv);
            OverviewScreen.round(g, x, y, w, h, 4, body);
            if (wait > 0.0f) {   // fills up while you wait
                int fw = Math.round(w * (1.0f - wait));
                if (fw > 0) {
                    g.enableScissor(x, y, x + fw, y + h);
                    OverviewScreen.round(g, x, y, w, h, 4, OverviewScreen.mixColor(c, 0xFF2A2D35, 0.25f));
                    g.disableScissor();
                }
            }
        } else {
            OverviewScreen.round(g, x, y, w, h, 4, OverviewScreen.mixColor(0xFF3A3E48, c, 0.4f + 0.6f * hv));
            OverviewScreen.round(g, x + 1, y + 1, w - 2, h - 2, 3, OverviewScreen.mixColor(0xFF15171C, c, 0.12f * hv));
        }
        int tc = filled ? -1 : OverviewScreen.mixColor(OverviewScreen.mixColor(c, -1, 0.35f), -1, hv);
        Fonts.draw(g, this.font, label, x + (w - Fonts.width(this.font, label, 1.15f, true)) / 2, y + (h - 9) / 2, tc, 1.15f, true);
    }
}

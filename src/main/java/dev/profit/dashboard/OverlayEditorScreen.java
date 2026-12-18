/*
 * Decompiled with CFR 0.153-local.
 * 
 * Could not load the following classes:
 *  net.minecraft.client.gui.GuiGraphicsExtractor
 *  net.minecraft.client.gui.components.Button
 *  net.minecraft.client.gui.components.events.GuiEventListener
 *  net.minecraft.client.gui.screens.Screen
 *  net.minecraft.client.input.KeyEvent
 *  net.minecraft.client.input.MouseButtonEvent
 *  net.minecraft.network.chat.Component
 */
package dev.profit.dashboard;

import dev.profit.dashboard.BoardSettingsScreen;
import dev.profit.dashboard.Fonts;
import dev.profit.dashboard.OverlayGeometry;
import dev.profit.dashboard.OverlayLayout;
import dev.profit.dashboard.OverviewScreen;
import dev.profit.dashboard.Settings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public class OverlayEditorScreen
extends Screen {
    private final Screen parent;
    private final List<OverlayLayout.Panel> panels = OverlayLayout.panels();
    private final List<Button> buttons = new ArrayList<Button>();
    private int selected;
    private OverlayLayout.Panel dragging;
    private OverlayGeometry.Box start;
    private float initialSize;
    private double grabX;
    private double grabY;
    private boolean resizing;
    private Button panelButton;
    private Button snapButton;

    public OverlayEditorScreen(Screen screen) {
        super((Component)Component.literal((String)"Overlay editor"));
        this.parent = screen;
    }

    public boolean isPauseScreen() {
        return false;
    }

    private int accent() {
        return 0xFF000000 | Settings.S.settingsThemeAccent;
    }

    private Button button(int n, int n2, int n3, String string, Runnable runnable) {
        Button button2 = Button.builder((Component)Component.literal((String)string), button -> runnable.run()).bounds(n, n2, n3, 20).build();
        this.buttons.add(button2);
        return (Button)this.addWidget(button2);
    }

    // one floating toolbar, centered at the bottom
    private int barX, barY, barW;
    private int sizeLabelX;
    private Button doneButton;

    protected void init() {
        this.buttons.clear();
        int gap = 4, sep = 10;
        int panelW = Math.max(90, Math.min(140, this.width - 360));
        this.barW = 8 + panelW + sep + 20 + 36 + 20 + sep + 60 + gap + 76 + gap + 50 + sep + 52 + 8;
        this.barX = (this.width - this.barW) / 2;
        this.barY = this.barCovers() ? 6 : this.height - 34;   // move the bar to the top if a HUD sits under it
        int x = this.barX + 8, y = this.barY + 5;
        this.panelButton = this.button(x, y, panelW, "", () -> this.selected = (this.selected + 1) % this.panels.size());
        x += panelW + sep;
        this.button(x, y, 20, "\u2212", () -> this.changeSize(-0.05f));
        this.sizeLabelX = x + 20;
        x += 20 + 36;
        this.button(x, y, 20, "+", () -> this.changeSize(0.05f));
        x += 20 + sep;
        this.snapButton = this.button(x, y, 60, "", () -> {
            Settings.S.overlaySnap = !Settings.S.overlaySnap;
            Settings.save();
        });
        x += 60 + gap;
        this.button(x, y, 76, "Game text", () -> this.minecraft.gui.setScreen((Screen) new BoardSettingsScreen(this)));
        x += 76 + gap;
        this.button(x, y, 50, "Reset", () -> {
            OverlayLayout.Panel panel = this.panels.get(this.selected);
            if (panel.available()) {
                this.remember(this.selected);
                panel.reset();
                panel.save();
            }
        });
        x += 50 + sep;
        this.doneButton = this.button(x, y, 52, "Done", this::onClose);
    }


    // ---- undo (Ctrl+Z): remembers where a HUD was before each move, resize or reset ----
    private final java.util.ArrayDeque<Object[]> undo = new java.util.ArrayDeque<Object[]>();   // {panel index, box, size}

    private void remember(int index) {
        OverlayLayout.Panel p = this.panels.get(index);
        if (!p.available()) return;
        this.undo.push(new Object[]{index, p.bounds(this.minecraft), p.size()});
        while (this.undo.size() > 50) this.undo.removeLast();
    }

    private void undoLast() {
        Object[] u = this.undo.poll();
        if (u == null) return;
        OverlayLayout.Panel p = this.panels.get((Integer) u[0]);
        OverlayGeometry.Box b = (OverlayGeometry.Box) u[1];
        p.resize(this.minecraft, (Float) u[2]);
        p.move(this.minecraft, b.x(), b.y());
        p.save();
        this.selected = (Integer) u[0];
    }

    // ---- alignment guides: snap to screen center/edges and to other HUDs while dragging ----
    private final java.util.List<int[]> guides = new java.util.ArrayList<int[]>();   // {vertical?1:0, position}

    private int align(int pos, int size, boolean vertical, int screen) {
        int best = pos;
        int bestD = 5;   // snaps when within 4 pixels
        int line = Integer.MIN_VALUE;
        java.util.List<int[]> targets = new java.util.ArrayList<int[]>();   // {target position for our left/top, guide line}
        targets.add(new int[]{screen / 2 - size / 2, screen / 2});
        targets.add(new int[]{4, 4});
        targets.add(new int[]{screen - size - 4, screen - 4});
        for (OverlayLayout.Panel o : this.panels) {
            if (o == this.dragging || !o.available() || !o.active()) continue;
            OverlayGeometry.Box b = o.bounds(this.minecraft);
            int a = vertical ? b.x() : b.y();
            int l = vertical ? b.w() : b.h();
            targets.add(new int[]{a, a});                       // left to left
            targets.add(new int[]{a + l - size, a + l});        // right to right
            targets.add(new int[]{a + l + 4, a + l + 2});       // just after it
            targets.add(new int[]{a - size - 4, a - 2});        // just before it
            targets.add(new int[]{a + l / 2 - size / 2, a + l / 2});   // centers
        }
        for (int[] t : targets) {
            int d = Math.abs(pos - t[0]);
            if (d < bestD) { bestD = d; best = t[0]; line = t[1]; }
        }
        if (line != Integer.MIN_VALUE) this.guides.add(new int[]{vertical ? 1 : 0, line});
        return best;
    }

    private void changeSize(float f) {
        OverlayLayout.Panel panel = this.panels.get(this.selected);
        if (panel.available()) {
            this.remember(this.selected);
            panel.resize(this.minecraft, panel.size() + f);
            panel.save();
        }
    }

    private void begin(int n, MouseButtonEvent mouseButtonEvent, boolean bl) {
        this.selected = n;
        this.remember(n);
        this.dragging = this.panels.get(n);
        this.start = this.dragging.bounds(this.minecraft);
        this.initialSize = this.dragging.size();
        this.resizing = bl;
        this.grabX = mouseButtonEvent.x() - (double)this.start.x();
        this.grabY = mouseButtonEvent.y() - (double)this.start.y();
    }

    private void finishDrag() {
        if (this.dragging != null) {
            this.dragging.save();
            this.dragging = null;
            this.guides.clear();
            int wasY = this.barY;
            if ((this.barCovers() ? 6 : this.height - 34) != wasY) this.rebuildWidgets();   // HUD dropped under the bar: move the bar
        }
    }

    /** True if any HUD on screen is under the bottom toolbar (or its hint line). */
    private boolean barCovers() {
        if (this.minecraft == null) return false;
        int top = this.height - 34 - 14;
        for (OverlayLayout.Panel p : this.panels) {
            if (!p.available() || !p.active()) continue;
            OverlayGeometry.Box b = p.bounds(this.minecraft);
            if (b.y() + b.h() > top) return true;
        }
        return false;
    }

    public boolean mouseClicked(MouseButtonEvent mouseButtonEvent, boolean bl) {
        if (super.mouseClicked(mouseButtonEvent, bl)) {
            return true;
        }
        if (mouseButtonEvent.button() != 0) {
            return false;
        }
        OverlayLayout.Panel panel = this.panels.get(this.selected);
        if (panel.available() && panel.bounds(this.minecraft).handle(mouseButtonEvent.x(), mouseButtonEvent.y())) {
            this.begin(this.selected, mouseButtonEvent, true);
            return true;
        }
        if (panel.available() && panel.bounds(this.minecraft).contains(mouseButtonEvent.x(), mouseButtonEvent.y())) {
            this.begin(this.selected, mouseButtonEvent, false);
            return true;
        }
        int n = this.panels.size() - 1;
        while (n >= 0) {
            OverlayLayout.Panel panel2 = this.panels.get(n);
            if (panel2.available() && panel2.active() && panel2.bounds(this.minecraft).contains(mouseButtonEvent.x(), mouseButtonEvent.y())) {
                this.begin(n, mouseButtonEvent, false);
                return true;
            }
            --n;
        }
        return false;
    }

    public boolean mouseDragged(MouseButtonEvent mouseButtonEvent, double d, double d2) {
        if (this.dragging == null) {
            return super.mouseDragged(mouseButtonEvent, d, d2);
        }
        if (this.resizing) {
            this.dragging.resize(this.minecraft, OverlayGeometry.resized(this.start, this.initialSize, mouseButtonEvent.x(), mouseButtonEvent.y()));
            this.dragging.move(this.minecraft, this.start.x(), this.start.y());
        } else {
            OverlayGeometry.Box box = this.dragging.bounds(this.minecraft);
            this.guides.clear();
            int n = OverlayGeometry.clamp(OverlayGeometry.snap(mouseButtonEvent.x() - this.grabX, Settings.S.overlaySnap), box.w(), this.width);
            int n2 = OverlayGeometry.clamp(OverlayGeometry.snap(mouseButtonEvent.y() - this.grabY, Settings.S.overlaySnap), box.h(), this.height);
            if (!Settings.S.overlaySnap) {   // smart guides when grid snap is off (hold Alt to place freely)
                if (!this.altDown) {
                    n = OverlayGeometry.clamp(this.align(n, box.w(), true, this.width), box.w(), this.width);
                    n2 = OverlayGeometry.clamp(this.align(n2, box.h(), false, this.height), box.h(), this.height);
                }
            }
            this.dragging.move(this.minecraft, n, n2);
        }
        return true;
    }

    public boolean mouseReleased(MouseButtonEvent mouseButtonEvent) {
        if (this.dragging != null) {
            this.finishDrag();
            return true;
        }
        return super.mouseReleased(mouseButtonEvent);
    }

    public boolean keyPressed(KeyEvent keyEvent) {
        OverlayLayout.Panel panel = this.panels.get(this.selected);
        int n = keyEvent.key();
        if (n == 342 || n == 346) {
            this.altDown = true;
        }
        if (n == 90 && (keyEvent.modifiers() & 2) != 0) {   // Ctrl+Z
            this.undoLast();
            return true;
        }
        if (panel.available() && n >= 262 && n <= 265) {
            this.remember(this.selected);
            int n2 = (keyEvent.modifiers() & 1) != 0 ? 10 : 1;
            OverlayGeometry.Box box = panel.bounds(this.minecraft);
            int n3 = box.x() + (n == 262 ? n2 : (n == 263 ? -n2 : 0));
            int n4 = box.y() + (n == 264 ? n2 : (n == 265 ? -n2 : 0));
            panel.move(this.minecraft, OverlayGeometry.clamp(n3, box.w(), this.width), OverlayGeometry.clamp(n4, box.h(), this.height));
            panel.save();
            return true;
        }
        if (n == 82 && panel.available()) {
            this.remember(this.selected);
            panel.reset();
            panel.save();
            return true;
        }
        return super.keyPressed(keyEvent);
    }

    private boolean altDown;

    public boolean keyReleased(KeyEvent keyEvent) {
        if (keyEvent.key() == 342 || keyEvent.key() == 346) {
            this.altDown = false;
        }
        return super.keyReleased(keyEvent);
    }

    public void onClose() {
        this.finishDrag();
        Settings.save();
        this.minecraft.gui.setScreen(this.parent);
    }

    public void removed() {
        this.finishDrag();
        super.removed();
    }

    public void extractBackground(GuiGraphicsExtractor guiGraphicsExtractor) {
        int n = guiGraphicsExtractor.mouseX();
        int n2 = guiGraphicsExtractor.mouseY();
        float f = guiGraphicsExtractor.partialTicks();
        guiGraphicsExtractor.fill(0, 0, this.width, this.height, 0x18000000);
    }

    private void text(GuiGraphicsExtractor guiGraphicsExtractor, String string, int n, int n2, int n3, float f, boolean bl) {
        Fonts.draw(guiGraphicsExtractor, this.font, string, n, n2, n3, f, bl);
    }

    private void drawPanel(GuiGraphicsExtractor guiGraphicsExtractor, OverlayLayout.Panel panel, boolean bl) {
        int n;
        if (!panel.available() || !bl) {
            return;
        }
        OverlayGeometry.Box box = panel.bounds(this.minecraft);
        int n2 = n = bl ? this.accent() : -1715417633;
        if (!panel.active()) {
            OverviewScreen.round(guiGraphicsExtractor, box.x(), box.y(), box.w(), box.h(), 3, 1745885222);
            if (box.h() > 28) {
                this.text(guiGraphicsExtractor, "Empty / disabled preview", box.x() + 6, box.y() + 18, -4537132, 0.7f, false);
            }
        }
        this.outline(guiGraphicsExtractor, box, n);
        OverviewScreen.round(guiGraphicsExtractor, box.x() + box.w() - 6, box.y() + box.h() - 6, 8, 8, 4, n);   // round resize handle
    }

    public void extractRenderState(GuiGraphicsExtractor guiGraphicsExtractor) {
        int n = guiGraphicsExtractor.mouseX();
        int n2 = guiGraphicsExtractor.mouseY();
        float f = guiGraphicsExtractor.partialTicks();
        super.extractRenderState(guiGraphicsExtractor);
        OverlayLayout.Panel panel = this.panels.get(this.selected);
        for (OverlayLayout.Panel other : this.panels) {   // faint outline on every other HUD; name shows when you hover it
            if (other == panel || !other.available() || !other.active()) continue;
            OverlayGeometry.Box b = other.bounds(this.minecraft);
            this.outline(guiGraphicsExtractor, b, 0x40FFFFFF);
            if (b.contains(n, n2)) this.label(guiGraphicsExtractor, other.name, b, 0xCC2A2F3A, 0xFFE6E9EF);
        }
        for (int[] gl : this.guides) {   // alignment lines while dragging
            if (gl[0] == 1) guiGraphicsExtractor.fill(gl[1], 0, gl[1] + 1, this.height, 0xCCFF4FD8);
            else guiGraphicsExtractor.fill(0, gl[1], this.width, gl[1] + 1, 0xCCFF4FD8);
        }
        this.drawPanel(guiGraphicsExtractor, panel, true);
        if (panel.available()) this.label(guiGraphicsExtractor, panel.name, panel.bounds(this.minecraft), this.accent(), 0xFF0E1116);
        // toolbar
        OverviewScreen.round(guiGraphicsExtractor, this.barX - 1, this.barY - 1, this.barW + 2, 32, 9, 0x33FFFFFF);
        OverviewScreen.round(guiGraphicsExtractor, this.barX, this.barY, this.barW, 30, 8, 0xF00E1116);
        this.panelButton.setMessage((Component) Component.literal(panel.name + "  \u203a"));
        this.snapButton.setMessage((Component) Component.literal("Grid " + (Settings.S.overlaySnap ? "on" : "off")));
        for (Button b : this.buttons) {
            boolean hover = b.isMouseOver((double) n, (double) n2);
            boolean done = b == this.doneButton;
            int bg = done ? (hover ? OverviewScreen.alpha(this.accent(), 255) : OverviewScreen.alpha(this.accent(), 220)) : hover ? 0xFF2A303B : 0xFF1A1F27;
            OverviewScreen.round(guiGraphicsExtractor, b.getX(), b.getY(), b.getWidth(), b.getHeight(), 5, bg);
            String label = b.getMessage().getString();
            this.text(guiGraphicsExtractor, label, b.getX() + (b.getWidth() - Fonts.width(this.font, label, 0.8f, true)) / 2, b.getY() + 6, done ? 0xFF0E1116 : 0xFFE6E9EF, 0.8f, true);
        }
        for (int sx : new int[]{this.panelButton.getX() + this.panelButton.getWidth() + 5, this.snapButton.getX() - 5, this.doneButton.getX() - 5}) {
            guiGraphicsExtractor.fill(sx, this.barY + 8, sx + 1, this.barY + 22, 0x22FFFFFF);
        }
        String pct = Math.round(panel.size() * 100.0f) + "%";
        this.text(guiGraphicsExtractor, pct, this.sizeLabelX + (36 - Fonts.width(this.font, pct, 0.8f, true)) / 2, this.barY + 11, 0xFFE6E9EF, 0.8f, true);
        if (this.dragging == null) {
            String hint = panel.available() ? "Drag to move \u00b7 corner to resize \u00b7 arrows nudge \u00b7 Ctrl+Z undo \u00b7 Alt skips guides" : "Install Balance HUD to edit this panel";
            this.text(guiGraphicsExtractor, hint, (this.width - Fonts.width(this.font, hint, 0.6f, false)) / 2, this.barY < this.height / 2 ? this.barY + 35 : this.barY - 11, 0x99FFFFFF, 0.6f, false);
        }
    }

    private void outline(GuiGraphicsExtractor g, OverlayGeometry.Box b, int c) {
        g.fill(b.x() + 1, b.y(), b.x() + b.w() - 1, b.y() + 1, c);
        g.fill(b.x() + 1, b.y() + b.h() - 1, b.x() + b.w() - 1, b.y() + b.h(), c);
        g.fill(b.x(), b.y() + 1, b.x() + 1, b.y() + b.h() - 1, c);
        g.fill(b.x() + b.w() - 1, b.y() + 1, b.x() + b.w(), b.y() + b.h() - 1, c);
    }

    /** Small name pill sitting on top of a HUD's outline. */
    private void label(GuiGraphicsExtractor g, String name, OverlayGeometry.Box b, int bg, int fg) {
        int w = Fonts.width(this.font, name, 0.6f, true) + 8;
        int y = b.y() >= 11 ? b.y() - 11 : b.y() + b.h() + 2;
        OverviewScreen.round(g, b.x(), y, w, 10, 3, bg);
        this.text(g, name, b.x() + 4, y + 2, fg, 0.6f, true);
    }
}


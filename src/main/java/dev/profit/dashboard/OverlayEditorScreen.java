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

    protected void init() {
        this.buttons.clear();
        int n = this.height - 56;
        this.button(216, n + 27, 108, "Edit game text", () -> this.minecraft.setScreen((Screen)new BoardSettingsScreen(this)));
        this.panelButton = this.button(8, n, Math.max(96, Math.min(200, this.width - 140)), "", () -> {
            this.selected = (this.selected + 1) % this.panels.size();
        });
        this.button(this.width - 116, n, 50, "Reset", () -> {
            OverlayLayout.Panel panel = this.panels.get(this.selected);
            if (panel.available()) {
                this.remember(this.selected);
                panel.reset();
                panel.save();
            }
        });
        this.button(this.width - 60, n, 52, "Done", this::onClose);
        this.button(8, n + 27, 22, "\u2212", () -> this.changeSize(-0.05f));
        this.button(34, n + 27, 22, "+", () -> this.changeSize(0.05f));
        this.snapButton = this.button(128, n + 27, 76, "", () -> {
            Settings.S.overlaySnap = !Settings.S.overlaySnap;
            Settings.save();
        });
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
        }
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
        this.minecraft.setScreen(this.parent);
    }

    public void removed() {
        this.finishDrag();
        super.removed();
    }

    public void extractBackground(GuiGraphicsExtractor guiGraphicsExtractor, int n, int n2, float f) {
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
        guiGraphicsExtractor.fill(box.x(), box.y(), box.x() + box.w(), box.y() + 1, n);
        guiGraphicsExtractor.fill(box.x(), box.y() + box.h() - 1, box.x() + box.w(), box.y() + box.h(), n);
        guiGraphicsExtractor.fill(box.x(), box.y(), box.x() + 1, box.y() + box.h(), n);
        guiGraphicsExtractor.fill(box.x() + box.w() - 1, box.y(), box.x() + box.w(), box.y() + box.h(), n);
        guiGraphicsExtractor.fill(box.x() + box.w() - 8, box.y() + box.h() - 8, box.x() + box.w(), box.y() + box.h(), n);
        guiGraphicsExtractor.fill(box.x() + box.w() - 6, box.y() + box.h() - 5, box.x() + box.w() - 1, box.y() + box.h() - 4, -15656924);
        guiGraphicsExtractor.fill(box.x() + box.w() - 5, box.y() + box.h() - 6, box.x() + box.w() - 4, box.y() + box.h() - 1, -15656924);
    }

    public void extractRenderState(GuiGraphicsExtractor guiGraphicsExtractor, int n, int n2, float f) {
        super.extractRenderState(guiGraphicsExtractor, n, n2, f);
        OverlayLayout.Panel panel = this.panels.get(this.selected);
        for (OverlayLayout.Panel other : this.panels) {   // faint outline on every other HUD so you can see them all
            if (other == panel || !other.available() || !other.active()) continue;
            OverlayGeometry.Box b = other.bounds(this.minecraft);
            int c = 0x55FFFFFF;
            guiGraphicsExtractor.fill(b.x(), b.y(), b.x() + b.w(), b.y() + 1, c);
            guiGraphicsExtractor.fill(b.x(), b.y() + b.h() - 1, b.x() + b.w(), b.y() + b.h(), c);
            guiGraphicsExtractor.fill(b.x(), b.y(), b.x() + 1, b.y() + b.h(), c);
            guiGraphicsExtractor.fill(b.x() + b.w() - 1, b.y(), b.x() + b.w(), b.y() + b.h(), c);
            this.text(guiGraphicsExtractor, other.name, b.x() + 3, b.y() - 9, 0xAAFFFFFF, 0.6f, false);
        }
        for (int[] gl : this.guides) {   // alignment lines while dragging
            if (gl[0] == 1) guiGraphicsExtractor.fill(gl[1], 0, gl[1] + 1, this.height, 0xCCFF4FD8);
            else guiGraphicsExtractor.fill(0, gl[1], this.width, gl[1] + 1, 0xCCFF4FD8);
        }
        this.drawPanel(guiGraphicsExtractor, panel, true);
        guiGraphicsExtractor.fill(0, this.height - 63, this.width, this.height, -284355551);
        this.panelButton.setMessage((Component)Component.literal((String)("Panel: " + panel.name)));
        this.snapButton.setMessage((Component)Component.literal((String)("Snap: " + (Settings.S.overlaySnap ? "ON" : "OFF"))));
        for (Button b : this.buttons) {
            OverviewScreen.round(guiGraphicsExtractor, b.getX(), b.getY(), b.getWidth(), b.getHeight(), 3, b.isMouseOver((double)n, (double)n2) ? -13285793 : -14470840);
            String string = b.getMessage().getString();
            this.text(guiGraphicsExtractor, string, b.getX() + (b.getWidth() - Fonts.width(this.font, string, 0.9f, true)) / 2, b.getY() + 6, -985860, 0.9f, true);
        }
        this.text(guiGraphicsExtractor, Math.round(panel.size() * 100.0f) + "%", 65, this.height - 23, this.accent(), 0.9f, true);
        String string = panel.available() ? "Drag to move \u00b7 corner to resize \u00b7 arrows nudge \u00b7 Ctrl+Z undo \u00b7 hold Alt to skip guides" : "Install Balance HUD to edit this panel";
        if (this.width > 650) {
            this.text(guiGraphicsExtractor, string, 334, this.height - 23, -4931116, 0.7f, false);
        }
    }
}


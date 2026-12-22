package dev.lostsky.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

// Single HUD editor: click to pick up / drop an element, right-click to reset one,
// Reset All button at the bottom, Esc saves and closes. All HUD edits live here.
// Dragged elements get a drop shadow, edges and the centre line snap, and the snapped axis
// is shown with a full length guide.
public class Editor extends Screen {
    private static final int SNAP = 5;

    private int held = -1, offX, offY;
    private int btnX1, btnY1, btnX2, btnY2;
    private boolean snapX, snapY;
    private float intro = 0f;
    private long last = System.currentTimeMillis();

    public Editor() {
        super(Component.literal(Text.s("SFVE")));
    }

    private void outline(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int c) {
        g.fill(x1, y1, x2, y1 + 1, c);
        g.fill(x1, y2 - 1, x2, y2, c);
        g.fill(x1, y1, x1 + 1, y2, c);
        g.fill(x2 - 1, y1, x2, y2, c);
    }

    private void layoutButton() {
        int bw = 110, bh = 22;
        btnX1 = (width - bw) / 2;
        btnX2 = btnX1 + bw;
        btnY1 = height - 36;
        btnY2 = btnY1 + bh;
    }

    // snap a dragged top left corner to the edges and the centre, in a small radius
    private int[] snap(int x, int y, int w, int h) {
        snapX = false;
        snapY = false;
        if (Math.abs(x) <= SNAP) { x = 0; snapX = true; }
        if (Math.abs(x + w - width) <= SNAP) { x = width - w; snapX = true; }
        if (Math.abs(x + w / 2 - width / 2) <= SNAP) { x = (width - w) / 2; snapX = true; }
        if (Math.abs(y) <= SNAP) { y = 0; snapY = true; }
        if (Math.abs(y + h - height) <= SNAP) { y = height - h; snapY = true; }
        if (Math.abs(y + h / 2 - height / 2) <= SNAP) { y = (height - h) / 2; snapY = true; }
        return new int[]{x, y};
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        long now = System.currentTimeMillis();
        float dt = Math.min(3f, Math.max(0.5f, (now - last) / 16.666f));
        last = now;
        intro = Paint.approach(intro, 1f, dt, 0.18f);

        layoutButton();
        g.fill(0, 0, width, height, Paint.alpha(0xFF000000, Math.round(150 * intro)));
        Paint.dots(g, 0, 0, width, height, 22, Paint.alpha(0xFFFFFFFF, Math.round(10 * intro)));
        Paint.vignette(g, width, height, Math.round(90 * intro));

        snapX = false;
        snapY = false;
        if (held >= 0) {
            int[] s = Overlay.size(mc, held, true);
            int[] p = snap(mx - offX, my - offY, s[0], s[1]);
            // drop shadow grows with the lift
            Paint.shadow(g, p[0], p[1], p[0] + s[0], p[1] + s[1], 6, 0, 4, 0x40);
            Overlay.place(mc, held, p[0], p[1], width, height);
        }

        for (int i = 0; i < Overlay.COUNT; i++) {
            int x = Overlay.left(mc, i, width, true), y = Overlay.top(mc, i, height, true);
            int[] s = Overlay.size(mc, i, true);
            boolean hover = held < 0 && mx >= x && mx < x + s[0] && my >= y && my < y + s[1];
            float lift = Paint.approach(0f, hover ? 1f : 0f, dt, 0.35f);
            if (lift > 0.02f) Paint.glow(g, x - 1, y - 1, x + s[0] + 1, y + s[1] + 1, 0xFFFFFFFF, 3, Math.round(40 * lift));
            Overlay.drawElem(g, mc, i, x, y, true);
            int c = held == i ? 0xFFFFFFFF : Paint.alpha(0xFFFFFFFF, Math.round(hover ? 200 : 90));
            outline(g, x - 1, y - 1, x + s[0] + 1, y + s[1] + 1, c);
            if (hover || held == i) {
                Paint.brackets(g, x - 2, y - 2, x + s[0] + 2, y + s[1] + 2, 6, 0xFFFFFFFF);
                String name = Overlay.NAMES[i];
                int bw = Ui.width(font, name) + 8;
                Paint.round(g, x - 1, Math.max(0, y - 12), x - 1 + bw, Math.max(0, y - 12) + 10, 0xCC000000);
                Ui.draw(g, font, name, x + 3, Math.max(0, y - 10), 0xFFFFFFFF, false);
            }
        }

        // snap guides
        if (snapX) {
            g.fill(width / 2, 0, width / 2 + 1, height, 0x66FFFFFF);
            g.fill(0, 0, width, 1, 0x22FFFFFF);
        }
        if (snapY) {
            g.fill(0, height / 2, width, height / 2 + 1, 0x66FFFFFF);
        }

        // Reset All button
        boolean btnHover = mx >= btnX1 && mx < btnX2 && my >= btnY1 && my < btnY2;
        float ha = Paint.approach(0f, btnHover ? 1f : 0f, dt, 0.4f);
        Paint.shadow(g, btnX1, btnY1, btnX2, btnY2, 3, 0, 2, 0x28);
        Paint.round(g, btnX1, btnY1, btnX2, btnY2, Paint.mix(0xFF1A1A1E, 0xFFEDEDF0, ha));
        if (ha > 0.02f) Paint.sheen(g, btnX1, btnY1, btnX2, btnY2, (System.currentTimeMillis() % 1600) / 1600f, Math.round(40 * ha));
        String reset = Text.s("UmVzZXQgQWxs");
        Ui.draw(g, font, reset, (btnX1 + btnX2 - Ui.width(font, reset)) / 2, btnY1 + 7,
                Paint.mix(0xFFF1F1F3, 0xFF08080A, ha), false);

        String hint = held >= 0
                ? Text.s("UmVsZWFzZSB0byBkcm9w")
                : Text.s("SG9sZCBhbmQgZHJhZyB0byBtb3ZlICB8ICBSaWdodC1jbGljazogcmVzZXQgb25lICB8ICBSZXNldCBBbGwgYnV0dG9uIGJlbG93ICB8ICBFc2M6IHNhdmUgJiBjbG9zZQ==");
        int hw = Ui.width(font, hint);
        Paint.round(g, (width - hw) / 2 - 6, height / 2 - 8, (width + hw) / 2 + 6, height / 2 + 8, 0x99000000);
        Ui.draw(g, font, hint, (width - hw) / 2, height / 2 - 4, 0xFFF2F2F3, true);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        Minecraft mc = Minecraft.getInstance();
        layoutButton();
        // Reset All button
        if (event.button() == 0 && event.x() >= btnX1 && event.x() < btnX2 && event.y() >= btnY1 && event.y() < btnY2) {
            Overlay.resetAll();
            return true;
        }
        for (int i = Overlay.COUNT - 1; i >= 0; i--) {
            int x = Overlay.left(mc, i, width, true), y = Overlay.top(mc, i, height, true);
            int[] s = Overlay.size(mc, i, true);
            if (event.x() >= x && event.x() < x + s[0] && event.y() >= y && event.y() < y + s[1]) {
                if (event.button() == 1) {
                    Overlay.reset(i);
                } else {
                    // Hold to drag, release to drop.
                    held = i;
                    offX = (int) event.x() - x;
                    offY = (int) event.y() - y;
                }
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (held >= 0) {
            held = -1;
            snapX = false;
            snapY = false;
            Store.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        Store.save();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
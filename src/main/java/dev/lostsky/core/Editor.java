package dev.lostsky.core;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

// Single HUD editor: click to pick up / drop an element, right-click to reset one,
// Reset All button at the bottom, Esc saves and closes. All HUD edits live here.
public class Editor extends Screen {
    private int held = -1, offX, offY;
    private int btnX1, btnY1, btnX2, btnY2;

    public Editor() {
        super(Component.literal(Text.s("SFVE")));
    }

    private static void outline(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int c) {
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

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        layoutButton();
        g.fill(0, 0, width, height, 0x80000000);
        if (held >= 0) Overlay.place(mc, held, mx - offX, my - offY, width, height);

        for (int i = 0; i < Overlay.COUNT; i++) {
            int x = Overlay.left(mc, i, width, true), y = Overlay.top(mc, i, height, true);
            int[] s = Overlay.size(mc, i, true);
            Overlay.drawElem(g, mc, i, x, y, true);
            boolean hover = held < 0 && mx >= x && mx < x + s[0] && my >= y && my < y + s[1];
            int c = held == i ? 0xFFFFFFFF : hover ? 0xFFFFFFFF : 0x70FFFFFF;
            outline(g, x - 1, y - 1, x + s[0] + 1, y + s[1] + 1, c);
            Ui.draw(g, font, Overlay.NAMES[i], x, Math.max(0, y - 10), c, true);
        }

        // Reset All button
        boolean btnHover = mx >= btnX1 && mx < btnX2 && my >= btnY1 && my < btnY2;
        int bg = btnHover ? 0xFFEDEDF0 : 0xFF1A1A1E;
        int fg = btnHover ? 0xFF08080A : 0xFFF1F1F3;
        g.fill(btnX1 - 1, btnY1 - 1, btnX2 + 1, btnY2 + 1, 0x40FFFFFF);
        g.fill(btnX1, btnY1, btnX2, btnY2, bg);
        String reset = Text.s("UmVzZXQgQWxs");
        Ui.draw(g, font, reset, (btnX1 + btnX2 - Ui.width(font, reset)) / 2, btnY1 + 7, fg, false);

        String hint = held >= 0
                ? Text.s("UmVsZWFzZSB0byBkcm9w")
                : Text.s("SG9sZCBhbmQgZHJhZyB0byBtb3ZlICB8ICBSaWdodC1jbGljazogcmVzZXQgb25lICB8ICBSZXNldCBBbGwgYnV0dG9uIGJlbG93ICB8ICBFc2M6IHNhdmUgJiBjbG9zZQ==");
        Ui.draw(g, font, hint, (width - Ui.width(font, hint)) / 2, height / 2 - 4, 0xFFF2F2F3, true);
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

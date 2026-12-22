package dev.lostsky.core;

import net.minecraft.client.gui.GuiGraphicsExtractor;

// AMOLED look: true-black surfaces, hairline silver edges, one silver accent.
final class Paint {
    static final int ACCENT = 0xFFEDEDF0;      // silver, the only accent
    static final int EDGE = 0x1CFFFFFF;        // hairline
    static final int EDGE_BRIGHT = 0x38FFFFFF;

    static int accent(int offset) {
        return ACCENT;
    }

    static int mix(int a, int b, float t) {
        int out = 0;
        for (int s = 0; s < 32; s += 8) {
            int x = (a >>> s) & 255, y = (b >>> s) & 255;
            out |= (int) (x + (y - x) * t) << s;
        }
        return out;
    }

    static int alpha(int c, int a) {
        return (c & 0xFFFFFF) | (a << 24);
    }

    static int lighten(int c, float t) {
        return (c & 0xFF000000) | (mix(c | 0xFF000000, 0xFFFFFFFF, t) & 0xFFFFFF);
    }

    static int darken(int c, float t) {
        return (c & 0xFF000000) | (mix(c | 0xFF000000, 0xFF000000, t) & 0xFFFFFF);
    }

    // rectangle with softened corners
    static void round(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int c) {
        g.fill(x1 + 2, y1, x2 - 2, y1 + 1, c);
        g.fill(x1 + 1, y1 + 1, x2 - 1, y1 + 2, c);
        g.fill(x1, y1 + 2, x2, y2 - 2, c);
        g.fill(x1 + 1, y2 - 2, x2 - 1, y2 - 1, c);
        g.fill(x1 + 2, y2 - 1, x2 - 2, y2, c);
    }

    // softened rectangle with a vertical gradient
    static void roundGrad(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int top, int bottom) {
        float h = y2 - y1;
        if (h < 6) {
            round(g, x1, y1, x2, y2, top);
            return;
        }
        g.fill(x1 + 2, y1, x2 - 2, y1 + 1, top);
        g.fill(x1 + 1, y1 + 1, x2 - 1, y1 + 2, mix(top, bottom, 1 / h));
        g.fillGradient(x1, y1 + 2, x2, y2 - 2, mix(top, bottom, 2 / h), mix(top, bottom, (h - 2) / h));
        g.fill(x1 + 1, y2 - 2, x2 - 1, y2 - 1, mix(top, bottom, (h - 2) / h));
        g.fill(x1 + 2, y2 - 1, x2 - 2, y2, bottom);
    }

    // soft drop shadow made of stacked translucent layers
    static void shadow(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int spread, int dx, int dy, int a) {
        for (int i = spread; i >= 1; i--) {
            round(g, x1 - i + dx, y1 - i + dy, x2 + i + dx, y2 + i + dy, a << 24);
        }
    }

    // raised surface: border, gradient body, lit top edge
    static void raised(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int top, int bottom, int border) {
        round(g, x1, y1, x2, y2, border);
        roundGrad(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, top, bottom);
        g.fill(x1 + 3, y1 + 1, x2 - 3, y1 + 2, 0x2CFFFFFF);
        g.fill(x1 + 1, y2 - 2, x2 - 1, y2 - 1, 0x38000000);
    }

    // sunken surface (toggle tracks, value pills): dark top, lit bottom rim
    static void inset(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int fill) {
        round(g, x1, y1 + 1, x2, y2 + 1, 0x1CFFFFFF);
        round(g, x1, y1, x2, y2, 0xFF1B1B1F);
        roundGrad(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, darken(fill, 0.72f), darken(fill, 0.30f));
        g.fill(x1 + 2, y1 + 1, x2 - 2, y1 + 2, 0x33000000);
    }

    // glossy highlight over the upper half of a surface
    static void gloss(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2) {
        g.fillGradient(x1 + 2, y1 + 2, x2 - 2, (y1 + y2) / 2, 0x30FFFFFF, 0x04FFFFFF);
    }

    // HUD panel: black glass with a silver hairline
    static void panel(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2) {
        shadow(g, x1, y1, x2, y2, 4, 0, 2, 0x1A);
        round(g, x1, y1, x2, y2, EDGE_BRIGHT);
        roundGrad(g, x1 + 1, y1 + 1, x2 - 1, y2 - 1, 0xF70D0D0F, 0xFA030304);
        g.fill(x1 + 3, y1 + 1, x2 - 3, y1 + 2, 0x22FFFFFF);
        g.fill(x1 + 1, y2 - 2, x2 - 1, y2 - 1, 0x42000000);
    }

    // 1px silver divider
    static void hair(GuiGraphicsExtractor g, int x1, int x2, int y, int c) {
        g.fill(x1, y, x2, y + 1, c);
    }

    static void waveLine(GuiGraphicsExtractor g, int x1, int x2, int y) {
        g.fill(x1, y, x2, y + 1, 0x40FFFFFF);            // hairline
        g.fill(x1, y + 1, x2, y + 2, 0x14FFFFFF);        // soft light under it
        g.fillGradient(x1, y + 2, x2, y + 4, 0x0AFFFFFF, 0x00FFFFFF);
    }
}

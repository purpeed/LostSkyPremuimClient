package dev.lostsky.core;

import net.minecraft.client.gui.GuiGraphicsExtractor;

// AMOLED look: true-black surfaces, hairline silver edges, one silver accent.
// Also the animation maths the whole client runs on: every motion is a frame-rate independent
// approach towards a target, so nothing snaps or speeds up with the frame rate.
final class Paint {
    static final int ACCENT = 0xFFEDEDF0;      // silver, the only accent
    static final int EDGE = 0x1CFFFFFF;        // hairline
    static final int EDGE_BRIGHT = 0x38FFFFFF;

    // ---- animation maths --------------------------------------------------------------------

    static float clamp01(float t) {
        return t < 0f ? 0f : t > 1f ? 1f : t;
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * clamp01(t);
    }

    static float easeOut(float t) {
        float x = 1f - clamp01(t);
        return 1f - x * x * x;
    }

    static float easeInOut(float t) {
        float x = clamp01(t);
        return x < 0.5f ? 4f * x * x * x : 1f - (float) Math.pow(-2f * x + 2f, 3) / 2f;
    }

    static float easeOutBack(float t) {
        float x = clamp01(t) - 1f;
        return 1f + 2.70158f * x * x * x + 1.70158f * x * x;
    }

    // exponential approach: dt in frames, speed 0..1 is the fraction left after one frame
    static float approach(float cur, float target, float dt, float speed) {
        if (Math.abs(target - cur) < 0.0005f) return target;
        float k = 1f - (float) Math.pow(1f - clamp01(speed), dt);
        return cur + (target - cur) * k;
    }

    static float pulse(long periodMs) {
        return 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() % periodMs / (double) periodMs * Math.PI * 2.0);
    }

    static int accent(int offset) {
        return ACCENT;
    }

    // ---- colour -----------------------------------------------------------------------------

    static int mix(int a, int b, float t) {
        int out = 0;
        for (int s = 0; s < 32; s += 8) {
            int x = (a >>> s) & 255, y = (b >>> s) & 255;
            out |= (int) (x + (y - x) * t) << s;
        }
        return out;
    }

    static int alpha(int c, int a) {
        return (c & 0xFFFFFF) | ((a < 0 ? 0 : a > 255 ? 255 : a) << 24);
    }

    static int lighten(int c, float t) {
        return (c & 0xFF000000) | (mix(c | 0xFF000000, 0xFFFFFFFF, t) & 0xFFFFFF);
    }

    static int darken(int c, float t) {
        return (c & 0xFF000000) | (mix(c | 0xFF000000, 0xFF000000, t) & 0xFFFFFF);
    }

    // ---- shapes -----------------------------------------------------------------------------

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

    // 1px rounded outline
    static void ring(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int c) {
        g.fill(x1 + 2, y1, x2 - 2, y1 + 1, c);
        g.fill(x1 + 2, y2 - 1, x2 - 2, y2, c);
        g.fill(x1, y1 + 2, x1 + 1, y2 - 2, c);
        g.fill(x2 - 1, y1 + 2, x2, y2 - 2, c);
        g.fill(x1 + 1, y1 + 1, x1 + 2, y1 + 2, c);
        g.fill(x2 - 2, y1 + 1, x2 - 1, y1 + 2, c);
        g.fill(x1 + 1, y2 - 2, x1 + 2, y2 - 1, c);
        g.fill(x2 - 2, y2 - 2, x2 - 1, y2 - 1, c);
    }

    // soft drop shadow made of stacked translucent layers
    static void shadow(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int spread, int dx, int dy, int a) {
        for (int i = spread; i >= 1; i--) {
            round(g, x1 - i + dx, y1 - i + dy, x2 + i + dx, y2 + i + dy, a << 24);
        }
    }

    // outward glow: widening rings of falling alpha
    static void glow(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int c, int spread, int a) {
        for (int i = spread; i >= 1; i--) {
            int col = alpha(c, (int) (a * (1f - i / (float) (spread + 1))));
            ring(g, x1 - i, y1 - i, x2 + i, y2 + i, col);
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

    // ---- decoration -------------------------------------------------------------------------

    // animated accent underline that grows from the centre, t 0..1
    static void sweepLine(GuiGraphicsExtractor g, int x1, int x2, int y, float t, int c) {
        int mid = (x1 + x2) / 2;
        int half = Math.max(1, Math.round((x2 - x1) * 0.5f * clamp01(t)));
        g.fill(mid - half, y, mid + half, y + 1, c);
        int core = Math.max(1, half / 3);
        g.fill(mid - core, y, mid + core, y + 1, 0xFFFFFFFF);
    }

    // diagonal light band sweeping left to right, t 0..1
    static void sheen(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, float t, int a) {
        int w = x2 - x1;
        if (w <= 0) return;
        int cx = x1 + (int) (clamp01(t) * (w + 48)) - 24;
        int band = 20;
        for (int i = 0; i < band; i++) {
            float k = 1f - i / (float) band;
            int col = alpha(0xFFFFFFFF, (int) (a * k * k));
            int x = cx - i;
            if (x >= x1 && x < x2) g.fill(x, y1, x + 1, y2, col);
            x = cx + i;
            if (x >= x1 && x < x2) g.fill(x, y1, x + 1, y2, col);
        }
    }

    // four corner brackets
    static void brackets(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int len, int c) {
        g.fill(x1, y1, x1 + len, y1 + 1, c);
        g.fill(x1, y1, x1 + 1, y1 + len, c);
        g.fill(x2 - len, y1, x2, y1 + 1, c);
        g.fill(x2 - 1, y1, x2, y1 + len, c);
        g.fill(x1, y2 - 1, x1 + len, y2, c);
        g.fill(x1, y2 - len, x1 + 1, y2, c);
        g.fill(x2 - len, y2 - 1, x2, y2, c);
        g.fill(x2 - 1, y2 - len, x2, y2, c);
    }

    // right-pointing chevron, h is the half height
    static void chevron(GuiGraphicsExtractor g, int x, int y, int h, int c) {
        for (int i = 0; i < h; i++) {
            g.fill(x + i, y - i - 1, x + i + 1, y - i, c);
            g.fill(x + i, y + i, x + i + 1, y + i + 1, c);
        }
    }

    // 1px expanding ring, t 0..1
    static void ripple(GuiGraphicsExtractor g, int cx, int cy, float t, int maxR, int a) {
        float e = easeOut(t);
        int r = Math.round(maxR * e);
        if (r < 1) return;
        int col = alpha(0xFFFFFFFF, (int) (a * (1f - e)));
        arc(g, cx, cy, r, 0f, (float) (Math.PI * 2), col);
    }

    static void arc(GuiGraphicsExtractor g, int cx, int cy, int r, float from, float to, int c) {
        int steps = Math.max(10, (int) ((to - from) * r));
        for (int i = 0; i <= steps; i++) {
            double a = from + (to - from) * (i / (double) steps);
            int x = cx + (int) Math.round(Math.cos(a) * r);
            int y = cy + (int) Math.round(Math.sin(a) * r);
            g.fill(x, y, x + 1, y + 1, c);
        }
    }

    // progress ring, frac 0..1 clockwise from the top
    static void progressArc(GuiGraphicsExtractor g, int cx, int cy, int r, float frac, int c) {
        float from = (float) -Math.PI / 2f;
        arc(g, cx, cy, r, from, from + (float) (Math.PI * 2) * clamp01(frac), c);
    }

    // dot field
    static void dots(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int step, int c) {
        for (int y = y1; y < y2; y += step) {
            for (int x = x1 + ((y / step) % 2 == 0 ? 0 : step / 2); x < x2; x += step) {
                g.fill(x, y, x + 1, y + 1, c);
            }
        }
    }

    static void scanlines(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int c) {
        for (int y = y1; y < y2; y += 2) g.fill(x1, y, x2, y + 1, c);
    }

    // darkened top and bottom bands
    static void vignette(GuiGraphicsExtractor g, int w, int h, int a) {
        g.fillGradient(0, 0, w, h / 3, alpha(0xFF000000, a), 0x00000000);
        g.fillGradient(0, h - h / 3, w, h, 0x00000000, alpha(0xFF000000, a));
    }

    // 3x3 status dot
    static void dot(GuiGraphicsExtractor g, int cx, int cy, int c) {
        g.fill(cx - 1, cy, cx + 2, cy + 1, c);
        g.fill(cx, cy - 1, cx + 1, cy + 2, c);
    }
}
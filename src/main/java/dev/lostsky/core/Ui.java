package dev.lostsky.core;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

final class Ui {
    // No custom font id here: the jar ships the Better Fonts textures as the vanilla default font
    // (assets/minecraft/textures/font), so the menu and the game share one font as a mod, and an
    // injected game simply keeps its own default font instead of showing missing-glyph boxes.
    static Component text(String s) {
        return Component.literal(s);
    }

    static int width(Font font, String s) {
        return font.width(text(s));
    }

    static void draw(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color, boolean shadow) {
        g.text(font, text(s), x, y, color, shadow);
    }

    // faded text, a 0..1
    static void draw(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color, boolean shadow, float a) {
        if (a <= 0.01f) return;
        int c = Paint.alpha(color, Math.round(((color >>> 24) & 0xFF) * Paint.clamp01(a)));
        g.text(font, text(s), x, y, c, shadow);
    }

    // text with a soft halo, for headings on top of panels
    static void glow(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color, float a) {
        int halo = Paint.alpha(color, Math.round(38 * Paint.clamp01(a)));
        g.text(font, text(s), x - 1, y, halo, false);
        g.text(font, text(s), x + 1, y, halo, false);
        g.text(font, text(s), x, y - 1, halo, false);
        g.text(font, text(s), x, y + 1, halo, false);
        draw(g, font, s, x, y, color, false, a);
    }

    // letter spaced text, gap in px between glyphs
    static int trackedWidth(Font font, String s, int gap) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            w += font.width(Character.toString(s.charAt(i)));
            if (i > 0) w += gap;
        }
        return w;
    }

    static void tracked(GuiGraphicsExtractor g, Font font, String s, int x, int y, int gap, int color, boolean shadow, float a) {
        if (a <= 0.01f) return;
        for (int i = 0; i < s.length(); i++) {
            String ch = Character.toString(s.charAt(i));
            draw(g, font, ch, x, y, color, shadow, a);
            x += font.width(ch) + gap;
        }
    }

    // tracked text scaled about its own centre, for the wordmark
    static void trackedScaled(GuiGraphicsExtractor g, Font font, String s, int cx, int y, float scale, int gap, int color, boolean shadow, float a) {
        if (a <= 0.01f) return;
        int total = trackedWidth(font, s, gap);
        float x = cx / scale - total / (2f * scale);
        int yy = Math.round(y / scale);
        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
        for (int i = 0; i < s.length(); i++) {
            String ch = Character.toString(s.charAt(i));
            draw(g, font, ch, Math.round(x), yy, color, shadow, a);
            x += font.width(ch) + gap;
        }
        g.pose().popMatrix();
    }

    // trim with an ellipsis so it fits maxW
    static String fit(Font font, String s, int maxW) {
        if (width(font, s) <= maxW) return s;
        while (s.length() > 1 && width(font, s + "..") > maxW) s = s.substring(0, s.length() - 1);
        return s + "..";
    }

    // scrolling text for a label that does not fit, t in ms
    static String marquee(Font font, String s, int maxW, long t) {
        if (width(font, s) <= maxW) return s;
        String gap = "   ";
        String loop = s + gap;
        int total = width(font, loop);
        int off = (int) ((t / 22) % total);
        String shifted = loop.substring(off % loop.length()) + loop;
        while (width(font, shifted) > maxW + 40) shifted = shifted.substring(0, shifted.length() - 1);
        return fit(font, shifted, maxW);
    }

    // small filled pill with text inside, returns its width
    static int badge(GuiGraphicsExtractor g, Font font, String s, int x, int y, int bg, int fg, float a) {
        int w = width(font, s) + 8;
        Paint.round(g, x, y, x + w, y + 10, Paint.alpha(bg, Math.round(200 * a)));
        draw(g, font, s, x + 4, y + 1, fg, false, a);
        return w;
    }

    // keycap: raised key with the code's name
    static void keycap(GuiGraphicsExtractor g, Font font, String label, int x1, int y1, int x2, int y2, float press, float a) {
        int lift = Math.round(1f - press);
        Paint.round(g, x1, y1 + 1, x2, y2 + 1, Paint.alpha(0xFF000000, Math.round(180 * a)));
        Paint.raised(g, x1, y1 + lift, x2, y2 + lift, 0xFF1D1D22, 0xFF0A0A0D, Paint.alpha(0xFFFFFFFF, Math.round(60 * a)));
        if (press > 0.02f) g.fill(x1 + 1, y1 + lift, x2 - 1, y2 + lift, Paint.alpha(0xFFFFFFFF, Math.round(30 * press * a)));
        int tw = width(font, label);
        draw(g, font, label, x1 + (x2 - x1 - tw) / 2, y1 + lift + 2, 0xFFECECEF, true, a);
    }
}
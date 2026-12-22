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
}

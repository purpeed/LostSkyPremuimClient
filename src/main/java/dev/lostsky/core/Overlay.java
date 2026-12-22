package dev.lostsky.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

final class Overlay {
    static final String[] NAMES = {Text.s("V2F0ZXJtYXJr"), Text.s("Q29vcmRpbmF0ZXM="), Text.s("S2V5c3Ryb2tlczs="), Text.s("TW9kdWxlIExpc3Q="), Text.s("VGFyZ2V0IEluZm8="), Text.s("TmVhcmJ5IFBsYXllcnM=")};
    static final int COUNT = NAMES.length;
    private static final int TARGET_W = 132, TARGET_H = 52, LIST_W = 150, LIST_ROW = 14, LIST_MAX = 5;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final String[] ARMOR_LABEL = {Text.s("SA=="), Text.s("Qw=="), Text.s("TA=="), Text.s("Qg==")};

    // per element intro (slide + fade) and per row/value smoothing
    private static final float[] IN = new float[COUNT];
    private static final java.util.Map<String, Float> SMOOTH = new java.util.HashMap<>();
    private static long lastFrame = System.currentTimeMillis();
    private static float dt = 1f;

    static void wipeRuntime() {
        for (int i = 0; i < NAMES.length; i++) NAMES[i] = "";
        for (int i = 0; i < ARMOR_LABEL.length; i++) ARMOR_LABEL[i] = "";
        SMOOTH.clear();
    }
    private static final int[] DEF_X = {4, 4, 4, 100000, 4, 4};
    private static final int[] DEF_Y = {4, 24, 43, 4, 125, 170};

    private static void frame() {
        long now = System.currentTimeMillis();
        dt = Math.min(4f, Math.max(0.4f, (now - lastFrame) / 16.666f));
        lastFrame = now;
    }

    private static float smooth(String key, float target, float speed) {
        float cur = SMOOTH.getOrDefault(key, target);
        cur = Paint.approach(cur, target, dt, speed);
        SMOOTH.put(key, cur);
        return cur;
    }

    // ---- positions (saved in the config through the public fields in Core) ----

    private static int posX(int i) {
        return switch (i) {
            case 0 -> Core.hudWatermarkX;
            case 1 -> Core.hudCoordsX;
            case 2 -> Core.hudKeysX;
            case 3 -> Core.hudModulesX;
            case 4 -> Core.hudTargetX;
            default -> Core.hudPlayersX;
        };
    }

    private static int posY(int i) {
        return switch (i) {
            case 0 -> Core.hudWatermarkY;
            case 1 -> Core.hudCoordsY;
            case 2 -> Core.hudKeysY;
            case 3 -> Core.hudModulesY;
            case 4 -> Core.hudTargetY;
            default -> Core.hudPlayersY;
        };
    }

    private static void setPos(int i, int x, int y) {
        switch (i) {
            case 0 -> { Core.hudWatermarkX = x; Core.hudWatermarkY = y; }
            case 1 -> { Core.hudCoordsX = x; Core.hudCoordsY = y; }
            case 2 -> { Core.hudKeysX = x; Core.hudKeysY = y; }
            case 3 -> { Core.hudModulesX = x; Core.hudModulesY = y; }
            case 4 -> { Core.hudTargetX = x; Core.hudTargetY = y; }
            default -> { Core.hudPlayersX = x; Core.hudPlayersY = y; }
        }
    }

    static void reset(int i) {
        setPos(i, DEF_X[i], DEF_Y[i]);
    }

    static void resetAll() {
        for (int i = 0; i < COUNT; i++) reset(i);
    }

    // the module list is right aligned, so its stored x is the right edge
    static int left(Minecraft mc, int i, int gw, boolean editor) {
        int[] s = size(mc, i, editor);
        int x = i == 3 ? Math.min(posX(i), gw - 2) - s[0] : posX(i);
        return Math.max(0, Math.min(x, gw - s[0]));
    }

    static int top(Minecraft mc, int i, int gh, boolean editor) {
        int[] s = size(mc, i, editor);
        return Math.max(0, Math.min(posY(i), gh - s[1]));
    }

    static void place(Minecraft mc, int i, int left, int top, int gw, int gh) {
        int[] s = size(mc, i, true);
        left = Math.max(0, Math.min(left, gw - s[0]));
        top = Math.max(0, Math.min(top, gh - s[1]));
        setPos(i, i == 3 ? left + s[0] : left, top);
    }

    // ---- elements ----

    private static boolean visible(int i) {
        return switch (i) {
            case 0 -> Core.showSign || Core.showFps;
            case 1 -> Core.showCoords;
            case 2 -> Core.showKeys;
            case 3 -> Core.showModules;
            case 4 -> Core.showTarget;
            default -> Core.showPlayers;
        };
    }

    static void draw(GuiGraphicsExtractor g) {
        if (Core.destructed) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() instanceof Editor) return;
        frame();
        for (int i = 0; i < COUNT; i++) {
            boolean want = visible(i);
            // ghost keeps every other element off screen; the enabled module list stays visible
            if (Core.ghost && i != 3) want = false;
            IN[i] = Paint.approach(IN[i], want ? 1f : 0f, dt, 0.28f);
            if (IN[i] < 0.02f) continue;
            int s = size(mc, i, false)[0];
            float e = Paint.easeOut(IN[i]);
            // slide in from the nearest horizontal edge
            int shift = Math.round((1f - e) * (left(mc, i, g.guiWidth(), false) < g.guiWidth() / 2 ? -14 : 14));
            drawElem(g, mc, i, left(mc, i, g.guiWidth(), false) + shift, top(mc, i, g.guiHeight(), false), false, e);
        }
    }

    // width and height of an element; the editor uses sample content so every element can be grabbed
    static int[] size(Minecraft mc, int i, boolean editor) {
        switch (i) {
            case 0: {
                String t = watermark(mc, editor);
                return new int[]{Ui.width(mc.font, t) + 12, 16};
            }
            case 1:
                return new int[]{16 + Ui.width(mc.font, coords(mc)), 15};
            case 2:
                return new int[]{58, 78};
            case 3: {
                int w = 40;
                for (String s : modules(mc, editor)) w = Math.max(w, Ui.width(mc.font, s) + 8);
                return new int[]{w, Math.max(1, modules(mc, editor).size()) * 12};
            }
            case 4:
                return new int[]{TARGET_W, TARGET_H};
            default:
                return new int[]{LIST_W, Math.max(1, rows(mc, editor).size()) * LIST_ROW + 6};
        }
    }

    static void drawElem(GuiGraphicsExtractor g, Minecraft mc, int i, int x, int y, boolean editor) {
        drawElem(g, mc, i, x, y, editor, 1f);
    }

    static void drawElem(GuiGraphicsExtractor g, Minecraft mc, int i, int x, int y, boolean editor, float a) {
        switch (i) {
            case 0 -> watermark(g, mc, x, y, editor, a);
            case 1 -> {
                String pos = coords(mc);
                Paint.panel(g, x, y, x + 16 + Ui.width(mc.font, pos), y + 15);
                Paint.sweepLine(g, x + 4, x + 12 + Ui.width(mc.font, pos), y, 1f, 0x60FFFFFF);
                Ui.draw(g, mc.font, pos, x + 6, y + 4, 0xFFF2F2F3, true, a);
            }
            case 2 -> keys(g, mc, x, y, a);
            case 3 -> modules(g, mc, x + size(mc, 3, editor)[0], y, editor, a);
            case 4 -> {
                Player t = editor ? mc.player : findTarget(mc);
                if (t != null) target(g, mc, x, y, t, a);
            }
            default -> players(g, mc, x, y, editor, a);
        }
    }

    private static String watermark(Minecraft mc, boolean editor) {
        boolean sign = Core.showSign || (editor && !Core.showFps);
        String title = sign ? Text.s("TE9TVFNLWQ==") : Text.s("");
        String info = Core.showFps ? (sign ? Text.s("ICA=") : Text.s("")) + mc.getFps() + Text.s("IGZwcw==") : Text.s("");
        return title + info;
    }

    private static void watermark(GuiGraphicsExtractor g, Minecraft mc, int x, int y, boolean editor, float a) {
        boolean sign = Core.showSign || (editor && !Core.showFps);
        String title = sign ? Text.s("TE9TVFNLWQ==") : Text.s("");
        String info = Core.showFps ? (sign ? Text.s("ICA=") : Text.s("")) + mc.getFps() + Text.s("IGZwcw==") : Text.s("");
        int w = Ui.width(mc.font, title + info) + 12;
        Paint.panel(g, x, y, x + w, y + 16);
        Paint.sheen(g, x, y, x + w, y + 16, (System.currentTimeMillis() % 4200) / 4200f, 26);
        Paint.waveLine(g, x + 2, x + w - 2, y);
        Ui.glow(g, mc.font, title, x + 6, y + 5, Paint.accent(0), a);
        Ui.draw(g, mc.font, info, x + 6 + Ui.width(mc.font, title), y + 5, 0xFF9A9AA2, true, a);
    }

    private static String coords(Minecraft mc) {
        return Text.s("WFlaIA==") + mc.player.getBlockX() + Text.s("IA==") + mc.player.getBlockY() + Text.s("IA==") + mc.player.getBlockZ();
    }

    private static void keys(GuiGraphicsExtractor g, Minecraft mc, int x, int y, float a) {
        var o = mc.options;
        key(g, mc, Text.s("Vw=="), o.keyUp, x + 20, y, 18, a);
        key(g, mc, Text.s("QQ=="), o.keyLeft, x, y + 20, 18, a);
        key(g, mc, Text.s("Uw=="), o.keyDown, x + 20, y + 20, 18, a);
        key(g, mc, Text.s("RA=="), o.keyRight, x + 40, y + 20, 18, a);
        key(g, mc, Text.s("TE1C"), o.keyAttack, x, y + 40, 28, a);
        key(g, mc, Text.s("Uk1C"), o.keyUse, x + 30, y + 40, 28, a);
        key(g, mc, Text.s("U1BBQ0U="), o.keyJump, x, y + 60, 58, a);
    }

    private static void key(GuiGraphicsExtractor g, Minecraft mc, String label, KeyMapping k, int x, int y, int w, float a) {
        boolean down = k.isDown() || (k == mc.options.keyAttack
                && System.currentTimeMillis() - Core.lungeClickAt < 150);
        float press = smooth("k:" + label, down ? 1f : 0f, 0.55f);
        if (press > 0.02f) Paint.glow(g, x, y + 1, x + w, y + 17, 0xFFFFFFFF, 2, Math.round(50 * press * a));
        Ui.keycap(g, mc.font, label, x, y, x + w, y + 16, press, a);
    }

    // enabled features, longest first, right aligned to `right`
    private static List<String> modules(Minecraft mc, boolean editor) {
        List<String> on = new ArrayList<>();
        if (Core.enabled) on.add(Text.s("U2hpZWxkIEJyZWFr"));
        if (Core.slamOn) on.add(Text.s("U3R1biBTbGFt"));
        if (Core.tbOn) on.add(Text.s("VHJpZ2dlciBCb3Q="));
        if (Core.autoMace) on.add(Text.s("QXV0byBNYWNl"));
        if (Core.breachOn) on.add(Text.s("QnJlYWNoIFN3YXA="));
        if (Core.lungeEnabled) on.add(Text.s("THVuZ2U="));
        if (Core.orbOn) on.add(Text.s("Q2xpY2sgQ3J5c3RhbA=="));
        if (Core.hbOn) on.add(Text.s("SGl0Ym94"));
        if (Core.rgOn) on.add(Text.s("UmVhY2g="));
        if (Core.pearlOn) on.add(Text.s("UGVhcmwgQ2F0Y2g="));
        if (on.isEmpty() && editor) on.add(Text.s("TW9kdWxlIExpc3Q="));
        on.sort(Comparator.comparingInt((String s) -> Ui.width(mc.font, s)).reversed());
        return on;
    }

    private static void modules(GuiGraphicsExtractor g, Minecraft mc, int right, int y, boolean editor, float a) {
        List<String> on = modules(mc, editor);
        for (int i = 0; i < on.size(); i++) {
            String name = on.get(i);
            // each row slides in from the right, staggered by its index
            float row = Paint.approach(SMOOTH.getOrDefault("row:" + name, 0f), 1f, dt, 0.30f);
            SMOOTH.put("row:" + name, row);
            float e = Paint.easeOutBack(row);
            int slide = Math.round((1f - e) * 22);
            int x = right - Ui.width(mc.font, name) - 8 + slide;
            int c = Paint.accent(i * 3);
            int rowA = Math.round(255 * a * Paint.clamp01(row));
            g.fillGradient(x, y, right + slide, y + 12, 0xE0121215, 0xE0050506);
            g.fill(x, y, right + slide, y + 1, 0x30FFFFFF);
            g.fill(x, y + 11, right + slide, y + 12, 0x80000000);
            g.fill(right - 5 + slide, y, right - 2 + slide, y + 12, Paint.alpha(c, 40));
            g.fillGradient(right - 2 + slide, y, right + slide, y + 12, Paint.lighten(c, 0.3f), Paint.darken(c, 0.3f));
            Ui.draw(g, mc.font, name, x + 3, y + 2, Paint.alpha(c, rowA), true);
            y += 12;
        }
    }

    // ---- player info: health and armor ----

    // the player under the crosshair, otherwise the closest one within 20 blocks
    private static Player findTarget(Minecraft mc) {
        if (mc.hitResult instanceof EntityHitResult e && e.getEntity() instanceof Player p && p != mc.player && p.isAlive()) {
            return p;
        }
        List<Player> near = nearby(mc, 1, 20);
        return near.isEmpty() ? null : near.get(0);
    }

    private static List<Player> nearby(Minecraft mc, int max, double range) {
        List<Player> list = new ArrayList<>();
        if (mc.level == null || mc.player == null) return list;
        for (Player p : mc.level.players()) {
            if (p != mc.player && p.isAlive() && p.distanceTo(mc.player) <= range) list.add(p);
        }
        list.sort(Comparator.comparingDouble(p -> p.distanceToSqr(mc.player)));
        return list.size() > max ? new ArrayList<>(list.subList(0, max)) : list;
    }

    private static List<Player> rows(Minecraft mc, boolean editor) {
        List<Player> r = nearby(mc, LIST_MAX, 64);
        if (r.isEmpty() && editor) r.add(mc.player);
        return r;
    }

    private static int healthColor(float hp, float max) {
        return Paint.mix(0xFF74747C, 0xFFF7F7F8, Math.max(0, Math.min(1, hp / Math.max(1, max))));
    }

    private static void target(GuiGraphicsExtractor g, Minecraft mc, int x, int y, Player t, float a) {
        Paint.panel(g, x, y, x + TARGET_W, y + TARGET_H);
        Paint.brackets(g, x + 2, y + 2, x + TARGET_W - 2, y + TARGET_H - 2, 5, Paint.alpha(0xFFFFFFFF, Math.round(70 * a)));
        Paint.waveLine(g, x + 2, x + TARGET_W - 2, y);
        float hp = t.getHealth(), max = Math.max(1, t.getMaxHealth()), abs = t.getAbsorptionAmount();
        // the bar and the number both ease towards the real value
        float shown = smooth("hp", Math.min(1, hp / max), 0.22f);
        String hpText = String.format(Text.s("JS4xZg=="), hp) + (abs > 0 ? Text.s("ICs=") + Math.round(abs) : Text.s(""));
        Ui.draw(g, mc.font, t.getName().getString(), x + 6, y + 5, 0xFFFFFFFF, true, a);
        Ui.draw(g, mc.font, hpText, x + TARGET_W - 6 - Ui.width(mc.font, hpText), y + 5, healthColor(hp, max), true, a);

        int bx = x + 6, bw = TARGET_W - 12, by = y + 17;
        Paint.inset(g, bx, by, bx + bw, by + 9, 0xFF0A0A0C);
        int c = healthColor(hp, max);
        int fw = Math.round((bw - 2) * shown);
        if (fw > 0) {
            g.fillGradient(bx + 1, by + 1, bx + 1 + fw, by + 8, Paint.lighten(c, 0.2f), Paint.darken(c, 0.2f));
            g.fill(bx + 1, by + 1, bx + 1 + fw, by + 2, 0x55FFFFFF);
        }
        if (abs > 0) g.fill(bx + 1, by + 1, bx + 1 + Math.round((bw - 2) * Math.min(1, abs / max)), by + 3, 0x99FFFFFF);

        Ui.draw(g, mc.font, Text.s("QVJNIA==") + t.getArmorValue(), bx, y + 31, 0xFFB0B0B8, true, a);
        for (int i = 0; i < ARMOR.length; i++) {
            ItemStack s = t.getItemBySlot(ARMOR[i]);
            int sx = bx + 46 + i * 18;
            float dur = s.isEmpty() || s.getMaxDamage() <= 0 ? (s.isEmpty() ? 0 : 1)
                    : 1 - (float) s.getDamageValue() / s.getMaxDamage();
            float durShown = smooth("dur:" + i, dur, 0.22f);
            Ui.draw(g, mc.font, ARMOR_LABEL[i], sx + (14 - Ui.width(mc.font, ARMOR_LABEL[i])) / 2, y + 30,
                    s.isEmpty() ? 0xFF55555F : 0xFFFFFFFF, true, a);
            Paint.inset(g, sx, y + 41, sx + 14, y + 46, 0xFF0A0A0C);
            int dw = Math.round(12 * durShown);
            if (dw > 0) g.fill(sx + 1, y + 42, sx + 1 + dw, y + 45, healthColor(dur, 1));
        }
    }

    private static void players(GuiGraphicsExtractor g, Minecraft mc, int x, int y, boolean editor, float a) {
        List<Player> rows = rows(mc, editor);
        if (rows.isEmpty()) return;
        Paint.panel(g, x, y, x + LIST_W, y + rows.size() * LIST_ROW + 6);
        Paint.waveLine(g, x + 2, x + LIST_W - 2, y);
        for (int i = 0; i < rows.size(); i++) {
            Player p = rows.get(i);
            float row = Paint.approach(SMOOTH.getOrDefault("p:" + i, 0f), 1f, dt, 0.28f);
            SMOOTH.put("p:" + i, row);
            int ry = y + 4 + i * LIST_ROW;
            int ra = Math.round(255 * a * Paint.clamp01(row));
            String name = p.getName().getString();
            if (name.length() > 10) name = name.substring(0, 10);
            String stats = Math.round(p.getHealth() + p.getAbsorptionAmount()) + Text.s("aHAgIA==") + p.getArmorValue() + Text.s("YQ==");
            Ui.draw(g, mc.font, name, x + 6, ry + 2, Paint.alpha(0xFFFFFFFF, ra), true);
            Ui.draw(g, mc.font, stats, x + LIST_W - 6 - Ui.width(mc.font, stats), ry + 2,
                    Paint.alpha(healthColor(p.getHealth(), p.getMaxHealth()), ra), true);
            if (i < rows.size() - 1) g.fill(x + 6, ry + 13, x + LIST_W - 6, ry + 14, Paint.alpha(0xFFFFFFFF, Math.round(12 * a)));
        }
    }
}
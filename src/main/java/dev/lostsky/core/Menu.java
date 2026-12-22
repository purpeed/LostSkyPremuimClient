package dev.lostsky.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

// Click GUI: a tab bar on top (Modules / Store / HUD / Save / Cleanup), one panel per category on
// the Modules tab, modules that expand into their settings. The Store tab is a config manager,
// the Cleanup tab holds its options and the self destruct button.
// Left click toggles a module, right click (or the + / - at the right) opens its settings.
// Every motion runs on the shared approach clock so it is identical at any frame rate.
// Layout is cached and only rebuilt when something actually changed, so a frame costs drawing and
// nothing else.
public class Menu extends Screen {
    // palette
    // AMOLED palette: true black, silver hairlines, one silver accent.
    private static final int BG_TOP = 0xF7000000, BG_BOTTOM = 0xFB0A0A0C;
    private static final int PANEL = 0xF8080809, PANEL_RIM = 0x26FFFFFF;
    private static final int SETTINGS_BG = 0xFF050506;
    private static final int ACCENT = 0xFFEDEDF0;         // checkbox / slider fill
    private static final int ACCENT_LIGHT = 0xFFFFFFFF;   // enabled module text
    private static final int TRACK = 0xFF1E1E22;          // slider track
    private static final int TRACK_HOVER = 0xFF2A2A2F;
    private static final int TEXT = 0xFFF1F1F3, TEXT_DIM = 0xFF8A8A92;
    private static final int LINE = 0x1AFFFFFF, LINE_STRONG = 0x30FFFFFF;

    private static final int GAP = 4, HEAD_H = 18, ROW_H = 13, MARGIN = 4;
    private static final int BAR_H = 18;

    // ---- animation ----------------------------------------------------------------------------
    private static final Map<String, Float> ANIM = new HashMap<>();
    private static long animFrameMs = 0L;
    private static float animDt = 1f;

    private static void animFrame() {
        long now = System.currentTimeMillis();
        animDt = animFrameMs > 0 ? Math.min(3f, Math.max(0.5f, (now - animFrameMs) / 16.666f)) : 1f;
        animFrameMs = now;
    }

    // frame rate independent approach towards on/off, eased on read
    private static float anim(String key, boolean on, float speed) {
        float cur = ANIM.getOrDefault(key, on ? 1f : 0f);
        float next = Paint.approach(cur, on ? 1f : 0f, animDt, speed);
        ANIM.put(key, next);
        return next;
    }

    private static int lerpColor(int a, int b, float t) {
        return Paint.mix(a, b, t);
    }

    private static int alpha(int color, float mul) {
        return Paint.alpha(color, Math.round(((color >>> 24) & 0xFF) * mul));
    }

    // ---- model -------------------------------------------------------------------------------

    private interface Setting { String name(); }
    private record Check(String name, Supplier<Boolean> get, Runnable flip) implements Setting {}
    private record Slider(String name, IntSupplier get, IntConsumer set, int min, int max, int step,
                          IntFunction<String> fmt) implements Setting {}
    private record Range(String name, IntSupplier lo, IntSupplier hi, IntConsumer setLo, IntConsumer setHi,
                         int min, int max, int step) implements Setting {}
    private record Bind(String name, IntSupplier get, IntConsumer set) implements Setting {}
    private record Mode(String name, IntSupplier get, IntConsumer set, String... options) implements Setting {}

    private record Module(String name, Supplier<Boolean> on, Runnable toggle, List<Setting> settings) {}
    private record Category(String name, List<Module> modules) {}

    private static Module mod(String name, Supplier<Boolean> on, Runnable toggle, Setting... settings) {
        return new Module(name, on, toggle, List.of(settings));
    }

    private static IntFunction<String> plain() {
        return v -> Text.s("") + v;
    }

    private static IntFunction<String> unit(String u) {
        return v -> v + u;
    }

    private static Check check(String name, Supplier<Boolean> get, Runnable flip) {
        return new Check(name, get, flip);
    }

    private static Check tb(String name, Supplier<Boolean> get, Runnable flip) {
        return check(name, get, flip);
    }

    // Combat: everything that hits. Movement: lunge. Render: the whole HUD.
    // Client keeps the menu key; Cleanup has its own tab now.
    private static final List<Category> CATEGORIES = List.of(
            new Category(Text.s("Q29tYmF0"), List.of(
                    mod(Text.s("VHJpZ2dlciBCb3Q="), () -> Core.tbOn, () -> Core.tbOn = !Core.tbOn,
                            check(Text.s("UGxheWVycw=="), () -> Core.tbPlayers, () -> Core.tbPlayers = !Core.tbPlayers),
                            check(Text.s("TW9icw=="), () -> Core.tbMobs, () -> Core.tbMobs = !Core.tbMobs),
                            check(Text.s("QW5pbWFscw=="), () -> Core.tbAnimals, () -> Core.tbAnimals = !Core.tbAnimals),
                            check(Text.s("Q2xpY2sgQ3J5c3RhbA=="), () -> Core.tbOrb, () -> Core.tbOrb = !Core.tbOrb),
                            new Mode(Text.s("SGl0IG1vZGU="), () -> Core.hitMode, v -> Core.hitMode = v,
                                    Text.s("QWx3YXlz"), Text.s("T25seSBjcml0cw=="), Text.s("UHJpb3JpdGl6ZSBjcml0cw=="), Text.s("Q3JpdHMrc3ByaW50")),
                            new Slider(Text.s("UmVhY2g="), () -> Core.tbRange, v -> Core.tbRange = v, 20, 30, 1,
                                    v -> String.format(Text.s("JS4xZg=="), v / 10.0)),
                            new Slider(Text.s("TWlzcyBjaGFuY2U="), () -> Core.tbMiss, v -> Core.tbMiss = v, 0, 100, 5, v -> v + Text.s("LjAgJQ==")),
                            check(Text.s("V2hlbiBlYXRpbmc="), () -> Core.tbWhenEating, () -> Core.tbWhenEating = !Core.tbWhenEating),
                            check(Text.s("U2ltdWxhdGUgY2xpY2tz"), () -> Core.tbSimulate, () -> Core.tbSimulate = !Core.tbSimulate),
                            check(Text.s("U3dvcmQgb3IgYXhl"), () -> Core.tbAxe, () -> Core.tbAxe = !Core.tbAxe),
                            check(Text.s("U2tpcCBpbW11bmU="), () -> Core.skipImmune, () -> Core.skipImmune = !Core.skipImmune),
                            new Mode(Text.s("Q2xpY2sgbW9kZQ=="), () -> Core.clickMode, v -> Core.clickMode = v,
                                    Text.s("Q29vbGRvd24="), Text.s("Q1BT"), Text.s("RGVsYXk="), Text.s("U2VydmVyIGNvb2xkb3du")),
                            new Range(Text.s("Q29vbGRvd24="), () -> Core.tbCdMin, () -> Core.tbCdMax,
                                    v -> Core.tbCdMin = v, v -> Core.tbCdMax = v, 50, 100, 5),
                            new Slider(Text.s("Q1BT"), () -> Core.tbRate, v -> Core.tbRate = v, 1, 20, 1, plain()),
                            new Slider(Text.s("RGVsYXk="), () -> Core.tbDelay, v -> Core.tbDelay = v, 0, 10, 1, unit(Text.s("dA=="))),
                            check(Text.s("SHVtYW5pemU="), () -> Core.tbHuman, () -> Core.tbHuman = !Core.tbHuman),
                            new Slider(Text.s("UmVhY3Rpb24="), () -> Core.tbReact, v -> Core.tbReact = v, 0, 200, 10, unit(Text.s("bXM="))),
                            new Bind(Text.s("S2V5YmluZA=="), () -> Core.triggerKey, v -> Core.triggerKey = v)),
                    mod(Text.s("QXV0byBNYWNl"), () -> Core.autoMace, () -> Core.autoMace = !Core.autoMace,
                            check(Text.s("UGxheWVycw=="), () -> Core.macePlayers, () -> Core.macePlayers = !Core.macePlayers),
                            check(Text.s("TW9icw=="), () -> Core.maceMobs, () -> Core.maceMobs = !Core.maceMobs),
                            check(Text.s("QW5pbWFscw=="), () -> Core.maceAnimals, () -> Core.maceAnimals = !Core.maceAnimals),
                            check(Text.s("U3BhbQ=="), () -> Core.maceSpam, () -> Core.maceSpam = !Core.maceSpam),
                            new Slider(Text.s("U3BhbSBkZWxheQ=="), () -> Core.maceSpamDelay, v -> Core.maceSpamDelay = v, 0, 1000, 25, unit(Text.s("bXM="))),
                            check(Text.s("U2VydmVyIHRpY2s="), () -> Core.maceServerTick, () -> Core.maceServerTick = !Core.maceServerTick),
                            check(Text.s("U3dpdGNoIGJhY2s="), () -> Core.maceSwitchBack, () -> Core.maceSwitchBack = !Core.maceSwitchBack)),
                    mod(Text.s("QnJlYWNoIFN3YXA="), () -> Core.breachOn, () -> Core.breachOn = !Core.breachOn,
                            check(Text.s("UGxheWVycw=="), () -> Core.breachPlayers, () -> Core.breachPlayers = !Core.breachPlayers),
                            check(Text.s("TW9icw=="), () -> Core.breachMobs, () -> Core.breachMobs = !Core.breachMobs),
                            check(Text.s("QW5pbWFscw=="), () -> Core.breachAnimals, () -> Core.breachAnimals = !Core.breachAnimals),
                            check(Text.s("T25seSBmYWxsaW5n"), () -> Core.breachFallOnly, () -> Core.breachFallOnly = !Core.breachFallOnly),
                            check(Text.s("QW55IG1hY2U="), () -> Core.breachAnyMace, () -> Core.breachAnyMace = !Core.breachAnyMace),
                            check(Text.s("U3dpdGNoIGJhY2s="), () -> Core.breachSwitchBack, () -> Core.breachSwitchBack = !Core.breachSwitchBack),
                            new Slider(Text.s("UmV0dXJuIGRlbGF5"), () -> Core.breachReturnDelay, v -> Core.breachReturnDelay = v, 1, 10, 1, unit(Text.s("dA=="))),
                            new Bind(Text.s("S2V5YmluZA=="), () -> Core.breachKey, v -> Core.breachKey = v)),
                    mod(Text.s("U2hpZWxkIEJyZWFr"), () -> Core.enabled, () -> Core.enabled = !Core.enabled,
                            check(Text.s("QXV0byBzd2Fw"), () -> Core.swapOn, () -> Core.swapOn = !Core.swapOn),
                            new Slider(Text.s("U2hpZWxkIHRpY2tz"), () -> Core.shieldTicks, v -> Core.shieldTicks = v, 0, 20, 1, unit(Text.s("dA=="))),
                            new Slider(Text.s("U3dhcCBkZWxheQ=="), () -> Core.swapDelay, v -> Core.swapDelay = v, 0, 500, 50, unit(Text.s("bXM="))),
                            check(Text.s("QXhlIHNwYW0="), () -> Core.axeSpam, () -> Core.axeSpam = !Core.axeSpam),
                            new Slider(Text.s("U3BhbSBkZWxheQ=="), () -> Core.spamDelay, v -> Core.spamDelay = v, 50, 1000, 50, unit(Text.s("bXM=")))),
                    mod(Text.s("U3R1biBTbGFt"), () -> Core.slamOn, () -> Core.slamOn = !Core.slamOn),
                    mod(Text.s("SGl0Ym94"), () -> Core.hbOn, () -> Core.hbOn = !Core.hbOn,
                            new Slider(Text.s("RXhwYW5k"), () -> Core.hbPad, v -> Core.hbPad = v, 0, 20, 1,
                                    v -> String.format(Text.s("JS4xZg=="), v / 10.0))),
                    mod(Text.s("UmVhY2g="), () -> Core.rgOn, () -> Core.rgOn = !Core.rgOn,
                            new Slider(Text.s("RGlzdGFuY2U="), () -> Core.rgDist, v -> Core.rgDist = v, 30, 60, 1,
                                    v -> String.format(Text.s("JS4xZg=="), v / 10.0))),
                    mod(Text.s("Q2xpY2sgQ3J5c3RhbA=="), () -> Core.orbOn, () -> Core.orbOn = !Core.orbOn,
                            new Slider(Text.s("UGxhY2UgZGVsYXk="), () -> Core.placeDelay, v -> Core.placeDelay = v, 0, 10, 1, unit(Text.s("dA=="))),
                            new Slider(Text.s("QnJlYWsgZGVsYXk="), () -> Core.breakDelay, v -> Core.breakDelay = v, 0, 10, 1, unit(Text.s("dA==")))))),
            new Category(Text.s("TW92ZW1lbnQ="), List.of(
                    mod(Text.s("THVuZ2U="), () -> Core.lungeEnabled, () -> Core.lungeEnabled = !Core.lungeEnabled,
                            new Bind(Text.s("S2V5YmluZA=="), () -> Core.lungeKey, v -> Core.lungeKey = v),
                            check(Text.s("U3BhbSAoaG9sZCBrZXkp"), () -> Core.lungeSpam, () -> Core.lungeSpam = !Core.lungeSpam),
                            new Slider(Text.s("V2FpdCBjb29sZG93bg=="), () -> Core.lungeCd, v -> Core.lungeCd = v, 0, 100, 5, unit(Text.s("JQ==")))),
                    mod(Text.s("UGVhcmwgQ2F0Y2g="), () -> Core.pearlOn, () -> Core.pearlOn = !Core.pearlOn,
                            new Bind(Text.s("S2V5YmluZA=="), () -> Core.pearlKey, v -> Core.pearlKey = v),
                            new Slider(Text.s("TWluIGhlaWdodA=="), () -> Core.pearlMinHeight, v -> Core.pearlMinHeight = v, 0, 100, 5,
                                    v -> v / 10.0 + Text.s("YmxvY2tz"))),
                    mod(Text.s("RnJlZWNhbQ=="), () -> Core.freecamOn, () -> Core.toggleFreecam(Minecraft.getInstance()),
                            new Bind(Text.s("S2V5YmluZA=="), () -> Core.freecamKey, v -> Core.freecamKey = v),
                            check(Text.s("RnJlZXplIHBsYXllcg=="), () -> Core.freecamFreeze, () -> Core.freecamFreeze = !Core.freecamFreeze),
                            new Slider(Text.s("U3BlZWQ="), () -> Core.freecamSpeed, v -> Core.freecamSpeed = v, 1, 50, 1,
                                    v -> String.format(Text.s("JS4xZg=="), v / 10.0))))),
            new Category(Text.s("UmVuZGVy"), List.of(
                    mod(Text.s("V2F0ZXJtYXJr"), () -> Core.showSign, () -> Core.showSign = !Core.showSign),
                    mod(Text.s("RlBT"), () -> Core.showFps, () -> Core.showFps = !Core.showFps),
                    mod(Text.s("Q29vcmRz"), () -> Core.showCoords, () -> Core.showCoords = !Core.showCoords),
                    mod(Text.s("S2V5c3Ryb2tlcw=="), () -> Core.showKeys, () -> Core.showKeys = !Core.showKeys),
                    mod(Text.s("VGFyZ2V0SW5mbw=="), () -> Core.showTarget, () -> Core.showTarget = !Core.showTarget),
                    mod(Text.s("UGxheWVyTGlzdA=="), () -> Core.showPlayers, () -> Core.showPlayers = !Core.showPlayers),
                    mod(Text.s("TW9kdWxlTGlzdA=="), () -> Core.showModules, () -> Core.showModules = !Core.showModules),
                    mod(Text.s("R2hvc3QgSFVE"), () -> Core.ghost, () -> Core.ghost = !Core.ghost))),
            new Category(Text.s("Q2xpZW50"), List.of(
                    mod(Text.s("TWVudQ=="), () -> true, () -> Minecraft.getInstance().gui.setScreen(null),
                            new Bind(Text.s("S2V5YmluZA=="), () -> Core.menuKey, v -> Core.menuKey = v)))));

    // the Cleanup tab: the same settings the module used to show, plus the button
    private static final List<Setting> DESTRUCT_SETTINGS = List.of(
            new Bind(Text.s("S2V5YmluZA=="), () -> Core.destructKey, v -> Core.destructKey = v),
            new Mode(Text.s("TW9kZQ=="), () -> Core.destructMode, v -> Core.destructMode = v,
                    Text.s("RnVsbA=="), Text.s("TGlnaHQ=")),
            check(Text.s("UmVtb3ZlIGxvYWRlciA=") + Core.jarFileName(), () -> Core.sdRemoveJar,
                    () -> Core.sdRemoveJar = !Core.sdRemoveJar),
            check(Text.s("Q2xlYXIgcmVjZW50IC8gcmVjeWNsZQ=="), () -> Core.sdClearExplorer,
                    () -> Core.sdClearExplorer = !Core.sdClearExplorer),
            check(Text.s("U2F2ZSBjb25maWc="), () -> Core.sdSaveConfig,
                    () -> Core.sdSaveConfig = !Core.sdSaveConfig),
            check(Text.s("RnVsbCByZXNldCBjb25maWc="), () -> Core.sdResetConfig,
                    () -> Core.sdResetConfig = !Core.sdResetConfig),
            check(Text.s("RXhpdCBnYW1l"), () -> Core.sdExitGame,
                    () -> Core.sdExitGame = !Core.sdExitGame));

    // click mode decides which of the timing settings are shown
    private static boolean visible(Module m, Setting s) {
        if (!m.name().equals(Text.s("VHJpZ2dlciBCb3Q="))) return true;
        String n = s.name();
        if (n.equals(Text.s("Q29vbGRvd24="))) return Core.clickMode == 0 || Core.clickMode == 3;
        if (n.equals(Text.s("Q1BT"))) return Core.clickMode == 1;
        if (n.equals(Text.s("RGVsYXk="))) return Core.clickMode == 2;
        if (n.equals(Text.s("UmVhY3Rpb24="))) return Core.tbHuman;
        return true;
    }

    // 0 Modules, 1 Store, 2 HUD (editor: move + reset), 3 Save, 4 Cleanup — one HUD button only
    private static final String[] BAR = {Text.s("TW9kdWxlcw=="), Text.s("U3RvcmU="), Text.s("SFVE"), Text.s("U2F2ZQ=="), Text.s("Q2xlYW51cA==")};
    private static final int PAGE_MODULES = 0, PAGE_CONFIG = 1, PAGE_DESTRUCT = 2;
    private static final Set<String> OPEN = new HashSet<>(); // modules whose settings are shown, kept between openings

    static void wipeRuntime() {
        for (int i = 0; i < BAR.length; i++) BAR[i] = "";
        OPEN.clear();
        ANIM.clear();
    }

    private int page = PAGE_MODULES;

    // ---- layout cache --------------------------------------------------------------------------

    private boolean dirty = true;
    private int lastW = -1, lastH = -1;
    private float[] hoverT = new float[0];
    private final float[] barHover = new float[BAR.length];
    private final float[] barOn = new float[BAR.length];
    private Slider pill;
    private String pillText = Text.s("");
    private int pillX, pillY, pillW;
    private float pillA;

    private void markDirty() { dirty = true; }

    // ---- layout --------------------------------------------------------------------------------

    private record Panel(Category cat, int x1, int y1, int x2, int y2, int bodyTop, int bodyBottom) {}
    // one clickable row: a module (set == null) or one of a module's settings
    private record Hit(Module mod, Setting set, int x1, int y1, int x2, int y2) {}
    // a config manager row: 0 load, 1 rename, 2 delete, 3 create, 4 import
    private record CfgHit(String name, int action, int x1, int y1, int x2, int y2) {}

    private final List<Panel> panels = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final List<CfgHit> cfgHits = new ArrayList<>();
    private final Map<String, Integer> scroll = new HashMap<>();
    private final List<float[]> ripples = new ArrayList<>(); // x, y, age
    private Slider dragging;
    private Range dragRange;
    private boolean dragHi;
    private Bind binding;
    private int dragX1, dragX2;
    private long savedAt = -10_000;
    private long destructAt = -10_000; // first click arms it, a second click within 3s fires it
    static boolean justBoundMenuKey;    // keeps a freshly bound menu key from closing the menu
    private final long openedAt = System.currentTimeMillis();

    // config manager panel
    private int cfgX1, cfgY1, cfgX2, cfgY2, cfgRows;
    private int cfgScroll;
    private String status = Text.s("");
    private long statusAt = -10_000;

    // self destruct tab panel
    private int sdX1, sdY1, sdX2, sdY2, sdBtnX1, sdBtnY1, sdBtnX2, sdBtnY2;

    // name prompt (create / rename)
    private String promptTitle, promptText = Text.s("");
    private Consumer<String> promptDone;

    public Menu() {
        super(Component.literal(Text.s("TG9zdFNreQ==")));
    }

    // compact / responsive layout: shrink header, gaps and rows on small or narrow screens
    private boolean compact() {
        return height < 360 || width < 520;
    }

    private int barY() {
        return compact() ? 28 : 58;
    }

    private int panelTop() {
        return barY() + BAR_H + (compact() ? 10 : 14);
    }

    private int rowH() {
        return compact() ? 12 : ROW_H;
    }

    private int headH() {
        return compact() ? 16 : HEAD_H;
    }

    private int bodyBottom() {
        return height - (compact() ? 14 : 20);
    }

    // rebuilt only when the page, the size or a mutation marked it dirty
    private void layout() {
        if (!dirty && width == lastW && height == lastH) return;
        dirty = false;
        lastW = width;
        lastH = height;
        panels.clear();
        hits.clear();
        cfgHits.clear();
        switch (page) {
            case PAGE_CONFIG -> layoutConfig();
            case PAGE_DESTRUCT -> layoutDestruct();
            default -> layoutModules();
        }
        if (hoverT.length < hits.size()) hoverT = new float[hits.size() + 16];
    }

    private void layoutModules() {
        int n = CATEGORIES.size();
        int gap = compact() ? 3 : GAP;
        int colW = Math.max(88, Math.min(compact() ? 130 : 150, (width - 2 * MARGIN - (n - 1) * gap) / n));
        int startX = (width - (n * colW + (n - 1) * gap)) / 2;
        int rh = rowH();
        int hh = headH();
        int bottom = bodyBottom();
        for (int c = 0; c < n; c++) {
            Category cat = CATEGORIES.get(c);
            int x1 = startX + c * (colW + gap), x2 = x1 + colW;
            int bodyTop = panelTop() + hh;
            int off = scroll.getOrDefault(cat.name(), 0);
            int y = bodyTop - off;
            for (Module m : cat.modules()) {
                if (y + rh > bodyTop && y < bottom) hits.add(new Hit(m, null, x1, y, x2, y + rh));
                y += rh;
                if (OPEN.contains(m.name())) {
                    for (Setting s : m.settings()) {
                        if (!visible(m, s)) continue;
                        if (y + rh > bodyTop && y < bottom) hits.add(new Hit(m, s, x1, y, x2, y + rh));
                        y += rh;
                    }
                }
            }
            panels.add(new Panel(cat, x1, panelTop(), x2, bottom, bodyTop, bottom));
        }
    }

    // how far a panel can scroll, 0 when it fits
    private int maxScroll(Category cat) {
        int h = 0;
        for (Module m : cat.modules()) {
            h += rowH();
            if (OPEN.contains(m.name())) for (Setting s : m.settings()) if (visible(m, s)) h += rowH();
        }
        return Math.max(0, h - (bodyBottom() - panelTop() - headH()));
    }

    private void layoutConfig() {
        int w = Math.min(330, Math.max(200, width - 40));
        cfgX1 = (width - w) / 2;
        cfgX2 = cfgX1 + w;
        cfgY1 = panelTop();
        cfgRows = Math.max(3, Math.min(8, (height - cfgY1 - 150) / 26));
        cfgY2 = cfgY1 + 40 + cfgRows * 26 + 44;
        List<String> names = Store.names();
        cfgScroll = Math.max(0, Math.min(cfgScroll, Math.max(0, names.size() - cfgRows)));

        int top = cfgY1 + 34;
        int shown = Math.min(cfgRows, Math.max(0, names.size() - cfgScroll));
        for (int i = 0; i < shown; i++) {
            String name = names.get(cfgScroll + i);
            int y = top + i * 26;
            int x1 = cfgX1 + 10, x2 = cfgX2 - 10;
            cfgHits.add(new CfgHit(name, 0, x1, y, x2 - 66, y + 20));
            cfgHits.add(new CfgHit(name, 0, x2 - 62, y, x2 - 42, y + 20));
            cfgHits.add(new CfgHit(name, 1, x2 - 40, y, x2 - 20, y + 20));
            cfgHits.add(new CfgHit(name, 2, x2 - 18, y, x2, y + 20));
        }
        int bw = (w - 30) / 2, by = cfgY2 - 30;
        cfgHits.add(new CfgHit(Text.s(""), 3, cfgX1 + 10, by, cfgX1 + 10 + bw, by + 20));
        cfgHits.add(new CfgHit(Text.s(""), 4, cfgX2 - 10 - bw, by, cfgX2 - 10, by + 20));
    }

    private void layoutDestruct() {
        int w = Math.min(300, Math.max(200, width - 40));
        sdX1 = (width - w) / 2;
        sdX2 = sdX1 + w;
        sdY1 = panelTop();
        boolean small = compact();
        int x1 = sdX1 + 10, x2 = sdX2 - 10, y = sdY1 + 32, rowH = small ? 15 : 17, gap = small ? 4 : 5;
        for (Setting s : DESTRUCT_SETTINGS) {
            hits.add(new Hit(null, s, x1, y, x2, y + rowH));
            y += rowH + gap;
        }
        int bw = Math.min(190, w - 40);
        sdBtnX1 = (width - bw) / 2;
        sdBtnX2 = sdBtnX1 + bw;
        sdBtnY1 = y + 6;
        sdBtnY2 = sdBtnY1 + (small ? 20 : 22);
        sdY2 = sdBtnY2 + (small ? 28 : 36);
    }

    // top bar item rectangles: {x1, x2} for each entry of BAR
    private int[][] barSlots() {
        int total = 0;
        for (String s : BAR) total += Ui.width(font, s) + 18;
        int x = (width - total) / 2;
        int[][] r = new int[BAR.length][];
        for (int i = 0; i < BAR.length; i++) {
            int w = Ui.width(font, BAR[i]) + 18;
            r[i] = new int[]{x, x + w};
            x += w;
        }
        return r;
    }

    private int tabIndex() {
        return page == PAGE_CONFIG ? 1 : page == PAGE_DESTRUCT ? 4 : 0;
    }

    private static boolean inside(double mx, double my, int x1, int y1, int x2, int y2) {
        return mx >= x1 && mx < x2 && my >= y1 && my < y2;
    }

    private void say(String text) {
        status = text;
        statusAt = System.currentTimeMillis();
    }

    private void ripple(double x, double y) {
        ripples.add(new float[]{(float) x, (float) y, 0f});
        if (ripples.size() > 6) ripples.remove(0);
    }

    // ---- drawing -------------------------------------------------------------------------------

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);
        animFrame();
        layout();
        float intro = Paint.easeOut(Math.min(1f, (System.currentTimeMillis() - openedAt) / 240f));
        g.fillGradient(0, 0, width, height, alpha(BG_TOP, intro), alpha(BG_BOTTOM, intro));
        Paint.dots(g, 0, 0, width, height, 32, alpha(0xFFFFFFFF, 0.03f * intro));
        Paint.vignette(g, width, height, Math.round(70 * intro));

        drawHeader(g, intro);
        drawBar(g, mx, my, intro);

        switch (page) {
            case PAGE_CONFIG -> drawConfig(g, mx, my);
            case PAGE_DESTRUCT -> drawDestruct(g, mx, my);
            default -> drawModules(g, mx, my, intro);
        }

        if (promptTitle != null) drawPrompt(g);

        // ripples
        for (int i = ripples.size() - 1; i >= 0; i--) {
            float[] r = ripples.get(i);
            r[2] += animDt * 0.06f;
            if (r[2] >= 1f) { ripples.remove(i); continue; }
            Paint.ripple(g, (int) r[0], (int) r[1], r[2], 46, 90);
        }

        String mark = Text.s("TE9TVFNLWQ==") + Text.s("ICAtICBWMS4x");
        Ui.draw(g, font, mark, (width - Ui.width(font, mark)) / 2, height - 12, alpha(0x59FFFFFF, intro), false);
    }

    // ---- header ---------------------------------------------------------------------------------

    private void drawHeader(GuiGraphicsExtractor g, float intro) {
        boolean small = compact();
        float grow = Paint.easeOut(Math.min(1f, (System.currentTimeMillis() - openedAt) / 420f));
        int cx = width / 2;
        Ui.trackedScaled(g, font, Text.s("TE9TVFNLWQ=="), cx, small ? 7 : 13, small ? 1f : 2f, small ? 3 : 6,
                ACCENT_LIGHT, true, intro);
        if (!small) {
            String sub = Text.s("UFJFTUlVTSBDTElFTlQ=");
            int tw = Ui.trackedWidth(font, sub, 3);
            int sy = 47;
            int lineW = Math.round(38 * grow);
            if (lineW > 0) {
                Paint.hair(g, cx - tw / 2 - 12 - lineW, cx - tw / 2 - 12, sy + 3, alpha(LINE_STRONG, intro));
                Paint.hair(g, cx + tw / 2 + 12, cx + tw / 2 + 12 + lineW, sy + 3, alpha(LINE_STRONG, intro));
            }
            Ui.tracked(g, font, sub, cx - tw / 2, sy, 3, lerpColor(0x008A8A92, TEXT_DIM, grow), false, intro);
        }
        String build = Text.s("VjEuMQ==");
        Ui.badge(g, font, build, width - 10 - Ui.width(font, build) - 8, small ? 6 : 13, 0xFF15151A, 0xAAFFFFFF, intro);
    }

    private void drawBar(GuiGraphicsExtractor g, int mx, int my, float intro) {
        int[][] slots = barSlots();
        int y = barY();
        int x1 = slots[0][0], x2 = slots[BAR.length - 1][1];
        Paint.shadow(g, x1, y, x2, y + BAR_H, 3, 0, 2, 0x1C);
        Paint.round(g, x1 - 1, y - 1, x2 + 1, y + BAR_H + 1, alpha(PANEL_RIM, intro));
        Paint.round(g, x1, y, x2, y + BAR_H, alpha(PANEL, intro));
        g.fill(x1 + 3, y + 1, x2 - 3, y + 2, alpha(0x12FFFFFF, intro));
        for (int i = 0; i < BAR.length; i++) {
            boolean hover = inside(mx, my, slots[i][0], y, slots[i][1], y + BAR_H);
            boolean tab = i == 0 || i == 1 || i == 4;
            boolean on = tab && i == tabIndex();
            barHover[i] = Paint.approach(barHover[i], hover && !on ? 1f : 0f, animDt, 0.30f);
            barOn[i] = Paint.approach(barOn[i], on ? 1f : 0f, animDt, 0.26f);
            float ha = barHover[i];
            float oa = barOn[i];
            String label = i == 3 && System.currentTimeMillis() - savedAt < 1200 ? Text.s("U2F2ZWQh") : BAR[i];
            int color = lerpColor(TEXT_DIM, 0xFFFFFFFF, Math.max(ha, oa));
            int tx = slots[i][0] + (slots[i][1] - slots[i][0] - Ui.width(font, label)) / 2;
            if (ha > 0.01f) {
                g.fill(slots[i][0] + 2, y + 2, slots[i][1] - 2, y + BAR_H - 2, alpha(0xFFFFFFFF, 0.06f * ha * intro));
                Paint.sheen(g, slots[i][0], y, slots[i][1], y + BAR_H, (System.currentTimeMillis() % 1400) / 1400f, Math.round(26 * ha));
            }
            if (i == 2 || i == 4) Paint.hair(g, slots[i][0], slots[i][0] + 1, y + 4, alpha(LINE, intro));
            Ui.draw(g, font, label, tx, y + 5, alpha(color, intro), false);
            if (oa > 0.01f) {
                float pulse = 0.75f + 0.25f * Paint.pulse(1400);
                Paint.sweepLine(g, slots[i][0] + 8, slots[i][1] - 8, y + BAR_H - 2, oa, alpha(ACCENT, 0.9f * pulse * intro));
            }
        }
    }

    private void drawModules(GuiGraphicsExtractor g, int mx, int my, float intro) {
        for (int c = 0; c < panels.size(); c++) {
            Panel p = panels.get(c);
            // panels drop in one after another
            float slide = Paint.easeOut(Math.min(1f, Math.max(0f, (System.currentTimeMillis() - openedAt - c * 45) / 260f)));
            int dy = Math.round((1f - slide) * -14);
            float pa = intro * slide;
            if (pa <= 0.02f) continue;
            int y1 = p.y1() + dy, y2 = p.y2() + dy;
            Paint.shadow(g, p.x1(), y1, p.x2(), y2, 3, 0, 2, 0x16);
            Paint.round(g, p.x1() - 1, y1 - 1, p.x2() + 1, y2 + 1, alpha(PANEL_RIM, pa));
            Paint.roundGrad(g, p.x1(), y1, p.x2(), y2, alpha(0xF80C0C0E, pa), alpha(0xF7050506, pa));
            g.fill(p.x1() + 2, y1 + 1, p.x2() - 2, y1 + 2, alpha(0x18FFFFFF, pa));
            Paint.sweepLine(g, p.x1() + 8, p.x2() - 8, y1 + 1, slide, alpha(0x70EDEDF0, pa));
            Ui.draw(g, font, p.cat().name(), p.x1() + 6, y1 + 5, alpha(0xFFFFFFFF, pa), true);
            int onCount = 0;
            for (Module mm : p.cat().modules()) if (mm.on().get()) onCount++;
            String count = onCount + Text.s("Lw==") + p.cat().modules().size();
            Ui.draw(g, font, count, p.x2() - 6 - Ui.width(font, count), y1 + 5, alpha(onCount > 0 ? TEXT : TEXT_DIM, pa), false);
            Paint.hair(g, p.x1() + 4, p.x2() - 4, y1 + headH() - 3, alpha(LINE, pa));

            // scroll indicator
            int max = maxScroll(p.cat());
            if (max > 0) {
                int trackY1 = p.bodyTop() + dy, trackY2 = p.bodyBottom() + dy - 2;
                int off = scroll.getOrDefault(p.cat().name(), 0);
                g.fill(p.x2() - 2, trackY1, p.x2() - 1, trackY2, alpha(0xFFFFFFFF, 0.06f * pa));
                int h = Math.max(12, (trackY2 - trackY1) * (trackY2 - trackY1) / (trackY2 - trackY1 + max));
                int ty = trackY1 + (trackY2 - trackY1 - h) * off / max;
                g.fill(p.x2() - 2, ty, p.x2() - 1, ty + h, alpha(0xFFFFFFFF, 0.35f * pa));
            }
        }

        // hover is carried per row on its own value, so scrolling under the cursor no longer flickers
        for (int i = 0; i < hits.size(); i++) {
            Hit h = hits.get(i);
            boolean hover = inside(mx, my, h.x1(), h.y1(), h.x2(), h.y2());
            hoverT[i] = Paint.approach(hoverT[i], hover ? 1f : 0f, animDt, 0.30f);
            if (h.set() == null) drawModule(g, h, hoverT[i]);
            else drawSetting(g, h, hoverT[i], mx);
        }

        // the value pill is drawn last so no row below can overdraw it
        pillA = Paint.approach(pillA, dragging != null ? 1f : 0f, animDt, 0.22f);
        if (pill != null && pillA > 0.02f) {
            Paint.shadow(g, pillX - 4 - pillW, pillY - 10, pillX - 1, pillY, 2, 0, 1, 0x30);
            Paint.round(g, pillX - 4 - pillW, pillY - 10, pillX - 1, pillY, alpha(0xFFF1F1F3, pillA));
            Ui.draw(g, font, pillText, pillX - 2 - pillW + 3, pillY - 8, alpha(0xFF07070A, pillA), false);
        } else if (dragging == null) {
            pill = null;
        }
    }

    private void drawModule(GuiGraphicsExtractor g, Hit h, float ha) {
        Module m = h.mod();
        boolean on = m.on().get();
        boolean open = OPEN.contains(m.name());
        float ea = anim("en:" + m.name(), on, 0.28f);
        float fa = anim("flash:" + m.name(), on, 0.16f);
        // enabled tint + a bright flash the moment it comes on
        if (ea > 0.01f) {
            g.fill(h.x1(), h.y1(), h.x2(), h.y2(), alpha(0xFFFFFFFF, (0.02f * ea) + 0.10f * Math.max(0f, fa - 0.5f) * 2f));
            g.fill(h.x1(), h.y1() + 1, h.x1() + 2, h.y2() - 1, alpha(ACCENT, ea));
            g.fill(h.x1() + 2, h.y1() + 1, h.x1() + 3, h.y2() - 1, alpha(0xFFFFFF, 0.18f * ea));
        }
        if (ha > 0.01f) {
            g.fill(h.x1(), h.y1(), h.x2(), h.y2(), alpha(0xFFFFFFFF, 0.05f * ha));
            Paint.sheen(g, h.x1(), h.y1(), h.x2(), h.y2(), (System.currentTimeMillis() % 1500) / 1500f, Math.round(24 * ha));
            Paint.sweepLine(g, h.x1() + 4, h.x2() - 4, h.y2() - 1, ha, alpha(ACCENT, 0.7f * ha));
        }
        int right = h.x2() - 6;
        int signW = 0;
        if (!m.settings().isEmpty()) {
            // the plus morphs into a minus
            float sa = anim("sgn:" + m.name(), open, 0.30f);
            signW = 10;
            int sx = right - 7, sy = (h.y1() + h.y2()) / 2;
            int col = lerpColor(0xFF55555D, 0xFFFFFFFF, Math.max(ha, sa * 0.7f));
            g.fill(sx - 3, sy, sx + 4, sy + 1, col);
            if (sa < 0.95f) {
                int hh = Math.round(3 * (1f - sa));
                if (hh > 0) g.fill(sx, sy - hh, sx + 1, sy + hh + 1, col);
            }
        }
        // status dot, pulsing while on
        int dotX = h.x1() + 6;
        int dotY = (h.y1() + h.y2()) / 2;
        if (ea > 0.02f) {
            int g2 = Math.round(10 + 26 * Paint.pulse(1200) * ea);
            Paint.dot(g, dotX + 1, dotY, alpha(ACCENT, 0.12f * ea));
            g.fill(dotX - g2 / 6, dotY - 1, dotX + 2 + g2 / 6, dotY + 2, alpha(ACCENT, 0.08f * ea));
        }
        Paint.dot(g, dotX + 1, dotY, lerpColor(0xFF4A4A52, ACCENT, ea));

        int base = lerpColor(0xFFB9B9C1, ACCENT_LIGHT, ea);
        int color = lerpColor(base, 0xFFFFFFFF, ha * 0.7f);
        Ui.draw(g, font, Ui.fit(font, m.name(), h.x2() - h.x1() - 18 - signW), h.x1() + 12, h.y1() + 3, color, false);
    }

    private void drawSetting(GuiGraphicsExtractor g, Hit h, float ha, int mx) {
        String owner = h.mod() == null ? "cleanup" : h.mod().name();
        float openA = h.mod() == null ? 1f : anim("open:" + owner, OPEN.contains(h.mod().name()), 0.32f);
        g.fill(h.x1(), h.y1(), h.x2(), h.y2(), alpha(SETTINGS_BG, openA));
        if (ha > 0.01f) {
            g.fill(h.x1(), h.y1(), h.x2(), h.y2(), alpha(0xFFFFFFFF, 0.035f * ha * openA));
            g.fill(h.x1(), h.y1() + 1, h.x1() + 1, h.y2() - 1, alpha(ACCENT, 0.30f * ha * openA));
        }
        int bx1 = h.x1() + 2, bx2 = h.x2() - 2, by1 = h.y1() + 1, by2 = h.y2() - 1;
        int ty = h.y1() + 3;
        Setting s = h.set();
        if (s instanceof Check c) {
            boolean on = c.get().get();
            float tv = anim("tog:" + owner + ":" + c.name(), on, 0.34f);
            float kn = Paint.easeOutBack(tv);
            int sx = h.x1() + 5, sy = h.y1() + 3;
            int sw = 16, sh = 7;
            int track = lerpColor(0xFF232328, ACCENT, tv);
            if (tv > 0.05f) Paint.glow(g, sx, sy, sx + sw, sy + sh, ACCENT, 2, Math.round(26 * tv * openA));
            g.fill(sx + 2, sy, sx + sw - 2, sy + sh, track);
            g.fill(sx + 1, sy + 1, sx + 2, sy + sh - 1, track);
            g.fill(sx + sw - 2, sy + 1, sx + sw - 1, sy + sh - 1, track);
            g.fill(sx, sy + 2, sx + 1, sy + sh - 2, lerpColor(0xFF2E2E34, track, 0.6f));
            g.fill(sx + sw - 1, sy + 2, sx + sw, sy + sh - 2, lerpColor(0xFF2E2E34, track, 0.6f));
            int knobX = sx + 2 + Math.round((sw - 7) * kn);
            int knob = lerpColor(0xFFC8C8CE, 0xFF0A0A0C, tv);
            g.fill(knobX + 1, sy + 1, knobX + 4, sy + sh - 1, knob);
            g.fill(knobX, sy + 2, knobX + 1, sy + sh - 2, knob);
            g.fill(knobX + 4, sy + 2, knobX + 5, sy + sh - 2, knob);
            if (tv > 0.01f) g.fill(sx + 2, sy, sx + sw - 2, sy + 1, alpha(0xFFFFFFFF, 0.18f * tv));
            Ui.draw(g, font, Ui.fit(font, c.name(), h.x2() - sx - sw - 8), sx + sw + 6, ty,
                    lerpColor(TEXT, 0xFFFFFFFF, Math.max(ha, tv * 0.25f)), false);
        } else if (s instanceof Slider sl) {
            int v = sl.get().getAsInt();
            float t = (v - sl.min()) / (float) (sl.max() - sl.min());
            int ly = by2 - 2;
            // a softer follow while dragging, so the fill glides instead of snapping under the cursor
            float sn = Paint.approach(ANIM.getOrDefault("slv:" + owner + ":" + sl.name(), t), t,
                    animDt, dragging == sl ? 0.55f : 0.30f);
            ANIM.put("slv:" + owner + ":" + sl.name(), sn);
            int fx = bx1 + Math.round(sn * (bx2 - bx1));
            g.fill(bx1, ly, bx2, by2, alpha(lerpColor(0xFF26262B, 0xFF33333A, Math.max(ha, dragging == sl ? 1f : 0f)), openA));
            if (fx > bx1) g.fill(bx1, ly, fx, by2, alpha(ACCENT, openA));
            // tick marks every 5 steps
            for (int tick = sl.min(); tick <= sl.max(); tick += sl.step() * 5) {
                int tx = bx1 + Math.round((tick - sl.min()) / (float) (sl.max() - sl.min()) * (bx2 - bx1));
                g.fill(tx, ly, tx + 1, by2, alpha(0x000000, 0.22f * openA));
            }
            if (dragging == sl) Paint.glow(g, Math.max(bx1, fx - 1), ly - 1, Math.min(bx2, fx + 1), by2, 0xFFFFFFFF, 2, 60);
            g.fill(Math.max(bx1, fx - 1), ly - 1, Math.min(bx2, fx + 1), by2, 0xFFFFFFFF);
            String val = sl.fmt().apply(v);
            int vw = Ui.width(font, val);
            Ui.draw(g, font, Ui.fit(font, sl.name(), bx2 - bx1 - vw - 14), bx1 + 4, ty, lerpColor(TEXT, 0xFFFFFFFF, ha), false);
            if (dragging == sl) {
                pill = sl;
                pillText = val;
                pillX = bx2;
                pillY = h.y1();
                pillW = vw + 6;
            } else {
                Ui.draw(g, font, val, bx2 - 5 - vw, ty, lerpColor(0xFFC9C9CF, 0xFFFFFFFF, ha), false);
            }
        } else if (s instanceof Range r) {
            float t1 = (r.lo().getAsInt() - r.min()) / (float) (r.max() - r.min());
            float t2 = (r.hi().getAsInt() - r.min()) / (float) (r.max() - r.min());
            int fx1 = bx1 + Math.round(t1 * (bx2 - bx1)), fx2 = bx1 + Math.round(t2 * (bx2 - bx1));
            int ly = by2 - 2;
            g.fill(bx1, ly, bx2, by2, alpha(lerpColor(0xFF26262B, 0xFF33333A, Math.max(ha, dragRange == r ? 1f : 0f)), openA));
            if (fx2 > fx1) {
                g.fill(fx1, ly, fx2, by2, alpha(ACCENT, openA));
                g.fill(fx1, ly - 1, fx1 + 1, by2, 0xFFFFFFFF);
                g.fill(fx2 - 1, ly - 1, fx2, by2, 0xFFFFFFFF);
            }
            String val = r.lo().getAsInt() + Text.s("IC0g") + r.hi().getAsInt() + Text.s("JQ==");
            int vw = Ui.width(font, val);
            Ui.draw(g, font, Ui.fit(font, r.name(), bx2 - bx1 - vw - 14), bx1 + 4, ty, lerpColor(TEXT, 0xFFFFFFFF, ha), false);
            Ui.draw(g, font, val, bx2 - 5 - vw, ty, lerpColor(0xFFC9C9CF, 0xFFFFFFFF, ha), false);
        } else if (s instanceof Bind b) {
            int code = b.get().getAsInt();
            boolean listening = binding == b;
            float la = anim("bind:" + owner + ":" + b.name(), listening, 0.35f);
            String label = listening ? Text.s("UFJFU1MgQSBLRVkuLi4=") : Text.s("S0VZQklORCA=") + keyName(code);
            if (listening) {
                Paint.glow(g, bx1, by1, bx2, by2, 0xFFFFFFFF, 3, Math.round(50 + 40 * Paint.pulse(900)));
                g.fill(bx1, by1, bx2, by2, alpha(0xFFFFFFFF, 0.05f));
            }
            Ui.keycap(g, font, Ui.fit(font, label, bx2 - bx1 - 6), bx1 + 1, by1 + 1, bx2 - 1, by2 - 1, la * 0.35f, 1f);
            if (listening) Ui.keycap(g, font, Text.s(""), bx1 + 1, by1 + 1, bx2 - 1, by2 - 1, 0f, 0f);
        } else if (s instanceof Mode md) {
            g.fill(bx1, by1, bx2, by2, alpha(lerpColor(TRACK, TRACK_HOVER, ha), openA));
            int i = Math.floorMod(md.get().getAsInt(), md.options().length);
            String val = md.options()[i];
            int vw = Ui.width(font, val);
            Ui.draw(g, font, Ui.fit(font, md.name(), bx2 - bx1 - vw - 22), bx1 + 4, ty, lerpColor(0xFFE6E6E8, 0xFFFFFFFF, ha), false);
            Ui.draw(g, font, val, bx2 - 12 - vw, ty, ACCENT_LIGHT, false);
            int cy = (by1 + by2) / 2;
            Paint.chevron(g, bx2 - 8, cy, 3, lerpColor(0xFF55555D, 0xFFAAAAAF, ha));
        }
    }

    // ---- config manager ------------------------------------------------------------------------

    private void drawConfig(GuiGraphicsExtractor g, int mx, int my) {
        Paint.shadow(g, cfgX1, cfgY1, cfgX2, cfgY2, 4, 0, 2, 0x1C);
        Paint.round(g, cfgX1 - 1, cfgY1 - 1, cfgX2 + 1, cfgY2 + 1, PANEL_RIM);
        Paint.roundGrad(g, cfgX1, cfgY1, cfgX2, cfgY2, 0xF80C0C0E, 0xF7050506);
        g.fill(cfgX1 + 2, cfgY1 + 1, cfgX2 - 2, cfgY1 + 2, 0x14FFFFFF);
        String title = Text.s("U3RvcmUgTWFuYWdlcg==");
        Ui.glow(g, font, title, (width - Ui.width(font, title)) / 2, cfgY1 + 10, 0xFFFFFFFF, 1f);
        Paint.sweepLine(g, cfgX1 + 10, cfgX2 - 10, cfgY1 + 26, 1f, LINE);

        List<String> names = Store.names();
        int top = cfgY1 + 34;
        if (names.isEmpty()) {
            String empty = Text.s("Tm8gc2F2ZWQgY29uZmlncw==");
            Ui.draw(g, font, empty, (width - Ui.width(font, empty)) / 2, top + 14, TEXT_DIM, false);
        }
        String active = Store.active();
        for (int i = 0; i < Math.min(cfgRows, Math.max(0, names.size() - cfgScroll)); i++) {
            String name = names.get(cfgScroll + i);
            int y = top + i * 26;
            int x1 = cfgX1 + 10, x2 = cfgX2 - 10;
            boolean hover = inside(mx, my, x1, y, x2, y + 20);
            boolean on = name.equals(active);
            float ha = anim("cfg:" + name, hover, 0.32f);
            Paint.round(g, x1, y, x2, y + 20, lerpColor(SETTINGS_BG, 0xFF141417, ha));
            if (ha > 0.01f) {
                Paint.sweepLine(g, x1 + 6, x2 - 6, y + 19, ha, alpha(ACCENT, 0.55f * ha));
                Paint.sheen(g, x1, y, x2, y + 20, (System.currentTimeMillis() % 1300) / 1300f, Math.round(20 * ha));
            }
            if (on) {
                g.fill(x1, y + 2, x1 + 2, y + 18, ACCENT);
                Paint.hair(g, x1, x2, y, LINE_STRONG);
                Paint.hair(g, x1, x2, y + 19, LINE_STRONG);
            }
            Ui.draw(g, font, Ui.fit(font, name, x2 - x1 - 82), x1 + 8, y + 6, on ? ACCENT_LIGHT : lerpColor(TEXT, 0xFFFFFFFF, ha * 0.5f), on);
            icon(g, 0, x2 - 58, y + 3, lerpColor(0xFF77777F, 0xFFFFFFFF, ha));
            icon(g, 1, x2 - 36, y + 3, lerpColor(0xFF77777F, 0xFFFFFFFF, ha));
            icon(g, 2, x2 - 14, y + 3, lerpColor(0xFF77777F, 0xFFFFFFFF, ha));
        }

        if (statusAt > 0 && System.currentTimeMillis() - statusAt < 2500) {
            float age = (System.currentTimeMillis() - statusAt) / 2500f;
            float a = age < 0.75f ? 1f : Math.max(0f, (1f - age) / 0.25f);
            Ui.draw(g, font, status, (width - Ui.width(font, status)) / 2, cfgY2 - 42, alpha(ACCENT_LIGHT, a), false);
        }

        int by = cfgY2 - 30;
        int bw = (cfgX2 - cfgX1 - 30) / 2;
        drawButton(g, Text.s("Q3JlYXRl"), cfgX1 + 10, by, cfgX1 + 10 + bw, by + 20, mx, my, true);
        drawButton(g, Text.s("SW1wb3J0"), cfgX2 - 10 - bw, by, cfgX2 - 10, by + 20, mx, my, false);

        if (names.size() > cfgRows) {
            int trackY1 = top, trackY2 = top + cfgRows * 26 - 4;
            g.fill(cfgX2 - 4, trackY1, cfgX2 - 2, trackY2, 0xFF1C1C20);
            int h = Math.max(10, (trackY2 - trackY1) * cfgRows / names.size());
            int y = trackY1 + (trackY2 - trackY1 - h) * cfgScroll / Math.max(1, names.size() - cfgRows);
            g.fill(cfgX2 - 4, y, cfgX2 - 2, y + h, 0xFF8A8A92);
        }
    }

    private void drawButton(GuiGraphicsExtractor g, String label, int x1, int y1, int x2, int y2, int mx, int my, boolean main) {
        boolean hover = inside(mx, my, x1, y1, x2, y2);
        float ha = anim("btn:" + label + ":" + main, hover, 0.34f);
        if (main) {
            Paint.shadow(g, x1, y1, x2, y2, 2, 0, 1, 0x1C);
            Paint.round(g, x1, y1, x2, y2, lerpColor(ACCENT, 0xFFFFFFFF, ha));
            if (ha > 0.01f) Paint.sheen(g, x1, y1, x2, y2, (System.currentTimeMillis() % 1200) / 1200f, Math.round(60 * ha));
            Ui.draw(g, font, label, x1 + (x2 - x1 - Ui.width(font, label)) / 2, y1 + 6, 0xFF070709, true);
        } else {
            Paint.round(g, x1, y1, x2, y2, lerpColor(0xFF0C0C0F, 0xFF1B1B1F, ha));
            g.fill(x1 + 2, y1, x2 - 2, y1 + 1, lerpColor(LINE_STRONG, 0x60FFFFFF, ha));
            if (ha > 0.01f) Paint.sweepLine(g, x1 + 3, x2 - 3, y2 - 1, ha, alpha(ACCENT, 0.55f * ha));
            Ui.draw(g, font, label, x1 + (x2 - x1 - Ui.width(font, label)) / 2, y1 + 6, 0xFFFFFFFF, false);
        }
    }

    // 0 load arrow, 1 pencil, 2 trash can; drawn in a 14x14 box at x, y
    private void icon(GuiGraphicsExtractor g, int kind, int x, int y, int c) {
        if (kind == 0) {
            g.fill(x + 1, y + 6, x + 9, y + 8, c);
            g.fill(x + 7, y + 3, x + 9, y + 6, c);
            g.fill(x + 7, y + 8, x + 9, y + 11, c);
        } else if (kind == 1) {
            for (int i = 0; i < 7; i++) g.fill(x + 2 + i, y + 9 - i, x + 5 + i, y + 12 - i, c);
            g.fill(x + 1, y + 10, x + 3, y + 12, c);
        } else {
            g.fill(x + 2, y + 3, x + 12, y + 4, c);
            g.fill(x + 5, y + 1, x + 9, y + 2, c);
            g.fill(x + 3, y + 4, x + 4, y + 12, c);
            g.fill(x + 10, y + 4, x + 11, y + 12, c);
            g.fill(x + 4, y + 11, x + 10, y + 12, c);
            g.fill(x + 6, y + 5, x + 7, y + 10, c);
            g.fill(x + 8, y + 5, x + 9, y + 10, c);
        }
    }

    // ---- self destruct tab ---------------------------------------------------------------------

    private void drawDestruct(GuiGraphicsExtractor g, int mx, int my) {
        Paint.shadow(g, sdX1, sdY1, sdX2, sdY2, 4, 0, 2, 0x18);
        Paint.round(g, sdX1 - 1, sdY1 - 1, sdX2 + 1, sdY2 + 1, PANEL_RIM);
        Paint.roundGrad(g, sdX1, sdY1, sdX2, sdY2, 0xF80C0C0E, 0xF7050506);
        g.fill(sdX1 + 2, sdY1 + 1, sdX2 - 2, sdY1 + 2, 0x14FFFFFF);
        String title = Text.s("Q2xlYW51cA==");
        Ui.glow(g, font, title, (width - Ui.width(font, title)) / 2, sdY1 + 10, 0xFFFFFFFF, 1f);
        Paint.sweepLine(g, sdX1 + 10, sdX2 - 10, sdY1 + 26, 1f, LINE);

        for (Hit h : hits) {
            float ha = anim("sd:" + h.set().name(), inside(mx, my, h.x1(), h.y1(), h.x2(), h.y2()), 0.32f);
            drawSetting(g, h, ha, mx);
        }

        boolean hover = inside(mx, my, sdBtnX1, sdBtnY1, sdBtnX2, sdBtnY2);
        float ha = anim("sd:btn", hover, 0.34f);
        boolean armed = System.currentTimeMillis() - destructAt < 3000;
        String label = armed ? Text.s("U3VyZT8=") : Text.s("Q2xlYW51cA==");
        float pulse = armed ? 0.6f + 0.4f * Paint.pulse(700) : 0f;
        Paint.shadow(g, sdBtnX1, sdBtnY1, sdBtnX2, sdBtnY2, 2, 0, 1, 0x1C);
        if (pulse > 0f) Paint.glow(g, sdBtnX1, sdBtnY1, sdBtnX2, sdBtnY2, 0xFFFFFFFF, 4, Math.round(70 * pulse));
        Paint.round(g, sdBtnX1, sdBtnY1, sdBtnX2, sdBtnY2, lerpColor(ACCENT, 0xFFFFFFFF, ha));
        if (ha > 0.01f) Paint.sheen(g, sdBtnX1, sdBtnY1, sdBtnX2, sdBtnY2, (System.currentTimeMillis() % 1100) / 1100f, Math.round(60 * ha));
        Ui.draw(g, font, label, (width - Ui.width(font, label)) / 2, sdBtnY1 + 6, 0xFF070709, true);

        boolean full = Core.destructMode == 0;
        String note = !full ? Text.s("TGlnaHQgbW9kZSBvbmx5IHN3aXRjaGVzIG1vZHVsZXMgb2ZmLg==")
                : Core.sdResetConfig ? Text.s("RnVsbDogamFyIHJlbW92ZWQsIGV2ZXJ5IHNhdmVkIGNvbmZpZyBkZWxldGVkLg==")
                : Core.sdSaveConfig ? Text.s("RnVsbDogamFyIHJlbW92ZWQsIHN3aXRjaGVkLW9mZiBzdGF0ZSBzYXZlZC4=")
                : Text.s("RnVsbDogamFyIHJlbW92ZWQsIHNhdmVkIGNvbmZpZyBsZWZ0IHVudG91Y2hlZC4=");
        String stop = Text.s("VHVybnMgb2ZmIGV2ZXJ5IG1vZHVsZSwgdGhlIEhVRCBhbmQgdGhlIG1lbnUga2V5Lg==");
        Ui.draw(g, font, stop, (width - Ui.width(font, stop)) / 2, sdY2 - 28, TEXT_DIM, false);
        Ui.draw(g, font, note, (width - Ui.width(font, note)) / 2, sdY2 - 16, TEXT_DIM, false);
    }

    // ---- name prompt ---------------------------------------------------------------------------

    private void startPrompt(String title, String initial, Consumer<String> done) {
        promptTitle = title;
        promptText = initial;
        promptDone = done;
    }

    private void finishPrompt() {
        String v = promptText.trim();
        Consumer<String> done = promptDone;
        promptTitle = null;
        promptText = Text.s("");
        promptDone = null;
        if (done != null && !v.isEmpty()) done.accept(v);
        markDirty();
    }

    private void cancelPrompt() {
        promptTitle = null;
        promptText = Text.s("");
        promptDone = null;
    }

    private void drawPrompt(GuiGraphicsExtractor g) {
        g.fill(0, 0, width, height, 0x90000000);
        int w = 230, h = 58;
        int x1 = (width - w) / 2, y1 = (height - h) / 2, x2 = x1 + w, y2 = y1 + h;
        Paint.shadow(g, x1, y1, x2, y2, 5, 0, 2, 0x30);
        Paint.round(g, x1 - 1, y1 - 1, x2 + 1, y2 + 1, PANEL_RIM);
        Paint.roundGrad(g, x1, y1, x2, y2, 0xFA0C0C0E, 0xFA050506);
        g.fill(x1 + 2, y1 + 1, x2 - 2, y1 + 2, 0x14FFFFFF);
        Ui.glow(g, font, promptTitle, x1 + 10, y1 + 8, ACCENT_LIGHT, 1f);
        int bx1 = x1 + 10, bx2 = x2 - 10, by1 = y1 + 22, by2 = y1 + 38;
        Paint.inset(g, bx1, by1, bx2, by2, 0xFF000000);
        String caret = System.currentTimeMillis() / 500 % 2 == 0 ? Text.s("Xw==") : Text.s("IA==");
        Ui.draw(g, font, Ui.fit(font, promptText + caret, bx2 - bx1 - 8), bx1 + 4, by1 + 4, 0xFFFFFFFF, false);
        String hint = Text.s("RW50ZXI6IHNhdmUgICBFc2M6IGNhbmNlbA==");
        Ui.draw(g, font, hint, x1 + 10, y2 - 12, TEXT_DIM, false);
    }

    // ---- input ---------------------------------------------------------------------------------

    // what a stored key code shows as: a key name or a mouse button name
    private static String keyName(int code) {
        if (code == GLFW.GLFW_KEY_UNKNOWN) return Text.s("Tk9ORQ==");
        var key = code <= -2
                ? InputConstants.Type.MOUSE.getOrCreate(-2 - code)
                : InputConstants.Type.KEYSYM.getOrCreate(code);
        return key.getDisplayName().getString().toUpperCase();
    }

    private void setSlider(Slider s, double mouseX, int x1, int x2) {
        double t = Math.max(0, Math.min(1, (mouseX - x1) / (double) (x2 - x1)));
        int steps = (s.max() - s.min()) / s.step();
        s.set().accept(s.min() + (int) Math.round(t * steps) * s.step());
    }

    private void setRange(Range r, double mouseX) {
        double t = Math.max(0, Math.min(1, (mouseX - dragX1) / (double) (dragX2 - dragX1)));
        int steps = (r.max() - r.min()) / r.step();
        int v = r.min() + (int) Math.round(t * steps) * r.step();
        if (dragHi) r.setHi().accept(Math.max(v, r.lo().getAsInt()));
        else r.setLo().accept(Math.min(v, r.hi().getAsInt()));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (promptTitle != null) {
            int code = event.key();
            if (code == GLFW.GLFW_KEY_ENTER || code == GLFW.GLFW_KEY_KP_ENTER) {
                finishPrompt();
            } else if (code == GLFW.GLFW_KEY_ESCAPE) {
                cancelPrompt();
            } else if (code == GLFW.GLFW_KEY_BACKSPACE) {
                if (!promptText.isEmpty()) {
                    promptText = promptText.substring(0, promptText.offsetByCodePoints(promptText.length(), -1));
                }
            }
            return true;
        }
        if (binding != null) {
            Bind b = binding;
            binding = null;
            int code = event.key();
            int key = code == GLFW.GLFW_KEY_ESCAPE || code == GLFW.GLFW_KEY_BACKSPACE
                    ? GLFW.GLFW_KEY_UNKNOWN : code;
            b.set().accept(key);
            justBoundMenuKey = key == Core.menuKey;
            Store.save();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (promptTitle != null) {
            int cp = event.codepoint();
            if ((Character.isLetterOrDigit(cp) || cp == ' ' || cp == '-' || cp == '_' || cp == '.')
                    && promptText.length() < Store.MAX_NAME) {
                promptText += new String(Character.toChars(cp));
            }
            return true;
        }
        return super.charTyped(event);
    }

    private boolean handleClick(MouseButtonEvent event) {
        layout();
        double mx = event.x(), my = event.y();
        int button = event.button();

        // the prompt swallows clicks, so nothing behind it changes by accident
        if (promptTitle != null) return true;

        // a click anywhere finishes a pending keybind, mouse buttons included
        if (binding != null && button >= 0) {
            Bind b = binding;
            binding = null;
            int code = Core.mouse(button);
            b.set().accept(code);
            justBoundMenuKey = code == Core.menuKey;
            Store.save();
            return true;
        }

        int[][] slots = barSlots();
        if (my >= barY() && my < barY() + BAR_H) {
            for (int i = 0; i < BAR.length; i++) {
                if (mx >= slots[i][0] && mx < slots[i][1] && button == 0) {
                    ripple(mx, my);
                    switch (i) {
                        case 0 -> page = PAGE_MODULES;
                        case 1 -> page = PAGE_CONFIG;
                        case 2 -> Minecraft.getInstance().gui.setScreen(new Editor());
                        case 3 -> {
                            Store.save();
                            savedAt = System.currentTimeMillis();
                        }
                        case 4 -> page = PAGE_DESTRUCT;
                    }
                    markDirty();
                    return true;
                }
            }
        }

        if (page == PAGE_CONFIG) return clickConfig(mx, my, button);
        if (page == PAGE_DESTRUCT && clickDestruct(mx, my, button)) return true;

        for (Hit h : hits) {
            if (mx < h.x1() || mx >= h.x2() || my < h.y1() || my >= h.y2()) continue;
            if (h.set() == null) {
                Module m = h.mod();
                boolean hasSettings = !m.settings().isEmpty();
                boolean onSign = mx >= h.x2() - 16;
                ripple(mx, my);
                if (hasSettings && (button == 1 || (button == 0 && onSign))) {
                    if (!OPEN.remove(m.name())) { OPEN.add(m.name()); ANIM.put("open:" + m.name(), 0f); }
                    markDirty();
                } else if (button == 0 || (button == 1 && !hasSettings)) {
                    m.toggle().run();
                    Store.save();
                }
            } else if (h.set() instanceof Check c) {
                if (button == 0) {
                    c.flip().run();
                    ripple(mx, my);
                    Store.save();
                }
            } else if (h.set() instanceof Slider sl) {
                if (button == 0) {
                    dragging = sl;
                    dragX1 = h.x1() + 2;
                    dragX2 = h.x2() - 2;
                    setSlider(sl, mx, dragX1, dragX2);
                }
            } else if (h.set() instanceof Range r) {
                if (button == 0) {
                    dragRange = r;
                    dragX1 = h.x1() + 2;
                    dragX2 = h.x2() - 2;
                    double t = (mx - dragX1) / (double) (dragX2 - dragX1);
                    double tl = (r.lo().getAsInt() - r.min()) / (double) (r.max() - r.min());
                    double th = (r.hi().getAsInt() - r.min()) / (double) (r.max() - r.min());
                    dragHi = Math.abs(t - th) < Math.abs(t - tl) || (Math.abs(t - th) == Math.abs(t - tl) && t > th);
                    setRange(r, mx);
                }
            } else if (h.set() instanceof Bind b) {
                if (button >= 0) binding = binding == b ? null : b;
            } else if (h.set() instanceof Mode md) {
                int len = md.options().length;
                md.set().accept(Math.floorMod(md.get().getAsInt() + (button == 1 ? -1 : 1), len));
                ripple(mx, my);
                Store.save();
            }
            return true;
        }
        return false;
    }

    private boolean clickDestruct(double mx, double my, int button) {
        for (Hit h : hits) {
            if (!inside(mx, my, h.x1(), h.y1(), h.x2(), h.y2())) continue;
            if (h.set() instanceof Bind b) {
                if (button >= 0) binding = binding == b ? null : b;
            } else if (h.set() instanceof Mode md) {
                int len = md.options().length;
                md.set().accept(Math.floorMod(md.get().getAsInt() + (button == 1 ? -1 : 1), len));
                Store.save();
            } else if (h.set() instanceof Check c) {
                if (button == 0) {
                    c.flip().run();
                    ripple(mx, my);
                    Store.save();
                }
            }
            return true;
        }
        if (inside(mx, my, sdBtnX1, sdBtnY1, sdBtnX2, sdBtnY2) && button == 0) {
            ripple(mx, my);
            if (System.currentTimeMillis() - destructAt < 3000) Core.wipe();
            else destructAt = System.currentTimeMillis();
            return true;
        }
        return false;
    }

    private boolean clickConfig(double mx, double my, int button) {
        for (CfgHit h : cfgHits) {
            if (!inside(mx, my, h.x1(), h.y1(), h.x2(), h.y2())) continue;
            ripple(mx, my);
            switch (h.action()) {
                case 0 -> {
                    if (Store.select(h.name())) say(Text.s("TG9hZGVkIA==") + h.name());
                }
                case 1 -> startPrompt(Text.s("UmVuYW1lIGNvbmZpZw=="), h.name(), name -> {
                    if (Store.rename(h.name(), name)) say(Text.s("UmVuYW1lZCB0byA=") + name);
                    else say(Text.s("TmFtZSBhbHJlYWR5IHVzZWQ="));
                });
                case 2 -> {
                    if (Store.delete(h.name())) say(Text.s("RGVsZXRlZCA=") + h.name());
                }
                case 3 -> {
                    String name = Text.s("U3RvcmU=") + (Store.names().size() + 1);
                    startPrompt(Text.s("TmV3IGNvbmZpZw=="), name, n -> {
                        if (Store.create(n)) say(Text.s("Q3JlYXRlZCA=") + n);
                        else say(Text.s("TmFtZSBhbHJlYWR5IHVzZWQ="));
                    });
                }
                case 4 -> {
                    String cb = Minecraft.getInstance().keyboardHandler.getClipboard();
                    String name = Store.importFrom(cb);
                    say(name != null ? Text.s("SW1wb3J0ZWQg") + name : Text.s("Q2xpcGJvYXJkIGhhcyBubyBjb25maWc="));
                }
                default -> { }
            }
            markDirty();
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (page == PAGE_MODULES) {
            for (Panel p : panels) {
                if (!inside(mx, my, p.x1(), p.y1(), p.x2(), p.y2())) continue;
                int max = maxScroll(p.cat());
                if (max <= 0) return true;
                int off = scroll.getOrDefault(p.cat().name(), 0) - (int) Math.signum(scrollY) * rowH() * 2;
                scroll.put(p.cat().name(), Math.max(0, Math.min(max, off)));
                markDirty();
                return true;
            }
        }
        if (page == PAGE_CONFIG) {
            int before = cfgScroll;
            cfgScroll -= (int) Math.signum(scrollY);
            markDirty();
            layout();
            if (cfgScroll != before) return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging != null) {
            setSlider(dragging, event.x(), dragX1, dragX2);
            return true;
        }
        if (dragRange != null) {
            setRange(dragRange, event.x());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        boolean handled = handleClick(event);
        if (dragging != null || dragRange != null) Store.save();
        dragging = null;
        dragRange = null;
        return handled || super.mouseReleased(event);
    }

    @Override
    public void removed() {
        Store.save();
        justBoundMenuKey = false;
        super.removed();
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
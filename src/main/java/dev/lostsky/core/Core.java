package dev.lostsky.core;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import org.lwjgl.glfw.GLFW;

public class Core implements ClientModInitializer {
    public static boolean enabled = true;
    public static int delayTicks = 0;
    public static boolean swapOn = true;

    public static boolean tbOn = false;
    // triggerbot targets
    public static boolean tbPlayers = true;
    public static boolean tbMobs = false;
    public static boolean tbAnimals = false;
    public static boolean tbOrb = false;
    // triggerbot behaviour
    public static int hitMode = 0;            // 0 Always, 1 Only crits, 2 Prioritize crits, 3 Crits+sprint
    public static int tbRange = 30;           // tenths of a block; the game itself caps this at 3.0
    public static int tbMiss = 0;             // percent chance to skip a click
    public static boolean tbHuman = true;     // ghost timing: reaction delay before the first hit + jittered CPS
    public static int tbReact = 60;           // longest reaction delay in ms
    public static boolean tbWhenEating = false;
    public static boolean tbSimulate = true;  // true: real key press, false: direct attack
    public static boolean tbAxe = false;      // also trigger while holding an axe
    public static int clickMode = 0;          // 0 Cooldown, 1 CPS, 2 Delay, 3 Server cooldown
    public static int tbCdMin = 90;           // cooldown to wait for is picked between min and max (percent)
    public static int tbCdMax = 100;
    public static int tbRate = 10;
    public static int tbDelay = 0;            // ticks, in delay mode
    // keys, stored as GLFW codes and read straight from the window (independent of Minecraft's
    // key bindings, so they also work when the jar was injected instead of loaded as a mod)
    public static int menuKey = GLFW.GLFW_KEY_RIGHT_SHIFT;
    private long tbLastClick = 0;
    private float tbCdRoll = 1.0F;
    private Entity tbSeen;                 // target the reaction delay is measured for
    private long tbSeenAt, tbReactAt, tbNextClick;

    // shield breaker
    public static int shieldTicks = 0;        // ticks the shield must have been up before breaking it
    public static int swapDelay = 0;          // ms to wait after swapping to the axe
    public static boolean axeSpam = false;    // keep swinging the axe while the shield is up
    public static int spamDelay = 100;        // ms between axe swings in spam mode
    private int blockTicks = 0;
    private long swapAt = 0;
    private long nextAxeAt = 0;

    private int swordWaited = 0;
    private int offTarget = 0;
    private static Player lastTarget = null;
    public static boolean slamOn = true;

    public static boolean autoMace = true;
    public static boolean maceMobs = false, maceAnimals = false;   // extra AutoMace targets, players and armor stands are the base
    public static boolean macePlayers = true;
    public static boolean maceSpam = false;
    public static int maceSpamDelay = 100; // ms
    public static boolean maceServerTick = false;
    public static boolean maceSwitchBack = false;
    public static boolean skipImmune = true;   // never swing at players that can't take damage right now

    // Breach Swap: your own click stays the trigger, the module only puts a Breach mace in the
    // hand for that one hit and swaps back afterwards. Players, armor stands and the two mob
    // toggles decide who it is worth doing for.
    public static boolean breachOn = false;
    public static boolean breachPlayers = true, breachMobs = false, breachAnimals = false;
    public static boolean breachFallOnly = true;   // Breach only pays off on a fall smash
    public static boolean breachAnyMace = false;   // accept a plain mace when no Breach one is around
    public static boolean breachSwitchBack = true;
    public static int breachReturnDelay = 1;       // ticks on the mace before switching back
    public static int breachKey = GLFW.GLFW_KEY_UNKNOWN;
    private static int breachTicks = 0;
    private static int breachReturn = -1;
    private static boolean breachWas = false;

    // Hitbox expander: grows entity AABBs used by the mod's combat raycast
    public static boolean hbOn = false;
    public static int hbPad = 5;        // tenths of a block (0.5 default)

    // Reach extender: allows the mod's combat assists to target farther than vanilla 3.0
    public static boolean rgOn = false;
    public static int rgDist = 35;          // tenths of a block (3.5 default)
    static boolean destructed = false;         // set by Cleanup: everything stays off until the game restarts
    private static boolean initialized = false; // onInitializeClient already ran (guards a repeated attach)
    // spear lunge: hold the key to spam it, each jab waits for the held item's cooldown first
    public static boolean lungeEnabled = true;
    public static boolean lungeSpam = true;
    public static int lungeCd = 100;          // percent of the held item's attack cooldown to wait for

    // Pearl Catch: while on, throw an ender pearl (any angle); auto wind-charge intercepts it (Macecore-style).
    public static boolean pearlOn = false;

    public static boolean orbOn = false;
    public static int placeDelay = 2;
    public static int breakDelay = 2;

    private int orbWait = 0;
    // registry ids compared as text: keeps the entity/item class names out of the jar
    private static final Identifier ORB_ID = Identifier.fromNamespaceAndPath(Text.s("bWluZWNyYWZ0"), Text.s("ZW5kX2NyeXN0YWw="));
    public static boolean showFps = true;
    public static boolean showCoords = true;
    public static boolean showKeys = true;
    public static boolean showSign = true;
    static long lungeClickAt; // when the lunge last clicked, for the keystroke display
    private static long lastAttackPressMs = 0;
    private static long lastUsePressMs = 0;
    public static boolean showModules = true;
    public static boolean showTarget = true;   // health + armor of the player you aim at (or the closest one)
    public static boolean showPlayers = false; // health + armor of the nearby players
    public static boolean ghost = true;        // hide the whole HUD: nothing on screen unless a module is opened
    public static int lungeKey = GLFW.GLFW_KEY_N;
    public static int pearlKey = GLFW.GLFW_KEY_Z;
    public static int pearlMinHeight = 0;     // tenths of a block above player feet (0 = no dead zone)

    // Freecam (client-side camera). The camera owns the rotation, the body follows it.
    public static boolean freecamOn = false;
    public static int freecamKey = GLFW.GLFW_KEY_UNKNOWN;
    public static int freecamSpeed = 10;              // tenths of a block per tick
    public static boolean freecamFreeze = false;      // also hold the player in place
    public static double freecamX, freecamY, freecamZ;
    public static float freecamYaw, freecamPitch;
    private static double freecamPrevX, freecamPrevY, freecamPrevZ;
    private static float freecamPrevYaw, freecamPrevPitch;

    private static double camLerp(double a, double b, float t) { return a + (b - a) * t; }

    public static double freecamRX(float pt) { return camLerp(freecamPrevX, freecamX, pt); }
    public static double freecamRY(float pt) { return camLerp(freecamPrevY, freecamY, pt); }
    public static double freecamRZ(float pt) { return camLerp(freecamPrevZ, freecamZ, pt); }

    public static float freecamRYaw(float pt) {
        float d = freecamYaw - freecamPrevYaw;
        while (d > 180f) d -= 360f;
        while (d < -180f) d += 360f;
        return freecamPrevYaw + d * pt;
    }

    public static float freecamRPitch(float pt) { return (float) camLerp(freecamPrevPitch, freecamPitch, pt); }

    public static int triggerKey = GLFW.GLFW_KEY_UNKNOWN; // -1 = no key
    public static int destructKey = GLFW.GLFW_KEY_UNKNOWN;

    // self destruct options, changed in the Cleanup tab
    public static int destructMode = 0;        // 0 Full (wipe files too), 1 Light (only switch everything off)
    public static boolean sdRemoveJar = true;  // delete the loaded jar from the mods folder
    public static boolean sdResetConfig = true;
    public static boolean sdSaveConfig = true; // write the switched-off state to the active config
    public static boolean sdClearExplorer = true;  // Windows: clear recent files / jump lists / recycle traces
    public static boolean sdExitGame = true;       // close the game after destruct
    // HUD positions, changed with the Move HUD screen. The module list x is its right edge.
    public static int hudWatermarkX = 4, hudWatermarkY = 4;
    public static int hudCoordsX = 4, hudCoordsY = 24;
    public static int hudKeysX = 4, hudKeysY = 43;
    public static int hudModulesX = 100000, hudModulesY = 4;
    public static int hudTargetX = 4, hudTargetY = 125;
    public static int hudPlayersX = 4, hudPlayersY = 170;

    private int maceLockout = 0;
    private long nextMaceAt = 0;
    private int maceSwitchTicks = 0;
    private int maceReturnSlot = -1;
    private int lungeTicks = 0;   // > 0 while a lunge is running
    private int lungeReturn = -1;
    private int returnSlot = -1;
    // Wind-charge pearl catch state (Macecore-style)
    private int pearlStage = 0;          // 0 idle, 1 tracking/solving, 2 thrown (switch back next tick)
    private int pearlTimer = 0;
    private float pearlThrowYaw = 0f;
    private int pearlOwnerId = -1;       // entity id of the pearl we are catching
    private int pearlReturnSlot = -1;    // hotbar slot to return to after throwing wind charge
    private final java.util.HashSet<Integer> pearlHandled = new java.util.HashSet<>();
    private int pearlCooldown = 0;

    private int waited = 0;
    private int lockout = 0;

    // stun slam runs over two ticks: the axe click goes out first, the mace click follows on the next tick
    private int slamStage = 0;
    private Player slamTarget = null;
    private static float peakFall = 0f;
    private static int peakFallTicks = 0;
    private static final float SLAM_MIN_FALL = 2.0F;   // mace needs > 1.5, keep a margin for the extra tick
    private static final int AXE_LOCKOUT = 2;          // ticks to wait for the server to drop the shield
    private static final int SLAM_LOCKOUT = 5;
    private static final int SLAM_WINDOW = 3;         // extra ticks allowed for the aim to come back
    private static final double HIT_DIST = 3.0, HIT_MARGIN = 0.35;
    private static final double REACH_CAP = 4.5;

    // Triggerbot: always skip lobby/safezone players; skip damage-immunity frames when Skip immune is on.
    private static boolean triggerBlocked(Entity e) {
        if (lobby(e)) return true;
        if (!skipImmune) return false;
        return e instanceof LivingEntity && e.invulnerableTime > 10;
    }

    // Lobby players (creative, spectator, invulnerable, instabuild, lobby flight) are never swung at.
    // skipImmune also skips the short damage-immunity window after a real hit.
    private static boolean immune(Entity e) {
        if (lobby(e)) return true;
        if (!skipImmune) return false;
        return e instanceof LivingEntity && e.invulnerableTime > 10;
    }

    private static boolean lobby(Entity e) {
        if (!(e instanceof Player p)) return false;

        // 1) Tab-list game mode (reliable for remote players; entity flags often stay SURVIVAL in hubs)
        if (nonSurvivalMode(p.getUUID())) return true;

        // 2) Entity-side flags (work when the server actually syncs them)
        if (p.isCreative() || p.isSpectator() || p.isInvulnerable()) return true;
        try {
            if (!p.isAttackable()) return true;
        } catch (Throwable ignored) {
        }
        var a = p.getAbilities();
        if (a.invulnerable || a.instabuild) return true;
        // lobby hubs often leave people flying without an elytra
        if (a.mayfly && a.flying && !p.isFallFlying()) return true;

        // 3) If we ourselves are in a lobby/hub state, never swing at other players
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player != p && selfInLobby(mc)) return true;

        return false;
    }

    /** True when the tab-list reports this UUID as creative / spectator / adventure (non-survival). */
    private static boolean nonSurvivalMode(java.util.UUID uuid) {
        try {
            var conn = Minecraft.getInstance().getConnection();
            if (conn == null) return false;
            var info = conn.getPlayerInfo(uuid);
            if (info == null) return false;
            GameType mode = info.getGameMode();
            if (mode == null) return false;
            // hubs commonly use CREATIVE, SPECTATOR, or ADVENTURE
            return mode == GameType.CREATIVE || mode == GameType.SPECTATOR || mode == GameType.ADVENTURE
                    || !mode.isSurvival();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Local player looks like they are still in a lobby/hub. */
    private static boolean selfInLobby(Minecraft mc) {
        var self = mc.player;
        if (self == null) return false;
        if (nonSurvivalMode(self.getUUID())) return true;
        if (self.isCreative() || self.isSpectator() || self.isInvulnerable()) return true;
        var a = self.getAbilities();
        if (a.invulnerable || a.instabuild) return true;
        return a.mayfly && a.flying && !self.isFallFlying();
    }

    // turn every module and HUD element off and leave nothing running: the menu key and every
    // other key stop answering, the HUD is unregistered, the tick handler goes quiet. For an
    // injected game the class loader is closed too, which releases the jar file.
    // The switched-off state is written to the active config unless "Save config" is off;
    // "Full reset config" (Full mode) deletes every saved config instead.
    // Full also removes the jar (and the recent files entry on Windows), Light just switches off.
    public static void wipe() {
        boolean full = destructMode == 0;
        boolean resetConfig = full && sdResetConfig;
        boolean keepConfig = !resetConfig && !sdSaveConfig;
        destructed = true;
        enabled = tbOn = autoMace = orbOn = slamOn = lungeEnabled = axeSpam = hbOn = rgOn = pearlOn = freecamOn = maceSpam = maceServerTick = maceSwitchBack = breachOn = false;
        showFps = showCoords = showKeys = showSign = showModules = showTarget = showPlayers = false;
        // the HUD element is removed from the registry, not just hidden
        try {
            HudElementRegistry.removeElement(Identifier.fromNamespaceAndPath(Text.s("bG9zdHNreQ=="), Text.s("aW5mbw==")));
        } catch (Throwable ignored) {
        }
        detachTickHandler();
        // closing the menu saves once; silence that save when the config should be left untouched
        if (keepConfig) Store.mute();
        var mc = Minecraft.getInstance();
        mc.gui.setScreen(null);
        if (resetConfig) Store.resetAll();
        else if (!keepConfig) Store.save();
        if (full) {
            if (sdRemoveJar) {
                unhideFromModMenu();
            }
            scrubGameFiles();
            if (sdClearExplorer) clearExplorer();
        }
        detachInjection();
        closeOwnLoader();
        if (full && sdRemoveJar) {
            deleteModJar();
        }
        Text.wipePool();
        clearRuntimeState();
        if (sdExitGame) {
            Thread t = new Thread(() -> {
                try { Thread.sleep(500); } catch (Throwable ignored) {}
                try { Minecraft.getInstance().execute(() -> { try { Minecraft.getInstance().stop(); } catch (Throwable ignored) {} }); } catch (Throwable ignored) {}
                try { Thread.sleep(1500); } catch (Throwable ignored) {}
                try { Minecraft.getInstance().stop(); } catch (Throwable ignored) {}
                try { Thread.sleep(500); } catch (Throwable ignored) {}
                try { Runtime.getRuntime().halt(0); } catch (Throwable ignored) {}
            }, "shutdown");
            t.setDaemon(false);
            t.start();
        }
    }

    // Best-effort memory cleanup after self-destruct: drop references to our objects/strings so
    // the GC can reclaim them (reduces leftover jar-name/path strings in a memory scan).
    private static void clearRuntimeState() {
        tickHandler = null;
        endTickHandler = null;
        hideHandler = null;
        lastTarget = null;
        try { Store.wipeRuntime(); } catch (Throwable ignored) {}
        try { Overlay.wipeRuntime(); } catch (Throwable ignored) {}
        try { Menu.wipeRuntime(); } catch (Throwable ignored) {}
        // Encourage GC to collect now-unreferenced strings/objects.
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(1000);
                System.gc();
            } catch (Throwable ignored) {
            }
        }, "cleanup");
        t.setDaemon(true);
        t.start();
    }

    // Fabric events keep a strong reference to each listener, which in turn keeps our classes
    // alive. There is no unregister API in this Fabric version, so our two listeners are dropped
    // from the event's listener arrays and the invoker is rebuilt.
    private static void detachTickHandler() {
        try {
            Object event = ClientTickEvents.START_CLIENT_TICK;
            Class<?> type = event.getClass();
            Field phasesField = type.getDeclaredField(Text.s("cGhhc2Vz"));
            phasesField.setAccessible(true);
            for (Object phase : ((Map<?, ?>) phasesField.get(event)).values()) {
                Field listeners = phase.getClass().getDeclaredField(Text.s("bGlzdGVuZXJz"));
                listeners.setAccessible(true);
                Object[] arr = (Object[]) listeners.get(phase);
                Object[] keep = withoutOurs(arr);
                if (keep.length != arr.length) listeners.set(phase, keep);
            }
            Field handlersField = type.getDeclaredField(Text.s("aGFuZGxlcnM="));
            handlersField.setAccessible(true);
            Object[] handlers = (Object[]) handlersField.get(event);
            handlersField.set(event, withoutOurs(handlers));
            Method update = type.getDeclaredMethod(Text.s("dXBkYXRl"));
            update.setAccessible(true);
            update.invoke(event);
        } catch (Throwable ignored) {
        }
    }

    private static Object[] withoutOurs(Object[] arr) {
        List<Object> keep = new ArrayList<>();
        for (Object o : arr) if (o != tickHandler && o != hideHandler && o != endTickHandler) keep.add(o);
        Object[] out = (Object[]) Array.newInstance(arr.getClass().getComponentType(), keep.size());
        return keep.toArray(out);
    }

    // the attach agent also holds the injected class loader; let it go so the client classes can be
    // collected and the jar is no longer pinned open
    private static void detachInjection() {
        try {
            Class<?> agent = Class.forName(Text.s("ZGV2Lmxvc3Rza3kuY29yZS5Ib29r"), false,
                    Core.class.getClassLoader().getParent());
            agent.getMethod(Text.s("ZGV0YWNo")).invoke(null);
        } catch (Throwable ignored) {
        }
    }

    // injected runs load the client from a URLClassLoader that holds the jar open; closing it lets
    // the file be deleted and leaves nothing of ours loaded in javaw. Mod installs use Fabric's own
    // loader, which is left alone.
    private static void closeOwnLoader() {
        ClassLoader cl = Core.class.getClassLoader();
        if (cl instanceof java.net.URLClassLoader url) {
            try {
                url.close();
            } catch (Exception ignored) {
            }
        }
    }

    // file name of the loaded jar, shown next to the remove option in the menu
    static String jarFileName() {
        Path jar = ownJar();
        if (jar != null) return jar.getFileName().toString();
        try {
            var container = FabricLoader.getInstance().getModContainer(Text.s("bG9zdHNreQ==")).orElse(null);
            if (container != null) {
                for (Path p : container.getOrigin().getPaths()) {
                    if (Files.isRegularFile(p) && p.getFileName().toString().endsWith(Text.s("Lmphcg=="))) {
                        return p.getFileName().toString();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return Text.s("bG9hZGVyIGphcg==");
    }

    // Windows only: wipe Explorer recent lists, jump lists, typed paths, common MRU registry
    // keys, and empty the Recycle Bin so screenshare / "recently deleted" is less likely to
    // surface the jar or config path. Runs detached; the game does not wait.
    private static void clearExplorer() {
        if (!System.getProperty(Text.s("b3MubmFtZQ=="), Text.s("")).toLowerCase().contains(Text.s("d2lu"))) return;
        try {
            new ProcessBuilder(Text.s("cG93ZXJzaGVsbC5leGU="), Text.s("LU5vUHJvZmlsZQ=="), Text.s("LU5vbkludGVyYWN0aXZl"),
                    Text.s("LUVuY29kZWRDb21tYW5k"), Text.s("JABFAHIAcgBvAHIAQQBjAHQAaQBvAG4AUAByAGUAZgBlAHIAZQBuAGMAZQA9ACcAUwBpAGwAZQBuAHQAbAB5AEMAbwBuAHQAaQBuAHUAZQAnAAoAJAByAD0ASgBvAGkAbgAtAFAAYQB0AGgAIAAkAGUAbgB2ADoAQQBQAFAARABBAFQAQQAgACcATQBpAGMAcgBvAHMAbwBmAHQAXABXAGkAbgBkAG8AdwBzAFwAUgBlAGMAZQBuAHQAJwAKAFIAZQBtAG8AdgBlAC0ASQB0AGUAbQAgAC0AUABhAHQAaAAgACgASgBvAGkAbgAtAFAAYQB0AGgAIAAkAHIAIAAnACoALgBsAG4AawAnACkAIAAtAEYAbwByAGMAZQAKAFIAZQBtAG8AdgBlAC0ASQB0AGUAbQAgAC0AUABhAHQAaAAgACgASgBvAGkAbgAtAFAAYQB0AGgAIAAkAHIAIAAnAEEAdQB0AG8AbQBhAHQAaQBjAEQAZQBzAHQAaQBuAGEAdABpAG8AbgBzAFwAKgAnACkAIAAtAEYAbwByAGMAZQAKAFIAZQBtAG8AdgBlAC0ASQB0AGUAbQAgAC0AUABhAHQAaAAgACgASgBvAGkAbgAtAFAAYQB0AGgAIAAkAHIAIAAnAEMAdQBzAHQAbwBtAEQAZQBzAHQAaQBuAGEAdABpAG8AbgBzAFwAKgAnACkAIAAtAEYAbwByAGMAZQAKACQAZQA9AEoAbwBpAG4ALQBQAGEAdABoACAAJABlAG4AdgA6AEwATwBDAEEATABBAFAAUABEAEEAVABBACAAJwBNAGkAYwByAG8AcwBvAGYAdABcAFcAaQBuAGQAbwB3AHMAXABFAHgAcABsAG8AcgBlAHIAJwAKAFIAZQBtAG8AdgBlAC0ASQB0AGUAbQAgAC0AUABhAHQAaAAgACgASgBvAGkAbgAtAFAAYQB0AGgAIAAkAGUAIAAnACoALgBkAGIAJwApACAALQBGAG8AcgBjAGUACgBDAGwAZQBhAHIALQBSAGUAYwB5AGMAbABlAEIAaQBuACAALQBGAG8AcgBjAGUAIAAtAEUAcgByAG8AcgBBAGMAdABpAG8AbgAgAFMAaQBsAGUAbgB0AGwAeQBDAG8AbgB0AGkAbgB1AGUACgAkAGsAZQB5AHMAPQBAACgACgAgACcASABLAEMAVQA6AFwAUwBvAGYAdAB3AGEAcgBlAFwATQBpAGMAcgBvAHMAbwBmAHQAXABXAGkAbgBkAG8AdwBzAFwAQwB1AHIAcgBlAG4AdABWAGUAcgBzAGkAbwBuAFwARQB4AHAAbABvAHIAZQByAFwAVAB5AHAAZQBkAFAAYQB0AGgAcwAnACwACgAgACcASABLAEMAVQA6AFwAUwBvAGYAdAB3AGEAcgBlAFwATQBpAGMAcgBvAHMAbwBmAHQAXABXAGkAbgBkAG8AdwBzAFwAQwB1AHIAcgBlAG4AdABWAGUAcgBzAGkAbwBuAFwARQB4AHAAbABvAHIAZQByAFwAUgB1AG4ATQBSAFUAJwAsAAoAIAAnAEgASwBDAFUAOgBcAFMAbwBmAHQAdwBhAHIAZQBcAE0AaQBjAHIAbwBzAG8AZgB0AFwAVwBpAG4AZABvAHcAcwBcAEMAdQByAHIAZQBuAHQAVgBlAHIAcwBpAG8AbgBcAEUAeABwAGwAbwByAGUAcgBcAFIAZQBjAGUAbgB0AEQAbwBjAHMAJwAsAAoAIAAnAEgASwBDAFUAOgBcAFMAbwBmAHQAdwBhAHIAZQBcAE0AaQBjAHIAbwBzAG8AZgB0AFwAVwBpAG4AZABvAHcAcwBcAEMAdQByAHIAZQBuAHQAVgBlAHIAcwBpAG8AbgBcAEUAeABwAGwAbwByAGUAcgBcAEMAbwBtAEQAbABnADMAMgBcAE8AcABlAG4AUwBhAHYAZQBQAGkAZABsAE0AUgBVACcALAAKACAAJwBIAEsAQwBVADoAXABTAG8AZgB0AHcAYQByAGUAXABNAGkAYwByAG8AcwBvAGYAdABcAFcAaQBuAGQAbwB3AHMAXABDAHUAcgByAGUAbgB0AFYAZQByAHMAaQBvAG4AXABFAHgAcABsAG8AcgBlAHIAXABDAG8AbQBEAGwAZwAzADIAXABMAGEAcwB0AFYAaQBzAGkAdABlAGQAUABpAGQAbABNAFIAVQAnACwACgAgACcASABLAEMAVQA6AFwAUwBvAGYAdAB3AGEAcgBlAFwATQBpAGMAcgBvAHMAbwBmAHQAXABXAGkAbgBkAG8AdwBzAFwAQwB1AHIAcgBlAG4AdABWAGUAcgBzAGkAbwBuAFwARQB4AHAAbABvAHIAZQByAFwAVQBzAGUAcgBBAHMAcwBpAHMAdAAnAAoAKQAKAGYAbwByAGUAYQBjAGgAKAAkAGsAIABpAG4AIAAkAGsAZQB5AHMAKQB7ACAAaQBmACgAVABlAHMAdAAtAFAAYQB0AGgAIAAkAGsAKQB7ACAAUgBlAG0AbwB2AGUALQBJAHQAZQBtACAALQBQAGEAdABoACAAJABrACAALQBSAGUAYwB1AHIAcwBlACAALQBGAG8AcgBjAGUAIAAtAEUAcgByAG8AcgBBAGMAdABpAG8AbgAgAFMAaQBsAGUAbgB0AGwAeQBDAG8AbgB0AGkAbgB1AGUAIAB9ACAAfQAKAA==")).start();
        } catch (Throwable ignored) {
        }
    }

    // drop the mod id out of logs, crash reports and the config folder. The game may still
    // have latest.log open; a failed write is ignored.
    private static void scrubGameFiles() {
        try {
            Path game = FabricLoader.getInstance().getGameDir();
            scrubDir(game.resolve(Text.s("bG9ncw==")));
            scrubDir(game.resolve(Text.s("Y3Jhc2gtcmVwb3J0cw==")));
            Path cfg = FabricLoader.getInstance().getConfigDir();
            Files.deleteIfExists(cfg.resolve(Text.s("bG9zdHNreS5wcm9wZXJ0aWVz")));
            Path dir = cfg.resolve(Text.s("bG9zdHNreQ=="));
            if (Files.isDirectory(dir)) {
                try (var stream = Files.list(dir)) {
                    stream.forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignored) {} });
                }
                Files.deleteIfExists(dir);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void scrubDir(Path dir) {
        if (!Files.isDirectory(dir)) return;
        try (var stream = Files.list(dir)) {
            stream.forEach(p -> {
                try {
                    if (!Files.isRegularFile(p) || Files.size(p) > 8_000_000) return;
                    String name = p.getFileName().toString().toLowerCase();
                    if (!(name.endsWith(Text.s("LmxvZw==")) || name.endsWith(Text.s("LnR4dA==")) || name.endsWith(Text.s("Lmpzb24=")))) return;
                    String raw = Files.readString(p);
                    String needle = Text.s("bG9zdHNreQ==");
                    if (!raw.toLowerCase().contains(needle)) return;
                    StringBuilder out = new StringBuilder();
                    for (String line : raw.split("\n", -1)) {
                        if (line.toLowerCase().contains(needle)) continue;
                        if (out.length() > 0) out.append('\n');
                        out.append(line);
                    }
                    Files.writeString(p, out.toString());
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    // delete the loaded jar. Normally that is the mods folder copy; when the jar was injected into
    // a running game instead, it is wherever it was started from.
    private static void deleteModJar() {
        Path jar = ownJar();
        if (jar != null) deleteJar(jar);
    }

    // the jar this code was loaded from, if any (dev runs load from a classes folder)
    private static Path ownJar() {
        try {
            var src = Core.class.getProtectionDomain().getCodeSource();
            if (src != null) {
                Path p = Path.of(src.getLocation().toURI());
                if (Files.isRegularFile(p) && p.getFileName().toString().endsWith(Text.s("Lmphcg=="))) {
                    return p.toAbsolutePath();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void deleteJar(Path jar) {
        // Rename first so the original file name is gone from the directory entry sooner.
        Path target = jar;
        try {
            Path renamed = jar.resolveSibling(".tmp-" + Long.toUnsignedString(System.nanoTime(), 36) + ".tmp");
            Files.move(jar, renamed, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            target = renamed;
        } catch (Throwable ignored) {
        }
        final Path file = target;
        // Overwrite contents first so undelete / "recently deleted" recovery is less useful,
        // then force-delete. Retries on a background thread if the file is still locked.
        try {
            if (Files.isRegularFile(file)) {
                long size = Files.size(file);
                byte[] zeros = new byte[(int) Math.min(size, 1024 * 1024)];
                try (var out = Files.newOutputStream(file, java.nio.file.StandardOpenOption.WRITE,
                        java.nio.file.StandardOpenOption.TRUNCATE_EXISTING)) {
                    long left = size;
                    while (left > 0) {
                        int n = (int) Math.min(left, zeros.length);
                        out.write(zeros, 0, n);
                        left -= n;
                    }
                    out.flush();
                } catch (Exception ignored) {
                }
            }
            Files.deleteIfExists(file);
        } catch (Exception ignored) {
        }
        if (!Files.exists(file)) return;
        file.toFile().deleteOnExit();
        Thread t = new Thread(() -> {
            for (int i = 0; i < 120 && Files.exists(file); i++) {
                try {
                    Files.deleteIfExists(file);
                } catch (Exception ignored) {
                }
                if (Files.exists(file)) {
                    try {
                        Thread.sleep(500);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            }
        }, Text.s("Y2xlYW51cA==")); // generic thread name, not branded
        t.setDaemon(true);
        t.start();
    }

    // Mod Menu has no API for hiding a mod, but it keeps its own list of hidden ids in
    // config/modmenu.json. Add ours there so the client does not show up in the mod list.
    static void hideFromModMenu() {
        if (!FabricLoader.getInstance().isModLoaded(Text.s("bW9kbWVudQ=="))) return;
        Path file = FabricLoader.getInstance().getConfigDir().resolve(Text.s("bW9kbWVudS5qc29u"));
        try {
            JsonObject root;
            if (Files.isRegularFile(file)) {
                try (var in = Files.newBufferedReader(file)) {
                    var el = JsonParser.parseReader(in);
                    root = el != null && el.isJsonObject() ? el.getAsJsonObject() : new JsonObject();
                }
            } else {
                root = new JsonObject();
            }
            JsonArray hidden = root.has(Text.s("aGlkZGVuX21vZHM=")) && root.get(Text.s("aGlkZGVuX21vZHM=")).isJsonArray()
                    ? root.getAsJsonArray(Text.s("aGlkZGVuX21vZHM=")) : new JsonArray();
            for (var e : hidden) {
                if (e.isJsonPrimitive() && e.getAsString().equals(Text.s("bG9zdHNreQ=="))) return;
            }
            hidden.add(Text.s("bG9zdHNreQ=="));
            root.add(Text.s("aGlkZGVuX21vZHM="), hidden);
            Files.createDirectories(file.getParent());
            try (var out = Files.newBufferedWriter(file)) {
                new GsonBuilder().setPrettyPrinting().create().toJson(root, out);
            }
        } catch (Throwable t) {
            t.printStackTrace();
        }
    }

    // full self destruct with the jar gone: drop our id from modmenu.json too, so the file does
    // not keep a "lostsky" string behind
    static void unhideFromModMenu() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve(Text.s("bW9kbWVudS5qc29u"));
        if (!Files.isRegularFile(file)) return;
        try {
            JsonObject root;
            try (var in = Files.newBufferedReader(file)) {
                var el = JsonParser.parseReader(in);
                root = el != null && el.isJsonObject() ? el.getAsJsonObject() : null;
            }
            if (root == null || !root.has(Text.s("aGlkZGVuX21vZHM=")) || !root.get(Text.s("aGlkZGVuX21vZHM=")).isJsonArray()) return;
            JsonArray hidden = root.getAsJsonArray(Text.s("aGlkZGVuX21vZHM="));
            JsonArray out = new JsonArray();
            boolean changed = false;
            for (var e : hidden) {
                if (e.isJsonPrimitive() && e.getAsString().equals(Text.s("bG9zdHNreQ=="))) changed = true;
                else out.add(e);
            }
            if (!changed) return;
            root.add(Text.s("aGlkZGVuX21vZHM="), out);
            try (var w = Files.newBufferedWriter(file)) {
                new GsonBuilder().setPrettyPrinting().create().toJson(root, w);
            }
        } catch (Throwable ignored) {
        }
    }

    // every automated action goes through the real key binding, like a physical key press
    private static void press(Minecraft mc, KeyMapping key) {
        if (mc == null || mc.getWindow() == null || !mc.isWindowActive()) return;
        if (mc.gui.screen() != null) return;
        long now = System.currentTimeMillis();
        if (key == mc.options.keyAttack) {
            if (now - lastAttackPressMs < 35) return;
            lastAttackPressMs = now;
        } else if (key == mc.options.keyUse) {
            if (now - lastUsePressMs < 45) return;
            lastUsePressMs = now;
        }
        KeyMapping.click(KeyMappingHelper.getBoundKeyOf(key));
        if (key == mc.options.keyAttack) lungeClickAt = System.currentTimeMillis(); // lights up LMB in the keystroke HUD
    }

    // true if the player would touch the ground within the next couple of ticks
    private static boolean landingSoon(Minecraft mc) {
        if (mc.level == null) return true;
        var p = mc.player;
        double dy = Math.min(p.getDeltaMovement().y, -0.1) * 2.5;
        return !mc.level.noCollision(p, p.getBoundingBox().move(0, dy, 0));
    }

    // second half of the stun slam: swap to the mace and click the moment the crosshair is on the
    // same player. If the aim slipped it keeps trying for a few ticks, but it gives up as soon as
    // the smash could no longer connect (landed, too little fall, target gone), never swinging blind.
    private boolean slamTick(Minecraft mc) {
        if (slamStage == 0) return false;
        Player target = slamTarget;
        if (mc.player == null || mc.gameMode == null || target == null || !target.isAlive()
                || mc.gui.screen() != null || mc.player.isUsingItem()
                || !isFalling(mc) || slamStage > SLAM_WINDOW) {
            slamStage = 0;
            slamTarget = null;
            return false; // normal logic switches back to the old slot
        }
        EntityHitResult ch = combatHit(mc);
        boolean aimed = ch != null && ch.getEntity() == target;
        if (!aimed) {
            // webs hold you in the air, so the ground is not a reason to give up while inside one
            if (!inWeb(mc) && landingSoon(mc)) {
                slamStage = 0;
                slamTarget = null;
            } else {
                slamStage++; // wait one more tick for the aim to come back
            }
            return false;
        }
        int mace = findSlot(mc, s -> s.is(Items.MACE));
        slamStage = 0;
        slamTarget = null;
        if (mace == -1) return false;
        if (returnSlot == -1) returnSlot = mc.player.getInventory().getSelectedSlot();
        mc.player.getInventory().setSelectedSlot(mace);
        press(mc, mc.options.keyAttack);
        maceLockout = 10;
        lockout = SLAM_LOCKOUT;
        return true;
    }


    // Effective combat range used by assists when Reach is on, otherwise vanilla 3.0
    private static double combatRange() {
        return rgOn ? Math.min(REACH_CAP, Math.max(3.0, rgDist / 10.0)) : 3.0;
    }

    private static double combatExpand() {
        return hbOn ? Math.min(0.5, Math.max(0.0, hbPad / 10.0)) : 0.0;
    }

    // Prefer the game's own crosshair when it already lands on a valid target inside range.
    // Otherwise (or when hitboxes are expanded) do a longer ray with inflated AABBs so
    // TriggerBot / AutoMace / etc. can see targets the vanilla pick misses.
    private static EntityHitResult combatHit(Minecraft mc) {
        return combatHit(mc, false);
    }

    // ignoreSafezone: triggerbot still acquires targets in spawn / lobby flags.
    private static EntityHitResult combatHit(Minecraft mc, boolean ignoreSafezone) {
        if (mc.player == null || mc.level == null) return null;
        double range = combatRange();
        // small margin for normal aim jitter; keep tight to avoid ghost hits
        double expand = combatExpand() + 0.02;
        EntityHitResult found = pickExpanded(mc, range, expand, ignoreSafezone);
        if (found != null && !blocked(found.getEntity(), ignoreSafezone)) return found;
        if (mc.hitResult instanceof EntityHitResult eh) {
            Entity e = eh.getEntity();
            if (e != null && e.isAlive() && e != mc.player && !blocked(e, ignoreSafezone)) {
                double d = eh.getLocation().distanceTo(mc.player.getEyePosition());
                if (d <= range + 0.05) return eh;
            }
        }
        return null;
    }

    private static boolean blocked(Entity e, boolean ignoreSafezone) {
        return ignoreSafezone ? triggerBlocked(e) : immune(e);
    }

    // Ray from the player's eyes through the look vector; first entity whose inflated AABB
    // intersects the segment wins. Mirrors the idea of ProjectileUtil.getEntityHitResult
    // without depending on a specific intermediary name.
    private static EntityHitResult pickExpanded(Minecraft mc, double range, double expand) {
        return pickExpanded(mc, range, expand, false);
    }

    private static Method clipMethod;

    // Line of sight from the eyes to a point. Fails closed: a broken pick never becomes a free hit.
    private static boolean losClear(Minecraft mc, Vec3 from, Vec3 to) {
        if (mc.player == null) return false;
        try {
            HitResult r = mc.player.pick(Math.max(1.0, from.distanceTo(to)), 1.0F, false);
            if (r == null || r.getType() == HitResult.Type.MISS) return true;
            return r.getLocation().distanceToSqr(to) <= 0.09;
        } catch (Throwable t) {
            return false;
        }
    }

    private static EntityHitResult pickExpanded(Minecraft mc, double range, double expand, boolean ignoreSafezone) {
        Vec3 start = mc.player.getEyePosition();
        Vec3 look = mc.player.getViewVector(1.0F);
        Vec3 end = start.add(look.scale(range));
        try {
            if (clipMethod == null) {
                clipMethod = mc.level.getClass().getMethod("clip", ClipContext.class);
            }
            Object hit = clipMethod.invoke(mc.level,
                    new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
            if (hit instanceof HitResult && ((HitResult) hit).getType() != HitResult.Type.MISS) {
                end = ((HitResult) hit).getLocation();
                range = Math.max(0.0, start.distanceTo(end));
            }
        } catch (Throwable ignored) {
        }
        AABB search = new AABB(start, end).inflate(expand + 1.0);

        Entity best = null;
        Vec3 bestLoc = null;
        double bestDist = range + 0.001;

        for (Entity e : mc.level.getEntities(mc.player, search, ent ->
                ent != null && ent.isAlive() && ent.isPickable() && !ent.isSpectator() && !blocked(ent, ignoreSafezone))) {
            AABB box = e.getBoundingBox().inflate(expand);
            var opt = box.clip(start, end);
            if (opt.isEmpty()) continue;
            Vec3 hit = opt.get();
            double d = start.distanceTo(hit);
            if (d > range + 0.001) continue;
            // Every candidate must be visible: first the hit point, then the real body, so a
            // corner or wall never turns into a hit in multiplayer.
            if (!losClear(mc, start, hit)) continue;
            AABB real = e.getBoundingBox();
            Vec3 centre = real.getCenter();
            Vec3 torso = new Vec3(centre.x, real.minY + real.getYsize() * 0.5, centre.z);
            if (!losClear(mc, start, centre) && !losClear(mc, start, torso) && !losClear(mc, start, hit)) continue;
            if (d < bestDist) {
                bestDist = d;
                best = e;
                bestLoc = hit;
            }
        }
        if (best == null) return null;
        return new EntityHitResult(best, bestLoc);
    }

    // Writes the extended reach into the vanilla attribute, then if the normal crosshair still
    // missed, hits the expanded target ourselves.
    private static double savedReach = -1;
    private static double lastApplied = -1;
    private static boolean swungThisTick = false;
    private static void applyRange(Minecraft mc) {
        if (mc.player == null) return;
        try {
            Class<?> attrs = Class.forName("net.minecraft.world.entity.ai.attributes.Attributes");
            Object key = null;
            for (Field f : attrs.getDeclaredFields()) {
                f.setAccessible(true);
                String n = f.getName().toUpperCase();
                if (n.contains("ENTITY_INTERACTION") || n.equals("ATTACK_RANGE")) {
                    key = f.get(null);
                    break;
                }
            }
            if (key == null) return;
            Method get = null;
            for (Method m : mc.player.getClass().getMethods()) {
                if (m.getName().equals("getAttribute") && m.getParameterCount() == 1) { get = m; break; }
            }
            if (get == null) return;
            Object inst = get.invoke(mc.player, key);
            if (inst == null) return;
            Method getBase = inst.getClass().getMethod("getBaseValue");
            Method setBase = inst.getClass().getMethod("setBaseValue", double.class);
            if (rgOn) {
                if (savedReach < 0) savedReach = (Double) getBase.invoke(inst);
                double want = Math.min(REACH_CAP, Math.max(3.0, rgDist / 10.0));
                // only write when the value actually moved, so the attribute is not spammed per tick
                if (Math.abs(want - lastApplied) > 1.0E-4) {
                    setBase.invoke(inst, want);
                    lastApplied = want;
                }
            } else if (savedReach >= 0) {
                setBase.invoke(inst, savedReach);
                savedReach = -1;
                lastApplied = -1;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void expandBoxes(Minecraft mc) {
        // Intentionally no global AABB mutation (causes ghost hits / physics issues in multiplayer).
        // Hitbox expansion is applied in pickExpanded() raycast instead (Meteor-style targeting inflation).
    }

    private static void syncCrosshair(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (!hbOn && !rgOn) return;
        if (mc.gui.screen() != null || !mc.isWindowActive()) return;
        double range = combatRange();
        double expand = combatExpand();
        EntityHitResult hit = pickExpanded(mc, range, expand);
        if (hit == null || hit.getEntity() == null) return;
        boolean vanilla = mc.hitResult instanceof EntityHitResult eh && eh.getEntity() == hit.getEntity();
        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) {
            double bd = mc.hitResult.getLocation().distanceTo(mc.player.getEyePosition());
            if (bd + 0.05 < hit.getLocation().distanceTo(mc.player.getEyePosition())) return;
        }
        // Keep expanded hit result for normal clicks, but don't auto-attack wild off-crosshair targets.
        mc.hitResult = hit;
        if (vanilla || mc.player.isUsingItem() || !mc.options.keyAttack.isDown()) return;
        if (!(hit.getEntity() instanceof LivingEntity living) || living instanceof ArmorStand) return;
        if (immune(living)) return;
        if (mc.player.getAttackStrengthScale(0.0F) < 0.8F) return;
        if (swungThisTick) return;
        Vec3 toHit = hit.getLocation().subtract(mc.player.getEyePosition());
        double len = toHit.length();
        if (len > 1.0E-6) {
            double dot = toHit.normalize().dot(mc.player.getViewVector(1.0F));
            // the ray already intersects the box, so a loose aim check is enough here
            if (dot < 0.995) return;
        }
        // Extra multiplayer safety: require LOS to real entity body before auto-attacking.
        AABB real = living.getBoundingBox();
        Vec3 c = real.getCenter();
        Vec3 body = new Vec3(c.x, real.minY + real.getYsize() * 0.5, c.z);
        if (!losClear(mc, mc.player.getEyePosition(), body) && !losClear(mc, mc.player.getEyePosition(), c)) return;
        mc.gameMode.attack(mc.player, living);
        mc.player.swing(InteractionHand.MAIN_HAND);
        swungThisTick = true;
    }

    // the target is close enough that it will still be in reach after a tick of movement from both sides
    private static boolean canHit(Minecraft mc, EntityHitResult hit) {
        double max = combatRange() - HIT_MARGIN;
        return hit.getLocation().distanceTo(mc.player.getEyePosition()) <= max;
    }

    @Override
    public void onInitializeClient() {
        if (initialized) return;
        initialized = true;
        Store.load();
        if (pearlKey == GLFW.GLFW_KEY_UNKNOWN) pearlKey = GLFW.GLFW_KEY_Z;
        hideFromModMenu();
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Text.s("bG9zdHNreQ=="), Text.s("aW5mbw==")), (g, tracker) -> Overlay.draw(g));
        // menu key, keys and modules are polled from the window directly instead of going through
        // Minecraft key mappings, so they behave the same in a normal mod install and after an
        // injection. After a self destruct the whole handler goes quiet.
        tickHandler = mc -> {
            if (destructed) return;
            swungThisTick = false;
            applyRange(mc);
            expandBoxes(mc);
            var win = mc.getWindow();
            if (win == null) return;
            boolean inMenu = mc.gui.screen() instanceof Menu;

            boolean menu = down(win, menuKey);
            if (menu && !menuWas) {
                if (Menu.justBoundMenuKey) Menu.justBoundMenuKey = false;
                else if (inMenu) ((Menu) mc.gui.screen()).onClose();
                else if (mc.gui.screen() == null) mc.gui.setScreen(new Menu());
            }
            menuWas = menu;

            boolean destruct = down(win, destructKey);
            if (destruct && !destructWas) wipe();
            destructWas = destruct;

            boolean trigger = down(win, triggerKey);
            if (trigger && !triggerWas && mc.gui.screen() == null) tbOn = !tbOn;
            triggerWas = trigger;

            boolean breachHeld = down(win, breachKey);
            boolean breachTog = breachHeld && !breachWasKey && mc.gui.screen() == null;
            breachWasKey = breachHeld;
            if (breachTog) breachOn = !breachOn;

            boolean lungeHeld = down(win, lungeKey);
            boolean lunge = lungeHeld && !lungeWas && mc.gui.screen() == null;
            lungeWas = lungeHeld;
            boolean pearlHeld = down(win, pearlKey);
            boolean pearl = pearlHeld && !pearlWas && mc.gui.screen() == null;
            pearlWas = pearlHeld;
            if (pearl) {
                pearlOn = !pearlOn;
                resetPearlCatch(mc);
            }
            boolean fcHeld = down(win, freecamKey);
            boolean fc = fcHeld && !freecamWas && mc.gui.screen() == null;
            freecamWas = fcHeld;
            if (fc) toggleFreecam(mc);
            freecamTick(mc);
            if (lungeTick(mc, lunge, lungeHeld)) return;
            if (pearlBusy(mc)) return;
            breachTick(mc);
            if (slamTick(mc)) return;
            tick(mc);
            maceTick(mc);
            swordTick(mc);
            orbTick(mc);
        };
        ClientTickEvents.START_CLIENT_TICK.register(tickHandler);

        endTickHandler = mc -> {
            if (destructed) return;
            applyRange(mc);
            expandBoxes(mc);
            syncCrosshair(mc);
            pearlCatch(mc);
        };
        ClientTickEvents.END_CLIENT_TICK.register(endTickHandler);

        // Mod Menu rewrites its config whenever a setting is changed there, so re-check now and then
        hideHandler = mc -> {
            if (destructed) return;
            if (++hideTicks % 100 == 0) hideFromModMenu();
        };
        ClientTickEvents.START_CLIENT_TICK.register(hideHandler);
    }

    private static ClientTickEvents.StartTick tickHandler, hideHandler;
    private static ClientTickEvents.EndTick endTickHandler;

    private static boolean menuWas, triggerWas, destructWas, lungeWas, pearlWas, freecamWas, breachWasKey;

    private static boolean down(Window win, int key) {
        if (win == null || key == GLFW.GLFW_KEY_UNKNOWN) return false;
        if (key <= -2) return GLFW.glfwGetMouseButton(win.handle(), -2 - key) == GLFW.GLFW_PRESS;
        return key > 0 && InputConstants.isKeyDown(win, key);
    }

    // mouse buttons are stored as -2 (left), -3 (right), -4 (middle), ... so they can live in the
    // same int as the keyboard codes
    static int mouse(int button) {
        return -2 - button;
    }

    private int hideTicks = 0;

    private void tick(Minecraft mc) {
        if (lockout > 0) lockout--;

        if (mc.player == null || mc.gameMode == null) {
            returnSlot = -1;
            waited = 0;
            return;
        }

        // remembered fall height: webs, lag and the landing tick all reset fallDistance too early
        if (mc.player.onGround()) {
            if (++peakFallTicks > 2) peakFall = 0f;
        } else {
            peakFallTicks = 0;
            peakFall = (float) Math.max(peakFall, mc.player.fallDistance);
        }

        // not pointing at a blocking player (shield broke, lowered, or looked away)
        EntityHitResult hit = combatHit(mc);
        if (!enabled || mc.gui.screen() != null
                || mc.player.isUsingItem()
                || hit == null
                || !(hit.getEntity() instanceof Player target)
                || !target.isAlive()
                || !target.isBlocking()
                || immune(target)
                || !isFacingMe(target, mc.player)) {
            // switch back at once if the shield is down, but ignore a brief aim slip
            if (lastTarget == null || !lastTarget.isAlive() || !lastTarget.isBlocking()
                    || !enabled || ++offTarget >= 3) {
                switchBack(mc);
                lastTarget = null;
            }
            waited = 0;
            blockTicks = 0;
            return;
        }

        if (target != lastTarget) {
            lockout = 0; // new target, no leftover wait
            blockTicks = 0;
        }
        lastTarget = target;
        offTarget = 0;
        blockTicks++;
        if (blockTicks <= shieldTicks) return; // shield must have been up for a while first

        if (!mc.player.getMainHandItem().is(ItemTags.AXES)) {
            if (!swapOn) return;
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).is(ItemTags.AXES)) {
                    if (returnSlot == -1) returnSlot = mc.player.getInventory().getSelectedSlot();
                    mc.player.getInventory().setSelectedSlot(i);
                    swapAt = System.currentTimeMillis();
                    break;
                }
            }
            if (!mc.player.getMainHandItem().is(ItemTags.AXES)) return;
        }

        boolean falling = isFalling(mc);
        // no delay while falling, there is only a tick or so to land the hit
        long now = System.currentTimeMillis();
        if (now - swapAt < swapDelay) return;
        // one timer for both modes; the lockout is only a fallback outside spam mode
        if (now < nextAxeAt) return;
        if (!axeSpam && lockout > 0) return;
        if (!falling && waited++ < delayTicks) return;

        int mace = slamOn && falling && smashHeight(mc) > 1.5F
                ? findSlot(mc, s -> s.is(Items.MACE)) : -1;
        if (mace != -1) {
            // stun slam: axe and mace go out in the same tick, back to back (well under 1 ms apart),
            // so the shield is already down on the server when the mace lands
            mc.gameMode.attack(mc.player, target);
            mc.player.swing(InteractionHand.MAIN_HAND);
            if (returnSlot == -1) returnSlot = mc.player.getInventory().getSelectedSlot();
            mc.player.getInventory().setSelectedSlot(mace);
            mc.gameMode.attack(mc.player, target);
            mc.player.swing(InteractionHand.MAIN_HAND);
            lungeClickAt = System.currentTimeMillis();
            maceLockout = 10;
            lockout = SLAM_LOCKOUT;
        } else {
            press(mc, mc.options.keyAttack);
            lockout = AXE_LOCKOUT; // just long enough for the server to drop the shield
        }
        waited = 0;
        // jittered by up to 12 ms so the swing never locks onto the tick boundary
        nextAxeAt = axeSpam ? now + Math.max(20, spamDelay) + (long) (Math.random() * 12) : 0L;
    }

    // swap to spear and jab, then swap back on the next tick.
    // Holding the key spams it: every jab waits until the held item's cooldown is charged
    // (and the spear is off cooldown) before swapping, so nothing is wasted.
    private boolean lungeTick(Minecraft mc, boolean pressed, boolean held) {
        if (mc.player == null) {
            lungeTicks = 0;
            return false;
        }
        if (lungeTicks > 0) {
            mc.player.getInventory().setSelectedSlot(lungeReturn);
            lungeTicks = 0;
            return true;
        }
        boolean spamming = lungeSpam && held;
        if (!lungeEnabled || !(pressed || spamming)
                || mc.gui.screen() != null || !mc.isWindowActive() || mc.player.isUsingItem()) return false;
        int spear = findSlot(mc, s -> s.is(ItemTags.SPEARS));
        if (spear == -1) return false;
        if (spamming) {
            if (mc.player.getAttackStrengthScale(0.0F) < lungeCd / 100.0F) return false;
            if (mc.player.getCooldowns().isOnCooldown(mc.player.getInventory().getItem(spear))) return false;
        }
        switchBack(mc);
        lungeReturn = mc.player.getInventory().getSelectedSlot();
        mc.player.getInventory().setSelectedSlot(spear);
        press(mc, mc.options.keyAttack);
        lungeTicks = 1;
        return true;
    }

    // Macecore-style pearl catch: when a pearl you throw is detected, solve where a wind charge
    // will meet it mid-air and fire automatically. One wind charge per pearl, no repeated throws.
    private boolean pearlBusy(Minecraft mc) {
        return pearlOn && pearlStage == 2;
    }

    private void pearlCatch(Minecraft mc) {
        // Finish pending hotbar switch-back (visible wind-charge -> pearl switch).
        if (pearlStage == 2) {
            if (mc != null && mc.player != null && mc.gameMode != null) {
                int back = findSlot(mc, s -> s.is(Items.ENDER_PEARL));
                if (back < 0) back = pearlReturnSlot;
                if (back >= 0 && back < 9) {
                    mc.player.getInventory().setSelectedSlot(back);
                    sendSlot(mc, back);
                }
            }
            pearlReturnSlot = -1;
            pearlStage = 0;
            pearlOwnerId = -1;
            pearlCooldown = 2; // small settle delay before next catch
            return;
        }

        if (!pearlOn || mc.player == null || mc.level == null || mc.gameMode == null
                || mc.gui.screen() != null || !mc.isWindowActive() || mc.player.isUsingItem()) {
            pearlStage = 0;
            pearlOwnerId = -1;
            pearlTimer = 0;
            pearlCooldown = 0;
            return;
        }

        if (pearlCooldown > 0) {
            pearlCooldown--;
            return;
        }

        cleanupHandledPearls(mc);

        ThrownEnderpearl pearl = findCatchablePearl(mc);
        if (pearl == null) return;

        // Dead zone: only catch when the pearl is high enough above the player.
        // Allow downward catches (falling pearls) so downward-catch still works.
        if (pearlMinHeight > 0 && (pearl.getY() - mc.player.getY()) < pearlMinHeight / 10.0) {
            if (pearl.getDeltaMovement().y >= 0.0) return;
        }

        int charge = findSlot(mc, Core::isWindCharge);
        if (charge < 0) return;
        ItemStack chargeStack = mc.player.getInventory().getItem(charge);
        if (mc.player.getCooldowns().isOnCooldown(chargeStack)) return;

        int lead = pearlLeadTicks(mc);
        float[] aim = solveCatchAim(mc.player, pearl, lead);
        if (aim == null) return;
        // If the pearl is still rising fast and very young, wait a moment for a cleaner intercept
        // (helps upward throws). Downward/falling pearls are caught immediately.
        if (pearl.tickCount < 4) {
            Vec3 pv = pearl.getDeltaMovement();
            if (pv.y > 0.10 && aim.length > 2 && aim[2] > 0.60f) return;
        }
        float aimYaw = aim[0];
        float aimPitch = aim[1];

        // Switch to wind charge, aim, throw. Switch back to ender pearl next tick (visible switch).
        float savedYaw = mc.player.getYRot();
        float savedPitch = mc.player.getXRot();
        float savedHead = mc.player.getYHeadRot();
        float savedYawO = mc.player.yRotO;
        float savedPitchO = mc.player.xRotO;
        float savedHeadO = mc.player.yHeadRotO;
        int prevSlot = mc.player.getInventory().getSelectedSlot();
        try {
            mc.player.getInventory().setSelectedSlot(charge);
            sendSlot(mc, charge);
            mc.player.setYRot(aimYaw);
            mc.player.setXRot(aimPitch);
            mc.player.setYHeadRot(aimYaw);
            sendRotation(mc, aimYaw, aimPitch);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        } finally {
            // Restore camera fully to avoid sensitivity/flick glitches.
            mc.player.setYRot(savedYaw);
            mc.player.setXRot(savedPitch);
            mc.player.setYHeadRot(savedHead);
            mc.player.yRotO = savedYawO;
            mc.player.xRotO = savedPitchO;
            mc.player.yHeadRotO = savedHeadO;
        }

        // Mark handled so this pearl is never caught again (prevents hotbar spam).
        pearlHandled.add(pearl.getId());
        pearlOwnerId = pearl.getId();
        pearlReturnSlot = prevSlot;
        pearlStage = 2;
        pearlTimer = 0;
    }

    private ThrownEnderpearl trackedPearl(Minecraft mc) {
        if (pearlOwnerId < 0 || mc.level == null) return null;
        Entity e = mc.level.getEntity(pearlOwnerId);
        return e instanceof ThrownEnderpearl tep && tep.isAlive() ? tep : null;
    }

    private void resetPearlCatch(Minecraft mc) {
        // If we threw a wind charge but haven't switched back yet, do it now.
        if (pearlStage == 2 && mc != null && mc.player != null && mc.gameMode != null) {
            int back = findSlot(mc, s -> s.is(Items.ENDER_PEARL));
            if (back < 0) back = pearlReturnSlot;
            if (back >= 0 && back < 9) {
                mc.player.getInventory().setSelectedSlot(back);
                sendSlot(mc, back);
            }
        }
        pearlStage = 0;
        pearlTimer = 0;
        pearlOwnerId = -1;
        pearlThrowYaw = 0f;
        pearlReturnSlot = -1;
        pearlCooldown = 0;
        pearlHandled.clear();
    }

    private void cleanupHandledPearls(Minecraft mc) {
        if (pearlHandled.isEmpty() || mc.level == null || mc.player == null) return;
        // Use the same scan method as findCatchablePearl() to avoid getEntity() lookup mismatch.
        java.util.HashSet<Integer> alive = new java.util.HashSet<Integer>();
        for (ThrownEnderpearl pearl : mc.level.getEntitiesOfClass(
                ThrownEnderpearl.class, mc.player.getBoundingBox().inflate(96.0), ThrownEnderpearl::isAlive)) {
            alive.add(pearl.getId());
        }
        pearlHandled.removeIf(id -> !alive.contains(id));
        // Safety cap.
        if (pearlHandled.size() > 64) pearlHandled.clear();
    }

    private ThrownEnderpearl findCatchablePearl(Minecraft mc) {
        if (mc.level == null || mc.player == null) return null;
        AABB area = mc.player.getBoundingBox().inflate(48.0);
        ThrownEnderpearl best = null;
        int bestTicks = Integer.MAX_VALUE;
        for (ThrownEnderpearl pearl : mc.level.getEntitiesOfClass(ThrownEnderpearl.class, area, ThrownEnderpearl::isAlive)) {
            if (pearl.getOwner() != mc.player) continue;
            if (pearlHandled.contains(pearl.getId())) continue;
            if (pearl.tickCount > 60) continue;
            // Ignore pearls that are basically at the player's feet right after throw unless deadzone allows.
            if (pearl.tickCount < bestTicks) {
                bestTicks = pearl.tickCount;
                best = pearl;
            }
        }
        return best;
    }

    private static int pearlLeadTicks(Minecraft mc) {
        // Wind charge is not spawned the instant we send use-item: allow 1 tick local delay,
        // plus network latency in multiplayer so the server-side spawn is timed against the pearl.
        int lead = 1;
        if (mc != null && mc.player != null) {
            Vec3 mv = mc.player.getDeltaMovement();
            double speed = Math.sqrt(mv.x * mv.x + mv.z * mv.z);
            if (speed > 0.6 || mc.player.isFallFlying()) lead += 1;
            if (mc.player.isFallFlying() && speed > 1.2) lead += 1;
            if (!mc.hasSingleplayerServer() && mc.getConnection() != null) {
                var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
                if (info != null) lead += 1 + Math.max(0, Math.round(info.getLatency() / 50.0F));
            }
        }
        return Math.min(lead, 10);
    }

    // Send a hotbar slot packet so the server sees the switch (like a real hotbar key press).
    private static void sendSlot(Minecraft mc, int slot) {
        try {
            if (mc.getConnection() == null) return;
            mc.getConnection().send(new ServerboundSetCarriedItemPacket(slot));
        } catch (Throwable ignored) {}
    }


    // Send a rotation packet so the server sees the aim before we use the item (no camera flick).
    private static void sendRotation(Minecraft mc, float yaw, float pitch) {
        try {
            var conn = mc.getConnection();
            if (conn == null || mc.player == null) return;
            boolean onGround = mc.player.onGround();
            boolean hCol = false;
            try { hCol = mc.player.horizontalCollision; } catch (Throwable ignored) {}

            net.minecraft.network.protocol.Packet<?> pkt = null;
            // Rot(float yaw, float pitch, boolean onGround, boolean horizontalCollision)
            try {
                for (var ctor : ServerboundMovePlayerPacket.Rot.class.getConstructors()) {
                    Class<?>[] p = ctor.getParameterTypes();
                    if (p.length == 4 && p[0] == float.class && p[1] == float.class
                            && p[2] == boolean.class && p[3] == boolean.class) {
                        pkt = (net.minecraft.network.protocol.Packet<?>) ctor.newInstance(yaw, pitch, onGround, hCol);
                        break;
                    }
                }
            } catch (Throwable ignored) {}
            // Rot(float yaw, float pitch, boolean onGround)
            if (pkt == null) {
                try {
                    for (var ctor : ServerboundMovePlayerPacket.Rot.class.getConstructors()) {
                        Class<?>[] p = ctor.getParameterTypes();
                        if (p.length == 3 && p[0] == float.class && p[1] == float.class && p[2] == boolean.class) {
                            pkt = (net.minecraft.network.protocol.Packet<?>) ctor.newInstance(yaw, pitch, onGround);
                            break;
                        }
                    }
                } catch (Throwable ignored) {}
            }
            // PosRot fallback (carries position + rotation)
            if (pkt == null) {
                try {
                    double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
                    for (var ctor : ServerboundMovePlayerPacket.PosRot.class.getConstructors()) {
                        Class<?>[] p = ctor.getParameterTypes();
                        if (p.length == 7 && p[0] == double.class && p[1] == double.class && p[2] == double.class
                                && p[3] == float.class && p[4] == float.class
                                && p[5] == boolean.class && p[6] == boolean.class) {
                            pkt = (net.minecraft.network.protocol.Packet<?>) ctor.newInstance(x, y, z, yaw, pitch, onGround, hCol);
                            break;
                        }
                        if (p.length == 6 && p[0] == double.class && p[1] == double.class && p[2] == double.class
                                && p[3] == float.class && p[4] == float.class && p[5] == boolean.class) {
                            pkt = (net.minecraft.network.protocol.Packet<?>) ctor.newInstance(x, y, z, yaw, pitch, onGround);
                            break;
                        }
                    }
                } catch (Throwable ignored) {}
            }
            if (pkt != null) conn.send(pkt);
        } catch (Throwable ignored) {}
    }

    private static boolean isWindCharge(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key != null && key.getPath().contains("wind_charge");
    }

    /** Newest pearl owned by the local player within range. */
    private static ThrownEnderpearl findOwnPearl(Minecraft mc, double range) {
        AABB area = mc.player.getBoundingBox().inflate(range);
        ThrownEnderpearl best = null;
        int bestTicks = Integer.MAX_VALUE;
        for (ThrownEnderpearl pearl : mc.level.getEntitiesOfClass(ThrownEnderpearl.class, area, ThrownEnderpearl::isAlive)) {
            if (pearl.getOwner() != mc.player) continue;
            if (pearl.tickCount < bestTicks) {
                bestTicks = pearl.tickCount;
                best = pearl;
            }
        }
        return best;
    }

    /**
     * Simulate pearl motion (gravity 0.03, drag 0.99 - same as throwable projectiles)
     * for {@code ticks} steps and return the predicted center position.
     */
    private static Vec3 predictPearlPos(ThrownEnderpearl pearl, int ticks) {
        double x = pearl.getX();
        double y = pearl.getY() + pearl.getBbHeight() * 0.5;
        double z = pearl.getZ();
        Vec3 v = pearl.getDeltaMovement();
        double vx = v.x, vy = v.y, vz = v.z;
        for (int i = 0; i < ticks; i++) {
            x += vx;
            y += vy;
            z += vz;
            // throwable projectile physics: move, then drag + gravity
            vx *= 0.99;
            vy = vy * 0.99 - 0.03;
            vz *= 0.99;
        }
        return new Vec3(x, y, z);
    }

    /**
     * Full 3D aim (yaw+pitch) for a wind charge that meets the pearl.
     * Solves for the direction that makes a 1.5 b/t wind charge (plus shooter momentum)
     * intersect the pearl's predicted arc, accounting for lead time and player movement.
     * Returns {yaw, pitch} or null when no close intercept exists.
     */
    private static float[] solveCatchAim(Player player, ThrownEnderpearl pearl, int leadTicks) {
        float bestYaw = Float.NaN;
        float bestPitch = Float.NaN;
        double bestErr = Double.MAX_VALUE;
        int max = Math.max(leadTicks + 6, 10);
        // Try calculated lead first, then scan all 0..max.
        for (int pass = 0; pass < 2; pass++) {
            for (int lead = 0; lead <= max; lead++) {
                if (pass == 0 && lead != leadTicks) continue;
                if (pass == 1 && lead == leadTicks) continue;
                float[] solved = solveCatchAimForLead(player, pearl, lead);
                if (solved == null) continue;
                float yaw = solved[0];
                float pitch = solved[1];
                double err = solved[2];
                if (err < bestErr) {
                    bestErr = err;
                    bestYaw = yaw;
                    bestPitch = pitch;
                }
                if (err <= 1.25) return new float[] {bestYaw, bestPitch, (float) bestErr};
            }
        }
        if (Float.isNaN(bestYaw) || Float.isNaN(bestPitch) || bestErr > 4.5) return null;
        return new float[] {bestYaw, bestPitch, (float) bestErr};
    }

    // returns {yaw, pitch, err} or null
    private static float[] solveCatchAimForLead(Player player, ThrownEnderpearl pearl, int leadTicks) {
        Vec3 eye = player.getEyePosition();
        Vec3 mot = player.getDeltaMovement();

        // Predict shooter forward to the moment the server spawns the wind charge.
        // Short lead (1-3 ticks): constant-velocity is the safest approximation across
        // running, jumping, swimming, and elytra flight.
        double sx = eye.x;
        double sy = eye.y;
        double sz = eye.z;
        double pmx = mot.x;
        double pmy = mot.y;
        double pmz = mot.z;
        for (int i = 0; i < leadTicks; i++) {
            sx += pmx;
            sy += pmy;
            sz += pmz;
        }
        // Wind charge inherits shooter momentum at spawn.
        double cmx = pmx;
        double cmy = pmy;
        double cmz = pmz;

        float bestYaw = Float.NaN;
        float bestPitch = Float.NaN;
        double bestErr = Double.MAX_VALUE;
        double bestScore = Double.MAX_VALUE;
        for (int t = 1; t <= 40; t++) {
            Vec3 at = predictPearlPos(pearl, t + leadTicks);
            double dx = at.x - sx;
            double dy = at.y - sy;
            double dz = at.z - sz;

            // Required wind-charge launch direction (before adding momentum) to reach target in t ticks.
            double rx = (dx / t) - cmx;
            double ry = (dy / t) - cmy;
            double rz = (dz / t) - cmz;
            double reqSpeed = Math.sqrt(rx * rx + ry * ry + rz * rz);
            if (reqSpeed < 1.0E-6) continue;

            // Wind charge base speed is 1.5 b/t.
            double speedErr = Math.abs(reqSpeed - 1.5);
            // Aim in the required direction (normalized), actual launch speed will be 1.5.
            double nx = rx / reqSpeed;
            double ny = ry / reqSpeed;
            double nz = rz / reqSpeed;

            // Simulate actual hit using 1.5 speed in that direction + momentum.
            double px = sx + (nx * 1.5 + cmx) * t;
            double py = sy + (ny * 1.5 + cmy) * t;
            double pz = sz + (nz * 1.5 + cmz) * t;
            double err = at.distanceTo(new Vec3(px, py, pz));

            // Don't pick an intercept that's basically on top of the shooter.
            double distFromShooter = Math.sqrt((px - sx) * (px - sx) + (py - sy) * (py - sy) + (pz - sz) * (pz - sz));
            if (distFromShooter < 1.0) continue;

            // Prefer smallest miss; slight bias to sooner hits.
            double score = err + t * 0.005;
            if (score < bestScore) {
                bestScore = score;
                bestErr = err;
                bestYaw = (float) (Math.toDegrees(Math.atan2(-nx, nz)));
                bestPitch = (float) (-Math.toDegrees(Math.asin(Math.max(-1.0, Math.min(1.0, ny)))));
            }
        }

        // Wind-charge burst/deflection has some radius, but reject clearly impossible shots.
        if (Float.isNaN(bestYaw) || Float.isNaN(bestPitch) || bestErr > 4.5) return null;
        return new float[] {bestYaw, bestPitch, (float) bestErr};
    }

    private static void look(Player player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.yRotO = yaw;
        player.xRotO = pitch;
        player.setYHeadRot(yaw);
    }

    private static int findSlot(Minecraft mc, Predicate<ItemStack> match) {
        for (int i = 0; i < 9; i++) {
            if (match.test(mc.player.getInventory().getItem(i))) return i;
        }
        return -1;
    }

    // height the smash is judged on: live fall or the remembered peak, webs and lag reset it early
    private static float smashHeight(Minecraft mc) {
        return (float) Math.max(mc.player.fallDistance, peakFall);
    }

    private static boolean inWeb(Minecraft mc) {
        try {
            return mc.level.getBlockState(mc.player.blockPosition()).is(Blocks.COBWEB);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean isFalling(Minecraft mc) {
        var p = mc.player;
        if (p.onGround() || p.isFallFlying() || p.isInWater() || p.onClimbable()) return false;
        return smashHeight(mc) > 1.5F;
    }

    // holding a mace, falling, aiming at someone: smash
    private void maceTick(Minecraft mc) {
        if (mc.player == null) {
            maceSwitchTicks = 0;
            maceReturnSlot = -1;
            return;
        }
        // Switch back next tick (like lunge).
        if (maceSwitchTicks > 0) {
            if (maceReturnSlot >= 0 && maceReturnSlot < 9) {
                mc.player.getInventory().setSelectedSlot(maceReturnSlot);
            }
            maceSwitchTicks = 0;
            maceReturnSlot = -1;
            return;
        }

        long now = System.currentTimeMillis();
        if (maceSpam) {
            if (now < nextMaceAt) return;
        } else if (maceLockout > 0) {
            maceLockout--;
            return;
        }
        EntityHitResult hit = combatHit(mc);
        if (!autoMace || mc.gameMode == null
                || mc.gui.screen() != null || !mc.isWindowActive()
                || mc.player.isUsingItem()
                || !isFalling(mc)
                || hit == null
                || !(hit.getEntity() instanceof LivingEntity target)
                || !maceValid(target)
                || !target.isAlive()
                || immune(target)
                || (target instanceof Player p && p.isBlocking() && isFacingMe(p, mc.player))) {
            return;
        }

        boolean holdingMace = mc.player.getMainHandItem().is(Items.MACE);
        int maceSlot = -1;
        if (!holdingMace) {
            if (!maceSwitchBack) return;
            maceSlot = findSlot(mc, s -> s.is(Items.MACE));
            if (maceSlot < 0) return;
        }

        if (maceServerTick) {
            if (mc.player.getAttackStrengthScale(pingTicks(mc)) < 0.9F) return;
        }

        boolean switched = false;
        if (!holdingMace) {
            switchBack(mc); // don't conflict with shield-breaker return slot
            maceReturnSlot = mc.player.getInventory().getSelectedSlot();
            mc.player.getInventory().setSelectedSlot(maceSlot);
            switched = true;
        }

        boolean aimed = mc.hitResult instanceof EntityHitResult eh && eh.getEntity() == target;
        if (mc.player.isUsingItem()) return;
        if (!aimed) {
            Vec3 toHit = hit.getLocation().subtract(mc.player.getEyePosition());
            double len = toHit.length();
            if (len <= 1.0E-6) return;
            double dot = toHit.normalize().dot(mc.player.getViewVector(1.0F));
            if (dot < 0.995) return; // prevent ghost hits: require very close aim
        }
        if (aimed) {
            press(mc, mc.options.keyAttack);
        } else {
            mc.gameMode.attack(mc.player, target);
            mc.player.swing(InteractionHand.MAIN_HAND);
            lungeClickAt = System.currentTimeMillis();
        }
        swungThisTick = true;
        nextMaceAt = now + Math.max(0, maceSpamDelay);
        maceLockout = maceSpam ? 0 : 4;

        if (switched) {
            maceSwitchTicks = 1; // switch back next tick
        }
    }

    // Breach level on a stack, 0 when it has none. The resource key is matched on its text form,
    // which needs no registry, no accessor and no enchantment class name in the jar.
    private static int breachLevel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        try {
            for (var e : stack.getEnchantments().entrySet()) {
                if (String.valueOf(e.getKey()).contains("breach")) return e.getValue();
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    // best Breach mace in the hotbar, plain maces only when "Any mace" is on
    private static int findBreachSlot(Minecraft mc) {
        int best = -1, bestLvl = 0;
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (s.isEmpty() || !s.is(Items.MACE)) continue;
            int lvl = breachLevel(s);
            if (lvl > bestLvl || (best == -1 && breachAnyMace)) {
                best = i;
                bestLvl = lvl;
            }
        }
        return best;
    }

    private static boolean breachValid(LivingEntity e) {
        if (e instanceof Player || e instanceof ArmorStand) return breachPlayers;
        MobCategory c = e.getType().getCategory();
        return (breachMobs && c == MobCategory.MONSTER) || (breachAnimals && c == MobCategory.CREATURE);
    }

    // A press edge swaps to the Breach mace, the click itself is left to the game, the slot comes
    // back after the delay. Anything else already owning the hotbar wins.
    private void breachTick(Minecraft mc) {
        if (mc.player == null || mc.gameMode == null) {
            breachTicks = 0;
            breachReturn = -1;
            breachWas = false;
            return;
        }
        boolean held = mc.options.keyAttack.isDown();
        boolean press = held && !breachWas;
        breachWas = held;

        if (breachTicks > 0) {
            if (--breachTicks == 0) {
                if (breachSwitchBack && breachReturn >= 0 && breachReturn < 9) {
                    mc.player.getInventory().setSelectedSlot(breachReturn);
                }
                breachReturn = -1;
            }
            return;
        }

        if (!breachOn || !press) return;
        if (mc.gui.screen() != null || !mc.isWindowActive() || mc.player.isUsingItem()) return;
        if (breachFallOnly && !isFalling(mc)) return;
        if (returnSlot != -1 || slamStage > 0) return;  // shield break / stun slam own the slot
        if (mc.player.getMainHandItem().is(Items.MACE)
                && (breachAnyMace || breachLevel(mc.player.getMainHandItem()) > 0)) return;

        EntityHitResult hit = combatHit(mc);
        if (hit == null || !(hit.getEntity() instanceof LivingEntity target)) return;
        if (!target.isAlive() || immune(target) || !breachValid(target)) return;
        if (target instanceof Player p && p.isBlocking() && isFacingMe(p, mc.player)) return;

        int slot = findBreachSlot(mc);
        if (slot == -1) return;

        breachReturn = mc.player.getInventory().getSelectedSlot();
        mc.player.getInventory().setSelectedSlot(slot);
        breachTicks = Math.max(1, breachReturnDelay);
    }

    // hold left click with an end crystal: place on obsidian/bedrock, then break
    private void orbTick(Minecraft mc) {
        if (!orbOn || mc.player == null || mc.level == null || mc.gameMode == null
                || mc.gui.screen() != null || !mc.isWindowActive() || !mc.options.keyAttack.isDown()
                || !isOrbItem(mc.player.getMainHandItem())) {
            orbWait = 0;
            return;
        }
        if (orbWait > 0) {
            orbWait--;
            return;
        }
        if (mc.hitResult instanceof EntityHitResult e && isOrb(e.getEntity())) {
            press(mc, mc.options.keyAttack);
            orbWait = placeDelay;
        } else if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) {
            var state = mc.level.getBlockState(BlockPos.containing(mc.hitResult.getLocation()));
            if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK)) {
                press(mc, mc.options.keyUse);
                orbWait = breakDelay;
            }
        }
    }

    private static boolean isOrb(Entity e) {
        return e != null && ORB_ID.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()));
    }

    private static boolean isOrbItem(ItemStack stack) {
        return !stack.isEmpty() && ORB_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static boolean maceValid(LivingEntity e) {
        if (e instanceof Player || e instanceof ArmorStand) return macePlayers;
        MobCategory c = e.getType().getCategory();
        return (maceMobs && c == MobCategory.MONSTER) || (maceAnimals && c == MobCategory.CREATURE);
    }

    private static boolean validTarget(Minecraft mc, Entity e) {
        if (e == null || !e.isAlive() || e == mc.player) return false;
        if (e instanceof Player || e instanceof ArmorStand) return tbPlayers;
        if (isOrb(e)) return tbOrb;
        if (!(e instanceof LivingEntity)) return false;
        MobCategory c = e.getType().getCategory();
        return (tbMobs && c == MobCategory.MONSTER) || (tbAnimals && c == MobCategory.CREATURE);
    }

    private void swordTick(Minecraft mc) {
        var held = mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
        EntityHitResult hit = combatHit(mc, true);
        // When reach is on, allow the module range up to the extended distance; otherwise keep the TB slider.
        double maxRange = rgOn ? combatRange() : tbRange / 10.0;
        if (!tbOn || mc.player == null || mc.gameMode == null
                || mc.gui.screen() != null || !mc.isWindowActive()
                || (mc.player.isUsingItem() && !tbWhenEating)
                || returnSlot != -1
                || !(held.is(ItemTags.SWORDS) || (tbAxe && held.is(ItemTags.AXES)))
                || hit == null
                || !validTarget(mc, hit.getEntity())
                || triggerBlocked(hit.getEntity())
                || hit.getLocation().distanceTo(mc.player.getEyePosition()) > maxRange
                || (hit.getEntity() instanceof Player p && p.isBlocking() && isFacingMe(p, mc.player))) {
            swordWaited = 0;
            tbSeen = null;
            return;
        }
        Entity target = hit.getEntity();
        long now = System.currentTimeMillis();
        // ghost timing: a new target gets a short, random reaction time before the first click
        if (target != tbSeen) {
            tbSeen = target;
            tbSeenAt = now;
            tbReactAt = tbHuman ? (long) (Math.random() * Math.max(0, tbReact)) : 0;
        }

        // hit mode. Water, ladders and flying never crit, so those hit normally.
        boolean air = airborneForCrit(mc);
        boolean rising = air && mc.player.fallDistance <= 0.0F;
        switch (hitMode) {
            case 1 -> { if (!air || rising) return; }                       // only crits
            case 2 -> { if (rising) return; }                               // prioritize crits: wait out the rise
            case 3 -> { if (rising || (!air && !mc.player.isSprinting())) return; } // crits, otherwise sprint hits
            default -> { }
        }

        switch (clickMode) {
            case 0 -> { if (mc.player.getAttackStrengthScale(0.0F) < tbCdRoll) return; }
            case 1 -> { if (now < tbNextClick) return; }
            case 2 -> { if (swordWaited++ < tbDelay) return; }
            default -> { if (mc.player.getAttackStrengthScale(pingTicks(mc)) < tbCdRoll) return; } // server cooldown
        }
        if (tbHuman && now - tbSeenAt < tbReactAt) return;
        if (tbMiss > 0 && Math.random() * 100.0 < tbMiss) return;

        boolean aimed = mc.hitResult instanceof EntityHitResult eh && eh.getEntity() == target;
        // a key press only hits what the vanilla crosshair sees; expanded hits require close aim to avoid ghost hits
        if (tbSimulate && aimed && !mc.player.isUsingItem()) {
            press(mc, mc.options.keyAttack);
        } else {
            if (!aimed) {
                Vec3 toHit = hit.getLocation().subtract(mc.player.getEyePosition());
                double len = toHit.length();
                if (len > 1.0E-6) {
                    double dot = toHit.normalize().dot(mc.player.getViewVector(1.0F));
                    if (dot < 0.995) return;
                }
                AABB real = target.getBoundingBox();
                Vec3 c = real.getCenter();
                if (!losClear(mc, mc.player.getEyePosition(), c) && !losClear(mc, mc.player.getEyePosition(), hit.getLocation())) return;
            }
            mc.gameMode.attack(mc.player, target);
            mc.player.swing(InteractionHand.MAIN_HAND);
            lungeClickAt = System.currentTimeMillis();
        }
        swungThisTick = true;
        swordWaited = 0;
        tbLastClick = now;
        // CPS mode gets a little spread too, so the clicks never land on an exact rhythm
        double jitter = tbHuman ? 0.85 + Math.random() * 0.30 : 1.0;
        tbNextClick = now + (long) (1000.0 / Math.max(1, tbRate) * jitter);
        int lo = Math.min(tbCdMin, tbCdMax), hi = Math.max(tbCdMin, tbCdMax);
        tbCdRoll = (lo + (float) Math.random() * (hi - lo)) / 100.0F;
    }

    // one way trip to the server, in ticks, so the cooldown is judged where the server will see the hit
    private static float pingTicks(Minecraft mc) {
        var conn = mc.getConnection();
        var info = conn == null ? null : conn.getPlayerInfo(mc.player.getUUID());
        return info == null ? 0.0F : info.getLatency() / 100.0F;
    }

    // true while a jump could still turn into a crit (in the air, no crit-blocking state)
    private static boolean airborneForCrit(Minecraft mc) {
        var p = mc.player;
        return !p.onGround() && !p.isInWater() && !p.onClimbable() && !p.isPassenger()
                && !p.isFallFlying() && !p.getAbilities().flying
                && !p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
    }

    public static void toggleFreecam(Minecraft mc) {
        if (mc == null || mc.player == null) return;
        freecamOn = !freecamOn;
        if (!freecamOn) return;
        Vec3 at = mc.player.getEyePosition();
        try {
            Object cam = mc.gameRenderer.getClass().getMethod("getMainCamera").invoke(mc.gameRenderer);
            if (cam != null) {
                Object pos = cam.getClass().getMethod("getPosition").invoke(cam);
                if (pos instanceof Vec3 v) at = v;
            }
        } catch (Throwable ignored) {}
        freecamX = freecamPrevX = at.x;
        freecamY = freecamPrevY = at.y;
        freecamZ = freecamPrevZ = at.z;
        freecamYaw = freecamPrevYaw = mc.player.getYRot();
        freecamPitch = freecamPrevPitch = mc.player.getXRot();
    }

    private static void freecamTick(Minecraft mc) {
        if (!freecamOn || mc == null || mc.player == null || mc.level == null) return;

        freecamPrevX = freecamX;
        freecamPrevY = freecamY;
        freecamPrevZ = freecamZ;
        freecamPrevYaw = freecamYaw;
        freecamPrevPitch = freecamPitch;

        // the mouse delta the game just applied to the body is taken over by the camera, then the
        // body is put back on the camera rotation so aim, movement and packets stay coherent
        float dYaw = mc.player.getYRot() - freecamYaw;
        float dPitch = mc.player.getXRot() - freecamPitch;
        while (dYaw > 180f) dYaw -= 360f;
        while (dYaw < -180f) dYaw += 360f;
        freecamYaw += dYaw;
        while (freecamYaw > 180f) freecamYaw -= 360f;
        while (freecamYaw < -180f) freecamYaw += 360f;
        freecamPitch = Math.max(-90f, Math.min(90f, freecamPitch + dPitch));

        if (mc.gui.screen() == null) {
            double speed = Math.max(0.1, freecamSpeed / 10.0);
            if (mc.options.keySprint.isDown()) speed *= 2.5;

            float yawRad = (float) Math.toRadians(freecamYaw);
            float pitchRad = (float) Math.toRadians(freecamPitch);
            double fwdX = -Math.sin(yawRad) * Math.cos(pitchRad);
            double fwdY = -Math.sin(pitchRad);
            double fwdZ = Math.cos(yawRad) * Math.cos(pitchRad);
            double leftX = -Math.sin(yawRad - Math.PI / 2.0);
            double leftZ = Math.cos(yawRad - Math.PI / 2.0);

            double dx = 0, dy = 0, dz = 0;
            if (mc.options.keyUp.isDown()) { dx += fwdX; dy += fwdY; dz += fwdZ; }
            if (mc.options.keyDown.isDown()) { dx -= fwdX; dy -= fwdY; dz -= fwdZ; }
            if (mc.options.keyLeft.isDown()) { dx += leftX; dz += leftZ; }
            if (mc.options.keyRight.isDown()) { dx -= leftX; dz -= leftZ; }
            if (mc.options.keyJump.isDown()) dy += 1.0;
            if (mc.options.keyShift.isDown()) dy -= 1.0;

            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len > 1.0E-6) {
                freecamX += dx / len * speed;
                freecamY += dy / len * speed;
                freecamZ += dz / len * speed;
            }
            freecamY = Math.max(-128.0, Math.min(384.0, freecamY));
        }

        mc.player.setYRot(freecamYaw);
        mc.player.setXRot(freecamPitch);
        mc.player.setYHeadRot(freecamYaw);
        mc.player.yRotO = freecamYaw;
        mc.player.xRotO = freecamPitch;
        mc.player.yHeadRotO = freecamYaw;
        if (freecamFreeze) mc.player.setDeltaMovement(0, 0, 0);
        blankInput(mc.player.input);
    }

    private static void blankInput(Object input) {
        if (input == null) return;
        Class<?> c = input.getClass();
        for (String f : new String[]{"leftImpulse", "forwardImpulse", "left", "forward", "right", "back"}) {
            try { c.getField(f).setFloat(input, 0f); } catch (Throwable ignored) {}
        }
        for (String f : new String[]{"up", "down", "left", "right", "jumping", "shiftKeyDown", "jump", "shift"}) {
            try { c.getField(f).setBoolean(input, false); } catch (Throwable ignored) {}
        }
    }

    private void switchBack(Minecraft mc) {
        if (returnSlot == -1) return;
        mc.player.getInventory().setSelectedSlot(returnSlot);
        returnSlot = -1;
    }

    // A shield only blocks from the front
    private static boolean isFacingMe(Player target, Player me) {
        Vec3 look = target.getViewVector(1.0F).multiply(1, 0, 1).normalize();
        Vec3 toMe = me.position().subtract(target.position()).multiply(1, 0, 1).normalize();
        return look.dot(toMe) >= 0;
    }
}
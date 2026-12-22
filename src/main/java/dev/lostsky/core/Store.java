package dev.lostsky.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

// Named configs, all kept in one file: config/lostsky/configs.json.
// Every setting change is saved to the active config straight away, so nothing is lost on a crash.
// only a self destruct with "Full reset config" switches on wipes the file.
public final class Store {
    private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve(Text.s("bG9zdHNreQ=="));
    private static final Path FILE = DIR.resolve(Text.s("Y29uZmlncy5qc29u"));
    private static final Path LEGACY = FabricLoader.getInstance().getConfigDir().resolve(Text.s("bG9zdHNreS5wcm9wZXJ0aWVz"));
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    static final int MAX_NAME = 20;

    private static final Map<String, JsonObject> configs = new LinkedHashMap<>();
    private static String active = Text.s("RGVmYXVsdA==");
    private static boolean loaded = false;
    private static boolean muted = false; // self destruct without saving: the file is left as it was

    // ---- startup / persistence ---------------------------------------------------------------

    public static synchronized void load() {
        if (loaded) return;
        loaded = true;
        migrateLegacy();
        if (!Files.isRegularFile(FILE)) {
            configs.put(Text.s("RGVmYXVsdA=="), snapshot());
            write();
            return;
        }
        try (BufferedReader in = Files.newBufferedReader(FILE)) {
            JsonElement el = JsonParser.parseReader(in);
            if (el != null && el.isJsonObject()) {
                JsonObject root = el.getAsJsonObject();
                if (root.has(Text.s("YWN0aXZl")) && root.get(Text.s("YWN0aXZl")).isJsonPrimitive()) {
                    active = root.get(Text.s("YWN0aXZl")).getAsString();
                }
                if (root.has(Text.s("Y29uZmlncw==")) && root.get(Text.s("Y29uZmlncw==")).isJsonObject()) {
                    for (var e : root.getAsJsonObject(Text.s("Y29uZmlncw==")).entrySet()) {
                        if (e.getValue().isJsonObject()) configs.put(e.getKey(), e.getValue().getAsJsonObject());
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        if (configs.isEmpty()) {
            active = Text.s("RGVmYXVsdA==");
            configs.put(Text.s("RGVmYXVsdA=="), snapshot());
            write();
            return;
        }
        if (!configs.containsKey(active)) active = configs.keySet().iterator().next();
        apply(configs.get(active));
    }

    // the old single properties file, turned into the Default config once
    private static void migrateLegacy() {
        if (Files.exists(FILE) || !Files.isRegularFile(LEGACY)) return;
        try (var in = Files.newInputStream(LEGACY)) {
            Properties p = new Properties();
            p.load(in);
            for (Field f : fields()) {
                String v = p.getProperty(f.getName());
                if (v == null) continue;
                if (f.getType() == boolean.class) f.setBoolean(null, Boolean.parseBoolean(v));
                else if (f.getType() == int.class) f.setInt(null, Integer.parseInt(v));
            }
            configs.put(Text.s("RGVmYXVsdA=="), snapshot());
            active = Text.s("RGVmYXVsdA==");
            write();
            Files.deleteIfExists(LEGACY);
        } catch (Exception ignored) {
        }
    }

    public static synchronized void save() {
        if (muted) return;
        if (!loaded) {
            loaded = true;
            configs.put(Text.s("RGVmYXVsdA=="), snapshot());
            write();
            return;
        }
        if (active.isEmpty()) active = Text.s("RGVmYXVsdA==");
        configs.put(active, snapshot());
        write();
    }

    private static void write() {
        JsonObject root = new JsonObject();
        root.addProperty(Text.s("YWN0aXZl"), active);
        JsonObject all = new JsonObject();
        for (var e : configs.entrySet()) all.add(e.getKey(), e.getValue());
        root.add(Text.s("Y29uZmlncw=="), all);
        try {
            Files.createDirectories(DIR);
            Path tmp = DIR.resolve(Text.s("Y29uZmlncy5qc29uLnRtcA=="));
            try (Writer w = Files.newBufferedWriter(tmp)) {
                GSON.toJson(root, w);
            }
            try {
                Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (Exception e) {
                Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ---- config manager ----------------------------------------------------------------------

    public static synchronized List<String> names() {
        return new ArrayList<>(configs.keySet());
    }

    public static synchronized String active() {
        return active;
    }

    public static synchronized boolean exists(String name) {
        return configs.containsKey(name);
    }

    public static synchronized boolean select(String name) {
        if (!configs.containsKey(name)) return false;
        save();
        active = name;
        apply(configs.get(name));
        write();
        return true;
    }

    // save the current settings under a new name and make it the active config
    public static synchronized boolean create(String name) {
        name = clean(name);
        if (name.isEmpty() || configs.containsKey(name)) return false;
        save();
        configs.put(name, snapshot());
        active = name;
        write();
        return true;
    }

    public static synchronized boolean rename(String oldName, String newName) {
        newName = clean(newName);
        if (!configs.containsKey(oldName) || newName.isEmpty()) return false;
        if (oldName.equals(newName)) return true;
        if (configs.containsKey(newName)) return false;
        Map<String, JsonObject> copy = new LinkedHashMap<>();
        for (var e : configs.entrySet()) {
            copy.put(e.getKey().equals(oldName) ? newName : e.getKey(), e.getValue());
        }
        configs.clear();
        configs.putAll(copy);
        if (active.equals(oldName)) active = newName;
        write();
        return true;
    }

    // deleting the active config picks the next one and loads it, so the menu never edits a ghost
    public static synchronized boolean delete(String name) {
        if (!configs.containsKey(name)) return false;
        boolean wasActive = name.equals(active);
        configs.remove(name);
        if (wasActive) {
            if (configs.isEmpty()) {
                active = Text.s("RGVmYXVsdA==");
                configs.put(Text.s("RGVmYXVsdA=="), snapshot());
            } else {
                active = configs.keySet().iterator().next();
                apply(configs.get(active));
            }
        }
        write();
        return true;
    }

    // Cleanup with "Full reset config": forget every saved config until the game sets one again
    public static synchronized void resetAll() {
        configs.clear();
        active = Text.s("RGVmYXVsdA==");
        try {
            Files.deleteIfExists(FILE);
            Files.deleteIfExists(LEGACY);
            // remove the empty config/lostsky folder so the path itself is gone
            if (Files.isDirectory(DIR)) {
                try (var stream = Files.list(DIR)) {
                    stream.forEach(p -> {
                        try { Files.deleteIfExists(p); } catch (Exception ignored) {}
                    });
                }
                Files.deleteIfExists(DIR);
            }
        } catch (Exception ignored) {
        }
    }

    // stop writing until the game restarts: self destruct with "Save config" off
    public static synchronized void mute() {
        muted = true;
    }

    static synchronized void wipeRuntime() {
        configs.clear();
        active = "";
        loaded = true; // prevent reload after destruct
        muted = true;
    }

    // paste a config from the clipboard: either a single settings object or a whole configs.json
    public static synchronized String importFrom(String text) {
        try {
            JsonElement el = JsonParser.parseString(text);
            if (!el.isJsonObject()) return null;
            JsonObject o = el.getAsJsonObject();
            if (o.has(Text.s("Y29uZmlncw==")) && o.get(Text.s("Y29uZmlncw==")).isJsonObject()) {
                JsonObject all = o.getAsJsonObject(Text.s("Y29uZmlncw=="));
                if (all.isEmpty()) return null;
                String pick = o.has(Text.s("YWN0aXZl")) && all.has(o.get(Text.s("YWN0aXZl")).getAsString())
                        ? o.get(Text.s("YWN0aXZl")).getAsString() : all.keySet().iterator().next();
                o = all.getAsJsonObject(pick);
            }
            String base = Text.s("SW1wb3J0ZWQ=");
            String name = base;
            for (int i = 2; configs.containsKey(name); i++) name = base + Text.s("IA==") + i;
            configs.put(name, o.deepCopy());
            active = name;
            apply(configs.get(name));
            write();
            return name;
        } catch (Exception e) {
            return null;
        }
    }

    private static String clean(String name) {
        String s = name == null ? Text.s("") : name.trim().replaceAll(Text.s("XHMr"), Text.s("IA=="));
        return s.length() > MAX_NAME ? s.substring(0, MAX_NAME) : s;
    }

    // ---- field mirror ------------------------------------------------------------------------

    private static List<Field> fields() {
        List<Field> out = new ArrayList<>();
        for (Field f : Core.class.getDeclaredFields()) {
            int m = f.getModifiers();
            if (!Modifier.isStatic(m) || !Modifier.isPublic(m) || Modifier.isFinal(m)) continue;
            if (f.getType() == boolean.class || f.getType() == int.class) out.add(f);
        }
        return out;
    }

    private static JsonObject snapshot() {
        JsonObject o = new JsonObject();
        for (Field f : fields()) {
            try {
                if (f.getType() == boolean.class) o.addProperty(f.getName(), f.getBoolean(null));
                else if (f.getType() == int.class) o.addProperty(f.getName(), f.getInt(null));
            } catch (Exception ignored) {
            }
        }
        return o;
    }

    private static void apply(JsonObject o) {
        for (Field f : fields()) {
            JsonElement el = o.get(f.getName());
            if (el == null || !el.isJsonPrimitive()) continue;
            try {
                var prim = el.getAsJsonPrimitive();
                if (f.getType() == boolean.class) f.setBoolean(null, prim.getAsBoolean());
                else if (f.getType() == int.class) f.setInt(null, (int) prim.getAsDouble());
            } catch (Exception ignored) {
            }
        }
    }
}

package dev.lostsky.core;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

final class Text {
    private static Map<String, String> POOL = new HashMap<>();

    static String s(String b64) {
        String v = POOL.get(b64);
        if (v == null) {
            v = new String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8);
            Map<String, String> pool = POOL;
            if (pool != null) pool.put(b64, v);
        }
        return v;
    }

    // drop decoded UI strings so a memory dump after self-destruct holds fewer of them.
    // Class constant pools and package names still remain until the JVM unloads the classes.
    static void wipePool() {
        Map<String, String> old = POOL;
        POOL = new HashMap<>();
        if (old != null) old.clear();
    }
}

package dev.lostsky.core;

import java.lang.instrument.Instrumentation;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

// Loaded into the running game by the Attach API. It puts the client classes on a loader whose
// parent is the game's own class loader, so the usual Minecraft / Fabric API types resolve, then
// starts the client exactly like a mod initializer would.
public class Hook {
    private static URLClassLoader injected; // one copy per game JVM, a second run does nothing

    // called by the client on self destruct: drop the loader reference so the client classes can be
    // collected and the jar is not pinned open
    public static void detach() {
        injected = null;
    }

    public static void agentmain(String args, Instrumentation inst) throws Exception {
        Path statusFile = null;
        try {
            if (args != null && !args.isBlank()) statusFile = Path.of(args.trim());
        } catch (Throwable ignored) {}
        try {
            if (FabricLoader.getInstance().isModLoaded(Text.s("bG9zdHNreQ=="))) {
                throw new IllegalStateException(Text.s("TG9zdFNreSBpcyBhbHJlYWR5IHJ1bm5pbmcgZnJvbSB0aGUgbW9kcyBmb2xkZXIu"));
            }
            if (injected != null) {
                throw new IllegalStateException(Text.s("TG9zdFNreSBpcyBhbHJlYWR5IGluamVjdGVkIGluIHRoaXMgZ2FtZS4="));
            }
            ClassLoader game = gameLoader(inst);
            if (game == null) throw new IllegalStateException(Text.s("Tm8gTWluZWNyYWZ0IGluc3RhbmNlIGZvdW5kIGluIHRoaXMgSlZNLg=="));

            String mcVersion = mcVersion();
            if (mcVersion != null && !isCompatible(mcVersion)) {
                throw new IllegalStateException(Text.s("SW5jb21wYXRpYmxlIE1pbmVjcmFmdCB2ZXJzaW9uOiA=") + mcVersion
                        + Text.s("LiBUaGlzIGJ1aWxkIGlzIGZvciBNaW5lY3JhZnQgMjYuMiAoRmFicmljKS4="));
            }

            Path jar = Path.of(Hook.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (!Files.isRegularFile(jar)) throw new IllegalStateException(Text.s("YWdlbnQgamFyIG5vdCBmb3VuZA=="));
            URLClassLoader loader = new GameChildLoader(new URL[]{jar.toUri().toURL()}, game);
            Class<?> client = Class.forName(Text.s("ZGV2Lmxvc3Rza3kuY29yZS5Db3Jl"), true, loader);
            client.getMethod(Text.s("b25Jbml0aWFsaXplQ2xpZW50")).invoke(client.getDeclaredConstructor().newInstance());
            injected = loader;
            writeStatus(statusFile, "OK:" + Text.s("SW5qZWN0ZWQgc3VjY2Vzc2Z1bGx5LiBQcmVzcyBSaWdodCBTaGlmdCBpbiBnYW1lLg=="));
            System.out.println(Text.s("W0xvc3RTa3ldIGluamVjdGVkLCBwcmVzcyBSaWdodCBTaGlmdCBpbiBnYW1l"));
        } catch (Throwable t) {
            String msg = t.getMessage();
            if (msg == null || msg.isBlank()) msg = String.valueOf(t);
            writeStatus(statusFile, "ERR:" + msg);
            System.out.println(Text.s("W0xvc3RTa3ldIGluamVjdGlvbiBmYWlsZWQ6IA==") + t);
            t.printStackTrace();
            if (t instanceof Exception e) throw e;
            if (t instanceof Error e) throw e;
            throw new RuntimeException(t);
        }
    }

    private static void writeStatus(Path file, String text) {
        if (file == null) return;
        try {
            Files.writeString(file, text);
        } catch (Throwable ignored) {}
    }

    private static String mcVersion() {
        try {
            return FabricLoader.getInstance().getModContainer(Text.s("bWluZWNyYWZ0"))
                    .map(c -> c.getMetadata().getVersion().getFriendlyString())
                    .orElse(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isCompatible(String v) {
        if (v == null) return true;
        String s = v.trim().toLowerCase();
        return s.equals("26.2") || s.startsWith("26.2.") || s.startsWith("26.2-") || s.startsWith("26.2+");
    }

    // the running game's class loader, found through Minecraft itself (intermediary name in a
    // normal install, mojmap name in a dev environment)
    private static ClassLoader gameLoader(Instrumentation inst) {
        for (Class<?> c : inst.getAllLoadedClasses()) {
            String n = c.getName();
            if (n.equals(Text.s("bmV0Lm1pbmVjcmFmdC5jbGFzc18zMTA=")) || n.equals(Text.s("bmV0Lm1pbmVjcmFmdC5jbGllbnQuTWluZWNyYWZ0"))) {
                return c.getClassLoader();
            }
        }
        return null;
    }

    // our own classes are loaded here first (the game loader cannot see the agent jar), everything
    // else goes up to the game loader
    private static final class GameChildLoader extends URLClassLoader {
        GameChildLoader(URL[] urls, ClassLoader parent) {
            super(urls, parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c == null) {
                    if (name.startsWith(Text.s("ZGV2Lmxvc3Rza3kuY29yZS4="))) {
                        try {
                            c = findClass(name);
                        } catch (ClassNotFoundException ignored) {
                        }
                    }
                    if (c == null) c = super.loadClass(name, false);
                }
                if (resolve) resolveClass(c);
                return c;
            }
        }
    }
}

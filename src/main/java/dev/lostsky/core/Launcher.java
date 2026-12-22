package dev.lostsky.core;

import com.sun.tools.attach.VirtualMachine;
import com.sun.tools.attach.VirtualMachineDescriptor;
import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;

// Standalone entry point: run the same jar with "java -jar" (or double click) while Minecraft is
// open and it attaches to the game and injects the client. It can also still be dropped into the
// mods folder like a normal Fabric mod.
public class Launcher {
    public static void main(String[] args) {
        String pid = null;
        boolean cli = false;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals(Text.s("LS1waWQ=")) && i + 1 < args.length) pid = args[++i];
            else if (args[i].equals(Text.s("LS1jbGk="))) cli = true;
        }
        if (cli || GraphicsEnvironment.isHeadless()) {
            console(pid);
            return;
        }
        String target = pid;
        SwingUtilities.invokeLater(() -> new Picker(target).setVisible(true));
    }

    private static void console(String pid) {
        String result;
        try {
            if (pid == null) {
                List<VirtualMachineDescriptor> games = games();
                if (games.isEmpty()) throw new IllegalStateException(
                        Text.s("Tm8gcnVubmluZyBNaW5lY3JhZnQgZm91bmQuIFN0YXJ0IHRoZSBnYW1lIGZpcnN0LCB0aGVuIHJ1biB0aGlzIGphciBhZ2Fpbi4="));
                pid = games.get(0).id();
            }
            result = attach(pid);
        } catch (Throwable t) {
            String msg = t.getMessage();
            if (msg == null || msg.isBlank()) msg = String.valueOf(t);
            String lower = msg.toLowerCase();
            result = (lower.startsWith("injection failed") || lower.contains("incompatible") || lower.contains("already"))
                    ? msg : Text.s("SW5qZWN0aW9uIGZhaWxlZDog") + msg;
        }
        System.out.println(result);
    }

    // attach and load the agent. A freshly started game is not ready for attach right away, so the
    // attempt is repeated for a few seconds before giving up.
    static String attach(String pid) throws Exception {
        Path jar = jar();
        if (jar == null) throw new IllegalStateException(Text.s("dGhlIGphciBmaWxlIGNvdWxkIG5vdCBiZSBsb2NhdGVk"));
        Path statusFile = null;
        try {
            statusFile = Files.createTempFile(Text.s("bG9zdHNreS1zdGF0dXMt"), Text.s("LnR4dA=="));
        } catch (Throwable ignored) {}
        Throwable last = null;
        try {
            for (int i = 0; i < 20; i++) {
                try {
                    if (statusFile != null) Files.deleteIfExists(statusFile);
                    VirtualMachine vm = VirtualMachine.attach(pid);
                    try {
                        vm.loadAgent(jar.toString(), statusFile == null ? "" : statusFile.toString());
                    } finally {
                        vm.detach();
                    }
                    String st = readStatus(statusFile);
                    if (st != null && st.startsWith("OK:")) return st.substring(3);
                    if (st != null && st.startsWith("ERR:")) throw new Exception(st.substring(4));
                    return Text.s("SW5qZWN0ZWQgaW50byBNaW5lY3JhZnQgKHBpZCA=") + pid + Text.s("KS4gUHJlc3MgUmlnaHQgU2hpZnQgaW4gZ2FtZS4=");
                } catch (Throwable t) {
                    last = t;
                    String st = readStatus(statusFile);
                    if (st != null && st.startsWith("ERR:")) throw new Exception(st.substring(4));
                    if (st != null && st.startsWith("OK:")) return st.substring(3);
                    String msg = t.getMessage() == null ? String.valueOf(t) : t.getMessage().toLowerCase();
                    // Wrong version / explicit hook errors should not be retried.
                    if (msg.contains(Text.s("aW5jb21wYXRpYmxl")) || msg.contains(Text.s("YWxyZWFkeQ=="))
                            || msg.contains(Text.s("bm8gbWluZWNyYWZ0"))) {
                        break;
                    }
                    Thread.sleep(500);
                }
            }
            String st = readStatus(statusFile);
            if (st != null && st.startsWith("ERR:")) throw new Exception(st.substring(4));
            if (st != null && st.startsWith("OK:")) return st.substring(3);
            if (last == null) throw new Exception(Text.s("YXR0YWNoIGZhaWxlZA=="));
            String msg = last.getMessage();
            if (msg == null || msg.isBlank()) msg = String.valueOf(last);
            String lower = msg.toLowerCase();
            if (lower.contains("agent jar loaded but agent failed to initialize")
                    || lower.contains("agentinitializationexception")
                    || lower.contains("agent failed to start")) {
                msg = Text.s("SW5qZWN0aW9uIGZhaWxlZC4gTWFrZSBzdXJlIHlvdSBzZWxlY3RlZCBhIEZhYnJpYyAyNi4yIE1pbmVjcmFmdCBpbnN0YW5jZS4=");
            }
            throw new Exception(msg, last);
        } finally {
            try { if (statusFile != null) Files.deleteIfExists(statusFile); } catch (Throwable ignored) {}
        }
    }

    private static String readStatus(Path file) {
        if (file == null) return null;
        try {
            if (!Files.isRegularFile(file)) return null;
            return Files.readString(file).trim();
        } catch (Throwable ignored) {
            return null;
        }
    }

    // running JVMs that look like Minecraft. If none match, show all other JVMs so the user can
    // still select the right instance manually (some launchers/devices use unusual process names).
    static List<VirtualMachineDescriptor> games() {
        List<VirtualMachineDescriptor> likely = new ArrayList<>();
        List<VirtualMachineDescriptor> other = new ArrayList<>();
        try {
            String self = String.valueOf(ProcessHandle.current().pid());
            for (VirtualMachineDescriptor d : VirtualMachine.list()) {
                if (d.id().equals(self)) continue;
                if (isGame(d)) likely.add(d);
                else other.add(d);
            }
        } catch (Throwable ignored) {
        }
        // Likely Minecraft instances first, then other JVMs (some devices/launchers use unusual names).
        List<VirtualMachineDescriptor> out = new ArrayList<>(likely.size() + other.size());
        out.addAll(likely);
        out.addAll(other);
        return out;
    }

    static boolean likelyGame(VirtualMachineDescriptor d) {
        return isGame(d);
    }

    static String processDetails(String pid) {
        try {
            ProcessHandle h = ProcessHandle.of(Long.parseLong(pid)).orElse(null);
            if (h == null) return null;
            ProcessHandle.Info info = h.info();
            StringBuilder sb = new StringBuilder();
            info.command().ifPresent(s -> sb.append(s).append(' '));
            info.arguments().ifPresent(args -> {
                for (String a : args) { sb.append(a).append(' '); }
            });
            info.commandLine().ifPresent(s -> { if (sb.length() == 0) sb.append(s); });
            String s = sb.toString().trim();
            return s.isBlank() ? null : s;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isGame(VirtualMachineDescriptor d) {
        String n = d.displayName();
        if (n == null) return false;
        n = n.toLowerCase();
        return n.contains(Text.s("bWluZWNyYWZ0")) || n.contains(Text.s("a25vdA==")) || n.contains(Text.s("ZmFicmlj"))
                || n.contains(Text.s("cXVpbHQ=")) || n.contains(Text.s("bW9qYW5n"))
                || n.contains(Text.s("bmV0Lm1pbmVjcmFmdA==")) || n.contains(Text.s("dmFuaWxsYQ=="))
                || n.contains(Text.s("bHVuYXI=")) || n.contains(Text.s("ZmVhdGhlcg=="))
                || n.contains(Text.s("YmFkbGlvbg==")) || n.contains(Text.s("bGFieW1vZA=="))
                || n.contains(Text.s("cHJpc20=")) || n.contains(Text.s("bXVsdGltYw=="));
    }

    // our own jar, so the agent can load the client classes from it
    static Path jar() {
        try {
            java.security.CodeSource src = Launcher.class.getProtectionDomain().getCodeSource();
            if (src != null) {
                Path p = Paths.get(src.getLocation().toURI());
                if (Files.isRegularFile(p) && p.getFileName().toString().endsWith(Text.s("Lmphcg=="))) return p;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}

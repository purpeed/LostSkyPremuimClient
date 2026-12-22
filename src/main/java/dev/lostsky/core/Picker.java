package dev.lostsky.core;

import com.sun.tools.attach.VirtualMachineDescriptor;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.GraphicsEnvironment;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.RoundRectangle2D;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.util.HashMap;
import java.util.Map;

// Injector window: AMOLED black, silver hairlines, a big LOSTSKY wordmark.
class Picker extends JFrame {
    private static final Color BG = new Color(0x000000);
    private static final Color PANEL = new Color(0x0A0A0C);
    private static final Color PANEL_HOVER = new Color(0x141417);
    private static final Color EDGE = new Color(0x26FFFFFF, true);
    private static final Color EDGE_STRONG = new Color(0x40FFFFFF, true);
    private static final Color HOVER = new Color(0x12FFFFFF, true);
    private static final Color TEXT = new Color(0xF2F2F3);
    private static final Color DIM = new Color(0x8A8A92);
    private static final Color FAINT = new Color(0x55555D);
    private static final Color ACCENT = new Color(0xEDEDF0);
    private static final Color OK = new Color(0xE6E6EA);
    private static final Color BAD = new Color(0xE8A0A0);

    private static final Font DISPLAY = poppins(48f);
    private static final Font HEAD = poppins(11f);
    private static final Font BODY = poppins(13f);
    private static final Font SMALL = poppins(11f);
    private static final Font TINY = poppins(9f);
    private static final Image ICON = loadIcon();

    private static Image loadIcon() {
        try (InputStream in = Picker.class.getResourceAsStream(Text.s("L2Fzc2V0cy9sb3N0c2t5L2ljb24ucG5n"))) {
            return in == null ? null : ImageIO.read(in);
        } catch (Exception ignored) {
            return null;
        }
    }

    private final DefaultListModel<Game> model = new DefaultListModel<>();
    private final GameList list = new GameList(model);
    private final JLabel status = new JLabel();
    private final JLabel found = new JLabel();
    private final JButton attach = new FlatButton(Text.s("SW5qZWN0"), true);
    private final JButton refresh = new FlatButton(Text.s("UmVmcmVzaA=="), false);
    private List<VirtualMachineDescriptor> games = Collections.emptyList();
    private int hoverRow = -1;
    private Point dragAt, winAt;

    // Simple UI animations (hover fades, intro, pulse).
    private final Map<String, Float> anim = new HashMap<String, Float>();
    private final Timer animTimer;
    private long openedAt = System.currentTimeMillis();
    private float intro = 0f;
    private float pulse = 0f;
    private long refreshAt = System.currentTimeMillis();

    // moves the whole window, not the component the press landed on
    private final MouseAdapter drag = new MouseAdapter() {
        @Override
        public void mousePressed(MouseEvent e) {
            dragAt = e.getLocationOnScreen();
            winAt = Picker.this.getLocation();
        }

        @Override
        public void mouseDragged(MouseEvent e) {
            if (dragAt == null) return;
            Point p = e.getLocationOnScreen();
            Picker.this.setLocation(winAt.x + p.x - dragAt.x, winAt.y + p.y - dragAt.y);
        }

        @Override
        public void mouseReleased(MouseEvent e) {
            dragAt = null;
        }
    };

    private static final class Game {
        private final String pid, title, detail;
        private final boolean likely;

        Game(String pid, String title, String detail, boolean likely) {
            this.pid = pid;
            this.title = title;
            this.detail = detail;
            this.likely = likely;
        }

        String pid() { return pid; }
        String title() { return title; }
        String detail() { return detail; }
        boolean likely() { return likely; }
    }

    Picker(String pid) {
        super(Text.s("TG9zdFNreQ=="));
        setUndecorated(true);
        setBackground(new Color(0, 0, 0, 0));
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent e) {
                if (animTimer != null) animTimer.stop();
            }
        });
        setSize(620, 580);
        setMinimumSize(new Dimension(560, 530));
        setLocationRelativeTo(null);
        try (InputStream in = Picker.class.getResourceAsStream(Text.s("L2Fzc2V0cy9sb3N0c2t5L2ljb24ucG5n"))) {
            if (in != null) setIconImage(ImageIO.read(in));
        } catch (Exception ignored) {
        }

        Surface root = new Surface();
        root.setLayout(new BorderLayout());
        root.setBorder(new EmptyBorder(0, 0, 0, 0));
        setContentPane(root);

        JPanel body = new JPanel(new BorderLayout());
        body.setOpaque(false);
        body.setBorder(new EmptyBorder(0, 30, 0, 30));
        root.add(body, BorderLayout.CENTER);

        body.add(new Header(), BorderLayout.NORTH);

        JPanel content = new JPanel(new BorderLayout(0, 10));
        content.setOpaque(false);
        JPanel labels = new JPanel(new BorderLayout());
        labels.setOpaque(false);
        JLabel caption = new JLabel(Text.s("SU5TVEFOQ0VT"));
        caption.setFont(HEAD);
        caption.setForeground(DIM);
        found.setFont(TINY);
        found.setForeground(FAINT);
        labels.add(caption, BorderLayout.WEST);
        labels.add(found, BorderLayout.EAST);
        content.add(labels, BorderLayout.NORTH);

        list.setOpaque(false);
        list.setBackground(new Color(0, 0, 0, 0));
        list.setForeground(TEXT);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCursor(Cursor.getPredefinedCursor(Cursor.DEFAULT_CURSOR));
        list.setFixedCellHeight(46);
        list.setCellRenderer(new Row());
        list.setBorder(new EmptyBorder(0, 0, 0, 0));
        list.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                int i = list.locationToIndex(e.getPoint());
                if (i >= 0 && !list.getCellBounds(i, i).contains(e.getPoint())) i = -1;
                if (i != hoverRow) {
                    hoverRow = i;
                    list.repaint();
                }
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseExited(MouseEvent e) {
                hoverRow = -1;
                list.repaint();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (e.getClickCount() == 2) attachSelected();
            }
        });

        JScrollPane scroll = new JScrollPane(list);
        scroll.setOpaque(false);
        scroll.setBorder(BorderFactory.createLineBorder(EDGE));
        scroll.getViewport().setOpaque(false);
        scroll.getViewport().setBackground(BG);
        scroll.getVerticalScrollBar().setUI(new ThinScroll());
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(8, 0));
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.getHorizontalScrollBar().setPreferredSize(new Dimension(0, 0));
        content.add(scroll, BorderLayout.CENTER);

        status.setFont(SMALL);
        status.setForeground(DIM);
        status.setBorder(new EmptyBorder(4, 2, 2, 2));
        content.add(status, BorderLayout.SOUTH);
        body.add(content, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(16, 12));
        bottom.setOpaque(false);
        bottom.setBorder(new EmptyBorder(18, 0, 16, 0));

        JLabel hint = new JLabel(Text.s("U0VMRUNUIEEgUFJPQ0VTUywgVEhFTiBJTkpFQ1Q="));
        hint.setFont(TINY);
        hint.setForeground(FAINT);
        bottom.add(hint, BorderLayout.WEST);

        JPanel buttons = new JPanel(new GridLayout(1, 2, 10, 0));
        buttons.setOpaque(false);
        attach.setPreferredSize(new Dimension(150, 40));
        refresh.setPreferredSize(new Dimension(130, 40));
        buttons.add(refresh);
        buttons.add(attach);
        bottom.add(buttons, BorderLayout.EAST);
        body.add(bottom, BorderLayout.SOUTH);

        JPanel foot = new JPanel(new BorderLayout());
        foot.setOpaque(false);
        foot.setBorder(new EmptyBorder(0, 4, 18, 4));
        JLabel mark = new JLabel(Text.s("TE9TVFNLWQ==") + Text.s("ICAtICBWMS4x"));
        mark.setFont(TINY);
        mark.setForeground(FAINT);
        JLabel build = new JLabel(Text.s("VjEuMSAvIEZBQlJJQyAyNi4y"));
        build.setFont(TINY);
        build.setForeground(FAINT);
        foot.add(mark, BorderLayout.WEST);
        foot.add(build, BorderLayout.EAST);
        root.add(foot, BorderLayout.SOUTH);

        refresh.addActionListener(e -> refresh());
        attach.addActionListener(e -> attachSelected());
        attach.setEnabled(false);

        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"), "close");
        root.getActionMap().put("close", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dispose();
            }
        });

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                roundWindow();
            }
        });
        installDrag(root);
        roundWindow();
        try { setOpacity(0f); } catch (Throwable ignored) {}
        animTimer = new Timer(33, e -> tickAnimations());
        animTimer.setCoalesce(true);
        animTimer.start();
        refresh();
        if (pid != null) {
            for (int i = 0; i < games.size(); i++) {
                if (games.get(i).id().equals(pid)) list.setSelectedIndex(i);
            }
            if (list.getSelectedIndex() >= 0) attachSelected();
        }
    }

    private void roundWindow() {
        try {
            setShape(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 22, 22));
        } catch (Exception ignored) {
        }
    }

    // every blank part of the window drags it; buttons, the list and scrollbar keep their own input
    private void installDrag(Component c) {
        if (!(c instanceof JButton) && !(c instanceof JList) && !(c instanceof JScrollBar)) {
            c.addMouseListener(drag);
            c.addMouseMotionListener(drag);
            c.setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }
        if (c instanceof java.awt.Container) {
            for (Component child : ((java.awt.Container) c).getComponents()) installDrag(child);
        }
    }

    // ---- fonts ----------------------------------------------------------------------------------

    private static Font poppins(float size) {
        try (InputStream in = Picker.class.getResourceAsStream(Text.s("L2Fzc2V0cy9sb3N0c2t5L2ZvbnQvdWkudHRm"))) {
            if (in != null) return Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(Font.PLAIN, size);
        } catch (Exception ignored) {
        }
        return new Font(Font.SANS_SERIF, Font.PLAIN, Math.round(size));
    }

    private static int trackedWidth(Graphics2D g, String s, Font f, int gap) {
        FontMetrics fm = g.getFontMetrics(f);
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            w += fm.charWidth(s.charAt(i));
            if (i > 0) w += gap;
        }
        return w;
    }

    private static void tracked(Graphics2D g, String s, int centerX, int baseline, Font f, int gap, Color c) {
        FontMetrics fm = g.getFontMetrics(f);
        int x = centerX - trackedWidth(g, s, f, gap) / 2;
        g.setFont(f);
        g.setColor(c);
        for (int i = 0; i < s.length(); i++) {
            String ch = Character.toString(s.charAt(i));
            g.drawString(ch, x, baseline);
            x += fm.stringWidth(ch) + gap;
        }
    }

    // ---- animations -----------------------------------------------------------------------------

    private void tickAnimations() {
        long now = System.currentTimeMillis();
        float dt = 33f;
        // intro fade
        float targetIntro = 1f;
        intro = lerp(intro, targetIntro, 0.18f);
        if (Math.abs(intro - targetIntro) < 0.01f) intro = targetIntro;
        try { setOpacity(Math.max(0f, Math.min(1f, intro))); } catch (Throwable ignored) {}
        pulse += 0.06f;
        if (pulse > Math.PI * 2) pulse -= (float) (Math.PI * 2);

        // row hover / selection animations
        for (int i = 0; i < model.getSize(); i++) {
            String k = "row:" + i;
            float t = (i == hoverRow ? 1f : 0f);
            animSet(k, t);
            String s = "sel:" + i;
            float st = (i == list.getSelectedIndex() ? 1f : 0f);
            animSet(s, st);
        }

        // keep list repainting for smooth hover; cheap enough.
        if (isShowing()) {
            list.repaint();
            repaint();
        }
    }

    private float animGet(String key, float def) {
        Float v = anim.get(key);
        return v == null ? def : v.floatValue();
    }

    private void animSet(String key, float target) {
        float cur = animGet(key, target);
        float next = lerp(cur, target, 0.22f);
        if (Math.abs(next - target) < 0.01f) next = target;
        anim.put(key, next);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static Color mix(Color a, Color b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        return new Color(
                Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t),
                Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t));
    }

    private static Color alpha(Color c, float a) {
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, Math.round(255 * a))));
    }

    // ---- data -----------------------------------------------------------------------------------

    private void refresh() {
        String prevPid = null;
        int prev = list.getSelectedIndex();
        if (prev >= 0 && prev < games.size()) prevPid = games.get(prev).id();

        games = Launcher.games();
        model.clear();
        for (VirtualMachineDescriptor d : games) {
            boolean likely = Launcher.likelyGame(d);
            String details = likely ? Launcher.processDetails(d.id()) : null;
            String source = mergeDisplay(d.displayName(), details);
            model.addElement(new Game(d.id(), prettyName(source), detailLine(source, d.id(), likely), likely));
        }
        status.setForeground(DIM);
        if (games.isEmpty()) {
            status.setText(Text.s("Tm8gTWluZWNyYWZ0IGluc3RhbmNlIGZvdW5kLiBTdGFydCB0aGUgZ2FtZSwgdGhlbiBwcmVzcyBSZWZyZXNoLg=="));
            found.setText(Text.s("MCBGT1VORA=="));
            attach.setEnabled(false);
        } else {
            int likelyCount = 0;
            for (VirtualMachineDescriptor d : games) if (Launcher.likelyGame(d)) likelyCount++;
            int select = 0;
            if (prevPid != null) {
                for (int i = 0; i < games.size(); i++) {
                    if (games.get(i).id().equals(prevPid)) { select = i; break; }
                }
            }
            list.setSelectedIndex(select);
            if (likelyCount > 0) {
                status.setText(likelyCount == 1
                        ? Text.s("MSBNaW5lY3JhZnQgaW5zdGFuY2UgZm91bmQuIFNlbGVjdCBpdCBhbmQgcHJlc3MgSW5qZWN0Lg==")
                        : likelyCount + Text.s("IE1pbmVjcmFmdCBpbnN0YW5jZXMgZm91bmQuIFNlbGVjdCBvbmUgYW5kIHByZXNzIEluamVjdC4="));
            } else {
                status.setText(games.size() + Text.s("IEphdmEgcHJvY2VzcyhlcykgZm91bmQgKG5vIE1pbmVjcmFmdCBuYW1lIGRldGVjdGVkKS4gU2VsZWN0IHlvdXIgZ2FtZSBpbnN0YW5jZSBhbmQgcHJlc3MgSW5qZWN0Lg=="));
            }
            found.setText(games.size() + Text.s("IEZPVU5E"));
            attach.setEnabled(true);
        }
        refreshAt = System.currentTimeMillis();
        // reset row animations so they re-stagger
        for (int i = 0; i < 32; i++) { anim.put("row:" + i, 0f); anim.put("sel:" + i, 0f); }
        list.repaint();
    }

    private void attachSelected() {
        int i = list.getSelectedIndex();
        if (i < 0 || i >= games.size()) return;
        String pid = games.get(i).id();
        attach.setEnabled(false);
        status.setForeground(DIM);
        status.setText(Text.s("QXR0YWNoaW5nIHRvIHBpZCA=") + pid + Text.s("Li4u"));
        new Thread(() -> {
            String msg;
            boolean ok = true;
            try {
                msg = Launcher.attach(pid);
            } catch (Throwable t) {
                ok = false;
                String m = t.getMessage();
                if (m == null || m.isBlank()) m = String.valueOf(t);
                String lower = m.toLowerCase();
                msg = (lower.startsWith("injection failed") || lower.contains("incompatible") || lower.contains("already"))
                        ? m : Text.s("SW5qZWN0aW9uIGZhaWxlZDog") + m;
            }
            final String text = msg;
            final boolean good = ok;
            SwingUtilities.invokeLater(() -> {
                status.setForeground(good ? OK : BAD);
                status.setText(text);
                attach.setEnabled(true);
            });
        }, Text.s("bG9zdHNreS1hdHRhY2g=")).start();
    }

    private static String prettyName(String display) {
        if (display == null || display.isBlank()) return "Minecraft Instance";
        String raw = display.trim();
        String lower = raw.toLowerCase();
        String version = extractVersion(raw);
        String type = detectType(lower);

        if (version != null) {
            if (!type.isEmpty()) return "Minecraft " + version + " (" + type + ")";
            return "Minecraft " + version;
        }
        if (!type.isEmpty()) return "Minecraft (" + type + ")";

        String name = raw;
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && dot + 1 < name.length()) name = name.substring(dot + 1);
        int space = name.indexOf(' ');
        if (space > 0) name = name.substring(0, space);
        if (name.equalsIgnoreCase("Main") || name.equalsIgnoreCase("KnotClient")) return "Minecraft";
        if (name.isBlank()) return "Minecraft Instance";
        if (looksRandom(name)) return "Minecraft Instance";
        return "Minecraft (" + name + ")";
    }

    private static String detailLine(String display, String pid, boolean likely) {
        String type = detectType(display == null ? "" : display.toLowerCase());
        String v = extractVersion(display);
        StringBuilder sb = new StringBuilder();
        sb.append("PID ").append(pid);
        if (v != null) sb.append("  |  ").append("MC ").append(v);
        if (!type.isEmpty()) sb.append("  |  ").append(type);
        if (!likely) sb.append("  |  Java process");
        return sb.toString();
    }

    private static String detectType(String lower) {
        if (lower == null) return "";
        if (lower.contains("fabric") || lower.contains("knot")) return "Fabric";
        if (lower.contains("quilt")) return "Quilt";
        if (lower.contains("forge") || lower.contains("modlauncher")) return "Forge";
        if (lower.contains("lunar")) return "Lunar";
        if (lower.contains("feather")) return "Feather";
        if (lower.contains("badlion")) return "Badlion";
        if (lower.contains("labymod")) return "LabyMod";
        if (lower.contains("prism")) return "Prism";
        if (lower.contains("multimc")) return "MultiMC";
        if (lower.contains("vanilla") || lower.contains("net.minecraft.client.main.main")) return "Vanilla";
        if (lower.contains("minecraft")) return "Minecraft";
        return "";
    }

    private static String extractVersion(String s) {
        if (s == null) return null;
        // Common launcher arg: --version 1.20.4 / --version 26.2 / --version fabric-loader-...
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("--version\\s+([^\\s\"]+)").matcher(s);
        if (m.find()) {
            String v = m.group(1);
            String fromToken = extractVersionToken(v);
            if (fromToken != null) return fromToken;
            // If token itself is useful (e.g. 26.2), return it
            if (v.matches("\\d+(?:\\.\\d+){1,3}")) return v;
        }
        // Prefer explicit MC-like versions (1.x.y, 26.2, 24w10a etc.)
        String t = extractVersionToken(s);
        if (t != null) return t;
        m = java.util.regex.Pattern.compile("(?<!\\w)(\\d{2}w\\d{2}[a-z])(?!\\w)").matcher(s);
        if (m.find()) return m.group(1);
        return null;
    }

    private static String extractVersionToken(String s) {
        if (s == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?<!\\d)(1\\.\\d{1,2}(?:\\.\\d{1,2})?)(?!\\d)").matcher(s);
        if (m.find()) return m.group(1);
        m = java.util.regex.Pattern.compile("(?<!\\d)(2\\d\\.\\d{1,2}(?:\\.\\d{1,2})?)(?!\\d)").matcher(s);
        if (m.find()) return m.group(1);
        return null;
    }

    private static boolean looksRandom(String name) {
        if (name == null || name.length() < 6) return false;
        int letters = 0, digits = 0;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isLetter(c)) letters++;
            else if (Character.isDigit(c)) digits++;
        }
        // a long alnum token with no spaces and mixed letters/digits is likely a launcher hash
        return digits > 0 && letters > 0 && name.length() >= 10 && !name.contains(" ");
    }

    private static String mergeDisplay(String display, String details) {
        String d = display == null ? "" : display.trim();
        String p = details == null ? "" : details.trim();
        if (p.isEmpty()) return d;
        if (d.isEmpty()) return p;
        // Prefer details for version extraction, keep display for type/name hints.
        return d + " " + p;
    }

    // ---- surfaces -------------------------------------------------------------------------------

    private final class Surface extends JPanel {
        Surface() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(BG);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 22, 22);
            g2.setColor(EDGE_STRONG);
            g2.setStroke(new BasicStroke(1f));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 22, 22);
            g2.dispose();
        }
    }

    private final class Header extends JPanel {
        private final JButton close = new CloseButton();
        private Point dragAt, winAt;

        Header() {
            setOpaque(false);
            setLayout(null);
            setPreferredSize(new Dimension(10, 178));
            close.setBounds(0, 0, 30, 30);
            add(close);
            close.addActionListener(e -> dispose());
            addMouseListener(drag);
            addMouseMotionListener(drag);
            setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }

        @Override
        public void doLayout() {
            close.setBounds(getWidth() - 30, 18, 30, 30);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            float in = Math.max(0f, Math.min(1f, intro));

            // eyebrow
            g2.setFont(TINY);
            g2.setColor(new Color(FAINT.getRed(), FAINT.getGreen(), FAINT.getBlue(), Math.round(255 * in)));
            g2.drawString(Text.s("TUlORUNSQUZUIENMSUVOVA=="), 2, 23);

            // wordmark: silver gradient, wide tracking, subtle intro slide
            int baseline = 96 + Math.round((1f - in) * 8);
            int tw = trackedWidth(g2, Text.s("TE9TVFNLWQ=="), DISPLAY, 13);
            int x = (w - tw) / 2;
            g2.setFont(DISPLAY);
            int glow = 120 + Math.round(30 * (float) (0.5 + 0.5 * Math.sin(pulse)));
            g2.setPaint(new GradientPaint(0, baseline - 40, new Color(255, 255, 255, Math.round(255 * in)),
                    0, baseline + 4, new Color(glow, glow, Math.min(255, glow + 8), Math.round(255 * in))));
            FontMetrics fm = g2.getFontMetrics(DISPLAY);
            String mark = Text.s("TE9TVFNLWQ==");
            for (int i = 0; i < mark.length(); i++) {
                String ch = Character.toString(mark.charAt(i));
                float lift = (float) Math.sin(pulse * 0.9f + i * 0.35f) * 1.2f;
                g2.drawString(ch, x, Math.round(baseline - lift * in * 0.4f));
                x += fm.stringWidth(ch) + 13;
            }

            // subtitle with hairline rules
            String sub = Text.s("UFJFTUlVTSBDTElFTlQ=");
            g2.setFont(HEAD);
            int sw = trackedWidth(g2, sub, HEAD, 4);
            tracked(g2, sub, w / 2, 122, HEAD, 4, new Color(DIM.getRed(), DIM.getGreen(), DIM.getBlue(), Math.round(255 * in)));
            g2.setColor(new Color(EDGE.getRed(), EDGE.getGreen(), EDGE.getBlue(), Math.round(EDGE.getAlpha() * in)));
            int lineW = 56 + Math.round(10 * (float) (0.5 + 0.5 * Math.sin(pulse * 0.7f)));
            g2.drawLine(w / 2 - sw / 2 - lineW, 118, w / 2 - sw / 2 - 14, 118);
            g2.drawLine(w / 2 + sw / 2 + 14, 118, w / 2 + sw / 2 + lineW, 118);

            // footer rule
            g2.setColor(new Color(EDGE.getRed(), EDGE.getGreen(), EDGE.getBlue(), Math.round(EDGE.getAlpha() * in)));
            g2.drawLine(0, 158, w, 158);

            // subtle moving highlight
            int hx = (int) ((w * 0.2f) + (w * 0.6f) * (0.5f + 0.5f * Math.sin(pulse * 0.45f)));
            g2.setPaint(new GradientPaint(hx - 80, 0, new Color(255, 255, 255, 0),
                    hx, 0, new Color(255, 255, 255, Math.round(18 * in))));
            g2.drawLine(Math.max(0, hx - 80), 158, hx, 158);
            g2.setPaint(new GradientPaint(hx, 0, new Color(255, 255, 255, Math.round(18 * in)),
                    hx + 80, 0, new Color(255, 255, 255, 0)));
            g2.drawLine(hx, 158, Math.min(w, hx + 80), 158);
            g2.dispose();
        }
    }

    // list that draws its own empty state
    private final class GameList extends JList<Game> {
        GameList(DefaultListModel<Game> m) {
            super(m);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getModel().getSize() != 0) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int cy = getHeight() / 2;
            float bob = (float) Math.sin(pulse * 0.8f) * 3f;
            if (ICON != null) {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                float a = 0.72f + 0.10f * (float) (0.5 + 0.5 * Math.sin(pulse * 0.9f));
                g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, a));
                g2.drawImage(ICON, getWidth() / 2 - 24, Math.round(cy - 76 + bob), 48, 48, null);
                g2.setComposite(java.awt.AlphaComposite.SrcOver);
            }
            // soft pulse ring
            int ring = 38 + Math.round(4 * (float) (0.5 + 0.5 * Math.sin(pulse * 0.9f)));
            g2.setColor(new Color(255, 255, 255, 18));
            g2.drawOval(getWidth() / 2 - ring, Math.round(cy - 52 + bob) - ring + 24, ring * 2, ring * 2);
            tracked(g2, Text.s("Tk8gSU5TVEFOQ0UgRk9VTkQ="), getWidth() / 2, cy - 4, HEAD, 3,
                    new Color(DIM.getRed(), DIM.getGreen(), DIM.getBlue(), 180 + Math.round(40 * (float) (0.5 + 0.5 * Math.sin(pulse * 0.7f)))));
            g2.dispose();
        }
    }

    private final class Row extends JPanel implements ListCellRenderer<Game> {
        private final JLabel detail = new JLabel();
        private final JLabel title = new JLabel();
        private final JLabel badge = new JLabel();
        private boolean selected, hovered, likely;
        private int index = -1;

        Row() {
            setOpaque(false);
            setLayout(new BorderLayout(0, 2));
            setBorder(new EmptyBorder(8, 16, 8, 14));
            detail.setFont(TINY);
            detail.setForeground(FAINT);
            title.setFont(BODY);
            title.setForeground(TEXT);
            badge.setFont(TINY);
            badge.setForeground(DIM);
            JPanel top = new JPanel(new BorderLayout(8, 0));
            top.setOpaque(false);
            top.add(detail, BorderLayout.WEST);
            top.add(badge, BorderLayout.EAST);
            add(top, BorderLayout.NORTH);
            add(title, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends Game> l, Game g, int i,
                                                      boolean sel, boolean focus) {
            index = i;
            selected = sel;
            hovered = i == hoverRow;
            likely = g.likely();
            detail.setText(g.detail());
            title.setText(g.title());
            badge.setText(likely ? "MINECRAFT" : "JAVA");
            badge.setForeground(likely ? new Color(0xD8D8DE) : FAINT);
            return this;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth(), h = getHeight();
            float hov = animGet("row:" + index, hovered ? 1f : 0f);
            float sel = animGet("sel:" + index, selected ? 1f : 0f);
            float reveal = 1f;
            if (index >= 0) {
                float t = (System.currentTimeMillis() - refreshAt - index * 55f) / 180f;
                reveal = Math.max(0f, Math.min(1f, t));
            }
            int slide = Math.round((1f - reveal) * 10f);
            g2.translate(0, slide);
            g2.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.35f + 0.65f * reveal));
            if (sel > 0.01f) {
                g2.setColor(mix(PANEL, PANEL_HOVER, Math.min(1f, sel)));
                g2.fillRoundRect(1, 2, w - 2, h - 5, 10, 10);
                g2.setColor(mix(EDGE, EDGE_STRONG, Math.min(1f, sel)));
                g2.drawRoundRect(1, 2, w - 3, h - 6, 10, 10);
                g2.setColor(new Color(ACCENT.getRed(), ACCENT.getGreen(), ACCENT.getBlue(), Math.round(90 + 150 * Math.min(1f, sel))));
                g2.fillRoundRect(1, 10, 2, h - 20, 2, 2);
                // animated selection sheen
                int sheenX = 10 + (int) ((w - 40) * (0.5f + 0.5f * (float) Math.sin(pulse * 0.8f)));
                g2.setColor(new Color(255, 255, 255, Math.round(18 * sel)));
                g2.fillRoundRect(sheenX, 3, 36, h - 7, 8, 8);
            }
            if (hov > 0.01f && sel < 0.99f) {
                float a = hov * (1f - Math.min(1f, sel));
                g2.setColor(new Color(255, 255, 255, Math.round(8 + 14 * a)));
                g2.fillRoundRect(1, 2, w - 2, h - 5, 10, 10);
                g2.setColor(new Color(255, 255, 255, Math.round(20 * a)));
                g2.drawRoundRect(1, 2, w - 3, h - 6, 10, 10);
            }
            // subtle left accent for likely MC instances
            if (likely) {
                int alphaA = Math.round(35 + 50 * Math.max(hov, sel));
                g2.setColor(new Color(255, 255, 255, Math.min(120, alphaA)));
                g2.fillRoundRect(1, 14, 2, h - 28, 2, 2);
            }
            g2.dispose();
            Graphics2D g3 = (Graphics2D) g.create();
            g3.translate(0, slide);
            g3.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.35f + 0.65f * reveal));
            super.paintComponent(g3);
            g3.dispose();
        }
    }

    private static final class CloseButton extends JButton {
        private boolean hover;
        private float hoverAmt = 0f;

        CloseButton() {
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) { hover = true; }
                @Override
                public void mouseExited(MouseEvent e) { hover = false; }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            hoverAmt = lerp(hoverAmt, hover ? 1f : 0f, 0.25f);
            if (Math.abs(hoverAmt - (hover ? 1f : 0f)) < 0.01f) hoverAmt = hover ? 1f : 0f;
            if (hoverAmt > 0.01f) {
                g2.setColor(alpha(HOVER, 0.07f * hoverAmt));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 9, 9);
            }
            g2.setColor(mix(FAINT, Color.WHITE, hoverAmt));
            g2.setStroke(new BasicStroke(1.4f));
            int cx = getWidth() / 2, cy = getHeight() / 2;
            int r = 5;
            double rot = hoverAmt * Math.PI * 0.25; // subtle rotate on hover
            g2.rotate(rot, cx, cy);
            g2.drawLine(cx - r, cy - r, cx + r, cy + r);
            g2.drawLine(cx + r, cy - r, cx - r, cy + r);
            g2.dispose();
        }
    }

    private static final class FlatButton extends JButton {
        private final boolean primary;
        private boolean hover;
        private float hoverAmt = 0f;
        private float pressAmt = 0f;

        FlatButton(String label, boolean primary) {
            super(label);
            this.primary = primary;
            setOpaque(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setFont(HEAD);
            setForeground(primary ? new Color(0x070709) : Color.WHITE);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hover = true; }
                @Override public void mouseExited(MouseEvent e) { hover = false; pressAmt = 0f; }
                @Override public void mousePressed(MouseEvent e) { pressAmt = 1f; }
                @Override public void mouseReleased(MouseEvent e) { pressAmt = 0f; }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            hoverAmt = lerp(hoverAmt, hover && isEnabled() ? 1f : 0f, 0.25f);
            if (Math.abs(hoverAmt - ((hover && isEnabled()) ? 1f : 0f)) < 0.01f) hoverAmt = (hover && isEnabled()) ? 1f : 0f;
            pressAmt = lerp(pressAmt, 0f, 0.18f);
            boolean on = isEnabled();
            int w = getWidth(), h = getHeight();
            int inset = Math.round(pressAmt * 1.5f);
            int bx = inset, by = inset, bw = w - inset * 2, bh = h - inset * 2;
            if (primary) {
                Color base = !on ? new Color(0x2A2A30) : mix(ACCENT, Color.WHITE, hoverAmt);
                g2.setColor(base);
                g2.fillRoundRect(bx, by, bw, bh, 10, 10);
                if (on && hoverAmt > 0.01f) {
                    g2.setColor(new Color(255, 255, 255, Math.round(28 * hoverAmt)));
                    g2.fillRoundRect(bx, by, bw, Math.max(1, bh / 2), 10, 10);
                }
                g2.setColor(!on ? FAINT : new Color(0x070709));
            } else {
                g2.setColor(mix(new Color(0x0C0C0F), new Color(0x1B1B1F), hoverAmt));
                g2.fillRoundRect(bx, by, bw, bh, 10, 10);
                g2.setColor(mix(EDGE, EDGE_STRONG, hoverAmt));
                g2.drawRoundRect(bx, by, bw - 1, bh - 1, 10, 10);
                if (on && hoverAmt > 0.01f) {
                    g2.setColor(new Color(255, 255, 255, Math.round(10 * hoverAmt)));
                    g2.drawLine(bx + 10, by + 1, bx + bw - 10, by + 1);
                }
                g2.setColor(on ? TEXT : FAINT);
            }
            String t = getText();
            FontMetrics fm = g2.getFontMetrics(HEAD);
            int tw = trackedWidth(g2, t, HEAD, 1);
            int x = (w - tw) / 2;
            int y = (h - fm.getHeight()) / 2 + fm.getAscent();
            g2.setFont(HEAD);
            for (int i = 0; i < t.length(); i++) {
                String ch = Character.toString(t.charAt(i));
                g2.drawString(ch, x, y);
                x += fm.stringWidth(ch) + 1;
            }
            g2.dispose();
        }
    }

    private static final class ThinScroll extends BasicScrollBarUI {
        @Override
        protected void configureScrollBarColors() {
            thumbColor = new Color(0x4A4A52);
            trackColor = BG;
        }

        @Override
        protected JButton createDecreaseButton(int orientation) {
            return zeroButton();
        }

        @Override
        protected JButton createIncreaseButton(int orientation) {
            return zeroButton();
        }

        private static JButton zeroButton() {
            JButton b = new JButton();
            b.setPreferredSize(new Dimension(0, 0));
            b.setMinimumSize(new Dimension(0, 0));
            b.setMaximumSize(new Dimension(0, 0));
            return b;
        }

        @Override
        protected void paintTrack(Graphics g, JComponent c, java.awt.Rectangle r) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(0x12FFFFFF, true));
            g2.fillRoundRect(r.x + 2, r.y, 4, r.height, 4, 4);
            g2.dispose();
        }

        @Override
        protected void paintThumb(Graphics g, JComponent c, java.awt.Rectangle r) {
            if (r.isEmpty() || !scrollbar.isEnabled()) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(isDragging ? new Color(0x8A8A92) : new Color(0x4A4A52));
            g2.fillRoundRect(r.x + 2, r.y, 4, r.height, 4, 4);
            g2.dispose();
        }
    }
}

package com.nowplaying;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;

/**
 * One custom on-screen text (Custom Minecraft Text). Text between *stars* uses the accent colour.
 * Position is the top-left corner in scaled GUI pixels; rotation turns it around its centre.
 */
public class TextDisplay {
    public static final String[] ANIMS = {"Static", "Fade in", "Typing", "Floating", "Glow pulse"};
    public static final String[] PANELS = {"None", "Rounded", "Glass", "Pixel frame", "Banner"};
    public static final String[] STYLE_NAMES = {"Cloudzz Title", "Minecraft Sign", "Neon Glow", "Clean Caption", "Pixel Banner", "Gold Announcement"};

    public String name = "Text";
    public String text = "Welcome to the *Cloudzz* stream!";
    public boolean visible = true;

    public int font = 0;
    public String customFont = "";
    public float size = 1.5f;
    public boolean bold = false;
    public int color = 0xFFFFFF;
    public int accentColor = 0xA855F7;
    public float textOpacity = 1f;

    public boolean outline = false;
    public int outlineColor = 0x1E1030;
    public boolean shadow = true;
    public float glow = 0f;
    public int glowColor = 0xA855F7;

    public float letterSpacing = 0f;
    public float lineSpacing = 2f;
    public int align = 0;            // 0 left, 1 center, 2 right
    public int width = 0;            // wrap width in text pixels; 0 = no wrapping

    public int panel = 0;
    public int panelColor = 0x120A1E;
    public float panelOpacity = 0.6f;

    public float x = 20, y = 20;
    public float scale = 1f;
    public float rotation = 0f;      // degrees

    public int anim = 0;
    public float animSpeed = 1f;

    public transient long shownAt = 0;

    public TextDisplay copy() {
        TextDisplay c = new TextDisplay();
        Cfg.copy(this, c);
        return c;
    }

    void sanitize() {
        if (name == null) name = "Text";
        if (text == null) text = "";
        if (customFont == null) customFont = "";
        font = Math.max(0, Math.min(LyricsStyle.FONTS.length - 1, font));
        align = Math.max(0, Math.min(2, align));
        anim = Math.max(0, Math.min(ANIMS.length - 1, anim));
        panel = Math.max(0, Math.min(PANELS.length - 1, panel));
        width = Math.max(0, Math.min(600, width));
    }

    /** Copies only the look (not text, name or position) from a built-in style. */
    public void applyStyle(int i) {
        TextDisplay s = new TextDisplay();
        switch (i) {
            case 1 -> { s.color = 0x3F2A14; s.accentColor = 0x7C2D12; s.shadow = false; s.panel = 3; s.panelColor = 0xB58A55; s.panelOpacity = 1f; s.glow = 0f; }
            case 2 -> { s.color = 0x67E8F9; s.accentColor = 0xFF2BD6; s.bold = true; s.outline = false; s.glow = 0.9f; s.glowColor = 0x22D3EE; s.panel = 0; s.anim = 4; }
            case 3 -> { s.color = 0xF5F5F5; s.accentColor = 0x93C5FD; s.shadow = true; s.panel = 2; s.panelColor = 0x0B0B10; s.panelOpacity = 0.45f; s.size = 1.2f; }
            case 4 -> { s.color = 0xFFFFFF; s.accentColor = 0xFACC15; s.bold = true; s.outline = true; s.outlineColor = 0x000000; s.panel = 4; s.panelColor = 0x7C3AED; s.panelOpacity = 0.9f; }
            case 5 -> { s.color = 0xFDE68A; s.accentColor = 0xFFFFFF; s.bold = true; s.outline = true; s.outlineColor = 0x713F12; s.glow = 0.5f; s.glowColor = 0xF59E0B; s.panel = 0; s.anim = 3; }
            default -> { s.color = 0xF3E8FF; s.accentColor = 0xA855F7; s.bold = true; s.outline = true; s.outlineColor = 0x2E1065; s.glow = 0.45f; s.glowColor = 0xA855F7; s.panel = 1; s.panelColor = 0x120A1E; s.panelOpacity = 0.55f; }
        }
        font = s.font; size = s.size; bold = s.bold; color = s.color; accentColor = s.accentColor;
        outline = s.outline; outlineColor = s.outlineColor; shadow = s.shadow; glow = s.glow; glowColor = s.glowColor;
        panel = s.panel; panelColor = s.panelColor; panelOpacity = s.panelOpacity; anim = s.anim;
    }

    // =====================================================================================
    // Layout + drawing
    // =====================================================================================
    /** A laid-out line: characters and whether each one is accent-coloured. */
    record Line(String chars, boolean[] accent, float width) {}

    private Style style() {
        return AlertDesigns.fontStyle(font, customFont).withBold(bold);
    }

    List<Line> layout(TextRenderer tr) {
        Style st = style();
        List<Line> out = new ArrayList<>();
        boolean acc = false;
        for (String raw : text.split("\n", -1)) {
            StringBuilder cs = new StringBuilder();
            List<Boolean> flags = new ArrayList<>();
            for (int i = 0; i < raw.length(); i++) {
                char ch = raw.charAt(i);
                if (ch == '*') { acc = !acc; continue; }
                cs.append(ch);
                flags.add(acc);
            }
            // optional word wrap
            String s = cs.toString();
            int start = 0;
            while (start <= s.length()) {
                int end = s.length();
                if (width > 0) {
                    float w = 0;
                    int lastSpace = -1;
                    for (int i = start; i < s.length(); i++) {
                        if (s.charAt(i) == ' ') lastSpace = i;
                        w += cw(tr, st, s.charAt(i)) + letterSpacing;
                        if (w > width && i > start) { end = lastSpace > start ? lastSpace : i; break; }
                    }
                }
                String part = s.substring(start, end);
                boolean[] f = new boolean[part.length()];
                for (int i = 0; i < f.length; i++) f[i] = flags.get(start + i);
                out.add(new Line(part, f, lineWidth(tr, st, part)));
                if (end >= s.length()) break;
                start = s.charAt(end) == ' ' ? end + 1 : end;
            }
        }
        return out;
    }

    private float lineWidth(TextRenderer tr, Style st, String s) {
        float w = 0;
        for (int i = 0; i < s.length(); i++) w += cw(tr, st, s.charAt(i)) + (i + 1 < s.length() ? letterSpacing : 0);
        return w;
    }

    private static int cw(TextRenderer tr, Style st, char c) {
        return tr.getWidth(Text.literal(String.valueOf(c)).setStyle(st));
    }

    /** Unscaled block size {w, h} of the text (without the panel padding). */
    float[] size(TextRenderer tr) {
        List<Line> lines = layout(tr);
        float w = 0;
        for (Line l : lines) w = Math.max(w, l.width());
        float h = lines.size() * (9 + lineSpacing) - lineSpacing;
        return new float[]{w, h};
    }

    /** On-screen size of the whole display including its panel, in GUI pixels. */
    float[] screenSize(TextRenderer tr) {
        float[] s = size(tr);
        float k = size * scale;
        float pad = panel == 0 ? 0 : 6;
        return new float[]{(s[0] + 2 * pad) * k, (s[1] + 2 * pad) * k};
    }

    /** Draws it somewhere else (menu preview) without changing its saved position or scale. */
    void drawAt(DrawContext ctx, TextRenderer tr, long now, float alphaMul, float px, float py, float k) {
        float ox = x, oy = y, os = scale;
        x = px;
        y = py;
        scale = k;
        try { draw(ctx, tr, now, alphaMul); } finally { x = ox; y = oy; scale = os; }
    }

    void draw(DrawContext ctx, TextRenderer tr, long now, float alphaMul) {
        if (shownAt == 0) shownAt = now;
        long t = now - shownAt;
        List<Line> lines = layout(tr);
        float[] sz = size(tr);
        float pad = panel == 0 ? 0 : 6;
        float k = size * scale;
        float bw = sz[0] + 2 * pad, bh = sz[1] + 2 * pad;
        int total = 0;
        for (Line l : lines) total += l.chars().length();

        float a = textOpacity * alphaMul, dy = 0, glowMul = 1f;
        int reveal = Integer.MAX_VALUE;
        float sp = Math.max(0.1f, animSpeed);
        switch (anim) {
            case 1 -> a *= Math.min(1f, t / (600f / sp));
            case 2 -> {
                long cycle = (long) ((total * 60 + 4000) / sp);
                long tt = t % Math.max(1, cycle);
                reveal = (int) Math.min(total, tt * sp / 60);
            }
            case 3 -> dy = (float) Math.sin(t / (500.0 / sp)) * 3f;
            case 4 -> glowMul = 0.45f + 0.55f * (0.5f + 0.5f * (float) Math.sin(t / (320.0 / sp)));
            default -> { }
        }
        if (a <= 0.01f) return;

        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(x + bw * k / 2f, y + bh * k / 2f + dy);
        if (rotation != 0) m.rotate((float) Math.toRadians(rotation));
        m.scale(k, k);
        m.translate(-bw / 2f, -bh / 2f);
        ScreenCanvas c = new ScreenCanvas(ctx, tr);
        drawPanel(c, bw, bh, a);

        Style st = style();
        int shown = 0;
        for (int li = 0; li < lines.size(); li++) {
            Line l = lines.get(li);
            float lx = pad + (align == 0 ? 0 : (align == 1 ? (sz[0] - l.width()) / 2f : sz[0] - l.width()));
            float ly = pad + li * (9 + lineSpacing);
            for (int i = 0; i < l.chars().length(); i++, shown++) {
                char ch = l.chars().charAt(i);
                if (shown >= reveal) break;
                int w = cw(tr, st, ch);
                if (ch != ' ') drawChar(c, ctx, tr, st, ch, lx, ly, l.accent()[i] ? accentColor : color, a, glowMul);
                lx += w + letterSpacing;
            }
        }
        // typing cursor
        if (anim == 2 && reveal < total && (t / 400) % 2 == 0) {
            c.fill(bw - pad + 1, pad + sz[1] - 8, bw - pad + 2, pad + sz[1], AlertDesigns.fa(color, a));
        }
        m.popMatrix();
    }

    private void drawPanel(Canvas c, float w, float h, float a) {
        int bg = AlertDesigns.fa(panelColor, panelOpacity * a);
        switch (panel) {
            case 1 -> c.roundRect(0, 0, w, h, 6, bg);
            case 2 -> {
                c.roundRect(0, 0, w, h, 6, bg);
                c.fill(4, 1, w - 4, 2, AlertDesigns.fa(0xFFFFFF, 0.18f * a));
                c.outline(0, 0, w, h, 6, 1, AlertDesigns.fa(0xFFFFFF, 0.22f * a));
            }
            case 3 -> {
                c.fill(0, 0, w, h, bg);
                int edge = AlertDesigns.fa(AlertDesigns.mix(panelColor, 0x000000, 0.45f), a);
                c.fill(0, 0, w, 2, edge);
                c.fill(0, h - 2, w, h, edge);
                c.fill(0, 0, 2, h, edge);
                c.fill(w - 2, 0, w, h, edge);
            }
            case 4 -> {
                c.fill(4, 0, w - 4, h, bg);
                for (int i = 0; i < 4; i++) {   // notched banner ends
                    float inset = Math.abs(h / 2f - (i + 0.5f) * h / 4f) / (h / 2f) * 4;
                    c.fill(inset, i * h / 4f, 4, (i + 1) * h / 4f, bg);
                    c.fill(w - 4, i * h / 4f, w - inset, (i + 1) * h / 4f, bg);
                }
                c.fill(4, h - 1, w - 4, h, AlertDesigns.fa(0x000000, 0.35f * a));
            }
            default -> { }
        }
    }

    private void drawChar(ScreenCanvas c, DrawContext ctx, TextRenderer tr, Style st, char ch, float x, float y, int rgb, float a, float glowMul) {
        Text t = Text.literal(String.valueOf(ch)).setStyle(st);
        if (glow > 0.01f) {
            int g = AlertDesigns.fa(glowColor, Math.min(1f, glow * glowMul * 0.35f) * a);
            for (int[] o : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-2, 0}, {2, 0}, {0, -2}, {0, 2}}) {
                c.text(t, x + o[0], y + o[1], 1f, g, false, 0);
            }
        }
        int outlineArgb = outline ? AlertDesigns.fa(outlineColor, a) : 0;
        c.text(t, x, y, 1f, AlertDesigns.fa(rgb, a), shadow && !outline, outlineArgb);
    }
}

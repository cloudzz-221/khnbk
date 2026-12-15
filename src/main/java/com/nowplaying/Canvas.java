package com.nowplaying;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * One small drawing API used by the follow alerts, lyrics decorations and custom text, so the same design code
 * draws on the HUD (ScreenCanvas) and as a flat panel in the 3D world (WorldCanvas).
 * Coordinates are local units; push/translate/scale move the local origin.
 */
public interface Canvas {
    TextRenderer font();

    void fill(float x1, float y1, float x2, float y2, int argb);

    /** Text at (x, y) with its own scale; outlineArgb 0 = no outline. */
    void text(Text t, float x, float y, float scale, int argb, boolean shadow, int outlineArgb);

    /** Square image (album art / profile picture); shape 0 circle, 1 rounded, 2 square. */
    void image(Identifier id, float x, float y, float size, int shape, int argb);

    boolean supportsImages();

    void push();

    void pop();

    void translate(float dx, float dy);

    void scale(float k);

    default float width(Text t, float scale) {
        return font().getWidth(t) * scale;
    }

    // ---------- shapes built from fills ----------
    private static float cut(float r, double dy) {
        return (float) Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy)));
    }

    private static float inset(int i, int h, float r) {
        if (r <= 0) return 0;
        if (i < r) return cut(r, r - i - 0.5);
        if (i >= h - r) return cut(r, i - (h - r) + 0.5);
        return 0;
    }

    default void roundRect(float x, float y, float w, float h, float r, int argb) {
        if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
        int ri = Math.round(Math.max(0, Math.min(r, Math.min(w, h) / 2f)));
        if (ri <= 0) { fill(x, y, x + w, y + h, argb); return; }
        fill(x, y + ri, x + w, y + h - ri, argb);
        for (int i = 0; i < ri; i++) {
            float in = cut(ri, ri - i - 0.5);
            fill(x + in, y + i, x + w - in, y + i + 1, argb);
            fill(x + in, y + h - 1 - i, x + w - in, y + h - i, argb);
        }
    }

    /** Rounded ring of thickness t, merged into as few fills as possible. */
    default void outline(float x, float y, float w, float h, float r, float t, int argb) {
        int hi = Math.round(h), ti = Math.max(1, Math.round(t));
        if (w <= 2 || hi <= 2 || (argb >>> 24) == 0) return;
        float rr = Math.max(0, Math.min(r, Math.min(w, h) / 2f));
        int runStart = 0;
        float runO = -1, runI = -1;
        boolean runFull = false;
        for (int i = 0; i <= hi; i++) {
            float o = 0, in = 0;
            boolean full = false;
            if (i < hi) {
                o = inset(i, hi, rr);
                full = i < ti || i >= hi - ti;
                if (!full) in = inset(i - ti, hi - 2 * ti, Math.max(0, rr - ti)) + ti;
            }
            boolean same = i < hi && o == runO && in == runI && full == runFull;
            if (!same) {
                if (i > runStart && runO >= 0) {
                    if (runFull) fill(x + runO, y + runStart, x + w - runO, y + i, argb);
                    else {
                        fill(x + runO, y + runStart, x + runI, y + i, argb);
                        fill(x + w - runI, y + runStart, x + w - runO, y + i, argb);
                    }
                }
                runStart = i;
                runO = o;
                runI = in;
                runFull = full;
            }
        }
    }

    /** Pixel art from strings; runs of the same character are merged into one fill. */
    default void bitmap(String[] rows, float x, float y, float px, Map<Character, Integer> colors) {
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            int k = 0;
            while (k < row.length()) {
                char c = row.charAt(k);
                int e = k + 1;
                while (e < row.length() && row.charAt(e) == c) e++;
                Integer col = colors.get(c);
                if (col != null && (col >>> 24) != 0) fill(x + k * px, y + r * px, x + e * px, y + (r + 1) * px, col);
                k = e;
            }
        }
    }

    default void diamond(float cx, float cy, int r, int argb) {
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            fill(cx - half, cy + i, cx + half + 1, cy + i + 1, argb);
        }
    }

    default void sparkle(float cx, float cy, int r, int argb) {
        fill(cx, cy - r, cx + 1, cy + r + 1, argb);
        fill(cx - r, cy, cx + r + 1, cy + 1, argb);
        if (r >= 3) fill(cx - 1, cy - 1, cx + 2, cy + 2, argb);
    }
}

/** Draws onto the HUD / a screen. */
final class ScreenCanvas implements Canvas {
    private final DrawContext ctx;
    private final TextRenderer tr;

    ScreenCanvas(DrawContext ctx, TextRenderer tr) {
        this.ctx = ctx;
        this.tr = tr;
    }

    @Override public TextRenderer font() { return tr; }

    @Override
    public void fill(float x1, float y1, float x2, float y2, int argb) {
        if ((argb >>> 24) == 0) return;
        int a = Math.round(x1), b = Math.round(y1), c = Math.round(x2), d = Math.round(y2);
        if (c > a && d > b) ctx.fill(a, b, c, d, argb);
    }

    @Override
    public void text(Text t, float x, float y, float scale, int argb, boolean shadow, int outlineArgb) {
        if ((argb >>> 24) < 6) return;   // near-invisible text renders opaque in Minecraft
        if ((outlineArgb >>> 24) >= 6) {
            float o = scale;
            Gfx.text(ctx, tr, t, x - o, y, scale, outlineArgb, false);
            Gfx.text(ctx, tr, t, x + o, y, scale, outlineArgb, false);
            Gfx.text(ctx, tr, t, x, y - o, scale, outlineArgb, false);
            Gfx.text(ctx, tr, t, x, y + o, scale, outlineArgb, false);
        }
        Gfx.text(ctx, tr, t, x, y, scale, argb, shadow);
    }

    @Override
    public void image(Identifier id, float x, float y, float size, int shape, int argb) {
        int s = Math.round(size);
        int r = shape == 0 ? s / 2 : (shape == 1 ? Math.max(2, s / 5) : 0);
        Gfx.drawArt(ctx, id, Math.round(x), Math.round(y), s, r, argb);
    }

    @Override public boolean supportsImages() { return true; }

    @Override public void push() { ctx.getMatrices().pushMatrix(); }

    @Override public void pop() { ctx.getMatrices().popMatrix(); }

    @Override public void translate(float dx, float dy) { ctx.getMatrices().translate(dx, dy); }

    @Override public void scale(float k) { ctx.getMatrices().scale(k, k); }

    Matrix3x2fStack matrices() { return ctx.getMatrices(); }
}

/**
 * Draws a flat panel in the 3D world. The MatrixStack must already sit at the panel origin with the
 * text-style orientation (x right, y down, +z toward the viewer). Shapes are collected and sent as one
 * custom geometry command; each shape sits a hair closer to the viewer than the one before so they layer
 * in drawing order. Text goes through the normal text queue in front of the shapes drawn before it.
 */
final class WorldCanvas implements Canvas {
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float STEP = 0.004f;

    private final MatrixStack m;
    private final OrderedRenderCommandQueue q;
    private final TextRenderer tr;
    private final boolean seeThrough;
    private final List<float[]> quads = new ArrayList<>();
    private final List<Integer> colors = new ArrayList<>();
    private final List<float[]> stack = new ArrayList<>();
    private float ox = 0, oy = 0, s = 1, z = 0;

    WorldCanvas(MatrixStack m, OrderedRenderCommandQueue q, TextRenderer tr, boolean seeThrough) {
        this.m = m;
        this.q = q;
        this.tr = tr;
        this.seeThrough = seeThrough;
    }

    @Override public TextRenderer font() { return tr; }

    @Override
    public void fill(float x1, float y1, float x2, float y2, int argb) {
        if ((argb >>> 24) == 0 || x2 <= x1 || y2 <= y1) return;
        quads.add(new float[]{ox + x1 * s, oy + y1 * s, ox + x2 * s, oy + y2 * s, z});
        colors.add(argb);
        z += STEP;
    }

    @Override
    public void text(Text t, float x, float y, float scale, int argb, boolean shadow, int outlineArgb) {
        if ((argb >>> 24) < 6) return;
        z += STEP * 2;
        m.push();
        m.translate(ox + x * s, oy + y * s, z);
        float k = s * scale;
        m.scale(k, k, 1f);
        int outline = (outlineArgb >>> 24) >= 6 ? outlineArgb : 0;
        q.submitText(m, 0, 0, t.asOrderedText(), shadow && outline == 0,
                seeThrough ? net.minecraft.client.font.TextRenderer.TextLayerType.SEE_THROUGH : net.minecraft.client.font.TextRenderer.TextLayerType.NORMAL,
                FULL_BRIGHT, argb, 0, outline);
        m.pop();
        z += STEP * 2;
    }

    /** shortcut: images (profile pictures) are not drawn in the world; designs show their pixel icon instead. */
    @Override public void image(Identifier id, float x, float y, float size, int shape, int argb) {}

    @Override public boolean supportsImages() { return false; }

    @Override public void push() { stack.add(new float[]{ox, oy, s}); }

    @Override
    public void pop() {
        if (stack.isEmpty()) return;
        float[] p = stack.remove(stack.size() - 1);
        ox = p[0];
        oy = p[1];
        s = p[2];
    }

    @Override public void translate(float dx, float dy) { ox += dx * s; oy += dy * s; }

    @Override public void scale(float k) { s *= k; }

    /** Sends the collected shapes. Call once after drawing, with the MatrixStack still at the panel origin. */
    void flush() {
        if (quads.isEmpty()) return;
        final float[][] qs = quads.toArray(new float[0][]);
        final int[] cs = new int[colors.size()];
        for (int i = 0; i < cs.length; i++) cs[i] = colors.get(i);
        quads.clear();
        colors.clear();
        q.submitCustom(m, seeThrough ? RenderLayers.textBackgroundSeeThrough() : RenderLayers.textBackground(), (entry, vc) -> {
            for (int i = 0; i < qs.length; i++) {
                float[] r = qs[i];
                int c = cs[i];
                // same corner order as glyph quads (top-left, bottom-left, bottom-right, top-right)
                vc.vertex(entry, r[0], r[1], r[4]).color(c).light(FULL_BRIGHT);
                vc.vertex(entry, r[0], r[3], r[4]).color(c).light(FULL_BRIGHT);
                vc.vertex(entry, r[2], r[3], r[4]).color(c).light(FULL_BRIGHT);
                vc.vertex(entry, r[2], r[1], r[4]).color(c).light(FULL_BRIGHT);
            }
        });
    }
}

/** Screen-only "pixel dissolve": keeps a growing share of small blocks of every filled shape. */
final class DissolveCanvas implements Canvas {
    private static final int BLOCK = 4;
    private final Canvas in;
    private final float p;

    DissolveCanvas(Canvas in, float p) {
        this.in = in;
        this.p = p;
    }

    @Override public TextRenderer font() { return in.font(); }

    @Override
    public void fill(float x1, float y1, float x2, float y2, int argb) {
        if (p >= 1f) { in.fill(x1, y1, x2, y2, argb); return; }
        for (float bx = x1; bx < x2; bx += BLOCK) {
            for (float by = y1; by < y2; by += BLOCK) {
                int hx = Math.floorDiv(Math.round(bx), BLOCK), hy = Math.floorDiv(Math.round(by), BLOCK);
                int h = (hx * 73856093) ^ (hy * 19349663);
                float v = ((h >>> 8) & 0xFFFF) / 65535f;
                if (v < p) in.fill(bx, by, Math.min(x2, bx + BLOCK), Math.min(y2, by + BLOCK), argb);
            }
        }
    }

    @Override
    public void text(Text t, float x, float y, float scale, int argb, boolean shadow, int outlineArgb) {
        int a = Math.round(((argb >>> 24) & 0xFF) * p);
        int oa = Math.round(((outlineArgb >>> 24) & 0xFF) * p);
        in.text(t, x, y, scale, (a << 24) | (argb & 0xFFFFFF), shadow, (oa << 24) | (outlineArgb & 0xFFFFFF));
    }

    @Override public void image(Identifier id, float x, float y, float size, int shape, int argb) {
        int a = Math.round(((argb >>> 24) & 0xFF) * p);
        in.image(id, x, y, size, shape, (a << 24) | (argb & 0xFFFFFF));
    }

    @Override public boolean supportsImages() { return in.supportsImages(); }

    @Override public void push() { in.push(); }

    @Override public void pop() { in.pop(); }

    @Override public void translate(float dx, float dy) { in.translate(dx, dy); }

    @Override public void scale(float k) { in.scale(k); }
}

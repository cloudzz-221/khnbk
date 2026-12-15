package com.nowplaying;

import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.Map;
import java.util.Random;

/**
 * The four follow-alert designs: Cloudzz Purple, Overworld, Nether and The End.
 * All share the same banner size, crown, icon slot and the USERNAME / HAS JOINED / CLOUDZZ COMMUNITY layout,
 * and draw through Canvas so they work on the screen and in the world.
 */
final class AlertDesigns {
    private AlertDesigns() {}

    static final String HAS_JOINED = "HAS JOINED";
    static final String COMMUNITY = "CLOUDZZ COMMUNITY";

    static final String[] CROWN = {
            "O......OO......O",
            "OO....OFFO....OO",
            "OFO..OFFFFO..OFO",
            "OFFOOFFHHFFOOFFO",
            "OFFFFFFHHFFFFFFO",
            "OFFFFFFFFFFFFFFO",
            "OLLLLLLLLLLLLLLO",
            "ODDDDDDDDDDDDDDO",
            "OOOOOOOOOOOOOOOO"};

    static final String[] PERSON = {
            "....OOOOOO....",
            "...OFFFFFFO...",
            "..OFFHFFFFFO..",
            "..OFFFFFFFFO..",
            "..OFFFFFFFFO..",
            "...OFFFFFFO...",
            "....OOOOOO....",
            "..............",
            "...OOOOOOOO...",
            "..OFFFFFFFFO..",
            ".OFHFFFFFFFFO.",
            "OFFFFFFFFFFFFO",
            "OFFFFFFFFFFFFO",
            "OOOOOOOOOOOOOO"};

    /**
     * Draws one alert at the canvas origin. a = overall opacity; t = ms since the alert began appearing;
     * particleFade scales particles (0 hides them).
     */
    static void draw(Canvas c, AlertLook look, int design, String name, Identifier avatar,
                     float a, long t, int seed, float glowMul, float particleFade) {
        AlertStyle st = look.styles[Math.max(0, Math.min(3, design))];
        float w = look.width, h = look.height, r = st.corner;
        float k = st.decor ? st.decorIntensity : 0f;

        if (st.shadow > 0) c.roundRect(2, 4, w, h, r, fa(0x000000, st.shadow * 0.55f * a));
        if (design == 0 && particleFade > 0 && st.particles) cloudzzSquares(c, st, w, h, t, a * particleFade);
        glow(c, w, h, r, st.glow, st.glowIntensity * glowMul * a);
        if (st.bgEnabled) c.roundRect(0, 0, w, h, r, fa(st.bg, st.bgOpacity * a));

        if (k > 0) {
            switch (design) {
                case 1 -> overworldDecor(c, st, w, h, t, a * k);
                case 2 -> netherDecor(c, st, w, h, t, a * k);
                case 3 -> endDecor(c, st, w, h, t, a * k);
                default -> cloudzzDecor(c, st, w, h, t, a * k);
            }
        }

        c.outline(0, 0, w, h, r, st.borderThickness, fa(st.border, st.borderOpacity * a));
        if (st.borderThickness <= 2) c.outline(st.borderThickness, st.borderThickness, w - 2f * st.borderThickness, h - 2f * st.borderThickness,
                Math.max(0, r - st.borderThickness), 1, fa(st.border, 0.3f * st.borderOpacity * a));

        // icon slot
        float icon = Math.min(46, h - 22), ix = 14, iy = (h - icon) / 2f;
        boolean showAvatar = look.showProfile && avatar != null && c.supportsImages();
        switch (design) {
            case 1 -> grassBlock(c, ix, iy, icon, a);
            case 2 -> portal(c, ix, iy, icon, t, a);
            case 3 -> endCrystal(c, ix, iy, icon, t, a);
            default -> {
                if (!showAvatar) {
                    int px = Math.max(1, Math.round(icon / 14f));
                    float off = (icon - 14 * px) / 2f;
                    c.bitmap(PERSON, ix + off, iy + off, px, Map.of(
                            'O', fa(mix(st.main, 0xFFFFFF, 0.55f), a), 'F', fa(st.main, a), 'H', fa(0xFFFFFF, 0.85f * a)));
                }
            }
        }
        if (showAvatar) {
            float ps = design == 0 ? Math.max(16, Math.min(icon + 8, look.profileSize)) : Math.max(12, look.profileSize * 0.6f);
            float ax = design == 0 ? ix + (icon - ps) / 2f : ix + icon - ps * 0.75f;
            float ay = design == 0 ? iy + (icon - ps) / 2f : iy + icon - ps * 0.75f;
            if (look.profileBorder) {
                float b = 1.5f;
                c.roundRect(ax - b, ay - b, ps + 2 * b, ps + 2 * b, look.profileShape == 0 ? (ps + 2 * b) / 2 : (look.profileShape == 1 ? ps / 5 + b : 0),
                        fa(look.profileBorderColor, a));
            }
            c.image(avatar, ax, ay, ps, look.profileShape, fa(0xFFFFFF, a));
        }
        float divider = ix + icon + 10;
        c.fill(divider, 16, divider + 1, h - 16, fa(st.border, 0.4f * a));

        // text block
        float left = divider + 8, right = w - (design == 0 ? 16 : 66);
        drawText(c, look, st, name, left, right, h, a);

        if (st.crown) {
            c.bitmap(CROWN, w - 48, -11, 2, Map.of(
                    'O', fa(mix(st.main, 0xFFFFFF, 0.55f), a), 'F', fa(st.main, a), 'H', fa(0xFFFFFF, 0.9f * a),
                    'L', fa(mix(st.main, 0xFFFFFF, 0.3f), a), 'D', fa(mix(st.main, 0x000000, 0.35f), a)));
        }

        if (particleFade > 0 && st.particles) {
            switch (design) {
                case 1 -> leaves(c, st, w, h, t, seed, a * particleFade);
                case 2 -> embers(c, st, w, h, t, seed, a * particleFade);
                case 3 -> motes(c, st, w, h, t, seed, a * particleFade);
                default -> twinkles(c, st, w, h, t, seed, a * particleFade);
            }
        }
    }

    // =====================================================================================
    // Text
    // =====================================================================================
    static Style fontStyle(int font, String custom) {
        Identifier id = switch (font) {
            case 1 -> Identifier.of("minecraft", "uniform");
            case 2 -> custom == null ? null : Identifier.tryParse(custom.trim());
            default -> null;
        };
        return id == null ? Style.EMPTY : Style.EMPTY.withFont(new StyleSpriteSource.Font(id));
    }

    private static void drawText(Canvas c, AlertLook look, AlertStyle st, String name, float left, float right, float h, float a) {
        Style base = fontStyle(look.font, look.customFont);
        float ta = a * look.textOpacity;
        float us = look.usernameSize, cs = look.communitySize, hs = 0.85f;
        float gap = 3 + look.textSpacing;
        float total = 9 * us + gap + 9 * hs + gap + 9 * cs;
        float y = (h - total) / 2f + 1;
        float avail = right - left;

        Text user = Text.literal(name).setStyle(base.withBold(true));
        int outline = look.usernameOutline ? fa(look.usernameOutlineColor, ta) : 0;
        line(c, user, name, base.withBold(true), left, avail, y, us, 1.0f, look.usernameAlign, fa(st.username, ta), look.usernameShadow, outline);
        y += 9 * us + gap;

        Text joined = Text.literal(HAS_JOINED).setStyle(base);
        float jw = c.width(joined, hs);
        float jx = alignX(left, avail, jw, look.communityAlign);
        c.text(joined, jx, y, hs, fa(mix(st.username, 0x9CA3AF, 0.3f), ta), false, 0);
        float ly = y + 3.5f * hs, dash = Math.min(26, (avail - jw) / 2 - 8);
        if (dash > 4) {
            if (look.communityAlign != 0) c.fill(jx - 7 - dash, ly, jx - 7, ly + 1, fa(st.main, 0.9f * ta));
            if (look.communityAlign != 2) c.fill(jx + jw + 7, ly, jx + jw + 7 + dash, ly + 1, fa(st.main, 0.9f * ta));
        }
        y += 9 * hs + gap;

        Text comm = Text.literal(COMMUNITY).setStyle(base.withBold(true));
        line(c, comm, COMMUNITY, base.withBold(true), left, avail, y, cs, 0.9f, look.communityAlign,
                fa(st.community, ta), true, 0);
    }

    /** One text line that shrinks to fit (down to min scale), then gets an ellipsis. */
    private static void line(Canvas c, Text t, String raw, Style style, float left, float avail, float y,
                             float max, float min, int align, int color, boolean shadow, int outline) {
        int w = c.font().getWidth(t);
        float sc = w <= 0 ? max : Math.max(min, Math.min(max, avail / w));
        Text drawn = t;
        if (w * sc > avail) {
            String s = raw;
            while (s.length() > 1) {
                s = s.substring(0, s.length() - 1);
                drawn = Text.literal(s.stripTrailing() + "…").setStyle(style);
                if (c.font().getWidth(drawn) * sc <= avail) break;
            }
        }
        float dw = c.width(drawn, sc);
        float yy = y + 9 * (max - sc) / 2f;
        c.text(drawn, alignX(left, avail, dw, align), yy, sc, color, shadow, outline);
    }

    private static float alignX(float left, float avail, float w, int align) {
        return align == 0 ? left : (align == 2 ? left + avail - w : left + (avail - w) / 2f);
    }

    // =====================================================================================
    // Shared pieces
    // =====================================================================================
    static void glow(Canvas c, float w, float h, float r, int rgb, float strength) {
        if (strength <= 0.01f) return;
        for (int i = 7; i >= 1; i--) {
            c.roundRect(-i, -i, w + 2 * i, h + 2 * i, r + i, fa(rgb, strength * 0.11f * (8 - i) / 7f));
        }
    }

    static void cloud(Canvas c, float x, float y, float w, float h, int color) {
        float[][] bumps = {{0.28f, 0.62f, 0.36f}, {0.55f, 0.42f, 0.50f}, {0.78f, 0.66f, 0.32f}};
        for (int row = 0; row < h; row += 2) {
            float yy = row + 1f;
            float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
            if (yy >= 0.62f * h) { lo = 0.12f * w; hi = 0.9f * w; }
            for (float[] b : bumps) {
                float cy = b[1] * h, rr = b[2] * h, dy = yy - cy;
                if (Math.abs(dy) < rr) {
                    float half = (float) Math.sqrt(rr * rr - dy * dy);
                    lo = Math.min(lo, b[0] * w - half);
                    hi = Math.max(hi, b[0] * w + half);
                }
            }
            if (hi <= lo) continue;
            float x1 = x + (Math.round(lo) & ~1), x2 = x + (Math.round(hi) & ~1);
            if (x2 > x1) c.fill(x1, y + row, x2, y + row + 2, color);
        }
    }

    private static int hash(int a, int b) {
        int h = a * 73856093 ^ b * 19349663;
        h ^= h >>> 13;
        return h * 0x5bd1e995;
    }

    private static float rnd01(int a, int b) {
        return ((hash(a, b) >>> 8) & 0xFFFF) / 65535f;
    }

    // =====================================================================================
    // Cloudzz Purple
    // =====================================================================================
    private static void cloudzzSquares(Canvas c, AlertStyle st, float w, float h, long t, float a) {
        float[][] sq = {{-12, -4, 4}, {-5, -11, 3}, {9, -8, 3}, {-16, 9, 3}, {22, -6, 2},
                {w - 56, -7, 3}, {w + 3, -7, 4}, {w + 9, 7, 3}, {w - 8, -13, 2}, {w + 5, 20, 2},
                {-13, h - 10, 4}, {-7, h + 2, 3}, {11, h + 4, 2},
                {w + 3, h - 15, 3}, {w + 9, h - 3, 4}, {w - 22, h + 4, 3}, {w - 7, h + 9, 2}};
        int n = Math.min(sq.length, Math.max(0, st.particleCount + 3));
        for (int i = 0; i < n; i++) {
            float[] q = sq[i];
            float tw = 0.55f + 0.45f * (float) Math.sin(t * st.particleSpeed / 320.0 + i * 1.3);
            c.fill(q[0], q[1], q[0] + q[2], q[1] + q[2], fa(i % 2 == 0 ? st.particleColor : st.accent, tw * a * st.particleIntensity));
        }
    }

    private static void cloudzzDecor(Canvas c, AlertStyle st, float w, float h, long t, float a) {
        cloud(c, 3, h - 24, 62, 22, fa(st.accent, 0.55f * a));
        cloud(c, w - 66, h - 22, 63, 20, fa(st.accent, 0.45f * a));
        cloud(c, w - 122, 18, 52, 14, fa(st.accent, 0.18f * a));
        cloud(c, 80, 30, 46, 12, fa(st.accent, 0.14f * a));
        float[][] sparks = {{-8, h * 0.45f, 4}, {22, 11, 2}, {50, h - 16, 2}, {w - 14, h * 0.58f, 3}, {w - 9, h * 0.3f, 2}};
        for (int i = 0; i < sparks.length; i++) {
            float tw = 0.5f + 0.5f * (float) Math.sin(t / 260.0 + i * 2.1);
            c.sparkle(sparks[i][0], sparks[i][1], (int) sparks[i][2], fa(mix(st.main, 0xFFFFFF, 0.25f), tw * a));
        }
    }

    private static void twinkles(Canvas c, AlertStyle st, float w, float h, long t, int seed, float a) {
        int n = st.particleCount;
        for (int i = 0; i < n; i++) {
            float x = rnd01(seed, i) * w, y = rnd01(seed + 1, i) * h;
            float life = Math.max(300, st.particleLifeMs);
            float ph = ((t * st.particleSpeed + rnd01(seed + 2, i) * life) % life) / life;
            float tw = (float) Math.sin(ph * Math.PI);
            c.fill(x, y, x + 1, y + 1, fa(i % 3 == 0 ? 0xFFFFFF : st.particleColor, tw * st.particleIntensity * a));
        }
    }

    // =====================================================================================
    // Overworld
    // =====================================================================================
    private static void overworldDecor(Canvas c, AlertStyle st, float w, float h, long t, float a) {
        float r = st.corner;
        int dark = mix(st.accent, 0x000000, 0.2f), light = mix(st.main, 0xFFFFFF, 0.15f);
        // grass along the bottom, left and right of the text
        float[][] zones = {{r, w * 0.3f}, {w * 0.64f, w - r}};
        for (float[] z : zones) {
            for (float x = z[0]; x < z[1]; x += 2) {
                int hgt = 2 + (int) (rnd01((int) x, 5) * 7);
                float sway = (float) Math.sin(t / 500.0 + x * 0.2) * 0.6f;
                int col = rnd01((int) x, 9) < 0.5f ? st.main : (rnd01((int) x, 3) < 0.5f ? dark : light);
                c.fill(x + sway, h - 3 - hgt, x + 2 + sway, h - 3, fa(col, 0.9f * a));
            }
        }
        c.fill(r, h - 4, w - r, h - 2, fa(dark, 0.7f * a));
        // leafy clusters in the top corners, with vines hanging down
        leafCluster(c, -4, -6, 46, 14, st.main, dark, light, 3, a);
        leafCluster(c, w - 68, -6, 62, 14, st.main, dark, light, 5, a);
        float[] xs = {8, 20, 34, w - 62, w - 48, w - 32, w - 16};   // kept clear of the text area
        for (int v = 0; v < xs.length; v++) {
            int len = 8 + (int) (rnd01(v, 11) * (h * 0.35f));
            float x = xs[v];
            for (int y = 4; y < len; y += 2) {
                float wob = (float) Math.sin(y * 0.5 + v + t / 900.0) * 1.2f;
                c.fill(x + wob, y, x + wob + 2, y + 2, fa(dark, 0.95f * a));
                if (y % 4 == 0) {
                    float side = (y / 4) % 2 == 0 ? -4 : 2;
                    c.fill(x + wob + side, y, x + wob + side + 4, y + 3, fa((y / 4) % 3 == 0 ? light : st.main, 0.95f * a));
                }
            }
        }
        // daisies
        float[][] flowers = {{8, h - 15}, {w - 15, h - 19}, {w * 0.31f, h - 11}};
        for (float[] f : flowers) daisy(c, f[0], f[1], a);
    }

    private static void leafCluster(Canvas c, float x, float y, float w, float h, int main, int dark, int light, int seed, float a) {
        for (int i = 0; i < (int) (w * h / 9); i++) {
            float px = x + rnd01(seed, i) * w, py = y + rnd01(seed + 1, i) * h * (1 - Math.abs(rnd01(seed, i) - 0.5f));
            int col = i % 3 == 0 ? dark : (i % 3 == 1 ? main : light);
            c.fill(px, py, px + 3, py + 3, fa(col, 0.95f * a));
        }
    }

    private static void daisy(Canvas c, float x, float y, float a) {
        int white = fa(0xFFFFFF, a), yellow = fa(0xFACC15, a);
        c.fill(x + 2, y, x + 4, y + 2, white);
        c.fill(x, y + 2, x + 2, y + 4, white);
        c.fill(x + 4, y + 2, x + 6, y + 4, white);
        c.fill(x + 2, y + 4, x + 4, y + 6, white);
        c.fill(x + 2, y + 2, x + 4, y + 4, yellow);
        c.fill(x + 2.5f, y + 6, x + 3.5f, y + 10, fa(0x15803D, a));
    }

    /** Isometric grass block. */
    private static void grassBlock(Canvas c, float x, float y, float size, float a) {
        int s = Math.max(16, Math.round(size) & ~1);
        float cx = x + s / 2f, q = s / 4f;
        int dirt = 0x8B5A2B, dirtDark = 0x6B4423, grass = 0x5DBE3A, grassDark = 0x3F8E2A, grassLight = 0x7CD957;
        // left face
        for (int i = 0; i < s / 2; i++) {
            float top = y + q + (i + 0.5f) / 2f;
            c.fill(x + i, top, x + i + 1, top + s / 2f, fa(mix(dirt, 0x000000, 0.12f), a));
            c.fill(x + i, top, x + i + 1, top + 3, fa(grassDark, a));
            if (rnd01(i, 1) < 0.35f) c.fill(x + i, top + 3 + rnd01(i, 2) * (s / 2f - 5), x + i + 1, top + 5 + rnd01(i, 2) * (s / 2f - 5), fa(dirtDark, a));
        }
        // right face
        for (int i = s / 2; i < s; i++) {
            float top = y + q + (s - i - 0.5f) / 2f;
            c.fill(x + i, top, x + i + 1, top + s / 2f, fa(dirt, a));
            c.fill(x + i, top, x + i + 1, top + 3, fa(grass, a));
            if (rnd01(i, 3) < 0.35f) c.fill(x + i, top + 3 + rnd01(i, 4) * (s / 2f - 5), x + i + 1, top + 5 + rnd01(i, 4) * (s / 2f - 5), fa(dirtDark, a));
        }
        // top face (diamond)
        for (int row = 0; row < s / 2; row++) {
            float half = row < q ? (row + 0.5f) / q * s / 2f : (s / 2f - row - 0.5f) / q * s / 2f;
            c.fill(cx - half, y + row, cx + half, y + row + 1, fa(grass, a));
            if (row % 2 == 1) {
                float sx = cx - half + rnd01(row, 7) * Math.max(1, 2 * half - 2);
                c.fill(sx, y + row, sx + 2, y + row + 1, fa(rnd01(row, 8) < 0.5f ? grassLight : grassDark, a));
            }
        }
    }

    private static void leaves(Canvas c, AlertStyle st, float w, float h, long t, int seed, float a) {
        int n = st.particleCount;
        float life = Math.max(400, st.particleLifeMs);
        for (int i = 0; i < n; i++) {
            float ph = ((t * st.particleSpeed + rnd01(seed, i) * life) % life) / life;
            float x = rnd01(seed + 1, i) * (w + 12) - 6 + (float) Math.sin(ph * 6 + i) * 4;
            float y = -8 + ph * (h + 16);
            float fade = (float) Math.sin(ph * Math.PI);
            int col = i % 3 == 0 ? 0xFFFFFF : (i % 2 == 0 ? st.particleColor : st.main);
            float sz = i % 4 == 0 ? 2 : 1.5f;
            c.fill(x, y, x + sz, y + sz, fa(col, fade * st.particleIntensity * a));
        }
    }

    // =====================================================================================
    // Nether
    // =====================================================================================
    private static void netherDecor(Canvas c, AlertStyle st, float w, float h, long t, float a) {
        float r = st.corner;
        // netherrack texture across the panel, faint
        Random tex = new Random(1337);
        for (float y = 3; y < h - 3; y += 6) {
            for (float x = 3; x < w - 3; x += 6) {
                float v = tex.nextFloat();
                if (v < 0.22f) c.fill(x, y, Math.min(x + 6, w - 3), Math.min(y + 6, h - 3), fa(v < 0.11f ? 0x4A0C10 : 0x000000, 0.35f * a));
            }
        }
        // lava pools
        float[][] pools = {{r, w * 0.27f}, {w * 0.68f, w - r}};
        for (float[] p : pools) {
            c.fill(p[0], h - 8, p[1], h - 2, fa(0xEA580C, a));
            c.fill(p[0], h - 8, p[1], h - 7, fa(0xFDBA74, 0.9f * a));
            for (float x = p[0]; x < p[1] - 3; x += 3) {
                float shimmer = (float) Math.sin(t / 180.0 + x * 0.7);
                if (shimmer > 0.35f) c.fill(x, h - 6, x + 3, h - 4, fa(0xFDE047, (shimmer - 0.35f) * 1.4f * a));
            }
        }
        // netherrack block stairs on the right, with lava pouring between them
        float bs = 10, base = h - 8;
        int[] heights = {1, 2, 3, 4};
        float lx = w - 36, ltop = base - 4 * bs + 4;
        c.fill(lx, ltop, lx + 6, base, fa(0xF97316, 0.95f * a));
        c.fill(lx, ltop, lx + 2, base, fa(0xFDBA74, 0.9f * a));
        for (int i = 0; i < 5; i++) {
            float fy = ltop + (float) ((t / 22.0 + i * 9) % Math.max(4, base - ltop - 4));
            c.fill(lx + 2, fy, lx + 5, fy + 4, fa(0xFDE047, 0.85f * a));
        }
        for (int col = 0; col < heights.length; col++) {
            float bx = w - 62 + col * bs + (col >= 3 ? 6 : 0);
            for (int b = 0; b < heights[col]; b++) netherrack(c, bx, base - (b + 1) * bs, bs, col * 7 + b, a);
        }
    }

    private static void netherrack(Canvas c, float x, float y, float s, int seed, float a) {
        c.fill(x, y, x + s, y + s, fa(0x7F1D1D, a));
        for (int i = 0; i < 4; i++) {
            float px = x + rnd01(seed, i) * (s - 2), py = y + rnd01(seed + 5, i) * (s - 2);
            c.fill(px, py, px + 2, py + 2, fa(i % 2 == 0 ? 0x991B1B : 0x450A0A, a));
        }
        c.fill(x, y, x + s, y + 1, fa(0xB91C1C, 0.7f * a));
    }

    private static void portal(Canvas c, float x, float y, float size, long t, float a) {
        float s = Math.round(size), f = Math.max(3, Math.round(s / 9f));
        c.fill(x, y, x + s, y + s, fa(0x150D22, a));
        for (int i = 0; i < 10; i++) {
            float px = x + rnd01(31, i) * (s - 2), py = y + rnd01(37, i) * (s - 2);
            c.fill(px, py, px + 2, py + 2, fa(0x2E1A4A, a));
        }
        float ix = x + f, iy = y + f, iw = s - 2 * f;
        c.fill(ix, iy, ix + iw, iy + iw, fa(0x6B21A8, 0.95f * a));
        for (int row = 0; row < iw; row += 2) {
            double ph = t / 260.0 + row * 0.45;
            float sx = ix + (float) ((Math.sin(ph) * 0.5 + 0.5) * (iw - 6));
            c.fill(sx, iy + row, sx + 6, iy + row + 2, fa(0xA855F7, 0.7f * a));
            float sx2 = ix + (float) ((Math.cos(ph * 1.3) * 0.5 + 0.5) * (iw - 3));
            c.fill(sx2, iy + row, sx2 + 3, iy + row + 1, fa(0xE9D5FF, 0.45f * a));
        }
    }

    private static void embers(Canvas c, AlertStyle st, float w, float h, long t, int seed, float a) {
        int n = st.particleCount;
        float life = Math.max(400, st.particleLifeMs);
        for (int i = 0; i < n; i++) {
            float ph = ((t * st.particleSpeed + rnd01(seed, i) * life) % life) / life;
            float x = rnd01(seed + 3, i) * (w + 8) - 4 + (float) Math.sin(t / 400.0 + i) * 3;
            float y = h + 2 - ph * (h + 18);
            float fl = 0.5f + 0.5f * (float) Math.abs(Math.sin(t / 120.0 + i * 1.7));
            int col = i % 3 == 0 ? 0xFDE047 : (i % 3 == 1 ? st.particleColor : st.main);
            float sz = i % 3 == 0 ? 2 : 1;
            c.fill(x, y, x + sz, y + sz, fa(col, fl * (1 - ph) * st.particleIntensity * a));
        }
    }

    // =====================================================================================
    // The End
    // =====================================================================================
    private static void endDecor(Canvas c, AlertStyle st, float w, float h, long t, float a) {
        float r = st.corner;
        // end stone along the bottom right
        for (float x = w * 0.62f; x < w - r; x += 8) {
            float bh = 6 + rnd01((int) x, 2) * 4;
            c.fill(x, h - 2 - bh, Math.min(x + 8, w - r), h - 2, fa(0xDBD3A0, 0.95f * a));
            c.fill(x + 2, h - bh, x + 3, h - bh + 1, fa(0xB8AF78, a));
            c.fill(x + 5, h - 5, x + 6, h - 4, fa(0xB8AF78, a));
        }
        // obsidian pillars with purple flames
        float[][] pillars = {{w - 60, 30}, {w - 46, 42}, {w - 32, 24}};
        for (int i = 0; i < pillars.length; i++) {
            float px = pillars[i][0], ph = pillars[i][1], top = h - 6 - ph;
            c.fill(px, top, px + 9, h - 6, fa(0x120A1E, a));
            c.fill(px, top, px + 1, h - 6, fa(0x2A1A40, a));
            for (int k = 0; k < 4; k++) c.fill(px + 2 + (k % 2) * 4, top + 4 + k * 7, px + 4 + (k % 2) * 4, top + 6 + k * 7, fa(0x3B2560, a));
            float fl = (float) Math.sin(t / 140.0 + i * 2) * 1.5f;
            c.fill(px + 2, top - 5 - fl, px + 7, top, fa(0xA855F7, 0.9f * a));
            c.fill(px + 3, top - 8 - fl, px + 6, top - 4, fa(0xE879F9, 0.9f * a));
            c.fill(px + 4, top - 10 - fl, px + 5, top - 7, fa(0xF5D0FE, 0.9f * a));
        }
        float[][] sparks = {{w * 0.3f, 12}, {w - 74, h * 0.3f}, {6, h * 0.25f}, {w * 0.55f, h - 8}};
        for (int i = 0; i < sparks.length; i++) {
            float tw = 0.5f + 0.5f * (float) Math.sin(t / 240.0 + i * 1.9);
            c.sparkle(sparks[i][0], sparks[i][1], i % 2 == 0 ? 3 : 2, fa(0xE9D5FF, tw * a));
        }
    }

    private static void endCrystal(Canvas c, float x, float y, float size, long t, float a) {
        float s = Math.round(size), cx = x + s / 2f, cy = y + s * 0.38f;
        // obsidian base with purple fire at its corners
        c.fill(x + s * 0.08f, y + s * 0.76f, x + s * 0.92f, y + s, fa(0x120A1E, a));
        c.fill(x + s * 0.08f, y + s * 0.76f, x + s * 0.92f, y + s * 0.8f, fa(0x3B2560, a));
        c.fill(x + s * 0.3f, y + s * 0.86f, x + s * 0.36f, y + s * 0.92f, fa(0x2A1A40, a));
        c.fill(x + s * 0.62f, y + s * 0.84f, x + s * 0.68f, y + s * 0.9f, fa(0x2A1A40, a));
        for (int i = 0; i < 2; i++) {
            float fx = i == 0 ? x + s * 0.02f : x + s * 0.86f, fl = (float) Math.sin(t / 130.0 + i * 3) * 1.5f;
            c.fill(fx, y + s * 0.62f - fl, fx + 5, y + s * 0.78f, fa(0xA855F7, 0.9f * a));
            c.fill(fx + 1, y + s * 0.55f - fl, fx + 4, y + s * 0.66f, fa(0xE879F9, 0.9f * a));
        }
        // soft glow behind the crystal
        c.roundRect(cx - s * 0.36f, cy - s * 0.36f, s * 0.72f, s * 0.72f, s * 0.36f, fa(0xD946EF, 0.16f * a));
        // spinning frame: a diamond and a square cross-fade to suggest rotation
        float spin = (float) (0.5 + 0.5 * Math.sin(t / 300.0));
        int r = Math.round(s * 0.4f);
        diamondRing(c, cx, cy, r, fa(0xE0E7FF, (0.35f + 0.65f * spin) * a));
        float hs = r * 0.72f;
        c.outline(cx - hs, cy - hs, hs * 2, hs * 2, 0, 1, fa(0xC4B5FD, (1 - spin) * 0.9f * a));
        // pulsing core
        int core = Math.max(2, Math.round(s * (0.14f + 0.03f * (float) Math.sin(t / 200.0))));
        c.diamond(cx, cy, core, fa(0xE879F9, a));
        c.fill(cx, cy - 1, cx + 1, cy + 1, fa(0xFFFFFF, a));
    }

    private static void diamondRing(Canvas c, float cx, float cy, int r, int col) {
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            c.fill(cx - half, cy + i, cx - half + 1, cy + i + 1, col);
            c.fill(cx + half, cy + i, cx + half + 1, cy + i + 1, col);
        }
    }

    private static void motes(Canvas c, AlertStyle st, float w, float h, long t, int seed, float a) {
        int n = st.particleCount;
        float life = Math.max(400, st.particleLifeMs) * 1.4f;
        for (int i = 0; i < n; i++) {
            float ph = ((t * st.particleSpeed + rnd01(seed, i) * life) % life) / life;
            float x = rnd01(seed + 4, i) * (w + 10) - 5 + (float) Math.sin(ph * 8 + i) * 5;
            float y = h + 4 - ph * (h + 20);
            float tw = (float) Math.sin(ph * Math.PI) * (0.6f + 0.4f * (float) Math.sin(t / 150.0 + i));
            int col = i % 4 == 0 ? 0xFFFFFF : st.particleColor;
            float sz = i % 5 == 0 ? 2 : 1;
            c.fill(x, y, x + sz, y + sz, fa(col, Math.max(0, tw) * st.particleIntensity * a));
        }
    }

    // =====================================================================================
    static int fa(int rgb, float alpha) {
        return Gfx.col(Math.round(255 * Gfx.clamp(alpha, 0f, 1f)), rgb);
    }

    static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
    }
}

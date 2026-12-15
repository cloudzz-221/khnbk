package com.nowplaying;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Floating 3D lyrics. In "in front of me" mode each line is anchored where you were looking when it started and
 * stays there until the next line; in "fixed world spot" mode every line appears at one saved place.
 * "Face the player" only turns the text toward you; it never moves it.
 * Timing comes from Spotify's playback position, so pausing, seeking and skipping follow along.
 */
public class LyricsRenderer {
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float PX = 0.006f;   // blocks per text pixel at size 1
    private static final int CENTER = 0, BELOW = 1, ABOVE = 2;

    /** Sample lyrics for the in-world preview (word-timed so every option can be tried). */
    private static final List<LrcParser.Line> SAMPLE = LrcParser.parse(String.join("\n",
            "[00:00.50]<00:00.50>Your <00:00.90>lyrics <00:01.40>will <00:01.70>float <00:02.10>right <00:02.50>here",
            "[00:04.00]<00:04.00>styled <00:04.50>the <00:04.70>way <00:05.00>you <00:05.30>set <00:05.60>them",
            "[00:07.00]<00:07.00>Now <00:07.50>Playing",
            "[00:09.00]"));
    private static final long SAMPLE_LOOP = 11000;

    /** One line placed in the world. */
    private static final class Shown {
        final int index;
        final LrcParser.Line line;
        final long lineEnd;
        Vec3d anchor;
        final float fixedYaw;
        long changedAt;
        Vec3d glideFrom, glideTo;
        long glideStart;

        Shown(int index, LrcParser.Line line, long lineEnd, Vec3d anchor, float fixedYaw) {
            this.index = index;
            this.line = line;
            this.lineEnd = lineEnd;
            this.anchor = anchor;
            this.fixedYaw = fixedYaw;
        }
    }

    private record Content(String key, List<LrcParser.Line> lines, long pos, long duration, boolean sample) {}

    private final LyricsSettings ls;
    private final LyricsService svc;
    private final SpotifyService sp;

    private Shown cur, prev;
    private String shownKey;
    private ClientWorld lastWorld;
    private long offSince = 0;
    private long previewStart = 0;
    private LyricsService.Status lastStatus;
    private long noticeAt = 0;
    private Vec3d noticeAnchor;
    private float noticeYaw;
    private final Map<String, Integer> widths = new HashMap<>();

    // debug numbers, read by the HUD
    public volatile String debugLine = "";

    public LyricsRenderer(LyricsSettings ls, LyricsService svc, SpotifyService sp) {
        this.ls = ls;
        this.svc = svc;
        this.sp = sp;
    }

    private LyricsStyle st() {
        return ls.style;
    }

    // =====================================================================================
    public void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;
        MatrixStack m = ctx.matrices();
        OrderedRenderCommandQueue q = ctx.commandQueue();
        if (m == null || q == null) return;
        if (mc.world != lastWorld) { lastWorld = mc.world; cur = prev = null; shownKey = null; }

        boolean preview = ls.previewInWorld && mc.currentScreen instanceof ConfigScreen;
        if (!preview) previewStart = 0;
        if (!preview && !ls.visibleNow()) { cur = prev = null; return; }

        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        if (worldMode(mc) && cam.distanceTo(worldPos()) > ls.worldDistance) return;

        long now = System.currentTimeMillis();
        Content c = preview ? sample(now) : live();

        if (c == null) {
            if (cur != null) { prev = cur; prev.changedAt = now; cur = null; shownKey = null; }
            drawNotice(mc, m, q, cam, now);
        } else {
            int idx = LrcParser.indexAt(c.lines(), c.pos());
            if (!Objects.equals(c.key(), shownKey) || cur == null || idx != cur.index) {
                boolean sameSong = Objects.equals(c.key(), shownKey);
                if (cur != null && cur.line != null && sameSong) { prev = cur; prev.changedAt = now; }
                else if (!sameSong) prev = null;   // skipping tracks resets cleanly
                shownKey = c.key();
                LrcParser.Line line = idx >= 0 ? c.lines().get(idx) : null;
                long end = idx >= 0 ? LrcParser.lineEnd(c.lines(), idx, c.duration()) : 0;
                Vec3d a = anchorNow(mc);
                cur = new Shown(idx, line, end, a, fixedYaw(mc, a));
            }
            keepOnScreen(mc, cam, now);
            drawSong(mc, m, q, cam, c, idx, now);
        }

        // the previous line fades out where it was (in a fixed spot it is simply replaced)
        if (prev != null && prev.line != null && !worldMode(mc)) {
            float f = ls.transition <= 0 ? 0f : 1f - (now - prev.changedAt) / (ls.transition * 1000f);
            if (f > 0.01f) drawLine(mc, m, q, cam, prev, prev.line, Long.MAX_VALUE, f, 1f, 0f, CENTER, true, false);
            else prev = null;
        } else if (prev != null && worldMode(mc)) {
            prev = null;
        }
    }

    private Content live() {
        if (sp.title == null || svc.status != LyricsService.Status.SYNCED) return null;
        if (!Objects.equals(svc.trackKey, sp.trackUri) || svc.lines.isEmpty()) return null;
        return new Content(sp.trackUri, svc.lines, sp.currentProgress() + ls.offsetMs, sp.durationMs, false);
    }

    private Content sample(long now) {
        if (previewStart == 0) previewStart = now;
        long pos = (now - previewStart) % SAMPLE_LOOP;
        return new Content("sample-" + (now - previewStart) / SAMPLE_LOOP, SAMPLE, pos, SAMPLE_LOOP, true);
    }

    // =====================================================================================
    // Placement
    // =====================================================================================
    private boolean worldMode(MinecraftClient mc) {
        return ls.placeMode == 1 && ls.worldSet && ls.worldDim.equals(FollowAlert.dimension(mc));
    }

    private Vec3d worldPos() {
        return new Vec3d(ls.worldX, ls.worldY, ls.worldZ);
    }

    private Vec3d anchorNow(MinecraftClient mc) {
        if (worldMode(mc)) return worldPos();
        Vec3d eye = mc.player.getEyePos();
        Vec3d dir = Vec3d.fromPolar(-ls.vposNow(), mc.player.getYaw() + ls.hposNow());
        return eye.add(dir.multiply(ls.distanceNow())).add(0, ls.heightNow(), 0);
    }

    private float fixedYaw(MinecraftClient mc, Vec3d a) {
        if (worldMode(mc)) return (float) Math.toRadians(ls.worldYaw);
        return yawToward(a, mc.player.getEyePos());
    }

    private static float yawToward(Vec3d from, Vec3d to) {
        return (float) Math.atan2(to.x - from.x, to.z - from.z);
    }

    public void placeInFront(MinecraftClient mc) {
        if (mc.player == null) return;
        Vec3d eye = mc.player.getEyePos();
        setWorld(mc, eye.add(Vec3d.fromPolar(0, mc.player.getYaw()).multiply(ls.distance)).add(0, ls.height, 0), eye);
    }

    public boolean placeAtCrosshair(MinecraftClient mc) {
        HitResult hit = mc.crosshairTarget;
        if (mc.player == null || hit == null || hit.getType() == HitResult.Type.MISS) return false;
        setWorld(mc, hit.getPos().add(0, 2.0, 0), mc.player.getEyePos());
        return true;
    }

    private void setWorld(MinecraftClient mc, Vec3d p, Vec3d eye) {
        ls.worldX = p.x;
        ls.worldY = p.y;
        ls.worldZ = p.z;
        ls.worldDim = FollowAlert.dimension(mc);
        ls.worldYaw = (float) Math.toDegrees(Math.atan2(eye.x - p.x, eye.z - p.z));
        ls.worldSet = true;
        ls.save();
        cur = null;   // re-anchor at the new spot
    }

    /** Optional: if the current line has been out of view for a moment, glide it back in front of you. */
    private void keepOnScreen(MinecraftClient mc, Vec3d cam, long now) {
        if (cur == null || worldMode(mc)) return;
        if (cur.glideTo != null) {
            float p = Math.min(1f, (now - cur.glideStart) / 450f);
            float e = p * p * (3f - 2f * p);
            cur.anchor = cur.glideFrom.lerp(cur.glideTo, e);
            if (p >= 1f) cur.glideTo = null;
            return;
        }
        if (!ls.keepOnScreen) { offSince = 0; return; }
        Vec3d look = Vec3d.fromPolar(mc.player.getPitch(), mc.player.getYaw());
        Vec3d to = cur.anchor.subtract(cam).normalize();
        double ang = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, look.dotProduct(to)))));
        double limit = mc.options.getFov().getValue() * 0.5 + 8;
        if (ang <= limit) { offSince = 0; return; }
        if (offSince == 0) { offSince = now; return; }
        if (now - offSince > 700) {
            cur.glideFrom = cur.anchor;
            cur.glideTo = anchorNow(mc);
            cur.glideStart = now;
            offSince = 0;
        }
    }

    // =====================================================================================
    // Drawing
    // =====================================================================================
    private void drawSong(MinecraftClient mc, MatrixStack m, OrderedRenderCommandQueue q, Vec3d cam, Content c, int idx, long now) {
        List<LrcParser.Line> lines = c.lines();
        long pos = c.pos();
        LrcParser.Line next = idx + 1 < lines.size() ? lines.get(idx + 1) : null;
        boolean blankCurrent = cur.line == null || cur.line.text().isBlank();

        float extent = 0;
        if (!blankCurrent && ls.showCurrent) {
            extent = drawLine(mc, m, q, cam, cur, cur.line, pos, 1f, 1f, 0f, CENTER, false, true);
        } else if (ls.countdown && next != null && !next.text().isBlank()) {
            long remaining = next.start() - pos;
            long gapStart = cur.line == null ? 0 : cur.line.start();
            if (remaining > 1200 && next.start() - gapStart >= 3000) extent = drawCountdown(mc, m, q, cam, remaining);
        }

        if (ls.showPrev && idx >= 1 && extent > 0) {
            LrcParser.Line before = lines.get(idx - 1);
            if (!before.text().isBlank()) {
                Shown ghost = new Shown(idx - 1, before, Long.MAX_VALUE, cur.anchor, cur.fixedYaw);
                drawLine(mc, m, q, cam, ghost, before, Long.MAX_VALUE, 0.45f, 0.72f, extent, ABOVE, true, false);
            }
        }

        if (ls.showNext && next != null && !next.text().isBlank()) {
            long timeTo = next.start() - pos;
            float a = 1f;
            if (ls.nextPreview > 0) {
                float window = ls.nextPreview * 1000f;
                a = timeTo > window ? 0f : Math.min(1f, (window - timeTo) / 300f);
            }
            if (a > 0.01f) {
                Shown ghost = new Shown(idx + 1, next, Long.MAX_VALUE, cur.anchor, cur.fixedYaw);
                drawLine(mc, m, q, cam, ghost, next, Long.MIN_VALUE, a * st().upcomingOpacity, 0.72f, extent, BELOW, true, false);
            }
        }
        debugLine = String.format("line %d/%d  at %s  next in %s  mode %s", idx + 1, lines.size(), clock(pos),
                next == null ? "-" : clock(Math.max(0, next.start() - pos)), worldMode(mc) ? "fixed spot" : "in front");
    }

    private float drawCountdown(MinecraftClient mc, MatrixStack m, OrderedRenderCommandQueue q, Vec3d cam, long remaining) {
        String s = remaining > 3500
                ? "♪ " + (remaining / 1000) + "s"
                : "♪ " + "● ".repeat((int) Math.max(1, Math.min(3, Math.ceil(remaining / 1000.0)))).trim();
        Shown sh = new Shown(-1, null, 0, cur.anchor, cur.fixedYaw);
        return drawPlain(mc, m, q, cam, sh, s, st().accentColor, 0.9f);
    }

    /** "No lyrics" style notices, shown for a few seconds when the lyrics status changes. */
    private void drawNotice(MinecraftClient mc, MatrixStack m, OrderedRenderCommandQueue q, Vec3d cam, long now) {
        LyricsService.Status s = svc.status;
        if (s != lastStatus) {
            lastStatus = s;
            boolean show = s == LyricsService.Status.NOT_FOUND || s == LyricsService.Status.PLAIN_ONLY
                    || s == LyricsService.Status.INSTRUMENTAL || s == LyricsService.Status.ERROR;
            noticeAt = show && sp.title != null ? now : 0;
            if (noticeAt != 0) {
                noticeAnchor = anchorNow(mc);
                noticeYaw = fixedYaw(mc, noticeAnchor);
            }
        }
        if (noticeAt == 0 || !ls.showCurrent || !ls.visibleNow()) return;
        long age = now - noticeAt;
        if (age > 5000) { noticeAt = 0; return; }
        float a = age < 300 ? age / 300f : (age > 4400 ? (5000 - age) / 600f : 1f);
        String msg = switch (s) {
            case INSTRUMENTAL -> "♪ Instrumental";
            case PLAIN_ONLY -> "♪ No synced lyrics for this song";
            case ERROR -> "♪ Couldn't load lyrics";
            default -> "♪ No lyrics found";
        };
        drawPlain(mc, m, q, cam, new Shown(-1, null, 0, noticeAnchor, noticeYaw), msg, st().accentColor, 0.8f * a);
    }

    /** Single-color text (countdown and notices). Returns its half-height plus a gap, in blocks. */
    private float drawPlain(MinecraftClient mc, MatrixStack m, OrderedRenderCommandQueue q, Vec3d cam, Shown at,
                            String s, int rgb, float alpha) {
        int n = s.length();
        int[] colors = new int[n];
        float[] alphas = new float[n];
        for (int i = 0; i < n; i++) { colors[i] = rgb; alphas[i] = alpha; }
        List<int[]> rows = List.of(new int[]{0, n});
        return place(m, cam, at, 1f, 0f, CENTER, rows, s, () -> drawRows(mc, m, q, rows, s, colors, alphas, null, false, alpha));
    }

    /**
     * Draws one lyric line (wrapped into rows) at its anchor. pos = song time; Long.MAX_VALUE draws it finished
     * (old/previous line), Long.MIN_VALUE draws it unstarted (next-line preview).
     * Returns the block's extent plus a gap, in blocks (see place()).
     */
    private float drawLine(MinecraftClient mc, MatrixStack m, OrderedRenderCommandQueue q, Vec3d cam, Shown at,
                           LrcParser.Line line, long pos, float alphaMul, float scaleMul, float offset, int mode,
                           boolean still, boolean main) {
        LyricsStyle st = st();
        String text = st.uppercase ? upper(line.text()) : line.text();
        int n = text.length();
        if (n == 0) return 0;
        long t = still ? Long.MAX_VALUE / 4 : pos - line.start();
        long dur = Math.max(1, at.lineEnd - line.start());
        boolean finished = pos == Long.MAX_VALUE, unstarted = pos == Long.MIN_VALUE;

        // ---- whole-line animation ----
        float animA = 1f, animS = 1f;
        float p = still ? 1f : Math.min(1f, Math.max(0f, t / (st.animDuration * 1000f)));
        if (st.anim == LyricsStyle.POP) {
            animS = 0.55f + 0.45f * backOut(p, st.intensity);
            animA = Math.min(1f, p * 3f);
        } else if (st.anim == LyricsStyle.FADE) {
            animA = p * p * (3f - 2f * p);
        }

        // ---- word timing (only when the provider really has it) ----
        boolean words = line.wordLevel();
        float sung = finished ? n : (unstarted ? 0 : (words ? LrcParser.sungChars(line, at.lineEnd, pos) : -1));

        // ---- typewriter / reveal progress, in characters ----
        float reveal = n;
        if (!still && (st.anim == LyricsStyle.TYPEWRITER || st.anim == LyricsStyle.REVEAL)) {
            if (ls.syncTyping && words && ls.wordSync) reveal = sung;
            else if (ls.syncTyping) reveal = n * Math.min(1f, t / (0.85f * dur));   // line-level: spread over the line (estimate)
            else reveal = t / 1000f * 20f * st.typeSpeed;
        }

        // ---- karaoke ----
        boolean karaoke = st.mode == 1 && !unstarted;
        float lineHl = still ? 1f : Math.min(1f, t / 250f);           // line-level fallback: highlight the whole line
        boolean wordKaraoke = karaoke && words && ls.wordSync;

        int[] colors = new int[n];
        float[] alphas = new float[n];
        float baseA = ls.opacityNow() * alphaMul * animA;
        int base = unstarted ? st.upcomingColor : st.textColor;
        for (int i = 0; i < n; i++) {
            float a = baseA;
            if (st.anim == LyricsStyle.TYPEWRITER && !still && i >= (int) Math.floor(reveal)) a = 0f;
            if (st.anim == LyricsStyle.REVEAL && !still) a *= clamp01((reveal - i) / 3f);
            int col = base;
            if (karaoke) {
                float h = wordKaraoke ? clamp01(sung - i) : lineHl;
                col = AlertDesigns.mix(st.upcomingColor, st.highlightColor, h * st.highlightOpacity);
                a *= st.upcomingOpacity + (1f - st.upcomingOpacity) * h;
            }
            colors[i] = col;
            alphas[i] = a;
        }
        float[] wave = null;
        if (st.anim == LyricsStyle.WAVE && !still) {
            wave = new float[n];
            double w = System.currentTimeMillis() / 180.0;
            for (int i = 0; i < n; i++) wave[i] = (float) Math.sin(w + i * 0.55) * 1.6f * st.intensity;
        }

        List<int[]> rows = LrcParser.wrap(text, st.lineWidth);
        final float[] waveF = wave;
        final float blockA = baseA;
        return place(m, cam, at, scaleMul * animS, offset, mode, rows, text,
                () -> drawRows(mc, m, q, rows, text, colors, alphas, waveF, main, blockA));
    }

    /**
     * Moves to the anchor, turns the text and scales it so the widest row fits inside the Side Spread angle.
     * mode CENTER centers the block on the anchor; BELOW puts its top offset blocks below; ABOVE puts its
     * bottom offset blocks above. Returns the distance from the anchor to the far edge plus a gap, in blocks.
     */
    private float place(MatrixStack m, Vec3d cam, Shown at, float scaleMul, float offset, int mode,
                        List<int[]> rows, String text, Runnable body) {
        Vec3d a = at.anchor;
        double dx = cam.x - a.x, dy = cam.y - a.y, dz = cam.z - a.z;
        float px = ls.sizeNow() * PX;
        int widest = 0;
        for (int[] r : rows) widest = Math.max(widest, rowWidth(text, r));
        double dist = ls.placeMode == 1 ? Math.max(2, Math.sqrt(dx * dx + dy * dy + dz * dz)) : ls.distanceNow();
        double maxW = 2 * dist * Math.tan(Math.toRadians(Math.min(170, ls.spread) / 2.0));
        if (widest > 0 && widest * px > maxW) px = (float) (maxW / widest);
        px *= scaleMul;
        float rowH = 9f + st().lineSpacing;
        float halfH = (rows.size() * rowH - st().lineSpacing) / 2f * px;
        float gap = 5 * px;

        m.push();
        m.translate(a.x - cam.x, a.y - cam.y, a.z - cam.z);
        if (ls.facePlayer) {
            m.multiply(RotationAxis.POSITIVE_Y.rotation((float) Math.atan2(dx, dz)));
            m.multiply(RotationAxis.POSITIVE_X.rotation((float) -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
        } else {
            m.multiply(RotationAxis.POSITIVE_Y.rotation(at.fixedYaw));
        }
        if (mode == BELOW) m.translate(0, -(offset + halfH), 0);   // local -Y is "down" on the text
        else if (mode == ABOVE) m.translate(0, offset + halfH, 0);
        m.scale(px, -px, px);
        body.run();
        m.pop();
        return (mode == CENTER ? halfH : offset + 2 * halfH) + gap;
    }

    /** Draws the rows centered on the current origin: shapes (glow, background, decorations) first, then glyphs. */
    private void drawRows(MinecraftClient mc, MatrixStack m, OrderedRenderCommandQueue q, List<int[]> rows, String text,
                          int[] colors, float[] alphas, float[] wave, boolean main, float blockAlpha) {
        LyricsStyle st = st();
        TextRenderer tr = mc.textRenderer;
        Style style = style();
        float rowH = 9f + st.lineSpacing;
        int block = 0;
        for (int[] r : rows) block = Math.max(block, rowWidth(text, r));
        float blockH = rows.size() * rowH - st.lineSpacing;
        float top = -blockH / 2f;

        // shapes sit just behind the text
        m.push();
        m.translate(0, 0, -1.2f);
        WorldCanvas wc = new WorldCanvas(m, q, tr, ls.seeThrough);
        decorate(wc, st, -block / 2f, top, block / 2f, top + blockH, blockAlpha, main);
        wc.flush();
        m.pop();

        TextRenderer.TextLayerType layer = ls.seeThrough ? TextRenderer.TextLayerType.SEE_THROUGH : TextRenderer.TextLayerType.NORMAL;
        for (int ri = 0; ri < rows.size(); ri++) {
            int[] r = rows.get(ri);
            int w = rowWidth(text, r);
            float x = st.align == 0 ? -block / 2f : (st.align == 2 ? block / 2f - w : -w / 2f);
            float y = top + ri * rowH;
            for (int i = r[0]; i < r[1]; i++) {
                char ch = text.charAt(i);
                int cw = charWidth(ch, style, tr);
                int a = Math.round(255 * clamp01(alphas[i]));
                if (a >= 6 && ch != ' ') {   // near-zero alpha would render opaque, so skip it
                    int argb = (a << 24) | (colors[i] & 0xFFFFFF);
                    int outline = st.outline ? (a << 24) | (st.outlineColor & 0xFFFFFF) : 0;
                    float yy = y + (wave != null ? wave[i] : 0f);
                    q.submitText(m, x, yy, Text.literal(String.valueOf(ch)).setStyle(style).asOrderedText(),
                            st.shadow && !st.outline, layer, FULL_BRIGHT, argb, 0, outline);
                }
                x += cw + st.letterSpacing;
            }
        }
    }

    /** Glow halo, background panel and decorations around a text block (x1,y1)-(x2,y2). */
    static void decorate(Canvas c, LyricsStyle st, float x1, float y1, float x2, float y2, float a, boolean main) {
        if (a <= 0.01f) return;
        float px = 6, py = 4;
        float bx = x1 - px, by = y1 - py, bw = x2 - x1 + 2 * px, bh = y2 - y1 + 2 * py;
        long t = System.currentTimeMillis();

        if (st.glow > 0.01f) {
            for (int i = 4; i >= 1; i--) {
                c.roundRect(bx - i * 3, by - i * 2, bw + i * 6, bh + i * 4, 6 + i * 3, AlertDesigns.fa(st.glowColor, st.glow * 0.07f * (5 - i) * a));
            }
        }
        int bg = AlertDesigns.fa(st.bgColor, st.bgOpacity * a);
        switch (st.bgStyle) {
            case 1 -> c.roundRect(bx, by, bw, bh, 6, bg);
            case 2 -> {
                c.roundRect(bx, by, bw, bh, 7, bg);
                c.fill(bx + 4, by + 1, bx + bw - 4, by + 2, AlertDesigns.fa(0xFFFFFF, 0.2f * a));
                c.outline(bx, by, bw, bh, 7, 1, AlertDesigns.fa(st.accentColor, 0.35f * a));
            }
            case 3 -> {
                c.fill(bx, by, bx + bw, by + bh, bg);
                int edge = AlertDesigns.fa(st.accentColor, 0.9f * a);
                c.fill(bx + 2, by - 2, bx + bw - 2, by, edge);
                c.fill(bx + 2, by + bh, bx + bw - 2, by + bh + 2, edge);
                c.fill(bx - 2, by + 2, bx, by + bh - 2, edge);
                c.fill(bx + bw, by + 2, bx + bw + 2, by + bh - 2, edge);
            }
            case 4 -> {
                c.fill(bx, by, bx + bw, by + bh, bg);
                for (float yy = by + 1; yy < by + bh; yy += 2) c.fill(bx, yy, bx + bw, yy + 0.6f, AlertDesigns.fa(0x000000, 0.3f * a));
                c.fill(bx, by, bx + bw, by + 1, AlertDesigns.fa(st.accentColor, 0.7f * a));
                c.fill(bx, by + bh - 1, bx + bw, by + bh, AlertDesigns.fa(st.accentColor, 0.7f * a));
            }
            default -> { }
        }
        if (!main) return;

        int acc = AlertDesigns.fa(st.accentColor, a);
        float cy = (y1 + y2) / 2f;
        switch (st.decor) {
            case 1 -> {   // music notes
                float bob = (float) Math.sin(t / 380.0) * 2;
                c.text(Text.literal("♪"), bx - 14, cy - 5 + bob, 1.2f, acc, false, 0);
                c.text(Text.literal("♫"), bx + bw + 4, cy - 5 - bob, 1.2f, acc, false, 0);
            }
            case 2 -> {   // crystals
                float pulse = 0.6f + 0.4f * (float) Math.sin(t / 260.0);
                for (float sx : new float[]{bx - 9, bx + bw + 9}) {
                    c.diamond(sx, cy, 4, acc);
                    c.diamond(sx, cy, 2, AlertDesigns.fa(0xFFFFFF, pulse * a));
                    c.sparkle(sx + (sx < bx ? -5 : 5), cy - 8, 2, AlertDesigns.fa(st.highlightColor, pulse * a));
                }
            }
            case 3 -> {   // pixel brackets
                for (int i = -3; i <= 3; i++) {
                    int d = Math.abs(i);
                    c.fill(bx - 8 + d, cy + i * 1.5f, bx - 6 + d, cy + i * 1.5f + 1.5f, acc);
                    c.fill(bx + bw + 6 - d, cy + i * 1.5f, bx + bw + 8 - d, cy + i * 1.5f + 1.5f, acc);
                }
            }
            case 4 -> {   // hologram lines
                c.fill(bx, by - 3, bx + bw, by - 2.4f, AlertDesigns.fa(st.accentColor, 0.6f * a));
                c.fill(bx, by + bh + 2, bx + bw, by + bh + 2.6f, AlertDesigns.fa(st.accentColor, 0.6f * a));
                float scan = by + (float) ((t / 1800.0) % 1.0) * bh;
                c.fill(bx, scan, bx + bw, scan + 1, AlertDesigns.fa(st.accentColor, 0.25f * a));
            }
            case 5 -> {   // cyber corners
                float L = 6;
                c.fill(bx - 2, by - 2, bx - 2 + L, by - 1, acc);
                c.fill(bx - 2, by - 2, bx - 1, by - 2 + L, acc);
                c.fill(bx + bw + 2 - L, by - 2, bx + bw + 2, by - 1, acc);
                c.fill(bx + bw + 1, by - 2, bx + bw + 2, by - 2 + L, acc);
                c.fill(bx - 2, by + bh + 1, bx - 2 + L, by + bh + 2, acc);
                c.fill(bx - 2, by + bh + 2 - L, bx - 1, by + bh + 2, acc);
                c.fill(bx + bw + 2 - L, by + bh + 1, bx + bw + 2, by + bh + 2, acc);
                c.fill(bx + bw + 1, by + bh + 2 - L, bx + bw + 2, by + bh + 2, acc);
                if ((t / 400) % 2 == 0) c.fill(bx + bw + 5, by, bx + bw + 7, by + 2, AlertDesigns.fa(st.highlightColor, a));
            }
            case 6 -> {   // sparkles
                for (int i = 0; i < 6; i++) {
                    float sx = bx + ((i * 0.37f + 0.1f) % 1f) * bw, sy = i % 2 == 0 ? by - 5 : by + bh + 4;
                    float tw = 0.5f + 0.5f * (float) Math.sin(t / 230.0 + i * 1.7);
                    c.sparkle(sx, sy, i % 3 == 0 ? 3 : 2, AlertDesigns.fa(i % 2 == 0 ? st.accentColor : 0xFFFFFF, tw * a));
                }
            }
            case 7 -> {   // embers
                for (int i = 0; i < 10; i++) {
                    float ph = (float) (((t / 1700.0) + i * 0.137) % 1.0);
                    float ex = bx + ((i * 0.61f) % 1f) * bw, ey = by + bh - ph * (bh + 14);
                    int col = i % 3 == 0 ? 0xFDE047 : st.accentColor;
                    c.fill(ex, ey, ex + 1.2f, ey + 1.2f, AlertDesigns.fa(col, (1 - ph) * a));
                }
            }
            default -> { }
        }
    }

    // =====================================================================================
    // Text helpers
    // =====================================================================================
    private Style style() {
        return AlertDesigns.fontStyle(st().font, st().customFont).withBold(st().bold);
    }

    private int charWidth(char c, Style style, TextRenderer tr) {
        String key = st().font + "|" + st().customFont + "|" + st().bold + "|" + c;
        Integer w = widths.get(key);
        if (w == null) {
            if (widths.size() > 4000) widths.clear();
            w = tr.getWidth(Text.literal(String.valueOf(c)).setStyle(style));
            widths.put(key, w);
        }
        return w;
    }

    private int rowWidth(String text, int[] r) {
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        Style style = style();
        float w = 0;
        for (int i = r[0]; i < r[1]; i++) w += charWidth(text.charAt(i), style, tr) + (i + 1 < r[1] ? st().letterSpacing : 0);
        return Math.round(w);
    }

    /** Uppercase per character so karaoke/word indices stay aligned. */
    private static String upper(String s) {
        char[] c = s.toCharArray();
        for (int i = 0; i < c.length; i++) c[i] = Character.toUpperCase(c[i]);
        return new String(c);
    }

    private static float backOut(float p, float intensity) {
        float s = 1.70158f * Math.max(0f, intensity);
        float x = p - 1f;
        return 1f + (s + 1f) * x * x * x + s * x * x;
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static String clock(long ms) {
        long s = Math.max(0, ms) / 1000;
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }
}

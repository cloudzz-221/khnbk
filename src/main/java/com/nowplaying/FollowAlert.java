package com.nowplaying;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

/**
 * Follow alerts: takes real followers from TikFinity, runs them through the AlertQueue,
 * and draws the chosen design on the screen or at a saved spot in the world.
 */
public class FollowAlert {
    public static final String SAMPLE = "cloudzz_fan";
    private static final float WORLD_PX = 0.015f;   // blocks per alert pixel at world scale 1

    private final TikFinityClient tik;
    private final FollowSettings fs;
    private final ArtCache art;
    private final AlertQueue queue = new AlertQueue(new Random());
    private AlertQueue.Shown soundPlayedFor;

    public float px, py, s;            // screen placement, from layout()
    public boolean worldPreview = false;   // menu toggle: show a sample at the world spot (not saved)

    public FollowAlert(TikFinityClient tik, FollowSettings fs, ArtCache art) {
        this.tik = tik;
        this.fs = fs;
        this.art = art;
    }

    // =====================================================================================
    // Events
    // =====================================================================================
    /** Called every client tick. */
    public void tick(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        boolean visible = fs.visibleNow();
        TikFinityClient.Follower f;
        while ((f = tik.followers.poll()) != null) {
            if (!visible) continue;   // hidden: drop follows instead of piling them up for later
            int design = queue.pickDesign(fs.design, fs.randomDimension, fs.avoidRepeats);
            queue.push(new AlertQueue.Item(f.name(), f.avatarUrl(), design, false), fs.queueMode, fs.maxQueue, now, fs.transitionMs);
        }
        queue.tick(now, fs.totalMs(), fs.queueDelayMs, fs.cooldownMs);
        AlertQueue.Shown cur = queue.current();
        if (cur != null && cur.item().avatarUrl() != null && fs.look.showProfile) art.get(cur.item().avatarUrl(), 64);
        if (fs.sound && cur != null && cur != soundPlayedFor && now - cur.start() >= fs.delayMs) {
            soundPlayedFor = cur;
            playSound(mc);
        }
    }

    /** Local test with a sample name; never touches TikTok or TikFinity. */
    public void playTest() {
        int design = queue.pickDesign(fs.design, fs.randomDimension, fs.avoidRepeats);
        queue.push(new AlertQueue.Item(SAMPLE, null, design, true), fs.queueMode, fs.maxQueue, System.currentTimeMillis(), fs.transitionMs);
    }

    public boolean testing() {
        AlertQueue.Shown c = queue.current();
        return c != null && c.item().test();
    }

    public int waiting() {
        return queue.waiting();
    }

    private void playSound(MinecraftClient mc) {
        SoundEvent ev = switch (fs.soundType) {
            case 1 -> SoundEvents.ENTITY_PLAYER_LEVELUP;
            case 2 -> SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME;
            case 3 -> SoundEvents.UI_TOAST_CHALLENGE_COMPLETE;
            default -> SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
        };
        try {
            mc.getSoundManager().play(PositionedSoundInstance.master(ev, fs.soundPitch));
        } catch (Exception ignored) {}
    }

    // =====================================================================================
    // Screen placement
    // =====================================================================================
    public void layout(MinecraftClient mc) {
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        float w = fs.look.width, h = fs.look.height;
        float sc = Gfx.clamp(fs.scaleNow(), FollowSettings.MIN_SCALE, FollowSettings.MAX_SCALE);
        sc = Math.max(0.3f, Math.min(sc, Math.min((sw - 30f) / w, (sh - 30f) / h)));
        s = sc;
        float cw = w * s, ch = h * s;
        if (fs.anchor == FollowSettings.CUSTOM) {
            px = fs.posX;
            py = fs.posY;
        } else {
            int col = fs.anchor % 3, row = fs.anchor / 3;
            px = col == 0 ? fs.offsetX : (col == 1 ? (sw - cw) / 2f + fs.offsetX : sw - cw - fs.offsetX);
            py = row == 0 ? fs.offsetY : (row == 1 ? (sh - ch) / 2f + fs.offsetY : sh - ch - fs.offsetY);
        }
        px = Math.round(Gfx.clamp(px, 0, Math.max(0, sw - cw)));
        py = Math.round(Gfx.clamp(py, 0, Math.max(0, sh - ch)));
    }

    /** True when alerts should be drawn on the HUD (screen mode, or world mode with no usable world spot). */
    private boolean onScreen(MinecraftClient mc) {
        return fs.placement == 0 || !worldReady(mc);
    }

    public void renderHud(DrawContext ctx, MinecraftClient mc) {
        if (!onScreen(mc)) return;
        AlertQueue.Shown cur = queue.current(), prev = queue.previous();
        if (cur == null && prev == null) return;
        layout(mc);
        long now = System.currentTimeMillis();
        ScreenCanvas c = new ScreenCanvas(ctx, mc.textRenderer);
        c.push();
        c.translate(px, py);
        c.scale(s);
        drawShown(c, prev, now, queue.previousFade(now, fs.transitionMs), true);
        drawShown(c, cur, now, 1f, true);
        c.pop();
    }

    /** Placement editor preview: a still sample with an outline and a resize handle. */
    public void renderPreview(DrawContext ctx, MinecraftClient mc, float mx, float my) {
        layout(mc);
        ScreenCanvas c = new ScreenCanvas(ctx, mc.textRenderer);
        float w = fs.look.width, h = fs.look.height;
        c.push();
        c.translate(px, py);
        c.scale(s);
        AlertDesigns.draw(c, fs.look, fs.design, SAMPLE, null, fs.opacityNow(), System.currentTimeMillis() % 6000, 7, 1f, 1f);
        c.outline(-5, -5, w + 10, h + 10, 16, 1, 0x66FFFFFF);
        float lx = (mx - px) / s, ly = (my - py) / s;
        int hc = Gfx.in(lx, ly, w - 12, h - 12, 18, 18) ? 0xFF000000 | fs.look.styles[fs.design].main : 0xCCFFFFFF;
        for (int off = 3; off <= 9; off += 3) {
            for (int k = 0; k <= off; k++) c.fill(w + 3 - off + k, h + 3 - k, w + 4 - off + k, h + 4 - k, hc);
        }
        c.pop();
    }

    public boolean onHandle(float mx, float my) {
        float lx = (mx - px) / s, ly = (my - py) / s;
        return Gfx.in(lx, ly, fs.look.width - 12, fs.look.height - 12, 18, 18);
    }

    public boolean onCard(float mx, float my) {
        float lx = (mx - px) / s, ly = (my - py) / s;
        return Gfx.in(lx, ly, -5, -5, fs.look.width + 10, fs.look.height + 10);
    }

    /** Small still preview of a design (menu cards). */
    public void drawPreview(Canvas c, int design, float x, float y, float scale, long t) {
        c.push();
        c.translate(x, y);
        c.scale(scale);
        AlertDesigns.draw(c, fs.look, design, SAMPLE, null, 1f, t, 7, 1f, 1f);
        c.pop();
    }

    // =====================================================================================
    // World placement
    // =====================================================================================
    public static String dimension(MinecraftClient mc) {
        return mc.world == null ? "" : mc.world.getRegistryKey().getValue().toString();
    }

    private boolean worldReady(MinecraftClient mc) {
        return fs.worldSet && mc.world != null && fs.worldDim.equals(dimension(mc));
    }

    public void placeInFront(MinecraftClient mc) {
        if (mc.player == null) return;
        Vec3d eye = mc.player.getEyePos();
        Vec3d p = eye.add(Vec3d.fromPolar(0, mc.player.getYaw()).multiply(4));
        setWorld(mc, p, eye);
    }

    public boolean placeAtCrosshair(MinecraftClient mc) {
        HitResult hit = mc.crosshairTarget;
        if (mc.player == null || hit == null || hit.getType() == HitResult.Type.MISS) return false;
        setWorld(mc, hit.getPos().add(0, 1.6, 0), mc.player.getEyePos());
        return true;
    }

    private void setWorld(MinecraftClient mc, Vec3d p, Vec3d eye) {
        fs.worldX = p.x;
        fs.worldY = p.y;
        fs.worldZ = p.z;
        fs.worldDim = dimension(mc);
        fs.worldYaw = (float) Math.toDegrees(Math.atan2(eye.x - p.x, eye.z - p.z));
        fs.worldSet = true;
        fs.save();
    }

    public void renderWorld(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;
        boolean preview = worldPreview && mc.currentScreen instanceof ConfigScreen;
        if (fs.placement != 1 && !preview) return;
        if (!worldReady(mc)) return;
        AlertQueue.Shown cur = queue.current(), prev = queue.previous();
        if (cur == null && prev == null && !preview) return;
        MatrixStack m = ctx.matrices();
        OrderedRenderCommandQueue q = ctx.commandQueue();
        if (m == null || q == null) return;

        Vec3d pos = new Vec3d(fs.worldX, fs.worldY + fs.worldHeight, fs.worldZ);
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        if (cam.distanceTo(pos) > fs.worldDistance) return;
        long now = System.currentTimeMillis();
        float w = fs.look.width, h = fs.look.height;

        m.push();
        m.translate(pos.x - cam.x, pos.y - cam.y, pos.z - cam.z);
        double dx = cam.x - pos.x, dy = cam.y - pos.y, dz = cam.z - pos.z;
        if (fs.worldFace) {
            m.multiply(RotationAxis.POSITIVE_Y.rotation((float) Math.atan2(dx, dz)));
            m.multiply(RotationAxis.POSITIVE_X.rotation((float) -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
        } else {
            m.multiply(RotationAxis.POSITIVE_Y.rotation((float) Math.toRadians(fs.worldYaw)));
        }
        float k = WORLD_PX * fs.worldScale * fs.scaleNow();
        m.scale(k, -k, k);
        WorldCanvas wc = new WorldCanvas(m, q, mc.textRenderer, false);
        wc.translate(-w / 2f, -h / 2f);
        if (cur == null && prev == null) {
            AlertDesigns.draw(wc, fs.look, fs.design, SAMPLE, null, fs.opacityNow(), now % 6000, 7, 1f, 1f);
        } else {
            drawShown(wc, prev, now, queue.previousFade(now, fs.transitionMs), false);
            drawShown(wc, cur, now, 1f, false);
        }
        wc.flush();
        m.pop();
    }

    // =====================================================================================
    // Drawing one alert with its animation
    // =====================================================================================
    private void drawShown(Canvas c, AlertQueue.Shown sh, long now, float extra, boolean screen) {
        if (sh == null || extra <= 0.005f) return;
        long t = now - sh.start();
        long fi = fs.fadeIn && !fs.instant ? fs.fadeInMs : 0;
        long fo = fs.fadeOut && !fs.instant ? fs.fadeOutMs : 0;
        float raw = AlertQueue.alpha(t, fs.delayMs, fi, fs.displayMs, fo);
        if (fs.instant) raw = t >= fs.delayMs && t < fs.totalMs() ? 1f : 0f;
        if (raw <= 0.005f) return;

        boolean dissolve = fs.dissolve && screen && raw < 1f;
        float a = (dissolve ? 1f : raw) * extra * fs.opacityNow();
        long te = Math.max(0, t - fs.delayMs);
        float sc = fs.scaleAnim ? 0.9f + 0.1f * raw * raw * (3f - 2f * raw) : 1f;
        float dy = fs.floatAnim ? (float) Math.sin(t / 420.0) * 2.5f : 0f;
        float glowMul = fs.glowPulse ? 0.6f + 0.4f * (float) Math.sin(t / 230.0) : 1f;
        float pf = te < fs.particleMs ? Math.min(1f, (fs.particleMs - te) / 300f) : 0f;
        String url = sh.item().avatarUrl();
        Identifier av = screen && fs.look.showProfile && url != null ? art.get(url, 64) : null;

        float w = fs.look.width, h = fs.look.height;
        c.push();
        c.translate(w / 2f, h / 2f + dy);
        c.scale(sc);
        c.translate(-w / 2f, -h / 2f);
        Canvas target = dissolve ? new DissolveCanvas(c, raw) : c;
        AlertDesigns.draw(target, fs.look, sh.item().design(), sh.item().name(), av, a, te, sh.item().name().hashCode(), glowMul, pf);
        c.pop();
    }
}

package com.nowplaying;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Decides which follow alert is on screen and when. Pure Java (no Minecraft), so it is unit-tested.
 * Modes: REPLACE shows a new follower at once (the old alert cross-fades out), QUEUE shows every follower in turn,
 * LATEST keeps only the newest waiting follower.
 */
public final class AlertQueue {
    public static final int REPLACE = 0, QUEUE = 1, LATEST = 2;

    /** One alert: who, which design (fixed for its whole life), and whether it is a local test. */
    public record Item(String name, String avatarUrl, int design, boolean test) {}

    /** An alert being shown, and when it started. */
    public record Shown(Item item, long start) {}

    private final ArrayDeque<Item> pending = new ArrayDeque<>();
    private final Random rnd;
    private int lastRandom = -1;
    private Shown current, previous;
    private long previousEnd = 0;
    private long lastStart = Long.MIN_VALUE / 4, freeAt = Long.MIN_VALUE / 4;

    public AlertQueue(Random rnd) {
        this.rnd = rnd;
    }

    /** Design for a new follower. Random mode picks Overworld, Nether or The End (never Cloudzz Purple). */
    public int pickDesign(int chosen, boolean random, boolean avoidRepeats) {
        if (!random) return chosen;
        List<Integer> options = new ArrayList<>(List.of(1, 2, 3));
        if (avoidRepeats && lastRandom > 0) options.remove(Integer.valueOf(lastRandom));
        int pick = options.get(rnd.nextInt(options.size()));
        lastRandom = pick;
        return pick;
    }

    public void push(Item item, int mode, int maxQueue, long now, long transitionMs) {
        if (item.test() || mode == REPLACE) {
            if (current != null) {
                previous = current;
                previousEnd = now + Math.max(0, transitionMs);
            }
            current = new Shown(item, now);
            lastStart = now;
            if (mode == REPLACE) pending.clear();
            return;
        }
        if (mode == LATEST) pending.clear();
        if (pending.size() < Math.max(1, maxQueue)) pending.add(item);
    }

    /**
     * Moves time forward. totalMs = one alert's full length; gapMs = pause before the next waiting alert;
     * cooldownMs = minimum time between two alert starts.
     */
    public void tick(long now, long totalMs, long gapMs, long cooldownMs) {
        if (current != null && now - current.start() >= totalMs) {
            current = null;
            freeAt = now + Math.max(0, gapMs);
        }
        if (previous != null && now >= previousEnd) previous = null;
        if (current == null && !pending.isEmpty() && now >= freeAt && now - lastStart >= cooldownMs) {
            current = new Shown(pending.poll(), now);
            lastStart = now;
        }
    }

    public Shown current() { return current; }

    /** The alert being cross-faded out after a replace, or null. */
    public Shown previous() { return previous; }

    /** 1 → 0 over the cross-fade of the replaced alert. */
    public float previousFade(long now, long transitionMs) {
        if (previous == null || transitionMs <= 0) return 0f;
        return Math.max(0f, Math.min(1f, (previousEnd - now) / (float) transitionMs));
    }

    public int waiting() { return pending.size(); }

    public void clear() {
        pending.clear();
        current = null;
        previous = null;
    }

    /** Opacity of an alert t ms after its start, before style effects. */
    public static float alpha(long t, long delay, long fadeIn, long display, long fadeOut) {
        long te = t - delay;
        if (te < 0) return 0f;
        if (te < fadeIn) return te / (float) fadeIn;
        if (te < fadeIn + display) return 1f;
        if (fadeOut <= 0) return 0f;
        return Math.max(0f, 1f - (te - fadeIn - display) / (float) fadeOut);
    }
}

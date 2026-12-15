package com.nowplaying;

import java.util.ArrayList;
import java.util.List;

/** Follow-alert behaviour, timing, placement and TikFinity connection. Saved to config/nowplaying_follow.json. */
public class FollowSettings {
    static final String FILE = "nowplaying_follow.json";
    public static final float MIN_SCALE = 0.5f, MAX_SCALE = 3.0f;
    public static final int DESIGNS = 4;
    public static final String[] DESIGN_NAMES = {"Cloudzz Purple", "Overworld", "Nether", "The End"};
    public static final String[] ANCHORS = {"Top left", "Top center", "Top right", "Center left", "Center", "Center right",
            "Bottom left", "Bottom center", "Bottom right", "Custom (drag)"};
    public static final int CUSTOM = 9;
    public static final String[] QUEUE_MODES = {"Replace immediately", "Queue notifications", "Show latest"};
    public static final String[] SOUNDS = {"Experience orb", "Level up", "Amethyst chime", "Challenge complete"};

    /** A user-saved alert look. */
    public static class NamedLook {
        public String name;
        public AlertLook look;

        public NamedLook() {}

        public NamedLook(String name, AlertLook look) {
            this.name = name;
            this.look = look;
        }
    }

    // TikFinity connection (kept by resets)
    public String host = "127.0.0.1";
    public int port = 21213;

    public AlertLook look = new AlertLook();
    public List<NamedLook> presets = new ArrayList<>();

    // design selection
    public int design = 0;
    public boolean randomDimension = false;
    public boolean avoidRepeats = true;

    // placement
    public int placement = 0;               // 0 screen, 1 fixed world position
    public int anchor = 1;
    public int offsetX = 0, offsetY = 34;
    public int posX = 0, posY = 0;          // custom position (anchor = Custom)
    public float scale = 1.0f;
    public float opacity = 1.0f;
    public boolean customPos = false;       // legacy field from older versions; migrated to anchor = Custom

    // world placement
    public boolean worldSet = false;
    public double worldX, worldY, worldZ;
    public String worldDim = "";
    public float worldYaw = 0f;
    public boolean worldFace = true;
    public float worldScale = 1.0f;
    public float worldDistance = 64f;
    public float worldHeight = 0f;          // extra blocks above the placed spot

    // animation (independent pieces, combinable)
    public boolean fadeIn = true, fadeOut = true;
    public boolean scaleAnim = false, dissolve = false, glowPulse = false, floatAnim = false, instant = false;
    public int fadeInMs = 250, displayMs = 1450, fadeOutMs = 300;
    public int delayMs = 0, transitionMs = 250, particleMs = 2000, cooldownMs = 0;

    // multiple followers
    public int queueMode = 1;
    public int maxQueue = 50;
    public int queueDelayMs = 300;

    // sound
    public boolean sound = false;
    public int soundType = 0;
    public float soundPitch = 1.0f;

    public void load() {
        Cfg.load(this, FILE);
        if (look == null) look = new AlertLook();
        look.sanitize();
        if (presets == null) presets = new ArrayList<>();
        presets.removeIf(p -> p == null || p.look == null || p.name == null);
        presets.forEach(p -> p.look.sanitize());
        design = Math.max(0, Math.min(DESIGNS - 1, design));
        anchor = Math.max(0, Math.min(CUSTOM, anchor));
        queueMode = Math.max(0, Math.min(2, queueMode));
        soundType = Math.max(0, Math.min(SOUNDS.length - 1, soundType));
        scale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
        if (customPos) { anchor = CUSTOM; customPos = false; }   // older versions: dragged position
        if (worldDim == null) worldDim = "";
    }

    public void save() {
        Cfg.save(this, FILE);
    }

    /** Resets everything except the TikFinity connection and saved presets. */
    public void resetDefaults() {
        String h = host;
        int p = port;
        List<NamedLook> keep = presets;
        Cfg.copy(new FollowSettings(), this);
        host = h;
        port = p;
        presets = keep;
    }

    /** Total time one alert takes, including its delay. */
    public long totalMs() {
        return delayMs + (fadeIn && !instant ? fadeInMs : 0) + displayMs + (fadeOut && !instant ? fadeOutMs : 0);
    }

    // ----- values after Stream Mode / Hide UI are applied -----
    private static StreamSettings s() { return NowPlayingClient.STREAM; }

    public boolean visibleNow() { return !s().hideAll && (!s().enabled || s().showAlerts); }
    public float opacityNow() { return s().enabled ? s().alertOpacity : opacity; }
    public float scaleNow() { return s().enabled ? s().alertScale : scale; }

    public void setScaleNow(float v) {
        if (s().enabled) s().alertScale = v;
        else scale = v;
    }
}

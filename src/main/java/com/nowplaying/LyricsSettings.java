package com.nowplaying;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Lyrics behaviour, placement and timing, plus the current style and saved presets. Saved to config/nowplaying_lyrics.json. */
public class LyricsSettings {
    static final String FILE = "nowplaying_lyrics.json";
    public static final String[] PLACE_MODES = {"In front of me (each line)", "Fixed world spot"};

    // general
    public boolean enabled = true;
    public boolean showCurrent = true;
    public boolean showNext = true;
    public boolean showPrev = false;
    public boolean autoFetch = true;

    // placement
    public int placeMode = 0;
    public float distance = 6.0f;      // blocks in front of you
    public float height = 1.5f;        // blocks above eye level
    public float hpos = 0f;            // degrees left (-) / right (+) of where you look
    public float vpos = 0f;            // degrees below (-) / above (+) the horizon
    public float spread = 70f;         // widest angle a line may cover, degrees
    public boolean facePlayer = true;
    public boolean keepOnScreen = false;
    public float displayScale = 1.0f;

    // fixed world spot
    public boolean worldSet = false;
    public double worldX, worldY, worldZ;
    public String worldDim = "";
    public float worldYaw = 0f;
    public float worldDistance = 64f;

    // timing
    public boolean syncTyping = true;
    public boolean wordSync = true;
    public float transition = 0.5f;    // seconds the old line takes to fade out
    public int offsetMs = 0;
    public float nextPreview = 0f;     // seconds before the next line to show it; 0 = always
    public boolean countdown = true;

    // advanced
    public boolean searchFallback = true;
    public boolean seeThrough = false;
    public boolean debug = false;

    // style + presets
    public LyricsStyle style = LyricsPresets.builtIns().get(0).style;
    public String presetName = "Cloudzz Purple";
    public List<LyricsPresets.Named> customPresets = new ArrayList<>();

    /** Shows sample lyrics in the world while the menu is open (not saved). */
    public transient boolean previewInWorld = false;

    public void load() {
        Cfg.load(this, FILE);
        migrateOldStyle();
        if (style == null) style = LyricsPresets.builtIns().get(0).style;
        style.sanitize();
        if (customPresets == null) customPresets = new ArrayList<>();
        customPresets.removeIf(p -> p == null || p.name == null || p.style == null);
        customPresets.forEach(p -> p.style.sanitize());
        placeMode = Math.max(0, Math.min(1, placeMode));
        if (worldDim == null) worldDim = "";
        if (presetName == null) presetName = "";
    }

    /** Older versions kept the style fields at the top level; carry them over once. */
    private void migrateOldStyle() {
        try {
            Path f = Cfg.file(FILE);
            if (!Files.exists(f)) return;
            JsonObject root = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
            if (root.has("style") || !root.has("textColor")) return;
            LyricsStyle old = Cfg.GSON.fromJson(root.toString(), LyricsStyle.class);
            if (old == null) return;
            if (root.has("background") && root.get("background").getAsBoolean()) old.bgStyle = 1;
            style = old;
            presetName = "My old style";
        } catch (Exception ignored) {}
    }

    public void save() { Cfg.save(this, FILE); }

    /** Resets everything except saved custom presets. */
    public void resetDefaults() {
        List<LyricsPresets.Named> keep = customPresets;
        Cfg.copy(new LyricsSettings(), this);
        customPresets = keep;
    }

    // ----- values after Stream Mode / Hide UI are applied -----
    private static StreamSettings s() { return NowPlayingClient.STREAM; }

    public boolean visibleNow() { return enabled && !s().hideAll && (!s().enabled || s().showLyrics); }
    public float opacityNow() { return s().enabled ? s().lyricsOpacity : style.opacity; }
    public float sizeNow() { return (s().enabled ? s().lyricsSize : style.size) * displayScale; }
    public float distanceNow() { return s().enabled ? s().lyricsDistance : distance; }
    public float heightNow() { return s().enabled ? s().lyricsHeight : height; }
    public float hposNow() { return s().enabled ? s().lyricsHPos : hpos; }
    public float vposNow() { return s().enabled ? s().lyricsVPos : vpos; }
}

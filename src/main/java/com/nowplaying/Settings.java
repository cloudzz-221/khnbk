package com.nowplaying;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** User-adjustable look and position of the player. Saved to config/nowplaying_ui.json. */
public class Settings {
    public static final float MIN_SCALE = 0.6f, MAX_SCALE = 2.2f;
    public static final float MIN_ALPHA = 0.15f, MAX_ALPHA = 1.0f;

    public boolean hudVisible = true;
    public boolean editMode = true;
    public boolean locked = false;
    public boolean customPos = false;   // false = default spot (left edge, vertically centered)
    public int posX = 0, posY = 0;      // top-left of the card in scaled GUI pixels
    public float scale = 1.0f;
    public float alpha = 0.55f;         // background opacity
    public int accent = 0x1DB954;       // RGB
    public int style = 0;               // 0 Glass, 1 Minimal, 2 Neon
    public boolean showArt = true;
    public int bgColor = 0x0E0E10;      // RGB of the card background
    public int textColor = 0xFFFFFF;    // RGB of the song title
    public int artSize = 72;            // album art size in card pixels (40-72)
    public float textScale = 1.0f;      // title/artist size multiplier

    /** Appearance presets: name, accent, background, title colour, style, opacity. */
    public static final String[] LOOK_NAMES = {"Spotify Green", "Cloudzz Purple", "Midnight Blue", "Neon Pink", "Slate", "Sunset"};
    public static final int[][] LOOKS = {
            {0x1DB954, 0x0E0E10, 0xFFFFFF, 0, 55},
            {0xA855F7, 0x120A1E, 0xF3E8FF, 0, 60},
            {0x3B82F6, 0x0A1020, 0xE0F2FE, 1, 65},
            {0xEC4899, 0x14060F, 0xFFFFFF, 2, 55},
            {0x94A3B8, 0x1E293B, 0xF1F5F9, 1, 80},
            {0xF97316, 0x1A0B05, 0xFFEDD5, 0, 60}};

    public void applyLook(int i) {
        int[] l = LOOKS[i];
        accent = l[0]; bgColor = l[1]; textColor = l[2]; style = l[3]; alpha = l[4] / 100f;
    }

    // ----- values after Stream Mode / Hide UI are applied -----
    private static StreamSettings s() { return NowPlayingClient.STREAM; }

    public boolean visibleNow() { return !s().hideAll && (s().enabled ? s().showPlayer : hudVisible); }
    public float alphaNow() { return s().enabled ? s().playerAlpha : alpha; }
    public float scaleNow() { return s().enabled ? s().playerScale : scale; }

    public void setScaleNow(float v) {
        if (s().enabled) s().playerScale = v;
        else scale = v;
    }

    public void resetDefaults() {
        hudVisible = true; editMode = true; locked = false; customPos = false;
        scale = 1.0f; alpha = 0.55f; accent = 0x1DB954; style = 0; showArt = true;
        bgColor = 0x0E0E10; textColor = 0xFFFFFF; artSize = 72; textScale = 1.0f;
    }

    private final Path file = FabricLoader.getInstance().getConfigDir().resolve("nowplaying_ui.json");

    public void load() {
        try {
            if (!Files.exists(file)) return;
            JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            hudVisible = bool(o, "hudVisible", hudVisible);
            editMode = bool(o, "editMode", editMode);
            locked = bool(o, "locked", locked);
            customPos = bool(o, "customPos", customPos);
            posX = (int) num(o, "posX", posX);
            posY = (int) num(o, "posY", posY);
            scale = Math.max(MIN_SCALE, Math.min(MAX_SCALE, (float) num(o, "scale", scale)));
            alpha = Math.max(MIN_ALPHA, Math.min(MAX_ALPHA, (float) num(o, "alpha", alpha)));
            accent = ((int) num(o, "accent", accent)) & 0xFFFFFF;
            style = Math.max(0, Math.min(2, (int) num(o, "style", style)));
            showArt = bool(o, "showArt", showArt);
            bgColor = ((int) num(o, "bgColor", bgColor)) & 0xFFFFFF;
            textColor = ((int) num(o, "textColor", textColor)) & 0xFFFFFF;
            artSize = Math.max(40, Math.min(72, (int) num(o, "artSize", artSize)));
            textScale = Math.max(0.7f, Math.min(1.3f, (float) num(o, "textScale", textScale)));
        } catch (Exception ignored) {
            // a broken file just means defaults
        }
    }

    public void save() {
        try {
            JsonObject o = new JsonObject();
            o.addProperty("hudVisible", hudVisible);
            o.addProperty("editMode", editMode);
            o.addProperty("locked", locked);
            o.addProperty("customPos", customPos);
            o.addProperty("posX", posX);
            o.addProperty("posY", posY);
            o.addProperty("scale", scale);
            o.addProperty("alpha", alpha);
            o.addProperty("accent", accent);
            o.addProperty("style", style);
            o.addProperty("showArt", showArt);
            o.addProperty("bgColor", bgColor);
            o.addProperty("textColor", textColor);
            o.addProperty("artSize", artSize);
            o.addProperty("textScale", textScale);
            Files.writeString(file, o.toString());
        } catch (Exception ignored) {}
    }

    private static boolean bool(JsonObject o, String k, boolean d) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsBoolean() : d;
    }

    private static double num(JsonObject o, String k, double d) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsDouble() : d;
    }
}

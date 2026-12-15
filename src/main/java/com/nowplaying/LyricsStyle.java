package com.nowplaying;

/** How lyrics look. This is what a lyrics preset saves and applies. */
public class LyricsStyle {
    public static final String[] FONTS = {"Minecraft", "Uniform", "Custom (resource pack)"};
    public static final String[] ALIGNS = {"Left", "Center", "Right"};
    public static final String[] ANIMS = {"Pop", "Fade", "Typewriter", "Smooth Reveal", "Wave", "Static"};
    public static final String[] MODES = {"Normal", "Karaoke"};
    public static final String[] BACKGROUNDS = {"None", "Panel", "Glass", "Pixel frame", "Scanlines"};
    public static final String[] DECOR = {"None", "Music notes", "Crystals", "Pixel brackets", "Hologram lines", "Cyber corners", "Sparkles", "Embers"};
    public static final int POP = 0, FADE = 1, TYPEWRITER = 2, REVEAL = 3, WAVE = 4, STATIC = 5;

    public int font = 0;
    public String customFont = "";
    public boolean bold = true;
    public boolean uppercase = false;
    public float size = 4.0f;
    public int lineWidth = 40;

    public int textColor = 0xD8B4FE;
    public int accentColor = 0xA855F7;
    public int highlightColor = 0xF0ABFC;
    public int upcomingColor = 0x8B6FB3;
    public float opacity = 1.0f;

    public boolean outline = true;
    public int outlineColor = 0x2E1065;
    public boolean shadow = false;

    public int bgStyle = 0;
    public int bgColor = 0x12081F;
    public float bgOpacity = 0.45f;

    public float glow = 0f;
    public int glowColor = 0xA855F7;
    public int decor = 0;

    public float letterSpacing = 0f;
    public float lineSpacing = 2f;
    public int align = 1;

    public int anim = TYPEWRITER;
    public float typeSpeed = 2.0f;
    public float animDuration = 0.5f;
    public float intensity = 1.0f;

    public int mode = 0;               // 0 normal, 1 karaoke
    public float highlightOpacity = 1.0f;
    public float upcomingOpacity = 0.45f;

    public LyricsStyle copy() {
        LyricsStyle c = new LyricsStyle();
        Cfg.copy(this, c);
        return c;
    }

    void sanitize() {
        if (customFont == null) customFont = "";
        font = clampI(font, 0, FONTS.length - 1);
        align = clampI(align, 0, 2);
        anim = clampI(anim, 0, ANIMS.length - 1);
        mode = clampI(mode, 0, 1);
        bgStyle = clampI(bgStyle, 0, BACKGROUNDS.length - 1);
        decor = clampI(decor, 0, DECOR.length - 1);
        lineWidth = clampI(lineWidth, 10, 80);
    }

    private static int clampI(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}

package com.nowplaying;

import java.util.ArrayList;
import java.util.List;

/** Built-in lyric looks. They are rebuilt from code every time, so a custom preset can never overwrite them. */
public final class LyricsPresets {
    private LyricsPresets() {}

    /** A named style (built-in or user-made). */
    public static class Named {
        public String name;
        public LyricsStyle style;

        public Named() {}

        public Named(String name, LyricsStyle style) {
            this.name = name;
            this.style = style;
        }
    }

    public static List<Named> builtIns() {
        List<Named> l = new ArrayList<>();
        LyricsStyle s;

        s = new LyricsStyle();   // 1. Cloudzz Purple
        s.textColor = 0xE9D5FF; s.accentColor = 0xA855F7; s.highlightColor = 0xF0ABFC; s.upcomingColor = 0x8B6FB3;
        s.outline = true; s.outlineColor = 0x2E1065; s.bgStyle = 1; s.bgColor = 0x12081F; s.bgOpacity = 0.45f;
        s.glow = 0.55f; s.glowColor = 0xA855F7; s.decor = 6; s.anim = LyricsStyle.TYPEWRITER;
        l.add(new Named("Cloudzz Purple", s));

        s = new LyricsStyle();   // 2. Clean Minimal
        s.textColor = 0xFFFFFF; s.accentColor = 0xE5E7EB; s.highlightColor = 0xFFFFFF; s.upcomingColor = 0xA1A1AA;
        s.bold = false; s.outline = false; s.shadow = true; s.bgStyle = 0; s.glow = 0f; s.decor = 0;
        s.anim = LyricsStyle.FADE; s.lineSpacing = 3f;
        l.add(new Named("Clean Minimal", s));

        s = new LyricsStyle();   // 3. Neon Cyber
        s.textColor = 0x67E8F9; s.accentColor = 0xFF2BD6; s.highlightColor = 0xFF5CE1; s.upcomingColor = 0x2B8A9E;
        s.uppercase = true; s.outline = true; s.outlineColor = 0x5B0A4A; s.bgStyle = 4; s.bgColor = 0x05060F; s.bgOpacity = 0.4f;
        s.glow = 0.9f; s.glowColor = 0x22D3EE; s.decor = 5; s.anim = LyricsStyle.REVEAL; s.letterSpacing = 1f;
        l.add(new Named("Neon Cyber", s));

        s = new LyricsStyle();   // 4. Karaoke
        s.mode = 1; s.textColor = 0xE5E7EB; s.accentColor = 0xFACC15; s.highlightColor = 0xFACC15; s.upcomingColor = 0x6B7280;
        s.upcomingOpacity = 0.7f; s.outline = true; s.outlineColor = 0x111827; s.bgStyle = 1; s.bgColor = 0x0B1120; s.bgOpacity = 0.5f;
        s.glow = 0.25f; s.glowColor = 0xFACC15; s.decor = 1; s.anim = LyricsStyle.STATIC;
        l.add(new Named("Karaoke", s));

        s = new LyricsStyle();   // 5. Minecraft Classic
        s.textColor = 0xFFFFFF; s.accentColor = 0xFFFF55; s.highlightColor = 0xFFFF55; s.upcomingColor = 0xAAAAAA;
        s.bold = false; s.outline = true; s.outlineColor = 0x3F3F3F; s.shadow = false; s.bgStyle = 0; s.glow = 0f; s.decor = 0;
        s.anim = LyricsStyle.TYPEWRITER;
        l.add(new Named("Minecraft Classic", s));

        s = new LyricsStyle();   // 6. End Crystal
        s.textColor = 0xF3E8FF; s.accentColor = 0xD946EF; s.highlightColor = 0xF5D0FE; s.upcomingColor = 0x9F7AC9;
        s.outline = true; s.outlineColor = 0x3B0764; s.bgStyle = 2; s.bgColor = 0x1A0B2E; s.bgOpacity = 0.35f;
        s.glow = 0.8f; s.glowColor = 0xD946EF; s.decor = 2; s.anim = LyricsStyle.POP;
        l.add(new Named("End Crystal", s));

        s = new LyricsStyle();   // 7. Retro Music Player
        s.textColor = 0x86EFAC; s.accentColor = 0x22C55E; s.highlightColor = 0xFDE047; s.upcomingColor = 0x3F7A52;
        s.uppercase = true; s.bold = false; s.outline = false; s.shadow = true; s.bgStyle = 3; s.bgColor = 0x07110A; s.bgOpacity = 0.8f;
        s.glow = 0.2f; s.glowColor = 0x22C55E; s.decor = 3; s.anim = LyricsStyle.TYPEWRITER; s.letterSpacing = 1f;
        l.add(new Named("Retro Music Player", s));

        s = new LyricsStyle();   // 8. Glass Hologram
        s.textColor = 0xE0F2FE; s.accentColor = 0x60A5FA; s.highlightColor = 0xC4B5FD; s.upcomingColor = 0x7DA3C8;
        s.opacity = 0.92f; s.outline = false; s.shadow = false; s.bgStyle = 2; s.bgColor = 0x1E3A8A; s.bgOpacity = 0.22f;
        s.glow = 0.5f; s.glowColor = 0x818CF8; s.decor = 4; s.anim = LyricsStyle.REVEAL;
        l.add(new Named("Glass Hologram", s));

        s = new LyricsStyle();   // 9. Sunset Vinyl
        s.textColor = 0xFED7AA; s.accentColor = 0xFB923C; s.highlightColor = 0xF472B6; s.upcomingColor = 0xB0785A;
        s.outline = true; s.outlineColor = 0x4C0519; s.bgStyle = 1; s.bgColor = 0x2A0E12; s.bgOpacity = 0.4f;
        s.glow = 0.5f; s.glowColor = 0xF97316; s.decor = 1; s.anim = LyricsStyle.POP;
        l.add(new Named("Sunset Vinyl", s));

        s = new LyricsStyle();   // 10. Aurora
        s.textColor = 0xA7F3D0; s.accentColor = 0x34D399; s.highlightColor = 0x93C5FD; s.upcomingColor = 0x5E9C86;
        s.outline = true; s.outlineColor = 0x064E3B; s.bgStyle = 0; s.glow = 0.7f; s.glowColor = 0x2DD4BF; s.decor = 6;
        s.anim = LyricsStyle.WAVE; s.intensity = 0.8f;
        l.add(new Named("Aurora", s));

        s = new LyricsStyle();   // 11. Nether Flame
        s.textColor = 0xFDE68A; s.accentColor = 0xF97316; s.highlightColor = 0xEF4444; s.upcomingColor = 0xA16207;
        s.outline = true; s.outlineColor = 0x450A0A; s.bgStyle = 0; s.glow = 0.7f; s.glowColor = 0xF97316; s.decor = 7;
        s.anim = LyricsStyle.POP;
        l.add(new Named("Nether Flame", s));

        s = new LyricsStyle();   // 12. Ocean Echo
        s.textColor = 0xBAE6FD; s.accentColor = 0x0EA5E9; s.highlightColor = 0x67E8F9; s.upcomingColor = 0x5A88A8;
        s.bold = false; s.outline = true; s.outlineColor = 0x082F49; s.bgStyle = 2; s.bgColor = 0x082F49; s.bgOpacity = 0.3f;
        s.glow = 0.35f; s.glowColor = 0x0EA5E9; s.decor = 4; s.anim = LyricsStyle.FADE;
        l.add(new Named("Ocean Echo", s));
        return l;
    }
}

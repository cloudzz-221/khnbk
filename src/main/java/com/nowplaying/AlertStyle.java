package com.nowplaying;

/** The look of one alert design. Every design keeps its own copy, so each can be tuned independently. */
public class AlertStyle {
    public int main, accent, border, glow, username, community, bg, particleColor;
    public boolean bgEnabled = true;
    public float bgOpacity = 0.88f;
    public int borderThickness = 2;
    public float borderOpacity = 1f;
    public float corner = 12f;
    public float glowIntensity = 0.85f;
    public float shadow = 0.35f;
    public boolean crown = true;
    public boolean decor = true;
    public float decorIntensity = 1f;
    public boolean particles = true;
    public float particleIntensity = 0.85f;
    public int particleCount = 14;
    public float particleSpeed = 1f;
    public int particleLifeMs = 2400;

    /** Defaults for design 0 Cloudzz Purple, 1 Overworld, 2 Nether, 3 The End. */
    public static AlertStyle defaults(int design) {
        AlertStyle s = new AlertStyle();
        switch (design) {
            case 1 -> { s.main = 0x4ADE80; s.accent = 0x15803D; s.border = 0x22C55E; s.glow = 0x16A34A; s.username = 0xFFFFFF;
                        s.community = 0x4ADE80; s.bg = 0x06120A; s.particleColor = 0x86EFAC; s.corner = 10; }
            case 2 -> { s.main = 0xF97316; s.accent = 0x7F1D1D; s.border = 0xEF4444; s.glow = 0xF97316; s.username = 0xFFFFFF;
                        s.community = 0xEF4444; s.bg = 0x140404; s.particleColor = 0xFDBA74; s.corner = 6; s.particleCount = 18; }
            case 3 -> { s.main = 0xC084FC; s.accent = 0x3B0764; s.border = 0xA855F7; s.glow = 0x9333EA; s.username = 0xFFFFFF;
                        s.community = 0xC084FC; s.bg = 0x0B0614; s.particleColor = 0xE9D5FF; s.corner = 10; }
            default -> { s.main = 0xA855F7; s.accent = 0x6D28D9; s.border = 0xC084FC; s.glow = 0x9333EA; s.username = 0xFFFFFF;
                        s.community = 0xA855F7; s.bg = 0x0A0612; s.particleColor = 0xC084FC; s.corner = 12; }
        }
        return s;
    }

    public AlertStyle copy() {
        AlertStyle c = new AlertStyle();
        Cfg.copy(this, c);
        return c;
    }
}

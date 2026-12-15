package com.nowplaying;

/** Everything about how alerts look (saved in alert presets). Behaviour and placement live in FollowSettings. */
public class AlertLook {
    public AlertStyle[] styles = {AlertStyle.defaults(0), AlertStyle.defaults(1), AlertStyle.defaults(2), AlertStyle.defaults(3)};

    public float width = 360f, height = 80f;

    // text
    public int font = 0;                  // 0 Minecraft, 1 Uniform, 2 custom resource-pack font
    public String customFont = "";
    public float usernameSize = 2.0f;
    public int usernameAlign = 1;         // 0 left, 1 center, 2 right
    public boolean usernameShadow = true;
    public boolean usernameOutline = false;
    public int usernameOutlineColor = 0x1A0A2E;
    public float communitySize = 1.65f;
    public int communityAlign = 1;
    public float textSpacing = 0f;
    public float textOpacity = 1f;

    // profile picture
    public boolean showProfile = true;
    public float profileSize = 32f;
    public boolean profileBorder = true;
    public int profileBorderColor = 0xFFFFFF;
    public int profileShape = 0;          // 0 circle, 1 rounded square, 2 square

    public AlertLook copy() {
        AlertLook c = Cfg.GSON.fromJson(Cfg.GSON.toJson(this), AlertLook.class);
        return c == null ? new AlertLook() : c;
    }

    /** Fixes up values from an older or hand-edited file. */
    public void sanitize() {
        if (styles == null || styles.length != 4) styles = new AlertLook().styles;
        for (int i = 0; i < 4; i++) if (styles[i] == null) styles[i] = AlertStyle.defaults(i);
        if (customFont == null) customFont = "";
        width = Math.max(220, Math.min(460, width));
        height = Math.max(60, Math.min(120, height));
    }
}

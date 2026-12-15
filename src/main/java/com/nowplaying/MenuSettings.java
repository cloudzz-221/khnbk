package com.nowplaying;

/** Look of the J menu itself. Saved to config/cloudzz_menu.json. */
public class MenuSettings {
    static final String FILE = "cloudzz_menu.json";

    public int accent = 0xA855F7;
    public float opacity = 0.95f;
    public float animSpeed = 1.0f;     // 0 = no animations
    public float menuScale = 1.0f;
    public int lastPage = 0;

    public void load() {
        Cfg.load(this, FILE);
        opacity = Math.max(0.6f, Math.min(1f, opacity));
        animSpeed = Math.max(0f, Math.min(2f, animSpeed));
        menuScale = Math.max(0.7f, Math.min(1.2f, menuScale));
    }

    public void save() { Cfg.save(this, FILE); }

    public void resetDefaults() {
        int page = lastPage;
        Cfg.copy(new MenuSettings(), this);
        lastPage = page;
    }
}

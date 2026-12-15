package com.nowplaying;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.List;

/** All custom on-screen texts. Saved to config/cloudzz_texts.json. */
public class TextDisplays {
    static final String FILE = "cloudzz_texts.json";

    public boolean enabled = true;
    public List<TextDisplay> list = new ArrayList<>();

    public void load() {
        Cfg.load(this, FILE);
        if (list == null) list = new ArrayList<>();
        list.removeIf(d -> d == null);
        list.forEach(TextDisplay::sanitize);
    }

    public void save() { Cfg.save(this, FILE); }

    public TextDisplay add() {
        TextDisplay d = new TextDisplay();
        d.applyStyle(0);
        d.name = uniqueName("Text " + (list.size() + 1));
        d.y = 20 + (list.size() % 6) * 24;
        list.add(d);
        return d;
    }

    public TextDisplay duplicate(TextDisplay d) {
        TextDisplay c = d.copy();
        c.name = uniqueName(d.name + " copy");
        c.x += 10;
        c.y += 10;
        list.add(list.indexOf(d) + 1, c);
        return c;
    }

    public String uniqueName(String base) {
        String n = base;
        for (int i = 2; exists(n); i++) n = base + " " + i;
        return n;
    }

    private boolean exists(String n) {
        for (TextDisplay d : list) if (d.name.equalsIgnoreCase(n)) return true;
        return false;
    }

    private static StreamSettings s() { return NowPlayingClient.STREAM; }

    public boolean visibleNow() { return enabled && !s().hideAll; }

    public void renderHud(DrawContext ctx, MinecraftClient mc) {
        if (!visibleNow() || mc.textRenderer == null) return;
        long now = System.currentTimeMillis();
        for (TextDisplay d : list) {
            if (!d.visible) { d.shownAt = 0; continue; }
            d.draw(ctx, mc.textRenderer, now, 1f);
        }
    }
}

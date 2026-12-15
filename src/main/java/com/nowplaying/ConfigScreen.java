package com.nowplaying;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The Cloudzz-Spotify menu (J). A left rail with six sections, tab chips along the top, and a scrolling page.
 * Immediate-mode UI: controls draw and handle their own clicks every frame; mouse and keys are polled from GLFW.
 * Every system keeps its own settings class; this screen only edits them. Everything fades and slides.
 */
public class ConfigScreen extends Screen {
    public enum Page { SPOTIFY, LYRICS, ALERTS, TEXTS, APPEARANCE, GENERAL }

    private static final String[] PAGE_NAMES = {"Music Player", "3D Lyrics", "Follow Alerts", "Custom Text", "Appearance", "General"};
    private static final String[] PAGE_SUBS = {"Spotify player & controls", "Synced lyrics in your world", "TikTok LIVE follower alerts",
            "Your own on-screen text", "Menu look & Stream Mode", "Connections, backup & reset"};
    private static final String[][] TABS = {
            {"Player", "Appearance", "Layout", "Account"},
            {"Presets", "General", "Placement", "Text", "Effects", "Karaoke", "Timing", "Advanced"},
            {"Designs", "Placement", "Look", "Text", "Profile", "Particles", "Animation", "Queue & Sound", "Presets"},
            {"Texts", "Content", "Style", "Position"},
            {"Menu", "Stream Mode", "Stream Values"},
            {"Connections", "Keys & Info", "Backup", "Reset"},
    };
    private static final String[] BACKUP_FILES = {"nowplaying_ui.json", FollowSettings.FILE, LyricsSettings.FILE,
            StreamSettings.FILE, TextDisplays.FILE, MenuSettings.FILE};
    private static final String BACKUP_NAME = "cloudzz-spotify-backup.json";
    private static final int[] SWATCH = {0x1DB954, 0xA855F7, 0x3B82F6, 0xEF4444, 0xEC4899, 0xF59E0B, 0x14B8A6};

    private static final int PW = 500, PH = 300, RAIL = 132;
    private static final int TXT = 0xFFFFFFFF, SUB = 0xFFB9B3C6, DIM = 0xFF7E7690, OK = 0xFF86EFAC, WARN = 0xFFFCD34D, BAD = 0xFFFCA5A5;
    private static final int INK = 0xFF120C1C;
    private static final String SAMPLE_NAME = "cloudzz_fan";

    // systems
    private final Settings st = NowPlayingClient.SETTINGS;
    private final FollowSettings fs = NowPlayingClient.FOLLOW_SETTINGS;
    private final LyricsSettings ls = NowPlayingClient.LYRICS_SETTINGS;
    private final StreamSettings ss = NowPlayingClient.STREAM;
    private final SpotifyService sp = NowPlayingClient.SPOTIFY;
    private final LyricsService lyrics = NowPlayingClient.LYRICS;
    private final FollowAlert alert = NowPlayingClient.FOLLOW_ALERT;
    private final TikFinityClient tik = NowPlayingClient.TIKFINITY;
    private final TextDisplays texts = NowPlayingClient.TEXTS;
    private final MenuSettings menu = NowPlayingClient.MENU;

    private enum Mode { MENU, PLACE_ALERT, PLACE_TEXT }

    private Page page;
    private int tab = 0;
    private Mode mode = Mode.MENU;
    private final Map<Integer, Float> scrolls = new HashMap<>();
    private final Map<Integer, Integer> lastTab = new HashMap<>();

    // per-frame state
    private DrawContext ctx;
    private TextRenderer tr;
    private float A = 1f;                        // alpha multiplier for everything drawn right now
    private int acc, accHi;
    private float dt;

    // animation
    private float anim = 0f, pageAnim = 1f, railY = -1, chipX = -1, chipW = 0, chipY = 0;
    private boolean closing = false;
    private long lastNanos = 0;
    private final Map<Integer, Float> lerps = new HashMap<>();

    // input
    private boolean prevDown = true, prevKey = true, init = false;
    private boolean down, pressed, pressedPanel;
    private float lmx, lmy, panelX, panelY, ps = 1f;
    private int activeSlider = 0;
    private float clipBottom = Float.MAX_VALUE;

    // layout
    private int CX, CY, CW, CH, RX, RW;
    private int cursor;
    private boolean clipOn = false;
    private float contentH = 0;
    private String scope = "";

    // dropdown
    private int ddId = 0, ddResultId = 0, ddResult = -1, ddSel = 0;
    private float ddAnim = 0;
    private String[] ddOptions;
    private float ddX, ddY, ddW;

    // colour picker
    private int colorEdit = 0;
    private final float[] hsb = new float[3];

    // collapsible groups
    private final Map<String, Boolean> groupOpen = new HashMap<>();
    private final Map<String, Float> groupH = new HashMap<>();
    private final Deque<Object[]> groups = new ArrayDeque<>();

    // text fields
    private final Map<String, TextFieldWidget> fields = new HashMap<>();
    private final Map<String, float[]> fieldBoxes = new HashMap<>();

    // placement drag
    private int drag = 0;
    private float dx, dy;
    private TextDisplay dragText;

    // selections
    private int alertEdit = -1, lyricSel = -1, alertSel = -1, textSel = 0;

    private String msg = null;
    private long msgAt = 0;
    private final Map<String, Long> armed = new HashMap<>();
    private String cacheInfo = "";
    private long cacheInfoAt = 0;

    public ConfigScreen(Page page) {
        super(Text.literal("Cloudzz-Spotify"));
        this.page = page;
    }

    /** Opens the menu on the page it was last on. */
    public static ConfigScreen open() {
        Page[] p = Page.values();
        return new ConfigScreen(p[Math.max(0, Math.min(p.length - 1, NowPlayingClient.MENU.lastPage))]);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // keep the game visible behind the menu so changes can be seen live
    }

    @Override
    protected void init() {
        fields.clear();   // children were cleared; fields are re-created when next needed
    }

    public void removed() {
        saveAll();
        ls.previewInWorld = false;
        alert.worldPreview = false;
    }

    private void saveAll() {
        st.save();
        fs.save();
        ls.save();
        ss.save();
        texts.save();
        menu.lastPage = page.ordinal();
        menu.save();
    }

    private void go(Page p) {
        if (p == page) return;
        lastTab.put(page.ordinal(), tab);
        page = p;
        tab = lastTab.getOrDefault(p.ordinal(), 0);
        changed();
    }

    private void goTab(int t) {
        if (t == tab) return;
        tab = t;
        changed();
    }

    private void changed() {
        pageAnim = 0f;
        ddId = 0;
        colorEdit = 0;
        activeSlider = 0;
    }

    private void flash(String m) {
        msg = m;
        msgAt = System.currentTimeMillis();
    }

    // =====================================================================================
    // Frame
    // =====================================================================================
    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ctx = context;
        tr = mc.textRenderer;
        long win = mc.getWindow().getHandle();
        int code = NowPlayingClient.keyCode(NowPlayingClient.settingsKey);
        down = GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        boolean typing = anyFieldFocused();
        boolean key = !typing && code >= 0 && GLFW.glfwGetKey(win, code) == GLFW.GLFW_PRESS;
        if (!init) { init = true; prevDown = down; prevKey = key; }
        pressed = down && !prevDown;
        boolean released = !down && prevDown, keyEdge = key && !prevKey;
        prevDown = down;
        prevKey = key;
        if (released) { activeSlider = 0; drag = 0; dragText = null; }
        if (keyEdge) {
            if (mode != Mode.MENU) endPlacing();
            else closing = true;
        }

        long now = System.nanoTime();
        dt = lastNanos == 0 ? 0.016f : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        float speed = menu.animSpeed <= 0.01f ? 1000f : menu.animSpeed;
        float target = closing ? 0f : 1f;
        anim += (target - anim) * Math.min(1f, dt * 12f * speed);
        if (Math.abs(target - anim) < 0.01f) anim = target;
        pageAnim = Math.min(1f, pageAnim + dt * 6f * speed);
        ddAnim = ddId != 0 ? Math.min(1f, ddAnim + dt * 10f * speed) : 0f;
        if (closing && anim == 0f) { close(); return; }

        acc = 0xFF000000 | menu.accent;
        accHi = 0xFF000000 | AlertDesigns.mix(menu.accent, 0xFFFFFF, 0.35f);

        if (mode != Mode.MENU) {
            hideAllFields();
            A = 1f;
            if (mode == Mode.PLACE_ALERT) renderPlacingAlert(mc, mouseX, mouseY);
            else renderPlacingText(mc, mouseX, mouseY);
            return;
        }

        ps = Math.min(menu.menuScale, Math.min((this.height - 8f) / PH, (this.width - 8f) / PW));
        panelX = (this.width - PW * ps) / 2f;
        panelY = (this.height - PH * ps) / 2f;
        lmx = (mouseX - panelX) / ps;
        lmy = (mouseY - panelY) / ps;
        boolean inPanel = Gfx.in(lmx, lmy, 0, 0, PW, PH);

        // an open dropdown takes the click first
        boolean consumed = false;
        if (pressed && ddId != 0) {
            for (int i = 0; i < ddOptions.length; i++) {
                if (Gfx.in(lmx, lmy, ddX, ddY + 1 + i * 14, ddW, 14)) { ddResultId = ddId; ddResult = i; }
            }
            ddId = 0;
            consumed = true;
        }
        if (pressed && !overField(mouseX, mouseY)) unfocusFields();
        pressedPanel = pressed && inPanel && !closing && !consumed;
        fieldBoxes.clear();

        float e = ease(anim);
        float fade = e;
        // dim the world a little behind the menu
        ctx.fill(0, 0, this.width, this.height, AlertDesigns.fa(0x05030A, 0.2f * fade));

        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        float pop = 0.96f + 0.04f * e;
        m.translate(panelX + PW * ps / 2f, panelY + PH * ps / 2f + (1f - e) * 8f);
        m.scale(ps * pop, ps * pop);
        m.translate(-PW / 2f, -PH / 2f);

        A = fade;
        rect(0, 0, PW, PH, 14, AlertDesigns.fa(0x110B1C, menu.opacity));
        out(0, 0, PW, PH, 14, AlertDesigns.fa(menu.accent, 0.55f));
        fill(16, 1, PW - 16, 2, 0x22FFFFFF);

        rail();
        content();

        if (ddId != 0) { A = fade * ease(ddAnim); drawDropdown(); }
        A = fade;
        drawFlash();
        m.popMatrix();

        renderFields(mouseX, mouseY, delta, e > 0.98f && pageAnim >= 1f && ddId == 0);
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (mode != Mode.MENU) return false;
        float x = (float) ((mouseX - panelX) / ps), y = (float) ((mouseY - panelY) / ps);
        if (!Gfx.in(x, y, CX, CY, CW, CH)) return false;
        int k = scrollKey();
        float max = Math.max(0, contentH - (CH - 12));
        scrolls.put(k, Gfx.clamp(scrolls.getOrDefault(k, 0f) - (float) verticalAmount * 24f, 0, max));
        ddId = 0;
        return true;
    }

    private int scrollKey() {
        return page.ordinal() * 16 + tab;
    }

    // =====================================================================================
    // Rail (left) and page chrome
    // =====================================================================================
    private void rail() {
        rect(8, 8, RAIL - 8, PH - 16, 10, 0x18FFFFFF);
        // brand
        Gfx.bitmap(ctx, NOTE, 16, 16, 1, Map.of('O', f(accHi)));
        txt(Text.literal("Cloudzz-Spotify").formatted(Formatting.BOLD), 31, 17, 0.85f, TXT);
        txt("stream toolkit", 31, 27, 0.65f, DIM);
        fill(16, 40, RAIL - 8, 41, AlertDesigns.fa(menu.accent, 0.35f));

        int y0 = 48, rowH = 30;
        float target = y0 + page.ordinal() * rowH;
        railY = railY < 0 ? target : lerpTo(railY, target, 16f);
        rect(14, Math.round(railY), RAIL - 20, 26, 8, AlertDesigns.fa(menu.accent, 0.32f));
        fill(14, railY + 6, 16, railY + 20, accHi);
        Page[] pages = Page.values();
        for (int i = 0; i < pages.length; i++) {
            int y = y0 + i * rowH;
            boolean sel = page == pages[i];
            float hv = lerp(9000 + i, !sel && hover(14, y, RAIL - 20, 26) ? 1f : 0f);
            if (hv > 0.01f) rect(14, y, RAIL - 20, 26, 8, AlertDesigns.fa(0xFFFFFF, 0.08f * hv));
            pageIcon(i, 22, y + 7, sel ? accHi : SUB);
            txt(PAGE_NAMES[i], 40 + hv * 2, y + 5, 0.8f, sel ? TXT : SUB);
            txt(Gfx.fit(tr, PAGE_SUBS[i], 72, 0.6f, false), 40 + hv * 2, y + 15, 0.6f, DIM);
            int dot = statusDot(i);
            if (dot != 0) rect(RAIL - 16, y + 10, 5, 5, 2, dot);
            if (click(14, y, RAIL - 20, 26)) go(pages[i]);
        }

        // quick switches at the bottom of the rail
        int qy = PH - 62;
        fill(16, qy - 6, RAIL - 8, qy - 5, 0x22FFFFFF);
        txt("Stream Mode", 16, qy + 4, 0.75f, TXT);
        if (pillAt(RAIL - 46, qy + 1, ss.enabled, 7001)) { ss.enabled = !ss.enabled; ss.save(); flash(ss.enabled ? "Stream Mode on" : "Stream Mode off"); }
        txt("Hide overlays", 16, qy + 22, 0.75f, TXT);
        if (pillAt(RAIL - 46, qy + 19, ss.hideAll, 7002)) { ss.hideAll = !ss.hideAll; ss.save(); }
    }

    private int statusDot(int i) {
        return switch (i) {
            case 0 -> sp.isConnected() ? (sp.title != null ? OK : 0xFF9CA3AF) : WARN;
            case 1 -> lyrics.status == LyricsService.Status.SYNCED ? OK : 0;
            case 2 -> tik.connected ? OK : WARN;
            default -> 0;
        };
    }

    private void pageIcon(int i, int x, int y, int col) {
        int c = f(col);
        switch (i) {
            case 0 -> { // play button in a circle
                rect(x - 1, y - 1, 13, 13, 6, AlertDesigns.fa(col & 0xFFFFFF, 0.25f));
                Gfx.triRight(ctx, x + 4, y + 5, 5, 3, c);
            }
            case 1 -> Gfx.bitmap(ctx, NOTE, x, y - 1, 1, Map.of('O', c));
            case 2 -> Gfx.bitmap(ctx, CROWN_ICON, x - 1, y, 1, Map.of('O', c));
            case 3 -> { // T
                fill(x, y, x + 11, y + 2, c);
                fill(x + 4, y, x + 7, y + 11, c);
            }
            case 4 -> { // brush/palette dots
                rect(x, y, 11, 11, 5, AlertDesigns.fa(col & 0xFFFFFF, 0.25f));
                fill(x + 2, y + 3, x + 4, y + 5, c);
                fill(x + 6, y + 2, x + 8, y + 4, c);
                fill(x + 7, y + 6, x + 9, y + 8, c);
            }
            default -> { // gear-ish sliders
                fill(x, y + 1, x + 11, y + 2, c);
                fill(x, y + 5, x + 11, y + 6, c);
                fill(x, y + 9, x + 11, y + 10, c);
                fill(x + 2, y, x + 4, y + 3, c);
                fill(x + 7, y + 4, x + 9, y + 7, c);
                fill(x + 4, y + 8, x + 6, y + 11, c);
            }
        }
    }

    private void content() {
        int left = RAIL + 10;
        txt(Text.literal(PAGE_NAMES[page.ordinal()]).formatted(Formatting.BOLD), left, 12, 1.15f, TXT);
        closeButton();

        // tab chips (wrap onto a second row when needed)
        String[] tabs = TABS[page.ordinal()];
        float x = left, y = 28, maxX = PW - 14;
        float selX = 0, selY = 0, selW = 0;
        float[][] pos = new float[tabs.length][];
        for (int i = 0; i < tabs.length; i++) {
            float w = Gfx.width(tr, tabs[i], 0.75f) + 14;
            if (x + w > maxX && x > left) { x = left; y += 19; }
            pos[i] = new float[]{x, y, w};
            if (i == tab) { selX = x; selY = y; selW = w; }
            x += w + 4;
        }
        if (chipX < 0 || chipY != selY && Math.abs(chipY - selY) > 30) { chipX = selX; chipW = selW; }
        chipX = lerpTo(chipX, selX, 18f);
        chipW = lerpTo(chipW, selW, 18f);
        chipY = lerpTo(chipY, selY, 18f);
        rect(chipX, chipY, chipW, 15, 7, acc);
        for (int i = 0; i < tabs.length; i++) {
            float[] p = pos[i];
            boolean sel = i == tab;
            float hv = lerp(9100 + i + page.ordinal() * 20, !sel && hover(p[0], p[1], p[2], 15) ? 1f : 0f);
            if (!sel) rect(p[0], p[1], p[2], 15, 7, AlertDesigns.fa(0xFFFFFF, 0.07f + 0.1f * hv));
            txt(tabs[i], p[0] + 7, p[1] + 4, 0.75f, sel ? INK : (hv > 0.5f ? TXT : SUB));
            if (click(p[0], p[1], p[2], 15)) goTab(i);
        }

        CX = RAIL + 8;
        CY = Math.round(y + 21);
        CW = PW - CX - 10;
        CH = PH - CY - 10;
        RX = CX + 10;
        RW = CW - 22;

        rect(CX, CY, CW, CH, 10, 0x10FFFFFF);
        // scissor boxes follow the current matrix, so give it panel coordinates
        ctx.enableScissor(CX, CY, CX + CW, CY + CH);
        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        float pe = ease(pageAnim);
        m.translate((1f - pe) * 16f, 0);
        float fadeAll = A;
        A = fadeAll * pe;
        float scroll = scrolls.getOrDefault(scrollKey(), 0f);
        cursor = CY + 8 - Math.round(scroll);
        clipOn = true;
        clipBottom = Float.MAX_VALUE;
        groups.clear();
        scope = "";
        switch (page) {
            case SPOTIFY -> spotifyPage();
            case LYRICS -> lyricsPage();
            case ALERTS -> alertsPage();
            case TEXTS -> textsPage();
            case APPEARANCE -> appearancePage();
            default -> generalPage();
        }
        while (!groups.isEmpty()) groupEnd();   // safety: never leave a scissor pushed
        clipOn = false;
        contentH = cursor + Math.round(scroll) - (CY + 8);
        m.popMatrix();
        ctx.disableScissor();
        A = fadeAll;

        float max = Math.max(0, contentH - (CH - 12));
        if (scroll > max) scrolls.put(scrollKey(), max);
        if (max > 0) {
            float track = CH - 12;
            float thumb = Math.max(16, track * (CH - 12) / contentH);
            float ty = CY + 6 + (track - thumb) * (scroll / max);
            rect(CX + CW - 6, ty, 3, thumb, 1, 0x88FFFFFF);
        }
    }

    private void closeButton() {
        float hv = lerp(8999, hover(PW - 28, 9, 18, 18) ? 1f : 0f);
        rect(PW - 28, 9, 18, 18, 6, AlertDesigns.fa(0xFFFFFF, 0.13f + 0.15f * hv));
        txtC("x", PW - 19, 13, 1.1f, hv > 0.5f ? accHi : SUB);
        if (click(PW - 28, 9, 18, 18)) closing = true;
    }

    // =====================================================================================
    // 1. Music Player
    // =====================================================================================
    private void spotifyPage() {
        MinecraftClient mc = MinecraftClient.getInstance();
        switch (tab) {
            case 0 -> {
                title("Player");
                st.hudVisible = toggle("Show the player", st.hudVisible);
                st.style = dropdown("Player style", new String[]{"Glass", "Minimal", "Neon"}, st.style);
                st.showArt = toggle("Show album art", st.showArt);
                info(sp.title != null ? "Now playing: " + sp.title + " — " + sp.artist : "Nothing is playing on Spotify right now.", SUB);
                if (ss.enabled) info("Stream Mode is on: visibility, transparency and size come from Appearance > Stream Values.", WARN);
                if (wideButton("Use the player with the mouse (H)", true)) {
                    mc.setScreen(new NowPlayingScreen(NowPlayingClient.UI, st, sp));
                    return;
                }
                info("Mouse mode lets you click play/pause/skip, open the queue and search, and drag or resize the player.", DIM);
                playerPreview(mc);
            }
            case 1 -> {
                title("Appearance");
                label("Looks");
                int cw = (RW - 8) / 3;
                for (int i = 0; i < Settings.LOOKS.length; i++) {
                    float x = RX + (i % 3) * (cw + 4), y = cursor + (i / 3) * 22;
                    int[] l = Settings.LOOKS[i];
                    boolean sel = st.accent == l[0] && st.bgColor == l[1];
                    float hv = lerp(id("look", "" + i), hover(x, y, cw, 18) ? 1f : 0f);
                    rect(x, y, cw, 18, 9, sel ? AlertDesigns.fa(menu.accent, 0.35f) : AlertDesigns.fa(0xFFFFFF, 0.08f + 0.1f * hv));
                    rect(x + 5, y + 5, 8, 8, 4, 0xFF000000 | l[1]);
                    rect(x + 9, y + 5, 8, 8, 4, 0xFF000000 | l[0]);
                    txt(Gfx.fit(tr, Settings.LOOK_NAMES[i], cw - 26, 0.72f, false), x + 21, y + 6, 0.72f, TXT);
                    if (click(x, y, cw, 18)) { st.applyLook(i); colorEdit = 0; flash("Applied " + Settings.LOOK_NAMES[i]); }
                }
                cursor += 48;
                label("Accent colour");
                for (int i = 0; i < SWATCH.length; i++) {
                    int x = RX + i * 24;
                    rect(x, cursor, 18, 18, 9, 0xFF000000 | SWATCH[i]);
                    if (SWATCH[i] == st.accent) out(x - 2, cursor - 2, 22, 22, 11, TXT);
                    if (click(x, cursor, 18, 18)) { st.accent = SWATCH[i]; colorEdit = 0; }
                }
                cursor += 26;
                st.accent = colorRow("Custom accent", st.accent, 0x1DB954);
                st.bgColor = colorRow("Background colour", st.bgColor, 0x0E0E10);
                st.textColor = colorRow("Song title colour", st.textColor, 0xFFFFFF);
                float tp = slider("Transparency", 1f - st.alpha, 1f - Settings.MAX_ALPHA, 1f - Settings.MIN_ALPHA, pct(1f - st.alpha), 0.45f);
                st.alpha = 1f - tp;
                st.scale = slider("Player size", st.scale, Settings.MIN_SCALE, Settings.MAX_SCALE, pct(st.scale), 1f);
                st.artSize = islider("Album art size", st.artSize, 40, 72, "px", 72);
                st.textScale = slider("Text size", st.textScale, 0.7f, 1.3f, pct(st.textScale), 1f);
                if (ss.enabled) info("Stream Mode is on, so transparency and size come from Appearance > Stream Values.", WARN);
                playerPreview(mc);
            }
            case 2 -> {
                title("Layout");
                st.editMode = toggle("Edit mode (drag + resize handles)", st.editMode);
                st.locked = toggle("Lock position", st.locked);
                if (wideButton("Move & resize the player (mouse mode)", true)) {
                    mc.setScreen(new NowPlayingScreen(NowPlayingClient.UI, st, sp));
                    return;
                }
                label("Quick position");
                String[] spots = {"Left middle", "Top left", "Top right", "Bottom left", "Bottom right", "Bottom middle"};
                int pick = buttonGrid(spots, 3);
                if (pick >= 0) { placePlayer(mc, pick); flash("Moved the player: " + spots[pick]); }
                if (wideButton("Reset position", false)) { st.customPos = false; flash("Position reset"); }
                if (wideButton("Reset size", false)) { st.setScaleNow(1.0f); flash("Size reset"); }
                info("In game, press H for mouse mode: click the buttons, open the queue and search, drag and resize.", DIM);
            }
            default -> {
                title("Account");
                info("Status: " + sp.status, sp.isConnected() ? OK : WARN);
                if (wideButton(sp.isConnected() ? "Reconnect Spotify (opens your browser)" : "Connect Spotify (opens your browser)", true)) {
                    sp.login();
                    flash("Check your browser to finish connecting");
                }
                info("Your Client ID lives in config/nowplaying.json. Playback controls, the queue and search need Spotify Premium and an active device. Press K in game to connect too.", DIM);
            }
        }
    }

    private void playerPreview(MinecraftClient mc) {
        label("Preview");
        float sc = Math.min(1f, (RW - 20) / (float) PlayerUi.W);
        float h = PlayerUi.H * sc;
        if (A > 0.6f) NowPlayingClient.UI.renderAt(ctx, mc, RX + (RW - PlayerUi.W * sc) / 2f, cursor + 4, sc);
        cursor += Math.round(h) + 12;
    }

    private void placePlayer(MinecraftClient mc, int spot) {
        PlayerUi ui = NowPlayingClient.UI;
        ui.layout(mc);
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        float w = PlayerUi.W * ui.s, h = PlayerUi.H * ui.s;
        if (spot == 0) { st.customPos = false; return; }
        float x = (spot == 1 || spot == 3) ? 8 : (spot == 5 ? (sw - w) / 2f : sw - w - 8);
        float y = (spot == 1 || spot == 2) ? 8 : sh - h - 8;
        st.customPos = true;
        st.posX = Math.round(x);
        st.posY = Math.round(y);
    }

    // =====================================================================================
    // 2. 3D Lyrics
    // =====================================================================================
    private void lyricsPage() {
        MinecraftClient mc = MinecraftClient.getInstance();
        LyricsStyle s = ls.style;
        switch (tab) {
            case 0 -> lyricPresets(mc);
            case 1 -> {
                title("General");
                ls.enabled = toggle("Enable lyrics", ls.enabled);
                s.mode = dropdown("Display mode", LyricsStyle.MODES, s.mode);
                ls.showCurrent = toggle("Show current line", ls.showCurrent);
                ls.showNext = toggle("Show upcoming line", ls.showNext);
                ls.showPrev = toggle("Show previous line", ls.showPrev);
                ls.autoFetch = toggle("Find lyrics automatically", ls.autoFetch);
                info("Lyrics: " + lyrics.message, lyrics.status == LyricsService.Status.SYNCED ? OK : SUB);
                if (wideButton("Find lyrics now", false)) { lyrics.fetchNow(); flash("Looking for lyrics..."); }
                ls.previewInWorld = toggle("Preview in the world while this menu is open", ls.previewInWorld);
                lyricPreview(s);
            }
            case 2 -> {
                title("Placement");
                ls.placeMode = dropdown("Where lyrics appear", LyricsSettings.PLACE_MODES, ls.placeMode);
                if (ls.placeMode == 0) {
                    if (ss.enabled) info("Stream Mode is on: distance, height and angles come from Appearance > Stream Values.", WARN);
                    ls.distance = slider("Distance", ls.distance, 2f, 20f, f1(ls.distance) + " blocks", 6f);
                    ls.height = slider("Height", ls.height, -4f, 8f, f1(ls.height), 1.5f);
                    ls.hpos = slider("Left / right", ls.hpos, -60f, 60f, Math.round(ls.hpos) + "°", 0f);
                    ls.vpos = slider("Up / down", ls.vpos, -30f, 45f, Math.round(ls.vpos) + "°", 0f);
                    ls.spread = slider("Widest a line may get", ls.spread, 10f, 170f, Math.round(ls.spread) + "°", 70f);
                    ls.keepOnScreen = toggle("Bring lines back into view", ls.keepOnScreen);
                    info("Each line appears where you are looking when it starts and stays put until the next one.", DIM);
                } else {
                    worldSpot(ls.worldSet, ls.worldX, ls.worldY, ls.worldZ, ls.worldDim, "lyrics");
                    int b = buttonGrid(new String[]{"Place in front of me", "Place where I'm looking"}, 2);
                    if (b == 0) { NowPlayingClient.LYRICS_RENDERER.placeInFront(mc); flash("Lyrics placed in front of you"); }
                    if (b == 1) flash(NowPlayingClient.LYRICS_RENDERER.placeAtCrosshair(mc) ? "Lyrics placed above that block" : "Look at a block first");
                    if (ls.worldSet) {
                        double[] d = nudges();
                        if (d != null) { ls.worldX += d[0]; ls.worldY += d[1]; ls.worldZ += d[2]; }
                        ls.worldYaw = slider("Rotation", ls.worldYaw, -180f, 180f, Math.round(ls.worldYaw) + "°", ls.worldYaw);
                        ls.worldDistance = slider("Visible from", ls.worldDistance, 8f, 160f, Math.round(ls.worldDistance) + " blocks", 64f);
                    }
                    info("Every line appears at this one spot. It's saved per world dimension, so lyrics only show in the dimension where you placed them.", DIM);
                }
                ls.facePlayer = toggle("Turn to face me", ls.facePlayer);
                ls.displayScale = slider("Overall scale", ls.displayScale, 0.3f, 3f, pct(ls.displayScale), 1f);
                ls.previewInWorld = toggle("Preview in the world while this menu is open", ls.previewInWorld);
            }
            case 3 -> {
                title("Text");
                s.font = dropdown("Font", LyricsStyle.FONTS, s.font);
                if (s.font == 2) s.customFont = fontField("lyfont", s.customFont);
                s.size = slider("Text size", s.size, 1f, 10f, f1(s.size), 4f);
                s.lineWidth = islider("Line width (characters)", s.lineWidth, 10, 80, "", 40);
                s.textColor = colorRow("Text colour", s.textColor, 0xD8B4FE);
                s.accentColor = colorRow("Accent colour", s.accentColor, 0xA855F7);
                s.upcomingColor = colorRow("Upcoming line colour", s.upcomingColor, 0x8B6FB3);
                s.opacity = slider("Text opacity", s.opacity, 0.1f, 1f, pct(s.opacity), 1f);
                s.bold = toggle("Bold", s.bold);
                s.uppercase = toggle("Uppercase", s.uppercase);
                s.outline = toggle("Outline", s.outline);
                if (s.outline) s.outlineColor = colorRow("Outline colour", s.outlineColor, 0x2E1065);
                s.shadow = toggle("Drop shadow" + (s.outline ? " (off while outlined)" : ""), s.shadow);
                s.align = dropdown("Alignment", LyricsStyle.ALIGNS, s.align);
                s.letterSpacing = slider("Letter spacing", s.letterSpacing, 0f, 4f, f1(s.letterSpacing), 0f);
                s.lineSpacing = slider("Line spacing", s.lineSpacing, 0f, 8f, f1(s.lineSpacing), 2f);
                lyricPreview(s);
            }
            case 4 -> {
                title("Effects");
                s.glow = slider("Glow", s.glow, 0f, 1f, pct(s.glow), 0f);
                if (s.glow > 0.01f) s.glowColor = colorRow("Glow colour", s.glowColor, 0xA855F7);
                s.bgStyle = dropdown("Background", LyricsStyle.BACKGROUNDS, s.bgStyle);
                if (s.bgStyle != 0) {
                    s.bgColor = colorRow("Background colour", s.bgColor, 0x12081F);
                    s.bgOpacity = slider("Background opacity", s.bgOpacity, 0f, 1f, pct(s.bgOpacity), 0.45f);
                }
                s.decor = dropdown("Decorations", LyricsStyle.DECOR, s.decor);
                s.anim = dropdown("Line animation", LyricsStyle.ANIMS, s.anim);
                if (s.anim == LyricsStyle.TYPEWRITER || s.anim == LyricsStyle.REVEAL) {
                    ls.syncTyping = toggle("Sync typing to the song", ls.syncTyping);
                    if (!ls.syncTyping) s.typeSpeed = slider("Typing speed", s.typeSpeed, 0.5f, 6f, f1(s.typeSpeed), 2f);
                }
                s.animDuration = slider("Animation length", s.animDuration, 0.1f, 2f, f1(s.animDuration) + "s", 0.5f);
                s.intensity = slider("Animation strength", s.intensity, 0f, 2f, f1(s.intensity), 1f);
                ls.transition = slider("Old line fade-out", ls.transition, 0f, 2f, f1(ls.transition) + "s", 0.5f);
                lyricPreview(s);
            }
            case 5 -> {
                title("Karaoke");
                s.mode = toggle("Karaoke mode", s.mode == 1) ? 1 : 0;
                s.highlightColor = colorRow("Sung colour", s.highlightColor, 0xF0ABFC);
                s.highlightOpacity = slider("Sung colour strength", s.highlightOpacity, 0f, 1f, pct(s.highlightOpacity), 1f);
                s.upcomingOpacity = slider("Not-yet-sung opacity", s.upcomingOpacity, 0.05f, 1f, pct(s.upcomingOpacity), 0.45f);
                ls.wordSync = toggle("Follow each word when the song has word timing", ls.wordSync);
                info(syncNote(), DIM);
                lyricPreview(s);
            }
            case 6 -> {
                title("Timing");
                ls.offsetMs = Math.round(slider("Sync offset", ls.offsetMs, -3000, 3000, (ls.offsetMs > 0 ? "+" : "") + ls.offsetMs + "ms", 0) / 50f) * 50;
                ls.nextPreview = slider("Show upcoming line early", ls.nextPreview, 0f, 10f,
                        ls.nextPreview < 0.05f ? "always" : f1(ls.nextPreview) + "s", 0f);
                ls.countdown = toggle("Countdown during instrumental gaps", ls.countdown);
                info("A positive offset shows lyrics later, negative earlier. \"Show upcoming line early\" shows the next line only that many seconds before it starts (always = as soon as the current line starts). The countdown appears in gaps of 3 seconds or more.", DIM);
            }
            default -> {
                title("Advanced");
                info("Lyrics provider: " + LyricsService.PROVIDER, TXT);
                ls.searchFallback = toggle("Search LRCLIB when there's no exact match", ls.searchFallback);
                long now = System.currentTimeMillis();
                if (now - cacheInfoAt > 2000) { cacheInfo = lyrics.cacheInfo(); cacheInfoAt = now; }
                info("Lyrics cache: " + cacheInfo, SUB);
                if (wideButton("Clear lyrics cache", false)) { lyrics.clearCache(); cacheInfoAt = 0; flash("Lyrics cache cleared"); }
                if (wideButton("Download this song's lyrics again", false)) { lyrics.fetchNow(); flash("Looking for lyrics..."); }
                ls.seeThrough = toggle("Show lyrics through walls", ls.seeThrough);
                ls.debug = toggle("Debug information on screen", ls.debug);
                if (confirmButton("lyreset", "Reset all lyric settings")) { ls.resetDefaults(); flash("Lyric settings reset (your presets were kept)"); }
            }
        }
    }

    private String syncNote() {
        if (lyrics.status != LyricsService.Status.SYNCED) return "Timing details appear here while a song with synced lyrics is playing.";
        return lyrics.wordLevel
                ? "This song has word-level timing, so karaoke follows each word."
                : "This song only has line-level timing, so karaoke highlights whole lines. Word timing is never guessed.";
    }

    private void lyricPresets(MinecraftClient mc) {
        title("Lyric presets");
        info("Click a preset to use it, then fine-tune it in the other tabs. Built-in presets never change.", DIM);
        List<LyricsPresets.Named> built = LyricsPresets.builtIns();
        int cw = (RW - 6) / 2, ch = 46;
        long t = System.currentTimeMillis();
        for (int i = 0; i < built.size(); i++) {
            LyricsPresets.Named p = built.get(i);
            float x = RX + (i % 2) * (cw + 6), y = cursor + (i / 2) * (ch + 6);
            boolean sel = p.name.equals(ls.presetName);
            float hv = lerp(id("lp", p.name), hover(x, y, cw, ch) ? 1f : 0f);
            rect(x, y, cw, ch, 9, sel ? AlertDesigns.fa(menu.accent, 0.28f) : AlertDesigns.fa(0xFFFFFF, 0.06f + 0.07f * hv));
            if (sel) out(x, y, cw, ch, 9, acc);
            txt(p.name, x + 7, y + 5, 0.72f, sel ? TXT : SUB);
            drawLyricSample(p.style, x + cw / 2f, y + 29, 0.8f, t, cw - 20);
            if (click(x, y, cw, ch)) { ls.style = p.style.copy(); ls.presetName = p.name; flash("Using " + p.name); }
        }
        cursor += ((built.size() + 1) / 2) * (ch + 6) + 6;

        title("Your presets");
        if (ls.customPresets.isEmpty()) info("No saved presets yet. Style your lyrics, then save them here.", DIM);
        for (int i = 0; i < ls.customPresets.size(); i++) {
            LyricsPresets.Named p = ls.customPresets.get(i);
            if (listRow(p.name, i == lyricSel, p.name.equals(ls.presetName) ? "in use" : "")) lyricSel = i == lyricSel ? -1 : i;
        }
        if (wideButton("Save current look as a new preset", true)) {
            String n = uniqueLyricName("My preset");
            ls.customPresets.add(new LyricsPresets.Named(n, ls.style.copy()));
            ls.presetName = n;
            lyricSel = ls.customPresets.size() - 1;
            flash("Saved as " + n);
        }
        if (lyricSel >= 0 && lyricSel < ls.customPresets.size()) {
            LyricsPresets.Named p = ls.customPresets.get(lyricSel);
            scope = "lyricpreset" + lyricSel;
            String nn = field("lyname" + lyricSel, "Name", p.name, 32);
            if (!nn.isBlank() && !nn.equals(p.name) && !lyricNameTaken(nn, p)) {
                if (p.name.equals(ls.presetName)) ls.presetName = nn;
                p.name = nn;
            }
            int b = buttonGrid(new String[]{"Use", "Save changes", "Duplicate", "Export", "Delete"}, 5);
            if (b == 0) { ls.style = p.style.copy(); ls.presetName = p.name; flash("Using " + p.name); }
            if (b == 1) { p.style = ls.style.copy(); ls.presetName = p.name; flash("Saved the current look to " + p.name); }
            if (b == 2) {
                String n = uniqueLyricName(p.name + " copy");
                ls.customPresets.add(lyricSel + 1, new LyricsPresets.Named(n, p.style.copy()));
                lyricSel++;
                flash("Duplicated as " + n);
            }
            if (b == 3) { copy(exportPreset("cloudzz-lyrics-preset", p.name, Cfg.GSON.toJsonTree(p.style))); flash("Copied " + p.name + " to the clipboard"); }
            if (b == 4) {
                if (arm("lydel" + lyricSel)) { ls.customPresets.remove(lyricSel); lyricSel = -1; flash("Preset deleted"); }
                else flash("Click Delete again to confirm");
            }
            scope = "";
        }
        if (wideButton("Import a preset from the clipboard", false)) {
            JsonObject o = importPreset("cloudzz-lyrics-preset");
            LyricsStyle s = o == null ? null : Cfg.GSON.fromJson(o.get("data"), LyricsStyle.class);
            if (s == null) flash("The clipboard doesn't hold a Cloudzz lyrics preset");
            else {
                s.sanitize();
                String n = uniqueLyricName(o.has("name") ? o.get("name").getAsString() : "Imported");
                ls.customPresets.add(new LyricsPresets.Named(n, s));
                lyricSel = ls.customPresets.size() - 1;
                flash("Imported " + n);
            }
        }
        if (wideButton("Restore the original Cloudzz Purple look", false)) {
            ls.style = built.get(0).style.copy();
            ls.presetName = built.get(0).name;
            flash("Back to Cloudzz Purple");
        }
    }

    private boolean lyricNameTaken(String n, LyricsPresets.Named self) {
        for (LyricsPresets.Named b : LyricsPresets.builtIns()) if (b.name.equalsIgnoreCase(n)) return true;
        for (LyricsPresets.Named p : ls.customPresets) if (p != self && p.name.equalsIgnoreCase(n)) return true;
        return false;
    }

    private String uniqueLyricName(String base) {
        String n = base;
        for (int i = 2; lyricNameTaken(n, null); i++) n = base + " " + i;
        return n;
    }

    /** 2D preview of a lyric style (the world preview shows the real 3D placement). */
    private void lyricPreview(LyricsStyle s) {
        label("Preview");
        int h = 46;
        rect(RX, cursor, RW, h, 8, 0x44000000);
        drawLyricSample(s, RX + RW / 2f, cursor + h / 2f, 1.1f, System.currentTimeMillis(), RW - 30);
        cursor += h + 6;
    }

    private void drawLyricSample(LyricsStyle s, float cx, float cy, float sc, long t, float maxW) {
        String str = s.uppercase ? "YOUR LYRICS GLOW HERE" : "Your lyrics glow here";
        var style = AlertDesigns.fontStyle(s.font, s.customFont).withBold(s.bold);
        float w = 0;
        float[] cws = new float[str.length()];
        for (int i = 0; i < str.length(); i++) {
            cws[i] = tr.getWidth(Text.literal(String.valueOf(str.charAt(i))).setStyle(style));
            w += cws[i] + (i + 1 < str.length() ? s.letterSpacing : 0);
        }
        sc = Math.min(sc, maxW / Math.max(1, w));
        ScreenCanvas c = new ScreenCanvas(ctx, tr);
        c.push();
        c.translate(cx, cy);
        c.scale(sc);
        LyricsRenderer.decorate(c, s, -w / 2f, -4.5f, w / 2f, 4.5f, A, true);
        int split = s.mode == 1 ? (int) ((t / 120) % (str.length() + 8)) : str.length();
        float x = -w / 2f;
        for (int i = 0; i < str.length(); i++) {
            char ch = str.charAt(i);
            float aa = s.opacity * A;
            int col = s.textColor;
            if (s.mode == 1) {
                boolean sung = i < split;
                col = sung ? AlertDesigns.mix(s.upcomingColor, s.highlightColor, s.highlightOpacity) : s.upcomingColor;
                if (!sung) aa *= s.upcomingOpacity;
            }
            if (ch != ' ' && aa > 0.03f) {
                c.text(Text.literal(String.valueOf(ch)).setStyle(style), x, -4, 1f, AlertDesigns.fa(col, aa),
                        s.shadow && !s.outline, s.outline ? AlertDesigns.fa(s.outlineColor, aa) : 0);
            }
            x += cws[i] + s.letterSpacing;
        }
        c.pop();
    }

    // =====================================================================================
    // 3. Follow Alerts
    // =====================================================================================
    private void alertsPage() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (alertEdit < 0) alertEdit = fs.design;
        AlertLook L = fs.look;
        switch (tab) {
            case 0 -> {
                title("Designs");
                tikStatus();
                fs.randomDimension = toggle("Random Dimension (a new dimension for every follower)", fs.randomDimension);
                if (fs.randomDimension) {
                    fs.avoidRepeats = toggle("Avoid repeats (never the same one twice in a row)", fs.avoidRepeats);
                    info("Random Dimension picks Overworld, Nether or The End for each new follower and keeps it for that whole alert. Cloudzz Purple is never picked at random.", DIM);
                }
                long t = System.currentTimeMillis() % 6000;
                for (int i = 0; i < FollowSettings.DESIGNS; i++) {
                    boolean inRandom = fs.randomDimension && i > 0;
                    boolean sel = fs.randomDimension ? inRandom : fs.design == i;
                    float sc = Math.min(0.62f, (RW - 24) / L.width);
                    int ch = Math.round(L.height * sc) + 30;
                    int y = cursor;
                    float hv = lerp(id("design", "" + i), hover(RX, y, RW, ch) ? 1f : 0f);
                    rect(RX, y, RW, ch, 10, sel ? AlertDesigns.fa(menu.accent, 0.2f + 0.06f * hv) : AlertDesigns.fa(0xFFFFFF, 0.05f + 0.06f * hv));
                    if (sel) out(RX, y, RW, ch, 10, acc);
                    txt(Text.literal(FollowSettings.DESIGN_NAMES[i]).formatted(Formatting.BOLD), RX + 8, y + 6, 0.8f, sel ? TXT : SUB);
                    String tag = fs.randomDimension ? (inRandom ? "IN RANDOM POOL" : "NOT RANDOM") : (sel ? "SELECTED" : "");
                    if (!tag.isEmpty()) txt(tag, RX + RW - 8 - Gfx.width(tr, tag, 0.65f), y + 7, 0.65f, sel ? accHi : DIM);
                    ScreenCanvas c = new ScreenCanvas(ctx, tr);
                    c.push();
                    c.translate(RX + (RW - L.width * sc) / 2f, y + 20);
                    c.scale(sc);
                    AlertDesigns.draw(c, L, i, SAMPLE_NAME, null, A, t, 7, 1f, 1f);
                    c.pop();
                    if (click(RX, y, RW, ch)) {
                        if (fs.randomDimension && i == 0) { fs.randomDimension = false; fs.design = 0; flash("Random Dimension turned off: using Cloudzz Purple"); }
                        else if (!fs.randomDimension) fs.design = i;
                        alertEdit = i;
                    }
                    cursor += ch + 6;
                }
                testButton();
            }
            case 1 -> alertPlacement(mc);
            case 2 -> {
                title("Look");
                AlertStyle s = designScope();
                s.main = colorRow("Main colour", s.main, AlertStyle.defaults(alertEdit).main);
                s.accent = colorRow("Accent colour", s.accent, AlertStyle.defaults(alertEdit).accent);
                s.bg = colorRow("Background colour", s.bg, AlertStyle.defaults(alertEdit).bg);
                s.border = colorRow("Border colour", s.border, AlertStyle.defaults(alertEdit).border);
                s.glow = colorRow("Glow colour", s.glow, AlertStyle.defaults(alertEdit).glow);
                if (groupBegin("Background & border", true)) {
                    s.bgEnabled = toggle("Background", s.bgEnabled);
                    if (s.bgEnabled) s.bgOpacity = slider("Background opacity", s.bgOpacity, 0f, 1f, pct(s.bgOpacity), 0.88f);
                    s.borderThickness = islider("Border thickness", s.borderThickness, 0, 5, "px", 2);
                    s.borderOpacity = slider("Border opacity", s.borderOpacity, 0f, 1f, pct(s.borderOpacity), 1f);
                    s.corner = slider("Corner roundness", s.corner, 0f, 24f, Math.round(s.corner) + "px", AlertStyle.defaults(alertEdit).corner);
                    s.glowIntensity = slider("Glow", s.glowIntensity, 0f, 1.5f, pct(s.glowIntensity), 0.85f);
                    s.shadow = slider("Shadow", s.shadow, 0f, 1f, pct(s.shadow), 0.35f);
                    groupEnd();
                }
                if (groupBegin("Decorations", true)) {
                    s.crown = toggle("Crown", s.crown);
                    s.decor = toggle("Dimension decorations", s.decor);
                    if (s.decor) s.decorIntensity = slider("Decoration strength", s.decorIntensity, 0f, 1.5f, pct(s.decorIntensity), 1f);
                    groupEnd();
                }
                if (groupBegin("Size (all designs)", false)) {
                    L.width = slider("Width", L.width, 220f, 460f, Math.round(L.width) + "px", 360f);
                    L.height = slider("Height", L.height, 60f, 120f, Math.round(L.height) + "px", 80f);
                    fs.scale = slider("Overall scale", fs.scale, FollowSettings.MIN_SCALE, FollowSettings.MAX_SCALE, pct(fs.scale), 1f);
                    fs.opacity = slider("Overall opacity", fs.opacity, 0.1f, 1f, pct(fs.opacity), 1f);
                    if (ss.enabled) info("Stream Mode is on, so scale and opacity come from Appearance > Stream Values.", WARN);
                    groupEnd();
                }
                if (confirmButton("resetdesign" + alertEdit, "Reset " + FollowSettings.DESIGN_NAMES[alertEdit] + " to its original look")) {
                    L.styles[alertEdit] = AlertStyle.defaults(alertEdit);
                    colorEdit = 0;
                    flash(FollowSettings.DESIGN_NAMES[alertEdit] + " restored");
                }
                alertPreview(alertEdit);
            }
            case 3 -> {
                title("Text");
                AlertStyle s = designScope();
                L.font = dropdown("Font (all designs)", LyricsStyle.FONTS, L.font);
                if (L.font == 2) L.customFont = fontField("alfont", L.customFont);
                if (groupBegin("Username", true)) {
                    s.username = colorRow("Username colour • " + FollowSettings.DESIGN_NAMES[alertEdit], s.username, AlertStyle.defaults(alertEdit).username);
                    L.usernameSize = slider("Size", L.usernameSize, 1f, 3f, f1(L.usernameSize), 2f);
                    L.usernameAlign = dropdown("Alignment", LyricsStyle.ALIGNS, L.usernameAlign);
                    L.usernameShadow = toggle("Shadow", L.usernameShadow);
                    L.usernameOutline = toggle("Outline", L.usernameOutline);
                    if (L.usernameOutline) L.usernameOutlineColor = colorRow("Outline colour", L.usernameOutlineColor, 0x1A0A2E);
                    groupEnd();
                }
                if (groupBegin("HAS JOINED / CLOUDZZ COMMUNITY", true)) {
                    s.community = colorRow("Community colour • " + FollowSettings.DESIGN_NAMES[alertEdit], s.community, AlertStyle.defaults(alertEdit).community);
                    L.communitySize = slider("Size", L.communitySize, 1f, 2.4f, f1(L.communitySize), 1.65f);
                    L.communityAlign = dropdown("Alignment", LyricsStyle.ALIGNS, L.communityAlign);
                    groupEnd();
                }
                L.textSpacing = slider("Line spacing", L.textSpacing, -4f, 8f, f1(L.textSpacing), 0f);
                L.textOpacity = slider("Text opacity", L.textOpacity, 0.2f, 1f, pct(L.textOpacity), 1f);
                info("The wording is always USERNAME / HAS JOINED / CLOUDZZ COMMUNITY. Long names shrink to fit.", DIM);
                alertPreview(alertEdit);
            }
            case 4 -> {
                title("Profile picture");
                L.showProfile = toggle("Show the follower's profile picture", L.showProfile);
                if (L.showProfile) {
                    L.profileSize = slider("Size", L.profileSize, 16f, 48f, Math.round(L.profileSize) + "px", 32f);
                    L.profileShape = dropdown("Shape", new String[]{"Circle", "Rounded square", "Square"}, L.profileShape);
                    L.profileBorder = toggle("Border", L.profileBorder);
                    if (L.profileBorder) L.profileBorderColor = colorRow("Border colour", L.profileBorderColor, 0xFFFFFF);
                }
                info("If TikFinity doesn't send a picture, or it can't be downloaded, the design's own icon is shown instead. Profile pictures are drawn on screen only; alerts placed in the world use the icon.", DIM);
                alertPreview(alertEdit);
            }
            case 5 -> {
                title("Particles & effects");
                AlertStyle s = designScope();
                s.particles = toggle("Particles", s.particles);
                if (s.particles) {
                    s.particleColor = colorRow("Particle colour", s.particleColor, AlertStyle.defaults(alertEdit).particleColor);
                    s.particleIntensity = slider("Brightness", s.particleIntensity, 0f, 1f, pct(s.particleIntensity), 0.85f);
                    s.particleCount = islider("Amount", s.particleCount, 0, 40, "", AlertStyle.defaults(alertEdit).particleCount);
                    s.particleSpeed = slider("Speed", s.particleSpeed, 0.2f, 3f, f1(s.particleSpeed) + "x", 1f);
                    s.particleLifeMs = islider("Lifetime", s.particleLifeMs, 600, 5000, "ms", 2400);
                }
                s.decor = toggle("Dimension effects (lava, leaves, crystals...)", s.decor);
                if (s.decor) s.decorIntensity = slider("Effect strength", s.decorIntensity, 0f, 1.5f, pct(s.decorIntensity), 1f);
                s.glowIntensity = slider("Glow", s.glowIntensity, 0f, 1.5f, pct(s.glowIntensity), 0.85f);
                alertPreview(alertEdit);
            }
            case 6 -> {
                title("Animation & timing");
                fs.instant = toggle("Instant (no animation)", fs.instant);
                if (!fs.instant) {
                    fs.fadeIn = toggle("Fade in", fs.fadeIn);
                    if (fs.fadeIn) fs.fadeInMs = islider("Fade-in time", fs.fadeInMs, 0, 1500, "ms", 250);
                    fs.fadeOut = toggle("Fade out", fs.fadeOut);
                    if (fs.fadeOut) fs.fadeOutMs = islider("Fade-out time", fs.fadeOutMs, 0, 1500, "ms", 300);
                    fs.scaleAnim = toggle("Subtle scale", fs.scaleAnim);
                    fs.dissolve = toggle("Pixel dissolve (on screen)", fs.dissolve);
                    fs.glowPulse = toggle("Glow pulse", fs.glowPulse);
                    fs.floatAnim = toggle("Subtle float", fs.floatAnim);
                }
                fs.displayMs = islider("Time on screen", fs.displayMs, 500, 10000, "ms", 1450);
                if (groupBegin("More timing", false)) {
                    fs.delayMs = islider("Delay before showing", fs.delayMs, 0, 3000, "ms", 0);
                    fs.transitionMs = islider("Cross-fade when replaced", fs.transitionMs, 0, 1000, "ms", 250);
                    fs.particleMs = islider("Particles last", fs.particleMs, 0, 6000, "ms", 2000);
                    fs.cooldownMs = islider("Cooldown between alerts", fs.cooldownMs, 0, 5000, "ms", 0);
                    groupEnd();
                }
                info("Each alert lasts " + f1(fs.totalMs() / 1000f) + "s in total. Animations combine (for example fade + glow pulse). Alerts never slide.", DIM);
                testButton();
            }
            case 7 -> {
                title("Queue");
                fs.queueMode = dropdown("When followers arrive together", FollowSettings.QUEUE_MODES, fs.queueMode);
                if (fs.queueMode == 1) {
                    fs.maxQueue = islider("Max waiting alerts", fs.maxQueue, 1, 200, "", 50);
                    fs.queueDelayMs = islider("Gap between alerts", fs.queueDelayMs, 0, 3000, "ms", 300);
                }
                info(switch (fs.queueMode) {
                    case 0 -> "Replace: a new follower replaces the alert on screen right away (with a short cross-fade).";
                    case 2 -> "Show latest: only the newest waiting follower is shown next; older waiting ones are skipped.";
                    default -> "Queue: every follower gets their own alert, one after another.";
                } + (alert.waiting() > 0 ? "  Waiting now: " + alert.waiting() : ""), DIM);
                fs.avoidRepeats = toggle("Random Dimension: avoid repeats", fs.avoidRepeats);
                title("Sound");
                fs.sound = toggle("Play a sound with each alert", fs.sound);
                if (fs.sound) {
                    fs.soundType = dropdown("Sound", FollowSettings.SOUNDS, fs.soundType);
                    fs.soundPitch = slider("Pitch", fs.soundPitch, 0.5f, 2f, f1(fs.soundPitch), 1f);
                }
                testButton();
            }
            default -> alertPresets();
        }
    }

    private AlertStyle designScope() {
        label("Editing design");
        int pick = chips(FollowSettings.DESIGN_NAMES, alertEdit);
        if (pick != alertEdit) { alertEdit = pick; colorEdit = 0; }
        scope = "design" + alertEdit;
        return fs.look.styles[alertEdit];
    }

    private void tikStatus() {
        info(tik.connected ? "TikFinity is connected (port " + fs.port + "). Real followers will appear automatically."
                : "Waiting for the TikFinity desktop app on port " + fs.port + ". Open it and connect it to your LIVE.", tik.connected ? OK : WARN);
    }

    private void testButton() {
        if (wideButton("▶ Play a test alert (local only, not a real follow)", true)) {
            alert.playTest();
            flash(fs.placement == 1 ? "Test alert playing at its world spot" : "Test alert playing on screen");
        }
    }

    private void alertPreview(int design) {
        label("Preview");
        AlertLook L = fs.look;
        float sc = Math.min(0.85f, (RW - 30) / L.width);
        ScreenCanvas c = new ScreenCanvas(ctx, tr);
        c.push();
        c.translate(RX + (RW - L.width * sc) / 2f, cursor + 14);
        c.scale(sc);
        AlertDesigns.draw(c, L, design, SAMPLE_NAME, null, A, System.currentTimeMillis() % 6000, 7, 1f, 1f);
        c.pop();
        cursor += Math.round(L.height * sc) + 26;
    }

    private void alertPlacement(MinecraftClient mc) {
        title("Placement");
        fs.placement = dropdown("Show alerts", new String[]{"On screen", "At a spot in the world"}, fs.placement);
        if (fs.placement == 0) {
            label("Screen position");
            anchorPicker();
            if (fs.anchor != FollowSettings.CUSTOM) {
                fs.offsetX = islider("Distance from the side", fs.offsetX, 0, 200, "px", 0);
                fs.offsetY = islider("Distance from the top/bottom", fs.offsetY, 0, 200, "px", 34);
            }
            fs.scale = slider("Size", fs.scale, FollowSettings.MIN_SCALE, FollowSettings.MAX_SCALE, pct(fs.scale), 1f);
            fs.opacity = slider("Opacity", fs.opacity, 0.1f, 1f, pct(fs.opacity), 1f);
            fs.look.width = slider("Width", fs.look.width, 220f, 460f, Math.round(fs.look.width) + "px", 360f);
            fs.look.height = slider("Height", fs.look.height, 60f, 120f, Math.round(fs.look.height) + "px", 80f);
            if (ss.enabled) info("Stream Mode is on, so size and opacity come from Appearance > Stream Values.", WARN);
            if (wideButton("Drag to move & resize on screen", true)) { mode = Mode.PLACE_ALERT; drag = 0; }
            if (wideButton("Reset position", false)) { fs.anchor = 1; fs.offsetX = 0; fs.offsetY = 34; flash("Position reset to top center"); }
        } else {
            worldSpot(fs.worldSet, fs.worldX, fs.worldY, fs.worldZ, fs.worldDim, "alerts");
            int b = buttonGrid(new String[]{"Place in front of me", "Place where I'm looking"}, 2);
            if (b == 0) { alert.placeInFront(mc); alert.worldPreview = true; flash("Alerts placed in front of you"); }
            if (b == 1) {
                boolean okHit = alert.placeAtCrosshair(mc);
                if (okHit) alert.worldPreview = true;
                flash(okHit ? "Alerts placed above that block" : "Look at a block first");
            }
            if (fs.worldSet) {
                double[] d = nudges();
                if (d != null) { fs.worldX += d[0]; fs.worldY += d[1]; fs.worldZ += d[2]; }
                fs.worldFace = toggle("Turn to face me", fs.worldFace);
                if (!fs.worldFace) fs.worldYaw = slider("Rotation", fs.worldYaw, -180f, 180f, Math.round(fs.worldYaw) + "°", fs.worldYaw);
                fs.worldHeight = slider("Extra height", fs.worldHeight, -3f, 6f, f1(fs.worldHeight) + " blocks", 0f);
                fs.worldScale = slider("Size", fs.worldScale, 0.2f, 5f, pct(fs.worldScale), 1f);
                fs.worldDistance = slider("Visible from", fs.worldDistance, 8f, 200f, Math.round(fs.worldDistance) + " blocks", 64f);
                alert.worldPreview = toggle("Show a preview there while this menu is open", alert.worldPreview);
            }
            info("Profile pictures aren't drawn in the world; the design's icon is used. If the spot isn't set, or you're in another dimension, alerts show on screen instead.", DIM);
        }
        testButton();
    }

    private void anchorPicker() {
        int cell = 22, gap = 4;
        int gx = RX, gy = cursor;
        rect(gx - 4, gy - 4, 3 * cell + 2 * gap + 8, 3 * cell + 2 * gap + 8, 8, 0x22000000);
        for (int i = 0; i < 9; i++) {
            int x = gx + (i % 3) * (cell + gap), y = gy + (i / 3) * (cell + gap);
            boolean sel = fs.anchor == i;
            float hv = lerp(id("anchor", "" + i), hover(x, y, cell, cell) ? 1f : 0f);
            rect(x, y, cell, cell, 5, sel ? acc : AlertDesigns.fa(0xFFFFFF, 0.1f + 0.12f * hv));
            int col = i % 3, row = i / 3;
            float mx = x + 4 + col * 5, my = y + 4 + row * 5;
            fill(mx, my, mx + 4, my + 4, sel ? INK : 0xAAFFFFFF);
            if (click(x, y, cell, cell)) fs.anchor = i;
        }
        int tx = gx + 3 * cell + 2 * gap + 14;
        txt(FollowSettings.ANCHORS[Math.min(fs.anchor, FollowSettings.ANCHORS.length - 1)], tx, gy + 4, 0.85f, TXT);
        txt(fs.anchor == FollowSettings.CUSTOM ? "placed by dragging" : "click a square to snap", tx, gy + 16, 0.7f, DIM);
        if (button("Custom (drag)", tx, gy + 34, 90, 16, fs.anchor == FollowSettings.CUSTOM)) { mode = Mode.PLACE_ALERT; drag = 0; }
        cursor += 3 * cell + 2 * gap + 12;
    }

    private void alertPresets() {
        title("Alert look presets");
        info("A preset stores the whole look: all four designs' colours and effects, text, profile picture and size. Built-in presets never change.", DIM);
        String[] names = {"Cloudzz Default", "Compact", "Big & Bold", "Clean (no particles)"};
        int b = buttonGrid(names, 2);
        if (b >= 0) { fs.look = builtInLook(b); colorEdit = 0; flash("Using " + names[b]); }

        title("Your presets");
        if (fs.presets.isEmpty()) info("No saved alert presets yet.", DIM);
        for (int i = 0; i < fs.presets.size(); i++) {
            if (listRow(fs.presets.get(i).name, i == alertSel, "")) alertSel = i == alertSel ? -1 : i;
        }
        if (wideButton("Save current look as a new preset", true)) {
            String n = uniqueAlertName("My alerts");
            fs.presets.add(new FollowSettings.NamedLook(n, fs.look.copy()));
            alertSel = fs.presets.size() - 1;
            flash("Saved as " + n);
        }
        if (alertSel >= 0 && alertSel < fs.presets.size()) {
            FollowSettings.NamedLook p = fs.presets.get(alertSel);
            scope = "alertpreset" + alertSel;
            String nn = field("alname" + alertSel, "Name", p.name, 32);
            if (!nn.isBlank() && !nn.equals(p.name) && !alertNameTaken(nn, p)) p.name = nn;
            int k = buttonGrid(new String[]{"Use", "Save changes", "Duplicate", "Export", "Delete"}, 5);
            if (k == 0) { fs.look = p.look.copy(); fs.look.sanitize(); colorEdit = 0; flash("Using " + p.name); }
            if (k == 1) { p.look = fs.look.copy(); flash("Saved the current look to " + p.name); }
            if (k == 2) {
                String n = uniqueAlertName(p.name + " copy");
                fs.presets.add(alertSel + 1, new FollowSettings.NamedLook(n, p.look.copy()));
                alertSel++;
                flash("Duplicated as " + n);
            }
            if (k == 3) { copy(exportPreset("cloudzz-alert-preset", p.name, Cfg.GSON.toJsonTree(p.look))); flash("Copied " + p.name + " to the clipboard"); }
            if (k == 4) {
                if (arm("aldel" + alertSel)) { fs.presets.remove(alertSel); alertSel = -1; flash("Preset deleted"); }
                else flash("Click Delete again to confirm");
            }
            scope = "";
        }
        if (wideButton("Import a preset from the clipboard", false)) {
            JsonObject o = importPreset("cloudzz-alert-preset");
            AlertLook l = o == null ? null : Cfg.GSON.fromJson(o.get("data"), AlertLook.class);
            if (l == null) flash("The clipboard doesn't hold a Cloudzz alert preset");
            else {
                l.sanitize();
                String n = uniqueAlertName(o.has("name") ? o.get("name").getAsString() : "Imported");
                fs.presets.add(new FollowSettings.NamedLook(n, l));
                alertSel = fs.presets.size() - 1;
                flash("Imported " + n);
            }
        }
    }

    private static AlertLook builtInLook(int i) {
        AlertLook l = new AlertLook();
        switch (i) {
            case 1 -> { l.width = 300; l.height = 66; l.usernameSize = 1.7f; l.communitySize = 1.4f; l.profileSize = 26; }
            case 2 -> { l.width = 430; l.height = 100; l.usernameSize = 2.5f; l.communitySize = 1.9f; l.profileSize = 42;
                for (AlertStyle s : l.styles) { s.glowIntensity = 1.2f; s.decorIntensity = 1.25f; s.particleCount += 6; } }
            case 3 -> { for (AlertStyle s : l.styles) { s.particles = false; s.decorIntensity = 0.6f; s.glowIntensity = 0.5f; } }
            default -> { }
        }
        l.sanitize();
        return l;
    }

    private boolean alertNameTaken(String n, FollowSettings.NamedLook self) {
        for (FollowSettings.NamedLook p : fs.presets) if (p != self && p.name.equalsIgnoreCase(n)) return true;
        return false;
    }

    private String uniqueAlertName(String base) {
        String n = base;
        for (int i = 2; alertNameTaken(n, null); i++) n = base + " " + i;
        return n;
    }

    // ---------- screen placement mode for alerts ----------
    private void renderPlacingAlert(MinecraftClient mc, int mouseX, int mouseY) {
        alert.layout(mc);
        float w = fs.look.width, h = fs.look.height;
        if (pressed && !overDone(mouseX, mouseY)) {
            if (alert.onHandle(mouseX, mouseY)) {
                pinAlert();
                drag = 2;
                dx = (mouseX - alert.px) - w * alert.s;
            } else if (alert.onCard(mouseX, mouseY)) {
                pinAlert();
                drag = 1;
                dx = mouseX - alert.px;
                dy = mouseY - alert.py;
            }
        } else if (down && drag == 1) {
            fs.posX = Math.round(Gfx.clamp(mouseX - dx, 0, Math.max(0, this.width - w * alert.s)));
            fs.posY = Math.round(Gfx.clamp(mouseY - dy, 0, Math.max(0, this.height - h * alert.s)));
        } else if (down && drag == 2) {
            float ns = (mouseX - dx - alert.px) / w;
            ns = Math.min(ns, (this.width - alert.px) / w);
            ns = Math.min(ns, (this.height - alert.py) / h);
            fs.setScaleNow(Gfx.clamp(ns, FollowSettings.MIN_SCALE, FollowSettings.MAX_SCALE));
        }
        alert.renderPreview(ctx, mc, mouseX, mouseY);
        placingBar("Drag the alert to move it, drag its corner to resize it", mouseX, mouseY);
    }

    private void pinAlert() {
        if (fs.anchor != FollowSettings.CUSTOM) {
            fs.anchor = FollowSettings.CUSTOM;
            fs.posX = Math.round(alert.px);
            fs.posY = Math.round(alert.py);
        }
    }

    private void placingBar(String hint, int mouseX, int mouseY) {
        float hw = Gfx.width(tr, hint, 0.9f);
        int bw = Math.round(hw) + 90, bx = Math.round(this.width / 2f - bw / 2f), by = this.height - 40;
        Gfx.roundRect(ctx, bx, by, bw, 26, 13, 0xE6110B1C);
        Gfx.outline(ctx, bx, by, bw, 26, 13, 0x88000000 | menu.accent);
        Gfx.text(ctx, tr, hint, bx + 12, by + 9, 0.9f, TXT);
        int dbx = bx + bw - 66;
        boolean hv = Gfx.in(mouseX, mouseY, dbx, by + 4, 58, 18);
        Gfx.roundRect(ctx, dbx, by + 4, 58, 18, 9, hv ? accHi : acc);
        Gfx.textCentered(ctx, tr, "Done", dbx + 29, by + 9, 0.9f, INK);
        doneBox = new float[]{dbx, by + 4, 58, 18};
        if (pressed && hv) endPlacing();
    }

    private float[] doneBox = {0, 0, 0, 0};

    private boolean overDone(float mx, float my) {
        return Gfx.in(mx, my, doneBox[0], doneBox[1], doneBox[2], doneBox[3]);
    }

    private void endPlacing() {
        mode = Mode.MENU;
        drag = 0;
        dragText = null;
        saveAll();
    }

    // =====================================================================================
    // 4. Custom Text
    // =====================================================================================
    private void textsPage() {
        MinecraftClient mc = MinecraftClient.getInstance();
        List<TextDisplay> list = texts.list;
        if (textSel >= list.size()) textSel = list.size() - 1;
        TextDisplay d = textSel >= 0 && textSel < list.size() ? list.get(textSel) : null;
        if (d != null) scope = "text" + System.identityHashCode(d);
        if (tab != 0 && d == null) {
            title("No text selected");
            info("Create a text on the Texts tab first.", DIM);
            if (wideButton("+ New text", true)) { texts.add(); textSel = texts.list.size() - 1; }
            return;
        }
        switch (tab) {
            case 0 -> {
                title("Your texts");
                texts.enabled = toggle("Show custom texts", texts.enabled);
                if (list.isEmpty()) info("No texts yet. Texts are drawn on your screen in Minecraft's font, for things like a welcome message, socials or a goal.", DIM);
                for (int i = 0; i < list.size(); i++) {
                    TextDisplay t = list.get(i);
                    int y = cursor;
                    boolean sel = i == textSel;
                    float hv = lerp(id("trow", "" + System.identityHashCode(t)), hover(RX, y, RW, 22) ? 1f : 0f);
                    rect(RX, y, RW, 22, 7, sel ? AlertDesigns.fa(menu.accent, 0.28f) : AlertDesigns.fa(0xFFFFFF, 0.05f + 0.06f * hv));
                    if (sel) out(RX, y, RW, 22, 7, acc);
                    txt(Gfx.fit(tr, t.name, 110, 0.8f, true), RX + 8, y + 4, 0.8f, t.visible ? TXT : DIM);
                    String firstLine = t.text.split("\n", -1)[0].replace("*", "");
                    txt(Gfx.fit(tr, firstLine, RW - 230, 0.65f, false), RX + 8, y + 13, 0.65f, DIM);
                    int bx = RX + RW - 172;
                    if (button(t.visible ? "Shown" : "Hidden", bx, y + 3, 44, 16, t.visible)) { t.visible = !t.visible; t.shownAt = 0; }
                    if (button("Edit", bx + 48, y + 3, 36, 16, false)) { textSel = i; goTab(1); }
                    if (button("Copy", bx + 88, y + 3, 38, 16, false)) { texts.duplicate(t); textSel = i + 1; flash("Duplicated " + t.name); }
                    boolean armedDel = armed.containsKey("tdel" + System.identityHashCode(t)) && System.currentTimeMillis() - armed.get("tdel" + System.identityHashCode(t)) < 3000;
                    if (button(armedDel ? "Sure?" : "Delete", bx + 130, y + 3, 42, 16, armedDel)) {
                        if (arm("tdel" + System.identityHashCode(t))) { list.remove(i); flash("Deleted " + t.name); if (textSel >= list.size()) textSel = list.size() - 1; break; }
                    }
                    if (click(RX, y, bx - RX - 4, 22)) textSel = i;
                    cursor += 26;
                }
                if (wideButton("+ New text", true)) { texts.add(); textSel = texts.list.size() - 1; flash("Added a new text"); }
                if (!list.isEmpty() && wideButton("Drag texts into place on screen", false)) { mode = Mode.PLACE_TEXT; drag = 0; }
            }
            case 1 -> {
                title("Content • " + d.name);
                String nn = field("tname", "Name", d.name, 32);
                if (!nn.isBlank()) d.name = nn;
                label("Text (one box per line; put *stars* around words to use the accent colour)");
                String[] lines = d.text.split("\n", -1);
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < lines.length; i++) {
                    String v = field("tline" + i, "Line " + (i + 1), lines[i], 120);
                    if (i > 0) sb.append('\n');
                    sb.append(v);
                }
                d.text = sb.toString();
                int b = buttonGrid(new String[]{"+ Add line", "− Remove last line"}, 2);
                if (b == 0 && lines.length < 12) d.text = d.text + "\n";
                if (b == 1 && lines.length > 1) d.text = d.text.substring(0, d.text.lastIndexOf('\n'));
                label("Style presets");
                int p = buttonGrid(TextDisplay.STYLE_NAMES, 3);
                if (p >= 0) { d.applyStyle(p); colorEdit = 0; flash("Applied " + TextDisplay.STYLE_NAMES[p]); }
                textPreview(mc, d);
            }
            case 2 -> {
                title("Style • " + d.name);
                d.font = dropdown("Font", LyricsStyle.FONTS, d.font);
                if (d.font == 2) d.customFont = fontField("txfont", d.customFont);
                d.size = slider("Text size", d.size, 0.5f, 5f, f1(d.size), 1.5f);
                d.bold = toggle("Bold", d.bold);
                d.color = colorRow("Text colour", d.color, 0xF3E8FF);
                d.accentColor = colorRow("Accent colour (*words*)", d.accentColor, 0xA855F7);
                d.textOpacity = slider("Text opacity", d.textOpacity, 0.1f, 1f, pct(d.textOpacity), 1f);
                if (groupBegin("Outline, shadow & glow", true)) {
                    d.outline = toggle("Outline", d.outline);
                    if (d.outline) d.outlineColor = colorRow("Outline colour", d.outlineColor, 0x2E1065);
                    d.shadow = toggle("Shadow" + (d.outline ? " (off while outlined)" : ""), d.shadow);
                    d.glow = slider("Glow", d.glow, 0f, 1f, pct(d.glow), 0f);
                    if (d.glow > 0.01f) d.glowColor = colorRow("Glow colour", d.glowColor, 0xA855F7);
                    groupEnd();
                }
                if (groupBegin("Spacing & layout", true)) {
                    d.letterSpacing = slider("Letter spacing", d.letterSpacing, 0f, 4f, f1(d.letterSpacing), 0f);
                    d.lineSpacing = slider("Line spacing", d.lineSpacing, 0f, 10f, f1(d.lineSpacing), 2f);
                    d.align = dropdown("Alignment", LyricsStyle.ALIGNS, d.align);
                    d.width = islider("Wrap width (0 = off)", d.width, 0, 400, "px", 0);
                    groupEnd();
                }
                if (groupBegin("Background panel", true)) {
                    d.panel = dropdown("Panel", TextDisplay.PANELS, d.panel);
                    if (d.panel != 0) {
                        d.panelColor = colorRow("Panel colour", d.panelColor, 0x120A1E);
                        d.panelOpacity = slider("Panel opacity", d.panelOpacity, 0f, 1f, pct(d.panelOpacity), 0.6f);
                    }
                    groupEnd();
                }
                if (groupBegin("Animation", true)) {
                    d.anim = dropdown("Animation", TextDisplay.ANIMS, d.anim);
                    if (d.anim != 0) d.animSpeed = slider("Speed", d.animSpeed, 0.2f, 3f, f1(d.animSpeed) + "x", 1f);
                    if (d.anim == 1 || d.anim == 2) if (wideButton("Replay animation", false)) d.shownAt = 0;
                    groupEnd();
                }
                textPreview(mc, d);
            }
            default -> {
                title("Position • " + d.name);
                int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
                d.x = slider("X (from left)", d.x, 0, sw, Math.round(d.x) + "px", 20f);
                d.y = slider("Y (from top)", d.y, 0, sh, Math.round(d.y) + "px", 20f);
                d.scale = slider("Scale", d.scale, 0.3f, 4f, pct(d.scale), 1f);
                d.rotation = slider("Rotation", d.rotation, -45f, 45f, Math.round(d.rotation) + "°", 0f);
                label("Snap to");
                String[] spots = {"Top left", "Top center", "Top right", "Bottom left", "Bottom center", "Bottom right"};
                int s = buttonGrid(spots, 3);
                if (s >= 0) {
                    float[] wh = d.screenSize(tr);
                    d.x = s % 3 == 0 ? 8 : (s % 3 == 1 ? (sw - wh[0]) / 2f : sw - wh[0] - 8);
                    d.y = s < 3 ? 8 : sh - wh[1] - 8;
                }
                if (wideButton("Drag texts into place on screen", true)) { mode = Mode.PLACE_TEXT; drag = 0; }
                info("Custom texts are drawn on your screen only (not in the world). They hide with \"Hide overlays\".", DIM);
            }
        }
    }

    private void textPreview(MinecraftClient mc, TextDisplay d) {
        label("Preview");
        float[] wh = d.screenSize(tr);
        float k = Math.min(1f, Math.min((RW - 20) / Math.max(1, wh[0]), 70f / Math.max(1, wh[1])));
        float ph = wh[1] * k + 12;
        rect(RX, cursor, RW, ph, 8, 0x44000000);
        d.drawAt(ctx, tr, System.currentTimeMillis(), A, RX + (RW - wh[0] * k) / 2f, cursor + 6, d.scale * k);
        cursor += Math.round(ph) + 6;
    }

    // ---------- drag editor for texts ----------
    private void renderPlacingText(MinecraftClient mc, int mouseX, int mouseY) {
        List<TextDisplay> list = texts.list;
        if (pressed && !overDone(mouseX, mouseY)) {
            for (int i = list.size() - 1; i >= 0; i--) {
                TextDisplay d = list.get(i);
                if (!d.visible) continue;
                float[] wh = d.screenSize(tr);
                if (Gfx.in(mouseX, mouseY, d.x + wh[0] - 8, d.y + wh[1] - 8, 14, 14)) {
                    dragText = d; drag = 2; textSel = i;
                    dx = wh[0] / d.scale;   // unscaled width
                    break;
                }
                if (Gfx.in(mouseX, mouseY, d.x - 3, d.y - 3, wh[0] + 6, wh[1] + 6)) {
                    dragText = d; drag = 1; textSel = i;
                    dx = mouseX - d.x;
                    dy = mouseY - d.y;
                    break;
                }
            }
        } else if (down && dragText != null && drag == 1) {
            float[] wh = dragText.screenSize(tr);
            dragText.x = Math.round(Gfx.clamp(mouseX - dx, 0, Math.max(0, this.width - wh[0])));
            dragText.y = Math.round(Gfx.clamp(mouseY - dy, 0, Math.max(0, this.height - wh[1])));
        } else if (down && dragText != null && drag == 2) {
            dragText.scale = Gfx.clamp((mouseX - dragText.x) / Math.max(1, dx), 0.3f, 4f);
        }
        if (!texts.visibleNow()) {
            long now = System.currentTimeMillis();
            for (TextDisplay d : list) if (d.visible) d.draw(ctx, tr, now, 0.6f);   // HUD hides them; show them here
        }
        for (int i = 0; i < list.size(); i++) {
            TextDisplay d = list.get(i);
            if (!d.visible) continue;
            float[] wh = d.screenSize(tr);
            boolean sel = i == textSel;
            int col = sel ? acc : 0x88FFFFFF;
            Gfx.outline(ctx, Math.round(d.x) - 3, Math.round(d.y) - 3, Math.round(wh[0]) + 6, Math.round(wh[1]) + 6, 3, col);
            Gfx.text(ctx, tr, d.name, d.x - 2, d.y - 12, 0.7f, sel ? accHi : 0xCCFFFFFF);
            int hx = Math.round(d.x + wh[0]), hy = Math.round(d.y + wh[1]);
            for (int off = 3; off <= 9; off += 3) {
                for (int k = 0; k <= off; k++) ctx.fill(hx + 3 - off + k, hy + 3 - k, hx + 4 - off + k, hy + 4 - k, col);
            }
        }
        placingBar("Drag a text to move it, drag its corner to resize it", mouseX, mouseY);
    }

    // =====================================================================================
    // 5. Appearance (menu + Stream Mode)
    // =====================================================================================
    private void appearancePage() {
        switch (tab) {
            case 0 -> {
                title("Menu look");
                label("Accent colour");
                for (int i = 0; i < SWATCH.length; i++) {
                    int x = RX + i * 24;
                    rect(x, cursor, 18, 18, 9, 0xFF000000 | SWATCH[i]);
                    if (SWATCH[i] == menu.accent) out(x - 2, cursor - 2, 22, 22, 11, TXT);
                    if (click(x, cursor, 18, 18)) { menu.accent = SWATCH[i]; colorEdit = 0; }
                }
                cursor += 26;
                menu.accent = colorRow("Custom accent", menu.accent, 0xA855F7);
                menu.opacity = slider("Menu background opacity", menu.opacity, 0.6f, 1f, pct(menu.opacity), 0.95f);
                menu.animSpeed = slider("Animation speed", menu.animSpeed, 0f, 2f, menu.animSpeed < 0.01f ? "off" : f1(menu.animSpeed) + "x", 1f);
                menu.menuScale = slider("Menu size", menu.menuScale, 0.7f, 1.2f, pct(menu.menuScale), 1f);
                info("Menu size is capped so the menu always fits your window.", DIM);
                if (wideButton("Restore the default menu look", false)) { menu.resetDefaults(); flash("Menu look restored"); }
            }
            case 1 -> {
                title("Stream Mode");
                ss.enabled = toggle("Stream Mode", ss.enabled);
                ss.hideAll = toggle("Hide all overlays (quick hide)", ss.hideAll);
                label("Stream presets");
                int p = buttonGrid(StreamSettings.PRESETS, 2);
                if (p >= 0) { ss.applyPreset(p); flash("Applied the " + StreamSettings.PRESETS[p] + " stream preset"); }
                info("While Stream Mode is on, the player, follow alerts and lyrics use the visibility, opacity, size and lyric position from Stream Values, so you can switch between your normal setup and your stream setup in one click. TikFinity and Spotify stay connected either way.", DIM);
            }
            default -> {
                title("Stream values");
                if (!ss.enabled) info("These only apply while Stream Mode is on.", WARN);
                if (groupBegin("Music player", true)) {
                    ss.showPlayer = toggle("Show the player", ss.showPlayer);
                    ss.playerAlpha = slider("Background opacity", ss.playerAlpha, Settings.MIN_ALPHA, Settings.MAX_ALPHA, pct(ss.playerAlpha), 0.45f);
                    ss.playerScale = slider("Size", ss.playerScale, Settings.MIN_SCALE, Settings.MAX_SCALE, pct(ss.playerScale), 1f);
                    groupEnd();
                }
                if (groupBegin("Follow alerts", true)) {
                    ss.showAlerts = toggle("Show follow alerts", ss.showAlerts);
                    ss.alertOpacity = slider("Opacity", ss.alertOpacity, 0.1f, 1f, pct(ss.alertOpacity), 1f);
                    ss.alertScale = slider("Size", ss.alertScale, FollowSettings.MIN_SCALE, FollowSettings.MAX_SCALE, pct(ss.alertScale), 1f);
                    groupEnd();
                }
                if (groupBegin("Lyrics", true)) {
                    ss.showLyrics = toggle("Show lyrics", ss.showLyrics);
                    ss.lyricsOpacity = slider("Opacity", ss.lyricsOpacity, 0.1f, 1f, pct(ss.lyricsOpacity), 1f);
                    ss.lyricsSize = slider("Text size", ss.lyricsSize, 1f, 10f, f1(ss.lyricsSize), 4f);
                    ss.lyricsDistance = slider("Distance", ss.lyricsDistance, 2f, 20f, f1(ss.lyricsDistance), 6f);
                    ss.lyricsHeight = slider("Height", ss.lyricsHeight, -4f, 8f, f1(ss.lyricsHeight), 1.5f);
                    ss.lyricsHPos = slider("Left / right", ss.lyricsHPos, -60f, 60f, Math.round(ss.lyricsHPos) + "°", 0f);
                    ss.lyricsVPos = slider("Up / down", ss.lyricsVPos, -30f, 45f, Math.round(ss.lyricsVPos) + "°", 0f);
                    ls.previewInWorld = toggle("Preview lyrics in the world", ls.previewInWorld);
                    groupEnd();
                }
            }
        }
    }

    // =====================================================================================
    // 6. General
    // =====================================================================================
    private void generalPage() {
        MinecraftClient mc = MinecraftClient.getInstance();
        switch (tab) {
            case 0 -> {
                title("Spotify");
                info("Status: " + sp.status, sp.isConnected() ? OK : WARN);
                if (wideButton(sp.isConnected() ? "Reconnect Spotify" : "Connect Spotify", false)) { sp.login(); flash("Check your browser to finish connecting"); }
                title("TikFinity");
                tikStatus();
                String host = field("tfhost", "Host", fs.host, 64);
                String port = field("tfport", "Port", String.valueOf(fs.port), 5);
                if (!host.isBlank()) fs.host = host.trim();
                try { int p = Integer.parseInt(port.trim()); if (p > 0 && p < 65536) fs.port = p; } catch (NumberFormatException ignored) {}
                if (wideButton("Reconnect TikFinity with these settings", true)) { fs.save(); tik.reconnectNow(); flash("Reconnecting to TikFinity..."); }
                info("TikFinity's default is 127.0.0.1 port 21213. Test alerts never touch this connection.", DIM);
                title("Lyrics");
                info("Provider: " + LyricsService.PROVIDER + "   •   " + lyrics.message, SUB);
            }
            case 1 -> {
                title("Keys");
                keyRow("Connect Spotify", NowPlayingClient.loginKey);
                keyRow("Open this menu", NowPlayingClient.settingsKey);
                keyRow("Player mouse mode", NowPlayingClient.mouseKey);
                info("Change these in Options > Controls > Key Binds > Cloudzz-Spotify.", DIM);
                title("About");
                info("Cloudzz-Spotify: Spotify player, synced 3D lyrics (LRCLIB), TikFinity follow alerts and custom text for your stream.", SUB);
                info("Settings are saved in your .minecraft/config folder (nowplaying_*.json and cloudzz_*.json).", DIM);
            }
            case 2 -> {
                title("Backup");
                info("A backup holds the player, lyrics (with your presets), alerts (with your presets), custom texts, Stream Mode and menu settings. It never includes your Spotify login.", DIM);
                Path file = Cfg.file(BACKUP_NAME);
                int b = buttonGrid(new String[]{"Save backup to file", "Load backup from file", "Copy backup to clipboard", "Load backup from clipboard"}, 2);
                if (b == 0) {
                    try { Files.writeString(file, exportAll()); flash("Saved config/" + BACKUP_NAME); }
                    catch (Exception ex) { flash("Couldn't save the backup: " + ex.getMessage()); }
                }
                if (b == 1) {
                    try { flash(importAll(Files.readString(file)) ? "Backup loaded" : "That file isn't a Cloudzz-Spotify backup"); }
                    catch (Exception ex) { flash("No backup file found at config/" + BACKUP_NAME); }
                }
                if (b == 2) { copy(exportAll()); flash("Backup copied to the clipboard"); }
                if (b == 3) flash(importAll(mc.keyboard.getClipboard()) ? "Backup loaded from the clipboard" : "The clipboard doesn't hold a Cloudzz-Spotify backup");
                info("Backup file: config/" + BACKUP_NAME + (Files.exists(file) ? " (exists)" : " (not saved yet)"), SUB);
            }
            default -> {
                title("Reset");
                info("Each button asks you to click again to confirm. Saved presets are kept.", DIM);
                if (confirmButton("rplayer", "Reset the music player")) { st.resetDefaults(); flash("Player reset"); }
                if (confirmButton("rlyrics", "Reset 3D lyrics")) { ls.resetDefaults(); flash("Lyrics reset"); }
                if (confirmButton("ralerts", "Reset follow alerts")) { fs.resetDefaults(); alertEdit = -1; flash("Alerts reset"); }
                if (confirmButton("rtexts", "Delete all custom texts")) { texts.list.clear(); textSel = 0; flash("Custom texts deleted"); }
                if (confirmButton("rstream", "Reset Stream Mode values")) { ss.resetDefaults(); flash("Stream values reset"); }
                if (confirmButton("rmenu", "Reset the menu look")) { menu.resetDefaults(); flash("Menu look reset"); }
                if (confirmButton("rall", "Reset EVERYTHING")) {
                    st.resetDefaults(); ls.resetDefaults(); fs.resetDefaults(); ss.resetDefaults(); menu.resetDefaults();
                    alertEdit = -1;
                    flash("Everything reset to defaults");
                }
            }
        }
    }

    private void keyRow(String what, KeyBinding kb) {
        int y = cursor;
        txt(what, RX, y + 6, 0.85f, TXT);
        String k = kb == null ? "?" : kb.getBoundKeyLocalizedText().getString();
        float w = Gfx.width(tr, k, 0.8f) + 14;
        rect(RX + RW - 14 - w, y + 2, w, 16, 5, 0x30FFFFFF);
        txt(k, RX + RW - 14 - w + 7, y + 6, 0.8f, accHi);
        cursor += 20;
    }

    private String exportAll() {
        saveAll();
        JsonObject o = new JsonObject();
        o.addProperty("format", "cloudzz-spotify-backup-1");
        for (String f : BACKUP_FILES) {
            try {
                Path p = Cfg.file(f);
                if (Files.exists(p)) o.add(f, JsonParser.parseString(Files.readString(p)));
            } catch (Exception ignored) {}
        }
        return Cfg.GSON.toJson(o);
    }

    private boolean importAll(String s) {
        try {
            JsonObject o = JsonParser.parseString(s).getAsJsonObject();
            if (!o.has("format") || !o.get("format").getAsString().startsWith("cloudzz-spotify-backup")) return false;
            String oldHost = fs.host;
            int oldPort = fs.port;
            for (String f : BACKUP_FILES) {
                if (o.has(f) && o.get(f).isJsonObject()) Files.writeString(Cfg.file(f), Cfg.GSON.toJson(o.get(f)));
            }
            st.load();
            fs.load();
            ls.load();
            ss.load();
            texts.load();
            menu.load();
            alertEdit = -1;
            lyricSel = alertSel = -1;
            textSel = 0;
            colorEdit = 0;
            fields.values().forEach(this::remove);
            fields.clear();
            if (!Objects.equals(oldHost, fs.host) || oldPort != fs.port) tik.reconnectNow();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // =====================================================================================
    // Clipboard presets
    // =====================================================================================
    private static String exportPreset(String type, String name, JsonElement data) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        o.addProperty("name", name);
        o.add("data", data);
        return Cfg.GSON.toJson(o);
    }

    private static JsonObject importPreset(String type) {
        try {
            JsonObject o = JsonParser.parseString(MinecraftClient.getInstance().keyboard.getClipboard()).getAsJsonObject();
            if (!o.has("type") || !type.equals(o.get("type").getAsString()) || !o.has("data")) return null;
            return o;
        } catch (Exception e) {
            return null;
        }
    }

    private static void copy(String s) {
        MinecraftClient.getInstance().keyboard.setClipboard(s);
    }

    // =====================================================================================
    // Shared row widgets (panel coordinates; cursor moves down)
    // =====================================================================================
    private int id(String kind, String label) {
        return Objects.hash(page, tab, scope, kind, label);
    }

    private void title(String s) {
        txt(Text.literal(s).formatted(Formatting.BOLD), RX, cursor + 2, 1.0f, TXT);
        fill(RX, cursor + 14, RX + RW, cursor + 15, AlertDesigns.fa(menu.accent, 0.3f));
        cursor += 21;
    }

    private void label(String s) {
        for (String l : Gfx.wrap(tr, s, RW, 0.78f)) {
            txt(l, RX, cursor + 2, 0.78f, SUB);
            cursor += 10;
        }
        cursor += 3;
    }

    private void info(String s, int color) {
        for (String l : Gfx.wrap(tr, s, RW, 0.72f)) {
            txt(l, RX, cursor + 2, 0.72f, color);
            cursor += 9;
        }
        cursor += 6;
    }

    private boolean toggle(String label, boolean on) {
        int y = cursor;
        int px = RX + RW - 46;
        txt(Gfx.fit(tr, label, px - RX - 6, 0.85f, false), RX, y + 6, 0.85f, TXT);
        boolean flip = pillAt(px, y + 3, on, id("t", label)) || click(RX, y, px - RX, 20);
        cursor += 20;
        return flip != on;
    }

    /** Animated ON/OFF switch; returns true when clicked. */
    private boolean pillAt(float x, float y, boolean on, int lid) {
        float k = lerp(lid, on ? 1f : 0f);
        float hv = lerp(lid * 31 + 7, hover(x, y, 32, 14) ? 1f : 0f);
        int off = AlertDesigns.fa(0xFFFFFF, 0.22f + 0.1f * hv);
        int col = blend(off, 0xFF22C55E, k);
        rect(x, y, 32, 14, 7, col);
        rect(x + 2 + 18 * k, y + 2, 10, 10, 5, TXT);
        if (k > 0.5f) txt("ON", x + 4, y + 4, 0.6f, 0xFF0B3B1E);
        else txt("OFF", x + 14, y + 4, 0.6f, 0xFFDDDDDD);
        return click(x, y, 32, 14);
    }

    private float slider(String label, float v, float min, float max, String value, float def) {
        int sid = id("s", label);
        int y = cursor;
        int bw = 116, bx = RX + RW - bw - 58, by = y + 8;
        txt(Gfx.fit(tr, label, bx - RX - 8, 0.85f, false), RX, y + 6, 0.85f, TXT);
        txt(value, RX + RW - 14 - Gfx.width(tr, value, 0.78f), y + 6, 0.78f, SUB);
        if (click(bx - 4, y + 2, bw + 8, 16)) activeSlider = sid;
        if (activeSlider == sid && down) v = min + Gfx.clamp((lmx - bx) / bw, 0f, 1f) * (max - min);
        float t = Gfx.clamp((v - min) / (max - min), 0f, 1f);
        float shown = lerp(sid, t, activeSlider == sid ? 40f : 18f);
        rect(bx, by, bw, 5, 2, 0x30FFFFFF);
        float fw = bw * shown;
        if (fw > 0.5f) rect(bx, by, Math.max(fw, 3), 5, 2, acc);
        float hv = lerp(sid * 31 + 3, activeSlider == sid || hover(bx - 4, y + 2, bw + 8, 16) ? 1f : 0f);
        rect(bx + fw - 4 - hv, by - 3 - hv, 8 + 2 * hv, 11 + 2 * hv, 4, blend(TXT, accHi, hv));
        if (resetIcon(y, !Float.isNaN(def) && Math.abs(v - def) > (max - min) * 0.004f)) v = def;
        cursor += 20;
        return v;
    }

    private int islider(String label, int v, int min, int max, String unit, int def) {
        return Math.round(slider(label, v, min, max, v + unit, def));
    }

    /** Small ↺ that resets one setting; drawn in the last column. Returns true when clicked. */
    private boolean resetIcon(int y, boolean show) {
        if (!show) return false;
        float x = RX + RW - 11;
        boolean hv = hover(x - 1, y + 3, 12, 14);
        txt("↺", x, y + 5, 0.8f, hv ? accHi : DIM);
        return click(x - 1, y + 3, 12, 14);
    }

    private int dropdown(String label, String[] options, int sel) {
        int did = id("d", label);
        if (ddResultId == did) { sel = ddResult; ddResultId = 0; }
        sel = Math.max(0, Math.min(options.length - 1, sel));
        int y = cursor, bw = 140, bx = RX + RW - 14 - bw;
        txt(Gfx.fit(tr, label, bx - RX - 6, 0.85f, false), RX, y + 6, 0.85f, TXT);
        boolean open = ddId == did;
        float hv = lerp(did, open || hover(bx, y + 2, bw, 16) ? 1f : 0f);
        rect(bx, y + 2, bw, 16, 6, AlertDesigns.fa(0xFFFFFF, 0.15f + 0.1f * hv));
        out(bx, y + 2, bw, 16, 6, AlertDesigns.fa(menu.accent, 0.3f + 0.4f * hv));
        txt(Gfx.fit(tr, options[sel], bw - 22, 0.8f, false), bx + 7, y + 7, 0.8f, TXT);
        Gfx.chevron(ctx, bx + bw - 10, y + 10, open, f(SUB));
        if (click(bx, y + 2, bw, 16)) {
            ddId = did;
            ddAnim = 0;
            ddOptions = options;
            ddSel = sel;
            ddX = bx;
            ddW = bw;
            float listH = options.length * 14f + 2;
            ddY = (y + 19 + listH > PH - 6) ? Math.max(6, y + 1 - listH) : y + 19;
        }
        cursor += 20;
        return sel;
    }

    private void drawDropdown() {
        float h = ddOptions.length * 14 + 2;
        float shown = h * (0.6f + 0.4f * ease(ddAnim));
        rect(ddX, ddY, ddW, shown, 6, 0xF8180F26);
        out(ddX, ddY, ddW, shown, 6, acc);
        for (int i = 0; i < ddOptions.length; i++) {
            float y = ddY + 1 + i * 14;
            if (y + 14 > ddY + shown) break;
            boolean hv = Gfx.in(lmx, lmy, ddX, y, ddW, 14);
            if (hv || i == ddSel) rect(ddX + 2, y, ddW - 4, 14, 5, i == ddSel ? AlertDesigns.fa(menu.accent, 0.4f) : 0x26FFFFFF);
            txt(Gfx.fit(tr, ddOptions[i], ddW - 14, 0.8f, false), ddX + 8, y + 4, 0.8f, TXT);
        }
    }

    /** Swatch + edit button; the edit button opens hue / saturation / brightness bars under the row. */
    private int colorRow(String label, int rgb, int def) {
        int cid = id("c", label);
        int y = cursor;
        int right = RX + RW - 14;
        txt(Gfx.fit(tr, label, right - 120 - RX, 0.85f, false), RX, y + 6, 0.85f, TXT);
        String hex = String.format("#%06X", rgb & 0xFFFFFF);
        txt(hex, right - 66 - Gfx.width(tr, hex, 0.72f), y + 7, 0.72f, DIM);
        rect(right - 58, y + 3, 24, 14, 4, 0xFF000000 | rgb);
        out(right - 58, y + 3, 24, 14, 4, 0x66FFFFFF);
        boolean open = colorEdit == cid;
        float hv = lerp(cid, open || hover(right - 30, y + 3, 30, 14) ? 1f : 0f);
        rect(right - 30, y + 3, 30, 14, 4, open ? acc : AlertDesigns.fa(0xFFFFFF, 0.15f + 0.1f * hv));
        txtC(open ? "Done" : "Edit", right - 15, y + 7, 0.7f, open ? INK : TXT);
        if (click(right - 58, y + 3, 58, 14)) {
            if (open) colorEdit = 0;
            else {
                colorEdit = cid;
                Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, hsb);
            }
        }
        if (resetIcon(y, (rgb & 0xFFFFFF) != (def & 0xFFFFFF))) {
            rgb = def & 0xFFFFFF;
            if (open) Color.RGBtoHSB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF, hsb);
        }
        cursor += 20;
        if (colorEdit != cid) return rgb;

        float[] before = hsb.clone();
        for (int k = 0; k < 3; k++) {
            int by = cursor + 2, bx = RX + 60, bw = RW - 74;
            txt(k == 0 ? "Hue" : (k == 1 ? "Saturation" : "Brightness"), RX + 4, by, 0.7f, SUB);
            int sid = cid * 31 + k + 1;
            if (click(bx, by - 2, bw, 11)) activeSlider = sid;
            if (activeSlider == sid && down) hsb[k] = Gfx.clamp((lmx - bx) / bw, 0f, 1f);
            for (int i = 0; i < bw; i += 2) {
                float fr = i / (float) (bw - 1);
                int c = switch (k) {
                    case 0 -> Color.HSBtoRGB(fr, 1f, 1f);
                    case 1 -> Color.HSBtoRGB(hsb[0], fr, Math.max(0.35f, hsb[2]));
                    default -> Color.HSBtoRGB(hsb[0], Math.max(0.15f, hsb[1]), fr);
                };
                fill(bx + i, by, bx + i + 2, by + 7, 0xFF000000 | (c & 0xFFFFFF));
            }
            float kx = bx + hsb[k] * (bw - 1);
            rect(kx - 2, by - 2, 5, 11, 2, TXT);
            cursor += 13;
        }
        cursor += 4;
        boolean changed = before[0] != hsb[0] || before[1] != hsb[1] || before[2] != hsb[2];
        return changed ? Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]) & 0xFFFFFF : rgb;
    }

    /** Selection chips in a wrapping row; returns the selected index. */
    private int chips(String[] options, int sel) {
        float x = RX, y = cursor;
        for (int i = 0; i < options.length; i++) {
            float w = Gfx.width(tr, options[i], 0.75f) + 14;
            if (x + w > RX + RW && x > RX) { x = RX; y += 19; }
            boolean on = i == sel;
            float hv = lerp(id("chip", options[i]), !on && hover(x, y, w, 15) ? 1f : 0f);
            rect(x, y, w, 15, 7, on ? acc : AlertDesigns.fa(0xFFFFFF, 0.08f + 0.1f * hv));
            txt(options[i], x + 7, y + 4, 0.75f, on ? INK : TXT);
            if (click(x, y, w, 15)) sel = i;
            x += w + 4;
        }
        cursor = Math.round(y) + 21;
        return sel;
    }

    /** A row of equal buttons, wrapping every `cols`; returns the clicked index or -1. */
    private int buttonGrid(String[] labels, int cols) {
        int gap = 4, bw = (RW - 14 - gap * (cols - 1)) / cols, clicked = -1;
        for (int i = 0; i < labels.length; i++) {
            int x = RX + (i % cols) * (bw + gap), y = cursor + (i / cols) * 22;
            if (button(labels[i], x, y, bw, 18, false)) clicked = i;
        }
        cursor += ((labels.length + cols - 1) / cols) * 22 + 2;
        return clicked;
    }

    /** One selectable row in a list; returns true when clicked. */
    private boolean listRow(String name, boolean sel, String tag) {
        int y = cursor;
        float hv = lerp(id("row", name), hover(RX, y, RW - 14, 18) ? 1f : 0f);
        rect(RX, y, RW - 14, 18, 6, sel ? AlertDesigns.fa(menu.accent, 0.3f) : AlertDesigns.fa(0xFFFFFF, 0.05f + 0.07f * hv));
        if (sel) out(RX, y, RW - 14, 18, 6, acc);
        txt(Gfx.fit(tr, name, RW - 90, 0.8f, false), RX + 8, y + 5, 0.8f, TXT);
        if (!tag.isEmpty()) txt(tag, RX + RW - 22 - Gfx.width(tr, tag, 0.65f), y + 6, 0.65f, accHi);
        cursor += 21;
        return click(RX, y, RW - 14, 18);
    }

    private boolean wideButton(String label, boolean primary) {
        boolean c = button(label, RX, cursor + 1, RW - 14, 18, primary);
        cursor += 24;
        return c;
    }

    private boolean confirmButton(String key, String label) {
        boolean armedNow = armed.containsKey(key) && System.currentTimeMillis() - armed.get(key) < 3000;
        if (wideButton(armedNow ? "Click again to confirm: " + label : label, armedNow)) return arm(key);
        return false;
    }

    /** First call arms the key; a second call within 3 seconds returns true. */
    private boolean arm(String key) {
        long now = System.currentTimeMillis();
        Long at = armed.get(key);
        if (at != null && now - at < 3000) { armed.remove(key); return true; }
        armed.put(key, now);
        return false;
    }

    private boolean button(String label, float x, float y, float w, float h, boolean primary) {
        int bid = id("b", label + "@" + Math.round(x) + "," + Math.round(y - cursor));
        float hv = lerp(bid, hover(x, y, w, h) ? 1f : 0f);
        if (primary) rect(x, y, w, h, h / 2, blend(acc, accHi, hv));
        else {
            rect(x, y, w, h, h / 2, AlertDesigns.fa(0xFFFFFF, 0.14f + 0.13f * hv));
            out(x, y, w, h, h / 2, AlertDesigns.fa(menu.accent, 0.2f + 0.35f * hv));
        }
        txtC(Gfx.fit(tr, label, w - 10, 0.8f, false).getString(), x + w / 2f, y + (h - 7) / 2f, 0.8f, primary ? INK : TXT);
        return click(x, y, w, h);
    }

    /** Collapsible group header; when it returns true, call groupEnd() after the group's rows. */
    private boolean groupBegin(String title, boolean defOpen) {
        String key = page + "/" + tab + "/" + scope + "/" + title;
        boolean open = groupOpen.computeIfAbsent(key, k -> defOpen);
        float k = lerp(key.hashCode(), open ? 1f : 0f, 14f);
        int y = cursor;
        float hv = lerp(key.hashCode() * 31, hover(RX, y, RW - 14, 18) ? 1f : 0f);
        rect(RX, y, RW - 14, 18, 6, AlertDesigns.fa(menu.accent, 0.12f + 0.1f * hv));
        Gfx.chevron(ctx, RX + 10, y + 9, open, f(accHi));
        txt(Text.literal(title).formatted(Formatting.BOLD), RX + 22, y + 5, 0.8f, TXT);
        if (click(RX, y, RW - 14, 18)) groupOpen.put(key, !open);
        cursor += 22;
        if (k < 0.01f) return false;
        float full = groupH.getOrDefault(key, 300f);
        float vis = full * k;
        if (k < 0.999f) ctx.enableScissor(CX, cursor, CX + CW, Math.round(cursor + vis));
        groups.push(new Object[]{key, cursor, clipBottom, k});
        clipBottom = Math.min(clipBottom, cursor + vis);
        return true;
    }

    private void groupEnd() {
        Object[] g = groups.pop();
        String key = (String) g[0];
        int start = (int) g[1];
        float k = (float) g[3];
        groupH.put(key, (float) (cursor - start));
        cursor = start + Math.round((cursor - start) * k) + 2;
        clipBottom = (float) g[2];
        if (k < 0.999f) ctx.disableScissor();
    }

    // ---------- shared world-spot rows ----------
    private void worldSpot(boolean set, double x, double y, double z, String dim, String what) {
        if (!set) {
            info("No spot set yet. Stand where you want the " + what + ", then press a button below.", WARN);
            return;
        }
        String d = dim.startsWith("minecraft:") ? dim.substring(10) : dim;
        boolean here = dim.equals(FollowAlert.dimension(MinecraftClient.getInstance()));
        info(String.format("Spot: %.1f, %.1f, %.1f in %s%s", x, y, z, d, here ? "" : " (you're in another dimension)"), here ? OK : WARN);
    }

    /** Six nudge buttons; returns the {dx, dy, dz} to add, or null. */
    private double[] nudges() {
        label("Nudge (quarter block)");
        String[] n = {"X −", "X +", "Y −", "Y +", "Z −", "Z +"};
        int b = buttonGrid(n, 6);
        if (b < 0) return null;
        double v = (b % 2 == 0 ? -0.25 : 0.25);
        return new double[]{b / 2 == 0 ? v : 0, b / 2 == 1 ? v : 0, b / 2 == 2 ? v : 0};
    }

    // ---------- text fields ----------
    private String fontField(String key, String value) {
        String v = field(key, "Font id", value, 80);
        Identifier fid = Identifier.tryParse(v.trim());
        info(fid == null ? "Type a resource-pack font id, like mypack:fancy" : "Using " + fid + " (falls back to Minecraft's font if your resource pack doesn't have it)", DIM);
        return v;
    }

    private String field(String key, String label, String value, int maxLen) {
        String fk = page + "/" + scope + "/" + key;
        int y = cursor;
        int fx = RX + 110, fw = RW - 14 - 110;
        txt(Gfx.fit(tr, label, 104, 0.85f, false), RX, y + 6, 0.85f, TXT);
        TextFieldWidget w = fields.get(fk);
        if (w == null) {
            w = new TextFieldWidget(tr, 0, 0, 100, 10, Text.literal(label));
            w.setMaxLength(maxLen);
            w.setDrawsBackground(false);
            w.setText(value);
            w.visible = false;
            fields.put(fk, w);
            this.addDrawableChild(w);
        } else if (!w.isFocused() && !w.getText().equals(value)) {
            w.setText(value);
        }
        float hv = lerp(fk.hashCode(), w.isFocused() ? 1f : (hover(fx, y + 2, fw, 16) ? 0.5f : 0f));
        rect(fx, y + 2, fw, 16, 5, AlertDesigns.fa(0x000000, 0.35f));
        out(fx, y + 2, fw, 16, 5, AlertDesigns.fa(menu.accent, 0.25f + 0.6f * hv));
        boolean visible = y + 2 >= CY && y + 18 <= CY + CH && y + 18 <= clipBottom;
        if (visible) fieldBoxes.put(fk, new float[]{fx + 5, y + 6, fw - 10, 10});
        cursor += 22;
        return w.getText();
    }

    private void renderFields(int mouseX, int mouseY, float delta, boolean allowed) {
        for (Map.Entry<String, TextFieldWidget> e : fields.entrySet()) {
            TextFieldWidget w = e.getValue();
            float[] b = fieldBoxes.get(e.getKey());
            boolean show = allowed && b != null;
            if (!show) {
                if (w.visible) { w.visible = false; if (w.isFocused()) { w.setFocused(false); this.setFocused(null); } }
                continue;
            }
            w.visible = true;
            float pop = ps;   // the panel is unscaled by the open animation once fully open
            w.setX(Math.round(panelX + b[0] * pop));
            w.setY(Math.round(panelY + b[1] * pop));
            w.setWidth(Math.max(10, Math.round(b[2] * pop)));
            w.render(ctx, mouseX, mouseY, delta);
        }
    }

    private boolean overField(float mx, float my) {
        for (TextFieldWidget w : fields.values()) {
            if (w.visible && Gfx.in(mx, my, w.getX() - 4, w.getY() - 4, w.getWidth() + 8, w.getHeight() + 8)) return true;
        }
        return false;
    }

    private void unfocusFields() {
        boolean any = false;
        for (TextFieldWidget w : fields.values()) if (w.isFocused()) { w.setFocused(false); any = true; }
        if (any) this.setFocused(null);
    }

    private boolean anyFieldFocused() {
        for (TextFieldWidget w : fields.values()) if (w.visible && w.isFocused()) return true;
        return false;
    }

    private void hideAllFields() {
        for (TextFieldWidget w : fields.values()) {
            if (w.isFocused()) w.setFocused(false);
            w.visible = false;
        }
        this.setFocused(null);
    }

    // ---------- drawing helpers (apply the current fade) ----------
    private int f(int argb) {
        int a = Math.round((argb >>> 24) * Gfx.clamp(A, 0f, 1f));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    private void rect(float x, float y, float w, float h, float r, int argb) {
        if ((f(argb) >>> 24) == 0) return;
        Gfx.roundRect(ctx, Math.round(x), Math.round(y), Math.round(w), Math.round(h), Math.round(r), f(argb));
    }

    private void out(float x, float y, float w, float h, float r, int argb) {
        if ((f(argb) >>> 24) == 0) return;
        Gfx.outline(ctx, Math.round(x), Math.round(y), Math.round(w), Math.round(h), Math.round(r), f(argb));
    }

    private void fill(float x1, float y1, float x2, float y2, int argb) {
        if ((f(argb) >>> 24) == 0) return;
        ctx.fill(Math.round(x1), Math.round(y1), Math.round(x2), Math.round(y2), f(argb));
    }

    private void txt(Text t, float x, float y, float sc, int argb) {
        int c = f(argb);
        if ((c >>> 24) < 8) return;   // nearly invisible text can render fully opaque, so skip it
        Gfx.text(ctx, tr, t, x, y, sc, c);
    }

    private void txt(String s, float x, float y, float sc, int argb) {
        txt(Text.literal(s), x, y, sc, argb);
    }

    private void txtC(String s, float cx, float y, float sc, int argb) {
        txt(s, cx - Gfx.width(tr, s, sc) / 2f, y, sc, argb);
    }

    private void drawFlash() {
        long since = System.currentTimeMillis() - msgAt;
        if (msg == null || since > 2600) return;
        float a = since < 150 ? since / 150f : (since > 2100 ? 1f - (since - 2100) / 500f : 1f);
        float w = Gfx.width(tr, msg, 0.78f) + 20;
        float x = CX + CW / 2f - w / 2f, y = PH - 26;
        float old = A;
        A = old * a;
        rect(x, y, w, 16, 8, 0xEE1A1030);
        out(x, y, w, 16, 8, acc);
        txtC(msg, CX + CW / 2f, y + 5, 0.78f, accHi);
        A = old;
    }

    // ---------- animation helpers ----------
    private float lerp(int key, float target) {
        return lerp(key, target, 14f);
    }

    private float lerp(int key, float target, float rate) {
        float sp = menu.animSpeed <= 0.01f ? 1000f : menu.animSpeed;
        float v = lerps.getOrDefault(key, target);
        v += (target - v) * Math.min(1f, dt * rate * sp);
        if (Math.abs(target - v) < 0.002f) v = target;
        lerps.put(key, v);
        return v;
    }

    private float lerpTo(float v, float target, float rate) {
        float sp = menu.animSpeed <= 0.01f ? 1000f : menu.animSpeed;
        v += (target - v) * Math.min(1f, dt * rate * sp);
        return Math.abs(target - v) < 0.05f ? target : v;
    }

    private static float ease(float t) {
        t = Gfx.clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    /** Mixes two ARGB colours (alpha included). */
    private static int blend(int a, int b, float t) {
        t = Gfx.clamp(t, 0f, 1f);
        int aa = a >>> 24, ba = b >>> 24;
        int al = Math.round(aa + (ba - aa) * t);
        return (al << 24) | AlertDesigns.mix(a & 0xFFFFFF, b & 0xFFFFFF, t);
    }

    private static String pct(float v) {
        return Math.round(v * 100) + "%";
    }

    private static String f1(float v) {
        return String.format("%.1f", v);
    }

    // ---------- input helpers (panel coordinates) ----------
    private boolean inClip() {
        return !clipOn || (Gfx.in(lmx, lmy, CX, CY, CW, CH) && lmy < clipBottom);
    }

    private boolean hover(float x, float y, float w, float h) {
        return !closing && ddId == 0 && inClip() && Gfx.in(lmx, lmy, x, y, w, h);
    }

    private boolean click(float x, float y, float w, float h) {
        return pressedPanel && ddId == 0 && inClip() && Gfx.in(lmx, lmy, x, y, w, h);
    }

    // ---------- icons ----------
    static final String[] NOTE = {
            "......OOOOO",
            "....OOOOOOO",
            "..OOOOOOO.O",
            "..OOOOO...O",
            "..OO......O",
            "..O.......O",
            "..O.......O",
            "..O.....OOO",
            "..O....OOOO",
            "OOO....OOOO",
            "OOOO....OO.",
            "OOOO.......",
            ".OO........"};

    private static final String[] CROWN_ICON = {
            "O....O....O",
            "OO..OOO..OO",
            "OOOOOOOOOOO",
            "OOOOOOOOOOO",
            ".OOOOOOOOO.",
            ".OOOOOOOOO.",
            "...........",
            ".OOOOOOOOO."};
}

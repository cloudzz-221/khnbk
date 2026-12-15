package com.nowplaying;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Cloudzz-Spotify: independent systems (Spotify player, TikFinity follow alerts, 3D lyrics, custom text)
 * configured from one menu (J). Lyrics only read Spotify's state; nothing depends on the alerts.
 */
public class NowPlayingClient implements ClientModInitializer {
    public static final StreamSettings STREAM = new StreamSettings();
    public static final MenuSettings MENU = new MenuSettings();

    // Spotify player
    public static final SpotifyService SPOTIFY = new SpotifyService();
    public static final Settings SETTINGS = new Settings();
    public static final ArtCache ART = new ArtCache();
    public static final PlayerUi UI = new PlayerUi(SPOTIFY, SETTINGS, ART);

    // follow alerts
    public static final FollowSettings FOLLOW_SETTINGS = new FollowSettings();
    public static final TikFinityClient TIKFINITY = new TikFinityClient(FOLLOW_SETTINGS);
    public static final FollowAlert FOLLOW_ALERT = new FollowAlert(TIKFINITY, FOLLOW_SETTINGS, ART);

    // lyrics
    public static final LyricsSettings LYRICS_SETTINGS = new LyricsSettings();
    public static final LyricsService LYRICS = new LyricsService(LYRICS_SETTINGS);
    public static final LyricsRenderer LYRICS_RENDERER = new LyricsRenderer(LYRICS_SETTINGS, LYRICS, SPOTIFY);

    // custom on-screen text
    public static final TextDisplays TEXTS = new TextDisplays();

    public static KeyBinding loginKey, settingsKey, mouseKey;

    /** GLFW key code a keybinding is currently set to, or -1 if it is not a keyboard key. */
    public static int keyCode(KeyBinding kb) {
        try {
            InputUtil.Key k = InputUtil.fromTranslationKey(kb.getBoundKeyTranslationKey());
            if (k.getCategory() == InputUtil.Type.KEYSYM) return k.getCode();
        } catch (Exception ignored) {}
        return -1;
    }

    @Override
    public void onInitializeClient() {
        STREAM.load();
        SETTINGS.load();
        FOLLOW_SETTINGS.load();
        LYRICS_SETTINGS.load();
        TEXTS.load();
        MENU.load();
        SPOTIFY.start();
        TIKFINITY.start();

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("nowplaying", "main"));
        loginKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.nowplaying.login", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
        settingsKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.nowplaying.settings", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, category));
        mouseKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.nowplaying.mouse", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (loginKey.wasPressed()) SPOTIFY.login();
            while (settingsKey.wasPressed()) {
                if (client.currentScreen == null && client.player != null) client.setScreen(ConfigScreen.open());
            }
            while (mouseKey.wasPressed()) {
                if (client.currentScreen == null && client.player != null) client.setScreen(new NowPlayingScreen(UI, SETTINGS, SPOTIFY));
            }
            FOLLOW_ALERT.tick(client);
            LYRICS.tick(SPOTIFY);
            // a quicker position check keeps lyrics in step after seeking; otherwise stay gentle on Spotify's API
            SPOTIFY.pollMs = LYRICS_SETTINGS.visibleNow() && LYRICS.status == LyricsService.Status.SYNCED ? 2000 : 3000;
        });

        WorldRenderEvents.BEFORE_ENTITIES.register(LYRICS_RENDERER::render);
        WorldRenderEvents.BEFORE_ENTITIES.register(FOLLOW_ALERT::renderWorld);

        HudElementRegistry.attachElementAfter(
                VanillaHudElements.MISC_OVERLAYS,
                Identifier.of("nowplaying", "hud"),
                (ctx, tickCounter) -> {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    if (mc.options.hudHidden) return;
                    // while mouse mode is open it draws the player itself
                    if (mc.currentScreen instanceof NowPlayingScreen) return;
                    if (UI.expanded) UI.expanded = false;   // collapse smoothly after closing mouse mode
                    UI.render(ctx, mc, -9999f, -9999f, false);
                });

        // custom texts, above the music player and below follow alerts
        HudElementRegistry.attachElementAfter(
                Identifier.of("nowplaying", "hud"),
                Identifier.of("nowplaying", "custom_text"),
                (ctx, tickCounter) -> {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    if (mc.options.hudHidden) return;
                    TEXTS.renderHud(ctx, mc);
                });

        // follow alerts, drawn above everything else
        HudElementRegistry.attachElementAfter(
                Identifier.of("nowplaying", "custom_text"),
                Identifier.of("nowplaying", "follow_alert"),
                (ctx, tickCounter) -> {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    if (mc.options.hudHidden) return;
                    FOLLOW_ALERT.renderHud(ctx, mc);
                });

        // lyrics debug readout
        HudElementRegistry.attachElementAfter(
                Identifier.of("nowplaying", "follow_alert"),
                Identifier.of("nowplaying", "lyrics_debug"),
                (ctx, tickCounter) -> {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    if (!LYRICS_SETTINGS.debug || mc.options.hudHidden) return;
                    String[] lines = {
                            "Cloudzz-Spotify lyrics debug",
                            "provider: " + LyricsService.PROVIDER + "   status: " + LYRICS.status,
                            LYRICS.message,
                            "song: " + (SPOTIFY.title == null ? "-" : SPOTIFY.title) + "   playing: " + SPOTIFY.playing
                                    + "   poll: " + SPOTIFY.pollMs + "ms   offset: " + LYRICS_SETTINGS.offsetMs + "ms",
                            LYRICS_RENDERER.debugLine,
                            "stream mode: " + STREAM.enabled + "   hide all: " + STREAM.hideAll};
                    for (int i = 0; i < lines.length; i++) {
                        ctx.fill(2, 2 + i * 10, 4 + mc.textRenderer.getWidth(lines[i]), 12 + i * 10, 0x90000000);
                        ctx.drawText(mc.textRenderer, lines[i], 3, 3 + i * 10, 0xFFE9D5FF, false);
                    }
                });
    }
}

# Cloudzz-Spotify (Fabric, Minecraft 1.21.11)

A stream toolkit mod with four systems, all set up from one menu (J):
- **Music Player**: translucent Spotify player with album art, progress, previous / play-pause / next,
  plus a dropdown with your real queue and Spotify search.
- **3D Lyrics**: synced lyrics (LRCLIB) floating in your world, with 12 built-in looks and your own presets.
- **Follow Alerts**: real TikTok LIVE follower alerts from TikFinity, in four designs
  (Cloudzz Purple, Overworld, Nether, The End) plus Random Dimension mode.
- **Custom Text**: your own on-screen text in Minecraft's font (welcome message, socials, goals...).

## Install / update
1. Upload this whole folder to your GitHub repo (it replaces `.github/workflows/main.yml`, `build.gradle`,
   `gradle.properties`, `README.md` and the `src` folder).
2. GitHub builds it automatically (Actions tab > "Build Cloudzz-Spotify"). Download the `cloudzz-spotify-jar` artifact.
3. In `.minecraft/mods`, **delete the old `nowplaying-1.0.0.jar`** and put in `cloudzz-spotify-2.0.0.jar`.
   Keep Fabric API in the mods folder. Your old settings carry over (same config files).

## Keys (rebind under Options > Controls > Key Binds > "Cloudzz-Spotify")
- **J**: open the menu (J again or Esc closes it)
- **K**: connect Spotify (opens your browser once)
- **H**: player mouse mode: click the buttons, open queue/search, drag and resize the player

## The J menu
A left rail with six sections, tabs along the top, and smooth fades/slides everywhere. Every change applies
live (the game stays visible behind the menu) and is saved when you close it. Sliders and colours show a
small ↺ to reset just that setting.

| Section | Tabs |
|---|---|
| Music Player | Player, Appearance (6 looks, accent, background, title colour, transparency, size, album-art size, text size), Layout (quick positions), Account |
| 3D Lyrics | Presets, General, Placement, Text, Effects, Karaoke, Timing, Advanced |
| Follow Alerts | Designs, Placement, Look, Text, Profile, Particles, Animation, Queue & Sound, Presets |
| Custom Text | Texts, Content, Style, Position |
| Appearance | Menu (accent, opacity, animation speed, size), Stream Mode, Stream Values |
| General | Connections (Spotify, TikFinity host/port), Keys & Info, Backup, Reset |

## 3D lyrics
- **12 built-in presets**: Cloudzz Purple, Clean Minimal, Neon Cyber, Karaoke, Minecraft Classic, End Crystal,
  Retro Music Player, Glass Hologram, Sunset Vinyl, Aurora, Nether Flame, Ocean Echo. Built-ins are rebuilt from
  code every time, so they can never be overwritten.
- **Your presets**: save the current look, rename, duplicate, update ("Save changes"), delete (click twice),
  export to / import from the clipboard.
- **Placement**: "In front of me" (each line appears where you look and stays put) or **Fixed world spot**
  (press "Place in front of me" / "Place where I'm looking", nudge it a quarter block at a time, rotate it,
  choose how far away it's visible). Face-the-player or fixed rotation, overall scale.
- **Style**: font (Minecraft / Uniform / resource-pack font id), size, line width, text / accent / upcoming
  colours, opacity, bold, uppercase, outline, shadow, alignment, letter and line spacing, glow + glow colour,
  backgrounds (Panel, Glass, Pixel frame, Scanlines), decorations (music notes, crystals, pixel brackets,
  hologram lines, cyber corners, sparkles, embers), animations (Pop, Fade, Typewriter, Smooth Reveal, Wave, Static).
- **Normal and Karaoke modes**. Karaoke follows each word only when LRCLIB has word timing for the song;
  otherwise it highlights whole lines. Word timing is never invented.
- Show/hide current, upcoming and previous lines; sync offset; instrumental countdown.

## Follow alerts
- Wording is always **USERNAME / HAS JOINED / CLOUDZZ COMMUNITY**.
- **Random Dimension** picks Overworld, Nether or The End for each new follower (never Cloudzz Purple) and keeps
  it for that whole alert; **Avoid repeats** stops the same one twice in a row.
- **Placement**: on screen (9 snap positions + drag anywhere, distance from the edges, size, opacity, width,
  height) or **at a spot in the world** (place in front of you / where you look, nudge, rotate or face you,
  extra height, size, visible distance, live preview while the menu is open).
- **Look** per design: main / accent / background / border / glow colours, background on/off + opacity,
  border thickness + opacity, corner roundness, glow, shadow, crown, dimension decorations + strength.
- **Text**: font, username colour (per design) / size / alignment / shadow / outline, community colour
  (per design) / size / alignment, line spacing, text opacity.
- **Profile picture**: show/hide, size, circle / rounded / square, border + colour.
- **Particles** per design: on/off, colour, brightness, amount, speed, lifetime.
- **Animation & timing**: fade in, fade out, subtle scale, pixel dissolve, glow pulse, subtle float, instant
  (they combine; nothing slides), fade-in / on-screen / fade-out times, delay, cross-fade, particle time, cooldown.
- **Queue**: Replace immediately / Queue notifications / Show latest, max waiting, gap between alerts. Optional sound
  (4 choices + pitch).
- **Presets**: 4 built-in looks + your own (save, rename, duplicate, update, delete, clipboard import/export).
- **Test alert** plays locally with a sample name. It never sends or fakes a TikTok event and doesn't touch
  the TikFinity connection.

## Custom text
Unlimited texts. Each has a name, any number of lines (`*stars*` around words use the accent colour), 6 style
presets, font, size, bold, colours, opacity, outline, shadow, glow, letter/line spacing, alignment, wrap width,
background panel (Rounded, Glass, Pixel frame, Banner), animation (Static, Fade in, Typing, Floating, Glow pulse),
X/Y, scale, rotation, snap positions, and a drag editor (move by dragging, resize by the corner).

## Backup
General > Backup saves everything (player, lyrics + presets, alerts + presets, texts, Stream Mode, menu) to
`config/cloudzz-spotify-backup.json` or the clipboard, and loads it back. It never includes your Spotify login.

## Testing status (honest)
What **was** checked before shipping, without Minecraft:
- All Java code compiles against stand-in versions of the Minecraft/Fabric classes it uses, and every file
  passes a syntax check. The stand-ins are hand-written, so this does **not** prove it compiles against the
  real game; the GitHub build is the real compile check.
- Unit tests pass: lyric parsing and timing (31), the alert queue / Random Dimension / Avoid repeats (26),
  custom-text `*accent*` markup and word wrap (13).
- The real menu code, alert designs, alert animation and lyric presets were rendered to images through a
  simple software stand-in for Minecraft's drawing (approximate font), and the layouts were inspected.

What has **not** been tested (needs you in game):
- Anything inside real Minecraft: the in-world drawing of lyrics and world-placed alerts (shapes are drawn as
  quads, and depth sorting against the world is unverified), sounds, text boxes, scissor clipping and the
  look with Minecraft's real font.
- A live TikFinity connection and real follow events with this version, and the Spotify connection.

Known limits: profile pictures aren't drawn on alerts placed in the world (the design's icon is used);
background blur isn't available; alert sound volume follows your Minecraft master volume.

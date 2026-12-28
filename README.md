# Nova Premium

**Nova Premium** is the successor of **zNova** (v2.2.1, Minecraft `1.21.11`, Fabric Loader
`0.20+`, Yarn mappings, Java 21 target / JDK 25 runtime). It is a client-side Fabric
quality-of-life and visual utility mod built around a clean, dark, matte-glass modern PvP
ClickGUI with soft-rounded SDF geometry, gold marble veins and the **Nova Gold** theme.

- Mod id: `novapremium`
- Package: `dev.novapremium`
- Config: `config/nova-premium.json` (accounts: `config/nova-premium/accounts.json`)
- Jar: `nova-premium-<version>.jar`

> **Disclaimer:** Nova Premium is a quality-of-life and visual utility mod intended for
> singleplayer and normal PvP play. It is **not** a cheat client: there is no reach, aimbot
> or movement exploit, and every helper only adjusts your own client input and sends normal
> vanilla packets.

Current version: **v2.10.0**.

## UI

- **Home screen** — the vanilla panorama is replaced with the branded deep, gridded backdrop.
  The Nova Premium mark is centred above the action buttons (Singleplayer, Multiplayer,
  Realms, Options, Quit), which keep their vanilla widgets, input, focus and narration and
  only get the rounded glass styling. The subtitle reads `Nova Premium`. A
  `Nova Premium Mods` button in the top-right corner opens the ClickGUI directly, and the
  ClickGUI keybind does the same from the title screen; no world is required.
- **Startup screen** — `SplashOverlayMixin` paints a deep gradient with a faint grid, the
  centred Nova Premium logo, the `Nova Premium` subtitle and a rounded, anti-aliased
  progress bar whose fill eases towards the real loader value instead of stepping.
- **Bottom-right menu plate** — while any screen is open, `ScreenBrandingMixin` draws the
  crisp `logo.png` icon next to a `Nova Premium` label and the current version in the
  bottom-right corner. It is painted at the tail of `Screen.renderWithTooltip`, so it sits
  above the screen's own widgets and tooltips, and appears on the title screen, server list,
  pause menu, inventory and most other menus. The ClickGUI and Account Manager paint their
  own footer branding inside their modals, so they opt out of the corner plate.
- **Menu HUD hiding** — all active HUD overlays (FPS, CPS, Keystrokes, Watermark, ArrayList,
  and the rest) are suppressed whenever `currentScreen != null`, so menus are never crowded
  by live readouts. The HUD editor is the one exception: it paints every element itself at
  its real position, so layouts can still be edited.

### ClickGUI (`Right Shift`)

A centered, soft-rounded modern PvP window, painted exclusively through `SdfRenderer`
(anti-aliased sub-pixel edges at every GUI scale):

- **Window & background** — the main modal is a centered rounded plate (`cornerRadius =
  15.0f`) filled with deep obsidian charcoal (`#E60D0D10`). Layered organic marble veins in
  the active theme's primary/secondary colours (Nova Gold by default, 18–28 alpha) meander
  across the plate and are clipped strictly inside its rounded SDF bounds. A crisp `1.0f`
  SDF ring in the theme accent (muted gold `#40E5B84B` with Nova Gold) frames the modal.
- **Header** — on the left, the linear-filtered `logo.png` icon next to the bold
  `Nova Premium` wordmark. In the center, a dark-translucent rounded search pill
  (`cornerRadius = 10.0f`, `1.0f` border) with a drawn vector magnifying glass and the
  placeholder `Search every module...`. On the right, a clean rounded `HUD` button opens
  `HudEditorScreen` (it is dimmed on the title screen, where there is no world to edit).
- **Category sidebar** — separated from the content area by a subtle `1px` vertical divider
  and introduced by the small uppercase `MODULES` group label in muted grey (`#6E6E78`).
  Categories: **Overlay, Visual, Utility, Performance, Cosmetics, Combat, Movement, Client**.
  **Combat** hosts the Gear Highlight, TargetHUD and Combat Indicator PvP helpers, and
  **Movement** hosts Toggle Sneak, No Jump Delay and Sprint Reset Helper. The active
  category pill has a soft dark-gold/accent fill, a crisp
  `2px` vertical accent bar on its left edge, a bold white label and a right-aligned rounded
  count badge. There are no ASCII or letter placeholder icons: the sidebar is clean text-only
  alignment.
- **Content header** — the category title (or `Search`), a muted module count and, on the
  top-right, a segmented `All | On` pill filter that switches between every module in the
  category and only the modules that are currently enabled.
- **Module cards** — a 2-column scrollable grid of rounded cards (`cornerRadius = 10.0f`,
  dark translucent fill `#16161B` at ~85% opacity, `1.0f` border `#282830` that brightens
  smoothly towards the theme accent on hover). Each card contains only the module name, a
  muted grey description of at most two wrapped lines and an animated pill toggle on the
  right: off is a dark grey `#2A2A32` track with a muted grey knob, on is a warm gold/theme
  accent with a bright cream knob. **Left-click** anywhere on a card (or the pill) toggles the
  module; **right-click** slides smoothly into the module's settings view.
- **Settings view** — opens with an animated slide, a rounded `Back` pill with a drawn
  chevron, the module name, its category pill and description, then the settings rows: the
  universal keybind chip, pill toggles, draggable gradient sliders, mode chips and
  four-channel RGBA colour pickers (2D saturation/brightness square, hue bar, alpha ramp).
  Configuration-only cards such as `Theme` and `ClickGUI` have no toggle and open their
  settings on left-click too.
- **Scrollbar & footer** — the mouse wheel eases the grid offset, a strict scissor keeps cards
  inside the viewport, and a slim accent scrollbar appears only while the list overflows. The
  footer shows `Nova Premium v<version>` and the input hints.
- **HUD editor** — `HUD` in the header (or a ClickGUI hotkey) opens the layout screen. Every
  HUD element, including the ArrayList, is drawn at its real position (switched-off ones as
  grey ghosts), can be dragged, and snaps to the screen edges, the centre line and the edges
  of other elements, with accent guide lines. Clicking an element opens a style bar that
  toggles its label and background and jumps to its full label-text and colour settings;
  right-clicking any element switches it on or off. `Reset` restores the tidy default column,
  `Done`/`Escape` returns to the game.

### Theme (`Liquid Glass` default, with Liquid Gold, Liquid Silver and Diamond materials)

The client ships a full wallpaper and frosted-glass theme system. `ThemeModule` is always
active and kept out of the HUD ArrayList; `Theme` is the pure read side used by every render
surface (ClickGUI, main menu, startup screen, HUD editor, HUD plates and corner branding).
Every built-in preset bundles a procedural HD wallpaper, primary and secondary accents and a
theme-tinted dark glass veil:

| Preset | Wallpaper | Primary | Secondary | Window Tint |
| --- | --- | --- | --- | --- |
| **Nova Gold** (default) | `obsidian_gold` | `#FFE5B84B` | `#FFC69320` | `#B80D0C0A` |
| Crimson Eclipse | `crimson_smoke` | `#FFFF3B5C` | `#FFB81D3A` | `#BA11090B` |
| Arctic Zero | `arctic_frost` | `#FF38BDF8` | `#FF0284C7` | `#B8080D14` |
| Amethyst Void | `amethyst_nebula` | `#FFA855F7` | `#FF6D28D9` | `#B80D0914` |
| Emerald Venom | `emerald_aurora` | `#FF10B981` | `#FF047857` | `#B808100C` |
| Cyber Carbon | `cyber_carbon` | `#FF22D3EE` | `#FF0EA5E9` | `#B5090D10` |
| Sakura Dusk | `sakura_dusk` | `#FFF472B6` | `#FFDB2777` | `#B8120A0F` |
| Phantom Noir | `pure_matte` | `#FFF4F4F5` | `#FF71717A` | `#D809090B` |
| Custom | current wallpaper | current primary | current secondary | current tint |

The eight built-in wallpapers (`util/WallpaperGenerator.java`) are 1024×640 procedural
images generated once in memory at startup on a background warm-up thread: nero-portoro
obsidian with metallic gold veins, crimson smoke, arctic aurora frost, amethyst nebula,
emerald aurora, diagonal woven carbon fibre, sakura dusk and a pure matte studio vignette.
Custom wallpapers are ordinary `.png` / `.jpg` / `.jpeg` files placed in
`config/nova-premium/themes/` (created on first start). The folder is scanned at startup,
whenever the Theme settings page opens and whenever **Refresh Custom Wallpapers** is clicked,
so new images become selectable without restarting.

`ThemeTextureManager` registers every wallpaper and rounded preview as a
`NativeImageBackedTexture` with a `GlSampler` using `FilterMode.LINEAR` for minification and
magnification. To clip wallpapers to the 15px rounded ClickGUI silhouette without any square
corner bleed, the active wallpaper is aspect-filled into an off-screen 2x image and
alpha-masked by the exact rounded-box signed distance field before it is uploaded; the GPU
then scales that masked texture down with linear filtering.

Theme settings, in ClickGUI order:

- **Visual swatch grid** — nine cards (the eight presets plus Custom). Each card shows a
  miniature rounded preview of the preset's real wallpaper with its dark glass tint, a 1.0f
  accent border (highlighted with a soft glow pulse when selected), the preset name and the
  primary/secondary colour dots. Clicking a card applies wallpaper, colours and tint at once
  and saves the config.
- **Wallpaper** — cycles through the built-in wallpapers plus every custom file found.
- **Refresh Custom Wallpapers** — rescans `config/nova-premium/themes/` and reports how many
  custom wallpapers were found.
- **Wallpaper Opacity** — 0%–100% (default 85%), how strongly the wallpaper shows through.
- **Glass Blur / Dim** — 0%–100% (default 55%), depth of the dark glass veil over the image.
- **Accent Flow** — `Static`, `Gradient`, `Breathing` (sine brightness pulse) or
  `Liquid Shift` (primary and secondary slide through each other over time).
- **Primary Color** / **Secondary Color** — four-channel RGBA pickers.

Editing either colour or picking a wallpaper that does not belong to the active preset
switches the selector to `Custom` automatically. `Theme` exposes the complete token set:
`primary()`, `secondary()` (live animated), `windowTint()`, `cardBg()`, `cardHoverBg()`,
`sidebarBg()`, `border()`, `accentBorder()`, `glow()` and `accentTextColor()` (dark
`#0D0D10` on bright accents such as Nova Gold and Phantom Noir, white `#FFFFFF` on darker
accents such as Crimson Eclipse and Amethyst Void). The custom alpha channel is authoritative:
every translucent accent scales by it instead of replacing it. Legacy configs that stored
`Primary`, `Secondary`, `Gradient` or the old preset names are migrated when they are read.

## Multiplayer featured server

`MultiplayerScreenMixin` pins a featured entry named **Maceful** (`maceful.net`) as the first
row of the multiplayer server list. It is a real `ServerInfo`/`ServerEntry`, so it pings,
shows its MOTD, player count and latency, participates in narration and connects through the
normal `ConnectScreen` path. An existing `maceful.net` entry is reused and deduplicated rather
than duplicated, and the list is only reordered in memory when the screen opens.

`ServerEntryMixin` paints a subtle accent plate behind the row plus a rounded, gradient `Ad`
badge over the server icon. Hovering the badge shows the tooltip
`Contact @49tb on Discord to rent your own`. `ServerListMixin` and `EntryListWidgetMixin`
reserve index 0, and `updateButtonActivationStates` disables Edit/Delete while the featured row
is selected, so the ad can be neither deleted nor moved out of the top slot; every other
server still reorders normally.

## Rendering

Rounded UI geometry on the two menu surfaces — the title screen and the ClickGUI — is drawn
by a custom GLSL signed-distance-field shader (`assets/novapremium/shaders/core/
sdf_rounded_rect.vsh` / `.fsh`). Each shape is submitted as one quad through a custom
`RenderPipeline` (`SdfRenderer`), and the fragment shader evaluates the exact rounded-box
distance in float coordinates, then uses `fwidth`/`smoothstep` for a one-pixel analytic
coverage ramp. The quad is expanded by 1.5 px so the feather also shades pixel centres just
outside the silhouette; without that, the outer half of the ramp would be clipped by the
quad and the edge would fall back to a hard pixel boundary. There are no integer-snapped
`fill()` rectangles, stepped corner loops or vanilla button plates on the action rows or
any ClickGUI control: cards, buttons, borders, chips, toggle tracks, glows, marble vein
capsules and gradient slider pills all get sub-pixel edges at every GUI scale. The only
plain `fill()` uses on those surfaces are the full-screen modal dim and the colour-picker's
hue/alpha ramps and saturation veil; the small language/accessibility icon buttons on the
main menu are 20×20 icon sprites rather than rounded action plates and keep their vanilla
icon renderer. Borders are the same
SDF evaluated as a ring (`abs(d - inset) - thickness`) instead of a second scaled rectangle,
so their thickness stays constant around every arc.

The SDF data travels in the existing GUI vertex format: `UV0` carries the quad-local
position, `UV1` the unscaled pixel size, `UV2` the corner radius and border thickness, and
`Color` the tint. This keeps the renderer to one pipeline, one texture-less draw state and
no per-shape uniforms; the pipeline declares only the engine's standard `DynamicTransforms`
and `Projection` uniform buffers. Because `Color` is interpolated across the quad, a
horizontal gradient needs no second pipeline: the same draw covers gradient fills, gradient
borders (used by the themed panel rim, cards and search field) and gradient toggle tracks.
Scissor state is mirrored from `DrawContext.enableScissor` / `disableScissor` by
`DrawContextMixin` and forwarded as the `ScreenRect` scissor area, so SDF geometry is clipped
exactly like vanilla geometry, including nested and disjoint scissors. Wallpapers are not
clipped with a scissor: `ThemeTextureManager` pre-masks each aspect-filled wallpaper with the
rounded-box SDF at 2x resolution (one-pixel analytic feather) before uploading it as a
linear-filtered texture, so the wallpaper texture itself carries transparent rounded corners
and can never bleed outside the modal silhouette. The sidebar and the content layers are
separated by a scissor at the divider, and swatch previews reuse the same masked-texture
path with the preview radius.

Outside those screens (the splash overlay, the in-game HUD and every menu surface other
than the title screen and ClickGUI), `RenderUtils` keeps its CPU coverage rasteriser: each
rounded corner is cut into horizontal bands on a quarter-pixel grid with alpha equal to real
coverage. That path is used by those surfaces regardless of the SDF pass and needs no
shader, framebuffer or MSAA setting. The gradient-border helper falls back to the midpoint
colour there, which only affects those CPU surfaces; the corner plate follows the same
dispatch, so it is SDF-crisp on the title screen and ClickGUI and CPU-anti-aliased elsewhere.

Main-menu button hover is sampled from the live cursor through `isMouseOver(mouseX, mouseY)`
on every render frame and applied immediately — no tick timer, no sine pulse and no
one-frame trailing glow. Card hover highlights and toggle switches animate their knob and
fill when their state changes, so a click gives visible feedback.

The Nova Premium mark (`assets/novapremium/textures/logo.png`, the trimmed transparent PNG)
is registered as a raw texture whose `GlSampler` uses `FilterMode.LINEAR` for both
minification and magnification, so it never shows nearest-neighbour stair steps at any GUI
scale. `Logo` draws it through the GUI pipeline; the ClickGUI header, watermark, home screen,
startup screen and corner plate all reuse the same texture and helper.

## Modules (43)

**Overlay (17)** — Watermark, ArrayList, PvP Supplies (totem, crystal, anchor, glowstone,
golden apple, XP bottle and wind charge counter with a pulsing low totem alert), FPS, CPS,
Coordinates, Keystrokes, Armor Status, Item Cooldowns (live bars for Ender Pearls, Wind
Charges, Chorus Fruit, your disabled shield and an enemy axe stun), Armor Durability
(equipped pieces with numeric durability, percentage and a pulsing red warning below 20%),
Ping, Speed, Time, Direction, Memory, Entity Count,
Player Status.

**Visual (6)** — Fullbright (Night Vision + gamma slider), Zoom (smooth FOV with
magnification), Custom Crosshair (cross/dot styles, distance-based RGBA colouring, hides the
vanilla crosshair through `InGameHudMixin`), Trajectory Predictor (smooth anti-aliased arc
and landing marker for held or drawn Ender Pearls, Wind Charges, Arrows and Splash
Potions), Glint Refinement (glint speed and strength),
Show Own Nametag.

**Utility (4)** — AutoMiner, AutoWalk (Sprint toggle), AutoJump, AutoSprint.

**Performance (5)** — Entity Distance, Particles, View Distance, Simulation Distance and
Biome Blend. Each drives a vanilla option and restores the player's own value on disable or
disconnect.

**Cosmetics (1)** — Before Name Icon: draws the Nova Premium badge before your name in chat,
the tab list and your nametag.

**Combat (5)** — Gear Highlight (highlights the best armour, weapon and tool in the
inventory and in any open container), TargetHUD (animated frosted-glass combat card for the
player or entity you fight, with rounded skin face, win/lose badge, health and absorption
bars, delayed damage ghost bar, armour and distance) and Combat Indicator (shield stun
countdown pill from your own item cooldown or an axe hit on a blocking player, plus a mace
fall distance pill with a READY highlight), Totem Pop Counter (per-player totem pop counts
from entity status 35, clean pop notifications and a remaining-totem HUD card) and Mace
Smash Indicator (crosshair pill with live fall distance, predicted smash damage and
multiplier, with a pulsing LETHAL highlight).

**Movement (3)** — Toggle Sneak (sneak-key toggle with menu persistence, automatic
flight/vehicle disable and a themed `Sneaking` HUD pill), No Jump Delay (clears the 10-tick
vanilla jump cooldown while grounded so held jump hops again immediately) and Sprint Reset
Helper (`Smart W-Tap` forward input reset for 1–3 ticks or a `Visual Cue` crosshair `RESET`
pulse, with a 150–600 ms minimum delay and players-only filter).

**Client (2)** — Theme (Nova Gold default, six presets, custom primary/secondary RGBA,
gradient mode) and ClickGUI (the rebindable `Right Shift` hotkey).

Every gameplay and HUD module has a universal keybind (click the chip, press a key;
`ESC`/`DELETE` clears). The top search bar filters globally across all module categories and
works together with the `All | On` filter.

### CPS

`MouseMixin` hooks the GLFW mouse-button callback (`Mouse.onMouseButton`) and passes every
physical press to `ClickTracker`, which keeps a one-second queue of `System.currentTimeMillis()`
timestamps per button. CPS is the queue length, so drag clicking, butterfly clicking and
20 + CPS bursts are reported exactly; the old once-per-tick `attackKey.isPressed()` edge
detection (which could only ever see about 20 presses per second) is gone. Presses are
ignored while a screen is open or no world is loaded.

### Keystrokes

The movement boxes read the live key bindings (`options.forwardKey`, `leftKey`, `backKey`,
`rightKey`) and draw `getBoundKeyLocalizedText()`, so rebinding Forward to `G` shows `G`;
long names are scaled down to fit the box. `LMB` and `RMB` split the full A-S-D row width and
sit flush with its left and right edges. Pressed keys use the current theme accent.

### Watermark

The watermark is the Nova Premium logo itself: the trimmed transparent PNG, sampled with linear
filtering so it stays crisp at every scale. `Logo Scale`, `Opacity` and a `Glow` toggle
(soft accent silhouette halo plus a dark drop shadow, so it reads on light and dark
backgrounds) are exposed as normal settings, and it is still a draggable HUD element with
the shared background, label and colour options. It starts with `Background` off so the
transparent mark blends into the game, and FPS lives in its dedicated module. When a
v2.1.2 config still has the watermark at its old untouched top-left spot, the client moves
it once to the first free corner: the logo is much taller than the old text badge and would
otherwise cover the next HUD element.

## HUD styling

Every HUD element extends `HudModule`, which provides five shared settings — `Background`,
`BG Color`, `Text Color`, `Label` and `Label Text` (typed inline; empty means the module
name) — plus a position in `HudLayout`. Colours are ARGB and edited as R/G/B/A sliders in
the settings layer. Positions, colours, labels and enabled states are all persisted.

## Config

`config/nova-premium.json` stores, per module, its `enabled` flag, `keybind` (raw GLFW code,
`-1` for unbound) and every setting, plus a `hud` object with each element's `x`/`y`. The
Theme module is stored like any other module:

```json
{
  "format": 4,
  "modules": {
    "Zoom": { "enabled": true, "keybind": 90, "settings": { "Magnification": 4.0 } },
    "Theme": {
      "enabled": true,
      "keybind": -1,
      "settings": {
        "Preset": "Nova Gold",
        "Wallpaper": "Obsidian Gold",
        "Wallpaper Opacity": 0.85,
        "Glass Blur / Dim": 0.55,
        "Accent Flow": "Gradient",
        "Primary Color": "#FFE5B84B",
        "Secondary Color": "#FFC69320",
        "Window Tint": "#B80D0C0A"
      }
    }
  },
  "hud": {
    "FPS": { "x": 6.0, "y": 6.0 },
    "Coordinates": { "x": 6.0, "y": 25.0 }
  }
}
```

Writes happen on toggles, setting changes, keybinds, HUD drags and GUI teardown, with slider
drags coalesced to one write per tick. `ClientLifecycleEvents.CLIENT_STOPPING` adds a final
save. Missing values keep their defaults and invalid entries are logged and skipped
individually, so old or hand-edited files can never crash the client. A saved preset restores
its wallpaper, palette and tint; a saved `Custom` preset restores the saved wallpaper,
channels and tint untouched. Configs from format 3 and older (`Primary`, `Secondary`,
`Gradient` and the retired preset names) are migrated when they are read, and the old
`panels` section from the previous multi-column GUI is ignored.

## Not implemented in this revision

The requested deep-render modules are still absent: 360° Freelook (camera mixin), 3D
Waypoints with beacon beams and distance labels (world render pass), 3D item physics,
per-entity hit-colour overlays and real entity culling hooks. Each needs render-pipeline or
camera internals that could not be verified without a 1.21.11 build environment, so they are
documented rather than guessed at. Combat ships Gear Highlight, TargetHUD, Combat Indicator,
Totem Pop Counter and Mace Smash Indicator; Movement ships Toggle Sneak, No Jump Delay
and Sprint Reset Helper.

Three requested features are delivered in a reduced form:

- Custom Crosshair has styles, size, gap and distance-based RGBA colours, but not a
  per-pixel drawing canvas.
- Glint Refinement covers speed and strength (both real game options); the glint colour
  itself is baked into the item render pipeline.
- The performance modules (Entity Distance, View Distance, Simulation Distance, Biome Blend,
  Particles) drive verified vanilla options rather than a custom entity-culling pass.

## Release version rule

Every release bumps the version number consistently in all three places and pushes an
annotated tag that matches the new version:

1. `gradle.properties` (`mod_version`)
2. `fabric.mod.json` (resolved automatically from `${version}`)
3. `NovaPremiumClient.VERSION` (used by the Title Screen, ClickGUI footer, corner branding and Watermark)

Pushing a `v*` tag runs `.github/workflows/release.yml`, which sets up Java 21, runs the
Gradle build on JDK 25 (Fabric Loom 1.19.7 requires a JVM 25 runtime while the mod targets
Java 21 bytecode) and publishes the compiled `.jar` directly to a GitHub Release for that tag.

## Build

Running Gradle needs **JDK 25** (Fabric Loom 1.19.7 requires a JVM 25 runtime); the mod
itself compiles with `options.release = 21`, so the produced classes run on Java 21+. The
build uses the 1.21.11 Yarn mappings, Fabric Loader `0.20.1`, Fabric API `0.141.6+1.21.11`,
Fabric Loom `1.19.7` (pinned for reproducible CI) and the committed Gradle `9.9.4` wrapper.

```bash
./gradlew build    # Windows: gradlew.bat build
```

Jar: `build/libs/nova-premium-2.10.0.jar`. Requires Fabric Loader 0.20+ and Fabric API
0.141.6+1.21.11.

### Automated GitHub build (direct `.jar`, no `.zip`)

`.github/workflows/build.yml` runs on every push to `main`, on pull requests (built
without releasing) and on manual dispatches.

1. Sets up **JDK 25** (Temurin) and runs `./gradlew build`.
2. Copies only the compiled mod jar into `release/` (the `-sources.jar` and any `-dev.jar`
   are excluded).
3. Publishes/updates the moving `latest` GitHub Release via `softprops/action-gh-release@v2`
   with `files: release/*.jar`, `overwrite_files: true` and `make_latest: true`.

`.github/workflows/release.yml` owns version-tag releases: pushing any `v*` tag (or
running it manually) sets up Java 21, runs the Gradle build on JDK 25, locates the compiled
mod jar (excluding `-sources.jar` and `-dev.jar`), and creates a GitHub Release for that tag
with `generate_release_notes: true`. The release asset is the `.jar` itself, directly
downloadable — it is never wrapped in a `.zip` archive.

## Source layout

```
.github/workflows/build.yml      JDK 25 build + direct .jar GitHub Release
src/main/java/dev/novapremium/
  NovaPremiumClient.java         entrypoint, keybind, tick, HUD registration
  config/ConfigManager.java      nova-premium.json persistence
  hud/HudModule.java             draggable HUD base (background, label, colours)
  hud/HudLayout.java             HUD positions + default placement
  gui/ClickGuiScreen.java        frosted-glass modal with wallpaper, swatch grid, cards, filter, settings
  gui/HudEditorScreen.java       drag-and-drop HUD editor with snapping
  module/Category.java           sidebar categories
  module/modules/ThemeModule.java  presets (wallpaper + glass + accents), accent flow, wallpaper sync
  util/Theme.java                live design tokens (animated accents, glass, glow, accent text)
  util/SdfRenderer.java          GLSL rounded-box SDF pipeline (shaders in assets/novapremium)
  util/WallpaperGenerator.java   eight procedural 1920x1080 HD wallpapers
  util/ThemeTextureManager.java  linear wallpaper textures, custom PNG/JPG scan, rounded masks
  util/FeaturedServer.java       Maceful ad constants and matching
  mixin/SplashOverlayMixin.java  branded startup screen with eased progress
  mixin/ScreenMixin.java         title backdrop and ClickGUI keybind on the title screen
  mixin/ScreenBrandingMixin.java bottom-right logo + Nova Premium plate on every screen
  mixin/TitleScreenMixin.java    logo header, subtitle and Nova Premium Mods button
  mixin/PressableWidgetMixin.java  instant-hover, SDF-styled main-menu buttons
  mixin/MultiplayerScreenMixin.java  pins and protects the featured server row
  mixin/ServerEntryMixin.java    Ad badge, featured plate and rental tooltip
  mixin/ServerListMixin.java     reserves the top server slot
  mixin/EntryListWidgetMixin.java  mirrors the server-slot reservation in the widget
  mixin/ServerListAccessor.java  exposes the in-memory server entries
  mixin/DrawContextMixin.java    mirrors the scissor stack for SDF draws
  mixin/DrawContextAccessor.java  exposes the GuiRenderState for custom elements
  mixin/LogoDrawerMixin.java     suppresses the vanilla Minecraft wordmark
  mixin/InGameHudMixin.java      hides the vanilla crosshair
  mixin/LivingEntityMixin.java   No Jump Delay jump cooldown reset
  mixin/KeyboardInputMixin.java  Toggle Sneak virtual hold before input tick
  mixin/KeyBindingAccessor.java  reads a key binding's bound key
src/main/resources/assets/novapremium/
  shaders/core/sdf_rounded_rect.vsh / .fsh   rounded-box SDF shader
  textures/logo.png              linear-filtered brand mark
  textures/nova-logo-clean-transparent.png   name badge emblem
  font/icon.json                 badge glyph advances
  lang/en_us.json                key / category names
```

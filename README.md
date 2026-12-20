# Nova Premium

**Nova Premium** is the successor of **zNova** (v2.2.1, Minecraft `1.21.11`, Fabric Loader
`0.20+`, Yarn mappings, Java 21 target / JDK 25 runtime). It is a client-side Fabric
quality-of-life and visual utility mod built around a clean, dark, matte-glass modern PvP
ClickGUI with soft-rounded SDF geometry, gold marble veins and the **Nova Gold** theme.

- Mod id: `novapremium`
- Package: `dev.novapremium`
- Config: `config/nova-premium.json` (accounts: `config/nova-premium/accounts.json`)
- Jar: `nova-premium-<version>.jar`

> **Disclaimer:** Nova Premium is a quality-of-life and visual utility mod, intended for
> singleplayer and quality-of-life use. It is **not** a cheat client: there is no combat,
> reach or movement automation aimed at other players.

Current version: **v2.5.0**.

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
  **Combat** hosts the Gear Highlight PvP helper; **Movement** is the prepared hook for the
  upcoming PvP movement modules (count `0` with a short coming-soon message until its first
  module is registered). The active category pill has a soft dark-gold/accent fill, a crisp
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

### Theme (`Nova Gold` default)

`ThemeModule` owns a `Preset` mode, two `ColorSetting`s and a `Gradient` boolean, so the
normal settings panel and the JSON config persist it without a parallel storage system. It
is always active and kept out of the HUD ArrayList; `Theme` is a pure read side used by every
render surface and never mutates a setting during a frame. Gradient mode is expressed as a
left/right colour pair: rendering code passes the pair to a gradient primitive, and the
helper returns the same primary colour twice when the toggle is off.

Presets, in the order shown in the settings view:

| Preset | Primary | Secondary |
| --- | --- | --- |
| **Nova Gold** (default) | `#FFE5B84B` | `#FFC69320` |
| Cyber Cyan | `#FF22D3EE` | `#FF0EA5E9` |
| Midnight Purple | `#FFA78BFA` | `#FF7C3AED` |
| Crimson Red | `#FFFF4D6D` | `#FFC2185B` |
| Emerald | `#FF34D399` | `#FF0E9F6E` |
| Monochrome | `#FFF1F5F9` | `#FF94A3B8` |
| Custom | saved custom palette | saved custom palette |

Selecting a preset writes both channels through a setting observer; manually editing a
channel flips the preset selector to `Custom` immediately, without a synchronous config
write, so the next frame cannot clobber the edit. The custom alpha channel is authoritative:
every translucent accent scales by it instead of replacing it.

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
exactly like vanilla geometry, including nested and disjoint scissors. The marble veins
(`util/MarbleVeins.java`) reuse the same `SdfRenderer` quad: each vein segment is a rotated,
round-capped capsule drawn inside a scissor of the modal rectangle and kept geometrically
inset from the rounded corners.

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

## Modules (32)

**Overlay (14)** — Watermark, ArrayList, FPS, CPS, Coordinates, Keystrokes, Armor Status,
Ping, Speed, Time, Direction, Memory, Entity Count, Player Status.

**Visual (5)** — Fullbright (Night Vision + gamma slider), Zoom (smooth FOV with
magnification), Custom Crosshair (cross/dot styles, distance-based RGBA colouring, hides the
vanilla crosshair through `InGameHudMixin`), Glint Refinement (glint speed and strength),
Show Own Nametag.

**Utility (4)** — AutoMiner, AutoWalk (Sprint toggle), AutoJump, AutoSprint.

**Performance (5)** — Entity Distance, Particles, View Distance, Simulation Distance and
Biome Blend. Each drives a vanilla option and restores the player's own value on disable or
disconnect.

**Cosmetics (1)** — Before Name Icon: draws the Nova Premium badge before your name in chat,
the tab list and your nametag.

**Combat (1)** — Gear Highlight: highlights the best armour, weapon and tool in the
inventory and in any open container.

**Movement (0, upcoming hook)** — reserved for upcoming PvP movement modules. The category
already exists in the sidebar (count `0`) and shows a short coming-soon message until the
first Movement module is registered.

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
  "format": 3,
  "modules": {
    "Zoom": { "enabled": true, "keybind": 90, "settings": { "Magnification": 4.0 } },
    "Theme": {
      "enabled": true,
      "keybind": -1,
      "settings": {
        "Preset": "Nova Gold",
        "Primary": "#FFE5B84B",
        "Secondary": "#FFC69320",
        "Gradient": true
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
its palette; a saved `Custom` preset restores the saved channels untouched. The old `panels`
section from the previous multi-column GUI is ignored.

## Not implemented in this revision

The requested deep-render modules are still absent: 360° Freelook (camera mixin), 3D
Waypoints with beacon beams and distance labels (world render pass), 3D item physics,
per-entity hit-colour overlays and real entity culling hooks. Each needs render-pipeline or
camera internals that could not be verified without a 1.21.11 build environment, so they are
documented rather than guessed at. The Movement category is a prepared hook with no modules
yet; Combat currently ships Gear Highlight.

Three requested features are delivered in a reduced form:

- Custom Crosshair has styles, size, gap and distance-based RGBA colours, but not a
  per-pixel drawing canvas.
- Glint Refinement covers speed and strength (both real game options); the glint colour
  itself is baked into the item render pipeline.
- The performance modules (Entity Distance, View Distance, Simulation Distance, Biome Blend,
  Particles) drive verified vanilla options rather than a custom entity-culling pass.

## Build

Running Gradle needs **JDK 25** (Fabric Loom 1.19.7 requires a JVM 25 runtime); the mod
itself compiles with `options.release = 21`, so the produced classes run on Java 21+. The
build uses the 1.21.11 Yarn mappings, Fabric Loader `0.20.1`, Fabric API `0.141.6+1.21.11`,
Fabric Loom `1.19.7` (pinned for reproducible CI) and the committed Gradle `9.9.4` wrapper.

```bash
./gradlew build    # Windows: gradlew.bat build
```

Jar: `build/libs/nova-premium-2.5.0.jar`. Requires Fabric Loader 0.20+ and Fabric API
0.141.6+1.21.11.

### Automated GitHub build (direct `.jar`, no `.zip`)

`.github/workflows/build.yml` runs on every push to `main` (and on `v*` tags and manual
dispatches, with pull requests built but not released):

1. Sets up **JDK 25** (Temurin) and runs `./gradlew build`.
2. Copies only the compiled mod jar into `release/` (the `-sources.jar` and any `-dev.jar`
   are excluded).
3. Publishes/updates a GitHub Release via `softprops/action-gh-release@v2` with
   `files: release/*.jar`, `overwrite_files: true` and `make_latest: true`. Pushes to `main`
   update the moving `latest` release; a `v*` tag creates the release under that tag. The
   release asset is the `.jar` itself, directly downloadable — it is never wrapped in a
   `.zip` archive.

## Source layout

```
.github/workflows/build.yml      JDK 25 build + direct .jar GitHub Release
src/main/java/dev/novapremium/
  NovaPremiumClient.java         entrypoint, keybind, tick, HUD registration
  config/ConfigManager.java      nova-premium.json persistence
  hud/HudModule.java             draggable HUD base (background, label, colours)
  hud/HudLayout.java             HUD positions + default placement
  gui/ClickGuiScreen.java        soft-rounded dark-glass modal, marble veins, cards, filter, settings
  gui/HudEditorScreen.java       drag-and-drop HUD editor with snapping
  module/Category.java           sidebar categories incl. Combat / Movement hooks
  module/modules/ThemeModule.java  Nova Gold default, presets, custom RGBA, gradient mode
  util/Theme.java                live accent palette shared by every surface
  util/SdfRenderer.java          GLSL rounded-box SDF pipeline (shaders in assets/novapremium)
  util/MarbleVeins.java          procedural gold/accent marble veins for the ClickGUI backdrop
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
src/main/resources/assets/novapremium/
  shaders/core/sdf_rounded_rect.vsh / .fsh   rounded-box SDF shader
  textures/logo.png              linear-filtered brand mark
  textures/nova-logo-clean-transparent.png   name badge emblem
  font/icon.json                 badge glyph advances
  lang/en_us.json                key / category names
```

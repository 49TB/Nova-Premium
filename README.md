# zNova

A client-side Fabric QoL and visual utility mod for **Minecraft 1.21.11**, built around a
crisp, modern client menu: a centered glass window with search, category sidebar, module
cards and per-module settings, plus a drag-and-drop HUD editor. The custom zNova mark is
used across the UI: the startup screen, the home screen header, the HUD watermark and the
bottom-right menu plate.

> **Disclaimer:** zNova is a quality-of-life and visual utility mod, intended for
> singleplayer and quality-of-life use. It is **not** a cheat client: there is no combat,
> reach or movement automation aimed at other players.

Current version: **v2.2.1**.

## UI

- **Home screen** — the vanilla panorama is replaced with the same deep, gridded backdrop
  as the rest of the client. The zNova mark is centred above the action buttons
  (Singleplayer, Multiplayer, Realms, Options, Quit), which keep their vanilla widgets,
  input, focus and narration and only get the rounded glass styling. The subtitle reads
  `zNova Client`. A `zNova Mods` button in the top-right corner opens the ClickGUI directly,
  and the ClickGUI keybind does the same from the title screen; no world is required.
- **Startup screen** — `SplashOverlayMixin` paints a deep gradient with a faint grid, the
  centred zNova logo, the `zNova Client` subtitle and a rounded, anti-aliased progress bar
  whose fill eases towards the real loader value instead of stepping.
- **Bottom-right menu plate** — while any screen is open, `ScreenBrandingMixin` draws the
  crisp `logo.png` icon next to a `zNova` label and the current version in the bottom-right
  corner. It is painted at the tail of `Screen.renderWithTooltip`, so it sits above the
  screen's own widgets and tooltips, and appears on the title screen, server list, pause
  menu, inventory, ClickGUI and every other menu.
- **Menu HUD hiding** — all active HUD overlays (FPS, CPS, Keystrokes, Watermark, ArrayList,
  and the rest) are suppressed whenever `currentScreen != null`, so menus are never crowded
  by live readouts. The HUD editor is the one exception: it paints every element itself at
  its real position, so layouts can still be edited.
- **ClickGUI (`Right Shift`)** — centered, rounded, dark-translucent modal with a glowing
  accent rim. It opens over the title screen as well as in game; when opened from the title
  it paints the same branded backdrop behind its dim layer, while in game the world stays
  visible through the dim. Header holds the wordmark, a search field and a `HUD` button
  (disabled on the title screen, where there is no world to edit). The sidebar lists
  **Performance / Visual / Utility / Overlay / Cosmetics / Client** with counts in their own
  right-aligned column. The content area shows one smoothly scrolling grid of module cards
  with category icons, name, description, keybind badge, a settings gear and an animated
  toggle switch. **Left-click a card** to toggle its module; **right-click a card** (or click
  its gear) to open settings.
- **Overlay** — the old `Information` category was renamed to `Overlay`; every existing HUD
  readout (Watermark, ArrayList, FPS, CPS, Coordinates, Keystrokes, Armor Status, Ping,
  Speed, Time, Direction, Memory, Entity Count, Player Status) lives there, unchanged.
- **Cosmetics** — a dedicated preview category for the upcoming cosmetic system. It has its
  own "Coming Soon" hero and one tidy tile per planned feature: Custom Capes, Companions,
  Cloaks, Hats, Wings, Custom Sky and Custom Block/Item Textures. The tiles are deliberately
  non-interactive: no module exists yet, and the category holds no dead toggle cards.
- **Client / Theme** — the Client category houses global configuration; `Theme` is its first
  module and recolours every accent in the ClickGUI, the main menu, the startup screen and
  the HUD. It is configuration, not a feature, so it is always active and its card opens the
  editors directly instead of offering an on/off switch. The settings view opens with six
  preset swatches, followed by RGBA editors for the primary and secondary colours and a
  **Gradient** toggle. Presets: *zNova Default, Midnight Purple, Crimson Red, Cyber Cyan,
  Emerald, Monochrome*. Editing any colour channel switches the preset selector to `Custom`
  so the edit is never overwritten, and the picked alpha channel scales every accent's
  opacity. Everything is stored in `config/znova.json` with the rest of the module settings.
- **Scrollable grid** — the whole content area below the category heading is a single
  scrollable viewport. The mouse wheel eases the offset instead of jumping, a strict scissor
  keeps cards from painting over the header or footer, and a slim scrollbar appears in the
  right gutter only when the list is taller than the viewport. Switching category or editing
  the search query glides the offset back to the top; pagination is gone.
- **Settings layer** — right-clicking a card or clicking its gear slides the content area
  to a settings view with a back button, the universal keybind chip and every module
  setting: pill toggles, draggable sliders, mode chips and four-channel RGBA colour pickers.
  Left-clicking a normal card toggles it, while a configuration-only card such as Theme
  opens its settings because it has no meaningful off state.
- **HUD editor** — `HUD` in the header (or edit `config/znova.json`) opens the layout screen.
  Every HUD element, including the ArrayList, is drawn at its real position (switched-off
  ones as grey ghosts), can be dragged, and snaps to the screen edges, the centre line and
  the edges of other elements, with accent guide lines. Clicking an element opens a style
  bar that toggles its label and background and jumps to its full label-text and colour
  settings; right-clicking any element switches it on or off. `Reset` restores the tidy
  default column, `Done`/`Escape` returns to the game.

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

Rounded UI geometry on the two menu surfaces — the title screen and the ClickGUI — is
drawn by a custom GLSL signed-distance-field shader (`assets/znova/shaders/core/
sdf_rounded_rect.vsh` / `.fsh`). Each shape is submitted as one quad through a custom
`RenderPipeline` (`SdfRenderer`), and the fragment shader evaluates the exact rounded-box
distance in float coordinates, then uses `fwidth`/`smoothstep` for a one-pixel analytic
coverage ramp. The quad is expanded by 1.5 px so the feather also shades pixel centres just
outside the silhouette; without that, the outer half of the ramp would be clipped by the
quad and the edge would fall back to a hard pixel boundary. There are no integer-snapped
`fill()` rectangles, stepped corner loops or vanilla button plates on the action rows or
any ClickGUI control: cards, buttons, borders, chips, toggle tracks, glows and gradient
slider pills all get sub-pixel edges at every GUI scale. The small language/accessibility
icon buttons are the only exception; they are 20×20 icon sprites rather than rounded
action plates and keep their vanilla icon renderer. Borders are the same SDF evaluated as
a ring (`abs(d - inset) - thickness`) instead of a second scaled rectangle, so their
thickness stays constant around every arc.

The SDF data travels in the existing GUI vertex format: `UV0` carries the quad-local
position, `UV1` the unscaled pixel size, `UV2` the corner radius and border thickness, and
`Color` the tint. This keeps the renderer to one pipeline, one texture-less draw state and
no per-shape uniforms; the pipeline declares only the engine's standard `DynamicTransforms`
and `Projection` uniform buffers. Because `Color` is interpolated across the quad, a
horizontal gradient needs no second pipeline: the same draw covers gradient fills, gradient
borders (used by the themed panel rim, cards and search field) and gradient toggle tracks.
Scissor state is mirrored from `DrawContext.enableScissor` / `disableScissor` by
`DrawContextMixin` and forwarded as the `ScreenRect` scissor area, so SDF geometry is clipped
exactly like vanilla geometry, including nested and disjoint scissors.

Outside those screens (the splash overlay, the in-game HUD and every menu surface other
than the title screen and ClickGUI), `RenderUtils` keeps its CPU coverage rasteriser: each
rounded corner is cut into horizontal bands on a quarter-pixel grid with alpha equal to real
coverage. That path is used by those surfaces regardless of the SDF pass and needs no
shader, framebuffer or MSAA setting. The gradient-border helper falls back to the midpoint
colour there, which only affects those CPU surfaces; the corner plate follows the same
dispatch, so it is SDF-crisp on the title screen and ClickGUI and CPU-anti-aliased elsewhere.

Main-menu button hover is sampled from the live cursor through `isMouseOver(mouseX, mouseY)`
on every render frame and applied immediately — no tick timer, no sine pulse and no
one-frame trailing glow. Toggle switches animate their knob and fill when their state
changes, so a left-click still gives visible feedback.

The zNova mark (`assets/znova/textures/logo.png`, the trimmed transparent PNG) is
registered as a raw texture whose `GlSampler` uses `FilterMode.LINEAR` for both
minification and magnification, so it never shows nearest-neighbour stair steps at any GUI
scale. `Logo` draws it through the GUI pipeline; the watermark, home screen, startup screen
and corner plate all reuse the same texture and helper.

## Modules (28)

**Overlay (14)** — Watermark, ArrayList, FPS, CPS, Coordinates, Keystrokes, Armor
Status, Ping, Speed, Time, Direction, Memory, Entity Count, Player Status.

**Visual (4)** — Fullbright (Night Vision + gamma slider), Zoom (smooth FOV with
magnification), Custom Crosshair (cross/dot styles, distance-based RGBA colouring, hides the
vanilla crosshair through `InGameHudMixin`), Glint Refinement (glint speed and strength).

**Utility (4)** — AutoMiner, AutoWalk (Sprint toggle), AutoJump, AutoSprint.

**Performance (5)** — Entity Distance, Particles, View Distance, Simulation Distance and
Biome Blend. Each drives a vanilla option and restores the player's own value on disable or
disconnect.

**Client (1)** — Theme (six presets, custom primary/secondary RGBA, gradient mode).

**Cosmetics (preview)** — no modules yet; seven upcoming features are shown as a curated
"Coming Soon" board rather than as disabled toggles.

Every gameplay and HUD module has a universal keybind (click the chip, press a key;
`ESC`/`DELETE` clears); the Theme configuration module deliberately has no toggle or keybind.
The top search bar filters globally across all module categories.

### Theme

`ThemeModule` owns a `Preset` mode, two `ColorSetting`s and a `Gradient` boolean, so the
normal settings panel and the JSON config persist it without a parallel storage system.
It is always active and kept out of the HUD ArrayList; `Theme` is a pure read side used by
every render surface and never mutates a setting during a frame. Gradient mode is expressed
as a left/right colour pair: rendering code passes the pair to a gradient primitive, and the
helper returns the same primary colour twice when the toggle is off, so there is one code
path for both looks. Selecting a preset writes both channels through a setting observer;
manually editing a channel flips the preset selector to `Custom` immediately, without a
synchronous config write, so the next frame cannot clobber the edit. The custom alpha channel
is authoritative: every translucent accent scales by it instead of replacing it.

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

The watermark is the zNova logo itself: the trimmed transparent PNG, sampled with linear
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

`config/znova.json` stores, per module, its `enabled` flag, `keybind` (raw GLFW code, `-1`
for unbound) and every setting, plus a `hud` object with each element's `x`/`y`. The Theme
module is stored like any other module:

```json
{
  "format": 3,
  "modules": {
    "Zoom": { "enabled": true, "keybind": 90, "settings": { "Magnification": 4.0 } },
    "Theme": {
      "enabled": true,
      "keybind": -1,
      "settings": {
        "Preset": "Custom",
        "Primary": "#FF22D3EE",
        "Secondary": "#FF0EA5E9",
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
documented rather than guessed at. The Cosmetics category is likewise a preview: its seven
tiles describe the intended feature set, but no cosmetic renderer or companion entity is
shipped in this revision.

Three requested features are delivered in a reduced form:

- Custom Crosshair has styles, size, gap and distance-based RGBA colours, but not a
  per-pixel drawing canvas.
- Glint Refinement covers speed and strength (both real game options); the glint colour
  itself is baked into the item render pipeline.
- The performance modules (Entity Distance, View Distance, Simulation Distance, Biome Blend,
  Particles) drive verified vanilla options rather than a custom entity-culling pass.

## Build

Running Gradle needs **JDK 25** (Fabric Loom 1.19 requires a JVM 25 runtime); the mod
itself compiles with `options.release = 21`, so the produced classes run on Java 21+.
The 1.21.11 Yarn mappings and Gradle 9.8+ are used.

```bash
gradle wrapper     # once, if you have no wrapper
./gradlew build    # Windows: gradlew.bat build
```

Jar: `build/libs/znova-2.2.1.jar`. Requires Fabric Loader 0.20+ and Fabric API
0.141.6+1.21.11.

## Source layout

```
src/main/java/dev/znova/
  ZNovaClient.java               entrypoint, keybind, tick, HUD registration
  config/ConfigManager.java      znova.json persistence
  hud/HudModule.java             draggable HUD base (background, label, colours)
  hud/HudLayout.java             HUD positions + default placement
  gui/ClickGuiScreen.java        Lunar-style modal, scrolling grid, settings, Cosmetics board
  gui/HudEditorScreen.java       drag-and-drop HUD editor with snapping
  module/modules/ThemeModule.java  presets, custom RGBA colours, gradient mode
  util/Theme.java                live accent palette shared by every surface
  util/FeaturedServer.java       Maceful ad constants and matching
  mixin/SplashOverlayMixin.java  branded startup screen with eased progress
  mixin/ScreenMixin.java         title backdrop and ClickGUI keybind on the title screen
  mixin/ScreenBrandingMixin.java bottom-right logo + zNova plate on every screen
  mixin/TitleScreenMixin.java    logo header, subtitle and zNova Mods button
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
```

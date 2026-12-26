package dev.novapremium.gui;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.config.ConfigManager;
import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.ModuleManager;
import dev.novapremium.module.modules.ClickGuiModule;
import dev.novapremium.module.modules.ThemeModule;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.ColorSetting;
import dev.novapremium.module.setting.ModeSetting;
import dev.novapremium.module.setting.Setting;
import dev.novapremium.module.setting.SliderSetting;
import dev.novapremium.module.setting.TextSetting;
import dev.novapremium.util.Animation;
import dev.novapremium.util.BackdropBlurRenderer;
import dev.novapremium.util.Brand;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.KeyNames;
import dev.novapremium.util.Logo;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.SdfRenderer;
import dev.novapremium.util.SurfaceMaterial;
import dev.novapremium.util.Theme;
import dev.novapremium.util.ThemeTextureManager;
import dev.novapremium.util.WallpaperGenerator;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix3x2fStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Nova Premium ClickGUI: a centered, soft-rounded dark glass window in a clean modern PvP
 * style.
 * <p>
 * Every shape on the modal - the cards, the toggle pills, the search field, the filter
 * segment, the settings chips and the theme swatch cards - is painted through
 * {@link RenderUtils} (which delegates to the SDF renderer), so every corner is anti-aliased
 * at the sub-pixel level at any GUI scale. The modal itself is a frosted-glass window: the
 * active theme's HD wallpaper is aspect-filled and clipped to the exact 15px rounded
 * silhouette by {@link ThemeTextureManager}, veiled with the theme's dark glass tint, then
 * layered under the frosted-glass sidebar and cards before a crisp one-pixel accent rim is
 * drawn on top.
 * <p>
 * The header carries the linear-filtered logo with the "Nova Premium" wordmark, a centered
 * search pill with a drawn magnifying-glass icon and a rounded HUD button. The left sidebar
 * lists the module categories with a count badge; the content header holds the category title
 * and an {@code All | On} segmented filter. Each module card is strictly limited to the
 * module name, a short description and an animated toggle pill: left-clicking a card toggles
 * the module, right-clicking slides into its settings view with the keybind chip, sliders,
 * mode chips, RGBA colour pickers and theme presets.
 */
public final class ClickGuiScreen extends Screen {
    /* ------------------------------------------------------------- geometry */

    private static final float PANEL_MAX_WIDTH = 640.0F;
    private static final float PANEL_MAX_HEIGHT = 440.0F;
    /** Hard inset from every screen edge so the window, glow and rim never touch an edge. */
    private static final float SCREEN_INSET = 20.0F;
    private static final float MODAL_RADIUS = 15.0F;
    private static final float HEADER_HEIGHT = 52.0F;
    private static final float FOOTER_HEIGHT = 24.0F;
    private static final float SIDEBAR_WIDTH = 148.0F;
    private static final float SIDEBAR_COMPACT_WIDTH = 112.0F;
    private static final float CARD_HEIGHT = 56.0F;
    private static final float CARD_GAP = 10.0F;
    private static final float CARD_RADIUS = 10.0F;
    private static final float GRID_HEADER_HEIGHT = 30.0F;
    private static final float TWO_COLUMN_THRESHOLD = 360.0F;
    private static final float COMPACT_CARD_WIDTH = 150.0F;
    private static final float SCROLL_STEP = 50.0F;
    private static final float SCROLLBAR_GUTTER = 10.0F;
    private static final float SCROLLBAR_WIDTH = 3.0F;
    private static final float SCROLLBAR_MIN_THUMB = 18.0F;
    private static final float SCROLL_EPSILON = 0.5F;

    private static final float ROW_KEYBIND = 26.0F;
    private static final float ROW_BOOLEAN = 26.0F;
    private static final float ROW_SLIDER = 30.0F;
    private static final float ROW_COLOR = 94.0F;
    private static final float ROW_GAP = 2.0F;
    private static final float SETTINGS_LIST_TOP = 40.0F;

    /** Side of the saturation/brightness square inside a colour row. */
    private static final float PICKER_SQUARE = 64.0F;
    /** Width of the hue and alpha bars beside the square. */
    private static final float PICKER_BAR = 8.0F;
    /** Gap between the square and each bar. */
    private static final float PICKER_GAP = 6.0F;
    /** Distance from the top of a colour row to the top of the picker. */
    private static final float PICKER_TOP = 18.0F;
    /** Bands used to rasterise the hue and alpha bars. */
    private static final int PICKER_BANDS = 32;

    /** Shared geometry of the Theme visual swatch grid (one owner for layout and hit-testing). */
    private static final float SWATCH_TOP_PAD = 18.0F;
    private static final float SWATCH_BOTTOM_PAD = 8.0F;
    private static final float SWATCH_CARD_HEIGHT = 70.0F;
    private static final float SWATCH_CARD_GAP = 8.0F;
    private static final float SWATCH_CARD_RADIUS = 9.0F;
    private static final float SWATCH_PREVIEW_INSET = 6.0F;
    private static final float SWATCH_PREVIEW_HEIGHT = 38.0F;
    private static final float SWATCH_PREVIEW_RADIUS = 7.0F;
    private static final float ROW_REFRESH = 28.0F;

    private static final float HUD_BUTTON_WIDTH = 48.0F;
    private static final float HUD_BUTTON_HEIGHT = 24.0F;
    private static final float SEARCH_HEIGHT = 24.0F;
    private static final float FILTER_WIDTH = 88.0F;
    private static final float FILTER_HEIGHT = 20.0F;
    private static final float BACK_WIDTH = 56.0F;
    private static final float BACK_HEIGHT = 22.0F;
    private static final float SWITCH_WIDTH = 34.0F;
    private static final float SWITCH_HEIGHT = 18.0F;

    private static final float LOGO_HEIGHT = 20.0F;
    private static final float HEADER_PADDING = 18.0F;
    private static final float CONTENT_PADDING = 18.0F;

    /* --------------------------------------------------------------- colours */

    /** Alpha of the one-pixel theme rim across the modal silhouette. */
    private static final int MODAL_RIM_ALPHA = 64;
    /** Primary labels and titles: crisp #F8FAFC, always drawn with a 1px dark drop shadow. */
    private static final int TEXT_PRIMARY = 0xFFF8FAFC;
    /** Secondary descriptions: high-contrast #B0BAC9 on the smoked-obsidian panel base. */
    private static final int TEXT_SECONDARY = 0xFFB0BAC9;
    /** Toggle pill track while off: #2A2A32. */
    private static final int SWITCH_TRACK_OFF = 0xFF2A2A32;
    private static final int SWITCH_KNOB_OFF = 0xFF7A7A86;

    private static final String BRAND_TITLE = "Nova Premium";
    private static final String SEARCH_PLACEHOLDER = "Search every module...";
    private static final String SIDEBAR_LABEL = "MODULES";

    /* ------------------------------------------------------------ animation */

    private final Animation layer = new Animation(20.0F, 1.0F);
    private final Map<Object, Animation> toggleAnimations = new HashMap<>();
    private final Map<Module, Animation> hoverAnimations = new HashMap<>();
    private final Animation gridScrollAnimation = new Animation(18.0F);
    /** Click feedback pulse per theme swatch card (1 -> 0 after selecting). */
    private final Map<Integer, Animation> swatchPulses = new HashMap<>();

    private Screen returnScreen;
    /** The key that opened this GUI, ignored until it is released so key-repeat cannot close it. */
    private int ignoreToggleKey = -1;

    private Category category = Category.VISUAL;
    private Module selected;
    private boolean settingsView;
    /** When on, the grid only lists modules that are currently enabled. */
    private boolean filterEnabledOnly;

    private String query = "";
    private boolean searchFocused;

    /* --------------------------------------------------------------- layout */

    private float panelX;
    private float panelY;
    private float panelWidth;
    private float panelHeight;
    private float sidebarWidth;
    private float contentX;
    private float contentY;
    private float contentWidth;
    private float contentHeight;
    private float gridTop;
    private float gridBottom;
    private float gridWidth;

    private float logoX;
    private float logoY;
    private float titleX;
    private float titleY;
    private float titleScale;

    private float searchX;
    private float searchY;
    private float searchWidth;
    private float searchHeight;
    private float hudButtonX;
    private float hudButtonY;
    private float filterX;
    private float filterY;
    private float backX;
    private float backY;
    private float sidebarLabelX;
    private float sidebarLabelY;
    private float sidebarDividerX;

    private final List<Tab> tabs = new ArrayList<>();
    private final List<Card> cards = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private int matchCount;

    private Setting dragSetting;
    private int dragChannel = -1;
    private float dragTrackX;
    private float dragTrackWidth;

    /** The colour currently being picked in the 2D picker, if any. */
    private ColorSetting dragPicker;
    /** 0 = saturation/brightness square, 1 = hue bar, 2 = alpha ramp. */
    private int dragPickerPart;
    /** Picker geometry frozen at drag start, so a scroll mid-drag cannot move the target. */
    private PickerGeometry dragPickerGeometry;
    /** Cached HSV per colour setting, so picking black or grey never loses the hue. */
    private final Map<ColorSetting, float[]> pickerValues = new HashMap<>();

    private float gridScroll;
    private float gridMaxScroll;

    private float scrollOffset;
    private float maxScroll;
    private float layerOffset;
    private TextSetting editingText;
    /** Timestamp of the last Refresh Custom Wallpapers click, for the short success readout. */
    private long refreshFlashAt;

    public ClickGuiScreen() {
        super(Text.literal(BRAND_TITLE));
    }

    /** Remembers the screen to restore when this GUI closes (the title screen, or null). */
    public ClickGuiScreen returnTo(Screen screen) {
        this.returnScreen = screen;
        return this;
    }

    /**
     * Marks the key that opened the GUI. Minecraft delivers key repeats to screens, so without
     * this a held hotkey would open the GUI and immediately close it again. The key is ignored
     * until its release; if it was already released when the screen opens there is nothing to
     * ignore, so a quick tap still behaves normally.
     */
    public ClickGuiScreen ignoreToggleUntilRelease(int keyCode) {
        MinecraftClient client = MinecraftClient.getInstance();
        this.ignoreToggleKey = keyCode >= 0 && client != null
                && InputUtil.isKeyPressed(client.getWindow(), keyCode) ? keyCode : -1;
        return this;
    }

    /** Closes back to the screen this GUI was opened from, instead of always to the game. */
    public void closeToReturn() {
        // A hotkey that is still held must not look like a fresh press and reopen the GUI.
        NovaPremiumClient.suppressClickGuiBindUntilRelease();
        ConfigManager.save();
        MinecraftClient client = this.client == null ? MinecraftClient.getInstance() : this.client;
        client.setScreen(this.returnScreen);
    }

    /** Opens directly on a module's settings layer, used by the HUD editor style button. */
    public ClickGuiScreen(Module module) {
        this();
        if (module != null) {
            this.category = module.getCategory();
            this.selected = module;
            this.settingsView = true;
            this.layer.snapTo(0.0F);
            this.layer.setTarget(1.0F);
            if (module instanceof ThemeModule theme) {
                // Opening the Theme page always picks up files dropped into the folder.
                theme.refreshWallpapers();
            }
        }
    }

    /* --------------------------------------------------------------- layout */

    private void layout() {
        // Hard 20px inset from every screen edge: the modal, its glow and its rim never touch
        // a screen edge, and the window stays centered up to its maximum size.
        float availableWidth = Math.max(1.0F, this.width - SCREEN_INSET * 2.0F);
        float availableHeight = Math.max(1.0F, this.height - SCREEN_INSET * 2.0F);
        this.panelWidth = Math.max(1.0F, Math.min(PANEL_MAX_WIDTH, availableWidth));
        this.panelHeight = Math.max(1.0F, Math.min(PANEL_MAX_HEIGHT, availableHeight));
        this.panelX = (this.width - this.panelWidth) / 2.0F;
        this.panelY = (this.height - this.panelHeight) / 2.0F;

        this.sidebarWidth = this.panelWidth < 430.0F ? SIDEBAR_COMPACT_WIDTH : SIDEBAR_WIDTH;
        this.sidebarDividerX = this.panelX + this.sidebarWidth;
        this.contentX = this.panelX + this.sidebarWidth + CONTENT_PADDING;
        this.contentY = this.panelY + HEADER_HEIGHT + 10.0F;
        this.contentWidth = Math.max(40.0F, this.panelWidth - this.sidebarWidth - CONTENT_PADDING * 2.0F);
        this.contentHeight = Math.max(80.0F,
                this.panelHeight - HEADER_HEIGHT - FOOTER_HEIGHT - 18.0F);

        // Header: logo + wordmark on the left, search pill centered, HUD button on the right.
        TextRenderer measure = this.client != null ? this.client.textRenderer
                : MinecraftClient.getInstance().textRenderer;
        this.logoX = this.panelX + HEADER_PADDING;
        this.logoY = this.panelY + (HEADER_HEIGHT - LOGO_HEIGHT) / 2.0F;
        this.titleScale = this.panelWidth >= 440.0F ? 1.12F : 1.0F;
        this.titleX = this.logoX + Logo.widthFor(LOGO_HEIGHT) + 9.0F;
        this.titleY = this.panelY + (HEADER_HEIGHT - 9.0F * this.titleScale) / 2.0F - 0.5F;
        float brandTextWidth = measure == null ? 72.0F
                : RenderUtils.textWidth(measure, BRAND_TITLE) * this.titleScale;
        float brandRight = this.titleX + brandTextWidth;

        this.hudButtonX = this.panelX + this.panelWidth - HEADER_PADDING - HUD_BUTTON_WIDTH;
        this.hudButtonY = this.panelY + (HEADER_HEIGHT - HUD_BUTTON_HEIGHT) / 2.0F;

        // The logo badge extends 10px past the wordmark, so leave a real 14px gap before the
        // search pill. On very narrow windows the search hides instead of collapsing to a
        // sliver that the icon and placeholder would spill out of.
        float searchLeft = brandRight + 24.0F;
        float searchRight = this.hudButtonX - 12.0F;
        float room = Math.max(0.0F, searchRight - searchLeft);
        this.searchHeight = SEARCH_HEIGHT;
        this.searchY = this.panelY + (HEADER_HEIGHT - this.searchHeight) / 2.0F;
        this.searchWidth = room >= 96.0F ? Math.min(232.0F, room) : 0.0F;
        float centered = this.panelX + (this.panelWidth - this.searchWidth) / 2.0F;
        this.searchX = MathHelper.clamp(centered, searchLeft,
                Math.max(searchLeft, searchRight - this.searchWidth));
        if (this.searchWidth <= 0.0F) {
            // A hidden field must never keep focus or filter the grid invisibly.
            this.searchFocused = false;
        }

        // Sidebar group label.
        this.sidebarLabelX = this.panelX + 18.0F;
        this.sidebarLabelY = this.panelY + HEADER_HEIGHT + 11.0F;

        // Content header: filter pill at the top-right, band layout underneath.
        this.filterX = this.contentX + this.contentWidth - FILTER_WIDTH;
        this.filterY = this.contentY + 1.0F;
        this.backX = this.contentX;
        this.backY = this.contentY;
        this.gridTop = this.contentY + GRID_HEADER_HEIGHT;
        this.gridBottom = Math.max(this.gridTop + CARD_HEIGHT, this.contentY + this.contentHeight);
        this.gridWidth = Math.max(40.0F, this.contentWidth - SCROLLBAR_GUTTER);

        // Categories: shrink the row height on short windows so the list never runs past the
        // footer, while keeping the full 26px pill on normal resolutions.
        this.tabs.clear();
        float tabsX = this.panelX + 10.0F;
        float tabsWidth = this.sidebarWidth - 20.0F;
        float tabsTop = this.sidebarLabelY + 16.0F;
        float tabsBottom = this.panelY + this.panelHeight - FOOTER_HEIGHT - 8.0F;
        int tabCount = Category.values().length;
        float tabSpace = Math.max(20.0F, tabsBottom - tabsTop);
        float tabGap = tabSpace < 130.0F ? 1.5F : 3.0F;
        float tabHeight = MathHelper.clamp((tabSpace - (tabCount - 1) * tabGap) / tabCount,
                9.0F, 26.0F);
        float tabY = tabsTop;
        for (Category value : Category.values()) {
            this.tabs.add(new Tab(value, tabsX, tabY, tabsWidth, tabHeight));
            tabY += tabHeight + tabGap;
        }

        layoutCards();
        layoutRows();
    }

    private void layoutCards() {
        this.cards.clear();
        this.matchCount = 0;
        this.gridMaxScroll = 0.0F;
        if (this.settingsView) {
            return;
        }

        List<Module> matches = filtered();
        this.matchCount = matches.size();
        int columns = this.contentWidth >= TWO_COLUMN_THRESHOLD ? 2 : 1;
        float cardWidth = (this.gridWidth - (columns - 1) * CARD_GAP) / columns;
        int rows = (matches.size() + columns - 1) / columns;

        // Anchor the list at the top while it overflows and centre it while it fits, so a
        // short category still looks tidy and growing content never shifts horizontally.
        float blockHeight = rows == 0 ? 0.0F : rows * CARD_HEIGHT + (rows - 1) * CARD_GAP;
        float viewportHeight = Math.max(0.0F, this.gridBottom - this.gridTop);
        this.gridMaxScroll = Math.max(0.0F, blockHeight - viewportHeight);

        float baseY = this.gridMaxScroll > SCROLL_EPSILON
                ? this.gridTop
                : this.gridTop + Math.max(0.0F, (viewportHeight - blockHeight) / 2.0F);
        for (int index = 0; index < matches.size(); index++) {
            int column = index % columns;
            int row = index / columns;
            float x = this.contentX + column * (cardWidth + CARD_GAP);
            float y = baseY + row * (CARD_HEIGHT + CARD_GAP);
            this.cards.add(new Card(matches.get(index), x, y, cardWidth, CARD_HEIGHT));
        }
    }

    private static int swatchColumns(float width) {
        return width >= 330.0F ? 3 : 2;
    }

    private static float swatchRowHeight(float width) {
        int columns = swatchColumns(width);
        int rows = (ThemeModule.PRESET_COUNT + columns - 1) / columns;
        return SWATCH_TOP_PAD + rows * SWATCH_CARD_HEIGHT + (rows - 1) * SWATCH_CARD_GAP
                + SWATCH_BOTTOM_PAD;
    }

    private static float swatchCardWidth(float rowWidth) {
        int columns = swatchColumns(rowWidth);
        return (rowWidth - (columns - 1) * SWATCH_CARD_GAP) / columns;
    }

    private void layoutRows() {
        this.rows.clear();
        if (!this.settingsView || this.selected == null) {
            this.maxScroll = 0.0F;
            this.scrollOffset = 0.0F;
            return;
        }
        float x = this.contentX;
        float listTop = this.contentY + SETTINGS_LIST_TOP;
        float width = this.contentWidth;
        float y = listTop;

        ThemeModule theme = this.selected instanceof ThemeModule module ? module : null;
        if (theme != null) {
            // The visual swatch grid replaces both the (meaningless) global keybind and the
            // hidden Preset mode row: nine picture cards read far better than cycling a chip.
            float swatchHeight = swatchRowHeight(width);
            this.rows.add(new Row(RowKind.SWATCHES, null, x, y, width, swatchHeight));
            y += swatchHeight + ROW_GAP;
        } else {
            this.rows.add(new Row(RowKind.KEYBIND, null, x, y, width, ROW_KEYBIND));
            y += ROW_KEYBIND + ROW_GAP;
        }
        for (Setting setting : this.selected.getSettings()) {
            // The mode row is replaced by the preset chips, and the custom palette storage is
            // internal: neither may be rendered as a normal settings row.
            if (theme != null
                    && (setting == theme.presetSetting() || theme.isCustomStorage(setting))) {
                continue;
            }
            // Hold mode only means something for modules that can actually toggle.
            if (!this.selected.isToggleable()
                    && setting == this.selected.toggleOnReleaseSetting()) {
                continue;
            }
            if (setting instanceof TextSetting) {
                this.rows.add(new Row(RowKind.TEXT, setting, x, y, width, ROW_BOOLEAN));
                y += ROW_BOOLEAN + ROW_GAP;
            } else if (setting instanceof BooleanSetting) {
                this.rows.add(new Row(RowKind.BOOLEAN, setting, x, y, width, ROW_BOOLEAN));
                y += ROW_BOOLEAN + ROW_GAP;
            } else if (setting instanceof SliderSetting) {
                this.rows.add(new Row(RowKind.SLIDER, setting, x, y, width, ROW_SLIDER));
                y += ROW_SLIDER + ROW_GAP;
            } else if (setting instanceof ModeSetting) {
                this.rows.add(new Row(RowKind.MODE, setting, x, y, width, ROW_BOOLEAN));
                y += ROW_BOOLEAN + ROW_GAP;
            } else if (setting instanceof ColorSetting) {
                this.rows.add(new Row(RowKind.COLOR, setting, x, y, width, ROW_COLOR));
                y += ROW_COLOR + ROW_GAP;
            }
            if (theme != null && setting == theme.wallpaperSetting()) {
                // The rescan button sits directly under the wallpaper selector it refreshes.
                this.rows.add(new Row(RowKind.REFRESH, null, x, y, width, ROW_REFRESH));
                y += ROW_REFRESH + ROW_GAP;
            }
        }

        float totalHeight = Math.max(0.0F, y - ROW_GAP - listTop);
        float viewport = Math.max(0.0F, this.contentHeight - SETTINGS_LIST_TOP - 2.0F);
        this.maxScroll = Math.max(0.0F, totalHeight - viewport);
        this.scrollOffset = MathHelper.clamp(this.scrollOffset, 0.0F, this.maxScroll);
    }

    /** Advances the smooth grid scroll once per rendered frame. */
    private void updateGridScroll() {
        this.gridScrollAnimation.setTarget(MathHelper.clamp(
                this.gridScrollAnimation.getTarget(), 0.0F, this.gridMaxScroll));
        this.gridScroll = MathHelper.clamp(this.gridScrollAnimation.get(), 0.0F, this.gridMaxScroll);
    }

    /** Glides back to the top; used when the category, filter or search query changes. */
    private void resetGridScroll() {
        this.gridScrollAnimation.setTarget(0.0F);
    }

    private List<Module> filtered() {
        List<Module> result = new ArrayList<>();
        if (NovaPremiumClient.getModuleManager() == null) {
            return result;
        }
        String needle = searchActive() ? this.query.trim().toLowerCase() : "";
        // A search in the top bar is global; the category filter only applies when empty.
        List<Module> source = needle.isEmpty()
                ? NovaPremiumClient.getModuleManager().getModules(this.category)
                : NovaPremiumClient.getModuleManager().getModules();
        for (Module module : source) {
            if (this.filterEnabledOnly && !module.isEnabled()) {
                continue;
            }
            if (needle.isEmpty()
                    || module.getName().toLowerCase().contains(needle)
                    || module.getDescription().toLowerCase().contains(needle)) {
                result.add(module);
            }
        }
        return result;
    }

    /** Whether a non-empty query is actively filtering; a hidden search never filters. */
    private boolean searchActive() {
        return this.searchWidth > 0.0F && !this.query.isEmpty();
    }

    /* --------------------------------------------------------------- render */

    /**
     * The title screen stops rendering as soon as this screen is set. Draw the branded
     * backdrop instead of letting the default world-null path render the vanilla panorama;
     * in game, keep the normal blur/darkening so the world stays visible through the modal.
     */
    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        if (this.client.world == null) {
            Brand.backdrop(context, 1.0F);
        } else {
            super.renderBackground(context, mouseX, mouseY, deltaTicks);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        // Capture and blur Minecraft's real main colour buffer once for this frame before any
        // draw: the SDF glass and diamond materials sample it as uBackdrop.
        BackdropBlurRenderer.captureBackdrop();
        layout();
        super.render(context, mouseX, mouseY, deltaTicks);
        TextRenderer textRenderer = this.client.textRenderer;

        ThemeModule theme = ThemeModule.instance();
        float wallpaperOpacity = theme == null ? 0.85F : theme.wallpaperOpacity();
        float glassDim = theme == null ? 0.55F : theme.glassDim();
        String wallpaperKey = theme == null ? WallpaperGenerator.OBSIDIAN_GOLD : theme.wallpaperKey();

        // Dim the world so the glass window reads as a modal.
        context.fill(0, 0, this.width, this.height, ColorUtils.rgba(0x04060A, 138));

        // Soft ambient bloom, then the frosted-glass base plate: one SDF rounded rectangle in
        // the sidebar glass colour, clipped to the exact 15px window silhouette.
        RenderUtils.glow(context, this.panelX, this.panelY, this.panelWidth, this.panelHeight,
                MODAL_RADIUS, Theme.glow(30), 4, 12.0F);
        // Material shell: one smoked-obsidian container that refracts the real half-res
        // Dual-Kawase blurred game backdrop as uBackdrop. The active Liquid Glass / Gold /
        // Silver / Diamond material is concentrated on the outer 8px 3D bevel rim, never on
        // the text-bearing interior.
        SdfRenderer.container(context, this.panelX, this.panelY, this.panelWidth, this.panelHeight,
                MODAL_RADIUS, Theme.material(), Theme.sidebarBg(),
                ColorUtils.lerp(Theme.sidebarBg(), Theme.windowTint(), 0.45F), 0.0F);

        // Content side (right of the sidebar divider): the SDF shell underneath already keeps
        // a deep smoked-obsidian glass interior. The theme tint and wallpaper stay as subtle,
        // text-safe accents: the wallpaper is capped at a low alpha so vivid wallpapers can
        // never wash out headings or labels. The scissor cuts these layers straight at the
        // divider so the sidebar rail keeps its deeper glass tone and the rounded silhouette
        // stays intact.
        context.enableScissor((int) Math.floor(this.sidebarDividerX), (int) Math.floor(this.panelY),
                (int) Math.ceil(this.panelX + this.panelWidth),
                (int) Math.ceil(this.panelY + this.panelHeight));
        if (glassDim > 0.004F) {
            RenderUtils.roundedRect(context, this.panelX, this.panelY, this.panelWidth,
                    this.panelHeight, MODAL_RADIUS,
                    ColorUtils.scaleAlpha(Theme.windowTint(), MathHelper.clamp(glassDim, 0.0F, 1.0F) * 0.65F));
        }
        if (wallpaperOpacity > 0.004F) {
            ThemeTextureManager.drawWindowWallpaper(context, wallpaperKey, this.panelX, this.panelY,
                    this.panelWidth, this.panelHeight, MODAL_RADIUS,
                    Math.round(255.0F * MathHelper.clamp(wallpaperOpacity, 0.0F, 1.0F) * 0.24F));
        }
        context.disableScissor();

        // Faint top sheen across the glass.
        RenderUtils.hairline(context, this.panelX + MODAL_RADIUS + 10.0F, this.panelY + 1.0F,
                this.panelWidth - (MODAL_RADIUS + 10.0F) * 2.0F, ColorUtils.rgba(0xFFFFFF, 24));

        renderHeader(context, textRenderer, mouseX, mouseY);
        renderSidebar(context, textRenderer, mouseX, mouseY);

        float eased = this.layer.get();
        float offset = (1.0F - eased) * 14.0F;
        this.layerOffset = offset;
        if (this.settingsView) {
            renderSettings(context, textRenderer, mouseX, mouseY, offset);
        } else {
            renderGrid(context, textRenderer, mouseX, mouseY, offset);
        }

        renderFooter(context, textRenderer);

        // Crisp 1.0f SDF accent ring drawn last, on top of every layer inside the window.
        RenderUtils.roundedBorderGradient(context, this.panelX, this.panelY, this.panelWidth,
                this.panelHeight, MODAL_RADIUS, 1.0F, Theme.left(MODAL_RIM_ALPHA),
                Theme.right(MODAL_RIM_ALPHA));
    }

    /* --------------------------------------------------------------- header */

    private void renderHeader(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY) {
        // Brand: material logo badge with the linear-filtered mark and bold wordmark.
        float brandWidth = RenderUtils.textWidth(textRenderer, BRAND_TITLE) * this.titleScale;
        float badgeWidth = Math.max(Logo.widthFor(LOGO_HEIGHT) + 44.0F,
                this.titleX + brandWidth - this.logoX + 10.0F);
        SdfRenderer.container(context, this.logoX - 8.0F, this.logoY - 7.0F, badgeWidth + 8.0F,
                LOGO_HEIGHT + 14.0F, 11.0F, Theme.material(),
                ColorUtils.scaleAlpha(Theme.cardBg(), 0.55F),
                ColorUtils.scaleAlpha(Theme.cardHoverBg(), 0.45F), 1.0F);
        Logo.draw(context, this.logoX, this.logoY, LOGO_HEIGHT, 1.0F, false);
        RenderUtils.scaledText(context, textRenderer, BRAND_TITLE, this.titleX, this.titleY,
                this.titleScale, TEXT_PRIMARY, true);

        // Search pill: material surface with a drawn magnifying-glass icon.
        boolean searchHover = isInside(mouseX, mouseY, this.searchX, this.searchY,
                this.searchWidth, this.searchHeight);
        if (this.searchWidth > 0.0F) {
            SdfRenderer.container(context, this.searchX, this.searchY, this.searchWidth,
                    this.searchHeight, 12.0F, Theme.material(),
                    ColorUtils.scaleAlpha(Theme.sidebarBg(), 0.78F),
                    ColorUtils.scaleAlpha(Theme.cardBg(), 0.55F), 0.0F);
            int searchBorder = this.searchFocused ? Theme.accentBorder(190)
                    : searchHover ? Theme.accentBorder(100) : Theme.border();
            RenderUtils.roundedBorder(context, this.searchX, this.searchY, this.searchWidth,
                    this.searchHeight, 10.0F, 1.0F, searchBorder);

            int iconColor = this.searchFocused ? Theme.primary(240)
                    : searchHover ? ColorUtils.rgba(0xDCE4F0, 235) : ColorUtils.rgba(0xB0BAC9, 220);
            drawMagnifier(context, this.searchX + 14.0F,
                    this.searchY + this.searchHeight / 2.0F, iconColor);

            String field;
            int fieldColor;
            if (this.query.isEmpty() && !this.searchFocused) {
                field = SEARCH_PLACEHOLDER;
                fieldColor = ColorUtils.rgba(0xB0BAC9, 225);
            } else {
                boolean caret = this.searchFocused && System.currentTimeMillis() / 500L % 2L == 0L;
                field = this.query + (caret ? "|" : "");
                fieldColor = TEXT_PRIMARY;
            }
            RenderUtils.text(context, textRenderer,
                    RenderUtils.fit(textRenderer, field, this.searchWidth - 36.0F),
                    this.searchX + 25.0F, this.searchY + (this.searchHeight - 8.0F) / 2.0F,
                    fieldColor, true);
        }

        // HUD editor button: rounded, theme-tinted; inert on the title screen where there is
        // no world to preview the HUD against.
        boolean hudAvailable = this.client.world != null;
        boolean hudHover = hudAvailable && isInside(mouseX, mouseY, this.hudButtonX,
                this.hudButtonY, HUD_BUTTON_WIDTH, HUD_BUTTON_HEIGHT);
        SdfRenderer.container(context, this.hudButtonX, this.hudButtonY, HUD_BUTTON_WIDTH,
                HUD_BUTTON_HEIGHT, 10.0F, Theme.material(),
                Theme.primary(hudAvailable ? (hudHover ? 64 : 32) : 12),
                Theme.primary(hudAvailable ? (hudHover ? 36 : 16) : 6),
                hudAvailable ? 1.0F : 0.5F);
        RenderUtils.textCentered(context, textRenderer, "HUD",
                this.hudButtonX + HUD_BUTTON_WIDTH / 2.0F,
                this.hudButtonY + (HUD_BUTTON_HEIGHT - 8.0F) / 2.0F,
                hudAvailable ? (hudHover ? 0xFFFFFFFF : TEXT_PRIMARY) : ColorUtils.rgba(0xB0BAC9, 150),
                true);

        RenderUtils.hairline(context, this.panelX + 1.0F, this.panelY + HEADER_HEIGHT - 1.0F,
                this.panelWidth - 2.0F, ColorUtils.rgba(0xFFFFFF, 15));
    }

    /** A clean drawn magnifying glass: an SDF ring plus a 45-degree rounded handle. */
    private static void drawMagnifier(DrawContext context, float centerX, float centerY, int color) {
        RenderUtils.roundedBorder(context, centerX - 3.7F, centerY - 3.7F, 7.4F, 7.4F, 3.7F,
                1.3F, color);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(centerX + 2.2F, centerY + 2.2F);
        matrices.rotate((float) Math.PI / 4.0F);
        RenderUtils.roundedRect(context, 0.0F, -0.8F, 4.8F, 1.6F, 0.8F, color);
        matrices.popMatrix();
    }

    /* -------------------------------------------------------------- sidebar */

    private void renderSidebar(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY) {
        // Frosted sidebar glass: the base plate in render() already uses the deeper sidebar
        // tone; here we draw the crisp 1px theme divider between the rail and the content.
        RenderUtils.roundedRect(context, this.sidebarDividerX, this.panelY + HEADER_HEIGHT,
                1.0F, this.panelHeight - HEADER_HEIGHT - FOOTER_HEIGHT, 0.5F,
                Theme.border());
        // Group header label: small, uppercase, muted grey.
        RenderUtils.spacedText(context, textRenderer, SIDEBAR_LABEL, this.sidebarLabelX,
                this.sidebarLabelY, 1, TEXT_SECONDARY, true);

        for (Tab tab : this.tabs) {
            boolean active = tab.category == this.category;
            boolean hover = isInside(mouseX, mouseY, tab.x, tab.y, tab.width, tab.height);
            if (active) {
                int leftFill = Theme.gradient() ? Theme.left(52) : Theme.primary(44);
                int rightFill = Theme.gradient() ? Theme.right(44) : Theme.primary(38);
                SdfRenderer.panel(context, tab.x, tab.y, tab.width, tab.height, 9.0F,
                        Theme.material(), leftFill, rightFill, 1.0F, false);
                // Crisp two-pixel accent indicator on the left edge of the active pill.
                float barHeight = Math.min(tab.height - 12.0F, 14.0F);
                RenderUtils.roundedRect(context, tab.x + 3.0F,
                        tab.y + (tab.height - barHeight) / 2.0F, 2.0F, barHeight, 1.0F,
                        Theme.primary());
            } else if (hover) {
                SdfRenderer.panel(context, tab.x, tab.y, tab.width, tab.height, 9.0F,
                        Theme.material(), ColorUtils.rgba(0xFFFFFF, 10),
                        ColorUtils.rgba(0xFFFFFF, 6), 0.0F, false);
            }

            int count = NovaPremiumClient.getModuleManager() == null ? 0
                    : NovaPremiumClient.getModuleManager().getModules(tab.category).size();
            String badgeText = String.valueOf(count);
            float badgeHeight = 14.0F;
            float badgeWidth = Math.max(18.0F, RenderUtils.textWidth(textRenderer, badgeText) + 10.0F);
            float badgeX = tab.x + tab.width - badgeWidth - 8.0F;
            float badgeY = tab.y + (tab.height - badgeHeight) / 2.0F;

            RenderUtils.roundedRect(context, badgeX, badgeY, badgeWidth, badgeHeight,
                    badgeHeight / 2.0F,
                    active ? Theme.primary(48) : ColorUtils.rgba(0xFFFFFF, 10));
            RenderUtils.roundedBorder(context, badgeX, badgeY, badgeWidth, badgeHeight,
                    badgeHeight / 2.0F, 1.0F,
                    active ? Theme.primary(110) : ColorUtils.rgba(0xFFFFFF, 18));
            RenderUtils.textCentered(context, textRenderer, badgeText,
                    badgeX + badgeWidth / 2.0F, badgeY + (badgeHeight - 8.0F) / 2.0F,
                    active ? TEXT_PRIMARY : TEXT_SECONDARY, true);

            float labelX = tab.x + 14.0F;
            float textY = tab.y + (tab.height - 8.0F) / 2.0F;
            String label = RenderUtils.fit(textRenderer, tab.category.getDisplayName(),
                    badgeX - labelX - 6.0F);
            RenderUtils.text(context, textRenderer, label, labelX, textY, TEXT_PRIMARY, true);
        }
    }

    /* ------------------------------------------------------------ grid view */

    private void renderGrid(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY,
                            float offset) {
        updateGridScroll();

        String heading = searchActive() ? "Search" : this.category.getDisplayName();
        RenderUtils.scaledText(context, textRenderer, heading, this.contentX + offset,
                this.contentY + 4.0F, 1.1F, TEXT_PRIMARY, true);
        String summary = this.matchCount == 1 ? "1 module" : this.matchCount + " modules";
        float headingWidth = RenderUtils.textWidth(textRenderer, heading) * 1.1F;
        if (this.contentWidth >= 250.0F) {
            RenderUtils.text(context, textRenderer, summary,
                    this.contentX + offset + headingWidth + 10.0F, this.contentY + 6.0F,
                    TEXT_SECONDARY, true);
        }

        renderFilterPill(context, textRenderer, mouseX, mouseY, offset);

        // Scissor exactly the grid viewport: cards can never paint over the header above it
        // or the footer below it, no matter how far they are scrolled.
        int clipLeft = (int) Math.floor(this.contentX);
        int clipTop = (int) Math.floor(this.gridTop);
        int clipRight = (int) Math.ceil(this.contentX + this.gridWidth);
        int clipBottom = (int) Math.floor(this.gridBottom);
        context.enableScissor(clipLeft, clipTop, clipRight, clipBottom);

        float viewportHeight = this.gridBottom - this.gridTop;
        boolean inViewport = isInsideGridViewport(mouseX, mouseY);

        if (this.cards.isEmpty()) {
            renderEmptyState(context, textRenderer, offset, viewportHeight);
        }

        for (Card card : this.cards) {
            CardGeometry geometry = cardGeometry(card, offset);
            float y = geometry.y();
            if (y + card.height < this.gridTop || y > this.gridBottom) {
                continue;
            }
            boolean hover = inViewport
                    && isInside(mouseX, mouseY, geometry.x(), y, card.width, card.height);
            renderCard(context, textRenderer, card, geometry, hover);
        }

        context.disableScissor();
        renderScrollbar(context);
    }

    private void renderEmptyState(DrawContext context, TextRenderer textRenderer, float offset,
                                  float viewportHeight) {
        String title;
        String hint = null;
        if (searchActive()) {
            title = this.filterEnabledOnly
                    ? "No enabled modules match \"" + this.query + "\""
                    : "No modules match \"" + this.query + "\"";
        } else if (this.filterEnabledOnly) {
            title = "No enabled modules in this category";
            hint = "Switch the filter back to All to see every module.";
        } else {
            title = "No modules in this category";
        }
        float centerX = this.contentX + this.contentWidth / 2.0F + offset;
        float centerY = this.gridTop + viewportHeight / 2.0F;
        RenderUtils.textCentered(context, textRenderer,
                RenderUtils.fit(textRenderer, title, this.contentWidth - 24.0F),
                centerX, centerY - (hint == null ? 4.0F : 10.0F), TEXT_PRIMARY, true);
        if (hint != null) {
            RenderUtils.textCentered(context, textRenderer,
                    RenderUtils.fit(textRenderer, hint, this.contentWidth - 24.0F),
                    centerX, centerY + 3.0F, TEXT_SECONDARY, true);
        }
    }

    /** Segmented {@code All | On} pill in the top-right of the content header. */
    private void renderFilterPill(DrawContext context, TextRenderer textRenderer, int mouseX,
                                  int mouseY, float offset) {
        float x = this.filterX + offset;
        float y = this.filterY;
        float radius = FILTER_HEIGHT / 2.0F;
        RenderUtils.roundedRect(context, x, y, FILTER_WIDTH, FILTER_HEIGHT, radius,
                ColorUtils.scaleAlpha(Theme.sidebarBg(), 0.82F));
        RenderUtils.roundedBorder(context, x, y, FILTER_WIDTH, FILTER_HEIGHT, radius, 1.0F,
                Theme.border());
        float segmentWidth = (FILTER_WIDTH - 4.0F) / 2.0F;
        float segmentHeight = FILTER_HEIGHT - 4.0F;
        String[] labels = {"All", "On"};
        for (int index = 0; index < 2; index++) {
            boolean active = (index == 0) != this.filterEnabledOnly;
            float segmentX = x + 2.0F + index * segmentWidth;
            float segmentY = y + 2.0F;
            boolean hover = isInside(mouseX, mouseY, segmentX, segmentY, segmentWidth, segmentHeight);
            if (active) {
                RenderUtils.roundedRect(context, segmentX, segmentY, segmentWidth, segmentHeight,
                        segmentHeight / 2.0F, Theme.primary(235));
            } else if (hover) {
                RenderUtils.roundedRect(context, segmentX, segmentY, segmentWidth, segmentHeight,
                        segmentHeight / 2.0F, ColorUtils.rgba(0xFFFFFF, 16));
            }
            int textColor;
            if (active) {
                textColor = Theme.accentTextColor();
            } else {
                textColor = hover ? TEXT_PRIMARY : TEXT_SECONDARY;
            }
            RenderUtils.textCentered(context, textRenderer, labels[index],
                    segmentX + segmentWidth / 2.0F,
                    segmentY + (segmentHeight - 8.0F) / 2.0F, textColor, true);
        }
    }

    /** Paints one module card: name, up to two description lines and the animated toggle pill. */
    private void renderCard(DrawContext context, TextRenderer textRenderer, Card card,
                            CardGeometry geometry, boolean hover) {
        Module module = card.module;
        float x = geometry.x();
        float y = geometry.y();
        float hoverAmount = hoverAmount(module, hover);
        float easedHover = hoverAmount * hoverAmount * (3.0F - 2.0F * hoverAmount);

        // Plate: active material SDF surface with backdrop refraction, lifting on hover.
        int cardFill = ColorUtils.lerp(Theme.cardBg(), Theme.cardHoverBg(), easedHover);
        int cardFillRight = ColorUtils.lerp(cardFill, Theme.primary(), 0.06F + 0.10F * easedHover);
        SdfRenderer.container(context, x, y, card.width, card.height, CARD_RADIUS, Theme.material(),
                cardFill, cardFillRight, Math.max(1.0F, Theme.borderThickness()));
        if (easedHover > 0.02F) {
            RenderUtils.glow(context, x, y, card.width, card.height, CARD_RADIUS,
                    Theme.glow(Math.round(34.0F * easedHover)), 2, 3.0F);
        }

        float textX = geometry.textX();
        float textRight = geometry.textRight();
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, module.getName(), textRight - textX),
                textX, y + 10.0F, TEXT_PRIMARY, true);

        List<String> description = new ArrayList<>();
        wrapInto(description, textRenderer, module.getDescription(), textRight - textX, 2);
        for (int line = 0; line < description.size(); line++) {
            RenderUtils.text(context, textRenderer, description.get(line),
                    textX, y + 24.0F + line * 11.0F, TEXT_SECONDARY, true);
        }

        if (geometry.showSwitch()) {
            drawSwitch(context, geometry.switchX(), y + (card.height - SWITCH_HEIGHT) / 2.0F,
                    SWITCH_WIDTH, SWITCH_HEIGHT, switchAmount(module, module.isEnabled()));
        }
    }

    /** Whether the cursor is inside the scissored card area, excluding the scrollbar gutter. */
    private boolean isInsideGridViewport(double mouseX, double mouseY) {
        return isInside(mouseX, mouseY, this.contentX, this.gridTop,
                this.gridWidth, this.gridBottom - this.gridTop);
    }

    /** A slim scrollbar in the right gutter; the thumb tracks the animated scroll position. */
    private void renderScrollbar(DrawContext context) {
        if (this.gridMaxScroll <= SCROLL_EPSILON) {
            return;
        }
        float trackHeight = this.gridBottom - this.gridTop;
        float trackX = this.contentX + this.contentWidth - SCROLLBAR_WIDTH;
        float thumbHeight = Math.min(trackHeight,
                Math.max(SCROLLBAR_MIN_THUMB, trackHeight * trackHeight / (trackHeight + this.gridMaxScroll)));
        float thumbY = this.gridTop + (trackHeight - thumbHeight) * (this.gridScroll / this.gridMaxScroll);

        RenderUtils.roundedRect(context, trackX, this.gridTop, SCROLLBAR_WIDTH, trackHeight,
                SCROLLBAR_WIDTH / 2.0F, ColorUtils.rgba(0xFFFFFF, 12));
        if (Theme.gradient()) {
            RenderUtils.roundedHorizontalGradient(context, trackX, thumbY, SCROLLBAR_WIDTH,
                    thumbHeight, SCROLLBAR_WIDTH / 2.0F, Theme.left(210), Theme.right(210));
        } else {
            RenderUtils.roundedRect(context, trackX, thumbY, SCROLLBAR_WIDTH, thumbHeight,
                    SCROLLBAR_WIDTH / 2.0F, Theme.primary(210));
        }
    }

    /**
     * One authoritative card geometry for both painting and hit-testing. Keeping this in one
     * place means a compact card cannot draw a switch that its mouse handler refuses to move.
     */
    private CardGeometry cardGeometry(Card card, float offset) {
        float x = card.x + offset;
        float y = card.y - this.gridScroll;
        boolean showSwitch = card.module.isToggleable() && card.width >= COMPACT_CARD_WIDTH;
        float switchX = x + card.width - SWITCH_WIDTH - 14.0F;
        float textX = x + 14.0F;
        float textRight = showSwitch ? switchX - 10.0F : x + card.width - 14.0F;
        return new CardGeometry(x, y, textX, textRight, switchX, showSwitch);
    }

    /**
     * Smoothly interpolates a toggle pill after a click instead of snapping between states.
     * The key is the owning module or {@code BooleanSetting}, so card switches and settings
     * switches share the same animation.
     */
    private float switchAmount(Object key, boolean on) {
        Animation animation = this.toggleAnimations.computeIfAbsent(key,
                value -> new Animation(24.0F, on ? 1.0F : 0.0F));
        animation.setTarget(on ? 1.0F : 0.0F);
        return animation.get();
    }

    /** Smoothly interpolates the card hover highlight. */
    private float hoverAmount(Module module, boolean hover) {
        Animation animation = this.hoverAnimations.computeIfAbsent(module,
                value -> new Animation(16.0F, 0.0F));
        animation.setTarget(hover ? 1.0F : 0.0F);
        return animation.get();
    }

    /**
     * The rounded pill toggle: dark grey {@code #2A2A32} track with a muted grey knob while
     * off, warm theme accent with a bright cream knob while on.
     */
    private void drawSwitch(DrawContext context, float x, float y, float width, float height,
                            float amount) {
        float eased = MathHelper.clamp(amount, 0.0F, 1.0F);
        eased = eased * eased * (3.0F - 2.0F * eased);
        float radius = height / 2.0F;
        if (eased > 0.01F) {
            RenderUtils.glow(context, x, y, width, height, radius,
                    Theme.primary(Math.round(70.0F * eased)), 2, 2.6F);
        }
        int onLeft = Theme.left(248);
        int onRight = Theme.right(248);
        SdfRenderer.gradient(context, x, y, width, height, radius,
                ColorUtils.lerp(SWITCH_TRACK_OFF, onLeft, eased),
                ColorUtils.lerp(SWITCH_TRACK_OFF, onRight, eased), Theme.material());
        SdfRenderer.border(context, x, y, width, height, radius, 1.0F,
                ColorUtils.lerp(ColorUtils.rgba(0xFFFFFF, 18), ColorUtils.rgba(0xFFFFFF, 70), eased),
                Theme.material());
        float knob = height - 4.0F;
        float knobX = x + 2.0F + eased * (width - knob - 4.0F);
        float knobY = y + 2.0F;
        // Small soft shadow under the knob so it reads as a physical slider.
        RenderUtils.roundedRect(context, knobX, knobY + 0.6F, knob, knob, radius - 2.0F,
                ColorUtils.rgba(0x000000, Math.round(45.0F * (1.0F - eased * 0.5F))));
        // On-state knob uses the high-contrast accent text colour (dark on bright accents,
        // white on darker ones), so the switch stays readable in every theme.
        RenderUtils.roundedRect(context, knobX, knobY, knob, knob, radius - 2.0F,
                ColorUtils.lerp(SWITCH_KNOB_OFF, Theme.textColorFor(Theme.primary()), eased));
        RenderUtils.roundedRect(context, knobX + knob * 0.27F, knobY + knob * 0.18F,
                knob * 0.46F, knob * 0.28F, knob * 0.14F,
                ColorUtils.rgba(0xFFFFFF, Math.round(26.0F + 64.0F * eased)));
    }

    /* ------------------------------------------------------------ settings */

    private void renderSettings(DrawContext context, TextRenderer textRenderer, int mouseX,
                                int mouseY, float offset) {
        if (this.selected == null) {
            return;
        }

        // Back pill with a drawn chevron.
        boolean backHover = isInside(mouseX, mouseY, this.backX, this.backY, BACK_WIDTH, BACK_HEIGHT);
        RenderUtils.roundedRect(context, this.backX, this.backY, BACK_WIDTH, BACK_HEIGHT, 8.0F,
                ColorUtils.rgba(0xFFFFFF, backHover ? 18 : 8));
        RenderUtils.roundedBorder(context, this.backX, this.backY, BACK_WIDTH, BACK_HEIGHT, 8.0F,
                1.0F, backHover ? Theme.primary(150) : ColorUtils.rgba(0xFFFFFF, 26));
        drawChevronLeft(context, this.backX + 9.0F, this.backY + 7.0F, backHover ? 0xFFFFFFFF : 0xFFC8C8D2);
        RenderUtils.text(context, textRenderer, "Back", this.backX + 20.0F, this.backY + 7.0F,
                backHover ? 0xFFFFFFFF : TEXT_PRIMARY, true);

        // Module title, category pill and full description.
        float titleX = this.contentX + 66.0F;
        String category = this.selected.getCategory().getDisplayName();
        float categoryWidth = RenderUtils.textWidth(textRenderer, category) + 16.0F;
        float categoryX = this.contentX + this.contentWidth - categoryWidth;
        float nameWidth = categoryX - titleX - 10.0F;
        RenderUtils.scaledText(context, textRenderer,
                RenderUtils.fit(textRenderer, this.selected.getName(), nameWidth / 1.1F),
                titleX, this.contentY + 5.0F, 1.1F, TEXT_PRIMARY, true);
        RenderUtils.roundedRect(context, categoryX, this.contentY + 2.0F, categoryWidth, 18.0F,
                9.0F, Theme.primary(26));
        RenderUtils.roundedBorder(context, categoryX, this.contentY + 2.0F, categoryWidth, 18.0F,
                9.0F, 1.0F, Theme.primary(85));
        RenderUtils.textCentered(context, textRenderer, category,
                categoryX + categoryWidth / 2.0F, this.contentY + 7.0F, TEXT_PRIMARY, true);

        String description = this.selected.getDescription();
        if (!description.isEmpty()) {
            RenderUtils.text(context, textRenderer,
                    RenderUtils.fit(textRenderer, description, this.contentWidth - 4.0F),
                    this.contentX, this.contentY + 23.0F, TEXT_SECONDARY, true);
        }

        RenderUtils.hairline(context, this.contentX, this.contentY + SETTINGS_LIST_TOP - 6.0F,
                this.contentWidth, ColorUtils.rgba(0xFFFFFF, 16));

        float listTop = this.contentY + SETTINGS_LIST_TOP;
        float listBottom = this.contentY + this.contentHeight;
        context.enableScissor((int) Math.floor(this.contentX) - 2, (int) Math.floor(listTop) - 2,
                (int) Math.ceil(this.contentX + this.contentWidth) + 2,
                (int) Math.ceil(listBottom) + 2);
        for (Row row : this.rows) {
            float rowY = row.y - this.scrollOffset;
            if (rowY + row.height < listTop - 2.0F || rowY > listBottom + 2.0F) {
                continue;
            }
            renderRow(context, textRenderer, row, mouseX, mouseY, offset, this.scrollOffset);
        }
        context.disableScissor();

        if (this.maxScroll > 0.0F) {
            float trackHeight = listBottom - listTop;
            float thumbHeight = Math.max(18.0F, trackHeight * trackHeight / (trackHeight + this.maxScroll));
            float thumbY = listTop + (trackHeight - thumbHeight) * (this.scrollOffset / this.maxScroll);
            float scrollX = this.contentX + this.contentWidth - 3.0F;
            RenderUtils.roundedRect(context, scrollX, listTop, 3.0F, trackHeight, 1.5F,
                    ColorUtils.rgba(0xFFFFFF, 12));
            RenderUtils.roundedRect(context, scrollX, thumbY, 3.0F, thumbHeight, 1.5F,
                    Theme.primary(190));
        }
    }

    /** Drawn back chevron: two short rounded strokes meeting at the left vertex. */
    private static void drawChevronLeft(DrawContext context, float x, float y, int color) {
        Matrix3x2fStack matrices = context.getMatrices();
        for (int direction = -1; direction <= 1; direction += 2) {
            matrices.pushMatrix();
            matrices.translate(x, y + 3.5F);
            matrices.rotate((float) Math.toRadians(38.0F * direction));
            RenderUtils.roundedRect(context, -0.6F, -0.8F, 5.0F, 1.6F, 0.8F, color);
            matrices.popMatrix();
        }
    }

    private void renderRow(DrawContext context, TextRenderer textRenderer, Row row, int mouseX,
                           int mouseY, float offset, float scroll) {
        float x = row.x + offset;
        float y = row.y - scroll;
        float width = row.width;
        boolean hover = isInside(mouseX, mouseY, x, y, width, row.height);
        if (hover && row.kind != RowKind.SWATCHES && row.kind != RowKind.REFRESH) {
            RenderUtils.roundedRect(context, x, y, width, row.height, 8.0F,
                    ColorUtils.rgba(0xFFFFFF, 7));
        }

        switch (row.kind) {
            case SWATCHES -> renderSwatches(context, textRenderer, row, x, y, mouseX, mouseY);
            case REFRESH -> renderRefreshButton(context, textRenderer, row, x, y, mouseX, mouseY);
            case KEYBIND -> {
                RenderUtils.text(context, textRenderer, "Keybind", x + 10.0F, y + 9.0F,
                        TEXT_PRIMARY, true);
                boolean listening = this.selected.isListeningForBind();
                String value = listening ? "Press a key..." : this.selected.getKeybindName();
                drawChip(context, textRenderer, value, x + width - 10.0F, y + 4.0F, listening);
            }
            case BOOLEAN -> {
                BooleanSetting setting = (BooleanSetting) row.setting;
                RenderUtils.text(context, textRenderer, setting.getName(), x + 10.0F, y + 9.0F,
                        TEXT_PRIMARY, true);
                drawSwitch(context, x + width - SWITCH_WIDTH - 10.0F, y + 4.0F,
                        SWITCH_WIDTH, SWITCH_HEIGHT, switchAmount(setting, setting.getValue()));
            }
            case TEXT -> {
                TextSetting setting = (TextSetting) row.setting;
                RenderUtils.text(context, textRenderer, setting.getName(), x + 10.0F, y + 9.0F,
                        TEXT_PRIMARY, true);
                boolean editing = this.editingText == setting;
                String value = editing ? setting.getValue() + "|" : setting.getDisplayValue();
                float chip = Math.min(width - 130.0F, RenderUtils.textWidth(textRenderer, value) + 16.0F);
                float chipX = x + width - chip - 10.0F;
                RenderUtils.roundedRect(context, chipX, y + 4.0F, chip, 18.0F, 8.0F,
                        Theme.primary(editing ? 52 : 22));
                RenderUtils.roundedBorder(context, chipX, y + 4.0F, chip, 18.0F, 8.0F, 1.0F,
                        Theme.primary(editing ? 150 : 55));
                RenderUtils.text(context, textRenderer,
                        RenderUtils.fit(textRenderer, value, chip - 12.0F), chipX + 6.0F, y + 9.0F,
                        Theme.primary(250), true);
            }
            case MODE -> {
                ModeSetting setting = (ModeSetting) row.setting;
                RenderUtils.text(context, textRenderer, setting.getName(), x + 10.0F, y + 9.0F,
                        TEXT_PRIMARY, true);
                drawChip(context, textRenderer, setting.getValue(), x + width - 10.0F, y + 4.0F,
                        false);
            }
            case SLIDER -> {
                SliderSetting setting = (SliderSetting) row.setting;
                RenderUtils.text(context, textRenderer, setting.getName(), x + 10.0F, y + 4.0F,
                        TEXT_PRIMARY, true);
                RenderUtils.text(context, textRenderer, setting.getDisplayValue(),
                        x + width - 10.0F - RenderUtils.textWidth(textRenderer, setting.getDisplayValue()),
                        y + 4.0F, Theme.primary(250), true);
                drawSlider(context, x + 10.0F, y + 21.0F, width - 20.0F, setting.getRatio());
            }
            case COLOR -> {
                ColorSetting setting = (ColorSetting) row.setting;
                String hex = setting.getDisplayValue();
                float swatchX = x + width - 36.0F;
                RenderUtils.roundedRect(context, swatchX, y + 5.0F, 24.0F, 12.0F, 5.0F,
                        setting.getColor());
                RenderUtils.roundedBorder(context, swatchX, y + 5.0F, 24.0F, 12.0F, 5.0F, 1.0F,
                        ColorUtils.rgba(0xFFFFFF, 50));
                float hexWidth = RenderUtils.textWidth(textRenderer, hex);
                RenderUtils.text(context, textRenderer, hex, swatchX - hexWidth - 8.0F, y + 7.0F,
                        TEXT_SECONDARY, true);
                RenderUtils.text(context, textRenderer,
                        RenderUtils.fit(textRenderer, setting.getName(),
                                swatchX - (x + 10.0F) - hexWidth - 20.0F),
                        x + 10.0F, y + 5.0F, TEXT_PRIMARY, true);
                renderColorPicker(context, textRenderer, row, setting, x, y, mouseX, mouseY);
            }
            default -> {
            }
        }
    }

    /** Small rounded value chip right-aligned at {@code rightX}; used by keybind/mode rows. */
    private static void drawChip(DrawContext context, TextRenderer textRenderer, String value,
                                 float rightX, float y, boolean active) {
        float width = RenderUtils.textWidth(textRenderer, value) + 16.0F;
        float x = rightX - width;
        RenderUtils.roundedRect(context, x, y, width, 18.0F, 8.0F,
                Theme.primary(active ? 54 : 22));
        RenderUtils.roundedBorder(context, x, y, width, 18.0F, 8.0F, 1.0F,
                Theme.primary(active ? 150 : 55));
        RenderUtils.text(context, textRenderer, value, x + 8.0F, y + 5.0F,
                Theme.primary(250), true);
    }

    /* ---------------------------------------------------------- colour picker */

    /**
     * Draws the 2D saturation/brightness square with its hue bar and alpha ramp, plus the
     * numeric readout. The square is a white-to-hue ramp darkened by a vertical black veil, so
     * every point is exactly the colour the cursor would pick there.
     */
    private void renderColorPicker(DrawContext context, TextRenderer textRenderer, Row row,
                                   ColorSetting setting, float x, float y, int mouseX, int mouseY) {
        PickerGeometry geometry = pickerGeometry(row, x, y);
        float[] hsv = pickerHsv(setting);
        float hue = hsv[0];
        float saturation = hsv[1];
        float brightness = hsv[2];
        int alpha = setting.getChannel(3);
        int pureHue = hsvColor(hue, 1.0F, 1.0F, 255);

        float squareX = geometry.squareX();
        float squareY = geometry.squareY();
        float size = geometry.squareSize();
        int left = (int) Math.floor(squareX);
        int top = (int) Math.floor(squareY);
        int right = (int) Math.ceil(squareX + size);

        context.fill(left, top, right, (int) Math.ceil(squareY + size), pureHue);
        RenderUtils.roundedHorizontalGradient(context, squareX, squareY, size, size, 0.0F,
                0xFFFFFFFF, pureHue);
        for (int band = 0; band < PICKER_BANDS; band++) {
            float bandTop = squareY + size * band / PICKER_BANDS;
            float bandBottom = squareY + size * (band + 1) / PICKER_BANDS;
            int veil = Math.round(255.0F * band / (PICKER_BANDS - 1.0F));
            context.fill(left, (int) Math.floor(bandTop), right, (int) Math.ceil(bandBottom),
                    veil << 24);
        }
        boolean squareHover = isInside(mouseX, mouseY, squareX, squareY, size, size);
        RenderUtils.roundedBorder(context, squareX, squareY, size, size, 0.0F, 1.0F,
                ColorUtils.rgba(0xFFFFFF, squareHover ? 80 : 45));

        float markerX = squareX + size * saturation;
        float markerY = squareY + size * (1.0F - brightness);
        RenderUtils.circle(context, markerX, markerY, 4.5F, ColorUtils.rgba(0x000000, 180));
        RenderUtils.circle(context, markerX, markerY, 3.5F, 0xFFFFFFFF);

        // Hue bar: one solid band per hue slice, a white line marking the picked hue.
        for (int band = 0; band < PICKER_BANDS; band++) {
            float bandTop = squareY + size * band / PICKER_BANDS;
            float bandBottom = squareY + size * (band + 1) / PICKER_BANDS;
            int bandColor = hsvColor((band + 0.5F) / PICKER_BANDS, 1.0F, 1.0F, 255);
            context.fill((int) Math.floor(geometry.hueX()), (int) Math.floor(bandTop),
                    (int) Math.ceil(geometry.hueX() + PICKER_BAR), (int) Math.ceil(bandBottom),
                    bandColor);
        }
        RenderUtils.roundedBorder(context, geometry.hueX(), squareY, PICKER_BAR, size, 3.0F, 1.0F,
                ColorUtils.rgba(0xFFFFFF, 45));
        RenderUtils.roundedRect(context, geometry.hueX() - 2.0F, squareY + size * hue - 1.0F,
                PICKER_BAR + 4.0F, 2.0F, 1.0F, 0xFFFFFFFF);

        // Alpha ramp: the picked colour from fully transparent at the top to opaque at the base.
        int rgb = setting.getColor() & 0xFFFFFF;
        for (int band = 0; band < PICKER_BANDS; band++) {
            float bandTop = squareY + size * band / PICKER_BANDS;
            float bandBottom = squareY + size * (band + 1) / PICKER_BANDS;
            int bandAlpha = Math.round(255.0F * band / (PICKER_BANDS - 1.0F));
            context.fill((int) Math.floor(geometry.alphaX()), (int) Math.floor(bandTop),
                    (int) Math.ceil(geometry.alphaX() + PICKER_BAR), (int) Math.ceil(bandBottom),
                    bandAlpha << 24 | rgb);
        }
        RenderUtils.roundedBorder(context, geometry.alphaX(), squareY, PICKER_BAR, size, 3.0F, 1.0F,
                ColorUtils.rgba(0xFFFFFF, 45));
        RenderUtils.roundedRect(context, geometry.alphaX() - 2.0F,
                squareY + size * (alpha / 255.0F) - 1.0F, PICKER_BAR + 4.0F, 2.0F, 1.0F,
                0xFFFFFFFF);

        float infoX = geometry.alphaX() + PICKER_BAR + 12.0F;
        RenderUtils.text(context, textRenderer, "H " + Math.round(hue * 360.0F),
                infoX, squareY + 2.0F, TEXT_SECONDARY, true);
        RenderUtils.text(context, textRenderer, "S " + Math.round(saturation * 100.0F),
                infoX, squareY + 15.0F, TEXT_SECONDARY, true);
        RenderUtils.text(context, textRenderer, "V " + Math.round(brightness * 100.0F),
                infoX, squareY + 28.0F, TEXT_SECONDARY, true);
        RenderUtils.text(context, textRenderer, "A " + alpha,
                infoX, squareY + 41.0F, TEXT_SECONDARY, true);
    }

    /** Geometry of one colour row's square, hue bar and alpha ramp. */
    private PickerGeometry pickerGeometry(Row row, float x, float y) {
        float size = Math.max(18.0F, Math.min(PICKER_SQUARE, row.height - PICKER_TOP - 10.0F));
        float squareX = x + 10.0F;
        float squareY = y + PICKER_TOP;
        float hueX = squareX + size + PICKER_GAP;
        float alphaX = hueX + PICKER_BAR + PICKER_GAP;
        return new PickerGeometry(squareX, squareY, size, hueX, alphaX);
    }

    private void beginPickerDrag(ColorSetting setting, int part, PickerGeometry geometry,
                                 double mouseX, double mouseY) {
        this.dragPicker = setting;
        this.dragPickerPart = part;
        this.dragPickerGeometry = geometry;
        applyPickerDrag(mouseX, mouseY);
    }

    /** Writes the cursor position into the colour being dragged. */
    private void applyPickerDrag(double mouseX, double mouseY) {
        PickerGeometry geometry = this.dragPickerGeometry;
        if (this.dragPicker == null || geometry == null) {
            return;
        }
        float size = geometry.squareSize();
        if (size <= 0.0F) {
            return;
        }
        float[] hsv = pickerHsv(this.dragPicker);
        switch (this.dragPickerPart) {
            case 0 -> {
                hsv[1] = MathHelper.clamp((float) (mouseX - geometry.squareX()) / size, 0.0F, 1.0F);
                hsv[2] = 1.0F - MathHelper.clamp((float) (mouseY - geometry.squareY()) / size, 0.0F, 1.0F);
            }
            case 1 -> hsv[0] = MathHelper.clamp((float) (mouseY - geometry.squareY()) / size, 0.0F, 1.0F);
            default -> {
                float ratio = MathHelper.clamp((float) (mouseY - geometry.squareY()) / size, 0.0F, 1.0F);
                this.dragPicker.setChannel(3, ratio);
                return;
            }
        }
        int alpha = this.dragPicker.getChannel(3);
        this.dragPicker.setColor((alpha & 0xFF) << 24
                | hsvColor(hsv[0], hsv[1], hsv[2], 255) & 0xFFFFFF);
    }

    /**
     * Cached HSV triple for a colour setting. The cache is only trusted while it still maps back
     * to the setting's own colour, so a preset change or a hand-edited hex re-derives it.
     */
    private float[] pickerHsv(ColorSetting setting) {
        float[] hsv = this.pickerValues.get(setting);
        if (hsv != null
                && (hsvColor(hsv[0], hsv[1], hsv[2], 255) & 0xFFFFFF) == (setting.getColor() & 0xFFFFFF)) {
            return hsv;
        }
        hsv = rgbToHsv(setting.getColor());
        this.pickerValues.put(setting, hsv);
        return hsv;
    }

    /** Hue, saturation and brightness of a packed colour, each in 0..1. */
    private static float[] rgbToHsv(int color) {
        float red = (color >>> 16 & 0xFF) / 255.0F;
        float green = (color >>> 8 & 0xFF) / 255.0F;
        float blue = (color & 0xFF) / 255.0F;
        float max = Math.max(red, Math.max(green, blue));
        float min = Math.min(red, Math.min(green, blue));
        float delta = max - min;
        float hue = 0.0F;
        if (delta > 0.00001F) {
            if (max == red) {
                hue = (green - blue) / delta % 6.0F;
            } else if (max == green) {
                hue = (blue - red) / delta + 2.0F;
            } else {
                hue = (red - green) / delta + 4.0F;
            }
            hue /= 6.0F;
            if (hue < 0.0F) {
                hue += 1.0F;
            }
        }
        float saturation = max <= 0.00001F ? 0.0F : delta / max;
        return new float[]{hue, saturation, max};
    }

    /** Packed colour from hue, saturation and brightness, each in 0..1. */
    private static int hsvColor(float hue, float saturation, float brightness, int alpha) {
        float scaled = (hue - (float) Math.floor(hue)) * 6.0F;
        int sector = (int) Math.floor(scaled) % 6;
        float fraction = scaled - (float) Math.floor(scaled);
        float value = brightness;
        float p = value * (1.0F - saturation);
        float q = value * (1.0F - saturation * fraction);
        float t = value * (1.0F - saturation * (1.0F - fraction));
        float red;
        float green;
        float blue;
        switch (sector) {
            case 0 -> {
                red = value;
                green = t;
                blue = p;
            }
            case 1 -> {
                red = q;
                green = value;
                blue = p;
            }
            case 2 -> {
                red = p;
                green = value;
                blue = t;
            }
            case 3 -> {
                red = p;
                green = q;
                blue = value;
            }
            case 4 -> {
                red = t;
                green = p;
                blue = value;
            }
            default -> {
                red = value;
                green = p;
                blue = q;
            }
        }
        return (alpha & 0xFF) << 24
                | Math.round(red * 255.0F) << 16
                | Math.round(green * 255.0F) << 8
                | Math.round(blue * 255.0F) & 0xFF;
    }

    /**
     * Word-wraps {@code value} into at most {@code maxLines} lines that fit {@code maxWidth}.
     * When the text still overflows, the last line is ellipsised, so a card never cuts a word
     * in half or paints outside its own bounds.
     */
    private static void wrapInto(List<String> lines, TextRenderer textRenderer, String value,
                                 float maxWidth, int maxLines) {
        String remaining = value == null ? "" : value.trim();
        if (maxWidth <= 8.0F || maxLines <= 0) {
            return;
        }
        while (!remaining.isEmpty() && lines.size() < maxLines) {
            if (RenderUtils.textWidth(textRenderer, remaining) <= maxWidth) {
                lines.add(remaining);
                return;
            }
            int cut = remaining.length();
            while (cut > 1 && RenderUtils.textWidth(textRenderer, remaining.substring(0, cut).trim()) > maxWidth) {
                cut--;
            }
            int space = remaining.lastIndexOf(' ', cut);
            if (space <= 0) {
                space = cut;
            }
            String line = remaining.substring(0, space).trim();
            String rest = remaining.substring(space).trim();
            if (lines.size() == maxLines - 1) {
                lines.add(RenderUtils.fit(textRenderer, (line + " " + rest).trim(), maxWidth));
                return;
            }
            if (line.isEmpty()) {
                return;
            }
            lines.add(line);
            remaining = rest;
        }
    }

    private void drawSlider(DrawContext context, float x, float y, float width, float ratio) {
        float clamped = MathHelper.clamp(ratio, 0.0F, 1.0F);
        RenderUtils.roundedRect(context, x, y, width, 5.0F, 2.5F, ColorUtils.rgba(0xFFFFFF, 22));
        RenderUtils.roundedBorder(context, x, y, width, 5.0F, 2.5F, 1.0F, ColorUtils.rgba(0xFFFFFF, 18));
        float filled = width * clamped;
        if (filled > 1.0F) {
            // A very short fill has no room for a visible gradient, and the SDF quad's 1.5px
            // AA padding would shift its endpoints noticeably. Use the solid leading accent
            // for that sliver and the full accent ramp once there is room for it.
            if (filled < 12.0F || !Theme.gradient()) {
                RenderUtils.roundedRect(context, x, y, Math.max(5.0F, filled), 5.0F, 2.5F,
                        Theme.primary(245));
            } else {
                RenderUtils.roundedHorizontalGradient(context, x, y, filled, 5.0F, 2.5F,
                        Theme.left(245), Theme.right(245));
            }
        }
        float knobX = x + filled;
        RenderUtils.circle(context, knobX, y + 2.5F, 4.5F, ColorUtils.rgba(0x000000, 90));
        RenderUtils.circle(context, knobX, y + 2.5F, 4.0F, 0xFFF7F7FA);
        RenderUtils.circle(context, knobX, y + 2.5F, 2.2F, Theme.primary());
    }

    /**
     * The Theme module's visual swatch grid: one card per built-in preset plus the live
     * Custom card. Every card shows a miniature rounded preview of that theme's wallpaper with
     * its dark glass tint, the preset name, its primary/secondary colour dots and a 1.0f
     * accent border that lights up while the card is selected.
     */
    private void renderSwatches(DrawContext context, TextRenderer textRenderer, Row row,
                                float x, float y, int mouseX, int mouseY) {
        if (!(this.selected instanceof ThemeModule theme)) {
            return;
        }
        RenderUtils.spacedText(context, textRenderer, "THEME PRESETS", x + 10.0F, y + 3.0F, 1,
                TEXT_SECONDARY, true);

        int activeIndex = theme.presetSetting().getIndex();
        int columns = swatchColumns(row.width);
        float cardWidth = swatchCardWidth(row.width);
        ThemeModule.Preset[] presets = ThemeModule.Preset.values();
        for (int index = 0; index < ThemeModule.PRESET_COUNT; index++) {
            boolean custom = index == ThemeModule.CUSTOM_INDEX;
            ThemeModule.Preset preset = custom ? null : presets[index];
            String wallpaperKey = custom ? theme.wallpaperKey() : preset.getWallpaper();
            int primary = custom ? theme.primaryColor() : preset.getPrimary();
            int secondary = custom ? theme.secondaryColor() : preset.getSecondary();
            int tint = custom ? theme.windowTintColor() : preset.getWindowTint();
            String label = custom ? "Custom" : preset.getDisplayName();
            int column = index % columns;
            int line = index / columns;
            float cardX = x + column * (cardWidth + SWATCH_CARD_GAP);
            float cardY = y + SWATCH_TOP_PAD + line * (SWATCH_CARD_HEIGHT + SWATCH_CARD_GAP);
            boolean active = index == activeIndex;
            boolean hover = isInside(mouseX, mouseY, cardX, cardY, cardWidth, SWATCH_CARD_HEIGHT);
            float pulse = swatchPulse(index);

            // The swatch preview uses the preset's own SurfaceMaterial, so Liquid Glass,
            // Liquid Gold, Liquid Silver and Diamond animate live inside the grid.
            SurfaceMaterial cardMaterial = custom ? theme.material() : preset.getMaterial();
            float cardSheen = custom ? 1.0F : Math.min(1.0F, preset.getSheen() / 1.25F);
            // Card plate: material surface, lifted on hover.
            int plateFill = hover ? Theme.cardHoverBg() : Theme.cardBg();
            SdfRenderer.containerSheen(context, cardX, cardY, cardWidth, SWATCH_CARD_HEIGHT,
                    SWATCH_CARD_RADIUS, cardMaterial, plateFill, plateFill, 0.0F, cardSheen);

            // Miniature rounded preview of the real wallpaper, masked to the preview radius.
            float previewX = cardX + SWATCH_PREVIEW_INSET;
            float previewY = cardY + SWATCH_PREVIEW_INSET;
            float previewWidth = cardWidth - SWATCH_PREVIEW_INSET * 2.0F;
            float previewHeight = SWATCH_PREVIEW_HEIGHT;
            ThemeTextureManager.drawPreviewWallpaper(context, wallpaperKey, previewX, previewY,
                    previewWidth, previewHeight, SWATCH_PREVIEW_RADIUS, 255);
            // Live material preview: each preset's actual SurfaceMaterial shader overlays the
            // wallpaper with refractive glass, metallic sheen or diamond facets.
            SdfRenderer.panelSheen(context, previewX, previewY, previewWidth, previewHeight,
                    SWATCH_PREVIEW_RADIUS, cardMaterial,
                    ColorUtils.scaleAlpha(tint, hover ? 0.28F : 0.36F),
                    ColorUtils.scaleAlpha(tint, hover ? 0.14F : 0.20F),
                    Math.max(1.0F, Theme.borderThickness()), true, cardSheen);

            // Preset name on the left, two small circular colour dots on the right.
            float nameY = previewY + previewHeight + 7.0F;
            RenderUtils.text(context, textRenderer,
                    RenderUtils.fit(textRenderer, label, previewWidth - 24.0F),
                    previewX, nameY,
                    active ? 0xFFFFFFFF : hover ? TEXT_PRIMARY : TEXT_SECONDARY, true);
            float dotY = nameY + 4.0F;
            float secondaryX = cardX + cardWidth - SWATCH_PREVIEW_INSET - 4.0F;
            float primaryX = secondaryX - 9.5F;
            RenderUtils.circle(context, primaryX, dotY, 4.0F, ColorUtils.rgba(0x000000, 160));
            RenderUtils.circle(context, primaryX, dotY, 3.2F, primary);
            RenderUtils.circle(context, secondaryX, dotY, 4.0F, ColorUtils.rgba(0x000000, 160));
            RenderUtils.circle(context, secondaryX, dotY, 3.2F, secondary);

            // 1.0f accent border: highlighted when selected, brightening on hover.
            if (active) {
                RenderUtils.glow(context, cardX, cardY, cardWidth, SWATCH_CARD_HEIGHT,
                        SWATCH_CARD_RADIUS, Theme.glow(Math.round(46.0F + 74.0F * pulse)), 3,
                        5.0F + 4.0F * pulse);
                RenderUtils.roundedBorderGradient(context, cardX, cardY, cardWidth,
                        SWATCH_CARD_HEIGHT, SWATCH_CARD_RADIUS, 1.0F,
                        Theme.left(Math.round(235.0F + 20.0F * pulse)),
                        Theme.right(Math.round(235.0F + 20.0F * pulse)));
            } else if (hover) {
                RenderUtils.roundedBorderGradient(context, cardX, cardY, cardWidth,
                        SWATCH_CARD_HEIGHT, SWATCH_CARD_RADIUS, 1.0F,
                        ColorUtils.lerp(Theme.border(), Theme.left(190), 0.75F),
                        ColorUtils.lerp(Theme.border(), Theme.right(190), 0.75F));
            } else {
                RenderUtils.roundedBorder(context, cardX, cardY, cardWidth, SWATCH_CARD_HEIGHT,
                        SWATCH_CARD_RADIUS, 1.0F, Theme.border());
            }
        }
    }

    /** Click feedback pulse for one swatch card, decaying from 1 to 0. */
    private float swatchPulse(int index) {
        Animation animation = this.swatchPulses.computeIfAbsent(index,
                key -> new Animation(7.0F, 0.0F));
        return MathHelper.clamp(animation.get(), 0.0F, 1.0F);
    }

    /** Hit-tests one of the swatch cards inside the currently rendered swatch row. */
    private int swatchIndexAt(Row row, double mouseX, double mouseY) {
        float x = row.x + this.layerOffset;
        float y = row.y - this.scrollOffset;
        int columns = swatchColumns(row.width);
        float cardWidth = swatchCardWidth(row.width);
        for (int index = 0; index < ThemeModule.PRESET_COUNT; index++) {
            int column = index % columns;
            int line = index / columns;
            float cardX = x + column * (cardWidth + SWATCH_CARD_GAP);
            float cardY = y + SWATCH_TOP_PAD + line * (SWATCH_CARD_HEIGHT + SWATCH_CARD_GAP);
            if (isInside(mouseX, mouseY, cardX, cardY, cardWidth, SWATCH_CARD_HEIGHT)) {
                return index;
            }
        }
        return -1;
    }

    /** "Refresh Custom Wallpapers" pill button with a short success readout after a click. */
    private void renderRefreshButton(DrawContext context, TextRenderer textRenderer, Row row,
                                     float x, float y, int mouseX, int mouseY) {
        float buttonX = x + 10.0F;
        float buttonY = y + 2.0F;
        float buttonWidth = row.width - 20.0F;
        float buttonHeight = row.height - 4.0F;
        boolean hover = isInside(mouseX, mouseY, buttonX, buttonY, buttonWidth, buttonHeight);
        RenderUtils.roundedRect(context, buttonX, buttonY, buttonWidth, buttonHeight, 8.0F,
                hover ? Theme.cardHoverBg() : Theme.cardBg());
        RenderUtils.roundedBorder(context, buttonX, buttonY, buttonWidth, buttonHeight, 8.0F,
                1.0F, hover ? Theme.accentBorder(190) : Theme.border());

        float textY = buttonY + (buttonHeight - 8.0F) / 2.0F;
        long elapsed = Util.getMeasuringTimeMs() - this.refreshFlashAt;
        boolean flash = this.refreshFlashAt > 0L && elapsed >= 0L && elapsed < 2200L;
        int count = ThemeTextureManager.customCount();
        String status;
        int statusColor;
        if (flash) {
            float fade = 1.0F - MathHelper.clamp((elapsed - 1500.0F) / 700.0F, 0.0F, 1.0F);
            status = count == 1 ? "Refreshed - 1 found" : "Refreshed - " + count + " found";
            statusColor = Theme.withAlpha(Theme.primary(), Math.round(240.0F * fade));
        } else {
            status = count == 1 ? "1 custom wallpaper" : count + " custom wallpapers";
            statusColor = hover ? TEXT_PRIMARY : TEXT_SECONDARY;
        }
        // Only show the right-hand readout when the title still has comfortable room, so
        // the two labels can never overlap on a narrow or highly scaled window.
        float statusWidth = RenderUtils.textWidth(textRenderer, status);
        float titleRoom = buttonWidth - 20.0F - statusWidth - 8.0F;
        boolean showStatus = titleRoom >= 76.0F;
        String title = RenderUtils.fit(textRenderer, "Refresh Custom Wallpapers",
                showStatus ? titleRoom : buttonWidth - 20.0F);
        RenderUtils.text(context, textRenderer, title, buttonX + 10.0F, textY,
                hover ? 0xFFFFFFFF : TEXT_PRIMARY, true);
        if (showStatus) {
            RenderUtils.text(context, textRenderer, status,
                    buttonX + buttonWidth - 10.0F - statusWidth, textY, statusColor, true);
        }
    }

    private void renderFooter(DrawContext context, TextRenderer textRenderer) {
        float textY = this.panelY + this.panelHeight - 17.0F;
        // The close hint follows the live ClickGUI keybind instead of assuming the default.
        String closeKey = "RSHIFT";
        ModuleManager manager = NovaPremiumClient.getModuleManager();
        ClickGuiModule clickGuiModule = manager == null ? null : manager.get(ClickGuiModule.class);
        if (clickGuiModule != null && clickGuiModule.getKeybind() != KeyNames.NONE) {
            closeKey = clickGuiModule.getKeybindName();
        }
        String hint = "Right-click: settings  |  " + closeKey + ": close";
        float hintWidth = RenderUtils.textWidth(textRenderer, hint);
        float hintX = this.panelX + this.panelWidth - HEADER_PADDING - hintWidth;
        String footer = "Nova Premium v" + NovaPremiumClient.VERSION;
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, footer, hintX - (this.panelX + HEADER_PADDING) - 12.0F),
                this.panelX + HEADER_PADDING, textY, TEXT_SECONDARY, true);
        RenderUtils.text(context, textRenderer, hint, hintX, textY,
                ColorUtils.rgba(0xB0BAC9, 220), true);
    }

    /* ---------------------------------------------------------------- input */

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        layout();
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();

        boolean insideSearch = isInside(mouseX, mouseY, this.searchX, this.searchY, this.searchWidth, this.searchHeight);
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && insideSearch) {
            this.searchFocused = true;
            this.editingText = null;
            return true;
        }
        if (!insideSearch) {
            this.searchFocused = false;
        }
        this.editingText = null;

        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && this.client.world != null
                && isInside(mouseX, mouseY, this.hudButtonX, this.hudButtonY, HUD_BUTTON_WIDTH, HUD_BUTTON_HEIGHT)) {
            ConfigManager.save();
            this.client.setScreen(new HudEditorScreen());
            return true;
        }

        if (this.settingsView) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT
                    && isInside(mouseX, mouseY, this.backX, this.backY, BACK_WIDTH, BACK_HEIGHT)) {
                closeSettings();
                return true;
            }
            float listTop = this.contentY + SETTINGS_LIST_TOP;
            float listBottom = this.contentY + this.contentHeight;
            for (Row row : this.rows) {
                float rowY = row.y - this.scrollOffset;
                if (rowY + row.height < listTop || rowY > listBottom) {
                    continue;
                }
                if (!isInside(mouseX, mouseY, row.x + this.layerOffset, rowY, row.width, row.height)) {
                    continue;
                }
                handleRowClick(row, mouseX, mouseY, button, this.layerOffset);
                return true;
            }
            return true;
        }

        // Segmented All | On filter pill in the content header.
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT
                && isInside(mouseX, mouseY, this.filterX + this.layerOffset, this.filterY,
                FILTER_WIDTH, FILTER_HEIGHT)) {
            boolean enabledOnly = mouseX >= this.filterX + this.layerOffset + FILTER_WIDTH / 2.0F;
            if (enabledOnly != this.filterEnabledOnly) {
                this.filterEnabledOnly = enabledOnly;
                resetGridScroll();
            }
            return true;
        }

        for (Tab tab : this.tabs) {
            if (isInside(mouseX, mouseY, tab.x, tab.y, tab.width, tab.height)) {
                this.category = tab.category;
                this.query = "";
                resetGridScroll();
                this.layer.snapTo(0.0F);
                this.layer.setTarget(1.0F);
                return true;
            }
        }

        // Only cards visible inside the scissored viewport can be clicked, never one that has
        // been scrolled behind the header or the footer.
        if (isInsideGridViewport(mouseX, mouseY)) {
            for (Card card : this.cards) {
                CardGeometry geometry = cardGeometry(card, this.layerOffset);
                float y = geometry.y();
                if (y + card.height < this.gridTop || y > this.gridBottom) {
                    continue;
                }
                if (!isInside(mouseX, mouseY, geometry.x(), y, card.width, card.height)) {
                    continue;
                }
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    // Secondary click slides into the module's settings view.
                    openSettings(card.module);
                    return true;
                }
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    if (!card.module.isToggleable()) {
                        // Configuration-only modules (Theme, ClickGUI) have no meaningful off
                        // state, so a primary click opens their editors instead.
                        openSettings(card.module);
                    } else {
                        // Primary click is a toggle everywhere on the card, including the pill.
                        card.module.toggle();
                    }
                    return true;
                }
                return true;
            }
        }

        return super.mouseClicked(click, doubled);
    }

    private void openSettings(Module module) {
        this.selected = module;
        this.category = module.getCategory();
        this.settingsView = true;
        this.editingText = null;
        this.scrollOffset = 0.0F;
        this.layer.snapTo(0.0F);
        this.layer.setTarget(1.0F);
        if (module instanceof ThemeModule theme) {
            // Re-scan config/nova-premium/themes/ every time the Theme page is opened.
            theme.refreshWallpapers();
        }
    }

    private void closeSettings() {
        this.settingsView = false;
        this.selected = null;
        this.editingText = null;
        this.scrollOffset = 0.0F;
        this.layer.snapTo(0.0F);
        this.layer.setTarget(1.0F);
    }

    private void handleRowClick(Row row, double mouseX, double mouseY, int button, float offset) {
        float baseX = row.x + offset;
        switch (row.kind) {
            case SWATCHES -> {
                int index = swatchIndexAt(row, mouseX, mouseY);
                if (index >= 0 && this.selected instanceof ThemeModule theme) {
                    theme.selectPreset(index);
                    // Smooth click feedback: the selected card flashes a glow ring that decays.
                    Animation pulse = this.swatchPulses.computeIfAbsent(index,
                            key -> new Animation(7.0F, 0.0F));
                    pulse.snapTo(1.0F);
                    pulse.setTarget(0.0F);
                }
            }
            case REFRESH -> {
                if (this.selected instanceof ThemeModule theme) {
                    theme.refreshWallpapers();
                    this.refreshFlashAt = Util.getMeasuringTimeMs();
                }
            }
            case KEYBIND -> {
                if (!this.selected.isListeningForBind()
                        && NovaPremiumClient.getModuleManager() != null) {
                    NovaPremiumClient.getModuleManager().clearKeybindListening();
                }
                this.selected.setListeningForBind(!this.selected.isListeningForBind());
            }
            case TEXT -> this.editingText = (TextSetting) row.setting;
            case BOOLEAN -> ((BooleanSetting) row.setting).toggle();
            case MODE -> {
                ModeSetting setting = (ModeSetting) row.setting;
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    setting.cycleBack();
                } else {
                    setting.cycle();
                }
            }
            case SLIDER -> {
                this.dragSetting = row.setting;
                this.dragChannel = -1;
                this.dragTrackX = baseX + 10.0F;
                this.dragTrackWidth = row.width - 20.0F;
                applyDrag(mouseX);
            }
            case COLOR -> {
                ColorSetting setting = (ColorSetting) row.setting;
                PickerGeometry geometry = pickerGeometry(row, baseX, row.y - this.scrollOffset);
                if (isInside(mouseX, mouseY, geometry.squareX(), geometry.squareY(),
                        geometry.squareSize(), geometry.squareSize())) {
                    beginPickerDrag(setting, 0, geometry, mouseX, mouseY);
                } else if (isInside(mouseX, mouseY, geometry.hueX(), geometry.squareY(),
                        PICKER_BAR, geometry.squareSize())) {
                    beginPickerDrag(setting, 1, geometry, mouseX, mouseY);
                } else if (isInside(mouseX, mouseY, geometry.alphaX(), geometry.squareY(),
                        PICKER_BAR, geometry.squareSize())) {
                    beginPickerDrag(setting, 2, geometry, mouseX, mouseY);
                }
            }
            default -> {
            }
        }
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (this.dragPicker != null) {
                applyPickerDrag(click.x(), click.y());
                return true;
            }
            if (this.dragSetting != null) {
                applyDrag(click.x());
                return true;
            }
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (this.settingsView && this.selected != null && this.maxScroll > 0.0F
                && isInside(mouseX, mouseY, this.contentX, this.contentY, this.contentWidth, this.contentHeight)) {
            this.scrollOffset = MathHelper.clamp(
                    this.scrollOffset - (float) verticalAmount * 18.0F, 0.0F, this.maxScroll);
            return true;
        }
        if (!this.settingsView && this.gridMaxScroll > 0.0F
                && isInsideGridViewport(mouseX, mouseY)) {
            // Scroll the target so quick wheel bursts accumulate instead of fighting the easing.
            float target = this.gridScrollAnimation.getTarget() - (float) verticalAmount * SCROLL_STEP;
            this.gridScrollAnimation.setTarget(MathHelper.clamp(target, 0.0F, this.gridMaxScroll));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (this.dragPicker != null) {
            this.dragPicker = null;
            this.dragPickerGeometry = null;
            ConfigManager.save();
            return true;
        }
        if (this.dragSetting != null) {
            this.dragSetting = null;
            this.dragChannel = -1;
            ConfigManager.save();
            return true;
        }
        return super.mouseReleased(click);
    }

    private void applyDrag(double mouseX) {
        if (this.dragTrackWidth <= 0.0F || this.dragSetting == null) {
            return;
        }
        float ratio = MathHelper.clamp((float) (mouseX - this.dragTrackX) / this.dragTrackWidth, 0.0F, 1.0F);
        if (this.dragSetting instanceof SliderSetting slider && this.dragChannel < 0) {
            slider.setFromRatio(ratio);
        } else if (this.dragSetting instanceof ColorSetting color && this.dragChannel >= 0) {
            color.setChannel(this.dragChannel, ratio);
        }
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.getKeycode();

        // Swallow repeats of the key that opened the screen before they can reach search,
        // keybind listening, text editing or the close toggle. A missed release costs one
        // swallowed press and is cleared by that press's release; it never locks the GUI.
        if (key == this.ignoreToggleKey) {
            return true;
        }

        if (this.editingText != null) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
                this.editingText = null;
                ConfigManager.save();
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                String value = this.editingText.getValue();
                if (!value.isEmpty()) {
                    this.editingText.setValue(value.substring(0, value.length() - 1));
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_SPACE) {
                typeIntoLabel(' ');
                return true;
            }
            if (key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z) {
                typeIntoLabel((char) ('a' + (key - GLFW.GLFW_KEY_A)));
                return true;
            }
            if (key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9) {
                typeIntoLabel((char) ('0' + (key - GLFW.GLFW_KEY_0)));
                return true;
            }
            if (key == GLFW.GLFW_KEY_MINUS) {
                typeIntoLabel('-');
            }
            return true;
        }

        Module listening = listeningModule();
        if (listening != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE) {
                listening.setKeybind(KeyNames.NONE);
            } else {
                listening.setKeybind(key);
            }
            listening.setListeningForBind(false);
            ConfigManager.save();
            return true;
        }

        if (this.searchFocused) {
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (!this.query.isEmpty()) {
                    this.query = this.query.substring(0, this.query.length() - 1);
                    resetGridScroll();
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
                this.searchFocused = false;
                return true;
            }
            if (key == GLFW.GLFW_KEY_SPACE) {
                this.query += " ";
                resetGridScroll();
                return true;
            }
            if (key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z) {
                this.query += (char) ('a' + (key - GLFW.GLFW_KEY_A));
                resetGridScroll();
                return true;
            }
            if (key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9) {
                this.query += (char) ('0' + (key - GLFW.GLFW_KEY_0));
                resetGridScroll();
                return true;
            }
        }

        // The configured ClickGUI key leaves the whole GUI; ESC backs out one layer. Closing
        // restores the title screen when the GUI was opened from it.
        if (NovaPremiumClient.isClickGuiKey(key)) {
            closeToReturn();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (this.settingsView) {
                closeSettings();
                return true;
            }
            closeToReturn();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean keyReleased(KeyInput input) {
        if (input.getKeycode() == this.ignoreToggleKey) {
            this.ignoreToggleKey = -1;
            return true;
        }
        return super.keyReleased(input);
    }

    @Override
    public void removed() {
        ConfigManager.save();
        super.removed();
    }

    private void typeIntoLabel(char character) {
        if (this.editingText != null) {
            this.editingText.setValue(this.editingText.getValue() + character);
        }
    }

    private Module listeningModule() {
        if (NovaPremiumClient.getModuleManager() == null) {
            return null;
        }
        for (Module module : NovaPremiumClient.getModuleManager().getModules()) {
            if (module.isListeningForBind()) {
                return module;
            }
        }
        return null;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /* ---------------------------------------------------------------- models */

    private record Tab(Category category, float x, float y, float width, float height) {
    }

    private record Card(Module module, float x, float y, float width, float height) {
    }

    private record CardGeometry(float x, float y, float textX, float textRight,
                                float switchX, boolean showSwitch) {
    }

    /** One colour row's square, hue bar and alpha ramp, shared by painting and hit-testing. */
    private record PickerGeometry(float squareX, float squareY, float squareSize,
                                  float hueX, float alphaX) {
    }

    private enum RowKind { SWATCHES, REFRESH, KEYBIND, TEXT, BOOLEAN, MODE, SLIDER, COLOR }

    private record Row(RowKind kind, Setting setting, float x, float y, float width, float height) {
    }

    private static boolean isInside(double mouseX, double mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}

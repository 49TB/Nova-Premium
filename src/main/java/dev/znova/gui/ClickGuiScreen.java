package dev.znova.gui;

import dev.znova.ZNovaClient;
import dev.znova.config.ConfigManager;
import dev.znova.module.Category;
import dev.znova.module.Module;
import dev.znova.module.setting.BooleanSetting;
import dev.znova.module.setting.ColorSetting;
import dev.znova.module.setting.ModeSetting;
import dev.znova.module.setting.Setting;
import dev.znova.module.setting.SliderSetting;
import dev.znova.module.setting.TextSetting;
import dev.znova.module.modules.ThemeModule;
import dev.znova.util.Animation;
import dev.znova.util.Brand;
import dev.znova.util.ColorUtils;
import dev.znova.util.KeyNames;
import dev.znova.util.RenderUtils;
import dev.znova.util.Theme;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gui.Click;
import net.minecraft.text.Text;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.gui.screen.Screen;

/**
 * The zNova ClickGUI: a centered, rounded glass window in the style of modern client menus.
 * <p>
 * The primary layer shows a search bar, a category sidebar and one smoothly scrolling grid of
 * module cards with their toggle switches. Left-clicking a normal card toggles its module in
 * place (configuration-only cards such as Theme open their settings instead); right-clicking a
 * card slides the content area to a secondary settings layer with a back button, the
 * universal keybind and every module setting, including a 2D saturation/brightness colour
 * picker with a hue bar and an alpha ramp. A HUD editor button in the header opens the
 * drag-and-drop HUD layout screen.
 * <p>
 * Layout is band based: the category header, the scrollable grid viewport and the footer each
 * own a fixed strip of the window. Cards are clipped to the viewport with a scissor, so they
 * scroll without ever painting over the header or the footer, and a slim scrollbar appears at
 * the right edge only while the list is taller than the viewport.
 */
public final class ClickGuiScreen extends Screen {
    private static final float SIDEBAR_WIDTH = 144.0F;
    private static final float HEADER_HEIGHT = 46.0F;
    private static final float FOOTER_HEIGHT = 24.0F;
    private static final float CARD_HEIGHT = 52.0F;
    private static final float CARD_GAP = 6.0F;
    private static final float PANEL_MAX_WIDTH = 620.0F;
    private static final float PANEL_MAX_HEIGHT = 404.0F;
    private static final float GRID_HEADER_HEIGHT = 22.0F;
    private static final float TWO_COLUMN_THRESHOLD = 380.0F;
    private static final float SCROLL_STEP = 50.0F;
    private static final float SCROLLBAR_GUTTER = 7.0F;
    private static final float SCROLLBAR_WIDTH = 2.5F;
    private static final float SCROLLBAR_MIN_THUMB = 16.0F;
    private static final float SCROLL_EPSILON = 0.5F;

    private static final float ROW_KEYBIND = 24.0F;
    private static final float ROW_BOOLEAN = 22.0F;
    private static final float ROW_SLIDER = 26.0F;
    private static final float ROW_COLOR = 90.0F;

    /** Side of the saturation/brightness square inside a colour row. */
    private static final float PICKER_SQUARE = 62.0F;
    /** Width of the hue and alpha bars beside the square. */
    private static final float PICKER_BAR = 8.0F;
    /** Gap between the square and each bar. */
    private static final float PICKER_GAP = 6.0F;
    /** Distance from the top of a colour row to the top of the picker. */
    private static final float PICKER_TOP = 16.0F;
    /** Bands used to rasterise the hue and alpha bars. */
    private static final int PICKER_BANDS = 32;

    private static final float COSMETICS_BANNER = 44.0F;
    private static final float COSMETICS_TILE = 46.0F;
    private static final float COSMETICS_GAP = 6.0F;
    /** Preview names, paired with a single-glyph icon that fits the default font. */
    private static final String[][] COSMETICS_FEATURES = {
            {"C", "Custom Capes"},
            {"P", "Companions"},
            {"K", "Cloaks"},
            {"H", "Hats"},
            {"W", "Wings"},
            {"S", "Custom Sky"},
            {"T", "Custom Block/Item Textures"}
    };

    private static final float HUD_BUTTON_WIDTH = 50.0F;
    private static final float HUD_BUTTON_HEIGHT = 18.0F;
    private static final float BACK_WIDTH = 46.0F;
    private static final float BACK_HEIGHT = 18.0F;
    private static final float SWITCH_WIDTH = 26.0F;
    private static final float SWITCH_HEIGHT = 14.0F;
    private static final float SWITCH_MARGIN = 9.0F;
    private static final float SETTINGS_SWITCH_MARGIN = 34.0F;
    private static final float SETTINGS_SWITCH_TOP = 4.0F;

    private static final float COMPACT_CARD_WIDTH = 140.0F;

    private final Animation layer = new Animation(20.0F, 1.0F);
    private final Map<Module, Animation> toggleAnimations = new HashMap<>();
    private Screen returnScreen;
    /** The key that opened this GUI, ignored until it is released so key-repeat cannot close it. */
    private int ignoreToggleKey = -1;

    private Category category = Category.VISUAL;
    private Module selected;
    private boolean settingsView;

    private String query = "";
    private boolean searchFocused;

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

    private float searchX;
    private float searchY;
    private float searchWidth;
    private float searchHeight;
    private float hudButtonX;
    private float hudButtonY;
    private float backX;
    private float backY;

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

    private final Animation gridScrollAnimation = new Animation(18.0F);
    private float gridScroll;
    private float gridMaxScroll;

    private float scrollOffset;
    private float maxScroll;
    private float layerOffset;
    private TextSetting editingText;

    public ClickGuiScreen() {
        super(Text.literal("zNova"));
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
        ZNovaClient.suppressClickGuiBindUntilRelease();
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
        }
    }

    /* --------------------------------------------------------------- layout */

    private void layout() {
        float availableWidth = Math.max(220.0F, this.width - 32.0F);
        float availableHeight = Math.max(180.0F, this.height - 32.0F);
        this.panelWidth = Math.min(PANEL_MAX_WIDTH, availableWidth);
        this.panelHeight = Math.min(PANEL_MAX_HEIGHT, availableHeight);
        this.panelX = (this.width - this.panelWidth) / 2.0F;
        this.panelY = (this.height - this.panelHeight) / 2.0F;

        this.sidebarWidth = this.panelWidth < 380.0F ? 112.0F : SIDEBAR_WIDTH;
        this.contentX = this.panelX + this.sidebarWidth + 14.0F;
        this.contentY = this.panelY + HEADER_HEIGHT + 2.0F;
        this.contentWidth = Math.max(40.0F, this.panelWidth - this.sidebarWidth - 28.0F);
        this.contentHeight = Math.max(80.0F, this.panelHeight - HEADER_HEIGHT - FOOTER_HEIGHT - 10.0F);

        this.searchHeight = 18.0F;
        float titleSpace = this.panelWidth >= 430.0F ? 96.0F : 48.0F;
        this.searchWidth = MathHelper.clamp(
                this.panelWidth - 16.0F - HUD_BUTTON_WIDTH - 8.0F - 24.0F - titleSpace,
                80.0F, 158.0F);
        this.hudButtonX = this.panelX + this.panelWidth - 16.0F - HUD_BUTTON_WIDTH;
        this.hudButtonY = this.panelY + 14.0F;
        this.searchX = this.hudButtonX - 8.0F - this.searchWidth;
        this.searchY = this.panelY + 14.0F;

        this.backX = this.contentX;
        this.backY = this.contentY;

        // Band layout: header, one scrollable grid viewport, footer strip.
        this.gridTop = this.contentY + GRID_HEADER_HEIGHT;
        this.gridBottom = Math.max(this.gridTop + CARD_HEIGHT, this.contentY + this.contentHeight - 2.0F);
        this.gridWidth = Math.max(40.0F, this.contentWidth - SCROLLBAR_GUTTER);

        this.tabs.clear();
        // Seven categories instead of four: shrink the tab strip on short windows so it can
        // never run under the footer, while keeping the 28px row on normal resolutions.
        int tabCount = Category.values().length;
        float tabSpace = Math.max(40.0F,
                this.panelHeight - HEADER_HEIGHT - FOOTER_HEIGHT - 12.0F);
        float tabHeight = MathHelper.clamp((tabSpace - (tabCount - 1) * 3.0F) / tabCount,
                12.0F, 28.0F);
        float tabY = this.panelY + HEADER_HEIGHT + 8.0F;
        for (Category value : Category.values()) {
            this.tabs.add(new Tab(value, this.panelX + 8.0F, tabY, this.sidebarWidth - 16.0F, tabHeight));
            tabY += tabHeight + 3.0F;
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
        if (isCosmeticsPreview()) {
            layoutCosmetics();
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

    /** The Cosmetics tab is a curated preview until its modules land. */
    private boolean isCosmeticsPreview() {
        return this.category == Category.COSMETICS && this.query.trim().isEmpty();
    }

    private void layoutCosmetics() {
        this.matchCount = COSMETICS_FEATURES.length;
        int columns = cosmeticsColumns(this.gridWidth);
        int rows = (COSMETICS_FEATURES.length + columns - 1) / columns;
        float blockHeight = COSMETICS_BANNER + 10.0F + rows * COSMETICS_TILE
                + (rows - 1) * COSMETICS_GAP;
        float viewport = Math.max(0.0F, this.gridBottom - this.gridTop);
        this.gridMaxScroll = Math.max(0.0F, blockHeight - viewport);
    }

    private static int cosmeticsColumns(float width) {
        return width >= 250.0F ? 2 : 1;
    }

    private static int presetColumns(float width) {
        return width >= 300.0F ? 3 : 2;
    }

    private static float presetRowHeight(float width) {
        int columns = presetColumns(width);
        int rows = (ThemeModule.PRESET_COUNT + columns - 1) / columns;
        return 12.0F + rows * 22.0F + (rows - 1) * 4.0F + 10.0F;
    }

    private void layoutRows() {
        this.rows.clear();
        if (!this.settingsView || this.selected == null) {
            this.maxScroll = 0.0F;
            this.scrollOffset = 0.0F;
            return;
        }
        float x = this.contentX;
        float listTop = this.contentY + 30.0F;
        float width = this.contentWidth;
        float y = listTop;

        ThemeModule theme = this.selected instanceof ThemeModule module ? module : null;
        if (theme != null) {
            // The preset chips replace both the (meaningless) global keybind and the plain
            // mode row: six swatches are far easier to read than cycling a single chip.
            float presetHeight = presetRowHeight(width);
            this.rows.add(new Row(RowKind.PRESETS, null, x, y, width, presetHeight));
            y += presetHeight + 2.0F;
        } else {
            this.rows.add(new Row(RowKind.KEYBIND, null, x, y, width, ROW_KEYBIND));
            y += ROW_KEYBIND + 2.0F;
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
                y += ROW_BOOLEAN + 2.0F;
            } else if (setting instanceof BooleanSetting) {
                this.rows.add(new Row(RowKind.BOOLEAN, setting, x, y, width, ROW_BOOLEAN));
                y += ROW_BOOLEAN + 2.0F;
            } else if (setting instanceof SliderSetting) {
                this.rows.add(new Row(RowKind.SLIDER, setting, x, y, width, ROW_SLIDER));
                y += ROW_SLIDER + 2.0F;
            } else if (setting instanceof ModeSetting) {
                this.rows.add(new Row(RowKind.MODE, setting, x, y, width, ROW_BOOLEAN));
                y += ROW_BOOLEAN + 2.0F;
            } else if (setting instanceof ColorSetting) {
                this.rows.add(new Row(RowKind.COLOR, setting, x, y, width, ROW_COLOR));
                y += ROW_COLOR + 2.0F;
            }
        }

        float totalHeight = Math.max(0.0F, y - 2.0F - listTop);
        float viewport = Math.max(0.0F, this.contentHeight - 32.0F);
        this.maxScroll = Math.max(0.0F, totalHeight - viewport);
        this.scrollOffset = MathHelper.clamp(this.scrollOffset, 0.0F, this.maxScroll);
    }

    /** Advances the smooth grid scroll once per rendered frame. */
    private void updateGridScroll() {
        this.gridScrollAnimation.setTarget(MathHelper.clamp(
                this.gridScrollAnimation.getTarget(), 0.0F, this.gridMaxScroll));
        this.gridScroll = MathHelper.clamp(this.gridScrollAnimation.get(), 0.0F, this.gridMaxScroll);
    }

    /** Glides back to the top; used when the category or the search query changes. */
    private void resetGridScroll() {
        this.gridScrollAnimation.setTarget(0.0F);
    }

    private List<Module> filtered() {
        List<Module> result = new ArrayList<>();
        if (ZNovaClient.getModuleManager() == null) {
            return result;
        }
        String needle = this.query.trim().toLowerCase();
        // A search in the top bar is global; the category filter only applies when empty.
        List<Module> source = needle.isEmpty()
                ? ZNovaClient.getModuleManager().getModules(this.category)
                : ZNovaClient.getModuleManager().getModules();
        for (Module module : source) {
            if (needle.isEmpty()
                    || module.getName().toLowerCase().contains(needle)
                    || module.getDescription().toLowerCase().contains(needle)) {
                result.add(module);
            }
        }
        return result;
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
        layout();
        super.render(context, mouseX, mouseY, deltaTicks);
        TextRenderer textRenderer = this.client.textRenderer;

        // Dim the world so the glass window reads as a modal.
        context.fill(0, 0, this.width, this.height, ColorUtils.rgba(0x04040A, 120));

        RenderUtils.glow(context, this.panelX, this.panelY, this.panelWidth, this.panelHeight, 14.0F,
                Theme.primary(24), 4, 9.0F);
        RenderUtils.roundedRect(context, this.panelX, this.panelY, this.panelWidth, this.panelHeight, 13.0F,
                ColorUtils.rgba(0x0B0B13, 244));
        RenderUtils.roundedBorderGradient(context, this.panelX, this.panelY, this.panelWidth, this.panelHeight,
                13.0F, 1.0F, Theme.left(52), Theme.right(52));
        RenderUtils.hairline(context, this.panelX + 28.0F, this.panelY + 1.2F, this.panelWidth - 56.0F,
                ColorUtils.rgba(0xFFFFFF, 30));

        renderHeader(context, textRenderer, mouseX, mouseY);
        renderSidebar(context, textRenderer, mouseX, mouseY);

        float eased = this.layer.get();
        float offset = (1.0F - eased) * 10.0F;
        this.layerOffset = offset;
        if (this.settingsView) {
            renderSettings(context, textRenderer, mouseX, mouseY, offset);
        } else {
            renderGrid(context, textRenderer, mouseX, mouseY, offset);
        }

        renderFooter(context, textRenderer);
    }

    private void renderHeader(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY) {
        RenderUtils.text(context, textRenderer, "zNova", this.panelX + 16.0F, this.panelY + 11.0F, 0xFFF7FDFF, false);
        if (this.panelWidth >= 430.0F) {
            float wordmarkWidth = textRenderer.getWidth("zNova");
            RenderUtils.text(context, textRenderer, "CLIENT", this.panelX + 21.0F + wordmarkWidth,
                    this.panelY + 13.0F, ColorUtils.rgba(0x6C7787, 210), false);
        }
        RenderUtils.roundedHorizontalGradient(context, this.panelX + 16.0F, this.panelY + 24.0F,
                14.0F, 1.5F, 0.75F, Theme.left(220), Theme.right(220));

        boolean searchHover = isInside(mouseX, mouseY, this.searchX, this.searchY, this.searchWidth, this.searchHeight);
        RenderUtils.roundedRect(context, this.searchX, this.searchY, this.searchWidth, this.searchHeight, 6.0F,
                ColorUtils.rgba(0xFFFFFF, this.searchFocused ? 20 : searchHover ? 16 : 9));
        int searchAccent = this.searchFocused ? 135 : searchHover ? 70 : 32;
        RenderUtils.roundedBorderGradient(context, this.searchX, this.searchY, this.searchWidth, this.searchHeight,
                6.0F, 1.0F, Theme.left(searchAccent), Theme.right(searchAccent));

        String field;
        int fieldColor;
        if (this.query.isEmpty() && !this.searchFocused) {
            field = "Search modules";
            fieldColor = ColorUtils.rgba(0x7C8797, 230);
        } else {
            boolean caret = this.searchFocused && System.currentTimeMillis() / 500L % 2L == 0L;
            field = this.query + (caret ? "|" : "");
            fieldColor = 0xFFF2FBFF;
        }
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, field, this.searchWidth - 16.0F),
                this.searchX + 7.0F, this.searchY + 5.0F, fieldColor, false);

        // The HUD editor needs a world to preview elements against; keep the button visible
        // but inert and dimmed on the title screen.
        boolean hudAvailable = this.client.world != null;
        boolean hudHover = hudAvailable && isInside(mouseX, mouseY, this.hudButtonX, this.hudButtonY,
                HUD_BUTTON_WIDTH, HUD_BUTTON_HEIGHT);
        RenderUtils.roundedRect(context, this.hudButtonX, this.hudButtonY, HUD_BUTTON_WIDTH, HUD_BUTTON_HEIGHT, 5.0F,
                Theme.primary(hudAvailable ? (hudHover ? 58 : 26) : 10));
        RenderUtils.roundedBorder(context, this.hudButtonX, this.hudButtonY, HUD_BUTTON_WIDTH, HUD_BUTTON_HEIGHT,
                5.0F, 1.0F, Theme.primary(hudAvailable ? (hudHover ? 150 : 60) : 26));
        RenderUtils.textCentered(context, textRenderer, "HUD", this.hudButtonX + HUD_BUTTON_WIDTH / 2.0F,
                this.hudButtonY + 5.0F, Theme.primary(hudAvailable ? 245 : 70), false);

        RenderUtils.hairline(context, this.panelX + 8.0F, this.panelY + HEADER_HEIGHT - 2.0F,
                this.panelWidth - 16.0F, ColorUtils.rgba(0xFFFFFF, 16));
    }

    private void renderSidebar(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY) {
        RenderUtils.roundedRect(context, this.panelX + this.sidebarWidth, this.panelY + HEADER_HEIGHT + 4.0F,
                1.0F, this.panelHeight - HEADER_HEIGHT - FOOTER_HEIGHT - 12.0F, 0.5F,
                ColorUtils.rgba(0xFFFFFF, 14));

        for (Tab tab : this.tabs) {
            boolean active = tab.category == this.category;
            boolean hover = isInside(mouseX, mouseY, tab.x, tab.y, tab.width, tab.height);
            if (active) {
                RenderUtils.roundedRect(context, tab.x, tab.y, tab.width, tab.height, 7.0F,
                        Theme.primary(32));
                RenderUtils.roundedBorderGradient(context, tab.x, tab.y, tab.width, tab.height, 7.0F, 1.0F,
                        Theme.left(80), Theme.right(80));
                float railY = tab.y + Math.max(3.0F, (tab.height - 14.0F) / 2.0F);
                RenderUtils.roundedRect(context, tab.x + 3.0F, railY, 2.0F,
                        Math.max(6.0F, tab.height - 14.0F), 1.0F, Theme.primary());
            } else if (hover) {
                RenderUtils.roundedRect(context, tab.x, tab.y, tab.width, tab.height, 7.0F,
                        ColorUtils.rgba(0xFFFFFF, 10));
            }

            // On a very narrow window the icon and count give way so the full name still fits.
            boolean compact = tab.width < 108.0F || tab.height < 20.0F;
            float labelX = compact ? tab.x + 10.0F : tab.x + 31.0F;
            float textY = tab.y + (tab.height - 8.0F) / 2.0F;
            if (!compact) {
                float iconY = tab.y + (tab.height - 16.0F) / 2.0F;
                RenderUtils.roundedRect(context, tab.x + 9.0F, iconY, 16.0F, 16.0F, 4.0F,
                        Theme.primary(active ? 68 : 26));
                RenderUtils.textCentered(context, textRenderer, tab.category.getIcon(), tab.x + 17.0F,
                        iconY + 4.0F, Theme.primary(), false);
            }

            int count = ZNovaClient.getModuleManager() == null ? 0
                    : ZNovaClient.getModuleManager().getModules(tab.category).size();
            String countText = tab.category == Category.COSMETICS ? "SOON" : String.valueOf(count);
            float countX = tab.x + tab.width - 8.0F - textRenderer.getWidth(countText);
            // The label gets its own column that always ends before the count.
            float labelEnd = compact ? tab.x + tab.width - 10.0F : countX - 6.0F;
            String label = RenderUtils.fit(textRenderer, tab.category.getDisplayName(), labelEnd - labelX);
            RenderUtils.text(context, textRenderer, label, labelX, textY,
                    ColorUtils.rgba(active ? 0xF2FBFF : 0x9AA5B5, 235), false);
            if (!compact) {
                int countColor = active
                        ? Theme.withAlpha(Theme.primary(), 230)
                        : ColorUtils.rgba(0x6C7787, 190);
                RenderUtils.text(context, textRenderer, countText, countX, textY, countColor, false);
            }
        }
    }

    private void renderGrid(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY, float offset) {
        updateGridScroll();

        String heading = this.query.isEmpty() ? this.category.getDisplayName() : "Search";
        RenderUtils.text(context, textRenderer, heading, this.contentX + offset, this.contentY + 2.0F,
                0xFFF7FDFF, false);
        if (this.query.isEmpty()) {
            String summary;
            if (isCosmeticsPreview()) {
                summary = "Preview";
            } else {
                summary = this.matchCount == 1 ? "1 module" : this.matchCount + " modules";
            }
            RenderUtils.text(context, textRenderer, summary,
                    this.contentX + this.contentWidth - textRenderer.getWidth(summary) + offset,
                    this.contentY + 3.0F, ColorUtils.rgba(0x6C7787, 210), false);
        }

        // Scissor exactly the grid viewport: cards can never paint over the header above it
        // or the footer below it, no matter how far they are scrolled.
        int clipLeft = (int) Math.floor(this.contentX);
        int clipTop = (int) Math.floor(this.gridTop);
        int clipRight = (int) Math.ceil(this.contentX + this.gridWidth);
        int clipBottom = (int) Math.floor(this.gridBottom);
        context.enableScissor(clipLeft, clipTop, clipRight, clipBottom);

        float viewportHeight = this.gridBottom - this.gridTop;
        boolean inViewport = isInsideGridViewport(mouseX, mouseY);

        if (isCosmeticsPreview()) {
            renderCosmetics(context, textRenderer, offset);
        } else {
            if (this.cards.isEmpty()) {
                String empty = this.query.isEmpty() ? "No modules in this category" : "No modules match \"" + this.query + "\"";
                RenderUtils.textCentered(context, textRenderer,
                        RenderUtils.fit(textRenderer, empty, this.contentWidth - 20.0F),
                        this.contentX + this.contentWidth / 2.0F + offset,
                        this.gridTop + viewportHeight / 2.0F - 4.0F,
                        ColorUtils.rgba(0x7C8797, 220), false);
            }

            for (Card card : this.cards) {
                CardGeometry geometry = cardGeometry(card, offset);
                float x = geometry.x();
                float y = geometry.y();
                if (y + card.height < this.gridTop || y > this.gridBottom) {
                    continue;
                }
                boolean hover = inViewport && isInside(mouseX, mouseY, x, y, card.width, card.height);
                boolean on = card.module.isEnabled();
                float switchAmount = switchAmount(card.module);
                int accent = Theme.primary();

                if (on && Theme.gradient()) {
                    RenderUtils.roundedHorizontalGradient(context, x, y, card.width, card.height, 9.0F,
                            Theme.left(hover ? 26 : 18), Theme.right(hover ? 26 : 18));
                } else {
                    int fill = on
                            ? Theme.withAlpha(accent, 20)
                            : ColorUtils.rgba(0xFFFFFF, hover ? 16 : 8);
                    RenderUtils.roundedRect(context, x, y, card.width, card.height, 9.0F, fill);
                }
                if (on && Theme.gradient()) {
                    RenderUtils.roundedBorderGradient(context, x, y, card.width, card.height, 9.0F, 1.0F,
                            Theme.left(hover ? 120 : 78), Theme.right(hover ? 120 : 78));
                } else {
                    RenderUtils.roundedBorder(context, x, y, card.width, card.height, 9.0F, 1.0F,
                            on ? Theme.withAlpha(accent, hover ? 120 : 78)
                                    : ColorUtils.rgba(0xFFFFFF, hover ? 26 : 11));
                }

                if (on) {
                    RenderUtils.roundedRect(context, x + 1.0F, y + 12.0F, 2.0F, card.height - 24.0F, 1.0F,
                            Theme.primary(230));
                }

                float iconX = x + 9.0F;
                float iconY = y + 9.0F;
                RenderUtils.roundedRect(context, iconX, iconY, 24.0F, 24.0F, 7.0F,
                        Theme.withAlpha(accent, on ? 58 : 22));
                RenderUtils.roundedBorder(context, iconX, iconY, 24.0F, 24.0F, 7.0F, 1.0F,
                        Theme.withAlpha(accent, on ? 95 : 32));
                RenderUtils.textCentered(context, textRenderer, card.module.getCategory().getIcon(),
                        iconX + 12.0F, iconY + 8.0F, Theme.primary(), false);

                float textX = geometry.textX();
                // The card is deliberately just the icon, the title, a wrapped description and
                // the toggle. Right-click is the only settings affordance, so the gear is gone
                // and the description owns the space it freed. On a very narrow panel the
                // switch is dropped (right-click still opens settings) instead of colliding.
                boolean compact = geometry.compact();
                float switchX = geometry.switchX();
                float textRight = geometry.textRight();

                RenderUtils.text(context, textRenderer,
                        RenderUtils.fit(textRenderer, card.module.getName(), textRight - textX),
                        textX, y + 8.0F, 0xFFF7FDFF, false);

                // Word-wrapped, never cut mid-word: whatever does not fit is ellipsised on the
                // last line instead of vanishing halfway through a sentence.
                List<String> description = new ArrayList<>();
                wrapInto(description, textRenderer, card.module.getDescription(), textRight - textX, 3);
                for (int line = 0; line < description.size(); line++) {
                    RenderUtils.text(context, textRenderer, description.get(line),
                            textX, y + 21.0F + line * 9.0F, ColorUtils.rgba(0x8B95A6, 215), false);
                }

                if (!compact && card.module.isToggleable()) {
                    drawSwitch(context, switchX, y + (card.height - SWITCH_HEIGHT) / 2.0F,
                            SWITCH_WIDTH, SWITCH_HEIGHT, switchAmount);
                }
            }
        }

        context.disableScissor();
        renderScrollbar(context);
    }

    /**
     * The Cosmetics coming-soon board: a hero banner plus one tile per announced feature.
     * Tiles are decorative (no module exists yet), so they deliberately have no click action.
     */
    private void renderCosmetics(DrawContext context, TextRenderer textRenderer, float offset) {
        float x = this.contentX + offset;
        float top = this.gridTop - this.gridScroll;
        float width = this.gridWidth;

        RenderUtils.roundedRect(context, x, top, width, COSMETICS_BANNER, 9.0F, Theme.primary(14));
        RenderUtils.roundedBorderGradient(context, x, top, width, COSMETICS_BANNER, 9.0F, 1.0F,
                Theme.left(58), Theme.right(58));
        RenderUtils.text(context, textRenderer, "Coming Soon", x + 12.0F, top + 9.0F, 0xFFF7FDFF, false);
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, "Style beyond vanilla - capes, companions and more.", width - 24.0F),
                x + 12.0F, top + 23.0F, ColorUtils.rgba(0x8B95A6, 220), false);

        int columns = cosmeticsColumns(this.gridWidth);
        float tileWidth = (this.gridWidth - (columns - 1) * COSMETICS_GAP) / columns;
        float tilesTop = top + COSMETICS_BANNER + 10.0F;
        for (int index = 0; index < COSMETICS_FEATURES.length; index++) {
            int column = index % columns;
            int line = index / columns;
            float tileX = this.contentX + offset + column * (tileWidth + COSMETICS_GAP);
            float tileY = tilesTop + line * (COSMETICS_TILE + COSMETICS_GAP);
            String icon = COSMETICS_FEATURES[index][0];
            String name = COSMETICS_FEATURES[index][1];

            RenderUtils.roundedRect(context, tileX, tileY, tileWidth, COSMETICS_TILE, 7.0F,
                    ColorUtils.rgba(0xFFFFFF, 7));
            RenderUtils.roundedBorder(context, tileX, tileY, tileWidth, COSMETICS_TILE, 7.0F, 1.0F,
                    Theme.primary(28));
            RenderUtils.roundedRect(context, tileX + 8.0F, tileY + 10.0F, 26.0F, 26.0F, 7.0F,
                    Theme.primary(22));
            RenderUtils.roundedBorder(context, tileX + 8.0F, tileY + 10.0F, 26.0F, 26.0F, 7.0F, 1.0F,
                    Theme.primary(48));
            RenderUtils.textCentered(context, textRenderer, icon, tileX + 21.0F, tileY + 19.0F,
                    Theme.primary(), false);

            RenderUtils.text(context, textRenderer,
                    RenderUtils.fit(textRenderer, name, tileWidth - 46.0F),
                    tileX + 42.0F, tileY + 12.0F, 0xFFF1F8FF, false);
            RenderUtils.text(context, textRenderer, "SOON", tileX + 42.0F, tileY + 26.0F,
                    Theme.primary(175), false);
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
                SCROLLBAR_WIDTH / 2.0F, ColorUtils.rgba(0xFFFFFF, 10));
        RenderUtils.roundedRect(context, trackX, thumbY, SCROLLBAR_WIDTH, thumbHeight,
                SCROLLBAR_WIDTH / 2.0F, Theme.primary(105));
        RenderUtils.roundedRect(context, trackX + 0.5F, thumbY + 1.0F, SCROLLBAR_WIDTH - 1.0F,
                Math.max(1.0F, thumbHeight - 2.0F), (SCROLLBAR_WIDTH - 1.0F) / 2.0F,
                ColorUtils.rgba(0xFFFFFF, 55));
    }

    /**
     * One authoritative card geometry for both painting and hit-testing. Keeping this in one
     * place means a compact card cannot draw a switch that its mouse handler refuses to move.
     */
    private CardGeometry cardGeometry(Card card, float offset) {
        float x = card.x + offset;
        float y = card.y - this.gridScroll;
        float switchX = x + card.width - SWITCH_WIDTH - SWITCH_MARGIN;
        boolean compact = card.width < COMPACT_CARD_WIDTH;
        boolean showSwitch = !compact && card.module.isToggleable();
        float textX = x + 39.0F;
        // Text stops where the switch starts, and uses the freed gear column otherwise.
        float textRight = showSwitch ? switchX - 8.0F : x + card.width - 9.0F;
        return new CardGeometry(x, y, textX, textRight, switchX, compact);
    }

    /** Smoothly interpolates the switch after a click instead of snapping between states. */
    private float switchAmount(Module module) {
        Animation animation = this.toggleAnimations.computeIfAbsent(module,
                value -> new Animation(24.0F, value.isEnabled() ? 1.0F : 0.0F));
        animation.setTarget(module.isEnabled() ? 1.0F : 0.0F);
        return animation.get();
    }

    private void drawSwitch(DrawContext context, float x, float y, float width, float height, float amount) {
        float eased = amount * amount * (3.0F - 2.0F * amount);
        if (eased > 0.01F) {
            RenderUtils.glow(context, x, y, width, height, height / 2.0F,
                    Theme.primary(Math.round(90.0F * eased)), 2, 2.5F);
        }
        int offTrack = ColorUtils.rgba(0xFFFFFF, 26);
        int onLeft = Theme.left(165);
        int onRight = Theme.right(165);
        RenderUtils.roundedHorizontalGradient(context, x, y, width, height, height / 2.0F,
                ColorUtils.lerp(offTrack, onLeft, eased), ColorUtils.lerp(offTrack, onRight, eased));
        int borderAlpha = Math.round(24.0F * (1.0F - eased));
        if (borderAlpha > 0) {
            RenderUtils.roundedBorder(context, x, y, width, height, height / 2.0F, 1.0F,
                    ColorUtils.rgba(0xFFFFFF, borderAlpha));
        }
        float knob = height - 4.0F;
        float knobX = x + 2.0F + eased * (width - knob - 4.0F);
        RenderUtils.roundedRect(context, knobX, y + 2.0F, knob, knob, knob / 2.0F,
                ColorUtils.lerp(0xFFC7D2DE, 0xFF06131A, eased));
        RenderUtils.roundedRect(context, knobX + knob * 0.25F, y + 2.0F + knob * 0.18F,
                knob * 0.4F, knob * 0.3F, knob * 0.15F,
                ColorUtils.rgba(0xFFFFFF, Math.round(45.0F + 25.0F * eased)));
    }

    private void renderSettings(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY, float offset) {
        if (this.selected == null) {
            return;
        }

        boolean backHover = isInside(mouseX, mouseY, this.backX, this.backY, BACK_WIDTH, BACK_HEIGHT);
        RenderUtils.roundedRect(context, this.backX, this.backY, BACK_WIDTH, BACK_HEIGHT, 5.0F,
                ColorUtils.rgba(0xFFFFFF, backHover ? 22 : 10));
        RenderUtils.roundedBorder(context, this.backX, this.backY, BACK_WIDTH, BACK_HEIGHT, 5.0F, 1.0F,
                Theme.primary(backHover ? 110 : 40));
        RenderUtils.text(context, textRenderer, "< Back", this.backX + 7.0F, this.backY + 5.0F,
                ColorUtils.rgba(0xC3D2E0, 235), false);

        String category = this.selected.getCategory().getDisplayName();
        float titleX = this.contentX + 56.0F;
        float categoryWidth = textRenderer.getWidth(category);
        float nameWidth = this.contentWidth - 56.0F - categoryWidth - 16.0F;
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, this.selected.getName(), nameWidth),
                titleX, this.contentY + 1.0F, 0xFFF7FDFF, false);
        RenderUtils.text(context, textRenderer, category,
                this.contentX + this.contentWidth - categoryWidth, this.contentY + 2.0F,
                Theme.primary(220), false);

        // The full description gets its own line inside the header, directly under the module
        // name, so a long sentence is never truncated the way an inline copy would be.
        String description = this.selected.getDescription();
        if (!description.isEmpty()) {
            RenderUtils.text(context, textRenderer,
                    RenderUtils.fit(textRenderer, description, this.contentWidth - 4.0F),
                    this.contentX, this.contentY + 12.0F,
                    ColorUtils.rgba(0x8B95A6, 210), false);
        }

        RenderUtils.hairline(context, this.contentX, this.contentY + 24.0F, this.contentWidth,
                ColorUtils.rgba(0xFFFFFF, 16));

        float listTop = this.contentY + 30.0F;
        float listBottom = this.contentY + this.contentHeight - 2.0F;
        context.enableScissor((int) Math.floor(this.contentX) - 2, (int) Math.floor(listTop) - 2,
                (int) Math.ceil(this.contentX + this.contentWidth) + 2, (int) Math.ceil(listBottom) + 2);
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
            RenderUtils.roundedRect(context, this.contentX + this.contentWidth - 2.0F, listTop, 2.0F, trackHeight,
                    1.0F, ColorUtils.rgba(0xFFFFFF, 12));
            RenderUtils.roundedRect(context, this.contentX + this.contentWidth - 2.0F, thumbY, 2.0F, thumbHeight,
                    1.0F, Theme.primary(110));
        }
    }

    private void renderRow(DrawContext context, TextRenderer textRenderer, Row row, int mouseX, int mouseY,
                           float offset, float scroll) {
        float x = row.x + offset;
        float y = row.y - scroll;
        float width = row.width;
        boolean hover = isInside(mouseX, mouseY, x, y, width, row.height);
        if (hover) {
            RenderUtils.roundedRect(context, x, y, width, row.height, 5.0F, ColorUtils.rgba(0xFFFFFF, 9));
        }

        switch (row.kind) {
            case PRESETS -> renderPresets(context, textRenderer, row, x, y, mouseX, mouseY);
            case KEYBIND -> {
                RenderUtils.text(context, textRenderer, "Keybind", x + 8.0F, y + 8.0F,
                        ColorUtils.rgba(0xC3D2E0, 235), false);
                boolean listening = this.selected.isListeningForBind();
                String value = listening ? "Press a key..." : this.selected.getKeybindName();
                float chip = textRenderer.getWidth(value) + 12.0F;
                float chipX = x + width - chip - 8.0F;
                RenderUtils.roundedRect(context, chipX, y + 4.0F, chip, 16.0F, 4.0F,
                        Theme.primary(listening ? 55 : 24));
                RenderUtils.roundedBorder(context, chipX, y + 4.0F, chip, 16.0F, 4.0F, 1.0F,
                        Theme.primary(listening ? 140 : 45));
                RenderUtils.text(context, textRenderer, value, chipX + 6.0F, y + 8.0F,
                        Theme.primary(245), false);
            }
            case BOOLEAN -> {
                BooleanSetting setting = (BooleanSetting) row.setting;
                RenderUtils.text(context, textRenderer, setting.getName(), x + 8.0F, y + 7.0F,
                        ColorUtils.rgba(0xC3D2E0, 235), false);
                drawSwitch(context, x + width - SETTINGS_SWITCH_MARGIN, y + SETTINGS_SWITCH_TOP,
                        SWITCH_WIDTH, SWITCH_HEIGHT, setting.getValue() ? 1.0F : 0.0F);
            }
            case TEXT -> {
                TextSetting setting = (TextSetting) row.setting;
                RenderUtils.text(context, textRenderer, setting.getName(), x + 8.0F, y + 7.0F,
                        ColorUtils.rgba(0xC3D2E0, 235), false);
                boolean editing = this.editingText == setting;
                String value = editing ? setting.getValue() + "|" : setting.getDisplayValue();
                float chip = Math.min(width - 124.0F, textRenderer.getWidth(value) + 12.0F);
                float chipX = x + width - chip - 8.0F;
                RenderUtils.roundedRect(context, chipX, y + 4.0F, chip, 15.0F, 4.0F,
                        Theme.primary(editing ? 50 : 24));
                RenderUtils.roundedBorder(context, chipX, y + 4.0F, chip, 15.0F, 4.0F, 1.0F,
                        Theme.primary(editing ? 140 : 40));
                RenderUtils.text(context, textRenderer,
                        RenderUtils.fit(textRenderer, value, chip - 10.0F), chipX + 5.0F, y + 8.0F,
                        Theme.primary(240), false);
            }
            case MODE -> {
                ModeSetting setting = (ModeSetting) row.setting;
                RenderUtils.text(context, textRenderer, setting.getName(), x + 8.0F, y + 7.0F,
                        ColorUtils.rgba(0xC3D2E0, 235), false);
                String value = setting.getValue();
                float chip = textRenderer.getWidth(value) + 12.0F;
                float chipX = x + width - chip - 8.0F;
                RenderUtils.roundedRect(context, chipX, y + 4.0F, chip, 15.0F, 4.0F,
                        Theme.primary(24));
                RenderUtils.roundedBorder(context, chipX, y + 4.0F, chip, 15.0F, 4.0F, 1.0F,
                        Theme.primary(48));
                RenderUtils.text(context, textRenderer, value, chipX + 6.0F, y + 8.0F,
                        Theme.primary(240), false);
            }
            case SLIDER -> {
                SliderSetting setting = (SliderSetting) row.setting;
                RenderUtils.text(context, textRenderer, setting.getName(), x + 8.0F, y + 3.0F,
                        ColorUtils.rgba(0xC3D2E0, 235), false);
                RenderUtils.text(context, textRenderer, setting.getDisplayValue(),
                        x + width - 8.0F - textRenderer.getWidth(setting.getDisplayValue()), y + 3.0F,
                        Theme.primary(245), false);
                drawSlider(context, x + 8.0F, y + 17.0F, width - 16.0F, setting.getRatio());
            }
            case COLOR -> {
                ColorSetting setting = (ColorSetting) row.setting;
                String hex = setting.getDisplayValue();
                float swatchX = x + width - 32.0F;
                RenderUtils.roundedRect(context, swatchX, y + 2.0F, 24.0F, 11.0F, 3.0F, setting.getColor());
                RenderUtils.roundedBorder(context, swatchX, y + 2.0F, 24.0F, 11.0F, 3.0F, 1.0F,
                        ColorUtils.rgba(0xFFFFFF, 45));
                float hexWidth = textRenderer.getWidth(hex);
                RenderUtils.text(context, textRenderer, hex, swatchX - hexWidth - 6.0F, y + 4.0F,
                        ColorUtils.rgba(0x8B95A6, 210), false);
                RenderUtils.text(context, textRenderer,
                        RenderUtils.fit(textRenderer, setting.getName(), swatchX - (x + 8.0F) - hexWidth - 18.0F),
                        x + 8.0F, y + 3.0F, ColorUtils.rgba(0xC3D2E0, 235), false);

                renderColorPicker(context, textRenderer, row, setting, x, y, mouseX, mouseY);
            }
            default -> {
            }
        }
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
                ColorUtils.rgba(0xFFFFFF, squareHover ? 70 : 40));

        float markerX = squareX + size * saturation;
        float markerY = squareY + size * (1.0F - brightness);
        RenderUtils.circle(context, markerX, markerY, 4.5F, ColorUtils.rgba(0x000000, 170));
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
        RenderUtils.roundedBorder(context, geometry.hueX(), squareY, PICKER_BAR, size, 2.0F, 1.0F,
                ColorUtils.rgba(0xFFFFFF, 40));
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
        RenderUtils.roundedBorder(context, geometry.alphaX(), squareY, PICKER_BAR, size, 2.0F, 1.0F,
                ColorUtils.rgba(0xFFFFFF, 40));
        RenderUtils.roundedRect(context, geometry.alphaX() - 2.0F,
                squareY + size * (alpha / 255.0F) - 1.0F, PICKER_BAR + 4.0F, 2.0F, 1.0F, 0xFFFFFFFF);

        float infoX = geometry.alphaX() + PICKER_BAR + 12.0F;
        RenderUtils.text(context, textRenderer, "H " + Math.round(hue * 360.0F),
                infoX, squareY + 1.0F, ColorUtils.rgba(0x8B95A6, 220), false);
        RenderUtils.text(context, textRenderer, "S " + Math.round(saturation * 100.0F),
                infoX, squareY + 13.0F, ColorUtils.rgba(0x8B95A6, 220), false);
        RenderUtils.text(context, textRenderer, "V " + Math.round(brightness * 100.0F),
                infoX, squareY + 25.0F, ColorUtils.rgba(0x8B95A6, 220), false);
        RenderUtils.text(context, textRenderer, "A " + alpha,
                infoX, squareY + 37.0F, ColorUtils.rgba(0x8B95A6, 220), false);
    }

    /** Geometry of one colour row's square, hue bar and alpha ramp. */
    private PickerGeometry pickerGeometry(Row row, float x, float y) {
        float size = Math.max(18.0F, Math.min(PICKER_SQUARE, row.height - PICKER_TOP - 8.0F));
        float squareX = x + 8.0F;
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
            if (textRenderer.getWidth(remaining) <= maxWidth) {
                lines.add(remaining);
                return;
            }
            int cut = remaining.length();
            while (cut > 1 && textRenderer.getWidth(remaining.substring(0, cut).trim()) > maxWidth) {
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
        RenderUtils.roundedRect(context, x, y, width, 4.0F, 2.0F, ColorUtils.rgba(0xFFFFFF, 20));
        RenderUtils.roundedBorder(context, x, y, width, 4.0F, 2.0F, 1.0F, ColorUtils.rgba(0xFFFFFF, 16));
        float filled = width * clamped;
        if (filled > 1.0F) {
            // A very short fill has no room for a visible gradient, and the SDF quad's 1.5px
            // AA padding would shift its endpoints noticeably. Use the solid leading accent
            // for that sliver and the full accent ramp once there is room for it.
            if (filled < 12.0F || !Theme.gradient()) {
                RenderUtils.roundedRect(context, x, y, Math.max(4.0F, filled), 4.0F, 2.0F,
                        Theme.primary(245));
            } else {
                RenderUtils.roundedHorizontalGradient(context, x, y, filled, 4.0F, 2.0F,
                        Theme.left(245), Theme.right(245));
            }
        }
        float knobX = x + filled;
        RenderUtils.circle(context, knobX, y + 2.0F, 3.5F, 0xFFF7FDFF);
        RenderUtils.circle(context, knobX, y + 2.0F, 2.0F, Theme.primary());
    }

    /**
     * The Theme module's preset picker: six swatches with their palette preview and the live
     * gradient ramp underneath. Selecting a chip writes the preset and its colours at once.
     */
    private void renderPresets(DrawContext context, TextRenderer textRenderer, Row row,
                               float x, float y, int mouseX, int mouseY) {
        if (!(this.selected instanceof ThemeModule theme)) {
            return;
        }
        RenderUtils.text(context, textRenderer, "Presets", x + 8.0F, y + 1.0F,
                ColorUtils.rgba(0xC3D2E0, 235), false);

        int activeIndex = theme.presetSetting().getIndex();
        int columns = presetColumns(row.width);
        float chipWidth = (row.width - 16.0F - (columns - 1) * 4.0F) / columns;
        float chipHeight = 22.0F;
        ThemeModule.Preset[] presets = ThemeModule.Preset.values();
        // One chip per built-in palette plus the saved Custom palette, so the player can always
        // jump back to the exact colours they picked without retyping them.
        for (int index = 0; index < ThemeModule.PRESET_COUNT; index++) {
            boolean custom = index == ThemeModule.CUSTOM_INDEX;
            int chipPrimary = custom ? theme.customPrimaryColor() : presets[index].getPrimary();
            int chipSecondary = custom ? theme.customSecondaryColor() : presets[index].getSecondary();
            String label = custom ? "Custom" : presets[index].getDisplayName();
            int column = index % columns;
            int line = index / columns;
            float chipX = x + 8.0F + column * (chipWidth + 4.0F);
            float chipY = y + 12.0F + line * (chipHeight + 4.0F);
            boolean active = index == activeIndex;
            boolean hover = isInside(mouseX, mouseY, chipX, chipY, chipWidth, chipHeight);

            RenderUtils.roundedRect(context, chipX, chipY, chipWidth, chipHeight, 5.0F,
                    active ? ColorUtils.rgba(chipPrimary, 28)
                            : ColorUtils.rgba(0xFFFFFF, hover ? 12 : 7));
            RenderUtils.roundedBorder(context, chipX, chipY, chipWidth, chipHeight, 5.0F, 1.0F,
                    active ? Theme.primary(150)
                            : ColorUtils.rgba(0xFFFFFF, hover ? 28 : 14));
            RenderUtils.roundedHorizontalGradient(context, chipX + 6.0F, chipY + 6.0F, 10.0F, 10.0F,
                    3.0F, chipPrimary, chipSecondary);
            RenderUtils.text(context, textRenderer,
                    RenderUtils.fit(textRenderer, label, chipWidth - 25.0F),
                    chipX + 21.0F, chipY + 6.5F,
                    active ? 0xFFF7FDFF : ColorUtils.rgba(0x9AA5B5, 235), false);
        }

        RenderUtils.roundedHorizontalGradient(context, x + 8.0F, y + row.height - 6.0F,
                row.width - 16.0F, 2.0F, 1.0F, Theme.left(150), Theme.right(150));
    }

    /** Hit-tests one of the six preset chips inside the currently rendered preset row. */
    private int presetIndexAt(Row row, double mouseX, double mouseY) {
        float x = row.x + this.layerOffset;
        float y = row.y - this.scrollOffset;
        int columns = presetColumns(row.width);
        float chipWidth = (row.width - 16.0F - (columns - 1) * 4.0F) / columns;
        float chipHeight = 22.0F;
        for (int index = 0; index < ThemeModule.PRESET_COUNT; index++) {
            int column = index % columns;
            int line = index / columns;
            float chipX = x + 8.0F + column * (chipWidth + 4.0F);
            float chipY = y + 12.0F + line * (chipHeight + 4.0F);
            if (isInside(mouseX, mouseY, chipX, chipY, chipWidth, chipHeight)) {
                return index;
            }
        }
        return -1;
    }

    private void renderFooter(DrawContext context, TextRenderer textRenderer) {
        String hint = "RSHIFT closes";
        float hintWidth = textRenderer.getWidth(hint);
        float hintX = this.panelX + this.panelWidth - 16.0F - hintWidth;
        String footer = "zNova v" + ZNovaClient.VERSION + " - singleplayer and quality-of-life tweaks";
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, footer, hintX - (this.panelX + 16.0F) - 12.0F),
                this.panelX + 16.0F, this.panelY + this.panelHeight - 11.0F,
                ColorUtils.rgba(0x6C7787, 190), false);
        RenderUtils.text(context, textRenderer, hint, hintX, this.panelY + this.panelHeight - 11.0F,
                ColorUtils.rgba(0x6C7787, 180), false);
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
            float listTop = this.contentY + 30.0F;
            float listBottom = this.contentY + this.contentHeight - 2.0F;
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
                    // Secondary click is the one and only way into a module's configuration.
                    openSettings(card.module);
                    return true;
                }
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    if (!card.module.isToggleable()) {
                        // Configuration-only modules (Theme) have no meaningful off state, so
                        // a primary click opens their editors instead of doing nothing.
                        openSettings(card.module);
                    } else {
                        // Primary click is a toggle everywhere on the card, including the
                        // switch. Settings never open from a left click on a normal module.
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
            case PRESETS -> {
                int index = presetIndexAt(row, mouseX, mouseY);
                if (index >= 0 && this.selected instanceof ThemeModule theme) {
                    theme.selectPreset(index);
                }
            }
            case KEYBIND -> {
                if (!this.selected.isListeningForBind()
                        && ZNovaClient.getModuleManager() != null) {
                    ZNovaClient.getModuleManager().clearKeybindListening();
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
                this.dragTrackX = baseX + 8.0F;
                this.dragTrackWidth = row.width - 16.0F;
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
        if (ZNovaClient.isClickGuiKey(key)) {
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
        if (ZNovaClient.getModuleManager() == null) {
            return null;
        }
        for (Module module : ZNovaClient.getModuleManager().getModules()) {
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
                                float switchX, boolean compact) {
    }

    /** One colour row's square, hue bar and alpha ramp, shared by painting and hit-testing. */
    private record PickerGeometry(float squareX, float squareY, float squareSize,
                                  float hueX, float alphaX) {
    }

    private enum RowKind { PRESETS, KEYBIND, TEXT, BOOLEAN, MODE, SLIDER, COLOR }

    private record Row(RowKind kind, Setting setting, float x, float y, float width, float height) {
    }

    private static boolean isInside(double mouseX, double mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}

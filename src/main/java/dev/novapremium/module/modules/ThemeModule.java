package dev.novapremium.module.modules;

import dev.novapremium.config.ConfigManager;
import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.ColorSetting;
import dev.novapremium.module.setting.ModeSetting;
import dev.novapremium.module.setting.Setting;
import dev.novapremium.module.setting.SliderSetting;
import dev.novapremium.util.SurfaceMaterial;
import dev.novapremium.util.Theme;
import dev.novapremium.util.ThemeTextureManager;
import dev.novapremium.util.WallpaperGenerator;

import java.util.List;

/**
 * Client-wide wallpaper, flagship surface material and vector UI theme.
 * <p>
 * Four flagship presets sit at the top of the grid - Liquid Glass, Liquid Gold, Liquid Silver
 * and Diamond - followed by the upgraded classic Nova palettes. Each preset bundles an HD
 * wallpaper, primary/secondary accents, a window veil and a {@link SurfaceMaterial}. The
 * {@code Surface Material} selector lets any wallpaper and accent pair be mixed with any of the
 * four materials, and the {@code Glass Blur / Refraction} and {@code Specular Sheen Intensity}
 * sliders tune the shader response live.
 * <p>
 * The {@code Vector Font} switch lets users fall back to the vanilla bitmap font while all
 * other UI styling remains unchanged.
 */
public final class ThemeModule extends Module {
    /** How the primary and secondary accents move over time. */
    public enum Flow {
        STATIC("Static"),
        GRADIENT("Gradient"),
        BREATHING("Breathing"),
        LIQUID_SHIFT("Liquid Shift");

        private final String displayName;

        Flow(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return this.displayName;
        }

        public static String[] displayNames() {
            Flow[] flows = values();
            String[] names = new String[flows.length];
            for (int i = 0; i < flows.length; i++) {
                names[i] = flows[i].displayName;
            }
            return names;
        }
    }

    /** Built-in wallpaper + material palettes, in display order. */
    public enum Preset {
        LIQUID_GLASS("Liquid Glass", WallpaperGenerator.ARCTIC_FROST, 0xFFE8F4FF, 0xFF7CC4FF, 0x99101824,
                SurfaceMaterial.LIQUID_GLASS, 0.95F),
        LIQUID_GOLD("Liquid Gold", WallpaperGenerator.OBSIDIAN_GOLD, 0xFFFFD36A, 0xFFC98A1B, 0xB80D0C0A,
                SurfaceMaterial.LIQUID_GOLD, 1.15F),
        LIQUID_SILVER("Liquid Silver", WallpaperGenerator.PURE_MATTE, 0xFFF2F6FF, 0xFF94A3B8, 0xC40A0D12,
                SurfaceMaterial.LIQUID_SILVER, 1.05F),
        DIAMOND("Diamond", WallpaperGenerator.ARCTIC_FROST, 0xFFB9F1FF, 0xFFE8D5FF, 0x9E0A1220,
                SurfaceMaterial.DIAMOND, 1.20F),
        NOVA_GOLD("Nova Gold", WallpaperGenerator.OBSIDIAN_GOLD, 0xFFE5B84B, 0xFFC69320, 0xB80D0C0A,
                SurfaceMaterial.LIQUID_GOLD, 1.00F),
        CRIMSON_ECLIPSE("Crimson Eclipse", WallpaperGenerator.CRIMSON_SMOKE, 0xFFFF3B5C, 0xFFB81D3A, 0xBA11090B,
                SurfaceMaterial.LIQUID_GLASS, 0.85F),
        ARCTIC_ZERO("Arctic Zero", WallpaperGenerator.ARCTIC_FROST, 0xFF38BDF8, 0xFF0284C7, 0xB8080D14,
                SurfaceMaterial.LIQUID_SILVER, 0.95F),
        AMETHYST_VOID("Amethyst Void", WallpaperGenerator.AMETHYST_NEBULA, 0xFFA855F7, 0xFF6D28D9, 0xB80D0914,
                SurfaceMaterial.LIQUID_GLASS, 0.95F),
        EMERALD_VENOM("Emerald Venom", WallpaperGenerator.EMERALD_AURORA, 0xFF10B981, 0xFF047857, 0xB808100C,
                SurfaceMaterial.LIQUID_GLASS, 0.85F),
        CYBER_CARBON("Cyber Carbon", WallpaperGenerator.CYBER_CARBON, 0xFF22D3EE, 0xFF0EA5E9, 0xB5090D10,
                SurfaceMaterial.DIAMOND, 1.10F),
        SAKURA_DUSK("Sakura Dusk", WallpaperGenerator.SAKURA_DUSK, 0xFFF472B6, 0xFFDB2777, 0xB8120A0F,
                SurfaceMaterial.LIQUID_GLASS, 0.85F),
        PHANTOM_NOIR("Phantom Noir", WallpaperGenerator.PURE_MATTE, 0xFFF4F4F5, 0xFF71717A, 0xD809090B,
                SurfaceMaterial.LIQUID_SILVER, 0.90F);

        private final String displayName;
        private final String wallpaper;
        private final int primary;
        private final int secondary;
        private final int windowTint;
        private final SurfaceMaterial material;
        private final float sheen;

        Preset(String displayName, String wallpaper, int primary, int secondary, int windowTint,
               SurfaceMaterial material, float sheen) {
            this.displayName = displayName;
            this.wallpaper = wallpaper;
            this.primary = primary;
            this.secondary = secondary;
            this.windowTint = windowTint;
            this.material = material;
            this.sheen = sheen;
        }

        public String getDisplayName() {
            return this.displayName;
        }

        /** Stable key of the preset's built-in wallpaper. */
        public String getWallpaper() {
            return this.wallpaper;
        }

        public int getPrimary() {
            return this.primary;
        }

        public int getSecondary() {
            return this.secondary;
        }

        public int getWindowTint() {
            return this.windowTint;
        }

        public SurfaceMaterial getMaterial() {
            return this.material;
        }

        public float getSheen() {
            return this.sheen;
        }
    }

    /** Every swatch the preset grid draws: the built-in presets plus {@code Custom}. */
    public static final int PRESET_COUNT = Preset.values().length + 1;
    /** Index of the synthetic {@code Custom} mode, right after the built-in presets. */
    public static final int CUSTOM_INDEX = Preset.values().length;

    private static final String DEFAULT_WALLPAPER = WallpaperGenerator.ARCTIC_FROST;
    private static ThemeModule instance;

    static {
        // Starts the built-in wallpaper warm-up before any module setting asks for the list.
        ThemeTextureManager.init();
    }

    private final ModeSetting preset = addSetting(new ModeSetting("Preset", 0, presetModeNames()));
    private final ModeSetting wallpaper =
            addSetting(new ModeSetting("Wallpaper", defaultWallpaperIndex(), wallpaperModeNames()));
    private final SliderSetting wallpaperOpacity =
            addSetting(new SliderSetting("Wallpaper Opacity", 0.0F, 1.0F, 0.85F, true, 0.01F));
    private final SliderSetting glassDim =
            addSetting(new SliderSetting("Glass Blur / Dim", 0.0F, 1.0F, 0.55F, true, 0.01F));
    private final SliderSetting glassBlur =
            addSetting(new SliderSetting("Glass Blur / Refraction", 0.0F, 1.0F, 0.65F, true, 0.01F));
    private final ModeSetting material =
            addSetting(new ModeSetting("Surface Material", 0, SurfaceMaterial.displayNames()));
    private final SliderSetting sheenIntensity =
            addSetting(new SliderSetting("Specular Sheen Intensity", 0.0F, 1.5F, 0.95F, false, 0.05F));
    private final SliderSetting cornerRadius =
            addSetting(new SliderSetting("Corner Radius", 4.0F, 26.0F, 16.0F, false, 1.0F));
    private final SliderSetting borderThickness =
            addSetting(new SliderSetting("Border Thickness", 0.5F, 3.0F, 1.0F, false, 0.1F));
    private final ModeSetting accentFlow =
            addSetting(new ModeSetting("Accent Flow", 1, Flow.displayNames()));
    private final ColorSetting primary =
            addSetting(new ColorSetting("Primary Color", Theme.DEFAULT_PRIMARY));
    private final ColorSetting secondary =
            addSetting(new ColorSetting("Secondary Color", Theme.DEFAULT_SECONDARY));
    private final BooleanSetting vectorFont =
            addSetting(new BooleanSetting("Vector Font", true));
    /** Theme-tinted glass veil; internal preset storage, hidden from the ClickGUI row list. */
    private final ColorSetting windowTint =
            addSetting(new ColorSetting("Window Tint", Theme.DEFAULT_WINDOW_TINT));

    /** Guards the preset -> setting writes so they do not look like manual user edits. */
    private boolean applyingPreset;

    public ThemeModule() {
        super("Theme", Category.CLIENT,
                "Wallpapers, Liquid Glass/Gold/Silver/Diamond materials and vector UI settings.", true);
        this.preset.setChangeListener(this::onPresetSelectionChanged);
        this.wallpaper.setChangeListener(this::onWallpaperSelectionChanged);
        this.material.setChangeListener(this::onMaterialChanged);
        this.primary.setChangeListener(this::onColorEdited);
        this.secondary.setChangeListener(this::onColorEdited);
        instance = this;
    }

    public static ThemeModule instance() {
        return instance;
    }

    /**
     * The theme is configuration, not a feature: it always stays on. A stale config that
     * disabled it is corrected here and then rewritten by the normal save pass.
     */
    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(true);
    }

    /** The theme is configuration chrome, not a HUD feature; keep it out of the ArrayList. */
    @Override
    public boolean isHudListed() {
        return false;
    }

    /** A card click opens the theme editors instead of a meaningless on/off toggle. */
    @Override
    public boolean isToggleable() {
        return false;
    }

    @Override
    public void onConfigLoaded() {
        // A config may name a custom wallpaper that was added or removed since the last run.
        syncWallpapers();
        if (!this.preset.wasLoaded()) {
            // No saved Preset (or an unknown name): the saved channels are authoritative and
            // simply become the custom theme.
            this.preset.setIndexSilently(CUSTOM_INDEX);
            if (!this.wallpaper.wasLoaded()) {
                selectWallpaperSilently(DEFAULT_WALLPAPER);
            }
            return;
        }
        int index = this.preset.getIndex();
        if (index == CUSTOM_INDEX) {
            if (!this.wallpaper.wasLoaded()) {
                selectWallpaperSilently(DEFAULT_WALLPAPER);
            }
        } else if (index >= 0 && index < Preset.values().length) {
            applyPreset(Preset.values()[index]);
        } else {
            this.preset.setIndexSilently(CUSTOM_INDEX);
        }
    }

    /* --------------------------------------------------------------- accessors */

    public ModeSetting presetSetting() {
        return this.preset;
    }

    public ModeSetting wallpaperSetting() {
        return this.wallpaper;
    }

    /** Active flagship surface material selected in the Theme settings. */
    public SurfaceMaterial material() {
        return SurfaceMaterial.byDisplayName(this.material.getValue());
    }

    /** Live accent flow. */
    public Flow accentFlow() {
        Flow[] flows = Flow.values();
        return flows[Math.floorMod(this.accentFlow.getIndex(), flows.length)];
    }

    public int primaryColor() {
        return this.primary.getColor();
    }

    public int secondaryColor() {
        return this.secondary.getColor();
    }

    public int windowTintColor() {
        return this.windowTint.getColor();
    }

    /** Wallpaper opacity as 0..1 (the slider shows it as 0%..100%). */
    public float wallpaperOpacity() {
        return this.wallpaperOpacity.getValue();
    }

    /** Frosted-glass dim depth as 0..1 (the slider shows it as 0%..100%). */
    public float glassDim() {
        return this.glassDim.getValue();
    }

    /** Glass blur / refraction strength as 0..1. */
    public float glassBlur() {
        return this.glassBlur.getValue();
    }

    /** Specular sheen multiplier (0..1.5). */
    public float sheenIntensity() {
        return this.sheenIntensity.getValue();
    }

    /** Corner radius in GUI pixels for major surfaces. */
    public float cornerRadius() {
        return this.cornerRadius.getValue();
    }

    /** Border thickness in GUI pixels for material panels. */
    public float borderThickness() {
        return this.borderThickness.getValue();
    }

    /** Whether the vector TrueType font atlas is active. */
    public boolean vectorFont() {
        return this.vectorFont.getValue();
    }

    /** Stable key of the selected wallpaper; falls back to the default art if missing. */
    public String wallpaperKey() {
        ThemeTextureManager.WallpaperEntry entry =
                ThemeTextureManager.findByDisplayName(this.wallpaper.getValue());
        return entry != null ? entry.key() : DEFAULT_WALLPAPER;
    }

    /**
     * Whether a setting is internal storage rather than a row the ClickGUI should draw.
     * The window tint is owned by the presets and manual colour picks.
     */
    public boolean isCustomStorage(Setting setting) {
        return setting == this.windowTint;
    }

    /** Rescans the custom wallpaper folder and resyncs the selector. */
    public void refreshWallpapers() {
        ThemeTextureManager.rescanCustom();
        syncWallpapers();
        if (!ConfigManager.isLoading()) {
            ConfigManager.requestSave();
        }
    }

    /**
     * Keeps the wallpaper selector in step with the manager's list (built-ins plus custom
     * files), preserving the current choice whenever it is still available.
     */
    public void syncWallpapers() {
        List<String> names = ThemeTextureManager.displayNames();
        String current = this.wallpaper.getValue();
        this.wallpaper.setModes(names, current);
    }

    /* ---------------------------------------------------------------- selection */

    /**
     * Applies a built-in preset (wallpaper, colours, window tint, material and sheen) or
     * switches to the {@code Custom} swatch without changing the live values.
     */
    public void selectPreset(int index) {
        if (index < 0 || index >= PRESET_COUNT) {
            return;
        }
        if (index == CUSTOM_INDEX) {
            if (this.preset.getIndex() != CUSTOM_INDEX) {
                this.preset.setIndexSilently(CUSTOM_INDEX);
                ConfigManager.save();
            }
            return;
        }
        applyPreset(Preset.values()[index]);
        this.preset.setIndexSilently(index);
        ConfigManager.save();
    }

    private void onPresetSelectionChanged() {
        if (ConfigManager.isLoading() || this.applyingPreset) {
            return;
        }
        int index = this.preset.getIndex();
        if (index >= 0 && index < Preset.values().length) {
            applyPreset(Preset.values()[index]);
        }
    }

    private void applyPreset(Preset preset) {
        this.applyingPreset = true;
        try {
            selectWallpaperSilently(preset.getWallpaper());
            this.primary.setColor(preset.getPrimary());
            this.secondary.setColor(preset.getSecondary());
            this.windowTint.setColor(preset.getWindowTint());
            int materialIndex = this.material.getModes()
                    .indexOf(preset.getMaterial().getDisplayName());
            if (materialIndex >= 0) {
                this.material.setIndexSilently(materialIndex);
            }
            this.sheenIntensity.setValue(preset.getSheen());
        } finally {
            this.applyingPreset = false;
        }
    }

    private void selectWallpaperSilently(String wallpaperKey) {
        int index = this.wallpaper.getModes().indexOf(ThemeTextureManager.displayNameFor(wallpaperKey));
        if (index >= 0) {
            this.wallpaper.setIndexSilently(index);
        }
    }

    /** A hand-picked wallpaper that no longer matches the active preset becomes Custom. */
    private void onWallpaperSelectionChanged() {
        if (this.applyingPreset || ConfigManager.isLoading()) {
            return;
        }
        ThemeTextureManager.WallpaperEntry entry =
                ThemeTextureManager.findByDisplayName(this.wallpaper.getValue());
        if (entry == null) {
            return;
        }
        int active = this.preset.getIndex();
        if (active >= 0 && active < Preset.values().length
                && !Preset.values()[active].getWallpaper().equals(entry.key())) {
            markCustom();
            // ModeSetting already wrote the config with the old preset name; rewrite it now
            // so the file on disk is immediately consistent with the Custom selection.
            ConfigManager.save();
        }
    }

    /** Mixing a material with the current wallpaper/accents turns the theme into Custom. */
    private void onMaterialChanged() {
        if (this.applyingPreset || ConfigManager.isLoading()) {
            return;
        }
        markCustom();
    }

    /** A hand-edited colour makes the saved theme a custom palette. */
    private void onColorEdited() {
        if (this.applyingPreset || ConfigManager.isLoading()) {
            return;
        }
        markCustom();
    }

    private void markCustom() {
        if (this.preset.getIndex() != CUSTOM_INDEX) {
            // Silent: dragging a picker must not write the whole config from a render frame.
            // The edited setting already queued a coalesced save for the next tick.
            this.preset.setIndexSilently(CUSTOM_INDEX);
        }
        ConfigManager.requestSave();
    }

    private static String[] presetModeNames() {
        Preset[] presets = Preset.values();
        String[] names = new String[presets.length + 1];
        for (int i = 0; i < presets.length; i++) {
            names[i] = presets[i].getDisplayName();
        }
        names[presets.length] = "Custom";
        return names;
    }

    private static String[] wallpaperModeNames() {
        List<String> names = ThemeTextureManager.displayNames();
        return names.toArray(new String[0]);
    }

    /** Index of the Liquid Glass preset wallpaper in the wallpaper selector. */
    private static int defaultWallpaperIndex() {
        int index = ThemeTextureManager.displayNames()
                .indexOf(ThemeTextureManager.displayNameFor(DEFAULT_WALLPAPER));
        return Math.max(0, index);
    }
}

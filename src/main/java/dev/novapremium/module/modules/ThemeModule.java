package dev.novapremium.module.modules;

import dev.novapremium.config.ConfigManager;
import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.ColorSetting;
import dev.novapremium.module.setting.ModeSetting;
import dev.novapremium.module.setting.Setting;
import dev.novapremium.util.Theme;

/**
 * Client-wide accent theme.
 * <p>
 * This is a configuration module, not a gameplay toggle: it is always active so switching it
 * "off" can never silently throw the whole UI back to the default Nova Gold palette. The
 * default preset is {"Nova Gold"} (primary {@code #FFE5B84B}, secondary {@code #FFC69320},
 * gradient on); Cyber Cyan, Midnight Purple, Crimson Red, Emerald, Monochrome and Custom
 * remain one click away. Its preset, two RGBA colours and
 * the gradient switch are still normal settings, so the ClickGUI renders them and
 * {@code ConfigManager} persists them with everything else.
 * <p>
 * State changes are event driven rather than sampled while drawing:
 * <ul>
 *     <li>Picking a preset applies its two colours through the {@link ModeSetting} observer.</li>
 *     <li>Editing either colour by hand flips the selector to {@code Custom} through the
 *     {@link ColorSetting} observer, and copies the picked channels into the custom palette.
 *     </li>
 *     <li>Loading a config keeps the observers quiet and reconciles once in
 *     {@link #onConfigLoaded()}.</li>
 * </ul>
 * The player's own palette lives in a second pair of {@link ColorSetting}s
 * ({@code "Custom Primary"} / {@code "Custom Secondary"}). They are ordinary settings, so they
 * are written to and read from {@code nova-premium.json} under their own keys, but the ClickGUI hides
 * them: selecting {@code Crimson Red} overwrites only the live {@code Primary}/{@code Secondary},
 * so choosing {@code Custom} again restores exactly the channels the player last picked.
 * {@link Theme} is therefore a pure read of the current values and never mutates settings
 * during a frame.
 */
public final class ThemeModule extends Module {
    /** Built-in palettes, in display order. */
    public enum Preset {
        NOVA_GOLD("Nova Gold", Theme.DEFAULT_PRIMARY, Theme.DEFAULT_SECONDARY),
        CYBER_CYAN("Cyber Cyan", 0xFF22D3EE, 0xFF0EA5E9),
        MIDNIGHT_PURPLE("Midnight Purple", 0xFFA78BFA, 0xFF7C3AED),
        CRIMSON_RED("Crimson Red", 0xFFFF4D6D, 0xFFC2185B),
        EMERALD("Emerald", 0xFF34D399, 0xFF0E9F6E),
        MONOCHROME("Monochrome", 0xFFF1F5F9, 0xFF94A3B8);

        private final String displayName;
        private final int primary;
        private final int secondary;

        Preset(String displayName, int primary, int secondary) {
            this.displayName = displayName;
            this.primary = primary;
            this.secondary = secondary;
        }

        public String getDisplayName() {
            return this.displayName;
        }

        public int getPrimary() {
            return this.primary;
        }

        public int getSecondary() {
            return this.secondary;
        }
    }

    /** Every chip the preset picker draws: the built-in palettes plus {@code Custom}. */
    public static final int PRESET_COUNT = Preset.values().length + 1;
    /** Index of the synthetic {@code Custom} mode, right after the built-in presets. */
    public static final int CUSTOM_INDEX = Preset.values().length;

    private static ThemeModule instance;

    private final ModeSetting preset = addSetting(new ModeSetting("Preset", 0, modeNames()));
    private final ColorSetting primary = addSetting(new ColorSetting("Primary", Theme.DEFAULT_PRIMARY));
    private final ColorSetting secondary = addSetting(new ColorSetting("Secondary", Theme.DEFAULT_SECONDARY));
    /** The player's own palette, kept apart from the preset-driven live colours. */
    private final ColorSetting customPrimary =
            addSetting(new ColorSetting("Custom Primary", Theme.DEFAULT_PRIMARY));
    private final ColorSetting customSecondary =
            addSetting(new ColorSetting("Custom Secondary", Theme.DEFAULT_SECONDARY));
    private final BooleanSetting gradient = addSetting(new BooleanSetting("Gradient", true));

    /** Guards the preset -> colour writes so they do not look like a manual colour edit. */
    private boolean applyingPreset;

    public ThemeModule() {
        super("Theme", Category.CLIENT,
                "Always-on accent colours: presets, custom RGBA, gradients and a 2D picker.", true);
        this.preset.setChangeListener(this::applySelectedPreset);
        this.primary.setChangeListener(this::markCustom);
        this.secondary.setChangeListener(this::markCustom);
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
        // No saved Preset (or an unknown name) means the saved channels are authoritative and
        // simply become the custom palette.
        if (!this.preset.wasLoaded()) {
            syncCustomFromLive();
            return;
        }
        int index = this.preset.getIndex();
        if (index == CUSTOM_INDEX) {
            applyCustom();
        } else if (index >= 0 && index < Preset.values().length) {
            applyPreset(Preset.values()[index]);
        } else {
            syncCustomFromLive();
        }
    }

    public ModeSetting presetSetting() {
        return this.preset;
    }

    public boolean gradientEnabled() {
        return this.gradient.getValue();
    }

    public int primaryColor() {
        return this.primary.getColor();
    }

    public int secondaryColor() {
        return this.secondary.getColor();
    }

    /** The saved custom primary, shown on the {@code Custom} chip even while a preset is active. */
    public int customPrimaryColor() {
        return this.customPrimary.getColor();
    }

    /** The saved custom secondary, shown on the {@code Custom} chip. */
    public int customSecondaryColor() {
        return this.customSecondary.getColor();
    }

    /**
     * Whether a setting is internal palette storage rather than a row the ClickGUI should draw.
     * The custom channels are edited through the normal Primary/Secondary pickers.
     */
    public boolean isCustomStorage(Setting setting) {
        return setting == this.customPrimary || setting == this.customSecondary;
    }

    /**
     * Applies the palette selected in the preset setting. Called for live mode changes and
     * once after a config load; never for a plain colour edit.
     */
    private void applySelectedPreset() {
        if (ConfigManager.isLoading()) {
            return;
        }
        int index = this.preset.getIndex();
        if (index == CUSTOM_INDEX) {
            applyCustom();
        } else if (index >= 0 && index < Preset.values().length) {
            applyPreset(Preset.values()[index]);
        }
    }

    private void applyPreset(Preset preset) {
        this.applyingPreset = true;
        try {
            this.primary.setColor(preset.getPrimary());
            this.secondary.setColor(preset.getSecondary());
        } finally {
            this.applyingPreset = false;
        }
    }

    /** Restores the player's saved palette into the live colours. */
    private void applyCustom() {
        this.applyingPreset = true;
        try {
            this.primary.setColor(this.customPrimary.getColor());
            this.secondary.setColor(this.customSecondary.getColor());
        } finally {
            this.applyingPreset = false;
        }
    }

    /** Copies the live channels into the custom palette so they survive a preset switch. */
    private void syncCustomFromLive() {
        boolean wasApplying = this.applyingPreset;
        this.applyingPreset = true;
        try {
            this.customPrimary.setColor(this.primary.getColor());
            this.customSecondary.setColor(this.secondary.getColor());
        } finally {
            this.applyingPreset = wasApplying;
        }
    }

    /** A hand-edited channel makes the saved theme a custom palette. */
    private void markCustom() {
        if (this.applyingPreset || ConfigManager.isLoading()) {
            return;
        }
        syncCustomFromLive();
        if (this.preset.getIndex() != CUSTOM_INDEX) {
            // Silent: dragging the picker must not write the whole config from a render frame.
            // The colour setting already queued a coalesced save for the next tick.
            this.preset.setIndexSilently(CUSTOM_INDEX);
            ConfigManager.requestSave();
        }
    }

    /** Applies a built-in palette or restores the custom one; used by the ClickGUI chips. */
    public void selectPreset(int index) {
        if (index < 0 || index >= PRESET_COUNT) {
            return;
        }
        // setIndex fires the observer, which applies the preset or restores the custom palette.
        this.preset.setIndex(index);
    }

    private static String[] modeNames() {
        Preset[] presets = Preset.values();
        String[] names = new String[presets.length + 1];
        for (int i = 0; i < presets.length; i++) {
            names[i] = presets[i].getDisplayName();
        }
        names[presets.length] = "Custom";
        return names;
    }
}

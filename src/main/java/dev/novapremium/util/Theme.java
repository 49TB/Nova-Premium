package dev.novapremium.util;

import dev.novapremium.module.modules.ThemeModule;
import net.minecraft.util.Util;

/**
 * The live design tokens for every Nova Premium surface.
 * <p>
 * The {@link ThemeModule} owns the player's choice (a preset or custom RGBA colours, wallpaper,
 * window tint and accent flow); this class is a pure read used by the ClickGUI, the main menu,
 * the startup screen, the HUD and the brand plates. It never mutates a setting or writes the
 * config, so it is safe to call from any render pass. When the module is missing every token
 * falls back to the Nova Premium default (Liquid Glass material with the Liquid Glass accents),
 * so no screen can ever lose its accent or surface material.
 * <p>
 * Accent flow: {@code Static} uses one solid accent, {@code Gradient} pairs the primary and
 * secondary colours, {@code Breathing} gently pulses their brightness in a sine wave and
 * {@code Liquid Shift} slides the primary and secondary colours through each other over time.
 * {@link #primary()} / {@link #secondary()} return the live animated colours, and
 * {@link #left(int)} / {@link #right(int)} return the pair every gradient primitive draws.
 * <p>
 * The custom alpha channel is authoritative: the {@code alpha} arguments below scale the
 * picked opacity instead of replacing it.
 */
public final class Theme {
    /** Liquid Glass default primary accent, frost white ({@code #FFE8F4FF}). */
    public static final int DEFAULT_PRIMARY = 0xFFE8F4FF;
    /** Liquid Glass default secondary accent, glacier blue ({@code #FF7CC4FF}). */
    public static final int DEFAULT_SECONDARY = 0xFF7CC4FF;
    /** Default theme-tinted glass veil ({@code #99101824}). */
    public static final int DEFAULT_WINDOW_TINT = 0x99101824;
    /** Dark text drawn on bright accents such as Nova Gold and Phantom Noir. */
    public static final int ACCENT_TEXT_DARK = 0xFF0D0D10;
    /** White text drawn on darker accents such as Crimson Eclipse and Amethyst Void. */
    public static final int ACCENT_TEXT_LIGHT = 0xFFFFFFFF;
    /**
     * WCAG relative luminance at which an accent switches from white to dark text. It places
     * Nova Gold, Arctic Zero, Emerald Venom, Cyber Carbon, Sakura Dusk and Phantom Noir on dark
     * text, and Crimson Eclipse and Amethyst Void on white text.
     */
    private static final float BRIGHT_ACCENT_LUMINANCE = 0.30F;
    /** Default geometric shape tokens for the vector UI. */
    public static final float DEFAULT_CORNER_RADIUS = 16.0F;
    public static final float DEFAULT_BORDER_THICKNESS = 1.0F;
    public static final float DEFAULT_SHEEN_INTENSITY = 0.90F;
    public static final float DEFAULT_GLASS_BLUR = 0.65F;
    public static final SurfaceMaterial DEFAULT_MATERIAL = SurfaceMaterial.LIQUID_GLASS;

    private Theme() {
    }

    private static ThemeModule module() {
        return ThemeModule.instance();
    }

    /* ---------------------------------------------------------- raw settings */

    /** Primary accent exactly as picked, before any flow animation. */
    private static int rawPrimary() {
        ThemeModule module = module();
        return module != null ? module.primaryColor() : DEFAULT_PRIMARY;
    }

    /** Secondary accent exactly as picked, before any flow animation. */
    private static int rawSecondary() {
        ThemeModule module = module();
        return module != null ? module.secondaryColor() : DEFAULT_SECONDARY;
    }

    /** The active accent flow; defaults to {@code Gradient} before the module exists. */
    private static ThemeModule.Flow flow() {
        ThemeModule module = module();
        return module != null ? module.accentFlow() : ThemeModule.Flow.GRADIENT;
    }

    /** Theme-tinted dark glass veil drawn over the wallpaper, as full ARGB. */
    public static int windowTint() {
        ThemeModule module = module();
        return module != null ? module.windowTintColor() : DEFAULT_WINDOW_TINT;
    }

    /* ------------------------------------------------------ material tokens */

    /** Active flagship surface material; defaults to Liquid Glass before the module exists. */
    public static SurfaceMaterial material() {
        ThemeModule module = module();
        return module != null ? module.material() : DEFAULT_MATERIAL;
    }

    /** Corner radius in GUI pixels for major surfaces. */
    public static float cornerRadius() {
        ThemeModule module = module();
        return module != null ? module.cornerRadius() : DEFAULT_CORNER_RADIUS;
    }

    /** Border stroke thickness in GUI pixels for material panels. */
    public static float borderThickness() {
        ThemeModule module = module();
        return module != null ? module.borderThickness() : DEFAULT_BORDER_THICKNESS;
    }

    /** Specular sheen multiplier applied to every material surface. */
    public static float sheenIntensity() {
        ThemeModule module = module();
        return module != null ? module.sheenIntensity() : DEFAULT_SHEEN_INTENSITY;
    }

    /** Glass blur / refraction strength (0..1) for the backdrop sampler. */
    public static float glassBlur() {
        ThemeModule module = module();
        return module != null ? module.glassBlur() : DEFAULT_GLASS_BLUR;
    }

    /** Whether custom UI draws with the vector TrueType atlas instead of the bitmap font. */
    public static boolean vectorFont() {
        ThemeModule module = module();
        return module == null || module.vectorFont();
    }

    /** Stable key of the selected wallpaper. */
    public static String wallpaperKey() {
        ThemeModule module = module();
        return module != null ? module.wallpaperKey() : WallpaperGenerator.OBSIDIAN_GOLD;
    }

    /* -------------------------------------------------------- live accents */

    /** Live animated primary accent as full ARGB. */
    public static int primary() {
        return flowLeft();
    }

    /**
     * Live animated secondary accent as full ARGB: the picked secondary in {@code Static} and
     * {@code Gradient} flow, the pulsing secondary in {@code Breathing}, and the secondary
     * sliding back towards the primary in {@code Liquid Shift}.
     */
    public static int secondary() {
        int secondary = rawSecondary();
        return switch (flow()) {
            case STATIC, GRADIENT -> secondary;
            case BREATHING -> pulse(secondary, 1.0F + 0.16F * (float) Math.sin(seconds() * 2.1D + 0.9D));
            case LIQUID_SHIFT -> ColorUtils.lerp(secondary, rawPrimary(), liquidPhase());
        };
    }

    /** Whether the accent pair forms a gradient ({@code Gradient} or {@code Liquid Shift}). */
    public static boolean gradient() {
        ThemeModule.Flow flow = flow();
        return flow == ThemeModule.Flow.GRADIENT || flow == ThemeModule.Flow.LIQUID_SHIFT;
    }

    /** Primary accent with an explicit opacity, scaled by the picked alpha channel. */
    public static int primary(int alpha) {
        return withAlpha(primary(), alpha);
    }

    /** Left end of an accent gradient, with an explicit opacity. */
    public static int left(int alpha) {
        return withAlpha(flowLeft(), alpha);
    }

    /**
     * Right end of an accent gradient primitive, with an explicit opacity. Solid flows
     * ({@code Static}) return the primary so one code path paints a solid accent.
     */
    public static int right(int alpha) {
        return withAlpha(flowRight(), alpha);
    }

    /* ------------------------------------------------------ surface tokens */

    /**
     * Translucent frosted-glass module card fill: {@code #CC111116} with a subtle hint of the
     * theme's secondary hue so cards belong to the wallpaper behind them.
     */
    public static int cardBg() {
        return hint(0xCC111116, rawSecondary(), 0.10F);
    }

    /** Lifted frosted-glass card fill used while the pointer hovers a card. */
    public static int cardHoverBg() {
        return hint(0xDC18181F, rawPrimary(), 0.12F);
    }

    /** Deeper translucent glass for the sidebar, the header glass and floating bars. */
    public static int sidebarBg() {
        return hint(0xD90B0B0E, rawPrimary(), 0.07F);
    }

    /** Subtle 1px border for cards, dividers and inactive controls. */
    public static int border() {
        return hint(0xFF282830, rawPrimary(), 0.10F);
    }

    /** Accent border for active or hovered elements. */
    public static int accentBorder() {
        return withAlpha(flowLeft(), 190);
    }

    /** Accent border with an explicit opacity. */
    public static int accentBorder(int alpha) {
        return withAlpha(flowLeft(), alpha);
    }

    /** Low-alpha ambient accent glow painted behind active elements. */
    public static int glow() {
        return withAlpha(flowLeft(), 70);
    }

    /** Ambient accent glow with an explicit opacity. */
    public static int glow(int alpha) {
        return withAlpha(flowLeft(), alpha);
    }

    /**
     * High-contrast text colour for text drawn on top of an accent-filled control: dark
     * {@code #0D0D10} on bright accents, crisp white on darker accents.
     */
    public static int accentTextColor() {
        return textColorFor(flowLeft());
    }

    /** High-contrast text colour for an arbitrary accent fill. */
    public static int textColorFor(int accent) {
        return relativeLuminance(accent) >= BRIGHT_ACCENT_LUMINANCE
                ? ACCENT_TEXT_DARK : ACCENT_TEXT_LIGHT;
    }

    /**
     * Scales an accent colour by an explicit opacity while keeping its RGB and the custom
     * alpha channel. Renderers use this instead of {@code ColorUtils.rgba} so a translucent
     * custom theme is honoured everywhere.
     */
    public static int withAlpha(int color, int alpha) {
        return ColorUtils.scaleAlpha(color, alpha / 255.0F);
    }

    /* ----------------------------------------------------------- animation */

    private static int flowLeft() {
        int primary = rawPrimary();
        int secondary = rawSecondary();
        return switch (flow()) {
            case STATIC, GRADIENT -> primary;
            case BREATHING -> pulse(primary, 1.0F + 0.16F * (float) Math.sin(seconds() * 2.1D));
            case LIQUID_SHIFT -> ColorUtils.lerp(primary, secondary, liquidPhase());
        };
    }

    /** Gradient-pair right endpoint: solid primary for Static, pulsing/pairing otherwise. */
    private static int flowRight() {
        int primary = rawPrimary();
        int secondary = rawSecondary();
        return switch (flow()) {
            case STATIC -> primary;
            case GRADIENT -> secondary;
            case BREATHING -> pulse(secondary,
                    1.0F + 0.16F * (float) Math.sin(seconds() * 2.1D + 0.9D));
            case LIQUID_SHIFT -> ColorUtils.lerp(secondary, primary, liquidPhase());
        };
    }

    /** 0..1 phase of the Liquid Shift flow; sweeps primary to secondary and back. */
    private static float liquidPhase() {
        return 0.5F + 0.5F * (float) Math.sin(seconds() * 1.15D);
    }

    private static float seconds() {
        // Wrapping once an hour keeps the float small and the sine smooth indefinitely.
        return (Util.getMeasuringTimeMs() % 3_600_000L) / 1000.0F;
    }

    /** Scales the RGB channels of {@code color} by {@code factor}, keeping its alpha. */
    private static int pulse(int color, float factor) {
        int red = clampChannel(Math.round((color >>> 16 & 0xFF) * factor));
        int green = clampChannel(Math.round((color >>> 8 & 0xFF) * factor));
        int blue = clampChannel(Math.round((color & 0xFF) * factor));
        return color & 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static int clampChannel(int value) {
        return value < 0 ? 0 : Math.min(value, 255);
    }

    /* --------------------------------------------------------------- colour */

    /** Blends the RGB of {@code base} towards {@code tint} by {@code amount}, keeping alpha. */
    private static int hint(int base, int tint, float amount) {
        int red = mixChannel(base >>> 16 & 0xFF, tint >>> 16 & 0xFF, amount);
        int green = mixChannel(base >>> 8 & 0xFF, tint >>> 8 & 0xFF, amount);
        int blue = mixChannel(base & 0xFF, tint & 0xFF, amount);
        return base & 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static int mixChannel(int from, int to, float amount) {
        return clampChannel(Math.round(from + (to - from) * amount));
    }

    /** WCAG relative luminance of the RGB channels, in 0..1. */
    public static float relativeLuminance(int color) {
        float red = linearize(color >>> 16 & 0xFF);
        float green = linearize(color >>> 8 & 0xFF);
        float blue = linearize(color & 0xFF);
        return 0.2126F * red + 0.7152F * green + 0.0722F * blue;
    }

    private static float linearize(int channel) {
        float value = channel / 255.0F;
        return value <= 0.03928F ? value / 12.92F : (float) Math.pow((value + 0.055F) / 1.055F, 2.4D);
    }
}

package dev.novapremium.util;

import net.minecraft.util.math.MathHelper;

/**
 * Palette and colour helpers for Nova Premium.
 * <p>
 * Every colour in the mod is a packed ARGB integer (0xAARRGGBB), which is the format
 * {@link net.minecraft.client.gui.DrawContext} expects for fills and text.
 */
public final class ColorUtils {
    /** Deep, near-black background used by the splash screen. */
    public static final int BACKGROUND = 0x0A0A0F;
    /** Glass panel tint: rgb(15, 15, 25). */
    public static final int PANEL = 0x0F0F19;
    /**
     * The default Nova Premium accent, Nova Gold ({@code #FFE5B84B}). This is the canonical
     * definition of the accent that {@link Theme#DEFAULT_PRIMARY} and the Nova Gold preset
     * expose; every renderer should read it through {@link Theme} so a picked theme recolours
     * them all.
     */
    public static final int GOLD = 0xFFE5B84B;
    /**
     * The default secondary accent, deep amber gold ({@code #FFC69320}). Canonical definition
     * for {@link Theme#DEFAULT_SECONDARY} and the right end of the default gradient.
     */
    public static final int GOLD_DEEP = 0xFFC69320;
    /** Cyan accent, kept for the Cyber Cyan palette and legacy defaults. */
    public static final int CYAN = 0xFF00F0FF;
    /** Violet accent, kept for the Midnight Purple palette and legacy defaults. */
    public static final int VIOLET = 0xFF8B5CF6;

    private ColorUtils() {
    }

    /** Opaque ARGB from a plain 0xRRGGBB value. */
    public static int rgb(int rgb) {
        return 0xFF000000 | (rgb & 0xFFFFFF);
    }

    /** ARGB from a plain 0xRRGGBB value plus an explicit alpha. */
    public static int rgba(int rgb, int alpha) {
        return (alpha & 0xFF) << 24 | (rgb & 0xFFFFFF);
    }

    /** ARGB from separate channels. */
    public static int rgba(int red, int green, int blue, int alpha) {
        return (alpha & 0xFF) << 24 | (red & 0xFF) << 16 | (green & 0xFF) << 8 | (blue & 0xFF);
    }

    public static int alpha(int color) {
        return color >>> 24 & 0xFF;
    }

    /** Multiplies the alpha channel of {@code color} by {@code factor} (clamped to 0..1). */
    public static int scaleAlpha(int color, float factor) {
        int newAlpha = Math.round((color >>> 24 & 0xFF) * MathHelper.clamp(factor, 0.0F, 1.0F));
        return (newAlpha & 0xFF) << 24 | color & 0xFFFFFF;
    }

    /** Linear interpolation between two ARGB colours in all four channels. */
    public static int lerp(int from, int to, float delta) {
        float t = MathHelper.clamp(delta, 0.0F, 1.0F);
        return lerpChannel(from, to, t, 24)
                | lerpChannel(from, to, t, 16)
                | lerpChannel(from, to, t, 8)
                | lerpChannel(from, to, t, 0);
    }

    private static int lerpChannel(int from, int to, float delta, int shift) {
        float start = from >>> shift & 0xFF;
        float end = to >>> shift & 0xFF;
        int value = Math.round(start + (end - start) * delta);
        return (value & 0xFF) << shift;
    }
}

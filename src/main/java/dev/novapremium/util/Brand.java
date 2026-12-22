package dev.novapremium.util;

import dev.novapremium.NovaPremiumClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

/**
 * Shared Nova Premium menu chrome: the deep gradient backdrop and the small caption voice used by
 * the home screen and the startup screen.
 * <p>
 * Keeping these in one place means the two branded screens cannot drift apart, and a colour
 * or spacing change in the client's identity only has to be made once.
 */
public final class Brand {
    /** Bottom-corner branding, e.g. {@code Nova Premium v2.6.0}. */
    public static final String FOOTER = "Nova Premium v" + NovaPremiumClient.VERSION;

    /** The startup/home screen subtitle, exactly as the client is named. */
    private static final String TAGLINE = "Nova Premium";
    private static final int TAGLINE_SPACING = 2;
    private static final int GRID_SPACING = 48;

    private Brand() {
    }

    /**
     * Paints the branded home-screen backdrop: a vertical dark gradient, a faint technical
     * grid, a cyan bloom behind the header, a violet counterweight low on the right and a soft
     * vignette.
     *
     * @param opacity 0..1, used by the splash screen's fade-out
     */
    public static void backdrop(DrawContext context, float opacity) {
        backdrop(context, opacity, true);
    }

    /**
     * Paints the branded backdrop, optionally without the technical grid.
     * <p>
     * The startup screen asks for the gridless variant: a clean gradient behind the centred logo
     * reads calmer than a measured grid, and the splash has no content for a grid to align to.
     *
     * @param opacity 0..1, used by the splash screen's fade-out
     * @param grid    whether to draw the faint technical grid
     */
    public static void backdrop(DrawContext context, float opacity, boolean grid) {
        float fade = MathHelper.clamp(opacity, 0.0F, 1.0F);
        if (fade <= 0.004F) {
            return;
        }

        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();

        // The dark backdrop picks up the active theme's window tint so the main menu and the
        // splash screen change character together with the ClickGUI.
        int glass = Theme.windowTint() | 0xFF000000;
        int top = ColorUtils.lerp(ColorUtils.rgba(0x121823, 255), glass, 0.38F);
        int bottom = ColorUtils.lerp(ColorUtils.rgba(0x07080C, 255), glass, 0.30F);
        context.fillGradient(0, 0, width, height,
                ColorUtils.scaleAlpha(top, fade), ColorUtils.scaleAlpha(bottom, fade));

        if (grid) {
            int line = ColorUtils.scaleAlpha(ColorUtils.rgba(0xFFFFFF, 8), fade);
            for (int x = 0; x < width; x += GRID_SPACING) {
                context.fill(x, 0, x + 1, height, line);
            }
            for (int y = 0; y < height; y += GRID_SPACING) {
                context.fill(0, y, width, y + 1, line);
            }
        }

        RenderUtils.glow(context, width / 2.0F - 220.0F, height * 0.05F, 440.0F, 150.0F, 74.0F,
                ColorUtils.scaleAlpha(Theme.glow(34), fade), 8, 48.0F);
        RenderUtils.glow(context, width * 0.83F, height * 0.7F, 280.0F, 190.0F, 84.0F,
                ColorUtils.scaleAlpha(Theme.right(30), fade), 7, 42.0F);

        // Soft vignette keeps the centre of the screen the brightest area.
        context.fillGradient(0, 0, width, Math.round(height * 0.14F),
                ColorUtils.scaleAlpha(ColorUtils.rgba(0x000000, 110), fade),
                ColorUtils.scaleAlpha(ColorUtils.rgba(0x000000, 0), fade));
        context.fillGradient(0, Math.round(height * 0.84F), width, height,
                ColorUtils.scaleAlpha(ColorUtils.rgba(0x000000, 0), fade),
                ColorUtils.scaleAlpha(ColorUtils.rgba(0x000000, 140), fade));
    }

    /** Draws the letter-spaced "Nova Premium" caption centred on {@code centerX}. */
    public static void tagline(DrawContext context, TextRenderer textRenderer, float centerX,
                               float y, float opacity) {
        float fade = MathHelper.clamp(opacity, 0.0F, 1.0F);
        if (fade <= 0.004F) {
            return;
        }
        int caption = ColorUtils.lerp(ColorUtils.rgba(0x9AA7B8, 200),
                Theme.withAlpha(Theme.primary(), 220), 0.55F);
        RenderUtils.spacedText(context, textRenderer, TAGLINE,
                centerX - RenderUtils.spacedWidth(textRenderer, TAGLINE, TAGLINE_SPACING) / 2.0F,
                y, TAGLINE_SPACING,
                ColorUtils.scaleAlpha(caption, fade), false);
    }
}

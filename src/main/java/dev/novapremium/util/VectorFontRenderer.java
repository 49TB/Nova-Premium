package dev.novapremium.util;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import dev.novapremium.NovaPremiumClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * High-DPI TrueType vector font atlas for the Nova Premium custom UI.
 * <p>
 * Glyphs are rasterised with Java AWT at 3.0x oversampling (30px em for the 10px GUI size)
 * using maximum text anti-aliasing, fractional metrics and quality rendering, packed into a
 * 2048x2048 {@link NativeImageBackedTexture} and sampled with GL_LINEAR at every scale. The
 * result is smooth vector typography at any GUI scale instead of the pixelated bitmap font.
 * <p>
 * A bundled {@code assets/novapremium/font/vector.ttf} is used when present; otherwise a
 * clean geometric sans-serif installed on the system (Inter, Segoe UI, SF Pro, Roboto, Noto
 * Sans, DejaVu Sans) is selected, with the logical {@code SansSerif} family as a final
 * fallback. Any AWT failure disables the vector path and callers fall back to the vanilla
 * {@code TextRenderer}, so the client never crashes because of a missing font.
 */
public final class VectorFontRenderer {
    /** GUI pixel size of one text line, matching the vanilla nine-pixel row. */
    public static final float LINE_HEIGHT = 9.0F;
    /** Oversampling factor of the glyph atlas (task range 2.5x-3.0x). */
    public static final int OVERSAMPLE = 3;
    /** Em size in GUI pixels; at 3x this rasterises at 30px. */
    private static final float EM_SIZE = 10.0F;
    private static final int ATLAS_SIZE = 2048;
    /** Baseline offset from the top of a nine-pixel text row. */
    private static final float BASELINE = 7.6F;

    private static final String[] PREFERRED_FAMILIES = {
            "Inter", "Segoe UI Variable Display", "Segoe UI", "SF Pro Display", "SF Pro Text",
            "Helvetica Neue", "Roboto", "Noto Sans", "Open Sans", "DejaVu Sans", "Arial"
    };

    private static Font baseFont;
    private static boolean initialised;
    private static boolean failed;
    private static Atlas regular;
    private static Atlas bold;

    static {
        // Must run before any java.awt class initialises. The atlas is rasterised offscreen,
        // so AWT never needs a window and must not try to open one inside the game.
        System.setProperty("java.awt.headless", "true");
    }

    private VectorFontRenderer() {
    }

    /** Whether the vector font is enabled in settings and usable on this machine. */
    public static boolean isAvailable() {
        ensureInitialised();
        return !failed && regular != null && bold != null;
    }

    public static float lineHeight() {
        return LINE_HEIGHT;
    }

    /** Width of {@code text} in GUI pixels (regular weight). */
    public static float width(String text) {
        return width(text, false);
    }

    /** Width of {@code text} in GUI pixels; bold uses the bold atlas metrics. */
    public static float width(String text, boolean boldWeight) {
        if (text == null || text.isEmpty()) {
            return 0.0F;
        }
        ensureInitialised();
        Atlas atlas = boldWeight ? bold : regular;
        if (atlas == null) {
            return text.length() * 6.0F;
        }
        float width = 0.0F;
        for (int i = 0; i < text.length(); i++) {
            Glyph glyph = atlas.glyph(text.codePointAt(i));
            width += glyph.advance / (float) OVERSAMPLE;
            if (Character.isSupplementaryCodePoint(text.codePointAt(i))) {
                i++;
            }
        }
        return width;
    }

    /** Width of letter-spaced text in GUI pixels. */
    public static float spacedWidth(String text, float spacing) {
        if (text == null || text.isEmpty()) {
            return 0.0F;
        }
        ensureInitialised();
        Atlas atlas = regular;
        if (atlas == null) {
            return text.length() * 6.0F;
        }
        float width = 0.0F;
        for (int i = 0; i < text.length(); i++) {
            Glyph glyph = atlas.glyph(text.charAt(i));
            width += glyph.advance / (float) OVERSAMPLE;
        }
        return width + Math.max(0, text.length() - 1) * spacing;
    }

    /** Truncates {@code text} with a trailing {@code ..} so it fits inside {@code maxWidth}. */
    public static String fit(String text, float maxWidth, boolean boldWeight) {
        if (text == null || maxWidth <= 0.0F) {
            return "";
        }
        if (width(text, boldWeight) <= maxWidth) {
            return text;
        }
        String ellipsis = "..";
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            if (width(builder.toString() + text.charAt(i) + ellipsis, boldWeight) > maxWidth) {
                break;
            }
            builder.append(text.charAt(i));
        }
        return builder + ellipsis;
    }

    /** Draws text at the given top-left corner. */
    public static void draw(DrawContext context, String text, float x, float y, int color,
                            boolean shadow) {
        draw(context, text, x, y, color, shadow, false);
    }

    public static void draw(DrawContext context, String text, float x, float y, int color,
                            boolean shadow, boolean boldWeight) {
        if (text == null || text.isEmpty() || ColorUtils.alpha(color) <= 0) {
            return;
        }
        ensureInitialised();
        Atlas atlas = boldWeight ? bold : regular;
        if (atlas == null) {
            return;
        }
        // Bake every glyph for the string first, then upload the atlas once so a character
        // used for the very first time appears on the same frame.
        atlas.ensureGlyphs(text);
        if (!atlas.ensureUploaded()) {
            return;
        }
        Matrix3x2fStack matrices = context.getMatrices();
        if (shadow) {
            int shadowColor = shadowColor(color);
            drawGlyphs(context, atlas, text, x + 0.85F, y + 0.85F, shadowColor, matrices);
        }
        drawGlyphs(context, atlas, text, x, y, color, matrices);
    }

    private static void drawGlyphs(DrawContext context, Atlas atlas, String text, float x, float y,
                                   int color, Matrix3x2fStack matrices) {
        float cursor = x;
        float scale = 1.0F / OVERSAMPLE;
        for (int i = 0; i < text.length(); i++) {
            int codePoint = text.codePointAt(i);
            Glyph glyph = atlas.glyph(codePoint);
            if (glyph.width > 0 && glyph.height > 0) {
                matrices.pushMatrix();
                matrices.translate(cursor + glyph.offsetX * scale,
                        y + BASELINE + glyph.offsetY * scale);
                matrices.scale(scale, scale);
                context.drawTexture(RenderPipelines.GUI_TEXTURED, atlas.identifier,
                        0, 0, (float) glyph.atlasX, (float) glyph.atlasY,
                        glyph.width, glyph.height, glyph.width, glyph.height,
                        ATLAS_SIZE, ATLAS_SIZE, color);
                matrices.popMatrix();
            }
            cursor += glyph.advance * scale;
            if (Character.isSupplementaryCodePoint(codePoint)) {
                i++;
            }
        }
    }

    /** Draws centred text around {@code centerX}. */
    public static void drawCentered(DrawContext context, String text, float centerX, float y,
                                    int color, boolean shadow) {
        draw(context, text, centerX - width(text, false) / 2.0F, y, color, shadow, false);
    }

    public static void drawCentered(DrawContext context, String text, float centerX, float y,
                                    int color, boolean shadow, boolean boldWeight) {
        draw(context, text, centerX - width(text, boldWeight) / 2.0F, y, color, shadow,
                boldWeight);
    }

    /** Draws letter-spaced text and returns the end x position. */
    public static float drawSpaced(DrawContext context, String text, float x, float y,
                                   float spacing, int color, boolean shadow) {
        if (text == null || text.isEmpty()) {
            return x;
        }
        float cursor = x;
        for (int i = 0; i < text.length(); i++) {
            String character = String.valueOf(text.charAt(i));
            draw(context, character, cursor, y, color, shadow, false);
            cursor += width(character, false) + spacing;
        }
        return cursor;
    }

    private static int shadowColor(int color) {
        int alpha = Math.round(ColorUtils.alpha(color) * 0.62F);
        return alpha << 24;
    }

    /* ------------------------------------------------------------- font setup */

    private static synchronized void ensureInitialised() {
        if (initialised) {
            return;
        }
        // Only build the AWT metrics atlas on the render thread during a real frame.
        // Measuring done during mod initialisation or on worker threads keeps the vanilla
        // fallback width; the atlas appears lazily on the first rendered frame.
        if (!RenderSystem.isOnRenderThread()) {
            return;
        }
        initialised = true;
        try {
            System.setProperty("java.awt.headless", "true");
            baseFont = loadBaseFont();
            regular = new Atlas(Font.PLAIN, "font/vector_regular_6a3d");
            bold = new Atlas(Font.BOLD, "font/vector_bold_6a3d");
            // Pre-bake printable ASCII and Latin-1 so the common case never re-uploads.
            for (int cp = 32; cp <= 126; cp++) {
                regular.glyph(cp);
                bold.glyph(cp);
            }
            for (int cp = 160; cp <= 255; cp++) {
                regular.glyph(cp);
                bold.glyph(cp);
            }
            // The GPU texture is created lazily on the first draw so measuring text never
            // needs a GL context and cannot fail before the renderer is ready.
        } catch (Throwable throwable) {
            failed = true;
            regular = null;
            bold = null;
            NovaPremiumClient.LOGGER.warn("Vector font unavailable, using vanilla font: {}",
                    throwable.toString());
        }
    }

    private static Font loadBaseFont() {
        float pixelSize = EM_SIZE * OVERSAMPLE;
        try (InputStream stream = VectorFontRenderer.class.getResourceAsStream(
                "/assets/novapremium/font/vector.ttf")) {
            if (stream != null) {
                Font bundled = Font.createFont(Font.TRUETYPE_FONT, stream);
                return bundled.deriveFont(Font.PLAIN, pixelSize);
            }
        } catch (IOException | FontFormatException exception) {
            NovaPremiumClient.LOGGER.warn("Bundled vector font could not be loaded: {}",
                    exception.getMessage());
        }
        try {
            String[] available = GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getAvailableFontFamilyNames();
            for (String preferred : PREFERRED_FAMILIES) {
                for (String family : available) {
                    if (family.equalsIgnoreCase(preferred)) {
                        return new Font(family, Font.PLAIN, Math.round(pixelSize));
                    }
                }
            }
        } catch (Throwable ignored) {
            // Headless or restricted graphics environment: use the logical fallback below.
        }
        return new Font(Font.SANS_SERIF, Font.PLAIN, Math.round(pixelSize));
    }

    /* ----------------------------------------------------------------- atlas */

    private static final class Glyph {
        final int atlasX;
        final int atlasY;
        final int width;
        final int height;
        final int offsetX;
        final int offsetY;
        final float advance;

        Glyph(int atlasX, int atlasY, int width, int height, int offsetX, int offsetY,
              float advance) {
            this.atlasX = atlasX;
            this.atlasY = atlasY;
            this.width = width;
            this.height = height;
            this.offsetX = offsetX;
            this.offsetY = offsetY;
            this.advance = advance;
        }
    }

    private static final class Atlas {
        private static GlSampler linearSampler;

        private final Font font;
        private final Identifier identifier;
        private final NativeImage image;
        private NativeImageBackedTexture texture;
        private final FontRenderContext renderContext;
        private final Map<Integer, Glyph> glyphs = new HashMap<>();
        private int penX;
        private int penY;
        private int rowHeight;
        private boolean dirty;

        Atlas(int awtStyle, String texturePath) {
            this.font = baseFont.deriveFont(awtStyle);
            this.identifier = Identifier.of(NovaPremiumClient.MOD_ID, texturePath);
            this.image = new NativeImage(ATLAS_SIZE, ATLAS_SIZE, false);
            // NativeImage memory is not guaranteed to be zeroed; clear the atlas explicitly
            // so no stray uninitialised pixels can appear around glyphs.
            this.image.fillRect(0, 0, ATLAS_SIZE, ATLAS_SIZE, 0);
            this.renderContext = new FontRenderContext(null, true, true);
        }

        void ensureGlyphs(String text) {
            for (int i = 0; i < text.length(); i++) {
                int codePoint = text.codePointAt(i);
                glyph(codePoint);
                if (Character.isSupplementaryCodePoint(codePoint)) {
                    i++;
                }
            }
        }

        Glyph glyph(int codePoint) {
            Glyph glyph = this.glyphs.get(codePoint);
            if (glyph != null) {
                return glyph;
            }
            try {
                glyph = bake(codePoint);
            } catch (Throwable throwable) {
                // One malformed glyph must never break text rendering; keep its advance so
                // the following characters stay in place, and draw nothing for it.
                glyph = new Glyph(0, 0, 0, 0, 0, 0, EM_SIZE * OVERSAMPLE * 0.6F);
            }
            this.glyphs.put(codePoint, glyph);
            return glyph;
        }

        private Glyph bake(int codePoint) {
            String text = new String(Character.toChars(codePoint));
            GlyphVector vector = this.font.createGlyphVector(this.renderContext, text);
            float advance = (float) vector.getGlyphPosition(Math.max(1, vector.getNumGlyphs())).getX();
            Rectangle2D bounds = vector.getPixelBounds(this.renderContext, 0.0F, 0.0F);
            int originX = (int) Math.floor(bounds.getX());
            int originY = (int) Math.floor(bounds.getY());
            int width = Math.max(0, (int) Math.ceil(bounds.getWidth()));
            int height = Math.max(0, (int) Math.ceil(bounds.getHeight()));
            if (width <= 0 || height <= 0 || Character.isWhitespace(codePoint)) {
                return new Glyph(0, 0, 0, 0, 0, 0, advance);
            }
            int paddedWidth = width + 2;
            int paddedHeight = height + 2;
            if (this.penX + paddedWidth > ATLAS_SIZE) {
                this.penX = 0;
                this.penY += this.rowHeight + 2;
                this.rowHeight = 0;
            }
            if (this.penY + paddedHeight > ATLAS_SIZE) {
                // Atlas full: fall back to a blank glyph of the right advance.
                return new Glyph(0, 0, 0, 0, 0, 0, advance);
            }
            int atlasX = this.penX;
            int atlasY = this.penY;
            this.penX += paddedWidth + 2;
            this.rowHeight = Math.max(this.rowHeight, paddedHeight);

            BufferedImage tile = new BufferedImage(paddedWidth, paddedHeight,
                    BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = tile.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,
                        RenderingHints.VALUE_FRACTIONALMETRICS_ON);
                graphics.setRenderingHint(RenderingHints.KEY_RENDERING,
                        RenderingHints.VALUE_RENDER_QUALITY);
                graphics.setColor(Color.WHITE);
                graphics.drawGlyphVector(vector, 1.0F - originX, 1.0F - originY);
            } finally {
                graphics.dispose();
            }
            for (int y = 0; y < paddedHeight; y++) {
                for (int x = 0; x < paddedWidth; x++) {
                    int alpha = tile.getRGB(x, y) >>> 24 & 0xFF;
                    if (alpha > 0) {
                        this.image.setColorArgb(atlasX + x, atlasY + y, alpha << 24 | 0xFFFFFF);
                    }
                }
            }
            this.dirty = true;
            return new Glyph(atlasX, atlasY, paddedWidth, paddedHeight,
                    originX - 1, originY - 1, advance);
        }

        /** Creates and registers the GPU atlas on first draw, then uploads new glyphs. */
        boolean ensureUploaded() {
            if (!RenderSystem.isOnRenderThread()) {
                return false;
            }
            if (this.texture == null) {
                MinecraftClient client = MinecraftClient.getInstance();
                if (client == null || client.getTextureManager() == null) {
                    return false;
                }
                try {
                    this.texture = new AtlasTexture(this.image);
                    client.getTextureManager().registerTexture(this.identifier, this.texture);
                    this.dirty = false;
                } catch (RuntimeException exception) {
                    NovaPremiumClient.LOGGER.debug("Vector font atlas creation failed: {}",
                            exception.getMessage());
                    this.texture = null;
                    return false;
                }
                return true;
            }
            if (!this.dirty) {
                return true;
            }
            try {
                this.texture.upload();
                this.dirty = false;
            } catch (RuntimeException exception) {
                NovaPremiumClient.LOGGER.debug("Vector font atlas upload failed: {}",
                        exception.getMessage());
            }
            return true;
        }
    }

    /** Native-image atlas texture with a linear sampler for smooth high-DPI text. */
    private static final class AtlasTexture extends NativeImageBackedTexture {
        private AtlasTexture(NativeImage image) {
            super(() -> "Nova Premium vector font atlas", image);
            if (Atlas.linearSampler == null) {
                Atlas.linearSampler = new GlSampler(AddressMode.CLAMP_TO_EDGE,
                        AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, 1,
                        OptionalDouble.empty());
            }
            this.sampler = Atlas.linearSampler;
        }
    }
}

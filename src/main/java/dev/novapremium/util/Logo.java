package dev.novapremium.util;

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
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix3x2fStack;

import java.io.InputStream;
import java.util.OptionalDouble;

/**
 * The Nova Premium brand mark.
 * <p>
 * The logo is a transparent PNG in the mod's resources. It is registered as a normal
 * texture, but with a {@link GlSampler} using {@link FilterMode#LINEAR} for both
 * minification and magnification, so the mark stays smooth at any GUI scale instead of
 * showing the pixel stair-steps of the default nearest-neighbour GUI sampling.
 * <p>
 * Drawing is deliberately tiny: one tinted quad (plus an optional silhouette glow and drop
 * shadow) through the vanilla GUI pipeline, so the same call works in the HUD, on the main
 * menu and over the splash screen.
 */
public final class Logo {
    /** Identifier of {@code assets/novapremium/textures/logo.png}. */
    public static final Identifier TEXTURE = Identifier.of(NovaPremiumClient.MOD_ID, "textures/logo.png");

    /** Native (already trimmed) size of the packaged texture. */
    public static final int TEXTURE_WIDTH = 655;
    public static final int TEXTURE_HEIGHT = 513;
    public static final float ASPECT = TEXTURE_WIDTH / (float) TEXTURE_HEIGHT;

    private static final String RESOURCE = "/assets/novapremium/textures/logo.png";

    private static boolean loadAttempted;
    private static boolean available;
    private static GlSampler linearSampler;

    private Logo() {
    }

    /** Width the logo occupies when drawn at {@code height}. */
    public static float widthFor(float height) {
        return Math.max(0.0F, height) * ASPECT;
    }

    /**
     * Radius of the silhouette glow at {@code height}. Shared with the watermark so its
     * reported HUD bounds always cover everything {@link #draw} paints.
     */
    public static float glowMargin(float height) {
        return Math.max(1.5F, height * 0.045F);
    }

    /**
     * Loads and registers the logo texture ahead of a pass that cannot create a
     * {@link DrawContext}, such as the 3D nametag's render-command submission.
     */
    public static boolean prepare() {
        return ensureLoaded();
    }

    /** Draws the logo with its top-left corner at {@code x}/{@code y}. */
    public static void draw(DrawContext context, float x, float y, float height, float opacity, boolean glow) {
        if (height < 1.0F) {
            return;
        }
        float alpha = MathHelper.clamp(opacity, 0.0F, 1.0F);
        if (alpha <= 0.004F || !ensureLoaded()) {
            return;
        }

        int left = Math.round(x);
        int top = Math.round(y);
        int width = Math.max(1, Math.round(widthFor(height)));
        int pixelHeight = Math.max(1, Math.round(height));

        if (glow) {
            float radius = glowMargin(height);

            // Drop shadow first, so the mark keeps its edge on light backgrounds.
            blit(context, left + 1, top + Math.max(1, Math.round(radius)), width, pixelHeight,
                    ColorUtils.rgba(0x05060A, Math.round(110.0F * alpha)));

            // Eight low-alpha copies form a soft cyan halo that follows the silhouette.
            int halo = Theme.primary(Math.round(30.0F * alpha));
            int steps = 8;
            for (int i = 0; i < steps; i++) {
                double angle = i * (Math.PI * 2.0D / steps);
                int offsetX = Math.round((float) Math.cos(angle) * radius);
                int offsetY = Math.round((float) Math.sin(angle) * radius);
                blit(context, left + offsetX, top + offsetY, width, pixelHeight, halo);
            }
        }

        blit(context, left, top, width, pixelHeight,
                ColorUtils.rgba(0xFFFFFF, Math.round(255.0F * alpha)));
    }

    /** Draws the logo with its top edge at {@code y} and its horizontal centre at {@code centerX}. */
    public static void drawCentered(DrawContext context, float centerX, float y, float height, float opacity, boolean glow) {
        draw(context, centerX - widthFor(height) / 2.0F, y, height, opacity, glow);
    }

    /**
     * Draws the whole texture at native size through a scaled matrix. Keeping the quad at
     * its native dimensions means the source region is unambiguous; the matrix handles the
     * resize, and the linear sampler does the rest.
     */
    private static void blit(DrawContext context, int x, int y, int width, int height, int color) {
        if (width <= 0 || height <= 0) {
            return;
        }
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(width / (float) TEXTURE_WIDTH, height / (float) TEXTURE_HEIGHT);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, TEXTURE, 0, 0, 0.0F, 0.0F,
                TEXTURE_WIDTH, TEXTURE_HEIGHT, TEXTURE_WIDTH, TEXTURE_HEIGHT, color);
        matrices.popMatrix();
    }

    /**
     * Loads the PNG on first use, on the render thread, then registers it with a linear
     * sampler. Running lazily keeps client start-up untouched and guarantees the GPU upload
     * happens once a context exists.
     */
    private static boolean ensureLoaded() {
        if (loadAttempted) {
            return available;
        }
        loadAttempted = true;
        try (InputStream stream = Logo.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                NovaPremiumClient.LOGGER.error("Nova Premium logo texture is missing from the jar ({})", RESOURCE);
                return false;
            }
            NativeImage image = NativeImage.read(stream);
            MinecraftClient.getInstance().getTextureManager()
                    .registerTexture(TEXTURE, new LinearTexture(image));
            available = true;
            NovaPremiumClient.LOGGER.debug("Loaded Nova Premium logo texture {}x{}", image.getWidth(), image.getHeight());
        } catch (Exception exception) {
            NovaPremiumClient.LOGGER.error("Unable to load the Nova Premium logo texture", exception);
            available = false;
        }
        return available;
    }

    /** A native-image texture whose sampler asks the GPU for GL_LINEAR at every scale. */
    private static final class LinearTexture extends NativeImageBackedTexture {
        private LinearTexture(NativeImage image) {
            super(() -> "Nova Premium logo", image);
            if (linearSampler == null) {
                linearSampler = new GlSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                        FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty());
            }
            // Native-image textures are created with the default GUI sampler; swapping it
            // for the shared linear one is what makes every downscale smooth.
            this.sampler = linearSampler;
        }
    }
}

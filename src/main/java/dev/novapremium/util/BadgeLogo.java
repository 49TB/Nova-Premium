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
 * The dedicated emblem for the "Before Name Icon" module.
 * <p>
 * The attached clean emblem was exported on a wide transparent canvas. This resource is the same
 * artwork trimmed to its alpha bounds (591x673, with four transparent pixels of breathing room),
 * so the star fills the badge instead of shrinking into a large empty square. Keeping it in its
 * own texture and loader leaves {@link Logo} - and therefore the watermark, loading screen, title
 * screen and every other branded surface - pointing at {@code logo.png} unchanged.
 * <p>
 * Like {@link Logo}, the PNG is registered with a {@link GlSampler} that uses
 * {@link FilterMode#LINEAR} for minification and magnification and a single mip level, so the
 * matrix-scaled full-texture quad stays smooth without mipmap blur.
 */
public final class BadgeLogo {
    /** Identifier of {@code assets/novapremium/textures/nova-logo-clean-transparent.png}. */
    public static final Identifier TEXTURE = Identifier.of(NovaPremiumClient.MOD_ID,
            "textures/nova-logo-clean-transparent.png");

    /** Native size of the trimmed emblem resource. */
    public static final int TEXTURE_WIDTH = 591;
    public static final int TEXTURE_HEIGHT = 673;
    public static final float ASPECT = TEXTURE_WIDTH / (float) TEXTURE_HEIGHT;

    private static final String RESOURCE = "/assets/novapremium/textures/nova-logo-clean-transparent.png";

    private static boolean loadAttempted;
    private static boolean available;
    private static GlSampler linearSampler;

    private BadgeLogo() {
    }

    /** Width the emblem occupies when drawn at {@code height}. */
    public static float widthFor(float height) {
        return Math.max(0.0F, height) * ASPECT;
    }

    /** Loads the badge texture ahead of a pass that cannot create a {@link DrawContext}. */
    public static boolean prepare() {
        return ensureLoaded();
    }

    /** Draws the emblem with its top-left corner at {@code x}/{@code y}. */
    public static void draw(DrawContext context, float x, float y, float height, float opacity) {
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
        blit(context, left, top, width, pixelHeight,
                ColorUtils.rgba(0xFFFFFF, Math.round(255.0F * alpha)));
    }

    /**
     * Draws the whole texture at native size through a scaled matrix, so the quad samples the
     * full {@code 0.0..1.0} UV range and the linear sampler handles the resize.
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

    /** Loads the PNG on first use, on the render thread, with a linear sampler. */
    private static boolean ensureLoaded() {
        if (loadAttempted) {
            return available;
        }
        loadAttempted = true;
        try (InputStream stream = BadgeLogo.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                NovaPremiumClient.LOGGER.error("Nova Premium badge texture is missing from the jar ({})", RESOURCE);
                return false;
            }
            NativeImage image = NativeImage.read(stream);
            MinecraftClient.getInstance().getTextureManager()
                    .registerTexture(TEXTURE, new LinearTexture(image));
            available = true;
            NovaPremiumClient.LOGGER.debug("Loaded Nova Premium badge texture {}x{}", image.getWidth(), image.getHeight());
        } catch (Exception exception) {
            NovaPremiumClient.LOGGER.error("Unable to load the Nova Premium badge texture", exception);
            available = false;
        }
        return available;
    }

    /** A native-image texture whose sampler asks the GPU for GL_LINEAR at every scale. */
    private static final class LinearTexture extends NativeImageBackedTexture {
        private LinearTexture(NativeImage image) {
            super(() -> "Nova Premium badge", image);
            if (linearSampler == null) {
                linearSampler = new GlSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                        FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty());
            }
            this.sampler = linearSampler;
        }
    }
}

package dev.novapremium.util;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.novapremium.NovaPremiumClient;
import dev.novapremium.mixin.DrawContextAccessor;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

/**
 * True signed-distance-field rounded rectangles.
 * <p>
 * Every shape is submitted as one sub-pixel quad through a dedicated pipeline whose fragment
 * shader evaluates an exact rounded-box SDF and uses {@code fwidth}/{@code smoothstep} to
 * produce a one-pixel anti-aliased edge in <em>framebuffer</em> space. Because the shader has
 * the real float rectangle (including radius and border thickness), no corner is ever snapped
 * to the integer pixel grid and there are no stair steps at any GUI scale.
 * <p>
 * The rectangle data travels through the existing overlay/light vertex attributes rather than
 * a uniform: the GUI renderer batches arbitrary {@link SimpleGuiElementRenderState}s, but does
 * not upload per-element custom uniforms. UV1 carries the size, UV2 the radius/thickness, UV0
 * the local fragment position and the color attribute the tint (which also allows gradients).
 */
public final class SdfRenderer {
    /** Size is encoded in quarter-pixels; 16 bits covers screens up to 8191 GUI pixels. */
    private static final float SIZE_SCALE = 4.0F;
    /** Radius and border thickness are encoded in sixteenths of a pixel. */
    private static final float PARAM_SCALE = 16.0F;
    /**
     * The quad is expanded past the shape so the fragment shader can shade the pixels whose
     * centres lie just outside the silhouette. Without this, the outer half of the
     * one-pixel feather would be clipped by the quad itself and the edge would fall back to
     * a hard pixel boundary. The extra ring is transparent and costs only a few fragments.
     */
    private static final float PAD = 1.5F;

    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.of(NovaPremiumClient.MOD_ID, "pipeline/sdf_rounded_rect"))
            .withVertexShader(Identifier.of(NovaPremiumClient.MOD_ID, "core/sdf_rounded_rect"))
            .withFragmentShader(Identifier.of(NovaPremiumClient.MOD_ID, "core/sdf_rounded_rect"))
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL,
                    VertexFormat.DrawMode.QUADS)
            // Declaring the standard blocks is required for the shader program to bind them:
            // only the names listed here are uploaded, and the GUI projection/color modulator
            // live in these two uniform buffers.
            .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
            .withUniform("Projection", UniformType.UNIFORM_BUFFER)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build();

    private SdfRenderer() {
    }

    /** Fills an anti-aliased rounded rectangle. */
    public static void rect(DrawContext context, float x, float y, float width, float height,
                            float radius, int color) {
        submit(context, x, y, width, height, radius, 0.0F, color, color);
    }

    /** Fills a rounded rectangle whose left and right edges carry different colors. */
    public static void gradient(DrawContext context, float x, float y, float width, float height,
                                float radius, int leftColor, int rightColor) {
        submit(context, x, y, width, height, radius, 0.0F, leftColor, rightColor);
    }

    /** Draws an anti-aliased rounded outline of {@code thickness} inside the rectangle edge. */
    public static void border(DrawContext context, float x, float y, float width, float height,
                              float radius, float thickness, int color) {
        submit(context, x, y, width, height, radius, Math.max(1.0F, thickness), color, color);
    }

    /** Draws a rounded outline whose ring fades from {@code leftColor} to {@code rightColor}. */
    public static void borderGradient(DrawContext context, float x, float y, float width, float height,
                                      float radius, float thickness, int leftColor, int rightColor) {
        submit(context, x, y, width, height, radius, Math.max(1.0F, thickness), leftColor, rightColor);
    }

    private static void submit(DrawContext context, float x, float y, float width, float height,
                               float radius, float thickness, int leftColor, int rightColor) {
        if (width <= 0.0F || height <= 0.0F || !(context instanceof DrawContextAccessor accessor)) {
            return;
        }
        ScreenRect scissor = context instanceof ScissorProvider provider
                ? provider.nova$currentScissor() : null;
        if (scissor != null && (scissor.width() <= 0 || scissor.height() <= 0)) {
            return;
        }
        GuiRenderState state = accessor.nova$state();
        Matrix3x2f pose = new Matrix3x2f(context.getMatrices());
        state.addSimpleElement(new Element(pose, x, y, width, height, radius, thickness,
                leftColor, rightColor, scissor));
    }

    /** One deferred quad; the GUI renderer groups these by pipeline and scissor. */
    private static final class Element implements SimpleGuiElementRenderState {
        private static final TextureSetup NO_TEXTURE = TextureSetup.empty();

        private final Matrix3x2f pose;
        private final float x;
        private final float y;
        private final float width;
        private final float height;
        private final float radius;
        private final float thickness;
        private final int leftColor;
        private final int rightColor;
        private final ScreenRect scissorArea;
        private final ScreenRect bounds;

        private Element(Matrix3x2f pose, float x, float y, float width, float height,
                        float radius, float thickness, int leftColor, int rightColor,
                        ScreenRect scissorArea) {
            this.pose = pose;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.radius = radius;
            this.thickness = thickness;
            this.leftColor = leftColor;
            this.rightColor = rightColor;
            this.scissorArea = scissorArea;
            this.bounds = boundsOf(pose, x - PAD, y - PAD,
                    width + PAD * 2.0F, height + PAD * 2.0F);
        }

        @Override
        public void setupVertices(VertexConsumer consumer) {
            int packedWidth = pack(width * SIZE_SCALE);
            int packedHeight = pack(height * SIZE_SCALE);
            int packedRadius = pack(radius * PARAM_SCALE);
            int packedThickness = pack(thickness * PARAM_SCALE);

            // UV0 stays relative to the shape (not the padded quad), so the SDF and the
            // requested size/radius line up exactly while fragments outside the silhouette
            // still receive their fractional coverage.
            vertex(consumer, -PAD, -PAD, this.leftColor, packedWidth, packedHeight,
                    packedRadius, packedThickness);
            vertex(consumer, -PAD, this.height + PAD, this.leftColor, packedWidth, packedHeight,
                    packedRadius, packedThickness);
            vertex(consumer, this.width + PAD, this.height + PAD, this.rightColor, packedWidth,
                    packedHeight, packedRadius, packedThickness);
            vertex(consumer, this.width + PAD, -PAD, this.rightColor, packedWidth, packedHeight,
                    packedRadius, packedThickness);
        }

        private void vertex(VertexConsumer consumer, float localX, float localY, int color,
                            int packedWidth, int packedHeight, int packedRadius, int packedThickness) {
            consumer.vertex(this.pose, this.x + localX, this.y + localY)
                    .texture(localX, localY)
                    .color(color)
                    .overlay(packedWidth, packedHeight)
                    .light(packedRadius, packedThickness)
                    .normal(0.0F, 0.0F, 1.0F);
        }

        private static int pack(float value) {
            return Math.max(0, Math.min(Short.MAX_VALUE, Math.round(value)));
        }

        private static ScreenRect boundsOf(Matrix3x2f pose, float x, float y,
                                           float width, float height) {
            Vector2f a = pose.transformPosition(new Vector2f(x, y));
            Vector2f b = pose.transformPosition(new Vector2f(x + width, y));
            Vector2f c = pose.transformPosition(new Vector2f(x + width, y + height));
            Vector2f d = pose.transformPosition(new Vector2f(x, y + height));
            float minX = Math.min(Math.min(a.x, b.x), Math.min(c.x, d.x));
            float minY = Math.min(Math.min(a.y, b.y), Math.min(c.y, d.y));
            float maxX = Math.max(Math.max(a.x, b.x), Math.max(c.x, d.x));
            float maxY = Math.max(Math.max(a.y, b.y), Math.max(c.y, d.y));
            int left = (int) Math.floor(minX);
            int top = (int) Math.floor(minY);
            int right = (int) Math.ceil(maxX);
            int bottom = (int) Math.ceil(maxY);
            return new ScreenRect(left, top, Math.max(0, right - left), Math.max(0, bottom - top));
        }

        @Override
        public RenderPipeline pipeline() {
            return PIPELINE;
        }

        @Override
        public TextureSetup textureSetup() {
            return NO_TEXTURE;
        }

        @Override
        public ScreenRect scissorArea() {
            return this.scissorArea;
        }

        @Override
        public ScreenRect bounds() {
            return this.bounds;
        }
    }
}

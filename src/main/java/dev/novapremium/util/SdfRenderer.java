package dev.novapremium.util;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import dev.novapremium.NovaPremiumClient;
import dev.novapremium.mixin.DrawContextAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.DynamicUniformStorage;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.ShaderLoader;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

import java.nio.ByteBuffer;

/**
 * True signed-distance-field rounded rectangles with four flagship surface materials.
 * <p>
 * Every shape is one sub-pixel quad through a dedicated pipeline whose fragment shader
 * evaluates an exact rounded-box SDF with independent per-corner radii and shades it as
 * Liquid Glass, Liquid Gold, Liquid Silver or Diamond. The material defaults to the active
 * {@link Theme#material()}, so all existing UI calls pick up the theme material without any
 * call-site breakage; overloads accept an explicit {@link SurfaceMaterial} for material
 * previews and mixed panels.
 * <p>
 * Frame-global uniforms (continuous time, screen size, global sheen, softness, glass blur,
 * backdrop availability and the active material) are uploaded once per frame through a
 * std140 {@code SdfGlobals} UBO bound by the render-pass hook. The per-element shape,
 * per-corner radii, border width, material id, sheen gain and flags travel through vertex
 * attributes because Minecraft 1.21.11 batches GUI quads that share a pipeline into a single
 * draw call, so per-element uniforms cannot be changed between quads. The frame-level
 * backdrop sampler ({@code uBackdrop}) is bound to a downsampled, blurred copy of the active
 * wallpaper so glass and diamond refract real background pixels.
 * <p>
 * 1.21.11 applies shader sources near the end of a resource reload, after the splash overlay
 * and title screen have already rendered their first frames. {@link #isReady()} gates every
 * SDF call on the shader loader having Nova's sources, so those early frames use the vanilla
 * quad path instead of requesting an uncompiled pipeline. Backdrop textures are resolved in
 * {@link #prepareFrame()} before any render pass opens, because creating a texture inside
 * the draw hook would upload while a render pass is recording and abort the frame.
 */
public final class SdfRenderer {
    /** Size is encoded in quarter-pixels; 15 bits cover screens up to 8191 GUI pixels. */
    private static final float SIZE_SCALE = 4.0F;
    /** Border thickness is encoded in sixteenths of a pixel. */
    private static final float THICKNESS_SCALE = 16.0F;
    /** The padded quad extends past the shape so outer anti-aliasing fragments are shaded. */
    private static final float PAD = 1.5F;
    private static final float GLOBAL_SOFTNESS = 0.55F;
    /** Shader resource id shared by the vertex and fragment stages. */
    private static final Identifier SHADER_ID = Identifier.of(NovaPremiumClient.MOD_ID,
            "core/sdf_rounded_rect");

    /** Flags packed into the Normal.z meta channel. */
    private static final int FLAG_BORDER_ONLY = 1;
    private static final int FLAG_BACKDROP = 2;
    /** Text-bearing container: smoked-obsidian interior at 0.82..0.88 alpha, luxury on bevel. */
    private static final int FLAG_CONTAINER = 4;
    /** Soft halo quad: smooth SDF falloff from full strength at the shape to zero at spread. */
    private static final int FLAG_GLOW = 8;

    /** Custom vertex format adds a float LineWidth attribute carrying four corner radii. */
    private static final VertexFormat SDF_FORMAT = VertexFormat.builder()
            .add("Position", VertexFormatElement.POSITION)
            .add("Color", VertexFormatElement.COLOR)
            .add("UV0", VertexFormatElement.UV0)
            .add("UV1", VertexFormatElement.UV1)
            .add("UV2", VertexFormatElement.UV2)
            .add("Normal", VertexFormatElement.NORMAL)
            .add("LineWidth", VertexFormatElement.LINE_WIDTH)
            .build();

    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.of(NovaPremiumClient.MOD_ID, "pipeline/sdf_rounded_rect"))
            .withVertexShader(SHADER_ID)
            .withFragmentShader(SHADER_ID)
            .withVertexFormat(SDF_FORMAT, VertexFormat.DrawMode.QUADS)
            .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
            .withUniform("Projection", UniformType.UNIFORM_BUFFER)
            .withUniform("SdfGlobals", UniformType.UNIFORM_BUFFER)
            .withSampler("uBackdrop")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build();

    private static DynamicUniformStorage<FrameUniforms> uniformStorage;
    private static GpuBufferSlice frameSlice;
    /** Backdrop resolved before the GUI render pass opens; never created inside bindPass. */
    private static AbstractTexture frameBackdrop;
    /** Real half-res Dual-Kawase blur captured from the main colour buffer this frame. */
    private static GpuTextureView frameBlurView;
    private static GpuSampler frameBlurSampler;
    /** Always-bound 1x1 sampler so the dev renderer never rejects an unbound uBackdrop. */
    private static GpuTexture placeholderTexture;
    private static GpuTextureView placeholderView;
    private static GpuTextureView framePlaceholderView;
    private static GpuSampler framePlaceholderSampler;
    private static boolean backdropAvailable;

    private SdfRenderer() {
    }

    public static RenderPipeline pipeline() {
        return PIPELINE;
    }

    /**
     * Whether the 1.21.11 shader loader has already applied Nova's SDF shader sources.
     * The splash overlay and title screen can render before the initial resource reload
     * finishes, when the shader definitions map is still empty; requesting the custom
     * pipeline then fails with "Couldn't find source". Callers keep the vanilla quad path
     * until both stages are registered so the first SDF draw always compiles cleanly.
     */
    public static boolean isReady() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || !RenderSystem.isOnRenderThread()) {
            return false;
        }
        try {
            ShaderLoader shaderLoader = client.getShaderLoader();
            if (shaderLoader == null
                    || shaderLoader.getSource(SHADER_ID, ShaderType.VERTEX) == null
                    || shaderLoader.getSource(SHADER_ID, ShaderType.FRAGMENT) == null) {
                return false;
            }
            // Compile (and cache) the pipeline once the shader sources exist, and only use
            // the SDF path when the driver accepted the GLSL. On a driver that rejects the
            // shaders, callers keep the CPU path instead of submitting an invalid pipeline.
            // The backend clears this cache on every resource reload, so edited shaders are
            // picked up after F3+T automatically.
            return RenderSystem.getDevice()
                    .precompilePipeline(PIPELINE, shaderLoader::getSource)
                    .isValid();
        } catch (RuntimeException exception) {
            return false;
        }
    }

    /* ------------------------------------------------------------- frame UBO */

    /** Uploads the frame-global SDF uniform block; called at the start of each GUI frame. */
    public static void prepareFrame() {
        try {
            if (uniformStorage == null) {
                uniformStorage = new DynamicUniformStorage<>("Nova SDF UBO", 32, 2);
            }
            MinecraftClient client = MinecraftClient.getInstance();
            int screenWidth = 854;
            int screenHeight = 480;
            if (client != null && client.getWindow() != null) {
                screenWidth = client.getWindow().getScaledWidth();
                screenHeight = client.getWindow().getScaledHeight();
            }
            float time = (Util.getMeasuringTimeMs() % 3_600_000L) / 1000.0F;

            // Resolve the refractive backdrop here, before GuiRenderer opens any render pass.
            // Creating or registering a NativeImageBackedTexture uploads pixels through the
            // command encoder, which is illegal while a render pass is open; the draw hook
            // (bindPass) must only reuse the textures resolved in this method.
            // Prefer the real half-resolution Dual-Kawase blur captured from Minecraft's main
            // colour buffer earlier this frame; fall back to the theme wallpaper only when no
            // fresh capture exists (screens that do not capture a backdrop).
            AbstractTexture backdrop = null;
            GpuTextureView blurView = null;
            GpuSampler blurSampler = null;
            boolean hasBlurBackdrop = false;
            BackdropBlurRenderer.FrameBackdrop blur = BackdropBlurRenderer.resolve();
            if (blur != null) {
                blurView = blur.view();
                blurSampler = blur.sampler();
                hasBlurBackdrop = true;
            }
            boolean hasWallpaperBackdrop = false;
            if (!hasBlurBackdrop) {
                try {
                    backdrop = ThemeTextureManager.backdropTexture(Theme.wallpaperKey());
                    hasWallpaperBackdrop = backdrop != null;
                } catch (RuntimeException exception) {
                    NovaPremiumClient.LOGGER.debug("SDF wallpaper backdrop unavailable: {}",
                            exception.getMessage());
                }
                if (backdrop == null) {
                    try {
                        backdrop = ThemeTextureManager.fallbackBackdrop();
                    } catch (RuntimeException exception) {
                        NovaPremiumClient.LOGGER.debug("SDF fallback backdrop unavailable: {}",
                                exception.getMessage());
                    }
                }
            }
            frameBackdrop = backdrop;
            frameBlurView = blurView;
            frameBlurSampler = blurSampler;
            backdropAvailable = hasBlurBackdrop || hasWallpaperBackdrop;
            // Even when no real backdrop exists (early startup, missing wallpaper), bind a
            // tiny dark placeholder to uBackdrop. The shader skips sampling while
            // uHasBackdrop is 0, and the development renderer requires every declared
            // sampler to be bound, so this keeps the pipeline valid in all cases.
            framePlaceholderView = placeholderView();
            framePlaceholderSampler = framePlaceholderView != null ? linearSampler() : null;

            FrameUniforms uniforms = new FrameUniforms(
                    screenWidth, screenHeight, time, Math.max(0.0F, Theme.sheenIntensity()),
                    GLOBAL_SOFTNESS, Math.max(0.0F, Theme.glassBlur()),
                    backdropAvailable ? 1 : 0, Theme.material().shaderId());
            uniformStorage.clear();
            frameSlice = uniformStorage.write(uniforms);
        } catch (RuntimeException exception) {
            NovaPremiumClient.LOGGER.debug("SDF frame uniform upload skipped: {}",
                    exception.getMessage());
            frameSlice = null;
            frameBackdrop = null;
            frameBlurView = null;
            frameBlurSampler = null;
            framePlaceholderView = null;
            framePlaceholderSampler = null;
        }
    }

    /** Lazily creates the 1x1 dark placeholder texture used when no backdrop is available. */
    private static GpuTextureView placeholderView() {
        try {
            GpuDevice device = RenderSystem.getDevice();
            if (device == null) {
                return null;
            }
            if (placeholderView == null || placeholderTexture == null
                    || placeholderTexture.isClosed()) {
                placeholderTexture = device.createTexture(() -> "Nova SDF placeholder backdrop",
                        GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST,
                        TextureFormat.RGBA8, 1, 1, 1, 1);
                CommandEncoder encoder = device.createCommandEncoder();
                encoder.clearColorTexture(placeholderTexture, 0xFF10141C);
                placeholderView = device.createTextureView(placeholderTexture);
            }
            return placeholderView;
        } catch (RuntimeException exception) {
            NovaPremiumClient.LOGGER.debug("SDF placeholder backdrop unavailable: {}",
                    exception.getMessage());
            return null;
        }
    }

    private static GpuSampler linearSampler() {
        return RenderSystem.getSamplerCache() == null ? null
                : RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
    }

    /** Binds the frame UBO and refractive backdrop sampler for one SDF draw call. */
    public static void bindPass(RenderPass pass) {
        try {
            if (pass == null) {
                return;
            }
            GpuBufferSlice slice = frameSlice;
            if (slice == null) {
                return;
            }
            pass.setUniform("SdfGlobals", slice);
            // Only bind the texture prepared before the render pass opened. Creating textures
            // here would throw "Close the existing render pass before performing additional
            // commands" and crash the client. The shader skips sampling when uHasBackdrop is 0,
            // so simply omitting the bind is safe if no texture could be prepared.
            GpuTextureView blurView = frameBlurView;
            GpuSampler blurSampler = frameBlurSampler;
            if (blurView != null && blurSampler != null) {
                pass.bindTexture("uBackdrop", blurView, blurSampler);
            } else {
                AbstractTexture backdrop = frameBackdrop;
                if (backdrop != null && backdrop.getGlTextureView() != null
                        && backdrop.getSampler() != null) {
                    pass.bindTexture("uBackdrop", backdrop.getGlTextureView(),
                            backdrop.getSampler());
                } else if (framePlaceholderView != null && framePlaceholderSampler != null) {
                    pass.bindTexture("uBackdrop", framePlaceholderView, framePlaceholderSampler);
                }
            }
        } catch (RuntimeException exception) {
            // Never let a uniform or sampler bind abort an open render pass.
            NovaPremiumClient.LOGGER.debug("SDF material bind skipped: {}",
                    exception.getMessage());
        }
    }

    /* ---------------------------------------------------------- public shapes */

    /** Fills an anti-aliased rounded rectangle with the active theme material. */
    public static void rect(DrawContext context, float x, float y, float width, float height,
                            float radius, int color) {
        rect(context, x, y, width, height, radius, color, null);
    }

    /** Fills a rounded rectangle with an explicit material (null = active theme material). */
    public static void rect(DrawContext context, float x, float y, float width, float height,
                            float radius, int color, SurfaceMaterial material) {
        submit(context, x, y, width, height, radius, radius, radius, radius, 0.0F,
                color, color, resolve(material), 1.0F, false, false, false);
    }

    /** Fills a rounded rectangle whose left and right edges carry different colors. */
    public static void gradient(DrawContext context, float x, float y, float width, float height,
                                float radius, int leftColor, int rightColor) {
        gradient(context, x, y, width, height, radius, leftColor, rightColor, null);
    }

    /** Gradient fill with an explicit material. */
    public static void gradient(DrawContext context, float x, float y, float width, float height,
                                float radius, int leftColor, int rightColor,
                                SurfaceMaterial material) {
        submit(context, x, y, width, height, radius, radius, radius, radius, 0.0F,
                leftColor, rightColor, resolve(material), 1.0F, false, false, false);
    }

    /** Draws an anti-aliased rounded outline of {@code thickness} inside the rectangle edge. */
    public static void border(DrawContext context, float x, float y, float width, float height,
                              float radius, float thickness, int color) {
        border(context, x, y, width, height, radius, thickness, color, null);
    }

    /** Outline stroke with an explicit material. */
    public static void border(DrawContext context, float x, float y, float width, float height,
                              float radius, float thickness, int color, SurfaceMaterial material) {
        submit(context, x, y, width, height, radius, radius, radius, radius,
                Math.max(1.0F, thickness), color, color, resolve(material), 1.0F, true, false,
                false);
    }

    /** Draws a rounded outline whose ring fades from {@code leftColor} to {@code rightColor}. */
    public static void borderGradient(DrawContext context, float x, float y, float width,
                                      float height, float radius, float thickness,
                                      int leftColor, int rightColor) {
        borderGradient(context, x, y, width, height, radius, thickness, leftColor, rightColor, null);
    }

    /** Gradient outline stroke with an explicit material. */
    public static void borderGradient(DrawContext context, float x, float y, float width,
                                      float height, float radius, float thickness,
                                      int leftColor, int rightColor, SurfaceMaterial material) {
        submit(context, x, y, width, height, radius, radius, radius, radius,
                Math.max(1.0F, thickness), leftColor, rightColor, resolve(material), 1.0F, true,
                false, false);
    }

    /**
     * Material panel: a filled material surface with a blended material border stroke and
     * backdrop refraction enabled. Used for major containers, cards and the title chrome.
     */
    public static void panel(DrawContext context, float x, float y, float width, float height,
                             float radius, SurfaceMaterial material, int fillLeft, int fillRight,
                             float borderWidth, boolean backdrop) {
        submit(context, x, y, width, height, radius, radius, radius, radius,
                Math.max(0.0F, borderWidth), fillLeft, fillRight, resolve(material), 1.0F, false,
                backdrop, false);
    }

    /** Material panel with one fill color. */
    public static void panel(DrawContext context, float x, float y, float width, float height,
                             float radius, SurfaceMaterial material, int fillColor,
                             float borderWidth, boolean backdrop) {
        panel(context, x, y, width, height, radius, material, fillColor, fillColor, borderWidth,
                backdrop);
    }

    /** Material panel with a per-element sheen gain (0..1) for material previews. */
    public static void panelSheen(DrawContext context, float x, float y, float width, float height,
                                  float radius, SurfaceMaterial material, int fillLeft,
                                  int fillRight, float borderWidth, boolean backdrop,
                                  float sheen) {
        submit(context, x, y, width, height, radius, radius, radius, radius,
                Math.max(0.0F, borderWidth), fillLeft, fillRight, resolve(material),
                Math.max(0.0F, Math.min(1.0F, sheen)), false, backdrop, false);
    }

    /**
     * Text-bearing container panel: deep smoked-obsidian glass at 0.82..0.88 alpha over the
     * refracted backdrop, with the material's luxury confined to the 8px 3D bevel rim. Used
     * for the ClickGUI shell, sidebar, module cards, search bar, HUD plate and swatch cards.
     */
    public static void container(DrawContext context, float x, float y, float width,
                                 float height, float radius, SurfaceMaterial material,
                                 int fillLeft, int fillRight, float borderWidth) {
        submit(context, x, y, width, height, radius, radius, radius, radius,
                Math.max(0.0F, borderWidth), fillLeft, fillRight, resolve(material), 1.0F, false,
                true, true);
    }

    /** Container panel with one fill color. */
    public static void container(DrawContext context, float x, float y, float width,
                                 float height, float radius, SurfaceMaterial material,
                                 int fillColor, float borderWidth) {
        container(context, x, y, width, height, radius, material, fillColor, fillColor,
                borderWidth);
    }

    /** Container panel with a per-element sheen gain (0..1) for material previews. */
    public static void containerSheen(DrawContext context, float x, float y, float width,
                                      float height, float radius, SurfaceMaterial material,
                                      int fillLeft, int fillRight, float borderWidth,
                                      float sheen) {
        submit(context, x, y, width, height, radius, radius, radius, radius,
                Math.max(0.0F, borderWidth), fillLeft, fillRight, resolve(material),
                Math.max(0.0F, Math.min(1.0F, sheen)), false, true, true);
    }

    /**
     * Soft bloom around a rounded rectangle, shaded as a single quad. The quad is expanded by
     * {@code spread} pixels and the fragment shader fades the glow smoothly from full strength
     * at the shape boundary to zero at the outer edge, so the halo is band-free.
     *
     * @return true when the SDF glow was queued; false when the caller should draw its own
     *         fallback (pipeline not compiled yet, or the context cannot carry SDF elements)
     */
    public static boolean glow(DrawContext context, float x, float y, float width, float height,
                               float radius, int color, float spread) {
        if (width <= 0.0F || height <= 0.0F || spread <= 0.0F) {
            return true;
        }
        if (!isReady() || !(context instanceof DrawContextAccessor accessor)) {
            return false;
        }
        ScreenRect scissor = context instanceof ScissorProvider provider
                ? provider.nova$currentScissor() : null;
        if (scissor != null && (scissor.width() <= 0 || scissor.height() <= 0)) {
            return true;
        }
        float outerRadius = radius + spread;
        GuiRenderState state = accessor.nova$state();
        Matrix3x2f pose = new Matrix3x2f(context.getMatrices());
        state.addSimpleElement(new Element(pose, x - spread, y - spread,
                width + spread * 2.0F, height + spread * 2.0F, outerRadius, outerRadius,
                outerRadius, outerRadius, 0.0F, color, color, 0, 1.0F, FLAG_GLOW, scissor,
                spread));
        return true;
    }

    /** Material panel with per-corner radii (top-left, top-right, bottom-right, bottom-left). */
    public static void panelRounded(DrawContext context, float x, float y, float width, float height,
                                    float topLeft, float topRight, float bottomRight, float bottomLeft,
                                    SurfaceMaterial material, int fillLeft, int fillRight,
                                    float borderWidth, boolean backdrop) {
        submit(context, x, y, width, height, topLeft, topRight, bottomRight, bottomLeft,
                Math.max(0.0F, borderWidth), fillLeft, fillRight, resolve(material), 1.0F, false,
                backdrop, false);
    }

    /** Rounded rectangle with independent corner radii, using the active material. */
    public static void roundedRect(DrawContext context, float x, float y, float width, float height,
                                   float topLeft, float topRight, float bottomRight, float bottomLeft,
                                   int color, SurfaceMaterial material) {
        submit(context, x, y, width, height, topLeft, topRight, bottomRight, bottomLeft, 0.0F,
                color, color, resolve(material), 1.0F, false, false, false);
    }

    private static SurfaceMaterial resolve(SurfaceMaterial material) {
        return material != null ? material : Theme.material();
    }

    private static void submit(DrawContext context, float x, float y, float width, float height,
                               float rTL, float rTR, float rBR, float rBL, float thickness,
                               int leftColor, int rightColor, SurfaceMaterial material,
                               float sheen, boolean borderOnly, boolean backdrop,
                               boolean container) {
        if (width <= 0.0F || height <= 0.0F) {
            return;
        }
        // If the SDF pipeline is unavailable (early startup frames, a driver that rejects
        // the shader, or a failed resource reload), fall back to the CPU rounded-rect
        // rasteriser so a plate can never vanish and leave icons or labels floating.
        if (!isReady() || !(context instanceof DrawContextAccessor accessor)) {
            paintFallback(context, x, y, width, height, rTL, thickness, leftColor, rightColor,
                    borderOnly, container);
            return;
        }
        ScreenRect scissor = context instanceof ScissorProvider provider
                ? provider.nova$currentScissor() : null;
        if (scissor != null && (scissor.width() <= 0 || scissor.height() <= 0)) {
            return;
        }
        int flags = (borderOnly ? FLAG_BORDER_ONLY : 0) | (backdrop ? FLAG_BACKDROP : 0)
                | (container ? FLAG_CONTAINER : 0);
        GuiRenderState state = accessor.nova$state();
        Matrix3x2f pose = new Matrix3x2f(context.getMatrices());
        state.addSimpleElement(new Element(pose, x, y, width, height, rTL, rTR, rBR, rBL,
                thickness, leftColor, rightColor, material.shaderId(), sheen, flags, scissor,
                0.0F));
    }

    /**
     * Emergency CPU plate used only when the SDF pipeline cannot render. Containers keep a
     * dark smoked fill at 0.86 alpha with a subtle light rim so labels stay readable.
     */
    private static void paintFallback(DrawContext context, float x, float y, float width,
                                      float height, float radius, float thickness,
                                      int leftColor, int rightColor, boolean borderOnly,
                                      boolean container) {
        int mid = ColorUtils.lerp(leftColor, rightColor, 0.5F);
        if (borderOnly) {
            int stroke = ColorUtils.alpha(mid) < 60 ? ColorUtils.rgba(0xE6ECF5, 70) : mid;
            RenderUtils.fallbackRoundedBorder(context, x, y, width, height, radius,
                    Math.max(1.0F, thickness), stroke);
            return;
        }
        int fill = container ? 0xDC000000 | (0x0F1218) : mid;
        RenderUtils.fallbackRoundedRect(context, x, y, width, height, radius, fill);
        if (thickness > 0.05F) {
            RenderUtils.fallbackRoundedBorder(context, x, y, width, height, radius,
                    Math.max(1.0F, thickness), ColorUtils.rgba(0xE6ECF5, 70));
        }
    }

    /* ---------------------------------------------------------------- element */

    private static final class Element implements SimpleGuiElementRenderState {
        private static final TextureSetup NO_TEXTURE = TextureSetup.empty();

        private final Matrix3x2f pose;
        private final float x;
        private final float y;
        private final float width;
        private final float height;
        private final float rTL;
        private final float rTR;
        private final float rBR;
        private final float rBL;
        private final float thickness;
        private final int leftColor;
        private final int rightColor;
        private final int materialId;
        private final float sheen;
        private final int flags;
        /** Halo falloff width in GUI pixels; only read when {@code flags} has FLAG_GLOW. */
        private final float spread;
        private final ScreenRect scissorArea;
        private final ScreenRect bounds;

        private Element(Matrix3x2f pose, float x, float y, float width, float height,
                        float rTL, float rTR, float rBR, float rBL, float thickness,
                        int leftColor, int rightColor, int materialId, float sheen, int flags,
                        ScreenRect scissorArea, float spread) {
            this.pose = pose;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.rTL = rTL;
            this.rTR = rTR;
            this.rBR = rBR;
            this.rBL = rBL;
            this.thickness = thickness;
            this.leftColor = leftColor;
            this.rightColor = rightColor;
            this.materialId = materialId;
            this.sheen = sheen;
            this.flags = flags;
            this.spread = spread;
            this.scissorArea = scissorArea;
            this.bounds = boundsOf(pose, x - PAD, y - PAD,
                    width + PAD * 2.0F, height + PAD * 2.0F);
        }

        @Override
        public void setupVertices(VertexConsumer consumer) {
            int packedWidth = packInt(this.width * SIZE_SCALE);
            int packedHeight = packInt(this.height * SIZE_SCALE);
            int packedThickness = packInt(this.thickness * THICKNESS_SCALE);
            // UV2 carries border thickness in x and the halo falloff width in y (quarter-pixels).
            int packedSpread = packInt(this.spread * SIZE_SCALE);
            int packedRadii = packRadii(this.rTL, this.rTR, this.rBR, this.rBL);

            // Meta channels: x = material id, y = sheen gain, z = flags. All values are stored
            // in the normalized -1..1 range the byte Normal attribute can carry; flags use
            // 0.125 steps so 4 bits (0..15) survive the byte quantization.
            float nx = -1.0F + this.materialId * (2.0F / 3.0F);
            float ny = -1.0F + 2.0F * Math.max(0.0F, Math.min(1.0F, this.sheen));
            float nz = -1.0F + this.flags * 0.125F;

            vertex(consumer, -PAD, -PAD, this.leftColor, packedWidth, packedHeight,
                    packedThickness, packedSpread, packedRadii, nx, ny, nz);
            vertex(consumer, -PAD, this.height + PAD, this.leftColor, packedWidth, packedHeight,
                    packedThickness, packedSpread, packedRadii, nx, ny, nz);
            vertex(consumer, this.width + PAD, this.height + PAD, this.rightColor, packedWidth,
                    packedHeight, packedThickness, packedSpread, packedRadii, nx, ny, nz);
            vertex(consumer, this.width + PAD, -PAD, this.rightColor, packedWidth,
                    packedHeight, packedThickness, packedSpread, packedRadii, nx, ny, nz);
        }

        private void vertex(VertexConsumer consumer, float localX, float localY, int color,
                            int packedWidth, int packedHeight, int packedThickness,
                            int packedSpread, int packedRadii, float nx, float ny, float nz) {
            consumer.vertex(this.pose, this.x + localX, this.y + localY)
                    .texture(localX, localY)
                    .color(color)
                    .overlay(packedWidth, packedHeight)
                    .light(packedThickness, packedSpread)
                    .normal(nx, ny, nz)
                    .lineWidth((float) packedRadii);
        }

        private static int packInt(float value) {
            return Math.max(0, Math.min(32767, Math.round(value)));
        }

        private static int packRadii(float rTL, float rTR, float rBR, float rBL) {
            return packRadius(rTL) | packRadius(rTR) << 6 | packRadius(rBR) << 12
                    | packRadius(rBL) << 18;
        }

        private static int packRadius(float radius) {
            return Math.max(0, Math.min(63, Math.round(Math.max(0.0F, radius) * 2.0F)));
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

    /** std140 SdfGlobals block: screen size, time, sheen, softness, blur, backdrop, material. */
    private record FrameUniforms(int screenWidth, int screenHeight, float time, float intensity,
                                 float softness, float blur, int hasBackdrop, int materialId)
            implements DynamicUniformStorage.Uploadable {
        @Override
        public void write(ByteBuffer buffer) {
            Std140Builder builder = Std140Builder.intoBuffer(buffer);
            builder.putVec2(this.screenWidth, this.screenHeight)
                    .putFloat(this.time)
                    .putFloat(this.intensity)
                    .putFloat(this.softness)
                    .putFloat(this.blur)
                    .putInt(this.hasBackdrop)
                    .putInt(this.materialId);
        }
    }
}

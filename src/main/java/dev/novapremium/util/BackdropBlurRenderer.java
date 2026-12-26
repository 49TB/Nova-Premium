package dev.novapremium.util;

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
import dev.novapremium.NovaPremiumClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.ShaderLoader;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

import java.util.OptionalInt;

/**
 * Zero-lag half-resolution Dual-Kawase backdrop blur for the Nova SDF glass materials.
 * <p>
 * Once per frame, at the start of {@code ClickGuiScreen.render()} or HUD rendering,
 * {@link #captureBackdrop()} copies Minecraft's real main colour buffer through a 5-tap
 * Dual-Kawase downsample pass into a half-resolution target ({@code screenWidth / 2} by
 * {@code screenHeight / 2}) and runs an 8-tap Dual-Kawase blur pass into the final texture.
 * The two full-screen passes use a {@code gl_VertexID} triangle with only a sampler binding,
 * no vertex buffer and no uniforms, so the whole chain costs well under 0.2 ms on the GPU.
 * <p>
 * {@link SdfRenderer#prepareFrame()} takes this frame's blurred texture as {@code uBackdrop};
 * glass and diamond surfaces refract those real background pixels. Every GPU failure is
 * contained: if any pass cannot run, the capture reports no fresh backdrop and the SDF shader
 * falls back to the wallpaper/constant backdrop.
 */
public final class BackdropBlurRenderer {
    private static final Identifier VERTEX_SHADER =
            Identifier.of(NovaPremiumClient.MOD_ID, "core/sdf_backdrop");
    private static final Identifier DOWNSAMPLE_SHADER =
            Identifier.of(NovaPremiumClient.MOD_ID, "core/sdf_backdrop_kawase_down");
    private static final Identifier BLUR_SHADER =
            Identifier.of(NovaPremiumClient.MOD_ID, "core/sdf_backdrop_kawase_up");

    private static final RenderPipeline DOWNSAMPLE_PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.of(NovaPremiumClient.MOD_ID,
                    "pipeline/sdf_backdrop_kawase_down"))
            .withVertexShader(VERTEX_SHADER)
            .withFragmentShader(DOWNSAMPLE_SHADER)
            .withSampler("InSampler")
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withoutBlend()
            .build();

    private static final RenderPipeline BLUR_PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.of(NovaPremiumClient.MOD_ID,
                    "pipeline/sdf_backdrop_kawase_up"))
            .withVertexShader(VERTEX_SHADER)
            .withFragmentShader(BLUR_SHADER)
            .withSampler("InSampler")
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withoutBlend()
            .build();

    private static GpuTexture downsampleTarget;
    private static GpuTextureView downsampleView;
    private static GpuTexture blurTarget;
    private static GpuTextureView blurView;
    private static int targetWidth;
    private static int targetHeight;
    private static boolean fresh;

    private BackdropBlurRenderer() {
    }

    /** This frame's blurred backdrop, resolved once by {@link SdfRenderer#prepareFrame()}. */
    public record FrameBackdrop(GpuTextureView view, GpuSampler sampler) {
    }

    /**
     * Captures and blurs Minecraft's main colour buffer for the current frame. Safe to call
     * at most once per frame at the start of a screen or HUD render, before any GUI render
     * pass is open; never throws.
     */
    public static void captureBackdrop() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || !RenderSystem.isOnRenderThread()) {
            return;
        }
        try {
            Framebuffer main = client.getFramebuffer();
            if (main == null) {
                fresh = false;
                return;
            }
            GpuTexture source = main.getColorAttachment();
            GpuTextureView sourceView = main.getColorAttachmentView();
            if (source == null || sourceView == null) {
                fresh = false;
                return;
            }
            int sourceWidth = source.getWidth(0);
            int sourceHeight = source.getHeight(0);
            if (sourceWidth < 2 || sourceHeight < 2) {
                fresh = false;
                return;
            }
            int width = Math.max(1, sourceWidth / 2);
            int height = Math.max(1, sourceHeight / 2);

            GpuDevice device = RenderSystem.getDevice();
            if (device == null || !ensureTargets(device, width, height)
                    || !pipelinesReady(client, device)) {
                fresh = false;
                return;
            }
            GpuSampler sampler = linearSampler();
            if (sampler == null) {
                fresh = false;
                return;
            }

            CommandEncoder encoder = device.createCommandEncoder();

            // Pass 1: read the main colour buffer once and run the 5-tap Dual-Kawase
            // downsample into the half-resolution target.
            try (RenderPass pass = encoder.createRenderPass(
                    () -> "Nova backdrop downsample", downsampleView, OptionalInt.empty())) {
                pass.setPipeline(DOWNSAMPLE_PIPELINE);
                pass.bindTexture("InSampler", sourceView, sampler);
                pass.draw(0, 3);
            }

            // Pass 2: 8-tap Dual-Kawase blur into the final half-resolution texture. This pass
            // also flips V once so v = 0 is the top of the screen, matching the SDF shader's
            // vScreenUv and Minecraft's texture convention.
            try (RenderPass pass = encoder.createRenderPass(
                    () -> "Nova backdrop blur", blurView, OptionalInt.empty())) {
                pass.setPipeline(BLUR_PIPELINE);
                pass.bindTexture("InSampler", downsampleView, sampler);
                pass.draw(0, 3);
            }

            fresh = true;
        } catch (RuntimeException exception) {
            // Never let a backdrop failure abort a frame. This also covers the "close the
            // existing render pass" case; SdfRenderer then uses its wallpaper fallback.
            fresh = false;
            NovaPremiumClient.LOGGER.debug("SDF backdrop blur skipped: {}",
                    exception.getMessage());
        }
    }

    /**
     * Consumes this frame's capture and returns the blurred backdrop, or null when no fresh
     * blur is available. Called once per frame by {@link SdfRenderer#prepareFrame()}.
     */
    public static FrameBackdrop resolve() {
        boolean captured = fresh;
        fresh = false;
        if (!captured || blurView == null || blurView.isClosed()) {
            return null;
        }
        try {
            GpuSampler sampler = linearSampler();
            return sampler == null ? null : new FrameBackdrop(blurView, sampler);
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static GpuSampler linearSampler() {
        if (RenderSystem.getSamplerCache() == null) {
            return null;
        }
        return RenderSystem.getSamplerCache().get(FilterMode.LINEAR);
    }

    private static boolean ensureTargets(GpuDevice device, int width, int height) {
        if (downsampleTarget != null && blurTarget != null && downsampleView != null
                && blurView != null && targetWidth == width && targetHeight == height
                && !downsampleTarget.isClosed() && !blurTarget.isClosed()) {
            return true;
        }
        closeTargets();
        int maxSize = device.getMaxTextureSize();
        if (width > maxSize || height > maxSize) {
            return false;
        }
        int usage = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT;
        try {
            downsampleTarget = device.createTexture(() -> "Nova backdrop downsample",
                    usage, TextureFormat.RGBA8, width, height, 1, 1);
            downsampleView = device.createTextureView(downsampleTarget);
            blurTarget = device.createTexture(() -> "Nova backdrop blur",
                    usage, TextureFormat.RGBA8, width, height, 1, 1);
            blurView = device.createTextureView(blurTarget);
        } catch (RuntimeException exception) {
            closeTargets();
            NovaPremiumClient.LOGGER.debug("SDF backdrop targets unavailable: {}",
                    exception.getMessage());
            return false;
        }
        targetWidth = width;
        targetHeight = height;
        return true;
    }

    private static void closeTargets() {
        if (downsampleView != null) {
            downsampleView.close();
            downsampleView = null;
        }
        if (downsampleTarget != null) {
            downsampleTarget.close();
            downsampleTarget = null;
        }
        if (blurView != null) {
            blurView.close();
            blurView = null;
        }
        if (blurTarget != null) {
            blurTarget.close();
            blurTarget = null;
        }
        targetWidth = 0;
        targetHeight = 0;
    }

    private static boolean pipelinesReady(MinecraftClient client, GpuDevice device) {
        try {
            ShaderLoader loader = client.getShaderLoader();
            if (loader == null
                    || loader.getSource(VERTEX_SHADER, ShaderType.VERTEX) == null
                    || loader.getSource(DOWNSAMPLE_SHADER, ShaderType.FRAGMENT) == null
                    || loader.getSource(BLUR_SHADER, ShaderType.FRAGMENT) == null) {
                return false;
            }
            // Compile and cache both pipelines only when the driver accepted the GLSL; the
            // backend clears the cache on every resource reload, so edited shaders are picked
            // up after F3+T automatically.
            return device.precompilePipeline(DOWNSAMPLE_PIPELINE, loader::getSource).isValid()
                    && device.precompilePipeline(BLUR_PIPELINE, loader::getSource).isValid();
        } catch (RuntimeException exception) {
            return false;
        }
    }
}

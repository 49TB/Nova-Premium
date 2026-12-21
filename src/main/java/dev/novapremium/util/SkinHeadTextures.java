package dev.novapremium.util;

import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import dev.novapremium.NovaPremiumClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

import java.io.InputStream;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Builds small rounded face textures from player skins for the TargetHUD head frame.
 * <p>
 * The vanilla {@code PlayerSkinDrawer} paints a square face. To clip the head to the same
 * soft rounded silhouette as the frosted-glass cards, this helper reads the 64x64 skin
 * pixels (a downloaded {@link NativeImageBackedTexture} or a vanilla skin resource),
 * composites the 8x8 face with its 8x8 hat overlay, and writes a 2x supersampled copy whose
 * alpha carries an analytic rounded-box mask with a one pixel feather. The result is
 * registered as a linear-filtered texture and cached per skin and size, so the work runs
 * once per player and every later frame is a single textured quad.
 * <p>
 * Everything here runs on the render thread, so the caches are plain access-ordered maps.
 */
public final class SkinHeadTextures {
    /** How many rounded head textures stay registered at once. */
    private static final int HEAD_CACHE_LIMIT = 16;
    /** Raw skin pixel arrays kept for repeated size requests of the same skin. */
    private static final int SOURCE_CACHE_LIMIT = 24;
    /** Corner radius of the rounded mask as a fraction of the output size. */
    private static final float CORNER_FRACTION = 0.28F;

    private static final Map<String, Identifier> HEADS = new LinkedHashMap<>(16, 0.75F, true);
    private static final Map<Identifier, SkinSource> SOURCES = new LinkedHashMap<>(8, 0.75F, true);
    private static final AtomicInteger SERIAL = new AtomicInteger();
    private static GlSampler linearSampler;

    private SkinHeadTextures() {
    }

    /**
     * Draws the rounded face of {@code skin} into the square at {@code x, y} at
     * {@code logicalSize} GUI pixels, multiplied by {@code tint} (use white with a reduced
     * alpha to fade it). Returns {@code false} when the skin pixels cannot be read, so the
     * caller can fall back to the vanilla square face drawer.
     */
    public static boolean draw(DrawContext context, SkinTextures skin, int x, int y, int logicalSize, int tint) {
        Identifier texture = textureFor(skin, logicalSize);
        if (texture == null) {
            return false;
        }
        int textureSize = logicalSize * 2;
        // 13-argument overload: destination size, UV region size and texture size are separate.
        context.drawTexture(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F,
                logicalSize, logicalSize, textureSize, textureSize, textureSize, textureSize, tint);
        return true;
    }

    /** Returns the linear-filtered rounded face texture for {@code skin}, or {@code null}. */
    public static Identifier textureFor(SkinTextures skin, int logicalSize) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || skin == null || logicalSize <= 0) {
            return null;
        }
        Identifier path = skin.body().texturePath();
        String key = path + "@" + logicalSize;
        Identifier cached = HEADS.get(key);
        if (cached != null) {
            return cached;
        }
        SkinSource source = loadSource(client, path);
        if (source == null) {
            return null;
        }
        int size = logicalSize * 2;
        int[] pixels = renderFace(source, size);
        NativeImage image = new NativeImage(size, size, true);
        for (int y = 0; y < size; y++) {
            int row = y * size;
            for (int x = 0; x < size; x++) {
                image.setColorArgb(x, y, pixels[row + x]);
            }
        }
        Identifier identifier = Identifier.of(NovaPremiumClient.MOD_ID,
                "hud/skin/" + SERIAL.incrementAndGet());
        TextureManager textures = client.getTextureManager();
        textures.registerTexture(identifier, new LinearTexture(image));
        HEADS.put(key, identifier);
        evictHeads(client);
        return identifier;
    }

    private static void evictHeads(MinecraftClient client) {
        Iterator<Map.Entry<String, Identifier>> iterator = HEADS.entrySet().iterator();
        while (HEADS.size() > HEAD_CACHE_LIMIT && iterator.hasNext()) {
            Identifier stale = iterator.next().getValue();
            iterator.remove();
            try {
                client.getTextureManager().destroyTexture(stale);
            } catch (Exception exception) {
                NovaPremiumClient.LOGGER.debug("Could not release skin head texture {}", stale);
            }
        }
    }

    /** Reads the skin pixels from the loaded dynamic texture or from the resource pack. */
    private static SkinSource loadSource(MinecraftClient client, Identifier path) {
        SkinSource cached = SOURCES.get(path);
        if (cached != null) {
            return cached;
        }
        int[] pixels = null;
        int width = 0;
        int height = 0;
        try {
            AbstractTexture texture = client.getTextureManager().getTexture(path);
            NativeImage image = texture instanceof NativeImageBackedTexture backed ? backed.getImage() : null;
            if (image != null && image.getWidth() >= 64 && image.getHeight() >= 32) {
                width = image.getWidth();
                height = image.getHeight();
                pixels = image.copyPixelsArgb();
            } else {
                Optional<Resource> resource = client.getResourceManager().getResource(path);
                if (resource.isPresent()) {
                    try (InputStream stream = resource.get().getInputStream()) {
                        NativeImage loaded = NativeImage.read(stream);
                        width = loaded.getWidth();
                        height = loaded.getHeight();
                        pixels = loaded.copyPixelsArgb();
                        loaded.close();
                    }
                }
            }
        } catch (Exception exception) {
            NovaPremiumClient.LOGGER.debug("Could not read skin texture {}", path, exception);
        }
        if (pixels == null || width < 64 || height < 32 || pixels.length < width * height) {
            // Not cached on purpose: a remote skin can finish downloading later in the session.
            return null;
        }
        SkinSource source = new SkinSource(width, height, pixels);
        SOURCES.put(path, source);
        if (SOURCES.size() > SOURCE_CACHE_LIMIT) {
            Iterator<Identifier> iterator = SOURCES.keySet().iterator();
            if (iterator.hasNext()) {
                iterator.next();
                iterator.remove();
            }
        }
        return source;
    }

    /**
     * Renders the 8x8 face plus hat overlay into a square of {@code size} pixels and cuts
     * the corners to a rounded box. All coordinates scale with the skin resolution, so
     * 64x64, 64x32 and 128x128 skins all map correctly.
     */
    private static int[] renderFace(SkinSource source, int size) {
        int[] output = new int[size * size];
        float half = size / 2.0F;
        float radius = size * CORNER_FRACTION;
        float unit = source.width / 64.0F;
        float faceX = 8.0F * unit;
        float faceY = 8.0F * unit;
        float tile = 8.0F * unit;
        boolean hat = source.height >= 64 && source.width >= 64;
        float hatX = 40.0F * unit;
        for (int y = 0; y < size; y++) {
            float v = (y + 0.5F) / size;
            float py = y + 0.5F;
            float qy = Math.abs(py - half) - (half - radius);
            for (int x = 0; x < size; x++) {
                float u = (x + 0.5F) / size;
                int color = 0xFF000000 | sampleRegion(source, faceX, faceY, tile, u, v) & 0xFFFFFF;
                if (hat) {
                    color = blendOver(sampleRegion(source, hatX, faceY, tile, u, v), color);
                }
                float px = x + 0.5F;
                float qx = Math.abs(px - half) - (half - radius);
                float ax = Math.max(qx, 0.0F);
                float ay = Math.max(qy, 0.0F);
                float distance = (float) Math.sqrt(ax * ax + ay * ay)
                        + Math.min(Math.max(qx, qy), 0.0F) - radius;
                float coverage = Math.max(0.0F, Math.min(1.0F, 0.5F - distance));
                int alpha = Math.round((color >>> 24 & 0xFF) * coverage);
                output[y * size + x] = alpha << 24 | color & 0xFFFFFF;
            }
        }
        return output;
    }

    /** Bilinear sample inside the inclusive skin-pixel region, clamped to that region. */
    private static int sampleRegion(SkinSource source, float originX, float originY, float length,
                                    float u, float v) {
        float sx = originX + u * length - 0.5F;
        float sy = originY + v * length - 0.5F;
        int x0 = (int) Math.floor(sx);
        int y0 = (int) Math.floor(sy);
        float fx = sx - x0;
        float fy = sy - y0;
        int minX = Math.round(originX);
        int minY = Math.round(originY);
        int maxX = Math.min(source.width - 1, Math.round(originX + length) - 1);
        int maxY = Math.min(source.height - 1, Math.round(originY + length) - 1);
        int xa = clamp(x0, minX, maxX);
        int xb = clamp(x0 + 1, minX, maxX);
        int ya = clamp(y0, minY, maxY);
        int yb = clamp(y0 + 1, minY, maxY);
        int c00 = source.pixels[ya * source.width + xa];
        int c10 = source.pixels[ya * source.width + xb];
        int c01 = source.pixels[yb * source.width + xa];
        int c11 = source.pixels[yb * source.width + xb];
        int alpha = channel(c00, c10, c01, c11, 24, fx, fy);
        int red = channel(c00, c10, c01, c11, 16, fx, fy);
        int green = channel(c00, c10, c01, c11, 8, fx, fy);
        int blue = channel(c00, c10, c01, c11, 0, fx, fy);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int channel(int c00, int c10, int c01, int c11, int shift, float fx, float fy) {
        float top = (c00 >>> shift & 0xFF) + ((c10 >>> shift & 0xFF) - (c00 >>> shift & 0xFF)) * fx;
        float bottom = (c01 >>> shift & 0xFF) + ((c11 >>> shift & 0xFF) - (c01 >>> shift & 0xFF)) * fx;
        return Math.round(top + (bottom - top) * fy);
    }

    /** Standard source-over composite of the hat pixel on top of the face pixel. */
    private static int blendOver(int top, int bottom) {
        float topAlpha = (top >>> 24 & 0xFF) / 255.0F;
        if (topAlpha <= 0.0F) {
            return bottom;
        }
        float bottomAlpha = (bottom >>> 24 & 0xFF) / 255.0F;
        float outAlpha = topAlpha + bottomAlpha * (1.0F - topAlpha);
        if (outAlpha <= 0.0001F) {
            return 0;
        }
        int red = Math.round(((top >>> 16 & 0xFF) * topAlpha
                + (bottom >>> 16 & 0xFF) * bottomAlpha * (1.0F - topAlpha)) / outAlpha);
        int green = Math.round(((top >>> 8 & 0xFF) * topAlpha
                + (bottom >>> 8 & 0xFF) * bottomAlpha * (1.0F - topAlpha)) / outAlpha);
        int blue = Math.round(((top & 0xFF) * topAlpha
                + (bottom & 0xFF) * bottomAlpha * (1.0F - topAlpha)) / outAlpha);
        return Math.round(outAlpha * 255.0F) << 24 | red << 16 | green << 8 | blue;
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : Math.min(value, max);
    }

    private record SkinSource(int width, int height, int[] pixels) {
    }

    /** A native-image texture whose sampler asks the GPU for GL_LINEAR at every scale. */
    private static final class LinearTexture extends NativeImageBackedTexture {
        private LinearTexture(NativeImage image) {
            super(() -> "Nova Premium skin head", image);
            if (linearSampler == null) {
                linearSampler = new GlSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                        FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty());
            }
            this.sampler = linearSampler;
        }
    }
}

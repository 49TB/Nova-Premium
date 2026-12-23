package dev.novapremium.util;

import java.util.List;
import java.util.Random;

/**
 * Pure-Java procedural generators for the eight built-in Nova Premium wallpapers.
 * <p>
 * Every wallpaper is a high-DPI {@code 1920x1080} ARGB image built from deterministic multi-
 * octave domain-warped value noise, subtle caustic filaments and closed-form math only: no
 * image files, no external libraries and no GPU work. The output is
 * stable across runs, so the same seed always paints the same art, and a generator can run on
 * a background warm-up thread before the renderer ever asks for the texture.
 * <p>
 * All palettes are deliberately dark and vignetted at the edges so the frosted-glass window,
 * module cards and white text layered on top keep a strong contrast in every theme.
 */
public final class WallpaperGenerator {
    public static final int WIDTH = 1920;
    public static final int HEIGHT = 1080;
    /** Resolution scale relative to the original 1024-wide generator. */
    private static final float RES_SCALE = WIDTH / 1024.0F;

    /** Built-in wallpaper keys in display order. */
    public static final String OBSIDIAN_GOLD = "obsidian_gold";
    public static final String CRIMSON_SMOKE = "crimson_smoke";
    public static final String ARCTIC_FROST = "arctic_frost";
    public static final String AMETHYST_NEBULA = "amethyst_nebula";
    public static final String EMERALD_AURORA = "emerald_aurora";
    public static final String CYBER_CARBON = "cyber_carbon";
    public static final String SAKURA_DUSK = "sakura_dusk";
    public static final String PURE_MATTE = "pure_matte";

    /** Every built-in wallpaper key, in display order. */
    public static final List<String> BUILT_IN_KEYS = List.of(
            OBSIDIAN_GOLD, CRIMSON_SMOKE, ARCTIC_FROST, AMETHYST_NEBULA,
            EMERALD_AURORA, CYBER_CARBON, SAKURA_DUSK, PURE_MATTE);

    private static final float PI = (float) Math.PI;
    private static final float ASPECT = WIDTH / (float) HEIGHT;

    private WallpaperGenerator() {
    }

    /** Whether {@code key} names one of the built-in procedural wallpapers. */
    public static boolean isBuiltIn(String key) {
        return key != null && BUILT_IN_KEYS.contains(key);
    }

    /** Generates the ARGB pixel array for a built-in wallpaper; unknown keys fall back to Nova Gold. */
    public static int[] generate(String key) {
        int[] pixels;
        if (CRIMSON_SMOKE.equals(key)) {
            pixels = crimsonSmoke();
            applyCaustics(pixels, 0.070F, 17);
        } else if (ARCTIC_FROST.equals(key)) {
            pixels = arcticFrost();
            applyCaustics(pixels, 0.095F, 31);
        } else if (AMETHYST_NEBULA.equals(key)) {
            pixels = amethystNebula();
            applyCaustics(pixels, 0.080F, 47);
        } else if (EMERALD_AURORA.equals(key)) {
            pixels = emeraldAurora();
            applyCaustics(pixels, 0.075F, 59);
        } else if (CYBER_CARBON.equals(key)) {
            pixels = cyberCarbon();
            applyCaustics(pixels, 0.060F, 71);
        } else if (SAKURA_DUSK.equals(key)) {
            pixels = sakuraDusk();
            applyCaustics(pixels, 0.060F, 83);
        } else if (PURE_MATTE.equals(key)) {
            pixels = pureMatte();
        } else {
            pixels = obsidianGold();
            applyCaustics(pixels, 0.085F, 11);
        }
        return pixels;
    }

    /**
     * Subtle caustic filaments: thin warped light ridges layered over the domain-warped
     * gradients. The filter stays low-contrast so the dark palettes keep their text contrast.
     */
    private static void applyCaustics(int[] pixels, float strength, int seed) {
        for (int py = 0; py < HEIGHT; py++) {
            float v = (py + 0.5F) / HEIGHT;
            for (int px = 0; px < WIDTH; px++) {
                float u = (px + 0.5F) / WIDTH;
                float x = u * ASPECT;
                float y = v;
                float warpA = (float) Math.sin(y * 4.7F + seed * 0.37F + Math.sin(x * 3.1F + seed) * 1.7F);
                float warpB = (float) Math.sin(x * 5.3F - seed * 0.23F + Math.cos(y * 2.9F - seed * 0.5F) * 1.5F);
                float t1 = (x * 0.86F + y * 0.52F) * 5.1F + warpA * 1.15F;
                float t2 = (x * 0.63F - y * 1.24F) * 4.3F + warpB * 1.25F;
                float ridge1 = (float) Math.pow(Math.max(0.0F, 1.0F - Math.abs((float) Math.sin(t1 * PI))), 22.0F);
                float ridge2 = (float) Math.pow(Math.max(0.0F, 1.0F - Math.abs((float) Math.sin(t2 * PI))), 28.0F);
                float filament = clamp01(ridge1 * 0.65F + ridge2 * 0.45F) * strength
                        * vignette(u, v, 0.32F);
                if (filament < 0.003F) {
                    continue;
                }
                // Cool-white caustic light with a faint aqua edge.
                addPixel(pixels, px, py, filament * 0.62F, filament * 0.80F, filament * 0.95F);
            }
        }
    }

    /* ------------------------------------------------------------ wallpapers */

    /** Deep nero-portoro obsidian stone with organic metallic gold and amber veins. */
    private static int[] obsidianGold() {
        int[] out = new int[WIDTH * HEIGHT];
        for (int py = 0; py < HEIGHT; py++) {
            float v = (py + 0.5F) / HEIGHT;
            for (int px = 0; px < WIDTH; px++) {
                float u = (px + 0.5F) / WIDTH;
                float x = u * ASPECT;
                float y = v;

                float broad = fbm(x * 2.1F, y * 2.1F, 11, 5);
                float grain = fbm(x * 11.0F, y * 11.0F, 29, 3);
                float warp = fbm(x * 1.7F + 4.2F, y * 1.7F + 1.8F, 47, 4);
                float warp2 = fbm(x * 3.1F + 9.1F, y * 3.1F + 3.4F, 71, 4);

                // Three marble families: a dominant diagonal vein system, a crossing secondary
                // system and a sparse hairline system, all warped by the low-frequency field.
                float t1 = (x * 0.95F + y * 0.55F) * 2.4F + warp * 3.5F + broad * 0.65F;
                float band1 = 1.0F - Math.abs(sin(t1 * PI));
                float vein1 = pow(band1, 24.0F);
                float halo1 = pow(band1, 3.4F);

                float t2 = (x * 1.25F - y * 0.70F) * 1.9F + warp2 * 4.0F + broad * 0.95F;
                float band2 = 1.0F - Math.abs(sin(t2 * PI));
                float vein2 = pow(band2, 38.0F);
                float halo2 = pow(band2, 5.2F);

                float t3 = (x * 0.42F + y * 1.33F) * 3.1F + (1.0F - warp) * 2.9F;
                float band3 = 1.0F - Math.abs(sin(t3 * PI));
                float vein3 = pow(band3, 52.0F);

                // Nero-portoro base: a blue-black stone with soft cloudy depth.
                float red = 0.020F + broad * 0.034F + grain * 0.012F;
                float green = 0.020F + broad * 0.033F + grain * 0.012F;
                float blue = 0.027F + broad * 0.042F + grain * 0.017F;

                // Warm amber bloom that hugs the veins.
                float amber = clamp01(halo1 * 0.20F + halo2 * 0.11F);
                red += amber * 0.46F;
                green += amber * 0.28F;
                blue += amber * 0.05F;

                // Metallic gold veins, with a paler core on the thinnest ridges.
                float gold = clamp01(vein1 + vein2 * 0.78F + vein3 * 0.52F);
                red += gold * 0.93F;
                green += gold * 0.72F;
                blue += gold * 0.27F;
                float core = clamp01(pow(band1, 64.0F) * 0.75F + pow(band2, 88.0F) * 0.45F);
                red += core * 0.22F;
                green += core * 0.22F;
                blue += core * 0.18F;

                // Sparse gold flecks inside the stone.
                float fleck = valueNoise(px * 0.41F / RES_SCALE, py * 0.41F / RES_SCALE, 131);
                if (fleck > 0.955F) {
                    float amount = (fleck - 0.955F) / 0.045F;
                    red += amount * 0.42F;
                    green += amount * 0.31F;
                    blue += amount * 0.11F;
                }

                float vignette = vignette(u, v, 0.42F);
                out[py * WIDTH + px] = argb(red * vignette, green * vignette, blue * vignette);
            }
        }
        return out;
    }

    /** Deep burgundy-black void with billowing crimson and ember smoke wisps. */
    private static int[] crimsonSmoke() {
        int[] out = new int[WIDTH * HEIGHT];
        for (int py = 0; py < HEIGHT; py++) {
            float v = (py + 0.5F) / HEIGHT;
            for (int px = 0; px < WIDTH; px++) {
                float u = (px + 0.5F) / WIDTH;
                float x = u * ASPECT;
                float y = v;

                float flow = fbm(x * 1.2F + 1.7F, y * 1.3F + 0.4F, 3, 5);
                float wx = fbm(x * 1.6F + 5.2F, y * 1.6F + 1.3F, 17, 4);
                float wy = fbm(x * 1.6F + 9.2F, y * 1.6F + 7.7F, 31, 4);

                // Domain-warped clouds drift diagonally upward like rising smoke.
                float sx = x * 2.0F + (wx - 0.5F) * 2.7F;
                float sy = y * 2.2F + (wy - 0.5F) * 2.7F - x * 0.32F;
                float cloud = fbm(sx, sy, 53, 6);
                float density = smoothstep(0.40F, 0.78F, cloud);
                float wisp = pow(density, 1.55F);

                float fine = fbm(sx * 2.35F + 4.1F, sy * 2.35F + 8.3F, 89, 4);
                float fineWisp = smoothstep(0.50F, 0.72F, fine) * density;

                float red = 0.040F + flow * 0.050F;
                float green = 0.011F + flow * 0.014F;
                float blue = 0.020F + flow * 0.022F;

                red += wisp * 0.58F + fineWisp * 0.24F;
                green += wisp * 0.085F + fineWisp * 0.15F;
                blue += wisp * 0.155F + fineWisp * 0.075F;

                // Hot ember cores on the densest clouds, brighter toward the right.
                float ember = smoothstep(0.62F, 0.90F, cloud) * (0.30F + 0.70F * u);
                red += ember * 0.34F;
                green += ember * 0.17F;
                blue += ember * 0.07F;

                float vignette = vignette(u, v, 0.38F);
                out[py * WIDTH + px] = argb(red * vignette, green * vignette, blue * vignette);
            }
        }
        // Floating embers: a few dozen small warm sparks.
        Random random = new Random(0x43A1F3L);
        for (int i = 0; i < 46; i++) {
            float cx = random.nextFloat() * WIDTH;
            float cy = random.nextFloat() * HEIGHT;
            float radius = 1.4F + random.nextFloat() * 2.6F;
            float strength = 0.25F + random.nextFloat() * 0.55F;
            addGlow(out, cx, cy, radius, 1.00F, 0.48F, 0.26F, strength);
        }
        return out;
    }

    /** Midnight glacier blue with subtle crystalline frost and aurora light streaks. */
    private static int[] arcticFrost() {
        int[] out = new int[WIDTH * HEIGHT];
        for (int py = 0; py < HEIGHT; py++) {
            float v = (py + 0.5F) / HEIGHT;
            for (int px = 0; px < WIDTH; px++) {
                float u = (px + 0.5F) / WIDTH;
                float x = u * ASPECT;
                float y = v;

                float haze = fbm(x * 1.8F, y * 1.8F, 5, 5);
                float grain = fbm(x * 8.0F, y * 8.0F, 23, 3);

                // Deep midnight glacier gradient.
                float red = 0.010F + haze * 0.014F + grain * 0.005F;
                float green = 0.022F + haze * 0.028F + grain * 0.008F + v * 0.009F;
                float blue = 0.046F + haze * 0.050F + grain * 0.014F + v * 0.030F;

                // Upper aurora curtain: a wavy horizontal ribbon with vertical rays.
                float curve1 = 0.27F + 0.10F * sin(u * 5.2F + 0.6F) + 0.045F * sin(u * 11.3F + 2.0F);
                float d1 = (v - curve1) / 0.15F;
                float curtain1 = exp(-d1 * d1);
                float rays1 = 0.50F + 0.50F * fbm(u * 7.5F + 3.1F, v * 1.1F, 13, 4);
                float a1 = curtain1 * rays1;

                // Lower counter-curtain, stronger on the right half.
                float curve2 = 0.62F + 0.08F * sin(u * 4.1F + 2.4F) - u * 0.06F;
                float d2 = (v - curve2) / 0.11F;
                float curtain2 = exp(-d2 * d2);
                float rays2 = 0.45F + 0.55F * fbm(u * 9.5F + 1.4F, v * 1.4F + 5.0F, 37, 3);
                float a2 = curtain2 * rays2 * smoothstep(0.10F, 0.62F, u);

                float cyan = clamp01(a1 * 0.85F + a2 * 0.26F);
                float ice = clamp01(a1 * 0.48F + a2 * 0.78F);
                red += cyan * 0.10F + ice * 0.045F;
                green += cyan * 0.52F + ice * 0.40F;
                blue += cyan * 0.80F + ice * 0.62F;

                // Crystalline frost: fine voronoi edges, a subtle accent near the corners and
                // base that fades wherever the aurora is bright.
                float cellEdge = voronoiEdge(x * 17.0F + 2.3F, y * 17.0F + 1.1F, 61);
                float crystal = smoothstep(0.038F, 0.0F, cellEdge);
                float crystalMask = 0.08F + 0.92F * clamp01(smoothstep(0.58F, 1.0F, v) * 0.85F
                        + smoothstep(0.42F, 0.0F, u) * 0.55F
                        + smoothstep(0.62F, 1.0F, u) * 0.45F);
                float frost = crystal * crystalMask * (0.55F + 0.45F * grain)
                        * (1.0F - clamp01(a1) * 0.65F) * 0.60F;
                red += frost * 0.36F;
                green += frost * 0.56F;
                blue += frost * 0.70F;

                float vignette = vignette(u, v, 0.36F);
                out[py * WIDTH + px] = argb(red * vignette, green * vignette, blue * vignette);
            }
        }
        // Ice dust: tiny pale blue-white specks.
        Random random = new Random(0xF2057L);
        for (int i = 0; i < 120; i++) {
            float cx = random.nextFloat() * WIDTH;
            float cy = random.nextFloat() * HEIGHT;
            float radius = 0.6F + random.nextFloat() * 1.3F;
            float strength = 0.20F + random.nextFloat() * 0.50F;
            addGlow(out, cx, cy, radius, 0.72F, 0.90F, 1.00F, strength);
        }
        return out;
    }

    /** Deep cosmic violet-black space nebula with soft purple and magenta stardust. */
    private static int[] amethystNebula() {
        int[] out = new int[WIDTH * HEIGHT];
        for (int py = 0; py < HEIGHT; py++) {
            float v = (py + 0.5F) / HEIGHT;
            for (int px = 0; px < WIDTH; px++) {
                float u = (px + 0.5F) / WIDTH;
                float x = u * ASPECT;
                float y = v;

                float haze = fbm(x * 1.5F, y * 1.5F, 5, 5);
                float wx = fbm(x * 1.4F + 7.0F, y * 1.4F + 3.0F, 19, 5);
                float wy = fbm(x * 1.4F + 2.0F, y * 1.4F + 9.0F, 41, 5);

                float nx = x * 1.5F + (wx - 0.5F) * 2.5F;
                float ny = y * 1.7F + (wy - 0.5F) * 2.5F;

                // A diagonal galactic band brightens every nebula layer inside it.
                float band = exp(-pow(((u * 0.55F + v * 0.80F) - 0.70F) / 0.34F, 2.0F));
                float n1 = smoothstep(0.42F, 0.80F, fbm(nx, ny, 21, 6));
                float n2 = smoothstep(0.46F, 0.84F, fbm(nx * 1.65F + 3.3F, ny * 1.65F + 5.1F, 43, 5));
                float n3 = smoothstep(0.50F, 0.86F, fbm(nx * 2.3F + 8.1F, ny * 2.3F + 2.7F, 67, 5));

                float red = 0.018F + haze * 0.018F;
                float green = 0.008F + haze * 0.010F;
                float blue = 0.036F + haze * 0.042F;

                float deep = clamp01(n1 * (0.42F + 0.58F * band));
                float violet = clamp01(n2 * (0.32F + 0.68F * band));
                float magenta = clamp01(n3 * band * n2);

                red += deep * 0.25F + violet * 0.32F + magenta * 0.30F;
                green += deep * 0.075F + violet * 0.11F + magenta * 0.105F;
                blue += deep * 0.54F + violet * 0.47F + magenta * 0.34F;

                float vignette = vignette(u, v, 0.40F);
                out[py * WIDTH + px] = argb(red * vignette, green * vignette, blue * vignette);
            }
        }
        // Stardust: dense tiny stars, a few brighter ones with a soft halo.
        Random random = new Random(0xA3E7A5L);
        for (int i = 0; i < 720; i++) {
            float cx = random.nextFloat() * WIDTH;
            float cy = random.nextFloat() * HEIGHT;
            float pick = random.nextFloat();
            float radius = pick > 0.93F ? 1.7F + random.nextFloat() * 1.2F
                    : 0.55F + random.nextFloat() * 0.65F;
            float strength = pick > 0.93F ? 0.75F + random.nextFloat() * 0.25F
                    : 0.18F + random.nextFloat() * 0.55F;
            float hue = random.nextFloat();
            if (hue < 0.55F) {
                addGlow(out, cx, cy, radius, 0.84F, 0.82F, 1.00F, strength);
            } else if (hue < 0.82F) {
                addGlow(out, cx, cy, radius, 1.00F, 0.76F, 0.95F, strength);
            } else {
                addGlow(out, cx, cy, radius, 0.72F, 0.60F, 1.00F, strength);
            }
        }
        return out;
    }

    /** Dark forest-obsidian backdrop with smooth emerald and teal northern-light waves. */
    private static int[] emeraldAurora() {
        int[] out = new int[WIDTH * HEIGHT];
        for (int py = 0; py < HEIGHT; py++) {
            float v = (py + 0.5F) / HEIGHT;
            for (int px = 0; px < WIDTH; px++) {
                float u = (px + 0.5F) / WIDTH;
                float x = u * ASPECT;
                float y = v;

                float haze = fbm(x * 1.8F, y * 1.8F, 7, 5);
                float grain = fbm(x * 9.0F, y * 9.0F, 31, 3);

                float red = 0.012F + haze * 0.016F;
                float green = 0.030F + haze * 0.040F + grain * 0.008F + v * 0.010F;
                float blue = 0.022F + haze * 0.026F + grain * 0.006F;

                // Upper ribbon: a smooth emerald curtain with a sharp upper edge and a long
                // glowing skirt trailing downward, like a real northern light.
                float curve1 = 0.27F + 0.105F * sin(u * 5.2F + 0.4F) + 0.042F * sin(u * 11.3F + 1.7F)
                        + 0.016F * sin(u * 21.0F + 0.3F);
                float delta1 = v - curve1;
                float d1 = delta1 / (delta1 < 0.0F ? 0.075F : 0.20F);
                float ribbon1 = exp(-d1 * d1);
                float ray1 = 0.70F + 0.30F * fbm(u * 8.5F + 2.2F, v * 0.45F, 11, 4);
                float fold1 = 0.82F + 0.18F * sin(u * 17.0F + fbm(u * 3.0F, v, 17, 3) * 4.0F);
                float a1 = ribbon1 * ray1 * fold1 * smoothstep(0.02F, 0.20F, u)
                        * (1.0F - smoothstep(0.88F, 1.0F, u));

                // Lower ribbon: cooler teal, entering from the right and overlapping the skirt.
                float curve2 = 0.62F + 0.075F * sin(u * 4.3F + 2.2F) + 0.035F * sin(u * 9.7F + 0.8F);
                float delta2 = v - curve2;
                float d2 = delta2 / (delta2 < 0.0F ? 0.060F : 0.15F);
                float ribbon2 = exp(-d2 * d2);
                float ray2 = 0.66F + 0.34F * fbm(u * 10.5F + 6.4F, v * 0.5F + 3.0F, 37, 4);
                float a2 = ribbon2 * ray2 * smoothstep(0.14F, 0.56F, u)
                        * (1.0F - smoothstep(0.90F, 1.0F, u));

                // Soft light pooling under each curtain.
                float pool1 = exp(-pow((v - curve1 - 0.14F) / 0.26F, 2.0F)) * 0.20F;
                float pool2 = exp(-pow((v - curve2 - 0.10F) / 0.20F, 2.0F)) * 0.14F;

                red += a1 * 0.07F + a2 * 0.05F + pool1 * 0.03F;
                green += a1 * 0.72F + a2 * 0.50F + pool1 * 0.24F + pool2 * 0.10F;
                blue += a1 * 0.50F + a2 * 0.56F + pool1 * 0.19F + pool2 * 0.11F;

                // Lime highlight along the brightest crests.
                float crest = clamp01(pow(a1, 2.4F)) * 0.36F;
                red += crest * 0.22F;
                green += crest * 0.68F;
                blue += crest * 0.30F;

                float vignette = vignette(u, v, 0.38F);
                out[py * WIDTH + px] = argb(red * vignette, green * vignette, blue * vignette);
            }
        }
        // Firefly-like green dust specks in the lower half.
        Random random = new Random(0xE3A1A1L);
        for (int i = 0; i < 84; i++) {
            float cx = random.nextFloat() * WIDTH;
            float cy = HEIGHT * (0.35F + random.nextFloat() * 0.65F);
            float radius = 0.7F + random.nextFloat() * 1.5F;
            float strength = 0.18F + random.nextFloat() * 0.42F;
            addGlow(out, cx, cy, radius, 0.35F, 0.95F, 0.68F, strength);
        }
        return out;
    }

    /** Precision diagonal woven carbon-fibre micro-pattern with a cyan/teal specular sheen. */
    private static int[] cyberCarbon() {
        int[] out = new int[WIDTH * HEIGHT];
        float cell = 23.0F * RES_SCALE;
        float cos = 0.70710677F;
        float sin = 0.70710677F;
        for (int py = 0; py < HEIGHT; py++) {
            float v = (py + 0.5F) / HEIGHT;
            for (int px = 0; px < WIDTH; px++) {
                float u = (px + 0.5F) / WIDTH;
                float fx0 = px + 0.5F;
                float fy0 = py + 0.5F;

                // Rotate the weave grid 45 degrees so the fibre bundles run diagonally.
                float rx = (fx0 * cos + fy0 * sin) / cell;
                float ry = (-fx0 * sin + fy0 * cos) / cell;
                int cx = (int) Math.floor(rx);
                int cy = (int) Math.floor(ry);
                float fx = rx - cx;
                float fy = ry - cy;
                boolean horizontal = ((cx + cy) & 1) == 0;

                // One bundle runs across the cell, the neighbouring cell runs across it,
                // producing the classic over-under woven carbon look.
                float across = horizontal ? fy : fx;
                float along = horizontal ? fx : fy;
                float sheen = pow(Math.max(0.0F, 1.0F - Math.abs(across - 0.5F) * 2.0F), 1.7F);
                float ends = smoothstep(0.0F, 0.11F, along) * smoothstep(1.0F, 0.89F, along);
                float strands = 0.86F + 0.14F * sin(across * 26.0F);
                float weave = sheen * ends * strands;

                // Crease line where two perpendicular bundles meet.
                float crease = smoothstep(0.0F, 0.045F, along) * smoothstep(0.55F, 0.45F, along);
                float depth = 1.0F - 0.35F * (1.0F - crease);

                float red = (0.026F + weave * 0.072F) * depth;
                float green = (0.031F + weave * 0.080F) * depth;
                float blue = (0.038F + weave * 0.090F) * depth;

                // Two diagonal cyan/teal specular bands sweeping across the fibres.
                float sweep = (px * 0.62F + py * 0.78F) / 1180.0F;
                float s1 = exp(-pow((sweep - 0.44F) / 0.10F, 2.0F));
                float s2 = exp(-pow((sweep - 0.78F) / 0.045F, 2.0F)) * 0.55F;
                float spec = (s1 + s2) * (0.50F + 0.50F * weave);
                red += spec * 0.055F;
                green += spec * 0.40F;
                blue += spec * 0.48F;

                float vignette = vignette(u, v, 0.30F);
                out[py * WIDTH + px] = argb(red * vignette, green * vignette, blue * vignette);
            }
        }
        return out;
    }

    /** Dark plum-charcoal night sky with cherry-blossom mist, petal bokeh and drifting petals. */
    private static int[] sakuraDusk() {
        int[] out = new int[WIDTH * HEIGHT];
        for (int py = 0; py < HEIGHT; py++) {
            float v = (py + 0.5F) / HEIGHT;
            for (int px = 0; px < WIDTH; px++) {
                float u = (px + 0.5F) / WIDTH;
                float x = u * ASPECT;
                float y = v;

                float dusk = fbm(x * 1.3F, y * 1.3F, 3, 5);
                float wx = fbm(x * 1.9F + 4.4F, y * 1.9F + 2.1F, 17, 4);
                float wy = fbm(x * 1.9F + 8.8F, y * 1.9F + 6.3F, 29, 4);
                float mist = fbm(x * 2.1F + (wx - 0.5F) * 2.4F,
                        y * 2.5F + (wy - 0.5F) * 2.4F - x * 0.25F, 47, 5);
                float drift = smoothstep(0.40F, 0.80F, mist) * (0.35F + 0.65F * v);
                float fineMist = smoothstep(0.55F, 0.80F, fbm(x * 4.2F + wx * 1.8F,
                        y * 4.6F + wy * 1.8F, 71, 4)) * drift;

                // Dark plum-to-charcoal night gradient.
                float red = 0.070F + dusk * 0.050F + (1.0F - v) * 0.012F;
                float green = 0.034F + dusk * 0.026F;
                float blue = 0.058F + dusk * 0.042F;

                // Soft cherry-blossom pink mist.
                red += drift * 0.40F + fineMist * 0.30F;
                green += drift * 0.14F + fineMist * 0.18F;
                blue += drift * 0.27F + fineMist * 0.23F;

                float vignette = vignette(u, v, 0.36F);
                out[py * WIDTH + px] = argb(red * vignette, green * vignette, blue * vignette);
            }
        }

        Random random = new Random(0x5A4B17L);
        // Large, very soft out-of-focus light discs (bokeh) in the lower right and upper left.
        for (int i = 0; i < 26; i++) {
            boolean rightSide = i % 3 != 0;
            float cx = (rightSide ? 0.42F + random.nextFloat() * 0.60F : random.nextFloat() * 0.45F) * WIDTH;
            float cy = (0.20F + random.nextFloat() * 0.85F) * HEIGHT;
            float radius = 14.0F + random.nextFloat() * 30.0F;
            float strength = 0.045F + random.nextFloat() * 0.075F;
            float hue = random.nextFloat();
            if (hue < 0.6F) {
                addDisc(out, cx, cy, radius, 0.98F, 0.62F, 0.80F, strength);
            } else if (hue < 0.85F) {
                addDisc(out, cx, cy, radius, 0.92F, 0.36F, 0.62F, strength * 0.9F);
            } else {
                addDisc(out, cx, cy, radius, 1.00F, 0.86F, 0.92F, strength * 0.8F);
            }
        }
        // Drifting petals: small soft rotated ellipses with a gentle two-tone pink.
        for (int i = 0; i < 34; i++) {
            float cx = random.nextFloat() * WIDTH;
            float cy = random.nextFloat() * HEIGHT;
            float length = 6.0F + random.nextFloat() * 7.0F;
            float thickness = length * (0.36F + random.nextFloat() * 0.18F);
            float angle = random.nextFloat() * PI;
            float strength = 0.26F + random.nextFloat() * 0.42F;
            float tone = random.nextFloat();
            float pr = 0.96F + tone * 0.04F;
            float pg = 0.58F + tone * 0.30F;
            float pb = 0.76F + tone * 0.18F;
            addPetal(out, cx, cy, length, thickness, angle, pr, pg, pb, strength);
        }
        // A handful of faint stars in the upper sky.
        for (int i = 0; i < 70; i++) {
            float cx = random.nextFloat() * WIDTH;
            float cy = random.nextFloat() * HEIGHT * 0.55F;
            float radius = 0.6F + random.nextFloat() * 0.8F;
            float strength = 0.15F + random.nextFloat() * 0.40F;
            addGlow(out, cx, cy, radius, 1.00F, 0.88F, 0.95F, strength);
        }
        return out;
    }

    /** Ultra-clean dark obsidian matte glass with a subtle radial studio vignette. */
    private static int[] pureMatte() {
        int[] out = new int[WIDTH * HEIGHT];
        for (int py = 0; py < HEIGHT; py++) {
            float v = (py + 0.5F) / HEIGHT;
            for (int px = 0; px < WIDTH; px++) {
                float u = (px + 0.5F) / WIDTH;
                float nx = (u - 0.50F) * 1.60F;
                float ny = (v - 0.44F);
                float distance = (float) Math.sqrt(nx * nx + ny * ny * 1.22F);
                float keyLight = exp(-distance * distance * 1.85F);
                float sheen = (1.0F - v) * 0.008F;

                // 1/255-step dither so the smooth studio gradient never bands.
                float dither = (hash2(px, py, 7) - 0.5F) * 0.006F;

                float red = 0.026F + keyLight * 0.050F + sheen + dither;
                float green = 0.026F + keyLight * 0.050F + sheen + dither;
                float blue = 0.031F + keyLight * 0.058F + sheen * 1.15F + dither;
                out[py * WIDTH + px] = argb(red, green, blue);
            }
        }
        return out;
    }

    /* --------------------------------------------------------------- helpers */

    /** Soft additive halo used for sparks, dust and tiny stars. */
    private static void addGlow(int[] pixels, float centerX, float centerY, float radius,
                                float red, float green, float blue, float strength) {
        radius *= RES_SCALE;
        int minX = Math.max(0, (int) Math.floor(centerX - radius * 2.0F));
        int maxX = Math.min(WIDTH - 1, (int) Math.ceil(centerX + radius * 2.0F));
        int minY = Math.max(0, (int) Math.floor(centerY - radius * 2.0F));
        int maxY = Math.min(HEIGHT - 1, (int) Math.ceil(centerY + radius * 2.0F));
        float inv = 1.0F / (radius * radius);
        for (int y = minY; y <= maxY; y++) {
            float dy = y + 0.5F - centerY;
            for (int x = minX; x <= maxX; x++) {
                float dx = x + 0.5F - centerX;
                float falloff = (float) Math.exp(-(dx * dx + dy * dy) * inv * 1.9F);
                if (falloff < 0.004F) {
                    continue;
                }
                addPixel(pixels, x, y, red * strength * falloff, green * strength * falloff,
                        blue * strength * falloff);
            }
        }
    }

    /** Soft-edged bokeh disc with a slightly brighter rim. */
    private static void addDisc(int[] pixels, float centerX, float centerY, float radius,
                                float red, float green, float blue, float strength) {
        radius *= RES_SCALE;
        int minX = Math.max(0, (int) Math.floor(centerX - radius - 2.0F));
        int maxX = Math.min(WIDTH - 1, (int) Math.ceil(centerX + radius + 2.0F));
        int minY = Math.max(0, (int) Math.floor(centerY - radius - 2.0F));
        int maxY = Math.min(HEIGHT - 1, (int) Math.ceil(centerY + radius + 2.0F));
        for (int y = minY; y <= maxY; y++) {
            float dy = y + 0.5F - centerY;
            for (int x = minX; x <= maxX; x++) {
                float dx = x + 0.5F - centerX;
                float distance = (float) Math.sqrt(dx * dx + dy * dy) / radius;
                if (distance >= 1.08F) {
                    continue;
                }
                float alpha = 1.0F - smoothstep(0.72F, 1.08F, distance);
                float rim = 0.82F + 0.18F * smoothstep(0.55F, 0.95F, distance);
                float amount = alpha * rim * strength;
                addPixel(pixels, x, y, red * amount, green * amount, blue * amount);
            }
        }
    }

    /** One soft rotated elliptical petal. */
    private static void addPetal(int[] pixels, float centerX, float centerY, float length,
                                 float thickness, float angle, float red, float green,
                                 float blue, float strength) {
        length *= RES_SCALE;
        thickness *= RES_SCALE;
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float bound = Math.max(length, thickness) + 2.0F;
        int minX = Math.max(0, (int) Math.floor(centerX - bound));
        int maxX = Math.min(WIDTH - 1, (int) Math.ceil(centerX + bound));
        int minY = Math.max(0, (int) Math.floor(centerY - bound));
        int maxY = Math.min(HEIGHT - 1, (int) Math.ceil(centerY + bound));
        float halfLength = length * 0.5F;
        float halfThickness = thickness * 0.5F;
        for (int y = minY; y <= maxY; y++) {
            float dy = y + 0.5F - centerY;
            for (int x = minX; x <= maxX; x++) {
                float dx = x + 0.5F - centerX;
                float localX = (dx * cos + dy * sin) / halfLength;
                float localY = (-dx * sin + dy * cos) / halfThickness;
                // Taper both ends of the ellipse into a petal point.
                float taper = 1.0F - 0.35F * localX * localX;
                float distance = (float) Math.sqrt(localX * localX + (localY / Math.max(0.25F, taper)) * (localY / Math.max(0.25F, taper)));
                if (distance >= 1.25F) {
                    continue;
                }
                float alpha = 1.0F - smoothstep(0.55F, 1.25F, distance);
                float amount = alpha * strength;
                addPixel(pixels, x, y, red * amount, green * amount, blue * amount);
            }
        }
    }

    private static void addPixel(int[] pixels, int x, int y, float red, float green, float blue) {
        int index = y * WIDTH + x;
        int current = pixels[index];
        int r = Math.min(255, Math.round((current >>> 16 & 0xFF) + red * 255.0F));
        int g = Math.min(255, Math.round((current >>> 8 & 0xFF) + green * 255.0F));
        int b = Math.min(255, Math.round((current & 0xFF) + blue * 255.0F));
        pixels[index] = 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** Soft edge darkening: keeps the centre vivid and the corners deep and calm. */
    private static float vignette(float u, float v, float amount) {
        float dx = (u - 0.5F) * 1.35F;
        float dy = (v - 0.5F) * 1.15F;
        float distance = dx * dx + dy * dy;
        return 1.0F - amount * clamp01(distance * 0.92F);
    }

    /** Thin cell-border distance used for crystalline frost lines. */
    private static float voronoiEdge(float x, float y, int seed) {
        int cellX = (int) Math.floor(x);
        int cellY = (int) Math.floor(y);
        float first = 8.0F;
        float second = 8.0F;
        for (int oy = -1; oy <= 1; oy++) {
            for (int ox = -1; ox <= 1; ox++) {
                int cx = cellX + ox;
                int cy = cellY + oy;
                float pointX = cx + 0.12F + 0.76F * hash2(cx, cy, seed);
                float pointY = cy + 0.12F + 0.76F * hash2(cx, cy, seed + 37);
                float dx = pointX - x;
                float dy = pointY - y;
                float distance = dx * dx + dy * dy;
                if (distance < first) {
                    second = first;
                    first = distance;
                } else if (distance < second) {
                    second = distance;
                }
            }
        }
        return (float) Math.sqrt(second) - (float) Math.sqrt(first);
    }

    /** Smooth value noise in [0, 1]. */
    private static float valueNoise(float x, float y, int seed) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        float xf = x - xi;
        float yf = y - yi;
        float u = fade(xf);
        float v = fade(yf);
        float a = hash2(xi, yi, seed);
        float b = hash2(xi + 1, yi, seed);
        float c = hash2(xi, yi + 1, seed);
        float d = hash2(xi + 1, yi + 1, seed);
        return lerp(lerp(a, b, u), lerp(c, d, u), v);
    }

    /** Fractal Brownian motion over value noise, normalised to [0, 1]. */
    private static float fbm(float x, float y, int seed, int octaves) {
        float total = 0.0F;
        float amplitude = 0.5F;
        float normal = 0.0F;
        for (int octave = 0; octave < octaves; octave++) {
            total += valueNoise(x, y, seed + octave * 101) * amplitude;
            normal += amplitude;
            float nextX = x * 2.03F + 17.3F;
            y = y * 2.03F + 9.7F;
            x = nextX;
            amplitude *= 0.5F;
        }
        return total / normal;
    }

    /** Deterministic integer lattice hash in [0, 1]. */
    private static float hash2(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1442695041;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / 16777215.0F;
    }

    private static float fade(float t) {
        return t * t * t * (t * (t * 6.0F - 15.0F) + 10.0F);
    }

    private static float lerp(float from, float to, float delta) {
        return from + (to - from) * delta;
    }

    private static float sin(float value) {
        return (float) Math.sin(value);
    }

    private static float exp(float value) {
        return (float) Math.exp(value);
    }

    private static float pow(float base, float exponent) {
        return (float) Math.pow(base, exponent);
    }

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : Math.min(value, 1.0F);
    }

    private static float smoothstep(float edge0, float edge1, float value) {
        float t = clamp01((value - edge0) / (edge1 - edge0));
        return t * t * (3.0F - 2.0F * t);
    }

    private static int argb(float red, float green, float blue) {
        int r = Math.max(0, Math.min(255, Math.round(red * 255.0F)));
        int g = Math.max(0, Math.min(255, Math.round(green * 255.0F)));
        int b = Math.max(0, Math.min(255, Math.round(blue * 255.0F)));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }
}

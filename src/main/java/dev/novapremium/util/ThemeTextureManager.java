package dev.novapremium.util;

import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import dev.novapremium.NovaPremiumClient;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlSampler;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Wallpaper texture engine for the Nova Premium theme system.
 * <p>
 * It owns two families of wallpapers:
 * <ul>
 *     <li>the eight built-in procedural 1920x1080 HD images from {@link WallpaperGenerator},
 *     generated once (warmed on a background thread at startup, or on demand if the
 *     renderer asks earlier), plus a 256x144 blurred backdrop copy for the SDF glass
 *     refraction sampler; and</li>
 *     <li>custom user images placed in {@code config/nova-premium/themes/} ({@code .png},
 *     {@code .jpg} or {@code .jpeg}), scanned at startup and whenever the Theme settings page
 *     is opened or the Refresh Custom Wallpapers button is pressed.</li>
 * </ul>
 * Every texture is a {@link NativeImageBackedTexture} registered with a
 * {@link GlSampler} that uses {@link FilterMode#LINEAR} for minification and magnification,
 * so wallpapers and their miniature previews stay smooth at any GUI scale.
 * <p>
 * Rounded clipping: instead of drawing a square image and hoping a corner overlay hides it,
 * the manager rasterises each wallpaper into an off-screen ARGB image that is aspect-filled
 * (cropped, never stretched) and alpha-masked by the exact rounded-box signed distance field
 * of the target rectangle, with a one-pixel analytic feather at 2x resolution. The GPU then
 * scales that masked image down with linear filtering, so the wallpaper can never bleed
 * outside the 15px rounded ClickGUI silhouette and the frosted preview swatches get the same
 * crisp corners. Masked results are cached per slot, wallpaper and size.
 */
public final class ThemeTextureManager {
    /** One selectable wallpaper: a built-in generator key or a custom file on disk. */
    public record WallpaperEntry(String key, String displayName, boolean custom, Path file) {
    }

    private static final String CUSTOM_PREFIX = "custom:";
    private static final String WINDOW_SLOT = "window";
    private static final String PREVIEW_SLOT = "preview";
    /** Masked textures are rasterised at 2x the logical GUI size for crisp, smooth corners. */
    private static final int CACHE_SCALE = 2;
    /** Upper bound for cached preview textures; the window texture is replaced in place. */
    private static final int MAX_CACHED_TEXTURES = 96;
    /** Size of the blurred, downsampled backdrop texture sampled by the SDF material shader. */
    private static final int BACKDROP_WIDTH = 256;
    private static final int BACKDROP_HEIGHT = 144;
    private static final Map<String, Identifier> BACKDROP_IDS = new HashMap<>();
    /** LRU cache of blurred backdrop textures, keyed by wallpaper key. */
    private static final LinkedHashMap<String, NativeImageBackedTexture> BACKDROPS =
            new LinkedHashMap<>(8, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, NativeImageBackedTexture> eldest) {
                    if (size() <= 8) {
                        return false;
                    }
                    try {
                        MinecraftClient client = MinecraftClient.getInstance();
                        if (client != null) {
                            client.getTextureManager().destroyTexture(
                                    BACKDROP_IDS.remove(eldest.getKey()));
                        }
                    } catch (Exception exception) {
                        NovaPremiumClient.LOGGER.debug("Could not release backdrop texture");
                    }
                    return true;
                }
            };
    private static NativeImageBackedTexture fallbackBackdrop;
    /** File extensions accepted in the custom themes folder. */
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("png", "jpg", "jpeg");

    private static final Map<String, String> BUILT_IN_NAMES = new LinkedHashMap<>();
    private static final List<WallpaperEntry> ENTRIES = new ArrayList<>();
    /** Pixels generated by the warm-up workers, keyed by built-in wallpaper key. */
    private static final Map<String, int[]> WARM_PIXELS = new HashMap<>();
    /** Built-in keys already queued on the warm-up pool (prevents duplicate work). */
    private static final Set<String> WARM_QUEUED = ConcurrentHashMap.newKeySet();
    /** Built-in keys whose generation failed, so the renderer stops retrying them. */
    private static final Set<String> WARM_FAILED = ConcurrentHashMap.newKeySet();
    /** Small daemon pool that generates the built-in wallpapers off the render thread. */
    private static final ExecutorService WARMUP_POOL = Executors.newFixedThreadPool(
            Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2)), runnable -> {
                Thread thread = new Thread(runnable, "Nova-Wallpaper-Warmup");
                thread.setDaemon(true);
                thread.setPriority(Thread.MIN_PRIORITY + 1);
                return thread;
            });
    /** Wallpaper origins by key. Only touched on the render thread (and during init). */
    private static final Map<String, Source> SOURCES = new HashMap<>();
    private static final AtomicInteger TEXTURE_SERIAL = new AtomicInteger();
    private static final LinkedHashMap<String, CachedTexture> TEXTURE_CACHE =
            new LinkedHashMap<>(32, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CachedTexture> eldest) {
                    if (size() <= MAX_CACHED_TEXTURES) {
                        return false;
                    }
                    destroyTextureQuietly(eldest.getValue().identifier());
                    return true;
                }
            };

    private static GlSampler linearSampler;
    private static boolean initialized;

    static {
        BUILT_IN_NAMES.put(WallpaperGenerator.OBSIDIAN_GOLD, "Obsidian Gold");
        BUILT_IN_NAMES.put(WallpaperGenerator.CRIMSON_SMOKE, "Crimson Smoke");
        BUILT_IN_NAMES.put(WallpaperGenerator.ARCTIC_FROST, "Arctic Frost");
        BUILT_IN_NAMES.put(WallpaperGenerator.AMETHYST_NEBULA, "Amethyst Nebula");
        BUILT_IN_NAMES.put(WallpaperGenerator.EMERALD_AURORA, "Emerald Aurora");
        BUILT_IN_NAMES.put(WallpaperGenerator.CYBER_CARBON, "Cyber Carbon");
        BUILT_IN_NAMES.put(WallpaperGenerator.SAKURA_DUSK, "Sakura Dusk");
        BUILT_IN_NAMES.put(WallpaperGenerator.PURE_MATTE, "Pure Matte");
    }

    private ThemeTextureManager() {
    }

    /**
     * Creates the custom wallpaper folder, performs the first directory scan and starts
     * generating the built-in HD wallpapers on a background thread. Safe to call more than
     * once; does not need a GL context.
     */
    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        rebuildEntries();
        startWarmup();
    }

    /**
     * Rescans {@code config/nova-premium/themes/} on the render thread. New files become
     * selectable immediately, and cached pixels and textures of removed or edited custom
     * files are dropped so a refresh always shows the current contents of the folder.
     */
    public static synchronized void rescanCustom() {
        if (!initialized) {
            init();
            return;
        }
        rebuildEntries();
    }

    /**
     * Display names of every wallpaper in selector order: the eight built-ins, then the
     * custom files sorted by file name.
     */
    public static List<String> displayNames() {
        ensureInitialized();
        List<String> names = new ArrayList<>(ENTRIES.size());
        for (WallpaperEntry entry : ENTRIES) {
            names.add(entry.displayName());
        }
        return names;
    }

    /** Looks up a wallpaper by the name shown in the selector. */
    public static WallpaperEntry findByDisplayName(String displayName) {
        ensureInitialized();
        if (displayName == null) {
            return null;
        }
        for (WallpaperEntry entry : ENTRIES) {
            if (entry.displayName().equals(displayName)) {
                return entry;
            }
        }
        return null;
    }

    /** Looks up a wallpaper by its stable key. */
    public static WallpaperEntry entryFor(String key) {
        ensureInitialized();
        if (key == null) {
            return null;
        }
        for (WallpaperEntry entry : ENTRIES) {
            if (entry.key().equals(key)) {
                return entry;
            }
        }
        return null;
    }

    /** Display name for a key; unknown keys fall back to the key itself. */
    public static String displayNameFor(String key) {
        ensureInitialized();
        if (key == null) {
            return "Obsidian Gold";
        }
        for (WallpaperEntry entry : ENTRIES) {
            if (entry.key().equals(key)) {
                return entry.displayName();
            }
        }
        return BUILT_IN_NAMES.getOrDefault(key, key);
    }

    /** Number of custom wallpapers currently found in the themes folder. */
    public static int customCount() {
        ensureInitialized();
        int count = 0;
        for (WallpaperEntry entry : ENTRIES) {
            if (entry.custom()) {
                count++;
            }
        }
        return count;
    }

    /** The folder custom wallpapers are read from: {@code config/nova-premium/themes/}. */
    public static Path themesDirectory() {
        return FabricLoader.getInstance().getConfigDir().resolve("nova-premium").resolve("themes");
    }

    /* -------------------------------------------------------------- backdrop */

    /**
     * Returns a downsampled and blurred copy of the selected wallpaper, 256x144 with linear
     * filtering, so the SDF Liquid Glass and Diamond materials refract real background pixels.
     * Returns {@code null} while the procedural wallpaper is still being generated.
     */
    public static NativeImageBackedTexture backdropTexture(String wallpaperKey) {
        ensureInitialized();
        String key = wallpaperKey;
        if (key == null || !WallpaperGenerator.isBuiltIn(key) && !key.startsWith(CUSTOM_PREFIX)) {
            key = WallpaperGenerator.OBSIDIAN_GOLD;
        }
        NativeImageBackedTexture cached = BACKDROPS.get(key);
        if (cached != null) {
            return cached;
        }
        Source source = sourceFor(key);
        if (source == null && !WallpaperGenerator.OBSIDIAN_GOLD.equals(key)) {
            key = WallpaperGenerator.OBSIDIAN_GOLD;
            cached = BACKDROPS.get(key);
            if (cached != null) {
                return cached;
            }
            source = sourceFor(key);
        }
        if (source == null) {
            return null;
        }
        int[] small = downsampleBackdrop(source);
        blurBackdrop(small);
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getTextureManager() == null) {
            return null;
        }
        NativeImage image = new NativeImage(BACKDROP_WIDTH, BACKDROP_HEIGHT, false);
        for (int y = 0; y < BACKDROP_HEIGHT; y++) {
            int row = y * BACKDROP_WIDTH;
            for (int x = 0; x < BACKDROP_WIDTH; x++) {
                image.setColorArgb(x, y, small[row + x]);
            }
        }
        Identifier identifier = Identifier.of(NovaPremiumClient.MOD_ID,
                "theme/backdrop/" + TEXTURE_SERIAL.incrementAndGet());
        NativeImageBackedTexture texture = registerLinearTexture(identifier, image);
        if (texture == null) {
            return null;
        }
        BACKDROPS.put(key, texture);
        BACKDROP_IDS.put(key, identifier);
        return texture;
    }

    /** 1x1 dark fallback backdrop so the sampler is always bound to a valid texture. */
    public static NativeImageBackedTexture fallbackBackdrop() {
        if (fallbackBackdrop != null) {
            return fallbackBackdrop;
        }
        try {
            NativeImage image = new NativeImage(1, 1, false);
            try {
                image.setColorArgb(0, 0, 0xFF10141C);
            } catch (RuntimeException exception) {
                image.close();
                NovaPremiumClient.LOGGER.debug("Could not fill SDF fallback backdrop: {}",
                        exception.getMessage());
                return null;
            }
            Identifier identifier = Identifier.of(NovaPremiumClient.MOD_ID,
                    "theme/backdrop/fallback");
            fallbackBackdrop = registerLinearTexture(identifier, image);
            return fallbackBackdrop;
        } catch (RuntimeException exception) {
            // An open render pass or a texture failure must only disable refraction, not
            // crash the client.
            NovaPremiumClient.LOGGER.debug("SDF fallback backdrop unavailable: {}",
                    exception.getMessage());
            return null;
        }
    }

    /**
     * Creates a linear-filtered texture from {@code image} and registers it. Native-image
     * textures upload through the command encoder in their constructor, so callers must run
     * outside an open render pass. Any GL or texture-manager failure is contained and logged;
     * {@code null} means nothing was registered.
     */
    private static NativeImageBackedTexture registerLinearTexture(Identifier identifier,
                                                                  NativeImage image) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getTextureManager() == null) {
            image.close();
            return null;
        }
        NativeImageBackedTexture texture;
        try {
            texture = new LinearTexture(image);
        } catch (RuntimeException exception) {
            image.close();
            NovaPremiumClient.LOGGER.debug("Could not create texture {}: {}", identifier,
                    exception.getMessage());
            return null;
        }
        try {
            client.getTextureManager().registerTexture(identifier, texture);
        } catch (RuntimeException exception) {
            try {
                texture.close();
            } catch (RuntimeException ignored) {
                // Nothing else can be released safely.
            }
            NovaPremiumClient.LOGGER.debug("Could not register texture {}: {}", identifier,
                    exception.getMessage());
            return null;
        }
        return texture;
    }

    /** Aspect-fills the wallpaper into the 256x144 backdrop with four bilinear taps per pixel. */
    private static int[] downsampleBackdrop(Source source) {
        int[] output = new int[BACKDROP_WIDTH * BACKDROP_HEIGHT];
        float scale = Math.max(BACKDROP_WIDTH / (float) source.width,
                BACKDROP_HEIGHT / (float) source.height);
        float visibleWidth = BACKDROP_WIDTH / scale;
        float visibleHeight = BACKDROP_HEIGHT / scale;
        float originX = (source.width - visibleWidth) * 0.5F;
        float originY = (source.height - visibleHeight) * 0.5F;
        for (int y = 0; y < BACKDROP_HEIGHT; y++) {
            for (int x = 0; x < BACKDROP_WIDTH; x++) {
                int red = 0;
                int green = 0;
                int blue = 0;
                for (int sy = 0; sy < 2; sy++) {
                    for (int sx = 0; sx < 2; sx++) {
                        float sampleX = originX + (x + 0.25F + sx * 0.5F) / scale - 0.5F;
                        float sampleY = originY + (y + 0.25F + sy * 0.5F) / scale - 0.5F;
                        int argb = sampleBilinear(source, sampleX, sampleY);
                        red += argb >>> 16 & 0xFF;
                        green += argb >>> 8 & 0xFF;
                        blue += argb & 0xFF;
                    }
                }
                output[y * BACKDROP_WIDTH + x] = 0xFF000000 | (red / 4) << 16
                        | (green / 4) << 8 | blue / 4;
            }
        }
        return output;
    }

    /** One separable 3x3 box-blur pass over the low-resolution backdrop. */
    private static void blurBackdrop(int[] pixels) {
        int[] scratch = new int[pixels.length];
        for (int y = 0; y < BACKDROP_HEIGHT; y++) {
            for (int x = 0; x < BACKDROP_WIDTH; x++) {
                int red = 0;
                int green = 0;
                int blue = 0;
                for (int dx = -1; dx <= 1; dx++) {
                    int sx = clamp(x + dx, 0, BACKDROP_WIDTH - 1);
                    int argb = pixels[y * BACKDROP_WIDTH + sx];
                    red += argb >>> 16 & 0xFF;
                    green += argb >>> 8 & 0xFF;
                    blue += argb & 0xFF;
                }
                scratch[y * BACKDROP_WIDTH + x] = 0xFF000000 | (red / 3) << 16
                        | (green / 3) << 8 | blue / 3;
            }
        }
        for (int y = 0; y < BACKDROP_HEIGHT; y++) {
            for (int x = 0; x < BACKDROP_WIDTH; x++) {
                int red = 0;
                int green = 0;
                int blue = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    int sy = clamp(y + dy, 0, BACKDROP_HEIGHT - 1);
                    int argb = scratch[sy * BACKDROP_WIDTH + x];
                    red += argb >>> 16 & 0xFF;
                    green += argb >>> 8 & 0xFF;
                    blue += argb & 0xFF;
                }
                pixels[y * BACKDROP_WIDTH + x] = 0xFF000000 | (red / 3) << 16
                        | (green / 3) << 8 | blue / 3;
            }
        }
    }

    /* ---------------------------------------------------------------- drawing */

    /**
     * Draws the main ClickGUI wallpaper: aspect-filled, clipped to the exact rounded
     * silhouette of the modal, with linear filtering.
     *
     * @param alpha 0..255 wallpaper opacity on top of the glass plate
     */
    public static void drawWindowWallpaper(DrawContext context, String wallpaperKey, float x,
                                           float y, float width, float height, float radius,
                                           int alpha) {
        drawWallpaper(context, WINDOW_SLOT, wallpaperKey, x, y, width, height, radius, alpha);
    }

    /**
     * Draws a rounded miniature of a wallpaper for the Theme settings swatch cards. The mask
     * uses the same SDF clipping as the main window, so previews have clean rounded corners.
     */
    public static void drawPreviewWallpaper(DrawContext context, String wallpaperKey, float x,
                                            float y, float width, float height, float radius,
                                            int alpha) {
        drawWallpaper(context, PREVIEW_SLOT, wallpaperKey, x, y, width, height, radius, alpha);
    }

    private static void drawWallpaper(DrawContext context, String slot, String wallpaperKey,
                                      float x, float y, float width, float height, float radius,
                                      int alpha) {
        if (width < 1.0F || height < 1.0F || alpha <= 0) {
            return;
        }
        int textureWidth = Math.max(2, Math.round(width * CACHE_SCALE));
        int textureHeight = Math.max(2, Math.round(height * CACHE_SCALE));
        Identifier texture = maskedTexture(slot, wallpaperKey, width, height, radius,
                textureWidth, textureHeight);
        if (texture == null) {
            return;
        }
        int tint = (Math.min(alpha, 255) & 0xFF) << 24 | 0xFFFFFF;
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(width / textureWidth, height / textureHeight);
        context.drawTexture(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0.0F, 0.0F,
                textureWidth, textureHeight, textureWidth, textureHeight, tint);
        matrices.popMatrix();
    }

    /* --------------------------------------------------------------- lookup */

    private static void ensureInitialized() {
        if (!initialized) {
            init();
        }
    }

    /** Rebuilds the entry list from the built-ins plus the current custom folder contents. */
    private static void rebuildEntries() {
        ENTRIES.clear();
        for (Map.Entry<String, String> builtIn : BUILT_IN_NAMES.entrySet()) {
            ENTRIES.add(new WallpaperEntry(builtIn.getKey(), builtIn.getValue(), false, null));
        }

        Path directory = themesDirectory();
        try {
            Files.createDirectories(directory);
        } catch (IOException exception) {
            NovaPremiumClient.LOGGER.warn("Could not create the custom wallpaper folder {}", directory,
                    exception);
        }

        List<Path> files = new ArrayList<>();
        if (Files.isDirectory(directory)) {
            try (Stream<Path> stream = Files.list(directory)) {
                stream.filter(Files::isRegularFile).filter(ThemeTextureManager::isImageFile)
                        .forEach(files::add);
            } catch (IOException exception) {
                NovaPremiumClient.LOGGER.warn("Could not scan the custom wallpaper folder {}", directory,
                        exception);
            }
        }

        // Group by base name so "wall.png" and "wall.jpg" never fight over one display name;
        // PNG wins when both exist. Entries are ordered by name so the selector is stable.
        Map<String, Path> byBase = new LinkedHashMap<>();
        for (Path file : files) {
            String base = baseName(file);
            if (base.isEmpty()) {
                continue;
            }
            String group = base.toLowerCase(Locale.ROOT);
            Path existing = byBase.get(group);
            if (existing == null || isPng(file) && !isPng(existing)) {
                byBase.put(group, file);
            }
        }
        List<Map.Entry<String, Path>> sorted = new ArrayList<>(byBase.entrySet());
        sorted.sort(Comparator.comparing(Map.Entry::getKey));

        Set<String> usedNames = new HashSet<>();
        for (String builtInName : BUILT_IN_NAMES.values()) {
            usedNames.add(builtInName.toLowerCase(Locale.ROOT));
        }
        for (Map.Entry<String, Path> item : sorted) {
            Path file = item.getValue();
            String base = baseName(file);
            String display = base;
            int suffix = 1;
            while (!usedNames.add(display.toLowerCase(Locale.ROOT))) {
                suffix++;
                display = base + (suffix == 2 ? " (Custom)" : " (Custom " + (suffix - 1) + ")");
            }
            String key = CUSTOM_PREFIX + file.getFileName().toString();
            ENTRIES.add(new WallpaperEntry(key, display, true, file));
        }

        // Drop cached pixels and textures of custom wallpapers that were removed or edited.
        Set<String> activeCustomKeys = new HashSet<>();
        for (WallpaperEntry entry : ENTRIES) {
            if (entry.custom()) {
                activeCustomKeys.add(entry.key());
            }
        }
        List<String> staleKeys = new ArrayList<>();
        for (String key : SOURCES.keySet()) {
            if (key.startsWith(CUSTOM_PREFIX)) {
                staleKeys.add(key);
            }
        }
        for (String key : staleKeys) {
            SOURCES.remove(key);
        }
        Iterator<Map.Entry<String, CachedTexture>> iterator = TEXTURE_CACHE.entrySet().iterator();
        while (iterator.hasNext()) {
            CachedTexture cached = iterator.next().getValue();
            if (cached.wallpaperKey().startsWith(CUSTOM_PREFIX)) {
                destroyTextureQuietly(cached.identifier());
                iterator.remove();
            }
        }
    }

    private static boolean isImageFile(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return false;
        }
        return IMAGE_EXTENSIONS.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    private static boolean isPng(Path file) {
        return file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png");
    }

    private static String baseName(Path file) {
        String name = file.getFileName().toString();
        int dot = name.lastIndexOf('.');
        return (dot > 0 ? name.substring(0, dot) : name).trim();
    }

    /** Queues every built-in wallpaper for background generation at startup. */
    private static void startWarmup() {
        for (String key : WallpaperGenerator.BUILT_IN_KEYS) {
            scheduleWarmup(key);
        }
    }

    /** Queues one built-in wallpaper for background generation unless it is already queued. */
    private static void scheduleWarmup(String key) {
        if (WARM_FAILED.contains(key) || !WARM_QUEUED.add(key)) {
            return;
        }
        WARMUP_POOL.execute(() -> {
            try {
                synchronized (WARM_PIXELS) {
                    if (WARM_PIXELS.containsKey(key)) {
                        return;
                    }
                }
                int[] pixels = WallpaperGenerator.generate(key);
                synchronized (WARM_PIXELS) {
                    WARM_PIXELS.put(key, pixels);
                }
            } catch (RuntimeException exception) {
                WARM_FAILED.add(key);
                NovaPremiumClient.LOGGER.warn("Could not generate wallpaper {}", key, exception);
            } finally {
                WARM_QUEUED.remove(key);
            }
        });
    }

    /**
     * Returns the pixels of a built-in wallpaper when they are already generated. A miss just
     * queues the background worker and returns {@code null}, so a render frame never stalls
     * waiting for procedural generation; the wallpaper appears as soon as it is ready.
     */
    private static int[] readyBuiltInPixels(String key) {
        synchronized (WARM_PIXELS) {
            int[] cached = WARM_PIXELS.get(key);
            if (cached != null) {
                return cached;
            }
        }
        scheduleWarmup(key);
        return null;
    }

    private static Source sourceFor(String key) {
        if (key == null) {
            return null;
        }
        Source cached = SOURCES.get(key);
        if (cached != null) {
            return cached;
        }
        Source loaded;
        if (WallpaperGenerator.isBuiltIn(key)) {
            int[] pixels = readyBuiltInPixels(key);
            loaded = pixels == null ? null
                    : new Source(WallpaperGenerator.WIDTH, WallpaperGenerator.HEIGHT, pixels);
        } else {
            loaded = readCustomSource(key);
        }
        if (loaded != null) {
            SOURCES.put(key, loaded);
        }
        return loaded;
    }

    private static Source readCustomSource(String key) {
        WallpaperEntry entry = entryFor(key);
        if (entry == null || !entry.custom() || entry.file() == null
                || !Files.isRegularFile(entry.file())) {
            return null;
        }
        try (InputStream stream = Files.newInputStream(entry.file())) {
            NativeImage image = NativeImage.read(stream);
            try {
                int width = image.getWidth();
                int height = image.getHeight();
                if (width <= 0 || height <= 0) {
                    return null;
                }
                int[] pixels = image.copyPixelsArgb();
                if (pixels == null || pixels.length < width * height) {
                    return null;
                }
                NovaPremiumClient.LOGGER.info("Loaded custom wallpaper {} ({}x{})",
                        entry.file().getFileName(), width, height);
                return new Source(width, height, pixels);
            } finally {
                image.close();
            }
        } catch (Exception exception) {
            NovaPremiumClient.LOGGER.warn("Could not read custom wallpaper {}",
                    entry.file().getFileName(), exception);
            return null;
        }
    }

    /* ---------------------------------------------------------- masked textures */

    private static Identifier maskedTexture(String slot, String wallpaperKey, float logicalWidth,
                                            float logicalHeight, float radius, int textureWidth,
                                            int textureHeight) {
        ensureInitialized();
        float radiusPixels = Math.max(0.0F, radius) * CACHE_SCALE;
        String cacheKey = cacheKey(slot, wallpaperKey, textureWidth, textureHeight, radiusPixels);
        CachedTexture cached = TEXTURE_CACHE.get(cacheKey);
        if (cached != null) {
            return cached.identifier();
        }

        String resolvedKey = wallpaperKey;
        Source source = sourceFor(resolvedKey);
        if (source == null && !WallpaperGenerator.OBSIDIAN_GOLD.equals(resolvedKey)) {
            // A missing or unreadable wallpaper never leaves a hole in the UI: fall back to
            // the default nero-portoro obsidian art.
            resolvedKey = WallpaperGenerator.OBSIDIAN_GOLD;
            cacheKey = cacheKey(slot, resolvedKey, textureWidth, textureHeight, radiusPixels);
            cached = TEXTURE_CACHE.get(cacheKey);
            if (cached != null) {
                return cached.identifier();
            }
            source = sourceFor(resolvedKey);
        }
        if (source == null) {
            return null;
        }

        // Window art is centre-cropped; miniature previews are top-biased so the defining
        // upper features (aurora ribbons, sky glow, smoke crests) stay in the small frame.
        float verticalBias = WINDOW_SLOT.equals(slot) ? 0.5F : 0.34F;
        int[] masked = mask(source, textureWidth, textureHeight, radiusPixels, verticalBias);
        Identifier identifier = createTexture(masked, textureWidth, textureHeight);
        if (identifier == null) {
            return null;
        }
        if (WINDOW_SLOT.equals(slot)) {
            // Only one window-size texture is needed at a time; drop textures from old sizes.
            evictSlot(WINDOW_SLOT, cacheKey);
        }
        TEXTURE_CACHE.put(cacheKey, new CachedTexture(resolvedKey, identifier));
        return identifier;
    }

    private static String cacheKey(String slot, String wallpaperKey, int width, int height,
                                   float radiusPixels) {
        return slot + "|" + wallpaperKey + "|" + width + "x" + height + "|"
                + Math.round(radiusPixels * 100.0F);
    }

    private static void evictSlot(String slot, String keepKey) {
        String prefix = slot + "|";
        Iterator<Map.Entry<String, CachedTexture>> iterator = TEXTURE_CACHE.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, CachedTexture> entry = iterator.next();
            if (!entry.getKey().equals(keepKey) && entry.getKey().startsWith(prefix)) {
                destroyTextureQuietly(entry.getValue().identifier());
                iterator.remove();
            }
        }
    }

    /**
     * Aspect-fills the source image into an ARGB image of {@code outWidth x outHeight} and
     * multiplies its alpha by the analytic rounded-box coverage. The crop keeps the source
     * aspect ratio (no stretching); {@code verticalBias} chooses how the vertical slack is
     * split (0.5 = centred window art, smaller values anchor miniature previews nearer the
     * top). The corners are cleanly cut to the requested radius with one pixel of
     * anti-aliasing.
     */
    private static int[] mask(Source source, int outWidth, int outHeight, float radiusPixels,
                              float verticalBias) {
        int[] output = new int[outWidth * outHeight];
        float scale = Math.max(outWidth / (float) source.width, outHeight / (float) source.height);
        float visibleWidth = outWidth / scale;
        float visibleHeight = outHeight / scale;
        float originX = (source.width - visibleWidth) * 0.5F;
        float originY = (source.height - visibleHeight) * verticalBias;

        float halfWidth = outWidth * 0.5F;
        float halfHeight = outHeight * 0.5F;
        float clampedRadius = Math.max(0.0F, Math.min(radiusPixels, Math.min(halfWidth, halfHeight)));
        float innerWidth = Math.max(0.01F, halfWidth - clampedRadius);
        float innerHeight = Math.max(0.01F, halfHeight - clampedRadius);

        for (int y = 0; y < outHeight; y++) {
            float pixelY = y + 0.5F;
            float qy = Math.abs(pixelY - halfHeight) - innerHeight;
            float sampleY = originY + pixelY / scale - 0.5F;
            int row = y * outWidth;
            for (int x = 0; x < outWidth; x++) {
                float pixelX = x + 0.5F;
                float qx = Math.abs(pixelX - halfWidth) - innerWidth;
                float ax = Math.max(qx, 0.0F);
                float ay = Math.max(qy, 0.0F);
                float distance = (float) Math.sqrt(ax * ax + ay * ay)
                        + Math.min(Math.max(qx, qy), 0.0F) - clampedRadius;
                float coverage = Math.max(0.0F, Math.min(1.0F, 0.5F - distance));
                if (coverage <= 0.001F) {
                    continue;
                }
                float sampleX = originX + pixelX / scale - 0.5F;
                int argb = sampleBilinear(source, sampleX, sampleY);
                int alpha = Math.round((argb >>> 24 & 0xFF) * coverage);
                output[row + x] = alpha << 24 | argb & 0xFFFFFF;
            }
        }
        return output;
    }

    /** Bilinear ARGB sample from the source pixels; edges are clamped. */
    private static int sampleBilinear(Source source, float x, float y) {
        int width = source.width;
        int height = source.height;
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        float fx = x - x0;
        float fy = y - y0;
        int xa = clamp(x0, 0, width - 1);
        int xb = clamp(x0 + 1, 0, width - 1);
        int ya = clamp(y0, 0, height - 1);
        int yb = clamp(y0 + 1, 0, height - 1);
        int c00 = source.pixels[ya * width + xa];
        int c10 = source.pixels[ya * width + xb];
        int c01 = source.pixels[yb * width + xa];
        int c11 = source.pixels[yb * width + xb];
        int alpha = interpolateChannel(c00, c10, c01, c11, 24, fx, fy);
        int red = interpolateChannel(c00, c10, c01, c11, 16, fx, fy);
        int green = interpolateChannel(c00, c10, c01, c11, 8, fx, fy);
        int blue = interpolateChannel(c00, c10, c01, c11, 0, fx, fy);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int interpolateChannel(int c00, int c10, int c01, int c11, int shift,
                                          float fx, float fy) {
        float top = (c00 >>> shift & 0xFF) + ((c10 >>> shift & 0xFF) - (c00 >>> shift & 0xFF)) * fx;
        float bottom = (c01 >>> shift & 0xFF) + ((c11 >>> shift & 0xFF) - (c01 >>> shift & 0xFF)) * fx;
        return Math.round(top + (bottom - top) * fy);
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : Math.min(value, max);
    }

    /* -------------------------------------------------------------- textures */

    private static Identifier createTexture(int[] pixels, int width, int height) {
        NativeImage image = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) {
            int row = y * width;
            for (int x = 0; x < width; x++) {
                image.setColorArgb(x, y, pixels[row + x]);
            }
        }
        Identifier identifier = Identifier.of(NovaPremiumClient.MOD_ID,
                "theme/cache/" + TEXTURE_SERIAL.incrementAndGet());
        return registerLinearTexture(identifier, image) == null ? null : identifier;
    }

    private static void destroyTextureQuietly(Identifier identifier) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || identifier == null) {
            return;
        }
        try {
            client.getTextureManager().destroyTexture(identifier);
        } catch (Exception exception) {
            NovaPremiumClient.LOGGER.debug("Could not release wallpaper texture {}", identifier);
        }
    }

    private record Source(int width, int height, int[] pixels) {
    }

    private record CachedTexture(String wallpaperKey, Identifier identifier) {
    }

    /** A native-image texture whose sampler asks the GPU for GL_LINEAR at every scale. */
    private static final class LinearTexture extends NativeImageBackedTexture {
        private LinearTexture(NativeImage image) {
            super(() -> "Nova Premium wallpaper", image);
            if (linearSampler == null) {
                linearSampler = new GlSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                        FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty());
            }
            this.sampler = linearSampler;
        }
    }
}

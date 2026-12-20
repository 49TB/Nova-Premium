package dev.novapremium.hud;

import dev.novapremium.config.ConfigManager;
import dev.novapremium.module.Module;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Screen positions of every {@link HudModule}, keyed by module name.
 * <p>
 * Positions live in memory for instant access every frame and are written to
 * {@code config/nova-premium.json} by the config manager whenever they change.
 */
public final class HudLayout {
    private static final Map<String, float[]> POSITIONS = new HashMap<>();
    private static final int MARGIN = 6;
    private static final int COLUMN_GAP = 12;
    private static boolean clamped;
    private static String pendingWatermarkRelocation;

    private HudLayout() {
    }

    public static boolean has(String name) {
        return POSITIONS.containsKey(name);
    }

    /** @return the position for {@code name}, falling back to the top-left corner */
    public static float[] get(String name) {
        float[] position = POSITIONS.get(name);
        return position == null ? new float[]{MARGIN, MARGIN} : position;
    }

    public static void set(String name, float x, float y) {
        POSITIONS.put(name, new float[]{x, y});
    }

    public static void clear() {
        POSITIONS.clear();
        clamped = false;
        pendingWatermarkRelocation = null;
    }

    /**
     * Queues the one-time v2.1.2 to v2.2 HUD fix. It can only run once the text renderer
     * exists, because the new logo watermark has to be measured before a free spot can be
     * chosen.
     */
    public static void requestLegacyWatermarkRelocation(String watermarkName) {
        pendingWatermarkRelocation = watermarkName;
    }

    /**
     * Gives every HUD module without a saved position a tidy spot: a single column down the
     * left side that wraps into a second column when it runs out of screen height.
     */
    public static void ensureDefaults(List<Module> modules) {
        // Sizes are measured through the text renderer, which only exists once the client
        // has finished constructing; the HUD pass calls this again once it does.
        if (net.minecraft.client.MinecraftClient.getInstance().textRenderer == null) {
            return;
        }
        int screenHeight = Math.max(120, mcHeight());
        float x = MARGIN;
        float y = MARGIN;
        float columnWidth = 0.0F;

        for (Module module : modules) {
            if (!(module instanceof HudModule hud) || has(hud.getName())) {
                continue;
            }
            int height = hud.getHeight();
            if (y + height > screenHeight - MARGIN && y > MARGIN) {
                x += columnWidth + COLUMN_GAP;
                y = MARGIN;
                columnWidth = 0.0F;
            }
            set(hud.getName(), x, y);
            y += height + 4.0F;
            columnWidth = Math.max(columnWidth, hud.getWidth());
        }
        relocateLegacyWatermark(modules);

        // Only once: clamping every frame would drag growing dynamic-width elements
        // leftwards and never move them back when their text shrinks again.
        if (!clamped) {
            clampToScreen(modules);
            clamped = true;
        }
    }

    /**
     * Moves an untouched v2.1.2 watermark out of the top-left stack, where the old text
     * badge fitted in 17px but the new logo needs about 50px. Only the exact legacy default
     * (6,6) is touched; a watermark the player positioned themselves is left alone. The first
     * free corner wins, and if every corner is busy the original position is kept.
     */
    private static void relocateLegacyWatermark(List<Module> modules) {
        if (pendingWatermarkRelocation == null) {
            return;
        }
        String name = pendingWatermarkRelocation;
        pendingWatermarkRelocation = null;

        HudModule watermark = null;
        for (Module module : modules) {
            if (module instanceof HudModule hud && hud.getName().equals(name)) {
                watermark = hud;
                break;
            }
        }
        if (watermark == null || !has(name)) {
            return;
        }
        float[] position = get(name);
        if (Math.abs(position[0] - MARGIN) > 0.5F || Math.abs(position[1] - MARGIN) > 0.5F) {
            return;
        }

        int screenWidth = mcWidth();
        int screenHeight = mcHeight();
        float width = watermark.getWidth();
        float height = watermark.getHeight();
        float[][] candidates = {
                {screenWidth - width - MARGIN, MARGIN},
                {screenWidth - width - MARGIN, screenHeight - height - MARGIN},
                {MARGIN, screenHeight - height - MARGIN}
        };
        for (float[] candidate : candidates) {
            if (!overlapsAny(candidate[0], candidate[1], width, height, watermark, modules)) {
                set(name, candidate[0], candidate[1]);
                ConfigManager.requestSave();
                return;
            }
        }
    }

    private static boolean overlapsAny(float x, float y, float width, float height,
                                       HudModule ignored, List<Module> modules) {
        for (Module module : modules) {
            if (!(module instanceof HudModule other) || other == ignored || !has(other.getName())) {
                continue;
            }
            float[] position = get(other.getName());
            boolean horizontal = x < position[0] + other.getWidth() + 4.0F
                    && x + width + 4.0F > position[0];
            boolean vertical = y < position[1] + other.getHeight() + 4.0F
                    && y + height + 4.0F > position[1];
            if (horizontal && vertical) {
                return true;
            }
        }
        return false;
    }

    /**
     * Keeps saved positions reachable after a resolution or GUI-scale change: an element
     * that would sit partly off-screen is pulled back into view.
     */
    public static void clampToScreen(List<Module> modules) {
        if (net.minecraft.client.MinecraftClient.getInstance().textRenderer == null) {
            return;
        }
        int screenWidth = mcWidth();
        int screenHeight = mcHeight();
        for (Module module : modules) {
            if (!(module instanceof HudModule hud) || !has(hud.getName())) {
                continue;
            }
            float[] position = get(hud.getName());
            float maxX = Math.max(MARGIN, screenWidth - hud.getWidth() - MARGIN);
            float maxY = Math.max(MARGIN, screenHeight - hud.getHeight() - MARGIN);
            set(hud.getName(),
                    Math.max(MARGIN, Math.min(maxX, position[0])),
                    Math.max(MARGIN, Math.min(maxY, position[1])));
        }
    }

    private static int mcHeight() {
        return net.minecraft.client.MinecraftClient.getInstance().getWindow().getScaledHeight();
    }

    private static int mcWidth() {
        return net.minecraft.client.MinecraftClient.getInstance().getWindow().getScaledWidth();
    }
}

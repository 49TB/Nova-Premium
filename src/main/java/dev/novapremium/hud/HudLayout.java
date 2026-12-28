package dev.novapremium.hud;

import dev.novapremium.config.ConfigManager;
import dev.novapremium.module.Module;

import dev.novapremium.NovaPremiumClient;
import java.util.ArrayList;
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
    /** Top of the free area below the HUD editor instruction bar. */
    private static final float GRID_TOP = 62.0F;
    private static final float ITEM_GAP = 4.0F;
    /** Cascade order of the compact information pills in the left and right columns. */
    private static final String[] INFO_COLUMNS = {
            "FPS", "CPS", "Coordinates", "Ping", "Speed", "Time", "Direction", "Memory",
            "Entity Count", "Player Status", "PvP Supplies", "Totem Pop Counter",
            "Item Cooldowns", "Armor Durability", "TargetHUD", "Toggle Sneak",
            "Mace Smash Indicator"
    };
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
        if (POSITIONS.isEmpty()) {
            boolean anyHud = false;
            for (Module module : modules) {
                if (module instanceof HudModule) {
                    anyHud = true;
                    break;
                }
            }
            if (anyHud) {
                resetToCleanGrid(mcWidth(), mcHeight());
            }
        } else {
            int screenHeight = Math.max(120, mcHeight());
            float x = MARGIN;
            float y = GRID_TOP;
            for (Module module : modules) {
                if (!(module instanceof HudModule hud) || has(hud.getName())) {
                    continue;
                }
                // New modules are stacked below the top instruction bar with a clear gap.
                while (y + hud.getHeight() > screenHeight - MARGIN && y > GRID_TOP) {
                    x += Math.max(80.0F, hud.getWidth()) + COLUMN_GAP;
                    y = GRID_TOP;
                }
                set(hud.getName(), x, y);
                y += hud.getHeight() + ITEM_GAP;
            }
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
     * Resets every HUD element to a clean, non-overlapping grid:
     * <ul>
     *     <li>Watermark anchored top-left and ArrayList top-right;</li>
     *     <li>Keystrokes bottom-left and Combat Indicator bottom-right;</li>
     *     <li>Armor Status just left of / above the vanilla hotbar;</li>
     *     <li>all info pills cascading down the left and right columns below the top
     *     instruction bar, stepping around the anchored widgets.</li>
     * </ul>
     * The result is saved by the caller (HUD editor Reset button) or by the config manager
     * when defaults are first created.
     */
    public static void resetToCleanGrid(int screenWidth, int screenHeight) {
        POSITIONS.clear();
        clamped = true;
        pendingWatermarkRelocation = null;
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        if (client == null || client.textRenderer == null) {
            return;
        }
        int sw = Math.max(180, screenWidth);
        int sh = Math.max(140, screenHeight);

        List<HudModule> huds = new ArrayList<>();
        if (NovaPremiumClient.getModuleManager() != null) {
            for (Module module : NovaPremiumClient.getModuleManager().getModules()) {
                if (module instanceof HudModule hud) {
                    huds.add(hud);
                }
            }
        }
        Map<String, HudModule> byName = new HashMap<>();
        for (HudModule hud : huds) {
            byName.put(hud.getName(), hud);
        }
        List<float[]> occupied = new ArrayList<>();

        // 1. Corner anchors.
        placeAnchor(byName.get("Watermark"), MARGIN, MARGIN, sw, sh, occupied);
        anchorRight(byName.get("ArrayList"), MARGIN, sw, sh, occupied);
        anchorBottomLeft(byName.get("Keystrokes"), sw, sh, occupied);
        anchorBottomRight(byName.get("Combat Indicator"), sw, sh, occupied);

        // 2. Armor Status sits just above-left of the vanilla hotbar.
        HudModule armor = byName.get("Armor Status");
        if (armor != null) {
            float width = Math.min(armor.getWidth(), sw - MARGIN * 2.0F);
            float height = armor.getHeight();
            float x = Math.round(sw / 2.0F - 91.0F - width - 8.0F);
            float y = sh - height - MARGIN - 22.0F;
            x = Math.max(MARGIN, Math.min(sw - width - MARGIN, x));
            y = Math.max(GRID_TOP, Math.min(sh - height - MARGIN, y));
            // On narrow windows, try right of Keystrokes or above it instead of stalling.
            if (collides(x, y, width, height, occupied)) {
                float[] ks = POSITIONS.get("Keystrokes");
                HudModule keystrokes = byName.get("Keystrokes");
                float[][] candidates = new float[3][];
                int count = 0;
                if (ks != null && keystrokes != null) {
                    float ksRight = ks[0] + Math.min(keystrokes.getWidth(), sw) + ITEM_GAP;
                    float ksTop = ks[1] - height - ITEM_GAP;
                    candidates[count++] = new float[]{ksRight, y};
                    candidates[count++] = new float[]{ksRight, Math.max(GRID_TOP, ksTop)};
                    candidates[count++] = new float[]{x, Math.max(GRID_TOP, ksTop)};
                }
                for (int index = 0; index < count; index++) {
                    float candidateX = Math.max(MARGIN,
                            Math.min(sw - width - MARGIN, candidates[index][0]));
                    float candidateY = Math.max(MARGIN,
                            Math.min(sh - height - MARGIN, candidates[index][1]));
                    if (!collides(candidateX, candidateY, width, height, occupied)) {
                        x = candidateX;
                        y = candidateY;
                        break;
                    }
                }
            }
            set(armor.getName(), x, y);
            occupied.add(new float[]{x, y, x + width, y + height});
        }

        // 3. Cascade info pills down the two columns; each pill goes to the column whose
        // cursor is higher so the columns stay balanced and never overlap anchored widgets.
        float leftY = GRID_TOP;
        float rightY = GRID_TOP;
        List<String> order = new ArrayList<>(List.of(INFO_COLUMNS));
        for (HudModule hud : huds) {
            if (!byName.containsKey(hud.getName()) || order.contains(hud.getName())) {
                continue;
            }
            order.add(hud.getName());
        }
        for (String name : order) {
            HudModule hud = byName.get(name);
            if (hud == null || has(name)) {
                continue;
            }
            float width = Math.min(hud.getWidth(), sw - MARGIN * 2.0F);
            float height = hud.getHeight();
            boolean preferLeft = leftY <= rightY;
            float x = preferLeft ? MARGIN : sw - width - MARGIN;
            float y = resolveColumnY(x, width, preferLeft ? leftY : rightY, height, sh, occupied);
            if (y + height > sh - MARGIN) {
                boolean otherLeft = !preferLeft;
                float otherX = otherLeft ? MARGIN : sw - width - MARGIN;
                float otherY = resolveColumnY(otherX, width,
                        otherLeft ? leftY : rightY, height, sh, occupied);
                if (otherY + height <= sh - MARGIN) {
                    preferLeft = otherLeft;
                    x = otherX;
                    y = otherY;
                } else {
                    y = Math.max(MARGIN, sh - height - MARGIN);
                }
            }
            set(name, x, y);
            occupied.add(new float[]{x, y, x + width, y + height});
            if (preferLeft) {
                leftY = y + height + ITEM_GAP;
            } else {
                rightY = y + height + ITEM_GAP;
            }
        }
        // Persist the freshly generated grid (first-run defaults and editor Reset).
        ConfigManager.requestSave();
    }

    private static void placeAnchor(HudModule hud, float x, float y, int sw, int sh,
                                    List<float[]> occupied) {
        if (hud == null) {
            return;
        }
        float width = Math.min(hud.getWidth(), sw - MARGIN * 2.0F);
        float height = hud.getHeight();
        x = Math.max(MARGIN, Math.min(sw - width - MARGIN, x));
        y = Math.max(MARGIN, Math.min(sh - height - MARGIN, y));
        set(hud.getName(), x, y);
        occupied.add(new float[]{x, y, x + width, y + height});
    }

    private static void anchorRight(HudModule hud, float top, int sw, int sh,
                                    List<float[]> occupied) {
        if (hud == null) {
            return;
        }
        float width = Math.min(hud.getWidth(), sw - MARGIN * 2.0F);
        placeAnchor(hud, sw - width - MARGIN, top, sw, sh, occupied);
    }

    private static void anchorBottomLeft(HudModule hud, int sw, int sh,
                                         List<float[]> occupied) {
        if (hud == null) {
            return;
        }
        placeAnchor(hud, MARGIN, sh - hud.getHeight() - MARGIN, sw, sh, occupied);
    }

    private static void anchorBottomRight(HudModule hud, int sw, int sh,
                                          List<float[]> occupied) {
        if (hud == null) {
            return;
        }
        float width = Math.min(hud.getWidth(), sw - MARGIN * 2.0F);
        placeAnchor(hud, sw - width - MARGIN, sh - hud.getHeight() - MARGIN, sw, sh,
                occupied);
    }

    /** Drops {@code startY} until the box no longer intersects any occupied rectangle. */
    private static float resolveColumnY(float x, float width, float startY, float height,
                                        int sh, List<float[]> occupied) {
        float y = startY;
        for (int guard = 0; guard < 64; guard++) {
            float pushTo = Float.NaN;
            for (float[] rect : occupied) {
                if (x < rect[2] + ITEM_GAP && x + width + ITEM_GAP > rect[0]
                        && y < rect[3] + ITEM_GAP && y + height + ITEM_GAP > rect[1]) {
                    pushTo = Math.max(pushTo, rect[3] + ITEM_GAP);
                }
            }
            if (Float.isNaN(pushTo)) {
                return y;
            }
            y = pushTo;
            if (y + height > sh - MARGIN) {
                return y;
            }
        }
        return y;
    }

    private static boolean collides(float x, float y, float width, float height,
                                    List<float[]> occupied) {
        for (float[] rect : occupied) {
            if (x < rect[2] + ITEM_GAP && x + width + ITEM_GAP > rect[0]
                    && y < rect[3] + ITEM_GAP && y + height + ITEM_GAP > rect[1]) {
                return true;
            }
        }
        return false;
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

package dev.novapremium.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.novapremium.NovaPremiumClient;
import dev.novapremium.hud.HudLayout;
import dev.novapremium.hud.HudModule;
import dev.novapremium.module.Module;
import dev.novapremium.module.ModuleManager;
import dev.novapremium.module.modules.ThemeModule;
import dev.novapremium.module.modules.WatermarkModule;
import dev.novapremium.module.setting.Setting;
import dev.novapremium.util.KeyNames;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * JSON persistence for Nova Premium.
 * <p>
 * Everything the player can change is stored in {@code config/nova-premium.json}: per module its
 * enabled state, keybind and settings (booleans, sliders, modes and colours) plus the HUD
 * element positions. Saves are written whenever a value changes, with a one-tick
 * coalescing path for slider drags so dragging never hammers the disk.
 * <p>
 * Reading is defensive: a missing file keeps the defaults, and a corrupt or partially
 * invalid file is logged and skipped value by value, so settings added in a future version
 * fall back to their declared defaults instead of crashing.
 */
public final class ConfigManager {
    private static final int FORMAT_VERSION = 4;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static ModuleManager modules;
    private static boolean loading;
    private static boolean pendingSave;

    private ConfigManager() {
    }

    /** Reads the config file and applies it to the already registered modules. */
    public static void load(ModuleManager manager) {
        modules = manager;

        Path path = path();
        if (!Files.exists(path)) {
            return;
        }

        loading = true;
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                NovaPremiumClient.LOGGER.warn("Nova Premium config is not a JSON object, keeping defaults");
                return;
            }
            JsonObject root = parsed.getAsJsonObject();

            JsonObject moduleData = getObject(root, "modules");
            if (moduleData != null) {
                for (Module module : manager.getModules()) {
                    JsonElement element = moduleData.get(module.getName());
                    if (element == null || !element.isJsonObject()) {
                        continue;
                    }
                    JsonObject entry = element.getAsJsonObject();
                    applyKeybind(module, entry);
                    applySettings(module, entry);
                    // Applied last so lifecycle hooks see the restored settings.
                    applyEnabled(module, entry);
                }
            }

            applyHud(root);

            // Modules whose settings depend on each other reconcile once, after every value
            // is in place. The loading flag is still set, so observers stay quiet.
            for (Module module : manager.getModules()) {
                module.onConfigLoaded();
            }

            // v2.2 replaces the 17px text watermark with a much taller logo. Configs from
            // before that keep the old anchor, so a still-untouched watermark is moved to a
            // free corner once the renderer can measure the new element (see HudLayout).
            int format = readFormat(root);
            if (format < 3) {
                WatermarkModule watermark = manager.get(WatermarkModule.class);
                if (watermark != null) {
                    HudLayout.requestLegacyWatermarkRelocation(watermark.getName());
                }
            }

            HudLayout.clampToScreen(manager.getModules());
        } catch (Exception exception) {
            NovaPremiumClient.LOGGER.warn("Could not read the Nova Premium config, keeping defaults", exception);
        } finally {
            loading = false;
            pendingSave = false;
        }
    }

    /** Writes the whole config immediately. */
    public static void save() {
        if (loading || modules == null) {
            return;
        }
        pendingSave = false;

        JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT_VERSION);

        JsonObject moduleData = new JsonObject();
        for (Module module : modules.getModules()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("enabled", module.isEnabled());
            entry.addProperty("keybind", module.getKeybind());

            JsonObject settings = new JsonObject();
            for (Setting setting : module.getSettings()) {
                settings.add(setting.getName(), setting.toJson());
            }
            entry.add("settings", settings);

            moduleData.add(module.getName(), entry);
        }
        root.add("modules", moduleData);

        JsonObject hud = new JsonObject();
        for (Module module : modules.getModules()) {
            if (!(module instanceof HudModule element) || !HudLayout.has(element.getName())) {
                continue;
            }
            float[] position = HudLayout.get(element.getName());
            JsonObject entry = new JsonObject();
            entry.addProperty("x", position[0]);
            entry.addProperty("y", position[1]);
            hud.add(element.getName(), entry);
        }
        root.add("hud", hud);

        Path path = path();
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            NovaPremiumClient.LOGGER.warn("Could not save the Nova Premium config to {}", path, exception);
        }
    }

    /** Whether a config file is currently being applied; observers must stay quiet then. */
    public static boolean isLoading() {
        return loading;
    }

    /** Marks the config dirty; it is flushed once on the next client tick. */
    public static void requestSave() {
        if (loading) {
            return;
        }
        pendingSave = true;
    }

    /** Writes a pending save, called once per client tick. */
    public static void flush() {
        if (pendingSave) {
            save();
        }
    }

    private static void applyKeybind(Module module, JsonObject entry) {
        JsonElement element = entry.get("keybind");
        if (element == null || !element.isJsonPrimitive()) {
            return;
        }
        try {
            int key = element.getAsInt();
            module.setKeybind(key < 0 ? KeyNames.NONE : key);
        } catch (RuntimeException exception) {
            NovaPremiumClient.LOGGER.warn("Ignoring invalid keybind for module {}", module.getName());
        }
    }

    private static void applySettings(Module module, JsonObject entry) {
        JsonElement element = entry.get("settings");
        if (element == null || !element.isJsonObject()) {
            return;
        }
        JsonObject settings = element.getAsJsonObject();
        if (module instanceof ThemeModule) {
            // Older configs stored the theme as Primary/Secondary/Gradient and used the old
            // preset names. Rewrite those keys in memory so the current settings load them.
            migrateThemeSettings(settings);
        }
        for (Setting setting : module.getSettings()) {
            JsonElement value = settings.get(setting.getName());
            if (value == null) {
                continue;
            }
            try {
                setting.fromJson(value);
            } catch (RuntimeException exception) {
                NovaPremiumClient.LOGGER.warn("Ignoring invalid value for setting '{}' of module {}",
                        setting.getName(), module.getName());
            }
        }
    }

    /**
     * Maps the pre-wallpaper theme keys onto the current Theme settings: {@code Primary} and
     * {@code Secondary} become {@code Primary Color} and {@code Secondary Color}, the old
     * {@code Gradient} switch becomes an {@code Accent Flow} mode, and the retired preset
     * names are translated to their new equivalents.
     */
    private static void migrateThemeSettings(JsonObject settings) {
        copyIfMissing(settings, "Primary", "Primary Color");
        copyIfMissing(settings, "Secondary", "Secondary Color");
        if (!settings.has("Accent Flow") && settings.has("Gradient")) {
            JsonElement gradient = settings.get("Gradient");
            boolean on = gradient != null && gradient.isJsonPrimitive()
                    && gradient.getAsJsonPrimitive().isBoolean() && gradient.getAsBoolean();
            settings.add("Accent Flow", new JsonPrimitive(on ? "Gradient" : "Static"));
        }
        JsonElement preset = settings.get("Preset");
        if (preset != null && preset.isJsonPrimitive() && preset.getAsJsonPrimitive().isString()) {
            String legacy = preset.getAsString();
            String mapped = mapLegacyPreset(legacy);
            if (!mapped.equals(legacy)) {
                settings.add("Preset", new JsonPrimitive(mapped));
            }
        }
    }

    private static void copyIfMissing(JsonObject settings, String from, String to) {
        if (!settings.has(to) && settings.has(from)) {
            settings.add(to, settings.get(from));
        }
    }

    private static String mapLegacyPreset(String name) {
        return switch (name) {
            case "Cyber Cyan" -> "Cyber Carbon";
            case "Midnight Purple" -> "Amethyst Void";
            case "Crimson Red" -> "Crimson Eclipse";
            case "Emerald" -> "Emerald Venom";
            case "Monochrome" -> "Phantom Noir";
            default -> name;
        };
    }

    private static void applyEnabled(Module module, JsonObject entry) {
        JsonElement element = entry.get("enabled");
        if (element == null || !element.isJsonPrimitive()) {
            return;
        }
        try {
            module.setEnabled(element.getAsBoolean());
        } catch (RuntimeException exception) {
            NovaPremiumClient.LOGGER.warn("Ignoring invalid enabled state for module {}", module.getName());
        }
    }

    private static void applyHud(JsonObject root) {
        JsonObject hud = getObject(root, "hud");
        if (hud == null) {
            return;
        }
        for (Module module : modules.getModules()) {
            if (!(module instanceof HudModule element)) {
                continue;
            }
            JsonElement value = hud.get(element.getName());
            if (value == null || !value.isJsonObject()) {
                continue;
            }
            JsonObject position = value.getAsJsonObject();
            if (!position.has("x") || !position.has("y")) {
                continue;
            }
            try {
                HudLayout.set(element.getName(), position.get("x").getAsFloat(), position.get("y").getAsFloat());
            } catch (RuntimeException exception) {
                NovaPremiumClient.LOGGER.warn("Ignoring invalid HUD position for {}", element.getName());
            }
        }
    }

    private static int readFormat(JsonObject root) {
        JsonElement element = root.get("format");
        if (element == null || !element.isJsonPrimitive()) {
            return 0;
        }
        try {
            return element.getAsInt();
        } catch (RuntimeException exception) {
            return 0;
        }
    }

    private static JsonObject getObject(JsonObject parent, String name) {
        JsonElement element = parent.get(name);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("nova-premium.json");
    }
}

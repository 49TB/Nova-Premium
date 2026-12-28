package dev.novapremium.module;

import dev.novapremium.module.modules.ArrayListModule;
import dev.novapremium.module.modules.ArmorDurabilityHudModule;
import dev.novapremium.module.modules.AutoJumpModule;
import dev.novapremium.module.modules.AutoMinerModule;
import dev.novapremium.module.modules.AutoSprintModule;
import dev.novapremium.module.modules.AutoWalkModule;
import dev.novapremium.module.modules.BeforeNameIconModule;
import dev.novapremium.module.modules.BiomeBlendModule;
import dev.novapremium.module.modules.ClickGuiModule;
import dev.novapremium.module.modules.CombatIndicatorModule;
import dev.novapremium.module.modules.CrosshairModule;
import dev.novapremium.module.modules.GlintSpeedModule;
import dev.novapremium.module.modules.ShowOwnNametagModule;
import dev.novapremium.module.modules.SimulationDistanceModule;
import dev.novapremium.module.modules.ThemeModule;
import dev.novapremium.module.modules.ViewDistanceModule;
import dev.novapremium.module.modules.EntityDistanceModule;
import dev.novapremium.module.modules.FullbrightModule;
import dev.novapremium.module.modules.GearHighlightModule;
import dev.novapremium.module.modules.InfoHudModules;
import dev.novapremium.module.modules.ItemCooldownHudModule;
import dev.novapremium.module.modules.MaceSmashIndicatorModule;
import dev.novapremium.module.modules.NoJumpDelayModule;
import dev.novapremium.module.modules.ParticlesModule;
import dev.novapremium.module.modules.PvpSuppliesModule;
import dev.novapremium.module.modules.SprintResetHelperModule;
import dev.novapremium.module.modules.TargetHudModule;
import dev.novapremium.module.modules.ToggleSneakModule;
import dev.novapremium.module.modules.TotemPopCounterModule;
import dev.novapremium.module.modules.TrajectoryPredictorModule;
import dev.novapremium.module.modules.WatermarkModule;
import dev.novapremium.module.modules.ZoomModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Holds every Nova Premium module and dispatches lifecycle events to them. */
public final class ModuleManager {
    private final List<Module> modules = new ArrayList<>();
    private final Map<Category, List<Module>> byCategory = new EnumMap<>(Category.class);

    public ModuleManager() {
        for (Category category : Category.values()) {
            this.byCategory.put(category, new ArrayList<>());
        }

        // Combat (1.21 PvP HUD suite)
        register(new GearHighlightModule());
        register(new TargetHudModule());
        register(new CombatIndicatorModule());
        register(new TotemPopCounterModule());
        register(new MaceSmashIndicatorModule());

        // Movement (1.21 PvP movement pack)
        register(new ToggleSneakModule());
        register(new NoJumpDelayModule());
        register(new SprintResetHelperModule());

        // Overlay
        register(new WatermarkModule());
        register(new ArrayListModule());
        register(new PvpSuppliesModule());
        register(new ItemCooldownHudModule());
        register(new ArmorDurabilityHudModule());
        register(new InfoHudModules.Fps());
        register(new InfoHudModules.Cps());
        register(new InfoHudModules.Coordinates());
        register(new InfoHudModules.Keystrokes());
        register(new InfoHudModules.Armor());
        register(new InfoHudModules.Ping());
        register(new InfoHudModules.Speed());
        register(new InfoHudModules.Time());
        register(new InfoHudModules.DirectionDisplay());
        register(new InfoHudModules.Memory());
        register(new InfoHudModules.Entities());
        register(new InfoHudModules.Status());

        // Visual
        register(new FullbrightModule());
        register(new ZoomModule());
        register(new CrosshairModule());
        register(new TrajectoryPredictorModule());
        register(new GlintSpeedModule());
        register(new ShowOwnNametagModule());

        // Utility
        register(new AutoMinerModule());
        register(new AutoWalkModule());
        register(new AutoJumpModule());
        register(new AutoSprintModule());

        // Performance
        register(new EntityDistanceModule());
        register(new ParticlesModule());
        register(new ViewDistanceModule());
        register(new SimulationDistanceModule());
        register(new BiomeBlendModule());

        // Cosmetics
        register(new BeforeNameIconModule());

        // Client
        register(new ThemeModule());
        register(new ClickGuiModule());
    }

    private void register(Module module) {
        this.modules.add(module);
        this.byCategory.get(module.getCategory()).add(module);
    }

    public List<Module> getModules() {
        return Collections.unmodifiableList(this.modules);
    }

    public List<Module> getModules(Category category) {
        return Collections.unmodifiableList(this.byCategory.get(category));
    }

    /** Returns the module of the given type, or {@code null} if it is not registered. */
    public <T extends Module> T get(Class<T> type) {
        for (Module module : this.modules) {
            if (type.isInstance(module)) {
                return type.cast(module);
            }
        }
        return null;
    }

    public void onTick() {
        for (Module module : this.modules) {
            if (module.isEnabled()) {
                module.onTick();
            }
        }
    }

    /**
     * Feeds the press and release edges of every universal keybind into its module.
     * <p>
     * Only edges count, and only while no screen is open, so holding a key or typing in chat
     * never flips a module repeatedly. A module decides what an edge means: a normal toggle, a
     * hold-mode activation that lasts exactly as long as the key is down, or, for the ClickGUI
     * module, opening the screen.
     */
    public void handleKeybinds(MinecraftClient client) {
        boolean inGame = client.currentScreen == null;
        for (Module module : this.modules) {
            int key = module.getKeybind();
            boolean down = inGame
                    && key != GLFW.GLFW_KEY_UNKNOWN
                    && InputUtil.isKeyPressed(client.getWindow(), key);
            boolean wasDown = module.wasBoundKeyDown();
            if (down && !wasDown) {
                module.onKeybindPressed();
            } else if (!down && wasDown) {
                module.onKeybindReleased();
            }
            module.setBoundKeyDown(down);
        }
    }

    /**
     * Delivers a GLFW key-up edge, so a hold-mode module stops the moment its key is released
     * instead of waiting for the next tick's poll.
     */
    public void handleKeyReleased(int key) {
        for (Module module : this.modules) {
            if (module.getKeybind() == key && module.wasBoundKeyDown()) {
                module.onKeybindReleased();
                module.setBoundKeyDown(false);
            }
        }
    }

    /** Clears "Press a key..." listening mode, used when the ClickGUI is not open. */
    public void clearKeybindListening() {
        for (Module module : this.modules) {
            if (module.isListeningForBind()) {
                module.setListeningForBind(false);
            }
        }
    }

    public void onRenderHud(DrawContext context) {
        // Menus own the screen: the HUD is hidden behind every open screen so its panels and
        // modals are never crowded by FPS counters, keystrokes or the watermark. HudEditorScreen
        // is no exception here because it paints every element itself at its real position.
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.currentScreen != null) {
            return;
        }
        // Capture and blur Minecraft's main colour buffer once for this frame so SDF HUD
        // plates refract the real world behind them.
        dev.novapremium.util.BackdropBlurRenderer.captureBackdrop();
        // Lazy default placement: guarantees every HUD element has a position before it is
        // drawn, even if the client was not ready when the config was loaded.
        dev.novapremium.hud.HudLayout.ensureDefaults(this.modules);
        for (Module module : this.modules) {
            if (module.isEnabled()) {
                module.onRenderHud(context);
            }
        }
    }

    public void onDisconnect() {
        dev.novapremium.util.ShieldStunTracker.reset();
        for (Module module : this.modules) {
            module.onDisconnect();
        }
    }
}

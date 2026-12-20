package dev.novapremium.module;

import dev.novapremium.config.ConfigManager;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.Setting;
import dev.novapremium.util.KeyNames;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Base class for every Nova Premium module.
 * <p>
 * Every module automatically owns a universal keybind (bound through the ClickGUI) and
 * may declare any number of {@link Setting settings} that are rendered in its inline
 * configuration panel.
 */
public abstract class Module {
    protected static final MinecraftClient mc = MinecraftClient.getInstance();

    private final String name;
    private final Category category;
    private final String description;
    private final List<Setting> settings = new ArrayList<>();

    private boolean enabled;
    private int keybind = KeyNames.NONE;
    private boolean listeningForBind;
    private boolean boundKeyDown;
    /**
     * Universal hold mode: with this on, the bound key keeps the module active only while it is
     * held down instead of flipping it once per press.
     */
    private final BooleanSetting toggleOnRelease =
            addSetting(new BooleanSetting("Toggle on Bind Release", false));

    protected Module(String name, Category category, String description) {
        this(name, category, description, false);
    }

    protected Module(String name, Category category, String description, boolean enabledByDefault) {
        this.name = name;
        this.category = category;
        this.description = description;
        this.enabled = enabledByDefault;
    }

    /** Registers a setting so the ClickGUI can render and edit it. */
    protected <T extends Setting> T addSetting(T setting) {
        this.settings.add(setting);
        return setting;
    }

    public String getName() {
        return this.name;
    }

    public Category getCategory() {
        return this.category;
    }

    public String getDescription() {
        return this.description;
    }

    public List<Setting> getSettings() {
        return Collections.unmodifiableList(this.settings);
    }

    public boolean isEnabled() {
        return this.enabled;
    }

    public void toggle() {
        setEnabled(!this.enabled);
    }

    public void setEnabled(boolean enabled) {
        if (this.enabled == enabled) {
            return;
        }
        this.enabled = enabled;
        if (enabled) {
            onEnable();
        } else {
            onDisable();
        }
        ConfigManager.save();
    }

    /* --------------------------------------------------------------- keybind */

    public int getKeybind() {
        return this.keybind;
    }

    public void setKeybind(int keybind) {
        if (this.keybind == keybind) {
            return;
        }
        this.keybind = keybind;
        ConfigManager.save();
    }

    public String getKeybindName() {
        return KeyNames.getName(this.keybind);
    }

    public boolean isListeningForBind() {
        return this.listeningForBind;
    }

    public void setListeningForBind(boolean listening) {
        this.listeningForBind = listening;
    }

    /** Previous tick's physical state of the bound key, used for press-edge detection. */
    public boolean wasBoundKeyDown() {
        return this.boundKeyDown;
    }

    public void setBoundKeyDown(boolean down) {
        this.boundKeyDown = down;
    }

    /** The universal hold-mode option, rendered with every toggleable module's settings. */
    public BooleanSetting toggleOnReleaseSetting() {
        return this.toggleOnRelease;
    }

    /**
     * Called on the press edge of the bound key. A toggleable module either flips once or,
     * in hold mode, switches on until the key comes back up; configuration modules override
     * this with their own action, such as the ClickGUI module opening the screen.
     */
    public void onKeybindPressed() {
        if (!isToggleable()) {
            return;
        }
        if (this.toggleOnRelease.getValue()) {
            setEnabled(true);
        } else {
            toggle();
        }
    }

    /** Called on the release edge of the bound key, which ends a hold-mode activation. */
    public void onKeybindReleased() {
        if (isToggleable() && this.toggleOnRelease.getValue() && isEnabled()) {
            setEnabled(false);
        }
    }

    /* -------------------------------------------------------------- lifecycle */

    /** Called when the module is switched on. */
    public void onEnable() {
    }

    /** Called when the module is switched off. Must undo anything the module started. */
    public void onDisable() {
    }

    /** Called once per client tick while the module is enabled. */
    public void onTick() {
    }

    /** Called every frame from the HUD element registered with HudElementRegistry while enabled. */
    public void onRenderHud(DrawContext context) {
    }

    /** Called when the client disconnects from a world, so nothing leaks between sessions. */
    public void onDisconnect() {
    }

    /**
     * Called once after {@code ConfigManager} has applied the saved file, so a module can
     * reconcile settings that depend on each other without running during construction.
     */
    public void onConfigLoaded() {
    }

    /**
     * Whether the module appears in the HUD ArrayList. Client configuration modules such as
     * Theme are not gameplay features, so listing them there would just add noise.
     */
    public boolean isHudListed() {
        return true;
    }

    /**
     * Whether a card click may switch the module on or off. Always-on configuration modules
     * return false so the ClickGUI opens their settings instead of a no-op toggle.
     */
    public boolean isToggleable() {
        return true;
    }
}

package dev.novapremium.module.modules;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import org.lwjgl.glfw.GLFW;

/**
 * The ClickGUI hotkey as a first-class {@code Client} module.
 * <p>
 * The key lives on the module's universal keybind, so it is saved in {@code nova-premium.json} with
 * every other bind and rebound from the same panel instead of the vanilla controls screen:
 * open this module's settings and click the keybind chip. Right Shift is the default.
 * <p>
 * Pressing the bind never toggles anything here: {@link #onKeybindPressed()} opens (or closes)
 * the GUI, and the card opens these settings rather than pretending to be a feature switch.
 */
public final class ClickGuiModule extends Module {
    public ClickGuiModule() {
        super("ClickGUI", Category.CLIENT,
                "Opens the Nova Premium ClickGUI. Click the keybind chip below to rebind it; the key is saved in nova-premium.json.",
                false);
        setKeybind(GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    @Override
    public void onKeybindPressed() {
        NovaPremiumClient.openClickGui();
    }

    /** A card click opens the keybind panel instead of a meaningless on/off toggle. */
    @Override
    public boolean isToggleable() {
        return false;
    }

    @Override
    public boolean isHudListed() {
        return false;
    }
}

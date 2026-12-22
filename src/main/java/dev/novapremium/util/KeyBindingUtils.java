package dev.novapremium.util;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.StickyKeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFW;

/**
 * Small helpers for the movement modules that briefly hold or release a vanilla key
 * binding. Everything stays on the client input layer, so no custom packets are sent.
 */
public final class KeyBindingUtils {
    private KeyBindingUtils() {
    }

    /**
     * Sets a key binding's pressed flag to {@code desired}. {@link StickyKeyBinding} (used by
     * the vanilla Toggle Sneak and Toggle Sprint options) flips its state when
     * {@code setPressed(true)} is called while toggling is on, so this helper handles both
     * plain and sticky bindings without turning a repeated hold into a toggle loop.
     */
    public static void forcePressed(KeyBinding key, boolean desired) {
        if (key == null || key.isPressed() == desired) {
            return;
        }
        if (key instanceof StickyKeyBinding) {
            key.setPressed(true);
            if (!desired && key.isPressed()) {
                key.setPressed(false);
            }
        } else {
            key.setPressed(desired);
        }
    }

    /** @return the key or mouse button bound to {@code binding}, or {@code null} when unbound */
    public static InputUtil.Key boundKey(KeyBinding binding) {
        if (binding == null || binding.isUnbound()) {
            return null;
        }
        return binding instanceof BoundKeyProvider provider ? provider.nova$getBoundKey() : null;
    }

    /** Whether the key or mouse button bound to {@code binding} is physically held right now. */
    public static boolean physicallyPressed(MinecraftClient client, KeyBinding binding) {
        if (client == null || client.getWindow() == null) {
            return false;
        }
        InputUtil.Key key = boundKey(binding);
        if (key == null) {
            return false;
        }
        Window window = client.getWindow();
        InputUtil.Type type = key.getCategory();
        if (type == InputUtil.Type.KEYSYM) {
            return InputUtil.isKeyPressed(window, key.getCode());
        }
        if (type == InputUtil.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window.getHandle(), key.getCode()) == GLFW.GLFW_PRESS;
        }
        if (type == InputUtil.Type.SCANCODE) {
            // GLFW polls physical keys by key code, so resolve the scancode once by scanning
            // the key-code range back to its scancode.
            long handle = window.getHandle();
            for (int keyCode = GLFW.GLFW_KEY_SPACE; keyCode <= GLFW.GLFW_KEY_LAST; keyCode++) {
                if (GLFW.glfwGetKeyScancode(keyCode) == key.getCode()) {
                    return GLFW.glfwGetKey(handle, keyCode) == GLFW.GLFW_PRESS;
                }
            }
        }
        return false;
    }
}

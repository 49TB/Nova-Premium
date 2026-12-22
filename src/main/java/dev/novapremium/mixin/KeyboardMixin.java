package dev.novapremium.mixin;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.module.modules.ToggleSneakModule;
import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Delivers the GLFW key-up edge to the module keybind handler and the sneak-key press edge
 * to Toggle Sneak.
 * <p>
 * Presses are polled once per tick, but a hold-mode module has to stop the instant its key comes
 * up rather than up to a tick later. {@code Keyboard.onKey} is the window's GLFW key callback and
 * reports every action for the game window, so the release is forwarded from there while the
 * per-tick poll keeps handling the press edge (and any release the window never saw, such as a
 * key held through a focus loss). The same callback forwards only real sneak-key presses
 * (never key repeats) to Toggle Sneak while no screen is open.
 */
@Mixin(Keyboard.class)
public abstract class KeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"))
    private void nova$onKey(long window, int action, KeyInput input, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null
                || window != client.getWindow().getHandle()) {
            return;
        }
        if (action == GLFW.GLFW_RELEASE) {
            NovaPremiumClient.releaseModuleBind(input.key());
            return;
        }
        if (action == GLFW.GLFW_PRESS) {
            ToggleSneakModule.onRawBindingPress(client, InputUtil.fromKeyCode(input));
        }
    }
}

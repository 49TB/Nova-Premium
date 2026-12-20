package dev.novapremium.mixin;

import dev.novapremium.NovaPremiumClient;
import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyInput;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Delivers the GLFW key-up edge to the module keybind handler.
 * <p>
 * Presses are polled once per tick, but a hold-mode module has to stop the instant its key comes
 * up rather than up to a tick later. {@code Keyboard.onKey} is the window's GLFW key callback and
 * reports every action for the game window, so the release is forwarded from there while the
 * per-tick poll keeps handling the press edge (and any release the window never saw, such as a
 * key held through a focus loss).
 */
@Mixin(Keyboard.class)
public abstract class KeyboardMixin {
    @Inject(method = "onKey", at = @At("HEAD"))
    private void nova$releaseModuleBinds(long window, int action, KeyInput input, CallbackInfo ci) {
        if (action != GLFW.GLFW_RELEASE) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.getWindow() != null
                && window == client.getWindow().getHandle()) {
            NovaPremiumClient.releaseModuleBind(input.key());
        }
    }
}

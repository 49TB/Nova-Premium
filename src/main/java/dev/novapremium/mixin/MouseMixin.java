package dev.novapremium.mixin;

import dev.novapremium.module.modules.ToggleSneakModule;
import dev.novapremium.util.ClickTracker;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Feeds every physical mouse press into {@link ClickTracker} at the GLFW callback itself.
 * <p>
 * This runs before Minecraft turns the press into a click, so two presses that happen in the
 * same tick (drag clicking, butterfly clicking) are both recorded. Polling
 * {@code attackKey.isPressed()} once per tick could only ever see one of them.
 * <p>
 * If the player bound the sneak key to a mouse button, the press edge is also forwarded to
 * Toggle Sneak while no screen is open.
 */
@Mixin(Mouse.class)
public abstract class MouseMixin {
    @Inject(method = "onMouseButton", at = @At("HEAD"))
    private void nova$trackRawClick(long window, MouseInput input, int action, CallbackInfo ci) {
        ClickTracker.onMouseButton(input.button(), action);
        if (action != GLFW.GLFW_PRESS) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null) {
            ToggleSneakModule.onRawBindingPress(client,
                    InputUtil.Type.MOUSE.createFromCode(input.button()));
        }
    }
}

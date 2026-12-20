package dev.novapremium.mixin;

import dev.novapremium.util.ClickTracker;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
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
 */
@Mixin(Mouse.class)
public abstract class MouseMixin {
    @Inject(method = "onMouseButton", at = @At("HEAD"))
    private void nova$trackRawClick(long window, MouseInput input, int action, CallbackInfo ci) {
        ClickTracker.onMouseButton(input.button(), action);
    }
}

package dev.novapremium.mixin;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.module.ModuleManager;
import dev.novapremium.module.modules.SprintResetHelperModule;
import dev.novapremium.module.modules.ToggleSneakModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lets the movement helpers adjust the vanilla key bindings right before the client reads
 * them for the tick. Toggle Sneak re-applies its virtual sneak hold here so releasing the
 * physical shift key never flickers the toggled sneak off and {@code Keep Sneak in Menus}
 * takes effect at once. Sprint Reset Helper enforces its W-tap reset ticks here so a fresh W
 * press or key repeat cannot skip a reset tick.
 */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void nova$applyMovementInputs(CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }
        ModuleManager manager = NovaPremiumClient.getModuleManager();
        if (manager == null) {
            return;
        }
        ToggleSneakModule sneak = manager.get(ToggleSneakModule.class);
        if (sneak != null) {
            sneak.applySneakState(client);
        }
        SprintResetHelperModule sprintReset = manager.get(SprintResetHelperModule.class);
        if (sprintReset != null) {
            sprintReset.applyKeyState(client);
        }
    }
}

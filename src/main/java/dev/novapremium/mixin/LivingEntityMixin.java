package dev.novapremium.mixin;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.module.ModuleManager;
import dev.novapremium.module.modules.NoJumpDelayModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Clears the vanilla jump cooldown for the local player while No Jump Delay is enabled.
 * <p>
 * {@code LivingEntity.tickMovement} decrements {@code jumpingCooldown} at the start and
 * checks it before a jump; resetting it at the tail leaves the player ready to jump on the
 * next tick. Only the client-side input debounce timer is touched - no extra packets are
 * sent and the server still sees ordinary vanilla jumps.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Shadow
    private int jumpingCooldown;

    @Inject(method = "tickMovement", at = @At("TAIL"))
    private void nova$resetJumpCooldown(CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || (Object) this != client.player) {
            return;
        }
        ModuleManager manager = NovaPremiumClient.getModuleManager();
        if (manager == null) {
            return;
        }
        NoJumpDelayModule module = manager.get(NoJumpDelayModule.class);
        if (module != null && module.shouldResetJumpCooldown((LivingEntity) (Object) this)) {
            this.jumpingCooldown = 0;
        }
    }
}

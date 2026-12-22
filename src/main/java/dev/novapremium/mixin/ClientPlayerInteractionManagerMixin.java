package dev.novapremium.mixin;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.module.ModuleManager;
import dev.novapremium.module.modules.CombatIndicatorModule;
import dev.novapremium.module.modules.SprintResetHelperModule;
import dev.novapremium.module.modules.TargetHudModule;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forwards every local player attack to the PvP modules: TargetHUD starts (or refreshes)
 * its combat card on the victim, the Combat Indicator starts a five second shield stun
 * countdown when an axe hit breaks a raised shield, and the Sprint Reset Helper schedules
 * its W-tap reset or crosshair cue on sprinting melee hits.
 */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void nova$onAttack(PlayerEntity player, Entity target, CallbackInfo ci) {
        ModuleManager manager = NovaPremiumClient.getModuleManager();
        if (manager == null) {
            return;
        }
        TargetHudModule targetHud = manager.get(TargetHudModule.class);
        if (targetHud != null) {
            targetHud.onAttack(player, target);
        }
        CombatIndicatorModule indicator = manager.get(CombatIndicatorModule.class);
        if (indicator != null) {
            indicator.onAttack(player, target);
        }
        SprintResetHelperModule sprintReset = manager.get(SprintResetHelperModule.class);
        if (sprintReset != null) {
            sprintReset.onAttack(player, target);
        }
    }
}

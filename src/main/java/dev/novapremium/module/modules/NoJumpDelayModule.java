package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.BooleanSetting;
import net.minecraft.entity.LivingEntity;

/**
 * Removes the vanilla ten-tick jump cooldown while jumping is held.
 * <p>
 * The cooldown is only the client-side input debounce inside {@code LivingEntity}; clearing
 * it when the local player is grounded lets a held jump key start the next jump on the
 * first possible tick (for stairs, head hitters and rapid mace climbs) with no extra or
 * modified packets. With {@code Only On Ground} on, the cooldown is left alone mid-air
 * and while gliding or swimming.
 */
public final class NoJumpDelayModule extends Module {
    private final BooleanSetting onlyOnGround = addSetting(new BooleanSetting("Only On Ground", true));

    public NoJumpDelayModule() {
        super("No Jump Delay", Category.MOVEMENT,
                "Removes the 10-tick vanilla jump cooldown so held jump hops again as soon as possible.");
    }

    /** Called from the {@code LivingEntity} mixin at the end of the local player's movement tick. */
    public boolean shouldResetJumpCooldown(LivingEntity entity) {
        if (!isEnabled() || mc.player == null || entity != mc.player) {
            return false;
        }
        if (!entity.isAlive() || entity.isSpectator()) {
            return false;
        }
        if (this.onlyOnGround.getValue()) {
            return entity.isOnGround() && !entity.isGliding();
        }
        return true;
    }
}

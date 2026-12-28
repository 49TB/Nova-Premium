package dev.novapremium.util;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.util.Util;

/**
 * Shared five-second enemy shield stun clock.
 * <p>
 * When the local player hits a blocking player with an axe, vanilla disables that shield
 * for five seconds. Both the Combat Indicator pill and the Item Cooldowns HUD read this one
 * clock, so they always show the same countdown and the timer keeps running even while one
 * of the two modules is switched off. The state resets on disconnect.
 */
public final class ShieldStunTracker {
    /** Vanilla axe shield disable duration, in seconds. */
    public static final float STUN_SECONDS = 5.0F;

    private static long enemyStunUntilMs;
    private static String enemyName = "";

    private ShieldStunTracker() {
    }

    /** Called from the attack hook when the local player strikes {@code attacked}. */
    public static void onAttack(PlayerEntity attacker, Entity attacked) {
        if (attacker == null || attacked == null) {
            return;
        }
        if (attacked instanceof PlayerEntity victim && victim.isBlocking()
                && attacker.getMainHandStack().getItem() instanceof AxeItem) {
            enemyStunUntilMs = Util.getMeasuringTimeMs() + Math.round(STUN_SECONDS * 1000.0F);
            enemyName = victim.getName().getString();
        }
    }

    /** Remaining enemy shield stun time in seconds at {@code nowMs}. */
    public static float enemyRemainingSeconds(long nowMs) {
        return Math.max(0.0F, (enemyStunUntilMs - nowMs) / 1000.0F);
    }

    /** Name of the last player whose shield was stunned, or an empty string. */
    public static String enemyName() {
        return enemyName;
    }

    /** Clears all stun state, called when the client leaves a world. */
    public static void reset() {
        enemyStunUntilMs = 0L;
        enemyName = "";
    }
}

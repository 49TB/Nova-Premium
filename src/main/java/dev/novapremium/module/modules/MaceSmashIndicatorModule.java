package dev.novapremium.module.modules;

import dev.novapremium.gui.HudEditorScreen;
import dev.novapremium.hud.HudModule;
import dev.novapremium.module.Category;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.SliderSetting;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.Theme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Util;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.MathHelper;

import java.util.Locale;

/**
 * Crosshair smash indicator for the Mace.
 * <p>
 * While you hold a Mace in mid-air past the 1.5 block smash threshold, the module mirrors
 * the vanilla bonus-damage curve (4x per block for the first three blocks, 2x per block up
 * to eight, then 1x per block) and combines it with your live attack cooldown damage. A
 * compact pill appears under the crosshair (or at its HUD position when
 * {@code Follow Crosshair} is off) once the predicted hit passes the high-damage threshold
 * or would kill the entity under your crosshair. Lethal hits pulse crimson with a
 * {@code LETHAL} chip; other heavy hits use the active theme accent and a {@code SMASH}
 * chip. The pill shows fall distance, predicted damage and the smash multiplier over a
 * regular hit.
 */
public final class MaceSmashIndicatorModule extends HudModule {
    private static final int CARD_WIDTH = 200;
    private static final int CARD_HEIGHT = 34;
    private static final float CORNER = 8.0F;
    private static final float SMASH_THRESHOLD = 1.5F;
    private static final float SAMPLE_FALL = 6.5F;
    private static final float SAMPLE_BASE_ATTRIBUTE = 6.0F;
    private static final float SAMPLE_TARGET_HEALTH = 16.0F;
    private static final int LETHAL_RGB = 0xFF3B4E;
    private static final float CROSSHAIR_OFFSET = 24.0F;

    private final SliderSetting highDamageThreshold =
            addSetting(new SliderSetting("High Damage Threshold", 4.0F, 40.0F, 14.0F, false, 0.5F));
    private final BooleanSetting lethalHighlight = addSetting(new BooleanSetting("Lethal Highlight", true));
    private final BooleanSetting followCrosshair = addSetting(new BooleanSetting("Follow Crosshair", true));

    private final ItemStack maceIcon = new ItemStack(Items.MACE);

    public MaceSmashIndicatorModule() {
        super("Mace Smash Indicator", Category.COMBAT,
                "Crosshair smash damage, fall distance and lethal warning for the Mace.", true);
    }

    /* --------------------------------------------------------------- layout */

    @Override
    protected void renderContent(DrawContext context, TextRenderer textRenderer, int x, int y) {
        // Custom-frame element: everything draws in renderCustom.
    }

    @Override
    protected boolean hasCustomFrame() {
        return true;
    }

    @Override
    protected int getContentWidth() {
        return CARD_WIDTH - PADDING * 2;
    }

    @Override
    protected int getContentHeight() {
        return CARD_HEIGHT - PADDING * 2;
    }

    private boolean editorMode() {
        return mc != null && mc.currentScreen instanceof HudEditorScreen;
    }

    /* --------------------------------------------------------------- render */

    @Override
    protected void renderCustom(DrawContext context, TextRenderer textRenderer, int x, int y) {
        boolean editor = editorMode();
        if (textRenderer == null || (mc.player == null && !editor)) {
            return;
        }
        State state = evaluate(editor);
        if (!state.visible) {
            return;
        }

        int drawX = x;
        int drawY = y;
        if (!editor && this.followCrosshair.getValue()) {
            int screenWidth = context.getScaledWindowWidth();
            int screenHeight = context.getScaledWindowHeight();
            drawX = Math.round(screenWidth / 2.0F - CARD_WIDTH / 2.0F);
            drawY = Math.round(Math.min(screenHeight - CARD_HEIGHT - 6.0F,
                    screenHeight / 2.0F + CROSSHAIR_OFFSET));
            drawX = Math.max(4, Math.min(screenWidth - CARD_WIDTH - 4, drawX));
            drawY = Math.max(4, drawY);
        }

        int top = drawY;
        if (isLabelShown()) {
            RenderUtils.text(context, textRenderer, label(), drawX + 9.0F, drawY + 4.0F, getTextColor(), false);
            top += LINE + 2;
        }
        drawCard(context, textRenderer, drawX, top, state);
    }

    private void drawCard(DrawContext context, TextRenderer textRenderer, int x, int y, State state) {
        long now = Util.getMeasuringTimeMs();
        float pulse = 0.5F + 0.5F * (float) Math.sin(now / 170.0D);
        int accent = ColorUtils.rgb(Theme.primary());
        int lethalColor = ColorUtils.lerp(0xFFFF8A95, 0xFFFF3B4E, pulse);
        boolean lethal = state.lethal;
        int highlight = lethal ? lethalColor : accent;
        int highlightRgb = highlight & 0xFFFFFF;

        if (isBackgroundShown()) {
            if (lethal) {
                RenderUtils.glow(context, x, y, CARD_WIDTH, CARD_HEIGHT, CORNER,
                        ColorUtils.rgba(LETHAL_RGB, Math.round(52.0F + 46.0F * pulse)), 3, 3.5F);
            } else {
                RenderUtils.glow(context, x, y, CARD_WIDTH, CARD_HEIGHT, CORNER,
                        Theme.glow(72), 3, 2.5F);
            }
            int fill = lethal
                    ? ColorUtils.lerp(Theme.cardBg(), ColorUtils.rgba(LETHAL_RGB, 54), 0.18F)
                    : Theme.cardBg();
            RenderUtils.roundedRect(context, x, y, CARD_WIDTH, CARD_HEIGHT, CORNER, fill);
            if (lethal) {
                RenderUtils.roundedBorder(context, x, y, CARD_WIDTH, CARD_HEIGHT, CORNER, 1.0F,
                        ColorUtils.rgba(LETHAL_RGB, Math.round(150.0F + 85.0F * pulse)));
            } else {
                RenderUtils.roundedBorderGradient(context, x, y, CARD_WIDTH, CARD_HEIGHT, CORNER, 1.0F,
                        Theme.accentBorder(210), Theme.right(210));
            }
        }

        if (mc.world != null) {
            context.drawItem(this.maceIcon, x + 7, Math.round(y) + 9);
        }

        String chip = lethal ? "LETHAL" : "SMASH";
        float chipWidth = Math.max(42.0F, RenderUtils.boldWidth(textRenderer, chip) + 12.0F);
        float chipHeight = 15.0F;
        float chipX = x + CARD_WIDTH - 7.0F - chipWidth;
        float chipY = y + 9.5F;
        RenderUtils.roundedRect(context, chipX, chipY, chipWidth, chipHeight, 4.5F,
                ColorUtils.rgba(highlightRgb, lethal ? Math.round(44.0F + 20.0F * pulse) : 40));
        RenderUtils.roundedBorder(context, chipX, chipY, chipWidth, chipHeight, 4.5F, 1.0F,
                ColorUtils.rgba(highlightRgb, lethal ? Math.round(180.0F + 50.0F * pulse) : 180));
        RenderUtils.boldText(context, textRenderer, chip,
                chipX + (chipWidth - RenderUtils.boldWidth(textRenderer, chip)) / 2.0F,
                chipY + 3.0F, highlight, false);

        float textX = x + 28.0F;
        float columnWidth = Math.max(30.0F, chipX - 5.0F - textX);
        String damageText = String.format(Locale.ROOT, "%.1f DMG", state.damage);
        RenderUtils.boldText(context, textRenderer,
                RenderUtils.fitBold(textRenderer, damageText, columnWidth),
                textX, y + 5.0F, lethal ? lethalColor : 0xFFFFFFFF, true);
        String detail = String.format(Locale.ROOT, "Fall %.1fm  x%.1f%s",
                state.fall, state.multiplier, state.critical ? " CRIT" : "");
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, detail, columnWidth),
                textX, y + 19.0F, lethal ? ColorUtils.lerp(0xFFFFC2C8, 0xFFFF8A95, pulse)
                        : ColorUtils.rgba(0xB7C2D2, 235), true);
    }

    private State evaluate(boolean editor) {
        if (editor && mc.player == null) {
            float bonus = smashBonus(SAMPLE_FALL);
            float base = SAMPLE_BASE_ATTRIBUTE;
            float damage = (base + bonus) * 1.5F;
            return new State(true, SAMPLE_FALL, damage, base > 0 ? damage / base : 1.0F,
                    true, true);
        }
        PlayerEntity player = mc.player;
        if (player == null) {
            return State.HIDDEN;
        }
        float fall = (float) Math.max(0.0F, editor ? Math.max(SAMPLE_FALL, player.fallDistance)
                : player.fallDistance);
        float baseAttribute = (float) Math.max(0.0F, player.getAttributeValue(EntityAttributes.ATTACK_DAMAGE));
        float cooldown = MathHelper.clamp(player.getAttackCooldownProgress(0.5F), 0.0F, 1.0F);
        float cooldownScaled = baseAttribute * (0.2F + cooldown * cooldown * 0.8F);
        float bonus = smashBonus(fall);

        // Mirror PlayerEntity.attack(1.21.11): bonus is added first, then the x1.5 critical
        // hit applies when the attack is fully charged (progress > 0.9) and isCriticalHit holds.
        boolean critical = editor || (cooldown > 0.9F && isCriticalHit(player, fall));
        float damage = (cooldownScaled + bonus) * (critical ? 1.5F : 1.0F);
        float multiplier = baseAttribute > 0.001F ? damage / baseAttribute : 1.0F;

        LivingEntity target = null;
        if (mc.crosshairTarget instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity living
                && living != player && living.isAlive()) {
            target = living;
        }
        if (editor) {
            return new State(true, fall, damage, multiplier, critical, true);
        }

        ItemStack main = player.getMainHandStack();
        boolean holdingMace = main.isOf(Items.MACE);
        boolean inAir = !player.isOnGround() && fall > SMASH_THRESHOLD && !player.isGliding();
        if (!holdingMace || !inAir || player.isSpectator()) {
            return State.HIDDEN;
        }
        // Armour and Resistance reduce the real hit, so only call it lethal when the
        // estimated post-mitigation damage can finish the target.
        boolean lethal = this.lethalHighlight.getValue() && target != null
                && damageAfterDefense(target, damage) >= target.getHealth() + target.getAbsorptionAmount();
        boolean high = damage >= this.highDamageThreshold.getValue();
        if (!lethal && !high) {
            return State.HIDDEN;
        }
        return new State(true, fall, damage, multiplier, critical, lethal);
    }

    /** Vanilla PlayerEntity.isCriticalHit conditions for a falling player hitting a living target. */
    private static boolean isCriticalHit(PlayerEntity player, float fall) {
        return fall > 0.0F && !player.isOnGround() && !player.isClimbing()
                && !player.isTouchingWater() && !player.hasStatusEffect(StatusEffects.BLINDNESS)
                && !player.hasVehicle() && !player.isSprinting();
    }

    /** Applies the target's armour, toughness and Resistance to a predicted hit. */
    private static float damageAfterDefense(LivingEntity target, float damage) {
        float armor = MathHelper.clamp((float) target.getArmor(), 0.0F, 30.0F);
        float toughness = (float) Math.max(0.0D,
                target.getAttributeValue(EntityAttributes.ARMOR_TOUGHNESS));
        float reduction = MathHelper.clamp(armor - damage / (2.0F + toughness / 4.0F),
                armor * 0.2F, 20.0F);
        float result = damage * (1.0F - reduction / 25.0F);
        StatusEffectInstance resistance = target.getStatusEffect(StatusEffects.RESISTANCE);
        if (resistance != null) {
            float factor = (25.0F - (resistance.getAmplifier() + 1) * 5.0F) / 25.0F;
            result *= MathHelper.clamp(factor, 0.0F, 1.0F);
        }
        return result;
    }

    /** Vanilla mace smash bonus damage for {@code fall} blocks (MaceItem.getBonusAttackDamage). */
    static float smashBonus(float fall) {
        double distance = Math.max(0.0D, fall);
        if (distance <= SMASH_THRESHOLD) {
            return 0.0F;
        }
        if (distance <= 3.0D) {
            return (float) (4.0D * distance);
        }
        if (distance <= 8.0D) {
            return (float) (12.0D + 2.0D * (distance - 3.0D));
        }
        return (float) (22.0D + (distance - 8.0D));
    }

    private record State(boolean visible, float fall, float damage, float multiplier,
                         boolean critical, boolean lethal) {
        private static final State HIDDEN = new State(false, 0.0F, 0.0F, 1.0F, false, false);
    }
}

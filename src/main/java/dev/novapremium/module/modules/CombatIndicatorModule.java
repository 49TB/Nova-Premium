package dev.novapremium.module.modules;

import dev.novapremium.gui.HudEditorScreen;
import dev.novapremium.hud.HudModule;
import dev.novapremium.module.Category;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.Theme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.util.Locale;

/**
 * Tactical 1.21 PvP indicator for shield stuns and mace smashes.
 * <p>
 * The shield pill appears while a shield is disabled: either your own shield (read live
 * from the item cooldown manager, which the server fills for five seconds when an axe
 * breaks your guard) or an enemy shield you just stunned with an axe hit. It counts down
 * from 5.0s and drains a crimson progress bar.
 * <p>
 * The mace pill appears while a mace is held and shows the live fall distance plus a
 * READY chip once the fall is past 1.5 blocks, highlighted with the active theme accent,
 * border gradient and a soft glow.
 * <p>
 * With {@code Only When Relevant} on (default) nothing is painted in game while no shield
 * is disabled and no mace is held. The HUD editor always previews both pills with sample
 * values ({@code Shield 3.4s} and {@code Mace 6.5m}).
 */
public final class CombatIndicatorModule extends HudModule {
    private static final int PILL_WIDTH = 156;
    private static final int PILL_HEIGHT = 24;
    private static final int PILL_GAP = 4;
    private static final float CORNER = 8.0F;
    private static final float SHIELD_STUN_SECONDS = 5.0F;
    private static final float MACE_READY_FALL = 1.5F;
    private static final int SHIELD_RED = 0xFFFF3B5C;
    private static final float SAMPLE_SHIELD_SECONDS = 3.4F;
    private static final float SAMPLE_MACE_FALL = 6.5F;
    private static final int PILL_SHIELD = 1;
    private static final int PILL_MACE = 2;
    private static final int PILL_IDLE = 4;

    private final BooleanSetting shieldTimer = addSetting(new BooleanSetting("Shield Timer", true));
    private final BooleanSetting maceFall = addSetting(new BooleanSetting("Mace Fall Indicator", true));
    private final BooleanSetting onlyRelevant = addSetting(new BooleanSetting("Only When Relevant", true));

    private final ItemStack shieldIcon = new ItemStack(Items.SHIELD);
    private final ItemStack maceIcon = new ItemStack(Items.MACE);
    private long enemyShieldStunUntilMs;

    public CombatIndicatorModule() {
        super("Combat Indicator", Category.COMBAT,
                "Shield stun countdown and mace fall distance indicator for 1.21 PvP.", true);
    }

    /* ------------------------------------------------------------ lifecycle */

    /** Called from the attack hook when the local player strikes {@code attacked}. */
    public void onAttack(PlayerEntity attacker, Entity attacked) {
        if (!isEnabled() || mc.player == null || attacker != mc.player) {
            return;
        }
        if (attacked instanceof PlayerEntity victim && victim.isBlocking()
                && attacker.getMainHandStack().getItem() instanceof AxeItem) {
            // An axe hit disables a raised shield for five seconds; start the local countdown.
            this.enemyShieldStunUntilMs = Util.getMeasuringTimeMs() + Math.round(SHIELD_STUN_SECONDS * 1000.0F);
        }
    }

    @Override
    public void onDisable() {
        this.enemyShieldStunUntilMs = 0L;
    }

    @Override
    public void onDisconnect() {
        this.enemyShieldStunUntilMs = 0L;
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
        return PILL_WIDTH - PADDING * 2;
    }

    @Override
    protected int getContentHeight() {
        return Math.max(1, pillTotalHeight(Integer.bitCount(pillMask(editorMode()))) - PADDING * 2);
    }

    private static int pillTotalHeight(int pills) {
        if (pills <= 0) {
            return PILL_HEIGHT;
        }
        return pills * PILL_HEIGHT + (pills - 1) * PILL_GAP;
    }

    private boolean editorMode() {
        return mc != null && mc.currentScreen instanceof HudEditorScreen;
    }

    /**
     * Single source of truth for which pills show: {@link #PILL_SHIELD}, {@link #PILL_MACE}
     * and {@link #PILL_IDLE}. Used by both the size getters and the renderer.
     */
    private int pillMask(boolean editor) {
        boolean shieldOn = this.shieldTimer.getValue();
        boolean maceOn = this.maceFall.getValue();
        if (editor) {
            return (shieldOn ? PILL_SHIELD : 0) | (maceOn ? PILL_MACE : 0);
        }
        if (mc.player == null) {
            return 0;
        }
        long now = Util.getMeasuringTimeMs();
        int mask = 0;
        if (shieldOn && shieldRemaining(now) > 0.02F) {
            mask |= PILL_SHIELD;
        }
        if (maceOn && mc.player.getMainHandStack().isOf(Items.MACE)) {
            mask |= PILL_MACE;
        }
        if (mask == 0 && !this.onlyRelevant.getValue() && (shieldOn || maceOn)) {
            mask |= PILL_IDLE;
        }
        return mask;
    }

    /* --------------------------------------------------------------- render */

    @Override
    protected void renderCustom(DrawContext context, TextRenderer textRenderer, int x, int y) {
        if (mc.player == null || textRenderer == null) {
            return;
        }
        boolean editor = editorMode();
        int mask = pillMask(editor);
        if (mask == 0) {
            return;
        }
        long now = Util.getMeasuringTimeMs();
        int top = y;
        if (isLabelShown()) {
            RenderUtils.text(context, textRenderer, label(), x + 8.0F, y + 4.0F, getTextColor(), false);
            top += LINE + 2;
        }
        float pillY = top;
        if (editor) {
            if ((mask & PILL_SHIELD) != 0) {
                drawShieldPill(context, textRenderer, x, pillY, SAMPLE_SHIELD_SECONDS, now);
                pillY += PILL_HEIGHT + PILL_GAP;
            }
            if ((mask & PILL_MACE) != 0) {
                drawMacePill(context, textRenderer, x, pillY, SAMPLE_MACE_FALL);
            }
            return;
        }
        if ((mask & PILL_IDLE) != 0) {
            drawIdlePill(context, textRenderer, x, pillY);
            return;
        }
        if ((mask & PILL_SHIELD) != 0) {
            drawShieldPill(context, textRenderer, x, pillY, shieldRemaining(now), now);
            pillY += PILL_HEIGHT + PILL_GAP;
        }
        if ((mask & PILL_MACE) != 0) {
            drawMacePill(context, textRenderer, x, pillY, (float) mc.player.fallDistance);
        }
    }

    private void drawShieldPill(DrawContext context, TextRenderer textRenderer, int x, float y,
                                float remaining, long now) {
        float clamped = MathHelper.clamp(remaining, 0.0F, SHIELD_STUN_SECONDS);
        float pulse = 0.5F + 0.5F * (float) Math.sin(now / 180.0D);
        if (isBackgroundShown()) {
            RenderUtils.roundedRect(context, x, y, PILL_WIDTH, PILL_HEIGHT, CORNER, Theme.cardBg());
            RenderUtils.roundedRect(context, x, y, PILL_WIDTH, PILL_HEIGHT, CORNER,
                    ColorUtils.rgba(SHIELD_RED, Math.round(14.0F + 10.0F * pulse)));
            RenderUtils.roundedBorder(context, x, y, PILL_WIDTH, PILL_HEIGHT, CORNER, 1.0F,
                    ColorUtils.rgba(SHIELD_RED, Math.round(130.0F + 85.0F * pulse)));
        }
        context.drawItem(this.shieldIcon, x + 6, Math.round(y) + 4);
        RenderUtils.boldText(context, textRenderer, "Shield", x + 27.0F, y + 5.0F, 0xFFFFFFFF, true);
        String countdown = String.format(Locale.ROOT, "%.1fs", clamped);
        RenderUtils.boldText(context, textRenderer, countdown,
                x + PILL_WIDTH - 7.0F - RenderUtils.boldWidth(textRenderer, countdown), y + 5.0F,
                ColorUtils.lerp(0xFFFF8FA3, SHIELD_RED, pulse), true);

        float barX = x + 27.0F;
        float barY = y + 17.0F;
        float barWidth = PILL_WIDTH - 27.0F - 7.0F;
        RenderUtils.roundedRect(context, barX, barY, barWidth, 3.0F, 1.5F,
                ColorUtils.rgba(0xFFFFFF, 26));
        float fraction = clamped / SHIELD_STUN_SECONDS;
        if (fraction > 0.01F) {
            RenderUtils.roundedHorizontalGradient(context, barX, barY, barWidth * fraction, 3.0F, 1.5F,
                    SHIELD_RED, 0xFFFF8FA3);
        }
    }

    private void drawMacePill(DrawContext context, TextRenderer textRenderer, int x, float y, float fallDistance) {
        float fall = Math.max(0.0F, fallDistance);
        boolean ready = fall > MACE_READY_FALL;
        int accent = 0xFF000000 | Theme.primary() & 0xFFFFFF;
        if (isBackgroundShown()) {
            if (ready) {
                RenderUtils.glow(context, x, y, PILL_WIDTH, PILL_HEIGHT, CORNER, Theme.glow(90), 3, 2.5F);
            }
            RenderUtils.roundedRect(context, x, y, PILL_WIDTH, PILL_HEIGHT, CORNER, Theme.cardBg());
            if (ready) {
                RenderUtils.roundedBorderGradient(context, x, y, PILL_WIDTH, PILL_HEIGHT, CORNER, 1.0F,
                        Theme.left(215), Theme.right(215));
            } else {
                RenderUtils.roundedBorder(context, x, y, PILL_WIDTH, PILL_HEIGHT, CORNER, 1.0F, Theme.border());
            }
        }
        context.drawItem(this.maceIcon, x + 6, Math.round(y) + 4);
        RenderUtils.boldText(context, textRenderer, "Mace", x + 27.0F, y + 5.0F, 0xFFFFFFFF, true);
        if (ready) {
            String chip = "READY";
            float chipWidth = RenderUtils.boldWidth(textRenderer, chip) + 8.0F;
            float chipX = x + 27.0F + RenderUtils.boldWidth(textRenderer, "Mace") + 5.0F;
            float chipY = y + 4.5F;
            int accentRgb = accent & 0xFFFFFF;
            RenderUtils.roundedRect(context, chipX, chipY, chipWidth, 11.0F, 3.5F,
                    ColorUtils.rgba(accentRgb, 46));
            RenderUtils.roundedBorder(context, chipX, chipY, chipWidth, 11.0F, 3.5F, 1.0F,
                    ColorUtils.rgba(accentRgb, 170));
            RenderUtils.boldText(context, textRenderer, chip, chipX + 4.0F, chipY + 1.5F, accent, false);
        }
        String value = String.format(Locale.ROOT, "%.1fm", fall);
        RenderUtils.boldText(context, textRenderer, value,
                x + PILL_WIDTH - 7.0F - RenderUtils.boldWidth(textRenderer, value), y + 5.0F,
                ready ? accent : 0xFFFFFFFF, true);
    }

    private void drawIdlePill(DrawContext context, TextRenderer textRenderer, int x, float y) {
        if (isBackgroundShown()) {
            RenderUtils.roundedRect(context, x, y, PILL_WIDTH, PILL_HEIGHT, CORNER, Theme.cardBg());
            RenderUtils.roundedBorder(context, x, y, PILL_WIDTH, PILL_HEIGHT, CORNER, 1.0F, Theme.border());
        }
        context.drawItem(this.shieldIcon, x + 6, Math.round(y) + 4);
        RenderUtils.boldText(context, textRenderer, "Shield Ready", x + 27.0F, y + 8.0F,
                ColorUtils.rgba(0x9BE7C4, 225), true);
    }

    /* -------------------------------------------------------------- shields */

    private float shieldRemaining(long now) {
        float enemy = Math.max(0.0F, (this.enemyShieldStunUntilMs - now) / 1000.0F);
        return Math.max(enemy, ownShieldRemaining());
    }

    /** Remaining shield disable time for the local player, read from the item cooldown. */
    private float ownShieldRemaining() {
        if (mc.player == null) {
            return 0.0F;
        }
        ItemCooldownManager cooldowns = mc.player.getItemCooldownManager();
        if (cooldowns == null || !cooldowns.isCoolingDown(this.shieldIcon)) {
            return 0.0F;
        }
        float progress = MathHelper.clamp(cooldowns.getCooldownProgress(this.shieldIcon, 0.0F), 0.0F, 1.0F);
        return progress * SHIELD_STUN_SECONDS;
    }
}

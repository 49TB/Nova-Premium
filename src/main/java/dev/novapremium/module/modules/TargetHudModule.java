package dev.novapremium.module.modules;

import dev.novapremium.gui.HudEditorScreen;
import dev.novapremium.hud.HudModule;
import dev.novapremium.module.Category;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.ModeSetting;
import dev.novapremium.module.setting.SliderSetting;
import dev.novapremium.util.Animation;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.SkinHeadTextures;
import dev.novapremium.util.Theme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Util;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix3x2fStack;

import java.util.Locale;

/**
 * Modern combat target card: a compact frosted-glass card showing the player or entity you
 * are fighting.
 * <p>
 * Triggers when you attack a living entity (optionally players only) or when you look
 * directly at one within 4.5 blocks while holding a sword, axe, mace or trident. The card
 * stays for the configured hold duration after the last hit or crosshair contact, fades
 * and scales in and out with a smooth animation, and carries a delayed ghost bar that
 * trails the health bar after damage.
 * <p>
 * Inside the HUD editor the card previews the local player's own skin and stats so it can
 * be positioned and snapped before entering a fight.
 */
public final class TargetHudModule extends HudModule {
    private static final int CARD_WIDTH = 178;
    private static final int CARD_HEIGHT = 52;
    private static final float CORNER = 8.0F;
    private static final int HEAD_FRAME = 30;
    private static final int HEAD_INSET = 3;
    private static final int FACE_SIZE = 24;
    private static final float HEAD_X = 8.0F;
    private static final float COLUMN_X = 45.0F;
    private static final float RIGHT_PAD = 9.0F;
    private static final float BAR_HEIGHT = 6.0F;
    private static final float ITEM_SCALE = 0.75F;
    private static final float ITEM_STRIDE = 13.0F;
    private static final float ITEM_ROW_Y = 32.0F;
    private static final float TARGET_RANGE = 4.5F;
    private static final double MAX_KEEP_DISTANCE_SQ = 32.0D * 32.0D;
    private static final long GHOST_HOLD_MS = 380L;

    private static final int WIN_COLOR = 0xFF34D399;
    private static final int LOSE_COLOR = 0xFFFF4D6D;
    private static final int EVEN_COLOR = 0xFF8B95A6;
    private static final int ABSORPTION_COLOR = 0xFFFFD166;
    private static final int HEALTH_GREEN = 0xFF34D399;
    private static final int HEALTH_AMBER = 0xFFFBBF24;
    private static final int HEALTH_RED = 0xFFFF4D6D;
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private final BooleanSetting playersOnly = addSetting(new BooleanSetting("Players Only", true));
    private final SliderSetting holdDuration =
            addSetting(new SliderSetting("Hold Duration", 1.0F, 8.0F, 3.5F, false, 0.1F));
    private final ModeSetting barColorMode =
            addSetting(new ModeSetting("Bar Color Mode", 0, "Theme Gradient", "Health Dynamic"));
    private final BooleanSetting showArmor = addSetting(new BooleanSetting("Show Armor", true));
    private final BooleanSetting showWinLose = addSetting(new BooleanSetting("Show Win/Lose", true));

    private final Animation appear = new Animation(15.0F, 0.0F);

    private LivingEntity target;
    private long lastContactMs;
    private float ghostHealth;
    private float lastObservedHealth = -1.0F;
    private long ghostHoldUntilMs;
    private long lastGhostFrameMs;

    public TargetHudModule() {
        super("TargetHUD", Category.COMBAT,
                "Animated combat card for the player or entity you are fighting.", true);
    }

    /* ------------------------------------------------------------ lifecycle */

    /** Called from the attack hook when the local player strikes {@code attacked}. */
    public void onAttack(PlayerEntity attacker, Entity attacked) {
        if (!isEnabled() || mc.player == null || attacker != mc.player) {
            return;
        }
        if (!(attacked instanceof LivingEntity living) || !living.isAlive() || !allowed(living)) {
            return;
        }
        touch(living, Util.getMeasuringTimeMs());
    }

    @Override
    public void onTick() {
        if (mc.player == null || mc.world == null) {
            return;
        }
        long now = Util.getMeasuringTimeMs();
        if (this.target != null && !stillValid(this.target)) {
            this.appear.setTarget(0.0F);
            return;
        }
        if (mc.currentScreen == null && holdsWeapon(mc.player.getMainHandStack())) {
            HitResult hit = ProjectileUtil.getCollision(mc.player,
                    entity -> entity instanceof LivingEntity living && living != mc.player
                            && living.isAlive() && allowed(living), TARGET_RANGE);
            if (hit instanceof EntityHitResult entityHit
                    && entityHit.getEntity() instanceof LivingEntity living) {
                touch(living, now);
            }
        }
    }

    @Override
    public void onDisable() {
        reset();
    }

    @Override
    public void onDisconnect() {
        reset();
    }

    private void reset() {
        this.target = null;
        this.lastContactMs = 0L;
        this.appear.snapTo(0.0F);
        this.lastObservedHealth = -1.0F;
        this.ghostHealth = 0.0F;
        this.ghostHoldUntilMs = 0L;
        this.lastGhostFrameMs = 0L;
    }

    private void touch(LivingEntity living, long now) {
        if (this.target != living) {
            this.target = living;
            this.lastObservedHealth = -1.0F;
            this.ghostHealth = 0.0F;
            this.ghostHoldUntilMs = 0L;
            this.lastGhostFrameMs = now;
        }
        this.lastContactMs = now;
        this.appear.setTarget(1.0F);
    }

    private boolean allowed(LivingEntity living) {
        return !this.playersOnly.getValue() || living instanceof PlayerEntity;
    }

    private boolean stillValid(LivingEntity living) {
        return living.isAlive() && !living.isRemoved() && allowed(living) && mc.player != null
                && living.getEntityWorld() == mc.player.getEntityWorld()
                && mc.player.squaredDistanceTo(living) <= MAX_KEEP_DISTANCE_SQ;
    }

    private boolean isShowing(long now) {
        return this.target != null && stillValid(this.target)
                && now - this.lastContactMs <= Math.round(this.holdDuration.getValue() * 1000.0F);
    }

    private static boolean holdsWeapon(ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES)
                || stack.isOf(Items.MACE) || stack.isOf(Items.TRIDENT));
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

    /* ------------------------------------------------------------- render */

    @Override
    protected void renderCustom(DrawContext context, TextRenderer textRenderer, int x, int y) {
        if (mc.player == null || textRenderer == null) {
            return;
        }
        boolean editor = mc.currentScreen instanceof HudEditorScreen;
        long now = Util.getMeasuringTimeMs();
        boolean show = editor || isShowing(now);
        if (editor) {
            this.appear.snapTo(1.0F);
        } else {
            this.appear.setTarget(show ? 1.0F : 0.0F);
        }
        float visibility = this.appear.get();
        if (!show && visibility < 0.02F) {
            this.target = null;
            return;
        }
        LivingEntity display = editor ? mc.player : this.target;
        if (display == null) {
            return;
        }
        float smooth = smoothstep(MathHelper.clamp(visibility, 0.0F, 1.0F));
        if (smooth <= 0.01F) {
            return;
        }

        int top = y;
        if (isLabelShown()) {
            RenderUtils.text(context, textRenderer, label(), x + 8.0F, y + 4.0F,
                    fade(getTextColor(), smooth), false);
            top += LINE + 2;
        }

        float centerX = x + CARD_WIDTH / 2.0F;
        float centerY = top + CARD_HEIGHT / 2.0F;
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        if (!editor) {
            float scale = 0.90F + 0.10F * smooth;
            matrices.translate(centerX, centerY);
            matrices.scale(scale, scale);
            matrices.translate(-centerX, -centerY);
        }
        drawCard(context, textRenderer, display, x, top, editor, now, smooth);
        matrices.popMatrix();
    }

    private void drawCard(DrawContext context, TextRenderer textRenderer, LivingEntity display,
                          int x, int top, boolean editor, long now, float smooth) {
        boolean hurt = display.hurtTime > 0;
        if (isBackgroundShown()) {
            if (hurt) {
                RenderUtils.glow(context, x, top, CARD_WIDTH, CARD_HEIGHT, CORNER,
                        fade(Theme.glow(95), smooth), 3, 3.0F);
            }
            RenderUtils.roundedRect(context, x, top, CARD_WIDTH, CARD_HEIGHT, CORNER,
                    fade(Theme.cardBg(), smooth));
            if (hurt) {
                RenderUtils.roundedBorderGradient(context, x, top, CARD_WIDTH, CARD_HEIGHT, CORNER,
                        1.0F, fade(Theme.left(200), smooth), fade(Theme.right(200), smooth));
            } else {
                RenderUtils.roundedBorder(context, x, top, CARD_WIDTH, CARD_HEIGHT, CORNER,
                        1.0F, fade(Theme.border(), smooth));
            }
        }

        drawHead(context, textRenderer, display, x, top, hurt, smooth);

        float columnX = x + COLUMN_X;
        float right = x + CARD_WIDTH - RIGHT_PAD;
        float hp = display.getHealth();
        float absorption = Math.max(0.0F, display.getAbsorptionAmount());
        float maxHealth = Math.max(1.0F, display.getMaxHealth());
        float targetTotal = hp + absorption;
        float myTotal = mc.player.getHealth() + mc.player.getAbsorptionAmount();

        // Row 1: username and win / lose / even badge.
        float reserved = 0.0F;
        if (this.showWinLose.getValue()) {
            String status;
            int statusColor;
            if (myTotal > targetTotal + 0.05F) {
                status = "WIN";
                statusColor = WIN_COLOR;
            } else if (myTotal < targetTotal - 0.05F) {
                status = "LOSE";
                statusColor = LOSE_COLOR;
            } else {
                status = "EVEN";
                statusColor = EVEN_COLOR;
            }
            float badgeWidth = RenderUtils.boldWidth(textRenderer, status) + 9.0F;
            float badgeX = right - badgeWidth;
            float badgeY = top + 7.0F;
            int rgb = statusColor & 0xFFFFFF;
            RenderUtils.roundedRect(context, badgeX, badgeY, badgeWidth, 11.0F, 3.5F,
                    fade(ColorUtils.rgba(rgb, 46), smooth));
            RenderUtils.roundedBorder(context, badgeX, badgeY, badgeWidth, 11.0F, 3.5F, 1.0F,
                    fade(ColorUtils.rgba(rgb, 170), smooth));
            RenderUtils.boldText(context, textRenderer, status, badgeX + 4.5F, badgeY + 1.5F,
                    fade(statusColor, smooth), false);
            reserved = badgeWidth + 5.0F;
        }
        String name = display.getName().getString();
        String fittedName = RenderUtils.fitBold(textRenderer, name, right - columnX - reserved);
        RenderUtils.boldText(context, textRenderer, fittedName, columnX, top + 8.0F,
                fade(0xFFFFFFFF, smooth), true);

        // Row 2: delayed ghost bar, health / absorption bar and numeric HP.
        float barY = top + 22.0F;
        String hpText = String.format(Locale.ROOT, "%.1f HP", hp);
        String absText = absorption > 0.05F ? String.format(Locale.ROOT, " +%.1f", absorption) : "";
        float hpWidth = RenderUtils.boldWidth(textRenderer, hpText);
        float absWidth = absText.isEmpty() ? 0.0F : RenderUtils.boldWidth(textRenderer, absText);
        float valueX = right - hpWidth - absWidth;
        float valueY = barY - 1.0F;
        RenderUtils.boldText(context, textRenderer, hpText, valueX, valueY, fade(0xFFFFFFFF, smooth), true);
        if (!absText.isEmpty()) {
            RenderUtils.boldText(context, textRenderer, absText, valueX + hpWidth, valueY,
                    fade(ABSORPTION_COLOR, smooth), true);
        }
        float barX = columnX;
        float barW = Math.max(24.0F, valueX - 6.0F - barX);

        if (editor) {
            this.ghostHealth = targetTotal;
        } else {
            updateGhost(targetTotal, now);
        }
        float healthFraction = MathHelper.clamp(hp / maxHealth, 0.0F, 1.0F);
        float totalFraction = MathHelper.clamp(targetTotal / maxHealth, 0.0F, 1.0F);
        float ghostFraction = MathHelper.clamp(Math.max(this.ghostHealth, targetTotal) / maxHealth, 0.0F, 1.0F);

        RenderUtils.roundedRect(context, barX, barY, barW, BAR_HEIGHT, 3.0F,
                fade(ColorUtils.rgba(0x04050A, 150), smooth));
        RenderUtils.roundedBorder(context, barX, barY, barW, BAR_HEIGHT, 3.0F, 1.0F,
                fade(ColorUtils.rgba(0xFFFFFF, 26), smooth));
        if (ghostFraction > totalFraction + 0.002F) {
            RenderUtils.roundedRect(context, barX, barY, barW * ghostFraction, BAR_HEIGHT, 3.0F,
                    fade(ColorUtils.rgba(0xFFFFE7A8, 190), smooth));
        }

        int leftColor = Theme.left(255);
        int rightColor = Theme.right(255);
        if (this.barColorMode.getIndex() == 1) {
            int dynamic = healthColor(healthFraction);
            leftColor = dynamic;
            rightColor = ColorUtils.lerp(dynamic, 0xFFFFFFFF, 0.28F);
        }
        float healthW = barW * healthFraction;
        if (healthW > 0.5F) {
            RenderUtils.roundedHorizontalGradient(context, barX, barY, healthW, BAR_HEIGHT, 3.0F,
                    fade(leftColor, smooth), fade(rightColor, smooth));
        }
        float absW = Math.max(0.0F, barW * totalFraction - healthW);
        if (absW > 0.5F) {
            RenderUtils.roundedHorizontalGradient(context, barX + healthW, barY, absW, BAR_HEIGHT, 3.0F,
                    fade(ABSORPTION_COLOR, smooth), fade(0xFFFFE7A8, smooth));
        }

        // Row 3: armour and offhand icons at 0.75x with the live distance on the right.
        float itemY = top + ITEM_ROW_Y;
        if (this.showArmor.getValue()) {
            float cursorX = columnX;
            for (EquipmentSlot slot : ARMOR_SLOTS) {
                ItemStack stack = display.getEquippedStack(slot);
                if (stack != null && !stack.isEmpty()) {
                    drawSmallItem(context, stack, cursorX, itemY);
                    cursorX += ITEM_STRIDE;
                }
            }
            ItemStack offhand = display.getOffHandStack();
            if (offhand != null && !offhand.isEmpty()) {
                drawSmallItem(context, offhand, cursorX, itemY);
            }
        }
        float distance = editor ? 0.0F : mc.player.distanceTo(display);
        String distanceText = String.format(Locale.ROOT, "%.1fm", distance);
        RenderUtils.text(context, textRenderer, distanceText,
                right - RenderUtils.textWidth(textRenderer, distanceText), itemY + 1.0F,
                fade(ColorUtils.rgba(0xCBD5E1, 235), smooth), true);
    }

    private void drawHead(DrawContext context, TextRenderer textRenderer, LivingEntity display,
                          int x, int top, boolean hurt, float smooth) {
        float headX = x + HEAD_X;
        float headY = top + (CARD_HEIGHT - HEAD_FRAME) / 2.0F;
        RenderUtils.roundedRect(context, headX, headY, HEAD_FRAME, HEAD_FRAME, 8.0F,
                fade(ColorUtils.rgba(0x0A0A10, 230), smooth));
        int alpha = Math.round(255.0F * smooth);
        int tint = alpha << 24 | 0xFFFFFF;
        SkinTextures skin = skinOf(display);
        boolean drawn = false;
        if (skin != null) {
            int faceX = Math.round(headX) + HEAD_INSET;
            int faceY = Math.round(headY) + HEAD_INSET;
            drawn = SkinHeadTextures.draw(context, skin, faceX, faceY, FACE_SIZE, tint);
            if (!drawn) {
                PlayerSkinDrawer.draw(context, skin, faceX, faceY, FACE_SIZE);
                drawn = true;
            }
        }
        if (!drawn) {
            float tileX = headX + HEAD_INSET;
            float tileY = headY + HEAD_INSET;
            RenderUtils.roundedHorizontalGradient(context, tileX, tileY, FACE_SIZE, FACE_SIZE, 6.0F,
                    fade(Theme.left(255), smooth), fade(Theme.right(255), smooth));
            String initial = display.getName().getString();
            initial = initial.isEmpty() ? "?" : initial.substring(0, 1).toUpperCase(Locale.ROOT);
            int ink = fade(withFullAlpha(Theme.accentTextColor()), smooth);
            RenderUtils.boldText(context, textRenderer, initial,
                    tileX + (FACE_SIZE - RenderUtils.boldWidth(textRenderer, initial)) / 2.0F,
                    tileY + 8.0F, ink, false);
        }
        if (hurt) {
            float flash = MathHelper.clamp(display.hurtTime / 10.0F, 0.0F, 1.0F);
            RenderUtils.roundedRect(context, headX, headY, HEAD_FRAME, HEAD_FRAME, 8.0F,
                    fade(ColorUtils.rgba(0xFF3B5C, Math.round(120.0F * flash)), smooth));
            RenderUtils.roundedBorder(context, headX, headY, HEAD_FRAME, HEAD_FRAME, 8.0F, 1.0F,
                    fade(ColorUtils.rgba(0xFFFF6B85, 220), smooth));
        } else {
            RenderUtils.roundedBorder(context, headX, headY, HEAD_FRAME, HEAD_FRAME, 8.0F, 1.0F,
                    fade(Theme.border(), smooth));
        }
    }

    private static void drawSmallItem(DrawContext context, ItemStack stack, float x, float y) {
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(ITEM_SCALE, ITEM_SCALE);
        context.drawItem(stack, 0, 0);
        matrices.popMatrix();
    }

    private static SkinTextures skinOf(LivingEntity entity) {
        if (entity instanceof AbstractClientPlayerEntity clientPlayer) {
            SkinTextures skin = clientPlayer.getSkin();
            if (skin != null) {
                return skin;
            }
        }
        if (entity instanceof PlayerEntity player) {
            return DefaultSkinHelper.getSkinTextures(player.getUuid());
        }
        return null;
    }

    /* ------------------------------------------------------------- helpers */

    private void updateGhost(float current, long now) {
        float deltaSeconds = Math.min(0.05F, Math.max(0.001F, (now - this.lastGhostFrameMs) / 1000.0F));
        if (this.lastObservedHealth < 0.0F || current > this.ghostHealth + 0.001F) {
            this.ghostHealth = current;
            this.ghostHoldUntilMs = now;
        } else if (current < this.lastObservedHealth - 0.01F) {
            // Hold the ghost bar briefly so the hit is readable before it drains away.
            this.ghostHoldUntilMs = now + GHOST_HOLD_MS;
        }
        if (now >= this.ghostHoldUntilMs && this.ghostHealth > current) {
            float factor = 1.0F - (float) Math.exp(-6.5F * deltaSeconds);
            this.ghostHealth = Math.max(current, this.ghostHealth - (this.ghostHealth - current) * factor - 0.002F);
        }
        this.lastObservedHealth = current;
        this.lastGhostFrameMs = now;
    }

    private static int healthColor(float fraction) {
        float t = MathHelper.clamp(fraction, 0.0F, 1.0F);
        if (t >= 0.5F) {
            return ColorUtils.lerp(HEALTH_AMBER, HEALTH_GREEN, (t - 0.5F) * 2.0F);
        }
        return ColorUtils.lerp(HEALTH_RED, HEALTH_AMBER, t * 2.0F);
    }

    private static float smoothstep(float t) {
        return t * t * (3.0F - 2.0F * t);
    }

    private static int fade(int color, float factor) {
        return ColorUtils.scaleAlpha(color, factor);
    }

    private static int withFullAlpha(int color) {
        return 0xFF000000 | color & 0xFFFFFF;
    }
}

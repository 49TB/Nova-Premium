package dev.novapremium.module.modules;

import dev.novapremium.gui.HudEditorScreen;
import dev.novapremium.hud.HudModule;
import dev.novapremium.module.Category;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.ShieldStunTracker;
import dev.novapremium.util.Theme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.UseCooldownComponent;
import net.minecraft.entity.player.ItemCooldownManager;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Live cooldown card for the utility and escape items used in 1.21 PvP.
 * <p>
 * One slim pill per active cooldown: Ender Pearls, Wind Charges, Chorus Fruit, your own
 * disabled shield and an enemy shield you just broke with an axe. Every value comes from
 * the real client state: item cooldowns are read from the player's
 * {@link ItemCooldownManager} and scaled by the item's own use-cooldown length, while the
 * enemy shield stun reads the shared {@link ShieldStunTracker} five-second clock. Pills
 * only appear while a timer is running ({@code Hide When Ready}), and the HUD editor
 * previews every enabled timer with a sample value.
 */
public final class ItemCooldownHudModule extends HudModule {
    private static final int ROW_WIDTH = 156;
    private static final int ROW_HEIGHT = 22;
    private static final int ROW_GAP = 4;
    private static final float CORNER = 7.0F;
    private static final float SHIELD_STUN_SECONDS = 5.0F;
    private static final float SAMPLE_SHIELD_SECONDS = 3.4F;
    private static final float SAMPLE_ENEMY_SECONDS = 2.2F;
    private static final int PEARL_RGB = 0x5EEAD4;
    private static final int WIND_RGB = 0xBAE6FD;
    private static final int CHORUS_RGB = 0xC084FC;
    private static final int SHIELD_RGB = 0xFF5D6C;
    private static final int ENEMY_RGB = 0xFF8A5B;

    private final BooleanSetting pearls = addSetting(new BooleanSetting("Ender Pearls", true));
    private final BooleanSetting windCharges = addSetting(new BooleanSetting("Wind Charges", true));
    private final BooleanSetting chorusFruit = addSetting(new BooleanSetting("Chorus Fruit", true));
    private final BooleanSetting shieldTimer = addSetting(new BooleanSetting("Shield Timer", true));
    private final BooleanSetting enemyShield = addSetting(new BooleanSetting("Enemy Shield Stun", true));
    private final BooleanSetting hideWhenReady = addSetting(new BooleanSetting("Hide When Ready", true));

    private final ItemStack pearlIcon = new ItemStack(Items.ENDER_PEARL);
    private final ItemStack windIcon = new ItemStack(Items.WIND_CHARGE);
    private final ItemStack chorusIcon = new ItemStack(Items.CHORUS_FRUIT);
    private final ItemStack shieldIcon = new ItemStack(Items.SHIELD);

    public ItemCooldownHudModule() {
        super("Item Cooldowns", Category.OVERLAY,
                "Live cooldown bars for pearls, wind charges, chorus fruit and shields.", true);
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
        return ROW_WIDTH - PADDING * 2;
    }

    @Override
    protected int getContentHeight() {
        int count = collectRows(editorMode()).size();
        int height = count <= 0 ? 0 : count * ROW_HEIGHT + (count - 1) * ROW_GAP;
        return Math.max(1, height - PADDING * 2);
    }

    private boolean editorMode() {
        return mc != null && mc.currentScreen instanceof HudEditorScreen;
    }

    /** Single source of truth for which pills show; used by both the size getters and renderer. */
    private List<CooldownRow> collectRows(boolean editor) {
        List<CooldownRow> rows = new ArrayList<>();
        if (editor) {
            if (this.pearls.getValue()) {
                rows.add(new CooldownRow(this.pearlIcon, "Ender Pearl", 0.8F, 1.0F, PEARL_RGB));
            }
            if (this.windCharges.getValue()) {
                rows.add(new CooldownRow(this.windIcon, "Wind Charge", 0.3F, 0.5F, WIND_RGB));
            }
            if (this.chorusFruit.getValue()) {
                rows.add(new CooldownRow(this.chorusIcon, "Chorus Fruit", 0.7F, 1.0F, CHORUS_RGB));
            }
            if (this.shieldTimer.getValue()) {
                rows.add(new CooldownRow(this.shieldIcon, "Shield", SAMPLE_SHIELD_SECONDS,
                        SHIELD_STUN_SECONDS, SHIELD_RGB));
            }
            if (this.enemyShield.getValue()) {
                rows.add(new CooldownRow(this.shieldIcon, "Enemy Shield", SAMPLE_ENEMY_SECONDS,
                        SHIELD_STUN_SECONDS, ENEMY_RGB));
            }
            if (rows.isEmpty()) {
                rows.add(new CooldownRow(this.pearlIcon, "Ender Pearl", 0.8F, 1.0F, PEARL_RGB));
            }
            return rows;
        }
        if (mc.player == null) {
            return rows;
        }
        long now = Util.getMeasuringTimeMs();
        if (this.pearls.getValue()) {
            addTimedRow(rows, this.pearlIcon, "Ender Pearl", 20, 1.0F, PEARL_RGB);
        }
        if (this.windCharges.getValue()) {
            addTimedRow(rows, this.windIcon, "Wind Charge", 10, 0.5F, WIND_RGB);
        }
        if (this.chorusFruit.getValue()) {
            addTimedRow(rows, this.chorusIcon, "Chorus Fruit", 20, 1.0F, CHORUS_RGB);
        }
        if (this.shieldTimer.getValue()) {
            float remaining = shieldRemainingSeconds();
            if (remaining > 0.02F) {
                rows.add(new CooldownRow(this.shieldIcon, "Shield", remaining,
                        SHIELD_STUN_SECONDS, SHIELD_RGB));
            }
        }
        if (this.enemyShield.getValue()) {
            float remaining = ShieldStunTracker.enemyRemainingSeconds(now);
            if (remaining > 0.02F) {
                String enemy = ShieldStunTracker.enemyName();
                String label = enemy.isEmpty() ? "Enemy Shield" : "Enemy " + enemy;
                rows.add(new CooldownRow(this.shieldIcon, label, remaining,
                        SHIELD_STUN_SECONDS, ENEMY_RGB));
            }
        }
        if (rows.isEmpty() && !this.hideWhenReady.getValue()) {
            if (this.pearls.getValue()) {
                rows.add(readyRow(this.pearlIcon, "Ender Pearl", 20, 1.0F, PEARL_RGB));
            }
            if (this.windCharges.getValue()) {
                rows.add(readyRow(this.windIcon, "Wind Charge", 10, 0.5F, WIND_RGB));
            }
            if (this.chorusFruit.getValue()) {
                rows.add(readyRow(this.chorusIcon, "Chorus Fruit", 20, 1.0F, CHORUS_RGB));
            }
            if (this.shieldTimer.getValue()) {
                rows.add(readyRow(this.shieldIcon, "Shield", 100, SHIELD_STUN_SECONDS, SHIELD_RGB));
            }
        }
        return rows;
    }

    private void addTimedRow(List<CooldownRow> rows, ItemStack icon, String label,
                             int fallbackTicks, float fallbackSeconds, int rgb) {
        float remaining = cooldownSeconds(icon, fallbackTicks);
        if (remaining > 0.02F) {
            rows.add(new CooldownRow(icon, label, remaining, cooldownTotalSeconds(icon, fallbackSeconds), rgb));
        }
    }

    private CooldownRow readyRow(ItemStack icon, String label, int fallbackTicks,
                                 float fallbackSeconds, int rgb) {
        return new CooldownRow(icon, label, 0.0F, cooldownTotalSeconds(icon, fallbackSeconds), rgb);
    }

    private float cooldownSeconds(ItemStack stack, int fallbackTicks) {
        if (mc.player == null) {
            return 0.0F;
        }
        ItemCooldownManager cooldowns = mc.player.getItemCooldownManager();
        if (cooldowns == null || !cooldowns.isCoolingDown(stack)) {
            return 0.0F;
        }
        float progress = MathHelper.clamp(cooldowns.getCooldownProgress(stack, 0.0F), 0.0F, 1.0F);
        int totalTicks = totalTicks(stack, fallbackTicks);
        return progress * totalTicks / 20.0F;
    }

    private float cooldownTotalSeconds(ItemStack stack, float fallbackSeconds) {
        int fallbackTicks = Math.max(1, Math.round(fallbackSeconds * 20.0F));
        return totalTicks(stack, fallbackTicks) / 20.0F;
    }

    private static int totalTicks(ItemStack stack, int fallbackTicks) {
        UseCooldownComponent component = stack.get(DataComponentTypes.USE_COOLDOWN);
        if (component != null && component.getCooldownTicks() > 0) {
            return component.getCooldownTicks();
        }
        return Math.max(1, fallbackTicks);
    }

    private float shieldRemainingSeconds() {
        return cooldownSeconds(this.shieldIcon, Math.round(SHIELD_STUN_SECONDS * 20.0F));
    }

    /* --------------------------------------------------------------- render */

    @Override
    protected void renderCustom(DrawContext context, TextRenderer textRenderer, int x, int y) {
        if (textRenderer == null || (mc.player == null && !editorMode())) {
            return;
        }
        boolean editor = editorMode();
        List<CooldownRow> rows = collectRows(editor);
        if (rows.isEmpty()) {
            return;
        }
        int top = y;
        if (isLabelShown()) {
            RenderUtils.text(context, textRenderer, label(), x + 9.0F, y + 4.0F, getTextColor(), false);
            top += LINE + 2;
        }
        float rowY = top;
        for (CooldownRow row : rows) {
            drawRow(context, textRenderer, x, rowY, row);
            rowY += ROW_HEIGHT + ROW_GAP;
        }
    }

    private void drawRow(DrawContext context, TextRenderer textRenderer, int x, float y, CooldownRow row) {
        boolean active = row.remaining > 0.02F;
        int accent = ColorUtils.rgb(row.rgb);
        float fraction = row.total <= 0.0F ? 0.0F
                : MathHelper.clamp(row.remaining / row.total, 0.0F, 1.0F);
        if (isBackgroundShown()) {
            RenderUtils.roundedRect(context, x, y, ROW_WIDTH, ROW_HEIGHT, CORNER, Theme.cardBg());
            if (active) {
                RenderUtils.roundedRect(context, x, y, ROW_WIDTH, ROW_HEIGHT, CORNER,
                        ColorUtils.rgba(row.rgb, 16));
                RenderUtils.roundedBorder(context, x, y, ROW_WIDTH, ROW_HEIGHT, CORNER, 1.0F,
                        ColorUtils.rgba(row.rgb, 150));
            } else {
                RenderUtils.roundedRect(context, x, y, ROW_WIDTH, ROW_HEIGHT, CORNER,
                        ColorUtils.rgba(0x9BE7C4, 8));
                RenderUtils.roundedBorder(context, x, y, ROW_WIDTH, ROW_HEIGHT, CORNER, 1.0F,
                        Theme.border());
            }
        }
        if (mc.world != null) {
            context.drawItem(row.icon, x + 5, Math.round(y) + 3);
        }
        String timeText = active ? String.format(Locale.ROOT, "%.1fs", row.remaining) : "Ready";
        float timeWidth = RenderUtils.boldWidth(textRenderer, timeText);
        float labelX = x + 25.0F;
        float timeX = x + ROW_WIDTH - 7.0F - timeWidth;
        String label = RenderUtils.fitBold(textRenderer, row.label,
                Math.max(24.0F, timeX - 5.0F - labelX));
        RenderUtils.boldText(context, textRenderer, label, labelX, y + 4.0F, 0xFFFFFFFF, true);
        RenderUtils.boldText(context, textRenderer, timeText, timeX, y + 4.0F,
                active ? ColorUtils.lerp(accent, 0xFFFFFFFF, 0.15F) : 0xFF9BE7C4, true);

        float barX = x + 25.0F;
        float barY = y + 16.0F;
        float barWidth = ROW_WIDTH - 25.0F - 7.0F;
        RenderUtils.roundedRect(context, barX, barY, barWidth, 3.0F, 1.5F, ColorUtils.rgba(0xFFFFFF, 26));
        if (fraction > 0.01F) {
            RenderUtils.roundedHorizontalGradient(context, barX, barY,
                    Math.max(2.0F, barWidth * fraction), 3.0F, 1.5F, accent,
                    ColorUtils.lerp(accent, 0xFFFFFFFF, 0.45F));
        }
    }

    private record CooldownRow(ItemStack icon, String label, float remaining, float total, int rgb) {
    }
}

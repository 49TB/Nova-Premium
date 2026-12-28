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
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Armour durability card with numeric durability and percentage warnings.
 * <p>
 * Every equipped armour slot is shown as a compact row with the real item icon, the piece
 * name, its remaining/max durability, a colour-graded percentage and a thin durability bar.
 * When any equipped piece falls below the warning threshold (20% by default), that row and
 * the whole card pulse red with a soft crimson glow. Empty slots keep their place with a
 * muted dash unless {@code Hide Empty Slots} is on, and the HUD editor previews all four
 * slots (with sample wear on empty ones) so the card can be placed before gearing up.
 */
public final class ArmorDurabilityHudModule extends HudModule {
    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String[] SLOT_NAMES = {"Helmet", "Chestplate", "Leggings", "Boots"};
    private static final float[] SAMPLE_FRACTIONS = {0.82F, 0.61F, 0.14F, 1.0F};
    private static final int[] SAMPLE_MAX = {363, 528, 495, 429};

    private static final int CARD_WIDTH = 194;
    private static final int ICON = 16;
    private static final int ROW = 20;
    private static final int ROW_GAP = 2;
    private static final int PAD = 7;
    private static final float CORNER = 8.0F;
    private static final int WARNING_RGB = 0xFF3B4E;
    private static final int GREEN = 0xFF5BE38A;
    private static final int AMBER = 0xFFFFC857;
    private static final int RED = 0xFFFF5D5D;
    private static final int EMPTY_FILL = 0x14FFFFFF;
    private static final int EMPTY_BORDER = 0x1FFFFFFF;
    private static final int EMPTY_TEXT = 0x66FFFFFF;

    private final SliderSetting warningThreshold =
            addSetting(new SliderSetting("Warning Threshold", 0.05F, 0.50F, 0.20F, true, 0.01F));
    private final BooleanSetting hideEmpty = addSetting(new BooleanSetting("Hide Empty Slots", false));
    private final BooleanSetting showNames = addSetting(new BooleanSetting("Show Piece Names", true));

    private final ItemStack[] sampleIcons = {
            new ItemStack(Items.DIAMOND_HELMET),
            new ItemStack(Items.DIAMOND_CHESTPLATE),
            new ItemStack(Items.DIAMOND_LEGGINGS),
            new ItemStack(Items.DIAMOND_BOOTS)
    };

    public ArmorDurabilityHudModule() {
        super("Armor Durability", Category.OVERLAY,
                "Armour durability numbers, percentages and pulsing low-durability warnings.", false);
    }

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
        int rows = Math.max(1, collectRows(editorMode()).size());
        int height = PAD * 2 + rows * ROW + (rows - 1) * ROW_GAP;
        return Math.max(1, height - PADDING * 2);
    }

    private boolean editorMode() {
        return mc != null && mc.currentScreen instanceof HudEditorScreen;
    }

    /* --------------------------------------------------------------- rows */

    private List<ArmorRow> collectRows(boolean editor) {
        List<ArmorRow> rows = new ArrayList<>();
        if (mc.player == null) {
            if (editor) {
                for (int i = 0; i < SLOTS.length; i++) {
                    rows.add(sampleRow(i));
                }
            }
            return rows;
        }
        boolean hide = this.hideEmpty.getValue();
        for (int i = 0; i < SLOTS.length; i++) {
            ItemStack stack = mc.player.getEquippedStack(SLOTS[i]);
            if (stack == null || stack.isEmpty()) {
                if (hide && !editor) {
                    continue;
                }
                rows.add(editor ? sampleRow(i) : ArmorRow.empty(SLOT_NAMES[i]));
                continue;
            }
            if (!stack.isDamageable()) {
                rows.add(new ArmorRow(stack, SLOT_NAMES[i], -1, 0, 1.0F));
                continue;
            }
            int max = Math.max(1, stack.getMaxDamage());
            int remaining = MathHelper.clamp(max - stack.getDamage(), 0, max);
            rows.add(new ArmorRow(stack, SLOT_NAMES[i], remaining, max, remaining / (float) max));
        }
        if (rows.isEmpty() && editor) {
            rows.add(sampleRow(0));
        }
        return rows;
    }

    private ArmorRow sampleRow(int index) {
        int max = SAMPLE_MAX[index];
        float fraction = SAMPLE_FRACTIONS[index];
        int remaining = Math.round(max * fraction);
        return new ArmorRow(this.sampleIcons[index], SLOT_NAMES[index], remaining, max, fraction);
    }

    /* --------------------------------------------------------------- render */

    @Override
    protected void renderCustom(DrawContext context, TextRenderer textRenderer, int x, int y) {
        boolean editor = editorMode();
        if (textRenderer == null || (mc.player == null && !editor)) {
            return;
        }
        List<ArmorRow> rows = collectRows(editor);
        if (rows.isEmpty()) {
            return;
        }
        long now = Util.getMeasuringTimeMs();
        float threshold = this.warningThreshold.getValue();
        boolean warning = false;
        for (ArmorRow row : rows) {
            if (row.isDamaged() && row.fraction < threshold) {
                warning = true;
                break;
            }
        }
        float pulse = 0.5F + 0.5F * (float) Math.sin(now / 155.0D);

        int top = y;
        if (isLabelShown()) {
            RenderUtils.text(context, textRenderer, label(), x + 9.0F, y + 4.0F, getTextColor(), false);
            top += LINE + 2;
        }
        int height = PAD * 2 + rows.size() * ROW + (rows.size() - 1) * ROW_GAP;

        if (isBackgroundShown()) {
            if (warning) {
                RenderUtils.glow(context, x, top, CARD_WIDTH, height, CORNER,
                        ColorUtils.rgba(WARNING_RGB, Math.round(46.0F + 38.0F * pulse)), 3, 3.5F);
            }
            int fill = warning
                    ? ColorUtils.lerp(Theme.cardBg(), ColorUtils.rgba(WARNING_RGB, 48), 0.18F)
                    : Theme.cardBg();
            RenderUtils.roundedRect(context, x, top, CARD_WIDTH, height, CORNER, fill);
            if (warning) {
                RenderUtils.roundedBorder(context, x, top, CARD_WIDTH, height, CORNER, 1.0F,
                        ColorUtils.rgba(WARNING_RGB, Math.round(135.0F + 90.0F * pulse)));
            } else {
                RenderUtils.roundedBorderGradient(context, x, top, CARD_WIDTH, height, CORNER, 1.0F,
                        Theme.accentBorder(120), Theme.right(120));
            }
        }

        float rowY = top + PAD;
        for (ArmorRow row : rows) {
            drawRow(context, textRenderer, x, rowY, row, threshold, warning, pulse);
            rowY += ROW + ROW_GAP;
        }
    }

    private void drawRow(DrawContext context, TextRenderer textRenderer, int x, float rowY,
                         ArmorRow row, float threshold, boolean cardWarning, float pulse) {
        boolean pieceWarning = row.isDamaged() && row.fraction < threshold;
        if (pieceWarning) {
            RenderUtils.roundedRect(context, x + 4.0F, rowY - 1.0F, CARD_WIDTH - 8.0F, ROW,
                    5.0F, ColorUtils.rgba(WARNING_RGB, Math.round(18.0F + 28.0F * pulse)));
            RenderUtils.roundedBorder(context, x + 4.0F, rowY - 1.0F, CARD_WIDTH - 8.0F, ROW,
                    5.0F, 1.0F, ColorUtils.rgba(WARNING_RGB, Math.round(85.0F + 90.0F * pulse)));
        }

        float iconX = x + PAD;
        float iconY = rowY + 1.0F;
        if (row.icon.isEmpty()) {
            RenderUtils.roundedRect(context, iconX + 1.0F, iconY + 1.0F, ICON - 2.0F, ICON - 2.0F,
                    3.0F, EMPTY_FILL);
            RenderUtils.roundedBorder(context, iconX + 1.0F, iconY + 1.0F, ICON - 2.0F, ICON - 2.0F,
                    3.0F, 1.0F, EMPTY_BORDER);
        } else if (mc.world != null) {
            context.drawItem(row.icon, Math.round(iconX), Math.round(iconY));
        }

        String percentText = row.isDamaged() ? Math.round(row.fraction * 100.0F) + "%" : "--";
        String numericText = row.isDamaged()
                ? String.format(Locale.ROOT, "%d/%d", row.remaining, row.max)
                : (row.isEmpty() ? "" : "Unbreakable");
        float percentWidth = RenderUtils.boldWidth(textRenderer, percentText);
        float percentX = x + CARD_WIDTH - PAD - percentWidth;
        float numericWidth = numericText.isEmpty() ? 0.0F : RenderUtils.textWidth(textRenderer, numericText);
        float numericX = percentX - 6.0F - numericWidth;
        float textX = x + PAD + ICON + 4.0F;
        int accent = ColorUtils.rgb(Theme.primary());

        if (this.showNames.getValue()) {
            float nameRoom = Math.max(16.0F, (numericText.isEmpty() ? percentX : numericX) - 4.0F - textX);
            RenderUtils.text(context, textRenderer,
                    RenderUtils.fit(textRenderer, row.name, nameRoom),
                    textX, rowY + 2.0F, ColorUtils.rgba(0xD5DCE8, 228), false);
        }
        if (!numericText.isEmpty()) {
            RenderUtils.text(context, textRenderer, numericText, numericX, rowY + 2.0F,
                    pieceWarning ? ColorUtils.lerp(0xFFFFB0B8, 0xFFFF6B78, pulse)
                            : ColorUtils.rgba(0x9AA6B6, 230), false);
        }
        int percentColor = pieceWarning
                ? ColorUtils.lerp(0xFFFFA3AC, 0xFFFF3B4E, pulse)
                : (row.isDamaged() ? durabilityColor(row.fraction) : EMPTY_TEXT);
        RenderUtils.boldText(context, textRenderer, percentText, percentX, rowY + 2.0F,
                percentColor, pieceWarning);

        if (row.isDamaged()) {
            float barX = textX;
            float barY = rowY + 14.5F;
            float barWidth = CARD_WIDTH - PAD - barX;
            RenderUtils.roundedRect(context, barX, barY, barWidth, 2.5F, 1.25F,
                    ColorUtils.rgba(0xFFFFFF, 22));
            float fillWidth = Math.max(1.5F, barWidth * MathHelper.clamp(row.fraction, 0.0F, 1.0F));
            int barColor = pieceWarning
                    ? ColorUtils.lerp(0xFFFF8A95, 0xFFFF3B4E, pulse)
                    : durabilityColor(row.fraction);
            RenderUtils.roundedRect(context, barX, barY, fillWidth, 2.5F, 1.25F, barColor);
        } else if (!row.isEmpty() && this.showNames.getValue()) {
            // Keep a faint accent tick so non-damageable pieces (a carved pumpkin) still read as fine.
            RenderUtils.roundedRect(context, textX, rowY + 14.5F, 14.0F, 2.5F, 1.25F,
                    ColorUtils.scaleAlpha(accent, 0.55F));
        }
        if (cardWarning && !pieceWarning) {
            // Card-level pulse stays visible on healthy rows through the border only.
            RenderUtils.roundedRect(context, x + 4.0F, rowY - 1.0F, 1.5F, ROW, 0.75F,
                    ColorUtils.rgba(WARNING_RGB, Math.round(90.0F + 80.0F * pulse)));
        }
    }

    /** Green above half, amber around a third, red near breaking. */
    private static int durabilityColor(float fraction) {
        float value = MathHelper.clamp(fraction, 0.0F, 1.0F);
        return value >= 0.5F
                ? ColorUtils.lerp(AMBER, GREEN, (value - 0.5F) * 2.0F)
                : ColorUtils.lerp(RED, AMBER, value * 2.0F);
    }

    private record ArmorRow(ItemStack icon, String name, int remaining, int max, float fraction) {
        private static ArmorRow empty(String name) {
            return new ArmorRow(ItemStack.EMPTY, name, 0, 0, 1.0F);
        }

        private boolean isEmpty() {
            return this.icon.isEmpty();
        }

        private boolean isDamaged() {
            return this.max > 0;
        }
    }
}

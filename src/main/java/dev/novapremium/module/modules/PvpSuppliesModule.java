package dev.novapremium.module.modules;

import dev.novapremium.gui.HudEditorScreen;
import dev.novapremium.hud.HudModule;
import dev.novapremium.module.Category;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.ModeSetting;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.Theme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Util;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Compact Crystal, Anchor and Mace PvP supply counter.
 * <p>
 * Scans the main inventory (hotbar included) and the offhand every tick and shows crisp
 * 16x16 item icons with bold count badges inside a frosted-glass card. Totems stay visible
 * even at zero, and while the player is in survival or adventure a totem count of one or
 * less lights the totem slot with a pulsing crimson warning.
 */
public final class PvpSuppliesModule extends HudModule {
    private static final int ICON = 16;
    private static final int COUNT_GAP = 3;
    private static final int PAD_X = 7;
    private static final int PAD_Y = 6;
    private static final int CELL_GAP = 12;
    private static final int ROW_GAP = 3;
    private static final int ROW_STRIDE = ICON + ROW_GAP;
    private static final float CORNER = 8.0F;

    private static final int TOTEM = 0;
    private static final int[] SAMPLE_COUNTS = {2, 64, 12, 64, 32, 16, 8};

    private static final int WARNING_RGB = 0xFF3B5C;

    private final ModeSetting layout = addSetting(new ModeSetting("Layout", 0, "Horizontal", "Vertical"));
    private final BooleanSetting lowTotemAlert = addSetting(new BooleanSetting("Low Totem Alert", true));
    private final BooleanSetting hideEmpty = addSetting(new BooleanSetting("Hide Empty Items", false));
    private final BooleanSetting totems = addSetting(new BooleanSetting("Totems", true));
    private final BooleanSetting crystals = addSetting(new BooleanSetting("Crystals", true));
    private final BooleanSetting anchors = addSetting(new BooleanSetting("Anchors", true));
    private final BooleanSetting glowstone = addSetting(new BooleanSetting("Glowstone", true));
    private final BooleanSetting goldenApples = addSetting(new BooleanSetting("Golden Apples", true));
    private final BooleanSetting xpBottles = addSetting(new BooleanSetting("XP Bottles", false));
    private final BooleanSetting windCharges = addSetting(new BooleanSetting("Wind Charges", true));

    private final Entry[] entries = {
            new Entry(this.totems, Items.TOTEM_OF_UNDYING, null),
            new Entry(this.crystals, Items.END_CRYSTAL, null),
            new Entry(this.anchors, Items.RESPAWN_ANCHOR, null),
            new Entry(this.glowstone, Items.GLOWSTONE, null),
            new Entry(this.goldenApples, Items.GOLDEN_APPLE, Items.ENCHANTED_GOLDEN_APPLE),
            new Entry(this.xpBottles, Items.EXPERIENCE_BOTTLE, null),
            new Entry(this.windCharges, Items.WIND_CHARGE, null)
    };
    private final int[] counts = new int[this.entries.length];

    public PvpSuppliesModule() {
        super("PvP Supplies", Category.OVERLAY,
                "Totem, crystal, anchor, glowstone, gapple, XP and wind charge counter with a low totem alert.", true);
    }

    /* ------------------------------------------------------------ lifecycle */

    @Override
    public void onTick() {
        Arrays.fill(this.counts, 0);
        if (mc.player == null) {
            return;
        }
        PlayerInventory inventory = mc.player.getInventory();
        if (inventory != null) {
            for (ItemStack stack : inventory.getMainStacks()) {
                addStack(stack);
            }
        }
        addStack(mc.player.getOffHandStack());
    }

    private void addStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        for (int i = 0; i < this.entries.length; i++) {
            Entry entry = this.entries[i];
            if (stack.isOf(entry.item) || entry.secondary != null && stack.isOf(entry.secondary)) {
                this.counts[i] += stack.getCount();
            }
        }
    }

    @Override
    public void onDisconnect() {
        Arrays.fill(this.counts, 0);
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
        boolean editor = editorMode();
        return Math.max(1, cardWidth(visibleEntries(editor), isVertical(), editor) - PADDING * 2);
    }

    @Override
    protected int getContentHeight() {
        return Math.max(1, cardHeight(visibleEntries(editorMode()), isVertical()) - PADDING * 2);
    }

    private boolean editorMode() {
        return mc != null && mc.currentScreen instanceof HudEditorScreen;
    }

    private boolean isVertical() {
        return "Vertical".equals(this.layout.getValue());
    }

    private List<Integer> visibleEntries(boolean editor) {
        List<Integer> visible = new ArrayList<>();
        for (int i = 0; i < this.entries.length; i++) {
            Entry entry = this.entries[i];
            if (!entry.toggle.getValue()) {
                continue;
            }
            int count = countFor(i, editor);
            if (!editor && this.hideEmpty.getValue() && count <= 0 && i != TOTEM) {
                continue;
            }
            visible.add(i);
        }
        // Keep a preview cell in the editor even when every toggle is off, so the element
        // still has a grab area for dragging.
        if (editor && visible.isEmpty()) {
            visible.add(TOTEM);
        }
        return visible;
    }

    private int countFor(int index, boolean editor) {
        if (mc.player == null) {
            return editor ? SAMPLE_COUNTS[index] : 0;
        }
        return this.counts[index];
    }

    private int cardWidth(List<Integer> visible, boolean vertical, boolean editor) {
        if (visible.isEmpty()) {
            return PAD_X * 2 + ICON;
        }
        if (!vertical) {
            float width = PAD_X * 2.0F + CELL_GAP * (visible.size() - 1);
            for (int index : visible) {
                width += ICON + COUNT_GAP + countWidth(countText(countFor(index, editor)));
            }
            return Math.round(width);
        }
        float maxCountWidth = 0.0F;
        for (int index : visible) {
            maxCountWidth = Math.max(maxCountWidth, countWidth(countText(countFor(index, editor))));
        }
        return Math.round(PAD_X * 2.0F + ICON + COUNT_GAP + maxCountWidth);
    }

    private static int cardHeight(List<Integer> visible, boolean vertical) {
        if (visible.isEmpty() || !vertical) {
            return PAD_Y * 2 + ICON;
        }
        return PAD_Y * 2 + visible.size() * ICON + (visible.size() - 1) * ROW_GAP;
    }

    private static String countText(int count) {
        if (count <= 0) {
            return "0";
        }
        return count > 999 ? "999+" : Integer.toString(count);
    }

    private static float countWidth(String text) {
        TextRenderer textRenderer = mc == null ? null : mc.textRenderer;
        if (textRenderer == null) {
            return text.length() * 7.0F;
        }
        return RenderUtils.boldWidth(textRenderer, text);
    }

    /* --------------------------------------------------------------- render */

    @Override
    protected void renderCustom(DrawContext context, TextRenderer textRenderer, int x, int y) {
        boolean editor = editorMode();
        if ((mc.player == null && !editor) || textRenderer == null) {
            return;
        }
        List<Integer> visible = visibleEntries(editor);
        if (visible.isEmpty()) {
            return;
        }
        boolean vertical = isVertical();
        int width = cardWidth(visible, vertical, editor);
        int height = cardHeight(visible, vertical);
        int top = y;
        if (isLabelShown()) {
            RenderUtils.text(context, textRenderer, label(), x + 8.0F, y + 4.0F, getTextColor(), false);
            top += LINE + 2;
        }
        long now = Util.getMeasuringTimeMs();
        if (isBackgroundShown()) {
            RenderUtils.roundedRect(context, x, top, width, height, CORNER, Theme.cardBg());
            RenderUtils.roundedBorderGradient(context, x, top, width, height, CORNER, 1.0F,
                    Theme.accentBorder(115), Theme.right(115));
        }
        if (vertical) {
            renderVertical(context, textRenderer, visible, editor, x, top, width, now);
        } else {
            renderHorizontal(context, textRenderer, visible, editor, x, top, height, now);
        }
    }

    private void renderHorizontal(DrawContext context, TextRenderer textRenderer, List<Integer> visible,
                                  boolean editor, int x, int top, int height, long now) {
        float cursor = x + PAD_X;
        for (int index : visible) {
            Entry entry = this.entries[index];
            int count = countFor(index, editor);
            String countText = countText(count);
            float cellWidth = ICON + COUNT_GAP + countWidth(countText);
            boolean warning = lowTotemWarning(index, count);
            if (warning) {
                drawWarningCell(context, cursor - 2.0F, top + 3.0F, cellWidth + 4.0F, height - 6.0F, now);
            }
            float itemY = top + PAD_Y;
            drawIcon(context, entry.icon, cursor, itemY);
            int textColor = warning
                    ? ColorUtils.lerp(0xFFFF8FA3, WARNING_RGB, pulse(now))
                    : 0xFFFFFFFF;
            RenderUtils.boldText(context, textRenderer, countText, cursor + ICON + COUNT_GAP,
                    itemY + 4.0F, textColor, true);
            cursor += cellWidth + CELL_GAP;
        }
    }

    private void renderVertical(DrawContext context, TextRenderer textRenderer, List<Integer> visible,
                                boolean editor, int x, int top, int width, long now) {
        float maxCountWidth = 0.0F;
        for (int index : visible) {
            maxCountWidth = Math.max(maxCountWidth, countWidth(countText(countFor(index, editor))));
        }
        float rowX = x + PAD_X;
        float right = rowX + ICON + COUNT_GAP + maxCountWidth;
        float rowY = top + PAD_Y;
        for (int index : visible) {
            Entry entry = this.entries[index];
            int count = countFor(index, editor);
            String countText = countText(count);
            boolean warning = lowTotemWarning(index, count);
            if (warning) {
                drawWarningCell(context, x + 4.0F, rowY - 2.0F, width - 8.0F, ICON + 4.0F, now);
            }
            drawIcon(context, entry.icon, rowX, rowY);
            int textColor = warning
                    ? ColorUtils.lerp(0xFFFF8FA3, WARNING_RGB, pulse(now))
                    : 0xFFFFFFFF;
            RenderUtils.boldText(context, textRenderer, countText,
                    right - RenderUtils.boldWidth(textRenderer, countText), rowY + 4.0F, textColor, true);
            rowY += ROW_STRIDE;
        }
    }

    /** Item glyphs need a loaded world; outside one (no player) only the count badges draw. */
    private void drawIcon(DrawContext context, ItemStack icon, float x, float y) {
        if (mc.player == null || mc.world == null) {
            return;
        }
        context.drawItem(icon, Math.round(x), Math.round(y));
    }

    private boolean lowTotemWarning(int index, int count) {
        return index == TOTEM && this.totems.getValue() && this.lowTotemAlert.getValue()
                && count <= 1 && survivalLike();
    }

    private boolean survivalLike() {
        if (mc.interactionManager != null) {
            GameMode mode = mc.interactionManager.getCurrentGameMode();
            if (mode != null) {
                return mode.isSurvivalLike();
            }
        }
        return mc.player != null && !mc.player.isCreative() && !mc.player.isSpectator();
    }

    private void drawWarningCell(DrawContext context, float x, float y, float width, float height, long now) {
        float pulse = pulse(now);
        RenderUtils.roundedRect(context, x, y, width, height, 5.0F,
                ColorUtils.rgba(WARNING_RGB, Math.round(32.0F + 34.0F * pulse)));
        RenderUtils.roundedBorder(context, x, y, width, height, 5.0F, 1.0F,
                ColorUtils.rgba(WARNING_RGB, Math.round(130.0F + 100.0F * pulse)));
    }

    private static float pulse(long now) {
        return 0.5F + 0.5F * (float) Math.sin(now / 240.0D);
    }

    /** One counted supply entry with its own ClickGUI toggle. */
    private static final class Entry {
        private final BooleanSetting toggle;
        private final Item item;
        private final Item secondary;
        private final ItemStack icon;

        private Entry(BooleanSetting toggle, Item item, Item secondary) {
            this.toggle = toggle;
            this.item = item;
            this.secondary = secondary;
            this.icon = new ItemStack(item);
        }
    }
}

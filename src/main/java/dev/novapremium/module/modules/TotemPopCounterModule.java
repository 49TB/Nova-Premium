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
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Per-player totem pop tracker and remaining-totem HUD card.
 * <p>
 * The client network handler forwards every entity status packet with status {@code 35}
 * (the vanilla "totem used" status) to {@link #onTotemPop(Entity)}. Each player's pop count
 * is kept for the session, shown in the draggable card sorted by the most recent pop, and
 * announced with a clean top-centre pill that eases in and fades out. The card also keeps a
 * live count of every Totem of Undying in your inventory and offhand, with a pulsing red
 * warning while a survival player has one or none left.
 */
public final class TotemPopCounterModule extends HudModule {
    /** Vanilla entity status byte sent when a living entity pops a Totem of Undying. */
    public static final byte TOTEM_POP_STATUS = 35;

    private static final int CARD_WIDTH = 178;
    private static final int ICON = 16;
    private static final int ROW = 16;
    private static final int ROW_GAP = 2;
    private static final int PAD = 7;
    private static final float CORNER = 8.0F;
    private static final int WARNING_RGB = 0xFF3B4E;
    private static final int MAX_NOTICES = 5;

    private final BooleanSetting popNotifications = addSetting(new BooleanSetting("Pop Notifications", true));
    private final SliderSetting notificationDuration =
            addSetting(new SliderSetting("Notification Duration", 1.5F, 8.0F, 4.0F, false, 0.5F));
    private final SliderSetting maxPlayers =
            addSetting(new SliderSetting("Max Players", 1.0F, 8.0F, 5.0F, false, 1.0F));
    private final BooleanSetting showOwn = addSetting(new BooleanSetting("Show Own Totems", true));

    private final ItemStack totemIcon = new ItemStack(Items.TOTEM_OF_UNDYING);
    // Entity status packets are applied on the client main thread, so plain collections are safe.
    private final Map<UUID, PopEntry> tracked = new HashMap<>();
    private final List<PopNotice> notices = new ArrayList<>();

    private int ownTotems;

    public TotemPopCounterModule() {
        super("Totem Pop Counter", Category.COMBAT,
                "Tracks totem pops per player with pop alerts and your remaining totems.", true);
    }

    /* ------------------------------------------------------------ lifecycle */

    /** Called from the network handler for an entity status {@code 35} packet. */
    public void onTotemPop(Entity entity) {
        if (!isEnabled() || !(entity instanceof PlayerEntity player)) {
            return;
        }
        long now = Util.getMeasuringTimeMs();
        UUID id = player.getUuid();
        String name = player.getName().getString();
        PopEntry entry = this.tracked.computeIfAbsent(id, key -> new PopEntry(name));
        entry.name = name;
        entry.pops++;
        entry.lastPopMs = now;
        if (this.popNotifications.getValue() && mc.player != null && !(mc.currentScreen instanceof HudEditorScreen)) {
            // One live notice per player: a second pop refreshes the same pill with the new total.
            this.notices.removeIf(notice -> notice.id.equals(id));
            this.notices.add(new PopNotice(id, name, entry.pops, now));
            while (this.notices.size() > MAX_NOTICES) {
                this.notices.remove(0);
            }
        }
    }

    @Override
    public void onTick() {
        int count = 0;
        if (mc.player != null) {
            PlayerInventory inventory = mc.player.getInventory();
            if (inventory != null) {
                for (ItemStack stack : inventory.getMainStacks()) {
                    if (stack.isOf(Items.TOTEM_OF_UNDYING)) {
                        count += stack.getCount();
                    }
                }
            }
            ItemStack offhand = mc.player.getOffHandStack();
            if (offhand.isOf(Items.TOTEM_OF_UNDYING)) {
                count += offhand.getCount();
            }
        }
        this.ownTotems = count;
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
        this.tracked.clear();
        this.notices.clear();
        this.ownTotems = 0;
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
        int rows = visibleRowCount(editorMode());
        int height = PAD * 2 + rows * ROW + Math.max(0, rows - 1) * ROW_GAP;
        return Math.max(1, height - PADDING * 2);
    }

    private boolean editorMode() {
        return mc != null && mc.currentScreen instanceof HudEditorScreen;
    }

    private int visibleRowCount(boolean editor) {
        int rows = (this.showOwn.getValue() ? 1 : 0) + displayPlayers(editor).size();
        return Math.max(1, rows);
    }

    private List<PlayerRow> displayPlayers(boolean editor) {
        List<PopEntry> entries = new ArrayList<>(this.tracked.values());
        entries.sort(Comparator.comparingLong((PopEntry entry) -> entry.lastPopMs).reversed());
        int limit = Math.max(1, Math.round(this.maxPlayers.getValue()));
        List<PlayerRow> rows = new ArrayList<>();
        for (PopEntry entry : entries) {
            if (rows.size() >= limit) {
                break;
            }
            rows.add(new PlayerRow(entry.name, entry.pops));
        }
        if (editor && rows.isEmpty()) {
            rows.add(new PlayerRow("Steve", 3));
            rows.add(new PlayerRow("Alex", 1));
        }
        return rows;
    }

    /* --------------------------------------------------------------- render */

    @Override
    protected void renderCustom(DrawContext context, TextRenderer textRenderer, int x, int y) {
        boolean editor = editorMode();
        if (textRenderer == null || (mc.player == null && !editor)) {
            return;
        }
        long now = Util.getMeasuringTimeMs();
        int top = y;
        if (isLabelShown()) {
            RenderUtils.text(context, textRenderer, label(), x + 9.0F, y + 4.0F, getTextColor(), false);
            top += LINE + 2;
        }

        List<PlayerRow> players = displayPlayers(editor);
        boolean own = this.showOwn.getValue();
        int rows = Math.max(1, (own ? 1 : 0) + players.size());
        int height = PAD * 2 + rows * ROW + (rows - 1) * ROW_GAP;
        boolean warning = own && ownTotemWarning();
        float pulse = 0.5F + 0.5F * (float) Math.sin(now / 220.0D);

        if (isBackgroundShown()) {
            if (warning) {
                RenderUtils.glow(context, x, top, CARD_WIDTH, height, CORNER,
                        ColorUtils.rgba(WARNING_RGB, Math.round(42.0F + 30.0F * pulse)), 3, 3.0F);
            }
            int fill = warning
                    ? ColorUtils.lerp(Theme.cardBg(), ColorUtils.rgba(WARNING_RGB, 46), 0.20F)
                    : Theme.cardBg();
            RenderUtils.roundedRect(context, x, top, CARD_WIDTH, height, CORNER, fill);
            if (warning) {
                RenderUtils.roundedBorder(context, x, top, CARD_WIDTH, height, CORNER, 1.0F,
                        ColorUtils.rgba(WARNING_RGB, Math.round(130.0F + 85.0F * pulse)));
            } else {
                RenderUtils.roundedBorderGradient(context, x, top, CARD_WIDTH, height, CORNER, 1.0F,
                        Theme.accentBorder(120), Theme.right(120));
            }
        }

        float rowY = top + PAD;
        if (own) {
            drawOwnRow(context, textRenderer, x, rowY, editor, now, pulse, warning);
            rowY += ROW + ROW_GAP;
        }
        if (players.isEmpty() && !own) {
            RenderUtils.text(context, textRenderer, "No totem pops yet", x + PAD, rowY + 4.0F,
                    ColorUtils.rgba(0xB0BAC9, 220), false);
        }
        int accent = ColorUtils.rgb(Theme.primary());
        for (PlayerRow player : players) {
            float countWidth = RenderUtils.boldWidth(textRenderer, "x" + player.pops);
            float nameWidth = Math.max(20.0F, CARD_WIDTH - PAD * 2.0F - countWidth - 8.0F);
            RenderUtils.boldText(context, textRenderer,
                    RenderUtils.fitBold(textRenderer, player.name, nameWidth),
                    x + PAD, rowY + 4.0F, 0xFFFFFFFF, true);
            RenderUtils.boldText(context, textRenderer, "x" + player.pops,
                    x + CARD_WIDTH - PAD - countWidth, rowY + 4.0F, accent, true);
            rowY += ROW + ROW_GAP;
        }

        if (!editor) {
            drawNotifications(context, textRenderer, now);
        }
    }

    private void drawOwnRow(DrawContext context, TextRenderer textRenderer, int x, float rowY,
                            boolean editor, long now, float pulse, boolean warning) {
        int count = editor && mc.player == null ? 2 : this.ownTotems;
        if (warning) {
            RenderUtils.roundedRect(context, x + 4.0F, rowY - 1.0F, CARD_WIDTH - 8.0F, ROW,
                    5.0F, ColorUtils.rgba(WARNING_RGB, Math.round(16.0F + 26.0F * pulse)));
            RenderUtils.roundedBorder(context, x + 4.0F, rowY - 1.0F, CARD_WIDTH - 8.0F, ROW,
                    5.0F, 1.0F, ColorUtils.rgba(WARNING_RGB, Math.round(80.0F + 90.0F * pulse)));
        }
        if (mc.world != null) {
            context.drawItem(this.totemIcon, x + PAD, Math.round(rowY));
        }
        RenderUtils.text(context, textRenderer, "Your Totems", x + PAD + ICON + 4.0F, rowY + 4.0F,
                getTextColor(), false);
        String value = Integer.toString(count);
        float valueWidth = RenderUtils.boldWidth(textRenderer, value);
        int valueColor = warning
                ? ColorUtils.lerp(0xFFFF9AA4, WARNING_RGB, pulse)
                : ColorUtils.rgb(Theme.primary());
        RenderUtils.boldText(context, textRenderer, value,
                x + CARD_WIDTH - PAD - valueWidth, rowY + 4.0F, valueColor, true);
    }

    private boolean ownTotemWarning() {
        if (mc.player == null) {
            return false;
        }
        if (mc.interactionManager != null) {
            GameMode mode = mc.interactionManager.getCurrentGameMode();
            if (mode != null) {
                return mode.isSurvivalLike() && this.ownTotems <= 1;
            }
        }
        return !mc.player.isCreative() && !mc.player.isSpectator() && this.ownTotems <= 1;
    }

    /* -------------------------------------------------------- notifications */

    private void drawNotifications(DrawContext context, TextRenderer textRenderer, long now) {
        if (!this.popNotifications.getValue() || this.notices.isEmpty()) {
            if (!this.popNotifications.getValue()) {
                this.notices.clear();
            }
            return;
        }
        long duration = Math.max(500L, Math.round(this.notificationDuration.getValue() * 1000.0F));
        this.notices.removeIf(notice -> now - notice.timeMs > duration);
        if (this.notices.isEmpty()) {
            return;
        }
        int screenWidth = context.getScaledWindowWidth();
        int accent = ColorUtils.rgb(Theme.primary());
        float y = 8.0F;
        for (PopNotice notice : this.notices) {
            long age = now - notice.timeMs;
            float fadeIn = MathHelper.clamp(age / 170.0F, 0.0F, 1.0F);
            float fadeOut = MathHelper.clamp((duration - age) / 420.0F, 0.0F, 1.0F);
            float alpha = Math.min(fadeIn, fadeOut);
            if (alpha <= 0.01F) {
                y += 26.0F;
                continue;
            }
            String suffix = " popped a totem ";
            String count = "x" + notice.pops;
            float textWidth = RenderUtils.boldWidth(textRenderer, notice.name)
                    + RenderUtils.textWidth(textRenderer, suffix)
                    + RenderUtils.boldWidth(textRenderer, count);
            float width = Math.max(172.0F, 5.0F + ICON + 5.0F + textWidth + 9.0F);
            float x = Math.round((screenWidth - width) / 2.0F);
            float slide = (1.0F - easeOut(fadeIn)) * -8.0F;
            float rowY = y + slide;
            int fill = ColorUtils.scaleAlpha(ColorUtils.rgba(0x0B0C10, 232), alpha);
            RenderUtils.roundedRect(context, x, rowY, width, 22.0F, 7.0F, fill);
            RenderUtils.roundedBorderGradient(context, x, rowY, width, 22.0F, 7.0F, 1.0F,
                    ColorUtils.scaleAlpha(Theme.left(205), alpha),
                    ColorUtils.scaleAlpha(Theme.right(205), alpha));
            if (mc.world != null) {
                context.drawItem(this.totemIcon, Math.round(x) + 5, Math.round(rowY) + 3);
            }
            float textX = x + 5.0F + ICON + 5.0F;
            RenderUtils.boldText(context, textRenderer, notice.name, textX, rowY + 7.0F,
                    ColorUtils.scaleAlpha(0xFFFFFFFF, alpha), true);
            float afterName = textX + RenderUtils.boldWidth(textRenderer, notice.name);
            RenderUtils.text(context, textRenderer, suffix, afterName, rowY + 7.0F,
                    ColorUtils.scaleAlpha(0xFFD5DCE8, alpha), false);
            float countX = afterName + RenderUtils.textWidth(textRenderer, suffix);
            RenderUtils.boldText(context, textRenderer, count, countX, rowY + 7.0F,
                    ColorUtils.scaleAlpha(accent, alpha), true);
            y += 26.0F;
        }
    }

    private static float easeOut(float t) {
        float inverse = 1.0F - MathHelper.clamp(t, 0.0F, 1.0F);
        return 1.0F - inverse * inverse * inverse;
    }

    private static final class PopEntry {
        private String name;
        private int pops;
        private long lastPopMs;

        private PopEntry(String name) {
            this.name = name;
        }
    }

    private static final class PopNotice {
        private final UUID id;
        private final String name;
        private final int pops;
        private final long timeMs;

        private PopNotice(UUID id, String name, int pops, long timeMs) {
            this.id = id;
            this.name = name;
            this.pops = pops;
            this.timeMs = timeMs;
        }
    }

    private record PlayerRow(String name, int pops) {
    }
}

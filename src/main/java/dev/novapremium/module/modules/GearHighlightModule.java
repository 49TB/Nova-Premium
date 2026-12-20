package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.ColorSetting;
import dev.novapremium.module.setting.ModeSetting;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;

import java.util.Set;

/**
 * PvP loot helper: highlights the best piece of each gear type in the inventory and in
 * any open chest or container.
 * <p>
 * The {@link GearEvaluator} scores every visible armour piece, sword, axe and pickaxe, and
 * this module paints the winning slot with the player's chosen accent colour. The overlay is
 * drawn by {@code HandledScreenMixin} on top of the vanilla slot, so the item itself stays
 * fully visible while the highlight frame marks it.
 */
public final class GearHighlightModule extends Module {
    private static final String STYLE_BORDER = "Border";
    private static final String STYLE_FILL = "Fill";
    /** Refresh period for the winner cache; the render loop asks once per drawn slot. */
    private static final long CACHE_MILLIS = 40L;

    private final ColorSetting highlightColor =
            addSetting(new ColorSetting("Highlight Color", ColorUtils.CYAN));
    private final ModeSetting highlightStyle =
            addSetting(new ModeSetting("Highlight Style", 2, STYLE_BORDER, STYLE_FILL, "Both"));
    private final BooleanSetting includeTools =
            addSetting(new BooleanSetting("Include Tools", true));

    private ScreenHandler cachedHandler;
    private long cacheStamp;
    private Set<Integer> cachedWinners = Set.of();

    public GearHighlightModule() {
        super("Gear Highlight", Category.COMBAT,
                "Highlights the best armor, sword, axe and pickaxe in your inventory and any open container.");
    }

    /** Paints the overlay for one slot, called from the {@code HandledScreen} slot hook. */
    public void renderSlotOverlay(DrawContext context, ScreenHandler handler, Slot slot) {
        if (!isEnabled() || handler == null || slot == null || slot.getStack().isEmpty()) {
            return;
        }
        if (!winners(handler).contains(slot.id)) {
            return;
        }

        int color = this.highlightColor.getColor();
        String style = this.highlightStyle.getValue();
        float x = slot.x;
        float y = slot.y;
        if (!STYLE_BORDER.equals(style)) {
            RenderUtils.roundedRect(context, x, y, 16.0F, 16.0F, 4.0F,
                    ColorUtils.scaleAlpha(color, 0.35F));
        }
        if (!STYLE_FILL.equals(style)) {
            RenderUtils.roundedBorder(context, x, y, 16.0F, 16.0F, 4.0F, 1.5F, color);
        }
    }

    private Set<Integer> winners(ScreenHandler handler) {
        long now = System.currentTimeMillis();
        if (handler != this.cachedHandler || now - this.cacheStamp >= CACHE_MILLIS) {
            this.cachedHandler = handler;
            this.cacheStamp = now;
            this.cachedWinners = GearEvaluator.findBestSlots(handler, this.includeTools.getValue());
        }
        return this.cachedWinners;
    }

    @Override
    public void onDisable() {
        resetCache();
    }

    @Override
    public void onDisconnect() {
        resetCache();
    }

    private void resetCache() {
        this.cachedHandler = null;
        this.cachedWinners = Set.of();
    }
}

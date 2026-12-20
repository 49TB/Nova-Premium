package dev.novapremium.module.modules;

import dev.novapremium.hud.HudModule;
import dev.novapremium.module.Category;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.SliderSetting;
import dev.novapremium.util.Logo;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * The Nova Premium brand mark, a draggable HUD element.
 * <p>
 * The old text wordmark is gone: the module draws the custom Nova Premium logo texture instead,
 * sampled with linear filtering so it stays crisp at every scale. Its size, opacity and a
 * soft glow/drop shadow can be changed from the module's inline settings, and it is still
 * positioned and dragged like every other HUD element.
 */
public final class WatermarkModule extends HudModule {
    /** Height of the mark at 100% scale, in GUI pixels. */
    private static final float BASE_HEIGHT = 34.0F;

    // Percent sliders store a 0..1 fraction (the setting formats it as a percentage).
    private final SliderSetting logoScale = addSetting(new SliderSetting("Logo Scale", 0.4F, 2.5F, 1.0F, true, 0.05F));
    private final SliderSetting opacity = addSetting(new SliderSetting("Opacity", 0.2F, 1.0F, 1.0F, true, 0.05F));
    private final BooleanSetting glow = addSetting(new BooleanSetting("Glow", true));

    public WatermarkModule() {
        // Starts without the plate so the transparent mark blends into the game by default.
        super("Watermark", Category.OVERLAY, "The Nova Premium logo badge.", true, false);
    }

    private float logoHeight() {
        return Math.max(2.0F, BASE_HEIGHT * this.logoScale.getValue());
    }

    /** Space the optional silhouette glow and drop shadow can paint outside the mark. */
    private int glowMargin() {
        if (!this.glow.getValue()) {
            return 0;
        }
        return Math.round(Logo.glowMargin(logoHeight())) + 2;
    }

    @Override
    protected int getContentWidth() {
        return Math.max(1, Math.round(Logo.widthFor(logoHeight()))) + glowMargin() * 2;
    }

    @Override
    protected int getContentHeight() {
        return Math.max(2, Math.round(logoHeight())) + glowMargin() * 2;
    }

    @Override
    protected void renderContent(DrawContext context, TextRenderer textRenderer, int x, int y) {
        int margin = glowMargin();
        Logo.draw(context, x + margin, y + margin, logoHeight(), this.opacity.getValue(), this.glow.getValue());
    }
}

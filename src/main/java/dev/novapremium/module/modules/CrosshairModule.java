package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.ColorSetting;
import dev.novapremium.module.setting.ModeSetting;
import dev.novapremium.module.setting.SliderSetting;
import dev.novapremium.util.RenderUtils;
import net.minecraft.client.gui.DrawContext;

/**
 * Replaces the vanilla crosshair with a configurable one.
 * <p>
 * {@code InGameHudMixin} cancels vanilla crosshair rendering while this module is on, and
 * this module draws its own cross/dot from the HUD pass. With {@code Dynamic Color} the
 * colour reflects how far the block or entity under the crosshair is, so a near target is
 * green and a far one is red.
 */
public final class CrosshairModule extends Module {
    private final ModeSetting style = addSetting(new ModeSetting("Style", 2, "Cross", "Dot", "Cross + Dot"));
    private final SliderSetting size = addSetting(new SliderSetting("Size", 3.0F, 12.0F, 6.0F, false, 1.0F));
    private final SliderSetting gap = addSetting(new SliderSetting("Gap", 0.0F, 6.0F, 2.0F, false, 1.0F));
    private final BooleanSetting dynamicColor = addSetting(new BooleanSetting("Dynamic Color", true));
    private final BooleanSetting outline = addSetting(new BooleanSetting("Outline", true));
    private final ColorSetting nearColor = addSetting(new ColorSetting("Near Color", 0xFF7CFFB2));
    private final ColorSetting midColor = addSetting(new ColorSetting("Mid Color", 0xFFFFD166));
    private final ColorSetting farColor = addSetting(new ColorSetting("Far Color", 0xFFFF5C5C));
    private final ColorSetting staticColor = addSetting(new ColorSetting("Static Color", 0xFFF2FBFF));

    public CrosshairModule() {
        super("Custom Crosshair", Category.VISUAL, "Pixel-precise crosshair with distance based colouring.");
    }

    @Override
    public void onRenderHud(DrawContext context) {
        if (mc.player == null || mc.options.hudHidden || mc.player.isSpectator()
                || !mc.options.getPerspective().isFirstPerson()) {
            return;
        }

        int centerX = context.getScaledWindowWidth() / 2;
        int centerY = context.getScaledWindowHeight() / 2;
        int length = Math.round(this.size.getValue());
        int spacing = Math.round(this.gap.getValue());
        int color = resolveColor();
        int outlineColor = 0x99000000;

        int mode = this.style.getIndex();
        if (mode == 0 || mode == 2) {
            drawBar(context, centerX - spacing - length, centerY, length, 1, outlineColor, 2);
            drawBar(context, centerX + spacing + 1, centerY, length, 1, outlineColor, 2);
            drawBar(context, centerX, centerY - spacing - length, 1, length, outlineColor, 2);
            drawBar(context, centerX, centerY + spacing + 1, 1, length, outlineColor, 2);

            drawBar(context, centerX - spacing - length, centerY, length, 1, color, 1);
            drawBar(context, centerX + spacing + 1, centerY, length, 1, color, 1);
            drawBar(context, centerX, centerY - spacing - length, 1, length, color, 1);
            drawBar(context, centerX, centerY + spacing + 1, 1, length, color, 1);
        }

        if (mode == 1 || mode == 2) {
            if (this.outline.getValue()) {
                drawDot(context, centerX, centerY, 3, outlineColor);
            }
            drawDot(context, centerX, centerY, 1, color);
        }
    }

    private void drawDot(DrawContext context, int centerX, int centerY, int size, int color) {
        context.fill(centerX - size / 2, centerY - size / 2,
                centerX - size / 2 + size, centerY - size / 2 + size, color);
    }

    private void drawBar(DrawContext context, int x, int y, int width, int height, int color, int thickness) {
        if (thickness > 1) {
            RenderUtils.roundedRect(context, x - 1, y - 1, width + 2, height + 2, 1.0F, color);
        } else {
            RenderUtils.roundedRect(context, x, y, width, height, 0.5F, color);
        }
    }

    private int resolveColor() {
        if (!this.dynamicColor.getValue()) {
            return this.staticColor.getColor();
        }
        if (mc.crosshairTarget == null || mc.player == null) {
            return this.staticColor.getColor();
        }
        double distance = mc.crosshairTarget.getPos().distanceTo(mc.player.getEyePos());
        if (distance <= 3.0D) {
            return this.nearColor.getColor();
        }
        if (distance <= 6.0D) {
            return this.midColor.getColor();
        }
        return this.farColor.getColor();
    }
}

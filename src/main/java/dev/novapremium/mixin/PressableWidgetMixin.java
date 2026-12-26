package dev.novapremium.mixin;

import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.SdfRenderer;
import dev.novapremium.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restyles the main-menu action rows.
 * <p>
 * 1.21.11 builds Singleplayer/Multiplayer/Realms at 200x20 and Options/Quit at 98x20, while
 * the language and accessibility icons are 20x20. The width gate therefore covers every
 * action row and leaves the icon buttons on their vanilla renderer, where their sprites are
 * drawn. The height gate keeps the 10px copyright/link rows out of the styling; otherwise
 * they would turn into full-width glass buttons. Input, focus, narration and the press
 * action stay entirely vanilla; only the painted plate is replaced with the rounded glass
 * style used by the ClickGUI.
 */
@Mixin(PressableWidget.class)
public abstract class PressableWidgetMixin {
    /** Narrower than any action row (98px), wider than any icon button (20px). */
    private static final int MIN_MENU_BUTTON_WIDTH = 90;
    /** The copyright/link rows are only 10px tall; they must keep their own renderer. */
    private static final int MIN_MENU_BUTTON_HEIGHT = 16;
    private static final int MAX_MENU_BUTTON_HEIGHT = 30;

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void nova$renderMenuButton(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.currentScreen instanceof TitleScreen)) {
            return;
        }

        PressableWidget self = (PressableWidget) (Object) this;
        Text label = self.getMessage();
        if (self.getWidth() < MIN_MENU_BUTTON_WIDTH
                || self.getHeight() < MIN_MENU_BUTTON_HEIGHT
                || self.getHeight() > MAX_MENU_BUTTON_HEIGHT
                || label.getString().isEmpty()) {
            return;
        }
        TextRenderer textRenderer = client.textRenderer;
        if (textRenderer == null) {
            return;
        }
        // Only replace the vanilla plate when the SDF material pipeline is usable; before
        // the shader loader applies Nova's shaders (or if the driver rejects them) the
        // vanilla button stays visible instead of being cancelled into an empty plate.
        if (!SdfRenderer.isReady()) {
            return;
        }

        ci.cancel();

        int x = self.getX();
        int y = self.getY();
        int width = self.getWidth();
        int height = self.getHeight();
        // Geometric, same-frame hover test. ClickableWidget.isHovered() is refreshed by
        // screen mouse events and can lag by a tick; the render coordinates cannot. This
        // also means leaving the button clears the highlight on the exact exit frame.
        boolean highlighted = self.isMouseOver(mouseX, mouseY) || self.isFocused();
        boolean enabled = self.active;

        // Dark-glass plates straight from the active theme so the main menu follows every
        // wallpaper / preset change together with the ClickGUI.
        int fill;
        if (!enabled) {
            fill = ColorUtils.scaleAlpha(Theme.cardBg(), 0.72F);
        } else {
            fill = highlighted ? Theme.cardHoverBg() : Theme.cardBg();
        }
        float radius = Math.min(Math.max(5.0F, Theme.cornerRadius() * 0.65F), height / 2.0F);
        int fillRight = highlighted ? ColorUtils.lerp(fill, Theme.primary(), 0.14F) : fill;
        // Smoked-obsidian container with the active Liquid Glass / Gold / Silver / Diamond
        // material on its 8px bevel rim; the button label stays high-contrast in every theme.
        SdfRenderer.container(context, x, y, width, height, radius, Theme.material(), fill,
                fillRight, Theme.borderThickness());
        if (enabled && highlighted) {
            RenderUtils.glow(context, x, y, width, height, radius,
                    Theme.glow(46), 4, 6.0F);
            RenderUtils.roundedRect(context, x + 2.0F, y + 4.0F, 2.0F, height - 8.0F, 1.0F,
                    Theme.primary(235));
        }

        float labelWidth = RenderUtils.textWidth(textRenderer, label.getString());
        int labelColor = !enabled ? 0xFF94A0B4 : highlighted ? 0xFFFFFFFF : 0xFFF8FAFC;
        RenderUtils.text(context, textRenderer, label.getString(),
                x + (width - labelWidth) / 2.0F, y + (height - 8) / 2.0F, labelColor, true);
    }
}

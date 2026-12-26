package dev.novapremium.mixin;

import dev.novapremium.gui.ClickGuiScreen;
import dev.novapremium.util.Brand;
import dev.novapremium.util.Logo;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.SplashTextRenderer;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds the Nova Premium header to the vanilla main menu (the global corner plate owns the footer).
 * <p>
 * The backdrop itself is owned by {@code ScreenMixin} (it replaces the panorama), and the
 * vanilla Minecraft wordmark is suppressed by {@code LogoDrawerMixin}. This overlay runs
 * last, so the logo sits above the widgets while the real buttons below it keep their
 * vanilla input, focus, narration and actions. Button plates are restyled by
 * {@code PressableWidgetMixin}.
 */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {
    private static final int MODS_BUTTON_WIDTH = 124;
    private static final int MODS_BUTTON_HEIGHT = 18;

    /** The tilted yellow vanilla splash text is removed on the Nova title screen. */
    @Shadow
    private SplashTextRenderer splashText;

    /**
     * Adds a real button (not a painted hot spot) so it gets vanilla focus, narration and
     * press handling. It sits in the top-right corner, clear of the logo and the action
     * column, and is restyled by {@code PressableWidgetMixin} like every other menu row.
     */
    @Inject(method = "init", at = @At("TAIL"))
    private void nova$addClickGuiButton(CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        TitleScreen title = (TitleScreen) (Object) this;
        int x = client.getWindow().getScaledWidth() - 12 - MODS_BUTTON_WIDTH;
        ((ScreenInvoker) (Object) this).nova$addDrawableChild(ButtonWidget.builder(
                        Text.literal("Nova Premium Mods"),
                        button -> client.setScreen(new ClickGuiScreen().returnTo(title)))
                .dimensions(x, 12, MODS_BUTTON_WIDTH, MODS_BUTTON_HEIGHT)
                .build());
        // Remove the tilted yellow vanilla splash text ("Music by C418!" and friends):
        // it clashes with the sleek material header.
        this.splashText = null;
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void nova$renderBrandHeader(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer textRenderer = client.textRenderer;
        if (textRenderer == null) {
            return;
        }

        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        float centerX = width / 2.0F;

        // Sit the mark just above the button column (which starts at height / 4 + 48).
        float logoHeight = MathHelper.clamp(height * 0.17F, 44.0F, 104.0F);
        float logoBottom = height / 4.0F + 22.0F;
        float logoTop = logoBottom - logoHeight;
        // Material logo badge: active surface material with refracted backdrop behind the mark.
        float logoWidth = Logo.widthFor(logoHeight);
        float badgeWidth = Math.min(width - 16.0F, logoWidth + 34.0F);
        float badgeHeight = logoHeight + 16.0F;
        float badgeX = centerX - badgeWidth / 2.0F;
        float badgeY = logoTop - 8.0F;
        // Deep smoked-glass tile: the material lives on the outer bevel, the interior stays
        // dark obsidian with a faint refracting wallpaper veil so the white mark pops.
        dev.novapremium.util.SdfRenderer.container(context, badgeX, badgeY, badgeWidth,
                badgeHeight,
                Math.min(Theme.cornerRadius() * 1.35F, Math.min(badgeWidth, badgeHeight) / 2.0F),
                Theme.material(), dev.novapremium.util.ColorUtils.scaleAlpha(Theme.cardBg(), 0.86F),
                dev.novapremium.util.ColorUtils.scaleAlpha(Theme.cardHoverBg(), 0.86F),
                Math.max(1.0F, Theme.borderThickness()));
        Logo.drawCentered(context, centerX, logoTop, logoHeight, 1.0F, true);
        Brand.tagline(context, textRenderer, centerX, logoBottom + 7.0F, 1.0F);
        // Short theme-accent underline that ties the header to the active palette.
        RenderUtils.roundedHorizontalGradient(context, centerX - 26.0F, logoBottom + 20.0F,
                52.0F, 2.0F, 1.0F, Theme.left(180), Theme.right(180));

        // The bottom-right version plate is now drawn for every screen by
        // ScreenBrandingMixin, so the title screen does not paint a second one here.
    }
}

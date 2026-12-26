package dev.novapremium.mixin;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.gui.AccountManagerScreen;
import dev.novapremium.gui.ClickGuiScreen;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.Logo;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.SdfRenderer;
import dev.novapremium.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the compact Nova Premium corner mark on every open screen.
 * <p>
 * {@code Screen.renderWithTooltip} is the one method every menu passes through, after its
 * background, widgets and deferred tooltips have been submitted. Injecting at its tail means
 * the mark sits above the screen's own chrome without replacing any screen class, so every
 * menu gets the same compact branding. The plate sits bottom-right by default and moves to the
 * free top-left corner on the title screen (copyright line), the multiplayer screen (Back
 * button) and the world list (bottom button row). The logo texture is shared with the splash
 * screen and the HUD watermark and keeps its linear sampler, so it stays crisp at this small
 * size.
 */
@Mixin(Screen.class)
public abstract class ScreenBrandingMixin {
    private static final float LOGO_HEIGHT = 13.0F;
    private static final float PLATE_HEIGHT = 22.0F;
    private static final float MARGIN = 8.0F;

    @Inject(method = "renderWithTooltip", at = @At("TAIL"))
    private void nova$renderCornerBrand(DrawContext context, int mouseX, int mouseY,
                                         float deltaTicks, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.currentScreen != (Object) this) {
            return;
        }
        // The Account Manager and the ClickGUI paint their own footer branding inside the
        // modal. The corner plate would overlap it at small GUI scales, so those two screens
        // opt out of the global plate.
        if (client.currentScreen instanceof AccountManagerScreen
                || client.currentScreen instanceof ClickGuiScreen) {
            return;
        }
        TextRenderer textRenderer = client.textRenderer;
        if (textRenderer == null) {
            return;
        }

        String label = "Nova Premium";
        String version = "v" + NovaPremiumClient.VERSION;
        float logoWidth = Logo.widthFor(LOGO_HEIGHT);
        float labelWidth = RenderUtils.textWidth(textRenderer, label);
        float versionWidth = RenderUtils.textWidth(textRenderer, version);
        float plateWidth = 7.0F + logoWidth + 5.0F + labelWidth + 5.0F + versionWidth + 8.0F;

        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        // Screens that own the bottom-right corner move the plate to the empty top-left corner:
        // the title screen has the copyright line there, the multiplayer screen has its Back
        // button, and the world list fills the bottom row with buttons. Every other menu keeps
        // the plate bottom-right.
        boolean topLeft = client.currentScreen instanceof TitleScreen
                || client.currentScreen instanceof MultiplayerScreen
                || client.currentScreen instanceof SelectWorldScreen;
        float x = topLeft ? MARGIN : width - MARGIN - plateWidth;
        float y = topLeft ? MARGIN : height - MARGIN - PLATE_HEIGHT;
        if (x < MARGIN || y < MARGIN || x + plateWidth > width - MARGIN
                || y + PLATE_HEIGHT > height - MARGIN) {
            return;
        }

        SdfRenderer.container(context, x, y, plateWidth, PLATE_HEIGHT,
                Math.min(Theme.cornerRadius() * 0.5F, PLATE_HEIGHT / 2.0F), Theme.material(),
                ColorUtils.scaleAlpha(Theme.sidebarBg(), 0.94F),
                ColorUtils.scaleAlpha(Theme.cardBg(), 0.94F), 1.0F);

        Logo.draw(context, x + 7.0F, y + MathHelper.floor((PLATE_HEIGHT - LOGO_HEIGHT) / 2.0F),
                LOGO_HEIGHT, 1.0F, false);

        float textY = y + (PLATE_HEIGHT - 8.0F) / 2.0F;
        float labelX = x + 7.0F + logoWidth + 5.0F;
        RenderUtils.text(context, textRenderer, label, labelX, textY, 0xFFF8FAFC, true);
        RenderUtils.text(context, textRenderer, version, labelX + labelWidth + 5.0F, textY,
                ColorUtils.rgba(0xB0BAC9, 220), true);
    }
}

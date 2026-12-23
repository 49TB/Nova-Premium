package dev.novapremium.mixin;

import dev.novapremium.util.Brand;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.Logo;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.SdfRenderer;
import dev.novapremium.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces the Mojang splash look with the Nova Premium startup screen.
 * <p>
 * The vanilla overlay still runs its own resource-reload handling, completion timing and
 * fade-out; we paint an opaque branded screen on top of it each frame. The backdrop is a clean
 * deep gradient with no grid, the logo sits centred above a rounded progress bar, and the bar's
 * value is eased towards the real loader progress so it glides instead of stepping.
 */
@Mixin(SplashOverlay.class)
public abstract class SplashOverlayMixin {
    /** Eased copy of the loader progress, kept per overlay instance and across frames. */
    @Unique
    private float novaDisplayedProgress;

    @Shadow
    private float progress;

    @Shadow
    private long reloadCompleteTime;

    @Inject(method = "render", at = @At("TAIL"))
    private void nova$renderBrandedSplash(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer textRenderer = client.textRenderer;
        int screenWidth = context.getScaledWindowWidth();
        int screenHeight = context.getScaledWindowHeight();

        // 1.21.11 submits GUI draws into a GuiRenderState; a new root layer puts our startup
        // screen above everything the vanilla overlay already submitted.
        context.createNewRootLayer();

        float fade = 1.0F;
        if (this.reloadCompleteTime > -1L) {
            float elapsed = (Util.getMeasuringTimeMs() - this.reloadCompleteTime) / 1000.0F;
            fade = 1.0F - MathHelper.clamp(elapsed, 0.0F, 1.0F);
        }
        if (fade <= 0.004F) {
            return;
        }

        long time = Util.getMeasuringTimeMs();
        float pulse = 0.55F + 0.45F * (float) Math.sin(time / 380.0D);

        // Gridless: the startup screen is a clean gradient behind the logo and progress bar.
        Brand.backdrop(context, fade, false);

        float centerX = screenWidth / 2.0F;
        // Bottom-up budget: bar, percentage text and footer. Normal windows keep the
        // generous 0.22 x height mark; very short windows shrink it so the bar can never
        // creep up over the logo.
        float barLimit = screenHeight - 46.0F;
        float logoHeight = MathHelper.clamp(screenHeight * 0.22F, 54.0F, 150.0F);
        float logoTop = screenHeight * 0.45F - logoHeight / 2.0F;
        float maxLogoBottom = barLimit - 22.0F;
        if (logoTop + logoHeight > maxLogoBottom) {
            logoHeight = Math.max(24.0F, maxLogoBottom - logoTop);
            logoTop = Math.max(6.0F, maxLogoBottom - logoHeight);
        }
        float logoWidth = Logo.widthFor(logoHeight);

        // Ambient cyan bloom behind the mark, pulsing gently.
        RenderUtils.glow(context, centerX - logoWidth * 0.7F, logoTop - 18.0F,
                logoWidth * 1.4F, logoHeight + 36.0F, logoHeight * 0.4F,
                ColorUtils.scaleAlpha(Theme.glow(Math.round(24.0F + 16.0F * pulse)), fade),
                9, logoHeight * 0.3F);

        Logo.drawCentered(context, centerX, logoTop, logoHeight, fade, true);

        // Lay the text block out before drawing it so a short window can drop the tagline
        // instead of letting the bar run through it.
        float taglineY = logoTop + logoHeight + 9.0F;
        int barWidth = Math.min(420, Math.max(180, screenWidth - 140));
        int barHeight = 6;
        float barX = centerX - barWidth / 2.0F;
        float barY = Math.max(screenHeight * 0.64F, taglineY + 26.0F);
        // Keep the bar and its percentage clear of the corner captions.
        barY = Math.min(barY, barLimit);

        if (taglineY + 14.0F <= barY) {
            Brand.tagline(context, textRenderer, centerX, taglineY, fade);
        }

        // Ease the raw loader number so the bar never snaps between reload steps.
        float target = MathHelper.clamp(this.progress, 0.0F, 1.0F);
        this.novaDisplayedProgress += (target - this.novaDisplayedProgress) * 0.14F;
        if (Math.abs(target - this.novaDisplayedProgress) < 0.001F) {
            this.novaDisplayedProgress = target;
        }
        float progressValue = MathHelper.clamp(this.novaDisplayedProgress, 0.0F, 1.0F);

        RenderUtils.glow(context, barX, barY, barWidth, barHeight, 3.0F,
                ColorUtils.scaleAlpha(Theme.glow(Math.round(28.0F + 20.0F * pulse)), fade),
                5, 8.0F);
        SdfRenderer.panel(context, barX, barY, barWidth, barHeight, barHeight / 2.0F,
                Theme.material(), ColorUtils.scaleAlpha(Theme.sidebarBg(), fade),
                ColorUtils.scaleAlpha(Theme.sidebarBg(), fade), 1.0F, true);

        float innerX = barX + 1.0F;
        float innerY = barY + 1.0F;
        float innerWidth = barWidth - 2.0F;
        float innerHeight = barHeight - 2.0F;
        float fillWidth = innerWidth * progressValue;
        if (fillWidth > 1.5F) {
            RenderUtils.roundedHorizontalGradient(context, innerX, innerY, fillWidth, innerHeight, 2.0F,
                    ColorUtils.scaleAlpha(Theme.left(255), fade),
                    ColorUtils.scaleAlpha(Theme.right(255), fade));

            // Travelling highlight so the bar always feels alive.
            float phase = (time % 1700L) / 1700.0F;
            float shimmerX = innerX + fillWidth * phase;
            float shimmerStart = Math.max(innerX, shimmerX - 14.0F);
            float shimmerEnd = Math.min(innerX + fillWidth, shimmerX + 14.0F);
            if (shimmerEnd - shimmerStart > 0.5F) {
                RenderUtils.roundedRect(context, shimmerStart, innerY, shimmerEnd - shimmerStart, innerHeight, 2.0F,
                        ColorUtils.scaleAlpha(0x44FFFFFF, fade));
            }

            // Bright leading head.
            RenderUtils.glow(context, innerX + fillWidth - 3.0F, innerY - 2.0F, 6.0F, innerHeight + 4.0F, 3.0F,
                    ColorUtils.scaleAlpha(Theme.glow(Math.round(120.0F * pulse)), fade),
                    3, 4.0F);
            RenderUtils.roundedRect(context, innerX + fillWidth - 1.5F, innerY - 1.0F, 1.5F, innerHeight + 2.0F,
                    0.75F, ColorUtils.scaleAlpha(0xFFFFFFFF, fade));
        }

        RenderUtils.textCentered(context, textRenderer, Math.round(progressValue * 100.0F) + "%",
                centerX, barY + barHeight + 7.0F,
                ColorUtils.scaleAlpha(Theme.primary(200), fade), false);

        // Corner captions.
        RenderUtils.text(context, textRenderer, Brand.FOOTER, 10.0F, screenHeight - 18.0F,
                ColorUtils.scaleAlpha(ColorUtils.rgba(0x8994A3, 190), fade), false);

        String minecraft = "Minecraft " + client.getGameVersion();
        RenderUtils.text(context, textRenderer, minecraft,
                screenWidth - 10.0F - RenderUtils.textWidth(textRenderer, minecraft),
                screenHeight - 18.0F,
                ColorUtils.scaleAlpha(ColorUtils.rgba(0x8994A3, 190), fade), false);
    }
}

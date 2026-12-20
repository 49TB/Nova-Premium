package dev.novapremium.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.FeaturedServer;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.Theme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Decorates the pinned Maceful row with the featured styling and the rounded {@code Ad} badge.
 * <p>
 * The row itself is a normal server entry rendered by vanilla, so its icon, MOTD, player
 * count, ping bars, join affordance and double-click action stay intact. A tinted plate is
 * laid down before that content, and the badge is painted over the icon's bottom-left corner
 * so it reads as part of the icon without covering the vanilla move-down affordance. Hovering
 * the badge shows the rental tooltip; the tooltip is submitted through {@code DrawContext}
 * like vanilla's own server tooltips, so it participates in the normal deferred-tooltip layer.
 * <p>
 * The reserved slot cannot move, so the move arrows that vanilla would still paint there (the
 * ad's move-down and the first real server's move-up) are suppressed instead of being shown
 * as dead controls.
 */
@Mixin(MultiplayerServerListWidget.ServerEntry.class)
public abstract class ServerEntryMixin {
    private static final float BADGE_WIDTH = 18.0F;
    private static final float BADGE_HEIGHT = 10.0F;
    private static final float ICON_SIZE = 32.0F;

    @Shadow
    @Final
    private MultiplayerServerListWidget field_19117;

    @Inject(method = "render", at = @At("HEAD"))
    private void nova$featuredPlate(DrawContext context, int mouseX, int mouseY, boolean hovered,
                                     float deltaTicks, CallbackInfo ci) {
        MultiplayerServerListWidget.ServerEntry entry = (MultiplayerServerListWidget.ServerEntry) (Object) this;
        if (!FeaturedServer.isFeatured(entry.getServer())) {
            return;
        }
        float x = entry.getContentX() + 1.0F;
        float y = entry.getContentY() + 1.0F;
        float width = entry.getContentWidth() - 2.0F;
        float height = entry.getContentHeight() - 2.0F;

        RenderUtils.roundedRect(context, x, y, width, height, 5.0F,
                Theme.primary(hovered ? 22 : 12));
        RenderUtils.roundedBorder(context, x, y, width, height, 5.0F, 1.0F,
                Theme.primary(hovered ? 105 : 52));
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void nova$featuredBadge(DrawContext context, int mouseX, int mouseY, boolean hovered,
                                     float deltaTicks, CallbackInfo ci) {
        MultiplayerServerListWidget.ServerEntry entry = (MultiplayerServerListWidget.ServerEntry) (Object) this;
        if (!FeaturedServer.isFeatured(entry.getServer())) {
            return;
        }
        TextRenderer textRenderer = net.minecraft.client.MinecraftClient.getInstance().textRenderer;
        if (textRenderer == null) {
            return;
        }

        float badgeX = entry.getContentX() + 1.0F;
        float badgeY = entry.getContentY() + ICON_SIZE - BADGE_HEIGHT - 1.0F;
        RenderUtils.roundedHorizontalGradient(context, badgeX, badgeY, BADGE_WIDTH, BADGE_HEIGHT, 3.0F,
                Theme.left(232), Theme.right(232));
        RenderUtils.roundedBorder(context, badgeX, badgeY, BADGE_WIDTH, BADGE_HEIGHT, 3.0F, 1.0F,
                ColorUtils.rgba(0xFFFFFF, 70));
        RenderUtils.textCentered(context, textRenderer, "Ad", badgeX + BADGE_WIDTH / 2.0F,
                badgeY + 1.5F, 0xFF04121A, false);

        boolean overBadge = mouseX >= badgeX && mouseX < badgeX + BADGE_WIDTH
                && mouseY >= badgeY && mouseY < badgeY + BADGE_HEIGHT;
        if (overBadge) {
            context.drawTooltip(Text.literal(FeaturedServer.RENT_TOOLTIP), mouseX, mouseY);
        }
    }

    /**
     * Hides the two move arrows that point into or out of the reserved top slot. Their actions
     * are already cancelled by the swap guards, so leaving the glyphs visible would present two
     * controls that look usable but do nothing.
     */
    @Redirect(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/util/Identifier;IIII)V"))
    private void nova$hideReservedMoveArrows(DrawContext context, RenderPipeline pipeline,
                                              Identifier texture, int x, int y, int width, int height) {
        int index = this.field_19117.children().indexOf(
                (MultiplayerServerListWidget.Entry) (Object) this);
        String path = texture.getPath();
        boolean moveUp = path.endsWith("server_list/move_up")
                || path.endsWith("server_list/move_up_highlighted");
        boolean moveDown = path.endsWith("server_list/move_down")
                || path.endsWith("server_list/move_down_highlighted");
        if ((moveUp && index <= 1) || (moveDown && index == 0)) {
            return;
        }
        context.drawGuiTexture(pipeline, texture, x, y, width, height);
    }
}

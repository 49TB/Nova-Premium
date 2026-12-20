package dev.novapremium.mixin;

import dev.novapremium.util.NameBadge;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.PlayerListHud;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Puts the Nova Premium badge before the local player's tab list name.
 * <p>
 * {@code getPlayerName} is the single place the tab list builds an entry's text, and the render
 * pass measures it with {@code textRenderer.getWidth} before drawing the head and the score.
 * Adding the layout run there therefore widens the column by exactly the logo's advance, which
 * is why the badge can never overlap the head icon or the name. The logo itself is painted over
 * the reserved gap at the start of the entry-name draw call.
 */
@Mixin(PlayerListHud.class)
public abstract class PlayerListHudMixin {
    @Inject(method = "getPlayerName", at = @At("RETURN"), cancellable = true)
    private void nova$addNameBadge(PlayerListEntry entry, CallbackInfoReturnable<Text> cir) {
        if (NameBadge.isActive() && NameBadge.isLocal(entry)) {
            cir.setReturnValue(NameBadge.prefix(cir.getReturnValue()));
        }
    }

    /**
     * Paints the logo into the gap before every entry name. The redirect deliberately matches
     * all three {@code Text} draws in {@code render}; only the entry name carries the badge run,
     * so the score and hearts calls fall through untouched.
     */
    @Redirect(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/DrawContext;drawTextWithShadow"
                            + "(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/Text;III)V"))
    private void nova$drawNameBadge(DrawContext context, TextRenderer textRenderer, Text text,
                                     int x, int y, int color) {
        NameBadge.drawTabListBadge(context, text, x, y);
        context.drawTextWithShadow(textRenderer, text, x, y, color);
    }
}

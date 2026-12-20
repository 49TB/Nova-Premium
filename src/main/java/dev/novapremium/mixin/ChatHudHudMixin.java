package dev.novapremium.mixin;

import dev.novapremium.util.NameBadge;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.OrderedText;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Paints the Nova Premium logo into the normal chat's reserved badge gap.
 * <p>
 * Chat does not call {@code DrawContext.drawText}: {@code ChatHud$Hud} hands an
 * {@link OrderedText} to a text consumer, which batches the glyphs. Hooking {@code text(...)}
 * is the one place where the line's {@code y}, the fade opacity and the chat-scaled
 * {@link DrawContext} are available together, so the full-resolution logo quad is drawn at the
 * exact width the text reserved for it. {@code ChatHud$Interactable} has the same hook in
 * {@link ChatHudInteractableMixin} for the open chat screen.
 */
@Mixin(targets = "net.minecraft.client.gui.hud.ChatHud$Hud")
public abstract class ChatHudHudMixin {
    @Shadow
    @Final
    private DrawContext context;

    @Inject(method = "text", at = @At("HEAD"))
    private void nova$drawNameBadge(int y, float opacity, OrderedText text,
                                     CallbackInfoReturnable<Boolean> cir) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null) {
            NameBadge.drawChatBadges(this.context, client.textRenderer, text, y, opacity);
        }
    }
}

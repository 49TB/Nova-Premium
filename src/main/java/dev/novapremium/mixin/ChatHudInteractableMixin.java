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
 * Paints the Nova Premium logo into the reserved badge gap while the chat screen is open.
 * <p>
 * {@code ChatHud$Interactable} is the text backend the HUD selects when the chat is focused;
 * it draws through the same chat-scaled {@link DrawContext} as the normal {@code ChatHud$Hud}
 * backend, so the same full-resolution logo quad is used here.
 */
@Mixin(targets = "net.minecraft.client.gui.hud.ChatHud$Interactable")
public abstract class ChatHudInteractableMixin {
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

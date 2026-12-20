package dev.novapremium.mixin;

import dev.novapremium.util.NameBadge;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Adds the Nova Premium badge to chat messages before they are stored.
 * <p>
 * Every chat line funnels through
 * {@code addMessage(Text, MessageSignatureData, MessageIndicator)}: the plain
 * {@code addMessage(Text)} overload and the signed network path both delegate to it. Rewriting
 * the text here means the badge is part of the line itself, so it breaks, scrolls and fades with
 * the message instead of being painted on top of it.
 */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
    @ModifyVariable(
            method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
            at = @At("HEAD"),
            argsOnly = true)
    private Text nova$addNameBadge(Text message) {
        return NameBadge.decorateChat(message);
    }
}

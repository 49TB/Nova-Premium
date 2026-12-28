package dev.novapremium.mixin;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.module.ModuleManager;
import dev.novapremium.module.modules.TotemPopCounterModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.EntityStatusS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forwards the vanilla entity status packet to the Totem Pop Counter.
 * <p>
 * Status {@code 35} is the server telling the client that a living entity used a Totem of
 * Undying. The packet's entity is resolved against the client world and handed to
 * {@link TotemPopCounterModule}, which keeps a per-player pop count and raises the pop
 * notification. No packet is modified or cancelled.
 */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    @Inject(method = "onEntityStatus", at = @At("TAIL"))
    private void nova$onEntityStatus(EntityStatusS2CPacket packet, CallbackInfo ci) {
        if (packet.getStatus() != TotemPopCounterModule.TOTEM_POP_STATUS) {
            return;
        }
        ModuleManager manager = NovaPremiumClient.getModuleManager();
        if (manager == null) {
            return;
        }
        TotemPopCounterModule totemPop = manager.get(TotemPopCounterModule.class);
        if (totemPop != null && totemPop.isEnabled()) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.world != null) {
                totemPop.onTotemPop(packet.getEntity(client.world));
            }
        }
    }
}

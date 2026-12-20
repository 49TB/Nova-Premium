package dev.novapremium.mixin;

import dev.novapremium.util.FeaturedServer;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.option.ServerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Pins Maceful at index 0 before the server list widget builds its rows.
 * <p>
 * Doing this at the head of {@code setServers} means vanilla constructs the featured entry
 * exactly once, with the rest of the list, instead of rebuilding every entry after
 * {@code MultiplayerScreen.init} has already built them.
 */
@Mixin(MultiplayerServerListWidget.class)
public abstract class MultiplayerServerListWidgetMixin {
    @Inject(method = "setServers", at = @At("HEAD"))
    private void nova$pinFeaturedServer(ServerList servers, CallbackInfo ci) {
        if (servers != null) {
            FeaturedServer.pinInto(((ServerListAccessor) servers).nova$servers());
        }
    }
}

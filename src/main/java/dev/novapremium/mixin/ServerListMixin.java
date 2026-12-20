package dev.novapremium.mixin;

import net.minecraft.client.option.ServerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Reserves index 0 of the multiplayer server list for the pinned advertisement.
 * <p>
 * Vanilla's move-up/move-down arrows call {@code ServerList.swapEntries}; refusing any swap
 * that touches the first slot keeps the featured row at the top while leaving reordering of
 * every other row untouched.
 */
@Mixin(ServerList.class)
public abstract class ServerListMixin {
    @Inject(method = "swapEntries", at = @At("HEAD"), cancellable = true)
    private void nova$keepFeaturedPinned(int first, int second, CallbackInfo ci) {
        if (first == 0 || second == 0) {
            ci.cancel();
        }
    }
}

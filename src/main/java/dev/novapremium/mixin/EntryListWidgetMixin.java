package dev.novapremium.mixin;

import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.gui.widget.EntryListWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Mirrors {@code ServerListMixin}'s first-slot reservation in the widget's child order.
 * <p>
 * The server entry calls both {@code ServerList.swapEntries} and this method; guarding both
 * keeps the model and the rendered rows from ever disagreeing about which row is the ad.
 */
@Mixin(EntryListWidget.class)
public abstract class EntryListWidgetMixin {
    @Inject(method = "swapEntriesOnPositions", at = @At("HEAD"), cancellable = true)
    private void nova$keepFeaturedPinned(int first, int second, CallbackInfo ci) {
        if ((Object) this instanceof MultiplayerServerListWidget && (first == 0 || second == 0)) {
            ci.cancel();
        }
    }
}

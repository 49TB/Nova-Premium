package dev.novapremium.mixin;

import dev.novapremium.gui.AccountManagerButton;
import dev.novapremium.util.FeaturedServer;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerServerListWidget;
import net.minecraft.client.gui.widget.ButtonWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Protects the pinned Maceful advertisement in the multiplayer server list and adds the
 * Nova Premium Account Manager entry point.
 * <p>
 * The row itself is a real {@link net.minecraft.client.network.ServerInfo} pinned by
 * {@link MultiplayerServerListWidgetMixin} before the widget builds its entries, so vanilla
 * creates an ordinary {@link MultiplayerServerListWidget.ServerEntry}: live ping, player
 * count, MOTD, double-click to join, narration and the normal connect path all work
 * unchanged.
 * <p>
 * Edit and Delete are disabled while the featured row is selected. Together with the swap
 * guards in {@code ServerListMixin} / {@code EntryListWidgetMixin}, the ad can neither be
 * deleted nor moved out of the top slot, while every other server keeps its normal behaviour.
 * <p>
 * The account button is a real {@link net.minecraft.client.gui.widget.ClickableWidget}
 * added at the end of {@code init}, so it takes part in vanilla's hover, focus, click,
 * narration and resize handling while drawing its own SDF chrome. {@code Screen} clears its
 * children before every {@code init}, so the widget is created fresh each time rather than
 * being kept across screen re-opens.
 */
@Mixin(MultiplayerScreen.class)
public abstract class MultiplayerScreenMixin {
    @Shadow
    protected MultiplayerServerListWidget serverListWidget;

    @Shadow
    private ButtonWidget buttonEdit;

    @Shadow
    private ButtonWidget buttonDelete;

    @Unique
    private AccountManagerButton nova$accountButton;

    @Inject(method = "init", at = @At("TAIL"))
    private void nova$addAccountManagerButton(CallbackInfo ci) {
        MultiplayerScreen screen = (MultiplayerScreen) (Object) this;
        this.nova$accountButton = new AccountManagerButton(screen);
        ((ScreenInvoker) (Object) this).nova$addDrawableChild(this.nova$accountButton);
    }

    @Inject(method = "updateButtonActivationStates", at = @At("TAIL"))
    private void nova$protectFeaturedServer(CallbackInfo ci) {
        // The featured entry is a normal server row, so it has to be protected from the
        // vanilla Edit/Delete actions. Anything else in the list keeps its normal menu.
        if (this.serverListWidget == null) {
            return;
        }
        MultiplayerServerListWidget.Entry selected = this.serverListWidget.getSelectedOrNull();
        if (selected instanceof MultiplayerServerListWidget.ServerEntry entry
                && FeaturedServer.isFeatured(entry.getServer())) {
            if (this.buttonEdit != null) {
                this.buttonEdit.active = false;
            }
            if (this.buttonDelete != null) {
                this.buttonDelete.active = false;
            }
        }
    }
}

package dev.znova.mixin;

import dev.znova.ZNovaClient;
import dev.znova.module.modules.GearHighlightModule;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the Skywars {@code Gear Highlight} overlay on top of the winning slot.
 * <p>
 * The hook runs at the end of {@code drawSlot}, after the item icon and its count, while the
 * screen matrix is already translated to the GUI origin, so slot-relative coordinates can be
 * used directly. Nothing is drawn when the module is off.
 */
@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {
    @Shadow
    protected ScreenHandler handler;

    @Inject(method = "drawSlot(Lnet/minecraft/client/gui/DrawContext;Lnet/minecraft/screen/slot/Slot;II)V",
            at = @At("TAIL"))
    private void znova$highlightBestGear(DrawContext context, Slot slot, int mouseX, int mouseY,
                                         CallbackInfo info) {
        if (ZNovaClient.getModuleManager() == null) {
            return;
        }
        GearHighlightModule module = ZNovaClient.getModuleManager().get(GearHighlightModule.class);
        if (module != null) {
            module.renderSlotOverlay(context, this.handler, slot);
        }
    }
}

package dev.znova.mixin;

import dev.znova.ZNovaClient;
import dev.znova.module.ModuleManager;
import dev.znova.module.modules.CrosshairModule;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the vanilla crosshair so {@link CrosshairModule} can draw its own. */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void znova$replaceCrosshair(DrawContext context, RenderTickCounter tickCounter, CallbackInfo ci) {
        ModuleManager manager = ZNovaClient.getModuleManager();
        if (manager == null) {
            return;
        }
        CrosshairModule crosshair = manager.get(CrosshairModule.class);
        if (crosshair != null && crosshair.isEnabled()) {
            ci.cancel();
        }
    }
}

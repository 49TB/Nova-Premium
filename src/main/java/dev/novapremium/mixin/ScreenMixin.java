package dev.novapremium.mixin;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.gui.ClickGuiScreen;
import dev.novapremium.util.Brand;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.input.KeyInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Replaces the title screen's rotating panorama with the Nova Premium backdrop.
 * <p>
 * {@code TitleScreen.render} calls {@code renderPanoramaBackground} directly after its
 * intro fade and before the widgets, which is exactly the slot the branded backdrop has to
 * own. The {@code TitleScreen.renderBackground} override is empty in 1.21.11, so cancelling
 * the panorama here is the only way to keep the dark design from being painted over.
 * <p>
 * The mixin lives on {@link Screen} because the method is declared there; other screens
 * never reach it while a {@link TitleScreen} is current, so they keep their own background.
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Inject(method = "renderPanoramaBackground", at = @At("HEAD"), cancellable = true)
    private void nova$replaceTitlePanorama(DrawContext context, float delta, CallbackInfo ci) {
        if (MinecraftClient.getInstance().currentScreen instanceof TitleScreen) {
            Brand.backdrop(context, 1.0F);
            ci.cancel();
        }
    }

    /**
     * Key bindings are not polled while a screen is open, so the ClickGUI hotkey has to be
     * caught here to work from the main menu. The same configurable bind is read as the
     * in-game keybinding path.
     */
    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void nova$openClickGuiFromTitle(KeyInput input, CallbackInfoReturnable<Boolean> cir) {
        if (!(((Object) this) instanceof TitleScreen title)) {
            return;
        }
        if (NovaPremiumClient.isClickGuiKey(input.getKeycode())) {
            MinecraftClient.getInstance().setScreen(new ClickGuiScreen()
                    .returnTo(title)
                    .ignoreToggleUntilRelease(input.getKeycode()));
            cir.setReturnValue(true);
        }
    }
}

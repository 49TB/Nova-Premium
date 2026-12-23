package dev.novapremium.mixin;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import dev.novapremium.util.SdfRenderer;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prepares the frame-global SDF material uniforms once at the start of every GUI frame.
 */
@Mixin(GuiRenderer.class)
public abstract class NovaGuiRendererMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V", at = @At("HEAD"))
    private void nova$prepareSdfFrame(GpuBufferSlice dynamicTransforms, CallbackInfo ci) {
        SdfRenderer.prepareFrame();
    }
}

package dev.novapremium.mixin;

import com.mojang.blaze3d.systems.RenderPass;
import dev.novapremium.util.SdfRenderer;
import net.minecraft.client.gl.CompiledShaderPipeline;
import net.minecraft.client.gl.RenderPassImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Binds the Nova SDF frame uniform block and refractive backdrop sampler before each indexed
 * draw that uses the SDF pipeline. The GUI renderer only binds its two built-in UBOs and
 * Sampler0..2, so this hook is required for custom material uniforms and the backdrop texture.
 */
@Mixin(RenderPassImpl.class)
public abstract class RenderPassImplMixin {
    @Shadow
    protected CompiledShaderPipeline pipeline;

    @Inject(method = "drawIndexed", at = @At("HEAD"))
    private void nova$bindSdfMaterial(int baseVertex, int firstIndex, int indexCount,
                                      int vertexOffset, CallbackInfo ci) {
        if (this.pipeline != null && this.pipeline.info() == SdfRenderer.pipeline()) {
            SdfRenderer.bindPass((RenderPass) (Object) this);
        }
    }
}

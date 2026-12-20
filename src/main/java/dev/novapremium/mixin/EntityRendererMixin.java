package dev.novapremium.mixin;

import dev.novapremium.util.NameBadge;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds the Nova Premium badge to the local player's overhead label.
 * <p>
 * {@code updateRenderState} stores this method's result in
 * {@code EntityRenderState.displayName}, which the label renderer later submits as one plate.
 * Prepending the glyph here keeps team prefix, suffix and scoreboard formatting intact and
 * places the mark immediately left of the plate.
 */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
    private void nova$addNameBadge(Entity entity, CallbackInfoReturnable<Text> cir) {
        if (entity == null || entity != MinecraftClient.getInstance().player) {
            return;
        }
        Text name = cir.getReturnValue();
        if (name == null || !NameBadge.isActive()) {
            return;
        }
        cir.setReturnValue(NameBadge.prefix(name));
    }
}

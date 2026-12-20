package dev.znova.mixin;

import dev.znova.util.ScissorProvider;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Mirrors the scissor stack of {@link DrawContext}.
 * <p>
 * Custom SDF elements are submitted to the deferred GUI render state, which needs the
 * scissor rectangle itself (not just a contains-test). Vanilla keeps that stack private, so
 * this mixin records the same transformed/intersected rectangles as
 * {@code enableScissor}/{@code disableScissor} are called and exposes the top through
 * {@link ScissorProvider}.
 */
@Mixin(DrawContext.class)
public abstract class DrawContextMixin implements ScissorProvider {
    @Unique
    private Deque<ScreenRect> znova$scissors;

    @Unique
    private Deque<ScreenRect> znova$stack() {
        if (this.znova$scissors == null) {
            this.znova$scissors = new ArrayDeque<>();
        }
        return this.znova$scissors;
    }

    @Inject(method = "enableScissor", at = @At("TAIL"))
    private void znova$pushScissor(int x1, int y1, int x2, int y2, CallbackInfo ci) {
        ScreenRect rect = new ScreenRect(x1, y1, x2 - x1, y2 - y1)
                .transform(((DrawContext) (Object) this).getMatrices());
        ScreenRect parent = this.znova$stack().peek();
        if (parent != null) {
            // ScreenRect.intersection returns null for disjoint rectangles; vanilla's own
            // scissor stack pushes an empty rect in that case. Pushing null would throw.
            ScreenRect intersection = rect.intersection(parent);
            rect = intersection != null ? intersection : ScreenRect.empty();
        }
        this.znova$stack().push(rect);
    }

    @Inject(method = "disableScissor", at = @At("TAIL"))
    private void znova$popScissor(CallbackInfo ci) {
        this.znova$stack().poll();
    }

    @Override
    public ScreenRect znova$currentScissor() {
        return this.znova$stack().peek();
    }
}

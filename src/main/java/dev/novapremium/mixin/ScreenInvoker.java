package dev.novapremium.mixin;

import net.minecraft.client.gui.Drawable;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.Selectable;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Invokes {@link Screen#addDrawableChild}, which is protected and declared on {@code Screen}.
 * <p>
 * A {@code @Shadow} on a {@code TitleScreen} mixin cannot resolve it: Mixin looks for shadow
 * methods only among the target class's declared methods, not its superclasses. An invoker
 * mixin on {@code Screen} is applied to the declaring class, so it always resolves and can be
 * called through the inherited interface from the title screen.
 */
@Mixin(Screen.class)
public interface ScreenInvoker {
    @Invoker("addDrawableChild")
    <T extends Element & Drawable & Selectable> T nova$addDrawableChild(T drawable);
}

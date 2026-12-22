package dev.novapremium.mixin;

import dev.novapremium.util.BoundKeyProvider;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Exposes the bound key of a {@link KeyBinding} so helper modules can poll its physical state. */
@Mixin(KeyBinding.class)
public interface KeyBindingAccessor extends BoundKeyProvider {
    @Override
    @Accessor("boundKey")
    InputUtil.Key nova$getBoundKey();
}

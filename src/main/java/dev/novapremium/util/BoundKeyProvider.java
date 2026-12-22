package dev.novapremium.util;

import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;

/** Implemented by a mixin on {@link KeyBinding} to expose its bound key to client helpers. */
public interface BoundKeyProvider {
    InputUtil.Key nova$getBoundKey();
}

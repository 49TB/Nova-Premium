package dev.novapremium.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Writable handle on {@link MinecraftClient#session}.
 * <p>
 * 1.21.11 declares the field {@code private final Session session}, so the setter needs both
 * {@link Mutable} (to clear the final modifier) and an {@link Accessor} (to reach the private
 * field). This is the single point where the Account Manager swaps identities; no other
 * vanilla state is touched, which keeps skins, telemetry and the join handshake consistent
 * with whatever session is installed.
 */
@Mixin(MinecraftClient.class)
public interface MinecraftClientAccessor {
    @Mutable
    @Accessor("session")
    void nova$setSession(Session session);

    @Accessor("session")
    Session nova$getSession();
}

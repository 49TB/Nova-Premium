package dev.novapremium.mixin;

import net.minecraft.client.option.ServerList;
import net.minecraft.client.network.ServerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** Exposes the in-memory server list so the featured entry can be pinned at the top. */
@Mixin(ServerList.class)
public interface ServerListAccessor {
    @Accessor("servers")
    List<ServerInfo> nova$servers();
}

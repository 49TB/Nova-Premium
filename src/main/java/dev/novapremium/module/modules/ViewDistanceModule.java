package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;

/**
 * Caps the vanilla chunk render distance while enabled.
 * <p>
 * This is the single largest client-side FPS lever that needs no render hooks: the previous
 * value is captured on enable and restored exactly on disable or disconnect, so the player's
 * own setting is never lost.
 */
public final class ViewDistanceModule extends Module {
    private final SliderSetting chunks = addSetting(new SliderSetting("Chunks", 2.0F, 32.0F, 8.0F, false, 1.0F));

    private int previous = -1;

    public ViewDistanceModule() {
        super("View Distance", Category.PERFORMANCE, "Caps the chunk render distance to raise FPS.");
    }

    @Override
    public void onEnable() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options != null && this.previous < 0) {
            this.previous = client.options.getViewDistance().getValue();
        }
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options == null) {
            return;
        }
        if (this.previous < 0) {
            this.previous = client.options.getViewDistance().getValue();
        }
        client.options.getViewDistance().setValue(Math.round(this.chunks.getValue()));
    }

    @Override
    public void onDisable() {
        restore();
    }

    @Override
    public void onDisconnect() {
        restore();
    }

    private void restore() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options != null && this.previous >= 0) {
            client.options.getViewDistance().setValue(this.previous);
        }
        this.previous = -1;
    }
}

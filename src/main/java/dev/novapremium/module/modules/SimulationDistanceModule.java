package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;

/**
 * Lowers the simulation distance while enabled.
 * <p>
 * Fewer chunks are ticked, which helps most in singleplayer or on a local server. The
 * player's previous distance is restored when the module is switched off.
 */
public final class SimulationDistanceModule extends Module {
    private final SliderSetting chunks = addSetting(new SliderSetting("Chunks", 2.0F, 32.0F, 8.0F, false, 1.0F));

    private int previous = -1;

    public SimulationDistanceModule() {
        super("Simulation Distance", Category.PERFORMANCE, "Ticks fewer chunks to raise FPS and lower CPU load.");
    }

    @Override
    public void onEnable() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options != null && this.previous < 0) {
            this.previous = client.options.getSimulationDistance().getValue();
        }
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options == null) {
            return;
        }
        if (this.previous < 0) {
            this.previous = client.options.getSimulationDistance().getValue();
        }
        client.options.getSimulationDistance().setValue(Math.round(this.chunks.getValue()));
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
            client.options.getSimulationDistance().setValue(this.previous);
        }
        this.previous = -1;
    }
}

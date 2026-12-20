package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.ModeSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.particle.ParticlesMode;

/** Drops the vanilla particle setting while enabled and restores it afterwards. */
public final class ParticlesModule extends Module {
    private final ModeSetting mode = addSetting(new ModeSetting("Mode", 2, "All", "Decreased", "Minimal"));

    private ParticlesMode previous;

    public ParticlesModule() {
        super("Particles", Category.PERFORMANCE, "Reduces particle density to raise FPS.");
    }

    @Override
    public void onEnable() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options != null) {
            this.previous = client.options.getParticles().getValue();
        }
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options == null) {
            return;
        }
        if (this.previous == null) {
            this.previous = client.options.getParticles().getValue();
        }
        ParticlesMode[] values = ParticlesMode.values();
        int index = Math.min(this.mode.getIndex(), values.length - 1);
        client.options.getParticles().setValue(values[index]);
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
        if (client.options != null && this.previous != null) {
            client.options.getParticles().setValue(this.previous);
        }
        this.previous = null;
    }
}

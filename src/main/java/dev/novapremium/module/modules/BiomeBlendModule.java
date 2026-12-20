package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;

/**
 * Reduces the vanilla biome blend radius while enabled.
 * <p>
 * Blending recomputes block colours across the seam between biomes; turning it down is a
 * cheap frame-time win with almost no visual cost at low radius values. The previous radius
 * is restored on disable.
 */
public final class BiomeBlendModule extends Module {
    private final SliderSetting radius = addSetting(new SliderSetting("Radius", 0.0F, 14.0F, 0.0F, false, 1.0F));

    private int previous = -1;

    public BiomeBlendModule() {
        super("Biome Blend", Category.PERFORMANCE, "Reduces biome colour blending for cheaper chunk meshes.");
    }

    @Override
    public void onEnable() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options != null && this.previous < 0) {
            this.previous = client.options.getBiomeBlendRadius().getValue();
        }
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options == null) {
            return;
        }
        if (this.previous < 0) {
            this.previous = client.options.getBiomeBlendRadius().getValue();
        }
        client.options.getBiomeBlendRadius().setValue(Math.round(this.radius.getValue()));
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
            client.options.getBiomeBlendRadius().setValue(this.previous);
        }
        this.previous = -1;
    }
}

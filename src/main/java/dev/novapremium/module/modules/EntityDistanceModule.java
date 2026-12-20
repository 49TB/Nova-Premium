package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;

/**
 * Shortens vanilla's entity render distance via the entity distance scaling option, which
 * is the client-side half of an entity culling pass: fewer entities are ticked for
 * rendering and far ones stop being submitted at all. The previous value is restored when
 * the module is turned off.
 */
public final class EntityDistanceModule extends Module {
    private final SliderSetting scale = addSetting(new SliderSetting("Distance Scale", 0.25F, 1.0F, 0.5F, true, 0.05F));

    private double previous = -1.0D;

    public EntityDistanceModule() {
        super("Entity Distance", Category.PERFORMANCE, "Renders entities at a shorter distance to raise FPS.");
    }

    @Override
    public void onEnable() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options != null && this.previous < 0.0D) {
            this.previous = client.options.getEntityDistanceScaling().getValue();
        }
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options == null) {
            return;
        }
        if (this.previous < 0.0D) {
            this.previous = client.options.getEntityDistanceScaling().getValue();
        }
        client.options.getEntityDistanceScaling().setValue((double) this.scale.getValue());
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
        if (client.options != null && this.previous >= 0.0D) {
            client.options.getEntityDistanceScaling().setValue(this.previous);
        }
        this.previous = -1.0D;
    }
}

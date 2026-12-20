package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;

/**
 * Controls the vanilla enchantment glint speed and strength.
 * <p>
 * Minecraft 1.21.11 exposes both as game options, so this needs no rendering hooks. The
 * glint colour itself is baked into the item render pipeline and is not adjustable. Both
 * previous values are restored on disable.
 */
public final class GlintSpeedModule extends Module {
    private final SliderSetting speed = addSetting(new SliderSetting("Speed", 0.0F, 1.0F, 0.5F, true, 0.05F));
    private final SliderSetting strength = addSetting(new SliderSetting("Strength", 0.0F, 1.0F, 1.0F, true, 0.05F));

    private double previousSpeed = -1.0D;
    private double previousStrength = -1.0D;

    public GlintSpeedModule() {
        super("Glint Refinement", Category.VISUAL, "Controls the enchantment glint speed and strength.");
    }

    @Override
    public void onEnable() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options != null) {
            if (this.previousSpeed < 0.0D) {
                this.previousSpeed = client.options.getGlintSpeed().getValue();
            }
            if (this.previousStrength < 0.0D) {
                this.previousStrength = client.options.getGlintStrength().getValue();
            }
        }
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options == null) {
            return;
        }
        if (this.previousSpeed < 0.0D) {
            this.previousSpeed = client.options.getGlintSpeed().getValue();
        }
        if (this.previousStrength < 0.0D) {
            this.previousStrength = client.options.getGlintStrength().getValue();
        }
        client.options.getGlintSpeed().setValue((double) this.speed.getValue());
        client.options.getGlintStrength().setValue((double) this.strength.getValue());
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
        if (client.options != null) {
            if (this.previousSpeed >= 0.0D) {
                client.options.getGlintSpeed().setValue(this.previousSpeed);
            }
            if (this.previousStrength >= 0.0D) {
                client.options.getGlintStrength().setValue(this.previousStrength);
            }
        }
        this.previousSpeed = -1.0D;
        this.previousStrength = -1.0D;
    }
}

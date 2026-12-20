package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.SliderSetting;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.MathHelper;

/**
 * Smooth camera zoom.
 * <p>
 * The FOV option is interpolated down to {@code baseFov / magnification} while the module
 * is enabled and restored to the player's own value on disable, so nothing is left behind.
 * Vanilla clamps FOV to 30..110, which is why the target is clamped as well.
 */
public final class ZoomModule extends Module {
    private final SliderSetting magnification = addSetting(new SliderSetting("Magnification", 2.0F, 6.0F, 3.0F, false, 0.5F));

    private int baseFov = -1;
    private float currentFov = -1.0F;

    public ZoomModule() {
        super("Zoom", Category.VISUAL, "Smooth camera zoom with adjustable magnification.");
    }

    @Override
    public void onEnable() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options != null) {
            this.baseFov = client.options.getFov().getValue();
            this.currentFov = this.baseFov;
        }
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options == null) {
            return;
        }
        if (this.baseFov < 0) {
            this.baseFov = client.options.getFov().getValue();
        }

        float target = MathHelper.clamp(this.baseFov / Math.max(1.0F, this.magnification.getValue()), 30.0F, 110.0F);
        if (this.currentFov < 0.0F) {
            this.currentFov = this.baseFov;
        }
        this.currentFov += (target - this.currentFov) * 0.35F;
        if (Math.abs(target - this.currentFov) < 0.4F) {
            this.currentFov = target;
        }
        client.options.getFov().setValue(Math.round(this.currentFov));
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
        if (this.baseFov >= 0 && client.options != null) {
            client.options.getFov().setValue(this.baseFov);
        }
        this.baseFov = -1;
        this.currentFov = -1.0F;
    }
}

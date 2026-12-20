package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.BooleanSetting;
import net.minecraft.client.MinecraftClient;

/** Keeps the sprint key held while you are moving forward. */
public final class AutoSprintModule extends Module {
    private final BooleanSetting whileSneaking = addSetting(new BooleanSetting("While Sneaking", false));

    private boolean holdingSprint;

    public AutoSprintModule() {
        super("AutoSprint", Category.UTILITY, "Sprints automatically whenever you move forward.");
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.currentScreen != null) {
            release(client);
            return;
        }

        boolean sneakingBlocked = client.player.isSneaking() && !this.whileSneaking.getValue();
        boolean shouldSprint = client.options.forwardKey.isPressed() && !sneakingBlocked;

        if (shouldSprint && !this.holdingSprint) {
            client.options.sprintKey.setPressed(true);
            this.holdingSprint = true;
        } else if (!shouldSprint) {
            release(client);
        }
    }

    @Override
    public void onDisable() {
        release(MinecraftClient.getInstance());
    }

    @Override
    public void onDisconnect() {
        release(MinecraftClient.getInstance());
    }

    private void release(MinecraftClient client) {
        if (!this.holdingSprint) {
            return;
        }
        client.options.sprintKey.setPressed(false);
        this.holdingSprint = false;
    }
}

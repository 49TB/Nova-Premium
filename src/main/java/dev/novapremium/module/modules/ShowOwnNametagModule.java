package dev.novapremium.module.modules;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.ModuleManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.PlayerLikeEntity;

/**
 * Draws the local player's own nametag while in third person.
 * <p>
 * Vanilla hides the label of the camera entity in
 * {@code PlayerEntityRenderer.hasLabel(PlayerLikeEntity, double)}, and the player renderer adds
 * its own {@code shouldRenderName()} gate on top. The mixin re-enables the label for
 * {@code client.player} when the perspective is not first person and the HUD is visible, so the
 * label travels the normal {@code submitLabel} path: scoreboard team prefix and suffix, server
 * ranks and the formatted display name all appear exactly as other players see them.
 */
public final class ShowOwnNametagModule extends Module {
    public ShowOwnNametagModule() {
        super("Show Own Nametag", Category.VISUAL,
                "Draws your own nametag above your head in third person, exactly as other players see it.",
                false);
    }

    /** @return whether the label for {@code candidate} should be rendered by the renderer mixin */
    public static boolean shouldShowOwnLabel(PlayerLikeEntity candidate) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || candidate != client.player) {
            return false;
        }
        // F1 hides every label; first person has no body to hang a label over.
        if (!MinecraftClient.isHudEnabled() || client.options.getPerspective().isFirstPerson()) {
            return false;
        }
        if (client.player.isInvisible()) {
            return false;
        }
        ModuleManager manager = NovaPremiumClient.getModuleManager();
        if (manager == null) {
            return false;
        }
        ShowOwnNametagModule module = manager.get(ShowOwnNametagModule.class);
        return module != null && module.isEnabled();
    }
}

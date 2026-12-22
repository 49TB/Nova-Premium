package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.ModeSetting;
import dev.novapremium.module.setting.SliderSetting;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.KeyBindingUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

/**
 * Legit sprint-reset helper for sword, axe and mace trades.
 * <p>
 * It listens to confirmed melee hits on a living target while the local player is
 * sprinting. In {@code Smart W-Tap} mode it releases the forward input for the configured
 * number of client ticks and then resumes sprinting, which is the normal W-tap timing; in
 * {@code Visual Cue} mode it paints a short {@code RESET} pulse around the crosshair on the
 * hit tick so the reset can be timed by hand. Both modes share a minimum delay so rapid
 * clicks never stutter movement, and only the local key state is changed - every packet
 * stays vanilla.
 */
public final class SprintResetHelperModule extends Module {
    private static final int MODE_WTAP = 0;
    private static final int MODE_VISUAL = 1;
    private static final long CUE_DURATION_MS = 420L;
    private static final int SPRINT_BOOST_TICKS = 2;

    private final ModeSetting mode =
            addSetting(new ModeSetting("Mode", MODE_WTAP, "Smart W-Tap", "Visual Cue"));
    private final SliderSetting resetTicks =
            addSetting(new SliderSetting("Reset Ticks", 1.0F, 3.0F, 1.0F, false, 1.0F));
    private final SliderSetting minDelay =
            addSetting(new SliderSetting("Min Delay (ms)", 150.0F, 600.0F, 250.0F, false, 10.0F));
    private final BooleanSetting playersOnly =
            addSetting(new BooleanSetting("Players Only", true));

    private long lastTriggerMs;
    private long cueStartMs;

    private boolean resetting;
    private int resetTicksLeft;
    private boolean resetApplied;
    private boolean forcingForward;
    private boolean forcingSprint;
    private int sprintBoostLeft;

    public SprintResetHelperModule() {
        super("Sprint Reset Helper", Category.MOVEMENT,
                "Legit W-tap timing helper: resets your forward sprint after a hit or flashes a crosshair RESET cue.");
    }

    /* ------------------------------------------------------------ lifecycle */

    /** Called from the attack hook when the local player strikes {@code attacked}. */
    public void onAttack(PlayerEntity attacker, Entity attacked) {
        if (!isEnabled() || mc.player == null || mc.options == null || attacker != mc.player) {
            return;
        }
        if (!(attacked instanceof LivingEntity living) || !living.isAlive()) {
            return;
        }
        if (this.playersOnly.getValue() && !(living instanceof PlayerEntity)) {
            return;
        }
        if (!mc.player.isSprinting()) {
            return;
        }
        long now = Util.getMeasuringTimeMs();
        if (this.mode.getIndex() == MODE_VISUAL) {
            if (now - this.lastTriggerMs < Math.round(this.minDelay.getValue())) {
                return;
            }
            this.lastTriggerMs = now;
            this.cueStartMs = now;
            return;
        }
        if (this.resetting) {
            return;
        }
        if (!KeyBindingUtils.physicallyPressed(mc, mc.options.forwardKey)) {
            return;
        }
        if (now - this.lastTriggerMs < Math.round(this.minDelay.getValue())) {
            return;
        }
        cancelSprintBoost(mc);
        this.lastTriggerMs = now;
        this.resetting = true;
        this.resetTicksLeft = Math.max(1, Math.round(this.resetTicks.getValue()));
        this.resetApplied = false;
    }

    /**
     * Runs at the head of {@code KeyboardInput.tick}, before the client reads the key
     * bindings. While reset ticks remain, the forward key is forced up here so a fresh W
     * press or key repeat cannot skip a reset tick.
     */
    public void applyKeyState(MinecraftClient client) {
        if (!isEnabled() || client == null || client.options == null) {
            return;
        }
        if (!this.resetting || this.resetTicksLeft <= 0) {
            return;
        }
        KeyBindingUtils.forcePressed(client.options.forwardKey, false);
        this.forcingForward = true;
        this.resetTicksLeft--;
        this.resetApplied = true;
        if (client.player != null && client.player.isSprinting()) {
            client.player.setSprinting(false);
        }
    }

    @Override
    public void onTick() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null || client.options == null) {
            releaseKeys(client);
            return;
        }
        if (this.resetting) {
            if (this.resetTicksLeft > 0 || !this.resetApplied) {
                return;
            }
            finishReset(client);
        }
        if (this.sprintBoostLeft > 0) {
            this.sprintBoostLeft--;
            if (this.sprintBoostLeft == 0 && this.forcingSprint) {
                if (!KeyBindingUtils.physicallyPressed(client, client.options.sprintKey)) {
                    KeyBindingUtils.forcePressed(client.options.sprintKey, false);
                }
                this.forcingSprint = false;
            }
        }
    }

    @Override
    public void onDisable() {
        releaseKeys(MinecraftClient.getInstance());
    }

    @Override
    public void onDisconnect() {
        releaseKeys(MinecraftClient.getInstance());
        this.cueStartMs = 0L;
        this.lastTriggerMs = 0L;
    }

    private void finishReset(MinecraftClient client) {
        this.resetting = false;
        this.resetApplied = false;
        this.resetTicksLeft = 0;
        boolean forwardHeld = KeyBindingUtils.physicallyPressed(client, client.options.forwardKey);
        if (this.forcingForward) {
            KeyBindingUtils.forcePressed(client.options.forwardKey, forwardHeld);
            this.forcingForward = false;
        }
        if (!forwardHeld) {
            return;
        }
        // Tap the sprint key for a couple of ticks so vanilla starts sprinting again legally.
        this.sprintBoostLeft = SPRINT_BOOST_TICKS;
        if (!client.options.sprintKey.isPressed()) {
            KeyBindingUtils.forcePressed(client.options.sprintKey, true);
            this.forcingSprint = true;
        }
    }

    private void cancelSprintBoost(MinecraftClient client) {
        if (this.forcingSprint && client != null && client.options != null) {
            KeyBindingUtils.forcePressed(client.options.sprintKey,
                    KeyBindingUtils.physicallyPressed(client, client.options.sprintKey));
        }
        this.forcingSprint = false;
        this.sprintBoostLeft = 0;
    }

    private void releaseKeys(MinecraftClient client) {
        if (client != null && client.options != null) {
            KeyBinding forwardKey = client.options.forwardKey;
            KeyBinding sprintKey = client.options.sprintKey;
            if (this.forcingForward) {
                KeyBindingUtils.forcePressed(forwardKey,
                        KeyBindingUtils.physicallyPressed(client, forwardKey));
            }
            if (this.forcingSprint) {
                KeyBindingUtils.forcePressed(sprintKey,
                        KeyBindingUtils.physicallyPressed(client, sprintKey));
            }
        }
        this.resetting = false;
        this.resetApplied = false;
        this.resetTicksLeft = 0;
        this.forcingForward = false;
        this.forcingSprint = false;
        this.sprintBoostLeft = 0;
    }

    /* --------------------------------------------------------------- render */

    @Override
    public void onRenderHud(DrawContext context) {
        if (!isEnabled() || this.mode.getIndex() != MODE_VISUAL || mc.player == null) {
            return;
        }
        long now = Util.getMeasuringTimeMs();
        long elapsed = now - this.cueStartMs;
        if (this.cueStartMs <= 0L || elapsed < 0L || elapsed > CUE_DURATION_MS) {
            return;
        }
        TextRenderer textRenderer = mc.textRenderer;
        if (textRenderer == null) {
            return;
        }
        float progress = MathHelper.clamp(elapsed / (float) CUE_DURATION_MS, 0.0F, 1.0F);
        float fade = (1.0F - progress) * (1.0F - progress);
        float expand = 1.0F - (1.0F - progress) * (1.0F - progress);
        float centerX = context.getScaledWindowWidth() / 2.0F;
        float centerY = context.getScaledWindowHeight() / 2.0F;

        // Expanding timing ring around the crosshair.
        float ringSize = 15.0F + 21.0F * expand;
        float ringX = centerX - ringSize / 2.0F;
        float ringY = centerY - ringSize / 2.0F;
        RenderUtils.glow(context, ringX, ringY, ringSize, ringSize, ringSize / 2.0F,
                ColorUtils.scaleAlpha(Theme.glow(95), fade), 3, 2.0F);
        RenderUtils.roundedBorder(context, ringX, ringY, ringSize, ringSize, ringSize / 2.0F,
                1.4F, ColorUtils.scaleAlpha(Theme.primary(245), fade));

        // RESET chip floating just above the crosshair.
        String label = "RESET";
        float plateWidth = RenderUtils.boldWidth(textRenderer, label) + 12.0F;
        float plateHeight = 13.0F;
        float plateX = centerX - plateWidth / 2.0F;
        float plateY = centerY - 22.0F - 7.0F * expand;
        RenderUtils.roundedRect(context, plateX, plateY, plateWidth, plateHeight, 5.0F,
                ColorUtils.scaleAlpha(Theme.cardBg(), fade));
        RenderUtils.roundedBorderGradient(context, plateX, plateY, plateWidth, plateHeight, 5.0F,
                1.0F, ColorUtils.scaleAlpha(Theme.left(220), fade),
                ColorUtils.scaleAlpha(Theme.right(220), fade));
        RenderUtils.boldText(context, textRenderer, label, plateX + 6.0F, plateY + 2.5F,
                ColorUtils.scaleAlpha(Theme.primary(), fade), true);
    }
}

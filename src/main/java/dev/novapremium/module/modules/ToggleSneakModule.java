package dev.novapremium.module.modules;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.gui.HudEditorScreen;
import dev.novapremium.hud.HudModule;
import dev.novapremium.module.Category;
import dev.novapremium.module.ModuleManager;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.util.KeyBindingUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Util;

/**
 * Sneak-key toggle built for safe anchoring, crystal placement and speed bridging.
 * <p>
 * Press the vanilla sneak key to flip persistent sneaking on or off. The module keeps the
 * sneak binding held for you, so the state survives releasing the physical key. When
 * {@code Keep Sneak in Menus} is on the hold stays active while an inventory or another
 * screen is open; when it is off the hold is released for the duration of the screen and
 * restored on close. With {@code Disable While Flying} on, entering creative flight, elytra
 * gliding, spectator mode or a vehicle clears the toggle so movement can never feel stuck.
 * <p>
 * While sneaking, an optional frosted-glass {@code Sneaking} pill in the active theme accent
 * can be shown on the HUD and positioned in the HUD editor.
 */
public final class ToggleSneakModule extends HudModule {
    private static final int PILL_WIDTH = 82;
    private static final int PILL_HEIGHT = 20;
    private static final float CORNER = 8.0F;

    private final BooleanSetting keepInMenus =
            addSetting(new BooleanSetting("Keep Sneak in Menus", true));
    private final BooleanSetting disableWhileFlying =
            addSetting(new BooleanSetting("Disable While Flying", true));
    private final BooleanSetting showStatus =
            addSetting(new BooleanSetting("Show Status Indicator", true));

    private boolean sneaking;
    /** True while this module controls the sneak binding's pressed flag. */
    private boolean ownsKey;
    /** Set after a physical sneak press toggles sneaking off; keeps the key up until release. */
    private boolean suppressHeldPress;

    public ToggleSneakModule() {
        super("Toggle Sneak", Category.MOVEMENT,
                "Press your sneak key to toggle sneaking, with menu persistence and a themed HUD badge.");
    }

    /* -------------------------------------------------------------- routing */

    /**
     * Routes one raw key or mouse press to Toggle Sneak when it matches the vanilla sneak
     * binding and no screen is open. Keyboard and mouse mixins both call this single entry
     * point, so the binding check lives in one place.
     */
    public static void onRawBindingPress(MinecraftClient client, InputUtil.Key pressedKey) {
        if (client == null || client.options == null || client.currentScreen != null
                || pressedKey == null || client.options.sneakKey == null) {
            return;
        }
        InputUtil.Key bound = KeyBindingUtils.boundKey(client.options.sneakKey);
        if (bound == null || !bound.equals(pressedKey)) {
            return;
        }
        ModuleManager manager = NovaPremiumClient.getModuleManager();
        ToggleSneakModule module = manager == null ? null : manager.get(ToggleSneakModule.class);
        if (module != null && module.isEnabled()) {
            module.onSneakBindingPressed(client);
        }
    }

    /* ------------------------------------------------------------ lifecycle */

    /** Called when the bound sneak key is physically pressed while no screen is open. */
    public void onSneakBindingPressed(MinecraftClient client) {
        if (client == null || !isEnabled() || client.player == null || client.world == null) {
            return;
        }
        if (client.currentScreen != null) {
            return;
        }
        if (this.disableWhileFlying.getValue() && blockedWhileFlying(client)) {
            this.sneaking = false;
            this.suppressHeldPress = false;
            applySneakState(client);
            return;
        }
        boolean turningOn = !this.sneaking;
        this.sneaking = turningOn;
        this.suppressHeldPress = !turningOn;
        applySneakState(client);
    }

    /**
     * Re-applies the virtual sneak hold before the client reads its key bindings for the
     * tick, so releasing the physical key never flickers the toggled sneak off.
     */
    public void applySneakState(MinecraftClient client) {
        if (client == null || client.options == null || !isEnabled()) {
            return;
        }
        if (client.player == null || client.world == null) {
            return;
        }
        KeyBinding sneakKey = client.options.sneakKey;
        if (sneakKey == null) {
            return;
        }
        if (this.sneaking && this.disableWhileFlying.getValue() && blockedWhileFlying(client)) {
            this.sneaking = false;
            if (this.ownsKey) {
                restorePhysicalState(client, sneakKey);
                this.ownsKey = false;
            }
            return;
        }
        if (this.suppressHeldPress) {
            if (!KeyBindingUtils.physicallyPressed(client, sneakKey)) {
                this.suppressHeldPress = false;
            } else {
                KeyBindingUtils.forcePressed(sneakKey, false);
                return;
            }
        }
        if (this.sneaking) {
            boolean shouldPress = client.currentScreen == null || this.keepInMenus.getValue();
            KeyBindingUtils.forcePressed(sneakKey, shouldPress);
            this.ownsKey = true;
        } else if (this.ownsKey) {
            restorePhysicalState(client, sneakKey);
            this.ownsKey = false;
        }
    }

    @Override
    public void onTick() {
        applySneakState(MinecraftClient.getInstance());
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
        boolean wasOwning = this.ownsKey;
        this.sneaking = false;
        this.suppressHeldPress = false;
        this.ownsKey = false;
        if (wasOwning && client != null && client.options != null && client.options.sneakKey != null) {
            restorePhysicalState(client, client.options.sneakKey);
        }
    }

    private static void restorePhysicalState(MinecraftClient client, KeyBinding sneakKey) {
        KeyBindingUtils.forcePressed(sneakKey, KeyBindingUtils.physicallyPressed(client, sneakKey));
    }

    private static boolean blockedWhileFlying(MinecraftClient client) {
        return client.player == null
                || client.player.isSpectator()
                || client.player.getAbilities().flying
                || client.player.isGliding()
                || client.player.hasVehicle();
    }

    /* --------------------------------------------------------------- layout */

    @Override
    protected void renderContent(DrawContext context, TextRenderer textRenderer, int x, int y) {
        // Custom-frame element: everything draws in renderCustom.
    }

    @Override
    protected boolean hasCustomFrame() {
        return true;
    }

    @Override
    protected int getContentWidth() {
        return PILL_WIDTH - PADDING * 2;
    }

    @Override
    protected int getContentHeight() {
        return PILL_HEIGHT - PADDING * 2;
    }

    /* --------------------------------------------------------------- render */

    @Override
    protected void renderCustom(DrawContext context, TextRenderer textRenderer, int x, int y) {
        if (textRenderer == null || !this.showStatus.getValue()) {
            return;
        }
        boolean editor = mc.currentScreen instanceof HudEditorScreen;
        if (!editor && (mc.player == null || !this.sneaking)) {
            return;
        }
        int top = y;
        if (isLabelShown()) {
            RenderUtils.text(context, textRenderer, label(), x + 8.0F, y + 4.0F, getTextColor(), false);
            top += LINE + 2;
        }
        long now = Util.getMeasuringTimeMs();
        float pulse = 0.5F + 0.5F * (float) Math.sin(now / 240.0D);
        if (isBackgroundShown()) {
            RenderUtils.glow(context, x, top, PILL_WIDTH, PILL_HEIGHT, CORNER, Theme.glow(72), 3, 2.5F);
            RenderUtils.roundedRect(context, x, top, PILL_WIDTH, PILL_HEIGHT, CORNER, Theme.cardBg());
            RenderUtils.roundedBorderGradient(context, x, top, PILL_WIDTH, PILL_HEIGHT, CORNER, 1.0F,
                    Theme.left(185), Theme.right(160));
        }
        RenderUtils.circle(context, x + 13.0F, top + PILL_HEIGHT / 2.0F, 2.5F,
                Theme.primary(Math.round(170.0F + 85.0F * pulse)));
        RenderUtils.boldText(context, textRenderer, "Sneaking", x + 22.0F,
                top + (PILL_HEIGHT - 8.0F) / 2.0F, 0xFFFFFFFF, true);
    }
}

package dev.novapremium.module.modules;

import dev.novapremium.hud.HudModule;
import dev.novapremium.module.Category;
import dev.novapremium.util.ClickTracker;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.Theme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;

import java.util.Locale;

/**
 * Every information readout that lives on the HUD.
 * <p>
 * They are grouped in one file because each one is a single formatted line; the shared
 * behaviour (position, background, label, text colour) lives in {@link HudModule}.
 */
public final class InfoHudModules {
    private InfoHudModules() {
    }

    /* --------------------------------------------------------------- helpers */

    private abstract static class TextHud extends HudModule {
        private TextHud(String name, String description) {
            super(name, Category.OVERLAY, description);
        }

        protected abstract String getText();

        @Override
        protected int getContentWidth() {
            return widthOf(getText());
        }

        @Override
        protected int getContentHeight() {
            return LINE;
        }

        @Override
        protected void renderContent(DrawContext context, TextRenderer textRenderer, int x, int y) {
            RenderUtils.text(context, textRenderer, getText(), x, y, getTextColor(), false);
        }
    }

    private static String facingName(Direction direction) {
        return switch (direction) {
            case NORTH -> "North";
            case SOUTH -> "South";
            case EAST -> "East";
            case WEST -> "West";
            default -> "Up";
        };
    }

    /* --------------------------------------------------------------- modules */

    public static final class Fps extends TextHud {
        public Fps() {
            super("FPS", "Shows the current frames per second.");
        }

        @Override
        protected String getText() {
            return mc.getCurrentFps() + " FPS";
        }
    }

    /**
     * Live CPS from raw mouse presses.
     * <p>
     * Counting is done by {@link ClickTracker}, which is fed from the GLFW button callback
     * and keeps a one-second timestamp queue per button. There is no tick sampling here, so
     * fast click methods are reported accurately instead of being rounded down to 20 CPS.
     */
    public static final class Cps extends TextHud {
        public Cps() {
            super("CPS", "Left and right clicks per second, captured from raw mouse input.");
        }

        @Override
        protected String getText() {
            return "CPS " + ClickTracker.getLeftCps() + " / " + ClickTracker.getRightCps();
        }

        @Override
        public void onDisable() {
            ClickTracker.reset();
        }

        @Override
        public void onDisconnect() {
            ClickTracker.reset();
        }
    }

    public static final class Coordinates extends HudModule {
        public Coordinates() {
            super("Coordinates", Category.OVERLAY, "Your block coordinates.");
        }

        @Override
        protected int getContentWidth() {
            return 104;
        }

        @Override
        protected int getContentHeight() {
            return LINE;
        }

        @Override
        protected void renderContent(DrawContext context, TextRenderer textRenderer, int x, int y) {
            String text = "X 0  Y 0  Z 0";
            if (mc.player != null) {
                text = "X " + MathHelper.floor(mc.player.getX())
                        + "  Y " + MathHelper.floor(mc.player.getY())
                        + "  Z " + MathHelper.floor(mc.player.getZ());
            }
            RenderUtils.text(context, textRenderer, text, x, y, getTextColor(), false);
        }
    }

    /**
     * WASD and mouse indicators.
     * <p>
     * Movement labels are read from the player's live key bindings through
     * {@link KeyBinding#getBoundKeyLocalizedText()}, so rebinding Forward to {@code G} makes
     * the box show {@code G}. The two mouse buttons use fixed LMB/RMB labels and split the
     * full A-S-D row width between them, which keeps the block symmetrical.
     */
    public static final class Keystrokes extends HudModule {
        private static final int KEY = 18;
        private static final int GAP = 2;

        public Keystrokes() {
            super("Keystrokes", Category.OVERLAY, "Live movement and mouse button indicators using your own keybinds.");
        }

        private static int rowWidth() {
            return KEY * 3 + GAP * 2;
        }

        @Override
        protected int getContentWidth() {
            return rowWidth();
        }

        @Override
        protected int getContentHeight() {
            return KEY * 3 + GAP * 2;
        }

        @Override
        protected void renderContent(DrawContext context, TextRenderer textRenderer, int x, int y) {
            if (mc.options == null) {
                return;
            }
            float width = rowWidth();
            float topRow = y;
            float middleRow = y + KEY + GAP;
            float mouseRow = middleRow + KEY + GAP;

            drawKey(context, textRenderer, x + KEY + GAP, topRow, KEY,
                    keyName(mc.options.forwardKey), isDown(mc.options.forwardKey));
            drawKey(context, textRenderer, x, middleRow, KEY,
                    keyName(mc.options.leftKey), isDown(mc.options.leftKey));
            drawKey(context, textRenderer, x + KEY + GAP, middleRow, KEY,
                    keyName(mc.options.backKey), isDown(mc.options.backKey));
            drawKey(context, textRenderer, x + (KEY + GAP) * 2.0F, middleRow, KEY,
                    keyName(mc.options.rightKey), isDown(mc.options.rightKey));

            // The two mouse keys share the movement row width, flush with its two edges.
            float mouseWidth = (width - GAP) / 2.0F;
            drawKey(context, textRenderer, x, mouseRow, mouseWidth, "LMB", isDown(mc.options.attackKey));
            drawKey(context, textRenderer, x + width - mouseWidth, mouseRow, mouseWidth,
                    "RMB", isDown(mc.options.useKey));
        }

        private void drawKey(DrawContext context, TextRenderer textRenderer, float x, float y, float width,
                             String label, boolean down) {
            int fill = down ? Theme.primary(175) : ColorUtils.rgba(0xFFFFFF, 20);
            RenderUtils.roundedRect(context, x, y, width, KEY, 3.5F, fill);
            if (!down) {
                RenderUtils.roundedBorder(context, x, y, width, KEY, 3.5F, 1.0F,
                        ColorUtils.rgba(0xFFFFFF, 22));
            }
            drawFittedLabel(context, textRenderer, label, x + width / 2.0F, y + KEY / 2.0F,
                    width - 4.0F, down ? 0xFF06131A : getTextColor());
        }

        /** Draws the label centred, shrinking it when a long rebind name would not fit. */
        private void drawFittedLabel(DrawContext context, TextRenderer textRenderer, String label,
                                     float centerX, float centerY, float maxWidth, int color) {
            if (label.isEmpty()) {
                return;
            }
            int textWidth = (int) Math.ceil(RenderUtils.textWidth(textRenderer, label));
            float scale = textWidth <= maxWidth ? 1.0F : maxWidth / textWidth;
            float drawX = centerX - textWidth * scale / 2.0F;
            float drawY = centerY - 4.0F * scale;
            if (scale >= 0.999F) {
                RenderUtils.text(context, textRenderer, label, drawX, drawY, color, false);
            } else {
                RenderUtils.scaledText(context, textRenderer, label, drawX, drawY, scale, color, false);
            }
        }

        private static String keyName(KeyBinding binding) {
            if (binding == null) {
                return "?";
            }
            String name = binding.getBoundKeyLocalizedText().getString();
            if (name == null || name.isEmpty()) {
                return "?";
            }
            return compact(name.toUpperCase(Locale.ROOT));
        }

        /** Keeps long modifier names readable inside the small key caps. */
        private static String compact(String name) {
            return switch (name) {
                case "LEFT SHIFT" -> "LSHFT";
                case "RIGHT SHIFT" -> "RSHFT";
                case "LEFT CONTROL" -> "LCTRL";
                case "RIGHT CONTROL" -> "RCTRL";
                case "LEFT ALT" -> "LALT";
                case "RIGHT ALT" -> "RALT";
                case "LEFT SUPER" -> "LWIN";
                case "RIGHT SUPER" -> "RWIN";
                case "SPACE" -> "SPC";
                default -> abbreviate(name);
            };
        }

        /** Localised modifier names fall back to their initials, e.g. "Linke Umschalt" -> "LU". */
        private static String abbreviate(String name) {
            String[] words = name.split(" ");
            if (words.length < 2) {
                return name;
            }
            StringBuilder initials = new StringBuilder();
            for (String word : words) {
                if (!word.isEmpty()) {
                    initials.append(word.charAt(0));
                }
            }
            return initials.length() >= 2 ? initials.toString() : name;
        }

        private static boolean isDown(KeyBinding binding) {
            return binding != null && binding.isPressed();
        }
    }

    /**
     * The four equipped armour pieces as item icons with a live durability readout.
     * <p>
     * The old rows printed the item's display name, which was long, localised and reduced to
     * an ellipsis at HUD scale. Each row now draws the real 16x16 item icon through
     * {@link DrawContext#drawItem(ItemStack, int, int)} - the same renderer the inventory and
     * the hotbar use, so models, dyes and enchantment glint match the stack exactly - followed
     * by the remaining durability as a percentage tinted green through amber to red.
     * <p>
     * The list is vertical: four rows on an 18 px pitch keep each icon legible without making
     * the element wide, and the empty-slot frames keep the block the same size before the
     * first piece is equipped.
     */
    public static final class Armor extends HudModule {
        private static final EquipmentSlot[] SLOTS = {
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
        };
        /** Native item icon size, and the row pitch that leaves a 2 px gap under each icon. */
        private static final int ICON = 16;
        private static final int ROW = ICON + 2;
        private static final int TEXT_GAP = 3;
        /** Room for {@code 100%}, the widest label the readout can produce. */
        private static final int LABEL_WIDTH = 24;
        private static final int GREEN = 0xFF5BE38A;
        private static final int AMBER = 0xFFFFC857;
        private static final int RED = 0xFFFF5D5D;
        private static final int EMPTY_FILL = 0x14FFFFFF;
        private static final int EMPTY_BORDER = 0x1FFFFFFF;
        private static final int EMPTY_TEXT = 0x66FFFFFF;

        public Armor() {
            super("Armor Status", Category.OVERLAY, "Your armour pieces as item icons with live durability.");
        }

        @Override
        protected int getContentWidth() {
            return ICON + TEXT_GAP + Math.max(LABEL_WIDTH, widthOf("100%"));
        }

        @Override
        protected int getContentHeight() {
            return (SLOTS.length - 1) * ROW + ICON;
        }

        @Override
        protected void renderContent(DrawContext context, TextRenderer textRenderer, int x, int y) {
            if (mc.player == null) {
                return;
            }
            int labelX = x + ICON + TEXT_GAP;
            for (int i = 0; i < SLOTS.length; i++) {
                ItemStack stack = mc.player.getEquippedStack(SLOTS[i]);
                int rowY = y + i * ROW;
                if (stack.isEmpty()) {
                    RenderUtils.roundedRect(context, x + 1, rowY + 1, ICON - 2, ICON - 2, 2.0F, EMPTY_FILL);
                    RenderUtils.roundedBorder(context, x + 1, rowY + 1, ICON - 2, ICON - 2, 2.0F, 1.0F, EMPTY_BORDER);
                    RenderUtils.text(context, textRenderer, "--", labelX, rowY + 4, EMPTY_TEXT, false);
                    continue;
                }

                context.drawItem(stack, x, rowY);
                if (stack.isDamageable()) {
                    int max = stack.getMaxDamage();
                    float remaining = max <= 0 ? 0.0F : (max - stack.getDamage()) / (float) max;
                    RenderUtils.text(context, textRenderer, Math.round(remaining * 100.0F) + "%",
                            labelX, rowY + 4, durabilityColor(remaining), false);
                } else {
                    // A piece that cannot take damage (a carved pumpkin, for example) has no
                    // percentage to report; a muted dash keeps the row height consistent.
                    RenderUtils.text(context, textRenderer, "--", labelX, rowY + 4, EMPTY_TEXT, false);
                }
            }
        }

        /** Green above two thirds, amber at half, red as the piece is about to break. */
        private static int durabilityColor(float remaining) {
            float value = MathHelper.clamp(remaining, 0.0F, 1.0F);
            return value >= 0.5F
                    ? ColorUtils.lerp(AMBER, GREEN, (value - 0.5F) * 2.0F)
                    : ColorUtils.lerp(RED, AMBER, value * 2.0F);
        }
    }

    public static final class Ping extends TextHud {
        public Ping() {
            super("Ping", "Your latency to the current server.");
        }

        @Override
        protected String getText() {
            if (mc.getNetworkHandler() == null || mc.player == null) {
                return "Ping --";
            }
            var entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
            return entry == null ? "Ping --" : "Ping " + entry.getLatency() + " ms";
        }
    }

    public static final class Speed extends TextHud {
        private double lastX;
        private double lastZ;
        private boolean sampled;
        private double blocksPerSecond;

        public Speed() {
            super("Speed", "Horizontal movement speed in blocks per second.");
        }

        @Override
        public void onTick() {
            if (mc.player == null) {
                this.sampled = false;
                this.blocksPerSecond = 0.0D;
                return;
            }
            if (!this.sampled) {
                this.lastX = mc.player.getX();
                this.lastZ = mc.player.getZ();
                this.sampled = true;
                return;
            }
            double dx = mc.player.getX() - this.lastX;
            double dz = mc.player.getZ() - this.lastZ;
            this.blocksPerSecond = Math.sqrt(dx * dx + dz * dz) * 20.0D;
            this.lastX = mc.player.getX();
            this.lastZ = mc.player.getZ();
        }

        @Override
        protected String getText() {
            return String.format(Locale.ROOT, "%.1f b/s", this.blocksPerSecond);
        }
    }

    public static final class Time extends TextHud {
        public Time() {
            super("Time", "World time and the current day number.");
        }

        @Override
        protected String getText() {
            if (mc.world == null) {
                return "Day 0  00:00";
            }
            long time = mc.world.getTimeOfDay();
            int day = (int) (time / 24000L) + 1;
            long dayTicks = time % 24000L;
            long hours = (dayTicks / 1000L + 6L) % 24L;
            long minutes = (long) ((dayTicks % 1000L) * 0.06D);
            return String.format(Locale.ROOT, "Day %d  %02d:%02d", day, hours, minutes);
        }
    }

    public static final class DirectionDisplay extends TextHud {
        public DirectionDisplay() {
            super("Direction", "The compass direction you are facing.");
        }

        @Override
        protected String getText() {
            if (mc.player == null) {
                return "Facing North";
            }
            return "Facing " + facingName(mc.player.getHorizontalFacing());
        }
    }

    public static final class Memory extends TextHud {
        public Memory() {
            super("Memory", "Used JVM heap in megabytes.");
        }

        @Override
        protected String getText() {
            Runtime runtime = Runtime.getRuntime();
            long used = (runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L);
            return "Mem " + used + " MB";
        }
    }

    public static final class Entities extends TextHud {
        private int count;

        public Entities() {
            super("Entity Count", "Number of loaded entities, updated once per tick.");
        }

        @Override
        public void onTick() {
            if (mc.world == null) {
                this.count = 0;
                return;
            }
            this.count = mc.world.getRegularEntityCount();
        }

        @Override
        protected String getText() {
            return "Entities " + this.count;
        }
    }

    public static final class Status extends TextHud {
        public Status() {
            super("Player Status", "Health, hunger and experience level.");
        }

        @Override
        protected String getText() {
            if (mc.player == null) {
                return "HP 20.0  Food 20  XP 0";
            }
            return String.format(Locale.ROOT, "HP %.1f  Food %d  XP %d",
                    mc.player.getHealth(),
                    mc.player.getHungerManager().getFoodLevel(),
                    mc.player.experienceLevel);
        }
    }
}

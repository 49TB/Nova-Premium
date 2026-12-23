package dev.novapremium.module.modules;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.hud.HudModule;
import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.ModuleManager;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.util.Animation;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.KeyNames;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.Theme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The classic client array list: every enabled module in a compact column, each row with a
 * dark translucent plate and a themed accent bar.
 * <p>
 * It is a regular {@link HudModule}, so the HUD editor can drag it like any other element
 * and its position lives in {@link dev.novapremium.hud.HudLayout}. Rows are sorted by text width
 * so the widest entry sits at the top, and every row slides in from the right while fading
 * when a module is enabled and slides out when it is disabled.
 */
public final class ArrayListModule extends HudModule {
    private static final int ROW_HEIGHT = 12;
    private static final int ROW_GAP = 2;
    private static final int TEXT_PADDING = 5;
    private static final int KEY_GAP = 4;
    private static final int MIN_WIDTH = 52;

    private final BooleanSetting showKeybinds = addSetting(new BooleanSetting("Show Keybinds", false));
    private final Map<Module, Entry> entries = new LinkedHashMap<>();

    public ArrayListModule() {
        super("ArrayList", Category.OVERLAY,
                "Draggable list of every enabled module, sorted by width.", false);
    }

    @Override
    protected int getContentWidth() {
        TextRenderer textRenderer = mc.textRenderer;
        ModuleManager manager = NovaPremiumClient.getModuleManager();
        if (textRenderer == null || manager == null) {
            return MIN_WIDTH;
        }
        int widest = MIN_WIDTH - TEXT_PADDING * 2;
        for (Module module : manager.getModules()) {
            if (!module.isHudListed()) {
                continue;
            }
            // Include rows that are still fading out, so they never paint outside the plate.
            if (module.isEnabled() || this.entries.containsKey(module)) {
                widest = Math.max(widest, rowTextWidth(textRenderer, module));
            }
        }
        return widest + TEXT_PADDING * 2;
    }

    @Override
    protected int getContentHeight() {
        int rows = Math.max(1, Math.max(enabledCount(), this.entries.size()));
        return rows * ROW_HEIGHT + (rows - 1) * ROW_GAP;
    }

    private int enabledCount() {
        ModuleManager manager = NovaPremiumClient.getModuleManager();
        if (manager == null) {
            return 0;
        }
        int count = 0;
        for (Module module : manager.getModules()) {
            if (module.isHudListed() && module.isEnabled()) {
                count++;
            }
        }
        return count;
    }

    private int rowTextWidth(TextRenderer textRenderer, Module module) {
        int width = (int) Math.ceil(RenderUtils.textWidth(textRenderer, module.getName()));
        if (this.showKeybinds.getValue() && module.getKeybind() != KeyNames.NONE) {
            width += KEY_GAP + (int) Math.ceil(RenderUtils.textWidth(textRenderer,
                    "[" + module.getKeybindName() + "]"));
        }
        return width;
    }

    @Override
    protected void renderContent(DrawContext context, TextRenderer textRenderer, int x, int y) {
        ModuleManager manager = NovaPremiumClient.getModuleManager();
        if (manager == null) {
            return;
        }
        sync(manager);

        List<Row> rows = new ArrayList<>();
        Iterator<Entry> iterator = this.entries.values().iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            float visibility = entry.animation.get();
            if (!entry.active && visibility < 0.02F) {
                iterator.remove();
                continue;
            }
            String key = null;
            if (this.showKeybinds.getValue() && entry.module.getKeybind() != KeyNames.NONE) {
                key = "[" + entry.module.getKeybindName() + "]";
            }
            rows.add(new Row(entry.module.getName(), key,
                    rowTextWidth(textRenderer, entry.module), visibility));
        }
        rows.sort(Comparator.comparingInt(Row::textWidth).reversed());

        int contentWidth = getContentWidth();
        float rowY = y;
        for (Row row : rows) {
            int plateWidth = row.textWidth + TEXT_PADDING * 2;
            float plateX = x + contentWidth - plateWidth;
            float visibility = row.visibility;

            RenderUtils.roundedRect(context, plateX, rowY, plateWidth, ROW_HEIGHT, 3.0F,
                    ColorUtils.rgba(0x0A0A0F, Math.round(192.0F * visibility)));

            float barX = plateX + plateWidth - 2.0F;
            RenderUtils.glow(context, barX, rowY + 1.0F, 2.0F, ROW_HEIGHT - 2.0F, 1.0F,
                    Theme.primary(Math.round(95.0F * visibility)), 3, 2.0F);
            RenderUtils.roundedRect(context, barX, rowY + 1.0F, 2.0F, ROW_HEIGHT - 2.0F, 1.0F,
                    Theme.primary(Math.round(255.0F * visibility)));

            float textRight = plateX + plateWidth - 7.0F;
            float textY = rowY + (ROW_HEIGHT - 8) / 2.0F;
            if (row.keyText != null) {
                int keyWidth = (int) Math.ceil(RenderUtils.textWidth(textRenderer, row.keyText));
                RenderUtils.text(context, textRenderer, row.keyText, textRight - keyWidth, textY,
                        Theme.primary(Math.round(220.0F * visibility)), false);
                textRight -= keyWidth + KEY_GAP;
            }
            RenderUtils.text(context, textRenderer, row.name,
                    textRight - RenderUtils.textWidth(textRenderer, row.name), textY,
                    ColorUtils.rgba(0xF2FBFF, Math.round(235.0F * visibility)), false);

            rowY += ROW_HEIGHT + ROW_GAP;
        }
    }

    private void sync(ModuleManager manager) {
        for (Module module : manager.getModules()) {
            Entry entry = this.entries.get(module);
            if (!module.isHudListed()) {
                if (entry != null) {
                    entry.active = false;
                    entry.animation.setTarget(0.0F);
                }
                continue;
            }
            if (module.isEnabled()) {
                if (entry == null) {
                    entry = new Entry(module);
                    this.entries.put(module, entry);
                }
                entry.active = true;
                entry.animation.setTarget(1.0F);
            } else if (entry != null) {
                entry.active = false;
                entry.animation.setTarget(0.0F);
            }
        }
    }

    @Override
    public void onDisconnect() {
        this.entries.clear();
    }

    private static final class Entry {
        private final Module module;
        private final Animation animation = new Animation(16.0F, 0.0F);
        private boolean active;

        private Entry(Module module) {
            this.module = module;
        }
    }

    private record Row(String name, String keyText, int textWidth, float visibility) {
    }
}

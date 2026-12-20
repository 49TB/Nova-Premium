package dev.novapremium.module.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.novapremium.config.ConfigManager;
import net.minecraft.util.math.MathHelper;

import java.util.Locale;

/**
 * An ARGB colour edited as four channels in the GUI.
 * <p>
 * Values are stored as packed {@code 0xAARRGGBB} integers and written to the config as
 * {@code "#AARRGGBB"} hex strings, so they stay readable and hand editable.
 */
public final class ColorSetting extends Setting {
    private final int defaultColor;
    private int color;
    /** Optional observer notified after the player changes the colour (never during load). */
    private Runnable changeListener;

    public ColorSetting(String name, int defaultColor) {
        super(name);
        this.defaultColor = defaultColor;
        this.color = defaultColor;
    }

    public int getColor() {
        return this.color;
    }

    public void setColor(int color) {
        if (this.color == color) {
            return;
        }
        this.color = color;
        // Coalesced: dragging a channel fires on every mouse event.
        ConfigManager.requestSave();
        if (this.changeListener != null) {
            this.changeListener.run();
        }
    }

    /** Registers an observer that runs after every successful colour change. */
    public void setChangeListener(Runnable listener) {
        this.changeListener = listener;
    }

    /** @param channel 0 = red, 1 = green, 2 = blue, 3 = alpha */
    public int getChannel(int channel) {
        return this.color >>> (24 - channel * 8) & 0xFF;
    }

    /** @param channel 0 = red, 1 = green, 2 = blue, 3 = alpha */
    public void setChannel(int channel, float value) {
        int level = MathHelper.clamp(Math.round(value * 255.0F), 0, 255);
        int shift = 24 - channel * 8;
        int next = (this.color & ~(0xFF << shift)) | (level << shift);
        setColor(next);
    }

    /** @param channel 0 = red, 1 = green, 2 = blue, 3 = alpha */
    public float getChannelRatio(int channel) {
        return getChannel(channel) / 255.0F;
    }

    public void reset() {
        setColor(this.defaultColor);
    }

    @Override
    public String getDisplayValue() {
        return String.format(Locale.ROOT, "#%08X", this.color);
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(getDisplayValue());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return;
        }
        String raw = element.getAsString().trim();
        if (raw.startsWith("#")) {
            raw = raw.substring(1);
        }
        try {
            long parsed = Long.parseLong(raw, 16);
            if (raw.length() <= 6) {
                parsed |= 0xFF000000L;
            }
            setColor((int) parsed);
        } catch (NumberFormatException ignored) {
            // Keep the current colour when the stored value is not valid hex.
        }
    }
}

package dev.novapremium.module.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.novapremium.config.ConfigManager;

import java.util.List;

/** A settings entry that cycles through a fixed list of named modes. */
public final class ModeSetting extends Setting {
    private List<String> modes;
    private final int defaultValue;
    private int index;
    /** True once a valid mode name was restored from a config file. */
    private boolean loaded;
    /** Optional observer notified after the player changes the mode (never during load). */
    private Runnable changeListener;

    public ModeSetting(String name, int defaultIndex, String... modes) {
        super(name);
        if (modes.length == 0) {
            throw new IllegalArgumentException("A mode setting needs at least one mode");
        }
        this.modes = List.of(modes);
        this.defaultValue = Math.floorMod(defaultIndex, modes.length);
        this.index = this.defaultValue;
    }

    public String getValue() {
        return this.modes.get(this.index);
    }

    public int getIndex() {
        return this.index;
    }

    public List<String> getModes() {
        return this.modes;
    }

    /**
     * Replaces the mode list for pickers whose options come from disk or from another
     * dynamic source (such as the wallpaper selector). The current value is kept when it is
     * still present; otherwise {@code preferred} is used, then the old value's replacement,
     * then the default. The index is clamped so the setting can never point out of range.
     */
    public void setModes(List<String> newModes, String preferred) {
        if (newModes == null || newModes.isEmpty()) {
            return;
        }
        String previous = this.modes.get(Math.floorMod(this.index, this.modes.size()));
        this.modes = List.copyOf(newModes);
        int next = preferred == null ? -1 : this.modes.indexOf(preferred);
        if (next < 0) {
            next = this.modes.indexOf(previous);
        }
        if (next < 0) {
            next = Math.floorMod(this.defaultValue, this.modes.size());
        }
        this.index = next;
    }

    /**
     * Whether {@link #fromJson} restored a known mode. A config without a Preset key, or
     * with an unknown name, keeps the colours it saved instead of snapping to a preset.
     */
    public boolean wasLoaded() {
        return this.loaded;
    }

    public void cycle() {
        setIndex(this.index + 1);
    }

    public void cycleBack() {
        setIndex(this.index - 1);
    }

    public void setIndex(int index) {
        int next = Math.floorMod(index, this.modes.size());
        if (this.index == next) {
            return;
        }
        this.index = next;
        ConfigManager.save();
        if (this.changeListener != null) {
            this.changeListener.run();
        }
    }

    /**
     * Changes the selected mode without writing the config, for callers that already have a
     * coalesced save pending or must not touch the disk from a render path.
     */
    public void setIndexSilently(int index) {
        this.index = Math.floorMod(index, this.modes.size());
    }

    /** Registers an observer that runs after every successful mode change. */
    public void setChangeListener(Runnable listener) {
        this.changeListener = listener;
    }

    public void reset() {
        setIndex(this.defaultValue);
    }

    @Override
    public String getDisplayValue() {
        return getValue();
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(getValue());
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            int index = this.modes.indexOf(element.getAsString());
            if (index >= 0) {
                this.loaded = true;
                setIndex(index);
            }
        }
    }
}

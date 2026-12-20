package dev.novapremium.module.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.novapremium.config.ConfigManager;

/** An on/off switch rendered as a neon pill in the ClickGUI. */
public final class BooleanSetting extends Setting {
    private final boolean defaultValue;
    private boolean value;

    public BooleanSetting(String name, boolean defaultValue) {
        super(name);
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public boolean getValue() {
        return this.value;
    }

    public void setValue(boolean value) {
        if (this.value == value) {
            return;
        }
        this.value = value;
        ConfigManager.save();
    }

    public void toggle() {
        setValue(!this.value);
    }

    public void reset() {
        setValue(this.defaultValue);
    }

    @Override
    public String getDisplayValue() {
        return this.value ? "ON" : "OFF";
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(this.value);
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()) {
            setValue(element.getAsBoolean());
        }
    }
}

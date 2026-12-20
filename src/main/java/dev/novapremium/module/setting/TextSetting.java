package dev.novapremium.module.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.novapremium.config.ConfigManager;

/**
 * A short free-text setting, edited inline in the module settings layer.
 * <p>
 * Used for custom HUD labels. Values are trimmed to {@code maxLength} characters and saved
 * through the coalesced config path, so typing a label does not write the file per keypress.
 */
public final class TextSetting extends Setting {
    private final String defaultValue;
    private final int maxLength;
    private String value;

    public TextSetting(String name, String defaultValue) {
        this(name, defaultValue, 32);
    }

    public TextSetting(String name, String defaultValue, int maxLength) {
        super(name);
        this.defaultValue = defaultValue == null ? "" : defaultValue;
        this.maxLength = Math.max(1, maxLength);
        this.value = this.defaultValue;
    }

    public String getValue() {
        return this.value;
    }

    public void setValue(String value) {
        String next = value == null ? "" : value;
        if (next.length() > this.maxLength) {
            next = next.substring(0, this.maxLength);
        }
        if (this.value.equals(next)) {
            return;
        }
        this.value = next;
        ConfigManager.requestSave();
    }

    public void reset() {
        setValue(this.defaultValue);
    }

    @Override
    public String getDisplayValue() {
        return this.value.isEmpty() ? "(module name)" : this.value;
    }

    @Override
    public JsonElement toJson() {
        return new JsonPrimitive(this.value);
    }

    @Override
    public void fromJson(JsonElement element) {
        if (element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            setValue(element.getAsString());
        }
    }
}

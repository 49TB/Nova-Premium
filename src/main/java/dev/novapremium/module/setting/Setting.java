package dev.novapremium.module.setting;

import com.google.gson.JsonElement;

/** Base type for every configurable module option shown in the ClickGUI. */
public abstract class Setting {
    private final String name;

    protected Setting(String name) {
        this.name = name;
    }

    public String getName() {
        return this.name;
    }

    /** Text shown on the right hand side of the setting row. */
    public abstract String getDisplayValue();

    /** Value written to {@code config/nova-premium.json}. */
    public abstract JsonElement toJson();

    /**
     * Applies a value read from the config file.
     * <p>
     * Implementations must ignore values they cannot understand so a stale or hand edited
     * config never breaks a setting: the default simply stays in place.
     */
    public abstract void fromJson(JsonElement element);
}

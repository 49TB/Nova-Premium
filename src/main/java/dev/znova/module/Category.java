package dev.znova.module;

/**
 * ClickGUI categories, in sidebar order.
 * <p>
 * The category no longer owns a colour: every accent in the client comes from the
 * {@link dev.znova.module.modules.ThemeModule}, so switching presets recolours the whole
 * sidebar and every card at once. A category only keeps its label and its single-glyph icon.
 */
public enum Category {
    SKYWARS("Skywars", "W"),
    PERFORMANCE("Performance", "P"),
    VISUAL("Visual", "V"),
    UTILITY("Utility", "U"),
    OVERLAY("Overlay", "O"),
    COSMETICS("Cosmetics", "C"),
    CLIENT("Client", "S");

    private final String displayName;
    private final String icon;

    Category(String displayName, String icon) {
        this.displayName = displayName;
        this.icon = icon;
    }

    public String getDisplayName() {
        return this.displayName;
    }

    /** Single glyph used on the sidebar tabs and module cards. */
    public String getIcon() {
        return this.icon;
    }
}

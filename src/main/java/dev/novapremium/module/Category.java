package dev.novapremium.module;

/**
 * ClickGUI categories, in sidebar order.
 * <p>
 * A category owns only its label. Every accent in the client comes from the
 * {@link dev.novapremium.module.modules.ThemeModule}, and the sidebar uses clean text-only
 * alignment: there are no letter or ASCII placeholder icons.
 * <p>
 * {@link #COMBAT} hosts the 1.21 PvP HUD suite and {@link #MOVEMENT} hosts the PvP movement
 * pack; every category renders the same card grid, count badge and {@code All | On} filter.
 */
public enum Category {
    OVERLAY("Overlay"),
    VISUAL("Visual"),
    UTILITY("Utility"),
    PERFORMANCE("Performance"),
    COSMETICS("Cosmetics"),
    COMBAT("Combat"),
    MOVEMENT("Movement"),
    CLIENT("Client");

    private final String displayName;

    Category(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return this.displayName;
    }
}

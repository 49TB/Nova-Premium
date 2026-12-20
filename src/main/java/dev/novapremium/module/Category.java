package dev.novapremium.module;

/**
 * ClickGUI categories, in sidebar order.
 * <p>
 * A category owns only its label and whether it is an upcoming hook. Every accent in the
 * client comes from the {@link dev.novapremium.module.modules.ThemeModule}, and the sidebar
 * uses clean text-only alignment: there are no letter or ASCII placeholder icons.
 * <p>
 * {@link #COMBAT} already hosts the Gear Highlight PvP helper. {@link #MOVEMENT} is the
 * prepared hook for the upcoming PvP movement modules: it has no modules yet, so the sidebar
 * marks it as coming soon and the content area shows a short placeholder message until the
 * first Movement module is registered.
 */
public enum Category {
    OVERLAY("Overlay", false),
    VISUAL("Visual", false),
    UTILITY("Utility", false),
    PERFORMANCE("Performance", false),
    COSMETICS("Cosmetics", false),
    COMBAT("Combat", false),
    MOVEMENT("Movement", true),
    CLIENT("Client", false);

    private final String displayName;
    private final boolean upcoming;

    Category(String displayName, boolean upcoming) {
        this.displayName = displayName;
        this.upcoming = upcoming;
    }

    public String getDisplayName() {
        return this.displayName;
    }

    /**
     * Whether this category is a hook reserved for upcoming PvP modules. It is only treated
     * as coming soon while it is still empty, so registering the first Movement module turns
     * it into a normal category with no code changes.
     */
    public boolean isUpcoming() {
        return this.upcoming;
    }
}

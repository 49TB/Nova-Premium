package dev.novapremium.account;

/**
 * How a saved account was authenticated.
 * <p>
 * 1.21.11's {@code Session} no longer carries an account type (the old
 * {@code Session.AccountType} enum was removed), so Nova Premium tracks it next to the credentials
 * and shows it as the badge in the Account Manager header and saved-account rows.
 */
public enum AccountType {
    /** Full Microsoft / Xbox Live login, yielding a real Minecraft Services token. */
    MICROSOFT("Microsoft"),
    /** A pasted username + access token pair, typically from a session server. */
    SESSION("Session"),
    /** A local username with a deterministic offline UUID. */
    OFFLINE("Offline");

    private final String displayName;

    AccountType(String displayName) {
        this.displayName = displayName;
    }

    /** Short label used by the UI badge. */
    public String displayName() {
        return this.displayName;
    }

    /** Parses a stored name, falling back to {@link #OFFLINE} for unknown values. */
    public static AccountType byName(String name) {
        if (name != null) {
            for (AccountType type : values()) {
                if (type.name().equalsIgnoreCase(name) || type.displayName.equalsIgnoreCase(name)) {
                    return type;
                }
            }
        }
        return OFFLINE;
    }
}

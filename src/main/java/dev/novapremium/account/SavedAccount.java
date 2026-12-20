package dev.novapremium.account;

import net.minecraft.client.session.Session;

import java.util.Optional;
import java.util.UUID;

/**
 * One persisted Nova Premium account.
 * <p>
 * Plain mutable fields (rather than a record) keep Gson deserialisation simple and let the
 * file survive fields added or removed in a later version: unknown keys are ignored and a
 * missing token simply reads back as an empty string.
 */
public final class SavedAccount {
    private String username = "";
    private String uuid = "";
    private String accessToken = "";
    private String type = AccountType.OFFLINE.name();
    private String xuid = "";
    private String clientId = "";

    /** Gson only. */
    public SavedAccount() {
    }

    private SavedAccount(String username, UUID uuid, String accessToken, AccountType type,
                         String xuid, String clientId) {
        this.username = username;
        this.uuid = uuid == null ? "" : uuid.toString();
        this.accessToken = accessToken == null ? "" : accessToken;
        this.type = type.name();
        this.xuid = xuid == null ? "" : xuid;
        this.clientId = clientId == null ? "" : clientId;
    }

    public static SavedAccount of(String username, UUID uuid, String accessToken, AccountType type,
                                  String xuid, String clientId) {
        return new SavedAccount(username, uuid, accessToken, type, xuid, clientId);
    }

    public String getUsername() {
        return this.username == null ? "" : this.username;
    }

    public String getUuid() {
        return this.uuid == null ? "" : this.uuid;
    }

    public String getAccessToken() {
        return this.accessToken == null ? "" : this.accessToken;
    }

    public AccountType accountType() {
        return AccountType.byName(this.type);
    }

    public String getXuid() {
        return this.xuid == null ? "" : this.xuid;
    }

    public String getClientId() {
        return this.clientId == null ? "" : this.clientId;
    }

    /** Parsed UUID, or {@code null} when the stored value is missing or malformed. */
    public UUID uuidOrNull() {
        return AccountManager.parseUuid(getUuid());
    }

    /** Whether the entry has enough data to be shown and applied. */
    public boolean isUsable() {
        return !getUsername().isBlank() && uuidOrNull() != null;
    }

    public boolean matches(UUID other) {
        UUID own = uuidOrNull();
        return own != null && other != null && own.equals(other);
    }

    /** Builds the vanilla session for this account. */
    public Session toSession() {
        UUID id = uuidOrNull();
        if (id == null) {
            id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + getUsername()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        return new Session(getUsername(), id, getAccessToken(), optional(getXuid()), optional(getClientId()));
    }

    private static Optional<String> optional(String value) {
        return value == null || value.isBlank() ? Optional.empty() : Optional.of(value);
    }

    /** First eight characters of the UUID, used by the compact header line. */
    public String shortUuid() {
        String value = getUuid();
        return value.length() <= 8 ? value : value.substring(0, 8);
    }
}

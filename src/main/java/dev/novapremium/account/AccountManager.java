package dev.novapremium.account;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.novapremium.NovaPremiumClient;
import dev.novapremium.mixin.MinecraftClientAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.session.Session;
import net.minecraft.util.Uuids;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.regex.Pattern;

/**
 * Nova Premium's account registry and session switcher.
 * <p>
 * Saved accounts live in their own file, {@code config/nova-premium/accounts.json}, next to the
 * regular client config. The file holds the access tokens, so it is written with
 * {@code CREATE}/{@code TRUNCATE_EXISTING} only inside the private config directory and is
 * never uploaded anywhere; the UI also spells this out in its footer.
 * <p>
 * Switching simply replaces {@link MinecraftClient}'s session through
 * {@link MinecraftClientAccessor}; the next server join (or game restart) authenticates with
 * the new identity. Changing accounts while already connected cannot re-authenticate the
 * live connection, which the screen warns about.
 */
public final class AccountManager {
    private static final AccountManager INSTANCE = new AccountManager();

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int FORMAT_VERSION = 1;
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final String PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile";

    private final List<SavedAccount> accounts = new ArrayList<>();
    private String activeUuid = "";
    private boolean loaded;

    private AccountManager() {
    }

    public static AccountManager get() {
        return INSTANCE;
    }

    /** All saved accounts, newest first. Triggers the one-time disk read. */
    public synchronized List<SavedAccount> accounts() {
        ensureLoaded();
        return List.copyOf(this.accounts);
    }

    /** The saved entry matching {@code uuid}, or {@code null}. */
    public synchronized SavedAccount find(UUID uuid) {
        ensureLoaded();
        if (uuid == null) {
            return null;
        }
        for (SavedAccount account : this.accounts) {
            if (account.matches(uuid)) {
                return account;
            }
        }
        return null;
    }

    /** Adds (or replaces) an account and makes it the active one. Call on the client thread. */
    public synchronized void remember(SavedAccount account) {
        ensureLoaded();
        if (account == null || !account.isUsable()) {
            return;
        }
        this.accounts.removeIf(existing -> existing.matches(account.uuidOrNull()));
        this.accounts.add(0, account);
        applySession(account);
        this.activeUuid = account.getUuid();
        save();
    }

    /** Switches to an already-saved account without reordering the list. */
    public synchronized void switchTo(SavedAccount account) {
        ensureLoaded();
        if (account == null || !account.isUsable()) {
            return;
        }
        applySession(account);
        this.activeUuid = account.getUuid();
        save();
    }

    /** Removes a saved entry. The live session is untouched. */
    public synchronized void remove(SavedAccount account) {
        ensureLoaded();
        if (account == null) {
            return;
        }
        this.accounts.removeIf(existing -> existing.matches(account.uuidOrNull()));
        if (account.matches(parseUuid(this.activeUuid))) {
            this.activeUuid = "";
        }
        save();
    }

    /** UUID currently marked active in the file, used only as a UI hint. */
    public synchronized String activeUuid() {
        ensureLoaded();
        return this.activeUuid;
    }

    private void applySession(SavedAccount account) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }
        Session session = account.toSession();
        ((MinecraftClientAccessor) client).nova$setSession(session);
        NovaPremiumClient.LOGGER.info("Nova Premium switched account to {} ({})",
                account.getUsername(), account.accountType().displayName());
    }

    /* --------------------------------------------------------------- logins */

    /** Builds an offline account, with the deterministic offline UUID vanilla uses. */
    public static SavedAccount offline(String username) {
        String name = username == null ? "" : username.trim();
        return SavedAccount.of(name, Uuids.getOfflinePlayerUuid(name), "",
                AccountType.OFFLINE, "", "");
    }

    /**
     * Resolves a pasted Minecraft access token into a saved account.
     * <p>
     * The token is the only input. The profile endpoint returns the authoritative username
     * ({@code name}) and UUID ({@code id}), so neither has to be typed by hand; the UUID is
     * normalised to the dashed form when the account is stored. The request runs on the shared
     * account executor, so the game thread never waits on the network.
     */
    public static CompletableFuture<SavedAccount> loginWithSession(String token) {
        return CompletableFuture.supplyAsync(() -> {
            String accessToken = token == null ? "" : token.trim();
            if (accessToken.isEmpty()) {
                throw new CompletionException(new AuthException("Paste a Minecraft access token."));
            }
            try {
                HttpJson.Response response = HttpJson.get(PROFILE_URL,
                        java.util.Map.of("Authorization", "Bearer " + accessToken));
                if (response.status() == 401 || response.status() == 403) {
                    throw new AuthException("That access token is invalid or has expired. Paste a fresh one.");
                }
                JsonObject profile = HttpJson.requireSuccess(response, "The access token was rejected.");
                String name = HttpJson.string(profile, "name");
                UUID uuid = parseUuid(HttpJson.string(profile, "id"));
                if (uuid == null || name.isBlank()) {
                    throw new AuthException("Minecraft did not return a profile for this token.");
                }
                return SavedAccount.of(name, uuid, accessToken, AccountType.SESSION, "", "");
            } catch (AuthException exception) {
                throw new CompletionException(exception);
            } catch (IOException exception) {
                throw new CompletionException(new AuthException(
                        "Could not reach the Minecraft profile service. Check your connection.", exception));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new CompletionException(new AuthException("The login was interrupted.", exception));
            }
        }, HttpJson.EXECUTOR);
    }

    /** Vanilla-compatible username rule: 3-16 characters, letters, digits and underscore. */
    public static boolean isValidUsername(String username) {
        return username != null && USERNAME.matcher(username.trim()).matches();
    }

    /** Accepts both dashed and undashed UUIDs, returning {@code null} for anything else. */
    public static UUID parseUuid(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        // Only the two real forms are accepted; UUID.fromString also parses short groups
        // such as "1-1-1-1-1", which would be a silent input mistake here.
        if (value.length() != 32 && value.length() != 36) {
            return null;
        }
        String dashed = value;
        if (value.length() == 32) {
            dashed = value.substring(0, 8) + "-" + value.substring(8, 12) + "-"
                    + value.substring(12, 16) + "-" + value.substring(16, 20) + "-"
                    + value.substring(20);
        }
        if (dashed.charAt(8) != '-' || dashed.charAt(13) != '-' || dashed.charAt(18) != '-'
                || dashed.charAt(23) != '-') {
            return null;
        }
        try {
            return UUID.fromString(dashed);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    /* ------------------------------------------------------------ persistence */

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("nova-premium").resolve("accounts.json");
    }

    private synchronized void ensureLoaded() {
        if (this.loaded) {
            return;
        }
        this.loaded = true;
        Path path = path();
        if (!Files.exists(path)) {
            return;
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                NovaPremiumClient.LOGGER.warn("Nova Premium accounts file is not a JSON object, ignoring it");
                return;
            }
            JsonObject root = parsed.getAsJsonObject();
            if (root.has("active") && !root.get("active").isJsonNull()) {
                this.activeUuid = root.get("active").getAsString();
            }
            if (!root.has("accounts") || !root.get("accounts").isJsonArray()) {
                return;
            }
            JsonArray array = root.getAsJsonArray("accounts");
            for (JsonElement element : array) {
                try {
                    SavedAccount account = GSON.fromJson(element, SavedAccount.class);
                    if (account != null && account.isUsable()
                            && this.accounts.stream().noneMatch(existing -> existing.matches(account.uuidOrNull()))) {
                        this.accounts.add(account);
                    }
                } catch (RuntimeException exception) {
                    NovaPremiumClient.LOGGER.warn("Skipping an invalid Nova Premium account entry", exception);
                }
            }
        } catch (Exception exception) {
            NovaPremiumClient.LOGGER.warn("Could not read the Nova Premium accounts file", exception);
        }
    }

    private void save() {
        JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT_VERSION);
        root.addProperty("active", this.activeUuid);
        JsonArray array = new JsonArray();
        for (SavedAccount account : this.accounts) {
            array.add(GSON.toJsonTree(account));
        }
        root.add("accounts", array);

        Path path = path();
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            NovaPremiumClient.LOGGER.warn("Could not save the Nova Premium accounts file", exception);
        }
    }
}

package dev.novapremium.account;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Microsoft account login using the OAuth 2.0 device-code flow, then the standard
 * Xbox Live -&gt; XSTS -&gt; Minecraft Services token chain.
 * <p>
 * The public Minecraft launcher's client id is a legacy {@code login.live.com} client, so the
 * device-code endpoints and the MBI_SSL scope are the live.com pair rather than the Azure AD
 * {@code /consumers/oauth2/v2.0/} endpoints (which reject this client id). The RPS ticket is
 * therefore sent with the legacy {@code t=} prefix.
 * <p>
 * Everything runs on {@link HttpJson#EXECUTOR}: the returned future completes off the game
 * thread, and callers marshal back with {@code MinecraftClient.execute}. {@code cancelled} is
 * polled between requests so {@link MicrosoftAuthManager} can abort a login the player
 * explicitly cancelled without leaking a thread; closing the Account Manager is not a cancel.
 */
public final class MicrosoftAuth {
    /** Public client id of the official Minecraft launcher; not a secret. */
    private static final String CLIENT_ID = "00000000402B5328";
    private static final String DEVICE_CODE_URL = "https://login.live.com/oauth20_connect.srf";
    private static final String TOKEN_URL = "https://login.live.com/oauth20_token.srf";
    private static final String SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";
    private static final String DEVICE_GRANT = "urn:ietf:params:oauth:grant-type:device_code";

    private static final String XBL_URL = "https://user.auth.xboxlive.com/user/authenticate";
    private static final String XSTS_URL = "https://xsts.auth.xboxlive.com/xsts/authorize";
    private static final String MC_LOGIN_URL = "https://api.minecraftservices.com/authentication/login_with_xbox";
    private static final String MC_PROFILE_URL = "https://api.minecraftservices.com/minecraft/profile";

    private MicrosoftAuth() {
    }

    /** What the player has to type at the verification page. */
    public record DeviceCode(String deviceCode, String userCode, String verificationUri,
                             int intervalSeconds, int expiresInSeconds) {
    }

    /** A fully authenticated Minecraft identity. */
    public record Profile(UUID uuid, String username, String accessToken, String xuid) {
    }

    /**
     * Starts a device-code login.
     *
     * @param onCode    called once, on the worker thread, with the code to show in the UI
     * @param cancelled polled between requests; returning {@code true} aborts the login
     */
    public static CompletableFuture<Profile> login(Consumer<DeviceCode> onCode, BooleanSupplier cancelled) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return run(onCode, cancelled);
            } catch (AuthException exception) {
                throw new CompletionException(exception);
            } catch (IOException exception) {
                throw new CompletionException(new AuthException(
                        "Could not reach Microsoft. Check your internet connection.", exception));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new CompletionException(new AuthException("The login was interrupted."));
            }
        }, HttpJson.EXECUTOR);
    }

    private static Profile run(Consumer<DeviceCode> onCode, BooleanSupplier cancelled)
            throws IOException, InterruptedException, AuthException {
        JsonObject device = HttpJson.requireSuccess(HttpJson.postForm(DEVICE_CODE_URL, Map.of(
                        "client_id", CLIENT_ID,
                        "scope", SCOPE,
                        "response_type", "device_code")),
                "Microsoft did not return a login code.");

        String deviceCode = HttpJson.string(device, "device_code");
        String userCode = HttpJson.string(device, "user_code");
        if (deviceCode.isEmpty() || userCode.isEmpty()) {
            throw new AuthException("Microsoft did not return a login code.");
        }
        DeviceCode code = new DeviceCode(
                deviceCode,
                userCode,
                fallback(HttpJson.string(device, "verification_uri"), "https://www.microsoft.com/link"),
                Math.max(2, HttpJson.integer(device, "interval", 5)),
                Math.max(60, HttpJson.integer(device, "expires_in", 900)));
        onCode.accept(code);

        JsonObject token = pollForToken(code, cancelled);
        String microsoftToken = HttpJson.string(token, "access_token");
        if (microsoftToken.isEmpty()) {
            throw new AuthException("Microsoft did not return an access token.");
        }
        return exchangeForMinecraft(microsoftToken);
    }

    private static JsonObject pollForToken(DeviceCode code, BooleanSupplier cancelled)
            throws IOException, InterruptedException, AuthException {
        int interval = code.intervalSeconds();
        long deadline = System.currentTimeMillis() + code.expiresInSeconds() * 1000L;
        while (true) {
            if (cancelled.getAsBoolean()) {
                throw new AuthException("Login cancelled.");
            }
            if (System.currentTimeMillis() + interval * 1000L > deadline) {
                throw new AuthException("The login code expired. Please start again.");
            }
            Thread.sleep(interval * 1000L);

            HttpJson.Response response = HttpJson.postForm(TOKEN_URL, Map.of(
                    "grant_type", DEVICE_GRANT,
                    "client_id", CLIENT_ID,
                    "device_code", code.deviceCode()));
            if (response.ok()) {
                return response.body();
            }
            String error = HttpJson.string(response.body(), "error");
            if ("authorization_pending".equals(error)) {
                continue;
            }
            if ("slow_down".equals(error)) {
                interval += 5;
                continue;
            }
            if ("authorization_declined".equals(error)) {
                throw new AuthException("The Microsoft sign-in was declined.");
            }
            if ("expired_token".equals(error)) {
                throw new AuthException("The login code expired. Please start again.");
            }
            String description = HttpJson.string(response.body(), "error_description");
            throw new AuthException(description.isEmpty()
                    ? "Microsoft sign-in failed." : description);
        }
    }

    private static Profile exchangeForMinecraft(String microsoftToken)
            throws IOException, InterruptedException, AuthException {
        JsonObject xblBody = new JsonObject();
        JsonObject xblProperties = new JsonObject();
        xblProperties.addProperty("AuthMethod", "RPS");
        xblProperties.addProperty("SiteName", "user.auth.xboxlive.com");
        xblProperties.addProperty("RpsTicket", "t=" + microsoftToken);
        xblBody.add("Properties", xblProperties);
        xblBody.addProperty("RelyingParty", "http://auth.xboxlive.com");
        xblBody.addProperty("TokenType", "JWT");

        JsonObject xbl = HttpJson.requireSuccess(
                HttpJson.postJson(XBL_URL, xblBody, Map.of()),
                "Xbox Live rejected the Microsoft token.");
        String xblToken = HttpJson.string(xbl, "Token");
        String userHash = "";
        String xuid = "";
        if (xbl.has("DisplayClaims") && xbl.get("DisplayClaims").isJsonObject()) {
            JsonObject claims = xbl.getAsJsonObject("DisplayClaims");
            if (claims.has("xui") && claims.get("xui").isJsonArray()) {
                JsonArray xui = claims.getAsJsonArray("xui");
                if (!xui.isEmpty() && xui.get(0).isJsonObject()) {
                    userHash = HttpJson.string(xui.get(0).getAsJsonObject(), "uhs");
                    xuid = HttpJson.string(xui.get(0).getAsJsonObject(), "xid");
                }
            }
        }
        if (xblToken.isEmpty() || userHash.isEmpty()) {
            throw new AuthException("Xbox Live did not return a usable token.");
        }

        JsonObject xstsBody = new JsonObject();
        JsonObject xstsProperties = new JsonObject();
        xstsProperties.addProperty("SandboxId", "RETAIL");
        JsonArray userTokens = new JsonArray();
        userTokens.add(xblToken);
        xstsProperties.add("UserTokens", userTokens);
        xstsBody.add("Properties", xstsProperties);
        xstsBody.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
        xstsBody.addProperty("TokenType", "JWT");

        HttpJson.Response xstsResponse = HttpJson.postJson(XSTS_URL, xstsBody, Map.of());
        if (xstsResponse.status() == 401) {
            throw new AuthException(xstsReason(HttpJson.string(xstsResponse.body(), "XErr")));
        }
        JsonObject xsts = HttpJson.requireSuccess(xstsResponse, "Xbox authorization failed.");
        String xstsToken = HttpJson.string(xsts, "Token");
        if (xstsToken.isEmpty()) {
            throw new AuthException("Xbox authorization failed.");
        }

        JsonObject loginBody = new JsonObject();
        loginBody.addProperty("identityToken", "XBL3.0 x=" + userHash + ";" + xstsToken);
        JsonObject minecraft = HttpJson.requireSuccess(
                HttpJson.postJson(MC_LOGIN_URL, loginBody, Map.of()),
                "Minecraft rejected the Xbox identity.");
        String accessToken = HttpJson.string(minecraft, "access_token");
        if (accessToken.isEmpty()) {
            throw new AuthException("Minecraft did not return an access token.");
        }

        JsonObject profile = HttpJson.requireSuccess(
                HttpJson.get(MC_PROFILE_URL, Map.of("Authorization", "Bearer " + accessToken)),
                "This account does not own Minecraft: Java Edition.");
        UUID uuid = AccountManager.parseUuid(HttpJson.string(profile, "id"));
        String username = HttpJson.string(profile, "name");
        if (uuid == null || username.isEmpty()) {
            throw new AuthException("Minecraft did not return a profile for this account.");
        }
        return new Profile(uuid, username, accessToken, xuid);
    }

    /**
     * XErr values are 64-bit identifiers (2148916233 is already past int range), so they are
     * matched as the decimal string the JSON number round-trips to.
     */
    private static String xstsReason(String error) {
        return switch (error) {
            case "2148916233" -> "This Microsoft account has no Xbox profile. Sign up for Xbox first.";
            case "2148916235" -> "Xbox Live is not available in this account's region.";
            case "2148916236", "2148916237" -> "This account needs adult verification (South Korea).";
            case "2148916238" -> "This is a child account and must be added to a Microsoft family.";
            default -> "Xbox authorization failed (XErr "
                    + (error == null || error.isBlank() ? "unknown" : error) + ").";
        };
    }

    private static String fallback(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}

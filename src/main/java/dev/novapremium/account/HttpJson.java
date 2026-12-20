package dev.novapremium.account;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.StringJoiner;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Minimal JSON-over-HTTP helper for the account flows.
 * <p>
 * Uses only {@link HttpClient} from the JDK and the Gson copy Minecraft already ships, so
 * the mod needs no extra Maven dependency. All calls are blocking and are always executed on
 * {@link #EXECUTOR}; the game thread never waits on the network.
 */
final class HttpJson {
    /** Daemon pool shared by the Microsoft device flow and the session-token validation. */
    static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "Nova Premium-Accounts");
        thread.setDaemon(true);
        return thread;
    });

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private HttpJson() {
    }

    /** Status plus decoded body; callers decide whether a non-2xx code is expected. */
    record Response(int status, JsonObject body) {
        boolean ok() {
            return this.status >= 200 && this.status < 300;
        }
    }

    static Response get(String url, Map<String, String> headers) throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .GET();
        headers.forEach(builder::header);
        return send(builder.build());
    }

    static Response postForm(String url, Map<String, String> form) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(encode(form), StandardCharsets.UTF_8))
                .build();
        return send(request);
    }

    static Response postJson(String url, JsonObject body, Map<String, String> headers)
            throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        headers.forEach(builder::header);
        return send(builder.build());
    }

    private static Response send(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> response = CLIENT.send(request,
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return new Response(response.statusCode(), parse(response.body()));
    }

    private static JsonObject parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return new JsonObject();
        }
        try {
            JsonElement element = JsonParser.parseString(raw);
            return element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
        } catch (RuntimeException ignored) {
            // HTML error pages and truncated bodies are reported through the status code.
            return new JsonObject();
        }
    }

    /** Returns the body of a 2xx response, or throws the provider's own message. */
    static JsonObject requireSuccess(Response response, String fallback) throws AuthException {
        if (response.ok()) {
            return response.body();
        }
        throw new AuthException(describe(response, fallback));
    }

    private static String describe(Response response, String fallback) {
        JsonObject body = response.body();
        String detail = string(body, "error_description");
        if (detail.isEmpty()) {
            detail = string(body, "message");
        }
        if (detail.isEmpty()) {
            String error = string(body, "error");
            if (!error.isEmpty() && !"invalid_grant".equals(error)) {
                detail = error;
            }
        }
        String message = detail.isEmpty() ? fallback : detail;
        if (response.status() == 401) {
            return message + " (401 Unauthorized)";
        }
        if (response.status() == 403) {
            return message + " (403 Forbidden)";
        }
        return message + " (HTTP " + response.status() + ")";
    }

    static String string(JsonObject object, String key) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return "";
        }
        try {
            return object.get(key).getAsString();
        } catch (RuntimeException exception) {
            return "";
        }
    }

    static int integer(JsonObject object, String key, int fallback) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return object.get(key).getAsInt();
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private static String encode(Map<String, String> form) {
        StringJoiner joiner = new StringJoiner("&");
        form.forEach((key, value) -> joiner.add(
                URLEncoder.encode(key, StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(value, StandardCharsets.UTF_8)));
        return joiner.toString();
    }
}

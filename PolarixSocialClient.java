package gg.arkogtag.polarix;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PolarixSocialClient {
    private static final String SUPABASE_URL = "https://yenmkrdrxzcwqoxmhbzo.supabase.co";
    private static final String PUBLISHABLE_KEY = "sb_publishable_poiG0hCKLQfBP-9eEVQ-9A_D3MhVitW";
    private static final URI ENDPOINT = URI.create(SUPABASE_URL + "/functions/v1/polarix-social");
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(12)).build();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "POLARIX-Social");
        thread.setDaemon(true);
        return thread;
    });

    private static volatile String token;
    private static volatile String status = "Not connected";
    private static volatile String lastError = "";
    private static volatile boolean connecting;

    private PolarixSocialClient() {}

    public static String status() { return status; }
    public static String lastError() { return lastError; }
    public static boolean isConnecting() { return connecting; }
    public static boolean isConnected() { return token != null && !token.isBlank(); }

    public static void connect() {
        if (connecting) return;
        connecting = true;
        status = "Connecting...";
        lastError = "";
        WORKER.submit(() -> {
            try {
                Minecraft mc = Minecraft.getInstance();
                var user = mc.getUser();
                UUID uuid = user.getProfileId();
                if (uuid == null || user.getName() == null || user.getName().isBlank()) {
                    throw new IOException("A signed-in Microsoft/Minecraft account is required.");
                }

                loadToken();
                if (token != null) {
                    try {
                        JsonObject me = post("me", new JsonObject(), token);
                        if (me.has("profile")) {
                            status = "Connected as " + user.getName();
                            connecting = false;
                            return;
                        }
                    } catch (Exception ignored) {
                        token = null;
                    }
                }

                JsonObject challengeRequest = new JsonObject();
                challengeRequest.addProperty("action", "challenge");
                challengeRequest.addProperty("uuid", uuid.toString());
                challengeRequest.addProperty("name", user.getName());
                JsonObject challenge = postRaw(challengeRequest);
                String challengeId = challenge.get("challengeId").getAsString();
                String serverId = challenge.get("serverId").getAsString();

                // The Microsoft access token is passed only to Minecraft's own session service.
                // It is never included in any request to POLARIX/Supabase.
                joinMinecraftSession(uuid, user.getAccessToken(), serverId);

                JsonObject verifyRequest = new JsonObject();
                verifyRequest.addProperty("action", "verify");
                verifyRequest.addProperty("challengeId", challengeId);
                verifyRequest.addProperty("serverId", serverId);
                JsonObject verified = postRaw(verifyRequest);
                token = verified.get("token").getAsString();
                saveToken();
                status = "Connected as " + user.getName();
            } catch (Exception e) {
                lastError = safeMessage(e);
                status = "Connection failed";
            } finally {
                connecting = false;
            }
        });
    }


    private static void joinMinecraftSession(UUID uuid, String accessToken, String serverId)
            throws IOException, InterruptedException {
        JsonObject proof = new JsonObject();
        proof.addProperty("accessToken", accessToken);
        proof.addProperty("selectedProfile", uuid.toString().replace("-", ""));
        proof.addProperty("serverId", serverId);
        HttpRequest request = HttpRequest.newBuilder(URI.create(
                        "https://sessionserver.mojang.com/session/minecraft/join"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(proof.toString(), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 204) {
            throw new IOException("Minecraft account verification failed (HTTP " + response.statusCode() + ").");
        }
    }

    public static CompletableFuture<JsonObject> request(String action, JsonObject payload) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                if (token == null || token.isBlank()) throw new IOException("Connect your Minecraft account first.");
                JsonObject body = payload == null ? new JsonObject() : payload.deepCopy();
                body.addProperty("action", action);
                return post(action, body, token);
            } catch (Exception e) {
                throw new java.util.concurrent.CompletionException(e);
            }
        }, WORKER);
    }

    public static void logout() {
        WORKER.submit(() -> {
            try {
                if (token != null) {
                    JsonObject offline = new JsonObject();
                    offline.addProperty("status", "offline");
                    post("presence", offline, token);
                    post("logout", new JsonObject(), token);
                }
            } catch (Exception ignored) {
            } finally {
                token = null;
                try { Files.deleteIfExists(tokenPath()); } catch (IOException ignored) {}
                status = "Not connected";
            }
        });
    }

    private static JsonObject post(String action, JsonObject body, String bearer) throws IOException, InterruptedException {
        body.addProperty("action", action);
        return send(body, bearer);
    }

    private static JsonObject postRaw(JsonObject body) throws IOException, InterruptedException {
        return send(body, null);
    }

    private static JsonObject send(JsonObject body, String bearer) throws IOException, InterruptedException {
        HttpRequest.Builder builder = HttpRequest.newBuilder(ENDPOINT)
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json")
                .header("apikey", PUBLISHABLE_KEY)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));
        if (bearer != null) builder.header("Authorization", "Bearer " + bearer);
        HttpResponse<String> response = HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        JsonObject result = JsonParser.parseString(response.body()).getAsJsonObject();
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException(result.has("error") ? result.get("error").getAsString() : "HTTP " + response.statusCode());
        }
        return result;
    }

    private static Path tokenPath() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("polarix-social-session.json");
    }

    private static void loadToken() {
        if (token != null) return;
        Path path = tokenPath();
        if (!Files.exists(path)) return;
        try {
            JsonObject saved = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            if (saved.has("token")) token = saved.get("token").getAsString();
        } catch (Exception ignored) {
            token = null;
        }
    }

    private static void saveToken() throws IOException {
        Path path = tokenPath();
        Files.createDirectories(path.getParent());
        JsonObject saved = new JsonObject();
        saved.addProperty("token", token);
        Files.writeString(path, saved.toString(), StandardCharsets.UTF_8);
    }

    private static String safeMessage(Exception e) {
        String message = e.getMessage();
        if (message == null || message.isBlank()) return "Could not connect. Check your internet connection.";
        return message.length() > 110 ? message.substring(0, 110) : message;
    }
}

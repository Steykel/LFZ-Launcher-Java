package com.lfz.services;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.lfz.utils.FileManager;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Implementación propia del flujo Microsoft Device Code para Minecraft.
 * Soporta cancelación inmediata, persistencia de sesión y renovación con refresh_token.
 */
public class MicrosoftAuthService {

    private static final String CLIENT_ID = "00000000402b5328";
    private static final String SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String SESSION_FILE_NAME = "ms_session.json";

    public static class LoginHandle {
        private final AtomicBoolean cancelled = new AtomicBoolean(false);

        public void cancel() {
            cancelled.set(true);
        }

        public boolean isCancelled() {
            return cancelled.get();
        }
    }

    public static class DeviceCodeInfo {
        public final String url;
        public final String code;
        public final String deviceCode;
        public final int interval;

        public DeviceCodeInfo(String url, String code, String deviceCode, int interval) {
            this.url = url;
            this.code = code;
            this.deviceCode = deviceCode;
            this.interval = interval;
        }
    }

    public static class MinecraftSession {
        public final String username;
        public final String uuid;
        public final String accessToken;
        public final String refreshToken;
        public final long expiresAtEpochSec;

        public MinecraftSession(String username, String uuid, String accessToken) {
            this(username, uuid, accessToken, null, 0L);
        }

        public MinecraftSession(String username, String uuid, String accessToken, String refreshToken, long expiresAtEpochSec) {
            this.username = username;
            this.uuid = uuid;
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
            this.expiresAtEpochSec = expiresAtEpochSec;
        }

        public boolean isExpiredOrExpiringSoon() {
            if (expiresAtEpochSec <= 0) return false;
            return Instant.now().getEpochSecond() >= (expiresAtEpochSec - 300);
        }
    }

    private static class TokenPair {
        final String accessToken;
        final String refreshToken;

        TokenPair(String accessToken, String refreshToken) {
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
        }
    }

    private static class McAuthResult {
        final String accessToken;
        final long expiresAtEpochSec;

        McAuthResult(String accessToken, long expiresAtEpochSec) {
            this.accessToken = accessToken;
            this.expiresAtEpochSec = expiresAtEpochSec;
        }
    }

    private static File getSessionFile() {
        return new File(FileManager.getGameDirectory(), SESSION_FILE_NAME);
    }

    public static void saveSession(MinecraftSession session) {
        if (session == null) return;
        try {
            File sessionFile = getSessionFile();
            if (sessionFile.getParentFile() != null) {
                sessionFile.getParentFile().mkdirs();
            }
            Files.writeString(sessionFile.toPath(), GSON.toJson(session), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[MS Auth] No se pudo guardar la sesión: " + e.getMessage());
        }
    }

    public static MinecraftSession loadSavedSession() {
        File sessionFile = getSessionFile();
        if (!sessionFile.exists()) return null;
        try {
            String raw = Files.readString(sessionFile.toPath(), StandardCharsets.UTF_8);
            MinecraftSession session = GSON.fromJson(raw, MinecraftSession.class);
            if (session == null || session.username == null || session.uuid == null || session.accessToken == null) {
                return null;
            }
            return session;
        } catch (Exception e) {
            System.err.println("[MS Auth] No se pudo leer la sesión guardada: " + e.getMessage());
            return null;
        }
    }

    public static void clearSavedSession() {
        try {
            Files.deleteIfExists(getSessionFile().toPath());
        } catch (IOException e) {
            System.err.println("[MS Auth] No se pudo eliminar la sesión guardada: " + e.getMessage());
        }
    }

    /**
     * Intenta restaurar la sesión guardada o renovarla silenciosamente usando refresh_token.
     */
    public static void restoreOrRefreshSession(Consumer<MinecraftSession> onRestored, Runnable onNoSession) {
        CompletableFuture.runAsync(() -> {
            MinecraftSession saved = loadSavedSession();
            if (saved == null) {
                if (onNoSession != null) onNoSession.run();
                return;
            }

            if (!saved.isExpiredOrExpiringSoon()) {
                if (onRestored != null) onRestored.accept(saved);
                return;
            }

            if (saved.refreshToken == null || saved.refreshToken.isBlank()) {
                clearSavedSession();
                if (onNoSession != null) onNoSession.run();
                return;
            }

            try {
                HttpClient http = newHttpClient();
                TokenPair tokens = refreshMicrosoftToken(http, saved.refreshToken);
                MinecraftSession refreshed = completeXboxAndMinecraftFlow(http, tokens);
                saveSession(refreshed);
                if (onRestored != null) onRestored.accept(refreshed);
            } catch (IllegalStateException authRejected) {
                System.err.println("[MS Auth] Sesión expirada o revocada: " + authRejected.getMessage());
                clearSavedSession();
                if (onNoSession != null) onNoSession.run();
            } catch (Exception netErr) {
                System.err.println("[MS Auth] No se pudo renovar sesión (red): " + netErr.getMessage());
                if (onNoSession != null) onNoSession.run();
            }
        });
    }

    public static LoginHandle loginWithDeviceCode(
            Consumer<DeviceCodeInfo> onDeviceCode,
            Consumer<MinecraftSession> onLogin,
            Consumer<Exception> onError) {

        LoginHandle handle = new LoginHandle();

        CompletableFuture.runAsync(() -> {
            try {
                HttpClient http = newHttpClient();

                String deviceCodeBody = "client_id=" + CLIENT_ID +
                    "&scope=" + URLEncoder.encode(SCOPE, StandardCharsets.UTF_8) +
                    "&response_type=device_code";

                HttpRequest reqDeviceCode = HttpRequest.newBuilder()
                    .uri(URI.create("https://login.live.com/oauth20_connect.srf"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(deviceCodeBody))
                    .build();

                HttpResponse<String> respDC = http.send(reqDeviceCode, HttpResponse.BodyHandlers.ofString());
                if (respDC.statusCode() >= 400) {
                    throw new IOException("Microsoft respondió HTTP " + respDC.statusCode() + " al pedir Device Code.");
                }
                JsonObject dcJson = GSON.fromJson(respDC.body(), JsonObject.class);

                if (dcJson == null || !dcJson.has("device_code")) {
                    throw new Exception("Error al obtener Device Code: " + respDC.body());
                }

                if (handle.isCancelled()) return;

                String verificationUrl = dcJson.get("verification_uri").getAsString();
                String userCode = dcJson.get("user_code").getAsString();
                String deviceCode = dcJson.get("device_code").getAsString();
                int interval = dcJson.has("interval") ? dcJson.get("interval").getAsInt() : 5;

                DeviceCodeInfo info = new DeviceCodeInfo(verificationUrl, userCode, deviceCode, interval);
                onDeviceCode.accept(info);

                TokenPair msTokens = pollForToken(http, CLIENT_ID, deviceCode, interval, handle);
                if (handle.isCancelled()) return;

                MinecraftSession session = completeXboxAndMinecraftFlow(http, msTokens);
                if (handle.isCancelled()) return;

                saveSession(session);
                onLogin.accept(session);

            } catch (CancellationException ignored) {
                System.out.println("[MS Auth] Login cancelado por el usuario.");
            } catch (Exception e) {
                if (!handle.isCancelled()) {
                    onError.accept(e);
                }
            }
        });

        return handle;
    }

    private static HttpClient newHttpClient() {
        return HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    }

    private static MinecraftSession completeXboxAndMinecraftFlow(HttpClient http, TokenPair msTokens) throws Exception {
        String xblToken = authenticateXBL(http, msTokens.accessToken);
        String xstsToken = authenticateXSTS(http, xblToken);
        McAuthResult mcAuth = authenticateMinecraft(http, xstsToken);
        return getMinecraftProfile(http, mcAuth, msTokens.refreshToken);
    }

    private static TokenPair pollForToken(HttpClient http, String clientId, String deviceCode, int intervalSecs, LoginHandle handle) throws Exception {
        String pollBody = "client_id=" + clientId +
            "&grant_type=urn:ietf:params:oauth:grant-type:device_code" +
            "&device_code=" + deviceCode;

        for (int attempt = 0; attempt < 120; attempt++) {
            long waitMs = intervalSecs * 1000L;
            long slept = 0;
            while (slept < waitMs) {
                if (handle.isCancelled()) {
                    throw new CancellationException("Login cancelado");
                }
                long step = Math.min(250L, waitMs - slept);
                Thread.sleep(step);
                slept += step;
            }
            if (handle.isCancelled()) {
                throw new CancellationException("Login cancelado");
            }

            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://login.live.com/oauth20_token.srf"))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(pollBody))
                .build();

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            JsonObject json = GSON.fromJson(resp.body(), JsonObject.class);
            if (json == null) continue;

            if (json.has("access_token")) {
                String accessToken = json.get("access_token").getAsString();
                String refreshToken = json.has("refresh_token") && !json.get("refresh_token").isJsonNull()
                    ? json.get("refresh_token").getAsString()
                    : null;
                return new TokenPair(accessToken, refreshToken);
            }

            if (json.has("error")) {
                String error = json.get("error").getAsString();
                if (!error.equals("authorization_pending") && !error.equals("slow_down")) {
                    throw new Exception("Error Microsoft: " + error);
                }
                if (error.equals("slow_down")) {
                    intervalSecs++;
                }
            }
        }
        throw new Exception("Timeout: el login no fue completado en el tiempo límite.");
    }

    private static TokenPair refreshMicrosoftToken(HttpClient http, String refreshToken) throws Exception {
        String body = "client_id=" + CLIENT_ID +
            "&grant_type=refresh_token" +
            "&refresh_token=" + URLEncoder.encode(refreshToken, StandardCharsets.UTF_8) +
            "&scope=" + URLEncoder.encode(SCOPE, StandardCharsets.UTF_8);

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("https://login.live.com/oauth20_token.srf"))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        JsonObject json = GSON.fromJson(resp.body(), JsonObject.class);
        if (resp.statusCode() == 400 || resp.statusCode() == 401 || (json != null && json.has("error"))) {
            String err = json != null && json.has("error") ? json.get("error").getAsString() : ("HTTP " + resp.statusCode());
            throw new IllegalStateException("Refresh token rechazado: " + err);
        }
        if (resp.statusCode() >= 400 || json == null || !json.has("access_token")) {
            throw new IOException("Error renovando token Microsoft: HTTP " + resp.statusCode());
        }
        String newAccess = json.get("access_token").getAsString();
        String newRefresh = json.has("refresh_token") && !json.get("refresh_token").isJsonNull()
            ? json.get("refresh_token").getAsString()
            : refreshToken;
        return new TokenPair(newAccess, newRefresh);
    }

    private static String authenticateXBL(HttpClient http, String msAccessToken) throws Exception {
        JsonObject props = new JsonObject();
        props.addProperty("AuthMethod", "RPS");
        props.addProperty("SiteName", "user.auth.xboxlive.com");
        props.addProperty("RpsTicket", msAccessToken);

        JsonObject body = new JsonObject();
        body.add("Properties", props);
        body.addProperty("RelyingParty", "http://auth.xboxlive.com");
        body.addProperty("TokenType", "JWT");

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("https://user.auth.xboxlive.com/user/authenticate"))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() >= 400) {
            throw new Exception("Error autenticando en Xbox Live (HTTP " + resp.statusCode() + ").");
        }
        JsonObject json = GSON.fromJson(resp.body(), JsonObject.class);
        if (json == null || !json.has("Token")) {
            throw new Exception("Respuesta inesperada de Xbox Live.");
        }
        return json.get("Token").getAsString();
    }

    private static String authenticateXSTS(HttpClient http, String xblToken) throws Exception {
        JsonObject props = new JsonObject();
        props.addProperty("SandboxId", "RETAIL");
        com.google.gson.JsonArray tokens = new com.google.gson.JsonArray();
        tokens.add(xblToken);
        props.add("UserTokens", tokens);

        JsonObject body = new JsonObject();
        body.add("Properties", props);
        body.addProperty("RelyingParty", "rp://api.minecraftservices.com/");
        body.addProperty("TokenType", "JWT");

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("https://xsts.auth.xboxlive.com/xsts/authorize"))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        JsonObject json = GSON.fromJson(resp.body(), JsonObject.class);
        if (json == null) {
            throw new Exception("Respuesta vacía de XSTS (HTTP " + resp.statusCode() + ").");
        }

        if (json.has("XErr")) {
            long xErr = json.get("XErr").getAsLong();
            if (xErr == 2148916233L)
                throw new Exception("La cuenta Microsoft no tiene Xbox Live. Crea un perfil de Xbox en xbox.com/es-ES.");
            if (xErr == 2148916238L)
                throw new Exception("Esta cuenta es de menor de edad y necesita ser asociada a una cuenta familiar.");
            throw new Exception("Error XSTS: " + xErr);
        }

        if (resp.statusCode() >= 400 || !json.has("Token") || !json.has("DisplayClaims")) {
            throw new Exception("Error autorizando XSTS (HTTP " + resp.statusCode() + ").");
        }

        String uhs = json.get("DisplayClaims").getAsJsonObject()
            .get("xui").getAsJsonArray()
            .get(0).getAsJsonObject()
            .get("uhs").getAsString();

        return "XBL3.0 x=" + uhs + ";" + json.get("Token").getAsString();
    }

    private static McAuthResult authenticateMinecraft(HttpClient http, String xstsToken) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("identityToken", xstsToken);

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("https://api.minecraftservices.com/authentication/login_with_xbox"))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() >= 400) {
            throw new Exception("Error autenticando en Minecraft Services (HTTP " + resp.statusCode() + ").");
        }
        JsonObject json = GSON.fromJson(resp.body(), JsonObject.class);
        if (json == null || !json.has("access_token")) {
            throw new Exception("No se recibió access_token de Minecraft Services.");
        }
        long expiresIn = json.has("expires_in") ? json.get("expires_in").getAsLong() : 86400L;
        long expiresAt = Instant.now().getEpochSecond() + expiresIn;
        return new McAuthResult(json.get("access_token").getAsString(), expiresAt);
    }

    private static MinecraftSession getMinecraftProfile(HttpClient http, McAuthResult mcAuth, String refreshToken) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("https://api.minecraftservices.com/minecraft/profile"))
            .timeout(Duration.ofSeconds(15))
            .header("Authorization", "Bearer " + mcAuth.accessToken)
            .GET()
            .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        JsonObject json = GSON.fromJson(resp.body(), JsonObject.class);
        if (json == null) {
            throw new Exception("Respuesta vacía al obtener perfil de Minecraft (HTTP " + resp.statusCode() + ").");
        }

        if (json.has("error") || resp.statusCode() == 404) {
            throw new Exception("Esta cuenta no tiene Minecraft. Compra el juego en minecraft.net.");
        }
        if (resp.statusCode() >= 400 || !json.has("id") || !json.has("name")) {
            throw new Exception("Error obteniendo perfil de Minecraft (HTTP " + resp.statusCode() + ").");
        }

        String uuid = json.get("id").getAsString();
        String name = json.get("name").getAsString();
        return new MinecraftSession(name, uuid, mcAuth.accessToken, refreshToken, mcAuth.expiresAtEpochSec);
    }
}

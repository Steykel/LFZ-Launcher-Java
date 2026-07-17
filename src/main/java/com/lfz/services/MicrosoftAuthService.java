package com.lfz.services;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Implementación propia del flujo Microsoft Device Code para Minecraft.
 * No depende de librerías externas de terceros — usa java.net.http nativo de Java 11+.
 *
 * Flujo:
 * 1. Pedimos un Device Code a Microsoft con scope XboxLive.signin
 * 2. Mostramos URL+Código al usuario para que lo ingrese en su navegador
 * 3. Hacemos polling hasta que el usuario acepte
 * 4. Con el AccessToken Microsoft → autenticamos en Xbox Live (XBL)
 * 5. Con el token XBL → obtenemos token XSTS
 * 6. Con el token XSTS → obtenemos el AccessToken de Minecraft
 * 7. Con el AccessToken de Minecraft → obtenemos el perfil (UUID + Name)
 */
public class MicrosoftAuthService {

    // Client ID de la aplicación oficial de Minecraft Launcher (conocida públicamente)
    private static final String CLIENT_ID = "00000000402b5328";
    private static final Gson GSON = new Gson();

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

        public MinecraftSession(String username, String uuid, String accessToken) {
            this.username = username;
            this.uuid = uuid;
            this.accessToken = accessToken;
        }
    }

    public static void loginWithDeviceCode(
            Consumer<DeviceCodeInfo> onDeviceCode,
            Consumer<MinecraftSession> onLogin,
            Consumer<Exception> onError) {

        CompletableFuture.runAsync(() -> {
            try {
                HttpClient http = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

                // --- Paso 1: Solicitar Device Code ---
                // Usamos el endpoint moderno de Microsoft OAuth2
                String deviceCodeBody = "client_id=" + CLIENT_ID +
                    "&scope=XboxLive.signin%20offline_access";

                HttpRequest reqDeviceCode = HttpRequest.newBuilder()
                    .uri(URI.create("https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(deviceCodeBody))
                    .build();

                HttpResponse<String> respDC = http.send(reqDeviceCode, HttpResponse.BodyHandlers.ofString());
                System.out.println("[MS Auth] Device code response: " + respDC.body());
                JsonObject dcJson = GSON.fromJson(respDC.body(), JsonObject.class);

                if (!dcJson.has("device_code")) {
                    throw new Exception("Error al obtener Device Code: " + respDC.body());
                }

                String verificationUrl = dcJson.get("verification_uri").getAsString();
                String userCode = dcJson.get("user_code").getAsString();
                String deviceCode = dcJson.get("device_code").getAsString();
                int interval = dcJson.has("interval") ? dcJson.get("interval").getAsInt() : 5;

                DeviceCodeInfo info = new DeviceCodeInfo(verificationUrl, userCode, deviceCode, interval);
                onDeviceCode.accept(info);

                // --- Paso 2: Polling hasta que el usuario apruebe ---
                String msAccessToken = pollForToken(http, CLIENT_ID, deviceCode, interval);

                // --- Paso 3: Autenticar en Xbox Live (XBL) ---
                String xblToken = authenticateXBL(http, msAccessToken);

                // --- Paso 4: Obtener token XSTS ---
                String xstsToken = authenticateXSTS(http, xblToken);

                // --- Paso 5: Obtener AccessToken de Minecraft ---
                String mcAccessToken = authenticateMinecraft(http, xstsToken);

                // --- Paso 6: Obtener el perfil de Minecraft ---
                MinecraftSession session = getMinecraftProfile(http, mcAccessToken);

                onLogin.accept(session);

            } catch (Exception e) {
                onError.accept(e);
            }
        });
    }

    private static String pollForToken(HttpClient http, String clientId, String deviceCode, int intervalSecs) throws Exception {
        String pollBody = "client_id=" + clientId +
            "&grant_type=urn:ietf:params:oauth:grant-type:device_code" +
            "&device_code=" + deviceCode;

        for (int attempt = 0; attempt < 120; attempt++) { // máximo ~10 minutos
            Thread.sleep(intervalSecs * 1000L);

            HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://login.microsoftonline.com/consumers/oauth2/v2.0/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(pollBody))
                .build();

            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            JsonObject json = GSON.fromJson(resp.body(), JsonObject.class);

            if (json.has("access_token")) {
                return json.get("access_token").getAsString();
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

    private static String authenticateXBL(HttpClient http, String msAccessToken) throws Exception {
        JsonObject props = new JsonObject();
        props.addProperty("AuthMethod", "RPS");
        props.addProperty("SiteName", "user.auth.xboxlive.com");
        // El prefijo 'd=' es requerido para tokens OAuth2 del endpoint moderno
        props.addProperty("RpsTicket", "d=" + msAccessToken);

        JsonObject body = new JsonObject();
        body.add("Properties", props);
        body.addProperty("RelyingParty", "http://auth.xboxlive.com");
        body.addProperty("TokenType", "JWT");

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("https://user.auth.xboxlive.com/user/authenticate"))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        JsonObject json = GSON.fromJson(resp.body(), JsonObject.class);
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
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        JsonObject json = GSON.fromJson(resp.body(), JsonObject.class);

        if (json.has("XErr")) {
            long xErr = json.get("XErr").getAsLong();
            if (xErr == 2148916233L)
                throw new Exception("La cuenta Microsoft no tiene Xbox Live. Crea un perfil de Xbox en xbox.com/es-ES.");
            if (xErr == 2148916238L)
                throw new Exception("Esta cuenta es de menor de edad y necesita ser asociada a una cuenta familiar.");
            throw new Exception("Error XSTS: " + xErr);
        }

        String uhs = json.get("DisplayClaims").getAsJsonObject()
            .get("xui").getAsJsonArray()
            .get(0).getAsJsonObject()
            .get("uhs").getAsString();

        return "XBL3.0 x=" + uhs + ";" + json.get("Token").getAsString();
    }

    private static String authenticateMinecraft(HttpClient http, String xstsToken) throws Exception {
        JsonObject body = new JsonObject();
        body.addProperty("identityToken", xstsToken);

        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("https://api.minecraftservices.com/authentication/login_with_xbox"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        JsonObject json = GSON.fromJson(resp.body(), JsonObject.class);
        return json.get("access_token").getAsString();
    }

    private static MinecraftSession getMinecraftProfile(HttpClient http, String mcAccessToken) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
            .uri(URI.create("https://api.minecraftservices.com/minecraft/profile"))
            .header("Authorization", "Bearer " + mcAccessToken)
            .GET()
            .build();

        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        JsonObject json = GSON.fromJson(resp.body(), JsonObject.class);

        if (json.has("error")) {
            throw new Exception("Esta cuenta no tiene Minecraft. Compra el juego en minecraft.net.");
        }

        String uuid = json.get("id").getAsString();
        String name = json.get("name").getAsString();
        return new MinecraftSession(name, uuid, mcAccessToken);
    }
}

package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.Executors;

/**
 * Mini servidor Yggdrasil en 127.0.0.1 para servir texturas de skin locales firmadas con RSA
 * junto a authlib-injector en modo Offline / No-Premium.
 */
public class LocalSkinServer {

    private static volatile LocalSkinServer instance;

    private static class ActiveProfile {
        final String username;
        final String dashedUuid;
        final String undashedUuid;
        final byte[] skinBytes;
        final String skinHash;
        final boolean slim;

        ActiveProfile(String username, UUID uuid, byte[] skinBytes, String skinHash, boolean slim) {
            this.username = username;
            this.dashedUuid = uuid.toString();
            this.undashedUuid = uuid.toString().replace("-", "");
            this.skinBytes = skinBytes;
            this.skinHash = skinHash;
            this.slim = slim;
        }
    }

    private final HttpServer server;
    private final int port;
    private final KeyPair rsaKeys;
    private final String publicKeyPem;
    private volatile ActiveProfile activeProfile;

    private LocalSkinServer() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        this.rsaKeys = kpg.generateKeyPair();

        String b64Pub = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(rsaKeys.getPublic().getEncoded());
        this.publicKeyPem = "-----BEGIN PUBLIC KEY-----\n" + b64Pub + "\n-----END PUBLIC KEY-----\n";

        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        this.port = server.getAddress().getPort();
        this.server.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "lfz-local-skin-http");
            t.setDaemon(true);
            return t;
        }));
        registerContexts();
        this.server.start();
    }

    public static synchronized String ensureStarted(String username, File skinFile, boolean slim) throws Exception {
        if (instance == null) {
            instance = new LocalSkinServer();
        }
        instance.updateProfile(username, skinFile, slim);
        return instance.getRootUrl();
    }

    public static void stopIfRunning() {
        LocalSkinServer srv = instance;
        if (srv != null) {
            srv.server.stop(0);
            instance = null;
        }
    }

    public String getRootUrl() {
        return "http://127.0.0.1:" + port;
    }

    private void updateProfile(String username, File skinFile, boolean slim) throws Exception {
        String safeName = (username == null || username.isBlank()) ? "PlayerLFZ" : username.trim();
        UUID uuid = AuthlibInjectorService.computeOfflineUuid(safeName);
        byte[] bytes = Files.readAllBytes(skinFile.toPath());
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        String hash = HexFormat.of().formatHex(md.digest(bytes));
        this.activeProfile = new ActiveProfile(safeName, uuid, bytes, hash, slim);
    }

    private void registerContexts() {
        server.createContext("/", ex -> {
            String path = ex.getRequestURI().getPath();
            if ("/".equals(path) || path.isEmpty()) {
                handleApiRoot(ex);
            } else if ("/status".equals(path)) {
                sendJson(ex, 200, "{\"Status\":\"OK\"}");
            } else if (path.startsWith("/textures/")) {
                handleTexture(ex);
            } else if (path.startsWith("/sessionserver/session/minecraft/profile/")) {
                handleSessionProfile(ex, path);
            } else if ("/sessionserver/session/minecraft/join".equals(path)) {
                sendEmpty(ex, 204);
            } else if ("/sessionserver/session/minecraft/hasJoined".equals(path)) {
                sendEmpty(ex, 204);
            } else if ("/api/profiles/minecraft".equals(path)
                    || "/minecraftservices/minecraft/profile/lookup/bulk/byname".equals(path)) {
                handleBulkLookup(ex);
            } else if ("/minecraftservices/profile".equals(path)
                    || "/minecraftservices/minecraft/profile".equals(path)) {
                handleModernProfile(ex);
            } else if ("/minecraftservices/player/attributes".equals(path)) {
                handleAttributes(ex);
            } else if ("/minecraftservices/privileges".equals(path)) {
                handlePrivileges(ex);
            } else if (path.contains("certificates")) {
                sendEmpty(ex, 204);
            } else {
                sendEmpty(ex, 404);
            }
        });
    }

    private void handleApiRoot(HttpExchange ex) throws IOException {
        JsonObject meta = new JsonObject();
        meta.addProperty("serverName", "LFZ Local Skins");
        meta.addProperty("implementationName", "LFZ-Yggdrasil");
        meta.addProperty("implementationVersion", "1.3.24");
        meta.addProperty("feature.non_email_login", true);

        JsonArray domains = new JsonArray();
        domains.add("127.0.0.1");
        domains.add("localhost");

        JsonObject root = new JsonObject();
        root.add("meta", meta);
        root.add("skinDomains", domains);
        root.addProperty("signaturePublickey", publicKeyPem);

        sendJson(ex, 200, root.toString());
    }

    private void handleTexture(HttpExchange ex) throws IOException {
        ActiveProfile p = activeProfile;
        if (p == null || p.skinBytes == null) {
            sendEmpty(ex, 404);
            return;
        }
        ex.getResponseHeaders().set("Content-Type", "image/png");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(200, p.skinBytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(p.skinBytes);
        }
    }

    private void handleSessionProfile(HttpExchange ex, String path) throws IOException {
        ActiveProfile p = activeProfile;
        if (p == null) {
            sendEmpty(ex, 204);
            return;
        }
        String reqId = path.substring("/sessionserver/session/minecraft/profile/".length()).replace("-", "").trim();
        if (!reqId.equalsIgnoreCase(p.undashedUuid)) {
            sendEmpty(ex, 204);
            return;
        }

        try {
            JsonObject skinObj = new JsonObject();
            skinObj.addProperty("url", getRootUrl() + "/textures/" + p.skinHash);
            if (p.slim) {
                JsonObject meta = new JsonObject();
                meta.addProperty("model", "slim");
                skinObj.add("metadata", meta);
            }

            JsonObject textures = new JsonObject();
            textures.add("SKIN", skinObj);

            JsonObject payload = new JsonObject();
            payload.addProperty("timestamp", System.currentTimeMillis());
            payload.addProperty("profileId", p.undashedUuid);
            payload.addProperty("profileName", p.username);
            payload.addProperty("signatureRequired", true);
            payload.add("textures", textures);

            String encodedValue = Base64.getEncoder().encodeToString(payload.toString().getBytes(StandardCharsets.UTF_8));
            String sig = signBase64(encodedValue);

            JsonObject prop = new JsonObject();
            prop.addProperty("name", "textures");
            prop.addProperty("value", encodedValue);
            prop.addProperty("signature", sig);

            JsonArray props = new JsonArray();
            props.add(prop);

            JsonObject resp = new JsonObject();
            resp.addProperty("id", p.undashedUuid);
            resp.addProperty("name", p.username);
            resp.add("properties", props);

            sendJson(ex, 200, resp.toString());
        } catch (Exception e) {
            sendEmpty(ex, 500);
        }
    }

    private void handleBulkLookup(HttpExchange ex) throws IOException {
        ActiveProfile p = activeProfile;
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        JsonArray out = new JsonArray();
        if (p != null && !body.isBlank()) {
            try {
                JsonArray names = JsonParser.parseString(body).getAsJsonArray();
                for (JsonElement el : names) {
                    if (el.isJsonPrimitive() && el.getAsString().equalsIgnoreCase(p.username)) {
                        JsonObject o = new JsonObject();
                        o.addProperty("id", p.undashedUuid);
                        o.addProperty("name", p.username);
                        out.add(o);
                    }
                }
            } catch (Exception ignored) {}
        }
        sendJson(ex, 200, out.toString());
    }

    private void handleModernProfile(HttpExchange ex) throws IOException {
        ActiveProfile p = activeProfile;
        if (p == null) {
            sendEmpty(ex, 404);
            return;
        }
        JsonObject skin = new JsonObject();
        skin.addProperty("id", UUID.nameUUIDFromBytes(p.skinHash.getBytes(StandardCharsets.UTF_8)).toString());
        skin.addProperty("state", "ACTIVE");
        skin.addProperty("url", getRootUrl() + "/textures/" + p.skinHash);
        skin.addProperty("variant", p.slim ? "SLIM" : "CLASSIC");

        JsonArray skins = new JsonArray();
        skins.add(skin);

        JsonObject resp = new JsonObject();
        resp.addProperty("id", p.undashedUuid);
        resp.addProperty("name", p.username);
        resp.add("skins", skins);
        resp.add("capes", new JsonArray());

        sendJson(ex, 200, resp.toString());
    }

    private void handleAttributes(HttpExchange ex) throws IOException {
        String json = "{\"privileges\":{\"onlineChat\":{\"enabled\":true},\"multiplayerServer\":{\"enabled\":true},"
            + "\"multiplayerRealms\":{\"enabled\":false},\"telemetry\":{\"enabled\":false}},"
            + "\"profanityFilterPreferences\":{\"profanityFilterOn\":false},\"banStatus\":{\"bannedScopes\":{}}}";
        sendJson(ex, 200, json);
    }

    private void handlePrivileges(HttpExchange ex) throws IOException {
        String json = "{\"privileges\":{\"onlineChat\":{\"enabled\":true},\"multiplayerServer\":{\"enabled\":true},"
            + "\"multiplayerRealms\":{\"enabled\":false},\"telemetry\":{\"enabled\":false}}}";
        sendJson(ex, 200, json);
    }

    private String signBase64(String content) throws Exception {
        Signature signature = Signature.getInstance("SHA1withRSA");
        signature.initSign(rsaKeys.getPrivate());
        signature.update(content.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(signature.sign());
    }

    private static void sendJson(HttpExchange ex, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendEmpty(HttpExchange ex, int status) throws IOException {
        ex.sendResponseHeaders(status, -1);
        ex.close();
    }
}

package com.lfz.services;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.lfz.utils.VersionParser;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class MojangDownloader {

    private static final String MANIFEST_URL = "https://launchermeta.mojang.com/mc/game/version_manifest.json";
    private static final String USER_AGENT = "LFZ-Launcher/1.3";

    private static HttpURLConnection openGet(String urlStr) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) URI.create(urlStr).toURL().openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", USER_AGENT);
        return conn;
    }

    /**
     * Descarga un archivo de forma atómica (.part -> destino) verificando SHA-1 si está disponible.
     */
    public static void downloadFileVerified(String urlStr, File targetFile, String expectedSha1) throws IOException {
        if (targetFile.exists()) {
            if (expectedSha1 == null || expectedSha1.isEmpty() || verifySha1(targetFile, expectedSha1)) {
                return;
            }
            System.out.println("  -> Hash SHA-1 inválido, redescargando: " + targetFile.getName());
        }

        if (targetFile.getParentFile() != null) {
            targetFile.getParentFile().mkdirs();
        }
        File tempFile = new File(targetFile.getParentFile(), targetFile.getName() + ".part");
        HttpURLConnection conn = openGet(urlStr);
        try {
            int code = conn.getResponseCode();
            if (code >= 400) {
                throw new IOException("HTTP " + code + " al descargar " + urlStr);
            }
            try (InputStream in = conn.getInputStream()) {
                Files.copy(in, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            if (expectedSha1 != null && !expectedSha1.isEmpty() && !verifySha1(tempFile, expectedSha1)) {
                throw new IOException("SHA-1 no coincide tras descargar " + targetFile.getName());
            }
            Files.move(tempFile.toPath(), targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            conn.disconnect();
            if (tempFile.exists()) {
                tempFile.delete();
            }
        }
    }

    public static boolean verifySha1(File file, String expectedSha1) {
        if (file == null || !file.exists() || expectedSha1 == null || expectedSha1.isEmpty()) {
            return false;
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] buffer = new byte[8192];
            try (InputStream in = Files.newInputStream(file.toPath())) {
                int read;
                while ((read = in.read(buffer)) != -1) {
                    md.update(buffer, 0, read);
                }
            }
            byte[] digest = md.digest();
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString().equalsIgnoreCase(expectedSha1.trim());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Obtiene la lista de TODAS las versiones "release" (oficiales) disponibles en Mojang.
     */
    public static List<String> getAvailableVersions() throws Exception {
        List<String> releaseVersions = new ArrayList<>();
        HttpURLConnection connection = openGet(MANIFEST_URL);
        try {
            if (connection.getResponseCode() != 200) {
                throw new IOException("Error al obtener manifiesto Mojang: HTTP " + connection.getResponseCode());
            }
            try (InputStreamReader reader = new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
                JsonObject manifest = JsonParser.parseReader(reader).getAsJsonObject();
                JsonArray versions = manifest.getAsJsonArray("versions");

                for (JsonElement vElement : versions) {
                    JsonObject vObj = vElement.getAsJsonObject();
                    if ("release".equals(vObj.get("type").getAsString())) {
                        releaseVersions.add(vObj.get("id").getAsString());
                    }
                }
            }
        } finally {
            connection.disconnect();
        }
        return releaseVersions;
    }

    /**
     * Se conecta a Mojang/Prism Meta y descarga el JSON y el .jar de la versión solicitada.
     */
    public static void downloadGame(File gameDir, String version) throws Exception {
        File versionDir = new File(gameDir, "versions/" + version);
        if (!versionDir.exists()) versionDir.mkdirs();

        File jsonFile = new File(versionDir, version + ".json");
        File jarFile = new File(versionDir, version + ".jar");
        JsonObject versionData = null;

        if (!jarFile.exists() || !jsonFile.exists()) {
            System.out.println("Construyendo instancia " + version + " usando Meta API (PrismLauncher)...");

            String metaUrl = "https://meta.prismlauncher.org/v1/net.minecraft/" + version + ".json";
            HttpURLConnection conn = openGet(metaUrl);
            try {
                if (conn.getResponseCode() != 200) {
                    throw new Exception("¡La version solicitada no existe en el Meta Servidor!");
                }
                try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                    versionData = JsonParser.parseReader(reader).getAsJsonObject();
                }
            } finally {
                conn.disconnect();
            }

            if (versionData.has("requires")) {
                JsonArray requires = versionData.getAsJsonArray("requires");
                JsonArray mergedLibraries = versionData.getAsJsonArray("libraries");
                if (mergedLibraries == null) {
                    mergedLibraries = new JsonArray();
                    versionData.add("libraries", mergedLibraries);
                }

                for (JsonElement reqElem : requires) {
                    JsonObject req = reqElem.getAsJsonObject();
                    if (req.has("uid") && req.has("suggests")) {
                        String uid = req.get("uid").getAsString();
                        String suggests = req.get("suggests").getAsString();
                        
                        String reqUrl = "https://meta.prismlauncher.org/v1/" + uid + "/" + suggests + ".json";
                        HttpURLConnection reqConn = null;
                        try {
                            reqConn = openGet(reqUrl);
                            if (reqConn.getResponseCode() == 200) {
                                try (InputStreamReader reqReader = new InputStreamReader(reqConn.getInputStream(), StandardCharsets.UTF_8)) {
                                    JsonObject reqData = JsonParser.parseReader(reqReader).getAsJsonObject();
                                    if (reqData.has("libraries")) {
                                        for (JsonElement lib : reqData.getAsJsonArray("libraries")) {
                                            mergedLibraries.add(lib);
                                        }
                                    }
                                }
                            }
                        } catch (Exception e) {
                            System.err.println("Advertencia: No se pudo cargar la dependencia " + uid + " version " + suggests);
                        } finally {
                            if (reqConn != null) reqConn.disconnect();
                        }
                    }
                }
            }

            if (versionData.has("mainJar")) {
                JsonObject mainJar = versionData.getAsJsonObject("mainJar");
                if (mainJar.has("downloads") && mainJar.getAsJsonObject("downloads").has("artifact")) {
                    JsonObject artifact = mainJar.getAsJsonObject("downloads").getAsJsonObject("artifact");
                    String clientJarUrl = artifact.get("url").getAsString();
                    String clientSha1 = artifact.has("sha1") ? artifact.get("sha1").getAsString() : null;
                    
                    JsonObject downloadsObj = new JsonObject();
                    JsonObject clientObj = new JsonObject();
                    clientObj.addProperty("url", clientJarUrl);
                    if (clientSha1 != null) clientObj.addProperty("sha1", clientSha1);
                    downloadsObj.add("client", clientObj);
                    versionData.add("downloads", downloadsObj);

                    System.out.println("Descargando el juego (" + version + ".jar)... ¡Paciencia!");
                    downloadFileVerified(clientJarUrl, jarFile, clientSha1);
                }
            } else {
                throw new Exception("No se encontro mainJar en el JSON del Meta API");
            }

            Files.writeString(jsonFile.toPath(), new GsonBuilder().setPrettyPrinting().create().toJson(versionData), StandardCharsets.UTF_8);
            System.out.println("¡Juego principal descargado!");
        } else {
            System.out.println("Archivos base de " + version + " estan listos. Verificando librerias...");
            try (Reader jsonReader = Files.newBufferedReader(jsonFile.toPath(), StandardCharsets.UTF_8)) {
                versionData = JsonParser.parseReader(jsonReader).getAsJsonObject();
            }
            if (versionData.has("downloads") && versionData.getAsJsonObject("downloads").has("client")) {
                JsonObject clientObj = versionData.getAsJsonObject("downloads").getAsJsonObject("client");
                if (clientObj.has("url") && clientObj.has("sha1")) {
                    downloadFileVerified(clientObj.get("url").getAsString(), jarFile, clientObj.get("sha1").getAsString());
                }
            }
        }

        System.out.println("Verificando librerias secundarias...");
        if (versionData.has("libraries")) {
            JsonArray libraries = versionData.getAsJsonArray("libraries");
            for (JsonElement libElement : libraries) {
                JsonObject lib = libElement.getAsJsonObject();
                if (!VersionParser.isLibraryAllowed(lib)) {
                    continue;
                }
                if (lib.has("downloads")) {
                    JsonObject downloads = lib.getAsJsonObject("downloads");
                    if (downloads.has("artifact")) {
                        downloadLibEntry(gameDir, downloads.getAsJsonObject("artifact"), lib, null);
                    }
                    if (downloads.has("classifiers")) {
                        JsonObject classifiers = downloads.getAsJsonObject("classifiers");
                        String nativeKey = VersionParser.getCurrentNativeKey(classifiers);
                        if (classifiers.has(nativeKey)) {
                            downloadLibEntry(gameDir, classifiers.getAsJsonObject(nativeKey), lib, nativeKey);
                        }
                    }
                }
            }
        }

        System.out.println("Verificando assets (idiomas, sonidos, texturas)...");
        downloadAssets(gameDir, versionData);

        System.out.println("¡Todo el ecosistema base descargado con exito usando Meta API!");
    }

    public static void downloadLibEntry(File gameDir, JsonObject entry, JsonObject libMetadata, String classifierKey) throws IOException {
        if (entry == null || !entry.has("url")) return;
        String libUrl = entry.get("url").getAsString();
        String expectedSha1 = entry.has("sha1") ? entry.get("sha1").getAsString() : null;
        String relativePath = null;
        
        if (entry.has("path")) {
            relativePath = entry.get("path").getAsString();
        } else if (libMetadata != null && libMetadata.has("name")) {
            String[] parts = libMetadata.get("name").getAsString().split(":");
            if (parts.length >= 3) {
                String pkg = parts[0].replace('.', '/');
                String name = parts[1];
                String ver = parts[2];
                if (classifierKey != null && !classifierKey.isEmpty()) {
                    relativePath = pkg + "/" + name + "/" + ver + "/" + name + "-" + ver + "-" + classifierKey + ".jar";
                } else if (parts.length >= 4) {
                    relativePath = pkg + "/" + name + "/" + ver + "/" + name + "-" + ver + "-" + parts[3] + ".jar";
                } else {
                    relativePath = pkg + "/" + name + "/" + ver + "/" + name + "-" + ver + ".jar";
                }
            }
        }
        
        if (relativePath == null) return;

        File targetFile = new File(gameDir, "libraries/" + relativePath);
        if (!targetFile.exists() || (expectedSha1 != null && !expectedSha1.isEmpty() && !verifySha1(targetFile, expectedSha1))) {
            System.out.println("  -> Bajando libreria: " + targetFile.getName());
            downloadFileVerified(libUrl, targetFile, expectedSha1);
        }
    }

    private static void downloadAssets(File gameDir, JsonObject versionData) throws IOException {
        if (!versionData.has("assetIndex")) return;
        
        JsonObject assetIndexNode = versionData.getAsJsonObject("assetIndex");
        String id = assetIndexNode.get("id").getAsString();
        if (!assetIndexNode.has("url")) return;
        String url = assetIndexNode.get("url").getAsString();
        String indexSha1 = assetIndexNode.has("sha1") ? assetIndexNode.get("sha1").getAsString() : null;

        File indexesDir = new File(gameDir, "assets/indexes");
        if (!indexesDir.exists()) indexesDir.mkdirs();
        
        File indexFile = new File(indexesDir, id + ".json");
        downloadFileVerified(url, indexFile, indexSha1);

        JsonObject indexData;
        try (Reader reader = Files.newBufferedReader(indexFile.toPath(), StandardCharsets.UTF_8)) {
            indexData = JsonParser.parseReader(reader).getAsJsonObject();
        }

        if (!indexData.has("objects")) return;
        JsonObject objects = indexData.getAsJsonObject("objects");
        
        File objectsDir = new File(gameDir, "assets/objects");
        if (!objectsDir.exists()) objectsDir.mkdirs();

        System.out.println("Analizando " + objects.size() + " archivos de assets...");
        ExecutorService executor = Executors.newFixedThreadPool(16);
        AtomicInteger failedAssets = new AtomicInteger(0);
        Set<String> queuedHashes = new HashSet<>();

        try {
            for (Map.Entry<String, JsonElement> entry : objects.entrySet()) {
                JsonObject obj = entry.getValue().getAsJsonObject();
                String hash = obj.get("hash").getAsString();
                if (!queuedHashes.add(hash)) {
                    continue;
                }
                long expectedSize = obj.has("size") ? obj.get("size").getAsLong() : -1L;
                String prefix = hash.substring(0, 2);
                
                File prefixDir = new File(objectsDir, prefix);
                if (!prefixDir.exists()) prefixDir.mkdirs();
                
                File assetFile = new File(prefixDir, hash);
                boolean needsDownload = !assetFile.exists() || (expectedSize >= 0 && assetFile.length() != expectedSize);
                
                if (needsDownload) {
                    executor.submit(() -> {
                        try {
                            String downloadUrl = "https://resources.download.minecraft.net/" + prefix + "/" + hash;
                            downloadFileVerified(downloadUrl, assetFile, hash);
                        } catch (Exception e) {
                            failedAssets.incrementAndGet();
                            System.err.println("Error al descargar asset " + hash + ": " + e.getMessage());
                        }
                    });
                }
            }

            executor.shutdown();
            if (!executor.awaitTermination(10, TimeUnit.MINUTES)) {
                executor.shutdownNow();
                throw new IOException("Timeout esperando la descarga de assets de Minecraft.");
            }
            if (failedAssets.get() > 0) {
                System.err.println("Advertencia: " + failedAssets.get() + " assets fallaron al descargar.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
            throw new IOException("Descarga de assets interrumpida.", e);
        }
    }
}
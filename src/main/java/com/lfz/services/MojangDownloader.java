package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class MojangDownloader {

    private static final String MANIFEST_URL = "https://launchermeta.mojang.com/mc/game/version_manifest.json";

    /**
     * Obtiene la lista de TODAS las versiones "release" (oficiales) disponibles en Mojang.
     */
    public static List<String> getAvailableVersions() throws Exception {
        List<String> releaseVersions = new ArrayList<>();
        HttpURLConnection connection = (HttpURLConnection) new URL(MANIFEST_URL).openConnection();
        InputStreamReader reader = new InputStreamReader(connection.getInputStream());
        JsonObject manifest = JsonParser.parseReader(reader).getAsJsonObject();
        JsonArray versions = manifest.getAsJsonArray("versions");

        for (JsonElement vElement : versions) {
            JsonObject vObj = vElement.getAsJsonObject();
            // Solo traemos versiones finales, omitimos snapshots y betas
            if (vObj.get("type").getAsString().equals("release")) {
                releaseVersions.add(vObj.get("id").getAsString());
            }
        }
        return releaseVersions;
    }

    /**
     * Se conecta a Mojang y descarga el JSON y el .jar de la versión solicitada.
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
            HttpURLConnection conn = (HttpURLConnection) new URL(metaUrl).openConnection();
            if (conn.getResponseCode() != 200) {
                throw new Exception("¡La version solicitada no existe en el Meta Servidor!");
            }
            InputStreamReader reader = new InputStreamReader(conn.getInputStream());
            versionData = JsonParser.parseReader(reader).getAsJsonObject();
            reader.close();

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
                        try {
                            HttpURLConnection reqConn = (HttpURLConnection) new URL(reqUrl).openConnection();
                            if (reqConn.getResponseCode() == 200) {
                                InputStreamReader reqReader = new InputStreamReader(reqConn.getInputStream());
                                JsonObject reqData = JsonParser.parseReader(reqReader).getAsJsonObject();
                                reqReader.close();

                                if (reqData.has("libraries")) {
                                    JsonArray reqLibs = reqData.getAsJsonArray("libraries");
                                    for (JsonElement lib : reqLibs) {
                                        mergedLibraries.add(lib);
                                    }
                                }
                            }
                        } catch (Exception e) {
                            System.err.println("Advertencia: No se pudo cargar la dependencia " + uid + " version " + suggests);
                        }
                    }
                }
            }

            if (versionData.has("mainJar")) {
                JsonObject mainJar = versionData.getAsJsonObject("mainJar");
                if (mainJar.has("downloads") && mainJar.getAsJsonObject("downloads").has("artifact")) {
                    JsonObject artifact = mainJar.getAsJsonObject("downloads").getAsJsonObject("artifact");
                    String clientJarUrl = artifact.get("url").getAsString();
                    
                    JsonObject downloadsObj = new JsonObject();
                    JsonObject clientObj = new JsonObject();
                    clientObj.addProperty("url", clientJarUrl);
                    downloadsObj.add("client", clientObj);
                    versionData.add("downloads", downloadsObj);

                    System.out.println("Descargando el juego pesa unos 25MB (" + version + ".jar)... ¡Paciencia!");
                    try (InputStream in = new URL(clientJarUrl).openStream()) {
                        Files.copy(in, jarFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            } else {
                throw new Exception("No se encontro mainJar en el JSON del Meta API");
            }

            Files.write(jsonFile.toPath(), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(versionData).getBytes());
            System.out.println("¡Juego principal descargado!");
        } else {
            System.out.println("Archivos base de " + version + " estan listos. Verificando librerias...");
            FileReader jsonReader = new FileReader(jsonFile);
            versionData = JsonParser.parseReader(jsonReader).getAsJsonObject();
            jsonReader.close();
        }

        System.out.println("Verificando librerias secundarias...");
        if (versionData.has("libraries")) {
            JsonArray libraries = versionData.getAsJsonArray("libraries");
            for (JsonElement libElement : libraries) {
                JsonObject lib = libElement.getAsJsonObject();
                if (lib.has("downloads")) {
                    JsonObject downloads = lib.getAsJsonObject("downloads");
                    if (downloads.has("artifact")) {
                        downloadLibEntry(gameDir, downloads.getAsJsonObject("artifact"), lib, null);
                    }
                    if (downloads.has("classifiers")) {
                        JsonObject classifiers = downloads.getAsJsonObject("classifiers");
                        for (Map.Entry<String, JsonElement> entry : classifiers.entrySet()) {
                            downloadLibEntry(gameDir, entry.getValue().getAsJsonObject(), lib, entry.getKey());
                        }
                    }
                }
            }
        }

        System.out.println("Verificando assets (idiomas, sonidos, texturas)...");
        downloadAssets(gameDir, versionData);

        System.out.println("¡Todo el ecosistema base descargado con exito usando Meta API!");
    }

    public static void downloadLibEntry(File gameDir, JsonObject entry, JsonObject libMetadata, String classifierKey) {
        if (entry == null || !entry.has("url")) return;
        String libUrl = entry.get("url").getAsString();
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
        if (!targetFile.exists()) {
            targetFile.getParentFile().mkdirs();
            System.out.println("  -> Bajando libreria: " + targetFile.getName());
            try (java.io.InputStream in = new java.net.URL(libUrl).openStream()) {
                java.nio.file.Files.copy(in, targetFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) {
                System.err.println("  -> Error menor bajando: " + targetFile.getName());
            }
        }
    }

    private static void downloadAssets(File gameDir, JsonObject versionData) {
        if (!versionData.has("assetIndex")) return;
        
        try {
            JsonObject assetIndexNode = versionData.getAsJsonObject("assetIndex");
            String id = assetIndexNode.get("id").getAsString();
            if (!assetIndexNode.has("url")) return;
            String url = assetIndexNode.get("url").getAsString();

            File indexesDir = new File(gameDir, "assets/indexes");
            if (!indexesDir.exists()) indexesDir.mkdirs();
            
            File indexFile = new File(indexesDir, id + ".json");
            
            if (!indexFile.exists()) {
                System.out.println("Descargando indice de assets: " + id + ".json");
                try (InputStream in = new URL(url).openStream()) {
                    Files.copy(in, indexFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            }

            FileReader reader = new FileReader(indexFile);
            JsonObject indexData = JsonParser.parseReader(reader).getAsJsonObject();
            reader.close();

            if (!indexData.has("objects")) return;
            JsonObject objects = indexData.getAsJsonObject("objects");
            
            File objectsDir = new File(gameDir, "assets/objects");
            if (!objectsDir.exists()) objectsDir.mkdirs();

            System.out.println("Analizando " + objects.size() + " archivos de assets...");
            ExecutorService executor = Executors.newFixedThreadPool(16);

            for (Map.Entry<String, JsonElement> entry : objects.entrySet()) {
                JsonObject obj = entry.getValue().getAsJsonObject();
                String hash = obj.get("hash").getAsString();
                String prefix = hash.substring(0, 2);
                
                File prefixDir = new File(objectsDir, prefix);
                if (!prefixDir.exists()) prefixDir.mkdirs();
                
                File assetFile = new File(prefixDir, hash);
                
                if (!assetFile.exists()) {
                    executor.submit(() -> {
                        try {
                            String downloadUrl = "https://resources.download.minecraft.net/" + prefix + "/" + hash;
                            try (InputStream in = new URL(downloadUrl).openStream()) {
                                Files.copy(in, assetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                            }
                        } catch (Exception e) {
                            System.err.println("Error al descargar asset " + hash + ": " + e.getMessage());
                        }
                    });
                }
            }

            executor.shutdown();
            executor.awaitTermination(10, TimeUnit.MINUTES);

        } catch (Exception e) {
            System.err.println("Error descargando assets: " + e.getMessage());
        }
    }
}
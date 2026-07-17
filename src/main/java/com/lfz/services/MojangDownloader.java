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
            System.out.println("Buscando la versión " + version + " en los servidores oficiales de Mojang...");
            
            // 1. Obtener la lista maestra de todas las versiones de Minecraft
            HttpURLConnection connection = (HttpURLConnection) new URL(MANIFEST_URL).openConnection();
            InputStreamReader reader = new InputStreamReader(connection.getInputStream());
            JsonObject manifest = JsonParser.parseReader(reader).getAsJsonObject();
            JsonArray versions = manifest.getAsJsonArray("versions");

            String versionJsonUrl = null;
            for (JsonElement vElement : versions) {
                JsonObject vObj = vElement.getAsJsonObject();
                if (vObj.get("id").getAsString().equals(version)) {
                    versionJsonUrl = vObj.get("url").getAsString();
                    break;
                }
            }

            if (versionJsonUrl == null) {
                throw new Exception("¡La versión solicitada no existe en los servidores de Mojang!");
            }

            // 2. Descargar el archivo .json estructural de la versión
            System.out.println("Descargando datos estructurales (" + version + ".json)...");
            try (InputStream in = new URL(versionJsonUrl).openStream()) {
                Files.copy(in, jsonFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }

            // 3. Leer el .json recién bajado para encontrar el link del .jar oficial
            FileReader jsonReader = new FileReader(jsonFile);
            versionData = JsonParser.parseReader(jsonReader).getAsJsonObject();
            jsonReader.close();

            String clientJarUrl = versionData.getAsJsonObject("downloads")
                    .getAsJsonObject("client")
                    .get("url").getAsString();

            // 4. Descargar el archivo .jar de Minecraft
            System.out.println("Descargando el juego pesa unos 25MB (" + version + ".jar)... ¡Paciencia!");
            try (InputStream in = new URL(clientJarUrl).openStream()) {
                Files.copy(in, jarFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            
            System.out.println("¡Juego principal descargado!");
        } else {
            System.out.println("Archivos base de " + version + " están listos. Verificando librerías...");
            FileReader jsonReader = new FileReader(jsonFile);
            versionData = JsonParser.parseReader(jsonReader).getAsJsonObject();
            jsonReader.close();
        }

        // 5. ¡NUEVO!: Descargar librerías faltantes requeridas para que no de error
        System.out.println("Verificando librerías secundarias (joptsimple, lwjgl, etc)...");
        if (versionData.has("libraries")) {
            JsonArray libraries = versionData.getAsJsonArray("libraries");
            for (JsonElement libElement : libraries) {
                JsonObject lib = libElement.getAsJsonObject();
                if (lib.has("downloads")) {
                    JsonObject downloads = lib.getAsJsonObject("downloads");

                    // --- Artifact principal ---
                    if (downloads.has("artifact")) {
                        JsonObject artifact = downloads.getAsJsonObject("artifact");
                        downloadLibEntry(gameDir, artifact);
                    }

                    // --- Nativos de LWJGL 3 (classifiers) ---
                    // Minecraft 1.19+ los necesita en el classpath para cargar .dll/.so
                    if (downloads.has("classifiers")) {
                        JsonObject classifiers = downloads.getAsJsonObject("classifiers");
                        String osName = System.getProperty("os.name", "").toLowerCase();
                        String nativeKey;
                        if (osName.contains("win"))       nativeKey = "natives-windows";
                        else if (osName.contains("mac"))  nativeKey = "natives-osx";
                        else                              nativeKey = "natives-linux";

                        if (classifiers.has(nativeKey)) {
                            downloadLibEntry(gameDir, classifiers.getAsJsonObject(nativeKey));
                        }
                    }
                }
            }
        }

        // 6. ¡NUEVO!: Descargar los assets (idiomas, sonidos, texturas)
        System.out.println("Verificando assets (idiomas, sonidos, texturas)...");
        downloadAssets(gameDir, versionData);

        System.out.println("¡Todo el ecosistema base descargado con éxito desde Mojang!");
    }

    /**
     * Descarga una entrada de librería (artifact o classifier) si aún no existe en disco.
     */
    private static void downloadLibEntry(File gameDir, JsonObject entry) {
        if (entry == null || !entry.has("url")) return;
        String libUrl = entry.get("url").getAsString();
        String relativePath = entry.has("path") ? entry.get("path").getAsString() : null;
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

    /**
     * Descarga los miles de archivos pequeños (assets) requeridos para traducciones, sonidos y menús.
     */
    private static void downloadAssets(File gameDir, JsonObject versionData) {
        if (!versionData.has("assetIndex")) return;
        
        try {
            JsonObject assetIndexNode = versionData.getAsJsonObject("assetIndex");
            String id = assetIndexNode.get("id").getAsString();
            String url = assetIndexNode.get("url").getAsString();

            File indexesDir = new File(gameDir, "assets/indexes");
            if (!indexesDir.exists()) indexesDir.mkdirs();
            
            File indexFile = new File(indexesDir, id + ".json");
            
            // Descargar el indice de assets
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

            System.out.println("Analizando " + objects.size() + " archivos de assets. Esto descargará rápido en múltiples hilos...");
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
            // Esperar un máximo de 10 minutos para que descarguen todos los assets
            executor.awaitTermination(10, TimeUnit.MINUTES);
            System.out.println("¡Assets descargados exitosamente!");

        } catch (Exception e) {
            System.err.println("Error descargando assets: " + e.getMessage());
        }
    }
}
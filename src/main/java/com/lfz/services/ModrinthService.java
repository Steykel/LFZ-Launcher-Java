package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class ModrinthService {

    private static final String BASE_URL = "https://api.modrinth.com/v2";

    public static class ModResult {
        public String id; // Modrinth uses String hashes for IDs
        public String name;
        public String downloadUrl;
        public String iconUrl;

        @Override
        public String toString() {
            return name;
        }
    }

    public static List<ModResult> searchMods(String query, String version, String loader) throws Exception {
        String safeLoader = loader.toLowerCase();
        if (safeLoader.equals("vanilla") || safeLoader.equals("optifine")) {
            safeLoader = "forge"; // Default to forge if vanilla or optifine is selected and they search mods
        }

        // Modrinth Facets format: [["versions:1.20.1"],["categories:fabric"]]
        String facets = "[[\"versions:" + version + "\"],[\"categories:" + safeLoader + "\"]]";
        String encodedFacets = URLEncoder.encode(facets, "UTF-8");
        String encodedQuery = URLEncoder.encode(query, "UTF-8");

        String urlString = BASE_URL + "/search?query=" + encodedQuery + "&facets=" + encodedFacets + "&limit=15";

        HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
        conn.setRequestProperty("Accept", "application/json");

        if (conn.getResponseCode() != 200) {
            throw new RuntimeException("Error en Modrinth API: " + conn.getResponseCode());
        }

        JsonObject response = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonObject();
        JsonArray hits = response.getAsJsonArray("hits");

        List<ModResult> results = new ArrayList<>();
        for (JsonElement el : hits) {
            JsonObject mod = el.getAsJsonObject();
            ModResult r = new ModResult();
            r.id = mod.get("project_id").getAsString();
            r.name = mod.get("title").getAsString();
            if (mod.has("icon_url") && !mod.get("icon_url").isJsonNull()) {
                r.iconUrl = mod.get("icon_url").getAsString();
            }
            results.add(r);
        }
        return results;
    }

    public static void installModAndDependencies(String modId, String version, String loader, Path modsDir,
            Consumer<String> onProgress, java.util.function.BiConsumer<String, String> onInstalled) throws Exception {
        
        onProgress.accept("Obteniendo info del mod " + modId);

        String safeLoader = loader.toLowerCase();
        if (safeLoader.equals("vanilla") || safeLoader.equals("optifine")) {
            safeLoader = "forge";
        }

        String loadersArray = "[\"" + safeLoader + "\"]";
        String gameVersionsArray = "[\"" + version + "\"]";
        
        String urlString = BASE_URL + "/project/" + modId + "/version" +
                "?loaders=" + URLEncoder.encode(loadersArray, "UTF-8") +
                "&game_versions=" + URLEncoder.encode(gameVersionsArray, "UTF-8");

        HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
        conn.setRequestProperty("Accept", "application/json");

        if (conn.getResponseCode() != 200) {
            onProgress.accept("No se encontro versiones para: " + modId);
            return;
        }

        JsonArray versions = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonArray();
        
        if (versions.size() == 0) {
            onProgress.accept("No compatible: " + modId);
            return;
        }

        // Buscar la mejor version (priorizar 'release' > 'beta' > 'alpha')
        JsonObject targetVersion = null;
        int bestTypeWeight = 3; // 0=release, 1=beta, 2=alpha

        for (JsonElement el : versions) {
            JsonObject v = el.getAsJsonObject();
            String type = v.get("version_type").getAsString();
            
            int weight = 2; // alpha
            if (type.equals("release")) weight = 0;
            else if (type.equals("beta")) weight = 1;

            if (targetVersion == null || weight < bestTypeWeight) {
                targetVersion = v;
                bestTypeWeight = weight;
            }

            if (bestTypeWeight == 0) break; // Encontramos un release, no buscamos más
        }

        if (targetVersion == null) return;

        // Extraer archivo principal
        JsonArray files = targetVersion.getAsJsonArray("files");
        JsonObject targetFile = files.get(0).getAsJsonObject();
        for (JsonElement el : files) {
            JsonObject f = el.getAsJsonObject();
            if (f.has("primary") && f.get("primary").getAsBoolean()) {
                targetFile = f;
                break;
            }
        }

        String downloadUrl = targetFile.get("url").getAsString();
        String fileName = targetFile.get("filename").getAsString();

        onProgress.accept("Descargando " + fileName);
        Path targetPath = modsDir.resolve(fileName);
        if (!Files.exists(targetPath)) {
            downloadFile(downloadUrl, targetPath);
        }
        
        if (onInstalled != null) {
            onInstalled.accept(modId, fileName);
        }

        // Dependencias
        JsonArray dependencies = targetVersion.getAsJsonArray("dependencies");
        for (JsonElement el : dependencies) {
            JsonObject dep = el.getAsJsonObject();
            if (dep.has("dependency_type") && dep.get("dependency_type").getAsString().equals("required")) {
                if (dep.has("project_id") && !dep.get("project_id").isJsonNull()) {
                    String depProjectId = dep.get("project_id").getAsString();
                    onProgress.accept("Resolviendo dependencia " + depProjectId);
                    installModAndDependencies(depProjectId, version, loader, modsDir, onProgress, onInstalled);
                }
            }
        }
    }

    private static void downloadFile(String urlStr, Path target) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestProperty("User-Agent", "LFZ-Launcher/1.0"); // Modrinth requests User-Agent
        try (InputStream in = conn.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}

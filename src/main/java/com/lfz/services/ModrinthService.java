package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

public class ModrinthService {

    private static final String BASE_URL = "https://api.modrinth.com/v2";
    private static final String USER_AGENT = "LFZ-Launcher/1.3";

    public static class ModResult {
        public String id; // Modrinth uses String hashes for IDs
        public String name;
        public String description;
        public String author;
        public int downloads;
        public String downloadUrl;
        public String iconUrl;

        @Override
        public String toString() {
            return name;
        }
    }

    private static String normalizeLoaderForMods(String loader) {
        if (loader == null) {
            throw new IllegalArgumentException("Cargador de instancia no especificado.");
        }
        String safeLoader = loader.toLowerCase();
        if (safeLoader.equals("vanilla") || safeLoader.equals("optifine")) {
            throw new IllegalArgumentException("Esta instancia es " + loader + ". Usa Fabric, Forge o NeoForge para instalar mods.");
        }
        return safeLoader;
    }

    private static HttpURLConnection openGet(String urlString) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) URI.create(urlString).toURL().openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", USER_AGENT);
        conn.setRequestProperty("Accept", "application/json");
        return conn;
    }

    public static List<ModResult> searchMods(String query, String version, String loader) throws Exception {
        String safeLoader = normalizeLoaderForMods(loader);

        // Modrinth Facets format: [["versions:1.20.1"],["categories:fabric"]]
        String facets = "[[\"versions:" + version + "\"],[\"categories:" + safeLoader + "\"]]";
        String encodedFacets = URLEncoder.encode(facets, StandardCharsets.UTF_8);
        String cleanQuery = query != null ? query.trim() : "";
        String encodedQuery = URLEncoder.encode(cleanQuery, StandardCharsets.UTF_8);

        String urlString = BASE_URL + "/search?query=" + encodedQuery
                + "&facets=" + encodedFacets
                + (cleanQuery.isEmpty() ? "&index=downloads" : "")
                + "&limit=15";

        HttpURLConnection conn = openGet(urlString);
        try {
            if (conn.getResponseCode() != 200) {
                throw new RuntimeException("Error en Modrinth API: " + conn.getResponseCode());
            }

            try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                JsonObject response = JsonParser.parseReader(reader).getAsJsonObject();
                JsonArray hits = response.getAsJsonArray("hits");

                List<ModResult> results = new ArrayList<>();
                for (JsonElement el : hits) {
                    JsonObject mod = el.getAsJsonObject();
                    ModResult r = new ModResult();
                    r.id = mod.get("project_id").getAsString();
                    r.name = mod.get("title").getAsString();
                    if (mod.has("description") && !mod.get("description").isJsonNull()) {
                        r.description = mod.get("description").getAsString();
                    }
                    if (mod.has("author") && !mod.get("author").isJsonNull()) {
                        r.author = mod.get("author").getAsString();
                    }
                    if (mod.has("downloads") && !mod.get("downloads").isJsonNull()) {
                        r.downloads = mod.get("downloads").getAsInt();
                    }
                    if (mod.has("icon_url") && !mod.get("icon_url").isJsonNull()) {
                        r.iconUrl = mod.get("icon_url").getAsString();
                    }
                    results.add(r);
                }
                return results;
            }
        } finally {
            conn.disconnect();
        }
    }

    public static void installModAndDependencies(String modId, String version, String loader, Path modsDir,
            Consumer<String> onProgress, java.util.function.BiConsumer<String, String> onInstalled) throws Exception {
        installModAndDependenciesRecursive(modId, version, loader, modsDir, onProgress, onInstalled, new HashSet<>());
    }

    private static void installModAndDependenciesRecursive(String modId, String version, String loader, Path modsDir,
            Consumer<String> onProgress, java.util.function.BiConsumer<String, String> onInstalled,
            Set<String> visitedModIds) throws Exception {
        if (!visitedModIds.add(modId)) {
            return;
        }

        String safeLoader = normalizeLoaderForMods(loader);
        onProgress.accept("Obteniendo info del mod " + modId);

        String loadersArray = "[\"" + safeLoader + "\"]";
        String gameVersionsArray = "[\"" + version + "\"]";
        
        String urlString = BASE_URL + "/project/" + modId + "/version" +
                "?loaders=" + URLEncoder.encode(loadersArray, StandardCharsets.UTF_8) +
                "&game_versions=" + URLEncoder.encode(gameVersionsArray, StandardCharsets.UTF_8);

        JsonArray versions;
        HttpURLConnection conn = openGet(urlString);
        try {
            if (conn.getResponseCode() != 200) {
                onProgress.accept("No se encontro versiones para: " + modId);
                return;
            }
            try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                versions = JsonParser.parseReader(reader).getAsJsonArray();
            }
        } finally {
            conn.disconnect();
        }
        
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
        if (files == null || files.size() == 0) return;

        JsonObject targetFile = files.get(0).getAsJsonObject();
        for (JsonElement el : files) {
            JsonObject f = el.getAsJsonObject();
            if (f.has("primary") && f.get("primary").getAsBoolean()) {
                targetFile = f;
                break;
            }
        }

        String downloadUrl = targetFile.get("url").getAsString();
        String rawFileName = targetFile.get("filename").getAsString();
        String safeFileName = Path.of(rawFileName).getFileName().toString();

        onProgress.accept("Descargando " + safeFileName);
        Path targetPath = modsDir.resolve(safeFileName);
        if (!Files.exists(targetPath)) {
            downloadFile(downloadUrl, targetPath);
        }
        
        if (onInstalled != null) {
            onInstalled.accept(modId, safeFileName);
        }

        // Dependencias
        if (targetVersion.has("dependencies") && targetVersion.get("dependencies").isJsonArray()) {
            JsonArray dependencies = targetVersion.getAsJsonArray("dependencies");
            for (JsonElement el : dependencies) {
                JsonObject dep = el.getAsJsonObject();
                if (dep.has("dependency_type") && dep.get("dependency_type").getAsString().equals("required")) {
                    if (dep.has("project_id") && !dep.get("project_id").isJsonNull()) {
                        String depProjectId = dep.get("project_id").getAsString();
                        onProgress.accept("Resolviendo dependencia " + depProjectId);
                        installModAndDependenciesRecursive(depProjectId, version, loader, modsDir, onProgress, onInstalled, visitedModIds);
                    }
                }
            }
        }
    }

    private static void downloadFile(String urlStr, Path target) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) URI.create(urlStr).toURL().openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", USER_AGENT);
        Path tempPath = target.resolveSibling(target.getFileName().toString() + ".part");
        try {
            if (conn.getResponseCode() >= 400) {
                throw new IOException("HTTP " + conn.getResponseCode() + " al descargar " + urlStr);
            }
            try (InputStream in = conn.getInputStream()) {
                Files.copy(in, tempPath, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(tempPath, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            conn.disconnect();
            Files.deleteIfExists(tempPath);
        }
    }
}

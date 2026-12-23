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

public class CurseForgeService {
    private static final String BASE_URL = "https://api.curseforge.com/v1";
    private static final int MINECRAFT_GAME_ID = 432;
    private static final int MODS_CLASS_ID = 6;

    public static class ModResult {
        public int id;
        public String name;
        public String downloadUrl;

        @Override
        public String toString() {
            return name;
        }
    }

    public static boolean hasApiKey() {
        String key = System.getProperty("lfz.curseforge.apiKey");
        if (key == null || key.isBlank()) {
            key = System.getenv("CURSEFORGE_API_KEY");
        }
        return key != null && !key.isBlank();
    }

    public static String getFileDownloadUrl(int modId, int fileId) throws Exception {
        String urlString = BASE_URL + "/mods/" + modId + "/files/" + fileId + "/download-url";
        HttpURLConnection conn = openGet(urlString);
        try {
            if (conn.getResponseCode() != 200) {
                throw new RuntimeException("Error en CF API (" + conn.getResponseCode() + ") para archivo " + fileId);
            }
            try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                JsonObject response = JsonParser.parseReader(reader).getAsJsonObject();
                return response.has("data") && !response.get("data").isJsonNull()
                    ? response.get("data").getAsString()
                    : null;
            }
        } finally {
            conn.disconnect();
        }
    }

    private static String getApiKey() {
        String key = System.getProperty("lfz.curseforge.apiKey");
        if (key == null || key.isBlank()) {
            key = System.getenv("CURSEFORGE_API_KEY");
        }
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("CurseForge API key no configurada (define CURSEFORGE_API_KEY o -Dlfz.curseforge.apiKey).");
        }
        return key.trim();
    }

    private static HttpURLConnection openGet(String urlString) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) URI.create(urlString).toURL().openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("x-api-key", getApiKey());
        conn.setRequestProperty("Accept", "application/json");
        return conn;
    }

    public static List<ModResult> searchMods(String query, String version, String loader) throws Exception {
        int loaderType = loader.equalsIgnoreCase("FABRIC") ? 4 : 1;
        String urlString = BASE_URL + "/mods/search?gameId=" + MINECRAFT_GAME_ID
                + "&classId=" + MODS_CLASS_ID
                + "&searchFilter=" + URLEncoder.encode(query, StandardCharsets.UTF_8)
                + "&gameVersion=" + URLEncoder.encode(version, StandardCharsets.UTF_8)
                + "&modLoaderType=" + loaderType
                + "&pageSize=15";

        HttpURLConnection conn = openGet(urlString);
        try {
            if (conn.getResponseCode() != 200) {
                throw new RuntimeException("Error en CF API: " + conn.getResponseCode());
            }

            try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                JsonObject response = JsonParser.parseReader(reader).getAsJsonObject();
                JsonArray data = response.getAsJsonArray("data");

                List<ModResult> results = new ArrayList<>();
                for (JsonElement el : data) {
                    JsonObject mod = el.getAsJsonObject();
                    ModResult r = new ModResult();
                    r.id = mod.get("id").getAsInt();
                    r.name = mod.get("name").getAsString();
                    results.add(r);
                }
                return results;
            }
        } finally {
            conn.disconnect();
        }
    }

    public static void installModAndDependencies(int modId, String version, String loader, Path modsDir,
            Consumer<String> onProgress) throws Exception {
        installModAndDependenciesRecursive(modId, version, loader, modsDir, onProgress, new HashSet<>());
    }

    private static void installModAndDependenciesRecursive(int modId, String version, String loader, Path modsDir,
            Consumer<String> onProgress, Set<Integer> visitedModIds) throws Exception {
        if (!visitedModIds.add(modId)) {
            return;
        }
        onProgress.accept("Obteniendo info del mod " + modId);

        String filesUrl = BASE_URL + "/mods/" + modId + "/files";
        JsonArray files;
        HttpURLConnection conn = openGet(filesUrl);
        try {
            if (conn.getResponseCode() != 200) {
                throw new RuntimeException("Error en CF API: " + conn.getResponseCode());
            }
            try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                JsonObject response = JsonParser.parseReader(reader).getAsJsonObject();
                files = response.getAsJsonArray("data");
            }
        } finally {
            conn.disconnect();
        }

        JsonObject targetFile = null;
        int bestReleaseType = Integer.MAX_VALUE;

        for (JsonElement el : files) {
            JsonObject file = el.getAsJsonObject();

            // Omitir si el archivo ha sido deshabilitado por el autor
            if (file.has("isAvailable") && !file.get("isAvailable").getAsBoolean()) {
                continue;
            }

            JsonArray gameVersions = file.getAsJsonArray("gameVersions");
            boolean matchVersion = false;
            boolean matchLoader = false;

            for (JsonElement v : gameVersions) {
                String vStr = v.getAsString();
                if (vStr.equals(version))
                    matchVersion = true;
                if (vStr.equalsIgnoreCase(loader) ||
                        (loader.equalsIgnoreCase("FABRIC") && vStr.equalsIgnoreCase("Fabric")) ||
                        (loader.equalsIgnoreCase("VANILLA") && vStr.equalsIgnoreCase("Forge"))) {
                    matchLoader = true;
                }
            }

            if (matchVersion && matchLoader) {
                int releaseType = file.has("releaseType") && !file.get("releaseType").isJsonNull()
                        ? file.get("releaseType").getAsInt()
                        : 1; // Por defecto asumimos Release (1)

                if (targetFile == null || releaseType < bestReleaseType) {
                    targetFile = file;
                    bestReleaseType = releaseType;
                }

                if (bestReleaseType == 1) {
                    break;
                }
            }
        }

        if (targetFile == null && files.size() > 0) {
            targetFile = files.get(0).getAsJsonObject();
        }

        if (targetFile != null) {
            String downloadUrl = targetFile.has("downloadUrl") && !targetFile.get("downloadUrl").isJsonNull()
                    ? targetFile.get("downloadUrl").getAsString()
                    : null;
            String fileName = Path.of(targetFile.get("fileName").getAsString()).getFileName().toString();

            if (downloadUrl != null) {
                onProgress.accept("Descargando " + fileName);
                Path targetPath = modsDir.resolve(fileName);
                if (!Files.exists(targetPath)) {
                    downloadFile(downloadUrl, targetPath);
                }

                if (targetFile.has("dependencies") && targetFile.get("dependencies").isJsonArray()) {
                    JsonArray dependencies = targetFile.getAsJsonArray("dependencies");
                    for (JsonElement dep : dependencies) {
                        JsonObject d = dep.getAsJsonObject();
                        if (d.get("relationType").getAsInt() == 3) {
                            int depModId = d.get("modId").getAsInt();
                            onProgress.accept("Resolviendo dependencia " + depModId);
                            installModAndDependenciesRecursive(depModId, version, loader, modsDir, onProgress, visitedModIds);
                        }
                    }
                }
            } else {
                onProgress.accept("Saltado: " + fileName + " (El autor deshabilito descargas externas)");
            }
        } else {
            onProgress.accept("No compatible: " + modId);
        }
    }

    private static void downloadFile(String urlStr, Path target) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) URI.create(urlStr).toURL().openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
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

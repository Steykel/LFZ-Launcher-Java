package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class CurseForgeService {
    // CLAVE DE EJEMPLO DE LA API (Si esta falla debes conseguir la tuya en la web
    // de CurseForge)
    // Se incluye en el header x-api-key en vez del antiguo metodo
    private static final String API_KEY = "$2a$10$ZMgxHMaoXSwAFeH4DP7w/eXT6MrtgcSLeXe8aOtTqisRF8pJ10wda";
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

    public static List<ModResult> searchMods(String query, String version, String loader) throws Exception {
        int loaderType = loader.equalsIgnoreCase("FABRIC") ? 4 : 1;
        String urlString = BASE_URL + "/mods/search?gameId=" + MINECRAFT_GAME_ID
                + "&classId=" + MODS_CLASS_ID
                + "&searchFilter=" + query.replace(" ", "%20")
                + "&gameVersion=" + version
                + "&modLoaderType=" + loaderType
                + "&pageSize=15";

        HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
        conn.setRequestProperty("x-api-key", API_KEY);
        conn.setRequestProperty("Accept", "application/json");

        if (conn.getResponseCode() != 200) {
            throw new RuntimeException("Error en CF API: " + conn.getResponseCode());
        }

        JsonObject response = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonObject();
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

    public static void installModAndDependencies(int modId, String version, String loader, Path modsDir,
            Consumer<String> onProgress) throws Exception {
        onProgress.accept("Obteniendo info del mod " + modId);

        String filesUrl = BASE_URL + "/mods/" + modId + "/files";
        HttpURLConnection conn = (HttpURLConnection) new URL(filesUrl).openConnection();
        conn.setRequestProperty("x-api-key", API_KEY);
        conn.setRequestProperty("Accept", "application/json");

        JsonObject response = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonObject();
        JsonArray files = response.getAsJsonArray("data");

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

                // 1 = Release, 2 = Beta, 3 = Alpha. Buscamos el valor más bajo.
                if (targetFile == null || releaseType < bestReleaseType) {
                    targetFile = file;
                    bestReleaseType = releaseType;
                }

                // Si encontramos un Release, y asumiendo que el array de CurseForge viene
                // ordenado
                // del más nuevo al más viejo, hemos encontrado el Release más nuevo.
                if (bestReleaseType == 1) {
                    break;
                }
            }
        }

        // Fallback original por si no hay coincidencias perfectas
        if (targetFile == null && files.size() > 0) {
            targetFile = files.get(0).getAsJsonObject();
        }

        if (targetFile != null) {
            String downloadUrl = targetFile.has("downloadUrl") && !targetFile.get("downloadUrl").isJsonNull()
                    ? targetFile.get("downloadUrl").getAsString()
                    : null;
            String fileName = targetFile.get("fileName").getAsString();

            if (downloadUrl != null) {
                onProgress.accept("Descargando " + fileName);
                Path targetPath = modsDir.resolve(fileName);
                if (!Files.exists(targetPath)) {
                    downloadFile(downloadUrl, targetPath);
                }

                // Resolver dependencias de forma recursiva
                JsonArray dependencies = targetFile.getAsJsonArray("dependencies");
                for (JsonElement dep : dependencies) {
                    JsonObject d = dep.getAsJsonObject();
                    if (d.get("relationType").getAsInt() == 3) {
                        int depModId = d.get("modId").getAsInt();
                        onProgress.accept("Resolviendo dependencia " + depModId);
                        installModAndDependencies(depModId, version, loader, modsDir, onProgress);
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
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        try (InputStream in = conn.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}

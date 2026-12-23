package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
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
import java.util.List;
import java.util.function.Consumer;
import com.lfz.utils.FileManager;

/**
 * Gestiona los shaderpacks locales de cada instancia y permite buscar
 * e instalar shaders desde la API de Modrinth.
 *
 * Los shaders se guardan en:
 *   instances/<nombre_instancia>/shaderpacks/
 *
 * Para usarlos el jugador debe tener Iris Shaders (o OptiFine) instalado.
 */
public class ShaderManagerService {

    private static final String MODRINTH_BASE = "https://api.modrinth.com/v2";

    // ─── Modelo local ─────────────────────────────────────────────────────────

    public static class LocalShader {
        public File file;
        public String name;
        public boolean enabled;

        public LocalShader(File file) {
            this.file = file;
            this.name = file.getName();
            this.enabled = !name.endsWith(".disabled");
        }

        @Override
        public String toString() {
            return name;
        }
    }

    // ─── Resultado de búsqueda Modrinth ────────────────────────────────────────

    public static class ShaderResult {
        public String id;
        public String name;
        public String iconUrl;
        public String description;
        public String author;
        public int downloads;

        @Override
        public String toString() {
            return name;
        }
    }

    // ─── Carpeta shaderpacks ───────────────────────────────────────────────────

    public static File getShadersDirectory(String instanceName) {
        File d = new File(FileManager.getInstanceDirectory(instanceName), "shaderpacks");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    // ─── Listar shaders locales ───────────────────────────────────────────────

    public static List<LocalShader> getInstalledShaders(String instanceName) {
        List<LocalShader> list = new ArrayList<>();
        File dir = getShadersDirectory(instanceName);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                String n = f.getName().toLowerCase();
                if (n.endsWith(".zip") || n.endsWith(".zip.disabled")) {
                    list.add(new LocalShader(f));
                }
            }
        }
        return list;
    }

    /** Activa o desactiva un shader añadiendo/quitando el sufijo .disabled */
    public static void toggleShader(LocalShader shader) {
        String newName = shader.enabled
                ? shader.file.getName() + ".disabled"
                : shader.file.getName().replace(".disabled", "");
        File newFile = new File(shader.file.getParentFile(), newName);
        if (shader.file.renameTo(newFile)) {
            shader.file = newFile;
            shader.name = newName;
            shader.enabled = !shader.enabled;
        }
    }

    /** Elimina físicamente un shader del disco */
    public static boolean deleteShader(LocalShader shader) {
        return shader.file.delete();
    }

    // ─── Búsqueda en Modrinth ─────────────────────────────────────────────────

    /**
     * Busca shaderpacks en Modrinth.
     * No filtramos por versión/loader porque los shaders suelen ser universales.
     */
    public static List<ShaderResult> searchShaders(String query) throws Exception {
        String cleanQuery = query != null ? query.trim() : "";
        String encodedQuery = URLEncoder.encode(cleanQuery, StandardCharsets.UTF_8);
        // project_type:shader es la categoría correcta en Modrinth
        String facets = URLEncoder.encode("[[\"project_type:shader\"]]", StandardCharsets.UTF_8);
        String urlStr = MODRINTH_BASE + "/search?query=" + encodedQuery
                + "&facets=" + facets
                + (cleanQuery.isEmpty() ? "&index=downloads" : "")
                + "&limit=20";

        HttpURLConnection conn = (HttpURLConnection) URI.create(urlStr).toURL().openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "LFZ-Launcher/1.3");
        conn.setRequestProperty("Accept", "application/json");

        try {
            if (conn.getResponseCode() != 200) {
                throw new RuntimeException("Error Modrinth: " + conn.getResponseCode());
            }

            try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                JsonObject response = JsonParser.parseReader(reader).getAsJsonObject();
                JsonArray hits = response.getAsJsonArray("hits");

                List<ShaderResult> results = new ArrayList<>();
                for (JsonElement el : hits) {
                    JsonObject obj = el.getAsJsonObject();
                    ShaderResult r = new ShaderResult();
                    r.id = obj.get("project_id").getAsString();
                    r.name = obj.get("title").getAsString();
                    if (obj.has("description") && !obj.get("description").isJsonNull()) {
                        r.description = obj.get("description").getAsString();
                    }
                    if (obj.has("author") && !obj.get("author").isJsonNull()) {
                        r.author = obj.get("author").getAsString();
                    }
                    if (obj.has("downloads") && !obj.get("downloads").isJsonNull()) {
                        r.downloads = obj.get("downloads").getAsInt();
                    }
                    if (obj.has("icon_url") && !obj.get("icon_url").isJsonNull()) {
                        r.iconUrl = obj.get("icon_url").getAsString();
                    }
                    results.add(r);
                }
                return results;
            }
        } finally {
            conn.disconnect();
        }
    }

    // ─── Instalación desde Modrinth ───────────────────────────────────────────

    /**
     * Descarga el archivo .zip del shaderpack en la carpeta shaderpacks.
     * Los shaders no tienen dependencias ni loader específico, así que la
     * lógica es más sencilla que la de los mods.
     */
    public static void installShader(String shaderId, String instanceName,
            Consumer<String> onProgress) throws Exception {

        onProgress.accept("Buscando versiones del shader...");

        // Los shaders no requieren loader, obtenemos la última versión disponible
        String urlStr = MODRINTH_BASE + "/project/" + shaderId + "/version";
        JsonArray versions;
        HttpURLConnection conn = (HttpURLConnection) URI.create(urlStr).toURL().openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "LFZ-Launcher/1.3");
        conn.setRequestProperty("Accept", "application/json");

        try {
            if (conn.getResponseCode() != 200) {
                throw new RuntimeException("No se encontraron versiones para el shader: " + shaderId);
            }
            try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                versions = JsonParser.parseReader(reader).getAsJsonArray();
            }
        } finally {
            conn.disconnect();
        }

        if (versions.size() == 0) {
            throw new RuntimeException("Sin versiones disponibles para: " + shaderId);
        }

        // Tomar la primera versión disponible (la más reciente)
        JsonObject targetVersion = versions.get(0).getAsJsonObject();

        JsonArray files = targetVersion.getAsJsonArray("files");
        if (files.size() == 0) {
            throw new RuntimeException("Sin archivos en esta versión.");
        }

        // Buscar el archivo primario o tomar el primero
        JsonObject targetFile = files.get(0).getAsJsonObject();
        for (JsonElement el : files) {
            JsonObject f = el.getAsJsonObject();
            if (f.has("primary") && f.get("primary").getAsBoolean()) {
                targetFile = f;
                break;
            }
        }

        String downloadUrl = targetFile.get("url").getAsString();
        String fileName = Path.of(targetFile.get("filename").getAsString()).getFileName().toString();

        onProgress.accept("Descargando " + fileName + "...");

        Path targetPath = getShadersDirectory(instanceName).toPath().resolve(fileName);
        if (!Files.exists(targetPath)) {
            HttpURLConnection dlConn = (HttpURLConnection) URI.create(downloadUrl).toURL().openConnection();
            dlConn.setConnectTimeout(15000);
            dlConn.setReadTimeout(30000);
            dlConn.setRequestProperty("User-Agent", "LFZ-Launcher/1.3");
            Path tempPath = targetPath.resolveSibling(fileName + ".part");
            try {
                try (InputStream in = dlConn.getInputStream()) {
                    Files.copy(in, tempPath, StandardCopyOption.REPLACE_EXISTING);
                }
                Files.move(tempPath, targetPath, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                dlConn.disconnect();
                Files.deleteIfExists(tempPath);
            }
        }

        onProgress.accept("✔ " + fileName + " instalado");
    }

    /**
     * Verifica si Iris Shaders está instalado en la instancia.
     * Iris es necesario para que los shaders funcionen con Fabric.
     */
    public static boolean isIrisInstalled(String instanceName) {
        File modsDir = ModManagerService.getModsDirectory(instanceName);
        File[] mods = modsDir.listFiles();
        if (mods == null) return false;
        for (File f : mods) {
            String name = f.getName().toLowerCase();
            if (name.contains("iris") || name.contains("oculus")) {
                return true;
            }
        }
        return false;
    }
}

package com.lfz.services;

import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public class ForgeManagerService {

    public static void downloadForge(File gameDir, String mcVersion, boolean isNeoForge) throws Exception {
        String uid = isNeoForge ? "net.neoforged" : "net.minecraftforge";
        String finalVersionId = (isNeoForge ? "neoforge-" : "forge-") + mcVersion;
        
        File reqDir = new File(gameDir, "versions/" + finalVersionId);
        reqDir.mkdirs();
        File fjson = new File(reqDir, finalVersionId + ".json");
        
        if (!fjson.exists()) {
            System.out.println("Buscando metadatos de " + (isNeoForge ? "NeoForge" : "Forge") + " para " + mcVersion + "...");
            
            String indexUrl = "https://meta.prismlauncher.org/v1/" + uid + "/index.json";
            JsonObject indexData;
            HttpURLConnection conn = (HttpURLConnection) URI.create(indexUrl).toURL().openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "LFZ-Launcher/1.3");
            try {
                if (conn.getResponseCode() != 200) {
                    throw new Exception("No se pudo obtener el index de " + uid);
                }
                try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                    indexData = JsonParser.parseReader(reader).getAsJsonObject();
                }
            } finally {
                conn.disconnect();
            }

            JsonArray versions = indexData.getAsJsonArray("versions");
            String latestForgeVersion = null;
            for (int i = 0; i < versions.size(); i++) {
                JsonObject v = versions.get(i).getAsJsonObject();
                if (!v.has("requires") || !v.get("requires").isJsonArray()) continue;
                JsonArray reqs = v.getAsJsonArray("requires");
                for (int j = 0; j < reqs.size(); j++) {
                    JsonObject req = reqs.get(j).getAsJsonObject();
                    if (req.has("uid") && req.has("equals") &&
                            "net.minecraft".equals(req.get("uid").getAsString()) &&
                            mcVersion.equals(req.get("equals").getAsString())) {
                        latestForgeVersion = v.get("version").getAsString();
                        break;
                    }
                }
                if (latestForgeVersion != null) break; // Usar el primero (más reciente)
            }
            
            if (latestForgeVersion == null) {
                throw new Exception("No hay version de " + (isNeoForge ? "NeoForge" : "Forge") + " para Minecraft " + mcVersion);
            }
            
            String jsonUrl = "https://meta.prismlauncher.org/v1/" + uid + "/" + latestForgeVersion + ".json";
            System.out.println("Descargando profile desde: " + jsonUrl);
            MojangDownloader.downloadFileVerified(jsonUrl, fjson, null);
        }
        
        // Forge/NeoForge wrapper requiere que exista el JAR vanilla en la carpeta forge
        File vanillaJar = new File(gameDir, "versions/" + mcVersion + "/" + mcVersion + ".jar");
        File targetJar  = new File(reqDir, finalVersionId + ".jar");
        if (vanillaJar.exists() && !targetJar.exists()) {
            Files.copy(vanillaJar.toPath(), targetJar.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        
        System.out.println("Verificando dependencias específicas de " + (isNeoForge ? "NeoForge" : "Forge") + "...");
        JsonObject versionData;
        try (Reader reader = Files.newBufferedReader(fjson.toPath(), StandardCharsets.UTF_8)) {
            versionData = JsonParser.parseReader(reader).getAsJsonObject();
        }
        
        // 1. Descargar 'libraries'
        if (versionData.has("libraries")) {
            JsonArray libraries = versionData.getAsJsonArray("libraries");
            for (int i = 0; i < libraries.size(); i++) {
                JsonObject lib = libraries.get(i).getAsJsonObject();
                if (lib.has("downloads")) {
                    JsonObject downloads = lib.getAsJsonObject("downloads");
                    if (downloads.has("artifact")) {
                        MojangDownloader.downloadLibEntry(gameDir, downloads.getAsJsonObject("artifact"), lib, null);
                    }
                }
            }
        }
        
        // 2. Descargar 'mavenFiles' (instaladores/wrappers de Forge)
        if (versionData.has("mavenFiles")) {
            JsonArray mavenFiles = versionData.getAsJsonArray("mavenFiles");
            for (int i = 0; i < mavenFiles.size(); i++) {
                JsonObject lib = mavenFiles.get(i).getAsJsonObject();
                if (lib.has("downloads")) {
                    JsonObject downloads = lib.getAsJsonObject("downloads");
                    if (downloads.has("artifact")) {
                        MojangDownloader.downloadLibEntry(gameDir, downloads.getAsJsonObject("artifact"), lib, null);
                    }
                }
            }
        }
        
        System.out.println("¡Dependencias de " + (isNeoForge ? "NeoForge" : "Forge") + " descargadas exitosamente!");
    }

    /**
     * Obtiene las rutas de los archivos especiales de Forge/NeoForge que ForgeWrapper necesita como propiedades JVM.
     */
    public static Map<String, String> getForgeJvmProperties(File gameDir, String mcVersion, boolean isNeoForge) {
        Map<String, String> props = new HashMap<>();
        String finalVersionId = (isNeoForge ? "neoforge-" : "forge-") + mcVersion;
        File fjson = new File(gameDir, "versions/" + finalVersionId + "/" + finalVersionId + ".json");
        if (!fjson.exists()) return props;
        
        try (Reader reader = Files.newBufferedReader(fjson.toPath(), StandardCharsets.UTF_8)) {
            JsonObject data = JsonParser.parseReader(reader).getAsJsonObject();
            File installerJar = resolveInstallerJarFromMetadata(gameDir, data);

            if (installerJar == null && data.has("version")) {
                String rawVer = data.get("version").getAsString();
                if (isNeoForge) {
                    installerJar = new File(gameDir, "libraries/net/neoforged/neoforge/" + rawVer + "/neoforge-" + rawVer + "-installer.jar");
                } else {
                    String forgeVer = mcVersion + "-" + rawVer;
                    installerJar = new File(gameDir, "libraries/net/minecraftforge/forge/" + forgeVer + "/forge-" + forgeVer + "-installer.jar");
                }
            }

            File vanillaJar = new File(gameDir, "versions/" + mcVersion + "/" + mcVersion + ".jar");
            if (installerJar != null && installerJar.exists()) {
                props.put("forgewrapper.installer", installerJar.getAbsolutePath());
            }
            if (vanillaJar.exists()) {
                props.put("forgewrapper.minecraft", vanillaJar.getAbsolutePath());
            }
            props.put("forgewrapper.librariesDir", new File(gameDir, "libraries").getAbsolutePath());
        } catch (Exception e) {
            System.err.println("Error leyendo propiedades de Forge JVM: " + e.getMessage());
        }
        return props;
    }

    private static File resolveInstallerJarFromMetadata(File gameDir, JsonObject data) {
        if (!data.has("mavenFiles") || !data.get("mavenFiles").isJsonArray()) {
            return null;
        }
        for (int i = 0; i < data.getAsJsonArray("mavenFiles").size(); i++) {
            JsonObject lib = data.getAsJsonArray("mavenFiles").get(i).getAsJsonObject();
            if (!lib.has("name")) continue;
            String name = lib.get("name").getAsString();
            if (name.endsWith(":installer")) {
                String relPath = null;
                if (lib.has("downloads") && lib.getAsJsonObject("downloads").has("artifact")) {
                    JsonObject art = lib.getAsJsonObject("downloads").getAsJsonObject("artifact");
                    if (art.has("path")) {
                        relPath = art.get("path").getAsString();
                    }
                }
                if (relPath == null) {
                    String[] parts = name.split(":");
                    if (parts.length >= 4) {
                        String pkg = parts[0].replace('.', '/');
                        relPath = pkg + "/" + parts[1] + "/" + parts[2] + "/" + parts[1] + "-" + parts[2] + "-" + parts[3] + ".jar";
                    }
                }
                if (relPath != null) {
                    return new File(gameDir, "libraries/" + relPath);
                }
            }
        }
        return null;
    }
}

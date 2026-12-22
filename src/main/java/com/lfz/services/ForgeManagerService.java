package com.lfz.services;

import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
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
            HttpURLConnection conn = (HttpURLConnection) new URL(indexUrl).openConnection();
            if (conn.getResponseCode() != 200) {
                throw new Exception("No se pudo obtener el index de " + uid);
            }
            
            JsonObject indexData = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonObject();
            JsonArray versions = indexData.getAsJsonArray("versions");
            
            String latestForgeVersion = null;
            for (int i = 0; i < versions.size(); i++) {
                JsonObject v = versions.get(i).getAsJsonObject();
                JsonArray reqs = v.getAsJsonArray("requires");
                for (int j = 0; j < reqs.size(); j++) {
                    JsonObject req = reqs.get(j).getAsJsonObject();
                    if ("net.minecraft".equals(req.get("uid").getAsString()) && mcVersion.equals(req.get("equals").getAsString())) {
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
            try (InputStream in = new URL(jsonUrl).openStream()) {
                Files.copy(in, fjson.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        
        // Forge/NeoForge wrapper requiere que exista el JAR vanilla en la carpeta forge
        File vanillaJar = new File(gameDir, "versions/" + mcVersion + "/" + mcVersion + ".jar");
        File targetJar  = new File(reqDir, finalVersionId + ".jar");
        if (vanillaJar.exists() && !targetJar.exists()) {
            Files.copy(vanillaJar.toPath(), targetJar.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        
        // Descargar librerías específicas (Forge/NeoForge no tiene su propio downloader separado como Fabric,
        // ya que MojangDownloader.java lee el JSON base. Por lo tanto, debemos descargar las dependencias aquí).
        System.out.println("Verificando dependencias específicas de " + (isNeoForge ? "NeoForge" : "Forge") + "...");
        JsonObject versionData = JsonParser.parseReader(new java.io.FileReader(fjson)).getAsJsonObject();
        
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
     * Obtiene las rutas de los archivos especiales de Forge que ForgeWrapper necesita como propiedades JVM.
     * ForgeWrapper usa: forge.installer.path, forge.universal.path, minecraft.jar.path
     */
    public static Map<String, String> getForgeJvmProperties(File gameDir, String mcVersion, boolean isNeoForge) {
        Map<String, String> props = new HashMap<>();
        String finalVersionId = (isNeoForge ? "neoforge-" : "forge-") + mcVersion;
        File fjson = new File(gameDir, "versions/" + finalVersionId + "/" + finalVersionId + ".json");
        if (!fjson.exists()) return props;
        
        try {
            JsonObject data = JsonParser.parseReader(new FileReader(fjson)).getAsJsonObject();
            String forgeVersionFull = null;

            // Extraer la versión completa de Forge desde la propiedad 'version'
            if (data.has("version")) {
                String rawVer = data.get("version").getAsString(); // e.g. 60.1.13
                forgeVersionFull = mcVersion + "-" + rawVer; // e.g. 1.21.10-60.1.13
            }

            if (forgeVersionFull != null) {
                // installer: net.minecraftforge:forge:1.21.10-60.1.13:installer
                String pkg = isNeoForge ? "net/neoforged/forge" : "net/minecraftforge/forge";
                String jarName = isNeoForge ? "forge" : "forge";
                String forgeVer = forgeVersionFull; // e.g. 1.21.10-60.1.13
                
                File installerJar = new File(gameDir, "libraries/" + pkg + "/" + forgeVer + "/" + jarName + "-" + forgeVer + "-installer.jar");
                File universalJar = new File(gameDir, "libraries/" + pkg + "/" + forgeVer + "/" + jarName + "-" + forgeVer + "-universal.jar");
                File vanillaJar   = new File(gameDir, "versions/" + mcVersion + "/" + mcVersion + ".jar");

                if (installerJar.exists()) props.put("forgewrapper.installer", installerJar.getAbsolutePath());
                if (vanillaJar.exists())   props.put("forgewrapper.minecraft",     vanillaJar.getAbsolutePath());
                props.put("forgewrapper.librariesDir", new File(gameDir, "libraries").getAbsolutePath());
            }
        } catch (Exception e) {
            System.err.println("Error leyendo propiedades de Forge JVM: " + e.getMessage());
        }
        return props;
    }
}

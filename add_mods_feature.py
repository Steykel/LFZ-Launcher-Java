# -*- coding: utf-8 -*-
import os

cf_service_code = '''package com.lfz.services;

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
    // CLAVE DE EJEMPLO DE LA API (Si esta falla debes conseguir la tuya en la web de CurseForge)
    // Se incluye en el header x-api-key en vez del antiguo metodo
    private static final String API_KEY = ".UuEzye";
    private static final String BASE_URL = "https://api.curseforge.com/v1";
    private static final int MINECRAFT_GAME_ID = 432;
    private static final int MODS_CLASS_ID = 6;

    public static class ModResult {
        public int id;
        public String name;
        public String downloadUrl;
        
        @Override
        public String toString() { return name; }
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

    public static void installModAndDependencies(int modId, String version, String loader, Path modsDir, Consumer<String> onProgress) throws Exception {
        onProgress.accept("Obteniendo info del mod " + modId);
        
        String filesUrl = BASE_URL + "/mods/" + modId + "/files";
        HttpURLConnection conn = (HttpURLConnection) new URL(filesUrl).openConnection();
        conn.setRequestProperty("x-api-key", API_KEY);
        conn.setRequestProperty("Accept", "application/json");
        
        JsonObject response = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonObject();
        JsonArray files = response.getAsJsonArray("data");
        
        JsonObject targetFile = null;
        for (JsonElement el : files) {
            JsonObject file = el.getAsJsonObject();
            JsonArray gameVersions = file.getAsJsonArray("gameVersions");
            boolean matchVersion = false;
            boolean matchLoader = false;
            
            for (JsonElement v : gameVersions) {
                String vStr = v.getAsString();
                if (vStr.equals(version)) matchVersion = true;
                if (vStr.equalsIgnoreCase(loader) || 
                   (loader.equalsIgnoreCase("FABRIC") && vStr.equalsIgnoreCase("Fabric")) ||
                   (loader.equalsIgnoreCase("VANILLA") && vStr.equalsIgnoreCase("Forge"))) {
                    matchLoader = true;
                }
            }
            if (matchVersion && matchLoader) {
                targetFile = file;
                break;
            }
        }
        
        if (targetFile == null && files.size() > 0) {
            targetFile = files.get(0).getAsJsonObject();
        }
        
        if (targetFile != null) {
            String downloadUrl = targetFile.has("downloadUrl") && !targetFile.get("downloadUrl").isJsonNull() 
                ? targetFile.get("downloadUrl").getAsString() : null;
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
'''

os.makedirs('src/main/java/com/lfz/services', exist_ok=True)
with open('src/main/java/com/lfz/services/CurseForgeService.java', 'w', encoding='utf-8') as f:
    f.write(cf_service_code)

print("CurseForgeService creado.")

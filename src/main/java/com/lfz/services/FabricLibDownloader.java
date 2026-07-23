package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public class FabricLibDownloader {
    public static void download(File gameDir, String profileName) throws Exception {
        File jsonFile = new File(gameDir, "versions/" + profileName + "/" + profileName + ".json");
        if (!jsonFile.exists()) return;
        
        FileReader reader = new FileReader(jsonFile);
        JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
        reader.close();
        
        if (root.has("libraries")) {
            JsonArray libs = root.getAsJsonArray("libraries");
            for (JsonElement e : libs) {
                JsonObject lib = e.getAsJsonObject();
                if (lib.has("name") && lib.has("url")) {
                    String name = lib.get("name").getAsString();
                    String baseUrl = lib.get("url").getAsString();
                    String[] parts = name.split(":");
                    if(parts.length >= 3) {
                        String pkg = parts[0].replace('.', '/');
                        String artifact = parts[1];
                        String version = parts[2];
                        String classifier = parts.length > 3 ? "-" + parts[3] : "";
                        String relPath = pkg + "/" + artifact + "/" + version + "/" + artifact + "-" + version + classifier + ".jar";
                        String finalUrl = baseUrl + relPath;
                        
                        File targetFile = new File(gameDir, "libraries/" + relPath);
                        if (!targetFile.exists()) {
                            targetFile.getParentFile().mkdirs();
                            System.out.println("  -> Bajando libreria fabric: " + targetFile.getName());
                            try (InputStream in = new URL(finalUrl).openStream()) {
                                Files.copy(in, targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                            } catch (Exception ex) {
                                System.out.println("     [Error] No se pudo descargar: " + finalUrl);
                            }
                        }
                    }
                }
            }
        }
    }
}

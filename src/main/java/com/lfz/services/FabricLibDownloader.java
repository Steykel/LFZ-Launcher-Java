package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class FabricLibDownloader {
    public static void download(File gameDir, String profileName) throws Exception {
        File jsonFile = new File(gameDir, "versions/" + profileName + "/" + profileName + ".json");
        if (!jsonFile.exists()) return;
        
        JsonObject root;
        try (Reader reader = Files.newBufferedReader(jsonFile.toPath(), StandardCharsets.UTF_8)) {
            root = JsonParser.parseReader(reader).getAsJsonObject();
        }
        
        if (root.has("libraries")) {
            JsonArray libs = root.getAsJsonArray("libraries");
            for (JsonElement e : libs) {
                JsonObject lib = e.getAsJsonObject();
                if (lib.has("name") && lib.has("url")) {
                    String name = lib.get("name").getAsString();
                    String baseUrl = lib.get("url").getAsString();
                    if (!baseUrl.endsWith("/")) {
                        baseUrl += "/";
                    }
                    String sha1 = lib.has("sha1") && !lib.get("sha1").isJsonNull() ? lib.get("sha1").getAsString() : null;
                    String[] parts = name.split(":");
                    if (parts.length >= 3) {
                        String pkg = parts[0].replace('.', '/');
                        String artifact = parts[1];
                        String version = parts[2];
                        String classifier = parts.length > 3 ? "-" + parts[3] : "";
                        String relPath = pkg + "/" + artifact + "/" + version + "/" + artifact + "-" + version + classifier + ".jar";
                        String finalUrl = baseUrl + relPath;
                        
                        File targetFile = new File(gameDir, "libraries/" + relPath);
                        if (!targetFile.exists() || (sha1 != null && !sha1.isEmpty() && !MojangDownloader.verifySha1(targetFile, sha1))) {
                            System.out.println("  -> Bajando libreria fabric: " + targetFile.getName());
                            MojangDownloader.downloadFileVerified(finalUrl, targetFile, sha1);
                        }
                    }
                }
            }
        }
    }
}

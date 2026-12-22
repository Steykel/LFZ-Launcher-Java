package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

public class FabricDownloader {
    public static String getLatestLoaderVersion(String gameVersion) {
        try {
            String baseUrl = "https://meta.fabricmc.net/v2/versions/loader";
            HttpURLConnection conn = (HttpURLConnection) new URL(baseUrl).openConnection();
            JsonArray data = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonArray();
            for (int i = 0; i < data.size(); i++) {
                JsonObject loader = data.get(i).getAsJsonObject();
                return loader.get("version").getAsString();
            }
        } catch (Exception e) {
            System.err.println("Error loader fabric: " + e.getMessage());
        }
        return "0.16.10"; // Fallback actualizado
    }

    public static String getFabricProfileUrl(String gameVersion) {
        String loaderVersion = getLatestLoaderVersion(gameVersion);
        return "https://meta.fabricmc.net/v2/versions/loader/" + gameVersion + "/" + loaderVersion + "/profile/json";
    }
    
    private static java.util.Set<String> supportedVersions = new java.util.HashSet<>();

    public static void fetchSupportedVersionsAsync(Runnable onComplete) {
        new Thread(() -> {
            try {
                // Fetch Official Fabric
                String urlOff = "https://meta.fabricmc.net/v2/versions/game";
                JsonArray dataOff = JsonParser.parseReader(new InputStreamReader(new URL(urlOff).openStream())).getAsJsonArray();
                for (int i = 0; i < dataOff.size(); i++) {
                    supportedVersions.add(dataOff.get(i).getAsJsonObject().get("version").getAsString());
                }
                if (onComplete != null) {
                    onComplete.run();
                }
            } catch (Exception e) {
                // Ignore silent fetch error
            }
        }).start();
    }

    public static boolean isFabricSupported(String version) {
        if (version == null) return false;
        if (supportedVersions.contains(version)) return true;
        try {
            // Versiones modernas: 1.14+ y nuevo formato (2.x, 26.x+)
            String[] parts = version.split("\\.");
            if (parts.length < 2) return false;
            int major = Integer.parseInt(parts[0].replaceAll("[^0-9]", ""));
            if (major > 1) return true;
            int minor = Integer.parseInt(parts[1].replaceAll("[^0-9]", ""));
            return minor >= 14;
        } catch (Exception e) {
            return false;
        }
    }
}

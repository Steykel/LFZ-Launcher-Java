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
            String baseUrl = isLegacyVersion(gameVersion) ? "https://meta.legacyfabric.net/v2/versions/loader" : "https://meta.fabricmc.net/v2/versions/loader";
            HttpURLConnection conn = (HttpURLConnection) new URL(baseUrl).openConnection();
            JsonArray data = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonArray();
            for (int i = 0; i < data.size(); i++) {
                JsonObject loader = data.get(i).getAsJsonObject();
                // Find first stable
                return loader.get("version").getAsString();
                
            }
        } catch (Exception e) {
            System.err.println("Error loader fabric: " + e.getMessage());
        }
        return "0.15.11"; // Fallback
    }

    public static String getFabricProfileUrl(String gameVersion) {
        String baseUrl = isLegacyVersion(gameVersion) ? "https://meta.legacyfabric.net/v2/versions/loader/" : "https://meta.fabricmc.net/v2/versions/loader/";
        String loaderVersion = getLatestLoaderVersion(gameVersion);
        return baseUrl + gameVersion + "/" + loaderVersion + "/profile/json";
    }

    private static boolean isLegacyVersion(String version) {
        try {
            String[] parts = version.split("\\.");
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return minor <= 13;
        } catch (Exception e) {
            return false;
        }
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
                
                // Fetch Legacy Fabric
                String urlLeg = "https://meta.legacyfabric.net/v2/versions/game";
                JsonArray dataLeg = JsonParser.parseReader(new InputStreamReader(new URL(urlLeg).openStream())).getAsJsonArray();
                for (int i = 0; i < dataLeg.size(); i++) {
                    supportedVersions.add(dataLeg.get(i).getAsJsonObject().get("version").getAsString());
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
        try {
            // Versiones especificas soportadas por Legacy Fabric (< 1.14)
            java.util.Set<String> legacySupported = new java.util.HashSet<>(java.util.Arrays.asList(
                "1.13.2", "1.12.2", "1.11.2", "1.10.2", "1.9.4",
                "1.8.9", "1.8.8", "1.8.7", "1.8.6", "1.8.5", "1.8.4", "1.8.3",
                "1.8.2", "1.8.1", "1.8"
            ));
            if (legacySupported.contains(version)) return true;

            // Versiones modernas: 1.14+
            String[] parts = version.split("\\.");
            if (parts.length < 2) return false;
            int minor = Integer.parseInt(parts[1].replaceAll("[^0-9]", ""));
            return minor >= 14;
        } catch (Exception e) {
            return false;
        }
    }
}

package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class FabricDownloader {
    public static String getLatestLoaderVersion(String gameVersion) {
        HttpURLConnection conn = null;
        try {
            String baseUrl = "https://meta.fabricmc.net/v2/versions/loader";
            conn = (HttpURLConnection) URI.create(baseUrl).toURL().openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setRequestProperty("User-Agent", "LFZ-Launcher/1.3");
            try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                JsonArray data = JsonParser.parseReader(reader).getAsJsonArray();
                if (data.size() > 0) {
                    JsonObject loader = data.get(0).getAsJsonObject();
                    return loader.get("version").getAsString();
                }
            }
        } catch (Exception e) {
            System.err.println("Error loader fabric: " + e.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
        return "0.16.10"; // Fallback actualizado
    }

    public static String getFabricProfileUrl(String gameVersion) {
        String loaderVersion = getLatestLoaderVersion(gameVersion);
        return "https://meta.fabricmc.net/v2/versions/loader/" + gameVersion + "/" + loaderVersion + "/profile/json";
    }
    
    private static final Set<String> supportedVersions = ConcurrentHashMap.newKeySet();

    public static void fetchSupportedVersionsAsync(Runnable onComplete) {
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String urlOff = "https://meta.fabricmc.net/v2/versions/game";
                conn = (HttpURLConnection) URI.create(urlOff).toURL().openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.setRequestProperty("User-Agent", "LFZ-Launcher/1.3");
                try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                    JsonArray dataOff = JsonParser.parseReader(reader).getAsJsonArray();
                    for (int i = 0; i < dataOff.size(); i++) {
                        supportedVersions.add(dataOff.get(i).getAsJsonObject().get("version").getAsString());
                    }
                }
                if (onComplete != null) {
                    onComplete.run();
                }
            } catch (Exception e) {
                // Ignore silent fetch error
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "fabric-versions-fetch").start();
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

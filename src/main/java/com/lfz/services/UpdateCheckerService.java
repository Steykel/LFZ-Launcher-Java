package com.lfz.services;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

public class UpdateCheckerService {

    private static final String API_URL = "https://api.github.com/repos/Steykel/LFZ-Launcher-Java/releases/latest";
    private static final String DOWNLOAD_URL = "https://lfz-launcher.online/";

    /**
     * Comprueba si hay una actualización disponible en segundo plano.
     * @param currentVersion Versión actual del launcher (ej. "1.3.9")
     * @param onUpdateAvailable Callback que se ejecuta si hay una versión mayor, pasando la URL de descarga.
     */
    public static void checkForUpdates(String currentVersion, Consumer<String> onUpdateAvailable) {
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) URI.create(API_URL).toURL().openConnection();
                conn.setRequestProperty("Accept", "application/vnd.github.v3+json");
                conn.setRequestProperty("User-Agent", "LFZ-Launcher");
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);

                if (conn.getResponseCode() == 200) {
                    try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                        JsonObject response = JsonParser.parseReader(reader).getAsJsonObject();
                        String latestTag = response.get("tag_name").getAsString();
                        
                        String latestVersion = latestTag.replaceAll("[^0-9.]", "");
                        String current = currentVersion.replaceAll("[^0-9.]", "");

                        if (isNewerVersion(current, latestVersion)) {
                            onUpdateAvailable.accept(DOWNLOAD_URL);
                        }
                    }
                }
            } catch (Exception e) {
                System.err.println("Error al comprobar actualizaciones: " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "update-checker").start();
    }

    /**
     * Compara dos versiones semánticas (ej. 1.3.9 vs 1.4.0)
     * Retorna true si 'latest' es estrictamente mayor que 'current'.
     */
    private static boolean isNewerVersion(String current, String latest) {
        try {
            String[] currParts = current.split("\\.");
            String[] latParts = latest.split("\\.");
            int length = Math.max(currParts.length, latParts.length);

            for (int i = 0; i < length; i++) {
                int c = i < currParts.length ? Integer.parseInt(currParts[i]) : 0;
                int l = i < latParts.length ? Integer.parseInt(latParts[i]) : 0;
                if (l > c) return true;
                if (l < c) return false;
            }
        } catch (Exception e) {
            // Ignorar errores de parseo
        }
        return false;
    }
}

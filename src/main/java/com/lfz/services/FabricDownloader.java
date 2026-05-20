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
    public static String getLatestLoaderVersion() {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL("https://meta.fabricmc.net/v2/versions/loader").openConnection();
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
        String loaderVersion = getLatestLoaderVersion();
        return "https://meta.fabricmc.net/v2/versions/loader/" + gameVersion + "/" + loaderVersion + "/profile/json";
    }
}

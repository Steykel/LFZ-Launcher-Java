package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class ModpackManagerService {

    private static final String BASE_URL = "https://api.modrinth.com/v2";

    public static class ModpackResult {
        public String id;
        public String name;
        public String iconUrl;
        
        @Override
        public String toString() {
            return name;
        }
    }

    public static List<ModpackResult> searchModpacks(String query, String version) throws Exception {
        String facets = "[[\"project_type:modpack\"]";
        if (version != null && !version.isEmpty()) {
            facets += ",[\"versions:" + version + "\"]";
        }
        facets += "]";
        String encodedFacets = URLEncoder.encode(facets, "UTF-8");
        String encodedQuery = URLEncoder.encode(query, "UTF-8");

        String urlString = BASE_URL + "/search?query=" + encodedQuery + "&facets=" + encodedFacets + "&limit=15";

        HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
        conn.setRequestProperty("Accept", "application/json");

        if (conn.getResponseCode() != 200) {
            throw new RuntimeException("Error en Modrinth API: " + conn.getResponseCode());
        }

        JsonObject response = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonObject();
        JsonArray hits = response.getAsJsonArray("hits");

        List<ModpackResult> results = new ArrayList<>();
        for (JsonElement el : hits) {
            JsonObject mod = el.getAsJsonObject();
            ModpackResult r = new ModpackResult();
            r.id = mod.get("project_id").getAsString();
            r.name = mod.get("title").getAsString();
            if (mod.has("icon_url") && !mod.get("icon_url").isJsonNull()) {
                r.iconUrl = mod.get("icon_url").getAsString();
            }
            results.add(r);
        }
        return results;
    }

    public static void installModpack(String projectId, String projectName, String version, Consumer<String> onProgress, Consumer<String> onComplete, Consumer<Exception> onError) {
        new Thread(() -> {
            try {
                onProgress.accept("Obteniendo versiones del modpack...");
                
                String urlString = BASE_URL + "/project/" + projectId + "/version";
                if (version != null && !version.isEmpty()) {
                    String encodedVersion = URLEncoder.encode("[\"" + version + "\"]", "UTF-8");
                    urlString += "?game_versions=" + encodedVersion;
                }
                
                HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
                conn.setRequestProperty("Accept", "application/json");

                if (conn.getResponseCode() != 200) {
                    throw new Exception("No se encontraron versiones para el modpack.");
                }

                JsonArray versions = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonArray();
                if (versions.size() == 0) {
                    throw new Exception("El modpack no tiene versiones publicadas para esta versión del juego.");
                }

                // Agrupar la última versión disponible por cada cargador (loader)
                java.util.Map<String, JsonObject> loaderVersions = new java.util.HashMap<>();
                for (JsonElement el : versions) {
                    JsonObject vObj = el.getAsJsonObject();
                    if (vObj.has("loaders")) {
                        JsonArray loaders = vObj.getAsJsonArray("loaders");
                        for (JsonElement lEl : loaders) {
                            String loaderName = lEl.getAsString().toLowerCase();
                            // Como la API devuelve ordenado del más reciente al más antiguo,
                            // solo guardamos el primero que encontramos para cada cargador.
                            if (!loaderVersions.containsKey(loaderName)) {
                                loaderVersions.put(loaderName, vObj);
                            }
                        }
                    }
                }

                JsonObject selectedVersion = null;

                if (loaderVersions.isEmpty()) {
                    // Si por alguna razón no hay loaders declarados, tomamos el primero
                    selectedVersion = versions.get(0).getAsJsonObject();
                } else if (loaderVersions.size() == 1) {
                    // Solo hay un cargador disponible
                    selectedVersion = loaderVersions.values().iterator().next();
                } else {
                    // Hay múltiples cargadores (ej. fabric y forge)
                    // Pausamos el hilo en background y pedimos al usuario que elija
                    java.util.List<String> options = new ArrayList<>(loaderVersions.keySet());
                    java.util.concurrent.CompletableFuture<String> future = new java.util.concurrent.CompletableFuture<>();
                    
                    javafx.application.Platform.runLater(() -> {
                        javafx.scene.control.ChoiceDialog<String> dialog = new javafx.scene.control.ChoiceDialog<>(options.get(0), options);
                        dialog.setTitle("Elegir Cargador");
                        dialog.setHeaderText("Este modpack soporta múltiples cargadores.");
                        dialog.setContentText("Por favor elige el cargador a instalar:");
                        
                        // Aplicar un estilo oscuro básico
                        dialog.getDialogPane().setStyle("-fx-background-color: #202028; -fx-text-fill: white;");
                        dialog.getDialogPane().lookupAll(".label").forEach(n -> n.setStyle("-fx-text-fill: white;"));
                        
                        java.util.Optional<String> result = dialog.showAndWait();
                        if (result.isPresent()) {
                            future.complete(result.get());
                        } else {
                            future.complete(null); // Cancelado
                        }
                    });
                    
                    String chosenLoader = future.get(); // Esperar la respuesta del usuario
                    if (chosenLoader == null) {
                        throw new Exception("Instalación cancelada por el usuario.");
                    }
                    selectedVersion = loaderVersions.get(chosenLoader);
                }

                JsonArray files = selectedVersion.getAsJsonArray("files");
                
                String downloadUrl = null;
                for (JsonElement fEl : files) {
                    JsonObject fObj = fEl.getAsJsonObject();
                    if (fObj.get("primary").getAsBoolean()) {
                        downloadUrl = fObj.get("url").getAsString();
                        break;
                    }
                }
                
                if (downloadUrl == null && files.size() > 0) {
                    downloadUrl = files.get(0).getAsJsonObject().get("url").getAsString();
                }

                if (downloadUrl == null) {
                    throw new Exception("No se encontró el archivo .mrpack");
                }

                onProgress.accept("Descargando .mrpack...");
                
                // Temp file for mrpack
                File tempMrpack = File.createTempFile("modpack-", ".mrpack");
                try (InputStream in = new URL(downloadUrl).openStream()) {
                    Files.copy(in, tempMrpack.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }

                onProgress.accept("Leyendo manifiesto...");
                
                JsonObject indexJson = null;
                try (ZipInputStream zis = new ZipInputStream(new FileInputStream(tempMrpack))) {
                    ZipEntry entry;
                    while ((entry = zis.getNextEntry()) != null) {
                        if (entry.getName().equals("modrinth.index.json")) {
                            indexJson = JsonParser.parseReader(new InputStreamReader(zis)).getAsJsonObject();
                            break;
                        }
                    }
                }
                
                if (indexJson == null) {
                    throw new Exception("El archivo no es un modpack de Modrinth válido (falta modrinth.index.json)");
                }

                JsonObject deps = indexJson.getAsJsonObject("dependencies");
                String mcVersion = deps.has("minecraft") ? deps.get("minecraft").getAsString() : "1.20.1";
                String loader = deps.has("fabric-loader") ? "fabric" : (deps.has("neoforge") ? "neoforge" : (deps.has("forge") ? "forge" : "vanilla"));
                
                onProgress.accept("Creando instancia " + projectName + "...");
                
                File lfzFolder = com.lfz.utils.FileManager.getGameDirectory();
                File instancesFolder = new File(lfzFolder, "instances");
                String safeName = projectName.replaceAll("[^a-zA-Z0-9\\.\\-]", "_");
                
                File newInstanceDir = new File(instancesFolder, safeName);
                if (!newInstanceDir.exists() && !newInstanceDir.mkdirs()) {
                    throw new Exception("No se pudo crear la carpeta de la instancia.");
                }

                JsonObject instanceMeta = new JsonObject();
                instanceMeta.addProperty("name", safeName);
                instanceMeta.addProperty("version", mcVersion);
                instanceMeta.addProperty("loader", loader);
                if (loader.equals("fabric") && deps.has("fabric-loader")) {
                    instanceMeta.addProperty("loaderVersion", deps.get("fabric-loader").getAsString());
                } else if (loader.equals("forge") && deps.has("forge")) {
                    instanceMeta.addProperty("loaderVersion", deps.get("forge").getAsString());
                } else if (loader.equals("neoforge") && deps.has("neoforge")) {
                    instanceMeta.addProperty("loaderVersion", deps.get("neoforge").getAsString());
                }

                File metaFile = new File(newInstanceDir, "instance.json");
                try (FileWriter fw = new FileWriter(metaFile)) {
                    fw.write(instanceMeta.toString());
                }

                onProgress.accept("Descargando mods del modpack...");
                JsonArray mods = indexJson.getAsJsonArray("files");
                int total = mods.size();
                int current = 0;
                
                for (JsonElement modEl : mods) {
                    JsonObject modObj = modEl.getAsJsonObject();
                    String path = modObj.get("path").getAsString();
                    JsonArray dls = modObj.getAsJsonArray("downloads");
                    if (dls.size() > 0) {
                        String modUrl = dls.get(0).getAsString();
                        File targetFile = new File(newInstanceDir, path);
                        targetFile.getParentFile().mkdirs();
                        
                        current++;
                        onProgress.accept(String.format("Descargando mod %d de %d...", current, total));
                        
                        try (InputStream in = new URL(modUrl).openStream()) {
                            Files.copy(in, targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                        } catch(Exception ignored) {} // Continue even if one fails
                    }
                }

                onProgress.accept("Extrayendo configuraciones (overrides)...");
                try (ZipInputStream zis = new ZipInputStream(new FileInputStream(tempMrpack))) {
                    ZipEntry entry;
                    while ((entry = zis.getNextEntry()) != null) {
                        if (entry.getName().startsWith("overrides/")) {
                            String targetPath = entry.getName().substring("overrides/".length());
                            if (targetPath.isEmpty()) continue;
                            
                            File targetFile = new File(newInstanceDir, targetPath);
                            if (entry.isDirectory()) {
                                targetFile.mkdirs();
                            } else {
                                targetFile.getParentFile().mkdirs();
                                try (FileOutputStream fos = new FileOutputStream(targetFile)) {
                                    byte[] buffer = new byte[1024];
                                    int len;
                                    while ((len = zis.read(buffer)) > 0) {
                                        fos.write(buffer, 0, len);
                                    }
                                }
                            }
                        }
                    }
                }
                
                tempMrpack.delete();
                
                String typeStr = "VANILLA";
                if (loader.equalsIgnoreCase("fabric")) typeStr = "FABRIC";
                else if (loader.equalsIgnoreCase("forge")) typeStr = "FORGE";
                else if (loader.equalsIgnoreCase("neoforge")) typeStr = "NEOFORGE";
                
                List<com.lfz.models.Instance> globalInstances = com.lfz.models.InstanceStore.loadInstances();
                boolean exists = false;
                for (com.lfz.models.Instance inst : globalInstances) {
                    if (inst.getName().equals(safeName)) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    globalInstances.add(new com.lfz.models.Instance(safeName, mcVersion, typeStr, "4G"));
                    com.lfz.models.InstanceStore.saveInstances(globalInstances);
                }
                
                onProgress.accept("¡Modpack instalado correctamente!");
                Thread.sleep(1000); // Give user a second to read success message
                
                if (onComplete != null) {
                    onComplete.accept(safeName);
                }

            } catch (Exception e) {
                e.printStackTrace();
                if (onError != null) {
                    onError.accept(e);
                }
            }
        }).start();
    }
}

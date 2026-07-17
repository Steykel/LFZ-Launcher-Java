package com.lfz.services;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Analizador de dependencias para mods de Fabric.
 * Lee directamente el fabric.mod.json dentro de cada .jar sin extraerlos.
 */
public class ModDependencyAnalyzer {

    public static class AnalysisResult {
        public final String modFileName;
        public final String modId;
        public final String modName;
        public final List<String> missingDeps;

        public AnalysisResult(String modFileName, String modId, String modName, List<String> missingDeps) {
            this.modFileName = modFileName;
            this.modId = modId;
            this.modName = modName;
            this.missingDeps = missingDeps;
        }
    }

    /**
     * IDs que siempre están presentes en Fabric y no hay que buscar como archivos.
     * Fabric Loader los provee de forma interna.
     */
    private static final Set<String> BUILT_IN_IDS = new HashSet<>(Arrays.asList(
        "fabricloader", "fabric-loader", "minecraft", "java", "fabric", "quilt_loader"
    ));

    /**
     * Analiza todas las dependencias de los mods de una carpeta.
     * @param modsDir La carpeta /mods de la instancia.
     * @return Lista de resultados con los mods que tienen dependencias faltantes.
     */
    public static List<AnalysisResult> analyze(File modsDir) {
        if (modsDir == null || !modsDir.exists()) return Collections.emptyList();

        File[] jarFiles = modsDir.listFiles(f -> f.getName().endsWith(".jar"));
        if (jarFiles == null || jarFiles.length == 0) return Collections.emptyList();

        Gson gson = new Gson();

        // Paso 1: Leer todos los fabric.mod.json y construir el mapa de IDs presentes.
        Map<String, JsonObject> modJsonMap = new LinkedHashMap<>(); // jar file name -> parsed json
        Set<String> providedIds = new HashSet<>(BUILT_IN_IDS);

        for (File jar : jarFiles) {
            JsonObject json = readFabricModJson(jar, gson);
            if (json != null) {
                modJsonMap.put(jar.getName(), json);
                // Añadir el ID principal
                if (json.has("id")) {
                    String id = json.get("id").getAsString().toLowerCase();
                    providedIds.add(id);
                }
                // Añadir IDs que este mod declara como "provides" (submódulos o aliases)
                if (json.has("provides") && json.get("provides").isJsonArray()) {
                    for (JsonElement el : json.getAsJsonArray("provides")) {
                        if (el.isJsonPrimitive()) {
                            providedIds.add(el.getAsString().toLowerCase());
                        }
                    }
                }
            }
        }

        // Paso 2: Cruzar dependencias contra los IDs disponibles.
        List<AnalysisResult> errors = new ArrayList<>();

        for (Map.Entry<String, JsonObject> entry : modJsonMap.entrySet()) {
            JsonObject json = entry.getValue();
            String fileName = entry.getKey();
            String modId = json.has("id") ? json.get("id").getAsString() : "?";
            String modName = json.has("name") ? json.get("name").getAsString() : modId;

            if (!json.has("depends")) continue;
            JsonObject depends = json.getAsJsonObject("depends");
            if (depends == null) continue;

            List<String> missing = new ArrayList<>();
            for (String depId : depends.keySet()) {
                String dep = depId.toLowerCase();
                // Ignorar los IDs internos de Fabric/Minecraft
                if (BUILT_IN_IDS.contains(dep)) continue;

                // Comprobar si algún mod provee este ID (directo o parcial)
                boolean found = providedIds.contains(dep);

                // También intentamos match parcial: "fabric-api" puede ser provisto
                // por un mod cuyo id contenga ese substring.
                if (!found) {
                    for (String pid : providedIds) {
                        if (pid.startsWith(dep) || dep.startsWith(pid)) {
                            found = true;
                            break;
                        }
                    }
                }

                if (!found) {
                    missing.add(depId); // Mantener el nombre original con capitalización
                }
            }

            if (!missing.isEmpty()) {
                errors.add(new AnalysisResult(fileName, modId, modName, missing));
            }
        }

        return errors;
    }

    /**
     * Lee el fabric.mod.json desde el interior de un JAR sin descomprimirlo al disco.
     */
    private static JsonObject readFabricModJson(File jarFile, Gson gson) {
        try (ZipFile zip = new ZipFile(jarFile)) {
            ZipEntry entry = zip.getEntry("fabric.mod.json");
            if (entry == null) return null; // No es un mod de Fabric

            try (InputStream is = zip.getInputStream(entry)) {
                String content = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                return gson.fromJson(content, JsonObject.class);
            }
        } catch (Exception e) {
            System.err.println("[DependencyAnalyzer] No se pudo leer: " + jarFile.getName() + " -> " + e.getMessage());
            return null;
        }
    }

    /**
     * Genera un mensaje de alerta legible para mostrar al usuario.
     */
    public static String buildAlertMessage(List<AnalysisResult> errors) {
        StringBuilder sb = new StringBuilder();
        sb.append("⚠ Se encontraron dependencias faltantes:\n\n");
        for (AnalysisResult r : errors) {
            sb.append("• ").append(r.modName).append(" necesita: ");
            sb.append(String.join(", ", r.missingDeps));
            sb.append("\n");
        }
        sb.append("\n(Algunos de estos mods podrían ser opcionales o estar incluidos internamente).");
        return sb.toString();
    }
}

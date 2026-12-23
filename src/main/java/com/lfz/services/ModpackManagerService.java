package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.lfz.models.Instance;
import com.lfz.models.InstanceStore;
import com.lfz.utils.FileManager;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

public class ModpackManagerService {

    private static final String BASE_URL = "https://api.modrinth.com/v2";
    private static final String USER_AGENT = "LFZ-Launcher/1.3.24";

    public enum ModpackFormat {
        MRPACK,
        PRISM_MMC,
        CURSEFORGE,
        UNKNOWN
    }

    public static class ModpackInspectResult {
        public ModpackFormat format = ModpackFormat.UNKNOWN;
        public String suggestedName;
        public String mcVersion;
        public String loader = "VANILLA";
        public int fileCount;
        public String errorMessage;
    }

    public static class ModpackResult {
        public String id;
        public String name;
        public String description;
        public String author;
        public int downloads;
        public String iconUrl;
        
        @Override
        public String toString() {
            return name;
        }
    }

    private static HttpURLConnection openGet(String urlString) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) URI.create(urlString).toURL().openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", USER_AGENT);
        conn.setRequestProperty("Accept", "application/json");
        return conn;
    }

    public static List<ModpackResult> searchModpacks(String query, String version) throws Exception {
        String facets = "[[\"project_type:modpack\"]";
        if (version != null && !version.isEmpty()) {
            facets += ",[\"versions:" + version + "\"]";
        }
        facets += "]";
        String encodedFacets = URLEncoder.encode(facets, StandardCharsets.UTF_8);
        String cleanQuery = query != null ? query.trim() : "";
        String encodedQuery = URLEncoder.encode(cleanQuery, StandardCharsets.UTF_8);

        String urlString = BASE_URL + "/search?query=" + encodedQuery
                + "&facets=" + encodedFacets
                + (cleanQuery.isEmpty() ? "&index=downloads" : "")
                + "&limit=15";

        HttpURLConnection conn = openGet(urlString);
        try {
            if (conn.getResponseCode() != 200) {
                throw new RuntimeException("Error en Modrinth API: " + conn.getResponseCode());
            }

            try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                JsonObject response = JsonParser.parseReader(reader).getAsJsonObject();
                JsonArray hits = response.getAsJsonArray("hits");

                List<ModpackResult> results = new ArrayList<>();
                for (JsonElement el : hits) {
                    JsonObject mod = el.getAsJsonObject();
                    ModpackResult r = new ModpackResult();
                    r.id = mod.get("project_id").getAsString();
                    r.name = mod.get("title").getAsString();
                    if (mod.has("description") && !mod.get("description").isJsonNull()) {
                        r.description = mod.get("description").getAsString();
                    }
                    if (mod.has("author") && !mod.get("author").isJsonNull()) {
                        r.author = mod.get("author").getAsString();
                    }
                    if (mod.has("downloads") && !mod.get("downloads").isJsonNull()) {
                        r.downloads = mod.get("downloads").getAsInt();
                    }
                    if (mod.has("icon_url") && !mod.get("icon_url").isJsonNull()) {
                        r.iconUrl = mod.get("icon_url").getAsString();
                    }
                    results.add(r);
                }
                return results;
            }
        } finally {
            conn.disconnect();
        }
    }

    /**
     * Inspecciona un archivo .mrpack o .zip de modpack sin extraerlo al disco.
     */
    public static ModpackInspectResult inspectModpackArchive(File archiveFile) {
        ModpackInspectResult res = new ModpackInspectResult();
        if (archiveFile == null || !archiveFile.exists() || !archiveFile.isFile()) {
            res.errorMessage = "El archivo seleccionado no existe.";
            return res;
        }

        String baseFileName = archiveFile.getName().replaceFirst("\\.(mrpack|zip)$", "");
        res.suggestedName = baseFileName;

        try (ZipFile zip = new ZipFile(archiveFile, StandardCharsets.UTF_8)) {
            ZipEntry mrpackEntry = zip.getEntry("modrinth.index.json");
            if (mrpackEntry != null) {
                res.format = ModpackFormat.MRPACK;
                try (InputStreamReader r = new InputStreamReader(zip.getInputStream(mrpackEntry), StandardCharsets.UTF_8)) {
                    JsonObject indexJson = JsonParser.parseReader(r).getAsJsonObject();
                    if (indexJson.has("name") && !indexJson.get("name").isJsonNull()) {
                        String n = indexJson.get("name").getAsString().trim();
                        if (!n.isEmpty()) res.suggestedName = n;
                    }
                    if (!indexJson.has("dependencies") || !indexJson.get("dependencies").isJsonObject()) {
                        res.errorMessage = "Manifiesto .mrpack inválido: falta el bloque 'dependencies'.";
                        return res;
                    }
                    JsonObject deps = indexJson.getAsJsonObject("dependencies");
                    res.mcVersion = deps.has("minecraft") ? deps.get("minecraft").getAsString() : null;
                    if (res.mcVersion == null || res.mcVersion.isBlank()) {
                        res.errorMessage = "El modpack .mrpack no especifica la versión de Minecraft.";
                        return res;
                    }
                    if (deps.has("quilt-loader")) {
                        res.errorMessage = "Este modpack usa Quilt Loader, que aún no es compatible con LFZ Launcher.";
                        return res;
                    }
                    res.loader = deps.has("fabric-loader") ? "FABRIC"
                        : (deps.has("neoforge") ? "NEOFORGE"
                        : (deps.has("forge") ? "FORGE" : "VANILLA"));
                    res.fileCount = indexJson.has("files") && indexJson.get("files").isJsonArray()
                        ? indexJson.getAsJsonArray("files").size() : 0;
                    return res;
                }
            }

            ZipEntry mmcEntry = zip.getEntry("mmc-pack.json");
            if (mmcEntry != null) {
                res.format = ModpackFormat.PRISM_MMC;
                try (InputStreamReader r = new InputStreamReader(zip.getInputStream(mmcEntry), StandardCharsets.UTF_8)) {
                    JsonObject mmcJson = JsonParser.parseReader(r).getAsJsonObject();
                    if (mmcJson.has("components") && mmcJson.get("components").isJsonArray()) {
                        for (JsonElement el : mmcJson.getAsJsonArray("components")) {
                            JsonObject comp = el.getAsJsonObject();
                            String uid = comp.has("uid") ? comp.get("uid").getAsString() : "";
                            String ver = comp.has("version") ? comp.get("version").getAsString() : null;
                            if ("net.minecraft".equals(uid)) res.mcVersion = ver;
                            else if ("net.fabricmc.fabric-loader".equals(uid)) res.loader = "FABRIC";
                            else if ("net.minecraftforge".equals(uid)) res.loader = "FORGE";
                            else if ("net.neoforged".equals(uid)) res.loader = "NEOFORGE";
                            else if ("org.quiltmc.quilt-loader".equals(uid)) {
                                res.errorMessage = "Este modpack de Prism usa Quilt Loader, que aún no es compatible.";
                                return res;
                            }
                        }
                    }
                    if (res.mcVersion == null || res.mcVersion.isBlank()) {
                        res.errorMessage = "El archivo mmc-pack.json no especifica la versión de Minecraft.";
                        return res;
                    }
                    return res;
                }
            }

            ZipEntry cfEntry = zip.getEntry("manifest.json");
            if (cfEntry != null) {
                res.format = ModpackFormat.CURSEFORGE;
                try (InputStreamReader r = new InputStreamReader(zip.getInputStream(cfEntry), StandardCharsets.UTF_8)) {
                    JsonObject cfJson = JsonParser.parseReader(r).getAsJsonObject();
                    if (cfJson.has("name") && !cfJson.get("name").isJsonNull()) {
                        String n = cfJson.get("name").getAsString().trim();
                        if (!n.isEmpty()) res.suggestedName = n;
                    }
                    if (cfJson.has("minecraft") && cfJson.get("minecraft").isJsonObject()) {
                        JsonObject mc = cfJson.getAsJsonObject("minecraft");
                        res.mcVersion = mc.has("version") ? mc.get("version").getAsString() : null;
                        if (mc.has("modLoaders") && mc.get("modLoaders").isJsonArray()) {
                            for (JsonElement mlEl : mc.getAsJsonArray("modLoaders")) {
                                String id = mlEl.getAsJsonObject().get("id").getAsString().toLowerCase();
                                if (id.startsWith("fabric")) res.loader = "FABRIC";
                                else if (id.startsWith("neoforge")) res.loader = "NEOFORGE";
                                else if (id.startsWith("forge")) res.loader = "FORGE";
                            }
                        }
                    }
                    res.fileCount = cfJson.has("files") && cfJson.get("files").isJsonArray()
                        ? cfJson.getAsJsonArray("files").size() : 0;
                    if (!CurseForgeService.hasApiKey()) {
                        res.errorMessage = "Los .zip de CurseForge requieren CURSEFORGE_API_KEY configurada. Usa formato .mrpack (Modrinth) o exporta desde Prism.";
                    }
                    return res;
                }
            }

            res.errorMessage = "Formato no reconocido. Se esperaba un modpack .mrpack (Modrinth) o .zip válido (Prism/CurseForge).";
        } catch (Exception e) {
            res.errorMessage = "No se pudo leer el archivo comprimido: " + e.getMessage();
        }
        return res;
    }

    /**
     * Importa un modpack local (.mrpack o .zip compatible) creando una nueva instancia de forma atómica (con rollback si falla).
     */
    public static void importModpackFile(File archiveFile, String instanceName, String ram,
            Consumer<String> onProgress, Consumer<Double> onProgressValue,
            Consumer<String> onComplete, Consumer<Exception> onError) {
        new Thread(() -> {
            File createdInstanceDir = null;
            boolean registeredInstance = false;
            String safeName = FileManager.sanitizeInstanceName(instanceName);
            try {
                ModpackInspectResult info = inspectModpackArchive(archiveFile);
                if (info.errorMessage != null) {
                    throw new IllegalArgumentException(info.errorMessage);
                }

                List<Instance> existing = InstanceStore.loadInstances();
                for (Instance inst : existing) {
                    if (inst.getName().equalsIgnoreCase(instanceName.trim()) ||
                            FileManager.sanitizeInstanceName(inst.getName()).equalsIgnoreCase(safeName)) {
                        throw new IllegalArgumentException("Ya existe una instancia con el nombre o carpeta \"" + inst.getName() + "\". Elige otro nombre.");
                    }
                }

                File targetDir = FileManager.getInstanceDirectory(safeName);
                if (targetDir.exists()) {
                    throw new IllegalArgumentException("La carpeta de instancia \"" + safeName + "\" ya existe en disco.");
                }
                if (!targetDir.mkdirs()) {
                    throw new IOException("No se pudo crear la carpeta de instancia.");
                }
                createdInstanceDir = targetDir;

                String effectiveRam = (ram == null || ram.isBlank()) ? "4G" : ram;

                if (info.format == ModpackFormat.MRPACK) {
                    installMrpackIntoDir(archiveFile, targetDir, safeName, onProgress, onProgressValue);
                } else if (info.format == ModpackFormat.PRISM_MMC) {
                    importPrismArchiveIntoDir(archiveFile, targetDir, onProgress, onProgressValue);
                } else if (info.format == ModpackFormat.CURSEFORGE) {
                    importCurseForgeArchiveIntoDir(archiveFile, targetDir, onProgress, onProgressValue);
                } else {
                    throw new IllegalArgumentException("Formato de modpack no soportado.");
                }

                String extractedIcon = InstanceIconService.extractIconFromArchive(archiveFile, targetDir, info.format);
                List<Instance> globalInstances = InstanceStore.loadInstances();
                globalInstances.add(new Instance(safeName, info.mcVersion, info.loader, effectiveRam, extractedIcon));
                InstanceStore.saveInstances(globalInstances);
                registeredInstance = true;

                if (onProgress != null) onProgress.accept("¡Modpack importado correctamente!");
                if (onProgressValue != null) onProgressValue.accept(1.0);
                Thread.sleep(600);

                if (onComplete != null) onComplete.accept(safeName);

            } catch (Exception e) {
                if (!registeredInstance && createdInstanceDir != null && createdInstanceDir.exists()) {
                    FileManager.deleteDirectory(createdInstanceDir);
                }
                e.printStackTrace();
                if (onError != null) onError.accept(e);
            }
        }, "modpack-import").start();
    }

    public static void installModpack(String projectId, String projectName, String version, Consumer<String> onProgress, Consumer<String> onComplete, Consumer<Exception> onError) {
        installModpack(projectId, projectName, version, null, onProgress, onComplete, onError);
    }

    public static void installModpack(String projectId, String projectName, String version, String iconUrl, Consumer<String> onProgress, Consumer<String> onComplete, Consumer<Exception> onError) {
        new Thread(() -> {
            File tempMrpack = null;
            File createdInstanceDir = null;
            boolean registeredInstance = false;
            try {
                onProgress.accept("Obteniendo versiones del modpack...");
                
                String urlString = BASE_URL + "/project/" + projectId + "/version";
                if (version != null && !version.isEmpty()) {
                    String encodedVersion = URLEncoder.encode("[\"" + version + "\"]", StandardCharsets.UTF_8);
                    urlString += "?game_versions=" + encodedVersion;
                }
                
                JsonArray versions;
                HttpURLConnection conn = openGet(urlString);
                try {
                    if (conn.getResponseCode() != 200) {
                        throw new Exception("No se encontraron versiones para el modpack.");
                    }
                    try (InputStreamReader reader = new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8)) {
                        versions = JsonParser.parseReader(reader).getAsJsonArray();
                    }
                } finally {
                    conn.disconnect();
                }

                if (versions.size() == 0) {
                    throw new Exception("El modpack no tiene versiones publicadas para esta versión del juego.");
                }

                java.util.Map<String, JsonObject> loaderVersions = new java.util.HashMap<>();
                for (JsonElement el : versions) {
                    JsonObject vObj = el.getAsJsonObject();
                    if (vObj.has("loaders")) {
                        JsonArray loaders = vObj.getAsJsonArray("loaders");
                        for (JsonElement lEl : loaders) {
                            String loaderName = lEl.getAsString().toLowerCase();
                            if (!loaderVersions.containsKey(loaderName)) {
                                loaderVersions.put(loaderName, vObj);
                            }
                        }
                    }
                }

                JsonObject selectedVersion;
                if (loaderVersions.isEmpty()) {
                    selectedVersion = versions.get(0).getAsJsonObject();
                } else if (loaderVersions.size() == 1) {
                    selectedVersion = loaderVersions.values().iterator().next();
                } else {
                    java.util.List<String> options = new ArrayList<>(loaderVersions.keySet());
                    java.util.concurrent.CompletableFuture<String> future = new java.util.concurrent.CompletableFuture<>();
                    
                    javafx.application.Platform.runLater(() -> {
                        javafx.scene.control.ChoiceDialog<String> dialog = new javafx.scene.control.ChoiceDialog<>(options.get(0), options);
                        dialog.setTitle("Elegir Cargador");
                        dialog.setHeaderText("Este modpack soporta múltiples cargadores.");
                        dialog.setContentText("Por favor elige el cargador a instalar:");
                        dialog.getDialogPane().setStyle("-fx-background-color: #202028; -fx-text-fill: white;");
                        dialog.getDialogPane().lookupAll(".label").forEach(n -> n.setStyle("-fx-text-fill: white;"));
                        java.util.Optional<String> result = dialog.showAndWait();
                        future.complete(result.orElse(null));
                    });
                    
                    String chosenLoader = future.get();
                    if (chosenLoader == null) {
                        throw new Exception("Instalación cancelada por el usuario.");
                    }
                    selectedVersion = loaderVersions.get(chosenLoader);
                }

                JsonArray files = selectedVersion.getAsJsonArray("files");
                String downloadUrl = null;
                for (JsonElement fEl : files) {
                    JsonObject fObj = fEl.getAsJsonObject();
                    if (fObj.has("primary") && fObj.get("primary").getAsBoolean()) {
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
                tempMrpack = File.createTempFile("modpack-", ".mrpack");
                downloadFile(downloadUrl, tempMrpack, null);

                ModpackInspectResult info = inspectModpackArchive(tempMrpack);
                if (info.errorMessage != null) {
                    throw new Exception(info.errorMessage);
                }

                String safeName = FileManager.sanitizeInstanceName(projectName);
                File newInstanceDir = FileManager.getInstanceDirectory(safeName);
                boolean existedBefore = newInstanceDir.exists();
                if (!existedBefore && !newInstanceDir.mkdirs()) {
                    throw new Exception("No se pudo crear la carpeta de la instancia.");
                }
                if (!existedBefore) createdInstanceDir = newInstanceDir;

                installMrpackIntoDir(tempMrpack, newInstanceDir, safeName, onProgress, null);

                String savedIcon = InstanceIconService.saveIconFromUrl(safeName, iconUrl);
                if (savedIcon == null) {
                    savedIcon = InstanceIconService.extractIconFromArchive(tempMrpack, newInstanceDir, ModpackFormat.MRPACK);
                }

                List<Instance> globalInstances = InstanceStore.loadInstances();
                boolean exists = false;
                for (Instance inst : globalInstances) {
                    if (inst.getName().equals(safeName)) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    globalInstances.add(new Instance(safeName, info.mcVersion, info.loader, "4G", savedIcon));
                    InstanceStore.saveInstances(globalInstances);
                }
                registeredInstance = true;

                onProgress.accept("¡Modpack instalado correctamente!");
                Thread.sleep(1000);
                
                if (onComplete != null) {
                    onComplete.accept(safeName);
                }

            } catch (Exception e) {
                if (!registeredInstance && createdInstanceDir != null && createdInstanceDir.exists()) {
                    FileManager.deleteDirectory(createdInstanceDir);
                }
                e.printStackTrace();
                if (onError != null) {
                    onError.accept(e);
                }
            } finally {
                if (tempMrpack != null && tempMrpack.exists()) {
                    tempMrpack.delete();
                }
            }
        }, "modpack-install").start();
    }

    private static void installMrpackIntoDir(File mrpackFile, File instanceDir, String safeName,
            Consumer<String> onProgress, Consumer<Double> onProgressValue) throws Exception {
        if (onProgress != null) onProgress.accept("Leyendo manifiesto...");

        JsonObject indexJson = null;
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(mrpackFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.getName().equals("modrinth.index.json")) {
                    indexJson = JsonParser.parseReader(new InputStreamReader(zis, StandardCharsets.UTF_8)).getAsJsonObject();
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

        File metaFile = new File(instanceDir, "instance.json");
        Files.writeString(metaFile.toPath(), instanceMeta.toString(), StandardCharsets.UTF_8);

        JsonArray mods = indexJson.has("files") && indexJson.get("files").isJsonArray()
            ? indexJson.getAsJsonArray("files") : new JsonArray();
        int total = mods.size();
        int current = 0;
        List<String> failedFiles = new ArrayList<>();

        for (JsonElement modEl : mods) {
            JsonObject modObj = modEl.getAsJsonObject();
            current++;

            // Omitir archivos marcados como no soportados en cliente
            if (modObj.has("env") && modObj.get("env").isJsonObject()) {
                JsonObject env = modObj.getAsJsonObject("env");
                if (env.has("client") && "unsupported".equalsIgnoreCase(env.get("client").getAsString())) {
                    continue;
                }
            }

            String path = modObj.get("path").getAsString();
            JsonArray dls = modObj.getAsJsonArray("downloads");
            String expectedSha1 = null;
            if (modObj.has("hashes") && modObj.get("hashes").isJsonObject()) {
                JsonObject hashes = modObj.getAsJsonObject("hashes");
                if (hashes.has("sha1") && !hashes.get("sha1").isJsonNull()) {
                    expectedSha1 = hashes.get("sha1").getAsString();
                }
            }

            if (dls != null && dls.size() > 0) {
                File targetFile = FileManager.resolveSafeChild(instanceDir, path);
                if (targetFile.getParentFile() != null) {
                    targetFile.getParentFile().mkdirs();
                }

                if (onProgress != null) onProgress.accept(String.format("Descargando mod %d de %d...", current, total));
                if (onProgressValue != null && total > 0) onProgressValue.accept(0.85 * current / total);

                boolean downloaded = false;
                for (int urlIdx = 0; urlIdx < dls.size() && !downloaded; urlIdx++) {
                    String modUrl = dls.get(urlIdx).getAsString();
                    try {
                        downloadFile(modUrl, targetFile, expectedSha1);
                        downloaded = true;
                    } catch (Exception ex) {
                        System.err.println("[Modpack] Fallo descargando " + path + " desde " + modUrl + ": " + ex.getMessage());
                    }
                }
                if (!downloaded) {
                    failedFiles.add(path);
                }
            }
        }

        if (onProgress != null) onProgress.accept("Extrayendo configuraciones (overrides)...");
        if (onProgressValue != null) onProgressValue.accept(0.92);
        extractPrefixEntries(mrpackFile, instanceDir, "overrides/");
        extractPrefixEntries(mrpackFile, instanceDir, "client-overrides/");

        if (!failedFiles.isEmpty()) {
            throw new Exception("Fallaron " + failedFiles.size() + " archivo(s) al descargar (ej. " + failedFiles.get(0) + ").");
        }
    }

    private static void importPrismArchiveIntoDir(File zipFile, File instanceDir,
            Consumer<String> onProgress, Consumer<Double> onProgressValue) throws IOException {
        if (onProgress != null) onProgress.accept("Extrayendo archivos del modpack Prism/MultiMC...");
        if (onProgressValue != null) onProgressValue.accept(0.5);

        boolean extractedMinecraft = extractPrefixEntries(zipFile, instanceDir, ".minecraft/");
        if (!extractedMinecraft) {
            extractedMinecraft = extractPrefixEntries(zipFile, instanceDir, "minecraft/");
        }
        if (!extractedMinecraft) {
            throw new IOException("El archivo Prism/MultiMC no contiene carpeta 'minecraft/' ni '.minecraft/'.");
        }
        if (onProgressValue != null) onProgressValue.accept(0.95);
    }

    private static void importCurseForgeArchiveIntoDir(File zipFile, File instanceDir,
            Consumer<String> onProgress, Consumer<Double> onProgressValue) throws Exception {
        if (onProgress != null) onProgress.accept("Leyendo manifest.json de CurseForge...");
        JsonObject manifest;
        try (ZipFile zf = new ZipFile(zipFile, StandardCharsets.UTF_8)) {
            ZipEntry cfEntry = zf.getEntry("manifest.json");
            if (cfEntry == null) throw new IOException("Falta manifest.json");
            try (InputStreamReader r = new InputStreamReader(zf.getInputStream(cfEntry), StandardCharsets.UTF_8)) {
                manifest = JsonParser.parseReader(r).getAsJsonObject();
            }
        }

        String overridesDir = manifest.has("overrides") ? manifest.get("overrides").getAsString() : "overrides";
        if (!overridesDir.endsWith("/")) overridesDir += "/";

        JsonArray files = manifest.has("files") && manifest.get("files").isJsonArray()
            ? manifest.getAsJsonArray("files") : new JsonArray();
        File modsDir = new File(instanceDir, "mods");
        modsDir.mkdirs();

        int total = files.size();
        int current = 0;
        List<String> failed = new ArrayList<>();
        for (JsonElement el : files) {
            JsonObject f = el.getAsJsonObject();
            int projId = f.get("projectID").getAsInt();
            int fileId = f.get("fileID").getAsInt();
            current++;
            if (onProgress != null) onProgress.accept(String.format("Descargando mod %d de %d...", current, total));
            if (onProgressValue != null && total > 0) onProgressValue.accept(0.85 * current / total);

            try {
                String dlUrl = CurseForgeService.getFileDownloadUrl(projId, fileId);
                if (dlUrl == null) {
                    failed.add(projId + ":" + fileId);
                    continue;
                }
                String fileName = dlUrl.substring(dlUrl.lastIndexOf('/') + 1).split("\\?")[0];
                File target = FileManager.resolveSafeChild(modsDir, fileName);
                downloadFile(dlUrl, target, null);
            } catch (Exception ex) {
                failed.add(projId + ":" + fileId);
            }
        }

        if (onProgress != null) onProgress.accept("Extrayendo overrides...");
        if (onProgressValue != null) onProgressValue.accept(0.92);
        extractPrefixEntries(zipFile, instanceDir, overridesDir);

        if (!failed.isEmpty()) {
            throw new Exception("Fallaron " + failed.size() + " mod(s) de CurseForge (ej. " + failed.get(0) + ").");
        }
    }

    private static boolean extractPrefixEntries(File archiveFile, File targetRoot, String prefix) throws IOException {
        boolean anyExtracted = false;
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(archiveFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.getName().startsWith(prefix)) {
                    String targetPath = entry.getName().substring(prefix.length());
                    if (targetPath.isEmpty()) {
                        zis.closeEntry();
                        continue;
                    }
                    File targetFile = FileManager.resolveSafeChild(targetRoot, targetPath);
                    if (entry.isDirectory()) {
                        targetFile.mkdirs();
                    } else {
                        if (targetFile.getParentFile() != null) {
                            targetFile.getParentFile().mkdirs();
                        }
                        try (FileOutputStream fos = new FileOutputStream(targetFile)) {
                            byte[] buffer = new byte[8192];
                            int len;
                            while ((len = zis.read(buffer)) > 0) {
                                fos.write(buffer, 0, len);
                            }
                        }
                    }
                    anyExtracted = true;
                }
                zis.closeEntry();
            }
        }
        return anyExtracted;
    }

    private static void downloadFile(String urlStr, File target, String expectedSha1) throws IOException {
        if (expectedSha1 != null && !expectedSha1.isEmpty()) {
            MojangDownloader.downloadFileVerified(urlStr, target, expectedSha1);
            return;
        }
        HttpURLConnection conn = (HttpURLConnection) URI.create(urlStr).toURL().openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", USER_AGENT);
        File tempTarget = new File(target.getParentFile(), target.getName() + ".part");
        try {
            if (conn.getResponseCode() >= 400) {
                throw new IOException("HTTP " + conn.getResponseCode() + " al descargar " + urlStr);
            }
            try (InputStream in = conn.getInputStream()) {
                Files.copy(in, tempTarget.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(tempTarget.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            conn.disconnect();
            if (tempTarget.exists()) {
                tempTarget.delete();
            }
        }
    }
}

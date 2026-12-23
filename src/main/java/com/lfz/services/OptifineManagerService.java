package com.lfz.services;


import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public class OptifineManagerService {

    private static final Set<String> supportedVersions = ConcurrentHashMap.newKeySet();

    private static String fetchHtml(String urlStr) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) URI.create(urlStr).toURL().openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0");
        try {
            if (conn.getResponseCode() != 200) {
                throw new IOException("HTTP " + conn.getResponseCode() + " al consultar " + urlStr);
            }
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder html = new StringBuilder();
                String line;
                while ((line = br.readLine()) != null) {
                    html.append(line).append("\n");
                }
                return html.toString();
            }
        } finally {
            conn.disconnect();
        }
    }

    public static void fetchSupportedVersionsAsync(Runnable onComplete) {
        new Thread(() -> {
            try {
                String html = fetchHtml("https://optifine.net/downloads");

                java.util.regex.Pattern p = java.util.regex.Pattern.compile("OptiFine_([0-9\\.]+)_");
                java.util.regex.Matcher m = p.matcher(html);
                while (m.find()) {
                    String ver = m.group(1);
                    if (ver.matches("1\\.\\d+\\.0")) {
                        ver = ver.substring(0, ver.length() - 2);
                    }
                    supportedVersions.add(ver);
                }
                if (onComplete != null) onComplete.run();
            } catch (Exception e) {
                System.err.println("Error obteniendo versiones de OptiFine: " + e.getMessage());
            }
        }, "optifine-versions-fetch").start();
    }

    public static boolean isOptifineSupported(String version) {
        if (version == null) return false;
        if (supportedVersions.isEmpty()) {
            // Fallback si la API aún no carga o falla: permitimos intentar
            return true;
        }
        return supportedVersions.contains(version);
    }

    public static void downloadOptifine(File gameDir, String version) {
        try {
            System.out.println("Buscando OptiFine para la version " + version + " en optifine.net...");

            // 1. Conectar a optifine.net y extraer la ultima version
            String downloadUrl = null;
            String bestJarName = null;
            String htmlStr = fetchHtml("https://optifine.net/downloads");

            // Adaptar regex para soportar releases estables y previews, así como "1.8.0" vs "1.21" o "26.3"
            String quotedVersion = java.util.regex.Pattern.quote(version);
            String versionRegex = version.matches("\\d+\\.\\d+") ? (quotedVersion + "(?:\\.0)?") : quotedVersion;

            java.util.regex.Pattern p = java.util.regex.Pattern.compile(
                "adloadx\\?f=((?:preview_)?OptiFine_" + versionRegex + "_[^\"'&]+\\.jar)"
            );
            java.util.regex.Matcher m = p.matcher(htmlStr);
            List<String> stableJars = new ArrayList<>();
            List<String> previewJars = new ArrayList<>();
            while (m.find()) {
                String jar = m.group(1);
                if (jar.startsWith("preview_")) {
                    if (!previewJars.contains(jar)) previewJars.add(jar);
                } else {
                    if (!stableJars.contains(jar)) stableJars.add(jar);
                }
            }

            if (stableJars.isEmpty() && previewJars.isEmpty()) {
                int htmlPreview = Math.min(htmlStr.length(), 2000);
                System.err.println("DEBUG HTML optifine.net (primeros 2000 chars):");
                System.err.println(htmlStr.substring(0, htmlPreview));
                throw new RuntimeException("No se encontro OptiFine para la version " + version + " en optifine.net. Puede que el sitio haya cambiado su estructura o que la version no exista.");
            }

            // optifine.net lista la versión más reciente primero en cada sección; priorizar estable sobre preview
            bestJarName = !stableJars.isEmpty() ? stableJars.get(0) : previewJars.get(0);

            // 2. Extraer el link directo evadiendo la publicidad de adloadx
            String adloadUrl = "https://optifine.net/adloadx?f=" + bestJarName;
            String adHtml = fetchHtml(adloadUrl);

            java.util.regex.Pattern dlPattern = java.util.regex.Pattern.compile("downloadx\\?f=[^'\"]+");
            java.util.regex.Matcher dlMatcher = dlPattern.matcher(adHtml);
            if (dlMatcher.find()) {
                downloadUrl = "https://optifine.net/" + dlMatcher.group();
            } else {
                System.err.println("DEBUG HTML adloadx:");
                System.err.println(adHtml.substring(0, Math.min(adHtml.length(), 1000)));
                throw new RuntimeException("No se encontro el enlace directo de descarga en adloadx. optifine.net puede haber cambiado su estructura.");
            }

            System.out.println("Version encontrada: " + bestJarName);

            String finalVersionId = "optifine-" + version;
            File reqDir = new File(gameDir, "versions/" + finalVersionId);
            reqDir.mkdirs();

            File optiBaseJar  = new File(reqDir, finalVersionId + ".jar");
            File optiBaseJson = new File(reqDir, finalVersionId + ".json");

            // Descargar el JAR instalador con caché por nombre exacto
            File cacheDir = new File(gameDir, "optifine-cache");
            cacheDir.mkdirs();
            File tempOptiJar = new File(cacheDir, bestJarName);
            if (!tempOptiJar.exists() || tempOptiJar.length() < 1000) {
                System.out.println("Descargando " + bestJarName + "...");
                downloadFile(downloadUrl, tempOptiJar);
            }

            String launchwrapperCoord = ensureLaunchwrapperFromOptifine(gameDir, tempOptiJar);

            // Verificar si el JSON existente es válido (con launchwrapper-of actualizado y sin OptiFineForgeTweaker)
            boolean jsonEsValido = isValidOptifineJson(optiBaseJson, launchwrapperCoord);

            // Si ya están ambos y el JSON es correcto, no hacer nada
            if (optiBaseJar.exists() && jsonEsValido) {
                System.out.println("OptiFine ya instalado para " + version + ".");
                return;
            }

            if (optiBaseJar.exists() && !jsonEsValido) {
                System.out.println("JSON de OptiFine invalido o desactualizado, regenerando...");
            }

            // 4. Calcular el nombre canónico que usa OptiFine internamente
            // Ej: "OptiFine_1.8.0_HD_U_I7.jar" o "preview_OptiFine_26.2_HD_U_K2_pre5.jar"
            String parsedName = bestJarName.replaceFirst("^preview_", "").replace("OptiFine_", "").replace(".jar", "");
            int firstUnderscore = parsedName.indexOf('_');
            String canonicalVersion = (firstUnderscore >= 0) ? parsedName.substring(0, firstUnderscore) : parsedName;
            String buildSuffix     = (firstUnderscore >= 0) ? parsedName.substring(firstUnderscore + 1) : "";
            String officialFolderName = canonicalVersion + "-OptiFine_" + buildSuffix;

            System.out.println("Carpeta oficial esperada: " + officialFolderName);

            // 5. Localizar el JAR vanilla para parcharlo
            File vanillaJar = new File(gameDir, "versions/" + version + "/" + version + ".jar");
            if (!vanillaJar.exists() && !canonicalVersion.equals(version)) {
                vanillaJar = new File(gameDir, "versions/" + canonicalVersion + "/" + canonicalVersion + ".jar");
            }

            // 6. Aplicar patches sin GUI y producir optiBaseJar
            if (!optiBaseJar.exists()) {
                if (!vanillaJar.exists()) {
                    throw new RuntimeException("No se encontro el JAR vanilla de Minecraft en: " + vanillaJar.getAbsolutePath() + ". Asegurate de que Minecraft " + version + " se descargo correctamente.");
                }
                System.out.println("Parcheando JAR vanilla con OptiFine...");
                applyOptifinePatches(tempOptiJar, vanillaJar, optiBaseJar, gameDir, officialFolderName);
            }

            // 7. Generar JSON si falta o si es inválido
            boolean jsonNeedsRegen = !isValidOptifineJson(optiBaseJson, launchwrapperCoord);
            if (jsonNeedsRegen && optiBaseJar.exists()) {
                File officialJson = new File(gameDir, "versions/" + officialFolderName + "/" + officialFolderName + ".json");
                if (officialJson.exists()) {
                    String content = Files.readString(officialJson.toPath(), StandardCharsets.UTF_8);
                    content = content.replace("\"" + officialFolderName + "\"", "\"" + finalVersionId + "\"");
                    Files.writeString(optiBaseJson.toPath(), content, StandardCharsets.UTF_8);
                    System.out.println("JSON copiado del instalador oficial.");
                } else {
                    String tweakClass = extractTweakClassFromJar(tempOptiJar);
                    if (tweakClass == null) tweakClass = "optifine.OptiFineTweaker";
                    String vanillaVer = vanillaJar.getParentFile().getName();
                    String jsonContent = buildMinimalOptifineJson(finalVersionId, vanillaVer, tweakClass, launchwrapperCoord);
                    Files.writeString(optiBaseJson.toPath(), jsonContent, StandardCharsets.UTF_8);
                    System.out.println("JSON minimo de OptiFine generado (" + launchwrapperCoord + ").");
                }
            }

        } catch (RuntimeException e) {
            // Re-lanzar excepciones que ya tienen mensajes claros
            throw e;
        } catch (Exception e) {
            System.err.println("Error instalando OptiFine:");
            e.printStackTrace();
            throw new RuntimeException("Error instalando OptiFine: " + e.getMessage(), e);
        }
    }

    /**
     * Intenta varias estrategias para parchear el JAR vanilla con OptiFine sin usar GUI.
     */
    private static void applyOptifinePatches(File optifineJar, File vanillaJar, File outputJar,
                                              File gameDir, String officialFolderName) throws Exception {
        System.setProperty("java.awt.headless", "true");

        URL jarUrl = optifineJar.toURI().toURL();
        try (URLClassLoader cl = new URLClassLoader(new URL[]{jarUrl}, OptifineManagerService.class.getClassLoader())) {

            // Estrategia 1: optifine.Patcher.process(inJar, patchJar, outJar)
            if (tryPatcherMethod(cl, "process", vanillaJar, optifineJar, outputJar)) return;

            // Estrategia 2: optifine.Patcher.patch(inJar, patchJar, outJar)
            if (tryPatcherMethod(cl, "patch", vanillaJar, optifineJar, outputJar)) return;

            // Estrategia 3 (fallback): doInstall + buscar en carpetas generadas
            System.out.println("Usando doInstall como fallback...");
            File profilesJson = new File(gameDir, "launcher_profiles.json");
            if (!profilesJson.exists()) {
                Files.write(profilesJson.toPath(), "{ \"profiles\": {} }".getBytes());
            }
            Class<?> installerClass = cl.loadClass("optifine.Installer");
            Method doInstall = installerClass.getMethod("doInstall", File.class);
            try {
                doInstall.invoke(null, gameDir);
            } catch (Exception e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                String cn = cause.getClass().getName();
                boolean isHeadless = cn.contains("Headless") || cause instanceof java.awt.HeadlessException;
                if (!isHeadless) throw e;
                System.out.println("Popup suprimido (headless mode OK).");
            }

            // Buscar el JAR producido por doInstall en la carpeta oficial
            File installedJar = new File(gameDir, "versions/" + officialFolderName + "/" + officialFolderName + ".jar");
            if (installedJar.exists() && installedJar.length() > 1_000_000) {
                Files.copy(installedJar.toPath(), outputJar.toPath(), StandardCopyOption.REPLACE_EXISTING);
                System.out.println("JAR copiado desde: " + installedJar.getName());
                return;
            }

            // Buscar cualquier carpeta con OptiFine recién creada
            File versionsDir = new File(gameDir, "versions");
            File[] versionDirs = versionsDir.listFiles(File::isDirectory);
            if (versionDirs != null) {
                for (File vd : versionDirs) {
                    if (vd.getName().contains("OptiFine")) {
                        File candidate = new File(vd, vd.getName() + ".jar");
                        if (candidate.exists() && candidate.length() > 1_000_000) {
                            Files.copy(candidate.toPath(), outputJar.toPath(), StandardCopyOption.REPLACE_EXISTING);
                            System.out.println("JAR encontrado y copiado desde: " + candidate.getAbsolutePath());
                            return;
                        }
                    }
                }
            }

            System.err.println("No se pudo generar el JAR de OptiFine con ninguna estrategia.");
        }
    }

    private static boolean tryPatcherMethod(URLClassLoader cl, String methodName,
                                             File vanillaJar, File optifineJar, File outputJar) {
        try {
            Class<?> patcherClass = cl.loadClass("optifine.Patcher");
            Method patchMethod = patcherClass.getMethod(methodName, File.class, File.class, File.class);
            System.out.println("Usando optifine.Patcher." + methodName + "()...");
            patchMethod.invoke(null, vanillaJar, optifineJar, outputJar);
            if (outputJar.exists() && outputJar.length() > 1_000_000) {
                System.out.println("Patch exitoso con Patcher." + methodName + "().");
                return true;
            }
        } catch (NoSuchMethodException ignored) {
        } catch (Exception e) {
            System.err.println("Error en Patcher." + methodName + "(): " + e.getMessage());
        }
        return false;
    }

    private static String extractTweakClassFromJar(File optifineJar) {
        try (ZipFile zip = new ZipFile(optifineJar)) {
            ZipEntry manifest = zip.getEntry("META-INF/MANIFEST.MF");
            if (manifest != null) {
                try (InputStream is = zip.getInputStream(manifest)) {
                    String content = new String(is.readAllBytes());
                    for (String line : content.split("\n")) {
                        if (line.startsWith("TweakClass:")) {
                            String tc = line.substring("TweakClass:".length()).trim();
                            // Para instancias vanilla (sin Forge) siempre usar OptiFineTweaker
                            // OptiFineForgeTweaker requiere Forge en el classpath y crashea sin el
                            if (tc.contains("Forge")) {
                                return "optifine.OptiFineTweaker";
                            }
                            return tc;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String ensureLaunchwrapperFromOptifine(File gameDir, File optifineJar) throws Exception {
        try (ZipFile zip = new ZipFile(optifineJar)) {
            ZipEntry verEntry = zip.getEntry("launchwrapper-of.txt");
            if (verEntry != null) {
                String ofVer;
                try (InputStream is = zip.getInputStream(verEntry)) {
                    ofVer = new String(is.readAllBytes(), StandardCharsets.UTF_8).trim();
                }
                if (!ofVer.isEmpty()) {
                    String jarEntryName = "launchwrapper-of-" + ofVer + ".jar";
                    ZipEntry jarEntry = zip.getEntry(jarEntryName);
                    if (jarEntry != null) {
                        File lwDir = new File(gameDir, "libraries/optifine/launchwrapper-of/" + ofVer);
                        lwDir.mkdirs();
                        File lwJar = new File(lwDir, jarEntryName);
                        if (!lwJar.exists() || lwJar.length() < 1000) {
                            try (InputStream is = zip.getInputStream(jarEntry)) {
                                Files.copy(is, lwJar.toPath(), StandardCopyOption.REPLACE_EXISTING);
                            }
                            System.out.println("Extraído " + jarEntryName + " desde el instalador de OptiFine.");
                        }
                        return "optifine:launchwrapper-of:" + ofVer;
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("Advertencia extrayendo launchwrapper-of: " + e.getMessage());
        }

        // Fallback legado para versiones antiguas sin launchwrapper-of
        File lwDir = new File(gameDir, "libraries/net/minecraft/launchwrapper/1.12");
        lwDir.mkdirs();
        File lwJar = new File(lwDir, "launchwrapper-1.12.jar");
        if (!lwJar.exists() || lwJar.length() < 1000) {
            System.out.println("Descargando launchwrapper-1.12.jar (fallback OptiFine)...");
            downloadFile("https://libraries.minecraft.net/net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar", lwJar);
        }
        return "net.minecraft:launchwrapper:1.12";
    }

    private static String buildMinimalOptifineJson(String versionId, String vanillaVersion, String tweakClass, String launchwrapperCoord) {
        return "{\n" +
               "  \"id\": \"" + versionId + "\",\n" +
               "  \"inheritsFrom\": \"" + vanillaVersion + "\",\n" +
               "  \"releaseTime\": \"2013-01-01T00:00:00+00:00\",\n" +
               "  \"time\": \"2013-01-01T00:00:00+00:00\",\n" +
               "  \"type\": \"release\",\n" +
               "  \"minecraftArguments\": \"--username ${auth_player_name} --version ${version_name} --gameDir ${game_directory} --assetsDir ${assets_root} --assetIndex ${assets_index_name} --uuid ${auth_uuid} --accessToken ${auth_access_token} --userType ${user_type} --tweakClass " + tweakClass + "\",\n" +
               "  \"mainClass\": \"net.minecraft.launchwrapper.Launch\",\n" +
               "  \"libraries\": [\n" +
               "    {\"name\": \"" + launchwrapperCoord + "\"}\n" +
               "  ]\n" +
               "}\n";
    }

    private static boolean isValidOptifineJson(File optiBaseJson, String expectedLaunchwrapperCoord) {
        if (optiBaseJson == null || !optiBaseJson.exists()) return false;
        try {
            String existingJson = Files.readString(optiBaseJson.toPath(), StandardCharsets.UTF_8);
            if (existingJson.contains("OptiFineForgeTweaker")) return false;
            JsonObject obj = JsonParser.parseString(existingJson).getAsJsonObject();
            if (!obj.has("mainClass")) return false;
            String mainClass = obj.get("mainClass").getAsString();
            if ("net.minecraft.launchwrapper.Launch".equals(mainClass) && !existingJson.contains(expectedLaunchwrapperCoord)) {
                return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void downloadFile(String urlStr, File target) throws Exception {
        MojangDownloader.downloadFileVerified(urlStr, target, null);
    }
}

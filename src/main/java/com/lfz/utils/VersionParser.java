package com.lfz.utils;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

public class VersionParser {

    /**
     * Devuelve la clave de sistema operativo usada por Mojang/PrismLauncher
     * ("windows", "osx", "linux").
     */
    public static String getCurrentOsName() {
        String osName = System.getProperty("os.name", "").toLowerCase();
        if (osName.contains("win"))
            return "windows";
        if (osName.contains("mac"))
            return "osx";
        return "linux";
    }

    /**
     * Devuelve la clave de nativo esperada en classifiers según SO y arquitectura.
     */
    public static String getCurrentNativeKey(JsonObject classifiers) {
        String osKey = getCurrentOsName();
        String arch = System.getProperty("os.arch", "").toLowerCase();
        if (arch.contains("aarch64") || arch.contains("arm64")) {
            String armKey = "natives-" + osKey + "-arm64";
            if (classifiers != null && classifiers.has(armKey)) {
                return armKey;
            }
        }
        return "natives-" + osKey;
    }

    /**
     * Evalúa las reglas ("rules") de una librería para el sistema operativo y
     * arquitectura actuales.
     */
    public static boolean isLibraryAllowed(JsonObject lib) {
        if (lib == null || !lib.has("rules") || !lib.get("rules").isJsonArray()) {
            return true;
        }
        JsonArray rules = lib.getAsJsonArray("rules");
        boolean allowed = false;
        String currentOs = getCurrentOsName();
        String rawArch = System.getProperty("os.arch", "").toLowerCase();
        boolean is64Bit = rawArch.contains("64");
        boolean isArm64 = rawArch.contains("aarch64") || rawArch.contains("arm64");

        for (JsonElement ruleEl : rules) {
            if (!ruleEl.isJsonObject())
                continue;
            JsonObject rule = ruleEl.getAsJsonObject();
            String action = rule.has("action") ? rule.get("action").getAsString() : "";

            boolean matches = true;
            if (rule.has("features") && rule.get("features").isJsonObject()) {
                matches = false;
            }
            if (matches && rule.has("os") && rule.get("os").isJsonObject()) {
                JsonObject os = rule.getAsJsonObject("os");
                if (os.has("name")) {
                    String targetOs = os.get("name").getAsString();
                    if (!currentOs.equalsIgnoreCase(targetOs)) {
                        matches = false;
                    }
                }
                if (matches && os.has("arch")) {
                    String targetArch = os.get("arch").getAsString().toLowerCase();
                    if (targetArch.equals("x86") && is64Bit) {
                        matches = false;
                    } else if ((targetArch.equals("arm64") || targetArch.equals("aarch64")) && !isArm64) {
                        matches = false;
                    } else if ((targetArch.equals("x86_64") || targetArch.equals("x64")) && (!is64Bit || isArm64)) {
                        matches = false;
                    }
                }
            }
            if (matches) {
                allowed = "allow".equalsIgnoreCase(action);
            }
        }
        return allowed;
    }

    /**
     * Extrae el ID del assetIndex (ej: "1.20", "1.19", "1.16", "5", etc) desde el
     * version.json.
     */
    public static String getAssetIndexId(File gameDir, String version) {
        try {
            File jsonFile = new File(gameDir, "versions/" + version + "/" + version + ".json");
            if (!jsonFile.exists())
                return "legacy";
            try (Reader reader = Files.newBufferedReader(jsonFile.toPath(), StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                if (root.has("assetIndex")) {
                    return root.getAsJsonObject("assetIndex").get("id").getAsString();
                } else if (root.has("assets")) {
                    return root.get("assets").getAsString();
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return "legacy";
    }

    /**
     * Lee el archivo .json de la versión y extrae la ruta de todas las librerías
     * necesarias.
     */
    public static List<String> getLibraries(File gameDir, String version) throws Exception {
        List<String> libPaths = new ArrayList<>();
        File jsonFile = new File(gameDir, "versions/" + version + "/" + version + ".json");

        if (!jsonFile.exists()) {
            throw new Exception("No se encontró: " + jsonFile.getAbsolutePath()
                    + "\n(Pista: ¡Copia la carpeta 'versions' y 'libraries' de tu '.minecraft' a tu nueva carpeta '.lfzlauncher' para probar!)");
        }

        JsonObject root;
        try (Reader reader = Files.newBufferedReader(jsonFile.toPath(), StandardCharsets.UTF_8)) {
            root = JsonParser.parseReader(reader).getAsJsonObject();
        }

        if (root.has("libraries")) {
            JsonArray libraries = root.getAsJsonArray("libraries");
            for (JsonElement libElement : libraries) {
                JsonObject lib = libElement.getAsJsonObject();
                if (!isLibraryAllowed(lib)) {
                    continue;
                }

                String relativePath = null;

                // 1. Obtener de Downloads -> Artifact
                if (lib.has("downloads") && lib.getAsJsonObject("downloads").has("artifact")) {
                    JsonObject artifact = lib.getAsJsonObject("downloads").getAsJsonObject("artifact");
                    if (artifact.has("path")) {
                        relativePath = artifact.get("path").getAsString();
                    }
                }

                // 2. Si no lo encontramos en path o no existe, derivarlo del "name"
                if (relativePath == null && lib.has("name")) {
                    String[] parts = lib.get("name").getAsString().split(":");
                    if (parts.length >= 3) {
                        String pkg = parts[0].replace('.', '/');
                        String name = parts[1];
                        String ver = parts[2];
                        if (parts.length >= 4) {
                            relativePath = pkg + "/" + name + "/" + ver + "/" + name + "-" + ver + "-" + parts[3]
                                    + ".jar";
                        } else {
                            relativePath = pkg + "/" + name + "/" + ver + "/" + name + "-" + ver + ".jar";
                        }
                    }
                }

                if (relativePath != null) {
                    File absoluteLibPath = new File(gameDir, "libraries/" + relativePath);
                    libPaths.add(absoluteLibPath.getAbsolutePath());
                }

                // 3. LWJGL 3 (Minecraft 1.19+): Los nativos vienen en JARs separados
                if (lib.has("downloads")) {
                    JsonObject downloads = lib.getAsJsonObject("downloads");
                    if (downloads.has("classifiers")) {
                        JsonObject classifiers = downloads.getAsJsonObject("classifiers");
                        String nativeKey = getCurrentNativeKey(classifiers);
                        if (classifiers.has(nativeKey)) {
                            JsonObject nativeArtifact = classifiers.getAsJsonObject(nativeKey);
                            String nativePath = null;
                            if (nativeArtifact.has("path")) {
                                nativePath = nativeArtifact.get("path").getAsString();
                            } else if (lib.has("name")) {
                                String[] parts = lib.get("name").getAsString().split(":");
                                if (parts.length >= 3) {
                                    String pkg = parts[0].replace('.', '/');
                                    String name = parts[1];
                                    String ver = parts[2];
                                    nativePath = pkg + "/" + name + "/" + ver + "/" + name + "-" + ver + "-" + nativeKey
                                            + ".jar";
                                }
                            }
                            if (nativePath != null) {
                                File nativeJar = new File(gameDir, "libraries/" + nativePath);
                                if (nativeJar.exists()) {
                                    libPaths.add(nativeJar.getAbsolutePath());
                                }
                            }
                        }
                    }
                }
            }
        }

        File clientJar = new File(gameDir, "versions/" + version + "/" + version + ".jar");
        if (!clientJar.exists()) {
            System.err.println("¡ALERTA!: Faltó copiar el archivo principal del juego: " + clientJar.getAbsolutePath());
        }
        libPaths.add(clientJar.getAbsolutePath());

        return libPaths;
    }

    /**
     * Extrae el MainClass (la clase de arranque).
     */
    public static String getMainClass(File gameDir, String version) throws Exception {
        File jsonFile = new File(gameDir, "versions/" + version + "/" + version + ".json");
        if (!jsonFile.exists())
            return "net.minecraft.client.main.Main";

        try (Reader reader = Files.newBufferedReader(jsonFile.toPath(), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            if (root.has("mainClass")) {
                return root.get("mainClass").getAsString();
            }
        }
        return "net.minecraft.client.main.Main";
    }

    /**
     * Extrae el tweakClass desde minecraftArguments del JSON de OptiFine.
     * El instalador de OptiFine escribe: --tweakClass optifine.OptiFineTweaker al
     * final de minecraftArguments.
     */
    public static String getTweakClass(File gameDir, String version) {
        try {
            File jsonFile = new File(gameDir, "versions/" + version + "/" + version + ".json");
            if (!jsonFile.exists())
                return null;

            try (Reader reader = Files.newBufferedReader(jsonFile.toPath(), StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                if (root.has("minecraftArguments")) {
                    String args = root.get("minecraftArguments").getAsString();
                    String[] parts = args.split(" ");
                    for (int i = 0; i < parts.length - 1; i++) {
                        if ("--tweakClass".equals(parts[i])) {
                            return parts[i + 1];
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("Error leyendo tweakClass: " + e.getMessage());
        }
        return null;
    }

    /**
     * Extrae argumentos adicionales del JSON (como los usados por Forge/NeoForge).
     * Omite los argumentos estándar (username, version, gameDir, etc) que el
     * launcher ya inyecta.
     */
    public static List<String> getExtraArgs(File gameDir, String version) {
        List<String> args = new ArrayList<>();
        try {
            File jsonFile = new File(gameDir, "versions/" + version + "/" + version + ".json");
            if (!jsonFile.exists())
                return args;

            JsonObject root;
            try (Reader reader = Files.newBufferedReader(jsonFile.toPath(), StandardCharsets.UTF_8)) {
                root = JsonParser.parseReader(reader).getAsJsonObject();
            }

            if (root.has("minecraftArguments")) {
                String argString = root.get("minecraftArguments").getAsString();
                String[] parts = argString.split(" ");
                for (int i = 0; i < parts.length; i++) {
                    String part = parts[i];
                    if (part.startsWith("--fml.") || part.equals("--launchTarget")) {
                        args.add(part);
                        if (i + 1 < parts.length && !parts[i + 1].startsWith("--")) {
                            args.add(parts[i + 1]);
                            i++;
                        }
                    }
                }
            } else if (root.has("arguments")) {
                JsonObject arguments = root.getAsJsonObject("arguments");
                if (arguments.has("game")) {
                    JsonArray gameArgs = arguments.getAsJsonArray("game");
                    for (int i = 0; i < gameArgs.size(); i++) {
                        JsonElement el = gameArgs.get(i);
                        if (el.isJsonPrimitive()) {
                            String arg = el.getAsString();
                            if (arg.startsWith("--fml.") || arg.equals("--launchTarget")) {
                                args.add(arg);
                                if (i + 1 < gameArgs.size() && gameArgs.get(i + 1).isJsonPrimitive()
                                        && !gameArgs.get(i + 1).getAsString().startsWith("--")) {
                                    args.add(gameArgs.get(i + 1).getAsString());
                                    i++;
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("Error obteniendo extra args: " + e.getMessage());
        }
        return args;
    }
}

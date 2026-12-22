package com.lfz.utils;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

public class VersionParser {

    /**
     * Extrae el ID del assetIndex (ej: "1.20", "1.19", "1.16", "5", etc) desde el version.json.
     */
    public static String getAssetIndexId(File gameDir, String version) {
        try {
            File jsonFile = new File(gameDir, "versions/" + version + "/" + version + ".json");
            if (!jsonFile.exists()) return "legacy";
            FileReader reader = new FileReader(jsonFile);
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            reader.close();
            if (root.has("assetIndex")) {
                return root.getAsJsonObject("assetIndex").get("id").getAsString();
            } else if (root.has("assets")) {
                return root.get("assets").getAsString();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return "legacy";
    }

    /**
     * Lee el archivo .json de la versión y extrae la ruta de todas las librerías necesarias.
     */
    public static List<String> getLibraries(File gameDir, String version) throws Exception {
        List<String> libPaths = new ArrayList<>();
        File jsonFile = new File(gameDir, "versions/" + version + "/" + version + ".json");
        
        // Si no existe, lanzamos una alerta amigable
        if (!jsonFile.exists()) {
            throw new Exception("No se encontró: " + jsonFile.getAbsolutePath() + "\n(Pista: ¡Copia la carpeta 'versions' y 'libraries' de tu '.minecraft' a tu nueva carpeta '.lfzlauncher' para probar!)");
        }

        FileReader reader = new FileReader(jsonFile);
        JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
        
        // Leer el array de "libraries" típico de Mojang
        if (root.has("libraries")) {
            JsonArray libraries = root.getAsJsonArray("libraries");
            for (JsonElement libElement : libraries) {
                JsonObject lib = libElement.getAsJsonObject();
                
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
                            relativePath = pkg + "/" + name + "/" + ver + "/" + name + "-" + ver + "-" + parts[3] + ".jar";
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
                //    (ej: lwjgl-3.4.1-natives-windows.jar) listados bajo "classifiers".
                //    Deben estar en el classpath para que Class.forName los encuentre.
                if (lib.has("downloads")) {
                    JsonObject downloads = lib.getAsJsonObject("downloads");
                    if (downloads.has("classifiers")) {
                        JsonObject classifiers = downloads.getAsJsonObject("classifiers");
                        // Seleccionar la clave de nativo correcta según el SO
                        String osName = System.getProperty("os.name", "").toLowerCase();
                        String nativeKey;
                        if (osName.contains("win")) {
                            nativeKey = "natives-windows";
                        } else if (osName.contains("mac")) {
                            nativeKey = "natives-osx";
                        } else {
                            nativeKey = "natives-linux";
                        }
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
                                    nativePath = pkg + "/" + name + "/" + ver + "/" + name + "-" + ver + "-" + nativeKey + ".jar";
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
        
        // NOTA: NO incluir "mavenFiles" en el classpath de runtime.
        // Los mavenFiles (binarypatcher, installertools, srgutils, etc.) son herramientas
        // usadas SOLO durante la instalación de Forge (ejecutada por ForgeWrapper).
        // Incluirlos causa conflictos de módulos Java en el sistema de módulos de Forge 1.20+.

        // Siempre hay que añadir el .jar principal del juego al final del classpath
        // Corrección: El path correcto en la instalación oficial es versions/<version>/<version>.jar
        File clientJar = new File(gameDir, "versions/" + version + "/" + version + ".jar");
        
        // Verificamos si este archivo principal no existe físicamente para alertar en consola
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
        if (!jsonFile.exists()) return "net.minecraft.client.main.Main";
        
        FileReader reader = new FileReader(jsonFile);
        JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
        
        if (root.has("mainClass")) {
            return root.get("mainClass").getAsString();
        }
        return "net.minecraft.client.main.Main";
    }

    /**
     * Extrae el tweakClass desde minecraftArguments del JSON de OptiFine.
     * El instalador de OptiFine escribe: --tweakClass optifine.OptiFineTweaker al final de minecraftArguments.
     */
    public static String getTweakClass(File gameDir, String version) {
        try {
            File jsonFile = new File(gameDir, "versions/" + version + "/" + version + ".json");
            if (!jsonFile.exists()) return null;
            
            FileReader reader = new FileReader(jsonFile);
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            reader.close();
            
            if (root.has("minecraftArguments")) {
                String args = root.get("minecraftArguments").getAsString();
                // Buscar --tweakClass <valor>
                String[] parts = args.split(" ");
                for (int i = 0; i < parts.length - 1; i++) {
                    if ("--tweakClass".equals(parts[i])) {
                        return parts[i + 1];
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
     * Omite los argumentos estándar (username, version, gameDir, etc) que el launcher ya inyecta.
     */
    public static List<String> getExtraArgs(File gameDir, String version) {
        List<String> args = new ArrayList<>();
        try {
            File jsonFile = new File(gameDir, "versions/" + version + "/" + version + ".json");
            if (!jsonFile.exists()) return args;
            
            FileReader reader = new FileReader(jsonFile);
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            reader.close();
            
            if (root.has("minecraftArguments")) {
                String argString = root.get("minecraftArguments").getAsString();
                String[] parts = argString.split(" ");
                for (int i = 0; i < parts.length; i++) {
                    String part = parts[i];
                    // Si es un argumento que nosotros ya añadimos, o un placeholder, lo saltamos.
                    // Forge custom args usually start with --fml. or --launchTarget
                    if (part.startsWith("--fml.") || part.equals("--launchTarget")) {
                        args.add(part);
                        // Añadimos el valor del argumento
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
                                // Verificar si el siguiente es su valor
                                if (i + 1 < gameArgs.size() && gameArgs.get(i + 1).isJsonPrimitive() && !gameArgs.get(i + 1).getAsString().startsWith("--")) {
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
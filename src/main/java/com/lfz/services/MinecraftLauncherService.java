package com.lfz.services;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import com.lfz.utils.VersionParser;
import com.lfz.models.Instance;

public class MinecraftLauncherService {

    public static void launchMinecraft(File gameDir, String username, Instance instance, Runnable onGameStarted) {
        String version = instance.getVersion();
        System.out.println("Iniciando preparacion para lanzar " + instance.getName() + " (" + instance.getType() + ") - v" + version);
        
        try {
            // Siempre necesitamos la base vanilla de Mojang
            MojangDownloader.downloadGame(gameDir, version);
            
            // Si es Fabric, bajamos el profile.json
            String finalVersionId = version; // Usado para carpetas 'versions/X'
            if ("FABRIC".equals(instance.getType())) {
                finalVersionId = "fabric-" + version;
                File reqDir = new File(gameDir, "versions/" + finalVersionId);
                reqDir.mkdirs();
                File fjson = new File(reqDir, finalVersionId + ".json");
                if (!fjson.exists()) {
                    System.out.println("Bajando profile de Fabric...");
                    String url = FabricDownloader.getFabricProfileUrl(version);
                    try (InputStream in = new URL(url).openStream()) {
                        Files.copy(in, fjson.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    }
                }

                // Fabric necesita que el JAR vanilla exista como 'fabric-VERSION.jar' en su carpeta.
                // De lo contrario el classpath apunta a un archivo inexistente y crashea.
                File vanillaJar = new File(gameDir, "versions/" + version + "/" + version + ".jar");
                File fabricJar  = new File(reqDir, finalVersionId + ".jar");
                if (vanillaJar.exists() && !fabricJar.exists()) {
                    System.out.println("Copiando JAR vanilla como base de Fabric...");
                    Files.copy(vanillaJar.toPath(), fabricJar.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                
                // Tambien descargar las libs de fabric
                FabricLibDownloader.download(gameDir, finalVersionId);
            }

            File instanceDir = new File(gameDir, "instances/" + instance.getName().replaceAll("[^a-zA-Z0-9_-]", "_"));
            if (!instanceDir.exists()) instanceDir.mkdirs();

            List<String> command = new ArrayList<>();
            String reqJava = JavaManagerService.getRequiredJavaVersion(version);
            File javaExe = JavaManagerService.getLocalJavaExecutable(reqJava);
            command.add(javaExe != null ? javaExe.getAbsolutePath() : "java");
            command.add("-Xmx" + instance.getRam());

            // LWJGL 3 (Minecraft 1.19+) usa acceso nativo restringido en Java 17+.
            // Sin este flag, Java 25 bloquea la carga de .dll/.so y crashea con NoClassDefFoundError.
            if (!"8".equals(reqJava)) {
                command.add("--enable-native-access=ALL-UNNAMED");
            } else {
                // FIX DPI scaling para versiones antiguas con LWJGL 2 (ej: 1.8.9).
                // En Windows 10/11 con escala >100%, el renderizado se queda en la esquina.
                // Desactivar la escala DPI de Java2D fuerza al proceso a usar el DPI real.
                command.add("-Dsun.java2d.dpiaware=false");
            }

            // Nativos: tanto java.library.path como org.lwjgl.librarypath son necesarios
            // porque LWJGL 3 consulta su propia propiedad primero.
            File nativesDir = new File(gameDir, "versions/" + version + "/natives");
            if (!nativesDir.exists()) nativesDir.mkdirs();
            command.add("-Djava.library.path=" + nativesDir.getAbsolutePath());
            command.add("-Dorg.lwjgl.librarypath=" + nativesDir.getAbsolutePath());
            
            command.add("-cp");
            
            // Construir classpath. Si es Fabric, eliminamos duplicados como diferentes versiones de ASM.
            // IMPORTANTE: Los JARs nativos de LWJGL (ej: lwjgl-glfw-3.4.1-natives-windows.jar)
            // NO deben deduplicarse contra su JAR principal (lwjgl-glfw-3.4.1.jar) porque
            // ambos son necesarios y viven en la misma carpeta de versión.
            java.util.Map<String, String> unicas = new java.util.LinkedHashMap<>();
            java.util.function.Consumer<String> addUniqueLib = (pathStr) -> {
                File f = new File(pathStr);
                String absolutePath = f.getAbsolutePath();
                String fileName = f.getName().toLowerCase();

                // Los JARs nativos (classifier) siempre obtienen su propia clave.
                // Los JARs regulares se deduplicarán por directorio de artefacto para
                // evitar conflictos de versión entre Vanilla y Fabric.
                boolean esNativo = fileName.contains("-natives-");
                if (!esNativo && absolutePath.contains(File.separator + "libraries" + File.separator)) {
                    File versionDir = f.getParentFile();
                    if (versionDir != null && versionDir.getParentFile() != null) {
                        File artifactDir = versionDir.getParentFile();
                        unicas.put(artifactDir.getAbsolutePath(), absolutePath);
                        return;
                    }
                }
                // Nativos y JARs fuera de libraries → clave única = ruta completa
                unicas.put(absolutePath, absolutePath);
            };


            List<String> libVanilla = VersionParser.getLibraries(gameDir, version);
            for(String vLib : libVanilla) addUniqueLib.accept(vLib);
            
            if ("FABRIC".equals(instance.getType())) {
                List<String> libFabric = VersionParser.getLibraries(gameDir, finalVersionId);
                for(String fLib : libFabric) addUniqueLib.accept(fLib);
            }
            
            String classPathUnido = String.join(File.pathSeparator, unicas.values());
            command.add(classPathUnido);

            // IMPORTANTE para LWJGL 2 (Legacy 1.8.9 y menores): Extraer las .dll de los JARs de natives
            if (minorVersion(version) <= 12) { // Versiones antiguas usan LWJGL 2, donde la extracción física es OBLIGATORIA
                System.out.println("Extrayendo binarios nativos para LWJGL 2...");
                for (String jarPath : unicas.values()) {
                    if (jarPath.contains("natives") || jarPath.contains("legacyfabric")) {
                        extractNativeLibraries(new File(jarPath), nativesDir);
                    }
                }
            }
            
            // Clase principal
            if ("FABRIC".equals(instance.getType())) {
                command.add(VersionParser.getMainClass(gameDir, finalVersionId));
            } else {
                command.add(VersionParser.getMainClass(gameDir, version));
            }
            
            command.add("--username");
            command.add(username != null && !username.isEmpty() ? username : "PlayerLFZ");
            command.add("--version");
            command.add(instance.getName());
            command.add("--gameDir");
            command.add(instanceDir.getAbsolutePath());
            command.add("--assetsDir");
            command.add(new File(gameDir, "assets").getAbsolutePath());
            command.add("--assetIndex");
            command.add(VersionParser.getAssetIndexId(gameDir, version));
            if (com.lfz.MainController.currentSession != null) {
                com.lfz.services.MicrosoftAuthService.MinecraftSession session = com.lfz.MainController.currentSession;
                command.add("--uuid");
                command.add(session.uuid);
                command.add("--accessToken");
                command.add(session.accessToken);
                command.add("--userType");
                command.add("msa");
            } else {
                command.add("--uuid");
                command.add("00000000-0000-0000-0000-000000000000");
                command.add("--accessToken");
                command.add("0");
            }
            // Requerido por versiones antiguas (1.7 - 1.12)
            command.add("--userProperties");
            command.add("{}");
            
            // Resolución por defecto para evitar ventana en miniatura o texturas rotas
            command.add("--width");
            command.add("854");
            command.add("--height");
            command.add("480");

            ProcessBuilder pb = new ProcessBuilder(command);
            pb.directory(instanceDir); 
            pb.redirectErrorStream(true);

            // Aplicar preferencia de GPU (usa tarjeta dedicada si el usuario lo activó)
            LauncherSettings.applyGpuPreferenceToProcess(pb);

            System.out.println("!Ejecutando proceso!");
            Process process = pb.start();
            
            // Watchdog para ocultar el launcher después de un tiempo máximo si no detectamos los logs
            int minor = minorVersion(version);
            int maxDelay = (minor >= 13 || minor == 99) ? 12000 : 5000; 
            boolean[] started = {false};
            
            new Thread(() -> {
                try { Thread.sleep(maxDelay); } catch(Exception e){}
                if (!started[0] && onGameStarted != null) {
                    started[0] = true;
                    onGameStarted.run();
                }
            }).start();
            
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                System.out.println("[Minecraft] " + line);
                
                // Detectar si el juego ya inicializó su ventana o librerías principales
                if (!started[0] && onGameStarted != null) {
                    String lower = line.toLowerCase();
                    if (lower.contains("lwjgl") || lower.contains("openal") || lower.contains("sound engine") 
                        || lower.contains("backend library") || lower.contains("setting user")) {
                        started[0] = true;
                        onGameStarted.run();
                    }
                }
            }
            
            System.out.println("Cerrado con codigo: " + process.waitFor());

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static int minorVersion(String version) {
        try {
            String[] parts = version.split("\\.");
            if (parts.length > 1) {
                return Integer.parseInt(parts[1]);
            }
        } catch (Exception e) {}
        return 99; // Assume modern if parse fails
    }

    private static void extractNativeLibraries(File jarFile, File nativesDir) {
        if (!jarFile.exists()) return;
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(jarFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                if (!entry.isDirectory() && (name.endsWith(".dll") || name.endsWith(".so") || name.endsWith(".dylib") || name.endsWith(".jnilib"))) {
                    File outFile = new File(nativesDir, name.substring(name.lastIndexOf('/') + 1)); // Flatten structure
                    if (!outFile.exists()) {
                        try (FileOutputStream fos = new FileOutputStream(outFile)) {
                            byte[] buffer = new byte[1024];
                            int len;
                            while ((len = zis.read(buffer)) > 0) {
                                fos.write(buffer, 0, len);
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("Error extrayendo nativos de " + jarFile.getName() + ": " + e.getMessage());
        }
    }
}

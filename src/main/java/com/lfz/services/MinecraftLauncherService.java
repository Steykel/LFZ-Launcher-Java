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
                    } catch (Exception e) {
                        throw new RuntimeException("No se encontro un perfil de Fabric para la version " + version + ". Verifica que la version escrita exista y este soportada por Fabric.");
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
            } else if ("OPTIFINE".equals(instance.getType())) {
                finalVersionId = "optifine-" + version;
                OptifineManagerService.downloadOptifine(gameDir, version);
            } else if ("FORGE".equals(instance.getType())) {
                finalVersionId = "forge-" + version;
                ForgeManagerService.downloadForge(gameDir, version, false);
            } else if ("NEOFORGE".equals(instance.getType())) {
                finalVersionId = "neoforge-" + version;
                ForgeManagerService.downloadForge(gameDir, version, true);
            }

            File instanceDir = new File(gameDir, "instances/" + instance.getName().replaceAll("[^a-zA-Z0-9_-]", "_"));
            if (!instanceDir.exists()) instanceDir.mkdirs();

            List<String> command = new ArrayList<>();
            String reqJava = JavaManagerService.getRequiredJavaVersion(version);
            File javaExe = JavaManagerService.getLocalJavaExecutable(reqJava);
            command.add(javaExe != null ? javaExe.getAbsolutePath() : "java");
            command.add("-Xmx" + instance.getRam());
            command.add("-Xms" + instance.getRam()); // Recomendado para evitar tirones al asignar memoria
            
            // Argumentos de optimización de Java (JVM) recomendados por la comunidad
            command.add("-XX:+UnlockExperimentalVMOptions");
            command.add("-XX:+UseG1GC");
            command.add("-XX:G1NewSizePercent=20");
            command.add("-XX:G1ReservePercent=20");
            command.add("-XX:MaxGCPauseMillis=50");
            command.add("-XX:G1HeapRegionSize=32M");
            
            // Fix de PolyMC/Mojang para drivers antiguos de Intel en Windows
            command.add("-XX:HeapDumpPath=MojangTricksIntelDriversForPerformance_javaw.exe_minecraft.exe.heapdump");

            // Fix crítico para LWJGL 2 (Minecraft 1.8) en drivers Intel HD/UHD modernos (Evita error 1282 al cambiar VSync)
            command.add("-Dorg.lwjgl.util.NoChecks=true");

            // LWJGL 3 (Minecraft 1.19+) usa acceso nativo restringido en Java 17+.
            // Sin este flag, Java 25 bloquea la carga de .dll/.so y crashea con NoClassDefFoundError.
            if (!"8".equals(reqJava)) {
                command.add("--enable-native-access=ALL-UNNAMED");
            }

            // ForgeWrapper necesita saber la ruta del instalador de Forge, el universal y el JAR de Minecraft.
            // Estas propiedades JVM son leídas por io.github.zekerzhayard.forgewrapper.installer.Main
            if ("FORGE".equals(instance.getType()) || "NEOFORGE".equals(instance.getType())) {
                boolean isNeo = "NEOFORGE".equals(instance.getType());
                java.util.Map<String, String> forgeProps = ForgeManagerService.getForgeJvmProperties(gameDir, version, isNeo);
                for (java.util.Map.Entry<String, String> entry : forgeProps.entrySet()) {
                    command.add("-D" + entry.getKey() + "=" + entry.getValue());
                    System.out.println("  [ForgeWrapper] -D" + entry.getKey() + "=" + entry.getValue());
                }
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
            
            if ("FABRIC".equals(instance.getType()) || "OPTIFINE".equals(instance.getType()) || "FORGE".equals(instance.getType()) || "NEOFORGE".equals(instance.getType())) {
                List<String> extraLibs = VersionParser.getLibraries(gameDir, finalVersionId);
                String moddedClientJar = new File(gameDir, "versions/" + finalVersionId + "/" + finalVersionId + ".jar").getAbsolutePath();
                for(String eLib : extraLibs) {
                    if (eLib.equals(moddedClientJar) && ("FORGE".equals(instance.getType()) || "NEOFORGE".equals(instance.getType()))) {
                        // Skip the dummy client jar for Forge/NeoForge. Adding it causes 
                        // Java's automatic module system to derive a module name (e.g. 'neoforge') 
                        // from the jar's filename, conflicting with the real module!
                        continue;
                    }
                    addUniqueLib.accept(eLib);
                }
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
            if (!"VANILLA".equals(instance.getType())) {
                command.add(VersionParser.getMainClass(gameDir, finalVersionId));
            } else {
                command.add(VersionParser.getMainClass(gameDir, version));
            }
            
            // OptiFine requiere --tweakClass extraido del JSON del instalador
            if ("OPTIFINE".equals(instance.getType())) {
                String tweakClass = VersionParser.getTweakClass(gameDir, finalVersionId);
                if (tweakClass != null && !tweakClass.isEmpty()) {
                    command.add("--tweakClass");
                    command.add(tweakClass);
                    System.out.println("TweakClass: " + tweakClass);
                }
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

            if (minorVersion(version) >= 19) {
                // Windows a veces arroja GL_INVALID_OPERATION con VSync
                // Ya no inyectamos --quickPlaySingleplayer porque crashea el parser si no se da un nombre de mundo.
            }

            // Inyectar argumentos adicionales de Forge/NeoForge (ignorar placeholders vanilla)
            if ("FORGE".equals(instance.getType()) || "NEOFORGE".equals(instance.getType())) {
                List<String> extraArgs = VersionParser.getExtraArgs(gameDir, finalVersionId);
                command.addAll(extraArgs);
            }

            // Aplicar preferencia de GPU (usa tarjeta dedicada si el usuario lo activó)
            LauncherSettings.applyGpuPreferenceToProcess(pb);

            // [NVIDIA + Sodium] Desactivar los workarounds de Sodium que causan pantalla negra (GL_INVALID_OPERATION / DWM crash) en GPUs NVIDIA modernas.
            try {
                File configDir = new File(instanceDir, "config");
                if (!configDir.exists()) configDir.mkdirs();
                File sodiumConfig = new File(configDir, "sodium-mixin.properties");
                String propertiesContent = "";
                if (sodiumConfig.exists()) {
                    propertiesContent = new String(java.nio.file.Files.readAllBytes(sodiumConfig.toPath()));
                }
                if (!propertiesContent.contains("mixin.workarounds=false")) {
                    propertiesContent += "\nmixin.workarounds=false\n";
                    java.nio.file.Files.write(sodiumConfig.toPath(), propertiesContent.getBytes(), java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING);
                    System.out.println("Aplicado parche para NVIDIA + Sodium en " + sodiumConfig.getName());
                }
            } catch (Exception e) {
                System.err.println("Error aplicando parche de Sodium: " + e.getMessage());
            }

            System.out.println("!Ejecutando proceso!");
            System.out.println("CLASSPATH: " + classPathUnido);
            System.out.println("ARGS: " + String.join(" ", command));
            
            if (Boolean.getBoolean("lfz.dryrun")) {
                System.out.println("DRY RUN: Saltando inicio del proceso.");
                if (onGameStarted != null) onGameStarted.run();
                return;
            }

            Process process = pb.start();

            boolean showLogs = java.util.prefs.Preferences.userNodeForPackage(com.lfz.MainController.class).getBoolean("show_logs", false);
            javafx.scene.control.TextArea logArea = null;
            if (showLogs) {
                logArea = new javafx.scene.control.TextArea();
                logArea.setEditable(false);
                logArea.setStyle("-fx-control-inner-background: black; -fx-text-fill: #00ff00; -fx-font-family: 'Consolas', monospace; -fx-font-size: 12px;");
                javafx.scene.control.TextArea finalLogArea = logArea;
                javafx.application.Platform.runLater(() -> {
                    javafx.scene.Scene scene = new javafx.scene.Scene(new javafx.scene.layout.StackPane(finalLogArea), 800, 600);
                    javafx.stage.Stage stage = new javafx.stage.Stage();
                    stage.setTitle("Consola de Ejecucion LFZ - " + instance.getName());
                    stage.setScene(scene);
                    stage.show();
                });
            }

            
            // Watchdog para ocultar el launcher después de un tiempo máximo si no detectamos los logs
            int minor = minorVersion(version);
            int maxDelay = (minor >= 13 || minor == 99) ? 12000 : 5000; 
            boolean[] started = {false};
            boolean[] processExited = {false};
            
            new Thread(() -> {
                try { Thread.sleep(maxDelay); } catch(Exception e){}
                if (!started[0] && !processExited[0] && onGameStarted != null) {
                    started[0] = true;
                    onGameStarted.run();
                }
            }).start();
            
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            javafx.scene.control.TextArea refLogArea = logArea;
            while ((line = reader.readLine()) != null) {
                System.out.println("[Minecraft] " + line);
                if (refLogArea != null) {
                    final String logLine = line;
                    javafx.application.Platform.runLater(() -> refLogArea.appendText(logLine + "\n"));
                }
                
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
            
            processExited[0] = true;
            System.out.println("Cerrado con codigo: " + process.waitFor());

        } catch (Exception e) {
            e.printStackTrace();
            java.io.StringWriter sw = new java.io.StringWriter();
            e.printStackTrace(new java.io.PrintWriter(sw));
            throw new RuntimeException("Error al lanzar Minecraft: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getName()) + "\n\nStacktrace:\n" + sw.toString(), e);
        }
    }

    private static int minorVersion(String version) {
        try {
            String[] parts = version.split("\\.");
            // Si el mayor es > 1 (ej: 26.1), tratar como versión moderna
            int major = Integer.parseInt(parts[0]);
            if (major > 1) return 99;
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
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        byte[] buffer = new byte[1024];
                        int len;
                        while ((len = zis.read(buffer)) > 0) {
                            fos.write(buffer, 0, len);
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("Error extrayendo nativos de " + jarFile.getName() + ": " + e.getMessage());
        }
    }
}

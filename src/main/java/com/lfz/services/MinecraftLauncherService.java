package com.lfz.services;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import com.lfz.utils.FileManager;
import com.lfz.utils.VersionParser;
import com.lfz.models.Instance;

public class MinecraftLauncherService {

    public static void launchMinecraft(File gameDir, String username, Instance instance, Runnable onGameStarted) {
        String version = instance.getVersion();
        System.out.println("Iniciando preparacion para lanzar " + instance.getName() + " (" + instance.getType() + ") - v" + version);
        
        try {
            // Siempre necesitamos la base vanilla de Mojang
            MojangDownloader.downloadGame(gameDir, version);
            
            String finalVersionId = version; // Usado para carpetas 'versions/X'
            if ("FABRIC".equals(instance.getType())) {
                finalVersionId = "fabric-" + version;
                File reqDir = new File(gameDir, "versions/" + finalVersionId);
                reqDir.mkdirs();
                File fjson = new File(reqDir, finalVersionId + ".json");
                if (!fjson.exists()) {
                    System.out.println("Bajando profile de Fabric...");
                    String url = FabricDownloader.getFabricProfileUrl(version);
                    try {
                        MojangDownloader.downloadFileVerified(url, fjson, null);
                    } catch (Exception e) {
                        throw new RuntimeException("No se encontro un perfil de Fabric para la version " + version + ". Verifica que la version escrita exista y este soportada por Fabric.", e);
                    }
                }

                // Fabric necesita que el JAR vanilla exista como 'fabric-VERSION.jar' en su carpeta.
                File vanillaJar = new File(gameDir, "versions/" + version + "/" + version + ".jar");
                File fabricJar  = new File(reqDir, finalVersionId + ".jar");
                if (vanillaJar.exists() && !fabricJar.exists()) {
                    System.out.println("Copiando JAR vanilla como base de Fabric...");
                    Files.copy(vanillaJar.toPath(), fabricJar.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                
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

            File instanceDir = FileManager.getInstanceDirectory(instance.getName());
            if (!instanceDir.exists()) instanceDir.mkdirs();

            List<String> command = new ArrayList<>();
            String reqJava = JavaManagerService.getRequiredJavaVersion(version);
            File javaExe = JavaManagerService.getLocalJavaExecutable(reqJava);
            command.add(javaExe != null ? javaExe.getAbsolutePath() : "java");
            String ram = instance.getRam() != null && !instance.getRam().isBlank() ? instance.getRam() : "2G";
            int ramGb = parseRamGb(ram);
            command.add("-Xmx" + ram);
            command.add("-Xms512M");
            
            // Argumentos de optimización de Java (JVM) recomendados por la comunidad
            command.add("-XX:+UnlockExperimentalVMOptions");
            command.add("-XX:+UseG1GC");
            command.add("-XX:G1NewSizePercent=20");
            command.add("-XX:G1ReservePercent=20");
            command.add("-XX:MaxGCPauseMillis=50");
            if (ramGb >= 4) {
                command.add("-XX:G1HeapRegionSize=32M");
            }
            
            // Fix de PolyMC/Mojang para drivers antiguos de Intel en Windows
            if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
                command.add("-XX:HeapDumpPath=MojangTricksIntelDriversForPerformance_javaw.exe_minecraft.exe.heapdump");
            }

            // Fix crítico para LWJGL 2 (Minecraft 1.8) en drivers Intel HD/UHD modernos (Evita error 1282 al cambiar VSync)
            command.add("-Dorg.lwjgl.util.NoChecks=true");

            // LWJGL 3 (Minecraft 1.19+) usa acceso nativo restringido en Java 17+.
            if (!"8".equals(reqJava)) {
                command.add("--enable-native-access=ALL-UNNAMED");
            }

            // ForgeWrapper necesita saber la ruta del instalador de Forge/NeoForge y el JAR de Minecraft.
            if ("FORGE".equals(instance.getType()) || "NEOFORGE".equals(instance.getType())) {
                boolean isNeo = "NEOFORGE".equals(instance.getType());
                java.util.Map<String, String> forgeProps = ForgeManagerService.getForgeJvmProperties(gameDir, version, isNeo);
                for (java.util.Map.Entry<String, String> entry : forgeProps.entrySet()) {
                    command.add("-D" + entry.getKey() + "=" + entry.getValue());
                    System.out.println("  [ForgeWrapper] -D" + entry.getKey() + "=" + entry.getValue());
                }
            }

            // Nativos: tanto java.library.path como org.lwjgl.librarypath son necesarios
            File nativesDir = new File(gameDir, "versions/" + version + "/natives");
            if (!nativesDir.exists()) nativesDir.mkdirs();
            command.add("-Djava.library.path=" + nativesDir.getAbsolutePath());
            command.add("-Dorg.lwjgl.librarypath=" + nativesDir.getAbsolutePath());

            boolean usingLocalSkinAgent = false;
            String effectiveUsername = (username != null && !username.isEmpty()) ? username : "PlayerLFZ";
            if (com.lfz.MainController.currentSession == null && AuthlibInjectorService.hasCustomLocalSkin()) {
                try {
                    File agentJar = AuthlibInjectorService.ensureInstalled();
                    String yggdrasilUrl = LocalSkinServer.ensureStarted(
                        effectiveUsername,
                        AuthlibInjectorService.getSavedSkinFile(),
                        AuthlibInjectorService.isSlimModel()
                    );
                    command.add("-Dauthlibinjector.side=client");
                    command.add("-javaagent:" + agentJar.getAbsolutePath() + "=" + yggdrasilUrl);
                    usingLocalSkinAgent = true;
                    System.out.println("[SkinOffline] authlib-injector activo -> " + yggdrasilUrl);
                } catch (Exception skinEx) {
                    System.err.println("[SkinOffline] No se pudo iniciar authlib-injector (se inicia offline estandar): " + skinEx.getMessage());
                }
            }
            
            command.add("-cp");
            
            java.util.Map<String, String> unicas = new java.util.LinkedHashMap<>();
            java.util.function.Consumer<String> addUniqueLib = (pathStr) -> {
                File f = new File(pathStr);
                String absolutePath = f.getAbsolutePath();
                String fileName = f.getName().toLowerCase();

                boolean esNativo = fileName.contains("-natives-");
                if (!esNativo && absolutePath.contains(File.separator + "libraries" + File.separator)) {
                    File versionDir = f.getParentFile();
                    if (versionDir != null && versionDir.getParentFile() != null) {
                        File artifactDir = versionDir.getParentFile();
                        unicas.put(artifactDir.getAbsolutePath(), absolutePath);
                        return;
                    }
                }
                unicas.put(absolutePath, absolutePath);
            };

            List<String> libVanilla = VersionParser.getLibraries(gameDir, version);
            for (String vLib : libVanilla) addUniqueLib.accept(vLib);
            
            if ("FABRIC".equals(instance.getType()) || "OPTIFINE".equals(instance.getType()) || "FORGE".equals(instance.getType()) || "NEOFORGE".equals(instance.getType())) {
                List<String> extraLibs = VersionParser.getLibraries(gameDir, finalVersionId);
                String moddedClientJar = new File(gameDir, "versions/" + finalVersionId + "/" + finalVersionId + ".jar").getAbsolutePath();
                for (String eLib : extraLibs) {
                    if (eLib.equals(moddedClientJar) && ("FORGE".equals(instance.getType()) || "NEOFORGE".equals(instance.getType()))) {
                        continue;
                    }
                    addUniqueLib.accept(eLib);
                }
            }
            
            String classPathUnido = String.join(File.pathSeparator, unicas.values());
            command.add(classPathUnido);

            // IMPORTANTE para LWJGL 2 (Legacy 1.8.9 y menores): Extraer las .dll de los JARs de natives
            if (minorVersion(version) <= 12) {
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
            command.add(effectiveUsername);
            command.add("--version");
            command.add(finalVersionId);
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
            } else if (usingLocalSkinAgent) {
                command.add("--uuid");
                command.add(AuthlibInjectorService.computeOfflineUuid(effectiveUsername).toString());
                command.add("--accessToken");
                command.add("lfz-local-skin");
                command.add("--userType");
                command.add("mojang");
            } else {
                command.add("--uuid");
                command.add("00000000-0000-0000-0000-000000000000");
                command.add("--accessToken");
                command.add("0");
            }
            // Requerido por versiones antiguas (1.7 - 1.12)
            command.add("--userProperties");
            command.add("{}");
            
            // Resolución por defecto
            command.add("--width");
            command.add("854");
            command.add("--height");
            command.add("480");

            // Inyectar argumentos adicionales de Forge/NeoForge antes de construir el ProcessBuilder
            if ("FORGE".equals(instance.getType()) || "NEOFORGE".equals(instance.getType())) {
                List<String> extraArgs = VersionParser.getExtraArgs(gameDir, finalVersionId);
                command.addAll(extraArgs);
            }

            ProcessBuilder pb = new ProcessBuilder(command);
            pb.directory(instanceDir); 
            pb.redirectErrorStream(true);

            // Aplicar preferencia de GPU (usa tarjeta dedicada si el usuario lo activó)
            LauncherSettings.applyGpuPreferenceToProcess(pb);

            // [NVIDIA + Sodium] Solo si la instancia tiene Sodium instalado
            if (hasSodiumMod(instanceDir)) {
                try {
                    File configDir = new File(instanceDir, "config");
                    if (!configDir.exists()) configDir.mkdirs();
                    File sodiumConfig = new File(configDir, "sodium-mixin.properties");
                    String propertiesContent = "";
                    if (sodiumConfig.exists()) {
                        propertiesContent = Files.readString(sodiumConfig.toPath(), StandardCharsets.UTF_8);
                    }
                    if (!propertiesContent.contains("mixin.workarounds=false")) {
                        propertiesContent += "\nmixin.workarounds=false\n";
                        Files.writeString(sodiumConfig.toPath(), propertiesContent, StandardCharsets.UTF_8);
                        System.out.println("Aplicado parche para NVIDIA + Sodium en " + sodiumConfig.getName());
                    }
                } catch (Exception e) {
                    System.err.println("Error aplicando parche de Sodium: " + e.getMessage());
                }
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
            AtomicReference<javafx.scene.control.TextArea> logAreaRef = new AtomicReference<>();
            Queue<String> logQueue = new ConcurrentLinkedQueue<>();
            AtomicBoolean flushScheduled = new AtomicBoolean(false);

            if (showLogs) {
                javafx.application.Platform.runLater(() -> {
                    javafx.scene.control.TextArea area = new javafx.scene.control.TextArea();
                    area.setEditable(false);
                    area.setStyle("-fx-control-inner-background: black; -fx-text-fill: #00ff00; -fx-font-family: 'Consolas', monospace; -fx-font-size: 12px;");
                    logAreaRef.set(area);
                    javafx.scene.Scene scene = new javafx.scene.Scene(new javafx.scene.layout.StackPane(area), 800, 600);
                    javafx.stage.Stage stage = new javafx.stage.Stage();
                    stage.setTitle("Consola de Ejecucion LFZ - " + instance.getName());
                    stage.setScene(scene);
                    stage.show();
                });
            }

            // Watchdog para ocultar el launcher después de un tiempo máximo si no detectamos los logs
            int minor = minorVersion(version);
            int maxDelay = (minor >= 13 || minor == 99) ? 12000 : 5000; 
            AtomicBoolean started = new AtomicBoolean(false);
            AtomicBoolean processExited = new AtomicBoolean(false);
            
            Thread watchdog = new Thread(() -> {
                try { Thread.sleep(maxDelay); } catch (InterruptedException ignored) {}
                if (!processExited.get() && started.compareAndSet(false, true) && onGameStarted != null) {
                    onGameStarted.run();
                }
            }, "mc-launch-watchdog");
            watchdog.setDaemon(true);
            watchdog.start();
            
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    System.out.println("[Minecraft] " + line);
                    if (showLogs) {
                        logQueue.offer(line);
                        if (flushScheduled.compareAndSet(false, true)) {
                            javafx.application.Platform.runLater(() -> flushLogQueue(logQueue, logAreaRef.get(), flushScheduled));
                        }
                    }
                    
                    if (!started.get() && onGameStarted != null) {
                        String lower = line.toLowerCase();
                        if (lower.contains("lwjgl") || lower.contains("openal") || lower.contains("sound engine") 
                            || lower.contains("backend library") || lower.contains("setting user")) {
                            if (started.compareAndSet(false, true)) {
                                onGameStarted.run();
                            }
                        }
                    }
                }
            }
            
            processExited.set(true);
            watchdog.interrupt();
            System.out.println("Cerrado con codigo: " + process.waitFor());

        } catch (Exception e) {
            e.printStackTrace();
            java.io.StringWriter sw = new java.io.StringWriter();
            e.printStackTrace(new java.io.PrintWriter(sw));
            throw new RuntimeException("Error al lanzar Minecraft: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getName()) + "\n\nStacktrace:\n" + sw.toString(), e);
        }
    }

    private static void flushLogQueue(Queue<String> queue, javafx.scene.control.TextArea area, AtomicBoolean flushScheduled) {
        flushScheduled.set(false);
        if (area == null) {
            queue.clear();
            return;
        }
        StringBuilder batch = new StringBuilder();
        String line;
        int count = 0;
        while ((line = queue.poll()) != null && count < 200) {
            batch.append(line).append('\n');
            count++;
        }
        if (batch.length() > 0) {
            area.appendText(batch.toString());
            int maxChars = 200_000;
            if (area.getLength() > maxChars) {
                area.deleteText(0, area.getLength() - maxChars);
            }
        }
        if (!queue.isEmpty() && flushScheduled.compareAndSet(false, true)) {
            javafx.application.Platform.runLater(() -> flushLogQueue(queue, area, flushScheduled));
        }
    }

    private static boolean hasSodiumMod(File instanceDir) {
        File modsDir = new File(instanceDir, "mods");
        if (!modsDir.exists() || !modsDir.isDirectory()) return false;
        File[] files = modsDir.listFiles();
        if (files == null) return false;
        for (File f : files) {
            String n = f.getName().toLowerCase();
            if ((n.endsWith(".jar") || n.endsWith(".jar.disabled")) && n.contains("sodium")) {
                return true;
            }
        }
        return false;
    }

    private static int parseRamGb(String ram) {
        try {
            return Integer.parseInt(ram.replaceAll("[^0-9]", ""));
        } catch (Exception e) {
            return 2;
        }
    }

    private static int minorVersion(String version) {
        try {
            String[] parts = version.split("\\.");
            int major = Integer.parseInt(parts[0]);
            if (major > 1) return 99;
            if (parts.length > 1) {
                return Integer.parseInt(parts[1]);
            }
        } catch (Exception e) {}
        return 99;
    }

    private static void extractNativeLibraries(File jarFile, File nativesDir) {
        if (!jarFile.exists()) return;
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(jarFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                if (!entry.isDirectory() && (name.endsWith(".dll") || name.endsWith(".so") || name.endsWith(".dylib") || name.endsWith(".jnilib"))) {
                    String safeFileName = Path.of(name).getFileName().toString();
                    File outFile = new File(nativesDir, safeFileName);
                    try (FileOutputStream fos = new FileOutputStream(outFile)) {
                        byte[] buffer = new byte[8192];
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

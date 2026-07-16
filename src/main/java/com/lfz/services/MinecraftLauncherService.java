package com.lfz.services;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import com.lfz.utils.VersionParser;
import com.lfz.models.Instance;

public class MinecraftLauncherService {

    public static void launchMinecraft(File gameDir, String username, Instance instance) {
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
            command.add(findBestJavaExecutable());
            command.add("-Xmx" + instance.getRam());

            // LWJGL 3 (Minecraft 1.19+) usa acceso nativo restringido en Java 17+.
            // Sin este flag, Java 25 bloquea la carga de .dll/.so y crashea con NoClassDefFoundError.
            command.add("--enable-native-access=ALL-UNNAMED");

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
            command.add("5"); // Esto deberia leerse de json pero lo omitimos por el momento
            if (com.lfz.MainController.currentSession != null) {
                net.raphimc.minecraftauth.step.java.session.JavaSession session = com.lfz.MainController.currentSession;
                command.add("--uuid");
                command.add(session.getMcProfile().getId().toString().replace("-", ""));
                command.add("--accessToken");
                command.add(session.getAccessToken());
                command.add("--userType");
                command.add("msa");
            } else {
                command.add("--uuid");
                command.add("00000000-0000-0000-0000-000000000000");
                command.add("--accessToken");
                command.add("0");
            }

            ProcessBuilder pb = new ProcessBuilder(command);
            pb.directory(instanceDir); 
            pb.redirectErrorStream(true); 

            System.out.println("!Ejecutando proceso!");
            Process process = pb.start();
            
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                System.out.println("[Minecraft] " + line);
            }
            
            System.out.println("Cerrado con codigo: " + process.waitFor());

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Encuentra el mejor ejecutable de Java disponible en el sistema.
     * Da prioridad a versiones más nuevas y evita usar el mismo JDK con el
     * que VS Code ejecuta el launcher, que puede ser demasiado antiguo para
     * lanzar versiones recientes de Minecraft.
     */
    private static String findBestJavaExecutable() {
        // 0. Prioridad absoluta: Java descargado localmente por el launcher (Java 25 portable)
        java.io.File localJava25 = JavaManagerService.getLocalJavaExecutable("25");
        if (localJava25 != null && localJava25.exists()) {
            System.out.println("[Launcher] Usando Java 25 portable del launcher: " + localJava25.getAbsolutePath());
            return localJava25.getAbsolutePath();
        }

        // 1. Intentar con el JVM actual (puede ser el de VS Code, ej: JDK 21)
        String currentJavaHome = System.getProperty("java.home");
        int currentMajor = parseMajorJavaVersion(System.getProperty("java.version"));
        System.out.println("[Launcher] JVM actual: " + currentJavaHome + " (Java " + currentMajor + ")");

        String bestPath = null;
        int bestVersion = 0;

        // 2. Buscar en directorios comunes de instalación de JDK en Windows
        String[] searchRoots = {
            "C:\\Program Files\\Eclipse Adoptium",
            "C:\\Program Files\\Microsoft",
            "C:\\Program Files\\Java",
            "C:\\Program Files\\Zulu",
            "C:\\Program Files\\BellSoft",
            "C:\\Program Files\\SapMachine",
        };

        for (String root : searchRoots) {
            File rootDir = new File(root);
            if (!rootDir.exists()) continue;
            File[] jdkDirs = rootDir.listFiles(f -> f.isDirectory());
            if (jdkDirs == null) continue;
            for (File jdkDir : jdkDirs) {
                File javaExe = new File(jdkDir, "bin\\java.exe");
                if (!javaExe.exists()) continue;
                int ver = getJavaMajorVersionFromExe(javaExe.getAbsolutePath());
                System.out.println("[Launcher] Java encontrado: " + javaExe.getAbsolutePath() + " (Java " + ver + ")");
                if (ver >= 17 && ver > bestVersion) {
                    bestVersion = ver;
                    bestPath = javaExe.getAbsolutePath();
                }
            }
        }

        // 3. Buscar en el PATH del sistema (variables de entorno originales)
        //    Saltamos el directorio del JVM actual para no volver a encontrar el mismo.
        String pathEnv = System.getenv("PATH");
        if (pathEnv != null) {
            for (String dir : pathEnv.split(File.pathSeparator)) {
                File javaExe = new File(dir.trim(), "java.exe");
                if (!javaExe.exists()) javaExe = new File(dir.trim(), "java");
                if (!javaExe.exists()) continue;
                // Saltar si apunta al mismo java.home del JVM actual
                if (currentJavaHome != null && javaExe.getAbsolutePath().startsWith(currentJavaHome)) continue;
                int ver = getJavaMajorVersionFromExe(javaExe.getAbsolutePath());
                System.out.println("[Launcher] Java en PATH: " + javaExe.getAbsolutePath() + " (Java " + ver + ")");
                if (ver >= 17 && ver > bestVersion) {
                    bestVersion = ver;
                    bestPath = javaExe.getAbsolutePath();
                }
            }
        }

        // 4. Si encontramos algo mejor que el JVM actual, usarlo
        if (bestPath != null && bestVersion > currentMajor) {
            System.out.println("[Launcher] Usando Java " + bestVersion + " para Minecraft: " + bestPath);
            return bestPath;
        }

        // 5. Si el JVM actual ya es suficiente (>= 17), usarlo directamente por ruta absoluta
        if (currentMajor >= 17 && currentJavaHome != null) {
            String path = currentJavaHome + File.separator + "bin" + File.separator + "java.exe";
            if (new File(path).exists()) {
                System.out.println("[Launcher] Usando JVM actual: " + path);
                return path;
            }
        }

        // 6. Fallback: usar 'java' del PATH (comportamiento original)
        System.out.println("[Launcher] Fallback: usando 'java' del PATH");
        return "java";
    }

    /**
     * Obtiene la versión mayor de un ejecutable de Java dado su ruta.
     * Ejecuta 'java -version' y parsea la salida.
     */
    private static int getJavaMajorVersionFromExe(String javaPath) {
        try {
            ProcessBuilder pb = new ProcessBuilder(javaPath, "-version");
            pb.redirectErrorStream(true);
            Process p = pb.start();
            BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                // Formato: openjdk version "25.0.3" o java version "1.8.0_311"
                if (line.contains("version")) {
                    int start = line.indexOf('"');
                    int end = line.lastIndexOf('"');
                    if (start >= 0 && end > start) {
                        String ver = line.substring(start + 1, end);
                        return parseMajorJavaVersion(ver);
                    }
                }
            }
            p.waitFor();
        } catch (Exception e) {
            // Ignorar silenciosamente
        }
        return 0;
    }

    /**
     * Parsea la versión mayor de un string de versión Java.
     * Maneja formatos "1.8.x" (Java 8) y "17.x" / "25.x" (Java 17+).
     */
    private static int parseMajorJavaVersion(String version) {
        if (version == null) return 0;
        try {
            // Quitar sufijos como "-ea", "+9", etc.
            version = version.split("[+\\-]")[0];
            String[] parts = version.split("\\.");
            int major = Integer.parseInt(parts[0]);
            // Formato antiguo: "1.8.x" -> Java 8
            if (major == 1 && parts.length > 1) {
                return Integer.parseInt(parts[1]);
            }
            return major;
        } catch (Exception e) {
            return 0;
        }
    }
}

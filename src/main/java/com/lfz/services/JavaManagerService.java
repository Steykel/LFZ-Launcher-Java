package com.lfz.services;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.file.*;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import com.lfz.utils.FileManager;

public class JavaManagerService {

    private static final String RUNTIMES_DIR = "runtimes";

    /**
     * Comprueba si una versión específica de Java (ej. "25") está instalada y retorna su ejecutable.
     * Si no está, retorna null.
     */
    public static File getLocalJavaExecutable(String version) {
        try {
            File runtimesDir = new File(FileManager.getGameDirectory(), RUNTIMES_DIR + "/java-" + version);
            if (!runtimesDir.exists()) return null;

            // Buscar java.exe o java dentro de la carpeta (Adoptium extrae con una subcarpeta)
            return findJavaExeRecursively(runtimesDir);
        } catch (Exception e) {
            return null;
        }
    }

    private static File findJavaExeRecursively(File dir) {
        if (!dir.exists() || !dir.isDirectory()) return null;
        
        // Check directly in bin
        File binDir = new File(dir, "bin");
        if (binDir.exists()) {
            File exe = new File(binDir, "java.exe");
            if (exe.exists()) return exe;
            exe = new File(binDir, "java");
            if (exe.exists()) return exe;
        }

        // Check subdirectories (because extraction might create jdk-25.../bin/java.exe)
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                if (child.isDirectory()) {
                    File found = findJavaExeRecursively(child);
                    if (found != null) return found;
                }
            }
        }
        return null;
    }

    public static boolean isJavaInstalled(String version) {
        return getLocalJavaExecutable(version) != null;
    }

    /**
     * Determina la versión de Java necesaria según la versión de Minecraft.
     */
    public static String getRequiredJavaVersion(String mcVersion) {
        try {
            // Detectar formato nuevo tipo 26.x (las nuevas versiones de Mojang post-1.x)
            java.util.regex.Pattern newFormat = java.util.regex.Pattern.compile("^(\\d+)\\.(\\d+)");
            java.util.regex.Matcher newM = newFormat.matcher(mcVersion);
            if (newM.find()) {
                int major = Integer.parseInt(newM.group(1));
                if (major > 1) {
                    // 26.x, 27.x etc. => Java 25 (requerido por Fabric y nuevo estándar)
                    return "25";
                }
            }

            java.util.regex.Pattern p = java.util.regex.Pattern.compile("1\\.(\\d+)(?:\\.(\\d+))?");
            java.util.regex.Matcher m = p.matcher(mcVersion);
            if (m.find()) {
                int minor = Integer.parseInt(m.group(1));
                int patch = m.group(2) != null ? Integer.parseInt(m.group(2)) : 0;
                
                if (minor <= 16) return "8";
                if (minor == 17) return "16";
                if (minor == 18 || minor == 19) return "17";
                if (minor == 20) return patch < 5 ? "17" : "21";
                if (minor == 21) return "21"; // Java 21 para 1.20.5+ y 1.21.x
                return "25"; // Java 25 para 1.22+ y otras que tengan 1.x con x >= 22
            }
            // Fallback seguro a Java 25
            return "25";
        } catch (Exception e) {
            return "25"; // Fallback seguro
        }
    }

    /**
     * Descarga y extrae el JRE desde Adoptium si no existe, basado en la versión de Minecraft.
     */
    public static void ensureJava(String mcVersion, Consumer<String> progressCallback, Runnable onComplete, Consumer<Exception> onError) {
        String javaVersion = getRequiredJavaVersion(mcVersion);
        
        if (isJavaInstalled(javaVersion)) {
            onComplete.run();
            return;
        }

        new Thread(() -> {
            try {
                String os = getAdoptiumOS();
                String arch = getAdoptiumArch();
                
                progressCallback.accept("Obteniendo Java " + javaVersion + "...");

                String urlStr = String.format("https://api.adoptium.net/v3/binary/latest/%s/ga/%s/%s/jre/hotspot/normal/eclipse", javaVersion, os, arch);
                HttpURLConnection conn = openConnectionFollowingRedirects(urlStr, 5);
                int responseCode = conn.getResponseCode();

                // Si 'ga' no existe intentamos con 'ea'
                if (responseCode == 404) {
                    conn.disconnect();
                    urlStr = String.format("https://api.adoptium.net/v3/binary/latest/%s/ea/%s/%s/jre/hotspot/normal/eclipse", javaVersion, os, arch);
                    conn = openConnectionFollowingRedirects(urlStr, 5);
                    responseCode = conn.getResponseCode();
                }

                if (responseCode != 200) {
                    conn.disconnect();
                    throw new RuntimeException("Error al contactar Adoptium API: HTTP " + responseCode);
                }

                long fileSize = conn.getContentLengthLong();
                
                File runtimesFolder = new File(FileManager.getGameDirectory(), RUNTIMES_DIR);
                if (!runtimesFolder.exists()) runtimesFolder.mkdirs();
                
                File targetDir = new File(runtimesFolder, "java-" + javaVersion);
                if (targetDir.exists()) {
                    FileManager.deleteDirectory(targetDir); // Limpiar intento anterior
                }
                targetDir.mkdirs();
                
                File tempZip = new File(runtimesFolder, "java-" + javaVersion + "-temp.zip");
                
                try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(tempZip)) {
                    byte[] buffer = new byte[8192];
                    int bytesRead;
                    long totalRead = 0;
                    
                    while ((bytesRead = in.read(buffer)) != -1) {
                        out.write(buffer, 0, bytesRead);
                        totalRead += bytesRead;
                        if (fileSize > 0) {
                            int percent = (int) ((totalRead * 100) / fileSize);
                            progressCallback.accept("Descargando Java... " + percent + "%");
                        } else {
                            progressCallback.accept("Descargando Java... " + (totalRead / 1024 / 1024) + "MB");
                        }
                    }
                }

                progressCallback.accept("Extrayendo Java...");
                
                if (os.equals("windows")) {
                    extractZip(tempZip, targetDir);
                } else {
                    // TODO: Implementar extracción de tar.gz para Linux/Mac
                    throw new RuntimeException("Extracción automática soportada solo en Windows por ahora.");
                }
                
                tempZip.delete();
                
                // Verificar que se extrajo bien
                if (getLocalJavaExecutable(javaVersion) == null) {
                    throw new RuntimeException("El ejecutable de Java no se encontró después de extraer.");
                }
                
                onComplete.run();
                
            } catch (Exception e) {
                e.printStackTrace();
                onError.accept(e);
            }
        }).start();
    }

    private static void extractZip(File zipFile, File targetDir) throws IOException {
        try (ZipInputStream zis = new ZipInputStream(new FileInputStream(zipFile))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                File newFile = FileManager.resolveSafeChild(targetDir, entry.getName());

                if (entry.isDirectory()) {
                    newFile.mkdirs();
                } else {
                    new File(newFile.getParent()).mkdirs();
                    try (FileOutputStream fos = new FileOutputStream(newFile)) {
                        byte[] buffer = new byte[8192];
                        int len;
                        while ((len = zis.read(buffer)) > 0) {
                            fos.write(buffer, 0, len);
                        }
                    }
                }
                zis.closeEntry();
            }
        }
    }

    private static HttpURLConnection openConnectionFollowingRedirects(String urlStr, int maxRedirects) throws IOException {
        String currentUrl = urlStr;
        for (int i = 0; i <= maxRedirects; i++) {
            URL url = URI.create(currentUrl).toURL();
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(60000);
            conn.setRequestProperty("User-Agent", "LFZ-Launcher");

            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String location = conn.getHeaderField("Location");
                conn.disconnect();
                if (location == null || location.isEmpty()) {
                    throw new IOException("Redirección sin cabecera Location desde: " + currentUrl);
                }
                currentUrl = URI.create(currentUrl).resolve(location).toString();
                continue;
            }
            return conn;
        }
        throw new IOException("Demasiadas redirecciones al descargar Java desde: " + urlStr);
    }

    private static String getAdoptiumOS() {
        String osName = System.getProperty("os.name").toLowerCase();
        if (osName.contains("win")) return "windows";
        if (osName.contains("mac")) return "mac";
        return "linux";
    }

    private static String getAdoptiumArch() {
        String arch = System.getProperty("os.arch").toLowerCase();
        if (arch.contains("aarch64") || arch.contains("arm64")) return "aarch64";
        if (arch.contains("arm")) return "arm";
        if (arch.contains("64")) return "x64"; // amd64, x86_64
        return "x86"; // fallback
    }
}

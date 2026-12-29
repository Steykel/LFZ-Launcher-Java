package com.lfz.services;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.zip.GZIPInputStream;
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

        boolean isWin = System.getProperty("os.name", "").toLowerCase().contains("win");
        File binDir = new File(dir, "bin");
        if (binDir.exists()) {
            File exe = new File(binDir, isWin ? "java.exe" : "java");
            if (exe.exists()) return exe;
            File fallback = new File(binDir, isWin ? "java" : "java.exe");
            if (fallback.exists()) return fallback;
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
                
                String ext = os.equals("windows") ? ".zip" : ".tar.gz";
                File tempArchive = new File(runtimesFolder, "java-" + javaVersion + "-temp" + ext);

                try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(tempArchive)) {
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
                    extractZip(tempArchive, targetDir);
                } else {
                    extractTarGz(tempArchive, targetDir);
                }

                tempArchive.delete();

                // Verificar que se extrajo bien y asegurar permiso ejecutable en Linux/Mac
                File resolvedExe = getLocalJavaExecutable(javaVersion);
                if (resolvedExe == null) {
                    throw new RuntimeException("El ejecutable de Java no se encontró después de extraer.");
                }
                if (!os.equals("windows")) {
                    resolvedExe.setExecutable(true, false);
                }
                
                onComplete.run();
                
            } catch (Exception e) {
                e.printStackTrace();
                onError.accept(e);
            }
        }).start();
    }

    /**
     * Extrae de forma segura un archivo .tar.gz (formato estándar de Adoptium en Linux y macOS),
     * validando rutas contra Path Traversal y conservando permisos de ejecución y enlaces simbólicos.
     */
    public static void extractTarGz(File tarGzFile, File targetDir) throws IOException {
        if (!targetDir.exists()) targetDir.mkdirs();
        byte[] header = new byte[512];
        byte[] buffer = new byte[8192];
        String pendingLongName = null;
        String pendingLongLink = null;
        Map<String, String> paxHeaders = new HashMap<>();

        try (InputStream rawIn = new BufferedInputStream(new FileInputStream(tarGzFile));
             GZIPInputStream gzIn = new GZIPInputStream(rawIn)) {
            while (true) {
                int read = readFully(gzIn, header, 512);
                if (read < 512 || isAllZero(header)) break;

                char typeFlag = (char) header[156];
                if (typeFlag == 0) typeFlag = '0';

                String name = readTarString(header, 0, 100);
                String prefix = readTarString(header, 345, 155);
                if (!prefix.isEmpty()) {
                    name = prefix + "/" + name;
                }
                String linkName = readTarString(header, 157, 100);
                long size = parseTarOctal(header, 124, 12);
                int mode = (int) parseTarOctal(header, 100, 8);

                if (typeFlag == 'L' || typeFlag == 'K') {
                    byte[] metaBytes = readExactBytes(gzIn, size);
                    skipTarPadding(gzIn, size);
                    String str = new String(metaBytes, StandardCharsets.UTF_8).replace("\0", "");
                    if (typeFlag == 'L') pendingLongName = str;
                    else pendingLongLink = str;
                    continue;
                }
                if (typeFlag == 'x' || typeFlag == 'g') {
                    byte[] paxBytes = readExactBytes(gzIn, size);
                    skipTarPadding(gzIn, size);
                    if (typeFlag == 'x') {
                        parsePaxHeaders(new String(paxBytes, StandardCharsets.UTF_8), paxHeaders);
                    }
                    continue;
                }

                if (paxHeaders.containsKey("path")) name = paxHeaders.get("path");
                else if (pendingLongName != null) name = pendingLongName;
                if (paxHeaders.containsKey("linkpath")) linkName = paxHeaders.get("linkpath");
                else if (pendingLongLink != null) linkName = pendingLongLink;
                pendingLongName = null;
                pendingLongLink = null;
                paxHeaders.clear();

                if (name == null || name.isBlank() || "./".equals(name) || ".".equals(name)) {
                    skipBytesExact(gzIn, size);
                    skipTarPadding(gzIn, size);
                    continue;
                }

                File dest = FileManager.resolveSafeChild(targetDir, name);
                if (typeFlag == '5') {
                    dest.mkdirs();
                    skipBytesExact(gzIn, size);
                    skipTarPadding(gzIn, size);
                } else if (typeFlag == '2') {
                    // Enlace simbólico dentro de targetDir si el sistema lo soporta
                    skipBytesExact(gzIn, size);
                    skipTarPadding(gzIn, size);
                    if (dest.getParentFile() != null) dest.getParentFile().mkdirs();
                    try {
                        Path linkTarget = Path.of(linkName);
                        Path resolvedLink = dest.toPath().getParent().resolve(linkTarget).normalize();
                        if (resolvedLink.startsWith(targetDir.toPath().toAbsolutePath().normalize())) {
                            Files.deleteIfExists(dest.toPath());
                            Files.createSymbolicLink(dest.toPath(), linkTarget);
                        }
                    } catch (Exception ignored) {}
                } else if (typeFlag == '1') {
                    skipBytesExact(gzIn, size);
                    skipTarPadding(gzIn, size);
                    File linkSrc = FileManager.resolveSafeChild(targetDir, linkName);
                    if (linkSrc.exists()) {
                        if (dest.getParentFile() != null) dest.getParentFile().mkdirs();
                        Files.copy(linkSrc.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    }
                } else {
                    if (dest.getParentFile() != null) dest.getParentFile().mkdirs();
                    try (FileOutputStream fos = new FileOutputStream(dest)) {
                        long remaining = size;
                        while (remaining > 0) {
                            int chunk = gzIn.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                            if (chunk < 0) throw new EOFException("Archivo tar.gz truncado en: " + name);
                            fos.write(buffer, 0, chunk);
                            remaining -= chunk;
                        }
                    }
                    skipTarPadding(gzIn, size);
                    String normalizedName = name.replace('\\', '/');
                    if ((mode & 0111) != 0 || normalizedName.contains("/bin/") || normalizedName.endsWith("jspawnhelper")) {
                        dest.setExecutable(true, false);
                    }
                }
            }
        }
    }

    private static int readFully(InputStream in, byte[] buf, int len) throws IOException {
        int off = 0;
        while (off < len) {
            int n = in.read(buf, off, len - off);
            if (n < 0) break;
            off += n;
        }
        return off;
    }

    private static byte[] readExactBytes(InputStream in, long len) throws IOException {
        if (len < 0 || len > 16 * 1024 * 1024) throw new IOException("Metadato tar demasiado grande: " + len);
        byte[] out = new byte[(int) len];
        int got = readFully(in, out, out.length);
        if (got < out.length) throw new EOFException("EOF leyendo cabecera tar extendida");
        return out;
    }

    private static void skipBytesExact(InputStream in, long n) throws IOException {
        long remaining = n;
        byte[] scratch = new byte[4096];
        while (remaining > 0) {
            int r = in.read(scratch, 0, (int) Math.min(scratch.length, remaining));
            if (r < 0) break;
            remaining -= r;
        }
    }

    private static void skipTarPadding(InputStream in, long size) throws IOException {
        long rem = size % 512;
        if (rem > 0) skipBytesExact(in, 512 - rem);
    }

    private static boolean isAllZero(byte[] buf) {
        for (byte b : buf) if (b != 0) return false;
        return true;
    }

    private static String readTarString(byte[] buf, int off, int len) {
        int end = off;
        while (end < off + len && buf[end] != 0) end++;
        return new String(buf, off, end - off, StandardCharsets.UTF_8).trim();
    }

    private static long parseTarOctal(byte[] buf, int off, int len) {
        String raw = readTarString(buf, off, len).replaceAll("[^0-7]", "");
        if (raw.isEmpty()) return 0L;
        return Long.parseLong(raw, 8);
    }

    private static void parsePaxHeaders(String data, Map<String, String> out) {
        for (String line : data.split("\n")) {
            int sp = line.indexOf(' ');
            if (sp <= 0) continue;
            String kv = line.substring(sp + 1);
            int eq = kv.indexOf('=');
            if (eq > 0) {
                out.put(kv.substring(0, eq), kv.substring(eq + 1));
            }
        }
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
            conn.setRequestProperty("User-Agent", "LFZ-Launcher/1.4.0");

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

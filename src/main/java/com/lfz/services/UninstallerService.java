package com.lfz.services;

import com.lfz.MainController;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.prefs.Preferences;

/**
 * Gestiona la desinstalación segura de los datos y del paquete instalado del launcher.
 */
public class UninstallerService {

    public static class UninstallEntry {
        public final String id;
        public final String uninstallString;
        public final boolean machineWide;

        public UninstallEntry(String id, String uninstallString, boolean machineWide) {
            this.id = id;
            this.uninstallString = uninstallString;
            this.machineWide = machineWide;
        }
    }

    /**
     * Cierra únicamente procesos Java cuya línea de comandos pertenezca al directorio del launcher.
     */
    public static int stopLauncherMinecraftProcesses(File gameDir) {
        String marker = gameDir.getName().toLowerCase();
        String fullPathLower = gameDir.getAbsolutePath().toLowerCase();
        long currentPid = ProcessHandle.current().pid();
        int stopped = 0;

        for (ProcessHandle ph : ProcessHandle.allProcesses().toList()) {
            if (ph.pid() == currentPid) continue;
            String cmd = ph.info().command().orElse("").toLowerCase();
            String cmdLine = ph.info().commandLine().orElse("").toLowerCase();
            boolean isJava = cmd.endsWith("java.exe") || cmd.endsWith("javaw.exe")
                || cmd.endsWith("/java") || cmdLine.contains("java");
            if (isJava && (cmdLine.contains(fullPathLower) || cmdLine.contains(marker))) {
                if (ph.destroyForcibly()) {
                    stopped++;
                }
            }
        }
        return stopped;
    }

    /**
     * Elimina recursivamente los datos del launcher reportando progreso (status, progress [0..1]).
     */
    public static void deleteLauncherData(File gameDir, BiConsumer<String, Double> onProgress) throws IOException {
        if (gameDir == null || !gameDir.exists()) {
            if (onProgress != null) onProgress.accept("No se encontraron datos locales.", 1.0);
            return;
        }

        if (onProgress != null) onProgress.accept("Calculando archivos...", 0.0);
        long totalFiles;
        try (var stream = Files.walk(gameDir.toPath())) {
            totalFiles = Math.max(1L, stream.count());
        }

        AtomicLong deletedCount = new AtomicLong(0);
        if (onProgress != null) onProgress.accept("Borrando archivos...", 0.0);

        Files.walkFileTree(gameDir.toPath(), new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.deleteIfExists(file);
                if (onProgress != null) {
                    onProgress.accept("Borrando archivos...", Math.min(1.0, (double) deletedCount.incrementAndGet() / totalFiles));
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                if (exc != null) throw exc;
                Files.deleteIfExists(dir);
                if (onProgress != null) {
                    onProgress.accept("Borrando archivos...", Math.min(1.0, (double) deletedCount.incrementAndGet() / totalFiles));
                }
                return FileVisitResult.CONTINUE;
            }
        });
    }

    /**
     * Limpia las preferencias guardadas del launcher en java.util.prefs.
     */
    public static void clearPreferences() {
        try {
            Preferences.userNodeForPackage(MainController.class).clear();
            Preferences.userRoot().node("com/lfz/launcher").clear();
        } catch (Exception e) {
            System.err.println("No se pudieron limpiar las preferencias: " + e.getMessage());
        }
    }

    private static String encodePowerShell(String script) {
        return Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
    }

    /**
     * Consulta de forma segura el registro Uninstall de Windows sin usar Get-ItemProperty masivo (evita InvalidCastException).
     */
    public static UninstallEntry findWindowsUninstallEntry() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (!os.contains("win")) return null;

        String psQuery = String.join("\n",
            "$roots = @('HKCU:\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall', 'HKLM:\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall', 'HKLM:\\Software\\WOW6432Node\\Microsoft\\Windows\\CurrentVersion\\Uninstall')",
            "foreach ($r in $roots) {",
            "  if (Test-Path $r) {",
            "    foreach ($item in (Get-ChildItem $r -ErrorAction SilentlyContinue)) {",
            "      $dn = $item.GetValue('DisplayName')",
            "      if ($dn -like 'LFZ Launcher*') {",
            "        $scope = if ($r -like 'HKLM:*') { 'HKLM' } else { 'HKCU' }",
            "        $us = $item.GetValue('UninstallString')",
            "        Write-Output \"$scope|$($item.PSChildName)|$us\"",
            "        exit 0",
            "      }",
            "    }",
            "  }",
            "}"
        );

        try {
            Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", encodePowerShell(psQuery))
                .redirectErrorStream(true)
                .start();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.startsWith("HKLM|") || line.startsWith("HKCU|")) {
                        String[] parts = line.split("\\|", 3);
                        if (parts.length >= 2) {
                            boolean machineWide = "HKLM".equals(parts[0]);
                            String id = parts[1].trim();
                            String uninstallStr = parts.length > 2 ? parts[2].trim() : "";
                            p.waitFor();
                            return new UninstallEntry(id, uninstallStr, machineWide);
                        }
                    }
                }
            }
            p.waitFor();
        } catch (Exception e) {
            System.err.println("Error buscando entrada de desinstalación: " + e.getMessage());
        }
        return null;
    }

    /**
     * Lanza el desinstalador de Windows esperando primero a que el proceso actual del launcher termine
     * para liberar bloqueos de archivos en Program Files y solicitando elevación (UAC) si es HKLM.
     */
    public static boolean launchWindowsUninstaller() {
        UninstallEntry entry = findWindowsUninstallEntry();
        if (entry == null) {
            System.err.println("No se encontró LFZ Launcher instalado en el registro Uninstall de Windows.");
            return false;
        }

        long currentPid = ProcessHandle.current().pid();
        boolean isMsiGuid = entry.id.matches("^\\{[0-9A-Fa-f-]+\\}$");

        String psRun;
        if (isMsiGuid) {
            String verbPart = entry.machineWide ? " -Verb RunAs" : "";
            psRun = String.join("\n",
                "Wait-Process -Id " + currentPid + " -Timeout 15 -ErrorAction SilentlyContinue",
                "Start-Sleep -Milliseconds 300",
                "Start-Process 'msiexec.exe' -ArgumentList '/x', '" + entry.id + "', '/passive'" + verbPart
            );
        } else if (!entry.uninstallString.isEmpty()) {
            String escaped = entry.uninstallString.replace("'", "''");
            String verbPart = entry.machineWide ? " -Verb RunAs" : "";
            psRun = String.join("\n",
                "Wait-Process -Id " + currentPid + " -Timeout 15 -ErrorAction SilentlyContinue",
                "Start-Sleep -Milliseconds 300",
                "Start-Process 'cmd.exe' -ArgumentList '/c', '" + escaped + "'" + verbPart
            );
        } else {
            return false;
        }

        try {
            new ProcessBuilder("powershell.exe", "-NoProfile", "-WindowStyle", "Hidden", "-EncodedCommand", encodePowerShell(psRun)).start();
            return true;
        } catch (IOException e) {
            System.err.println("No se pudo iniciar el desinstalador de Windows: " + e.getMessage());
            return false;
        }
    }

    /**
     * Devuelve instrucciones claras para desinstalar el paquete del sistema en Linux según el formato usado.
     */
    public static String getLinuxUninstallHint() {
        if (System.getenv("APPIMAGE") != null && !System.getenv("APPIMAGE").isBlank()) {
            return "Se borraron los datos locales (~/.lfzlauncher). Para quitar la aplicación por completo, elimina el archivo .AppImage descargado.";
        }
        if (new File("/.flatpak-info").exists()) {
            return "Se borraron los datos locales. Para desinstalar el paquete Flatpak ejecuta:\nflatpak uninstall io.github.steykel.LFZLauncher";
        }
        if (new File("/etc/fedora-release").exists() || new File("/etc/redhat-release").exists()) {
            return "Se borraron los datos locales (~/.lfzlauncher). Para desinstalar el paquete RPM ejecuta:\nsudo dnf remove lfz-launcher";
        }
        return "Se borraron los datos locales (~/.lfzlauncher). Si instalaste un paquete .deb/.rpm, desinstálalo con tu gestor (sudo apt remove lfz-launcher o sudo dnf remove lfz-launcher).";
    }
}

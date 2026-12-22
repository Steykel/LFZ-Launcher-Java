package com.lfz.services;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

public class ModManagerService {
    
    public static class LocalMod {
        public File file;
        public String name;
        public boolean enabled;
        
        public LocalMod(File file) {
            this.file = file;
            this.name = file.getName();
            this.enabled = !name.endsWith(".disabled");
        }
        
        @Override
        public String toString() {
            return name;
        }
    }

    public static File getModsDirectory(String instanceName) {
        String safeName = instanceName.replaceAll("[^a-zA-Z0-9_-]", "_");
        File gameDir = com.lfz.utils.FileManager.getGameDirectory();
        File d = new File(gameDir, "instances/" + safeName + "/mods");
        if (!d.exists()) {
            d.mkdirs();
        }
        return d;
    }

    public static List<LocalMod> getInstalledMods(String instanceName) {
        List<LocalMod> list = new ArrayList<>();
        File dir = getModsDirectory(instanceName);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.getName().endsWith(".jar") || f.getName().endsWith(".jar.disabled")) {
                    list.add(new LocalMod(f));
                }
            }
        }
        return list;
    }

    public static void toggleMod(LocalMod mod) {
        String newName = mod.enabled ? mod.file.getName() + ".disabled" : mod.file.getName().replace(".disabled", "");
        File newFile = new File(mod.file.getParentFile(), newName);
        if (mod.file.renameTo(newFile)) {
            mod.file = newFile;
            mod.name = newName;
            mod.enabled = !mod.enabled;
        }
    }

    public static void deleteMod(LocalMod mod) {
        mod.file.delete();
    }

    // ---- Seguimiento de mods instalados desde Modrinth ----

    private static File getTrackingFile(String instanceName) {
        return new File(getModsDirectory(instanceName), ".installed_ids");
    }

    /**
     * Comprueba si un mod de Modrinth ya está instalado. Usa dos métodos:
     * 1. Archivo de seguimiento (.installed_ids) para mods instalados con este launcher.
     * 2. Coincidencia por nombre de archivo para mods instalados manualmente o antes
     *    de que existiera el sistema de seguimiento.
     *
     * @param modName Nombre del mod (ej. "Sodium"). Puede ser null para omitir la búsqueda por archivo.
     */
    public static boolean isModrinthModInstalled(String instanceName, String modId, String modName) {
        // Método 1: archivo de seguimiento (ahora verifica que el archivo físico realmente exista)
        File tracking = getTrackingFile(instanceName);
        if (tracking.exists()) {
            try {
                List<String> validLines = new ArrayList<>();
                boolean fileChanged = false;
                boolean found = false;

                for (String line : java.nio.file.Files.readAllLines(tracking.toPath())) {
                    String[] parts = line.split(":", 2);
                    String id = parts[0];
                    String fileName = parts.length > 1 ? parts[1] : null;

                    if (fileName != null) {
                        File modFile = new File(getModsDirectory(instanceName), fileName);
                        if (modFile.exists()) {
                            validLines.add(line);
                            if (id.trim().equals(modId)) found = true;
                        } else {
                            // El archivo fue borrado por el usuario, lo removemos del seguimiento
                            fileChanged = true;
                        }
                    } else {
                        // Legacy tracking (sin nombre de archivo). 
                        // Causa el bug de quedarse atascado para siempre si el usuario borra el mod.
                        // Solución: lo eliminamos del registro. Si el mod sigue ahí, la búsqueda por nombre 
                        // (Método 2) tal vez lo detecte. Si no lo detecta, el usuario podrá volver a bajarlo
                        // y se registrará con el formato nuevo correcto.
                        fileChanged = true;
                    }
                }

                if (fileChanged) {
                    java.nio.file.Files.write(tracking.toPath(), validLines);
                }

                if (found) return true;
            } catch (Exception e) { /* ignorar */ }
        }

        // Método 2: buscar por nombre de archivo (fallback para mods instalados manualmente o legacy)
        if (modName != null && !modName.isEmpty()) {
            String norm = modName.toLowerCase().replaceAll("[^a-z0-9]", "");
            File[] files = getModsDirectory(instanceName).listFiles();
            if (files != null) {
                for (File f : files) {
                    String fn = f.getName().toLowerCase().replaceAll("[^a-z0-9]", "");
                    if (fn.startsWith(norm)) return true;
                }
            }
        }
        return false;
    }

    /** Sobrecarga sin modName (solo revisa el archivo de seguimiento). */
    public static boolean isModrinthModInstalled(String instanceName, String modId) {
        return isModrinthModInstalled(instanceName, modId, null);
    }

    /**
     * Registra un project_id de Modrinth como instalado en la instancia.
     */
    public static void markModrinthInstalled(String instanceName, String modId, String fileName) {
        File tracking = getTrackingFile(instanceName);
        try {
            // Check if already in file to avoid duplicates
            if (tracking.exists()) {
                for (String line : java.nio.file.Files.readAllLines(tracking.toPath())) {
                    if (line.startsWith(modId + ":")) return;
                }
            }
            java.nio.file.Files.write(
                tracking.toPath(),
                (modId + ":" + fileName + System.lineSeparator()).getBytes(),
                java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.APPEND
            );
        } catch (Exception e) { e.printStackTrace(); }
    }
}

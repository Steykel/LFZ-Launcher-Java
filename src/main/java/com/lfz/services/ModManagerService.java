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
            return (enabled ? "[ON] " : "[OFF] ") + name;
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
        // Método 1: archivo de seguimiento
        File tracking = getTrackingFile(instanceName);
        if (tracking.exists()) {
            try {
                for (String line : java.nio.file.Files.readAllLines(tracking.toPath())) {
                    if (line.trim().equals(modId)) return true;
                }
            } catch (Exception e) { /* ignorar */ }
        }

        // Método 2: buscar por nombre de archivo (fallback para mods preexistentes)
        if (modName != null && !modName.isEmpty()) {
            // Normalizar: "Sodium Extra" -> "sodiumextra"
            String norm = modName.toLowerCase().replaceAll("[^a-z0-9]", "");
            File[] files = getModsDirectory(instanceName).listFiles();
            if (files != null) {
                for (File f : files) {
                    String fn = f.getName().toLowerCase().replaceAll("[^a-z0-9]", "");
                    // Comprobar si el archivo empieza con el nombre normalizado del mod
                    if (fn.startsWith(norm)) return true;
                }
            }
        }
        return false;
    }

    /** Sobrecar ga sin modName (solo revisa el archivo de seguimiento). */
    public static boolean isModrinthModInstalled(String instanceName, String modId) {
        return isModrinthModInstalled(instanceName, modId, null);
    }

    /**
     * Registra un project_id de Modrinth como instalado en la instancia.
     */
    public static void markModrinthInstalled(String instanceName, String modId) {
        if (isModrinthModInstalled(instanceName, modId)) return;
        File tracking = getTrackingFile(instanceName);
        try {
            java.nio.file.Files.write(
                tracking.toPath(),
                (modId + System.lineSeparator()).getBytes(),
                java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.APPEND
            );
        } catch (Exception e) { e.printStackTrace(); }
    }
}

package com.lfz.services;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import com.lfz.utils.FileManager;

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
        File d = new File(FileManager.getInstanceDirectory(instanceName), "mods");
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
     * 2. Coincidencia por nombre base de archivo para mods instalados manualmente o antes
     *    de que existiera el sistema de seguimiento.
     *
     * @param modName Nombre del mod (ej. "Sodium"). Puede ser null para omitir la búsqueda por archivo.
     */
    public static boolean isModrinthModInstalled(String instanceName, String modId, String modName) {
        // Método 1: archivo de seguimiento (verifica que el archivo físico realmente exista)
        File tracking = getTrackingFile(instanceName);
        if (tracking.exists()) {
            try {
                List<String> validLines = new ArrayList<>();
                boolean fileChanged = false;
                boolean found = false;

                for (String line : Files.readAllLines(tracking.toPath(), StandardCharsets.UTF_8)) {
                    String[] parts = line.split(":", 2);
                    String id = parts[0];
                    String fileName = parts.length > 1 ? parts[1] : null;

                    if (fileName != null) {
                        File modFile = new File(getModsDirectory(instanceName), fileName);
                        if (modFile.exists()) {
                            validLines.add(line);
                            if (id.trim().equals(modId)) found = true;
                        } else {
                            fileChanged = true;
                        }
                    } else {
                        fileChanged = true;
                    }
                }

                if (fileChanged) {
                    Files.write(tracking.toPath(), validLines, StandardCharsets.UTF_8);
                }

                if (found) return true;
            } catch (Exception e) { /* ignorar */ }
        }

        // Método 2: buscar por nombre base de archivo (sin sufijos de versión/loader para evitar falsos positivos)
        if (modName != null && !modName.isEmpty()) {
            String norm = modName.toLowerCase().replaceAll("[^a-z0-9]", "");
            File[] files = getModsDirectory(instanceName).listFiles();
            if (files != null && !norm.isEmpty()) {
                for (File f : files) {
                    String rawName = f.getName().toLowerCase()
                        .replaceFirst("\\.jar(\\.disabled)?$", "")
                        .replaceFirst("[-_](fabric|forge|neoforge|mc)?[-_]?v?\\d.*$", "");
                    String fn = rawName.replaceAll("[^a-z0-9]", "");
                    if (fn.equals(norm)) return true;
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
            if (tracking.exists()) {
                for (String line : Files.readAllLines(tracking.toPath(), StandardCharsets.UTF_8)) {
                    if (line.startsWith(modId + ":")) return;
                }
            }
            Files.write(
                tracking.toPath(),
                (modId + ":" + fileName + System.lineSeparator()).getBytes(StandardCharsets.UTF_8),
                java.nio.file.StandardOpenOption.CREATE,
                java.nio.file.StandardOpenOption.APPEND
            );
        } catch (Exception e) { e.printStackTrace(); }
    }
}

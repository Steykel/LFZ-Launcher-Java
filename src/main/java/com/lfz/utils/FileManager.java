package com.lfz.utils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;

public class FileManager {
    // Aquí definimos el nombre de tu carpeta personalizada
    public static final String APP_NAME = ".lfzlauncher";

    /**
     * Obtiene el directorio donde se guardarán las instancias, mods y assets del juego.
     * Si no existe, lo crea automáticamente.
     */
    public static File getGameDirectory() {
        String customDir = System.getenv("LFZ_GAME_DIR");
        if (customDir != null && !customDir.isBlank()) {
            File overrideDir = new File(customDir.trim());
            if (!overrideDir.exists()) overrideDir.mkdirs();
            return overrideDir;
        }

        String userHome = System.getProperty("user.home");
        File gameDir;
        
        String os = System.getProperty("os.name").toLowerCase();
        
        // Detectar si estamos en Windows
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            if (appData != null) {
                gameDir = new File(appData, APP_NAME);
            } else {
                gameDir = new File(userHome, APP_NAME);
            }
        } 
        // Detectar si estamos en Mac
        else if (os.contains("mac")) {
            gameDir = new File(userHome, "Library/Application Support/" + APP_NAME);
        } 
        // Para Linux u otros SO
        else {
            gameDir = new File(userHome, APP_NAME);
        }
        
        // Crear la carpeta física si no existe aún
        if (!gameDir.exists()) {
            boolean created = gameDir.mkdirs();
            if (created) {
                System.out.println("Nueva carpeta de launcher creada en: " + gameDir.getAbsolutePath());
            }
        }
        
        return gameDir;
    }

    /**
     * Normaliza el nombre de una instancia para usarlo de forma segura como nombre de carpeta.
     */
    public static String sanitizeInstanceName(String instanceName) {
        if (instanceName == null || instanceName.trim().isEmpty()) {
            return "default_instance";
        }
        String sanitized = instanceName.trim().replaceAll("[^a-zA-Z0-9_-]", "_");
        return sanitized.isEmpty() ? "default_instance" : sanitized;
    }

    /**
     * Devuelve el directorio físico de una instancia dentro de .lfzlauncher/instances.
     */
    public static File getInstanceDirectory(String instanceName) {
        return new File(getGameDirectory(), "instances/" + sanitizeInstanceName(instanceName));
    }

    /**
     * Resuelve una ruta relativa garantizando que permanezca dentro de baseDir (prevención de Zip Slip / Path Traversal).
     */
    public static File resolveSafeChild(File baseDir, String relativePath) throws IOException {
        Path basePath = baseDir.toPath().toAbsolutePath().normalize();
        Path targetPath = basePath.resolve(relativePath).normalize();
        if (!targetPath.startsWith(basePath)) {
            throw new IOException("Ruta fuera del directorio permitido: " + relativePath);
        }
        return targetPath.toFile();
    }

    /**
     * Borra recursivamente un directorio y todo su contenido.
     */
    public static void deleteDirectory(File dir) {
        if (dir.exists()) {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File file : files) {
                    if (file.isDirectory()) {
                        deleteDirectory(file);
                    } else {
                        file.delete();
                    }
                }
            }
            dir.delete();
        }
    }
}
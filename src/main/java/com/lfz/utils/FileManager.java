package com.lfz.utils;

import java.io.File;

public class FileManager {
    // Aquí definimos el nombre de tu carpeta personalizada
    public static final String APP_NAME = ".lfzlauncher";

    /**
     * Obtiene el directorio donde se guardarán las instancias, mods y assets del juego.
     * Si no existe, lo crea automáticamente.
     */
    public static File getGameDirectory() {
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
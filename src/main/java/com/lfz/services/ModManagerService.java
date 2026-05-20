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
}

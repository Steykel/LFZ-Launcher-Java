# -*- coding: utf-8 -*-
import os

# 1. Create ModManagerService
mod_manager_code = '''package com.lfz.services;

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
        Path p = Paths.get(System.getProperty("user.home"), "AppData", "Roaming", ".minecraft_lfz", "instances", instanceName, "mods");
        File d = p.toFile();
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
'''
with open('src/main/java/com/lfz/services/ModManagerService.java', 'w', encoding='utf-8') as f:
    f.write(mod_manager_code)

print("ModManagerService created.")

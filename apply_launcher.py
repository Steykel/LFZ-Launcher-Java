import os
code='''package com.lfz.services;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import com.lfz.utils.VersionParser;
import com.lfz.models.Instance;

public class MinecraftLauncherService {

    public static void launchMinecraft(File gameDir, String username, Instance instance) {
        String version = instance.getVersion();
        System.out.println("Iniciando preparacion para lanzar " + instance.getName() + " (" + instance.getType() + ") - v" + version);
        
        try {
            // Siempre necesitamos la base vanilla de Mojang
            MojangDownloader.downloadGame(gameDir, version);
            
            // Si es Fabric, bajamos el profile.json
            String finalVersionId = version; // Usado para carpetas 'versions/X'
            if ("FABRIC".equals(instance.getType())) {
                finalVersionId = "fabric-" + version;
                File reqDir = new File(gameDir, "versions/" + finalVersionId);
                reqDir.mkdirs();
                File fjson = new File(reqDir, finalVersionId + ".json");
                if (!fjson.exists()) {
                    System.out.println("Bajando profile de Fabric...");
                    String url = FabricDownloader.getFabricProfileUrl(version);
                    try (InputStream in = new URL(url).openStream()) {
                        Files.copy(in, fjson.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    }
                }
                
                // Tambien descargar las libs de fabric
                FabricLibDownloader.download(gameDir, finalVersionId);
            }

            File instanceDir = new File(gameDir, "instances/" + instance.getName().replaceAll("[^a-zA-Z0-9_-]", "_"));
            if (!instanceDir.exists()) instanceDir.mkdirs();

            List<String> command = new ArrayList<>();
            command.add("java");
            command.add("-Xmx" + instance.getRam());
            
            // Nativos (usamos la version vanilla incluso si es fabric)
            File nativesDir = new File(gameDir, "versions/" + version + "/natives");
            if (!nativesDir.exists()) nativesDir.mkdirs();
            command.add("-Djava.library.path=" + nativesDir.getAbsolutePath());
            
            command.add("-cp");
            
            // Construir classpath. Si es Fabric, agregamos vanilla.jar, fabric.json dependencias.
            List<String> libVanilla = VersionParser.getLibraries(gameDir, version);
            List<String> cpFiles = new ArrayList<>(libVanilla);
            
            if ("FABRIC".equals(instance.getType())) {
                List<String> libFabric = VersionParser.getLibraries(gameDir, finalVersionId);
                for(String fLib : libFabric) {
                    if (!cpFiles.contains(fLib)) cpFiles.add(fLib);
                }
            }
            
            String classPathUnido = String.join(File.pathSeparator, cpFiles);
            command.add(classPathUnido);
            
            // Clase principal
            if ("FABRIC".equals(instance.getType())) {
                command.add(VersionParser.getMainClass(gameDir, finalVersionId));
            } else {
                command.add(VersionParser.getMainClass(gameDir, version));
            }
            
            command.add("--username");
            command.add(username != null && !username.isEmpty() ? username : "PlayerLFZ");
            command.add("--version");
            command.add(instance.getName());
            command.add("--gameDir");
            command.add(instanceDir.getAbsolutePath());
            command.add("--assetsDir");
            command.add(new File(gameDir, "assets").getAbsolutePath());
            command.add("--assetIndex");
            command.add("5"); // Esto deberia leerse de json pero lo omitimos por el momento
            command.add("--uuid");
            command.add("00000000-0000-0000-0000-000000000000");
            command.add("--accessToken");
            command.add("0");

            ProcessBuilder pb = new ProcessBuilder(command);
            pb.directory(instanceDir); 
            pb.redirectErrorStream(true); 

            System.out.println("!Ejecutando proceso!");
            Process process = pb.start();
            
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                System.out.println("[Minecraft] " + line);
            }
            
            System.out.println("Cerrado con codigo: " + process.waitFor());

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
'''
with open('src/main/java/com/lfz/services/MinecraftLauncherService.java', 'w', encoding='utf-8') as f:
    f.write(code)

code_lib = '''package com.lfz.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.io.FileReader;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public class FabricLibDownloader {
    public static void download(File gameDir, String profileName) throws Exception {
        File jsonFile = new File(gameDir, "versions/" + profileName + "/" + profileName + ".json");
        if (!jsonFile.exists()) return;
        
        FileReader reader = new FileReader(jsonFile);
        JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
        reader.close();
        
        if (root.has("libraries")) {
            JsonArray libs = root.getAsJsonArray("libraries");
            for (JsonElement e : libs) {
                JsonObject lib = e.getAsJsonObject();
                if (lib.has("name") && lib.has("url")) {
                    String name = lib.get("name").getAsString();
                    String baseUrl = lib.get("url").getAsString();
                    String[] parts = name.split(":");
                    if(parts.length >= 3) {
                        String pkg = parts[0].replace('.', '/');
                        String relPath = pkg + "/" + parts[1] + "/" + parts[2] + "/" + parts[1] + "-" + parts[2] + ".jar";
                        String finalUrl = baseUrl + relPath;
                        
                        File targetFile = new File(gameDir, "libraries/" + relPath);
                        if (!targetFile.exists()) {
                            targetFile.getParentFile().mkdirs();
                            System.out.println("  -> Bajando libreria fabric: " + targetFile.getName());
                            try (InputStream in = new URL(finalUrl).openStream()) {
                                Files.copy(in, targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                            } catch (Exception ex) {
                                // Ignorar minor err
                            }
                        }
                    }
                }
            }
        }
    }
}
'''
with open('src/main/java/com/lfz/services/FabricLibDownloader.java', 'w', encoding='utf-8') as f:
    f.write(code_lib)
print("Updated Launcher & Extracted Fabric Libs")

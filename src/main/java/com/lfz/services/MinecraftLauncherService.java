package com.lfz.services;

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
            
            // Construir classpath. Si es Fabric, eliminamos duplicados como diferentes versiones de ASM
            java.util.Map<String, String> unicas = new java.util.LinkedHashMap<>();
            java.util.function.Consumer<String> addUniqueLib = (pathStr) -> {
                File f = new File(pathStr);
                String absolutePath = f.getAbsolutePath();
                if (absolutePath.contains(File.separator + "libraries" + File.separator)) {
                    File versionDir = f.getParentFile();
                    if (versionDir != null && versionDir.getParentFile() != null) {
                        File artifactDir = versionDir.getParentFile();
                        unicas.put(artifactDir.getAbsolutePath(), absolutePath);
                        return;
                    }
                }
                unicas.put(absolutePath, absolutePath);
            };

            List<String> libVanilla = VersionParser.getLibraries(gameDir, version);
            for(String vLib : libVanilla) addUniqueLib.accept(vLib);
            
            if ("FABRIC".equals(instance.getType())) {
                List<String> libFabric = VersionParser.getLibraries(gameDir, finalVersionId);
                for(String fLib : libFabric) addUniqueLib.accept(fLib);
            }
            
            String classPathUnido = String.join(File.pathSeparator, unicas.values());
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

import re

with open('src/main/java/com/lfz/services/MinecraftLauncherService.java', 'r', encoding='utf-8') as f:
    text = f.read()

old_block = r'''            // Construir classpath. Si es Fabric, agregamos vanilla.jar, fabric.json dependencias.
            List<String> libVanilla = VersionParser.getLibraries(gameDir, version);
            List<String> cpFiles = new ArrayList<\>\(libVanilla\);
            
            if \("FABRIC"\.equals\(instance\.getType\(\)\)\) \{
                List<String> libFabric = VersionParser.getLibraries\(gameDir, finalVersionId\);
                for\(String fLib : libFabric\) \{
                    if \(!cpFiles\.contains\(fLib\)\) cpFiles\.add\(fLib\);
                \}
            \}
            
            String classPathUnido = String\.join\(File\.pathSeparator, cpFiles\);'''

new_block = '''            // Construir classpath. Si es Fabric, agregamos vanilla.jar, fabric.json dependencias.
            java.util.Map<String, String> unicas = new java.util.LinkedHashMap<>();
            
            java.util.function.Consumer<String> addUniqueLib = (pathStr) -> {
                File f = new File(pathStr);
                String absolutePath = f.getAbsolutePath();
                // Si es una librer√a, indexamos por la carpeta de la librer√a ignorando la versi√≥n.
                if (absolutePath.contains(File.separator + "libraries" + File.separator)) {
                    File p = f.getParentFile();
                    if (p != null && p.getParentFile() != null) {
                        unicas.put(p.getParentFile().getAbsolutePath(), absolutePath);
                        return;
                    }
                }
                // Si es el .jar del juego u otro archivo extra√±o, lo indexamos normal.
                unicas.put(absolutePath, absolutePath);
            };

            for(String vLib : VersionParser.getLibraries(gameDir, version)) {
                addUniqueLib.accept(vLib);
            }
            
            if ("FABRIC".equals(instance.getType())) {
                for(String fLib : VersionParser.getLibraries(gameDir, finalVersionId)) {
                    addUniqueLib.accept(fLib);
                }
            }
            
            String classPathUnido = String.join(File.pathSeparator, unicas.values());'''

text = re.sub(old_block, new_block, text)

with open('src/main/java/com/lfz/services/MinecraftLauncherService.java', 'w', encoding='utf-8') as f:
    f.write(text)

print("Patched!")

package com.lfz.services;

import com.lfz.models.Instance;
import com.lfz.models.InstanceStore;
import com.lfz.utils.FileManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.image.Image;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Gestiona la descarga, extracción, guardado y caché visual de los iconos de cada instancia.
 */
public class InstanceIconService {

    private static final String USER_AGENT = "LFZ-Launcher/1.3.24";
    private static final Map<String, Image> MEMORY_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> AUTO_FETCH_ATTEMPTED = ConcurrentHashMap.newKeySet();

    public static File getDefaultIconFile(String instanceName) {
        return new File(FileManager.getInstanceDirectory(instanceName), "icon.png");
    }

    public static String saveIconFromUrl(String instanceName, String iconUrl) {
        if (instanceName == null || iconUrl == null || iconUrl.isBlank()) return null;
        String cleanUrl = iconUrl.trim();
        String result = downloadAndWritePng(instanceName, cleanUrl);
        if (result == null && !cleanUrl.contains("images.weserv.nl")) {
            try {
                String transcoded = "https://images.weserv.nl/?url="
                    + URLEncoder.encode(cleanUrl, StandardCharsets.UTF_8) + "&output=png";
                result = downloadAndWritePng(instanceName, transcoded);
            } catch (Exception ignored) {}
        }
        return result;
    }

    private static String downloadAndWritePng(String instanceName, String fetchUrl) {
        try {
            HttpURLConnection conn = (HttpURLConnection) URI.create(fetchUrl).toURL().openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            try {
                if (conn.getResponseCode() != 200) return null;
                File target = getDefaultIconFile(instanceName);
                if (target.getParentFile() != null) target.getParentFile().mkdirs();
                try (InputStream in = conn.getInputStream()) {
                    BufferedImage img = ImageIO.read(in);
                    if (img != null) {
                        ImageIO.write(img, "png", target);
                        invalidateCache(instanceName, target.getAbsolutePath());
                        return target.getAbsolutePath();
                    }
                }
            } finally {
                conn.disconnect();
            }
        } catch (Exception e) {
            System.err.println("[InstanceIcon] No se pudo guardar icono desde URL: " + e.getMessage());
        }
        return null;
    }

    public static String saveIconFromFile(String instanceName, File sourceFile) {
        if (instanceName == null || sourceFile == null || !sourceFile.exists()) return null;
        try {
            File target = getDefaultIconFile(instanceName);
            if (target.getParentFile() != null) target.getParentFile().mkdirs();
            BufferedImage img = ImageIO.read(sourceFile);
            if (img != null) {
                ImageIO.write(img, "png", target);
            } else {
                Files.copy(sourceFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            invalidateCache(instanceName, target.getAbsolutePath());
            return target.getAbsolutePath();
        } catch (Exception e) {
            System.err.println("[InstanceIcon] Error guardando icono personalizado: " + e.getMessage());
            return null;
        }
    }

    public static String extractIconFromArchive(File archiveFile, File targetDir, ModpackManagerService.ModpackFormat format) {
        if (archiveFile == null || !archiveFile.exists() || targetDir == null) return null;
        try (ZipFile zip = new ZipFile(archiveFile, StandardCharsets.UTF_8)) {
            String iconKey = null;
            if (format == ModpackManagerService.ModpackFormat.PRISM_MMC) {
                Enumeration<? extends ZipEntry> cfgEntries = zip.entries();
                while (cfgEntries.hasMoreElements()) {
                    ZipEntry e = cfgEntries.nextElement();
                    if (!e.isDirectory() && (e.getName().equals("instance.cfg") || e.getName().endsWith("/instance.cfg"))) {
                        try (InputStream is = zip.getInputStream(e)) {
                            String cfg = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                            for (String line : cfg.split("\\R")) {
                                if (line.startsWith("iconKey=")) {
                                    iconKey = line.substring("iconKey=".length()).trim();
                                    break;
                                }
                            }
                        }
                        break;
                    }
                }
            }

            String[] candidates = iconKey != null && !iconKey.isBlank()
                ? new String[] { iconKey + ".png", iconKey + ".jpg", "icon.png", "overrides/icon.png", ".minecraft/icon.png", "minecraft/icon.png" }
                : new String[] { "icon.png", "overrides/icon.png", ".minecraft/icon.png", "minecraft/icon.png" };

            ZipEntry found = null;
            for (String c : candidates) {
                found = zip.getEntry(c);
                if (found != null && !found.isDirectory()) break;
            }
            if (found == null) {
                Enumeration<? extends ZipEntry> en = zip.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (e.isDirectory()) continue;
                    String lower = e.getName().toLowerCase();
                    if (lower.endsWith("/icon.png") || (iconKey != null && !iconKey.isBlank() && lower.endsWith("/" + iconKey.toLowerCase() + ".png"))) {
                        found = e;
                        break;
                    }
                }
            }
            if (found == null) return null;

            File outFile = new File(targetDir, "icon.png");
            if (outFile.getParentFile() != null) outFile.getParentFile().mkdirs();
            try (InputStream in = zip.getInputStream(found)) {
                BufferedImage img = ImageIO.read(in);
                if (img != null) {
                    ImageIO.write(img, "png", outFile);
                } else {
                    Files.copy(in, outFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            invalidateCache(targetDir.getName(), outFile.getAbsolutePath());
            return outFile.getAbsolutePath();
        } catch (Exception e) {
            System.err.println("[InstanceIcon] No se pudo extraer icono del archivo: " + e.getMessage());
            return null;
        }
    }

    public static void invalidateCache(String instanceName, String path) {
        if (path != null) MEMORY_CACHE.remove("file:" + path);
        if (instanceName != null) {
            MEMORY_CACHE.remove("file:" + getDefaultIconFile(instanceName).getAbsolutePath());
        }
    }

    public static Image resolveInstanceImage(Instance inst) {
        if (inst == null) {
            return getFallbackBadgeImage("VANILLA");
        }
        String customPath = inst.getIconPath();
        if (customPath != null && !customPath.isBlank()) {
            File f = new File(customPath);
            if (f.exists() && f.isFile()) {
                return MEMORY_CACHE.computeIfAbsent("file:" + f.getAbsolutePath(),
                    k -> new Image(f.toURI().toString(), 96, 96, true, true, false));
            }
        }
        File defaultIcon = getDefaultIconFile(inst.getName());
        if (defaultIcon.exists() && defaultIcon.isFile()) {
            return MEMORY_CACHE.computeIfAbsent("file:" + defaultIcon.getAbsolutePath(),
                k -> new Image(defaultIcon.toURI().toString(), 96, 96, true, true, false));
        }
        return getFallbackBadgeImage(inst.getType());
    }

    /**
     * Para instancias de modpack instaladas previamente sin icono guardado, intenta recuperar
     * su icono real desde Modrinth en segundo plano (una vez por sesion).
     */
    public static void fetchMissingModpackIconAsync(Instance inst, Runnable onUpdated) {
        if (inst == null || inst.getName() == null || inst.getName().isBlank()) return;
        if (inst.getIconPath() != null && new File(inst.getIconPath()).exists()) return;
        if (getDefaultIconFile(inst.getName()).exists()) return;

        if (!AUTO_FETCH_ATTEMPTED.add(inst.getName())) return;

        Thread t = new Thread(() -> {
            try {
                String cleanQuery = inst.getName().replace('_', ' ').replace('-', ' ').trim();
                List<ModpackManagerService.ModpackResult> hits = ModpackManagerService.searchModpacks(cleanQuery, null);
                if (hits == null || hits.isEmpty()) return;

                String normTarget = inst.getName().toLowerCase().replaceAll("[^a-z0-9]", "");
                ModpackManagerService.ModpackResult best = null;
                for (ModpackManagerService.ModpackResult hit : hits) {
                    if (hit.iconUrl == null || hit.iconUrl.isBlank()) continue;
                    String normHit = hit.name.toLowerCase().replaceAll("[^a-z0-9]", "");
                    if (normHit.equals(normTarget) || normTarget.startsWith(normHit) || normHit.startsWith(normTarget)) {
                        best = hit;
                        break;
                    }
                }
                if (best == null) return;

                String saved = saveIconFromUrl(inst.getName(), best.iconUrl);
                if (saved != null) {
                    inst.setIconPath(saved);
                    List<Instance> stored = InstanceStore.loadInstances();
                    boolean updatedStored = false;
                    for (Instance s : stored) {
                        if (s.getName().equals(inst.getName())) {
                            s.setIconPath(saved);
                            updatedStored = true;
                            break;
                        }
                    }
                    if (updatedStored) InstanceStore.saveInstances(stored);
                    if (onUpdated != null) Platform.runLater(onUpdated);
                }
            } catch (Exception ignored) {}
        }, "instance-icon-autofetch");
        t.setDaemon(true);
        t.start();
    }

    private static Image getFallbackBadgeImage(String type) {
        String key = (type == null ? "VANILLA" : type.trim().toUpperCase());
        return MEMORY_CACHE.computeIfAbsent("fallback:" + key, k -> buildFallbackBadge(key));
    }

    private static Image buildFallbackBadge(String loaderType) {
        int size = 72;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        Color topColor;
        Color bottomColor;
        String label;
        switch (loaderType) {
            case "FABRIC":
                topColor = new Color(0x47, 0x3f, 0x33);
                bottomColor = new Color(0x28, 0x23, 0x1c);
                label = "F";
                break;
            case "OPTIFINE":
                topColor = new Color(0xE6, 0x39, 0x46);
                bottomColor = new Color(0x9b, 0x17, 0x24);
                label = "OF";
                break;
            case "FORGE":
                topColor = new Color(0xc7, 0x6b, 0x28);
                bottomColor = new Color(0x73, 0x3a, 0x14);
                label = "FG";
                break;
            case "NEOFORGE":
                topColor = new Color(0xd9, 0x54, 0x2b);
                bottomColor = new Color(0x7d, 0x2a, 0x13);
                label = "NF";
                break;
            default:
                topColor = new Color(0x3a, 0x7d, 0x44);
                bottomColor = new Color(0x1f, 0x47, 0x25);
                label = "MC";
                break;
        }

        g.setPaint(new GradientPaint(0, 0, topColor, 0, size, bottomColor));
        g.fillRoundRect(0, 0, size, size, 16, 16);

        g.setColor(new Color(255, 255, 255, 34));
        g.drawRoundRect(0, 0, size - 1, size - 1, 16, 16);

        g.setColor(Color.WHITE);
        g.setFont(new Font("Segoe UI", Font.BOLD, label.length() > 1 ? 26 : 32));
        FontMetrics fm = g.getFontMetrics();
        int tx = (size - fm.stringWidth(label)) / 2;
        int ty = ((size - fm.getHeight()) / 2) + fm.getAscent();
        g.drawString(label, tx, ty);
        g.dispose();

        return SwingFXUtils.toFXImage(img, null);
    }
}

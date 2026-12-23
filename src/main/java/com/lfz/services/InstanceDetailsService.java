package com.lfz.services;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.lfz.models.Instance;
import com.lfz.utils.FileManager;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.image.Image;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Lee metadatos reales locales (mods activos, ultimo mundo, capturas) y carga
 * renders isometricos de skin para la vista Inicio sin bloquear la UI.
 */
public class InstanceDetailsService {

    private static final String USER_AGENT = "LFZ-Launcher/1.3.24";
    private static final String STEVE_UUID = "8667ba71b85a4004af54457a9734eed7";
    private static final Map<String, Image> SKIN_BUST_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Image> AVATAR_CACHE = new ConcurrentHashMap<>();

    public static class MojangSkinData {
        public final BufferedImage skin;
        public final boolean slim;
        public final String resolvedUuid;

        public MojangSkinData(BufferedImage skin, boolean slim, String resolvedUuid) {
            this.skin = skin;
            this.slim = slim;
            this.resolvedUuid = resolvedUuid;
        }
    }

    public static class InstanceSummary {
        public final int enabledMods;
        public final int totalMods;
        public final String lastWorldName;
        public final String lastWorldWhen;
        public final String javaVersion;

        public InstanceSummary(int enabledMods, int totalMods, String lastWorldName, String lastWorldWhen, String javaVersion) {
            this.enabledMods = enabledMods;
            this.totalMods = totalMods;
            this.lastWorldName = lastWorldName;
            this.lastWorldWhen = lastWorldWhen;
            this.javaVersion = javaVersion;
        }
    }

    public static InstanceSummary readSummary(Instance inst) {
        if (inst == null) {
            return new InstanceSummary(0, 0, null, null, "21");
        }
        File instDir = FileManager.getInstanceDirectory(inst.getName());

        int enabled = 0;
        int total = 0;
        File modsDir = new File(instDir, "mods");
        if (modsDir.exists() && modsDir.isDirectory()) {
            File[] modFiles = modsDir.listFiles();
            if (modFiles != null) {
                for (File f : modFiles) {
                    if (!f.isFile()) continue;
                    String n = f.getName();
                    if (n.endsWith(".jar")) {
                        enabled++;
                        total++;
                    } else if (n.endsWith(".jar.disabled")) {
                        total++;
                    }
                }
            }
        }

        String worldName = null;
        String worldWhen = null;
        File savesDir = new File(instDir, "saves");
        if (savesDir.exists() && savesDir.isDirectory()) {
            File[] worlds = savesDir.listFiles(File::isDirectory);
            if (worlds != null && worlds.length > 0) {
                File latest = null;
                long latestTs = -1;
                for (File w : worlds) {
                    File levelDat = new File(w, "level.dat");
                    long ts = levelDat.exists() ? levelDat.lastModified() : w.lastModified();
                    if (ts > latestTs) {
                        latestTs = ts;
                        latest = w;
                    }
                }
                if (latest != null) {
                    worldName = latest.getName();
                    worldWhen = formatRelativeTime(latestTs);
                }
            }
        }

        String javaVer = JavaManagerService.getRequiredJavaVersion(inst.getVersion());
        if (javaVer == null || javaVer.isBlank()) javaVer = "21";

        return new InstanceSummary(enabled, total, worldName, worldWhen, javaVer);
    }

    private static String formatRelativeTime(long timestampMs) {
        if (timestampMs <= 0) return "";
        long diffMs = Math.max(0, System.currentTimeMillis() - timestampMs);
        long days = diffMs / (1000L * 60 * 60 * 24);
        if (days == 0) return "hoy";
        if (days == 1) return "ayer";
        return "hace " + days + " d";
    }

    public static List<File> getRecentScreenshots(String instanceName, int limit) {
        List<File> result = new ArrayList<>();
        if (instanceName == null || instanceName.isBlank() || limit <= 0) return result;

        File shotsDir = new File(FileManager.getInstanceDirectory(instanceName), "screenshots");
        if (!shotsDir.exists() || !shotsDir.isDirectory()) return result;

        File[] files = shotsDir.listFiles(f -> {
            if (!f.isFile()) return false;
            String n = f.getName().toLowerCase();
            return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg");
        });
        if (files == null || files.length == 0) return result;

        Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
        for (int i = 0; i < Math.min(limit, files.length); i++) {
            result.add(files[i]);
        }
        return result;
    }

    public static File getScreenshotsDirectory(String instanceName) {
        return new File(FileManager.getInstanceDirectory(instanceName), "screenshots");
    }

    public static void invalidateLocalSkinCache() {
        SKIN_BUST_CACHE.keySet().removeIf(k -> k.startsWith("local:"));
    }

    public static void invalidatePlayerSkinCache(String uuidOrUsername) {
        if (uuidOrUsername == null || uuidOrUsername.isBlank()) return;
        String clean = uuidOrUsername.trim();
        SKIN_BUST_CACHE.remove(clean);
        SKIN_BUST_CACHE.remove("mojang:" + clean);
        AVATAR_CACHE.remove(clean);
        AVATAR_CACHE.remove("mojang:" + clean);
    }

    public static void loadSkinBustAsync(String uuidOrUsername, boolean preferLocalOfflineSkin, Consumer<Image> onLoaded) {
        if (preferLocalOfflineSkin && AuthlibInjectorService.hasCustomLocalSkin()) {
            File skinFile = AuthlibInjectorService.getSavedSkinFile();
            boolean slim = AuthlibInjectorService.isSlimModel();
            String localKey = "local:" + skinFile.lastModified() + ":" + slim;
            Image cachedLocal = SKIN_BUST_CACHE.get(localKey);
            if (cachedLocal != null) {
                Platform.runLater(() -> onLoaded.accept(cachedLocal));
                return;
            }
            Thread t = new Thread(() -> {
                Image img = MinecraftSkinRenderer.renderWaistUp3DFx(skinFile, slim);
                if (img != null) {
                    SKIN_BUST_CACHE.put(localKey, img);
                    Platform.runLater(() -> onLoaded.accept(img));
                }
            }, "local-skin-3d-render");
            t.setDaemon(true);
            t.start();
            return;
        }
        loadSkinBustAsync(uuidOrUsername, onLoaded);
    }

    public static void loadSkinBustAsync(String uuidOrUsername, Consumer<Image> onLoaded) {
        String key = (uuidOrUsername == null || uuidOrUsername.isBlank()) ? STEVE_UUID : uuidOrUsername.trim();
        String cacheKey = "mojang:" + key;
        Image cached = SKIN_BUST_CACHE.get(cacheKey);
        if (cached != null) {
            Platform.runLater(() -> onLoaded.accept(cached));
            return;
        }

        Thread t = new Thread(() -> {
            Image img = null;
            MojangSkinData mojang = fetchMojangSkin(key);
            if (mojang != null && mojang.skin != null) {
                img = MinecraftSkinRenderer.renderWaistUp3DFx(mojang.skin, mojang.slim);
                Image avatar = MinecraftSkinRenderer.renderHeadAvatarFx(mojang.skin, 64);
                if (avatar != null) {
                    AVATAR_CACHE.put(cacheKey, avatar);
                }
            }
            if (img == null) {
                img = fetchWaistUpRender(key);
            }
            if (img == null && !STEVE_UUID.equals(key)) {
                img = SKIN_BUST_CACHE.computeIfAbsent("mojang:" + STEVE_UUID, k -> fetchWaistUpRender(STEVE_UUID));
            }
            if (img != null) {
                SKIN_BUST_CACHE.put(cacheKey, img);
                Image finalImg = img;
                Platform.runLater(() -> onLoaded.accept(finalImg));
            }
        }, "skin-bust-loader");
        t.setDaemon(true);
        t.start();
    }

    public static void loadPremiumAvatarAsync(String uuidOrUsername, Consumer<Image> onLoaded) {
        String key = (uuidOrUsername == null || uuidOrUsername.isBlank()) ? STEVE_UUID : uuidOrUsername.trim();
        String cacheKey = "mojang:" + key;
        Image cached = AVATAR_CACHE.get(cacheKey);
        if (cached != null) {
            Platform.runLater(() -> onLoaded.accept(cached));
            return;
        }

        Thread t = new Thread(() -> {
            Image avatar = null;
            MojangSkinData mojang = fetchMojangSkin(key);
            if (mojang != null && mojang.skin != null) {
                avatar = MinecraftSkinRenderer.renderHeadAvatarFx(mojang.skin, 64);
            }
            if (avatar == null) {
                String targetId = (mojang != null && mojang.resolvedUuid != null) ? mojang.resolvedUuid : key.replace("-", "");
                String encoded = URLEncoder.encode(targetId, StandardCharsets.UTF_8).replace("+", "%20");
                String[] faceUrls = {
                    "https://nmsr.nickac.dev/face/" + encoded,
                    "https://mc-heads.net/avatar/" + encoded + "/64"
                };
                for (String faceUrl : faceUrls) {
                    BufferedImage raw = downloadPng(faceUrl);
                    if (raw != null) {
                        avatar = SwingFXUtils.toFXImage(raw, null);
                        break;
                    }
                }
            }
            if (avatar != null) {
                AVATAR_CACHE.put(cacheKey, avatar);
                Image finalAvatar = avatar;
                Platform.runLater(() -> onLoaded.accept(finalAvatar));
            }
        }, "premium-avatar-loader");
        t.setDaemon(true);
        t.start();
    }

    /**
     * Descarga la skin oficial directamente desde Mojang sessionserver/api para no depender
     * de caches obsoletos ni APIs caidas (como Crafatar).
     */
    public static MojangSkinData fetchMojangSkin(String uuidOrUsername) {
        try {
            if (uuidOrUsername == null || uuidOrUsername.isBlank()) return null;
            String rawKey = uuidOrUsername.trim();
            String noDashes = rawKey.replace("-", "");
            String uuid = noDashes.matches("[0-9a-fA-F]{32}") ? noDashes.toLowerCase() : resolveUuidFromMojang(rawKey);
            if (uuid == null || uuid.isBlank()) return null;

            String profileJson = downloadText("https://sessionserver.mojang.com/session/minecraft/profile/" + uuid);
            if (profileJson == null || profileJson.isBlank()) return null;

            JsonObject profile = JsonParser.parseString(profileJson).getAsJsonObject();
            if (!profile.has("properties") || !profile.get("properties").isJsonArray()) return null;

            String encodedTextures = null;
            for (JsonElement el : profile.getAsJsonArray("properties")) {
                if (!el.isJsonObject()) continue;
                JsonObject prop = el.getAsJsonObject();
                if ("textures".equals(prop.has("name") ? prop.get("name").getAsString() : null)
                        && prop.has("value")) {
                    encodedTextures = prop.get("value").getAsString();
                    break;
                }
            }
            if (encodedTextures == null || encodedTextures.isBlank()) return null;

            String decoded = new String(Base64.getDecoder().decode(encodedTextures), StandardCharsets.UTF_8);
            JsonObject texRoot = JsonParser.parseString(decoded).getAsJsonObject();
            if (!texRoot.has("textures") || !texRoot.get("textures").isJsonObject()) return null;
            JsonObject textures = texRoot.getAsJsonObject("textures");
            if (!textures.has("SKIN") || !textures.get("SKIN").isJsonObject()) return null;

            JsonObject skinObj = textures.getAsJsonObject("SKIN");
            String skinUrl = skinObj.has("url") ? skinObj.get("url").getAsString() : null;
            if (skinUrl == null || skinUrl.isBlank()) return null;

            boolean slim = false;
            if (skinObj.has("metadata") && skinObj.get("metadata").isJsonObject()) {
                JsonObject meta = skinObj.getAsJsonObject("metadata");
                if (meta.has("model") && "slim".equalsIgnoreCase(meta.get("model").getAsString())) {
                    slim = true;
                }
            }

            BufferedImage rawPng = downloadPng(skinUrl);
            if (rawPng == null) return null;
            BufferedImage normalized = MinecraftSkinRenderer.normalizeAndValidateSkin(rawPng);
            return new MojangSkinData(normalized, slim, uuid);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String resolveUuidFromMojang(String username) {
        try {
            String encoded = URLEncoder.encode(username.trim(), StandardCharsets.UTF_8).replace("+", "%20");
            String json = downloadText("https://api.mojang.com/users/profiles/minecraft/" + encoded);
            if (json == null || json.isBlank()) return null;
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            return obj.has("id") ? obj.get("id").getAsString() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String downloadText(String urlStr) {
        try {
            HttpURLConnection conn = (HttpURLConnection) URI.create(urlStr).toURL().openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            try {
                if (conn.getResponseCode() != 200) return null;
                try (InputStream in = conn.getInputStream()) {
                    return new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
            } finally {
                conn.disconnect();
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Image fetchWaistUpRender(String playerKey) {
        try {
            String encoded = URLEncoder.encode(playerKey, StandardCharsets.UTF_8).replace("+", "%20");
            String[] endpoints = {
                "https://nmsr.nickac.dev/fullbody/" + encoded + "?no=cape&yaw=330",
                "https://visage.surgeplay.com/full/512/" + encoded + ".png?no=cape&y=-30"
            };
            for (String urlStr : endpoints) {
                BufferedImage raw = downloadPng(urlStr);
                if (raw != null) {
                    BufferedImage waistUp = cropWaistUpFlush(raw);
                    return SwingFXUtils.toFXImage(waistUp, null);
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static BufferedImage downloadPng(String urlStr) {
        try {
            HttpURLConnection conn = (HttpURLConnection) URI.create(urlStr).toURL().openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("User-Agent", USER_AGENT);
            try {
                if (conn.getResponseCode() != 200) return null;
                try (InputStream in = conn.getInputStream()) {
                    return ImageIO.read(in);
                }
            } finally {
                conn.disconnect();
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Recorta margenes transparentes y la sombra inferior del suelo, devolviendo desde
     * la cabeza hasta la cintura/cadera al ras del borde inferior (sin espacio vacio abajo).
     */
    private static BufferedImage cropWaistUpFlush(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int alpha = (src.getRGB(x, y) >>> 24) & 0xFF;
                if (alpha > 20) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX <= minX || maxY <= minY) return src;

        int fullTrimH = maxY - minY + 1;
        int cropW = maxX - minX + 1;
        // 65% desde la cabeza cubre torso completo, brazos y parte superior de las piernas, eliminando la sombra del piso
        int waistH = Math.max(1, (int) Math.round(fullTrimH * 0.65));
        if (minY + waistH > h) waistH = h - minY;
        BufferedImage copy = new BufferedImage(cropW, waistH, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = copy.createGraphics();
        g.drawImage(src, 0, 0, cropW, waistH, minX, minY, minX + cropW, minY + waistH, null);
        g.dispose();
        return copy;
    }
}

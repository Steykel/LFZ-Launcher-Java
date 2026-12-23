package com.lfz.services;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.lfz.utils.FileManager;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.prefs.Preferences;

/**
 * Administra la descarga verificada (SHA-256) de authlib-injector y el almacenamiento
 * de la skin local para cuentas Offline / No-Premium.
 */
public class AuthlibInjectorService {

    private static final String LATEST_METADATA_URL = "https://authlib-injector.yushi.moe/artifact/latest.json";
    private static final String USER_AGENT = "LFZ-Launcher/1.3.24";
    private static final Preferences SKIN_PREFS = Preferences.userNodeForPackage(AuthlibInjectorService.class);
    private static final String PREF_SKIN_SLIM = "localSkinSlim";

    public static File getAgentJarFile() {
        File toolsDir = new File(FileManager.getGameDirectory(), "tools");
        return new File(toolsDir, "authlib-injector.jar");
    }

    public static File getSavedSkinFile() {
        File skinsDir = new File(FileManager.getGameDirectory(), "skins");
        return new File(skinsDir, "custom_skin.png");
    }

    public static boolean hasCustomLocalSkin() {
        File f = getSavedSkinFile();
        return f.exists() && f.isFile() && f.length() > 0;
    }

    public static boolean isSlimModel() {
        return SKIN_PREFS.getBoolean(PREF_SKIN_SLIM, false);
    }

    public static void setSlimModel(boolean slim) {
        SKIN_PREFS.putBoolean(PREF_SKIN_SLIM, slim);
    }

    public static File saveCustomSkin(File chosenPng) throws Exception {
        BufferedImage normalized = MinecraftSkinRenderer.loadAndValidateSkin(chosenPng);
        File target = getSavedSkinFile();
        if (target.getParentFile() != null && !target.getParentFile().exists()) {
            target.getParentFile().mkdirs();
        }
        File temp = new File(target.getParentFile(), target.getName() + ".part");
        ImageIO.write(normalized, "png", temp);
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    public static void clearCustomSkin() {
        try {
            Files.deleteIfExists(getSavedSkinFile().toPath());
        } catch (Exception ignored) {}
    }

    public static UUID computeOfflineUuid(String username) {
        String safeUser = (username == null || username.isBlank()) ? "PlayerLFZ" : username.trim();
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + safeUser).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Garantiza que authlib-injector.jar exista en disco; lo descarga una vez con verificación SHA-256
     * y funciona offline en lanzamientos posteriores.
     */
    public static File ensureInstalled() throws Exception {
        File target = getAgentJarFile();
        if (target.exists() && target.isFile() && target.length() > 100_000) {
            return target;
        }
        if (target.getParentFile() != null && !target.getParentFile().exists()) {
            target.getParentFile().mkdirs();
        }

        HttpURLConnection metaConn = (HttpURLConnection) URI.create(LATEST_METADATA_URL).toURL().openConnection();
        metaConn.setConnectTimeout(10000);
        metaConn.setReadTimeout(15000);
        metaConn.setRequestProperty("User-Agent", USER_AGENT);
        metaConn.setRequestProperty("Accept", "application/json");

        String downloadUrl;
        String expectedSha256 = null;
        try {
            if (metaConn.getResponseCode() != 200) {
                throw new RuntimeException("No se pudo consultar authlib-injector (HTTP " + metaConn.getResponseCode() + ")");
            }
            try (InputStreamReader r = new InputStreamReader(metaConn.getInputStream(), StandardCharsets.UTF_8)) {
                JsonObject json = JsonParser.parseReader(r).getAsJsonObject();
                downloadUrl = json.get("download_url").getAsString();
                if (json.has("checksums") && json.get("checksums").isJsonObject()) {
                    JsonObject cs = json.getAsJsonObject("checksums");
                    if (cs.has("sha256") && !cs.get("sha256").isJsonNull()) {
                        expectedSha256 = cs.get("sha256").getAsString().trim().toLowerCase();
                    }
                }
            }
        } finally {
            metaConn.disconnect();
        }

        File part = new File(target.getParentFile(), target.getName() + ".part");
        HttpURLConnection dlConn = (HttpURLConnection) URI.create(downloadUrl).toURL().openConnection();
        dlConn.setConnectTimeout(15000);
        dlConn.setReadTimeout(30000);
        dlConn.setRequestProperty("User-Agent", USER_AGENT);

        try {
            if (dlConn.getResponseCode() != 200) {
                throw new RuntimeException("Error descargando authlib-injector (HTTP " + dlConn.getResponseCode() + ")");
            }
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (InputStream in = dlConn.getInputStream(); FileOutputStream fos = new FileOutputStream(part)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    md.update(buf, 0, n);
                    fos.write(buf, 0, n);
                }
            }
            String actualSha = HexFormat.of().formatHex(md.digest());
            if (expectedSha256 != null && !expectedSha256.equalsIgnoreCase(actualSha)) {
                Files.deleteIfExists(part.toPath());
                throw new SecurityException("SHA-256 inválido para authlib-injector: esperado " + expectedSha256 + ", obtenido " + actualSha);
            }
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return target;
        } finally {
            dlConn.disconnect();
        }
    }
}

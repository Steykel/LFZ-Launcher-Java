package com.lfz.services;

import javafx.embed.swing.SwingFXUtils;
import javafx.scene.image.Image;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Valida archivos de skin (.png 64x64 o 64x32) y renderiza en Java puro una vista
 * isometrica 3D de medio cuerpo para mostrar skins locales Offline sin depender de APIs externas.
 */
public class MinecraftSkinRenderer {

    public static BufferedImage loadAndValidateSkin(File pngFile) throws Exception {
        if (pngFile == null || !pngFile.exists() || !pngFile.isFile()) {
            throw new IllegalArgumentException("El archivo seleccionado no existe.");
        }
        BufferedImage img = ImageIO.read(pngFile);
        if (img == null) {
            throw new IllegalArgumentException("El archivo no es una imagen PNG válida.");
        }
        return normalizeAndValidateSkin(img);
    }

    public static BufferedImage normalizeAndValidateSkin(BufferedImage img) {
        if (img == null) {
            throw new IllegalArgumentException("La imagen de la skin es nula.");
        }
        int w = img.getWidth();
        int h = img.getHeight();
        boolean valid = (w == 64 && (h == 64 || h == 32)) || (w == 128 && (h == 128 || h == 64));
        if (!valid) {
            throw new IllegalArgumentException("Dimensiones inválidas (" + w + "x" + h + "). Debe ser una skin de Minecraft de 64x64 o 64x32 px.");
        }
        // Normalizar 128x128 HD a 64x64 si llegara el caso, o convertir 64x32 legacy al formato 64x64 moderno
        if (w == 128) {
            BufferedImage scaled = new BufferedImage(64, h / 2, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = scaled.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g.drawImage(img, 0, 0, 64, h / 2, null);
            g.dispose();
            img = scaled;
            h = img.getHeight();
        }
        if (h == 32) {
            return upgradeLegacy64x32(img);
        }
        return toArgb(img);
    }

    private static BufferedImage toArgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_ARGB) return src;
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    private static BufferedImage upgradeLegacy64x32(BufferedImage src) {
        BufferedImage dst = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        g.drawImage(src, 0, 0, null);
        // Espejar pierna derecha (0..16, 16..32) hacia pierna izquierda (16..32, 48..64)
        copyMirroredPart(src, dst, 0, 16, 16, 48, 4, 12, 4);
        // Espejar brazo derecho (40..56, 16..32) hacia brazo izquierdo (32..48, 48..64)
        copyMirroredPart(src, dst, 40, 16, 32, 48, 4, 12, 4);
        g.dispose();
        return dst;
    }

    private static void copyMirroredPart(BufferedImage src, BufferedImage dst,
            int sx, int sy, int dx, int dy, int w, int h, int d) {
        // Cara frontal, trasera, lados, arriba y abajo simplificado con espejo horizontal por cara
        blitFlipX(src, dst, sx + d, sy + d, dx + d, dy + d, w, h); // front
        blitFlipX(src, dst, sx + d + w + d, sy + d, dx + d + w + d, dy + d, w, h); // back
        blitFlipX(src, dst, sx, sy + d, dx + d + w, dy + d, d, h); // left/right swap
        blitFlipX(src, dst, sx + d + w, sy + d, dx, dy + d, d, h);
        blitFlipX(src, dst, sx + d, sy, dx + d, dy, w, d); // top
        blitFlipX(src, dst, sx + d + w, sy, dx + d + w, dy, w, d); // bottom
    }

    private static void blitFlipX(BufferedImage src, BufferedImage dst, int sx, int sy, int dx, int dy, int w, int h) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                dst.setRGB(dx + (w - 1 - x), dy + y, src.getRGB(sx + x, sy + y));
            }
        }
    }

    public static Image renderHeadAvatarFx(File skinFile, int size) {
        try {
            return renderHeadAvatarFx(loadAndValidateSkin(skinFile), size);
        } catch (Exception e) {
            return null;
        }
    }

    public static Image renderHeadAvatarFx(BufferedImage rawSkin, int size) {
        try {
            BufferedImage skin = normalizeAndValidateSkin(rawSkin);
            BufferedImage out = renderHeadAvatarBuffered(skin, size);
            return SwingFXUtils.toFXImage(out, null);
        } catch (Exception e) {
            return null;
        }
    }

    public static BufferedImage renderHeadAvatarBuffered(BufferedImage rawSkin, int size) {
        BufferedImage skin = normalizeAndValidateSkin(rawSkin);
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(skin, 0, 0, size, size, 8, 8, 16, 16, null);
        g.drawImage(skin, 0, 0, size, size, 40, 8, 48, 16, null); // hat overlay
        g.dispose();
        return out;
    }

    public static Image renderWaistUp3DFx(File skinFile, boolean slim) {
        try {
            return renderWaistUp3DFx(loadAndValidateSkin(skinFile), slim);
        } catch (Exception e) {
            return null;
        }
    }

    public static Image renderWaistUp3DFx(BufferedImage rawSkin, boolean slim) {
        try {
            BufferedImage skin = normalizeAndValidateSkin(rawSkin);
            BufferedImage rendered = renderWaistUp3D(skin, slim);
            return SwingFXUtils.toFXImage(rendered, null);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Proyecta el personaje 3D de medio cuerpo (cabeza, torso, brazos y parte superior de piernas
     * con capas exteriores) mirando hacia la izquierda (-26° yaw, 10° pitch).
     */
    public static BufferedImage renderWaistUp3D(BufferedImage skin, boolean slim) {
        int outW = 460;
        int outH = 560;
        BufferedImage canvas = new BufferedImage(outW, outH, BufferedImage.TYPE_INT_ARGB);

        double yaw = Math.toRadians(-26.0);
        double pitch = Math.toRadians(7.0);
        double scale = 14.5;
        double originX = outW * 0.50;
        double originY = outH * 0.46;

        List<QuadFace> faces = new ArrayList<>();
        int armW = slim ? 3 : 4;
        double armOffset = slim ? 5.5 : 6.0;

        // Nota: coordenadas modelo en unidades Minecraft pixel (Y positivo hacia abajo para coincidir con textura):
        // Cabeza (8x8x8) centrada en X=0, Y=-10..0, Z=0 -> centro Y=-6
        addCuboid(faces, skin, 0, -10, 0, 8, 8, 8, 0, 0, 0.0, false);
        addCuboid(faces, skin, 0, -10, 0, 8, 8, 8, 32, 0, 0.45, true); // sombrero

        // Torso (8x12x4) Y=-6..+6
        addCuboid(faces, skin, 0, 0, 0, 8, 12, 4, 16, 16, 0.0, false, 0.93f);
        addCuboid(faces, skin, 0, 0, 0, 8, 12, 4, 16, 32, 0.32, true, 0.94f); // chaqueta

        // Brazo derecho del jugador (lado visual izquierdo de pantalla: X=-armOffset)
        addCuboid(faces, skin, -armOffset, 0, 0, armW, 12, 4, 40, 16, 0.0, false, 1.0f);
        addCuboid(faces, skin, -armOffset, 0, 0, armW, 12, 4, 40, 32, 0.30, true, 1.0f);

        // Brazo izquierdo del jugador (lado visual derecho de pantalla: X=+armOffset)
        addCuboid(faces, skin, armOffset, 0, 0, armW, 12, 4, 32, 48, 0.0, false, 0.97f);
        addCuboid(faces, skin, armOffset, 0, 0, armW, 12, 4, 48, 48, 0.30, true, 0.97f);

        // Piernas superiores (recorte limpio debajo de la cintura Y=+6..+11.5)
        addCuboid(faces, skin, -2, 12, 0, 4, 12, 4, 0, 16, 0.0, false);
        addCuboid(faces, skin, -2, 12, 0, 4, 12, 4, 0, 32, 0.28, true);
        addCuboid(faces, skin, 2, 12, 0, 4, 12, 4, 16, 48, 0.0, false);
        addCuboid(faces, skin, 2, 12, 0, 4, 12, 4, 0, 48, 0.28, true);

        // Transformar y ordenar por profundidad (algoritmo del pintor)
        for (QuadFace f : faces) {
            f.project(yaw, pitch, scale, originX, originY);
        }
        faces.sort(Comparator.comparingDouble((QuadFace f) -> f.depth));

        Graphics2D g = canvas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        for (QuadFace f : faces) {
            if (!f.visible) continue;
            drawTexturedQuad(g, f);
        }
        g.dispose();

        return cropWaistUpFlush(canvas);
    }

    private static BufferedImage cropWaistUpFlush(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (((src.getRGB(x, y) >>> 24) & 0xFF) > 15) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX <= minX || maxY <= minY) return src;
        int fullH = maxY - minY + 1;
        int cropW = maxX - minX + 1;
        int waistH = Math.max(1, (int) Math.round(fullH * 0.62));
        if (minY + waistH > h) waistH = h - minY;
        BufferedImage copy = new BufferedImage(cropW, waistH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = copy.createGraphics();
        g.drawImage(src, 0, 0, cropW, waistH, minX, minY, minX + cropW, minY + waistH, null);
        g.dispose();
        return copy;
    }

    private static void drawTexturedQuad(Graphics2D g, QuadFace f) {
        BufferedImage tex = f.texture;
        if (tex == null) return;
        int tw = tex.getWidth();
        int th = tex.getHeight();
        // Vector U = p1 - p0, Vector V = p3 - p0
        double m00 = (f.sx[1] - f.sx[0]) / tw;
        double m10 = (f.sy[1] - f.sy[0]) / tw;
        double m01 = (f.sx[3] - f.sx[0]) / th;
        double m11 = (f.sy[3] - f.sy[0]) / th;
        double tx = f.sx[0];
        double ty = f.sy[0];
        AffineTransform at = new AffineTransform(m00, m10, m01, m11, tx, ty);
        g.drawImage(tex, at, null);
    }

    private static void addCuboid(List<QuadFace> out, BufferedImage skin,
            double cx, double cy, double cz, int w, int h, int d,
            int u, int v, double inflate, boolean overlay) {
        addCuboid(out, skin, cx, cy, cz, w, h, d, u, v, inflate, overlay, 1.0f);
    }

    private static void addCuboid(List<QuadFace> out, BufferedImage skin,
            double cx, double cy, double cz, int w, int h, int d,
            int u, int v, double inflate, boolean overlay, float partTint) {
        double hw = (w / 2.0) + inflate;
        double hh = (h / 2.0) + inflate;
        double hd = (d / 2.0) + inflate;

        // 8 vertices (Y negativo arriba, Y positivo abajo; Z negativo frente hacia camara, Z positivo atras)
        double x0 = cx - hw, x1 = cx + hw;
        double y0 = cy - hh, y1 = cy + hh;
        double z0 = cz - hd, z1 = cz + hd;

        // Front (Z = z0, u+d .. u+d+w, v+d .. v+d+h)
        out.add(createFace(skin, u + d, v + d, w, h, 1.0f * partTint, overlay, 0.0,
            new double[]{x0, y0, z0}, new double[]{x1, y0, z0}, new double[]{x1, y1, z0}, new double[]{x0, y1, z0}));
        // Back (Z = z1, u+d+w+d .. u+d+w+d+w)
        out.add(createFace(skin, u + d + w + d, v + d, w, h, 0.72f * partTint, overlay, 0.0,
            new double[]{x1, y0, z1}, new double[]{x0, y0, z1}, new double[]{x0, y1, z1}, new double[]{x1, y1, z1}));
        // Right side of viewer / Player Left (X = x1)
        out.add(createFace(skin, u + d + w, v + d, d, h, 0.80f * partTint, overlay, 0.0,
            new double[]{x1, y0, z0}, new double[]{x1, y0, z1}, new double[]{x1, y1, z1}, new double[]{x1, y1, z0}));
        // Left side of viewer / Player Right (X = x0)
        out.add(createFace(skin, u, v + d, d, h, 0.84f * partTint, overlay, 0.0,
            new double[]{x0, y0, z1}, new double[]{x0, y0, z0}, new double[]{x0, y1, z0}, new double[]{x0, y1, z1}));
        // Top (Y = y0)
        out.add(createFace(skin, u + d, v, w, d, 0.96f * partTint, overlay, 0.0,
            new double[]{x0, y0, z1}, new double[]{x1, y0, z1}, new double[]{x1, y0, z0}, new double[]{x0, y0, z0}));
        // Bottom (Y = y1)
        out.add(createFace(skin, u + d + w, v, w, d, 0.65f * partTint, overlay, 0.0,
            new double[]{x0, y1, z0}, new double[]{x1, y1, z0}, new double[]{x1, y1, z1}, new double[]{x0, y1, z1}));
    }

    private static QuadFace createFace(BufferedImage skin, int u, int v, int rw, int rh,
            float shade, boolean overlay, double depthBias,
            double[] p0, double[] p1, double[] p2, double[] p3) {
        BufferedImage sub = skin.getSubimage(u, v, rw, rh);
        BufferedImage shaded = applyShade(sub, shade, overlay);
        if (shaded == null) return new QuadFace(null, depthBias, p0, p1, p2, p3);
        return new QuadFace(shaded, depthBias + (overlay ? 0.01 : 0.0), p0, p1, p2, p3);
    }

    private static BufferedImage applyShade(BufferedImage src, float shade, boolean overlay) {
        int w = src.getWidth();
        int h = src.getHeight();
        boolean anyVisible = false;
        BufferedImage dst = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = src.getRGB(x, y);
                int a = (argb >>> 24) & 0xFF;
                if (a == 0) continue;
                anyVisible = true;
                int r = Math.min(255, Math.round(((argb >>> 16) & 0xFF) * shade));
                int g = Math.min(255, Math.round(((argb >>> 8) & 0xFF) * shade));
                int b = Math.min(255, Math.round((argb & 0xFF) * shade));
                dst.setRGB(x, y, (a << 24) | (r << 16) | (g << 8) | b);
            }
        }
        return (overlay && !anyVisible) ? null : dst;
    }

    private static class QuadFace {
        final BufferedImage texture;
        final double depthBias;
        final double[][] pts;
        final double[] sx = new double[4];
        final double[] sy = new double[4];
        double depth;
        boolean visible;

        QuadFace(BufferedImage texture, double depthBias, double[]... pts) {
            this.texture = texture;
            this.depthBias = depthBias;
            this.pts = pts;
        }

        void project(double yaw, double pitch, double scale, double ox, double oy) {
            if (texture == null) {
                visible = false;
                return;
            }
            double cosY = Math.cos(yaw), sinY = Math.sin(yaw);
            double cosP = Math.cos(pitch), sinP = Math.sin(pitch);

            double sumZ = 0;
            for (int i = 0; i < 4; i++) {
                double x = pts[i][0];
                double y = pts[i][1];
                double z = pts[i][2];

                // Rotacion Y (yaw)
                double rx = x * cosY - z * sinY;
                double rz = x * sinY + z * cosY;
                // Rotacion X (pitch)
                double ry = y * cosP - rz * sinP;
                double rz2 = y * sinP + rz * cosP;

                sx[i] = ox + rx * scale;
                sy[i] = oy + ry * scale;
                sumZ += rz2;
            }
            // Producto cruzado 2D para backface culling (cara mirando hacia camara)
            double ux = sx[1] - sx[0], uy = sy[1] - sy[0];
            double vx = sx[3] - sx[0], vy = sy[3] - sy[0];
            double cross = ux * vy - uy * vx;
            visible = cross > 0;
            // Mayor rz2 esta mas lejos -> queremos ordenar de mas lejos (Z positivo) a mas cerca (Z negativo)?
            // En nuestra rotacion, Z negativo es frente hacia la camara, por tanto mayor +Z esta atras y se dibuja primero.
            // Invertimos signo para que sort ascendente pinte primero atras (mayor Z) y al final frente (menor Z):
            depth = -(sumZ / 4.0) + depthBias;
        }
    }
}

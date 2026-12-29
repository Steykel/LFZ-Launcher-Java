package com.lfz.services;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;

/**
 * Administra las preferencias/configuraciones globales del launcher.
 * Usa java.util.prefs.Preferences para persistir entre sesiones.
 */
public class LauncherSettings {

    private static final Preferences prefs = Preferences.userRoot().node("com/lfz/launcher");

    // ─── Claves ─────────────────────────────────────────────────────────────
    private static final String KEY_USE_DEDICATED_GPU = "useDedicatedGpu";
    private static volatile Boolean cachedHasDedicatedGpu = null;

    // ─── GPU ─────────────────────────────────────────────────────────────────

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    /**
     * Detecta si el sistema tiene una tarjeta gráfica dedicada (NVIDIA, AMD o Intel Arc)
     * usando WMI en Windows o lspci / sysfs DRM en Linux.
     */
    public static boolean hasDedicatedGpu() {
        Boolean cached = cachedHasDedicatedGpu;
        if (cached != null) return cached;

        boolean detected = false;
        for (String name : getGpuNames()) {
            String lower = name.toLowerCase();
            if (lower.contains("nvidia") || lower.contains("amd")
                    || lower.contains("radeon") || lower.contains("geforce") || lower.contains("arc")) {
                detected = true;
                break;
            }
        }
        cachedHasDedicatedGpu = detected;
        return detected;
    }

    /** Devuelve la lista de nombres de GPUs del sistema en Windows o Linux. */
    public static List<String> getGpuNames() {
        if (isWindows()) {
            return getWindowsGpuNames();
        }
        return getLinuxGpuNames();
    }

    private static List<String> getWindowsGpuNames() {
        List<String> names = new ArrayList<>();
        try {
            Process p = new ProcessBuilder(
                "powershell", "-NoProfile", "-NonInteractive", "-Command",
                "Get-CimInstance Win32_VideoController | Select-Object -ExpandProperty Name"
            ).redirectErrorStream(true).start();

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (!trimmed.isEmpty()) names.add(trimmed);
                }
            }
            p.waitFor();
        } catch (Exception ignored) {}
        return names;
    }

    private static List<String> getLinuxGpuNames() {
        List<String> names = new ArrayList<>();
        try {
            Process p = new ProcessBuilder("lspci")
                .redirectErrorStream(true)
                .start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String lower = line.toLowerCase();
                    if (lower.contains("vga compatible controller")
                            || lower.contains("3d controller")
                            || lower.contains("display controller")) {
                        int idx = line.indexOf(": ");
                        names.add(idx >= 0 ? line.substring(idx + 2).trim() : line.trim());
                    }
                }
            }
            p.waitFor();
        } catch (Exception ignored) {}

        if (names.isEmpty()) {
            File drmDir = new File("/sys/class/drm");
            File[] cards = drmDir.listFiles((d, n) -> n.matches("card\\d+"));
            if (cards != null) {
                for (File card : cards) {
                    File vendorFile = new File(card, "device/vendor");
                    if (vendorFile.isFile()) {
                        try {
                            String v = Files.readString(vendorFile.toPath()).trim().toLowerCase();
                            if ("0x10de".equals(v)) names.add("NVIDIA Graphics (DRM)");
                            else if ("0x1002".equals(v)) names.add("AMD Radeon Graphics (DRM)");
                            else if ("0x8086".equals(v)) names.add("Intel Graphics (DRM)");
                        } catch (Exception ignored) {}
                    }
                }
            }
        }
        return names;
    }

    public static boolean getUseDedicatedGpu() {
        // Por defecto ON si hay GPU dedicada, OFF si no hay.
        return prefs.getBoolean(KEY_USE_DEDICATED_GPU, hasDedicatedGpu());
    }

    public static void setUseDedicatedGpu(boolean value) {
        prefs.putBoolean(KEY_USE_DEDICATED_GPU, value);
    }

    /**
     * Aplica las variables de entorno necesarias para que el proceso hijo
     * de Minecraft use la GPU dedicada (NVIDIA / AMD) en Windows o Linux.
     */
    public static void applyGpuPreferenceToProcess(ProcessBuilder pb) {
        if (!getUseDedicatedGpu()) return;
        applyGpuPreferenceToProcess(pb, isWindows(), getGpuNames());
    }

    /**
     * Sobrecarga parametrizada para aplicar variables de GPU por plataforma y probarla de forma determinista.
     */
    public static void applyGpuPreferenceToProcess(ProcessBuilder pb, boolean windowsOs, List<String> gpuNames) {
        if (windowsOs) {
            // NVIDIA Optimus: fuerza uso de GPU discreta
            pb.environment().put("SHIM_MCCOMPAT", "0x800000001");
            // AMD PowerXpress: fuerza GPU de alto rendimiento
            pb.environment().put("AMD_SWITCHABLE_GRAPHICS_APPLICATION_PROFILE", "hq");
            return;
        }

        boolean hasNvidia = false;
        boolean hasAmd = false;
        if (gpuNames != null) {
            for (String g : gpuNames) {
                String lower = g.toLowerCase();
                if (lower.contains("nvidia") || lower.contains("geforce")) hasNvidia = true;
                if (lower.contains("amd") || lower.contains("radeon")) hasAmd = true;
            }
        }

        if (hasNvidia) {
            pb.environment().put("__NV_PRIME_RENDER_OFFLOAD", "1");
            pb.environment().put("__GLX_VENDOR_LIBRARY_NAME", "nvidia");
            pb.environment().put("__VK_LAYER_NV_optimus", "NVIDIA_only");
        }
        if (hasAmd || !hasNvidia) {
            pb.environment().put("DRI_PRIME", "1");
        }
    }
}

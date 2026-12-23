package com.lfz.services;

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

    /**
     * Detecta si el sistema tiene una tarjeta gráfica dedicada (NVIDIA o AMD)
     * consultando las propiedades del sistema disponibles via WMI en Windows.
     */
    public static boolean hasDedicatedGpu() {
        Boolean cached = cachedHasDedicatedGpu;
        if (cached != null) return cached;

        boolean detected = false;
        try {
            Process p = new ProcessBuilder(
                "powershell", "-NoProfile", "-NonInteractive", "-Command",
                "Get-CimInstance Win32_VideoController | Select-Object -ExpandProperty Name"
            ).redirectErrorStream(true).start();

            try (java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String lower = line.toLowerCase();
                    if (lower.contains("nvidia") || lower.contains("amd") ||
                        lower.contains("radeon") || lower.contains("geforce") || lower.contains("arc")) {
                        detected = true;
                        break;
                    }
                }
            }
            p.waitFor();
        } catch (Exception ignored) {}
        cachedHasDedicatedGpu = detected;
        return detected;
    }

    /** Devuelve la lista de nombres de GPUs del sistema. */
    public static java.util.List<String> getGpuNames() {
        java.util.List<String> names = new java.util.ArrayList<>();
        try {
            Process p = new ProcessBuilder(
                "powershell", "-NoProfile", "-NonInteractive", "-Command",
                "Get-CimInstance Win32_VideoController | Select-Object -ExpandProperty Name"
            ).redirectErrorStream(true).start();

            java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(p.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) names.add(trimmed);
            }
            p.waitFor();
        } catch (Exception ignored) {}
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
     * de Minecraft use la GPU dedicada (NVIDIA Optimus / AMD Hybrid).
     */
    public static void applyGpuPreferenceToProcess(ProcessBuilder pb) {
        if (getUseDedicatedGpu()) {
            // NVIDIA Optimus: fuerza uso de GPU discreta
            pb.environment().put("SHIM_MCCOMPAT", "0x800000001");

            // AMD PowerXpress: fuerza GPU de alto rendimiento
            pb.environment().put("AMD_SWITCHABLE_GRAPHICS_APPLICATION_PROFILE", "hq");
        }
    }
}

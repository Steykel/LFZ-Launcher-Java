package com.lfz.services;

import club.minnced.discord.rpc.DiscordEventHandlers;
import club.minnced.discord.rpc.DiscordRPC;
import club.minnced.discord.rpc.DiscordRichPresence;

public class DiscordRPCService {
    
    // Deberás crear una aplicación en https://discord.com/developers/applications
    // y poner aquí el Client ID (Application ID) de tu app.
    // Por defecto pongo uno genérico de prueba (1234567890 no funciona, debe ser real).
    // Para que salga el logo, sube una imagen llamada "logo" en "Rich Presence -> Art Assets".
    private static final String CLIENT_ID = "1262916892523298918"; // <- ID generado temporalmente de prueba, idealmente reemplázalo.
    
    private static final DiscordRPC lib = DiscordRPC.INSTANCE;
    private static Thread callbackThread;
    private static final long startTimestamp = System.currentTimeMillis() / 1000;
    private static boolean isInitialized = false;

    public static void init() {
        if (isInitialized) return;

        DiscordEventHandlers handlers = new DiscordEventHandlers();
        handlers.ready = (user) -> System.out.println("Discord RPC Listo: " + user.username + "#" + user.discriminator);
        
        lib.Discord_Initialize(CLIENT_ID, handlers, true, "");
        
        // Empezar hilo de callbacks
        callbackThread = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                lib.Discord_RunCallbacks();
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException ignored) {}
            }
        });
        callbackThread.setName("Discord-RPC-Callback-Handler");
        callbackThread.setDaemon(true); // Se cierra al cerrar la app
        callbackThread.start();
        
        isInitialized = true;
        updatePresence("En el Menú Principal", "LFZ Launcher");
    }

    public static void updatePresence(String details, String state) {
        if (!isInitialized) return;

        DiscordRichPresence presence = new DiscordRichPresence();
        presence.startTimestamp = startTimestamp; // Para que muestre el tiempo transcurrido
        presence.details = details;
        presence.state = state;
        
        // Aquí pones el nombre de las imágenes que subiste a Discord Developer Portal
        // presence.largeImageKey = "logo"; 
        // presence.largeImageText = "LFZ Launcher v1.2";
        
        lib.Discord_UpdatePresence(presence);
    }
    
    public static void updatePresencePlaying(String version) {
        updatePresence("Jugando Minecraft", "Versión: " + version);
    }

    public static void shutdown() {
        if (!isInitialized) return;
        if (callbackThread != null) {
            callbackThread.interrupt();
        }
        lib.Discord_Shutdown();
        isInitialized = false;
    }
}

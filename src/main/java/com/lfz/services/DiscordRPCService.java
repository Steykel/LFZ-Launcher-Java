package com.lfz.services;

import com.jagrosh.discordipc.IPCClient;
import com.jagrosh.discordipc.IPCListener;
import com.jagrosh.discordipc.entities.RichPresence;
import java.time.OffsetDateTime;

public class DiscordRPCService {
    
    private static final long CLIENT_ID = 1527476886962311238L; // ID real de LFZ Launcher
    private static IPCClient client;
    private static boolean isInitialized = false;
    private static final long startTimestamp = System.currentTimeMillis() / 1000;

    public static void init() {
        if (isInitialized) return;
        try {
            client = new IPCClient(CLIENT_ID);
            client.connect();
            isInitialized = true;
            updatePresence("En el Menú Principal", "LFZ Launcher");
        } catch (Exception e) {
            System.err.println("Discord RPC no pudo inicializarse: " + e.getMessage());
        }
    }

    public static void updatePresence(String details, String state) {
        if (!isInitialized || client == null) return;
        
        try {
            RichPresence.Builder builder = new RichPresence.Builder()
                .setDetails(details)
                .setState(state)
                .setStartTimestamp(startTimestamp)
                .setLargeImage("logo", "LFZ Launcher v1.2");
                
            client.sendRichPresence(builder.build());
        } catch (Exception e) {}
    }
    
    public static void updatePresencePlaying(String version) {
        updatePresence("Jugando Minecraft", "Versión: " + version);
    }

    public static void shutdown() {
        if (!isInitialized || client == null) return;
        try {
            client.close();
        } catch (Exception e) {}
        isInitialized = false;
    }
}

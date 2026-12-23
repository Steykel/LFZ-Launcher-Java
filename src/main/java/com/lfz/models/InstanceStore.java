package com.lfz.models;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.lfz.utils.FileManager;
import java.io.File;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.lang.reflect.Type;

public class InstanceStore {
    private static final File STORAGE_FILE = new File(FileManager.getGameDirectory(), "instances.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static List<Instance> loadInstances() {
        if (!STORAGE_FILE.exists()) {
            return new ArrayList<>();
        }
        try (Reader reader = Files.newBufferedReader(STORAGE_FILE.toPath(), StandardCharsets.UTF_8)) {
            Type listType = new TypeToken<ArrayList<Instance>>(){}.getType();
            List<Instance> load = GSON.fromJson(reader, listType);
            return load != null ? load : new ArrayList<>();
        } catch (Exception e) {
            System.err.println("Error loading instances: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    public static void saveInstances(List<Instance> instances) {
        try {
            File parent = STORAGE_FILE.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            try (Writer writer = Files.newBufferedWriter(STORAGE_FILE.toPath(), StandardCharsets.UTF_8)) {
                GSON.toJson(instances, writer);
            }
        } catch (Exception e) {
            System.err.println("Error saving instances: " + e.getMessage());
        }
    }
}

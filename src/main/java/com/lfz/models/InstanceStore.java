package com.lfz.models;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.lfz.utils.FileManager;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.Reader;
import java.io.Writer;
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
        try (Reader reader = new FileReader(STORAGE_FILE)) {
            Type listType = new TypeToken<ArrayList<Instance>>(){}.getType();
            List<Instance> load = GSON.fromJson(reader, listType);
            return load != null ? load : new ArrayList<>();
        } catch (Exception e) {
            System.err.println("Error loading instances: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    public static void saveInstances(List<Instance> instances) {
        try (Writer writer = new FileWriter(STORAGE_FILE)) {
            GSON.toJson(instances, writer);
        } catch (Exception e) {
            System.err.println("Error saving instances: " + e.getMessage());
        }
    }
}

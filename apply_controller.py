import os

controller_code = '''package com.lfz;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import com.lfz.utils.FileManager;
import com.lfz.services.MinecraftLauncherService;
import com.lfz.services.MojangDownloader;
import com.lfz.models.Instance;
import com.lfz.models.InstanceStore;
import java.io.File;
import java.util.List;

public class MainController {
    
    @FXML private VBox mainView;
    @FXML private VBox createView;
    
    @FXML private TextField usernameField;
    @FXML private ComboBox<Instance> instanceComboBox;
    
    @FXML private TextField newInstName;
    @FXML private RadioButton radioVanilla;
    @FXML private RadioButton radioFabric;
    @FXML private ComboBox<String> newInstVersion;
    @FXML private ComboBox<String> newInstRam;
    
    ToggleGroup typeGroup = new ToggleGroup();
    
    private List<Instance> instances;

    @FXML
    public void initialize() {
        radioVanilla.setToggleGroup(typeGroup);
        radioFabric.setToggleGroup(typeGroup);
        
        newInstRam.getItems().addAll("1G", "2G", "4G", "6G", "8G");
        newInstRam.getSelectionModel().select("2G");
        
        loadInstances();
        
        new Thread(() -> {
            try {
                System.out.println("Cargando versiones desde Mojang...");
                List<String> versiones = MojangDownloader.getAvailableVersions();
                Platform.runLater(() -> {
                    newInstVersion.getItems().addAll(versiones);
                    newInstVersion.getSelectionModel().select("1.21.1");
                });
            } catch (Exception e) {}
        }).start();
    }
    
    private void loadInstances() {
        instances = InstanceStore.loadInstances();
        instanceComboBox.getItems().clear();
        instanceComboBox.getItems().addAll(instances);
        if (!instances.isEmpty()) {
            instanceComboBox.getSelectionModel().select(0);
        }
    }

    @FXML
    public void showCreateInstance() {
        mainView.setVisible(false);
        mainView.setManaged(false);
        createView.setVisible(true);
        createView.setManaged(true);
    }
    
    @FXML
    public void cancelCreate() {
        createView.setVisible(false);
        createView.setManaged(false);
        mainView.setVisible(true);
        mainView.setManaged(true);
    }
    
    @FXML
    public void saveInstance() {
        String name = newInstName.getText();
        String ver = newInstVersion.getValue();
        String ram = newInstRam.getValue();
        String type = radioFabric.isSelected() ? "FABRIC" : "VANILLA";
        
        if (name == null || name.trim().isEmpty()) {
            name = "Instancia_" + ver;
        }
        
        Instance newInst = new Instance(name, ver, type, ram);
        instances.add(newInst);
        InstanceStore.saveInstances(instances);
        loadInstances();
        instanceComboBox.getSelectionModel().select(newInst);
        cancelCreate();
    }

    @FXML
    public void handlePlayButton() {
        Instance inst = instanceComboBox.getValue();
        if (inst == null) {
            System.err.println("Por favor crea o selecciona una instancia.");
            return;
        }
        
        String username = usernameField.getText();
        if (username.isEmpty()) username = "PlayerLFZ";
        
        System.out.println("Jugando instancia: " + inst.getName());
        File gameDir = FileManager.getGameDirectory();
        
        new Thread(() -> {
            MinecraftLauncherService.launchMinecraft(gameDir, username, inst);
        }).start();
    }
}
'''
with open('src/main/java/com/lfz/MainController.java', 'w', encoding='utf-8') as f:
    f.write(controller_code)
print("Updated MainController")

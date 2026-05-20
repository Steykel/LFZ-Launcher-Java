# -*- coding: utf-8 -*-
import re

with open('src/main/java/com/lfz/MainController.java', 'r', encoding='utf-8') as f:
    text = f.read()

# Add imports
imports = '''import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import com.lfz.utils.FileManager;
import com.lfz.services.MinecraftLauncherService;
import com.lfz.services.MojangDownloader;
import com.lfz.services.ModManagerService;
import com.lfz.services.ModManagerService.LocalMod;
import com.lfz.services.CurseForgeService;
import com.lfz.services.CurseForgeService.ModResult;
import com.lfz.models.Instance;
import com.lfz.models.InstanceStore;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.prefs.Preferences;'''

text = re.sub(r'import javafx\.application.*?java\.util\.prefs\.Preferences;', imports, text, flags=re.DOTALL)

# Add FXML fields
fields_old = '''    @FXML private VBox editView;
    @FXML private Label editInstNameLabel;
    @FXML private ComboBox<String> editInstRam;'''

fields_new = '''    @FXML private VBox editView;
    @FXML private Label editInstNameLabel;
    @FXML private ComboBox<String> editInstRam;
    @FXML private ListView<LocalMod> localModsList;
    @FXML private ListView<ModResult> apiModsList;
    @FXML private TextField searchModField;
    @FXML private Label editStatusLabel;'''

text = text.replace(fields_old, fields_new)

# Add Mod logic inside Controller
logic = '''
    // ====== LOGICA DE MODS ========
    @FXML
    public void reloadLocalMods() {
        Instance inst = instanceComboBox.getValue();
        if (inst == null) return;
        localModsList.getItems().clear();
        localModsList.getItems().addAll(ModManagerService.getInstalledMods(inst.getName()));
    }

    @FXML
    public void toggleSelectedMod() {
        LocalMod mod = localModsList.getSelectionModel().getSelectedItem();
        if (mod != null) {
            ModManagerService.toggleMod(mod);
            reloadLocalMods();
        }
    }

    @FXML
    public void deleteSelectedMod() {
        LocalMod mod = localModsList.getSelectionModel().getSelectedItem();
        if (mod != null) {
            ModManagerService.deleteMod(mod);
            reloadLocalMods();
        }
    }

    @FXML
    public void searchModsApi() {
        Instance inst = instanceComboBox.getValue();
        if (inst == null) return;
        
        String query = searchModField.getText();
        if (query == null || query.isEmpty()) return;
        
        editStatusLabel.setText("Buscando...");
        new Thread(() -> {
            try {
                List<ModResult> results = CurseForgeService.searchMods(query, inst.getVersion(), inst.getType());
                Platform.runLater(() -> {
                    apiModsList.getItems().clear();
                    apiModsList.getItems().addAll(results);
                    editStatusLabel.setText("Resultados: " + results.size());
                });
            } catch (Exception e) {
                Platform.runLater(() -> editStatusLabel.setText("Error API: " + e.getMessage()));
            }
        }).start();
    }

    @FXML
    public void installSelectedMod() {
        Instance inst = instanceComboBox.getValue();
        ModResult mod = apiModsList.getSelectionModel().getSelectedItem();
        if (inst == null || mod == null) return;
        
        editStatusLabel.setText("Instalando " + mod.name + "...");
        Path modsDir = ModManagerService.getModsDirectory(inst.getName()).toPath();
        
        new Thread(() -> {
            try {
                CurseForgeService.installModAndDependencies(mod.id, inst.getVersion(), inst.getType(), modsDir, msg -> {
                    Platform.runLater(() -> editStatusLabel.setText(msg));
                });
                Platform.runLater(() -> {
                    editStatusLabel.setText("Instalado correctamente.");
                    reloadLocalMods(); // Actualizamos la tab local
                });
            } catch (Exception e) {
                e.printStackTrace();
                Platform.runLater(() -> editStatusLabel.setText("Error instalando: " + e.getMessage()));
            }
        }).start();
    }
'''

# insert logic right before handlePlayButton
text = text.replace('    @FXML\n    public void handlePlayButton() {', logic + '\n    @FXML\n    public void handlePlayButton() {')

# update showEditInstance to load local mods
show_edit_old = '''        editInstNameLabel.setText(inst.getName() + " (" + inst.getVersion() + ")");
        editInstRam.getSelectionModel().select(inst.getRam());
        
        mainView.setVisible(false);'''

show_edit_new = '''        editInstNameLabel.setText(inst.getName() + " (" + inst.getVersion() + ")");
        editInstRam.getSelectionModel().select(inst.getRam());
        reloadLocalMods();
        editStatusLabel.setText("");
        apiModsList.getItems().clear();
        
        mainView.setVisible(false);'''

text = text.replace(show_edit_old, show_edit_new)

with open('src/main/java/com/lfz/MainController.java', 'w', encoding='utf-8') as f:
    f.write(text)
print("MainController updated!")

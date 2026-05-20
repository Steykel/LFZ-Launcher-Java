import re

with open('src/main/java/com/lfz/MainController.java', 'r', encoding='utf-8') as f:
    text = f.read()

# fix double fields
field_block = '''    @FXML private VBox editView;
    @FXML private Label editInstNameLabel;
    @FXML private ComboBox<String> editInstRam;
    @FXML private ListView<LocalMod> localModsList;
    @FXML private ListView<ModResult> apiModsList;
    @FXML private TextField searchModField;
    @FXML private Label editStatusLabel;'''
    
text = text.replace(field_block + '\n' + field_block, field_block)

# fix logic duplicates
logic_block = '''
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
if logic_block in text and text.count(logic_block) > 1:
    text = text.replace(logic_block, '', text.count(logic_block) - 1)

with open('src/main/java/com/lfz/MainController.java', 'w', encoding='utf-8') as f:
    f.write(text)
print("dedup done")

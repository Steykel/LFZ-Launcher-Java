import re

with open('src/main/java/com/lfz/MainController.java', 'r', encoding='utf-8') as f:
    text = f.read()

# Add Preferences import
if 'java.util.prefs.Preferences' not in text:
    text = text.replace('import java.util.List;', 'import java.util.List;\nimport java.util.prefs.Preferences;')

# Add fields
fields = '''
    @FXML private VBox editView;
    @FXML private Label editInstNameLabel;
    @FXML private ComboBox<String> editInstRam;
    
    private Preferences prefs = Preferences.userNodeForPackage(MainController.class);
'''
text = text.replace('private List<Instance> instances;', fields + '\n    private List<Instance> instances;')

# Initialize
init_old = '''        newInstRam.getItems().addAll("1G", "2G", "4G", "6G", "8G");
        newInstRam.getSelectionModel().select("2G");
        
        loadInstances();'''

init_new = '''        newInstRam.getItems().addAll("1G", "2G", "4G", "6G", "8G");
        newInstRam.getSelectionModel().select("2G");
        editInstRam.getItems().addAll("1G", "2G", "4G", "6G", "8G", "10G", "12G", "16G");
        
        String lastUser = prefs.get("lastUsername", "PlayerLFZ");
        usernameField.setText(lastUser);
        
        loadInstances();'''
text = text.replace(init_old, init_new)

# Edit Methods
methods = '''
    @FXML
    public void showEditInstance() {
        Instance inst = instanceComboBox.getValue();
        if (inst == null) return;
        
        editInstNameLabel.setText(inst.getName() + " (" + inst.getVersion() + ")");
        editInstRam.getSelectionModel().select(inst.getRam());
        
        mainView.setVisible(false);
        mainView.setManaged(false);
        editView.setVisible(true);
        editView.setManaged(true);
    }
    
    @FXML
    public void cancelEdit() {
        editView.setVisible(false);
        editView.setManaged(false);
        mainView.setVisible(true);
        mainView.setManaged(true);
    }
    
    @FXML
    public void saveEditInstance() {
        Instance inst = instanceComboBox.getValue();
        if (inst != null) {
            inst.setRam(editInstRam.getValue());
            InstanceStore.saveInstances(instances);
            loadInstances();
            instanceComboBox.getSelectionModel().select(inst);
        }
        cancelEdit();
    }
'''

text = text.replace('public void showCreateInstance() {', methods + '\n    @FXML\n    public void showCreateInstance() {')

# Save username
play_old = '''        String usernameInput = usernameField.getText();
        if (usernameInput.isEmpty()) {
            usernameInput = "PlayerLFZ";
        }
        final String finalUsername = usernameInput;'''

play_new = '''        String usernameInput = usernameField.getText();
        if (usernameInput.isEmpty()) {
            usernameInput = "PlayerLFZ";
        }
        prefs.put("lastUsername", usernameInput);
        final String finalUsername = usernameInput;'''
text = text.replace(play_old, play_new)

with open('src/main/java/com/lfz/MainController.java', 'w', encoding='utf-8') as f:
    f.write(text)
print("Updated Controller")

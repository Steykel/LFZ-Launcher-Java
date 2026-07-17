package com.lfz;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.geometry.Pos;
import javafx.animation.PauseTransition;
import javafx.util.Duration;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import com.lfz.utils.FileManager;
import com.lfz.services.MinecraftLauncherService;
import com.lfz.services.MojangDownloader;
import com.lfz.services.ModDependencyAnalyzer;
import com.lfz.services.JavaManagerService;
import com.lfz.services.ModManagerService;
import com.lfz.services.ModManagerService.LocalMod;
import com.lfz.services.ModrinthService;
import com.lfz.services.ModrinthService.ModResult;
import com.lfz.models.Instance;
import com.lfz.models.InstanceStore;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.prefs.Preferences;

public class MainController {
    
    @FXML private HBox mainView;
    @FXML private VBox createView;
    
    @FXML private TextField usernameField;
    @FXML private ComboBox<Instance> instanceComboBox;
    @FXML private Label mainInstanceNameLabel;
    @FXML private Label playButtonLabel;
    @FXML private javafx.scene.shape.Circle avatarCircle;
    @FXML private Label avatarInitialLabel;
    @FXML private Label accountStatusLabel;
    @FXML private Button msLoginButton;
    
    public static com.lfz.services.MicrosoftAuthService.MinecraftSession currentSession = null;
    
    @FXML private TextField newInstName;
    @FXML private RadioButton radioVanilla;
    @FXML private RadioButton radioFabric;
    @FXML private ComboBox<String> newInstVersion;
    @FXML private ComboBox<String> newInstRam;
    
    ToggleGroup typeGroup = new ToggleGroup();
    
    
    @FXML private VBox editView;
    @FXML private Label editInstNameLabel;
    @FXML private ComboBox<String> editInstRam;

    @FXML private ListView<LocalMod> localModsList;
    @FXML private ListView<ModResult> apiModsList;
    @FXML private TextField searchModField;
    @FXML private Label editStatusLabel;
    @FXML private Button installModButton;
    
    private Preferences prefs = Preferences.userNodeForPackage(MainController.class);

    private List<Instance> instances;

    private java.util.Map<String, Image> imageCache = new java.util.HashMap<>();

    @FXML
    public void initialize() {
        if (avatarCircle != null) {
            String savedAvatar = prefs.get("avatarPath", null);
            if (savedAvatar != null) {
                File f = new File(savedAvatar);
                if (f.exists()) {
                    avatarCircle.setFill(new javafx.scene.paint.ImagePattern(new Image(f.toURI().toString())));
                    if (avatarInitialLabel != null) avatarInitialLabel.setVisible(false);
                }
            }
        }
        
        PauseTransition searchDelay = new PauseTransition(Duration.millis(500));
        searchModField.textProperty().addListener((obs, oldText, newText) -> {
            searchDelay.setOnFinished(event -> {
                if (newText == null || newText.trim().isEmpty()) {
                    apiModsList.getItems().clear();
                    editStatusLabel.setText("");
                } else {
                    searchModsApi();
                }
            });
            searchDelay.playFromStart();
        });

        apiModsList.setCellFactory(param -> new ListCell<ModResult>() {
            private final HBox hbox = new HBox(10);
            private final ImageView imageView = new ImageView();
            private final Label nameLabel = new Label();
            private final Label installedBadge = new Label("\u2713 Instalado");
            private final Region spacer = new Region();

            {
                hbox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                imageView.setFitHeight(32);
                imageView.setFitWidth(32);
                nameLabel.setStyle("-fx-text-fill: white;");
                installedBadge.setStyle("-fx-text-fill: #666666; -fx-font-size: 11px;");
                HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
                hbox.getChildren().addAll(imageView, nameLabel, spacer, installedBadge);
            }

            @Override
            protected void updateItem(ModResult item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    nameLabel.setText(item.name);

                    // Comprobar si el mod ya está instalado
                    Instance currentInst = instanceComboBox.getValue();
                    boolean installed = currentInst != null &&
                        ModManagerService.isModrinthModInstalled(currentInst.getName(), item.id, item.name);

                    if (installed) {
                        setStyle("-fx-background-color: #111111;");
                        nameLabel.setStyle("-fx-text-fill: #555555;");
                        installedBadge.setVisible(true);
                        installedBadge.setManaged(true);
                    } else {
                        setStyle("");
                        nameLabel.setStyle("-fx-text-fill: white;");
                        installedBadge.setVisible(false);
                        installedBadge.setManaged(false);
                    }

                    // Cargar icono
                    if (item.iconUrl != null && !item.iconUrl.isEmpty()) {
                        String finalUrl = item.iconUrl;
                        if (finalUrl.endsWith(".webp")) {
                            try {
                                finalUrl = "https://images.weserv.nl/?url=" + java.net.URLEncoder.encode(finalUrl, "UTF-8") + "&output=png";
                            } catch (Exception e) {}
                        }
                        if (!imageCache.containsKey(finalUrl)) {
                            imageCache.put(finalUrl, new Image(finalUrl, true));
                        }
                        imageView.setImage(imageCache.get(finalUrl));
                    } else {
                        imageView.setImage(null);
                    }
                    setGraphic(hbox);
                }
            }
        });

        // Actualizar el botón de instalar cuando cambia la selección de la lista
        apiModsList.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) {
                installModButton.setText("Instalar Seleccionado");
                installModButton.setStyle("");
            } else {
                Instance inst = instanceComboBox.getValue();
                boolean installed = inst != null &&
                    ModManagerService.isModrinthModInstalled(inst.getName(), newVal.id, newVal.name);
                if (installed) {
                    installModButton.setText("\u2713 Ya instalado");
                    installModButton.setStyle("-fx-background-color: #2a2a2a; -fx-text-fill: #666666; -fx-cursor: default;");
                } else {
                    installModButton.setText("Instalar Seleccionado");
                    installModButton.setStyle("");
                }
            }
        });

        radioVanilla.setToggleGroup(typeGroup);
        radioFabric.setToggleGroup(typeGroup);
        
        newInstRam.getItems().addAll("1G", "2G", "4G", "6G", "8G");
        newInstRam.getSelectionModel().select("2G");
        editInstRam.getItems().addAll("1G", "2G", "4G", "6G", "8G", "10G", "12G", "16G");
        
        String lastUser = prefs.get("lastUsername", "PlayerLFZ");
        usernameField.setText(lastUser);

        // Guardar la instancia seleccionada en prefs cada vez que el usuario la cambia y actualizar el label
        instanceComboBox.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                prefs.put("lastInstance", newVal.getName());
                if (mainInstanceNameLabel != null) {
                    mainInstanceNameLabel.setText(newVal.getName() + " (" + newVal.getVersion() + ")");
                }
            } else if (mainInstanceNameLabel != null) {
                mainInstanceNameLabel.setText("-");
            }
        });
        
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

        // Inicializar Discord RPC
        com.lfz.services.DiscordRPCService.init();
    }
    
    private void loadInstances() {
        instances = InstanceStore.loadInstances();
        instanceComboBox.getItems().clear();
        instanceComboBox.getItems().addAll(instances);
        if (!instances.isEmpty()) {
            // Restaurar la última instancia seleccionada; si no existe, seleccionar la primera
            String lastInstName = prefs.get("lastInstance", null);
            Instance toSelect = null;
            if (lastInstName != null) {
                toSelect = instances.stream()
                    .filter(i -> i.getName().equals(lastInstName))
                    .findFirst()
                    .orElse(null);
            }
            instanceComboBox.getSelectionModel().select(toSelect != null ? toSelect : instances.get(0));
        }
    }

    @FXML
    public void chooseAvatar() {
        javafx.stage.FileChooser fileChooser = new javafx.stage.FileChooser();
        fileChooser.setTitle("Seleccionar Imagen de Perfil");
        fileChooser.getExtensionFilters().addAll(
            new javafx.stage.FileChooser.ExtensionFilter("Imágenes", "*.png", "*.jpg", "*.jpeg", "*.webp", "*.gif")
        );
        
        // Empezar en Descargas si es posible
        File downloads = new File(System.getProperty("user.home"), "Downloads");
        if (downloads.exists() && downloads.isDirectory()) {
            fileChooser.setInitialDirectory(downloads);
        }

        File selectedFile = fileChooser.showOpenDialog(mainView.getScene().getWindow());
        if (selectedFile != null) {
            File croppedFile = new File(com.lfz.utils.FileManager.getGameDirectory(), "avatar_cropped.png");
            com.lfz.ui.ImageCropperDialog cropper = new com.lfz.ui.ImageCropperDialog();
            File result = cropper.showAndCrop(mainView.getScene().getWindow(), selectedFile, croppedFile);

            if (result != null && result.exists()) {
                prefs.put("avatarPath", result.getAbsolutePath());
                if (avatarCircle != null) {
                    avatarCircle.setFill(new javafx.scene.paint.ImagePattern(new Image(result.toURI().toString())));
                }
                if (avatarInitialLabel != null) {
                    avatarInitialLabel.setVisible(false);
                }
            }
        }
    }

    @FXML
    public void showEditInstance() {
        Instance inst = instanceComboBox.getValue();
        if (inst == null) return;
        
        editInstNameLabel.setText(inst.getName() + " (" + inst.getVersion() + ")");
        editInstRam.getSelectionModel().select(inst.getRam());
        reloadLocalMods();
        editStatusLabel.setText("");
        apiModsList.getItems().clear();
        
        mainView.setVisible(false);
        mainView.setManaged(false);
        editView.setVisible(true);
        editView.setManaged(true);
    }

    @FXML
    public void startMicrosoftLogin() {
        msLoginButton.setDisable(true);
        accountStatusLabel.setText("Iniciando login...");
        
        // Usaremos un array para guardar la referencia a la ventana y poder cerrarla automáticamente
        final Alert[] loginDialog = new Alert[1];
        
        com.lfz.services.MicrosoftAuthService.loginWithDeviceCode(info -> {
            Platform.runLater(() -> {
                // 1. Copiar al portapapeles automáticamente
                javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
                content.putString(info.code);
                javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
                
                // 2. Abrir el navegador automáticamente
                try {
                    if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
                        java.awt.Desktop.getDesktop().browse(new java.net.URI(info.url));
                    }
                } catch (Exception ex) {
                    System.err.println("No se pudo abrir el navegador automáticamente.");
                }

                // 3. Crear una ventana bonita (sin el diseño genérico)
                Alert alert = new Alert(Alert.AlertType.NONE);
                loginDialog[0] = alert;
                alert.setTitle("Inicio de sesión Microsoft");
                alert.setHeaderText(null);
                alert.getDialogPane().getButtonTypes().add(ButtonType.CANCEL);
                
                // Estilizar panel
                alert.getDialogPane().setStyle("-fx-background-color: #1e1e24; -fx-text-fill: white; -fx-font-family: 'Segoe UI', sans-serif;");
                
                Label titleLabel = new Label("¡Navegador abierto!");
                titleLabel.setStyle("-fx-text-fill: white; -fx-font-size: 20px; -fx-font-weight: bold;");
                
                Label descLabel = new Label("Hemos copiado el código en tu portapapeles.\nSolo pégalo (Ctrl+V) en la ventana que se acaba de abrir.");
                descLabel.setStyle("-fx-text-fill: #aaaaaa; -fx-font-size: 14px; -fx-text-alignment: center;");
                descLabel.setWrapText(true);
                descLabel.setAlignment(Pos.CENTER);
                
                TextField codeField = new TextField(info.code);
                codeField.setEditable(false);
                codeField.setStyle("-fx-background-color: #2b2b36; -fx-text-fill: #4CAF50; -fx-font-size: 28px; -fx-font-weight: bold; -fx-alignment: center; -fx-background-radius: 8px; -fx-padding: 15px; -fx-border-color: #3b3b46; -fx-border-radius: 8px;");
                
                Button openBrowserBtn = new Button("¿No se abrió el navegador?");
                openBrowserBtn.setStyle("-fx-background-color: transparent; -fx-text-fill: #00a4ef; -fx-cursor: hand; -fx-underline: true;");
                openBrowserBtn.setOnAction(e -> {
                    try {
                        java.awt.Desktop.getDesktop().browse(new java.net.URI(info.url));
                    } catch (Exception ex) {}
                });
                
                VBox vbox = new VBox(15, titleLabel, descLabel, codeField, openBrowserBtn);
                vbox.setAlignment(Pos.CENTER);
                vbox.setStyle("-fx-padding: 30px 20px;");
                
                alert.getDialogPane().setContent(vbox);
                
                // Botón cancelar
                Button cancelBtn = (Button) alert.getDialogPane().lookupButton(ButtonType.CANCEL);
                cancelBtn.setText("Cancelar Login");
                cancelBtn.setStyle("-fx-background-color: #ff4c4c; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand; -fx-background-radius: 5px;");
                
                alert.show();
            });
        }, session -> {
            Platform.runLater(() -> {
                if (loginDialog[0] != null) loginDialog[0].close(); // Cerrar ventana automáticamente
                
                currentSession = session;
                accountStatusLabel.setText("✔ Premium: " + session.username);
                accountStatusLabel.setStyle("-fx-text-fill: #4CAF50; -fx-font-weight: bold;");
                usernameField.setText(session.username);
                usernameField.setEditable(false); // Bloquear
                msLoginButton.setText("Logout");
                msLoginButton.setStyle("-fx-background-color: #555555; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
                msLoginButton.setDisable(false);
                msLoginButton.setOnAction(e -> {
                    currentSession = null;
                    usernameField.setEditable(true);
                    accountStatusLabel.setText("Offline");
                    accountStatusLabel.setStyle("-fx-text-fill: #a0a0b0;");
                    msLoginButton.setText("MS");
                    msLoginButton.setStyle("-fx-background-color: #00a4ef; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand;");
                    msLoginButton.setOnAction(ev -> startMicrosoftLogin());
                });
                
                // Cargar skin en el avatar
                if (avatarCircle != null) {
                    String skinUrl = "https://crafatar.com/avatars/" + session.uuid + "?overlay=true";
                    avatarCircle.setFill(new javafx.scene.paint.ImagePattern(new Image(skinUrl, true)));
                    if (avatarInitialLabel != null) avatarInitialLabel.setVisible(false);
                }
            });
        }, error -> {
            Platform.runLater(() -> {
                if (loginDialog[0] != null) loginDialog[0].close(); // Cerrar ventana en error
                msLoginButton.setDisable(false);
                
                accountStatusLabel.setText("Offline");
                accountStatusLabel.setStyle("-fx-text-fill: #a0a0b0;");
                
                Alert errorAlert = new Alert(Alert.AlertType.ERROR);
                errorAlert.setTitle("Error de inicio de sesión");
                errorAlert.setHeaderText("No se pudo iniciar sesión con Microsoft");
                errorAlert.setContentText(error.getMessage());
                // Estilo general de la alerta para que encaje con el launcher
                errorAlert.getDialogPane().setStyle("-fx-font-family: 'Segoe UI', sans-serif;");
                errorAlert.showAndWait();
                
                error.printStackTrace();
            });
        });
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

    @FXML
    public void deleteInstance() {
        Instance inst = instanceComboBox.getValue();
        if (inst == null) return;
        
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Eliminar Instancia");
        alert.setHeaderText("Vas a eliminar la instancia: " + inst.getName());
        alert.setContentText("¿Estás seguro? Esta acción borrará permanentemente todos los mods y archivos de la instancia de tu disco duro.");
        
        java.util.Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            try {
                java.io.File gameDir = FileManager.getGameDirectory();
                java.io.File instanceDir = new java.io.File(gameDir, "instances/" + inst.getName().replaceAll("[^a-zA-Z0-9_-]", "_"));
                FileManager.deleteDirectory(instanceDir);
            } catch (Exception e) {
                e.printStackTrace();
            }
            
            instances.remove(inst);
            com.lfz.models.InstanceStore.saveInstances(instances);
            loadInstances();
            cancelEdit();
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



    // ====== LOGICA DE MODS ========
    @FXML
    public void reloadLocalMods() {
        Instance inst = instanceComboBox.getValue();
        if (inst == null) return;
        localModsList.getItems().clear();
        localModsList.getItems().addAll(ModManagerService.getInstalledMods(inst.getName()));
    }

    @FXML
    public void deleteSelectedMod() {
        LocalMod mod = localModsList.getSelectionModel().getSelectedItem();
        if (mod != null) {
            ModManagerService.deleteMod(mod);
            reloadLocalMods();
            // Refrescar la lista de Modrinth para que el mod vuelva a aparecer como "no instalado"
            apiModsList.refresh();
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
                List<ModResult> results = ModrinthService.searchMods(query, inst.getVersion(), inst.getType());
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

        // Si ya está instalado, no repetir la descarga
        if (ModManagerService.isModrinthModInstalled(inst.getName(), mod.id, mod.name)) {
            editStatusLabel.setText("Este mod ya está instalado.");
            return;
        }
        
        editStatusLabel.setText("Instalando " + mod.name + "...");
        Path modsDir = ModManagerService.getModsDirectory(inst.getName()).toPath();
        
        new Thread(() -> {
            try {
                ModrinthService.installModAndDependencies(mod.id, inst.getVersion(), inst.getType(), modsDir, msg -> {
                    Platform.runLater(() -> editStatusLabel.setText(msg));
                });
                Platform.runLater(() -> {
                    // Registrar como instalado y refrescar la lista
                    ModManagerService.markModrinthInstalled(inst.getName(), mod.id);
                    editStatusLabel.setText("Instalado correctamente.");
                    reloadLocalMods();
                    apiModsList.refresh(); // Actualizar celdas para mostrar estado instalado
                    // Actualizar el botón
                    installModButton.setText("\u2713 Ya instalado");
                    installModButton.setStyle("-fx-background-color: #2a2a2a; -fx-text-fill: #666666; -fx-cursor: default;");
                });
            } catch (Exception e) {
                e.printStackTrace();
                Platform.runLater(() -> editStatusLabel.setText("Error instalando: " + e.getMessage()));
            }
        }).start();
    }

    @FXML
    public void handlePlayButton() {
        Instance inst = instanceComboBox.getValue();
        if (inst == null) {
            System.err.println("Por favor crea o selecciona una instancia.");
            return;
        }
        
        String usernameInput = usernameField.getText();
        if (usernameInput.isEmpty()) {
            usernameInput = "PlayerLFZ";
        }
        prefs.put("lastUsername", usernameInput);
        final String finalUsername = usernameInput;
        
        System.out.println("Jugando instancia: " + inst.getName());
        File gameDir = FileManager.getGameDirectory();

        // Análisis de dependencias para instancias Fabric (asíncrono pero previo al lanzamiento)
        if ("FABRIC".equalsIgnoreCase(inst.getType())) {
            File modsFolder = ModManagerService.getModsDirectory(inst.getName());
            new Thread(() -> {
                List<ModDependencyAnalyzer.AnalysisResult> depErrors =
                    ModDependencyAnalyzer.analyze(modsFolder);

                Platform.runLater(() -> {
                    if (!depErrors.isEmpty()) {
                        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
                        alert.setTitle("⚠ Dependencias Faltantes");
                        alert.setHeaderText("Algunos mods podrían requerir otros mods para funcionar.");
                        alert.setContentText(ModDependencyAnalyzer.buildAlertMessage(depErrors) + "\n\n¿Deseas iniciar el juego de todos modos?");
                        
                        ButtonType btnYes = new ButtonType("Jugar de todos modos", ButtonBar.ButtonData.YES);
                        ButtonType btnNo = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
                        alert.getButtonTypes().setAll(btnYes, btnNo);

                        alert.getDialogPane().setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
                        
                        java.util.Optional<ButtonType> result = alert.showAndWait();
                        if (result.isPresent() && result.get() == btnYes) {
                            launchAfterDependencyCheck(inst, finalUsername, gameDir);
                        }
                    } else {
                        // Sin errores, proceder con el lanzamiento normal
                        launchAfterDependencyCheck(inst, finalUsername, gameDir);
                    }
                });
            }).start();
            return; // El hilo callback continuará el flujo
        }

        // Para instancias Vanilla, lanzar directamente
        launchAfterDependencyCheck(inst, finalUsername, gameDir);
    }

    private void launchAfterDependencyCheck(com.lfz.models.Instance inst, String finalUsername, File gameDir) {
        // Evitar que el usuario pulse jugar múltiples veces durante la descarga
        if (playButtonLabel != null) {
            playButtonLabel.getParent().getParent().setDisable(true);
        }

        JavaManagerService.ensureJava("25", progressMsg -> {
            Platform.runLater(() -> {
                if (playButtonLabel != null) {
                    playButtonLabel.setText(progressMsg);
                    playButtonLabel.setStyle("-fx-text-fill: white; -fx-font-size: 16px; -fx-font-weight: bold;"); // Un poco más pequeño para que quepa el texto
                }
            });
        }, () -> {
            Platform.runLater(() -> {
                // Restaurar botón
                if (playButtonLabel != null) {
                    playButtonLabel.setText("JUGAR");
                    playButtonLabel.setStyle("-fx-text-fill: white; -fx-font-size: 26px; -fx-font-weight: 900; -fx-translate-y: 5;");
                    playButtonLabel.getParent().getParent().setDisable(false);
                }

                // Ocultar la ventana del launcher
                javafx.stage.Stage stage = (javafx.stage.Stage) mainView.getScene().getWindow();
                stage.hide();
                
                new Thread(() -> {
                    // Actualizar Discord RPC a "Jugando"
                    com.lfz.services.DiscordRPCService.updatePresencePlaying(inst.getVersion() + " (" + inst.getType() + ")");
                    
                    MinecraftLauncherService.launchMinecraft(gameDir, finalUsername, inst);
                    
                    // Volver a mostrar la ventana cuando el juego se cierre
                    Platform.runLater(() -> {
                        stage.show();
                        System.out.println("Juego cerrado. Launcher restaurado.");
                        // Restaurar Discord RPC
                        com.lfz.services.DiscordRPCService.updatePresence("En el Menú Principal", "LFZ Launcher");
                    });
                }).start();
            });
        }, err -> {
            Platform.runLater(() -> {
                System.err.println("Error descargando Java: " + err.getMessage());
                if (playButtonLabel != null) {
                    playButtonLabel.setText("ERROR JAVA");
                    playButtonLabel.setStyle("-fx-text-fill: #ffaa00; -fx-font-size: 16px; -fx-font-weight: bold;");
                    playButtonLabel.getParent().getParent().setDisable(false);
                }
            });
        });
    }
}

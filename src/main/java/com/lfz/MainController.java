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
import com.lfz.services.ShaderManagerService;
import com.lfz.services.ShaderManagerService.LocalShader;
import com.lfz.services.ShaderManagerService.ShaderResult;
import com.lfz.services.ModpackManagerService;
import com.lfz.services.ModpackManagerService.ModpackResult;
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
    @FXML private RadioButton radioOptifine;
    @FXML private RadioButton radioForge;
    @FXML private RadioButton radioNeoForge;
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

    // Shader fields
    @FXML private ListView<LocalShader> localShadersList;
    @FXML private ListView<ShaderResult> apiShadersList;
    @FXML private TextField searchShaderField;
    @FXML private Label shaderStatusLabel;
    @FXML private Label irisWarningLabel;
    @FXML private Button installShaderButton;

    @FXML private Button settingsBtn;
    @FXML private Label gpuStatusLabel;
    @FXML private CheckBox dedicatedGpuCheckBox;
    @FXML private CheckBox showLogsCheckBox;
    @FXML private VBox settingsView;

    // Modpack fields
    @FXML private VBox modpackView;
    @FXML private ComboBox<String> searchModpackVersion;
    @FXML private TextField searchModpackField;
    @FXML private ListView<ModpackResult> apiModpacksList;
    @FXML private Label modpackProgressLabel;
    @FXML private ProgressBar modpackProgressBar;
    @FXML private Button installModpackButton;

    @FXML private Label currentVersionLabel;
    @FXML private Button updateButton;

    public static final String CURRENT_VERSION = "1.3.23";
    private String updateDownloadUrl = null;

    private Preferences prefs = Preferences.userNodeForPackage(MainController.class);

    private List<Instance> instances;
    private File gameDir;
    
    // Cached list of supported OptiFine versions from GitHub


    private java.util.Map<String, Image> imageCache = new java.util.HashMap<>();

    @FXML
    public void initialize() {
        if (currentVersionLabel != null) {
            currentVersionLabel.setText("v" + CURRENT_VERSION);
        }

        com.lfz.services.UpdateCheckerService.checkForUpdates(CURRENT_VERSION, (url) -> {
            javafx.application.Platform.runLater(() -> {
                updateDownloadUrl = url;
                if (updateButton != null) {
                    updateButton.setVisible(true);
                    updateButton.setManaged(true);
                    updateButton.setOnAction(e -> {
                        try {
                            java.awt.Desktop.getDesktop().browse(new java.net.URI("https://lfz-launcher.online"));
                        } catch (Exception ex) {
                            System.err.println("Error abriendo web: " + ex.getMessage());
                        }
                    });
                }
            });
        });

        gameDir = new File(System.getenv("APPDATA"), ".lfzlauncher");
        if (!gameDir.exists()) {
            gameDir.mkdirs();
        }

        // Fetch OptiFine supported versions async to avoid UI freeze
        com.lfz.services.OptifineManagerService.fetchSupportedVersionsAsync(null);

        // ─── Settings: detect GPU on background thread so UI doesn't freeze ───
        new Thread(() -> {
            boolean hasDedicated = com.lfz.services.LauncherSettings.hasDedicatedGpu();
            java.util.List<String> gpus = com.lfz.services.LauncherSettings.getGpuNames();
            boolean useDedicated = com.lfz.services.LauncherSettings.getUseDedicatedGpu();
            Platform.runLater(() -> {
                if (dedicatedGpuCheckBox != null) {
                    dedicatedGpuCheckBox.setSelected(useDedicated);
                    dedicatedGpuCheckBox.setDisable(!hasDedicated);
                }
                if (gpuStatusLabel != null) {
                    if (hasDedicated) {
                        String gpuName = gpus.stream()
                            .filter(g -> g.toLowerCase().contains("nvidia") || g.toLowerCase().contains("amd") || g.toLowerCase().contains("radeon") || g.toLowerCase().contains("geforce") || g.toLowerCase().contains("arc"))
                            .findFirst().orElse("GPU dedicada detectada");
                        gpuStatusLabel.setText(gpuName);
                        gpuStatusLabel.setStyle("-fx-text-fill: #4CAF50; -fx-font-size: 11px;");
                    } else {
                        gpuStatusLabel.setText("No se detectó GPU dedicada");
                        gpuStatusLabel.setStyle("-fx-text-fill: #808090; -fx-font-size: 11px;");
                    }
                }
            });
        }, "gpu-detect").start();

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

        if (searchShaderField != null) {
            PauseTransition shaderSearchDelay = new PauseTransition(Duration.millis(500));
            searchShaderField.textProperty().addListener((obs, oldText, newText) -> {
                shaderSearchDelay.setOnFinished(event -> {
                    if (newText == null || newText.trim().isEmpty()) {
                        if (apiShadersList != null) apiShadersList.getItems().clear();
                        if (shaderStatusLabel != null) shaderStatusLabel.setText("");
                    } else {
                        searchShadersApi();
                    }
                });
                shaderSearchDelay.playFromStart();
            });
        }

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

        if (apiShadersList != null) {
            apiShadersList.setCellFactory(param -> new ListCell<ShaderResult>() {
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
                protected void updateItem(ShaderResult item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        nameLabel.setText(item.name);
                        
                        // Check if installed by name (since shaders don't have explicit modrinth local cache right now)
                        boolean installed = false;
                        Instance currentInst = instanceComboBox.getValue();
                        if (currentInst != null) {
                            List<LocalShader> installedShaders = ShaderManagerService.getInstalledShaders(currentInst.getName());
                            for (LocalShader ls : installedShaders) {
                                // Simple heuristic: if local shader name contains part of the Modrinth shader name
                                if (ls.name.toLowerCase().contains(item.name.toLowerCase().split(" ")[0])) {
                                    installed = true;
                                    break;
                                }
                            }
                        }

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

                        // Load icon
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
        }

        if (apiModpacksList != null) {
            apiModpacksList.setCellFactory(param -> new ListCell<ModpackResult>() {
                private final HBox hbox = new HBox(10);
                private final ImageView imageView = new ImageView();
                private final Label nameLabel = new Label();

                {
                    hbox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                    imageView.setFitHeight(32);
                    imageView.setFitWidth(32);
                    nameLabel.setStyle("-fx-text-fill: white;");
                    hbox.getChildren().addAll(imageView, nameLabel);
                }

                @Override
                protected void updateItem(ModpackResult item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        nameLabel.setText(item.name);
                        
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
        }

        if (searchModpackField != null) {
            PauseTransition modpackSearchDelay = new PauseTransition(Duration.millis(500));
            searchModpackField.textProperty().addListener((obs, oldText, newText) -> {
                modpackSearchDelay.setOnFinished(event -> {
                    if (newText == null || newText.trim().isEmpty()) {
                        if (apiModpacksList != null) apiModpacksList.getItems().clear();
                        if (modpackProgressLabel != null) modpackProgressLabel.setText("");
                    } else {
                        searchModpacksApi();
                    }
                });
                modpackSearchDelay.playFromStart();
            });
            if (searchModpackVersion != null) {
                searchModpackVersion.valueProperty().addListener((obs, oldV, newV) -> {
                    if (searchModpackField.getText() != null && !searchModpackField.getText().trim().isEmpty()) {
                        searchModpacksApi();
                    }
                });
            }
        }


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

        typeGroup = new ToggleGroup();
        radioVanilla.setToggleGroup(typeGroup);
        radioFabric.setToggleGroup(typeGroup);
        radioOptifine.setToggleGroup(typeGroup);
        if (radioForge != null) radioForge.setToggleGroup(typeGroup);
        if (radioNeoForge != null) radioNeoForge.setToggleGroup(typeGroup);
        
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
        
        if (showLogsCheckBox != null) {
            showLogsCheckBox.setSelected(prefs.getBoolean("show_logs", false));
        }
        
        loadInstances();
        com.lfz.services.FabricDownloader.fetchSupportedVersionsAsync(() -> {
            javafx.application.Platform.runLater(() -> {
                String current = newInstVersion.getValue();
                if (current != null) {
                    boolean fabricSupported = com.lfz.services.FabricDownloader.isFabricSupported(current);
                    if (!fabricSupported) {
                        if (radioFabric.isSelected()) radioVanilla.setSelected(true);
                        radioFabric.setDisable(true);
                        radioFabric.setText("Fabric (No Soportado)");
                    } else {
                        radioFabric.setDisable(false);
                        radioFabric.setText("Fabric");
                    }
                }
            });
        });
        
        newInstVersion.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal == null) return;
            
            // Disable Fabric if not supported
            boolean fabricSupported = com.lfz.services.FabricDownloader.isFabricSupported(newVal);
            if (!fabricSupported) {
                if (radioFabric.isSelected()) radioVanilla.setSelected(true);
                radioFabric.setDisable(true);
                radioFabric.setText("Fabric (No Soportado)");
            } else {
                radioFabric.setDisable(false);
                radioFabric.setText("Fabric");
            }
            
            // OptiFine: Verificamos en tiempo real con optifine.net
            boolean optifineSupported = com.lfz.services.OptifineManagerService.isOptifineSupported(newVal);

            if (!optifineSupported) {
                if (radioOptifine.isSelected()) radioVanilla.setSelected(true);
                radioOptifine.setDisable(true);
                radioOptifine.setText("OptiFine (No Soportado)");
            } else {
                radioOptifine.setDisable(false);
                radioOptifine.setText("OptiFine");
            }
        });
        
        new Thread(() -> {
            try {
                System.out.println("Cargando versiones desde Mojang...");
                List<String> versiones = MojangDownloader.getAvailableVersions();
                Platform.runLater(() -> {
                    newInstVersion.getItems().addAll(versiones);
                    newInstVersion.getSelectionModel().select("1.21.1");
                    
                    if (searchModpackVersion != null) {
                        searchModpackVersion.getItems().addAll(versiones);
                        searchModpackVersion.getSelectionModel().select("1.21.1");
                    }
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
                
                styleAlert(alert);
                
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
                styleAlert(errorAlert);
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
            prefs.put("lastInstance", inst.getName());
            loadInstances();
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
        alert.setContentText("\u00bfEst\u00e1s seguro? Esta acci\u00f3n borrar\u00e1 permanentemente todos los mods y archivos de la instancia de tu disco duro.");
        styleAlert(alert);
        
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
        String type = "VANILLA";
        if (radioFabric.isSelected()) type = "FABRIC";
        else if (radioOptifine.isSelected()) type = "OPTIFINE";
        else if (radioForge != null && radioForge.isSelected()) type = "FORGE";
        else if (radioNeoForge != null && radioNeoForge.isSelected()) type = "NEOFORGE";
        
        if (name == null || name.trim().isEmpty()) {
            name = "Instancia_" + ver;
        }
        
        Instance newInst = new Instance(name, ver, type, ram);
        instances.add(newInst);
        InstanceStore.saveInstances(instances);
        prefs.put("lastInstance", newInst.getName());
        loadInstances();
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
                ModrinthService.installModAndDependencies(mod.id, inst.getVersion(), inst.getType(), modsDir, 
                    msg -> Platform.runLater(() -> editStatusLabel.setText(msg)),
                    (id, fileName) -> ModManagerService.markModrinthInstalled(inst.getName(), id, fileName)
                );
                Platform.runLater(() -> {
                    // Refrescar la lista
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
                        alert.setContentText(ModDependencyAnalyzer.buildAlertMessage(depErrors) + "\n\n\u00bfDeseas iniciar el juego de todos modos?");
                        
                        ButtonType btnYes = new ButtonType("Jugar de todos modos", ButtonBar.ButtonData.YES);
                        ButtonType btnNo = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
                        alert.getButtonTypes().setAll(btnYes, btnNo);

                        alert.getDialogPane().setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
                        styleAlert(alert);
                        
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
            // Si Java no está instalado, mostrar un mensaje inmediato en el botón
            String reqJava = JavaManagerService.getRequiredJavaVersion(inst.getVersion());
            if (!JavaManagerService.isJavaInstalled(reqJava)) {
                playButtonLabel.setText("Descargando Java " + reqJava + "...");
                playButtonLabel.setStyle("-fx-text-fill: #ffdd55; -fx-font-size: 14px; -fx-font-weight: bold;");
            }
        }

        JavaManagerService.ensureJava(inst.getVersion(), progressMsg -> {
            Platform.runLater(() -> {
                if (playButtonLabel != null) {
                    playButtonLabel.setText(progressMsg);
                    playButtonLabel.setStyle("-fx-text-fill: white; -fx-font-size: 16px; -fx-font-weight: bold;"); // Un poco más pequeño para que quepa el texto
                }
            });
        }, () -> {
            Platform.runLater(() -> {
                // Mostrar estado de Iniciando
                if (playButtonLabel != null) {
                    playButtonLabel.setText("Iniciando...");
                    playButtonLabel.setStyle("-fx-text-fill: white; -fx-font-size: 20px; -fx-font-weight: 900; -fx-translate-y: 5;");
                }

                javafx.stage.Stage stage = (javafx.stage.Stage) mainView.getScene().getWindow();
                
                new Thread(() -> {
                    // Actualizar Discord RPC a "Jugando"
                    com.lfz.services.DiscordRPCService.updatePresencePlaying(inst.getVersion() + " (" + inst.getType() + ")");
                    
                    try {
                        MinecraftLauncherService.launchMinecraft(gameDir, finalUsername, inst, () -> {
                            Platform.runLater(() -> {
                                stage.hide();
                            });
                        });
                    } catch (Exception launchEx) {
                        // Si el juego falló al iniciar (ej: error descargando OptiFine, Java no encontrado, etc.)
                        Platform.runLater(() -> {
                            // Mostrar error detallado al usuario
                            String errorMsg = launchEx.getCause() != null ? launchEx.getCause().getMessage() : launchEx.getMessage();
                            Alert errorAlert = new Alert(Alert.AlertType.ERROR);
                            errorAlert.setTitle("Error al iniciar el juego");
                            errorAlert.setHeaderText("No se pudo lanzar " + inst.getName());
                            errorAlert.setContentText(errorMsg != null ? errorMsg : "Error desconocido. Revisa la consola.");
                            // Hacer el cuadro de texto expandible para mensajes largos
                            javafx.scene.control.TextArea area = new javafx.scene.control.TextArea(launchEx.toString());
                            area.setEditable(false);
                            area.setWrapText(true);
                            area.setPrefHeight(200);
                            errorAlert.getDialogPane().setExpandableContent(area);
                            styleAlert(errorAlert);
                            errorAlert.show();
                        });
                    }
                    
                    // Volver a mostrar la ventana cuando el juego se cierre
                    Platform.runLater(() -> {
                        stage.show();
                        System.out.println("Juego cerrado. Launcher restaurado.");
                        // Restaurar Discord RPC
                        com.lfz.services.DiscordRPCService.updatePresence("En el Menú Principal", "LFZ Launcher");
                        
                        // Restaurar botón JUGAR
                        if (playButtonLabel != null) {
                            playButtonLabel.setText("JUGAR");
                            playButtonLabel.setStyle("-fx-text-fill: white; -fx-font-size: 26px; -fx-font-weight: 900; -fx-translate-y: 5;");
                            playButtonLabel.getParent().getParent().setDisable(false);
                        }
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

    // ─── Settings Panel ───────────────────────────────────────────────────────

    public void openSettings() {
        if (settingsView != null) {
            settingsView.setVisible(true);
            settingsView.setManaged(true);
        }
    }

    @FXML
    public void closeSettings() {
        if (settingsView != null) {
            settingsView.setVisible(false);
            settingsView.setManaged(false);
        }
    }

    @FXML
    public void showModpackModal() {
        if (modpackView != null) {
            modpackView.setVisible(true);
            modpackView.setManaged(true);
            modpackView.toFront();
        }
    }

    @FXML
    public void closeModpackModal() {
        if (modpackView != null) {
            modpackView.setVisible(false);
            modpackView.setManaged(false);
        }
    }

    @FXML
    public void searchModpacksApi() {
        String query = searchModpackField.getText().trim();
        if (query.isEmpty()) return;
        
        String version = searchModpackVersion != null ? searchModpackVersion.getValue() : null;

        modpackProgressLabel.setText("Buscando...");
        new Thread(() -> {
            try {
                List<ModpackResult> results = ModpackManagerService.searchModpacks(query, version);
                Platform.runLater(() -> {
                    apiModpacksList.getItems().setAll(results);
                    if (results.isEmpty()) {
                        modpackProgressLabel.setText("No se encontraron modpacks.");
                    } else {
                        modpackProgressLabel.setText(results.size() + " modpacks encontrados.");
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> modpackProgressLabel.setText("Error en la búsqueda."));
            }
        }).start();
    }

    @FXML
    public void installSelectedModpack() {
        ModpackResult selected = apiModpacksList.getSelectionModel().getSelectedItem();
        if (selected == null) return;

        installModpackButton.setDisable(true);
        modpackProgressBar.setVisible(true);
        modpackProgressBar.setManaged(true);
        modpackProgressBar.setProgress(-1); // Indeterminate initially
        
        String version = searchModpackVersion != null ? searchModpackVersion.getValue() : null;

        ModpackManagerService.installModpack(selected.id, selected.name, version,
            (progressMsg) -> Platform.runLater(() -> {
                modpackProgressLabel.setText(progressMsg);
                // Approximate progress logic for UI
                if (progressMsg.contains("Descargando mod ")) {
                    try {
                        String[] parts = progressMsg.replace("Descargando mod ", "").replace("...", "").split(" de ");
                        double current = Double.parseDouble(parts[0]);
                        double total = Double.parseDouble(parts[1]);
                        modpackProgressBar.setProgress(current / total);
                    } catch (Exception ignore) {}
                } else if (progressMsg.contains("Extrayendo configuraciones")) {
                    modpackProgressBar.setProgress(0.95);
                } else if (progressMsg.contains("instalado correctamente")) {
                    modpackProgressBar.setProgress(1.0);
                }
            }),
            (safeName) -> Platform.runLater(() -> {
                installModpackButton.setDisable(false);
                modpackProgressBar.setVisible(false);
                modpackProgressBar.setManaged(false);
                closeModpackModal();
                prefs.put("lastInstance", safeName);
                loadInstances(); // Reload instances combo box
            }),
            (e) -> Platform.runLater(() -> {
                modpackProgressLabel.setText("Error: " + e.getMessage());
                installModpackButton.setDisable(false);
                modpackProgressBar.setVisible(false);
                modpackProgressBar.setManaged(false);

    
            })
        );
    }

    public void onDedicatedGpuChanged() {
        if (dedicatedGpuCheckBox != null) {
            com.lfz.services.LauncherSettings.setUseDedicatedGpu(dedicatedGpuCheckBox.isSelected());
        }
    }

    @FXML
    public void onShowLogsChanged() {
        if (showLogsCheckBox != null) {
            prefs.putBoolean("show_logs", showLogsCheckBox.isSelected());
        }
    }

    @FXML
    public void uninstallLauncher() {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Desinstalar Launcher");
        alert.setHeaderText("ADVERTENCIA EXTREMA");
        alert.setContentText("Esto eliminará por completo todos tus mundos, instancias, mods y configuraciones. ¡No se puede deshacer! ¿Estás totalmente seguro?");
        if (alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            
            // Create a progress dialog
            javafx.stage.Stage progressStage = new javafx.stage.Stage();
            progressStage.setTitle("Desinstalando...");
            javafx.scene.control.Label statusLabel = new javafx.scene.control.Label("Preparando para borrar...");
            javafx.scene.control.ProgressBar progressBar = new javafx.scene.control.ProgressBar(0);
            progressBar.setPrefWidth(300);
            javafx.scene.layout.VBox vbox = new javafx.scene.layout.VBox(10, statusLabel, progressBar);
            vbox.setPadding(new javafx.geometry.Insets(20));
            vbox.setAlignment(javafx.geometry.Pos.CENTER);
            progressStage.setScene(new javafx.scene.Scene(vbox));
            progressStage.initModality(javafx.stage.Modality.APPLICATION_MODAL);
            progressStage.show();

            new Thread(() -> {
                try {
                    // Kill any running Minecraft instances to release file locks
                    Platform.runLater(() -> statusLabel.setText("Cerrando instancias abiertas..."));
                    new ProcessBuilder("taskkill", "/F", "/IM", "javaw.exe").start().waitFor();
                    new ProcessBuilder("taskkill", "/F", "/IM", "java.exe").start().waitFor();

                    File appDataDir = new File(System.getenv("APPDATA"), ".lfzlauncher");
                    if (appDataDir.exists()) {
                        // Count total files for progress calculation
                        Platform.runLater(() -> statusLabel.setText("Calculando archivos..."));
                        long totalFiles = java.nio.file.Files.walk(appDataDir.toPath()).count();
                        java.util.concurrent.atomic.AtomicLong deletedCount = new java.util.concurrent.atomic.AtomicLong(0);

                        Platform.runLater(() -> statusLabel.setText("Borrando archivos..."));
                        
                        java.nio.file.Files.walkFileTree(appDataDir.toPath(), new java.nio.file.SimpleFileVisitor<java.nio.file.Path>() {
                            @Override
                            public java.nio.file.FileVisitResult visitFile(java.nio.file.Path file, java.nio.file.attribute.BasicFileAttributes attrs) throws java.io.IOException {
                                java.nio.file.Files.delete(file);
                                updateProgress(deletedCount.incrementAndGet(), totalFiles, progressBar);
                                return java.nio.file.FileVisitResult.CONTINUE;
                            }
                            @Override
                            public java.nio.file.FileVisitResult postVisitDirectory(java.nio.file.Path dir, java.io.IOException exc) throws java.io.IOException {
                                java.nio.file.Files.delete(dir);
                                updateProgress(deletedCount.incrementAndGet(), totalFiles, progressBar);
                                return java.nio.file.FileVisitResult.CONTINUE;
                            }
                        });
                    }

                    Platform.runLater(() -> {
                        statusLabel.setText("¡Borrado completo! Desinstalando programa...");
                        progressBar.setProgress(1.0);
                    });

                    Thread.sleep(1000);
                    
                    // Llamar al desinstalador de Windows que creó jpackage para quitar el programa de "Agregar o quitar programas"
                    // El desinstalador está en Program Files o en la carpeta de instalación del usuario
                    String uninstallerPath1 = "C:\\Program Files\\LFZ Launcher\\unins000.exe";
                    String uninstallerPath2 = System.getenv("LOCALAPPDATA") + "\\Programs\\LFZ Launcher\\unins000.exe";
                    // jpackage genera un script .bat para desinstalar silenciosamente usando wmic o msiexec
                    // Intentamos primero con el nombre del producto exacto via PowerShell
                    String psUninstall = "Get-WmiObject -Class Win32_Product | Where-Object { $_.Name -like 'LFZ Launcher*' } | ForEach-Object { $_.Uninstall() }";
                    new ProcessBuilder("powershell.exe", "-WindowStyle", "Hidden", "-Command", psUninstall).start();
                    
                    Thread.sleep(2000);
                    System.exit(0);
                    
                } catch (Exception e) {
                    e.printStackTrace();
                    Platform.runLater(() -> {
                        statusLabel.setText("Error al borrar algunos archivos.");
                        Alert errorAlert = new Alert(Alert.AlertType.ERROR, "Error: " + e.getMessage());
                        errorAlert.show();
                    });
                }
            }).start();
        }
    }

    private void updateProgress(long current, long total, javafx.scene.control.ProgressBar bar) {
        Platform.runLater(() -> bar.setProgress((double) current / total));
    }

    @FXML
    public void openUpdateLink() {
        if (updateDownloadUrl != null) {
            try {
                java.awt.Desktop.getDesktop().browse(new java.net.URI(updateDownloadUrl));
            } catch (Exception e) {
                System.err.println("No se pudo abrir el enlace de actualización: " + e.getMessage());
            }
        }
    }

    // ─── Shader Panel ─────────────────────────────────────────────────────────

    public void reloadLocalShaders() {
        Instance inst = instanceComboBox.getValue();
        if (inst == null || localShadersList == null) return;
        localShadersList.getItems().setAll(ShaderManagerService.getInstalledShaders(inst.getName()));

        if (irisWarningLabel != null) {
            boolean isOptifine = "OPTIFINE".equalsIgnoreCase(inst.getType());
            boolean hasIris = ShaderManagerService.isIrisInstalled(inst.getName());
            if (isOptifine) {
                irisWarningLabel.setText("✔ OptiFine detectado. ¡Listo para usar shaders de forma nativa!");
                irisWarningLabel.setStyle("-fx-text-fill: #4CAF50; -fx-font-size: 11px;");
            } else if (!hasIris) {
                irisWarningLabel.setText("⚠ Iris/Oculus no detectado. Instala el mod desde 'Descargar Mods' para usar shaders.");
                irisWarningLabel.setStyle("-fx-text-fill: #ffaa33; -fx-font-size: 11px;");
            } else {
                irisWarningLabel.setText("✔ Mod de Shaders (Iris/Oculus) detectado. ¡Listo para usar shaders!");
                irisWarningLabel.setStyle("-fx-text-fill: #4CAF50; -fx-font-size: 11px;");
            }
        }
    }

    public void deleteSelectedShader() {
        if (localShadersList == null) return;
        LocalShader selected = localShadersList.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        ShaderManagerService.deleteShader(selected);
        reloadLocalShaders();
    }

    public void searchShadersApi() {
        if (searchShaderField == null || apiShadersList == null) return;
        String query = searchShaderField.getText().trim();
        if (query.isEmpty()) return;

        if (shaderStatusLabel != null) shaderStatusLabel.setText("Buscando shaders...");
        apiShadersList.getItems().clear();

        new Thread(() -> {
            try {
                List<ShaderResult> results = ShaderManagerService.searchShaders(query);
                Platform.runLater(() -> {
                    apiShadersList.getItems().setAll(results);
                    if (shaderStatusLabel != null) {
                        shaderStatusLabel.setText(results.isEmpty() ? "Sin resultados." : results.size() + " shader(s) encontrados");
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    if (shaderStatusLabel != null) shaderStatusLabel.setText("Error al buscar: " + e.getMessage());
                });
            }
        }, "shader-search").start();
    }

    public void installSelectedShader() {
        if (apiShadersList == null) return;
        ShaderResult selected = apiShadersList.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        Instance inst = instanceComboBox.getValue();
        if (inst == null) return;

        if (installShaderButton != null) installShaderButton.setDisable(true);
        if (shaderStatusLabel != null) shaderStatusLabel.setText("Instalando...");

        new Thread(() -> {
            try {
                ShaderManagerService.installShader(selected.id, inst.getName(), msg ->
                    Platform.runLater(() -> { if (shaderStatusLabel != null) shaderStatusLabel.setText(msg); })
                );
                Platform.runLater(() -> {
                    reloadLocalShaders();
                    if (installShaderButton != null) installShaderButton.setDisable(false);
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    if (shaderStatusLabel != null) shaderStatusLabel.setText("Error: " + e.getMessage());
                    if (installShaderButton != null) installShaderButton.setDisable(false);
                });
            }
        }, "shader-install").start();
    }

    private void styleAlert(Alert alert) {
        DialogPane dialogPane = alert.getDialogPane();
        dialogPane.getStylesheets().add(getClass().getResource("styles.css").toExternalForm());
        dialogPane.getStyleClass().add("custom-alert");
        try {
            javafx.stage.Stage stage = (javafx.stage.Stage) dialogPane.getScene().getWindow();
            stage.getIcons().add(new Image(getClass().getResourceAsStream("/com/lfz/images/logolauncher.png")));
        } catch (Exception e) {}
    }
}

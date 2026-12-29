package com.lfz;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundImage;
import javafx.scene.layout.BackgroundPosition;
import javafx.scene.layout.BackgroundRepeat;
import javafx.scene.layout.BackgroundSize;
import javafx.geometry.Pos;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.util.Duration;
import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.input.TransferMode;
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
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.prefs.Preferences;

public class MainController {

    public static class BackgroundOption {
        public final String id;
        public final String label;

        public BackgroundOption(String id, String label) {
            this.id = id;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    @FXML private StackPane rootPane;
    @FXML private Region windowBorderOverlay;
    @FXML private HBox titleBar;
    @FXML private Button maximizeBtn;
    @FXML private VBox homeView;
    @FXML private HBox mainView;
    @FXML private VBox createView;

    @FXML private HBox navHome;
    @FXML private HBox navCreate;
    @FXML private HBox navModpack;
    @FXML private HBox navImportModpack;
    @FXML private HBox navEdit;
    
    @FXML private TextField usernameField;
    @FXML private ComboBox<Instance> instanceComboBox;
    @FXML private VBox instanceStripContainer;
    @FXML private HBox instanceStrip;
    @FXML private VBox screenshotsContainer;
    @FXML private HBox screenshotsStrip;
    @FXML private HBox heroSkinContainer;
    @FXML private VBox skinStatusCard;
    @FXML private Label heroPlayerTitleLabel;
    @FXML private Label heroPlayerSubtitleLabel;
    @FXML private ImageView heroSkinImageView;
    @FXML private VBox instanceHoverCard;
    @FXML private Label hoverModsLabel;
    @FXML private Label hoverWorldLabel;
    @FXML private Label hoverSpecsLabel;
    @FXML private ImageView dockInstanceIconView;
    @FXML private Label mainInstanceNameLabel;
    @FXML private Label mainInstanceBadgeLabel;
    @FXML private Button playButton;
    @FXML private Label playButtonLabel;
    @FXML private Label playStatusLabel;
    @FXML private javafx.scene.shape.Circle avatarCircle;
    @FXML private Label avatarInitialLabel;
    @FXML private Label accountStatusLabel;
    @FXML private Button msLoginButton;

    private double windowDragOffsetX;
    private double windowDragOffsetY;
    private boolean isWindowMaximized = false;
    private double restoreWindowX;
    private double restoreWindowY;
    private double restoreWindowW;
    private double restoreWindowH;
    private static final Interpolator EASE_OUT_CUBIC = Interpolator.SPLINE(0.2, 0.0, 0.0, 1.0);
    private Instance hoveredInstance;
    private final PauseTransition hoverShowDelay = new PauseTransition(Duration.millis(70));
    private final PauseTransition hoverHideDelay = new PauseTransition(Duration.millis(180));
    private Animation activeHoverAnim;
    private Animation activePageAnim;
    private final java.util.concurrent.atomic.AtomicLong heroSkinRequestSeq = new java.util.concurrent.atomic.AtomicLong(0);
    private final java.util.concurrent.atomic.AtomicLong avatarRequestSeq = new java.util.concurrent.atomic.AtomicLong(0);
    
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
    @FXML private ImageView editInstIconPreview;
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
    @FXML private ImageView settingsSkinPreview;
    @FXML private Label settingsSkinStatusLabel;
    @FXML private CheckBox slimSkinCheckBox;
    @FXML private Button resetOfflineSkinButton;
    @FXML private ComboBox<BackgroundOption> backgroundComboBox;
    @FXML private Label gpuStatusLabel;
    @FXML private CheckBox dedicatedGpuCheckBox;
    @FXML private CheckBox showLogsCheckBox;
    @FXML private VBox settingsView;
    private boolean updatingBackgroundCombo = false;
    private String lastAppliedBackgroundId = "default";

    // Modpack fields
    @FXML private VBox modpackView;
    @FXML private ComboBox<String> searchModpackVersion;
    @FXML private TextField searchModpackField;
    @FXML private ListView<ModpackResult> apiModpacksList;
    @FXML private ComboBox<ModpackManagerService.ModpackVersionOption> modpackVersionCombo;
    @FXML private Label modpackProgressLabel;
    @FXML private ProgressBar modpackProgressBar;
    @FXML private Button installModpackButton;
    private final java.util.concurrent.atomic.AtomicLong modpackVersionsRequestSeq = new java.util.concurrent.atomic.AtomicLong(0);

    // Import Modpack fields
    @FXML private VBox importModpackView;
    @FXML private VBox importDropzone;
    @FXML private Button importCloseButton;
    @FXML private Button importChooseFileButton;
    @FXML private Label importFileLabel;
    @FXML private Label importDetectedInfoLabel;
    @FXML private TextField importInstanceNameField;
    @FXML private ComboBox<String> importRamCombo;
    @FXML private VBox importProgressBox;
    @FXML private Label importProgressLabel;
    @FXML private ProgressBar importProgressBar;
    @FXML private Button importCancelButton;
    @FXML private Button importConfirmButton;
    private File selectedImportFile;

    @FXML private Label currentVersionLabel;
    @FXML private Button updateButton;

    public static final String CURRENT_VERSION = "1.4.0";
    private String updateDownloadUrl = null;

    private Preferences prefs = Preferences.userNodeForPackage(MainController.class);

    private List<Instance> instances;
    private File gameDir;
    
    // Cached list of supported OptiFine versions from GitHub


    private static final int MAX_IMAGE_CACHE = 100;
    private java.util.Map<String, Image> imageCache = new java.util.LinkedHashMap<>(MAX_IMAGE_CACHE + 1, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, Image> eldest) {
            return size() > MAX_IMAGE_CACHE;
        }
    };
    private com.lfz.services.MicrosoftAuthService.LoginHandle activeLoginHandle;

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
                }
            });
        });

        gameDir = FileManager.getGameDirectory();

        // Barra superior arrastrable y feedback táctil del botón JUGAR
        setupWindowDragAndPlayFeedback();

        // Configurar selector de fondos del launcher y restaurar el elegido
        setupBackgroundSelector();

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
            private final HBox hbox = new HBox(12);
            private final ImageView imageView = createRoundedIconView(36);
            private final Label nameLabel = new Label();
            private final Label metaLabel = new Label();
            private final VBox textBox = new VBox(2, nameLabel, metaLabel);
            private final Label badgeLabel = new Label();
            private final Region spacer = new Region();

            {
                hbox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                nameLabel.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 13px;");
                metaLabel.setStyle("-fx-text-fill: #8c8c9c; -fx-font-size: 11px;");
                HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
                hbox.getChildren().addAll(imageView, textBox, spacer, badgeLabel);
            }

            @Override
            protected void updateItem(ModResult item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    nameLabel.setText(item.name);
                    metaLabel.setText(buildCatalogSubtitle(item.author, item.description));

                    Instance currentInst = instanceComboBox.getValue();
                    boolean installed = currentInst != null &&
                        ModManagerService.isModrinthModInstalled(currentInst.getName(), item.id, item.name);

                    if (installed) {
                        nameLabel.setStyle("-fx-text-fill: #98a89a; -fx-font-weight: bold; -fx-font-size: 13px;");
                        badgeLabel.setText("Instalado");
                        badgeLabel.setStyle("-fx-text-fill: #6ee787; -fx-font-size: 11.5px; -fx-font-weight: 600;");
                        badgeLabel.setVisible(true);
                        badgeLabel.setManaged(true);
                    } else {
                        nameLabel.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 13px;");
                        applyDownloadsBadge(badgeLabel, item.downloads);
                    }

                    loadCachedIcon(item.iconUrl, imageView);
                    setGraphic(hbox);
                }
            }
        });

        if (apiShadersList != null) {
            apiShadersList.setCellFactory(param -> new ListCell<ShaderResult>() {
                private final HBox hbox = new HBox(12);
                private final ImageView imageView = createRoundedIconView(36);
                private final Label nameLabel = new Label();
                private final Label metaLabel = new Label();
                private final VBox textBox = new VBox(2, nameLabel, metaLabel);
                private final Label badgeLabel = new Label();
                private final Region spacer = new Region();

                {
                    hbox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                    nameLabel.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 13px;");
                    metaLabel.setStyle("-fx-text-fill: #8c8c9c; -fx-font-size: 11px;");
                    HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
                    hbox.getChildren().addAll(imageView, textBox, spacer, badgeLabel);
                }

                @Override
                protected void updateItem(ShaderResult item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        nameLabel.setText(item.name);
                        metaLabel.setText(buildCatalogSubtitle(item.author, item.description));

                        boolean installed = false;
                        Instance currentInst = instanceComboBox.getValue();
                        if (currentInst != null) {
                            String normShader = item.name.toLowerCase().replaceAll("[^a-z0-9]", "");
                            List<LocalShader> installedShaders = ShaderManagerService.getInstalledShaders(currentInst.getName());
                            for (LocalShader ls : installedShaders) {
                                String baseLocal = ls.name.toLowerCase()
                                    .replaceFirst("\\.zip(\\.disabled)?$", "")
                                    .replaceFirst("[-_]?v?\\d.*$", "")
                                    .replaceAll("[^a-z0-9]", "");
                                if (!normShader.isEmpty() && !baseLocal.isEmpty() &&
                                        (baseLocal.equals(normShader) || normShader.equals(baseLocal))) {
                                    installed = true;
                                    break;
                                }
                            }
                        }

                        if (installed) {
                            nameLabel.setStyle("-fx-text-fill: #98a89a; -fx-font-weight: bold; -fx-font-size: 13px;");
                            badgeLabel.setText("Instalado");
                            badgeLabel.setStyle("-fx-text-fill: #6ee787; -fx-font-size: 11.5px; -fx-font-weight: 600;");
                            badgeLabel.setVisible(true);
                            badgeLabel.setManaged(true);
                        } else {
                            nameLabel.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 13px;");
                            applyDownloadsBadge(badgeLabel, item.downloads);
                        }

                        loadCachedIcon(item.iconUrl, imageView);
                        setGraphic(hbox);
                    }
                }
            });
        }

        if (apiModpacksList != null) {
            apiModpacksList.setCellFactory(param -> new ListCell<ModpackResult>() {
                private final HBox hbox = new HBox(12);
                private final ImageView imageView = createRoundedIconView(38);
                private final Label nameLabel = new Label();
                private final Label metaLabel = new Label();
                private final VBox textBox = new VBox(2, nameLabel, metaLabel);
                private final Label badgeLabel = new Label();
                private final Region spacer = new Region();

                {
                    hbox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                    nameLabel.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 13.5px;");
                    metaLabel.setStyle("-fx-text-fill: #8c8c9c; -fx-font-size: 11px;");
                    HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
                    hbox.getChildren().addAll(imageView, textBox, spacer, badgeLabel);
                }

                @Override
                protected void updateItem(ModpackResult item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        nameLabel.setText(item.name);
                        metaLabel.setText(buildCatalogSubtitle(item.author, item.description));
                        applyDownloadsBadge(badgeLabel, item.downloads);
                        loadCachedIcon(item.iconUrl, imageView);
                        setGraphic(hbox);
                    }
                }
            });

            apiModpacksList.getSelectionModel().selectedItemProperty().addListener((obs, oldSel, newSel) -> {
                loadSelectedModpackVersions(newSel);
            });
        }

        if (searchModpackField != null) {
            PauseTransition modpackSearchDelay = new PauseTransition(Duration.millis(500));
            searchModpackField.textProperty().addListener((obs, oldText, newText) -> {
                modpackSearchDelay.setOnFinished(event -> searchModpacksApi());
                modpackSearchDelay.playFromStart();
            });
            if (searchModpackVersion != null) {
                searchModpackVersion.valueProperty().addListener((obs, oldV, newV) -> {
                    if (modpackView != null && modpackView.isVisible()) {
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
        if (importRamCombo != null) {
            importRamCombo.getItems().addAll("2G", "4G", "6G", "8G", "10G", "12G", "16G");
            importRamCombo.getSelectionModel().select("4G");
        }
        
        String lastUser = prefs.get("lastUsername", "PlayerLFZ");
        usernameField.setText(lastUser);
        PauseTransition skinNameDebounce = new PauseTransition(Duration.millis(600));
        usernameField.textProperty().addListener((obs, oldV, newV) -> {
            if (currentSession != null) return;
            updateHeroSkinAndStatus(instanceComboBox.getValue());
            skinNameDebounce.setOnFinished(ev -> loadHeroPlayerSkinBust());
            skinNameDebounce.playFromStart();
        });

        // Guardar la instancia seleccionada en prefs cada vez que el usuario la cambia y actualizar la tarjeta
        instanceComboBox.setCellFactory(param -> createInstanceComboCell(false));
        instanceComboBox.setButtonCell(createInstanceComboCell(true));
        instanceComboBox.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            updateSelectedInstanceCard(newVal);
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

        // Cell factories para listas locales de Mods y Shaders (estado Activo / Desactivado)
        if (localModsList != null) {
            localModsList.setCellFactory(param -> new ListCell<LocalMod>() {
                @Override
                protected void updateItem(LocalMod item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setStyle("");
                    } else {
                        String cleanName = item.name.replace(".disabled", "");
                        setText((item.enabled ? "\u2714 " : "\u2716 [Desactivado] ") + cleanName);
                        setStyle(item.enabled ? "-fx-text-fill: white;" : "-fx-text-fill: #777788;");
                    }
                }
            });
        }

        if (localShadersList != null) {
            localShadersList.setCellFactory(param -> new ListCell<LocalShader>() {
                @Override
                protected void updateItem(LocalShader item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setStyle("");
                    } else {
                        String cleanName = item.name.replace(".disabled", "");
                        setText((item.enabled ? "\u2714 " : "\u2716 [Desactivado] ") + cleanName);
                        setStyle(item.enabled ? "-fx-text-fill: white;" : "-fx-text-fill: #777788;");
                    }
                }
            });
        }

        // Placeholders y soporte drag & drop
        configureListPlaceholders();
        setupImportDropzone();
        setupInstanceHoverCard();
        refreshOfflineAvatarFallback();
        refreshOfflineSkinSettingsUi();
        loadHeroPlayerSkinBust();

        // Restaurar sesión Microsoft guardada si existe y sigue válida/renovable
        com.lfz.services.MicrosoftAuthService.restoreOrRefreshSession(
            session -> Platform.runLater(() -> applyMicrosoftSession(session)),
            null
        );

        // Inicializar Discord RPC en segundo plano para no bloquear el arranque de UI
        Thread rpcThread = new Thread(com.lfz.services.DiscordRPCService::init, "discord-rpc-init");
        rpcThread.setDaemon(true);
        rpcThread.start();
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
            updateSelectedInstanceCard(instanceComboBox.getValue());
        } else {
            updateSelectedInstanceCard(null);
        }
    }

    private ListCell<Instance> createInstanceComboCell(boolean compact) {
        return new ListCell<Instance>() {
            private final HBox box = new HBox(8);
            private final ImageView icon = createRoundedIconView(compact ? 18 : 22);
            private final Label label = new Label();

            {
                box.setAlignment(Pos.CENTER_LEFT);
                label.setStyle("-fx-text-fill: #e4e4ec; -fx-font-size: 12.5px;");
                label.setMaxWidth(compact ? 180 : 210);
                box.getChildren().addAll(icon, label);
            }

            @Override
            protected void updateItem(Instance item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    label.setText(item.getName());
                    icon.setImage(com.lfz.services.InstanceIconService.resolveInstanceImage(item));
                    setGraphic(box);
                }
            }
        };
    }

    private void refreshInstanceStrip(Instance selectedInst) {
        if (instanceStrip == null || instanceStripContainer == null) return;
        instanceStrip.getChildren().clear();

        boolean hasAny = instances != null && !instances.isEmpty();
        instanceStripContainer.setVisible(hasAny);
        instanceStripContainer.setManaged(hasAny);
        if (!hasAny) return;

        for (Instance item : instances) {
            boolean isSelected = selectedInst != null && selectedInst.getName().equals(item.getName());
            HBox tile = new HBox(10);
            tile.setAlignment(Pos.CENTER_LEFT);
            tile.getStyleClass().add(isSelected ? "instance-tile-active" : "instance-tile");
            tile.setMinWidth(Region.USE_PREF_SIZE);

            ImageView iconView = createRoundedIconView(34);
            iconView.setImage(com.lfz.services.InstanceIconService.resolveInstanceImage(item));

            Label nameLbl = new Label(item.getName());
            nameLbl.setStyle("-fx-text-fill: white; -fx-font-weight: 700; -fx-font-size: 12.5px;");
            nameLbl.setMaxWidth(145);

            Label metaLbl = new Label(item.getType() + " " + item.getVersion());
            metaLbl.setStyle("-fx-text-fill: #9898a8; -fx-font-size: 10.5px;");

            VBox metaBox = new VBox(1, nameLbl, metaLbl);
            tile.getChildren().addAll(iconView, metaBox);

            tile.setOnMouseClicked(e -> {
                if (instanceComboBox.getValue() != item) {
                    instanceComboBox.getSelectionModel().select(item);
                }
                if (e.getClickCount() == 2 && !playButton.isDisabled()) {
                    handlePlayButton();
                }
            });

            tile.setOnMouseEntered(e -> scheduleInstanceHoverCard(item, tile));
            tile.setOnMouseExited(e -> {
                hoverShowDelay.stop();
                hoverHideDelay.playFromStart();
            });
            attachSubtleCardHoverAndPress(tile, -2.0, 1.0, 0.975);

            com.lfz.services.InstanceIconService.fetchMissingModpackIconAsync(item, () -> {
                Instance current = instanceComboBox.getValue();
                if (dockInstanceIconView != null && current != null) {
                    dockInstanceIconView.setImage(com.lfz.services.InstanceIconService.resolveInstanceImage(current));
                }
                instanceComboBox.setButtonCell(createInstanceComboCell(true));
                refreshInstanceStrip(current);
            });

            instanceStrip.getChildren().add(tile);
        }
    }

    private void updateSelectedInstanceCard(Instance inst) {
        if (dockInstanceIconView != null) {
            dockInstanceIconView.setImage(com.lfz.services.InstanceIconService.resolveInstanceImage(inst));
        }
        if (inst != null) {
            prefs.put("lastInstance", inst.getName());
            if (mainInstanceNameLabel != null) {
                mainInstanceNameLabel.setText(inst.getName());
            }
            if (mainInstanceBadgeLabel != null) {
                mainInstanceBadgeLabel.setText(inst.getType() + " " + inst.getVersion() + "  (" + inst.getRam() + " RAM)");
                mainInstanceBadgeLabel.setVisible(true);
                mainInstanceBadgeLabel.setManaged(true);
            }
            if (playStatusLabel != null) playStatusLabel.setText("Listo para jugar");
        } else {
            if (mainInstanceNameLabel != null) mainInstanceNameLabel.setText("Sin instancias");
            if (mainInstanceBadgeLabel != null) {
                mainInstanceBadgeLabel.setVisible(false);
                mainInstanceBadgeLabel.setManaged(false);
            }
            if (playStatusLabel != null) playStatusLabel.setText("Crea o importa una instancia");
        }
        refreshInstanceStrip(inst);
        refreshScreenshotsStrip(inst);
        updateHeroSkinAndStatus(inst);
    }

    private void setupInstanceHoverCard() {
        hoverHideDelay.setOnFinished(ev -> hideInstanceHoverCardAnimated());
        if (instanceHoverCard != null) {
            instanceHoverCard.setOnMouseEntered(e -> hoverHideDelay.stop());
            instanceHoverCard.setOnMouseExited(e -> hoverHideDelay.playFromStart());
        }
    }

    private void scheduleInstanceHoverCard(Instance item, HBox tile) {
        hoverHideDelay.stop();
        if (instanceHoverCard != null && instanceHoverCard.isVisible()) {
            // Si ya esta abierto, transicion suave inmediata a la nueva tarjeta
            showInstanceHoverCard(item, tile);
            return;
        }
        hoverShowDelay.setOnFinished(ev -> showInstanceHoverCard(item, tile));
        hoverShowDelay.playFromStart();
    }

    private void showInstanceHoverCard(Instance item, HBox tile) {
        if (instanceHoverCard == null || item == null) return;
        hoverHideDelay.stop();
        hoveredInstance = item;

        com.lfz.services.InstanceDetailsService.InstanceSummary summary =
            com.lfz.services.InstanceDetailsService.readSummary(item);

        if (hoverModsLabel != null) {
            hoverModsLabel.setText(summary.enabledMods == 1
                ? "Mods: 1 activo"
                : "Mods: " + summary.enabledMods + " activos");
        }
        if (hoverWorldLabel != null) {
            if (summary.lastWorldName != null) {
                String whenPart = summary.lastWorldWhen != null && !summary.lastWorldWhen.isEmpty()
                    ? " (" + summary.lastWorldWhen + ")" : "";
                hoverWorldLabel.setText("Último mundo: " + summary.lastWorldName + whenPart);
            } else {
                hoverWorldLabel.setText("Último mundo: Sin partidas aún");
            }
        }
        if (hoverSpecsLabel != null) {
            hoverSpecsLabel.setText("Java " + summary.javaVersion + "  |  " + item.getRam() + " asignados");
        }

        double targetX = 28;
        if (tile != null && instanceHoverCard.getParent() instanceof StackPane heroPane) {
            try {
                double relX = tile.localToScene(0, 0).getX() - heroPane.localToScene(0, 0).getX();
                double maxAllowed = Math.max(28, heroPane.getWidth() - 290);
                targetX = Math.max(28, Math.min(maxAllowed, relX));
            } catch (Exception ignored) {}
        }

        if (activeHoverAnim != null) {
            activeHoverAnim.stop();
        }

        if (!instanceHoverCard.isVisible()) {
            instanceHoverCard.setTranslateX(targetX);
            instanceHoverCard.setTranslateY(-94);
            instanceHoverCard.setScaleX(0.97);
            instanceHoverCard.setScaleY(0.97);
            instanceHoverCard.setOpacity(0);
            instanceHoverCard.setVisible(true);
            instanceHoverCard.setManaged(true);
            instanceHoverCard.toFront();

            FadeTransition ft = new FadeTransition(Duration.millis(210), instanceHoverCard);
            ft.setToValue(1.0);
            ft.setInterpolator(EASE_OUT_CUBIC);

            TranslateTransition tt = new TranslateTransition(Duration.millis(210), instanceHoverCard);
            tt.setToY(-102);
            tt.setInterpolator(EASE_OUT_CUBIC);

            ScaleTransition st = new ScaleTransition(Duration.millis(210), instanceHoverCard);
            st.setToX(1.0);
            st.setToY(1.0);
            st.setInterpolator(EASE_OUT_CUBIC);

            ParallelTransition pt = new ParallelTransition(ft, tt, st);
            activeHoverAnim = pt;
            pt.play();
        } else {
            instanceHoverCard.toFront();
            FadeTransition ft = new FadeTransition(Duration.millis(150), instanceHoverCard);
            ft.setToValue(1.0);
            ft.setInterpolator(EASE_OUT_CUBIC);

            TranslateTransition tt = new TranslateTransition(Duration.millis(170), instanceHoverCard);
            tt.setToX(targetX);
            tt.setToY(-102);
            tt.setInterpolator(EASE_OUT_CUBIC);

            ScaleTransition st = new ScaleTransition(Duration.millis(150), instanceHoverCard);
            st.setToX(1.0);
            st.setToY(1.0);
            st.setInterpolator(EASE_OUT_CUBIC);

            ParallelTransition pt = new ParallelTransition(ft, tt, st);
            activeHoverAnim = pt;
            pt.play();
        }
    }

    private void hideInstanceHoverCardAnimated() {
        if (instanceHoverCard == null || !instanceHoverCard.isVisible()) return;
        if (activeHoverAnim != null) {
            activeHoverAnim.stop();
        }
        FadeTransition ft = new FadeTransition(Duration.millis(150), instanceHoverCard);
        ft.setToValue(0.0);
        ft.setInterpolator(EASE_OUT_CUBIC);

        TranslateTransition tt = new TranslateTransition(Duration.millis(150), instanceHoverCard);
        tt.setToY(-96);
        tt.setInterpolator(EASE_OUT_CUBIC);

        ScaleTransition st = new ScaleTransition(Duration.millis(150), instanceHoverCard);
        st.setToX(0.98);
        st.setToY(0.98);
        st.setInterpolator(EASE_OUT_CUBIC);

        ParallelTransition pt = new ParallelTransition(ft, tt, st);
        pt.setOnFinished(e -> {
            instanceHoverCard.setVisible(false);
            instanceHoverCard.setManaged(false);
        });
        activeHoverAnim = pt;
        pt.play();
    }

    private void hideInstanceHoverCard() {
        hoverShowDelay.stop();
        hoverHideDelay.stop();
        if (activeHoverAnim != null) {
            activeHoverAnim.stop();
        }
        if (instanceHoverCard != null) {
            instanceHoverCard.setVisible(false);
            instanceHoverCard.setManaged(false);
        }
    }

    private void refreshScreenshotsStrip(Instance inst) {
        if (screenshotsStrip == null || screenshotsContainer == null) return;
        screenshotsStrip.getChildren().clear();

        if (inst == null) {
            screenshotsContainer.setVisible(false);
            screenshotsContainer.setManaged(false);
            return;
        }
        screenshotsContainer.setVisible(true);
        screenshotsContainer.setManaged(true);

        List<File> shots = com.lfz.services.InstanceDetailsService.getRecentScreenshots(inst.getName(), 3);
        if (shots.isEmpty()) {
            Label emptyLbl = new Label("Sin capturas aún — pulsa F2 dentro del juego");
            emptyLbl.setStyle("-fx-text-fill: rgba(255,255,255,0.58); -fx-font-size: 11.5px;");
            screenshotsStrip.getChildren().add(emptyLbl);
            return;
        }

        for (File f : shots) {
            ImageView iv = new ImageView(new Image(f.toURI().toString(), 208, 118, true, true, true));
            iv.setFitWidth(104);
            iv.setFitHeight(59);
            iv.setPreserveRatio(false);
            Rectangle clip = new Rectangle(104, 59);
            clip.setArcWidth(8);
            clip.setArcHeight(8);
            iv.setClip(clip);

            StackPane frame = new StackPane(iv);
            frame.getStyleClass().add("screenshot-thumb-box");
            frame.setMinSize(106, 61);
            frame.setMaxSize(106, 61);
            frame.setOnMouseClicked(e -> openFileOrDirInDesktop(f, null));
            attachSubtleCardHoverAndPress(frame, -1.5, 1.03, 0.97);
            screenshotsStrip.getChildren().add(frame);
        }
    }

    private void updateHeroSkinAndStatus(Instance inst) {
        String nick = (currentSession != null && currentSession.username != null)
            ? currentSession.username
            : (usernameField != null && usernameField.getText() != null && !usernameField.getText().isBlank()
                ? usernameField.getText().trim() : "Steykel");

        if (heroPlayerTitleLabel != null) {
            heroPlayerTitleLabel.setText(nick + "  ·  Java Edition");
        }
        if (heroPlayerSubtitleLabel != null) {
            if (inst == null) {
                heroPlayerSubtitleLabel.setText("Sin instancia activa");
            } else {
                com.lfz.services.InstanceDetailsService.InstanceSummary s =
                    com.lfz.services.InstanceDetailsService.readSummary(inst);
                if (s.enabledMods > 0) {
                    heroPlayerSubtitleLabel.setText(s.enabledMods == 1 ? "1 mod listo" : s.enabledMods + " mods listos");
                } else {
                    heroPlayerSubtitleLabel.setText(inst.getType() + " " + inst.getVersion());
                }
            }
        }
    }

    private void loadHeroPlayerSkinBust() {
        if (heroSkinImageView == null) return;
        final long reqId = heroSkinRequestSeq.incrementAndGet();
        final boolean isOffline = (currentSession == null);
        String key = (!isOffline && currentSession.uuid != null && !currentSession.uuid.isBlank())
            ? currentSession.uuid
            : (usernameField != null && usernameField.getText() != null ? usernameField.getText().trim() : "Steykel");
        com.lfz.services.InstanceDetailsService.loadSkinBustAsync(key, isOffline, img -> {
            if (reqId != heroSkinRequestSeq.get()) return;
            if (heroSkinImageView != null && img != null) {
                boolean hadPrev = heroSkinImageView.getImage() != null;
                heroSkinImageView.setImage(img);
                if (!hadPrev || heroSkinImageView.getOpacity() >= 0.95) {
                    heroSkinImageView.setOpacity(0.25);
                    FadeTransition ft = new FadeTransition(Duration.millis(220), heroSkinImageView);
                    ft.setToValue(1.0);
                    ft.setInterpolator(EASE_OUT_CUBIC);
                    ft.play();
                }
            }
        });
    }

    private void openFileOrDirInDesktop(File target, Label statusLabel) {
        if (target == null) return;
        try {
            if (!target.exists() && target.getName().indexOf('.') == -1) {
                target.mkdirs();
            }
            String os = System.getProperty("os.name", "").toLowerCase();
            if (!os.contains("win") && !os.contains("mac")) {
                new ProcessBuilder("xdg-open", target.getAbsolutePath()).start();
                return;
            }
            if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.OPEN)) {
                java.awt.Desktop.getDesktop().open(target);
            } else if (os.contains("win")) {
                new ProcessBuilder("explorer.exe", target.getAbsolutePath()).start();
            } else {
                new ProcessBuilder("open", target.getAbsolutePath()).start();
            }
        } catch (Exception e) {
            if (statusLabel != null) {
                statusLabel.setText("No se pudo abrir: " + e.getMessage());
            }
        }
    }

    private void openUrlInBrowser(String url) {
        if (url == null || url.isBlank()) return;
        try {
            String os = System.getProperty("os.name", "").toLowerCase();
            if (!os.contains("win") && !os.contains("mac")) {
                new ProcessBuilder("xdg-open", url).start();
                return;
            }
            if (java.awt.Desktop.isDesktopSupported() && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
                java.awt.Desktop.getDesktop().browse(new java.net.URI(url));
            }
        } catch (Exception ex) {
            System.err.println("No se pudo abrir el navegador: " + ex.getMessage());
        }
    }

    @FXML
    public void openScreenshotsFolder() {
        Instance inst = instanceComboBox.getValue();
        if (inst == null) return;
        File dir = com.lfz.services.InstanceDetailsService.getScreenshotsDirectory(inst.getName());
        if (!dir.exists()) dir.mkdirs();
        openFileOrDirInDesktop(dir, null);
    }

    @FXML
    public void openHoverInstanceFolder() {
        Instance target = hoveredInstance != null ? hoveredInstance : instanceComboBox.getValue();
        if (target == null) return;
        File dir = FileManager.getInstanceDirectory(target.getName());
        if (!dir.exists()) dir.mkdirs();
        openFileOrDirInDesktop(dir, null);
    }

    @FXML
    public void openHoverInstanceScreenshots() {
        Instance target = hoveredInstance != null ? hoveredInstance : instanceComboBox.getValue();
        if (target == null) return;
        File dir = com.lfz.services.InstanceDetailsService.getScreenshotsDirectory(target.getName());
        if (!dir.exists()) dir.mkdirs();
        openFileOrDirInDesktop(dir, null);
    }

    private void setupWindowDragAndPlayFeedback() {
        if (titleBar != null) {
            titleBar.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !(e.getTarget() instanceof Button)) {
                    toggleMaximizeWindow();
                }
            });
            titleBar.setOnMousePressed(e -> {
                if (titleBar.getScene() != null && titleBar.getScene().getWindow() != null) {
                    windowDragOffsetX = e.getScreenX() - titleBar.getScene().getWindow().getX();
                    windowDragOffsetY = e.getScreenY() - titleBar.getScene().getWindow().getY();
                }
            });
            titleBar.setOnMouseDragged(e -> {
                if (titleBar.getScene() != null && titleBar.getScene().getWindow() instanceof javafx.stage.Stage stage) {
                    if (isWindowMaximized) {
                        double relX = e.getScreenX() / Math.max(1.0, stage.getWidth());
                        toggleMaximizeWindow();
                        windowDragOffsetX = stage.getWidth() * Math.min(0.85, Math.max(0.15, relX));
                        windowDragOffsetY = 16;
                    }
                    stage.setX(e.getScreenX() - windowDragOffsetX);
                    stage.setY(e.getScreenY() - windowDragOffsetY);
                }
            });
        }
        attachPressFeedback(playButton, 0.96);
        attachPressFeedback(settingsBtn, 0.94);
        attachPressFeedback(skinStatusCard, 0.97);
        attachPressFeedback(installModpackButton, 0.97);
        attachPressFeedback(importConfirmButton, 0.97);

        HBox[] navItems = { navHome, navCreate, navModpack, navImportModpack, navEdit };
        for (HBox nav : navItems) {
            if (nav == null) continue;
            nav.setOnMouseEntered(e -> animateTranslateX(nav, 3.0, 140));
            nav.setOnMouseExited(e -> animateTranslateX(nav, 0.0, 140));
            attachPressFeedback(nav, 0.98);
        }
    }

    private void attachPressFeedback(Node node, double pressedScale) {
        if (node == null) return;
        node.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> animateScale(node, pressedScale, 110));
        node.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> animateScale(node, 1.0, 150));
        node.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
            if (node.getScaleX() != 1.0) animateScale(node, 1.0, 150);
        });
    }

    private void attachSubtleCardHoverAndPress(Node node, double liftY, double hoverScale, double pressedScale) {
        if (node == null) return;
        node.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_ENTERED, e -> {
            animateTranslateY(node, liftY, 150);
            if (hoverScale != 1.0) animateScale(node, hoverScale, 150);
        });
        node.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_EXITED, e -> {
            animateTranslateY(node, 0.0, 150);
            animateScale(node, 1.0, 150);
        });
        node.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> animateScale(node, pressedScale, 100));
        node.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> animateScale(node, hoverScale, 140));
    }

    private void animateTranslateX(Node node, double targetX, double millis) {
        TranslateTransition tt = new TranslateTransition(Duration.millis(millis), node);
        tt.setToX(targetX);
        tt.setInterpolator(EASE_OUT_CUBIC);
        tt.play();
    }

    private void animateTranslateY(Node node, double targetY, double millis) {
        TranslateTransition tt = new TranslateTransition(Duration.millis(millis), node);
        tt.setToY(targetY);
        tt.setInterpolator(EASE_OUT_CUBIC);
        tt.play();
    }

    private void animateScale(Node node, double targetScale, double millis) {
        ScaleTransition st = new ScaleTransition(Duration.millis(millis), node);
        st.setToX(targetScale);
        st.setToY(targetScale);
        st.setInterpolator(EASE_OUT_CUBIC);
        st.play();
    }

    @FXML
    public void minimizeWindow() {
        if (rootPane != null && rootPane.getScene() != null && rootPane.getScene().getWindow() instanceof javafx.stage.Stage stage) {
            stage.setIconified(true);
        }
    }

    @FXML
    public void toggleMaximizeWindow() {
        if (rootPane == null || rootPane.getScene() == null || !(rootPane.getScene().getWindow() instanceof javafx.stage.Stage stage)) {
            return;
        }
        if (!isWindowMaximized) {
            restoreWindowX = stage.getX();
            restoreWindowY = stage.getY();
            restoreWindowW = stage.getWidth();
            restoreWindowH = stage.getHeight();

            java.util.List<javafx.stage.Screen> screens = javafx.stage.Screen.getScreensForRectangle(
                stage.getX(), stage.getY(), Math.max(1, stage.getWidth()), Math.max(1, stage.getHeight())
            );
            javafx.stage.Screen targetScreen = screens.isEmpty() ? javafx.stage.Screen.getPrimary() : screens.get(0);
            javafx.geometry.Rectangle2D bounds = targetScreen.getVisualBounds();

            stage.setX(bounds.getMinX());
            stage.setY(bounds.getMinY());
            stage.setWidth(bounds.getWidth());
            stage.setHeight(bounds.getHeight());
            isWindowMaximized = true;
            if (maximizeBtn != null) maximizeBtn.setText("\u2750");
            if (rootPane.getClip() instanceof javafx.scene.shape.Rectangle clip) {
                clip.setArcWidth(0);
                clip.setArcHeight(0);
            }
            if (windowBorderOverlay != null) {
                windowBorderOverlay.setVisible(false);
                windowBorderOverlay.setManaged(false);
            }
        } else {
            stage.setX(restoreWindowX);
            stage.setY(restoreWindowY);
            stage.setWidth(restoreWindowW);
            stage.setHeight(restoreWindowH);
            isWindowMaximized = false;
            if (maximizeBtn != null) maximizeBtn.setText("\u25A1");
            if (rootPane.getClip() instanceof javafx.scene.shape.Rectangle clip) {
                clip.setArcWidth(24);
                clip.setArcHeight(24);
            }
            if (windowBorderOverlay != null) {
                windowBorderOverlay.setVisible(true);
                windowBorderOverlay.setManaged(true);
            }
        }
        Platform.runLater(rootPane::requestLayout);
    }

    @FXML
    public void closeWindow() {
        com.lfz.services.DiscordRPCService.shutdown();
        com.lfz.services.LocalSkinServer.stopIfRunning();
        Platform.exit();
        System.exit(0);
    }

    private void setActiveNav(HBox activeItem) {
        HBox[] items = { navHome, navCreate, navModpack, navImportModpack, navEdit };
        for (HBox item : items) {
            if (item == null) continue;
            boolean active = (item == activeItem);
            item.getStyleClass().remove("nav-item-active");
            if (active) item.getStyleClass().add("nav-item-active");
            for (Node child : item.getChildren()) {
                if (child instanceof SVGPath svg) {
                    svg.setFill(Color.web(active ? "#E63946" : "#a0a0b0"));
                } else if (child instanceof Label lbl) {
                    lbl.getStyleClass().remove("nav-label-active");
                    if (active) lbl.getStyleClass().add("nav-label-active");
                }
            }
        }
    }

    private void animateWorkspacePageEntrance(Node page) {
        if (page == null) return;
        if (activePageAnim != null) {
            activePageAnim.stop();
        }
        page.setOpacity(0);
        page.setTranslateY(8);
        page.setScaleX(0.992);
        page.setScaleY(0.992);

        FadeTransition ft = new FadeTransition(Duration.millis(210), page);
        ft.setToValue(1.0);
        ft.setInterpolator(EASE_OUT_CUBIC);

        TranslateTransition tt = new TranslateTransition(Duration.millis(210), page);
        tt.setToY(0);
        tt.setInterpolator(EASE_OUT_CUBIC);

        ScaleTransition st = new ScaleTransition(Duration.millis(210), page);
        st.setToX(1.0);
        st.setToY(1.0);
        st.setInterpolator(EASE_OUT_CUBIC);

        ParallelTransition pt = new ParallelTransition(ft, tt, st);
        activePageAnim = pt;
        pt.play();
    }

    private void showOverlayModal(VBox page, HBox navItem) {
        hideInstanceHoverCard();
        VBox[] allPages = { createView, editView, settingsView, modpackView, importModpackView };
        for (VBox p : allPages) {
            if (p != null && p != page) {
                p.setVisible(false);
                p.setManaged(false);
            }
        }
        if (homeView != null) {
            homeView.setVisible(page == null);
            homeView.setManaged(page == null);
        }
        setActiveNav(navItem != null ? navItem : navHome);
        if (page != null) {
            page.setVisible(true);
            page.setManaged(true);
            page.toFront();
            animateWorkspacePageEntrance(page);
            Platform.runLater(page::requestLayout);
        }
    }

    private void hideAllOverlayModals() {
        hideInstanceHoverCard();
        VBox[] allPages = { createView, editView, settingsView, modpackView, importModpackView };
        boolean hadOpenPage = false;
        for (VBox p : allPages) {
            if (p != null) {
                if (p.isVisible()) hadOpenPage = true;
                p.setVisible(false);
                p.setManaged(false);
            }
        }
        if (homeView != null) {
            boolean wasHidden = !homeView.isVisible();
            homeView.setVisible(true);
            homeView.setManaged(true);
            homeView.toFront();
            updateSelectedInstanceCard(instanceComboBox.getValue());
            if (hadOpenPage || wasHidden) {
                animateWorkspacePageEntrance(homeView);
            }
            Platform.runLater(homeView::requestLayout);
        }
        setActiveNav(navHome);
    }

    @FXML
    public void showHome() {
        hideAllOverlayModals();
    }

    @FXML
    public void closeActiveModal() {
        if ((importCancelButton != null && importCancelButton.isDisabled())
                || (installModpackButton != null && installModpackButton.isDisabled())) {
            return;
        }
        hideAllOverlayModals();
    }

    private ImageView createRoundedIconView(double size) {
        ImageView iv = new ImageView();
        iv.setFitHeight(size);
        iv.setFitWidth(size);
        Rectangle clip = new Rectangle(size, size);
        clip.setArcWidth(10);
        clip.setArcHeight(10);
        iv.setClip(clip);
        return iv;
    }

    private void loadCachedIcon(String iconUrl, ImageView imageView) {
        if (iconUrl != null && !iconUrl.isEmpty()) {
            String finalUrl = iconUrl;
            if (finalUrl.endsWith(".webp")) {
                try {
                    finalUrl = "https://images.weserv.nl/?url=" + java.net.URLEncoder.encode(finalUrl, "UTF-8") + "&output=png";
                } catch (Exception ignored) {}
            }
            if (!imageCache.containsKey(finalUrl)) {
                imageCache.put(finalUrl, new Image(finalUrl, true));
            }
            imageView.setImage(imageCache.get(finalUrl));
        } else {
            imageView.setImage(null);
        }
    }

    private String buildCatalogSubtitle(String author, String description) {
        if (description != null && !description.isBlank()) {
            String clean = description.replaceAll("\\s+", " ").trim();
            if (clean.length() > 64) clean = clean.substring(0, 61) + "...";
            if (author != null && !author.isBlank()) {
                return clean + " (de " + author.trim() + ")";
            }
            return clean;
        }
        return (author != null && !author.isBlank()) ? "Autor: " + author.trim() : "";
    }

    private void applyDownloadsBadge(Label badgeLabel, int downloads) {
        if (downloads <= 0) {
            badgeLabel.setVisible(false);
            badgeLabel.setManaged(false);
            return;
        }
        String text = downloads >= 1_000_000
                ? String.format(java.util.Locale.US, "%.1fM", downloads / 1_000_000.0)
                : (downloads >= 1_000 ? (downloads / 1_000) + "K" : String.valueOf(downloads));
        badgeLabel.setText(text + " descargas");
        badgeLabel.setStyle("-fx-text-fill: #7f7f90; -fx-font-size: 11.5px;");
        badgeLabel.setVisible(true);
        badgeLabel.setManaged(true);
    }

    private void configureListPlaceholders() {
        if (localModsList != null) localModsList.setPlaceholder(new Label("No hay mods instalados en esta instancia"));
        if (localShadersList != null) localShadersList.setPlaceholder(new Label("No hay shaders instalados en esta instancia"));
        if (apiModsList != null) apiModsList.setPlaceholder(new Label("Escribe arriba para buscar mods en Modrinth"));
        if (apiShadersList != null) apiShadersList.setPlaceholder(new Label("Escribe arriba para buscar shaders en Modrinth"));
        if (apiModpacksList != null) apiModpacksList.setPlaceholder(new Label("Cargando modpacks populares de Modrinth..."));
    }

    private void setupImportDropzone() {
        if (importDropzone == null) return;
        importDropzone.setOnDragOver(event -> {
            if (event.getDragboard().hasFiles()) {
                boolean supported = event.getDragboard().getFiles().stream().anyMatch(f -> {
                    String n = f.getName().toLowerCase();
                    return n.endsWith(".mrpack") || n.endsWith(".zip");
                });
                if (supported) {
                    event.acceptTransferModes(TransferMode.COPY);
                    if (!importDropzone.getStyleClass().contains("import-dropzone-active")) {
                        importDropzone.getStyleClass().add("import-dropzone-active");
                    }
                }
            }
            event.consume();
        });
        importDropzone.setOnDragExited(event -> {
            importDropzone.getStyleClass().remove("import-dropzone-active");
            event.consume();
        });
        importDropzone.setOnDragDropped(event -> {
            importDropzone.getStyleClass().remove("import-dropzone-active");
            boolean success = false;
            if (event.getDragboard().hasFiles()) {
                File chosen = event.getDragboard().getFiles().stream()
                    .filter(f -> {
                        String n = f.getName().toLowerCase();
                        return n.endsWith(".mrpack") || n.endsWith(".zip");
                    })
                    .findFirst().orElse(null);
                if (chosen != null) {
                    processImportModpackFile(chosen);
                    success = true;
                }
            }
            event.setDropCompleted(success);
            event.consume();
        });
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
        if (editInstIconPreview != null) {
            editInstIconPreview.setImage(com.lfz.services.InstanceIconService.resolveInstanceImage(inst));
        }
        editInstRam.getSelectionModel().select(inst.getRam());
        reloadLocalMods();
        reloadLocalShaders();
        editStatusLabel.setText("");
        apiModsList.getItems().clear();
        if (searchModField != null) searchModField.clear();
        if (apiShadersList != null) apiShadersList.getItems().clear();
        if (searchShaderField != null) searchShaderField.clear();
        if (shaderStatusLabel != null) shaderStatusLabel.setText("");
        
        showOverlayModal(editView, navEdit);
    }

    @FXML
    public void startMicrosoftLogin() {
        msLoginButton.setDisable(true);
        accountStatusLabel.setText("Iniciando login...");
        
        final Alert[] loginDialog = new Alert[1];
        
        activeLoginHandle = com.lfz.services.MicrosoftAuthService.loginWithDeviceCode(info -> {
            Platform.runLater(() -> {
                if (activeLoginHandle != null && activeLoginHandle.isCancelled()) return;

                // 1. Copiar al portapapeles automáticamente
                javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
                content.putString(info.code);
                javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);
                
                // 2. Abrir el navegador automáticamente
                openUrlInBrowser(info.url);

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
                openBrowserBtn.setOnAction(e -> openUrlInBrowser(info.url));
                
                VBox vbox = new VBox(15, titleLabel, descLabel, codeField, openBrowserBtn);
                vbox.setAlignment(Pos.CENTER);
                vbox.setStyle("-fx-padding: 30px 20px;");
                
                alert.getDialogPane().setContent(vbox);
                
                // Botón cancelar: detener polling inmediatamente
                Button cancelBtn = (Button) alert.getDialogPane().lookupButton(ButtonType.CANCEL);
                cancelBtn.setText("Cancelar Login");
                cancelBtn.setStyle("-fx-background-color: #ff4c4c; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand; -fx-background-radius: 5px;");
                Runnable cancelFlow = () -> {
                    if (activeLoginHandle != null) {
                        activeLoginHandle.cancel();
                    }
                    msLoginButton.setDisable(false);
                    if (currentSession == null) {
                        accountStatusLabel.setText("Offline");
                        accountStatusLabel.setStyle("-fx-text-fill: #a0a0b0;");
                    }
                };
                cancelBtn.setOnAction(ev -> {
                    cancelFlow.run();
                    alert.close();
                });
                alert.setOnHidden(ev -> {
                    if (currentSession == null && activeLoginHandle != null && !activeLoginHandle.isCancelled()) {
                        cancelFlow.run();
                    }
                });
                
                alert.show();
            });
        }, session -> {
            Platform.runLater(() -> {
                if (loginDialog[0] != null) loginDialog[0].close();
                if (session != null && session.uuid != null) {
                    com.lfz.services.InstanceDetailsService.invalidatePlayerSkinCache(session.uuid);
                }
                applyMicrosoftSession(session);
            });
        }, error -> {
            Platform.runLater(() -> {
                if (loginDialog[0] != null) loginDialog[0].close();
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

    private void applyMicrosoftSession(com.lfz.services.MicrosoftAuthService.MinecraftSession session) {
        currentSession = session;
        accountStatusLabel.setText("Microsoft: " + session.username);
        accountStatusLabel.setStyle("-fx-text-fill: #4CAF50; -fx-font-weight: bold; -fx-font-size: 11px;");
        usernameField.setText(session.username);
        usernameField.setEditable(false);
        msLoginButton.setText("Logout");
        msLoginButton.getStyleClass().removeAll("ms-login-btn", "ms-logout-btn");
        msLoginButton.getStyleClass().add("ms-logout-btn");
        msLoginButton.setStyle("");
        msLoginButton.setDisable(false);
        msLoginButton.setOnAction(e -> resetToOfflineSession());

        if (avatarCircle != null) {
            final long reqId = avatarRequestSeq.incrementAndGet();
            avatarCircle.setFill(Color.web("#2a2a36"));
            if (avatarInitialLabel != null) {
                String ch = (session.username != null && !session.username.isBlank())
                    ? session.username.substring(0, 1).toUpperCase()
                    : "L";
                avatarInitialLabel.setText(ch);
                avatarInitialLabel.setVisible(true);
            }
            com.lfz.services.InstanceDetailsService.loadPremiumAvatarAsync(session.uuid, avatarImg -> {
                if (reqId != avatarRequestSeq.get() || currentSession == null) return;
                if (avatarCircle != null && avatarImg != null) {
                    avatarCircle.setFill(new javafx.scene.paint.ImagePattern(avatarImg));
                    if (avatarInitialLabel != null) avatarInitialLabel.setVisible(false);
                }
            });
        }
        if (heroSkinImageView != null) {
            heroSkinImageView.setImage(null);
        }
        updateHeroSkinAndStatus(instanceComboBox.getValue());
        refreshOfflineSkinSettingsUi();
        loadHeroPlayerSkinBust();
    }

    private void resetToOfflineSession() {
        currentSession = null;
        avatarRequestSeq.incrementAndGet();
        com.lfz.services.MicrosoftAuthService.clearSavedSession();
        usernameField.setEditable(true);
        accountStatusLabel.setText("Offline");
        accountStatusLabel.setStyle("-fx-text-fill: #8c8c9c; -fx-font-size: 11px;");
        msLoginButton.setText("MS");
        msLoginButton.getStyleClass().removeAll("ms-login-btn", "ms-logout-btn");
        msLoginButton.getStyleClass().add("ms-login-btn");
        msLoginButton.setStyle("");
        msLoginButton.setOnAction(ev -> startMicrosoftLogin());
        if (heroSkinImageView != null) {
            heroSkinImageView.setImage(null);
        }
        updateHeroSkinAndStatus(instanceComboBox.getValue());
        refreshOfflineAvatarFallback();
        refreshOfflineSkinSettingsUi();
        loadHeroPlayerSkinBust();
    }

    @FXML
    public void cancelEdit() {
        hideAllOverlayModals();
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
    public void openSelectedInstanceFolder() {
        Instance inst = instanceComboBox.getValue();
        if (inst == null) return;
        File dir = FileManager.getInstanceDirectory(inst.getName());
        if (!dir.exists()) dir.mkdirs();
        openFileOrDirInDesktop(dir, editStatusLabel);
    }

    @FXML
    public void chooseCustomInstanceIcon() {
        Instance inst = instanceComboBox.getValue();
        if (inst == null) return;

        javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
        fc.setTitle("Elegir ícono de instancia");
        fc.getExtensionFilters().addAll(
            new javafx.stage.FileChooser.ExtensionFilter("Imágenes (*.png, *.jpg, *.jpeg)", "*.png", "*.jpg", "*.jpeg")
        );
        File downloads = new File(System.getProperty("user.home"), "Downloads");
        if (downloads.exists() && downloads.isDirectory()) {
            fc.setInitialDirectory(downloads);
        }
        File chosen = fc.showOpenDialog(mainView.getScene().getWindow());
        if (chosen == null) return;

        String savedPath = com.lfz.services.InstanceIconService.saveIconFromFile(inst.getName(), chosen);
        if (savedPath != null) {
            inst.setIconPath(savedPath);
            InstanceStore.saveInstances(instances);
            if (editInstIconPreview != null) {
                editInstIconPreview.setImage(com.lfz.services.InstanceIconService.resolveInstanceImage(inst));
            }
            updateSelectedInstanceCard(inst);
            instanceComboBox.setButtonCell(createInstanceComboCell(true));
            if (editStatusLabel != null) {
                editStatusLabel.setText("Ícono actualizado.");
            }
        } else if (editStatusLabel != null) {
            editStatusLabel.setText("No se pudo guardar la imagen elegida.");
        }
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
                java.io.File instanceDir = FileManager.getInstanceDirectory(inst.getName());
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
        showOverlayModal(createView, navCreate);
    }
    
    @FXML
    public void cancelCreate() {
        hideAllOverlayModals();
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
        } else {
            name = name.trim();
        }

        String candidateFolder = FileManager.sanitizeInstanceName(name);
        for (Instance existing : instances) {
            if (existing.getName().equalsIgnoreCase(name) ||
                    FileManager.sanitizeInstanceName(existing.getName()).equalsIgnoreCase(candidateFolder)) {
                Alert dupAlert = new Alert(Alert.AlertType.WARNING);
                dupAlert.setTitle("Nombre duplicado");
                dupAlert.setHeaderText("Ya existe una instancia compatible con ese nombre");
                dupAlert.setContentText("Elige un nombre distinto para evitar sobrescribir los archivos de \"" + existing.getName() + "\".");
                styleAlert(dupAlert);
                dupAlert.showAndWait();
                return;
            }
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
                String msg = (e instanceof IllegalArgumentException) ? e.getMessage() : "Error API: " + e.getMessage();
                Platform.runLater(() -> editStatusLabel.setText(msg));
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
        setPlayButtonDisabled(true);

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
                        } else {
                            setPlayButtonDisabled(false);
                        }
                    } else {
                        // Sin errores, proceder con el lanzamiento normal
                        launchAfterDependencyCheck(inst, finalUsername, gameDir);
                    }
                });
            }, "fabric-dep-check").start();
            return; // El hilo callback continuará el flujo
        }

        // Para otros cargadores, lanzar directamente
        launchAfterDependencyCheck(inst, finalUsername, gameDir);
    }

    private void setPlayButtonDisabled(boolean disabled) {
        if (playButton != null) {
            playButton.setDisable(disabled);
        } else if (playButtonLabel != null && playButtonLabel.getParent() != null && playButtonLabel.getParent().getParent() != null) {
            playButtonLabel.getParent().getParent().setDisable(disabled);
        }
    }

    private void launchAfterDependencyCheck(com.lfz.models.Instance inst, String finalUsername, File gameDir) {
        // Evitar que el usuario pulse jugar múltiples veces durante la descarga
        setPlayButtonDisabled(true);
        if (playButtonLabel != null) {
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
                        }
                        setPlayButtonDisabled(false);
                    });
                }).start();
            });
        }, err -> {
            Platform.runLater(() -> {
                System.err.println("Error descargando Java: " + err.getMessage());
                if (playButtonLabel != null) {
                    playButtonLabel.setText("ERROR JAVA");
                    playButtonLabel.setStyle("-fx-text-fill: #ffaa00; -fx-font-size: 16px; -fx-font-weight: bold;");
                }
                setPlayButtonDisabled(false);
            });
        });
    }

    // ─── Settings Panel ───────────────────────────────────────────────────────

    public void openSettings() {
        refreshOfflineSkinSettingsUi();
        showOverlayModal(settingsView, navHome);
    }

    private void refreshOfflineAvatarFallback() {
        if (avatarCircle == null || currentSession != null) return;
        String savedAvatar = prefs.get("avatarPath", null);
        if (savedAvatar != null) {
            File f = new File(savedAvatar);
            if (f.exists()) {
                avatarCircle.setFill(new javafx.scene.paint.ImagePattern(new Image(f.toURI().toString())));
                if (avatarInitialLabel != null) avatarInitialLabel.setVisible(false);
                return;
            }
        }

        if (com.lfz.services.AuthlibInjectorService.hasCustomLocalSkin()) {
            Image head = com.lfz.services.MinecraftSkinRenderer.renderHeadAvatarFx(
                com.lfz.services.AuthlibInjectorService.getSavedSkinFile(), 64);
            if (head != null) {
                avatarCircle.setFill(new javafx.scene.paint.ImagePattern(head));
                if (avatarInitialLabel != null) avatarInitialLabel.setVisible(false);
                return;
            }
        }
        avatarCircle.setFill(Color.web("#2a2a36"));
        if (avatarInitialLabel != null) avatarInitialLabel.setVisible(true);
    }

    private void refreshOfflineSkinSettingsUi() {
        boolean hasSkin = com.lfz.services.AuthlibInjectorService.hasCustomLocalSkin();
        boolean slim = com.lfz.services.AuthlibInjectorService.isSlimModel();
        if (slimSkinCheckBox != null) slimSkinCheckBox.setSelected(slim);
        if (resetOfflineSkinButton != null) {
            resetOfflineSkinButton.setVisible(hasSkin);
            resetOfflineSkinButton.setManaged(hasSkin);
        }
        if (settingsSkinStatusLabel != null) {
            if (currentSession != null) {
                settingsSkinStatusLabel.setText("Sesión Microsoft activa: el juego usa tu skin oficial.");
            } else if (hasSkin) {
                settingsSkinStatusLabel.setText("Skin personalizada activa (" + (slim ? "Slim / Alex" : "Clásico / Steve") + ")");
            } else {
                settingsSkinStatusLabel.setText("Sin skin local (usa predeterminada en el juego)");
            }
        }
        if (settingsSkinPreview != null) {
            if (hasSkin) {
                settingsSkinPreview.setImage(com.lfz.services.MinecraftSkinRenderer.renderHeadAvatarFx(
                    com.lfz.services.AuthlibInjectorService.getSavedSkinFile(), 80));
            } else {
                settingsSkinPreview.setImage(null);
            }
        }
    }

    @FXML
    public void chooseCustomOfflineSkin() {
        javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
        fc.setTitle("Seleccionar skin de Minecraft (.png 64x64 o 64x32)");
        fc.getExtensionFilters().addAll(
            new javafx.stage.FileChooser.ExtensionFilter("Skins PNG (*.png)", "*.png")
        );
        File downloads = new File(System.getProperty("user.home"), "Downloads");
        if (downloads.exists() && downloads.isDirectory()) fc.setInitialDirectory(downloads);

        File chosen = fc.showOpenDialog(mainView.getScene().getWindow());
        if (chosen == null) return;

        try {
            com.lfz.services.AuthlibInjectorService.saveCustomSkin(chosen);
            com.lfz.services.InstanceDetailsService.invalidateLocalSkinCache();
            refreshOfflineSkinSettingsUi();
            refreshOfflineAvatarFallback();
            loadHeroPlayerSkinBust();
        } catch (Exception ex) {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle("Skin no válida");
            alert.setHeaderText("No se pudo cargar la skin");
            alert.setContentText(ex.getMessage());
            styleAlert(alert);
            alert.showAndWait();
        }
    }

    @FXML
    public void clearCustomOfflineSkin() {
        com.lfz.services.AuthlibInjectorService.clearCustomSkin();
        com.lfz.services.InstanceDetailsService.invalidateLocalSkinCache();
        refreshOfflineSkinSettingsUi();
        refreshOfflineAvatarFallback();
        loadHeroPlayerSkinBust();
    }

    @FXML
    public void onSlimSkinChanged() {
        if (slimSkinCheckBox == null) return;
        com.lfz.services.AuthlibInjectorService.setSlimModel(slimSkinCheckBox.isSelected());
        com.lfz.services.InstanceDetailsService.invalidateLocalSkinCache();
        refreshOfflineSkinSettingsUi();
        loadHeroPlayerSkinBust();
    }

    @FXML
    public void closeSettings() {
        hideAllOverlayModals();
    }

    @FXML
    public void showModpackModal() {
        showOverlayModal(modpackView, navModpack);
        if (apiModpacksList != null && apiModpacksList.getItems().isEmpty()) {
            searchModpacksApi();
        }
    }

    @FXML
    public void closeModpackModal() {
        hideAllOverlayModals();
    }

    @FXML
    public void showImportModpackModal() {
        if (importModpackView == null) return;
        selectedImportFile = null;
        if (importFileLabel != null) {
            importFileLabel.setText("Arrastra un .mrpack o .zip aquí, o haz clic en Examinar");
            importFileLabel.setStyle("-fx-text-fill: #808090; -fx-font-size: 11.5px;");
        }
        if (importDetectedInfoLabel != null) {
            importDetectedInfoLabel.setText("");
            importDetectedInfoLabel.setVisible(false);
            importDetectedInfoLabel.setManaged(false);
        }
        if (importInstanceNameField != null) importInstanceNameField.clear();
        if (importProgressLabel != null) importProgressLabel.setText("");
        if (importProgressBox != null) {
            importProgressBox.setVisible(false);
            importProgressBox.setManaged(false);
        }
        if (importProgressBar != null) {
            importProgressBar.setVisible(false);
            importProgressBar.setManaged(false);
            importProgressBar.setProgress(0);
        }
        setImportBusyState(false);
        if (importConfirmButton != null) importConfirmButton.setDisable(true);

        showOverlayModal(importModpackView, navImportModpack);
    }

    @FXML
    public void closeImportModpackModal() {
        hideAllOverlayModals();
    }

    private void setImportBusyState(boolean busy) {
        if (importConfirmButton != null) importConfirmButton.setDisable(busy || selectedImportFile == null);
        if (importCancelButton != null) importCancelButton.setDisable(busy);
        if (importCloseButton != null) importCloseButton.setDisable(busy);
        if (importChooseFileButton != null) importChooseFileButton.setDisable(busy);
    }

    @FXML
    public void handleImportDropzoneClick(javafx.scene.input.MouseEvent event) {
        if (importChooseFileButton != null && importChooseFileButton.isDisabled()) return;
        Object target = event.getTarget();
        if (target instanceof Node node) {
            Node curr = node;
            while (curr != null) {
                if (curr == importChooseFileButton) {
                    return;
                }
                curr = curr.getParent();
            }
        }
        chooseImportModpackFile();
    }

    @FXML
    public void chooseImportModpackFile() {
        javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
        fc.setTitle("Seleccionar Modpack (.mrpack o .zip)");
        fc.getExtensionFilters().addAll(
            new javafx.stage.FileChooser.ExtensionFilter("Modpacks (*.mrpack, *.zip)", "*.mrpack", "*.zip")
        );
        File downloads = new File(System.getProperty("user.home"), "Downloads");
        if (downloads.exists() && downloads.isDirectory()) {
            fc.setInitialDirectory(downloads);
        }
        File chosen = fc.showOpenDialog(mainView.getScene().getWindow());
        if (chosen != null) {
            processImportModpackFile(chosen);
        }
    }

    private void processImportModpackFile(File chosen) {
        ModpackManagerService.ModpackInspectResult info = ModpackManagerService.inspectModpackArchive(chosen);
        if (importFileLabel != null) {
            importFileLabel.setText(chosen.getName());
            importFileLabel.setStyle("-fx-text-fill: white; -fx-font-size: 12px; -fx-font-weight: bold;");
        }

        if (info.errorMessage != null) {
            selectedImportFile = null;
            if (importDetectedInfoLabel != null) {
                importDetectedInfoLabel.setText("\u2716 " + info.errorMessage);
                importDetectedInfoLabel.setStyle("-fx-text-fill: #ff5b6a; -fx-font-size: 12px;");
                importDetectedInfoLabel.setVisible(true);
                importDetectedInfoLabel.setManaged(true);
            }
            if (importConfirmButton != null) importConfirmButton.setDisable(true);
            return;
        }

        selectedImportFile = chosen;
        if (importInstanceNameField != null && info.suggestedName != null) {
            importInstanceNameField.setText(info.suggestedName);
        }
        if (importDetectedInfoLabel != null) {
            String formatLabel = info.format == ModpackManagerService.ModpackFormat.MRPACK ? "Modrinth (.mrpack)"
                : (info.format == ModpackManagerService.ModpackFormat.PRISM_MMC ? "Prism / MultiMC (.zip)" : "CurseForge (.zip)");
            String filesInfo = info.fileCount > 0 ? (", " + info.fileCount + " archivos") : "";
            importDetectedInfoLabel.setText(formatLabel + " detectado: Minecraft " + info.mcVersion + ", " + info.loader + filesInfo);
            importDetectedInfoLabel.setStyle("-fx-text-fill: #4CAF50; -fx-font-size: 12px; -fx-font-weight: bold;");
            importDetectedInfoLabel.setVisible(true);
            importDetectedInfoLabel.setManaged(true);
        }
        if (importProgressLabel != null) importProgressLabel.setText("");
        if (importConfirmButton != null) importConfirmButton.setDisable(false);
    }

    @FXML
    public void confirmImportModpack() {
        if (selectedImportFile == null) return;
        String instName = importInstanceNameField != null ? importInstanceNameField.getText().trim() : "";
        if (instName.isEmpty()) {
            if (importProgressLabel != null) {
                importProgressLabel.setText("Escribe un nombre para la instancia.");
                importProgressLabel.setStyle("-fx-text-fill: #ffaa33; -fx-font-weight: bold; -fx-font-size: 12px;");
            }
            return;
        }

        String candidateFolder = FileManager.sanitizeInstanceName(instName);
        for (Instance existing : instances) {
            if (existing.getName().equalsIgnoreCase(instName) ||
                    FileManager.sanitizeInstanceName(existing.getName()).equalsIgnoreCase(candidateFolder)) {
                if (importProgressLabel != null) {
                    importProgressLabel.setText("Ya existe una instancia llamada \"" + existing.getName() + "\". Elige otro nombre.");
                    importProgressLabel.setStyle("-fx-text-fill: #ff5b6a; -fx-font-weight: bold; -fx-font-size: 12px;");
                }
                return;
            }
        }

        String ram = importRamCombo != null && importRamCombo.getValue() != null ? importRamCombo.getValue() : "4G";

        setImportBusyState(true);
        if (importProgressBox != null) {
            importProgressBox.setVisible(true);
            importProgressBox.setManaged(true);
        }
        if (importProgressBar != null) {
            importProgressBar.setVisible(true);
            importProgressBar.setManaged(true);
            importProgressBar.setProgress(-1);
        }
        if (importProgressLabel != null) {
            importProgressLabel.setStyle("-fx-text-fill: #4CAF50; -fx-font-weight: bold; -fx-font-size: 12px;");
            importProgressLabel.setText("Iniciando importación...");
        }

        ModpackManagerService.importModpackFile(selectedImportFile, instName, ram,
            msg -> Platform.runLater(() -> {
                if (importProgressLabel != null) importProgressLabel.setText(msg);
            }),
            val -> Platform.runLater(() -> {
                if (importProgressBar != null && val != null) importProgressBar.setProgress(val);
            }),
            safeName -> Platform.runLater(() -> {
                if (importProgressBox != null) {
                    importProgressBox.setVisible(false);
                    importProgressBox.setManaged(false);
                }
                if (importProgressBar != null) {
                    importProgressBar.setVisible(false);
                    importProgressBar.setManaged(false);
                }
                setImportBusyState(false);
                closeImportModpackModal();
                prefs.put("lastInstance", safeName);
                loadInstances();
            }),
            err -> Platform.runLater(() -> {
                if (importProgressBox != null) {
                    importProgressBox.setVisible(false);
                    importProgressBox.setManaged(false);
                }
                if (importProgressBar != null) {
                    importProgressBar.setVisible(false);
                    importProgressBar.setManaged(false);
                }
                if (importProgressLabel != null) {
                    importProgressLabel.setStyle("-fx-text-fill: #ff5b6a; -fx-font-weight: bold; -fx-font-size: 12px;");
                    importProgressLabel.setText("Error: " + err.getMessage());
                }
                setImportBusyState(false);
            })
        );
    }

    @FXML
    public void searchModpacksApi() {
        String query = searchModpackField != null && searchModpackField.getText() != null
                ? searchModpackField.getText().trim() : "";
        String version = searchModpackVersion != null ? searchModpackVersion.getValue() : null;

        modpackVersionsRequestSeq.incrementAndGet();
        if (modpackVersionCombo != null) {
            modpackVersionCombo.getItems().clear();
            modpackVersionCombo.setValue(null);
            modpackVersionCombo.setPromptText("Selecciona un modpack de la lista");
            modpackVersionCombo.setDisable(true);
        }
        if (installModpackButton != null) {
            installModpackButton.setDisable(true);
        }

        if (modpackProgressLabel != null) {
            modpackProgressLabel.setText(query.isEmpty() ? "Cargando populares..." : "Buscando...");
        }
        new Thread(() -> {
            try {
                List<ModpackResult> results = ModpackManagerService.searchModpacks(query, version);
                Platform.runLater(() -> {
                    apiModpacksList.getItems().setAll(results);
                    if (results.isEmpty()) {
                        modpackProgressLabel.setText("No se encontraron modpacks.");
                    } else if (query.isEmpty()) {
                        modpackProgressLabel.setText("Mostrando " + results.size() + " modpacks populares.");
                    } else {
                        modpackProgressLabel.setText(results.size() + " modpacks encontrados.");
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> modpackProgressLabel.setText("Error en la búsqueda."));
            }
        }).start();
    }

    private void loadSelectedModpackVersions(ModpackResult selected) {
        long seq = modpackVersionsRequestSeq.incrementAndGet();
        if (modpackVersionCombo == null) return;

        modpackVersionCombo.getItems().clear();
        modpackVersionCombo.setValue(null);

        if (selected == null) {
            modpackVersionCombo.setPromptText("Selecciona un modpack de la lista");
            modpackVersionCombo.setDisable(true);
            if (installModpackButton != null) installModpackButton.setDisable(true);
            return;
        }

        String gameVersion = searchModpackVersion != null ? searchModpackVersion.getValue() : null;
        modpackVersionCombo.setPromptText("Cargando versiones de " + selected.name + "...");
        modpackVersionCombo.setDisable(true);
        if (installModpackButton != null) installModpackButton.setDisable(true);

        new Thread(() -> {
            try {
                List<ModpackManagerService.ModpackVersionOption> versions =
                    ModpackManagerService.fetchModpackVersions(selected.id, gameVersion);
                Platform.runLater(() -> {
                    ModpackResult current = apiModpacksList != null
                        ? apiModpacksList.getSelectionModel().getSelectedItem() : null;
                    if (modpackVersionsRequestSeq.get() != seq || current == null || !selected.id.equals(current.id)) {
                        return;
                    }
                    modpackVersionCombo.getItems().setAll(versions);
                    if (versions.isEmpty()) {
                        modpackVersionCombo.setPromptText("Sin versiones compatibles para "
                            + (gameVersion != null ? gameVersion : "esta selección"));
                        modpackVersionCombo.setDisable(true);
                        if (installModpackButton != null) installModpackButton.setDisable(true);
                    } else {
                        // Seleccionar por defecto la última versión publicada para la versión elegida
                        modpackVersionCombo.getSelectionModel().selectFirst();
                        modpackVersionCombo.setDisable(false);
                        if (installModpackButton != null) installModpackButton.setDisable(false);
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    if (modpackVersionsRequestSeq.get() != seq) return;
                    modpackVersionCombo.setPromptText("Error cargando versiones");
                    modpackVersionCombo.setDisable(true);
                    if (installModpackButton != null) installModpackButton.setDisable(false);
                });
            }
        }, "modpack-versions-fetch").start();
    }

    @FXML
    public void installSelectedModpack() {
        ModpackResult selected = apiModpacksList.getSelectionModel().getSelectedItem();
        if (selected == null) return;

        ModpackManagerService.ModpackVersionOption chosenVersion =
            modpackVersionCombo != null ? modpackVersionCombo.getValue() : null;

        installModpackButton.setDisable(true);
        if (modpackVersionCombo != null) modpackVersionCombo.setDisable(true);
        modpackProgressBar.setVisible(true);
        modpackProgressBar.setManaged(true);
        modpackProgressBar.setProgress(-1); // Indeterminate initially
        
        String version = searchModpackVersion != null ? searchModpackVersion.getValue() : null;

        java.util.function.Consumer<String> onProg = (progressMsg) -> Platform.runLater(() -> {
            modpackProgressLabel.setText(progressMsg);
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
        });
        java.util.function.Consumer<String> onDone = (safeName) -> Platform.runLater(() -> {
            installModpackButton.setDisable(false);
            if (modpackVersionCombo != null && !modpackVersionCombo.getItems().isEmpty()) {
                modpackVersionCombo.setDisable(false);
            }
            modpackProgressBar.setVisible(false);
            modpackProgressBar.setManaged(false);
            closeModpackModal();
            prefs.put("lastInstance", safeName);
            loadInstances(); // Reload instances combo box
        });
        java.util.function.Consumer<Exception> onErr = (e) -> Platform.runLater(() -> {
            modpackProgressLabel.setText("Error: " + e.getMessage());
            installModpackButton.setDisable(false);
            if (modpackVersionCombo != null && !modpackVersionCombo.getItems().isEmpty()) {
                modpackVersionCombo.setDisable(false);
            }
            modpackProgressBar.setVisible(false);
            modpackProgressBar.setManaged(false);
        });

        if (chosenVersion != null) {
            ModpackManagerService.installModpackVersion(selected.id, selected.name, chosenVersion, selected.iconUrl,
                onProg, onDone, onErr);
        } else {
            ModpackManagerService.installModpack(selected.id, selected.name, version, selected.iconUrl,
                onProg, onDone, onErr);
        }
    }

    public void onDedicatedGpuChanged() {
        if (dedicatedGpuCheckBox != null) {
            com.lfz.services.LauncherSettings.setUseDedicatedGpu(dedicatedGpuCheckBox.isSelected());
        }
    }

    private void setupBackgroundSelector() {
        if (backgroundComboBox != null) {
            backgroundComboBox.getItems().setAll(
                new BackgroundOption("default", "Por defecto (Aldea)"),
                new BackgroundOption("nether", "Bosque Carmesí (Nether)"),
                new BackgroundOption("end", "Noche del End"),
                new BackgroundOption("snow", "Cumbres Nevadas"),
                new BackgroundOption("custom", "Personalizado")
            );
            backgroundComboBox.valueProperty().addListener((obs, oldOpt, newOpt) -> {
                if (updatingBackgroundCombo || newOpt == null) return;
                if ("custom".equals(newOpt.id)) {
                    File customFile = getCustomBackgroundFile();
                    if (!customFile.exists()) {
                        chooseCustomBackground();
                        return;
                    }
                }
                applyBackgroundPreset(newOpt.id);
            });
        }
        String savedBg = prefs.get("backgroundPreset", "default");
        applyBackgroundPreset(savedBg);
    }

    private File getCustomBackgroundFile() {
        String customPath = prefs.get("customBackgroundPath", null);
        if (customPath != null && !customPath.isBlank()) {
            File f = new File(customPath);
            if (f.exists()) return f;
        }
        return new File(FileManager.getGameDirectory(), "custom_bg.png");
    }

    private void selectBackgroundComboById(String id) {
        if (backgroundComboBox == null) return;
        updatingBackgroundCombo = true;
        try {
            for (BackgroundOption opt : backgroundComboBox.getItems()) {
                if (opt.id.equals(id)) {
                    backgroundComboBox.getSelectionModel().select(opt);
                    break;
                }
            }
        } finally {
            updatingBackgroundCombo = false;
        }
    }

    public boolean applyBackgroundPreset(String presetId) {
        String targetId = (presetId == null || presetId.isBlank()) ? "default" : presetId;
        Image bgImage = null;

        if ("custom".equals(targetId)) {
            File customFile = getCustomBackgroundFile();
            if (customFile.exists()) {
                try (InputStream is = Files.newInputStream(customFile.toPath())) {
                    Image candidate = new Image(is);
                    if (!candidate.isError() && candidate.getWidth() > 0) {
                        bgImage = candidate;
                    }
                } catch (Exception e) {
                    System.err.println("Error cargando fondo personalizado: " + e.getMessage());
                }
            }
            if (bgImage == null) {
                targetId = "default";
            }
        }

        if (bgImage == null) {
            String resPath = switch (targetId) {
                case "nether" -> "images/bg_nether.jpg";
                case "end" -> "images/bg_end.jpg";
                case "snow" -> "images/bg_snow.jpg";
                default -> {
                    targetId = "default";
                    yield "images/bg.png";
                }
            };
            try (InputStream is = getClass().getResourceAsStream(resPath)) {
                if (is != null) {
                    bgImage = new Image(is);
                }
            } catch (Exception e) {
                System.err.println("Error cargando fondo integrado " + resPath + ": " + e.getMessage());
            }
        }

        if (bgImage != null && rootPane != null) {
            BackgroundSize bgSize = new BackgroundSize(1.0, 1.0, true, true, false, true);
            javafx.scene.layout.BackgroundFill darkFill = new javafx.scene.layout.BackgroundFill(
                Color.web("#080810"), javafx.scene.layout.CornerRadii.EMPTY, javafx.geometry.Insets.EMPTY);
            rootPane.setBackground(new Background(
                java.util.List.of(darkFill),
                java.util.List.of(new BackgroundImage(
                    bgImage,
                    BackgroundRepeat.NO_REPEAT,
                    BackgroundRepeat.NO_REPEAT,
                    BackgroundPosition.CENTER,
                    bgSize
                ))
            ));
        }

        lastAppliedBackgroundId = targetId;
        prefs.put("backgroundPreset", targetId);
        selectBackgroundComboById(targetId);
        return bgImage != null;
    }

    @FXML
    public void chooseCustomBackground() {
        javafx.stage.FileChooser fileChooser = new javafx.stage.FileChooser();
        fileChooser.setTitle("Seleccionar Fondo del Launcher");
        fileChooser.getExtensionFilters().addAll(
            new javafx.stage.FileChooser.ExtensionFilter("Imágenes", "*.png", "*.jpg", "*.jpeg", "*.webp", "*.gif")
        );
        File downloads = new File(System.getProperty("user.home"), "Downloads");
        if (downloads.exists() && downloads.isDirectory()) {
            fileChooser.setInitialDirectory(downloads);
        }

        javafx.stage.Window owner = rootPane != null && rootPane.getScene() != null
            ? rootPane.getScene().getWindow()
            : mainView.getScene().getWindow();
        File selectedFile = fileChooser.showOpenDialog(owner);
        if (selectedFile == null) {
            selectBackgroundComboById(lastAppliedBackgroundId);
            return;
        }

        File outputBg = new File(FileManager.getGameDirectory(), "custom_bg.png");
        com.lfz.ui.ImageCropperDialog cropper = new com.lfz.ui.ImageCropperDialog();
        File cropped = cropper.showAndCropRectangle(owner, selectedFile, outputBg, 1280, 750);
        if (cropped != null && cropped.exists()) {
            prefs.put("customBackgroundPath", cropped.getAbsolutePath());
            applyBackgroundPreset("custom");
        } else {
            selectBackgroundComboById(lastAppliedBackgroundId);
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
        styleAlert(alert);
        if (alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            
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
                    File appDataDir = FileManager.getGameDirectory();
                    Platform.runLater(() -> statusLabel.setText("Cerrando instancias del launcher..."));
                    com.lfz.services.UninstallerService.stopLauncherMinecraftProcesses(appDataDir);

                    com.lfz.services.UninstallerService.deleteLauncherData(appDataDir, (msg, prog) ->
                        Platform.runLater(() -> {
                            statusLabel.setText(msg);
                            progressBar.setProgress(prog);
                        })
                    );
                    com.lfz.services.UninstallerService.clearPreferences();

                    boolean isWin = System.getProperty("os.name", "").toLowerCase().contains("win");
                    if (!isWin) {
                        Platform.runLater(() -> {
                            statusLabel.setText("¡Datos locales eliminados!");
                            progressBar.setProgress(1.0);
                            Alert infoAlert = new Alert(Alert.AlertType.INFORMATION,
                                com.lfz.services.UninstallerService.getLinuxUninstallHint());
                            styleAlert(infoAlert);
                            infoAlert.showAndWait();
                            progressStage.close();
                        });
                        return;
                    }

                    Platform.runLater(() -> {
                        statusLabel.setText("¡Borrado completo! Iniciando desinstalador de Windows...");
                        progressBar.setProgress(1.0);
                    });

                    Thread.sleep(600);
                    boolean launched = com.lfz.services.UninstallerService.launchWindowsUninstaller();
                    if (!launched) {
                        Platform.runLater(() -> {
                            Alert infoAlert = new Alert(Alert.AlertType.INFORMATION,
                                "Se borraron los datos locales (.lfzlauncher). Si ejecutaste el launcher portátil o sin instalador, ya puedes borrar el acceso directo manualmente.");
                            styleAlert(infoAlert);
                            infoAlert.showAndWait();
                            progressStage.close();
                        });
                        return;
                    }
                    com.lfz.services.DiscordRPCService.shutdown();
                    System.exit(0);
                    
                } catch (Exception e) {
                    e.printStackTrace();
                    Platform.runLater(() -> {
                        statusLabel.setText("Error al borrar algunos archivos.");
                        Alert errorAlert = new Alert(Alert.AlertType.ERROR, "Error: " + e.getMessage());
                        styleAlert(errorAlert);
                        errorAlert.show();
                    });
                }
            }, "launcher-uninstall").start();
        }
    }

    @FXML
    public void openUpdateLink() {
        String targetUrl = updateDownloadUrl != null ? updateDownloadUrl : "https://lfz-launcher.online/";
        openUrlInBrowser(targetUrl);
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

    @FXML
    public void toggleSelectedShader() {
        if (localShadersList == null) return;
        LocalShader selected = localShadersList.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        ShaderManagerService.toggleShader(selected);
        reloadLocalShaders();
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

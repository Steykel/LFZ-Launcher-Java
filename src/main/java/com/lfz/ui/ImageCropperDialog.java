package com.lfz.ui;

import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import javafx.scene.transform.Transform;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;

public class ImageCropperDialog {

    private double dragStartX, dragStartY;
    private double imgStartX, imgStartY;

    public File showAndCrop(Window owner, File originalImageFile, File outputFile) {
        return openCropDialog(owner, originalImageFile, outputFile, true, 250, 250, 250, 250,
            "Centrar Avatar", "Guardar Recorte");
    }

    public File showAndCropRectangle(Window owner, File originalImageFile, File outputFile, int outWidth, int outHeight) {
        double aspect = (double) outWidth / Math.max(1, outHeight);
        double viewWidth = 512;
        double viewHeight = Math.round(viewWidth / aspect);
        return openCropDialog(owner, originalImageFile, outputFile, false, viewWidth, viewHeight, outWidth, outHeight,
            "Centrar Fondo del Launcher", "Guardar Fondo");
    }

    private File openCropDialog(Window owner, File originalImageFile, File outputFile, boolean circular,
                                double viewWidth, double viewHeight, int saveWidth, int saveHeight,
                                String windowTitle, String saveButtonText) {
        Image originalImage;
        try (InputStream is = Files.newInputStream(originalImageFile.toPath())) {
            originalImage = new Image(is);
        } catch (IOException ex) {
            originalImage = null;
        }

        if (originalImage == null || originalImage.isError() || originalImage.getWidth() <= 0) {
            javafx.scene.control.Alert alert = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.ERROR);
            alert.setTitle("Imagen no válida");
            alert.setHeaderText("No se pudo cargar la imagen seleccionada");
            alert.setContentText("Prueba con un archivo PNG, JPG o GIF válido.");
            alert.showAndWait();
            return null;
        }

        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.setTitle(windowTitle);
        stage.setResizable(false);

        ImageView imageView = new ImageView(originalImage);

        Pane cropViewport = new Pane(imageView);
        cropViewport.setMinSize(viewWidth, viewHeight);
        cropViewport.setMaxSize(viewWidth, viewHeight);
        cropViewport.setPrefSize(viewWidth, viewHeight);

        if (circular) {
            double r = viewWidth / 2.0;
            cropViewport.setClip(new Circle(r, r, r));
        } else {
            cropViewport.setClip(new Rectangle(viewWidth, viewHeight));
        }

        // Escalar inicialmente para cubrir por completo el área de recorte y centrar
        double initScale = Math.max(viewWidth / originalImage.getWidth(), viewHeight / originalImage.getHeight());
        imageView.setFitWidth(originalImage.getWidth() * initScale);
        imageView.setFitHeight(originalImage.getHeight() * initScale);
        imageView.setPreserveRatio(true);
        imageView.setTranslateX((viewWidth - imageView.getFitWidth()) / 2.0);
        imageView.setTranslateY((viewHeight - imageView.getFitHeight()) / 2.0);

        cropViewport.setOnMousePressed(e -> {
            dragStartX = e.getSceneX();
            dragStartY = e.getSceneY();
            imgStartX = imageView.getTranslateX();
            imgStartY = imageView.getTranslateY();
            cropViewport.setCursor(javafx.scene.Cursor.CLOSED_HAND);
        });

        cropViewport.setOnMouseDragged(e -> {
            double deltaX = e.getSceneX() - dragStartX;
            double deltaY = e.getSceneY() - dragStartY;
            imageView.setTranslateX(imgStartX + deltaX);
            imageView.setTranslateY(imgStartY + deltaY);
            enforceBounds(imageView, viewWidth, viewHeight);
        });

        cropViewport.setOnMouseReleased(e -> cropViewport.setCursor(javafx.scene.Cursor.OPEN_HAND));

        cropViewport.setOnScroll(e -> {
            double delta = e.getDeltaY();
            double scale = imageView.getScaleX();
            scale = delta > 0 ? scale * 1.1 : scale / 1.1;

            double minScaleX = viewWidth / imageView.getFitWidth();
            double minScaleY = viewHeight / imageView.getFitHeight();
            double minScale = Math.max(minScaleX, minScaleY);

            if (scale < minScale) scale = minScale;
            if (scale > 5.0) scale = 5.0;

            imageView.setScaleX(scale);
            imageView.setScaleY(scale);
            enforceBounds(imageView, viewWidth, viewHeight);
        });

        Shape border;
        if (circular) {
            double r = viewWidth / 2.0;
            border = new Circle(r, r, r);
        } else {
            border = new Rectangle(viewWidth, viewHeight);
        }
        border.setFill(Color.TRANSPARENT);
        border.setStroke(Color.WHITE);
        border.setStrokeWidth(2);
        border.setMouseTransparent(true);

        StackPane cropperStack = new StackPane(cropViewport, border);
        cropperStack.setMaxSize(viewWidth, viewHeight);

        Button btnSave = new Button(saveButtonText);
        btnSave.setStyle("-fx-background-color: #ff5b6a; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 20; -fx-cursor: hand;");

        Button btnCancel = new Button("Cancelar");
        btnCancel.setStyle("-fx-background-color: #333333; -fx-text-fill: white; -fx-padding: 8 20; -fx-cursor: hand;");

        final File[] result = new File[1];

        btnSave.setOnAction(e -> {
            javafx.scene.SnapshotParameters params = new javafx.scene.SnapshotParameters();
            params.setFill(circular ? Color.TRANSPARENT : Color.BLACK);
            if (saveWidth != (int) viewWidth || saveHeight != (int) viewHeight) {
                params.setTransform(Transform.scale(saveWidth / viewWidth, saveHeight / viewHeight));
            }
            WritableImage snapshot = new WritableImage(saveWidth, saveHeight);
            cropViewport.snapshot(params, snapshot);

            try {
                if (outputFile.getParentFile() != null) {
                    outputFile.getParentFile().mkdirs();
                }
                ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", outputFile);
                result[0] = outputFile;
            } catch (IOException ex) {
                ex.printStackTrace();
            }
            stage.close();
        });

        btnCancel.setOnAction(e -> stage.close());

        HBox buttonBox = new HBox(15, btnCancel, btnSave);
        buttonBox.setAlignment(Pos.CENTER);
        buttonBox.setPadding(new javafx.geometry.Insets(15));

        VBox root = new VBox(18);
        root.setStyle("-fx-background-color: #1a1a24; -fx-padding: 25;");
        root.setAlignment(Pos.CENTER);

        Label title = new Label("Arrastra para centrar. Rueda para zoom.");
        title.setStyle("-fx-text-fill: #cccccc; -fx-font-size: 15px; -fx-font-weight: bold;");

        root.getChildren().addAll(title, cropperStack, buttonBox);

        double sceneW = Math.max(400, viewWidth + 90);
        double sceneH = Math.max(450, viewHeight + 170);
        Scene scene = new Scene(root, sceneW, sceneH);
        cropViewport.setCursor(javafx.scene.Cursor.OPEN_HAND);

        stage.setScene(scene);
        stage.showAndWait();

        return result[0];
    }

    private void enforceBounds(ImageView imageView, double viewWidth, double viewHeight) {
        javafx.geometry.Bounds bounds = imageView.getBoundsInParent();

        if (bounds.getMinX() > 0) {
            imageView.setTranslateX(imageView.getTranslateX() - bounds.getMinX());
        }
        if (bounds.getMinY() > 0) {
            imageView.setTranslateY(imageView.getTranslateY() - bounds.getMinY());
        }
        if (bounds.getMaxX() < viewWidth) {
            imageView.setTranslateX(imageView.getTranslateX() + (viewWidth - bounds.getMaxX()));
        }
        if (bounds.getMaxY() < viewHeight) {
            imageView.setTranslateY(imageView.getTranslateY() + (viewHeight - bounds.getMaxY()));
        }
    }
}

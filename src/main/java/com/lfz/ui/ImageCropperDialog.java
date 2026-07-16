package com.lfz.ui;

import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;

public class ImageCropperDialog {

    private double dragStartX, dragStartY;
    private double imgStartX, imgStartY;

    public File showAndCrop(Window owner, File originalImageFile, File outputFile) {
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.setTitle("Centrar Avatar");
        stage.setResizable(false);

        Image originalImage = new Image(originalImageFile.toURI().toString());
        ImageView imageView = new ImageView(originalImage);
        
        // CROP_SIZE es el diametro del circulo
        final double CROP_SIZE = 250;
        final double RADIUS = CROP_SIZE / 2;

        // Contenedor principal para el recorte
        Pane cropViewport = new Pane(imageView);
        cropViewport.setMinSize(CROP_SIZE, CROP_SIZE);
        cropViewport.setMaxSize(CROP_SIZE, CROP_SIZE);
        
        // Recortar lo que sale del circulo
        Circle clip = new Circle(RADIUS, RADIUS, RADIUS);
        cropViewport.setClip(clip);

        // Centrar y escalar inicialmente la imagen
        if (originalImage.getWidth() > 0) {
            double scale = Math.max(CROP_SIZE / originalImage.getWidth(), CROP_SIZE / originalImage.getHeight());
            imageView.setFitWidth(originalImage.getWidth() * scale);
            imageView.setFitHeight(originalImage.getHeight() * scale);
            imageView.setPreserveRatio(true);
            
            // Centrar
            imageView.setTranslateX((CROP_SIZE - imageView.getFitWidth()) / 2);
            imageView.setTranslateY((CROP_SIZE - imageView.getFitHeight()) / 2);
        }

        // Eventos de arrastre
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
            enforceBounds(imageView, CROP_SIZE);
        });
        
        cropViewport.setOnMouseReleased(e -> {
            cropViewport.setCursor(javafx.scene.Cursor.OPEN_HAND);
        });
        
        // Evento de zoom con rueda
        cropViewport.setOnScroll(e -> {
            double delta = e.getDeltaY();
            double scale = imageView.getScaleX();
            if (delta > 0) {
                scale *= 1.1;
            } else {
                scale /= 1.1;
            }
            
            // Límite mínimo de escala para que la imagen siempre cubra el círculo
            double minScaleX = CROP_SIZE / imageView.getFitWidth();
            double minScaleY = CROP_SIZE / imageView.getFitHeight();
            double minScale = Math.max(minScaleX, minScaleY);
            
            if (scale < minScale) scale = minScale;
            if (scale > 5.0) scale = 5.0;

            imageView.setScaleX(scale);
            imageView.setScaleY(scale);
            enforceBounds(imageView, CROP_SIZE);
        });

        // Borde visual blanco
        Circle border = new Circle(RADIUS, RADIUS, RADIUS);
        border.setFill(Color.TRANSPARENT);
        border.setStroke(Color.WHITE);
        border.setStrokeWidth(2);
        border.setMouseTransparent(true); // Permitir que los clics pasen al ImageView
        
        // Contenedor que junta el viewport y el borde (el borde no se captura en el snapshot)
        StackPane cropperStack = new StackPane(cropViewport, border);
        cropperStack.setMaxSize(CROP_SIZE, CROP_SIZE);

        Button btnSave = new Button("Guardar Recorte");
        btnSave.setStyle("-fx-background-color: #ff5b6a; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 20; -fx-cursor: hand;");
        
        Button btnCancel = new Button("Cancelar");
        btnCancel.setStyle("-fx-background-color: #333333; -fx-text-fill: white; -fx-padding: 8 20; -fx-cursor: hand;");

        final File[] result = new File[1];

        btnSave.setOnAction(e -> {
            // Tomar snapshot del viewport recortado (con fondo transparente)
            javafx.scene.SnapshotParameters params = new javafx.scene.SnapshotParameters();
            params.setFill(Color.TRANSPARENT);
            WritableImage snapshot = cropViewport.snapshot(params, null);
            
            try {
                ImageIO.write(SwingFXUtils.fromFXImage(snapshot, null), "png", outputFile);
                result[0] = outputFile;
            } catch (IOException ex) {
                ex.printStackTrace();
            }
            stage.close();
        });

        btnCancel.setOnAction(e -> {
            stage.close();
        });

        HBox buttonBox = new HBox(15, btnCancel, btnSave);
        buttonBox.setAlignment(Pos.CENTER);
        buttonBox.setPadding(new javafx.geometry.Insets(20));

        VBox root = new VBox(20);
        root.setStyle("-fx-background-color: #1a1a24; -fx-padding: 30;");
        root.setAlignment(Pos.CENTER);
        
        javafx.scene.control.Label title = new javafx.scene.control.Label("Arrastra para centrar. Rueda para zoom.");
        title.setStyle("-fx-text-fill: #cccccc; -fx-font-size: 16px; -fx-font-weight: bold;");

        root.getChildren().addAll(title, cropperStack, buttonBox);

        Scene scene = new Scene(root, 400, 450);
        cropViewport.setCursor(javafx.scene.Cursor.OPEN_HAND);
        
        stage.setScene(scene);
        stage.showAndWait();

        return result[0];
    }

    private void enforceBounds(ImageView imageView, double cropSize) {
        javafx.geometry.Bounds bounds = imageView.getBoundsInParent();
        
        if (bounds.getMinX() > 0) {
            imageView.setTranslateX(imageView.getTranslateX() - bounds.getMinX());
        }
        if (bounds.getMinY() > 0) {
            imageView.setTranslateY(imageView.getTranslateY() - bounds.getMinY());
        }
        if (bounds.getMaxX() < cropSize) {
            imageView.setTranslateX(imageView.getTranslateX() + (cropSize - bounds.getMaxX()));
        }
        if (bounds.getMaxY() < cropSize) {
            imageView.setTranslateY(imageView.getTranslateY() + (cropSize - bounds.getMaxY()));
        }
    }
}

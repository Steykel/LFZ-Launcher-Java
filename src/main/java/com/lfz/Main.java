package com.lfz;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.io.IOException;

public class Main extends Application {

    @Override
    public void start(Stage stage) throws IOException {
        FXMLLoader loader = new FXMLLoader(getClass().getResource("main.fxml"));
        Parent root = loader.load();

        Rectangle2D visualBounds = Screen.getPrimary().getVisualBounds();
        double minW = Math.round(Math.min(900, visualBounds.getWidth() * 0.94));
        double minH = Math.round(Math.min(580, visualBounds.getHeight() * 0.92));
        double initW = Math.round(Math.max(minW, Math.min(1060, visualBounds.getWidth() * 0.88)));
        double initH = Math.round(Math.max(minH, Math.min(660, visualBounds.getHeight() * 0.88)));

        stage.initStyle(StageStyle.TRANSPARENT);
        Scene scene = new Scene(root, initW, initH);
        scene.setFill(Color.TRANSPARENT);

        stage.setMinWidth(minW);
        stage.setMinHeight(minH);

        // Recortar esquinas redondeadas del contenedor raíz para que coincidan con la ventana transparente
        Rectangle clip = new Rectangle();
        clip.setArcWidth(24);
        clip.setArcHeight(24);
        clip.widthProperty().bind(scene.widthProperty());
        clip.heightProperty().bind(scene.heightProperty());
        root.setClip(clip);

        stage.setTitle("LFZ Launcher (Java Edition)");
        stage.setX(Math.round(visualBounds.getMinX() + (visualBounds.getWidth() - initW) / 2.0));
        stage.setY(Math.round(visualBounds.getMinY() + (visualBounds.getHeight() - initH) / 2.0));

        // Re-medir fuentes y píldoras al mover la ventana entre monitores con distinto escalado DPI
        stage.renderScaleXProperty().addListener((obs, o, n) -> Platform.runLater(root::requestLayout));
        stage.renderScaleYProperty().addListener((obs, o, n) -> Platform.runLater(root::requestLayout));

        try {
            stage.getIcons().add(new javafx.scene.image.Image(getClass().getResourceAsStream("images/logolauncher.png")));
        } catch (Exception e) {
            System.out.println("No se pudo cargar el icono: " + e.getMessage());
        }

        Platform.setImplicitExit(false);

        stage.setOnCloseRequest(event -> {
            com.lfz.services.DiscordRPCService.shutdown();
            com.lfz.services.LocalSkinServer.stopIfRunning();
            Platform.exit();
            System.exit(0);
        });

        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}

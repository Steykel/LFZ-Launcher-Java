package com.lfz;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;

public class Main extends Application {

    @Override
    public void start(Stage stage) throws IOException {
        // Enlazar la vista desde el archivo FXML
        FXMLLoader loader = new FXMLLoader(getClass().getResource("main.fxml"));
        Parent root = loader.load();

        // Creamos la ventana de 850x750
        Scene scene = new Scene(root, 1024, 600);
        
        stage.setTitle("LFZ Launcher (Java Edition)");
        
        try {
            stage.getIcons().add(new javafx.scene.image.Image(getClass().getResourceAsStream("images/logolauncher.png")));
        } catch (Exception e) {
            System.out.println("No se pudo cargar el icono: " + e.getMessage());
        }

        // Evita que JavaFX muera en segundo plano cuando ocultamos la ventana
        javafx.application.Platform.setImplicitExit(false);
        
        // Asegura que al cerrar manualmente con la "X" el proceso se termine
        stage.setOnCloseRequest(event -> {
            javafx.application.Platform.exit();
            System.exit(0);
        });
        
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        // Este es el punto de entrada de la aplicación
        launch(args);
    }
}
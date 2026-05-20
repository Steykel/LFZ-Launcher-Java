import os

fxml_code = '''<?xml version="1.0" encoding="UTF-8"?>
<?import javafx.scene.layout.*?>
<?import javafx.scene.control.*?>
<?import javafx.scene.image.ImageView?>
<?import javafx.scene.image.Image?>
<?import javafx.geometry.Insets?>

<VBox xmlns:fx="http://javafx.com/fxml/1" fx:controller="com.lfz.MainController" stylesheets="@styles.css" styleClass="root-pane" alignment="CENTER" spacing="25" prefWidth="500" prefHeight="650">
    <padding>
        <Insets top="30" right="40" bottom="30" left="40"/>
    </padding>

    <!-- Logo Section -->
    <VBox alignment="CENTER" spacing="5">
        <!-- Puedes colocar una imagen llamada logo.png en src/main/resources/com/lfz/images/ y descomentar esto 
        <ImageView fitWidth="120" fitHeight="120" preserveRatio="true">
            <image>
                <Image url="@images/logo.png"/>
            </image>
        </ImageView>
        -->
        <Label text="LFZ" styleClass="title-label" style="-fx-text-fill: #d32f2f;" />
        <Label text="L A U N C H E R" styleClass="input-label" style="-fx-letter-spacing: 5px; -fx-font-size: 16px;" />
    </VBox>
    
    <!-- Main Menu View -->
    <VBox alignment="CENTER" spacing="15" maxWidth="350" fx:id="mainView">
        <VBox spacing="5" alignment="CENTER_LEFT">
            <Label text="NOMBRE DE JUGADOR" styleClass="input-label" />
            <TextField fx:id="usernameField" promptText="PlayerLFZ" text="PlayerLFZ" styleClass="text-input" prefWidth="350" />
        </VBox>
        
        <VBox spacing="5" alignment="CENTER_LEFT">
            <Label text="SELECCIONA INSTANCIA" styleClass="input-label" />
            <HBox spacing="10">
                <ComboBox fx:id="instanceComboBox" prefWidth="240" styleClass="combo-box" promptText="Ninguna instancia..." />
                <Button text="+ Nuevo" onAction="#showCreateInstance" styleClass="secondary-button" prefWidth="100"/>
            </HBox>
        </VBox>

        <Region prefHeight="20" />
        
        <Button text="JUGAR MINECRAFT" onAction="#handlePlayButton" styleClass="play-button" prefWidth="350"/>
    </VBox>

    <!-- Create Instance View -->
    <VBox alignment="CENTER" spacing="15" maxWidth="350" fx:id="createView" visible="false" managed="false" style="-fx-background-color: #1a1a24; -fx-padding: 20; -fx-background-radius: 8px; -fx-border-color: #b71c1c; -fx-border-radius: 8px; -fx-border-width: 1px;">
        <Label text="NUEVA INSTANCIA" styleClass="title-label" style="-fx-font-size: 20px; -fx-effect: none;" />
        
        <VBox spacing="5" alignment="CENTER_LEFT">
            <Label text="Nombre:" styleClass="input-label" />
            <TextField fx:id="newInstName" styleClass="text-input" prefWidth="310" promptText="Ej. Mi Aventura" />
        </VBox>

        <VBox spacing="5" alignment="CENTER_LEFT">
            <Label text="Tipo de cargador:" styleClass="input-label" />
            <HBox spacing="20" alignment="CENTER_LEFT">
                <RadioButton fx:id="radioVanilla" text="Vanilla" selected="true" styleClass="radio-button" />
                <RadioButton fx:id="radioFabric" text="Fabric" styleClass="radio-button"/>
            </HBox>
        </VBox>

        <VBox spacing="5" alignment="CENTER_LEFT">
            <Label text="Versión del juego:" styleClass="input-label" />
            <ComboBox fx:id="newInstVersion" prefWidth="310" promptText="Cargando versiones..." styleClass="combo-box"/>
        </VBox>

        <VBox spacing="5" alignment="CENTER_LEFT">
            <Label text="Memoria RAM:" styleClass="input-label" />
            <ComboBox fx:id="newInstRam" prefWidth="310" styleClass="combo-box"/>
        </VBox>

        <Region prefHeight="10" />

        <HBox spacing="15" alignment="CENTER">
            <Button text="Cancelar" onAction="#cancelCreate" styleClass="secondary-button" prefWidth="145"/>
            <Button text="Guardar" onAction="#saveInstance" styleClass="play-button" style="-fx-font-size: 14px; -fx-padding: 8px 15px;" prefWidth="145" />
        </HBox>
    </VBox>
</VBox>'''

with open('src/main/resources/com/lfz/Main.fxml', 'w', encoding='utf-8') as f:
    f.write(fxml_code)

os.makedirs('src/main/resources/com/lfz/images', exist_ok=True)
print("Updated FXML and CSS")

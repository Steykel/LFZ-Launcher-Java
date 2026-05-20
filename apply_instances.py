import os, re
import xml.etree.ElementTree as ET

# 1. Update Main.fxml
fxml_code = '''<?xml version="1.0" encoding="UTF-8"?>
<?import javafx.scene.layout.VBox?>
<?import javafx.scene.layout.HBox?>
<?import javafx.scene.control.Label?>
<?import javafx.scene.control.Button?>
<?import javafx.scene.control.TextField?>
<?import javafx.scene.control.ComboBox?>
<?import javafx.scene.control.RadioButton?>
<?import javafx.scene.control.ToggleGroup?>

<VBox xmlns:fx="http://javafx.com/fxml/1" fx:controller="com.lfz.MainController" stylesheets="@styles.css" styleClass="root-pane" alignment="CENTER" spacing="15">
    <Label text="LFZ Launcher" styleClass="title-label" />
    
    <VBox alignment="CENTER" spacing="10" maxWidth="300" fx:id="mainView">
        <Label text="Nombre de Jugador:" styleClass="input-label" />
        <TextField fx:id="usernameField" promptText="PlayerLFZ" text="PlayerLFZ" styleClass="text-input" />
        
        <Label text="Selecciona Instancia:" styleClass="input-label" />
        <ComboBox fx:id="instanceComboBox" prefWidth="250" styleClass="combo-box" promptText="Ninguna instancia..." />

        <Button text="Crear Nueva Instancia" onAction="#showCreateInstance" />
        
        <Button text="Jugar Minecraft" onAction="#handlePlayButton" styleClass="play-button" />
    </VBox>

    <VBox alignment="CENTER" spacing="10" maxWidth="300" fx:id="createView" visible="false" managed="false">
        <Label text="Nombre de Instancia:" />
        <TextField fx:id="newInstName" />
        <HBox spacing="10" alignment="CENTER">
            <RadioButton fx:id="radioVanilla" text="Vanilla" selected="true" />
            <RadioButton fx:id="radioFabric" text="Fabric" />
        </HBox>
        <ComboBox fx:id="newInstVersion" prefWidth="250" promptText="Cargando versiones..." />
        <ComboBox fx:id="newInstRam" prefWidth="250" />
        <HBox spacing="10" alignment="CENTER">
            <Button text="Guardar" onAction="#saveInstance" />
            <Button text="Cancelar" onAction="#cancelCreate" />
        </HBox>
    </VBox>
</VBox>'''
with open('src/main/resources/com/lfz/Main.fxml', 'w', encoding='utf-8') as f:
    f.write(fxml_code)

print("Updated Main.fxml")

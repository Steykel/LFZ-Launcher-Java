# -*- coding: utf-8 -*-
with open('src/main/resources/com/lfz/main.fxml', 'r', encoding='utf-8') as f:
    text = f.read()

old_edit_view = '''    <!-- Edit Instance View -->
    <VBox alignment="CENTER" spacing="15" maxWidth="350" fx:id="editView" visible="false" managed="false" style="-fx-background-color: #1a1a24; -fx-padding: 20; -fx-background-radius: 8px; -fx-border-color: #b71c1c; -fx-border-radius: 8px; -fx-border-width: 1px;">
        <Label text="EDITAR INSTANCIA" styleClass="title-label" style="-fx-font-size: 20px; -fx-effect: none;" />
        
        <Label fx:id="editInstNameLabel" styleClass="input-label" style="-fx-font-size: 16px; -fx-text-fill: #ffffff;" />

        <VBox spacing="5" alignment="CENTER_LEFT">
            <Label text="Nueva Memoria RAM:" styleClass="input-label" />
            <ComboBox fx:id="editInstRam" prefWidth="310" styleClass="combo-box"/>
        </VBox>
        <Region prefHeight="10" />

        <HBox spacing="15" alignment="CENTER">
            <Button text="Cancelar" onAction="#cancelEdit" styleClass="secondary-button" prefWidth="145"/>
            <Button text="Guardar" onAction="#saveEditInstance" styleClass="play-button" style="-fx-font-size: 14px; -fx-padding: 8px 15px;" prefWidth="145" />
        </HBox>
    </VBox>'''

new_edit_view = '''    <!-- Edit Instance View -->
    <VBox alignment="CENTER" spacing="15" maxWidth="450" fx:id="editView" visible="false" managed="false" style="-fx-background-color: #1a1a24; -fx-padding: 20; -fx-background-radius: 8px; -fx-border-color: #b71c1c; -fx-border-radius: 8px; -fx-border-width: 1px;">
        <Label text="EDITAR INSTANCIA" styleClass="title-label" style="-fx-font-size: 20px; -fx-effect: none;" />
        <Label fx:id="editInstNameLabel" styleClass="input-label" style="-fx-font-size: 16px; -fx-text-fill: #ffffff;" />

        <TabPane prefWidth="410" prefHeight="250" style="-fx-background-color: transparent;" tabClosingPolicy="UNAVAILABLE">
            <Tab text="Ajustes (RAM)">
                <VBox spacing="15" alignment="CENTER" style="-fx-padding: 20;">
                    <VBox spacing="5" alignment="CENTER_LEFT">
                        <Label text="Memoria RAM:" styleClass="input-label" />
                        <ComboBox fx:id="editInstRam" prefWidth="310" styleClass="combo-box"/>
                    </VBox>
                    <Label fx:id="editStatusLabel" style="-fx-text-fill: #a0a0a0; -fx-font-size: 12px;"/>
                </VBox>
            </Tab>
            
            <Tab text="Mods Locales">
                <VBox spacing="10" style="-fx-padding: 10;">
                    <HBox alignment="CENTER_LEFT" spacing="10">
                        <Button text="Recargar" onAction="#reloadLocalMods" styleClass="secondary-button" />
                        <Button text="ON/OFF" onAction="#toggleSelectedMod" styleClass="secondary-button" />
                        <Button text="Borrar" onAction="#deleteSelectedMod" style="-fx-background-color: #d32f2f; -fx-text-fill: white;" />
                    </HBox>
                    <ListView fx:id="localModsList" prefHeight="130" styleClass="combo-box"/>
                </VBox>
            </Tab>
            
            <Tab text="Descargar Mods">
                <VBox spacing="10" style="-fx-padding: 10;">
                    <HBox spacing="10">
                        <TextField fx:id="searchModField" promptText="Buscar mod..." HBox.hgrow="ALWAYS" styleClass="text-input"/>
                        <Button text="Buscar" onAction="#searchModsApi" styleClass="play-button" style="-fx-padding: 5px 10px;" />
                    </HBox>
                    <ListView fx:id="apiModsList" prefHeight="100" styleClass="combo-box" />
                    <Button text="Instalar Seleccionado" onAction="#installSelectedMod" styleClass="play-button" maxWidth="Infinity" />
                </VBox>
            </Tab>
        </TabPane>

        <HBox spacing="15" alignment="CENTER">
            <Button text="Cancelar" onAction="#cancelEdit" styleClass="secondary-button" prefWidth="145"/>
            <Button text="Cerrar y Guardar" onAction="#saveEditInstance" styleClass="play-button" style="-fx-font-size: 14px; -fx-padding: 8px 15px;" prefWidth="180" />
        </HBox>
    </VBox>'''

text = text.replace(old_edit_view, new_edit_view)

with open('src/main/resources/com/lfz/main.fxml', 'w', encoding='utf-8') as f:
    f.write(text)
print("main.fxml updated!")

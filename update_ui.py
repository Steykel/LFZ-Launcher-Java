# -*- coding: utf-8 -*-
import xml.etree.ElementTree as ET

with open('src/main/resources/com/lfz/Main.fxml', 'r', encoding='utf-8') as f:
    fxml = f.read()

# Replace HBox logic in MainView
old_hbox = '''            <HBox spacing="10">
                <ComboBox fx:id="instanceComboBox" prefWidth="240" styleClass="combo-box" promptText="Ninguna instancia..." />
                <Button text="+ Nuevo" onAction="#showCreateInstance" styleClass="secondary-button" prefWidth="100"/>
            </HBox>'''

new_hbox = '''            <HBox spacing="10">
                <ComboBox fx:id="instanceComboBox" prefWidth="240" styleClass="combo-box" promptText="Ninguna instancia..." />
            </HBox>
            <HBox spacing="10" alignment="CENTER_LEFT">
                <Button text="+ Nuevo" onAction="#showCreateInstance" styleClass="secondary-button" prefWidth="115"/>
                <Button text="Editar RAM" onAction="#showEditInstance" styleClass="secondary-button" prefWidth="115"/>
            </HBox>'''

fxml = fxml.replace(old_hbox, new_hbox)

edit_view = '''
    <!-- Edit Instance View -->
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
    </VBox>
</VBox>
'''

fxml = fxml.replace('</VBox>', edit_view, 1) # Only replace the LAST </VBox> wait no

with open('src/main/resources/com/lfz/Main.fxml', 'r', encoding='utf-8') as f:
    text = f.read()

# Safest way to append before last </VBox>
parts = text.rsplit('</VBox>', 1)
new_text = parts[0] + edit_view.replace('</VBox>\n', '') + '</VBox>'

new_text = new_text.replace(old_hbox, new_hbox)

with open('src/main/resources/com/lfz/Main.fxml', 'w', encoding='utf-8') as f:
    f.write(new_text)

print("FXML Updated")

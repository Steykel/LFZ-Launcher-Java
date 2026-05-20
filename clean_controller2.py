import re

with open('src/main/java/com/lfz/MainController.java', 'r', encoding='utf-8') as f:
    text = f.read()

bad_block = '''    @FXML private ListView<LocalMod> localModsList;
    @FXML private ListView<ModResult> apiModsList;
    @FXML private TextField searchModField;
    @FXML private Label editStatusLabel;'''

# Replace exactly ONE occurrence of the bad block if it appears multiple times.
if text.count(bad_block) > 1:
    text = text.replace(bad_block, '', 1)

with open('src/main/java/com/lfz/MainController.java', 'w', encoding='utf-8') as f:
    f.write(text)
print("dedup 2 done")

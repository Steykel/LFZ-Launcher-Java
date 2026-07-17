Write-Host "Instalando Pillow para conversion de imagen..."
python -m pip install pillow

Write-Host "Generando icono .ico a partir del PNG..."
python -c "from PIL import Image; img = Image.open('src/main/resources/com/lfz/images/logolauncher.png'); img.save('icon.ico', format='ICO', sizes=[(256, 256)])"

Write-Host "Limpiando y compilando proyecto con Maven..."
.\apache-maven-3.9.6\bin\mvn.cmd clean package

Write-Host "Preparando directorio temporal para el instalador..."
if (Test-Path "target\installer-input") { Remove-Item -Recurse -Force "target\installer-input" }
New-Item -ItemType Directory -Force -Path "target\installer-input" | Out-Null
Copy-Item "target\lfz-launcher-java-1.0-SNAPSHOT.jar" -Destination "target\installer-input\"
.\apache-maven-3.9.6\bin\mvn.cmd dependency:copy-dependencies -DoutputDirectory="target\installer-input"

Write-Host "Ejecutando jpackage para construir el instalador (Esto puede tardar un par de minutos)..."
if (Test-Path "installer-output") { Remove-Item -Recurse -Force "installer-output" }
$env:PATH = "$PWD\wix;" + $env:PATH
& 'C:\Program Files\Java\jdk-21\bin\jpackage.exe' `
  --type exe `
  --name "LFZ Launcher" `
  --description "LFZ Minecraft Launcher" `
  --app-version "1.2.0" `
  --icon "icon.ico" `
  --dest "installer-output" `
  --input "target\installer-input" `
  --main-jar "lfz-launcher-java-1.0-SNAPSHOT.jar" `
  --main-class "com.lfz.Launcher" `
  --win-shortcut `
  --win-menu `
  --win-dir-chooser

Write-Host "¡Instalador creado exitosamente en la carpeta installer-output!"

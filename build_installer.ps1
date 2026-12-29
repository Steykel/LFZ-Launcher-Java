$appVersion = "1.4.0"

Write-Host "Verificando Pillow para conversion de imagen..."
python -c "import PIL" 2>$null
if ($LASTEXITCODE -ne 0) {
    python -m pip install pillow
}

Write-Host "Generando icono .ico a partir del PNG..."
python -c "from PIL import Image; img = Image.open('src/main/resources/com/lfz/images/logolauncher.png'); img.save('icon.ico', format='ICO', sizes=[(256, 256)])"
if ($LASTEXITCODE -ne 0) { throw "Error generando icon.ico" }

Write-Host "Limpiando y compilando proyecto con Maven..."
.\apache-maven-3.9.6\bin\mvn.cmd clean package
if ($LASTEXITCODE -ne 0) { throw "Error compilando con Maven" }

Write-Host "Preparando directorio temporal para el instalador..."
if (Test-Path "target\installer-input") { Remove-Item -Recurse -Force "target\installer-input" }
New-Item -ItemType Directory -Force -Path "target\installer-input" | Out-Null
Copy-Item "target\lfz-launcher-java-1.0-SNAPSHOT.jar" -Destination "target\installer-input\"
.\apache-maven-3.9.6\bin\mvn.cmd dependency:copy-dependencies -DoutputDirectory="target\installer-input"
if ($LASTEXITCODE -ne 0) { throw "Error copiando dependencias" }

Write-Host "Ejecutando jpackage para construir el instalador (Esto puede tardar un par de minutos)..."
$outDir = "installer-output\v$appVersion"
New-Item -ItemType Directory -Force -Path $outDir | Out-Null
$targetExe = "$outDir\LFZ Launcher-$appVersion.exe"
if (Test-Path $targetExe) { Remove-Item -Force $targetExe }
$env:PATH = "$PWD\wix;" + $env:PATH
& 'C:\Program Files\Java\jdk-21\bin\jpackage.exe' `
  --type exe `
  --name "LFZ Launcher" `
  --description "LFZ Minecraft Launcher" `
  --app-version $appVersion `
  --icon "icon.ico" `
  --dest $outDir `
  --input "target\installer-input" `
  --main-jar "lfz-launcher-java-1.0-SNAPSHOT.jar" `
  --main-class "com.lfz.Launcher" `
  --win-shortcut `
  --win-menu `
  --win-dir-chooser
if ($LASTEXITCODE -ne 0) { throw "Error en jpackage" }

Write-Host "¡Instalador creado exitosamente en $targetExe!"

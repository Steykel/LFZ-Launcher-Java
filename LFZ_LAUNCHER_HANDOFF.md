# LFZ Launcher — Contexto Completo y Documento de Handoff

> **Última actualización:** 2026-12-22  
> **Creador:** Steykel (`https://github.com/Steykel`)  
> **Contribuidor listado en README:** Kirito3006 (`https://github.com/kirito3006va-maker`)  
> **Conversación previa:** `conversation://1806a0fe-2a54-4a57-a3f8-bc0edbc179dc`

Este documento resume todo el contexto histórico y actual del proyecto **LFZ Launcher** (aplicación Java, compilación de instaladores, página web oficial, SEO y monetización) para continuar el desarrollo en un nuevo chat sin perder ningún detalle.

---

## 1. Rutas Locales y Repositorios de GitHub

Todos los proyectos activos fueron movidos fuera de OneDrive y viven ahora en `C:\Users\USER\Documents\`:

| Proyecto | Ruta local actual | Repositorio GitHub | Visibilidad | Último estado conocido |
|---|---|---|---|---|
| **Launcher (Java + Releases)** | `C:\Users\USER\Documents\LFZ-Launcher-Java` | `https://github.com/Steykel/LFZ-Launcher-Java` | **Public** | `v1.3.23` (`LFZ.Launcher-1.3.23.exe` en Releases) |
| **Página Web Oficial** | `C:\Users\USER\Documents\lfz-launcher-pagina` | `https://github.com/Steykel/lfz-launcher-web` | **Public** | Desplegada en `https://lfz-launcher.online` |
| **Repo antiguo de descargas** | *(Obsoleto)* | `https://github.com/Steykel/LFZ-Launcher-Descargas` | Public | Reemplazado por `LFZ-Launcher-Java` (pendiente opcional de archivar/eliminar) |
| **Repo legado (Electron)** | *(Obsoleto)* | `https://github.com/Steykel/lfz-launcher-electron` | Public | Reemplazado por la versión Java |

### Notas importantes sobre Git
- La cuenta propietaria en GitHub es **`Steykel`**. Si alguna vez falla un `git push` con error `403` de otra cuenta (como ocurrió con `steykel24`), revisar credenciales de Windows (`cmdkey /list` / Administrador de credenciales).
- En `C:\Users\USER\Documents\LFZ-Launcher-Java` existen archivos/carpetas locales de prueba sin rastrear (`TestLaunch.*`, `TestOptiFine.java`, `TestURL.*`, `VersionTest.java`, `forge_sample.json`, `neoforge_sample.json`, `patch_out/`, `patch_src/`, `patch_work/`, `temp_optifine/`, `*.class`). **No** deben subirse a Git en commits futuros.
- Al editar archivos HTML/CSS/JS/Java en Windows mediante scripts, leer y escribir siempre en **UTF-8** para no romper tildes ni `ñ`.

---

## 2. El Launcher (`LFZ-Launcher-Java`)

### Historia breve
1. El proyecto nació en Electron (`lfz-launcher-electron`), pero pesaba >160 MB y complicaba paths y configuración de GPU.
2. Se migró completamente a **Java 21 + JavaFX 21** usando Maven.
3. Inicialmente `LFZ-Launcher-Java` era privado y los instaladores `.exe` se publicaban aparte en `LFZ-Launcher-Descargas`. En diciembre de 2026 se **unificaron**: `LFZ-Launcher-Java` pasó a ser **Público** y aloja tanto el código fuente como los Releases (`.exe`).

### Stack y empaquetado (`pom.xml` y `build_installer.ps1`)
- **Lenguaje y UI:** Java 21, JavaFX 21.0.1 (`javafx-controls`, `javafx-fxml`, `javafx-swing`).
- **Dependencias (`pom.xml`):**
  - `com.google.code.gson:gson:2.10.1`
  - `io.github.cdagaming:DiscordIPC:0.11.3` + `org.slf4j:slf4j-simple:2.0.9`
  - HTTP hacia Microsoft/Xbox/Mojang con `java.net.http` nativo.
- **Maven incluido en el repo:** `.\apache-maven-3.9.6\bin\mvn.cmd`
- **Construcción del instalador `.exe` (`build_installer.ps1`):**
  1. Convierte `src/main/resources/com/lfz/images/logolauncher.png` a `icon.ico` usando Python + Pillow.
  2. Compila con `mvn.cmd package` y copia dependencias con `mvn.cmd dependency:copy-dependencies`.
  3. Ejecuta `C:\Program Files\Java\jdk-21\bin\jpackage.exe` junto con `.\wix\` para generar `installer-output\LFZ Launcher-<version>.exe` (actualmente `--app-version "1.3.23"`).
  4. Al lanzar una nueva versión, actualizar `--app-version` en `build_installer.ps1`, generar el `.exe` y subirlo como Release en `Steykel/LFZ-Launcher-Java`.

### Arquitectura del código (`src/main/`)
- **Entrada y UI principal (`com.lfz`):**
  - `Launcher.java`: clase lanzadora ("shadow main") usada por `jpackage` para evitar restricciones de módulos de JavaFX.
  - `Main.java`: extiende `Application`, carga `main.fxml` (1024x600), establece icono `images/logolauncher.png`, `Platform.setImplicitExit(false)` y cierre limpio al pulsar la `X`.
  - `MainController.java`: controlador central de `main.fxml` y `styles.css`. Maneja vistas principales, creación/edición de instancias, autenticación, descargas y lanzamiento.
  - `ui/ImageCropperDialog.java`: diálogo para recortar imágenes/avatares.
- **Modelos y utilidades (`com.lfz.models`, `com.lfz.utils`):**
  - `Instance.java`, `InstanceStore.java`: persistencia de instancias en JSON.
  - `FileManager.java`: rutas locales del launcher (`.minecraft_lfz/`).
  - `VersionParser.java`: interpretación de manifiestos `version.json` de Mojang y loaders.
- **Servicios (`com.lfz.services`):**
  - `MojangDownloader.java`: descarga de cliente, librerías y assets oficiales de Minecraft (incluyendo descarga multi-hilo).
  - `FabricDownloader.java` / `FabricLibDownloader.java`: soporte de Fabric y librerías.
  - `ForgeManagerService.java`: obtención de metadatos y dependencias de Forge y NeoForge (`meta.prismlauncher.org`).
  - `OptifineManagerService.java`: detección de versiones y configuración automática de OptiFine.
  - `JavaManagerService.java`: gestión de runtimes de Java (Adoptium / Eclipse Temurin, p. ej. Java 8/17/21/25) en `.minecraft_lfz/runtimes/`.
  - `ModManagerService.java`, `ModrinthService.java`, `CurseForgeService.java`, `ModDependencyAnalyzer.java`: gestión local de mods y descarga desde Modrinth/CurseForge con análisis de dependencias.
  - `ModpackManagerService.java`: búsqueda e instalación de modpacks de Modrinth con un clic.
  - `ShaderManagerService.java`: gestión e instalación de shaderpacks desde Modrinth en `shaderpacks/`.
  - `MicrosoftAuthService.java`: inicio de sesión oficial de Microsoft mediante Device Code Flow -> Xbox Live -> XSTS -> token/perfil de Minecraft.
  - `DiscordRPCService.java`: Discord Rich Presence (`CLIENT_ID = 1527476886962311238L`).
  - `LauncherSettings.java`: preferencias persistidas con `java.util.prefs.Preferences` y detección de GPU dedicada (NVIDIA/AMD/Arc) mediante WMI en PowerShell.
  - `MinecraftLauncherService.java`: armado de classpath, argumentos JVM/juego y ejecución del proceso de Minecraft.
  - `UpdateCheckerService.java`: consulta `https://api.github.com/repos/Steykel/LFZ-Launcher-Java/releases/latest` y notifica si hay nueva versión apuntando a `https://lfz-launcher.online/`.

---

## 3. La Página Web (`lfz-launcher-pagina` -> `https://lfz-launcher.online`)

### Estructura y funcionamiento
- **Páginas principales:** `index.html`, `tutoriales.html`, `contacto.html`, `privacidad.html`, `terminos.html`.
- **Blog / Guías SEO (`articulos/`):** 18 artículos técnicos (más `plantilla-articulo.html`) sobre Fabric, OptiFine vs Sodium, asignación de RAM, error JNI, pantalla negra NVIDIA+Sodium, modpacks de Modrinth, Java 21 vs 25, servidores gratis, migración desde TLauncher, etc.
- **Lógica de descarga (`assets/js/main.js`):**
  - Consulta `https://api.github.com/repos/Steykel/LFZ-Launcher-Java/releases/latest`.
  - Detecta si el visitante usa Windows, muestra el nombre de la última versión y reemplaza el `href` de `#btn-hero-download` y `#btn-final-download` con el `.exe` del último Release (fallback: `v1.3.23 (Manual)`).
- **Créditos y estilo (`assets/css/style.css`):**
  - Tema oscuro con acento carmesí (`var(--primary)`).
  - En el pie de página de las páginas principales se muestra el crédito formal (sin emojis por preferencia del creador): `Desarrollado por Steykel` enlazando a `https://github.com/Steykel`.

### SEO y Monetización
- **SEO / Google:**
  - `index.html` tiene la etiqueta `google-site-verification`.
  - Al buscar `"lfz launcher"` en Google, `lfz-launcher.online` ya posicionó en **#1 orgánico** y cuenta con **Visión general de IA (Google AI Overview)** gracias al contenido de tutoriales.
- **AdSense vs Adsterra:**
  - En agosto de 2026 Google cerró/inhabilitó la cuenta de AdSense; por eso se eliminaron todas las etiquetas de `googlesyndication` de todo el sitio.
  - Actualmente monetiza con **Adsterra** (dominio `lfz-launcher.online` aprobado y activo) usando el dominio actual de entrega **`profitableratecpmnetwork.com`** en estrategia **Equilibrada** para cuidar el SEO:
    - **`index.html` y `tutoriales.html`:** **Popunder** (`pl30803883`, antes de `</head>`) + **Social Bar** (`pl30803713`, antes de `</body>`).
    - **Artículos (`articulos/*.html`):** **Solo Social Bar** (`pl30803713`, antes de `</body>`), evitando popunders agresivos en entradas orgánicas de Google.

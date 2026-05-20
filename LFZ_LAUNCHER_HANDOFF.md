# LFZ Launcher (Java Edition) - Documento de Traspaso / Handoff para IA

¡Hola, compañero asistente de IA! Si estás leyendo este documento, significa que has retomado el desarrollo del proyecto **LFZ Launcher**. Este es un lanzador personalizado de Minecraft desarrollado completamente en Java. A continuación, te detallo exhaustivamente la arquitectura, las características implementadas, los problemas recientes solucionados y el estado actual del código.

## 1. Stack TecnolÃ³gico
*   **Lenguaje:** Java 21.
*   **Interfaz GrÃ¡fica:** JavaFX 21 (vÃ­a FXML y archivos CSS para estilos).
*   **Gestor de Dependencias:** Maven (`pom.xml`).
*   **LibrerÃ­as Clave:** `com.google.code.gson:gson:2.10.1` (Utilizado intensamente para parsear manifiestos de Mojang, perfiles de Fabric, indexaciÃ³n de CurseForge y guardado de "Instancias" de juego).

## 2. VisiÃ³n General de Funcionalidades Implementadas
El launcher es un reemplazo completo del launcher oficial con las siguientes caracterÃ­sticas robustas:
1.  **Soporte Multi-Instancia:** Permite crear perfiles aislados (como MultiMC). Cada instancia tiene su propia memoria RAM asignada, versiÃ³n de juego y tipo de cargador (Vanilla o Fabric). Se guardan en un archivo `instances.json`.
2.  **Descarga AutomÃ¡tica (Vanilla y Fabric):** Resuelve y descarga nativamente el de Mojang (`MojangDownloader.java`), el `profile.json` de Fabric (`FabricDownloader.java`), y todas las librerÃ­as necesarias.
3.  **Lanzamiento Seguro de la JVM:** Construye el `java.library.path`, classpath y argumentos del cliente. Implementa una tÃ©cnica de **deduplicaciÃ³n de classpath** usando un `LinkedHashMap` basado en el nombre base del archivo para evitar bloqueos del juego por versiones conflictivas (Ej. ASM 9.6 vs ASM 9.9 generaba fallos `Duplicate ASM`).
4.  **GestiÃ³n de Ventana JavaFX:** Al pulsar "Jugar", la ventana del Launcher hace un `stage.hide()`. El proceso de Minecraft se monitoriza en un Hilo separado con `process.waitFor()`. Al cerrarse el juego, se lanza un `stage.show()` vÃ­a `Platform.runLater()`. *Nota:* Se configurÃ³ explÃ­citamente `Platform.setImplicitExit(false)` en `Main.java` para que JavaFX no cierre la aplicaciÃ³n cuado se oculta la ventana.
5.  **Memoria del Usuario:** Utiliza `java.util.prefs.Preferences` para recordar y auto-completar el Ãºltimo nombre de usuario utilizado.
6.  **Gestor de Mods Integrado (CurseForge API):** PestaÃ±a de ediciÃ³n rediseÃ±ada con `TabPane` que permite:
    *   **Mods Locales:** Activar/Apagar mods (renombrando a `.jar.disabled`) y borrarlos. Todo ocurre en la subcarpeta `mods` de cada instancia respectiva (Aislado).
    *   **Descarga de Mods (Online):** ConexiÃ³n directa a la API de CurseForge (`CurseForgeService.java`). Busca mods filtrando exactamente por versiÃ³n y Loader (Fabric/Forge).
    *   **ResoluciÃ³n Recursiva de Dependencias:** Si un mod se descarga de CurseForge, la funciÃ³n busca en el JSON si tiene `relationType == 3` (Required Dependency) e insta la descarga de esa dependencia y sus subsecuentes dependencias automÃ¡ticamente de forma asÃ­ncrona.

## 3. Estructura del CÃ³digo

### `com.lfz` (RaÃ­z)
*   **`Launcher.java`:** La clase principal (Clase "Shadow"). Es un main estÃ¡ndar de Java que llama a `Main.main()`. Este patrÃ³n se usa para evadir el estricto control de mÃ³dulos de JavaFX al usar IDEs o construir JARs genÃ©ricos.
*   **`Main.java`:** Clase que extiende `Application`. Entorno inicial de JavaFX, define tÃ­tulo, tamaÃ±o (800x600), logo en la taskbar (`logo.png`) y el `ImplicitExit(false)`.
*   **`MainController.java`:** El cerebro general de la comunicaciÃ³n FXML. Contiene la inyecciÃ³n de vistas `@FXML`, maneja la lÃ³gica de crear, editar (RAM + Mods) y lanzar el juego, y envÃ­a tareas pesadas a hilos auxiliares (`new Thread()`).

### `com.lfz.services`
*   **`MinecraftLauncherService.java`:** El ensamblador del Classpath. Orquesta llamadas a los downloaders y lanza el `.exe` de Java mediante un `ProcessBuilder` en la carpeta `gameDir`.
*   **`CurseForgeService.java`:** Conecta a `api.curseforge.com/v1`. Tiene una constante de clave API pÃºblica incrustada genÃ©rica para operar.
*   **`ModManagerService.java`:** Gestiona la I/O de la carpeta `.minecraft_lfz/instances/<id>/mods`.

### `com.lfz.utils` & `com.lfz.models`
*   **`Instance.java` / `InstanceStore.java`:** POJOs y clases de serializaciÃ³n de GSON para leer/escribir `instances.json`.
*   **`VersionParser.java`:** Interpreta e infiere variables del complejo `version.json` oficial de Mojang.

### Interfaz GrÃ¡fica (`src/main/resources/com/lfz/`)
*   **`main.fxml`:** Define un diseÃ±o moderno con tres bloques ocultables (`mainView`, `createView`, `editView`). La vista de ediciÃ³n es un `TabPane` que acomoda el gestor de RAM y los buscadores de Mods.
*   **`styles.css`:** Tema oscuro, rojizo y estilo *gamer*.

## 4. HistÃ³rico Reciente y Consideraciones para la IA

*   **Evita usar scripts que reemplacen strings para refactorizar alocadamente la gui:** Hace poco modifiquÃ© `MainController.java` vÃ­a scripts de Python para insertar la lÃ³gica de CurseForge, lo que accidentalmente ocasionÃ³ mÃ©todos y campos duplicados (`apiModsList`, `reloadLocalMods()`). Ya estÃ¡ purgado y arreglado, pero sÃ© cauteloso si insertas grandes bloques de cÃ³digo; hazlo limpiamente mediante los estÃ¡ndares de llamadas a herramientas, o leyendo previamente muy bien las lÃ­neas.
*   **Aislamiento:** La carpeta del juego estÃ¡ en el user home local de `AppData/Roaming/.minecraft_lfz/`. Las instancias tienen ahÃ­ su subcarpeta respectiva.
*   **Rendimiento:** Las descargas grandes de CurseForge y Mojang SIEMPRE estÃ¡n envueltas en `new Thread()` para no congelar la GUI de JavaFX, usando `Platform.runLater()` estrictamente sÃ³lo para actualizar textos en pantalla (Labels) u opciones en el ComboBox/ListView. Respeta esta asincronÃ­a en el futuro.

## 5. Posibles Siguientes Pasos
Dependiendo de lo que el usuario pida, el launcher estÃ¡ preparado para recibir:
1. SincronizaciÃ³n con cuentas premium de Microsoft (Xbox Auth). (Ahora usa offline login vÃ­a `finalUsername`).
2. OptimizaciÃ³n del mÃ©todo de CurseForge para bajar el "First Correct File" mÃ¡s avanzado, actualmente busca de forma iterativa el mÃ¡s obvio de la Ãºltima versiÃ³n.

---
**Â¡Buena suerte retomando el proyecto, el cÃ³digo estÃ¡ muy sano y ordenado!**
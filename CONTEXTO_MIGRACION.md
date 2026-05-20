# Contexto de Migración: LFZ Launcher (De Electron a Java)

Hola Copilot (y desarrollador), este archivo sirve para continuar el hilo de nuestra conversación después de cambiar de espacio de trabajo.

## Resumen del Proyecto Anterior
*   **Proyecto original:** LFZ Launcher creado en Electron (HTML/CSS/JS) y empaquetado con `electron-squirrel-startup`.
*   **Motivo del cambio:** Los ejecutables en Electron pesaban demasiado (+160MB), la gestión de paths (para MCLC) era compleja, y había problemas al compilar e inyectar configuraciones de GPU.
*   **Decisión:** Ya que Minecraft está hecho en Java y los usuarios ya lo tienen instalado, migramos el launcher completo a **Java nativo**.

## Estado Actual
1.  El proyecto original se respaldó con éxito en GitHub.
2.  Se ha creado este nuevo entorno usando **Maven**.
3.  Se configuró `pom.xml` con soporte para **JavaFX 21** (para la Interfaz Gráfica) y **GSON** (para manejo de JSONs como perfiles e instancias).
4.  Se creó una clase de prueba básica en `src/main/java/com/lfz/Main.java`.

## Próximos Pasos (Lo que debemos hacer ahora)
1.  **Ejecutar la ventana nativa:** Comprobar que VS Code y Maven corren correctamente `Main.java` y muestran la ventana de prueba "¡Bienvenido al nuevo LFZ Launcher... ahora en Java!".
2.  **Arquitectura FXML:** Separar la vista de Java manipulando un archivo `.fxml` y con CSS nativo de JavaFX.
3.  **Lógica del Launcher:** Preparar el código en Java para lanzar Minecraft localmente y manejar instancias.

---
**Instrucción para el usuario:** 
Abre el chat lateral en este nuevo entorno, pega el siguiente texto y envíalo para continuar:
> *"He abierto el nuevo proyecto. Por favor lee CONTEXTO_MIGRACION.md y dime cómo ejecutar mi nueva ventana de Java por primera vez."*
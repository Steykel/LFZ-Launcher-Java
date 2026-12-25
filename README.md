<div align="center">
  <img src="src/main/resources/com/lfz/images/logolauncher.png" alt="LFZ Launcher" width="84">
  <h1>LFZ Launcher</h1>
  <p>Launcher para Minecraft Java Edition desarrollado en JavaFX, orientado a la gestión de instancias, mods, modpacks y versiones de Java de forma automatizada.</p>

  [![Sitio Web](https://img.shields.io/badge/Sitio_Web-lfz--launcher.online-E63946?style=flat-square)](https://lfz-launcher.online)
  [![Plataforma](https://img.shields.io/badge/Plataforma-Windows_10_%7C_11_(x64)-1F2937?style=flat-square)](https://lfz-launcher.online)
  [![Última Versión](https://img.shields.io/github/v/release/Steykel/LFZ-Launcher-Java?style=flat-square&color=15803D&label=%C3%9Altima%20versi%C3%B3n)](https://github.com/Steykel/LFZ-Launcher-Java/releases/latest)
</div>

---

## Descripción general

**LFZ Launcher** centraliza la instalación y ejecución de perfiles independientes de Minecraft en Windows. Cada instancia mantiene su propia configuración de memoria RAM, carpeta de mods, shaders, capturas y entorno de ejecución sin interferir con otras instalaciones.

## Características técnicas

- **Cargadores compatibles:** soporte para **Vanilla**, **Fabric**, **OptiFine** (descarga y parcheo automático), **Forge** y **NeoForge**.
- **Gestión automática de Java:** detección y descarga aislada de la versión de JDK requerida (Java 8, 16, 17, 21 o 25 según la versión de Minecraft o snapshot).
- **Modpacks e importación local:** búsqueda e instalación directa desde **Modrinth** (modpacks, mods y shaders con resolución de dependencias) e importación de paquetes locales `.mrpack` y archivos `.zip` de Prism/MultiMC.
- **Cuentas Microsoft y modo Offline:** inicio de sesión oficial mediante Microsoft (Device Code Flow) con carga de skin oficial desde Mojang, y soporte para skins locales `.png` (`64x64` / `64x32`, modelo clásico o Slim) visibles tanto en el launcher como dentro del juego mediante servidor local firmado (`authlib-injector`).
- **Personalización y utilidades:** carril de instancias con vista previa de resumen, galería de capturas recientes, fondos integrados o personalizados, prioridad de GPU dedicada (NVIDIA / AMD), consola de logs en vivo, Discord Rich Presence y desinstalador completo integrado en Windows.

## Descarga e instalación

- **Web oficial:** [lfz-launcher.online](https://lfz-launcher.online)
- **Instalador directo:** disponible en la sección de [Releases de GitHub](https://github.com/Steykel/LFZ-Launcher-Java/releases/latest) (`LFZ Launcher-1.3.24.exe`).

## Requisitos del sistema

| Requisito | Detalle |
|---|---|
| **Sistema operativo** | Windows 10 o Windows 11 (64 bits) |
| **Conexión a Internet** | Necesaria para descargar librerías, assets, mods y entornos Java |
| **Cuenta** | Cuenta Microsoft/Mojang (Premium) o perfil Offline |

## Compilación desde el código fuente

Requiere **JDK 21** y **Apache Maven**:

```powershell
mvn clean package
mvn javafx:run
```

Para generar el instalador `.exe` de Windows (requiere `jpackage`, WiX y Python con Pillow):

```powershell
powershell -ExecutionPolicy Bypass -File .\build_installer.ps1
```

## Equipo de desarrollo

| Colaborador | Rol |
|---|---|
| **[Steykel](https://github.com/Steykel)** | Creador y desarrollador principal |
| **[Kirito3006](https://github.com/kirito3006va-maker)** | Colaborador de desarrollo |

---

<div align="center">
  <strong>Desarrollado por Steykel</strong><br>
  <sub>No estamos afiliados con Mojang AB ni Microsoft.</sub>
</div>

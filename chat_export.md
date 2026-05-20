# Registro de Desarrollo: LFZ Launcher

A continuación se detalla el historial completo de todas las implementaciones, correcciones de errores y decisiones de diseño que hemos llevado a cabo en conjunto durante esta sesión de desarrollo para mejorar el **LFZ Launcher**.

---

## 1. Migración a Modrinth API v2
**Objetivo:** Eliminar la dependencia de CurseForge (que requería API Keys problemáticas) y mejorar la confiabilidad de la descarga de mods.

*   **Implementación:** Creamos `ModrinthService.java` para reemplazar a `CurseForgeService.java`.
*   **Características clave:**
    *   Búsqueda pública sin necesidad de API Keys.
    *   Filtros inteligentes por cargador (Fabric/Forge) y por versión exacta de Minecraft (ej. 1.21.10).
    *   Selección automática de la mejor versión de un archivo (priorizando `release` sobre `beta` y `alpha`).
    *   Resolución **recursiva** de dependencias: si instalas un mod, el launcher automáticamente busca, descarga e instala todas sus dependencias marcadas como `required`.

## 2. Mejoras en la Interfaz de Búsqueda de Mods (UI/UX)
**Objetivo:** Hacer que la búsqueda de mods se sienta como un launcher moderno y premium.

*   **Corrección de Layout (Cajas ocultas):** Solucionamos un bug donde la lista de resultados desaparecía o se comprimía. Se ajustaron las propiedades `minHeight` y `VBox.vgrow="ALWAYS"` en `main.fxml` para garantizar que la lista siempre tenga espacio.
*   **Selección Persistente:** Se modificó `styles.css` para que cuando hagas clic en un mod, este se quede marcado con un fondo rojo sólido (antes solo se iluminaba al pasar el ratón).
*   **Iconos de Mods Oficiales:**
    *   Agregamos soporte para mostrar el logo oficial de cada mod directamente en la lista.
    *   **Problema WebP:** Descubrimos que Modrinth usa el formato `.webp`, el cual JavaFX no soporta. Lo solucionamos ingeniosamente pasando las URLs a través de un proxy en tiempo real (`images.weserv.nl`) que convierte las imágenes a `.png` al vuelo.
    *   **Caché de Memoria:** Implementamos un sistema de caché de imágenes para evitar tirones de lag al hacer scroll (las imágenes solo se descargan una vez).

## 3. Buscador en Vivo Inteligente (Autocompletado)
**Objetivo:** Modernizar la experiencia de búsqueda para que funcione automáticamente.

*   **Implementación (Debounce):** Eliminamos la necesidad de presionar el botón "Buscar". Añadimos un observador (`Listener`) al cuadro de texto combinado con un `PauseTransition` de 500 milisegundos.
*   **Resultado:** Ahora el launcher detecta cuando terminas de escribir y automáticamente dispara la búsqueda en Modrinth, limpiando la pantalla si borras el texto para ahorrar ancho de banda.

## 4. Gestión de Instancias: Borrado Físico
**Objetivo:** Evitar que el disco duro se llene de instancias abandonadas.

*   **Implementación:** 
    *   Añadimos un algoritmo recursivo de borrado en `FileManager.java` (`deleteDirectory`).
    *   Añadimos un botón rojo de "Eliminar Instancia" en FXML.
    *   Implementamos una alerta de confirmación nativa de JavaFX para evitar clics accidentales. Al aceptar, la instancia desaparece del menú y sus archivos se borran permanentemente del disco duro.

## 5. Ajustes Finales de Pantalla y Rutas
**Objetivo:** Estabilizar la estructura interna y la presentación visual.

*   **Redimensión de Ventana:** Aumentamos la resolución base de la ventana a `850x750` en `Main.java` y `main.fxml` para evitar que los nuevos botones de la zona inferior (como el de "Eliminar Instancia") quedaran cortados.
*   **Bug de "Mods invisibles" arreglado:** El código antiguo instalaba los mods en `.minecraft_lfz` pero lanzaba el juego desde `.lfzlauncher`. Corregimos la ruta en `ModManagerService.java` para que todo apunte a `FileManager.getGameDirectory()`.
*   **Aclaración sobre Fabric:** Confirmamos mediante el análisis de logs (`latest.log`) que los mods como `fabric-api` y `sodium` sí funcionaban a la perfección. Aclaramos que Fabric no incluye botón de "Mods" nativo y que Sodium cambia el menú de gráficos, resolviendo la confusión de diseño.

---

## Estado Actual y Tareas Pendientes
Actualmente, el LFZ Launcher está en un estado altamente estable, con un ecosistema robusto de manejo de mods y una interfaz de usuario responsiva.

**Próximo Hito (Pendiente):**
*   **Sistema de Skins:** Tenemos sobre la mesa el plan para implementar skins en modo No-Premium, esperando tu elección entre: 1) Solo visual en Launcher, 2) Mod de reemplazo local, o 3) Integración completa con Ely.by.

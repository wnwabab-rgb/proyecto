# D ONE (`app.done.dynamic`)

Aplicación IPTV nativa para **Android TV** desarrollada en **Kotlin** y **Jetpack Compose for TV**, diseñada con interfaz minimalista en negro puro (`#000000`), blanco y acento verde esmeralda (`#10B981`), navegación D-pad determinista y mínimo consumo de GPU/VRAM.

## Características principales

* **TV en vivo y Guía TV (EPG):** vista 100 % texto limpio sin recarga de logos, con información del programa actual, siguiente y sinopsis, más marcado directo a Mi lista manteniendo `OK`.
* **Películas y Series (VOD):** catálogo con pósters limpios, indicadores de favorito y visto (`✓`), fichas completas y motor dual (**ExoPlayer / Media3** + **libmpv / FFmpeg**).
* **Radio y Mi lista:** acceso rápido por categorías con pestañas limpias de línea esmeralda.
* **Buscador integrado:** teclado QWERTY fijo a la izquierda con búsqueda por voz y resultados unificados a la derecha.

## Compilación

En GitHub Actions ejecutá el workflow **`Build D ONE APK`** para generar el APK firmado (`D-ONE-v1.0.X.apk`).

# Juanxian (StremioPlayer)

Cliente Android de complementos [Stremio](https://www.stremio.com/) con identidad visual propia **Juanxian**, interfaz oscura AMOLED y reproducción directa o por **torrent progresivo** (el vídeo arranca en segundos, sin esperar la descarga completa).

## Características

- **Biblioteca unificada**: agrega los catálogos de todos los complementos instalados, separados en Películas / Series / Anime.
- **Clasificación anime estricta**: tipo nativo `anime`, género "anime" o catálogos marcados; la animación occidental ya no se cuela en Anime.
- **Búsqueda global paralela** en todos los complementos, con tolerancia a erratas y resultados agrupados por sección (nada se oculta según la pestaña activa).
- **Series y anime**: temporadas, episodios y fuentes por capítulo; al tocar un capítulo se reproduce directamente, sin hacer scroll.
- **Reproductor dedicado**: pantalla completa automática al rotar a horizontal (modo inmersivo), botón de pantalla completa, pantalla siempre encendida y cambio de fuente sin salir.
- **Torrent progresivo**: descarga secuencial con jlibtorrent + servidor HTTP local con soporte de `Range`; cancelación real y limpieza de disco con tope de 2 GB.
- **Ajustes independientes**: reproducción, gestión de complementos y acerca de, en su propia pantalla.

## Requisitos

- Android 8.0+ (minSdk 26)
- JDK 17 y Gradle 8.9 (o Android Studio Ladybug+)

## Compilar

```bash
gradle :app:testDebugUnitTest :app:assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`. El CI (`.github/workflows/android.yml`) ejecuta tests y compila el APK en cada push a `main` y en cada pull request, y lo publica como artefacto.

## Instalar complementos

1. Abre **Ajustes** (⚙) → **Complementos**.
2. Pega la URL del manifiesto (`https://servidor/manifest.json`) y pulsa **Validar e instalar**.
3. Vuelve al inicio: la biblioteca se carga sola.

Solo se aceptan URLs `https://` (o `http://` para servidores locales como `127.0.0.1`). El tráfico HTTP externo está bloqueado por política de seguridad de red.

## Arquitectura

```
app/src/main/java/com/juanking16/stremioplayer/
├── Models.kt            # Modelos tipados (Addon, CatalogItem, StreamSource…)
├── AddonRepository.kt   # Red + persistencia + búsqueda paralela
├── AnimeClassifier.kt   # Clasificación anime estricta
├── SearchUtils.kt       # Normalización y similitud de títulos
├── MagnetBuilder.kt     # Construcción de magnets (puro, testeable)
├── TorrentEngine.kt     # jlibtorrent: secuencial, piezas, cancelación, limpieza
├── TorrentHttpServer.kt # Servidor local Range → piezas del torrent
├── MainViewModel.kt     # Estado único (StateFlow) y navegación por pantallas
├── MainActivity.kt      # Actividad fina + raíz de navegación
└── ui/                  # Brand, Home, Detalle, Ajustes, Reproductor, componentes
```

Tests unitarios en `app/src/test` (búsqueda, clasificación anime, magnets).

## Nota legal

Juanxian es un cliente de complementos: no aloja ni distribuye contenido. Usa solo complementos y fuentes cuyo contenido tengas derecho a reproducir. La marca Juanxian es propia; este proyecto no está afiliado a Netflix ni a Stremio.

## Licencia

MIT — ver [LICENSE](LICENSE).

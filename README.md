# Downtify with Android Auto support

Cliente Android de Downtify con navegación completa de biblioteca en Android Auto, carátulas locales y mejoras de reproducción y descargas. La aplicación aparece en el teléfono y en el coche como **Downtify**.

**Proyecto derivado no oficial de [Downtify for Android](https://github.com/henriquesebastiao/downtify-android), creado por [Henrique Sebastião](https://github.com/henriquesebastiao).** La base y gran parte de las funciones pertenecen al proyecto original y sus colaboradores. Esta edición conserva su historial Git y su licencia GPL-3.0. Base utilizada: [`3a1b633`](https://github.com/henriquesebastiao/downtify-android/commit/3a1b633). El servidor es [Downtify](https://github.com/henriquesebastiao/downtify), también del autor original.

Mantenido en esta cuenta por [@merastarchaser](https://github.com/merastarchaser). No es una publicación oficial del autor original ni un cliente del servicio Spotify.

## Funciones de esta edición

| Área | Implementación |
| --- | --- |
| Lanzador de Android Auto | Acceso a la app y su biblioteca sin iniciar una canción manualmente desde el teléfono. |
| Inicio | Favoritos, colecciones recientes, listas favoritas y álbumes recientes. |
| Listas y biblioteca | Playlists, artistas, álbumes y canciones; reproducción en orden, con duplicados de lista conservados. |
| Descargas | Accesos a canciones, listas, álbumes y favoritos disponibles localmente; listas parciales muestran su parte descargada. |
| Búsqueda | Canciones, artistas, álbumes y nombres de listas de la biblioteca sincronizada. |
| Reproductor | Carátula, progreso, controles, favoritos, cola y mini reproductor mediante las superficies de Android Auto. |
| Carátulas offline | Almacenamiento persistente para descargas, lectura de imágenes incrustadas y proveedor local de solo lectura. |
| Streaming móvil | Precarga de hasta 512 KiB de la próxima canción, misma calidad y caché de reproducción, activa también si la precarga general solo usa Wi-Fi. |
| Prioridad de audio | Las miniaturas esperan durante un arranque o rebuffering real; el llenado normal del búfer no bloquea las carátulas. |
| Imágenes con latencia | Peticiones de la misma carátula coordinadas para evitar duplicarlas; límite de 15 segundos por petición. |
| Dirección del servidor | Cambio a otra dirección del mismo servidor, por ejemplo Tailscale, conservando cuenta, biblioteca y descargas. |
| Integridad de descargas | Escrituras en bloques, rutas normalizadas y coordinación entre publicación del archivo, registro y limpieza. |

Se conservan las funciones y pantallas del teléfono de la base de Downtify: sincronización, streaming, descargas, letras, ajustes, temas y controles multimedia. La configuración del servidor permanece en el teléfono.

## Capturas

Las imágenes de demostración proceden de la app ejecutada en un Honor Magic 6 Pro y el [Desktop Head Unit oficial](https://developer.android.com/training/cars/testing/dhu). No son mockups.

| Inicio | Biblioteca |
| --- | --- |
| ![Inicio de Android Auto](docs/android-auto-capturas/02-inicio.png) | ![Biblioteca de Android Auto](docs/android-auto-capturas/08-biblioteca.png) |
| Descargas | Reproductor |
| ![Descargas de Android Auto](docs/android-auto-capturas/13-descargas.png) | ![Reproductor con contenido de demostración](docs/android-auto-capturas/05-reproductor.png) |

[Guía completa y galería de 22 capturas](docs/ANDROID-AUTO-ES.md) · [Listado de cambios](CHANGELOG.md) · [Notas técnicas y validación](docs/android-auto.md).

## Descargar

[APK 0.4.0-auto.2 y checksum](https://github.com/merastarchaser/downtify-with-android-auto-support/releases/tag/v0.4.0-auto.2). El APK no contiene cuentas ni música; cada instalación vincula su propio servidor. Consulta las notas de firma de la release antes de actualizar otra instalación.

## Instalación y conexión

1. Compila la variante `auto` con `./gradlew :app:assembleAuto` e instala `app/build/outputs/apk/auto/app-auto.apk`. Las notas de [compilación y firma](docs/releasing.md) explican cómo conservar actualizaciones compatibles.
2. Abre Downtify en el teléfono y vincula tu propio servidor mediante QR, código o el inicio de sesión compatible con tu servidor.
3. Espera a que se sincronice la biblioteca. Para escuchar offline, descarga las colecciones que necesites.
4. Para un APK instalado fuera de una tienda admitida por Android Auto, activa **Fuentes desconocidas** en los ajustes de desarrollador de **Android Auto** y habilita Downtify en **Personalizar lanzador**. Es un ajuste distinto del permiso de Android para instalar APK. [Documentación de Google](https://developer.android.com/training/cars/testing#unknown-sources).
5. Conecta Android Auto y abre Downtify desde el menú del coche.

Esta variante utiliza `com.henriquesebastiao.downtify.auto`, por lo que puede coexistir con la app oficial. La configuración y las descargas de la instalación oficial son independientes; una app no puede leer automáticamente sus archivos privados. No desinstales una instalación anterior hasta comprobar tu migración.

### Servidor fuera de casa

Con Tailscale, utiliza la IP o el nombre MagicDNS del **servidor** y su puerto, por ejemplo `http://100.x.y.z:8000`, con la VPN activa en el teléfono. Una IP doméstica `192.168.x.x` requiere que la VPN tenga configuradas las rutas correspondientes.

En **Ajustes → Servidor → Cambiar dirección del servidor**, esta edición verifica la identidad del servidor antes de conservar la sesión. La calidad **Original** evita recodificar el archivo y puede consumir más datos que una calidad transcodificada. La velocidad también depende de cobertura, VPN y servidor; la precarga no puede resolver un servidor inaccesible.

## Desarrollo y pruebas

Requisitos: Java **21**, Android SDK con plataforma **37**, servidor compatible con el contrato móvil de Downtify. El mínimo Android de la app es API 26; Android Auto tiene sus propios requisitos.

```bash
./gradlew spotlessCheck detekt
./gradlew :core:data:testDebugUnitTest :core:player:testDebugUnitTest :app:testDebugUnitTest
./gradlew :app:lintAuto :app:assembleAuto
```

La validación local de la implementación encontró **339 pruebas: 337 ejecutadas sin fallos y 2 omitidas**. Es el resultado registrado del 22 de noviembre de 2026, no una garantía sobre cualquier dispositivo ni una afirmación de que cada prueba posterior haya pasado. GitHub Actions vuelve a ejecutar las comprobaciones para cada cambio.

Las pruebas con LTE y Tailscale incluyeron dos canciones sin archivo offline: arranques de aproximadamente 3,52 y 2,46 segundos en Original. También se verificó reproducción con Wi-Fi y datos desactivados. Son observaciones de esas sesiones con el emulador oficial; quedan por validar las particularidades de cada autoradio, conexión inalámbrica y botones del volante.

## Contribuciones y protección de main

- Los colaboradores trabajan en ramas o forks y presentan un PR.
- Todo el código tiene como único CODEOWNER a **@merastarchaser**; los PR de colaboradores necesitan su aprobación.
- El propietario tiene una excepción personal que permite `git push` directo a `main` sin PR.
- Una regla independiente, sin excepciones, bloquea **force push y eliminación de `main`**, también para el propietario.

Consulta [CONTRIBUTING.md](CONTRIBUTING.md) y [las reglas documentadas](docs/REPOSITORY-GOVERNANCE.md).

## Créditos y licencia

- Aplicación original: [henriquesebastiao/downtify-android](https://github.com/henriquesebastiao/downtify-android).
- Autor original: [Henrique Sebastião](https://github.com/henriquesebastiao) y [colaboradores](https://github.com/henriquesebastiao/downtify-android/graphs/contributors).
- Servidor original: [henriquesebastiao/downtify](https://github.com/henriquesebastiao/downtify).
- Se conservan los créditos de diseño a [PixelPlayer](https://github.com/PixelPlayerHQ/PixelPlayer) y [PixelPlayerOSS](https://github.com/PixelPlayerHQ/PixelPlayerOSS), de theovilardo y sus colaboradores. Consulta el [README original conservado](docs/UPSTREAM-README.md).

**GPL-3.0**, igual que la base original. [Licencia completa](LICENSE). No se incluyen música, cuentas, tokens, direcciones privadas ni claves de firma. Las carátulas comerciales visibles en la captura LTE corresponden a sus titulares; no forman parte de la música distribuida por el proyecto.

# Downtify con Android Auto: instalación y pantallas

Edición derivada de [Downtify for Android](https://github.com/henriquesebastiao/downtify-android), de [Henrique Sebastião](https://github.com/henriquesebastiao). La app aparece como **Downtify**, con identificador `com.henriquesebastiao.downtify.auto`.

## Paso a paso

1. Compila e instala la variante `auto`; consulta [compilación y firma](releasing.md).
2. Abre la app en el teléfono y vincula tu propio servidor con su QR, código o inicio de sesión admitido.
3. Espera la sincronización de canciones, álbumes, listas y favoritos. Descarga las colecciones que quieras escuchar sin servidor.
4. En los ajustes de Android Auto, habilita el modo desarrollador tocando diez veces la información de versión. Activa **Fuentes desconocidas** desde su menú de desarrollador para mostrar apps multimedia instaladas por APK. Esta opción afecta a las apps multimedia de ese origen. [Requisitos de Google](https://developer.android.com/training/cars/testing#unknown-sources).
5. En **Personalizar lanzador**, habilita Downtify, conecta el teléfono al receptor y abre la app desde la cuadrícula.
6. Explora Inicio, Listas, Biblioteca y Descargas. Si abre el reproductor, utiliza la flecha superior izquierda para volver a la colección y después a las pestañas.
7. La lupa busca en la biblioteca sincronizada, incluidos los nombres de listas. El teclado depende de si el coche está estacionado; la entrada de voz la proporciona Android Auto.
8. En el reproductor se encuentran la carátula, progreso, controles, favoritos y cola. Android Auto decide su distribución y el aspecto de la barra de progreso; puede variar por versión y receptor.
9. Para escuchar sin servidor, abre Descargas. Una lista parcial contiene su parte descargada. Espera a que terminen las descargas antes de salir sin conexión.

La búsqueda externa de descubrimiento, las letras y los ajustes administrativos conservan su interfaz de teléfono. El coche usa la biblioteca ya sincronizada.

## Carátulas y contenido offline

Las carátulas de canciones descargadas se guardan en almacenamiento persistente, independiente de la caché temporal. Se aprovecha primero una imagen guardada o incrustada en el audio. Una descarga antigua que nunca almacenó una imagen y carece de carátula incrustada necesita conectar el servidor una vez para completar esa imagen.

La carga de imágenes de Media3 resuelve las copias locales, incluido el primer fotograma, la notificación y las superficies del coche. Los archivos normales y las carpetas elegidas con el selector de Android están contemplados. La publicación del archivo, su registro y la limpieza se coordinan para proteger las descargas recién terminadas.

Las descargas privadas de otra app no son accesibles automáticamente. Si recuperas colecciones desde el servidor, hazlo por Wi-Fi y verifica que estén completas antes de desinstalar la instalación anterior. El APK no contiene tu cuenta ni tu biblioteca.

## Datos móviles y Tailscale

Usa la dirección Tailscale o MagicDNS del servidor, con el puerto correcto y la VPN conectada. Una IP doméstica necesita una ruta de subred de la VPN. En **Ajustes → Servidor → Cambiar dirección del servidor** puedes cambiar la dirección del mismo servidor sin volver a vincularlo; se comprueba su identidad.

En Original se reproduce el archivo del servidor sin otra recodificación. Puede consumir más datos que una copia transcodificada. Si el servidor prepara toda una conversión antes de responder, ese trabajo puede demorar la primera reproducción de esa calidad.

Con Android Auto conectado se precargan hasta 512 KiB de la próxima canción, usando exactamente la calidad y la caché de reproducción. Funciona con datos móviles aunque la precarga general esté limitada a Wi-Fi; puede consumir datos de una canción que finalmente no se escuche. Se cancela al pausar, desconectar el coche o cambiar la siguiente canción. No sustituye una conexión accesible ni garantiza una latencia fija.

Las miniaturas esperan durante el arranque o rebuffering de audio, pero no durante todo su llenado normal del búfer. Las peticiones simultáneas de la misma carátula se coordinan y admiten hasta 15 segundos por petición.

## Referencia de interfaz

Se tomaron como referencia las superficies de biblioteca, listas, descargas, búsqueda, cola y reproducción de Spotify para Android Auto, manteniendo los datos y estilo de Downtify. Se utiliza la biblioteca multimedia compatible con instalación por APK y sus estilos de lista y cuadrícula; las funciones de catálogo, recomendaciones y colaboración propias de Spotify no se implementan aquí.

[Arquitectura multimedia de Google](https://developer.android.com/training/cars/media) · [Estilos de contenido](https://developer.android.com/training/cars/media/create-media-browser/content-styles) · [Spotify en el coche](https://support.spotify.com/us/article/spotify-in-the-car/).

## Galería de pantallas

Todas las imágenes siguientes son capturas de Android Auto ejecutándose con contenido de demostración, tomadas con la primera compilación. La actualización conserva estas vistas y cambia el nombre del lanzador a Downtify. En el coche, la cantidad de filas visibles y la distribución se adaptan a su pantalla. Las flechas laterales desplazan la lista cuando hay más elementos.



### Inicio

Inicio. Acceso a favoritos, listas favoritas, colecciones recientes y álbumes recientes.

![Inicio. Acceso a favoritos, listas favoritas, colecciones recientes y álbumes recientes.](android-auto-capturas/02-inicio.png)

### Listas

Listas. Las carátulas identifican tus playlists.

![Listas. Las carátulas identifican tus playlists.](android-auto-capturas/03-listas.png)

### Canciones de una lista

Canciones de una lista. Cada fila inicia la reproducción desde esa posición.

![Canciones de una lista. Cada fila inicia la reproducción desde esa posición.](android-auto-capturas/04-canciones-lista.png)

### Reproductor ampliado

Reproductor ampliado. Carátula, título, artista, progreso, controles y favorito.

![Reproductor ampliado. Carátula, título, artista, progreso, controles y favorito.](android-auto-capturas/05-reproductor.png)

### Cola

Cola. Las canciones mantienen el orden de la colección elegida.

![Cola. Las canciones mantienen el orden de la colección elegida.](android-auto-capturas/06-cola.png)


### Biblioteca

Biblioteca. Favoritos, artistas, álbumes y canciones. Desplaza la lista para ver su última fila.

![Biblioteca. Favoritos, artistas, álbumes y canciones. Desplaza la lista para ver su última fila.](android-auto-capturas/08-biblioteca.png)

### Artistas

Artistas. Abre uno para recorrer sus canciones.

![Artistas. Abre uno para recorrer sus canciones.](android-auto-capturas/09-artistas.png)

### Álbumes

Álbumes. Cuadrícula con carátula y artista del álbum.

![Álbumes. Cuadrícula con carátula y artista del álbum.](android-auto-capturas/10-albumes.png)

### Canciones del álbum

Canciones del álbum. Orden del disco y acceso a reproducción aleatoria.

![Canciones del álbum. Orden del disco y acceso a reproducción aleatoria.](android-auto-capturas/11-canciones-album.png)

### Favoritos

Favoritos. Canciones que te gustan en la biblioteca sincronizada.

![Favoritos. Canciones que te gustan en la biblioteca sincronizada.](android-auto-capturas/12-favoritos.png)

### Descargas

Descargas. Navegación por archivos locales completos.

![Descargas. Navegación por archivos locales completos.](android-auto-capturas/13-descargas.png)

### Descargas, parte inferior

Descargas, parte inferior. Acceso a favoritos que también están descargados.

![Descargas, parte inferior. Acceso a favoritos que también están descargados.](android-auto-capturas/13b-descargas-favoritos.png)

### Canciones descargadas

Canciones descargadas. Reproduce directamente desde el teléfono.

![Canciones descargadas. Reproduce directamente desde el teléfono.](android-auto-capturas/14-canciones-descargadas.png)

### Búsqueda escrita

Búsqueda escrita. El ejemplo encuentra Neon Skyline con el servidor de pruebas apagado.

![Búsqueda escrita. El ejemplo encuentra Neon Skyline con el servidor de pruebas apagado.](android-auto-capturas/15-busqueda.png)

### Resultados

Resultados. Elige una canción, álbum, artista o lista coincidente.

![Resultados. Elige una canción, álbum, artista o lista coincidente.](android-auto-capturas/16-resultados.png)

### Listas descargadas

Listas descargadas. Presenta la parte local de las listas de la biblioteca.

![Listas descargadas. Presenta la parte local de las listas de la biblioteca.](android-auto-capturas/17-listas-descargadas.png)

### Álbumes descargados

Álbumes descargados. En el ejemplo, After Hours está disponible en el teléfono.

![Álbumes descargados. En el ejemplo, After Hours está disponible en el teléfono.](android-auto-capturas/18-albumes-descargados.png)

### Favoritos descargados

Favoritos descargados. Muestra los favoritos que tienen una copia completa local.

![Favoritos descargados. Muestra los favoritos que tienen una copia completa local.](android-auto-capturas/19-favoritos-descargados.png)

### Todas las canciones

Todas las canciones. Catálogo sincronizado y reproducción desde cualquier fila.

![Todas las canciones. Catálogo sincronizado y reproducción desde cualquier fila.](android-auto-capturas/20-todas-las-canciones.png)

### Reproducción offline

Reproducción offline. Inicio de una canción local con el servidor de demostración apagado.

![Reproducción offline. Inicio de una canción local con el servidor de demostración apagado.](android-auto-capturas/21-reproduccion-offline.png)

### Streaming

Streaming. Canción sin descarga local, reproducida desde el servidor.

![Streaming. Canción sin descarga local, reproducida desde el servidor.](android-auto-capturas/22-streaming-servidor.png)


## Validación registrada

Las capturas de demostración se obtuvieron ejecutando el APK en un Honor Magic 6 Pro con Android 17, Android Auto 18.0.664264 y el Desktop Head Unit oficial, a 1280 × 720. Las imágenes se tomaron en noviembre de 2026; algunas muestran el nombre previo Downtify Auto. Las vistas siguen usando el mismo proveedor de biblioteca. Se omitieron las capturas que mostraban un fondo personal del dispositivo.

Se registraron 339 pruebas: 95 de datos, 55 de reproducción y 189 de la app; 337 ejecutadas sin fallos y 2 omitidas. También pasaron lintAuto, detekt y spotlessCheck. Incluyen arranque sin Activity, búsqueda, listas con duplicados, catálogos grandes, aislamiento de imágenes entre cuentas, carátulas persistentes, conservación de calidad, escrituras en bloques y protección frente a limpieza con una instantánea antigua.

La última captura utiliza música real como prueba de streaming: Never Too Late no tenía un archivo offline, se reprodujo por LTE y Tailscale en Original y arrancó en unos 2,46 segundos. Otra muestra sin descarga offline arrancó en 3,52 segundos. La reproducción local se comprobó con Wi-Fi y datos móviles desactivados. Estas cifras describen esas sesiones, no una garantía de rendimiento en otros recorridos.

![Prueba real de streaming por LTE, sin archivo offline](android-auto-capturas/23-streaming-movil-original.png)

El servidor reproducible [android-auto-fixture.py](../scripts/android-auto-fixture.py) genera audio sintético y carátulas de demostración. Consulta [las notas técnicas](android-auto.md) para la comprobación con receptor real, conexión inalámbrica, botones del volante e interrupciones por llamadas.

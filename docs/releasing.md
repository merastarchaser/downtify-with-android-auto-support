# Compilación y publicación de esta edición

Esta edición deriva de [Downtify for Android](https://github.com/henriquesebastiao/downtify-android), de Henrique Sebastião. El producto se muestra como Downtify y la variante distribuida es **auto**, con identificador `com.henriquesebastiao.downtify.auto`.

## Compilar

Utiliza Java 21, el Android SDK y `local.properties` con `sdk.dir` apuntando al SDK de tu máquina:

```bash
./gradlew spotlessCheck detekt
./gradlew :core:data:testDebugUnitTest :core:player:testDebugUnitTest :app:testDebugUnitTest
./gradlew :app:lintAuto :app:assembleAuto
```

El APK se genera en `app/build/outputs/apk/auto/app-auto.apk`. Es una compilación con R8 y reducción de recursos. La variante `release` conserva la identidad original de la base; para distribuir esta edición usa `auto`.

## Firma y compatibilidad

Android solo actualiza una instalación si coinciden identificador y clave de firma. La firma del autor original no está disponible en este proyecto. Una compilación local sin clave configurada utiliza la clave de desarrollo local, por lo que otra máquina puede producir una firma diferente.

Para una clave propia mantenida fuera de Git, el proceso de compilación admite estas variables:

```bash
export DOWNTIFY_KEYSTORE_FILE=/ruta/privada/release.jks
export DOWNTIFY_KEYSTORE_PASSWORD='valor-configurado-localmente'
export DOWNTIFY_KEY_ALIAS='alias-configurado-localmente'
export DOWNTIFY_KEY_PASSWORD='valor-configurado-localmente'
./gradlew :app:assembleAuto
```

No publiques la clave ni sus contraseñas. Usar otra clave no permite actualizar las instalaciones existentes. La publicación inicial 0.4.0-auto.2 conserva la firma local de la compilación probada; no es una firma del autor original. Su certificado SHA-256 es `ad84d2b02bda8b0cb06d5421a26c962a5bc09a4ef2c69827b57b9d0db08c37a2`.

## Publicar una versión

1. Actualiza versión base, sufijo de la variante auto y versionCode, cuando corresponda. No reduzcas versionCode al actualizar una instalación.
2. Incorpora el cambio a main mediante un PR aprobado, o mediante el push normal autorizado del propietario.
3. Compila, verifica la firma con `apksigner verify --print-certs`, prueba el APK y genera su SHA-256.
4. Crea manualmente una release con el tag de la versión completa, por ejemplo `v0.4.0-auto.2`, apuntando al commit correspondiente.
5. Adjunta el APK y su checksum. GitHub proporciona también el código fuente de ese tag.

No hay un workflow que publique automáticamente ni se han subido claves de firma a GitHub. CI compila el APK para comprobar el código, pero una firma generada por un runner temporal no sirve como actualización de la distribución instalada.

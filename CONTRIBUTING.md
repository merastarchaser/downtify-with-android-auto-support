# Contribuir

Este proyecto deriva de [henriquesebastiao/downtify-android](https://github.com/henriquesebastiao/downtify-android). Conserva sus créditos, licencia y contratos de servidor.

1. Crea una rama o un fork a partir de main.
2. Implementa el cambio con sus pruebas y documentación pertinentes, conservando las pantallas y funciones del teléfono.
3. Ejecuta `./gradlew spotlessCheck detekt :core:data:testDebugUnitTest :core:player:testDebugUnitTest :app:testDebugUnitTest :app:lintAuto :app:assembleAuto`.
4. Abre un PR a main, describe el problema, el resultado y las pruebas. Se solicita revisión a **@merastarchaser**.
5. Resuelve las conversaciones y obtén aprobación del CODEOWNER. Un cambio posterior invalida aprobaciones anteriores.

Solo **@merastarchaser** tiene una excepción personal de push directo. Las reglas de integridad de main se aplican también al propietario: no se permite force push ni eliminación. GitHub no permite aprobar un PR propio; el propietario puede utilizar su excepción para un push normal o revisar PR cuyo autor sea otra persona.

No publiques cuentas, tokens, música, configuraciones de servidor, claves de firma ni capturas con información personal. El servidor de pruebas utiliza exclusivamente datos sintéticos. Los workflows de PR no deben recibir claves de publicación ni ejecutar código de terceros con secretos.

Las convenciones de arquitectura están en [CLAUDE.md](CLAUDE.md). Las instrucciones del proyecto original se conservan como [referencia histórica](docs/UPSTREAM-CLAUDE.md).

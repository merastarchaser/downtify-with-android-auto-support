# Gobierno del repositorio

Propietario y único CODEOWNER: [@merastarchaser](https://github.com/merastarchaser).

## Dos reglas para main

1. **Main: PR and owner approval**: los colaboradores necesitan PR, una aprobación del CODEOWNER, conversaciones resueltas y el check Lint and test. Las aprobaciones se descartan cuando cambia el código. Solo la cuenta propietaria tiene bypass de esta regla para hacer push normal sin PR.
2. **Main: no force push or deletion**: bloquea actualizaciones que no sean fast-forward y la eliminación de main. No tiene actores de bypass, incluido el administrador.

Separar ambas reglas evita que la excepción del propietario a las revisiones permita también borrar o reescribir main. Las condiciones apuntan a `refs/heads/main`. Los archivos de [.github/rulesets](../.github/rulesets) contienen la configuración aplicada; las reglas del servidor de GitHub son las que la hacen efectiva, no los archivos por sí solos.

El propietario conserva la administración del repositorio y puede modificar sus reglas. Los colaboradores no pueden cambiar CODEOWNERS ni la documentación de reglas en main sin la aprobación requerida.

## Comprobación

En GitHub abre **Settings → Rules → Rulesets** y comprueba que ambas reglas estén Active. La segunda debe tener la lista de excepciones vacía. En **Code → .github/CODEOWNERS**, todas las rutas deben pertenecer a @merastarchaser.

Por CLI, con acceso al repositorio:

```bash
gh api repos/merastarchaser/downtify-with-android-auto-support/rulesets
gh api repos/merastarchaser/downtify-with-android-auto-support/rules/branches/main
```

No se prueban bloqueos con un force push o una eliminación real de main. Un dry run de Git no verifica todos los controles del servidor. La comprobación lee las reglas activas y confirma su configuración.

## Configuración publicada

- [Regla de integridad de main](https://github.com/merastarchaser/downtify-with-android-auto-support/rules/29438423): activa y sin bypass.
- [Regla de PR y aprobación](https://github.com/merastarchaser/downtify-with-android-auto-support/rules/29438424): activa, con la excepción personal del usuario propietario.
- La publicación inicial se hizo con las reglas ya activas. GitHub aceptó el push normal del propietario y registró el bypass de su check pendiente.

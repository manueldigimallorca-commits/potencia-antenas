---
name: CI/CD y release del APK
description: GitHub Actions sin Android Studio, firma con keystore en secretos, versionCode automático y descarga fija desde Releases
---

# CI/CD y release del APK

## Flujo

`.github/workflows/build-release.yml`:

1. `push` a `main`, tags `v*`, PR y `workflow_dispatch`.
2. JDK 21 + `gradle/actions/setup-gradle`.
3. Decodifica `KEYSTORE_BASE64` a `release.keystore` y exporta
   `KEYSTORE_FILE`.
4. `./gradlew testDebugUnitTest` y `./gradlew assembleRelease`.
5. Renombra el APK a `potencia-antenas.apk`.
6. Publica en Releases:
   - push a `main` → release móvil con tag `latest`;
   - tag `vX.Y.Z` → release de esa versión.
7. URL estable:
   `https://github.com/<usuario>/<repo>/releases/latest/download/potencia-antenas.apk`

## Secretos necesarios

| Secreto | Contenido |
|---|---|
| `KEYSTORE_BASE64` | keystore codificado en base64 |
| `KEYSTORE_PASSWORD` | contraseña del almacén |
| `KEY_ALIAS` | alias de la clave |
| `KEY_PASSWORD` | contraseña de la clave |

Generarlos con `scripts/create-keystore.ps1` (Windows) o
`scripts/create-keystore.sh`. El keystore y las contraseñas **nunca** se suben al
repo (`keystore/` está en `.gitignore`).

## Versionado

- `versionCode` = `github.run_number` (monótono).
- `versionName` = `vX.Y.Z` si es tag, si no `1.0.<run_number>`.
- Firma estable obligatoria para actualizar sin desinstalar. Si se pierde el
  keystore, hay que desinstalar (y se pierden los datos).

## Reglas

- No cambiar `applicationId` (`com.manuelcoso.potenciaantenas`).
- No usar `--no-daemon` en local si se quiere velocidad; en CI sí.
- Mantener el nombre del asset (`potencia-antenas.apk`) para que la URL fija
  siga funcionando.
- Si no hay secretos, Gradle firma con debug y el workflow avisa: sirve para
  probar, no para actualizar.
- Repo privado: la descarga del asset exige sesión de GitHub, así que para usar
  la URL fija desde el móvil el repo debe ser público.

## Comandos útiles

```bash
./gradlew testDebugUnitTest        # tests
./gradlew assembleRelease          # APK firmado (si hay variables de entorno)
./gradlew assembleDebug            # APK de depuración
```

Variables de entorno que lee `app/build.gradle.kts`:
`KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`,
`VERSION_CODE`, `VERSION_NAME`.

## Diagnóstico

- Firma: `apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk`.
- Si `base64 --decode` falla, regenerar el secreto con `-w 0` (sin saltos).
- Si el APK no se actualiza encima: comprobar que el keystore es el mismo y que
  `versionCode` aumentó.

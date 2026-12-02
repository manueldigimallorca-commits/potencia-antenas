# Publicar en GitHub y configurar la firma

Objetivo: que cada push a `main` compile un APK firmado y lo deje en

```
https://github.com/<usuario>/<repo>/releases/latest/download/potencia-antenas.apk
```

## 1. Crear el repositorio

1. Entra en <https://github.com/new>.
2. Nombre sugerido: `potencia-antenas`.
3. Visibilidad: **Public**.

   > Es importante que sea público: la descarga directa de un asset de Release en
   > un repo privado exige tener sesión iniciada en GitHub, lo que rompe la
   > comodidad de abrir el enlace desde el móvil. Los minutos de Actions en repos
   > públicos son ilimitados.

4. No marques "Add a README" ni licencia: el repo debe estar vacío.

## 2. Subir el código

Desde la carpeta del proyecto:

```powershell
.\scripts\publish.bat https://github.com/TU_USUARIO/potencia-antenas.git
```

Si tu PowerShell permite scripts, también vale
`.\scripts\publish.ps1 -Remote ...`. Si aparece un error de *ExecutionPolicy*,
usa el `.bat` o ejecuta con `-ExecutionPolicy Bypass`.

Si prefieres hacerlo a mano:

```powershell
git init
git add .
git commit -m "Potencia Antenas: app inicial"
git branch -M main
git remote add origin https://github.com/TU_USUARIO/potencia-antenas.git
git push -u origin main
```

Git pedirá autenticación. Lo más sencillo es usar **GitHub Desktop** o un
**Personal Access Token** como contraseña (Git Credential Manager suele abrir el
navegador automáticamente).

## 3. Generar el keystore

La firma estable es lo que permite instalar una versión nueva encima de la
anterior sin desinstalar ni perder datos.

```powershell
.\scripts\create-keystore.bat
```

Si tu PowerShell permite scripts, también vale `.\scripts\create-keystore.ps1`.

El script:

- crea `keystore/release.keystore` (ignorado por git),
- genera una contraseña aleatoria,
- guarda en `keystore/SECRETOS.txt` los 4 valores para GitHub.

**Haz copia de seguridad de la carpeta `keystore/`** (por ejemplo, en un
gestor de contraseñas o una unidad cifrada). Si se pierde, no podrás actualizar
la app: habrá que desinstalarla y se perderán las rutas guardadas.

## 4. Añadir los secretos

En el repo: **Settings → Secrets and variables → Actions → New repository
secret**. Crea estos cuatro:

| Nombre | Valor |
|---|---|
| `KEYSTORE_BASE64` | contenido de `KEYSTORE_BASE64.txt` (una sola línea) |
| `KEYSTORE_PASSWORD` | `KEYSTORE_PASSWORD` de `SECRETOS.txt` |
| `KEY_ALIAS` | `KEY_ALIAS` de `SECRETOS.txt` |
| `KEY_PASSWORD` | `KEY_PASSWORD` de `SECRETOS.txt` |

No subas el keystore al repositorio.

## 5. Lanzar la primera compilación

Cualquier push a `main` dispara el workflow. También puedes ir a **Actions →
Build y release → Run workflow**.

Comprueba:

1. El job termina en verde.
2. En **Releases** aparece `Última versión` con `potencia-antenas.apk`.
3. El enlace `releases/latest/download/potencia-antenas.apk` descarga el APK.

Si no hay secretos configurados, el workflow avisa y firma con debug: el APK
funciona, pero cada compilación usa una clave distinta y no se puede actualizar
encima. Configura los secretos cuanto antes.

## 6. Instalar en el móvil

1. Abre la URL del APK en Chrome.
2. Acepta "Descargar de todos modos" si aparece.
3. Al abrir el archivo, permite instalar apps desconocidas para Chrome.
4. Si Play Protect avisa, pulsa **Instalar de todos modos**.

## 7. Actualizar

Abre el mismo enlace y instala. El `versionCode` se incrementa en cada ejecución
(`github.run_number`), así que Android acepta la actualización. Los datos se
conservan porque la firma no cambia.

## 8. Publicar una versión con nombre

Opcional, para tener releases etiquetadas:

```powershell
git tag v1.0.0
git push origin v1.0.0
```

El workflow publicará una release `v1.0.0`. La URL `latest` seguirá apuntando a
la release más reciente y el asset se llama igual, así que el enlace de descarga
no cambia.

## Problemas frecuentes

| Síntoma | Causa / solución |
|---|---|
| `base64: invalid input` | El secreto tiene saltos de línea. Regenera con `-w 0` (el script ya lo hace). |
| "App no instalada" al actualizar | Firmas distintas (keystore perdido o build de debug). Desinstala y vuelve a instalar. |
| El APK no aparece en Releases | El workflow falló en tests o compilación; revisa el log del job. |
| Release `latest` no se actualiza | Comprueba que el push va a `main` y que el workflow tiene `contents: write`. |
| La descarga pide login | El repo es privado. Hazlo público. |

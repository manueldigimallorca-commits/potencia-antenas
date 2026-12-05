# Potencia Antenas

App Android personal para **mapear la cobertura móvil real (Digi por defecto) en
España** mientras conduces: registra RSRP/RSRQ/SINR de 4G LTE y 5G NR (SA/NSA), los pinta en un
mapa vectorial y exporta la sesión a CSV, GeoJSON, un mapa HTML interactivo o un
informe PDF.

Sin backend, sin cuentas, sin Google Maps y sin compilar en tu PC: GitHub Actions
genera el APK firmado y lo deja en una URL fija de Releases.

## Qué hace

- **Grabación en segundo plano** con notificación permanente (pantalla apagada
  incluida).
- **Muestreo configurable** cada 1–10 s y con una distancia mínima de 0–100 m.
- **Lectura de la celda real**: RSRP, RSRQ, SINR/RSSNR, nivel, PCI,
  EARFCN/NR-ARFCN, banda (B3, B20, B28, n78…), operador y SIM.
- **Mapa en vivo** con tu ubicación real (marcador + halo de precisión) y una
  **huella continua coloreada por calidad**, filtro "solo zonas débiles", puntos
  opcionales y selector **Calles / Mapa / Satélite**. Las calles detalladas de
  Esri vienen activadas por defecto para ver bien las vías al ampliar.
- **Dual-SIM**: prioriza la SIM cuyo operador contenga "Digi" (configurable).
  Para medir exclusivamente un operador, selecciónalo y desactiva «Permitir
  otros operadores». Una sesión mixta indica los operadores realmente medidos.
- **Historial de rutas** con distancia y duración; al abrir una sesión ves el
  mapa a pantalla completa. La imagen PNG y el PDF son minimalistas; los datos
  completos quedan en CSV/GeoJSON.
- **Exportación** CSV, GeoJSON, **imagen PNG** (para WhatsApp), mapa HTML
  interactivo e informe PDF. La vista principal de una sesión es solo el mapa;
  los porcentajes y tablas no se muestran ahí.
- **Modo simulación**: ruta ficticia alrededor de tu última ubicación para
  probar sin moverte y en cualquier lugar.
- **Medición puntual**: lectura en directo en un local o desde un punto fijo.
  La prueba de 30 segundos resume las lecturas nuevas por SIM y tecnología.

Escala RSRP:

| Calidad | RSRP |
|---|---|
| Excelente | ≥ −80 dBm |
| Buena | −81 a −95 dBm |
| Regular | −96 a −110 dBm |
| Crítica | < −110 dBm |

## Requisitos

- Móvil con **Android 12 o superior** (probado con Android 16). minSdk 31.
- SIM de Digi (o la que quieras medir).
- Cuenta de GitHub (repo público para descargar el APK sin iniciar sesión).

## Instalar desde el móvil

Una vez publicado el repo:

```
https://github.com/<TU_USUARIO>/<TU_REPO>/releases/latest/download/potencia-antenas.apk
```

Ábrelo en el navegador del móvil, permite instalar desde esa fuente y, si Play
Protect avisa, elige **Instalar de todos modos**. Las actualizaciones se hacen
abriendo el mismo enlace: se instala encima y conserva los datos (siempre que la
firma sea la misma).

## Publicar el proyecto (una sola vez)

Guía detallada: [`docs/GITHUB_SETUP.md`](docs/GITHUB_SETUP.md).

Resumen:

1. Crea un repo **público** vacío en GitHub.
2. Sube el código:
   ```powershell
   .\scripts\publish.bat https://github.com/TU_USUARIO/TU_REPO.git
   ```
   (o `.\scripts\publish.ps1 -Remote ...` si tu PowerShell permite scripts)
3. Genera el keystore y los secretos:
   ```powershell
   .\scripts\create-keystore.bat
   ```
   Añade los 4 valores que imprime a *Settings → Secrets and variables → Actions*.
4. Haz un push a `main` (o lanza el workflow a mano). En 3–5 minutos tendrás el
   APK en Releases.

## Uso

1. Abre la app y concede **ubicación precisa**, **estado del teléfono** y
   notificaciones.
2. En **Ajustes** revisa intervalo (2 s), distancia (10 m), operador preferido
   ("Digi") y, si quieres probar, activa **Modo simulación**.
3. En **Mapa en vivo** pulsa **Grabar ruta** y empieza a conducir.
4. Al terminar, pulsa **Detener**. La ruta aparece en **Sesiones**.
5. Abre una sesión para ver el **mapa a pantalla completa** con la ruta
   coloreada, la leyenda y los filtros para localizar calles y zonas con mala
   cobertura. El icono **Compartir** genera una **imagen PNG** lista para
   WhatsApp; el menú permite PDF, HTML, CSV y GeoJSON.

Para comprobar un punto fijo, abre **Medir señal** desde el mapa. Verás el
operador, la tecnología, la banda y las métricas que Android exponga. Puedes
medir durante 30 segundos y compartir la mediana, la peor lectura y el número
de lecturas nuevas. La prueba usa el operador configurado en Ajustes y se
interrumpe al salir de la pantalla. No crea una sesión ni guarda ubicación.

Consejos:

- Si el móvil mata la app en segundo plano (Xiaomi, Samsung, etc.), desactiva la
  optimización de batería para Potencia Antenas. No es necesario para el
  funcionamiento normal, pero ayuda en rutas largas.
- El GPS necesita cielo abierto para fijar. En interiores no habrá puntos.
- La primera muestra puede tardar unos segundos.

## Cómo funciona

```
UI (Compose) → ViewModel → SessionRepository → Room
                    ↑
        TrackingController (StateFlow)
                    ↑
    TrackingService (FGS location)
      ├── LocationManager (GPS/red)
      └── TelephonyCollector (TelephonyCallback + CellInfo)
```

- Sin Google Play Services: la ubicación usa `LocationManager` del sistema.
- Mapas: **Esri World Street Map** por defecto (calles detalladas hasta zoom
  19), **OpenFreeMap Liberty** como mapa vectorial opcional y satélite **Esri
  World Imagery**. Ninguno necesita API key.
- El PNG y el PDF usan el mapa de calles Esri; el HTML muestra una imagen
  estática de ese mapa y permite activar el interactivo.
- Los informes HTML usan **MapLibre GL JS** (BSD-3-Clause) incrustado en el APK:
  el archivo compartido funciona sin CDN, solo pide teselas al abrirlo.
- El PDF se compone en el móvil con el mapa estático generado por MapLibre.
- Persistencia: Room (sesiones + muestras crudas) y DataStore (ajustes).
- Agregación al vuelo con `SessionStats`; nada de datos derivados obsoletos.
- La app **no envía datos a ningún servidor**.

## Desarrollo

No hace falta Android Studio; el proyecto está pensado para CI. Si quieres
compilar en local necesitas JDK 17+ y el SDK de Android 35:

```powershell
$env:JAVA_HOME = "C:\ruta\al\jdk-21"
$env:ANDROID_HOME = "C:\ruta\al\android-sdk"
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleDebug
```

Documentación para agentes:

- [Guía visual de la app y los informes](docs/DISENO.md).

- [`AGENTS.md`](AGENTS.md) — constitución y reglas.
- [`.opencode/skills/`](.opencode/skills) — skills de telefonía, ubicación,
  mapas/almacenamiento y CI/CD.

## Limitaciones conocidas

- **5G NSA**: algunos fabricantes no exponen `CellInfoNr` aunque el icono 5G
  aparezca. La app mostrará LTE en esos casos; no inventa métricas.
- No se puede leer la potencia de transmisión del móvil (Android no lo permite).
- El mapa necesita internet para las teselas (Esri Street, OpenFreeMap o
  satélite Esri). Los datos se graban igualmente sin conexión.
- No se descargan mapas offline en masa; MapLibre cachea solo lo visitado.
- El APK se actualiza manualmente desde Releases; Play Protect avisará.
- La detección SA/NSA es heurística. Una medición NR con LTE registrada en la
  misma SIM se etiqueta como NSA. Las mediciones de una celda LTE se muestran
  como LTE.

## Estructura

```
app/src/main/java/com/manuelcoso/potenciaantenas/
  domain/      umbrales, bandas, geo, paleta (Kotlin puro)
  data/        Room, repositorios, ajustes, estadísticas
  telephony/   lectura de celdas y selección de SIM
  location/    LocationManager del framework
  service/     foreground service + estado compartido
  simulation/  ruta ficticia alrededor de tu ubicación
  export/      CSV, GeoJSON, HTML interactivo, PDF
  ui/          pantallas Compose y mapa MapLibre
```

## Privacidad

Todo se guarda en el almacenamiento privado de la app. Las exportaciones solo se
comparten cuando tú abres el menú de compartir. No hay analítica, publicidad ni
telemetría propia. Si tienes activada la copia de seguridad de Android, el
sistema puede incluir la base de datos en tu copia de Google.

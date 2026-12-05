---
name: potencia-antenas-field-test
description: Validate Potencia Antenas recordings on Android and check map and export regressions after changes to SIM selection, recording, routes or report rendering.
---

# Pruebas de campo de Potencia Antenas

Usa primero los tests JVM del repositorio para la lógica reproducible. Las pruebas de telefonía, segundo plano y legibilidad requieren observar el APK en un móvil. Anota el commit o versión del APK, modelo, versión de Android, SIM de datos, operador preferido e intervalo. Usa el modo simulación para las comprobaciones visuales y recorre una ruta real para validar radio y GPS. Configura los ajustes y manipula el móvil con el vehículo parado.

| Prueba | Resultado esperado |
|---|---|
| Una SIM Digi y luego Digi con otra SIM activa | Con Digi como preferida, alternar tráfico entre las líneas no cambia la atribución de una lectura válida de Digi. Comprueba operador, SIM, tipo de red y banda en el CSV. Si Android solo expone LTE, la medición se identifica como LTE. |
| Móvil con una sola SIM de otro operador | Con Digi preferida y «Permitir otros operadores» activo, las muestras identifican la SIM y su operador real. Con la opción desactivada, esas posiciones quedan sin datos de radio. Al seleccionar el operador de esa SIM, se vuelve a medir con normalidad. |
| Sesión con dos operadores medidos | El historial indica «Varios operadores», el detalle y los informes incluyen sus nombres y cada fila del CSV conserva el suyo. |
| Pantalla apagada y parada desde la notificación | La sesión sigue acumulando muestras con una ubicación válida. Al detener, el total coincide con las filas del CSV excluida la cabecera. La sesión queda cerrada y vuelve a abrirse desde el historial. |
| Grabación activa y borrado en Ajustes | El botón de borrado queda deshabilitado. La sesión activa y su ruta siguen visibles al regresar al mapa. |
| Autovía a un intervalo de 10 s y un tramo sin GPS | La línea mantiene los tramos consecutivos plausibles y deja un corte en el hueco grande. Con una sesión larga, compara los tramos críticos con los datos exportados. |
| Detalle de una sesión sin red | La ruta se dibuja sobre el fondo básico aunque las calles no estén disponibles. Comprueba también Calles, Mapa y Satélite con red. |
| Simulación y exportación | El historial, el detalle y los informes PNG, PDF y HTML indican Simulación. El CSV conserva el indicador por muestra. |
| Medición puntual en un local | «Medir señal» muestra operador, banda, tecnología y la antigüedad de la última lectura sin crear una sesión. Durante 30 segundos solo cuentan mediciones nuevas. El resumen separa las SIM y tecnologías. Sal de la pantalla durante otra prueba y comprueba que se cancela. |
| Imagen enviada por WhatsApp, PDF y HTML | Coinciden operador, muestras, distancia, duración y unidades. El PNG se lee al abrirlo en el móvil, el PDF cabe en una página, y el HTML conserva su vista estática si falla la vista interactiva. La leyenda explica los tramos grises y el crédito cartográfico aparece una sola vez. |

Usa Android 16 con una SIM Digi como referencia inicial. Completa la matriz con
las versiones de Android de los compañeros. Prioriza un móvil con un operador
distinto y, si alguno lo tiene, otro con doble SIM o eSIM.

Para cambios visuales, usa la misma ruta simulada y compara claro, oscuro y
letra ampliada. Revisa «Buscando GPS», «Sin datos» y «Guardando» en el APK.
Comprueba que brújula, centrado, selector y filtros no se superponen. Si cambia
la exportación, abre el PNG a tamaño de lectura en WhatsApp y verifica la
leyenda y el resumen contra el PDF y el HTML. Usa [la guía visual](../../../docs/DISENO.md).

Registra cada resultado como observado o pendiente e indica cómo se obtuvo la evidencia. Para un fallo, guarda los pasos mínimos, el ajuste implicado, el resultado esperado y el observado. Usa una simulación o un extracto sin coordenadas si necesitas compartir evidencia fuera del dispositivo.

Para comparar redes, usa sesiones independientes con un operador seleccionado y
la alternativa desactivada. Repite el mismo trayecto en el mismo sentido, con
intervalo y distancia mínima iguales. Registra el modelo y la versión de
Android de cada equipo. Si usas móviles distintos, deja anotada esa diferencia.
Compara tramos coincidentes y agrupa el CSV por operador y tecnología medida.
Registra las muestras sin radio aparte. El RSRP mide potencia recibida y la app
no mide velocidad de descarga, llamadas ni latencia.

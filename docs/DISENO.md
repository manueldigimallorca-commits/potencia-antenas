# Diseño de Potencia Antenas

La app sirve para leer cobertura de un vistazo y localizar los tramos débiles. El mapa tiene prioridad durante la grabación y en el detalle. El verde de marca identifica acciones y encabezados. Los colores de calidad identifican las lecturas y la ruta.

| Elemento | Decisión |
|---|---|
| Superficies | Verde `#0B6B4F`, fondo claro `#F5F8F5`, tarjetas blancas y tintes suaves. El tema oscuro usa superficies neutras y texto claro. Los informes impresos conservan papel blanco. |
| Tipografía | Fuente del sistema. Lectura RSRP grande en `displaySmall` con cifras tabulares. Operador y tecnología en `titleMedium`. Etiquetas secundarias con contraste sobre la superficie. |
| Formas y espaciado | Tarjetas de 20 dp, módulos de 14 dp y márgenes de 12 a 16 dp. Las acciones principales tienen al menos 48 dp de altura. |
| Calidad de señal | Texto junto al punto de color. La paleta cartográfica y los umbrales viven en `SignalPalette` y `SignalThresholds`. Regular conserva el morado `#8E24AA`. |
| Mapa | Halo blanco en la ruta y leyenda compacta. Filtros y centrado cerca del selector de mapa. La brújula mantiene su espacio arriba. |
| Informes | Encabezado de sesión, mapa, leyenda RSRP con unidades y resumen de muestras, distancia y duración. PNG y PDF incluyen una ficha por métrica. Los tres formatos comparten etiquetas, colores y formato visible de distancia y duración. |

## Pantallas

- **En vivo:** mapa amplio con «Grabar ruta» y «Medir señal» al pie. Durante una grabación, mostrar operador y tecnología juntos, un único RSRP y las métricas secundarias. Los estados de búsqueda de GPS, grabación y guardado requieren texto visible.
- **Detalle de ruta:** mapa a pantalla completa con la leyenda y los filtros. Compartir PNG es la acción principal. Exportar a otros formatos y eliminar están en el menú.
- **Medir señal:** lectura en directo y su antigüedad. La prueba de 30 segundos ofrece la mediana, la peor lectura y el número de lecturas nuevas por SIM y tecnología. La acción de compartir genera texto a petición y la prueba queda fuera del historial de rutas.

El tema Compose se define en `ui/theme/Theme.kt`. La interfaz y los informes comparten `design/BrandPalette.kt`, y los informes reutilizan la escala de señal y el formato de `export/ReportStyle.kt`.

## Revisión visual

Usa una misma ruta simulada para capturar «En vivo», el detalle y los informes. Comprueba claro, oscuro y letra ampliada. Verifica que los botones y etiquetas sigan legibles en un móvil estrecho, que los controles del mapa no se tapen y que los tramos débiles se distingan. Abre el PNG en WhatsApp, el PDF a página completa y el HTML tanto en modo estático como interactivo. Las vistas previas de Compose cubren los controles de inicio y la medición puntual.

Consulta la [guía de pruebas de campo](../.opencode/skills/potencia-antenas-field-test/SKILL.md) para validar la radio y el recorrido en un móvil real.

# Bikersgon — v0.1.0 (pruebas)

Primera versión experimental de Android para análisis de rutas en moto. Android 8.0+ (API 26). El código incluye una interfaz WebView local y un motor JavaScript compartido con la vista de prueba HTML. No se requieren claves API ni conexión para analizar rutas.

## Probar ahora
- Abrir `Bikersgon-v0.1.0-prueba.html` en un navegador moderno (Chrome recomendado). Elegir el archivo GPX, XML, KML o KMZ. Si el visor de archivos del teléfono no ejecuta HTML/JavaScript, abrirlo expresamente con el navegador o usar un PC.
- El HTML no captura sensores. La captura preliminar está en el código Android.
- En Android, la importación está habilitada por BuildConfig.TEST_IMPORT solo en `debug` y deshabilitada en `release` (también en el selector nativo).

## Compilar APK de prueba
1. Abrir esta carpeta con Android Studio, con JDK 17, Android SDK 35 y Gradle 8.9. El proyecto usa AGP 8.7.3.
2. Ejecutar `gradle :app:assembleDebug` (o Build APK en Android Studio). El APK quedará en `app/build/outputs/apk/debug/app-debug.apk`.
3. Alternativamente, subir el contenido de esta carpeta (incluida `.github/`) a un repositorio GitHub. El workflow `Bikersgon - APK de pruebas` se ejecuta en push y manualmente; publica el APK como artifact `Bikersgon-v0.1.0-pruebas`.

No se incluye un APK compilado: el entorno de creación no dispone del Android SDK ni Gradle. El build nativo no se ha ejecutado ni validado. No se creó ni modificó ningún repositorio remoto.

## Incluido
- Importación local GPX 1.1, XML Bikersgon y variantes simples de `medicion`/`point`, KML LineString o gx:Track, y KMZ con KML. No se presume que todo XML arbitrario tenga estos campos. GPX con velocidad en m/s; XML Bikersgon en km/h. KML sin tiempos solo permite geometría; altitud únicamente si declara `absolute`.
- Filtro experimental de precisión GPS (15 m cuando consta), saltos aislados y discontinuidades; mediana de cinco muestras para velocidad, altitud e inclinación disponible. No sustituye un algoritmo calibrado con datos reales de moto.
- Pausas candidatas de duración estrictamente superior a 40 s (configurable hacia arriba), radio 35 m y fusión de candidatas cercanas; no se puede probar que haya una caminata con GPX. En intervalos sin muestras no se puede confirmar la inmovilidad. Opción para desactivar.
- Tres eventos independientes de velocidad (descenso 15 km/h), cumbres (ascenso y descenso de 30 m), e inclinación (descenso de 10° si hay datos). Las cumbres usan altura filtrada. No se inventan máximos si faltan datos.
- Detección experimental de regreso al origen: radio 10 m, coincidencias en orden inverso del tramo inicial de hasta 3 minutos. Se informa como candidato, no detiene la captura automáticamente.
- Mapa esquemático con trazado GPS real, marcadores de cerro, velocímetro, pausa e inclinación. Reproducción con 45 s de avance base y 5 s por evento, con destello. El tiempo del video no reproduce proporcionalmente las pausas reales. Exportación WebM si MediaRecorder/captureStream están disponibles; el navegador o WebView puede no soportarlos. No hay cartografía Google ni MP4 nativo.
- Exportación XML depurado con límites de segmento y eventos; KML para visualizar en Google Earth (sin tour de cámara ni marcas de tiempo).
- Captura Android preliminar: GPS con pantalla encendida, orientación y giroscopio muestreados al recibir GPS. El registro se detiene al salir de la Activity. Análisis después de detener, no en vivo; los datos están en memoria hasta exportar, no usar como único registro de una ruta real. La inclinación del teléfono no equivale aún a la inclinación validada de una moto.

## Pendientes para siguientes versiones
Servicio de captura con pantalla apagada, almacenamiento incremental y recuperación, pausa/reanudación y cierre automáticos en vivo, calibración y fusión de sensores, rutas de varios días y XML multietapa, aprendizaje de destinos/tramos finales, recordatorios y cartografía Google 3D con licencias/API. Persistencia e historial de viajes. Exportación de video nativa más robusta.

## Validación realizada en Chromium
Sin errores JS durante importación de los dos GPX del usuario y dos KMZ derivados. Datos personales de las rutas no incluidos en el ZIP. Resultados de referencia con los parámetros por defecto:
- Maipo: 2.510 puntos, 40,97 km, 1 pausa candidata de 59m46s, cumbre 754 m, máxima filtrada 106,24 km/h; regreso cerca del origen (1,16 m), no confirmada detención final.
- 17/05: 15.821 puntos, 294,71 km válidos (1 discontinuidad), 4 pausas candidatas; máximas de velocidad 149,80 / 138,32 / 137,66 km/h; cumbres filtradas 675 / 390 / 334 m.
- KMZ de prueba: 15.821 coordenadas, sin tiempos ni altitudes absolutas, por lo que no se calculan velocidades ni pausas.
- Umbral de pausa sintético: 40 s no cuenta, 41 s sí. Reproducción comprobada con evento de 5 s. Exportación XML/lectura de vuelta comprobada con coordenadas de KMZ.

Los valores pueden diferir del análisis preliminar anterior por los filtros y umbrales nuevos.


## v0.2.0 Android

Reproducción Google Maps normal/híbrido con eventos de 5 s. El WebM sigue siendo esquemático; no exporta imágenes Google. Configurar Maps SDK for Android, billing, clave restringida a cl.bikersgon y SHA-1 de firma. Guardar como secreto Actions MAPS_API_KEY. Opcionalmente usar BIKERSGON_DEBUG_KEYSTORE con base64 de firma debug estable (alias androiddebugkey, contraseñas android); si no, el runner puede cambiar de firma. No publicar claves ni keystores.

Caducidad: 15 días exactos desde UTC de compilación. Validación de fecha HTTPS externa y reloj monotónico durante el mismo arranque. Tras reinicio requiere Internet. No depende del reloj manual del teléfono; no es protección contra APK alterado. Guardar registros antes del vencimiento.

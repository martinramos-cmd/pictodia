# PictoDía ⌚

**Agenda visual en el reloj para personas que no leen la hora o necesitan anticipar su día**
(autismo, TDAH, discapacidad intelectual, demencia). Libre, gratuita y en español.

La familia arma la semana en su móvil con pictogramas de [ARASAAC](https://arasaac.org);
el reloj la guarda, muestra cada día como una "tarta" de colores y avisa con vibración
y voz cuando toca cambiar de actividad.

## Cómo se usa
1. El reloj se vincula al móvil de la madre/padre (app Galaxy Wearable o Wear OS).
2. En la app PictoDía del móvil se arma una plantilla por día de la semana.
3. "Enviar la semana al reloj": llega por Bluetooth o, si el reloj tiene wifi, por internet.
4. El reloj funciona solo toda la semana, aunque pierda la conexión.
5. ¿La terapeuta o el otro progenitor quieren preparar una agenda? **Exportar** →
   mandar el archivo por WhatsApp → **Importar** en el móvil vinculado → enviar.

> ⚠️ **Estado: prototipo inicial, aún no compilado ni probado en un reloj real.**
> Ver [docs/ESPECIFICACION.md](docs/ESPECIFICACION.md) para el plan completo.

## Qué hace falta
- Móvil Android 8+ (para la persona que configura).
- Reloj **Wear OS 3+**: Samsung Galaxy Watch 4 o posterior, Pixel Watch… (40 mm para niños).
- La persona usuaria **no necesita móvil propio**.

## Estructura
| Módulo | Contenido |
|---|---|
| `shared/` | Modelo `Agenda` (semana) / `Plan` (día) / `Actividad`, archivo de exportación, URLs ARASAAC |
| `mobile/` | App del móvil: editor semanal, ARASAAC, envío al reloj, exportar/importar |
| `wear/`   | App del reloj: tarta del día, "ahora / después", avisos con voz |

## Compilar
**Sin instalar nada:** al subir el repositorio a GitHub, la acción `Compilar`
(`.github/workflows/compilar.yml`) pasa los tests y genera los APK del móvil y del reloj.
Se descargan en *Actions* > última ejecución > *Artifacts* > `pictodia-apk`.

**En tu ordenador:**
1. Instalar [Android Studio](https://developer.android.com/studio).
2. `File > Open` y elegir esta carpeta. Usa Gradle 8.9 (definido en `gradle/wrapper/gradle-wrapper.properties`).
3. Ejecutar `wear` en el reloj (o en el emulador Wear OS) y `mobile` en el móvil emparejado.
   Las dos apps deben firmarse con la misma clave (en debug, la del mismo ordenador) para que se hablen.
4. Tests del modelo: clic derecho en `shared/src/test` > *Run tests*.

## Hoja de ruta
1. **MVP**: editor, sincronización, tarta, avisos con voz ← *aquí estamos*
2. **Pulido**: barra de progreso, aviso previo, voz grabada, alto contraste
3. **Bloqueo**: la agenda como esfera del reloj + modo kiosco
4. **Publicar**: F-Droid / Google Play, guía para familias, asociaciones

## Licencias
- Código: Apache-2.0 (propuesta; elegirla al crear el repositorio en GitHub).
- Pictogramas: autor Sergio Palao, origen ARASAAC (http://www.arasaac.org),
  licencia **CC BY-NC-SA 4.0**, propiedad del Gobierno de Aragón. No se incluyen en el
  repositorio; la app los descarga. **Uso no comercial.**

## Aviso
PictoDía es una herramienta de organización y apoyo visual. No es un producto sanitario
ni sustituye la orientación de profesionales.

# PictoDía — Especificación y hoja de ruta

> Nombre provisional. Reloj con agenda visual para niñas, niños y personas adultas
> con autismo, TDAH, discapacidad intelectual o demencia. Inspirado en la idea de
> los relojes de agenda visual del mercado alemán, pero **libre, gratuito y en español**.

## 1. Problema

Las personas que no leen la hora o a las que les cuesta anticipar qué viene después
necesitan una agenda visual: pictogramas o fotos que muestren el día en orden.
Hoy eso se hace con tableros plastificados (no van con la persona) o con relojes
comerciales que cuestan ~1.500–1.700 € y no siempre están en español.

## 2. Objetivo

Un sistema de dos apps de código abierto:

| Pieza | Quién la usa | Qué hace |
|---|---|---|
| **App móvil** (Android) | Familia, terapeutas, docentes | Arma el plan del día con pictogramas ARASAAC o fotos y lo envía al reloj |
| **App reloj** (Wear OS) | La persona usuaria | Muestra el día como una "tarta" de colores, avisa con vibración y voz en español |

Hardware objetivo: cualquier reloj **Wear OS 4+** (Samsung Galaxy Watch 4 o posterior,
Pixel Watch, etc.). Un Galaxy Watch de segunda mano ronda 60–120 €.

## 3. Funciones

### MVP (fase 1) — para probar con una persona real
- [ ] Móvil: crear actividades (pictograma/foto + texto + hora de inicio y fin).
- [x] Móvil: plantillas por día de la semana (lunes de cole, sábado en casa…) y
      botón "copiar el lunes a martes–viernes".
- [x] Móvil: exportar/importar la agenda a un archivo `.pictodia.json` (con las imágenes
      dentro) para compartirla entre cuidadores, p. ej. por WhatsApp o correo.
- [ ] Móvil: días especiales por fecha (excursión, médico) — el modelo ya lo soporta.
- [ ] Móvil: buscar pictogramas en ARASAAC (español) y guardarlos en caché.
- [x] Sincronización móvil → reloj de **la semana entera** (Wearable Data Layer): por
      Bluetooth si están cerca o por internet si el reloj tiene wifi. Sin servidores propios.
- [x] Reloj: cada noche a las 00:01 programa los avisos del día siguiente solo.
- [ ] Reloj: esfera "tarta" del día — cada actividad es una porción con su pictograma;
      la aguja avanza y la porción actual se resalta.
- [ ] Reloj: pantalla grande de "ahora toca…" y "después toca…".
- [ ] Reloj: aviso al empezar cada actividad (vibración + voz TTS en español).
- [ ] Reloj: funciona sin conexión una vez sincronizado.

### Fase 2 — pulido
- [ ] Barra de progreso de la actividad actual ("cuánto falta").
- [ ] Aviso previo configurable (p. ej. 5 min antes: "pronto toca recoger").
- [ ] Marcar actividad como hecha (toque largo) y celebración visual opcional.
- [ ] Voz grabada por la familia en lugar de TTS.
- [ ] Portal o cuentas para varias personas cuidadoras (hoy: exportar/importar archivo).
- [ ] Temas de alto contraste y tamaños de letra grandes.

### Fase 3 — bloqueo del reloj (lo más difícil)
El valor de los relojes comerciales es que la persona **no puede salir** de la agenda.
Estrategia por capas:
1. **La agenda es la esfera del reloj** (Watch Face Format / WatchFaceService). Es lo
   que aparece siempre al levantar la muñeca; no hay que "abrir" ninguna app.
2. Quitar tiles, desactivar notificaciones ajenas y gestos con la configuración del reloj.
3. **Modo dispositivo propietario** (`dpm set-device-owner` vía ADB) + *Lock Task Mode*
   para fijar la app. Requiere reloj recién restablecido; documentar paso a paso.
4. PIN para cambiar ajustes desde el reloj.

### Fase 4 — publicar y ofrecer
- [ ] Publicar en F-Droid y Google Play (gratis).
- [ ] Guía para familias en español (instalación con capturas).
- [ ] Contactar con Autismo España, asociaciones locales y ARASAAC.
- [ ] Explorar si puede entrar en los catálogos autonómicos de productos de apoyo.

## 4. Arquitectura

```
pictodia/
├── shared/   Modelo de datos (Plan, Actividad) + serialización JSON. Kotlin puro.
├── mobile/   App Android (Jetpack Compose). Editor de planes + cliente ARASAAC.
└── wear/     App Wear OS (Compose for Wear OS). Esfera/tarta, avisos, TTS.
```

- **Datos**: una `Agenda` tiene una plantilla (lista de `Actividad`) por día de la semana
  y excepciones por fecha. El reloj calcula el `Plan` de hoy con `agenda.planPara(fecha)`.
  Se serializa a JSON (kotlinx.serialization) y viaja por el Data Layer en la ruta `/agenda`.
- **Quién configura**: el móvil Android vinculado al reloj (normalmente el de la madre o
  el padre). La niña no necesita móvil. Otras personas preparan agendas y las pasan como
  archivo `.pictodia.json`.
- **Imágenes**: el móvil descarga el PNG de ARASAAC y lo envía al reloj como `Asset`.
  El reloj nunca necesita internet.
- **Avisos**: el reloj programa `AlarmManager.setExactAndAllowWhileIdle` por actividad
  de hoy más una alarma a las 00:01 que programa el día siguiente; al reiniciar o cambiar la
  hora se reprograma. Al dispararse vibra y habla con `TextToSpeech` (locale `es-ES`).
- **Almacenamiento**: DataStore/archivo JSON local en cada dispositivo.
- **Sin cuentas, sin nube, sin analítica.** Es un producto para menores: privacidad por
  diseño (RGPD).

## 5. Pictogramas: ARASAAC

- Autor: Sergio Palao. Origen: ARASAAC (http://www.arasaac.org). Propiedad: Gobierno de Aragón.
- Licencia: **CC BY-NC-SA 4.0**.
  - ✅ Uso gratuito, código abierto, distribución sin ánimo de lucro.
  - ✅ Obligatorio mostrar la atribución en la app (pantalla "Acerca de").
  - ❌ No se puede vender una app que los incluya sin acuerdo con el Gobierno de Aragón.
- API: `https://api.arasaac.org/v1/pictograms/es/search/{texto}`
  Imagen: `https://static.arasaac.org/pictograms/{id}/{id}_500.png`
- El código del proyecto puede ir con licencia libre (Apache-2.0 recomendada); los
  pictogramas no se incluyen en el repo, se descargan desde la app.

## 6. Aspectos legales a vigilar

- **Producto sanitario (MDR UE 2017/745)**: si se anuncia con fines terapéuticos
  ("trata", "mejora el autismo"), podría considerarse producto sanitario. Describirlo
  como **herramienta de organización y apoyo visual**, gratuita.
- **Marca**: no usar nombres ni imágenes de productos comerciales existentes.
- **Menores**: sin recogida de datos personales.

## 7. Cómo validamos que sirve

1. Prueba con la niña durante 2 semanas, con la familia y su terapeuta.
2. Medir cosas simples: ¿lleva el reloj puesto? ¿mira el reloj antes de preguntar
   "¿qué toca ahora?"? ¿hay menos rabietas en las transiciones?
3. Ajustar y luego abrir a 5–10 familias de una asociación.

## 8. Próximos pasos concretos

1. Crear la cuenta/organización en GitHub y subir este repositorio.
2. Abrir el proyecto en Android Studio, actualizar versiones y compilar.
3. Implementar las tareas del MVP (están en `// TODO` en el código).
4. Conseguir un Galaxy Watch (40 mm para muñeca infantil) para probar.

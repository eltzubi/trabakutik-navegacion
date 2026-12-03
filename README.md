# Trabakutik — motor de navegación e indicaciones (reescrito desde cero)

Motor de navegación y avisos en cruces para Trabakutik GPS, escrito desde cero
y por separado del navegador real (`eltzubi/trabakutik-gps-pruebas`), sin
copiar su código ni apoyarse en su historial de cruces comprobados. El
navegador real no se toca en ningún momento de este trabajo.

## Qué hay aquí

- `nucleo/contratos.md` — la forma exacta de cada dato que se pasa entre
  piezas (Punto, Rama, Cruce, Posición, Aviso), con sus unidades.
- `nucleo/geometria.js` — distancia, rumbo y proyección de un punto sobre un
  tramo. Sin DOM, sin fetch, sin Android: Node puro.
- `nucleo/cruces.js` — clasifica un cruce (sus ramas, por dónde se llega y por
  dónde se sale) en girar a un lado, seguir recto, rotonda o silencio.
- `nucleo/guia.js` — la máquina de estados en tiempo real: progreso sobre la
  ruta, desviación, sentido de la marcha y cuándo avisar de un cruce, con todo
  medido en segundos (nunca en metros fijos) y convertido a metros según la
  velocidad del momento.
- `pruebas/` — un escenario inventado por archivo, con el resultado esperado
  verificado a mano antes de escribir el código que lo resuelve.

## Cómo comprobarlo

```
node --test pruebas/*.test.cjs
```

## Qué falta (hoja de ruta, no hecho todavía)

1. **Adaptador web**: conectar `nucleo/` a una página mínima que lea un GPX
   real y muestre lo que decide el motor, antes de tocar el navegador de
   verdad.
2. **Adaptador Android**: portar `nucleo/` a Kotlin dentro de un servicio en
   primer plano (con su `WakeLock`, TextToSpeech y tonos) para que siga
   funcionando con la pantalla apagada — repitiendo cada prueba de `pruebas/`
   en Kotlin para comprobar que da el mismo resultado. Es necesario porque,
   con la pantalla apagada, el WebView (y por tanto este JavaScript) se
   duerme, y solo un servicio nativo puede seguir hablando.
3. **Validación de campo, desde cero**: como no se reutiliza el historial de
   cruces ya comprobados del navegador actual, la corrección de la
   clasificación sobre cruces reales solo se puede comprobar saliendo a
   andar o pedalear con el motor nuevo y anotando qué dijo bien y qué mal.
4. **Integración**, solo al final y solo si todo lo anterior está probado:
   sustituir una pieza cada vez en el navegador real (progreso, desviación,
   cruces, Android), comprobando el navegador entero después de cada
   sustitución.

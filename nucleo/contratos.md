# Contratos del núcleo

Este documento define, antes de escribir ninguna función, la forma exacta de
cada dato que cruza entre las piezas de `/nucleo/`. Ninguna pieza puede inventar
un campo nuevo en un objeto que ya está descrito aquí sin actualizar este
documento primero. Si una prueba y este documento no coinciden, manda este
documento: se corrige la prueba o se corrige el documento, nunca se deja la
discrepancia sin resolver.

Todas las distancias van en **metros**, todos los ángulos en **grados**, todas
las velocidades en **metros por segundo**, todos los instantes en
**milisegundos desde el 1 de enero de 1970** (lo que da `Date.now()`).

## Punto

```
{ lat: number, lon: number, elevacion?: number }
```

- `lat`: grados decimales, rango `[-90, 90]`.
- `lon`: grados decimales, rango `[-180, 180]`.
- `elevacion`: metros sobre el nivel del mar. Opcional — cuando falta, ninguna
  función de `/nucleo/` puede asumir un valor por defecto; simplemente no hay
  dato de altura para ese punto.

## Rumbo

Un número en grados, rango `[0, 360)`, medido en el sentido de las agujas del
reloj desde el norte geográfico (0° = norte, 90° = este, 180° = sur, 270° =
oeste). No se usa radianes en ningún contrato — la conversión es interna de
`geometria.js`.

## Diferencia de rumbo

Un número en grados, rango `(-180, 180]`. Positivo significa "hay que girar a
la derecha para pasar del primer rumbo al segundo"; negativo, "a la izquierda".
Nunca se devuelve `-180` exactamente (ese caso se normaliza a `180`).

## Rama

Una vía que sale de un cruce.

```
{
  rumbo: Rumbo,
  tipo: 'pista' | 'calle' | 'carretera',
  sentido: 'ambos' | 'solo_salida' | 'solo_entrada' | 'prohibida',
}
```

- `rumbo`: la dirección en la que se aleja esa rama desde el propio cruce (no
  el rumbo de quien la recorre en un sentido u otro).
- `tipo`: afecta solo a cómo se nombra la rama en el aviso ("sigue la
  carretera" frente a "sigue el camino"), nunca a si se detecta o no un giro.
- `sentido`: `'prohibida'` significa que no se puede entrar por ella viniendo
  del cruce (dirección obligatoria en contra); `cruces.js` nunca ofrece una
  rama prohibida como alternativa de salida. `'solo_entrada'`/`'solo_salida'`
  limitan igual, en la dirección que indican.

## Cruce

```
{
  punto: Punto,
  ramas: Rama[],
}
```

Un cruce con menos de 3 ramas en total (contando por la que se llega) no es un
cruce real — eso lo decide quien construye la lista de cruces antes de
pasarla a `cruces.js`, que asume siempre `ramas.length >= 2` (como mínimo la
rama de llegada y una de salida).

## Resultado de clasificar un cruce

Lo que devuelve `cruces.js` al preguntarle "¿qué aviso toca en este cruce,
llegando con este rumbo y saliendo con este otro?":

```
{
  accion: 'gira' | 'sigue_recto' | 'rotonda' | 'silencio',
  lado?: 'izquierda' | 'derecha',
  angulo?: DiferenciaDeRumbo,
  salida?: number,
}
```

- `accion: 'silencio'` quiere decir "no hay nada que avisar aquí" (vas a
  seguir por la única salida razonable). Cuando es `'silencio'`, ningún otro
  campo está presente.
- `lado` y `angulo` están presentes siempre que `accion` sea `'gira'` o
  `'rotonda'`.
- `salida` solo está presente cuando `accion==='rotonda'`, y es un entero
  `>=1` (la salida que se cuenta desde la entrada, la primera salida nunca
  cuenta la propia rama de entrada).

## Posición GPS

Lo que llega en cada lectura del GPS:

```
{
  punto: Punto,
  instante: number,       // ms desde 1970
  precision: number,      // metros, radio de incertidumbre declarado por el GPS
  velocidad?: number,     // m/s, si el GPS la da
  rumbo?: number,         // Rumbo, si el GPS lo da con confianza
}
```

`precision` siempre está presente y siempre es `> 0`; una lectura sin
precisión declarada no es una Posición válida y `guia.js` la descarta antes de
procesarla.

## Progreso sobre una ruta

Lo que devuelve la proyección de una Posición sobre la ruta activa:

```
{
  distanciaRecorrida: number,  // metros desde el inicio de la ruta
  distanciaAlTrazado: number,  // metros de separación lateral (siempre >= 0)
  ambiguo: boolean,            // true si dos tramos de la ruta encajan igual de bien
}
```

`ambiguo: true` ocurre en rutas que se cruzan o se solapan consigo mismas (una
ida y vuelta por el mismo camino, un ocho): la posición encaja igual de bien
en dos sitios distintos de la ruta, y quien consuma este dato debe tratarlo
como "no fiable todavía", nunca elegir uno de los dos al azar.

## Aviso

Lo único que `guia.js` entrega hacia fuera — una pieza de UI o el adaptador de
Android lo convierte en voz, texto o pitidos, pero `guia.js` no sabe nada de
cómo se dice, solo decide **qué** y **cuándo**:

```
{
  tipo: 'giro' | 'rotonda' | 'fuera_de_ruta' | 'vuelta_a_ruta'
      | 'sentido_invertido' | 'llegada',
  lado?: 'izquierda' | 'derecha',
  salida?: number,
  distanciaHastaCruce?: number,  // metros, solo en 'giro'/'rotonda'
  pitidos: number,               // 0, 1, 2 o 3 — cuántas veces pitar
}
```

- Un `tipo:'giro'` o `'rotonda'` con `distanciaHastaCruce` grande es un
  "aviso temprano"; el mismo cruce vuelve a aparecer con `distanciaHastaCruce`
  menor según te acercas — es decisión de quien llama a `guia.js` si repite el
  mismo aviso o no (ver más abajo, "un aviso por cruce y por etapa").
- `pitidos` nunca depende de si el avisador es texto, voz o un pitido de
  verdad: es parte de la decisión de *urgencia*, no de cómo se reproduce.

## Regla de tiempo, no de metros (aplica a todo `guia.js`)

Ninguna constante de `guia.js` se expresa en metros fijos. Todo umbral que
decide **cuándo** se emite un Aviso se define en **segundos antes de llegar al
cruce** y se convierte a metros multiplicando por la velocidad del momento
(con un suelo y un techo razonables de velocidad para que una parada en seco
o un GPS sin velocidad no den un umbral absurdo). Esto se decide aquí, en el
contrato, para que ninguna fase futura lo reintroduzca sin darse cuenta.

## Un aviso por cruce y por etapa

`guia.js` no repite el mismo Aviso dos veces para el mismo cruce y la misma
etapa (p. ej. "aviso temprano" vs "aviso inmediato" son dos etapas distintas
del mismo cruce, y cada una se anuncia una sola vez). Esto es responsabilidad
interna de `guia.js`, no de quien lo llama — lo que sale de `guia.js` ya viene
deduplicado.

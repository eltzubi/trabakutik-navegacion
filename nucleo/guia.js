'use strict';

// Máquina de estados de la guía en tiempo real. Recibe, uno a uno, los fixes
// de GPS de verdad (ver contratos.md: Posición) y decide: por dónde vas de la
// ruta, si te has salido, si vas al revés, y qué Aviso toca dar ahora mismo,
// si alguno. No sabe nada de voz, de pitidos de verdad ni de pantallas: solo
// decide QUÉ y CUÁNDO, nunca CÓMO se dice (eso es del adaptador que la use).
//
// Regla de diseño, fijada en contratos.md: ningún umbral que decide CUÁNDO se
// habla está en metros fijos. Se definen en segundos y se convierten a metros
// con la velocidad del momento, con un suelo y un techo para que una parada
// en seco o una bajada muy rápida no den una distancia absurda.

const { distanciaMetros, proyectaSobreTramo } = require('./geometria.js');

// --- Tiempos de aviso de un cruce, y sus topes en metros ---
const SEGUNDOS_AVISO_TEMPRANO = 15;
const METROS_AVISO_TEMPRANO_MIN = 40;
const METROS_AVISO_TEMPRANO_MAX = 250;

const SEGUNDOS_AVISO_INMEDIATO = 3;
const METROS_AVISO_INMEDIATO_MIN = 8;
const METROS_AVISO_INMEDIATO_MAX = 30;

const VELOCIDAD_POR_DEFECTO_MS = 1.3; // m/s, un paso tranquilo — se usa solo si el GPS no da velocidad

// --- Desviación de la ruta ---
const METROS_SALIDA_DE_RUTA = 20; // a partir de aquí se empieza a contar que podrías haberte salido
const LECTURAS_PARA_CONFIRMAR_SALIDA = 2; // lecturas seguidas por encima del umbral antes de avisar
const METROS_VUELTA_A_RUTA = 10; // por debajo de esto se da por buena la vuelta (con margen, para no oscilar)

// --- Sentido de la marcha ---
const METROS_PARA_CONFIRMAR_INVERSION = 25; // avance neto hacia atrás necesario para declarar que vas al revés

function acotado(valor, minimo, maximo) {
  return Math.min(maximo, Math.max(minimo, valor));
}

function velocidadUtil(posicion) {
  const v = posicion.velocidad;
  return Number.isFinite(v) && v > 0 ? v : VELOCIDAD_POR_DEFECTO_MS;
}

function posicionValida(p) {
  return p && p.punto && Number.isFinite(p.punto.lat) && Number.isFinite(p.punto.lon)
    && Number.isFinite(p.instante) && Number.isFinite(p.precision) && p.precision > 0;
}

// Prepara una Ruta (lista de Puntos) para proyectar posiciones sobre ella:
// precalcula la distancia acumulada hasta cada punto, una sola vez.
function preparaRuta(ruta) {
  const puntos = ruta.puntos;
  const acumulado = [0];
  for (let i = 1; i < puntos.length; i++) {
    acumulado.push(acumulado[i - 1] + distanciaMetros(puntos[i - 1], puntos[i]));
  }
  return { puntos, acumulado, total: acumulado[acumulado.length - 1] };
}

// Proyecta un punto sobre la ruta entera. Si se da `cerca` (la distanciaRecorrida
// del fix anterior), se prefiere el tramo más cercano a esa posición cuando
// hay varios candidatos razonables, para no saltar de sitio en una ruta que
// se cruza o se solapa consigo misma.
function proyectaRuta(rutaPreparada, punto, cerca) {
  const { puntos, acumulado } = rutaPreparada;
  let mejorGlobal = null;
  let mejorCerca = null;
  const VENTANA_CERCANIA_M = 150;

  for (let i = 1; i < puntos.length; i++) {
    const { fraccion, separacion, distanciaDesdeA } = proyectaSobreTramo(punto, puntos[i - 1], puntos[i]);
    const distanciaRecorrida = acumulado[i - 1] + distanciaDesdeA;
    const candidato = { distanciaRecorrida, separacion };
    if (!mejorGlobal || separacion < mejorGlobal.separacion) mejorGlobal = candidato;
    if (cerca != null && Math.abs(distanciaRecorrida - cerca) <= VENTANA_CERCANIA_M) {
      if (!mejorCerca || separacion < mejorCerca.separacion) mejorCerca = candidato;
    }
  }

  // Si el candidato cercano a donde ya estábamos no es mucho peor que el
  // mejor de toda la ruta, se prefiere él: es más probable que sea el mismo
  // tramo que se venía recorriendo que no un cruce lejano con mejor encaje.
  const MARGEN_PREFERENCIA_M = 8;
  let elegido = mejorGlobal;
  if (mejorCerca && mejorCerca.separacion <= mejorGlobal.separacion + MARGEN_PREFERENCIA_M) {
    elegido = mejorCerca;
  }

  // Ambiguo si hay un candidato bien distinto en el recorrido (a más de 30 m
  // de distancia acumulada) con una separación casi tan buena como la elegida.
  const UMBRAL_DIFERENTE_SITIO_M = 30;
  const MARGEN_EMPATE_M = 5;
  let ambiguo = false;
  for (let i = 1; i < puntos.length; i++) {
    const { distanciaDesdeA, separacion } = proyectaSobreTramo(punto, puntos[i - 1], puntos[i]);
    const distanciaRecorrida = acumulado[i - 1] + distanciaDesdeA;
    if (Math.abs(distanciaRecorrida - elegido.distanciaRecorrida) > UMBRAL_DIFERENTE_SITIO_M
      && separacion <= elegido.separacion + MARGEN_EMPATE_M) {
      ambiguo = true;
      break;
    }
  }

  return { distanciaRecorrida: elegido.distanciaRecorrida, distanciaAlTrazado: elegido.separacion, ambiguo };
}

// Crea una guía para una ruta concreta. `avisosCruce` es la lista de cruces
// ya clasificados (ver cruces.js) con dónde caen en la ruta:
//   { distancia: number, resultado: Resultado }
// (la clasificación de cada cruce se hace una sola vez, al preparar la ruta —
// no en cada posición — porque lo que hay que anunciar depende de por dónde
// pasa la propia ruta grabada, no de por dónde decida ir quien la sigue).
function creaGuia(ruta, avisosCruce) {
  const rutaPreparada = preparaRuta(ruta);
  const cruces = avisosCruce.slice().sort((a, b) => a.distancia - b.distancia);

  let progresoAnterior = null;
  let fueraDeRuta = false;
  let sentido = 1; // 1 = a favor del trazado grabado, -1 = al revés
  let avanceInvertidoAcumulado = 0;
  const etapasAvisadas = new Set(); // claves "índiceDeCruce:etapa" ya anunciadas

  function procesaPosicion(posicion) {
    if (!posicionValida(posicion)) return [];

    const progreso = proyectaRuta(rutaPreparada, posicion.punto, progresoAnterior);
    const avisos = [];

    // --- Desviación de la ruta ---
    if (!fueraDeRuta && progreso.distanciaAlTrazado > METROS_SALIDA_DE_RUTA) {
      fueraDeRuta = true;
      avisos.push({ tipo: 'fuera_de_ruta', pitidos: 3 });
    } else if (fueraDeRuta && progreso.distanciaAlTrazado <= METROS_VUELTA_A_RUTA) {
      fueraDeRuta = false;
      avisos.push({ tipo: 'vuelta_a_ruta', pitidos: 2 });
    }

    // Mientras se está fuera de ruta o la posición es ambigua, no se decide
    // ni sentido ni cruces: no hay datos fiables para ello.
    if (fueraDeRuta || progreso.ambiguo) {
      progresoAnterior = progreso.distanciaRecorrida;
      return avisos;
    }

    // --- Sentido de la marcha ---
    if (progresoAnterior != null) {
      const avance = progreso.distanciaRecorrida - progresoAnterior;
      if (Math.sign(avance) === -Math.sign(sentido) && avance !== 0) {
        avanceInvertidoAcumulado += Math.abs(avance);
      } else {
        avanceInvertidoAcumulado = 0;
      }
      if (avanceInvertidoAcumulado >= METROS_PARA_CONFIRMAR_INVERSION) {
        sentido = -sentido;
        avanceInvertidoAcumulado = 0;
        etapasAvisadas.clear();
        avisos.push({ tipo: 'sentido_invertido', pitidos: 2 });
      }
    }

    // --- Próximo cruce, por delante en el sentido en el que se avanza ---
    if (sentido === 1) {
      const velocidad = velocidadUtil(posicion);
      const metrosTemprano = acotado(velocidad * SEGUNDOS_AVISO_TEMPRANO, METROS_AVISO_TEMPRANO_MIN, METROS_AVISO_TEMPRANO_MAX);
      const metrosInmediato = acotado(velocidad * SEGUNDOS_AVISO_INMEDIATO, METROS_AVISO_INMEDIATO_MIN, METROS_AVISO_INMEDIATO_MAX);

      for (let i = 0; i < cruces.length; i++) {
        const entrada = cruces[i];
        if (entrada.resultado.accion === 'silencio' || entrada.resultado.accion === 'sigue_recto') continue;
        const distanciaHastaCruce = entrada.distancia - progreso.distanciaRecorrida;
        if (distanciaHastaCruce < -5) continue; // ya quedó atrás, no se vuelve a avisar

        let etapa = null;
        if (distanciaHastaCruce <= metrosInmediato) etapa = 'inmediata';
        else if (distanciaHastaCruce <= metrosTemprano) etapa = 'temprana';
        if (!etapa) continue;

        const clave = i + ':' + etapa;
        if (etapasAvisadas.has(clave)) continue;
        etapasAvisadas.add(clave);

        avisos.push({
          tipo: entrada.resultado.accion === 'rotonda' ? 'rotonda' : 'giro',
          ...(entrada.resultado.lado ? { lado: entrada.resultado.lado } : {}),
          ...(entrada.resultado.salida ? { salida: entrada.resultado.salida } : {}),
          distanciaHastaCruce,
          pitidos: etapa === 'inmediata' ? 3 : 1,
        });
        break; // un solo cruce a la vez, el más próximo que toque anunciar
      }
    }

    progresoAnterior = progreso.distanciaRecorrida;
    return avisos;
  }

  // Diagnóstico de solo lectura: no decide ni anuncia nada, no cambia ningún
  // estado interno — es para poder ver por fuera (pantalla, notificación)
  // qué está pensando la guía en este instante, sobre todo para la
  // validación de campo (Fase 7), donde hace falta ver el progreso aunque
  // no toque ningún aviso todavía.
  function estado(posicion) {
    if (!posicionValida(posicion)) return null;
    const progreso = proyectaRuta(rutaPreparada, posicion.punto, progresoAnterior);

    let proximoCruce = null;
    for (let i = 0; i < cruces.length; i++) {
      const entrada = cruces[i];
      const distanciaHastaCruce = entrada.distancia - progreso.distanciaRecorrida;
      if (distanciaHastaCruce < -5) continue;
      proximoCruce = {
        distanciaHastaCruce,
        accion: entrada.resultado.accion,
        ...(entrada.resultado.lado ? { lado: entrada.resultado.lado } : {}),
        ...(entrada.resultado.salida ? { salida: entrada.resultado.salida } : {}),
      };
      break;
    }

    return {
      distanciaRecorrida: progreso.distanciaRecorrida,
      distanciaAlTrazado: progreso.distanciaAlTrazado,
      fueraDeRuta,
      ambiguo: progreso.ambiguo,
      proximoCruce,
    };
  }

  return { procesaPosicion, estado };
}

module.exports = {
  creaGuia,
  preparaRuta,
  proyectaRuta,
  SEGUNDOS_AVISO_TEMPRANO,
  SEGUNDOS_AVISO_INMEDIATO,
  METROS_SALIDA_DE_RUTA,
  METROS_VUELTA_A_RUTA,
  METROS_PARA_CONFIRMAR_INVERSION,
};

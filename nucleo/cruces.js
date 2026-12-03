'use strict';

// Clasificación de un Cruce: dado un nodo con sus Ramas (ver contratos.md), el
// rumbo con el que se llega y el rumbo con el que realmente se sale, decide
// qué aviso corresponde. No sabe nada de GPS, de tiempo ni de velocidad — eso
// es trabajo de guia.js. Esta pieza responde una sola pregunta: "en este
// cruce exacto, con esta entrada y esta salida, ¿qué tocaría decir?".

const { diferenciaRumbo } = require('./geometria.js');

// Cuánto se tolera que el rumbo real de llegada/salida se aparte del rumbo
// cartografiado de una rama para darla por "la misma rama". Una rama que no
// encaje dentro de este margen con ninguna rama real no se considera.
const UMBRAL_RAMA_ENCAJA = 45;

// Por debajo de este ángulo de desviación respecto a "seguir recto", el aviso
// es "sigue recto" en vez de "gira", aunque haya otra rama por la que podrías
// haber ido.
const UMBRAL_RECTO = 30;

function puedeSalirsePor(rama) {
  return rama.sentido === 'ambos' || rama.sentido === 'solo_salida';
}

function puedeEntrarsePor(rama) {
  return rama.sentido === 'ambos' || rama.sentido === 'solo_entrada';
}

// La rama cuyo rumbo está más cerca del rumbo buscado, si cae dentro de
// UMBRAL_RAMA_ENCAJA; si ninguna encaja, null.
function ramaMasCercana(ramas, rumboBuscado) {
  let mejor = null;
  let mejorDiferencia = Infinity;
  for (const rama of ramas) {
    const diferencia = Math.abs(diferenciaRumbo(rama.rumbo, rumboBuscado));
    if (diferencia < mejorDiferencia) {
      mejor = rama;
      mejorDiferencia = diferencia;
    }
  }
  return mejor && mejorDiferencia <= UMBRAL_RAMA_ENCAJA ? mejor : null;
}

// Vueltas en el sentido de las agujas del reloj desde `desde` hasta `hasta`,
// en [0, 360) — a diferencia de diferenciaRumbo, aquí no hay "el camino
// corto": es un barrido completo, porque es lo que hace falta para contar
// salidas de una rotonda en orden.
function giroHorarioDesde(desde, hasta) {
  return ((hasta - desde) % 360 + 360) % 360;
}

// cruce: Cruce (ver contratos.md). rumboLlegada: Rumbo con el que se iba
// justo antes de llegar al nodo. rumboSalida: Rumbo real con el que se sale.
// Devuelve un Resultado (ver contratos.md).
function clasificaCruce(cruce, rumboLlegada, rumboSalida) {
  const ramas = cruce.ramas;
  const ramasParaEntrar = ramas.filter(puedeEntrarsePor);
  const ramasParaSalir = ramas.filter(puedeSalirsePor);

  // La rama de llegada es, por definición, la que apunta en sentido contrario
  // a por dónde se venía.
  const ramaLlegada = ramaMasCercana(ramasParaEntrar, (rumboLlegada + 180) % 360);
  if (!ramaLlegada) {
    throw new Error('clasificaCruce: ninguna rama de entrada coincide con el rumbo de llegada');
  }

  const ramaSalida = ramaMasCercana(ramasParaSalir, rumboSalida);
  if (!ramaSalida) {
    throw new Error('clasificaCruce: ninguna rama de salida coincide con el rumbo real de salida');
  }

  // Las demás ramas por las que de verdad se podría haber salido, descartando
  // por la que se vino y por la que se ha salido. Si no queda ninguna, no
  // había elección real que anunciar.
  const alternativas = ramasParaSalir.filter((r) => r !== ramaLlegada && r !== ramaSalida);
  if (alternativas.length === 0) {
    return { accion: 'silencio' };
  }

  if (cruce.rotonda) {
    const salidasOrdenadas = ramasParaSalir
      .filter((r) => r !== ramaLlegada)
      .slice()
      .sort((a, b) => giroHorarioDesde(rumboLlegada, a.rumbo) - giroHorarioDesde(rumboLlegada, b.rumbo));
    const salida = salidasOrdenadas.indexOf(ramaSalida) + 1;
    const angulo = diferenciaRumbo(rumboLlegada, ramaSalida.rumbo);
    return { accion: 'rotonda', lado: angulo >= 0 ? 'derecha' : 'izquierda', angulo, salida };
  }

  const angulo = diferenciaRumbo(rumboLlegada, ramaSalida.rumbo);
  if (Math.abs(angulo) < UMBRAL_RECTO) {
    return { accion: 'sigue_recto' };
  }
  return { accion: 'gira', lado: angulo >= 0 ? 'derecha' : 'izquierda', angulo };
}

module.exports = { clasificaCruce, UMBRAL_RAMA_ENCAJA, UMBRAL_RECTO };

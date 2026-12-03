'use strict';

// Pruebas de guia.js sobre una ruta recta inventada (no un GPX real), a
// distintas velocidades, comprobando que los avisos se escalan por tiempo
// (no por metros fijos), que no se repiten, y que la desviación y el
// sentido de la marcha se detectan bien.

const { test } = require('node:test');
const assert = require('node:assert/strict');
const { creaGuia } = require('../nucleo/guia.js');

const METROS_POR_GRADO = 111194.9;

// Una ruta recta de ~1000 m hacia el este, sobre el ecuador: fácil de razonar
// a mano, porque la distancia recorrida es proporcional a la longitud.
const LARGO_RUTA_M = 1000;
const ruta = {
  puntos: [
    { lat: 0, lon: 0 },
    { lat: 0, lon: LARGO_RUTA_M / METROS_POR_GRADO },
  ],
};

function puntoEn(distanciaRecorrida) {
  return { lat: 0, lon: distanciaRecorrida / METROS_POR_GRADO };
}

function fijoEn(distanciaRecorrida, velocidad, instante = 0) {
  return { punto: puntoEn(distanciaRecorrida), instante, precision: 5, velocidad };
}

// Un cruce a mitad de la ruta (metro 500), que hay que anunciar como un giro
// a la derecha.
const cruceEnRuta = { distancia: 500, resultado: { accion: 'gira', lado: 'derecha', angulo: 90 } };

function avisosDeTipo(lista, tipo) {
  return lista.filter((a) => a.tipo === tipo);
}

test('andando (1,3 m/s), el giro se avisa dos veces: temprano y de inmediato, nunca más', () => {
  const guia = creaGuia(ruta, [cruceEnRuta]);
  const giros = [];
  for (let d = 0; d <= 520; d += 1) {
    const avisos = guia.procesaPosicion(fijoEn(d, 1.3, d * 1000));
    giros.push(...avisosDeTipo(avisos, 'giro').map((a) => ({ ...a, d })));
  }
  assert.equal(giros.length, 2, 'exactamente dos avisos de giro: ' + JSON.stringify(giros));
  assert.equal(giros[0].pitidos, 1, 'el primero es el aviso temprano, un pitido');
  assert.equal(giros[1].pitidos, 3, 'el segundo es el aviso inmediato, tres pitidos');
  assert.equal(giros[0].lado, 'derecha');
  // Andando, los topes mínimos (40 m / 8 m) mandan, porque 1,3 m/s x 15 s y
  // x 3 s son menores que esos topes.
  assert.equal(giros[0].d, 460); // 500 - 40
  assert.equal(giros[1].d, 492); // 500 - 8
});

test('en bici (5 m/s), el mismo giro se avisa más lejos: el tiempo manda, no un metro fijo', () => {
  const guia = creaGuia(ruta, [cruceEnRuta]);
  const giros = [];
  for (let d = 0; d <= 520; d += 1) {
    const avisos = guia.procesaPosicion(fijoEn(d, 5, d * 1000));
    giros.push(...avisosDeTipo(avisos, 'giro').map((a) => ({ ...a, d })));
  }
  assert.equal(giros.length, 2);
  // A 5 m/s: 5*15=75 m (aviso temprano), 5*3=15 m (aviso inmediato) — ninguno
  // de los dos topa con los límites, así que mandan los segundos, no un metro fijo.
  assert.equal(giros[0].d, 425); // 500 - 75
  assert.equal(giros[1].d, 485); // 500 - 15
});

test('el temblor del GPS alrededor del punto de aviso no lo duplica', () => {
  const guia = creaGuia(ruta, [cruceEnRuta]);
  const giros = [];
  // Se acerca hasta justo entrar en el aviso temprano (d=460 a 1,3 m/s) y
  // luego oscila varias veces alrededor de ese punto antes de seguir.
  const trayecto = [440, 455, 460, 457, 462, 459, 465, 470, 492, 490, 494, 500, 510];
  for (const d of trayecto) {
    const avisos = guia.procesaPosicion(fijoEn(d, 1.3));
    giros.push(...avisosDeTipo(avisos, 'giro'));
  }
  assert.equal(giros.length, 2, 'un aviso temprano y uno inmediato, pese al temblor: ' + JSON.stringify(giros));
});

test('salir del trazado avisa una vez, y volver avisa otra vez', () => {
  const guia = creaGuia(ruta, [cruceEnRuta]);
  // Primero, sobre el trazado.
  assert.deepEqual(avisosDeTipo(guia.procesaPosicion(fijoEn(100, 1.3)), 'fuera_de_ruta'), []);
  // A unos 111 m al norte del trazado (0,001° de latitud): claramente fuera.
  const lejos = { punto: { lat: 0.001, lon: puntoEn(200).lon }, instante: 1000, precision: 5, velocidad: 1.3 };
  const salida = guia.procesaPosicion(lejos);
  assert.equal(avisosDeTipo(salida, 'fuera_de_ruta').length, 1);
  // Sigue fuera: no se repite el aviso de salida.
  const sigueFuera = guia.procesaPosicion(lejos);
  assert.equal(avisosDeTipo(sigueFuera, 'fuera_de_ruta').length, 0);
  // Vuelve cerca del trazado (a unos 5,5 m, 0,00005°).
  const cerca = { punto: { lat: 0.00005, lon: puntoEn(200).lon }, instante: 2000, precision: 5, velocidad: 1.3 };
  const vuelta = guia.procesaPosicion(cerca);
  assert.equal(avisosDeTipo(vuelta, 'vuelta_a_ruta').length, 1);
});

test('mientras se está fuera de ruta no se avisa de ningún cruce', () => {
  const guia = creaGuia(ruta, [cruceEnRuta]);
  const lejosCercaDelCruce = { punto: { lat: 0.001, lon: puntoEn(495).lon }, instante: 0, precision: 5, velocidad: 1.3 };
  const avisos = guia.procesaPosicion(lejosCercaDelCruce);
  assert.equal(avisosDeTipo(avisos, 'giro').length, 0);
});

test('ir claramente hacia atrás, por encima del umbral, se declara sentido invertido una sola vez', () => {
  const guia = creaGuia(ruta, [cruceEnRuta]);
  guia.procesaPosicion(fijoEn(100, 1.3, 0));
  guia.procesaPosicion(fijoEn(100, 1.3, 1000)); // sin movimiento todavía
  const invertidos = [];
  for (const d of [90, 80, 70, 60, 50]) {
    const avisos = guia.procesaPosicion(fijoEn(d, 1.3));
    invertidos.push(...avisosDeTipo(avisos, 'sentido_invertido'));
  }
  assert.equal(invertidos.length, 1, 'se declara una sola vez: ' + JSON.stringify(invertidos));
});

test('una vez invertido el sentido, no se avisa de cruces del sentido original', () => {
  const guia = creaGuia(ruta, [cruceEnRuta]);
  guia.procesaPosicion(fijoEn(600, 1.3, 0));
  for (const d of [590, 580, 570, 560, 550]) guia.procesaPosicion(fijoEn(d, 1.3));
  // Al volver a acercarse al cruce (metro 500) yendo hacia atrás, no se avisa
  // con la lógica del sentido original: todavía no hay lista de cruces para
  // el sentido inverso, así que no se inventa nada.
  const giros = [];
  for (const d of [520, 510, 505, 500, 495]) {
    giros.push(...avisosDeTipo(guia.procesaPosicion(fijoEn(d, 1.3)), 'giro'));
  }
  assert.equal(giros.length, 0);
});

test('estado() informa del progreso y del próximo cruce sin anunciar ni cambiar nada', () => {
  const guia = creaGuia(ruta, [cruceEnRuta]);
  // Lejos de cualquier aviso todavía (muy antes de los 460 m de aviso temprano).
  const lejosDelCruce = guia.estado(fijoEn(100, 1.3));
  assert.ok(Math.abs(lejosDelCruce.distanciaRecorrida - 100) < 1);
  assert.equal(lejosDelCruce.fueraDeRuta, false);
  assert.equal(lejosDelCruce.ambiguo, false);
  assert.ok(lejosDelCruce.distanciaAlTrazado < 1);
  assert.equal(lejosDelCruce.proximoCruce.accion, 'gira');
  assert.equal(lejosDelCruce.proximoCruce.lado, 'derecha');
  assert.ok(Math.abs(lejosDelCruce.proximoCruce.distanciaHastaCruce - 400) < 1);

  // Llamar a estado() no debe dejar rastro: procesaPosicion sigue avisando
  // en el mismo punto exacto que si estado() nunca se hubiera llamado.
  const giros = [];
  for (let d = 100; d <= 520; d += 1) {
    const avisos = guia.procesaPosicion(fijoEn(d, 1.3, d * 1000));
    giros.push(...avisosDeTipo(avisos, 'giro').map((a) => ({ ...a, d })));
  }
  assert.equal(giros.length, 2);
  assert.equal(giros[0].d, 460);
  assert.equal(giros[1].d, 492);

  // Después del cruce, ya no hay próximo cruce que anunciar.
  const trasElCruce = guia.estado(fijoEn(510, 1.3));
  assert.equal(trasElCruce.proximoCruce, null);
});

test('una posición sin precisión declarada se descarta sin reventar', () => {
  const guia = creaGuia(ruta, [cruceEnRuta]);
  const sinPrecision = { punto: { lat: 0, lon: 0 }, instante: 0, precision: NaN };
  assert.deepEqual(guia.procesaPosicion(sinPrecision), []);
});

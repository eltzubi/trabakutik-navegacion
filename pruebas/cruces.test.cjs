'use strict';

// Pruebas de cruces.js con cruces inventados a mano (una vía sin alternativa,
// una T, una bifurcación en ángulo cerrado, una rotonda de tres salidas) —
// ninguno es un cruce real de ninguna ruta.

const { test } = require('node:test');
const assert = require('node:assert/strict');
const { clasificaCruce } = require('../nucleo/cruces.js');

const PISTA = 'pista';
const AMBOS = 'ambos';
function rama(rumbo, sentido = AMBOS, tipo = PISTA) {
  return { rumbo, tipo, sentido };
}

test('una vía sin alternativa real no dice nada, aunque gire', () => {
  // Solo dos ramas: por la que se viene y por la que se sigue. Aunque la
  // "salida" tuerza bastante, no hay elección que anunciar.
  const cruce = { punto: { lat: 0, lon: 0 }, ramas: [rama(180), rama(60)] };
  const r = clasificaCruce(cruce, 0, 60);
  assert.deepEqual(r, { accion: 'silencio' });
});

test('T clásica: se llega por el sur y solo se puede ir a la izquierda o a la derecha', () => {
  const cruce = { punto: { lat: 0, lon: 0 }, ramas: [rama(180), rama(90), rama(270)] };
  const giraDerecha = clasificaCruce(cruce, 0, 90);
  assert.equal(giraDerecha.accion, 'gira');
  assert.equal(giraDerecha.lado, 'derecha');
  assert.equal(giraDerecha.angulo, 90);

  const giraIzquierda = clasificaCruce(cruce, 0, 270);
  assert.equal(giraIzquierda.accion, 'gira');
  assert.equal(giraIzquierda.lado, 'izquierda');
  assert.equal(giraIzquierda.angulo, -90);
});

test('bifurcación en ángulo cerrado: tomar la rama que se separa es "gira"', () => {
  // Se llega por el sur (rumbo de llegada 0, viniendo de rumbo 180). Una
  // rama sigue casi recta (10°) y otra se separa 70°; se toma la que se separa.
  const cruce = { punto: { lat: 0, lon: 0 }, ramas: [rama(180), rama(10), rama(70)] };
  const r = clasificaCruce(cruce, 0, 70);
  assert.equal(r.accion, 'gira');
  assert.equal(r.lado, 'derecha');
  assert.equal(r.angulo, 70);
});

test('bifurcación en ángulo cerrado: tomar la rama casi recta es "sigue recto", no silencio', () => {
  // Mismo cruce que la prueba anterior, pero se toma la rama casi recta (10°).
  // Hay una alternativa real (la de 70°), así que no es silencio — pero el
  // ángulo tomado es pequeño, así que es "sigue recto" y no "gira".
  const cruce = { punto: { lat: 0, lon: 0 }, ramas: [rama(180), rama(10), rama(70)] };
  const r = clasificaCruce(cruce, 0, 10);
  assert.deepEqual(r, { accion: 'sigue_recto' });
});

test('rotonda de tres salidas: cuenta las salidas en el sentido de la marcha', () => {
  // Se entra viniendo del sur (rumbo de llegada 0). Tres salidas: al este
  // (90°), de frente (0°) y al oeste (270°).
  const cruce = {
    punto: { lat: 0, lon: 0 },
    rotonda: true,
    ramas: [rama(180), rama(90), rama(0), rama(270)],
  };

  const porElEste = clasificaCruce(cruce, 0, 90);
  assert.equal(porElEste.accion, 'rotonda');
  assert.equal(porElEste.lado, 'derecha');
  assert.equal(porElEste.salida, 2);

  const deFrente = clasificaCruce(cruce, 0, 0);
  assert.equal(deFrente.accion, 'rotonda');
  assert.equal(deFrente.salida, 1);

  const porElOeste = clasificaCruce(cruce, 0, 270);
  assert.equal(porElOeste.accion, 'rotonda');
  assert.equal(porElOeste.lado, 'izquierda');
  assert.equal(porElOeste.salida, 3);
});

test('una rama prohibida en el sentido de entrada nunca cuenta como alternativa de salida', () => {
  // Tres ramas, pero la de 270° está prohibida para salir por ella (p. ej.
  // un carril de sentido único que entra, no que sale). Solo queda una
  // salida real posible: silencio.
  const cruce = {
    punto: { lat: 0, lon: 0 },
    ramas: [rama(180), rama(90), rama(270, 'solo_entrada')],
  };
  const r = clasificaCruce(cruce, 0, 90);
  assert.deepEqual(r, { accion: 'silencio' });
});

test('si ninguna rama coincide con el rumbo real de salida, falla alto y claro', () => {
  const cruce = { punto: { lat: 0, lon: 0 }, ramas: [rama(180), rama(90), rama(270)] };
  assert.throws(() => clasificaCruce(cruce, 0, 10), /ninguna rama de salida/);
});

test('si ninguna rama coincide con el rumbo de llegada, falla alto y claro', () => {
  const cruce = { punto: { lat: 0, lon: 0 }, ramas: [rama(90), rama(270)] };
  assert.throws(() => clasificaCruce(cruce, 0, 90), /ninguna rama de entrada/);
});

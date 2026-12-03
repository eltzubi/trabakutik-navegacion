'use strict';

// Pruebas de geometria.js con coordenadas inventadas y redondas, verificadas
// a mano con trigonometría esférica — no son puntos de ninguna ruta real.

const { test } = require('node:test');
const assert = require('node:assert/strict');
const { distanciaMetros, rumbo, diferenciaRumbo, proyectaSobreTramo } = require('../nucleo/geometria.js');

// Un grado de latitud (o de longitud, en el ecuador) mide, con el radio medio
// de la Tierra (6.371.008,8 m), 2*R*asin(sin(0,5°)) ≈ 111.194,9 m. Es el
// mismo número, por la misma razón, que usa la milla náutica (1852 m por
// minuto de arco): 111.194,9 / 60 ≈ 1.853,2 m.
const METROS_POR_GRADO = 111194.9;
const TOLERANCIA_M = 5; // margen por redondeo de la fórmula, no por el código

test('un grado de latitud en el ecuador mide lo que dice la trigonometría', () => {
  const a = { lat: 0, lon: 0 };
  const b = { lat: 1, lon: 0 };
  assert.ok(Math.abs(distanciaMetros(a, b) - METROS_POR_GRADO) < TOLERANCIA_M);
});

test('un grado de longitud en el ecuador mide lo mismo que uno de latitud', () => {
  const a = { lat: 0, lon: 0 };
  const b = { lat: 0, lon: 1 };
  assert.ok(Math.abs(distanciaMetros(a, b) - METROS_POR_GRADO) < TOLERANCIA_M);
});

test('la distancia de un punto a sí mismo es cero', () => {
  const p = { lat: 43.2, lon: -2.5 };
  assert.equal(distanciaMetros(p, p), 0);
});

test('la distancia no depende del orden de los dos puntos', () => {
  const a = { lat: 43.21, lon: -2.52 };
  const b = { lat: 43.19, lon: -2.49 };
  assert.equal(distanciaMetros(a, b), distanciaMetros(b, a));
});

test('rumbo hacia el norte, el este, el sur y el oeste en el ecuador', () => {
  const origen = { lat: 0, lon: 0 };
  assert.ok(Math.abs(rumbo(origen, { lat: 1, lon: 0 }) - 0) < 0.01, 'norte = 0°');
  assert.ok(Math.abs(rumbo(origen, { lat: 0, lon: 1 }) - 90) < 0.01, 'este = 90°');
  assert.ok(Math.abs(rumbo(origen, { lat: -1, lon: 0 }) - 180) < 0.01, 'sur = 180°');
  assert.ok(Math.abs(rumbo(origen, { lat: 0, lon: -1 }) - 270) < 0.01, 'oeste = 270°');
});

test('el rumbo siempre cae en [0, 360)', () => {
  const r = rumbo({ lat: 0, lon: -1 }, { lat: 0, lon: 0 });
  assert.ok(r >= 0 && r < 360);
});

test('diferencia de rumbo: giros normales a derecha e izquierda', () => {
  assert.equal(diferenciaRumbo(10, 20), 10); // 10° a la derecha
  assert.equal(diferenciaRumbo(20, 10), -10); // 10° a la izquierda
});

test('diferencia de rumbo: cruzando el norte (0°/360°)', () => {
  assert.equal(diferenciaRumbo(350, 10), 20); // de 350° a 10°: 20° a la derecha, no -340°
  assert.equal(diferenciaRumbo(10, 350), -20); // y al revés, 20° a la izquierda
});

test('diferencia de rumbo: media vuelta siempre da +180, nunca -180', () => {
  assert.equal(diferenciaRumbo(0, 180), 180);
  assert.equal(diferenciaRumbo(180, 0), 180);
  assert.equal(diferenciaRumbo(90, 270), 180);
});

// Un tramo este-oeste de unos 111 m sobre el ecuador: de (0,0) a (0, 0.001).
const a = { lat: 0, lon: 0 };
const b = { lat: 0, lon: 0.001 };

test('proyección: un punto en el punto medio del tramo cae ahí mismo', () => {
  const medio = { lat: 0, lon: 0.0005 };
  const r = proyectaSobreTramo(medio, a, b);
  assert.ok(Math.abs(r.fraccion - 0.5) < 0.001);
  assert.ok(r.separacion < 0.5, 'separación casi nula: ' + r.separacion);
});

test('proyección: un punto desplazado en perpendicular mantiene la fracción y mide bien la separación', () => {
  // Desplazado 0,0005° al norte del punto medio: perpendicular al tramo
  // (que va de este a oeste), separación esperada ≈ 0,0005° en metros.
  const desplazado = { lat: 0.0005, lon: 0.0005 };
  const esperado = METROS_POR_GRADO * 0.0005;
  const r = proyectaSobreTramo(desplazado, a, b);
  assert.ok(Math.abs(r.fraccion - 0.5) < 0.005, 'fracción: ' + r.fraccion);
  assert.ok(Math.abs(r.separacion - esperado) < TOLERANCIA_M, 'separación: ' + r.separacion);
});

test('proyección: un punto más allá del extremo b se acota a fraccion=1, no se extrapola', () => {
  const masAlla = { lat: 0, lon: 0.002 };
  const r = proyectaSobreTramo(masAlla, a, b);
  assert.equal(r.fraccion, 1);
  const esperado = METROS_POR_GRADO * 0.001; // distancia de masAlla a b
  assert.ok(Math.abs(r.separacion - esperado) < TOLERANCIA_M);
});

test('proyección: un punto antes del extremo a se acota a fraccion=0', () => {
  const antes = { lat: 0, lon: -0.001 };
  const r = proyectaSobreTramo(antes, a, b);
  assert.equal(r.fraccion, 0);
  const esperado = METROS_POR_GRADO * 0.001; // distancia de antes a a
  assert.ok(Math.abs(r.separacion - esperado) < TOLERANCIA_M);
});

test('proyección: distanciaDesdeA crece con la fracción y no pasa de la longitud del tramo', () => {
  const longitudTramo = distanciaMetros(a, b);
  const r = proyectaSobreTramo(b, a, b);
  assert.equal(r.fraccion, 1);
  assert.ok(Math.abs(r.distanciaDesdeA - longitudTramo) < TOLERANCIA_M);
});

test('proyección: un tramo degenerado (a y b iguales) no revienta', () => {
  const r = proyectaSobreTramo({ lat: 0.001, lon: 0.001 }, a, a);
  assert.equal(r.fraccion, 0);
  assert.ok(r.separacion > 0);
});

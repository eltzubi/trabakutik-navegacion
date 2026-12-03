'use strict';

// Geometría pura: ni DOM, ni fetch, ni nada de Android. Solo matemáticas sobre
// los objetos Punto/Rumbo que describe contratos.md.

const RADIO_TIERRA_M = 6371008.8; // radio medio de la Tierra (IUGG), en metros
const GRADOS_A_RADIANES = Math.PI / 180;

function aRadianes(grados) {
  return grados * GRADOS_A_RADIANES;
}

function aGrados(radianes) {
  return radianes / GRADOS_A_RADIANES;
}

// Distancia entre dos Puntos sobre la superficie de la Tierra, en metros.
// Fórmula de Haversine: exacta para cualquier distancia, no solo las cortas.
function distanciaMetros(a, b) {
  const dLat = aRadianes(b.lat - a.lat);
  const dLon = aRadianes(b.lon - a.lon);
  const latA = aRadianes(a.lat);
  const latB = aRadianes(b.lat);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(latA) * Math.cos(latB) * Math.sin(dLon / 2) ** 2;
  const hAcotado = Math.min(1, Math.max(0, h)); // evita NaN de asin por errores de redondeo
  return 2 * RADIO_TIERRA_M * Math.asin(Math.sqrt(hAcotado));
}

// Rumbo inicial para ir de a hacia b, en grados [0, 360).
function rumbo(a, b) {
  const latA = aRadianes(a.lat);
  const latB = aRadianes(b.lat);
  const dLon = aRadianes(b.lon - a.lon);
  const y = Math.sin(dLon) * Math.cos(latB);
  const x = Math.cos(latA) * Math.sin(latB) - Math.sin(latA) * Math.cos(latB) * Math.cos(dLon);
  const grados = aGrados(Math.atan2(y, x));
  return (grados + 360) % 360;
}

// Diferencia entre dos rumbos, en (-180, 180]. Positivo = hay que girar a la
// derecha para pasar de r1 a r2; negativo = a la izquierda.
function diferenciaRumbo(r1, r2) {
  let diferencia = (r2 - r1) % 360;
  if (diferencia <= -180) diferencia += 360;
  if (diferencia > 180) diferencia -= 360;
  // -180 y 180 son el mismo giro (media vuelta); se normaliza siempre a 180.
  return diferencia === -180 ? 180 : diferencia;
}

// Proyecta el punto p sobre el tramo que va de a a b, y dice:
//  - fraccion: dónde cae la proyección sobre el tramo, acotado a [0, 1]
//              (0 = en a, 1 = en b; fuera de ese rango se acota al extremo
//              más cercano, no se extrapola).
//  - separacion: distancia en metros de p al punto proyectado.
//  - distanciaDesdeA: distancia en metros desde a hasta el punto proyectado,
//              siguiendo el propio tramo (no en línea recta desde a hasta p).
//
// Se trabaja en un plano local centrado en p (proyección equirrectangular,
// válida para la escala de un tramo de ruta de montaña — unas decenas o
// centenas de metros, nunca miles de kilómetros).
function proyectaSobreTramo(p, a, b) {
  const escalaLat = 111320; // metros por grado de latitud, aprox., constante
  const escalaLon = escalaLat * Math.cos(aRadianes(p.lat));
  const x = (punto) => (punto.lon - p.lon) * escalaLon;
  const y = (punto) => (punto.lat - p.lat) * escalaLat;

  const ax = x(a), ay = y(a);
  const bx = x(b), by = y(b);
  const dx = bx - ax, dy = by - ay;
  const longitudCuadrado = dx * dx + dy * dy;

  if (longitudCuadrado === 0) {
    // a y b son el mismo punto: no hay tramo que proyectar, solo distancia a uno de los dos.
    return { fraccion: 0, separacion: distanciaMetros(p, a), distanciaDesdeA: 0 };
  }

  // Proyección del origen (p, que está en (0,0) en este plano local) sobre la
  // recta a+t*(b-a): t = -(a·(b-a)) / |b-a|^2, acotado a [0,1].
  const tSinAcotar = -(ax * dx + ay * dy) / longitudCuadrado;
  const fraccion = Math.min(1, Math.max(0, tSinAcotar));

  const proyectadoX = ax + fraccion * dx;
  const proyectadoY = ay + fraccion * dy;
  const separacion = Math.hypot(proyectadoX, proyectadoY);
  const longitudTramo = Math.sqrt(longitudCuadrado);
  const distanciaDesdeA = fraccion * longitudTramo;

  return { fraccion, separacion, distanciaDesdeA };
}

module.exports = { distanciaMetros, rumbo, diferenciaRumbo, proyectaSobreTramo };

/*
 * BLOCKFALL — collision.js
 * Utilidades puras de colisión AABB y resolución de ejes para el jugador.
 * Todos los rectángulos usan { x, y, w, h } en píxeles del mundo.
 */
(function (BF) {
  'use strict';

  function clamp(value, min, max) {
    return Math.max(min, Math.min(max, value));
  }

  /* Solape estricto: tocarse por el borde no cuenta como penetrar. */
  function rectsOverlap(a, b) {
    return a.x < b.x + b.w && a.x + a.w > b.x &&
           a.y < b.y + b.h && a.y + a.h > b.y;
  }

  function intersectsAny(rect, solids) {
    for (let i = 0; i < solids.length; i++) {
      if (rectsOverlap(rect, solids[i])) return true;
    }
    return false;
  }

  function rectFromCell(col, row, cell) {
    return { x: col * cell, y: row * cell, w: cell, h: cell };
  }

  /*
   * Resuelve el movimiento horizontal contra una lista de sólidos y los
   * límites del escenario. Usa la dirección de la velocidad para expulsar
   * al jugador hacia atrás y evita que atraviese bloques.
   */
  function resolveHorizontal(entity, solids, minX, maxX) {
    let hit = false;

    if (entity.vx > 0) {
      let limit = maxX - entity.w;
      for (let i = 0; i < solids.length; i++) {
        const s = solids[i];
        if (rectsOverlap(entity, s)) {
          limit = Math.min(limit, s.x - entity.w);
          hit = true;
        }
      }
      if (entity.x > limit) entity.x = limit;
      if (hit) entity.vx = 0;
    } else if (entity.vx < 0) {
      let limit = minX;
      for (let i = 0; i < solids.length; i++) {
        const s = solids[i];
        if (rectsOverlap(entity, s)) {
          limit = Math.max(limit, s.x + s.w);
          hit = true;
        }
      }
      if (entity.x < limit) entity.x = limit;
      if (hit) entity.vx = 0;
    } else {
      if (entity.x < minX) { entity.x = minX; hit = true; }
      if (entity.x + entity.w > maxX) { entity.x = maxX - entity.w; hit = true; }
    }

    if (entity.x < minX) { entity.x = minX; if (entity.vx < 0) entity.vx = 0; }
    if (entity.x + entity.w > maxX) { entity.x = maxX - entity.w; if (entity.vx > 0) entity.vx = 0; }

    return hit;
  }

  /*
   * Resuelve el movimiento vertical: suelo, techos y superficies de bloques.
   * Devuelve si el jugador aterrizó en algo o golpeó un techo.
   */
  function resolveVertical(entity, solids, floorY) {
    let landed = false;
    let hitCeiling = false;

    if (entity.y + entity.h > floorY) {
      entity.y = floorY - entity.h;
      if (entity.vy > 0) entity.vy = 0;
      landed = true;
    }

    for (let i = 0; i < solids.length; i++) {
      const s = solids[i];
      if (!rectsOverlap(entity, s)) continue;

      if (entity.vy >= 0) {
        entity.y = Math.min(entity.y, s.y - entity.h);
        entity.vy = 0;
        landed = true;
      } else {
        entity.y = Math.max(entity.y, s.y + s.h);
        entity.vy = 0;
        hitCeiling = true;
      }
    }

    return { landed: landed, hitCeiling: hitCeiling };
  }

  BF.Collision = Object.freeze({
    clamp: clamp,
    rectsOverlap: rectsOverlap,
    intersectsAny: intersectsAny,
    rectFromCell: rectFromCell,
    resolveHorizontal: resolveHorizontal,
    resolveVertical: resolveVertical
  });
})(globalThis.Blockfall = globalThis.Blockfall || {});

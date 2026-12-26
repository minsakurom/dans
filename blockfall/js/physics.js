/*
 * BLOCKFALL — physics.js
 * Funciones de integración con delta time: aceleración, gravedad, salto
 * variable y subdivisión del paso para evitar túneles en colisiones.
 */
(function (BF) {
  'use strict';

  function clamp(value, min, max) {
    return Math.max(min, Math.min(max, value));
  }

  /* Mueve `current` hacia `target` como máximo `maxDelta` (aceleración/frenado). */
  function approach(current, target, maxDelta) {
    if (current < target) return Math.min(current + maxDelta, target);
    if (current > target) return Math.max(current - maxDelta, target);
    return target;
  }

  function applyGravity(vy, gravity, maxFall, dt) {
    return clamp(vy + gravity * dt, -Infinity, maxFall);
  }

  /* Ventana de salto: devuelve la velocidad vertical inicial (hacia arriba). */
  function jumpVelocity(jumpSpeed) {
    return -Math.abs(jumpSpeed);
  }

  /*
   * Divide un dt grande en pasos pequeños. El jugador usa pasos de 1/120 s
   * para que a 30 fps o con caídas de frame no pueda cruzar bloques.
   */
  function forEachSubstep(dt, maxStep, callback) {
    let remaining = Math.max(0, dt);
    let guard = 0;
    const limit = Number.isFinite(dt) && dt > 0 ? 64 : 0;
    while (remaining > 1e-7 && guard < limit) {
      const step = Math.min(remaining, maxStep);
      callback(step);
      remaining -= step;
      guard++;
    }
  }

  function easeOutCubic(t) {
    const p = 1 - clamp(t, 0, 1);
    return 1 - p * p * p;
  }

  BF.Physics = Object.freeze({
    clamp: clamp,
    approach: approach,
    applyGravity: applyGravity,
    jumpVelocity: jumpVelocity,
    forEachSubstep: forEachSubstep,
    easeOutCubic: easeOutCubic
  });
})(globalThis.Blockfall = globalThis.Blockfall || {});

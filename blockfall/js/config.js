/*
 * BLOCKFALL — config.js
 * Constantes de diseño, paleta, formas de las siete piezas y curva de dificultad.
 * No contiene estado: todo lo que hay aquí es datos puros reutilizables.
 */
(function (BF) {
  'use strict';

  const CONFIG = Object.freeze({
    CANVAS_WIDTH: 960,
    CANVAS_HEIGHT: 600,
    CELL: 30,
    COLS: 32,
    ROWS: 18,
    FLOOR_Y: 540,
    DANGER_ROW: 2,

    PLAYER: Object.freeze({
      W: 24,
      H: 40,
      MOVE_SPEED: 198,
      GROUND_ACCEL: 2700,
      GROUND_DECEL: 3300,
      AIR_ACCEL: 1550,
      AIR_DECEL: 420,
      GRAVITY: 1950,
      MAX_FALL: 820,
      JUMP_SPEED: 655,
      LOW_JUMP_MULT: 2.35,
      COYOTE_TIME: 0.09,
      JUMP_BUFFER: 0.12,
      PUSH_COOLDOWN: 0.24,
      PUSH_REACH: 4,
      PUSH_ANIM: 0.2,
      WALL_LEFT: 6,
      WALL_RIGHT: 954,
      SPAWN_X: 468
    }),

    /* Tiempos en segundos. Cada nivel acelera la caída y los spawns. */
    SPAWN: Object.freeze({
      FIRST_DELAY: 1.0,
      INTERVAL_START: 2.65,
      INTERVAL_STEP: 0.18,
      INTERVAL_MIN: 0.95
    }),
    FALL: Object.freeze({
      START: 0.44,
      STEP: 0.034,
      MIN: 0.13
    }),
    TEMP: Object.freeze({
      EVERY: 4,
      LIFETIME: 6.5,
      LIFETIME_STEP: 0.24,
      LIFETIME_MIN: 4.4
    }),
    TIME: Object.freeze({
      LEVEL_DURATION: 18,
      MAX_LEVEL: 10
    }),
    SCORING: Object.freeze({
      LAND_BASE: 10,
      TEMP_LAND_BONUS: 5,
      PUSH_BONUS: 5,
      SURVIVAL_PER_SEC: 2
    }),
    EFFECTS: Object.freeze({
      MAX_PARTICLES: 450
    }),
    STORAGE_KEY: 'blockfall.best.v1',
    LEVEL_NAMES: Object.freeze([
      'CALIBRACIÓN', 'RUTINA', 'TURNO', 'PRESIÓN', 'RIESGO',
      'PELIGRO', 'CRÍTICO', 'SEVERO', 'EXTREMO', 'COLAPSO'
    ])
  });

  /*
   * Siete formas clásicas (matrices mínimas). Cada pieza tiene su propia
   * paleta para que sea identificable incluso con bloques temporales.
   * deep/light/base se usan para el bisel pixel art.
   */
  const PIECES = Object.freeze({
    I: Object.freeze({
      label: 'I', matrix: [[1, 1, 1, 1]],
      base: '#27d8f2', light: '#b6f6ff', dark: '#0a7fa0', deep: '#063247'
    }),
    O: Object.freeze({
      label: 'O', matrix: [[1, 1], [1, 1]],
      base: '#ffd23f', light: '#fff3b0', dark: '#b47a08', deep: '#4a3103'
    }),
    T: Object.freeze({
      label: 'T', matrix: [[1, 1, 1], [0, 1, 0]],
      base: '#b985ff', light: '#e9d5ff', dark: '#6d3bc4', deep: '#2d1757'
    }),
    S: Object.freeze({
      label: 'S', matrix: [[0, 1, 1], [1, 1, 0]],
      base: '#53e07d', light: '#c5f9d3', dark: '#1c8a45', deep: '#0a3a20'
    }),
    Z: Object.freeze({
      label: 'Z', matrix: [[1, 1, 0], [0, 1, 1]],
      base: '#ff5f7e', light: '#ffd0d9', dark: '#b62045', deep: '#4a0d1c'
    }),
    J: Object.freeze({
      label: 'J', matrix: [[1, 0, 0], [1, 1, 1]],
      base: '#4f9dff', light: '#c4dcff', dark: '#1a55b8', deep: '#0a234f'
    }),
    L: Object.freeze({
      label: 'L', matrix: [[0, 0, 1], [1, 1, 1]],
      base: '#ff9838', light: '#ffe0b8', dark: '#b9540a', deep: '#4d2204'
    })
  });

  /* Curva de dificultad progresiva: nivel 1..10, un nivel cada 18 s. */
  function getDifficulty(elapsed, config) {
    const cfg = config || CONFIG;
    const t = Math.max(0, Number.isFinite(elapsed) ? elapsed : 0);
    const rawLevel = 1 + Math.floor(t / cfg.TIME.LEVEL_DURATION);
    const level = Math.min(cfg.TIME.MAX_LEVEL, rawLevel);
    const levelIndex = level - 1;
    const progress = level >= cfg.TIME.MAX_LEVEL
      ? 1
      : (t - levelIndex * cfg.TIME.LEVEL_DURATION) / cfg.TIME.LEVEL_DURATION;

    return {
      level: level,
      name: cfg.LEVEL_NAMES[levelIndex],
      levelDuration: cfg.TIME.LEVEL_DURATION,
      timeToNext: level >= cfg.TIME.MAX_LEVEL
        ? 0
        : Math.max(0, (levelIndex + 1) * cfg.TIME.LEVEL_DURATION - t),
      progress: Math.max(0, Math.min(1, progress)),
      fallInterval: Math.max(cfg.FALL.MIN, cfg.FALL.START - levelIndex * cfg.FALL.STEP),
      spawnInterval: Math.max(cfg.SPAWN.INTERVAL_MIN, cfg.SPAWN.INTERVAL_START - levelIndex * cfg.SPAWN.INTERVAL_STEP),
      tempLifetime: Math.max(cfg.TEMP.LIFETIME_MIN, cfg.TEMP.LIFETIME - levelIndex * cfg.TEMP.LIFETIME_STEP)
    };
  }

  function formatScore(value) {
    const n = Math.max(0, Math.floor(Number(value) || 0));
    return String(n).padStart(6, '0');
  }

  function formatTime(seconds) {
    const total = Math.max(0, Math.floor(Number(seconds) || 0));
    const mm = String(Math.floor(total / 60)).padStart(2, '0');
    const ss = String(total % 60).padStart(2, '0');
    return mm + ':' + ss;
  }

  BF.CONFIG = CONFIG;
  BF.PIECES = PIECES;
  BF.PIECE_TYPES = Object.freeze(Object.keys(PIECES));
  BF.getDifficulty = getDifficulty;
  BF.formatScore = formatScore;
  BF.formatTime = formatTime;
})(globalThis.Blockfall = globalThis.Blockfall || {});

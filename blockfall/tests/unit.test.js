/*
 * Pruebas unitarias de BLOCKFALL (Node.js, sin dependencias).
 * Ejecutar desde la carpeta blockfall:  node --test tests/unit.test.js
 */
'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const path = require('node:path');

globalThis.Blockfall = {};
const dir = path.join(__dirname, '..', 'js');
['config.js', 'collision.js', 'physics.js', 'effects.js', 'spawner.js', 'blocks.js', 'player.js']
  .forEach((file) => require(path.join(dir, file)));

const BF = globalThis.Blockfall;
const CONF = BF.CONFIG;

/* ---------- Utilidades de prueba ---------- */

function makeRng(seed) {
  let s = (seed >>> 0) || 1;
  return function rng() {
    s = (Math.imul(s, 1664525) + 1013904223) >>> 0;
    return s / 4294967296;
  };
}

function makeInput() {
  const down = new Set();
  const pressed = new Set();
  return {
    down, pressed,
    isDown(action) { return down.has(action); },
    wasPressed(action) { return pressed.has(action); },
    press(action) { down.add(action); pressed.add(action); },
    release(action) { down.delete(action); },
    clearPressed() { pressed.clear(); }
  };
}

function makePlayer(blocks, config) {
  const conf = config || CONF;
  return new BF.Player(conf);
}

/* Simula solo al jugador (sin piezas activas) durante `duration` segundos. */
function simulatePlayer(player, input, blocks, duration, dt) {
  const stepSize = dt || 1 / 120;
  let t = 0;
  let guard = 0;
  while (t < duration - 1e-9 && guard++ < 200000) {
    const step = Math.min(stepSize, duration - t);
    player.update(step, input, blocks);
    input.clearPressed();
    t += step;
  }
}

/* Avanza el tablero hasta que la pieza activa se fije (o se agote el guard). */
function settlePieces(blocks, now, stepSeconds, startTime) {
  const step = stepSeconds || blocks.stepSeconds;
  let t = startTime || 0;
  let guard = 0;
  while (blocks.pieces.length > 0 && guard++ < 300) {
    blocks.update(step, t);
    t += step;
  }
  return t;
}

function lockSingle(blocks, spec, now, stepSeconds) {
  const piece = blocks.spawnPiece(spec);
  assert.ok(piece, 'la pieza debe poder aparecer');
  return { piece, time: settlePieces(blocks, now, stepSeconds, now) };
}

function fillColumn(blocks, col, fromRow, toRow, opts) {
  for (let r = fromRow; r <= toRow; r++) blocks.placeSeedBlock(col, r, opts);
}

/* ==========================================================================
   1. Configuración, piezas y curva de dificultad
   ========================================================================== */

test('config: existen las siete piezas clásicas y cada una tiene 4 celdas', () => {
  assert.deepEqual(BF.PIECE_TYPES.slice().sort(), ['I', 'J', 'L', 'O', 'S', 'T', 'Z']);
  for (const type of BF.PIECE_TYPES) {
    const p = BF.PIECES[type];
    assert.equal(p.label, type);
    const filled = BF.shapeCells(p.matrix).length;
    assert.equal(filled, 4, `${type} debe tener 4 celdas`);
    assert.match(p.base, /^#[0-9a-f]{6}$/i);
    assert.match(p.light, /^#[0-9a-f]{6}$/i);
    assert.match(p.dark, /^#[0-9a-f]{6}$/i);
  }
});

test('config: geometría del tablero coherente', () => {
  assert.equal(CONF.COLS * CONF.CELL, CONF.CANVAS_WIDTH);
  assert.equal(CONF.ROWS * CONF.CELL, CONF.FLOOR_Y);
  assert.ok(CONF.CANVAS_HEIGHT > CONF.FLOOR_Y);
  assert.ok(CONF.PLAYER.H <= CONF.CELL * 2);
  assert.ok(CONF.DANGER_ROW >= 0 && CONF.DANGER_ROW < CONF.ROWS);
});

test('dificultad: sube cada 18 s, se limita a 10 y acelera caída/spawn', () => {
  const d0 = BF.getDifficulty(0);
  const d1 = BF.getDifficulty(17.99);
  const d2 = BF.getDifficulty(18);
  const d10 = BF.getDifficulty(162);
  const dLate = BF.getDifficulty(9999);

  assert.equal(d0.level, 1);
  assert.equal(d0.name, 'CALIBRACIÓN');
  assert.equal(d1.level, 1);
  assert.equal(d2.level, 2);
  assert.equal(d2.name, 'RUTINA');
  assert.equal(d10.level, 10);
  assert.equal(d10.name, 'COLAPSO');
  assert.equal(dLate.level, 10);
  assert.equal(dLate.fallInterval, d10.fallInterval);
  assert.ok(d2.fallInterval < d0.fallInterval);
  assert.ok(d10.fallInterval < d2.fallInterval);
  assert.ok(d10.fallInterval >= CONF.FALL.MIN);
  assert.ok(d2.spawnInterval < d0.spawnInterval);
  assert.ok(d10.spawnInterval >= CONF.SPAWN.INTERVAL_MIN);
  assert.ok(d10.tempLifetime < d0.tempLifetime);
  assert.ok(d10.tempLifetime >= CONF.TEMP.LIFETIME_MIN);
  assert.ok(d0.fallInterval > 0 && d0.spawnInterval > 0);
});

test('formato: puntuación a 6 dígitos y tiempo mm:ss', () => {
  assert.equal(BF.formatScore(0), '000000');
  assert.equal(BF.formatScore(1234), '001234');
  assert.equal(BF.formatScore(-5), '000000');
  assert.equal(BF.formatTime(0), '00:00');
  assert.equal(BF.formatTime(59.9), '00:59');
  assert.equal(BF.formatTime(60), '01:00');
  assert.equal(BF.formatTime(754), '12:34');
});

/* ==========================================================================
   2. Colisiones y física
   ========================================================================== */

test('colisión: solape estricto (tocar el borde no penetra)', () => {
  const a = { x: 0, y: 0, w: 10, h: 10 };
  assert.equal(BF.Collision.rectsOverlap(a, { x: 10, y: 0, w: 10, h: 10 }), false);
  assert.equal(BF.Collision.rectsOverlap(a, { x: 9.9, y: 0, w: 10, h: 10 }), true);
  assert.equal(BF.Collision.rectsOverlap(a, { x: 0, y: -10, w: 10, h: 10 }), false);
  assert.equal(BF.Collision.rectsOverlap(a, { x: 0, y: 9, w: 10, h: 10 }), true);
});

test('colisión: resolución horizontal y vertical contra sólidos', () => {
  const player = { x: 0, y: 0, w: 24, h: 40, vx: 200, vy: 0 };
  const wall = { x: 100, y: 0, w: 30, h: 30 };
  player.x = 80; // se solaparía al moverse
  BF.Collision.resolveHorizontal(player, [wall], 0, 960);
  assert.equal(player.x, 76);
  assert.equal(player.vx, 0);

  player.x = 50; player.vx = -200;
  const wallLeft = { x: 30, y: 0, w: 30, h: 30 };
  BF.Collision.resolveHorizontal(player, [wallLeft], 0, 960);
  assert.equal(player.x, 60);
  assert.equal(player.vx, 0);

  const floor = { x: 0, y: 0, w: 960, h: 40, vy: 200 };
  floor.y = 500; floor.vy = 200;
  const platform = { x: 0, y: 480, w: 30, h: 30 };
  floor.y = 470; floor.h = 40; // solapa la plataforma
  const res = BF.Collision.resolveVertical(floor, [platform], 540);
  assert.equal(floor.y, 440);
  assert.equal(floor.vy, 0);
  assert.equal(res.landed, true);

  const riser = { x: 0, y: 470, w: 24, h: 40, vy: -300 };
  const ceiling = { x: 0, y: 450, w: 30, h: 30 };
  const res2 = BF.Collision.resolveVertical(riser, [ceiling], 540);
  assert.equal(riser.y, 480);
  assert.equal(riser.vy, 0);
  assert.equal(res2.hitCeiling, true);
  assert.equal(res2.landed, false);
});

test('física: subpasos suman dt, respetan el máximo y no se cuelan', () => {
  let total = 0; let calls = 0; let maxSeen = 0;
  BF.Physics.forEachSubstep(0.05, 1 / 120, (step) => {
    total += step; calls++; maxSeen = Math.max(maxSeen, step);
  });
  assert.ok(Math.abs(total - 0.05) < 1e-9);
  assert.ok(calls >= 6);
  assert.ok(maxSeen <= 1 / 120 + 1e-12);

  let none = 0;
  BF.Physics.forEachSubstep(0, 1 / 120, () => { none++; });
  assert.equal(none, 0);
});

test('física: aceleración, gravedad y velocidad de salto', () => {
  assert.equal(BF.Physics.approach(0, 100, 30), 30);
  assert.equal(BF.Physics.approach(90, 100, 30), 100);
  assert.equal(BF.Physics.approach(100, 0, 30), 70);
  assert.equal(BF.Physics.applyGravity(0, 2000, 800, 0.1), 200);
  assert.equal(BF.Physics.applyGravity(700, 2000, 800, 1), 800);
  assert.equal(BF.Physics.jumpVelocity(600), -600);
});

/* ==========================================================================
   3. Generador de piezas
   ========================================================================== */

test('spawner: rotaciones conservan las 4 celdas y vuelven al origen en 4 giros', () => {
  for (const type of BF.PIECE_TYPES) {
    const base = BF.PIECES[type].matrix;
    for (let r = 0; r < 4; r++) {
      const m = BF.rotateMatrix(base, r);
      assert.equal(BF.shapeCells(m).length, 4, `${type} rot ${r}`);
      assert.ok(Array.isArray(m) && Array.isArray(m[0]));
    }
    assert.deepEqual(BF.rotateMatrix(base, 4), base);
    assert.deepEqual(BF.rotateMatrix(base, -4), base);
  }
  assert.deepEqual(BF.rotateMatrix([[1, 1, 1, 1]], 1), [[1], [1], [1], [1]]);
});

test('spawner: bolsa de 7 sin repetidos por bolsa ni en el borde', () => {
  const spawner = new BF.Spawner(CONF, new BF.BlockSystem(CONF, makeRng(7)), makeRng(42));
  const drawn = [];
  for (let i = 0; i < 70; i++) drawn.push(spawner.nextType());

  const counts = {};
  drawn.forEach((t) => { counts[t] = (counts[t] || 0) + 1; });
  for (const type of BF.PIECE_TYPES) assert.equal(counts[type], 10, `${type} aparece 10 veces en 10 bolsas`);

  for (let b = 0; b < 10; b++) {
    const bag = drawn.slice(b * 7, b * 7 + 7);
    assert.equal(new Set(bag).size, 7, `bolsa ${b} sin repetidos`);
  }
  for (let i = 1; i < drawn.length; i++) {
    assert.notEqual(drawn[i], drawn[i - 1], `sin repetición consecutiva en índice ${i}`);
  }
});

test('spawner: cadencia inicial y respeto del intervalo de dificultad', () => {
  const rng = makeRng(99);
  const blocks = new BF.BlockSystem(CONF, rng);
  const spawner = new BF.Spawner(CONF, blocks, rng);
  const d1 = BF.getDifficulty(0);

  spawner.update(0.99, 0.99, d1);
  assert.equal(spawner.totalSpawned, 0, 'antes de FIRST_DELAY no aparece nada');
  spawner.update(0.01, 1.0, d1);
  assert.equal(spawner.totalSpawned, 1, 'aparece la primera pieza al cumplir 1 s');
  assert.equal(blocks.pieces.length, 1);

  spawner.update(d1.spawnInterval - 0.01, 3.64, d1);
  assert.equal(spawner.totalSpawned, 1, 'aún no toca la segunda pieza');
  spawner.update(0.02, 3.66, d1);
  assert.equal(spawner.totalSpawned, 2, 'la segunda pieza aparece tras spawnInterval');
  assert.equal(blocks.pieces.length, 2);
});

test('spawner: cada cuarta pieza es temporal y usa la vida útil de la dificultad', () => {
  const rng = makeRng(123);
  const blocks = new BF.BlockSystem(CONF, rng);
  const spawner = new BF.Spawner(CONF, blocks, rng);
  const d5 = BF.getDifficulty(80);
  const pieces = [];
  let tempEvents = 0;
  for (let i = 0; i < 8; i++) {
    // Tablero vacío en cada llamada para aislar la designación temporal.
    blocks.reset();
    const p = spawner.spawn(d5);
    assert.ok(p, `pieza ${i + 1} creada`);
    pieces.push(p);
    tempEvents += blocks.events.filter((e) => e.type === 'tempSpawn').length;
  }
  const tempFlags = pieces.map((p) => p.temp);
  assert.deepEqual(tempFlags, [false, false, false, true, false, false, false, true]);
  assert.equal(pieces[3].tempLifetime, d5.tempLifetime);
  assert.equal(pieces[7].tempLifetime, d5.tempLifetime);
  assert.equal(tempEvents, 2);
  // Cada pieza spawn está dentro del tablero y tiene exactamente 4 celdas.
  for (const p of pieces) {
    assert.equal(p.cells.length, 4);
    assert.ok(p.col >= 0 && p.col + p.width <= CONF.COLS);
  }
});

/* ==========================================================================
   4. Bloques: caída, colisión, acumulación, temporales, colapso
   ========================================================================== */

test('bloques: una pieza I cae desde arriba, aterriza en el suelo y se fija', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(5));
  const piece = blocks.spawnPiece({ type: 'I', matrix: [[1, 1, 1, 1]], col: 4, startRow: -1 });
  assert.equal(piece.row, -1);
  assert.equal(blocks.pieces.length, 1);

  blocks.update(blocks.stepSeconds, 0.44);
  assert.equal(piece.row, 0, 'primer paso: entra en la fila 0');
  assert.equal(blocks.grid[0][4], null);

  let guard = 0;
  while (blocks.pieces.length > 0 && guard++ < 50) blocks.update(blocks.stepSeconds, 0.44 + guard);
  assert.equal(guard, 18, 'desde la fila -1 hasta fijarse en la 17 hay 18 pasos');
  for (let c = 4; c <= 7; c++) {
    const cell = blocks.grid[17][c];
    assert.ok(cell, `celda (${c},17) ocupada`);
    assert.equal(cell.type, 'I');
    assert.equal(cell.temp, false);
  }
  assert.equal(blocks.grid[16][4], null);
  const lockEvents = blocks.events.filter((e) => e.type === 'lock');
  assert.equal(lockEvents.length, 1);
  assert.equal(lockEvents[0].cells.length, 4);
  assert.equal(lockEvents[0].temp, false);
});

test('bloques: las piezas chocan entre sí y se apilan formando plataformas', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(8));
  // Primera pieza: I horizontal en las columnas 10..13, suelo (fila 17).
  lockSingle(blocks, { type: 'I', matrix: [[1, 1, 1, 1]], col: 10, startRow: 10 }, 0);
  assert.ok(blocks.grid[17][10] && blocks.grid[17][13]);

  // Segunda pieza: I horizontal sobre la primera. Debe apoyarse en la fila 16.
  const second = blocks.spawnPiece({ type: 'I', matrix: [[1, 1, 1, 1]], col: 10, startRow: 10 });
  settlePieces(blocks, 0);
  assert.equal(blocks.pieces.length, 0);
  for (let c = 10; c <= 13; c++) {
    assert.ok(blocks.grid[16][c], `celda apilada (${c},16)`);
    assert.equal(blocks.grid[15][c], null);
  }
  assert.ok(blocks.grid[17][10], 'la base permanece intacta');
  assert.ok(second);
});

test('bloques: una pieza O se apoya de forma estable sobre dos bloques', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(9));
  blocks.placeSeedBlock(6, 17, { type: 'J' });
  blocks.placeSeedBlock(7, 17, { type: 'J' });
  const piece = blocks.spawnPiece({ type: 'O', matrix: [[1, 1], [1, 1]], col: 6, startRow: -2 });
  settlePieces(blocks, 0);
  assert.equal(piece.col, 6);
  assert.ok(blocks.grid[15][6] && blocks.grid[15][7]);
  assert.ok(blocks.grid[16][6] && blocks.grid[16][7]);
  assert.equal(blocks.grid[14][6], null);
  assert.equal(blocks.grid[17][6].pieceId !== blocks.grid[15][6].pieceId, true);
});

test('bloques: una pieza que se fija fuera del techo provoca topout sin escritura parcial', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(10));
  for (let c = 0; c < 4; c++) fillColumn(blocks, c, 0, 17, { type: 'O' });
  const before = blocks.grid.map((row) => row.map((c) => (c ? c.pieceId : null)));
  const piece = blocks.spawnPiece({ type: 'I', matrix: [[1, 1, 1, 1]], col: 0, startRow: -1 });
  blocks.update(blocks.stepSeconds, 1);
  assert.equal(blocks.pieces.length, 0);
  const topout = blocks.events.filter((e) => e.type === 'topout');
  assert.equal(topout.length, 1);
  assert.equal(topout[0].reason, 'overflow');
  assert.equal(blocks.events.filter((e) => e.type === 'lock').length, 0);
  const after = blocks.grid.map((row) => row.map((c) => (c ? c.pieceId : null)));
  assert.deepEqual(after, before, 'el tablero no cambia si la pieza no cabe');
  assert.ok(piece);
});

test('bloques: sin columnas libres para aparecer se emite topout de spawn', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(11));
  // Ocupamos artificialmente la zona de aparición con piezas activas ficticias.
  blocks.pieces.push({
    id: 9000, col: 0, row: 0, width: CONF.COLS, height: 1, stepAcc: 0,
    matrix: [new Array(CONF.COLS).fill(1)],
    cells: Array.from({ length: CONF.COLS }, (_, x) => ({ x, y: 0 })),
    type: 'I', temp: false, tempLifetime: 1
  });
  // La pieza ficticia está en fila 0; para bloquear la aparición de O en
  // filas -2/-1 usamos también otra fila -1 y -2.
  blocks.pieces.push({
    id: 9001, col: 0, row: -2, width: CONF.COLS, height: 2, stepAcc: 0,
    matrix: [new Array(CONF.COLS).fill(1), new Array(CONF.COLS).fill(1)],
    cells: Array.from({ length: CONF.COLS }, (_, x) => ({ x, y: 0 })).concat(
      Array.from({ length: CONF.COLS }, (_, x) => ({ x, y: 1 }))
    ),
    type: 'I', temp: false, tempLifetime: 1
  });
  const spawned = blocks.spawnPiece({ type: 'O', matrix: [[1, 1], [1, 1]] });
  assert.equal(spawned, null);
  const topout = blocks.events.filter((e) => e.type === 'topout');
  assert.equal(topout.length, 1);
  assert.equal(topout[0].reason, 'spawn');
});

test('bloques: los bloques temporales desaparecen exactamente al cumplir su vida útil', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(12));
  blocks.tempLifetime = 6.5;
  blocks.placeSeedBlock(20, 17, { type: 'O', pieceId: -50 }); // permanente
  lockSingle(blocks, { type: 'T', matrix: [[1, 1, 1], [0, 1, 0]], col: 5, startRow: 8, temp: true, tempLifetime: 6.5 }, 1);
  const lock = blocks.events.find((e) => e.type === 'lock');
  const lockTime = 1 + 0; // fijada en now=1
  assert.ok(lock && lock.temp === true);
  assert.ok(lock.cells.every((c) => blocks.grid[c.y][c.x].temp === true));
  const anyTemp = lock.cells[0] && blocks.grid[lock.cells[0].y][lock.cells[0].x];
  assert.ok(anyTemp);
  const expectedExpiry = lockTime + 6.5 + 0; // todas las celdas comparten expiresAt
  assert.ok(Number.isFinite(anyTemp.expiresAt));
  for (const c of lock.cells) {
    assert.equal(blocks.grid[c.y][c.x].expiresAt, anyTemp.expiresAt);
    assert.equal(blocks.grid[c.y][c.x].lifetime, 6.5);
  }
  // Nota: settlePieces avanza el reloj de simulación; las celdas se fijaron
  // en el último paso, por lo que comprobamos la expiración desde `expiresAt`.
  const expireAt = anyTemp.expiresAt;

  blocks.update(0, expireAt - 0.001);
  assert.ok(lock.cells.every((c) => blocks.grid[c.y][c.x] !== null), 'aún visibles antes del límite');
  assert.equal(blocks.events.filter((e) => e.type === 'tempExpire').length, 0);

  blocks.update(0, expireAt);
  assert.ok(lock.cells.every((c) => blocks.grid[c.y][c.x] === null), 'desaparecen al llegar el límite');
  const expired = blocks.events.filter((e) => e.type === 'tempExpire');
  assert.equal(expired.length, 1);
  assert.equal(expired[0].cells.length, 4);
  assert.ok(blocks.grid[17][20], 'los bloques permanentes no se ven afectados');
});

test('bloques: los temporales desaparecen con el reloj de juego y no antes', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(13));
  blocks.tempLifetime = 4.4;
  const piece = blocks.spawnPiece({ type: 'O', matrix: [[1, 1], [1, 1]], col: 2, startRow: 15, temp: true, tempLifetime: 4.4 });
  let now = 10;
  // startRow=15: un paso para fila 16, otro paso se bloquea contra el suelo y fija en fila 16.
  blocks.update(blocks.stepSeconds, now);
  assert.equal(piece.row, 16);
  blocks.update(blocks.stepSeconds, now); // fija en now=10, expiresAt=14.4
  assert.equal(blocks.pieces.length, 0);
  assert.equal(blocks.grid[16][2].expiresAt, 14.4);
  blocks.update(0, 14.39);
  assert.ok(blocks.grid[16][2]);
  blocks.update(0, 14.4);
  assert.equal(blocks.grid[16][2], null);
  assert.equal(blocks.grid[17][2], null, 'el suelo no es una celda de la rejilla');
});

test('bloques: isDanger detecta la franja superior de colapso', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(14));
  assert.equal(blocks.isDanger(), false);
  blocks.placeSeedBlock(0, 5, {});
  assert.equal(blocks.isDanger(), false);
  blocks.placeSeedBlock(31, 3, {});
  assert.equal(blocks.isDanger(), false);
  blocks.placeSeedBlock(31, 2, {});
  assert.equal(blocks.isDanger(), true);
});

test('bloques: la colisión incluye bloques fijados y piezas activas', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(15));
  blocks.placeSeedBlock(4, 17, { type: 'O' });
  let rects = blocks.getCollisionRects(125, 505, 24, 40, 0);
  assert.equal(rects.length, 1);
  assert.equal(rects[0].kind, 'grid');
  assert.equal(blocks.overlapsRect(125, 505, 24, 40), true);
  assert.equal(blocks.overlapsRect(126, 469, 24, 40), false, 'tocar el borde superior no solapa');
  assert.equal(blocks.overlapsRect(126, 470.5, 24, 40), true);

  // Pieza activa O en columna 5, fila 10, recién aparecida (progreso 0):
  // su fila visual es 10 - 1 + 0 = 9.
  const p = blocks.spawnPiece({ type: 'O', matrix: [[1, 1], [1, 1]], col: 5, startRow: 10 });
  assert.equal(blocks.getVisualRow(p), 9);
  assert.equal(blocks.overlapsRect(160, 280, 24, 40), true, 'solapa la pieza en caída');
  const activeRects = blocks.getCollisionRects(160, 280, 24, 40, 0).filter((r) => r.kind === 'falling');
  assert.equal(activeRects.length, 4);
  assert.equal(blocks.overlapsRect(20, 280, 24, 40), false);
});

test('bloques: la fila fantasma calcula dónde aterrizará la pieza', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(16));
  blocks.placeSeedBlock(6, 17, { type: 'L' });
  blocks.placeSeedBlock(7, 17, { type: 'L' });
  const p = blocks.spawnPiece({ type: 'O', matrix: [[1, 1], [1, 1]], col: 6, startRow: -2 });
  assert.equal(blocks.getGhostRow(p), 15);
  const p2 = blocks.spawnPiece({ type: 'I', matrix: [[1, 1, 1, 1]], col: 12, startRow: -1 });
  assert.equal(blocks.getGhostRow(p2), 17);
});

/* ==========================================================================
   5. Jugador: gravedad, movimiento, salto y colisiones
   ========================================================================== */

test('jugador: cae por gravedad y aterriza de pie en el suelo', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(20));
  const player = makePlayer(blocks);
  const input = makeInput();
  assert.equal(player.x, CONF.PLAYER.SPAWN_X);
  // Soltamos al personaje desde 200 px de altura para que la caída tenga impacto.
  player.reset(CONF.PLAYER.SPAWN_X, 300);
  simulatePlayer(player, input, blocks, 0.8);
  assert.equal(player.y, CONF.FLOOR_Y - player.h);
  assert.equal(player.vy, 0);
  assert.equal(player.onGround, true);
  assert.equal(blocks.overlapsRect(player.x, player.y, player.w, player.h), false);
  const landEvents = player.events.filter((e) => e.type === 'land');
  assert.ok(landEvents.length >= 1, 'emite evento de aterrizaje');
  assert.ok(player.landSquash >= 0);
});

test('jugador: se mueve en horizontal, frena y respeta las paredes', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(21));
  const player = makePlayer(blocks);
  const input = makeInput();
  simulatePlayer(player, input, blocks, 0.2);
  const startX = player.x;

  input.press('right');
  simulatePlayer(player, input, blocks, 0.3);
  assert.ok(player.x > startX + 20, 'avanza a la derecha');
  assert.equal(player.facing, 1);
  assert.ok(Math.abs(player.vx) <= CONF.PLAYER.MOVE_SPEED + 1e-6);

  simulatePlayer(player, input, blocks, 2.2);
  assert.ok(Math.abs(player.x - (CONF.PLAYER.WALL_RIGHT - player.w)) < 0.01, 'se detiene en la pared derecha');
  const xAtWall = player.x;

  // No debe atravesar la pared aunque siga pulsando.
  simulatePlayer(player, input, blocks, 0.5);
  assert.equal(player.x, xAtWall);

  input.release('right');
  input.press('left');
  simulatePlayer(player, input, blocks, 5.6);
  assert.ok(Math.abs(player.x - CONF.PLAYER.WALL_LEFT) < 0.01, 'se detiene en la pared izquierda');
  assert.equal(player.facing, -1);
  input.release('left');
  simulatePlayer(player, input, blocks, 0.4);
  assert.ok(Math.abs(player.vx) < 1e-6, 'frena al soltar');
});

test('jugador: salta, alcanza al menos 3 bloques de altura y vuelve al suelo', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(22));
  const player = makePlayer(blocks);
  const input = makeInput();
  simulatePlayer(player, input, blocks, 0.3);
  const groundY = player.y;
  assert.equal(player.onGround, true);

  input.press('jump');
  let minY = player.y;
  let wasAirborne = false;
  let landedBack = false;
  let t = 0;
  while (t < 1.5) {
    const step = 1 / 120;
    player.update(step, input, blocks);
    input.clearPressed(); // el salto solo se dispara en el primer subpaso
    t += step;
    minY = Math.min(minY, player.y);
    if (!player.onGround) wasAirborne = true;
    if (wasAirborne && player.onGround) { landedBack = true; break; }
  }
  input.release('jump');
  assert.equal(wasAirborne, true, 'llega a estar en el aire');
  assert.equal(landedBack, true, 'vuelve a aterrizar');
  const rise = groundY - minY;
  assert.ok(rise >= 90, `debe superar 3 celdas (90 px); logró ${rise.toFixed(1)} px`);
  assert.ok(rise <= 150, `salto razonable; logró ${rise.toFixed(1)} px`);
  assert.ok(Math.abs(player.y - groundY) < 0.01);
  assert.ok(player.events.some((e) => e.type === 'jump'));
});

test('jugador: salto variable (soltar pronto produce un salto más bajo)', () => {
  function measureJump(holdTime) {
    const blocks = new BF.BlockSystem(CONF, makeRng(23));
    const player = makePlayer(blocks);
    const input = makeInput();
    simulatePlayer(player, input, blocks, 0.3);
    const groundY = player.y;
    input.press('jump');
    let t = 0; let minY = player.y;
    while (t < 1.2) {
      if (t >= holdTime) input.release('jump');
      player.update(1 / 120, input, blocks);
      input.clearPressed();
      t += 1 / 120;
      minY = Math.min(minY, player.y);
      if (t > holdTime + 0.05 && player.onGround) break;
    }
    return groundY - minY;
  }
  const full = measureJump(0.4);
  const tap = measureJump(0.02);
  assert.ok(tap > 0);
  assert.ok(tap < full - 5, `salto corto (${tap.toFixed(1)}) < salto completo (${full.toFixed(1)})`);
});

test('jugador: no atraviesa bloques en horizontal ni en vertical', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(24));
  // Muro de 3 celdas de alto en columna 10 (x=300..330), filas 15..17.
  for (let r = 15; r <= 17; r++) blocks.placeSeedBlock(10, r, { type: 'O' });
  const player = makePlayer(blocks);
  player.x = 210; player.y = CONF.FLOOR_Y - player.h; // a 90 px del muro
  const input = makeInput();
  simulatePlayer(player, input, blocks, 0.2);
  input.press('right');
  simulatePlayer(player, input, blocks, 1.5);
  assert.ok(Math.abs(player.x - (300 - player.w)) < 0.01, `se detiene junto al muro; x=${player.x}`);
  assert.equal(blocks.overlapsRect(player.x, player.y, player.w, player.h), false);
  // Sigue empujando contra el muro: no lo cruza.
  simulatePlayer(player, input, blocks, 1.0);
  assert.ok(player.x + player.w <= 300 + 1e-6);
  input.release('right');

  // Aterrizaje sobre una plataforma de 2 celdas de alto (col 12..14, filas 16..17).
  for (let c = 12; c <= 14; c++) { blocks.placeSeedBlock(c, 16, { type: 'S' }); blocks.placeSeedBlock(c, 17, { type: 'S' }); }
  const p2 = makePlayer(blocks);
  p2.x = 372; p2.y = 360;
  simulatePlayer(p2, makeInput(), blocks, 0.45);
  assert.equal(p2.onGround, true);
  assert.ok(Math.abs(p2.y - (16 * CONF.CELL - p2.h)) < 0.05, 'se apoya sobre la plataforma');
  assert.equal(blocks.overlapsRect(p2.x, p2.y, p2.w, p2.h), false);
  // Empujar contra la plataforma no lo introduce en ella.
  const input2 = makeInput();
  input2.press('right');
  simulatePlayer(p2, input2, blocks, 1.0);
  assert.equal(blocks.overlapsRect(p2.x, p2.y, p2.w, p2.h), false);
});

test('jugador: no se cuela aunque caiga a gran velocidad ni con dt de 50 ms', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(25));
  blocks.placeSeedBlock(15, 17, { type: 'T' });
  blocks.placeSeedBlock(16, 17, { type: 'T' });
  const player = makePlayer(blocks);
  player.x = 15 * CONF.CELL + 3; // sobre la columna 15
  player.y = 30;
  player.vy = CONF.PLAYER.MAX_FALL;
  const input = makeInput();
  // Pasos grandes de 50 ms, como el peor caso permitido por el bucle.
  simulatePlayer(player, input, blocks, 1.0, 0.05);
  assert.ok(Math.abs(player.y - (17 * CONF.CELL - player.h)) < 0.05, `debe quedar sobre el bloque; y=${player.y}`);
  assert.equal(player.onGround, true);
  assert.equal(blocks.overlapsRect(player.x, player.y, player.w, player.h), false);
});

test('jugador: una pieza que cae sobre él acaba solapándolo (condición de crush)', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(26));
  const player = makePlayer(blocks);
  const input = makeInput();
  simulatePlayer(player, input, blocks, 0.3);
  // O en columnas 14-15 (x=420..480); el jugador está en x=468..492: la
  // celda derecha (450..480) solapa su hitbox (468..492).
  const piece = blocks.spawnPiece({ type: 'O', matrix: [[1, 1], [1, 1]], col: 14, startRow: 5 });
  let now = 0;
  let crushed = false;
  let guard = 0;
  while (guard++ < 60 && blocks.pieces.length > 0) {
    blocks.update(blocks.stepSeconds, now);
    now += blocks.stepSeconds;
    if (blocks.overlapsRect(player.x, player.y, player.w, player.h)) { crushed = true; break; }
  }
  assert.equal(crushed, true, 'la pieza debe acabar penetrando el espacio del jugador');
  assert.ok(piece);
});

/* ==========================================================================
   6. Empuje de bloques apoyados
   ========================================================================== */

test('empuje: mueve una columna apoyada, puntúa una vez por pieza y se puede devolver', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(30));
  blocks.placeSeedBlock(10, 15, { type: 'T', pieceId: 77 });
  blocks.placeSeedBlock(10, 16, { type: 'T', pieceId: 77 });
  blocks.placeSeedBlock(10, 17, { type: 'T', pieceId: 77 });
  const player = { x: 300 - CONF.PLAYER.W, y: CONF.FLOOR_Y - CONF.PLAYER.H, w: CONF.PLAYER.W, h: CONF.PLAYER.H };

  const r1 = blocks.tryPush(player, 1);
  assert.equal(r1.pushed, true);
  assert.equal(r1.fromCol, 10);
  assert.equal(r1.col, 11);
  assert.equal(r1.top, 15);
  assert.equal(r1.bottom, 17);
  assert.deepEqual(r1.newlyPushedPieceIds, [77]);
  for (let r = 15; r <= 17; r++) {
    assert.equal(blocks.grid[r][10], null, `origen (10,${r}) vacío`);
    assert.ok(blocks.grid[r][11], `destino (11,${r}) ocupado`);
  }
  assert.ok(blocks.events.some((e) => e.type === 'push' && e.cells.length === 3 && e.dir === 1));

  // Segundo empuje de la misma pieza: el jugador avanza una celda (como haría
  // manteniendo D) y vuelve a empujar; se mueve, pero ya no vuelve a puntuar.
  player.x = 11 * CONF.CELL - player.w;
  const r2 = blocks.tryPush(player, 1);
  assert.equal(r2.pushed, true);
  assert.equal(r2.col, 12);
  assert.equal(r2.newlyPushed, false);
  assert.deepEqual(r2.newlyPushedPieceIds, []);

  // Desde el otro lado se empuja de vuelta a la izquierda.
  const playerRight = { x: 13 * CONF.CELL, y: player.y, w: player.w, h: player.h };
  const r3 = blocks.tryPush(playerRight, -1);
  assert.equal(r3.pushed, true);
  assert.equal(r3.col, 11);
  assert.equal(r3.dir, -1);
  assert.equal(r3.newlyPushed, false);
  assert.ok(blocks.grid[17][11]);
});

test('empuje: rechaza bloques sin apoyo, destinos ocupados y paredes', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(31));
  const player = (x) => ({ x: x, y: CONF.FLOOR_Y - CONF.PLAYER.H, w: CONF.PLAYER.W, h: CONF.PLAYER.H });

  // Bloque flotante en fila 16 (sin nada debajo): no está apoyado.
  blocks.placeSeedBlock(10, 16, { type: 'T', pieceId: 70 });
  let res = blocks.tryPush(player(300 - 24), 1);
  assert.equal(res.pushed, false);
  assert.equal(res.reason, 'unsupported');
  assert.ok(blocks.grid[16][10]);

  // Torre apoyada de 2 celdas de ancho (cols 20-21, filas 16-17): al empujar
  // hacia la derecha el destino (col 21) está ocupado en la fila 17.
  blocks.placeSeedBlock(20, 16, { type: 'J', pieceId: 71 });
  blocks.placeSeedBlock(20, 17, { type: 'J', pieceId: 71 });
  blocks.placeSeedBlock(21, 17, { type: 'J', pieceId: 72 });
  res = blocks.tryPush(player(20 * CONF.CELL - 24), 1);
  assert.equal(res.pushed, false);
  assert.equal(res.reason, 'blocked');
  assert.ok(blocks.grid[17][20]);
  // El bloque flotante de la columna 10 no se movió.
  assert.ok(blocks.grid[16][10]);

  // Torre contra la pared derecha (columna 31): no puede salir del tablero.
  blocks.reset();
  blocks.placeSeedBlock(31, 16, { type: 'Z', pieceId: 73 });
  blocks.placeSeedBlock(31, 17, { type: 'Z', pieceId: 73 });
  res = blocks.tryPush(player(31 * CONF.CELL - 24), 1);
  assert.equal(res.pushed, false);
  assert.equal(res.reason, 'wall');
  assert.ok(blocks.grid[17][31]);

  // Sin bloque al alcance: reason none.
  blocks.reset();
  res = blocks.tryPush(player(300 - 24), 1);
  assert.equal(res.pushed, false);
  assert.equal(res.reason, 'none');
});

test('empuje: no mueve bloques hacia una pieza en caída ni provoca solapes', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(32));
  blocks.placeSeedBlock(10, 17, { type: 'I', pieceId: 80 });
  const player = { x: 300 - 24, y: CONF.FLOOR_Y - 40, w: 24, h: 40 };

  // Pieza activa situada en la columna 11 con su fila visual en la 17:
  // row=18 y progreso 0 => visual = 18 - 1 + 0 = 17.
  blocks.pieces.push({
    id: 500, col: 11, row: 18, width: 1, height: 1, stepAcc: 0,
    matrix: [[1]], cells: [{ x: 0, y: 0 }], type: 'I', temp: false, tempLifetime: 5
  });
  let res = blocks.tryPush(player, 1);
  assert.equal(res.pushed, false);
  assert.equal(res.reason, 'falling');
  assert.ok(blocks.grid[17][10], 'la torre no se movió');
  assert.equal(blocks.grid[17][11], null);

  // Si la pieza en caída ya no ocupa el destino, el empuje sí se realiza.
  blocks.pieces[0].row = 10;
  res = blocks.tryPush(player, 1);
  assert.equal(res.pushed, true);
  assert.ok(blocks.grid[17][11]);
});

test('jugador + tablero: E empuja una torre, entra en recarga y la animación se activa', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(33));
  blocks.placeSeedBlock(10, 16, { type: 'T', pieceId: 90 });
  blocks.placeSeedBlock(10, 17, { type: 'T', pieceId: 90 });
  const player = makePlayer(blocks);
  player.x = 300 - player.w;
  player.y = CONF.FLOOR_Y - player.h;
  const input = makeInput();
  input.press('push');

  // Primer subpaso: aterriza (onGround) y empuja.
  player.update(1 / 120, input, blocks);
  input.clearPressed();
  assert.ok(blocks.grid[16][11] && blocks.grid[17][11], 'la torre se movió a la columna 11');
  assert.equal(blocks.grid[17][10], null);
  assert.ok(player.pushAnim > 0, 'animación de empuje activa');
  assert.ok(player.pushCooldown > 0, 'recarga activa');
  assert.ok(blocks.events.some((e) => e.type === 'push'));

  // Mientras dura la recarga no se mueve otra vez.
  const before = blocks.grid[17][11];
  let t = 0;
  while (t < 0.2) { player.update(1 / 120, input, blocks); t += 1 / 120; }
  assert.equal(blocks.grid[17][11], before);
  assert.equal(blocks.grid[17][12], null);

  // Al agotarse la recarga, el jugador da un paso y sigue pulsando: vuelve a empujar.
  player.x = 330 - player.w;
  t = 0;
  while (t < 0.25) { player.update(1 / 120, input, blocks); t += 1 / 120; }
  assert.ok(blocks.grid[16][12] && blocks.grid[17][12], 'segundo empuje tras la recarga');
  assert.equal(blocks.grid[17][11], null);
  assert.ok(player.pushCooldown > 0, 'la recarga se reinicia');
});

test('jugador + tablero: el empuje no introduce al jugador dentro de bloques', () => {
  const blocks = new BF.BlockSystem(CONF, makeRng(34));
  // Pasillo: torre en col 10 y otra en col 12; el jugador está en el hueco 11
  // (x=330..354) mirando a la derecha. Empujar la torre 12 hacia la 13 es válido.
  // Si la 13 está ocupada, el empuje falla y nadie queda incrustado.
  for (let r = 16; r <= 17; r++) {
    blocks.placeSeedBlock(10, r, { type: 'L', pieceId: 91 });
    blocks.placeSeedBlock(12, r, { type: 'L', pieceId: 92 });
    blocks.placeSeedBlock(13, r, { type: 'L', pieceId: 93 });
  }
  const player = makePlayer(blocks);
  player.x = 11 * 30; player.y = CONF.FLOOR_Y - player.h;
  const input = makeInput();
  input.press('push');
  for (let i = 0; i < 60; i++) {
    player.update(1 / 120, input, blocks);
    input.clearPressed();
    assert.equal(blocks.overlapsRect(player.x, player.y, player.w, player.h), false, 'nunca queda incrustado');
    assert.equal(player.pushCooldown >= 0, true);
  }
  // La torre 12 no se movió porque la 13 estaba ocupada.
  assert.ok(blocks.grid[17][12] && blocks.grid[17][13]);
  assert.ok(player.events.some((e) => e.type === 'pushFail'));
});

/* ==========================================================================
   7. Efectos (sin DOM)
   ========================================================================== */

test('efectos: partículas, textos, ondas, flashes y sacudida se actualizan y caducan', () => {
  const fx = new BF.Effects(CONF);
  fx.dust(100, 100, 5, {});
  fx.popup(100, 80, '+10', '#ffd23f', 16);
  fx.ring(100, 100, '#ffd23f', 50, 0.3, 3);
  fx.flash('#ffffff', 0.2, 0.2);
  fx.shake(10);
  fx.shatterCells([{ x: 2, y: 3, type: 'T' }, { x: 3, y: 3, type: 'T' }], 30);
  fx.lockBurst([{ x: 1, y: 17 }], { type: 'I' }, 30);
  fx.crushBurst(200, 500);

  assert.ok(fx.particles.length >= 5 + 12 + 5 + 46);
  assert.equal(fx.texts.length, 1);
  assert.equal(fx.rings.length, 1);
  assert.equal(fx.flashes.length, 1);
  assert.ok(fx.shakeAmount > 0);
  assert.ok(fx.getShakeOffset(1.234).x !== 0 || fx.getShakeOffset(1.234).y !== 0);

  for (let i = 0; i < 200; i++) fx.update(1 / 60);
  assert.equal(fx.particles.length, 0, 'todas las partículas caducan');
  assert.equal(fx.texts.length, 0);
  assert.equal(fx.rings.length, 0);
  assert.equal(fx.flashes.length, 0);
  assert.equal(fx.shakeAmount, 0);

  // Límite de partículas
  for (let i = 0; i < 1200; i++) fx.dust(0, 0, 1, {});
  assert.ok(fx.particles.length <= CONF.EFFECTS.MAX_PARTICLES);
  fx.reset();
  assert.equal(fx.particles.length, 0);
});

/*
 * BLOCKFALL — spawner.js
 * Generador de piezas: bolsa aleatoria de las 7 formas clásicas (sin
 * repeticiones injustas), rotaciones aleatorias, cadencia por dificultad
 * y designación periódica de piezas temporales.
 */
(function (BF) {
  'use strict';

  /* Rotación horaria de una matriz rectangular. */
  function rotateMatrix(matrix, times) {
    let current = matrix.map((row) => row.slice());
    const turns = ((times % 4) + 4) % 4;
    for (let t = 0; t < turns; t++) {
      const h = current.length;
      const w = current[0].length;
      const rotated = [];
      for (let x = 0; x < w; x++) {
        const line = [];
        for (let y = h - 1; y >= 0; y--) line.push(current[y][x]);
        rotated.push(line);
      }
      current = rotated;
    }
    return current;
  }

  class Spawner {
    constructor(config, blocks, rng) {
      this.conf = config;
      this.blocks = blocks;
      this.rng = typeof rng === 'function' ? rng : Math.random;
      this.events = [];
      this.reset();
    }

    reset() {
      this.bag = [];
      this.timer = this.conf.SPAWN.FIRST_DELAY;
      this.totalSpawned = 0;
      this.lastType = null;
      this.events = [];
    }

    _shuffle(array) {
      for (let i = array.length - 1; i > 0; i--) {
        const j = Math.floor(this.rng() * (i + 1));
        const tmp = array[i];
        array[i] = array[j];
        array[j] = tmp;
      }
      return array;
    }

    /* Bolsa de 7: cada forma aparece exactamente una vez por bolsa. */
    nextType() {
      if (this.bag.length === 0) {
        this.bag = this._shuffle(BF.PIECE_TYPES.slice());
        // Evita que el último tipo de una bolsa sea el primero de la siguiente.
        if (this.lastType && this.bag[this.bag.length - 1] === this.lastType) {
          const swapAt = Math.floor(this.rng() * (this.bag.length - 1));
          const tmp = this.bag[swapAt];
          this.bag[swapAt] = this.bag[this.bag.length - 1];
          this.bag[this.bag.length - 1] = tmp;
        }
      }
      const type = this.bag.pop();
      this.lastType = type;
      return type;
    }

    update(dt, elapsed, difficulty) {
      this.timer -= dt;
      // Epsilon: absorbe el error de coma flotante al acumular subpasos.
      if (this.timer > 1e-9) return;
      this.timer += difficulty.spawnInterval;
      if (this.timer <= 0) this.timer = difficulty.spawnInterval;
      this.spawn(difficulty);
    }

    spawn(difficulty) {
      const type = this.nextType();
      const base = BF.PIECES[type];
      const rotation = Math.floor(this.rng() * 4) % 4;
      const matrix = rotateMatrix(base.matrix, rotation);
      const nextIndex = this.totalSpawned + 1;
      const temp = nextIndex % this.conf.TEMP.EVERY === 0;

      const piece = this.blocks.spawnPiece({
        type: type,
        matrix: matrix,
        temp: temp,
        tempLifetime: difficulty.tempLifetime
      });

      if (piece) {
        this.totalSpawned++;
        this.events.push({
          type: 'spawn', pieceId: piece.id, pieceType: type,
          rotation: rotation, temp: temp, piece: piece
        });
      }
      return piece;
    }
  }

  BF.Spawner = Spawner;
  BF.rotateMatrix = rotateMatrix;
})(globalThis.Blockfall = globalThis.Blockfall || {});

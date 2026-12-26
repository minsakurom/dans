/*
 * BLOCKFALL — blocks.js
 * Sistema de tablero y piezas: las siete formas caen desde arriba, chocan
 * contra el suelo y entre sí, se acumulan como plataformas, pueden ser
 * temporales y las columnas apoyadas se pueden empujar horizontalmente.
 */
(function (BF) {
  'use strict';

  const { clamp, rectsOverlap, intersectsAny } = BF.Collision;

  function shapeCells(matrix) {
    const cells = [];
    for (let y = 0; y < matrix.length; y++) {
      for (let x = 0; x < matrix[y].length; x++) {
        if (matrix[y][x]) cells.push({ x: x, y: y });
      }
    }
    return cells;
  }

  class BlockSystem {
    constructor(config, rng) {
      this.conf = config;
      this.rng = typeof rng === 'function' ? rng : Math.random;
      this.CELL = config.CELL;
      this.COLS = config.COLS;
      this.ROWS = config.ROWS;
      this.FLOOR_Y = config.FLOOR_Y;
      this.stepSeconds = config.FALL.START;
      this.tempLifetime = config.TEMP.LIFETIME;
      this.reset();
    }

    reset() {
      this.grid = [];
      for (let r = 0; r < this.ROWS; r++) {
        this.grid.push(new Array(this.COLS).fill(null));
      }
      this.pieces = [];
      this.events = [];
      this.nextId = 1;
      this.seedId = 0;
      this.pushedPieceIds = new Set();
      this.stepSeconds = this.conf.FALL.START;
      this.tempLifetime = this.conf.TEMP.LIFETIME;
    }

    /* ---------- Consultas de tablero ---------- */

    inBounds(col, row) {
      return col >= 0 && col < this.COLS && row >= 0 && row < this.ROWS;
    }

    /*
     * Comprueba si una matriz puede ocupar (col,row). Las filas negativas
     * representan la zona de aparición sobre el tablero.
     */
    canPlace(matrix, col, row, ignoreId, checkActive) {
      const h = matrix.length;
      for (let ry = 0; ry < h; ry++) {
        const line = matrix[ry];
        for (let rx = 0; rx < line.length; rx++) {
          if (!line[rx]) continue;
          const x = col + rx;
          const y = row + ry;
          if (x < 0 || x >= this.COLS || y >= this.ROWS) return false;
          if (y >= 0 && this.grid[y][x]) return false;
          if (checkActive !== false) {
            for (let p = 0; p < this.pieces.length; p++) {
              const other = this.pieces[p];
              if (other.id === ignoreId) continue;
              for (let c = 0; c < other.cells.length; c++) {
                const oc = other.cells[c];
                if (other.col + oc.x === x && other.row + oc.y === y) return false;
              }
            }
          }
        }
      }
      return true;
    }

    findSpawnColumns(matrix, startRow) {
      const width = matrix[0].length;
      const valid = [];
      for (let col = 0; col <= this.COLS - width; col++) {
        if (this.canPlace(matrix, col, startRow, null, true)) valid.push(col);
      }
      return valid;
    }

    getVisualRow(piece) {
      const progress = clamp(piece.stepAcc / this.stepSeconds, 0, 1);
      return piece.row - 1 + progress;
    }

    /* Fila más baja a la que llegaría la pieza si siguiera cayendo. */
    getGhostRow(piece) {
      let row = piece.row;
      let guard = 0;
      while (guard++ < this.ROWS + 8 && this.canPlace(piece.matrix, piece.col, row + 1, piece.id, false)) {
        row++;
      }
      return row;
    }

    getActiveCellRects(piece) {
      const rects = [];
      const visualRow = this.getVisualRow(piece);
      for (let i = 0; i < piece.cells.length; i++) {
        const c = piece.cells[i];
        const x = (piece.col + c.x) * this.CELL;
        const y = (visualRow + c.y) * this.CELL;
        if (y + this.CELL <= 0) continue; // todavía sobre el techo
        rects.push({
          x: x, y: y, w: this.CELL, h: this.CELL,
          kind: 'falling', pieceId: piece.id, type: piece.type, temp: piece.temp
        });
      }
      return rects;
    }

    /*
     * Devuelve todos los rectángulos sólidos (bloques fijados + piezas
     * activas) que solapan el área indicada ampliada por `margin`.
     */
    getCollisionRects(x, y, w, h, margin) {
      const m = margin || 0;
      const C = this.CELL;
      const left = x - m;
      const top = y - m;
      const right = x + w + m;
      const bottom = y + h + m;
      const out = [];

      const c0 = Math.floor(left / C);
      const c1 = Math.floor((right - 0.0001) / C);
      const r0 = Math.floor(top / C);
      const r1 = Math.floor((bottom - 0.0001) / C);

      for (let r = r0; r <= r1; r++) {
        if (r < 0 || r >= this.ROWS) continue;
        for (let c = c0; c <= c1; c++) {
          if (c < 0 || c >= this.COLS) continue;
          const cell = this.grid[r][c];
          if (cell) {
            out.push({
              x: c * C, y: r * C, w: C, h: C,
              kind: 'grid', type: cell.type, temp: cell.temp
            });
          }
        }
      }

      const expanded = { x: left, y: top, w: right - left, h: bottom - top };
      for (let p = 0; p < this.pieces.length; p++) {
        const rects = this.getActiveCellRects(this.pieces[p]);
        for (let i = 0; i < rects.length; i++) {
          if (rectsOverlap(expanded, rects[i])) out.push(rects[i]);
        }
      }
      return out;
    }

    /* ¿El rectángulo indicado penetra algún bloque o pieza en caída? */
    overlapsRect(x, y, w, h) {
      const rect = { x: x, y: y, w: w, h: h };
      return intersectsAny(rect, this.getCollisionRects(x, y, w, h, 0));
    }

    isAreaClearOfActive(x, y, w, h) {
      const rect = { x: x, y: y, w: w, h: h };
      for (let p = 0; p < this.pieces.length; p++) {
        const rects = this.getActiveCellRects(this.pieces[p]);
        for (let i = 0; i < rects.length; i++) {
          if (rectsOverlap(rect, rects[i])) return false;
        }
      }
      return true;
    }

    /* ¿La pila fijada ya ocupa la franja superior de colapso? */
    isDanger() {
      const rows = Math.min(this.ROWS, this.conf.DANGER_ROW + 1);
      for (let r = 0; r < rows; r++) {
        for (let c = 0; c < this.COLS; c++) {
          if (this.grid[r][c]) return true;
        }
      }
      return false;
    }

    /* ---------- Aparición, caída y fijación ---------- */

    spawnPiece(spec) {
      const matrix = spec.matrix;
      const width = matrix[0].length;
      const startRow = spec.startRow !== undefined ? spec.startRow : -matrix.length;
      let col = spec.col;

      if (col === undefined || col === null) {
        const valid = this.findSpawnColumns(matrix, startRow);
        if (valid.length === 0) {
          this.events.push({ type: 'topout', reason: 'spawn', piece: null });
          return null;
        }
        col = valid[Math.floor(this.rng() * valid.length) % valid.length];
      } else if (!this.canPlace(matrix, col, startRow, null, true)) {
        return null;
      }

      const piece = {
        id: this.nextId++,
        type: spec.type,
        matrix: matrix,
        cells: shapeCells(matrix),
        width: width,
        height: matrix.length,
        col: col,
        row: startRow,
        temp: Boolean(spec.temp),
        tempLifetime: spec.tempLifetime !== undefined ? spec.tempLifetime : this.tempLifetime,
        stepAcc: 0
      };

      this.pieces.push(piece);
      if (piece.temp) {
        this.events.push({ type: 'tempSpawn', pieceId: piece.id, pieceType: piece.type, lifetime: piece.tempLifetime });
      }
      return piece;
    }

    lockPiece(piece, now) {
      const placed = [];
      let overflow = false;

      for (let i = 0; i < piece.cells.length; i++) {
        const x = piece.col + piece.cells[i].x;
        const y = piece.row + piece.cells[i].y;
        if (x < 0 || x >= this.COLS || y < 0 || y >= this.ROWS || this.grid[y][x]) {
          overflow = true;
          continue;
        }
        placed.push({ x: x, y: y });
      }

      if (overflow) {
        this.events.push({ type: 'topout', reason: 'overflow', piece: piece, row: piece.row });
        return;
      }

      const lifetime = piece.temp ? piece.tempLifetime : 0;
      const expiresAt = piece.temp ? now + lifetime : Infinity;

      for (let i = 0; i < placed.length; i++) {
        const pos = placed[i];
        this.grid[pos.y][pos.x] = {
          pieceId: piece.id,
          type: piece.type,
          temp: piece.temp,
          placedAt: now,
          expiresAt: expiresAt,
          lifetime: lifetime
        };
      }

      this.events.push({ type: 'lock', piece: piece, cells: placed, temp: piece.temp });
    }

    update(dt, now) {
      let i = 0;
      while (i < this.pieces.length) {
        const piece = this.pieces[i];
        piece.stepAcc += dt;
        let guard = 0;
        let locked = false;
        while (piece.stepAcc >= this.stepSeconds && guard < 12) {
          piece.stepAcc -= this.stepSeconds;
          guard++;
          if (this.canPlace(piece.matrix, piece.col, piece.row + 1, piece.id, false)) {
            piece.row++;
          } else {
            this.lockPiece(piece, now);
            locked = true;
            break;
          }
        }
        if (locked) this.pieces.splice(i, 1);
        else i++;
      }
      this.expireTemporary(now);
    }

    expireTemporary(now) {
      const expired = new Map();
      for (let r = 0; r < this.ROWS; r++) {
        for (let c = 0; c < this.COLS; c++) {
          const cell = this.grid[r][c];
          if (cell && cell.temp && now >= cell.expiresAt) {
            this.grid[r][c] = null;
            if (!expired.has(cell.pieceId)) expired.set(cell.pieceId, []);
            expired.get(cell.pieceId).push({ x: c, y: r, type: cell.type });
          }
        }
      }
      expired.forEach((cells, pieceId) => {
        this.events.push({ type: 'tempExpire', pieceId: pieceId, cells: cells });
      });
    }

    /* ---------- Empuje horizontal de columnas apoyadas ---------- */

    /*
     * El jugador empuja con E. Se busca una celda sólida junto a su costado
     * en la dirección en la que mira, se expande la columna vertical
     * contigua y solo se mueve si toda la columna se apoya en el suelo.
     * El destino debe estar libre de bloques, piezas activas y del jugador.
     */
    tryPush(player, dir) {
      const P = this.conf.PLAYER;
      const C = this.CELL;
      const reach = P.PUSH_REACH;
      const candidates = [];

      const c0 = clamp(Math.floor((player.x - reach) / C), 0, this.COLS - 1);
      const c1 = clamp(Math.floor((player.x + player.w + reach - 0.0001) / C), 0, this.COLS - 1);
      const r0 = clamp(Math.floor((player.y + 2) / C), 0, this.ROWS - 1);
      const r1 = clamp(Math.floor((player.y + player.h - 2 - 0.0001) / C), 0, this.ROWS - 1);

      for (let r = r1; r >= r0; r--) {
        for (let c = c0; c <= c1; c++) {
          if (!this.grid[r][c]) continue;
          const cellX = c * C;
          const cellY = r * C;
          // La celda debe solaparse verticalmente con el cuerpo del jugador.
          if (cellY + C <= player.y + 1 || cellY >= player.y + player.h - 1) continue;

          let gap;
          if (dir > 0) {
            if (cellX < player.x + player.w - 0.5) continue;
            gap = cellX - (player.x + player.w);
          } else {
            if (cellX + C > player.x + 0.5) continue;
            gap = player.x - (cellX + C);
          }
          if (gap < -0.01 || gap > reach + 0.01) continue;
          candidates.push({ col: c, row: r, gap: gap });
        }
      }

      if (candidates.length === 0) {
        return { pushed: false, reason: 'none' };
      }

      candidates.sort((a, b) => (a.gap - b.gap) || (b.row - a.row));
      const contact = candidates[0];
      const col = contact.col;

      let top = contact.row;
      let bottom = contact.row;
      while (top - 1 >= 0 && this.grid[top - 1][col]) top--;
      while (bottom + 1 < this.ROWS && this.grid[bottom + 1][col]) bottom++;

      // Solo columnas que descansan sobre el suelo (apoyadas).
      if (bottom !== this.ROWS - 1) {
        return { pushed: false, reason: 'unsupported', col: col, row: contact.row };
      }

      const destCol = col + dir;
      if (destCol < 0 || destCol >= this.COLS) {
        return { pushed: false, reason: 'wall', col: col, row: contact.row };
      }

      const playerRect = { x: player.x, y: player.y, w: player.w, h: player.h };
      for (let r = top; r <= bottom; r++) {
        if (this.grid[r][destCol]) {
          return { pushed: false, reason: 'blocked', col: col, row: contact.row };
        }
        const destRect = { x: destCol * C, y: r * C, w: C, h: C };
        if (rectsOverlap(destRect, playerRect)) {
          return { pushed: false, reason: 'player', col: col, row: contact.row };
        }
        if (!this.isAreaClearOfActive(destRect.x, destRect.y, destRect.w, destRect.h)) {
          return { pushed: false, reason: 'falling', col: col, row: contact.row };
        }
      }

      const moved = [];
      const newly = new Set();
      for (let r = top; r <= bottom; r++) {
        const cell = this.grid[r][col];
        this.grid[r][col] = null;
        this.grid[r][destCol] = cell;
        moved.push({
          fromCol: col, toCol: destCol, row: r,
          pieceId: cell.pieceId, type: cell.type, temp: cell.temp
        });
        if (!this.pushedPieceIds.has(cell.pieceId)) newly.add(cell.pieceId);
      }
      moved.forEach((m) => this.pushedPieceIds.add(m.pieceId));

      const newlyIds = Array.from(newly);
      this.events.push({
        type: 'push', dir: dir, fromCol: col, toCol: destCol,
        top: top, bottom: bottom, cells: moved, newlyPushedPieceIds: newlyIds
      });

      return {
        pushed: true, dir: dir, fromCol: col, col: destCol, top: top, bottom: bottom,
        cells: moved, newlyPushedPieceIds: newlyIds, newlyPushed: newlyIds.length > 0
      };
    }

    /* ---------- Utilidad para pruebas y depuración ---------- */

    placeSeedBlock(col, row, options) {
      if (!this.inBounds(col, row) || this.grid[row][col]) return null;
      const opts = options || {};
      const temp = Boolean(opts.temp);
      const lifetime = temp ? (opts.lifetime !== undefined ? opts.lifetime : this.tempLifetime) : 0;
      const now = opts.now !== undefined ? opts.now : 0;
      const cell = {
        pieceId: opts.pieceId !== undefined ? opts.pieceId : --this.seedId,
        type: opts.type || 'J',
        temp: temp,
        placedAt: now,
        expiresAt: temp ? now + lifetime : Infinity,
        lifetime: lifetime
      };
      this.grid[row][col] = cell;
      return cell;
    }
  }

  BF.BlockSystem = BlockSystem;
  BF.shapeCells = shapeCells;
})(globalThis.Blockfall = globalThis.Blockfall || {});

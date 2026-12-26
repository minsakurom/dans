/*
 * BLOCKFALL — game.js
 * Punto de coordinación: estados (menu, playing, paused, gameover), bucle
 * principal con delta time, puntuación, dificultad progresiva y conexión
 * entre entrada, jugador, bloques, generador, efectos y UI.
 */
(function (BF) {
  'use strict';

  const MAX_STEP = 1 / 120; // subpasos de física para evitar túneles
  const MAX_FRAME_DT = 0.05; // nunca simular más de 50 ms por frame
  const GAMEOVER_TEXT = Object.freeze({
    crush: 'APLASTADO POR UNA PIEZA',
    topout: 'LA TORRE COLAPSÓ · SIN ESPACIO ARRIBA'
  });

  class Game {
    constructor(canvas, options) {
      const opts = options || {};
      this.canvas = canvas;
      this.conf = BF.CONFIG;
      this.PIECES = BF.PIECES;
      this.P = this.conf.PLAYER;
      this.C = this.conf.CELL;
      this.W = this.conf.CANVAS_WIDTH;
      this.H = this.conf.CANVAS_HEIGHT;

      this.state = 'menu';
      this.lastTimestamp = null;
      this.rafId = null;
      this.elapsed = 0;
      this.score = 0;
      this.piecesPlaced = 0;
      this.level = 1;
      this.levelName = this.conf.LEVEL_NAMES[0];
      this.difficulty = BF.getDifficulty(0, this.conf);
      this.survivalAcc = 0;
      this.danger = false;
      this.tempTipShown = false;
      this.gameOverReason = null;
      this.newBest = false;

      const rng = typeof opts.rng === 'function' ? opts.rng : Math.random;

      this.input = opts.input || new BF.InputManager(document);
      this.ui = opts.ui || new BF.UIManager(this.conf);
      this.effects = opts.effects || new BF.Effects(this.conf);
      this.renderer = opts.renderer || new BF.Renderer(canvas, this.conf);
      this.blocks = new BF.BlockSystem(this.conf, rng);
      this.player = new BF.Player(this.conf);
      // El generador debe usar exactamente el mismo BlockSystem del juego.
      this.blocks.rng = rng;
      this.spawner = new BF.Spawner(this.conf, this.blocks, rng);

      this.best = this.loadBest();

      this.ui.bind({
        onStart: () => this.startRun(),
        onPause: () => this.togglePause(),
        onResume: () => this.resume(),
        onRestart: () => this.startRun(),
        onHome: () => this.goHome()
      });

      this._onVisibility = this._onVisibility.bind(this);
      this._onResize = () => this.renderer.resize();
      document.addEventListener('visibilitychange', this._onVisibility);
      window.addEventListener('resize', this._onResize);

      this.ui.setBest(this.best);
      this.ui.showScreen('menu', { best: this.best });
      this.syncUi();

      this._frame = this._frame.bind(this);
      this.rafId = window.requestAnimationFrame(this._frame);
    }

    /* ---------------- Récord local (opcional, a prueba de fallos) ---------------- */

    loadBest() {
      try {
        const raw = window.localStorage.getItem(this.conf.STORAGE_KEY);
        const n = parseInt(raw, 10);
        return Number.isFinite(n) && n > 0 ? n : 0;
      } catch (err) {
        return 0;
      }
    }

    saveBest() {
      try {
        window.localStorage.setItem(this.conf.STORAGE_KEY, String(this.best));
      } catch (err) { /* almacenamiento no disponible: el récord es solo de la sesión */ }
    }

    /* ---------------- Control de estados ---------------- */

    startRun() {
      this.blocks.reset();
      this.spawner.reset();
      this.player.reset();
      this.effects.reset();

      this.elapsed = 0;
      this.score = 0;
      this.piecesPlaced = 0;
      this.survivalAcc = 0;
      this.danger = false;
      this.tempTipShown = false;
      this.gameOverReason = null;
      this.newBest = false;

      this.difficulty = BF.getDifficulty(0, this.conf);
      this.level = this.difficulty.level;
      this.levelName = this.difficulty.name;
      this.blocks.stepSeconds = this.difficulty.fallInterval;
      this.blocks.tempLifetime = this.difficulty.tempLifetime;

      this.state = 'playing';
      this.ui.showScreen('playing');
      this.syncUi();
      this.effects.flash('#7cf3ff', 0.07, 0.25);
      this.ui.showToast('¡SOBREVIVE! ESQUIVA LAS PIEZAS', null, 1600);
    }

    pause() {
      if (this.state !== 'playing') return;
      this.state = 'paused';
      this.ui.showScreen('paused', {
        score: this.score,
        time: this.elapsed,
        level: this.level,
        levelName: this.levelName
      });
    }

    resume() {
      if (this.state !== 'paused') return;
      this.state = 'playing';
      this.ui.showScreen('playing');
      this.syncUi();
      this.effects.flash('#7cf3ff', 0.045, 0.2);
    }

    togglePause() {
      if (this.state === 'playing') this.pause();
      else if (this.state === 'paused') this.resume();
    }

    goHome() {
      this.state = 'menu';
      this.blocks.reset();
      this.spawner.reset();
      this.player.reset();
      this.effects.reset();
      this.elapsed = 0;
      this.score = 0;
      this.piecesPlaced = 0;
      this.survivalAcc = 0;
      this.danger = false;
      this.gameOverReason = null;
      this.newBest = false;
      this.difficulty = BF.getDifficulty(0, this.conf);
      this.level = this.difficulty.level;
      this.levelName = this.difficulty.name;
      this.ui.showScreen('menu', { best: this.best });
      this.syncUi();
    }

    endRun(reason) {
      if (this.state !== 'playing') return;
      this.state = 'gameover';
      this.gameOverReason = reason;
      this.danger = false;

      const isNewBest = this.score > this.best && this.score > 0;
      if (isNewBest) {
        this.best = this.score;
        this.newBest = true;
        this.saveBest();
      }

      const p = this.player;
      if (reason === 'crush') {
        this.effects.crushBurst(p.centerX(), p.centerY());
        this.effects.ring(p.centerX(), p.centerY(), '#ffd23f', 105, 0.5, 4);
        this.effects.flash('#ff3b5c', 0.42, 0.45);
        this.effects.shake(18);
      } else {
        this.effects.flash('#ff9f1c', 0.34, 0.4);
        this.effects.ring(this.W / 2, 110, '#ff8a3d', 250, 0.55, 4);
        this.effects.shake(13);
        this.effects.dust(this.W / 2, 70, 22, {
          colors: ['#ffbf5a', '#ff8a3d', '#ffe0b0', '#785f47'],
          force: 260, up: 150, life: 0.8, size: 6
        });
      }

      this.ui.showScreen('gameover', {
        reasonText: GAMEOVER_TEXT[reason] || GAMEOVER_TEXT.crush,
        score: this.score,
        time: this.elapsed,
        level: this.level,
        levelName: this.levelName,
        pieces: this.piecesPlaced,
        best: this.best,
        isNewBest: isNewBest
      });
      this.ui.setDanger(false);
      this.syncUi();
    }

    _onVisibility() {
      if (document.hidden && this.state === 'playing') this.pause();
    }

    /* ---------------- Bucle principal ---------------- */

    _frame(timestamp) {
      this.rafId = window.requestAnimationFrame(this._frame);

      if (this.lastTimestamp === null) this.lastTimestamp = timestamp;
      let dt = (timestamp - this.lastTimestamp) / 1000;
      this.lastTimestamp = timestamp;
      if (!Number.isFinite(dt) || dt < 0) dt = 0;
      dt = Math.min(dt, MAX_FRAME_DT);

      this.handleMetaKeys();

      // La limpieza de flancos va en `finally`: un fallo de dibujo no debe
      // dejar pulsaciones "pegadas" para los frames siguientes.
      try {
        if (this.state === 'playing') {
          if (dt > 0) this.update(dt);
          if (dt > 0) this.effects.update(dt);
        } else if (this.state === 'gameover') {
          // Las partículas del impacto siguen cayendo tras el fin de partida.
          if (dt > 0) this.effects.update(dt);
        }

        this.renderer.render(this, timestamp);
      } finally {
        this.input.endFrame();
      }
    }

    handleMetaKeys() {
      if (this.input.wasPressed('pause')) {
        if (this.state === 'playing') { this.pause(); return; }
        if (this.state === 'paused') { this.resume(); return; }
      }
      if (this.input.wasPressed('confirm')) {
        if (this.state === 'menu' || this.state === 'gameover') { this.startRun(); return; }
        if (this.state === 'paused') { this.resume(); return; }
      }
    }

    update(dt) {
      BF.Physics.forEachSubstep(dt, MAX_STEP, (step) => {
        if (this.state === 'playing') this.simulate(step);
      });
      if (this.state === 'playing' || this.state === 'gameover') this.syncUi();
    }

    /* Un subpaso de simulación. El orden importa: primero se mueven las
       piezas y después el jugador; si una pieza ocupa su espacio, es crush. */
    simulate(step) {
      this.elapsed += step;
      const diff = BF.getDifficulty(this.elapsed, this.conf);
      if (diff.level > this.level) {
        this.level = diff.level;
        this.levelName = diff.name;
        this.onLevelUp(diff);
      }
      this.levelName = diff.name;
      this.difficulty = diff;
      this.blocks.stepSeconds = diff.fallInterval;
      this.blocks.tempLifetime = diff.tempLifetime;

      // Puntuación por supervivencia (2 puntos por segundo).
      this.survivalAcc += step * this.conf.SCORING.SURVIVAL_PER_SEC;
      if (this.survivalAcc >= 1) {
        const whole = Math.floor(this.survivalAcc);
        this.score += whole;
        this.survivalAcc -= whole;
      }

      // 1) Aparición de piezas
      this.spawner.update(step, this.elapsed, diff);
      this.drainSpawnerEvents();
      this.drainBlockEvents(); // puede incluir topout si no hubo hueco al aparecer
      if (this.state !== 'playing') return;

      // 2) Caída, colisión, fijación y desaparición de temporales
      this.blocks.update(step, this.elapsed);
      this.drainBlockEvents();
      if (this.state !== 'playing') return;

      // 3) ¿Una pieza en caída o recién fijada ha pillado al jugador?
      if (this.blocks.overlapsRect(this.player.x, this.player.y, this.player.w, this.player.h)) {
        this.endRun('crush');
        return;
      }

      // 4) Jugador: movimiento, salto, colisiones y empuje
      this.player.update(step, this.input, this.blocks);
      this.drainPlayerEvents();
      this.drainBlockEvents(); // eventos de empuje generados por el jugador
      if (this.state !== 'playing') return;

      if (this.blocks.overlapsRect(this.player.x, this.player.y, this.player.w, this.player.h)) {
        this.endRun('crush');
        return;
      }

      // 5) Aviso de la línea de colapso
      const dangerNow = this.blocks.isDanger();
      if (dangerNow && !this.danger) {
        this.ui.showToast('¡CUIDADO! TORRE AL LÍMITE', 'danger', 2200);
        this.effects.flash('#ff4d5e', 0.09, 0.25);
        this.effects.shake(3);
      }
      this.danger = dangerNow;
    }

    onLevelUp(diff) {
      this.effects.flash('#ffd23f', 0.075, 0.3);
      this.ui.showToast(
        'DIFICULTAD ' + String(diff.level).padStart(2, '0') + ' · ' + diff.name,
        'warn', 2200
      );
    }

    /* ---------------- Traducción de eventos a puntos y efectos ---------------- */

    drainSpawnerEvents() {
      // Los eventos de aparición se registran para depuración/pruebas.
      if (this.spawner.events.length > 0) this.spawner.events.length = 0;
    }

    drainPlayerEvents() {
      const events = this.player.events;
      while (events.length > 0) {
        const e = events.shift();
        if (e.type === 'jump') {
          this.effects.dust(e.x, e.y, 4, { force: 75, up: 42, life: 0.34, size: 4 });
          this.effects.ring(e.x, e.y - 2, '#9eeeff', 22, 0.24, 2);
        } else if (e.type === 'land') {
          const cnt = 3 + Math.round(e.impact * 6);
          this.effects.dust(e.x, e.y, cnt, {
            force: 50 + 90 * e.impact, up: 35 + 55 * e.impact,
            life: 0.42, size: 4 + 2 * e.impact
          });
          this.effects.shake(1.1 + e.impact * 3.2);
          if (e.impact > 0.72) {
            this.effects.ring(e.x, e.y, '#cfe6ff', 34 + e.impact * 20, 0.28, 2);
          }
        } else if (e.type === 'step') {
          this.effects.dust(e.x - e.dir * 6, e.y, e.heavy ? 3 : 1, {
            force: 26, dir: -e.dir, up: 20, life: 0.28, size: 3, gravity: 150
          });
        } else if (e.type === 'pushFail') {
          this.effects.dust(e.x, e.y, 3, {
            force: 60, dir: -e.dir, up: 36, life: 0.26, size: 3,
            colors: ['#ffe27a', '#a9c4e6', '#7cf3ff']
          });
          this.effects.shake(0.9);
        }
      }
      if (this.player.events.length > 0) this.player.events.length = 0;
    }

    drainBlockEvents() {
      const events = this.blocks.events;
      while (events.length > 0 && this.state === 'playing') {
        const e = events.shift();
        if (e.type === 'lock') this.onBlockLocked(e);
        else if (e.type === 'topout') { this.endRun('topout'); break; }
        else if (e.type === 'tempSpawn') this.onTempSpawn(e);
        else if (e.type === 'tempExpire') this.onTempExpire(e);
        else if (e.type === 'push') this.onPush(e);
      }
      events.length = 0;
    }

    onBlockLocked(e) {
      const C = this.C;
      const piece = e.piece;
      const pal = this.PIECES[piece.type] || this.PIECES.J;
      this.piecesPlaced++;

      const base = this.conf.SCORING.LAND_BASE * this.level;
      const bonus = e.temp ? this.conf.SCORING.TEMP_LAND_BONUS * this.level : 0;
      const points = base + bonus;
      this.score += points;

      let maxRow = 0;
      for (let i = 0; i < e.cells.length; i++) maxRow = Math.max(maxRow, e.cells[i].y);
      const centerX = (piece.col + piece.width / 2) * C;
      const centerY = (maxRow + 0.5) * C - piece.height * C * 0.25;
      const bottomY = (maxRow + 1) * C;

      this.effects.lockBurst(e.cells, piece, C);
      this.effects.popup(centerX, centerY, '+' + points, e.temp ? '#ffe27a' : pal.light, e.temp ? 18 : 16);
      this.effects.ring(centerX, bottomY, e.temp ? '#ffd23f' : pal.base, 46, 0.34, 3);
      this.effects.dust(centerX, bottomY, 4, {
        colors: [pal.light, '#a6bddc', '#dce8f8'],
        force: 120, up: 82, life: 0.5, size: 5
      });
      this.effects.shake(1.5 + Math.min(1.6, this.level * 0.15) + (e.temp ? 0.4 : 0));
    }

    onTempSpawn(e) {
      if (this.tempTipShown) return;
      this.tempTipShown = true;
      const seconds = String(Math.round(e.lifetime * 10) / 10).replace('.', ',');
      this.ui.showToast('BLOQUE TEMPORAL · DESAPARECE EN ' + seconds + ' s', 'warn', 2400);
    }

    onTempExpire(e) {
      const C = this.C;
      let sx = 0;
      let sy = 0;
      for (let i = 0; i < e.cells.length; i++) {
        sx += (e.cells[i].x + 0.5) * C;
        sy += (e.cells[i].y + 0.5) * C;
      }
      sx /= e.cells.length;
      sy /= e.cells.length;

      this.effects.shatterCells(e.cells, C);
      this.effects.ring(sx, sy, '#ffd23f', 76, 0.42, 3);
      this.effects.dust(sx, sy, 6, {
        colors: ['#ffd23f', '#fff3b0', '#9fb6d6'],
        force: 130, up: 95, life: 0.5, size: 4
      });
      this.effects.flash('#ffd23f', 0.05, 0.2);
      this.effects.shake(2.2);
    }

    onPush(e) {
      const C = this.C;
      const rowsCount = e.bottom - e.top + 1;
      let cx = 0;
      let cy = 0;
      for (let i = 0; i < e.cells.length; i++) {
        cx += (e.cells[i].toCol + 0.5) * C;
        cy += (e.cells[i].row + 0.5) * C;
      }
      cx /= e.cells.length;
      cy /= e.cells.length;

      const newly = e.newlyPushedPieceIds.length;
      if (newly > 0) {
        const points = newly * this.conf.SCORING.PUSH_BONUS;
        this.score += points;
        this.effects.popup(cx, cy - 6, '+' + points, '#8ff1ff', 15);
      }

      for (let i = 0; i < e.cells.length; i++) {
        const cell = e.cells[i];
        const edgeX = (cell.toCol + (e.dir > 0 ? 1 : 0)) * C;
        this.effects.dust(edgeX, (cell.row + 1) * C - 3, 1, {
          force: 64, dir: -e.dir, up: 44, life: 0.32, size: 4,
          colors: ['#9bb4d4', '#d8e6f8', '#ffd23f']
        });
      }
      this.effects.ring(cx, cy, '#7cf3ff', 38, 0.26, 2);
      this.effects.shake(1.3 + Math.min(1.2, rowsCount * 0.2));
    }

    /* ---------------- HUD ---------------- */

    syncUi() {
      this.ui.updateHud({
        score: this.score,
        time: this.elapsed,
        level: this.level,
        levelName: this.levelName,
        best: this.best
      });
      this.ui.setDanger(this.state === 'playing' && this.blocks.isDanger());
    }
  }

  BF.Game = Game;
  BF.GAMEOVER_TEXT = GAMEOVER_TEXT;

  function boot() {
    const canvas = document.getElementById('game-canvas');
    if (!canvas) return;
    try {
      const game = new Game(canvas);
      BF.game = game;
      window.blockfallGame = game;
    } catch (err) {
      // Un fallo de arranque no debe dejar una pantalla muda.
      if (window.console && console.error) console.error('BLOCKFALL no pudo iniciarse:', err);
      const reason = document.getElementById('gameover-reason');
      const start = document.getElementById('screen-start');
      if (start) {
        const note = document.createElement('p');
        note.className = 'gameover-reason';
        note.textContent = 'No se pudo iniciar el juego. Recarga la página o usa un navegador moderno.';
        start.appendChild(note);
      }
      if (reason) reason.textContent = 'ERROR DE ARRANQUE';
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', boot, { once: true });
  } else {
    boot();
  }
})(globalThis.Blockfall = globalThis.Blockfall || {});

/*
 * BLOCKFALL — ui.js
 * Gestión de la interfaz DOM: pantallas (inicio, pausa, game over), HUD,
 * indicador de dificultad, avisos y botones. No contiene reglas del juego.
 */
(function (BF) {
  'use strict';

  class UIManager {
    constructor(config) {
      this.conf = config;
      this.callbacks = {};
      this.toastTimer = null;
      this.lastScore = -1;
      this.lastLevel = -1;
      this.lastBest = -1;
      this.lastTime = -1;
      this.lastDanger = null;

      this.el = {
        hud: document.getElementById('hud'),
        hudScore: document.getElementById('hud-score'),
        hudTime: document.getElementById('hud-time'),
        hudBest: document.getElementById('hud-best'),
        hudLevel: document.getElementById('hud-level'),
        hudLevelName: document.getElementById('hud-level-name'),
        hudMeter: document.getElementById('hud-meter'),
        meterSegs: Array.from(document.querySelectorAll('#hud-meter .meter__seg')),
        btnPauseHud: document.getElementById('btn-pause-hud'),
        dangerChip: document.getElementById('danger-chip'),
        toast: document.getElementById('toast'),

        overlays: {
          menu: document.getElementById('screen-start'),
          paused: document.getElementById('screen-pause'),
          gameover: document.getElementById('screen-gameover')
        },

        btnStart: document.getElementById('btn-start'),
        startBest: document.getElementById('start-best'),
        btnResume: document.getElementById('btn-resume'),
        btnRestartPause: document.getElementById('btn-restart-pause'),
        btnRestart: document.getElementById('btn-restart'),
        btnHome: document.getElementById('btn-home'),
        pieceParade: document.getElementById('piece-parade'),

        pauseScore: document.getElementById('pause-score'),
        pauseTime: document.getElementById('pause-time'),
        pauseLevel: document.getElementById('pause-level'),

        gameoverReason: document.getElementById('gameover-reason'),
        finalScore: document.getElementById('final-score'),
        finalTime: document.getElementById('final-time'),
        finalLevel: document.getElementById('final-level'),
        finalLevelName: document.getElementById('final-level-name'),
        finalPieces: document.getElementById('final-pieces'),
        finalBest: document.getElementById('final-best'),
        recordBadge: document.getElementById('record-badge')
      };

      this.buildPieceParade();
    }

    /* Genera la mini galería de las 7 piezas con CSS Grid y colores de config. */
    buildPieceParade() {
      const host = this.el.pieceParade;
      if (!host) return;
      host.innerHTML = '';
      const types = BF.PIECE_TYPES;
      for (let t = 0; t < types.length; t++) {
        const base = BF.PIECES[types[t]];
        const piece = document.createElement('span');
        piece.className = 'piece';
        piece.style.setProperty('--cols', String(base.matrix[0].length));
        piece.style.setProperty('--piece-color', base.base);
        piece.style.setProperty('--i', String(t));
        piece.title = base.label;
        for (let y = 0; y < base.matrix.length; y++) {
          for (let x = 0; x < base.matrix[y].length; x++) {
            const cell = document.createElement('span');
            cell.className = base.matrix[y][x] ? 'piece__cell' : 'piece__cell piece__cell--empty';
            piece.appendChild(cell);
          }
        }
        host.appendChild(piece);
      }
    }

    bind(callbacks) {
      this.callbacks = callbacks || {};
      this._click(this.el.btnStart, 'onStart');
      this._click(this.el.btnPauseHud, 'onPause');
      this._click(this.el.btnResume, 'onResume');
      this._click(this.el.btnRestartPause, 'onRestart');
      this._click(this.el.btnRestart, 'onRestart');
      this._click(this.el.btnHome, 'onHome');
    }

    _click(button, action) {
      if (!button) return;
      button.addEventListener('click', (event) => {
        if (button.disabled) return;
        event.preventDefault();
        // Devolver el foco al documento evita que Espacio/Enter reactiven
        // el botón oculto durante la partida.
        if (document.activeElement && typeof document.activeElement.blur === 'function') {
          document.activeElement.blur();
        }
        const fn = this.callbacks[action];
        if (typeof fn === 'function') fn();
      });
    }

    _blurActive() {
      if (document.activeElement && typeof document.activeElement.blur === 'function') {
        document.activeElement.blur();
      }
    }

    /*
     * Cambia entre 'menu', 'playing', 'paused' y 'gameover'.
     * `data` aporta los valores específicos de pausa / fin de partida.
     */
    showScreen(name, data) {
      const d = data || {};
      this._blurActive();

      Object.keys(this.el.overlays).forEach((key) => {
        const overlay = this.el.overlays[key];
        if (!overlay) return;
        if (key === name) {
          overlay.hidden = false;
          overlay.classList.remove('is-active');
          void overlay.offsetWidth; // reinicia la animación de entrada
          overlay.classList.add('is-active');
        } else {
          overlay.hidden = true;
          overlay.classList.remove('is-active');
        }
      });

      const playing = name === 'playing';
      this.el.btnPauseHud.disabled = !playing;
      this.el.btnPauseHud.setAttribute('aria-label', playing ? 'Pausar partida' : 'Pausa no disponible');
      this.el.btnPauseHud.title = playing ? 'Pausar (P / Esc)' : 'Pausa no disponible';

      if (name !== 'playing') this.setDanger(false);
      if (name !== 'playing') this.hideToast();

      if (name === 'paused') {
        this.el.pauseScore.textContent = BF.formatScore(d.score);
        this.el.pauseTime.textContent = BF.formatTime(d.time);
        this.el.pauseLevel.textContent = String(d.level || 1).padStart(2, '0');
      }

      if (name === 'gameover') {
        this.el.gameoverReason.textContent = d.reasonText || 'FIN DE LA PARTIDA';
        this.el.finalScore.textContent = BF.formatScore(d.score);
        this.el.finalTime.textContent = BF.formatTime(d.time);
        this.el.finalLevel.textContent = 'NIVEL ' + String(d.level || 1).padStart(2, '0');
        this.el.finalLevelName.textContent = d.levelName || '';
        this.el.finalPieces.textContent = String(d.pieces || 0);
        this.el.finalBest.textContent = BF.formatScore(d.best);
        this.el.recordBadge.hidden = !d.isNewBest;
      }

      if (name === 'menu' && d.best !== undefined) {
        this.setBest(d.best);
      }
    }

    showToast(text, tone, duration) {
      const el = this.el.toast;
      if (!el) return;
      el.textContent = text;
      el.className = 'toast is-visible' + (tone ? ' is-' + tone : '');
      if (this.toastTimer) window.clearTimeout(this.toastTimer);
      this.toastTimer = window.setTimeout(() => {
        el.classList.remove('is-visible');
      }, duration || 2100);
    }

    hideToast() {
      if (this.toastTimer) {
        window.clearTimeout(this.toastTimer);
        this.toastTimer = null;
      }
      if (this.el.toast) this.el.toast.classList.remove('is-visible');
    }

    setBest(value) {
      const best = Math.max(0, Math.floor(Number(value) || 0));
      if (best === this.lastBest) return;
      this.lastBest = best;
      const text = BF.formatScore(best);
      if (this.el.hudBest) this.el.hudBest.textContent = text;
      if (this.el.startBest) this.el.startBest.textContent = text;
    }

    /* Actualiza HUD con valores ya calculados por Game. */
    updateHud(state) {
      const score = Math.max(0, Math.floor(state.score || 0));
      const time = Math.max(0, Math.floor(state.time || 0));
      const level = Math.max(1, Math.min(this.conf.TIME.MAX_LEVEL, state.level || 1));
      const levelName = state.levelName || this.conf.LEVEL_NAMES[level - 1] || '';

      if (score !== this.lastScore) {
        const increased = score > this.lastScore;
        this.lastScore = score;
        this.el.hudScore.textContent = BF.formatScore(score);
        if (increased && this.el.hudScore.animate) {
          this.el.hudScore.classList.remove('is-bump');
          void this.el.hudScore.offsetWidth;
          this.el.hudScore.classList.add('is-bump');
        }
      }

      if (time !== this.lastTime) {
        this.lastTime = time;
        this.el.hudTime.textContent = BF.formatTime(time);
      }

      if (state.best !== undefined) this.setBest(state.best);

      if (level !== this.lastLevel) {
        this.lastLevel = level;
        this.el.hudLevel.textContent = 'NIVEL ' + String(level).padStart(2, '0');
        this.el.hudLevelName.textContent = levelName;
        this.el.hudMeter.setAttribute('aria-valuenow', String(level));
        this.el.hudMeter.setAttribute('aria-valuetext', 'Nivel ' + level + ' de ' + this.conf.TIME.MAX_LEVEL + ': ' + levelName);
        this.el.hudMeter.classList.toggle('is-warm', level >= 5 && level < 8);
        this.el.hudMeter.classList.toggle('is-hot', level >= 8);
        for (let i = 0; i < this.el.meterSegs.length; i++) {
          this.el.meterSegs[i].classList.toggle('is-on', i < level);
        }
      }
    }

    setDanger(isDanger) {
      const value = Boolean(isDanger);
      if (value === this.lastDanger) return;
      this.lastDanger = value;
      if (this.el.hud) this.el.hud.classList.toggle('is-danger', value);
      if (this.el.dangerChip) this.el.dangerChip.hidden = !value;
    }
  }

  BF.UIManager = UIManager;
})(globalThis.Blockfall = globalThis.Blockfall || {});

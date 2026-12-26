/*
 * BLOCKFALL — effects.js
 * Partículas, polvo, chispas, ondas, textos flotantes, flashes y sacudida
 * de pantalla. Todo son formas dibujadas por Canvas; no hay imágenes.
 */
(function (BF) {
  'use strict';

  const Physics = BF.Physics;

  class Effects {
    constructor(config) {
      this.conf = config;
      this.W = config.CANVAS_WIDTH;
      this.H = config.CANVAS_HEIGHT;
      this.maxParticles = config.EFFECTS.MAX_PARTICLES;
      this.reset();
    }

    reset() {
      this.particles = [];
      this.texts = [];
      this.rings = [];
      this.flashes = [];
      this.shakeAmount = 0;
    }

    _rand(min, max) {
      return min + Math.random() * (max - min);
    }

    addParticle(p) {
      this.particles.push(p);
      if (this.particles.length > this.maxParticles) this.particles.shift();
    }

    /* Polvo pixelado que sale disparado desde el suelo o una superficie. */
    dust(x, y, count, opts) {
      const o = opts || {};
      const colors = o.colors || ['#93a7c4', '#c3d2e6', '#5f7594'];
      for (let i = 0; i < count; i++) {
        const dir = o.dir !== undefined ? o.dir : (Math.random() < 0.5 ? -1 : 1);
        const force = o.force !== undefined ? o.force : 70;
        this.addParticle({
          x: x + this._rand(-6, 6),
          y: y + this._rand(-2, 1),
          vx: dir * this._rand(force * 0.25, force),
          vy: -this._rand(12, o.up !== undefined ? o.up : 70),
          gravity: o.gravity !== undefined ? o.gravity : 230,
          drag: 1.6,
          life: this._rand(0.25, o.life || 0.5),
          maxLife: o.life || 0.5,
          size: this._rand(2, o.size || 5),
          color: colors[Math.floor(Math.random() * colors.length)],
          shrink: true
        });
      }
    }

    /* Fragmentos geométricos al romperse un bloque temporal. */
    shatterCells(cells, cellSize) {
      const C = cellSize;
      for (let i = 0; i < cells.length; i++) {
        const cell = cells[i];
        const cx = cell.x * C + C / 2;
        const cy = cell.y * C + C / 2;
        const pal = BF.PIECES[cell.type] || BF.PIECES.J;
        const colors = [pal.base, pal.light, pal.dark, '#ffd23f', '#fff3b0'];
        const count = 6;
        for (let k = 0; k < count; k++) {
          const angle = (k / count) * Math.PI * 2 + this._rand(-0.4, 0.4);
          const speed = this._rand(60, 210);
          this.addParticle({
            x: cx + this._rand(-8, 8),
            y: cy + this._rand(-8, 8),
            vx: Math.cos(angle) * speed,
            vy: Math.sin(angle) * speed - this._rand(40, 150),
            gravity: 760,
            drag: 0.5,
            life: this._rand(0.45, 0.85),
            maxLife: 0.85,
            size: this._rand(3, 7),
            color: colors[Math.floor(Math.random() * colors.length)],
            shrink: false
          });
        }
      }
    }

    /* Chispas y fragmentos para el impacto de una pieza al fijarse. */
    lockBurst(cells, piece, cellSize) {
      const C = cellSize;
      const pal = BF.PIECES[piece.type] || BF.PIECES.J;
      const own = new Set(cells.map((c) => c.x + ',' + c.y));
      for (let i = 0; i < cells.length; i++) {
        const c = cells[i];
        const px = c.x * C;
        const py = c.y * C;
        const isBottom = c.y + 1 >= this.conf.ROWS || !own.has(c.x + ',' + (c.y + 1));
        const isSide = c.x === 0 || c.x === this.conf.COLS - 1 ||
          !own.has((c.x - 1) + ',' + c.y) || !own.has((c.x + 1) + ',' + c.y);

        if (isBottom) {
          this.dust(px + C / 2, py + C - 1, 3, {
            colors: ['#8ea4c2', '#d6e2f2', pal.light],
            force: 95, up: 95, life: 0.45, size: 5
          });
        }
        if (isSide || isBottom) {
          const sideDir = !own.has((c.x - 1) + ',' + c.y) ? -1 : (!own.has((c.x + 1) + ',' + c.y) ? 1 : 0);
          for (let k = 0; k < 2; k++) {
            const dir = sideDir !== 0 ? sideDir : (Math.random() < 0.5 ? -1 : 1);
            this.addParticle({
              x: px + (dir > 0 ? C - 2 : 2),
              y: py + this._rand(4, C - 4),
              vx: dir * this._rand(50, 150),
              vy: -this._rand(20, 110),
              gravity: 520,
              drag: 0.8,
              life: this._rand(0.25, 0.5),
              maxLife: 0.5,
              size: this._rand(2, 4),
              color: k === 0 ? pal.light : pal.base,
              shrink: true
            });
          }
        }
      }
    }

    /* Gran estallido al ser aplastado. */
    crushBurst(x, y) {
      const palette = ['#ffd23f', '#ff8a3d', '#59e1f2', '#ffffff', '#ff4d6d', '#f2eee4'];
      for (let i = 0; i < 46; i++) {
        const angle = this._rand(0, Math.PI * 2);
        const speed = this._rand(70, 360);
        this.addParticle({
          x: x + this._rand(-9, 9),
          y: y + this._rand(-18, 16),
          vx: Math.cos(angle) * speed,
          vy: Math.sin(angle) * speed - 110,
          gravity: 720,
          drag: 0.7,
          life: this._rand(0.5, 1.1),
          maxLife: 1.1,
          size: this._rand(3, 8),
          color: palette[Math.floor(Math.random() * palette.length)],
          shrink: i % 2 === 0
        });
      }
    }

    ring(x, y, color, maxRadius, life, width) {
      this.rings.push({
        x: x, y: y, color: color || '#ffffff',
        maxRadius: maxRadius || 50, life: life || 0.35, maxLife: life || 0.35,
        width: width || 3
      });
    }

    popup(x, y, text, color, size) {
      this.texts.push({
        x: x, y: y, text: text, color: color || '#ffe27a',
        life: 0.95, maxLife: 0.95, size: size || 17, vy: -38
      });
      if (this.texts.length > 24) this.texts.shift();
    }

    flash(color, alpha, duration) {
      this.flashes.push({
        color: color || '#ffffff',
        alpha: alpha !== undefined ? alpha : 0.2,
        life: duration || 0.22,
        maxLife: duration || 0.22
      });
    }

    shake(amount) {
      this.shakeAmount = Math.min(22, Math.max(this.shakeAmount, amount));
    }

    getShakeOffset(time) {
      if (this.shakeAmount <= 0.05) return { x: 0, y: 0 };
      const t = time * 0.001;
      return {
        x: (Math.sin(t * 131.7) + Math.sin(t * 47.3) * 0.5) * this.shakeAmount * 0.55,
        y: (Math.cos(t * 113.1) + Math.sin(t * 71.9) * 0.5) * this.shakeAmount * 0.45
      };
    }

    update(dt) {
      if (dt <= 0) return;

      // Partículas
      let write = 0;
      for (let i = 0; i < this.particles.length; i++) {
        const p = this.particles[i];
        p.life -= dt;
        if (p.life <= 0) continue;
        if (p.gravity) p.vy += p.gravity * dt;
        if (p.drag) {
          const d = Math.exp(-p.drag * dt);
          p.vx *= d;
          p.vy *= d;
        }
        p.x += p.vx * dt;
        p.y += p.vy * dt;
        if (p.y > this.H + 50 || p.x < -60 || p.x > this.W + 60) continue;
        this.particles[write++] = p;
      }
      this.particles.length = write;

      // Textos flotantes
      write = 0;
      for (let i = 0; i < this.texts.length; i++) {
        const t = this.texts[i];
        t.life -= dt;
        if (t.life <= 0) continue;
        t.y += t.vy * dt;
        t.vy *= Math.exp(-1.5 * dt);
        this.texts[write++] = t;
      }
      this.texts.length = write;

      // Ondas
      write = 0;
      for (let i = 0; i < this.rings.length; i++) {
        const r = this.rings[i];
        r.life -= dt;
        if (r.life > 0) this.rings[write++] = r;
      }
      this.rings.length = write;

      // Flashes
      write = 0;
      for (let i = 0; i < this.flashes.length; i++) {
        const f = this.flashes[i];
        f.life -= dt;
        if (f.life > 0) this.flashes[write++] = f;
      }
      this.flashes.length = write;

      // Sacudida
      this.shakeAmount *= Math.exp(-9 * dt);
      if (this.shakeAmount < 0.05) this.shakeAmount = 0;
    }
  }

  BF.Effects = Effects;
})(globalThis.Blockfall = globalThis.Blockfall || {});

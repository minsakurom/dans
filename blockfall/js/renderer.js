/*
 * BLOCKFALL — renderer.js
 * Dibujo procedimental con Canvas API. Sin sprites ni imágenes externas:
 * escenario industrial, piso, bloques con bisel pixel art, guía de caída,
 * robot original ("CUBIT"), partículas y marcos del escenario.
 */
(function (BF) {
  'use strict';

  const Physics = BF.Physics;
  const Collision = BF.Collision;

  const rgbCache = new Map();

  function hexToRgb(hex) {
    if (rgbCache.has(hex)) return rgbCache.get(hex);
    let value = String(hex || '').replace('#', '');
    if (value.length === 3) {
      value = value[0] + value[0] + value[1] + value[1] + value[2] + value[2];
    }
    const num = parseInt(value, 16);
    const rgb = Number.isFinite(num)
      ? { r: (num >> 16) & 255, g: (num >> 8) & 255, b: num & 255 }
      : { r: 255, g: 255, b: 255 };
    rgbCache.set(hex, rgb);
    return rgb;
  }

  function withAlpha(hex, alpha) {
    const c = hexToRgb(hex);
    const a = Math.max(0, Math.min(1, alpha));
    return 'rgba(' + c.r + ',' + c.g + ',' + c.b + ',' + a + ')';
  }

  function px(ctx, color, x, y, w, h) {
    ctx.fillStyle = color;
    ctx.fillRect(x, y, w, h);
  }

  /* Bloque pixel art con bisel. `opts.temp` añade franjas y cuenta atrás. */
  function drawBlock(ctx, x, y, size, type, opts) {
    const pal = BF.PIECES[type] || BF.PIECES.J;
    const o = opts || {};
    const X = Math.round(x) + 1;
    const Y = Math.round(y) + 1;
    const S = size - 2; // 28

    // Marco profundo y cuerpo
    px(ctx, pal.deep, X, Y, S, S);
    px(ctx, pal.base, X + 2, Y +2, S - 4, S - 4);
    // Bisel: luz arriba/izquierda, sombra abajo/derecha
    px(ctx, pal.light, X + 2, Y + 2, S - 4, 4);
    px(ctx, pal.light, X + 2, Y + 2, 4, S - 4);
    px(ctx, pal.dark, X + 2, Y + S - 6, S - 4, 4);
    px(ctx, pal.dark, X + S - 6, Y + 2, 4, S - 4);
    // Cara interior
    px(ctx, pal.base, X + 6, Y + 6, S - 12, S - 12);
    px(ctx, pal.light, X + 7, Y + 7, 6, 2);
    px(ctx, pal.dark, X + S - 11, Y + S - 11, 4, 2);
    // Celda de energía central
    px(ctx, withAlpha(pal.deep, 0.35), X + 12, Y + 12, 4, 4);
    px(ctx, withAlpha(pal.light, 0.7), X + 12, Y + 12, 2, 2);

    if (o.temp) {
      const time = o.time || 0;
      const remaining = o.remaining;
      const low = remaining !== null && remaining !== undefined && remaining < 0.28;
      const stripeColor = low ? '#ff5d6c' : '#ffd23f';
      const pulse = 0.72 + 0.24 * Math.sin(time * (low ? 14 : 6));

      // Franjas diagonales animadas sobre la cara del bloque
      ctx.save();
      ctx.beginPath();
      ctx.rect(X + 2, Y + 2, S - 4, S - 4);
      ctx.clip();
      ctx.strokeStyle = withAlpha(stripeColor, 0.24 + 0.1 * Math.sin(time * 6));
      ctx.lineWidth = 5;
      const shift = (time * 18) % 12;
      for (let i = -S - 12 + shift; i < S + 12; i += 12) {
        ctx.beginPath();
        ctx.moveTo(X + i, Y + S + 2);
        ctx.lineTo(X + i + S, Y + 2);
        ctx.stroke();
      }
      ctx.restore();

      // Marco ámbar (o rojo cuando queda poco)
      ctx.fillStyle = withAlpha(stripeColor, pulse);
      ctx.fillRect(X, Y, S, 2);
      ctx.fillRect(X, Y + S - 2, S, 2);
      ctx.fillRect(X, Y, 2, S);
      ctx.fillRect(X + S - 2, Y, 2, S);

      // Barra de tiempo restante
      if (remaining !== null && remaining !== undefined) {
        px(ctx, '#07101c', X + 4, Y + S - 8, 20, 4);
        const w = Math.max(0, Math.round(18 * remaining));
        px(ctx, stripeColor, X + 5, Y + S - 7, w, 2);
        if (low) px(ctx, '#ffffff', X + 5, Y + S - 7, Math.min(w, 4), 2);
      }
    }
  }

  function drawGear(ctx, cx, cy, radius, teeth, angle, color, lineWidth) {
    ctx.save();
    ctx.translate(cx, cy);
    ctx.rotate(angle);
    ctx.strokeStyle = color;
    ctx.fillStyle = color;
    ctx.lineWidth = lineWidth;
    ctx.beginPath();
    ctx.arc(0, 0, radius, 0, Math.PI * 2);
    ctx.stroke();
    ctx.beginPath();
    ctx.arc(0, 0, radius * 0.58, 0, Math.PI * 2);
    ctx.stroke();
    for (let i = 0; i < teeth; i++) {
      ctx.save();
      ctx.rotate((i / teeth) * Math.PI * 2);
      ctx.fillRect(-radius * 0.085, -radius - 13, radius * 0.17, 13);
      ctx.fillRect(-radius * 0.045, -radius * 0.57, radius * 0.09, radius * 0.57);
      ctx.restore();
    }
    ctx.beginPath();
    ctx.arc(0, 0, radius * 0.16, 0, Math.PI * 2);
    ctx.fill();
    ctx.restore();
  }

  function drawPipe(ctx, x, top, bottom, width) {
    px(ctx, 'rgba(20,36,60,0.55)', x, top, width, bottom - top);
    px(ctx, 'rgba(115,155,210,0.13)', x + 2, top, 3, bottom - top);
    px(ctx, 'rgba(3,8,18,0.36)', x + width - 3, top, 3, bottom - top);
    for (let y = top + 96; y < bottom; y += 128) {
      px(ctx, 'rgba(8,16,30,0.6)', x - 3, y, width + 6, 9);
      px(ctx, 'rgba(115,155,210,0.15)', x - 3, y, width + 6, 2);
      px(ctx, 'rgba(156,190,235,0.18)', x - 2, y + 3, 2, 2);
      px(ctx, 'rgba(156,190,235,0.18)', x + width + 1, y + 3, 2, 2);
    }
  }

  function drawHazardBand(ctx, x, y, w, h, c1, c2, stripe, offset) {
    ctx.save();
    ctx.beginPath();
    ctx.rect(x, y, w, h);
    ctx.clip();
    ctx.fillStyle = c2;
    ctx.fillRect(x, y, w, h);
    ctx.fillStyle = c1;
    const off = offset || 0;
    for (let i = -h - stripe + off; i < w + stripe; i += stripe * 2) {
      ctx.beginPath();
      ctx.moveTo(x + i, y + h);
      ctx.lineTo(x + i + h, y);
      ctx.lineTo(x + i + h + stripe, y);
      ctx.lineTo(x + i + stripe, y + h);
      ctx.closePath();
      ctx.fill();
    }
    ctx.restore();
  }

  class Renderer {
    constructor(canvas, config) {
      this.canvas = canvas;
      this.conf = config;
      this.ctx = canvas.getContext('2d');
      this.W = config.CANVAS_WIDTH;
      this.H = config.CANVAS_HEIGHT;
      this.CELL = config.CELL;
      this.dpr = 1;
      this.resize();
    }

    resize() {
      const win = this.canvas.ownerDocument && this.canvas.ownerDocument.defaultView;
      const dpr = Math.min(2, Math.max(1, (win && win.devicePixelRatio) || 1));
      const targetW = this.W * dpr;
      const targetH = this.H * dpr;
      if (this.canvas.width !== targetW || this.canvas.height !== targetH) {
        this.canvas.width = targetW;
        this.canvas.height = targetH;
      }
      this.dpr = dpr;
    }

    render(game, timestamp) {
      const ctx = this.ctx;
      this.resize();
      ctx.setTransform(this.dpr, 0, 0, this.dpr, 0, 0);
      ctx.globalAlpha = 1;
      ctx.imageSmoothingEnabled = false;
      ctx.clearRect(0, 0, this.W, this.H);
      const nowSec = timestamp / 1000;

      this.drawBackdrop(ctx, nowSec);

      const shake = game.effects.getShakeOffset(timestamp);
      ctx.save();
      ctx.translate(Math.round(shake.x * 2) / 2, Math.round(shake.y * 2) / 2);

      this.drawFloor(ctx);
      this.drawDangerLine(ctx, game, nowSec);
      if (game.state === 'menu') {
        this.drawMenuDecor(ctx, nowSec);
      } else {
        this.drawGhosts(ctx, game, nowSec);
        this.drawLockedBlocks(ctx, game, nowSec);
        this.drawFallingPieces(ctx, game, nowSec);
        if (game.player) this.drawPlayer(ctx, game.player, nowSec);
      }
      this.drawEffects(ctx, game.effects);
      ctx.restore();

      this.drawFrames(ctx, game, nowSec);
      this.drawFlashes(ctx, game.effects);
    }

    /* ---------------- Fondo industrial ---------------- */

    drawBackdrop(ctx, nowSec) {
      const W = this.W;
      const H = this.H;
      const floorY = this.conf.FLOOR_Y;

      const grad = ctx.createLinearGradient(0, 0, 0, H);
      grad.addColorStop(0, '#050912');
      grad.addColorStop(0.42, '#0d1728');
      grad.addColorStop(0.8, '#0b1422');
      grad.addColorStop(1, '#070d18');
      ctx.fillStyle = grad;
      ctx.fillRect(0, 0, W, H);

      // Bandas diagonales oscuras de la nave
      ctx.save();
      for (let i = 0; i < 7; i++) {
        const bx = i * 170 - 70;
        ctx.fillStyle = i % 2 === 0 ? 'rgba(28,48,80,0.16)' : 'rgba(10,18,34,0.22)';
        ctx.beginPath();
        ctx.moveTo(bx, 10);
        ctx.lineTo(bx + 46, 10);
        ctx.lineTo(bx + 46 - 180, floorY);
        ctx.lineTo(bx - 180, floorY);
        ctx.closePath();
        ctx.fill();
      }
      ctx.restore();

      // Paneles metálicos murales
      for (let row = 0; row < 4; row++) {
        for (let col = 0; col < 8; col++) {
          const x = col * 120;
          const y = 10 + row * 132;
          ctx.fillStyle = (row + col) % 2 === 0 ? 'rgba(130,170,225,0.022)' : 'rgba(5,10,20,0.10)';
          ctx.fillRect(x + 2, y + 2, 116, 128);
          ctx.strokeStyle = 'rgba(120,155,205,0.075)';
          ctx.lineWidth = 1;
          ctx.strokeRect(x + 0.5, y + 0.5, 119, 131);
          ctx.fillStyle = 'rgba(160,195,240,0.12)';
          ctx.fillRect(x + 7, y + 7, 2, 2);
          ctx.fillRect(x + 111, y + 7, 2, 2);
          ctx.fillRect(x + 7, y + 121, 2, 2);
          ctx.fillRect(x + 111, y + 121, 2, 2);
        }
      }

      // Rejilla técnica de 30 px (referencia de rejilla, muy tenue)
      ctx.save();
      const C = this.CELL;
      for (let x = 0; x <= W; x += C) {
        ctx.fillStyle = x % (C * 4) === 0 ? 'rgba(125,163,220,0.065)' : 'rgba(125,163,220,0.028)';
        ctx.fillRect(x, 10, 1, floorY - 10);
      }
      for (let y = 0; y < floorY; y += C) {
        ctx.fillStyle = y % (C * 4) === 0 ? 'rgba(125,163,220,0.06)' : 'rgba(125,163,220,0.028)';
        ctx.fillRect(0, y, W, 1);
      }
      ctx.restore();

      // Tuberías murales
      drawPipe(ctx, 58, 10, floorY, 16);
      drawPipe(ctx, 884, 10, floorY, 18);

      // Engranajes gigantes que giran lentamente
      drawGear(ctx, 132, 388, 104, 12, nowSec * 0.075, 'rgba(104,146,208,0.15)', 5);
      drawGear(ctx, 838, 182, 76, 10, -nowSec * 0.095 + 0.3, 'rgba(104,146,208,0.13)', 4);
      drawGear(ctx, 760, 372, 42, 8, nowSec * 0.12 + 0.5, 'rgba(104,146,208,0.11)', 3);

      // Rótulos stencil de fondo
      ctx.save();
      ctx.font = '700 11px "Courier New", Consolas, monospace';
      ctx.fillStyle = 'rgba(148,183,232,0.16)';
      ctx.textAlign = 'left';
      ctx.fillText('SECTOR 07 // MUELLE DE CARGA', 86, 36);
      ctx.textAlign = 'right';
      ctx.fillText('TURNO NOCTURNO · LÍNEA 32', W - 88, floorY - 16);
      ctx.restore();

      // Motas de polvo suspendidas
      ctx.save();
      for (let i = 0; i < 26; i++) {
        const speed = 4 + (i % 5) * 2.2;
        const x = (i * 83.7 + nowSec * speed) % W;
        const y = 30 + ((i * 137.3) % (floorY - 50)) + Math.sin(nowSec * 0.6 + i) * 9;
        const a = 0.05 + 0.05 * (0.5 + 0.5 * Math.sin(nowSec * 1.1 + i * 2.1));
        px(ctx, 'rgba(160,198,244,' + a.toFixed(3) + ')', Math.round(x), Math.round(y), i % 3 === 0 ? 2 : 1, i % 3 === 0 ? 2 : 1);
      }
      ctx.restore();

      // Resplandor cian muy suave en la zona de juego
      const glow = ctx.createRadialGradient(W / 2, floorY, 20, W / 2, floorY, 560);
      glow.addColorStop(0, 'rgba(77,160,220,0.08)');
      glow.addColorStop(1, 'rgba(77,160,220,0)');
      ctx.fillStyle = glow;
      ctx.fillRect(0, 0, W, floorY);
    }

    drawFloor(ctx) {
      const W = this.W;
      const H = this.H;
      const y = this.conf.FLOOR_Y;
      px(ctx, '#0a1322', -30, y, W + 60, H - y + 40);
      // Labio superior metálico
      px(ctx, '#a9bdd8', -30, y, W + 60, 2);
      px(ctx, '#5f7898', -30, y + 2, W + 60, 2);
      // Franja de peligro
      drawHazardBand(ctx, -30, y + 4, W + 60, 12, '#e6ac2c', '#161f30', 14, 0);
      px(ctx, 'rgba(0,0,0,0.35)', -30, y + 15, W + 60, 2);
      // Placas inferiores
      for (let i = 0; i < 7; i++) {
        const x = i * 150 - 10;
        px(ctx, i % 2 === 0 ? '#142239' : '#101c30', x, y + 18, 140, H - y - 18);
        ctx.strokeStyle = 'rgba(120,155,205,0.14)';
        ctx.lineWidth = 1;
        ctx.strokeRect(x + 0.5, y + 18.5, 139, H - y - 19);
        px(ctx, '#59728f', x + 7, y + 25, 3, 3);
        px(ctx, '#0a1220', x + 8, y + 26, 2, 2);
        px(ctx, '#59728f', x + 128, y + 25, 3, 3);
        // Rejilla de ventilación en placas alternas
        if (i % 2 === 1) {
          for (let k = 0; k < 6; k++) px(ctx, '#060c16', x + 48 + k * 8, y + 34, 4, 16);
        } else {
          px(ctx, 'rgba(95,130,178,0.22)', x + 52, y + 37, 36, 2);
          px(ctx, 'rgba(95,130,178,0.22)', x + 52, y + 43, 24, 2);
        }
      }
      const shade = ctx.createLinearGradient(0, y, 0, H);
      shade.addColorStop(0, 'rgba(3,8,18,0)');
      shade.addColorStop(1, 'rgba(3,8,18,0.48)');
      ctx.fillStyle = shade;
      ctx.fillRect(-30, y + 16, W + 60, H - y);
    }

    drawDangerLine(ctx, game, nowSec) {
      const y = this.conf.DANGER_ROW * this.CELL;
      const danger = game.blocks ? game.blocks.isDanger() && game.state === 'playing' : false;
      const pulse = 0.5 + 0.5 * Math.sin(nowSec * (danger ? 10 : 3.2));
      const alpha = danger ? 0.7 + 0.25 * pulse : 0.2;

      ctx.save();
      ctx.strokeStyle = danger ? withAlpha('#ff4d5e', alpha) : withAlpha('#ff7b86', alpha);
      ctx.lineWidth = danger ? 2 : 1.5;
      ctx.setLineDash([12, 10]);
      ctx.lineDashOffset = -nowSec * 26;
      ctx.beginPath();
      ctx.moveTo(8, y);
      ctx.lineTo(this.W - 8, y);
      ctx.stroke();
      ctx.setLineDash([]);

      if (danger) {
        const band = ctx.createLinearGradient(0, 10, 0, y + 10);
        band.addColorStop(0, 'rgba(255,64,84,' + (0.10 + 0.08 * pulse).toFixed(3) + ')');
        band.addColorStop(1, 'rgba(255,64,84,0)');
        ctx.fillStyle = band;
        ctx.fillRect(6, 10, this.W - 12, y);
      }

      ctx.font = '700 10px "Courier New", Consolas, monospace';
      ctx.textBaseline = 'alphabetic';
      ctx.textAlign = 'left';
      ctx.fillStyle = danger ? withAlpha('#ff8090', 0.95) : 'rgba(255,140,150,0.46)';
      ctx.fillText(danger ? '¡LÍNEA DE COLAPSO!' : 'LÍNEA DE COLAPSO', 16, y - 6);
      ctx.textAlign = 'right';
      ctx.fillStyle = danger ? withAlpha('#ffb3bb', 0.9) : 'rgba(255,140,150,0.34)';
      ctx.fillText(danger ? 'DESPEJA LA ZONA' : 'ZONA DE RIESGO', this.W - 16, y - 6);
      ctx.restore();
    }

    /* ---------------- Piezas y guía de caída ---------------- */

    drawGhosts(ctx, game, nowSec) {
      const blocks = game.blocks;
      const C = this.CELL;
      const player = game.player;
      const playerRect = player ? { x: player.x, y: player.y, w: player.w, h: player.h } : null;

      for (let p = 0; p < blocks.pieces.length; p++) {
        const piece = blocks.pieces[p];
        const pal = BF.PIECES[piece.type] || BF.PIECES.J;
        const ghostRow = blocks.getGhostRow(piece);
        let danger = false;

        if (playerRect) {
          for (let i = 0; i < piece.cells.length; i++) {
            const cell = piece.cells[i];
            const col = piece.col + cell.x;
            const row = ghostRow + cell.y;
            if (col < 0 || col >= this.conf.COLS || row < 0 || row >= this.conf.ROWS) continue;
            if (Collision.rectsOverlap(playerRect, { x: col * C, y: row * C, w: C, h: C })) {
              danger = true;
              break;
            }
          }
        }

        const accent = danger ? '#ff4d5e' : (piece.temp ? '#ffd23f' : pal.base);
        const light = danger ? '#ffd0d5' : (piece.temp ? '#fff3b0' : pal.light);
        const centerX = (piece.col + piece.width / 2) * C;

        // Guía vertical tenue
        ctx.save();
        ctx.strokeStyle = withAlpha(accent, danger ? 0.35 : 0.16);
        ctx.lineWidth = 1;
        ctx.setLineDash([3, 8]);
        ctx.lineDashOffset = -nowSec * 44;
        const topY = 14;
        const bottomY = Math.max(topY, ghostRow * C - 4);
        if (bottomY > topY) {
          ctx.beginPath();
          ctx.moveTo(centerX, topY);
          ctx.lineTo(centerX, bottomY);
          ctx.stroke();
        }
        ctx.restore();

        // Celdas fantasma en el punto de aterrizaje
        ctx.save();
        ctx.lineWidth = 2;
        ctx.setLineDash([5, 4]);
        ctx.lineDashOffset = -nowSec * 22;
        for (let i = 0; i < piece.cells.length; i++) {
          const cell = piece.cells[i];
          const col = piece.col + cell.x;
          const row = ghostRow + cell.y;
          if (row < 0 || row >= this.conf.ROWS) continue;
          const gx = col * C;
          const gy = row * C;
          ctx.fillStyle = withAlpha(accent, danger ? (0.16 + 0.07 * Math.sin(nowSec * 12)) : 0.07);
          ctx.fillRect(gx + 2, gy + 2, C - 4, C - 4);
          ctx.strokeStyle = withAlpha(light, danger ? 0.95 : 0.6);
          ctx.strokeRect(gx + 2.5, gy + 2.5, C - 5, C - 5);
        }
        ctx.restore();

        // Aviso parpadeante si la pieza va a caer sobre el jugador
        if (danger) {
          const bx = Math.round(centerX);
          const by = 22 + Math.sin(nowSec * 10) * 1.5;
          ctx.save();
          ctx.fillStyle = '#2a0a14';
          ctx.fillRect(bx - 11, by - 11, 22, 22);
          ctx.fillStyle = '#ff4d5e';
          ctx.fillRect(bx - 9, by - 9, 18, 18);
          ctx.fillStyle = '#ffe7ea';
          ctx.fillRect(bx - 9, by - 9, 18, 2);
          ctx.font = '900 15px "Courier New", Consolas, monospace';
          ctx.textAlign = 'center';
          ctx.textBaseline = 'middle';
          ctx.fillStyle = '#2a0a14';
          ctx.fillText('!', bx, by + 1);
          ctx.restore();
        }
      }
    }

    drawLockedBlocks(ctx, game, nowSec) {
      const blocks = game.blocks;
      const C = this.CELL;
      const now = game.elapsed;
      for (let r = 0; r < this.conf.ROWS; r++) {
        const line = blocks.grid[r];
        for (let c = 0; c < this.conf.COLS; c++) {
          const cell = line[c];
          if (!cell) continue;
          let remaining = 1;
          if (cell.temp) {
            remaining = cell.lifetime > 0
              ? Math.max(0, Math.min(1, (cell.expiresAt - now) / cell.lifetime))
              : 0;
          }
          drawBlock(ctx, c * C, r * C, C, cell.type, {
            temp: cell.temp, remaining: remaining, time: nowSec
          });
        }
      }
    }

    drawFallingPieces(ctx, game, nowSec) {
      const blocks = game.blocks;
      const C = this.CELL;
      for (let p = 0; p < blocks.pieces.length; p++) {
        const piece = blocks.pieces[p];
        const visualRow = blocks.getVisualRow(piece);
        for (let i = 0; i < piece.cells.length; i++) {
          const cell = piece.cells[i];
          const x = (piece.col + cell.x) * C;
          const y = (visualRow + cell.y) * C;
          if (y >= this.conf.FLOOR_Y) continue;
          drawBlock(ctx, x, y, C, piece.type, {
            temp: piece.temp, remaining: piece.temp ? null : undefined, time: nowSec
          });
        }
      }
    }

    drawMenuDecor(ctx) {
      const C = this.CELL;
      const decor = [
        ['J', 1, 17], ['J', 1, 16], ['J', 2, 17], ['J', 3, 17],
        ['O', 2, 16], ['O', 3, 16], ['O', 2, 15], ['O', 3, 15],
        ['Z', 28, 17], ['Z', 29, 17], ['Z', 29, 16], ['Z', 30, 16],
        ['T', 28, 14], ['T', 29, 14], ['T', 30, 14], ['T', 29, 15]
      ];
      ctx.save();
      ctx.globalAlpha = 0.8;
      for (let i = 0; i < decor.length; i++) {
        const d = decor[i];
        drawBlock(ctx, d[1] * C, d[2] * C, C, d[0], { temp: false });
      }
      ctx.restore();
    }

    /* ---------------- Personaje original: CUBIT ---------------- */

    drawPlayer(ctx, player, nowSec) {
      const P = player.conf.PLAYER;
      const moving = Math.abs(player.vx) > 28;
      const running = player.onGround && moving;
      const stride = running ? Math.sin(player.runPhase) : 0;
      const bob = running ? Math.abs(Math.sin(player.runPhase)) * 1.1 : 0;
      const pushTotal = P.PUSH_ANIM;
      const pushProgress = player.pushAnim > 0 ? 1 - player.pushAnim / pushTotal : 0;
      const kick = player.pushAnim > 0 ? Math.sin(Math.min(1, pushProgress * 1.12) * Math.PI) : 0;
      const lean = Math.round(kick * 2);
      const blink = (nowSec % 3.7) > 3.56;
      const land = player.landSquash;
      const sx = 1 + 0.24 * land;
      const sy = 1 - 0.27 * land + (!player.onGround && player.vy < -80 ? 0.045 : 0);

      // Sombra proyectada a los pies
      if (player.onGround) {
        ctx.save();
        ctx.fillStyle = 'rgba(2,6,13,0.55)';
        ctx.beginPath();
        ctx.ellipse(player.x + player.w / 2, player.y + player.h - 1, 14, 3.5, 0, 0, Math.PI * 2);
        ctx.fill();
        ctx.restore();
      }

      ctx.save();
      ctx.translate(player.x + player.w / 2, player.y + player.h);
      ctx.scale(player.facing, 1);
      ctx.scale(sx, sy);
      ctx.translate(0, -bob);

      const OUT = '#060c16';
      const PANTS = '#18324f';
      const PANTS_HI = '#2c557e';
      const BOOT = '#0a1422';
      const TOE = '#5d728c';
      const VEST = '#ff8a2a';
      const VEST_HI = '#ffb25c';
      const VEST_DARK = '#c9560d';
      const CREAM = '#ffe4b5';
      const BELT = '#24364f';
      const SLEEVE = '#246b86';
      const SLEEVE_HI = '#56bcd6';
      const GLOVE = '#f6e3c2';
      const GLOVE_D = '#c8a674';
      const SHELL = '#dfe9f4';
      const SHELL_HI = '#f8fcff';
      const SHELL_D = '#9eb2c9';
      const VISOR = '#08182a';
      const EYE = '#62f4ff';
      const HELMET = '#ffd23f';
      const HELMET_HI = '#fff2a8';
      const HELMET_D = '#e19a16';

      // 1) Mochila de energía (detrás del torso)
      px(ctx, OUT, -16 + lean, -27, 7, 16);
      px(ctx, '#2a4d6b', -15 + lean, -26, 5, 13);
      px(ctx, '#4f86ad', -15 + lean, -26, 1, 8);
      px(ctx, EYE, -14 + lean, -17, 2, 2);

      // 2) Brazo trasero
      const backSwing = running ? -stride * 2 : 0;
      const bax = Math.round(-12 + lean + backSwing);
      const bay = Math.round(-24 + (running ? Math.abs(stride) : 0));
      px(ctx, OUT, bax - 1, bay - 1, 6, 11);
      px(ctx, SLEEVE, bax, bay, 4, 7);
      px(ctx, SLEEVE_HI, bax, bay, 1, 5);
      px(ctx, OUT, bax - 1, bay + 6, 6, 5);
      px(ctx, GLOVE, bax, bay + 7, 4, 3);

      // 3) Piernas y botas
      let backLegX = -8;
      let frontLegX = 2;
      let backLegY = -11;
      let frontLegY = -11;
      let backBootY = -4;
      let frontBootY = -4;
      if (!player.onGround) {
        backLegX = -7; backLegY = -12; backBootY = -6;
        frontLegX = 1; frontLegY = -11; frontBootY = -5;
      } else if (running) {
        backLegX -= Math.round(stride * 3);
        frontLegX += Math.round(stride * 3);
        backBootY -= Math.max(0, Math.round(stride)) * 2;
        frontBootY -= Math.max(0, Math.round(-stride)) * 2;
      }

      const drawLeg = (legX, legY, bootY) => {
        const bootTop = bootY - 1;
        px(ctx, OUT, legX - 1, legY - 1, 8, Math.max(2, bootTop - (legY - 1)));
        px(ctx, PANTS, legX, legY, 6, Math.max(1, bootTop - legY));
        px(ctx, PANTS_HI, legX, legY, 2, Math.max(1, bootTop - legY - 2));
        px(ctx, OUT, legX - 2, bootTop, 10, 5);
        px(ctx, BOOT, legX - 1, bootY, 8, 3);
        px(ctx, TOE, legX + 4, bootY, 3, 2);
      };
      drawLeg(backLegX, backLegY, backBootY);
      drawLeg(frontLegX, frontLegY, frontBootY);

      // 4) Torso con chaleco reflectante
      px(ctx, OUT, -10 + lean, -28, 20, 18);
      px(ctx, VEST, -9 + lean, -27, 18, 16);
      px(ctx, VEST_HI, -9 + lean, -27, 18, 2);
      px(ctx, VEST_DARK, -9 + lean, -13, 18, 2);
      px(ctx, CREAM, -5 + lean, -25, 2, 12);
      px(ctx, CREAM, 4 + lean, -25, 2, 12);
      px(ctx, BELT, -9 + lean, -14, 18, 2);
      px(ctx, HELMET, -1 + lean, -14, 3, 2);
      px(ctx, '#0a1524', -1 + lean, -24, 5, 5);
      px(ctx, EYE, 0 + lean, -23, 3, 3);
      px(ctx, '#d7fbff', 0 + lean, -23, 1, 1);

      // 5) Brazo delantero (extendido al empujar)
      if (kick > 0.08) {
        const sleeveW = 3 + Math.round(kick * 2);
        const ax = 7 + lean;
        const ay = -25;
        px(ctx, OUT, ax - 1, ay - 1, sleeveW + 7, 8);
        px(ctx, SLEEVE, ax, ay, sleeveW + 1, 6);
        px(ctx, SLEEVE_HI, ax, ay, sleeveW + 1, 2);
        px(ctx, OUT, ax + sleeveW, ay - 1, 6, 7);
        px(ctx, GLOVE, ax + sleeveW + 1, ay, 4, 5);
        px(ctx, GLOVE_D, ax + sleeveW + 1, ay + 3, 4, 2);
      } else {
        const swing = running ? -stride * 2 : 0;
        const ax = Math.round(8 + lean + swing);
        const ay = Math.round(-25 + (running ? Math.abs(stride) : 0));
        px(ctx, OUT, ax - 1, ay - 1, 6, 11);
        px(ctx, SLEEVE, ax, ay, 4, 7);
        px(ctx, SLEEVE_HI, ax, ay, 1, 5);
        px(ctx, OUT, ax - 1, ay + 6, 6, 5);
        px(ctx, GLOVE, ax, ay + 7, 4, 3);
      }

      // 6) Cabeza, visor y casco
      const hx = lean;
      px(ctx, OUT, -3 + hx, -29, 6, 2);
      px(ctx, SHELL_HI, -6 + hx, -33, 10, 1);
      px(ctx, OUT, -12 + hx, -36, 24, 12);
      px(ctx, HELMET, -9 + hx, -39, 18, 3);
      px(ctx, HELMET_HI, -7 + hx, -39, 9, 1);
      px(ctx, HELMET, -4 + hx, -40, 8, 2);
      px(ctx, HELMET_D, -11 + hx, -36, 22, 2);
      px(ctx, '#a85f10', -11 + hx, -35, 22, 1);
      // Identidad de CUBIT: carcasa clara y visor cian
      px(ctx, OUT, -9 + hx, -34, 18, 9);
      px(ctx, SHELL, -8 + hx, -33, 16, 7);
      px(ctx, SHELL_HI, -8 + hx, -33, 16, 1);
      px(ctx, SHELL_D, -8 + hx, -28, 16, 2);
      px(ctx, '#7f96b0', -10 + hx, -31, 2, 4);
      px(ctx, '#4d637d', -10 + hx, -29, 2, 2);
      px(ctx, '#050f1c', -4 + hx, -33, 11, 6);
      px(ctx, VISOR, -3 + hx, -32, 9, 4);
      if (!blink) {
        px(ctx, EYE, -1 + hx, -31, 2, 2);
        px(ctx, EYE, 3 + hx, -31, 2, 2);
        px(ctx, '#ffffff', -1 + hx, -31, 1, 1);
        px(ctx, '#ffffff', 3 + hx, -31, 1, 1);
      } else {
        px(ctx, '#2a7891', -1 + hx, -30, 2, 1);
        px(ctx, '#2a7891', 3 + hx, -30, 2, 1);
      }
      // Piloto del casco
      const lampOn = Math.sin(nowSec * 5.2) > 0;
      px(ctx, lampOn ? EYE : '#1d647d', 4 + hx, -39, 2, 2);

      ctx.restore();
    }

    /* ---------------- Efectos ---------------- */

    drawEffects(ctx, effects) {
      if (!effects) return;

      // Ondas de choque cuadradas (estilo arcade)
      for (let i = 0; i < effects.rings.length; i++) {
        const ring = effects.rings[i];
        const t = 1 - ring.life / ring.maxLife;
        const radius = Physics.easeOutCubic(t) * ring.maxRadius;
        const alpha = (1 - t) * 0.8;
        ctx.save();
        ctx.strokeStyle = withAlpha(ring.color, alpha);
        ctx.lineWidth = Math.max(1, ring.width * (1 - t * 0.7));
        ctx.strokeRect(
          Math.round(ring.x - radius), Math.round(ring.y - radius),
          Math.round(radius * 2), Math.round(radius * 2)
        );
        ctx.restore();
      }

      // Partículas
      for (let i = 0; i < effects.particles.length; i++) {
        const p = effects.particles[i];
        const ratio = Math.max(0, p.life / p.maxLife);
        const alpha = Math.min(1, p.shrink ? ratio * 1.6 : p.life / 0.2);
        let size = p.size;
        if (p.shrink) size = Math.max(1, Math.round(p.size * ratio));
        ctx.fillStyle = withAlpha(p.color, alpha);
        ctx.fillRect(Math.round(p.x - size / 2), Math.round(p.y - size / 2), Math.round(size), Math.round(size));
      }

      // Textos flotantes de puntuación
      ctx.save();
      ctx.textAlign = 'center';
      ctx.textBaseline = 'middle';
      ctx.lineJoin = 'round';
      for (let i = 0; i < effects.texts.length; i++) {
        const t = effects.texts[i];
        const ratio = Math.max(0, t.life / t.maxLife);
        const alpha = Math.min(1, ratio * 2.4);
        const pop = 1 + 0.22 * Math.max(0, (t.life - 0.78) / 0.17);
        ctx.save();
        ctx.translate(Math.round(t.x), Math.round(t.y));
        ctx.scale(pop, pop);
        ctx.font = '900 ' + Math.round(t.size) + 'px "Courier New", Consolas, monospace';
        ctx.globalAlpha = alpha;
        ctx.lineWidth = 4;
        ctx.strokeStyle = '#06101c';
        ctx.strokeText(t.text, 0, 0);
        ctx.fillStyle = t.color;
        ctx.fillText(t.text, 0, 0);
        ctx.restore();
      }
      ctx.restore();
    }

    drawFlashes(ctx, effects) {
      if (!effects || effects.flashes.length === 0) return;
      ctx.save();
      for (let i = 0; i < effects.flashes.length; i++) {
        const f = effects.flashes[i];
        const ratio = Math.max(0, f.life / f.maxLife);
        ctx.fillStyle = withAlpha(f.color, f.alpha * ratio * ratio);
        ctx.fillRect(0, 0, this.W, this.H);
      }
      ctx.restore();
    }

    drawFrames(ctx, game, nowSec) {
      const W = this.W;
      const H = this.H;
      const floorY = this.conf.FLOOR_Y;
      const danger = game.blocks && game.blocks.isDanger() && game.state === 'playing';

      // Pilares laterales
      const pillar = ctx.createLinearGradient(0, 0, 6, 0);
      pillar.addColorStop(0, '#18263a');
      pillar.addColorStop(0.5, '#0c1524');
      pillar.addColorStop(1, '#060b14');
      ctx.fillStyle = pillar;
      ctx.fillRect(0, 0, 6, floorY);
      ctx.save();
      ctx.translate(W, 0);
      ctx.scale(-1, 1);
      ctx.fillStyle = pillar;
      ctx.fillRect(0, 0, 6, floorY);
      ctx.restore();
      px(ctx, '#2b405c', 5, 10, 1, floorY - 10);
      px(ctx, '#2b405c', W - 6, 10, 1, floorY - 10);
      for (let y = 60; y < floorY; y += 96) {
        px(ctx, '#0a1220', 2, y, 2, 2);
        px(ctx, '#0a1220', W - 4, y, 2, 2);
        px(ctx, '#4b6384', 2, y + 28, 2, 2);
        px(ctx, '#4b6384', W - 4, y + 28, 2, 2);
      }

      if (danger) {
        const a = 0.34 + 0.24 * Math.sin(nowSec * 10);
        px(ctx, withAlpha('#ff4d5e', a), 6, 10, 3, floorY - 10);
        px(ctx, withAlpha('#ff4d5e', a), W - 9, 10, 3, floorY - 10);
      }

      // Viga superior (los bloques emergen desde arriba)
      const top = ctx.createLinearGradient(0, 0, 0, 12);
      top.addColorStop(0, '#1c2c44');
      top.addColorStop(0.5, '#111d31');
      top.addColorStop(1, '#070d18');
      ctx.fillStyle = top;
      ctx.fillRect(0, 0, W, 12);
      px(ctx, '#334b6b', 0, 10, W, 1);
      px(ctx, '#060b14', 0, 11, W, 2);
      for (let x = 24; x < W; x += 64) {
        px(ctx, '#070d18', x, 4, 5, 5);
        px(ctx, '#3d587c', x + 1, 5, 2, 2);
      }
      // Pequeñas luces de estado en la viga
      for (let x = 108; x < W; x += 240) {
        const on = Math.sin(nowSec * 2.4 + x) > -0.2;
        px(ctx, on ? (danger ? '#ff4d5e' : '#5fe3f2') : '#1c3a52', x, 3, 8, 3);
      }
      if (danger) {
        const a = 0.28 + 0.2 * Math.sin(nowSec * 10);
        px(ctx, withAlpha('#ff4d5e', a), 0, 12, W, 3);
      }
    }
  }

  BF.Renderer = Renderer;
  BF.withAlpha = withAlpha;
  BF.drawBlock = drawBlock;
})(globalThis.Blockfall = globalThis.Blockfall || {});

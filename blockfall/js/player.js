/*
 * BLOCKFALL — player.js
 * Personaje controlable: aceleración, frenado, salto con coyote time y
 * buffer, gravedad, animaciones (fase de carrera, squash & stretch) y
 * empuje de columnas con E. Toda la física usa delta time.
 */
(function (BF) {
  'use strict';

  const Physics = BF.Physics;
  const Collision = BF.Collision;

  class Player {
    constructor(config) {
      this.conf = config;
      this.P = config.PLAYER;
      this.w = this.P.W;
      this.h = this.P.H;
      this.events = [];
      this.reset(this.P.SPAWN_X, config.FLOOR_Y - this.h);
    }

    reset(x, y) {
      this.x = x !== undefined ? x : this.P.SPAWN_X;
      this.y = y !== undefined ? y : this.conf.FLOOR_Y - this.h;
      this.vx = 0;
      this.vy = 0;
      this.onGround = false;
      this.facing = 1;
      this.coyote = 0;
      this.jumpBuffer = 0;
      this.pushCooldown = 0;
      this.pushAnim = 0;
      this.landSquash = 0;
      this.runPhase = 0;
      this.stepTimer = 0.08;
      this.wasMoving = false;
      this.events = [];
    }

    update(dt, input, blocks) {
      const P = this.P;

      // Temporizadores de animación / empuje.
      this.pushCooldown = Math.max(0, this.pushCooldown - dt);
      this.pushAnim = Math.max(0, this.pushAnim - dt);
      this.landSquash = Math.max(0, this.landSquash - dt * 4.8);

      // --- Entrada horizontal ---
      const axis = (input.isDown('right') ? 1 : 0) - (input.isDown('left') ? 1 : 0);
      if (axis !== 0) this.facing = axis;

      const targetVx = axis * P.MOVE_SPEED;
      let accel;
      if (axis !== 0) accel = this.onGround ? P.GROUND_ACCEL : P.AIR_ACCEL;
      else accel = this.onGround ? P.GROUND_DECEL : P.AIR_DECEL;
      this.vx = Physics.approach(this.vx, targetVx, accel * dt);

      // --- Salto: coyote time + buffer + altura variable ---
      if (this.onGround) this.coyote = P.COYOTE_TIME;
      else this.coyote = Math.max(0, this.coyote - dt);

      if (input.wasPressed('jump')) this.jumpBuffer = P.JUMP_BUFFER;
      else this.jumpBuffer = Math.max(0, this.jumpBuffer - dt);

      if (this.jumpBuffer > 0 && this.coyote > 0) {
        this.vy = Physics.jumpVelocity(P.JUMP_SPEED);
        this.onGround = false;
        this.coyote = 0;
        this.jumpBuffer = 0;
        this.landSquash = 0;
        this.events.push({ type: 'jump', x: this.x + this.w / 2, y: this.y + this.h });
      }

      const wasGrounded = this.onGround;
      const jumpHeld = input.isDown('jump');
      const gravityMult = (this.vy < 0 && !jumpHeld) ? P.LOW_JUMP_MULT : 1;
      this.vy = Physics.applyGravity(this.vy, P.GRAVITY * gravityMult, P.MAX_FALL, dt);
      const preCollisionVy = this.vy;

      // --- Movimiento horizontal y resolución de colisiones ---
      this.x += this.vx * dt;
      let solids = blocks.getCollisionRects(this.x, this.y, this.w, this.h, 4);
      Collision.resolveHorizontal(this, solids, P.WALL_LEFT, P.WALL_RIGHT);

      // --- Movimiento vertical y resolución de colisiones ---
      this.y += this.vy * dt;
      solids = blocks.getCollisionRects(this.x, this.y, this.w, this.h, 4);
      const vertical = Collision.resolveVertical(this, solids, this.conf.FLOOR_Y);
      this.onGround = vertical.landed;

      if (!wasGrounded && this.onGround && preCollisionVy > 180) {
        const impact = Math.min(1, preCollisionVy / P.MAX_FALL);
        this.landSquash = 0.55 + 0.45 * impact;
        this.events.push({ type: 'land', x: this.x + this.w / 2, y: this.y + this.h, impact: impact });
      }

      // --- Animación de carrera y polvo de pasos ---
      const speedRatio = Math.abs(this.vx) / P.MOVE_SPEED;
      if (this.onGround && speedRatio > 0.18) {
        this.runPhase += dt * (8 + speedRatio * 11);
        this.stepTimer -= dt * (0.55 + speedRatio * 0.75);
        if (this.stepTimer <= 0) {
          this.stepTimer = 0.24;
          this.events.push({
            type: 'step', x: this.x + this.w / 2, y: this.y + this.h,
            dir: this.facing, heavy: this.landSquash > 0.15
          });
        }
      } else {
        this.runPhase = 0;
        this.stepTimer = Math.min(this.stepTimer, 0.1);
      }
      this.wasMoving = axis !== 0;

      // --- Empuje (E / botón táctil): solo de pie y con recarga ---
      if (input.isDown('push') && this.pushCooldown <= 0 && this.onGround) {
        const result = blocks.tryPush(this, this.facing);
        this.pushCooldown = P.PUSH_COOLDOWN;
        if (result.pushed) {
          this.pushAnim = P.PUSH_ANIM;
        } else {
          this.pushAnim = P.PUSH_ANIM * 0.45;
          this.events.push({
            type: 'pushFail',
            x: this.x + (this.facing > 0 ? this.w + P.PUSH_REACH : -P.PUSH_REACH),
            y: this.y + this.h * 0.58,
            dir: this.facing,
            reason: result.reason || 'none'
          });
        }
      }
    }

    centerX() { return this.x + this.w / 2; }
    centerY() { return this.y + this.h / 2; }
    feetY() { return this.y + this.h; }
  }

  BF.Player = Player;
})(globalThis.Blockfall = globalThis.Blockfall || {});

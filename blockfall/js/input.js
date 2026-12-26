/*
 * BLOCKFALL — input.js
 * Traduce teclado y botones táctiles a acciones lógicas:
 * left, right, jump, push, pause y confirm.
 */
(function (BF) {
  'use strict';

  const KEY_ACTIONS = Object.freeze({
    KeyA: 'left',
    ArrowLeft: 'left',
    KeyD: 'right',
    ArrowRight: 'right',
    KeyW: 'jump',
    ArrowUp: 'jump',
    Space: 'jump',
    KeyE: 'push',
    KeyP: 'pause',
    Escape: 'pause',
    Enter: 'confirm',
    NumpadEnter: 'confirm'
  });

  class InputManager {
    constructor(doc) {
      this.doc = doc || document;
      this.win = this.doc.defaultView || window;
      this.keyboardDown = new Set();
      this.virtualPointers = new Map();
      this.pressed = new Set();

      this._onKeyDown = this._onKeyDown.bind(this);
      this._onKeyUp = this._onKeyUp.bind(this);
      this._onBlur = this._onBlur.bind(this);

      this.win.addEventListener('keydown', this._onKeyDown, { passive: false });
      this.win.addEventListener('keyup', this._onKeyUp, { passive: false });
      this.win.addEventListener('blur', this._onBlur);
      this.doc.addEventListener('visibilitychange', () => {
        if (this.doc.hidden) this._onBlur();
      });

      this._bindTouchControls();
    }

    _shouldDeferToControl(event) {
      const target = event.target;
      const isActivationKey = event.code === 'Space' || event.code === 'Enter' || event.code === 'NumpadEnter';
      if (!isActivationKey || !target || typeof target.closest !== 'function') return false;
      return Boolean(target.closest('button, a, input, select, textarea'));
    }

    _onKeyDown(event) {
      const action = KEY_ACTIONS[event.code];
      if (!action) return;
      if (event.ctrlKey || event.metaKey || event.altKey) return;
      // Dejar que un botón enfocado se active con Espacio/Enter de forma nativa.
      if (this._shouldDeferToControl(event)) return;

      event.preventDefault();
      if (event.repeat) return;
      this.keyboardDown.add(action);
      this.pressed.add(action);
    }

    _onKeyUp(event) {
      const action = KEY_ACTIONS[event.code];
      if (!action) return;
      this.keyboardDown.delete(action);
    }

    _onBlur() {
      this.keyboardDown.clear();
      this.virtualPointers.clear();
      this.pressed.clear();
    }

    _bindTouchControls() {
      const buttons = this.doc.querySelectorAll('[data-input]');
      buttons.forEach((button) => {
        const action = button.getAttribute('data-input');
        if (!action) return;

        const press = (event) => {
          if (event.pointerType === 'mouse' && event.button !== 0) return;
          event.preventDefault();
          try {
            button.setPointerCapture(event.pointerId);
          } catch (err) { /* pointer capture puede fallar en navegadores antiguos */ }
          this.virtualPointers.set(event.pointerId, action);
          this.pressed.add(action);
        };

        const release = (event) => {
          if (this.virtualPointers.get(event.pointerId) === action) {
            this.virtualPointers.delete(event.pointerId);
          }
        };

        button.addEventListener('pointerdown', press, { passive: false });
        button.addEventListener('pointerup', release);
        button.addEventListener('pointercancel', release);
        button.addEventListener('lostpointercapture', release);
        button.addEventListener('contextmenu', (event) => event.preventDefault());
      });
    }

    isDown(action) {
      if (this.keyboardDown.has(action)) return true;
      for (const held of this.virtualPointers.values()) {
        if (held === action) return true;
      }
      return false;
    }

    wasPressed(action) {
      return this.pressed.has(action);
    }

    /* Se llama al final de cada frame para consumir los flancos de pulsación. */
    endFrame() {
      this.pressed.clear();
    }

    clear() {
      this.keyboardDown.clear();
      this.virtualPointers.clear();
      this.pressed.clear();
    }
  }

  BF.InputManager = InputManager;
  BF.KEY_ACTIONS = KEY_ACTIONS;
})(globalThis.Blockfall = globalThis.Blockfall || {});

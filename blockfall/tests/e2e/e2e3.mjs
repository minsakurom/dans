import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { connect } from './cdp.mjs';

const OUT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../docs/screenshots');
const c = await connect();
const results = [];
const check = (name, ok, extra) => { results.push({ name, ok: !!ok, ...(extra !== undefined ? { extra } : {}) }); };
const sleep = c.sleep;
const state = () => c.evaluate('blockfallGame.state');
const disableSpawner = () => c.evaluate('blockfallGame.spawner.timer = 1e9;');

const metrics = () => c.evaluate(`(() => {
  const q = (s) => document.querySelector(s);
  const rect = (s) => { const el = q(s); if (!el) return null; const r = el.getBoundingClientRect(); return { x: Math.round(r.left), y: Math.round(r.top), w: Math.round(r.width), h: Math.round(r.height), right: Math.round(r.right), bottom: Math.round(r.bottom) }; };
  const cs = (s) => { const el = q(s); return el ? getComputedStyle(el) : null; };
  return {
    vw: window.innerWidth, vh: window.innerHeight,
    doc: { scrollW: document.documentElement.scrollWidth, clientW: document.documentElement.clientWidth, scrollH: document.documentElement.scrollHeight, clientH: document.documentElement.clientHeight },
    body: { scrollW: document.body.scrollWidth, clientW: document.body.clientWidth },
    arcade: rect('.arcade'), hud: rect('.hud'), screen: rect('.screen'), canvas: rect('#game-canvas'), controls: rect('.controls-bar'), touch: rect('#touch-controls'),
    touchDisplay: cs('#touch-controls').display, keyHintsDisplay: cs('.key-hints').display,
    startOverlay: rect('#screen-start'), startPanel: rect('#screen-start .start-panel'), startBtn: rect('#btn-start'),
    startOverlayScroll: (() => { const el = q('#screen-start'); return el ? { scrollH: el.scrollHeight, clientH: el.clientHeight, scrollTop: el.scrollTop } : null; })(),
    touchBtns: [...document.querySelectorAll('.touch-btn')].map(b => ({ input: b.dataset.input, display: getComputedStyle(b).display, rect: (() => { const r = b.getBoundingClientRect(); return { x: Math.round(r.left), y: Math.round(r.top), w: Math.round(r.width), h: Math.round(r.height) }; })() })),
    hudPause: rect('#btn-pause-hud'), peek: rect('#peek')
  };
})()`);

async function pointerHold(selector, ms, onDown) {
  const rect = await c.evaluate(`(() => { const el = document.querySelector(${JSON.stringify(selector)}); if (!el) return null; const r = el.getBoundingClientRect(); return { x: r.left + r.width / 2, y: r.top + r.height / 2, w: r.width, h: r.height }; })()`);
  if (!rect) throw new Error('Selector not found: ' + selector);
  if (rect.w === 0 || rect.h === 0) throw new Error('Selector zero size: ' + selector);
  await c.send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: rect.x, y: rect.y });
  await c.send('Input.dispatchMouseEvent', { type: 'mousePressed', x: rect.x, y: rect.y, button: 'left', buttons: 1, clickCount: 1 });
  await sleep(30);
  if (onDown) await onDown();
  await sleep(ms);
  await c.send('Input.dispatchMouseEvent', { type: 'mouseReleased', x: rect.x, y: rect.y, button: 'left', buttons: 0, clickCount: 1 });
}

try {
  // ================= A. Portátil 1024×640 =================
  await c.setViewport(1024, 640, false);
  await c.reload();
  await sleep(500);
  const lap = await metrics();
  console.log('LAPTOP:', JSON.stringify(lap));
  check('1024×640: sin scroll horizontal', lap.doc.scrollW <= lap.doc.clientW && lap.body.scrollW <= lap.body.clientW, `doc ${lap.doc.scrollW}/${lap.doc.clientW} body ${lap.body.scrollW}/${lap.body.clientW}`);
  check('1024×640: todo el juego cabe en el alto de la ventana', lap.arcade.bottom <= lap.vh + 1 && lap.controls.bottom <= lap.vh + 1, `arcadeBottom=${lap.arcade.bottom} vh=${lap.vh} controlsBottom=${lap.controls.bottom}`);
  check('1024×640: HUD sin desbordes', lap.hud.x >= 0 && lap.hud.right <= lap.vw && lap.hud.h >= 44, JSON.stringify(lap.hud));
  check('1024×640: panel de inicio cabe en la pantalla del juego', lap.startPanel.x >= lap.screen.x - 1 && lap.startPanel.right <= lap.screen.right + 1 && lap.startPanel.bottom <= lap.screen.bottom + 1, `panel=${JSON.stringify(lap.startPanel)} screen=${JSON.stringify(lap.screen)}`);
  check('1024×640: controles táctiles ocultos y pistas de teclado visibles', lap.touchDisplay === 'none' && lap.keyHintsDisplay !== 'none', `${lap.touchDisplay}/${lap.keyHintsDisplay}`);
  await c.screenshot(`${OUT}/13-laptop-1024.png`);

  // ================= B. Móvil 390×844 =================
  await c.setViewport(390, 844, true);
  await c.reload();
  await sleep(500);
  const mob = await metrics();
  console.log('MOBILE:', JSON.stringify(mob));
  check('390×844: sin scroll horizontal', mob.doc.scrollW <= mob.doc.clientW && mob.body.scrollW <= mob.body.clientW, `doc ${mob.doc.scrollW}/${mob.doc.clientW} body ${mob.body.scrollW}/${mob.body.clientW}`);
  check('390×844: HUD cabe en el ancho', mob.hud.x >= 0 && mob.hud.right <= mob.vw + 1, JSON.stringify(mob.hud));
  check('390×844: controles táctiles visibles con 4 botones', mob.touchDisplay === 'flex' && mob.touchBtns.length === 4 && mob.touchBtns.every(b => b.display !== 'none' && b.rect.w >= 44 && b.rect.h >= 44), JSON.stringify(mob.touchBtns));
  check('390×844: pistas de teclado ocultas en táctil', mob.keyHintsDisplay === 'none');
  check('390×844: botones táctiles dentro de la ventana', mob.touchBtns.every(b => b.rect.x >= 0 && b.rect.x + b.rect.w <= mob.vw + 1 && b.rect.y >= 0 && b.rect.y + b.rect.h <= mob.vh + 1), JSON.stringify(mob.touchBtns.map(b => b.rect)));
  const mobMenuOk = mob.startOverlay && Math.abs(mob.startOverlay.h - mob.vh) < 30 && mob.startBtn && mob.startBtn.y >= 0 && mob.startBtn.y + mob.startBtn.h <= mob.vh;
  check('390×844: menú de inicio usable a pantalla completa (panel visible sin scroll interno diminuto)', mobMenuOk, `overlay=${JSON.stringify(mob.startOverlay)} panel=${JSON.stringify(mob.startPanel)} btn=${JSON.stringify(mob.startBtn)}`);
  await c.screenshot(`${OUT}/10-mobile-menu.png`);

  // clic en COMENZAR PARTIDA (si el botón está fuera del viewport se hace scroll dentro del overlay)
  await c.evaluate(`(() => { const b = document.getElementById('btn-start'); b.scrollIntoView({ block: 'center' }); return true; })()`);
  await sleep(80);
  await c.clickSelector('#btn-start');
  await sleep(300);
  check('390×844: COMENZAR PARTIDA arranca la partida', (await state()) === 'playing');
  await disableSpawner();
  await c.screenshot(`${OUT}/11-mobile-gameplay.png`);

  // ---- controles táctiles reales ----
  const x0 = await c.evaluate('blockfallGame.player.x');
  await pointerHold('#touch-controls [data-input="right"]', 420);
  const xr = await c.evaluate('({ x: blockfallGame.player.x, facing: blockfallGame.player.facing, vx: blockfallGame.player.vx })');
  check('390×844: botón ▶ mantiene movimiento a la derecha y gira', xr.x > x0 + 22 && xr.facing === 1, `x0=${x0.toFixed(1)} x=${xr.x.toFixed(1)} vx=${xr.vx.toFixed(1)}`);
  await sleep(220);
  await pointerHold('#touch-controls [data-input="left"]', 380);
  const xl = await c.evaluate('({ x: blockfallGame.player.x, facing: blockfallGame.player.facing })');
  check('390×844: botón ◀ mueve a la izquierda y gira', xl.x < xr.x - 12 && xl.facing === -1, `Δ=${(xl.x - xr.x).toFixed(1)}`);
  await sleep(220);
  let jumpPeak = 999;
  await pointerHold('#touch-controls [data-input="jump"]', 260, async () => {
    for (let i = 0; i < 5; i++) {
      const p = await c.evaluate('({ y: blockfallGame.player.y, onGround: blockfallGame.player.onGround, vy: blockfallGame.player.vy })');
      if (p.y < jumpPeak) jumpPeak = p.y;
      await sleep(45);
    }
  });
  await sleep(650);
  const landed = await c.evaluate('({ y: blockfallGame.player.y, onGround: blockfallGame.player.onGround })');
  check('390×844: botón SALTAR salta y aterriza', jumpPeak < 465 && landed.onGround === true, `peak=${jumpPeak.toFixed(1)} landY=${landed.y.toFixed(1)}`);

  // empuje táctil
  await c.evaluate(`(() => {
    const g = blockfallGame;
    g.blocks.reset(); g.spawner.reset(); g.spawner.timer = 1e9;
    g.blocks.placeSeedBlock(17, 16, { type: 'T', pieceId: 9101 });
    g.blocks.placeSeedBlock(17, 17, { type: 'T', pieceId: 9101 });
    g.player.x = 17 * 30 - g.player.w; g.player.y = 540 - g.player.h;
    g.player.vx = 0; g.player.vy = 0; g.player.facing = 1; g.player.onGround = true; g.player.pushCooldown = 0;
    g.blocks.events.length = 0;
  })()`);
  await sleep(90);
  const beforePush = await c.evaluate('blockfallGame.score');
  await pointerHold('#touch-controls [data-input="push"]', 130);
  await sleep(80);
  const afterPush = await c.evaluate(`(() => { const g = blockfallGame; return { moved: !!g.blocks.grid[17][18] && !!g.blocks.grid[16][18], empty: g.blocks.grid[17][17] === null && g.blocks.grid[16][17] === null, score: g.score }; })()`);
  check('390×844: botón EMPUJAR desplaza la torre y puntúa', afterPush.moved && afterPush.empty && afterPush.score - beforePush >= 5, JSON.stringify(afterPush));

  // pausa / reanudar con botones en móvil
  await c.clickSelector('#btn-pause-hud');
  await sleep(200);
  const pauseMob = await c.evaluate(`(() => { const p = document.getElementById('screen-pause'); const r = p.querySelector('.overlay__panel').getBoundingClientRect(); return { state: blockfallGame.state, hidden: p.hidden, panel: { x: Math.round(r.left), right: Math.round(r.right), y: Math.round(r.top), bottom: Math.round(r.bottom), w: Math.round(r.width), h: Math.round(r.height) }, vh: innerHeight, vw: innerWidth }; })()`);
  check('390×844: PAUSA abre el panel de pausa', pauseMob.state === 'paused' && !pauseMob.hidden);
  check('390×844: panel de pausa cabe en la ventana', pauseMob.panel.x >= 0 && pauseMob.panel.right <= pauseMob.vw && pauseMob.panel.y >= 0 && pauseMob.panel.bottom <= pauseMob.vh, JSON.stringify(pauseMob.panel));
  await c.screenshot(`${OUT}/14-mobile-paused.png`);
  await c.clickSelector('#btn-resume');
  await sleep(220);
  check('390×844: CONTINUAR reanuda la partida', (await state()) === 'playing');

  // Game Over en móvil
  await c.evaluate(`(() => {
    const g = blockfallGame;
    g.blocks.reset(); g.effects.reset(); g.score = 640; g.survivalAcc = 0; g.spawner.timer = 1e9;
    g.player.reset(); g.player.onGround = true;
    g.blocks.spawnPiece({ type: 'O', matrix: Blockfall.PIECES.O.matrix, col: 15, startRow: 15, temp: false });
  })()`);
  const t0 = Date.now();
  while (Date.now() - t0 < 3000 && (await state()) !== 'gameover') await sleep(35);
  await sleep(280);
  const overMob = await c.evaluate(`(() => { const q = (s) => document.querySelector(s); const r = (s) => { const b = q(s).getBoundingClientRect(); return { x: Math.round(b.left), right: Math.round(b.right), y: Math.round(b.top), bottom: Math.round(b.bottom), w: Math.round(b.width), h: Math.round(b.height) }; }; const p = q('#screen-gameover'); return { state: blockfallGame.state, reason: blockfallGame.gameOverReason, overlay: r('#screen-gameover'), panel: r('#screen-gameover .gameover-panel'), btnRestart: r('#btn-restart'), btnHome: r('#btn-home'), overlayScroll: { scrollH: p.scrollHeight, clientH: p.clientHeight }, vw: innerWidth, vh: innerHeight, docScrollW: document.documentElement.scrollWidth, docClientW: document.documentElement.clientWidth }; })()`);
  console.log('GAMEOVER MOBILE:', JSON.stringify(overMob));
  check('390×844: Game Over se muestra a pantalla completa y cabe sin desbordar', overMob.state === 'gameover' && overMob.panel.x >= 0 && overMob.panel.right <= overMob.vw && overMob.panel.y >= 0 && overMob.panel.bottom <= overMob.vh && overMob.overlayScroll.scrollH <= overMob.overlayScroll.clientH + 1, JSON.stringify(overMob));
  check('390×844: botones de fin de partida visibles y dentro de la ventana', overMob.btnRestart.y >= 0 && overMob.btnRestart.bottom <= overMob.vh && overMob.btnHome.y >= 0 && overMob.btnHome.bottom <= overMob.vh && overMob.btnRestart.w >= 200, JSON.stringify({ r: overMob.btnRestart, h: overMob.btnHome }));
  check('390×844: sin scroll horizontal tras Game Over', overMob.docScrollW <= overMob.docClientW, `${overMob.docScrollW}/${overMob.docClientW}`);
  await c.screenshot(`${OUT}/12-mobile-gameover.png`);
  await c.clickSelector('#btn-home');
  await sleep(300);
  check('390×844: VOLVER AL INICIO regresa al menú', (await state()) === 'menu');

  // ================= C. Móvil pequeño 360×640 =================
  await c.setViewport(360, 640, true);
  await c.reload();
  await sleep(500);
  const sm = await metrics();
  console.log('SMALL:', JSON.stringify({ doc: sm.doc, hud: sm.hud, touch: sm.touch, startOverlay: sm.startOverlay, startBtn: sm.startBtn, startOverlayScroll: sm.startOverlayScroll }));
  check('360×640: sin scroll horizontal', sm.doc.scrollW <= sm.doc.clientW && sm.body.scrollW <= sm.body.clientW, `${sm.doc.scrollW}/${sm.doc.clientW}`);
  check('360×640: HUD y controles táctiles caben en el ancho', sm.hud.x >= 0 && sm.hud.right <= sm.vw + 1 && sm.touchBtns.every(b => b.rect.x >= 0 && b.rect.x + b.rect.w <= sm.vw + 1), JSON.stringify(sm.touchBtns.map(b => b.rect)));
  await c.screenshot(`${OUT}/15-mobile-small.png`);

  // restaurar escritorio
  await c.setViewport(1280, 900, false);
  await c.reload();
  await sleep(500);

  console.log('\n===== RESULTADOS E2E RESPONSIVE =====');
  for (const r of results) console.log(`${r.ok ? 'OK  ' : 'FAIL'}  ${r.name}${r.extra !== undefined ? '  [' + r.extra + ']' : ''}`);
  console.log(`\n${results.filter((r) => r.ok).length}/${results.length} comprobaciones OK`);
  const errs = c.errors();
  console.log('Errores de consola:', errs.length, errs.length ? JSON.stringify(errs.slice(0, 6)) : '');
  if (results.some((r) => !r.ok) || errs.length) process.exitCode = 1;
} catch (err) {
  console.error('E2E ERROR:', err);
  console.log(JSON.stringify(results, null, 2));
  process.exitCode = 2;
} finally {
  c.close();
}

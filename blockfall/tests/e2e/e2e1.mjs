import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { connect } from './cdp.mjs';

const OUT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../docs/screenshots');
const c = await connect();
const results = [];
const check = (name, ok, extra) => { results.push({ name, ok: !!ok, ...(extra !== undefined ? { extra } : {}) }); };
const state = () => c.evaluate('blockfallGame.state');

try {
  await c.setViewport(1280, 900, false);
  await c.reload();
  await c.sleep(500);

  // ---------- 1. Clic real en COMENZAR PARTIDA ----------
  await c.clickSelector('#btn-start');
  await c.sleep(320);
  const started = await c.evaluate(`(() => { const g = blockfallGame; const q = (id) => document.getElementById(id); return {
    state: g.state, overlayStartHidden: q('screen-start').hidden, overlayStartDisplay: getComputedStyle(q('screen-start')).display,
    pauseHidden: q('screen-pause').hidden, gameoverHidden: q('screen-gameover').hidden,
    pauseBtnDisabled: q('btn-pause-hud').disabled, activeTag: document.activeElement && document.activeElement.tagName,
    toastVisible: q('toast').classList.contains('is-visible'), toastText: q('toast').textContent,
    score: g.score, elapsed: g.elapsed, playerX: g.player.x, playerY: g.player.y, onGround: g.player.onGround
  }; })()`);
  check('clic Comenzar inicia la partida', started.state === 'playing');
  check('overlay de inicio oculto al jugar', started.overlayStartHidden && started.overlayStartDisplay === 'none');
  check('botón de pausa HUD habilitado en juego', started.pauseBtnDisabled === false);
  check('foco devuelto al documento tras pulsar botón', started.activeTag === 'BODY', started.activeTag);
  check('toast inicial visible', started.toastVisible, started.toastText);
  check('HUD de tiempo avanza desde 0', started.elapsed >= 0.2 && started.elapsed < 3, started.elapsed.toFixed(3));

  // ---------- 2. Movimiento horizontal con D y A ----------
  const x0 = await c.evaluate('blockfallGame.player.x');
  await c.keyDown('KeyD');
  await c.sleep(520);
  await c.keyUp('KeyD');
  const x1 = await c.evaluate('blockfallGame.player.x');
  const facingR = await c.evaluate('blockfallGame.player.facing');
  await c.keyDown('KeyA');
  await c.sleep(360);
  const midFacing = await c.evaluate('blockfallGame.player.facing');
  await c.keyUp('KeyA');
  await c.sleep(150);
  const x2 = await c.evaluate('blockfallGame.player.x');
  check('D mueve a la derecha', x1 > x0 + 50, `x0=${x0.toFixed(1)} x1=${x1.toFixed(1)}`);
  check('mirando a la derecha tras D', facingR === 1);
  check('A mueve a la izquierda y gira al personaje', x2 < x1 - 15 && midFacing === -1, `x1=${x1.toFixed(1)} x2=${x2.toFixed(1)} facing=${midFacing}`);

  // ---------- 3. Salto con ESPACIO (y aterrizaje) ----------
  await c.sleep(200);
  const beforeJump = await c.evaluate('({ y: blockfallGame.player.y, onGround: blockfallGame.player.onGround })');
  await c.keyDown('Space');
  await c.sleep(230);
  const midJump = await c.evaluate('({ y: blockfallGame.player.y, vy: blockfallGame.player.vy, onGround: blockfallGame.player.onGround, squash: blockfallGame.player.landSquash })');
  await c.keyUp('Space');
  await c.sleep(800);
  const afterJump = await c.evaluate('({ y: blockfallGame.player.y, onGround: blockfallGame.player.onGround, x: blockfallGame.player.x })');
  const rise = beforeJump.y - midJump.y;
  check('Espacio hace saltar (en el aire y sube)', midJump.onGround === false && rise > 70, `subida=${rise.toFixed(1)}px`);
  check('el salto supera los 3 bloques (90 px) en su punto alto', rise >= 90, `medido a 230ms=${rise.toFixed(1)}px`);
  check('vuelve a aterrizar en el suelo', afterJump.onGround === true && Math.abs(afterJump.y - 500) < 0.01, `y=${afterJump.y}`);

  // ---------- 4. Empuje con E sobre una torre apoyada ----------
  const setup = await c.evaluate(`(() => {
    const g = blockfallGame;
    g.blocks.reset();
    g.spawner.reset();
    g.blocks.placeSeedBlock(17, 16, { type: 'T', pieceId: 9001 });
    g.blocks.placeSeedBlock(17, 17, { type: 'T', pieceId: 9001 });
    g.player.x = 17 * 30 - g.player.w; g.player.y = 540 - g.player.h;
    g.player.vx = 0; g.player.vy = 0; g.player.facing = 1; g.player.onGround = true;
    g.player.pushCooldown = 0; g.player.pushAnim = 0;
    g.blocks.events.length = 0;
    return { score: g.score, px: g.player.x };
  })()`);
  await c.sleep(80);
  await c.keyDown('KeyE');
  await c.sleep(110);
  const duringPush = await c.evaluate(`(() => { const g = blockfallGame; return {
    pushAnim: g.player.pushAnim, cooldown: g.player.pushCooldown, score: g.score,
    moved: !!g.blocks.grid[17][18] && !!g.blocks.grid[16][18], originEmpty: g.blocks.grid[17][17] === null && g.blocks.grid[16][17] === null,
    pushEvents: g.blocks.events.filter(e => e.type === 'push').length, fxParticles: g.effects.particles.length
  }; })()`);
  await c.keyUp('KeyE');
  check('E empuja la torre una columna a la derecha', duringPush.moved && duringPush.originEmpty);
  check('el empuje activa animación y recarga', duringPush.pushAnim > 0 && duringPush.cooldown > 0, `anim=${duringPush.pushAnim.toFixed(3)} cd=${duringPush.cooldown.toFixed(3)}`);
  check('el empuje suma puntuación (≥ +5)', duringPush.score - setup.score >= 5, `Δ=${duringPush.score - setup.score}`);
  check('el empuje emite partículas de polvo', duringPush.fxParticles > 0, `partículas=${duringPush.fxParticles}`);

  // ---------- 5. Captura en juego (pieza cayendo + guía) ----------
  await c.sleep(1400);
  const mid = await c.evaluate(`(() => { const g = blockfallGame; return {
    state: g.state, elapsed: g.elapsed, score: g.score, pieces: g.blocks.pieces.map(p => ({ type: p.type, row: p.row, col: p.col, temp: p.temp })),
    hudScore: document.getElementById('hud-score').textContent, hudTime: document.getElementById('hud-time').textContent
  }; })()`);
  check('sigue jugando tras las pruebas de control', mid.state === 'playing', `estado=${mid.state} t=${mid.elapsed.toFixed(2)}`);
  console.log('MID:', JSON.stringify(mid));
  await c.screenshot(`${OUT}/03-gameplay.png`);

  // ---------- 6. Pausa con P, reanudar con P ----------
  await c.press('KeyP');
  await c.sleep(160);
  const pausedByKey = await c.evaluate(`(() => { const g = blockfallGame; const p = document.getElementById('screen-pause'); return {
    state: g.state, hidden: p.hidden, display: getComputedStyle(p).display, pScore: document.getElementById('pause-score').textContent,
    pTime: document.getElementById('pause-time').textContent, pLevel: document.getElementById('pause-level').textContent,
    pauseBtnDisabled: document.getElementById('btn-pause-hud').disabled
  }; })()`);
  const tPaused = await c.evaluate('blockfallGame.elapsed');
  await c.sleep(300);
  const tStill = await c.evaluate('blockfallGame.elapsed');
  check('P pausa la partida', pausedByKey.state === 'paused' && !pausedByKey.hidden && pausedByKey.display === 'flex');
  check('la pausa congela el tiempo de juego', Math.abs(tStill - tPaused) < 1e-6, `Δt=${(tStill - tPaused).toExponential(2)}`);
  check('el panel de pausa muestra estadísticas', /^\d{6}$/.test(pausedByKey.pScore) && /^\d{2}:\d{2}$/.test(pausedByKey.pTime) && pausedByKey.pLevel === '01', JSON.stringify(pausedByKey));
  check('botón de pausa HUD deshabilitado en pausa', pausedByKey.pauseBtnDisabled === true);
  await c.screenshot(`${OUT}/04-paused.png`);
  await c.press('KeyP');
  await c.sleep(160);
  check('P de nuevo reanuda', (await state()) === 'playing' && (await c.evaluate("document.getElementById('screen-pause').hidden")) === true);

  // ---------- 7. Pausa/reanudar con botones reales ----------
  await c.clickSelector('#btn-pause-hud');
  await c.sleep(160);
  check('botón PAUSA del HUD pausa', (await state()) === 'paused');
  await c.clickSelector('#btn-resume');
  await c.sleep(160);
  check('botón CONTINUAR reanuda', (await state()) === 'playing');
  await c.press('Escape');
  await c.sleep(140);
  check('Esc pausa', (await state()) === 'paused');
  await c.clickSelector('#btn-restart-pause');
  await c.sleep(300);
  const restarted = await c.evaluate(`(() => { const g = blockfallGame; return { state: g.state, score: g.score, elapsed: g.elapsed, pieces: g.blocks.pieces.length, gridBlocks: g.blocks.grid.flat().filter(Boolean).length, px: g.player.x, py: g.player.y, pauseHidden: document.getElementById('screen-pause').hidden, pauseBtnDisabled: document.getElementById('btn-pause-hud').disabled }; })()`);
  check('botón REINICIAR PARTIDA de la pausa reinicia todo', restarted.state === 'playing' && restarted.score === 0 && restarted.elapsed < 1 && restarted.gridBlocks === 0 && restarted.px === 468 && restarted.py === 500 && restarted.pauseHidden === true && restarted.pauseBtnDisabled === false, JSON.stringify(restarted));

  console.log('\n===== RESULTADOS =====');
  for (const r of results) console.log(`${r.ok ? 'OK  ' : 'FAIL'}  ${r.name}${r.extra !== undefined ? '  [' + r.extra + ']' : ''}`);
  console.log(`\n${results.filter((r) => r.ok).length}/${results.length} comprobaciones OK`);
  const errs = c.errors();
  console.log('Errores de consola:', errs.length, JSON.stringify(errs));
  if (results.some((r) => !r.ok) || errs.length) process.exitCode = 1;
} catch (err) {
  console.error('E2E ERROR:', err);
  console.log(JSON.stringify(results, null, 2));
  process.exitCode = 2;
} finally {
  c.close();
}

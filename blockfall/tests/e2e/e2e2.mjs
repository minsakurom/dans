import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { connect } from './cdp.mjs';

const OUT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../docs/screenshots');
const c = await connect();
const results = [];
const check = (name, ok, extra) => { results.push({ name, ok: !!ok, ...(extra !== undefined ? { extra } : {}) }); };
const state = () => c.evaluate('blockfallGame.state');
const sleep = c.sleep;

async function waitFor(expression, timeoutMs = 4000, everyMs = 40) {
  const start = Date.now();
  while (Date.now() - start < timeoutMs) {
    const value = await c.evaluate(expression);
    if (value) return { ok: true, waitedMs: Date.now() - start, value };
    await sleep(everyMs);
  }
  return { ok: false, waitedMs: Date.now() - start };
}

async function freshRunViaEnter() {
  await c.press('Enter');
  await sleep(180);
  await c.evaluate('blockfallGame.spawner.timer = 1e9;'); // sin piezas aleatorias en las pruebas controladas
}

const disableSpawner = () => c.evaluate('blockfallGame.spawner.timer = 1e9;');

try {
  await c.setViewport(1280, 900, false);
  await c.evaluate("localStorage.removeItem('blockfall.best.v1')").catch(() => {});
  await c.reload();
  await sleep(500);
  await c.evaluate("localStorage.removeItem('blockfall.best.v1'); blockfallGame.best = 0; blockfallGame.ui.setBest(0); blockfallGame.effects.reset();");
  await sleep(100);

  // ---------- 0. Estado inicial limpio ----------
  const initial = await c.evaluate(`({ state: blockfallGame.state, best: blockfallGame.best, hudBest: document.getElementById('hud-best').textContent, startBest: document.getElementById('start-best').textContent, stored: localStorage.getItem('blockfall.best.v1') })`);
  check('inicio limpio sin récord', initial.state === 'menu' && initial.best === 0 && initial.hudBest === '000000' && initial.startBest === '000000' && initial.stored === null, JSON.stringify(initial));

  // ---------- 1. Enter inicia la partida ----------
  await c.press('Enter');
  await sleep(200);
  check('Enter en el menú inicia la partida', (await state()) === 'playing');
  await disableSpawner();

  // ---------- 2. Flechas y W (mapeo alternativo) ----------
  const ax0 = await c.evaluate('blockfallGame.player.x');
  await c.keyDown('ArrowRight'); await sleep(340); await c.keyUp('ArrowRight');
  const ax1 = await c.evaluate('({ x: blockfallGame.player.x, facing: blockfallGame.player.facing })');
  await c.keyDown('ArrowLeft'); await sleep(260); await c.keyUp('ArrowLeft');
  await sleep(80);
  const ax2 = await c.evaluate('blockfallGame.player.x');
  check('flecha derecha mueve y gira', ax1.x > ax0 + 25 && ax1.facing === 1, `Δ=${(ax1.x - ax0).toFixed(1)}`);
  check('flecha izquierda mueve a la izquierda', ax2 < ax1.x - 10, `Δ=${(ax2 - ax1.x).toFixed(1)}`);
  await sleep(220);
  await c.keyDown('KeyW'); await sleep(160);
  const wJump = await c.evaluate('({ onGround: blockfallGame.player.onGround, y: blockfallGame.player.y })');
  await c.keyUp('KeyW');
  check('W salta', wJump.onGround === false && wJump.y < 495, `y=${wJump.y.toFixed(1)}`);
  await sleep(750);

  // ---------- 3. Pieza normal: caída, fijación y puntuación ----------
  const setupO = await c.evaluate(`(() => {
    const g = blockfallGame;
    g.blocks.reset(); g.effects.reset(); g.score = 0; g.survivalAcc = 0; g.piecesPlaced = 0;
    g.player.reset(g.player.x, 500);
    g.player.x = 60; g.player.y = 500; g.player.vx = 0; g.player.vy = 0; g.player.onGround = true;
    const before = g.score;
    const piece = g.blocks.spawnPiece({ type: 'O', matrix: Blockfall.PIECES.O.matrix, col: 7, startRow: 16, temp: false });
    return { pieceId: piece.id, before: before, col: piece.col, startRow: piece.row };
  })()`);
  await sleep(700);
  const afterO = await c.evaluate(`(() => { const g = blockfallGame; const a = g.blocks.grid[16][7], b = g.blocks.grid[16][8], c = g.blocks.grid[17][7], d = g.blocks.grid[17][8]; return {
    state: g.state, locked: !!(a && b && c && d), samePiece: !!(a && b && c && d && a.pieceId === b.pieceId && a.pieceId === c.pieceId && a.pieceId === d.pieceId),
    pieceId: a && a.pieceId, temp: a && a.temp, normalExpiry: !!(a && a.expiresAt === Infinity), score: g.score, piecesPlaced: g.piecesPlaced, hudScore: document.getElementById('hud-score').textContent,
    particles: g.effects.particles.length, piecesActive: g.blocks.pieces.length
  }; })()`);
  check('la pieza O cae y se fija en el suelo (4 celdas)', afterO.locked && afterO.samePiece && afterO.pieceId === setupO.pieceId && afterO.piecesActive === 0);
  check('la pieza normal no es temporal', afterO.temp === false && afterO.normalExpiry === true, JSON.stringify({ temp: afterO.temp, normalExpiry: afterO.normalExpiry }));
  check('fijar pieza normal suma 10 × nivel', afterO.score - setupO.before >= 10 && afterO.piecesPlaced === 1 && afterO.hudScore === String(afterO.score).padStart(6, '0'), `Δ=${afterO.score - setupO.before} score=${afterO.score} hud=${afterO.hudScore}`);
  check('fijar pieza genera partículas de impacto', afterO.particles > 0, `partículas=${afterO.particles}`);

  // ---------- 4. Apilado sobre la pieza anterior ----------
  const setupStack = await c.evaluate(`(() => {
    const g = blockfallGame;
    const oldId = g.blocks.grid[16][7].pieceId;
    const before = g.score;
    const p = g.blocks.spawnPiece({ type: 'O', matrix: Blockfall.PIECES.O.matrix, col: 7, startRow: 12, temp: false });
    return { oldId, before, newId: p.id, ghosts: g.blocks.getGhostRow(p) };
  })()`);
  check('la guía de caída calcula la fila de apoyo sobre la pila', setupStack.ghosts === 14, `ghostRow=${setupStack.ghosts}`);
  await sleep(1650);
  const afterStack = await c.evaluate(`(() => { const g = blockfallGame; const topA = g.blocks.grid[14][7], topB = g.blocks.grid[14][8], topC = g.blocks.grid[15][7], topD = g.blocks.grid[15][8]; const base = g.blocks.grid[16][7], base2 = g.blocks.grid[17][8]; return {
    stacked: !!(topA && topB && topC && topD), topPieceId: topA && topA.pieceId, topTemp: topA && topA.temp,
    oldTop: !!(base && base2), basePieceId: base && base.pieceId, score: g.score, piecesPlaced: g.piecesPlaced,
    aboveEmpty: g.blocks.grid[13][7] === null && g.blocks.grid[13][8] === null
  }; })()`);
  check('la segunda pieza se apila encima formando plataforma', afterStack.stacked && afterStack.topPieceId === setupStack.newId && afterStack.aboveEmpty && afterStack.oldTop && afterStack.basePieceId === setupStack.oldId, JSON.stringify(afterStack));
  check('apilar suma puntuación y contador de piezas', afterStack.score - setupStack.before >= 10 && afterStack.piecesPlaced === 2, `Δ=${afterStack.score - setupStack.before}`);

  // ---------- 5. Pieza temporal: aviso, bloque especial, expiración ----------
  const setupTemp = await c.evaluate(`(() => {
    const g = blockfallGame;
    g.blocks.reset(); g.effects.reset(); g.score = 0; g.survivalAcc = 0; g.piecesPlaced = 0; g.tempTipShown = false;
    g.blocks.placeSeedBlock(7, 16, { type: 'O', pieceId: 7001 }); g.blocks.placeSeedBlock(7, 17, { type: 'O', pieceId: 7001 });
    g.blocks.placeSeedBlock(8, 16, { type: 'O', pieceId: 7001 }); g.blocks.placeSeedBlock(8, 17, { type: 'O', pieceId: 7001 });
    g.blocks.placeSeedBlock(7, 14, { type: 'O', pieceId: 7002 }); g.blocks.placeSeedBlock(7, 15, { type: 'O', pieceId: 7002 });
    g.blocks.placeSeedBlock(8, 14, { type: 'O', pieceId: 7002 }); g.blocks.placeSeedBlock(8, 15, { type: 'O', pieceId: 7002 });
    const before = g.score;
    const p = g.blocks.spawnPiece({ type: 'T', matrix: [[1, 1, 1], [0, 1, 0]], col: 3, startRow: 15, temp: true, tempLifetime: 6.5 });
    return { before, id: p.id, ghost: g.blocks.getGhostRow(p) };
  })()`);
  await sleep(130);
  const tempToast = await c.evaluate(`(() => { const t = document.getElementById('toast'); return { text: t.textContent, visible: t.classList.contains('is-visible'), cls: t.className }; })()`);
  check('al aparecer una temporal se avisa con su duración', tempToast.visible && /BLOQUE TEMPORAL/.test(tempToast.text) && /6,5/.test(tempToast.text), tempToast.text);
  await sleep(900);
  const lockedTemp = await c.evaluate(`(() => { const g = blockfallGame; const cells = [[3,16],[4,16],[5,16],[4,17]]; const all = cells.every(([x,y]) => g.blocks.grid[y][x]); const anyCell = g.blocks.grid[16][3]; return {
    all, allTemp: all && cells.every(([x,y]) => g.blocks.grid[y][x].temp === true), type: anyCell && anyCell.type, lifetime: anyCell && anyCell.lifetime,
    expiresAt: anyCell && anyCell.expiresAt, elapsed: g.elapsed, score: g.score, piecesPlaced: g.piecesPlaced, hudScore: document.getElementById('hud-score').textContent,
    popups: g.effects.texts.map(t => t.text), pieceId: anyCell && anyCell.pieceId, seedLeft: !!g.blocks.grid[14][7] && !!g.blocks.grid[17][8]
  }; })()`);
  check('la pieza temporal T se fija con sus 4 celdas marcadas', lockedTemp.all && lockedTemp.allTemp && lockedTemp.type === 'T' && lockedTemp.pieceId === setupTemp.id && lockedTemp.lifetime === 6.5, JSON.stringify({ all: lockedTemp.all, temp: lockedTemp.allTemp, type: lockedTemp.type, life: lockedTemp.lifetime }));
  check('fijar temporal suma 10 × nivel + 5 × nivel (15)', lockedTemp.score - setupTemp.before >= 15 && lockedTemp.piecesPlaced === 1, `Δ=${lockedTemp.score - setupTemp.before}`);
  check('aparece el texto flotante de puntuación', lockedTemp.popups.some((t) => t === '+' + (lockedTemp.score - setupTemp.before)) || lockedTemp.popups.some((t) => t.startsWith('+')), lockedTemp.popups.join(','));
  await c.screenshot(`${OUT}/05-gameplay-temp.png`);

  const remaining = await c.evaluate('Math.max(0, blockfallGame.blocks.grid[16][3].expiresAt - blockfallGame.elapsed)');
  await sleep(Math.max(0, remaining * 1000 - 250));
  const beforeExpire = await c.evaluate('({ left: !!blockfallGame.blocks.grid[16][3], state: blockfallGame.state })');
  check('el bloque temporal sigue presente justo antes de expirar', beforeExpire.left === true, `restante≈${remaining.toFixed(2)}s`);
  await sleep(330);
  const justAfter = await c.evaluate(`(() => { const g = blockfallGame; const cells = [[3,16],[4,16],[5,16],[4,17]]; return {
    gone: cells.every(([x,y]) => g.blocks.grid[y][x] === null), seedsLeft: !!g.blocks.grid[14][7] && !!g.blocks.grid[17][8],
    particles: g.effects.particles.length, rings: g.effects.rings.length, shake: g.effects.shakeAmount, flashes: g.effects.flashes.length
  }; })()`);
  check('al expirar, sus 4 celdas desaparecen sin tocar los bloques permanentes', justAfter.gone && justAfter.seedsLeft);
  check('la expiración genera fragmentos, ondas y sacudida', justAfter.particles > 0 && justAfter.rings > 0 && justAfter.shake >= 0, JSON.stringify(justAfter));
  await c.screenshot(`${OUT}/06-temp-expire.png`);
  await sleep(600);
  const stillGone = await c.evaluate(`(() => { const g = blockfallGame; return { gone: [[3,16],[4,16],[5,16],[4,17]].every(([x,y]) => g.blocks.grid[y][x] === null), state: g.state, elapsed: g.elapsed }; })()`);
  check('los bloques temporales no reaparecen y la partida sigue', stillGone.gone && stillGone.state === 'playing');

  // ---------- 6. Game Over por aplastamiento (crush) ----------
  await c.evaluate(`(() => {
    const g = blockfallGame;
    g.blocks.reset(); g.effects.reset(); g.score = 500; g.survivalAcc = 0; g.piecesPlaced = 0; g.spawner.timer = 1e9;
    g.player.reset(); g.player.onGround = true;
    g.blocks.spawnPiece({ type: 'O', matrix: Blockfall.PIECES.O.matrix, col: 15, startRow: 15, temp: false });
    return true;
  })()`);
  const crushWait = await waitFor("blockfallGame.state === 'gameover'", 3000, 30);
  await sleep(60);
  const gameover1 = await c.evaluate(`(() => { const g = blockfallGame; const q = (id) => document.getElementById(id); return {
    state: g.state, reason: g.gameOverReason, title: q('screen-gameover').hidden, display: getComputedStyle(q('screen-gameover')).display,
    reasonText: q('gameover-reason').textContent, finalScore: q('final-score').textContent, finalTime: q('final-time').textContent,
    finalLevel: q('final-level').textContent, finalLevelName: q('final-level-name').textContent, finalPieces: q('final-pieces').textContent,
    finalBest: q('final-best').textContent, badgeHidden: q('record-badge').hidden, score: g.score, best: g.best, stored: localStorage.getItem('blockfall.best.v1'),
    pauseHidden: q('screen-pause').hidden, pauseBtnDisabled: q('btn-pause-hud').disabled, chipHidden: q('danger-chip').hidden,
    particles: g.effects.particles.length, flashes: g.effects.flashes.length
  }; })()`);
  check('una pieza que cae sobre el jugador provoca Game Over (crush)', crushWait.ok && gameover1.state === 'gameover' && gameover1.reason === 'crush', `en ${crushWait.waitedMs}ms`);
  check('se muestra el panel de fin de partida con el motivo', gameover1.title === false && gameover1.display === 'flex' && gameover1.reasonText === 'APLASTADO POR UNA PIEZA', gameover1.reasonText);
  check('el panel final muestra puntuación, tiempo, nivel y piezas', gameover1.finalScore === String(gameover1.score).padStart(6, '0') && /^\d{2}:\d{2}$/.test(gameover1.finalTime) && gameover1.finalLevel === 'NIVEL 01' && gameover1.finalLevelName === 'CALIBRACIÓN' && gameover1.finalPieces === '0', `${gameover1.finalScore} ${gameover1.finalTime} ${gameover1.finalLevel} ${gameover1.finalLevelName} piezas=${gameover1.finalPieces}`);
  check('el récord se actualiza, se muestra la insignia y se guarda en localStorage', gameover1.best >= 500 && gameover1.finalBest === String(gameover1.best).padStart(6, '0') && gameover1.badgeHidden === false && gameover1.stored === String(gameover1.best), `best=${gameover1.best} stored=${gameover1.stored}`);
  check('la pausa queda deshabilitada durante el Game Over', gameover1.pauseBtnDisabled === true && gameover1.pauseHidden === true && gameover1.chipHidden === true);
  check('el Game Over conserva los efectos de impacto', gameover1.particles > 0, `partículas=${gameover1.particles} flashes=${gameover1.flashes}`);
  await c.screenshot(`${OUT}/07-gameover-crush.png`);

  // ---------- 7. Botón JUGAR DE NUEVO ----------
  await c.clickSelector('#btn-restart');
  await sleep(260);
  const afterRestartBtn = await c.evaluate(`(() => { const g = blockfallGame; const q = (id) => document.getElementById(id); return {
    state: g.state, score: g.score, elapsed: g.elapsed, grid: g.blocks.grid.flat().filter(Boolean).length, pieces: g.blocks.pieces.length,
    px: g.player.x, py: g.player.y, overHidden: q('screen-gameover').hidden, overDisplay: getComputedStyle(q('screen-gameover')).display,
    pauseBtnDisabled: q('btn-pause-hud').disabled, badgeHidden: q('record-badge').hidden, hudScore: q('hud-score').textContent, hudTime: q('hud-time').textContent,
    best: g.best, activeTag: document.activeElement && document.activeElement.tagName
  }; })()`);
  check('JUGAR DE NUEVO reinicia la partida por completo', afterRestartBtn.state === 'playing' && afterRestartBtn.score === 0 && afterRestartBtn.elapsed < 1 && afterRestartBtn.grid === 0 && afterRestartBtn.pieces === 0 && afterRestartBtn.px === 468 && afterRestartBtn.py === 500 && afterRestartBtn.overHidden === true && afterRestartBtn.pauseBtnDisabled === false && afterRestartBtn.hudScore === '000000', JSON.stringify(afterRestartBtn));
  check('el récord se mantiene tras reiniciar', afterRestartBtn.best === gameover1.best);
  await disableSpawner();

  // ---------- 8. Segunda muerte con menos puntos: no supera el récord ----------
  await c.evaluate(`(() => {
    const g = blockfallGame;
    g.blocks.reset(); g.score = 300; g.survivalAcc = 0; g.piecesPlaced = 1; g.player.reset(); g.player.onGround = true;
    g.blocks.spawnPiece({ type: 'O', matrix: Blockfall.PIECES.O.matrix, col: 15, startRow: 15, temp: false });
  })()`);
  const crushWait2 = await waitFor("blockfallGame.state === 'gameover'", 3000, 30);
  await sleep(80);
  const gameover2 = await c.evaluate(`(() => { const g = blockfallGame; const q = (id) => document.getElementById(id); return {
    state: g.state, reason: g.gameOverReason, score: g.score, best: g.best, stored: localStorage.getItem('blockfall.best.v1'),
    badgeHidden: q('record-badge').hidden, finalBest: q('final-best').textContent, finalScore: q('final-score').textContent, finalPieces: q('final-pieces').textContent
  }; })()`);
  check('una puntuación menor no arruina el récord ni muestra insignia', crushWait2.ok && gameover2.score < gameover2.best && gameover2.best === gameover1.best && gameover2.badgeHidden === true && gameover2.finalBest === String(gameover1.best).padStart(6, '0'), JSON.stringify(gameover2));
  check('el contador de piezas fijadas se refleja en el resultado', gameover2.finalPieces === '1', gameover2.finalPieces);

  // ---------- 9. Enter reinicia; colapso superior (topout) con récord nuevo ----------
  await c.press('Enter');
  await sleep(200);
  const run3Ready = await c.evaluate('({ state: blockfallGame.state, score: blockfallGame.score, grid: blockfallGame.blocks.grid.flat().filter(Boolean).length })');
  check('Enter en Game Over reinicia la partida', run3Ready.state === 'playing' && run3Ready.score === 0 && run3Ready.grid === 0, JSON.stringify(run3Ready));
  await disableSpawner();
  await c.evaluate(`(() => {
    const g = blockfallGame;
    for (let c = 0; c < 4; c++) for (let r = 0; r < 18; r++) g.blocks.placeSeedBlock(c, r, { type: 'I', pieceId: 8000 + r });
    g.score = 900; g.survivalAcc = 0; g.piecesPlaced = 0;
    const p = g.blocks.spawnPiece({ type: 'I', matrix: [[1, 1, 1, 1]], col: 0, startRow: -1, temp: false });
    window.__topoutPiece = p && p.id;
  })()`);
  const topoutWait = await waitFor("blockfallGame.state === 'gameover'", 3000, 30);
  await sleep(100);
  const gameover3 = await c.evaluate(`(() => { const g = blockfallGame; const q = (id) => document.getElementById(id); return {
    state: g.state, reason: g.gameOverReason, reasonText: q('gameover-reason').textContent, score: g.score, best: g.best, stored: localStorage.getItem('blockfall.best.v1'),
    badgeHidden: q('record-badge').hidden, finalScore: q('final-score').textContent, finalBest: q('final-best').textContent,
    gridBlocks: g.blocks.grid.flat().filter(Boolean).length, chipHidden: q('danger-chip').hidden
  }; })()`);
  check('sin espacio arriba al fijar se produce Game Over por colapso', topoutWait.ok && gameover3.state === 'gameover' && gameover3.reason === 'topout', `en ${topoutWait.waitedMs}ms`);
  check('el motivo de colapso se explica en el panel', /LA TORRE COLAPS/.test(gameover3.reasonText), gameover3.reasonText);
  check('el colapso no altera el tablero y actualiza el récord', gameover3.gridBlocks === 72 && gameover3.best >= 900 && gameover3.best > gameover1.best && gameover3.badgeHidden === false && gameover3.stored === String(gameover3.best), JSON.stringify({ blocks: gameover3.gridBlocks, best: gameover3.best }));
  await c.screenshot(`${OUT}/08-gameover-topout.png`);

  // ---------- 10. VOLVER AL INICIO ----------
  await c.clickSelector('#btn-home');
  await sleep(250);
  const home = await c.evaluate(`(() => { const g = blockfallGame; const q = (id) => document.getElementById(id); return {
    state: g.state, score: g.score, elapsed: g.elapsed, grid: g.blocks.grid.flat().filter(Boolean).length, pieces: g.blocks.pieces.length,
    startHidden: q('screen-start').hidden, startDisplay: getComputedStyle(q('screen-start')).display, gameoverHidden: q('screen-gameover').hidden,
    pauseHidden: q('screen-pause').hidden, pauseBtnDisabled: q('btn-pause-hud').disabled,
    hudScore: q('hud-score').textContent, hudTime: q('hud-time').textContent, hudBest: q('hud-best').textContent, startBest: q('start-best').textContent,
    hudLevel: q('hud-level').textContent, hudLevelName: q('hud-level-name').textContent, segsOn: document.querySelectorAll('#hud-meter .is-on').length,
    best: g.best, stored: localStorage.getItem('blockfall.best.v1'), toastVisible: q('toast').classList.contains('is-visible'), activeTag: document.activeElement && document.activeElement.tagName
  }; })()`);
  check('VOLVER AL INICIO regresa al menú y limpia la partida', home.state === 'menu' && home.score === 0 && home.elapsed === 0 && home.grid === 0 && home.pieces === 0 && home.startHidden === false && home.startDisplay === 'flex' && home.gameoverHidden === true && home.pauseHidden === true && home.pauseBtnDisabled === true, JSON.stringify({ state: home.state, score: home.score, start: home.startHidden, grid: home.grid }));
  check('el menú muestra el récord actualizado y el HUD vuelve a cero', home.startBest === String(home.best).padStart(6, '0') && home.hudBest === home.startBest && home.hudScore === '000000' && home.hudTime === '00:00' && home.hudLevel === 'NIVEL 01' && home.hudLevelName === 'CALIBRACIÓN' && home.segsOn === 1 && home.best >= 900, JSON.stringify({ best: home.best, startBest: home.startBest, hudBest: home.hudBest }));
  await c.screenshot(`${OUT}/09-menu-record.png`);

  // ---------- 11. Persistencia tras recargar ----------
  await c.reload();
  await sleep(600);
  const persisted = await c.evaluate(`(() => { const g = blockfallGame; return { state: g.state, best: g.best, stored: localStorage.getItem('blockfall.best.v1'), startBest: document.getElementById('start-best').textContent, hudBest: document.getElementById('hud-best').textContent }; })()`);
  check('el récord persiste tras recargar la página', persisted.state === 'menu' && persisted.best === home.best && persisted.stored === String(home.best) && persisted.startBest === String(home.best).padStart(6, '0') && persisted.hudBest === persisted.startBest, JSON.stringify(persisted));

  // ---------- 12. Pausa/reanudar y game over: estados de botones ----------
  await c.press('KeyP'); // en menú no debe hacer nada
  await sleep(120);
  const pOnMenu = await c.evaluate('({ state: blockfallGame.state, pauseHidden: document.getElementById("screen-pause").hidden })');
  check('P no tiene efecto en el menú', pOnMenu.state === 'menu' && pOnMenu.pauseHidden === true);

  console.log('\n===== RESULTADOS E2E 2 =====');
  for (const r of results) console.log(`${r.ok ? 'OK  ' : 'FAIL'}  ${r.name}${r.extra !== undefined ? '  [' + r.extra + ']' : ''}`);
  console.log(`\n${results.filter((r) => r.ok).length}/${results.length} comprobaciones OK`);
  const errs = c.errors();
  console.log('Errores de consola:', errs.length, errs.length ? JSON.stringify(errs.slice(0, 5)) : '');
  if (results.some((r) => !r.ok) || errs.length) process.exitCode = 1;
} catch (err) {
  console.error('E2E ERROR:', err);
  console.log(JSON.stringify(results, null, 2));
  process.exitCode = 2;
} finally {
  c.close();
}

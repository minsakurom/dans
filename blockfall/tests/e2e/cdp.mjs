import fs from 'node:fs';

export async function connect(port = 9333) {
  const list = await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  const page = list.find((t) => t.type === 'page' && t.url.startsWith('file:'));
  if (!page) throw new Error('No page target found: ' + JSON.stringify(list.map((t) => [t.type, t.url])));
  return connectTo(page.webSocketDebuggerUrl);
}

export async function connectTo(wsUrl) {
  const ws = new WebSocket(wsUrl);
  await new Promise((res, rej) => { ws.onopen = res; ws.onerror = (e) => rej(new Error('WS error ' + (e.message || ''))); });
  let seq = 0;
  const pending = new Map();
  const logs = [];
  ws.onmessage = (ev) => {
    const msg = JSON.parse(ev.data);
    if (msg.id && pending.has(msg.id)) {
      const { res, rej } = pending.get(msg.id);
      pending.delete(msg.id);
      if (msg.error) rej(new Error(msg.error.message + ' ' + JSON.stringify(msg.error.data || '')));
      else res(msg.result);
      return;
    }
    if (msg.method === 'Runtime.exceptionThrown') {
      const d = msg.params.exceptionDetails;
      logs.push({ kind: 'exception', text: (d.exception && (d.exception.description || d.exception.value)) || d.text });
    } else if (msg.method === 'Runtime.consoleAPICalled') {
      logs.push({ kind: 'console-' + msg.params.type, text: msg.params.args.map((a) => a.value !== undefined ? String(a.value) : (a.description || a.type)).join(' ') });
    } else if (msg.method === 'Log.entryAdded') {
      const e = msg.params.entry;
      logs.push({ kind: 'log-' + e.level, text: e.text + (e.url ? ' @ ' + e.url : '') });
    }
  };
  const send = (method, params = {}) => new Promise((res, rej) => {
    const id = ++seq;
    pending.set(id, { res, rej });
    ws.send(JSON.stringify({ id, method, params }));
  });
  const evaluate = async (expression) => {
    const r = await send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
    if (r.exceptionDetails) {
      const d = r.exceptionDetails;
      throw new Error('Eval exception: ' + ((d.exception && (d.exception.description || d.exception.value)) || d.text));
    }
    return r.result.value;
  };
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

  const KEY_DEFS = {
    KeyA: ['a', 65], KeyD: ['d', 68], KeyW: ['w', 87], KeyE: ['e', 69], KeyP: ['p', 80],
    ArrowLeft: ['ArrowLeft', 37], ArrowRight: ['ArrowRight', 39], ArrowUp: ['ArrowUp', 38],
    Space: [' ', 32], Enter: ['Enter', 13], Escape: ['Escape', 27]
  };
  const keyEvent = (type, code) => {
    const [key, vk] = KEY_DEFS[code];
    return send('Input.dispatchKeyEvent', {
      type, code, key, windowsVirtualKeyCode: vk, nativeVirtualKeyCode: vk,
      text: type === 'keyDown' && key.length === 1 ? key : undefined
    });
  };
  const keyDown = (code) => keyEvent('keyDown', code);
  const keyUp = (code) => keyEvent('keyUp', code);
  const press = async (code, holdMs = 70) => { await keyDown(code); await sleep(holdMs); await keyUp(code); };

  const clickSelector = async (selector) => {
    const rect = await evaluate(`(() => { const el = document.querySelector(${JSON.stringify(selector)}); if (!el) return null; const r = el.getBoundingClientRect(); return { x: r.left + r.width / 2, y: r.top + r.height / 2, w: r.width, h: r.height }; })()`);
    if (!rect) throw new Error('Selector not found: ' + selector);
    if (rect.w === 0 || rect.h === 0) throw new Error('Selector has zero size: ' + selector);
    await send('Input.dispatchMouseEvent', { type: 'mouseMoved', x: rect.x, y: rect.y });
    await send('Input.dispatchMouseEvent', { type: 'mousePressed', x: rect.x, y: rect.y, button: 'left', buttons: 1, clickCount: 1 });
    await send('Input.dispatchMouseEvent', { type: 'mouseReleased', x: rect.x, y: rect.y, button: 'left', buttons: 0, clickCount: 1 });
    return rect;
  };

  const screenshot = async (filePath) => {
    const r = await send('Page.captureScreenshot', { format: 'png', fromSurface: true, captureBeyondViewport: false });
    fs.mkdirSync(filePath.replace(/[\\/][^\\/]+$/, ''), { recursive: true });
    fs.writeFileSync(filePath, Buffer.from(r.data, 'base64'));
    return filePath;
  };

  const setViewport = (width, height, mobile = false) => send('Emulation.setDeviceMetricsOverride', {
    width, height, deviceScaleFactor: 1, mobile,
    screenWidth: width, screenHeight: height
  });
  const clearViewport = () => send('Emulation.clearDeviceMetricsOverride');

  const reload = async () => {
    await send('Page.enable');
    await send('Runtime.enable');
    await send('Log.enable');
    await send('Log.clear').catch(() => {});
    logs.length = 0;
    // La página anterior puede lanzar algún error de su último frame antes
    // de que la recarga se aplique; vaciamos de nuevo justo antes de recargar.
    await sleep(120);
    await send('Log.clear').catch(() => {});
    logs.length = 0;
    const loaded = new Promise((res) => {
      const check = (ev) => {
        try {
          const msg = JSON.parse(ev.data);
          if (msg.method === 'Page.loadEventFired') { ws.removeEventListener('message', check); res(); }
        } catch (err) { /* ignore */ }
      };
      ws.addEventListener('message', check);
    });
    await send('Page.reload', { ignoreCache: true });
    await Promise.race([loaded, sleep(8000)]);
    await sleep(350);
  };

  const errors = () => logs.filter((l) => /error|exception|warning/.test(l.kind) && !/favicon/.test(l.text));
  return { ws, send, evaluate, sleep, keyDown, keyUp, press, clickSelector, screenshot, setViewport, clearViewport, reload, logs, errors, close: () => ws.close() };
}

/*
 * BLOCKFALL — serve.mjs
 * Servidor estático mínimo con módulos nativos de Node (sin dependencias).
 * Sirve la carpeta del juego en 0.0.0.0 para poder abrirlo desde el PC
 * (http://localhost:8080) y desde el teléfono en la misma red
 * (http://<IP-del-PC>:8080).
 *
 * Uso:
 *   node serve.mjs                  → puerto 8080, todas las interfaces
 *   PORT=9000 node serve.mjs        → otro puerto
 *   HOST=127.0.0.1 node serve.mjs   → solo acceso local del PC
 */
import http from 'node:http';
import fs from 'node:fs';
import fsp from 'node:fs/promises';
import path from 'node:path';
import os from 'node:os';
import { fileURLToPath } from 'node:url';

const ROOT = path.dirname(fileURLToPath(import.meta.url));
const HOST = process.env.HOST || '0.0.0.0';
const PORT = Number(process.env.PORT) || 8080;

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.mjs': 'text/javascript; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.ico': 'image/x-icon',
  '.txt': 'text/plain; charset=utf-8',
  '.md': 'text/markdown; charset=utf-8'
};

function contentType(filePath) {
  return MIME[path.extname(filePath).toLowerCase()] || 'application/octet-stream';
}

/* Convierte la URL en una ruta segura dentro de ROOT (sin escapes con ..). */
function resolveRequestPath(rawUrl) {
  let pathname;
  try {
    pathname = decodeURIComponent(new URL(rawUrl, 'http://localhost').pathname);
  } catch (err) {
    return null;
  }
  if (pathname.includes('\0')) return null;
  if (pathname.endsWith('/')) pathname += 'index.html';
  const relative = pathname.replace(/^\/+/, '');
  const segments = relative.split('/').filter((s) => s.length > 0);
  if (segments.some((s) => s === '.' || s === '..' || s.startsWith('.'))) return null;
  const resolved = path.resolve(ROOT, ...segments);
  const rootWithSep = ROOT.endsWith(path.sep) ? ROOT : ROOT + path.sep;
  if (resolved !== ROOT && !resolved.startsWith(rootWithSep)) return null;
  return resolved;
}

function send(res, status, body, headers) {
  const payload = Buffer.isBuffer(body) ? body : Buffer.from(String(body), 'utf8');
  res.writeHead(status, {
    'Content-Type': 'text/plain; charset=utf-8',
    'Content-Length': payload.length,
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff',
    ...headers
  });
  res.end(payload);
}

const server = http.createServer(async (req, res) => {
  try {
    if (req.method !== 'GET' && req.method !== 'HEAD') {
      send(res, 405, 'Método no permitido', { Allow: 'GET, HEAD' });
      return;
    }

    const filePath = resolveRequestPath(req.url || '/');
    if (!filePath) {
      send(res, 400, 'Solicitud inválida');
      return;
    }

    let stat;
    try {
      stat = await fsp.stat(filePath);
    } catch (err) {
      send(res, 404, 'No encontrado: ' + (req.url || '/') + '\nPrueba con http://localhost:' + PORT + '/');
      return;
    }
    if (stat.isDirectory()) {
      // Las carpetas sin barra final redirigen para que funcionen rutas relativas.
      const url = req.url || '/';
      res.writeHead(302, { Location: url + '/' });
      res.end();
      return;
    }

    res.writeHead(200, {
      'Content-Type': contentType(filePath),
      'Content-Length': stat.size,
      'Cache-Control': 'no-store',
      'X-Content-Type-Options': 'nosniff'
    });
    if (req.method === 'HEAD') {
      res.end();
      return;
    }
    fs.createReadStream(filePath)
      .on('error', () => { res.destroy(); })
      .pipe(res);
    if (process.env.QUIET !== '1') {
      console.log(new Date().toLocaleTimeString() + '  ' + req.method + ' ' + req.url + '  ← ' + (req.socket.remoteAddress || '?'));
    }
  } catch (err) {
    send(res, 500, 'Error interno del servidor');
    console.error('Error sirviendo', req.url, err);
  }
});

const VIRTUAL_ADAPTER = /vEthernet|WSL|Hyper-V|VirtualBox|VMware|Virtual|Loopback|Docker|Tailscale|ZeroTier|Bluetooth|Npcap|\bTAP\b|\bTUN\b|WireGuard|Radmin|Hamachi/i;
// Prefijos MAC de adaptadores virtuales habituales (VirtualBox, Hyper-V/WSL, VMware, Docker).
const VIRTUAL_MAC = /^(0a:00:27|08:00:27|00:15:5d|00:50:56|00:0c:29|00:05:69|00:1c:14|02:42):/i;

function lanAddresses() {
  const real = [];
  const virtual = [];
  const nets = os.networkInterfaces();
  for (const name of Object.keys(nets)) {
    for (const net of nets[name] || []) {
      if (net.family !== 'IPv4' || net.internal) continue;
      const entry = { name, address: net.address };
      if (VIRTUAL_ADAPTER.test(name) || VIRTUAL_MAC.test(String(net.mac || ''))) virtual.push(entry);
      else real.push(entry);
    }
  }
  // Si solo hay adaptadores virtuales (máquinas virtuales/contenedores), mostrarlos igualmente.
  return real.length > 0 ? real : virtual;
}

server.on('error', (err) => {
  if (err && err.code === 'EADDRINUSE') {
    console.error(`El puerto ${PORT} ya está ocupado. Prueba con otro: PORT=8090 node serve.mjs`);
  } else {
    console.error('No se pudo iniciar el servidor:', err && err.message ? err.message : err);
  }
  process.exit(1);
});

server.listen(PORT, HOST, () => {
  console.log('');
  console.log('BLOCKFALL sirviéndose en ' + ROOT);
  console.log('  En este PC:   http://localhost:' + PORT + '/');
  if (HOST === '0.0.0.0' || HOST === '::') {
    for (const { name, address } of lanAddresses()) {
      console.log('  En el móvil:  http://' + address + ':' + PORT + '/   (' + name + ')');
    }
    console.log('El móvil debe estar en la misma red Wi-Fi. Si no carga, permite Node.js en el firewall de Windows.');
  } else {
    console.log('  (solo accesible desde este PC porque HOST=' + HOST + ')');
  }
  console.log('Pulsa Ctrl+C para detenerlo.');
  console.log('');
});

for (const signal of ['SIGINT', 'SIGTERM']) {
  process.on(signal, () => {
    server.close(() => process.exit(0));
    setTimeout(() => process.exit(0), 500).unref();
  });
}

// Exporta los ornamentos de temporada de la web (public/images/ornaments/*.svg) a los PNG que
// incrustan los PDF del backend (Springboot-Backend/src/main/resources/pdf/ornaments/*.png).
// Así la web y los documentos usan los mismos originales. Ejecutar tras cambiar un SVG:
//   make ornaments        (o: node scripts/export-ornaments.mjs)
// Usa Chrome sin interfaz por el protocolo de depuración, sin dependencias de npm.
// CHROME indica otro ejecutable si no está en /usr/bin/google-chrome.
import { spawn } from 'node:child_process';
import { mkdtempSync, readdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const source = join(root, 'public/images/ornaments');
const target = join(root, '../Springboot-Backend/src/main/resources/pdf/ornaments');
// 16 mm a 600 ppp: el trazo se ve nítido al imprimir y cada archivo sigue pesando pocos kB.
const SIZE = 384;
const PORT = 9341;

const profile = mkdtempSync(join(tmpdir(), 'atlan-ornaments-'));
const chrome = spawn(process.env.CHROME ?? '/usr/bin/google-chrome', [
  '--headless=new', `--remote-debugging-port=${PORT}`, `--user-data-dir=${profile}`,
  '--no-first-run', '--no-default-browser-check', '--hide-scrollbars', 'about:blank',
], { stdio: 'ignore' });
const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

try {
  let page;
  for (let attempt = 0; attempt < 50 && !page; attempt++) {
    try {
      page = (await (await fetch(`http://127.0.0.1:${PORT}/json/list`)).json()).find((item) => item.type === 'page');
    } catch {
      // Chrome todavía está arrancando.
    }
    if (!page) await pause(200);
  }
  if (!page) throw new Error('Chrome did not start');
  const socket = new WebSocket(page.webSocketDebuggerUrl);
  await new Promise((resolve) => socket.addEventListener('open', resolve, { once: true }));
  let nextId = 0;
  const pending = new Map();
  socket.addEventListener('message', (event) => {
    const message = JSON.parse(event.data);
    pending.get(message.id)?.(message);
    pending.delete(message.id);
  });
  const send = (method, params = {}) => new Promise((resolve) => {
    const id = ++nextId;
    pending.set(id, resolve);
    socket.send(JSON.stringify({ id, method, params }));
  });

  await send('Page.enable');
  await send('Emulation.setDeviceMetricsOverride', { width: SIZE, height: SIZE, deviceScaleFactor: 1, mobile: false });
  // Fondo transparente: el PNG conserva solo el trazo, igual que el SVG.
  await send('Emulation.setDefaultBackgroundColorOverride', { color: { r: 0, g: 0, b: 0, a: 0 } });
  for (const file of readdirSync(source).filter((name) => name.endsWith('.svg')).sort()) {
    const svg = readFileSync(join(source, file), 'utf8');
    const html = `<!doctype html><html><body style="margin:0;background:transparent">`
      + `<img src="data:image/svg+xml;base64,${Buffer.from(svg).toString('base64')}" width="${SIZE}" height="${SIZE}" style="display:block"></body></html>`;
    await send('Page.navigate', { url: `data:text/html;base64,${Buffer.from(html).toString('base64')}` });
    await pause(300);
    const { result } = await send('Page.captureScreenshot', {
      format: 'png',
      clip: { x: 0, y: 0, width: SIZE, height: SIZE, scale: 1 },
    });
    const output = join(target, file.replace(/\.svg$/, '.png'));
    writeFileSync(output, Buffer.from(result.data, 'base64'));
    console.log(`${file} -> ${output}`);
  }
  socket.close();
} finally {
  chrome.kill();
  await pause(300);
  rmSync(profile, { recursive: true, force: true });
}

// The website, and the list of people who want to know when the app is out.
// No packages: files are read once at the start, addresses are kept in one text file.
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { createHash } from 'node:crypto';
import { fileURLToPath } from 'node:url';

const MOST = 100_000, PER_HOUR = 20, HOUR_MS = 3600_000, MAX_TRIES_KEYS = 10_000;
const TYPES = { html: 'text/html; charset=utf-8', css: 'text/css; charset=utf-8', js: 'text/javascript; charset=utf-8', svg: 'image/svg+xml', webp: 'image/webp', jpg: 'image/jpeg', woff2: 'font/woff2', txt: 'text/plain; charset=utf-8' };
const SAFE = { 'x-content-type-options': 'nosniff', 'referrer-policy': 'strict-origin-when-cross-origin' };

const valid = e => e.length <= 254 && /^[^\s@<>"',;:\\()[\]]+@[a-z0-9-]+(\.[a-z0-9-]+)*\.[a-z][a-z0-9-]+$/.test(e);
const read = req => new Promise((done, fail) => {
  let s = ''; req.setEncoding('utf8');
  req.on('data', d => { s += d; if (s.length > 2000) { fail(new Error('too long')); req.destroy(); } }).on('end', () => done(s)).on('error', fail);
});

export function createWaitlistServer(options = {}) {
  const ROOT = options.siteRoot ?? process.env.SITE_ROOT ?? '/public';
  const DATA = options.dataDir ?? process.env.DATA_DIR ?? '/app/data';
  const LIST = path.join(DATA, 'signups.txt'); // one per line: date, tab, address
  const perHour = options.perHour ?? PER_HOUR;
  const maxTriesKeys = options.maxTriesKeys ?? MAX_TRIES_KEYS;
  const windowMs = options.windowMs ?? HOUR_MS;

  const files = new Map();
  for (const f of fs.readdirSync(ROOT, { recursive: true, withFileTypes: true })) {
    if (!f.isFile()) continue;
    const full = path.join(f.parentPath, f.name), url = '/' + path.relative(ROOT, full), body = fs.readFileSync(full);
    const file = { body, type: TYPES[f.name.split('.').pop()] || 'application/octet-stream', tag: `"${createHash('sha256').update(body).digest('hex').slice(0, 20)}"` };
    files.set(url, file);
    if (url.endsWith('/index.html')) files.set(url.slice(0, -10), file);
  }

  const people = new Map(); // address -> date
  if (fs.existsSync(LIST)) for (const line of fs.readFileSync(LIST, 'utf8').split('\n')) { const [date, email] = line.split('\t'); if (email) people.set(email, date); }
  const row = (email, date) => `${date}\t${email}\n`;
  const add = email => {
    if (people.has(email)) return;
    const date = new Date().toISOString().slice(0, 10);
    fs.appendFileSync(LIST, row(email, date), { mode: 0o600 }); people.set(email, date);
  };
  const remove = email => {
    if (!people.has(email)) return;
    const rest = [...people].filter(([e]) => e !== email);
    fs.writeFileSync(LIST + '.new', rest.map(([e, d]) => row(e, d)).join(''), { mode: 0o600 });
    fs.renameSync(LIST + '.new', LIST); people.delete(email);
  };

  // Addresses of visitors are only counted in memory, for an hour. They are never written down.
  const tries = new Map(); // ip -> { n, resetAt }
  const sweepTimer = setInterval(() => {
    const now = Date.now();
    for (const [k, v] of tries) if (now >= v.resetAt) tries.delete(k);
  }, windowMs);
  sweepTimer.unref();

  const tooMany = req => {
    const now = Date.now();
    const who = String(req.headers['x-forwarded-for'] || req.socket.remoteAddress || 'unknown').split(',').pop().trim().slice(0, 128);
    let entry = tries.get(who);
    if (entry && now >= entry.resetAt) { tries.delete(who); entry = undefined; }
    if (!entry) {
      if (tries.size >= maxTriesKeys) {
        for (const [k, v] of tries) if (now >= v.resetAt) tries.delete(k);
        while (tries.size >= maxTriesKeys) {
          const oldest = tries.keys().next().value;
          if (oldest === undefined) break;
          tries.delete(oldest);
        }
      }
      entry = { n: 0, resetAt: now + windowMs };
      tries.set(who, entry);
    }
    entry.n += 1;
    return entry.n > perHour;
  };

  async function answer(req, res, action) {
    const json = (req.headers.accept || '').includes('application/json');
    const say = (code, text) => {
      res.writeHead(code, { ...SAFE, 'cache-control': 'no-store', 'content-type': json ? 'application/json' : TYPES.html });
      res.end(json ? JSON.stringify({ ok: code < 300, text }) : `<!DOCTYPE html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>LessPhone</title><link rel="stylesheet" href="/styles.css"><body class="policy"><main><h1>${text}</h1><p><a href="/">Back to LessPhone</a></p></main></body></html>`);
    };
    const form = new URLSearchParams(await read(req)), email = (form.get('email') || '').trim().toLowerCase();
    if (tooMany(req)) return say(429, 'Too many tries. Please come back in an hour.');
    if (!valid(email)) return say(400, 'That address doesn’t look right.');
    // The answer is the same whether or not an address was on the list, so nobody can look others up.
    if (action === '/leave') { remove(email); return say(200, 'That address is not on the list any more.'); }
    if (form.get('website')) return say(200, 'You’re on the list.'); // a field people don't see: only robots fill it in
    if (people.size >= MOST) return say(503, 'The list is full right now.');
    add(email); say(200, 'You’re on the list.');
  }

  const server = http.createServer((req, res) => {
    const url = req.url.split('?')[0];
    if (req.method === 'POST' && (url === '/signup' || url === '/leave')) {
      answer(req, res, url).catch(e => { console.error(url, e.code || e.message); if (!res.headersSent) { res.writeHead(500); res.end(); } });
      return;
    }
    if (req.method !== 'GET' && req.method !== 'HEAD') { res.writeHead(405, { allow: 'GET, HEAD' }); return res.end(); }
    const file = files.get(url);
    if (!file) {
      if (files.has(url + '/')) { res.writeHead(301, { location: url.replace(/^\/+/, '/') + '/' }); return res.end(); }
      res.writeHead(404, { ...SAFE, 'content-type': TYPES.txt }); return res.end('Not found');
    }
    const head = { ...SAFE, etag: file.tag, 'cache-control': 'no-cache' };
    // the proxy marks an etag when it compresses the file
    if ((req.headers['if-none-match'] || '').includes(file.tag.slice(1, -1))) { res.writeHead(304, head); return res.end(); }
    res.writeHead(200, { ...head, 'content-type': file.type, 'content-length': file.body.length });
    res.end(req.method === 'HEAD' ? undefined : file.body);
  });

  server.on('close', () => clearInterval(sweepTimer));
  server._tries = tries;
  server._people = people;
  server._dataDir = DATA;
  return server;
}

const isMain = process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isMain) {
  const PORT = +process.env.PORT || 8080;
  const server = createWaitlistServer();
  server.listen(PORT, () => {
    try { fs.accessSync(server._dataDir, fs.constants.W_OK); console.log(`ready on ${PORT}, ${server._people.size} on the list`); }
    catch { console.error(`ready on ${PORT}, but ${server._dataDir} cannot be written: sign-ups will fail`); }
  });
  process.on('SIGTERM', () => process.exit(0));
}

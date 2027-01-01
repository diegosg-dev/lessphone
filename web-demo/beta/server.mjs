import http from 'node:http'
import fs from 'node:fs'
import fsp from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const PORT = Number(process.env.PORT || 8080)
const PUBLIC_DIR = path.resolve(process.env.PUBLIC_DIR || path.join(__dirname, 'public'))
const DATA_DIR = path.resolve(process.env.DATA_DIR || '/data')
const DB_FILE = path.join(DATA_DIR, 'feedback.json')

const MIME = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.mjs': 'application/javascript; charset=utf-8',
  '.wasm': 'application/wasm',
  '.css': 'text/css; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.webp': 'image/webp',
  '.png': 'image/png',
  '.ttf': 'font/ttf',
  '.json': 'application/json; charset=utf-8',
}

async function ensureDataDir() {
  await fsp.mkdir(DATA_DIR, { recursive: true })
}

async function readFeedback() {
  try {
    const raw = await fsp.readFile(DB_FILE, 'utf8')
    const data = JSON.parse(raw)
    return Array.isArray(data) ? data : []
  } catch {
    return []
  }
}

let writeQueue = Promise.resolve()
function writeFeedback(list) {
  writeQueue = writeQueue.then(async () => {
    await ensureDataDir()
    const tmp = DB_FILE + '.tmp'
    await fsp.writeFile(tmp, JSON.stringify(list, null, 2), 'utf8')
    await fsp.rename(tmp, DB_FILE)
  })
  return writeQueue
}

function readBody(req, maxBytes = 65536) {
  return new Promise((resolve, reject) => {
    const chunks = []
    let total = 0
    req.on('data', chunk => {
      total += chunk.length
      if (total > maxBytes) {
        req.destroy()
        reject(new Error('Body too large'))
        return
      }
      chunks.push(chunk)
    })
    req.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')))
    req.on('error', reject)
  })
}

function sendJson(res, status, data) {
  const body = JSON.stringify(data)
  res.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
  })
  res.end(body)
}

function esc(s) {
  return String(s ?? '')
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
}

function renderFeedbackPage(items) {
  const cards = items.length
    ? items.map(item => {
        const entries = Object.entries(item.entries || {})
        const rows = entries.map(([topic, text]) =>
          `<div class="entry"><h3>${esc(topic)}</h3><p>${esc(text)}</p></div>`
        ).join('')
        const meta = [
          item.updatedAt ? new Date(item.updatedAt).toLocaleString('en-US', { dateStyle: 'medium', timeStyle: 'short' }) : '',
          item.engine ? `Engine: ${item.engine}` : '',
          item.screen ? `Screen: ${item.screen}` : '',
          item.submitted ? 'Submitted' : 'Auto-saved draft',
        ].filter(Boolean).join(' · ')
        return `<article class="card">
          <div class="head">
            <div>
              <h2>${esc(item.tester || 'Anonymous tester')}</h2>
              <div class="meta">${esc(meta)}</div>
            </div>
            <button class="del" data-del="${esc(item.id)}" title="Delete">Delete</button>
          </div>
          ${rows || '<p class="empty">No notes yet.</p>'}
          <details class="ua"><summary>Device info</summary><pre>${esc(item.userAgent || 'Unknown')}</pre></details>
        </article>`
      }).join('')
    : '<p class="empty">No feedback saved yet. Notes written on the design test page will appear here automatically.</p>'

  return `<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="robots" content="noindex,nofollow">
<title>LessPhone · Stored Feedback</title>
<style>
:root{color-scheme:light;--bg:#f5f5f7;--card:#fff;--ink:#111;--soft:#63666f;--line:#dedfe3}
*{box-sizing:border-box}
body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.5 -apple-system,BlinkMacSystemFont,system-ui,sans-serif;padding:28px 18px 60px}
main{max-width:760px;margin:auto}
header{display:flex;flex-wrap:wrap;gap:12px;align-items:center;justify-content:space-between;margin-bottom:24px}
h1{font-size:28px;margin:0}
.actions{display:flex;gap:8px}
a.btn,button{font:inherit;font-size:14px;font-weight:500;padding:8px 14px;border-radius:999px;border:1px solid var(--line);background:var(--card);color:var(--ink);text-decoration:none;cursor:pointer}
.card{background:var(--card);border:1px solid var(--line);border-radius:18px;padding:20px;margin-bottom:16px}
.head{display:flex;gap:12px;justify-content:space-between;align-items:flex-start;margin-bottom:14px;padding-bottom:12px;border-bottom:1px solid var(--line)}
.head h2{margin:0;font-size:20px}
.meta{color:var(--soft);font-size:13px;margin-top:2px}
.entry{margin:12px 0}
.entry h3{font-size:15px;margin:0 0 4px;color:var(--soft);font-weight:600}
.entry p{margin:0;white-space:pre-wrap}
.empty{color:var(--soft)}
.ua{margin-top:14px;font-size:13px;color:var(--soft)}
.ua pre{white-space:pre-wrap;overflow-wrap:anywhere;margin:6px 0 0;font-size:12px}
.del{color:#b42318;border-color:#f3c6c2}
</style>
</head>
<body>
<main>
  <header>
    <h1>LessPhone Feedback (${items.length})</h1>
    <div class="actions">
      <a class="btn" href="/">Back to test</a>
      <a class="btn" href="/api/feedback" download="lessphone-feedback.json">Download JSON</a>
    </div>
  </header>
  ${cards}
</main>
<script>
document.addEventListener('click', async e => {
  const id = e.target.dataset?.del
  if (!id || !confirm('Delete this feedback entry?')) return
  const r = await fetch('/api/feedback/' + encodeURIComponent(id), { method: 'DELETE' })
  if (r.ok) location.reload()
})
</script>
</body>
</html>`
}

async function serveStatic(req, res, urlPath) {
  const clean = urlPath === '/' ? '/index.html' : urlPath
  const rel = path.normalize(clean).replace(/^(\.\.(\/|\\|$))+/, '')
  const filePath = path.join(PUBLIC_DIR, rel)
  if (!filePath.startsWith(PUBLIC_DIR)) {
    res.writeHead(403)
    return res.end('Forbidden')
  }

  let target = filePath
  try {
    const st = await fsp.stat(target)
    if (st.isDirectory()) target = path.join(target, 'index.html')
  } catch {
    res.writeHead(404)
    return res.end('Not found')
  }

  const ext = path.extname(target).toLowerCase()
  const contentType = MIME[ext] || 'application/octet-stream'
  const acceptsGzip = (req.headers['accept-encoding'] || '').includes('gzip')
  const gzPath = target + '.gz'
  let useGz = false
  if (acceptsGzip) {
    try {
      await fsp.access(gzPath)
      useGz = true
    } catch {}
  }

  const sendPath = useGz ? gzPath : target
  const stat = await fsp.stat(sendPath)
  const headers = {
    'Content-Type': contentType,
    'Content-Length': stat.size,
    'Vary': 'Accept-Encoding',
    'Cache-Control': ext === '.html' ? 'no-cache' : 'public, max-age=3600',
  }
  if (useGz) headers['Content-Encoding'] = 'gzip'

  res.writeHead(200, headers)
  if (req.method === 'HEAD') return res.end()
  fs.createReadStream(sendPath).pipe(res)
}

const server = http.createServer(async (req, res) => {
  try {
    const url = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`)
    const p = url.pathname

    if (p === '/api/feedback' && req.method === 'GET') {
      const list = await readFeedback()
      return sendJson(res, 200, list)
    }

    if (p === '/api/feedback' && req.method === 'POST') {
      const raw = await readBody(req)
      const body = JSON.parse(raw || '{}')
      const id = String(body.id || '').trim().slice(0, 80)
      if (!id) return sendJson(res, 400, { error: 'Missing id' })

      const entries = {}
      if (body.entries && typeof body.entries === 'object') {
        for (const [k, v] of Object.entries(body.entries)) {
          const key = String(k).trim().slice(0, 120)
          const val = String(v ?? '').trim().slice(0, 8000)
          if (key && val) entries[key] = val
        }
      }

      const now = new Date().toISOString()
      const list = await readFeedback()
      const existingIndex = list.findIndex(x => x.id === id)
      const prev = existingIndex >= 0 ? list[existingIndex] : null
      const record = {
        id,
        tester: String(body.tester || prev?.tester || '').trim().slice(0, 120),
        createdAt: prev?.createdAt || now,
        updatedAt: now,
        userAgent: String(req.headers['user-agent'] || '').slice(0, 400),
        engine: String(body.engine || prev?.engine || '').slice(0, 40),
        screen: String(body.screen || prev?.screen || '').slice(0, 40),
        submitted: Boolean(body.submitted || prev?.submitted),
        entries,
      }

      if (existingIndex >= 0) list.splice(existingIndex, 1)
      list.unshift(record)
      await writeFeedback(list)
      return sendJson(res, 200, { ok: true, id, updatedAt: now, count: Object.keys(entries).length })
    }

    if (p.startsWith('/api/feedback/') && req.method === 'DELETE') {
      const id = decodeURIComponent(p.slice('/api/feedback/'.length))
      const list = await readFeedback()
      const next = list.filter(x => x.id !== id)
      await writeFeedback(next)
      return sendJson(res, 200, { ok: true })
    }

    if (p === '/feedback' && (req.method === 'GET' || req.method === 'HEAD')) {
      const list = await readFeedback()
      const html = renderFeedbackPage(list)
      res.writeHead(200, {
        'Content-Type': 'text/html; charset=utf-8',
        'Cache-Control': 'no-store',
      })
      return res.end(req.method === 'HEAD' ? undefined : html)
    }

    if (req.method === 'GET' || req.method === 'HEAD') {
      return await serveStatic(req, res, p)
    }

    res.writeHead(405)
    res.end('Method not allowed')
  } catch (err) {
    console.error(err)
    res.writeHead(500, { 'Content-Type': 'application/json; charset=utf-8' })
    res.end(JSON.stringify({ error: 'Internal server error' }))
  }
})

ensureDataDir().catch(() => {})
server.listen(PORT, '0.0.0.0', () => {
  console.log(`LessPhone beta server listening on :${PORT} (public=${PUBLIC_DIR}, data=${DATA_DIR})`)
})

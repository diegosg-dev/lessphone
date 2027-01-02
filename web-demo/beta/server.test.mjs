import test from 'node:test'
import assert from 'node:assert/strict'
import http from 'node:http'
import fsp from 'node:fs/promises'
import os from 'node:os'
import path from 'node:path'
import { createServer } from './server.mjs'

async function makeTempEnv() {
  const root = await fsp.mkdtemp(path.join(os.tmpdir(), 'lessphone-beta-test-'))
  const publicDir = path.join(root, 'public')
  const siblingSecretDir = path.join(root, 'public-secret')
  const dataDir = path.join(root, 'data')
  await fsp.mkdir(publicDir, { recursive: true })
  await fsp.mkdir(siblingSecretDir, { recursive: true })
  await fsp.mkdir(dataDir, { recursive: true })
  await fsp.writeFile(path.join(publicDir, 'index.html'), '<h1>LessPhone Beta</h1>', 'utf8')
  await fsp.writeFile(path.join(root, 'secret.txt'), 'TOP_SECRET', 'utf8')
  await fsp.writeFile(path.join(siblingSecretDir, 'leak.txt'), 'SIBLING_SECRET', 'utf8')
  await fsp.symlink(path.join(root, 'secret.txt'), path.join(publicDir, 'escape-link.txt'))
  return {
    root,
    publicDir,
    dataDir,
    cleanup: () => fsp.rm(root, { recursive: true, force: true }),
  }
}

async function startServer(options) {
  const server = createServer(options)
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  const { port } = server.address()
  return {
    server,
    port,
    close: () => new Promise(resolve => server.close(resolve)),
  }
}

function rawRequest(port, { method = 'GET', path: reqPath = '/', headers = {}, body } = {}) {
  return new Promise((resolve, reject) => {
    const req = http.request({ host: '127.0.0.1', port, method, path: reqPath, headers }, res => {
      const chunks = []
      res.on('data', chunk => chunks.push(chunk))
      res.on('end', () => {
        const text = Buffer.concat(chunks).toString('utf8')
        let json = null
        try { json = JSON.parse(text) } catch {}
        resolve({ status: res.statusCode, headers: res.headers, text, json })
      })
    })
    req.on('error', reject)
    if (body !== undefined) {
      req.write(typeof body === 'string' ? body : JSON.stringify(body))
    }
    req.end()
  })
}

function basicAuth(user, pass) {
  return 'Basic ' + Buffer.from(`${user}:${pass}`, 'utf8').toString('base64')
}

test('admin auth fails closed with 503 when FEEDBACK_ADMIN_TOKEN is unset', async () => {
  const env = await makeTempEnv()
  const { port, close } = await startServer({
    publicDir: env.publicDir,
    dataDir: env.dataDir,
    adminToken: '',
  })
  try {
    const rPage = await rawRequest(port, { path: '/feedback' })
    assert.equal(rPage.status, 503)

    const rHead = await rawRequest(port, { method: 'HEAD', path: '/feedback' })
    assert.equal(rHead.status, 503)

    const rApi = await rawRequest(port, { path: '/api/feedback' })
    assert.equal(rApi.status, 503)

    const rDel = await rawRequest(port, { method: 'DELETE', path: '/api/feedback/some-id' })
    assert.equal(rDel.status, 503)

    // Even with an Authorization header, fail closed when unconfigured
    const rBearer = await rawRequest(port, {
      path: '/api/feedback',
      headers: { Authorization: 'Bearer anything' },
    })
    assert.equal(rBearer.status, 503)

    // Tester POST still works while admin endpoints stay locked
    const rPost = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { tester: 'Alex', entries: { Home: 'Looks calm' } },
    })
    assert.equal(rPost.status, 201)
    assert.ok(rPost.json.id)
    assert.ok(rPost.json.editToken)
  } finally {
    await close()
    await env.cleanup()
  }
})

test('admin auth returns 401 on missing/wrong credentials and 200 on valid Bearer or Basic token', async () => {
  const env = await makeTempEnv()
  const token = 'super-secret-admin-token-123'
  const { port, close } = await startServer({
    publicDir: env.publicDir,
    dataDir: env.dataDir,
    adminToken: token,
  })
  try {
    // Missing auth
    for (const reqSpec of [
      { method: 'GET', path: '/feedback' },
      { method: 'GET', path: '/api/feedback' },
      { method: 'DELETE', path: '/api/feedback/abc' },
    ]) {
      const res = await rawRequest(port, reqSpec)
      assert.equal(res.status, 401)
      assert.match(String(res.headers['www-authenticate'] || ''), /^Basic /i)
    }

    // Wrong Bearer and wrong Basic credentials
    assert.equal(
      (await rawRequest(port, { path: '/api/feedback', headers: { Authorization: 'Bearer wrong' } })).status,
      401
    )
    assert.equal(
      (await rawRequest(port, { path: '/feedback', headers: { Authorization: basicAuth('admin', 'wrong') } })).status,
      401
    )
    assert.equal(
      (await rawRequest(port, { path: '/api/feedback', headers: { Authorization: 'Digest foo' } })).status,
      401
    )

    // Create one submission to read and delete
    const created = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { tester: 'Sam', entries: { Home: 'Easy to read' }, submitted: true },
    })
    assert.equal(created.status, 201)

    // Valid Bearer auth
    const listBearer = await rawRequest(port, {
      path: '/api/feedback',
      headers: { Authorization: `Bearer ${token}` },
    })
    assert.equal(listBearer.status, 200)
    assert.equal(listBearer.json.length, 1)
    assert.equal(listBearer.json[0].tester, 'Sam')
    assert.equal('editToken' in listBearer.json[0], false)
    assert.equal('editTokenHash' in listBearer.json[0], false)

    // Valid Basic auth on HTML viewer
    const pageBasic = await rawRequest(port, {
      path: '/feedback',
      headers: { Authorization: basicAuth('admin', token) },
    })
    assert.equal(pageBasic.status, 200)
    assert.match(pageBasic.text, /LessPhone Feedback \(1\)/)
    assert.match(pageBasic.text, /Sam/)

    // Valid Basic auth on DELETE
    const delRes = await rawRequest(port, {
      method: 'DELETE',
      path: '/api/feedback/' + encodeURIComponent(created.json.id),
      headers: { Authorization: basicAuth('admin', token) },
    })
    assert.equal(delRes.status, 200)

    // Second delete returns 404
    const delAgain = await rawRequest(port, {
      method: 'DELETE',
      path: '/api/feedback/' + encodeURIComponent(created.json.id),
      headers: { Authorization: `Bearer ${token}` },
    })
    assert.equal(delAgain.status, 404)
  } finally {
    await close()
    await env.cleanup()
  }
})

test('write-only submission enforces server-issued id + editToken and prevents overwrites', async () => {
  const env = await makeTempEnv()
  const token = 'admin-token'
  // Seed a legacy record without editTokenHash
  await fsp.writeFile(
    path.join(env.dataDir, 'feedback.json'),
    JSON.stringify([{ id: 'legacy-1', tester: 'OldTester', entries: { Home: 'Original' } }]),
    'utf8'
  )

  const { port, close } = await startServer({
    publicDir: env.publicDir,
    dataDir: env.dataDir,
    adminToken: token,
  })
  try {
    // Client cannot invent an arbitrary id
    const forged = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { id: 'client-chosen-id', editToken: 'fake', entries: { Home: 'Nope' } },
    })
    assert.equal(forged.status, 403)

    // Client cannot overwrite a legacy record without editTokenHash
    const legacyOverwrite = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { id: 'legacy-1', editToken: 'anything', entries: { Home: 'Hacked' } },
    })
    assert.equal(legacyOverwrite.status, 403)

    // Fresh submission receives server-issued id and editToken
    const created = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { tester: 'Pat', entries: { Home: 'First draft' }, engine: 'js' },
    })
    assert.equal(created.status, 201)
    assert.match(created.json.id, /^[0-9a-f-]{36}$/)
    assert.ok(created.json.editToken.length >= 24)

    // Missing editToken cannot overwrite
    const noToken = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { id: created.json.id, entries: { Home: 'Overwritten' } },
    })
    assert.equal(noToken.status, 403)

    // Wrong editToken cannot overwrite
    const badToken = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { id: created.json.id, editToken: 'wrong-token', entries: { Home: 'Overwritten' } },
    })
    assert.equal(badToken.status, 403)

    // Valid editToken updates existing record in place
    const updated = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: {
        id: created.json.id,
        editToken: created.json.editToken,
        entries: { Home: 'Updated note', Websites: 'Clear prompt' },
        submitted: true,
      },
    })
    assert.equal(updated.status, 200)
    assert.equal(updated.json.id, created.json.id)
    assert.equal(updated.json.count, 2)

    const list = await rawRequest(port, {
      path: '/api/feedback',
      headers: { Authorization: `Bearer ${token}` },
    })
    assert.equal(list.json.length, 2) // legacy-1 + Pat
    const pat = list.json.find(x => x.id === created.json.id)
    assert.equal(pat.tester, 'Pat')
    assert.equal(pat.entries.Home, 'Updated note')
    assert.equal(pat.submitted, true)
    const legacy = list.json.find(x => x.id === 'legacy-1')
    assert.equal(legacy.entries.Home, 'Original')
  } finally {
    await close()
    await env.cleanup()
  }
})

test('validates payload shape, bounds sizes, and enforces total entry cap', async () => {
  const env = await makeTempEnv()
  const token = 'admin-token'
  const { port, close } = await startServer({
    publicDir: env.publicDir,
    dataDir: env.dataDir,
    adminToken: token,
    maxEntries: 2,
    maxBodyBytes: 1024,
    maxEntryKeys: 3,
  })
  try {
    // Invalid JSON -> 400
    const badJson = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: '{not json',
    })
    assert.equal(badJson.status, 400)

    // Non-object JSON -> 400
    const arrBody = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: '[1,2,3]',
    })
    assert.equal(arrBody.status, 400)

    // Bad field types -> 400
    const badType = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { tester: 42, entries: { Home: 'ok' } },
    })
    assert.equal(badType.status, 400)

    // Too many entry keys -> 400
    const tooManyKeys = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { entries: { a: '1', b: '2', c: '3', d: '4' } },
    })
    assert.equal(tooManyKeys.status, 400)

    // Oversized body -> 413
    const tooBig = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ entries: { Home: 'x'.repeat(2000) } }),
    })
    assert.equal(tooBig.status, 413)

    // Prototype keys ignored, valid entries accepted up to maxEntries=2
    const first = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: '{"entries":{"__proto__":"bad","Home":"good"}}',
    })
    assert.equal(first.status, 201)
    assert.equal(first.json.count, 1)
    assert.equal(({}).polluted, undefined)

    const second = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { entries: { Home: 'second' } },
    })
    assert.equal(second.status, 201)

    // 3rd new entry hits cap -> 503
    const third = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { entries: { Home: 'third' } },
    })
    assert.equal(third.status, 503)

    // Updating an existing entry still succeeds at capacity
    const updateExisting = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { id: first.json.id, editToken: first.json.editToken, entries: { Home: 'updated' } },
    })
    assert.equal(updateExisting.status, 200)
  } finally {
    await close()
    await env.cleanup()
  }
})

test('enforces per-IP rate limiting and bounds the rate-limit map size', async () => {
  const env = await makeTempEnv()
  const { server, port, close } = await startServer({
    publicDir: env.publicDir,
    dataDir: env.dataDir,
    adminToken: 'admin-token',
    rateLimitMax: 2,
    rateLimitWindowMs: 60_000,
    rateLimitMaxKeys: 4,
  })
  try {
    // 2 requests from 10.0.0.1 succeed, 3rd returns 429 (even with spoofed leftmost X-Forwarded-For)
    for (let i = 0; i < 2; i++) {
      const r = await rawRequest(port, {
        method: 'POST',
        path: '/api/feedback',
        headers: {
          'Content-Type': 'application/json',
          'X-Forwarded-For': `spoof-${i}, 10.0.0.1`,
        },
        body: { entries: { Home: 'note ' + i } },
      })
      assert.equal(r.status, 201)
    }

    const blocked = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: {
        'Content-Type': 'application/json',
        'X-Forwarded-For': 'spoof-99, 10.0.0.1',
      },
      body: { entries: { Home: 'blocked' } },
    })
    assert.equal(blocked.status, 429)
    assert.ok(Number(blocked.headers['retry-after']) >= 1)

    // Flood with many distinct IPs; rateLimits map stays strictly bounded to rateLimitMaxKeys=4
    for (let i = 2; i <= 12; i++) {
      const r = await rawRequest(port, {
        method: 'POST',
        path: '/api/feedback',
        headers: {
          'Content-Type': 'application/json',
          'X-Forwarded-For': `10.0.0.${i}`,
        },
        body: { entries: { Home: 'from ' + i } },
      })
      assert.equal(r.status, 201)
      assert.ok(server._rateLimits.size <= 4, `Expected map size <= 4, got ${server._rateLimits.size}`)
    }
    assert.equal(server._rateLimits.size, 4)
  } finally {
    await close()
    await env.cleanup()
  }
})

test('blocks static file path traversal, sibling prefix escape, and symlink escape', async () => {
  const env = await makeTempEnv()
  const { port, close } = await startServer({
    publicDir: env.publicDir,
    dataDir: env.dataDir,
    adminToken: 'admin-token',
  })
  try {
    // Valid index
    const ok = await rawRequest(port, { path: '/' })
    assert.equal(ok.status, 200)
    assert.match(ok.text, /LessPhone Beta/)

    // Raw parent traversal
    const rawTrav = await rawRequest(port, { path: '/../secret.txt' })
    assert.equal(rawTrav.status, 403)
    assert.doesNotMatch(rawTrav.text, /TOP_SECRET/)

    // Percent-encoded traversal
    const encTrav = await rawRequest(port, { path: '/%2e%2e/secret.txt' })
    assert.equal(encTrav.status, 403)
    assert.doesNotMatch(encTrav.text, /TOP_SECRET/)

    // Sibling prefix directory (/public-secret vs /public)
    const sibling = await rawRequest(port, { path: '/../public-secret/leak.txt' })
    assert.equal(sibling.status, 403)
    assert.doesNotMatch(sibling.text, /SIBLING_SECRET/)

    const encSibling = await rawRequest(port, { path: '/..%2fpublic-secret%2fleak.txt' })
    assert.equal(encSibling.status, 403)
    assert.doesNotMatch(encSibling.text, /SIBLING_SECRET/)

    // Symlink inside public pointing outside public
    const sym = await rawRequest(port, { path: '/escape-link.txt' })
    assert.equal(sym.status, 403)
    assert.doesNotMatch(sym.text, /TOP_SECRET/)

    // Null byte and backslash
    const nullByte = await rawRequest(port, { path: '/index.html%00.txt' })
    assert.equal(nullByte.status, 403)

    const backslash = await rawRequest(port, { path: '/..%5csecret.txt' })
    assert.equal(backslash.status, 403)

    // Invalid percent-encoding
    const badUri = await rawRequest(port, { path: '/%E0%A4%A' })
    assert.equal(badUri.status, 400)
  } finally {
    await close()
    await env.cleanup()
  }
})

test('stores, preserves, updates, and validates appVersion and buildSha tags', async () => {
  const env = await makeTempEnv()
  const token = 'admin-token'
  const { port, close } = await startServer({
    publicDir: env.publicDir,
    dataDir: env.dataDir,
    adminToken: token,
  })
  try {
    // Reject non-string appVersion / buildSha
    const badVersion = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { appVersion: 123, entries: { Home: 'ok' } },
    })
    assert.equal(badVersion.status, 400)

    const badSha = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: { buildSha: { sha: 'abc' }, entries: { Home: 'ok' } },
    })
    assert.equal(badSha.status, 400)

    // Create with appVersion and buildSha
    const created = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: {
        tester: 'Jordan',
        entries: { Home: 'Clean home screen' },
        appVersion: '1.0.0-beta.2',
        buildSha: 'a1b2c3d',
      },
    })
    assert.equal(created.status, 201)

    // Verify stored in JSON API and rendered in HTML viewer
    const list1 = await rawRequest(port, {
      path: '/api/feedback',
      headers: { Authorization: `Bearer ${token}` },
    })
    assert.equal(list1.status, 200)
    assert.equal(list1.json[0].appVersion, '1.0.0-beta.2')
    assert.equal(list1.json[0].buildSha, 'a1b2c3d')

    const html1 = await rawRequest(port, {
      path: '/feedback',
      headers: { Authorization: basicAuth('admin', token) },
    })
    assert.equal(html1.status, 200)
    assert.match(html1.text, /Version: 1\.0\.0-beta\.2 \(a1b2c3d\)/)

    // Update without appVersion/buildSha preserves existing values
    const updated1 = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: {
        id: created.json.id,
        editToken: created.json.editToken,
        entries: { Home: 'Still clean', 'Short videos': 'Worked great' },
      },
    })
    assert.equal(updated1.status, 200)

    const list2 = await rawRequest(port, {
      path: '/api/feedback',
      headers: { Authorization: `Bearer ${token}` },
    })
    assert.equal(list2.json[0].appVersion, '1.0.0-beta.2')
    assert.equal(list2.json[0].buildSha, 'a1b2c3d')

    // Update with new appVersion/buildSha updates them
    const updated2 = await rawRequest(port, {
      method: 'POST',
      path: '/api/feedback',
      headers: { 'Content-Type': 'application/json' },
      body: {
        id: created.json.id,
        editToken: created.json.editToken,
        entries: { Home: 'Retested' },
        appVersion: '1.0.0-beta.3',
        buildSha: 'd4e5f6a',
      },
    })
    assert.equal(updated2.status, 200)

    const list3 = await rawRequest(port, {
      path: '/api/feedback',
      headers: { Authorization: `Bearer ${token}` },
    })
    assert.equal(list3.json[0].appVersion, '1.0.0-beta.3')
    assert.equal(list3.json[0].buildSha, 'd4e5f6a')
  } finally {
    await close()
    await env.cleanup()
  }
})

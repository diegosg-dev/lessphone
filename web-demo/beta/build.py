"""Package the hosted mobile design test with Safari-compatible JS fallback and feedback server."""
from pathlib import Path
import base64, gzip, json, re, shutil, subprocess

src = Path(__file__).resolve().parent
demo = src.parent
repo = demo.parent
out = demo / 'build/beta'
pub = out / 'public'
if out.exists():
    shutil.rmtree(out)
pub.mkdir(parents=True, exist_ok=True)

def read_gradle_property(path: Path, key: str) -> str:
    if not path.exists():
        return ''
    prefix = f'{key}='
    for line in path.read_text().splitlines():
        line = line.strip()
        if line.startswith(prefix):
            return line[len(prefix):].strip()
    return ''

def read_git_short_sha(cwd: Path) -> str:
    try:
        res = subprocess.run(
            ['git', 'rev-parse', '--short', 'HEAD'],
            cwd=cwd,
            capture_output=True,
            text=True,
            check=True,
            timeout=5,
        )
        return res.stdout.strip()
    except Exception:
        return ''

app_version = read_gradle_property(repo / 'gradle.properties', 'lessphone.versionName')
build_sha = read_git_short_sha(repo)

# 1. Start from page.html (NOT the 6 MB single-file lessphone-demo.html!) so assets are served cleanly over HTTP.
page = (demo / 'page.html').read_text()

def replace_once(text, marker, replacement):
    assert text.count(marker) == 1, f'Expected 1 occurrence of {marker!r}, found {text.count(marker)}'
    return text.replace(marker, replacement)

# Embed font CSS + font.js (so Safari never has to scrape CSSFontFaceRule or decode 6 MB inline HTML)
font_bytes = (demo.parent / 'app/src/main/res/font/figtree.ttf').read_bytes()
font_b64 = base64.b64encode(font_bytes).decode()
(pub / 'figtree.ttf').write_bytes(font_bytes)
(pub / 'font.js').write_text(f'globalThis.lessphoneFont = "{font_b64}";\n')
page = replace_once(page, '/*{{FONT_CSS}}*/', "@font-face{font-family:Figtree;font-weight:300 900;src:url('figtree.ttf') format('truetype')}")

page = replace_once(page, "if (e.key === 'Escape')", "if (e.key === 'Escape' && !document.getElementById('sheet').open)")
page = replace_once(page, 'initial-scale=1', 'initial-scale=1, viewport-fit=cover')
page = replace_once(page, '<title>LessPhone in the browser</title>', '''<title>LessPhone · Design test</title>
<meta name="robots" content="noindex,nofollow">
<meta name="theme-color" content="#000000">
<link rel="icon" href="favicon.svg">''')
page = replace_once(page, '</style>', (src / 'test.css').read_text() + '</style>')
page = replace_once(page, '<section id="panel">', (src / 'controls.html').read_text() + '<section id="panel">')
page = replace_once(page, '</section>\n</main>', '</section></dialog>\n</main>')
page = replace_once(page, '<!--{{FILES}}-->', '<script src="font.js"></script>')
build_meta = (
    f'globalThis.lessphoneVersion = {json.dumps(app_version)};\n'
    f'globalThis.lessphoneBuildSha = {json.dumps(build_sha)};\n'
)
page = replace_once(page, '// ---- The mouse', build_meta + (src / 'test.js').read_text() + '\n// ---- The mouse')
page = replace_once(page, 'if (first) step(0)', 'if (first) { step(0); ready() }')

# Replace the inline base64/DecompressionStream/fetch-monkeypatch loader with a clean HTTP loader
# that uses Kotlin/JS (no WasmGC) on Safari/iOS and any browser without WasmGC, and WasmJS elsewhere
# with automatic fallback to Kotlin/JS.
loader_start = '// ---- The app travels inside this page ----'
idx = page.index(loader_start)
tail_end = page.index('}\n</script>', idx)

clean_loader = '''// ---- Load the right build: Kotlin/JS for Safari & iOS, WasmJS (with JS fallback) elsewhere ----
const broken = e => { if (now && /layout state|out of range|RuntimeError|Exception/.test(String(e.message ?? e.reason))) $('broken').hidden = false }
addEventListener('error', broken); addEventListener('unhandledrejection', broken)
const fail = why => { fallback(); console.error(why); const w = $('wait'); if (w) w.textContent = 'The app could not start here. You can still review the screenshots.' }

const isWebKit = (() => {
  const ua = navigator.userAgent || ''
  const ios = /iPad|iPhone|iPod/.test(ua) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1)
  const safari = /Safari/.test(ua) && !/Chrome|Chromium|CriOS|FxiOS|Edg|OPR|Android/.test(ua)
  return ios || safari
})()

const hasWasmGC = (() => {
  try {
    if (typeof WebAssembly !== 'object' || typeof WebAssembly.validate !== 'function') return false
    // Minimal valid WasmGC module (struct type)
    return WebAssembly.validate(new Uint8Array([0,97,115,109,1,0,0,0,1,5,1,95,1,120,0]))
  } catch { return false }
})()

const loadBundle = (file, engine) => new Promise((resolve, reject) => {
  globalThis.lessphoneEngine = engine
  const s = document.createElement('script')
  s.src = file
  s.onload = resolve
  s.onerror = () => reject(new Error('Failed to load ' + file))
  document.body.append(s)
})

let triedFallback = false
const startJs = () => loadBundle('lessphone-js.js', 'js').catch(fail)

addEventListener('unhandledrejection', e => {
  if (!now) {
    if (!triedFallback && globalThis.lessphoneEngine === 'wasm') {
      triedFallback = true
      console.warn('WasmJS failed, falling back to Kotlin/JS:', e.reason)
      startJs()
    } else {
      fail(e.reason)
    }
  }
})

if (isWebKit || !hasWasmGC) {
  startJs()
} else {
  loadBundle('lessphone.js', 'wasm').catch(() => {
    if (!triedFallback) { triedFallback = true; startJs() }
  })
}
'''

page = page[:idx] + clean_loader + page[tail_end:]
page = page.replace("Click ", "Tap ").replace("one click", "one tap").replace("One click", "One tap")
(pub / 'index.html').write_text(page)

# 2. Copy compiled JS + WasmJS bundles and patch WebKit strict tail-call bug (CMP-10986 / WebKit #329421)
#    In skiko.mjs: (...t)=>(fn=loadedWasm._.name)(...t) -> (...t)=>{try{return(fn=loadedWasm._.name)(...t)}catch(e){throw e}}
tail_call_re = re.compile(r'\(\.\.\.([a-zA-Z_$][\w$]*)\)=>\(([a-zA-Z_$][\w$]*=[a-zA-Z_$][\w$]*\._\.[a-zA-Z_$][\w$]*)\)\(\.\.\.\1\)')

def patch_skiko_tail_calls(text: str) -> tuple[str, int]:
    return tail_call_re.subn(r'(...\1)=>{try{return(\2)(...\1)}catch(e){throw e}}', text)

js_dist = demo / 'build/dist/js/productionExecutable'
wasm_dist = demo / 'build/dist/wasmJs/productionExecutable'

for dist_dir, js_name in [(js_dist, 'lessphone-js.js'), (wasm_dist, 'lessphone.js')]:
    js_file = dist_dir / js_name
    if js_file.exists():
        raw = js_file.read_text()
        patched, count = patch_skiko_tail_calls(raw)
        print(f'{js_name}: patched {count} Skiko tail-call wrappers')
        (pub / js_name).write_text(patched)
    for wasm_file in dist_dir.glob('*.wasm'):
        if wasm_file.name == 'skiko.wasm':
            continue  # webpack references the hashed wasm file
        dst = pub / wasm_file.name
        if not dst.exists():
            shutil.copy2(wasm_file, dst)

# 3. Pre-compress large text/js/wasm assets with gzip -9 for fast mobile delivery
for p in list(pub.glob('*.js')) + list(pub.glob('*.wasm')) + [pub / 'figtree.ttf', pub / 'index.html']:
    gz = p.with_name(p.name + '.gz')
    gz.write_bytes(gzip.compress(p.read_bytes(), 9, mtime=0))

# 4. Copy website icons/screenshots and server files
for name in ['favicon.svg', 'screens']:
    path = demo.parent / 'website' / name
    if path.is_dir():
        shutil.copytree(path, pub / name, dirs_exist_ok=True)
    else:
        shutil.copy2(path, pub / name)

shutil.copy2(src / 'Dockerfile', out / 'Dockerfile')
shutil.copy2(src / 'server.mjs', out / 'server.mjs')
print(f'Built beta package in {out} (version={app_version or "unknown"}, sha={build_sha or "unknown"})')
for p in sorted(pub.iterdir()):
    if p.is_file():
        print(f'  {p.name:32s} {p.stat().st_size / 1e6:6.2f} MB')

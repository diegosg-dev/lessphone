import * as THREE from './vendor/three.module.min.js';

/* ---------- small helpers ---------- */
const $ = (s, r = document) => r.querySelector(s);
const clamp = (v, a = 0, b = 1) => Math.min(b, Math.max(a, v));
const lerp = (a, b, t) => a + (b - a) * t;
const span = (v, a, b) => clamp((v - a) / (b - a));
const smooth = t => t * t * (3 - 2 * t);
const inOut = t => t < .5 ? 4 * t ** 3 : 1 - (-2 * t + 2) ** 3 / 2;
const out = t => 1 - (1 - t) ** 3;
let seed = 7; const rnd = (a = 0, b = 1) => { seed = (seed * 16807) % 2147483647; return a + (b - a) * seed / 2147483647; };
const calm = matchMedia('(prefers-reduced-motion: reduce)');

/* ---------- the pause, for real ---------- */
{
  const ask = $('#ask'), open = $('.open', ask), bar = $('.bar', ask);
  let timer, n = 4;
  const end = () => { clearTimeout(timer); ask.classList.remove('run'); ask.close(); };
  $('#try').onclick = () => {
    $('#ask-sub').textContent = `Opened ${n} times today · 12 minutes left`;
    open.hidden = true; bar.hidden = false;
    ask.showModal(); $('.no', ask).focus(); void ask.offsetWidth; ask.classList.add('run');
    timer = setTimeout(() => { bar.hidden = true; open.hidden = false; }, 10000);
  };
  $('.no', ask).onclick = end;
  open.onclick = () => { n++; end(); };
  ask.oncancel = () => { clearTimeout(timer); ask.classList.remove('run'); };
}

const sections = [...document.querySelectorAll('main > section')];
sections.forEach(s => s.style.setProperty('--own', s.dataset.bg));

let renderer;
try { renderer = new THREE.WebGLRenderer({ canvas: $('#stage'), antialias: true, alpha: true, powerPreference: 'high-performance' }); }
catch { document.documentElement.classList.add('flat'); }
if (renderer) start().catch(e => { console.error(e); document.documentElement.classList.add('flat'); });

async function start() {
  const load = src => new Promise((ok, no) => { const i = new Image(); i.onload = () => ok(i); i.onerror = no; i.src = src; });
  const [home, timeUp, quiet, asked] = await Promise.all([
    ...['home', 'time-up', 'quiet', 'ask-limit'].map(n => load(`/screens/${n}.png`)),
    document.fonts.load('500 40px Figtree'), document.fonts.load('400 40px Figtree')]);
  const font = (w, px) => `${w} ${px}px Figtree, sans-serif`;

  renderer.toneMapping = THREE.NeutralToneMapping;
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.type = THREE.VSMShadowMap;
  const scene = new THREE.Scene();
  const camera = new THREE.PerspectiveCamera(26, 1, .1, 60);
  const DIST = 9.1; camera.position.z = DIST;

  /* ---------- studio: soft boxes for the metal and glass to reflect ---------- */
  {
    const room = new THREE.Scene();
    room.add(new THREE.Mesh(new THREE.SphereGeometry(20), new THREE.MeshBasicMaterial({ color: new THREE.Color(.34, .345, .36), side: THREE.BackSide })));
    const box = (w, h, x, y, z, i) => { const m = new THREE.Mesh(new THREE.PlaneGeometry(w, h), new THREE.MeshBasicMaterial({ color: new THREE.Color(i, i, i), side: THREE.DoubleSide })); m.position.set(x, y, z); m.lookAt(0, 0, 0); room.add(m); };
    box(5, 16, -11, 3, 5, 5); box(3, 14, 12, 2, 1, 4.5); box(14, 5, 0, 13, 3, 3.6); box(10, 2, 2, -12, 5, 1.2); box(6, 14, 7, 0, -12, .02); box(6, 14, -8, 0, -12, .8);
    const pm = new THREE.PMREMGenerator(renderer);
    scene.environment = pm.fromScene(room, .025).texture;
  }
  const sun = new THREE.DirectionalLight(0xffffff, 1.5);
  sun.position.set(-2.6, 4.2, 10); sun.castShadow = true;
  sun.shadow.mapSize.set(1024, 1024); sun.shadow.radius = 22; sun.shadow.blurSamples = 16; sun.shadow.bias = -.0005;
  Object.assign(sun.shadow.camera, { left: -7, right: 7, top: 5, bottom: -5, near: 2, far: 18 });
  scene.add(sun);
  const wall = new THREE.Mesh(new THREE.PlaneGeometry(30, 20), new THREE.ShadowMaterial({ opacity: .13 }));
  wall.position.z = -2.1; wall.receiveShadow = true; scene.add(wall);

  /* ---------- geometry ---------- */
  const rounded = (w, h, r) => {
    const s = new THREE.Shape(), x = -w / 2, y = -h / 2;
    s.moveTo(x + r, y); s.lineTo(x + w - r, y); s.absarc(x + w - r, y + r, r, -Math.PI / 2, 0);
    s.lineTo(x + w, y + h - r); s.absarc(x + w - r, y + h - r, r, 0, Math.PI / 2);
    s.lineTo(x + r, y + h); s.absarc(x + r, y + h - r, r, Math.PI / 2, Math.PI);
    s.lineTo(x, y + r); s.absarc(x + r, y + r, r, Math.PI, Math.PI * 1.5); return s;
  };
  const face = (w, h, r) => {
    const g = new THREE.ShapeGeometry(rounded(w, h, r), 20), p = g.attributes.position, u = g.attributes.uv;
    for (let i = 0; i < p.count; i++) u.setXY(i, p.getX(i) / w + .5, p.getY(i) / h + .5);
    return g;
  };
  const slab = (w, h, r, d, b, seg = 5) => {
    const g = new THREE.ExtrudeGeometry(rounded(w - 2 * b, h - 2 * b, r - b), { depth: d - 2 * b, bevelSize: b, bevelThickness: b, bevelSegments: seg, curveSegments: 14 });
    g.translate(0, 0, -(d - 2 * b) / 2); return g;
  };
  const sheet = (w, h) => { const c = document.createElement('canvas'); c.width = w; c.height = h; return c; };
  const tex = c => { const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.anisotropy = renderer.capabilities.getMaxAnisotropy(); return t; };
  const mesh = (g, m, x = 0, y = 0, z = 0, shadow = false) => { const o = new THREE.Mesh(g, m); o.position.set(x, y, z); o.castShadow = shadow; return o; };

  /* ---------- the phone ---------- */
  const W = 1.5, H = 3.12, D = .15, SW = 1.425, SH = SW * 2340 / 1080;
  const rig = new THREE.Group(), phone = new THREE.Group(); rig.add(phone); scene.add(rig);
  const metal = new THREE.MeshPhysicalMaterial({ color: 0xc9ccd2, metalness: 1, roughness: .24 });
  phone.add(mesh(slab(W, H, .205, D, .034, 8), metal, 0, 0, 0, true));
  phone.add(mesh(face(W - .03, H - .03, .19), new THREE.MeshPhysicalMaterial({ color: 0, roughness: .1 }), 0, 0, D / 2 + .001));
  const screenC = sheet(864, 1872), g2 = screenC.getContext('2d'), screenT = tex(screenC);
  phone.add(mesh(face(SW, SH, .165), new THREE.MeshPhysicalMaterial({ color: 0, roughness: .2, specularIntensity: .25, envMapIntensity: .3, emissive: 0xffffff, emissiveMap: screenT }), 0, 0, D / 2 + .003));
  phone.add(mesh(new THREE.CircleGeometry(.03, 32), new THREE.MeshPhysicalMaterial({ color: 0x050507, roughness: .05, clearcoat: 1 }), 0, SH / 2 - .085, D / 2 + .005));
  for (const [y, h] of [[.72, .42], [.24, .24]]) phone.add(mesh(slab(.03, h, .015, .05, .008), metal, W / 2 + .006, y, 0));
  {
    const back = new THREE.Group(); back.rotation.y = Math.PI; back.position.z = -D / 2 - .001; phone.add(back);
    back.add(mesh(face(W - .05, H - .05, .18), new THREE.MeshPhysicalMaterial({ color: 0xbfc3c9, roughness: .4, metalness: .25, clearcoat: .5, clearcoatRoughness: .35 })));
    const ring = new THREE.CylinderGeometry(.158, .163, .055, 64).rotateX(Math.PI / 2), lens = new THREE.CircleGeometry(.139, 64), eye = new THREE.CircleGeometry(.06, 48);
    const glass = new THREE.MeshPhysicalMaterial({ color: 0x08090b, roughness: .12, envMapIntensity: .3 }), iris = new THREE.MeshPhysicalMaterial({ color: 0x14182a, roughness: .05, envMapIntensity: .5, metalness: .6 });
    for (const y of [1.2, .81, .42]) back.add(mesh(ring, metal, -.46, y, .02, true), mesh(lens, glass, -.46, y, .0485), mesh(eye, iris, -.46, y, .0495));
    back.add(mesh(new THREE.CircleGeometry(.04, 32), new THREE.MeshStandardMaterial({ color: 0xfff6e2, roughness: .5 }), -.2, 1.2, .002));
  }

  /* ---------- what the phone shows ---------- */
  const X = g2; X.scale(.8, .8); // draw in the app's own 1080 x 2340
  const names = ['Calendar', 'WhatsApp', 'Slack', 'Uber', 'Spotify', 'Health', 'Files', 'Telegram'];
  const labels = ['Clips', 'Chat', 'Snap', 'Mail', 'Shop', 'Beat', 'News', 'Date', 'Play', 'Maps', 'Bids', 'Live', 'Feed', 'Food', 'Pics', 'Gems', 'Talk', 'Cash', 'Find', 'Deal'];
  const COL = i => 540 + (i - 1.5) * 246, ROW = r => 520 + r * 292;
  const text = (s, x, y, f, color, align = 'left') => { X.font = f; X.fillStyle = color; X.textAlign = align; X.fillText(s, x, y); };
  function drawHome(noise, words) {
    const now = new Date(), two = n => String(n).padStart(2, '0');
    if (noise > 0) {
      X.globalAlpha = noise; X.fillStyle = '#1b35f5'; X.fillRect(0, 0, 1080, 2340);
      text(`${now.getHours()}:${two(now.getMinutes())}`, 540, 300, font(500, 170), '#fff', 'center');
      labels.forEach((l, i) => text(l, COL(i % 4), ROW(Math.floor(i / 4)) + 136, font(500, 33), '#fff', 'center'));
    }
    const a = span(words, 0, .35); X.globalAlpha = a;
    X.letterSpacing = '-4px';
    text(two(now.getHours()), 92, 310, font(500, 252), '#fff'); text(two(now.getMinutes()), 92, 528, font(400, 252), '#fff'); X.letterSpacing = '0px';
    X.fillStyle = '#4a4a4d'; X.fillRect(436, 142, 3, 378);
    text(now.toLocaleDateString('en', { weekday: 'long' }), 505, 240, font(400, 66), '#fff');
    text(`${now.getDate()} ${now.toLocaleDateString('en', { month: 'long' })}`, 505, 318, font(400, 54), '#8c8c90');
    X.drawImage(home, 490, 400, 520, 80, 490, 400, 520, 80);
    names.forEach((n, i) => { const t = out(span(words, .12 + i * .07, .42 + i * .07)); X.globalAlpha = t; text(n, 74 - (1 - t) * 60, 788 + i * 171, font(400, 66), '#fff'); });
    X.globalAlpha = span(words, .7, 1); X.drawImage(home, 0, 2150, 1080, 190, 0, 2150, 1080, 190);
    X.globalAlpha = 1;
  }
  function drawWait(p) { // the app's pause: a bar that closes in on its middle
    X.fillStyle = '#19191b'; X.beginPath(); X.roundRect(60, 702, 960, 937, 104); X.fill();
    text('Instagram', 540, 890, font(400, 96), '#fff', 'center');
    text('Opened 4 times today · 12 minutes left', 540, 975, font(400, 45), '#8c8c90', 'center');
    X.fillStyle = '#343437'; X.beginPath(); X.roundRect(132, 1190, 816, 16, 8); X.fill();
    const w = 816 * (1 - p); if (w > 16) { X.fillStyle = '#fff'; X.beginPath(); X.roundRect(540 - w / 2, 1190, w, 16, 8); X.fill(); }
    X.beginPath(); X.roundRect(132, 1417, 816, 156, 78); X.fillStyle = '#fff'; X.fill();
    text('Not now', 540, 1512, font(500, 47), '#000', 'center');
  }
  let shown = '';
  function draw(s) {
    const key = Object.values(s).map(v => v.toFixed(3)).join() + new Date().getMinutes();
    if (key === shown) return; shown = key;
    X.globalAlpha = 1; X.fillStyle = '#000'; X.fillRect(0, 0, 1080, 2340);
    if (s.home > 0) { drawHome(s.noise, s.words); }
    const over = (img, a) => { if (a <= 0) return; X.globalAlpha = a; X.fillStyle = '#000'; X.fillRect(0, 0, 1080, 2340); X.drawImage(img, 0, 0); X.globalAlpha = 1; };
    over(timeUp, s.timeUp); over(quiet, s.quiet); over(asked, s.ask);
    if (s.ask > 0 && s.wait < 1) { X.globalAlpha = s.ask; drawWait(s.wait); X.globalAlpha = 1; }
    screenT.needsUpdate = true;
  }

  /* ---------- icons: the only things here made to be tapped ---------- */
  const glyphs = [
    g => { g.beginPath(); g.moveTo(-22, -32); g.lineTo(34, 0); g.lineTo(-22, 32); g.closePath(); g.fill(); g.stroke(); },
    g => { g.beginPath(); g.roundRect(-40, -34, 80, 56, 26); g.fill(); g.beginPath(); g.moveTo(-22, 14); g.lineTo(-28, 40); g.lineTo(4, 18); g.fill(); },
    g => { g.beginPath(); g.moveTo(-44, 32); g.lineTo(-14, -14); g.lineTo(8, 16); g.lineTo(20, 0); g.lineTo(44, 32); g.closePath(); g.fill(); g.stroke(); g.beginPath(); g.arc(22, -30, 10, 0, 7); g.fill(); },
    g => { g.beginPath(); g.roundRect(-42, -30, 84, 60, 10); g.stroke(); g.beginPath(); g.moveTo(-38, -24); g.lineTo(0, 8); g.lineTo(38, -24); g.stroke(); },
    g => { g.beginPath(); g.roundRect(-34, -16, 68, 54, 8); g.fill(); g.beginPath(); g.arc(0, -16, 18, Math.PI, 0); g.stroke(); },
    g => { g.beginPath(); g.moveTo(-14, 26); g.lineTo(-14, -34); g.lineTo(30, -42); g.lineTo(30, 18); g.stroke(); g.beginPath(); g.arc(-25, 27, 13, 0, 7); g.arc(19, 19, 13, 0, 7); g.fill(); },
    g => { for (const [y, w] of [[-26, 72], [0, 72], [26, 42]]) { g.beginPath(); g.moveTo(-36, y); g.lineTo(-36 + w, y); g.stroke(); } },
    g => { g.beginPath(); g.moveTo(0, 38); g.bezierCurveTo(-70, -6, -34, -56, 0, -20); g.bezierCurveTo(34, -56, 70, -6, 0, 38); g.fill(); },
    g => { g.beginPath(); g.moveTo(8, -46); g.lineTo(-26, 8); g.lineTo(-2, 8); g.lineTo(-8, 46); g.lineTo(28, -10); g.lineTo(4, -10); g.closePath(); g.fill(); },
    g => { g.beginPath(); g.arc(0, -10, 28, Math.PI * .85, Math.PI * .15); g.lineTo(0, 44); g.closePath(); g.fill(); g.globalCompositeOperation = 'destination-out'; g.beginPath(); g.arc(0, -10, 10, 0, 7); g.fill(); },
  ].map(fn => { const c = sheet(192, 192), g = c.getContext('2d'); g.translate(96, 96); g.scale(1.12, 1.12); g.fillStyle = g.strokeStyle = '#fff'; g.lineWidth = 8; g.lineCap = g.lineJoin = 'round'; fn(g); return new THREE.MeshBasicMaterial({ map: tex(c), transparent: true, depthWrite: false }); });
  const hues = [0xff2d2d, 0x12c95b, 0xf0329a, 0x00a9ff, 0xff7a00, 0x7b3dff, 0x14161c, 0xff3d6e, 0xffb800, 0x00b3a6];
  const paint = hues.map(c => new THREE.MeshPhysicalMaterial({ color: c, roughness: .5, envMapIntensity: .3 }));
  const tileG = slab(.262, .262, .076, .06, .012), glyphG = new THREE.PlaneGeometry(.215, .215);
  const dotG = new THREE.CylinderGeometry(.047, .047, .03, 32).rotateX(Math.PI / 2), numG = new THREE.CircleGeometry(.046, 32);
  const red = new THREE.MeshPhysicalMaterial({ color: 0xff1f2d, roughness: .5, envMapIntensity: .3 });
  const count = n => { const c = sheet(96, 96), g = c.getContext('2d'); g.fillStyle = '#fff'; g.font = font(700, n > 9 ? 52 : 62); g.textAlign = 'center'; g.fillText(n, 48, n > 9 ? 66 : 70); return new THREE.MeshBasicMaterial({ map: tex(c), transparent: true, depthWrite: false }); };
  const PX = SW / 1080, tiles = [], cloud = new THREE.Group(); phone.add(cloud);
  for (let i = 0; i < 24; i++) {
    const t = new THREE.Group(), k = (i * 7 + Math.floor(i / 4) * 3) % 10, r = Math.floor(i / 4);
    t.add(mesh(tileG, paint[k], 0, 0, 0, true), mesh(glyphG, glyphs[k], 0, 0, .031));
    if ([0, 1, 5, 7, 10, 14, 16, 21].includes(i)) t.add(mesh(dotG, red, .1, .1, .03), mesh(numG, count([3, 12, 1, 27, 5, 9, 2, 48][[0, 1, 5, 7, 10, 14, 16, 21].indexOf(i)]), .1, .1, .0465));
    const x = (COL(i % 4) - 540) * PX, y = (1170 - (r === 5 ? 2090 : ROW(r))) * PX;
    const loose = [0, 3, 7, 8, 12, 15, 18, 21].includes(i) ? rnd(.75, 1) : rnd(0, .1);
    Object.assign(t.userData, { x, y, loose, dx: x < 0 ? -rnd(.2, .42) : rnd(.3, .8), dy: rnd(-.3, .2), dz: rnd(.6, 1.9), r: [rnd(-.7, .7), rnd(-.8, .8), rnd(-.5, .5)], s: [rnd(-5, 5), rnd(-5, 5), rnd(-4, 4)], wait: rnd(0, .38) + (5 - r) * .035, ph: rnd(0, 6.28), vx: rnd(-1.4, 1.4) });
    tiles.push(t); cloud.add(t);
  }
  function setTiles(p, time) {
    cloud.visible = p < 1; if (p >= 1) return;
    for (const t of tiles) {
      const u = t.userData, f = span(p, u.wait, u.wait + .56), b = Math.sin(time * .8 + u.ph) * .035 * u.loose, l = u.loose;
      t.position.set(u.x + u.dx * l * (u.dx < 0 ? tight : 1) + u.vx * f, u.y + u.dy * l + b + 1.1 * f - 8.5 * f * f, D / 2 + .035 + u.dz * l + (.5 + u.dz * .6) * out(f));
      t.rotation.set(u.r[0] * l + u.s[0] * f + b, u.r[1] * l + u.s[1] * f + b * 2, u.r[2] * l + u.s[2] * f);
    }
  }

  /* ---------- the feed: one ribbon through the phone ---------- */
  const scenes = [
    (g) => { sky(g, '#ff8a3d', '#ff3f7f'); disc(g, 300, 480, 150, '#ffe08a'); g.fillStyle = '#7b1f6a'; g.fillRect(0, 640, 600, 660); for (let i = 0; i < 9; i++) { g.fillStyle = '#ffb36b'; g.globalAlpha = .8 - i * .07; g.beginPath(); g.roundRect(300 - 140 + i * 11 + (i % 2) * 22, 668 + i * 44, 280 - i * 24, 11, 6); g.fill(); } g.globalAlpha = 1; },
    (g) => { sky(g, '#c5f03a', '#7fd61c'); disc(g, 300, 600, 235, '#fff'); disc(g, 300, 600, 180, '#eef0ea'); disc(g, 250, 560, 78, '#ff5b2e'); disc(g, 360, 630, 88, '#ffc531'); disc(g, 360, 630, 38, '#ff9d1c'); disc(g, 270, 690, 50, '#1d9e4b'); disc(g, 330, 520, 34, '#ff2f55'); },
    (g) => { sky(g, '#1b1464', '#3a1fd1'); for (let i = 0; i < 8; i++) { const h = [420, 620, 350, 720, 520, 640, 380, 560][i]; g.fillStyle = i % 2 ? '#0d0b38' : '#150f52'; g.fillRect(i * 78, 1300 - h, 74, h); g.fillStyle = '#ffd84a'; for (let y = 0; y < h - 60; y += 46) for (let x = 0; x < 3; x++) if ((i * 5 + y + x * 7) % 3) g.fillRect(i * 78 + 12 + x * 20, 1330 - h + y, 10, 18); } disc(g, 440, 260, 70, '#fff3c9'); },
    (g) => { sky(g, '#ffb8d9', '#ff77b7'); g.fillStyle = '#26202b'; g.beginPath(); g.moveTo(130, 600); g.lineTo(150, 370); g.lineTo(265, 470); g.lineTo(335, 470); g.lineTo(450, 370); g.lineTo(470, 600); g.bezierCurveTo(490, 850, 110, 850, 130, 600); g.fill(); g.beginPath(); g.ellipse(300, 1200, 270, 460, 0, 0, 7); g.fill(); for (const x of [222, 378]) { disc(g, x, 610, 44, '#d7ff3e'); g.fillStyle = '#000'; g.beginPath(); g.ellipse(x, 610, 12, 36, 0, 0, 7); g.fill(); } g.fillStyle = '#ff77b7'; g.beginPath(); g.moveTo(280, 690); g.lineTo(320, 690); g.lineTo(300, 714); g.fill(); },
    (g) => { sky(g, '#38d6ff', '#0a86ff'); g.fillStyle = '#fff'; for (const [x, y] of [[120, 260], [400, 380]]) { g.beginPath(); g.roundRect(x - 90, y, 220, 60, 30); g.fill(); disc(g, x, y, 58, '#fff'); disc(g, x + 64, y + 6, 42, '#fff'); } g.fillStyle = '#0b3f9e'; g.beginPath(); g.moveTo(0, 1000); g.lineTo(230, 560); g.lineTo(380, 840); g.lineTo(460, 720); g.lineTo(600, 1000); g.lineTo(600, 1300); g.lineTo(0, 1300); g.fill(); g.fillStyle = '#fff'; g.beginPath(); g.moveTo(230, 560); g.lineTo(296, 684); g.lineTo(240, 660); g.lineTo(200, 700); g.lineTo(170, 676); g.fill(); g.fillStyle = '#0a2a6e'; g.fillRect(0, 1000, 600, 300); },
    (g) => { sky(g, '#ffe14a', '#ffb300'); for (let i = 0; i < 6; i++) { g.strokeStyle = ['#ff2d2d', '#ff7a1a', '#fff', '#19b7ff', '#6a32ff', '#1a1a1a'][i]; g.lineWidth = 46; g.beginPath(); g.arc(300, 860, 420 - i * 58, Math.PI, 0); g.stroke(); } g.fillStyle = '#1a1a1a'; g.fillRect(0, 860, 600, 440); },
  ];
  function sky(g, a, b) { const l = g.createLinearGradient(0, 0, 0, 1300); l.addColorStop(0, a); l.addColorStop(1, b); g.fillStyle = l; g.fillRect(0, 0, 600, 1300); }
  function disc(g, x, y, r, c) { g.fillStyle = c; g.beginPath(); g.arc(x, y, r, 0, 7); g.fill(); }
  const captions = [['@goldenhour', 'wait for it'], ['@quickbites', 'part 14 of 90'], ['@citylights', 'you won’t believe the end'], ['@catsdaily', 'one more, promise'], ['@peakviews', 'POV: you had plans today'], ['@loopz', 'watch until it loops']];
  const clips = scenes.map((fn, i) => {
    const c = sheet(600, 1300), g = c.getContext('2d'); g.beginPath(); g.roundRect(0, 0, 600, 1300, 68); g.clip(); fn(g);
    const l = g.createLinearGradient(0, 900, 0, 1300); l.addColorStop(0, '#0000'); l.addColorStop(1, '#0009'); g.fillStyle = l; g.fillRect(0, 900, 600, 400);
    g.fillStyle = '#fff'; g.font = font(600, 32); g.fillText(captions[i][0], 36, 1180); g.font = font(400, 30); g.fillText(captions[i][1], 36, 1226);
    g.save(); g.translate(540, 800); g.scale(.62, .62); g.beginPath(); g.moveTo(0, 38); g.bezierCurveTo(-70, -6, -34, -56, 0, -20); g.bezierCurveTo(34, -56, 70, -6, 0, 38); g.fill(); g.restore();
    g.beginPath(); g.roundRect(514, 884, 52, 40, 18); g.fill(); g.beginPath(); g.moveTo(518, 1010); g.lineTo(566, 988); g.lineTo(546, 1034); g.lineTo(538, 1016); g.fill();
    g.font = font(600, 22); g.textAlign = 'center';['1.2M', '48K', '91K'].forEach((s, j) => g.fillText(s, 540, 856 + j * 103)); 
    return tex(c);
  });
  const CH = SH + .07, SEG = 28, R = 3.1, FLAT = SH / 2 - .1, strip = new THREE.Group(); phone.add(strip);
  const cards = [-2, -1, 0, 1, 2].map(k => {
    const m = new THREE.Mesh(new THREE.PlaneGeometry(SW, SH, 1, SEG), new THREE.MeshBasicMaterial({ transparent: true, side: THREE.DoubleSide, toneMapped: false }));
    m.castShadow = true; m.userData.k = k; m.frustumCulled = false; strip.add(m); return m;
  });
  function setFeed(enter, s, time) {
    const cut = inOut(span(s, .56, .82)); strip.visible = enter > .02 && cut < 1; if (!strip.visible) return;
    const run = 11 * out(span(s, -.12, .54)) + (calm.matches ? 0 : (time * .12 % 6) * 0), roll = run - (1 - inOut(enter)) * 3.2, base = Math.round(roll), part = roll - base;
    for (const m of cards) {
      const k = m.userData.k, n = base - k, c = (k + part) * CH, p = m.geometry.attributes.position;
      const side = Math.sign(k), fly = side * cut * 5.5;
      for (let j = 0; j <= SEG; j++) {
        let y = c + SH / 2 - j / SEG * SH, z = 0, a = Math.abs(y) - FLAT;
        if (a > 0) { const th = Math.min(a / R, 2); y = Math.sign(y) * (FLAT + R * Math.sin(th)); z = -R * (1 - Math.cos(th)); }
        p.setY(j * 2, y + fly); p.setY(j * 2 + 1, y + fly); p.setZ(j * 2, z + cut * .6 * Math.abs(side)); p.setZ(j * 2 + 1, z + cut * .6 * Math.abs(side));
      }
      p.needsUpdate = true;
      m.visible = n <= 11 + 2 && !(enter < 1 && n < -4);
      const t = clips[((n % 6) + 6) % 6]; if (m.material.map !== t) { m.material.map = t; m.material.needsUpdate = true; }
      m.material.opacity = k ? 1 : 1 - span(cut, 0, .35); m.castShadow = cut < .25;
    }
    strip.position.z = D / 2 + .012;
  }

  /* ---------- notifications ---------- */
  const said = [['Shop', 'Your basket misses you', 4], ['Clips', 'New video: 9 facts about ducks', 0], ['Pics', 'luca_ and 14 others liked this', 2], ['Mail', '−20 % ends tonight', 3], ['Bids', 'Someone outbid you', 8], ['News', 'You won’t want to miss this', 6], ['Beat', 'Your weekly mix is ready', 5], ['Date', 'You have a new admirer', 7], ['Maps', 'Rate your visit to Car Park B', 9], ['Chat', 'Football group: 63 messages', 1], ['Clips', 'Trending near you', 0], ['Shop', 'Order again?', 4]];
  const NW = 1.24, NH = .27, noteG = slab(NW, NH, .085, .034, .01), noteF = face(NW, NH, .085), white = new THREE.MeshPhysicalMaterial({ color: 0xffffff, roughness: .45 }), black = new THREE.MeshPhysicalMaterial({ color: 0x0b0b0c, roughness: .3, clearcoat: .6 });
  const css = c => '#' + c.toString(16).padStart(6, '0');
  const label = (a, b, dot, dark) => { const c = sheet(992, 216), g = c.getContext('2d'); g.fillStyle = css(dot); g.beginPath(); g.roundRect(40, 50, 116, 116, 34); g.fill(); g.fillStyle = dark ? '#fff' : '#0a0a0b'; g.font = font(600, 50); g.fillText(a, 192, 96); g.fillStyle = dark ? '#b9babf' : '#5c5e64'; g.font = font(400, 47); g.fillText(b, 192, 157); return new THREE.MeshBasicMaterial({ map: tex(c), transparent: true, depthWrite: false, toneMapped: false }); };
  const desk = new THREE.Group(); phone.add(desk);
  const spots = [[-1.3, 1.08, .8], [1.3, 1.3, .5], [-1.5, .42, .35], [1.45, .75, 1.2], [.15, .8, 1.5], [-1.35, -.3, 1.3], [1.5, -.1, .4], [.35, -.55, 1.5], [-1.3, -1.15, .5], [1.35, -.95, 1.1], [-.3, -1.75, .9], [1.1, -1.7, .35]];
  const notes = said.map(([a, b, c], i) => {
    const n = new THREE.Group(); n.add(mesh(noteG, white, 0, 0, 0, true), mesh(noteF, label(a, b, hues[c]), 0, 0, .0185));
    const [x, y, z] = spots[i]; n.userData = { x, y, z, i, at: rnd(0, .16), sx: x * 3.4 + rnd(-1, 1), sy: y * 2 + rnd(-1, 1), rx: rnd(-.25, .25), ry: rnd(-.3, .3), rz: rnd(-.16, .16) }; desk.add(n); return n;
  });
  const call = new THREE.Group(); call.add(mesh(noteG, black, 0, 0, 0, true), mesh(noteF, label('Mum', 'Incoming call', 0x12c95b, true), 0, 0, .0185)); desk.add(call);
  function setNotes(enter, s, leave, time) {
    desk.visible = enter > .3 && leave < 1; if (!desk.visible) return;
    const e = (enter - .3) / .7 * .5 + s * .9; // arrive while the phone turns
    for (const n of notes) {
      const u = n.userData, a = out(span(e, u.at, u.at + .42)), g = inOut(span(s, .46 + u.i * .012, .72 + u.i * .012)), j = 11 - u.i, bob = Math.sin(time * .7 + u.i) * .03 * (1 - g);
      n.position.set(lerp(lerp(u.sx, u.x, a), 0, g), lerp(lerp(u.sy, u.y, a) + bob, .53 - j * .006, g), lerp(lerp(5.5, u.z, a), D / 2 + .03 + (11 - j) * .044, g) + Math.sin(g * Math.PI) * .35);
      n.rotation.set(lerp(u.rx, 0, g), lerp(u.ry, 0, g), lerp(u.rz * (1 + 3 * (1 - a)), 0, g));
      n.scale.setScalar(Math.max(.001, 1 - inOut(leave)));
    }
    const c = out(span(s, .16, .42));
    call.position.set(lerp(2.6, 0, c), lerp(2.2, 1.32, c), lerp(5, D / 2 + .05, c)); call.rotation.set(0, lerp(-.6, 0, c), lerp(.5, 0, c));
    call.visible = c > 0; call.scale.setScalar(Math.max(.001, 1 - inOut(leave)));
  }

  /* ---------- where the phone stands: x and y in half screens ---------- */
  const wide = [
    { x: .47, y: -.1, s: 1.2, rx: -.32, ry: -.56, rz: .13 },
    { x: .47, y: -.02, s: 1.1, rx: 0, ry: -.3, rz: 0 },
    { x: .03, y: 0, s: .74, rx: .06, ry: .62, rz: -.05 },
    { x: -.47, y: -.02, s: .92, rx: -.2, ry: .5, rz: -.06 },
    { x: .5, y: -.06, s: 1.36, rx: 0, ry: -.2, rz: 0 },
    { x: .5, y: -.02, s: 1.02, rx: -.42, ry: Math.PI - .42, rz: -.3 },
  ];
  const tall = [
    { x: .1, y: -.55, s: .74, rx: -.4, ry: -.42, rz: .16 },
    { x: 0, y: -.42, s: .74, rx: 0, ry: -.22, rz: 0 },
    { x: 0, y: -.46, s: .5, rx: .04, ry: .5, rz: -.04 },
    { x: 0, y: -.4, s: .56, rx: -.16, ry: .34, rz: -.04 },
    { x: 0, y: -.5, s: .84, rx: 0, ry: -.14, rz: 0 },
    { x: .32, y: -.86, s: .6, rx: -.42, ry: Math.PI - .4, rz: -.35 },
  ];
  const pose = (T, key) => { const set = innerWidth <= 820 ? tall : wide, i = Math.min(4, Math.floor(T)), f = T - i; return lerp(set[i][key], set[i + 1][key], inOut(f)); };

  let tight = 1, fit = 1, ratio = 2, slow = 0, halfW = 1, halfH = 1, marks = [], VH = 1;
  function size() {
    const c = $('#stage'), w = c.clientWidth, h = c.clientHeight; VH = innerHeight;
    renderer.setPixelRatio(Math.min(devicePixelRatio, ratio, w <= 820 ? 2 : 1.75)); renderer.setSize(w, h, false);
    camera.aspect = w / h; camera.updateProjectionMatrix();
    halfH = Math.tan(camera.fov * Math.PI / 360) * DIST; halfW = halfH * camera.aspect;
    fit = innerWidth <= 820 ? 1 : clamp(camera.aspect / 1.6, .62, 1); tight = innerWidth <= 820 ? 1 : clamp((innerWidth - 700) / 740, .1, 1);
    marks = sections.map(s => ({ top: s.offsetTop, stay: Math.max(1, s.offsetHeight - VH) })); dirty = true;
  }
  const grounds = sections.map(s => new THREE.Color(s.dataset.bg).convertLinearToSRGB()), ground = new THREE.Color();
  const root = document.documentElement, pins = sections.map(s => $('.pin', s));

  let y = scrollY, dirty = true, mx = 0, my = 0, tx = 0, ty = 0, last = 0;
  addEventListener('resize', size); new ResizeObserver(size).observe(document.body);
  addEventListener('pointermove', e => { if (e.pointerType === 'mouse') { tx = e.clientX / innerWidth - .5; ty = e.clientY / innerHeight - .5; } }, { passive: true });
  size();

  function frame(ms) {
    requestAnimationFrame(frame);
    const dt = Math.min(.05, (ms - last) / 1000); last = ms;
    if (ratio > 1 && !document.hidden) { slow = dt > .022 ? slow + 1 : Math.max(0, slow - 1); if (slow > 45) { ratio = Math.max(1, Math.min(ratio, devicePixelRatio) - .35); slow = 0; size(); } }
    const time = calm.matches ? 0 : ms / 1000, k = calm.matches ? 1 : 1 - Math.exp(-dt * 9);
    const before = y; y += (scrollY - y) * k; if (Math.abs(scrollY - y) < .3) y = scrollY;
    const px = mx; mx += ((calm.matches ? 0 : tx) - mx) * k * .5; my += ((calm.matches ? 0 : ty) - my) * k * .5;

    let T = 0; const stay = marks.map(m => clamp((y - m.top) / m.stay));
    marks.forEach((m, i) => { if (i) T += span(y, m.top - VH, m.top); });
    const alive = T < 1 || (T > 2.3 && T < 4);
    if (!alive && !dirty && before === y && Math.abs(px - mx) < 1e-5) return; dirty = false;

    rig.position.set(pose(T, 'x') * halfW, pose(T, 'y') * halfH, 0); const near = inOut(span(stay[2], .6, .92)) * (1 - smooth(span(T, 2, 2.6)));
    rig.scale.setScalar(pose(T, 's') * fit * (1 + near * .36));
    phone.rotation.set(pose(T, 'rx') + my * .16, pose(T, 'ry') * (1 - near * .55) + mx * .26, pose(T, 'rz'));

    pins.forEach((p, i) => { const o = 1 - smooth(span(Math.abs(T - i), .06, .32)); p.style.opacity = o; p.style.visibility = o ? 'visible' : 'hidden'; });

    const drop = span(T + stay[0] * .25 + stay[1] * .3, .12, 1.3);
    setTiles(drop, time);
    setFeed(span(T, 1.15, 2), stay[2], time);
    setNotes(span(T, 2, 3), stay[3], span(T, 3.05, 3.6), time);
    draw({ home: 1, noise: 1 - smooth(span(drop, .3, .6)), words: span(drop, .5, 1), timeUp: +(T >= 1.98 && T < 3), quiet: smooth(span(T, 2.4, 2.8)), ask: smooth(span(T, 3.35, 3.75)), wait: span(stay[4], 0, .6) });

    const i = Math.min(4, Math.floor(T)); ground.copy(grounds[i]).lerp(grounds[i + 1], smooth(span(T - i, .25, .75)));
    const css = `rgb(${[ground.r, ground.g, ground.b].map(v => Math.round(v * 255))})`; root.style.setProperty('--bg', css);
    const dark = ground.r < .45; root.classList.toggle('dark', dark); root.style.setProperty('--nav', dark ? '#fff' : '#0a0a0b');
    renderer.render(scene, camera);
  }
  document.addEventListener('visibilitychange', () => { dirty = true; });
  requestAnimationFrame(frame);
}

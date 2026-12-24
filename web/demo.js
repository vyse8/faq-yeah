// The web demo's stand-in game. The Android app never shows it.
if (App.native) App.setSolo(true); else {
const $ = q => document.querySelector(q);
/* stand-in game: original pixel scenes. Walking off an edge changes area. */
const gm = { a: 0, x: 60, dir: 0, t: 0, face: 1 };
{
  const c = $('#cv').getContext('2d'), R = (f, x, y, w, h) => { c.fillStyle = f; c.fillRect(x | 0, y | 0, w, h); };
  const sky = L => L.forEach((f, i) => R(f, 0, i * 16, 256, 17));
  const tree = (x, b, h, f, g) => { R('#3b2438', x - 3, b - h * .4, 6, h * .4); for (let i = 0; i < 5; i++) { const w = 10 + i * 8; R(i % 2 ? f : g, x - w / 2, b - h + i * h * .15, w, h * .16 + 1); } };
  const glow = (x, y, r, k) => { c.globalAlpha = k; c.fillStyle = '#ffd27a'; for (const m of [1, .66, .36]) { c.beginPath(); c.arc(x, y, r * m, 0, 7); c.fill(); } c.globalAlpha = 1; };
  const house = (x, y, w, h, wall, roof) => { R(wall, x, y, w, h); R('#00000033', x + w - 6, y, 6, h); for (let i = 0; i < 10; i++) R(roof, x - 6 + i, y - i * 1.6, w + 12 - i * 2, 2.5); R('#ffd27a', x + 7, y + 9, 7, 8); R('#4b2b3f', x + 10, y + 9, 1, 8); R('#4b2b3f', x + w - 16, y + h - 17, 9, 17); };
  const scene = [
    t => { sky(['#2b2a63', '#3a3176', '#573b85', '#7d478b', '#aa5788', '#d56f7f', '#f09479', '#f6b27d', '#f6b27d']); R('#ffe2a1', 188, 66, 18, 18); R('#29407f', 0, 84, 256, 60); for (let i = 0; i < 26; i++) R(i % 3 ? '#4a6bb0' : '#f6b27d', (i * 47 + t * 6) % 270 - 10, 87 + i * 2 % 26, 9, 1); house(18, 74, 44, 38, '#c98d6b', '#7c3048'); house(78, 82, 36, 30, '#8ba0b8', '#34406e'); house(206, 78, 40, 34, '#d0a873', '#5a3258'); R('#6d4a4a', 0, 112, 256, 32); R('#8a605a', 0, 112, 256, 3); for (let i = 0; i < 256; i += 18) R('#55383f', i, 115, 1, 29); R('#3a2433', 150, 82, 3, 30); R('#ffd27a', 148, 78, 7, 7); glow(151, 81, 15, .22); },
    t => { sky(['#10284a', '#143357', '#184064', '#1d4e6e', '#246074', '#2d7276', '#3a8478', '#3a8478', '#3a8478']); [20, 62, 101, 140, 186, 232].forEach((x, i) => tree(x, 110, 72 + i % 3 * 9, '#1f5a63', '#245f66')); [0, 48, 122, 204, 250].forEach((x, i) => tree(x, 118, 88 + i % 2 * 12, '#123a44', '#174751')); R('#1b3f35', 0, 114, 256, 30); R('#3d7a4d', 0, 112, 256, 4); for (let i = 0; i < 40; i++) R('#57985a', i * 37 % 256, 111 - i % 3, 1, 3); for (let i = 0; i < 9; i++) R('#e9f7a0', i * 61 % 256 + Math.sin(t + i) * 6, 50 + i * 23 % 52 + Math.cos(t * .8 + i) * 4, 2, 2); },
    t => { R('#0d0b1c', 0, 0, 256, 144); for (let i = 0; i < 18; i++) { const h = 14 + i * 29 % 34; R('#1f1b3a', i * 15 - 3, 0, 12, h); R('#2c2750', i * 15, 0, 5, h + 8); } R('#17142e', 0, 74, 256, 40); [30, 96, 170, 226].forEach((x, i) => { R('#37d0c8', x, 98 - i % 2 * 8, 4, 16); R('#9ff5ec', x + 1, 98 - i % 2 * 8, 1, 16); R('#2191a0', x + 5, 104, 3, 10); }); R('#29254a', 0, 112, 256, 32); R('#3f3a6b', 0, 112, 256, 3); R('#1d6f8f', 150, 118, 106, 26); for (let i = 0; i < 9; i++) R('#7fe0e6', 152 + (i * 23 + t * 5) % 98, 120 + i * 5 % 22, 7, 1); },
    t => { sky(['#0a1230', '#0c163a', '#101d47', '#152554', '#1b2e62', '#223870', '#2a437e', '#2a437e', '#2a437e']); for (let i = 0; i < 34; i++) R('#dfe8ff', i * 71 % 256, i * 37 % 78, 1, 1); c.globalAlpha = .28; c.fillStyle = '#ffe7a6'; c.beginPath(); const s = Math.sin(t * .5) * 26; c.moveTo(178, 33); c.lineTo(0, 20 + s); c.lineTo(0, 62 + s); c.fill(); c.globalAlpha = 1; R('#16264f', 0, 94, 256, 50); for (let i = 0; i < 7; i++) R(i % 2 ? '#c8473f' : '#eee6da', 167 - i, 44 + i * 10, 24 + i * 2, 10); R('#26304f', 164, 40, 30, 4); R('#ffe7a6', 170, 28, 18, 12); R('#c8473f', 167, 23, 24, 5); glow(179, 34, 18, .25); R('#33405e', 0, 114, 256, 30); R('#51618a', 0, 112, 256, 3); }
  ];
  const hero = (x, y, t, w) => { const b = w ? (t * 8 | 0) % 2 : 0; c.save(); c.translate(x | 0, y); c.scale(gm.face, 1); R('#00000055', -7, 0, 14, 2); R('#2a2140', -4, -5, 3, 5 - b); R('#2a2140', 1, -5, 3, 4 + b); R('#e8b53c', -6, -16, 12, 12); R('#c48e22', -6, -16, 4, 12); R('#f3c9a0', -4, -22, 9, 7); R('#e8b53c', -6, -26, 11, 5); R('#e8b53c', -7, -22, 3, 7); R('#1b1530', 2, -20, 1, 2); R('#8a5a2a', 6, -13, 4, 1); R('#ffd27a', 8, -12, 4, 5); c.restore(); glow(x + 10 * gm.face, y - 9, 13, .16); };
  const still = matchMedia('(prefers-reduced-motion:reduce)').matches; let last = 0;
  const tick = n => { requestAnimationFrame(tick); if (n - last < 33 || App.solo || document.hidden) return; const dt = Math.min(.1, (n - last) / 1000); last = n; if (!still) gm.t += dt;
    if (gm.dir) { gm.x += gm.dir * 74 * dt * (still ? 5 : 1); if (gm.x > 250 && gm.a < 3) enter(gm.a + 1, 14); else if (gm.x < 6 && gm.a > 0) enter(gm.a - 1, 240); else if (gm.x > 236 && gm.a === 3 || gm.x < 12 && gm.a === 0) gm.dir = 0; else if (gm.to != null && (gm.dir > 0 ? gm.x > gm.to : gm.x < gm.to)) gm.dir = 0; }
    scene[gm.a](gm.t); hero(gm.x, 122, n / 1000, gm.dir);
    if (shown !== gm.a) { shown = gm.a; $('#area').textContent = PLACES[gm.a]; } };
  let shown = -1;
  const enter = (a, x) => { gm.a = a; gm.x = x; gm.to = x < 100 ? 60 : 190; App.place(PLACES[a]); };
  $('#gr').onclick = () => { gm.dir = 1; gm.face = 1; gm.to = null; }; $('#gl').onclick = () => { gm.dir = -1; gm.face = -1; gm.to = null; };
  requestAnimationFrame(tick);
}
App.ready.then(s => { gm.a = Math.max(0, Math.min(3, s)); });
}

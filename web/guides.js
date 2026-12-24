// Knows which guide sites have a page for a game, and exactly where it is. The list ships with the app, so looking is instant and private.
const Guides = (() => {
  let L = [], ready = false;
  const NAMES = { snes: 'SNES', ps: 'PlayStation', n64: 'Nintendo 64', gba: 'Game Boy Advance', ps2: 'PlayStation 2', gamecube: 'GameCube', ds: 'Nintendo DS', '3ds': 'Nintendo 3DS', psp: 'PSP', nes: 'NES', genesis: 'Genesis', gbc: 'Game Boy Color', gameboy: 'Game Boy', wii: 'Wii', 'wii-u': 'Wii U', ps3: 'PlayStation 3', switch: 'Switch', 'switch-2': 'Switch 2', pc: 'PC', ps4: 'PlayStation 4', ps5: 'PlayStation 5', vita: 'PS Vita', dreamcast: 'Dreamcast', saturn: 'Saturn', segacd: 'Sega CD', xbox: 'Xbox', xbox360: 'Xbox 360', xboxone: 'Xbox One', 'xbox-series-x': 'Xbox Series', gamegear: 'Game Gear', sms: 'Master System', tg16: 'TurboGrafx-16', turbocd: 'TurboGrafx-CD', arcade: 'Arcade', neo: 'Neo Geo', '3do': '3DO', jaguar: 'Jaguar', android: 'Android', iphone: 'iPhone' };
  const ORDER = Object.keys(NAMES), rank = p => { const i = ORDER.indexOf(p); return i < 0 ? 99 : i; };
  async function load(text) {
    const out = []; let n = 0;
    for (const l of text.split('\n')) {
      const [names, gf = '', sw = '', ign = ''] = l.split('\t'); if (!names) continue; const N_ = names.split('|');
      out.push({ name: N_[0], keys: N_.map(x => ' ' + [...Parse.title(x)].join(' ') + ' '), gf: gf ? gf.split(';').map(x => { const [id, p = ''] = x.split(':'); return { id, p }; }) : [], sw, ign });
      if (++n % 2000 === 0) await new Promise(r => setTimeout(r));
    }
    L = out; ready = true;
  }
  const nums = a => a.filter(w => /^\d+$/.test(w)).sort().join();
  // Same title first, then a clear longer form of it. Numbers must agree, so II never finds III. Remakes sharing a title are pooled.
  function find(name, on = '') {
    const q = [...Parse.title(name)]; if (!q.length) return null; const qn = nums(q); let top = 99, hit = [];
    for (const g of L) for (const k of g.keys) {
      if (!q.every(w => k.includes(' ' + w + ' '))) continue; const w = k.trim().split(' '), extra = w.length - q.length;
      if (nums(w) !== qn || extra && (q.length < 2 || extra > 3) || extra > top) continue;
      if (extra < top) { top = extra; hit = []; } if (!hit.includes(g)) hit.push(g);
    }
    if (!hit.length) return null; if (top) hit = hit.slice(0, 1);
    const gf = []; hit.forEach(h => h.gf.forEach(x => { if (!gf.some(y => y.id === x.id)) gf.push(x); }));
    gf.sort((a, b) => (NAMES[b.p] === on) - (NAMES[a.p] === on) || rank(a.p) - rank(b.p));
    return { name: hit[0].name, gf: gf.map(x => ({ url: `https://gamefaqs.gamespot.com/-/${x.id}-`, on: NAMES[x.p] || '' })), sw: hit.map(h => h.sw).find(Boolean) || '', ign: hit.map(h => h.ign).find(Boolean) || '' };
  }
  // Games not in the cover list, which is mostly older consoles, for suggestions while typing.
  function suggest(typed, max = 5) {
    if (typed.trim().length < 3) return []; const q = [...Parse.title(typed)], last = q.pop(); if (!last) return []; const r = [];
    for (const g of L) { const k = g.keys.find(k => k.includes(' ' + last) && q.every(x => k.includes(' ' + x + ' '))); if (k) r.push([g, (k.startsWith(' ' + (q[0] || last)) ? 0 : 40) + k.length]); }
    return r.sort((a, b) => a[1] - b[1]).slice(0, max).map(([g]) => ({ name: g.name, on: NAMES[g.gf.map(x => x.p).sort((a, b) => rank(a) - rank(b))[0]] || '' }));
  }
  return { load, find, suggest, get ready() { return ready; } };
})();
if (typeof module !== 'undefined') module.exports = Guides;

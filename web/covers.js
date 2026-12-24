// Finds a game's box art by name. The list ships with the app, so matching needs no connection and nobody is told what you own.
const Covers = (() => {
  let L = [], ready = false;
  const fold = s => s.normalize('NFD').replace(/\p{M}/gu, '');
  // "Legend of Zelda, The - Ocarina of Time (USA)" reads better as "The Legend of Zelda: Ocarina of Time"
  const pretty = f => f.replace(/\s*\([^)]*\)/g, '').replace(/^Pokemon( - |\b)/, 'Pokémon ').replace(/^(.*?), (The|A|An)\b/, '$2 $1').replace(/ _ /g, ' & ').replace(/_ /g, ': ').replace(/_/g, ' ').replace(/ - /g, ': ').replace(/\s+/g, ' ').trim();
  const key = s => ' ' + [...Parse.title(s)].join(' ') + ' ';
  async function load(text) {
    const out = []; let sys = '', name = '', n = 0;
    for (const l of text.split('\n')) {
      if (l[0] === '#') { [sys, name] = l.slice(1).split('|'); continue; }
      if (l) out.push({ f: l, sys, on: name, k: key(l) });
      if (++n % 3000 === 0) await new Promise(r => setTimeout(r));      // stay responsive on slow handhelds
    }
    L = out; ready = true;
  }
  const FAQS = { ps: 'PlayStation', ps2: 'PlayStation 2', ps3: 'PlayStation 3', psp: 'PSP', vita: 'PS Vita', snes: 'SNES', n64: 'Nintendo 64', nes: 'NES', gba: 'Game Boy Advance', gbc: 'Game Boy Color', gameboy: 'Game Boy', gamecube: 'GameCube', ds: 'Nintendo DS', '3ds': 'Nintendo 3DS', wii: 'Wii', 'wii-u': 'Wii U', genesis: 'Genesis', dreamcast: 'Dreamcast', saturn: 'Saturn', segacd: 'Sega CD', xbox: 'Xbox', pc: 'PC' };
  const console_ = url => { const m = /gamefaqs\.gamespot\.com\/([\w-]+)\//.exec(url || ''); return m && FAQS[m[1]] || ''; };
  // Every close title, best first. Numbers must agree, so II never gets III's box.
  function find(name, on = '', max = 12) {
    const q = [...Parse.title(name)]; if (!q.length) return [];
    const num = a => a.filter(w => /^\d+$/.test(w)).sort().join(), qn = num(q), r = [];
    for (const g of L) {
      if (!q.every(w => g.k.includes(' ' + w + ' '))) continue;
      const w = g.k.trim().split(' '); if (num(w) !== qn) continue;
      r.push({ g, v: (w.length - q.length) * 10 + (on && g.on === on ? -4 : 0) + (/\((USA|World|Europe)/.test(g.f) ? 0 : 3) });
    }
    return r.sort((a, b) => a.v - b.v).slice(0, max).map(x => ({ src: path(x.g), name: pretty(x.g.f), on: x.g.on, extra: x.g.k.trim().split(' ').length - q.length }));
  }
  const path = g => 'art/' + encodeURIComponent(g.sys) + '/' + encodeURIComponent(g.f);
  const memo = {};
  // The one to show without asking: the same title, or a clear longer form of it.
  function best(name, on) { if (!ready) return ''; const k = name + '|' + on; if (k in memo) return memo[k]; const f = find(name, on, 1)[0], n = Parse.title(name).size; return memo[k] = f && (!f.extra || n > 1 && f.extra <= 3) ? f.src : 'wiki/' + encodeURIComponent(name.slice(0, 120)); }
  // Titles for what has been typed so far. The last word may be unfinished.
  function suggest(typed, max = 5) {
    const w = Parse.words(fold(typed)); if (!w.length || typed.trim().length < 3) return [];
    const q = [...Parse.title(typed)], last = q.length ? q.pop() : ''; if (!last) return [];
    const r = []; for (const g of L) if (g.k.includes(' ' + last) && q.every(x => g.k.includes(' ' + x + ' '))) r.push([g, (g.k.startsWith(' ' + (q[0] || last)) ? 0 : 40) + g.k.length + (/\((USA|World|Europe)/.test(g.f) ? 0 : 400)]);
    const out = [], seen = new Set(); r.sort((a, b) => a[1] - b[1]);
    for (const [g] of r) { if (seen.has(g.k)) continue; seen.add(g.k); out.push({ name: pretty(g.f), on: g.on }); if (out.length >= max) break; }
    return out;
  }
  return { load, find, best, suggest, pretty, console: console_, get ready() { return ready; } };
})();
if (typeof module !== 'undefined') module.exports = Covers;

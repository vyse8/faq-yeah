// "Where am I?": given the words read off the game screen, finds the place in the guide they belong to.
const Locate = (() => {
  // Words every game puts on screen. They say what kind of menu is open, not where you are.
  const HUD = new Set(('hp mp ap ep sp tp exp lv level atk def attack defend guard item items magic special run escape menu status equip save load start select option options pause press button gold money score time stage world play continue new game yes no ok cancel back next map quest use skill skills ability abilities party member turn day night hit miss critical damage max min total enemy enemies boss player file data slot auto command input move wait end speed power luck str vit int agi spd weapon armor shield the and got get have take there here come came just now town key small').split(' '));
  const fold = s => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace(/['\u2019]/g, '');
  const split = s => fold(s).split(/[^\p{L}\p{N}]+/u).filter(Boolean);
  const cache = new WeakMap();
  function index(sections) {
    if (cache.has(sections)) return cache.get(sections);
    const docs = [], df = new Map(), caps = new Map(), seen = new Map();
    sections.forEach((s, i) => {
      const parts = [{ n: -1, t: s.title + ' ' + (s.full || '') }, ...s.blocks.map((b, n) => ({ n, t: b.kind === 'img' ? b.text || '' : b.text || '' }))].map(p => ({ n: p.n, w: split(p.t) })), all = new Set();
      s.blocks.forEach(b => { for (const m of (b.text || '').matchAll(/(^|[.!?:"]\s*|\n\s*)?([\p{L}][\p{L}'\u2019]+)/gu)) { if (m[1] !== undefined && b.kind === 'step') continue; const w = fold(m[2]); seen.set(w, (seen.get(w) || 0) + 1); if (/^\p{Lu}\p{Ll}/u.test(m[2])) caps.set(w, (caps.get(w) || 0) + 1); } });
      parts.forEach(p => p.w.forEach(w => all.add(w))); all.forEach(w => df.set(w, (df.get(w) || 0) + 1));
      docs.push({ i, title: new Set(split(s.title)), parts: parts.map(p => ({ n: p.n, set: new Set(p.w), pairs: new Set(p.w.slice(1).map((w, k) => p.w[k] + ' ' + w)) })), size: parts.reduce((a, p) => a + p.w.length, 0) });
    });
    const byLen = new Map(); for (const w of df.keys()) if (w.length > 3) byLen.set(w.length, [...(byLen.get(w.length) || []), w]);
    const x = { docs, df, name: w => seen.get(w) ? (caps.get(w) || 0) / seen.get(w) : .5, byLen, avg: docs.reduce((a, d) => a + d.size, 0) / Math.max(1, docs.length) }; cache.set(sections, x); return x;
  }
  function near(a, b, max) {                 // edit distance, giving up early
    if (Math.abs(a.length - b.length) > max) return max + 1; let p = [...Array(b.length + 1).keys()];
    for (let i = 1; i <= a.length; i++) { const c = [i]; let low = i; for (let j = 1; j <= b.length; j++) { c[j] = Math.min(p[j] + 1, c[j - 1] + 1, p[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1)); low = Math.min(low, c[j]); } if (low > max) return max + 1; p = c; }
    return p[b.length];
  }
  // Pixel letters get misread now and then, so accept a near miss, or two names run together.
  function resolve(w, x) {
    if (x.df.has(w)) return [[w], 1]; if (w.length < 5 || /\d/.test(w) && !/[a-z]{4}/.test(w)) return null;
    for (let k = 4; k <= w.length - 4; k++) if (x.df.has(w.slice(0, k)) && x.df.has(w.slice(k))) return [[w.slice(0, k), w.slice(k)], .9];
    for (let k = w.length - 1; k >= 6; k--) { if (x.df.has(w.slice(0, k))) return [[w.slice(0, k)], .85]; if (x.df.has(w.slice(-k))) return [[w.slice(-k)], .85]; }
    const max = w.length > 8 ? 2 : 1; let best = null, d = max + 1;
    for (let l = w.length - max; l <= w.length + max; l++) for (const c of x.byLen.get(l) || []) { const e = near(w, c, max); if (e < d) { d = e; best = c; } }
    return best ? [[best], .75] : null;
  }
  /** Returns { read, spots: [{ s, n, words, v }], sure }. `from` is where the guide is open now. */
  function find(lines, sections, from = 0, within = null) {
    const x = index(sections), N = sections.length, words = new Map(), pairs = [], read = [];
    lines.forEach(l => { const L = split(l); if (L.some(w => /\p{L}{3}/u.test(w))) read.push(l.trim()); let was = '';
      L.forEach(w => { const skip = w.length < 3 || HUD.has(w) || Parse.COMMON.has(w) || /^\d+$/.test(w), r = skip ? null : resolve(w, x); if (!r) { was = ''; return; }
        r[0].forEach(v => { if (HUD.has(v)) return; if (was) pairs.push(was + ' ' + v); was = v; words.set(v, Math.max(words.get(v) || 0, r[1])); }); }); });
    // A word that is on every page says little, one that is on a single page says a lot. Names count for more than ordinary words.
    const rare = d => Math.max(0, Math.log((N + 1) / d) / Math.log(N + 1) - .35) / .65, named = w => x.name(w) > .6;
    const worth = w => rare(x.df.get(w) || N) * (named(w) ? 1 : .28);
    // Two words side by side, such as "Rocket Town", can be telling even when each is common.
    const duo = new Map(); new Set(pairs).forEach(q => { const [a, b] = q.split(' '), d = x.docs.filter(d => d.parts.some(p => p.pairs.has(q))).length; if (d) duo.set(q, .7 * rare(d) * (named(a) || named(b) ? 1 : .3)); });
    const heads = lines.map(l => split(l).filter(w => w.length > 2 && !/^(the|and)$/.test(w)).flatMap(w => (resolve(w, x) || [[]])[0])).filter(l => l.length);
    const out = x.docs.map(d => {
      if (within && (d.i < within[0] || d.i > within[1])) return null;
      let v = 0; const hit = [], own = new Map();
      words.forEach((c, w) => { let best = null; for (const p of d.parts) if (p.set.has(w)) { best = p; break; } if (!best) return; const k = worth(w) * c * (d.title.has(w) ? 2 : 1); v += k; hit.push([w, k]); d.parts.forEach(p => { if (p.set.has(w)) own.set(p, (own.get(p) || 0) + k * (p.n < 0 ? .5 : 1)); }); });
      duo.forEach((k, q) => { if (d.parts.some(p => p.pairs.has(q))) { v += k; d.parts.forEach(p => { if (p.pairs.has(q)) own.set(p, (own.get(p) || 0) + k); }); } });
      // The game showing a section's own name is the best sign there is. One common word, such as a party member's name, is not enough.
      const T = [...d.title].filter(w => w.length > 2 && !/^(the|and)$/.test(w)); if (T.length && heads.some(h => T.every(w => h.includes(w)) && (T.length > 1 ? h.length <= T.length + 2 : !HUD.has(T[0]) && rare(x.df.get(T[0])) > .3))) { v += .8; if (!hit.length) hit.push([T.join(' '), 1]); }
      if (!v) return null; const t = sections[d.i].title, step = d.i - from;
      if (Parse.REF.test(t) || /\b(list|index|enem(y|ies)|bestiary|shops?|weapons|armou?r|items|secrets|tables?|stats)\b/i.test(t)) v *= .55;      // a place in the story beats a mention in a table
      v /= 1 + .15 * Math.max(0, d.size / x.avg - 1); v *= step >= 0 && step <= 3 ? 1.2 : step < 0 ? .95 : 1;
      const p = [...own].sort((a, b) => b[1] - a[1] || a[0].n - b[0].n)[0]; return { s: d.i, n: p ? Math.max(0, p[0].n) : 0, v, words: hit.slice().sort((a, b) => b[1] - a[1]).slice(0, 2).sort((a, b) => hit.indexOf(a) - hit.indexOf(b)).map(h => h[0]) };      // the telling words, in the order the game shows them
    }).filter(Boolean).sort((a, b) => b.v - a.v);
    // Guides often return to a place under the same heading. Those are one answer: the visit that comes next.
    for (let k = 0; k < out.length; k++) { const same = out.filter(o => o !== out[k] && sections[o.s].title === sections[out[k].s].title && o.v > out[k].v * .7); if (!same.length) continue;
      const ahead = [out[k], ...same].sort((a, b) => (a.s < from) - (b.s < from) || Math.abs(a.s - from) - Math.abs(b.s - from))[0]; out[k] = { ...ahead, v: out[k].v }; same.forEach(o => out.splice(out.indexOf(o), 1)); }
    const top = out[0]; if (!top || top.v < .3 || top.v < .5 && !top.words.some(named)) return { read, spots: [], sure: false };
    const spots = out.filter(o => o.v >= top.v * .6).slice(0, 3); return { read, spots, sure: top.v > .4 && (spots.length < 2 || spots[1].v < top.v * .78) };
  }
  /**
   * Follows along by itself. One look can mislead, so looks are added up, and the guide only moves once a place is clear. It
   * stays in the part of the story around you: a boss's name also fits the boss list at the back, and going there would lose
   * your place. Bigger leaps are left to the button. Words that never leave the screen are part of the frame, not news.
   */
  function follower() {
    let votes = [], past = [], last = new Map(), muted = new Map(), book = null;
    const reset = () => { votes = []; last = new Map(); };
    return {
      /** Returns the spot to move to, or null to stay. */
      add(lines, sections, cur, now = Date.now()) {
        if (book !== sections) { book = sections; past = []; muted = new Map(); reset(); }
        const words = new Set(lines.flatMap(split)); past.push(words); if (past.length > 12) past.shift();
        const frame = w => past.length >= 6 && past.filter(p => p.has(w)).length / past.length > .75;
        const ahead = Math.max(8, Math.round(sections.length * .06)), r = find(lines.map(l => split(l).filter(w => !frame(w)).join(' ')).filter(Boolean), sections, cur, [cur - 4, cur + ahead]);
        votes = votes.filter(v => now - v.t < 60000);
        r.spots.forEach(o => { const k = o.words.join(' '), again = last.get(o.s) === k; last.set(o.s, k); votes.push({ ...o, t: now, w: Math.min(1.6, o.v) * (r.sure ? 1 : .5) * (again ? .6 : 1) }); });
        const sum = new Map(); votes.forEach(v => sum.set(v.s, (sum.get(v.s) || 0) + v.w)); const L = [...sum].sort((a, b) => b[1] - a[1]); if (!L.length || L[0][0] === cur) return null;
        const [s, w] = L[0], rival = L[1] ? L[1][1] : 0, need = s < cur ? 1.5 : s - cur <= 5 ? .95 : 1.3;      // stories mostly move forward, a little at a time
        if (w < need || w < rival * 1.4 || w < (sum.get(cur) || 0) * 1.3 + .2 || now < (muted.get(s) || 0)) return null;
        const v = votes.filter(v => v.s === s).pop(); reset(); return { s, n: v.n, words: v.words, v: w };
      },
      /** The person undid a move, so don't suggest that place again for a while. */
      no(s, now = Date.now()) { muted.set(s, now + 600000); reset(); },
    };
  }
  return { find, follower };
})();
if (typeof module !== 'undefined') module.exports = Locate;

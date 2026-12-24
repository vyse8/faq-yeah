// "Where am I?": given the words read off the game screen, finds the place in the guide they belong to.
const Locate = (() => {
  // Words every game puts on screen. They say what kind of menu is open, not where you are.
  const HUD = new Set(('hp mp ap ep sp tp exp lv level atk def attack defend guard item items magic special run escape menu status equip save load start select option options pause press button gold money score time stage world play continue new game yes no ok cancel back next map quest use skill skills ability abilities party member turn day night hit miss critical damage max min total enemy enemies boss player file data slot auto command input move wait end speed power luck str vit int agi spd weapon armor shield the and got get have take there here come came just now town key small you your must not welcome exit buy sell shop inn potion potions ether tonic tonics elixir received obtained found gained coin coins gil gp gold rupee rupees heart hearts container cap course help hello thanks thank good great look listen hey please wait again always never yours mine was were had has are who what where when why how range steal magics materia relic config order limit fight items weapons monsters monster everywhere soldiers interested leave').split(' '));
  const fold = s => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace(/['\u2019]/g, '');
  const split = s => fold(s).split(/[^\p{L}\p{N}]+/u).filter(Boolean);
  /* Pixel letters get misread in predictable ways: a for o, rn for m, B for G. Mixing up look-alikes costs little, anything else a lot. */
  const ALIKE = ['oa0cedgq', 'il1tfj', 'mnhwr', 'uvyw', 'bgh68', 's5', 'gqy9', 'z2', 'hkb', 'ceat', 'nurv', 'pfrd', 'eo8', 'ft', 'xk', 'hu'], COST = new Map();
  ALIKE.forEach((g, i) => { for (const a of g) for (const b of g) if (a !== b) COST.set(a + b, Math.min(COST.get(a + b) || 1, i < 5 ? .35 : .45)); });
  const TWO = { m: ['rn', 'nn', 'in', 'hn'], w: ['vv', 'ui'], d: ['cl', 'ol'], h: ['li', 'ii'], n: ['ri', 'ii'], u: ['ii', 'li'], k: ['lc', 'lt'], ll: [] };
  const swap = (a, b) => a === b ? 0 : COST.get(a + b) || 1;
  /** How badly `want` fits somewhere inside `got`: 0 is perfect. With `whole`, it must fill all of it. */
  function misfit(want, got, whole, max) {
    const n = got.length; let p = Array(n + 1), q = null; for (let j = 0; j <= n; j++) p[j] = whole ? j * .7 : 0;
    for (let i = 1; i <= want.length; i++) {
      const c = [i * .7], w = want[i - 1], two = TWO[w]; let low = c[0];
      for (let j = 1; j <= n; j++) {
        let v = Math.min(p[j - 1] + swap(w, got[j - 1]), p[j] + .7, c[j - 1] + .7);
        if (two && j > 1 && two.includes(got[j - 2] + got[j - 1])) v = Math.min(v, p[j - 2] + .25);
        c[j] = v; if (v < low) low = v;
      }
      if (low > max) return 99; q = p; p = c;
    }
    return whole ? p[n] : Math.min(...p);
  }
  const ARTICLE = /^(the|a|an)$/, one = k => k.length > 5 ? k.replace(/s$/, '') : k, bare = s => one(split(s).filter(w => !ARTICLE.test(w)).join('')), LINK = '(?:of|the|del|de|and|in|on|to|for|with|a)';
  const NAME = new RegExp(`\\p{Lu}[\\p{L}'\u2019.-]*\\p{L}(?:\\s+(?:${LINK}\\s+){0,2}\\p{Lu}[\\p{L}'\u2019.-]*\\p{L}){0,4}`, 'gu');

  const cache = new WeakMap();
  function index(sections) {
    if (cache.has(sections)) return cache.get(sections);
    const docs = [], df = new Map(), caps = new Map(), seen = new Map(), names = new Map();
    sections.forEach((s, i) => {
      const parts = [{ n: -1, t: s.title + ' ' + (s.full || '') }, ...s.blocks.map((b, n) => ({ n, t: b.text || '' }))].map(p => ({ n: p.n, set: new Set(split(p.t)) })), all = new Set();
      s.blocks.forEach(b => { for (const m of (b.text || '').matchAll(/(^|[.!?:"]\s*|\n\s*)?([\p{L}][\p{L}'\u2019]+)/gu)) { if (m[1] !== undefined && b.kind === 'step') continue; const w = fold(m[2]); seen.set(w, (seen.get(w) || 0) + 1); if (/^\p{Lu}\p{Ll}/u.test(m[2])) caps.set(w, (caps.get(w) || 0) + 1); } });
      parts.forEach(p => p.set.forEach(w => all.add(w))); all.forEach(w => df.set(w, (df.get(w) || 0) + 1));
      docs.push({ i, parts, size: s.blocks.reduce((a, b) => a + (b.text || '').length, 0) });
    });
    const named = w => seen.get(w) ? caps.get(w) / seen.get(w) > .6 : true;
    // Everything in the guide that has a name, and where it is mentioned. n is the block, or -1 for the heading.
    const telling = x => x.length > 2 && !HUD.has(x) && !Parse.COMMON.has(x) && !/^\d+$/.test(x);
    const note = (t, s, n) => { const w = split(t).filter(x => !ARTICLE.test(x)); while (w.length > 1 && (Parse.COMMON.has(w[0]) || /^(in|on|at|to|of|for|from|if|as|by|with|and|but|or|once|after|before|when|then|now|go|use|get)$/.test(w[0]))) w.shift(); const k = one(w.join('')); if (k.length < 4 || !w.some(telling) && !(n < 0 && w.length > 1 && k.length > 6)) return; if (w.length === 1 && n >= 0 && !named(w[0])) return;
      let e = names.get(k); if (!e) names.set(k, e = { k, t: w.join(' '), show: '', at: new Map(), title: new Set() }); const as = t.replace(/['\u2019]s$/, '').replace(/^(the|a|an)\s+/i, '').trim(); if (!e.show || as.length < e.show.length) e.show = as; if (n < 0) e.title.add(s); if (!e.at.has(s) || e.at.get(s) < 0) e.at.set(s, n); };
    const each = (t, i, n) => { const w = split(t); if (w.length > 1) w.forEach(x => { if (x.length > 4 && telling(x) && named(x)) note(x, i, n >= 0 ? n : 0); }); };
    sections.forEach((s, i) => {
      const t = s.title.replace(/^\W*(?:(?:(?:mini|sub)[- ]?)?boss|chapter|part|area|stage|star|step|section|level|dungeon|quest)\b[\s\d.#:\u2013-]*/i, '').replace(/^walkthrough\W+/i, '').replace(/^[\d.IVX]+[.):]\s*/, '');
      note(t, i, -1); t.split(/[:/,&]| and | \u2013 | - /).forEach(x => { if (x.trim() !== t.trim()) note(x, i, -1); }); each(t, i, -1);
      s.blocks.forEach((b, n) => { for (const m of (b.text || '').matchAll(NAME)) { note(m[0], i, n); each(m[0], i, n); const w = m[0].split(/\s+/); if (w.length > 2) for (let k = 0; k + 1 < w.length; k++) if (/^\p{Lu}/u.test(w[k]) && /^\p{Lu}/u.test(w[k + 1])) note(w[k] + ' ' + w[k + 1], i, n); } });
    });
    // A name is only as telling as its rarest word: "Crono and Marle" may be on one page, but those two are everywhere.
    // "Magicites" and "Empires" are only as telling as "magic" and "empire".
    const usual = [...df.keys()].filter(w => w.length > 3 && df.get(w) > Math.max(3, sections.length * .12)), stem = new Set([...usual, ...[...HUD].filter(w => w.length > 3)]);
    const plainish = w => { for (let k = w.length; k >= Math.max(4, w.length - 4); k--) if (stem.has(w.slice(0, k))) return true; return false; };
    names.forEach(e => { const w = e.t.split(' '); e.w = w.some(w => telling(w) && !plainish(w)) ? 1 : w.length > 1 && e.title.size ? .75 : w.length > 1 ? .5 : .15; });
    const headed = new Set(sections.flatMap(s => { const w = split(s.title); return w.length > 1 && w.length < 7 ? w : []; }));
    const x = { docs, df, named, stem, headed, common: new Set(usual), usual: [...stem].filter(w => w.length < 13), names: [...names.values()], avg: docs.reduce((a, d) => a + d.size, 0) / Math.max(1, docs.length) }; cache.set(sections, x); return x;
  }
  // Meters and counters, such as "Cloud 302/314", are on screen all the time and say nothing about the place.
  const meter = l => { const d = (l.match(/\d/g) || []).length; return d >= 3 && d / l.replace(/\s/g, '').length > .3; };

  /** Returns { read, spots: [{ s, n, words, v }], sure }. `from` is where the guide is open now, `within` limits where to look. */
  function find(lines, sections, from = 0, within = null) {
    const x = index(sections), N = sections.length, read = lines.filter(l => split(l).some(w => /\p{L}{3}/u.test(w))).map(l => l.trim());
    // Party members and their like are on every page around here, so seeing them says nothing.
    const [lo, hi] = reach(sections, from), around = s => s >= lo && s <= hi, M = Math.min(N, hi + 1) - Math.max(0, lo), spot = Math.max(0, lo) + '-' + hi;
    x.crowds = x.crowds || new Map(); if (!x.crowds.has(spot)) { const c = new Map(); x.docs.slice(Math.max(0, lo), hi + 1).forEach(d => { const w = new Set(); d.parts.forEach(p => p.set.forEach(v => w.add(v))); w.forEach(v => c.set(v, (c.get(v) || 0) + 1)); }); const heads = new Set(sections.slice(Math.max(0, lo), hi + 1).flatMap(s => { const w = split(s.title); return w.length > 1 && w.length < 7 ? w : []; }));      // but places that chapters are named after always count
      x.crowds.set(spot, new Set([...c].filter(([w, n]) => w.length > 2 && n > M * .3 && n > 3 && !heads.has(w)).map(([w]) => w))); }
    const crowd = x.crowds.get(spot), crowded = w => crowd.has(w) || w.length > 5 && [1, 2].some(k => crowd.has(w.slice(0, -k)));
    // Set aside what already has an everyday explanation, such as menu words, however badly they were read.
    const dull = (x.dulls = x.dulls || new Map()).get(spot) || x.dulls.set(spot, new Map()).get(spot), boring = w => { if (w.length < 3 || HUD.has(w) || Parse.COMMON.has(w) || crowded(w)) return true; if (x.df.has(w)) return x.common.has(w) && !x.headed.has(w); if (!dull.has(w)) dull.set(w, w.length > 3 && [...x.usual, ...crowd].some(u => Math.abs(u.length - w.length) < 2 && misfit(u, w, true, u.length * .15) <= u.length * .15)); return dull.get(w); };
    // Whoever has a meter on screen is in the party, so their name is no news either.
    const party = [...new Set(lines.filter(meter).flatMap(split))].filter(w => w.length > 3 && !/\d/.test(w)), ours = w => party.some(p => Math.abs(p.length - w.length) < 2 && misfit(p, w, true, 1.1) <= 1.1);
    const L = read.filter(l => !meter(l)).map(l => split(l).filter(w => !ARTICLE.test(w))).filter(t => t.length), fresh = w => !boring(w) && !ours(w);
    // Every run of words within a line, and across two lines, is something a name could be.
    const runs = new Map(); [...L.map(t => [t, true]), ...L.slice(1).map((t, i) => [[...L[i], ...t], false])].forEach(([t, line]) => { for (let i = 0; i < t.length; i++) for (let j = i; j < Math.min(t.length, i + 6); j++) { const w = t.slice(i, j + 1), k = one(w.join('')); if (k.length < 4 || k.length > 40 || !w.some(fresh)) continue; const all = i === 0 && j === t.length - 1; if (!runs.has(k) || all) runs.set(k, { k, all: all && line, n: w.length }); } });
    const texts = [...runs.values()];
    // A name on every page says little, one on a single page says a lot.
    // That is judged within the part of the story around you, since reference pages mention everything.
    const of = (d, n) => Math.max(0, Math.log((n + 1) / d) / Math.log(n + 1) - .3) / .7, rare = d => of(d, N);
    const got = [], inside = s => !within || s >= within[0] && s <= within[1];
    for (const e of x.names) {
      let any = !within; if (within) for (const s of e.at.keys()) if (inside(s)) { any = true; break; } if (!any) continue;
      const n = e.k.length, w = e.t.split(' '), ew = e.w * (w.every(v => crowded(v) || !x.df.has(v) || HUD.has(v) || Parse.COMMON.has(v)) ? w.length > 1 && [...e.title].some(around) ? .8 : .15 : 1); let here = 0; for (const s of e.at.keys()) if (around(s)) here++; const far = rare(e.at.size) * ew, r = Math.max(far, here ? .9 * of(here, M) * ew : 0); if (r < .1 && !e.title.size) continue; const max = n * (n < 6 ? .13 : n < 9 ? .17 : .2); let c = 99, whole = false;
      for (const t of texts) {
        if (t.k.length < n * .75) continue;
        if (t.k.length <= n * 1.35) { const f = misfit(e.k, t.k, true, Math.min(max, c)); if (f <= max && (f < c || f === c && t.all)) { c = f; whole = t.all; } }
        else if (t.n === 1 && n > 6) { const f = misfit(e.k, t.k, false, Math.min(max * .7, c)); if (f < c && f <= max * .7) { c = f; whole = false; } }      // words that ran together
      }
      if (c < 99) got.push({ e, r, far, ew, q: (1 - c / n * 2.2) * (whole ? 1 : .75) * (c ? Math.min(1, .55 + n / 20) : 1) });
    }
    // Ordinary but unusual words add a little, when they are read exactly.
    const plain = [...new Set(L.flat())].filter(w => w.length > 3 && fresh(w) && x.df.has(w));
    const out = new Map(), at = s => { if (!out.has(s)) out.set(s, { v: 0, hits: [] }); return out.get(s); };
    got.sort((a, b) => b.q * b.r - a.q * a.r);
    for (const { e, r, far, ew, q } of got) e.at.forEach((n, s) => { if (!inside(s)) return; const o = at(s), head = e.title.has(s), part = o.hits.some(h => h.k.includes(e.k) || e.k.includes(h.k)); const v = q * (head ? Math.max(.95 * ew, .4 * ew + (around(s) ? r : far)) : around(s) ? r : far) * (part ? .15 : 1); o.v += v; o.hits.push({ k: e.k, t: e.show, n, v }); });
    plain.forEach(w => { const r = rare(x.df.get(w)) * (x.named(w) ? .5 : .22); if (r > .02) x.docs.forEach(d => { if (!inside(d.i)) return; const p = d.parts.find(p => p.set.has(w)); if (!p) return; const o = at(d.i); if (!o.hits.some(h => h.k.includes(w))) { o.v += r; o.hits.push({ k: w, t: w, n: p.n, v: r }); } }); });
    let A = [...out].map(([s, o]) => {
      const t = sections[s].title, step = s - from; let v = o.v;
      if (Parse.REF.test(t) || /\b(list|index|enem(y|ies)|bestiary|shops?|weapons|armou?r|items|secrets|tables?|stats|glitch(es)?|tricks|characters?|endings?)\b/i.test(t)) v *= .55;      // a place in the story beats a mention in a table
      v /= 1 + .12 * Math.max(0, x.docs[s].size / x.avg - 1); v *= step >= 0 && step <= 3 ? 1.2 : step < 0 ? .95 : 1;
      const H = o.hits.sort((a, b) => b.v - a.v), blocks = new Map(); H.forEach(h => blocks.set(h.n, (blocks.get(h.n) || 0) + h.v * (h.n < 0 ? .5 : 1))); const n = [...blocks].sort((a, b) => b[1] - a[1] || a[0] - b[0])[0][0];
      return { s, n: Math.max(0, n), v, words: [H[0].t] };
    }).sort((a, b) => b.v - a.v);
    // Guides often return to a place under the same heading. Those are one answer: the visit that comes next.
    for (let k = 0; k < Math.min(A.length, 12); k++) { const same = A.filter(o => o !== A[k] && sections[o.s].title === sections[A[k].s].title && o.v > A[k].v * .7); if (!same.length) continue;
      const ahead = [A[k], ...same].sort((a, b) => (a.s < from) - (b.s < from) || Math.abs(a.s - from) - Math.abs(b.s - from))[0]; A[k] = { ...ahead, v: A[k].v }; A = A.filter(o => !same.includes(o) || o === A[k]); }
    if (!A.length || A[0].v < .3) return { read, spots: [], sure: false };
    // The part of the story around you comes first. A boss also has a page at the back of the book, but that isn't where you are.
    if (!within) { const [a, b] = reach(sections, from), i = A.findIndex(o => o.s >= a && o.s <= b); if (i > 0 && A[i].v > .35 && A[i].v > A[0].v * .4) { const o = A.splice(i, 1)[0]; A.unshift({ ...o, v: Math.max(o.v, A[0].v * 1.3) }); } }
    const spots = A.filter(o => o.v >= A[0].v * .55).slice(0, 3); return { read, spots, sure: A[0].v > .45 && (around(A[0].s) || A[0].words[0].includes(' ')) && (spots.length < 2 || spots[1].v < A[0].v * .78) };
  }
  /** The part of the story someone could reasonably be in, going by where the guide is open. */
  const reach = (sections, cur) => [cur - 4, cur + Math.max(8, Math.round(sections.length * .06))];
  /**
   * Follows along by itself. One look can mislead, so looks are added up, and the guide only moves once a place is clear. It
   * stays in the part of the story around you: a boss's name also fits the boss list at the back, and going there would lose
   * your place. Bigger leaps are left to the button. Words that never leave the screen are part of the frame, not news.
   */
  const NEAR = .5, FAR = .8, BACK = 1.3;
  function follower() {
    let votes = [], past = [], last = new Map(), muted = new Map(), book = null;
    const reset = () => { votes = []; last = new Map(); };
    return {
      /** Returns the spot to move to, or null to stay. */
      add(lines, sections, cur, now = Date.now()) {
        if (book !== sections) { book = sections; past = []; muted = new Map(); reset(); }
        const words = new Set(lines.flatMap(split)); past.push(words); if (past.length > 12) past.shift();
        const frame = w => past.length >= 6 && past.filter(p => p.has(w)).length / past.length > .75;
        const r = find(lines.filter(l => !meter(l)).map(l => split(l).filter(w => !frame(w)).join(' ')).filter(Boolean), sections, cur, reach(sections, cur));
        votes = votes.filter(v => now - v.t < 60000);
        r.spots.forEach(o => { const k = o.words.join(' '), again = last.get(o.s) === k; last.set(o.s, k); votes.push({ ...o, t: now, w: Math.min(1.6, o.v) * (r.sure ? 1 : .5) * (again ? .6 : 1) }); });
        // Older looks fade, and only what is on screen now can move the guide.
        const sum = new Map(); votes.forEach(v => sum.set(v.s, (sum.get(v.s) || 0) + v.w * Math.pow(.5, (now - v.t) / 20000)));
        const L = [...sum].sort((a, b) => b[1] - a[1]), best = L.find(([s]) => r.spots.some(o => o.s === s)); if (!best || best[0] === cur) return null;
        const [s, w] = best, other = L.find(([o]) => Math.abs(o - s) > 2 && o !== cur), rival = other ? other[1] : 0, need = s < cur ? BACK : s - cur <= 5 ? NEAR : FAR;      // stories mostly move forward, a little at a time
        if (w < need || w < rival * 1.25 || w < (sum.get(cur) || 0) * 1.2 + .1 || now < (muted.get(s) || 0)) return null;
        const v = votes.filter(v => v.s === s).pop(); reset(); return { s, n: v.n, words: v.words, v: w };
      },
      /** The person undid a move, so don't suggest that place again for a while. */
      no(s, now = Date.now()) { muted.set(s, now + 600000); reset(); },
    };
  }
  return { find, follower };
})();
if (typeof module !== 'undefined') module.exports = Locate;

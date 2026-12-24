// Runs inside the page the reader is looking at. Picks out the link most worth opening next, or returns null.
(() => {
  const game = GAME_NAME, here = new URL(location.href); if (!/(^|\.)gamefaqs\.gamespot\.com$/.test(here.hostname) && !window.FAQ_TEST) return null;
  if (/^(just a moment|attention required|one moment)/i.test(document.title.trim())) return JSON.stringify({ say: 'This site is checking that you are a person. Answer it to go on.', url: '' });
  const ROMAN = { ii: '2', iii: '3', iv: '4', vi: '6', vii: '7', viii: '8', ix: '9' };
  const words = s => new Set(s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace(/['\u2019]/g, '').split(/[^\p{L}\p{N}]+/u).filter(w => w && !/^(the|a|an|of|and)$/.test(w)).map(w => ROMAN[w] || w));
  const text = e => (e.innerText || e.textContent || '').replace(/\s+/g, ' ').trim(), at = a => { try { return new URL(a.getAttribute('href'), here); } catch { return null; } };
  const links = [...document.querySelectorAll('a[href]')].map(a => ({ a, u: at(a), t: text(a) })).filter(x => x.u && x.u.origin === here.origin);
  const tell = (say, u) => JSON.stringify({ say, url: u.href }), root = here.pathname.match(/^\/[\w-]+\/\d+-[\w-]*/);
  if (root && /^\/faqs\/?$/.test(here.pathname.slice(root[0].length))) {        // a game's list of guides
    const G = links.filter(x => x.u.pathname.startsWith(root[0] + '/') && /\/(faqs|map)\/\d+/.test(x.u.pathname) && x.t.length > 3), best = [];
    for (const g of G) {
      let row = g.a; while (row.parentElement && row.parentElement !== document.body && G.every(o => o.u.pathname === g.u.pathname || !row.parentElement.contains(o.a))) row = row.parentElement;
      const t = text(row), kb = (/([\d,.]+)\s*(KB|K|MB)\b/i.exec(t) || []), size = kb[1] ? parseFloat(kb[1].replace(/,/g, '')) * (/^m/i.test(kb[2]) ? 1024 : 1) : 0, why = [];
      let v = Math.min(3, size / 200);
      if (/most recommended/i.test(t)) { v += 6; why.push('most recommended'); }
      if (/highest rated/i.test(t)) { v += 6; why.push('highest rated'); }
      if (/faq of the month|bounty/i.test(t)) { v += 3; if (!why.length) why.push('award winner'); }
      if (/walkthrough|complete guide/i.test(g.t)) v += 5; else if (/\bguide\b|\bfaq\b/i.test(g.t)) v += 2;
      if (/\/map\//.test(g.u.pathname) || /\b(map|chart|boss|shop|item|weapon|enemy|speed ?run|achievement|trophy|cheat|script|challenge|music|minigame)s?\b/i.test(g.t)) v -= 5;
      if (/incomplete|unfinished|partial/i.test(t)) v -= 5;
      if (/\((french|german|spanish|italian|portuguese|japanese|dutch|swedish|finnish|polish)\)|\b(guía|solution complète|guida|detonado|lösung)/i.test(t)) v -= 8;
      const by = (/\bby\s+([\w.\-]{2,30})/i.exec(t) || [])[1]; best.push({ v, g, why, by });
    }
    best.sort((a, b) => b.v - a.v); const b = best[0]; if (!b || b.v < 2) return null;
    return tell(`Top pick: ${b.g.t}${b.by && !b.g.t.includes(b.by) ? ' by ' + b.by : ''}${b.why.length ? ' (' + b.why.join(', ') + ')' : ''}`, b.g.u);
  }
  if (root && here.pathname.replace(/\/$/, '') === root[0]) return JSON.stringify({ say: 'See the guides for this game', url: new URL(root[0] + '/faqs', here).href, list: true });
  if (!root && game) {                                                          // search results: the closest title
    const w = words(game); let b = null;
    for (const x of links) { const m = /^\/[\w-]+\/\d+-[\w-]+\/?$/.exec(x.u.pathname); if (!m) continue; const t = words(x.t); if (![...w].every(k => t.has(k))) continue; const num = s => [...s].filter(k => /^\d+$/.test(k)).sort().join(); if (num(w) !== num(t)) continue; if (!b || t.size < b.n) b = { n: t.size, x }; }
    if (b) return tell(`Closest match: ${b.x.t}. See its guides`, new URL(b.x.u.pathname.replace(/\/$/, '') + '/faqs', here));
  }
  return null;
})()

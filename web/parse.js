// Turns a plain-text or HTML walkthrough into sections of blocks.
// Block kinds: step (prose or list item, reflowable), art (map, table, box: never reflowed).
const Parse = (() => {
  const DECOR = '>\\-=*~#<+|:.\\[\\]_';
  const BANNER = new RegExp(`^\\s*(o?[${DECOR}]{2,}[\\s${DECOR}]*)([A-Za-z0-9("'].*?)(\\s*[${DECOR}]{2,}[\\s${DECOR}]*o?)\\s*$`);
  const letters = s => (s.match(/[A-Za-z\u00c0-\uffff]/g) || []).length;
  const WARN = /\b(missable|only chance|point of no return|permanently|can(?:'|no)t (?:come|go|get) back|before (?:you )?leav(?:e|ing)|miss (?:it|this|these) (?:for good|forever)|gone for good|lost forever)\b/i;

  function isRule(l) {
    const t = l.trim().replace(/\s/g, '');
    if (t.length < 12) return false;
    const c = {}; for (const ch of t) c[ch] = (c[ch] || 0) + 1;
    const [ch, n] = Object.entries(c).sort((a, b) => b[1] - a[1])[0];
    return '-=_*~#.+`\u2500\u2550'.includes(ch) && n / t.length >= .85;
  }
  function banner(l, least = 8) {
    const m = l.match(BANNER); if (!m) return null;
    const t = m[2].trim(), d = (m[1] + m[3]).replace(/\s/g, '').length;
    if (d < least || letters(t) < 3 || t.length > 60 || / {3,}|[|_\\]/.test(t)) return null;
    return t;
  }
  const NUM = /^\s*(?:\[?\(?(?:\d+|[IVX]+)(?:[.\-]\d+|[.\-][A-Z])*[\]).:]*)\s+([A-Z(].{2,52})$/;
  // Search codes such as [SH02] or (*WT5*), at either end of a heading.
  const CODE = '[\\[({<|](?=[^\\s]*[A-Z0-9])[A-Z0-9_.*#:\\-]{2,14}[\\])}>|]';
  const CODE_END = new RegExp('\\s+' + CODE + '\\s*$'), CODE_START = new RegExp('^\\s*' + CODE + '\\s*(?=\\S)');
  const uncode = l => { const a = l.replace(CODE_END, ''), b = a.replace(CODE_START, ''); return letters(b) >= 3 ? b.trimEnd() : l; };
  // The line above or below a heading: ====, +-----+, o---o and the like. Short ones only count right under a title.
  const edge = l => { const t = l.trim(); return t.length >= 18 && /^[+o*#|.:'`,\/\\_\-=~\u2500-\u257f ]+$/i.test(t) && /[-=_*#~\u2500\u2550]{10}/.test(t); };
  /** The words inside a frame such as "|  THE CASTLE  |" or "##  THE CASTLE  ##", or null. */
  function framed(l) {
    const m = /^\s*([|#*:!\u2502\u2551]{1,4})(\s+)(\S.*?)\s+([|#*:!\u2502\u2551]{1,4})\s*$/.exec(l); if (!m) return null;
    const t = uncode(m[3]); return letters(t) >= 3 && t.length <= 60 && !/ {4,}|[|_\\]/.test(t) ? t : null;
  }
  const LIST = /^\s*(?:\[[ xX]?\]|\([ ]\)|[-*\u2022+]|\d{1,2}[.)])\s+(?=\S)/;
  // Headings that name a big part of the story: "Act 1", "CHAPTER IV: The Tower", "Disc Two".
  const NUMS = { one: 1, two: 2, three: 3, four: 4, five: 5, six: 6, seven: 7, eight: 8, nine: 9, ten: 10, eleven: 11, twelve: 12, first: 1, second: 2, third: 3, fourth: 4, fifth: 5 };
  const BIG = new RegExp('^(?:[^.!?]{0,60}?\\bwalkthrough\\W+)?(?:(?:\\d+(?:\\.\\d+)*|[ivx]+)[.):\\]]*\\s+)?(act|chapter|part|dis[ck]|cd|episode|day|mission|scenario|book|volume|stage|world|phase|akt|acte|acto|atto|ato|chapitre|cap[i\u00ed]tulo|capitolo|kapitel|partie|parte|teil)[\\s.:#-]*(\\d{1,3}|[ivx]{1,6}|' + Object.keys(NUMS).join('|') + ')(?![\\w\u2019\'-]*\\w)(?!\\s*(?:of|to|and|&|/)\\s*\\d)', 'i');
  const END = /^(?:the )?(?:prologue|epilogue|final (?:act|chapter|part|disc|mission|stage|world))\b/i;
  const roman = s => [...s.toLowerCase()].reduce((a, c, i, L) => { const V = { i: 1, v: 5, x: 10 }, v = V[c]; return a + (V[L[i + 1]] > v ? -v : v); }, 0);
  function big(t) { const m = BIG.exec(t.trim()); if (!m) return null; const v = m[2].toLowerCase(); return { word: m[1].toLowerCase().replace('disk', 'disc'), no: NUMS[v] || +v || roman(v), name: m[0].trim() }; }
  const REF = /\b(contents|version|history|revision|credits?|legal|copyright|disclaimer|intro(?:duction)?|faq|questions|controls?|about|thanks|contact|updates?|notes?)\b/i;
  const DOLIST = /\b(check ?-?list|to-? ?do list)\b/i;
  function artLine(l) {
    const t = l.replace(/\s/g, ''); if (!t) return false;
    const sym = (t.match(/[|_\/\\<>=+*#~^`{}\[\]\u2500-\u25ff-]/g) || []).length / t.length;
    return sym > .3 || /\S {3,}\S/.test(l.trimEnd()) && !/[.!?:]\s{3,}\S/.test(l);
  }
  const clean = t => t.replace(/\s+/g, ' ').trim();

  /* Price lists such as "ITEMS: Aquasol......10    Rosesol......50" become tables, one for each kind of thing. */
  function shop(c) {
    const L = c.filter(l => !isRule(l)), out = []; let hit = 0, rows = [], name = ''; if (L.length < 2) return null;
    const flush = () => { if (rows.length) { if (name) out.push({ kind: 'step', text: name }); out.push(table(rows)); } rows = []; };
    for (const l of L) {
      const m = /^\s*([A-Z][A-Za-z\/ -]{2,24}):\s*/.exec(l), rest = m ? l.slice(m[0].length) : l, P = [...rest.matchAll(/([A-Za-z][^\u2026]*?)\s*(?:\.{3,}|\u2026[.\u2026]*)\s*([\d,]+ ?[A-Za-z$]{0,4})(?=\s|$)/g)];
      if (m && (P.length || !rest.trim())) { flush(); name = tidy(m[1]); }
      if (P.length) { hit++; P.forEach(p => rows.push([clean(p[1]), p[2].trim()])); } else if (!(m && !rest.trim())) return null;
    }
    flush(); return hit > 1 && out.length ? out : null;
  }
  function text(src) {
    const L = src.replace(/\r\n?/g, '\n').replace(/\t/g, '    ').split('\n').map(l => l.trimEnd());
    const out = [{ title: 'Start', blocks: [] }];
    const cur = () => out[out.length - 1];
    const open = (t, line = '', lv = 1) => {
      t = clean(t); const code = (line.match(new RegExp(CODE)) || [])[0];
      if (cur().title.toLowerCase() === t.toLowerCase()) return;      // same banner above and below a map
      const dot = t.match(/^\d+((?:\.\d+)+)/); if (dot) lv += (dot[1].split('.').length - 1) * .2;
      if (!cur().blocks.length && out.length > 1) {
        const c = cur(), a = big(c.title), b = big(t); if (a && b && a.word === b.word) { c.title = t; delete c.part; c.bare = true; return; }      // a bare list of the acts
        if (c.bare && !b) { c.title = t; c.lv = lv; delete c.bare; return; }
        t = t.replace(/\s*:$/, ''); c.title = c.title.replace(/\s*:$/, ''); c.part = b ? t : c.part || c.title; c.title += ': ' + t; c.tail = t; c.lv = Math.min(c.lv, lv); return;
      }
      out.push({ title: t, blocks: [], lv, ...(code && !t.includes(code) ? { full: t + ' ' + code } : {}) });
    };
    // Some guides write "Lahan Village:" straight on top of the text. Only a habit counts, not one line.
    const label = i => /^[A-Z\d][\w '\u2019&,.()\-]{2,46}:$/.test(L[i].trim()) && !/^(?:notes?|tips?|items?|hints?|warning|strategy|example|enemies|boss(?:es)?|weapons?|treasures?|shops?|to [a-z]+.*)\s*:$/i.test(L[i].trim()) && (L[i + 1] || '').trim().length > 44 && !LIST.test(L[i + 1]);
    const labels = L.filter((l, i) => l.trim() && !(L[i - 1] || '').trim() && label(i)).length >= 5;
    const blank = i => i < 0 || i >= L.length || !L[i].trim();
    let i = 0;
    while (i < L.length) {
      const l = L[i];
      if (!l.trim()) { i++; continue; }
      const near = isRule(L[i - 1] || '') || isRule(L[i + 1] || '') || edge(L[i - 1] || '') || edge(L[i + 1] || ''), b = banner(l) || uncode(l) !== l && banner(uncode(l)) || near && banner(l, 4);
      if (b) { open(b, l); i++; continue; }
      // A title in a box: one or two lines between two edges, with nothing drawn around it.
      if (edge(l) && blank(i - 1) || isRule(l)) {
        let e = i + 1; const t = []; while (e < L.length && e < i + 6 && !edge(L[e]) && !isRule(L[e])) { const f = framed(L[e]); if (f) t.push(f); else if (/\w/.test(L[e]) || !L[e].trim()) { t.length = 0; break; } e++; }
        if (t.length && t.length < 3 && e < L.length && (edge(L[e]) || isRule(L[e])) && !(L[e + 1] || '').trim().startsWith('|')) { open(t[0], L[i + 1]); if (t[1]) cur().blocks.push({ kind: 'step', text: t[1] }); i = e + 1; continue; }
      }
      const nx = L[i + 1] || '';
      if (isRule(l) && !(l.includes('_') && nx.trim() && artLine(nx) && !banner(nx) && !isRule(nx))) { i++; continue; }
      const s = uncode(l).trim(), coded = s !== l.trim();
      const alone = (blank(i - 1) || isRule(L[i - 1])) && (blank(i + 1) || isRule(L[i + 1]));
      const line = nx.trim(), short_ = blank(i - 1) && /^([-=~^*_#])\1{2,}$/.test(line) && line.length >= s.length * .5 && line.length <= l.trim().length * 1.6 + 4;      // "1.2 The Castle" over "--------------"
      const under = i + 1 < L.length && (isRule(nx) || short_);
      if (short_ && letters(s) >= 3 && s.length < 62 && !artLine(s)) { open(s, l); i += 2; continue; }
      if (s.length < 62 && letters(s) >= 3 && !artLine(coded ? s : l) && !/[,;]$/.test(s) &&
        (under && alone && (!/[.!?]$/.test(s) || !/\.$/.test(s) && isRule(L[i - 1] || '')) || alone && !/[.!?]$/.test(s) && (NUM.test(coded ? s : l) || coded && letters(s) >= 4 && (isRule(L[i - 1] || '') || under) || s === s.toUpperCase() && letters(s) >= 4))) {
        open(s, l, under || isRule(L[i - 1] || '') || coded || NUM.test(s) ? 1 : 2); i++; continue;
      }
      if (labels && (blank(i - 1) || big((L[i - 1] || '').trim())) && label(i)) { open(s.replace(/:$/, ''), l, 2); i++; continue; }
      // A boss: a line of tildes or the like, a name in capitals, then its numbers.
      if (isRule(L[i - 1] || '') && s.length < 62 && letters(s) >= 3 && s === s.toUpperCase().replace(/\(X(\d+)\)/g, '(x$1)') && !/[.:]$/.test(s) && /^\s*[A-Za-z][\w .\/]{1,24}[:=]\s*\S/.test(nx)) { open(s, l, 2); i++; continue; }
      // "Act 1" is a heading even with nothing drawn around it, but not as one line of a list of acts.
      if (blank(i - 1) && s.length < 62 && (big(s) || END.test(s)) && /^[A-Z\d]/.test(s) && !/[.,;!?]$|\.{3}| {3,}/.test(s) && (alone || big(s) && !big(nx) && !LIST.test(nx) && nx.trim().length > 50 && /^\W*(?:\d+|[IVX]+|[A-Z][a-z]+)?\s*$|^\s*[:.\u2013-]/.test(s.slice(big(s).name.length)))) { open(s, l, 1); i++; continue; }
      // gather a chunk of non-blank lines
      let j = i; const c = [];
      while (j < L.length && L[j].trim() && !banner(L[j]) && !(j > i && isRule(L[j]) && !artLine(L[j - 1] || ''))) c.push(L[j++]);
      if (!c.length) { i++; continue; }
      const sold = shop(c); if (sold) { cur().blocks.push(...sold); i = Math.max(j, i + 1); continue; }
      const n = c.filter(artLine).length, prev = cur().blocks[cur().blocks.length - 1];
      const joins = prev && prev.kind === 'art' && prev.end >= i - 2;
      if (c.length >= 3 && n / c.length >= .5 || joins && n / c.length >= .5) {
        if (joins) { prev.text += '\n'.repeat(i - prev.end + 1) + c.join('\n'); prev.end = j - 1; }
        else cur().blocks.push({ kind: 'art', text: c.join('\n'), end: j - 1 });
      } else {
        let buf = [], li;
        const flush = () => { if (buf.length) cur().blocks.push({ kind: 'step', text: clean(buf.join(' ')), raw: buf.length > 1 ? buf.join('\n') : undefined, li }); buf = []; li = undefined; };
        const short = c.length > 2 && !c.some(x => LIST.test(x)) && c.every(x => x.trim().length < 44);
        for (const x of c) {
          if (LIST.test(x)) { flush(); li = x.match(LIST)[0].trim(); buf.push(x.replace(LIST, '')); }
          else { if (short) flush(); buf.push(x.trim()); }
        }
        flush();
      }
      i = Math.max(j, i + 1);
    }
    return finish(out);
  }
  const MAPPY = /(^|[^a-z])(maps?|floor ?plan|dungeon layout)([^a-z]|$)/i;
  /* A table keeps its rows, so the reader can draw it to fit. Its text is for searching. */
  const table = (rows, head) => ({ kind: 'table', rows, ...(head ? { head: true } : {}), text: rows.map(r => r.join('   ')).join('\n') });
  function grid(t) {            // rows of cells, with cells that span several rows repeated in each
    const R = [], span = []; [...t.rows].forEach(r => { const o = []; let c = 0; const fill = () => { while (span[c] && span[c].n > 0) { o[c] = span[c].t; span[c].n--; c++; } };
      for (const x of r.cells) { fill(); const t = clean([...x.childNodes].map(n => n.textContent).join(' ')); if (x.rowSpan > 1) span[c] = { n: Math.min(x.rowSpan, 200) - 1, t }; o[c++] = t; for (let k = 1; k < Math.min(x.colSpan, 20); k++) o[c++] = ''; } fill(); if (o.some(Boolean)) R.push(Array.from(o, x => x || '')); });
    const w = Math.max(0, ...R.map(r => r.length)), used = Array.from({ length: w }, (_, i) => R.some(r => r[i])); return R.map(r => Array.from({ length: w }, (_, i) => r[i] || '').filter((_, i) => used[i]));
  }
  /** Is this drawing a map, or a table and other text laid out in columns? */
  function isMap(t) {
    const L = t.split('\n').filter(l => l.trim()), rule = l => /^[\s|+\-=_*~#.o:]+$/.test(l) && /[-=_*~#]{4}/.test(l) && !/[-=_*~#]\s{3,}[-=_*~#|]/.test(l.trim()), D = L.filter(l => !rule(l)); if (L.length < 4 || D.length < 2) return false;
    const say = D.filter(l => /[A-Za-z0-9]{2}/.test(l)), wall = D.length - say.length; if (wall / D.length > .3) return true;
    const cut = say.map(l => { const at = []; for (const m of l.matchAll(/(^\s*\|?\s*|\s{2,}|\s*\|\s*)(?=[^\s|])/g)) at.push(m.index + m[0].length); return at; });
    const n = {}; cut.forEach(a => a.slice(1).forEach(p => n[p] = (n[p] || 0) + 1)); const lined = Math.max(0, ...Object.values(n)) / say.length;
    const ink = D.join('').replace(/\s/g, ''), sym = (ink.match(/[|_\/\\<>=+*#~^`{}\[\]\u2500-\u25ff-]/g) || []).length / ink.length;
    return lined >= .6 ? sym > .5 : sym > .28 || wall > 1 && sym > .15;
  }
  function html(src) {
    const d = new DOMParser().parseFromString(src, 'text/html');
    d.querySelectorAll('script,style,nav,footer,aside,form,noscript,iframe').forEach(e => e.remove());
    // Notices and link boxes that wikis put around an article. Credits to other sites stay.
    d.querySelectorAll('.noprint,.messagebox,.ambox,.metadata,.navbox,.toccolours,.toc,#toc,.mw-editsection').forEach(e => { if (!/originally written|substantial amount/i.test(e.textContent)) e.remove(); });
    // Strips of page links: "Part 1 2 3 4 5".
    d.querySelectorAll('p,td').forEach(e => { const A = [...e.querySelectorAll('a')]; if (A.length > 4 && e.textContent.length < 400 && A.filter(a => a.textContent.trim().length < 4).length >= A.length * .7) e.remove(); });
    d.querySelectorAll('table').forEach(e => { if (e.rows.length < 3 && e.textContent.length < 600 && /printable version of|has related information at|requests that more images|development stages/i.test(e.textContent)) e.remove(); });
    const out = [{ title: 'Start', blocks: [] }];
    const add = (kind, t, li) => { if (t.trim()) out[out.length - 1].blocks.push({ kind, text: t, li }); };
    const BLOCK = 'img,h1,h2,h3,h4,p,li,pre,table,div,section,article,ul,ol,blockquote,dl,dt,dd';
    const pic = n => { const src = n.getAttribute('src') || '', w = +n.getAttribute('width') || 0; if (/^data:image\/(png|jpe?g|gif|webp)/i.test(src)) out[out.length - 1].blocks.push({ kind: 'img', src, text: clean(n.alt || ''), ...(MAPPY.test(n.alt + ' ' + n.title) ? { map: true } : {}), ...(w ? { w } : {}), ...(/\b(logo(type)?|wordmark|box ?art|cover art)\b/i.test(n.alt + ' ' + n.title) ? { deco: true } : {}) }); };
    // Text as runs, remembering what is bold and where lines break.
    const BOLD = /^(B|STRONG)$/, runs = (el, bold = false) => { const on = bold || BOLD.test(el.tagName) || el.hasAttribute && el.hasAttribute('data-b'); return [...el.childNodes].flatMap(n => n.nodeType === 3 ? [{ t: n.data.replace(/\s+/g, ' '), b: on }] : n.nodeType !== 1 ? [] : n.tagName === 'BR' ? [{ br: 1 }] : runs(n, on)); };
    const titled = (t, b) => b && letters(t) >= 3 && t.length <= 60 && !/[.!?,;]$/.test(t);
    const names = new Set(); d.querySelectorAll('b,strong,[data-b]').forEach(e => { const t = clean(e.textContent); if (t.length <= 60 && letters(t) >= 3 && !/[.!?,;]$/.test(t)) names.add(t); });
    /* One paragraph. Bold lines that open it are headings, as in "ACT 1: Snatch". Bold words followed by text on the same line, as in "Tip: ...", are not. */
    function para(R, li, el) {
      const cell = el && el.closest('td,th'), boxed = !!cell && cell.textContent.length < 1500;      // bold words in a small box are a label, not a chapter
      const lines = [[]]; R.forEach(r => r.br ? lines.push([]) : lines[lines.length - 1].push(r));
      const L = lines.map(l => ({ t: clean(l.map(r => r.t).join('')), b: l.some(r => r.b && r.t.trim()) && l.every(r => r.b || !r.t.trim()) }));
      let i = 0; const empty = l => !l.t, last = () => { let k = L.length - 1; while (k >= 0 && empty(L[k])) k--; return k; };
      let buf = []; const put = () => {
        if (!buf.length) return; const T = buf.map(l => l.t), long = T.slice(0, -1).filter(t => t.length > 58 && t.length < 90).length;
        if (T.length > 2 && long >= (T.length - 1) * .7 && !T.some(t => LIST.test(t))) add('step', T.join(' '), li); else T.forEach(t => { const m = !li && t.match(LIST); add('step', m ? t.slice(m[0].length) : t, m ? m[0].trim() : li); }); buf = []; };
      const end = last(); for (; i <= end; i++) { const l = L[i]; if (empty(l)) { put(); continue; }
        if (!li && !boxed && titled(l.t, l.b) && !buf.length && (big(l.t) || names.size > 2) && !LIST.test(l.t)) { const t = l.t.replace(/\s*:$/, ''), b = big(t); out.push({ title: t, blocks: [], lv: b ? 4.5 : 5, h: 1 }); continue; }
        buf.push(l); }
      put();
    }
    (function walk(el) {
      let loose = [];
      const flush = () => { para(loose, undefined, el); loose = []; };
      for (const n of el.childNodes) {
        if (n.nodeType === 3) { loose.push({ t: n.data.replace(/\s+/g, ' ') }); continue; }
        if (n.nodeType !== 1) continue;
        const k = n.tagName;
        if (/^H[1-4]$/.test(k)) { flush(); if (clean(n.textContent) && !/^\W*(back to|return to|go to|next|previous|continue to) .{0,40}(page|chapter|index|contents|top|menu)\b/i.test(clean(n.textContent))) out.push({ title: clean(n.textContent), blocks: [], lv: +k[1], h: 1 }); }
        else if (k === 'PRE') { flush(); for (const s of text(n.textContent)) { if (s.title !== 'Start') out.push({ ...s, blocks: [] }); out[out.length - 1].blocks.push(...s.blocks); } }
        else if (k === 'TABLE') {
          flush(); const R = grid(n), wide = Math.max(0, ...R.map(r => r.length)), cells = [...n.rows].flatMap(r => [...r.cells]);
          // Boxes drawn with a table, such as a boss's name over its strategy, are just text. So is anything holding lists or pictures as its main part.
          if (wide < 2 || R.length < 2 && cells.some(c => c.textContent.length > 60) || cells.some(c => c.querySelector('table,ul,ol,h1,h2,h3,h4') && c.textContent.length > 250)) { [...n.rows].forEach(r => [...r.cells].forEach(walk)); if (n.caption) add('step', clean(n.caption.textContent)); }
          else { const first = n.rows[0] && [...n.rows[0].cells], head = R.length > 1 && !!first && first.length > 1 && (first.every(c => c.tagName === 'TH') || !!n.tHead); if (R.length) out[out.length - 1].blocks.push(table(R, head)); n.querySelectorAll('img').forEach(pic); }
        }
        else if (k === 'IMG') { if (/^data:image/i.test(n.getAttribute('src') || '')) { flush(); pic(n); } }
        else if (k === 'BR') loose.push({ br: 1 });
        else if (n.matches(BLOCK)) { flush(); n.querySelector(BLOCK) ? walk(n) : para(runs(n), k === 'LI' ? n.parentElement.tagName === 'OL' ? [...n.parentElement.children].indexOf(n) + 1 + '.' : '-' : undefined, n); }
        else if (n.querySelector(BLOCK)) { flush(); walk(n); }
        else loose.push(...runs(n));
      }
      flush();
    })(d.body);
    return finish(out);
  }
  // Titles in guides often shout and carry search codes: "DAZIL SHOPS: [SH02]" becomes "Dazil Shops".
  const SMALL = /^(a|an|and|at|by|for|from|in|of|on|or|the|to|with|vs)$/i, KEEP = /^([IVX]+|[^AEIOUY]+|HP|MP|EXP|AP|EP|FAQ|NPC|USA|II?I?[A-Z])$/;
  function tidy(t) {
    let r = t.replace(/\s*[[({<](?=[^\])}>]*\d|[A-Z]{3,6}[\])}>])[A-Z0-9_.\-]{2,9}[\])}>]\s*$/, '').replace(/[\s:;,-]+$/, '').trim(); if (letters(r) < 3) return t;
    if (r === r.toUpperCase() && (letters(r) >= 4 || /^(ACT|DAY)\b/.test(r))) r = r.split(' ').map((w, i, all) => { const c = w.replace(/[^A-Za-z0-9]/g, ''); return KEEP.test(c) && c.length < 5 ? w : SMALL.test(c) && all.slice(0, i).some(x => /[A-Z]{2}/.test(x)) ? w.toLowerCase() : w.toLowerCase().replace(/(^|[^a-z\u00e0-\u00ff'\u2019])([a-z\u00e0-\u00ff])/g, (m, a, b) => a + b.toUpperCase()); }).join(' ');
    return r.replace(/^(ACT|CHAPTER|PART|DIS[CK]|EPISODE|DAY|MISSION)(?= )/, w => w[0] + w.slice(1).toLowerCase());
  }
  function finish(out) {
    // A heading with nothing under it but smaller headings gives its name and rank to the first of those.
    let up = null; const r = out.filter(s => {
      if (!s.blocks.length) { if (s.h && (!up || s.lv <= up.lv || big(s.title) && !big(up.title))) up = s; return false; }
      if (up && s.h && s.lv > up.lv) { s.part = s.part || up.title; s.lv = up.lv; } up = null; return true;
    });
    r.forEach(s => s.blocks.forEach(b => {
      delete b.end;
      if (b.kind === 'art') { const l = b.text.split('\n'), m = Math.min(...l.filter(x => x.trim()).map(x => x.search(/\S/))); b.text = l.map(x => x.slice(m)).join('\n').replace(/\s+$/, ''); }
      if (b.kind === 'art' && s !== r[0] && isMap(b.text) || b.kind === 'art' && s === r[0] && s.title !== 'Start' && isMap(b.text)) b.map = true;      // drawings before the first heading are logos
      if (b.kind === 'step' && WARN.test(b.text)) b.warn = true;
      if (!b.li) delete b.li;
    }));
    r.forEach(s => {
      // Only lists the author made for ticking off get checkboxes: ones drawn with empty boxes, or under a "Checklist" heading. Guessing made pages look different for no visible reason.
      const L = s.blocks; for (let i = 0; i < L.length; i++) {
        if (!L[i].li) continue; let j = i; while (j < L.length && L[j].li) j++; const run = L.slice(i, j), box = run.some(b => /^[[(]/.test(b.li));
        if (box || DOLIST.test(s.title)) run.forEach(b => { if (!box || /^[[(]/.test(b.li)) b.todo = true; });
        i = j;
      }
      const t = tidy(s.title); if (t !== s.title) { s.full = s.full || s.title; s.title = t; }
      if (s.part) s.part = tidy(s.part); if (s.tail) s.tail = tidy(s.tail); delete s.bare;
    });
    return r.length ? r : [{ title: 'Start', blocks: [{ kind: 'step', text: 'This file has no readable text.' }] }];
  }
  /* Pages: what is read in one go. An act or chapter is one page with its smaller headings inside, however many there are.
     Without those, small headings stay on the page of the bigger heading above them unless that would get long. */
  const BACK = /\b(contents|version|history|credits?|legal|copyright|disclaimer|faqs?|questions|thanks|contact|appendi\w+|items?|weapons?|armou?r|equipment|bestiary|enem(?:y|ies)|shops?|secrets?|side ?-?quests?|cheats?|codes?|characters?|lists?|passwords?|trivia|glossary|tips)\b/i;
  function pages(L) {
    const n = L.length, size = L.map(s => s.blocks.reduce((a, b) => a + (b.text || '').length, 0)), lv = L.map(s => s.lv || 1), nm = L.map(s => big(s.part || '') || big(s.full || '') || big(s.title));
    // Numbered chapters outrank the shops and bosses between them, and roman numerals outrank both.
    const own = s => s.tail || s.title, dig = L.map(s => !s.h && /^\d{1,3}[.)]?\s/.test(own(s))), rom = L.map(s => !s.h && /^[IVX]+[.)]\s/.test(s.part || s.title));
    if (dig.filter(Boolean).length > 4) { let on = false; L.forEach((s, i) => { if (dig[i]) on = true; else if (on && !rom[i] && !nm[i] && !BACK.test(s.title.replace(/.*\bshops?\b.*/i, ''))) lv[i] = Math.max(lv[i], 1.6); else if (!dig[i]) on = false; }); }
    if (rom.filter(Boolean).length > 2) L.forEach((s, i) => { if (rom[i]) lv[i] = .5; });
    const by = {}; nm.forEach((b, i) => { if (b) (by[b.word] = by[b.word] || []).push(i); });
    const kinds = Object.keys(by).map(w => {
      let I = by[w]; const to = k => k + 1 < I.length ? I[k + 1] : n;
      I = I.filter((s, k) => !(size.slice(s, to(k)).reduce((a, b) => a + b, 0) < 250 && I.slice(k + 1).some(j => nm[j].no === nm[s].no)));      // the contents list at the top
      return I;
    }).filter(I => new Set(I.map(i => nm[i].no)).size > 1).sort((a, b) => a.length - b.length);
    const major = new Map(); kinds.forEach((I, k) => I.forEach(i => major.set(i, k - kinds.length)));      // Disc above Chapter above everything else
    if (kinds.length) {
      const top = -kinds.length, first = Math.min(...major.keys()), end = Math.max(...kinds[0]); let open = -1, back = false;
      for (let i = 0; i < n; i++) {
        if (major.has(i)) { open = i; continue; }
        if (END.test(L[i].title)) { major.set(i, top); open = i; continue; }
        if (i > end && !back && lv[i] <= 1.01 && (BACK.test(L[i].title) || rom[i])) back = true;
        if (open >= 0 && (back && lv[i] <= 1.01 || L[i].h && lv[i] < (L[open].lv || 1))) lv[i] = top;
      }
      major.forEach((v, i) => lv[i] = v);
    }
    const out = [], add = (from, to, under, inner) => { const s = L[from], name = major.has(from) && nm[from], whole = to > from + 1; out.push({ from, to, title: (whole && s.part && !(inner && s.tail) ? s.part : inner && s.tail || s.title).replace(/^[^.!?]{0,60}?\bwalkthrough\W+(?=\w)/i, '').replace(name && !inner ? /^[IVX]+[.)]\s+(?=\w{3})|\s+walkthrough$/gi : /^$/, ''), big: name ? tidy(name.name).replace(/^.{0,60}?\bwalkthrough\W+(?=\w)/i, '') : '', under }); };
    const walk = (a, b, under) => { for (let i = a; i < b;) {
      let j = i + 1, t = size[i]; while (j < b && lv[j] > lv[i]) t += size[j++];
      if (t <= (major.has(i) ? 12e4 : 2e4)) add(i, j, under); else { const top = major.has(i) ? (L[i].part || L[i].title).replace(/^[IVX]+[.)]\s+/, '').replace(/\s+walkthrough$/i, '') : under; let k = i + 1;
        if (L[i].tail) { while (k < j && lv[k] >= 1.6) k++; }      // "Disc One" with "1. Lahan" right under it: that is Lahan's page
        add(i, k, L[i].tail ? top : under, !!L[i].tail); walk(k, j, top); }
      i = j;
    } };
    walk(0, n, '');
    // A scrap under a plain capitals line is not worth a page turn.
    const r = []; out.forEach(p => { const q = r[r.length - 1]; if (q && !major.has(p.from) && L[p.from].lv === 2 && !L[p.from].h && size.slice(p.from, p.to).reduce((a, b) => a + b, 0) < 400 && size.slice(q.from, q.to).reduce((a, b) => a + b, 0) < 2e4 && L[q.from].title !== 'Start') q.to = p.to; else r.push(p); });
    return r;
  }
  const STOP = new Set('the a an of in at to and on part chapter section'.split(' '));
  // One-word titles too common to prove where the player is.
  const VAGUE = new Set('start intro introduction items item boss bosses level levels time times lives stage world game end ending map maps shop shops story menu controls faq walkthrough credits version contents weapons enemies tips secrets'.split(' '));
  const words = s => s.toLowerCase().replace(/[\u2019']/g, '').replace(/[^\p{L}\p{N}]+/gu, ' ').split(' ').filter(w => w && !STOP.has(w));
  // Which section matches what the game says the player is doing? Returns an index or -1.
  function match(place, sections, from = 0) {
    const p = new Set(words(place)); let best = -1, top = 0;
    sections.forEach((s, i) => {
      const t = words(s.title).filter((w, n, a) => !(n === 0 && a.length > 1 && /^\d+$|^[ivx]+$/.test(w)));   // drop "3." or "IV."
      if (!t.length || t.length === 1 && (VAGUE.has(t[0]) || t[0].length < 4)) return;
      const cover = t.filter(w => p.has(w)).length / t.length; if (cover < .75) return;
      const v = cover * Math.min(3, t.length) - Math.abs(i - from) * .001;
      if (v > top) { top = v; best = i; }
    });
    return best;
  }
  // Is a ROM or service title the same game as a library entry? Numbers must agree, so II never matches III.
  const ROMAN = { ii: '2', iii: '3', iv: '4', v: '5', vi: '6', vii: '7', viii: '8', ix: '9', xi: '11', xii: '12' };
  const title = s => new Set(words(s.normalize('NFD').replace(/\p{M}/gu, '').replace(/[([][^)\]]*[)\]]/g, ' ').replace(/\.[a-z0-9]{2,4}$/i, '').replace(/_/g, ' ')).map(w => ROMAN[w] || w));
  function sameGame(a, b) {
    const x = title(a), y = title(b); if (!x.size || !y.size) return false;
    const num = s => [...s].filter(w => /^\d+$/.test(w)).sort().join();
    if (num(x) !== num(y)) return false;
    const small = x.size <= y.size ? x : y, big = small === x ? y : x, hit = [...small].filter(w => big.has(w)).length;
    return hit === small.size && (small.size > 1 || big.size === 1 || [...small][0].length > 5);
  }
  // The blocks that best answer a query, best first. Rare words count for more, and near-misses such as plurals still count.
  const COMMON = new Set('where what when who how why is are do does did can i you my me it this that get find go for with from have has need use there then any all be was were will should would could as if but not or so up out into your his her its they them their'.split(' '));
  const stem = w => w.length > 4 ? w.replace(/(ies|es|s|ing|ed)$/, '') : w;
  function rank(query, sections, max = 8, upto = Infinity) {
    const q = [...new Set(words(query).filter(w => !COMMON.has(w)).map(stem))]; if (!q.length) return [];
    const docs = []; sections.forEach((s, i) => { if (i > upto) return; const t = words(s.title).map(stem); s.blocks.forEach((b, n) => { if (b.text) docs.push({ s: i, n, w: words(b.text.slice(0, 4000)).map(stem), t }); }); });
    const idf = {}; q.forEach(w => { const d = docs.filter(x => x.w.includes(w) || x.t.includes(w)).length; idf[w] = d ? Math.log(1 + docs.length / d) : 0; });
    return docs.map(d => ({ s: d.s, n: d.n, v: q.reduce((a, w) => { const c = d.w.filter(x => x === w).length; return a + idf[w] * (c ? 1 + Math.min(c - 1, 3) * .2 : 0) + (d.t.includes(w) ? idf[w] * .5 : 0); }, 0) / (1 + d.w.length / 400) }))
      .filter(d => d.v > 0).sort((a, b) => b.v - a.v).slice(0, max);
  }
  // Guides the app builds itself (spreadsheets, translations) are stored as sections already.
  function json(src) { return finish(JSON.parse(src).map(s => ({ title: String(s.title || 'Start'), ...(+s.lv ? { lv: +s.lv } : {}), ...(s.h ? { h: 1 } : {}), ...(typeof s.part === 'string' ? { part: s.part } : {}), ...(typeof s.tail === 'string' ? { tail: s.tail } : {}), blocks: (s.blocks || []).filter(b => b && typeof b.text === 'string' && (b.kind !== 'table' || Array.isArray(b.rows) && b.rows.every(Array.isArray)) && /^(step|art|img|table)$/.test(b.kind) && (b.kind !== 'img' || /^data:image\/(png|jpe?g|gif|webp)/i.test(b.src || ''))).map(b => b.kind === 'table' ? table(b.rows.map(r => r.map(c => String(c ?? ''))), !!b.head) : ({ kind: b.kind, text: b.text, src: b.src, ...(b.map ? { map: true } : {}), ...(+b.w ? { w: +b.w } : {}), ...(b.deco ? { deco: true } : {}), li: typeof b.li === 'string' ? b.li.slice(0, 4) : undefined })) }))); }
  // A spreadsheet becomes one section per sheet, each holding its table. Takes the unzipped files as text.
  function xlsx(files) {
    const xml = s => new DOMParser().parseFromString(s, 'application/xml'), all = (d, t) => [...d.getElementsByTagNameNS('*', t)];
    const shared = files['xl/sharedStrings.xml'] ? all(xml(files['xl/sharedStrings.xml']), 'si').map(x => all(x, 't').map(t => t.textContent).join('')) : [];
    const rel = {}; all(xml(files['xl/_rels/workbook.xml.rels'] || '<a/>'), 'Relationship').forEach(r => rel[r.getAttribute('Id')] = r.getAttribute('Target').replace(/^\/?(xl\/)?/, 'xl/'));
    const col = r => [...r.replace(/\d/g, '')].reduce((a, c) => a * 26 + c.charCodeAt(0) - 64, 0) - 1;
    return all(xml(files['xl/workbook.xml']), 'sheet').map(sh => {
      const f = files[rel[sh.getAttributeNS('http://schemas.openxmlformats.org/officeDocument/2006/relationships', 'id')]]; if (!f) return null;
      const rows = all(xml(f), 'row').slice(0, 3000).map(r => { const o = []; all(r, 'c').forEach((c, i) => { const v = all(c, 'v')[0], t = c.getAttribute('t'), k = c.getAttribute('r') ? col(c.getAttribute('r')) : i; if (k > 60) return; o[k] = (t === 's' ? shared[+v?.textContent] : t === 'inlineStr' ? all(c, 't').map(x => x.textContent).join('') : t === 'b' ? (v?.textContent === '1' ? 'Yes' : 'No') : v?.textContent) || ''; }); return Array.from(o, x => clean(x || '')); }).filter(r => r.some(Boolean));
      if (!rows.length) return null; const n = Math.max(...rows.map(r => r.length)), full = rows.map(r => Array.from({ length: n }, (_, i) => r[i] || '')), head = n > 1 && rows.length > 1 && full[0].filter(Boolean).length > n / 2 && full[0].every(c => !/^[\d.,%-]+$/.test(c)), out = [], from = head ? 1 : 0;
      for (let i = from; i < rows.length; i += 60) out.push(table([...(head ? [full[0]] : []), ...full.slice(i, i + 60)], head));
      return { title: sh.getAttribute('name') || 'Sheet', blocks: out };
    }).filter(Boolean);
  }
  return { text, html, json, xlsx, pages, big, isMap, match, sameGame, rank, words, title, tidy, REF, COMMON };
})();
if (typeof module !== 'undefined') module.exports = Parse;

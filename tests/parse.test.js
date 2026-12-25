const test = require('node:test'), assert = require('node:assert'), fs = require('fs'), path = require('path');
const P = require('../web/parse.js');
const SAMPLE = fs.readFileSync(path.join(__dirname, '../web/sample.js'), 'utf8').match(/const SAMPLE = `([\s\S]*?)`;/)[1];
const titles = r => r.map(s => s.title);
const RULE = '='.repeat(60);

test('sample guide splits into its four areas', () => {
  const r = P.text(SAMPLE);
  assert.deepEqual(titles(r), ['Saltlight Harbor', 'Mosswood', 'Tidal Cave', 'Lighthouse']);
  const map = r[0].blocks.find(b => b.kind === 'art').text.split('\n');
  assert.match(map[0], /_{8,}.*N$/, 'top edge of the map is kept');
  assert.match(map[map.length - 1], /S: Shop.*D: Pier/);
});
test('the same banner above and below a map makes one section', () => {
  const b = 'o>---< Town of Brill >-----------------------------<o', u = '_'.repeat(55);
  const r = P.text([u, b, u, '', '   ____', '  |    |   D: Dock', '  |____|   G: Gifts', '', u, b, u, '', 'Head north.'].join('\n'));
  assert.deepEqual(titles(r), ['Town of Brill']);
  assert.deepEqual(r[0].blocks.map(x => x.kind), ['art', 'step']);
});
test('numbered headings, wrapped list items and stat tables', () => {
  const r = P.text([RULE, '  2.1  Granite Pass', RULE, '1. Go up the ladder.', '2. Push the block left, then', '   push it down.', '', 'HP: 400     Weak: Fire', 'EXP: 90     Gold: 200', 'Steal: Ore  Drop: None'].join('\n'));
  assert.equal(r[0].title, '2.1 Granite Pass');
  assert.deepEqual(r[0].blocks.map(b => b.text).slice(0, 2), ['Go up the ladder.', 'Push the block left, then push it down.']);
  assert.equal(r[0].blocks[2].kind, 'art');
});
test('ordinary prose is not mistaken for headings or maps', () => {
  const r = P.text('The cave is dark. You will need a lamp - buy one\nfrom the shop (it costs 20 shells) before going in.\n\nIt isn\'t far.\n');
  assert.equal(r.length, 1); assert.deepEqual(r[0].blocks.map(b => b.kind), ['step', 'step']);
});
test('missable warnings', () => {
  const w = t => !!P.text(t)[0].blocks[0].warn;
  assert.ok(w('This is your only chance to get the sword.')); assert.ok(w("You can't come back here later.")); assert.ok(!w('Go north and open the chest.'));
});
test('windows and old mac line endings, tabs, empty files', () => {
  assert.equal(P.text('One.\r\n\r\nTwo.')[0].blocks.length, 2); assert.equal(P.text('One.\r\rTwo.')[0].blocks.length, 2);
  assert.match(P.text('')[0].blocks[0].text, /no readable text/);
});
test('large guides parse quickly', () => {
  const t = Date.now(); P.text(SAMPLE.repeat(600)); assert.ok(Date.now() - t < 4000, `${Date.now() - t} ms`);
});
test('places match sections without false hits', () => {
  const S = ['Start', 'IV. Kolima Forest', '3. Mercury Lighthouse', 'Venus Lighthouse', 'Items', 'World 1-2', 'Boss'].map(title => ({ title }));
  const m = w => P.match(w, S);
  assert.equal(m('Isaac is exploring Kolima Forest, Lv 12'), 1);
  assert.equal(m('In Venus Lighthouse | 4 Djinn'), 3); assert.equal(m('In Mercury Lighthouse'), 2);
  assert.equal(m('Mario in World 1-2, 3 lives'), 5);
  for (const w of ['Title screen', 'Holding 3 items', 'Fighting a boss', 'World 2-3, 4 lives', '']) assert.equal(m(w), -1, w);
});
test('game names match across ROM names and titles', () => {
  const y = [['Golden Sun (USA, Europe).gba', 'Golden Sun'], ['Final Fantasy VI (USA)', 'Final Fantasy 6'], ['Legend_of_Zelda_The_Majoras_Mask', "The Legend of Zelda: Majora's Mask"], ['Metroid', 'Metroid']];
  const n = [['Golden Sun - The Lost Age (USA)', 'Golden Sun 2'], ['Final Fantasy IV', 'Final Fantasy VI'], ['Mega Man 2', 'Mega Man'], ['Tetris', 'Zelda']];
  y.forEach(([a, b]) => assert.ok(P.sameGame(a, b), a)); n.forEach(([a, b]) => assert.ok(!P.sameGame(a, b), a));
});

test('ranking finds the step that answers a question', () => {
  const S = P.text(SAMPLE), top = q => { const r = P.rank(q, S, 3)[0]; return r ? S[r.s].blocks[r.n].text : ''; };
  assert.match(top('where do I get the moss key?'), /owl drops the Moss Key/); assert.match(top('how to beat Lampjaw'), /Old Lampjaw/); assert.match(top('lever order'), /lever/i);
  assert.deepEqual(P.rank('where is the', S), []); assert.ok(P.rank('glass eye', S, 9, 0).every(r => r.s === 0), 'stays within reached sections');
});
test('built guides are validated', () => {
  const r = P.json(JSON.stringify([{ title: 'A', blocks: [{ kind: 'step', text: 'Go.' }, { kind: 'script', text: 'x' }, { kind: 'img', text: '', src: 'https://x/y.png' }] }]));
  assert.equal(r[0].blocks.length, 1);
});
const SHOPS = [RULE, 'DAZIL SHOPS: [SH02]', RULE, '', 'The town in the desert has three shops, and the prices are fair. Come back', 'after the attack for a better selection.', '', '- Leather Vest, 100G', '- Iron Vest, 450G', '- Aquasol S, 10G', '',
  RULE, 'AVEH DESERT [WT05]', RULE, '', 'You wake up beside your machine. The desert is large but there is only one', 'way out of it.', '', '1. Walk east until you see the rocks.', '2. Talk to the old man twice.', '3. Buy the Iron Vest.', '', '[ ] Chest by the gate', '[ ] 200G under the bed', '',
  RULE, 'VERSION HISTORY', RULE, '', '1. Fixed the maps', '2. Open to corrections'].join('\n');
test('finds chapters however a text guide draws its headings', () => {
  const R = c => c.repeat(70), H = [t => `${R('=')}\n ${t.toUpperCase()}   [WT04]\n${R('=')}`, t => `+${R('-')}+\n|${(' ' + t).padEnd(70)}|\n+${R('-')}+`, t => `1.2 ${t}\n${'-'.repeat(t.length + 4)}`, t => `${R('*')}\n          *** ${t} ***\n${R('*')}`, t => `3. ${t.toUpperCase()}        (CST3)\n${R('=')}`, t => `[CST3] -- ${t} ${R('-').slice(20)}`, t => `${R('#')}\n##   ${t.toUpperCase().padEnd(60)}  ##\n${R('#')}`, t => `~~~~~~~~ ${t} ~~~~~~~~`];
  for (const h of H) { const r = P.text(['The Castle', 'Snowy Tower'].map(t => h(t) + '\n\nWalk to the gate and wait for the guard to leave. Then go in and take the\nstairs on the left.').join('\n\n\n')); assert.deepEqual(titles(r).filter(t => t !== 'Start').map(t => t.replace(/^[\d.]+ /, '')), ['The Castle', 'Snowy Tower'], h('The Castle')); }
  const map = P.text('Go in.\n\n+------------------------------+\n|   Shop  |   Inn   |   Gate   |\n|         |         |          |\n+------------------------------+\n\nLeave.'); assert.equal(map.length, 1, 'a map is not a heading'); assert.equal(map[0].blocks[1].kind, 'art');
});
test('only checklists the author made get checkboxes', () => {
  const r = P.text(SHOPS), todo = s => s.blocks.filter(b => b.todo).map(b => b.text);
  assert.deepEqual(titles(r), ['Dazil Shops', 'Aveh Desert', 'Version History']); assert.equal(r[0].full, 'DAZIL SHOPS: [SH02]');
  assert.deepEqual(todo(r[0]), [], 'prices are not chores'); assert.equal(r[0].blocks.filter(b => b.li).length, 3);
  assert.deepEqual(todo(r[1]), ['Chest by the gate', '200G under the bed'], 'numbered steps read the same as everywhere else');
  assert.deepEqual(todo(r[2]), []); assert.equal(todo(P.text('Go north.\n\nTake the key.')[0]).length, 0, 'paragraphs are for reading');
});
test('an act or chapter is one page, however its headings are drawn', () => {
  const body = n => Array.from({ length: n }, (_, i) => `Walk up to the desk and look at the monitor, then ask about the case. Go\nback outside and wait for call number ${i}.`).join('\n\n'), places = ['Junk Yard', 'Old Factory', 'Hospital', 'Kitchen'];
  for (const word of ['Act', 'Chapter', 'Disc']) for (const [A, Q, gap] of [[a => `${RULE}\n${a.toUpperCase()}\n${RULE}`, p => p.toUpperCase()], [a => a.toUpperCase(), p => `${RULE}\n ${p}\n${RULE}`], [a => a, p => p + '\n' + '-'.repeat(p.length)], [a => a + ':', p => p.toUpperCase(), '\n'], [a => `---=== ${a} ===---`, p => `---=== ${p} ===---`]]) {
    const L = P.text([`${RULE}\nCONTENTS\n${RULE}\n\n1. Intro\n2. ${word} 1\n3. ${word} 2\n\n${word} 1\n\n${word} 2\n\n${word} 3`, `${RULE}\nINTRODUCTION\n${RULE}\n\n${body(1)}`, ...[1, 2, 3].map(n => A(`${word} ${n}`) + (gap || '\n\n') + body(1) + '\n\n' + places.map(p => Q(p) + '\n\n' + body(4)).join('\n\n')), `${RULE}\nCREDITS\n${RULE}\n\nThanks to everyone who wrote in about this one.`].join('\n\n\n'));
    assert.deepEqual(P.pages(L).map(p => [p.title.replace(':', ''), p.to - p.from]), [['Contents', 1], ['Introduction', 1], [word + ' 1', 5], [word + ' 2', 5], [word + ' 3', 5], ['Credits', 1]], A(word));
  }
  assert.equal(P.pages(P.text(SAMPLE)).length, 4, 'guides without acts keep their own headings'); assert.equal(P.text('In the castle.\n\nAct 2 of the play is on. Act 3 follows.\n\nPart of the wall is loose.').length, 1);
  assert.equal(P.big('Part of the wall'), null); assert.equal(P.big('Chapter IV: The Tower').no, 4); assert.equal(P.big('Disc 1 of 2'), null);
});
test('maps are told apart from tables, boxes and move lists', () => {
  const maps = ['      ____________\n     |            |\n     |  Net loft  |\n     |____  ______|\n          ||\n  ________||_____', '+---+---+---+---+\n| A |   | S |   |\n+---+---+---+ B |\n|   |   |   |   |\n+---+---+---+---+', '  [1F]\n  [A]--[B]--[C]\n        |    |\n       [D]--[E]--[Boss]\n        |\n      [Start]', '#########################\n#   C   #       #   K   #\n#       D       D       #\n####D########D###########\n#   S   #       #   B   #\n#########################'];
  const not = ['HP: 400     Weak: Fire\nEXP: 90     Gold: 200\nSteal: Ore  Drop: None', 'Item           Price   Effect\n----------------------------\nPotion         50 G    Heals 50\nHi-Potion      300 G   Heals 200', '+------------+-------+--------+\n| Weapon     | Price | Attack |\n+------------+-------+--------+\n| Iron Sword | 400   | 12     |\n| Mythril    | 1200  | 28     |\n+------------+-------+--------+', 'o----------------------------------o\n| BOSS: Old Lampjaw                |\n| HP: 3400   EXP: 500   Gold: 900  |\n| Weak: Light                      |\no----------------------------------o', 'P = Punch      K = Kick\nF = Forward    B = Back\nFireball       D, DF, F + P\nUppercut       F, D, DF + P'];
  maps.forEach(m => assert.ok(P.isMap(m), m)); not.forEach(m => assert.ok(!P.isMap(m), m));
  const j = P.json(JSON.stringify([{ title: 'A', blocks: [{ kind: 'table', text: '', rows: [['Item', 'Price'], ['Rope', 40]], head: true }, { kind: 'table', text: 'x', rows: 'no' }] }])); assert.equal(j[0].blocks.length, 1); assert.equal(j[0].blocks[0].text, 'Item   Price\nRope   40');
});
test('titles are tidied without losing meaning', () => {
  for (const [a, b] of [['THE TOWER OF BABEL [WT-14]', 'The Tower of Babel'], ['IV. KISLEV', 'IV. Kislev'], ['Items (Disc 2)', 'Items (Disc 2)'], ['Mosswood', 'Mosswood'], ["DAN'S HOUSE:", "Dan's House"], ['HP AND EP', 'HP and EP'], ['Boss: Redrum', 'Boss: Redrum']]) assert.equal(P.tidy(a), b);
});
test('finds your place from what the game shows', () => {
  global.Parse = P; const L = require('../web/locate.js'), G = P.text(SAMPLE), at = (...q) => { const r = L.find(q, G, 0); return r.spots.length ? [r.sure, G[r.spots[0].s].title] : null; };
  assert.deepEqual(at('Tidal Cave'), [true, 'Tidal Cave']); assert.deepEqual(at('OldLampjaw', 'HP 120'), [true, 'Tidal Cave'], 'words run together'); assert.deepEqual(at('Thornbacl', 'Thornback'), [true, 'Mosswood'], 'a misread letter');
  assert.deepEqual(L.find(['Old Lampjaw'], G, 0).spots[0].words, ['Old Lampjaw']);
  for (const q of [['HP 120/300', 'Attack', 'Item', 'Run'], ['Press Start'], ['The weather is nice today'], ['99'], []]) assert.equal(at(...q), null, q.join());
});
test('following along moves only on clear, nearby evidence', () => {
  global.Parse = P; const L = require('../web/locate.js'), f = L.follower(), filler = n => ({ title: 'Side room ' + n, blocks: [{ kind: 'step', text: 'Nothing much here. Walk on.' }] });
  const G = [...P.text(SAMPLE), ...Array.from({ length: 40 }, (_, i) => filler(i)), { title: 'Boss list', blocks: [{ kind: 'step', text: 'Old Lampjaw: weak to light. Grimtooth: weak to fire.' }] }];
  let t = 0; const see = (...l) => { const r = f.add(l, G, 0, t += 6000); return r && G[r.s].title; };
  assert.equal(see('HP 40/50', 'Attack', 'Item'), null); assert.equal(see('Grimtooth'), null); assert.equal(see('Grimtooth', 'HP 3'), null, 'never runs off to the boss list');
  let r = null; for (let i = 0; i < 3 && !r; i++) r = see('Tidal Cave', 'HP ' + i); assert.equal(r, 'Tidal Cave'); f.no(2, t); assert.equal(see('Tidal Cave'), null); assert.equal(see('Tidal Cave', 'x'), null, 'an undone move is not repeated');
});
test('covers: right game, right console, never the wrong number', async () => {
  global.Parse = P; const C = require('../web/covers.js'); await C.load(fs.readFileSync(path.join(__dirname, '../web/covers.txt'), 'utf8'));
  const b = (n, on = '') => decodeURIComponent(C.best(n, on));
  assert.equal(b('Xenogears'), 'art/Sony - PlayStation/Xenogears (USA) (Disc 1)');
  assert.match(b('Chrono Trigger'), /Super Nintendo.*Chrono Trigger \(USA\)/); assert.match(b('The Legend of Zelda: Ocarina of Time'), /Nintendo 64\/Legend of Zelda, The - Ocarina of Time \(USA\)$/);
  assert.match(b('Final Fantasy 7'), /Final Fantasy VII \(USA\)/); assert.match(b('Pokémon Emerald'), /Emerald/); assert.match(b('Metal Gear Solid', 'Game Boy Color'), /Game Boy Color/);
  assert.match(b('Metroid Prime 2'), /Metroid Prime 2/); assert.match(b('Some Brand New Game'), /^wiki\//);
  const U = require('../web/guides.js'); await U.load(fs.readFileSync(path.join(__dirname, '../web/guides.txt'), 'utf8')); const u = (n, on) => U.find(n, on);
  assert.deepEqual(u('Xenogears'), { name: 'Xenogears', gf: [{ url: 'https://gamefaqs.gamespot.com/-/199365-', on: 'PlayStation' }], sw: 'Xenogears', ign: '' });
  assert.equal(u('Chrono Trigger').gf[0].on, 'SNES'); assert.equal(u('Chrono Trigger', 'Nintendo DS').gf[0].on, 'Nintendo DS'); assert.equal(u('Metroid Prime 2 - Echoes (USA)').gf[0].on, 'GameCube');
  assert.match(u('Zelda Ocarina of Time').name, /Ocarina of Time$/); assert.match(u('Pokémon Emerald Version').name, /Emerald/); assert.equal(u('Final Fantasy 7').name, 'Final Fantasy VII'); assert.equal(u('Zzyzx Nothing Here'), null); assert.ok(U.suggest('silkson').some(x => /Silksong/.test(x.name)));
  const s = q => C.suggest(q).map(x => x.name); assert.ok(s('xenog').includes('Xenogears')); assert.ok(s('ocarina of').some(x => x === 'The Legend of Zelda: Ocarina of Time')); assert.equal(s('zelda oca')[0], 'The Legend of Zelda: Ocarina of Time'); assert.deepEqual(s('zz'), []);
  const t = Date.now(); for (let i = 0; i < 20; i++) C.suggest('final fantasy v'); assert.ok(Date.now() - t < 2500, 'typing stays quick');
});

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

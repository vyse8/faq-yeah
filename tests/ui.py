"""Drives the reader in a real browser: python3 tests/ui.py [folder for screenshots]"""
import asyncio, functools, http.server, io, json, pathlib, sys, threading, zipfile, zlib, struct
from playwright.async_api import async_playwright
ROOT = pathlib.Path(__file__).resolve().parent.parent / 'web'
SHOTS = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else None
if SHOTS: SHOTS.mkdir(parents=True, exist_ok=True)

def png(w, h, rgb):
    raw = b''.join(b'\0' + bytes(rgb) * w for _ in range(h)); c = lambda t, d: struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))
    return b'\x89PNG\r\n\x1a\n' + c(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 2, 0, 0, 0)) + c(b'IDAT', zlib.compress(raw)) + c(b'IEND', b'')
def pdf(texts):
    objs = ['<</Type/Catalog/Pages 2 0 R>>', '<</Type/Pages/Kids[%s]/Count %d>>' % (' '.join(f'{4 + i * 2} 0 R' for i in range(len(texts))), len(texts)), '<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>']
    for i, t in enumerate(texts):
        s = f'BT /F1 24 Tf 60 700 Td ({t}) Tj ET'; objs += [f'<</Type/Page/Parent 2 0 R/MediaBox[0 0 612 792]/Resources<</Font<</F1 3 0 R>>>>/Contents {5 + i * 2} 0 R>>', f'<</Length {len(s)}>>stream\n{s}\nendstream']
    out, at = '%PDF-1.4\n', []
    for i, o in enumerate(objs): at.append(len(out)); out += f'{i + 1} 0 obj{o}endobj\n'
    x = len(out); out += f'xref\n0 {len(objs) + 1}\n0000000000 65535 f \n' + ''.join(f'{a:010d} 00000 n \n' for a in at) + f'trailer<</Size {len(objs) + 1}/Root 1 0 R>>\nstartxref\n{x}\n%%EOF'
    return out.encode()
def cbz(n):
    b = io.BytesIO(); z = zipfile.ZipFile(b, 'w')
    for i in [10, 2, 1][:n]: z.writestr(f'p{i}.png', png(60 + i, 90, (i * 20, 90, 160)))
    z.close(); return b.getvalue()

STUB = """window.calls=[];window.box=[];window.Native=new Proxy({},{get:(t,k)=>k==='info'?()=>JSON.stringify({companion:true,displays:2,version:'test',raUser:''}):k==='inbox'?()=>JSON.stringify(window.box):k==='inboxDone'?f=>{window.box=window.box.filter(x=>x.file!==f);calls.push(['inboxDone',f])}:(...a)=>{calls.push([k,...a])}});"""
ok = 0
def check(name, cond, got=''):
    global ok
    if not cond: raise SystemExit(f'FAILED: {name} {got}')
    ok += 1; print('ok', name)

async def main():
    h = functools.partial(http.server.SimpleHTTPRequestHandler, directory=str(ROOT)); h.log_message = lambda *a: None
    class H(http.server.SimpleHTTPRequestHandler):
        def __init__(s, *a): super().__init__(*a, directory=str(ROOT))
        def log_message(s, *a): pass
    srv = http.server.ThreadingHTTPServer(('127.0.0.1', 0), H); threading.Thread(target=srv.serve_forever, daemon=True).start(); base = f'http://localhost:{srv.server_port}/index.html'
    async with async_playwright() as p:
        b = await p.chromium.launch(); errs = []
        async def page(w, h, stub=False):
            c = await b.new_context(viewport={'width': w, 'height': h}, device_scale_factor=2, has_touch=True); pg = await c.new_page(); pg.on('pageerror', lambda e: errs.append(str(e)))
            if stub:
                await pg.add_init_script(STUB)
                async def art(r): await (r.fulfill(body=png(300, 300 if 'PlayStation' in r.request.url else 220, (150, 60, 40)), content_type='image/png') if '/art/' in r.request.url else r.fulfill(status=404))
                await pg.route('**/art/**', art); await pg.route('**/wiki/**', art)
            await pg.goto(base); await pg.evaluate('App.ready'); return pg
        async def shot(pg, n):
            if SHOTS: await pg.wait_for_timeout(200); await pg.screenshot(path=str(SHOTS / f'{n}.png'))
        async def nav(pg, v):
            if not await pg.locator(f'#rail [data-v={v}]').count(): await pg.evaluate("v=>App.go(v)", v)
            else: await pg.click(f'#rail [data-v={v}]')
        async def addf(pg, name, data, mime='application/octet-stream', game=''):
            await nav(pg, 'add'); await pg.fill('#gname', game); await pg.set_input_files('#file', [{'name': name, 'mimeType': mime, 'buffer': data}])
        title = lambda pg: pg.inner_text('#where b'); toast = lambda pg: pg.inner_text('#toast'); last = lambda pg, k: pg.evaluate("k=>calls.filter(c=>c[0]===k).pop()", k)

        # the Thor's bottom screen, running as the Android app would
        t = await page(478, 415, True)
        check('first run opens on home', await t.is_visible('#play') and await t.is_visible('.hero')); await shot(t, 'thor-welcome')
        await t.click('#see'); check('the sample opens with tips', await t.is_visible('#gotit')); await shot(t, 'thor-tips'); await t.click('#gotit'); check('tips go away', await t.is_hidden('#gotit')); await shot(t, 'thor-read')
        await t.click('#aa'); check('reading options', await t.is_visible('#menu')); await shot(t, 'thor-options'); await t.click('#menu [data-set=step][data-val=true]'); await t.click('#menudone'); await shot(t, 'thor-step'); await t.click('#step [data-did]')
        check('step view advances', 'net loft' in await t.inner_text('#step .say'))
        await t.evaluate("App.fromNative('act','up')"); check('undo with the D-pad', 'ferryman' in await t.inner_text('#step .say'))
        await t.evaluate("App.fromNative('act','mode')"); await t.evaluate("App.fromNative('act','next')"); check('R1 changes section', await title(t) == 'Mosswood')
        await t.click('.pad'); check('pad switch reaches Android', json.loads((await last(t, 'set'))[1])['pad'] is False)
        check('a list of chests gets checkboxes, prose does not', await t.locator('.st:not(.txt)').count() == 3 and await t.locator('.st.txt').count() == 3)
        await t.click('.st:not(.txt) >> nth=0'); check('checking off', await t.locator('.st.done').count() == 1); await t.click('.st.txt >> nth=1'); await t.click('.st.txt >> nth=0'); check('one line marks your place', await t.locator('.st.here').count() == 1); await shot(t, 'thor-list')
        await t.click('#aa'); await t.click('#menu [data-set=tick][data-val*=all]'); check('checkboxes everywhere if you want them', await t.locator('.st.txt').count() == 0); await t.click('#menu [data-set=tick][data-val*=auto]'); await t.click('#menudone')
        await nav(t, 'maps'); await t.evaluate("App.act('back')"); check('back goes to the guide', await t.evaluate('App.view') == 'guide'); await t.evaluate("App.act('back')"); check('then home', await t.evaluate('App.view') == 'games'); check('then leaves', await t.evaluate("App.act('back')") is False)
        check('home offers to carry on', 'Saltlight' in await t.inner_text('.cont')); check('and says how far you are', 'Section 2 of 4' in await t.inner_text('.game'), await t.inner_text('.game'))
        await t.wait_for_function('App.covered'); await t.fill('#play', 'xenog'); await t.click('#sug >> text=Xenogears'); check('typing suggests real titles', (await last(t, 'lib'))[1] == 'Xenogears'); await t.click('.cont[data-link]'); check('straight to the game on GameFAQs', (await last(t, 'openGuide'))[1:] == ['https://gamefaqs.gamespot.com/-/199365-', 'Xenogears', True]); await t.click('#found >> text=StrategyWiki'); check('and its StrategyWiki page', (await last(t, 'openGuide'))[1:] == ['https://strategywiki.org/wiki/Xenogears', 'Xenogears', False]); await t.wait_for_function("[...document.querySelectorAll('.cont .front')].some(i=>i.naturalWidth)"); await shot(t, 'thor-find'); check('the best guide comes first', 'Top rated walkthrough' in await t.inner_text('.cont') and 'PlayStation' in await t.inner_text('.cont')); await nav(t, 'games'); await t.evaluate("App.fromNative('update',{version:'9.9'})"); await shot(t, 'thor-update'); await t.click('#getup'); check('updates are one tap', bool(await last(t, 'getUpdate'))); await t.click('#laterup')
        # a guide told in acts: one page each, with the author's smaller headings inside
        R = '=' * 60; places = ['Junk Yard', 'Old Factory', 'Hospital', 'Kitchen']; para = lambda p, i: f'Walk through the {p} and look at the monitor. Ask about case {i}, then go back\noutside and wait for the call.'
        acts = '\n\n\n'.join([f'{R}\nINTRODUCTION\n{R}\n\nRead this first.'] + [f'{R}\nACT {n}\n{R}\n\nAct {n} begins at night.\n\n' + '\n\n'.join(p.upper() + '\n\n' + '\n\n'.join(para(p, i) for i in range(5)) + ('\n\n   ____________\n  |            |\n  |  Reception |\n  |____|  |____|\n' if p == 'Hospital' else '') + '\n\n- Look at the desk\n- A red badge' for p in places) for n in (1, 2, 3)] + [f'{R}\nCREDITS\n{R}\n\nThanks for reading.'])
        for q, w in ((t, 'thor'), (await page(1000, 832), 'fold')):
            await addf(q, 'neon.txt', acts.encode(), game='Neon Case'); await q.wait_for_function("document.querySelector('#where b')?.textContent==='Introduction'"); await q.wait_for_timeout(250)
            if await q.locator('#gotit').count(): await q.click('#gotit')
            await q.click('[data-page_]'); check(w + ': an act is one page', await title(q) == 'Act 1' and await q.locator('#body section').count() == 5, await title(q)); await shot(q, w + '-act')
            check(w + ': lists look the same everywhere', await q.locator('.st:not(.txt)').count() == 0 and await q.locator('.st.li').count() == 8)
            await q.click('#body [data-sec="3"] .st >> nth=1'); check(w + ': marks the line you tapped', await q.locator('.st.here').count() == 1 and await q.locator('[data-sec="3"] .st.here').count() == 1)
            await q.evaluate("document.querySelector('[data-sec=\"4\"]').scrollIntoView()"); await q.wait_for_function("document.querySelector('#where small').textContent==='Hospital'"); check(w + ': the top line follows as you scroll', await title(q) == 'Act 1'); await shot(q, w + '-act-scrolled')
            y = await q.evaluate("document.querySelector('#body').scrollTop"); await nav(q, 'jump'); check(w + ': contents list acts, and places in this one', await q.locator('.row.in').count() >= 3 and await q.locator('.list > .row:not(.in)').count() == 5, await q.inner_text('#body')); await shot(q, w + '-act-contents')
            await nav(q, 'guide'); check(w + ': comes back to the same line', abs(await q.evaluate("document.querySelector('#body').scrollTop") - y) < 3)
            await q.click('#next'); check(w + ': next moves to the next heading', await q.inner_text('#where small') == 'Kitchen'); await q.click('#next'); check(w + ': and on into the next act', await title(q) == 'Act 2'); await q.click('#prev'); check(w + ': and back', await title(q) == 'Act 1' and await q.inner_text('#where small') == 'Kitchen', await q.inner_text('#where'))
            await q.evaluate("App.act('down')"); await q.evaluate("App.act('down')"); check(w + ': the D-pad starts from here', await q.locator('[data-sec="5"] .st.on').count() == 1)
            await q.click('[data-page_]'); await q.click('[data-prev]'); check(w + ': page buttons move by act', await title(q) == 'Act 1' and await q.evaluate("document.querySelector('#body').scrollTop") == 0)
            await nav(q, 'games'); check(w + ': progress counts acts', '2 of 5' in await q.inner_text('.grid'), await q.inner_text('.grid')); await q.evaluate("App.act('back')")
        # the ways real Snatcher and Xenogears guides are laid out
        import layouts
        P_ = lambda k: t.evaluate("([t,s])=>{const L=Parse[t](s);return {titles:L.map(s=>s.title),pages:Parse.pages(L).map(p=>[p.title,p.to-p.from,p.under]),L}}", list(layouts.GUIDES[k]))
        r = await P_('snatcher'); check('Snatcher: three acts from bold lines', [p[:2] for p in r['pages'][1:]] == [['Act 1: Snatch', 11], ['Act 2: Cure', 12], ['Act 3: Junk', 2]], r['pages']); check('Snatcher: places inside', r['titles'][1:4] == ['Junker HQ', 'Factory Ruins', 'Junker HQ'] and r['titles'][-1] == 'Church', r['titles']); check('Snatcher: answers stay on their own lines', any(b['text'] == 'UNDERPASS' for s in r['L'] for b in s['blocks']))
        r = await P_('chapters'); check('Xenogears: chapters, and tips are not headings', [p[:2] for p in r['pages']] == [['Chapter 1', 1], ['Chapter 2', 1], ['Chapter 3', 1]], r['pages']); check('Xenogears: broken lines become steps', [b.get('li') for b in r['L'][0]['blocks'] if b.get('li')] == ['1.', '2.', '3.', '4.'])
        r = await P_('oldpage'); check('Xenogears: a page made only of line breaks', r['titles'] == ['Village of Lahan', 'Black Moon Forest', 'City of Dazil'] and len(r['L'][0]['blocks']) == 3, r['titles'])
        r = await P_('numbered'); pg = {p[0]: p for p in r['pages']}; check('Xenogears: shops and bosses stay in their chapter', pg['1. Lahan'][2] == 'Disc One' and pg['4. Blackmoon Forest'][1] == 2 and pg["2. Citan's House"][1] == 2 and pg['Disc Two'][1] > 2, r['pages']); check('Xenogears: price lists become tables', any(b['kind'] == 'table' and b['rows'][0] == ['Aquasol', '10'] for s in r['L'] for b in s['blocks']))
        r = await P_('labels'); check('Xenogears: places named on top of their text', [p[:2] for p in r['pages'][1:]] == [['Disc One', 7], ['Disc Two', 3]], r['pages'])
        for k, nm in (('snatcher', 'Snatcher'), ('numbered', 'Xenogears')):
            for q, w in ((t, 'thor'), (await page(1000, 832), 'fold')):
                await addf(q, 'g.' + ('html' if layouts.GUIDES[k][0] == 'html' else 'txt'), layouts.GUIDES[k][1].encode(), 'text/plain', nm + ' test'); await q.wait_for_function("document.querySelector('#body .st')"); await q.wait_for_timeout(300)
                if await q.locator('#gotit').count(): await q.click('#gotit')
                await q.evaluate("App.go('jump')"); await shot(q, f'{w}-{nm}-contents'); check(f'{w}: {nm} contents', await q.locator('#toc .grp').count() == (0 if k == 'snatcher' else 1) and (k == 'snatcher' or 'Versions/Updates' in await q.inner_text('#toc'))); await q.click('#toc .row >> text=' + ('Act 1' if k == 'snatcher' else "2. Citan")); await shot(q, f'{w}-{nm}-read'); await q.evaluate("document.querySelectorAll('#body section')[1].scrollIntoView()"); await shot(q, f'{w}-{nm}-part')
            await t.evaluate("App.go('games')"); await t.click(f'[data-game="{nm} test"]'); await t.click('[data-edit]'); await t.click('[data-del]')
        # a wiki guide: tables that hold paragraphs, layout boxes, notices, maps and other pictures
        import base64 as b64; pic = lambda c: 'data:image/png;base64,' + b64.b64encode(png(300, 200, c)).decode(); say = 'Walk past the gate and wait for the guard to turn, then take the stairs on the left before he comes back. ' * 4
        wiki = ('<h1>The Very Long Name of a Castle at the Far Edge of the World</h1><table class="messagebox"><tr><td>A printable version of Deep is available.</td></tr></table><p>Start here.</p><table><tr><th>Old Lampjaw</th></tr><tr><td>HP: 400, Weak: Light</td></tr><tr><td>' + say + '</td></tr></table>'
            + '<h1>Heart Pieces</h1><table><tr><th>#</th><th>Place</th><th>Age</th><th>Notes</th></tr>' + ''.join(f'<tr><td>{i}</td><td>Cave {i}</td><td>Child</td><td>{say}</td></tr>' for i in (1, 2, 3)) + '</table>'
            + f'<h1>Shops</h1><table><tr><th>Item</th><th>Price</th></tr><tr><td>Rope</td><td>40</td></tr><tr><td>Oil</td><td>15</td></tr></table><h1>Lower Halls</h1><p>Go down.</p><img alt="Map of the lower halls" width="300" src="{pic((60, 90, 70))}"><img alt="A bat" width="300" src="{pic((90, 60, 70))}"><img alt="Game logo" width="300" src="{pic((9, 9, 9))}">' + ''.join(f'<h1>Room {i}</h1><p>Walk on.</p>' for i in range(12))).encode()
        for q, w in ((t, 'thor'), (await page(1000, 832), 'fold')):
            await addf(q, 'wiki.html', wiki, 'text/html', 'Deep Halls'); await q.wait_for_function("document.querySelector('#where b')?.textContent.startsWith('The Very')"); await q.wait_for_timeout(200)
            if await q.locator('#gotit').count(): await q.click('#gotit')
            check(w + ': a long title stays between the arrows', await q.evaluate("(()=>{const r=e=>document.querySelector(e).getBoundingClientRect(),a=r('#where span');return a.left>=r('#prev').right&&a.right<=r('#next').left})()"))
            check(w + ': notices go, and a boss box is plain text', 'printable' not in await q.inner_text('#body') and await q.locator('.tb,.art').count() == 0 and await q.locator('.st >> text=Old Lampjaw').count() == 1); check(w + ': nothing opens beside the text without a map', await q.is_hidden('#view'))
            await q.click('[data-page_]'); check(w + ': a table with long text becomes cards', await q.locator('.tb .rec').count() == 3 and await q.evaluate("parseFloat(getComputedStyle(document.querySelector('.rec p')).fontSize)") >= 14); await shot(q, w + '-cards')
            await q.click('[data-page_]'); check(w + ': a small table stays a table', await q.locator('.tb td').count() == 4); await shot(q, w + '-table')
            await nav(q, 'maps'); check(w + ': only maps under Maps', await q.locator('.thumb').count() == 1 and 'Map of the lower halls' in await q.inner_text('.thumb')); await shot(q, w + '-maps'); await q.click('[data-kind=pic]'); check(w + ': pictures apart, without logos', await q.locator('.thumb').count() == 1 and 'A bat' in await q.inner_text('.thumb'))
            await q.click('[data-kind=table]'); check(w + ': tables listed by place', await q.locator('[data-goto]').count() == 2); check(w + ': where you are comes first', 'Shops' in await q.locator('[data-goto]').first.inner_text()); await q.click('[data-goto] >> nth=1'); check(w + ': and open where they are', await title(q) == 'Heart Pieces'); await nav(q, 'maps'); await q.click('[data-kind=map]'); await q.click('.cap'); check(w + ': a map leads to its place', await title(q) == 'Lower Halls')
            await nav(q, 'jump'); await q.fill('#inq', 'shop'); check(w + ': contents can be searched', await q.locator('#toc .row').count() == 1); await q.click('#toc .row'); check(w + ': and open the place', await title(q) == 'Shops')
        await t.evaluate("App.go('games')"); await t.click('[data-game="Deep Halls"]'); await t.click('[data-edit]'); await t.click('[data-del]')
        await t.evaluate("App.go('games')"); await t.click('.game >> text=Neon Case'); await t.evaluate("App.go('guide')")
        body = 'x\n\n==============================\nFIRST AREA\n==============================\n\nGo in.\n\n==============================\nSunken Vault\n==============================\n\nTake the key.\n'
        async def inbox(item, payload, ct='application/json'):
            await t.route('**/inbox/**', lambda r: r.fulfill(body=payload, content_type=ct)); await t.evaluate("i=>{box=[i];return App.fromNative('inbox')}", item); await t.wait_for_function('box.length===0'); await t.unroute('**/inbox/**')
        await inbox({'file': 'a.json', 'kind': 'page'}, json.dumps({'type': 'text', 'title': 'T', 'game': 'Deep Quest', 'name': 'Walkthrough', 'url': 'https://x/1', 'body': body}))
        check('a page saved in the browser opens', 'Found 3 sections' in await toast(t), await toast(t))
        await t.evaluate("App.fromNative('place','Exploring the Sunken Vault')"); check('guide follows Rich Presence', await title(t) == 'Sunken Vault')
        await t.click('#toast button'); check('and can be undone', await title(t) != 'Sunken Vault')
        await inbox({'file': 'b.json', 'kind': 'page'}, json.dumps({'type': 'text', 'into': 'https://x/1', 'url': 'https://x/2', 'title': 'T', 'body': body.replace('Sunken Vault', 'High Tower')}))
        check('a second page joins the first', 'of 6' in await t.inner_text('#where small') or 'of 5' in await t.inner_text('#where small'))
        await inbox({'file': 'c.pdf', 'kind': 'file', 'name': 'Magazine.pdf', 'mime': ''}, pdf(['Chapter one', 'The hidden lantern', 'End']), 'application/pdf')
        await t.wait_for_selector('#sheet canvas'); check('PDF fills the reading area', await t.is_visible('#view.main') and await t.is_visible('#rail')); await shot(t, 'thor-pdf')
        await t.evaluate("App.fromNative('act','next')"); await t.wait_for_function("document.querySelector('#pn').textContent==='2/3'"); check('R1 turns PDF pages', True)
        await nav(t, 'find'); await t.fill('#q', 'lantern'); await t.wait_for_selector('[data-page="2"]'); await t.click('[data-page="2"]'); await t.wait_for_selector('#sheet canvas'); check('PDF search opens the page', await t.inner_text('#pn') == '2/3')
        await t.evaluate("App.fromNative('game','Deep Quest (USA)')"); check('switches guide with the game', 'Now playing Deep Quest' in await toast(t))
        await nav(t, 'games'); await t.fill('#play', 'Deep & Quest'); await t.press('#play', 'Enter'); check('asking for a game looks for guides', (await last(t, 'lib'))[1] == 'Deep & Quest'); await t.click('.cont[data-src="0"]'); check('source search is encoded', (await last(t, 'openBrowser'))[1] == 'https://gamefaqs.gamespot.com/search?game=Deep%20%26%20Quest')
        await nav(t, 'look'); await t.click('#backup'); await t.wait_for_function("calls.some(c=>c[0]==='saveEnd')"); z = await t.evaluate("calls.filter(c=>c[0]==='saveChunk').map(c=>c[1]).join('')")
        import base64, re; zb = base64.b64decode(z); names = zipfile.ZipFile(io.BytesIO(zb)).namelist(); check('backup holds every guide', len(names) == 4, names)

        # the game being played, free guidebooks, achievements, questions, translation
        await t.evaluate("App.fromNative('game',{name:'Paper Realm (Europe).gba',via:'ES-DE'})"); check('a game without a guide offers to find one', 'No guide yet' in await toast(t)); await t.click('#toast button')
        check('and looks straight away', (await last(t, 'lib'))[1] == 'Paper Realm'); await t.evaluate("App.fromNative('lib',{query:'Paper Realm',items:[{title:'Paper Realm',pages:12}]})"); await shot(t, 'thor-find-guide')
        await t.click('[data-lib]'); check('one tap gets the whole book', (await last(t, 'libGet'))[1] == 'Paper Realm'); await nav(t, 'games'); check('home shows what is playing', 'Paper Realm' in await t.inner_text('.now')); await shot(t, 'thor-home')
        await t.evaluate("App.fromNative('game',{name:'Deep Quest',via:'RetroArch'})"); await t.evaluate("App.fromNative('info',{raUser:'me'})"); A = [{'id': 1, 't': 'Key Keeper', 'd': 'Take the key in the vault', 'p': 5, 'b': '1', 'type': 'missable', 'got': False}, {'id': 2, 't': 'First Steps', 'd': 'Go in', 'p': 1, 'b': '2', 'type': 'progression', 'got': True}, {'id': 3, 't': 'Rich', 'd': 'Hold 999 coins', 'p': 10, 'b': '3', 'type': '', 'got': False}]
        await nav(t, 'goals'); await t.evaluate("a=>App.fromNative('ach',{title:'Deep Quest',box:'77',list:a})", A); check('goals to do', await t.locator('[data-ach]').count() == 2); await t.click('[data-achf=missable]'); await t.click('[data-ach="1"]'); await shot(t, 'thor-goals')
        await t.click('.row[data-hit]'); check('a goal opens its place in the guide', 'key' in (await t.inner_text('#body')).lower()); await nav(t, 'games'); check('box art becomes the cover', await t.evaluate("[...document.querySelectorAll('.game')].some(i=>i.innerHTML.includes('ra/art/77'))"))
        await t.evaluate("App.fromNative('info',{ai:true,lang:'Spanish'})"); await t.click('.game >> text=Deep Quest'); await nav(t, 'find'); await t.fill('#q', 'where is the key?'); await t.click('#ask'); call = await last(t, 'ask'); check('questions carry guide excerpts', 'Take the key' in call[3] and 'where is the key' in call[3])
        await t.evaluate("i=>App.fromNative('answer',{id:i,text:'It is in the **vault** [1].<img src=x onerror=window.bad=1>'})", call[1]); await t.wait_for_selector('.cite'); check('answers link to the guide and stay plain text', 'vault' in await t.inner_text('.reply') and await t.evaluate('window.bad') is None); await t.click('.cite'); check('sources open', await t.is_visible('#head'))
        await nav(t, 'games'); await t.click('[data-game="Deep Quest"]'); await shot(t, 'thor-game'); await t.click('[data-edit]'); await t.click('[data-trans]')
        await t.wait_for_function("calls.filter(c=>c[0]==='ask').length===2"); call = await last(t, 'ask'); lines = re.findall(r'<<(\d+)>> (.*)', call[3]); await t.evaluate("a=>App.fromNative('answer',a)", {'id': call[1], 'text': '\n'.join(f'<<{n}>> ES {x}' for n, x in lines)}); await t.wait_for_function("document.querySelector('#toast').textContent.includes('Translated')"); check('translation is saved as a copy', (await title(t)).startswith('ES '))
        xl = io.BytesIO(); z = zipfile.ZipFile(xl, 'w'); ns = 'xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"'
        z.writestr('xl/workbook.xml', f'<workbook {ns}><sheets><sheet name="Drops" sheetId="1" r:id="rId1"/></sheets></workbook>'); z.writestr('xl/_rels/workbook.xml.rels', '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Target="worksheets/sheet1.xml"/></Relationships>'); z.writestr('xl/sharedStrings.xml', f'<sst {ns}><si><t>Enemy</t></si><si><r><t>Bat</t></r></si></sst>'); z.writestr('xl/worksheets/sheet1.xml', f'<worksheet {ns}><sheetData><row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1" t="inlineStr"><is><t>Rate</t></is></c></row><row r="2"><c r="A2" t="s"><v>1</v></c><c r="C2"><v>12</v></c></row></sheetData></worksheet>'); z.close()
        await nav(t, 'games'); await addf(t, 'drops.xlsx', xl.getvalue(), game='Deep Quest'); await t.wait_for_function("document.querySelector('#where span').textContent==='Drops'"); check('spreadsheets become tables', 'Bat' in await t.inner_text('.tb') and '12' in await t.inner_text('.tb'))
        await nav(t, 'games'); await t.click('[data-game="Deep Quest"]'); await t.click('#artpick summary'); await t.fill('#artq', 'Xenogears'); await t.click('#arts [data-cover]'); await nav(t, 'games'); check('pick another cover', await t.evaluate("[...document.querySelectorAll('.game .front')].some(i=>i.src.includes('Xenogears'))")); await shot(t, 'thor-covers')
        await t.click('[data-game="Deep Quest"]'); await t.set_input_files('#coverfile', [{'name': 'c.png', 'mimeType': 'image/png', 'buffer': png(500, 300, (200, 80, 20))}]); await nav(t, 'games'); await t.wait_for_selector('.cov .front[src^="data:image/jpeg"]'); check('your own cover', True)
        await nav(t, 'look'); await shot(t, 'thor-settings'); await t.click('#c-ra summary'); await t.fill('#rauser', 'someone'); await t.fill('#rakey', 'k'); await t.click('#rasave'); check('RetroAchievements details go to Android', (await last(t, 'ra'))[1] == 'someone'); check('and the key is not kept on the page', await t.evaluate("(document.querySelector('#rakey')||{value:''}).value") == '')
        await t.click('#c-ai summary'); await t.click('[data-ai=openai]'); await t.wait_for_timeout(50); check('settings stay open while you change them', await t.is_visible('#aibase'))
        await t.evaluate("App.flush()"); await t.reload(); await t.evaluate('App.ready'); check('a recent guide comes straight back', await t.evaluate('App.view') == 'guide' and await t.evaluate('App.playing') == 'Deep Quest')
        early = await t.context.new_page(); await early.add_init_script(STUB); await early.goto(base, wait_until='commit'); await early.evaluate("window.App && App.flush()"); await early.wait_for_function('!!window.App'); await early.evaluate('App.ready'); check('an early pause cannot wipe the library', await early.evaluate('App.playing') == 'Deep Quest'); await early.close()

        # where am I?
        await t.evaluate("App.fromNative('info',{displays:2,companion:true,eyes:false})"); await t.evaluate("App.open('sample',{s:0})"); await t.wait_for_function("document.querySelector('#where b').textContent.includes('Saltlight Harbor')"); await t.evaluate("document.querySelector('#toast').hidden=true"); await shot(t, 'thor-where')
        await t.click('#where2'); check('says what it does before asking', 'never saves or sends' in await t.inner_text('#menu')); await shot(t, 'thor-where-ask'); await t.click('[data-eyes]'); check('then looks', bool(await last(t, 'look')) and 'Looking' in await t.inner_text('#where2'))
        await t.evaluate("App.fromNative('seen',{lines:['OId Lampjaw','HP 120/300'],error:null})"); check('jumps to the boss on screen', await title(t) == 'Tidal Cave' and 'Lampjaw' in await t.inner_text('.st.here') and 'Tidal Cave' in await toast(t)); await shot(t, 'thor-found')
        await t.click('#toast button'); check('and back again', await title(t) == 'Saltlight Harbor')
        await t.click('#where2'); await t.evaluate("App.fromNative('seen',{lines:['Attack','Item','Start'],error:null,again:2})"); check('admits when it does not know', await title(t) == 'Saltlight Harbor' and "see any words" in (await toast(t)) + 'x' or "doesn't mention" in await toast(t))
        await t.evaluate("App.fromNative('seen',{lines:['Mo5 K3'],error:null})"); check('looks closer before giving up', (await last(t, 'again'))[1] == 1); await t.evaluate("App.fromNative('seen',{lines:['Mosswood'],error:null,again:1})"); check('and uses the better reading', await title(t) == 'Mosswood'); await t.click('#toast button')
        await t.evaluate("App.fromNative('seen',{lines:['Moss Key'],error:null,again:2})"); check('asks when two places fit', await t.locator('[data-spot]').count() == 2); await shot(t, 'thor-which'); await t.click('[data-spot] >> nth=1'); check('and goes where you say', await title(t) in ('Mosswood', 'Tidal Cave'))
        # following along by itself
        await t.evaluate("App.fromNative('info',{eyes:true})"); await inbox({'file': 'f.json', 'kind': 'page'}, json.dumps({'type': 'text', 'title': 'F', 'game': 'Follow Quest', 'name': 'Walkthrough', 'url': 'https://x/f', 'body': await t.evaluate('SAMPLE')})); await nav(t, 'look'); await t.click('[data-set=eyesAuto]'); await t.evaluate("App.go('guide')"); check('looks only once a guide is open', (await last(t, 'follow'))[1] is True and 'Following' in await t.inner_text('#where2')); await shot(t, 'thor-following')
        auto = lambda *l: t.evaluate("l=>App.fromNative('seen',{lines:l,error:null,auto:true})", list(l)); before = await title(t); await auto('Mosswood', 'HP 12'); check('leaves you alone while you are using the guide', await title(t) == before)
        await t.evaluate("window.realNow=Date.now;Date.now=()=>realNow()+60000"); await auto('HP 12/30', 'Attack', 'Item'); check('menus move nothing', await title(t) == before); await auto('Mosswood'); await auto('Mosswood', 'HP 9'); check('moves when the place is clear', await title(t) == 'Mosswood' and 'Mosswood' in await toast(t))
        await t.click('#toast button'); check('undo works', await title(t) == before); await t.evaluate("Date.now=()=>realNow()+120000"); await auto('Mosswood'); await auto('Mosswood', 'x'); check('and is remembered', await title(t) == before)
        await t.click('#where2'); check('says what it last saw', 'Last look' in await t.inner_text('#menu')); await shot(t, 'thor-following-sheet'); await t.click('#menu summary'); await t.click('[data-report]'); check('report to send', 'Follow Quest' in (await last(t, 'share'))[1]); await t.click('[data-unfollow]'); check('stops', (await last(t, 'follow'))[1] is False and 'Where am I' in await t.inner_text('#where2')); await t.evaluate("Date.now=realNow")
        await nav(t, 'games'); check('never looks from home', (await last(t, 'follow'))[1] is False); await t.evaluate("App.open('sample',{s:0})"); await t.wait_for_function("App.playing==='Saltlight'")
        await t.evaluate("App.fromNative('info',{displays:1,companion:false,split:false})"); await t.click('#where2'); check('one screen: offers a screenshot instead', await t.locator('#shot').count() == 1); await t.set_input_files('#shot', [{'name': 's.png', 'mimeType': 'image/png', 'buffer': png(20, 20, (0, 0, 0))}]); await t.wait_for_function("calls.some(c=>c[0]==='readShot')"); check('which goes to Android to read', True)
        await t.evaluate("App.fromNative('info',{displays:2,companion:true})")

        # a phone
        f = await page(390, 780); await shot(f, 'phone-welcome'); await f.click('#see'); await f.click('#gotit'); await shot(f, 'phone-read')
        await f.click('#where'); check('contents show every name', await f.locator('#toc .row').count() == 4 and 'Tidal Cave' in await f.inner_text('#toc')); await shot(f, 'phone-contents'); await f.evaluate("App.go('look')"); await f.click('[data-set=veil]'); await f.evaluate("App.go('jump')"); check('unless you hide names ahead', 'Tidal Cave' not in await f.inner_text('#toc') and await f.is_visible('.card.tight')); await f.click('.card.tight button'); check('and one tap brings them back', 'Tidal Cave' in await f.inner_text('#toc'))
        await nav(f, 'games'); await addf(f, 'backup.zip', zb); await f.wait_for_function("document.querySelector('#toast').textContent.includes('Restored 3')"); check('restore on another device', await f.locator('.game').count() == 4)
        evil = b'<!-- saved --><html><body><h1>Cave</h1><p>Hit <b>it</b>.</p><ul><li>a</li><li>b</li></ul><pre>+--+\n|  |\n+--+</pre><img src=x onerror="window.bad=1"><script>window.bad=1</script><img alt="map" src="data:image/png;base64,' + base64.b64encode(png(40, 30, (9, 9, 200))) + b'"></body></html>'
        await addf(f, 'saved', evil, 'text/plain', 'Cave game'); await f.wait_for_selector('.pic img'); check('HTML without an extension is recognised', await title(f) == 'Cave'); check('scripts in guides never run', await f.evaluate('window.bad') is None)
        await f.click('.pic'); await f.click('#zp'); box = await f.locator('#sheet').bounding_box(); await f.mouse.click(box['x'] + box['width'] / 2, box['y'] + box['height'] / 2); check('pins drop', await f.locator('.pin').count() == 1); await f.click('#zc')
        await f.wait_for_timeout(500); await f.reload(); await f.evaluate('App.ready'); await f.wait_for_selector('.pic img'); check('library survives a reload', await title(f) == 'Cave'); await f.click('.pic'); await f.wait_for_selector('.pin'); check('so do pins', True); await f.click('#zc'); await nav(f, 'games')
        await addf(f, 'maps.cbz', cbz(3), game='Cave game'); await f.wait_for_selector('#sheet img'); check('CBZ opens in reading order', await f.evaluate("document.querySelector('#sheet img').naturalWidth") == 61 and await f.inner_text('#pn') == '1/3'); await nav(f, 'games'); await shot(f, 'phone-home')
        await addf(f, 'latin.txt', 'Caf\u00e9 is north.'.encode('cp1252')); await f.wait_for_selector('.st'); check('old text encodings', 'Caf\u00e9' in await f.inner_text('.st')); await nav(f, 'games')
        await addf(f, 'junk.bin', b'\0\1\2\3' * 50); await f.wait_for_function("document.querySelector('#toast').textContent.includes('not a guide')"); check('unknown files are refused', True)
        await addf(f, 'broken.pdf', b'%PDF-1.4 nope'); await f.wait_for_function("document.querySelector('#body').textContent.includes('could not be opened')"); check('a damaged PDF says so', True)
        await nav(f, 'games'); n = await f.locator('.game').count(); await f.click('.more >> nth=0'); await f.click('[data-edit] >> nth=0'); await f.click('[data-del]'); await f.click('#toast button'); await f.wait_for_timeout(150); await nav(f, 'games'); check('remove can be undone', await f.locator('.game').count() == n)

        # a foldable, open both ways and then shut
        d = await page(752, 749); await shot(d, 'fold-welcome'); await d.click('#see'); await d.click('#gotit'); await shot(d, 'fold-read'); await d.set_viewport_size({'width': 1000, 'height': 720}); await d.wait_for_timeout(200); await shot(d, 'fold-wide'); check('map beside the text on a wide screen', await d.evaluate("document.body.classList.contains('duo')"))
        await d.click('#next'); await d.wait_for_timeout(100); check('sections without a map use the whole screen', await d.is_hidden('#view')); await d.click('#next')
        await d.set_viewport_size({'width': 390, 'height': 844}); await d.wait_for_timeout(200); check('folding shut keeps your place', await title(d) == 'Tidal Cave' and await d.is_hidden('#view'))
        for w, h in [(320, 480), (478, 415), (752, 749), (1280, 800)]:
            await d.set_viewport_size({'width': w, 'height': h})
            for v in ['guide', 'jump', 'maps', 'find', 'games', 'add', 'look']: await d.evaluate("v=>App.go(v)", v); check(f'{v} fits {w}x{h}', await d.evaluate('Math.max(document.documentElement.scrollWidth-innerWidth, document.querySelector("#body").scrollWidth-document.querySelector("#body").clientWidth)') <= 0)

        # saving pages from sites, against layouts like the real ones
        e = await b.new_page(); js = (ROOT / 'extract.js').read_text(); long = 'Walk north through the trees until you see the well. ' * 12
        async def ex(html): await e.set_content(html); return json.loads(await e.evaluate(js))
        r = await ex(f'<title>G</title><nav>{long}</nav><div id=faqwrap><pre>{long}\n  +--+\n  |  |</pre><pre>{long}</pre></div><footer>{long}</footer>'); check('plain text guide page', r['type'] == 'text' and '|  |' in r['body'] and r['body'].count('Walk') == 24)
        await e.route('https://site.test/**', lambda r: r.fulfill(body=f'<title>P</title><article>{long}</article><a href="/other/thing">Next</a><a href="/guide/game/2">Next page</a>', content_type='text/html')); await e.goto('https://site.test/guide/game/1'); r = json.loads(await e.evaluate(js)); check('finds the next page of the same guide', r['next'] == 'https://site.test/guide/game/2', r['next'])
        async def at(url, html): await e.unroute('https://*.test/**'); await e.route('**/*', lambda r: r.fulfill(body='<meta charset=utf-8>' + html, content_type='text/html')); await e.goto(url); v = json.loads(await e.evaluate(js)); await e.unroute('**/*'); return v
        G = 'https://gamefaqs.gamespot.com/ps/1-paper-realm/faqs/77'; toc = '<ul>' + ''.join(f'<li><a href="/ps/1-paper-realm/faqs/77/{p}">{p.title()}</a></li>' for p in ['intro', 'castle', 'tower', 'credits']) + '</ul>'; other = '<ul>' + ''.join(f'<li><a href="/ps/1-paper-realm/faqs/{n}">Other guide {n}</a></li>' for n in (1, 2, 3, 4, 5, 6)) + '</ul>'
        r = await at(G + '/castle', f'<title>C</title>{other}<div id=faqwrap>{toc}<h2>Castle</h2><p>{long}</p></div>'); check('web guides: next comes from the contents', r['next'] == G + '/tower', r['next']); check('and the contents list is not saved', 'Tower' not in r['body'] and 'Walk north' in r['body'])
        r = await at(G, f'<title>C</title><div id=faqwrap>{toc}<p>{long}</p></div>'); check('first page leads to the first chapter', r['next'] == G + '/intro'); r = await at(G + '/credits', f'<title>C</title><div id=faqwrap>{toc}<p>{long}</p></div>{other}'); check('last page has no next', r['next'] == '', r['next'])
        r = await at('https://strategywiki.org/wiki/Paper_Realm/Castle', f'<title>C</title><div id="mw-content-text"><p>{long}</p><table><tr><td>\u2190 <a href="/wiki/Paper_Realm/Village">Village</a></td><td><a href="/wiki/Paper_Realm">Paper Realm</a></td><td><a href="/wiki/Paper_Realm/Tower">Tower</a> \u2192</td></tr></table></div>'); check('wikis: the arrow marks the next page', r['next'].endswith('/Paper_Realm/Tower'), r['next'])
        r = await at('https://site.test/paper-realm-walkthrough-part-1/', f'<title>C</title><article>{long}</article><a href="/news">Next article</a><a href="/paper-realm-walkthrough-part-2/">Next: The Tower</a>'); check('numbered parts', r['next'].endswith('part-2/'), r['next'])
        r = await at(G, '<title>Just a moment...</title><h1>gamefaqs</h1><p>Performing security verification</p>'); check('never saves a "are you a person" page', r['type'] == 'check'); r = await at('https://gamefaqs.gamespot.com/ps/1-paper-realm/faqs', f'<title>C</title>{other}{long}'); check('or the list of guides', r['type'] == 'list'); await e.goto('about:blank')
        r = await ex(f'<title>W</title><div id=content>{long}<div id="mw-content-text"><h2>Area<span class="mw-editsection">[edit]</span></h2><p onclick="x()">{long}</p><img src="https://example.invalid/m.png" width=300><img src="https://example.invalid/i.gif" width=16><script>1</script><div class="ads">Buy</div><div style="display:none">hidden</div></div></div>')
        check('wiki page', r['type'] == 'html' and r['imgs'] == ['https://example.invalid/m.png'] and 'faq-img:0' in r['body'] and not any(x in r['body'] for x in ['onclick', 'edit]', 'script', 'Buy', 'hidden']), r)
        # pointing out the best guide on a page the person opened
        sg = (ROOT / 'suggest.js').read_text().replace('GAME_NAME', json.dumps('Xenogears')); await e.unroute('https://site.test/**')
        async def pick(path, html):
            await e.route('https://gamefaqs.gamespot.com/**', lambda r: r.fulfill(body='<meta charset=utf-8>' + html, content_type='text/html')); await e.goto('https://gamefaqs.gamespot.com' + path); v = await e.evaluate(sg); await e.unroute('https://gamefaqs.gamespot.com/**'); return json.loads(v) if v else None
        g = '/ps/199365-xenogears'
        r = await pick('/search?game=xenogears', f'<a href="/ps/1-xenosaga">Xenosaga</a><a href="{g}">Xenogears</a><a href="/ps/2-x">Xenogears Perfect Works</a>'); check('finds the game in search results', r['url'].endswith(g + '/faqs'), r)
        r = await pick(g, '<p>x</p>'); check('goes from the game to its guides', r['url'].endswith(g + '/faqs'))
        row = lambda n, t, x: f'<li><div><a href="{g}/faqs/{n}">{t}</a> by <a href="/community/a{n}">Writer{n}</a></div><div>{x}</div></li>'
        r = await pick(g + '/faqs', '<h2>General</h2><ol>' + row(1, 'FAQ/Walkthrough', 'v.1.0, 2001, 900KB') + row(2, 'Guide and Walkthrough', 'v.2.0, 2003, 540KB <b>Highest Rated</b>') + row(3, 'Guide and Walkthrough', '1200KB *Incomplete*') + '</ol><h2>In-Depth</h2><ol>' + row(4, 'Shop List', '1500KB Most Recommended') + '</ol>'); check('names the best rated walkthrough', r['url'].endswith('/faqs/2') and 'Writer2' in r['say'] and 'highest rated' in r['say'], r)
        v = await pick('/search?game=x', '<title>Just a moment...</title>'); check('says when a site is checking for a person', 'person' in v['say'] and v['url'] == ''); check('stays quiet on a guide itself', await pick(g + '/faqs/2', '<pre>x</pre>') is None)
        o = await b.new_page(); await o.add_init_script('delete Element.prototype.replaceChildren'); await o.goto(base); check('an outdated WebView gets told what to do', 'Android System WebView' in await o.inner_text('body')); await o.close()
        check('no page errors', not errs, errs); await b.close()
    print(f'{ok} checks passed')
asyncio.run(main())

"""Makes the pictures in docs/ from the real reader, with made-up games: python3 tests/shots.py"""
import asyncio, base64, http.server, json, pathlib, re, threading
from playwright.async_api import async_playwright
ROOT = pathlib.Path(__file__).resolve().parent.parent; OUT = ROOT / 'docs'; OUT.mkdir(exist_ok=True)
STUB = re.search(r'STUB = """(.*?)"""', (ROOT / 'tests/ui.py').read_text(), re.S).group(1)
class H(http.server.SimpleHTTPRequestHandler):
    def __init__(s, *a): super().__init__(*a, directory=str(ROOT))
    def log_message(s, *a): pass
GAMES = [('Lanternfall', 2, 9), ('Mosswood Tales', 1, 4), ('Saltlight', 0, 3), ('Keeper of the Light', 3, 12)]
async def main():
    srv = http.server.ThreadingHTTPServer(('127.0.0.1', 0), H); threading.Thread(target=srv.serve_forever, daemon=True).start(); base = f'http://localhost:{srv.server_port}'
    async with async_playwright() as p:
        b = await p.chromium.launch()
        async def app(w, h):
            c = await b.new_context(viewport={'width': w, 'height': h}, device_scale_factor=2); g = await c.new_page(); await g.add_init_script(STUB); await g.goto(base + '/web/index.html'); await g.evaluate('App.ready')
            covers = await g.evaluate("""G=>{const o={};for(const [n,i,t] of G){const a=document.createElement('canvas');a.width=256;a.height=144;Scene.paint(a,i,t);const c=document.createElement('canvas');c.width=324;c.height=432;const x=c.getContext('2d');x.imageSmoothingEnabled=false;x.drawImage(a,[96,20,30,130][i],0,108,144,0,0,324,432);x.fillStyle='#000a';x.fillRect(0,336,324,96);x.fillStyle='#fff';x.font='800 34px Overpass';x.textBaseline='middle';const w=n.split(' ');if(w.length>2){x.fillText(w.slice(0,2).join(' '),18,366);x.fillText(w.slice(2).join(' '),18,402)}else x.fillText(n,18,384);o[n]=c.toDataURL('image/jpeg',.9)}return o}""", GAMES)
            src = await g.evaluate('SAMPLE')
            for i, (n, *_) in enumerate(GAMES[::-1]):
                await g.route('**/inbox/**', (lambda body: lambda r: r.fulfill(body=body, content_type='application/json'))(json.dumps({'type': 'text', 'title': n, 'game': n, 'name': 'Walkthrough', 'url': 'u' + n, 'body': src})))
                await g.evaluate("i=>{box=[i];return App.fromNative('inbox')}", {'file': 'a.json', 'kind': 'page'}); await g.wait_for_function('box.length===0'); await g.unroute('**/inbox/**')
                if await g.locator('#gotit').count(): await g.click('#gotit')
                await g.evaluate("App.act('next')"); await g.click('.st:not(.txt) >> nth=0'); await g.click('.st.txt >> nth=1')
            await g.evaluate("c=>App.covers(c)", covers); await g.evaluate("document.querySelector('#toast').hidden=true"); return g
        async def shot(g, n): await g.evaluate("document.querySelector('#toast').hidden=true"); await g.wait_for_timeout(150); await g.screenshot(path=str(OUT / f'{n}.png'))
        t = await app(478, 415); await t.evaluate("document.querySelector('#body').scrollTop=0"); await shot(t, 'read'); await t.click('#aa'); await t.click('#menu [data-set=step][data-val=true]'); await t.click('#menudone'); await shot(t, 'step'); await t.evaluate("App.act('mode')")
        await t.evaluate("App.fromNative('seen',{lines:['Old Lampjaw'],error:null})"); await t.wait_for_timeout(150); await t.screenshot(path=str(OUT / 'where.png')); await t.click('#toast button')
        await t.evaluate("App.go('games')"); await t.evaluate("App.fromNative('game',{name:'Lanternfall',via:'RetroArch'})"); await t.evaluate("App.go('games')"); await shot(t, 'home')
        await t.evaluate("App.fromNative('info',{raUser:'you',ai:true})"); await t.evaluate("App.open([...document.querySelectorAll('.game>button')].find(b=>b.textContent.includes('Lanternfall')).dataset.open)"); await t.click('#next'); await t.click('#next'); await t.evaluate("App.go('find')"); await t.fill('#q', 'Where do I get the Moss Key?'); await t.click('#ask')
        call = await t.evaluate("calls.filter(c=>c[0]==='ask').pop()"); n = next(x.split(']')[0] for x in call[3].split('\n\n[')[1:] if 'owl drops' in x)      # cite the step that really says it
        await t.evaluate("a=>App.fromNative('answer',a)", {'id': call[1], 'text': f'Blow the Brass Whistle beside the hollow log in Mosswood. An owl drops the key [{n}].'}); await t.wait_for_selector('.cite'); await shot(t, 'ask')
        f = await app(752, 749); await f.evaluate("App.fromNative('info',{companion:false})"); await f.evaluate("document.querySelector('#body').scrollTop=0"); await shot(f, 'fold')
        # the banner: the reader on a two-screen handheld, under one of its own scenes
        m = await b.new_page(viewport={'width': 1280, 'height': 640}, device_scale_factor=2); await m.goto(base + '/tests/banner.html'); await m.evaluate('document.fonts.ready'); await m.wait_for_function('window.ready'); await m.screenshot(path=str(OUT / 'banner.png'))
        await b.close()
asyncio.run(main())

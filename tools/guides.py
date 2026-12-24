"""Builds web/guides.txt, which game has a guide where, from Wikidata (free for any use, CC0): python3 tools/guides.py

One game per line, tab separated: names (| between), GameFAQs IDs (; between, best known first), StrategyWiki page, IGN wiki page.
It holds page addresses only, never anything from those sites.
"""
import collections, json, pathlib, re, sys, time, urllib.parse, urllib.request
UA = {'User-Agent': 'FAQYeah-index/0.4 (https://github.com/vyse8/faq-yeah)', 'Accept': 'application/sparql-results+json', 'Content-Type': 'application/x-www-form-urlencoded'}
def q(s):
    for n in range(4):
        try: return [{k: v['value'] for k, v in r.items()} for r in json.load(urllib.request.urlopen(urllib.request.Request('https://query.wikidata.org/sparql', urllib.parse.urlencode({'query': s}).encode(), UA), timeout=120))['results']['bindings']]
        except Exception as e: print('retry', e, file=sys.stderr); time.sleep(20 * (n + 1))
    raise SystemExit('Wikidata did not answer')
G = collections.defaultdict(lambda: {'n': [], 'gf': [], 'sw': '', 'ign': ''})
for r in q('SELECT ?i ?v ?pc WHERE { ?i p:P4769 ?s. ?s ps:P4769 ?v. OPTIONAL { ?s pq:P400 ?pl. ?pl wdt:P6078 ?pc } }'):
    x = (r['v'] + (':' + r['pc'] if r.get('pc') else '')); L = G[r['i']]['gf']
    if r['v'].isdigit() and not any(y.split(':')[0] == r['v'] for y in L): L.append(x)
for p, k in [('P9075', 'sw'), ('P12235', 'ign')]:
    time.sleep(2)
    for r in q(f'SELECT ?i ?v WHERE {{ ?i wdt:{p} ?v }}'):
        if not G[r['i']][k] or len(r['v']) < len(G[r['i']][k]): G[r['i']][k] = r['v']
ids = list(G)
for at in range(0, len(ids), 1500):
    vals = ' '.join('wd:' + i.rsplit('/', 1)[1] for i in ids[at:at + 1500]); time.sleep(1)
    for r in q('SELECT ?i ?l ?a WHERE { VALUES ?i { %s } { ?i rdfs:label ?l FILTER(LANG(?l) IN ("en","mul")) } UNION { ?i skos:altLabel ?a FILTER(LANG(?a)="en") } }' % vals):
        n = G[r['i']]['n']; t = re.sub(r'[\t\n|]', ' ', r.get('l') or r.get('a')).strip()
        if t and t not in n: n.insert(0, t) if r.get('l') else n.append(t)
rows = []
for g in G.values():
    if not g['n']: continue
    names = [g['n'][0]] + sorted((x for x in g['n'][1:] if len(x) > 3 and x.isascii()), key=len)[:3]
    rows.append('\t'.join(['|'.join(names), ';'.join(g['gf'][:8]), g['sw'], g['ign']]))
rows.sort(key=str.lower); p = pathlib.Path(__file__).resolve().parent.parent / 'web/guides.txt'; p.write_text('\n'.join(rows) + '\n')
print(len(rows), 'games', p.stat().st_size, 'bytes', sum('\t\t' not in r.split('\t', 1)[1][:1] and bool(r.split('\t')[1]) for r in rows), 'GameFAQs', sum(bool(r.split('\t')[2]) for r in rows), 'StrategyWiki', sum(bool(r.split('\t')[3]) for r in rows), 'IGN', file=sys.stderr)

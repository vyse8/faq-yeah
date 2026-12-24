"""Asks the real Wikibooks what it has, politely: one request at a time, saying who is asking."""
import json, time, urllib.parse, urllib.request
def api(**q):
    time.sleep(1); u = 'https://en.wikibooks.org/w/api.php?' + urllib.parse.urlencode({'format': 'json', 'formatversion': 2, **q})
    return json.load(urllib.request.urlopen(urllib.request.Request(u, headers={'User-Agent': 'FAQYeah-test/0.2 (https://github.com/vyse8/faq-yeah)'}), timeout=30))
for game in ['Golden Sun', 'Chrono Trigger', 'Final Fantasy VI', 'Super Mario 64', 'Pokémon Ruby and Sapphire', 'Castle of the Winds', 'The Legend of Zelda: Ocarina of Time', 'Final Fantasy VII', 'Metroid Prime', 'Super Metroid', 'EarthBound', 'RuneScape', 'Morrowind', 'Diablo II', 'Kingdom Hearts']:
    r = api(action='query', generator='allpages', gapnamespace=0, gapfilterredir='nonredirects', gaplimit=200, prop='info', gapprefix=game).get('query', {}).get('pages', [])
    r = {x['title']: x['length'] for x in r if x['title'] == game or x['title'].startswith(game + '/')}; print('LIVE', game, len(r), 'pages', sum(r.values()), 'bytes', list(r)[:4])
# Covers: the same requests the app makes, for a few games from the shipped list.
def head(u):
    time.sleep(.5); r = urllib.request.urlopen(urllib.request.Request(u, headers={'User-Agent': 'FAQYeah-test/0.3 (https://github.com/vyse8/faq-yeah)'}), timeout=30); b = r.read(); return r.status, len(b), b[:4]
for sys_, name in [('Sony - PlayStation', 'Xenogears (USA) (Disc 1)'), ('Nintendo - Super Nintendo Entertainment System', 'Chrono Trigger (USA)'), ('Nintendo - Nintendo 64', 'Legend of Zelda, The - Ocarina of Time (USA)'), ('Nintendo - Game Boy Advance', 'Golden Sun (USA, Europe)')]:
    try: print('COVER', name, head('https://raw.githubusercontent.com/libretro-thumbnails/' + urllib.parse.quote(sys_.replace(' ', '_')) + '/HEAD/Named_Boxarts/' + urllib.parse.quote(name) + '.png'))
    except Exception as e: raise SystemExit(f'COVER {name} {e}')
for game in ['Hollow Knight', 'Stardew Valley', 'Hades', 'Celeste']:
    time.sleep(1); u = 'https://en.wikipedia.org/w/api.php?' + urllib.parse.urlencode({'format': 'json', 'formatversion': 2, 'action': 'query', 'generator': 'search', 'gsrlimit': 6, 'prop': 'pageimages|description', 'piprop': 'thumbnail', 'pithumbsize': 480, 'pilicense': 'any', 'gsrsearch': game + ' video game'})
    r = json.load(urllib.request.urlopen(urllib.request.Request(u, headers={'User-Agent': 'FAQYeah-test/0.3 (https://github.com/vyse8/faq-yeah)'}), timeout=30)); print('WIKI', game, [(x['title'], x.get('description'), 'thumbnail' in x) for x in r['query']['pages'][:4]] if 'query' in r else r)

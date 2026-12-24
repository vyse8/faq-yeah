"""Asks the real Wikibooks what it has, politely: one request at a time, saying who is asking."""
import json, time, urllib.parse, urllib.request
def api(**q):
    time.sleep(1); u = 'https://en.wikibooks.org/w/api.php?' + urllib.parse.urlencode({'format': 'json', 'formatversion': 2, **q})
    return json.load(urllib.request.urlopen(urllib.request.Request(u, headers={'User-Agent': 'FAQYeah-test/0.2 (https://github.com/vyse8/faq-yeah)'}), timeout=30))
for game in ['Golden Sun', 'Chrono Trigger', 'Final Fantasy VI', 'Super Mario 64', 'Pokémon Ruby and Sapphire', 'Castle of the Winds', 'The Legend of Zelda: Ocarina of Time', 'Final Fantasy VII', 'Metroid Prime', 'Super Metroid', 'EarthBound', 'RuneScape', 'Morrowind', 'Diablo II', 'Kingdom Hearts']:
    r = api(action='query', generator='allpages', gapnamespace=0, gapfilterredir='nonredirects', gaplimit=200, prop='info', gapprefix=game).get('query', {}).get('pages', [])
    r = {x['title']: x['length'] for x in r if x['title'] == game or x['title'].startswith(game + '/')}; print('LIVE', game, len(r), 'pages', sum(r.values()), 'bytes', list(r)[:4])

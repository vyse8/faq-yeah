"""Asks the real Wikibooks what it has, politely: one request at a time, saying who is asking."""
import json, time, urllib.parse, urllib.request
def api(**q):
    time.sleep(1); u = 'https://en.wikibooks.org/w/api.php?' + urllib.parse.urlencode({'format': 'json', 'formatversion': 2, **q})
    return json.load(urllib.request.urlopen(urllib.request.Request(u, headers={'User-Agent': 'FAQYeah-test/0.2 (https://github.com/vyse8/faq-yeah)'}), timeout=30))
for game in ['Golden Sun', 'Chrono Trigger', 'Final Fantasy VI', 'Super Mario 64', 'Pokemon', 'Castle of the Winds', 'Zelda']:
    r = api(action='query', list='search', srnamespace=0, srlimit=20, srsearch=f'intitle:"{game}"')['query']['search']; print(game, '->', sorted({x['title'].split('/')[0] for x in r})[:8])
for cat in ['Category:Shelf:Video game strategy guides', 'Category:Shelf:Video games', 'Category:Shelf:Video games/all books', 'Category:Shelf:Games', 'Category:Video game strategy guides', 'Category:Book:Wikibooks Stacks/Departments/Recreation']:
    r = api(action='query', list='categorymembers', cmtitle=cat, cmlimit=500)['query']['categorymembers']; print(cat, len(r), [x['title'].replace('Book:', '').replace('Category:', '') for x in r][:80])

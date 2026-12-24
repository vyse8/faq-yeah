import json, time, urllib.parse, urllib.request
def api(**q):
    time.sleep(.7); return json.load(urllib.request.urlopen(urllib.request.Request('https://en.wikibooks.org/w/api.php?' + urllib.parse.urlencode({'format': 'json', 'formatversion': 2, **q}), headers={'User-Agent': 'FAQYeah-test/0.6 (https://github.com/vyse8/faq-yeah)'}), timeout=30))
out = {}
for g in ['Chrono Trigger', 'Final Fantasy VII', 'The Legend of Zelda: Ocarina of Time', 'Final Fantasy VI', 'Super Mario 64']:
    r = api(action='query', generator='allpages', gapnamespace=0, gapfilterredir='nonredirects', gaplimit=200, gapprefix=g)['query']['pages']; T = [x['title'] for x in r if x['title'] == g or x['title'].startswith(g + '/')]
    out[g] = {t: api(action='parse', prop='text', redirects=1, disableeditsection=1, disabletoc=1, page=t)['parse']['text'] for t in T if 'rint' not in t}
print(json.dumps(out))

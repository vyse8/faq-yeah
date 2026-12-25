"""How real Snatcher and Xenogears guides are laid out, with stand-in words. Their text belongs to their authors, so none of it is here."""
say=lambda n=3:' '.join(['Look around, talk to everyone here, then head for the exit when nothing new comes up.']*n)
wrap=lambda n=5:'\n'.join(['Look around the area and talk to everyone here, then head for the exit when','nothing new comes up. Save first if you can.']*n)
# Snatcher, cheatcc.com: bold lines inside paragraphs, rules between places
A={1:('Snatch',['Junker HQ','Factory Ruins','Junker HQ','Alton Plaza','Plato’s Cavern','Gillian’s apartment','Gibson’s house','Outer Heaven','Junker HQ','Ivan’s apartment','Freddy’s apartment']),2:('Cure',['Junker HQ','Alton Plaza','Oleen Hospital','Gibson’s house','Junker HQ','Alton Plaza','Gillian’s apartment','Queen’s Hospital','Outer Heaven','Junker HQ','Queen’s Hospital','Junker HQ']),3:('Junk',['','Church'])}
h='<h1>Cheat Code Central: Snatcher Strategy Guide</h1><p>Snatcher Strategy Guide</p>'
for n,(t,L) in A.items():
    for i,p in enumerate(L):
        lead=(f'ACT {n}: {t}<br>' if i==0 else '')+(f'<u>{p}:</u>' if p else '')
        h+=f'<p><b>{lead}</b>{"<br>" if p else ""}{say(2)}</p><p>{say()}</p><p>{say(2)}</p>'
        if n==3 and i==0: h+='<blockquote><p>ULTRAVIOLET RAYS<br>UNDERPASS<br>SNEEZE<br>SNOW 9<br>MOSCOW</p></blockquote>'
        h+='<hr>'
h+='<p>Neo Kobe phone directory</p>'+''.join(f'<p>{x}</p>' for x in ('Cupid Love Line 55-6666','Fire Department 119','Jeremy 41-6766','JORDAN 256-128'))+'<h2><a>Back To The Last Page</a></h2>'
# Xenogears, almarsguides.com: one page a chapter, bold tips, broken lines as steps
x=''
for c in (1,2,3): x+=f'<h1>Xenogears Walkthrough - Chapter {c}</h1>'+f'<p>{say(4)} You can get <em><strong>200G</strong></em> here.</p>'*12+f'<p><strong>Fei Raijin Deathblow:</strong> Triangle, X</p><p><strong>Tip:</strong> {say(1)}</p><p>To Advance The Story:</p><p>1. On the west side, talk with the nun.<br>2. Go east and talk with the two old people near the grate, then inspect it.<br>3. Find the kid.<br>4. Return to the old guy.</p><p>{say(5)}</p>'
# Old hand-made page: no paragraphs at all, only line breaks
o='<b>Village of Lahan</b><br><br>Items found: 200G, 120G.<br><br>'+say(3)+'<br><br>'+say(3)+'<br><br><b>Black Moon Forest</b><br><br>Items found: 2 Aquasols.<br><br>'+say(4)+'<br><br><b>City of Dazil</b><br><br>'+say(3)
# Xenogears, Layzie Liu's FAQ
T='~'*72;E='='*72;D='-'*72;K='`'*74
f=f'Xenogears FAQ/Walkthrough\nby Someone\n\n{T}\nVERSIONS/UPDATES\n{T}\n{wrap(1)}\n\n{T}\nTABLE OF CONTENTS\n{T}\nI. Introduction\nII. Disc One Walkthrough\n    1. Lahan\n    2. Mountain Path\nIII. Disc Two Walkthrough\n\n{T}\nI. INTRODUCTION\n{T}\n{wrap(2)}\n\n{T}\nII. DISC ONE WALKTHROUGH\n{T}\n\n'
P=['LAHAN',"CITAN'S HOUSE",'BATTLE AT LAHAN','BLACKMOON FOREST','DESERT TOWN DAZIL','THROUGH THE DESERT','DESERT ATTACK','STALACTITE CAVE','THE YGGDRASIL',"BART'S HIDEOUT",'AVEH','RESCUING MARGIE','NISAN','RECAPTURING AVEH','D BLOCK OF NORTUNE',"NORTUNE'S SEWERS",'THE NEW CHAMP','THE THAMES','SABOTAGE','THE LOSS OF FEI']
shop=lambda n:f'{n}\n{D}\nITEMS: Aquasol……….10          Rosesol……….50\n       Zetasol……….200         Physisol……….30\nWEAPONS: Leather Vest……….100          Iron Vest……….450\n{D}\n\n'
boss=lambda n,k:f'{k}\n{n}\nHP: 1200\nEXPERIENCE GAINED: 300\nTREASURE GAINED: AQUASOL\nGOLD GAINED: 50\nCURRENT LEVEL-Fei: 9\n              Citan: 8\n\n{wrap(2)}\n{k}\n\n'
def disc(L,s):
    r=''
    for i,p in enumerate(L):
        r+=f'{E}\n{i+1}. {p}\n{E}\n\n'+(wrap(8)+'\n\n')*s
        if i%3==1: r+=shop(p+' ITEM SHOP')
        if i%3==0 and i: r+=boss(['RANKAR DRAGON','WYRM','WANDKNIGHTS (x2)','VIERGE','REDRUM','DORA'][i//3-1],[T,K][i%2])
        r+=wrap(3)+'\n\n'
    return r
f+=disc(P,9)+f'{T}\nIII. DISC TWO WALKTHROUGH\n{T}\n\n'+disc(['THE BEGINNING OF THE END','MERKABA','DEUS'],3)+f'{T}\nIV. CREDITS\n{T}\nThanks to everyone.\n'
# Xenogears, David Johnson's: "Place:" straight on top of the text
j='Part One: Basic Gameplay Functions\nXenogears can be pretty confusing to those that do not know how it works at all.\n\nPart Two: The Walkthrough\n\nDisc One:\n\n'+'\n\n'.join(f'{p}:\n{wrap(4)}' for p in ['Lahan Village','Lahan in Flames','Forest','Dazil','The Desert','Stalactite Cave','Yggdrasil'])+'\n\nDisc Two:\n\n'+'\n\n'.join(f'{p}:\n{wrap(4)}' for p in ['The Escape','Merkaba','Deus'])
GUIDES = {'snatcher': ('html', h), 'chapters': ('html', x), 'oldpage': ('html', o), 'numbered': ('text', f), 'labels': ('text', j)}

"""Builds web/covers.txt, the list of games FAQ Yeah can find a cover for: python3 tools/covers.py [work folder]

It holds names only. The app fetches a picture from libretro's thumbnail library on GitHub when it shows that game.
Each console is a line starting with '#', its libretro name and a short name, then one file name per line without '.png'.
"""
import pathlib, re, subprocess, sys
WORK = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else '/tmp/lt/t'); WORK.mkdir(parents=True, exist_ok=True)
SYS = '''Sony - PlayStation|PlayStation
Nintendo - Super Nintendo Entertainment System|SNES
Nintendo - Nintendo 64|Nintendo 64
Nintendo - Game Boy Advance|Game Boy Advance
Sony - PlayStation 2|PlayStation 2
Nintendo - GameCube|GameCube
Nintendo - Nintendo DS|Nintendo DS
Nintendo - Nintendo 3DS|Nintendo 3DS
Sony - PlayStation Portable|PSP
Nintendo - Nintendo Entertainment System|NES
Sega - Mega Drive - Genesis|Genesis
Nintendo - Game Boy Color|Game Boy Color
Nintendo - Game Boy|Game Boy
Nintendo - Wii|Wii
Nintendo - Wii U|Wii U
Sony - PlayStation 3|PlayStation 3
Sony - PlayStation 4|PlayStation 4
Sony - PlayStation Vita|PS Vita
Sega - Dreamcast|Dreamcast
Sega - Saturn|Saturn
Sega - Mega-CD - Sega CD|Sega CD
Microsoft - Xbox|Xbox
Microsoft - Xbox 360|Xbox 360
Sega - Game Gear|Game Gear
Sega - Master System - Mark III|Master System
Sega - 32X|32X
NEC - PC Engine - TurboGrafx 16|TurboGrafx-16
NEC - PC Engine CD - TurboGrafx-CD|TurboGrafx-CD
SNK - Neo Geo Pocket Color|Neo Geo Pocket Color
SNK - Neo Geo CD|Neo Geo CD
Nintendo - Virtual Boy|Virtual Boy
Atari - Lynx|Lynx
Atari - 7800|Atari 7800
Atari - 2600|Atari 2600
Bandai - WonderSwan Color|WonderSwan Color
ScummVM|ScummVM
DOS|PC'''.split('\n')
BAD = re.compile(r'\((?:[^)]*\b(?:Beta|Proto\w*|Demo|Sample|Kiosk|Pirate|Unl|Hack|Aftermarket|Program|Debug|Taikenban|Trial|Test|Tech|BIOS|Video|DLC|Update|Alt|Virtual Console)\b[^)]*)\)|\[|Demo Disc|Multiboot|^\d+ (in|-in-) ', re.I)
def score(n):
    s = 0 if 'USA' in n else 1 if '(World' in n else 2 if 'Europe' in n else 3 if re.search(r'Australia|UK|\(En', n) else 5 if 'Japan' in n else 4
    return (s, bool(re.search(r'\(Disc [2-9B-Z]', n)), bool(re.search('Rev|Virtual Console|Collection|Switch', n)), len(n), n)
out, total = [], 0
for line in SYS:
    lib, short = line.split('|'); repo = lib.replace(' ', '_'); at = WORK / repo
    if not at.exists(): subprocess.run(['git', 'clone', '-q', '--depth', '1', '--filter=blob:none', '--no-checkout', f'https://github.com/libretro-thumbnails/{repo}.git', str(at)], check=True)
    r = subprocess.run(['git', '-C', str(at), 'ls-tree', '-z', 'HEAD:Named_Boxarts'], check=True, capture_output=True).stdout.decode('utf8', 'replace').split('\0')
    best = {}
    for x in r:
        if not x.startswith('100') or not x.endswith('.png'): continue        # links to other files are left out
        n = x.split('\t', 1)[1][:-4]
        if BAD.search(n) or '\n' in n: continue
        k = re.sub(r'[^\w]+', ' ', re.sub(r'\([^)]*\)', '', n)).strip().lower()
        if k and (k not in best or score(n) < score(best[k])): best[k] = n
    names = sorted(best.values()); total += len(names); out += [f'#{lib}|{short}', *names]; print(len(names), lib)
p = pathlib.Path(__file__).resolve().parent.parent / 'web/covers.txt'; p.write_text('\n'.join(out) + '\n'); print(total, 'games', p.stat().st_size, 'bytes')

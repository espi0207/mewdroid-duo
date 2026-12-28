#!/usr/bin/env python3
"""own_drawings.py [--write]: counts what each of the five classes draws (assets/own) and compares it with own_drawings.txt.
Per class: names the game can ask for, frames of all of them, and different drawings. Nothing may point to a drawing that is not in the file,
A name may be blank: the base of an effect is empty and its layers (_D, _L...) draw. The number of shapes stored is not compared: the generator keeps equal ones once, and that loses nothing."""
import os, sys, zipfile, zlib, hashlib
HERE = os.path.dirname(os.path.abspath(__file__)); OWN = os.path.join(HERE, '../android/app/src/main/assets/own/'); LIST = os.path.join(HERE, 'own_drawings.txt')

def tags(d, p=0):
    while p + 2 <= len(d):
        h = int.from_bytes(d[p:p+2], 'little'); p += 2; n = h & 63
        if n == 63: n = int.from_bytes(d[p:p+4], 'little'); p += 4
        yield h >> 6, d[p:p+n]; p += n

def read(b):
    if b[:1] == b'C': b = b[:8] + zlib.decompress(b[8:])
    d = b[8:]; n = d[0] >> 3; return list(tags(d, (5 + 4 * n + 7) // 8 + 4))

def look(b):
    shapes, sprites, names, wrong = {}, {}, {}, []
    for t, d in read(b):
        i = int.from_bytes(d[:2], 'little')
        if t in (2, 22, 32, 83): shapes[i] = hashlib.md5(d[2:]).hexdigest()
        elif t in (6, 20, 21, 35, 36, 90): shapes[i] = 'image'
        elif t == 39:
            use, frames, seen = set(), 0, 0
            for u, e in tags(d, 4):
                if u == 1: frames += 1
                elif u == 26 and e[0] & 2: use.add(int.from_bytes(e[3:5], 'little'))
                elif u == 70 and e[0] & 2:
                    q = 4
                    if e[1] & 8: q = e.index(0, q) + 1        # a class name goes before the number
                    use.add(int.from_bytes(e[q:q+2], 'little'))
            sprites[i] = (frames, use)
        elif t == 76:
            p = 2
            for _ in range(i):
                k = int.from_bytes(d[p:p+2], 'little'); q = d.index(0, p + 2); names[d[p+2:q].decode()] = k; p = q + 1
        elif t == 56:
            p = 2
            for _ in range(i):
                k = int.from_bytes(d[p:p+2], 'little'); q = d.index(0, p + 2); names[d[p+2:q].decode()] = k; p = q + 1
    def drawn(i, deep=0):
        if i in shapes: return {shapes[i]}
        if i not in sprites or deep > 20: return set()
        return set().union(*(drawn(u, deep + 1) for u in sprites[i][1])) if sprites[i][1] else set()
    for i, (f, use) in sprites.items():
        for u in use:
            if u not in shapes and u not in sprites: wrong.append(f'sprite {i} uses {u}, which is not there')
    got = {}
    for n, i in sorted(names.items()): got[n] = (sprites[i][0] if i in sprites else 1, len(drawn(i)))
    return got, wrong

def main():
    out, bad = [], 0
    for name in (l.split()[0] for l in open(OWN + 'list.txt')):
        z = zipfile.ZipFile(OWN + name + '.zip')
        for f in (f for f in z.namelist() if f.endswith('.swf')):
            got, wrong = look(z.read(f))
            for w in wrong: print('WRONG', name, w); bad += 1
            out += [f'{name} {n} {a} {b}' for n, (a, b) in got.items()]
            print(name, len(got), 'names', sum(a for a, _ in got.values()), 'frames', sum(b for _, b in got.values()), 'drawings', sum(not b for _, b in got.values()), 'blank')
    if '--write' in sys.argv: open(LIST, 'w').write('\n'.join(out) + '\n'); return bad
    old = open(LIST).read().split('\n')[:-1]; key = lambda l: tuple(l.split()[:2]); new = {key(l): l for l in out}
    for l in old:
        if new.get(key(l)) != l: print('WRONG was', l, '- now', new.get(key(l), 'missing')); bad += 1
    for k in new.keys() - {key(l) for l in old}: print('NOT LISTED', new[k]); bad += 1
    return bad
if __name__ == '__main__': b = main(); print(f'{b} wrong' if b else 'all the drawings are there'); sys.exit(b > 0)

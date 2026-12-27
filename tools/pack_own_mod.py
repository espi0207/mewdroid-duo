#!/usr/bin/env python3
"""pack_own_mod.py <mods folder> <Mod>: packs that mod of assets/own again, its picture as it is; the others must come out the same."""
import hashlib, io, os, sys, zipfile
OWN = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../android/app/src/main/assets/own/')
DIRS = {'Hacker': 'hacker', 'Grandmaster': 'gran-maestro', 'Chef': 'cocinero', 'Handyman': 'chapuzas', 'Bomber': 'bombardero'}

def pack(root, name):
    d = os.path.join(root, DIRS[name], name); b = io.BytesIO()
    with zipfile.ZipFile(b, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for path in sorted(os.path.join(r, f) for r, _, fs in os.walk(d) for f in fs):
            i = zipfile.ZipInfo(name + '/' + os.path.relpath(path, d).replace(os.sep, '/'), (2026, 1, 1, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED; i.external_attr = 0o644 << 16
            z.writestr(i, open(path, 'rb').read())
    return b.getvalue()

root, which = sys.argv[1:3]; out = []
for name, sha in (l.split() for l in open(OWN + 'list.txt')):
    b = pack(root, name); g = hashlib.sha256(b).hexdigest(); print(name, 'same' if g == sha else 'CHANGED')
    if g != sha:
        if name != which: sys.exit(f'{name} has changed too: nothing in the list was written')
        open(OWN + name + '.zip', 'wb').write(b)
    out.append(f'{name} {g}\n')
open(OWN + 'list.txt', 'w').writelines(out)

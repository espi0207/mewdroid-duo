#!/usr/bin/env python3
"""pack_own_mod.py <mods folder> <Mod>...: packs those mods of assets/own again, their pictures as they are; the others must come out the same, or nothing is written."""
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
        i = zipfile.ZipInfo(name + '/LICENSE.txt', (2026, 1, 1, 0, 0, 0)); i.compress_type = zipfile.ZIP_DEFLATED; i.external_attr = 0o644 << 16
        z.writestr(i, open(OWN + 'LICENSE-MODS.md', 'rb').read())
    return b.getvalue()

root, which = sys.argv[1], sys.argv[2:]; out = []; new = {}
for name, sha in (l.split() for l in open(OWN + 'list.txt')):
    b = pack(root, name); g = hashlib.sha256(b).hexdigest(); print(name, 'same' if g == sha else 'CHANGED')
    if g != sha:
        if name not in which: sys.exit(f'{name} has changed too: nothing was written')
        new[name] = b
    out.append(f'{name} {g}\n')
for name, b in new.items(): open(OWN + name + '.zip', 'wb').write(b)
open(OWN + 'list.txt', 'w').writelines(out)

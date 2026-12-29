#!/usr/bin/env python3
"""Packs espi0207's own mods into the app: one ZIP and one picture each, and list.txt with their SHA-256.
The same files give the same ZIP. usage: pack_own_mods.py <pictures dir> <mod dir>..."""
import hashlib, os, sys, zipfile
from PIL import Image
out = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../android/app/src/main/assets/own')
os.makedirs(out, exist_ok=True)
lines = []
for d in sys.argv[2:]:
    d = d.rstrip('/'); name = os.path.basename(d); to = os.path.join(out, name + '.zip')
    with zipfile.ZipFile(to, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for path in sorted(os.path.join(r, f) for r, _, fs in os.walk(d) for f in fs):
            i = zipfile.ZipInfo(name + '/' + os.path.relpath(path, d).replace(os.sep, '/'), (2026, 1, 1, 0, 0, 0))
            i.compress_type = zipfile.ZIP_DEFLATED; i.external_attr = 0o644 << 16
            with open(path, 'rb') as f: z.writestr(i, f.read())
        i = zipfile.ZipInfo(name + '/LICENSE.txt', (2026, 1, 1, 0, 0, 0)); i.compress_type = zipfile.ZIP_DEFLATED; i.external_attr = 0o644 << 16
        with open(os.path.join(out, 'LICENSE-MODS.md'), 'rb') as f: z.writestr(i, f.read())
    im = Image.open(os.path.join(sys.argv[1], name + '.png')).convert('RGBA'); im.thumbnail((168, 168), Image.LANCZOS); im.save(os.path.join(out, name + '.png'), optimize=True)
    with open(to, 'rb') as f: lines.append(name + ' ' + hashlib.sha256(f.read()).hexdigest())
with open(os.path.join(out, 'list.txt'), 'w') as f: f.write('\n'.join(lines) + '\n')

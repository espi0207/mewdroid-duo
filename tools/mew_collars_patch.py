#!/usr/bin/env python3
# MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
# SPDX-License-Identifier: GPL-3.0-or-later
"""The pause menu and more than 14 classes (runtime/src/mew_collars.c), for the AOT build: after the call that fills its list. Can be run twice."""
import pathlib, re, sys
gen = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else 'gen')
for f in sorted(gen.glob('recomp_funcs_*.c')):
    s = f.read_text()
    i = s.find('\nvoid L_00014028C2D0(CPU *c_)\n{')
    if i < 0: continue
    if 'mew_collars_fit' in s: print('already there'); sys.exit(0)
    e = s.index('\n}\n', i); body = s[i:e]
    m = re.findall(r'^.*L_0001402322B0\(.*$', body, re.M)
    assert len(m) == 1, m
    print(m[0])
    body = body.replace(m[0], '    { uint64_t list_ = c->rdx;\n' + m[0] + '\n    mew_collars_fit(list_); }')
    f.write_text(s[:i] + '\nvoid mew_collars_fit(uint64_t list);' + body + s[e:])
    print('patched', f); break
else: sys.exit('L_00014028C2D0 is not there')

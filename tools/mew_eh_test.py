#!/usr/bin/env python3
# MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
# SPDX-License-Identifier: GPL-3.0-or-later
"""The exception tables of Mewgenics read twice, here and by runtime/include/eh64.c:  python3 tools/mew_eh_test.py <Mewgenics.exe>
See tools/mew_eh_test.c."""
import os, struct, subprocess, sys, tempfile

root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
f = open(sys.argv[1], 'rb').read()
pe = struct.unpack_from('<I', f, 0x3c)[0]
nsec, optsize = struct.unpack_from('<H', f, pe + 6)[0], struct.unpack_from('<H', f, pe + 20)[0]
opt = pe + 24
size = struct.unpack_from('<I', f, opt + 56)[0]
m = bytearray(size)
m[:0x1000] = f[:0x1000]
for i in range(nsec):
    vs, va, rs, ra = struct.unpack_from('<IIII', f, opt + optsize + 40 * i + 8)
    n = min(vs, rs)
    m[va:va + n] = f[ra:ra + n]
u32 = lambda a: struct.unpack_from('<I', m, a)[0]


class At:
    def __init__(s, p): s.p = p
    def byte(s): s.p += 1; return m[s.p - 1]
    def rva(s): s.p += 4; return u32(s.p - 4)
    def num(s):
        ones = 0
        while ones < 4 and m[s.p] >> ones & 1: ones += 1
        if ones == 4: s.p += 1; return s.rva()
        v = int.from_bytes(m[s.p:s.p + ones + 1], 'little') >> (ones + 1)
        s.p += ones + 1
        return v


handlers = {}
pdata, psize = struct.unpack_from('<II', f, opt + 112 + 24)
funcs = []
for o in range(pdata, pdata + psize, 12):
    b, e, u = struct.unpack_from('<III', m, o)
    if b and m[u] >> 3 & 3 and not m[u] >> 3 & 4:
        q = u + 4 + 2 * (m[u + 2] + 1 & ~1)
        funcs.append((b, u32(q), u32(q + 4)))
        handlers[u32(q)] = handlers.get(u32(q), 0) + 1
v4 = max(handlers, key=handlers.get)                                    # __CxxFrameHandler4
magic = lambda d: 0x1000 < d < size - 64 and u32(d) >> 4 == 0x1993052
v3 = {h for _, h, d in funcs if magic(d)}
# __GSHandlerCheck_EH4 jumps to the same place after its check: the one other handler whose data are all tables like these
def table(d):
    return 0x1000 < d < size - 64 and not magic(d) and not m[d] & 0x82
gs = [h for h in handlers if h != v4 and h not in v3 and all(table(d) for _, g, d in funcs if g == h)]
lines = []
for fn, h, d in funcs:
    if h != v4 and h not in gs: continue
    a = At(d); head = a.byte()
    if head & 0x82: continue
    if head & 4: a.num()
    uw = a.rva() if head & 8 else 0
    tr = a.rva() if head & 16 else 0
    ip = a.rva()
    states = []
    if uw:
        a = At(uw); n = a.num(); where = {}
        for i in range(n):
            s = a.p; v = a.num(); kind = v & 3
            act = a.rva() if kind else 0
            obj = a.num() if kind in (1, 2) else 0
            where[s] = i
            states.append((kind, where.get(s - (v >> 2), -1), act, obj))
    def destroy(st, to):
        o = ''
        while st > to:
            kind, up, act, obj = states[st]
            if kind: o += ' %x:%d' % (act, {1: obj, 2: obj + 1, 3: 0}[kind])
            st = up
        return o
    a = At(ip) if ip else None
    at = fn; seen = []
    for _ in range(a.num() if a else 0):
        at += a.num(); seen.append((at, a.num() - 1))
    for at, _ in seen:
        st = [s for x, s in seen if x <= at][-1]
        o = '%x %x %d d%s' % (fn, at, st, destroy(st, -1))
        if tr:
            t = At(tr)
            for _ in range(t.num()):
                lo, hi, top, hs = t.num(), t.num(), t.num(), t.rva()
                if not lo <= st <= hi: continue
                o += ' | t%d%s' % (lo, destroy(st, lo))
                c = At(hs)
                for _ in range(c.num()):
                    b = c.byte()
                    adj = c.num() if b & 1 else 0
                    ty = c.rva() if b & 2 else 0
                    obj = c.num() if b & 4 else 0
                    funclet = c.rva()
                    go = [c.rva() if b & 8 else fn + c.num() for _ in range(b >> 4 & 3)] + [0, 0]
                    o += ' c%x,%x,%x,%d,%x,%x' % (funclet, adj, ty, obj, go[0], go[1])
        lines.append(o)
with tempfile.TemporaryDirectory() as t:
    open(t + '/image', 'wb').write(m)
    subprocess.run([os.environ.get('CC', 'cc'), '-O1', '-g', '-fsanitize=undefined', '-fno-sanitize=alignment', '-Wno-unused', '-I' + root + '/runtime/include', '-I' + root + '/runtime/src',
                    '-o', t + '/eh', root + '/tools/mew_eh_test.c'], check=True)
    got = subprocess.run([t + '/eh', t + '/image'], capture_output=True, text=True)
print(got.stderr[:600], end='')
got = got.stdout.splitlines()
bad = [(a, b) for a, b in zip(lines, got) if a != b]
print('%d functions, %d places, %d objects to destroy, %d catch blocks seen; %d different, %d lines missing' % (
    len({l.split()[0] for l in lines}), len(lines), sum(l.count(':') for l in lines), sum(l.count(' c') for l in lines), len(bad), abs(len(lines) - len(got))))
for a, b in bad[:5]: print('here', a[:200], '\n  C ', b[:200])
sys.exit(bool(bad or len(lines) != len(got)))

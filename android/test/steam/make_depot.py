# MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
# SPDX-License-Identifier: GPL-3.0-or-later
"""make_depot.py <dir>: two made-up versions of a "game" that share most of their pieces, not in the same places, with their lists as Steam writes them, and depot.json for fake_steam.py."""
import hashlib,json,os,random,struct,sys,zlib
def v(x):
    o=b''
    while x>127: o+=bytes([x&127|128]); x>>=7
    return o+bytes([x])
num=lambda f,x: v(f<<3)+v(x); lb=lambda f,b: v(f<<3|2)+v(len(b))+b; f32=lambda f,x: v(f<<3|5)+struct.pack('<I',x)
D=sys.argv[1]; R=random.Random(11); BR={}
def text(n): return b''.join(b'%08d gato '%R.randrange(10**8) for _ in range(n//14+1))[:n]
pool=[R.choice([R.randbytes,text])(R.choice([1<<20,1<<20,700001,300,1])) for _ in range(60)]
for i,(name,gid) in enumerate((('public',9085703319287754794),('beta',17940078909551922100))):
    d=os.path.join(D,name); os.makedirs(d,exist_ok=True); L=b''; pack=[b'P%d'%i]+(pool[:50] if i==0 else pool[4:30]+[b'new'*999]+pool[30:]); tot=0
    for f,parts in (('Mewgenics.exe',[b'MZ%d'%i+text(1<<20)[5:],text(400000)]),('resources.gpak',pack),('steam_api64.dll',[b'dll'])):
        at=0; c=[]
        with open(os.path.join(d,f),'wb') as o:
            for p in parts: o.write(p); c.append(lb(6,lb(1,hashlib.sha1(p).digest())+f32(2,zlib.adler32(p,0))+num(3,at)+num(4,len(p))+num(5,1))); at+=len(p)
        R.shuffle(c); tot+=at; L+=lb(1,lb(1,f.encode())+num(2,at)+num(3,0)+b''.join(c))
    M=num(1,686061)+num(2,gid)+num(4,0); open(d+'.list','wb').write(struct.pack('<II',0x71F617D0,len(L))+L+struct.pack('<II',0x1F4812BE,len(M))+M+struct.pack('<I',0x32C415AB))
    BR[name]={'build':25143593+i,'when':1788629505+i,'gid':gid,'dir':d,'list':d+'.list','size':tot}
json.dump({'key':'%064x'%R.getrandbits(256),'hidden':True,'dies':30,'branches':BR},open(os.path.join(D,'depot.json'),'w'))

# MewDroid Duo, Copyright (C) 2026 espi0207 <https://github.com/espi0207/mewdroid-duo>
# SPDX-License-Identifier: GPL-3.0-or-later
"""fake_steam.py <port> <schema.bin> <app> [how]: Steam's side, on 127.0.0.1. how: ok, notowned, refused, stale, silent, evilhost, evilonly, many (130 other files in the cloud), putfails (the first), cut (the line goes dead while the first file travels), late (the first batch meets another device's), noise:<seed>"""
import urllib.parse,base64,gzip,hashlib,json,os,random,socket,struct,sys,threading,time
def v(x):
    o=b''
    while x>127: o+=bytes([x&127|128]); x>>=7
    return o+bytes([x])
f64=lambda f,x: v(f<<3|1)+struct.pack('<Q',x)
num=lambda f,x: v(f<<3)+v(x)
lb=lambda f,b: v(f<<3|2)+v(len(b))+b
def parse(b):
    i=0; o=[]
    def rv():
        nonlocal i; r=s=0
        while True:
            c=b[i]; i+=1; r|=(c&127)<<s; s+=7
            if c<128: return r
    while i<len(b):
        t=rv(); w=t&7
        if w==0: x=rv()
        elif w==1: x=struct.unpack_from('<Q',b,i)[0]; i+=8
        elif w==5: x=struct.unpack_from('<I',b,i)[0]; i+=4
        else: n=rv(); x=b[i:i+n]; i+=n
        o.append((t>>3,x))
    return o
port,schema,app=int(sys.argv[1]),open(sys.argv[2],'rb').read(),int(sys.argv[3]); how=sys.argv[4] if len(sys.argv)>4 else 'ok'
cloud={}; asked=[how=='putfails']; cut=[how=='cut']; open_up={}; batch=[99 if how=='late' else 0]; ids=[100]; LIVE=[]
def seed(n,b): cloud[n]=(b,1700000000+len(cloud))
if how=='many': [seed('old_%03d.dat'%i,b'%d'%i) for i in range(130)]
seed('rep+persistentgamedata1.dat',b'ISAACNGSAVE09R  '+bytes(range(256))*40); seed('rep+empty.dat',b'')
if len(sys.argv)>5:
    for n in sorted(os.listdir(sys.argv[5])): seed('%WinAppDataRoaming%Glaiel Games/Mewgenics/76561190000000001/saves/'+n,open(os.path.join(sys.argv[5],n),'rb').read())
rnd=random.Random(how); have={1:0b1011}; f32=lambda f,x: v(f<<3|5)+struct.pack('<I',x); when={(1,0):1700000000,(1,1):1766300400,(1,3):1766900000}; polls=[0]
def blocks(): return b''.join(lb(6,num(1,k)+b''.join(f32(2,when.get((k,i),0)) for i in range(32))) for k in have)
def learn(s):
    for k,x in s.items():
        for i in range(32):
            if x>>i&1 and not have.get(k,0)>>i&1: when[k,i]=int(time.time())
    have.update(s)
WHO=76561190000000001; b64=lambda b: base64.urlsafe_b64encode(b).rstrip(b'=')
TOKEN=b'eyJ9.'+b64(json.dumps({'iss':'steam','sub':str(WHO)}).encode())+b'.fake'
crc=5; stale=[how=='stale']
def signed(n): return [('Content-Length',str(n)),('Content-Type','application/octet-stream'),('host','files.steamusercontent.com')]
def say(*a): print(*a,flush=True)
def msg(e,h,b): return struct.pack('<II',e|0x80000000,len(h))+h+b
def spoil(d):
    d=bytearray(d)
    if not how.startswith('noise') or not d: return bytes(d)
    k=rnd.random()
    if k<.25: return bytes(d[:rnd.randrange(len(d))])
    for _ in range(rnd.randrange(0,5)): d[rnd.randrange(min(len(d),rnd.choice([12,60,len(d)])))]=rnd.choice([0,255,rnd.randrange(256)])
    return bytes(d)
def frame(d): n=len(d); return bytes([0x82])+(bytes([n]) if n<126 else b'\x7e'+struct.pack('>H',n) if n<65536 else b'\x7f'+struct.pack('>Q',n))+d
def send(c,e,b,h=b''): d=msg(e,h,b); z=gzip.compress(struct.pack('<I',len(d))+d); c.sendall(frame(spoil(msg(1,b'',num(1,len(d)+4)+lb(2,z)) if rnd.random()<.7 or how=='ok' else d)))
def exact(f,n):
    d=f.read(n)
    if len(d)<n: raise EOFError
    return d
# The game in pieces. DEPOT is a file: {"key": hex, "branches": {name: {"build", "when", "gid", "dir", "list": one of Steam's own lists}}}
# A piece is packed in one of Steam's three ways, but as it is, not smaller: that way how long it is comes from its length alone.
DEPOT=json.load(open(os.environ['DEPOT'])) if 'DEPOT' in os.environ else None; SHOW=[0,0,0]; lock=threading.Lock()
def aes(b,back=False):
    from cryptography.hazmat.primitives.ciphers import Cipher,algorithms as A,modes as M
    k=A.AES(bytes.fromhex(DEPOT['key'])); iv=hashlib.md5(b[:99]).digest(); e=Cipher(k,M.ECB()).encryptor(); p=16-len(b)%16; q=Cipher(k,M.CBC(iv)).encryptor(); return e.update(iv)+q.update(b+bytes([p])*p)+q.finalize()
def packed(b,kind):
    if kind==0: return b'PK\3\4'+struct.pack('<HHHHHIIIHH',20,0,0,0,0,0,len(b),len(b),1,0)+b'z'+b
    if kind==1:                                              # Zstandard: blocks as they are
        o=struct.pack('<IBI',0xFD2FB528,0xA0,len(b)); n=1<<17
        for i in range(0,len(b),n): x=b[i:i+n]; o+=struct.pack('<I',len(x)<<3|(i+n>=len(b)))[:3]+x
        return b'VSZa'+bytes(4)+o+struct.pack('<III',0,len(b),0)+b'zsv'
    import lzma; return b'VZa'+bytes(4)+bytes([93])+struct.pack('<I',1<<20)+lzma.compress(b,lzma.FORMAT_RAW,filters=[{'id':lzma.FILTER_LZMA1,'preset':0,'dict_size':1<<20}])+struct.pack('<II',0,len(b))+b'zv'
PIECES={}; LISTS={}
def depot():
    for n,B in DEPOT['branches'].items():
        body=meta=None; d=open(B['list'],'rb').read(); i=0
        while struct.unpack_from('<I',d,i)[0]!=0x32C415AB:
            m,l=struct.unpack_from('<II',d,i); i+=8
            if m==0x71F617D0: body=d[i:i+l]
            if m==0x1F4812BE: meta=d[i:i+l]
            i+=l
        o=b''
        for f,x in parse(body):
            F=parse(x); name=dict(F)[1]; y=b''
            for g,z in F:
                if g==1: z=base64.encodebytes(aes(z+b'\0')) if DEPOT.get('hidden') else z
                if g==6:
                    q=dict(parse(z)); kind=q[1][0]%2 if q[4]>5000 or DEPOT.get('big') else 2; PIECES[q[1]]=(os.path.join(B['dir'],name.decode()),q.get(3,0),q[4],kind)
                    n1={0:q[4]+31,1:8+9+q[4]+3*-(-q[4]//(1<<17))+15}.get(kind)
                    if n1 is None: n1=len(packed(piece(q[1]),2))
                    z=lb(1,q[1])+f32(2,q[2])+num(3,q.get(3,0))+num(4,q[4])+num(5,16+n1+16-n1%16)
                y+=lb(g,z) if isinstance(z,bytes) else num(g,z)
            o+=lb(1,y)
        M=b''.join(num(k,(1 if DEPOT.get('hidden') else 0) if k==4 else x) for k,x in parse(meta)); L=struct.pack('<II',0x71F617D0,len(o))+o+struct.pack('<II',0x1F4812BE,len(M))+M+struct.pack('<III',0x1B81B817,0,0x32C415AB)
        import io,zipfile; w=io.BytesIO(); z=zipfile.ZipFile(w,'w',zipfile.ZIP_DEFLATED); z.writestr('z',L); z.close(); LISTS[B['gid']]=w.getvalue()
def piece(h): p,at,n,_=PIECES[h]; f=open(p,'rb'); f.seek(at); return f.read(n)
def cdn(path):
    w=path.split('/')
    if w[3]=='manifest': return LISTS[int(w[4])] if w[6]=='4242' else None
    h=bytes.fromhex(w[4]); b=aes(packed(piece(h),PIECES[h][3]))
    with lock: SHOW[0]+=1; SHOW[1]+=len(b); k=SHOW[0]
    if k%500==0: say('pieces',k,SHOW[1])
    if how=='badcdn' and rnd.random()<.2: return rnd.choice([None,b[:-16],b'x'*len(b),b[:100]+b'!'+b[101:]])
    if how=='dies' and k>DEPOT.get('dies',60): return None
    if DEPOT.get('slow'): time.sleep(DEPOT['slow'])
    return b
def message(e,b):
    d=dict(b)
    if e==8903:
        a=dict(parse(d[2]))[1]; B=DEPOT['branches']; t='"appinfo"\n{\n"appid" "%d"\n"common"\n{\n"name" "Me\\"w"\n}\n"depots"\n{\n"686061"\n{\n"manifests"\n{\n'%a
        t+=''.join('"%s"\n{\n"gid" "%d"\n"size" "%d"\n}\n'%(n,x['gid'],x.get('size',5)) for n,x in B.items())+'}\n}\n"1"\n{\n"config"\n{\n"oslist" "linux"\n}\n"manifests"\n{\n"public"\n{\n"gid" "7"\n}\n}\n}\n"branches"\n{\n'
        t+=''.join('"%s"\n{\n"buildid" "%d"\n"timebuildupdated" "%d"\n}\n'%(n,x['build'],x['when']) for n,x in B.items())+'"secret"\n{\n"buildid" "1"\n"pwdrequired" "1"\n}\n}\n}\n}\n'
        return 8904,lb(1,num(1,a)+num(2,9)+lb(5,t.encode()+b'\0'))+num(6,0)
    if e==5438: return 5439,num(1,15 if how=='nokey' else 1)+num(2,d[1])+(b'' if how=='nokey' else lb(3,bytes.fromhex(DEPOT['key'])))
def serve(c):
    global crc
    c.settimeout(6); f=c.makefile('rb'); name=f.readline().decode().strip(); first=f.readline()
    heads=[]
    for l in iter(f.readline,b''):
        if l==b'\r\n': break
        heads.append(l.decode('latin1').strip())
    if b'GetCMList' in first:
        L=['1.2.3.4:443','steamserver.net.evil.example:443','evil.example/.steamserver.net:443'] if how.startswith('evil') else []
        if how!='evilonly': L+=['cm1.steamserver.net:443']
        b=json.dumps({'response':{'serverlist':[{'endpoint':x} for x in L]}},separators=(',',':')).encode()
        if rnd.random()<.5: d=b'HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n%x\r\n%s\r\n0\r\n\r\n'%(rnd.choice([len(b),len(b),2**64-1,2**63,70000]) if how.startswith('noise') else len(b),b)
        else: d=b'HTTP/1.1 200 OK\r\nContent-Length: %d\r\n\r\n'%len(b)+b
        c.sendall(spoil(d) if rnd.random()<.3 else d); return
    if b'/IAuthenticationService/' in first:              # the sign-in: the code is there twice, and then the "phone" says yes
        n=int(next(h.split(':')[1] for h in heads if h.lower().startswith('content-length:'))); exact(f,n); w='Begin' if b'BeginAuth' in first else 'Poll'; say('sign-in',w)
        if w=='Begin': polls[0]=0; b=num(1,77)+lb(2,b'https://s.team/q/1/'+str(random.randrange(10**15)).encode())+lb(3,b'request')+f32(4,struct.unpack('<I',struct.pack('<f',5.0))[0])
        else: polls[0]+=1; b=lb(3,TOKEN)+lb(4,b'x')+lb(6,b'gato_de_pruebas') if polls[0]>1 else b''
        c.sendall(b'HTTP/1.1 200 OK\r\nX-eresult: 1\r\nContent-Length: %d\r\n\r\n'%len(b)+b); return
    if DEPOT and first.startswith(b'POST /ask/'):             # DepotCopyTest.java has no session: it asks here what would be asked in it
        n=int(next(h.split(':')[1] for h in heads if h.lower().startswith('content-length:'))); q=parse(exact(f,n)); w=urllib.parse.unquote(first.decode().split()[1][5:]); r,b=(1,message(int(w),q)[1]) if w.isdigit() else method(w,q)
        c.sendall(b'HTTP/1.1 200 OK\r\nX-eresult: %d\r\nContent-Length: %d\r\nConnection: close\r\n\r\n'%(r,len(b))+b); return
    if DEPOT and first.startswith(b'GET /depot/'):
        b=cdn(first.decode().split()[1]); c.sendall(b'HTTP/1.1 503 No\r\nContent-Length: 0\r\nConnection: close\r\n\r\n' if b is None else b'HTTP/1.1 200 OK\r\nContent-Length: %d\r\nConnection: close\r\n\r\n'%len(b)+b); return
    if b'/ugc/' in first:
        verb,path,_=first.decode().split(' ',2); n=urllib.parse.unquote(path.split('/ugc/')[1])
        if verb=='GET':
            b=cloud[n][0]; b=spoil(b); c.sendall(b'HTTP/1.1 200 OK\r\nContent-Length: %d\r\n\r\n'%len(b)+b); return
        b=exact(f,LAST['size']); say('body',n,len(b))
        # as Amazon does: what Steam signed has to come as it is and only once, or the signature is not the same
        bad=[k for k,x in signed(LAST['size']) if [h.split(':',1)[1].strip() for h in heads if h.lower().startswith(k.lower()+':')]!=[x]]
        if bad: say('403 signature',*bad); c.sendall(b'HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\n\r\n'); return
        if cut[0]:
            cut[0]=False; say('cut')
            for x in LIVE:
                try: x.shutdown(socket.SHUT_RDWR)
                except OSError: pass
            return
        if asked[0]: asked[0]=False; c.sendall(b'HTTP/1.1 503 No\r\nContent-Length: 0\r\n\r\n'); return
        LAST['body']=b; c.sendall(b'HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n'); return
    say('session with',name); LIVE.append(c); c.sendall(b'HTTP/1.1 101 Switching Protocols\r\n\r\n')
    while True:
        h=exact(f,2); n=h[1]&127
        if h[0]&15==8: return
        if n==126: n=struct.unpack('>H',exact(f,2))[0]
        elif n==127: n=struct.unpack('>Q',exact(f,8))[0]
        m=exact(f,4); d=bytes(x^m[i&3] for i,x in enumerate(exact(f,n))); e,hl=struct.unpack_from('<II',d); e&=0x7fffffff; b=parse(d[8+hl:])
        if e==5514: say('token to',name,dict(b)[108].decode(),'|',dict(b)[96].decode()); send(c,751,num(1,5 if how=='refused' else 1)+num(3,9),num(2,77))
        elif e==151:
            hd=dict(parse(d[8:8+hl])); m=hd[12].decode(); r,o=method(m,b); send(c,147,o,num(13,r)+lb(12,m.encode()))
        elif DEPOT and e in (8903,5438): send(c,*message(e,b))
        elif e==857: send(c,858,num(1,15 if how=='notowned' else 1)+num(2,app))
        elif e==818:
            if how=='silent': continue
            send(c,819,f64(1,app)+num(2,1)+num(3,crc)+lb(4,schema)+b''.join(lb(5,num(1,k)+num(2,x)) for k,x in have.items())+blocks())
        elif e==5466:
            q=dict(x for x in b if x[0]!=6); S={dict(parse(x))[1]:dict(parse(x))[2] for k,x in b if k==6}; say('store',S,'crc',q[4])
            if stale[0]: stale[0]=False; crc+=1; have[1]|=1<<30; send(c,821,f64(1,app)+num(2,1)+num(5,1)); continue
            learn(S); crc+=1; send(c,821,f64(1,app)+num(2,1)+num(3,crc))
LAST={}
def method(m,q):
    d=dict(q); t=lambda k: d.get(k,b'').decode()
    if DEPOT and m=='ContentServerDirectory.GetServersForSteamPipe#1':
        return 1,b''.join(lb(1,lb(1,t)+f32(5,struct.unpack('<I',struct.pack('<f',l))[0])+lb(8,h)+lb(12,w)) for t,l,h,w in [(b'SteamCache',9.,b'cache2-mad1.steamcontent.com',b'mandatory'),(b'SteamCache',2.,b'cache1-mad1.steamcontent.com',b'mandatory'),(b'CDN',0.,b'evil.example',b'mandatory'),(b'CDN',0.,b'x.steamcontent.com.evil.example',b'mandatory'),(b'CDN',1.,b'no.cdn.steamcontent.com',b'unavailable')])
    if DEPOT and m=='ContentServerDirectory.GetManifestRequestCode#1': return (15,b'') if how=='nocode' else (1,num(1,4242))
    if m=='Cloud.EnumerateUserFiles#1':
        l=sorted(cloud.items()); a=d.get(4,0); part=l[a:a+min(d.get(3,100),100)]; say('list from',a,'gives',len(part))
        return 1,b''.join(lb(1,num(1,app)+lb(3,n.encode())+num(4,w)+num(5,len(b))+lb(10,hashlib.sha1(b).hexdigest().encode())) for n,(b,w) in part)+num(2,len(l))
    if m=='Cloud.ClientFileDownload#1':
        n=t(2)
        if n in open_up: return 10,b''                      # busy: its upload was never finished
        if n not in cloud: return 9,b''
        b,w=cloud[n]; return 1,num(1,app)+num(2,len(b))+num(3,len(b))+lb(4,hashlib.sha1(b).digest())+num(5,w)+lb(7,b'files.steamusercontent.com')+lb(8,b'/ugc/'+urllib.parse.quote(n).encode())
    if m=='Cloud.BeginAppUploadBatch#1':
        up=[x.decode() for k,x in q if k==3]; rm=[x.decode() for k,x in q if k==4]
        if batch[0]:
            say('batch: too many pending')
            if how=='late': batch[0]=0
            return 108,b''
        ids[0]+=1; batch[0]=ids[0]; say('batch',ids[0],'for',t(2),'up',up,'delete',rm); return 1,num(1,ids[0])
    if m=='Cloud.CompleteAppUploadBatchBlocking#1':
        say('batch',d.get(2),'done',d.get(3),'left open',sorted(open_up))
        if d.get(2)==batch[0]: batch[0]=0
        return 1,b''
    if m in ('Cloud.BeginHTTPUpload#1','Cloud.ClientDeleteFile#1') and struct.unpack('<Q',struct.pack('<Q',d.get(9 if 'HTTP' in m else 4,0)))[0]!=batch[0]: say('outside its batch',m)
    if m=='Cloud.BeginHTTPUpload#1':
        if t(3) not in cloud or hashlib.sha1(cloud[t(3)][0]).hexdigest()!=t(4): open_up[t(3)]=t(4)
        LAST.update(size=d[2],name=t(3),sha=t(4),body=None); return (29,b'') if t(3) in cloud and hashlib.sha1(cloud[t(3)][0]).hexdigest()==t(4) else (1,lb(3,b'files.steamusercontent.com')+lb(4,b'/ugc/'+urllib.parse.quote(d[3]).encode())+b''.join(lb(6,lb(1,k.encode())+lb(2,x.encode())) for k,x in signed(d[2])))
    if m=='Cloud.CommitHTTPUpload#1':
        ok=d.get(1) and LAST.get('body') is not None and hashlib.sha1(LAST['body']).hexdigest()==t(3); say('commit',t(4),bool(ok))
        open_up.pop(t(4),None)
        if ok: seed(t(4),LAST['body'])
        return (1 if ok or not d.get(1) else 2),b''
    if m=='Cloud.ClientDeleteFile#1': say('delete',d.get(1),t(2),t(2) in cloud); return (1 if cloud.pop(t(2),None) else 9),b''
    return 2,b''
if DEPOT: depot()
s=socket.socket(); s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1); s.bind(('127.0.0.1',port)); s.listen(64); say('ready')
def one(c):
    try: serve(c)
    except (EOFError,OSError,IndexError,struct.error,KeyError,ValueError): pass
    finally: c.close()
while True: threading.Thread(target=one,args=(s.accept()[0],),daemon=True).start()          # the files travel beside the session

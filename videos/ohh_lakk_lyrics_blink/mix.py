"""glow.py W H song.wav out.mp4 [stills t1,t2,..] : poster in lights. Title rows glow with the beat, the figure swells now and then."""
import cv2,numpy as np,subprocess as sp,sys,os
from multiprocessing import Pool
W,H=int(sys.argv[1]),int(sys.argv[2]);SONG,OUT=sys.argv[3:5];FPS=30;DUR=133.5;BP=.75;V=H>W
D=os.path.dirname(os.path.abspath(__file__));exp=np.exp
cv2.setNumThreads(1)
# ---------- song
def song():
    x=np.frombuffer(sp.run(['ffmpeg','-v','error','-i',SONG,'-ac','1','-ar','8000','-f','f32le','-'],capture_output=True).stdout,'f4');N=int(DUR*FPS)+2;h=8000/FPS
    F=np.array([np.abs(np.fft.rfft(np.pad(x[max(0,int(i*h)-256):int(i*h)+256],(0,512))[:512]*np.hanning(512))) for i in range(N)]);f=np.fft.rfftfreq(512,1/8000)
    b=np.sqrt((F[:,(f>35)&(f<150)]**2).mean(1));b/=np.percentile(b,97)+1e-6
    lo=np.sqrt((F**2).mean(1));lo=np.convolve(lo,np.ones(31)/31,'same');lo/=np.percentile(lo,95)
    e=np.zeros(N);k=0                                                             # bass envelope: jumps up at once, falls slowly
    for i in range(N): k=max(min(1.1,b[i]),k*.80);e[i]=k
    return e,np.clip(lo,0,1.1)
# ---------- picture parts
im=cv2.imread(D+'/p.jpg');val=im.max(2);n,lab,st,_=cv2.connectedComponentsWithStats((val>45).astype('u1'),connectivity=8)
bx=lambda i:st[i][:4]
def group(ids): 
    m=np.zeros(n,bool);m[list(ids)]=1;return cv2.dilate(m[lab].astype('u1'),np.ones((3,3) if n<900 and val.shape[0]<1500 else (7,7)))*val
G_TITLE,G_FIG,G_GLASS,G_LIPS,G_CRED,G_LOGO=[],[],[],[],[],[]
for i in range(1,n):
    x,y,w,h=bx(i);cx,cy=x+w/2,y+h/2
    if y>1175 and 390<cx<900: G_CRED.append(i)
    elif cx>1185 and cy<130: G_LOGO.append(i)
    elif cx>1112 and 380<cy<560: G_GLASS.append(i)
    elif cx<150 and 660<cy<740: G_LIPS.append(i)
    elif y>1040 and cx>900 or y>1040 and cx<393: G_TITLE.append(i)
    else:
        X,Y=(lab==i).nonzero()[::-1];rows=[(43,148),(167,271),(291,389),(413,501),(523,608),(628,709),(728,802),(819,888),(905,967),(982,1041),(1056,1111),(1126,1180)]
        t=y+h<280 or any(abs(y-a)<=2 and abs(y+h-b)<=2 for a,b in rows) and (cx<500 or cx>640 and (cx>790 or y<200) or y<200)
        (G_TITLE if t else G_FIG).append(i)
# the 2000 px original: every shape takes the group of the shape under it in the small picture
Q=3000/1280;small,slab,sval=im,lab,val;im=cv2.imread(D+'/p2.png')[...,:3];val=im.max(2)
n2,lab,st2,_=cv2.connectedComponentsWithStats((val>45).astype('u1'),connectivity=8);kind=np.zeros(n,'u1')
for v_,g_ in enumerate((G_FIG,G_GLASS,G_LIPS,G_CRED,G_LOGO,G_TITLE),1): kind[g_]=v_
big=cv2.resize(kind[slab],(3000,3000),interpolation=cv2.INTER_NEAREST);NEW=[[] for _ in range(7)];miss=0
for i in range(1,n2):
    x,y,w,h,ar=st2[i];z=big[y:y+h,x:x+w][lab[y:y+h,x:x+w]==i];c=np.bincount(z,minlength=7);c[0]=0
    if c.sum(): NEW[int(c.argmax())].append(i)
    elif ar>30: miss+=1;print('unmatched shape',x,y,w,h,ar)
_,G_FIG,G_GLASS,G_LIPS,G_CRED,G_LOGO,G_TITLE=NEW;n=n2;st=st2
org=(im[...,2].astype(int)>im[...,0].astype(int)+60)                              # orange pixels, the rest is magenta
def scaled(m,k): # enlarge and keep edges crisp
    m=m.astype('f4')/255;r=cv2.resize(m,None,fx=k,fy=k,interpolation=cv2.INTER_CUBIC if k>1 else cv2.INTER_AREA);return np.clip((r-.5)*1.7*max(1,k)+.5,0,1) if k>1 else np.clip(r,0,1)
def put(A,m,x,y): # add m into A, cropped to the frame
    h,w=m.shape;x0,y0=max(0,x),max(0,y);x1,y1=min(A.shape[1],x+w),min(A.shape[0],y+h)
    if x1>x0 and y1>y0: A[y0:y1,x0:x1]+=m[y0-y:y1-y,x0-x:x1-x]
def lit(m,s1,s2,pad): # core, close glow, wide glow
    m=cv2.copyMakeBorder(m,pad,pad,pad,pad,cv2.BORDER_CONSTANT);return m,cv2.GaussianBlur(m,(0,0),s1),cv2.GaussianBlur(m,(0,0),s2)
from PIL import Image,ImageDraw,ImageFont
sys.path.insert(0,D)
from hits import hits
from lyrics import ALL
if V: KF=1.22;FC=(540,1590);PI=136;CAP=100;Y0,Y1=150,1600;LX,RX=(36,1044),None
else: KF=.94;FC=(960,985);PI=126;CAP=94;Y0,Y1=22,868;LX,RX=(112,692),(1226,1806)
PAD=90
FN=ImageFont.truetype(D+'/font.ttf',240)
def word(t):
    b=FN.getbbox(t);I=Image.new('L',(b[2]-b[0]+8,b[3]-b[1]+8));ImageDraw.Draw(I).text((4-b[0],4-b[1]),t,255,font=FN);a=np.asarray(I);cap=FN.getbbox('H');return a[:cap[3]-cap[1]+8] if '!' not in t else a[-(cap[3]-cap[1]+8):]
def fit(a,w): return cv2.resize(a,(max(2,int(w)),CAP),interpolation=cv2.INTER_AREA).astype('f4')/255
KF/=Q;SIL=np.zeros((3000,3000),'u1')
cv2.fillPoly(SIL,[(Q*np.array([(540,352),(570,312),(610,290),(650,285),(700,298),(738,340),(775,345),(802,375),(809,410),(802,445),(788,464),(790,492),(772,508),(790,545),(808,585),(822,650),(845,725),(878,795),(898,870),(904,950),(905,1040),(905,1172),(394,1172),(402,1095),(420,1048),(405,995),(410,940),(404,912),(430,878),(470,770),(510,700),(515,655),(500,652),(476,622),(492,575),(512,540),(494,505),(497,475),(520,440),(501,410),(507,380),(538,362)])).round().astype('i4')],255)
SIL=cv2.GaussianBlur(cv2.dilate(SIL,np.ones((35,35))),(0,0),9)
fig=group(G_FIG);SIL=np.maximum(SIL,cv2.GaussianBlur(cv2.dilate((fig>90).astype('u1')*255,cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(37,37))),(0,0),5));fo,fm=fig*org,fig*~org;ox,oy=FC[0]-int(650*Q*KF),FC[1]-int(1168*Q*KF)
def place(m,k,x,y): A=np.zeros((H,W),'f4');put(A,scaled(m,k),x,y);return A
sil=1-cv2.GaussianBlur(place(SIL,KF,ox,oy),(0,0),1);fade=np.clip((FC[1]+5-np.arange(H))/(60*Q*KF),0,1)[:,None].astype('f4')*.75+.25
FO,FM=(place(m,KF,ox,oy) for m in(fo,fm));gl=lambda A,s:cv2.resize(cv2.GaussianBlur(cv2.resize(A,(W//2,H//2),interpolation=cv2.INTER_AREA),(0,0),s/2),(W,H))
FG=[(A,gl(A,7),gl(A,30)) for A in(FO,FM)]
def crop(m,a): x,y,w,h=(int(v*Q) for v in a);return m[y:y+h,x:x+w]
gm,lm=group(G_GLASS),group(G_LIPS);ga,la=(1105,380,140,180),(46,665,112,72)
if V: KG,KL,PG,PL=1.35,1.55,(935,1728),(150,1712)
else: KG,KL,PG,PL=1.0,1.45,(1516,968),(402,980)
PROP=[]
for m,a,k,p in((gm*org,ga,KG,PG),(gm*~org,ga,KG,PG),(lm*~org,la,KL,PL)): z=scaled(crop(m,a),k/Q);PROP.append((lit(z,6,24,PAD),p[0]-z.shape[1]//2-PAD,p[1]-z.shape[0]//2-PAD))
STAT=np.zeros((H,W,3),'f4');kc=1.12 if V else .95
def putc(ids,a,k,cx,cy):
    x,y,w,h=(int(v*Q) for v in a);m=group(ids)>0;c=cv2.resize((im*m[...,None])[y:y+h,x:x+w].astype('f4')/255,None,fx=k/Q,fy=k/Q,interpolation=cv2.INTER_AREA);X,Y=cx-c.shape[1]//2,cy-c.shape[0]//2;STAT[Y:Y+c.shape[0],X:X+c.shape[1]]+=np.clip(c,0,1)
putc(G_CRED,(395,1174,500,54),kc,W//2,1710 if V else 1040);putc(G_LOGO,(1186,20,72,88),1.15 if V else 1.0,W-44,60)
ORG=np.array((0,136,255),'f4')/255;MAG=np.array((255,0,255),'f4')/255
sung=lambda T:24<=T<36 or 84<=T<96                      # "lakk lakk lakk"
drop=lambda T:sung(T) or 36<=T<48 or 108<=T<132
# ---------- blink plan: (second, OHH power, LAKK power)
BL=[]
for k,(t,b,d) in enumerate(hits(SONG)):
    if k%2==0: a=1. if b>=1 or d>=.6 or drop(t) else .7;BL.append((t,a,a))                          # main beat: the whole title flashes
    elif sung(t): BL.append((t,0,.85))                                                              # the "lakk" between two beats: LAKK flashes alone
    elif b>=1.4: BL.append((t,.7,.7))                                                                # strong half beat
    elif b>=1. or d>=.6: BL.append((t,.5,.5))
BL=np.array(BL)
def blink(T):
    o=[0.,0.]
    for t,a,b in BL[(BL[:,0]<=T+.02)&(BL[:,0]>T-.7)]: u=max(0,T-t-.05);q=exp(-u*7.5);o[0]=max(o[0],a*q);o[1]=max(o[1],b*q)
    return o
# ---------- lyric collage: the two words being sung, upright, upside down and sideways; a new arrangement on every beat
# box = x0,y0,x1,y1, turn (0 upright, 90/270 sideways, 180 upside down), word (0 orange, 1 magenta), brightness
if V:
    B1=[(36,150,1044,318,0,0,1),(36,336,1044,500,0,1,1),(36,524,226,1590,90,1,.8),(854,524,1044,1590,270,0,.8),(246,524,834,640,180,0,.5),(246,660,834,776,0,1,.5),(246,796,834,912,180,1,.4),(246,1000,834,1116,0,0,.4),(246,1140,834,1256,180,1,.4),(246,1300,834,1416,0,0,.4)]
    B2=[(36,150,236,1590,270,0,1),(256,150,1044,330,0,1,1),(256,350,834,500,180,0,.7),(854,350,1044,960,90,1,.8),(854,980,1044,1590,270,0,.7),(256,524,834,650,0,1,.45),(256,680,834,800,180,0,.4),(256,960,834,1080,0,1,.4),(256,1200,834,1320,180,0,.4)]
    B3=[(36,150,530,330,180,1,.65),(550,150,1044,330,0,0,1),(36,350,1044,500,0,1,1),(36,524,226,1040,90,0,.8),(36,1060,226,1590,270,1,.7),(854,524,1044,1040,90,0,.75),(854,1060,1044,1590,270,1,.75),(246,524,834,660,180,0,.45),(246,700,834,830,0,1,.4),(246,1100,834,1230,180,0,.4)]
    B4=[(844,150,1044,1590,90,1,1),(36,150,824,322,0,0,1),(36,342,824,500,180,1,.7),(36,524,236,1060,270,0,.8),(36,1080,236,1330,0,1,.6),(36,1350,236,1590,180,0,.6),(256,524,824,650,0,0,.45),(256,700,824,820,180,1,.4),(256,1000,824,1130,0,1,.4)]
else:
    L1=[(40,24,690,214,0,0,1),(40,234,216,850,90,1,.75),(236,234,690,386,180,0,.65),(236,406,690,588,0,0,.85),(236,608,470,850,270,1,.6),(490,608,690,850,90,0,.6)]
    L2=[(520,24,690,850,270,0,.85),(40,24,500,150,180,1,.6),(40,170,500,380,0,0,1),(40,400,260,850,90,0,.7),(280,400,500,610,180,1,.6),(280,630,500,850,0,0,.7)]
    L3=[(40,24,200,850,90,0,.9),(220,24,690,170,180,0,.6),(220,190,440,620,270,1,.7),(460,190,690,620,90,0,.65),(220,640,690,850,0,0,1)]
    L4=[(40,24,360,180,0,1,.6),(380,24,690,180,180,0,.65),(40,200,690,420,0,0,1),(40,440,690,580,180,0,.55),(40,600,240,850,90,1,.7),(260,600,690,850,0,0,.85)]
    flip=lambda L:[(int(1212+(690-x1)*.92),y0,int(1212+(690-x0)*.92),y1,(360-r)%360,1-w,b) for x0,y0,x1,y1,r,w,b in L]
    B1,B2,B3,B4=L1+flip(L3),L2+flip(L4),L3+flip(L1),L4+flip(L2)
LAYS=[B1,B2,B3,B4]
def tile(m,w,h):
    """fill w x h with the word: as many rows and repeats as keep the letters closest to their own shape"""
    best=None;a=m.shape[1]/m.shape[0];g=14
    for r in range(1,6):
        for n_ in range(1,5):
            ch=(h-g*(r-1))/r;cw=(w-26*(n_-1))/n_
            if ch<34 or cw<40: continue
            e=abs(np.log(cw/ch/(a*.95)))+.10*(r-1)+.05*(n_-1)
            if best is None or e<best[0]: best=(e,r,n_,cw,ch)
    _,r,n_,cw,ch=best;s_=cw/ch/a;cw2=min(cw,ch*a*1.75);z=cv2.resize(m,(max(2,int(cw2)),max(2,int(ch))),interpolation=cv2.INTER_AREA).astype('f4')/255;A=np.zeros((h,w),'f4')
    for i in range(r):
        for k in range(n_): put(A,z,int(k*(cw+26)+(cw-cw2)/2),int(i*(ch+g)))
    return A
MG=80
def collage(k,b):
    l,_,q,_=ALL[k];ws=(word(l),word(q));o=[]
    for s_ in(0,1):
        C=np.zeros((H+2*MG,W+2*MG),'f4')
        for x0,y0,x1,y1,r,w,v in LAYS[b%4]:
            if w!=s_: continue
            tw,th=(x1-x0,y1-y0) if r in(0,180) else (y1-y0,x1-x0);A=tile(ws[w],tw,th)*v
            put(C,np.rot90(A,{0:0,90:1,180:2,270:3}[r]),x0+MG,y0+MG)
        o.append((C,cv2.GaussianBlur(C,(0,0),5)*.62+cv2.resize(cv2.GaussianBlur(cv2.resize(C,None,fx=.25,fy=.25,interpolation=cv2.INTER_AREA),(0,0),6),(C.shape[1],C.shape[0]))*.95))
    return o
CACHE={}
def getc(k,b):
    if (k,b) not in CACHE:
        if len(CACHE)>2: CACHE.clear()
        CACHE[k,b]=collage(k,b)
    return CACHE[k,b]
ST=np.array([x[1] for x in ALL])
DIR=[(-1,0),(0,1),(1,0),(0,1)]
def lyric(T,O,M):
    k=int(np.searchsorted(ST,T+.02,'right'))-1
    if k<0: return
    l,t0,q,t1=ALL[k]
    if 96<=T and t0<96 or T>132.6: return
    if 104.95<T<106.2: gone=float(np.clip(1-(T-104.95)/.4,0,1))
    else: gone=float(np.clip(1-(T-(max(t0,t1)+1.0))/.4,0,1)) if (96<=T<108) else 1.
    if gone<=0: return
    b=(T-.01)/BP;n=int(np.floor(b));u=(b-n)*BP;B=blink(T);hook=sung(T);o=(O,M)
    d=44*(1-min(1,u/.16))**3-12*u/BP                                                               # words shoot in on the beat, then keep creeping
    for s_,(C,G) in enumerate(getc(k,n)):
        ts=(t0,t1)[s_]
        if hook:
            jj=int(np.floor((T+.02-.33)/.375));uu=max(0,(T-.33)-jj*.375);g=(1. if jj%2==s_ else 0)*exp(-uu*4.2);g=max(g,.55*exp(-(uu+.375)*4.2) if jj%2!=s_ else 0)
        elif T+.02<ts: continue                                                                    # not sung yet: not there
        else: g=max(B[s_],.95*exp(-max(0,T-ts-.06)*6.5))
        dx,dy=DIR[n%4];X=MG-int(round(dx*d));Y=MG-int(round(dy*d))
        cv2.scaleAdd(C[Y:Y+H,X:X+W],float((.13+g)*gone),o[s_],o[s_]);cv2.scaleAdd(G[Y:Y+H,X:X+W],float(g*g*gone),o[s_],o[s_])
FF=[tuple(np.ascontiguousarray((fade*z).astype('f4')) for z in L) for L in FG]
def fig_(T):
    """the figure flares now and then: every 4th beat in the verses, every 2nd in the hooks"""
    p=BP*(2 if drop(T) else 4);u=(T+.02-.03)%p;a=exp(-max(0,u-.10)*(3.6 if drop(T) else 2.6));return a*float(T>1.4),float(np.clip((T-.2)/1.6,0,1)*(1-np.clip((T-132.3)/.6,0,1))),u/p
yy=np.linspace(0,1,H)[:,None].astype('f4');AW=cv2.addWeighted
def frame(i):
    T=i/FPS;g=blink(T);end=float(1-np.clip((T-132.3)/.6,0,1));O=np.zeros((H,W),'f4');M=O.copy();lyric(T,O,M);C=[O*sil*end,M*sil*end]
    a,on,u=fig_(T)
    if on>0:
        for j,(c,t,w) in enumerate(FF):
            A=AW(C[j],1,c,on*(.62+.60*a),0);C[j]=AW(AW(A,1,t,on*(.04+.85*a),0),1,w,on*(.02+1.05*a),0)
    k=max(g);op=float(np.clip((T-3)/.4,0,1))*end
    if op>0:
        for j,((c,t,w),x,y) in enumerate(PROP): put(C[0] if j==0 else C[1],(c*(.38+.72*k)+t*.65*k+w*.8*k)*op,x,y+int(round(8*np.sin(T*1.7+(0 if j<2 else 2)))))
    O,M=C;xo=np.clip(O-1,0,1);xm=np.clip(M-1,0,1);O=O-xo*.97;M=M-xm*.6;hot=xo*.10+xm*.42;st_=float(np.clip((T-2)/1,0,1))*end
    X=cv2.merge([M+hot,O*(136/255)+hot,O+M+hot]);X=AW(X,255,STAT,255*st_,.5);return np.clip(X,0,255,out=X).astype('u1')
def seg(a):
    k,n0,n1=a;f='%s_%02d.mp4'%(OUT,k);q=sp.Popen(['ffmpeg','-v','error','-y','-f','rawvideo','-pix_fmt','bgr24','-s','%dx%d'%(W,H),'-r','30','-i','-','-c:v','libx264','-preset','fast','-crf','22','-maxrate','5000k','-bufsize','10000k','-pix_fmt','yuv420p','-threads','1','-video_track_timescale','15360',f],stdin=sp.PIPE)
    for i in range(n0,n1): q.stdin.write(frame(i).tobytes())
    q.stdin.close();assert q.wait()==0;return f
if __name__=='__main__':
    if len(sys.argv)>5:
        for t in sys.argv[5].split(','): cv2.imwrite('%s_%s.png'%(OUT,t),frame(int(float(t)*FPS)))
    else:
        N=int(DUR*FPS);S=300
        with Pool(2) as P: L=P.map(seg,[(k,a,min(N,a+S)) for k,a in enumerate(range(0,N,S))],chunksize=1)
        open(OUT+'.txt','w').write(''.join("file '%s'\n"%os.path.abspath(f) for f in L));sp.run(['ffmpeg','-v','error','-y','-f','concat','-safe','0','-i',OUT+'.txt','-c','copy',OUT],check=True);print('done',OUT)

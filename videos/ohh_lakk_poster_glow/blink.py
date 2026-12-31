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
    m=np.zeros(n,bool);m[list(ids)]=1;return cv2.dilate(m[lab].astype('u1'),np.ones((3,3)))*val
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
org=(im[...,2].astype(int)>im[...,0].astype(int)+60)                              # orange pixels, the rest is magenta
def scaled(m,k): # enlarge and keep edges crisp
    m=m.astype('f4')/255;r=cv2.resize(m,None,fx=k,fy=k,interpolation=cv2.INTER_CUBIC if k>1 else cv2.INTER_AREA);return np.clip((r-.5)*1.7*max(1,k)+.5,0,1) if k>1 else np.clip(r,0,1)
r1=[i for i in G_TITLE if bx(i)[1]<60];m1=group(r1);OHH,LAK=m1[40:151,146:558],m1[40:151,562:1144]
def put(A,m,x,y): # add m into A, cropped to the frame
    h,w=m.shape;x0,y0=max(0,x),max(0,y);x1,y1=min(A.shape[1],x+w),min(A.shape[0],y+h)
    if x1>x0 and y1>y0: A[y0:y1,x0:x1]+=m[y0-y:y1-y,x0-x:x1-x]
def lit(m,s1,s2,pad): # core, close glow, wide glow
    m=cv2.copyMakeBorder(m,pad,pad,pad,pad,cv2.BORDER_CONSTANT);return m,cv2.GaussianBlur(m,(0,0),s1),cv2.GaussianBlur(m,(0,0),s2)
if V: NR=15;TW=1010;TY0,TY1=175,1560;KF=1.40;FC=(540,1575);h0,h1=1.,.72
else: NR=8;TW=1370;TY0,TY1=34,985;KF=.94;FC=(960,985);h0,h1=1.,.60
PAD=90
hh=np.linspace(h0,h1,NR);kx=TW/(LAK.shape[1]+OHH.shape[1]+4);full=111*kx;gap=.17;ky=(TY1-TY0)/(full*(hh.sum()+gap*hh[:-1].sum()))
ROWS=[];y=float(TY0)
for r in range(NR):
    hr=full*hh[r]*ky;q=[]
    for s_,m in((0,OHH),(1,LAK)):
        k4=scaled(m,kx*2);z=cv2.resize(k4,(int(m.shape[1]*kx),int(hr)),interpolation=cv2.INTER_AREA);x=(W-TW)//2+(0 if s_==0 else int((OHH.shape[1]+4)*kx));q.append((lit(z,5,26,PAD),x-PAD,int(y)-PAD))
    ROWS.append(q);y+=hr*(1+gap)
SIL=np.zeros((1280,1280),'u1')
cv2.fillPoly(SIL,[np.array([(540,352),(570,312),(610,290),(650,285),(700,298),(738,340),(775,345),(802,375),(809,410),(802,445),(788,464),(790,492),(772,508),(790,545),(808,585),(822,650),(845,725),(878,795),(898,870),(904,950),(905,1040),(905,1172),(394,1172),(402,1095),(420,1048),(405,995),(410,940),(404,912),(430,878),(470,770),(510,700),(515,655),(500,652),(476,622),(492,575),(512,540),(494,505),(497,475),(520,440),(501,410),(507,380),(538,362)])],255)
SIL=cv2.GaussianBlur(cv2.dilate(SIL,np.ones((15,15))),(0,0),4)
fig=group(G_FIG);fo,fm=fig*org,fig*~org;ox,oy=FC[0]-int(650*KF),FC[1]-int(1168*KF)
def place(m,k,x,y): A=np.zeros((H,W),'f4');put(A,scaled(m,k),x,y);return A
sil=1-cv2.GaussianBlur(place(SIL,KF,ox,oy),(0,0),1);fade=np.clip((FC[1]+5-np.arange(H))/(60*KF),0,1)[:,None].astype('f4')*.75+.25
FO,FM=(place(m,KF,ox,oy) for m in(fo,fm));gl=lambda A,s:cv2.resize(cv2.GaussianBlur(cv2.resize(A,(W//2,H//2),interpolation=cv2.INTER_AREA),(0,0),s/2),(W,H))
FG=[(A,gl(A,7),gl(A,30)) for A in(FO,FM)]
def crop(m,a): x,y,w,h=a;return m[y:y+h,x:x+w]
gm,lm=group(G_GLASS),group(G_LIPS);ga,la=(1105,380,140,180),(46,665,112,72)
if V: KG,KL,PG,PL=1.35,1.55,(935,1690),(150,1700)
else: KG,KL,PG,PL=1.75,1.75,(1790,500),(140,640)
PROP=[]
for m,a,k,p in((gm*org,ga,KG,PG),(gm*~org,ga,KG,PG),(lm*~org,la,KL,PL)): z=scaled(crop(m,a),k);PROP.append((lit(z,6,24,PAD),p[0]-z.shape[1]//2-PAD,p[1]-z.shape[0]//2-PAD))
STAT=np.zeros((H,W,3),'f4');kc=1.12 if V else .95
def putc(ids,a,k,cx,cy):
    x,y,w,h=a;m=group(ids)>0;c=cv2.resize((im*m[...,None])[y:y+h,x:x+w].astype('f4')/255,None,fx=k,fy=k,interpolation=cv2.INTER_CUBIC);X,Y=cx-c.shape[1]//2,cy-c.shape[0]//2;STAT[Y:Y+c.shape[0],X:X+c.shape[1]]+=np.clip(c,0,1)
putc(G_CRED,(395,1174,500,54),kc,W//2,1700 if V else 1038);putc(G_LOGO,(1186,20,72,88),1.15 if V else 1.1,W-85,85)
ORG=np.array((0,136,255),'f4')/255;MAG=np.array((255,0,255),'f4')/255
sys.path.insert(0,D)
from hits import hits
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
    for t,a,b in BL[(BL[:,0]<=T+.02)&(BL[:,0]>T-.7)]: u=max(0,T-t-.05);q=exp(-u*11);o[0]=max(o[0],a*q);o[1]=max(o[1],b*q)
    return o
# title layers, ready made: unlit letters, lit letters, their glow
OFF,ON,GL=[[np.zeros((H,W),'f4') for _ in(0,1)] for _ in range(3)];RY=[]
for r in range(NR):
    d=max(.16,1-1.15*(r/(NR-1))**.8*.85);RY.append(ROWS[r][0][2]+PAD)
    for s_ in(0,1): (c,t,w),x,y=ROWS[r][s_];put(OFF[s_],c*(.05+.10*d),x,y);put(ON[s_],c*(.50+.62*d),x,y);put(GL[s_],(t*.62+w*1.05)*(.45+.55*d),x,y)
for A in(OFF,ON,GL):
    for s_ in(0,1): A[s_]*=sil
FF=[tuple(np.ascontiguousarray((fade*z).astype('f4')) for z in L) for L in FG]
def fig_(T):
    """the figure flares now and then: every 4th beat in the verses, every 2nd in the hooks"""
    p=BP*(2 if drop(T) else 4);u=(T+.02-.03)%p;a=exp(-max(0,u-.10)*(3.6 if drop(T) else 2.6));return a*float(T>4.5),float(np.clip((T-4.2)/1.2,0,1)*(1-np.clip((T-132.3)/.6,0,1))),u/p
yy=np.linspace(0,1,H)[:,None].astype('f4');AW=cv2.addWeighted
def frame(i):
    T=i/FPS;g=blink(T);end=float(1-np.clip((T-132.3)/.6,0,1));C=[]
    if T<6: n_on=min(NR,int((T+.02)/.375*NR/15)+1);ry=RY[NR-n_on]-6 if n_on<NR else 0;ms=(np.arange(H)>=ry)[:,None].astype('f4')   # rows join in, bottom to top, on the beat
    for s in(0,1):
        q=g[s];A=AW(OFF[s],end,ON[s],q*end,0);A=AW(A,1,GL[s],q*q*end,0)
        C.append(A*ms if T<6 else A)
    a,on,u=fig_(T)
    if on>0:
        for j,(c,t,w) in enumerate(FF):
            A=AW(C[j],1,c,on*(.62+.60*a),0);C[j]=AW(AW(A,1,t,on*(.04+.85*a),0),1,w,on*(.02+1.05*a),0)
    k=max(g);op=float(np.clip((T-5.5)/.5,0,1))*end
    if op>0:
        for j,((c,t,w),x,y) in enumerate(PROP): put(C[0] if j==0 else C[1],(c*(.38+.72*k)+t*.65*k+w*.8*k)*op,x,y+int(round(8*np.sin(T*1.7+(0 if j<2 else 2)))))
    O,M=C;xo=np.clip(O-1,0,1);xm=np.clip(M-1,0,1);O=O-xo*.97;M=M-xm*.6;hot=xo*.10+xm*.42;st_=float(np.clip((T-5.2)/1,0,1))*end
    X=cv2.merge([M+hot,O*(136/255)+hot,O+M+hot]);X=AW(X,255,STAT,255*st_,.5);return np.clip(X,0,255,out=X).astype('u1')
def seg(a):
    k,n0,n1=a;f='%s_%02d.mp4'%(OUT,k);q=sp.Popen(['ffmpeg','-v','error','-y','-f','rawvideo','-pix_fmt','bgr24','-s','%dx%d'%(W,H),'-r','30','-i','-','-c:v','libx264','-preset','fast','-crf','20','-maxrate','6M','-bufsize','12M','-pix_fmt','yuv420p','-threads','1','-video_track_timescale','15360',f],stdin=sp.PIPE)
    for i in range(n0,n1): q.stdin.write(frame(i).tobytes())
    q.stdin.close();assert q.wait()==0;return f
if __name__=='__main__':
    if len(sys.argv)>5:
        for t in sys.argv[5].split(','): cv2.imwrite('%s_%s.png'%(OUT,t),frame(int(float(t)*FPS)))
    else:
        N=int(DUR*FPS);S=300
        with Pool(2) as P: L=P.map(seg,[(k,a,min(N,a+S)) for k,a in enumerate(range(0,N,S))],chunksize=1)
        open(OUT+'.txt','w').write(''.join("file '%s'\n"%os.path.abspath(f) for f in L));sp.run(['ffmpeg','-v','error','-y','-f','concat','-safe','0','-i',OUT+'.txt','-c','copy',OUT],check=True);print('done',OUT)

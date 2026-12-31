"""Pen-line drawing engine: ink strokes, the stickman rig, basic props. See SKILL.md for the API."""
import cairo,math,os,numpy as np,cv2
from fontTools.ttLib import TTFont
from fontTools.pens.recordingPen import DecomposingRecordingPen
sin,cos,pi=math.sin,math.cos,math.pi
CR=(.965,.925,.835);K=(.07,.06,.06);RED=(.80,.09,.11);GRN=(.60,.79,.56);GLD=(.97,.79,.28);WHT=(1,.985,.94);BLU=(.70,.84,.92)
cl=lambda u,a=0,b=1:max(a,min(b,u))
e3=lambda u:cl(u)**2*(3-2*cl(u))
mx=lambda a,b,u:a+(b-a)*u
def pop(t,t0=0,d=.3):
    a=(t-t0)/d
    return .001 if a<=0 else 1 if a>=1 else max(.001,1+2.4*(a-1)**3+1.4*(a-1)**2)
LT=(1,.97,.90);DK=(.10,.08,.19)
_LUM={RED:(1,.30,.42),(.2,.45,.25):(.45,.95,.55),(.45,.33,.26):(.85,.66,.48),(.85,.25,.45):(1,.45,.70)}
_F={}
def font(f):
    if f not in _F: T=TTFont(os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','assets',f+'-normal.ttf'));_F[f]=(T.getBestCmap(),T.getGlyphSet(),T['hmtx'],T['head'].unitsPerEm)
    return _F[f]
class Ink:
    def __init__(s,t=0,W=1920,H=1080):
        s.sf=cairo.ImageSurface(cairo.FORMAT_RGB24,W,H);s.c=c=cairo.Context(s.sf);c.set_source_rgb(*CR);c.paint();c.set_line_cap(1);c.set_line_join(1);s.n=0;s.b=int(t*7);s.W,s.H=W,H;s.dark=0
    def img(s): return np.ndarray((s.H,s.W,4),np.uint8,s.sf.get_data())[...,:3].copy()
    def at(s,x=0,y=0,k=1,r=0,d=1): return _At(s.c,x,y,k,r,d)
    def dense(s,P,smooth,closed):
        P=np.asarray(P,float)
        if closed: P=np.vstack([P,P[:1]])
        out=[]
        for i in range(len(P)-1):
            a,b=P[i],P[i+1];n=max(2,int(np.hypot(*(b-a))/7));u=np.linspace(0,1,n,endpoint=False)[:,None]
            if smooth and len(P)>2:
                z=P[i-1] if i>0 else (P[-2] if closed else a);q=P[i+2] if i+2<len(P) else (P[1] if closed else b)
                out.append(.5*((2*a)+(b-z)*u+(2*z-5*a+4*b-q)*u*u+(3*a-z-3*b+q)*u**3))
            else: out.append(a+(b-a)*u)
        return np.vstack(out+[P[-1:]])
    def s(s,P,w=4.6,col=K,fill=None,closed=False,smooth=True,wob=1.,a=1):
        """one hand-drawn pen stroke: wobbles, swells and tapers"""
        if s.dark:
            if col==K and not (fill is not None and min(fill)>.62): col=LT
            elif fill is None: col=_LUM.get(tuple(col),col)
        c=s.c;s.n+=1;Q=s.dense(P,smooth,closed or fill is not None);cl_=closed or fill is not None
        d=np.r_[0,np.cumsum(np.hypot(*np.diff(Q,axis=0).T))];h=s.n*12.9898;h2=h+(s.b%5)*2.4
        dx=wob*(1.5*np.sin(d/61+h)+.8*np.sin(d/23+h2*1.7));dy=wob*(1.5*np.sin(d/53+h*1.3)+.8*np.sin(d/27+h2*2.3))
        if cl_: e=np.minimum(1,np.minimum(d,d[-1]-d)/60);dx*=e;dy*=e
        Q=Q+np.c_[dx,dy]
        if fill is not None:
            c.new_path();c.move_to(*Q[0]);[c.line_to(*q) for q in Q[1:]];c.close_path();c.set_source_rgba(*fill,a);c.fill()
        if not w: return Q
        g=np.gradient(Q,axis=0);l=np.hypot(*g.T)+1e-6;N=np.c_[-g[:,1]/l,g[:,0]/l];W=w*.5*(.98+.24*np.sin(d/83+h*.7)+.10*np.sin(d/31+h))
        if not cl_: W*=.45+.55*np.minimum(1,np.minimum(d,d[-1]-d)/(w*3.2)+.02)
        A=Q+N*W[:,None];B=(Q-N*W[:,None])[::-1];c.set_source_rgba(*col,a);c.new_path();c.set_fill_rule(0)
        if cl_ :
            for V in(A,B): c.move_to(*V[0]);[c.line_to(*q) for q in V[1:]];c.close_path()
        else: c.move_to(*A[0]);[c.line_to(*q) for q in np.vstack([A[1:],B])];c.close_path()
        c.set_fill_rule(0);c.fill();return Q
    def ln(s,*P,w=4.6,col=K,**q): return s.s(P,w,col,smooth=False,**q)
    def cv(s,*P,w=4.6,col=K,**q): return s.s(P,w,col,**q)
    def pg(s,*P,fill=CR,w=4.6,col=K,**q): return s.s(P,w,col,fill,True,False,**q)
    def bl(s,*P,fill=CR,w=4.6,col=K,**q): return s.s(P,w,col,fill,True,True,**q)
    def el(s,x,y,rx,ry=None,fill=CR,w=4.6,col=K,r=0,**q):
        ry=ry or rx;n=14;return s.s([(x+rx*cos(i*2*pi/n-1.9)*cos(r)-ry*sin(i*2*pi/n-1.9)*sin(r),y+rx*cos(i*2*pi/n-1.9)*sin(r)+ry*sin(i*2*pi/n-1.9)*cos(r)) for i in range(n)],w,col,fill,True,True,**q)
    def dot(s,x,y,rx,ry=None,col=K,r=0):
        c=s.c;c.save();c.translate(x,y);c.rotate(r);c.scale(rx,ry or rx);c.new_path();c.arc(0,0,1,0,2*pi);c.restore();c.set_source_rgb(*col);c.fill()
    def arc(s,x,y,r,a,b,w=4.2,ry=None,**q): n=9;return s.s([(x+r*cos(a+(b-a)*i/n),y+(ry or r)*sin(a+(b-a)*i/n)) for i in range(n+1)],w,**q)
    def tx(s,S,x,y,z=120,col=K,r=0,f='caveat-brush-latin-400',halo=1):
        HL=DK if s.dark else CR
        if s.dark: col=_LUM.get(tuple(col),LT if col==K and halo else col)
        ext=font(f.replace('latin','latin-ext'))
        def F(ch):
            for q in (font(f),ext):
                if ord(ch) in q[0]: return q
            raise ValueError('no glyph for %r: on-screen text is English/Latin only; draw the rupee sign with rup()'%ch)
        u=font(f)[3];k=z/u;W=sum(F(ch)[2][F(ch)[0][ord(ch)]][0] for ch in S)*k;c=s.c;c.save();c.translate(x,y);c.rotate(r+.004*sin(s.b*2.1));c.translate(-W/2,z*.33);c.scale(k,-k);c.new_path()
        for ch in S:
            cm,gs,hm,_=F(ch);g=cm[ord(ch)];p=DecomposingRecordingPen(gs);gs[g].draw(p);cur=(0,0)
            for op,a in p.value:
                if op=='moveTo': c.move_to(*a[0]);cur=a[0]
                elif op=='lineTo': c.line_to(*a[0]);cur=a[0]
                elif op=='curveTo': c.curve_to(*a[0],*a[1],*a[2]);cur=a[2]
                elif op=='qCurveTo':
                    a=list(a)
                    for i in range(len(a)-1):
                        q=a[i];e=a[i+1] if i==len(a)-2 else ((q[0]+a[i+1][0])/2,(q[1]+a[i+1][1])/2)
                        c.curve_to(cur[0]+2/3*(q[0]-cur[0]),cur[1]+2/3*(q[1]-cur[1]),e[0]+2/3*(q[0]-e[0]),e[1]+2/3*(q[1]-e[1]),*e);cur=e
                else: c.close_path()
            c.translate(hm[g][0],0)
        if halo: c.set_source_rgb(*HL);c.set_line_width(14/k);c.stroke_preserve()
        c.set_source_rgb(*col);c.fill();c.restore();return W
class _At:
    def __init__(s,c,x,y,k,r,d): s.c=c;s.a=(x,y,k,r,d)
    def __enter__(s): x,y,k,r,d=s.a;s.c.save();s.c.translate(x,y);s.c.rotate(r);s.c.scale(k*d,k)
    def __exit__(s,*a): s.c.restore()
def ik(a,b,l1,l2,s):
    dx,dy=b[0]-a[0],b[1]-a[1];D=max(1e-3,math.hypot(dx,dy));f=max(1,D/(l1+l2)*1.004);l1*=f;l2*=f;x=(l1*l1-l2*l2+D*D)/(2*D);h=math.sqrt(max(0,l1*l1-x*x));return (a[0]+dx/D*x-dy/D*h*s,a[1]+dy/D*x+dx/D*h*s)
HR=76
def head(p,x,y,f=.6,m='smile',br=None,hair='man',t=0,k=1,r=0,look=0,shut=0,shades=0):
    R=HR;c=p.c;side=f>=.95;f=min(f,.95)
    with p.at(x,y,k,r):
        dk0=p.dark;p.dark=0
        if hair=='woman': p.bl((-20,-R-6),(-R-8,-30),(-R-16,60),(-R-22,128),(-R+6,122),(-R+34,134),(-R+50,70),(0,40),(40,-20),(30,-R+4),w=4)
        dk=dk0;p.el(0,0,R,R*1.02);c.save();c.new_path();c.arc(0,0,R-1,0,2*pi);c.clip()
        ox=f*R*.46;ey=-R*.14;bl=shut or (t%3.1)>2.98
        E=[f*R*.66] if side else [ox-R*.21*(1-.1*f),ox+R*.25*(1-.25*f)]
        for i,e in enumerate(E):
            if shades: continue
            if bl: p.arc(e,ey+4,12,pi*1.1 if shut else .1*pi,pi*1.9 if shut else .9*pi,3.8)
            elif m in('yell','cry') and br=='sad': p.ln((e-13,ey-6),(e+9,ey+4),w=4.4) if i==0 else p.ln((e+13,ey-6),(e-9,ey+4),w=4.4)
            else: p.dot(e+look*4,ey,7.2,12.5,K)
            if br=='ang': p.ln((e-(20 if i==0 and not side else 14),ey-(30 if (i==0 and not side) else 16)),(e+(14 if i==0 and not side else 20),ey-(16 if (i==0 and not side) else 30)),w=5) if not side else p.ln((e-18,ey-32),(e+18,ey-16),w=5)
            elif br=='sad': 
                q=-1 if (i==0 and not side) else 1
                p.ln((e-16,ey-28+7*q*-1),(e+16,ey-28+7*q),w=4.2) if not side else p.ln((e-16,ey-24),(e+14,ey-34),w=4.2)
            elif br=='up': p.arc(e,ey-22,16,pi*1.15,pi*1.85,3.8)
        if shades:
            for e in E: p.bl((e-22,ey-14),(e+20,ey-14),(e+18,ey+10),(e,ey+18),(e-19,ey+10),fill=K,w=2)
            p.ln((-R,ey-8),(R*f+20,ey-12),w=4.5)
        mx_=f*R*(.62 if side else .5);y=R*.40
        if m=='smile': p.cv((mx_-34,y-6),(mx_-14,y+9),(mx_+12,y+9),(mx_+36,y-10));p.ln((mx_-40,y-10),(mx_-30,y-2),w=3.6)
        elif m=='grin': p.bl((mx_-38,y-12),(mx_-4,y-6),(mx_+38,y-16),(mx_+26,y+20),(mx_-4,y+30),(mx_-28,y+16),fill=WHT);p.cv((mx_-34,y+2),(mx_,y+8),(mx_+34,y),w=3)
        elif m=='open': p.bl((mx_-30,y-10),(mx_,y-5),(mx_+32,y-14),(mx_+22,y+22),(mx_-2,y+30),(mx_-22,y+16),fill=K,w=3);p.dot(mx_+2,y+20,13,7,RED)
        elif m=='sad': p.cv((mx_-30,y+14),(mx_-10,y-2),(mx_+12,y-2),(mx_+32,y+12))
        elif m=='flat': p.cv((mx_-28,y+4),(mx_,y+1),(mx_+30,y+6))
        elif m=='worry': p.cv((mx_-32,y+8),(mx_-18,y-2),(mx_-2,y+9),(mx_+14,y-2),(mx_+32,y+8))
        elif m=='o': p.el(mx_+4,y+6,12,15,fill=K,w=2)
        elif m=='grit': p.bl((mx_-34,y-8),(mx_,y-10),(mx_+34,y-10),(mx_+36,y+14),(mx_,y+16),(mx_-34,y+16),fill=WHT);p.ln((mx_-32,y+3),(mx_+34,y+2),w=2.8);[p.ln((mx_+o,y-8),(mx_+o,y+14),w=2.6) for o in(-18,0,18)]
        elif m in('yell','cry'): p.bl((mx_-30,y-13),(mx_,y-18),(mx_+30,y-14),(mx_+28,y+20),(mx_,y+34),(mx_-26,y+20),fill=K,w=3);p.dot(mx_,y+21,15,7,RED);p.pg((mx_-20,y-10),(mx_+20,y-10),(mx_+16,y-2),(mx_-16,y-2),fill=WHT,w=0)
        c.restore();b=2*sin(t*5);p.dark=dk if hair!='woman' else 0
        if hair=='man': [p.cv((-18+i*13,-R+2-3*(i==1)),(-16+i*14+6,-R-15),(6+i*17+b,-R-26-3*i),w=3.8) for i in range(3)]
        elif hair=='kid': [p.cv((-4+i*8,-R),(-10+i*12,-R-14),(-20+i*22,-R-22+b),w=4.4) for i in range(3)]
        elif hair=='woman': p.cv((-R+2,-6),(-R+18,-46),(-14,-R+14),(38,-R+12),w=4);[p.cv((8+i*14,-R+8),(16+i*13,-R+24),(14+i*16,-R+38),w=3.4) for i in range(3)];[p.cv((-R+6+i*11,34),(-R-4+i*12,74),(-R-2+i*13,112),w=3) for i in range(3)]
        elif hair=='boss': [p.cv((-R+4,-10+i*14),(-R-14,-16+i*14),(-R-20,-6+i*16),w=4) for i in range(3)];p.cv((ox-28,R*.24),(ox,R*.16),(ox+34,R*.22),w=9,col=(.07,.06,.061))
        p.dark=dk
def hand(p,x,y,a=0,kd='o',k=1):
    with p.at(x,y,k,a):
        if kd=='pt': p.cv((-6,-11),(8,-13),(44,-6),(46,1),(12,5));p.bl((-10,-9),(6,-12),(16,0),(8,13),(-8,11))
        elif kd=='f': p.el(4,0,14,13)
        else: p.el(10,0,18,10.5);p.cv((2,-9),(8,-19),(16,-16),w=3.6)
AL,LL=110,144.5
def walk(ph,S=78,lift=36):
    o=[]
    for q in(0,.5):
        u=(ph+q)%1
        o.append((S-4*S*u,0) if u<.5 else (-S+2*S*e3((u-.5)*2),-lift*sin(pi*(u-.5)*2)))
    return o
def fig(p,x,gy=900,k=1,d=1,t=0,f=.6,L=None,R=None,bL=None,bR=None,hL='o',hR='o',aL=None,aR=None,feet=None,hip=288,hx=0,lean=0,m='smile',br=None,hair='man',tie=0,over=0,nod=0,wk=None,shades=0,shut=0,legs=1,look=0,kn=None,dress=0,arms=1,neck=0):
    """gy = ground. hands are relative to the shoulder; authored facing right, d=-1 mirrors"""
    side=f>=.95;br_=2.2*sin(t*2.6);bob=0
    if wk is not None: feet=walk(wk);bob=7*abs(sin(2*pi*wk));a=sin(2*pi*wk+pi/2);L=L or (-10+95*a,195-18*abs(a));R=R or (10-95*a,195-18*abs(a))
    H=(hx,-hip-bob);S=(H[0]+200*sin(lean),H[1]-200*cos(lean)-br_);N=(S[0]+(HR+12)*sin(lean+nod),S[1]-(HR+12)*cos(lean+nod))
    L=L or ((-36,212) if not side else (-12,214));R=R or ((36,212) if not side else (14,214));ft=feet or ([(-48,0),(50,0)] if not side else [(-14,0),(16,0)])
    P={}
    with p.at(x,gy,k,0,d):
        def arm(h,b,kd,a,i):
            u=(S[0]+h[0],S[1]+h[1]);dn=h[1]>abs(h[0])*.7
            b=b if b is not None else ((1 if side else (1 if i==0 else -1)) if dn else (1 if h[0]>=0 else -1))
            e=ik(S,u,AL,AL,b);p.s([S,((S[0]*.45+e[0]*.55),(S[1]*.45+e[1]*.55)),e,((u[0]*.45+e[0]*.55),(u[1]*.45+e[1]*.55)),u] if 0 else [S,e,u],smooth=False);hand(p,*u,a if a is not None else math.atan2(u[1]-e[1],u[0]-e[0]),kd);return (x+d*k*u[0],gy+k*u[1])
        if arms and not over: P['L']=arm(L,bL,hL,aL,0)
        if legs:
            for i,(fx,fy) in enumerate(ft):
                b=(kn[i] if kn else (-1 if side or wk is not None else (1 if i==0 else -1)));F=(fx,fy-8);kn_=ik(H,F,LL,LL,b);p.ln(H,kn_,F);g=-1 if (i==0 and not side and wk is None) else 1;p.el(F[0]+15*g,F[1]+2,23,8.5)
        if dress : p.pg((S[0]-12,S[1]+4),(S[0]+14,S[1]+4),(H[0]+30,H[1]-30),(H[0]+64,H[1]+130),(H[0]-62,H[1]+130),(H[0]-26,H[1]-30))
        else: p.cv(S,((S[0]+H[0])/2-4,(S[1]+H[1])/2),H,w=5)
        if tie: p.pg((S[0]-7,S[1]+10),(S[0]+9,S[1]+10),(S[0]+6,S[1]+24),(S[0]+15,S[1]+92),(S[0]+2,S[1]+112),(S[0]-12,S[1]+92),(S[0]-3,S[1]+24),fill=K,w=2)
        if arms and not over: P['R']=arm(R,bR,hR,aR,1)
        head(p,N[0],N[1]+2*sin(t*3.1),f,m,br,hair,t,1,lean*.6+nod,look,shut,shades)
        if arms and over: P['L']=arm(L,bL,hL,aL,0);P['R']=arm(R,bR,hR,aR,1)
    P['H']=(x+d*k*N[0],gy+k*N[1]);P['S']=(x+d*k*S[0],gy+k*S[1]);return P
# ------------- props
def rup(p,x,y,z,col=K,w=None):
    w=w or max(2.4,z*.09)
    with p.at(x,y,z/100): w*=100/z;p.ln((-28,-42),(30,-42),w=w,col=col);p.ln((-28,-18),(30,-18),w=w,col=col);p.cv((-26,-42),(2,-42),(16,-28),(6,-6),(-26,2),w=w,col=col);p.ln((-22,2),(20,46),w=w,col=col)
def note(p,x,y,k=1,r=0,t=0,fill=GRN):
    with p.at(x,y,k,r): b=7*sin(t*4+x*.01);p.s([(-74,-36),(-30,-40-b),(30,-32+b),(74,-38),(74,36),(30,42+b),(-30,34-b),(-74,38)],4.2/max(.6,k**.5),K,fill,True,False);p.el(0,0,21,21,fill=CR,w=3);rup(p,0,1,27,w=3)
def coin(p,x,y,r=30,sp=1.,fill=GLD):
    c=max(.12,abs(sp));p.el(x,y,r*c,r,fill=fill,w=3.8);rup(p,x,y,r*1.05,w=3) if c>.6 and r>17 else None
def stack(p,x,y,n,rx=46,h=17,j=1):
    for i in range(int(n)): o=5*sin(i*2.7+x)*j;p.s([(x-rx+o,y-i*h),(x-rx+o,y-i*h-h),(x+rx+o,y-i*h-h),(x+rx+o,y-i*h)],3.6,K,GLD,True,False);p.el(x+o,y-i*h-h,rx,9,fill=GLD,w=3.4)
def sack(p,x,y,k=1,r=0,rs=1):
    with p.at(x,y,k,r): p.bl((-26,-196),(-92,-120),(-120,-40),(-84,0),(0,6),(84,0),(120,-40),(92,-120),(26,-196),fill=WHT);p.bl((-26,-198),(-52,-236),(-18,-226),(0,-244),(20,-226),(50,-238),(26,-198),fill=WHT);p.cv((-34,-198),(0,-190),(34,-198),w=6);[p.cv((-88+i*16,-40),(-80+i*16,-22),(-66+i*16,-12),w=3) for i in range(2)];rup(p,0,-88,84) if rs else None
def pot(p,x,y,k=1):
    with p.at(x,y,k): p.bl((-40,-150),(-104,-108),(-112,-48),(-64,0),(64,0),(112,-48),(104,-108),(40,-150));p.pg((-30,-157),(30,-157),(30,-148),(-30,-148),fill=K,w=2);p.cv((-107,-88),(0,-74),(107,-88),w=3.4);p.cv((-110,-72),(0,-58),(110,-72),w=3.4);[p.ln((70+i*10,-30+i*-6),(58+i*10,-16-i*4),w=3) for i in range(3)]
def bub(p,x,y,rx,ry,tail=None):
    n=9;[p.el(x+rx*.78*cos(i*2*pi/n),y+ry*.74*sin(i*2*pi/n),rx*.36,ry*.42) for i in range(n)];p.c.save();p.c.translate(x,y);p.c.scale(rx*.86,ry*.84);p.c.arc(0,0,1,0,2*pi);p.c.restore();p.c.set_source_rgb(*CR);p.c.fill()
    if tail: [p.el(mx(x,tail[0],u)+0,mx(y,tail[1],u),z,z*.86) for u,z in((.70,15),(.84,10),(.95,6))]
def car(p,x,y,k=1,d=1,t=0,sp=0,fill=RED,drv=None):
    with p.at(x,y,k,0,d):
        p.bl((-120,-120),(-70,-205),(60,-205),(130,-122),fill=BLU)
        if drv:
            c=p.c;c.save();c.new_path();[c.line_to(*q) for q in((-116,-122),(-84,-186),(-60,-201),(52,-201),(84,-180),(126,-122))];c.close_path();c.clip();head(p,34,-150+1.5*sin(t*20),.95,drv[0],drv[1],'man',t,.55,shades=drv[2]);c.restore()
        p.ln((-34,-204),(-30,-120));p.s([(-236,-40),(-240,-104),(-130,-124),(130,-124),(226,-92),(244,-40)],4.8,K,fill,True,False);p.el(228,-78,12,14,fill=GLD);p.ln((-30,-96),(0,-96));p.ln((-3,-120),(-3,-44),w=3)
        for a in(-140,142): p.el(a,-38,42,42);p.el(a,-38,16,16);[p.ln((a+18*cos(sp*t+j*2.1),-38+18*sin(sp*t+j*2.1)),(a+36*cos(sp*t+j*2.1),-38+36*sin(sp*t+j*2.1)),w=3) for j in range(3)]
def house(p,x,y,k=1):
    with p.at(x,y,k): p.pg((-150,0),(-150,-190),(150,-190),(150,0));p.pg((-190,-180),(0,-320),(190,-180));p.pg((-96,0),(-96,-124),(-26,-124),(-26,0));p.dot(-38,-60,4);p.pg((40,-140),(106,-140),(106,-78),(40,-78));p.ln((73,-140),(73,-78),w=3);p.ln((40,-109),(106,-109),w=3)
def tree(p,x,y,k=1,g=1,coins=0,t=0):
    with p.at(x,y,k):
        p.cv((-20,0),(-13,-90),(-20,-200));p.cv((24,0),(15,-90),(22,-200));p.ln((-2,-120),(-3,-60),w=3);C=[(-92,-230,74),(88,-236,76),(-52,-320,80),(54,-326,80),(0,-256,92)];[p.el(*a,fill=GRN) for a in C];p.c.set_source_rgb(*GRN);[(p.c.arc(a,b,r-7,0,2*pi),p.c.fill()) for a,b,r in C];[p.arc(a,b,22,.2,1.7,3) for a,b in((-80,-240),(70,-250),(0,-330),(10,-230))]
        for i in range(coins): coin(p,*((-110,-250),(100,-270),(-30,-360),(30,-230),(-60,-300),(60,-340),(-140,-200),(130,-205),(0,-290),(-60,-205),(75,-200),(110,-330),(-105,-330))[i%13],19)
def mk(p,x,y,r,a,n=3,sp=.3,l=22,w=3.6): [p.ln((x+r*cos(a+(i-(n-1)/2)*sp),y+r*sin(a+(i-(n-1)/2)*sp)),(x+(r+l)*cos(a+(i-(n-1)/2)*sp),y+(r+l)*sin(a+(i-(n-1)/2)*sp)),w=w) for i in range(n)]
def gl(p,a=180,b=1740,y=902): p.ln((a,y),(b,y),w=4)
def cross(p,x,y,z,t,t0):
    for i,s in enumerate((1,-1)):
        u=cl((t-t0-i*.14)/.13)
        if u>0: p.ln((x-z*s,y-z),(x-z*s+2*z*s*u,y-z+2*z*u),w=20,col=RED)
def sweat(p,x,y,t,n=2):
    for i in range(n): u=(t*1.3+i/n)%1;X=x+(-1 if i%2 else 1)*(88+18*u);Y=y-30+70*u;p.bl((X,Y-13),(X+7,Y+4),(X,Y+11),(X-7,Y+4),fill=BLU,w=2.8)
def bulb(p,x,y,k=1,on=1):
    with p.at(x,y,k): p.bl((-14,34),(-20,12),(-40,-12),(-34,-48),(0,-64),(34,-48),(40,-12),(20,12),(14,34),fill=GLD if on else CR);p.ln((-14,42),(14,42));p.ln((-10,51),(10,51));p.cv((-10,30),(-12,-6),(0,6),(12,-6),(10,30),w=2.8);mk(p,0,-14,66,-pi/2,5,.55) if on else None
def heart(p,x,y,k): 
    with p.at(x,y,k): p.bl((0,30),(-34,0),(-34,-26),(-14,-34),(0,-14),(14,-34),(34,-26),(34,0),fill=RED,w=3.4)

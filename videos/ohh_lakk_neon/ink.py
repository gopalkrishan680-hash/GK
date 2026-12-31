"""Pen-line drawing engine: ink strokes, the stickman rig, basic props. See SKILL.md for the API."""
import cairo,math,os,numpy as np,cv2
from fontTools.ttLib import TTFont
from fontTools.pens.recordingPen import DecomposingRecordingPen
sin,cos,pi=math.sin,math.cos,math.pi
CR=(0,0,0);K=(.07,.06,.06);MAG=(1,0,1);ORG_=(1,.55,0);WH=(1,1,1);RED=(.80,.09,.11);GRN=(.60,.79,.56);GLD=(.97,.79,.28);WHT=(1,.985,.94);BLU=(.70,.84,.92)
cl=lambda u,a=0,b=1:max(a,min(b,u))
e3=lambda u:cl(u)**2*(3-2*cl(u))
mx=lambda a,b,u:a+(b-a)*u
def pop(t,t0=0,d=.3):
    a=(t-t0)/d
    return .001 if a<=0 else 1 if a>=1 else max(.001,1+2.4*(a-1)**3+1.4*(a-1)**2)
def M(c,ink=ORG_):
    """any old colour -> the poster's two inks"""
    if c is not None and tuple(c) in _RAW: return c
    if c is None or tuple(c) in(K,CR): return ink
    r,g,b=c[:3];a,z=max(r,g,b),min(r,g,b)
    if a-z<.14: return WH if a>.93 else ink
    h=__import__('colorsys').rgb_to_hsv(r,g,b)[0]*360
    if a==1 and z==0 or c in _RAW: return c
    return ORG_ if 14<h<165 else MAG
NOIR=(.004,.004,.004);_RAW={NOIR}
def dim(c,u): q=tuple(round(v*u,3) for v in c);_RAW.add(q);return q
_F={}
def font(f):
    if f=='Inter' and f not in _F: T=TTFont(os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','assets','Inter-ExtraBoldItalic.otf'));_F[f]=(T.getBestCmap(),T.getGlyphSet(),T['hmtx'],T['head'].unitsPerEm)
    if f not in _F: T=TTFont(os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','assets',f+'-normal.ttf'));_F[f]=(T.getBestCmap(),T.getGlyphSet(),T['hmtx'],T['head'].unitsPerEm)
    return _F[f]
class Ink:
    def __init__(s,t=0,W=1920,H=1080):
        s.sf=cairo.ImageSurface(cairo.FORMAT_RGB24,W,H);s.c=c=cairo.Context(s.sf);c.set_source_rgb(*CR);c.paint();c.set_line_cap(1);c.set_line_join(1);s.n=0;s.b=int(t*7);s.W,s.H=W,H;s.ink=ORG_;s.lw=1.22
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
    def s(s,P,w=4.6,col=K,fill=None,closed=False,smooth=True,wob=.3,a=1,raw=0,rim=0,tp=1):
        """one hand-drawn pen stroke: wobbles, swells and tapers"""
        c=s.c;s.n+=1;Q=s.dense(P,smooth,closed or (fill is not None and not rim));cl_=closed or fill is not None
        d=np.r_[0,np.cumsum(np.hypot(*np.diff(Q,axis=0).T))];h=s.n*12.9898;h2=h+(s.b%5)*2.4
        dx=wob*(1.5*np.sin(d/61+h)+.8*np.sin(d/23+h2*1.7));dy=wob*(1.5*np.sin(d/53+h*1.3)+.8*np.sin(d/27+h2*2.3))
        if cl_: e=np.minimum(1,np.minimum(d,d[-1]-d)/60);dx*=e;dy*=e
        Q=Q+np.c_[dx,dy]
        ink=M(col,s.ink) if tuple(col)!=K or fill is None or tuple(fill) in(K,CR,WHT) else M(fill,s.ink)
        if fill is not None:
            x_,y_=Q[:,0],Q[:,1];ar=abs(np.dot(x_[:-1],y_[1:])-np.dot(x_[1:],y_[:-1]))/2
            solid=raw or (tuple(fill)==K and w<=3) or w==0 or (ar<1300 and tuple(fill) not in(K,CR) and max(fill)>.4);fc=(fill if raw else ink if tuple(fill)==K else M(fill,s.ink)) if solid and tuple(fill)!=(0,0,0) or raw else (0,0,0)
            c.new_path();c.move_to(*Q[0]);[c.line_to(*q) for q in Q[1:]];c.close_path();c.set_source_rgba(*fc,a);c.fill()
        if not w: return Q
        w=w*1.5*s.lw
        g=np.gradient(Q,axis=0);l=np.hypot(*g.T)+1e-6;N=np.c_[-g[:,1]/l,g[:,0]/l];u=d/max(d[-1],1e-6)
        if cl_ or rim:
            ar=np.dot(Q[:-1,0],Q[1:,1])-np.dot(Q[1:,0],Q[:-1,1]);o=-1 if ar>0 else 1
            li=np.clip(o*(N[:,0]*-.75+N[:,1]*-.5),-1,1);li=np.convolve(np.pad(li,6,mode='edge'),np.ones(13)/13,'valid');W=w*.5*(.78+.42*li)
            if rim: W=W*(.3+.7*np.minimum(1,np.minimum(d,d[-1]-d)/40))
        else: W=w*.5*(.98+.12*np.sin(d/83+h*.7))*(.12+.95*np.sin(pi*np.clip(u,0,1))**.5 if d[-1]>70 and tp else np.ones_like(d))
        A=Q+N*W[:,None];B=(Q-N*W[:,None])[::-1];c.set_source_rgba(*ink,a);c.new_path();c.set_fill_rule(0)
        if cl_ and not rim:
            for V in(A,B): c.move_to(*V[0]);[c.line_to(*q) for q in V[1:]];c.close_path()
        else: c.move_to(*A[0]);[c.line_to(*q) for q in np.vstack([A[1:],B])];c.close_path()
        c.fill();return Q
    def ln(s,*P,w=4.6,col=K,**q): return s.s(P,w,col,smooth=False,**q)
    def cv(s,*P,w=4.6,col=K,**q): return s.s(P,w,col,**q)
    def pg(s,*P,fill=CR,w=4.6,col=K,**q): return s.s(P,w,col,fill,True,False,**q)
    def bl(s,*P,fill=CR,w=4.6,col=K,**q): return s.s(P,w,col,fill,True,True,**q)
    def el(s,x,y,rx,ry=None,fill=CR,w=4.6,col=K,r=0,**q):
        ry=ry or rx;n=14;return s.s([(x+rx*cos(i*2*pi/n-1.9)*cos(r)-ry*sin(i*2*pi/n-1.9)*sin(r),y+rx*cos(i*2*pi/n-1.9)*sin(r)+ry*sin(i*2*pi/n-1.9)*cos(r)) for i in range(n)],w,col,fill,True,True,**q)
    def dot(s,x,y,rx,ry=None,col=K,r=0):
        c=s.c;c.save();c.translate(x,y);c.rotate(r);c.scale(rx,ry or rx);c.new_path();c.arc(0,0,1,0,2*pi);c.restore();c.set_source_rgb(*M(col,s.ink));c.fill()
    def arc(s,x,y,r,a,b,w=4.2,ry=None,**q): n=9;return s.s([(x+r*cos(a+(b-a)*i/n),y+(ry or r)*sin(a+(b-a)*i/n)) for i in range(n+1)],w,**q)
    def tx(s,S,x,y,z=120,col=K,r=0,f=None,halo=1,al=1,fit=1.12):
        if z<2: return
        cv=font('caveat-brush-latin-400');W0=sum(cv[2][cv[0][ord(ch)]][0] if ord(ch) in cv[0] else 500 for ch in S)*z/cv[3]
        c=s.c;cc=M(col,ORG_);cc=tuple(v*al for v in cc)
        if set(S)<=set('OHLAK !'):
            W=sum(GW[ch] for ch in S)-.22;h=min(z*.78,W0*1.2/W);c.save();c.translate(x,y);c.rotate(r);c.transform(cairo.Matrix(1,0,-.24,1,0,0));c.translate(-W*h/2,-h/2);c.scale(h,h);cx=0;c.set_line_cap(0);c.set_line_join(0);inL=0
            for ch in S:
                if ch=='L': inL=1
                if ch=='O': inL=0
                col_=tuple(v*al for v in(MAG if inL or 'O' not in S else ORG_))
                if tuple(col)==WHT: col_=WH
                def path():
                    c.new_path()
                    for P in GL[ch]:
                        c.move_to(cx+P[0][0],P[0][1]);[c.line_to(cx+a,b) for a,b in P[1:]]
                    if ch=='O': R=.3;X0,X1=cx+.1,cx+1.0;c.arc(X0+R,.1+R,R,pi,1.5*pi);c.arc(X1-R,.1+R,R,1.5*pi,2*pi);c.arc(X1-R,.9-R,R,0,.5*pi);c.arc(X0+R,.9-R,R,.5*pi,pi);c.close_path()
                if halo: path();c.set_source_rgb(0,0,0);c.set_line_width(.2+18/h);c.stroke()
                path();c.set_source_rgb(*col_);c.set_line_width(.205);c.stroke();cx+=GW[ch]
            c.restore();return
        cm,gs,hm,u=font('Inter');SX=1.22;W1=sum(hm[cm[ord(ch)]][0] for ch in S)/u*SX;k=min(z*.86,W0*fit/W1)/u;c.save();c.translate(x,y);c.rotate(r);c.translate(-W1*u*k/2,k*u*.36);c.scale(k*SX,-k);c.new_path()
        for ch in S:
            g=cm[ord(ch)];p=DecomposingRecordingPen(gs);gs[g].draw(p)
            for op,a in p.value: (c.move_to(*a[0]) if op=='moveTo' else c.line_to(*a[0]) if op=='lineTo' else c.curve_to(*a[0],*a[1],*a[2]) if op=='curveTo' else c.close_path())
            c.translate(hm[g][0],0)
        if halo: c.set_source_rgb(0,0,0);c.set_line_width(18/k);c.stroke_preserve()
        c.set_source_rgb(*cc);c.fill();c.restore()
GW={'O':1.32,'H':1.3,'L':1.12,'A':1.27,'K':1.2,' ':.5,'!':.5}
GL={'O':[],' ':[],'H':[((.1,0),(.1,1)),((1,0),(1,1)),((.1,.5),(1,.5))],'L':[((.1,0),(.1,.9),(1.0,.9))],'A':[((.0,1),(.72,.1),(.98,.1),(.98,1)),((.42,.66),(.98,.66))],'K':[((.1,0),(.1,1)),((1.02,-.02),(.3,.5),(1.02,1.02))],'!':[((.12,0),(.12,.66)),((.12,.78),(.12,1))]}
class _At:
    def __init__(s,c,x,y,k,r,d): s.c=c;s.a=(x,y,k,r,d)
    def __enter__(s): x,y,k,r,d=s.a;s.c.save();s.c.translate(x,y);s.c.rotate(r);s.c.scale(k*d,k)
    def __exit__(s,*a): s.c.restore()
def ik(a,b,l1,l2,s):
    dx,dy=b[0]-a[0],b[1]-a[1];D=max(1e-3,math.hypot(dx,dy));f=max(1,D/(l1+l2)*1.004);l1*=f;l2*=f;x=(l1*l1-l2*l2+D*D)/(2*D);h=math.sqrt(max(0,l1*l1-x*x));return (a[0]+dx/D*x-dy/D*h*s,a[1]+dy/D*x+dx/D*h*s)
AL,LL=110,144.5
def walk(ph,S=78,lift=36):
    o=[]
    for q in(0,.5):
        u=(ph+q)%1
        o.append((S-4*S*u,0) if u<.5 else (-S+2*S*e3((u-.5)*2),-lift*sin(pi*(u-.5)*2)))
    return o
from neon import *
import neon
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

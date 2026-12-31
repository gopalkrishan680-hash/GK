"""Body-outline figures in the poster's style: black bodies, orange + magenta calligraphic rim lines."""
import math,json,os,sys,numpy as np
I=sys.modules['ink'];K,CR,WHT,MAG,ORG_,WH,pi,sin,cos,mx,ik,walk,AL,LL,M,dim=(getattr(I,n) for n in 'K CR WHT MAG ORG_ WH pi sin cos mx ik walk AL LL M dim'.split())
BK=(0,0,0)
def hand(p,x,y,a=0,kd='o',k=1,col=None):
    q=col or p.ink
    with p.at(x,y,k,a):
        if kd=='pt': p.bl((-8,-10),(12,-13),(30,-11),(56,-7),(58,-1),(30,1),(26,10),(8,13),(-8,9),w=3,col=q);p.ln((12,3),(25,4),w=2.2,col=q,tp=0)
        elif kd=='f': p.bl((-8,-9),(6,-15),(24,-12),(28,2),(20,13),(4,14),(-8,9),w=3.2,col=q);p.ln((12,-4),(26,-4),w=2.2,col=q,tp=0);p.ln((12,4),(25,4),w=2.2,col=q,tp=0)
        else: p.bl((-8,-9),(6,-12),(14,-24),(22,-24),(20,-11),(42,-8),(52,-3),(48,3),(38,8),(16,12),(-8,9),w=3,col=q);p.ln((24,-2),(46,-1),w=2,col=q,tp=0);p.ln((22,5),(40,4),w=2,col=q,tp=0)
def limb(p,S,e,u,w,col,lw=4,cap=1):
    S,e,u=(np.array(v,float) for v in(S,e,u));q=.32;a=e+(S-e)*q;b=e+(u-e)*q
    Q=[S+(a-S)*i/9 for i in range(9)]+[(1-v)**2*a+2*v*(1-v)*e+v*v*b for v in np.linspace(0,1,9)]+[b+(u-b)*i/9 for i in range(1,10)]
    Q=np.array(Q);g=np.gradient(Q,axis=0);g/=np.hypot(*g.T)[:,None]+1e-6;N=np.c_[-g[:,1],g[:,0]];n=len(Q);v=np.linspace(0,1,n);W=np.interp(v,[0,.5,1],w)/2
    A=Q+N*W[:,None];B=Q-N*W[:,None];th=math.atan2(-N[0][1],-N[0][0]);r=W[0]
    C=[(S[0]+r*cos(th-i*pi/8),S[1]+r*sin(th-i*pi/8)) for i in range(1,8)] if cap else []
    t0=math.atan2(-g[0][1],-g[0][0])
    if cap and (cos(th-pi/2)*cos(t0)+sin(th-pi/2)*sin(t0))<0: C=[(S[0]+r*cos(th+i*pi/8),S[1]+r*sin(th+i*pi/8)) for i in range(1,8)]
    p.s(list(map(tuple,B[::-1]))+C+list(map(tuple,A)),0,col,BK,smooth=False,rim=1)
    g0=g.mean(0);o=[(-(sg*(N[:,0].mean()*.75+N[:,1].mean()*.5))) for sg in(1,-1)]
    for Z,li in((A,o[0]),(B,o[1])): p.s(list(map(tuple,Z)),lw*(1.0+.42*max(-1,min(1,li))),col,smooth=False,tp=0)
def jhumka(p,x,y,k,col):
    with p.at(x,y,k): p.el(0,0,6,w=3.4,col=col);p.bl((-16,34),(-13,18),(0,10),(13,18),(16,34),w=3.4,col=col);p.ln((-16,30),(16,30),w=2.4,col=col,tp=0);[p.dot(-15+i*7.5,40,4,col=col) for i in range(5)]
def head(p,x,y,f=.6,m='smile',br=None,hair='man',t=0,k=1,r=0,look=0,shut=0,shades=0,skin=ORG_,cloth=MAG):
    lw=p.lw;p.lw=lw*min(1,1.7/max(k,.1)) if k>1.7 else lw
    with p.at(x,y,k*1.36,r): (_side if f>=.5 else _front)(p,f,m,br,hair,t,look,shut or (t%3.1)>2.98,shades,skin,cloth)
    p.lw=lw
def _side(p,f,m,br,hair,t,look,shut,shades,sk,cl):
    fem=hair in('woman','kaaki');j={'grin':5,'open':12,'yell':16,'cry':16,'o':7,'grit':3}.get(m,0);b=2*sin(t*5)
    if hair=='woman': _bun(p,-52,-14,27,cl);
    if hair=='kaaki': _bun(p,-52,-12,21,cl)
    F=[(6,-53),(28,-49),(41,-36),(45,-20),(43,-9),(48,1),(57,11),(56,16),(47,19),(48,23),(53,28),(49,33)]
    if j: F+=[(47-j*.2,33+j*.5)]
    F+=[(51-j*.35,36+j),(48-j*.3,42+j),(43-j*.3,46+j),(45-j*.4,54+j),(37-j*.4,62+j),(24-j*.2,62+j*.8),(2,50+j*.3),(-15,30),(-28,18),(-46,0),(-46,-28),(-24,-48)]
    p.s(F,3.6,sk,BK,True,True)
    # mouth
    if m in('grin','open','yell','cry','grit','o'):
        c=26 if m!='o' else 38;p.s([(50,32),(c,28 if m in('grin','open','grit') else 33+j*.3),(c+4,36+j*.6),(49-j*.35,37+j)],2,sk,BK,True,True);p.pg((49,33),(c+4,31),(c+6,36),(48,38),fill=WHT,w=0) if m!='o' else None
        if fem: p.cv((c+2,28),(40,29),(53,29),w=3,col=MAG);p.cv((c+4,37+j*.6),(40,40+j),(51-j*.35,37+j),w=3.4,col=MAG)
    else:
        E={'smile':((51,33),(38,36),(27,28)),'flat':((51,33),(40,34),(31,34)),'sad':((51,33),(39,33),(29,41)),'worry':((51,33),(42,36),(36,31),(28,37))}[m];p.cv(*E,w=3.2,col=MAG if fem else sk)
        if fem: p.bl((44,31),(49,25),(55,28),(51,33),(53,38),(47,42),(42,36),fill=MAG,w=0)
    # eye
    if shades: p.bl((16,-19),(44,-20),(46,-6),(38,6),(24,5),(16,-6),fill=K,w=2,col=cl);p.ln((18,-15),(-16,-12),w=3.4,col=cl,tp=0)
    elif hair=='kaaki': p.el(32,-7,14,w=2.6,col=cl);p.ln((18,-9),(-14,-8),w=2.6,col=cl,tp=0);p.dot(34,-6,4,6,col=sk) if not shut else p.ln((26,-5),(38,-5),w=2.6,col=sk,tp=0)
    elif shut or (m in('yell','cry') and br=='sad'): p.cv((22,-8),(30,-2),(39,-6),w=3.2,col=sk)
    else: p.cv((20,-4),(29,-13),(41,-11),w=3.2,col=sk);p.dot(34+look*2,-6,4.4,6.8,col=sk);p.cv((23,-1),(31,2),(39,-1),w=1.8,col=sk)
    y={'up':-31,None:-25,'ang':-23,'sad':-27}[br]
    if not shades: p.cv(*(((19,y-5),(30,y-1),(43,y+8)) if br=='ang' else ((19,y+7),(30,y),(43,y-4)) if br=='sad' else ((18,y+4),(29,y-3),(42,y+3))),w=3.6,col=sk)
    p.cv((-10,-8),(-20,-8),(-19,6),(-10,12),w=2.8,col=sk) if hair not in('woman','dada') else None
    # hair
    if fem:
        p.s([(33,-46),(12,-34),(-8,-20),(-16,0),(-28,20),(-46,16),(-56,-10),(-50,-38),(-28,-58),(2,-63),(26,-56)],4,cl,BK,True,True);p.cv((28,-48),(-4,-44),(-34,-24),(-46,0),w=3,col=cl);p.cv((8,-34),(-16,-26),(-36,-4),w=2.4,col=cl)
        if hair=='woman': p.cv((30,-46),(12,-30),(2,-6),(10,18),(0,40),(6,56+b),w=3.6,col=cl);jhumka(p,-13,10,.62,sk)
        else: jhumka(p,-13,12,.4,sk)
    elif hair in('man','kid'): p.s([(36,-42),(14,-36),(-8,-32),(-12,-10),(-26,8),(-44,4),(-54,-22),(-44,-50),(-14,-66),(22,-68),(48,-62+b),(46,-50)],4,cl,BK,True,True);p.cv((40,-56),(8,-54),(-30,-36),(-42,-12),w=2.8,col=cl);p.cv((22,-46),(-8,-44),(-26,-22),w=2.2,col=cl)
    elif hair in('boss','police'): p.cv((-14,-10),(-28,-14),(-44,-4),(-40,14),w=4.5,col=cl);p.bl((34,21),(46,18),(58,22),(50,28),(38,29),(26,33),fill=K,w=0,col=cl)
    if hair=='dada': _beard(p,1,cl)
    if hair=='dada': _turban(p,1,cl)
    if hair=='police': p.bl((-52,-26),(-60,-58),(-20,-80),(34,-76),(52,-52),(46,-34),(0,-32),w=3.6,col=cl);p.bl((36,-36),(56,-38),(78,-26),(50,-26),fill=K,w=1,col=cl);p.cv((-52,-38),(0,-44),(48,-44),w=2.6,col=cl);p.dot(26,-60,6,col=sk)
def _bun(p,x,y,r,cl): p.el(x,y,r,r*1.06,w=3.8,col=cl);p.arc(x+2,y+2,r*.62,-2.6,1.6,2.8,col=cl);p.arc(x+4,y+3,r*.28,-1,3.4,2.4,col=cl)
def _beard(p,s,cl):
    if s: p.bl((-16,14),(4,26),(30,24),(44,22),(56,25),(46,32),(50,46),(48,80),(34,108),(14,92),(-6,54),w=3.6,col=cl);p.cv((30,34),(36,60),(32,92),w=2.4,col=cl);p.cv((14,36),(20,58),(22,80),w=2.4,col=cl)
    else: p.bl((-42,12),(-24,24),(0,20),(24,24),(42,12),(38,56),(18,96),(0,108),(-18,96),(-38,56),w=3.6,col=cl);p.cv((-20,27),(0,20),(20,27),w=3.4,col=cl);[p.cv((o,42),(o*.9,64),(o*.4,92),w=2.4,col=cl) for o in(-20,0,20)];p.cv((-11,33),(0,38),(11,33),w=2.6,col=ORG_ if cl==MAG else MAG)
def _turban(p,s,cl):
    o=4 if s else 0;p.bl((-50+o,-18),(-60+o,-52),(-34,-82),(10,-88),(48,-70),(56,-40),(46,-26),(0,-34),w=4,col=cl);p.cv((-54,-34),(-10,-52),(48,-68),w=3,col=cl);p.cv((-36,-76),(8,-58),(54,-42),w=3,col=cl);p.cv((-56,-54),(-20,-68),(14,-86),w=2.6,col=cl)
def _front(p,f,m,br,hair,t,look,shut,shades,sk,cl):
    fem=hair in('woman','kaaki');b=2*sin(t*5);o=f*16
    if fem: _bun(p,-22,-62,24 if hair=='woman' else 19,cl)
    j={'grin':2,'open':4,'yell':8,'cry':8}.get(m,0)
    p.s([(0,-56),(32,-46),(45,-16),(42,16),(26,46+j),(0,60+j),(-26,46+j),(-42,16),(-45,-16),(-32,-46)],3.6,sk,BK,True,True)
    if hair not in('dada',): [p.arc(s*46,2,8,-pi/2 if s>0 else pi/2,pi/2 if s>0 else 1.5*pi,2.6,11,col=sk) for s in(-1,1)] if not fem else None
    E=(o-17,o+17)
    if shades: [p.bl((e-15,-14),(e+15,-14),(e+13,3),(e,9),(e-13,3),fill=K,w=1.5,col=cl) for e in E];p.ln((-45,-10),(45,-10),w=3.4,col=cl,tp=0)
    else:
        for i,e in enumerate(E):
            s=-1 if i==0 else 1
            if hair=='kaaki': p.el(e,-5,14,w=2.6,col=cl)
            if shut or (m in('yell','cry') and br=='sad'): p.cv((e-10,-7),(e,-2),(e+10,-7),w=3.2,col=sk)
            else: p.cv((e-11,-4),(e,-13),(e+11,-4),w=3,col=sk);p.dot(e+look*2,-5,4.4,6.6,col=sk)
            y={'up':-31,None:-25,'ang':-22,'sad':-27}[br];p.cv(*(((e+s*13,y-6),(e,y-1),(e-s*10,y+6)) if br=='ang' else ((e+s*13,y+6),(e,y),(e-s*10,y-5)) if br=='sad' else ((e-12,y+3),(e,y-3),(e+12,y+3))),w=3.4,col=sk)
        if hair=='kaaki': p.ln((E[0]+14,-6),(E[1]-14,-6),w=2.4,col=cl,tp=0)
    p.cv((o+1,2),(o+7,16),(o-3,18),w=2.4,col=sk)
    q=MAG if fem else sk;x,y=o,34
    if hair!='dada':
        if m=='smile': p.cv((x-17,y-4),(x-6,y+4),(x+7,y+4),(x+18,y-5),w=4,col=q)
        elif m in('grin','grit'): p.bl((x-19,y-6),(x,y-3),(x+19,y-7),(x+11,y+9),(x,y+12),(x-11,y+8),fill=WHT,w=2.8,col=q);p.cv((x-16,y),(x,y+4),(x+16,y-1),w=1.6,col=I.NOIR)
        elif m in('open','yell','cry'): z=1.35 if m!='open' else 1;p.bl((x-17,y-7),(x,y-5),(x+17,y-8),(x+11,y+9*z),(x,y+14*z),(x-11,y+8*z),w=3.2,col=q);p.pg((x-12,y-4),(x+12,y-4),(x+9,y+1),(x-9,y+1),fill=WHT,w=0)
        elif m=='o': p.el(x+1,y+3,7,9,w=3.4,col=q)
        elif m=='sad': p.cv((x-16,y+7),(x,y-2),(x+16,y+7),w=3.6,col=q)
        elif m=='flat': p.cv((x-14,y+2),(x,y),(x+15,y+3),w=3.6,col=q)
        elif m=='worry': p.cv((x-17,y+5),(x-8,y-2),(x+1,y+5),(x+9,y-2),(x+18,y+4),w=3.4,col=q)
    if fem:
        for s in(-1,1): p.s([(4,-60),(s*30,-54),(s*51,-24),(s*52,12),(s*43,14),(s*38,-12),(s*20,-34),(4,-44)],3.8,cl,BK,True,True);p.cv((4,-52),(s*26,-44),(s*45,-12),w=2.4,col=cl)
        p.dot(o*.6,-24,3.8,col=MAG);[jhumka(p,s*46,20,.56 if hair=='woman' else .4,sk) for s in(-1,1)]
        if hair=='woman': p.cv((-45,-10),(-60,16),(-48,42),(-60,74+b),w=3.6,col=cl)
    elif hair in('man','kid'): p.s([(-46,-8),(-52,-38),(-34,-66),(4,-74),(38,-66+b),(52,-38),(46,-8),(38,-28),(16,-36),(-14,-32),(-36,-28)],3.8,cl,BK,True,True);p.cv((-40,-34),(-14,-58),(26,-60),w=2.6,col=cl);p.cv((-14,-38),(12,-52),(40,-46),w=2.4,col=cl)
    elif hair in('boss','police'): [p.cv((s*44,-22),(s*54,-6),(s*46,10),w=4,col=cl) for s in(-1,1)];p.bl((o-24,28),(o-8,20),(o,22),(o+8,20),(o+24,28),(o+4,27),(o-4,27),fill=K,w=1,col=cl)
    if hair=='dada': _beard(p,0,cl);_turban(p,0,cl)
    if hair=='police': p.bl((-48,-26),(-56,-56),(-20,-80),(30,-78),(56,-54),(48,-26),(0,-34),w=3.6,col=cl);p.bl((-34,-34),(0,-40),(34,-34),(24,-22),(-24,-22),fill=K,w=1,col=cl);p.dot(0,-58,6,col=sk)
def fig(p,x,gy=900,k=1,d=1,t=0,f=.6,L=None,R=None,bL=None,bR=None,hL='o',hR='o',aL=None,aR=None,feet=None,hip=288,hx=0,lean=0,m='smile',br=None,hair='man',tie=0,over=0,nod=0,wk=None,shades=0,shut=0,legs=1,look=0,kn=None,dress=0,arms=1,neck=0,swap=0,sweep=0):
    side=f>=.5;fem=hair in('woman','kaaki');sk,cl=(ORG_,MAG) if fem or hair=='dada' else (MAG,ORG_)
    if swap: sk,cl=cl,sk
    old=p.ink;p.ink=sk;br_=2.2*sin(t*2.6);bob=0
    if wk is not None: feet=walk(wk,64 if fem else 78);bob=7*abs(sin(2*pi*wk));a=sin(2*pi*wk+pi/2);L=L or (-10+95*a,195-18*abs(a));R=R or (10-95*a,195-18*abs(a))
    H=(hx,-hip-bob);S=(H[0]+190*sin(lean),H[1]-190*cos(lean)-br_);nd=lean*.5+nod;N=(S[0]+77*sin(nd),S[1]-77*cos(nd))
    L=L or ((-44,206) if not side else (-16,208));R=R or ((44,206) if not side else (24,206));ft=feet or ([(-40,0),(42,0)] if not side else [(-18,0),(20,0)])
    P={};ax=np.array([H[0]-S[0],H[1]-S[1]]);ln_=np.hypot(*ax);ax/=ln_;nv=np.array([-ax[1],ax[0]])*(1 if ax[1]<0 else -1)
    nv=np.array([ax[1],-ax[0]]);T=lambda u,v:(S[0]+ax[0]*ln_*u+nv[0]*v,S[1]+ax[1]*ln_*u+nv[1]*v)
    sw_=(0 if side else (42 if fem else 52))
    W3=(26,19,14) if fem else (34,26,18)
    with p.at(x,gy,k,0,d):
        def arm(h,b,kd,a,i):
            s0=T(.09,(-sw_ if i==0 else sw_)+(0 if not side else (4 if i==0 else -4)));dn=h[1]>abs(h[0])*.7;h=(h[0]+(0 if side or h[1]<150 or abs(h[0])>70 else (-30 if i==0 else 30)),h[1]);u=(S[0]+h[0],S[1]+h[1])
            b=b if b is not None else ((1 if side else (1 if i==0 else -1)) if dn else (1 if h[0]>=0 else -1))
            e=ik(s0,u,AL,AL,b);q=math.atan2(u[1]-e[1],u[0]-e[0]);w_=(u[0]-10*cos(q),u[1]-10*sin(q));limb(p,s0,e,w_,W3,sk)
            m1=lambda v:(s0[0]+(e[0]-s0[0])*v,s0[1]+(e[1]-s0[1])*v);v=.5 if fem else .62;limb(p,s0,m1(v*.5),m1(v),(W3[0]+5,W3[0]+3,W3[1]+8),cl);qa=math.atan2(e[1]-s0[1],e[0]-s0[0]);z=m1(v);o=(W3[1]+7)/2
            p.ln((z[0]-o*sin(qa),z[1]+o*cos(qa)),(z[0]+o*sin(qa),z[1]-o*cos(qa)),w=5 if fem else 3.6,col=cl,tp=0)
            hand(p,*u,a if a is not None else q,kd,1 if fem else 1.1,sk)
            if fem:
                for g in range(3): c=(u[0]-(20+9*g)*cos(q),u[1]-(20+9*g)*sin(q));p.el(c[0],c[1],4,11+g*.8,w=2.6,col=sk,r=q)
            return (x+d*k*u[0],gy+k*u[1])
        def leg(i):
            fx,fy=ft[i];b=(kn[i] if kn else (-1 if side or wk is not None else (1 if i==0 else -1)));F=(fx,fy-10);h0=(H[0]+(0 if side else (-18 if i==0 else 18)),H[1]+4);D=math.hypot(F[0]-h0[0],F[1]-h0[1]);z=min(LL,D/2+(1.2 if not kn and wk is None and hip>270 and abs(hx)<60 else 99));q=ik(h0,F,z,z,b);limb(p,h0,q,F,(48,36,27),cl,cap=0)
        def shoe(i):
            fx,fy=ft[i];g=-1 if (i==0 and not side and wk is None) else 1;c=sk;p.bl((fx-13*g,fy-20),(fx+10*g,fy-20),(fx+30*g,fy-9),(fx+(40 if not fem else 34)*g,fy-1),(fx+10*g,fy+2),(fx-15*g,fy+1),w=3.2,col=c)
        # things behind
        if fem and not neck: # pallu falling behind the shoulder
            q=T(.05,34 if not side else -14);w=8*sin(t*3.3);sx=1 if not side else -1;y1=min(-90,H[1]+150)
            E=[(q[0]+sx*(30+i*20)+w*(1+i*.4),y1-(12*i)) for i in range(4)]
            c0=(q[0]+sx*46,(q[1]+y1)/2)
            p.s([q,(q[0]+sx*14,c0[1]-60),E[0],E[1],E[2],E[3],(q[0]+sx*62,c0[1]),(q[0]+sx*22,q[1]+30)],3.6,cl,BK,True,True);[p.cv(q,(q[0]+sx*(18+i*13),c0[1]-10),E[i+1],w=3,col=cl) for i in range(2)]
        if arms and side and not over: P['L']=arm(L,bL,hL,aL,0)
        if legs:
            if fem:
                [shoe(i) for i in(0,1)];xs=[a for a,b in ft];ys=max(b for a,b in ft);l_,r_=min(xs)-34,max(xs)+(34 if not side else 44);hl,hr=T(.86,-34 if not side else -30),T(.86,34 if not side else 25);bl,brr=(H[0]-50,H[1]+26),(H[0]+50,H[1]+26)
                if side: bl,brr=(H[0]-46,H[1]+24),(H[0]+36,H[1]+24)
                hm=ys-13;ky=(H[1]+hm)/2;l_+=sweep*-60;r_+=sweep*60
                kx=max(0,max(xs)-H[0])*.35
                p.s([hl,bl,(mx(bl[0],l_,.5)-2,ky),(l_,hm),((l_+r_)/2,hm+7),(r_,hm),(mx(brr[0],r_,.5)+kx,ky),brr,hr],4,cl,BK,True,True)
                tk=T(.87,22 if not side else 16) # pleats fan out from the waist tuck
                for i,(u,z) in enumerate(((.10,3.8),(.30,5.2),(.52,4.4),(.74,5))): e=(mx(l_,r_,u),hm-6-rn_(i)*26);p.cv(tk,(mx(tk[0],e[0],.42)-(1-u)*26,mx(tk[1],e[1],.34)),e,w=z,col=cl)
                p.cv(tk,(tk[0]+8,ky),(mx(l_,r_,.88),hm-12),w=4.6,col=sk);p.cv(hl,((hl[0]+hr[0])/2,hl[1]+9),hr,w=4.6,col=cl)
                p.cv((l_+4,hm-9),((l_+r_)/2,hm-2),(r_-4,hm-9),w=2.4,col=sk)
            else: leg(0);shoe(0);leg(1);shoe(1)
        # neck, torso
        n0=(N[0]-12*sin(nd),N[1]+40*cos(nd));p.pg((n0[0]-13,n0[1]),(n0[0]+13,n0[1]),T(.05,20),T(.05,-20),w=3,col=sk)
        if fem:
            if side: O=[T(0,-14),T(.08,-24),T(.3,-26),T(.62,-17),T(.9,-30),T(.9,25),T(.62,19),T(.38,29),T(.24,30),T(.08,18),T(0,12)];Bl=[T(0,-14),T(.08,-24),T(.3,-26),T(.52,-20),T(.52,22),T(.38,30),T(.24,31),T(.08,18),T(.03,8)]
            else: O=[T(0,-20),T(.06,-46),T(.3,-36),T(.62,-29),T(.92,-42),T(.92,42),T(.62,29),T(.3,36),T(.06,46),T(0,20)];Bl=[T(0,-22),T(.05,-46),T(.3,-38),T(.52,-33),T(.55,0),T(.52,33),T(.3,38),T(.05,46),T(0,22),T(.16,12),T(.16,-12)]
            p.s(O,3.4,sk,BK,True,True);p.s(Bl,3.8,cl,BK,True,True)
            a0,a1=(T(.03,30),T(.88,-36)) if not side else (T(.03,2),T(.88,18));wd=17
            p.s([T(.0,14 if not side else -8),T(.42,-12 if not side else 12),T(.86,-40 if not side else 6),T(.93,-14 if not side else 25),T(.5,18 if not side else 27),T(.06,44 if not side else 12)],3.6,cl,BK,True,True);p.cv(T(.05,30 if not side else 2),T(.46,4 if not side else 19),T(.88,-27 if not side else 16),w=3,col=cl)
            if legs: p.cv(T(.88,-40 if not side else -30),T(.93,0),T(.88,40 if not side else 25),w=4.6,col=cl)
        else:
            e_=1.0 if hair!='dada' else 1.42
            if side: O=[T(0,-14),T(.08,-28),T(.35,-31),T(.7,-25),T(e_,-30),T(e_,27),T(.7,26),T(.35,32),T(.1,22),T(0,12)]
            else: O=[T(0,-22),T(.06,-54),T(.3,-46),T(.7,-41),T(e_,-44),T(e_,44),T(.7,41),T(.3,46),T(.06,54),T(0,22)]
            p.s(O,4,cl,BK,True,True);p.cv(T(.01,-18 if not side else -10),T(.13,2 if not side else 14),T(.01,20 if not side else 12),w=3.6,col=sk)
            if not tie: [p.dot(*T(.24+.17*i,2 if not side else 24),3,col=sk) for i in range(4)]
            if side: p.cv(T(.45,-24),T(.72,-14),T(.95,-20),w=2.6,col=cl)
        if tie and not fem: v=0 if not side else 19;p.pg(T(.07,v-7),T(.07,v+7),T(.13,v+5),T(.5,v+10),T(.6,v),T(.5,v-10),T(.13,v-5),fill=K,w=2,col=sk)
        if arms and not side and not over: P['L']=arm(L,bL,hL,aL,0)
        if arms and not over: P['R']=arm(R,bR,hR,aR,1)
        head(p,N[0],N[1]+1.5*sin(t*3.1),f,m,br,hair,t,1/1.36,nd,look,shut,shades,sk,cl)
        if arms and over: P['L']=arm(L,bL,hL,aL,0);P['R']=arm(R,bR,hR,aR,1)
    p.ink=old;P['H']=(x+d*k*N[0],gy+k*N[1]);P['S']=(x+d*k*S[0],gy+k*S[1]);return P
rn_=lambda i:abs(sin(i*7.7+.3)*91.7)%1
# ---- the poster girl, traced from the user's cover, hips move on the beat
_H=None;SIL=[(541,362),(560,312),(620,287),(700,302),(740,347),(790,352),(806,400),(798,448),(770,462),(738,466),(782,540),(815,600),(850,720),(888,850),(900,940),(900,1180),(398,1165),(440,1040),(408,1000),(412,900),(462,750),(524,640),(486,640),(482,600),(516,540),(499,480),(502,410)]
def hero(p,x,top,k,s,al=1,flip=1):
    """x = centre, top = head top, s = sway -1..1"""
    global _H
    if _H is None: _H=[(c,[np.array(q) for q in P]) for c,P in json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','assets','hero.json')))]
    def w(q): q=np.asarray(q,float);y=q[:,1];g=np.exp(-((y-900)/190)**2);u=np.exp(-((y-560)/130)**2);h=np.exp(-((y-370)/110)**2);return np.c_[q[:,0]+s*(46*g-20*u-6*h),y+s*(q[:,0]-650)*(.10*np.exp(-((y-880)/170)**2)-.05*u)]
    c=p.c;c.save();c.translate(x,top);c.scale(k*flip,k);c.translate(-650,-285)
    def path(q): c.move_to(*q[0]);[c.line_to(*a) for a in q[1:]];c.close_path()
    Q=[]
    for i in range(len(SIL)):
        a,b=np.array(SIL[i],float),np.array(SIL[(i+1)%len(SIL)],float);Q+=[a+(b-a)*j/8 for j in range(8)]
    c.new_path();path(w(Q));c.set_source_rgb(0,0,0);c.fill()
    for z,P in _H: c.new_path();[path(w(q)) for q in P];c.set_fill_rule(1);c.set_source_rgba(*(MAG if z=='M' else ORG_),al);c.fill();c.set_fill_rule(0)
    c.restore()
def wall(p,G,BP=.75,al=1,x0=210,x1=1710,rows=11,gap=0):
    """stacked OHH LAKK, light runs down on the beat"""
    y=30;ph=G/BP
    for i in range(rows):
        h=118*.935**i;b=(max(.13,1-.10*max(0,i-1)))*al*(.78+.22*max(0,1-abs(((ph*2.5-i)%rows)))) if al<=1 else 1
        for S,c,xx,an in(('OHH',ORG_,x0,0),('LAKK',MAG,x1,1)):
            W=(3.7 if S=='OHH' else 4.6)*h*1.0;p.tx(S,xx+W/2 if not an else xx-W/2,y+h/2,h/.78,c,0,halo=0,al=b*1.0,fit=9)
        y+=h+13

NOIR=I.NOIR

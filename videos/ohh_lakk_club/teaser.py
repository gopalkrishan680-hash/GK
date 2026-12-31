from props import *
import props
SIZE=(1080,1920);DUR=18.07;BP=.75
PNK=(.94,.45,.62);ORG=(.95,.62,.28);PUR=(.62,.48,.72);WD=(.80,.70,.58);GRY=(.80,.81,.80);NIT=(.15,.13,.27);DGR=(.2,.45,.25);BRN=(.45,.33,.26);SK=(.96,.82,.68)
DISCO=[PNK,GLD,BLU,GRN,ORG,PUR]
def S(t0):
    def d(f): props.SH.append((t0,lambda p,t,T:f(p,t,T,t0+t-.057),()));return f
    return d
sw=lambda G,ph=0:sin(pi*G/BP+ph)                 # left on one beat, right on the next
hit=lambda G:max(0,1-((G%BP)/BP)*2.2)            # 1 on the beat, falls off
def rn(i,s=7.7): return abs(sin(i*s+.3)*91.7)%1
def T_(p,s,x,y,z,t,t0=0,col=RED,r=-.03,h=1): p.tx(s,x,y,z*pop(t,t0,.22),col,r,halo=h) if t>t0 else None
def LAKK(p,G,x,y,z,s='LAKK!',col=RED,r=-.05):
    if p.dark: k=int(G/BP*2);col=tuple(v*.62+.38 for v in HUE[k%6]);c=p.c;c.set_operator(cairo.OPERATOR_ADD);w=len(s)*z*.42;c.save();c.translate(x,y);c.scale(w,z*1.1);glow(c,0,0,1,HUE[k%6],.55);c.restore();c.set_operator(cairo.OPERATOR_OVER)
    q=((G-.33)%.375);p.tx(s,x,y,z*(1+.18*math.exp(-q*11)),col,r+.03*sw(G))
def girl(p,x,gy=900,k=1,G=0,col=PNK,am=1,d=1,dance=1,**q):
    """heroine; hips swing on the beat while the head stays"""
    s=sw(G)*am*dance;hx=34*s;ln=-.13*s;q.setdefault('t',G)
    if dance: q.setdefault('L',(-120+30*s,-120-50*s));q.setdefault('R',(120+30*s,-120+50*s))
    P=fig(p,x,gy,k,d=d,hair='woman',hx=hx,lean=ln,**q);hp=q.get('hip',288)
    with p.at(x,gy,k,0,d):
        Sx,Sy=hx+200*sin(ln),-hp-200*cos(ln);p.pg((Sx-13,Sy+6),(Sx+15,Sy+6),(hx+31,-hp-30),(hx+68+14*s,-hp+130),(hx-66+14*s,-hp+130),(hx-28,-hp-30),fill=col)
    return P
def guy(p,x,gy=900,k=1,G=0,am=0,d=1,**q):
    s=sw(G)*am;q.setdefault('t',G);q.setdefault('tie',1);return fig(p,x,gy,k,d=d,hx=30*s,lean=-.12*s,**q)
def phones(p,P,k=1,col=RED):
    x,y=P['H']
    with p.at(x,y,k): p.arc(0,-6,86,pi*1.02,pi*1.98,9);[p.pg((s*70,-26),(s*98,-26),(s*98,34),(s*70,34),fill=col) for s in(-1,1)]
def kaaki(p,x,gy=900,k=1,G=0,am=0,d=1,col=PUR,**q):
    s=sw(G)*am;q.setdefault('t',G);P=fig(p,x,gy,k,d=d,hx=26*s,lean=-.1*s,hair='none',**q);X,Y=P['H']
    dk=p.dark;p.dark=0
    with p.at(X,Y,k,0,d): f=q.get('f',.6);o=f*34;p.el(-74,-30,34,fill=GRY);p.cv((-76,0),(-50,-52),(0,-76),(50,-56),w=11,col=GRY);p.el(o-18,-10,22,fill=WHT,w=3.4);p.el(o+28,-10,22,fill=WHT,w=3.4);p.dot(o-14,-9,6,8);p.dot(o+30,-9,6,8);p.ln((o+2,-10),(o+8,-10),w=3)
    p.dark=dk
    with p.at(x,gy,k,0,d): h=26*s;p.pg((h*.2-14,-480),(h*.2+20,-480),(h+44,-310),(h+92,-30),(h-88,-30),(h-40,-310),fill=col);p.cv((h*.2-20,-470),(h+10,-380),(h+50,-300),w=9,col=GLD);p.ln((h-84,-52),(h+88,-52),w=6,col=GLD)
    return P
def dada(p,x,gy=900,k=1,G=0,am=0,d=1,**q):
    s=sw(G)*am;q.setdefault('t',G);P=fig(p,x,gy,k,d=d,hx=28*s,lean=-.11*s,hair='none',**q);X,Y=P['H']
    dk=p.dark;p.dark=0
    with p.at(X,Y,k,0,d): o=q.get('f',.5)*36;p.bl((o-40,30),(o,20),(o+40,28),(o+30,90),(o+4,130),(o-26,92),fill=WHT);p.bl((-82,-20),(-88,-64),(-40,-108),(24,-112),(72,-86),(82,-26),(0,-46),fill=WHT);p.cv((-82,-46),(0,-70),(66,-92),w=3);p.cv((-50,-100),(10,-78),(82,-48),w=3)
    p.dark=dk;return P
def spk(p,x,y,k,G,col=(.28,.27,.32)):
    h=hit(G)
    with p.at(x,y,k*(1+.02*h)): p.pg((-120,0),(-120,-430),(120,-430),(120,0),fill=col,w=6);p.el(0,-330,54+5*h,fill=GRY);p.el(0,-330,20,fill=K);p.el(0,-140,92+9*h,fill=GRY,w=5);p.el(0,-140,60+9*h,fill=WHT);p.el(0,-140,28,fill=K)
def waves(p,x,y,t,d=1,n=3,r=150): 
    for i in range(n): u=(t*1.33+i/n)%1;p.arc(x,y,r+190*u,-.5 if d>0 else pi-.5,.5 if d>0 else pi+.5,7*(1-u)+1.5)
def ball(p,x,y,r,t):
    p.ln((x,-1500),(x,y-r),w=4);p.el(x,y,r,fill=BLU,w=5);[p.cv(*[(x+r*cos(a)*sin(q),y+r*sin(a)) for a in[-1.5+j*.5 for j in range(7)]],w=2.6) for q in(-1.0,-.45,.1,.6,1.1)];[p.cv((x-r*cos(b),y+r*sin(b)),(x,y+r*sin(b)+8),(x+r*cos(b),y+r*sin(b)),w=2.6) for b in(-.8,-.3,.2,.7)]
    [mk(p,x+r*.9*cos(a+t),y+r*.9*sin(a+t),r*.3,a+t,2,.3,30,4) for a in(0,1.6,3.1,4.7)]
def bg(p,c,a=1):
    if p.dark: return
    p.c.set_source_rgba(*c,a);p.c.rectangle(-3000,-3000,8000,8000);p.c.fill()
def rays(p,G,x=960,y=560,al=.38):
    c=p.c;n=12;k=int(G/BP)
    for i in range(n): a=i*2*pi/n+.12*G;c.set_source_rgba(*DISCO[(i+k)%6],al);c.new_path();c.move_to(x,y);c.line_to(x+1900*cos(a),y+1900*sin(a));c.line_to(x+1900*cos(a+pi/n),y+1900*sin(a+pi/n));c.close_path();c.fill()
def floor(p,G,y=900):
    k=int(G/BP)
    for r in range(2):
        for i in range(9): X=lambda u,yy:960+(u-4.5)*(200+ (yy-y)*.45);a,b=y+r*80,y+80+r*80;p.pg((X(i,a),a),(X(i+1,a),a),(X(i+1,b),b),(X(i,b),b),fill=DISCO[(i*2+r*3+k)%6],w=3.4)
def conf(p,t,n=46):
    for i in range(n): u=(t*.4+rn(i))%1;a=t*5+i;x=rn(i,5.1)*1920+30*sin(t*3+i);y=-30+1130*u;p.pg((x-11*cos(a),y-7),(x+11*cos(a),y-7),(x+11*cos(a),y+7),(x-11*cos(a),y+7),fill=DISCO[i%6],w=2)
def mus(p,x,y,k=1):
    from ink import LT
    with p.at(x,y,k,.1): p.dot(0,0,15,11,col=LT if p.dark else K,r=-.3);p.ln((13,-2),(13,-62),w=5);p.cv((13,-62),(30,-50),(34,-32),w=5)
def musy(p,x,y,t,n=4,sp=150):
    for i in range(n):
        u=(t*.6+i/n)%1;k=min(1,u*6)*min(1,(1-u)*5)
        if k>.05: mus(p,x+(rn(i)-.5)*sp+24*sin(t*4+i),y-220*u,k)
def heel(p,x,y,k,r=0,col=RED,brk=0):
    with p.at(x,y,k,r):
        p.bl((-120,-150),(-100,-60),(-10,-24),(80,-14),(150,-10),(160,4),(100,8),(30,6),(-50,-20),(-110,-60),(-140,-120),fill=col,w=5);p.bl((60,-14),(90,-40),(140,-26),(156,0),(100,6),fill=col)
        if not brk: p.pg((-138,-120),(-112,-70),(-122,10),(-134,10),fill=K)
def sig(p,x,y,s,w,f,z=90,r=0,h=70):
    with p.at(x,y,1,r): p.pg((-w/2,-h),(w/2,-h),(w/2,h),(-w/2,h),fill=f,w=6);p.tx(s,0,0,z,WHT if f in(RED,K) else K,halo=0)
def buf(p,x,y,k,G,t):
    s=sw(G);B=(.32,.30,.33)
    with p.at(x,y,k,.05*s):
        [p.pg((lx-20,-170),(lx+20,-170),(lx+14+14*s*(-1)**i,0),(lx-16+14*s*(-1)**i,0),fill=B) for i,lx in enumerate((-160,-90,90,160))]
        p.bl((-220,-190),(-215,-330),(-60,-370),(120,-360),(210,-310),(210,-170),(60,-130),(-140,-130),fill=B);p.cv((-216,-300),(-270,-240-50*s),(-300,-300-60*s),w=7)
        p.bl((160,-330),(170,-440),(250,-480),(330,-440),(350,-340),(310,-280),(220,-280),fill=B);p.cv((190,-450),(120,-480),(130,-560),(200,-560),w=16);p.cv((310,-460),(380,-490),(370,-570),(300,-570),w=16)
        p.bl((210,-320),(260,-345),(320,-325),(320,-280),(260,-262),(212,-282),fill=GRY);p.dot(242,-306,6);p.dot(288,-306,6);p.cv((236,-284),(266,-276),(296,-286),w=3.4)
        for e in(222,292): p.bl((e-30,-418),(e+30,-418),(e+24,-382),(e,-374),(e-24,-382),fill=GLD)
        p.ln((250,-410),(264,-410),w=5);p.cv((172,-300),(200,-220),(290,-232),w=8,col=GLD);p.el(236,-214,20,fill=GLD)
# ================= club lights
import cairo,colorsys
from ink import LT,DK
HOOK=lambda T:1. if 24<=T<36 or 84<=T<96 or 108<=T<132 else .6 if 36<=T<48 or 3<=T<11 or 102<=T<108 else .35 if 96<=T<102 else 0
DARK=lambda T:3<=T<11 or 24<=T<47.7 or 84<=T<129
HUE=[(1,.15,.55),(.15,.65,1),(1,.55,.10),(.60,.25,1),(.15,.95,.55),(1,.85,.15)]
def glow(c,x,y,r,col,a):
    g=cairo.RadialGradient(x,y,0,x,y,r);g.add_color_stop_rgba(0,*col,a);g.add_color_stop_rgba(1,*col,0);c.set_source(g);c.rectangle(x-r,y-r,2*r,2*r);c.fill()
def beam(c,x,y,an,w,L,col,a):
    g=cairo.LinearGradient(x,y,x+L*sin(an),y+L*cos(an));g.add_color_stop_rgba(0,*col,a);g.add_color_stop_rgba(1,*col,0);c.set_source(g);c.new_path();c.move_to(x-10,y);c.line_to(x+L*sin(an-w),y+L*cos(an-w));c.line_to(x+L*sin(an+w),y+L*cos(an+w));c.line_to(x+10,y);c.close_path();c.fill()
PAS=[((1,.80,.88),(.99,.93,.78)),((.80,.88,1),(.95,.84,1)),((1,.88,.72),(1,.82,.90)),((.82,.96,.90),(.88,.88,1)),((.92,.84,1),(1,.88,.84))]
def bulbs(p,T,h,dark):
    c=p.c;k=int(T*(8 if h else 2.67))
    for j in range(25):
        x=j*80;y=14+12*abs(sin(j*pi/4));on=(j+k)%3==0 if h else (j+k)%2==0;col=HUE[(j+k//3)%6]
        if on: glow(c,x,y,46,col,.75)
        c.set_source_rgb(*(col if on else tuple(v*.45+.1 for v in col)));c.arc(x,y,9 if on else 7,0,2*pi);c.fill()
def back(p,T,i):
    c=p.c;h=HOOK(T);b=T/BP;W,H=p.W,p.H
    if not p.dark:
        A,B=PAS[i%5];g=cairo.LinearGradient(0,0,W*.6,H);g.add_color_stop_rgb(0,*A);g.add_color_stop_rgb(1,*B);c.set_source(g);c.paint()
        for j in range(5): beam(c,60+j*240,-30,.32*sin(T*.9+j*1.7),.10,2100,tuple(v*.5+.5 for v in HUE[(j+i)%6]),.55)
        for j in range(14): c.set_source_rgba(1,1,1,.16+.14*sin(T*2+j*2));c.arc(rn(j)*W,(rn(j,3.3)*H-T*14)%H,24+50*rn(j,9),0,2*pi);c.fill()
        bulbs(p,T,0,0);return
    g=cairo.LinearGradient(0,0,0,H);g.add_color_stop_rgb(0,.05,.03,.12);g.add_color_stop_rgb(.8,.13,.06,.25);g.add_color_stop_rgb(1,.20,.08,.32);c.set_source(g);c.paint();c.set_operator(cairo.OPERATOR_ADD)
    if h:
        # led wall: each cell blinks on its own, so the total light stays steady
        q=int(T*10);n=18;m_=31
        for a in range(n):
            lv=.35+.65*abs(sin(a*.9+int(b*4)*1.3))
            for r_ in range(m_):
                v=rn(a*41+r_*7+q*13,2.13);eq=(m_-r_)/m_<lv*.6
                if v>.80 or eq: c.set_source_rgba(*HUE[(a//4+r_//4+int(b))%6],(.55 if v>.80 else .22)*h);c.arc(30+a*60,70+r_*60,10 if v>.8 else 7,0,2*pi);c.fill()
        for j in range(3): x=W*(.2+.3*j);glow(c,x,H*.5,800,HUE[(int(b)+j*2)%6],.24*h*(.7+.3*hit(T)))
        for j in range(8): beam(c,60+j*137,-20,.42*sin(b*pi/2+j*(1.1 if j%2 else -1.4)),.055+.02*sin(T*5+j),2300,HUE[(j+int(b*2))%6],.62*h*(1 if (j+int(b*4))%4 else .25))
        for s_ in(-1,1): [beam(c,540+s_*570,1930,pi+s_*(-.35+.28*sin(b*pi/2+j*.8)) ,.035,2300,HUE[(j+int(b*2)+3)%6],.42*h) for j in range(2)]
        for j in range(34): # disco-ball spots
            a_=j*2.399+T*.8;R=(150+j*33);c.set_source_rgba(*HUE[j%6],.30*h);c.save();c.translate(540+R*.62*cos(a_),900+R*1.1*sin(a_));c.scale(17,9);c.arc(0,0,1,0,2*pi);c.restore();c.fill()
    c.set_operator(cairo.OPERATOR_OVER);bulbs(p,T,h,1)
def front(p,T,i):
    c=p.c;h=HOOK(T)
    if not p.dark or not h: return
    q=T*7
    for j in range(int(26*h)): # quick bling stars, kept to the sides and top so faces stay clear
        k=int(q+rn(j)*9);u=(q+rn(j)*9)%1;x=rn(j*17+k*5,1.7)*1080;y=rn(j*11+k*3,4.1)*1850
        if 170<x<910 and y>200: x=x%170 if j%2 else 1080-x%170
        z=(16+34*rn(j,5))*sin(pi*u);glow(c,x,y,z*1.9,HUE[(j+k)%6],.7);c.set_source_rgba(1,1,1,.95);c.new_path()
        for e in range(8): a_=e*pi/4;d=z if e%2==0 else z*.16;c.line_to(x+d*cos(a_),y+d*sin(a_))
        c.close_path();c.fill()
# ================= intro (instrumental)
@S(0)
def a(p,t,T,G):
    bg(p,NIT);[p.dot(rn(i)*1920,rn(i,3.3)*1150-760,2.5+2.5*0+2*rn(i,9),col=(1,.95,.75)) for i in range(36)];p.el(1290,60,80,fill=(1,.95,.75))
    for i,(x,w,h) in enumerate(((90,190,430),(330,170,560),(1500,180,520),(1740,220,400))): p.pg((x-w/2,900),(x-w/2,900-h),(x+w/2,900-h),(x+w/2,900),fill=(.30,.28,.45));[p.pg((x-w/2+24+(j%3)*50,940-h+(j//3)*70),(x-w/2+54+(j%3)*50,940-h+(j//3)*70),(x-w/2+54+(j%3)*50,978-h+(j//3)*70),(x-w/2+24+(j%3)*50,978-h+(j//3)*70),fill=GLD if rn(i*9+j)>.5 else (.2,.19,.32),w=2) for j in range(12)]
    p.pg((-40,900),(2960,900),(2960,4000),(-40,4000),fill=(.38,.36,.46));h=hit(G);p.pg((560,900),(560,350-8*h),(1360,350-8*h),(1360,900),fill=CR,w=6);p.pg((860,900),(860,600),(1060,600),(1060,900),fill=RED);p.ln((960,600),(960,900));sig(p,960,440-8*h,'CLUB LAKK',620*(1+.03*h),PNK if int(G/BP)%2 else GLD,140,-.02,90)
    [p.pg((x-60,760),(x-60,640),(x+60,640),(x+60,760),fill=DISCO[(int(G/BP)+i)%6]) for i,x in enumerate((690,1230))];[p.dot(620+i*76,560,11,col=DISCO[(i+int(G/BP*2))%6]) for i in range(10)]
@S(3)
def a(p,t,T,G): gl(p,300,1620);[spk(p,960+s*230,900,1.75 if 1 else 1,G) for s in(-1,1)];waves(p,1400,500,t,1);waves(p,520,500,t,-1);T_(p,'BOOM',240,250,150,t,.75);T_(p,'BOOM',1690,250,150,t,1.5)
@S(6)
def a(p,t,T,G): rays(p,G,960,400,.3);ball(p,960,250+0*G,150,t);LAKK(p,G,960,680,400 if t>.4 else 400*pop(t,.05,.35)+.01,'OHH LAKK!');conf(p,t,20)
@S(9)
def a(p,t,T,G):
    gl(p,200,1720);p.pg((250,900),(250,230),(700,230),(700,900),fill=GLD,w=6);x=440+110*t;girl(p,x,900,1,G,dance=0,f=1,wk=t*1.0,m='smile',shades=1,R=(60,120),L=(-60,90));[mk(p,x,320,150,a_,2,.3,40,5) for a_ in(-2.3,-1.57,-.8)] if t>.6 else None
    for i,X in enumerate((1090,1300,1510)): guy(p,X,900,.9,G,d=-1,f=.8,tie=i%2,m='o' if t>.5 else 'smile',br='up',L=(-40,212),R=(40,212)) if t>.5 or 1 else None
    T_(p,'WOW!',1300,200,170,t,.7)
# ================= verse 1
@S(11.1)
def a(p,t,T,G):
    gl(p,300,1620);girl(p,640,900,1,G,dance=0,f=.8,m='open' if int(t*5)%2 else 'grin',br='up',L=(60,130),R=(150,-20+30*sin(t*10)));p.pg((820,900),(820,700),(1420,700),(1420,900),fill=WD);b=lambda x,y,k:(p.bl((x-90*k,y),(x-80*k,y-60*k),(x,y-88*k),(x+80*k,y-60*k),(x+90*k,y),fill=ORG),p.pg((x-96*k,y),(x+96*k,y),(x+90*k,y+18*k),(x-90*k,y+18*k),fill=GRN,w=3),p.pg((x-88*k,y+18*k),(x+88*k,y+18*k),(x+84*k,y+40*k),(x-84*k,y+40*k),fill=BRN,w=3),p.bl((x-90*k,y+40*k),(x+90*k,y+40*k),(x+74*k,y+72*k),(x-74*k,y+72*k),fill=ORG))
    [b(x,y,1) for x,y in((960,630),(1160,630),(1330,630),(1060,476),(1250,476),(1150,322))];T_(p,'ZERO FIGURE!',480,130,140,t,.3,K) if t<1.16 else T_(p,'HEAVY DIET!',480,130,140,t,1.16)
@S(13.3) 
def a(p,t,T,G):
    u=min(1,t/.9);p.bl((560,560),(700,430),(860,390),(960,440),(1060,390),(1220,430),(1360,560),(1180,720),(960,770),(740,720),fill=RED if t>.75 else (.93,.68,.66),w=8);p.cv((560,560),(780,540),(960,570),(1140,540),(1360,560),w=7);p.bl((800,650),(880,690),(960,700),(960,676),(860,650),fill=WHT,w=0) if t>.75 else None
    x,y=mx(640,1330,u),mx(430,470,u)-60*sin(pi*u)
    with p.at(x,y-10,1.3,.35): p.pg((-34,-90),(-34,-10),(34,-10),(34,-90),fill=GLD);p.pg((-26,-90),(26,-90),(26,-150),(-26,-190),fill=RED);p.pg((-40,-10),(40,-10),(40,-0+110),(-40,110),fill=K) if 0 else None
    [mk(p,960+s*430,540,20,0 if s>0 else pi,3,.5,60,7) for s in(-1,1)] if t>.8 else None;T_(p,'LIPPY',960,180,170,t,.46,K) if t<.84 else T_(p,'BRIGHT!',960,180,170,t,.84)
@S(14.5) 
def a(p,t,T,G):
    head(p,760,560,.7,'smile' if t<.7 else 'grin','up' if t<.5 else None,'woman',t,3.0,0,0,0,t>.5);p.ln((760,790),(760,2600),w=11)
    if t<=.5: y=mx(150,535,(t/.5)**2);[p.bl((760+x-60,y-40),(760+x+58,y-40),(760+x+50,y+28),(760+x,y+52),(760+x-52,y+28),fill=K) for x in(130,265)];p.ln((760+180,y-20),(760+210,y-20),w=10)
    x,y=1330,560+8*sin(t*4);p.ln((x,y+120),(x,y+330),w=8);p.el(x,y+340,90,16,fill=WHT);p.bl((x-120,y-130),(x-100,y+40),(x,y+124),(x+100,y+40),(x+120,y-130),fill=WHT,w=6);p.bl((x-112,y-40),(x-92,y+44),(x,y+116),(x+92,y+44),(x+112,y-40),(x,y-40+14*sin(t*9)),fill=(.60,.12,.26),w=3);hand(p,x+20,y+220,pi,'f',2.4);T_(p,'SHADES',1330,180,130,t,.48,K) if t<1.2 else T_(p,'WINE',1330,180,150,t,1.2,(.60,.12,.26))
@S(16.15) 
def a(p,t,T,G):
    gl(p,300,1620,880)
    for s,x in((0,720),(1,1120)):
        b=50*max(0,sw(G,s*pi));y=850-b;p.pg((x-34,-900),(x+34,-900),(x+30,y-170),(x-30,y-170),fill=SK,w=5);p.bl((x-32,y-190),(x+30,y-190),(x+60,y-110),(x+170,y-20),(x+190,y+14),(x+90,y+18),(x+10,y-60),(x-40,y-110),fill=SK,w=5);p.bl((x+60,y-100),(x+130,y-60),(x+200,y-6),(x+204,y+26),(x+90,y+28),(x-10,y-50),(x-52,y-120),(x-30,y-110),(x+20,y-60),fill=RED,w=5);p.pg((x-54,y-120),(x-26,y-90),(x-36,y+28),(x-48,y+28),fill=K)
        [p.el(x-36+i*15,y-206+8*sin(i*pi/5)+3*sin(t*30+i),9,11,fill=GLD,w=3) for i in range(6)];[mk(p,x,y-200,60,a_+t,2,.3,40,5) for a_ in(.3,2.8,4.4)]
    T_(p,'BLING',420,420,150,t,.32,RED);T_(p,'SHINE',1530,520,150,t,.99)
@S(17.5) 
def a(p,t,T,G): floor(p,G);ball(p,960,120,70,t);musy(p,480,600,t);musy(p,1440,600,t+.4);girl(p,960,905,.92,G,f=.4*sw(G),m='grin',shades=1);T_(p,'DANCEHALL',420,250,140,t,.4)
@S(19.35)
def a(p,t,T,G):
    gl(p,300,1620);s=sw(G*4);P=guy(p,960,900,1,G,f=.3,m='open',br='up',L=(-120,80+40*s),R=(120,80-40*s),shades=1)
    for x,c in((800,RED),(1120,BLU)): p.pg((x-88,620),(x+88,620),(x+56,890),(x-56,890),fill=c,w=5);p.el(x,620,90,28,fill=WHT,w=5);p.cv((x-80,680),(x,704),(x+80,680),w=4,col=GLD);p.cv((x-66,800),(x,822),(x+66,800),w=4,col=GLD)
    [mk(p,x,600-20,60,-pi/2,3,.5,30,5) for x,q in((800,s>.3),(1120,s<-.3)) if q];hand(p,*P['L']);hand(p,*P['R']);T_(p,'REGGAETON',960,95,150,t,.05);T_(p,'DRUMS!',1520,420,150,t,.59,K)
@S(20.9)
def a(p,t,T,G):
    gl(p,300,1700);u=e3(t/1.1);[flame(p,520+i*105,900,1.0+1.0*u*(.7+.5*rn(i)),t+i) for i in range(9) if abs(i-4)>1];girl(p,940,900,1,G,f=.3,m='grin');x=1580;p.pg((x-34,220),(x+34,220),(x+34,740),(x-34,740),fill=WHT,w=5);p.el(x,790,74,fill=RED,w=5);h=mx(80,520,u);p.pg((x-20,750-h),(x+20,750-h),(x+20,760),(x-20,760),fill=RED,w=0);[p.ln((x+34,280+i*70),(x+64,280+i*70)) for i in range(6)];T_(p,'TOO HOT!',330,200,150,t,.5)
    if t>1.0: [mk(p,x,215,20,-pi/2,5,.45,50,7)]
@S(22.4)
def a(p,t,T,G):
    gl(p,300,1620);q=t>.9;P=guy(p,620,900,1,G,f=.8,m='grin' if not q else 'worry',br='up' if not q else 'sad',R=(170,-30));x,y=P['R']
    with p.at(x+30,y-20): p.pg((-46,-90),(46,-90),(32,50),(-32,50),fill=(.96,.72,.78));p.bl((-52,-90),(-30,-134),(0,-150),(34,-130),(52,-90),fill=WHT);p.el(0,-154,15,fill=RED);p.ln((16,-130),(40,-210),w=7,col=RED)
    girl(p,1240,900,1,G,dance=q,am=1.1,d=-1,f=.7 if not q else .2,m='flat' if not q else 'grin',br='ang' if not q else None,**({} if q else dict(L=(30,90),R=(60,120))));T_(p,'SHAKE!',930,80,135,t,.9);T_(p,'NOT THAT ONE!',1500,85,100,t,1.15,K)
# ================= drop 1
@S(24)
def a(p,t,T,G): rays(p,G);girl(p,960,960,1.2,G,am=1.5,f=.35*sw(G),m='grin',shades=1);LAKK(p,G,370,360,270,'LAKK');LAKK(p,G+BP,1560,360,270,'LAKK',RED,.06);[p.arc(960+s*(170+30*hit(G)+i*36),610,60,-.8 if s>0 else pi-.8,.8 if s>0 else pi+.8,6) for s in(-1,1) for i in(0,1)]
@S(27)
def a(p,t,T,G):
    gl(p,300,1620);a_=t*2*pi/BP;c=(960+34*sw(G),615);n=24;E=[(c[0]+230*cos(i*2*pi/n),c[1]+46*sin(i*2*pi/n)+22*cos(i*2*pi/n+a_)) for i in range(n+1)];p.cv(*E[n//2:],w=16,col=PUR);girl(p,960,900,1,G,am=1.3,f=.3,m='grin',L=(-150,-110),R=(150,-110));p.cv(*E[:n//2+1],w=16,col=PUR);n_=int(1+t/BP*7)
    LAKK(p,G,1530,330,170,'LAKK');T_(p,'SPINS: %d'%n_,1530,560,115,t,.05,K);guy(p,360,900,.9,G,f=.8,m='o',br='up',L=(-58,-88),R=(58,-88),over=1)
@S(30)
def a(p,t,T,G):
    s=sw(G);p.ln((60,900),(1860,900),w=4)
    for i,(x,w,h) in enumerate(((250,200,430),(500,180,600),(1400,190,560),(1660,220,400))):
        with p.at(x,900,1,.07*s*(1 if i%2 else -1)): p.pg((-w/2,0),(-w/2,-h),(w/2,-h),(w/2,0),fill=(BLU,PNK,GLD,GRN)[i],w=5);[p.pg((-w/2+26+(j%3)*50,-h+40+(j//3)*80),(-w/2+56+(j%3)*50,-h+40+(j//3)*80),(-w/2+56+(j%3)*50,-h+80+(j//3)*80),(-w/2+26+(j%3)*50,-h+80+(j//3)*80),fill=WHT,w=3) for j in range(9)]
    girl(p,950,900,1,G,am=1.5,f=.2,m='grin');y=1000;p.ln(*[(760+i*20,y+(44*sin(i*2.1+t*20)*(.3+.7*rn(i)))*(.4+hit(G))) for i in range(21)],w=5,col=RED);[p.ln((950+q*170,902),(950+q*230,940),(950+q*280,915),(950+q*350,955),w=6) for q in(-1,1)];T_(p,'EARTHQUAKE 9.0',950,80,115,t,.35);LAKK(p,G,400,200,180,'LAKK');LAKK(p,G+BP,1510,200,180,'LAKK',RED,.06)
@S(33)
def a(p,t,T,G):
    gl(p,300,1620);q=t>1.4;u=cl((t-1.4)/.5)
    if not q: P=dada(p,960,900,1,G,f=.7,m='flat',lean=0,L=(-30,205),R=(90,150),hR='f') if 0 else dada(p,960,900,1,G,f=.7,m='flat',L=(-30,205),R=(90,150),hR='f');p.ln((P['R'][0],P['R'][1]-14),(P['R'][0]+16,900),w=9,col=BRN);p.arc(P['R'][0]-14,P['R'][1]-14,16,pi,2*pi,9)
    else: dada(p,960,900,1,G,am=1.4,f=.2,m='grin',br='up',L=(-130,-110+40*sw(G)),R=(130,-110-40*sw(G)));X,Y=1060+330*u,720-360*sin(pi*u*.8)+140*u*u;p.ln((X-90*cos(u*9),Y-90*sin(u*9)),(X+90*cos(u*9),Y+90*sin(u*9)),w=9,col=BRN);musy(p,560,620,t)
    girl(p,420,900,.85,G,f=.7,m='grin');LAKK(p,G,1500,360,180,'LAKK LAKK');T_(p,'DADA JI?!',960,120,135,t,.3,K) if not q else T_(p,'DADA JI ROCKS!',960,120,135,t,1.45)
# ================= breakdown
@S(36)
def a(p,t,T,G):
    h=hit(G);p.pg((930,60),(990,60),(990,900),(930,900),fill=ORG);[p.ln((930,120+i*70),(990,120+i*70),w=3) for i in range(12)];gl(p,120,1800);spk(p,660,900,1.4,G);waves(p,740,600,t,1,2,60);girl(p,330,900,.9,G,f=.8,m='grin')
    y=900-46*abs(sw(G));p.pg((1180,y),(1180,y-190),(1210,y-190),(1210,y-110),(1700,y-110),(1700,y-160),(1730,y-160),(1730,y),(1700,y),(1700,y-50),(1210,y-50),(1210,y),fill=WD);p.bl((1300,y-110),(1330,y-190),(1500,y-200),(1690,y-160),(1700,y-110),fill=BLU);head(p,1270,y-190-10*h,.2,'worry','ang','man',t,.8,-.9);T_(p,'NEIGHBOUR',1450,330,130,t,.4,K);T_(p,'3 AM',1450,470,130,t,1.0)
@S(39)
def a(p,t,T,G):
    s=sin(t*14);P=guy(p,960,1200,1.15,G,am=.3,f=.3,m='grin',shades=1,arms=0);phones(p,P,1.15);p.pg((420,760),(1500,760),(1560,1100),(360,1100),fill=(.28,.27,.32),w=6);sh_=(960,639)
    for x,q in((680,1),(1240,-1)): p.el(x,860,190,74,fill=K,w=6);p.el(x,860,120,46,fill=(.2,.2,.2),w=2,col=GRY);p.el(x,860,56,22,fill=RED if q>0 else GLD);a_=t*5*q;p.ln((x,860),(x+180*cos(a_),860+70*sin(a_)),w=4,col=WHT)
    None;[p.pg((900+i*44,970-(30+70*abs(sin(t*9+i*1.7)))),(930+i*44,960-(30+70*abs(sin(t*9+i*1.7)))),(930+i*44,960),(900+i*44,960),fill=DISCO[i],w=3) for i in range(3)];[(p.ln((960+q*20,640),(960+q*190,650),(960+q*270+18*s*q,815),w=5.5),hand(p,960+q*270+18*s*q,822,1.4,'o',1.4)) for q in(-1,1)];T_(p,'SCRATCH',330,300,130,t,.3);T_(p,'SCRATCH',1590,300,130,t,.95,RED,.04)
@S(42)
def a(p,t,T,G):
    gl(p,240,1680);k=int(G/(BP/2))%4;A=[((-110,-110),(110,110)),((-150,0),(150,0)),((-110,110),(110,-110)),((-150,-20),(110,-130))][k];p.pg((900,900),(920,860),(1000,860),(1020,900),fill=GLD) if 0 else None
    guy(p,560,900,1,G,f=(.7,0,.7,0)[k],m='flat',shades=1,L=A[0],R=A[1],hL='f',hR='f');girl(p,1360,900,1,G,am=1.4,d=-1,f=.5,m='grin');T_(p,'VS',0,0,230,t,.05);T_(p,'ROBOT',560,90,125,t,.3,K);T_(p,'LAKK',1360,85,125,t,.6,(.85,.25,.45))
@S(45)
def a(p,t,T,G):
    gl(p,300,1620);q=t>.85;u=e3((t-.5)/.35);hp=mx(288,30,u);P=guy(p,960,900,1,G,f=.2,m='grin' if not q else 'yell',br='up' if not q else 'sad',hip=hp,feet=[(mx(-60,-265,u),0),(mx(60,265,u),0)],L=(-140,-120),R=(140,-120));
    if q: p.pg(*[(960+(150 if i%2 else 80)*cos(i*pi/8),850+(90 if i%2 else 44)*sin(i*pi/8)) for i in range(16)],fill=GLD);p.tx('KRRRK!',960,850,70,RED,halo=0);sweat(p,*P['H'],t,3)
    girl(p,400,900,.9,G,f=.8,m='open' if q else 'smile',br='up',dance=0,L=(30,70),R=(60,20),over=1);T_(p,'OOPS...',1450,280,170,t,1.2)
# ================= verse 2
@S(47.8)
def a(p,t,T,G):
    gl(p,300,1620);girl(p,640,900,1,G,dance=0,f=1,m='o',br='up',R=(190,40),L=(150,70),shades=0);u=cl(t/2.0);x,yb,yt=1040,880,330;p.pg((x-150,yt),(x+150,yt),(x+120,yb),(x-120,yb),fill=WHT,w=6);y=mx(yt+50,yb-20,u);w=mx(142,122,u);p.pg((x-w,y),(x+w,y),(x+116,yb-6),(x-116,yb-6),fill=ORG,w=3);p.cv((716,360),(800,300),(900,230),(980,300),(1010,840),w=11,col=RED);[p.el(1330+i*110,870,34,30,fill=WHT) for i in range(3)];[p.pg((1296+i*110,790),(1364+i*110,790),(1356+i*110,898),(1304+i*110,898),fill=WHT) for i in range(3)];T_(p,'GHAT GHAT',1560,320,135,t,2.28);T_(p,'JUICE',x,600+0*t,80,t,.2,K) if u<.3 else None
@S(50.65) 
def a(p,t,T,G):
    h=hit(G);q=t>2.3;p.ln((60,640),(1860,640),w=5);p.pg((480,640),(480,1050),(1440,1050),(1440,640),fill=GRY,w=6);spk(p,700,1040,.85,G);spk(p,1220,1040,.85,G);girl(p,960,1045,.55,G,am=1.3,f=.3,m='grin');T_(p,'BASEMENT',265,860,80,t,.05,K)
    p.pg((520,640),(520,330),(1400,330),(1400,640),fill=WHT,w=6);p.ln((960,330),(960,640));j=40*h if t>1 else 0;p.pg((640,640-j),(640,560-j),(840,560-j),(840,640-j),fill=WD);p.el(740,540-j*1.6,40,14,fill=BLU);fig(p,1180,640-j*.6,.42,t=t,f=.3,hair='boss',m='worry' if t>1 else 'smile',br='sad' if t>1 else None,L=(-120,-60) if t>1 else None,R=(120,-60) if t>1 else None)
    y=0 if not q else -150*abs(sin(pi*G/BP));p.pg((460,330+y),(960,130+y),(1460,330+y),fill=RED,w=6)
    [p.arc(960,1040,240+i*150+((t*200)%150),pi*1.2,pi*1.8,5) for i in range(4) if t>1];T_(p,'BASS',240,440,150,t,1.0);T_(p,'UP TO THE ROOF!',1640,105,78,t,1.7,K)
@S(53.75) 
def a(p,t,T,G):
    gl(p,300,1620);q=t>2.38;s=sw(G)
    girl(p,960,900,1.05,G,dance=0 if q else 1,col=PNK if not q else RED,f=.4,m='smile',shades=not q,**(dict(L=(-170,-20),R=(90,-190),aL=pi,aR=-1.6) if q else {}))
    if q: b=[(960+(230-i*46)*1.0,700+90+(14 if i%2 else 0)) for i in range(11)];p.s([(925,590),(995,590)]+b,4.6,K,RED,True,False);p.cv(*[(x*1.0,y-24) for x,y in b],w=6,col=GLD);[p.arc(960,860+i*16,280+i*60,t*6+i*2,t*6+i*2+1.6,4,40) for i in range(2)]
    T_(p,'CLUB MODE',390,270,120,t,.75,K) if not q else T_(p,'KATHAK MODE',360,270,105,t,2.38)
@S(56.75) 
def a(p,t,T,G):
    gl(p,300,1620);s=sw(G);
    with p.at(480,900,1): p.cv((0,0),(20*s,-200),(110*s,-420),w=34,col=BRN);[p.cv((110*s,-420),(110*s+170*cos(a_),-420+150*sin(a_)-60),(110*s+250*cos(a_),-420+170*sin(a_)+60),w=16,col=DGR) for a_ in(-2.9,-2.2,-1.57,-.9,-.2)]
    with p.at(1100,900,1): pass
    P=girl(p,1100,900,1.05,G,dance=0,f=.2,m='grin',L=(-120+80*s,-150),R=(120+80*s,-150)) if 0 else girl(p,1100,900,1.05,G,am=2.3,f=.3*s,m='grin',L=(-60-60*s,-190),R=(60-60*s,-190));arrow(p,(1400,480),(1540,480),8,RED,30) if s<0 else arrow(p,(840,480),(700,480),8,RED,30);T_(p,'IDHAR',760,180,140,t,1.62,RED if s>0 else K);T_(p,'UDHAR',1480,180,140,t,2.07,RED if s<0 else K)
@S(59.7) 
def a(p,t,T,G):
    p.pg((300,900),(1700,900),(1840,1010),(160,1010),fill=PNK,w=6);x=620+230*t;girl(p,x,930,1,G,dance=0,f=1,wk=t*1.33,m='smile',shades=1,R=(70,110),L=(-80,100));cx,cy=x-400,945;s=sin(t*8)
    with p.at(cx,cy,1.0): [p.ln((q,-70),(q+16*s*(-1)**i,0),w=9) for i,q in enumerate((-60,-36,40,62))];p.bl((-86,-70),(-80,-130),(0,-140),(76,-130),(84,-74),(0,-62),fill=ORG);p.cv((-82,-110),(-130,-170),(-110,-240+10*s),w=11,col=ORG);p.bl((56,-120),(58,-190),(70,-226),(92,-196),(116,-196),(138,-226),(148,-190),(146,-140),(100,-112),fill=ORG);[p.bl((e-16,-172),(e+16,-172),(e+12,-152),(e-12,-152),fill=K,w=2) for e in(84,124)];p.ln((94,-168),(114,-168))
    [p.el(260+i*200,1070,56,fill=CR,w=5) for i in range(8)];[mk(p,(lambda v:v if abs(v-960)>330 else v+(700 if v>960 else -600))(300+rn(i+int(G*4))*1300),rn(i+int(G*4),3.1)*300+60,8,a_,2,.5,26,5) for i in range(3) for a_ in(0,1.57,3.14,4.71)];T_(p,'CATWALK',960,150,170,t,2.4)
@S(62.7) 
def a(p,t,T,G):
    gl(p,300,1620);q=e3((t-1.65)/.5);girl(p,560,900,1,G,dance=0,f=.8,m='smile',R=(150,mx(120,-10,q)),L=(40,170));x=900;p.pg((x-110,900),(x-130,700),(x+130,700),(x+110,900),fill=RED,w=5);p.arc(x,700,70,pi,2*pi,8,90);y=mx(880,690,q)
    with p.at(x,y-10,1.0): p.pg((-70,0),(-70,-190),(70,-190),(70,0),fill=BLU,w=5);p.pg((-24,-190),(24,-190),(24,-224),(-24,-224),fill=WHT);p.pg((-60,-224),(40,-224),(40,-250),(-60,-250),fill=WHT);p.tx('SOAP',0,-90,62,K,halo=0)
    p.pg((x-110,900),(x-130,700),(x+130,700),(x+110,900),fill=RED,w=5)
    [p.el(1050+rn(i)*300+20*sin(t*3+i),700-((t*200+i*90)%420),14+26*rn(i,3),fill=BLU,w=3) for i in range(12)] if t>.7 else None
    for i in range(3):
        X=1340+i*130+max(0,t-1)*150;Y=850+14*sin(t*12+i);p.pg(*[(X+(48 if j%2 else 32)*cos(j*pi/7),Y+(48 if j%2 else 32)*sin(j*pi/7)) for j in range(14)],fill=GRN);p.dot(X-10,Y-6,5,8);p.dot(X+12,Y-6,5,8);p.cv((X-12,Y+16),(X,Y+9),(X+13,Y+16),w=3)
    T_(p,'HYGIENE FIRST!',960,140,150,t,.05,DGR)
@S(65.75) 
def a(p,t,T,G):
    gl(p,240,1680);u=e3((t-.5)/.35);P=guy(p,480,900,1,G,f=.7,m='o' if t<.8 else 'sad',br='up' if t<.8 else 'sad',L=(-60,130),R=(150,60));phones(p,P);p.pg((610,900),(610,700),(900,700),(900,900),fill=(.28,.27,.32));p.el(755,690,110,26,fill=K);p.el(755,690,34,9,fill=RED)
    p.cv((900,850),(960,890),(1010+50*u,880),w=7);p.pg((1010+50*u,862),(1050+50*u,862),(1050+50*u,896),(1010+50*u,896),fill=WHT);[p.ln((1050+50*u,870+q),(1072+50*u,870+q),w=5) for q in(0,18)]
    P=girl(p,1440,900,1,G,dance=0,f=.3,m='grin',shades=1,R=(130,-120),L=(-60,100));x,y=P['R'];phone(p,x+14,y-46,.9,.1);T_(p,'DJ BAND!',560,118,135,t,.04,K);T_(p,'REEL ON!',1350,120,135,t,.9)
@S(67.36) 
def a(p,t,T,G):
    p.pg((-2000,800),(3000,800),(3000,1010),(-2000,1010),fill=(.45,.44,.50));[p.pg((60+i*240,895),(170+i*240,895),(170+i*240,909),(60+i*240,909),fill=WHT,w=0) for i in range(8)]
    PAN!=1 and [car(p,230+i*330+6*sin(t*22+i),812,.62,1,t,0,c,('yell','ang',0)) for i,c in enumerate((BLU,GLD,GRN))]
    P=girl(p,1330,985,.95,G,am=1.3,f=.3,m='grin',shades=1);p.ln((1690,740),(1690,860),w=7);p.ln((1690,860),(1640,985));p.ln((1690,860),(1740,985));p.ln((1690,860),(1692,980));phone(p,1690,690,1.1,0);p.dot(1690,600,13,col=RED) if int(t*4)%2 else None
    [T_(p,'PEEP!',200+i*330,560-20*i,80,t,.8+.12*i,K) for i in range(3)];T_(p,'REEL...',700,170,150,t,.04) if t<.74 else T_(p,'REEL ON THE ROAD',700,170,150,t,.6)
@S(68.7) 
def a(p,t,T,G):
    p.pg((160,880),(1040,880),(1040,1120),(160,1120),fill=WD,w=5);[p.ln((200+i*80,680),(200+i*80,880),w=6) for i in range(11)];p.ln((160,680),(1040,680),w=12);q=t>2.06
    A=kaaki(p,400,1010,1,G,f=.9,m='o' if not q else 'yell',br='up',L=(100,-20),R=(110,-24));B=kaaki(p,780,1010,1,G,col=GRN,f=.7 if not q else .2,d=1 if not q else -1,m='flat' if not q else 'open',L=(-40,120),R=(26,-14) if not q else (90,20),over=1);x,y=A['H']
    if not q: p.pg((x+60,y-34),(x+170,y-44),(x+170,y+20),(x+60,y+8),fill=K)
    [p.ln((200+i*80,690),(200+i*80,880),w=6) for i in range(11)];p.ln((160,680),(1040,680),w=12);girl(p,1500,900,.8,G,am=1.3,f=.2,m='grin',shades=1);gl(p,1240,1780);T_(p,'HAI RAM!',780,140,170,t,2.06);T_(p,'HEAVY FASHION!' if t<.95 else 'THAT DRESS?!',560,150,120,t,.03 if t<.95 else .95,K) if not q else None
@S(71.6) 
def a(p,t,T,G):
    gl(p,300,1620);q=t>1.32;u=cl((t-1.32)/.5);heel(p,860,760+(0 if not q else 40*u),2.4,0 if not q else -.10*u,RED,q)
    if q: X,Y=540+-190*u,760-260*sin(pi*u)+60*u;c=u*7;p.pg((X-20*cos(c),Y-90),(X+20,Y-80),(X+10,Y+80),(X-10,Y+80),fill=K);mk(p,560,650,20,pi,5,.5,60,7);T_(p,'CRACK!',420,280,180,t,1.32)
    if t>.3: p.ln((1100,700),(1250,560),w=3);p.pg((1230,470),(1700,470),(1700,630),(1230,630),(1190,550),fill=GLD,w=5);rup(p,1290,550,80,w=9);p.tx('2,50,000',1500,550,110,K,halo=0)
@S(73.4) 
def a(p,t,T,G):
    gl(p,300,1620)
    for i,x in enumerate((480,960,1440)):
        P=(guy(p,x,900,1,0,t=.5,f=.2,m='flat',br='up') if i!=1 else kaaki(p,x,900,1,0,t=.5,f=.2,m='flat',br='up'));X,Y=P['H'];b=1+.12*sin(min(t,1)*8);[p.el(X+7+s*50,Y+34,30*b,26*b,fill=BLU,w=4) for s in(-1,1)]
    T_(p,'...NO BREATHING...',960,95,140,t,.8,K,0)
@S(74.87) 
def a(p,t,T,G):
    gl(p,200,1720);x=520+560*t/1.5;[flame(p,300+i*105,900,(.7+.5*rn(i))*min(1,max(0,(x-60-(300+i*105))/80)),t+i) for i in range(12) if x-60>300+i*105];girl(p,x,900,1,G,dance=0,f=1,wk=t*1.5,m='grin',shades=1,R=(70,110),L=(-80,100));P=guy(p,1610,900,.9,G,d=-1,f=.8,m='o',br='up',L=(-68,-84),R=(66,-88),over=1);sweat(p,*P['H'],t,3);T_(p,'HOT!',860,130,150,t,.04) if t<.55 else T_(p,'HOT EVERYWHERE!',860,130,150,t,.41)
@S(76.35) 
def a(p,t,T,G):
    gl(p,300,1620);q=t>.9
    if not q: P=girl(p,560,900,1,G,dance=0,f=1,m='worry',br='sad',hip=146,feet=[(-150,0),(130,0)],kn=[-1,-1],R=(180,60),hR='f');x,y=P['R'];p.ln((x,y),(x+60,y-0+50),w=11,col=BRN);p.el(x+120,y+100,76,fill=BLU,w=9);T_(p,'RING LOST!',700,170,160,t,.3)
    else: girl(p,480,900,.95,G,dance=0,f=.4,m='yell',br='sad',L=(-58,-88),R=(58,-88),over=1);T_(p,'1 CRORE!!',560,140,170,t,.9)
    X,Y,k=(1380,800,.55) if not q else (1300,640,2.0*pop(t,.9,.25))
    with p.at(X,Y,k): p.el(0,40,80,fill=GLD,w=6);p.el(0,40,60,fill=CR,w=5);p.pg((-60,-60),(-34,-100),(34,-100),(60,-60),(0,-10),fill=BLU,w=5);p.ln((-60,-60),(60,-60),w=3);p.ln((-20,-60),(0,-12),(20,-60),w=3)
    [mk(p,X,Y-60*k,110*k,a_,2,.3,40*k,5) for a_ in(-2.5,-1.57,-.6)]
@S(77.93) 
def a(p,t,T,G):
    gl(p,300,1620);spk(p,560,900,1.7,G);g=e3(t/2.0);waves(p,720,480,t,1,1+int(3*g),90);w=14*g*sin(t*30);P=fig(p,1330,900,1,t=t,d=-1,f=.9,tie=1,hair='none',m='grit' if g>.6 else 'grin',br='ang' if g>.6 else None,lean=-.28*g,L=(150,-70),R=(160,-20),hL='o',feet=[(-90,0),(40,0)]);x,y=P['H'];[p.cv((x+20+i*12,y-66+i*20),(x+30+80*g,y-90+i*24+w),(x+50+160*g,y-70+i*26-w),w=6) for i in range(5)];p.cv((x+50,y+140),(x+60+70*g,y+120+w+30*(1-g)),(x+70+130*g,y+140-w+60*(1-g)),w=12);T_(p,'SLOWLY...',1350,140,130,t,.04,K) if t<1.38 else T_(p,'KAATIL BEAT!',1350,140,150,t,2.05)
@S(80.7) 
def a(p,t,T,G):
    gl(p,240,1720);girl(p,520,900,1,G,dance=0,f=1,m='yell',br='ang',R=(200,-10),L=(170,40),lean=0)if 0 else girl(p,520,900,1,G,dance=0,f=1,m='open',br='ang',R=(200,-10),L=(180,30))
    for i in range(3):
        u=e3((t-.95-i*.08)/.3)
        with p.at(860+i*230,900,1,.95*u if i<3 else .7*u): fig(p,-20,0,.85,t=t,f=.6,tie=i%2,m='o' if u>0 else 'smile',br='up',L=(-120,-60) if u>0 else None,R=(120,-60) if u>0 else None)
    T_(p,'SIDE PLEASE!',900,130,160,t,.95)
@S(82.2) 
def a(p,t,T,G):
    s=sin(t*26);p.pg((300,860),(1620,860),(1620,930),(300,930),fill=WD,w=6);P=guy(p,900,1040,1.05,G,f=.4,m='grin',L=(-150,-60+50*s),R=(-90,-120+50*s),hL='f',hR='f') if 0 else guy(p,900,1040,1.05,G,f=.4,m='grin',L=(100,-110+50*s),R=(150,-60+50*s),hL='f',hR='f')
    X,Y=(P['L'][0]+P['R'][0])/2+20,(P['L'][1]+P['R'][1])/2
    with p.at(X,Y,1.15,.5): p.pg((-46,90),(-56,-40),(56,-40),(46,90),fill=GRY,w=5);p.pg((-56,-40),(-34,-100),(34,-100),(56,-40),fill=GRY,w=5);p.pg((-20,-100),(20,-100),(20,-124),(-20,-124),fill=GRY)
    hand(p,*P['L'],0,'f',1.2);hand(p,*P['R'],0,'f',1.2);p.pg((300,860),(1620,860),(1620,930),(300,930),fill=WD,w=6);p.pg((340,930),(1580,930),(1580,1120),(340,1120),fill=BRN,w=5);[(p.pg((x-40,740),(x+40,740),(x,800),fill=c),p.ln((x,800),(x,850)),p.ln((x-26,856),(x+26,856))) for x,c in((480,PNK),(1420,ORG),(1540,GRN))];T_(p,'SHAKE SHAKE',1400,200,140,t,.1) if 0 else T_(p,'SHAKE!',420,300,190,t,1.12);T_(p,'READY?',1480,400,150,t,.1,K)
# ================= drop 2
@S(84)
def a(p,t,T,G):
    k=int(G/BP);bg(p,(*DISCO[k%6],),.55);floor(p,G,880);[girl(p,x,900,z,G,am=1.5,col=c,f=.3*sw(G),m='grin',shades=1) for x,z,c in((420,.85,GLD),(1500,.85,BLU),(960,.9,RED))];LAKK(p,G,960,110,190,'LAKK LAKK')
@S(87)
def a(p,t,T,G):
    gl(p,240,1680);j=16*sin(t*40);x=560+j;p.pg((x-190,900),(x-190,440),(x+190,440),(x+190,900),fill=WHT,w=6);p.ln((x-190,520),(x+190,520),col=(.07,.06,.061));[p.el(x+90+i*46,480,14,fill=RED if i else GRN) for i in range(2)];p.el(x,700,140,fill=BLU,w=7);a_=t*13;[p.bl(*[(x+80*cos(a_+q)+r*cos(z),700+80*sin(a_+q)+r*.7*sin(z)) for z in(0,1.3,2.6,3.9,5.2)],fill=c,w=3) for q,c,r in((0,RED,40),(2.1,GLD,36),(4.2,GRN,38))];p.tx('=',960,560,240);girl(p,1360,900,1,G,am=1.5,f=.3,m='grin');T_(p,'SPIN CYCLE',560,115,125,t,.3,K);LAKK(p,G,560,310,165,'LAKK');LAKK(p,G+BP,1360,100,150,'LAKK')
@S(90)
def a(p,t,T,G):
    gl(p,240,1680);q=t>1.3;P=guy(p,620,900,1,G,am=0 if q else 1.3,f=.4,m='grin' if not q else 'yell',br='up' if not q else 'sad',**(dict(L=(-130,-100),R=(130,-100)) if not q else dict(L=(-34,150),R=(150,-60),hL='o')));
    if q: mk(p,560,640,30,pi,5,.5,60,8);T_(p,'MY LAKK!',560,130,170,t,1.3);LAKK(p,G,220,420,125,'LAKK');LAKK(p,G+BP,1700,420,125,'LAKK',RED,.06);D=fig(p,1240,900,1,t=t,d=-1,f=.8,hair='boss',m='flat',br='up',R=(170,10),L=(-40,205));p.pg((1180,470),(1300,470),(1330,730),(1150,730),fill=WHT) if 0 else None;p.pg((1080,190),(1080,70),(1480,70),(1480,190),fill=WHT,w=5);p.tx('DOCTOR',1280,130,96,RED,halo=0);x,y=D['R'];p.pg((x-60,y-90),(x+40,y-90),(x+40,y+20),(x-60,y+20),fill=WHT);p.ln((x-10,y-70),(x-10,y),w=9,col=RED);p.ln((x-44,y-35),(x+24,y-35),w=9,col=RED)
    else: girl(p,1240,900,1,G,am=1.3,f=.4,d=-1,m='grin');T_(p,'EASY!',620,140,150,t,.3,K);LAKK(p,G,220,420,125,'LAKK');LAKK(p,G+BP,1700,420,125,'LAKK',RED,.06)
@S(93)
def a(p,t,T,G):
    gl(p,40,1880);x0=300+90*t;W=t*1.33
    for i in range(5):
        x=x0+i*260;q=dict(f=1,wk=W+i*.5,m='grin',t=t+i);b=dict(R=(200,-6),L=(180,20)) if i<4 else dict(R=(150,-130),L=(110,-160))
        (guy(p,x,900,.9,G,**q,**b) if i in(1,) else girl(p,x,900,.9,G,dance=0,shades=1,**q,**b) if i==4 else kaaki(p,x,900,.9,G,**q,**b) if i==3 else dada(p,x,900,.9,G,**q,**b) if i==2 else guy(p,x,900,.9,G,tie=0,**q,**b))
    LAKK(p,G,960,140,170,'LAKK EXPRESS')
# ================= break
@S(96)
def a(p,t,T,G):
    gl(p,240,1680);q=t>1.85;p.pg((700,900),(700,820),(1220,820),(1220,900),fill=RED);P=guy(p,960,820,.85,G,f=.3,m='open',br='up',R=(60,20),L=(-120,-120),hR='f',over=1) if not q else None
    if not q: x,y=P['R'];p.ln((x,y),(x-20,y-50),w=13);p.el(x-24,y-64,20,fill=GRY);musy(p,1300,520,t);T_(p,'LISTEN UP!',960,150,150,t,.7,K)
    else: [girl(p,x,900 if x!=960 else 820,.9,G,dance=0,col=c,f=.2,m='grin',R=(70,-190),L=(-60,120),hR='pt',aR=-1.57) for x,c in((480,GLD),(960,PNK),(1440,BLU))];T_(p,'1x' if t<2.75 else '1x LADIES!',400,150,150,t,1.9,(.85,.25,.45))
@S(99.4) 
def a(p,t,T,G):
    gl(p,240,1680);b=.35*e3((t-1.25)/.4)
    for x in(480,960,1440):
        P=guy(p,x,900,.92,G,f=.5,m='smile',R=(120,-140),L=(-20,90)) if t<1.25 else fig(p,x,900,.92,t=t,tie=1,f=.7,m='smile',lean=b,R=(150,60),L=(-10,90));X,Y=P['H']
        with p.at(X,Y-(0 if t<.9 else 0),.92,b*.6 if t>=1.25 else 0): p.pg((-100,-54),(100,-54),(100,-70),(-100,-70),fill=K);p.pg((-62,-66),(62,-66),(70,-190),(-70,-190),fill=K);p.ln((-62,-84),(62,-84),w=11,col=RED)
    T_(p,'2x' if t<1.27 else '2x GENTLEMEN!',960,88,135,t,.4,K)
@S(101.8)
def a(p,t,T,G):
    j=lambda i:-90*abs(sin(pi*G/BP+i*.0));p.el(960,1500,1500,640,fill=GRN,w=6);n=0
    for i,(x,y) in enumerate(((330,960),(640,905),(960,885),(1280,905),(1590,960))): q=dict(f=.2,m='open',br='up',L=(-110,-170),R=(110,-170));f=(guy,kaaki,girl,dada,guy)[i];f(p,x,y+j(i),.72,G,**(dict(dance=0) if i==2 else {}),**q)
    T_(p,'EVERYBODY!',960,150,200,t,.15)
@S(103.35)
def a(p,t,T,G):
    h=.5+.5*sin(t*30);head(p,520,600,.95,'yell','ang','woman',t,2.4);p.ln((520,790),(520,2600),w=10);p.pg((700,650),(1130,430),(1130,930),(700,730),fill=RED,w=7);p.el(1130,680,60,250,fill=WHT,w=7);p.pg((640,650),(700,650),(700,730),(640,730),fill=K);p.cv((820,760),(800,860),(870,850),w=12)
    [p.arc(1130,680,140+i*90+((t*240)%90),-.6,.6,9-i) for i in range(4)];T_(p,'MAKE SOME NOISE!',1130,190,170+10*h,t,.2)
# ================= final drop
@S(105)
def a(p,t,T,G):
    gl(p,240,1680);spk(p,330,900,1.25,G);spk(p,1590,900,1.25,G);P=guy(p,960,900,1.05,G,am=1.2,f=.3,m='grin' if t<1.7 else 'open',shades=1,L=(-130,-110),R=(130,-110));phones(p,P,1.05)
    T_(p,'KAATIL',470,150,170,t,1.25);T_(p,'ON THE BEAT',1490,150,140,t,1.86,K);T_(p,'BOI!',1265,480,175*(1+.12*hit(G)),t,2.5)
@S(108)
def a(p,t,T,G): rays(p,G,960,560,.5);conf(p,t,60);girl(p,960,980,1.3,G,am=1.6,f=.35*sw(G),m='grin',shades=1,col=RED);LAKK(p,G,360,420,290,'OHH');LAKK(p,G+BP,1570,420,290,'LAKK',RED,.06)
@S(111)
def a(p,t,T,G): gl(p,200,1720);[p.ln((1500+i*34,900),(1500+i*34+10*sw(G),840),w=6,col=DGR) for i in range(6)];buf(p,820,900,1.25,G,t);girl(p,1500,900,.8,G,am=1.3,d=-1,f=.5,m='grin') if 0 else dada(p,1460,900,.85,G,am=1.3,d=-1,f=.5,m='grin',L=(-130,-120),R=(130,-120));LAKK(p,G,430,170,145,'BHAINS TOO!',K);musy(p,1700,560,t)
@S(114)
def a(p,t,T,G):
    p.ln((60,900),(1860,900),w=4);x=420+190*t;y=900-16*hit(G);a_=t*4
    with p.at(x,y,1.15):
        p.pg((40,-170),(40,-300),(330,-290),(350,-170),(330,-110),(40,-110),fill=RED,w=5);p.ln((280,-290),(280,-400),w=13);[p.el(290-i*30-((t*70)%30),-430-i*36,16+9*i,fill=GRY,w=3) for i in range(3)];p.pg((-190,-110),(-190,-230),(50,-230),(50,-110),fill=RED,w=5);[p.ln((q,-230),(q,-560),w=8) for q in(-180,40)];p.pg((-220,-560),(80,-560),(80,-590),(-220,-590),fill=GLD)
        head(p,-70,-440,.8,'grin',None,'man',t,.72,shades=1);p.ln((-70,-388),(-70,-230),w=6);p.ln((-70,-360),(30,-300),w=5)
        for X,r in((-110,130),(280,78)): p.el(X,-r+0,r,fill=K,w=5);p.el(X,-r,r*.55,fill=GLD);[p.ln((X,-r),(X+r*.5*cos(a_+j*1.05),-r+r*.5*sin(a_+j*1.05)),w=5) for j in range(6)]
    [spk(p,x-420+i*0,900-60,.85,G)for i in(0,)];p.ln((x-300,820),(x-210,820),w=10);[p.el(x-420+q,870,32,fill=K) for q in(-70,70)];waves(p,x-520,640,t,-1,3,40);LAKK(p,G,1330,160,170,'DESI DJ!')
@S(117)
def a(p,t,T,G):
    gl(p,240,1680);q=t>1.5;s=sw(G);P=fig(p,1240,900,1,t=t,d=-1,f=.8 if not q else .2,hair='boss',m='yell' if not q else 'grin',br='ang' if not q else 'up',hx=0 if not q else 34*s,lean=0 if not q else -.13*s,R=(170,-60) if not q else (130,-120-40*s),L=(-40,200) if not q else (-130,-120+40*s),hR='pt' if not q else 'o');x,y=P['H'];p.bl((x-94,y-36),(x-84,y-92),(x,y-122),(x+84,y-92),(x+90,y-36),(x,y-52),fill=(.75,.62,.42),w=5);p.pg((x-104,y-40),(x-10,y-54),(x-10,y-34),(x-100,y-22),fill=K);star(p,x-6,y-84) if 0 else p.el(x-6,y-82,13,fill=RED)
    girl(p,600,900,1,G,am=1.3 if q else 0,f=.8,m='grin' if q else 'o',br='up');T_(p,'POLICE: STOP!',1100,90,130,t,.2,K) if not q else T_(p,'POLICE: OK, LAKK!',940,85,130,t,1.55)
@S(120)
def a(p,t,T,G):
    bg(p,NIT);[p.dot(rn(i)*1920,rn(i,3.3)*900,2.5+2*rn(i,9),col=(1,.95,.75)) for i in range(50)];p.el(960,1330,900,420,fill=GRY,w=6);[p.el(x,y,r,r*.5,fill=(.68,.69,.70),w=4) for x,y,r in((560,1010,50),(1330,1000,70))]
    y=300+26*sin(t*3);p.pg((820,y+40),(1100,y+40),(1250,930),(670,930),fill=(1,.95,.72),w=0);p.el(960,y,300,70,fill=PUR,w=6);p.bl((820,y-30),(860,y-140),(960,y-170),(1060,y-140),(1100,y-30),fill=BLU,w=5);[p.dot(740+i*110,y+14,14,col=DISCO[(i+int(G/BP))%6]) for i in range(5)]
    p.dark=0
    for i,x in enumerate((850,1070)):
        s=sw(G,i*pi)
        with p.at(x,930,.62): p.ln((-30,0),(30*s,-200),w=9);p.ln((30,0),(30*s,-200),w=9);p.ln((30*s,-200),(0,-380),w=9);p.ln((0,-360),(-200,-440-60*s),w=8);p.ln((0,-360),(200,-440+60*s),w=8);p.bl((-90,-480),(-70,-560),(0,-590),(70,-560),(90,-480),(30,-390),(-30,-390),fill=GRN,w=6);[p.dot(q,-485,17,28,r=-.4*(1 if q>0 else -1)) for q in(-36,36)];p.cv((-22,-430),(0,-420),(22,-430),w=5)
    p.dark=1;T_(p,'ALIEN LAKK!',0,0,1,t,.4,GLD);LAKK(p,G,0,0,1,'LAKK?')
@S(123)
def a(p,t,T,G):
    b=-60*abs(sw(G));x=560+260*t;girl(p,x+40,760+b,.62,G,dance=0,f=.3,m='grin',shades=1,hip=60,feet=[(-190,-10),(-150,-6)],kn=[1,1],L=(-120,-120),R=(130,-110)) if 0 else None
    with p.at(x,560+b,1,-1.45): girl(p,0,300,.8,G,dance=0,f=.4,m='grin',shades=1,L=(-140,-90),R=(140,-90))
    for i in range(9): X=140+i*205;yy=1080+18*sin(pi*G/BP+i);p.ln((X-20,yy-120),(X-46,690+b*.6+30*rn(i)),w=6);p.ln((X+20,yy-120),(X+46,690+b*.6+30*rn(i,3)),w=6);hand(p,X-46,686+b*.6+30*rn(i),-1.57);hand(p,X+46,686+b*.6+30*rn(i,3),-1.57);head(p,X,yy-170,.2,('open','grin')[i%2],'up',('man','kid','none')[i%3],t+i,.9)
    LAKK(p,G,960,150,190,'CROWD SURF!')
@S(126)
def a(p,t,T,G):
    rays(p,G,960,500,.33);floor(p,G,900);L=lambda s=0:dict(L=(-125,-120-40*sw(G)),R=(125,-120+40*sw(G)));kaaki(p,250,905,.82,G,am=1.4,f=.3,m='grin',**L());dada(p,560,905,.82,G,am=1.4,f=.3,m='grin',**L());guy(p,1360,905,.82,G,am=1.4,f=.3,m='grin',shades=1,**L());kaaki(p,1670,905,.82,G,am=1.4,col=GRN,f=.3,m='open',**L());girl(p,960,915,.95,G,am=1.5,f=.3*sw(G),m='grin',shades=1);LAKK(p,G,960,110,190,'OHH LAKK!');conf(p,t,24)
@S(129)
def a(p,t,T,G):
    gl(p,120,1800);q=G<132.2;p.el(1600,250,110,fill=ORG,w=5);[p.ln((1600+140*cos(a_),250+140*sin(a_)),(1600+180*cos(a_),250+180*sin(a_)),w=5) for a_ in[i*pi/6 for i in range(12)]]
    for i,(x,hr) in enumerate(((330,'man'),(640,'none'),(1400,'man'),(1690,'boss'))): head(p,x-120*(1 if x<900 else -1),848,.2,'o',None,hr,t+i,.62,-1.4 if x<900 else 1.4,0,1);s=1 if x<900 else -1;p.ln((x-72*s,856),(x+60*s,866),w=6);p.ln((x+60*s,866),(x+170*s,888),w=6);p.ln((x+60*s,866),(x+160*s,868),w=6);[T for T in (p.tx('z',x-120*s+30+j*28,770-((t*60+j*46)%130),44+j*10,K,halo=0) for j in range(2))]
    girl(p,980,900,1.05,G,am=1.2 if q else 0,f=.3,m='grin',shades=1,**({} if q else dict(L=(-40,205),R=(60,130))));T_(p,'5 AM',1330,500,120,t,.3,K);LAKK(p,G if q else 0.6,440,300,150,'STILL LAKK!') if t<2.9 else T_(p,'OHH LAKK!',450,300,180,t,2.9)

# ================= 9:16 framing: each shot is re-framed (one view, or two views stacked) and its captions are set big in their own places
import ink as _I
_T,_L=T_,LAKK;CALL=[];PAN=0
def T_(p,s,x,y,z,t,t0=0,col=RED,r=-.03,h=1): CALL.append(lambda X,Y,Z,W:_T(p,s,X,Y,fit(s,Z,W),t,t0,col,r,h))
def LAKK(p,G,x,y,z,s='LAKK!',col=RED,r=-.05): CALL.append(lambda X,Y,Z,W:_L(p,G,X,Y,fit(s,Z,W/1.12),s,col,r))
def fit(s,Z,W):
    f=_I.font('caveat-brush-latin-400');return min(Z,W*f[3]/sum(f[2][f[0].get(ord(c),'space')][0] for c in s))
val=lambda v,t:v(t) if callable(v) else v
A1=(540,330,210,940);A2=(540,520,190,900)          # caption places: x,y,biggest size,widest
HK=[(300,330,230,470),(780,480,230,470)]           # LAKK .. LAKK
def one(cx,w,Y=1500,ext=None): return [(cx,w,Y,None,None,ext)]
def two(a,b,m,wa=1350,wb=1350,Ya=985,Yb=1620): return [(a,wa,Ya,(None,m),(0,1012),None),(b,wb,Yb,(m,None),(1012,1920),None)]
LAY={0:(one(960,1000,1400),[]),
3:(one(960,1090),[(290,400,210,440),(790,560,210,440)]),6:(one(960,760,1560),[(540,1130,330,1000)]),9:(two(475,1300,850),[(540,300,210,900)]),
11.1:(one(960,1010),[A1]*2),13.3:(one(980,960,1430),[A1]*2),14.5:(one(975,1180,1480),[A1]*2),16.15:(one(955,900,1180),[(540,1380,200,900),(540,1570,200,900)]),
17.5:(one(960,1180),[A1]),19.35:(one(960,900),[(540,290,200,940),(540,460,170,900)]),20.9:(one(1075,1240),[A1]),22.4:(one(950,980),[(540,290,220,900),(540,470,140,900)]),
24:(one(960,1000,1430),HK),27:(one(735,1000),[A1,A2]),30:(one(960,1110),[(540,270,150,900),(290,440,200,440),(790,440,200,440)]),33:(one(720,1050),[(540,510,170,900),(540,310,200,900)]),
36:(two(620,1400,1090),[(540,1150,160,800),(540,1290,160,600)]),39:(one(960,1160,1330,(360,1560,1090,(.28,.27,.32))),[(300,360,190,460),(770,540,190,460)]),
42:(two(560,1360,960),[(190,1040,210,300),(540,280,180,800),(890,1050,170,330)]),45:(one(765,1030),[A1]),47.8:(one(930,1180),[A1]),
50.65:(one(960,1070,1440),[(290,250,130,460),(800,250,170,420),(540,430,150,940)]),53.75:(one(960,920),[A1]*2),56.75:(one(880,1310),[(290,420,200,440),(790,420,200,440)]),
59.7:(one(lambda t:440+230*t,1010,1450),[A1]),62.7:(one(890,1160),[A1]),65.75:(two(730,1440,1180),[(540,250,180,900),(230,1130,170,400)]),
67.36:([(500,1250,960,(None,1140),(0,1100),None),(1500,1350,1590,None,(1090,1920),None)],[(230,700,90,250),(540,640,90,250),(850,700,90,250),(540,380,200,960)]),68.7:(two(600,1500,1140,1300,1250,860,1620),[(540,260,190,940)]*2),
71.6:(one(1030,1430,1350),[A1]),73.4:(one(960,1310),[A1]),74.87:(one(1040,1370),[A1]*2),76.35:(two(640,1330,1040),[(540,260,190,900)]*2),
77.93:(one(985,1330),[A1]*2),80.7:(one(1050,1370),[A1]),82.2:(one(950,1130,1250,(340,1580,1105,BRN)),[(540,290,230,900),(540,470,160,800)]),
84:(one(960,1500,1420),[A1]),87:(two(620,1360,1060),[(540,270,170,900),(540,440,170,800),(190,1130,190,330)]),90:(two(560,1240,1000,1450,1450,985,1650),[(540,270,190,900),(180,560,160,300),(900,1560,160,300)]),
93:(one(lambda t:885+90*t,1430),[A1]),96:(one(960,lambda t:900 if t<1.85 else 1350),[A1]*2),99.4:(one(995,1430),[A1]),101.8:(one(960,1570,1350),[A1]),
103.35:(one(790,1180,1420),[(540,360,200,960)]),105:(one(960,940),[(300,280,190,480),(760,430,170,560),(890,1160,200,330)]),
108:(one(960,1060,1430),HK),111:(one(1010,1250),[A1]),114:(one(lambda t:340+190*t,1160),[A1]),117:(one(925,1190),[A1]*2),
120:(one(960,900,1370),[(540,290,190,900),(910,970,170,280)]),123:(one(lambda t:600+220*t,1010,1420),[A1]),126:(one(960,1690,1400),[A1]),129:(one(1100,1290),[(880,1200,150,300),(540,360,200,940),(540,360,200,940)][:2])}
def reframe(i,t0,f):
    P,C=LAY[round(t0,2)]
    def g(p,t,T):
        c=p.c
        for n,(cx,w,Y,xr,yr,ext) in enumerate(P):
            global PAN;PAN=n;CALL.clear();k=1080/val(w,t);c.save()
            if yr: c.rectangle(-200,yr[0]-(400 if n==0 else 0),1480,yr[1]-yr[0]+400);c.clip()
            c.translate(540,Y);c.scale(k,k);c.translate(-val(cx,t),-900)
            if xr: a,b=xr;a=-9000 if a is None else a;b=9000 if b is None else b;c.rectangle(a,-3000,b-a,8000);c.clip()
            f(p,t,T)
            if ext: a,b,y,col=ext;c.set_source_rgb(*col);c.rectangle(a+4,y-8,b-a-8,3000);c.fill()
            c.restore()
        L=list(CALL)
        for q,h in enumerate(L): h(*C[min(q,len(C)-1)]) if C else None
    return g
assert len(LAY)==len(props.SH) and all(round(a[0],2) in LAY for a in props.SH),[a[0] for a in props.SH if round(a[0],2) not in LAY]
props.SH[:]=[(a[0],reframe(i,a[0],a[1]),a[2]) for i,a in enumerate(props.SH)]

OFF=77.93;_b,_f,_D=back,front,DARK
back=lambda p,T,i:_b(p,T+OFF,i)
front=lambda p,T,i:_f(p,T+OFF,i)
DARK=lambda T:_D(T+OFF)
def card(p,t,T):
    G=93+t-.057;CALL.clear();c=p.c;c.save();c.translate(540,1560);c.scale(1.05,1.05);c.translate(-960,-900)
    rays(p,G,960,560,.4);ball(p,960,-420,120,t);girl(p,960,900,.95,G,am=1.6,f=.35*sw(G),m='grin',shades=1,col=RED);conf(p,t+2,40);c.restore()
    _L(p,G,540,480,fit('OHH LAKK!',330,900),'OHH LAKK!');_T(p,'KAATIL X R GUN',540,690,fit('KAATIL X R GUN',150,860),t,.4,K)
props.SH[:]=[(max(0,round(a[0]-OFF,3)),a[1],a[2]) for a in props.SH if 77.9<a[0]<92.9]+[(round(93-OFF,3),card,())]

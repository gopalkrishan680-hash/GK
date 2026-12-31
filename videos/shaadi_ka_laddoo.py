from props import *
SIZE=(1080,1920);DUR=60.4
Y=1400;LAD=(.96,.68,.24);WD=(.80,.70,.58);GRY=(.80,.81,.80)
def g(p,a=70,b=1010,y=Y): gl(p,a,b,y+2)
def ladd(p,x,y,r,bite=0):
    p.el(x,y,r,r*.96,fill=LAD,w=5)
    for i in range(int(22 if r>60 else 10)):
        a=i*2.4;q=r*.82*math.sqrt((i+.5)/(22 if r>60 else 10));p.arc(x+q*cos(a),y+q*sin(a),r*.085,.3+i,3.6+i,3 if r>60 else 2.4)
    if bite:
        for a in(-.75,-.35,.02): p.dot(x+r*1.0*cos(a),y+r*1.0*sin(a),r*.30,col=CR)
        p.cv(*[(x+r*q*cos(a),y+r*q*sin(a)) for a,q in((-1.03,.97),(-.88,.74),(-.62,.80),(-.54,.88),(-.42,.70),(-.2,.75),(-.15,.86),(0,.70),(.18,.78),(.30,.97))],w=4.6)
def plate(p,x,y,r): p.bl((x-r,y),(x-r*.5,y+r*.2),(x+r*.5,y+r*.2),(x+r,y),(x,y+8),fill=WHT);p.el(x,y,r,r*.10,fill=WHT)
def halo(p,P,k=1.2,t=0): x,y=P['H'];p.el(x,y-HR*k-62+4*sin(t*5),62*k,15*k,fill=GLD,w=5);p.el(x,y-HR*k-62+4*sin(t*5),42*k,7*k,fill=CR,w=3)
def nev(p,t,t0,x=540,y=360,z=210,r=-.06,s='NEVER!'):
    if t>t0: q=pop(t,t0,.22);p.tx(s,x+5*sin(t*31)*max(0,1-(t-t0)*3),y,z*q,RED,r);(p.cv((x-z*1.25,y+z*.44),(x,y+z*.36),(x+z*1.25,y+z*.38),w=9,col=RED) if q>.9 else None)
def hrt(p,x,y,k): 
    if k>.05: heart(p,x,y,k)
def case(p,x,y,k=1,r=0,f=WD):
    with p.at(x,y,k,r): p.arc(0,-116,26,pi,2*pi,5,28);p.pg((-90,-116),(90,-116),(90,0),(-90,0),fill=f);p.ln((-56,-114),(-56,-2),w=3.4);p.ln((56,-114),(56,-2),w=3.4)
def tears(p,x,y,t,s=1):
    for q in(-1,1):
        for i in range(6): u=(t*1.7+i/6+.08*q)%1;X=x+q*(60+190*u)*s;Z=y+(-150*sin(pi*min(1,u*1.2))+230*u*u)*s;p.bl((X,Z-17),(X+10,Z+5),(X,Z+15),(X-10,Z+5),fill=BLU,w=3)
def pin(p,x,y,r,k=1):
    with p.at(x,y,k,r): p.pg((-150,-9),(150,-9),(150,9),(-150,9),fill=WD);p.pg((-100,-25),(100,-25),(100,25),(-100,25),fill=WD)
def door(p,x,y,h=640,w=300): p.pg((x-w/2-24,y),(x-w/2-24,y-h-24),(x+w/2+24,y-h-24),(x+w/2+24,y));p.pg((x-w/2,y),(x-w/2,y-h),(x+w/2,y-h),(x+w/2,y),fill=(.55,.42,.32))
def flower(p,x,y,r,c): [p.el(x+r*.7*cos(a*1.257),y+r*.7*sin(a*1.257),r*.55,fill=c,w=2.6) for a in range(5)];p.dot(x,y,r*.35,col=GLD)

@sh(0,(.42,'thud',.2),(.75,'ding',.12),(1.0,'spark',.08))
def a(p,t,T):
    y=mx(150,820,min(1,t/.42)**2)-(60*abs(sin((t-.42)*9))*math.exp(-(t-.42)*4) if t>.42 else 0)
    p.pg((250,1190),(830,1190),(790,1420),(290,1420),fill=WHT);p.cv((250,1190),(330,1250),(420,1195),(540,1256),(660,1195),(750,1250),(830,1190),w=4);plate(p,540,1100,330)
    ladd(p,540,y,250);
    if t>.6: [mk(p,540,820,300,a_,3,.16,46+14*sin(t*8+i),6) for i,a_ in enumerate((-2.6,-1.57,-.54))]
@sh(1.7,(.1,'step',.2),(.45,'step',.2),(.8,'step',.2),(1.15,'pop',.14))
def a(p,t,T):
    g(p);p.pg((700,1130),(1000,1130),(1000,1155),(700,1155));p.ln((730,1155),(724,Y));p.ln((972,1155),(978,Y));plate(p,850,1100,130);ladd(p,850,1000,96)
    s=t<1.05;x=250+190*min(t,1.05);P=fig(p,x,Y,1.2,t=t,f=1,wk=t*1.35 if s else None,m='smile' if s else 'open',br='up',R=None if s else (130,-20),lean=0 if s else .1)
    if not s: mk(p,850,1000,120,-pi/2,5,.45,30,5);p.tx('?',300,470,230*pop(t,1.1),RED,.1)
@sh(3.2,(.8,'boing',.08),(1.7,'tk',.14),(1.9,'tk',.14))
def a(p,t,T):
    g(p);q=.22*sin(t*8);fig(p,290,Y,1.1,t=t,f=.9,m='open',br='up',R=(130,-40+16*sin(t*6)))
    P=fig(p,790,Y,1.1,d=-1,t=t,f=.45+q*1.6,tie=1,m='worry',br='sad',L=(-150+20*sin(t*9),-60),R=(150-20*sin(t*9),-60),aL=-1.9,aR=-1.2);sweat(p,*P['H'],t)
    p.tx("DON'T ASK!",540,420,190*pop(t,.8),RED,-.04) if t>.8 else None
@sh(5.95,(.9,'crack',.2),(1.0,'pop',.16),(1.35,'clank',.1))
def a(p,t,T):
    o=e3((t-.85)/.45);r=250
    if o<.02: ladd(p,540+9*sin(t*40)*(t>.5),900,r)
    else:
        for s in(-1,1):
            cx=540+s*(20+205*o);b=[(cx+s*r*sin(a_*pi/24),900-r*cos(a_*pi/24)) for a_ in range(25)];p.pg(*b,fill=LAD,w=5)
            for i in range(9): a_=.35+i*.3;q=r*(.86 if i%2 else .62);p.arc(cx+s*q*sin(a_),900-q*cos(a_),17,.3+i,3.6+i,3)
        hrt(p,425,900-14*sin(t*5),2.1*pop(t,1.05))
        k=pop(t,1.3)
        if k>.05: p.el(655,850,66*k,66*k,fill=K)
        [p.el(640+i*-5,926+i*36,13,24,fill=GRY,w=4.5,r=.5*(-1)**i) for i in range(5)] if k>.8 else None;p.arc(632,826,22,pi,1.5*pi,5,col=WHT) if k>.8 else None
    p.tx('LOVE',290,1290,130*pop(t,1.2),RED) if t>1.2 else None
    p.tx('TROUBLE',770,1290,130*pop(t,1.5)) if t>1.5 else None
@sh(8.55,(.3,'sip',.1),(1.2,'water',.05))
def a(p,t,T):
    g(p);b=5*sin(t*5);P=fig(p,330,Y,1.2,t=t,f=1,m='open',br='up',L=(178,-150+b),R=(180,-20-b),aL=-1.4,aR=-1.4,lean=.13)
    x,y=P['H']
    for i in range(3): u=(t*.9+i/3)%1;p.bl((x+78,y+62+u*330-14),(x+86,y+62+u*330+4),(x+78,y+62+u*330+14),(x+70,y+62+u*330+4),fill=BLU,w=3)
    p.pg((568,Y),(568,520),(590,520),(590,Y),fill=BLU);p.pg((540,520),(1010,520),(1010,440),(540,440),fill=RED);p.tx('SWEETS',775,482,84,WHT,halo=0);p.ln((1000,520),(1000,Y));p.ln((590,1130),(1000,1130),w=6)
    plate(p,800,1090,150);ladd(p,800,968,118);mk(p,800,968,140,-pi/2,5,.5,26+8*sin(t*7),5)
@sh(11.2,(.2,'tk',.1),(1.55,'sad',.13),(.3,'clank',.1))
def a(p,t,T):
    g(p);q=t>1.4;P=fig(p,420,Y,1.2,t=t,f=.6,tie=1,m='grin' if not q else 'worry',br='sad' if q else 'up',L=(-40,212) if not q else (30,120),R=(110,-20) if not q else (64,132),bL=1 if q else None,over=1 if q else 0,lean=.1 if q else 0,feet=[(-48,0),(50,0)])
    if q: sweat(p,*P['H'],t);p.cv((P['S'][0]+20,1010),(P['S'][0]+60,1000),(P['S'][0]+30,1024),(P['S'][0]+70,1030),w=4)
    ladd(p,*( (P['R'][0]+66,P['R'][1]-50) if not q else (800,1300)),94,1)
    p.el(880,1040-0*t,0.1,.1) if 0 else None
    [p.el(200+i*-22,1392-6*abs(sin(i)),16,10,fill=GRY,w=4) for i in range(1)];p.el(170,1330,66,66,fill=K);p.arc(150,1306,24,pi,1.5*pi,5,col=WHT);[p.el(246+i*27,1384,17,10,fill=GRY,w=4) for i in range(4)]
    p.tx('REGRET',600,440,210*pop(t,1.5),RED,-.05) if q else None
@sh(13.95,(.4,'pop',.14),(.8,'pop',.12),(1.2,'chime',.08))
def a(p,t,T):
    g(p);P=fig(p,300,Y,1.15,t=t,f=1,tie=1,m='smile',br='up',hip=146,feet=[(-150,0),(130,0)],kn=[-1,-1],R=(178,-70),hR='f');x,y=P['R'];p.cv((x,y+20),(x+8,y-50),(x+4,y-90),w=5,col=(.2,.45,.25));p.el(x+4,y-108,26,24,fill=RED);p.arc(x+4,y-110,12,0,4.4,3)
    fig(p,780,Y,1.12,d=-1,t=t,f=.8,hair='woman',m='smile',shut=t>1.1,L=(26,28),R=(52,30),over=1)
    for i in range(6): u=(t*.55+abs(sin(i*7.7)*91)%1)%1;hrt(p,470+(i*97)%250+18*sin(t*4+i),760-430*u,(.6+.5*(i%3)/2)*min(1,u*6)*min(1,(1-u)*5))
@sh(16.3,*[(.1+.15*i,'tk',.13) for i in range(10)],(1.85,'buzz',.08))
def a(p,t,T):
    cx,cy,r=540,780,320;A=11*(1-(1-cl(t/1.8))**2.4)+.42
    p.pg((cx-26,cy),(cx+26,cy),(cx+90,Y),(cx-90,Y));p.el(cx,cy,r,fill=WHT,w=6)
    for i in range(6):
        a0=A+i*pi/3;p.pg((cx,cy),*[(cx+r*cos(a0+j*pi/12),cy+r*sin(a0+j*pi/12)) for j in range(5)],fill=(RED,CR,GLD,CR,BLU,CR)[i],w=4)
    for i in range(6):
        a0=A+(i+.5)*pi/3;x,y=cx+200*cos(a0),cy+200*sin(a0)
        if i%2: hrt(p,x,y,1.3)
        else: p.tx('X',x,y,110,K,halo=0)
    p.el(cx,cy,30);p.pg((cx-32,cy-r-60),(cx+32,cy-r-60),(cx,cy-r+24),fill=K);g(p)
    p.tx('LUCK?',540,300,170*pop(t,.2),RED);fig(p,150,Y,.74,t=t,f=.8,tie=1,m='worry' if t<1.8 else 'o',br='up',L=(-40,-170) if t>1.8 else None,R=(26,-14),aR=-1.9,over=1)
@sh(18.95,(.1,'clank',.12),(1.35,'lock',.12),(1.6,'ding',.1))
def a(p,t,T):
    g(p);o=t>1.4;x=540 if not o else 540;fig(p,540,Y,1.0,t=t,f=.5*sin(t*2) if not o else .5,tie=0,m='sad' if not o else 'grin',br='sad' if not o else 'up',L=(-90,-30) if not o else (-150,-120),R=(90,-30) if not o else (150,-120),hL='f' if not o else 'o',hR='f' if not o else 'o')
    cage(p,540,Y,1.5,o)
    if not o: p.pg((500,1130),(580,1130),(580,1200),(500,1200),fill=GLD);p.arc(540,1130,26,pi,2*pi,6,34);p.dot(540,1160,8)
    else: mk(p,540,900,250,-pi/2,5,.35,40,6)
@sh(21.45,(.3,'spark',.09),(1.65,'thud',.16),(1.8,'chime',.1))
def a(p,t,T):
    u=min(1,(t/1.65))**2;y=mx(-160,800,u)
    p.ln((540,1100),(540,1560),w=8);p.cv((540,1180),(400,1230),(310,1420),w=7);p.cv((540,1180),(680,1230),(770,1420),w=7)
    with p.at(540,950,2.5): head(p,0,0,.12,'smile' if t<1.6 else 'grin','up','none',t,look=0)
    with p.at(540,y,1,.03*sin(t*6)):
        p.bl((-215,40),(-240,-60),(-150,-190),(0,-230),(150,-190),(240,-60),(215,40),(0,0),fill=RED,w=6);p.cv((-225,-40),(-60,-90),(140,-205),w=5);p.cv((-190,-130),(0,-70),(228,-30),w=5);p.cv((-215,40),(0,0),(215,40),w=5)
        p.bl((0,-215),(-50,-300),(-10,-350),(20,-300),(60,-340),(40,-260),fill=GLD);p.el(0,-120,34,40,fill=GLD);p.el(0,-120,14,18,fill=RED)
        for i in range(8):
            X=-205+i*58.6
            if 2<=i<=5: n=2
            else: n=7
            for j in range(n): flower(p,X+6*sin(t*3+j*.6+i),40+j*52-(0 if n>2 else 14),19,WHT if (i+j)%2 else GLD)
@sh(24.15,(.1,'pop',.12),(2.1,'thud',.2))
def a(p,t,T):
    g(p);q=t>2.1
    fig(p,250,Y,1.05,t=t,f=.9 if not q else .6,hair='woman',m='smile' if t<1.2 else ('flat' if not q else 'yell'),br='up' if t<1.2 else 'ang',R=(120,-110+14*sin(t*8)),L=(-40,205),hL='f')
    case(p,120,Y,1.05,f=RED);
    with p.at(790,0,1,0,-1): armchair(p,0,Y)
    P=fig(p,780,Y,1.05,d=-1,t=t,f=.8,tie=1,hip=205,feet=[(170,0),(212,0)],kn=[-1,-1],m='flat' if not q else 'smile',R=(120,70),L=(100,100),hR='f',shut=q);p.pg((P['R'][0]-34,P['R'][1]-16),(P['R'][0]+14,P['R'][1]-16),(P['R'][0]+14,P['R'][1]+10),(P['R'][0]-34,P['R'][1]+10),fill=K)
    if t<2.05:
        k=pop(t,.35);bub(p,380,470,210*k,140*k,(300,650))
        if k>.9: p.ln((230,530),(540,530),w=4);p.pg((290,528),(370,420),(450,528),fill=GRN);p.el(480,425,28,fill=GLD);p.cv((330,545),(380,560),(430,545),w=4,col=(.25,.45,.68))
    nev(p,t,2.1)
    if q: halo(p,P,1.05,t)
@sh(26.95,(.1,'chime',.1),(1.3,'boing',.09))
def a(p,t,T):
    g(p);P=None;w=20*sin(t*7);y=Y-40-16*sin(t*3)
    for s in(-1,1): p.bl((540+s*20,y-480),(540+s*170,y-690-w),(540+s*330,y-640-w),(540+s*310,y-520-w*.6),(540+s*230,y-430),(540+s*110,y-380),(540+s*20,y-400),fill=WHT)
    q=t>1.3;P=fig(p,540,y,1.2,t=t,f=.3,tie=1,m='smile' if not q else 'grin',br='up',shut=not q and t>.3,look=1 if q else 0,L=(20,60),R=(-10,66),over=1,bL=1,bR=-1);halo(p,P,1.2,t);[p.el(140+i*200,Y+14+10*(i%2),130,46,fill=WHT) for i in range(5)]
    x,z=P['H']
    if q: [p.bl((x+s*36,z-86),(x+s*62,z-150*pop(t,1.3)-0),(x+s*78,z-66),fill=RED) for s in(-1,1)]
@sh(29.3,(.3,'water',.09),(1.2,'water',.09),(2.05,'thud',.2))
def a(p,t,T):
    q=t>2.05;h=e3(t/2.2)*430;g(p);fig(p,300,Y,1.1,t=t,f=.25,hair='woman',m='cry',br='sad',L=(-52,-20),R=(56,-20),over=1) if 0 else None
    P=fig(p,310,Y,1.1,t=t,f=.3,hair='woman',m='cry',br='sad',L=(-60,150),R=(60,150));tears(p,*P['H'],t,1.1)
    M=fig(p,810,Y,1.1,d=-1,t=t,f=.7 if not q else .3,tie=1,m='worry' if not q else 'grin',br='up',R=(90,-150),hR='f',L=(-40,200));umbrella(p,M['R'][0],430 if not q else 560,.66,M['R'][1]) if 1 else None
    c=p.c;S=[(-80,2000)]+[(-80+i*124,Y-h+13*sin(t*6+i*1.4)) for i in range(11)]+[(1160,2000)]
    p.s(S,0,K,BLU,True,False,a=.72);p.cv(*S[1:-1],w=5);[p.cv((150+i*260,Y-h+80+i%2*60),(190+i*260,Y-h+68+i%2*60),(230+i*260,Y-h+80+i%2*60),w=3) for i in range(4)] if h>150 else None
    nev(p,t,2.05,y=310,z=200)
@sh(32.0,(.75,'thud',.22),(1.0,'whoosh',.12),(1.5,'thud',.16),(1.95,'ding',.1))
def a(p,t,T):
    g(p);door(p,230,Y,820,330);k=e3((t-.55)/.15)*(1-e3((t-1.1)/.3));fig(p,240,Y,1.1,t=t,f=1,hair='woman',m='yell',br='ang',R=(150,-90) if t>1.2 else (80,60),hR='pt' if t>1.2 else 'f',feet=[(-14,0),(mx(16,190,k),-190*k)],lean=-.1*k)
    u=cl((t-.65)/.8)
    if u<=0: fig(p,560,Y,1.0,d=-1,t=t,f=.7,tie=1,m='worry',br='sad',L=(-120,-30),R=(120,-30))
    elif u<1:
        X,Z=mx(560,790,u),Y-250-330*sin(pi*u)
        with p.at(X,Z,1,.2+u*6.0): fig(p,0,300,.9,t=t,f=.6,tie=1,m='yell',br='sad',L=(-140,-120),R=(150,-100),feet=[(-120,-60),(130,-40)])
    else:
        P=fig(p,800,Y,1.0,t=t,f=.4,tie=1,hip=40,feet=[(-170,0),(190,0)],kn=[1,-1],m='grin',br='sad',L=(-120,170),R=(100,-120));halo(p,P,1,t);[p.ln((P['H'][0]-120-20*i,P['H'][1]-70+i*60),(P['H'][0]-150-20*i,P['H'][1]-76+i*60),w=4) for i in range(3)]
    v=cl((t-1.25)/.5);case(p,mx(400,570,v),Y-500*sin(pi*v),.9,v*6.28) if v>0 else None
    nev(p,t,1.95,600,330)
@sh(34.75,*[(.05+.16*i,'step',.15) for i in range(10)],(1.15,'clank',.2),(1.85,'ding',.1))
def a(p,t,T):
    g(p,20,1060);q=t>1.8
    if not q:
        x=450+85*t;W=fig(p,x-330,Y,1.05,t=t,f=1,hair='woman',wk=t*2.3,lean=.2,m='yell',br='ang',R=(172,-130+30*sin(t*9)),hR='f',L=(-60,130));pin(p,W['R'][0]+36,W['R'][1]-74,-1.15+.15*sin(t*9),.8)
        P=fig(p,x+230,Y,1.05,t=t,f=1,tie=1,wk=t*2.4+.3,lean=.24,m='yell',br='sad',L=(165,20+30*sin(t*12)),R=(175,-10-30*sin(t*12)));sweat(p,*P['H'],t);[p.ln((60,820+i*110),(150-30*i%50,820+i*110),w=4) for i in range(3)]
    else:
        fig(p,190,Y,.95,t=t,f=.9,hair='woman',m='smile',br='ang',L=(-30,200),R=(110,30),hR='f');pin(p,300,1000,-1.2,.8);P=fig(p,660,Y,1.2,t=t,f=.35,tie=1,m='grin',br='sad',L=(-60,130),R=(140,-80),bL=1);x,y=P['H'];p.pg((x-84,y-54),(x+72,y-76),(x+84,y-42),(x-90,y-20),fill=WHT);p.ln((x+30,y-58),(x+50,y-32),w=4,col=RED);p.ln((x+52,y-60),(x+28,y-32),w=4,col=RED);p.bl((x-50,y-80),(x-44,y-122),(x-8,y-128),(x+4,y-86),fill=(.94,.70,.70))
        for i in range(4): a_=t*4+i*pi/2;X,Z=x+130*cos(a_),y-165+26*sin(a_);p.tx('*',X,Z+20,90,GLD,halo=0);mk(p,X,Z,4,a_,5,1.257,13,4)
    nev(p,t,1.85,600,350)
@sh(37.35,(.55,'creak',.12),(1.2,'creak',.12),(1.9,'tweet',.1))
def a(p,t,T):
    q=t>1.85;L=60+e3((t-.5)/1.5)*430
    with p.at(300,960,2.5): head(p,0,0,1,'smile' if not q else 'grin','up','man',t,look=0)
    p.ln((300,1155),(300,1480),w=9);p.cv((300,1230),(420,1330),(470,1480),w=7);p.pg((288,1165),(318,1165),(312,1200),(332,1400),(300,1450),(270,1400),(292,1200),fill=K)
    p.pg((484,925),(484+L,925+8*sin(t*5)),(490+L,962+8*sin(t*5)),(486,980),fill=(.93,.76,.62),w=5.5)
    if q:
        X=484+L-90;Z=922+8*sin(t*5);p.bl((X-60,Z-46),(X-20,Z-82),(X+36,Z-66),(X+20,Z-14),(X-20,Z-12),fill=BLU);p.el(X+36,Z-84,28,fill=BLU);p.dot(X+44,Z-90,5);p.pg((X+62,Z-92),(X+92,Z-82),(X+62,Z-74),fill=GLD,w=3);p.ln((X-4,Z-14),(X-4,Z),w=4);p.ln((X+12,Z-14),(X+12,Z),w=4);p.pg((X-56,Z-46),(X-104,Z-64),(X-92,Z-34),fill=BLU)
        p.el(300,690,130,30,fill=GLD,w=6);p.el(300,690,90,14,fill=CR,w=4)
    nev(p,t,1.88,560,420)
@sh(40.05,(.6,'tk',.24),(.9,'boing',.07),(1.85,'ding',.12))
def a(p,t,T):
    q=t>1.85
    if t<.6: p.ln((540,0),(540,300),w=5);bulb(p,540,340,1.8,1);g(p);fig(p,540,Y,1.15,t=t,f=.3,tie=1);return
    p.c.set_source_rgb(.09,.08,.10);p.c.rectangle(-200,-200,1500,2400);p.c.fill()
    def eyes(x,y,r,s=0,bl=0):
        for d in(-1,1):
            if bl: p.arc(x+d*r*1.25,y,r,.2,pi-.2,5,col=CR)
            else: p.el(x+d*r*1.25,y,r,r*1.15,fill=CR,w=0);p.dot(x+d*r*1.25+s*r*.45,y+4,r*.45)
    if not q:
        eyes(330,820,44,sin(t*5));eyes(750,900,38,-sin(t*5),(t%1.1)>.95);p.bl((120,1420),(90,1330),(150,1300),(160,1250),(190,1290),(230,1290),(250,1250),(262,1310),(300,1400),(270,1425),fill=(.2,.19,.22),w=0);eyes(208,1325,15,1)
        p.tx('?',540,520,190*pop(t,.9),CR,.1*sin(t*5),halo=0) if t>.9 else None
    else:
        c=p.c;c.set_source_rgba(.97,.80,.40,.30);c.arc(540,1010,430+10*sin(t*20),0,7);c.fill();c.set_source_rgba(.98,.86,.55,.55);c.arc(540,1010,320+8*sin(t*23),0,7);c.fill()
        head(p,540,940,.2,'grin','up','man',t,2.0);p.pg((655,1190),(725,1190),(725,1400),(655,1400),fill=WHT);flame(p,690,1180,1.3,t);hand(p,660,1330,0,'f',1.7)
        c.save();p.tx('NEVER!',540,470,210*pop(t,1.85,.22),RED,-.06,halo=0) if 0 else p.tx('NEVER!',540,430,210*pop(t,1.85,.22),(1,.42,.36),-.06,halo=0);c.restore()
@sh(42.8,(.2,'chime',.12),(1.65,'ding',.12))
def a(p,t,T):
    g(p);q=t>1.65;o=e3(t/.6);b=8*sin(t*2.5)
    for i,(x,y,r) in enumerate(((300,330,90),(430,280,120),(580,300,125),(730,300,115),(850,340,80))): p.el(x,y,r,r*.7,fill=WHT)
    p.bl((300,350),(440,390),(640,390),(850,350),(740,300),(400,300),fill=WHT,w=0)
    for i in(-1,0,1): p.ln((540+i*170,460),(540+i*300,900),w=3.4,col=GLD)
    P=fig(p,400,Y,1.2,t=t,f=.95 if not q else .7,m='worry' if not q else 'smile',br='sad' if not q else 'up',tie=1,hip=146,feet=[(-150,0),(130,0)],kn=[-1,-1],L=(150,-150),R=(158,-150),aL=-1,aR=-1.0,nod=-.16);x,y=P['R']
    hy=mx(560,y+34,o)
    X=x+22;Z=hy-120
    for q_,l in((62,96),(24,118),(-14,122)): p.bl((X+q_-19,Z),(X+q_-21,Z+l-14),(X+q_,Z+l+6),(X+q_+21,Z+l-14),(X+q_+19,Z),fill=WHT)
    p.bl((X-50,Z-70),(X-92,Z-10),(X-98,Z+50),(X-74,Z+64),(X-52,Z+20),(X-20,Z+4),fill=WHT)
    p.bl((X-46,Z-110),(X-54,Z-30),(X-36,Z+22),(X+20,Z+30),(X+76,Z+20),(X+88,Z-40),(X+56,Z-110),fill=WHT)
    p.pg((X-74,330),(X+84,330),(X+72,Z-96),(X-62,Z-96),fill=BLU);p.pg((X-74,Z-130),(X+84,Z-130),(X+84,Z-92),(X-74,Z-92),fill=WHT);hand(p,x+20,y+4,-.9,'f',1.3)
    p.tx("DON'T LEAVE",780,1090,104*pop(t,.5)) if t>.5 and not q else None
    if q: hrt(p,790,1000,2.4*pop(t,1.65)*(1+.08*sin(t*9)))
@sh(45.15,(.1,'flip',.14),(.5,'flip',.12),(1.95,'ding',.1))
def a(p,t,T):
    g(p);q=t>1.95;P=fig(p,300,Y,1.15,t=t,f=.7,tie=1,m='smile',br='up',R=(190,-160),hR='f',L=(26,30),bL=1,over=1);x,y=P['R'];h=e3(t/.9)*560
    p.pg((x-6,y),(x+430,y),(x+430,y+h),(x-6,y+h),fill=WHT);p.pg((x-24,y-24),(x+450,y-24),(x+450,y+14),(x-24,y+14),fill=WD);p.el(x+212,y+h+16,226,22,fill=WHT)
    if h>120: p.tx('THANK YOU',x+212,y+76,92,RED,halo=0)
    for i in range(6):
        if h>170+i*62: hrt(p,x+46,y+150+i*62,.55);p.cv((x+88,y+152+i*62),(x+200,y+146+i*62),(x+(390 if i%2 else 330),y+154+i*62),w=3.6)
    hand(p,x,y-8,-1.2,'f',1.15);p.tx("NEVER FORGET",560,400,150*pop(t,1.95,.25),RED,-.04) if q else None
@sh(47.95,(.95,'pop',.2),(1.15,'crack',.25),(1.15,'thud',.25),(1.8,'ding',.1))
def a(p,t,T):
    g(p);q=t>1.75;b=1.1<t<1.75
    p.pg((640,Y),(640,1090),(940,1090),(940,Y));p.bl((700,1090),(700,1040),(880,1040),(880,1090),fill=RED) if t<.95 else p.bl((700,1090),(700,1070),(880,1070),(880,1090),fill=RED)
    if not q:
        with p.at(800,600,1,.03): p.pg((-190,-90),(190,-90),(190,90),(-190,90),fill=GLD);p.tx("DON'T",0,-36,92,K,halo=0);p.tx('TOUCH',0,42,92,RED,halo=0)
        P=fig(p,470,Y,1.15,t=t,f=1,tie=1,m='smile' if t<1.1 else 'o',br='up',R=(mx(130,196,e3((t-.5)/.4)),mx(20,150,e3((t-.5)/.4))),hR='pt',aR=.8,lean=.12,shut=0)
    if b:
        k=e3((t-1.1)/.2);p.s([(680+(360 if i%2 else 205)*k*cos(i*pi/9),950+(380 if i%2 else 215)*k*sin(i*pi/9)) for i in range(18)],6,K,GLD,True,False);p.tx('BOOM!',680,950,150*k+1,RED,-.08,halo=0)
    if q:
        P=fig(p,360,Y,1.15,t=t,f=.4,tie=1,m='grin',br='up',L=(-130,60),R=(130,60),aL=-2.6,aR=-.5,bL=-1,bR=1);x,y=P['H'];[p.cv((x-60+i*20,y-70),(x-90+i*30,y-120),(x-110+i*38+4*sin(t*20+i),y-150-20*(i%2)),w=5) for i in range(7)];[p.dot(x+a_,y+c_,r_,r_*.7,col=(.35,.32,.30)) for a_,c_,r_ in((-44,24,16),(52,-46,13),(-30,-52,11))]
        for i in range(4): u=(t*.7+i/4)%1;p.el(790+30*sin(i*3+t*2),1030-330*u,30+44*u,26+36*u,fill=GRY,w=3.6)
        nev(p,t,1.75)
@sh(50.5,(.5,'step',.15),(.85,'step',.15),(1.3,'thud',.25),(1.8,'ding',.1))
def a(p,t,T):
    g(p);q=t>1.75;d=e3((t-1.2)/.12)
    P=fig(p,170,Y,.98,t=t,f=.9 if not q else .3,tie=1,m='smile' if not q else 'grin',br='ang' if not q else 'up',R=(110,60) if not q else (110,-100),hR='f' if not q else 'o',L=(60,90) if not q else (-60,150))
    x=mx(1060,770,e3(t/1.1));ladd(p,650,1352,46) if d<.9 else None
    if d<.95: fig(p,x,Y,.8,d=-1,t=t,f=1,m='open',br='up',wk=t*1.6 if t<1.1 else None,R=(150,150),lean=.12)
    by=mx(720,Y,d)
    if d<.5: p.ln(P['R'],(400,110),(750,110),(750,by-553),w=3.6);p.el(400,122,24);p.el(750,116,24)
    p.pg((520,by),(520,by-553),(980,by-553),(980,by),fill=WD,w=6);p.ln((520,by-430),(980,by-430),w=4);p.tx('TRAP',750,by-240,150,K,halo=0)
    if d<.5: None
    else:
        p.cv(P['R'],(P['R'][0]+60,1250),(P['R'][0]+110,1396),w=3.6) if not q else None
        if q: [mk(p,750+s*250,by-300,10,0 if s>0 else pi,3,.5,34+10*sin(t*20),5) for s in(-1,1)];halo(p,P,.98,t)
    nev(p,t,1.78,560,360,200)
@sh(53.1,(.3,'flut',.16),(.75,'flut',.16),(1.2,'coin',.14),(1.85,'ding',.1))
def a(p,t,T):
    g(p);q=t>1.8;P=fig(p,730,Y,1.1,d=-1,t=t,f=.8 if not q else .3,tie=1,hair='boss',m='smile' if not q else 'grin',look=-1 if not q else 0,br='up',L=(40,170),R=(140,190) if not q else (-0,60),hR='f' if not q else 'o',over=1 if q else 0)
    M=fig(p,190,Y,1.0,t=t,f=1,m='grin',R=(150,176),L=(-12,205),hR='f')
    u=e3((t-.2)/.9);p.pg((370,1080),(1000,1080),(1000,1110),(370,1110),fill=WD);p.pg((760,1110),(980,1110),(980,Y),(760,Y),fill=WD);p.ln((390,1110),(390,Y),w=6);p.el(870,1200,10,fill=K);p.ln((770,1250),(970,1250),w=3.4)
    if not q:
        for i in range(2): v=cl(u*1.2-i*.2);note(p,mx(380,570,v)+i*24,1050-i*22,.85,.06-.12*i,t)
    else: [note(p,560+i*105,1062-24*(i%2)-j*20,.8,.15*(-1)**(i+j),t+i) for i in range(4) for j in range(2)];halo(p,P,1.1,t)
    if q: [note(p,150+(abs(sin(i*7.7)*91)%1)*800,470+((t-1.8)*600+i*170)%560,.62,t*3+i,t) for i in ()]
    p.pg((430,1150),(720,1150),(720,1240),(430,1240),fill=WHT);p.tx('OFFICER',575,1197,70,K,halo=0)
    nev(p,t,1.82)
@sh(55.65,*[(.1+.14*i,'tk',.14) for i in range(12)],(1.9,'buzz',.16),(2.2,'crack',.2))
def a(p,t,T):
    g(p);q=t>1.9;P=fig(p,270,Y,1.1,t=t,f=.6,tie=1,m='smile' if not q else 'grin',br='up' if not q else 'sad',L=(-40,205),R=(130,120),hR='f');sweat(p,*P['H'],t,3)
    j=(14*sin(t*47) if q else 0);X=770+j
    p.cv(P['R'],(P['R'][0]+40,1250),(560,1290),(600,1180),w=5);p.pg((X-190,1300),(X-190,800),(X+190,800),(X+190,1300),fill=GRY,w=6);p.ln((X-150,1300),(X-160,Y),w=6);p.ln((X+150,1300),(X+160,Y),w=6);p.pg((X-155,840),(X+155,840),(X+155,1070),(X-155,1070),fill=WHT)
    A=(14+30*t) if not q else 100;p.ln(*[(X-145+i*14.5,955+A*(.5+.5*abs(sin(i*2.3)))*(-1)**i*(.35 if (i+int(t*12))%5 else 1.0)) for i in range(21)],w=4.6,col=RED)
    p.tx('LIE METER',X,1130,74,K,halo=0);[p.el(X-90+i*90,1230,26,fill=(RED if q and int(t*10+i)%2 else (GRN if i==0 else CR))) for i in range(3)]
    if q: [mk(p,X+s*150,790,10,-pi/2+s*.7,3,.4,60+20*sin(t*30),6) for s in(-1,1)];[p.el(X-60+i*60,760-70*((t*1.3+i/3)%1),24+20*((t*1.3+i/3)%1),fill=GRY,w=3.4) for i in range(3)]
    nev(p,t,1.92,y=380)
@sh(58.4,(.5,'boing',.1),(.95,'clank',.16))
def a(p,t,T):
    g(p);W=fig(p,800,Y,1.12,d=-1,t=t,f=.8,hair='woman',m='flat',br='ang',L=(24,90),R=(150,-80+30*sin(t*8)*(t>.7)),hR='f');pin(p,W['R'][0]-14,W['R'][1]-60,1.35+.15*sin(t*8)*(t>.7),.8)
    P=fig(p,330,Y,1.12,t=t,f=.2+.7*e3((t-.4)/.3),tie=1,m='grin' if t<.6 else 'worry',br='up' if t<.6 else 'sad',L=(20,60),R=(-6,66),bL=1,bR=-1,over=1);u=cl((t-.55)/.4)
    if u<=0: halo(p,P,1.12,t)
    else: sweat(p,*P['H'],t);p.el(mx(330,130,u),mx(P['H'][1]-150,Y-18,u*u),mx(70,66,u),17,fill=GLD,w=5);p.el(mx(330,130,u),mx(P['H'][1]-150,Y-18,u*u),46,8,fill=CR,w=3)
    p.tx('NEVER...?',540,400,190*pop(t,.75),RED,-.04) if t>.75 else None

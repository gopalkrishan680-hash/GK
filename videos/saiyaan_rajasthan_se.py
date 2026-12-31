from props import *
SIZE=(1920,1080);DUR=155.0
PNK=(.94,.58,.66);TAN=(.87,.73,.52);ORG=(.95,.62,.28);SND=(.95,.83,.60);PUR=(.62,.48,.72);WD=(.80,.70,.58);GRY=(.80,.81,.80);NIT=(.13,.14,.25);DGR=(.2,.45,.25)
def rn(i,s=7.7): return abs(sin(i*s+.3)*91.7)%1
def pagdi(p,P,k=1,col=RED,dy=0):
    x,y=P['H']
    with p.at(x,y+dy,k): p.bl((-84,-22),(-92,-62),(-50,-112),(10,-122),(66,-100),(90,-54),(82,-24),(0,-44),fill=col);p.cv((-86,-50),(-10,-66),(70,-104),w=3.4);p.cv((-56,-106),(0,-80),(88,-50),w=3.4);p.bl((-6,-116),(-24,-160),(4,-182),(16,-150),(12,-118),fill=GLD,w=3.6)
def tash(p,P,k=1,f=.6,d=1):
    x,y=P['H']
    with p.at(x,y,k,0,d): o=f*36;p.cv((o-46,6),(o-30,24),(o,16),(o+30,24),(o+48,4),w=9)
def her(p,x,gy=900,k=1,col=PNK,sw=0,veil=1,d=1,plain=0,**q):
    if veil:
        with p.at(x,gy,k,0,d): s=12*sin(q.get('t',0)*4);p.bl((20,-650),(-60,-640),(-108,-560),(-140+s,-400),(-170+s*2,-220),(-90+s,-236),(-40,-420),(10,-500),fill=col,a=1)
    P=fig(p,x,gy,k,d=d,hair='woman',**q)
    if not plain:
        with p.at(x,gy,k,0,d):
            w=180+abs(sw);b=[(w-i*w/4+sw*.3,-36+(12 if i%2 else 0)) for i in range(9)]
            p.s([(-30,-312),(30,-312),(80,-200)]+b+[(-80,-200)],4.6,K,col,True,False);p.cv(*[(u*.93,v-34) for u,v in b],w=5,col=GLD)
            [p.dot(mx(-1,1,(i+.5)/6)*(95+20*(i%2)),-130-30*(i%2),6,col=GLD) for i in range(6)]
            if veil: p.cv((-80,-560),(-70,-624),(-20,-656),(40,-640),w=13,col=col);p.cv((-88,-552),(-78,-630),(-20,-667),(46,-650),w=3)
    return P
def him(p,x,gy=900,k=1,pg_=0,**q):
    P=fig(p,x,gy,k,tie=1,**q)
    if pg_: pagdi(p,P,k*.95);tash(p,P,k*.9,q.get('f',.6),q.get('d',1))
    return P
def camel(p,x,y,k=1,d=1,t=0,go=1,sad=1):
    with p.at(x,y-6*abs(sin(t*5))*go,k,0,d):
        for i,(lx,c) in enumerate(((-120,0),(110,0),(-150,1),(80,1))): s=34*sin(t*5+i*pi/2*1.3)*go;p.pg((lx-14,-210),(lx+18,-210),(lx+10+s*.5,-100),(lx+10+s,0),(lx-12+s,0),(lx-10+s*.5,-100),fill=TAN,w=4)
        p.cv((-190,-280),(-225,-230),(-215,-170),w=4);p.ln((-215,-170),(-222,-150),w=7)
        p.bl((-190,-230),(-185,-300),(-120,-330),(-50,-420),(10,-440),(50,-400),(90,-320),(150,-290),(190,-330),(215,-430),(240,-490),(285,-480),(275,-400),(245,-280),(190,-200),(80,-180),(-100,-180),fill=TAN)
        p.bl((226,-478),(250,-522),(300,-520),(356,-494),(362,-466),(320,-452),(262,-452),fill=TAN);p.bl((244,-514),(236,-546),(262,-524),fill=TAN,w=3.4);p.dot(292,-496,6,8);p.ln((280,-510),(304,-506),w=3.4);p.cv((362,-474),(336,-468),(322,-474),w=3.4)
        if sad: p.bl((-80,-380),(-20,-446),(30,-440),(70,-370),(76,-270),(-84,-270),fill=RED);p.ln((-84,-296),(76,-296),w=5,col=GLD);[p.ln((-76+i*30,-270),(-76+i*30,-248),w=4,col=GLD) for i in range(6)]
def dunes(p,y=900,t=0): p.s([(-60,1140),(-60,y-60),(260,y-120),(620,y-30),(900,y-10),(1300,y-110),(1660,y-50),(1980,y-100),(1980,1140)],4.6,K,SND,True,True);p.cv((200,y+30),(500,y+70),(800,y+40),w=3);p.cv((1100,y+60),(1350,y+20),(1600,y+64),w=3)
def hawa(p,x,y,k=1,col=PNK,g=1):
    with p.at(x,y,k):
        L=[(420,0,150),(360,150,130),(270,280,120),(180,400,110)]
        for hw,b,h in L:
            p.pg((-hw,-b),(-hw,-b-h*g),(hw,-b-h*g),(hw,-b),fill=col);n=hw//45
            for i in range(-(n//2)*1,n//2+1):
                X=i*(2*hw/(n+1))
                if h*g>70: p.bl((X-20,-b-22),(X-20,-b-h*.55),(X,-b-h*.78),(X+20,-b-h*.55),(X+20,-b-22),fill=WHT,w=3.2);p.ln((X,-b-24),(X,-b-h*.7),w=2.2)
        for X,Y in((-390,150),(390,150),(-315,280),(315,280),(-225,400),(225,400),(0,510),(-110,510),(110,510)): p.bl((X-32,-Y*1),(X-26,-Y-34),(X,-Y-56),(X+26,-Y-34),(X+32,-Y),fill=GLD,w=3.6);p.ln((X,-Y-56),(X,-Y-84),w=3.4)
def fort(p,x,y,k=1,col=ORG):
    with p.at(x,y,k):
        p.pg((-460,0),(-460,-200),(460,-200),(460,0),fill=col);[p.pg((-460+i*66,-200),(-460+i*66,-228),(-426+i*66,-228),(-426+i*66,-200),fill=col,w=3.6) for i in range(14)]
        for X in(-460,460,-160,160): p.pg((X-56,0),(X-56,-300),(X+56,-300),(X+56,0),fill=col);p.bl((X-60,-300),(X-52,-360),(X,-400),(X+52,-360),(X+60,-300),fill=WHT);p.ln((X,-400),(X,-440));p.bl((X-15,-190),(X-15,-230),(X,-250),(X+15,-230),(X+15,-190),fill=K,w=2)
        p.bl((-70,0),(-70,-110),(0,-170),(70,-110),(70,0),fill=(.45,.3,.2))
def rose(p,x,y,k=1,r=0):
    with p.at(x,y,k,r): p.cv((0,10),(6,60),(0,130),w=5,col=DGR);p.bl((4,80),(34,56),(50,70),(26,90),fill=GRN,w=3);p.bl((-30,0),(-34,-30),(-10,-44),(12,-42),(34,-28),(30,2),(0,20),fill=RED);p.cv((-14,-24),(4,-32),(16,-16),(0,-6),(-8,-16),w=3)
def star(p,x,y,r,a=0,col=GLD,w=3.4): p.pg(*[(x+(r if i%2==0 else r*.45)*sin(a+i*pi/5),y-(r if i%2==0 else r*.45)*cos(a+i*pi/5)) for i in range(10)],fill=col,w=w)
def mus(p,x,y,k=1,col=K):
    with p.at(x,y,k,.1): p.dot(0,0,15,11,col=col,r=-.3);p.ln((13,-2),(13,-62),w=5,col=col);p.cv((13,-62),(30,-50),(34,-32),w=5,col=col)
def musy(p,x,y,t,n=4,sp=150):
    for i in range(n): u=(t*.6+i/n)%1;k=min(1,u*6)*min(1,(1-u)*5);mus(p,x+(rn(i)-.5)*sp+24*sin(t*4+i),y-220*u,1.0*k) if k>.05 else None
def hearts(p,x,y,t,n=5,sp=240,h=380):
    for i in range(n): u=(t*.5+rn(i))%1;k=(.6+.5*rn(i,3.1))*min(1,u*6)*min(1,(1-u)*5);heart(p,x+(rn(i,5.3)-.5)*sp+16*sin(t*4+i),y-h*u,k) if k>.05 else None
def case(p,x,y,k=1,f=WD):
    with p.at(x,y,k): p.arc(0,-116,26,pi,2*pi,5,28);p.pg((-90,-116),(90,-116),(90,0),(-90,0),fill=f);p.ln((-56,-114),(-56,-2),w=3.4);p.ln((56,-114),(56,-2),w=3.4)
def sun(p,x,y,r,t): p.el(x,y,r,fill=ORG,w=5);[p.ln((x+(r+24)*cos(a),y+(r+24)*sin(a)),(x+(r+56+8*sin(t*5+i))*cos(a),y+(r+56+8*sin(t*5+i))*sin(a)),w=5) for i,a in enumerate([j*pi/8+t*.15 for j in range(16)])]
def night(p): c=p.c;c.set_source_rgb(*NIT);c.rectangle(-300,-300,2600,1800);c.fill();[p.dot(rn(i)*1920,rn(i,3.3)*560,2+3*rn(i,9.1),col=(1,.95,.75)) for i in range(46)]
def moon(p,x,y,r): p.el(x,y,r,fill=(1,.95,.75),w=5);[p.el(x+a*r,y+b*r,q*r,fill=(.92,.85,.62),w=3) for a,b,q in((-.4,-.3,.18),(.35,.1,.22),(-.1,.5,.13),(.2,-.55,.1))]
def bagc(p,x,y,k,f): bag(p,x,y-110*k,k,f,' ')
def sign(p,x,y,s,w=300,f=GRN,z=90): p.ln((x,y),(x,y-330),w=9);p.pg((x-w/2,y-450),(x+w/2-10,y-450),(x+w/2+44,y-392),(x+w/2-10,y-330),(x-w/2,y-330),fill=f);p.tx(s,x,y-390,z,halo=0)
def T_(p,s,x,y,z,t,t0,col=RED,r=-.03): p.tx(s,x,y,z*pop(t,t0,.25),col,r) if t>t0 else None

def tube(p,S,w,col):
    Q=p.dense(S,True,False);g=np.gradient(Q,axis=0);N=np.c_[-g[:,1],g[:,0]]/(np.hypot(*g.T)[:,None]+1e-6);W=np.linspace(w,w*.72,len(Q))[:,None]/2
    p.s(np.vstack([Q+N*W,(Q-N*W)[::-1]])[::3],4.6,K,col,True,False,wob=.4)
# ---- intro
@sh(0,(.3,'chime',.08),(1.2,'tweet',.05))
def a(p,t,T): sun(p,960,mx(1000,470,e3(t/1.9)),170,t);dunes(p,860,t);[camel(p,380+i*430+70*t,880+20*(i%2),.62,1,t+i,1) for i in range(3)];[bird(p,1300+i*90+40*t,220+40*(i%2),1,t+i) for i in range(3)]
@sh(2.65,(.05,'pop',.14),(.3,'pop',.14),(.55,'pop',.14),(1.0,'thud',.2))
def a(p,t,T): gl(p,160,1760);hawa(p,1330,900,1.12*pop(t,.02,.5));[T_(p,s,470,y,z,t,q,c,-.03) for s,y,z,q,c in(('SAIYAAN',330,200,.3,RED),('RAJASTHAN',520,170,.65,K),('SE',680,170,.95,RED))]
@sh(5.05,*[(.1+.3*i,'tk',.12) for i in range(7)])
def a(p,t,T):
    p.pg((330,90),(1590,90),(1590,170),(330,170),fill=RED);[p.bl((330+i*126,170),(456+i*126,170),(393+i*126,215),fill=GLD if i%2 else RED) for i in range(10)];p.pg((330,170),(250,900),(330,900),(370,170),fill=RED);p.pg((1590,170),(1670,900),(1590,900),(1550,170),fill=RED);gl(p,250,1670)
    b=30*abs(sin(t*6));w=sin(t*6)
    P=him(p,740,870-b,.9,1,t=t,f=.4,m='grin',L=(-150,-60+80*w),R=(150,-60-80*w));Q=her(p,1180,870-30+b,.9,t=t,f=.4,d=-1,m='grin',sw=30*w,L=(-150,-60-80*w),R=(150,-60+80*w))
    for q,x in((P,740),(Q,1180)): [p.ln(q[h],(x+s*70,190),w=2.6) for h,s in(('L',-1 if x<900 else 1),('R',1 if x<900 else -1))];p.ln((x-80,190),(x+80,190),w=9)
@sh(7.35,*[(.1+.27*i,'thud',.13) for i in range(8)])
def a(p,t,T):
    gl(p,400,1520);w=sin(t*11);P=him(p,900,900,1,1,t=t,f=.3,m='open',br='up',L=(-150,70+40*w),R=(150,70-40*w),hL='f',hR='f')
    p.pg((790,560),(1010,560),(1010,700),(790,700),fill=RED);p.el(790,630,30,74,fill=WHT);p.el(1010,630,30,74,fill=WHT);[p.ln((800+i*42,562),(821+i*42,698),(842+i*42,562),w=3) for i in range(5)];p.cv((790,560),(880,460),(1010,560),w=5);[p.ln(P[h],(900+s*132,630+30*w*s),w=7) for h,s in(('L',-1),('R',1))]
    musy(p,540,620,t);musy(p,1300,600,t+.4)
# ---- verse 1
@sh(9.6,(.4,'pop',.14),(1.0,'whoosh',.1))
def a(p,t,T): gl(p,300,1620);u=e3((t-.6)/1.2);y=900-70*u;x=860+80*u;P=fig(p,x,y,.75,t=t,f=.6,hair='woman',m='grin',br='up',R=(110,-190),L=(-90,120),hR='f',feet=[(-48,0),(50,0)] if u<.1 else [(-80,-20),(20,10+10*sin(t*5))]);q=pop(t,.05,.4);X,Y=P['R'];p.cv((X,Y),(X+30,Y-60),(X+16,Y-110),w=3.6);heart(p,X+16,Y-190,2.7*q);[bird(p,1300+i*110,260+i%2*60,1,t+i) for i in range(2)]
@sh(12.2,(.5,'thud',.2),(1.0,'creak',.08))
def a(p,t,T):
    gl(p,300,1620);w=.05*sin(t*5);P=him(p,700,900,.72,t=t,f=.5,m='grit',br='up',L=(-90,-190),R=(90,-190));k=1.6+3.6*e3(t/1.6)
    with p.at(700+w*60,428-30*k,1,w): heart(p,0,0,k)
    sweat(p,*P['H'],t);her(p,1300,900,.95,plain=1,veil=0,t=t,d=-1,f=.8,m='open',br='up',L=(60,-40),R=(66,-20),over=1);T_(p,'SO MUCH LOVE!',1300,170,110,t,1.0)
@sh(15.1,(1.0,'lock',.14),(1.3,'chime',.1))
def a(p,t,T):
    gl(p,240,1680);u=e3((t-.3)/.75);d=mx(330,82,u)
    for s in(-1,1): f_=her if s>0 else him;q=dict(plain=1,veil=0) if s>0 else {};f_(p,960+s*(d+260),900,.95,d=-s,t=t,f=.9,m='smile',R=(170,-20),L=(160,40),**q)
    for s,c in((-1,BLU),(1,PNK)):
        x=960+s*d;p.pg((x-82,440),(x+82,440),(x+82,620),(x-82,620),fill=c,w=5);(p.el(x+82,530,26,fill=c,w=5) if s<0 else p.el(x-82,530,26,fill=CR if u<.98 else BLU,w=5))
        heart(p,x,530,1.0)
    if u>=1: mk(p,960,420,30,-pi/2,5,.45,50,6);T_(p,'PERFECT MATCH',960,110,115,t,1.15)
@sh(18.1,(.1,'rain',.06),(.5,'thud',.12))
def a(p,t,T):
    gl(p,300,1620);P=him(p,860,900,1,t=t,f=.7,m='smile',R=(100,-170),hR='f');her(p,1060,900,.95,plain=1,veil=0,t=t,d=-1,f=.6,m='smile',shut=t>1.2,L=(40,190));umbrella(p,P['R'][0]+10,200,1.25,P['R'][1]);rain(p,t,320,1600,20,890,46,lambda x,y:abs(x-960)<360 and y>90)
@sh(20.8,*[(.5+.5*i,'tk',.16) for i in range(5)],(3.0,'ding',.1))
def a(p,t,T):
    gl(p,300,1620);her(p,520,900,1,plain=1,veil=0,t=t,f=.8,m='grin',R=(180,-20+10*sin(t*6)),hR='pt');h=e3(t/.5)*640
    p.pg((860,120),(1420,120),(1420,120+h),(860,120+h),fill=WHT);p.tx('DEMANDS',1140,190,100,RED,halo=0) if h>200 else None
    for i,s in enumerate(('DRESS','PHONE','RING','SHOES')):
        if h>270+i*105: p.tx(s,1100,320+i*108,84,halo=0);p.pg((900,285+i*108),(960,285+i*108),(960,345+i*108),(900,345+i*108),fill=CR);(p.ln((908,310+i*108),(930,336+i*108),(984,268+i*108),w=11,col=DGR) if t>.55+i*.5 else None)
    T_(p,'ALL DONE!',1650,560,100,t,2.75,DGR)
@sh(24.45,(.2,'flut',.12),(.8,'sad',.09))
def a(p,t,T):
    gl(p,300,1620);P=him(p,960,900,1,t=t,f=.3,m='worry',br='sad',L=(-60,120),R=(130,-20),over=0);[bagc(p,x,900-y_,k,f) for x,y_,k,f in((620,0,1.5,RED),(780,0,1.9,PNK),(1130,0,1.8,GLD),(1300,0,1.5,BLU),(690,160,1.2,GRN),(1220,175,1.2,PUR))];x,y=P['R']
    with p.at(x+20,y-20,1): p.pg((-70,-40),(0,-24),(70,-40),(70,34),(0,48),(-70,34),fill=(.6,.42,.3));p.ln((0,-24),(0,48))
    for i in range(2): a_=t*3+i*3;X,Y=x+30+70*sin(a_),y-120-40*cos(a_*1.4);w=14+8*sin(t*26);p.bl((X,Y),(X-w,Y-16),(X-w,Y+10),fill=GRY,w=2.6);p.bl((X,Y),(X+w,Y-16),(X+w,Y+10),fill=GRY,w=2.6)
    sweat(p,*P['H'],t);T_(p,'WALLET: EMPTY',960,130,110,t,.8)
@sh(27.1,(.3,'spark',.1),(1.0,'pop',.15))
def a(p,t,T):
    gl(p,300,1620);u=e3(t/1.1);x,y=mx(300,1180,u),mx(120,290,u);[p.ln((x-60-i*10,y-20+i*18-8),(x-330*(1-.5*u)-i*20,y-90+i*18),w=4,col=GLD) for i in range(3)];star(p,x,y,64,t*2,w=5);P=her(p,800,900,1,plain=1,veil=0,t=t,f=.8,m='grin',br='up',R=(120,-180),hR='pt',aR=-1.1);T_(p,'1 MORE WISH...',1310,520,135,t,.95)
@sh(29.7,(.3,'thud',.12),(.9,'boing',.08))
def a(p,t,T): gl(p,300,1620);P=fig(p,740,900,1.05,t=t,f=.95,hair='woman',m='worry',br='sad',hip=146,feet=[(-150,0),(130,0)],kn=[-1,-1],R=(120,-40+6*sin(t*12)),L=(116,-34+6*sin(t*12)),aL=-1.2,aR=-1.2,nod=-.1);[mk(p,P['R'][0]+20,P['R'][1]-20,40,a_,2,.4,24) for a_ in(-1.9,-1.1,-.3)];Q=him(p,1250,900,1,t=t,d=-1,f=.6,m='flat' if t<.9 else 'worry',br='up',L=(-60,130),R=(26,-14),aR=-1.9,over=1);T_(p,'PLEASE!',760,190,160,t,.4)
# ---- chorus 1
@sh(32.0,(.55,'thud',.2),(.9,'chime',.1),(1.5,'ding',.1))
def a(p,t,T):
    gl(p,300,1620);q=t>.55;P=fig(p,960,900,1.1,tie=1,t=t,f=.4,m='smile' if not q else 'grin',br='up',L=(-60,110),R=(60,110),bL=1,bR=-1);pagdi(p,P,1.08,RED,-(1-min(1,(t/.55)**2))*420)
    if q: tash(p,P,1.0,.4);[mk(p,*P['H'],190,a_,3,.18,40,5) for a_ in(-2.7,-.45)]
    T_(p,'MY SAIYAAN',430,330,130,t,.8);T_(p,'FROM RAJASTHAN',1500,330,98,t,1.4,K,.03)
@sh(35.1,(.05,'eng',.16),(.7,'honk',.07))
def a(p,t,T): p.ln((60,900),(1860,900),w=4);sign(p,1560,900,'JAIPUR',330);x=mx(-200,800,1-(1-cl(t/1.0))**2.5)+90*max(0,t-1);car(p,x,900,1.7,1,t,12,RED,('grin','up',0));case(p,x-140,560,.8,PNK);case(p,x+10,560,.65,BLU);[p.el(x-460-90*i,860-10*i,26+10*i,20+6*i,fill=WHT,w=3.4) for i in range(3)];T_(p,"LET'S GO!",860,230,170,t,.9)
@sh(37.85,(.2,'whoosh',.1),(1.2,'whoosh',.1))
def a(p,t,T):
    gl(p,300,1620);a_=t*5;P=her(p,960+40*sin(t*2.5),900,1.12,t=t,f=.5*cos(a_),d=1 if sin(a_)>0 else -1,m='grin',sw=90+40*sin(t*7),L=(-150,-90),R=(150,-150),aL=-2.4,aR=-1.0)
    [p.arc(960,860+i*22,330+i*70,a_+i*2,a_+i*2+1.6,4,46+i*12) for i in range(3)];musy(p,440,650,t);musy(p,1480,650,t+.5);T_(p,'GHOOMAR',430,260,140,t,.6)
@sh(40.6,*[(.1+.33*i,'ding',.06) for i in range(8)])
def a(p,t,T):
    gl(p,300,1620,880)
    for s,x in((0,760),(1,1130)):
        b=70*max(0,sin(t*9.5+s*pi));y=860-b;p.pg((x-50,60),(x+50,60),(x+44,y-120),(x+60,y-50),(x+190,y-20),(x+200,y+10),(x-54,y+10),(x-56,y-70),fill=(.96,.82,.68),w=5);p.pg((x-190,-20),(x+190,-20),(x+215,330),(x-215,330),fill=PNK,w=5);p.ln((x-210,300),(x+210,300),w=8,col=GLD)
        p.cv((x-56,y-130),(x,y-104),(x+52,y-130),w=11,col=GLD)
        for i in range(6): X=x-50+i*20;p.el(X,y-100+9*sin(i*pi/5)+3*sin(t*30+i),9,11,fill=GLD,w=3)
        if b<12: mk(p,x+60,y+16,150,0,2,.25,34);mk(p,x+20,y+16,110,pi,2,.25,34)
    T_(p,'CHHAM',400,560,120,t,.3);T_(p,'CHHAM',1540,560,120,t,.65,RED,.05)
@sh(43.4,(.2,'pop',.14),(.8,'chime',.08))
def a(p,t,T):
    gl(p,160,1760);hawa(p,1200,900,1.35);p.bl((1120,860),(1120,700),(1200,630),(1280,700),(1280,860),fill=CR,w=5);head(p,1200,765,.4,'grin','up','woman',t,.72);u=sin(t*9);p.ln((1240,850),(1330,770+10*u),w=5);hand(p,1330,765+10*u,-1.2+.4*u,'o',1.1);T_(p,'PINK',420,340,230,t,.3,(.88,.35,.48));T_(p,'CITY',420,540,230,t,.6,(.88,.35,.48))
@sh(46.3,(.3,'step',.14),(.7,'step',.14),(1.2,'pop',.16))
def a(p,t,T):
    gl(p,300,1620);w=t<1.0;P=him(p,460+260*min(t,1.0),900,1,1,t=t,f=1,wk=t*1.6 if w else None,m='smile',R=(175,-10),L=(-10,205),hR='f');x,y=P['R']
    n=1 if t<1.15 else 7;k=1 if n==1 else pop(t,1.15);[rose(p,x+4+(95+(i-n//2)*30)*(n>1)*k,y-110-24*(i%2)-10*(n//2-abs(i-n//2)),k*.95,(i-n//2)*.17+.35*(n>1)) for i in range(n)]
    her(p,1330,900,1,t=t,d=1 if t<1.3 else -1,f=.8,m='flat' if t<1.3 else 'grin',br='ang' if t<1.3 else 'up',L=(30,70),R=(-6,76),bL=1,bR=-1,over=1);hearts(p,1330,200,t,4,260,150) if t>1.3 else None
@sh(48.8,(.3,'whoosh',.08),(1.6,'boing',.08))
def a(p,t,T):
    gl(p,300,1620);w=sin(t*5);P=her(p,960,900,.8,t=t,f=.2,m='smile',veil=0,sw=50*w,L=(-170,-40+40*w),R=(170,-40-40*w));x,y=P['H']
    for i in range(4): pot(p,x+w*7*(i+1),y-54-i*66,.46-.04*i)
    him(p,1500,900,.85,1,t=t,d=-1,f=.8,m='o',br='up',L=(-130,-60),R=(130,-60));musy(p,480,600,t)
@sh(51.6,*[(.1+.33*i,'ding',.05) for i in range(8)],(1.3,'pop',.12))
def a(p,t,T):
    k=2.7;p.ln((700,840),(700,1090),w=10);head(p,700,600,.85,'grin' if t>1.2 else 'smile','up',None,t,k,.05*sin(t*5));pagdi(p,{'H':(700,600)},k*.96);tash(p,{'H':(700,650)},2.2,.9)
    [heart(p,700+x,575,1.75*pop(t,1.2)*(1+.12*sin(t*11))) for x in(86,168)] if t>1.2 else None
    p.el(545,640,34,50,w=8) if 0 else None;[p.arc(1420,640,120+i*95+(t*90)%95,pi*.8,pi*1.2,6) for i in range(3)];p.cv((1420,560),(1490,590),(1560,560),w=13,col=GLD);[p.el(1425+i*27,596+12*sin(i*pi/5)+5*sin(t*30+i),13,15,fill=GLD,w=3) for i in range(6)];musy(p,1500,470,t,5,300)
# ---- instrumental 1
@sh(54.3,*[(.2+.6*i,'step',.12) for i in range(4)])
def a(p,t,T):
    sun(p,1560,260,100,t);dunes(p,880);x=700+75*t;q=900-6*abs(sin(t*5));camel(p,x,900,1.25,1,t)
    P=him(p,x+30,q-430,.62,1,t=t,f=.95,m='grin',hip=150,feet=[(90,70),(110,80)],kn=[-1,-1],R=(150,60),hR='f');fig(p,x-85,q-420,.6,t=t+.3,f=.95,hair='woman',m='open',br='up',hip=150,feet=[(90,70),(110,80)],kn=[-1,-1],R=(90,-170+20*sin(t*9)));p.cv(P['R'],(x+250,q-480),(x+400,q-590),w=3)
@sh(57.0,(.3,'boing',.07),(1.4,'boing',.07))
def a(p,t,T):
    gl(p,300,1620);P=fig(p,620,900,1,t=t,f=1,m='o',br='up',hip=60,feet=[(120,0),(150,0)],kn=[-1,-1],R=(170,20),L=(130,0),hL='f',hR='f');pagdi(p,P,1,ORG);x,y=P['H'];p.pg((x+70,y+22),(x+240,y+110),(x+228,y+134),(x+62,y+44),fill=WD);p.el(x+150,y+76,34,28,fill=ORG)
    p.bl((1060,900),(1000,840),(1030,770),(1250,770),(1280,840),(1220,900),fill=WD);p.el(1140,770,104,20,fill=K);h=430*e3(t/1.2);S=[(1140+34*sin(t*4+i*.9)*(i/6),772-h*i/7) for i in range(8)]
    tube(p,S,58,GRN) if h>40 else None;X,Y=S[-1]
    if h>200: p.bl((X-70,Y+10),(X-60,Y-60),(X,Y-104),(X+60,Y-60),(X+70,Y+10),(X,Y+44),fill=GRN);p.pg((X-44,Y-34),(X-6,Y-34),(X-10,Y-10),(X-40,Y-10),fill=K,w=2);p.pg((X+6,Y-34),(X+44,Y-34),(X+40,Y-10),(X+10,Y-10),fill=K,w=2);p.ln((X-6,Y-30),(X+6,Y-30));p.cv((X-22,Y+8),(X,Y+18),(X+22,Y+6));p.cv((X,Y+20),(X,Y+44),(X+12*sin(t*20),Y+58),w=4,col=RED)
    musy(p,900,480,t,4,160)
@sh(59.8,*[(.2+.7*i,'flut',.1) for i in range(3)])
def a(p,t,T):
    p.pg((-40,900),(-40,780),(1960,780),(1960,1120),(-40,1120),fill=PNK);[p.pg((i*130,780),(i*130,730),(i*130+66,730),(i*130+66,780),fill=PNK) for i in range(15)]
    P=him(p,900,860,.95,1,t=t,f=.8,m='grin',R=(120,-120+20*sin(t*5)),L=(100,-60),hR='f',hL='f',nod=-.12);Q=her(p,430,860,.9,t=t,f=.8,m='open',br='up',R=(100,-170),hR='pt',aR=-1.0)
    for i,(x,y,c) in enumerate(((1480,250,RED),(1240,180,GLD),(1740,380,BLU))):
        x+=40*sin(t*2+i*2);y+=26*cos(t*2.6+i);p.cv(P['R'],((P['R'][0]+x)/2,(P['R'][1]+y)/2+90),(x,y),w=2.4) if i==0 else None
        with p.at(x,y,1.1,.3*sin(t*2+i)): p.pg((0,-90),(70,0),(0,90),(-70,0),fill=c);p.ln((0,-90),(0,90),w=3);p.cv((-70,0),(0,-40),(70,0),w=3);p.pg((0,90),(24,124),(-24,124),fill=c)
@sh(62.4,(.1,'crack',.08),(1.0,'crack',.08))
def a(p,t,T):
    night(p);moon(p,1560,210,90);dunes(p,880);[(p.pg((x-150,860),(x,600),(x+150,860),fill=RED if i else WHT),p.pg((x-40,860),(x,720),(x+40,860),fill=K)) for i,x in enumerate((250,1680))]
    for i in(-1,1): p.ln((960-70*i,890),(960+70*i,850),w=18,col=(.4,.26,.16))
    flame(p,960,870,2.8,t);w=sin(t*7)
    p.bl((590,930),(960,900),(1330,930),(960,1010),fill=(.99,.88,.55),w=0) if 0 else None
    C=p.c;C.set_source_rgba(1,.93,.70,.93);[(C.save(),C.translate(x,610),C.scale(190,330),C.arc(0,0,1,0,7),C.restore(),C.fill()) for x in(620,1310)]
    him(p,620,900,.85,1,t=t,f=.6,m='grin',L=(-140,-90*w),R=(140,90*w));her(p,1310,900,.85,t=t,d=-1,f=.6,m='grin',sw=40*w,L=(-140,-120),R=(140,-60*w))
# ---- folk
@sh(65.0,*[(.2+.4*i,'step',.13) for i in range(7)])
def a(p,t,T): gl(p,160,1760);house(p,330,900,1.1);her(p,640,900,.95,t=t,f=.9,m='smile',br='sad',R=(110,-170+30*sin(t*8)));x=960+165*t;P=him(p,x,900,.95,1,t=t,f=1,wk=t*1.3,m='smile',R=(60,190),hR='f',L=(-30,205));case(p,P['R'][0]+4,P['R'][1]+118,.8);T_(p,'BYE! COME BACK SOON',760,85,100,t,.9,K)
@sh(68.3,(.3,'step',.12),(.9,'step',.12))
def a(p,t,T): sun(p,330,250,100,t);dunes(p,870);fort(p,1500,850,.62);x=420+130*t;q=905-6*abs(sin(t*5));camel(p,x,905,1.05,1,t);him(p,x-10,q-370,.6,1,t=t,f=.95,m='open',hip=150,feet=[(90,70),(110,80)],kn=[-1,-1],R=(150,60));case(p,x-150,q-310,.55)
@sh(70.7,*[(.5+.4*i,'ding',.09) for i in range(4)])
def a(p,t,T):
    night(p);dunes(p,900);C=p.c;C.set_source_rgba(1,.95,.78,1);C.save();C.translate(700,560);C.scale(250,370);C.arc(0,0,1,0,7);C.restore();C.fill();P=him(p,700,900,1,1,t=t,f=.8,m='grin',R=(150,-150+20*sin(t*6)),L=(120,60),hR='o')
    p.bl((800,640),(960,700),(1240,640),(1330,700),(1290,860),(1080,900),(860,860),fill=RED,w=5)
    for i in range(9): u=e3((t-.25*i)/.5);x,y=mx(800+rn(i)*900,860+(i*53)%430,u),mx(80+rn(i,4.1)*280,720+(i*37)%130,u);star(p,x,y,30-6*u,t*2*(1-u)+i)
@sh(73.05,(.4,'spark',.1),(1.0,'chime',.09))
def a(p,t,T):
    gl(p,300,1620);w=sin(t*4);P=[]
    p.bl((960,290),(780,350),(560+20*w,500),(420+30*w,760),(640,800),(960,640),(1280,800),(1500-30*w,760),(1360-20*w,500),(1140,350),fill=RED,w=5);P=her(p,960,900,1.08,col=RED,t=t,f=.3,m='grin',br='up',sw=30*w,L=(-200,-10),R=(200,-10))
    [star(p,960+s*(230+rn(i)*220),500+rn(i,4.4)*200,18+8*sin(t*8+i),i) for i in range(5) for s in(-1,1)];T_(p,'STAR DUPATTA',960,85,115,t,.4)
# ---- verse 2
@sh(75.5,*[(.2+.35*i,'step',.14) for i in range(7)])
def a(p,t,T):
    gl(p,160,1760);x=1000+130*t;P=her(p,x,900,.98,plain=1,veil=0,t=t,f=1,wk=t*1.4,m='grin',shades=1,R=(130,-60),L=(-90,110));bagc(p,P['R'][0],P['R'][1]+120,.9,PNK);X=x-520;Q=him(p,X,900,.98,t=t,f=1,wk=t*1.4+.2,m='worry',br='sad',L=(120,70),R=(120,80))
    b=8*sin(t*10);[(p.pg((Q['R'][0]-70+b*i*.4,Q['R'][1]-10-i*92),(Q['R'][0]+100+b*i*.4,Q['R'][1]-10-i*92),(Q['R'][0]+100+b*i*.4,Q['R'][1]-100-i*92),(Q['R'][0]-70+b*i*.4,Q['R'][1]-100-i*92),fill=c),p.ln((Q['R'][0]+15+b*i*.4,Q['R'][1]-12-i*92),(Q['R'][0]+15+b*i*.4,Q['R'][1]-98-i*92),w=7,col=GLD)) for i,c in enumerate((RED,BLU,PNK,GRN,PUR))];T_(p,'SHOPPING!',1520,140,130,t,.4)
@sh(78.5,(.3,'tk',.18),(.9,'ding',.09),(1.7,'tk',.18))
def a(p,t,T):
    gl(p,300,1620);w=sin(t*8);her(p,560,900,1,t=t,f=.7,m='grin',sw=40*w,L=(-130,-130*w),R=(130,130*w-40));p.ln((1110,900),(1160,560),(1210,900));p.ln((1160,560),(1160,900));p.el(1160,440,140,fill=WHT,w=6);p.el(1160,440,104,fill=CR,w=5);phone(p,1160,440,1.3);heart(p,1160,440,.5);[mk(p,1160,440,160,a_,3,.2,30) for a_ in(-2.4,-.7)]
    P=him(p,1450,900,.95,t=t,d=-1,f=1,m='flat',lean=.14,R=(150,-20),L=(130,30),feet=[(-60,0),(50,0)]);p.dot(1470,170,24,col=RED) if t%.8<.5 else None;p.tx('REC',1580,170,100,K);[heart(p,900+rn(i)*160,560-((t*300+i*130)%420),.8) for i in range(4)]
@sh(81.1,*[(.1+.22*i,'step',.13) for i in range(12)])
def a(p,t,T): gl(p,80,1840);x=700+120*t;P=him(p,x+250,900,.98,t=t,f=1,wk=t*2.2,lean=.16,m='grin',R=(150,-60),L=(-130,60),hL='f');Q=her(p,x-110,900,.95,plain=1,veil=0,t=t,f=1,wk=t*2.2+.3,lean=.12,m='open',br='up',R=((P['L'][0]-x+110-23)/.95,(P['L'][1]-900)/.95+488),L=(-120,-40));[p.ln((x-330-i*40,480+i*90),(x-470-i*40,480+i*90),w=4) for i in range(4)];hearts(p,x+70,235,t,4,300,170)
@sh(83.9,*[(.2+.4*i,'tk',.13) for i in range(6)],(2.2,'chime',.1))
def a(p,t,T):
    night(p);moon(p,1420,280,190);x0,y0,x1,y1=560,1080,1290,330;L=math.hypot(x1-x0,y1-y0);nx,ny=(y1-y0)/L*36,-(x1-x0)/L*36;[p.ln((x0+s*nx,y0+s*ny),(x1+s*nx,y1+s*ny),w=8,col=GLD) for s in(-1,1)];[p.ln((mx(x0,x1,i/14)-nx,mx(y0,y1,i/14)-ny),(mx(x0,x1,i/14)+nx,mx(y0,y1,i/14)+ny),w=6,col=GLD) for i in range(15)]
    u=.30+.33*e3(t/2.5);X,Y=mx(x0,x1,u),mx(y0,y1,u);s=sin(t*8)
    C=p.c;C.set_source_rgba(1,.95,.78,1);C.save();C.translate(X-20,Y-190);C.scale(190,290);C.arc(0,0,1,0,7);C.restore();C.fill()
    her(p,X-20,Y+30,.75,plain=1,veil=0,t=t,f=.95,m='grin',R=(150,-70+30*s),L=(150,-70-30*s),lean=.1,feet=[(-10,-30-30*s),(40,-30+30*s)]);him(p,260,1060,.6,t=t,f=.8,m='o',br='up',R=(0,0),legs=1) if 0 else None;T_(p,'TO THE MOON!',500,190,130,t,.6,GLD) if 0 else (p.tx('TO THE MOON!',390,170,112*pop(t,.6),GLD,-.03,halo=0) if t>.6 else None)
@sh(86.8,(.3,'spark',.09),(1.2,'ding',.1))
def a(p,t,T):
    b=10*sin(t*4)
    for dx,dy,k in((-60,-190,1.1),(60,90,1.35)):
        with p.at(960+dx,640+dy+b,k): p.bl((-330,40),(-350,-60),(-300,-120),(-230,-60),(-60,-20),(120,-70),(260,-80),(330,-150),(372,-140),(360,-60),(300,20),(120,50),fill=RED,w=5);p.bl((-300,-100),(-228,-52),(-60,-12),(110,-60),(-20,-90),(-200,-120),fill=WHT,w=4);p.cv((-335,30),(0,60),(300,16),w=11,col=GLD);[star(p,x,y,22+5*sin(t*8+x),x) for x,y in((-290,-20),(-190,8),(-80,24),(40,10),(140,-20),(230,-30),(300,-60))]
    T_(p,'STARRY JUTTI',960,140,130,t,.5)
@sh(89.4,(.2,'whoosh',.1),(1.0,'chime',.08))
def a(p,t,T):
    u=e3(t/.9);y=mx(-420,0,u);w=14*sin(t*3)
    with p.at(960,y): p.bl((0,300),(-220,360),(-330,620),(-440+w,1120),(440-w,1120),(330,620),(220,360),fill=ORG,w=5)
    p.ln((960,820),(960,1100),w=10);p.cv((960,900),(840,940),(740,1090),w=9);p.cv((960,900),(1080,940),(1180,1090),w=9);head(p,960,600,.2,'smile' if t<1.1 else 'grin','up',None,t,2.5,0,0,t>1.7)
    with p.at(960,y): p.cv((-262,1000),(-250,640),(-170,440),(0,372),(170,440),(250,640),(262,1000),w=62,col=ORG);p.cv((-230,1000),(-218,650),(-146,470),(0,408),(146,470),(218,650),(230,1000),w=12,col=GLD);[star(p,300*cos(a_),640+290*sin(a_)*-1,18,t) for a_ in(.3,.8,1.3,1.84,2.34,2.84)]
    p.el(960,452,17,fill=GLD) if u>.95 else None;p.dot(960,520,11,col=RED)
@sh(92.0,(.5,'thud',.18),(1.2,'sad',.1))
def a(p,t,T):
    gl(p,300,1620);u=e3((t-.2)/.4)
    if u<.5: her(p,900,900,1,plain=1,veil=0,t=t,f=.4,m='cry',br='sad',lean=-.25*u,L=(-60,-60),R=(24,-90),over=1)
    else:
        p.pg((480,900),(480,790),(1330,790),(1330,900),fill=PNK);p.bl((480,800),(440,600),(520,560),(590,640),(600,800),fill=PNK);[p.ln((x,900),(x,930),w=9) for x in(510,1300)]
        p.ln((690,745),(1000,760),w=6);p.pg((740,722),(980,700),(1080,790),(740,780),fill=CR);p.ln((1070,775),(1230,780),w=5);p.el(1244,770,12,24);head(p,620,700,.2,'cry','sad','woman',t,.95,-1.35);p.cv((740,740),(760,640+20*sin(t*3)),(650,610),w=5);hand(p,650,610,-2.8);p.cv((760,760),(800,860),(830,940),w=5);hand(p,830,940,1.4)
        P=him(p,1470,900,.95,t=t,d=-1,f=.8,m='flat',br='up',R=(120,40+30*sin(t*12)),hR='f');x,y=P['R'];p.bl((x-10,y),(x-110,y-60),(x-120,y+30),(x-60,y+60),fill=GLD);T_(p,'DRAMA QUEEN',900,260,150,t,.9)
@sh(94.8,*[(.3+.5*i,'buzz',.06) for i in range(4)],(2.3,'sad',.1))
def a(p,t,T):
    p.pg((420,380),(1420,380),(1420,760),(420,760),fill=WHT,w=8);p.pg((1420,500),(1490,500),(1490,640),(1420,640),fill=K);v=1-.93*e3(t/2.3);p.pg((450,410),(450+940*v,410),(450+940*v,730),(450,730),fill=RED if v<.35 else GRN,w=4)
    heart(p,920,570,3.3*(1+.06*sin(t*(16-4*t))));p.tx('%d%%'%max(1,int(100*v-6)),920,250,170,RED if v<.35 else K);T_(p,'WITHOUT JAIPUR',920,880,130,t,1.0);p.ln((860,470),(930,540),(890,590),(950,680),w=9,col=CR) if t>2.2 else None
@sh(98.0,(.4,'clank',.1),(1.3,'flut',.1))
def a(p,t,T):
    gl(p,300,1620);p.pg((1060,900),(1060,300),(1130,220),(1200,300),(1270,220),(1340,300),(1340,900),fill=GLD);p.pg((1040,900),(1040,690),(1360,690),(1360,900),fill=RED)
    P=him(p,1200,900,.98,1,t=t,d=-1,f=.5,m='grin',shades=0,hip=215,feet=[(60,0),(130,0)],kn=[-1,-1],L=(-100,90),R=(100,90));w=sin(t*6);Q=her(p,700,900,.98,plain=1,veil=0,t=t,f=.9,m='smile' if t<1.5 else 'grin',R=(74,-96) if t<1.4 else (170,-60+50*w),aR=-2.6 if t<1.4 else -1,over=1)
    if t>=1.4: x,y=Q['R'];p.ln((x,y),(x+10,y-70),w=7);p.bl((x+10,y-60),(x-60,y-130),(x-30,y-220),(x+20,y-240),(x+70,y-220),(x+90,y-130),fill=BLU);[p.ln((x+10,y-66),(x-40+i*50,y-200),w=3) for i in range(3)]
    T_(p,'YES, BOSS!',400,150,130,t,.4)
@sh(101.2,(.3,'whoosh',.08),(1.2,'tweet',.05))
def a(p,t,T):
    p.pg((-40,900),(260,380),(480,640),(800,230),(1130,640),(1400,330),(1960,900),(1960,1120),(-40,1120),fill=GRN,w=5);[p.pg((x,y),(x-60*k,y+104*k),(x-16*k,y+80*k),(x+14*k,y+112*k),(x+60*k,y+90*k),fill=WHT) for x,y,k in((260,380,1),(800,230,1.3),(1400,330,1))];p.ln((-20,380),(1940,250),w=5);x=500+170*t;y=380-130*(x+20)/1960
    [tree(p,X,960+20*(i%2),.5,1) for i,X in enumerate((150,430,1500,1750,1100))];p.ln((x,y),(x,y+70),w=6);head(p,x-70,y+165,.6,'grin','up','man',t,.7);head(p,x+70,y+165,.4,'grin','up','woman',t,.66);p.pg((x-160,y+205),(x+160,y+205),(x+130,y+340),(x-130,y+340),fill=RED);p.pg((x-170,y+70),(x+170,y+70),(x+150,y+94),(x-150,y+94),fill=RED);[p.ln((x+s*150,y+94),(x+s*150,y+205)) for s in(-1,1)];T_(p,'MUSSOORIE',1500,130,130,t,.5,K)
@sh(104.0,(.3,'pop',.12),(1.2,'ding',.09))
def a(p,t,T):
    p.ln((760,870),(760,1100),w=10);head(p,760,600,.45,'smile','sad','woman',t,2.7,.06*sin(t*3))
    for x in(760+2.7*8,760+2.7*48): p.el(x+8,566,58,66*(1 if (t%2.4)<2.2 else .1),fill=WHT,w=5);p.dot(x+12,572,38,46);p.dot(x+26,552,13,col=WHT);p.dot(x-2,590,7,col=WHT)
    k=pop(t,.35);bub(p,1420,350,260*k,190*k,(1080,560)); hawa(p,1420,470,.42) if k>.9 else None;T_(p,'JUST ONE WISH!',1450,780,125,t,1.0)
@sh(106.8,(.7,'chime',.12),(1.0,'clap',.12),(1.3,'clap',.12))
def a(p,t,T):
    gl(p,300,1620);q=t>.7;P=him(p,740,900,1,1,t=t,f=.7,m='smile' if not q else 'grin',br='up',R=(60,150) if not q else (160,-120),hR='f');j=50*abs(sin(t*8)) if q else 0;her(p,1440,900-j,1,plain=1,veil=0,t=t,d=-1,f=.7,m='worry' if not q else 'grin',br='sad' if not q else 'up',L=(100,-40) if not q else (-120,-170),R=(104,-36) if not q else (120,-170))
    if q:
        x,y=P['R']
        for i in(1,0):
            with p.at(x+140+i*24,y-50-i*22,1,-.12+.12*i): p.pg((-140,-60),(140,-60),(140,60),(-140,60),fill=GLD if i else WHT);(p.tx('JAIPUR',0,0,88,RED,halo=0) if not i else None)
        T_(p,'YAY!',1740,330,150,t,.95)
# ---- chorus 2
@sh(109.5,(.1,'whoosh',.12),(1.6,'ding',.1))
def a(p,t,T):
    p.bl((500,240),(860,150),(1180,230),(1500,360),(1440,640),(1280,860),(900,900),(640,780),(420,560),fill=SND,w=5);u=e3(t/1.8);C=[(560,320),(800,560),(1100,360),(1240,600)]
    B=lambda u:tuple((1-u)**3*C[0][i]+3*(1-u)**2*u*C[1][i]+3*(1-u)*u*u*C[2][i]+u**3*C[3][i] for i in(0,1))
    [p.dot(*B(i/26),7,col=RED) for i in range(27) if i/26<u];p.dot(*C[0],16);p.tx('HOME',520,250,90);camel(p,700,800,.3,1,t);[tree(p,900,820,.35,1)];X,Y=B(u)
    with p.at(X,Y-10,1.1 if t<1.6 else .001,.35*cos(u*6)): p.bl((-90,0),(-60,-26),(50,-24),(96,0),(50,20),(-60,18),fill=WHT);p.pg((-10,0),(30,0),(-30,76),(-54,76),fill=BLU);p.pg((-80,-10),(-60,-20),(-84,-64),(-106,-64),fill=RED);[p.dot(-30+i*24,-6,5) for i in range(4)]
    if t>1.6: k=pop(t,1.6);p.bl((1240,600),(1190,520),(1200,460),(1240,436),(1280,460),(1290,520),fill=RED);p.el(1240,496,20);p.tx('JAIPUR',1270,720,130*k,RED)
@sh(111.9,(.05,'eng',.14),(.6,'honk',.08),(1.6,'honk',.07))
def a(p,t,T):
    p.ln((60,900),(1860,900),w=4);fort(p,1500,900,.6,PNK);x=280+215*t;y=900-5*abs(sin(t*14));k=1.5
    with p.at(x,y,k):
        p.pg((-190,-60),(-200,-270),(120,-270),(170,-160),(210,-130),(214,-60),fill=GLD,w=5);p.pg((-176,-160),(-176,-250),(-30,-250),(-30,-160),fill=CR);p.pg((-10,-160),(-10,-250),(108,-250),(146,-160),fill=CR);p.pg((-200,-270),(-180,-296),(110,-296),(124,-270),fill=GRN)
        c=p.c;c.save();c.rectangle(-176,-250,146,90);c.clip();head(p,-104,-184,.6,'grin','up','woman',t,.5);c.restore();c.save();c.rectangle(-10,-250,150,90);c.clip();head(p,52,-184,.95,'grin','up','man',t,.5);c.restore()
        [(p.el(a_,-34,34),p.el(a_,-34,10,fill=K)) for a_ in(-130,150)];p.el(210,-110,12,fill=WHT)
    [p.el(x-360-i*70,860-14*i,18+8*i,fill=GRY,w=3.4) for i in range(3)]
@sh(114.6,(.2,'whoosh',.1),(1.3,'whoosh',.1))
def a(p,t,T):
    for j in range(7):
        a0=t*.9+j*2*pi/6;x,y=(960+400*cos(a0)*1.35,545+355*sin(a0)) if j<6 else (960,545);r=150 if j<6 else 200;c=(PNK,ORG,BLU,RED,GLD,PUR,RED)[j];n=16;s=t*5*(1 if j%2 else -1)
        p.bl(*[(x+(r if i%2 else r*.88)*cos(i*2*pi/n+s),y+(r if i%2 else r*.88)*sin(i*2*pi/n+s)) for i in range(n)],fill=c);p.el(x,y,r*.68,fill=c,w=3,col=WHT);[p.ln((x+r*.3*cos(s+i*pi/4),y+r*.3*sin(s+i*pi/4)),(x+r*.8*cos(s+i*pi/4+.15),y+r*.8*sin(s+i*pi/4+.15)),w=3) for i in range(8)]
        for q in(0,pi): p.ln((x,y),(x+r*.75*cos(s*.6+q),y+r*.75*sin(s*.6+q)),w=6);hand(p,x+r*.75*cos(s*.6+q),y+r*.75*sin(s*.6+q),s*.6+q,'o',.9)
        p.el(x,y,r*.27,fill=K);p.ln((x,y-r*.26),(x,y+r*.26),w=3,col=GLD)
@sh(117.4,*[(.1+.33*i,'ding',.06) for i in range(8)])
def a(p,t,T):
    gl(p,160,1760);w=sin(t*9);y=900
    for i,(x,h) in enumerate(((330,0),(1590,1))): (her(p,x,900,.8,d=1 if i==0 else -1,t=t+i,f=.7,m='grin',L=(60,-30+20*w),R=(110,-30-20*w)) if i else him(p,x,900,.8,1,t=t,f=.8,m='grin',L=(60,-30+20*w),R=(110,-30-20*w)))
    p.pg((670,900),(670,850),(1250,850),(1250,900),fill=RED);her(p,960,850-34*abs(w),.98,col=GRN,t=t,f=.4*w,m='open',br='up',sw=60*w,L=(-120,-160),R=(150,-30+30*w))
    [p.ln((960+s*60,30),(960+s*430,850),w=3,col=GLD) for s in(-1,1)];musy(p,640,560,t);musy(p,1290,540,t+.4)
@sh(120.2,(.3,'chime',.1),(1.1,'flut',.08))
def a(p,t,T):
    p.el(700,560,370,430,fill=PNK,w=6);p.el(700,560,325,385,fill=CR,w=4);[rose(p,700+370*cos(a_),560+430*sin(a_),.62,a_+pi/2) for a_ in[i*pi/6 for i in range(12)]];head(p,700,570,.4,'grin','up','woman',t,2.0,.08*sin(t*4),0,(t%1.4)>1.1);rose(p,850,470,1.0,.5);T_(p,'GULABO',1500,440,210,t,.3,(.88,.35,.48));T_(p,'OF PINK CITY',1500,640,120,t,.8,K)
@sh(123.1,(.2,'whoosh',.1),(.9,'pop',.12))
def a(p,t,T):
    gl(p,300,1620);her(p,1150,900,1,t=t,d=-1,f=.6,m='open',br='up',L=(-130,-110),R=(130,-110),sw=30*sin(t*5));P=him(p,560,900,1,1,t=t,f=.9,m='grin',R=(150,-130+40*sin(t*7)),L=(90,60));X,Y=P['L'];p.pg((X-60,Y),(X+80,Y),(X+60,Y+90),(X-40,Y+90),fill=WD);[p.el(X-40+i*25,Y-6,16,12,fill=RED,w=3) for i in range(5)]
    for i in range(34):
        u=(t*.45+rn(i))%1;x=740+rn(i,5.1)*820+40*sin(t*3+i);y=30+850*u
        if abs(x-1150)<105 and 210<y<470: continue
        p.el(x,y,17,10,fill=RED if i%3 else PNK,w=2.8,r=t*2+i)
@sh(125.6,(.3,'whoosh',.1),(1.6,'boing',.1),(1.8,'thud',.12))
def a(p,t,T):
    gl(p,300,1620);w=sin(t*6);her(p,1280,900,.98,t=t,d=-1,f=.5*w,m='grin' if t<1.7 else 'open',sw=50*w,L=(-140,-120),R=(140,-60));q=t>1.6
    if not q: P=him(p,680,900,1,1,t=t,f=.8*sin(t*8),m='open',br='up',L=(-150,-120+40*w),R=(150,-40-40*w),lean=.08*w);[p.arc(680,850+i*24,190+i*50,t*9+i*2,t*9+i*2+1.7,4,34) for i in range(2)]
    else:
        P=him(p,680,900,1,1,t=t,f=.2,m='worry',br='sad',hip=40,feet=[(-190,0),(190,0)],kn=[1,-1],L=(-120,150),R=(120,150),nod=.12*sin(t*7));x,y=P['H'];[star(p,x+170*cos(t*5+i*1.57),y-190+34*sin(t*5+i*1.57),22,t) for i in range(4)];T_(p,'DIZZY!',680,190,140,t,1.75)
@sh(128.4,(.2,'tweet',.06),(.8,'whoosh',.1),(1.3,'chime',.07))
def a(p,t,T):
    gl(p,240,1680);u=e3((t-.3)/.8);x,y=620,820;s=.05*sin(t*6)
    for i in range(13):
        a_=-pi/2+(i-6)*.235*u+s;L=440;X,Y=x+L*cos(a_),y+L*sin(a_);p.ln((x,y-20),(X,Y),w=5,col=DGR);p.el(X,Y,44,32,fill=GRN,r=a_);p.el(X,Y,25,18,fill=BLU,r=a_,w=3);p.dot(X,Y,10,8,col=(.15,.2,.5))
    B=(.25,.50,.78);p.bl((x-90,y+10),(x-70,y-60),(x-10,y-90),(x+20,y-200),(x+50,y-250),(x+92,y-210),(x+76,y-120),(x+70,y-10),(x,y+36),fill=B);p.pg((x+88,y-226),(x+130,y-206),(x+88,y-196),fill=GLD);p.dot(x+66,y-218,7);[(p.ln((x+50,y-250),(x+34+i*16,y-300),w=3),p.dot(x+34+i*16,y-304,6,col=B)) for i in range(3)];[p.ln((x+q,y+26),(x+q,900),(x+q+20,900)) for q in(-20,26)]
    w=sin(t*6);her(p,1280,900,1,col=BLU,t=t,d=-1,f=.6,m='grin',sw=40*w,L=(-150,-130),R=(150,-130+20*w))
# ---- instrumental 2
@sh(131.3,(.3,'sip',.1),(1.0,'pop',.12),(1.9,'boing',.08))
def a(p,t,T):
    gl(p,300,1620);w=t<1.6;P=him(p,960,965,1.02,1,t=t,f=.2,m='open' if int(t*6)%2 and w else 'grin',br='up',legs=0,L=(-120,120),R=(90,20+60*abs(sin(t*6))) if w else (30,120))
    p.pg((480,900),(480,720),(1440,720),(1440,900),fill=WD);p.el(960,716,390,60,fill=GRY,w=5);[p.el(x,706,56,24,fill=c) for x,c in((700,GLD),(830,ORG),(1220,(.6,.35,.2)),(1100,GRN))];[p.el(930+i*44,692-14*(i%2),32,26,fill=TAN) for i in range(3 if t<.8 else 2 if t<1.5 else 0)]
    for x in(700,1220): [p.cv(*[(x-10+i*22+6*sin(t*4+j+i),660-j*20) for j in range(4)],w=3) for i in range(2)]
    T_(p,'DAL BAATI!',400,300,140,t,.5);T_(p,'YUM!',1500,320,160,t,1.6)
@sh(134.0,(.1,'step',.14),(.9,'step',.14),(1.7,'step',.14))
def a(p,t,T):
    gl(p,80,1840);x=880+60*t;b=8*sin(t*5);E=(.72,.74,.78)
    with p.at(x,900+b*0,1.3):
        for i,lx in enumerate((-150,120,-90,60)): s=22*sin(t*5+i*1.6);p.pg((lx-36,-190),(lx+36,-190),(lx+32+s,0),(lx-32+s,0),fill=E)
        p.bl((-220,-180),(-230,-320),(-130,-400),(60,-400),(190,-340),(200,-200),(100,-150),(-120,-150),fill=E);p.cv((-226,-300),(-262,-230),(-250,-170),w=5);p.bl((130,-380),(200,-430),(290,-400),(310,-310),(270,-250),(170,-260),fill=E);tube(p,[(284,-316),(340,-230),(330,-130),(372,-90+b*2),(400,-110+b*2)],50,E);p.bl((130,-370),(90,-330),(100,-240),(160,-220),(200,-290),(186,-360),fill=PNK);p.dot(252,-346,7,9);p.cv((262,-262),(300,-236),(330,-250),w=9,col=WHT)
        p.pg((-130,-404),(70,-404),(86,-220),(-146,-220),fill=RED);p.ln((-144,-244),(84,-244),w=7,col=GLD);[star(p,-90+i*50,-310,18,0) for i in range(4)];p.pg((-110,-430),(50,-430),(60,-400),(-120,-400),fill=GLD)
    q=900-545;head(p,x-90,q-95,.7,'grin','up','woman',t,.72);p.ln((x-90,q-40),(x-90,q+10));P={'H':(x+30,q-105)};head(p,*P['H'],.8,'grin','up','man',t,.72);p.ln((x+30,q-50),(x+30,q+10));pagdi(p,P,.7);p.ln((x+30,q-30),(x+130,q-80+20*sin(t*8)));hand(p,x+130,q-80+20*sin(t*8),-.8,'o',.9)
@sh(136.6,(.3,'flut',.1),(.9,'crack',.16),(1.3,'crack',.14),(1.8,'crack',.16))
def a(p,t,T):
    night(p);p.pg((-40,900),(1960,900),(1960,1120),(-40,1120),fill=SND);fort(p,960,900,1.0)
    for i,(x,y,c,t0) in enumerate(((420,250,PNK,.1),(1500,220,GLD,.5),(960,190,GRN,.9),(640,380,ORG,1.4),(1300,400,BLU,1.6))):
        u=cl((t-t0-.3)/.7);v=cl((t-t0)/.3)
        if 0<v<1: p.ln((x,mx(700,y,v)+60),(x,mx(700,y,v)),w=6,col=c)
        if 0<u<1: [p.ln((x+190*u**.5*.6*cos(j*pi/8),y+190*u**.5*.6*sin(j*pi/8)),(x+190*u**.5*cos(j*pi/8),y+190*u**.5*sin(j*pi/8)+30*u*u),w=8*(1-u)+2,col=c) for j in range(16)]
@sh(139.2,(.7,'tk',.2),(1.2,'boing',.1),(1.7,'tk',.2))
def a(p,t,T):
    dunes(p,980);u=e3((t-.9)/.3);camel(p,1000+(1-u)*700,1500,2.0,-1,0,0,0) if u>0 else None;her(p,1090,1230,1.25,t=t,f=.1,m='grin' if t<1.5 else 'o',br='up',L=(-60,100));P=him(p,1420,1250,1.25,1,t=t,d=-1,f=.2,m='grin' if t<1.5 else 'o',br='up',L=(-50,150),R=(50,150)) 
    [(p.ln((x,y),(x+a_*110,y),w=9),p.ln((x,y),(x,y+b*110),w=9)) for x,y,a_,b in((250,90,1,1),(1670,90,-1,1),(250,990,1,-1),(1670,990,-1,-1))]
    if .7<t<.82 or 1.7<t<1.82: p.c.set_source_rgba(1,1,1,.75);p.c.rectangle(-100,-100,2200,1400);p.c.fill()
    T_(p,'SELFIE!',960,130,130,t,.3) if t<1.0 else T_(p,'PHOTOBOMB!',960,130,150,t,1.2)
# ---- folk ending
@sh(141.8,*[(.2+.5*i,'step',.11) for i in range(6)])
def a(p,t,T): sun(p,1600,mx(400,560,t/T),180,t);dunes(p,900);x=700+80*t;P=him(p,x+190,920,.85,1,t=t,f=1,wk=t*.95,m='smile',R=(110,120),L=(-110,90));her(p,x-60,920,.82,t=t,f=1,m='smile',sw=14*sin(t*6),R=((P['L'][0]-x+60-18)/.82,(P['L'][1]-920)/.82+488));camel(p,x-520,925,.85,1,t)
@sh(145.1,(.4,'flut',.12),(1.5,'chime',.1))
def a(p,t,T):
    gl(p,300,1620);u=e3((t-.4)/1.0);P=him(p,740,900,1,1,t=t,f=.95,m='smile',R=(200,-110),L=(180,-70+30*(1-u)),lean=.06);Q=her(p,1130,900,.98,col=RED,veil=u>.95,t=t,d=-1,f=.8,m='smile',shut=t>1.6,L=(26,60),R=(40,64),over=1)
    if u<=.95: X,Y=mx(900,1130,u),mx(480,330,u)-90*sin(pi*u);p.bl((X-130,Y),(X-60,Y-44),(X+60,Y-40),(X+130,Y+10),(X+150,Y+190),(X+90,Y+150),(X+40,Y+60),(X-60,Y+50),(X-120,Y+120),fill=RED);[star(p,X-70+i*48,Y,15,0) for i in range(4)]
    else: [star(p,1130+a_,900-b,14+4*sin(t*8+a_),0) for a_,b in((90,540),(110,440),(130,330),(64,600))]
    hearts(p,945,300,t,4,130,200) if t>1.4 else None
@sh(148.6,(.6,'pop',.13),(1.3,'chime',.1),(2.4,'chime',.08))
def a(p,t,T):
    night(p);moon(p,960,430,340);dunes(p,900);b=.05*sin(t*2);P=him(p,850,900,.85,1,t=t,f=.9,m='smile',shut=1,L=(-30,205),R=(120,110),lean=.05);her(p,1060,900,.82,t=t,d=-1,f=.9,m='smile',shut=1,L=(-20,180),R=(110,110),lean=.05);camel(p,1600,930,.8,-1,t*.4,.2);heart(p,1290,480+8*sin(t*4),1.3*pop(t,1.4));hearts(p,975,250,t,4,220,140)
    p.tx('PADHARO MHARE DES',960,1000,120*pop(t,.6),RED,0) if t>.6 else None

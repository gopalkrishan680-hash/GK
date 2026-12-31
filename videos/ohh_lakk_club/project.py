"""Loads a project file (shots) and turns frame numbers into images."""
import importlib.util,os,sys
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
import numpy as np,cv2
from ink import Ink,CR,e3,cl
import ink as I
def load(path):
    import props;props.SH.clear()
    sp=importlib.util.spec_from_file_location('shots_project',path);m=importlib.util.module_from_spec(sp);sp.loader.exec_module(m)
    m.SIZE=getattr(m,'SIZE',(1920,1080));m.SAD=getattr(m,'SAD',[]);m.SOFT=getattr(m,'SOFT',[])
    T=[s[0] for s in m.SH]
    if not T or T[0]!=0 or T!=sorted(T) or T[-1]>=m.DUR: raise SystemExit('shots must start at 0, be in time order and end before DUR')
    m.ST=T+[float(m.DUR)];return m
def frame(m,n):
    W,H=m.SIZE;T=n/30;i=max(j for j in range(len(m.SH)) if T>=m.ST[j]-1e-6);t=T-m.ST[i];D=m.ST[i+1]-m.ST[i];p=Ink(T,W,H);last=i==len(m.SH)-1
    u=cl(t/.24) if i else 1;v=cl((D-t)/(.5 if last else .17));a=e3(u)*e3(v);z=(1+.012*t/D)*(1+.28*(1-e3(u)) if i%3==1 else 1-.10*(1-e3(u)))
    p.dark=m.DARK(m.ST[i]+.001);m.back(p,T,i);m.front(p,T,i)
    c=p.c;c.save();c.translate(W/2,H/2);c.scale(z,z);c.translate(-W/2,-H/2);m.SH[i][1](p,t,D);c.restore();im=p.img()
    if a<.999:
        s=11*(1-a)
        if s>.4: im=cv2.GaussianBlur(im,(0,0),s)
        im=(im*a+np.array((I.DK if p.dark else (.93,.84,.93))[::-1])*255*(1-a)+.5).astype(np.uint8)
    return im

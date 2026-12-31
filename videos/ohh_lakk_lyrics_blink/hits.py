"""every heard beat of the song: (second, strength). A slot is .375 s (half a beat); it counts only if the bass or drum really hits there."""
import numpy as np,subprocess as sp
def hits(song):
    x=np.frombuffer(sp.run(['ffmpeg','-v','error','-i',song,'-ac','1','-ar','16000','-f','f32le','-'],capture_output=True).stdout,'f4');h=80;n=1024
    X=np.lib.stride_tricks.sliding_window_view(np.pad(x,(n//2,n//2)),n)[::h]*np.hanning(n).astype('f4');F=np.abs(np.fft.rfft(X,axis=1));f=np.fft.rfftfreq(n,1/16000)
    def fl(a,b): v=np.log1p(F[:,(f>a)&(f<b)]);d=np.maximum(0,v[4:]-v[:-4]).mean(1);return np.r_[0,0,d,0,0]
    lo,mid=fl(35,160),fl(1500,7000);t=np.arange(len(lo))*h/16000;out=[]
    for k in range(int(132.2/.375)):
        c=k*.375+.03;w=(t>c-.07)&(t<c+.09);out.append((c,lo[w].max(),mid[w].max()))
    return np.array(out)
if __name__=='__main__':
    H=hits('../v5/v.wav');print('median',np.median(H[:,1]),np.median(H[:,2]))
    for a in range(0,132,6): s=H[(H[:,0]>=a)&(H[:,0]<a+6)];print(a,'bass',' '.join('%.1f'%v for v in s[:,1]),'| drum',' '.join('%.1f'%v for v in s[:,2]))

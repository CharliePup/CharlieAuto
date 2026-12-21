# Original ambience loops for Layby, made from noise; no recordings, no samples.
import numpy as np, subprocess, sys
SR=24000; DUR=48; N=SR*DUR
rng=np.random.default_rng(5)
def onepole(x,a):
    y=np.empty_like(x); s=0.0
    # vectorised via scipy-less trick: use lfilter-like loop in chunks
    from scipy.signal import lfilter
    return lfilter([1-a],[1,-a],x)
def loopify(x,fade=SR*3):
    # crossfade the tail into the head so the file loops without a seam
    h=x[:fade].copy(); t=x[-fade:]
    w=np.linspace(0,1,fade)
    x=x[:-fade].copy(); x[:fade]=h*w+t*(1-w)
    return x
def norm(x,peak=0.5): return x/np.max(np.abs(x))*peak
from scipy.signal import butter, sosfilt
def bp(x,lo,hi): return sosfilt(butter(4,[lo,hi],'bandpass',fs=SR,output='sos'),x)
def lp(x,f): return sosfilt(butter(4,f,'lowpass',fs=SR,output='sos'),x)
t=np.arange(N+SR*3)/SR
# rain: soft hiss + many tiny drops
n=rng.standard_normal(len(t)); rain=bp(n,800,7000)*0.35+lp(n,500)*0.4
drops=np.zeros(len(t)); idx=rng.integers(0,len(t)-400,size=DUR*60)
env=np.exp(-np.arange(300)/40.0)
for i in idx: drops[i:i+300]+=env*rng.uniform(0.2,1)*np.sin(np.arange(300)*rng.uniform(0.3,0.9))
rain=rain+bp(drops,1500,6000)*0.8
# waves: low noise with slow swells (periods divide the loop length so they loop)
n=rng.standard_normal(len(t)); base=lp(n,900)
sw=0.25+0.75*(0.5+0.5*np.sin(2*np.pi*t/8.0))**2.2*(0.7+0.3*np.sin(2*np.pi*t/24.0+1))
waves=base*sw+bp(rng.standard_normal(len(t)),1500,5000)*0.12*sw**3
# forest: wind (pink-ish) + sparse simple chirps
n=rng.standard_normal(len(t)); wind=lp(n,400)*(0.6+0.4*np.sin(2*np.pi*t/16.0))
birds=np.zeros(len(t))
for k in range(int(DUR*0.6)):
    st=rng.integers(0,len(t)-SR); f0=rng.uniform(2500,4200); L=int(SR*rng.uniform(0.06,0.14))
    for r in range(rng.integers(2,5)):
        s=st+r*int(L*1.6)
        if s+L>=len(t): break
        tt=np.arange(L)/SR; f=f0+rng.uniform(-600,900)*tt/tt[-1]
        birds[s:s+L]+=np.sin(2*np.pi*np.cumsum(f)/SR)*np.hanning(L)*rng.uniform(0.15,0.35)
forest=wind*0.8+birds
for name,x in [("rain",rain),("waves",waves),("forest",forest)]:
    x=norm(loopify(x),0.45).astype(np.float32)
    subprocess.run(["ffmpeg","-y","-loglevel","error","-f","f32le","-ar",str(SR),"-ac","1","-i","-","-c:a","libvorbis","-q:a","3",f"{name}.ogg"],input=x.tobytes(),check=True)
print("ok")

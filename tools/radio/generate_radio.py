#!/usr/bin/env python3
"""Regenerate the original synthetic radio demo clips. Requires ffmpeg with libflite, numpy and scipy."""
import json, tempfile, pathlib, subprocess, wave, hashlib
import numpy as np
from scipy.signal import butter, sosfilt
ROOT=pathlib.Path(__file__).resolve().parent
RATE=24000
phrases=json.loads((ROOT/'phrases.json').read_text())
rng=np.random.default_rng(42)
def band(samples, lo=270,hi=3600):
    return sosfilt(butter(3,[lo,hi],fs=RATE,btype='bandpass',output='sos'),samples)
def fade(x, sec=.012):
    n=min(len(x)//2,int(RATE*sec))
    if n: x[:n]*=np.linspace(0,1,n); x[-n:]*=np.linspace(1,0,n)
    return x
manifest=[]
for row in phrases:
    with tempfile.TemporaryDirectory() as d:
        f=pathlib.Path(d)/'phrase.txt'
        f.write_text(row['text'], encoding='utf8')
        pcm=subprocess.check_output(['ffmpeg','-hide_banner','-loglevel','error','-f','lavfi','-i',f'flite=textfile={f}:voice=awb','-ar',str(RATE),'-ac','1','-f','s16le','-'])
    speech=np.frombuffer(pcm,dtype='<i2').astype(float)/32768
    # Trim only low-energy leading/trailing excess. Preserve the words and consonants.
    points=np.where(np.abs(speech)>.009)[0]
    if len(points):
        speech=speech[max(0,points[0]-int(.05*RATE)):min(len(speech),points[-1]+int(.10*RATE))]
    speech=band(speech)
    # Radio compression, not aggressive distortion; keep a modest intelligibility-first level.
    speech=np.tanh(speech*3.1)
    speech=speech/max(np.max(np.abs(speech)),1e-8)*.70
    lead=int(.15*RATE); tail=int(.20*RATE)
    full=np.zeros(lead+len(speech)+tail)
    full[lead:lead+len(speech)]=speech
    noise=band(rng.standard_normal(len(full)))
    noise=noise/max(np.max(np.abs(noise)),1e-8)
    env=np.full(len(full),.024)
    env[:lead]=.115; env[-tail:]=.085
    full+=fade(noise*env,.018)
    # Quiet radio squelch / chirp at the front rather than a loud alert.
    n=int(.045*RATE); t=np.arange(n)/RATE
    full[int(.04*RATE):int(.04*RATE)+n]+=fade(.12*np.sin(2*np.pi*950*t),.008)
    full=fade(full,.016)
    full=np.clip(full,-.92,.92)
    dest=ROOT/(row['id']+'.wav')
    with wave.open(str(dest),'wb') as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
        w.writeframes((full*32767).astype('<i2').tobytes())
    manifest.append(dict(row,file=dest.name,duration_s=round(len(full)/RATE,3),sample_rate=RATE,channels=1,format="PCM s16le",source="Original text, synthetic CMU Flite AWB voice, radio processed",sha256=hashlib.sha256(dest.read_bytes()).hexdigest()))
(ROOT/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
print(f'Generated {len(manifest)} valid synthetic clips')

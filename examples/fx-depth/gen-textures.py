#!/usr/bin/env python3
"""Generate the fx probe textures procedurally and write a texture-set batch payload."""
import base64,io,json,random
from pathlib import Path
from PIL import Image
OUT=Path('/home/ubuntu/devin-evidence/fx-depth/textures')
OUT.mkdir(parents=True,exist_ok=True)
random.seed(20260103)

def save(im,name):
    b=io.BytesIO(); im.save(b,'PNG'); im.save(OUT/f'{name}.png')
    return base64.b64encode(b.getvalue()).decode()

# particle: bright magenta-white sparkle cross on transparent 16x16
im=Image.new('RGBA',(16,16),(0,0,0,0)); px=im.load()
for dx,dy in [(8,2),(8,14),(2,8),(14,8)]:
    px[dx,dy]=(255,120,255,255)
for d in range(3,14):
    px[d,8]=(255,80,255,220); px[8,d]=(255,80,255,220)
for x,y in [(8,8),(7,7),(9,9),(7,9),(9,7)]:
    px[x,y]=(255,255,255,255)
sp=save(im,'fx_sparkle')

# bolt item: orange bolt diagonal on transparent
im=Image.new('RGBA',(16,16),(0,0,0,0)); px=im.load()
for i in range(5):
    for j in range(4):
        x,y=10-i+j%2, 2+i*2+j//2
        if 0<=x<16 and 0<=y<16: px[x,y]=(255,160,40,255)
for i in range(3):
    px[5+i,13]=(255,220,120,255)
bt=save(im,'fx_bolt')

payload={'textures':[
    {'name':'fx_sparkle','type':'particle','pngBase64':sp},
    {'name':'fx_bolt','type':'item','pngBase64':bt},
]}
(OUT/'texture-set.json').write_text(json.dumps(payload))
print('wrote fx_sparkle/fx_bolt textures and texture-set.json')

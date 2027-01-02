#!/usr/bin/env python3
"""Generate the probe-block texture procedurally and write a texture-set batch payload."""
import base64,io,json,random
from pathlib import Path
from PIL import Image
random.seed(20260102)
OUT=Path('/home/ubuntu/devin-evidence/gui-fluid-depth/textures')
OUT.mkdir(parents=True,exist_ok=True)

im=Image.new('RGBA',(16,16))
px=im.load()
for y in range(16):
    for x in range(16):
        d=random.randint(-14,14)
        base=(40+d,150+d,220+d)
        px[x,y]=(max(0,min(255,base[0])),max(0,min(255,base[1])),max(0,min(255,base[2])),255)
# white probe crosshair so the block is unmistakable in-world
for cx,cy in [(7,7),(8,7),(7,8),(8,8)]:
    px[cx,cy]=(255,255,255,255)
for i in range(16):
    px[i,0]=(250,240,120,255); px[i,15]=(250,240,120,255); px[0,i]=(250,240,120,255); px[15,i]=(250,240,120,255)

buf=io.BytesIO(); im.save(buf,'PNG')
im.save(OUT/'guiprobe_block.png')
payload={'textures':[
    {'name':'guiprobe_block','type':'block','pngBase64':base64.b64encode(buf.getvalue()).decode()},
]}
(OUT/'texture-set.json').write_text(json.dumps(payload))
print('wrote',OUT/'guiprobe_block.png','and texture-set.json')

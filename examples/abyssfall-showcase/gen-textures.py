#!/usr/bin/env python3
"""Generate the Abyssfall showcase textures procedurally and write the texture-set batch payload."""
import base64,io,json,random
from pathlib import Path
from PIL import Image
OUT=Path('/home/ubuntu/devin-evidence/abyssfall-showcase/textures')
OUT.mkdir(parents=True,exist_ok=True)
random.seed(20260113)
entries=[]

def save(im,name,typ):
    b=io.BytesIO(); im.save(b,'PNG'); im.save(OUT/f'{name}.png')
    entries.append({'name':name,'type':typ,'pngBase64':base64.b64encode(b.getvalue()).decode()})

def noise_base(size,base,spread):
    im=Image.new('RGBA',(size,size),(0,0,0,0)); px=im.load()
    for y in range(size):
        for x in range(size):
            px[x,y]=tuple(min(255,max(0,c+random.randint(-spread,spread))) for c in base)+(255,)
    return im,px

def spot(px,x,y,r,color,size):
    for dy in range(-r,r+1):
        for dx in range(-r,r+1):
            xx,yy=x+dx,y+dy
            if 0<=xx<size and 0<=yy<size and dx*dx+dy*dy<=r*r: px[xx,yy]=color

# boss entity texture 64x64 biped layout: deep void-black mass with cyan glowing eyes
im,px=noise_base(64,(12,8,28),10)
for _ in range(36):spot(px,random.randint(4,60),random.randint(4,60),random.randint(1,2),(20,90,110,255),64)
# bright cyan eye cluster in the head region (biped head: x 8-24, y 8-16)
for x,y in [(12,11),(13,11),(19,11),(20,11)]:
    px[x,y]=(120,255,255,255)
save(im,'abyssaltyrant','entity')

# cultist entity texture: hooded dark violet
im,px=noise_base(64,(30,14,44),10)
for _ in range(24):spot(px,random.randint(4,60),random.randint(4,60),random.randint(1,2),(60,20,90,255),64)
for x,y in [(12,11),(19,11)]:
    px[x,y]=(255,80,200,255)
save(im,'abyssalcultist','entity')

# wand item: violet crystal rod diagonal
im=Image.new('RGBA',(16,16),(0,0,0,0)); px=im.load()
for i in range(10):
    for w in range(2):
        x,y=3+i,12-i+w
        if 0<=x<16 and 0<=y<16: px[x,y]=(90,40,140,255)
for x,y in [(12,2),(13,2),(12,3),(13,3),(11,3),(14,2)]:
    px[x,y]=(200,120,255,255)
save(im,'void_wand','item')

# bolt item: small cyan bolt
im=Image.new('RGBA',(16,16),(0,0,0,0)); px=im.load()
for i in range(5):
    for j in range(3):
        x,y=10-i+j%2,3+i*2+j//2
        if 0<=x<16 and 0<=y<16: px[x,y]=(80,220,255,255)
save(im,'void_bolt','item')

# particle: cyan-cyan mote dot with glow
im=Image.new('RGBA',(16,16),(0,0,0,0)); px=im.load()
for d in range(5,11):
    px[d,8]=(60,200,255,180); px[8,d]=(60,200,255,180)
for x,y in [(8,8),(7,8),(9,8),(8,7),(8,9)]:
    px[x,y]=(220,255,255,255)
save(im,'abyssal_mote','particle')

payload={'textures':entries}
(OUT/'texture-set.json').write_text(json.dumps(payload))
print('wrote',len(entries),'textures')

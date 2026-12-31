#!/usr/bin/env python3
"""Generate showcase texture PNGs procedurally and write a texture-set batch payload."""
import base64,io,json,random
from pathlib import Path
from PIL import Image
random.seed(20261230)
OUT=Path('/home/ubuntu/devin-evidence/verdant-showcase/textures')
OUT.mkdir(parents=True,exist_ok=True)

def noise_base(size,base,spread=18):
 im=Image.new('RGBA',(size,size))
 px=im.load()
 for y in range(size):
  for x in range(size):
   d=random.randint(-spread,spread)
   px[x,y]=(max(0,min(255,base[0]+d)),max(0,min(255,base[1]+d)),max(0,min(255,base[2]+d)),255)
 return im

def spot(im,cx,cy,r,color,size):
 px=im.load()
 for y in range(size):
  for x in range(size):
   if (x-cx)**2+(y-cy)**2<=r*r:px[x,y]=color+(255,)

def buf(im):
 b=io.BytesIO();im.save(b,'PNG')
 return b.getvalue()

textures=[]
def add(name,ttype,im):
 path=OUT/f'{name}.png';im.save(path)
 textures.append({'name':name,'type':ttype,'pngBase64':base64.b64encode(buf(im)).decode()})

# voidite ore: dark end-stone-ish base with vivid purple crystals
im=noise_base(16,(26,52,18))
for _ in range(7):spot(im,random.randint(2,13),random.randint(2,13),random.randint(1,2),(90,240,30),16)
add('verdantine_ore','block',im)
# raw voidite item: chunky purple crystal cluster on transparent
im=Image.new('RGBA',(16,16),(0,0,0,0))
for _ in range(9):spot(im,random.randint(4,12),random.randint(4,12),random.randint(1,2),(80,210,25),16)
add('verdantine_raw','item',im)
# voidite ingot: bright horizontal bar
im=Image.new('RGBA',(16,16),(0,0,0,0));px=im.load()
for y in range(6,10):
 for x in range(3,13):
  shade=200+((x+y)%2)*30
  px[x,y]=(shade//2+60,40,min(255,shade+40),255)
add('verdantine_ingot','item',im)
# void portal block: swirling purple vertical stripes
im=Image.new('RGBA',(16,16));px=im.load()
for y in range(16):
 for x in range(16):
  v=int(120+80*((x*3+y*5)%7)/7)
  px[x,y]=(v//2,10,min(255,v+60),255)
add('verdant_portal','block',im)
# igniter: purple crystal wand
im=Image.new('RGBA',(16,16),(0,0,0,0));px=im.load()
for i in range(4,12):px[i,16-i]=(90,60,40,255)
for y in range(2,7):
 for x in range(2,7):
  if (x-4)**2+(y-4)**2<=6:px[x,y]=(190,80,240,255)
add('verdant_igniter','item',im)
# boss entity texture 64x64: dark purple mass with glowing eyes region
im=noise_base(64,(16,40,10),12)
for _ in range(30):spot(im,random.randint(4,60),random.randint(4,60),random.randint(1,3),(55,170,20),64)
add('verdantbloom','block',im)
# void coin: golden-purple coin
im=Image.new('RGBA',(16,16),(0,0,0,0))
for y in range(16):
 for x in range(16):
  if (x-8)**2+(y-8)**2<=30:
   px=im.load();px[x,y]=(200,140,230,255) if (x-8)**2+(y-8)**2<=20 else (120,70,160,255)
add('verdant_coin','item',im)
# lava rod: orange-red fishing rod diagonal
im=Image.new('RGBA',(16,16),(0,0,0,0));px=im.load()
for i in range(2,13):px[i,14-i]=(200,90,30,255)
for y in range(11,15):
 for x in range(11,15):
  if (x-12)**2+(y-12)**2<=3:px[x,y]=(255,160,40,255)
add('verdant_disc','item',im)
im=noise_base(16,(30,90,40))
for i in range(4,12):
 for j in range(4,12):
  if (i-8)**2+(j-8)**2<=12:px2=im.load();px2[i,j]=(80,200,90,255)
add('verdantgrace','effect',im)
json.dump({'textures':textures},open(OUT/'texture-set-batch.json','w'))
print('generated',len(textures),'textures')

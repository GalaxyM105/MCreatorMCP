#!/usr/bin/env python3
"""Compose the visible-mod showcase in a fresh workspace through canonical mcpext orchestration tools."""
import json,time,urllib.request
from pathlib import Path
EV=Path('/home/ubuntu/devin-evidence/verdant-showcase')
WS='/home/ubuntu/MCreatorWorkspaces/mcreator20263_verdant/verdant.mcreator'
LOG=[]

def rpc(name,args,port=3025,timeout=420):
    p={'jsonrpc':'2.0','id':1,'method':'tools/call','params':{'name':name,'arguments':args}}
    r=urllib.request.Request(f'http://localhost:{port}/mcp',data=json.dumps(p).encode(),headers={'Content-Type':'application/json'})
    try:envelope=json.load(urllib.request.urlopen(r,timeout=timeout))
    except Exception as e:return {'isError':True,'text':f'transport error: {type(e).__name__}: {e}','parsed':None}
    d=envelope.get('result',{})
    text=''.join(c.get('text','') for c in d.get('content',[]))
    try:parsed=json.loads(text) if text.strip().startswith('{') else None
    except Exception:parsed=None
    return {'isError':bool(d.get('isError')) or 'error' in envelope,'text':text,'parsed':parsed}

def step(label,name,args,port=3025,timeout=420):
    r=rpc(name,args,port=port,timeout=timeout)
    ok=not r['isError']
    LOG.append({'step':label,'tool':name,'ok':ok,'text':r['text'][:600]})
    print(('PASS' if ok else 'FAIL'),label,'-',r['text'][:130].replace('\n',' '))
    (EV/'composition-log.json').write_text(json.dumps(LOG,indent=1)+'\n')
    return r

# 0. create the workspace when missing, open it when it already exists
wsdir=str(Path(WS).parent)
if Path(WS).exists():
    step('open-existing-workspace','openWorkspace',{'workspacePath':WS},port=5175)
else:
    step('create-workspace','createWorkspace',{'workspacePath':wsdir,'modid':'verdant','modName':'Verdanthearth','openWorkspace':'true'},port=5175,timeout=600)
    deadline=time.time()+420
    while time.time()<deadline:
        if (Path(wsdir)/'.mcreator'/'setupInfo').exists():break
        time.sleep(5)
    print('setupInfo present:',(Path(wsdir)/'.mcreator'/'setupInfo').exists())

# 0b. rebind built-in MCP to the showcase workspace before composition and hard-stop
# unless it reports the showcase workspace as the MCP-selected one: the built-in MCP
# serves the workspace whose per-window toolbar MCP toggle is selected, not the
# last-opened window, so writes land in the wrong workspace without this preflight.
rebind=step('rebind-builtin','mcpext_open_workspace',{'workspacePath':WS})
selected=bool(rebind['parsed'] and rebind['parsed'].get('workspaceSelectedForMcp'))
if not selected:
    raise SystemExit('hard stop: verdant workspace is not the MCP-selected workspace; '
        'restart MCreator and open only the verdant workspace before composing')

# 1. texture batch
batch=json.loads((EV/'textures/texture-set-batch.json').read_text())
step('texture-set','mcpext_create_texture_set',batch)

# 2. material progression: Verdantine
step('material-progression','mcpext_create_material_progression',{
 'materialName':'Verdantine','oreTexture':'verdantine_ore','rawItemTexture':'verdantine_raw','processedItemTexture':'verdantine_ingot',
 'armorTextureTemplate':'Standard'})

# 3. custom plant: Verdantbloom with overworld flower worldgen
step('plant','mcpext_create_plant',{
 'elementName':'Verdantbloom','displayName':'Verdantbloom','texture':'verdantbloom',
 'generationType':'Flower','frequencyOnChunks':8,'generateFeature':True,
 'emissiveRendering':True,'hardness':0.0})

# 4. potion effect: Verdantgrace beneficial effect
step('potion-effect','mcpext_create_potion_effect',{
 'elementName':'Verdantgrace','displayName':'Verdantgrace','category':'BENEFICIAL',
 'color':'#3AA84A','particle':'minecraft:happy_villager','renderInHUD':True,'renderInInventory':True})

# 5. potion: Verdantgrace brew
step('potion','mcpext_create_potion',{
 'elementName':'VerdantgraceBrew','potionName':'Potion of Verdantgrace',
 'splashName':'Splash Potion of Verdantgrace','lingeringName':'Lingering Potion of Verdantgrace',
 'arrowName':'Arrow of Verdantgrace',
 'effects':[{'effect':'CUSTOM:Verdantgrace','duration':3600,'amplifier':0}]})

# 6. enchantment: Photosynthesis treasure enchantment
step('enchantment','mcpext_create_enchantment',{
 'elementName':'Photosynthesis','displayName':'Photosynthesis','maxLevel':3,'weight':2,
 'treasure':True,'supportedItems':['minecraft:iron_chestplate','minecraft:leather_chestplate','minecraft:chainmail_chestplate','minecraft:golden_chestplate','minecraft:diamond_chestplate','minecraft:netherite_chestplate'],'anvilCost':4})

# 7. music disc: Verdant theme using a vanilla sound event
step('music-disc','mcpext_create_music_disc',{
 'elementName':'VerdantTheme','displayName':'Music Disc','texture':'verdant_disc',
 'musicDiscDescription':'Verdant Theme','soundEvent':'minecraft:music_disc.pigstep',
 'lengthInTicks':3000,'rarity':'RARE','comparatorOutput':7})

# 8. HUD overlay: verdant banner
step('hud-overlay','mcpext_create_hud_overlay',{
 'elementName':'VerdantBanner','text':'Verdanthearth','overlayTarget':'Ingame',
 'x':4,'y':4,'color':'#3AA84A','shadow':True,'priority':'HIGH'})

# 9. villager economy
step('villager-economy','mcpext_create_villager_economy',{
 'economyName':'Verdtrader','currencyTexture':'verdant_coin','currencyRarity':'RARE',
 'pointOfInterest':'CUSTOM:VerdantineOre','professionColor':'#3AA84A',
 'trades':[{'price1':'currency','countPrice1':5,'offer':'CUSTOM:RawVerdantine','countOffer':2},
           {'price1':'CUSTOM:VerdantineIngot','countPrice1':3,'offer':'currency','countOffer':8}]})

done=sum(1 for x in LOG if x['ok']);total=len(LOG)
print(f'composition: {done}/{total} steps ok')
(EV/'composition-log.json').write_text(json.dumps(LOG,indent=1)+'\n')
if done!=total:
    raise SystemExit(f'composition incomplete: {total-done} step(s) failed')
if done!=total:
    raise SystemExit(f'composition incomplete: {total-done} step(s) failed')

#!/usr/bin/env python3
"""Compose the visible-mod showcase in a fresh workspace through canonical mcpext orchestration tools."""
import json,time,urllib.request
from pathlib import Path
EV=Path('/home/ubuntu/devin-evidence/visible-mod-showcase')
WS='/home/ubuntu/MCreatorWorkspaces/mcreator20263_showcase/showcase.mcreator'
LOG=[]

def rpc(name,args,port=3025,timeout=420):
    p={'jsonrpc':'2.0','id':1,'method':'tools/call','params':{'name':name,'arguments':args}}
    r=urllib.request.Request(f'http://localhost:{port}/mcp',data=json.dumps(p).encode(),headers={'Content-Type':'application/json'})
    d=json.load(urllib.request.urlopen(r,timeout=timeout)).get('result',{})
    text=''.join(c.get('text','') for c in d.get('content',[]))
    try:parsed=json.loads(text) if text.strip().startswith('{') else None
    except Exception:parsed=None
    return {'isError':bool(d.get('isError')),'text':text,'parsed':parsed}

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
    step('create-workspace','createWorkspace',{'workspacePath':wsdir,'modid':'showcase','modName':'Visible Showcase','openWorkspace':'true'},port=5175,timeout=600)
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
    raise SystemExit('hard stop: showcase workspace is not the MCP-selected workspace; '
        'restart MCreator and open only the showcase workspace before composing')

# 1. texture batch
batch=json.loads((EV/'textures/texture-set-batch.json').read_text())
step('texture-set','mcpext_create_texture_set',batch)

# 2. material progression: Voidite
step('material-progression','mcpext_create_material_progression',{
 'materialName':'Voidite','oreTexture':'voidite_ore','rawItemTexture':'voidite_raw','processedItemTexture':'voidite_ingot',
 'armorTextureTemplate':'Standard'})

# 3. dimension realm: VoidDepths
step('dimension-realm','mcpext_create_dimension_realm',{
 'realmName':'VoidDepths','igniterTexture':'void_igniter','portalTexture':'void_portal',
 'worldGenType':'normal','skyColor':'#1A0B2E','fogColor':'#2A1040','waterColor':'#3A1660','waterFogColor':'#2A0E48',
 'grassColor':'#4A2A6E','foliageColor':'#5A3A7E','groundBlock':'minecraft:end_stone','undergroundBlock':'minecraft:end_stone',
 'mainFillerBlock':'minecraft:end_stone','fluidBlock':'lava','seaLevel':63,'featureBlock':'glowstone','particle':'minecraft:portal',
 'ambientLight':0.1,'portalLuminance':15})

# 4. boss encounter: VoidTitan
step('boss-encounter','mcpext_create_boss_encounter',{
 'encounterName':'VoidTitan','texture':'voidtitan','health':300,'attackStrength':10,'armorBaseValue':8,
 'knockbackResistance':0.8,'movementSpeed':0.3,'followRange':40,'trackingRange':48,
 'bossBarColor':'PURPLE','bossBarType':'PROGRESS','rangedAttackInterval':30,'rangedAttackRadius':24,
 'projectileDamage':8,'projectilePower':1.4,'projectileShowParticles':True,'xpAmount':120})

# 5. lava fishing mechanic
step('fishing-mechanic','mcpext_create_custom_fishing_mechanic',{
 'mechanicName':'Lavafishing','targetFluid':'minecraft:lava','texture':'lava_rod','displayName':'Voidite Lava Rod',
 'fireResistant':True,'rarity':'RARE','biteSound':'minecraft:block.lava.pop',
 'trackingParticle':'minecraft:flame','splashParticle':'minecraft:lava',
 'catches':[{'item':'CUSTOM:RawVoidite','weight':60,'count':2},
            {'item':'minecraft:magma_block','weight':30,'count':3},
            {'item':'minecraft:blaze_rod','weight':10,'count':1}]})

# 6. villager economy
step('villager-economy','mcpext_create_villager_economy',{
 'economyName':'Voidtrader','currencyTexture':'void_coin','currencyRarity':'RARE',
 'pointOfInterest':'CUSTOM:VoiditeOre','professionColor':'#5A2A8A',
 'trades':[{'price1':'currency','countPrice1':5,'offer':'CUSTOM:RawVoidite','countOffer':2},
           {'price1':'CUSTOM:VoiditeIngot','countPrice1':3,'offer':'currency','countOffer':8}]})

done=sum(1 for x in LOG if x['ok']);total=len(LOG)
print(f'composition: {done}/{total} steps ok')
(EV/'composition-log.json').write_text(json.dumps(LOG,indent=1)+'\n')

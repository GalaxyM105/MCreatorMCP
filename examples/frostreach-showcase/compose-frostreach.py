#!/usr/bin/env python3
"""Compose the visible-mod showcase in a fresh workspace through canonical mcpext orchestration tools."""
import json,time,urllib.request
from pathlib import Path
EV=Path('/home/ubuntu/devin-evidence/frostreach-showcase')
WS='/home/ubuntu/MCreatorWorkspaces/mcreator20263_frostreach/frostreach.mcreator'
LOG=[]

def rpc(name,args,port=3025,timeout=420):
    p={'jsonrpc':'2.0','id':1,'method':'tools/call','params':{'name':name,'arguments':args}}
    r=urllib.request.Request(f'http://localhost:{port}/mcp',data=json.dumps(p).encode(),headers={'Content-Type':'application/json'})
    envelope=json.load(urllib.request.urlopen(r,timeout=timeout))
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
    step('create-workspace','createWorkspace',{'workspacePath':wsdir,'modid':'frostreach','modName':'Frostreach','openWorkspace':'true'},port=5175,timeout=600)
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
    raise SystemExit('hard stop: frostreach workspace is not the MCP-selected workspace; '
        'restart MCreator and open only the frostreach workspace before composing')

# 1. texture batch
batch=json.loads((EV/'textures/texture-set-batch.json').read_text())
step('texture-set','mcpext_create_texture_set',batch)

# 2. material progression: Frostbite
step('material-progression','mcpext_create_material_progression',{
 'materialName':'Frostbite','oreTexture':'frostbite_ore','rawItemTexture':'frostbite_raw','processedItemTexture':'frostbite_ingot',
 'armorTextureTemplate':'Standard'})

# 3. projectile wand: Frostbolt Wand
step('projectile-wand','mcpext_create_projectile_wand',{
 'wandName':'FrostboltWand','displayName':'Frostbolt Wand','wandTexture':'frost_wand',
 'projectileDamage':7,'projectileKnockback':1.2,'projectileShowParticles':True,
 'projectileActionSound':'minecraft:entity.snowball.throw','rarity':'RARE','enchantability':16})

# 4. dimension realm: Frostreach
step('dimension-realm','mcpext_create_dimension_realm',{
 'realmName':'Frostreach','igniterTexture':'frost_igniter','portalTexture':'frost_portal',
 'worldGenType':'normal','skyColor':'#B8D8F0','fogColor':'#A8CCE8','waterColor':'#3A6EA8','waterFogColor':'#2A5688',
 'grassColor':'#D8E8F8','foliageColor':'#C8DDF0','groundBlock':'minecraft:snow_block','undergroundBlock':'minecraft:packed_ice',
 'mainFillerBlock':'minecraft:blue_ice','fluidBlock':'water','seaLevel':63,'featureBlock':'packed_ice','particle':'minecraft:snowflake',
 'ambientLight':0.0,'portalLuminance':11})

# 5. animated creature: Frostbiter
step('animated-creature','mcpext_create_animated_creature',{
 'creatureName':'Frostbiter','texture':'frostbiter','animationPreset':'pulse',
 'health':120,'attackStrength':8,'armorBaseValue':6,'movementSpeed':0.32,'followRange':32,
 'immuneToDrowning':True,'immuneToFallDamage':True,'xpAmount':40})

# 6. treasure structure: FrostShrine in the Frostreach biome
step('treasure-structure','mcpext_create_treasure_structure',{
 'treasureName':'FrostShrine','width':9,'height':6,'depth':9,
 'floorBlock':'minecraft:packed_ice','wallBlock':'minecraft:blue_ice','roofBlock':'minecraft:snow_block',
 'lightBlock':'minecraft:sea_lantern','biomes':['CUSTOM:FrostreachBiome'],
 'lootPools':[{'rolls':3,'entries':[{'item':'CUSTOM:FrostbiteIngot','weight':5,'count':2},{'item':'CUSTOM:RawFrostbite','weight':8,'count':3},{'item':'minecraft:diamond','weight':2,'count':1}]}]})

# 7. villager economy
step('villager-economy','mcpext_create_villager_economy',{
 'economyName':'Frosttrader','currencyTexture':'frost_coin','currencyRarity':'RARE',
 'pointOfInterest':'CUSTOM:FrostbiteOre','professionColor':'#3A6EA8',
 'trades':[{'price1':'currency','countPrice1':5,'offer':'CUSTOM:RawFrostbite','countOffer':2},
           {'price1':'CUSTOM:FrostbiteIngot','countPrice1':3,'offer':'currency','countOffer':8}]})

done=sum(1 for x in LOG if x['ok']);total=len(LOG)
print(f'composition: {done}/{total} steps ok')
(EV/'composition-log.json').write_text(json.dumps(LOG,indent=1)+'\n')
if done!=total:
    raise SystemExit(f'composition incomplete: {total-done} step(s) failed')
if done!=total:
    raise SystemExit(f'composition incomplete: {total-done} step(s) failed')

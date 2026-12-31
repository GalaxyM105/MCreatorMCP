#!/usr/bin/env python3
"""Compose the visible-mod showcase in a fresh workspace through canonical mcpext orchestration tools."""
import json,time,urllib.request
from pathlib import Path
EV=Path('/home/ubuntu/devin-evidence/emberlands-showcase')
WS='/home/ubuntu/MCreatorWorkspaces/mcreator20263_emberlands/emberlands.mcreator'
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
    step('create-workspace','createWorkspace',{'workspacePath':wsdir,'modid':'emberlands','modName':'Emberlands','openWorkspace':'true'},port=5175,timeout=600)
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
    raise SystemExit('hard stop: emberlands workspace is not the MCP-selected workspace; '
        'restart MCreator and open only the emberlands workspace before composing')

# 1. texture batch
batch=json.loads((EV/'textures/texture-set-batch.json').read_text())
step('texture-set','mcpext_create_texture_set',batch)

# 2. material progression: Cinderite
step('material-progression','mcpext_create_material_progression',{
 'materialName':'Cinderite','oreTexture':'cinderite_ore','rawItemTexture':'cinderite_raw','processedItemTexture':'cinderite_ingot',
 'armorTextureTemplate':'Standard'})

# 3. armor set bonus: fire resistance when wearing the full Cinderite set
step('armor-set-bonus','mcpext_create_armor_set_bonus',{
 'armorElementName':'CinderiteArmor','procedureName':'CinderiteSetBonus',
 'potionEffect':'minecraft:fire_resistance','effectAmplifier':0,'effectDurationTicks':400,
 'spawnParticles':True,'particle':'minecraft:flame','particleCount':4})

# 4. elemental weapon: Firebrand fire-aspect sword
step('elemental-weapon','mcpext_create_elemental_weapon',{
 'elementName':'Firebrand','displayName':'Firebrand','texture':'firebrand','element':'fire',
 'damageVsEntity':9,'fireSeconds':6,'particle':'minecraft:flame','particleCount':12,
 'enchantability':14,'immuneToFire':True})

# 5. dimension realm: Emberlands
step('dimension-realm','mcpext_create_dimension_realm',{
 'realmName':'Emberlands','igniterTexture':'ember_igniter','portalTexture':'ember_portal',
 'worldGenType':'normal','skyColor':'#2E0E05','fogColor':'#401506','waterColor':'#602008','waterFogColor':'#481604',
 'grassColor':'#6E2E10','foliageColor':'#7E3A14','groundBlock':'minecraft:netherrack','undergroundBlock':'minecraft:blackstone',
 'mainFillerBlock':'minecraft:basalt','fluidBlock':'lava','seaLevel':63,'featureBlock':'magma_block','particle':'minecraft:flame',
 'ambientLight':0.15,'portalLuminance':15})

# 6. canonical ore feature: Cinderite veins inside the Emberlands biome
step('ore-feature','mcpext_create_ore_feature',{
 'elementName':'EmberlandsCinderiteVeins','oreBlock':'CUSTOM:CinderiteOre','veinSize':9,'countPerChunk':10,
 'targetTag':'minecraft:base_stone_nether',
 'minY':-32,'maxY':96,'restrictionBiomes':['CUSTOM:EmberlandsBiome']})

# 7. canonical spring feature: lava springs in the Emberlands biome
step('spring-feature','mcpext_create_spring_feature',{
 'elementName':'EmberlandsLavaSprings','fluid':'minecraft:lava','count':20,
 'restrictionBiomes':['CUSTOM:EmberlandsBiome'],'validBlocks':['minecraft:netherrack','minecraft:blackstone','minecraft:basalt']})

# 8. boss encounter: Emberwing
step('boss-encounter','mcpext_create_boss_encounter',{
 'encounterName':'Emberwing','texture':'emberwing','health':350,'attackStrength':12,'armorBaseValue':10,
 'knockbackResistance':0.7,'movementSpeed':0.35,'followRange':40,'trackingRange':48,
 'bossBarColor':'RED','bossBarType':'PROGRESS','rangedAttackInterval':25,'rangedAttackRadius':24,
 'projectileDamage':9,'projectilePower':1.5,'projectileShowParticles':True,'xpAmount':150})

# 9. villager economy
step('villager-economy','mcpext_create_villager_economy',{
 'economyName':'Embertrader','currencyTexture':'ember_coin','currencyRarity':'RARE',
 'pointOfInterest':'CUSTOM:CinderiteOre','professionColor':'#8A3A1A',
 'trades':[{'price1':'currency','countPrice1':5,'offer':'CUSTOM:RawCinderite','countOffer':2},
           {'price1':'CUSTOM:CinderiteIngot','countPrice1':3,'offer':'currency','countOffer':8}]})

done=sum(1 for x in LOG if x['ok']);total=len(LOG)
print(f'composition: {done}/{total} steps ok')
(EV/'composition-log.json').write_text(json.dumps(LOG,indent=1)+'\n')

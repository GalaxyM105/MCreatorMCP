#!/usr/bin/env python3
"""Compose the Abyssfall capstone boss-battle showcase in a fresh workspace through canonical
mcpext orchestration tools: a naturally generating boss arena with an embedded ranged boss,
escalating raid-invasion waves of custom cultists, natural cultist spawns, a projectile wand
for the player, and a custom ambient particle effect — all in one mod, exercised together."""
import json,time,urllib.request
from pathlib import Path
EV=Path('/home/ubuntu/devin-evidence/abyssfall-showcase')
WS='/home/ubuntu/MCreatorWorkspaces/mcreator20263_abyssfall/abyssfall.mcreator'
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

wsdir=str(Path(WS).parent)
if Path(WS).exists():
    step('open-existing-workspace','openWorkspace',{'workspacePath':WS},port=5175)
else:
    step('create-workspace','createWorkspace',{'workspacePath':wsdir,'modid':'abyssfall','modName':'Abyssfall','openWorkspace':'true'},port=5175,timeout=600)
    deadline=time.time()+420
    while time.time()<deadline:
        if (Path(wsdir)/'.mcreator'/'setupInfo').exists():break
        time.sleep(5)
    print('setupInfo present:',(Path(wsdir)/'.mcreator'/'setupInfo').exists())

rebind=step('rebind-builtin','mcpext_open_workspace',{'workspacePath':WS})
selected=bool(rebind['parsed'] and rebind['parsed'].get('workspaceSelectedForMcp'))
print('workspaceSelectedForMcp:',selected)
if not selected:
    raise SystemExit('hard stop: abyssfall workspace is not the MCP-selected workspace; '
        'restart MCreator and open only the abyssfall workspace before composing')

# 1. texture batch
batch=json.loads((EV/'textures/texture-set.json').read_text())
step('texture-set','mcpext_create_texture_set',batch)

# 2. custom ambient particle first: the boss aura command references it, and both exist in
# the built mod regardless of creation order
step('particle','mcpext_create_particle_effect',{
 'elementName':'AbyssalMote','texture':'abyssal_mote',
 'scale':2.2,'emissiveRendering':True,'alwaysShow':True,
 'maxAge':70,'maxAgeDiff':20,'gravity':-0.02,'speedFactor':0.05})

# 3. natural spawn: AbyssalCultist monster spawning across the overworld — the raid
# references this element, so it must exist first
step('natural-spawn','mcpext_create_natural_spawn',{
 'elementName':'AbyssalCultist','texture':'abyssalcultist','model':'Biped','aiBase':'Zombie',
 'health':30,'weight':30,'minGroupSize':1,'maxGroupSize':3,'spawnType':'monster',
 'despawnWhenIdle':True})

# 4. raid invasion: four escalating waves cycling cultists and husks
step('raid-invasion','mcpext_create_raid_invasion',{
 'name':'abyssal_raid',
 'mobs':['CUSTOM:AbyssalCultist','minecraft:husk'],
 'waves':4,'baseCount':2,'scalePerWave':2})

# 5. bolt item form for the wand projectile
step('bolt-item','mcpext_create_item',{
 'elementName':'VoidBoltItem','displayName':'Void Bolt','texture':'void_bolt','creativeTab':'MATERIALS'})

# 6. boss arena: naturally generating structure with embedded ranged boss; the boss aura
# rains the custom particle and its arrival bursts them in a column
step('boss-arena','mcpext_create_boss_arena',{
 'arenaName':'AbyssalArena','bossName':'AbyssalTyrant','texture':'abyssaltyrant','model':'Biped',
 'arenaSize':21,'includeBossInStructure':True,
 'health':320,'attackStrength':10,'armorBaseValue':8,'knockbackResistance':0.85,
 'movementSpeed':0.27,'followRange':40,'trackingRange':48,
 'bossBarColor':'PURPLE','bossBarType':'PROGRESS',
 'rangedAttackInterval':24,'rangedAttackRadius':26,
 'projectileDamage':7,'projectilePower':1.3,'projectileShowParticles':True,'xpAmount':150,
 'auraCommand':'particle abyssfall:abyssal_mote ~ ~1.2 ~ 0.6 1.2 0.6 0 3 force',
 'arrivalCommand':'particle abyssfall:abyssal_mote ~ ~1 ~ 0.4 3.0 0.4 0 120 force'})

# 7. projectile wand: the player's counter-weapon — fast straight bolts, heavy damage
step('wand','mcpext_create_projectile_wand',{
 'wandName':'VoidWand','wandTexture':'void_wand','displayName':'Void Wand',
 'projectileItem':'CUSTOM:VoidBoltItem','projectileDamage':18.0,
 'projectileDisableGravity':True,'projectileDisableAmmoCheck':True,
 'damageCount':0,'creativeTab':'COMBAT','rarity':'EPIC'})

# 8. validation + build
step('validate','mcpext_validate_workspace',{})
step('build','buildWorkspace',{},port=5175,timeout=1200)
deadline=time.time()+1500
build_ok=False
while time.time()<deadline:
    prog=rpc('getBuildProgress',{'maxChars':500000},port=5175,timeout=60)
    text=prog['text']
    if '"status":"ERROR"' in text:break
    if '"status":"READY"' in text and 'BUILD SUCCESSFUL' in text:
        build_ok=True;break
    time.sleep(10)
print('build successful:',build_ok)
if not build_ok:
    LOG.append({'step':'build-wait','ok':False,'text':'build did not finish successfully'})
    (EV/'composition-log.json').write_text(json.dumps(LOG,indent=1)+'\n')
    raise SystemExit('build failed')

done=sum(1 for x in LOG if x['ok']);total=len(LOG)
print(f'composition: {done}/{total} steps ok')
(EV/'composition-log.json').write_text(json.dumps(LOG,indent=1)+'\n')
if done!=total:
    raise SystemExit(f'composition incomplete: {total-done} step(s) failed')

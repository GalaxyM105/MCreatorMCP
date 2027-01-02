#!/usr/bin/env python3
"""Compose the particle/projectile verification-depth probes in a fresh workspace through
canonical mcpext orchestration tools: a vivid custom particle effect spawned through the
vanilla /particle command, plus a projectile wand whose flying bolt is verified visually
and whose block impact is verified server-side through the wand impactCommand."""
import json,time,urllib.request
from pathlib import Path
EV=Path('/home/ubuntu/devin-evidence/fx-depth')
WS='/home/ubuntu/MCreatorWorkspaces/mcreator20263_fxdepth/fxdepth.mcreator'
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
    step('create-workspace','createWorkspace',{'workspacePath':wsdir,'modid':'fxdepth','modName':'FxDepth','openWorkspace':'true'},port=5175,timeout=600)
    deadline=time.time()+420
    while time.time()<deadline:
        if (Path(wsdir)/'.mcreator'/'setupInfo').exists():break
        time.sleep(5)
    print('setupInfo present:',(Path(wsdir)/'.mcreator'/'setupInfo').exists())

rebind=step('rebind-builtin','mcpext_open_workspace',{'workspacePath':WS})
selected=bool(rebind['parsed'] and rebind['parsed'].get('workspaceSelectedForMcp'))
print('workspaceSelectedForMcp:',selected)
if not selected:raise SystemExit('workspace is not MCP-selected; restart MCreator and retry')

# 1. textures (regenerate with gen-textures.py when missing)
batch=json.loads((EV/'textures/texture-set.json').read_text())
step('texture-set','mcpext_create_texture_set',batch)

# 2. bolt item form for the projectile
step('create-bolt-item','mcpext_create_item',{
 'elementName':'FxBoltItem','displayName':'Fx Bolt','texture':'fx_bolt','creativeTab':'MATERIALS'})

# 3. vivid custom particle effect: large, emissive, long-lived, always visible
step('create-particle','mcpext_create_particle_effect',{
 'elementName':'FxProbeSparkle','texture':'fx_sparkle',
 'scale':3.0,'emissiveRendering':True,'alwaysShow':True,
 'maxAge':100,'maxAgeDiff':20,'gravity':0.0,'speedFactor':0.0})

# 4. projectile wand: straight-flying high-damage bolt whose block/entity impact runs a
# server command placing a gold block at a fixed probe position — a non-vacuous impact
# signal, since nothing else in the scene can produce it
step('create-wand','mcpext_create_projectile_wand',{
 'wandName':'FxProbeWand','wandTexture':'fx_bolt','displayName':'Fx Probe Wand',
 'projectileItem':'CUSTOM:FxBoltItem','projectileDamage':100.0,
 'projectileDisableGravity':True,'projectileDisableAmmoCheck':True,
 'impactCommand':'setblock 2 72 0 minecraft:gold_block',
 'damageCount':0,'creativeTab':'TOOLS'})

print('composition complete')

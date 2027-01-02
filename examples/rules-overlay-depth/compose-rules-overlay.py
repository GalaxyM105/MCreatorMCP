#!/usr/bin/env python3
"""Compose the game-rule / HUD-overlay verification-depth probes in a fresh workspace through
canonical mcpext orchestration tools: a custom boolean game rule whose registration is proven
behaviorally (resolution, toggle, read-back persistence, negative control) and a distinctive
HUD overlay whose rendering is proven in the strict capture."""
import json,time,urllib.request
from pathlib import Path
EV=Path('/home/ubuntu/devin-evidence/rules-overlay-depth')
WS='/home/ubuntu/MCreatorWorkspaces/mcreator20263_rulesoverlay/rulesoverlay.mcreator'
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
    step('create-workspace','createWorkspace',{'workspacePath':wsdir,'modid':'rulesoverlay','modName':'RulesOverlay','openWorkspace':'true'},port=5175,timeout=600)
    deadline=time.time()+420
    while time.time()<deadline:
        if (Path(wsdir)/'.mcreator'/'setupInfo').exists():break
        time.sleep(5)
    print('setupInfo present:',(Path(wsdir)/'.mcreator'/'setupInfo').exists())

rebind=step('rebind-builtin','mcpext_open_workspace',{'workspacePath':WS})
selected=bool(rebind['parsed'] and rebind['parsed'].get('workspaceSelectedForMcp'))
print('workspaceSelectedForMcp:',selected)
if not selected:
    raise SystemExit('hard stop: rulesoverlay workspace is not the MCP-selected workspace; '
        'restart MCreator and open only the rulesoverlay workspace before composing')

# 1. custom boolean game rule, default true
gr=step('game-rule','mcpext_create_game_rule',{
 'elementName':'ProbeBannerRule','displayName':'Show Probe Banner','type':'Logic',
 'defaultValueLogic':True,'category':'MISC',
 'description':'Controls whether the probe overlay banner is shown'})
if gr['parsed']:
    (EV/'gamerule-meta.json').write_text(json.dumps({k:gr['parsed'].get(k) for k in ['gameRuleName','registryName','type','defaultValue']},indent=1))

# 2. distinctive HUD overlay banner, top-center, unmissable colors
step('hud-overlay','mcpext_create_hud_overlay',{
 'elementName':'ProbeBanner','text':'PROBE BANNER ACTIVE','overlayTarget':'Ingame',
 'anchor':'TOP_CENTER','center':True,'y':30,'color':'#FF33CC','shadow':True,'priority':'HIGHEST'})

# 3. validation + build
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

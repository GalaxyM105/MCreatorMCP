#!/usr/bin/env python3
"""Compose the interactive-GUI + custom-fluid depth probes in a fresh workspace through
canonical mcpext orchestration tools: a block whose right-click opens an interactive GUI
with a server-side button procedure, plus a custom fogged fluid for submersion proof."""
import json,time,urllib.request
from pathlib import Path
EV=Path('/home/ubuntu/devin-evidence/gui-fluid-depth')
WS='/home/ubuntu/MCreatorWorkspaces/mcreator20263_guifluid/guifluid.mcreator'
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
    step('create-workspace','createWorkspace',{'workspacePath':wsdir,'modid':'guifluid','modName':'GuiFluid','openWorkspace':'true'},port=5175,timeout=600)
    deadline=time.time()+420
    while time.time()<deadline:
        if (Path(wsdir)/'.mcreator'/'setupInfo').exists():break
        time.sleep(5)
    print('setupInfo present:',(Path(wsdir)/'.mcreator'/'setupInfo').exists())

# 0b. rebind built-in MCP to the workspace and hard-stop unless it reports the workspace
# as MCP-selected: the built-in MCP serves the window whose toolbar MCP toggle is
# selected, not the last-opened window, so writes land wrong without this preflight.
rebind=step('rebind-builtin','mcpext_open_workspace',{'workspacePath':WS})
selected=bool(rebind['parsed'] and rebind['parsed'].get('workspaceSelectedForMcp'))
print('workspaceSelectedForMcp:',selected)
if not selected:raise SystemExit('workspace is not MCP-selected; restart MCreator and retry')

# 1. probe-block texture (regenerate with gen-textures.py when missing)
batch=json.loads((EV/'textures/texture-set.json').read_text())
step('texture-set','mcpext_create_texture_set',batch)

# 2. probe block
step('create-block','mcpext_create_block',{
 'elementName':'GuiProbeBlock','displayName':'Gui Probe Block',
 'hardness':1.5,'texture':'guiprobe_block','creativeTab':'BUILDING_BLOCKS'})

# 3. click procedure via template (attached to onBlockAdded temporarily)
step('click-procedure','mcpext_apply_procedure_template',{
 'elementName':'GuiProbeBlock','eventType':'onBlockAdded',
 'templateName':'execute_command','procedureName':'GuiProbeClickProcedure',
 'values':{'command':'give @p minecraft:diamond 3'}})

# 4. detach it — the procedure element persists standalone, so right-clicking the block
# (or placing it) cannot accidentally award diamonds outside the GUI button path
step('detach-click-procedure','mcpext_update_event_procedure',{
 'elementName':'GuiProbeBlock','eventType':'onBlockAdded','clear':True})

# 5. interactive GUI with a button wired to the click procedure.
# Coordinate semantics (verified against generated GuiProbeGuiScreen.java): component
# x/y are MCreator WYSIWYG-canvas coordinates (427x240), NOT panel-relative — the panel
# is centered in the canvas, so a 176x90 panel starts at canvas (126,75) and panel-relative
# (48,40) is canvas (126+48, 75+40) = (174,115). The generated screen then renders the
# button at leftPos+48/topPos+40, centered in the panel as designed.
step('create-gui','mcpext_create_interactive_gui',{
 'elementName':'GuiProbeGui','width':176,'height':90,'type':0,
 'text':'Gui Probe','x':134,'y':83,'renderBgLayer':True,
 'buttons':[{'text':'Give diamonds','x':174,'y':115,'width':80,'height':20,
             'onClick':'GuiProbeClickProcedure'}]})

# 6. open procedure on the block's right-click — entity_open_gui XML
open_xml=('<xml xmlns="https://developers.google.com/blockly/xml">'
          '<block type="event_trigger" deletable="false" x="40" y="40"><field name="trigger">no_ext_trigger</field><next>'
          '<block type="entity_open_gui">'
          '<field name="guiname">GuiProbeGui</field>'
          '<value name="x"><block type="coord_x"></block></value>'
          '<value name="y"><block type="coord_y"></block></value>'
          '<value name="z"><block type="coord_z"></block></value>'
          '<value name="entity"><block type="entity_from_deps"></block></value>'
          '</block></next></block></xml>')
step('open-procedure','mcpext_update_event_procedure',{
 'elementName':'GuiProbeBlock','eventType':'onRightClicked',
 'procedureName':'GuiProbeOpenProcedure','createIfMissing':True,'xml':open_xml})

# 7. custom fluid with vivid fog for the submersion proof
step('create-fluid','mcpext_create_fluid',{
 'elementName':'DepthProbeFluid','displayName':'Depth Probe Fluid',
 'color':'#20ff60','fogColor':'#20ff60','hasFog':True,
 'fogStartDistance':0.5,'fogEndDistance':6.0,
 'generateBucket':True,'flowRate':5,'levelDecrease':1,
 'density':1000,'viscosity':1000,'temperature':300})

print('composition complete')

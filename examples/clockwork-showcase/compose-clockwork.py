#!/usr/bin/env python3
"""Compose the visible-mod showcase in a fresh workspace through canonical mcpext orchestration tools."""
import datetime,json,re,time,urllib.request
from pathlib import Path
EV=Path('/home/ubuntu/devin-evidence/clockwork-showcase')
WS='/home/ubuntu/MCreatorWorkspaces/mcreator20263_clockwork/clockwork.mcreator'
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
    step('create-workspace','createWorkspace',{'workspacePath':wsdir,'modid':'clockwork','modName':'Clockwork','openWorkspace':'true'},port=5175,timeout=600)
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
    raise SystemExit('hard stop: clockwork workspace is not the MCP-selected workspace; '
        'restart MCreator and open only the clockwork workspace before composing')

# 1. texture batch
batch=json.loads((EV/'textures/texture-set-batch.json').read_text())
step('texture-set','mcpext_create_texture_set',batch)

# 2. material progression: Brassline
step('material-progression','mcpext_create_material_progression',{
 'materialName':'Brassline','oreTexture':'brassline_ore','rawItemTexture':'brassline_raw','processedItemTexture':'brassline_ingot',
 'armorTextureTemplate':'Standard'})

# 3. boss encounter: ClockworkTitan (visible anchor)
step('boss-encounter','mcpext_create_boss_encounter',{
 'encounterName':'ClockworkTitan','texture':'clockworktitan','health':320,'attackStrength':11,'armorBaseValue':9,
 'knockbackResistance':0.85,'movementSpeed':0.28,'followRange':40,'trackingRange':48,
 'bossBarColor':'YELLOW','bossBarType':'PROGRESS','rangedAttackInterval':28,'rangedAttackRadius':24,
 'projectileDamage':8,'projectilePower':1.4,'projectileShowParticles':True,'xpAmount':130})

# 4. villager economy
step('villager-economy','mcpext_create_villager_economy',{
 'economyName':'Tinkerer','currencyTexture':'clock_coin','currencyRarity':'RARE',
 'pointOfInterest':'CUSTOM:BrasslineOre','professionColor':'#8A6A1A',
 'trades':[{'price1':'currency','countPrice1':5,'offer':'CUSTOM:RawBrassline','countOffer':2},
           {'price1':'CUSTOM:BrasslineIngot','countPrice1':3,'offer':'currency','countOffer':8}]})

# 5. management workflow: element folders + organization
step('element-folder','mcpext_create_element_folder',{'folderName':'materials','parentPath':'~'})
step('move-to-folder','mcpext_move_elements_to_folder',{
 'elementNames':['BrasslineOre','BrasslineIngot','RawBrassline'],'folderPath':'~/materials'})

# 6. clone + rename workflow
step('clone-element','mcpext_clone_element',{'sourceElementName':'BrasslineSword','newElementName':'BrasslineSwordCopy'})
step('rename-elements','mcpext_rename_elements',{'mappings':[{'elementName':'BrasslineSwordCopy','newName':'BrassGreatsword'}]})

# 7. creative tab management
step('creative-tab','mcpext_create_creative_tab',{
 'elementName':'ClockworkTab','displayName':'Clockwork','icon':'CUSTOM:BrasslineIngot',
 'initialElements':['CUSTOM:BrasslineIngot','CUSTOM:BrasslineOre'],'showSearch':True})
step('tab-order','mcpext_update_creative_tab_order',{
 'tabName':'ClockworkTab','elementNames':['BrasslineIngot','BrasslineOre']})

# 8. localization workflow
step('localization','mcpext_set_localization',{'key':'item.clockwork.brass_gear','value':'Brass Gear','language':'en_us'})

# 9. game rule + keybind + command + function (scripted server mechanics)
step('game-rule','mcpext_create_game_rule',{
 'elementName':'ClockworkAutomation','displayName':'Clockwork Automation','type':'logic','defaultValueLogic':True,
 'category':'misc','description':'Enables clockwork automation behaviors'})
step('keybind','mcpext_create_keybind',{
 'elementName':'ClockworkToggle','keyBindingName':'Toggle Clockwork','triggerKey':'K','category':'misc',
 'pressCommand':'say Clockwork toggled'})
step('command','mcpext_create_command',{
 'elementName':'ClockworkHello','commandName':'clockworkhello','type':'STANDARD',
 'actionCommand':'say Clockwork systems online'})
step('mcfunction','mcpext_create_mcfunction',{
 'elementName':'ClockworkInit','functionName':'clockwork_init',
 'commands':['say Clockwork initialization complete','gamemode survival @p']})

# 9b. brass gear item used by the recipe chain
step('gear-item','mcpext_create_item',{
 'elementName':'BrassGear','displayName':'Brass Gear','texture':'brass_gear','rarity':'UNCOMMON'})

# 10. recipe chain: gear crafting
step('recipe-chain','mcpext_create_recipe_chain',{
 'recipeName':'BrassGearCrafting',
 'recipes':[{'recipeType':'Crafting','output':'CUSTOM:BrassGear','outputCount':1,
             'craftingGrid':['','CUSTOM:BrasslineIngot','','CUSTOM:BrasslineIngot','minecraft:iron_nugget','CUSTOM:BrasslineIngot','','CUSTOM:BrasslineIngot','']},
            {'recipeType':'Crafting','output':'CUSTOM:BrasslineSword','outputCount':1,
             'craftingGrid':['','CUSTOM:BrassGear','','','CUSTOM:BrassGear','','','minecraft:stick','']}]})

# 11. backup workflow
step('backup','mcpext_create_backup',{'backupName':'clockwork-pre-export'})
step('list-backups','mcpext_list_backups',{})

# 12. validation + build + export workflow (export requires a built jar)
step('validate','mcpext_validate_workspace',{})
# capture the console's pre-build 'started on' marker before invoking the build;
# a fresh successful build is then identified by the marker CHANGING, which avoids
# every clock race (buildWorkspace starts gradle before returning, and fast
# incremental builds can finish before RUNNING is ever polled). maxChars must
# cover the whole console because the marker sits at the start of the build
# output while the default 4000-character tail drops it on verbose builds
def buildstamp(text):
    m=re.search(r'started on: (\d{4}-\d{2}-\d{2}-\d{2}:\d{2}:\d{2})',text)
    return m.group(1) if m else None
pre_probe=rpc('getBuildProgress',{'maxChars':500000},port=5175,timeout=60)
# when the pre-build probe itself fails there is no staleness baseline at all:
# any previous successful build's marker then satisfies 'differs from None' and a
# build that never started would export the stale pack, so success additionally
# requires a healthy probe
probe_ok=(not pre_probe['isError']) and '"status"' in pre_probe['text']
pre_marker=buildstamp(pre_probe['text'])
step('build','buildWorkspace',{},port=5175,timeout=1200)
# wait for the asynchronous workspace build to finish before exporting; an
# ERROR console status or a timeout means there is no fresh jar, and exporting
# anyway would package a stale previous build over the existing pack
deadline=time.time()+1500
build_ok=False
while time.time()<deadline:
    prog=rpc('getBuildProgress',{'maxChars':500000},port=5175,timeout=60)
    text=prog['text']
    if '"status":"ERROR"' in text:break
    if '"status":"READY"' in text and 'BUILD SUCCESSFUL' in text:
        stamp=buildstamp(text)
        if probe_ok and stamp is not None and stamp!=pre_marker:
            build_ok=True;break
    time.sleep(10)
print('build wait complete')
if build_ok:
    step('export','mcpext_export_modrinth',{'outputPath':'/home/ubuntu/devin-evidence/clockwork-showcase/clockwork-export.mrpack','overwrite':True})
else:
    LOG.append({'step':'export','ok':False,
        'text':'skipped: workspace build did not finish successfully (ERROR or timeout); refusing to export a stale pack'})

done=sum(1 for x in LOG if x['ok']);total=len(LOG)
print(f'composition: {done}/{total} steps ok')
(EV/'composition-log.json').write_text(json.dumps(LOG,indent=1)+'\n')
if done!=total:
    raise SystemExit(f'composition incomplete: {total-done} step(s) failed')

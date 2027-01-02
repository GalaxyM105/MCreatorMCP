#!/usr/bin/env python3
import json, math, re, shutil, socket, struct, subprocess, threading, time, urllib.request
from pathlib import Path
OUT=Path('/home/ubuntu/devin-evidence/gui-fluid-depth')
WS=Path('/home/ubuntu/MCreatorWorkspaces/mcreator20263_guifluid')
commands=[
 'forceload add -32 -32 48 32',
 'fill -14 68 -14 14 96 14 minecraft:air',
 'fill -7 70 -7 7 70 7 minecraft:stone',
 'setblock 2 71 0 guifluid:gui_probe_block',
 'fill -6 70 3 -1 75 9 minecraft:stone',
 'fill -5 70 4 -2 74 8 minecraft:air',
 'fill -5 70 4 -2 74 8 guifluid:depth_probe_fluid',
 'fill -5 74 4 -2 74 8 minecraft:air',
 'time set noon','weather clear','gamerule natural_health_regeneration false'
]
post=[
 'gamemode creative @p','effect clear @p','clear @p',
 'tp @p 2.5 71 -2.5 0 20',
]
XDOTOOL='/opt/.devin/package/custom_binaries/xdotool'
ENV={'DISPLAY':':0','XAUTHORITY':'/home/ubuntu/.Xauthority'}

def prep_client_options():
    p=WS/'run/options.txt'
    if p.exists():
        s=p.read_text(errors='replace')
        s=re.sub(r'^tutorialStep:.*$', 'tutorialStep:none', s, flags=re.M)
        # deterministic GUI coordinate math: fixed scale 2 (1080p fullscreen)
        s=re.sub(r'^guiScale:.*$', 'guiScale:2', s, flags=re.M)
        p.write_text(s)

def xdo(*args):
    try:
        subprocess.run([XDOTOOL]+list(args),env=ENV,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=4)
        return True
    except Exception:
        return False

def legacy_info():
    p={'jsonrpc':'2.0','id':1,'method':'tools/call','params':{'name':'getWorkspaceInfo','arguments':{}}}
    r=urllib.request.Request('http://localhost:5175/mcp',data=json.dumps(p).encode(),headers={'Content-Type':'application/json'})
    d=json.load(urllib.request.urlopen(r,timeout=60)).get('result',{})
    return ''.join(c.get('text','') for c in d.get('content',[]))

def workspace_preflight():
    # verifyInWorld runs its commands in whichever workspace the legacy endpoint currently
    # serves, NOT the WS path this script uses for local files; the scene fill/clear commands
    # mutate that world, so hard-stop unless the endpoint serves the guifluid workspace.
    info=legacy_info()
    wsmeta=None
    try:wsmeta=json.loads(info[info.index('{'):])
    except Exception:pass
    if not wsmeta or wsmeta.get('workspaceFolder')!=str(WS):
        raise SystemExit('hard stop: legacy endpoint is not serving the guifluid workspace; '
            'open it through openWorkspace before running the visual proof')

def call_verify(result):
    payload={'jsonrpc':'2.0','id':1,'method':'tools/call','params':{'name':'verifyInWorld','arguments':{
     'commands':commands,'postJoinCommands':post,'includeClientScreenshot':'true','joinServer':'true','recordVideo':'true',
     'captureSeconds':'305','recordAudio':'true','timeoutSeconds':'240','rconPassword':'guifluid','scenarioName':'gui_fluid_depth',
     'outputPath':str(OUT/'gui_fluid_depth.png'),'videoPath':str(OUT/'gui_fluid_depth_5min.mp4')}}}
    req=urllib.request.Request('http://localhost:5175/mcp',data=json.dumps(payload).encode(),headers={'Content-Type':'application/json'})
    try:data=urllib.request.urlopen(req,timeout=650).read().decode()
    except Exception as e:data=json.dumps({'transportError':repr(e)})
    result['response']=data

def window_arranger(stop):
    while not stop.is_set():
        try:
            subprocess.run(['wmctrl','-r','Minecraft server','-b','add,hidden'],env=ENV,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=3)
            subprocess.run(['wmctrl','-r','Minecraft NeoForge','-e','0,0,0,1920,1080'],env=ENV,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=3)
            subprocess.run(['wmctrl','-r','Minecraft NeoForge','-b','add,fullscreen'],env=ENV,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=3)
            subprocess.run(['wmctrl','-a','Minecraft NeoForge'],env=ENV,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=3)
            subprocess.run([XDOTOOL,'search','--name','Minecraft NeoForge','windowactivate','--sync'],env=ENV,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=3)
        except Exception: pass
        time.sleep(3)

class Rcon:
    def __init__(self,host='127.0.0.1',port=25575,password='guifluid',timeout=3):
        self.sock=socket.create_connection((host,port),timeout=timeout);self.sock.settimeout(timeout);self.next=1
        self._send(3,password)
        rid,payload=self._recv()
        if rid<0:raise RuntimeError('RCON login rejected')
    def _send(self,typ,payload):
        rid=self.next;self.next+=1
        body=struct.pack('<ii',rid,typ)+payload.encode()+b'\0\0'
        self.sock.sendall(struct.pack('<i',len(body))+body)
        return rid
    def _readexact(self,n):
        out=b''
        while len(out)<n:
            b=self.sock.recv(n-len(out))
            if not b:raise ConnectionError('RCON socket closed')
            out+=b
        return out
    def _recv(self):
        ln=struct.unpack('<i',self._readexact(4))[0]
        data=self._readexact(ln)
        rid,typ=struct.unpack('<ii',data[:8])
        return rid,data[8:-2].decode(errors='replace')
    def command(self,cmd):
        rid=self._send(2,cmd)
        while True:
            rr,payload=self._recv()
            if rr==rid:return payload
    def close(self):
        try:self.sock.close()
        except Exception:pass

def diamond_count(inv_snbt):
    # sum count: N across entries whose id is minecraft:diamond; inventory starts empty
    total=0
    for m in re.finditer(r'\{[^{}]*id:\s*"minecraft:diamond"[^{}]*\}',inv_snbt):
        c=re.search(r'count:\s*(\d+)',m.group(0))
        if c:total+=int(c.group(1))
    return total

def interaction_driver(stop):
    ev={'connected':False,'samples':[],'inventoryEmptyAtStart':False,'rightClickSent':False,
        'buttonClickSent':False,'diamondsAfterClick':0,'diamondsBeforeClick':0,
        'guiChainProven':False,'fluidSubmersionProven':False,'fluidSamples':0}
    rcon=None
    try:
        deadline=time.time()+300
        while time.time()<deadline and not stop.is_set():
            try:rcon=Rcon(timeout=8);ev['connected']=True;break
            except Exception:time.sleep(2)
        if not rcon:
            ev['error']='rcon unavailable';return
        start=None; stage=0; fluid_start=None
        while not stop.is_set():
            try: players=rcon.command('list')
            except Exception: players=''
            if 'Dev' not in players:
                time.sleep(1.5); continue
            if start is None:
                vp=OUT/'gui_fluid_depth_5min.mp4'
                if vp.exists() and vp.stat().st_size>65536:
                    if not hasattr(interaction_driver,'_vgrow'):
                        interaction_driver._vgrow=(vp.stat().st_size,time.time())
                    elif time.time()-interaction_driver._vgrow[1]>2:
                        if vp.stat().st_size>interaction_driver._vgrow[0]:
                            start=time.time()
                        interaction_driver._vgrow=(vp.stat().st_size,time.time())
                time.sleep(0.5); continue
            t=time.time()-start
            try:
                if stage==0 and t>4:
                    inv=rcon.command('data get entity Dev Inventory')
                    ev['diamondsBeforeClick']=diamond_count(inv)
                    ev['inventoryEmptyAtStart']='diamond' not in inv
                    stage=1
                elif stage==1 and t>6:
                    # right-click the probe block: crosshair is pre-aimed by tp
                    subprocess.run(['wmctrl','-a','Minecraft NeoForge'],env=ENV,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=3)
                    time.sleep(0.6)
                    ev['rightClickSent']=xdo('click','3')
                    stage=2
                elif stage==2 and t>9:
                    # GUI 176x90 centered at gui scale 2: guiLeft=(960-176)/2=392
                    # guiTop=(540-90)/2=225; button center rel (+88,+50) -> gui units
                    # (480,275) -> pixels x2 = (960,550)
                    ev['buttonClickSent']=xdo('mousemove','960','550')
                    time.sleep(0.4)
                    xdo('click','1')
                    stage=3
                elif stage==3 and t>12:
                    inv=rcon.command('data get entity Dev Inventory')
                    ev['diamondsAfterClick']=diamond_count(inv)
                    ev['guiChainProven']=ev['inventoryEmptyAtStart'] and ev['diamondsAfterClick']>=3 and ev['diamondsBeforeClick']==0
                    ev['samples'].append({'inventoryAfterClick':inv[:600]})
                    # close the GUI only when it is actually open (proven chain);
                    # otherwise escape would open the pause menu and pollute the capture
                    if ev['guiChainProven']:
                        xdo('key','Escape')
                        time.sleep(0.8)
                    rcon.command('tp Dev -3.5 72 6.0 90 25')
                    fluid_start=time.time()
                    stage=4
                elif stage==4 and time.time()-fluid_start>4:
                    r=rcon.command('execute as Dev at Dev anchored eyes if block ~ ~ ~ guifluid:depth_probe_fluid')
                    ev['samples'].append({'fluidProbe':r[:300]})
                    if 'Test passed' in r:
                        ev['fluidSubmersionProven']=True
                        ev['fluidSamples']+=1
                    if ev['fluidSamples']>=3:
                        # hold position for the visual proof: stay submerged
                        rcon.command('tp Dev -3.5 71.4 6.0 90 15')
                        stage=5
                elif stage==5:
                    # keep the player submerged for the remainder of the capture
                    if int(time.time()-fluid_start)%10==0:
                        rcon.command('tp Dev -3.5 71.4 6.0 90 15')
                    time.sleep(2)
            except Exception as e:
                ev['samples'].append({'error':repr(e)[:200]})
                time.sleep(1.5)
            time.sleep(0.5)
    except Exception as e:ev['error']=repr(e)
    finally:
        if rcon:
            try:rcon.close()
            except Exception:pass
    ev['passed']=all(ev.get(k) for k in ['connected','inventoryEmptyAtStart','rightClickSent','buttonClickSent','guiChainProven','fluidSubmersionProven'])
    (OUT/'gui-fluid-rcon-verification.json').write_text(json.dumps(ev,indent=2))

def camera_idle(stop):
    # no camera animation here: scenes are fixed-orientation for input precision
    return

def main():
    workspace_preflight()
    shutil.rmtree(WS/'run/world',ignore_errors=True)
    prep_client_options()
    for stale in ['gui_fluid_depth_5min.mp4','gui_fluid_depth.png','verify-inworld-visual.jsonlog','gui_fluid_depth_5min.sha256']:
        try:(OUT/stale).unlink()
        except FileNotFoundError:pass
    stop=threading.Event(); result={}
    threads=[threading.Thread(target=call_verify,args=(result,),daemon=True),
             threading.Thread(target=window_arranger,args=(stop,),daemon=True),
             threading.Thread(target=interaction_driver,args=(stop,),daemon=True)]
    for t in threads:t.start()
    threads[0].join(680)
    stop.set()
    for t in threads[1:]:t.join(5)
    data=result.get('response',json.dumps({'error':'verify thread did not finish'}))
    (OUT/'verify-inworld-visual.jsonlog').write_text(data+'\n')
    print(data[:4000])
if __name__=='__main__':main()

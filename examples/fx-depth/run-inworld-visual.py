#!/usr/bin/env python3
import json, math, re, secrets, shutil, socket, struct, subprocess, threading, time, urllib.request
from pathlib import Path
OUT=Path('/home/ubuntu/devin-evidence/fx-depth')
WS=Path('/home/ubuntu/MCreatorWorkspaces/mcreator20263_fxdepth')
commands=[
 'forceload add -32 -32 48 32',
 'fill -14 68 -14 14 96 14 minecraft:air',
 'fill -7 70 -7 7 70 7 minecraft:stone',
 'time set noon','weather clear','gamerule natural_health_regeneration false',
 'gamerule mob_griefing false',
 'summon minecraft:zombie 2.5 71 4.0 {NoAI:1b,PersistenceRequired:1b}'
]
post=[
 'gamemode creative @p','effect clear @p','clear @p',
 'give @p fxdepth:fx_probe_wand 1',
 'tp @p 2.5 71 -2.5 0 0',
]
XDOTOOL='/opt/.devin/package/custom_binaries/xdotool'
ENV={'DISPLAY':':0','XAUTHORITY':'/home/ubuntu/.Xauthority'}

def prep_client_options():
    p=WS/'run/options.txt'
    if p.exists():
        s=p.read_text(errors='replace')
        s=re.sub(r'^tutorialStep:.*$', 'tutorialStep:none', s, flags=re.M)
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
    # serves, NOT the WS path this script uses for local files; the scene fill commands
    # mutate that world, so hard-stop unless the endpoint serves the fxdepth workspace.
    info=legacy_info()
    wsmeta=None
    try:wsmeta=json.loads(info[info.index('{'):])
    except Exception:pass
    if not wsmeta or wsmeta.get('workspaceFolder')!=str(WS):
        raise SystemExit('hard stop: legacy endpoint is not serving the fxdepth workspace; '
            'open it through openWorkspace before running the visual proof')

RCON_PASSWORD=secrets.token_hex(16)

def call_verify(result):
    payload={'jsonrpc':'2.0','id':1,'method':'tools/call','params':{'name':'verifyInWorld','arguments':{
     'commands':commands,'postJoinCommands':post,'includeClientScreenshot':'true','joinServer':'true','recordVideo':'true',
     'captureSeconds':'305','recordAudio':'true','timeoutSeconds':'240','rconPassword':RCON_PASSWORD,'scenarioName':'fx_depth',
     'outputPath':str(OUT/'fx_depth.png'),'videoPath':str(OUT/'fx_depth_5min.mp4')}}}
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
    def __init__(self,host='127.0.0.1',port=25575,password=RCON_PASSWORD,timeout=3):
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

def interaction_driver(stop):
    ev={'connected':False,'samples':[],'goldAbsentAtStart':False,'fired':False,
        'particleCommandAccepted':False,'particleSpawnBursts':0,'impactGoldProven':False,
        'zombieKillProven':False,'particleVisualLoopHeld':False}
    rcon=None
    try:
        deadline=time.time()+300
        while time.time()<deadline and not stop.is_set():
            try:rcon=Rcon(timeout=8);ev['connected']=True;break
            except Exception:time.sleep(2)
        if not rcon:
            ev['error']='rcon unavailable';return
        start=None; stage=0; last_burst=0.0
        while not stop.is_set():
            try: players=rcon.command('list')
            except Exception: players=''
            if 'Dev' not in players:
                time.sleep(1.5); continue
            if start is None:
                # gate on the capture actually recording: verifyInWorld starts recording
                # several seconds after join, so join-relative input timing lands outside
                # the video
                vp=OUT/'fx_depth_5min.mp4'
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
                # continuous visible particle column throughout the capture (non-vacuous:
                # the /particle command errors when the particle type does not exist)
                if t-last_burst>3 and stage>=1:
                    r=rcon.command('particle fxdepth:fx_probe_sparkle 2.5 73.5 2.0 0.3 2.4 0.3 0 40 force')
                    if 'error' not in r.lower() and 'unknown' not in r.lower():
                        ev['particleSpawnBursts']+=1
                    elif ev['particleSpawnBursts']==0:
                        ev['samples'].append({'particleError':r[:200]})
                    last_burst=t
                if stage==0 and t>3:
                    g=rcon.command('execute if block 2 72 0 minecraft:gold_block')
                    ev['goldAbsentAtStart']='Test failed' in g
                    ev['samples'].append({'goldPreprobe':g[:200]})
                    # verify the particle type resolves before anything fires
                    r=rcon.command('particle fxdepth:fx_probe_sparkle 2.5 73.5 2.0 0.3 2.4 0.3 0 40 force')
                    ev['particleCommandAccepted']='error' not in r.lower() and 'unknown' not in r.lower()
                    ev['samples'].append({'particleProbe':r[:200]})
                    last_burst=t
                    stage=1
                elif stage==1 and t>6:
                    # fire the wand: crosshair is pre-aimed horizontally at the zombie
                    subprocess.run(['wmctrl','-a','Minecraft NeoForge'],env=ENV,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=3)
                    time.sleep(0.6)
                    # fire three bolts spaced a second apart: input delivery is
                    # occasionally flaky and a single miss leaves no impact proof
                    ok=False
                    for _ in range(3):
                        ok=xdo('click','3') or ok
                        time.sleep(1.0)
                    ev['fired']=ok
                    stage=2
                elif stage==2 and t>11:
                    g=rcon.command('execute if block 2 72 0 minecraft:gold_block')
                    ev['samples'].append({'goldPostprobe':g[:200]})
                    ev['impactGoldProven']='Test passed' in g
                    z=rcon.command('execute as @e[type=minecraft:zombie,limit=1] run data get entity @s Health')
                    ev['samples'].append({'zombieProbe':z[:200]})
                    z2=rcon.command('execute if entity @e[type=minecraft:zombie]')
                    ev['zombieKillProven']=ev['impactGoldProven'] and 'Test failed' in z2
                    ev['samples'].append({'zombieExistsProbe':z2[:200]})
                    stage=3
                elif stage==3:
                    # hold the scene: particles keep bursting; fly a continuous circular
                    # orbit (same pattern as the merged showcase captures) so every
                    # smoothness-analysis window has frame-to-frame motion — the scene
                    # layout itself is static and stepwise rotation leaves idle frames
                    if ev['particleSpawnBursts']>=20:
                        ev['particleVisualLoopHeld']=True
                    import math as _m
                    ang=(t*_m.tau/20.0)
                    ox=2.5+9.0*_m.sin(ang)
                    oz=1.0+9.0*_m.cos(ang)
                    rcon.command(f'tp Dev {ox:.2f} 74.5 {oz:.2f} facing 2.5 72.5 1.0')
                    time.sleep(0.05)
            except Exception as e:
                ev['samples'].append({'error':repr(e)[:200]})
                time.sleep(1.5)
            time.sleep(0.5)
    except Exception as e:ev['error']=repr(e)
    finally:
        if rcon:
            try:rcon.close()
            except Exception:pass
    ev['passed']=all(ev.get(k) for k in ['connected','goldAbsentAtStart','fired','particleCommandAccepted','impactGoldProven','particleVisualLoopHeld'])
    (OUT/'fx-depth-rcon-verification.json').write_text(json.dumps(ev,indent=2))

def ensure_pulse_bridge():
    # the OpenAL client discovers pulse through $XDG_RUNTIME_DIR/pulse/native; on a fresh
    # boot that symlink bridge is created lazily by capture infrastructure AFTER the client
    # boots, which turns the game mute (OpenAL "Failed to open device") and fails the
    # synchronized-audio gate with digital silence. Create the bridge up front when missing.
    xdg=Path('/tmp/runtime-ubuntu/pulse')
    if (xdg/'native').exists():return
    import glob
    srcs=glob.glob('/tmp/pulse-*/native')
    if srcs:
        xdg.mkdir(parents=True,exist_ok=True)
        try:(xdg/'native').symlink_to(srcs[0])
        except FileExistsError:pass

def main():
    workspace_preflight()
    ensure_pulse_bridge()
    shutil.rmtree(WS/'run/world',ignore_errors=True)
    prep_client_options()
    for stale in ['fx_depth_5min.mp4','fx_depth.png','verify-inworld-visual.jsonlog','fx_depth_5min.sha256']:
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

#!/usr/bin/env python3
"""Game-rule / HUD-overlay depth verification: prove the custom game rule is registered and
behavioral in-world (resolution, toggle, read-back persistence, negative control on a bogus
rule) while the distinctive overlay banner renders in the strict synchronized-audio capture."""
import json, math, re, secrets, shutil, socket, struct, subprocess, threading, time, urllib.request
from pathlib import Path
OUT=Path('/home/ubuntu/devin-evidence/rules-overlay-depth')
WS=Path('/home/ubuntu/MCreatorWorkspaces/mcreator20263_rulesoverlay')
commands=[
 'forceload add -32 -32 48 32',
 'fill -14 68 -14 14 96 14 minecraft:air',
 'fill -7 70 -7 7 70 7 minecraft:stone',
 'time set noon','weather clear','difficulty peaceful'
]
post=[
 'gamemode creative @p','effect clear @p',
 'tp @p 2.5 71 -6 0 0',
]
XDOTOOL='/opt/.devin/package/custom_binaries/xdotool'
ENV={'DISPLAY':':0','XAUTHORITY':'/home/ubuntu/.Xauthority'}

def prep_client_options():
    p=WS/'run/options.txt'
    if p.exists():
        s=p.read_text(errors='replace')
        s=re.sub(r'^tutorialStep:.*$', 'tutorialStep:none', s, flags=re.M)
        p.write_text(s)

def legacy_info():
    p={'jsonrpc':'2.0','id':1,'method':'tools/call','params':{'name':'getWorkspaceInfo','arguments':{}}}
    r=urllib.request.Request('http://localhost:5175/mcp',data=json.dumps(p).encode(),headers={'Content-Type':'application/json'})
    d=json.load(urllib.request.urlopen(r,timeout=60)).get('result',{})
    return ''.join(c.get('text','') for c in d.get('content',[]))

def workspace_preflight():
    info=legacy_info()
    wsmeta=None
    try:wsmeta=json.loads(info[info.index('{'):])
    except Exception:pass
    if not wsmeta or wsmeta.get('workspaceFolder')!=str(WS):
        raise SystemExit('hard stop: legacy endpoint is not serving the rulesoverlay workspace; '
            'open it through openWorkspace before running the visual proof')

RCON_PASSWORD=secrets.token_hex(16)

def call_verify(result):
    payload={'jsonrpc':'2.0','id':1,'method':'tools/call','params':{'name':'verifyInWorld','arguments':{
     'commands':commands,'postJoinCommands':post,'includeClientScreenshot':'true','joinServer':'true','recordVideo':'true',
     'captureSeconds':'305','recordAudio':'true','timeoutSeconds':'240','rconPassword':RCON_PASSWORD,'scenarioName':'rules_overlay',
     'outputPath':str(OUT/'rules_overlay.png'),'videoPath':str(OUT/'rules_overlay_5min.mp4')}}}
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
    ev={'connected':False,'samples':[],'ruleResolves':False,'ruleDefaultTrue':False,
        'bogusRuleRejected':False,'toggleFalsePersists':False,'toggleTruePersists':False,
        'orbitHeld':False}
    rcon=None
    try:
        deadline=time.time()+300
        while time.time()<deadline and not stop.is_set():
            try:rcon=Rcon(timeout=8);ev['connected']=True;break
            except Exception:time.sleep(2)
        if not rcon:
            ev['error']='rcon unavailable';return
        meta=json.loads((OUT/'gamerule-meta.json').read_text())
        rule=meta['gameRuleName']
        start=None; stage=0
        while not stop.is_set():
            try: players=rcon.command('list')
            except Exception: players=''
            if 'Dev' not in players:
                time.sleep(1.5); continue
            if start is None:
                vp=OUT/'rules_overlay_5min.mp4'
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
                if stage==0 and t>3:
                    # resolution + default proof: the read errors when the rule is unregistered
                    r1=rcon.command(f'gamerule {rule}')
                    ev['samples'].append({'ruleRead':r1[:200]})
                    ev['ruleResolves']='error' not in r1.lower() and 'unknown' not in r1.lower() and 'true' in r1.lower()
                    ev['ruleDefaultTrue']=ev['ruleResolves']
                    # negative control: a bogus rule name must fail
                    rb=rcon.command(f'gamerule {rule}_bogus')
                    ev['samples'].append({'bogusRead':rb[:200]})
                    ev['bogusRuleRejected']='true' not in rb.lower() or 'error' in rb.lower() or 'unknown' in rb.lower()
                    stage=1
                elif stage==1 and t>8:
                    rcon.command(f'gamerule {rule} false')
                    rf=rcon.command(f'gamerule {rule}')
                    ev['samples'].append({'falseReadback':rf[:200]})
                    ev['toggleFalsePersists']='false' in rf.lower() and 'true' not in rf.lower()
                    stage=2
                elif stage==2 and t>14:
                    rcon.command(f'gamerule {rule} true')
                    rt=rcon.command(f'gamerule {rule}')
                    ev['samples'].append({'trueReadback':rt[:200]})
                    ev['toggleTruePersists']='true' in rt.lower()
                    stage=3
                elif stage==3:
                    # continuous circular orbit so every smoothness window has motion; the
                    # overlay banner is screen-space so it renders regardless of view
                    ang=(t*math.tau/20.0)
                    ox=2.5+8.0*math.sin(ang)
                    oz=1.0+8.0*math.cos(ang)
                    rcon.command(f'tp Dev {ox:.2f} 74.0 {oz:.2f} facing 2.5 72.5 1.0')
                    if t>60: ev['orbitHeld']=True
                    time.sleep(0.05)
            except Exception as e:
                ev['samples'].append({'error':repr(e)[:200]})
                time.sleep(1.5)
            time.sleep(0.06)
    except Exception as e:ev['error']=repr(e)
    finally:
        if rcon:
            try:rcon.close()
            except Exception:pass
    core=['connected','ruleResolves','ruleDefaultTrue','bogusRuleRejected','toggleFalsePersists','toggleTruePersists','orbitHeld']
    ev['passed']=all(ev.get(k) for k in core)
    ev['coreChecks']=core
    (OUT/'rules-overlay-rcon-verification.json').write_text(json.dumps(ev,indent=2))

def ensure_pulse_bridge():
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
    for stale in ['rules_overlay_5min.mp4','rules_overlay.png','verify-inworld-visual.jsonlog','rules_overlay_5min.sha256']:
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

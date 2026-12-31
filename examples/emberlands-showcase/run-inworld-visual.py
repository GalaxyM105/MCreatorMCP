#!/usr/bin/env python3
import json, math, os, re, secrets, socket, struct, subprocess, threading, time, urllib.request
from pathlib import Path
options=Path('/home/ubuntu/MCreatorWorkspaces/mcreator20263_emberlands/run/options.txt')
if options.exists():
    text=options.read_text(errors='replace')
    text=re.sub(r'^tutorialStep:.*$', 'tutorialStep:none', text, flags=re.M)
    if 'tutorialStep:' not in text: text+='\ntutorialStep:none\n'
    options.write_text(text)
    text=options.read_text(errors='replace')
    for key,value in [('renderDistance','2'),('simulationDistance','5'),('maxFps','60')]:
        import re as _re
        if _re.search(rf'^{key}:',text,flags=_re.M): text=_re.sub(rf'^{key}:.*$',f'{key}:{value}',text,flags=_re.M)
        else: text+=f'\n{key}:{value}\n'
    options.write_text(text)
outdir='/home/ubuntu/devin-evidence/emberlands-showcase'
rcon_password=secrets.token_hex(16)
capture_seconds=os.environ.get('EMBERLANDS_CAPTURE_SECONDS','305')
video_name='emberlands_showcase_visual_5min.mp4' if capture_seconds=='305' else 'emberlands_showcase_visual_test.mp4'

def camera_motion():
    log=open(outdir+'/camera-motion.log','w')
    deadline=time.time()+430
    next_id=1
    sock=None
    def close():
        nonlocal sock
        try:
            if sock: sock.close()
        except Exception: pass
        sock=None
    def packet(rid,typ,payload):
        body=struct.pack('<ii',rid,typ)+payload.encode()+b'\0\0'
        return struct.pack('<i',len(body))+body
    def read_packet():
        header=b''
        while len(header)<4:
            part=sock.recv(4-len(header))
            if not part: raise ConnectionError('closed')
            header+=part
        length=struct.unpack('<i',header)[0]
        data=b''
        while len(data)<length:
            part=sock.recv(length-len(data))
            if not part: raise ConnectionError('closed')
            data+=part
        rid,typ=struct.unpack('<ii',data[:8])
        return rid,data[8:-2].decode(errors='replace').strip()
    def connect():
        nonlocal sock,next_id
        close()
        sock=socket.create_connection(('127.0.0.1',25575),timeout=2)
        sock.settimeout(3)
        next_id=1
        sock.sendall(packet(next_id,3,rcon_password))
        auth_id=next_id;next_id+=1
        while True:
            rid,_=read_packet()
            if rid==auth_id: return
    started=None
    arranged=False
    def arrange_window():
        env=os.environ.copy();env['DISPLAY']=':0';env['XAUTHORITY']=str(Path.home()/'.Xauthority')
        listing=subprocess.run(['/usr/bin/wmctrl','-l'],env=env,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,text=True,timeout=5).stdout
        ids=[]
        for line in listing.splitlines():
            parts=line.split(None,3)
            if len(parts)>=4 and 'neoforge' in parts[3].lower():
                ids.append(parts[0])
        ok=False
        for wid in ids:
            move=subprocess.run(['/usr/bin/wmctrl','-i','-r',wid,'-e','0,0,24,1920,1056'],env=env,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=5)
            act=subprocess.run(['/usr/bin/wmctrl','-i','-a',wid],env=env,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=5)
            ok=ok or (move.returncode==0 and act.returncode==0)
        for line in listing.splitlines():
            parts=line.split(None,3)
            if len(parts)>=4 and parts[3]=='Minecraft server':
                subprocess.run(['/usr/bin/wmctrl','-i','-r',parts[0],'-b','add,below'],env=env,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=5)
        return ok
    while time.time()<deadline:
        try:
            if sock is None: connect()
            elapsed=0 if started is None else time.monotonic()-started
            angle=(elapsed*math.tau/24.0)
            x=0.5+24.0*math.sin(angle)
            z=0.5+24.0*math.cos(angle)
            cmd=f"tp Dev {x:.2f} 172.0 {z:.2f} facing 0.5 160.5 0.5"
            sock.sendall(packet(next_id,2,cmd))
            rid=next_id;next_id+=1
            while True:
                rr,payload=read_packet()
                if rr==rid: break
            log.write(f'{time.strftime("%H:%M:%S")} {cmd} -> {payload}\n');log.flush()
            if started is None and 'No entity was found' not in payload:
                started=time.monotonic()
            if started is not None:
                arrange_window()
            time.sleep(0.04)
        except Exception as e:
            log.write(f'{time.strftime("%H:%M:%S")} retry {type(e).__name__}: {e}\n');log.flush()
            close();time.sleep(2)
    close();log.close()

threading.Thread(target=camera_motion,daemon=True).start()
commands=[
 'gamerule send_command_feedback false',
 'gamerule mobGriefing false',
 'gamerule doMobSpawning false',
 'forceload add -32 -32 32 32',
 'fill -16 150 -16 -1 199 16 minecraft:air',
 'fill 0 150 -16 16 199 16 minecraft:air',
 'fill -16 150 -16 -1 155 16 minecraft:white_concrete',
 'fill 0 150 -16 16 155 16 minecraft:white_concrete',
 'time set noon',
 'gamerule advance_time false',
 'weather clear',
 'fill -14 156 -14 14 158 14 minecraft:blackstone',
 'fill -14 159 -14 14 159 14 minecraft:polished_blackstone_bricks',
 'fill -13 159 -13 13 159 13 minecraft:blackstone',
 'fill -5 160 -8 5 163 -8 minecraft:blackstone',
 'fill -4 160 -8 -2 162 -8 emberlands:cinderite_ore',
 'fill 2 161 -8 4 162 -8 emberlands:cinderite_ore',
 'fill 8 160 2 8 160 7 minecraft:obsidian',
 'fill 8 165 2 8 165 7 minecraft:obsidian',
 'fill 8 160 2 8 165 2 minecraft:obsidian',
 'fill 8 160 7 8 165 7 minecraft:obsidian',
 'fill 8 161 3 8 164 6 emberlands:emberlands_portal',
 'fill -8 159 4 -5 159 7 minecraft:lava',
 'setblock 5 160 2 emberlands:cinderite_ore',
 'summon minecraft:villager 5.5 160 3.5 {VillagerData:{level:2,type:"minecraft:plains"}}',
 'summon minecraft:armor_stand -3 160 3 {NoGravity:1b,equipment:{feet:{id:"emberlands:cinderite_armor_boots",count:1},legs:{id:"emberlands:cinderite_armor_leggings",count:1},chest:{id:"emberlands:cinderite_armor_chestplate",count:1},head:{id:"emberlands:cinderite_armor_helmet",count:1}}}',
 'summon emberlands:emberwing 0.5 160 5.5',
 'execute if entity @e[type=emberlands:emberwing] run say EMBERLANDS_BOSS_CONFIRMED',
 'execute if block 8 162 4 emberlands:emberlands_portal run say EMBERLANDS_PORTAL_CONFIRMED',
 'execute if entity @e[type=emberlands:emberwing]',
 'execute if block 8 162 4 emberlands:emberlands_portal',
]

ORACLES={
 'execute if entity @e[type=emberlands:emberwing]':'EMBERLANDS_BOSS_CONFIRMED',
 'execute if block 8 162 4 emberlands:emberlands_portal':'EMBERLANDS_PORTAL_CONFIRMED',
}
post=[
 'gamemode creative @p',
 'effect give @p minecraft:night_vision infinite 0 true',
 'tp @p 0.5 172.0 24.5 facing 0.5 160.5 0.5',
 'execute at @p run playsound minecraft:entity.wither.spawn master @p',
 'execute at @p run playsound minecraft:entity.blaze.ambient master @p',
 'data get entity @p Pos'
]
# preflight: verifyInWorld runs its commands in whichever workspace the legacy endpoint
# currently serves; the scene clears terrain, so hard-stop unless that is the emberlands workspace.
def legacy_info():
    p={'jsonrpc':'2.0','id':1,'method':'tools/call','params':{'name':'getWorkspaceInfo','arguments':{}}}
    r=urllib.request.Request('http://localhost:5175/mcp',data=json.dumps(p).encode(),headers={'Content-Type':'application/json'})
    d=json.load(urllib.request.urlopen(r,timeout=60)).get('result',{})
    return ''.join(c.get('text','') for c in d.get('content',[]))
info=legacy_info()
wsmeta=None
try:wsmeta=json.loads(info[info.index('{'):])
except Exception:pass
expected_folder='/home/ubuntu/MCreatorWorkspaces/mcreator20263_emberlands'
if not wsmeta or wsmeta.get('workspaceFolder')!=expected_folder:
    raise SystemExit('hard stop: legacy endpoint is not serving the emberlands workspace; '
        'open the emberlands workspace through openWorkspace before running the visual proof')

payload={'jsonrpc':'2.0','id':1,'method':'tools/call','params':{'name':'verifyInWorld','arguments':{
 'commands':commands,
 'postJoinCommands':post,
 'includeClientScreenshot':'true',
 'joinServer':'true',
 'recordVideo':'true',
 'recordAudio':'true',
 'captureSeconds':capture_seconds,
 'timeoutSeconds':'370',
 'rconPassword':rcon_password,
 'scenarioName':'emberlands_showcase',
 'outputPath':outdir+'/emberlands_showcase_visual.png',
 'videoPath':outdir+'/'+video_name
}}}
req=urllib.request.Request('http://localhost:5175/mcp',data=json.dumps(payload).encode(),headers={'Content-Type':'application/json'})
try:data=urllib.request.urlopen(req,timeout=700).read().decode()
except Exception as e:data=json.dumps({'transportError':repr(e)})
open(outdir+'/verify-inworld-visual.jsonlog','w').write(data+'\n')
print(data[:5000])
failed=False
try:
    parsed=json.loads(data)
    result=parsed.get('result',{})
    if 'transportError' in parsed or result.get('isError') or '"pass":false' in ''.join(c.get('text','') for c in result.get('content',[])):
        failed=True
except Exception:
    failed=True
oracle_results={}
try:
    content=''.join(c.get('text','') for c in result.get('content',[]))
    brace=content.find('{')
    inner=json.loads(content[brace:]) if brace>=0 else {}
    responses=inner.get('responses',[])
    for command,token in ORACLES.items():
        hit=[x for x in responses if x.startswith(command+' ->')]
        output=hit[0].split(' -> ',1)[1] if hit else ''
        oracle_results[token]=bool(hit and 'Test passed' in output)
except Exception:
    oracle_results={token:False for _,token in ORACLES.items()}
print('oracle verification:',oracle_results)
open(outdir+'/emberlands-rcon-oracles.json','w').write(json.dumps(oracle_results,indent=1)+'\n')
if not all(oracle_results.values()) or len(oracle_results)!=len(ORACLES):
    failed=True
if failed:
    raise SystemExit('in-world verification failed; see verify-inworld-visual.jsonlog')

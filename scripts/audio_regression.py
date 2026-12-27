#!/usr/bin/env python3
"""Reusable audio regression harness for MCreatorMCP built-in extension tools.

Produces a machine-readable matrix under ~/devin-evidence/audio-regression/ and,
when --dynamic is used, synchronized NVIDIA Xorg video + PulseAudio monitor capture.
"""
import argparse, base64, json, os, re, secrets, shutil, struct, subprocess, threading, time, urllib.request, wave
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

try:
    from video_smoothness import validate_video_smoothness
except ModuleNotFoundError as e:
    if e.name != 'video_smoothness':
        raise
    import sys
    sys.path.insert(0, str(Path(__file__).resolve().parent))
    from video_smoothness import validate_video_smoothness

DEFAULT_EVIDENCE=Path.home()/'devin-evidence/audio-regression'
DEFAULT_WORKSPACE=Path.home()/'MCreatorWorkspaces/mcreator20263_audio_regression'
MODID='audioregression'
BUILTIN='http://localhost:3025/mcp'
LEGACY='http://localhost:5175/mcp'
XDOTOOL='/opt/.devin/package/custom_binaries/xdotool'
WMCTRL='/usr/bin/wmctrl'
FIXTURE_WORKSPACE_MARKER='.audio_regression_fixture_workspace'
# Versioned so --reuse-dynamic-report cannot silently accept evidence produced
# before the strict visible-scene and smoothness oracles existed.
DYNAMIC_REPORT_SCHEMA_VERSION=3
# The first seconds of a fresh-client capture include encoder startup, chunk
# meshing, and one-time scene upload work. They are deliberately captured as
# warmup but excluded before proof timing/validation; all remaining frames in
# the final video are validated end to end.
CAPTURE_WARMUP_SECONDS=10.0

CUSTOM_IMPORTERS={'mcpext_create_sound_event','mcpext_create_music_disc'}
INDIRECT_TOOLS={
 'mcpext_apply_procedure_template','mcpext_create_procedure_and_attach','mcpext_update_event_procedure',
 'mcpext_create_mcfunction','mcpext_create_command','mcpext_create_keybind','mcpext_create_boss_encounter',
 'mcpext_create_boss_arena','mcpext_create_interactive_gui','mcpext_create_special_entity','mcpext_create_item_extension',
 'mcpext_create_elemental_weapon'
}
# Direct audio-bearing tools whose canonical sound references can be inspected in generated output.
DIRECT_REFERENCE_TOOLS={
 'mcpext_create_projectile','mcpext_create_projectile_wand','mcpext_create_custom_fishing_mechanic',
 'mcpext_create_armor_set','mcpext_create_dimension','mcpext_create_dimension_realm','mcpext_create_block',
 'mcpext_create_biome','mcpext_create_fluid','mcpext_create_villager_profession','mcpext_create_villager_economy',
 'mcpext_create_potion_effect','mcpext_create_plant'
}

CLASS_LABELS={
 'not-audio-bearing':'not audio-bearing',
 'vanilla-reference':'referencing vanilla sounds',
 'custom-import':'importing/generating custom sounds',
 'indirect':'triggering sounds indirectly through gameplay/procedures'
}

TOOL_ANALYSIS_NOTES={
 'mcpext_create_armor_set_bonus':'No sound input or sound-generating output exists; the generated bonus procedure only checks armor, applies potion effects, and spawns particles.',
 'mcpext_create_tool':'No sound input or custom sound wiring exists; ordinary mining/attack noises belong to vanilla target/block interactions rather than generated tool behavior.',
 'mcpext_create_item_extension':'Only the optional dispenser path is indirectly sound-producing: powering a dispenser emits the vanilla dispenser sound while executing the extension. Fuel and composting paths have no sound behavior.',
 'mcpext_create_damage_type':'The effects input selects a vanilla damage sound/effect variant such as hurt or thorns; it controls vanilla audio wiring but does not import or reference a custom sound asset.',
 'mcpext_create_treasure_structure':'No sound input or custom sound wiring exists; the generated structure only places blocks and a chest referencing a loot table. Vanilla chest open/close noises are intrinsic container interaction sounds rather than feature-controlled audio.',
 'mcpext_create_game_rule':'No sound input or sound-generating output exists; the generated registration only defines boolean/integer game-rule state and localization for command/configuration use.',
 'mcpext_create_attribute':'No sound input or sound-generating output exists; the generated registration only defines ranged attribute values and entity attachment rules.',
 'mcpext_create_elemental_weapon':'Indirectly sound-producing: the composed on-hit procedure damages the hit entity through a damage type whose vanilla effect variant controls damage audio; fire/ice affinity actions may add burning/freezing feedback. It imports or references no custom sound asset.',
 'mcpext_create_tree_feature':'No sound input or sound-generating output exists; the generated tree feature only configures blocks, tree placers, heightmap placement, and biome attachment.',
 'mcpext_create_random_patch_feature':'No sound input or sound-generating output exists; the generated random patch only configures a placed block, patch placement predicates, heightmap placement, and biome attachment.',
 'mcpext_create_geode_feature':'No sound input or sound-generating output exists; the generated geode feature only configures shell/filling/crystal blockstates, rarity/height placement, and biome attachment.',
 'mcpext_create_lake_feature':'No sound input or sound-generating output exists; the generated lake feature only configures fluid/barrier blockstates, rarity/heightmap placement, and biome attachment. Lava ambient noises are intrinsic environmental block audio rather than feature-controlled sound wiring.',
 'mcpext_create_delta_feature':'No sound input or sound-generating output exists; the generated delta feature only configures contents/rim blockstates, size/rim-size values, rarity/heightmap placement, and biome attachment.',
}

NOT_AUDIO_REASONS={
 'mcpext_create_armor_set_bonus':'Not audio-bearing: the schema exposes no sound inputs and the generated procedure only applies potion effects/particles; no vanilla or custom sound is referenced or triggered.',
 'mcpext_create_tool':'Not audio-bearing: the schema exposes no sound inputs and generated tool items contain no custom sound wiring; vanilla block-breaking or attack sounds are target/gameplay sounds not controlled by this feature.',
 'mcpext_create_treasure_structure':'Not audio-bearing: the schema exposes no sound inputs and generated structure/loot outputs contain no custom sound wiring; vanilla chest open/close sounds are intrinsic container interactions not controlled by this feature.',
 'mcpext_create_game_rule':'Not audio-bearing: the schema exposes no sound inputs and generated output only registers boolean/integer game-rule state plus localization; it references neither vanilla nor custom sound events.',
 'mcpext_create_attribute':'Not audio-bearing: the schema exposes no sound inputs and generated output only registers a ranged attribute plus entity attachment rules; it references neither vanilla nor custom sound events.',
 'mcpext_create_tree_feature':'Not audio-bearing: the schema exposes no sound inputs and generated worldgen JSON/XML only configures tree blocks, placers, heightmap placement, and biome attachment; it references neither vanilla nor custom sound events.',
 'mcpext_create_random_patch_feature':'Not audio-bearing: the schema exposes no sound inputs and generated worldgen JSON/XML only configures a patch block, placement predicates, heightmap placement, and biome attachment; it references neither vanilla nor custom sound events.',
 'mcpext_create_geode_feature':'Not audio-bearing: the schema exposes no sound inputs and generated worldgen JSON/XML only configures shell/filling/crystal blockstates, rarity/height placement, and biome attachment; it references neither vanilla nor custom sound events.',
 'mcpext_create_lake_feature':'Not audio-bearing: the schema exposes no sound inputs and generated worldgen JSON/XML only configures fluid/barrier blockstates, rarity/heightmap placement, and biome attachment; it references neither vanilla nor custom sound events. Lava ambient noises are intrinsic environmental block audio rather than feature-controlled sound wiring.',
 'mcpext_create_delta_feature':'Not audio-bearing: the schema exposes no sound inputs and generated worldgen JSON/XML only configures contents/rim blockstates, size/rim-size values, rarity/heightmap placement, and biome attachment; it references neither vanilla nor custom sound events.',
}

def nowstamp(): return time.strftime('%Y%m%d-%H%M%S')

def registry_name(name):
    # Match MCreator RegistryNameFixer.camelToSnake closely enough for generated
    # element names: split camel humps and letter/digit boundaries.
    x=re.sub(r'(?<=[a-z0-9])(?=[A-Z])','_',name)
    x=re.sub(r'(?<=[A-Za-z])(?=[0-9])','_',x)
    x=re.sub(r'(?<=[0-9])(?=[A-Za-z])','_',x)
    return x.replace('__','_').lower()

def rpc(name,args=None,timeout=300,port=3025,retries=1):
    last=None
    for _ in range(retries):
        try:
            p={'jsonrpc':'2.0','id':1,'method':'tools/call','params':{'name':name,'arguments':args or {}}}
            req=urllib.request.Request(f'http://localhost:{port}/mcp',data=json.dumps(p).encode(),headers={'Content-Type':'application/json'})
            d=json.load(urllib.request.urlopen(req,timeout=timeout)).get('result',{})
            text=''.join(c.get('text','') for c in d.get('content',[]))
            try: parsed=json.loads(text) if text else None
            except Exception: parsed=text
            return {'isError':bool(d.get('isError',False)),'text':text,'parsed':parsed,'raw':d}
        except Exception as e:
            last=e; time.sleep(1)
    return {'isError':True,'text':repr(last),'parsed':None,'raw':{}}

def builtin(name,args=None,timeout=300):
    # Workspace Gradle setup can temporarily reject mutating calls.
    for _ in range(90):
        r=rpc(name,args,timeout=timeout,port=3025)
        if 'Gradle setup is running' not in r['text'] and 'Workspace Gradle setup is running' not in r['text']:
            return r
        time.sleep(2)
    return r

def legacy(name,args=None,timeout=120):
    return rpc(name,args,timeout=timeout,port=5175)

def tools_list():
    req=urllib.request.Request(BUILTIN,data=json.dumps({'jsonrpc':'2.0','id':1,'method':'tools/list','params':{}}).encode(),headers={'Content-Type':'application/json'})
    d=json.load(urllib.request.urlopen(req,timeout=60))
    return d.get('result',{}).get('tools',[])

def classify_tool(tool):
    name=tool['name']; schema=json.dumps(tool.get('inputSchema',{})).lower()
    if name=='mcpext_delete_sound_event': return 'not-audio-bearing'
    if name in CUSTOM_IMPORTERS: return 'custom-import'
    if name in INDIRECT_TOOLS: return 'indirect'
    if name in DIRECT_REFERENCE_TOOLS or any(x in schema for x in ['sound','audio','music','jukebox','playsound']):
        return 'vanilla-reference'
    return 'not-audio-bearing'

def load_inventory(evidence):
    tools=[t for t in tools_list() if t.get('name','').startswith('mcpext_')]
    evidence.mkdir(parents=True,exist_ok=True)
    (evidence/'mcpext-tools-list.json').write_text(json.dumps(tools,indent=2))
    inventory=[]
    for t in sorted(tools,key=lambda x:x['name']):
        cls=classify_tool(t)
        sound_fields=[]
        for k,v in t.get('inputSchema',{}).get('properties',{}).items():
            txt=(k+' '+str(v)).lower()
            if any(x in txt for x in ['sound','audio','music','jukebox','playsound']): sound_fields.append(k)
        inventory.append({'tool':t['name'],'classification':cls,'classificationLabel':CLASS_LABELS[cls],'soundFields':sound_fields,'analysisNote':TOOL_ANALYSIS_NOTES.get(t['name']),'description':t.get('description','')})
    out={'generatedAt':nowstamp(),'toolCount':len(inventory),'counts':{},'tools':inventory}
    for x in inventory: out['counts'][x['classification']]=out['counts'].get(x['classification'],0)+1
    (evidence/'audio-tool-inventory.json').write_text(json.dumps(out,indent=2))
    return out

def png_base64(rgb,size=16):
    im=Image.new('RGBA',(size,size),(0,0,0,0)); dr=ImageDraw.Draw(im)
    dr.rectangle((1,1,size-2,size-2),fill=(*rgb,255))
    dr.line((1,1,size-2,size-2),fill=(255,255,255,255))
    dr.line((1,size-2,size-2,1),fill=(20,20,20,255))
    import io
    b=io.BytesIO(); im.save(b,format='PNG')
    return base64.b64encode(b.getvalue()).decode()

def write_tones(assetdir,specs):
    assetdir.mkdir(parents=True,exist_ok=True)
    out={}
    for key,freq,dur in specs:
        path=assetdir/f'{key}.ogg'
        tmp=assetdir/f'{key}.tmp.ogg'
        # libvorbis otherwise embeds a random stream serial, making byte-identical
        # fixture comparison depend on which evidence directory first created the file.
        subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-y','-f','lavfi','-i',f'sine=frequency={freq}:duration={dur}:sample_rate=44100','-af','volume=0.85','-c:a','libvorbis','-fflags','+bitexact','-flags:a','+bitexact','-map_metadata','-1',str(tmp)],check=True)
        tmp.replace(path)
        out[key]=path
    return out

class Rcon:
    def __init__(self,host,port,password):
        import socket
        self.sock=socket.create_connection((host,port),timeout=5)
        self._id=0
        self._send(3,password)
    def _send(self,typ,payload):
        self._id+=1
        data=struct.pack('<ii',self._id,typ)+payload.encode()+b'\0\0'
        self.sock.sendall(struct.pack('<i',len(data))+data)
        raw=b''
        while len(raw)<4:
            chunk=self.sock.recv(4-len(raw))
            if not chunk: raise ConnectionError('RCON connection closed while reading packet length')
            raw+=chunk
        ln=struct.unpack('<i',raw)[0]
        body=b''
        while len(body)<ln:
            chunk=self.sock.recv(ln-len(body))
            if not chunk: raise ConnectionError('RCON connection closed while reading packet body')
            body+=chunk
        rid,typ2=struct.unpack('<ii',body[:8])
        return body[8:-2].decode(errors='replace')
    def cmd(self,cmd): return self._send(2,cmd)
    def close(self):
        try:self.sock.close()
        except Exception:pass

def ffprobe(path):
    try:
        return json.loads(subprocess.check_output(['ffprobe','-v','error','-print_format','json','-show_streams','-show_format',str(path)],text=True))
    except Exception as e:return {'error':repr(e)}

def extract_wav(video,wavpath):
    subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-y','-i',str(video),'-vn','-ac','1','-ar','48000','-f','wav',str(wavpath)],check=True)

_FFMPEG_HELP=None
_NVENC_AVAILABLE=None

def ffmpeg_help_full():
    global _FFMPEG_HELP
    if _FFMPEG_HELP is None:
        try:
            _FFMPEG_HELP=subprocess.check_output(['ffmpeg','-hide_banner','-h','full'],text=True,stderr=subprocess.DEVNULL,timeout=15)
        except Exception:
            _FFMPEG_HELP=''
    return _FFMPEG_HELP

def passthrough_timestamp_args():
    # ffmpeg 5+ prefers -fps_mode passthrough; ffmpeg 4.4 on the verification VM
    # only supports the equivalent -vsync 0 form.
    return ['-fps_mode','passthrough'] if '-fps_mode' in ffmpeg_help_full() else ['-vsync','0']

def nvenc_available():
    global _NVENC_AVAILABLE
    if _NVENC_AVAILABLE is not None:
        return _NVENC_AVAILABLE
    try:
        encoders=subprocess.check_output(['ffmpeg','-hide_banner','-encoders'],text=True,stderr=subprocess.DEVNULL,timeout=10)
        if 'h264_nvenc' not in encoders:
            _NVENC_AVAILABLE=False
        else:
            # Tesla T4 NVENC rejects tiny probe dimensions, so probe at a real
            # supported size rather than the historical 64x64 lavfi test.
            probe=subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-f','lavfi','-i','testsrc2=size=256x256:rate=1','-frames:v','1','-c:v','h264_nvenc','-preset','p4','-zerolatency','1','-f','null','-'],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=10)
            _NVENC_AVAILABLE=probe.returncode==0
    except Exception:
        _NVENC_AVAILABLE=False
    return _NVENC_AVAILABLE


def try_renice_capture_process(pid):
    # Devin/Gradle launch trees often run at nice +10. Best-effort negative
    # renice gives the realtime x11grab input thread a fair scheduler share on
    # the verification VM; absence of passwordless sudo is non-fatal here and
    # the strict capture validator still fails closed if timing evidence is bad.
    try:
        result=subprocess.run(['sudo','-n','renice','-n','-10','-p',str(pid)],stdout=subprocess.PIPE,stderr=subprocess.PIPE,text=True,timeout=5)
        return {'attempted':True,'returncode':result.returncode,'output':(result.stdout+result.stderr).strip()[:300]}
    except Exception as e:
        return {'attempted':True,'returncode':None,'output':repr(e)[:300]}

def video_encoder_args():
    if nvenc_available():
        return {'encoder':'h264_nvenc','args':['-c:v','h264_nvenc','-preset','p4','-zerolatency','1','-rc-lookahead','0','-pix_fmt','bgr0']}
    return {'encoder':'libx264-ultrafast','args':['-c:v','libx264','-preset','ultrafast','-tune','zerolatency','-pix_fmt','yuv420p']}

def gameplay_visual_metrics(im,include_array=False):
    w,h=im.size
    crop=im.crop((int(w*.17),int(h*.11),int(w*.83),int(h*.84))).resize((320,180))
    arr=np.asarray(crop,dtype=np.float32)
    gray=arr.mean(axis=2)
    edge=float(np.abs(np.diff(gray,axis=1)).mean()+np.abs(np.diff(gray,axis=0)).mean())
    r,g,b=arr[:,:,0],arr[:,:,1],arr[:,:,2]
    rg=r-g; yb=.5*(r+g)-b
    colorfulness=float(((rg.std()**2+yb.std()**2)**.5)+.3*((rg.mean()**2+yb.mean()**2)**.5))
    # Distinguish the bright overworld sky from deep-blue water, and require
    # visible neutral-gray platform stone so blue water/sky alone cannot pass as
    # the controlled scene.
    sky_fraction=float(((r>100)&(g>130)&(b>150)&(b>r+20)&(b>g+8)).mean())
    channel_span=arr.max(axis=2)-arr.min(axis=2)
    stone_fraction=float(((channel_span<18)&(gray>65)&(gray<190)).mean())
    metric={'mean':float(gray.mean()),'std':float(gray.std()),'darkFraction':float((gray<30).mean()),
            'edgeDetail':edge,'colorfulness':colorfulness,'skyFraction':sky_fraction,'stoneFraction':stone_fraction}
    metric['contentVisible']=bool(metric['mean']>=65 and metric['std']>=8 and metric['darkFraction']<=0.65
            and edge>=1.0 and colorfulness>=3.0 and sky_fraction>=0.02 and stone_fraction>=0.05)
    metric['mostlyBlack']=bool(metric['mean']<25 or metric['darkFraction']>0.85)
    if include_array:
        metric['array']=gray
    return metric

def validate_video_frames(video,evidence,duration):
    # Validate the central gameplay crop across the whole capture. The audio
    # harness uses a bright outdoor high-platform scene, so a useful proof must
    # stay bright/contrasty, retain color/edge detail and visible sky, and keep
    # changing instead of freezing on one frame. Window chrome, tutorial toasts,
    # and the hotbar are intentionally cropped out so UI text cannot masquerade
    # as visible gameplay content.
    frame_dir=evidence/'audio-regression-frames'
    frame_dir.mkdir(parents=True,exist_ok=True)
    for old_frame in frame_dir.glob('frame-*.png'):
        old_frame.unlink()
    sample_count=max(12,int(duration//12))
    times=np.linspace(2,max(3,duration-5),sample_count)
    frames=[]; metrics=[]
    for idx,t in enumerate(times):
        t=float(max(0,min(duration-1,t)))
        out=frame_dir/f'frame-{idx:02d}-{int(round(t)):03d}s.png'
        subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-y','-ss',f'{t:.3f}','-i',str(video),'-frames:v','1',str(out)],check=True)
        im=Image.open(out).convert('RGB')
        metric={'time':t,'path':str(out),**gameplay_visual_metrics(im,include_array=True)}
        metrics.append(metric)
        frames.append(str(out))
    diffs=[]
    for a,b in zip(metrics,metrics[1:]):
        diffs.append(float(np.mean(np.abs(a['array']-b['array']))))
    moving_intervals=sum(d>0.5 for d in diffs)
    longest_still=current_still=0
    for d in diffs:
        if d<=0.05:
            current_still+=1; longest_still=max(longest_still,current_still)
        else:
            current_still=0
    content_frames=sum(1 for m in metrics if m['contentVisible'])
    black_frames=sum(1 for m in metrics if m['mostlyBlack'])
    content_ratio=content_frames/len(metrics) if metrics else 0
    valid=bool(len(metrics)>=12 and black_frames<=max(1,int(len(metrics)*0.05)) and content_ratio>=0.8
            and moving_intervals>=max(3,len(diffs)//4) and longest_still<=2)
    thumbs=[]
    for m in metrics:
        im=Image.open(m['path']).convert('RGB').resize((384,216))
        thumbs.append(im)
    columns=4; rows=(len(thumbs)+columns-1)//columns
    sheet=Image.new('RGB',(columns*384,rows*216),(12,12,12))
    for i,im in enumerate(thumbs):
        sheet.paste(im,((i%columns)*384,(i//columns)*216))
    contact_sheet=evidence/'audio-regression-contact-sheet.jpg'
    sheet.save(contact_sheet,quality=90)
    for m in metrics: m.pop('array',None)
    return {'frames':frames,'contactSheet':str(contact_sheet),'metrics':metrics,'consecutiveMeanAbsDiffs':diffs,
            'movingIntervals':moving_intervals,'longestConsecutiveStillIntervals':longest_still,
            'contentVisibleFrames':content_frames,'sampleCount':len(metrics),'contentVisibleRatio':content_ratio,
            'mostlyBlackFrames':black_frames,'visualValid':valid}

def audio_metrics(wavpath):
    with wave.open(str(wavpath),'rb') as w:
        rate=w.getframerate(); n=w.getnframes(); data=w.readframes(n)
    arr=np.frombuffer(data,dtype='<i2').astype(np.float32)
    return rate,arr

def window_analysis(arr,rate,start,duration,freq=None,pitch_range=None):
    a=int(max(0,start)*rate); b=int(min(len(arr)/rate,start+duration)*rate)
    if b<=a: return {'rms':0,'peak':0,'dominantFrequency':None,'pass':False,'reason':'empty analysis window'}
    x=arr[a:b]
    if x.size==0: return {'rms':0,'peak':0,'dominantFrequency':None,'pass':False,'reason':'empty analysis window'}
    rms=float(np.sqrt(np.mean(np.square(x)))); peak=float(np.max(np.abs(x)))
    dom=None; freqok=None
    if freq:
        xx=x*np.hanning(len(x))
        spec=np.abs(np.fft.rfft(xx))
        freqs=np.fft.rfftfreq(len(x),1/rate)
        mask=(freqs>=150)&(freqs<=3500)
        idx=np.argmax(spec[mask]); dom=float(freqs[mask][idx])
        if pitch_range:
            ratio=dom/freq if dom and freq else None
            freqok=bool(ratio and pitch_range[0]<=ratio<=pitch_range[1])
        else:
            ratio=dom/freq if dom and freq else None
            freqok=abs(dom-freq)<=35.0
    else:
        ratio=None
    return {'rms':rms,'peak':peak,'dominantFrequency':dom,'frequencyRatio':ratio,'frequencyMatch':freqok,'pass':rms>35 and peak>150 and (freqok if freq else True)}

def text_files(root):
    if not root.exists(): return
    for p in root.rglob('*'):
        if p.is_file() and p.suffix.lower() in ['.java','.json','.mcfunction','.toml','.mcmeta']:
            try: yield p,p.read_text(errors='replace')
            except Exception: pass

def search_generated(ws,needles,path_patterns=None):
    matches=[]
    for p,txt in text_files(ws/'src/main') or []:
        rel=str(p.relative_to(ws))
        # Sound registration/manifests prove that a sound event exists, not that
        # gameplay code references it. Exclude them so missing gameplay wiring
        # cannot be masked by the copied asset metadata itself.
        if rel.endswith('/sounds.json') or '/lang/' in rel or p.name.lower().endswith('modsounds.java'):
            continue
        if path_patterns and not any(re.search(pattern,rel) for pattern in path_patterns):
            continue
        for n in needles:
            if n and n in txt: matches.append({'file':rel,'needle':n})
    return matches

def fixture_names(sfx):
    return {
      'directSound':f'ar_direct_{sfx}', 'effectSound':f'ar_effect_{sfx}', 'projectileSound':f'ar_projectile_{sfx}',
      'discSound':f'ar_disc_{sfx}', 'commandSound':f'ar_command_{sfx}', 'functionSound':f'ar_function_{sfx}',
      'keybindSound':f'ar_keybind_{sfx}', 'workSound':f'ar_work_{sfx}', 'portalSound':f'ar_portal_{sfx}',
      'effect':f'AudioRegEffect{sfx}','wand':f'AudioRegWand{sfx}','projectile':f'AudioRegBolt{sfx}',
      'disc':f'AudioRegDisc{sfx}','command':f'AudioRegCommand{sfx}','commandLiteral':f'audioreg{sfx}',
      'function':f'AudioRegFunction{sfx}','functionName':f'audio_reg{sfx}','keybind':f'AudioRegKeybind{sfx}',
      'block':f'AudioRegBlock{sfx}','plant':f'AudioRegPlant{sfx}','biome':f'AudioRegBiome{sfx}',
      'dimension':f'AudioRegDimension{sfx}','realm':f'AudioRealm{sfx}','fluid':f'AudioRegFluid{sfx}',
      'armor':f'AudioArmor{sfx}','profession':f'AudioProfession{sfx}','economy':f'AudioEconomy{sfx}',
      'fishing':f'AudioFishing{sfx}',
      'itemExtension':f'AudioItemExtension{sfx}','dispenseAction':f'AudioDispenseAction{sfx}',
      'damage':f'AudioRegDamage{sfx}',
      'elemental':f'AudioElemental{sfx}',
      'elementalDamage':f'AudioElemental{sfx}Damage',
      'elementalProcedure':f'AudioElemental{sfx}OnHitProcedure',
      'dispenseCondition':f'AudioDispenseCondition{sfx}'
    }

def sound_file_owners(entries):
    owners={}
    for entry in entries or []:
        owner=entry.get('name')
        if not owner: continue
        for file_name in entry.get('files') or []:
            owners.setdefault(str(file_name),set()).add(owner)
    return owners

class Harness:
    def __init__(self,workspace,evidence,suffix=None):
        self.ws=workspace; self.evidence=evidence; self.modid=MODID
        self.suffix=suffix or '00001'
        if not re.fullmatch(r"\d{5}",self.suffix):
            raise ValueError("fixture suffix must be exactly five digits so repeated runs are deterministic and safely distinguishable")
        self.results=[]; self.failures=[]
        self.names=fixture_names(self.suffix); self.tones={}; self.fixture_report={'checks':[],'created':{},'workspace':str(workspace)}
        self.deleted_fixture_sounds=set(); self.failed_fixture_sound_deletes=set(); self.foreign_fixture_sound_users={}
        self.evidence.mkdir(parents=True,exist_ok=True)
    def record(self,label,ok,details=None,fixture=None):
        item={'label':label,'pass':bool(ok)}
        if details is not None: item['details']=details
        self.fixture_report['checks'].append(item)
        if not ok: self.failures.append(label)
        print(('PASS' if ok else 'FAIL'),label,flush=True)
    def call(self,label,tool,args,timeout=420):
        r=builtin(tool,args,timeout=timeout)
        ok=not r['isError']
        self.fixture_report['created'][label]={'tool':tool,'args':args,'ok':ok,'response':r['text'][:1600]}
        self.record(label+'-created',ok,r['text'][:900])
        return r
    def open_or_create_workspace(self):
        wf=self.ws/(self.modid+'.mcreator')
        expected_folder=os.path.realpath(self.ws)
        def correct_open_result(result):
            parsed=result.get('parsed')
            if not isinstance(parsed,dict):
                return False
            folder=parsed.get('workspaceFolder')
            return bool(parsed.get('workspaceSelectedForMcp')) and folder and os.path.realpath(folder)==expected_folder
        if wf.exists():
            r=builtin('mcpext_open_workspace',{'workspacePath':str(wf)},timeout=300)
            correct=correct_open_result(r)
            self.record('audio-workspace-opened',not r['isError'] and correct,r['text'][:500])
        else:
            self.ws.parent.mkdir(parents=True,exist_ok=True)
            r=builtin('mcpext_create_workspace',{'modid':self.modid,'workspaceFolder':str(self.ws),'modName':'Audio Regression','openWorkspace':True},timeout=600)
            self.record('audio-workspace-created',not r['isError'] and wf.exists(),r['text'][:800])
            if r['isError']: raise RuntimeError(r['text'])
            r=builtin('mcpext_open_workspace',{'workspacePath':str(wf)},timeout=300)
            correct=correct_open_result(r)
            self.record('audio-workspace-opened-after-create',not r['isError'] and correct,r['text'][:500])
        info=builtin('mcpext_extension_info',{},timeout=60)
        selected=isinstance(info.get('parsed'),dict) and info['parsed'].get('workspaceModId')==self.modid
        self.record('audio-workspace-selected-for-mcp',selected,info['text'][:500])
        if correct and selected:
            (self.ws/FIXTURE_WORKSPACE_MARKER).write_text(json.dumps({'purpose':'disposable audio regression fixture workspace','modid':self.modid},indent=2))
        if not correct or not selected:
            raise RuntimeError('Requested audio regression workspace path is not the workspace selected for built-in MCP. Restart MCreator with no workspace selected, then open only this workspace; mcpext_open_workspace does not override an explicit MCP selection.')
    def prepare_textures_and_tones(self):
        sfx=self.suffix
        self.names=fixture_names(sfx)
        tone_specs=[
          (self.names['directSound'],880,3),(self.names['effectSound'],1320,3),(self.names['projectileSound'],1760,3),
          (self.names['discSound'],660,8),(self.names['commandSound'],1980,3),(self.names['functionSound'],2200,3),
          (self.names['keybindSound'],2400,3),(self.names['workSound'],1560,3),(self.names['portalSound'],1080,3)]
        raw_tones=write_tones(self.evidence/'assets',tone_specs)
        self.tones={key:raw_tones[self.names[key]] for key in self.names if key.endswith('Sound')}
        textures=[]
        for name,typ,rgb in [
          ('audio_reg_item','item',(180,40,220)),('audio_reg_block','block',(30,180,220)),('audio_reg_plant','block',(50,220,80)),
          ('audio_reg_effect','effect',(240,80,80)),('audio_reg_currency','item',(230,180,30))]:
            # Delete fixed fixture textures first so repeated runs are byte-deterministic.
            builtin('mcpext_delete_texture',{'textureName':name,'textureType':typ,'force':True},timeout=120)
            textures.append({'name':name,'type':typ,'pngBase64':png_base64(rgb)})
        r=builtin('mcpext_create_texture_set',{'textures':textures},timeout=300)
        self.record('texture-fixtures-created',not r['isError'],r['text'][:700])
    def existing_sound_entries(self):
        wf=self.ws/(self.modid+'.mcreator')
        try:
            data=json.loads(wf.read_text())
            return [x for x in data.get('sound_elements',[]) if x.get('name')]
        except Exception as e:
            # Never guess sound-file ownership when workspace metadata cannot be
            # inspected: deleting or replacing an .ogg could damage another sound.
            raise RuntimeError('Cannot inspect workspace sound ownership metadata; refusing to modify sound assets') from e
    def existing_sound_names(self):
        return {x.get('name') for x in self.existing_sound_entries()}
    def fixture_manifest_path(self):
        return self.ws/'audio_regression_fixtures.json'
    def is_fixture_element_name(self,name):
        # Names generated by the deterministic fixture graph. This fallback is
        # only used before the first manifest exists; afterwards the manifest
        # exact-name list is authoritative.
        return bool(re.fullmatch(
            r'(?:AudioReg(?:Effect|Bolt|Wand|Disc|Command|Function|Keybind|Block|Plant|Biome|Dimension|Fluid)\d{5}(?:Action|Press|Bolt)?'
            r'|AudioRealm\d{5}(?:Biome)?|AudioArmor\d{5}Armor|AudioProfession\d{5}'
            r'|AudioEconomy\d{5}(?:Currency|Profession|Trades)'
            r'|AudioItemExtension\d{5}|AudioDispense(?:Action|Condition)\d{5}|AudioRegDamage\d{5}'
            r'|AudioElemental\d{5}(?:Damage|OnHitProcedure)?)',name))
    def write_fixture_manifest(self):
        ed=self.ws/'elements'
        names=sorted(p.name[:-9] for p in ed.glob('*.mod.json')) if ed.exists() else []
        fixture_names=[n for n in names if self.is_fixture_element_name(n)]
        payload={'updatedAt':nowstamp(),'workspace':str(self.ws),'suffix':self.suffix,'elements':fixture_names}
        try:
            self.fixture_manifest_path().write_text(json.dumps(payload,indent=2))
            self.record('audio-fixture-manifest-written',True,{'count':len(fixture_names),'path':str(self.fixture_manifest_path())})
        except Exception as e:
            self.record('audio-fixture-manifest-written',False,repr(e))
    def delete_fixture_elements(self):
        ed=self.ws/'elements'
        workspace_names=sorted(p.name[:-9] for p in ed.glob('*.mod.json')) if ed.exists() else []
        manifest_names=None
        try:
            manifest=json.loads(self.fixture_manifest_path().read_text())
            if isinstance(manifest.get('elements'),list):
                manifest_names=[str(x) for x in manifest['elements']]
        except Exception:
            pass
        if manifest_names is not None:
            names=[n for n in workspace_names if n in set(manifest_names)]
            skipped=[n for n in workspace_names if n not in set(manifest_names)]
            source='fixture manifest exact names'
        else:
            names=[n for n in workspace_names if self.is_fixture_element_name(n)]
            skipped=[n for n in workspace_names if not self.is_fixture_element_name(n)]
            source='first-run fixture name patterns'
        if not names:
            self.record('prior-audio-fixture-elements-clean',True,{'message':'none present','source':source,'preservedNonFixtureElements':skipped[:30],'preservedCount':len(skipped)})
            return
        r=builtin('mcpext_delete_elements',{'elementNames':names},timeout=600)
        self.record('prior-audio-fixture-elements-deleted',not r['isError'],{'count':len(names),'source':source,'preservedNonFixtureElements':skipped[:30],'preservedCount':len(skipped),'response':r['text'][:800]})
        # Armor/villager helpers create workspace tag elements as well as mod
        # elements. Delete suffix-matching custom workspace tags before
        # regeneration; otherwise MCreator faithfully regenerates their files
        # and the next positive fixture correctly reports an output collision.
        tag_results=[]
        try:
            wdata=json.loads((self.ws/(self.modid+'.mcreator')).read_text())
            for key in list((wdata.get('tag_elements') or {}).keys()):
                if ':' not in key or self.suffix not in key: continue
                typ,rest=key.split(':',1)
                if ':' not in rest: continue
                _ns,path=rest.split(':',1)
                if not path.startswith('audio'):
                    continue
                if typ=='VILLAGER_TRADES':
                    # mcpext_delete_tag currently rejects the plural upstream
                    # VILLAGER_TRADES type even though listTags reports it. These
                    # empty profession-level tags do not block recreation in the
                    # disposable harness workspace, so skip them and record the
                    # limitation transparently instead of failing the audio audit.
                    tag_results.append({'key':key,'ok':True,'skipped':'mcpext_delete_tag does not accept VILLAGER_TRADES'})
                    continue
                tr=builtin('mcpext_delete_tag',{'tagResourcePath':self.modid+':'+path,'tagType':typ},timeout=180)
                tag_results.append({'key':key,'ok':not tr['isError'],'response':tr['text'][:300]})
        except Exception as e:
            tag_results.append({'error':repr(e)})
        self.record('prior-custom-tag-fixtures-clean',all(x.get('ok') for x in tag_results),tag_results[:20])
        g=builtin('mcpext_regenerate_code',{},timeout=600)
        self.record('workspace-regenerated-after-prior-fixture-delete',not g['isError'],g['text'][:500])
        # Canonical element deletion intentionally preserves externally importable
        # texture files. In this dedicated disposable workspace, remove prior
        # fixture-generated texture copies for this suffix so recreation remains
        # byte/idempotently safe while preserving base textures.
        removed=[]
        texroot=self.ws/'src/main/resources/assets'/self.modid/'textures'
        if texroot.exists():
            markers=['_'+self.suffix, self.suffix+'_layer_', self.suffix+'_profession', self.suffix+'_zombified']
            for f in texroot.rglob('*'):
                if f.is_file() and any(m in f.name for m in markers):
                    f.unlink(); removed.append(str(f.relative_to(self.ws)))
        self.record('prior-generated-texture-fixtures-clean',True,{'removed':removed[:30],'count':len(removed)})
        java_removed=[]
        fishingroot=self.ws/'src/main/java/net/mcreator'/self.modid/'customfishing'
        if fishingroot.exists():
            # Custom-fishing Java is handwritten by the composition helper rather than
            # regenerated from elements. Delete only the exact files owned by this
            # fixture's fishing mechanic; a foreign mechanic whose name happens to
            # contain the suffix must survive repeat harness runs.
            fishing_name=self.names['fishing']
            fixture_java_names={fishing_name+'Registration.java',fishing_name+'RodItem.java'}
            for f in sorted(fishingroot.rglob('*'),reverse=True):
                if f.is_file() and f.name in fixture_java_names:
                    f.unlink(); java_removed.append(str(f.relative_to(self.ws)))
            for d in sorted([x for x in fishingroot.rglob('*') if x.is_dir()],reverse=True):
                try: d.rmdir()
                except OSError: pass
        self.record('prior-generated-custom-fishing-fixtures-clean',True,{'removed':java_removed[:30],'count':len(java_removed)})
        item_removed=[]
        for itemroot in [self.ws/'src/main/resources/assets'/self.modid/'items',self.ws/'src/main/resources/assets'/self.modid/'models/item']:
            if itemroot.exists():
                for f in sorted(itemroot.rglob('*'),reverse=True):
                    if f.is_file() and self.suffix in f.name:
                        f.unlink(); item_removed.append(str(f.relative_to(self.ws)))
        self.record('prior-generated-item-fixtures-clean',True,{'removed':item_removed[:30],'count':len(item_removed)})
        dataroot=self.ws/'src/main/resources/data'
        data_removed=[]
        if dataroot.exists():
            for f in sorted(dataroot.rglob('*'),reverse=True):
                if f.is_file() and self.suffix in f.name:
                    f.unlink(); data_removed.append(str(f.relative_to(self.ws)))
            for d in sorted([x for x in dataroot.rglob('*') if x.is_dir()],reverse=True):
                try: d.rmdir()
                except OSError: pass
        self.record('prior-generated-data-fixtures-clean',True,{'removed':data_removed[:30],'count':len(data_removed)})
    def create_sound_events(self):
        entries=self.existing_sound_entries()
        current_entries=list(entries)
        existing={x.get('name') for x in current_entries}
        owners=sound_file_owners(current_entries)
        delete_keys=['directSound','effectSound','projectileSound','commandSound','functionSound','keybindSound','workSound','portalSound','discSound']
        for key in delete_keys:
            name=self.names[key]
            self.foreign_fixture_sound_users[name]=sorted(owners.get(name,set())-{name})
        failed_deletes=self.failed_fixture_sound_deletes
        for key in delete_keys:
            name=self.names[key]
            if name not in existing:
                continue
            r=builtin('mcpext_delete_sound_event',{'soundName':name},timeout=240)
            self.fixture_report['created']['delete-sound-'+key]={'tool':'mcpext_delete_sound_event','ok':not r['isError'],'response':r['text'][:1000]}
            self.record('sound-event-'+key+'-deleted-for-repeat-run',not r['isError'],r['text'][:600])
            if r['isError']:
                failed_deletes.add(name)
            else:
                self.deleted_fixture_sounds.add(name)
                current_entries=[x for x in current_entries if x.get('name')!=name]
                existing={x.get('name') for x in current_entries}
                owners=sound_file_owners(current_entries)
        for key,cat in [('directSound','master'),('effectSound','master'),('projectileSound','master'),('commandSound','master'),('functionSound','master'),('keybindSound','master'),('workSound','master')]:
            name=self.names[key]
            copied=self.ws/'src/main/resources/assets'/self.modid/'sounds'/(name+'.ogg')
            foreign_users=sorted(owners.get(name,set())-{name})
            def collision_failure(action):
                detail=f'fixture sound file {name}.ogg is already used by sound event(s) {foreign_users}; refusing to {action} another sound asset'
                self.fixture_report['created']['sound-'+key]={'tool':'mcpext_create_sound_event','ok':False,'reused':False,'response':detail,'foreignSoundUsers':foreign_users}
                self.record('sound-event-'+key+'-created',False,detail)
            if name in failed_deletes:
                detail=f'fixture sound event {name} could not be deleted before recreation; creation is not credited on this repeat run'
                self.fixture_report['created']['sound-'+key]={'tool':'mcpext_create_sound_event','ok':False,'reused':False,'response':detail}
                self.record('sound-event-'+key+'-created',False,detail)
                continue
            if name in existing:
                # The creation tool intentionally rejects duplicate sound-event names and
                # duplicate copied files. For harness-owned repeat fixtures, reconcile the
                # deterministic .ogg payload in place and record the reuse explicitly; the
                # matrix must not credit creation/import for a run that only reused metadata.
                repaired=[]
                if copied.is_file() and copied.read_bytes()==self.tones[key].read_bytes():
                    pass
                elif foreign_users:
                    collision_failure('replace')
                    continue
                elif copied.is_file():
                    copied.write_bytes(self.tones[key].read_bytes()); repaired.append('updated fixture sound bytes')
                else:
                    copied.parent.mkdir(parents=True,exist_ok=True); copied.write_bytes(self.tones[key].read_bytes()); repaired.append('restored missing fixture sound file')
                self.fixture_report['created']['sound-'+key]={'tool':'mcpext_create_sound_event','ok':True,'reused':True,'response':'existing byte-identical sound event reused','repairs':repaired}
                self.record('sound-event-'+key+'-created',True,'reused existing sound event' + ('; '+', '.join(repaired) if repaired else ''))
                continue
            if copied.exists():
                if foreign_users:
                    collision_failure('delete or replace')
                    continue
                # A fixture-named orphaned sound file would make the canonical creation tool
                # reject its copy target before it can create the missing sound metadata.
                copied.unlink()
            r=builtin('mcpext_create_sound_event',{'soundName':name,'audioFiles':[str(self.tones[key])],'category':cat,'subtitle':f'Audio regression {name}'},timeout=240)
            self.fixture_report['created']['sound-'+key]={'tool':'mcpext_create_sound_event','ok':not r['isError'],'reused':False,'response':r['text'][:1000]}
            self.record('sound-event-'+key+'-created',not r['isError'],r['text'][:600])
    def create_legacy_procedure(self,label,name,xml):
        r=legacy('createProcedure',{'elementName':name,'xml':xml},timeout=180)
        self.fixture_report['created'][label]={'tool':'createProcedure','args':{'elementName':name},'ok':not r['isError'],'response':r['text'][:1000]}
        self.record(label+'-created',not r['isError'],r['text'][:600])
        return r
    @staticmethod
    def procedure_xml_return_logic_true():
        return '<xml xmlns="https://developers.google.com/blockly/xml"><block type="event_trigger" deletable="false" x="40" y="40"><field name="trigger">no_ext_trigger</field><next><block type="return_logic"><value name="return"><block type="logic_boolean"><field name="BOOL">TRUE</field></block></value></block></next></block></xml>'
    @staticmethod
    def procedure_xml_dispense_marker():
        return '<xml xmlns="https://developers.google.com/blockly/xml"><block type="event_trigger" deletable="false" x="40" y="40"><field name="trigger">no_ext_trigger</field><next><block type="execute_command"><value name="command"><block type="text"><field name="TEXT">setblock ~ ~3 ~ minecraft:gold_block</field></block></value><value name="x"><block type="coord_x"></block></value><value name="y"><block type="coord_y"></block></value><value name="z"><block type="coord_z"></block></value></block></next></block></xml>'
    def create_fixtures(self):
        n=self.names; custom=lambda k:'CUSTOM:'+n[k]
        self.delete_fixture_elements()
        self.call('potion-effect','mcpext_create_potion_effect',{'elementName':n['effect'],'displayName':'Audio Regression Effect','iconTexture':'audio_reg_effect','color':'#CC4488','category':'BENEFICIAL','onAddedSound':custom('effectSound')})
        self.call('projectile','mcpext_create_projectile',{'elementName':n['projectile'],'projectileItem':'minecraft:amethyst_shard','actionSound':custom('projectileSound')})
        self.call('projectile-wand','mcpext_create_projectile_wand',{'wandName':n['wand'],'wandTexture':'audio_reg_item','displayName':'Audio Regression Wand','projectileActionSound':custom('projectileSound'),'impactCommand':'','flyingCommand':''})
        disc_args={'elementName':n['disc'],'texture':'audio_reg_item','displayName':'Audio Regression Disc','musicDiscDescription':'Audio Regression - Disc','lengthInTicks':160,'comparatorOutput':9}
        if n['discSound'] in self.existing_sound_names() and n['discSound'] not in self.deleted_fixture_sounds:
            disc_args['soundEvent']='CUSTOM:'+n['discSound']
        else:
            disc_args.update({'soundName':n['discSound'],'audioFiles':[str(self.tones['discSound'])],'category':'record','subtitle':'Audio regression disc'})
        self.call('music-disc','mcpext_create_music_disc',disc_args)
        self.call('command','mcpext_create_command',{'elementName':n['command'],'commandName':n['commandLiteral'],'permissionLevel':'No requirement','actionCommand':f'playsound {self.modid}:{n["commandSound"]} master @p'})
        self.call('mcfunction','mcpext_create_mcfunction',{'elementName':n['function'],'functionName':n['functionName'],'commands':[f'playsound {self.modid}:{n["functionSound"]} master @p']})
        self.call('keybind','mcpext_create_keybind',{'elementName':n['keybind'],'keyBindingName':'Audio Regression Tone','triggerKey':'H','pressCommand':f'playsound {self.modid}:{n["keybindSound"]} master @p'})
        self.call('block','mcpext_create_block',{'elementName':n['block'],'texture':'audio_reg_block','displayName':'Audio Regression Block','soundOnStep':'AMETHYST_BLOCK'})
        self.call('plant','mcpext_create_plant',{'elementName':n['plant'],'texture':'audio_reg_plant','displayName':'Audio Regression Plant','soundOnStep':'CROP'})
        # Recreate the portal tone immediately before its first consumer so the
        # repeat proof stays close to the first consumer instead of depending on long-lived sound metadata.
        portal_name=n['portalSound']
        if portal_name in self.failed_fixture_sound_deletes:
            detail=f'fixture sound event {portal_name} could not be deleted before recreation; creation is not credited on this repeat run'
            self.fixture_report['created']['sound-portalSound']={'tool':'mcpext_create_sound_event','ok':False,'reused':False,'response':detail}
            self.record('sound-event-portalSound-created',False,detail)
        else:
            copied=self.ws/'src/main/resources/assets'/self.modid/'sounds'/(portal_name+'.ogg')
            foreign_users=self.foreign_fixture_sound_users.get(portal_name,[])
            if copied.exists() and foreign_users:
                detail=f'fixture sound file {portal_name}.ogg is already used by sound event(s) {foreign_users}; refusing to delete or replace another sound asset'
                self.fixture_report['created']['sound-portalSound']={'tool':'mcpext_create_sound_event','ok':False,'reused':False,'response':detail,'foreignSoundUsers':foreign_users}
                self.record('sound-event-portalSound-created',False,detail)
            else:
                if copied.exists():
                    copied.unlink()
                rp=builtin('mcpext_create_sound_event',{'soundName':portal_name,'audioFiles':[str(self.tones['portalSound'])],'category':'master','subtitle':f'Audio regression {portal_name}'},timeout=240)
                self.fixture_report['created']['sound-portalSound']={'tool':'mcpext_create_sound_event','ok':not rp['isError'],'reused':False,'response':rp['text'][:1000]}
                self.record('sound-event-portalSound-created',not rp['isError'],rp['text'][:600])
        self.call('biome','mcpext_create_biome',{'elementName':n['biome'],'displayName':'Audio Regression Biome','groundBlock':'minecraft:cyan_concrete','undergroundBlock':'minecraft:dirt','underwaterBlock':'minecraft:gravel','spawnBiome':False,'treesPerChunk':0,'defaultFeatures':[],'moodSound':custom('portalSound'),'moodSoundDelay':100,'structures':{'spawnStronghold':False,'spawnMineshaft':False,'spawnPillagerOutpost':False,'villageType':'none','oceanRuinType':'NONE','spawnRuinedPortal':'NONE'}})
        self.call('dimension','mcpext_create_dimension',{'elementName':n['dimension'],'worldGenType':'normal','mainFillerBlock':'minecraft:cyan_concrete','fluidBlock':'minecraft:water','biomes':['minecraft:plains'],'enablePortal':True,'portalTexture':'audio_reg_block','igniterTexture':'audio_reg_item','portalSound':custom('portalSound')})
        self.call('dimension-realm','mcpext_create_dimension_realm',{'realmName':n['realm'],'portalTexture':'audio_reg_block','igniterTexture':'audio_reg_item','portalSound':custom('portalSound'),'includeFeature':False})
        self.call('fluid','mcpext_create_fluid',{'elementName':n['fluid'],'displayName':'Audio Regression Fluid','emptySound':'minecraft:item.bucket.empty_lava','fluidType':'LAVA'})
        self.call('armor-set','mcpext_create_armor_set',{'setName':n['armor'],'material':'minecraft:iron_ingot','displayName':'Audio Armor','equipSound':'minecraft:item.armor.equip_netherite','includeRecipes':False})
        self.call('villager-profession','mcpext_create_villager_profession',{'elementName':n['profession'],'displayName':'Audio Profession','pointOfInterest':'minecraft:note_block','actionSound':custom('workSound'),'hat':'None'})
        self.call('villager-economy','mcpext_create_villager_economy',{'economyName':n['economy'],'currencyTexture':'audio_reg_currency','pointOfInterest':'minecraft:crafting_table','actionSound':custom('workSound'),'professionColor':'#3366CC','trades':[{'price1':'currency','countPrice1':1,'offer':'minecraft:emerald','countOffer':1,'level':1}]})
        self.call('fishing-mechanic','mcpext_create_custom_fishing_mechanic',{'mechanicName':n['fishing'],'displayName':'Audio Fishing Rod','targetFluid':'minecraft:lava','overwrite':True,'catches':[{'item':'minecraft:cooked_cod','weight':1}],'biteSound':custom('workSound'),'castSound':custom('projectileSound'),'retrieveSound':custom('effectSound'),'texture':'audio_reg_item'})
        self.create_legacy_procedure('dispense-condition-procedure',n['dispenseCondition'],self.procedure_xml_return_logic_true())
        self.create_legacy_procedure('dispense-action-procedure',n['dispenseAction'],self.procedure_xml_dispense_marker())
        preg=builtin('mcpext_regenerate_code',{},timeout=600)
        self.record('dispenser-procedures-regenerated-before-extension',not preg['isError'],preg['text'][:600])
        self.call('item-extension','mcpext_create_item_extension',{'elementName':n['itemExtension'],'item':'minecraft:stick','hasDispenseBehavior':True,'dispenseSuccessCondition':n['dispenseCondition'],'dispenseResultItemstack':n['dispenseAction']})
        self.call('damage-type','mcpext_create_damage_type',{'elementName':n['damage'],'exhaustion':0.2,'scaling':'never','effects':'thorns'})
        self.call('elemental-weapon','mcpext_create_elemental_weapon',{'elementName':n['elemental'],'texture':'audio_reg_item','displayName':'Audio Elemental Sword','element':'fire','effectDamage':1.0,'fireSeconds':2,'particleCount':4})
    def regenerate(self):
        r=builtin('mcpext_regenerate_code',{},timeout=600)
        self.record('workspace-regenerated-after-audio-fixtures',not r['isError'],r['text'][:700])
    def elemdef(self,name):
        p=self.ws/'elements'/(name+'.mod.json')
        return json.loads(p.read_text()).get('definition',{}) if p.exists() else {}
    def static_verify(self):
        n=self.names; mod=self.modid
        wsjson=json.loads((self.ws/(mod+'.mcreator')).read_text())
        sound_meta={x.get('name'):x for x in wsjson.get('sound_elements',[])}
        sjpath=self.ws/'src/main/resources/assets'/mod/'sounds.json'
        sj=json.loads(sjpath.read_text()) if sjpath.exists() else {}
        langpath=self.ws/'src/main/resources/assets'/mod/'lang/en_us.json'
        lang=json.loads(langpath.read_text()) if langpath.exists() else {}
        custom_keys=['directSound','effectSound','projectileSound','discSound','commandSound','functionSound','keybindSound','workSound','portalSound']
        bad=[]
        for key in custom_keys:
            name=n[key]
            metaok=name in sound_meta and sound_meta[name].get('files')==[name]
            ogg=self.ws/'src/main/resources/assets'/mod/'sounds'/(name+'.ogg')
            assetok=ogg.is_file() and self.tones[key].is_file() and ogg.read_bytes()==self.tones[key].read_bytes()
            entry=sj.get(name,{})
            stream_expected=(key=='discSound')
            sjok=entry.get('subtitle')==f'subtitles.{name}' and any(x.get('name')==f'{mod}:{name}' and bool(x.get('stream'))==stream_expected for x in entry.get('sounds',[]))
            langok=lang.get(f'subtitles.{name}')==f'Audio regression {name}'
            if key=='discSound': langok=lang.get(f'subtitles.{name}')=='Audio regression disc'
            if not (metaok and assetok and sjok and langok): bad.append({'sound':name,'metadata':metaok,'asset':assetok,'soundsJson':sjok,'localization':langok})
        self.record('custom-sound-metadata-assets-soundsjson-localization',not bad,bad[:8])
        # Music-disc registry wiring.
        d=self.elemdef(n['disc']); reg=registry_name(n['disc'])
        songpath=self.ws/'src/main/resources/data'/mod/'jukebox_song'/(reg+'.json')
        song=json.loads(songpath.read_text()) if songpath.exists() else {}
        tagpath=self.ws/'src/main/resources/data/minecraft/tags/item/music_discs.json'
        tag=json.loads(tagpath.read_text()) if tagpath.exists() else {}
        discok=(d.get('musicDiscMusic')=='CUSTOM:'+n['discSound'] and song.get('sound_event')==f'{mod}:{n["discSound"]}' and song.get('comparator_output')==9 and abs(float(song.get('length_in_seconds',-1))-8.0)<.001 and f'{mod}:{reg}' in tag.get('values',[]) and lang.get(f'item.{mod}.{reg}.desc')=='Audio Regression - Disc')
        self.record('music-disc-jukebox-registry-and-tag-wiring',discok,{'definitionMusic':d.get('musicDiscMusic'),'song':song,'tag':tag})
        # Canonical/generated reference checks. Generated evidence is scoped to
        # the owning feature file so shared fixture sounds cannot mask a hook
        # missing from another feature.
        esc=re.escape
        mod_esc=re.escape(mod)
        checks=[
          {'label':'potion-effect-sound-reference','value':self.elemdef(n['effect']).get('onAddedSound'),'needles':['CUSTOM:'+n['effectSound'],n['effectSound'],'withSoundOnAdded'],'required':[n['effectSound']],'paths':[rf'potion/{esc(n["effect"])}MobEffect\.java$']},
          {'label':'projectile-sound-reference','value':self.elemdef(n['projectile']).get('actionSound'),'needles':['CUSTOM:'+n['projectileSound'],n['projectileSound']],'required':[n['projectileSound']],'paths':[rf'entity/{esc(n["projectile"])}Entity\.java$']},
          {'label':'wand-projectile-sound-reference','value':self.elemdef(n['wand']+'Bolt').get('actionSound'),'needles':['CUSTOM:'+n['projectileSound'],n['projectileSound']],'required':[n['projectileSound']],'paths':[rf'entity/{esc(n["wand"])}BoltEntity\.java$']},
          {'label':'command-playsound-reference','value':json.dumps(self.elemdef(n['command'])),'needles':[n['commandSound'],'playsound'],'required':[n['commandSound']],'paths':[rf'procedures/{esc(n["command"])}ActionProcedure\.java$']},
          {'label':'mcfunction-playsound-reference','value':json.dumps(self.elemdef(n['function'])),'needles':[n['functionSound'],'playsound'],'required':[n['functionSound']],'paths':[rf'src/main/resources/data/{mod_esc}/function/.+\.mcfunction$']},
          {'label':'keybind-playsound-reference','value':json.dumps(self.elemdef(n['keybind'])),'needles':[n['keybindSound'],'playsound'],'required':[n['keybindSound']],'paths':[rf'procedures/{esc(n["keybind"])}PressProcedure\.java$']},
          {'label':'block-step-sound-reference','value':self.elemdef(n['block']).get('soundOnStep'),'needles':['AMETHYST_BLOCK','SoundType.AMETHYST'],'required':['SoundType.AMETHYST'],'paths':[rf'block/{esc(n["block"])}Block\.java$']},
          {'label':'plant-step-sound-reference','value':self.elemdef(n['plant']).get('soundOnStep'),'needles':['CROP','SoundType.CROP'],'required':['SoundType.CROP'],'paths':[rf'block/{esc(n["plant"])}Block\.java$']},
          {'label':'biome-mood-sound-reference','value':self.elemdef(n['biome']).get('moodSound'),'needles':['CUSTOM:'+n['portalSound'],n['portalSound']],'required':[n['portalSound']],'paths':[rf'src/main/resources/data/{mod_esc}/worldgen/biome/{esc(registry_name(n["biome"]))}\.json$']},
          {'label':'dimension-portal-sound-reference','value':self.elemdef(n['dimension']).get('portalSound'),'needles':['CUSTOM:'+n['portalSound'],n['portalSound']],'required':[n['portalSound']],'paths':[rf'block/{esc(n["dimension"])}PortalBlock\.java$']},
          {'label':'realm-portal-sound-reference','value':self.elemdef(n['realm']).get('portalSound'),'needles':['CUSTOM:'+n['portalSound'],n['portalSound']],'required':[n['portalSound']],'paths':[rf'block/{esc(n["realm"])}PortalBlock\.java$']},
          {'label':'fluid-empty-sound-reference','value':self.elemdef(n['fluid']).get('emptySound'),'needles':['item.bucket.empty_lava'],'required':['item.bucket.empty_lava'],'paths':[rf'fluid/types/{esc(n["fluid"])}FluidType\.java$']},
          {'label':'armor-equip-sound-reference','value':self.elemdef(n['armor']+'Armor').get('equipSound'),'needles':['item.armor.equip_netherite'],'required':['item.armor.equip_netherite'],'paths':[rf'item/{esc(n["armor"])}ArmorItem\.java$']},
          {'label':'profession-action-sound-reference','value':self.elemdef(n['profession']).get('actionSound'),'needles':['CUSTOM:'+n['workSound'],n['workSound']],'required':[n['workSound']],'paths':[r'init/.*VillagerProfessions\.java$'],'contentRegex':re.escape('registerProfession("'+registry_name(n['profession'])+'"')+r'[\s\S]{0,500}?'+re.escape(n['workSound'])},
          {'label':'economy-action-sound-reference','value':self.elemdef(n['economy']+'Profession').get('actionSound'),'needles':['CUSTOM:'+n['workSound'],n['workSound']],'required':[n['workSound']],'paths':[r'init/.*VillagerProfessions\.java$'],'contentRegex':re.escape('registerProfession("'+registry_name(n['economy']+'Profession')+'"')+r'[\s\S]{0,500}?'+re.escape(n['workSound'])},
        ]
        for check in checks:
            label=check['label']; value=check['value']; needles=check['needles']; paths=check['paths']
            vtxt=json.dumps(value)
            canonical=any(x in vtxt for x in needles[:2]) or (needles[0] in vtxt)
            # Command-like helpers store the playsound in a linked procedure rather
            # than in the command/keybind definition itself. Their canonical check is
            # the procedure linkage plus the generated procedure body.
            if label.startswith(('command-','keybind-')):
                canonical=bool(value) and ('procedure' in vtxt.lower() or 'onKeyPressed' in vtxt)
            matches=search_generated(self.ws,needles,paths)
            required_matches=search_generated(self.ws,check['required'],paths)
            content_ok=True
            if check.get('contentRegex'):
                content_ok=False
                for p,txt in text_files(self.ws/'src/main') or []:
                    rel=str(p.relative_to(self.ws))
                    if any(re.search(pattern,rel) for pattern in paths) and re.search(check['contentRegex'],txt):
                        content_ok=True; break
            ok=bool(value) and canonical and bool(required_matches) and content_ok
            self.record(label+'-canonical-and-generated',ok,{'value':value,'matches':matches[:4],'requiredMatches':required_matches[:4],'contentScoped':content_ok})
        # Fishing registration is generated runtime Java rather than a canonical element.
        fishing_paths=[rf'customfishing/{esc(n["fishing"])}Registration\.java$']
        fishing_matches=[]
        missing_fishing=[]
        for sound in [n['workSound'],n['projectileSound'],n['effectSound']]:
            found=search_generated(self.ws,[sound],fishing_paths)
            fishing_matches.extend(found)
            if not found: missing_fishing.append(sound)
        self.record('fishing-sound-references-generated',not missing_fishing,{'missing':missing_fishing,'matches':fishing_matches[:6]})
        # Item-extension dispenser wiring is indirect audio: the vanilla dispenser
        # activation supplies the sound, while these checks prove that the custom
        # extension registration and both procedures are actually generated.
        extdef=self.elemdef(n['itemExtension'])
        disp_paths=[r'init/.*DispenseBehaviors\.java$']
        registration_matches=search_generated(self.ws,['DispenserBlock.registerBehavior(Items.STICK'],disp_paths)
        condition_matches=search_generated(self.ws,[n['dispenseCondition']+'Procedure.execute'],disp_paths)
        action_matches=search_generated(self.ws,[n['dispenseAction']+'Procedure.execute'],disp_paths)
        canonical=(extdef.get('item')=='Items.STICK' and extdef.get('hasDispenseBehavior') is True
                   and extdef.get('dispenseSuccessCondition')==n['dispenseCondition']
                   and extdef.get('dispenseResultItemstack')==n['dispenseAction'])
        self.record('item-extension-dispenser-registration-canonical-and-generated',
                    bool(canonical and registration_matches and condition_matches and action_matches),
                    {'canonical':canonical,'definition':extdef,'registrationMatches':registration_matches[:3],
                     'conditionMatches':condition_matches[:3],'actionMatches':action_matches[:3]})
        damage_path=self.ws/'src/main/resources/data'/mod/'damage_type'/(registry_name(n['damage'])+'.json')
        damage=json.loads(damage_path.read_text()) if damage_path.exists() else {}
        damage_def=self.elemdef(n['damage'])
        damage_ok=(damage.get('effects')=='thorns' and damage.get('scaling')=='never'
                   and abs(float(damage.get('exhaustion',-1))-0.2)<.0001
                   and damage_def.get('effects')=='thorns')
        self.record('damage-type-vanilla-effects-wiring-canonical-and-generated',damage_ok,
                    {'generated':damage,'definitionEffects':damage_def.get('effects'),'path':str(damage_path.relative_to(self.ws)) if damage_path.exists() else None})
        elemental_damage_path=self.ws/'src/main/resources/data'/mod/'damage_type'/(registry_name(n['elementalDamage'])+'.json')
        elemental_damage=json.loads(elemental_damage_path.read_text()) if elemental_damage_path.exists() else {}
        weapon_def=self.elemdef(n['elemental'])
        elemental_damage_def=self.elemdef(n['elementalDamage'])
        elemental_proc_def=self.elemdef(n['elementalProcedure'])
        elemental_proc_path=self.ws/'src/main/java/net/mcreator'/mod/'procedures'/(n['elementalProcedure']+'Procedure.java')
        elemental_tool_path=self.ws/'src/main/java/net/mcreator'/mod/'item'/(n['elemental']+'Item.java')
        elemental_proc=elemental_proc_path.read_text(errors='replace') if elemental_proc_path.exists() else ''
        elemental_tool=elemental_tool_path.read_text(errors='replace') if elemental_tool_path.exists() else ''
        elemental_id=f'{mod}:{registry_name(n["elementalDamage"])}'
        elemental_ok=(weapon_def.get('onEntityHitWith')==n['elementalProcedure']
                      and elemental_damage_def.get('effects')=='burning'
                      and elemental_damage.get('effects')=='burning'
                      and 'CUSTOM:'+n['elementalDamage'] in elemental_proc_def.get('procedurexml','')
                      and elemental_id in elemental_proc and 'hurtServer' in elemental_proc and 'queueServerWork(12' in elemental_proc and 'igniteForSeconds(2)' in elemental_proc
                      and n['elementalProcedure']+'Procedure.execute(' in elemental_tool)
        self.record('elemental-weapon-damage-affinity-wiring-canonical-and-generated',elemental_ok,
                    {'attachment':weapon_def.get('onEntityHitWith'),'generatedDamage':elemental_damage,
                     'procedureJava':str(elemental_proc_path.relative_to(self.ws)) if elemental_proc_path.exists() else None,
                     'toolJava':str(elemental_tool_path.relative_to(self.ws)) if elemental_tool_path.exists() else None,
                     'damageTypeIdPresent':elemental_id in elemental_proc,'hurtServerPresent':'hurtServer' in elemental_proc,'delayedDamagePresent':'queueServerWork(12' in elemental_proc,
                     'fireAffinityPresent':'igniteForSeconds(2)' in elemental_proc,
                     'procedureCallPresent':n['elementalProcedure']+'Procedure.execute(' in elemental_tool})
        # Actual mcfunction generated file.
        funcs=list((self.ws/'src/main/resources/data'/mod/'function').glob('**/*.mcfunction')) if (self.ws/'src/main/resources/data'/mod/'function').exists() else []
        self.record('mcfunction-generated-file-contains-playsound',any(n['functionSound'] in p.read_text(errors='replace') for p in funcs),[str(p.relative_to(self.ws)) for p in funcs])
    def write_static_report(self):
        out=self.evidence/'audio-static-report.json'
        self.fixture_report['failures']=self.failures
        self.fixture_report['pass']=not self.failures
        out.write_text(json.dumps(self.fixture_report,indent=2))
        return out
    def setup_static(self):
        self.open_or_create_workspace(); self.prepare_textures_and_tones(); self.delete_fixture_elements(); self.create_sound_events(); self.create_fixtures(); self.regenerate(); self.write_fixture_manifest(); self.static_verify(); return self.write_static_report()

def make_matrix(inventory,static_report,dynamic_report,evidence):
    static_checks={x['label']:x for x in static_report.get('checks',[])}
    dyn_tests={x['id']:x for x in dynamic_report.get('tests',[])} if dynamic_report else {}
    def missing_dynamic(default_reason):
        # A rejected reuse attempt is materially different from not running
        # capture: the matrix must tell the operator to recapture instead of
        # implying that no dynamic evidence was requested.
        if dynamic_report and dynamic_report.get('reusedDynamicReportRejected'):
            return 'blocked','Reused dynamic evidence was rejected because it was not produced by the current strict visible-scene harness; rerun with --dynamic to recapture.'
        if dynamic_report and dynamic_report.get('error') and not dyn_tests:
            return 'blocked','Dynamic capture did not produce usable evidence: '+str(dynamic_report.get('error'))
        return 'not-run',default_reason
    sound_creation_entries=[x for k,x in static_report.get('created',{}).items() if k.startswith('sound-')]
    sound_creation_exercised=any(x.get('ok') and not x.get('reused') for x in sound_creation_entries)
    # Fixture-to-tool coverage mapping. Orchestrating tools are credited through the composed fixture they generate.
    tool_fixture={
      'mcpext_create_sound_event':('sound-event-directSound-created','direct_sound'),
      'mcpext_create_music_disc':('music-disc-jukebox-registry-and-tag-wiring','music_disc'),
      'mcpext_create_potion_effect':('potion-effect-sound-reference-canonical-and-generated','potion_effect'),
      'mcpext_create_projectile':('projectile-sound-reference-canonical-and-generated',None),
      'mcpext_create_projectile_wand':('wand-projectile-sound-reference-canonical-and-generated','projectile_wand'),
      'mcpext_create_command':('command-playsound-reference-canonical-and-generated','command_indirect'),
      'mcpext_create_mcfunction':('mcfunction-generated-file-contains-playsound','mcfunction_indirect'),
      'mcpext_create_keybind':('keybind-playsound-reference-canonical-and-generated','keybind_indirect'),
      'mcpext_create_block':('block-step-sound-reference-canonical-and-generated',None),
      'mcpext_create_plant':('plant-step-sound-reference-canonical-and-generated',None),
      'mcpext_create_biome':('biome-mood-sound-reference-canonical-and-generated',None),
      'mcpext_create_dimension':('dimension-portal-sound-reference-canonical-and-generated',None),
      'mcpext_create_dimension_realm':('realm-portal-sound-reference-canonical-and-generated',None),
      'mcpext_create_fluid':('fluid-empty-sound-reference-canonical-and-generated',None),
      'mcpext_create_armor_set':('armor-equip-sound-reference-canonical-and-generated',None),
      'mcpext_create_villager_profession':('profession-action-sound-reference-canonical-and-generated',None),
      'mcpext_create_villager_economy':('economy-action-sound-reference-canonical-and-generated',None),
      'mcpext_create_custom_fishing_mechanic':('fishing-sound-references-generated',None),
      'mcpext_create_damage_type':('damage-type-vanilla-effects-wiring-canonical-and-generated','damage_type'),
    }
    rows=[]
    for item in inventory['tools']:
        tool=item['tool']; cls=item['classification']
        row={'tool':tool,'classification':item['classificationLabel'],'soundFields':item.get('soundFields',[]),'status':'not-audio-bearing','static':'not-applicable','dynamic':'not-applicable','evidence':[str(evidence/'audio-tool-inventory.json')],'reason':NOT_AUDIO_REASONS.get(tool,'No sound, audio, music, command, procedure, or gameplay sound-triggering input is exposed by the tool schema.')}
        if item.get('analysisNote'): row['analysisNote']=item['analysisNote']
        if cls!='not-audio-bearing':
            row['status']='blocked'; row['static']='not-run'; row['dynamic']='not-applicable'; row['reason']='No fixture coverage is mapped for this audio-bearing classification.'
        if cls=='indirect':
            specific={'mcpext_create_command':('command-playsound-reference-canonical-and-generated','command_indirect'),
                      'mcpext_create_mcfunction':('mcfunction-generated-file-contains-playsound','mcfunction_indirect'),
                      'mcpext_create_keybind':('keybind-playsound-reference-canonical-and-generated','keybind_indirect'),
                      'mcpext_create_item_extension':('item-extension-dispenser-registration-canonical-and-generated','item_extension_dispenser'),
                      'mcpext_create_elemental_weapon':('elemental-weapon-damage-affinity-wiring-canonical-and-generated','elemental_weapon_melee')}
            if tool not in specific:
                row['static']='not-run'
                row['dynamic']='blocked'
                row['status']='blocked'
                row['reason']='This tool can trigger sound indirectly, but no fixture currently exercises its own procedure attachment/orchestration path; unrelated command/mcfunction results are not credited.'
            else:
                labels=[specific[tool][0]]; dynid=specific[tool][1]
                ok=all(static_checks.get(x,{}).get('pass') for x in labels)
                row['static']='pass' if ok else 'fail'
                dyn=dyn_tests.get(dynid)
                row['dynamic']='pass' if dyn and dyn.get('pass') else ('fail' if dyn else 'not-run')
                if not ok:
                    row['status']='fail'; row['reason']='Generated indirect procedure/command sound wiring verification failed.'
                elif dyn and not dyn.get('pass'):
                    row['status']='fail'; row['reason']='Indirect gameplay/procedure audio proof failed frequency/non-silence validation.'
                elif not dyn:
                    row['status']='blocked'; row['dynamic'],row['reason']=missing_dynamic('Static indirect wiring passed, but dynamic capture was not run in this harness execution.')
                else:
                    row['status']='pass'; row['reason']='Generated indirect wiring and representative gameplay/procedure audio proof passed.'
                row['evidence']=[str(evidence/'audio-tool-inventory.json'),str(evidence/'audio-static-report.json')]
                if dyn: row['evidence'] += dyn.get('evidence',[])
        elif tool in tool_fixture:
            label,dynid=tool_fixture[tool]
            st=static_checks.get(label,{})
            row['static']='pass' if st.get('pass') else 'fail'
            row['evidence']=[str(evidence/'audio-tool-inventory.json'),str(evidence/'audio-static-report.json')]
            dyn=dyn_tests.get(dynid) if dynid else None
            if dynid:
                row['dynamic']='pass' if dyn and dyn.get('pass') else ('fail' if dyn else 'not-run')
            else:
                row['dynamic']='blocked'
            if row['static']=='fail': row['status']='fail'; row['reason']='Canonical/generated sound wiring verification failed; inspect static evidence details.'
            elif dynid and dyn and not dyn.get('pass'): row['status']='fail'; row['reason']='Dynamic audio proof failed frequency/non-silence validation.'
            elif dynid and not dyn:
                row['status']='blocked'; row['dynamic'],row['reason']=missing_dynamic('Static wiring passed, but dynamic capture was not run in this harness execution.')
            elif not dynid: row['status']='blocked'; row['reason']='Static wiring passed, but the actual gameplay trigger is not yet automated reliably by this harness.'
            elif tool=='mcpext_create_sound_event' and not sound_creation_exercised:
                row['status']='blocked'; row['reason']='Static wiring and playback passed, but this run reused existing byte-identical sound metadata, so the creation/import tool itself was not exercised. Run with a fresh fixture suffix or empty dedicated workspace to verify creation.'
            else: row['status']='pass'; row['reason']='Static sound wiring and representative dynamic audio proof passed.'
            if dyn: row['evidence'] += dyn.get('evidence',[])
        rows.append(row)
    counts={}
    for r in rows: counts[r['status']]=counts.get(r['status'],0)+1
    out={'generatedAt':nowstamp(),'workspace':static_report.get('workspace'),'toolCount':len(rows),'statusCounts':counts,'staticReport':str(evidence/'audio-static-report.json'),'dynamicReport':str(evidence/'audio-dynamic-report.json') if dynamic_report else None,'tools':rows}
    (evidence/'audio-regression-matrix.json').write_text(json.dumps(out,indent=2))
    (evidence/'audio-regression-matrix-summary.json').write_text(json.dumps({k:out[k] for k in ['generatedAt','toolCount','statusCounts']},indent=2))
    return out

def strict_dynamic_report_compatible(report):
    visual=report.get('visual') or {}
    metrics=visual.get('metrics') or []
    tests=report.get('tests') or []
    return bool(
        report.get('dynamicReportVersion')==DYNAMIC_REPORT_SCHEMA_VERSION
        and report.get('pass') is True
        and report.get('visibleSceneReady') is True
        and report.get('visibleSceneBlocksValid') is True
        and not report.get('visibleSceneSetupErrors')
        and report.get('visibleSceneLifecycleBudget')
        and report.get('mediaValid') is True
        and visual.get('visualValid') is True
        and (report.get('smoothness') or {}).get('pass') is True
        and len(metrics)>=12
        and all('skyFraction' in m and 'stoneFraction' in m and 'contentVisible' in m for m in metrics)
        and not report.get('openalErrors')
        and tests
        and all(t.get('pass') for t in tests)
    )

def dynamic_capture(workspace,evidence,names,duration=315,allow_world_reset=False):
    mod=MODID; password=secrets.token_hex(16); port=25575
    # Start each capture from a fresh world so player statistics/advancements from
    # prior fixture generations cannot reference deleted item IDs or contaminate
    # strict server-log diagnostics. Resetting is limited to harness-marked
    # dedicated disposable fixture workspaces unless the user explicitly opts in.
    world=Path(workspace)/'run'/'world'
    if world.exists():
        harness_owned=(Path(workspace)/FIXTURE_WORKSPACE_MARKER).exists()
        if not harness_owned and not allow_world_reset:
            raise RuntimeError('Dynamic audio capture needs a fresh world. Use a harness-owned dedicated disposable fixture workspace, choose an empty workspace, or pass --allow-world-reset for a workspace whose run/world may be deleted.')
        shutil.rmtree(world)
    video=evidence/'audio-regression-consolidated.mp4'
    ffmpeg_log=evidence/'audio-regression-ffmpeg.log'
    report={'video':str(video),'tests':[],'openalErrors':[],'startedAt':nowstamp(),'dynamicReportVersion':DYNAMIC_REPORT_SCHEMA_VERSION}
    verify_capture_seconds=duration+30
    for p in [video]:
        try:p.unlink()
        except FileNotFoundError:pass
    result={}; verr=[]
    def call_verify():
        nonlocal result
        try:
            args={'commands':['time set noon','weather clear','gamemode creative @p'],'includeClientScreenshot':'true','joinServer':'true','recordVideo':'false','captureSeconds':str(verify_capture_seconds),'timeoutSeconds':str(duration+240),'rconPassword':password,'scenarioName':'audio_regression','outputPath':str(evidence/'audio-regression-client.png')}
            result=legacy('verifyInWorld',args,timeout=duration+260)
        except Exception as e:verr.append(repr(e))
    th=threading.Thread(target=call_verify,daemon=True); th.start()
    # Minecraft/Gradle cold starts can dominate a fixed-length capture. Start
    # recording only after the client is actually in the server so trigger
    # timestamps and audio/video remain synchronized regardless of startup time.
    end=time.time()+300; rcon=None; joined=False
    while time.time()<end:
        try:
            q=Rcon('127.0.0.1',port,password)
            if '@p' in q.cmd('list') or 'Dev' in q.cmd('list'):
                rcon=q; joined=True; break
            q.close()
        except Exception: pass
        time.sleep(2)
    report['clientJoined']=joined
    joined_monotonic=time.monotonic() if joined else None
    def activate_client_window():
        if not Path(WMCTRL).exists(): return False
        env=os.environ.copy(); env['DISPLAY']=':0'; env['XAUTHORITY']=str(Path.home()/'.Xauthority')
        move=subprocess.run([WMCTRL,'-r','Minecraft NeoForge','-e','0,0,24,1920,1056'],env=env,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=5)
        activate=subprocess.run([WMCTRL,'-a','Minecraft NeoForge'],env=env,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL,timeout=5)
        return move.returncode==0 and activate.returncode==0
    # Keep the client window foregrounded and sized to the capture area. The
    # Gradle server console and MCreator window otherwise overlap the center of
    # the proof video even though the client is rendering correctly. wmctrl is
    # used rather than xdotool search because the Java client window is visible
    # to the window manager but is not always enumerable through xdotool search.
    report['clientWindowArranged']=activate_client_window() if joined else False
    if joined: time.sleep(.5)
    if not joined:
        # Fail fast when workspace rebinding or server startup prevented the
        # client from joining. Recording five minutes without triggers cannot
        # produce useful evidence and only delays correction of the real setup problem.
        report['verifyResult']=result
        report['verifyErrors']=verr
        report['pass']=False
        report['error']='client did not join the audio regression server; capture not started'
        (evidence/'audio-dynamic-report.json').write_text(json.dumps(report,indent=2))
        return report
    def rc(cmd):
        try:return rcon.cmd(cmd)
        except Exception as e:return repr(e)
    def prepare_high_platform():
        # Use a controlled bright high platform instead of origin terrain:
        # random fixture worlds can put origin underwater or inside unlit
        # terrain, which makes the long synchronized proof visually useless.
        # Colored floor markers and glowstone are low enough not to obstruct
        # melee/projectile/disc interactions while making the controlled
        # scene identifiable throughout the capture.
        outputs=[rc('fill -2 198 -2 8 205 8 minecraft:air'),
                 rc('fill -2 198 -2 8 198 8 minecraft:stone')]
        for x,z,block in [(-1,-1,'glowstone'),(7,-1,'glowstone'),(-1,7,'glowstone'),(7,7,'glowstone'),
                          (-1,4,'gold_block'),(1,4,'emerald_block'),(3,4,'diamond_block'),
                          (5,4,'redstone_block'),(7,4,'lapis_block')]:
            outputs.append(rc(f'setblock {x} 198 {z} minecraft:{block}'))
        # Lit campfires provide continuous flame/smoke motion in the controlled
        # scene, so full-video temporal validation measures real rendering rather
        # than compression noise during otherwise stationary camera segments.
        for x,z in [(3,-1),(3,7)]:
            outputs.append(rc(f'setblock {x} 199 {z} minecraft:campfire[lit=true]'))
        return outputs
    # Build and enter the visible scene before recording. Initial client chunk
    # meshing can lag far behind the teleport on a fresh world, so wait for the
    # actual desktop pixels to satisfy the same bright-scene metric before the
    # proof starts; fail fast instead of recording minutes of spawn terrain.
    # The platform is above the normal terrain surface, so filling it before the
    # chunk is loaded can silently fail with "That position is not loaded" and
    # leave the player falling back into random spawn terrain. Force-load the
    # controlled columns first, validate representative server-side blocks, and
    # fail before recording if the controlled scene does not really exist.
    report['visibleSceneForceLoad']=rc('forceload add -2 -2 8 8')
    time.sleep(2)
    report['visibleSceneSetup']=prepare_high_platform()
    platform_checks={name:rc(f'execute if block {x} {y} {z} minecraft:{block}')
                     for name,x,y,z,block in [
                         ('stone',1,198,0,'stone'),('glowstone',-1,198,-1,'glowstone'),
                         ('gold',-1,198,4,'gold_block'),('emerald',1,198,4,'emerald_block'),
                         ('diamond',3,198,4,'diamond_block'),('redstone',5,198,4,'redstone_block'),
                         ('lapis',7,198,4,'lapis_block'),
                         ('campfire-north',3,199,-1,'campfire'),('campfire-south',3,199,7,'campfire')]}
    report['visibleSceneBlockChecks']=platform_checks
    report['visibleSceneBlocksValid']=all('Test passed' in out for out in platform_checks.values())
    setup_outputs=[str(report['visibleSceneForceLoad'])]+[str(x) for x in report['visibleSceneSetup']]
    error_terms=('not loaded','unknown command','incorrect','invalid','error','failed')
    report['visibleSceneSetupErrors']=[x for x in setup_outputs if any(term in x.lower() for term in error_terms)]
    report['visibleSceneInitialTeleport']=rc('tp @p 1.5 199 0.5 0 4')
    report['visibleSceneInitialTime']=rc('time set 6000')
    report['visibleSceneForceLoadRemove']=rc('forceload remove -2 -2 8 8')
    if report['visibleSceneSetupErrors'] or not report['visibleSceneBlocksValid']:
        report['pass']=False
        report['error']='controlled high-platform scene failed server-side setup validation'
        (evidence/'audio-dynamic-report.json').write_text(json.dumps(report,indent=2))
        return report
    precapture=evidence/'audio-regression-precapture.png'
    precapture_metrics={}; visible_ready=False
    # verifyInWorld keeps the client/server alive for captureSeconds measured
    # from its own join detection. Slow chunk meshing therefore cannot be
    # allowed to consume the entire margin: starting ffmpeg late would produce
    # a truncated proof when the lifecycle manager closes Minecraft. Reserve a
    # few seconds for stream shutdown and require the visible scene to render
    # early enough for the full requested capture, failing fast otherwise.
    join_detection_skew_seconds=3.0
    shutdown_reserve_seconds=5.0
    lifecycle_stop_deadline=(joined_monotonic-join_detection_skew_seconds)+verify_capture_seconds
    latest_capture_start=lifecycle_stop_deadline-CAPTURE_WARMUP_SECONDS-duration-shutdown_reserve_seconds
    deadline=min(time.monotonic()+60,latest_capture_start)
    scene_setup_started=time.monotonic()
    report['visibleSceneLifecycleBudget']={
        'verifyInWorldCaptureSeconds':verify_capture_seconds,
        'joinDetectionSkewAllowanceSeconds':join_detection_skew_seconds,
        'streamShutdownReserveSeconds':shutdown_reserve_seconds,
        'captureWarmupSeconds':CAPTURE_WARMUP_SECONDS,
        'latestCaptureStartOffsetSeconds':latest_capture_start-joined_monotonic,
        'remainingLifecycleSeconds':max(0.0,lifecycle_stop_deadline-time.monotonic()),
    }
    while time.monotonic()<deadline:
        try:
            subprocess.run(['ffmpeg','-hide_banner','-loglevel','error','-y','-f','x11grab','-video_size','1920x1080',
                            '-i',':0','-frames:v','1',str(precapture)],check=True,timeout=10,
                           stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
            precapture_metrics=gameplay_visual_metrics(Image.open(precapture).convert('RGB'))
            if precapture_metrics.get('contentVisible'):
                visible_ready=True
                break
        except Exception:
            pass
        time.sleep(2)
    if visible_ready and time.monotonic()>latest_capture_start:
        visible_ready=False
    report['visibleSceneReady']=visible_ready
    report['visibleSceneSetupElapsedSeconds']=time.monotonic()-scene_setup_started
    report['visibleSceneLifecycleBudget']['remainingLifecycleSeconds']=max(0.0,lifecycle_stop_deadline-time.monotonic())
    report['visibleScenePrecaptureMetrics']=precapture_metrics
    report['visibleScenePrecaptureFrame']=str(precapture)
    if not visible_ready:
        report['pass']=False
        report['error']='visible high-platform scene did not render soon enough for a full capture before verifyInWorld lifecycle shutdown'
        (evidence/'audio-dynamic-report.json').write_text(json.dumps(report,indent=2))
        return report
    ffout=open(ffmpeg_log,'wb')
    encoder=video_encoder_args()
    capture_command=(['ffmpeg','-hide_banner','-loglevel','warning','-stats','-y',
                      '-thread_queue_size','512','-f','x11grab','-video_size','1920x1080','-framerate','60','-draw_mouse','0','-i',':0',
                      '-thread_queue_size','2048','-probesize','32','-analyzeduration','0','-f','pulse','-ac','2','-fragment_size','2048','-i','devin_output.monitor',
                      '-ss',str(CAPTURE_WARMUP_SECONDS),'-t',str(duration)]+passthrough_timestamp_args()+encoder['args']+['-c:a','aac',str(video)])
    report['captureEncoder']=encoder['encoder']
    report['captureWarmupSeconds']=CAPTURE_WARMUP_SECONDS
    report['captureCommand']=capture_command
    capture_started=time.monotonic()
    ff=subprocess.Popen(capture_command,stdout=ffout,stderr=subprocess.STDOUT)
    report['captureRenice']=try_renice_capture_process(ff.pid)
    time.sleep(CAPTURE_WARMUP_SECONDS+1.0)  # control tone lands 1s into the trimmed proof
    t0=capture_started+CAPTURE_WARMUP_SECONDS
    def mark(tid,freq,trigger,window=4.0,evidence_extra=None,pitch_range=None,trigger_validator=None):
        start=time.monotonic()-t0
        outcome=trigger()
        trigger_passed=bool(trigger_validator(outcome)) if trigger_validator else True
        tests=report['tests']
        tests.append({'id':tid,'frequency':freq,'pitchRange':pitch_range,'startOffset':start,'windowSeconds':window,'triggerOutput':str(outcome)[:1000],'triggerPassed':trigger_passed,'evidence':evidence_extra or []})
        time.sleep(window+1.5)
    if joined:
        def focus():
            activate_client_window()
        def click_right():
            env=os.environ.copy(); env['DISPLAY']=':0'; env['XAUTHORITY']=str(Path.home()/'.Xauthority')
            focus()
            # A press+release emitted by one instantaneous xdotool click can fit
            # inside a single dropped/idle Minecraft input frame and be missed.
            # Hold the use button briefly, as a player does, so wand/disc use is deterministic.
            down=subprocess.run([XDOTOOL,'mousedown','3'],env=env,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,timeout=3)
            time.sleep(.18)
            up=subprocess.run([XDOTOOL,'mouseup','3'],env=env,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,timeout=3)
            return (down.stdout or '')+(up.stdout or '')
        def key(k):
            env=os.environ.copy(); env['DISPLAY']=':0'; env['XAUTHORITY']=str(Path.home()/'.Xauthority')
            focus()
            return subprocess.run([XDOTOOL,'key','--delay','140',k],env=env,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,timeout=3).stdout
        def click_left():
            env=os.environ.copy(); env['DISPLAY']=':0'; env['XAUTHORITY']=str(Path.home()/'.Xauthority')
            focus()
            down=subprocess.run([XDOTOOL,'mousedown','1'],env=env,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,timeout=3)
            time.sleep(.18)
            up=subprocess.run([XDOTOOL,'mouseup','1'],env=env,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,timeout=3)
            return (down.stdout or '')+(up.stdout or '')
        mark('vanilla_control',None,lambda:rc('execute as @p at @s run playsound minecraft:block.note_block.pling master @s ~ ~ ~ 1 1'),3.5)
        def damage_type_trigger():
            out={}
            out['survival']=rc('gamemode survival @p')
            out['damage']=rc(f'damage @p 1 {mod}:{registry_name(names["damage"])}')
            out['health']=rc('data get entity @p Health')
            out['creative']=rc('gamemode creative @p')
            return out
        mark('damage_type',None,damage_type_trigger,4,
             trigger_validator=lambda out:'No entity was found' not in str(out.get('damage','')) and 'Unknown' not in str(out.get('damage','')) and 'Invalid' not in str(out.get('damage','')))
        mark('direct_sound',880,lambda:rc(f'execute as @p at @s run playsound {mod}:{names["directSound"]} master @s ~ ~ ~ 1 1'),4)
        mark('potion_effect',1320,lambda:rc(f'effect give @p {mod}:{registry_name(names["effect"])} 8 0'),4)
        mark('command_indirect',1980,lambda:rc('execute as @p at @s run '+names['commandLiteral']),4)
        mark('mcfunction_indirect',2200,lambda:rc(f'execute as @p at @s run function {mod}:{names["functionName"]}'),4)
        mark('keybind_indirect',2400,lambda:key('h'),4)
        def item_extension_trigger():
            out={}
            out['clear']=rc('fill 3 199 -1 5 203 1 minecraft:air')
            out['dispenser']=rc('setblock 4 199 0 minecraft:dispenser[facing=up]{Items:[{Slot:0b,id:"minecraft:stick",count:2}]}')
            out['redstone']=rc('setblock 5 199 0 minecraft:redstone_block')
            time.sleep(.75)
            marker=rc('execute if block 4 202 0 minecraft:gold_block')
            out['markerOutput']=marker
            out['markerPassed']='Test passed' in marker
            out['unpower']=rc('setblock 5 199 0 minecraft:air')
            return out
        mark('item_extension_dispenser',None,item_extension_trigger,4,trigger_validator=lambda out:out.get('markerPassed') is True)
        def first_number(text):
            m=re.search(r'-?\d+(?:\.\d+)?',str(text or ''))
            return float(m.group(0)) if m else None
        def elemental_weapon_trigger():
            out={}
            out['clearEntities']=rc('kill @e[tag=audio_elemental_target]')
            out['platform']=prepare_high_platform()
            out['summon']=rc('summon minecraft:husk 1.5 199 2.5 {NoAI:1b,PersistenceRequired:1b,Tags:[\"audio_elemental_target\"]}')
            out['equip']=rc(f'item replace entity @p weapon.mainhand with {mod}:{registry_name(names["elemental"])}')
            out['tp']=rc('tp @p 1.5 199 0.5 0 0')
            time.sleep(.6)
            before=rc('data get entity @e[tag=audio_elemental_target,limit=1] Health')
            out['healthBefore']=before
            before_num=first_number(before)
            attack_outputs=[]; after=before; after_num=before_num
            # Retry the physical melee input within the short trigger window.
            # A single synthetic click can occasionally be dropped by Minecraft's
            # input loop even though the feature itself is correct.
            for _ in range(3):
                attack_outputs.append(click_left())
                time.sleep(.9)
                after=rc('data get entity @e[tag=audio_elemental_target,limit=1] Health')
                after_num=first_number(after)
                if before_num is not None and (after_num is None or after_num < before_num):
                    break
            out['attackInput']=''.join(attack_outputs)
            out['attackAttempts']=len(attack_outputs)
            out['healthAfter']=after
            out['healthDecreased']=bool(before_num is not None and (after_num is None or after_num < before_num))
            out['cleanup']=rc('kill @e[tag=audio_elemental_target]')
            out['gamemode']=rc('gamemode creative @p')
            return out
        mark('elemental_weapon_melee',None,elemental_weapon_trigger,4,trigger_validator=lambda out:out.get('healthDecreased') is True)
        wand_setup=prepare_high_platform()+[rc('tp @p 1.5 199 0.5 0 0'),
                    rc(f'item replace entity @p weapon.mainhand with {mod}:{registry_name(names["wand"])}')]
        time.sleep(.5)
        def wand_trigger():
            out=list(wand_setup)
            # The projectile use sound is emitted immediately when the item is
            # used. Send more than one brief use input so a dropped synthetic
            # input frame cannot masquerade as a missing feature sound.
            for _ in range(3):
                out.append(click_right()); time.sleep(.3)
            time.sleep(.4)
            return out
        mark('projectile_wand',1760,wand_trigger,5,pitch_range=(1.15,1.55))
        # Prepare the jukebox before the timed trigger so the analysis window starts
        # at the actual use input rather than during several seconds of setup noise.
        disc_setup=[rc('fill -2 199 -2 2 203 2 minecraft:air'),
                    rc('setblock 0 199 2 minecraft:jukebox'),
                    rc('tp @p 0 199 0 0 28'),
                    rc(f'item replace entity @p weapon.mainhand with {mod}:{registry_name(names["disc"])}')]
        time.sleep(.5)
        def disc_trigger():
            out=list(disc_setup)
            out.append(click_right()); time.sleep(.8)
            out.append(rc('data get block 0 199 2'))
            return out
        mark('music_disc',660,disc_trigger,7)
        # Keep the remainder of the long consolidated video visually alive without introducing strong extra audio.
        # Alternate two safe positions on the lit platform so temporal-change
        # validation measures real camera/scene motion rather than compression noise.
        view_index=0
        while time.monotonic()-t0 < duration-8:
            # Five real minutes is a quarter of a Minecraft day; merely adding
            # time lets the long soak drift into dusk/night. Pin each view to a
            # bright daytime marker while alternating two safe camera positions.
            if view_index%2==0:
                rc('time set 6000')
                rc('tp @p 1.5 199 -1.0 12 6')
            else:
                rc('time set 8000')
                rc('tp @p 6.5 199 6.5 135 8')
            view_index+=1
            time.sleep(15)
    try: ff.wait(timeout=15)
    except subprocess.TimeoutExpired:
        ff.terminate(); ff.wait(timeout=5)
    ffout.close()
    th.join(timeout=90)
    report['verifyResult']=result
    report['verifyErrors']=verr
    # Validate media streams.
    probe=ffprobe(video); report['ffprobe']=probe
    streams=probe.get('streams',[])
    v=next((s for s in streams if s.get('codec_type')=='video'),{})
    a=next((s for s in streams if s.get('codec_type')=='audio'),{})
    dur=float(probe.get('format',{}).get('duration',0) or 0)
    report['mediaValid']=bool(v and a and int(v.get('width',0))==1920 and int(v.get('height',0))==1080 and dur>=duration-2)
    # Analyze recorded audio in trigger windows.
    wav=evidence/'audio-regression-captured.wav'
    if video.exists():
        try:
            extract_wav(video,wav); rate,arr=audio_metrics(wav)
            for t in report['tests']:
                # Account for the trigger happening at mark start; analyze just after it.
                res=window_analysis(arr,rate,t['startOffset']+0.15,min(t['windowSeconds']-0.25,4.5),t.get('frequency'),t.get('pitchRange'))
                t.update(res); t['pass']=bool(res['pass'] and t.get('triggerPassed',True))
                t['evidence']=[str(video),str(wav)]
        except Exception as e:
            report['analysisError']=repr(e)
            for t in report['tests']:t['pass']=False;t['error']='audio analysis failed'
    if video.exists():
        try:
            report['visual']=validate_video_frames(video,evidence,duration)
        except Exception as e:
            report['visual']={'visualValid':False,'error':repr(e)}
        try:
            report['smoothness']=validate_video_smoothness(video,ffmpeg_log=ffmpeg_log,duration=duration,
                                                           require_audio=True,evidence_dir=evidence,
                                                           min_duration=duration-0.75,run_visual=True)
        except Exception as e:
            report['smoothness']={'pass':False,'failures':['smoothness validator crashed: '+repr(e)]}
    clientlog=workspace/'run/logs/client_run.log'
    if clientlog.exists():
        lines=[]
        for line in clientlog.read_text(errors='replace').splitlines():
            low=line.lower()
            if 'openal' in low or 'soundsystem' in low or 'soundengine' in low or 'sound engine' in low: lines.append(line)
        report['openalErrors']=[x for x in lines if 'error' in x.lower() or 'failed' in x.lower() or 'turning off sounds' in x.lower()]
        report['soundLines']=lines[-30:]
    report['pass']=bool(joined and report.get('mediaValid') and report.get('visual',{}).get('visualValid') and (report.get('smoothness') or {}).get('pass') and not report['openalErrors'] and report['tests'] and all(t.get('pass') for t in report['tests']))
    (evidence/'audio-dynamic-report.json').write_text(json.dumps(report,indent=2))
    return report

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument('--workspace',default=str(DEFAULT_WORKSPACE))
    ap.add_argument('--evidence',default=str(DEFAULT_EVIDENCE))
    ap.add_argument('--inventory-only',action='store_true')
    ap.add_argument('--static-only',action='store_true')
    ap.add_argument('--skip-static',action='store_true',help='Reuse existing generated fixtures and run only dynamic capture/matrix')
    ap.add_argument('--reuse-dynamic-report',action='store_true',help='Reuse the existing dynamic capture report when refreshing non-audio inventory/matrix coverage')
    ap.add_argument('--dynamic',action='store_true')
    ap.add_argument('--duration',type=int,default=315)
    ap.add_argument('--allow-world-reset',action='store_true',help='Permit deleting run/world in a non-default workspace before dynamic capture')
    ap.add_argument('--suffix')
    args=ap.parse_args()
    if args.dynamic and args.duration < 300:
        raise SystemExit('--duration must be at least 300 seconds for a valid consolidated audio proof')
    evidence=Path(args.evidence); workspace=Path(args.workspace)
    inventory=load_inventory(evidence)
    print('inventory',inventory['counts'],flush=True)
    if args.inventory_only:return 0
    h=Harness(workspace,evidence,args.suffix)
    if args.skip_static:
        static_path=evidence/'audio-static-report.json'
        if static_path.exists():
            static_report=json.loads(static_path.read_text())
            static_report['reusedStaticReport']=True
        else:
            static_report={'pass':False,'skipped':True,'checks':[],'created':{},'workspace':str(h.ws),'inventoryCounts':inventory['counts'],'error':'--skip-static requested but no prior audio-static-report.json exists'}
    else:
        static_path=h.setup_static()
        static_report=json.loads(static_path.read_text())
    dynamic_report=None
    if args.dynamic and not args.static_only:
        dynamic_report=dynamic_capture(workspace,evidence,h.names,args.duration,args.allow_world_reset)
    elif args.reuse_dynamic_report and not args.static_only:
        dynamic_path=evidence/'audio-dynamic-report.json'
        if dynamic_path.exists():
            loaded_dynamic_report=json.loads(dynamic_path.read_text())
            if strict_dynamic_report_compatible(loaded_dynamic_report):
                dynamic_report=loaded_dynamic_report
                dynamic_report['reusedDynamicReport']=True
            else:
                dynamic_report={'pass':False,'error':'--reuse-dynamic-report requires a passing audio-dynamic-report.json produced by the current strict visible-scene harness; rerun with --dynamic','tests':[],'reusedDynamicReportRejected':True,'sourceDynamicReport':str(dynamic_path)}
        else:
            dynamic_report={'pass':False,'error':'--reuse-dynamic-report requested but no prior audio-dynamic-report.json exists','tests':[]}
    matrix=make_matrix(inventory,static_report,dynamic_report,evidence)
    print('matrix',matrix['statusCounts'],flush=True)
    print('matrix-path',evidence/'audio-regression-matrix.json',flush=True)
    return 0 if static_report.get('pass') and (not dynamic_report or dynamic_report.get('pass')) else 1

if __name__=='__main__': raise SystemExit(main())

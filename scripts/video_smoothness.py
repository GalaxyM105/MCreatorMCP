#!/usr/bin/env python3
"""Deterministic realtime-capture smoothness validation for MCP video proofs."""
import argparse, gzip, json, math, re, subprocess, time
from pathlib import Path

import numpy as np

WIDTH=192
HEIGHT=108
FRAME_BYTES=WIDTH*HEIGHT
# Central gameplay crop used by the visible-scene oracle: enough sky/platform
# content is retained while window chrome, hotbar text, and UI edges are excluded.
CROP_FILTER='crop=iw*0.66:ih*0.73:iw*0.17:ih*0.11'

_FFMPEG_HELP=None

def ffmpeg_help_full():
    global _FFMPEG_HELP
    if _FFMPEG_HELP is None:
        try:
            _FFMPEG_HELP=subprocess.check_output(['ffmpeg','-hide_banner','-h','full'],text=True,stderr=subprocess.DEVNULL,timeout=15)
        except Exception:
            _FFMPEG_HELP=''
    return _FFMPEG_HELP


def passthrough_decode_args():
    # Without explicit passthrough, ffmpeg's default raw-video output timing can
    # synthesize an extra leading frame when the first packet PTS is nonzero.
    # Motion validation must compare frames actually present in the saved proof.
    return ['-fps_mode','passthrough'] if '-fps_mode' in ffmpeg_help_full() else ['-vsync','0']


def ffprobe_json(path,timeout=30):
    return json.loads(subprocess.check_output([
        'ffprobe','-v','error','-print_format','json','-show_streams','-show_format',str(path)
    ],text=True,timeout=timeout))


def parse_ffmpeg_log(log_path):
    result={'path':str(log_path),'exists':Path(log_path).exists() if log_path else False,
            'finalStats':None,'encodedFrames':None,'fps':None,'duplicatedFrames':0,'droppedFrames':0,
            'queueBlockingCount':0,'nonMonotonicDtsCount':0,'duplicationWarnings':[],'errors':[],'pass':False}
    failures=[]
    if not log_path or not Path(log_path).exists():
        result['errors'].append('ffmpeg log is missing')
        return result,['ffmpeg log is missing']
    try:
        text=Path(log_path).read_text(errors='replace')
    except Exception as e:
        result['errors'].append('ffmpeg log unreadable: '+repr(e))
        return result,['ffmpeg log unreadable']
    lines=text.splitlines()
    result['queueBlockingCount']=sum('Thread message queue blocking' in line for line in lines)
    if result['queueBlockingCount']:
        failures.append(f"ffmpeg input thread queue blocked {result['queueBlockingCount']} time(s)")
    result['nonMonotonicDtsCount']=sum('Non-monotonous DTS' in line for line in lines)
    result['duplicationWarnings']=[line.strip() for line in lines if 'frames duplicated' in line]
    if result['duplicationWarnings']:
        failures.append('ffmpeg reported duplicated frames')
    stat_lines=[line for line in lines if re.search(r'frame=\s*\d+',line)]
    if not stat_lines:
        failures.append('ffmpeg final frame statistics are missing')
    else:
        final=stat_lines[-1].strip()
        result['finalStats']=final
        frame_match=re.search(r'frame=\s*(\d+)',final)
        fps_match=re.search(r'fps=\s*([0-9.]+)',final)
        dup_match=re.search(r'dup=\s*(\d+)',final)
        drop_match=re.search(r'drop=\s*(\d+)',final)
        if frame_match: result['encodedFrames']=int(frame_match.group(1))
        if fps_match: result['fps']=float(fps_match.group(1))
        if dup_match: result['duplicatedFrames']=int(dup_match.group(1))
        if drop_match: result['droppedFrames']=int(drop_match.group(1))
        if frame_match is None:
            failures.append('ffmpeg final statistics do not include an encoded frame count')
        if result['duplicatedFrames']:
            failures.append(f"ffmpeg duplicated {result['duplicatedFrames']} output frame(s)")
        if result['droppedFrames']:
            failures.append(f"ffmpeg dropped {result['droppedFrames']} input frame(s)")
        if result['encodedFrames']:
            irregular_limit=max(2,int(result['encodedFrames']*0.001))
            if result['nonMonotonicDtsCount']>irregular_limit:
                failures.append(f"ffmpeg reported {result['nonMonotonicDtsCount']} non-monotonic video DTS adjustment(s), above limit {irregular_limit}")
    result['pass']=not failures
    return result,failures


def probe_media(video,require_audio=False,min_duration=None,frame_rate=60):
    result={'pass':False}
    failures=[]
    try:
        probe=ffprobe_json(video)
    except Exception as e:
        return {'pass':False,'error':repr(e)},['ffprobe failed: '+repr(e)]
    streams=probe.get('streams',[])
    v=next((s for s in streams if s.get('codec_type')=='video'),{})
    a=next((s for s in streams if s.get('codec_type')=='audio'),{})
    duration=float(probe.get('format',{}).get('duration') or v.get('duration') or 0)
    try: frame_count=int(v.get('nb_frames') or 0)
    except Exception: frame_count=0
    rate_text=v.get('avg_frame_rate') or ''
    try:
        if '/' in rate_text:
            num,den=rate_text.split('/',1); average_rate=float(num)/(float(den) or 1.0)
        else:
            average_rate=float(rate_text or 0)
    except Exception:
        average_rate=0.0
    result.update({'probe':probe,'width':int(v.get('width') or 0),'height':int(v.get('height') or 0),
                   'durationSeconds':duration,'frameCount':frame_count,'codec':v.get('codec_name'),
                   'pixelFormat':v.get('pix_fmt'),'averageFrameRate':v.get('avg_frame_rate'),
                   'averageFrameRateValue':average_rate,'hasAudio':bool(a)})
    if int(v.get('width') or 0)!=1920 or int(v.get('height') or 0)!=1080:
        failures.append(f"unexpected video dimensions {v.get('width')}x{v.get('height')}")
    if average_rate<=0 or abs(average_rate-frame_rate)>0.5:
        failures.append(f'unexpected average video frame rate {average_rate}')
    if require_audio and not a:
        failures.append('audio stream is missing')
    if min_duration is not None and duration < min_duration:
        failures.append(f'video duration {duration:.3f}s is below required {min_duration:.3f}s')
    if frame_count<=0:
        failures.append('video frame count is unavailable or zero')
    result['pass']=not failures
    return result,failures


def packet_timestamps(video):
    out=subprocess.check_output([
        'ffprobe','-v','error','-select_streams','v:0','-show_entries','packet=pts_time','-of','csv=p=0',str(video)
    ],text=True,timeout=120)
    values=[]
    for line in out.splitlines():
        line=line.strip()
        if not line: continue
        try: values.append(float(line))
        except ValueError: pass
    return values


def validate_frame_timing(video,frame_rate,expected_frames=None,container_frame_count=None):
    result={'frameRate':frame_rate,'pass':False}
    failures=[]
    try:
        pts=packet_timestamps(video)
    except Exception as e:
        return {'frameRate':frame_rate,'pass':False,'error':repr(e)},['video packet timestamps unavailable: '+repr(e)]
    count=len(pts)
    intervals=[b-a for a,b in zip(pts,pts[1:])]
    nominal=1.0/frame_rate
    duplicate=sum(iv < 0.001 for iv in intervals)
    short=sum(iv < nominal*0.70 for iv in intervals)
    long=sum(iv > nominal*1.45 for iv in intervals)
    very_long=sum(iv > nominal*3.0 for iv in intervals)
    max_gap=max(intervals) if intervals else 0.0
    nonmonotonic=sum(iv < 0 for iv in intervals)
    result.update({'timestampCount':count,'intervalCount':len(intervals),'firstPts':pts[:3],'lastPts':pts[-3:],
                   'duplicateOrNearZeroIntervals':duplicate,'shortIntervals':short,'longIntervals':long,
                   'veryLongIntervals':very_long,'maxGapSeconds':max_gap,'nonMonotonicIntervals':nonmonotonic})
    if count<=1:
        failures.append('too few video packet timestamps')
    if expected_frames:
        tolerance=max(3,int(math.ceil(expected_frames*0.005)))
        result['expectedFrames']=expected_frames
        result['expectedFrameTolerance']=tolerance
        if abs(count-expected_frames)>tolerance:
            failures.append(f'video packet/frame count {count} differs from expected {expected_frames} by more than {tolerance}')
    elif container_frame_count:
        tolerance=max(3,int(math.ceil(container_frame_count*0.005)))
        if abs(count-container_frame_count)>tolerance:
            failures.append(f'packet timestamp count {count} does not match container frame count {container_frame_count}')
    if nonmonotonic:
        failures.append(f'{nonmonotonic} non-monotonic video timestamp interval(s)')
    # Rare isolated one-frame capture jitter is distinguishable from the old
    # failure mode (thousands of duplicated frames). Treat sustained jitter over
    # 0.25% of the proof as material, and separately reject any concentrated
    # five-second burst exceeding 2% short/very-long frame intervals.
    interval_count=max(1,len(intervals))
    duplicate_limit=max(2,int(math.floor(interval_count*0.0025)))
    long_limit=max(3,int(math.floor(interval_count*0.005)))
    window_len=max(1,int(round(5*frame_rate)))
    irregular_windows=[]
    for start in range(0,len(intervals),window_len):
        part=intervals[start:start+window_len]
        if len(part)<10:
            continue
        # A missed realtime tick appears as a long gap followed by a short
        # catch-up interval. Count the short/very-long side here so one event
        # is not double-counted; ordinary long intervals still have global gates.
        irregular=sum(iv < nominal*0.70 or iv > nominal*3.0 for iv in part)
        irregular_windows.append({'startInterval':start,'intervalCount':len(part),
                                  'irregularCount':irregular,'irregularRatio':irregular/len(part)})
    high_irregular=[w for w in irregular_windows if w['irregularRatio']>0.02]
    result['timingWindows']=irregular_windows
    result['highIrregularWindowCount']=len(high_irregular)
    result['maximumWindowIrregularRatio']=max((w['irregularRatio'] for w in irregular_windows),default=0)
    if high_irregular:
        failures.append(f"{len(high_irregular)} five-second timing window(s) exceeded 2% short/very-long frame intervals")
    if duplicate>duplicate_limit:
        failures.append(f'{duplicate} duplicate/near-zero frame timestamp interval(s) exceed limit {duplicate_limit}')
    if short>duplicate_limit:
        failures.append(f'{short} short frame timestamp interval(s) exceed limit {duplicate_limit}')
    if long>long_limit:
        failures.append(f'{long} long frame timestamp interval(s) exceed limit {long_limit}')
    if very_long>max(1,int(math.floor(interval_count*0.0005))):
        failures.append(f'{very_long} very long frame timestamp gap(s)')
    if max_gap>0.100:
        failures.append(f'maximum video timestamp gap {max_gap:.6f}s exceeds 100ms')
    result['pass']=not failures
    return result,failures


def _read_exact(stream,size):
    chunks=[]; remaining=size
    while remaining>0:
        chunk=stream.read(remaining)
        if not chunk: break
        chunks.append(chunk); remaining-=len(chunk)
    if remaining: return None
    return b''.join(chunks)


def analyze_visual_motion(video,frame_rate,timeout_seconds=None):
    """Decode the central gameplay crop and compute every consecutive-frame diff.

    Activity uses the fraction of pixels whose luma changed by at least eight
    levels, which is much more robust for localized smoke/fire/particles than a
    whole-frame mean while still ignoring most H.264 quantization noise.
    """
    result={'pass':False,'width':WIDTH,'height':HEIGHT,'cropFilter':CROP_FILTER,
            'activePixelThreshold':8,'activePixelRatioThreshold':0.0002,
            'activeMeanDiffThreshold':0.02,'windowSeconds':5.0,
            'minimumWindowActiveRatio':0.20,'maximumLowMotionWindowRatio':0.05,
            'maximumInactiveRunSeconds':2.0}
    failures=[]
    vf=f'{CROP_FILTER},scale={WIDTH}:{HEIGHT},format=gray'
    cmd=['ffmpeg','-v','error','-i',str(video),'-vf',vf]+passthrough_decode_args()+['-f','rawvideo','-']
    started=time.monotonic()
    try:
        proc=subprocess.Popen(cmd,stdout=subprocess.PIPE,stderr=subprocess.PIPE)
    except Exception as e:
        return dict(result,error=repr(e)),['visual motion decode failed to start: '+repr(e)],[]
    frames=0; diffs=[]
    prev=None
    try:
        while True:
            if timeout_seconds and time.monotonic()-started>timeout_seconds:
                proc.kill(); proc.wait(timeout=5)
                raise TimeoutError(f'visual motion decode exceeded {timeout_seconds}s')
            buf=_read_exact(proc.stdout,FRAME_BYTES)
            if buf is None: break
            arr=np.frombuffer(buf,dtype=np.uint8).astype(np.int16)
            if prev is not None:
                diff=np.abs(arr-prev)
                pix4=float((diff>=4).mean())
                pix8=float((diff>=8).mean())
                mean_abs=float(diff.mean())
                max_diff=int(diff.max())
                active=bool(pix8>=result['activePixelRatioThreshold'] or mean_abs>=result['activeMeanDiffThreshold'])
                diffs.append({'frame':frames,'meanAbsDiff':mean_abs,'pixelRatio4':pix4,'pixelRatio8':pix8,
                              'maxDiff':max_diff,'active':active})
            prev=arr; frames+=1
        proc.stdout.close()
        stderr=proc.stderr.read().decode(errors='replace')
        rc=proc.wait(timeout=10)
    except Exception as e:
        try: proc.kill()
        except Exception: pass
        return dict(result,error=repr(e)),['visual motion decode failed: '+repr(e)],[]
    result['decodeSeconds']=time.monotonic()-started
    result['decoderStderr']=stderr[-1000:]
    result['decodedFrames']=frames
    result['diffFrameCount']=len(diffs)
    if rc!=0:
        failures.append(f'visual motion decoder exited {rc}: {stderr[-300:]}')
    if frames<2 or len(diffs)<max(1,int(frames*0.98)):
        failures.append(f'visual motion metrics unavailable for enough frames ({len(diffs)} diffs from {frames} frames)')
        result['pass']=False
        return result,failures,diffs
    active_flags=[d['active'] for d in diffs]
    longest=current=0
    for active in active_flags:
        if active: current=0
        else:
            current+=1; longest=max(longest,current)
    window_len=max(1,int(round(result['windowSeconds']*frame_rate)))
    windows=[]
    for start in range(0,len(diffs),window_len):
        part=diffs[start:start+window_len]
        if len(part)<10:
            continue
        active_ratio=sum(d['active'] for d in part)/len(part)
        max_pix8=max(d['pixelRatio8'] for d in part)
        max_mean=max(d['meanAbsDiff'] for d in part)
        low=active_ratio<result['minimumWindowActiveRatio']
        windows.append({'startFrame':start,'frameCount':len(part),'activeRatio':active_ratio,
                        'maxPixelRatio8':max_pix8,'maxMeanAbsDiff':max_mean,'lowMotion':low})
    low_windows=sum(w['lowMotion'] for w in windows)
    low_ratio=low_windows/max(1,len(windows))
    result.update({'activeFrameCount':sum(active_flags),'activeFrameRatio':sum(active_flags)/len(active_flags),
                   'longestInactiveFrames':longest,'longestInactiveSeconds':longest/frame_rate,
                   'windowCount':len(windows),'lowMotionWindows':low_windows,'lowMotionWindowRatio':low_ratio,
                   'windows':windows,
                   'meanAbsDiffAverage':float(np.mean([d['meanAbsDiff'] for d in diffs])),
                   'pixelRatio8Average':float(np.mean([d['pixelRatio8'] for d in diffs])),
                   'maxMeanAbsDiff':max(d['meanAbsDiff'] for d in diffs),
                   'maxPixelRatio8':max(d['pixelRatio8'] for d in diffs)})
    if longest/frame_rate>result['maximumInactiveRunSeconds']:
        failures.append(f'visual content was inactive for {longest/frame_rate:.2f}s, above {result["maximumInactiveRunSeconds"]:.2f}s')
    if low_ratio>result['maximumLowMotionWindowRatio']:
        failures.append(f'{low_windows}/{len(windows)} five-second windows had low frame-to-frame visual change')
    result['pass']=not failures
    return result,failures,diffs


def validate_video_smoothness(video,ffmpeg_log=None,duration=None,frame_rate=60,require_audio=False,
                              evidence_dir=None,min_duration=None,run_visual=True):
    video=Path(video)
    failures=[]
    result={'video':str(video),'ffmpegLog':str(ffmpeg_log) if ffmpeg_log else None,'frameRate':frame_rate,
            'schemaVersion':1,'startedAt':time.strftime('%Y-%m-%dT%H:%M:%S')}
    if not video.exists():
        return {'video':str(video),'pass':False,'failures':['video file is missing']}
    media,media_failures=probe_media(video,require_audio=require_audio,min_duration=min_duration,frame_rate=frame_rate)
    result['media']=media; failures.extend(media_failures)
    if ffmpeg_log:
        log_result,log_failures=parse_ffmpeg_log(ffmpeg_log)
        result['captureLog']=log_result; failures.extend(log_failures)
    else:
        result['captureLog']={'pass':False,'error':'not provided'}
        failures.append('ffmpeg log was not provided')
    expected_frames=None
    if duration:
        expected_frames=int(round(duration*frame_rate))
    timing,timing_failures=validate_frame_timing(video,frame_rate,expected_frames=expected_frames,
                                                 container_frame_count=media.get('frameCount'))
    result['frameTiming']=timing; failures.extend(timing_failures)
    if result.get('captureLog',{}).get('encodedFrames') and result['frameTiming'].get('timestampCount'):
        encoded=result['captureLog']['encodedFrames']; timestamps=result['frameTiming']['timestampCount']
        if abs(encoded-timestamps)>2:
            failures.append(f'ffmpeg encoded frame count {encoded} does not match packet timestamp count {timestamps}')
    if run_visual:
        timeout=max(120,int((duration or media.get('durationSeconds') or 60)*0.75)+120)
        visual,visual_failures,diffs=analyze_visual_motion(video,frame_rate,timeout_seconds=timeout)
        result['visualMotion']=visual; failures.extend(visual_failures)
        if evidence_dir:
            evidence_dir=Path(evidence_dir); evidence_dir.mkdir(parents=True,exist_ok=True)
            metrics_path=evidence_dir/'video-smoothness-frame-metrics.json.gz'
            compact=[{k:d[k] for k in ['frame','meanAbsDiff','pixelRatio4','pixelRatio8','maxDiff','active']} for d in diffs]
            with gzip.open(metrics_path,'wt',encoding='utf-8') as fh:
                json.dump({'video':str(video),'frameRate':frame_rate,'width':WIDTH,'height':HEIGHT,'cropFilter':CROP_FILTER,'frames':compact},fh,separators=(',',':'))
            result['frameMetricsPath']=str(metrics_path)
    # Deduplicate while preserving order.
    unique_failures=[]
    for failure in failures:
        if failure not in unique_failures: unique_failures.append(failure)
    result['failures']=unique_failures
    result['pass']=not unique_failures
    return result


def main():
    ap=argparse.ArgumentParser()
    ap.add_argument('video')
    ap.add_argument('--ffmpeg-log')
    ap.add_argument('--duration',type=float)
    ap.add_argument('--min-duration',type=float)
    ap.add_argument('--frame-rate',type=int,default=60)
    ap.add_argument('--require-audio',action='store_true')
    ap.add_argument('--evidence-dir')
    ap.add_argument('--skip-visual',action='store_true')
    ap.add_argument('--output')
    args=ap.parse_args()
    report=validate_video_smoothness(args.video,ffmpeg_log=args.ffmpeg_log,duration=args.duration,
                                     frame_rate=args.frame_rate,require_audio=args.require_audio,
                                     evidence_dir=Path(args.evidence_dir) if args.evidence_dir else None,
                                     min_duration=args.min_duration,run_visual=not args.skip_visual)
    text=json.dumps(report,indent=2)
    if args.output: Path(args.output).write_text(text)
    else: print(text)
    return 0 if report.get('pass') else 1


if __name__=='__main__': raise SystemExit(main())

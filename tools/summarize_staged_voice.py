"""Summarize recorded native events, keeping separate public simulation runs explicit."""
from pathlib import Path
import json,re,hashlib

root=Path(__file__).resolve().parents[1];device=root/'work/voice-stages-v072/device'
pattern=re.compile(r'Reminder (\d+) (\w+) stage=(\d+) mode=(\w+) state=(\w+) (.*)')
def summarize(names):
    records={}
    for name in names:
        for line in (device/name).read_text(encoding='utf-8-sig').splitlines():
            m=pattern.search(line)
            if not m:continue
            sequence,kind,stage,mode,state,event=m.groups();key=(name,sequence)
            item=records.setdefault(key,dict(log=name,sequence=int(sequence),kind=kind,stage=int(stage),mode=mode,state=state,events=[]))
            item['events'].append(event)
            if event.startswith('finished remaining='):
                a=re.search(r'remaining=(-?\d+) target=(-?\d+)',event);item.update(remaining=int(a[1]),target=int(a[2]))
    finished=[r for r in records.values() if any(e.startswith('FINISHED_AUDIO ') for e in r['events'])]
    rows=[{k:v for k,v in r.items() if k!='events'} for r in finished]
    return dict(logs=names,stagesCompleted=sorted({r['stage'] for r in finished if r['mode']=='APPROACH'}),
                countdownFinished=sum(r['mode']=='COUNTDOWN' for r in finished),passedFinished=sum(r['mode']=='PASSED' for r in finished),
                overStarted=sum(r['mode']=='APPROACH' and r['state']=='OVER' and any(e.startswith('STARTED ') for e in r['events']) for r in records.values()),
                deadlineSkipped=sum(any(e.startswith('deadline missed') for e in r['events']) for r in records.values()),
                nativePriorityObserved=any(any('native guidance priority' in e for e in r['events']) for r in records.values()),completed=rows)
result=dict(apkSha256=hashlib.sha256((root/'app/build/outputs/apk/debug/app-debug.apk').read_bytes()).hexdigest(),
            note='Both final runs start at the same public route origin and are bound to the exact delivered code17 APK.',
            finalWithin=summarize(['final-within.log']),finalOver=summarize(['final-over.log']))
(device/'results.json').write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(result,ensure_ascii=False))

"""Offline audit of the retained Aegis snapshot, flags and source evidence.

Does not contact the provider or mutate the production catalog.
"""
from pathlib import Path
from collections import Counter, defaultdict
from datetime import datetime, timezone, timedelta
import csv, gzip, hashlib, json, re, struct, zipfile

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'work/aegis-enforcement-taxonomy'
OUT.mkdir(exist_ok=True)
source=ROOT/'app/src/main/assets/aegis-catalog.bin'
raw=source.read_bytes();payload=gzip.decompress(raw[40:])
assert raw[:4]==b'AEG1' and struct.unpack('>I',raw[4:8])[0]==len(payload)
assert hashlib.sha256(payload).digest()==raw[8:40]
state=json.loads(payload);rows=state['rows']
assert len(rows)==8562 and state['cursor']==6654
apk=ROOT/'work/aegis-location-audit/apks/base.apk'
assert hashlib.sha256(apk.read_bytes()).hexdigest()=='d640240ce6b38ddca525c65f3680b3260f79786e31f680919bd57239a26dfb2d'
wl=ROOT/'work/aegis-location-audit/readable/wl4.java'
text=wl.read_text(encoding='utf-8-sig')
speech=text[text.index('public final void j0('):]
audio_map={m.group(1):m.group(2) for m in re.finditer(r'str\.equals\("([A-Z0-9]+)"\)\)\s*\{\s*str3 = "([^"]+)";',speech)}
assert audio_map['ADT']=='ext_distance_proof' and audio_map['ANR']=='ext_noise'

# Labels distinguish an explicit enforcement meaning from road context and
# unresolved state/equipment metadata; never guess from a positive speed limit.
known={
 'AVG':('區間測速','enforcement','SECTION','covered'),
 'ADT':('車距蒐證','enforcement','DISTANCE','covered'),
 'ABR':('闖紅燈','enforcement','TECHNOLOGY','covered-red-light'),
 'AMD':('多項科技取締，細項未確定','enforcement','TECHNOLOGY','generic-only'),
 'ANR':('噪音取締','enforcement','TECHNOLOGY','new-noise-icon'),
 'ADL':('違規左轉','enforcement','TECHNOLOGY','new-left-turn-icon'),
 'ANP':('違規停車／臨停','enforcement','TECHNOLOGY','new-parking-icon'),
 'ACC':('攝影蒐證，具體違規未確定','enforcement-unspecified','TECHNOLOGY','new-video-icon'),
 'AFW':('高速公路','road-context',None,'not-an-enforcement-type'),
 'AHW':('公路屬性（ext_highway）','road-context',None,'not-an-enforcement-type'),
 'AKF':('平面道路','road-context',None,'not-an-enforcement-type'),
 'ALF':('快車道','road-context',None,'not-an-enforcement-type'),
 'ALS':('慢車道','road-context',None,'not-an-enforcement-type'),
 'ABG':('橋梁','road-context',None,'not-an-enforcement-type'),
 'AEA':('高架上方','road-context',None,'not-an-enforcement-type'),
 'AEB':('高架下方','road-context',None,'not-an-enforcement-type'),
 'ATN':('隧道內','road-context',None,'not-an-enforcement-type'),
 'ATO':('隧道出口','road-context',None,'not-an-enforcement-type'),
 'ARM':('匝道','road-context',None,'not-an-enforcement-type'),
 'AU1':('五楊道路屬性','road-context',None,'not-an-enforcement-type'),
 'BRD':('危險路段提醒','non-enforcement-reminder',None,'future-separate-feature'),
 'BRF':('行人優先區提醒','non-enforcement-reminder',None,'future-separate-feature'),
 'BCT':('CCTV路況','non-enforcement-reminder',None,'future-separate-feature'),
 'BLC':('道路地點代碼BLC（樣本含交流道提示）','non-enforcement-reminder',None,'future-separate-feature'),
 'BLR':('道路地點代碼BLR（具體語意待核）','non-enforcement-reminder',None,'future-separate-feature'),
 'BLT':('道路地點代碼BLT（具體語意待核）','non-enforcement-reminder',None,'future-separate-feature'),
 'BLW':('道路地點代碼BLW（具體語意待核）','non-enforcement-reminder',None,'future-separate-feature'),
 'BRP':('路段提醒BRP（用途待核）','non-enforcement-reminder',None,'future-separate-feature'),
 'BRW':('路段提醒BRW（用途待核）','non-enforcement-reminder',None,'future-separate-feature'),
 'ADS':('特殊裝置／狀態ADS（voice_ads_1；未確認中文類型）','unresolved',None,'needs-evidence'),
 'AW1':('特殊裝置／狀態AW1（ext_siwu；未確認中文類型）','unresolved',None,'needs-evidence'),
}
for i in range(1,10):known[f'AS{i}']=(f'狀態碼AS{i}（ext_state_{i}；未確認中文類型）','unresolved',None,'needs-evidence')
known['ASA']=('狀態碼ASA（ext_state_10）','unresolved',None,'needs-evidence')
active=[r for r in rows if int(r['d'])!=0]
enforcement=[r for r in rows if int(r['d']) in (1,2,3)]
flags=lambda r: {f.strip() for f in r.get('m','').split(';') if f.strip()}
all_counts=Counter(f for r in active for f in flags(r))
enforcement_counts=Counter(f for r in enforcement for f in flags(r))
flags_by_type=defaultdict(Counter)
for r in active:flags_by_type[str(r['d'])].update(flags(r))
old_tech={'ANR','AMD','ABR','ADL'}
per_point=[]
for r in active:
    f=flags(r);kind='EXCLUDED'
    if int(r['d']) in (1,2,3):kind='SECTION' if 'AVG' in f else 'TECHNOLOGY' if f&old_tech else 'SPEED' if int(r.get('i',0))>0 else 'EXCLUDED'
    legacy_icon=None if kind=='EXCLUDED' else 'SECTION' if kind=='SECTION' else 'TECHNOLOGY' if kind=='TECHNOLOGY' else 'FREQUENT' if int(r['d']) in (2,3) else 'FIXED'
    expected_icon=legacy_icon
    # This release changes display selection only for retained points. It does
    # not import excluded records or reinterpret the existing voice kind.
    if kind!='EXCLUDED' and 'AVG' not in f and 'ADT' in f:expected_icon='DISTANCE'
    elif kind!='EXCLUDED' and kind!='SECTION' and f&{'ACC','ANP'}:expected_icon='TECHNOLOGY'
    fields={'id':r['a'],'providerType':int(r['d']),'limit':int(r.get('i',0)),'flags':';'.join(sorted(f)),
        'sourceItems':'、'.join(known[x][0] if x in known else f'未知碼{x}' for x in sorted(f)),
        'legacyKind':kind,'legacyIcon':legacy_icon,'proposedIcon':expected_icon,
        'unresolvedFlags':';'.join(x for x in sorted(f) if x not in known or known[x][1]=='unresolved'),
        'additionalFields':';'.join(sorted({s.split('=',1)[0] for s in r.get('n','').split('|') if s})),
        'multipleItems':bool(len(f&{'AVG','ADT','ABR','AMD','ANR','ADL','ANP','ACC'})>1)}
    per_point.append(fields)
definitions=[]
for code in sorted(set(known)|set(all_counts)|set(audio_map)):
    label,kind,icon,gap=known.get(code,(f'未知碼{code}','unresolved',None,'needs-evidence'))
    definitions.append({'code':code,'label':label,'role':kind,'icon':icon,'gap':gap,'activeRecords':all_counts[code],
        'activeType123Records':enforcement_counts[code],'audioResource':audio_map.get(code),
        'examples':[r['a'] for r in active if code in flags(r)][:3]})
with (OUT/'point-classification.csv').open('w',encoding='utf-8-sig',newline='') as fp:
    w=csv.DictWriter(fp,fieldnames=per_point[0].keys());w.writeheader();w.writerows(per_point)
with (OUT/'flag-taxonomy.csv').open('w',encoding='utf-8-sig',newline='') as fp:
    w=csv.DictWriter(fp,fieldnames=definitions[0].keys());w.writeheader();w.writerows(definitions)
result={'auditedAt':datetime.now(timezone(timedelta(hours=8))).isoformat(),'providerApp':'3.8.9/code245',
 'apkSha256':hashlib.sha256(apk.read_bytes()).hexdigest(),'snapshotSha256':hashlib.sha256(raw).hexdigest(),
 'base':state['base'],'cursor':state['cursor'],'rawRecords':len(rows),'activeRecords':len(active),
 'typeCounts':dict(Counter(str(r['d']) for r in rows)),'type123Records':len(enforcement),
 'flagsByType':{k:dict(v) for k,v in flags_by_type.items()},'flags':definitions,
 'currentMappedPrimaryRecords':sum(p['legacyKind']!='EXCLUDED' for p in per_point),
 'excludedType123Records':sum(p['legacyKind']=='EXCLUDED' and p['providerType'] in (1,2,3) for p in per_point),
 'currentIcons':dict(Counter(p['legacyIcon'] for p in per_point if p['legacyIcon'])),
 'proposedIcons':dict(Counter(p['proposedIcon'] for p in per_point if p['proposedIcon'])),
 'changedIconIds':[p['id'] for p in per_point if p['legacyIcon']!=p['proposedIcon']],
 'multiEnforcementRecords':sum(p['multipleItems'] for p in per_point),
 'scope':'Retained shipped snapshot only; no live provider requests or phone reads; counts are source rows, not unique physical devices.',
 'evidence':{'flagParsing':'work/aegis-location-audit/readable/wl4.java U0','flagAudioMapping':'work/aegis-location-audit/readable/wl4.java j0','fieldSchema':'work/aegis-location-audit/readable/kp4.java','type123Labels':'work/aegis-location-audit/readable/lo1.java case13','voiceAndIconPriority':'work/aegis-location-audit/readable/ap4.java b / wn4.java','officialWebsite':'https://inmirai.com/','officialStore':'https://play.google.com/store/apps/details?hl=zh_TW&id=tw.com.ainvest.outpack'}}
(OUT/'taxonomy-audit.json').write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
strings=[]
pattern=re.compile('車距|地磅|臨停|違規停車|行人優先|定點|匝道攝影|臨檢|多項違規|高架橋')
with zipfile.ZipFile(apk) as z:
    for name in z.namelist():
        if not re.fullmatch(r'classes[0-9]*\.dex',name):continue
        dex=z.read(name);count,offset=struct.unpack_from('<II',dex,56)
        for i in range(count):
            start=struct.unpack_from('<I',dex,offset+4*i)[0]
            while dex[start]&128:start+=1
            start+=1
            value=dex[start:dex.index(0,start)].decode('utf-8',errors='replace')
            if pattern.search(value):strings.append({'dex':name,'stringIndex':i,'text':value})
(OUT/'relevant-dex-strings.json').write_text(json.dumps(strings,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps({k:v for k,v in result.items() if k not in ('flags','flagsByType','evidence','changedIconIds')},ensure_ascii=False,indent=2))

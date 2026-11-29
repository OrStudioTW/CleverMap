"""Offline location audit. Inputs are preserved decoded catalogs and a production-parser CSV.

Distances establish review candidates, never a verified device identity. No network,
phone mutation, geocoding, account reads, or production-dataset writes.
"""
from pathlib import Path
import argparse, collections, csv, hashlib, html, json, math, re, shutil, zipfile

KINDS = {1:'固定式',2:'移動式',3:'經常出沒點',5:'橋梁提醒',6:'道路地標提醒',7:'CCTV提醒',9:'其他提醒'}
FEATURES = {'ANR':'噪音取締','AMD':'科技執法','AVG':'區間測速','ABR':'闖紅燈照相','ADL':'違規左轉取締'}
CHINESE_KIND = {'SPEED':'測速提醒','TECHNOLOGY':'科技執法','NOISE':'噪音取締','SECTION':'區間測速',
                'CCTV':'CCTV','LANDMARK':'橋梁／道路地標','OTHER':'其他提醒'}
TIER = {'close':'25公尺內候選','near':'25–100公尺候選','far':'100–300公尺候選','absent':'300公尺內無候選','invalid':'座標異常'}

def read_json(p): return json.loads(p.read_text(encoding='utf-8-sig'))
def sha(p): return hashlib.sha256(p.read_bytes()).hexdigest()
def valid(r): return math.isfinite(r['latitude']) and math.isfinite(r['longitude']) and 20<=r['latitude']<=27 and 117<=r['longitude']<=123
def distance(a,b):
    x,y=math.radians(a['latitude']),math.radians(b['latitude'])
    d=math.sin((y-x)/2)**2+math.cos(x)*math.cos(y)*math.sin(math.radians(b['longitude']-a['longitude'])/2)**2
    return 12742017.6*math.asin(math.sqrt(min(1,max(0,d))))

class Grid:
    def __init__(self, records):
        self.cells=collections.defaultdict(list)
        for r in records:
            if valid(r):self.cells[self.key(r)].append(r)
    @staticmethod
    def key(r):return (math.floor(r['latitude']/.002),math.floor(r['longitude']/.002))
    def around(self,r,radius=300):
        if not valid(r):return []
        # At Taiwan latitudes five cells cover over400m in either direction.
        y,x=self.key(r);out=[]
        for yy in range(y-2,y+3):
            for xx in range(x-2,x+3):
                for p in self.cells.get((yy,xx),[]):
                    d=distance(r,p)
                    if d<=radius:out.append((d,p))
        return sorted(out,key=lambda v:(v[0],v[1]['id']))

def compatible(a,b):
    return (a['kind']=='NOISE' and b['kind']=='TECHNOLOGY') or a['kind']==b['kind']

def official_bearings(s):
    s=re.sub(r'\s+','',s);angles={'北':0,'東北':45,'東':90,'東南':135,'南':180,'西南':225,'西':270,'西北':315}
    if any(w in s for w in ['雙向','雙面','不分','雙側']):return list(range(0,360,45))
    for pattern in [r'(東北|東南|西北|西南|東|西|南|北)(?:往|向|至)(東北|東南|西北|西南|東|西|南|北)',
                    r'(?:往|向)(東北|東南|西北|西南|東|西|南|北)',r'^(東北|東南|西北|西南|東|西|南|北)向$']:
        m=re.search(pattern,s)
        if m:return [angles[m.groups()[-1]]]
    return []

def row_kind(r):
    codes=r.get('m','').split(';')
    if r['d']==7 or 'BCT' in codes:return 'CCTV'
    if r['d'] in [5,6]:return 'LANDMARK'
    if 'ANR' in codes:return 'NOISE'
    if 'AVG' in codes:return 'SECTION'
    if any(c in codes for c in ['AMD','ABR','ADL']):return 'TECHNOLOGY'
    return 'SPEED' if r['i']>0 else 'OTHER'

def export_csv(path, rows):
    if not rows: path.write_text('\ufeff無符合紀錄\n',encoding='utf8');return
    fields=list(dict.fromkeys(k for r in rows for k in r))
    with path.open('w',encoding='utf-8-sig',newline='') as f:
        w=csv.DictWriter(f,fieldnames=fields);w.writeheader()
        for r in rows:w.writerow({k:json.dumps(v,ensure_ascii=False) if isinstance(v,(list,dict)) else v for k,v in r.items()})

def main():
    ap=argparse.ArgumentParser();ap.add_argument('evidence',type=Path);ap.add_argument('output',type=Path);args=ap.parse_args()
    src,out=args.evidence,args.output;out.mkdir(parents=True,exist_ok=True)
    base=read_json(src/'decoded/pcam_a.txt.json');updates=read_json(src/'decoded/RenewPCam.txt.json')
    assert len({r['a'] for r in base})==len(base)
    cutoff=max(r['o'] for r in base)
    merged={r['a']:dict(r,origin='APK內建') for r in base};applied=[]
    for r in sorted(updates,key=lambda x:x['o']):
        if r['o']>cutoff:merged[r['a']]=dict(r,origin='手機更新檔');applied.append(r)
    active=[r for r in merged.values() if r['d'] in KINDS]
    rows=[]
    for r in active:
        kind=row_kind(r);codes=r.get('m','').split(';')
        rows.append(dict(id=r['a'],latitude=float(r['g']),longitude=float(r['f']),
                         kind=kind,分類=CHINESE_KIND[kind],原始類型=KINDS[r['d']],type_code=r['d'],
                         功能標記=r['m'],已確認標記='；'.join(FEATURES[c] for c in codes if c in FEATURES),
                         address=r['p'],補充說明=r['n'],bearing=r['h'],limit=r['i'],
                         區域代碼=r['b'],更新序號=r['o'],資料來源=r['origin']))
    assert len(rows)==len({r['id'] for r in rows})
    with (src/'clevermap-baseline.csv').open(encoding='utf-8-sig',newline='') as f:official=list(csv.DictReader(f))
    for r in official:
        for k in ['latitude','longitude']:r[k]=float(r[k])
        r['limit']=int(r['limit'])
    assert all(valid(r) for r in official)
    assert len(official)==2501
    grid=Grid(official);comparison=[];pairs=[];limits=[];direction=[]
    for r in rows:
        candidates=grid.around(r);nearest=candidates[0] if candidates else None
        tier='invalid' if not valid(r) else 'absent' if not nearest else 'close' if nearest[0]<=25 else 'near' if nearest[0]<=100 else 'far'
        good=[(d,p) for d,p in candidates if compatible(r,p)]
        within=[(d,p) for d,p in candidates if d<=25]
        detail=dict(r,比對結果=TIER[tier],tier=tier,
                    最近距離公尺=round(nearest[0],2) if nearest else '',
                    官方ID=nearest[1]['id'] if nearest else '',官方分類=nearest[1]['kind'] if nearest else '',
                    官方地址=nearest[1]['address'] if nearest else '',官方速限=nearest[1]['limit'] if nearest else '',
                    官方方向=nearest[1]['direction'] if nearest else '',官方來源=nearest[1]['source'] if nearest else '',
                    候選數25公尺=len(within),候選數100公尺=sum(d<=100 for d,p in candidates),
                    同類最近距離=round(good[0][0],2) if good else '',
                    同類官方ID=good[0][1]['id'] if good else '',
                    近點分類待核對=bool(within and not any(compatible(r,p) for d,p in within)),
                    速限差異待核對=False,方向差異待核對=False)
        for d,p in candidates:
            if d<=100:
                pairs.append(dict(神盾ID=r['id'],神盾分類=r['分類'],神盾原始類型=r['原始類型'],神盾地址=r['address'],
                                  神盾速限=r['limit'],神盾方向角度=r['bearing'],官方ID=p['id'],官方分類=p['kind'],
                                  官方地址=p['address'],官方速限=p['limit'],官方方向=p['direction'],官方來源=p['source'],距離公尺=round(d,2)))
        # Only comparable kinds and known positive limits create a numeric conflict candidate.
        if good and good[0][0]<=25:
            d,p=good[0]
            if r['limit']>0 and p['limit']>0 and r['limit']!=p['limit']:
                detail['速限差異待核對']=True;limits.append(dict(pairs_row='見候選配對清單',神盾ID=r['id'],神盾地址=r['address'],
                    神盾分類=r['分類'],神盾速限=r['limit'],官方ID=p['id'],官方地址=p['address'],官方速限=p['limit'],官方來源=p['source'],距離公尺=round(d,2)))
            bearings=official_bearings(p['direction'])
            if bearings and min(abs((r['bearing']-v+180)%360-180) for v in bearings)>60:
                detail['方向差異待核對']=True;direction.append(dict(神盾ID=r['id'],神盾方向角度=r['bearing'],官方ID=p['id'],
                    官方方向=p['direction'],距離公尺=round(d,2),說明='可能對向、另一設備或方向描述差異，未自動視為同點'))
        comparison.append(detail)
    enforce=[r for r in rows if r['kind'] in ['SPEED','NOISE','TECHNOLOGY','SECTION'] and valid(r)]
    reverse_grid=Grid(enforce);reverse=[]
    for r in official:
        hits=reverse_grid.around(r);same=[(d,p) for d,p in hits if compatible(p,r)]
        reverse.append(dict(r,最近神盾距離公尺=round(hits[0][0],2) if hits else '',最近神盾ID=hits[0][1]['id'] if hits else '',
                            同類最近距離=round(same[0][0],2) if same else '',神盾300公尺內無執法候選=not hits,
                            神盾100公尺內無同類候選=not any(d<=100 for d,p in same)))
    buckets=collections.defaultdict(list)
    for r in rows:
        if valid(r):buckets[(round(r['latitude'],6),round(r['longitude'],6))].append(r)
    duplicates=[]
    for group in buckets.values():
        if len(group)>1:
            for r in group:duplicates.append(dict(r,同座標筆數=len(group),說明='六位小數同座標；可為不同方向或類別，保留原紀錄'))
    cctv=read_json(src/'decoded/cctv_a.txt.json');cctv_rows=[]
    for group in ['sb','sd','sf']:
        for r in cctv[group]:
            cctv_rows.append(dict(id=r['a'],latitude=r['g'],longitude=r['f'],分組=group,來源=r['b'],
                                  名稱=r['h'] or r['o'],道路欄位=r['j'],影像網址=r['d'],原始資料=r))
    invalid=[r for r in rows if not valid(r)]
    anping=[r for r in comparison if r['kind']=='NOISE' and '安平' in r['address']]
    exports={
        '神盾主地點庫.csv':rows,'地點差異總表.csv':comparison,
        '神盾300公尺內無官方候選.csv':[r for r in comparison if r['tier']=='absent'],
        '固定式300公尺內無官方候選.csv':[r for r in comparison if r['tier']=='absent' and r['type_code']==1],
        '科技執法差異.csv':[r for r in comparison if r['kind']=='TECHNOLOGY'],
        '區間測速差異.csv':[r for r in comparison if r['kind']=='SECTION'],
        '噪音取締差異.csv':[r for r in comparison if r['kind']=='NOISE'],
        '安平噪音取締.csv':anping,'100公尺內全部候選配對.csv':pairs,
        '速限差異待核對.csv':limits,'方向差異待核對.csv':direction,
        '官方反向比對.csv':reverse,'同座標紀錄.csv':duplicates,'座標異常.csv':invalid,
        '已刪除原始異常座標.csv':[r for r in base if not (20<=r['g']<=27 and 117<=r['f']<=123)],
        'CCTV獨立資料.csv':cctv_rows}
    for name,data in exports.items():export_csv(out/name,data)
    shutil.copyfile(src/'clevermap-baseline.csv',out/'CleverMap官方基準.csv')
    summary=dict(mainRaw=len(base),externalUpdates=len(updates),appliedUpdates=len(applied),baseCutoff=cutoff,
                 latestSequence=max(r['o'] for r in applied),mergedRaw=len(merged),deleted=sum(r['d']==0 for r in merged.values()),
                 reconstructedActive=len(rows),validCoordinates=len(rows)-len(invalid),invalidCoordinates=len(invalid),
                 categories=dict(collections.Counter(r['分類'] for r in rows)),originalTypes=dict(collections.Counter(r['原始類型'] for r in rows)),
                 tiers=dict(collections.Counter(r['比對結果'] for r in comparison)),
                 categoryTiers={k:dict(collections.Counter(r['比對結果'] for r in comparison if r['分類']==k)) for k in sorted(set(r['分類'] for r in rows))},
                 enforcementCandidates=len(enforce),enforcementAbsent300=sum(r['tier']=='absent' for r in comparison if r['kind'] in ['SPEED','NOISE','TECHNOLOGY','SECTION']),
                 limitDifferenceCandidates=len(limits),directionDifferenceCandidates=len(direction),nearKindDifferenceCandidates=sum(r['近點分類待核對'] for r in comparison),
                 officialRecords=len(official),officialCategories=dict(collections.Counter(r['kind'] for r in official)),
                 officialNoEnforcementCandidate300=sum(r['神盾300公尺內無執法候選'] for r in reverse),
                 officialNoSameKind100=sum(r['神盾100公尺內無同類候選'] for r in reverse),
                 fixedAbsent300=sum(r['tier']=='absent' and r['type_code']==1 for r in comparison),
                 unnamedMainRecords=sum(not r['address'] for r in rows),
                 rawInvalidCoordinateCount=sum(not (20<=r['g']<=27 and 117<=r['f']<=123) for r in base),
                 rawInvalidCoordinateIsDeleted=all(r['d']==0 for r in base if not (20<=r['g']<=27 and 117<=r['f']<=123)),
                 exactCoordinateGroups=sum(len(g)>1 for g in buckets.values()),sameCoordinateRecords=len(duplicates),
                 cctvIndependentRecords=len(cctv_rows),cctvGroups={k:len(cctv[k]) for k in ['sb','sd','sf']},anpingNoise=anping,
                 newCandidatesVerifiedOfficial=False,productDataChanged=False,baselineRuntimeCacheRead=False,
                 note='Record counts, not unique equipment counts. Spatial proximity is a candidate relation only. Private/remote latest data not extracted.')
    (out/'summary.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
    shutil.copyfile(src/'extraction.json',out/'provenance.json')
    with zipfile.ZipFile(out/'原始解析資料.zip','w',zipfile.ZIP_DEFLATED) as z:
        for f in sorted((src/'decoded').iterdir()):z.write(f,f.name)
    create_view(out,comparison,summary)
    # Cross-check grid radius against an independent full scan for geographically spread samples.
    sample=sorted(enforce,key=lambda r:r['latitude'])[::max(1,len(enforce)//25)]
    for r in sample:
        brute={p['id']+'|'+p['source'] for p in official if distance(r,p)<=300}
        indexed={p['id']+'|'+p['source'] for d,p in grid.around(r)}
        assert brute==indexed, r['id']
    assert sum(summary['tiers'].values())==len(rows)
    assert summary['deleted']+len(rows)==len(merged)
    assert all(r['神盾速限']>0 and r['官方速限']>0 and r['神盾速限']!=r['官方速限'] for r in limits)
    for name,data in exports.items():
        if data:
            with (out/name).open(encoding='utf-8-sig',newline='') as f:
                assert len(list(csv.DictReader(f)))==len(data),name
    verification=dict(gridSamplesCompared=len(sample),allPassed=True,csvRowCounts={name:len(v) for name,v in exports.items()},
                      recordConservation=True,uniqueIds=True)
    (out/'verification.json').write_text(json.dumps(verification,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
    print(json.dumps({k:v for k,v in summary.items() if k!='anpingNoise'},ensure_ascii=False,indent=2))

def create_view(out,rows,summary):
    columns=['id','分類','原始類型','address','latitude','longitude','limit','bearing','功能標記','比對結果',
             '最近距離公尺','官方地址','官方分類','官方速限','官方方向','近點分類待核對','速限差異待核對','方向差異待核對']
    data=[[r.get(k,'') for k in columns] for r in rows]
    packed=json.dumps(data,ensure_ascii=False,separators=(',',':')).replace('<','\\u003c')
    labels=['神盾ID','分類','神盾原分類','名稱／道路','緯度','經度','速限','方向角度','原始標記','比對結果',
            '最近距離m','官方地址','官方分類','官方速限','官方方向','分類待核對','速限待核對','方向待核對']
    head=''.join('<th>'+html.escape(k)+'</th>' for k in labels)
    opts=''.join('<option>'+html.escape(k)+'</option>' for k in summary['categories'])
    template='''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>神盾與 CleverMap 地點差異</title><style>
body{font:16px system-ui,sans-serif;background:#f5f7fb;color:#172033;margin:24px}h1{font-size:25px}p{line-height:1.7;max-width:1000px}
input,select,button{font:inherit;padding:9px;margin:5px;border:1px solid #bac4d5;border-radius:6px;background:white}input{width:300px}
.scroll{overflow:auto;background:white;border-radius:8px;max-height:65vh}table{border-collapse:collapse;font-size:14px;white-space:nowrap}
th{background:#e6edf7;position:sticky;top:0}th,td{padding:10px;border-bottom:1px solid #e0e6ef;text-align:left}a{color:#1355b8}.count{font-weight:bold}
</style><h1>神盾與 CleverMap 地點差異</h1>
<p>神盾 3.8.9 主庫與手機更新檔：__COUNT__ 筆；CleverMap 內建官方快照：2,501 筆。<b>距離相近只是候選，不能直接判定同一設備。</b>經常出沒點、移動式提醒與固定設備分開列出。速限 0 表示原資料未給定；方向為神盾原始角度。未將候選匯入 CleverMap。</p>
<p><a href="研究報告.md">完整研究報告</a> · <a href="地點差異總表.csv">下載差異 CSV</a> · <a href="噪音取締差異.csv">噪音取締</a> · <a href="原始解析資料.zip">全部可取得檔案的解析資料</a></p>
<div><input id="q" aria-label="搜尋" placeholder="搜尋道路、ID、原始功能標記"><select id="kind" aria-label="分類"><option value="">全部分類</option>__OPTS__</select>
<select id="tier" aria-label="比對結果"><option value="">全部距離</option><option>25公尺內候選</option><option>25–100公尺候選</option><option>100–300公尺候選</option><option>300公尺內無候選</option><option>座標異常</option></select>
<button id="anping">安平噪音</button><button id="reset">清除篩選</button></div>
<p class="count" id="count" role="status"></p><div class="scroll"><table><thead><tr>__HEAD__<th>地圖</th></tr></thead><tbody id="rows"></tbody></table></div>
<p><button id="prev">上一頁</button><span id="page"></span><button id="next">下一頁</button></p>
<script>const data=__DATA__;let page=0,filtered=data;const size=100;
const $=id=>document.getElementById(id);function draw(){const q=$('q').value.trim().toLowerCase(),k=$('kind').value,t=$('tier').value;
filtered=data.filter(r=>(!q||r.join(' ').toLowerCase().includes(q))&&(!k||r[1]===k)&&(!t||r[9]===t));page=Math.min(page,Math.max(0,Math.ceil(filtered.length/size)-1));
$('rows').replaceChildren();for(const r of filtered.slice(page*size,(page+1)*size)){const tr=document.createElement('tr');for(const v of r){const td=document.createElement('td');td.textContent=typeof v==='boolean'?(v?'待核對':''):v;tr.append(td)}
const td=document.createElement('td'),a=document.createElement('a');a.textContent='查看座標';a.href='https://www.google.com/maps/search/?api=1&query='+encodeURIComponent(r[4]+','+r[5]);a.target='_blank';a.rel='noopener';td.append(a);tr.append(td);$('rows').append(tr)}
$('count').textContent='符合 '+filtered.length+' 筆／全部 '+data.length+' 筆';$('page').textContent=(page+1)+' / '+Math.max(1,Math.ceil(filtered.length/size));$('prev').disabled=page===0;$('next').disabled=(page+1)*size>=filtered.length;}
for(const id of ['q','kind','tier'])$(id).addEventListener('input',()=>{page=0;draw()});$('prev').onclick=()=>{page--;draw()};$('next').onclick=()=>{page++;draw()};
$('anping').onclick=()=>{$('q').value='安平';$('kind').value='噪音取締';$('tier').value='';page=0;draw()};$('reset').onclick=()=>{$('q').value='';$('kind').value='';$('tier').value='';page=0;draw()};draw();</script></html>'''
    page=template.replace('__COUNT__',str(len(rows))).replace('__OPTS__',opts).replace('__HEAD__',head).replace('__DATA__',packed)
    (out/'查看地點差異.html').write_text(page,encoding='utf8')

if __name__=='__main__':main()

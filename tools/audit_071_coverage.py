"""Read-only coverage research; proximity counts never assert device identity."""
import csv, hashlib, io, json, math, re
from collections import Counter, defaultdict
from pathlib import Path

root=Path(__file__).resolve().parents[1]
work=root/'work/route-enhancements/research-20261109'
public=work/'public-data'
cities=['臺北市','新北市','桃園市','臺中市','臺南市','高雄市','基隆市','新竹市','嘉義市','新竹縣','苗栗縣','彰化縣','南投縣','雲林縣','嘉義縣','屏東縣','宜蘭縣','花蓮縣','臺東縣','澎湖縣','金門縣','連江縣']
records=list(csv.DictReader((work/'bundled-records.tsv').open(encoding='utf-8'),delimiter='\t'))
def norm(s):return s.replace('台','臺').replace(' ','')
bycity={c:Counter() for c in cities}
unassigned=[]
for r in records:
    city=next((c for c in cities if c in norm(r['address'])),None)
    if city:bycity[city][r['kind']]+=1
    else:unassigned.append(r['id'])
def decode(path):
    data=path.read_bytes()
    for enc in ['utf-8-sig','cp950','utf-16']:
        try:return data,data.decode(enc),enc
        except UnicodeError:pass
    raise ValueError(path)
def distance(lat,lon,r):
    return 111195.08*math.hypot(lat-float(r['lat']),(lon-float(r['lon']))*math.cos(math.radians(lat)))
audits=[]
for path in sorted(public.glob('*.csv')):
    data,text,encoding=decode(path)
    rows=list(csv.DictReader(io.StringIO(text)))
    fields=list(rows[0]) if rows else []
    latkey=next((k for k in fields if k in ['緯度','座標緯度','Latitude']),None)
    lonkey=next((k for k in fields if k in ['經度','座標經度','Longitude']),None)
    compared=[];badcoords=[];reversed_axes=[]
    for number,row in enumerate(rows,1):
        if not latkey or not lonkey:continue
        try:
            lat,lon=float(row[latkey]),float(row[lonkey])
            if 117<lat<123 and 21<lon<27:
                lat,lon=lon,lat
                reversed_axes.append(number)
            if not (21<lat<27 and 117<lon<123):raise ValueError('Outside Taiwan bounds')
        except ValueError:
            badcoords.append(number);continue
        nearest=min(records,key=lambda r:distance(lat,lon,r))
        tech=min((r for r in records if r['kind']=='TECHNOLOGY'),key=lambda r:distance(lat,lon,r))
        compared.append({'row':number,'record':row,'nearestAnyMeters':round(distance(lat,lon,nearest),2),'nearestAnyId':nearest['id'],'nearestAnyKind':nearest['kind'],'nearestTechnologyMeters':round(distance(lat,lon,tech),2),'nearestTechnologyId':tech['id']})
    audit={'file':path.name,'sha256':hashlib.sha256(data).hexdigest(),'encoding':encoding,'rows':len(rows),'fields':fields,'coordinateRows':len(compared),'invalidCoordinateRows':badcoords,'reversedCoordinateHeaderRows':reversed_axes,'withoutAnyRecordWithin30m':sum(r['nearestAnyMeters']>30 for r in compared),'withoutTechnologyRecordWithin30m':sum(r['nearestTechnologyMeters']>30 for r in compared),'coordinateComparison':compared}
    if 'tainan-noise' in path.name:audit['anpingRoadRows']=[r for r in rows if '安平路' in str(r)]
    (public/(path.stem+'.coverage.json')).write_text(json.dumps(audit,ensure_ascii=False,indent=2),encoding='utf-8')
    audits.append({k:v for k,v in audit.items() if k!='coordinateComparison'})
out={'scope':'bundled 0.7 public source records; not unique devices or current operational status','counts':dict(Counter(r['kind'] for r in records)),'total':len(records),'byCity':bycity,'unassigned':unassigned,'noiseKeywordRecords':[r for r in records if re.search('聲音照相|噪音',r['address']+r['description'])],'anpingRoadRecords':[r for r in records if '安平路' in r['address']],'publicAudits':audits}
(work/'coverage-audit.json').write_text(json.dumps(out,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({'total':len(records),'counts':out['counts'],'byCity':bycity,'noiseRecords':len(out['noiseKeywordRecords']),'publicSources':[{k:a[k] for k in ['file','rows','coordinateRows','withoutAnyRecordWithin30m','withoutTechnologyRecordWithin30m']} for a in audits]},ensure_ascii=False,indent=2))

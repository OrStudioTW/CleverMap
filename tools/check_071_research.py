"""Check report navigation, evidence consistency and untouched product sources."""
from pathlib import Path
import hashlib,json,re,zipfile
root=Path(__file__).resolve().parents[1]
work=root/'work/route-enhancements/research-20261109'
files=[root/'docs/route-enhancements-field-research-2026-11-09.md',*(root/'docs/research').glob('*-2026-11-09.md')]
missing=[];local_count=0
for p in files:
    for target in re.findall(r'\]\(([^)]+)\)',p.read_text(encoding='utf-8')):
        if target.startswith(('http:','https:','#')):continue
        local_count+=1
        if not (p.parent/target.split('#')[0]).exists():missing.append([str(p.relative_to(root)),target])
assert local_count>25,(local_count,'Link parser found too few targets')
assert not missing,missing
with zipfile.ZipFile(root/'dist/0.7.0-prototype/CleverMap-0.7.0-prototype-source.zip') as z:
    paths=[n for n in z.namelist() if n.startswith('app/src/') or n=='app/build.gradle']
    changed=[n for n in paths if (root/n).read_bytes()!=z.read(n)]
assert not changed,changed
coverage=json.loads((work/'coverage-audit.json').read_text(encoding='utf-8'))
registry=json.loads((work/'county-source-registry.json').read_text(encoding='utf-8'))
assert len(registry['cities'])==22
assert coverage['total']==2501 and not coverage['noiseKeywordRecords']
fresh={a['file']:a for a in coverage['publicAudits']}
keys=['hsinchu-city-tech.csv','miaoli-tech.csv','chiayi-county-tech.csv','yunlin-tech-august.csv']
assert sum(fresh[k]['coordinateRows'] for k in keys)==88
assert sum(fresh[k]['withoutAnyRecordWithin30m'] for k in keys)==55
device=json.loads((work/'device/result.json').read_text(encoding='utf-8'))
assert device['restoration']['voiceAlertsRestoredFalse']
assert device['runs'][1]['actualLocaleNullChecks']==12
assert device['runs'][1]['localEngineNullChecks']==12
assert device['runs'][1]['ownSubmissions']==0
results={'files':[str(p.relative_to(root)) for p in files],'localLinksChecked':local_count,'missingLocalLinks':missing,'productionFilesMatched':len(paths),'productionDifferences':changed,'countyRows':22,'newCoordinateRecords':88,'withoutAnyBundledRecordWithin30m':55,'deviceRestorationChecked':True}
(work/'report-checks.json').write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps(results,ensure_ascii=False,indent=2))

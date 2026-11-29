"""Build the prototype catalog from preserved real APK records and a verified live delta."""
from pathlib import Path
import gzip,hashlib,json,struct

root=Path(__file__).resolve().parents[1]
base_path=root/'work/aegis-location-audit/decoded/pcam_a.txt.json'
delta_path=root/'work/aegis-primary-prototype/endpoint-history/response-http.json'
base=json.loads(base_path.read_text(encoding='utf8'));delta=json.loads(delta_path.read_text(encoding='utf8'))
cursor=max(r['o'] for r in base);rows={r['a']:r for r in base}
assert len(rows)==len(base) and len(delta)==55

def encode(rows,high):
    text=json.dumps(dict(base=cursor,cursor=high,checkedAt=0,rows=list(rows.values())),ensure_ascii=False,separators=(',',':')).encode()
    assert len(text)<8*1024*1024
    return struct.pack('>II',0x41454731,len(text))+hashlib.sha256(text).digest()+gzip.compress(text,mtime=0)

fixtures=root/'app/src/test/resources';fixtures.mkdir(exist_ok=True)
(fixtures/'aegis-base.bin').write_bytes(encode(rows,cursor))
for r in sorted(delta,key=lambda r:r['o']):
    assert r['o']>cursor;rows[r['a']]=r
high=max(r['o'] for r in delta)
out=root/'app/src/main/assets/aegis-catalog.bin';out.write_bytes(encode(rows,high))
(fixtures/'aegis-response.txt').write_bytes((root/'work/aegis-primary-prototype/endpoint-history/response-http.raw').read_bytes())
manifest=dict(version='0.7.5-prototype',providerApp='tw.com.ainvest.outpack3.8.9/code245',baseSequence=cursor,cursor=high,
    rawRecords=len(rows),active=sum(r['d']>0 for r in rows.values()),deleted=sum(r['d']==0 for r in rows.values()),
    snapshotSha256=hashlib.sha256(out.read_bytes()).hexdigest(),sourceBaseSha256=hashlib.sha256(base_path.read_bytes()).hexdigest(),
    sourceDeltaSha256=hashlib.sha256(delta_path.read_bytes()).hexdigest(),officialDataChanged=False,
    note='Prototype snapshot; source includes mobile/frequent/deleted/landmark/CCTV records. Only mapped enforcement is shown.')
(root/'app/src/main/assets/aegis-source.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
print(json.dumps(manifest,ensure_ascii=False))

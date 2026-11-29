"""Package validated original geometry for on-device candidate queries, never survey certification."""
from pathlib import Path
import gzip,hashlib,importlib.util,json,sys
R=Path(__file__).resolve().parents[1];B=R/'work/height-runtime-20261118/export';M=R/'work/height-evidence-phase5-20261118/model'
sp=importlib.util.spec_from_file_location('mesh',R/'tools/road_height_associations.py');m=importlib.util.module_from_spec(sp);sp.loader.exec_module(m)
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def main():
 B.mkdir(parents=True,exist_ok=True)
 mesh=m.Mesh(M,partial_edges=False);assert mesh.raw_attributes_checked
 layer=m.load(M/'layer-before.json');areas=[];ids={};triangles=[]
 for triangle in mesh.tri:
  a=triangle['feature']['attributes'];identity=a['AREAID']
  if identity not in ids:
   ids[identity]=len(areas);areas.append(dict(id=identity,structure=a['ROADSTRUCT'],lineIds=sorted(set(a['LINEID'].split(';'))),heightError=None))
  entry=areas[ids[identity]];assert entry['structure']==a['ROADSTRUCT']
  entry['lineIds']=sorted(set(entry['lineIds'])|set(a['LINEID'].split(';')))
  triangles.append([ids[identity],*[v for point in triangle['p'] for v in point]])
 provider=m.load(R/'work/height-evidence-phase5-20261118/provider/aegis-nearby-current.json');rows={r['a']:r for r in provider['rows']}
 associations=m.load(R/'work/height-evidence-phase7-20261118/associations-schema4.json');bindings=[]
 for row in associations['records']:
  if not row.get('association'):continue
  source=rows[row['id']];assert row['association'] in ids
  latitude,longitude=float(source['g']),float(source['f']);assert 20<=latitude<=27 and 117<=longitude<=123
  bindings.append(dict(cameraId=row['id'],areaId=row['association'],latitude=latitude,longitude=longitude,physicalVerified=False))
 assert len(bindings)==5 and len(triangles)>20000
 payload=dict(schema=1,modelVersion=layer['version'],reference=[121.537,25.05],scale=[100800,110800],declaredVerticalWkid=5773,
  actualDatumVerified=False,qualityVerified=False,coverageComplete=False,publicationCoherent=False,areas=areas,triangles=triangles,bindings=bindings)
 raw=json.dumps(payload,ensure_ascii=False,separators=(',',':'),allow_nan=False).encode('utf-8');assert len(raw)<=12*1024*1024
 (B/'road-height-model.json').write_bytes(raw);(B/'road-height-model.json.gz').write_bytes(gzip.compress(raw,mtime=0))
 unpacked=json.loads(gzip.decompress((B/'road-height-model.json.gz').read_bytes()));assert unpacked==payload
 for original,packed in zip(mesh.tri,unpacked['triangles']):
  assert areas[packed[0]]['id']==original['feature']['attributes']['AREAID']
  assert packed[1:]==[v for point in original['p'] for v in point]
 sources=[p for p in M.iterdir() if p.suffix in ['.json','.bin']]+[R/'tools/road_height_associations.py',R/'work/height-evidence-phase5-20261118/provider/aegis-nearby-current.json',R/'work/height-evidence-phase7-20261118/associations-schema4.json']
 audit=dict(areas=len(areas),triangles=len(triangles),geometricBindings=len(bindings),physicalBindings=0,rawAttributesVerified=True,allExportedTrianglesEqual=True,
  decodedFeatures=len(mesh.features),sourceTriangles=sum(f['triangles'] for f in mesh.features),projectedDegenerateTrianglesExcluded=sum(f['triangles'] for f in mesh.features)-len(triangles),rawBytes=len(raw),packedBytes=(B/'road-height-model.json.gz').stat().st_size,packedSha256=sha(B/'road-height-model.json.gz'),
  modelVersion=layer['version'],partialCoverage=True,actualDatumVerified=False,qualityVerified=False,heightExclusionEnabled=False,
  sourceHashes={p.relative_to(R).as_posix():sha(p) for p in sorted(sources)})
 (B/'audit.json').write_text(json.dumps(audit,ensure_ascii=False,indent=2),encoding='utf-8')
 print(json.dumps({k:v for k,v in audit.items() if k!='sourceHashes'}))
if __name__=='__main__':main()

"""Verify model identity in one immutable public export; never binds a camera to a road."""
from pathlib import Path
import argparse,collections,hashlib,json,struct

def sha(path):return hashlib.sha256(path.read_bytes()).hexdigest()
def read_glb(path):
    raw=path.read_bytes();magic,version,length=struct.unpack_from('<4sII',raw)
    assert magic==b'glTF' and version==2 and length==len(raw)
    at=12;chunks={}
    while at<len(raw):
        size,kind=struct.unpack_from('<II',raw,at);at+=8
        assert at+size<=len(raw) and kind not in chunks
        chunks[kind]=raw[at:at+size];at+=size
    header=json.loads(chunks[0x4E4F534A]);binary=chunks[0x004E4942]
    def view(index):
        v=header['bufferViews'][index];assert v.get('buffer',0)==0
        start=v.get('byteOffset',0);end=start+v['byteLength'];assert end<=len(binary)
        return binary[start:end]
    tables=header['extensions']['EXT_structural_metadata']['propertyTables'];assert len(tables)==1
    table=tables[0];count=table['count'];assert 0<count<=10000
    rows=[{} for _ in range(count)]
    for name,p in table['properties'].items():
        values=view(p['values']);offsets=view(p['stringOffsets'])
        assert p.get('stringOffsetType','UINT32')=='UINT32' and len(offsets)==4*(count+1)
        offsets=struct.unpack('<'+'I'*(count+1),offsets)
        assert offsets[0]==0 and offsets[-1]<=len(values) and list(offsets)==sorted(offsets)
        for i in range(count):rows[i][name]=values[offsets[i]:offsets[i+1]].decode('utf-8')
    local_ids=set()
    for mesh in header['meshes']:
        for primitive in mesh['primitives']:
            accessor=header['accessors'][primitive['attributes']['_FEATURE_ID_0']]
            assert accessor['componentType']==5126 and accessor['type']=='SCALAR'
            data=view(accessor['bufferView']);stride=header['bufferViews'][accessor['bufferView']].get('byteStride',4)
            for i in range(accessor['count']):
                n=struct.unpack_from('<f',data,accessor.get('byteOffset',0)+i*stride)[0]
                assert n.is_integer() and 0<=n<count;local_ids.add(int(n))
    assert local_ids==set(range(count))
    return rows,sorted(local_ids)

def verify(i3s,glb,layer):
    metadata=json.loads(layer.read_text(encoding='utf-8-sig'))
    rows=json.loads(i3s.read_text(encoding='utf-8-sig'));attrs=[r['attributes'] for r in rows]
    assert all(r['id']==r['attributes']['OBJECTID'] for r in rows)
    assert len({a['OBJECTID'] for a in attrs})==len(attrs)
    by_area={a['AREAID']:a for a in attrs};assert len(by_area)==len(rows)
    glb_rows,ids=read_glb(glb);joins=[]
    assert len({a['AREAID'] for a in glb_rows})==len(glb_rows)
    for i,a in enumerate(glb_rows):
        b=by_area[a['AREAID']]
        assert a=={k:v for k,v in b.items() if k!='OBJECTID'},a['AREAID']
        joins.append(dict(areaID=a['AREAID'],i3sObjectID=b['OBJECTID'],glbLocalFeature=i))
    tokens=collections.defaultdict(set)
    for a in attrs:
        for token in a['LINEID'].split(';'):tokens[token].add(a['AREAID'])
    return dict(scope='This exact cached export only; not stability across revisions',
        service='https://i3s.nlsc.gov.tw/road/i3s/SceneServer/layers/0',
        i3sFeatures=len(rows),glbFeatures=len(glb_rows),joinedAreas=joins,allAttributesEqual=True,
        glbLocalFeatureIDs=ids,distinctLineTokens=len(tokens),
        serviceVersion=metadata['version'],formatVersion=metadata['store']['version'],declaredSpatialReference=metadata['spatialReference'],
        sharedLineTokens={k:sorted(v) for k,v in tokens.items() if len(v)>1},
        minLineTokens=min(len(a['LINEID'].split(';')) for a in attrs),
        maxLineTokens=max(len(a['LINEID'].split(';')) for a in attrs),
        artifactHashes={i3s.name:sha(i3s),glb.name:sha(glb),layer.name:sha(layer)},
        externalCameraBindings=0,actualVerticalDatumVerified=False,
        revision='No authoritative per-feature elevation or model revision is exposed in these attributes',
        bindingRule='Scope AREAID to service and verified export fingerprints. OID and GLB feature index are format-local. A matching road name or XY containment does not bind an enforcement point.')

if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('--model',type=Path,required=True);p.add_argument('--layer',type=Path,required=True);p.add_argument('--output',type=Path,required=True);a=p.parse_args()
    result=verify(a.model/'decoded-features.json',a.model/'independent-road.glb',a.layer)
    a.output.parent.mkdir(parents=True,exist_ok=True);a.output.write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps({k:result[k] for k in ['i3sFeatures','glbFeatures','distinctLineTokens','minLineTokens','maxLineTokens','externalCameraBindings','actualVerticalDatumVerified']}))

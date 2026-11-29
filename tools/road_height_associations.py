"""Ordered public approach surface audit. Radius is a hypothesis, never an accuracy certificate."""
from pathlib import Path
import argparse,collections,hashlib,json,math,struct
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
REF=(121.537,25.05)
def xy(lon,lat):return ((lon-REF[0])*100800,(lat-REF[1])*110800)
def segdist(p,a,b):
 dx=b[0]-a[0];dy=b[1]-a[1];u=max(0,min(1,((p[0]-a[0])*dx+(p[1]-a[1])*dy)/max(1e-20,dx*dx+dy*dy)))
 return math.hypot(p[0]-a[0]-u*dx,p[1]-a[1]-u*dy)
def bary(p,t):
 a,b,c=t;den=(b[1]-c[1])*(a[0]-c[0])+(c[0]-b[0])*(a[1]-c[1])
 if abs(den)<1e-8:return None
 u=((b[1]-c[1])*(p[0]-c[0])+(c[0]-b[0])*(p[1]-c[1]))/den;v=((c[1]-a[1])*(p[0]-c[0])+(a[0]-c[0])*(p[1]-c[1]))/den
 return (u,v,1-u-v)
def window(points,length=100):
 out=[points[-1]];total=0
 for a,b in zip(reversed(points[:-1]),reversed(points[1:])):
  d=math.dist(xy(a[1],a[0]),xy(b[1],b[0]))
  if total+d>=length:
   f=(length-total)/d;out.append([b[k]+(a[k]-b[k])*f for k in range(2)]);return list(reversed(out)),True
  out.append(a);total+=d
 return list(reversed(out)),False
def dense(points,spacing=2):
 out=[]
 for a,b in zip(points,points[1:]):
  n=max(1,math.ceil(math.dist(xy(a[1],a[0]),xy(b[1],b[0]))/spacing))
  out.extend([[a[k]+(b[k]-a[k])*i/n for k in range(2)] for i in range(n)])
 return out+[points[-1]]
def attributes(raw,schema,expected):
 if len(raw)<4:raise ValueError('Incomplete source attribute')
 count=struct.unpack_from('<I',raw)[0]
 if count!=expected:raise ValueError('Attribute/mesh feature count differs')
 kind=schema['attributeValues']['valueType']
 if kind=='Oid32':
  if len(raw)!=4+4*count:raise ValueError('Invalid source OID length')
  return list(struct.unpack_from('<'+'I'*count,raw,4))
 if kind!='String' or len(raw)<8+4*count:raise ValueError('Unsupported or incomplete source attribute')
 total=struct.unpack_from('<I',raw,4)[0];sizes=struct.unpack_from('<'+'I'*count,raw,8);at=8+4*count
 if len(raw)!=at+total or sum(sizes)!=total:raise ValueError('Invalid source string lengths')
 values=[]
 for size in sizes:values.append(raw[at:at+size].rstrip(b'\0').decode('utf-8'));at+=size
 return values

def matches_level(structure,level):
 structures=set(structure.split(';'))
 return bool(structures) and structures<={'1','4'} if level=='UPPER' else structures=={'0'} if level=='LOWER' else False

def partial_shared_edge(a,b,c,d,tolerance=.0001):
 """Positive 3D collinear overlap, allowing only small export-roundoff, never XY-only contact."""
 u=tuple(b[k]-a[k] for k in range(3));length2=sum(v*v for v in u)
 if length2<tolerance*tolerance:return False
 parameters=[]
 for p in [c,d]:
  v=tuple(p[k]-a[k] for k in range(3));t=sum(v[k]*u[k] for k in range(3))/length2
  if sum((v[k]-t*u[k])**2 for k in range(3))>tolerance*tolerance:return False
  parameters.append(t)
 return (min(1,max(parameters))-max(0,min(parameters)))*math.sqrt(length2)>tolerance

def association_diagnostics(ordered,level,proposals):
 radii={}
 for radius,eligible in zip(['1','3','5'],proposals):
  diagnostic=ordered[radius]['diagnostics'];spatial=sorted(a for a,s in diagnostic['endpointSpatialAreas'].items() if matches_level(s,level))
  if level is None:reason='SOURCE_LEVEL_UNKNOWN'
  elif len(eligible)>1:reason='MULTIPLE_CONNECTED_LEVEL_ENDPOINTS'
  elif len(eligible)==1:reason='SINGLE_CONNECTED_LEVEL_ENDPOINT'
  elif not spatial:reason='NO_SPATIAL_LEVEL_ENDPOINT'
  elif diagnostic['firstUncoveredSample'] is not None:reason='NO_SPATIAL_PATH_COVERAGE'
  else:reason='LOCAL_LEVEL_CONNECTIVITY_UNSUPPORTED'
  radii[radius]=dict(reason=reason,spatialLevelEndpoints=spatial,connectedLevelEndpoints=eligible)
 if level is None:consensus='SOURCE_LEVEL_UNKNOWN'
 elif any(len(p)>1 for p in proposals):consensus='MULTIPLE_LEVEL_ENDPOINTS'
 elif any(not p for p in proposals):consensus='SOME_RADII_UNSUPPORTED'
 elif not all(p==proposals[0] for p in proposals):consensus='RADIUS_DISAGREEMENT'
 else:consensus='CONSISTENT_GEOMETRY'
 return dict(consensus=consensus,radii=radii,numericalSupportOnly=True)
class Mesh:
 def __init__(self,model,partial_edges=True):
  self.features=load(model/'decoded-features.json');by_id={(f['node'],f['id']):f for f in self.features};self.tri=[];self.grid=collections.defaultdict(set);self.edge=collections.defaultdict(set)
  if len(by_id)!=len(self.features):raise ValueError('Duplicate decoded model identity')
  schema=load(model/'layer-before.json').get('attributeStorageInfo',[]);self.raw_attributes_checked=bool(schema)
  for node in load(model/'coverage.json')['leaves']:
   raw=(model/f'geometry{node}.bin').read_bytes();count,features=struct.unpack_from('<II',raw);origin=load(model/f'node{node}.json')['mbs']
   if count%3 or len(raw)!=8+44*count+16*features:raise ValueError('Invalid source geometry length')
   vertices=[tuple(v[k]+origin[k] for k in range(3)) for v in struct.iter_unpack('<fff',raw[8:8+12*count])];ids=struct.unpack_from('<'+'Q'*features,raw,8+44*count);ranges=struct.iter_unpack('<II',raw[8+44*count+8*features:])
   source={s['name']:attributes((model/f'attribute{node}-{s["key"]}.bin').read_bytes(),s,features) for s in schema}
   if schema:
    if not {'OBJECTID','AREAID','ROADSTRUCT'}<=set(source) or list(ids)!=source['OBJECTID']:raise ValueError('Source object identities disagree')
    for j,fid in enumerate(ids):
     decoded=by_id.get((node,fid))
     if decoded is None or any(decoded['attributes'].get(key)!=values[j] for key,values in source.items()):raise ValueError('Decoded model attributes disagree with source binary')
   covered=[]
   for fid,(start,end) in zip(ids,ranges):
    if not 0<=start<=end<count//3:raise ValueError('Invalid source face range')
    covered.extend(range(start,end+1))
    for i in range(start,end+1):
     vv=vertices[3*i:3*i+3];t=[(*xy(v[0],v[1]),v[2]) for v in vv]
     if bary((0,0),t) is None:continue
     index=len(self.tri);self.tri.append(dict(p=t,feature=by_id[(node,fid)]))
     for gx in range(math.floor(min(v[0] for v in t)/10),math.floor(max(v[0] for v in t)/10)+1):
      for gy in range(math.floor(min(v[1] for v in t)/10),math.floor(max(v[1] for v in t)/10)+1):self.grid[gx,gy].add(index)
     # Tight quantization only provides observed mesh continuity, not a road-accuracy bound.
     q=[tuple(round(v[k]/.002) for k in range(3)) for v in t]
     for a,b in zip(q,q[1:]+q[:1]):self.edge[tuple(sorted((a,b)))].add(index)
   if sorted(covered)!=list(range(count//3)):raise ValueError('Overlapping or incomplete source face coverage')
  self.adj=collections.defaultdict(set)
  for faces in self.edge.values():
   if len(faces)>1:
    for a in faces:self.adj[a].update(faces-{a})
  # Nonconforming triangulations can split one side of a shared boundary into several edges.
  # Index only edges without an existing full-edge mate, then verify actual 3D collinearity.
  boundary=[];buckets=collections.defaultdict(set);added=set();tolerance=.0001
  for i,tri in enumerate(self.tri if partial_edges else []):
   points=tri['p'];q=[tuple(round(p[k]/.002) for k in range(3)) for p in points]
   for n,(a,b) in enumerate(zip(points,points[1:]+points[:1])):
    key=tuple(sorted((q[n],q[(n+1)%3])))
    if len(self.edge[key])!=1:continue
    cells=[(x,y,z) for x in range(math.floor((min(a[0],b[0])-tolerance)/5),math.floor((max(a[0],b[0])+tolerance)/5)+1)
     for y in range(math.floor((min(a[1],b[1])-tolerance)/5),math.floor((max(a[1],b[1])+tolerance)/5)+1)
     for z in range(math.floor((min(a[2],b[2])-tolerance)/5),math.floor((max(a[2],b[2])+tolerance)/5)+1)]
    pool=set()
    for cell in cells:pool.update(buckets[cell])
    for j in pool:
     other,c,d=boundary[j]
     if other==i or other in self.adj[i]:continue
     if partial_shared_edge(a,b,c,d,tolerance):self.adj[i].add(other);self.adj[other].add(i);added.add(tuple(sorted((i,other))))
    index=len(boundary);boundary.append((i,a,b))
    for cell in cells:buckets[cell].add(index)
  self.partial_edge_adjacencies=len(added)
  self.components={};cid=0
  for i in range(len(self.tri)):
   if i in self.components:continue
   q=[i];self.components[i]=cid
   while q:
    for j in self.adj[q.pop()]:
     if j not in self.components:self.components[j]=cid;q.append(j)
   cid+=1
 def corridor(self,a,b,radius):
  a=xy(a[1],a[0]);b=xy(b[1],b[0]);pool=set();out=set()
  for x in range(math.floor((min(a[0],b[0])-radius)/10),math.floor((max(a[0],b[0])+radius)/10)+1):
   for y in range(math.floor((min(a[1],b[1])-radius)/10),math.floor((max(a[1],b[1])+radius)/10)+1):pool.update(self.grid[x,y])
  def intersects(c,d):
   def cross(p,q,r):return (q[0]-p[0])*(r[1]-p[1])-(q[1]-p[1])*(r[0]-p[0])
   return cross(a,b,c)*cross(a,b,d)<=0 and cross(c,d,a)*cross(c,d,b)<=0 and max(min(a[0],b[0]),min(c[0],d[0]))<=min(max(a[0],b[0]),max(c[0],d[0]))+1e-9 and max(min(a[1],b[1]),min(c[1],d[1]))<=min(max(a[1],b[1]),max(c[1],d[1]))+1e-9
  for i in pool:
   t=self.tri[i]['p'];aa=bary(a,t);bb=bary(b,t)
   if aa and min(aa)>=-1e-7 or bb and min(bb)>=-1e-7:out.add(i);continue
   for c,d in zip(t,t[1:]+t[:1]):
    if intersects(c,d) or min(segdist(a,c,d),segdist(b,c,d),segdist(c,a,b),segdist(d,a,b))<=radius+1e-7:out.add(i);break
  return out
 def ordered(self,points,radius):
  points=dense(points);samples=[set(self.candidates(p,radius)) for p in points];reachable=samples[0];counts=[len(reachable)]
  surface=lambda ids:sum(set(self.tri[t]['feature']['attributes']['ROADSTRUCT'].split(';'))=={'0'} for t in ids)
  surface_counts=[surface(reachable)]
  for a,b,target in zip(points,points[1:],samples[1:]):
   allowed=self.corridor(a,b,radius);front=list(reachable&allowed);reached=set(front)
   while front:
    for t in self.adj[front.pop()]&allowed:
     if t not in reached:reached.add(t);front.append(t)
   reachable=reached&target;counts.append(len(reachable));surface_counts.append(surface(reachable))
  areas={}
  for t in reachable:
   feature=self.tri[t]['feature'];key=feature['attributes']['AREAID'];entry=areas.setdefault(key,dict(structure=feature['attributes']['ROADSTRUCT'],triangles=[],zmin=1e30,zmax=-1e30))
   entry['triangles'].append(t);entry['zmin']=min(entry['zmin'],*(p[2] for p in self.tri[t]['p']));entry['zmax']=max(entry['zmax'],*(p[2] for p in self.tri[t]['p']))
  diagnostics=dict(sampleCount=len(points),firstUncoveredSample=next((i for i,s in enumerate(samples) if not s),None),
   firstDisconnectedSample=next((i for i,c in enumerate(counts) if not c),None),
   firstLostPureSurfaceSample=next((i for i in range(1,len(surface_counts)) if surface_counts[i-1] and not surface_counts[i]),None),
   endpointSpatialAreas={self.tri[t]['feature']['attributes']['AREAID']:self.tri[t]['feature']['attributes']['ROADSTRUCT'] for t in sorted(samples[-1])})
  return dict(reachableCounts=counts,endAreas=areas,anyWholePath=bool(reachable),diagnostics=diagnostics,method='Ordered samples; transitions must share a 3D mesh edge within each local XY segment corridor. Global connectivity alone is insufficient.')
 def candidates(self,point,radius):
  p=xy(point[1],point[0]);pool=set();out=[]
  for x in range(math.floor((p[0]-radius)/10),math.floor((p[0]+radius)/10)+1):
   for y in range(math.floor((p[1]-radius)/10),math.floor((p[1]+radius)/10)+1):pool.update(self.grid[x,y])
  for i in pool:
   t=self.tri[i]['p'];weights=bary(p,t)
   inside=weights is not None and min(weights)>=-1e-7
   if not inside and min(segdist(p,a,b) for a,b in zip(t,t[1:]+t[:1]))>radius:continue
   out.append(i)
  return out
 def profile(self,points,radius):
  samples=[self.candidates(p,radius) for p in dense(points)];shared=set.intersection(*[{self.components[t] for t in s} for s in samples]) if samples else set()
  areas=set.intersection(*[{self.tri[t]['feature']['attributes']['AREAID'] for t in s} for s in samples]) if samples else set()
  return dict(total=len(samples),covered=sum(bool(s) for s in samples),multipleFaces=sum(len({self.tri[t]['feature']['attributes']['AREAID'] for t in s})>1 for s in samples),shared3DEdgeComponents=sorted(shared),sameAreaForAllSamples=sorted(areas),allSampleAreas=sorted({self.tri[t]['feature']['attributes']['AREAID'] for s in samples for t in s}),
    endpoint=[dict(area=self.tri[t]['feature']['attributes']['AREAID'],structure=self.tri[t]['feature']['attributes']['ROADSTRUCT'],zmin=min(p[2] for p in self.tri[t]['p']),zmax=max(p[2] for p in self.tri[t]['p']),component=self.components[t]) for t in samples[-1]])

def associate(model,cameras,partial_edges=True):
 coverage=load(model/'coverage.json')
 if coverage.get('pending')!=[] or not coverage.get('beforeAfterEqual'):raise ValueError('Incomplete index collection')
 before=load(model/'layer-before.json');after=load(model/'layer-after.json')
 if before!=after or coverage['serviceVersion']!=before['version']:raise ValueError('Changed publisher snapshot')
 mesh=Mesh(model,partial_edges);state=load(cameras);records=[];fingerprints={}
 for name in ['coverage.json','layer-before.json','decoded-features.json']:
  fingerprints[name]=hashlib.sha256((model/name).read_bytes()).hexdigest()
 for node in coverage['leaves']:
  for name in [f'node{node}.json',f'geometry{node}.bin']+[f'attribute{node}-{s["key"]}.bin' for s in before['attributeStorageInfo']]:
   fingerprints[name]=hashlib.sha256((model/name).read_bytes()).hexdigest()
 model_hash=hashlib.sha256(json.dumps(fingerprints,sort_keys=True).encode()).hexdigest()
 seen=set()
 for c in state['rows']:
  if not isinstance(c.get('a'),str) or c['a'] in seen:raise ValueError('Missing or duplicate source identity')
  seen.add(c['a'])
  try:
   points=[[float(v) for v in pair.split(',')] for pair in c['j'].split('@')]
   if len(points)<2 or len(points)>20000 or any(len(p)!=2 or not all(math.isfinite(v) for v in p) or not 20<=p[0]<=27 or not 117<=p[1]<=123 for p in points):raise ValueError()
   if not all(isinstance(c[k],(int,float)) and math.isfinite(c[k]) for k in ['f','g']) or not 20<=c['g']<=27 or not 117<=c['f']<=123:raise ValueError()
   last,full=window(points);flags=set(str(c.get('m','')).split(';'))
   endpoint_gap=math.dist(xy(c['f'],c['g']),xy(points[-1][1],points[-1][0]))
   if endpoint_gap>10 or not full:raise ValueError()
  except (KeyError,ValueError,TypeError):records.append(dict(id=c.get('a'),status='INVALID_SOURCE_PATH',liveKeep=True));continue
  ordered={str(r):mesh.ordered(last,r) for r in [0,1,3,5,10]}
  level='UPPER' if 'AEA' in flags and 'AEB' not in flags else 'LOWER' if 'AEB' in flags and 'AEA' not in flags else None
  proposals=[]
  for radius in ['1','3','5']:
   eligible=[]
   for area,a in ordered[radius]['endAreas'].items():
    if matches_level(a['structure'],level):eligible.append(area)
   proposals.append(sorted(eligible))
  unique=level is not None and all(len(p)==1 for p in proposals) and proposals[0]==proposals[1]==proposals[2]
  row_hash=hashlib.sha256(json.dumps({k:c.get(k) for k in ['a','d','f','g','h','j','m']},sort_keys=True,separators=(',',':')).encode()).hexdigest()
  records.append(dict(id=c['a'],status='CORROBORATED_GEOMETRY' if unique else 'UNKNOWN',sourceLevel=level,
   association=proposals[0][0] if unique else None,sourceFingerprint=row_hash,sourceEndGapMeters=endpoint_gap,
   ordered=ordered,eligibleByRadius=dict(zip(['1','3','5'],proposals)),associationDiagnostics=association_diagnostics(ordered,level,proposals),radiiAreSensitivityHypotheses=True,
   actualDatumVerified=False,perFeatureErrorCertified=False,physicalBindingConfirmed=False,liveKeep=True))
 return dict(schema=4,serviceVersion=coverage['serviceVersion'],declaredReference=before['spatialReference'],
  modelAttributesComparedToRaw=mesh.raw_attributes_checked,
  topologyPolicy=dict(partialEdgesEnabled=partial_edges,fullEdgeQuantizationMeters=.002,partialEdgeCollinearityToleranceMeters=.0001,minSharedSegmentMeters=.0001,partialEdgeAdjacencies=mesh.partial_edge_adjacencies,numericalToleranceIsNotAccuracy=True),
  sourceCursor=state.get('cursor'),sourceFileSha256=hashlib.sha256(cameras.read_bytes()).hexdigest(),
  modelFingerprint=model_hash,modelFiles=fingerprints,coverage=coverage['scope'],
  records=records,geometricAssociations=sum(r.get('association') is not None for r in records),
  physicalBindingsConfirmed=0,heightExclusionEnabled=False,
  limitations=['Local ordered 3D mesh connectivity is tested; global connectivity is insufficient.',
   'Source flags corroborate reported context; they do not certify a physical road elevation.',
   'Stored source path orientation is not a device-to-route or current-level observation.',
   'Radius sensitivity tests are not source/model error certificates. Unknown retains alerts.'])
def main():
 p=argparse.ArgumentParser(description=__doc__);p.add_argument('--model',type=Path,required=True);p.add_argument('--cameras',type=Path,required=True);p.add_argument('--output',type=Path,required=True);a=p.parse_args()
 result=associate(a.model,a.cameras);a.output.parent.mkdir(parents=True,exist_ok=True);a.output.write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
 print(json.dumps(dict(records=len(result['records']),geometricAssociations=result['geometricAssociations'],physicalBindingsConfirmed=0,heightExclusionEnabled=False)))
if __name__=='__main__':main()

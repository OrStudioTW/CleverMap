from pathlib import Path
import json,hashlib,zipfile,re,struct,xml.etree.ElementTree as E,subprocess
R=Path('.');B=R/'work/road-context-crossmatch-20261117';apk=R/'app/build/outputs/apk/debug/app-debug.apk';checks=[]
def ck(ok,label):assert ok,label;checks.append(label)
ck('BUILD SUCCESSFUL' in (B/'build-code73-final.log').read_text(encoding='utf-8-sig'),'Full offlinebuild successful')
t=f=e=skipped=0
for p in (R/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):
 a=E.parse(p).getroot();t+=int(a.get('tests',0));f+=int(a.get('failures',0));e+=int(a.get('errors',0));skipped+=int(a.get('skipped',0))
ck(t==345 and f==e==skipped==0,'345JVM pass0skip')
l=list(E.parse(R/'app/build/reports/lint-results-debug.xml').getroot());ck(not any(x.get('severity')=='Error' for x in l),'Lint0errors');ck([x.get('id') for x in l if x.get('severity')=='Warning']==['OldTargetApi'],'Only existing OldTargetApi warning')
sign=(B/'apksigner-code73.txt').read_text(encoding='utf-8-sig');oldsign=(B/'apksigner-baseline71.txt').read_text(encoding='utf-8-sig');ck('Verified using v2 scheme (APK Signature Scheme v2): true' in sign,'v2 signatureverified')
cert=lambda s:re.search(r'certificate SHA-256 digest: ([0-9a-f]+)',s)[1]
ck(cert(sign)==cert(oldsign),'Same signer asinstalled71')
with zipfile.ZipFile(apk) as z:
 for n in ['aegis-catalog.bin','host-semantics.dat','road-context-roads.bin','road-context-NOTICE.txt']:
  ck(z.read('assets/'+n)==(R/'app/src/main/assets'/n).read_bytes(),'Compiled asset byteequal '+n)
 classes=set()
 for n in z.namelist():
  if not re.fullmatch(r'classes\d*\.dex',n):continue
  b=z.read(n);u=lambda a:struct.unpack_from('<I',b,a)[0];ss=[]
  for i in range(u(56)):
   o=u(u(60)+4*i)
   while b[o]&128:o+=1
   o+=1;ss.append(b[o:b.index(0,o)].decode('utf-8',errors='replace'))
  types=[ss[u(u(68)+4*i)] for i in range(u(64))];classes.update(types[u(u(100)+32*i)] for i in range(u(96)))
 for n in ['RoadAreas','RoadAreas$Graph','RoadAreas$Catalog','RoadAreas$Decision','RouteEngine','Settings','CameraRepository','NativeNavigationHud','AlertEngine']:
  ck('Ltw/orstudio/clevermap/'+n+';' in classes,'Compiled '+n)
 ck(not any('PublicRoadCapture' in n or 'RouteProbe' in n or '/mock/' in n for n in classes),'No researchcapture/helper inproduction APK')
 ck(not any(n.startswith(('Lde/robv/android/xposed/','Lio/github/libxposed/')) for n in classes),'No bundled Xposed/APIimplementation')
base={p.relative_to(B/'source-before').as_posix():p.read_bytes() for p in (B/'source-before').rglob('*') if p.is_file()};now={p.relative_to(R/'app/src/main').as_posix():p.read_bytes() for p in (R/'app/src/main').rglob('*') if p.is_file()}
changed=sorted(k for k in base.keys()&now.keys() if base[k]!=now[k]);added=sorted(now.keys()-base.keys());removed=sorted(base.keys()-now.keys());same=sorted(k for k in base.keys()&now.keys() if base[k]==now[k])
expected=['java/tw/orstudio/clevermap/'+n+'.java' for n in ['CameraRepository','RouteEngine','Settings']]+['res/values/strings.xml','res/values-b+zh+Hant/strings.xml']
ck(changed==sorted(expected),'Only intendedfive existingmainfileschanged');ck(not removed,'Nooriginalmainfiledeleted')
ck(added==sorted(['java/tw/orstudio/clevermap/RoadAreas.java','assets/road-context-roads.bin','assets/road-context-NOTICE.txt']),'OnlyRoadAreas andseparateOSMdata/noticeadded')
for n in same:ck(base[n]==now[n],'Unchangedmain '+n)
ck('PublicRoadCapture' not in '\n'.join(v.decode('utf-8',errors='ignore') for k,v in now.items() if k.endswith('.java')),'No publicrouteexport inproduction source')
version=(R/'app/build.gradle').read_text(encoding='utf-8');ck('versionCode 73' in version and "versionName '0.10.1-prototype'" in version,'Correctreleaseidentity73')
for n in ['res/values/strings.xml','res/values-b+zh+Hant/strings.xml']:
 texts={e.get('name'):e.text for e in E.fromstring(now[n]).findall('string')}
 for key in ['road_match_confirmed','road_match_different','road_data_source','road_data_attribution','road_data_license_summary']:ck(key in texts,'Localized '+n+' '+key)
 ck('OpenStreetMap' in texts['road_data_attribution'] and 'ODbL' in texts['road_data_license_summary'],'Nativecredits '+n)
for folder in ['0.10.0-prototype','road-level-research-20261117']:
 v=json.loads((R/'dist'/folder/'manifest.json').read_text(encoding='utf-8'))
 if isinstance(v,dict):files=v.items()
 else:files=((x['path'],x['sha256']) for x in v)
 for name,digest in files:ck(hashlib.sha256((R/'dist'/folder/name).read_bytes()).hexdigest()==digest,'Previousdeliveryimmutable '+folder+'/'+name)
a=dict(version='0.10.1-prototype',code=73,apkSha256=hashlib.sha256(apk.read_bytes()).hexdigest(),apkBytes=apk.stat().st_size,jvmTests=t,jvmFailures=f+e,jvmSkipped=skipped,lintErrors=0,lintWarnings=['OldTargetApi'],signerSha256=cert(sign),mainChanged=changed,mainAdded=added,mainRemoved=removed,mainUnchanged=len(same),checks=checks)
(B/'apk-checks-code73.json').write_text(json.dumps(a,ensure_ascii=False,indent=2)+'\n',encoding='utf-8');print('PASS',len(checks),'APK/source checks;345tests/lint0errors/v2/sameSigner;SHA',a['apkSha256'])

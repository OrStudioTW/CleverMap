"""Audit the shipped route-row change and export actual compiled vectors for review."""
from pathlib import Path
from io import BytesIO
import json,hashlib,re,subprocess,zipfile,xml.etree.ElementTree as E
from PIL import Image
import resvg_py
from catalog_aegis_icons import parse_tree,vector_svg
ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/route-details-icons-20261117';MAIN=ROOT/'app/src/main';OLD=BASE/'source-before/main';APK=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def main():
 changed=[];same=0
 for p in OLD.rglob('*'):
  if p.is_file():
   rel=p.relative_to(OLD).as_posix()
   if p.read_bytes()==(MAIN/rel).read_bytes():same+=1
   else:changed.append(rel)
 assert set(changed)=={'java/tw/orstudio/clevermap/Host.java','java/tw/orstudio/clevermap/NativeUi.java','java/tw/orstudio/clevermap/Settings.java','assets/host-semantics.dat'},changed
 assert {p.relative_to(MAIN).as_posix() for p in MAIN.rglob('*') if p.is_file()}=={p.relative_to(OLD).as_posix() for p in OLD.rglob('*') if p.is_file()}
 assert 'BUILD SUCCESSFUL' in (BASE/'build-code80-final.log').read_text(encoding='utf-8-sig')
 suites=[E.parse(p).getroot() for p in (ROOT/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')]
 tests={k:sum(int(s.get(k,0)) for s in suites) for k in ['tests','failures','errors','skipped']};assert tests==dict(tests=390,failures=0,errors=0,skipped=0)
 issues=E.parse(ROOT/'app/build/reports/lint-results-debug.xml').getroot().findall('issue');assert not any(x.get('severity') in ['Error','Fatal'] for x in issues)
 warnings=[x.get('id') for x in issues if x.get('severity')=='Warning'];assert warnings==['OldTargetApi']
 contracts={}
 for version in ['26.44','26.45','26.46']:
  raw=(BASE/('contracts-'+version+'.txt')).read_text(encoding='utf-8-sig');assert raw.startswith('PASS ') and 'Lbeyr;->aK(Landroid/graphics/Bitmap;)Lbhoc; =>' in raw
  contracts[version]=int(re.search(r'PASS (\d+)',raw)[1])
 native=(MAIN/'java/tw/orstudio/clevermap/NativeUi.java').read_text(encoding='utf-8');settings=(MAIN/'java/tw/orstudio/clevermap/Settings.java').read_text(encoding='utf-8')
 assert 'cameraRow(context, title, detail, NavigationHudModel.icon(camera))' in native
 assert 'car_only_callout_ic_speed_camera_default_28dp' not in native
 assert 'detailIcons.clear()' in native and 'detailConfiguration==null' in native
 assert 'MarkerAppearance.nativeTextNight(text.getCurrentTextColor())' in native and 'nav_sheet_content' in native
 assert 'mapIcon(kind,hostResources)' in settings and 'Math.round(24*hostResources.getDisplayMetrics().density)' in settings
 assert 'host.detailBitmap.invoke(null,settings.routeIcon(kind,themed))' in native
 java='C:/Program Files/Android/Android Studio/jbr/bin/java.exe';sdk=Path('C:/Users/OrStudio/AppData/Local/Android/Sdk/build-tools/36.0.0')
 signature=subprocess.check_output([java,'-jar',str(sdk/'lib/apksigner.jar'),'verify','--verbose','--print-certs',str(APK)]).decode();(BASE/'apksigner-code80.txt').write_text(signature)
 assert 'v2): true' in signature and '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in signature
 aapt='C:/Users/OrStudio/AppData/Local/Android/Sdk/build-tools/36.1.0/aapt2.exe'
 dump=lambda *a:subprocess.check_output([aapt,'dump',*a],encoding='utf-8')
 manifest=dump('badging',str(APK));assert "versionCode='80'" in manifest and "versionName='0.10.6-prototype'" in manifest
 (BASE/'badging-code80.txt').write_text(manifest)
 resources=dump('resources',str(APK));block=resources.split('color/enforcement_icon',1)[1].split('  type ',1)[0];assert '() #ff000000' in block and '(night) #ffffffff' in block
 names=['map_festerblitzer','map_mobilerblitzer','map_sectioncontrol','map_enforcement_distance','map_festerblitzer','map_enforcement_red_light','map_enforcement_left_turn','map_enforcement_parking','map_enforcement_noise','map_enforcement_video']
 kinds=['fixed','frequent','section','distance','technology','red_light','left_turn','parking','noise','video'];renders=BASE/'renders';renders.mkdir(exist_ok=True);entries=[]
 with zipfile.ZipFile(APK) as z:
  for p in (MAIN/'assets').rglob('*'):
   if p.is_file():assert z.read('assets/'+p.relative_to(MAIN/'assets').as_posix())==p.read_bytes()
  assert z.read('META-INF/xposed/scope.list').decode().strip()=='com.google.android.apps.maps'
 for kind,name in zip(kinds,names):
  tree=parse_tree(dump('xmltree',str(APK),'--file','res/drawable/'+name+'.xml'));assert tree.tag=='vector'
  source=E.parse(MAIN/('res/drawable/'+name+'.xml')).getroot();ns='{http://schemas.android.com/apk/res/android}'
  assert [p.get('pathData') for p in tree.iter('path')]==[p.get(ns+'pathData') for p in source.iter('path')]
  for theme,ink in [('day','#ff000000'),('night','#ffffffff')]:
   themed=E.fromstring(E.tostring(tree))
   for path in themed.iter('path'):
    for key in ['fillColor','strokeColor']:
     if path.get(key,'').startswith('@'):path.set(key,ink)
   svg=vector_svg(themed).decode();im=Image.open(BytesIO(resvg_py.svg_to_bytes(svg_string=svg,width=72,height=72))).convert('RGBA');red=sum(a>128 and r>180 and g<110 and b<130 for r,g,b,a in im.getdata());foreground=sum(a>128 and ((r>220 and g>220 and b>220) if theme=='night' else (r<40 and g<40 and b<40)) for r,g,b,a in im.getdata());assert foreground>0
   if kind in ['distance','red_light','parking','video']:assert red>0,(kind,theme)
   file=kind+'-'+theme+'.png';im.save(renders/file);entries.append(dict(kind=kind,theme=theme,file=file,redPixels=red,foregroundPixels=foreground))
 oldApk=ROOT/'dist/0.10.5-prototype/CleverMap-0.10.5-prototype-debug.apk';assert sha(oldApk)=='0c2b7adfb75d99d6130dac831016e8ec85e22516e446ecf17bbf3efe16633cd1'
 result=dict(version='0.10.6-prototype',code=80,apkSha256=sha(APK),mainChanged=changed,mainUnchanged=same,jvm=tests,lintErrors=0,lintWarnings=warnings,contracts=contracts,sameSigner=True,v2=True,compiledVectorRenders=entries,previewIsNativeScreenshot=False,old78Immutable=True)
 (BASE/'source-audit.json').write_text(json.dumps(dict(changed=changed,unchanged=same),indent=2)+'\n');(BASE/'artifact-audit.json').write_text(json.dumps(result,indent=2)+'\n');print(json.dumps({k:v for k,v in result.items() if k!='compiledVectorRenders'},indent=2))
if __name__=='__main__':main()

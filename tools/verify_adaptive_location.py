"""Verify the exact adaptive-location delivery and unchanged production boundaries."""
from pathlib import Path
import json,hashlib,math,subprocess,zipfile,xml.etree.ElementTree as E
ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/adaptive-location-implementation-20261117';OLD=BASE/'source-before';MAIN=ROOT/'app/src/main'
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
checks=[]
def check(ok,name):
    assert ok,name
    checks.append(name)
def main():
    check('BUILD SUCCESSFUL' in (BASE/'build-code76-final-checked.log').read_text(encoding='utf-8-sig'),'final build successful')
    suites=[E.parse(p).getroot() for p in (ROOT/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')]
    tests={k:sum(int(r.get(k,0)) for r in suites) for k in ['tests','failures','errors','skipped']}
    check(tests==dict(tests=378,failures=0,errors=0,skipped=0),'378 JVM no failures or skips')
    issues=E.parse(ROOT/'app/build/reports/lint-results-debug.xml').getroot().findall('issue')
    errors=[i.get('id') for i in issues if i.get('severity') in ['Error','Fatal']];warnings=[i.get('id') for i in issues if i.get('severity')=='Warning']
    check(not errors and warnings==['OldTargetApi'],'lint0errors1existingOldTargetApi')
    old={p.relative_to(OLD).as_posix():p for p in OLD.rglob('*') if p.is_file()};new={p.relative_to(MAIN).as_posix():p for p in MAIN.rglob('*') if p.is_file()}
    changed=sorted(k for k in old.keys()&new.keys() if old[k].read_bytes()!=new[k].read_bytes());added=sorted(new.keys()-old.keys());removed=sorted(old.keys()-new.keys())
    expected={'java/tw/orstudio/clevermap/'+n+'.java' for n in ['RouteEngine','ApproachMotion','AlertEngine','Settings']}
    expected|={'res/drawable/map_enforcement_parking.xml','res/drawable/enforcement_parking.xml','res/values/strings.xml','res/values-b+zh+Hant/strings.xml'}
    check(set(changed)==expected and not removed,'only intended eight existing main files changed')
    check(set(added)=={'java/tw/orstudio/clevermap/'+n+'.java' for n in ['AdaptiveLocation','AdaptiveLocationPolicy','AdaptiveLocationSession','LocationSampling','LocationFixes']},'five production classes added')
    unchanged=sorted(k for k in old.keys()&new.keys() if k not in changed)
    for k in unchanged:check(old[k].read_bytes()==new[k].read_bytes(),'unchanged '+k)
    audit=dict(changed=changed,added=added,removed=removed,unchanged=len(unchanged))
    (BASE/'source-audit.json').write_text(json.dumps(audit,indent=2)+'\n',encoding='utf-8')
    render=json.loads((BASE/'renders/audit.json').read_text(encoding='utf-8'))
    check(render['actualAndroidCanvas'] and render['productionRenderer'] and render['checks']==335,'335 actual Android checks')
    check(render['parkingOutsidePixels']=={'day':0,'night':0} and render['rejectedOldSlashOutsidePixels']>0,'parking containment positive and old negative')
    check(render['platformRequestsChecked'],'actual platform GPS request parameters checked')
    geometry=json.loads((BASE/'parking-geometry.json').read_text(encoding='utf-8'))
    check(all(math.hypot(x-102,y-83)<74 for x,y in geometry['points']),'all convex stripe vertices strictly inside circle')
    for name in geometry['files']:
        text=(ROOT/name).read_text(encoding='utf-8');check(geometry['newPath'] in text and geometry['originalPath'] not in text,'parking source consistency '+name)
    for e in render['entries']:check((BASE/'renders'/e['file']).is_file(),'render '+e['file'])
    parity=[]
    for e in render['entries']:
        if e['icon']!='PARKING':
            check((BASE/'renders'/e['file']).read_bytes()==(ROOT/'work/marker-contrast-20261117/renders75'/e['file']).read_bytes(),'unchanged renderer '+e['file']);parity.append(e['file'])
    apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
    with zipfile.ZipFile(apk) as z:
        dex=b''.join(z.read(n) for n in z.namelist() if n.startswith('classes') and n.endswith('.dex'))
        for name in ['AdaptiveLocation','AdaptiveLocationPolicy','AdaptiveLocationSession','LocationSampling','LocationFixes']:check(('Ltw/orstudio/clevermap/'+name+';').encode() in dex,'compiled '+name)
        for name in ['MarkerBitmapInstrumentation','PublicRoadCapture','tw/orstudio/clevermap/mock','de/robv/android/xposed']:check(name.encode() not in dex,'no test/probe/legacy '+name)
        for p in (MAIN/'assets').rglob('*'):
            if p.is_file():check(z.read('assets/'+p.relative_to(MAIN/'assets').as_posix())==p.read_bytes(),'APK asset '+p.name)
    java=Path('C:/Program Files/Android/Android Studio/jbr/bin/java.exe');sdk=Path('C:/Users/OrStudio/AppData/Local/Android/Sdk/build-tools/36.0.0')
    sign=subprocess.run([str(java),'-jar',str(sdk/'lib/apksigner.jar'),'verify','--verbose','--print-certs',str(apk)],capture_output=True,check=True)
    text=sign.stdout.decode('utf-8');(BASE/'apksigner-code76.txt').write_text(text,encoding='utf-8')
    check('Verified using v2 scheme (APK Signature Scheme v2): true' in text,'APK v2 valid')
    check('3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in text,'same signer')
    installed=json.loads((BASE/'device/02-installed.json').read_text(encoding='utf-8'));check(installed['apkSha256']==sha(apk),'installed exact76')
    check(sha(ROOT/'dist/0.10.2-prototype/CleverMap-0.10.2-prototype-debug.apk')=='c5052480ff4462bf24926139884c4b4125e80281d0cfcac4091d8f299f503c03','prior75 APK immutable')
    check(sha(ROOT/'dist/0.10.2-prototype/CleverMap-0.10.2-prototype-source.zip')=='31c8a7106e8c19aea4dc636d25cd829b9c0b39b52be80feffdc538b0bb6fe3ec','prior75 source immutable')
    out=dict(version='0.10.3-prototype',code=76,apkSha256=sha(apk),apkBytes=apk.stat().st_size,jvm=tests,lintErrors=errors,lintWarnings=warnings,mainAudit=audit,actualAndroidRenders=60,androidChecks=335,unchangedRendererPNGs=len(parity),checks=checks,passed=len(checks))
    (BASE/'apk-checks-code76.json').write_text(json.dumps(out,indent=2)+'\n',encoding='utf-8');print('PASS',len(checks),'artifact checks;',tests['tests'],'JVM;',sha(apk))
if __name__=='__main__':main()

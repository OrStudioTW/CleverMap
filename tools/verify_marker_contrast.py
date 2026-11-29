from pathlib import Path
import json,hashlib,subprocess,zipfile,xml.etree.ElementTree as E
ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/marker-contrast-20261117';OLD=BASE/'source-before';MAIN=ROOT/'app/src/main'
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
checks=[]
def check(ok,name):
    assert ok,name
    checks.append(name)
def main():
    check('BUILD SUCCESSFUL' in (BASE/'build-code75-final.log').read_text(encoding='utf-8-sig'),'final build successful')
    suites=[E.parse(p).getroot() for p in (ROOT/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')]
    tests={k:sum(int(r.get(k,0)) for r in suites) for k in ['tests','failures','errors','skipped']}
    check(tests==dict(tests=354,failures=0,errors=0,skipped=0),'354 JVM tests pass without skips')
    issues=E.parse(ROOT/'app/build/reports/lint-results-debug.xml').getroot().findall('issue')
    errors=[i.get('id') for i in issues if i.get('severity') in ['Error','Fatal']];warnings=[i.get('id') for i in issues if i.get('severity')=='Warning']
    check(not errors and warnings==['OldTargetApi'],'lint0errors1existingOldTargetApi')
    audit=json.loads((BASE/'source-audit.json').read_text(encoding='utf-8'))
    expected={'java/tw/orstudio/clevermap/'+n+'.java' for n in ['OwnedPlaces','RouteEngine','NativePlaceLayer']}
    expected|={'res/drawable/'+n+'.xml' for n in ['map_festerblitzer','map_mobilerblitzer','map_sectioncontrol','map_enforcement_distance','map_enforcement_red_light','map_enforcement_video']}
    expected|={'res/values/colors.xml','res/values-night/colors.xml'}
    check(set(audit['changed'])==expected and not audit['removed'] and audit['unchanged']==103,'only intended11mainchanges;103mainunchanged')
    check(set(audit['added'])=={'java/tw/orstudio/clevermap/MarkerAppearance.java','java/tw/orstudio/clevermap/NativeMarkerBitmap.java'},'only two production classes added')
    for p in OLD.rglob('*'):
        if not p.is_file():continue
        rel=p.relative_to(OLD).as_posix()
        if rel not in expected:check(p.read_bytes()==(MAIN/rel).read_bytes(),'unchanged '+rel)
    android='{http://schemas.android.com/apk/res/android}'
    for name in sorted(n for n in expected if n.startswith('res/drawable/')):
        old=E.parse(OLD/name).getroot();new=E.parse(MAIN/name).getroot();a=list(old.iter());b=list(new.iter())
        check(len(a)==len(b),'vector shape count '+name)
        for i,(before,after) in enumerate(zip(a,b)):
            x=dict(before.attrib);y=dict(after.attrib)
            for k in ['fillAlpha','strokeAlpha']:
                if x.get(android+k)!=y.get(android+k):
                    color='fillColor' if k=='fillAlpha' else 'strokeColor'
                    check(x.get(android+color)=='@color/enforcement_icon' and y[android+k]=='1','only foreground opacity changed '+name+':'+str(i))
                    x.pop(android+k,None);y.pop(android+k,None)
            check(before.tag==after.tag and x==y,'all paths/transforms/colors/red details retained '+name+':'+str(i))
    renderer=json.loads((BASE/'renders75/audit.json').read_text(encoding='utf-8'))
    check(renderer['actualAndroidCanvas'] and renderer['productionRenderer'] and renderer['checks']==318,'actual installed Android production renderer318checks')
    check(len(renderer['entries'])==60 and len({(e['night'],e['state'],e['icon']) for e in renderer['entries']})==60,'ten icons times six day/night states')
    for entry in renderer['entries']:check((BASE/'renders75'/entry['file']).is_file(),'Android PNG '+entry['file'])
    apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
    with zipfile.ZipFile(apk) as z:
        dex=b''.join(z.read(n) for n in z.namelist() if n.startswith('classes') and n.endswith('.dex'))
        for name in ['MarkerAppearance','NativeMarkerBitmap']:check(('Ltw/orstudio/clevermap/'+name+';').encode() in dex,'compiled '+name)
        for name in ['MarkerBitmapInstrumentation','PublicRoadCapture','tw/orstudio/clevermap/mock','de/robv/android/xposed']:check(name.encode() not in dex,'no test/probe/legacy '+name)
        for p in (MAIN/'assets').rglob('*'):
            if p.is_file():check(z.read('assets/'+p.relative_to(MAIN/'assets').as_posix())==p.read_bytes(),'APK asset '+p.name)
    java=Path('C:/Program Files/Android/Android Studio/jbr/bin/java.exe');sdk=Path('C:/Users/OrStudio/AppData/Local/Android/Sdk/build-tools/36.0.0')
    sign=subprocess.run([str(java),'-jar',str(sdk/'lib/apksigner.jar'),'verify','--verbose','--print-certs',str(apk)],capture_output=True,check=True)
    text=sign.stdout.decode('utf-8');(BASE/'apksigner-code75.txt').write_text(text,encoding='utf-8')
    check('Verified using v2 scheme (APK Signature Scheme v2): true' in text,'APK v2 valid')
    check('3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in text,'same signer as prior delivery')
    installed=json.loads((BASE/'device/07-installed.json').read_text(encoding='utf-8'))
    check(installed['apkSha256']==sha(apk),'installed exact candidate75')
    check(sha(ROOT/'dist/0.10.1-prototype/CleverMap-0.10.1-prototype-debug.apk')=='1d20acbee6c899ce1cd48228d2eb269d1872c9d0a673db618bc0f7d46d494a29','prior73APKimmutable')
    check(sha(ROOT/'dist/0.10.1-prototype/CleverMap-0.10.1-prototype-source.zip')=='9006eb49239e1b8781906bed44650d6a8c0d2a5051f4435fef9c9c7346027706','prior73sourceimmutable')
    out=dict(version='0.10.2-prototype',code=75,apkSha256=sha(apk),apkBytes=apk.stat().st_size,jvm=tests,lintErrors=errors,lintWarnings=warnings,mainAudit=audit,actualAndroidRenders=60,androidPixelChecks=318,checks=checks,passed=len(checks))
    (BASE/'apk-checks-code75.json').write_text(json.dumps(out,indent=2)+'\n',encoding='utf-8');print('PASS',len(checks),'APK/source/Android checks;',tests['tests'],'JVM tests;',sha(apk))
if __name__=='__main__':main()

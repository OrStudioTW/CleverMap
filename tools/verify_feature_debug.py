from pathlib import Path
import json,hashlib,subprocess,zipfile,xml.etree.ElementTree as E,ast
ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/feature-debug-20261117';OLD=BASE/'source-before/main';MAIN=ROOT/'app/src/main'
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
checks=[]
def check(ok,name):
    assert ok,name
    checks.append(name)
def main():
    check('BUILD SUCCESSFUL' in (BASE/'build-code77-delivery.log').read_text(encoding='utf-8-sig'),'final build successful')
    suites=[E.parse(p).getroot() for p in (ROOT/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')]
    tests={k:sum(int(r.get(k,0)) for r in suites) for k in ['tests','failures','errors','skipped']};check(tests==dict(tests=390,failures=0,errors=0,skipped=0),'390 JVM no failures/skips')
    issues=E.parse(ROOT/'app/build/reports/lint-results-debug.xml').getroot().findall('issue')
    errors=[i.get('id') for i in issues if i.get('severity') in ['Error','Fatal']];warnings=[i.get('id') for i in issues if i.get('severity')=='Warning'];check(not errors and warnings==['OldTargetApi'],'lint0errors1existingOldTargetApi')
    old={p.relative_to(OLD).as_posix():p for p in OLD.rglob('*') if p.is_file()};new={p.relative_to(MAIN).as_posix():p for p in MAIN.rglob('*') if p.is_file()}
    changed=sorted(k for k in old.keys()&new.keys() if old[k].read_bytes()!=new[k].read_bytes());added=sorted(new.keys()-old.keys());removed=sorted(old.keys()-new.keys())
    names=['AdaptiveLocation','AlertEngine','AlertPreferences','CameraRepository','CarMapHost','EnforcementData','ModuleEntry','NativeAlertHost','NativeChimeAudio','NativeIntervalLayer','NativeNavigationHud','NativePlaceLayer','NativePointDetails','NativeUi','RouteEngine','RouteMatcher','Settings']
    expected={'java/tw/orstudio/clevermap/'+n+'.java' for n in names}|{'res/values/strings.xml','res/values-b+zh+Hant/strings.xml'}
    check(set(changed)==expected and not removed,'only intended19existing mainfiles changed')
    check(set(added)=={'java/tw/orstudio/clevermap/DebugFeature.java','java/tw/orstudio/clevermap/DiagnosticLog.java'},'two diagnostic production classes')
    unchanged=sorted(k for k in old.keys()&new.keys() if k not in changed)
    for k in unchanged:check(old[k].read_bytes()==new[k].read_bytes(),'unchanged '+k)
    audit=dict(changed=changed,added=added,removed=removed,unchanged=len(unchanged));(BASE/'source-audit.json').write_text(json.dumps(audit,indent=2)+'\n',encoding='utf-8')
    tree=ast.parse((BASE/'wire_diagnostics.py').read_text(encoding='utf-8'));features=next(ast.literal_eval(n.value) for n in tree.body if isinstance(n,ast.Assign) and any(isinstance(t,ast.Name) and t.id=='features' for t in n.targets));check(len(features)==20,'20 feature scopes')
    for folder in ['values','values-b+zh+Hant']:
        strings={n.get('name'):n.text for n in E.parse(MAIN/'res'/folder/'strings.xml').getroot().findall('string')}
        check('experimental' in strings['adaptive_location'].lower() or '實驗性' in strings['adaptive_location'],'experimental label '+folder)
        for feature,zh,en in features:check(('alert_debug' if feature=='VOICE' else 'debug_'+feature.lower()) in strings,'localized scope '+folder+' '+feature)
    settings=(MAIN/'java/tw/orstudio/clevermap/Settings.java').read_text(encoding='utf-8')
    check(settings.count('toggle(context,alerts,"alert_debug"')==0,'voice removed from speech group')
    check('for(var feature:DebugFeature.values())toggle(context,debug,feature.key()' in settings,'all native toggles in debug category')
    check('if(feature!=null){if(diagnostics!=null)diagnostics.control' in settings,'debug control bypasses functional refresh')
    apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
    with zipfile.ZipFile(apk) as z:
        dex=b''.join(z.read(n) for n in z.namelist() if n.startswith('classes') and n.endswith('.dex'))
        for name in ['DebugFeature','DiagnosticLog','BuildConfig']:check(('Ltw/orstudio/clevermap/'+name+';').encode() in dex,'compiled '+name)
        for name in ['MarkerBitmapInstrumentation','gpsbench','PublicRoadCapture','tw/orstudio/clevermap/mock','de/robv/android/xposed']:check(name.encode() not in dex,'no test/probe/legacy '+name)
        for p in (MAIN/'assets').rglob('*'):
            if p.is_file():check(z.read('assets/'+p.relative_to(MAIN/'assets').as_posix())==p.read_bytes(),'APK asset '+p.name)
    java=Path('C:/Program Files/Android/Android Studio/jbr/bin/java.exe');sdk=Path('C:/Users/OrStudio/AppData/Local/Android/Sdk/build-tools/36.0.0')
    sign=subprocess.run([str(java),'-jar',str(sdk/'lib/apksigner.jar'),'verify','--verbose','--print-certs',str(apk)],capture_output=True,check=True)
    text=sign.stdout.decode('utf-8');(BASE/'apksigner-code77.txt').write_text(text,encoding='utf-8')
    check('Verified using v2 scheme (APK Signature Scheme v2): true' in text,'APK v2 valid');check('3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in text,'same signer')
    installed=json.loads((BASE/'device/02-installed.json').read_text(encoding='utf-8'));check(installed['apkSha256']==sha(apk),'installed exact final77')
    check(sha(ROOT/'dist/0.10.3-prototype/CleverMap-0.10.3-prototype-debug.apk')=='2711865608d9d81485e7d03fe60c88403ec7a7309f5a9ef0a04bf25ecba97e2a','prior76 APK immutable')
    check(sha(ROOT/'dist/0.10.3-prototype/CleverMap-0.10.3-prototype-source.zip')=='c98b0c8f8a0fa6d431b0909bd0a34f6870b5047ebc83a2a71bbd3d6253b97245','prior76 source immutable')
    out=dict(version='0.10.4-prototype',code=77,apkSha256=sha(apk),apkBytes=apk.stat().st_size,jvm=tests,lintErrors=errors,lintWarnings=warnings,mainAudit=audit,features=[f for f,_,_ in features],checks=checks,passed=len(checks))
    (BASE/'apk-checks-code77.json').write_text(json.dumps(out,indent=2)+'\n',encoding='utf-8');print('PASS',len(checks),'artifact checks;',tests['tests'],'JVM;',sha(apk))
if __name__=='__main__':main()

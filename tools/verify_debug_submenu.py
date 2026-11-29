from pathlib import Path
import json,hashlib,subprocess,zipfile,xml.etree.ElementTree as E
ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/debug-submenu-20261117';MAIN=ROOT/'app/src/main';OLD=BASE/'source-before/main';sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
checks=[]
def check(ok,name):
    assert ok,name
    checks.append(name)
def main():
    check('BUILD SUCCESSFUL' in (BASE/'build-code78.log').read_text(encoding='utf-8-sig'),'build success')
    suites=[E.parse(p).getroot() for p in (ROOT/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')];tests={k:sum(int(x.get(k,0)) for x in suites) for k in ['tests','failures','errors','skipped']};check(tests==dict(tests=390,failures=0,errors=0,skipped=0),'390 existing JVM pass')
    issues=E.parse(ROOT/'app/build/reports/lint-results-debug.xml').getroot().findall('issue');errors=[x.get('id') for x in issues if x.get('severity') in ['Error','Fatal']];warnings=[x.get('id') for x in issues if x.get('severity')=='Warning'];check(not errors and warnings==['OldTargetApi'],'lint0errors1existingwarning')
    audit=json.loads((BASE/'source-audit.json').read_text(encoding='utf-8'));check(audit['changed']==['java/tw/orstudio/clevermap/Settings.java'] and audit['unchanged']==122,'only Settings main source changed')
    for p in OLD.rglob('*'):
        if p.is_file() and p.relative_to(OLD).as_posix() not in audit['changed']:check(p.read_bytes()==(MAIN/p.relative_to(OLD)).read_bytes(),'unchanged '+p.relative_to(OLD).as_posix())
    settings=(MAIN/'java/tw/orstudio/clevermap/Settings.java').read_text(encoding='utf-8');check('menu(context,debug,R.string.debug_log_info,R.string.debug_log_info_summary,"debug")' in settings,'native root menu entry')
    check('if("debug".equals(destination))' in settings and 'for(var feature:DebugFeature.values())toggle(context,logs,feature.key()' in settings,'same20 keys in native child')
    check('"debug".equals(page)?R.string.debug_log_info' in settings,'localized child title')
    apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
    with zipfile.ZipFile(apk) as z:
        for p in (MAIN/'assets').rglob('*'):
            if p.is_file():check(z.read('assets/'+p.relative_to(MAIN/'assets').as_posix())==p.read_bytes(),'APK asset '+p.name)
    java=Path('C:/Program Files/Android/Android Studio/jbr/bin/java.exe');sdk=Path('C:/Users/OrStudio/AppData/Local/Android/Sdk/build-tools/36.0.0')
    r=subprocess.run([str(java),'-jar',str(sdk/'lib/apksigner.jar'),'verify','--verbose','--print-certs',str(apk)],capture_output=True,check=True);text=r.stdout.decode();(BASE/'apksigner-code78.txt').write_text(text,encoding='utf-8')
    check('Verified using v2 scheme (APK Signature Scheme v2): true' in text,'v2 signature');check('3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in text,'same signer')
    installed=json.loads((BASE/'device/02-installed.json').read_text(encoding='utf-8'));check(installed['apkSha256']==sha(apk),'exact78 installed')
    check(sha(ROOT/'dist/0.10.4-prototype/CleverMap-0.10.4-prototype-debug.apk')=='e45d171314569fc06885ffe29e24f3db8e3245c6621acac20e862ded4e28c6c3','old77 APK immutable');check(sha(ROOT/'dist/0.10.4-prototype/CleverMap-0.10.4-prototype-source.zip')=='a0dbe55eb1d5fb7bcc35228965420ec0c837e8fbf76997fe807ead57c5a178a0','old77 source immutable')
    result=dict(version='0.10.5-prototype',code=78,apkSha256=sha(apk),jvm=tests,lintErrors=errors,lintWarnings=warnings,mainAudit=audit,passed=len(checks),checks=checks);(BASE/'apk-checks-code78.json').write_text(json.dumps(result,indent=2)+'\n',encoding='utf-8');print('PASS',len(checks),'artifact checks',sha(apk))
if __name__=='__main__':main()

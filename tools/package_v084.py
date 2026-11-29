"""Package explicit enforcement types in the second and third speech stages."""
from pathlib import Path
from datetime import datetime,timezone
import hashlib,json,shutil,zipfile,xml.etree.ElementTree as E
root=Path(__file__).resolve().parents[1];e=root/'work/short-stage-wording';out=root/'dist/0.8.4-prototype';out.mkdir(exist_ok=True)
read=lambda p:Path(p).read_text(encoding='utf-8-sig')
sha=lambda p:hashlib.sha256(Path(p).read_bytes()).hexdigest()
def write(p,x):p.write_text(json.dumps(x,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
apk=root/'app/build/outputs/apk/debug/app-debug.apk';expected='23c680faa8c7e1cb481454652a3caa5d0e8ac7b49162fa80b70aa9074b747f1e'
assert sha(apk)==expected
assert 'BUILD SUCCESSFUL' in read(e/'build-code44.log')
assert 'PASS 1354 APK packaging assertions' in read(e/'apk-checks.txt')
assert 'PASS 9 independent junction APK assertions' in read(e/'stage-apk.log')
assert 'classes=253 methods=1341' in read(e/'unchanged-native-dex.log')
assert 'v2): true' in read(e/'signature.txt')
source=json.loads(read(e/'source-audit.json'));assert source['unitTests']==277 and len(source['unchanged'])==83
assert source['changed']==['app/src/main/java/tw/orstudio/clevermap/AlertMessage.java']
lint=[dict(id=x.get('id'),severity=x.get('severity')) for x in E.parse(root/'app/build/reports/lint-results-debug.xml').getroot()];assert lint==[dict(id='OldTargetApi',severity='Warning')]
tests=[]
for p in sorted((root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')):
    t=E.parse(p).getroot();assert all(int(t.get(k))==0 for k in ['failures','errors','skipped']);tests.append(dict(name=t.get('name'),tests=int(t.get('tests'))))
assert sum(t['tests'] for t in tests)==277
apkname='CleverMap-0.8.4-prototype-debug.apk';shutil.copy2(apk,out/apkname)
shutil.copy2(root/'docs/voice-content-0.8.4.md',out/'播報清單.txt')
result=dict(version='0.8.4-prototype',versionCode=44,apk=dict(file=apkname,sha256=expected),unitTests=277,tests=tests,lint=lint,apkChecks=1354,sharedStageDexChecks=9,
    deltaProof=dict(baseline='0.8.3/code43',unchangedNativeDexClasses=253,unchangedNativeDexMethods=1341,resourcesHostSemanticsProviderExact=True,sourceAudit=source,hostResolutionReexecuted=False),
    changes=['Chinese second/third stage distance+type without leading前方','Fixed label固定式 and frequent label經常出沒點','Same mixed/single content and existing timing estimates'],
    deviceOperations=False,deviceInstalled=False,recordings=[],historicalDeviceEvidence='0.8.2 recordings preserved separately; not new wording playback evidence',manualTask='6hx2xFQRvW3cHpxr',manualUserOnly=True,generatedAt=datetime.now(timezone.utc).isoformat())
report=f'''# CleverMap 0.8.4 第二、第三階段短句

2026-11-14，code44／API102／v2。APK SHA256 `{expected}`。保留0.8.3及更早交付。

第二、第三階段中文依使用者指定改為「300公尺固定式」、「300公尺經常出沒點」、「150公尺科技執法」、「150公尺區間測速起點／終點」。實際距離仍讀取原設定，句型為「{{距離}}{{類型}}」，不加「前方」。區間依資料分別說起點、終點或參考點。混合與單一一致；超速尾句仍依原資料與有效速度條件加入。補播中的固定／出沒名稱也同步縮短，補播仍不重用過期距離。

277項既有JVM回歸全過；lint0錯誤、既有OldTargetApi警告1；1354項APK與9項共用階段DEX檢查通過，v2簽章有效。相對0.8.3，只有AlertMessage.java功能來源改變，其他83個主程式／資產檔相同；新執行43→44差異核對，253個原生／排程／控制相關DEX類別、1341個方法內容與引用，以及資源／宿主語意／來源資產相同。宿主完整解析未重跑。縮短後的文案沿用原有文字時長估算與實際音訊校準。

此次沒有手機操作、安裝或新實機播報錄音；先前0.8.2有聲錄影保留為歷史證據，不當成新短句的錄音。原父任務與獨立人工驗收保持未完成；本次沿用並重新完成原文案子任務6j2MjWWqRR4x4P4r，保留原0.8.3驗證紀錄。裝置上的新文案聽感仍待人工驗收。

完整中文逐條清單見「播報清單.txt」及 docs/voice-content-0.8.4.md。原父任務6hx2x9Q3VcrCc6Rr，獨立人工驗收6hx2xFQRvW3cHpxr僅由使用者勾選。
'''
for p in [out/'verification-report.md',root/'docs/verification/prototype-0.8.4.md']:p.write_text(report,encoding='utf-8')
for p in [out/'verification-report.json',root/'docs/verification/prototype-0.8.4.json']:write(p,result)
v=out/'verification';v.mkdir(exist_ok=True)
for name in ['build-code44.log','manifest.txt','apk-checks.txt','signature.txt','stage-apk.log','unchanged-native-dex.log','unchanged-native-classes.txt','source-audit.json']:shutil.copy2(e/name,v/name)
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):shutil.copy2(p,v/p.name)
shutil.copy2(root/'app/build/reports/lint-results-debug.xml',v/'lint-results-debug.xml')
files=[]
for folder in ['app/src','docs','tools','gradle/wrapper']:files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts and p.suffix not in ['.apk','.pyc','.class'])
for n in ['AGENTS.md','README.md','build.ps1','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','app/build.gradle']:
    p=root/n
    if p.exists():files.append(p)
files=sorted(set(files));archive=out/'CleverMap-0.8.4-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(apk=result['apk'],source=dict(file=archive.name,sha256=sha(archive),files=len(files)),files=[dict(path=p.relative_to(out).as_posix(),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(out.rglob('*')) if p.is_file() and p.name!='manifest.json'])
write(out/'manifest.json',manifest);print(json.dumps(dict(apk=result['apk'],source=manifest['source'],deviceInstalled=False,status='LOCAL_VERIFIED_DEVICE_WORDING_ACCEPTANCE_PENDING')))

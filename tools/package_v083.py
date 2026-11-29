"""Package explicit enforcement types in the second and third speech stages."""
from pathlib import Path
from datetime import datetime,timezone
import hashlib,json,shutil,zipfile,xml.etree.ElementTree as E
root=Path(__file__).resolve().parents[1];e=root/'work/typed-later-stages';out=root/'dist/0.8.3-prototype';out.mkdir(exist_ok=True)
read=lambda p:Path(p).read_text(encoding='utf-8-sig')
sha=lambda p:hashlib.sha256(Path(p).read_bytes()).hexdigest()
def write(p,x):p.write_text(json.dumps(x,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
apk=root/'app/build/outputs/apk/debug/app-debug.apk';expected='f4c8f44bce30870c634dc103f50a7d12d98445cd56cb47dd859b326555df0d04'
assert sha(apk)==expected
assert 'BUILD SUCCESSFUL' in read(e/'build-code43.log')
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
apkname='CleverMap-0.8.3-prototype-debug.apk';shutil.copy2(apk,out/apkname)
shutil.copy2(root/'docs/voice-content-0.8.3.md',out/'播報清單.txt')
result=dict(version='0.8.3-prototype',versionCode=43,apk=dict(file=apkname,sha256=expected),unitTests=277,tests=tests,lint=lint,apkChecks=1354,sharedStageDexChecks=9,
    deltaProof=dict(baseline='0.8.2/code42',unchangedNativeDexClasses=253,unchangedNativeDexMethods=1341,resourcesHostSemanticsProviderExact=True,sourceAudit=source,hostResolutionReexecuted=False),
    changes=['Second/third full distance plus fixed/mobile/frequent/technology/section-start,end,reference type','Shared mixed/single staged formatter includes SECTION later stages','Compact interrupted later-stage recovery keeps subtype without stale distance','Actual new wording participates in existing duration estimates'],
    deviceOperations=False,deviceInstalled=False,recordings=[],historicalDeviceEvidence='0.8.2 recordings preserved separately; not new wording playback evidence',manualTask='6hx2xFQRvW3cHpxr',manualUserOnly=True,generatedAt=datetime.now(timezone.utc).isoformat())
report=f'''# CleverMap 0.8.3 第二、第三階段執法類型

2026-11-14，code43／API102／v2簽章。APK SHA256 `{expected}`。0.8.2及更早安裝檔、來源與有聲錄影保留。

第二、第三階段改為「前方{{距離}}{{執法類型}}」，包含固定式測速照相、移動式測速提醒、測速經常出沒點、科技執法及區間測速起點／終點／參考點。混合與單一模式使用相同句型，區間第二、第三階段混合尾段也使用同一個階段文案。真正中斷補播保留具體類型，但不重讀已過期距離。有效超速時仍加整數時速與警語；闖紅燈／噪音與區間點不臆測瞬時超速。

第一段、已通過與倒數文案保持原規則。文案產生器提供新的完整文字給原有時長預估及實際音訊時長校準。功能程式僅AlertMessage.java改動，其他83個主程式／資產檔相對0.8.2逐位元相同；排程、導航優先、重試上限、語速、提示音、宿主解析與來源資料均沿用。

277項既有JVM回歸全數通過，更新原有階段／路口測試，覆蓋固定／移動／出沒分類、三種區間位置、混合／獨立一致、未知／超速、無舊距離補播、路口與加長文案的時長預算。lint0錯誤／既有OldTargetApi警告1。1354項APK檢查、9項獨立DEX確認階段類型及共用路徑。重新比較最終43與實際42安裝檔，253個既有原生／排程／控制相關DEX類別、1341個方法內容及引用相同；資源、host-semantics與來源資產相同。這是此次新執行的差異比對數字；兩版Maps完整解析沒有重新執行，沿用0.8.2的有效證據。

本輪沒有操作手機、安裝APK或開始實機測試，因此沒有新的播報錄音。0.8.2影片只作歷史證據，不宣稱已錄到新文案。新句型在實際道路／裝置上的時機與聽感仍待人工驗收；原父任務與獨立人工任務保持未完成。此子任務產出可安裝APK、可重建來源、逐條中文清單與本機驗證結果。

全部中文播報文字見「播報清單.txt」與 docs/voice-content-0.8.3.md；文案規則見 docs/typed-later-stages-0.8.3.md。原父任務6hx2x9Q3VcrCc6Rr，工作子任務6j2MjWWqRR4x4P4r，人工任務6hx2xFQRvW3cHpxr僅由使用者勾選。
'''
for p in [out/'verification-report.md',root/'docs/verification/prototype-0.8.3.md']:p.write_text(report,encoding='utf-8')
for p in [out/'verification-report.json',root/'docs/verification/prototype-0.8.3.json']:write(p,result)
v=out/'verification';v.mkdir(exist_ok=True)
for name in ['build-code43.log','manifest.txt','apk-checks.txt','signature.txt','stage-apk.log','unchanged-native-dex.log','unchanged-native-classes.txt','source-audit.json']:shutil.copy2(e/name,v/name)
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):shutil.copy2(p,v/p.name)
shutil.copy2(root/'app/build/reports/lint-results-debug.xml',v/'lint-results-debug.xml')
files=[]
for folder in ['app/src','docs','tools','gradle/wrapper']:files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts and p.suffix not in ['.apk','.pyc','.class'])
for n in ['AGENTS.md','README.md','build.ps1','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','app/build.gradle']:
    p=root/n
    if p.exists():files.append(p)
files=sorted(set(files));archive=out/'CleverMap-0.8.3-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(apk=result['apk'],source=dict(file=archive.name,sha256=sha(archive),files=len(files)),files=[dict(path=p.relative_to(out).as_posix(),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(out.rglob('*')) if p.is_file() and p.name!='manifest.json'])
write(out/'manifest.json',manifest);print(json.dumps(dict(apk=result['apk'],source=manifest['source'],deviceInstalled=False,status='LOCAL_VERIFIED_DEVICE_WORDING_ACCEPTANCE_PENDING')))

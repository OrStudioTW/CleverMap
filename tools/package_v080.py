"""Package the reviewable local candidate. Device acceptance is explicitly separate."""
from pathlib import Path
from datetime import datetime,timezone
import hashlib,json,shutil,zipfile,xml.etree.ElementTree as E

root=Path(__file__).resolve().parents[1];e=root/'work/navigation-speech-refactor';out=root/'dist/0.8.0-candidate'
sha=lambda p:hashlib.sha256(Path(p).read_bytes()).hexdigest()
read=lambda p:Path(p).read_text(encoding='utf-8-sig')
tests=[]
for p in sorted((root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')):
    t=E.parse(p).getroot();assert all(int(t.get(k))==0 for k in ['failures','errors','skipped'])
    tests.append(dict(name=t.get('name'),tests=int(t.get('tests'))))
assert sum(t['tests'] for t in tests)==232
assert 'BUILD SUCCESSFUL' in read(e/'build-local-final.log')
assert 'PASS 1304 ' in read(e/'apk-checks.txt')
assert 'v2): true' in read(e/'signature.txt')
lint=[dict(id=x.get('id'),severity=x.get('severity')) for x in E.parse(root/'app/build/reports/lint-results-debug.xml').getroot()]
assert lint==[dict(id='OldTargetApi',severity='Warning')]
for n,c in [('contracts-2644.log',7483),('contracts-2645.log',6994),('modes-2644.log',170),('modes-2645.log',170),('aegis-dex.log',15),('aegis-speed-dex.log',10)]:
    assert f'PASS {c} ' in read(e/n),(n,c)
out.mkdir(exist_ok=True)
apk=root/'app/build/outputs/apk/debug/app-debug.apk';name='CleverMap-0.8.0-candidate-debug.apk';shutil.copy2(apk,out/name)
assert sha(apk)=='51a7614ebc31ddae8aceb8c3dd5d8ed6f5e229f50efff6bcdeede15ccdad2370'
for n in ['signature.txt','apk-checks.txt','source-audit.json','interval-corridors.tsv','aegis-interval-audit.json','installed-before.json','contracts-2644.log','contracts-2645.log','modes-2644.log','modes-2645.log','aegis-dex.log','aegis-speed-dex.log']:
    shutil.copy2(e/n,out/n)
verification=out/'verification';verification.mkdir(exist_ok=True)
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):shutil.copy2(p,verification/p.name)
shutil.copy2(root/'app/build/reports/lint-results-debug.xml',verification/'lint-results-debug.xml')
data=dict(version='0.8.0-prototype',versionCode=30,status='LOCAL_CANDIDATE_DEVICE_VALIDATION_PENDING',
    apk=dict(file=name,sha256=sha(apk)),tests=tests,unitTests=232,lint=lint,nativeDexChecks={'26.44':7483,'26.45':6994},
    modes={'26.44':170,'26.45':170},aegisIndependentDexChecks=25,sourceCorridors=108,sourceForwardMatches=108,sourceReverseRejections=108,
    device=dict(installed=False,reason='Phone locked; awaiting user unlock. Original0.7.8 unchanged, no preference/helper writes.',
        failedBaselineRecordings='work/navigation-speech-refactor/device/01-original-settings-with-audio.mp4 and02-original-settings-with-audio.mp4 retained as raw attempts, not functional validation.'),
    tasks=dict(parent='6hx2x9Q3VcrCc6Rr',manual='6hx2xFQRvW3cHpxr',verification='6j2Cc2xC45fQrRpr',interval='6hx54WJ9gpPWJQ3J'),
    pending=['Native settings migration/persistence and all independent switch combinations','Natural turn/enforcement mixed prefix-tail handoff and interrupted recovery','SPEED/TECHNOLOGY/SECTION actual100m tones','Interval native selected-road matching, path drawing/cleanup, entry/finish/invalid estimates','Real device output audio recording and original preference/native sound restoration'],
    notClaimed=['Real-road/BT/Auto/human audibility acceptance','Full HUD acceptance','Provider HTTP repair or formal provider authorization','All108roads device-tested','Periodic average-speed speech'],generatedAt=datetime.now(timezone.utc).isoformat())
text=f'''# CleverMap 0.8.0 本機候選版

已完成原始碼修訂與本機檢查，**尚未完成實機驗證，尚未安裝手機**。手機鎖定使原設定讀取無法完成，已請使用者解鎖；原0.7.8、先前交付及原始錄影均保留。兩段鎖定畫面的嘗試不列為功能／音訊成功證據。

APK SHA256：`{sha(apk)}`；code30，API102，v2簽章。

- 232項JVM測試通過；lint0錯誤，僅既有OldTargetApi警告。
- Maps26.44／26.45原始APK：7483／6994項獨立DEX／產品反射斷言；模式各170項。
- 神盾APK：15項新檢查及10項既有速度時機檢查。
- 108組來源道路由產品解析器通過；正向配對108、反向拒絕108。不是108條道路實測。
- 全部50個mainJava入口／狀態責任已納檢視；相對0.7.8有16個修改、6個新增。

變更：兩個獨立模式開關、路口重要導航優先與未播尾段交接、三類100m短音、避免聲音設定清掉進度、修正Aegis配對ID崩潰，新增預設關閉的區間計時與原生道路範圍。計時需完整來源道路及觀察到起點進入，定位失效／中途進入不提供完整均速；沒有週期均速播報。

待實機：原生控制項保存／重開、路口自然接續與補播、三類短音、區間路線核對／範圍／計時／失效與清理，全程保留實際輸出有聲錄影並還原原設定。原驗證任務及區間任務保持未完成，人工驗收僅由使用者勾選。

研究：`docs/research/aegis-enforcement-intervals-20261114.md`；設計：`docs/navigation-speech-refactor.md`；逐層檢視：`docs/navigation-speech-code-audit.md`；全部播報文字：`docs/voice-content-0.8.0.md`。檢查日誌與JUnit/Lint原始結果隨包附上。
'''
for dest in [out/'verification-report.md',root/'docs/verification/prototype-0.8.0-local.md']:dest.write_text(text,encoding='utf-8')
for dest in [out/'verification-report.json',root/'docs/verification/prototype-0.8.0-local.json']:dest.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
files=[]
for folder in ['app/src','docs','tools','gradle/wrapper']:
    files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts and p.suffix not in ['.apk','.pyc','.class'])
for n in ['AGENTS.md','README.md','build.ps1','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','app/build.gradle']:
    p=root/n
    if p.exists():files.append(p)
files=sorted(set(files));archive=out/'CleverMap-0.8.0-candidate-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(status=data['status'],apk=data['apk'],source=dict(file=archive.name,sha256=sha(archive),files=len(files)),
    files=[dict(path=p.relative_to(out).as_posix(),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(out.rglob('*')) if p.is_file() and p.name!='manifest.json'])
(out/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(dict(apk=data['apk'],source=manifest['source'],status=data['status']),ensure_ascii=False))

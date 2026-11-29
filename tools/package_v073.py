"""Package current 0.7.3 engineering evidence without claiming human/Auto acceptance."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import hashlib,json,re,shutil,zipfile,xml.etree.ElementTree as E
root=Path(__file__).resolve().parents[1];e=root/'work/proximity-chimes-v073';device=e/'device'
read=lambda p:p.read_text(encoding='utf-8-sig');sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
apk=root/'app/build/outputs/apk/debug/app-debug.apk';meta=json.loads(read(apk.parent/'output-metadata.json'))['elements'][0]
version='0.7.3-prototype';assert meta['versionName']==version
assert 'BUILD SUCCESSFUL' in read(e/f'build-code{meta["versionCode"]}.log')
assert read(e/'signature.txt').startswith('Verifies')
assert '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in read(e/'signature.txt')
tests={};xmls=sorted((root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'))
for p in xmls:
    t=E.parse(p).getroot();assert all(int(t.get(k))==0 for k in ['failures','errors','skipped']);tests[t.get('name')]=int(t.get('tests'))
lint=root/'app/build/reports/lint-results-debug.xml'
assert [(x.get('id'),x.get('severity')) for x in E.parse(lint).getroot()]==[('OldTargetApi','Warning')]
checks={}
for name in ['apk.txt','compatibility-apk.txt','native-renderer.txt','cross-26.44.txt','cross-26.45.txt','chimes-26.44.txt','chimes-26.45.txt','route-26.44.txt','route-26.45.txt','provider-26.44.txt','provider-26.45.txt']:
    matches=list(re.finditer(r'^PASS (\d+) ',read(e/name),re.MULTILINE));assert matches,name;checks[name]=int(matches[-1].group(1))
assert not re.search(r'MISSING|=> null',read(e/'semantic-generate.txt'))
final=json.loads(read(device/'final-state.json'));runs=json.loads(read(device/'results.json'));original=json.loads(read(device/'original-settings.json'))
assert final['installedApkSha256']==sha(apk) and final['hashMatches']
assert final['mockPackageRemoved'] and not final['navigationServiceActive']
assert final['voiceEnabled']==original['使用 Maps 語音提醒（原型）'] and final['passedEnabled']==original['通過後提醒']
assert final['chimesEnabled']==original['最後 100 公尺提示音'] and final['tone']==original['tone']
assert (final['accelerometerRotation'],final['userRotation'],final['locationEnabled'])==('1','0','true')
assert runs['apkSha256']==sha(apk)
settings=json.loads(read(device/'settings-results.json'));assert [c['choice'] for c in settings['cases'] if c['persisted']]==[1,2,3,4,5]
for case in runs['cases']:
    assert case['chimeStarted']>=1 and case['chimeFinished']>=1 and case['thirdTarget']==150 and case['thirdFinished']
    assert case['noOwnOverlap'] and case['allChimeSubmissionsWithinHundred'] and case['spokenCountdownCount']==0
    assert json.loads(read(device/f'tone{case["tone"]}-binding.json'))['apkSha256']==sha(apk)
old=root/'dist/0.7.2-prototype';assert sha(old/'CleverMap-0.7.2-prototype-debug.apk')=='ac15a3c210b57091ee11a026b5ad023add070c5a45ca6aceead9f68887fee8a2'
assert sha(old/'CleverMap-0.7.2-prototype-source.zip')=='dbbb63d46a67a0d3ad4c6d78f318c9ab4d6052303c4c5d9e8c95eb5cea3c0402'
with zipfile.ZipFile(old/'CleverMap-0.7.2-prototype-source.zip') as z:
    changes=sorted(p.relative_to(root).as_posix() for p in (root/'app/src').rglob('*') if p.is_file()
                   and (p.relative_to(root).as_posix() not in z.namelist() or z.read(p.relative_to(root).as_posix())!=p.read_bytes()))
record=dict(version=version,versionCode=meta['versionCode'],timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),
            apkSha256=sha(apk),tests=tests,testTotal=sum(tests.values()),lint=dict(errors=0,warnings=1,warning='OldTargetApi'),
            checks=checks,sourceChanges=changes,semanticAssetSha256=sha(root/'app/src/main/assets/host-semantics.dat'),
            voiceContract='user-configured third preserved; five native single-choice tones; progressively closer chimes inside100m after third fully finishes',
            toneMapping=['03 da_navigation_chimes_pah_dee','04 da_navigation_chimes_pah_dum','08 da_traffic_report_ding_dong','11 da_traffic_report_too_loo','14 test_sound'],
            defaultTone='提示 - 1',nativeSettings=settings,hudAccepted=False,
            runs=runs,finalState=final,humanAudibilityVerified=False,androidAutoTested=False,bluetoothTested=False,
            maps2645RuntimeTested=False,manual='6hx2xFQRvW3cHpxr',parent='6hx2x9Q3VcrCc6Rr',historical072Preserved=True)
report=root/'docs/verification/prototype-0.7.3.json';report.write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
report.with_suffix('.md').write_text(f'''# CleverMap 0.7.3 五音近距離提醒驗證

{record['timeAsiaTaipei']}。使用者選定的五個Google Maps內建音檔已作為原生單選項「提示 - 1」到「提示 - 5」。預設提示 - 1，保留既有第三段距離；第三段完整播放後，最後100公尺內改播選定提示音，接近時縮短空檔。設定路徑：Maps「測速照相」→「語音提醒」→「測速照相」→「選擇提示音」。[接線與排程設計](../proximity-chimes-design.md)。

| 選項 | 原選擇編號及音檔 |
| --- | --- |
| 提示 - 1 | 03 da_navigation_chimes_pah_dee |
| 提示 - 2 | 04 da_navigation_chimes_pah_dum |
| 提示 - 3 | 08 da_traffic_report_ding_dong |
| 提示 - 4 | 11 da_traffic_report_too_loo |
| 提示 - 5 | 14 test_sound |

交付：[APK](../../dist/{version}/CleverMap-{version}-debug.apk)、[原始碼](../../dist/{version}/CleverMap-{version}-source.zip)、[SHA256](../../dist/{version}/SHA256SUMS.txt)。code{meta['versionCode']}，APK `{sha(apk)}`，安裝設備雜湊相同。libxposed API102-only、原debug簽章；模組不另包音檔或使用第二個播放器。

## 本機及雙APK檢查

{sum(tests.values())} JVM測試零失敗／錯誤／跳過；Lint零錯誤、1項原有OldTargetApi警告。兩份真實Maps26.44／26.45的production+獨立DEX {checks['cross-26.44.txt']}／{checks['cross-26.45.txt']}斷言；各12項sound-only／raw資源／provider查核，各18項路線提醒及6項語系／回呼／原生音長查核。APK {checks['apk.txt']}、語意資產12、原生renderer11項通過。初輪測試發現關閉新音效時既有第三段300公尺的固定倒數被GPS跳動條件影響，修正後全數通過；失敗log保留。

原生`PREROLL_SOUND_ONLY`與raw ID直接走宿主音檔provider，沒有把檔名或空字串拿去合成語音。沿用TRAFFIC_REPORT分類、靜音及SerialExecutor佇列。第三段完整結束才開啟此點位音效；音效同時最多一個；下一句須滿足空檔及實際向前2公尺，車速／原生音長仍須有足夠播完空間。導航新工作可取消自己的提示，過點／停止／改道會失效，不補播過時音效。code22另補過點鎖定：即使關閉「已通過」語音，GPS小幅回飄至前方也不重啟相同pass的音效；此回飄邊界是JVM驗證，沒有冒稱實機GPS回飄驗收。

## 原生設定及公開模擬

Nothing A142／Android16／Maps26.44，code21五個選項都逐一選擇、程序重啟並讀回保存；[實機選單](../../work/proximity-chimes-v073/device/native-five-options.png)。原三段1000／300／150公尺未改寫。公開路線與真實公告點位模擬，code21採提示1與音長較長的提示5；補過點鎖定後，最終code22另重跑提示5，最終case綁定上述交付APK。已核對code21→22的Settings、AlertPreferences、ProximityTone、NativeAlertHost、ModuleEntry指令／常數／引用及23項資源/asset完全相同，因此保存既有五音設定與提示1有效證據，沒有重跑未變動介面。JSON明確分列最終與先前APK。

```json
{json.dumps(runs,ensure_ascii=False,indent=2)}
```

這些是宿主STARTED／FINISHED_AUDIO與沿路距離事件，沒有以合成座標假造相機，也不代表喇叭／藍牙人工聽感。距離與播放器啟動會有誤差，導航插入或無足夠播完空間時略過，不能保證任何車速都能在100公尺內播放同樣次數。提示2／3／4完成選單保存及兩版音檔接線，沒有額外聲稱它們已各跑完整行駛實測。26.45只作桌面契約，沒有該版實機音效結果。

## 還原與未完成項

已停止導航、移除GPS／network測試提供者及mock工具，旋轉還原1／0、定位維持true。語音總開關還原{str(final['voiceEnabled']).lower()}、通過提示{str(final['passedEnabled']).lower()}、近距離音效{str(final['chimesEnabled']).lower()}、選音{final['tone']}。重測時請開啟Maps「使用 Maps 語音提醒（原型）」。新正式原型留在手機，歷史0.7.2與之前APK/source原雜湊保留。

綠色導航卡片、目前路段速限與時速紅框仍沿原HUD未完成任務，不因這次五音設定交付而宣稱完成。原生提示音的人工聽感、真實加減速、靜音／只提醒／藍牙組合、長時／GPS跳動／改道、科技／區間完整行車及Android Auto仍沿[原人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)，保持user-only/open；區間計時／著色與GeoXP完整點選也未完成。無帳戶、歷史或Git發布。

證據`work/proximity-chimes-v073`，檢查點`work/tracking-proximity-chimes.json`。同父6hx2x9Q3VcrCc6Rr；implementation6hxGMm3rmQ5767Xr、verification6hxGMm4QH7PFq8Rr，原HUD父子及人工任務保持。
''',encoding='utf-8')
delivery=root/'dist'/version;out=delivery/'verification';out.mkdir(parents=True,exist_ok=True)
for p in [e/f'build-code{meta["versionCode"]}.log',e/'build-code21.log',e/'build-code21-fixed.log',e/'unchanged-five-options.txt',e/'unchanged-resources.json',e/'signature.txt',e/'manifest.txt',e/'semantic-generate.txt',
          *[e/n for n in checks],lint,lint.with_suffix('.txt'),report,report.with_suffix('.md'),root/'docs/proximity-chimes-design.md',root/'docs/prototype-0.7.3-design.md',*xmls]:shutil.copyfile(p,out/p.name)
for p in device.iterdir():
    if p.is_file() and p.suffix in ['.json','.log','.png','.xml','.txt'] and p.name not in ['settings.xml','initial-ui.xml','public.png']:shutil.copyfile(p,out/p.name)
prior=out/'code21';prior.mkdir(exist_ok=True)
for p in (device/'code21').iterdir():
    if p.is_file():shutil.copyfile(p,prior/p.name)
for p in [e/'run_device.py',e/'device_settings.py',e/'summarize_device.py',e/'finalize_device.py']:shutil.copyfile(p,out/p.name)
target=delivery/f'CleverMap-{version}-debug.apk';shutil.copyfile(apk,target)
files=[root/n for n in ['.gitignore','AGENTS.md','README.md','settings.gradle','build.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for folder in ['app/src','gradle','tools','docs','data']:files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
archive=delivery/f'CleverMap-{version}-source.zip';files=sorted(set(files))
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist())==len(files)
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
(delivery/'SHA256SUMS.txt').write_text('\n'.join(f'{sha(p)}  {p.name}' for p in [target,archive])+'\n',encoding='utf-8')
p=root/'work/tracking-proximity-chimes.json';s=json.loads(read(p));s.update(stage='delivery-final-readback',delivery=dict(apkSha256=sha(apk),sourceSha256=sha(archive),versionCode=meta['versionCode'],sourceFilesVerified=len(files)),restorationRequired=False,pendingExternalWrites=[],next='Complete proximity-tone engineering readbacks; original parent/manual/HUD stay open')
p.write_text(json.dumps(s,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(s['delivery']))

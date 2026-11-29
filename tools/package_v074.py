from pathlib import Path
from datetime import datetime,timezone,timedelta
import hashlib,json,re,shutil,zipfile,xml.etree.ElementTree as E

root=Path(__file__).resolve().parents[1];e=root/'work/short-chimes-v074';device=e/'device'
read=lambda p:Path(p).read_text(encoding='utf-8-sig')
sha=lambda p:hashlib.sha256(Path(p).read_bytes()).hexdigest()
apk=root/'app/build/outputs/apk/debug/app-debug.apk'
meta=json.loads(read(apk.parent/'output-metadata.json'))['elements'][0]
version='0.7.4-prototype';assert meta['versionName']==version and meta['versionCode']==24
assert 'BUILD SUCCESSFUL' in read(e/'build-code24.log')
assert read(e/'signature.txt').startswith('Verifies')
assert '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in read(e/'signature.txt')
tests={};xmls=sorted((root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'))
for p in xmls:
    t=E.parse(p).getroot();assert all(int(t.get(k))==0 for k in ['failures','errors','skipped']);tests[t.get('name')]=int(t.get('tests'))
assert sum(tests.values())==153
lint=root/'app/build/reports/lint-results-debug.xml'
assert [(x.get('id'),x.get('severity')) for x in E.parse(lint).getroot()]==[('OldTargetApi','Warning')]
checks={}
for name in ['apk.txt','compatibility-apk.txt','native-renderer.txt','cross-26.44.txt','cross-26.45.txt','chimes-26.44.txt','chimes-26.45.txt','route-26.44.txt','route-26.45.txt','provider-26.44.txt','provider-26.45.txt']:
    matches=list(re.finditer(r'^PASS (\d+) ',read(e/name),re.MULTILINE));assert matches,name;checks[name]=int(matches[-1].group(1))
assert not re.search(r'MISSING|=> null',read(e/'semantic-generate.txt'))
previews=json.loads(read(device/'preview-results.json'));runs=json.loads(read(device/'results.json'));final=json.loads(read(device/'final-state.json'))
recording=json.loads(read(device/'recorded/recording-results.json'))
original=json.loads(read(device/'original-settings.json'));initial=json.loads(read(device/'initial-device.json'))
assert all(v['apkSha256']==sha(apk) for v in [previews,runs])
assert recording['apkSha256']==sha(apk) and recording['passedFinished'] and recording['screenOnlyNoAudio']
assert recording['route']['playerCapsWithinHalfSecond'] and recording['durationSeconds']>200
assert sha(device/'recorded'/recording['video'])==recording['videoSha256']
assert [c['tone'] for c in previews['cases']]==[1,2,3,4,5,5]
assert max(c['finishedMs'] for c in previews['cases'])<=500 and max(previews['capsMs'])<=500
assert previews['repeatedSameChoice'] and previews['restartPersisted'] and previews['pausedCancellation']
assert final['installedApkSha256']==sha(apk) and final['settings']==original
assert final['mockPackageRemoved'] and not final['navigationServiceActive']
assert (final['rotation'],final['userRotation'],final['location'])==(initial['rotation'],initial['userRotation'],initial['location'])
for case in runs['cases']:
    assert case['thirdTarget']==150 and case['thirdFinished'] and case['chimeStarted']>=1
    assert case['noOwnOverlap'] and case['allChimeSubmissionsWithinHundred'] and case['allChimesAfterFullThird'] and case['noChimeStartsAfterPassed']
    assert case['playerCapsWithinHalfSecond'] and max(case['capsMs'])<=500 and case['spokenCountdownCount']==0
old=root/'dist/0.7.3-prototype'
assert sha(old/'CleverMap-0.7.3-prototype-debug.apk')=='c3d18b83d3a2836a95869fdd0fcbdf03387ebe13aa9773b5a69614750bd7bcd6'
assert sha(old/'CleverMap-0.7.3-prototype-source.zip')=='302248aa9e1f53f4cab1ecf782f51ba3518a66431da177d6a47333a83380a45e'
with zipfile.ZipFile(old/'CleverMap-0.7.3-prototype-source.zip') as z:
    changes=sorted(p.relative_to(root).as_posix() for p in (root/'app/src').rglob('*') if p.is_file() and (p.relative_to(root).as_posix() not in z.namelist() or z.read(p.relative_to(root).as_posix())!=p.read_bytes()))
record=dict(version=version,versionCode=24,timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),apkSha256=sha(apk),
    tests=tests,testTotal=sum(tests.values()),lint=dict(errors=0,warnings=1,warning='OldTargetApi'),checks=checks,sourceChanges=changes,
    previews=previews,runs=runs,recording=recording,finalState=final,targetCameraLimitSource='hit.camera().limit()',configuredDistancesPreserved=[1000,300,150],
    audioControl='native PlaybackParams speed + independent 450ms silence/pause cap, native finish/release',
    completeOriginalClipsGuaranteed=False,historical073Preserved=True,humanAudibilityVerified=False,bluetoothTested=False,androidAutoTested=False,maps2645RuntimeTested=False,hudAccepted=False,
    parent='6hx2x9Q3VcrCc6Rr',manual='6hx2xFQRvW3cHpxr')
report=root/'docs/verification/prototype-0.7.4.json';report.write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
preview_times='／'.join(str(c['finishedMs']) for c in previews['cases'])
case=runs['cases'][0]
report.with_suffix('.md').write_text(f'''# CleverMap 0.7.4 半秒提示音驗證

{record['timeAsiaTaipei']}。code24；APK `{sha(apk)}`，手機已安裝並讀回相同雜湊。[APK](../../dist/{version}/CleverMap-{version}-debug.apk)、[來源](../../dist/{version}/CleverMap-{version}-source.zip)、[SHA256](../../dist/{version}/SHA256SUMS.txt)。[設計與控制範圍](../short-chimes-design.md)。

## 交付行為

五個音效保持「提示 - 1」至「提示 - 5」與原03／04／08／11／14對應。使用Maps原生音檔與播放器，加速並在450ms停止自己的音效；尾端可能截短。原生導航語音不調速、不截斷。點選選項立即試聽，重選同值也有效，無需開啟語音總開關；設定Activity暫停取消試聽。第三段原設定150公尺完整播報後，100公尺內才改短音效，漸近縮短空檔，通過後停止。

測速照相第一段：`前方1公里測速照相，速限60公里`；超速則`前方1公里測速照相，速限60公里，已超速`。速限來自目標相機公告資料。沒有目前時速或「未超速」字樣；缺失／過期資料不推測狀態。第二、三段超速仍加整數目前時速與「已超速」。科技執法與區間規則保留。

## 本機與雙APK

{sum(tests.values())} JVM測試，零失敗／錯誤／跳過。Lint零錯誤，1項原有OldTargetApi警告。真實Maps26.44／26.45語意與獨立DEX {checks['cross-26.44.txt']}／{checks['cross-26.45.txt']}項；各17項音效factory／provider／prepare／MediaPlayer入口，路線各18、語音各6。APK {checks['apk.txt']}、相容性12、renderer11。沿用libxposed API102及原debug簽章。

新增MediaPlayer入口以已解析的原生播放介面子型別、無參數MediaPlayer回傳方法和原生prepare／start呼叫關係辨識，沒有版號或固定R8類名相容表。26.45僅桌面查核，沒有該版實機聲音結果。

## Nothing A142／Android16／Maps26.44

原生五選項實際點選，另重選提示5一次。六次從STARTED至原生完成回呼為{preview_times}ms；獨立停止控制{previews['capsMs']}ms。暫停Activity於{previews['pausedCancellation'][0]['pausedMs']}ms取消，重啟後讀回保存。總開關原為OFF，試聽未開啟它。首次重啟核對被mock工具安裝確認擋住，關閉確認後補讀同一設定；code24六段音效有效證據未重跑或替換。

公開路線的真實公告相機模擬：第一段原生NETWORK_PREFETCHED播放完整結束於994m／設定1000m；第三段設定{case['thirdTarget']}m完整結束於{case['thirdFinishRemaining']}m。提示5有{case['chimeStarted']}次CHIME開始、{case['chimeFinished']}次完成；提交距離{case['chimeSubmitRemaining']}m，完成距離{case['chimeFinishRemaining']}m，停止控制{case['capsMs']}ms，完成回呼耗時{case['completionElapsedMs']}ms。各音效後空檔{case['postAudioGapsSeconds']}秒；無自己的音效互相重疊、無第三段完成前的音效、無過點後音效，已通過完成{case['passedFinished']}次。不是實際道路行駛或人耳聽感證明。

code23僅加速但未加時間上限的反例保留：六次原生完成約995–1321ms，未被當成半秒通過；code24才符合上述觀測結果。最初跨版本抽象介面無法唯一解析及NewApi lint失敗紀錄保留，已改行為辨識及相容集合API，沒有壓制lint或綁死版本。

## 使用者要求的實機畫面錄影

[觀看影片與跳轉時間點](../../dist/{version}/recording/觀看實機測試.html)、[MP4](../../dist/{version}/recording/CleverMap-0.7.4-device-test.mp4)。同一code24／相同APK，{recording['durationSeconds']}秒，540×1200，影片SHA256 `{recording['videoSha256']}`。前段依序選提示1–5自動試聽，後段選回提示2進行公開路線模擬。影片僅畫面，未收錄系統聲音；不是實際道路行駛。時間點為錄影操作紀錄，約略提前2秒方便跳轉。已核對MP4容器、影格尺寸、影片長度及原始錄影雜湊。

這次額外錄影的提示2有{recording['route']['chimeStarted']}次短音效，停止控制{recording['route']['capsMs']}ms；第三段設定150m完整結束於{recording['route']['thirdFinishRemaining']}m，無自己音效互相重疊、通過後沒有再播。錄影證據與先前提示5分開保存，不覆寫有效紀錄。

## 設備還原與人工驗收

原設定已讀回還原：語音總開關{original['使用 Maps 語音提醒（原型）']}、通過提醒{original['通過後提醒']}、最後100公尺提示音{original['最後 100 公尺提示音']}、{original['tone']}；旋轉{final['rotation']}／{final['userRotation']}，定位{final['location']}。導航已停止，mock GPS/network provider及工具已移除。原三段1000／300／150未改寫。需要實際導航提醒時請自行開啟「使用 Maps 語音提醒（原型）」。

聲音辨識度、實際喇叭／藍牙輸出、車載延遲與真實加減速仍由[原人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)處理，代理不代勾。原父任務與未完成HUD、區間計時／著色／完整點選驗證保持原狀。沒有Android Auto、帳戶／歷史存取或Git發布。0.1–0.7.3歷史交付保留。

證據`work/short-chimes-v074`；續接`work/tracking-short-chimes.json`。
''',encoding='utf-8')
delivery=root/'dist'/version;out=delivery/'verification';out.mkdir(parents=True,exist_ok=True)
for p in [*e.glob('build-code*.log'),e/'signature.txt',e/'manifest.txt',e/'semantic-generate.txt',*[e/n for n in checks],lint,lint.with_suffix('.txt'),report,report.with_suffix('.md'),root/'docs/short-chimes-design.md',*xmls]:shutil.copyfile(p,out/p.name)
for p in device.iterdir():
    if p.is_file() and p.suffix in ['.json','.log','.png','.xml','.txt']:shutil.copyfile(p,out/p.name)
for p in e.glob('*.py'):shutil.copyfile(p,out/p.name)
recordout=delivery/'recording';recordout.mkdir(exist_ok=True)
for p in (device/'recorded').iterdir():
    if p.is_file() and p.suffix in ['.mp4','.html','.json','.log','.txt','.png']:shutil.copyfile(p,recordout/p.name)
target=delivery/f'CleverMap-{version}-debug.apk';shutil.copyfile(apk,target)
files=[root/n for n in ['.gitignore','AGENTS.md','README.md','settings.gradle','build.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for folder in ['app/src','gradle','tools','docs','data']:files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
archive=delivery/f'CleverMap-{version}-source.zip';files=sorted(set(files))
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist())==len(files)
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
(delivery/'SHA256SUMS.txt').write_text('\n'.join(f'{sha(p)}  {p.relative_to(delivery).as_posix()}' for p in [target,archive,recordout/recording['video'],recordout/'觀看實機測試.html'])+'\n',encoding='utf-8')
p=root/'work/tracking-short-chimes.json';v=json.loads(read(p));v.update(stage='delivery-final-readback',delivery=dict(apkSha256=sha(apk),sourceSha256=sha(archive),versionCode=24,sourceFilesVerified=len(files)),restorationRequired=False,pendingExternalWrites=[],next='Complete short-chimes verification readback; original parent/manual/HUD remain open')
p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n',encoding='utf-8');print(json.dumps(v['delivery']))

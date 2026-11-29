"""Package verified production native-voice repair; never operates the device."""
from pathlib import Path
from datetime import datetime, timezone, timedelta
import hashlib
import json
import re
import shutil
import zipfile
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
evidence = root / 'work/voice-repair-v071'
version = '0.7.1-prototype'
read = lambda p: p.read_text(encoding='utf-8-sig')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest()
apk = root / 'app/build/outputs/apk/debug/app-debug.apk'
metadata = json.loads(read(apk.parent / 'output-metadata.json'))['elements'][0]
assert metadata['versionName'] == version and metadata['versionCode'] == 12
assert 'BUILD SUCCESSFUL' in read(evidence / 'build-production.log')
assert read(evidence / 'signature.txt').startswith('Verifies')
assert '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in read(evidence / 'signature.txt')
tests = {}
test_files = sorted((root / 'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'))
for p in test_files:
    x = ET.parse(p).getroot()
    assert all(int(x.get(k)) == 0 for k in ['failures', 'errors', 'skipped'])
    tests[x.get('name')] = int(x.get('tests'))
assert sum(tests.values()) == 111
lint = root / 'app/build/reports/lint-results-debug.xml'
assert [(x.get('id'), x.get('severity')) for x in ET.parse(lint).getroot()] == [('OldTargetApi', 'Warning')]
checks = {'apk.txt': 520, 'compatibility-apk.txt': 12, 'native-renderer.txt': 11,
          'cross-26.44.txt': 5406, 'cross-26.45.txt': 5355,
          'route-26.44.txt': 18, 'route-26.45.txt': 18,
          'provider-26.44.txt': 4, 'provider-26.45.txt': 4}
for name, expected in checks.items():
    assert re.search(rf'PASS {expected} ', read(evidence / name)), name
with zipfile.ZipFile(apk) as z:
    dex = b''.join(z.read(n) for n in z.namelist() if re.fullmatch(r'classes\d*\.dex', n))
    for forbidden in [b'CleverMapVoiceReplay', b'CONTROLLED_PUBLIC_PROMPT_REPLAY', b'CleverMapVoiceProbe',
                      b'clevermap-owned-voice.audio', b'clevermap-native-voice-test.audio',
                      '這是 Google 地圖內建語音播報測試'.encode('utf-8'), b'This is a Google Maps native voice test']:
        assert forbidden not in dex, forbidden

device = evidence / 'device'
final = json.loads(read(device / 'final-state.json'))
initial = json.loads(read(device / 'initial.json'))
assert final['hashMatches'] and final['installedApkSha256'] == sha(apk)
assert final['mockPackageRemoved'] and not final['navigationServiceActive'] and not final['voiceEnabled']
assert final['accelerometerRotation'] == initial['rotation'] and final['userRotation'] == initial['userRotation']
assert final['locationEnabled'] == initial['location']
phase1 = json.loads(read(device / 'phase1-result.json'))
assert phase1['admitted'] and phase1['started'] < phase1['finishedAudio']
assert sha(device / 'phase1-probe.apk') == phase1['apkSha256']
within = read(device / 'within-speed.log')
over = read(device / 'overspeed-production.log')
collision = read(device / 'overspeed-collision-snapshot.log')
assert len(re.findall(r'state=WITHIN FINISHED_AUDIO audio=NETWORK_PREFETCHED', within)) == 2
assert len(re.findall(r'state=OVER FINISHED_AUDIO audio=NETWORK_PREFETCHED', over)) == 1
for log, state in [(within, 'WITHIN'), (over, 'OVER')]:
    assert re.search(rf'Reminder 1 .*state={state} NEVER_PLAYED', log)
    assert re.search(rf'Reminder 2 .*state={state} STARTED', log)
assert 'CONTROLLED_PUBLIC_PROMPT_REPLAY' in collision
assert collision.index('00:39:51.924') < collision.index('00:39:52.014') < collision.index('00:39:57.227')
old = root / 'dist/0.7.0-prototype/CleverMap-0.7.0-prototype-debug.apk'
assert sha(old) == initial['apkSha256'] == 'a2a1ab72620c1123ed898003bc4f2fb41efbf5c0dc4f3b00ef6a3498142b858e'
old_source = old.with_name('CleverMap-0.7.0-prototype-source.zip')
with zipfile.ZipFile(old_source) as z:
    current = {p.relative_to(root).as_posix(): p for p in (root / 'app/src').rglob('*') if p.is_file()}
    assert all(n in current for n in z.namelist() if n.startswith('app/src/'))
    changes = sorted(n for n, p in current.items() if n not in z.namelist() or z.read(n) != p.read_bytes())

record = dict(version=version, versionCode=12,
              timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),
              scope='native network speech repair, playback-aware retries and navigation priority',
              apkSha256=sha(apk), testTotal=111, tests=tests, checks=checks,
              lint=dict(errors=0, warnings=1, warning='OldTargetApi'),
              voiceDefaultEnabled=False, voiceLanguages=['zh', 'en'], sourceChanges=changes,
              semanticAssetSha256=sha(root/'app/src/main/assets/host-semantics.dat'),
              device=dict(model='Nothing A142', android=16, sdk=36, maps='26.44.06.1006895251', mapsCode=1068856906,
                          simulatedPublicRoute=True, phase1=phase1, productionWithinFinished=2,
                          productionOverFinished=1, productionUnplayedRetried=['WITHIN','OVER'],
                          controlledNativeReplay=dict(testOnly=True, ownCancelled='00:39:51.924',
                                                     nativeStarted='00:39:52.014', nativeFinished='00:39:57.227'),
                          finalState=final),
              humanAudibilityVerified=False, bluetoothTested=False, androidAutoTested=False,
              allThreeStagesRuntimeTested=False, allEnforcementKindsRuntimeTested=False,
              maps2645RuntimeTested=False, noVersionAllowlist=True, testProbeInDeliveredApk=False,
              historicalDelivery=dict(version='0.7.0-prototype', apkSha256=sha(old), sourceSha256=sha(old_source)),
              todoist=dict(parent='6hx2x9Q3VcrCc6Rr', manual='6hx2xFQRvW3cHpxr',
                           playback='6hxFVj5pPPV8JCCr', coordination='6hxFVj9C8F3q56mJ', verification='6hxFVj9R3CxHmFQr'))
report = root / 'docs/verification/prototype-0.7.1.json'
report.write_text(json.dumps(record, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
report.with_suffix('.md').write_text(f'''# CleverMap 0.7.1 原生語音修復驗證

{record['timeAsiaTaipei']}。先證實 Maps 內建固定句播報，再接回測速與導航共用原生佇列。正式版在模擬公開路線完成未超速兩次、已超速一次完整播放。導航優先、未播放後重試，以及受控的播放途中讓出導航均有設備事件記錄。事件記錄不等同人工聽到實體喇叭或車機驗收。

交付：[APK](../../dist/{version}/CleverMap-{version}-debug.apk)、[原始碼](../../dist/{version}/CleverMap-{version}-source.zip)、[SHA256](../../dist/{version}/SHA256SUMS.txt)。code12，APK SHA256 `{record['apkSha256']}`，沿用原 debug 簽章，libxposed API102-only。已留在接入的 Nothing A142 上，設備 APK 雜湊完全一致。

## 修復內容

Maps 使用網路語音時，本機 TTS 可能是 null。先前依賴本機語系而放棄提醒；現在讀同一原生網路請求的 Locale，原生語音仍負責合成、靜音、路由與播放。提醒開始播放才消耗階段，未播放則重新評估，避免移動造成完整句子不斷變化而漏播。增加實際就緒 job 的播放前檢查，僅取消自己持有的語音，原生導航優先。詳細時效及設計見[修復說明](../native-voice-repair.md)。

## 自動與靜態檢查

| 項目 | 結果 |
| --- | --- |
| 離線正式 APK 建置 | 通過 |
| JVM | 111，零失敗／錯誤／跳過 |
| Lint | 零錯誤，原有 OldTargetApi 警告1項 |
| Maps26.44 正式解析／獨立 DEX | 5406 斷言 |
| Maps26.45 正式解析／獨立 DEX | 5355 斷言 |
| 提醒原生契約 | 兩份 APK 各18斷言 |
| 網路 Locale／原生 callback | 兩份 APK 各4檢查 |
| APK／語意資產／原生 renderer | 520／12／11斷言 |
| 測試工具隔離 | 正式 DEX 不含固定句、重播、音訊匯出識別字串 |
| 歷史交付 | 原0.7 APK雜湊不變，原app/src無刪除 |

新增6個JVM測試涵蓋無本機TTS的網路Locale結構、歧義拒絕、不相關及static getter拒絕、移動文字變化與狀態／時效、舊路線回呼隔離、暫時過期的候選仍可由播放階段重新檢查。26.45僅桌面契約驗證，未測該版本的實機聲音。

## 設備結果

Nothing A142／Android16（SDK36），Maps26.44.06.1006895251／1068856906，原生語系zh-Hant-TW。測試為實際 Maps 導航加 GPS／network 測試提供者，沿既有公開路線與真實公告測速點；沒有虛構相機、實際駕車或讀取私人位置歷史。輸入速度15與20m/s，超速狀態依Maps原生速度值判斷，不把模擬輸入值直接當成畫面速度。

| 情境 | 觀察 |
| --- | --- |
| 先測固定句 | 00:22:15.964 STARTED→00:22:19.839 FINISHED_AUDIO，NETWORK_PREFETCHED |
| 正式版未超速 | 00:32:19.435→28.065及33.670→42.344，兩次完整播放 |
| 正式版已超速 | 00:41:45.711→54.352，一次完整播放 |
| 自然導航優先 | 兩種速度狀態均先出現NEVER_PLAYED；同一階段稍後重試成功 |
| 播放中導航優先 | 隔離測試版於測速開始1.5秒後重播同路線原生提示；00:39:51.924 own CANCELLED，52.014 native STARTED，57.227 native FINISHED_AUDIO |
| 通過點位 | 已超速第三段開始後於通過點位時CANCELLED，未把取消當作完整播完 |

受控重播與固定句只存在隔離測試版，未交付；約90毫秒的間隔是本次取消回呼到原生開始回呼的間隔，不是通用延遲保證或聲學量測。所有成功播報的來源為NETWORK_PREFETCHED。生產日誌只記錄類別／階段／狀態／事件，沒有提示全文或座標。

## 還原與人工待辦

已停止測試導航並移除兩個定位測試提供者及專用模擬套件，清理裝置暫存；原定位啟用true、旋轉1／0維持不變。保留正式0.7.1，未留下重播版。語音開關已還原為本輪開始時的false；再次測試需在Maps「測速照相」打開「使用 Maps 語音提醒（原型）」。原0.7 APK備份仍在work。

待使用者聽感確認：實體喇叭、實際行車、藍牙與靜音／只提醒組合；三段及三類完整覆蓋、長時間改道／快速切換。Android Auto未測且車機標記未實作。區間計時著色、GeoXP詳情及科技公告缺漏維持原未完成範圍。原父／完整alerts／routeverification維持open；[原人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)僅由使用者勾選。

## 證據與重現

本輪原始證據在[work/voice-repair-v071](../../work/voice-repair-v071)，交付verification內附正式建置、兩APK契約、簽章、測試XML／lint、固定句及模擬導航事件與最終設備讀回。過程中的失敗嘗試保留於work，不把未播或取消計為成功。完整修復版使用`build.ps1 -Offline`；結構工具為`VerifyCrossVersion --parity`、`VerifyRouteEnhancements`及`VerifyNativeVoice`，需自行取得公開Maps APK與既有JADX依賴。原始碼不散布Maps APK、debug私鑰或裝置私人資料。

沿原父6hx2x9Q3VcrCc6Rr，固定句／協調／驗證子任務分別為6hxFVj5pPPV8JCCr／6hxFVj9C8F3q56mJ／6hxFVj9R3CxHmFQr；[續接檢查點](../../work/tracking-native-voice-repair.json)。沒有Git發布。
''', encoding='utf-8')

delivery = root / 'dist' / version
out = delivery / 'verification'
out.mkdir(parents=True, exist_ok=True)
for p in [evidence/'build-production.log', evidence/'manifest.txt', evidence/'signature.txt',
          evidence/'generate-final.txt', *[evidence/n for n in checks], lint, lint.with_suffix('.txt'),
          report, report.with_suffix('.md'), root/'docs/native-voice-repair.md', *test_files]:
    shutil.copyfile(p, out/p.name)
for name in ['phase1-result.json', 'phase1-positive.txt', 'within-speed.log', 'overspeed-production.log',
             'overspeed-collision-snapshot.log', 'final-state.json', 'mock-cleanup.txt']:
    shutil.copyfile(device/name, out/name)
target = delivery / f'CleverMap-{version}-debug.apk'
shutil.copyfile(apk, target)
files = [root/n for n in ['.gitignore', 'AGENTS.md', 'README.md', 'settings.gradle', 'build.gradle',
                          'gradle.properties', 'gradlew', 'gradlew.bat', 'build.ps1', 'app/build.gradle']]
for folder in ['app/src', 'gradle', 'tools', 'docs', 'data']:
    files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files = sorted(set(files))
archive = delivery / f'CleverMap-{version}-source.zip'
with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as z:
    for p in files:
        z.write(p, p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist()) == len(files)
    for p in files:
        assert z.read(p.relative_to(root).as_posix()) == p.read_bytes()
(delivery/'SHA256SUMS.txt').write_text('\n'.join(f'{sha(p)}  {p.name}' for p in [target, archive])+'\n', encoding='utf-8')
tracking = root / 'work/tracking-native-voice-repair.json'
state = json.loads(read(tracking))
record.update(sourceFilesVerified=len(files), sourceSha256=sha(archive))
state.update(stage='delivery-ready-final-readback', delivery=record, restorationRequired=False,
             temporaryVoice=False, deviceStage='production-0.7.1-retained-mock-removed-voice-restored-off',
             nextStep='Record final verification evidence and read back original Todoist states; manual remains user-only',
             pendingExternalWrites=[])
tracking.write_text(json.dumps(state, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
print(json.dumps(dict(apk=str(target), apkSha256=sha(target), sourceFiles=len(files), sourceSha256=sha(archive))))

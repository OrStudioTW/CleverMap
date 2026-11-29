"""Package the verified staged-speech build and scoped device evidence. No device operations."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import hashlib,json,re,shutil,zipfile
import xml.etree.ElementTree as ET

root=Path(__file__).resolve().parents[1]
evidence=root/'work/voice-stages-v072';device=evidence/'device'
read=lambda p:p.read_text(encoding='utf-8-sig')
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
version='0.7.2-prototype';apk=root/'app/build/outputs/apk/debug/app-debug.apk'
meta=json.loads(read(apk.parent/'output-metadata.json'))['elements'][0]
assert (meta['versionName'],meta['versionCode'])==(version,17)
assert 'BUILD SUCCESSFUL' in read(evidence/'build-code17.log')
assert read(evidence/'signature.txt').startswith('Verifies')
assert '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in read(evidence/'signature.txt')
tests={};test_files=sorted((root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'))
for p in test_files:
    x=ET.parse(p).getroot();assert all(int(x.get(k))==0 for k in ['failures','errors','skipped'])
    tests[x.get('name')]=int(x.get('tests'))
assert sum(tests.values())==133
lint=root/'app/build/reports/lint-results-debug.xml'
assert [(x.get('id'),x.get('severity')) for x in ET.parse(lint).getroot()]==[('OldTargetApi','Warning')]
checks={'apk.txt':552,'compatibility-apk.txt':12,'native-renderer.txt':11,'cross-26.44.txt':5411,
        'cross-26.45.txt':5360,'route-26.44.txt':18,'route-26.45.txt':18,'provider-26.44.txt':6,'provider-26.45.txt':6}
for n,count in checks.items():assert re.search(rf'PASS {count} ',read(evidence/n)),n
assert not re.search(r'MISSING|=> null',read(evidence/'generate.txt'))
with zipfile.ZipFile(apk) as z:
    dex=b''.join(z.read(n) for n in z.namelist() if re.fullmatch(r'classes\d*\.dex',n))
    for forbidden in [b'CleverMapVoiceReplay',b'CONTROLLED_PUBLIC_PROMPT_REPLAY',b'CleverMapVoiceProbe',b'clevermap-owned-voice.audio']:
        assert forbidden not in dex
final=json.loads(read(device/'final-state.json'));initial=json.loads(read(device/'initial.json'))
assert final['installedApkSha256']==sha(apk) and final['hashMatches']
assert final['mockPackageRemoved'] and not final['navigationServiceActive'] and not final['voiceEnabled'] and not final['passedEnabled']
assert (final['accelerometerRotation'],final['userRotation'],final['locationEnabled'])==(initial['rotation'],initial['userRotation'],initial['locationEnabled'])
runs=json.loads(read(device/'results.json'))
assert runs['apkSha256']==sha(apk)
for name in ['within','over']:assert json.loads(read(device/f'final-{name}-binding.json'))['apkSha256']==sha(apk)
assert runs['finalWithin']['stagesCompleted']==[0,1,2]
assert runs['finalWithin']['countdownFinished']>=1 and runs['finalWithin']['passedFinished']==1
assert runs['finalOver']['overStarted']>=1
old=root/'dist/0.7.1-prototype/CleverMap-0.7.1-prototype-debug.apk';old_source=old.with_name('CleverMap-0.7.1-prototype-source.zip')
assert sha(old)=='71d5a2b67345944c6846b2c5ff142fb7623e3372de6bd76686e267cddf734200'
assert sha(old_source)=='76ea38b4987eff97258efddc624fdf33b8670f266a01877017ec7a56ff6deb60'
with zipfile.ZipFile(old_source) as z:
    current={p.relative_to(root).as_posix():p for p in (root/'app/src').rglob('*') if p.is_file()}
    assert all(n in current for n in z.namelist() if n.startswith('app/src/'))
    changes=sorted(n for n,p in current.items() if n not in z.namelist() or z.read(n)!=p.read_bytes())
record=dict(version=version,versionCode=17,timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),
            apkSha256=sha(apk),testTotal=133,tests=tests,checks=checks,lint=dict(errors=0,warnings=1,warning='OldTargetApi'),
            scope='timed staged speech, integer spoken speed, automatic countdown and native passed toggle',
            sourceChanges=changes,semanticAssetSha256=sha(root/'app/src/main/assets/host-semantics.dat'),
            voiceDefault=False,passedDefault=False,spokenSpeed='rounded integer, classification uses raw Maps speed',
            timing=dict(nativeDurationMilliseconds=True,routeProgressWindowSeconds=3,repeatMinimumGapSeconds=3,
                        finalDeadlineToleranceSeconds=1,exactDistanceGuaranteed=False),
            device=dict(model='Nothing A142',android=16,sdk=36,maps='26.44.06.1006895251',publicSimulation=True,
                        runs=runs,finalState=final),humanAudibilityVerified=False,androidAutoTested=False,bluetoothTested=False,
            maps2645RuntimeTested=False,historical071Preserved=True,
            todoist=dict(parent='6hx2x9Q3VcrCc6Rr',manual='6hx2xFQRvW3cHpxr',timing='6hxFpvv9qQmMCg8J',
                         passed='6hxFpvqWgqgFwf2J',deadline='6hxFwV2gPff6Q37r',verification='6hxFpvrpMW9cPCMr'))
report=root/'docs/verification/prototype-0.7.2.json';report.write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
report.with_suffix('.md').write_text(f'''# CleverMap 0.7.2 階段語音驗證

{record['timeAsiaTaipei']}。第一段完整、第二／三段精簡、整數時速、第三段自動倒數及原生「通過後提醒」開關已實作。內容估算、原生音訊實際毫秒數與即時前進速度共同安排提前量，導航提示保有優先權。詳[設計與文案](../prototype-0.7.2-design.md)。

交付：[APK](../../dist/{version}/CleverMap-{version}-debug.apk)、[原始碼](../../dist/{version}/CleverMap-{version}-source.zip)、[SHA256](../../dist/{version}/SHA256SUMS.txt)。code17，APK SHA256 `{record['apkSha256']}`。設備上保留同一正式版，雜湊一致，原debug簽章及libxposed API102-only。

## 本機檢查

離線建置通過，133 JVM測試零失敗／錯誤／跳過；Lint零錯誤、1項原有OldTargetApi警告。Maps26.44／26.45正式與獨立DEX5411／5360斷言；各18項提醒契約、各6項網路Locale／callback／原生時長查核。APK552、語意資產12、原生renderer11項。正式DEX不含固定句／重播／音訊匯出測試功能；0.7.1的APK及source.zip原雜湊不變。

相較前版新增22項邏輯測試：各階段中英文／未知資料／科技排除、四捨五入與原始超速邊界、內容耗時校正、提前觸發、第三段間隔與空間、通過去重／關閉／過期／GPS跳動／改道、路線速度視窗及已錯過播完期限的處理。26.45僅桌面契約，沒有該版本的實機音訊驗收。

## 模擬設備結果

Nothing A142／Android16（SDK36）／Maps26.44，固定公開路線與實際公告點位。未讀帳戶或位置歷史，沒有實際駕車、私有地點或虛構相機。原生語系zh-Hant-TW，原設備三段設定1000／300／150公尺保持不變，沒有改回預設值。

最終code17的低速與高速事件摘要：

```json
{json.dumps(runs,ensure_ascii=False,indent=2)}
```

初版code14低速目標1000／300／150m在994／292／143m結束，倒數60m在62m結束，通過提醒一次完整播放；但高速首段1000m在899m才結束，第三段150m在116m才結束。這些失敗保留於`drive-over-initial.log`，沒有以低速正例掩蓋高速問題。最終code17加入連續進度速度校正、可能變長的超速內容預留、精簡文案及原生音訊發聲前期限檢查，再重新跑設備測試；略過階段不算播放成功。

上述為Maps自身STARTED／FINISHED_AUDIO與路線剩餘距離事件，並非麥克風錄音、人工聽感或精確公尺保證。真實加減速、定位節奏、播放器啟動延遲、音訊路由與導航插入都可能造成誤差，已確定無法在目標前播完的階段會略過。通過提示只描述公告點位，區間參考點不代表離開整個區間。

## 設定與清理

新開關使用Maps原生SwitchPreference，預設false，已確認off→on及程序重啟保存。第二／三段若超速會固定加整數時速與超速警語，第一段既有內容開關的說明已更新。第三段後依使用者選擇自動安排，前句結束後至少三秒並確有前進才重複，剩餘空間不足時停止。

最終導航已停止，GPS／network測試提供者與mock套件已移除，定位啟用true及旋轉1／0保留；語音及通過開關均還原false。重測前請在Maps「測速照相」自行啟用需要的開關。正式code17留在設備，原0.7.1 APK備份保留。

實體喇叭、真實行車、藍牙／靜音／只提醒組合、科技／區間完整行車覆蓋與長時／改道仍需[原人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)，代理不代勾。Android Auto未測；區間計時著色與GeoXP點選仍未完成，原父／alerts／整體verification保持open。

## 證據與續接

原始檔在[work/voice-stages-v072](../../work/voice-stages-v072)，交付verification包含最終建置、JVM XML、lint、簽章、兩APK契約、最終兩輪事件、失敗樣本與設定／設備摘要。原始碼不打包Maps APK、裝置私人資料或debug私鑰。使用`build.ps1 -Offline`建置；相容性工具沿`VerifyCrossVersion --parity`、`VerifyRouteEnhancements`及`VerifyNativeVoice`，另需自行取得公開Maps APK與本機JADX依賴。

原父6hx2x9Q3VcrCc6Rr，子任務timing6hxFpvv9qQmMCg8J／passed6hxFpvqWgqgFwf2J／deadline6hxFwV2gPff6Q37r／verification6hxFpvrpMW9cPCMr；[檢查點](../../work/tracking-voice-stages.json)。原人工user-only/open，無Git發布。
''',encoding='utf-8')
delivery=root/'dist'/version;out=delivery/'verification';out.mkdir(parents=True,exist_ok=True)
for p in [evidence/'build-code17.log',evidence/'signature.txt',evidence/'manifest.txt',evidence/'generate.txt',
          *[evidence/n for n in checks],lint,lint.with_suffix('.txt'),report,report.with_suffix('.md'),
          root/'docs/prototype-0.7.2-design.md',*test_files]:shutil.copyfile(p,out/p.name)
for name in ['results.json','final-state.json','final-within.log','final-over.log','final-within-binding.json','final-over-binding.json','drive-over-initial.log','settings-result.json','mock-cleanup.txt']:
    shutil.copyfile(device/name,out/name)
target=delivery/f'CleverMap-{version}-debug.apk';shutil.copyfile(apk,target)
files=[root/n for n in ['.gitignore','AGENTS.md','README.md','settings.gradle','build.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for folder in ['app/src','gradle','tools','docs','data']:
    files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files=sorted(set(files));archive=delivery/f'CleverMap-{version}-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist())==len(files)
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
(delivery/'SHA256SUMS.txt').write_text('\n'.join(f'{sha(p)}  {p.name}' for p in [target,archive])+'\n',encoding='utf-8')
tracking=root/'work/tracking-voice-stages.json';s=json.loads(read(tracking));record.update(sourceSha256=sha(archive),sourceFilesVerified=len(files))
s.update(stage='delivery-ready-final-readback',delivery=record,restorationRequired=False,next='Record final verification task and read back all original states; user manual stays open',pendingExternalWrites=[])
tracking.write_text(json.dumps(s,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(dict(apk=str(target),apkSha256=sha(apk),sourceSha256=sha(archive),sourceFiles=len(files))))

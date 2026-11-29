"""Package 0.2 with evidence bound to the exact APK. No device screenshots or raw UI are exported."""
import hashlib, json, re, shutil, zipfile
from pathlib import Path
from datetime import datetime, timedelta, timezone
import xml.etree.ElementTree as ET

root=Path(__file__).resolve().parents[1]
version='0.2.0-prototype'
delivery=root/'dist'/version
evidence=delivery/'verification'
evidence.mkdir(parents=True,exist_ok=True)
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
assert "versionName '0.2.0-prototype'" in (root/'app/build.gradle').read_text()
apk=delivery/f'CleverMap-{version}-debug.apk'
shutil.copyfile(root/'app/build/outputs/apk/debug/app-debug.apk',apk)
tests={}
for path in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):
    suite=ET.parse(path).getroot()
    assert int(suite.get('failures'))==0 and int(suite.get('errors'))==0 and int(suite.get('skipped'))==0
    tests[suite.get('name')]=int(suite.get('tests'))
    shutil.copyfile(path,evidence/path.name)
assert sum(tests.values())==29
lint=root/'app/build/reports/lint-results-debug.txt'
assert 'No issues found.' in lint.read_text(encoding='utf-8-sig')
build=root/'work/build-v0.2.log'
assert 'BUILD SUCCESSFUL' in build.read_text(encoding='utf-8-sig')
host=root/'work/analysis/host-verification-v0.2.txt'
host_checks=int(re.search(r'PASS (\d+) production',host.read_text(encoding='utf-8-sig')).group(1))
assert host_checks>=170
apk_checks=root/'work/analysis/apk-verification-v0.2.txt'
packaging_checks=int(re.search(r'PASS (\d+) APK',apk_checks.read_text(encoding='utf-8-sig')).group(1))
for path in [host,apk_checks,lint,build,root/'work/analysis/apk-manifest-v0.2.txt',root/'work/analysis/apk-signature-v0.2.txt']:
    shutil.copyfile(path,evidence/path.name)
signature=(root/'work/analysis/apk-signature-v0.2.txt').read_text(encoding='utf-8-sig')
assert 'Verifies' in signature and '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in signature
device_path=root/'work/device-v0.2/settings-updates.json'
device=json.loads(device_path.read_text(encoding='utf-8')) if device_path.exists() else None
if device:
    assert device['result']=='passed' and device['installedApkSha256']==device['apkSha256']
    parity=json.loads((root/'work/device-v0.2/data-class-parity.json').read_text(encoding='utf-8'))
    spot=json.loads((root/'work/device-v0.2/final-settings-spotcheck.json').read_text(encoding='utf-8'))
    assert parity['result']=='passed' and parity['testedSettingsApkSha256']==device['apkSha256'] and parity['finalApkSha256']==sha(apk)
    assert spot['result']=='passed' and spot['apkSha256']==sha(apk) and spot['installedApkSha256']==sha(apk)
    shutil.copyfile(device_path,evidence/device_path.name)
    for name in ['data-class-parity.json','final-settings-spotcheck.json','final-settings-spotcheck.log']:
        shutil.copyfile(root/'work/device-v0.2'/name,evidence/name)
    shutil.copyfile(root/'work/device-updates-v0.2-finalize.log',evidence/'device-updates-finalize.log')
    shutil.copyfile(root/'work/analysis/data-class-parity-v0.2.txt',evidence/'data-class-parity-v0.2.txt')
preview_path=root/'work/device-v0.2/preview-markers.json'
preview=json.loads(preview_path.read_text(encoding='utf-8')) if preview_path.exists() else None
if preview:
    assert preview['apkSha256']==sha(apk)
    shutil.copyfile(preview_path,evidence/preview_path.name)
record={'version':version,'timeAsiaTaipei':datetime.now(timezone(timedelta(hours=8))).isoformat(),
    'apkSha256':sha(apk),'apkBytes':apk.stat().st_size,'frameworkApi':102,'tests':tests,'testTotal':sum(tests.values()),
    'lint':{'errors':0,'warnings':0},'hostAssertions':host_checks,'apkAssertions':packaging_checks,
    'deviceSettingsUpdates':device,'previewMarkers':preview,
    'navigationStepPlacementLiveVerified':False,'navigationMapLiveVerified':False,'androidAutoDeferred':True,
    'voiceImplemented':False,'headUnitMapImplemented':False,
    'todoist':{'project':'6hGgFXg25p8QJmxr','section':'6hx2x86chpwrxj5J','parent':'6hx2x9Q3VcrCc6Rr',
      'contracts':'6hx3GHVf42qWgJ6r','dataUpdate':'6hx3GHXxcFHHXrVJ','mapSteps':'6hx3GHX7R4vpwr5J',
      'verification':'6hx3GHf24X5W9MGJ','manual':'6hx2xFQRvW3cHpxr'},
    'threadId':'01a1bb1b-0d24-7290-a13b-6aa93700262e'}
report_dir=root/'docs/verification'
(report_dir/'prototype-0.2.0.json').write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
device_status=('手機設定／更新完整流程在 a5dc2e9901ee3c2cb17831a957d7557fcc989d7636b7c3050688bcda78ba9283 版通過，包含五個原生開關、跨程序保存、開啟 Maps 自動下載、關閉自動更新後手動下載、快取跨程序保存與原值還原。其後僅修正地圖投影寬高與地圖診斷；四個設定／資料類別的實際DEX位元碼與完整流程受測版一致，並對最終安裝版再次核對五開關原值、線上更新狀態與APK SHA。詳見 settings-updates.json、data-class-parity.json、final-settings-spotcheck.json。'
    if device else '本版手機設定與更新實測尚未完成。')
preview_status=('已在使用固定公開起終點、經過真實官方相機的路線預覽核對標記，未開始導航。詳見 preview-markers.json。'
    if preview and preview.get('result')=='passed' else '實際有點位的地圖標記正向案例仍待實機確認；不能以投影方法可呼叫代表標記已顯示。')
report=f'''# CleverMap 0.2 原型驗證

時間：{record['timeAsiaTaipei']}。APK：`CleverMap-{version}-debug.apk`，SHA-256 `{record['apkSha256']}`。

## 本版範圍

導航與預覽地圖依公告經緯度顯示測速圖示／公告速限；手機步驟清單依下一轉彎區間插入個別點位。保留原轉彎與距離列，無法對應步驟時明示待確認。預覽不啟動導航提醒。

測速公告可獨立於 APK 更新；Maps 開啟時查詢官方 metadata API，再下載當前 CSV。提供原生自動更新開關、立即更新與狀態列，資料通過檢查後原子替換；失敗沿用舊資料。這裡更新的是測速公告，不是 Google 底圖。

設計與原生契約詳見 [0.2 設計](../prototype-0.2-design.md)。

## 自動驗證

- 建置成功，29 JVM 測試通過，lint 0錯誤／0警告。
- {host_checks} 項原始 Maps DEX 反射契約、{packaging_checks} 項 APK 封裝斷言通過。
- API102-only、Maps-only scope、無外部 launcher／元件／要求權限，API依賴compileOnly。
- APK v2簽章與0.1測試憑證相同。
- 官方 metadata API與最新CSV本機下載已核對：資源編號變動，但當次仍1893筆；CSV SHA256 `30215384a6e44eff752c6e64c595fdc90d8b734dd0dd12b24fd59fb93c6d1190`。
- CSV測試包含BOM/引號/換行/重複/截斷/HTML/UTF8/非法座標；快取測試包含完整往返與損毀拒絕。步驟測試包含多點排序、已通過點、折返、未知錨點與倒退邊界。

## 實機

{device_status}

{preview_status}

正向案例為臺南市北區中華北路二段80巷口，官方座標23.019335/120.19698、雙向、公告速限60。已目視確認宿主相機圖示與速限、拖曳後對位、退出預覽後移除；只驗證這一個預覽案例。沒有按開始導航。

裝置：Nothing Phone(2a)/Android16，LSPosed2.2.1(7912)/API102，Maps26.44.06.1006895251/code1068856906。實機發現Phoenix renderer拒絕native frame listener，已改用有點位且地圖可見時才啟動的Android畫面回呼；宿主實際投影可呼叫。

## 保留的驗收與限制

沒有開始新導航，行進中的地圖同步、逐步插入與距離更新、改道／取消導航、縮放傾斜與長時間效能仍待實際有相機路線驗收。速限標籤目前可能與原有路程時間等地圖標籤重疊，尚未實作標籤避讓。離線／中斷的手機端更新失敗情境未透過修改全機網路設定測試；資料損毀與替換前驗證有本機測試。

完整UI流程完成後，首次尾端logcat讀回因緩衝輪替沒有取得初始化訊息；保留有效步驟證據並僅重取新程序初始化，沒有把未執行項目補成通過。原失敗紀錄保留在work/，交付JSON包含全部已驗證檢查點。

Android Auto依使用者指示暫不測試。語音與車機地圖未實作。單一警政署資料集不保證全台所有公告；30公尺與公告方向為候選初篩，不能確認車道或高架／平面。無匹配不代表無設備，未知步驟不虛構路口。

[原人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr) 保持使用者限定；[原工程父任務](https://app.todoist.com/app/task/6hx2x9Q3VcrCc6Rr) 沿用原ID。來源包不包含Maps APK、快取、裝置畫面、raw UI或金鑰。
'''
(report_dir/'prototype-0.2.0.md').write_text(report,encoding='utf-8')
for name in ['prototype-0.2.0.json','prototype-0.2.0.md']:
    shutil.copyfile(report_dir/name,evidence/name)
files=[root/n for n in ['.gitignore','AGENTS.md','README.md','settings.gradle','build.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for directory in ['app/src','gradle','tools','docs']:
    files.extend(p for p in (root/directory).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files=sorted(set(files))
archive=delivery/f'CleverMap-{version}-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist())==len(files)
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
(delivery/'SHA256SUMS.txt').write_text('\n'.join(f'{sha(p)}  {p.name}' for p in [apk,archive])+'\n',encoding='utf-8')
(root/'work/tracking-v0.2.json').write_text(json.dumps({'stage':'local-verified-device-settings-tested' if device else 'local-verified-device-pending',
    'record':record,'sourceFilesVerified':len(files),'sourceSha256':sha(archive)},ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps({'apk':str(apk),'apkSha256':sha(apk),'sourceFiles':len(files)},ensure_ascii=False))

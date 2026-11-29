"""Bind the 0.3 delivery to exact local, device and public-data evidence."""
import hashlib, json, re, shutil, zipfile
from pathlib import Path
from datetime import datetime, timedelta, timezone
import xml.etree.ElementTree as ET

root=Path(__file__).resolve().parents[1]
version='0.3.0-prototype'
delivery=root/'dist'/version
evidence=delivery/'verification'
evidence.mkdir(parents=True,exist_ok=True)
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
assert "versionName '0.3.0-prototype'" in (root/'app/build.gradle').read_text()
apk=delivery/f'CleverMap-{version}-debug.apk'
shutil.copyfile(root/'app/build/outputs/apk/debug/app-debug.apk',apk)
tests={}
for path in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):
    suite=ET.parse(path).getroot()
    assert all(int(suite.get(k))==0 for k in ['failures','errors','skipped'])
    tests[suite.get('name')]=int(suite.get('tests'))
    shutil.copyfile(path,evidence/path.name)
assert sum(tests.values())==46
lint=root/'app/build/reports/lint-results-debug.txt'
assert 'No issues found.' in lint.read_text(encoding='utf-8-sig')
build=root/'work/build-v0.3.log'
assert 'BUILD SUCCESSFUL' in build.read_text(encoding='utf-8-sig')
host=root/'work/analysis/host-verification-v0.3.txt'
host_count=int(re.search(r'PASS (\d+) production',host.read_text(encoding='utf-8-sig')).group(1))
packaging=root/'work/analysis/apk-verification-v0.3.txt'
apk_count=int(re.search(r'PASS (\d+) APK',packaging.read_text(encoding='utf-8-sig')).group(1))
assert host_count==172 and apk_count==260
signature=root/'work/analysis/apk-signature-v0.3.txt'
assert 'Verifies' in signature.read_text(encoding='utf-8-sig')
assert '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in signature.read_text(encoding='utf-8-sig')
for path in [lint,build,host,packaging,signature,root/'work/analysis/apk-manifest-v0.3.txt',root/'work/analysis/native-parity-v0.3.txt']:
    shutil.copyfile(path,evidence/path.name)
device=json.loads((root/'work/device-v0.3/settings-updates.json').read_text(encoding='utf-8'))
assert device['result']=='passed' and device['installedApkSha256']==device['apkSha256']
parity=json.loads((root/'work/device-v0.3/native-parity.json').read_text(encoding='utf-8'))
spot=json.loads((root/'work/device-v0.3/final-settings-spotcheck.json').read_text(encoding='utf-8'))
assert parity['result']=='passed' and parity['settingsTestedApkSha256']==device['apkSha256'] and parity['finalApkSha256']==sha(apk)
assert spot['result']=='passed' and spot['apkSha256']==sha(apk) and spot['installedApkSha256']==sha(apk)
required={'automatic-online-update','manual-update-works-with-auto-disabled','downloaded-cache-persists-with-auto-disabled',
          'disabled-controls-persist-and-auto-stays-disabled','original-control-values-restored','system-back-and-reopen'}
assert required.issubset({c['check'] for c in device['checks']})
assert len([c for c in device['checks'] if c['check']=='independent-type-switch'])==3
restored=json.loads((root/'work/device-v0.3/preview-controls-restored.json').read_text(encoding='utf-8'))
assert restored['result']=='passed' and restored['apkSha256']==sha(apk) and all(restored['states'].values())
preview=json.loads((root/'work/device-v0.3/preview-types.json').read_text(encoding='utf-8'))
assert preview['apkSha256']==sha(apk) and preview['result']=='passed'
for name in ['settings-updates.json','preview-types.json','partial-source-update-initial-failure.log','native-parity.json','final-settings-spotcheck.json','preview-controls-restored.json']:
    shutil.copyfile(root/'work/device-v0.3'/name,evidence/name)
record={'version':version,'timeAsiaTaipei':datetime.now(timezone(timedelta(hours=8))).isoformat(),
    'apkSha256':sha(apk),'frameworkApi':102,'tests':tests,'testTotal':sum(tests.values()),
    'lint':{'errors':0,'warnings':0},'hostAssertions':host_count,'apkAssertions':apk_count,
    'bundled':{'speed':1811,'technology':570,'intervalEndpointsOrReferences':120,'total':2501,
               'streams':17,'intervalPairs':25,'intervalEndpointCount':50,'intervalReferenceCount':70},
    'deviceSettingsUpdates':device,'finalDeviceSpotcheck':spot,'nativeParity':parity,'preview':preview,
    'liveMovingNavigationVerified':False,'liveStepTypesVerified':False,'androidAutoDeferred':True,
    'voiceImplemented':False,'headUnitMapImplemented':False,
    'todoist':{'project':'6hGgFXg25p8QJmxr','section':'6hx2x86chpwrxj5J','parent':'6hx2x9Q3VcrCc6Rr',
       'sources':'6hx3cjr5v8G584mJ','implementation':'6hx3cjqx3cJFrH9r','verification':'6hx3cjqjrR4c9jpJ',
       'liveSourceReconcile':'6hx3hgVP9FgRqh4r','npaClassification':'6hx3mrM7fxR4vrMr','manual':'6hx2xFQRvW3cHpxr'},
    'threadId':'01a1bb1b-0d24-7290-a13b-6aa93700262e'}
report=f'''# CleverMap 0.3 原型驗證

版本 `{version}`，APK SHA256 `{sha(apk)}`。API102-only，已用同一debug簽章安裝到原手機。資料／設計見 [0.3契約](../prototype-0.3-design.md)。

## 本輪完成

Google Maps 原生設定內新增測速照相／科技執法／區間測速三個獨立開關，連同既有控制共八個。各類型分別作用於選定路線地圖標記及導航原生明細。標記可辨識科技、區間參考點、公告起點／終點；導航明細保留取締項目、車種速限、公告長度及來源。

內建17個來源流，共2501筆：測速1811、科技570、區間端點／參考120。區間含新北25組起訖的50個端點及70參考點；不能宣稱120完整區間。每來源獨立更新與保存時間，失敗時保留該來源舊資料，其他來源仍可更新。NPA既有v1快取可直接讀取。

## 本機

- 46項JVM測試通過，包含所有16個新增官方檔案的正式解析／內建快取逐筆一致、8種分類開關組合、Big5、區間配對／反向／單端、損毀資料拒絕、v1遷移、來源名稱尾端空白、最新公告及歧義拒絕。
- lint零錯誤／零警告；172個宿主反射／DEX契約、260個APK封裝檢查通過。
- APK v2簽章有效，debug憑證與既有0.1／0.2相同；框架API未打包，無legacy入口、外部Activity或權限。

## 手機

Nothing Phone(2a)、Android16、LSPosed2.2.1(7912)/API102、Maps26.44.06.1006895251。完整設定流程受測APK為5da343cc版，其後僅補正CameraData的NPA明示分類。十個原生UI／更新／選擇類的實際DEX及全部資產／資源與該版一致；分類修改由新增JVM測試與最終安裝版spotcheck驗證。各階段APK均與當時手機讀回SHA一致，未把舊版測試冒稱直接跑在新版。

完整受測版完成八個宿主原生控制、三類各自單獨啟用、跨程序保存、關閉自動更新後不下載、手動仍更新、17來源全部成功檢查、快取重啟保存、還原原值、返回重開通過。固定公開路線經官方座標停靠點的新類型標記開／關比較結果見 `preview-types.json`；沒有按開始導航或存取帳戶／歷史，未測Android Auto。

實機曾發現NPA metadata資源名稱尾端空白，造成只有該來源失敗；舊1893筆及原檢查時間保留，其他16來源均成功更新，保留原始模組設定狀態證據。已修正trim比對並增加回歸測試，最終版全部17來源成功。高雄車種來源選最新第4次公告，從10增加至11筆；內建同步，地方科技540。設定測試工具曾遇同名頁標題及下緣裁切，已修正識別／捲動並從原檢查點續跑。最後另核對到NPA公告文字明示52區間及30科技／闖紅燈；已對內建、CSV、v1/v2快取統一分類，避免區間開關漏控。NPA分類後為1811測速／30科技／52區間，加地方540科技／68區間，共2501公告記錄；跨來源同設備可能重複，筆數不是實體設備數。

## 仍待驗收與資料缺口

科技／區間目前只是已接入的地方資料，尚非全臺完整清冊。臺南所查科技開放表缺座標，因此未補造或模糊配對；設定已列明。沒有執法路段幾何就不畫推測區間／直線，也未計算平均車速。官方參考座標可能近似或與道路名稱不一致；這次公開預覽只驗證公告座標投影、類型文字和開關，不是實體設備或道路歸屬驗證。新北起終點配對只有本機資料與順序測試，沒有實機配對案例。標籤可能與Maps原生ETA重疊。30m幾何候選不保證同道路／高架／車道；缺標記不代表沒有設備。

導航行進中的類型標記、逐步提醒／改道／取消、縮放傾斜／主題切換／長時間效能仍需使用者驗收。語音與車機圖層未實作，Auto依指示延期。手機離線／斷網沒有藉修改全機網路強制測試；曾有真實單來源失敗留舊及本機損毀拒絕證據。

[原人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr) 保持使用者限定；[原工程父任務](https://app.todoist.com/app/task/6hx2x9Q3VcrCc6Rr) 沿用。來源包包含授權公開資料、程式與報告，不含Maps APK、裝置畫面、raw UI、快取或金鑰。
'''
reports=root/'docs/verification'
(reports/'prototype-0.3.0.md').write_text(report,encoding='utf-8')
(reports/'prototype-0.3.0.json').write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
for name in ['prototype-0.3.0.md','prototype-0.3.0.json']:shutil.copyfile(reports/name,evidence/name)
files=[root/n for n in ['.gitignore','AGENTS.md','README.md','settings.gradle','build.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for directory in ['app/src','gradle','tools','docs','data']:
    files.extend(p for p in (root/directory).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files=sorted(set(files))
archive=delivery/f'CleverMap-{version}-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist())==len(files)
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
(delivery/'SHA256SUMS.txt').write_text('\n'.join(f'{sha(p)}  {p.name}' for p in [apk,archive])+'\n',encoding='utf-8')
(root/'work/tracking-v0.3.json').write_text(json.dumps({'stage':'delivered-device-verified-manual-navigation-pending',
    'record':record,'sourceFilesVerified':len(files),'sourceSha256':sha(archive)},ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps({'apk':str(apk),'apkSha256':sha(apk),'sourceFiles':len(files),'sourceSha256':sha(archive)},ensure_ascii=False))

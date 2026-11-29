"""Bind the native point-label delivery to final APK, tests and authorized visible phone cases."""
import hashlib,json,re,shutil,zipfile
from pathlib import Path
from datetime import datetime,timedelta,timezone
import xml.etree.ElementTree as ET

root=Path(__file__).resolve().parents[1]
read=lambda p:p.read_text(encoding='utf-8-sig')
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
version='0.5.0-prototype'
apk=root/'app/build/outputs/apk/debug/app-debug.apk'
delivery=root/'dist'/version;evidence=delivery/'verification'
evidence.mkdir(parents=True,exist_ok=True)
assert "versionName '0.5.0-prototype'" in read(root/'app/build.gradle')
assert 'BUILD SUCCESSFUL' in read(root/'work/build-v0.5.log')
lint=root/'app/build/reports/lint-results-debug.txt'
lintXml=root/'app/build/reports/lint-results-debug.xml'
lintIssues=[dict(id=i.get('id'),severity=i.get('severity')) for i in ET.parse(lintXml).getroot().findall('issue')]
assert lintIssues==[dict(id='OldTargetApi',severity='Warning')]
assert '0 errors, 1 warning' in read(lint)
tests={}
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):
    suite=ET.parse(p).getroot()
    assert all(int(suite.get(k))==0 for k in ['failures','errors','skipped'])
    tests[suite.get('name')]=int(suite.get('tests'));shutil.copyfile(p,evidence/p.name)
assert sum(tests.values())==61
host=root/'work/analysis/host-verification-v0.5.txt'
pack=root/'work/analysis/apk-verification-v0.5.txt'
native=root/'work/analysis/native-renderer-apk-v0.5.txt'
signature=root/'work/analysis/apk-signature-v0.5.txt'
assert 'PASS 236 production' in read(host) and 'PASS 294 APK' in read(pack)
assert 'PASS 11 native renderer' in read(native)
assert 'Verifies' in read(signature) and '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in read(signature)
device=root/'work/device-v0.5'
spot=json.loads(read(device/'final-settings-spotcheck.json'))
assert spot['result']=='passed' and spot['apkSha256']==spot['installedApkSha256']==sha(apk)
assert len(spot['states'])==8 and all(spot['states'].values()) and '17／17' in spot['dataStatus']
cases=[]
for kind in ['speed','technology','section']:
    pair=[]
    for state in ['enabled','disabled']:
        p=device/f'preview-{kind}-{state}.json';value=json.loads(read(p))
        assert value['apkSha256']==sha(apk) and value['agentVisualInspection'] and not value['visualInspectionPending']
        assert not value['navigationStarted'] and not value['androidAutoTested']
        assert value['settingEnabled']==(state=='enabled')
        pair.append(value);cases.append(value);shutil.copyfile(p,evidence/p.name)
    assert pair[0]['route']==pair[1]['route']
restored=json.loads(read(device/'preview-controls-restored.json'))
assert restored['result']=='passed' and restored['apkSha256']==sha(apk) and all(restored['states'].values())
preview=json.loads(read(device/'final/preview.json'))
interaction=json.loads(read(device/'final/interaction.json'))
assert preview['apkSha256']==sha(apk) and preview['agentVisualInspection'] and preview['previewStartAvailable']
assert not preview['navigationStarted'] and preview['installedVersion']==version and interaction['result']=='passed'
module=read(device/'module-final.log')
assert 'Native point-label handle created' in module and 'Native point-label handle released' in module
lifecycle=json.loads(read(device/'cleanup/lifecycle.json'))
assert lifecycle['result']=='passed' and lifecycle['releasedOnReturn'] and lifecycle['apkSha256']==sha(apk)
assert not any(re.match(r'^[WE]/',line) and 'Official enforcement source update failed' not in line for line in module.splitlines())
for path in [root/'work/build-v0.5.log',lint,lintXml,host,pack,native,signature,root/'work/analysis/apk-manifest-v0.5.txt',
             device/'final-settings-spotcheck.json',device/'preview-controls-restored.json',device/'module-final.log',device/'cleanup/lifecycle.json']:
    shutil.copyfile(path,evidence/path.name)
for phase in ['baseline','final']:
    target=evidence/phase;target.mkdir(exist_ok=True)
    names=['preview.json','idle-top.txt','idle-gfxinfo.txt']+(['interaction.json'] if phase=='final' else ['installed-sha256.txt'])
    for name in names:shutil.copyfile(device/phase/name,target/name)
for p in device.glob('preview-*-module.log'):shutil.copyfile(p,evidence/p.name)
baseline=json.loads(read(device/'baseline/preview.json'))
record=dict(version=version,timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),
            apkSha256=sha(apk),installedApkSha256=spot['installedApkSha256'],frameworkApi=102,
            tests=tests,testTotal=sum(tests.values()),lint=dict(errors=0,warnings=1,issues=lintIssues),hostAssertions=236,apkAssertions=294,
            nativeRendererAssertions=11,renderer='Maps native point labels; shared bitmap styles; per-point owned handles',
            device=dict(environment='Nothing Phone(2a)/Android16; LSPosed2.2.1(7912)/API102; Maps26.44.06.1006895251',
                        cases=cases,finalPreview=preview,interaction=interaction,lifecycle=lifecycle,restored=restored,settings=spot),
            baseline04=baseline,dataUnchanged=True,navigationStepImplementationUnchanged=True,
            liveMovingNavigationVerified=False,intervalPairVisuallyVerified=False,androidAutoDeferred=True,
            threadId='01a1bb1b-0d24-7290-a13b-6aa93700262e',
            todoist=dict(project='6hGgFXg25p8QJmxr',section='6hx2x86chpwrxj5J',parent='6hx2x9Q3VcrCc6Rr',
                         research='6hx42C55RXMx4cCJ',adapter='6hx45Hj34ch97FHJ',integration='6hx45Hpr455hfXcJ',
                         collision='6hx49G32MrXCcC3J',verification='6hx45Hq2QjjpgvcJ',manual='6hx2xFQRvW3cHpxr'))
report=f'''# CleverMap 0.5 原生標記驗證

版本 `{version}`，APK SHA256 `{sha(apk)}`。手機讀回完全一致，沿原debug簽章與API102-only。實作契約見 [0.5設計](../prototype-0.5-design.md)，原靜態調查見 [調查報告](../native-place-layer-research.md)。

## 完成內容

手機地圖標記已由ViewOverlay改成Maps自己的point-label管線：`bjwk.ai → cags.w → bliz → bpap → Phoenix/GeoXP`。保留宿主引擎分派；沒有偽裝交通事件、另開外部地圖或Canvas回退。以穩定ID、座標、文字比較自己的handle，共用bitmap樣式；相機中心仍在公告座標，速限／類型徽章移到上方。普通／選取地點pin在本樣本使用32766／32767，本模組優先級為32765。此選擇不能保證所有密集標籤都不遮擋。

輸入仍是目前選定路線候選，沒有把全臺2501筆同時注入或設任意標記上限。逐步提醒、路線索引及三類獨立控制保留；資料／更新程式與資產未改。每批目標約4ms／最多16個變更，再讓出主執行緒；單一宿主呼叫可能超過目標。控制物件、取消、切換／detach只清理本模組handle。沒有攝影機輪詢或逐幀投影；原生避讓、世界縮放抑制與同址pin遮擋仍可能發生。

## 本機

61項JVM測試通過，lint零錯誤／1項OldTargetApi警告（既有targetSdk36）。封裝時依原始XML及文字報告更正先前檢查點的零警告摘要，未為此變更target SDK或隱藏警告。8項新handle測試涵蓋1000次相同輸入不重建、僅替換改變點、批次中換路線／關閉、controller隔離、10000點完整加入、失敗釋放保留所有權且清理其他點、折返未來同點保留。既有資料解析／分類／區間順序與長路線索引測試維持通過。

236項實際Maps APK反射／DEX契約、294項APK封裝與11項原生renderer檢查通過。最終APK沒有舊MapMarkers、ViewOverlay依賴、Choreographer自循環、postDelayed或投影依賴；僅有待套用變更時的animation callback。簽章有效、原debug憑證一致，無legacy API、打包框架API、外部元件或新增權限。

## 授權手機結果

使用者在本輪明確允許結束當時導航、安裝與公開預覽／標記開關／平移測試。Nothing Phone(2a)、Android16、LSPosed2.2.1(7912)/API102、Maps26.44.06.1006895251。沒有開始新的導航、沒有測Android Auto，沒有開啟帳戶／歷史。

- 測速：中華北路二段官方座標23.019335/120.19698，公開兩端路線不加中途釘。「60」徽章及相機可見；關閉測速後消失，原路線與宿主POI仍在。
- 科技：官方高雄大中二路／華夏路22.683281/120.307615，經公告座標的公開預覽；原生「科技執法」及相機可見，放大後完整四字可讀；關閉科技後移除。Google規劃約17公里繞行，不把它當兩點直線短路線或道路歸屬證明。
- 區間：臺中台61線南向北官方參考座標24.218611/120.522889，公開路段預覽可見原生「區間參考點」；關閉區間後移除。這是單參考點案例，不是完整區間起終點或平均車速驗證。
- 八項原生控制已還原全true並讀回，17／17來源載入，最後分類筆數見JSON。手機安裝包直接讀回SHA與最終交付相同。類型關閉後標記移除；另以短公開預覽與返回檢查確認建立／釋放日誌，宿主路線／地點保持正常。直接close路徑不輸出owned0，因此不把缺少該日誌解讀成零洩漏證明；登記表清空與失敗重試另有單元測試。
- 最終APK另完成固定公開152公里預覽及平移，原生相機／文字隨地圖移動；靜止View畫面更新數 {preview['frames'][0]}，UI階層擷取 {preview['hierarchyDumpSeconds']} 秒。這是短取樣及操作測試，不是行車幀時間或長時間效能承諾。

原始畫面與raw UI只留本機work。每個案例的APK SHA、公開輸入、開關值及代理目視觀察都在verification JSON；並非只以handle建立日誌作顯示通過。

## 初次結果與限制

初版9653ff4d已在長路線看見110相機及平移對位；世界縮放下被原生避讓，不能將空畫面稱作沒有設備。街道路線發現ETA遮徽章，已在最終版調整優先級及徽章上置。高雄短區間與停靠釘密集重疊、其他未確定通過公告點的公開路線，以及新北配對嘗試都沒有列成可見正例；有效／非正例分別留存。公告座標仍可能近似或與道路不一致，沒有補造座標或放寬原30m幾何條件來湊通過。

更新過程曾有單來源SocketTimeoutException，模組保留該來源舊資料；不是原生標記例外。最終來源狀態以手機設定JSON為準。原0.4基準APK已從手機讀回確認c15eac92；同一152公里初版原生renderer比較時兩版靜止View都0幀，CPU短樣本相近，沒有證明整體CPU／記憶體比0.4更低。初版測量與最終版分開保存，不冒稱9653ff4d的測量直接跑在最終APK。

本次證實替換原生顯示與上述預覽／開關，未完整驗證所有ETA／POI避讓、主題／語言／字級／旋轉／傾斜、controller所有換代情境、配對起終點、行進／折返／改道或原161公里真實導航明細的長時效能。沒有自動群聚，也沒有語音／車機圖層。Android Auto依指示暫緩。這些沿 [原獨立人工項](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)，僅由使用者本人完成；[原工程父項](https://app.todoist.com/app/task/6hx2x9Q3VcrCc6Rr)保持續接。0.1–0.4交付與原研究完成紀錄保留。
'''
reports=root/'docs/verification';reports.mkdir(exist_ok=True)
(reports/'prototype-0.5.0.md').write_text(report,encoding='utf-8')
(reports/'prototype-0.5.0.json').write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
for name in ['prototype-0.5.0.md','prototype-0.5.0.json']:shutil.copyfile(reports/name,evidence/name)
target=delivery/f'CleverMap-{version}-debug.apk';shutil.copyfile(apk,target)
files=[root/n for n in ['.gitignore','AGENTS.md','README.md','settings.gradle','build.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for directory in ['app/src','gradle','tools','docs','data']:
    files.extend(p for p in (root/directory).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files=sorted(set(files));archive=delivery/f'CleverMap-{version}-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist())==len(files)
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
(delivery/'SHA256SUMS.txt').write_text('\n'.join(f'{sha(p)}  {p.name}' for p in [target,archive])+'\n',encoding='utf-8')
tracking=root/'work/tracking-native-place-implementation.json';x=json.loads(read(tracking))
x.update(stage='delivered-manual-navigation-pending',record=record,sourceFilesVerified=len(files),sourceSha256=sha(archive),pendingExternalWrites=[])
tracking.write_text(json.dumps(x,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(dict(apk=str(target),apkSha256=sha(target),sourceFiles=len(files),sourceSha256=sha(archive)),ensure_ascii=False))

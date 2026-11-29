"""Package 0.4 against exact build, geometry, host and authorized phone evidence."""
import hashlib,json,re,shutil,zipfile
from pathlib import Path
from datetime import datetime,timedelta,timezone
import xml.etree.ElementTree as ET

root=Path(__file__).resolve().parents[1]
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
read=lambda p:p.read_text(encoding='utf-8-sig')
version='0.4.0-prototype'
delivery=root/'dist'/version
evidence=delivery/'verification'
evidence.mkdir(parents=True,exist_ok=True)
apk=root/'app/build/outputs/apk/debug/app-debug.apk'
assert "versionName '0.4.0-prototype'" in read(root/'app/build.gradle')
assert 'BUILD SUCCESSFUL' in read(root/'work/build-v0.4.log')
assert 'No issues found.' in read(root/'app/build/reports/lint-results-debug.txt')
tests={}
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):
    suite=ET.parse(p).getroot()
    assert all(int(suite.get(k))==0 for k in ['failures','errors','skipped'])
    tests[suite.get('name')]=int(suite.get('tests'))
    shutil.copyfile(p,evidence/p.name)
assert sum(tests.values())==53
host=root/'work/analysis/host-verification-v0.4.txt'
pack=root/'work/analysis/apk-verification-v0.4.txt'
assert 'PASS 175 production' in read(host) and 'PASS 280 APK' in read(pack)
signature=root/'work/analysis/apk-signature-v0.4.txt'
assert 'Verifies' in read(signature) and '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in read(signature)
device=root/'work/device-v0.4'
spot=json.loads(read(device/'final-settings-spotcheck.json'))
assert spot['result']=='passed' and spot['apkSha256']==spot['installedApkSha256']==sha(apk)
assert len(spot['states'])==8 and all(spot['states'].values())
assert '17／17' in spot['dataStatus']
baseline=json.loads(read(device/'baseline/preview.json'))
final=json.loads(read(device/'final/preview.json'))
interaction=json.loads(read(device/'final/interaction.json'))
assert baseline['route']==final['route'] and baseline['previewStartAvailable'] and final['previewStartAvailable']
assert baseline['agentVisualInspection'] and final['agentVisualInspection']
assert not final['navigationStarted'] and not final['androidAutoTested']
assert final['apkSha256']==sha(apk) and interaction['result']=='passed'
assert baseline['frames'][0]=='1014' and final['frames'][0]=='0'
perf=root/'work/performance-v0.4'
before=json.loads(read(perf/'baseline.json'));after=json.loads(read(perf/'indexed.json'))
assert before['vertices']==after['vertices']==40001 and before['steps']==after['steps']==600
assert before['hits']==after['hits'] and before['stepChecksum']==after['stepChecksum']
assert after['stepFallbackMs']<before['stepFallbackMs']/10
module=read(device/'module-final.log')
assert 'Published camera marker drawn' in module and 'Native map projection is available' in module
assert not re.search(r'^[WE]/',module,re.M)
for path in [root/'work/build-v0.4.log',root/'app/build/reports/lint-results-debug.txt',host,pack,signature,
             root/'work/analysis/apk-manifest-v0.4.txt',device/'final-settings-spotcheck.json',device/'module-final.log']:
    shutil.copyfile(path,evidence/path.name)
for phase in ['baseline','final']:
    target=evidence/phase;target.mkdir(exist_ok=True)
    names=['preview.json','idle-top.txt','idle-gfxinfo.txt']+(['interaction.json'] if phase=='final' else [])
    for name in names:shutil.copyfile(device/phase/name,target/name)
for name in ['baseline.json','indexed.json','reproduced-baseline.json','reproduced-indexed.json']:
    shutil.copyfile(perf/name,evidence/('performance-'+name))
record=dict(version=version,timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),
            apkSha256=sha(apk),installedApkSha256=spot['installedApkSha256'],frameworkApi=102,
            tests=tests,testTotal=sum(tests.values()),lint=dict(errors=0,warnings=0),hostAssertions=175,apkAssertions=280,
            desktop=dict(baseline=before,indexed=after),device=dict(baseline=baseline,final=final,interaction=interaction,settings=spot),
            deviceEnvironment='Nothing Phone(2a)/Android16; LSPosed2.2.1(7912)/API102; Maps26.44.06.1006895251',
            liveMovingNavigationVerified=False,liveNavigationStepPerformanceVerified=False,androidAutoDeferred=True,
            dataUnchanged=True,threadId='01a1bb1b-0d24-7290-a13b-6aa93700262e',
            todoist=dict(project='6hGgFXg25p8QJmxr',section='6hx2x86chpwrxj5J',parent='6hx2x9Q3VcrCc6Rr',
                         diagnosis='6hx3vVCvRfVcfgRr',fix='6hx3vV99PMwpj8jJ',verification='6hx3vVFM7jx93FmJ',manual='6hx2xFQRvW3cHpxr'))
report=f'''# CleverMap 0.4 長路線效能修正

版本 `{version}`，APK SHA256 `{sha(apk)}`，已安裝並從手機讀回確認一致。同一debug簽章、API102-only。0.1–0.3交付與有效證據保留。

## 問題與修正

使用者在161公里導航步驟清單回報嚴重卡頓。程式與原生宿主分析找到可隨路線放大的成本：地圖有命中點便自行逐幀要求重繪／重投影；每個步驟fallback重新累加並掃描全路線；預覽事件也要求重建導航清單；提醒逐列插入反覆搬動原列。這些是已修正的具體放大點，未用追蹤器證明它們是所有卡頓的唯一原因。

- 背景建立不可變路線索引與累積距離；步驟優先使用原生vertex，fallback重用同一索引。空間樹保留原路線順序與120m重複經過語意，仍使用30m幾何初篩與原公告方向規則。
- 用底層polyline識別路線，導航／預覽各有單執行緒與一個待執行項目，新版本取消舊比對，避免無界排隊與過期結果覆寫。
- 合併主執行緒refresh，地圖／預覽更新不通知導航步驟；原生進度已有通知，不重複要求整份明細重建。
- 移除Choreographer自行逐幀循環。透過原生不可變視角、視窗及資料變化決定重投影，投影與文字量測結果快取；Phoenix另以100ms檢查視角，無變化不invalidate。繪圖只走已投影的可見標記；同設備保留最後一次未來經過，移除逐點全清單掃描。
- 提醒以二分查找下一個確定步驟邊界，再一次合併原生列；不裁減路線或提醒數量。設定字串Resources僅在配置變化時重建。沒有重用含宿主context／layout快取的原生列，以保留生命週期。

所有八項原生控制、三類執法資訊與17個獨立更新來源保留。資料未重新下載打包或改分類：2501公告記錄（1811測速、570科技、120區間端點／參考）；資料範圍、路段歸屬及區間限制仍見 [0.3契約](../prototype-0.3-design.md)。

## 本機驗證

53項JVM測試、lint零錯誤／零警告，175個實際宿主DEX／反射契約與280個APK檢查通過。新增測試用凍結0.3的brute-force參考演算法，對隨機迴圈、300相機、三種容差與方向開／關逐筆比較；另驗證4萬頂點正命中與少於100候選segment剪枝、未來同點定位、索引／比對取消、10000個提醒全數保留與小幅倒退步驟的第一匹配語意。API102依賴未打包，無legacy入口、外部launcher／元件／權限；原debug簽章通過。

桌面JVM合成161.644公里、40001頂點、600次步驟fallback、2501公告資料的結果：

| 工作 | 原演算法 | 共用索引 |
| --- | ---: | ---: |
| 一次全資料比對 | 1560.259ms | 9.652ms |
| 600次步驟fallback | 975.609ms | 28.984ms |
| 一次索引建立 | 無 | 10.447ms |

兩版step checksum均48411866.267。此固定合成路線與官方資料的命中為0，不能用它宣稱真實設備檢測；正命中／迴圈一致性由上述單元測試另驗證。桌面數字不是手機畫面耗時。交付前修正了基準工具，確保baseline使用測試內凍結的舊算法而非新版wrapper；同工作負載重現1111.410→25.735ms，checksum一致。原始兩批數據皆保留，不挑選或覆寫舊結果。

可用JDK21重新編譯 `RouteMatcher.java`、`CameraData.java`、測試內 `BruteForceRoute.java` 與 `tools/RoutePerformance.java` 到同一目錄；在專案根目錄執行 `RoutePerformance` 比舊版、`RoutePerformance indexed` 比索引版，均使用內建公開資料。建置／測試仍用 `.\\build.ps1 -Offline`。

## 授權手機驗證

使用者在本輪重新明確允許結束當時導航、安裝並測試。先保存原導航程序的唯讀統計，再結束；之後只建立固定公開座標的152公里路線預覽，始終保留「開始」按鈕且沒有NavigationService。不是啟動新的導航，也沒有測Android Auto或存取帳戶／歷史。

原0.3與新0.4使用同一組公開起點、終點、官方相機停靠座標與相同世界縮放視窗；靜止12秒後重設gfxinfo統計，再以5次top、2秒間隔短取樣（約8秒，另含命令開銷）：

| 手機取樣 | 0.3 | 0.4 |
| --- | ---: | ---: |
| 靜止期間View畫面更新數 | 1014 | 0 |
| Maps CPU平均，排除首個累積樣本 | 68.75% | 33.5% |
| UI hierarchy擷取完成 | 2.497s | 2.364s |

CPU以單核心100%為基準；程序還包含Maps原有渲染／資料載入，短取樣非長時／行車效能保證。gfxinfo未涵蓋Phoenix所有原生渲染，0次表示受測靜止View不再被模組強迫重繪，不能解讀為停止所有地圖工作。原0.3當輪核對安裝版本，APK雜湊沿歷史記錄、沒有當輪重新讀回；0.4已直接讀回APK逐byte SHA一致。

兩版相機及「科技執法」徽章目視可見。0.4平移後圖示與地圖一起右移，沒有停留原像素位置，預覽「開始」仍可見；返回底部入口順序與完整原生設定頁正常。八個值仍全true、17／17來源成功且分類筆數正確。0.4模組日誌有投影／實際標記繪圖成功，沒有受測程序的模組W/E；手機留在原生設定頁。原始畫面與UI只留本機work，交付不含裝置畫面／raw UI／Maps APK／金鑰。

## 待使用者驗收

沒有啟動新的實際導航，所以原問題的161公里導航明細捲動、行進進度、折返、改道、長時間與背景／前景仍需使用者實測。預覽、桌面測試與短取樣不能代替這些情境。縮放／旋轉／傾斜亦未在本輪全部實機覆蓋；密集標籤仍可能重疊。Android Auto依使用者指示暫緩，語音及車機圖層仍未實作。

沿用 [原人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr) 與 [原工程父項](https://app.todoist.com/app/task/6hx2x9Q3VcrCc6Rr)，人工項僅使用者本人完成。完整數據及APK綁定在同名JSON與交付verification目錄。
'''
reports=root/'docs/verification';reports.mkdir(exist_ok=True)
(reports/'prototype-0.4.0.md').write_text(report,encoding='utf-8')
(reports/'prototype-0.4.0.json').write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
for name in ['prototype-0.4.0.md','prototype-0.4.0.json']:shutil.copyfile(reports/name,evidence/name)
target=delivery/f'CleverMap-{version}-debug.apk';shutil.copyfile(apk,target)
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
(delivery/'SHA256SUMS.txt').write_text('\n'.join(f'{sha(p)}  {p.name}' for p in [target,archive])+'\n',encoding='utf-8')
tracking=root/'work/tracking-v0.4.json';checkpoint=json.loads(read(tracking))
checkpoint.update(stage='delivered-manual-navigation-pending',record=record,sourceFilesVerified=len(files),sourceSha256=sha(archive),
                  next='Read back completed verification and original parent/manual; user validates actual long navigation')
tracking.write_text(json.dumps(checkpoint,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(dict(apk=str(target),apkSha256=sha(target),sourceFiles=len(files),sourceSha256=sha(archive)),ensure_ascii=False))

"""Package the bounded Pixel investigation; never label the unobserved road symptom fixed."""
from pathlib import Path
from datetime import datetime, timezone
import json, hashlib, shutil, zipfile, html

root=Path(__file__).resolve().parents[1]
base=root/'work/capsule-phone-investigation-20261116';d=base/'device'
out=root/'dist/0.9.4-prototype';out.mkdir(exist_ok=True)
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def write(p,v):p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
def copy(p,q):
    q.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,q);assert sha(p)==sha(q)

apk=root/'app/build/outputs/apk/debug/app-debug.apk';digest=sha(apk)
candidate=load(d/'candidate.json');final=load(d/'final-state.json');audit=load(d/'source-audit.json')
scenes=load(d/'scene-review.json');media=load(d/'media-audit.json');cleanup=load(d/'process-cleanup.json')
assert digest==candidate['apkSha256']==final['apkSha256']==audit['apkSha256']
assert candidate['code']==65 and final['restoredAfterRestart'] and final['helperRetainedByUser']
assert final['switchesCompared']==23 and final['savedSummariesCompared']==31 and final['displayDistanceMeters']==1000
assert len(audit['changed'])==1 and len(audit['unchanged'])==87 and audit['tests']==294 and not audit['nativePositionWrites']
assert scenes['allPassed'] and len(scenes['checks'])==15 and not scenes['originalSymptomReproduced']
assert len(media)==6 and all(m['fullDecode'] and m['audio']==['aac'] and m['video']==['h264'] for m in media)
assert cleanup['publicMockProvidersRemoved'] and cleanup['recordingServerAbsent'] and cleanup['navigationAbsent']
assert 'BUILD SUCCESSFUL' in (base/'build-code65.log').read_text() and 'v2): true' in (base/'signature-code65.txt').read_text()
integrity=load(base/'apk-checks-code65.json');assert integrity['apkSha256']==digest and len(integrity['checks'])==44
name='CleverMap-0.9.4-prototype-debug.apk';copy(apk,out/name)
rec=out/'recordings';rec.mkdir(exist_ok=True)
for m in media:
    target=rec if m['file'] in ['03-exact64-public-with-audio.mp4','17-code65-scenes-with-audio.mp4'] else out/'verification/recordings'
    copy(root/m['path'],target/m['file'])
labels={
    '03-exact64-public-frame-5':'原0.9.3：同程序手機導航已顯示',
    '18-code65-navigation':'0.9.4：正常導航顯示',
    '19-code65-menu':'展開選單：隱藏',
    '20-code65-return':'返回導航：恢復',
    '21-code65-resume':'手機背景再返回：顯示',
    '23-code65-outside-100m':'暫設100公尺：超出範圍，只保留原生時速圓',
    '25-code65-restored-1km':'恢復原1公里：膠囊顯示',
    '26-final-navigation-ended':'結束導航：隱藏'}
figures=[]
for key,label in labels.items():
    copy(d/(key+'.png'),rec/(key+'.png'))
    figures.append(f'<figure><a href="{key}.png"><img loading="lazy" src="{key}.png"></a><figcaption>{html.escape(label)}</figcaption></figure>')
(rec/'watch.html').write_text('''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>Pixel手機膠囊調查</title><style>body{font:17px system-ui;max-width:1100px;margin:28px auto;padding:0 20px;background:#111827;color:#f1f5f9;line-height:1.75}video{max-width:100%;max-height:78vh}img{max-width:100%;max-height:570px}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(230px,1fr));gap:18px}figure{margin:0}a{color:#93c5fd}</style><h1>Pixel 手機膠囊調查・0.9.4</h1><p>這是公開定位模擬與實際系統音訊錄影。原道路回報「原生時速圓仍在但膠囊消失」尚未重現，不能把以下成功測試當成原問題已修復。</p><h2>原0.9.3／code64</h2><p>同一Maps程序、不重裝、不改原設定即出現膠囊。</p><video controls preload="metadata" src="03-exact64-public-with-audio.mp4"></video><h2>0.9.4／code65</h2><p>修正遮罩父層透明度判斷，加入不含位置的隱藏原因。正常／選單／恢復／背景返回，以及100公尺門檻→恢復原1公里。範圍外測試是刻意改設定，不是重現原道路故障。</p><video controls preload="metadata" src="17-code65-scenes-with-audio.mp4"></video><div class="grid">'''+''.join(figures)+'''</div><p>最終23個原開關及31個保存設定摘要重啟相同，範圍恢復1公里；模擬定位、導航及錄影已停止，助手依使用者指示保留。完整原因分類與限制見<a href="../verification-report.md">調查報告</a>。未新增車載、道路或人工驗收。</p></html>''',encoding='utf-8')

report=f'''# Pixel 手機膠囊調查與0.9.4診斷版本

本次已完成相關顯示呼叫鏈的程式審查與連線Pixel測試，修正一個條件性遮罩弱點並補齊原因診斷。**原道路症狀尚未重現，精確根因尚未證實，問題追蹤保持開啟。**

最終0.9.4-prototype／code65，APK SHA-256 `{digest}`。實測Pixel7Pro／Android17／Maps26.46.00.1016872485。先前版本、錄影與失敗紀錄保留。

## 已證實的實際狀態

- Pixel起初確實安裝原0.9.3/code64，SHA與交付完全一致；原設定啟用、1公里、語音ON／1.5倍、助手已存在。不是因Pixel仍停在code63。
- 在原Maps PID13930、沒有重裝／重啟或改偏好的條件下，固定公開路線即顯示308→301公尺／上圓60／原生速度9的膠囊。這排除「Pixel／Android17一律不能顯示」，不能排除特定路段或時機缺陷。
- 使用者補充原生時速圓仍可見，而且從未連車載也會發生。因此不能把車載斷線當成已確定觸發條件。
- 此次沒有取得原道路發生當下的最近候選、路線比對及畫面判定狀態，沒有保留私人GPS／路線。公開模擬成功不等於原道路故障修復。

## 完整相關呼叫鏈與可能原因

三路審查涵蓋ModuleEntry初始化／Activity掛載、MapHost地圖狀態、RouteEngine路線擷取／進度／候選、CarMapHost差異、NativeNavigationHud所有提前返回條件，以及NavigationHudModel／NativeSpeedBadge。兩位子代理分別審查生命週期與遮罩／修正差異，結論經主代理核對。

| 條件 | 為何原生速度可見而膠囊不出現 | 本次證據與結論 |
| --- | --- | --- |
| 顯示距離與前方候選 | 原生時速不需要前方執法；膠囊要求所選路線上的最近未通過候選，在設定範圍內 | 已刻意把範圍暫設100公尺，約308公尺候選時原生圓存在而膠囊隱藏，日誌OUTSIDE_DISPLAY_DISTANCE；恢復原1公里即顯示。**不是原道路原因證明** |
| 路線比對pending／failed／沒有前方候選 | native速度與路線比對是不同來源 | 原程式有這些門檻，現在分別記錄原因；未在原道路故障當下取得狀態 |
| 手機mapSurface不是NAVIGATION | 手機有此額外門檻，車載跳過它 | Maps26.46原生分類為階層enum，DIRECTIONS根值1與NAVIGATION根值2不能同時成立，沒有證據顯示判斷順序錯誤；保留門檻 |
| 初始化觀察空窗 | hook只觀察之後的狀態，若既有狀態先發布且不再更新，可能未取得初值 | 是來源上可成立的條件風險，Pixel本次冷啟動及原程序均可用，**沒有重現**，不猜測修改初始化 |
| 遮罩父層alpha=0 | child自身可見且alpha>0，但整個父層透明時其實不遮擋；原visibleBounds只檢查自身alpha | 已修正父層透明度判斷；**未證實原道路當下有此條件** |
| 拖移／總覽 | Maps自己會隱藏原生速度圓 | Pixel實錄拖移及總覽時兩者均隱藏，回到目前位置後同時恢復，不符合使用者「原生圓仍在」的症狀 |

關鍵來源：NativeNavigationHud.java的renderBadge／navigationScene／visibleBounds，RouteEngine.java的navigationMapVisible／captureMap，NavigationHudModel.java的nearest／within。詳細代理證據另存本次work目錄的source-review-lifecycle.md及source-review-visibility.md。

沒有採用兩個不成立的推論：STOP雖保留mapSurface，但已清掉active snapshot，不能單憑這點斷言殘留；歷史sheet的2287..2340與speed的2130..2252根本不相交，不能拿它聲稱Pixel的收合面板誤判。也沒有用任意高度或版本白名單替代原生場景判斷。

## 0.9.4修改與診斷

只有NativeNavigationHud一個production檔改動；相對0.9.3其餘87個main檔位元組相同。RouteEngine、資料、設定、語音、NativeSpeedBadge與NavigationHudModel未改。沒有原生translation、尺寸、padding、字型、單位或位置寫入，保留原位、上下等大與大字雙行距離。

visibleBounds現在核對父層alpha。另新增CleverMapHud固定原因碼，區分手機／車載及恢復VISIBLE：未掛載、停用、無導航、無原生速度／透明、非導航地圖、場景資源缺失、全螢幕頁／展開選單、路線比對中／失敗、進度未知、無前方候選、超出顯示距離與繪製異常。新增日誌不含座標、地址、候選ID或速度值；每個surface至多每秒一筆，只在狀態改變後輸出。既有語音日誌與開關不變。

這項節流會略過不足1秒且已恢復的短暫狀態，不能以沒有隱藏日誌排除瞬間閃爍。已掛載surface中的持續缺失在後續tick會留下原因；若HUD從未建立或根本沒有surface，仍需以安裝契約日誌、Activity掛載與原生階層另外核對，不能把缺少原因碼當作正常證明。VISIBLE代表繪製流程完成，本次另以截圖、原生根子節點與有聲錄影核對實際畫面。

## 驗證與還原

294項JVM測試通過；lint零錯誤／一個既有OldTargetApi警告；44項APK完整性及v2簽章通過。15個場景斷言包含6個原64與9個新65步驟；原版本與新版本證據分開。

code65在Pixel實測正常導航、展開選單、返回、背景再返回、結束導航，以及100公尺範圍外→恢復原1公里均符合預期；日誌實際出現VISIBLE、EXPANDED_NAVIGATION_SHEET、NO_ACTIVE_ROUTE與OUTSIDE_DISPLAY_DISTANCE。六段H264／AAC影片完整解碼，是真實系統音軌，沒有後製音訊。

讀取工具起初使用dumpsys activity top，被其他應用的dump逾時阻擋；改為限定Maps元件後正常。拖移測試11最初誤設「應顯示」，但截圖證明原生圓也消失，修正判讀為預期隱藏；不把它算成原問題重現。APK檢查器改版初次誤改DEX數字offset，修正後44項通過，沒有因此改動產品。

測後重新啟動Maps，23個原開關與31個保存摘要全部相同；排除一個唯讀區間執行狀態。範圍1公里、語音ON／1.5倍、區間開關、旋轉0／0與定位原值保留。模擬providers、導航、錄影server與自有UI暫存已清理，**Pixel助手依使用者指示保留**。最終code65留機且雜湊讀回一致。

沒有新增車載／DHU、實車、真實道路、藍牙、揚聲器或人工驗收；舊車載證據不冒充65驗證。沒有Git發布。

原controls任務6j2cFgQ8XJ6p4vrr保持OPEN，待真實症狀出現時用新原因碼核對；本次場景與診斷交付沿原scene6j2f8rC5r35CpfVr。父6hx2x9Q3VcrCc6Rr／其他HUD卡片／獨立人工6hx2xFQRvW3cHpxr保持原狀，人工僅使用者勾選。checkpoint：work/tracking-navigation-hud.json。
'''
result=dict(version='0.9.4-prototype',versionCode=65,apk=dict(file=name,sha256=digest),generatedAt=datetime.now(timezone.utc).isoformat(),
    originalSymptomReproduced=False,originalRootCauseProven=False,roadIssueResolved=False,
    sourceAudit=audit,apkIntegrity=integrity,sceneReview=scenes,settingsRestored=final,processCleanup=cleanup,
    recordings=media,manualUserOnly=True,carRuntimeRetested=False,gitPublished=False)
for p in [out/'verification-report.md',root/'docs/verification/prototype-0.9.4.md']:p.write_text(report,encoding='utf-8')
for p in [out/'verification-report.json',root/'docs/verification/prototype-0.9.4.json']:write(p,result)
(out/'README.md').write_text('# CleverMap 0.9.4 Pixel診斷原型\n\n修正條件性遮罩透明度弱點並記錄膠囊隱藏原因。原道路症狀尚未重現，不能宣稱已修復。recordings/watch.html有原64及新65有聲錄影；詳細證據與還原見verification-report.md。\n',encoding='utf-8')
v=out/'verification';v.mkdir(exist_ok=True)
for n in ['build-code65.log','signature-code65.txt','manifest-code65.txt','apk-checks-code65.json','source-review-lifecycle.md','source-review-visibility.md']:
    copy(base/n,v/n)
for n in ['source-audit.json','scene-review.json','media-audit.json','resume-original.json','final-after-restart.json','final-state.json','process-cleanup.json','mock-cleanup.json','candidate.json','01-connected-metadata.json','28-final65-metadata.json']:
    copy(d/n,v/n)
copy(d/'17-code65-scenes-module.log',v/'17-code65-scenes-module.log')
for c in scenes['checks']:copy(d/(c['name']+'.json'),v/'scenes'/(c['name']+'.json'))
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):copy(p,v/p.name)
copy(root/'app/build/reports/lint-results-debug.xml',v/'lint-results-debug.xml')
files=[]
for folder in ['app/src','docs','tools','gradle/wrapper']:
    files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts and p.suffix not in ['.apk','.pyc','.class'])
files.extend(root/n for n in ['AGENTS.md','README.md','build.ps1','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','app/build.gradle'])
files=sorted(set(files));archive=out/'CleverMap-0.9.4-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(apk=result['apk'],source=dict(file=archive.name,sha256=sha(archive),files=len(files)),
    files=[dict(path=p.relative_to(out).as_posix(),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(out.rglob('*')) if p.is_file() and p.name!='manifest.json'])
write(out/'manifest.json',manifest)
print(json.dumps(dict(apk=result['apk'],source=manifest['source'],scenes=len(scenes['checks']),recordings=len(media),roadIssueResolved=False)))

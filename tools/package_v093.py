"""Package the navigation-only scene correction and bounded Pixel investigation."""
from pathlib import Path
from datetime import datetime,timezone
import json,hashlib,shutil,zipfile,html
root=Path(__file__).resolve().parents[1];base=root/'work/capsule-navigation-only-20261115';d=base/'device';pixel=root/'work/capsule-pixel-investigation-20261115';out=root/'dist/0.9.3-prototype';out.mkdir(exist_ok=True)
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def write(p,v):p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
def copy(p,q):q.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,q);assert sha(p)==sha(q)
apk=root/'app/build/outputs/apk/debug/app-debug.apk';digest=sha(apk);candidate=load(d/'candidate.json');final=load(d/'final-state.json');audit=load(d/'source-audit.json');scenes=load(d/'scene-review.json');media=load(d/'media-audit.json');cleanup=load(d/'process-cleanup.json')
assert digest==candidate['apkSha256']==final['apkSha256']==audit['apkSha256']
assert candidate['code']==64 and final['restoredAfterRestart'] and final['helperAbsent'] and final['navigationAbsent']
assert final['switchesCompared']==23 and final['savedSummariesCompared']==32 and final['pixelHelperRetainedByUser']
assert len(audit['changed'])==2 and len(audit['unchanged'])==86 and audit['tests']==294 and not audit['nativePositionWrites']
assert scenes['allPassed'] and len(scenes['checks'])==11 and all(m['fullDecode'] for m in media) and len(media)==5
assert 'BUILD SUCCESSFUL' in (pixel/'build-code64.log').read_text() and 'v2): true' in (base/'signature-code64.txt').read_text()
integrity=load(base/'apk-checks-code64.json');assert integrity['apkSha256']==digest and len(integrity['checks'])==44
assert cleanup['nothingHelperAbsent'] and cleanup['nothingRecordingServerAbsent'] and cleanup['nothingNavigationAbsent']
pixelstate=load(pixel/'device-switch-checkpoint.json');assert pixelstate['publicReplayWorked'] and pixelstate['userConfirmedVisible'] and pixelstate['pixelHelperRetainedByUser'] and not pixelstate['cleanupPending']
name='CleverMap-0.9.3-prototype-debug.apk';copy(apk,out/name);rec=out/'recordings';rec.mkdir(exist_ok=True)
for m in media:
    source=root/m['path']
    target=rec if m['file'] in ['03-navigation-scenes-with-audio.mp4','02-public-exact63-with-audio.mp4'] else out/'verification/recordings'
    copy(source,target/m['file'])
labels={'04-normal-navigation':'正常導航：顯示','05-expanded-menu':'展開導航選單：隱藏','06-back-to-navigation':'收合選單：恢復','08-route-details':'路線明細：隱藏','10-route-preview':'路線預覽：隱藏','13-native-navigation-settings':'原生導航設定：隱藏','15-returned-navigation':'返回導航：恢復','16-navigation-ended':'結束導航：隱藏'}
movie=d/'03-navigation-scenes-with-audio.mp4';birth=movie.stat().st_birthtime;duration=next(m['duration'] for m in media if m['file']==movie.name)
buttons=[];images=[]
for key,label in labels.items():
    p=d/(key+'.png');copy(p,rec/p.name);seconds=max(0,min(duration-1,p.stat().st_mtime-birth-1))
    buttons.append(f'<button onclick="document.getElementById(\'main\').currentTime={seconds:.1f}">{html.escape(label)}</button>')
    images.append(f'<figure><a href="{p.name}"><img loading="lazy" src="{p.name}"></a><figcaption>{html.escape(label)}</figcaption></figure>')
copy(pixel/'device/02-frame-0.png',rec/'pixel-original63-visible.png')
(rec/'watch.html').write_text('<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>CleverMap 導航畫面限定膠囊</title><style>body{font:17px system-ui;background:#111827;color:#f1f5f9;max-width:1100px;margin:30px auto;padding:0 20px;line-height:1.7}video{max-width:100%;max-height:80vh}button{padding:9px;margin:5px;font:inherit}img{max-width:100%;max-height:550px}figure{margin:10px}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(230px,1fr));gap:15px}</style><h1>0.9.3／code64・只在正常導航地圖顯示</h1><p>Nothing A142手機公開定位模擬。正常導航顯示；展開選單、設定、明細、預覽及結束導航隱藏；返回導航恢復。下圓沿原生位置，未新增偏移。影片有實際系統音軌。</p><video id="main" controls preload="metadata" src="03-navigation-scenes-with-audio.mp4"></video><p>快速定位（時間約略）：</p>'+''.join(buttons)+'<div class="grid">'+''.join(images)+'</div><h2>Pixel調查：原0.9.2已可正常顯示</h2><p>以下仍為原code63、Android17，未重新安裝或改顯示距離。同一公開路線已出現膠囊，使用者也確認正常；這段不是code64的Pixel測試。Pixel助手依使用者指示保留，沒有在斷線後操作。</p><video controls preload="metadata" src="02-public-exact63-with-audio.mp4"></video><p><img src="pixel-original63-visible.png"></p><p>完整限制與還原結果見上層verification-report.md。本輪未測DHU、實車、真實道路、藍牙或人工聽感。</p></html>',encoding='utf-8')
rows='\n'.join('| '+labels.get(c['name'],c['name'])+' | '+('顯示' if c['capsuleRootChildVisible'] else '隱藏')+' | 通過 |' for c in scenes['checks'])
report=f'''# CleverMap 0.9.3：導航畫面限定膠囊與Pixel調查

最終code64，APK SHA-256 `{digest}`。本輪修正版實測：Nothing A142／Android16／Maps26.46.00.1016872485。Pixel調查為原0.9.2/code63／Android17，不能把它當成Pixel code64驗證。

## 調查結果

1. Pixel安裝的63雜湊與已交付APK完全相同。Maps程序起於模組安裝之後；原生時速122×122元件可見，模組導航與HUD回呼存在。排除裝到舊APK、未重啟及原生時速未開啟這三種解釋。
2. Pixel實際設定為啟用、1公里顯示距離，資料載入17／17來源及6312點；相容性可用。固定公開路線、不改這些設定、不重裝／重啟Maps，同一PID4192已錄到185公尺／上圓60／原生39的完整膠囊，通過後又切到963公尺。使用者明確確認Pixel正確顯示。
3. 原回報路段當時的最近候選距離未取得，未讀取或保存使用者真實GPS與路線；不能追溯斷言當時一定在1公里門檻內，也不能捏造Android17普遍不相容。固定公開路線已證明原63可在此Pixel工作。
4. 使用者另提供導航選單展開後仍有膠囊的畫面。這是真正可定位的顯示範圍缺陷：63只看導航狀態與原生速度View可見性；原生View在選單下方仍存在，而自有完整視窗繪圖層在選單上方，因而殘留。

## 修正

手機另外核對Maps自己的NAVIGATION地圖狀態；利用原生nav_sheet_content可見範圍與原時速範圍判定選單遮擋，並檢查fullscreens_group是否已有其他可見頁。選單、設定、明細、預覽等畫面移除自有膠囊；返回正常導航再建立。條件每次原生繪製前重新核對，不依賴車輛移動或語音回呼。

不修改原生時速元件／祖先的translation、尺寸、padding、字型或單位；原位雙圓、大字雙行距離、依上圓速限超速才紅框維持不變。只有NativeNavigationHud與RouteEngine兩個production檔改動，86個main檔相對0.9.2原位元組相同，含NativeSpeedBadge、NavigationHudModel、設定、語音及資料。

294項JVM、lint零錯誤／一個既有OldTargetApi警告、44項APK完整性、v2簽章通過。本輪新增兩個場景資源名稱在保留的26.44、26.45、26.46 APK樣本皆存在，實際runtime為26.46；不是版本白名單。

## 有效手機實測

| 畫面／步驟 | 膠囊 | 結果 |
| --- | --- | --- |
{rows}

原生導航設定僅查看，沒有點選聲音或其他開關。讀取工具起初等待UI靜止失敗，及Nothing的DecorView輸出格式與Pixel不同，均已修正驗證工具；實際畫面一直有正常膠囊，不把工具讀取錯誤算成產品失敗。最後用原生視窗直接子節點、截圖與連續有聲錄影互相核對。五段本輪影片全部完整解碼。

## 設定及工具收尾

Nothing在本輪讀回原設定23開關與32個設定摘要，重新啟動後逐項相同；原值包含語音ON、區間估算及區間路徑ON，沒有套用早期測試的OFF快照。顯示距離1公里、旋轉0／0與定位原值保留。Nothing臨時助手、模擬providers、導航、錄影及自有UI暫存已清除；未啟動DHU或AA測試服務。最終64已留機且讀回雜湊一致。

Pixel在拔線前模擬與錄影已自然完成，偏好未由代理更改。卸除助手時設備已斷線，沒有把指令改送Nothing。使用者隨後明確指示「Pixel的助手不必清理直接完成」，因此保留助手，不再列為待清理，也沒有宣稱斷線後已卸除或完成Pixel末狀態讀回。

本輪手機場景限定驗證不替代車載／DHU新版本、實車、道路、藍牙、揚聲器或使用者人工驗收。原0.9.2及更早交付全部保留，未發布Git。

沿原父6hx2x9Q3VcrCc6Rr；本次新必要子6j2f8rC5r35CpfVr，workID clevermap-speedometer-navigation-only-v1。原controls6j2cFgQ8XJ6p4vrr保存Pixel調查與助手保留決定；既有HUD兩子保留其他未完卡片範圍，獨立manual6hx2xFQRvW3cHpxr仍user-only。checkpoint work/tracking-navigation-hud.json。
'''
result=dict(version='0.9.3-prototype',versionCode=64,apk=dict(file=name,sha256=digest),generatedAt=datetime.now(timezone.utc).isoformat(),sourceAudit=audit,apkIntegrity=integrity,sceneReview=scenes,settingsRestored=final,processCleanup=cleanup,pixelInvestigation=pixelstate,recordings=media,manualUserOnly=True,carRuntimeRetested=False,gitPublished=False)
for p in [out/'verification-report.md',root/'docs/verification/prototype-0.9.3.md']:p.write_text(report,encoding='utf-8')
for p in [out/'verification-report.json',root/'docs/verification/prototype-0.9.3.json']:write(p,result)
(out/'README.md').write_text('# CleverMap 0.9.3\n\n膠囊只在正常導航地圖顯示，展開選單、設定、明細、預覽或結束導航時隱藏。安裝本目錄APK；recordings/watch.html可看連續有聲驗證及各頁截圖。完整Pixel調查及限制見verification-report.md。\n',encoding='utf-8')
v=out/'verification';v.mkdir(exist_ok=True)
copy(pixel/'build-code64.log',v/'build-code64.log')
for n in ['signature-code64.txt','manifest-code64.txt','apk-checks-code64.json']:copy(base/n,v/n)
for n in ['source-audit.json','scene-review.json','media-audit.json','resume-original.json','final-after-restart.json','final-state.json','process-cleanup.json','mock-cleanup.json','candidate.json']:copy(d/n,v/n)
for c in scenes['checks']:copy(d/(c['name']+'.json'),v/'scenes'/(c['name']+'.json'))
for n in ['metadata-original.json','native-settings-status.json']:copy(pixel/'device'/n,v/('pixel-'+n))
copy(pixel/'device-switch-checkpoint.json',v/'pixel-helper-user-decision.json')
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):copy(p,v/p.name)
copy(root/'app/build/reports/lint-results-debug.xml',v/'lint-results-debug.xml')
files=[]
for folder in ['app/src','docs','tools','gradle/wrapper']:files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts and p.suffix not in ['.apk','.pyc','.class'])
for n in ['AGENTS.md','README.md','build.ps1','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','app/build.gradle']:files.append(root/n)
files=sorted(set(files));archive=out/'CleverMap-0.9.3-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(apk=result['apk'],source=dict(file=archive.name,sha256=sha(archive),files=len(files)),files=[dict(path=p.relative_to(out).as_posix(),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(out.rglob('*')) if p.is_file() and p.name!='manifest.json'])
write(out/'manifest.json',manifest);print(json.dumps(dict(apk=result['apk'],source=manifest['source'],recordings=len(media),scenes=len(scenes['checks']))))

"""Package the fixed native-anchor refinement; keep 0.9.1 immutable."""
from pathlib import Path
from datetime import datetime,timezone
import json,hashlib,shutil,zipfile,html
root=Path(__file__).resolve().parents[1];base=root/'work/dual-circle-hud-final';d=base/'device63';e=root/'work/dual-circle-hud'
out=root/'dist/0.9.2-prototype';out.mkdir(exist_ok=True)
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def write(p,v):p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
def copy(p,q):q.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,q);assert sha(p)==sha(q)
apk=root/'app/build/outputs/apk/debug/app-debug.apk';digest=sha(apk)
assert digest==load(d/'candidate.json')['apkSha256']==load(d/'final-state.json')['apkSha256']
assert 'BUILD SUCCESSFUL' in (e/'build-code63.log').read_text() and 'v2): true' in (e/'signature-code63.txt').read_text()
source=load(base/'source-audit-code63.json');assert source['apkSha256']==digest and not source['nativeTranslationWrites'] and len(source['changed'])==2 and len(source['unchanged'])==86
tests=load(e/'source-audit.json');assert tests['unitTests']==294 and tests['apkSha256']==digest
integrity=load(base/'apk-checks-code63.json');assert len(integrity['checks'])==44 and integrity['apkSha256']==digest
final=load(d/'final-state.json');assert final['restoredAfterRestart'] and final['helperAbsent'] and final['navigationServiceAbsent'] and final['settingsCompared']==23
connection=load(d/'connection-cleanup.json');assert all(connection[k] for k in ['serverStopped','developerModeOff','forwardAbsent','dhuClosed'])
process=load(d/'process-cleanup.json');assert process['thoseProcessesAbsent'] and process['deviceRecordingServersAbsent']
distance=load(d/'distance-final-after-restart.json');assert distance['meters']==1000 and distance['restarted']
media=load(d/'media-audit.json');assert media and all(m['fullDecode'] for m in media)
review=load(d/'runtime-review.json');assert all(review[k] for k in ['phoneCapsule','carCapsule','carOverLimitRing','carNativeRestored','nativeAnchorUnchanged','rightEdgeComplete'])
geometry=load(d/'geometry-review.json');assert geometry['equalDiameter'] and geometry['nativeAnchorUnchanged'] and geometry['rightPaddingPresent']
name='CleverMap-0.9.2-prototype-debug.apk';copy(apk,out/name)
captions={
 '04-phone1000-with-audio.mp4':'最終code63手機：原生下圓固定原位，雙行大字距離與上圓，原生速度低於60保留原樣。公開模擬，實際系統音軌；原語音OFF。',
 '08-car-fresh-screen-only.mp4':'最終code63車載：膠囊開啟時原生時速不偏移；科技類型及速限60／超速紅框，大字雙行距離、完整圓弧。DHU公開模擬，純畫面。',
 '07b-car-stop-screen-only.mp4':'最終code63車載：片段結尾約24秒原生結束導航，清除膠囊；下圓與開啟時維持同一原生位置。純畫面。'}
rec=out/'recordings';rec.mkdir(exist_ok=True)
for m in media:copy(d/m['file'],(rec if m['file'] in captions else out/'verification/recordings')/m['file'])
for n in review['screenshots']:copy(d/n,rec/n)
cards=''.join(f'<section><h2>{html.escape(n)}</h2><p>{html.escape(c)}</p><video controls preload="metadata" src="{html.escape(n)}"></video></section>' for n,c in captions.items())
cards='<section><h2>膠囊開啟／關閉位置比對</h2><p>以下取自07b影片第3秒與24.8秒；下圓維持同一原生位置。</p><p>開啟</p><img style="max-width:100%" src="car-before-stop.png"><p>關閉</p><img style="max-width:100%" src="car-native-fixed-off.png"></section>'+cards
(rec/'watch.html').write_text('<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>CleverMap 固定原位膠囊</title><style>body{font:17px system-ui;background:#111827;color:#f1f5f9;max-width:1000px;margin:30px auto;padding:0 20px;line-height:1.7}video{max-width:100%;max-height:80vh}section{margin:35px 0}h2{font-size:20px}</style><h1>0.9.2／code63・固定原生時速位置</h1><p>膠囊開啟與關閉，下圓始終以 Maps 原生圓心繪製，不修改原生元件及其祖先的 translation、尺寸或 padding。完整視窗繪圖保留大字雙行距離、同徑上圓與原生下圓，只有依上圓有效速限超速時新增紅框。</p><p>以下為手機與官方DHU公開模擬，非實體車機或真實道路驗收。</p>'+cards+'</html>',encoding='utf-8')
report=f'''# CleverMap 0.9.2 固定原位膠囊

最終code63／APK SHA-256 `{digest}`。Nothing A142／Android16／Maps26.46.00.1016872485／Android Auto18.0.664264-release／官方DHU2.0。17.74.18是Google應用版本，先前0.9.1摘要把它列為Android Auto；以本輪原生AA版本頁讀回為準。

使用者最新要求膠囊開啟時與原本時速位置一致，不進行偏移。本版移除全部原生元件與祖先的translation寫入、避邊內縮及復位邏輯；直接使用當下原生速度View在完整視窗內的圓心。保留0.9.1已修好的普通root子View繪圖，避免車載ViewOverlay裁切。自有View不攔截觸控，隱藏時移除。

大字距離上行數值／下行公尺或公里、上下同徑圓、原生下圓字型與單位及依上圓速限超速才紅框均保留。原生顯示距離12選項／預設1公里及語音行為未修改。

294項JVM／lint零錯誤、一個既有OldTargetApi警告／44項APK完整性／v2簽章通過。相對已交付0.9.1，只有NativeNavigationHud及NavigationHudModel兩個production檔修改，86個main檔原位元組不變；NativeSpeedBadge、設定、語音與資料均相同。原語意接點來源未改，保留0.9.1的26.44／26.45／26.46各16項HUD與26.46 295項宿主角色契約，不聲稱本輪重跑這些不變契約。

手機及DHU最終63已錄；幾何證據見geometry-review.json。08第50秒：原生68／上圓60，兩紅框皆54×54像素，水平圓心760.5；膠囊兩側727／793保留完整間距。07b第3秒及24.8秒的原生白圓邊緣取樣圓心只差0.5像素，落在H264邊緣取樣誤差內；程式完全沒有原生位置寫入。現場另目視開關前後無移位，沒有回跳。所有本輪影片完整解碼。位置與樣式以本輪63證據為準，不把62的避邊偏移當作本版成功證據。

本輪新鮮原設定23個開關與32個設定摘要，重啟後比對相同；另有一個唯讀「目前區間狀態」在重啟前讀回「行程估算已關閉」，重啟後掃描未取得該列，未把它當作保存設定。區間估算開關仍確認OFF。顯示距離1公里讀回、旋轉0／0及定位原值保留。定位助手及providers、導航、AA伺服器／開發模式／5277轉發、DHU與錄影均已清理，最終63留機且雜湊一致。

交付邊界仍為公開模擬的手機及DHU顯示；實車、真實道路、藍牙、揚聲器及人工驗收另行保留。既有導航卡片其他範圍未完成，不發布Git。沿原controls6j2cFgQ8XJ6p4vrr/workID clevermap-speedometer-display-settings-v1及HUD兩子；parent6hx2x9Q3VcrCc6Rr／獨立user-only manual6hx2xFQRvW3cHpxr保持OPEN。checkpoint work/tracking-navigation-hud.json。0.9.1及更早交付全部保留。
'''
result=dict(version='0.9.2-prototype',versionCode=63,apk=dict(file=name,sha256=digest),generatedAt=datetime.now(timezone.utc).isoformat(),sourceAudit=source,unitTests=294,apkIntegrity=integrity,settingsRestored=final,connectionCleanup=connection,processCleanup=process,distanceRestored=distance,runtimeReview=review,geometry=geometry,recordings=media,manualUserOnly=True,gitPublished=False)
for p in [out/'verification-report.md',root/'docs/verification/prototype-0.9.2.md']:p.write_text(report,encoding='utf-8')
for p in [out/'verification-report.json',root/'docs/verification/prototype-0.9.2.json']:write(p,result)
(out/'README.md').write_text('# CleverMap 0.9.2 固定原位膠囊\n\n安裝本目錄APK。膠囊開啟／關閉下圓位置相同，保留原生樣式；查看recordings/watch.html與verification-report.md。預設前方1公里內顯示，可在設定調整。\n',encoding='utf-8')
v=out/'verification';v.mkdir(exist_ok=True)
for n in ['build-code63.log','signature-code63.txt','source-audit.json']:copy(e/n,v/n)
for n in ['source-audit-code63.json','apk-checks-code63.json','manifest-code63.txt']:copy(base/n,v/n)
for n in ['resume-original.json','candidate.json','final-after-restart.json','final-state.json','distance-final-after-restart.json','connection-cleanup.json','mock-cleanup.json','process-cleanup.json','media-audit.json','runtime-review.json','geometry-review.json']:copy(d/n,v/n)
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):copy(p,v/p.name)
copy(root/'app/build/reports/lint-results-debug.xml',v/'lint-results-debug.xml')
files=[]
for folder in ['app/src','docs','tools','gradle/wrapper']:files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts and p.suffix not in ['.apk','.pyc','.class'])
for n in ['AGENTS.md','README.md','build.ps1','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','app/build.gradle']:files.append(root/n)
files=sorted(set(files));archive=out/'CleverMap-0.9.2-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(apk=result['apk'],source=dict(file=archive.name,sha256=sha(archive),files=len(files)),files=[dict(path=p.relative_to(out).as_posix(),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(out.rglob('*')) if p.is_file() and p.name!='manifest.json'])
write(out/'manifest.json',manifest);print(json.dumps(dict(apk=result['apk'],source=manifest['source'],recordings=len(media))))

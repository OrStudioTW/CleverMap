"""Package the final native anchored capsule, recorded evidence and bounded verification."""
from pathlib import Path
from datetime import datetime,timezone
import hashlib,json,shutil,zipfile,html

root=Path(__file__).resolve().parents[1];e=root/'work/dual-circle-hud';runtime=root/'work/dual-circle-hud-final';d=runtime/'device62';old=runtime/'device50'
out=root/'dist/0.9.1-prototype';out.mkdir(exist_ok=True)
read=lambda p:p.read_text(encoding='utf-8-sig')
load=lambda p:json.loads(read(p))
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def write(p,value):p.write_text(json.dumps(value,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
def copy(source,target):target.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(source,target);assert sha(source)==sha(target)

apk=root/'app/build/outputs/apk/debug/app-debug.apk';digest=sha(apk)
assert digest==load(d/'candidate.json')['apkSha256']==load(d/'final-state.json')['apkSha256']
assert 'BUILD SUCCESSFUL' in read(e/'build-code62.log') and 'v2): true' in read(e/'signature-code62.txt')
source=load(e/'source-audit.json');assert source['apkSha256']==digest and source['unitTests']==294
assert len(source['unchanged'])==79 and len(source['changed'])==8 and len(source['new'])==1
integrity=load(runtime/'apk-checks-code62.json');assert integrity['apkSha256']==digest and len(integrity['checks'])==44
final=load(d/'final-state.json');assert final['restoredAfterRestart'] and final['helperAbsent'] and final['navigationServiceAbsent']
connection=load(d/'connection-cleanup.json');assert all(connection[k] for k in ['serverStopped','developerModeOff','forwardAbsent','dhuClosed'])
distance=load(d/'distance-final-after-restart.json');assert distance['meters']==1000 and distance['restarted']
persist=load(old/'distance-persistence.json');assert persist['restarted'] and '300' in persist['persisted']
for name in ['Settings','AlertPreferences']:assert (e/'source-before'/f'{name}.java').read_bytes()==(root/f'app/src/main/java/tw/orstudio/clevermap/{name}.java').read_bytes()
media=load(d/'media-audit.json');assert media and all(m['fullDecode'] for m in media)
assert any(m['file']=='04-phone1000-with-audio.mp4' and m['audio']==['aac'] for m in media)
assert any(m['file']=='06-car-screen-only.mp4' and m['audio']==[] for m in media)
accepted=load(d/'runtime-review.json');assert accepted['phoneCapsule'] and accepted['carCapsule'] and accepted['carOverLimitRing'] and accepted['carNativeRestored']
geometry=load(d/'geometry-review.json');assert geometry['equalDiameter'] and geometry['alignedCenters'] and geometry['rightPaddingPresent']
for version in ['26.44','26.45','26.46']:assert 'PASS 16 native HUD' in read(e/f'contracts-{version}.txt')
assert 'PASS 295 requested roles/members/car contracts' in read(e/'symbols-26.46.txt')

apkname='CleverMap-0.9.1-prototype-debug.apk';copy(apk,out/apkname)
recordings=out/'recordings';recordings.mkdir(exist_ok=True)
captions={
    '04-phone1000-with-audio.mp4':'最終code62手機：顯示範圍1公里，原生下圓不移動；進入範圍後完整膠囊、執法類型與剩餘距離。40km/h公開定位輸入，原生估速可變。',
    '06-car-screen-only.mp4':'最終code62車載DHU：完整膠囊與大字雙行距離。這段保留先前原生導航，原生時速為0；移動與超速正例請看08。純畫面。',
    '07b-car-stop-screen-only.mp4':'最終code62車載：原生停止導航後清除膠囊、恢復原生時速。純畫面。',
    '08-car-fresh-screen-only.mp4':'最終code62車載：結束舊導航後重新開始公開模擬，原生速度70、科技類型與測速60切換及超速紅框。純畫面。'}
for m in media:
    target=recordings if m['file'] in captions else out/'verification/recordings'
    copy(d/m['file'],target/m['file'])
copy(old/'03-distance-setting-with-audio.mp4',out/'verification/recordings/03-code50-distance-setting-with-audio.mp4')
for name in accepted['screenshots']:copy(d/name,recordings/name)
copy(old/'distance-setting-visible.png',recordings/'distance-setting-visible.png')
cards=''.join(f'<section><h2>{html.escape(name)}</h2><p>{html.escape(caption)}</p><video controls preload="metadata" src="{html.escape(name)}"></video></section>' for name,caption in captions.items())
(recordings/'watch.html').write_text('<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>CleverMap 雙圓時速實測</title><style>body{font:17px system-ui;background:#111827;color:#f1f5f9;max-width:1000px;margin:30px auto;padding:0 20px;line-height:1.7}video{max-width:100%;max-height:80vh}section{margin:35px 0}h2{font-size:20px}</style><h1>原位膠囊時速・0.9.1／code62</h1><p>手機及車載沿原生時速圓心，距離、執法上圓、原生下圓完整位於同一膠囊內。下圓保留原生樣式，只有超過上圓有效速限才新增紅框。設定→時速與執法資訊顯示→執法資訊顯示距離：100公尺至5公里，預設1公里。</p><p>以下均為公開路線模擬。手機錄影有實際系統音軌，但原語音開關OFF；車載影片為DHU純畫面，不能證明實車或車機揚聲器。</p>'+cards+'</html>',encoding='utf-8')
report=f'''# CleverMap 0.9.1 原位膠囊時速

最終code62，APK SHA-256 `{digest}`。Nothing A142／Android16／Maps26.46.00.1016872485／Android Auto17.74.18／官方DHU2.0。

- 單一深色膠囊完整包覆大字雙行剩餘距離（上行數值、下行公尺／公里）、上方執法速限／類型與原生目前時速下圓；外框寬度依原生元件尺寸計算，上圓與距離依膠囊寬度縮放。
- 下圓保留Maps原View、文字、字型、單位與顯示條件，不改原版面尺寸與padding。膠囊使用完整視窗根節點內的自有非互動View繪製，避免車載ViewOverlay較窄的render範圍；繪圖層退出時移除，保留手機4dp／車載24dp邊界；僅超出安全範圍時，包含背景與陰影的完整原生時速容器與膠囊一起做最小視覺偏移，退出後還原原生translation。上下圓使用同一直徑及紅框幾何，原生下圓處透明保留。
- 超速紅框比較該表面原生顯示速度與上圓顯示的有效執法速限。等於速限不加框；未知、無速限或僅科技執法類型不臆測速限。前方執法速限與當前道路速限分開。
- 原生設定「執法資訊顯示距離」提供100／150／200／300／400／500／800公尺及1／1.5／2／3／5公里，預設1公里。只顯示所選路線最近、未通過且在範圍內的有效執法點；無點、超出範圍、改道待匹配或失敗時保留原生單圓。與語音距離獨立，不重設已完成的語音階段。

## 驗證

294項JVM測試通過，lint零錯誤／一個既有OldTargetApi警告；44項APK完整性及v2簽章通過。相對0.9.0：79個main檔案原位元組不變，6個Java與2個字串資源檔改動、新增NativeSpeedBadge。原有字串值與全部資料／語音資產保留；未聲稱所有DEX逐方法相等。

本次已核對26.44／26.45／26.46各16項原生速度、單位與HUD前提；26.46另有295項原生／車載角色契約及冷暖快取一致。上述宿主接點來源未再改動。實機runtime為26.46，其他兩版為桌面契約。

code50已錄原生距離選單12選項、300公尺保存與重開讀回；Settings及AlertPreferences來源與最終62位元組相等。最終62另錄手機1公里範圍／膠囊、車載1公里／距離／超速紅框，以及停止導航恢復原生元件。所有本包最終影片完整解碼通過。候選48至61與失敗／早期錄影保留在work，不能當成最終外觀證據。

最終08-car-fresh第50秒：上圓60、原生下圓69，兩個紅框皆54×54像素，水平圓心皆742.5；膠囊左右邊708／775像素，右側保留完整間距。07b原生結束導航後膠囊消失，單圓回到原位。06初次重播保留舊原生導航狀態，不能當作移動超速正例；08已先透過原生選單結束再新開，取得實際70／69及60紅框正例。

## 還原與交付界線

原先記錄的21個開關及28個摘要（含語速、提示音、語音距離）在重新開啟後比對相同，新顯示距離還原預設1公里並再次重開讀回；旋轉0／0、定位原值保留。最後多讀到的兩個開關未在原快照中，本次未操作，不把它們當作原值已比較。定位助手、模擬providers、導航、AA伺服器／開發模式／5277轉發、DHU與錄影均已結束。最終62已安裝且手機讀回APK雜湊一致。

這是手機及DHU公開模擬顯示驗證；實體車機／真實道路／藍牙／揚聲器／完整長時與人工驗收仍未代替。既有導航卡片／其他未完工作保持原狀態。未發布Git。

沿原parent6hx2x9Q3VcrCc6Rr、HUD implementation6hxG7gpqjMVQQmQr／verification6hxG7gp7qVJvg9GJ；新增設定child6j2cFgQ8XJ6p4vrr（clevermap-speedometer-display-settings-v1）。獨立人工6hx2xFQRvW3cHpxr僅使用者勾選。checkpoint work/tracking-navigation-hud.json。
'''
result=dict(version='0.9.1-prototype',versionCode=62,apk=dict(file=apkname,sha256=digest),generatedAt=datetime.now(timezone.utc).isoformat(),sourceAudit=source,apkIntegrity=integrity,originalSettingsRestored=final,connectionCleanup=connection,distanceRestored=distance,settingPersistenceCode50=persist,settingsSourcesEqual50to62=True,runtimeReview=accepted,recordings=media,manualTask='6hx2xFQRvW3cHpxr',manualUserOnly=True,gitPublished=False)
for target in [out/'verification-report.md',root/'docs/verification/prototype-0.9.1.md']:target.write_text(report,encoding='utf-8')
for target in [out/'verification-report.json',root/'docs/verification/prototype-0.9.1.json']:write(target,result)
(out/'README.md').write_text('# CleverMap 0.9.1 膠囊時速原型\n\n安裝本目錄APK；開啟recordings/watch.html查看手機與DHU實測。預設在1公里內顯示，可到Maps內的CleverMap設定調整。下圓原生樣式，依上圓速限超速才加紅框。完整限制見verification-report.md。保留所有舊版交付。\n',encoding='utf-8')
v=out/'verification';v.mkdir(exist_ok=True)
for name in ['build-code62.log','source-audit.json','signature-code62.txt','contracts-26.44.txt','contracts-26.45.txt','contracts-26.46.txt','symbols-26.46.txt']:copy(e/name,v/name)
for name in ['manifest-code62.txt','apk-checks-code62.json']:copy(runtime/name,v/name)
for name in ['resume-original.json','candidate.json','final-after-restart.json','final-state.json','connection-cleanup.json','mock-cleanup.json','distance-final-after-restart.json','media-audit.json','runtime-review.json','geometry-review.json','process-cleanup.json']:copy(d/name,v/name)
for name in ['distance-options.json','distance-persistence.json']:copy(old/name,v/('code50-'+name))
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):copy(p,v/p.name)
copy(root/'app/build/reports/lint-results-debug.xml',v/'lint-results-debug.xml')
files=[]
for folder in ['app/src','docs','tools','gradle/wrapper']:files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts and p.suffix not in ['.apk','.pyc','.class'])
for name in ['AGENTS.md','README.md','build.ps1','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','app/build.gradle']:files.append(root/name)
files=sorted(set(files));archive=out/'CleverMap-0.9.1-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(apk=result['apk'],source=dict(file=archive.name,sha256=sha(archive),files=len(files)),files=[dict(path=p.relative_to(out).as_posix(),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(out.rglob('*')) if p.is_file() and p.name!='manifest.json'])
write(out/'manifest.json',manifest);print(json.dumps(dict(apk=result['apk'],source=manifest['source'],recordings=len(media),manual='OPEN')))

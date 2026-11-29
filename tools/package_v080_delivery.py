"""Package final code36 with separately attributed device evidence; preserve earlier candidates."""
from pathlib import Path
from datetime import datetime,timezone
import hashlib,json,shutil,zipfile,xml.etree.ElementTree as E,html,sys

root=Path(__file__).resolve().parents[1];e=root/'work/navigation-speech-refactor';d=e/'device';out=root/'dist/0.8.0-prototype'
sha=lambda p:hashlib.sha256(Path(p).read_bytes()).hexdigest()
read=lambda p:Path(p).read_text(encoding='utf-8-sig')
load=lambda p:json.loads(read(p))
def write(p,x):p.write_text(json.dumps(x,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
expected='be86249ad584042e3f3f292d5be7b487913cf006714edd53614f24d492029b14'
out.mkdir(exist_ok=True);videos=out/'recordings';videos.mkdir(exist_ok=True)
chosen=[
 ('11-lookahead-slow-mixed','混合播報自然接續，GPS模擬40km/h','code35；與最終code36播報DEX相同，區間停車修正除外'),
 ('13-fixed-stop-section','區間測速：30秒停車後完整通過','最終code36；GPS模擬60km/h，停車計入時間'),
 ('14-final-fast-mixed','最終版混合模式與原生正常／快訊／靜音切換','最終code36；GPS模擬70km/h，不保證每次都有可完成尾段'),
 ('15-status-stop-section','原生路線步驟中的區間計時與均速','最終code36；鮮明的停車計時畫面，人工結束導航')]
cards=[]
for prefix,title,note in chosen:
    name=prefix+'-with-audio.mp4';source=d/name;target=videos/name
    assert 'Recording complete' in read(source.with_suffix('.log')),name
    if not target.exists() or sha(target)!=sha(source):shutil.copy2(source,target)
    cards.append(f'<article><h2>{html.escape(title)}</h2><p>{html.escape(note)}</p><video controls preload="metadata" src="recordings/{name}"></video><p class="status"></p></article>')
page='''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>CleverMap 0.8.0 有聲驗證</title><style>body{max-width:1100px;margin:30px auto;padding:0 20px;background:#141922;color:#edf3fa;font:17px/1.7 system-ui}article{padding:20px;background:#202936;margin:24px 0;border-radius:15px}video{max-width:100%;height:650px;background:#000}a{color:#93c5fd}h1,h2{line-height:1.4}</style><h1>CleverMap 0.8.0 有聲驗證</h1><p>Nothing A142／Android 16／Maps 26.45。全部是公開路線定位模擬，錄製實際裝置輸出聲音（H264＋AAC），沒有麥克風或後加配音；不是實際道路／藍牙／Android Auto人工驗收。</p><p>第一段影片使用code35；其播報相關249個類別／1313個既有方法及資源與最終code36核對一致。其餘三段為最終code36。影片可能包含靜止或測試後的錄影尾段。</p><p>最終手機已還原語音與除錯關閉、提示音第4項、Maps僅播放快訊；區間估算／路徑新開關預設關閉。完整限制與未成功嘗試見 <a href="verification-report.md">驗證報告</a>。</p>'''+''.join(cards)+'''<script>document.querySelectorAll('video').forEach(v=>v.addEventListener('loadedmetadata',()=>v.nextElementSibling.textContent='片長 '+v.duration.toFixed(1)+' 秒；可開啟音量並拖曳播放。'));</script></html>'''
(out/'有聲實測.html').write_text(page,encoding='utf-8')
if '--preview-only' in sys.argv:print(out/'有聲實測.html');sys.exit(0)

tests=[]
for p in sorted((root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')):
    t=E.parse(p).getroot();assert all(int(t.get(k))==0 for k in ['failures','errors','skipped']);tests.append(dict(name=t.get('name'),tests=int(t.get('tests'))))
assert sum(t['tests'] for t in tests)==244
assert 'BUILD SUCCESSFUL' in read(e/'build-code36.log')
checks={'final36-contracts-2644.log':7483,'final36-contracts-2645.log':6994,'modes-2644.log':170,'modes-2645.log':170,'aegis-dex.log':15,'aegis-speed-dex.log':10,'apk-final36.txt':1304}
for name,count in checks.items():assert f'PASS {count} ' in read(e/name),(name,count)
assert 'v2): true' in read(e/'signature-final36.txt')
lint=[dict(id=x.get('id'),severity=x.get('severity')) for x in E.parse(root/'app/build/reports/lint-results-debug.xml').getroot()]
assert lint==[dict(id='OldTargetApi',severity='Warning')]
final=load(d/'final-state.json');assert final['apkSha256']==expected and final['restartReadback'] and final['debugOffSilence']
assert not final['helperPresent'] and not final['navigationActive']
analysis=load(e/'verification.json');runs={r['log'].removesuffix('-module.log'):r for r in analysis['runs']}
media={m['file']:m for m in analysis['media']}
for prefix,_,_ in chosen:
    r=runs[prefix];m=media[prefix+'-with-audio.mp4']
    binding=load(d/(prefix+'-binding.json'))
    if prefix!='11-lookahead-slow-mixed':assert binding['apkSha256']==expected
    assert not any(r[k] for k in ['ownEventOverlap','audiblePrefixOverlap','postpassAlarmStarts','completedStageDuplicates','disabledAlarmStarts']),(prefix,'observed conflict')
    assert m['rms']>0 and {s['codec'] for s in m['streams']}=={'aac','h264'}
    assert sha(d/m['file'])==m['sha256']
assert any(c['tailEnd'] is not None and c['nativeEnd'] is not None for c in runs['11-lookahead-slow-mixed']['merged'])
assert any(p['phase']=='COMPLETE' and p['elapsedMs']==87264 for p in runs['13-fixed-stop-section']['intervalPhases'])
assert not any(p['phase']=='INVALID' for p in runs['13-fixed-stop-section']['intervalPhases'])
assert load(d/'15-status-ui-proof.json')['nativeRouteSteps']
apk=root/'app/build/outputs/apk/debug/app-debug.apk';assert sha(apk)==expected
apkname='CleverMap-0.8.0-prototype-debug.apk';shutil.copy2(apk,out/apkname)

old=root/'dist/0.7.8-prototype/CleverMap-0.7.8-prototype-source.zip';rows=[]
with zipfile.ZipFile(old) as z:
    for p in sorted((root/'app/src/main/java').rglob('*.java')):
        n=p.relative_to(root).as_posix();data=p.read_bytes();rows.append(dict(file=n,lines=len(data.splitlines()),sha256=sha(p),delta='added' if n not in z.namelist() else 'unchanged' if z.read(n)==data else 'changed'))
audit=dict(files=len(rows),changed=sum(r['delta']=='changed' for r in rows),added=sum(r['delta']=='added' for r in rows),rows=rows);write(e/'source-audit.json',audit)
evidence=out/'verification';evidence.mkdir(exist_ok=True)
for name in list(checks)+['build-code36.log','signature-final36.txt','manifest-final36.txt','source-audit.json','delta-voice35-36.log','unchanged-voice-code35-36.txt','verification.json','aegis-interval-audit.json','interval-corridors.tsv','installed-before.json','browser-check.json']:
    shutil.copy2(e/name,out/name)
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):shutil.copy2(p,evidence/p.name)
shutil.copy2(root/'app/build/reports/lint-results-debug.xml',evidence/'lint-results-debug.xml')
for p in d.glob('*.json'):shutil.copy2(p,evidence/p.name)
for p in d.glob('*-module.log'):shutil.copy2(p,evidence/p.name)
for name in ['15-routes-a.png','15-routes-b.png','16-final-switches-restored.png','16-interval-defaults-restored.png']:shutil.copy2(d/name,evidence/name)

result=dict(version='0.8.0-prototype',versionCode=36,apk=dict(file=apkname,sha256=expected),unitTests=244,tests=tests,lint=lint,checks=checks,
    audit=audit,device=dict(model='Nothing A142',android=16,maps='26.45.00.1011720968',simulation=True,restored=final),
    sourceCorridors=dict(accepted=108,forward=108,reverseRejected=108,notRoadTests=True),voice35to36Dex=dict(classes=249,existingMethods=1313),
    recordings=[dict(title=title,note=note,binding=load(d/(prefix+'-binding.json')),**media[prefix+'-with-audio.mp4']) for prefix,title,note in chosen],
    otherRawAttempts='All raw01–16 retained in work/navigation-speech-refactor/device, including failed/negative/pre-final attempts; no candidate overwritten.',
    limits=['Native Maps progress/speed estimates; not independent GPS sensor freshness','GPS8sec pause invalidated on return jump, not immediate3sec GPS loss proof','No new started-then-interrupted-and-recovered natural positive in these runs; finite recovery covered by existing device evidence and regression tests','108 source roads are offline data checks, not108 road tests','Some tails yield to important guidance or insufficient time','Periodic interval mean speech not added','HUD/real-road/BT/Auto/human audibility acceptance not established'],
    tasks=dict(parent='6hx2x9Q3VcrCc6Rr',manual='6hx2xFQRvW3cHpxr',interval='6hx54WJ9gpPWJQ3J',verification='6j2Cc2xC45fQrRpr'),generatedAt=datetime.now(timezone.utc).isoformat())
text=f'''# CleverMap 0.8.0 驗證與交付

2026-11-14。最終code36，APK SHA256 `{expected}`。API102／v2簽章，已安裝Nothing A142（Android16、Maps26.45.00.1011720968）。0.1–0.7.8及code30候選包不覆寫。

## 行為與驗證

- 混合／單一為兩個獨立原生開關，四種組合保存重開通過。雙開：正常導航混合、僅播放快訊單一、靜音停用；語音總開關仍保留原值。
- 完整導航前段接精簡警報，重要轉向保留優先；未播領用可交接，開始後中斷有限補播，完成回呼才消耗階段。只預先準備最多8秒，不提前觸發獨立警報。code35自然40km/h模擬錄到NETWORK導航5.618秒→科技提醒2.092秒→同一原生工作完成。code35→36播報相關249類別／1313既有方法與資源相同，最終版另有70km/h影片。
- 測速照相、科技執法、區間測速各有100m短音及五選一；第三段未完成不阻擋短音。11科技5／測速6、13區間9、14測速7次完整短音；高速時可能為重要導航與時間不足讓位，不能保證所有類別每一趟均有短音。
- 原生路線須完整覆蓋實際來源j道路才啟動區間估算。108組來源正向匹配／反向拒絕為離線資料測試。完整通過、從中間進入PARTIAL不造均速、跳點失效、只管理自有道路均留證。
- 最終13模擬60km/h含30秒停車，TRACKING→COMPLETE，完整87.264秒／估算39.0km/h；15原生路線步驟同一剩餘774m時00:31→01:33，均速17→6km/h，證明停車持續計時。計時／路徑新開關預設關閉，不新增週期均速語音。
- LSPosed除錯可開關，記錄候選／分組、準備／領用／取消／完成、原生提示種類、區間狀態／失效／道路handle數；不記帳號、座標或原生導航全文。最終關閉後停止詳細紀錄並重開讀回。

## 本機與有聲證據

244項JVM通過，lint0錯誤／1項既有OldTargetApi警告；Maps26.44／26.45原始APK獨立DEX契約7483／6994項、模式各170項；神盾15新＋10既有DEX檢查；APK1304項。全部{audit['files']}個mainJava入口與責任已檢視，相對0.7.8修改{audit['changed']}個、新增{audit['added']}個；逐檔清單隨包。

打開交付目錄「有聲實測.html」可看四段影片。H264＋AAC均完整解碼且實際有非零聲音，使用裝置REMOTE_SUBMIX輸出，無麥克風／合成配音。第一段為code35且播報DEX等同最終36；另外三段為code36。事件檢查未見自身聲音／完整觀察到的導航前段重疊、完成階段重複、靜音啟動或通過後接近播報；這是事件證據，不取代人的聽感驗收。

原始01／02鎖定失敗、05／09／10未完成合併、12停車誤失效等全部保留。03基線語音關閉音軌為零是預期，不列功能成功。08停止GPS更新8秒時Maps仍自行推算，回復後跳點失效；新鮮度依宿主原生進度／速度，不宣稱GPS一斷就3秒失效。這輪沒有新自然「已開始後中斷再補播」正例，不把未播尾段交接冒充它；既有回歸與歷史實機證據分開保留。

## 還原與界線

手機已還原語音OFF、除錯OFF、通過提醒ON、原測速短音ON／提示4、Maps僅播放快訊、旋轉0/0、位置服務ON。新混合／單一均ON，科技／區間短音沿用提示4；區間估算／路徑OFF。重新開啟讀回、移除模擬助手與測試provider、停止導航，最終APK雜湊核對一致。`verification/final-state.json`保存證據。

本次是公開定位模擬，沒有道路／BT／Auto／人的可聽辨驗收，也不宣稱全部108條道路、原未完HUD、所有重規劃長時間情境通過。人工任務與原父任務保持未完成，只由使用者驗收。神盾研究唯讀已保存APK／來源資料，未讀帳號歷史或啟動神盾；未聲稱取得供應商正式授權或修復providerHTTP。

研究：docs/research/aegis-enforcement-intervals-20261114.md；設計：docs/navigation-speech-refactor.md；全碼檢視：docs/navigation-speech-code-audit.md；全部中文播報句型：docs/voice-content-0.8.0.md。JSON列出媒體雜湊／適用版本／限制。
'''
for p in [out/'verification-report.md',root/'docs/verification/prototype-0.8.0.md']:p.write_text(text,encoding='utf-8')
for p in [out/'verification-report.json',root/'docs/verification/prototype-0.8.0.json']:write(p,result)
files=[]
for folder in ['app/src','docs','tools','gradle/wrapper']:
    files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts and p.suffix not in ['.apk','.pyc','.class'])
for n in ['AGENTS.md','README.md','build.ps1','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','app/build.gradle']:
    p=root/n
    if p.exists():files.append(p)
files=sorted(set(files));archive=out/'CleverMap-0.8.0-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(apk=result['apk'],source=dict(file=archive.name,sha256=sha(archive),files=len(files)),files=[dict(path=p.relative_to(out).as_posix(),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(out.rglob('*')) if p.is_file() and p.name!='manifest.json'])
write(out/'manifest.json',manifest)
print(json.dumps(dict(apk=result['apk'],source=manifest['source'],status='ENGINEERING_AND_RECORDED_SIMULATION_COMPLETE_MANUAL_OPEN'),ensure_ascii=False))

"""Package the narrow technology-announcement repair with before/after evidence."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import json,hashlib,zipfile,shutil,sys,xml.etree.ElementTree as E
root=Path(__file__).resolve().parents[1];e=root/'work/technology-repeat';d=e/'device';out=root/'dist/0.7.8-prototype'
read=lambda p:Path(p).read_text(encoding='utf-8-sig')
sha=lambda p:hashlib.sha256(Path(p).read_bytes()).hexdigest()
def preview(media):
    out.mkdir(exist_ok=True);videos=out/'recordings';videos.mkdir(exist_ok=True);parts=[]
    for name,title in [('03-single','單一模式：同路口同階段只提醒一次'),('04-mixed','混合模式：保留導航與分階段提醒')]:
        n=name+'-with-audio.mp4';shutil.copy2(d/n,videos/n);assert sha(videos/n)==media[n]['sha256']
        parts.append(f'<section><h2>{title}</h2><video controls preload="metadata" playsinline src="recordings/{n}"></video><p>{media[n]["duration"]:.2f}秒・最終交付APK・手機實際聲音</p></section>')
    page='<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>CleverMap 科技執法去重有聲測試</title><style>body{font:17px system-ui;margin:24px auto;padding:0 20px;max-width:1000px;background:#10151d;color:#e6ecf5}video{width:100%;max-height:75vh;background:#000}section{padding:20px 0;border-bottom:1px solid #394355}p{line-height:1.7}</style><h1>CleverMap 0.7.8 有聲測試</h1><p>同路口三筆相同警報共用每個設定階段的播報進度；後續階段仍保留。公開路線GPS模擬70公里，並非真實道路驗收。前段有原生設定與導航準備，約第50秒後可聽科技執法提醒。影片保留手機實際聲音，請使用播放器調整音量。</p>'+''.join(parts)+'</html>'
    (out/'觀看有聲測試.html').write_text(page,encoding='utf-8')
digest=sha(e/'production-final.apk');assert digest=='988e57943dce36b19d709e5cdffdcd8556860c447ef6a2a98d2ea6e8239baddf'
assert sha(root/'app/build/outputs/apk/debug/app-debug.apk')==digest
assert 'BUILD SUCCESSFUL' in read(e/'build.log')
assert 'Verified using v2 scheme (APK Signature Scheme v2): true' in read(e/'signature.txt')
assert 'PASS 2403 ' in read(e/'apk-checks.txt')
tests=[]
for p in sorted((root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')):
    t=E.parse(p).getroot();assert all(int(t.get(k))==0 for k in ['failures','errors','skipped']);tests.append(dict(name=t.get('name'),tests=int(t.get('tests'))))
assert sum(t['tests'] for t in tests)==207
lint=[dict(id=x.get('id'),severity=x.get('severity')) for x in E.parse(root/'app/build/reports/lint-results-debug.xml').getroot()]
assert lint==[dict(id='OldTargetApi',severity='Warning')]
v=json.loads(read(e/'verification.json'));runs={r['log']:r for r in v['runs']};media={m['file']:m for m in v['media']}
single=runs['03-single-module.log'];mixed=runs['04-mixed-module.log']
if '--preview-only' in sys.argv:preview(media);sys.exit(0)
first=lambda r:[t for t in r['technologyStarts'] if t['stage']==0 and t['outcome']=='FINISHED_AUDIO']
for r in [single,mixed]:
    assert any(g==dict(raw=3,announcements=1) for g in r['technologyGroups'])
    assert len(first(r))==1 and not r['technologyAfterCompletedStage']
    assert not r['ownEventOverlap'] and not r['audiblePrefixOverlap'] and not r['disabledAlarmStarts'] and not r['postpassAlarmStarts']
    assert r['completedTones']>0
    assert any(t['kind']=='SPEED' and t.get('outcome')=='FINISHED_AUDIO' for t in r['tickets'])
assert set(x['sound'] for x in single['modeTransitions'])>={'UNMUTED','MINIMAL','MUTED'}
assert all(not x['active'] for x in single['modeTransitions'] if x['sound'] in ['UNMUTED','MUTED'])
assert not single['merged']
combined=[m for m in mixed['merged'] if m['prefixSource']=='NETWORK' and m['tailOutcome']=='FINISHED_AUDIO']
assert any(m['prefixSource']=='NETWORK' and m['prefixEnd'] is not None and m['nativeEnd'] is not None for m in mixed['merged'])
for m in combined:assert m['prefixEnd']<=m['tailStart']<m['tailEnd']<=m['nativeEnd']
names=['03-single','04-mixed']
for name in names:
    assert json.loads(read(d/(name+'-binding.json')))['apkSha256']==digest
    assert json.loads(read(d/(name+'-cleanup.json')))['helperRemoved']
    assert media[name+'-with-audio.mp4']['rms']>0 and media[name+'-with-audio.mp4']['decodedSamples']>1000000
raw=json.loads(read(e/'baseline-points.json'));grouped=json.loads(read(e/'grouped-points.json'));assert len(raw)==3 and len(grouped)==1
delta=json.loads(read(e/'source-delta.json'));assert delta['changed']==['app/src/main/java/tw/orstudio/clevermap/AlertEngine.java']
assert delta['added']==['app/src/main/java/tw/orstudio/clevermap/AlertSites.java']
final=json.loads(read(d/'final-state.json'));original=json.loads(read(d/'original.json'))
assert final['apkSha256']==digest and not final['debug'] and not final['settings']['使用 Maps 語音提醒（原型）']
assert all(final[k]==original[k] for k in ['settings','tone','rotation','userRotation','location','mode','nativeSound','debug'])
assert final['helperRemoved'] and final['navigationStopped'] and final['voiceRestartPersisted'] and final['debugRestartPersisted'] and final['debugOffStopsDetailedLogs']
assert 'Recording complete' in read(d/'05-restored-with-audio.log')
browser=json.loads(read(e/'browser-preview.json'));assert len(browser['items'])==2 and all(x['error'] is None and x['ready']>=2 and x['time']==60 for x in browser['items'])
record=dict(version='0.7.8-prototype',versionCode=29,timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),apkSha256=digest,
    tests=tests,testTotal=207,lint=lint,apkChecks=2403,sourceDelta=delta,originalPoints=raw,groupedPoints=grouped,
    finalDevice=final,media=v['media'],runs=v['runs'],baseline=v['baseline'],browser=browser,
    simulatedGpsKph=70,displaySpeedLocked=False,realRoadAcceptance=False,bluetoothTested=False,androidAutoTested=False,
    parent='6hx2x9Q3VcrCc6Rr',manual='6hx2xFQRvW3cHpxr',fixTask='6j2CM8Rj3jcMGr6J',verificationTask='6j2CM8XghJg8JwVr')
report=root/'docs/verification/prototype-0.7.8.json';report.write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
completed=lambda r:sum(t.get('outcome')=='FINISHED_AUDIO' for t in r['tickets'])
mixedEvidence=(f'本輪另有{len(combined)}筆完整NETWORK導航前段接警報的同工作案例。' if combined else '本輪保留完整NETWORK導航前段，後段因原生優先／準備狀況略過，警報在空檔完成；沒有自然錄到同工作合併後段完整完成，未冒稱該分支有本輪正例。合併播放相關來源與0.7.7位元相同，其前輪完整合併證據保持原樣。')
table='\n'.join(f'|{label}|3|{len(first(r))}|{len(r["technologyStarts"])}|{r["completedTones"]}|' for label,r in [('單一模式',single),('混合模式',mixed)])
text=f'''# CleverMap 0.7.8 科技執法重複播報修正

{record['timeAsiaTaipei']}。versionCode29，APK SHA256 `{digest}`。

[APK](../../dist/0.7.8-prototype/CleverMap-0.7.8-prototype-debug.apk) · [來源碼](../../dist/0.7.8-prototype/CleverMap-0.7.8-prototype-source.zip) · [新版有聲錄影](../../dist/0.7.8-prototype/觀看有聲測試.html) · [規則與原因](../technology-alert-grouping.md)。

## 問題與修正

使用者指出0.7.7兩段影片科技執法連續反覆警報。核對發現，同一中華北路與文賢路口有三筆不同來源ID、相同內容候選，沿線相距約30公尺，原本各自消耗階段。因此舊單一模式於8.7秒、混合模式於6.7秒內分別完成三次第一階段提醒，並非單一票不停重試。先前驗證漏了這種不同來源候選的相同內容重複，本次補上。

只在播報候選層分組：科技執法須有相同非空地址、完整描述、速限及位置類型，與代表的實際座標距離、沿線距離都不超過50公尺，才共用一份階段進度。原始資料、地圖上的三筆紀錄與路線匹配均保留，不把三筆資料冒稱成一台設備。不同地點、內容、限速、類別、超距離與再次繞行均不合併；測速照相與區間測速不參與分組。每筆與保留代表比較，不沿著省略成員連鎖擴張。每份不可變命中列表只計算一次。

同組每個設定階段只播一次；後續階段及真正中斷補播保留。沒有用全域冷卻把附近不同警報一併靜音。LSPosed詳細除錯新增原候選與播報候選數量，不記地址／座標。混合與單一模式、原生導航優先、音訊前後段及100公尺提示音來源不變。

## 最終APK有聲實機比對

同一Nothing A142／Android16／Maps26.45、公開路線與真實目錄，GPS模擬70km/h，畫面速度會浮動。兩段最終APK錄影均為連續H264畫面及REMOTE_SUBMIX實際輸出AAC，沒有麥克風、後製補音、加速或拼接。每段皆核對已安裝APK雜湊。

|模式|舊版第一階段完整提醒|新版第一階段完整提醒|新版全部科技執法播放嘗試（含後續階段）|完整100公尺提示音|
|---|---:|---:|---:|---:|
{table}

兩輪實際LSPosed均記錄`technologyCandidates=3 technologyAnnouncements=1`；沒有同階段完整完成後再次啟動。單一模式仍實測UNMUTED／MUTED停用、MINIMAL啟用。{mixedEvidence}被導航占用或取消的嘗試保留在原紀錄，沒有計入完整完成。後續設定階段仍可能說出科技執法提醒，不能把它們與舊版幾秒內三筆資料各播一次混為一談。混合本輪科技第三段有開始後被導航取消再補播的案例，這是保留原需求的有效補救，不是已完整完成仍重複播報。

本輪單一／混合模式分別完成{completed(single)}／{completed(mixed)}次全部警報／音效。事件紀錄未觀察到自有警報互疊、與實際有聲導航前段重疊、停用狀態開始或過點啟動接近警報。混合警報本來就在原生GUIDANCE生命週期內，檢查以實際導航前段結束為界。所有正常結束錄影的音訊與影像均完整解碼；兩段導航有實際非零聲音能量。這些是本輪模擬與事件證據，不是人工逐字聽感或實際道路保證。

## 本機檢查、還原與限制

207項JVM測試通過，新增七項含真實三候選重現／修正、完成去重、後續階段、中斷補播及不合併的邊界。Lint零錯誤、一項既有OldTargetApi警告；最終APK2403項檢查、v2簽章有效。相較0.7.7主程式只修改AlertEngine並新增AlertSites，另外72個main檔案位元相同，含原生音訊橋接、語意資產與全部資料；沒有重跑或冒稱新的跨Maps契約驗證。來源差異及原始路線生產程式重播見JSON。

本輪重新讀取的原設定是語音總開關OFF（與上一輪ON不同）；01前置腳本因原來預期ON而停止，尚未安裝或變更設定，原始快照與未正常結束的片段保留，不列入成功有聲案例。02錄下暫時啟用後的正式安裝，03／04驗證完成後05錄下還原：語音OFF、通過ON、100公尺提示ON、提示4、混合模式、原生MINIMAL、除錯OFF、rotation0/0及locationtrue，重開確認語音及除錯值保存。模擬工具移除、提供者清理、導航停止、擷取正常結束，手機留最終APK。

離線觀看頁兩段均以瀏覽器讀取音畫資訊、跳到60秒成功，沒有播放錯誤。0.7.7及更早交付與原影片保持原樣。真實道路、藍牙、Android Auto與既有其他範圍仍待[使用者人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)；原父任務保持開啟。
'''
report.with_suffix('.md').write_text(text,encoding='utf-8')
preview(media)
shutil.copy2(e/'production-final.apk',out/'CleverMap-0.7.8-prototype-debug.apk')
for name in ['signature.txt','apk-checks.txt','source-delta.json','baseline-points.json','grouped-points.json','verification.json','browser-preview.json']:shutil.copy2(e/name,out/name)
for name in ['03-single-module.log','04-mixed-module.log','03-single-timeline.json','04-mixed-timeline.json','original.json','final-state.json','settings-results.json']:shutil.copy2(d/name,out/name)
shutil.copy2(report,out/'verification-report.json');shutil.copy2(report.with_suffix('.md'),out/'verification-report.md')
files=[root/n for n in ['AGENTS.md','README.md','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for folder in ['app/src','gradle','tools','docs']:files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files=sorted(set(files));archive=out/'CleverMap-0.7.8-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(apkSha256=digest,sourceSha256=sha(archive),sourceFiles=len(files),videos=[media[n+'-with-audio.mp4'] for n in names],reportSha256=sha(report))
(out/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(manifest,ensure_ascii=False),flush=True)

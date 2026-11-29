"""Bind final production APK, recorded phone evidence and source without touching old deliveries."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import json,hashlib,shutil,zipfile,re,xml.etree.ElementTree as E,html
root=Path(__file__).resolve().parents[1];e=root/'work/alert-recovery';d=e/'device';out=root/'dist/0.7.6-prototype'
read=lambda p:Path(p).read_text(encoding='utf-8-sig')
sha=lambda p:hashlib.sha256(Path(p).read_bytes()).hexdigest()
apk=e/'production-final.apk';digest=sha(apk)
assert digest=='82d1a522068100ef14459c65bd84f68fc73a013365889984b3a561f4be0954a8'
assert sha(root/'app/build/outputs/apk/debug/app-debug.apk')==digest
assert 'BUILD SUCCESSFUL' in read(root/'work/alert-recovery-build-final.log')
assert 'Verified using v2 scheme (APK Signature Scheme v2): true' in read(e/'signature-final.txt')
tests=[]
for f in sorted((root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')):
    t=E.parse(f).getroot();assert all(int(t.get(k))==0 for k in ['failures','errors','skipped']);tests.append(dict(name=t.get('name'),tests=int(t.get('tests'))))
assert sum(t['tests'] for t in tests)==184
lint=[dict(id=x.get('id'),severity=x.get('severity')) for x in E.parse(root/'app/build/reports/lint-results-debug.xml').getroot()]
assert lint==[dict(id='OldTargetApi',severity='Warning')]
assert 'PASS 2295 repair APK assertions' in read(e/'apk-checks-final.txt')
assert all('PASS 6 ' in read(e/f'native-voice-{v}.txt') for v in ['26.44','26.45'])
verification=json.loads(read(e/'verification.json'));final=json.loads(read(d/'final-state.json'));original=json.loads(read(d/'original.json'))
assert final['apkSha256']==digest and not final['debug'] and final['helperRemoved'] and final['navigationStopped']
assert all(final[k]==original[k] for k in ['settings','tone','rotation','userRotation','location'])
assert json.loads(read(d/'05-production-final-binding.json'))['apkSha256']==digest
settings=json.loads(read(d/'settings-results.json'));assert settings['defaultOff'] and settings['restartPersisted'] and settings['offStopsDetailedLogs']
runs={r['log']:r for r in verification['runs']};natural=runs['03-production-module.log'];controlled=runs['04-controlled-module.log'];last=runs['05-production-final-module.log']
assert natural['interruptedStartedThenRecovered'] and natural['tonesWithoutThirdCompletion']
assert controlled['interruptedStartedThenRecovered'] and controlled['tonesWithoutThirdCompletion'] and len(controlled['controlled'])==2
assert any(t['mode']=='RECOVERY' and t.get('outcome')=='FINISHED_AUDIO' for t in last['tickets']) and last['tonesWithoutThirdCompletion']
probe=e/'collision-probe/app/src'
probeDelta=[p.relative_to(root/'app/src').as_posix() for p in (root/'app/src').rglob('*') if p.is_file() and p.read_bytes()!=(probe/p.relative_to(root/'app/src')).read_bytes()]
assert sorted(p for p in probeDelta if p.startswith('main/'))==['main/java/tw/orstudio/clevermap/AlertEngine.java','main/java/tw/orstudio/clevermap/ModuleEntry.java']
assert [p for p in probeDelta if p.startswith('test/')]==['test/java/tw/orstudio/clevermap/AlertRecoveryTest.java']
for run in runs.values():assert not run['ownEventOverlap'] and not run['nativeGuidanceEventOverlap'] and not run['postpassAlarmStarts']
media={m['file']:m for m in verification['media']}
videoNames=['03-production-navigation-with-audio.mp4','04-controlled-navigation-with-audio.mp4','05-production-final-navigation-with-audio.mp4']
for n in videoNames:assert media[n]['rms']>0 and media[n]['decodedSamples']>1000000 and media[n]['videoFrames']>100
record=dict(version='0.7.6-prototype',versionCode=26,timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),apkSha256=digest,
    tests=tests,testTotal=184,lint=lint,repairApkAssertions=2295,nativeVoiceChecks={'26.44':6,'26.45':6},device='Nothing A142 / Android16 / Maps26.45.00.1011720968',
    debugSettings=settings,finalDevice=final,media=verification['media'],runs=verification['runs'],
    initialCandidateSha256=sha(e/'production-initial.apk'),controlledProbeSha256=json.loads(read(d/'04-controlled-binding.json'))['apkSha256'],
    probeSourceChanges=probeDelta,simulatedGpsKph=70,displaySpeedLocked=False,realRoadAcceptance=False,bluetoothTested=False,androidAutoTested=False,providerUpdateFixed=False,
    parent='6hx2x9Q3VcrCc6Rr',manual='6hx2xFQRvW3cHpxr')
report=root/'docs/verification/prototype-0.7.6.json';report.write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
rows='\n'.join(f"|{label}|{sum(t['mode']=='RECOVERY' and t.get('outcome')=='FINISHED_AUDIO' for t in r['tickets'])}|{len(r['interruptedStartedThenRecovered'])}|{r['completedTones']}|{len(r['tonesWithoutThirdCompletion'])}|" for label,r in [('初版自然模擬',natural),('隔離受控中斷',controlled),('最終正式APK',last)])
reportText=f'''# CleverMap 0.7.6 播報中斷修正

{record['timeAsiaTaipei']}。versionCode26，APK SHA256 `{digest}`。

[APK](../../dist/0.7.6-prototype/CleverMap-0.7.6-prototype-debug.apk) · [來源碼](../../dist/0.7.6-prototype/CleverMap-0.7.6-prototype-source.zip) · [觀看有聲測試](../../dist/0.7.6-prototype/觀看有聲測試.html) · [設計](../alert-recovery-design.md)。

## 修正

警報開始播放不再視為完整完成；中斷後依目前距離與原生超速狀態重建短提醒，不補報舊距離。每個點位通過／階段最多三次失敗，下一階段可繼續。最後100公尺短音效不再依賴第三段完成，保留原生串行佇列、五音選擇、450ms停止控制與通過後鎖定。原生導航仍優先，沒有清空或延後GUIDANCE；導航持續占用至通過時，仍可能沒有可用播放窗口，不補播已過期點位。

Maps的「測速照相 → 語音提醒」新增「播報除錯模式」，預設OFF。使用API102的LSPosed logger直接記錄播放、取消、候播、截止、補播及原生分類／生命週期；附時間、點位通過關聯碼、階段、剩餘距離及速度年齡。相同等待原因最多每兩秒記錄，不寫入帳戶、座標、道路或原生文句。原生偏好開關的預設、保存及關閉停止詳細輸出已實測；設定頁操作錄影本身沒有聲訊，未冒稱這些片段有警報聲。

## 實機與有聲錄影

Nothing A142／Android16／Maps26.45.00.1011720968。公開路線、真實資料點位，GPS模擬70km/h；Maps估算速度會浮動，沒有宣稱畫面鎖定70。所有導航影片是單次連續手機畫面與REMOTE_SUBMIX輸出、H264＋AAC，不使用麥克風、補音、拼接或加速。

|測試|完整補播|其中已開始後中斷、同點同階段補播完成|完整提示音|第三段未完成仍播放的提示音|
|---|---:|---:|---:|---:|
{rows}

初版自然模擬APK為`{record['initialCandidateSha256']}`，保留為第一輪證據。最終APK另修正自訂第三段50公尺時的100–50公尺提示音空窗，重新建置及實機驗證；最終手機安裝與本次交付雜湊一致。隔離診斷版本僅在目前公開路線生成過的原生提示中，分別於測速第一／第三階段開始後一秒受控重播，證明取消與補救；這是受控重現，不當成自然道路事件，且診斷入口未包含於交付APK。

最終正式APK本輪有完整RECOVERY補播，但沒有自然遇到「已STARTED後被取消再補播完成」；該特定案例由前一輪自然紀錄及只加入重播觸發的隔離測試驗證，沒有冒稱最終APK自然發生過。隔離版所有主程式來源除兩個重播觀測檔案外均與最終版一致，AlertPolicy政策來源完全相同；隔離版測試來源另少了最後新增的自訂50公尺回歸案例，正式版184項測試包含該案例。

三輪事件均未發現自有警報互相重疊、與已完整觀察的原生GUIDANCE事件重疊，或通過後啟動接近警報。這是回呼／佇列證據，不等同人耳辨識每個字，也不是所有三段完整覆蓋保證。受控第一個近距離警報也遇到導航占用到通過的情境，保留實際略過結果，沒有強制蓋掉導航。

導航影片均完整解碼音訊與影像；非僅檢查AAC軌存在。各片長、SHA256、解碼樣本、RMS與逐票事件見本報告JSON。基準及設定頁的原始錄影、截圖、原生設定XML與LSPosed紀錄保留於`work/alert-recovery/device`；沒有將安靜的設定操作當成有聲警報驗證。

## 本機檢查與還原

184項JVM測試通過，包含11項補播、重試上限、新階段取代、近距離起步、關閉類別、第三段失敗仍提示、提示間隙、改道／通過、即時內容及自訂距離回歸。Lint零錯誤、一項既有OldTargetApi警告。最終APK2,295項封裝／DEX／資料保留檢查；使用當前正式解析程式對26.44與26.45兩份APK各通過6項原生語音來源／回呼／音長檢查。v2簽章有效，API102、Maps-only作用域、原始資料資產保持，不新增權限、外部頁面或額外音檔。

已還原原有voiceON、passedON、chimeON、提示4、rotation0/0及locationtrue，除錯關閉。還原檢查06／07的快速捲動漏讀、08的局部裁切讀取失敗均保留；最後09以完整可見控制項逐段核對通過，未把前述失敗列作通過。最終正式APK留在手機，隔離probe已替換，模擬工具移除、提供者清理及導航停止，錄影程序正常結束。所有0.7.5及更早交付保留。

已知神盾HTTP更新在本手機仍可能被宿主CleartextURLFilter拒絕並保留既有目錄；本次沒有修改更新傳輸，亦不宣稱目錄已在線上刷新。實際道路、人耳／藍牙、Android Auto及既有HUD／區間等獨立範圍仍未驗收。原[人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)與父任務保持開啟。
'''
report.with_suffix('.md').write_text(reportText,encoding='utf-8')
out.mkdir(exist_ok=True);videos=out/'recordings';videos.mkdir(exist_ok=True)
shutil.copy2(apk,out/'CleverMap-0.7.6-prototype-debug.apk')
titles=['第一輪正式版・自然導航','受控中斷重現・隔離診斷版','最終交付版・自然導航']
parts=[]
for title,n in zip(titles,videoNames):
    shutil.copy2(d/n,videos/n);assert sha(videos/n)==media[n]['sha256']
    parts.append(f'<section><h2>{title}</h2><video controls preload="metadata" playsinline src="recordings/{n}"></video><p>{media[n]["duration"]:.2f}秒・手機實際輸出聲音</p></section>')
page='<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>CleverMap 播報補播測試</title><style>body{font:17px system-ui;margin:24px auto;padding:0 20px;max-width:1000px;background:#10151d;color:#e6ecf5}video{width:100%;max-height:75vh;background:#000}section{padding:20px 0;border-bottom:1px solid #394355}p{line-height:1.7}a{color:#a8d2ff}</style><h1>CleverMap 0.7.6 有聲測試</h1><p>公開路線模擬，GPS時速70公里。影片保留手機的實際聲音與連續畫面；請使用播放控制調整音量。受控影片額外重播了當次導航指示，請依影片標籤區分。</p>'+''.join(parts)+'</html>'
(out/'觀看有聲測試.html').write_text(page,encoding='utf-8')
for name in ['signature-final.txt','apk-checks-final.txt','native-voice-26.44.txt','native-voice-26.45.txt','verification.json']:shutil.copy2(e/name,out/name)
for name in ['03-production-module.log','04-controlled-module.log','05-production-final-module.log','settings-module.log','settings-results.json','original.json','final-state.json']:shutil.copy2(d/name,out/name)
shutil.copy2(report,out/'verification-report.json');shutil.copy2(report.with_suffix('.md'),out/'verification-report.md')
files=[root/n for n in ['AGENTS.md','README.md','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for folder in ['app/src','gradle','tools','docs']:
    files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files=sorted(set(files));archive=out/'CleverMap-0.7.6-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for f in files:z.write(f,f.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist())==len(files)
    for f in files:assert z.read(f.relative_to(root).as_posix())==f.read_bytes()
(out/'SHA256SUMS.txt').write_text(''.join(sha(p)+'  '+p.relative_to(out).as_posix()+'\n' for p in sorted(out.rglob('*')) if p.is_file() and p.name!='SHA256SUMS.txt'),encoding='utf-8')
summary=dict(apkSha256=digest,sourceSha256=sha(archive),sourceFilesVerified=len(files),delivery=str(out),tests=184,media=[dict(file=n,sha256=media[n]['sha256'],duration=media[n]['duration']) for n in videoNames])
(e/'delivery.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n',encoding='utf-8');print(json.dumps(summary,ensure_ascii=False),flush=True)

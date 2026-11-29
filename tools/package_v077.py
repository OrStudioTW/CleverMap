"""Bind the two final recorded modes, source and signed APK; preserve older releases."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import json,hashlib,shutil,zipfile,xml.etree.ElementTree as E
root=Path(__file__).resolve().parents[1];e=root/'work/speech-modes';d=e/'device';out=root/'dist/0.7.7-prototype'
read=lambda p:Path(p).read_text(encoding='utf-8-sig')
sha=lambda p:hashlib.sha256(Path(p).read_bytes()).hexdigest()
digest=sha(e/'production-final.apk')
assert digest=='dc6133b16494326910ace6cd3d3f76a22897b0e87c7bd9d2ca3c9e53ef9d2f4a'
assert sha(root/'app/build/outputs/apk/debug/app-debug.apk')==digest
assert 'BUILD SUCCESSFUL' in read(e/'build-silent-guidance.log')
assert 'Verified using v2 scheme (APK Signature Scheme v2): true' in read(e/'signature-final.txt')
assert 'PASS 2392 ' in read(e/'apk-checks-final.txt')
assert 'PASS 10 ' in read(e/'aegis-dex-checks.txt')
for v in ['26.44','26.45']:
    assert 'PASS 144 ' in read(e/f'modes-effective-{v}.txt')
    assert 'PASS 6 ' in read(e/f'native-voice-{v}.txt')
tests=[]
for p in sorted((root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')):
    t=E.parse(p).getroot();assert all(int(t.get(k))==0 for k in ['failures','errors','skipped']);tests.append(dict(name=t.get('name'),tests=int(t.get('tests'))))
assert sum(t['tests'] for t in tests)==200
lint=[dict(id=x.get('id'),severity=x.get('severity')) for x in E.parse(root/'app/build/reports/lint-results-debug.xml').getroot()]
assert lint==[dict(id='OldTargetApi',severity='Warning')]
verification=json.loads(read(e/'verification.json'));runs={r['log']:r for r in verification['runs']};media={m['file']:m for m in verification['media']}
single=runs['05-single-final-module.log'];mixed=runs['06-mixed-final-module.log']
for run in [single,mixed]:
    assert not run['disabledAlarmStarts'] and not run['audiblePrefixOverlap'] and not run['ownEventOverlap'] and not run['postpassAlarmStarts']
assert not single['merged'] and single['completedTones']>0
assert set(m['sound'] for m in single['modeTransitions'])>={'MINIMAL','UNMUTED','MUTED'}
assert all(not m['active'] for m in single['modeTransitions'] if m['sound'] in ['UNMUTED','MUTED'])
assert any(m['active'] for m in single['modeTransitions'] if m['sound']=='MINIMAL')
combined=[m for m in mixed['merged'] if m['prefixSource']=='NETWORK' and m['tailOutcome']=='FINISHED_AUDIO']
assert combined
for m in combined:assert m['prefixStart']<m['prefixEnd']<=m['tailStart']<m['tailEnd']<=m['nativeEnd']
assert all(m['prefixSource']!='NON_AUDIO' for m in mixed['merged'])
assert any(t.get('outcome')=='FINISHED_AUDIO' and not any(m['reminder']==t['id'] for m in mixed['merged']) for t in mixed['tickets'])
assert mixed['completedTones']>0
assert mixed['tonesWithoutThirdCompletion']
names=['05-single-final','06-mixed-final']
for name in names:
    assert json.loads(read(d/(name+'-binding.json')))['apkSha256']==digest
    assert json.loads(read(d/(name+'-cleanup.json')))['helperRemoved']
    m=media[name+'-with-audio.mp4'];assert m['rms']>0 and m['decodedSamples']>1000000 and m['videoFrames']>100
final=json.loads(read(d/'final-state.json'));original=json.loads(read(d/'original.json'))
browser=json.loads(read(e/'browser-preview.json'));assert len(browser['items'])==2
assert all(v['error'] is None and v['time']==60 and v['ready']>=2 and v['audioTracks']>0 for v in browser['items'])
assert 'Recording complete' in read(d/'07-restored-settings-with-audio.log')
assert final['apkSha256']==digest and not final['debug'] and final['mode']=='MIXED' and final['nativeSound']=='MINIMAL'
assert final['debugOffStopsDetailedLogs'] and final['debugOffRestartPersisted'] and final['helperRemoved'] and final['navigationStopped']
assert all(final[k]==original[k] for k in ['settings','tone','rotation','userRotation','location','nativeSound'])
settings=json.loads(read(d/'settings-results.json'));assert settings['singleRestartPersisted'] and settings['mixedSaved']
record=dict(version='0.7.7-prototype',versionCode=28,timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),apkSha256=digest,
    tests=tests,testTotal=200,lint=lint,apkChecks=2392,nativeModeChecks={'26.44':144,'26.45':144},nativeVoiceChecks={'26.44':6,'26.45':6},aegisDexChecks=10,
    device='Nothing A142 / Android16 / Maps26.45.00.1011720968',finalDevice=final,settings=settings,media=verification['media'],runs=verification['runs'],
    finalMixedCompleted=combined,browserPreview=browser,simulatedGpsKph=70,displaySpeedLocked=False,realRoadAcceptance=False,bluetoothTested=False,androidAutoTested=False,
    parent='6hx2x9Q3VcrCc6Rr',manual='6hx2xFQRvW3cHpxr')
report=root/'docs/verification/prototype-0.7.7.json';report.write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
completed=lambda r:sum(t.get('outcome')=='FINISHED_AUDIO' for t in r['tickets'])
text=f'''# CleverMap 0.7.7 雙模式播報

{record['timeAsiaTaipei']}。versionCode28，APK SHA256 `{digest}`。

[APK](../../dist/0.7.7-prototype/CleverMap-0.7.7-prototype-debug.apk) · [來源碼](../../dist/0.7.7-prototype/CleverMap-0.7.7-prototype-source.zip) · [有聲測試](../../dist/0.7.7-prototype/觀看有聲測試.html) · [神盾與Maps來源研究](../research/speech-modes-aegis-20261114.md)。

## 使用方式

Maps → 測速照相 → 語音提醒 → 播報模式。新增原生單選「混合模式」與「單一模式」，預設混合；總語音提醒開關仍沿用原預設OFF與使用者保存值。

|模式|Maps正常播報|Maps僅播放快訊|Maps靜音／未知|
|---|---|---|---|
|混合模式|完整導航接精簡警報，同一次原生播報；空檔獨立提醒|獨立警報|停用模組警報|
|單一模式|停用模組警報|獨立警報|停用模組警報|

模式判斷讀取宿主抑制方法實際使用的有效狀態，聲音狀態變更即重新檢查自己的播報；不自行切換Maps選項。在僅播放快訊時，不再替已關閉的路線語音預留轉彎空窗，原生無聲導航工作亦不主動取消正在播的警報；其他原生語音維持優先。

混合模式由同一原生GUIDANCE工作依序播放原有完整導航音訊與警報後段，未改寫路名／指示，不使用第二個TTS或競爭播放佇列。警報背景透過原生PREFETCH與快取準備；來不及準備、點位失效或有新導航優先時，保留完整導航並略過警報後段，未完成警報仍由既有政策尋找空檔補播。過點不追播，無聲NON_AUDIO工作不能冒充合併導航案例。沿用0.7.6的中斷補播、第三段未完成仍可播放100公尺提示音、五音選擇與短音控制。

「播報除錯模式」預設關閉。開啟後LSPosed記錄模式與原生聲音狀態、啟停原因、準備、合併、導航前段／警報後段、播放／取消／完成與補播；不記錄原始導航文句、座標、帳戶或歷史。仍有一般錯誤與基本生命週期紀錄，不將它們誤認成詳細除錯持續開啟。

## 神盾研究與採用範圍

已唯讀核對目前神盾3.8.9/code245四份APK與保存來源相同，離線反編譯速度、方向、投影、偵測範圍與通過條件，另用DEX指令核對10項。採用剩餘時間不足六秒時縮短警報內容的時機判斷，保留Maps原生速度、既有路線匹配、三段設定與通過鎖定。沒有照搬自由行車角度／車速校正或將神盾程式碼、音檔包入產品。來源與各分支限制見研究文件。

## 最終APK實機有聲證據

Nothing A142／Android16／Maps26.45。公開路線GPS模擬70km/h，Maps顯示速度會浮動；不是實際道路測試。兩輪均綁定上列交付APK雜湊，連續畫面＋REMOTE_SUBMIX實際輸出、H264＋AAC，無麥克風、補音、拼接或加速。

|最終輪次|完整警報／音效|完整100公尺提示音|模式與合併|
|---|---:|---:|---|
|05 單一模式|{completed(single)}|{single['completedTones']}|僅MINIMAL啟用；UNMUTED／MUTED停用，動態切回可繼續|
|06 混合模式|{completed(mixed)}|{mixed['completedTones']}|{len(combined)}筆實際NETWORK導航前段後接警報完成，另有獨立空檔提醒|

最終混合案例為科技執法提醒，沒有冒稱錄到所有類別合併。原始導航約{(combined[0]['prefixEnd']-combined[0]['prefixStart'])/1000:.3f}秒完整完成後，才開始約{(combined[0]['tailEnd']-combined[0]['tailStart'])/1000:.3f}秒警報；最後由同一GUIDANCE工作完成。回呼時間及每票事件見JSON。未準備或優先取消的案例亦保留，不宣稱每次都可合併。

混合模式有{len(mixed['tonesWithoutThirdCompletion'])}次完整提示音發生在該點第三段尚未完整完成時，確認延續100公尺提示不依賴第三段完成的修正。兩輪未觀察到自有警報互疊、警報與實際有聲導航前段重疊、停用狀態開始警報或過點啟動接近警報。合併警報原本就包含在GUIDANCE工作的生命週期內，檢查以實際導航前段結束時間為界，不錯把預期包含關係算成混音重疊。完整解碼影像與聲音並計算實際樣本能量，非僅檢查AAC軌存在；數據／SHA256見JSON，非人工逐字聽感驗收。

前輪01原生選單保存、02在MINIMAL下的空檔提醒、03初版正常模式合併、04修正前單一模式及失敗／略過均原樣保留於work/speech-modes/device，分別有候選APK綁定。03的NON_AUDIO案例不列入有聲導航合併正例；最終版已排除。04曾替無聲轉彎預留空窗，修正後另錄05；未以舊候選影片代替最終版。導航畫面更新頻繁造成的舊UI階層快取已排除，後續使用唯一暫存路徑並檢查dump成功；有效畫面與聲音事件分別保存。

## 本機檢查與還原

200項JVM測試通過；Lint零錯誤、一項既有OldTargetApi警告。最終APK2392項檢查，Maps26.44／26.45各144項模式契約與6項語音契約，神盾10項來源指令檢查。v2簽章有效；API102與Maps-only作用域、原有資料資產均保留，只有宿主語意資產為新增契約重產。未增加權限、外部頁面或複製音檔。

已還原原本語音ON、通過ON、100公尺音效ON、提示4、rotation0/0、locationtrue與原生僅播放快訊MINIMAL；新增模式留在預設混合。除錯已關閉並重開確認，詳細輸出停止；最終APK留在手機，模擬工具移除、提供者清除、導航停止、錄影正常結束。設定還原操作亦有07錄影保留。離線觀看頁兩片均以瀏覽器開啟、讀取音畫資訊並跳至60秒成功，無播放錯誤。所有0.7.6及更早交付保留。實際道路、藍牙／Android Auto、人工聽感與既有HUD／區間範圍仍未驗收；父任務與使用者專用人工驗收保持開啟。
'''
report.with_suffix('.md').write_text(text,encoding='utf-8')
out.mkdir(exist_ok=True);videos=out/'recordings';videos.mkdir(exist_ok=True)
shutil.copy2(e/'production-final.apk',out/'CleverMap-0.7.7-prototype-debug.apk')
parts=[]
for name,title in [('05-single-final','單一模式：三種聲音狀態切換'),('06-mixed-final','混合模式：完整導航接警報，空檔仍提醒')]:
    n=name+'-with-audio.mp4';shutil.copy2(d/n,videos/n);assert sha(videos/n)==media[n]['sha256']
    parts.append(f'<section><h2>{title}</h2><video controls preload="metadata" playsinline src="recordings/{n}"></video><p>{media[n]["duration"]:.2f}秒・最終交付APK・手機實際輸出聲音</p></section>')
page='<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>CleverMap 雙模式有聲測試</title><style>body{font:17px system-ui;margin:24px auto;padding:0 20px;max-width:1000px;background:#10151d;color:#e6ecf5}video{width:100%;max-height:75vh;background:#000}section{padding:20px 0;border-bottom:1px solid #394355}p{line-height:1.7}</style><h1>CleverMap 0.7.7 雙模式有聲測試</h1><p>公開路線模擬，GPS時速70公里，顯示速度會浮動。保留連續手機畫面與實際聲音，請以播放器控制音量。前段包含原生設定與導航準備；混合模式約第50至65秒可聽導航接警報。此為手機模擬，非真實道路或車機驗收。</p>'+''.join(parts)+'</html>'
(out/'觀看有聲測試.html').write_text(page,encoding='utf-8')
for n in ['signature-final.txt','apk-checks-final.txt','native-voice-26.44.txt','native-voice-26.45.txt','modes-effective-26.44.txt','modes-effective-26.45.txt','aegis-dex-checks.txt','browser-preview.json','verification.json']:shutil.copy2(e/n,out/n)
for n in ['05-single-final-module.log','06-mixed-final-module.log','05-single-final-timeline.json','06-mixed-final-timeline.json','settings-results.json','original.json','final-state.json','07-restored-settings-module.log']:shutil.copy2(d/n,out/n)
shutil.copy2(report,out/'verification-report.json');shutil.copy2(report.with_suffix('.md'),out/'verification-report.md')
shutil.copy2(root/'docs/research/speech-modes-aegis-20261114.md',out/'speech-modes-aegis-research.md')
files=[root/n for n in ['AGENTS.md','README.md','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for folder in ['app/src','gradle','tools','docs']:files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files=sorted(set(files));archive=out/'CleverMap-0.7.7-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist())==len(files)
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(apkSha256=digest,sourceSha256=sha(archive),sourceFiles=len(files),videos=[media[n+'-with-audio.mp4'] for n in names],reportSha256=sha(report))
(out/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(manifest,ensure_ascii=False),flush=True)

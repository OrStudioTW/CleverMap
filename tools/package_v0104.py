"""Deliver independent feature diagnostics with exact source and bounded phone evidence."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import json,hashlib,zipfile,shutil,re,html,ast
ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/feature-debug-20261117';D=BASE/'device';OUT=ROOT/'dist/0.10.4-prototype'
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def copy(src,dst):
    dst.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(src,dst);assert src.read_bytes()==dst.read_bytes()
def main():
    audit=load(BASE/'apk-checks-code77.json');runtime=load(BASE/'runtime-review.json');final=load(D/'09-final-state.json');prefs=load(D/'preference-review.json');media=load(D/'media-audit.json')
    apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk';assert sha(apk)==audit['apkSha256']==final['metadata']['moduleApkSha256']
    assert audit['jvm']==dict(tests=390,failures=0,errors=0,skipped=0) and audit['passed']==190
    assert all(final[k] for k in ['helperAbsent','navigationStopped','recordersStopped','temporaryUiRemoved','preferencesRestored','new19DebugOff']) and final['powerRestored']=='0'
    assert prefs['unchangedOriginalControls']==27 and prefs['unchangedOriginalSummaries']==43 and prefs['allEqualExceptIntentionalCopy'] and not prefs['legacyVoiceRetained']
    assert runtime['nativeIndependentControls']==20 and runtime['all20RestartPersistence'] and load(D/'09-off-silence.json')['newProcessDetailedEvents']==0
    assert len(media['videos'])==8 and all(v['fullDecode'] for v in media['videos'])
    tree=ast.parse((BASE/'wire_diagnostics.py').read_text(encoding='utf-8'));features=next(ast.literal_eval(n.value) for n in tree.body if isinstance(n,ast.Assign) and any(isinstance(t,ast.Name) and t.id=='features' for t in n.targets))
    stamp=datetime.now(timezone(timedelta(hours=8))).isoformat();OUT.mkdir(exist_ok=True)
    rows='\n'.join('| '+zh+' | `'+('alert_debug' if f=='VOICE' else 'debug_'+f.lower())+'` | '+str(runtime['combinedFeatureCounts'][f])+' |' for f,zh,en in features)
    guide='''# 功能除錯使用方式

在 Google Maps 的「執法警報」設定開啟「除錯資訊」，分別啟用要測試的功能。共20組獨立開關；新增加的19組預設關閉，原「播報除錯模式」沿用舊alert_debug值，只搬位置。

除錯開關只控制詳細日誌，功能本身仍由原設定控制。動態定位已標示為實驗性，維持原本功能開關值；實際定位升頻與接近提醒改善仍待移動路測。

測試前開啟相關除錯項目；若需觀察啟動／相容性解析，開啟後重新啟動Maps。重現問題後使用LSPosed既有日誌匯出功能，保留發生時間、手機或車機情境、Maps版本與重現方式。測試完成後可個別關閉詳細日誌。

每筆詳細事件含feature、模組版本／code、session、seq及uptimeMs，可對齊同一次啟動。位置、道路與區間日誌不再依賴語音開關；語音、短提示音及語速也各自控制。高頻事件每功能每秒最多64筆，下一筆會註記suppressed省略筆數。關閉時有一筆control=DISABLED結束標記，此後不再記錄該功能事件；基本錯誤及原本少量啟動訊息仍可出現。

日誌不保存GPS絕對座標、路線折線、帳戶、供應商客戶識別或Token，不記錄原生導航文句或錄音；事件可包含公開執法點ID、距離／速度、定位時間／accuracy／mock狀態、來源筆數及原生UI的固定原因代碼。失敗詳情只記錄例外類型與本模組程式位置，不附例外訊息內容。
'''
    (ROOT/'docs/feature-debug-0.10.4.md').write_text(guide,encoding='utf-8');(OUT/'usage.md').write_text(guide,encoding='utf-8')
    report=f'''# 0.10.4 實驗性定位與獨立功能除錯

{stamp}。0.10.4-prototype／code77，已安裝Nothing A142／Android16／Maps26.46.00.1016872485。
APK SHA-256 `{audit['apkSha256']}`。

## 完成內容

「接近執法點時提高定位更新」加上「實驗性」標示與尚待路測說明，原adaptive_location值與取樣策略保持。既有「播報除錯模式」移到原生「除錯資訊」分類，保留alert_debug鍵值與原生完整控制、編輯器及主題。共20組獨立詳細日誌開關，19個新增項預設OFF；原Voice狀態保留。

各功能使用型別化feature gate，經API102 XposedModule.log寫入LSPosed；沒有只寫Android Logcat或另設輸出檔代替LSPosed。每筆有版本／code、session、seq、單調時間，按功能限流及省略計數。除錯開關提交後只更新日誌及當下快照，不呼叫功能設定刷新，避免為診斷而重算路線、重設GPS或取消播報。基本錯誤仍保留。原本混在Voice中的定位、道路區域、區間及範圍輸出已拆開；提示音／原生試聽與語速各自獨立。

| 功能 | 保存鍵 | 綜合公開模擬中的事件數 |
| --- | --- | --- |
{rows}

每組都另有原生UI單獨ON→OFF及LSPosed只出現該feature的實測證據；綜合事件數也包含啟動／設定快照，不能拿來宣稱每個功能都已跑完整操作。車機、完整區間進出／計時、點位手勢及所有供應商即時網路更新未在這次逐一觸發；本版加入其事件來源與快照，原核心行為的既有證據不冒稱新驗收。

## 驗證

- 390項JVM全過、0失敗／0跳過，包含12項新增獨立鍵值、關閉惰性、互不啟用、最後DISABLED、各自限流／省略數、版本化序列、日誌例外隔離、錯誤訊息不含秘密及方向觀察者不改結果測試。190項APK／來源／資產檢查，lint0錯誤／1項既有OldTargetApi；v2有效、相同簽章。新DebugFeature與DiagnosticLog在正式APK，測試／mock／GPSbench及舊Xposed介面不在正式DEX。
- 主程式相對76為19檔修改、2新類別、102檔位元相同。圖稿／顏色／資料資產、RoadAreas、AlertPolicy／AlertMessage／SpeechTiming、GPS Policy／Session／Fixes、原生anchor、NativeSpeechRate等核心維持原位元。RouteMatcher／EnforcementData新增可選方向事件觀察者；關閉時無事件物件，觀察失敗不改比對結果，原幾何與門檻不變。未重跑或冒稱本版新增60張像素驗證。
- 20個原生獨立開關逐一ON/OFF，均只收到自己的feature詳細事件，含原語音鍵保留。19新預設OFF、Voice位於除錯分類、定位實驗性標示有實際UI讀回。20個開關全ON後強制重啟Maps，全部保存；最後全OFF再重啟，新的Maps程序詳細事件為0。少量基本啟動／錯誤訊息不算詳細日誌。
- 只開LOCATION：70kmh公開定位模擬，500／250毫秒要求、品質、fix／送達間隔及釋放皆可追蹤，feature集合僅LOCATION；VOICE／CHIMES／SPEECH_RATE均0。這是模擬定位及日誌隔離證據，非GNSS4Hz或提醒改善證據。
- 只開CHIMES：原生提示音試聽3→4，STARTED與縮短／封頂事件實際進LSPosed，feature集合僅CHIMES；原音效4恢復，無Voice／Rate詳細事件。
- 全部ON：40kmh公開模擬，實際播報完成、提示音、語速applied、路線／方向、道路排除、標記樣式、膠囊、區間狀態及定位事件進LSPosed。旁側快車道點A30300005200仍為DIFFERENT_ROAD；沒有為除錯改寫原車道判斷、座標、語音優先或原生速度圈位置。原生X結束導航後清理。

## 失敗紀錄及還原

03捲動邊界漏讀HUD，先前19組有效隔離證據保留；04只補HUD使20組完整，之後保存操作遇到半露出列只有標題、無checkbox的讀取問題。05沿原狀態續作保存及還原，沒有重建任務或重跑19個有效項目。這些是測試讀取工具問題，不算產品開關失敗；原03／04／05影片、控制台與每組實際事件保留。前兩次候選建置與77初始安裝metadata亦保留；最終e45d...版本移除舊語音日誌中的0.8.2文字，以下正式UI／執行證據皆在最終APK。

09重啟後27個原控制值逐項相同；43份原保存摘要相同，另外1份定位說明依要求改為實驗性文字，原功能值仍ON。19新除錯OFF、原語音除錯OFF；voiceON、rate2x、range1km及原提示音／距離保留。原nightyes／rotation0,0／locationtrue、喚醒0均還原。助手／mock GPS與network／NavigationService／錄影程序／自有UI暫存清理，最終設備APK SHA與交付相同。沒有帳戶／私有歷史讀取、實際上路／Android Auto／藍牙／人耳驗收或Git發布。舊0.10.3及靜止真GPS交付保持原件。

09還原工具曾把可被壓縮無障礙樹省略的唯讀「功能詳細日誌」說明列當作必填摘要，導致比較中止；實際關閉、重啟、兩份掃描及finally清理已完成。以原始重啟資料排除此非設定列後，27個值與43份原摘要完整相等，並唯讀重驗設備清理與新程序日誌靜默；沒有重做已通過的操作或改寫原始影片。restore-console／restore-recovery保留此工具失敗與恢復。

8支原始實際輸出H264/AAC影片完整解碼，含基準、03／04局部、05保存、定位獨立、提示音獨立、綜合公開模擬、09還原；無麥克風或合成圖層。來源ZIP、日誌、截圖、數據、建置／簽章與檔案manifest一併交付。使用說明見usage.md。

原父6hx2x9Q3VcrCc6Rr，實作6j365778Wr25v73J、驗證6j365772gwqrRmxr；原獨立[人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)保持user-only OPEN，父的其他原HUD範圍仍OPEN。checkpoint work/tracking-feature-debug.json。
'''
    for path in [ROOT/'docs/verification/prototype-0.10.4.md',OUT/'verification-report.md']:path.write_text(report,encoding='utf-8')
    copy(apk,OUT/'CleverMap-0.10.4-prototype-debug.apk')
    for name in ['apk-checks-code77.json','apksigner-code77.txt','source-audit.json','runtime-review.json','build-code77-delivery.log','controls-console.log','controls-resume-console.log','controls-persistence-console.log','restore-console.log','restore-recovery.log']:copy(BASE/name,OUT/'verification'/name)
    for p in sorted(D.glob('*.json')):copy(p,OUT/'evidence'/p.name)
    for p in sorted(D.glob('*events.log')):copy(p,OUT/'logs'/p.name)
    for p in sorted(D.glob('*.png')):copy(p,OUT/'screenshots'/p.name)
    style='body{font:17px system-ui;line-height:1.8;color:#18303d;background:#eef2f5;max-width:1400px;margin:30px auto;padding:0 22px}section,aside{background:white;padding:22px;margin:24px 0;border-radius:12px}nav{display:flex;gap:18px;flex-wrap:wrap}a{color:#065f9e}video{max-width:100%;max-height:82vh}table{border-collapse:collapse;width:100%}th,td{padding:9px;border:1px solid #b8c7d0}.photos{display:flex;gap:18px;flex-wrap:wrap}.photos figure{margin:0;flex:1 1 300px;min-width:0}.photos img{max-width:100%;max-height:700px}'
    def page(title,body):return '<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>'+title+'</title><style>'+style+'</style><h1>'+title+'</h1>'+body+'</html>'
    labels={'01-original-settings-with-audio.mp4':'原設定基準','03-native-debug-controls-with-audio.mp4':'19組隔離有效；HUD位於捲動邊界未測','04-native-debug-controls-with-audio.mp4':'補測HUD完成20組；保存讀取遇半露出列','05-native-debug-controls-with-audio.mp4':'原狀態續接：20組重啟保存與全OFF','06-gps-only-with-audio.mp4':'只開定位除錯：公開模擬70kmh','07-chime-only-with-audio.mp4':'只開提示音除錯：原生試聽並恢復音效','08-all-features-with-audio.mp4':'全部除錯：公開模擬40kmh','09-restored-settings-with-audio.mp4':'最終原設定與新除錯OFF重啟核對'}
    clips=[]
    for v in media['videos']:
        p=D/v['file'];assert sha(p)==v['sha256'];copy(p,OUT/'recordings'/p.name)
        clips.append('<section><h2>'+html.escape(labels[p.name])+'</h2><p>'+f'{v["durationSeconds"]:.1f}秒 · H264/AAC原始實際輸出</p><video controls preload="metadata" src="'+p.name+'"></video></section>')
    (OUT/'recordings/watch.html').write_text(page('獨立功能除錯實機錄影','<a href="../preview.html">返回交付內容</a><p>03／04讀取工具局部／中止紀錄保留；05原項續接完成。公開定位模擬不代替實際道路或GPS效能驗收。</p>'+''.join(clips)),encoding='utf-8')
    body='<p>0.10.4-prototype／code77 · 已安裝Nothing A142</p><nav><a href="CleverMap-0.10.4-prototype-debug.apk">APK</a><a href="CleverMap-0.10.4-prototype-source.zip">原始碼</a><a href="usage.md">使用與匯出說明</a><a href="recordings/watch.html">八段原始錄影</a><a href="verification-report.md">完整驗證報告</a><a href="verification/runtime-review.json">詳細日誌樣本與測試數據</a></nav><aside>動態定位已標示「實驗性」，維持原本功能開關值。原生「除錯資訊」新增20組獨立詳細日誌開關，含移到此處的「播報除錯模式」。每組獨立記錄至LSPosed，附功能、版本、工作階段、序號與時間。</aside><section><h2>獨立記錄、保留原設定</h2><p>20組原生開關逐項隔離與重啟保存通過。定位日誌可在語音日誌關閉時獨立記錄；提示音試聽也只產生CHIMES日誌。基本錯誤仍保留，高頻事件記錄省略數。</p><p>相容性、設定、神盾／官方來源、類型篩選、路線／方向／道路區域、標記／樣式、路線／點位詳情、膠囊、語音／提示音／語速、區間估算／範圍、實驗性定位、Android Auto皆有獨立項目。</p></section><section><h2>已驗證與保留範圍</h2><p>390項本機測試、190項APK／來源核對通過。保留原語音鍵值；新增19項預設關閉。原27個控制值已還原，新增除錯OFF、原喚醒0及測試環境已清理。</p><p>實際GPS升頻及接近提醒改善仍待移動路測。本版驗證日誌機制與手機公開模擬事件；沒有把車機、所有區間進出或來源網路更新的快照當成完整功能驗收。</p></section>'
    body+='<section><h2>原生設定實際畫面</h2><p>取自09錄影0.2秒與03錄影90秒的原始畫格，未加合成圖層。右圖是逐項隔離測試中的狀態；最終已恢復除錯OFF。</p><div class="photos"><figure><img src="screenshots/09-frame-experimental.png"><figcaption>實驗性定位標示，原功能值保留</figcaption></figure><figure><img src="screenshots/03-frame-debug-category.png"><figcaption>原生分類中的獨立除錯開關</figcaption></figure></div></section>'
    (OUT/'preview.html').write_text(page('實驗性定位與20組獨立功能除錯',body),encoding='utf-8')
    with zipfile.ZipFile(ROOT/'dist/0.10.3-prototype/CleverMap-0.10.3-prototype-source.zip') as z:names=set(z.namelist())
    names.update(p.relative_to(ROOT).as_posix() for p in (ROOT/'app/src').rglob('*') if p.is_file());names.update(p.relative_to(ROOT).as_posix() for p in BASE.glob('*.py') if p.is_file())
    names.update(['tools/package_v0104.py','tools/verify_feature_debug.py','docs/feature-debug-0.10.4.md','docs/verification/prototype-0.10.4.md'])
    files=[ROOT/n for n in sorted(names) if (ROOT/n).is_file()];archive=OUT/'CleverMap-0.10.4-prototype-source.zip'
    with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
        for p in files:z.write(p,p.relative_to(ROOT).as_posix())
    with zipfile.ZipFile(archive) as z:
        for p in files:assert z.read(p.relative_to(ROOT).as_posix())==p.read_bytes()
        assert not any(n.endswith(('.apk','.pbf')) for n in z.namelist())
    summary=dict(version='0.10.4-prototype',code=77,generatedAt=stamp,apkSha256=sha(apk),sourceSha256=sha(archive),sourceFileByteChecks=len(files),jvmTests=390,artifactChecks=190,debugScopes=20,newDebugDefaultsOff=19,legacyVoiceKeyRetained=True,voiceInDebugCategory=True,experimentalLocation=True,nativeIndependentControls=20,nativePersistence=20,actualOutputVideos=8,originalControlsRestored=27,unchangedOriginalSummaries=43,intentionalExperimentalCopyChange=1,mainChanged=19,mainAdded=2,mainUnchanged=102,preferencesRestored=True,physicalGpsBenefitProven=False,manualAccepted=False,manualId='6hx2xFQRvW3cHpxr')
    for p in [OUT/'verification-report.json',ROOT/'docs/verification/prototype-0.10.4.json']:p.write_text(json.dumps(summary,indent=2)+'\n',encoding='utf-8')
    links=0
    for p in OUT.rglob('*.html'):
        for n in re.findall(r'(?:src|href)="([^"]+)"',p.read_text(encoding='utf-8')):assert (p.parent/n).is_file(),n;links+=1
    manifest={p.relative_to(OUT).as_posix():sha(p) for p in OUT.rglob('*') if p.is_file() and p.name!='manifest.json'};(OUT/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
    result=dict(**summary,manifestFiles=len(manifest),localHtmlLinks=links,allHashesVerified=True);(BASE/'delivery-audit.json').write_text(json.dumps(result,indent=2)+'\n',encoding='utf-8');print(json.dumps(result,indent=2))
if __name__=='__main__':main()

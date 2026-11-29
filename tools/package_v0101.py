"""Package source-backed road-area filtering and bounded real-device evidence."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import json,hashlib,shutil,zipfile,gzip,re,html
ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/road-context-crossmatch-20261117';D=BASE/'device';OUT=ROOT/'dist/0.10.1-prototype'
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def copy(src,dst):
    dst.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(src,dst);assert src.read_bytes()==dst.read_bytes()
def main():
    audit=load(BASE/'apk-checks-code73.json');final=load(D/'12-final-state.json');prefs=load(D/'preference-review.json');media=load(D/'media-audit.json')
    static=load(D/'05-device-road-results.json');moving=load(D/'06-moving-result.json');lifecycle=load(D/'08-lifecycle-result.json')
    apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
    assert audit['code']==73 and audit['jvmTests']==345 and len(audit['checks'])==209
    assert sha(apk)==audit['apkSha256']==final['metadata']['moduleApkSha256']
    assert all(final[k] for k in ['helperAbsent','navigationStopped','recordersStopped','uiTemporaryRemoved','researchRemoved','debugOff','preferencesRestored'])
    assert final['powerRestored']=='0' and all(p['allEqual'] for p in prefs['phases'])
    assert len(static['routes'])==6 and all(r['filterObserved'] and r['navigationServicePresent'] for r in static['routes'])
    assert moving['excludedNeverQueued'] and moving['retainedVoiceObserved'] and not moving['excludedVoiceEvents']
    assert lifecycle['base']['sameMapsProcess'] and lifecycle['upper']['nativeStopped'] and lifecycle['base']['nativeStopped'] and lifecycle['preview']['navigationStopped']
    assert len(media['videos'])==11 and all(v['fullDecode'] for v in media['videos'])
    OUT.mkdir(exist_ok=True)
    finished=[l for l in moving['retainedVoiceEvents'] if ' FINISHED_AUDIO ' in l]
    counts={mode:sum(' mode='+mode+' ' in l for l in finished) for mode in ['APPROACH','CHIME','PASSED']}
    assert counts=={'APPROACH':3,'CHIME':6,'PASSED':1},counts
    stamp=datetime.now(timezone(timedelta(hours=8))).isoformat()
    report=f'''# 0.10.1 道路層級與分離快慢車道比對

{stamp}，0.10.1-prototype／code73。APK SHA-256 `{audit['apkSha256']}`。

## 已完成

本版把神盾的道路分類及相機接近折線j，與獨立OpenStreetMap道路及Google Maps選定路線交叉核對。在證據明確時，實際排除另一行駛區域的測速點；統一候選供地圖、路線明細、膠囊與語音使用。保留前版六種細分類與科技執法向量圖。

來源末端及Maps候選附近各取連續100公尺／6個樣本，必須在5公尺內唯一對應路段並符合方向；不同道路所有樣本距原道路超過10公尺，且具有一致的橋梁對平面、或神盾快慢相反分類的兩條路段，才排除。這些是本版實作門檻，並非所有道路的測繪誤差保證。相機ID／座標／公告速限／來源資料不改；原生下圓位置、語音排程與圖稿不改。

來源研究確認神盾6309筆type1/2/3資料都帶j接近折線，程式確有道路接近／方向及模式篩選，並非只有AVG區間有道路路徑。j可能跨匝道，故只綁定末端實際路段，不把整條j當成同一道路類型。Google車道箭頭只代表轉向建議，先前FLYOVER未供應的負面觀察仍保留；沒有將其猜為快慢車道。NLSC／LinkID／TDX／Map8亦已研究，本版採用可公開取得的OSM離線路網。詳見[來源研究](road-context-crossmatch-sources-20261117.md)。

## Nothing A142 實機結果

Android16／Maps26.46.00.1016872485，最終正式73實裝且讀回SHA相同。公開座標與測試助手模擬，沒有讀取帳號、私人路線或歷史。錄影為手機實際輸出H264／AAC，沒有麥克風或合成覆蓋。內部代稱heping-east-main不代表道路名稱，該快慢測試實際為辛亥路二段。

| 測試 | 實際結果 |
| --- | --- |
| 六組固定公開路線05 | 每組均取得正式程式決策；慢車道路線排除A30300005200快車道點、保留A30300005300慢車道點；建國平面路線排除A30300007100高架點；高架路線保留該點；另一高架路線排除A30300006700與U71025114123兩個橋下點；無點路線維持0；多層高架無法證實時保留UNKNOWN。 |
| 40km/h行進06 | 同一PID15401，慢車道點三段APPROACH播放完成、6次短音與通過提醒完成；排除的快車道點0個提醒佇列／播放事件。92筆是慢車道點的除錯生命週期事件，並非92次播報。畫面顯示50／慢車道與原生39km/h。 |
| 同程序切換08 | PID19334，高架generation2保留70／295m；按原生X停止後改走平面，generation4該高架點改為DIFFERENT_ROAD，畫面上圈／距離清為—，再次原生停止。原生此次切換提供raw130／排除2／未知128的路線幾何，不能當成固定短程raw1的重跑；完整固定短程正例在05。 |
| 非導航預覽08 | 同PID，預覽generation4短程raw1→0；另指定公開起終點，generation6 raw3→2，快車道排除、慢車道保留，沒有NavigationService。 |
| 原生署名11／最終還原12 | 更新狀態頁可見OSM／ODbL；原26個控制與43份保存設定摘要兩次完全相同（原44份基準摘要中的1份即時區間狀態另列，不作保存設定），包含重啟後核對。除錯OFF、voiceON／rate2x、1km、原夜間／旋轉0,0／定位開啟。暫時充電不休眠15還原原值0；助手、GPS/network mock、導航、錄影及自有UI暫存全清理。 |

本輪11支錄影均完整解碼。01為原設定、02為指定公開路線幾何研究、05／06／08為有效功能驗證、11為署名與第一次設定掃描，12為重啟核對及最後清理；09為署名列名讀取錯誤後中止，10為署名說明在視窗下方未完整讀到，原紀錄皆保留。09工具曾查找錯誤的署名列名；04漏接LSPosedFramework通道，07因動態畫面無法取得新UI XML而中止，均保留且不當作相應場景通過。驗證工具改為明確接收框架通道及依當前截圖操作原生X，沒有為此更動正式程式。初次stayon預期7但Android16實際寫15、初次測試編譯與簽章工具環境失敗皆留原紀錄；最後有效證據如上。

## 驗證、資料與交付

345項JVM測試全部通過、0失敗／0跳過，含14項保守比對／取消／資料失配測試與5項實際路線測試；209項APK／來源／簽章檢查。lint0錯誤／1項既有OldTargetApi；v2有效、與71相同簽章。main相對71為5檔修改、3新增、106檔位元相同，build.gradle升版。正式APK不含路線匯出器或測試助手，沒有新增路線對外查詢。

Geofabrik台灣公開快照PBF SHA256 `58e6d9dc4e80bc465dc9e13a36fd6396cb2bb0439e94a56930fd185e337e5fe0`，2026-11-17 00:04:40GMT。抽取408個已知道路分類來源點周邊完整OSMways，共25,098ways／165,525vertices，gzip1,568,428bytes。獨立資料只含OSM ID／tag／geometry，沒有神盾記錄或Maps路線；提供可重用JSON與provenance及ODbL署名。可核對來源綁定217個，這是內建資料桌面結果，不能宣稱408個分類點全部可排除。手機最新神盾快取觀察cursor6667／mapped6323，與內建來源快照計數分列。

## 限制與人工驗收

這是選定路線的行駛區域判斷，尚未證明車輛此刻占用哪條實體車道。路線／來源缺失、OSM涵蓋不足、新點、接近重疊、同路段分類衝突、短於100公尺、多層橋對橋等一律保留未知候選。OSM layer不是絕對樓層，高速公路也不憑highway類別直接猜。沒有全台每個測速點、真實上路、藍牙、車機或人工聽感通過的宣稱。原生地圖labeler仍可能避讓標籤；點位詳情新比對狀態已編譯驗證，本輪未逐一點擊所有詳情頁。

舊0.10.0及先前道路研究交付保持原件。原父6hx2x9Q3VcrCc6Rr、研究6j2xF4966M4Cjqvr、實作6j2x6r6V4gJJxVRr、實機6j2xF48VPQgFMfhJ、自動驗證6j2x6rCrp8wxw7HJ；checkpoint work/tracking-road-context-crossmatch.json。獨立[人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)僅由使用者本人勾選，父與其他原範圍保持OPEN。沒有Git發布。
'''
    report=report.replace('[來源研究](road-context-crossmatch-sources-20261117.md)','[來源研究](../research/road-context-crossmatch-sources-20261117.md)')
    (ROOT/'docs/verification/prototype-0.10.1.md').write_text(report,encoding='utf-8')
    (OUT/'verification-report.md').write_text(report.replace('../research/road-context-crossmatch-sources-20261117.md','road-context-crossmatch-sources-20261117.md'),encoding='utf-8')
    copy(apk,OUT/'CleverMap-0.10.1-prototype-debug.apk')
    article=(ROOT/'docs/research/road-context-crossmatch-sources-20261117.md').read_text(encoding='utf-8')
    (OUT/'road-context-crossmatch-sources-20261117.md').write_text(article.replace('../verification/prototype-0.10.1.md','verification-report.md'),encoding='utf-8')
    copy(ROOT/'docs/research/maps-road-level-lanes-20261117.md',OUT/'prior-google-road-level-research.md')
    for name in ['apk-checks-code73.json','apksigner-code73.txt','build-code73-final.log']:copy(BASE/name,OUT/'verification'/name)
    for name in ['aegis-handling.md','implementation-contract.md','production-route-results.json','source-route-crossmetrics.json','osm-extract-audit.json','geofabrik-source.json']:copy(BASE/'research'/name,OUT/'research'/name)
    for p in sorted(D.glob('*.json')):copy(p,OUT/'evidence'/p.name)
    for name in ['05-road-contexts.log','06-events.log','08-events.log']:copy(D/name,OUT/'evidence'/name)
    for p in sorted(D.glob('*.png')):copy(p,OUT/'screenshots'/p.name)
    labels={'01-original-settings-with-audio.mp4':'原設定','02-public-corridors-with-audio.mp4':'指定公開路線幾何研究','04-static-road-contexts-with-audio.mp4':'初次讀取工具漏接通道，不作通過依據','05-static-road-contexts-with-audio.mp4':'六組道路決策','06-with-audio.mp4':'40km/h慢車道行進與語音','07-with-audio.mp4':'UI結構讀取中止，不作完整切換通過依據','08-with-audio.mp4':'同程序高架／平面切換、原生停止、預覽','09-restoration-with-audio.mp4':'署名列名查找錯誤，保留中止紀錄','10-restoration-with-audio.mp4':'署名說明未完整讀取，保留中止紀錄','11-restoration-with-audio.mp4':'署名與第一份設定掃描；即時狀態另列','12-final-restart-with-audio.mp4':'重啟後設定及最終還原清理'}
    videos=[]
    for v in media['videos']:
        p=D/v['file'];assert sha(p)==v['sha256'];copy(p,OUT/'recordings'/p.name)
        videos.append(f'<section><h2>{html.escape(labels[p.name])}</h2><p>{html.escape(p.name)} · {v["durationSeconds"]:.1f} 秒 · 手機實際音訊</p><video controls preload="metadata" src="{html.escape(p.name)}"></video></section>')
    style='body{font:17px system-ui;line-height:1.75;max-width:1280px;margin:32px auto;padding:0 24px;background:#f0f3f5;color:#182732}a{color:#075b9e}section,aside{background:white;border-radius:12px;padding:22px;margin:24px 0}video{max-height:80vh;max-width:100%}.gallery{display:flex;gap:18px;flex-wrap:wrap}.gallery figure{margin:0;flex:1;min-width:240px}.gallery img{max-width:100%;max-height:780px}nav{display:flex;gap:20px;flex-wrap:wrap}'
    (OUT/'recordings/watch.html').write_text('<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>0.10.1手機測試錄影</title><style>'+style+'</style><h1>手機測試錄影</h1><p>公開定位模擬，H264／AAC手機實際輸出，非實際上路／人工聽感驗收。04、07、09及10保留工具失敗紀錄，不當作完整通過。</p><a href="../preview.html">返回交付內容</a>'+''.join(videos)+'</html>',encoding='utf-8')
    osm=ROOT/'data/road-context/2026-11-17'
    with zipfile.ZipFile(OUT/'CleverMap-OSM-road-extract-20261117.zip','w',zipfile.ZIP_DEFLATED) as z:
        z.writestr('osm-roads.json',gzip.decompress((osm/'osm-roads.json.gz').read_bytes()))
        for n in ['README.md','provenance.json']:z.write(osm/n,n)
    (OUT/'preview.html').write_text('''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>CleverMap 0.10.1 道路區域比對</title><style>'''+style+'''</style><h1>道路層級與分離快慢車道比對</h1><p>0.10.1-prototype · 已在 Nothing A142／Android 16／Maps 26.46 測試並安裝</p><nav><a href="CleverMap-0.10.1-prototype-debug.apk">APK</a><a href="CleverMap-0.10.1-prototype-source.zip">原始碼</a><a href="verification-report.md">完整驗證報告</a><a href="road-context-crossmatch-sources-20261117.md">資料來源研究</a><a href="recordings/watch.html">觀看十一段手機錄影</a><a href="CleverMap-OSM-road-extract-20261117.zip">獨立OSM資料</a></nav><aside>神盾接近道路與分類、OSM路段及Maps選定路線交叉比對，證據明確才排除另一道路的測速點。六組手機案例有快慢車道與高架上下正例；40km/h模擬中慢車道提醒正常、快車道點沒有進入提醒。多層高架或資料不足時保留候選。<p>這是規劃路線判斷，尚未證明車輛實際占用車道，也不代表全台所有點、實際上路或人工聽感通過。</p></aside><section><h2>手機原始截圖</h2><div class="gallery"><figure><img src="screenshots/06-moving-1.png" alt="慢車道50與原生39km/h"><figcaption>慢車道點保留，快車道點排除。</figcaption></figure><figure><img src="screenshots/08-upper-near.png" alt="高架上方70與295公尺"><figcaption>高架路線保留70。</figcaption></figure><figure><img src="screenshots/08-base-no-upper.png" alt="平面道路排除高架點後上圈與距離清為未知"><figcaption>同程序改走平面，舊高架點移除。</figcaption></figure></div></section><aside>345項測試、209項APK／來源檢查通過；十一段實際聲音與畫面完整解碼。原26個控制、43份保存摘要含重啟核對相同；另1份即時區間狀態分列；除錯、螢幕喚醒與測試工具已還原／清理。<p>道路：© OpenStreetMap貢獻者，ODbL；獨立資料與來源追溯隨附。<a href="https://www.openstreetmap.org/copyright">版權與授權</a></p></aside></html>''',encoding='utf-8')
    with zipfile.ZipFile(ROOT/'dist/0.10.0-prototype/CleverMap-0.10.0-prototype-source.zip') as z:names=set(z.namelist())
    for folder in ['app/src','data/road-context/2026-11-17']:names.update(p.relative_to(ROOT).as_posix() for p in (ROOT/folder).rglob('*') if p.is_file())
    names.update(['tools/package_v0101.py','tools/verify_road_areas.py','tools/ExportRoadAreaMatches.java','docs/verification/prototype-0.10.1.md','docs/research/road-context-crossmatch-sources-20261117.md'])
    for name in ['research/extract_osm.py','research/fetch_pbf.py','research/implementation-contract.md','device_session.py','device_followups.py','final_restore.py','finish_restore.py','review_runtime.py','audit_media.py']:names.add((BASE/name).relative_to(ROOT).as_posix())
    files=[ROOT/n for n in sorted(names) if (ROOT/n).is_file()]
    archive=OUT/'CleverMap-0.10.1-prototype-source.zip'
    with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
        for p in files:z.write(p,p.relative_to(ROOT).as_posix())
    with zipfile.ZipFile(archive) as z:
        for p in files:assert z.read(p.relative_to(ROOT).as_posix())==p.read_bytes()
        assert z.read('app/build.gradle')==(ROOT/'app/build.gradle').read_bytes()
        assert not any('PublicRoadCapture' in n or n.endswith(('.apk','.pbf')) for n in z.namelist())
    summary=dict(version='0.10.1-prototype',code=73,generatedAt=stamp,apkSha256=sha(apk),sourceSha256=sha(archive),sourceFileByteChecks=len(files),osmZipSha256=sha(OUT/'CleverMap-OSM-road-extract-20261117.zip'),jvmTests=345,apkChecks=209,lintErrors=0,lintWarnings=['OldTargetApi'],staticRoutes=6,actualOutputVideos=11,movingRetainedCompleted=counts,movingExcludedVoiceEvents=0,sameProcessLifecycle=True,previewFilter=True,originalSwitches=26,originalSavedSummaries=43,originalDynamicSummaries=1,preferencesRestored=True,powerRestored='0',helperMockNavRecordersClean=True,automaticSelectedRoadFilter=True,physicalLaneAccepted=False,manualAccepted=False,parentId='6hx2x9Q3VcrCc6Rr',manualId='6hx2xFQRvW3cHpxr')
    for p in [OUT/'verification-report.json',ROOT/'docs/verification/prototype-0.10.1.json']:p.write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    count=0
    for page in [OUT/'verification-report.md',OUT/'road-context-crossmatch-sources-20261117.md']:
        for link in re.findall(r'\]\(([^)]+)\)',page.read_text(encoding='utf-8')):
            if link.startswith(('https://','http://')):continue
            assert (page.parent/link).is_file(),(page,link)
    for page in OUT.rglob('*.html'):
        for link in re.findall(r'(?:href|src)="([^"]+)"',page.read_text(encoding='utf-8')):
            if link.startswith(('https://','http://')):continue
            assert (page.parent/link).is_file(),(page,link);count+=1
    manifest={p.relative_to(OUT).as_posix():sha(p) for p in sorted(OUT.rglob('*')) if p.is_file() and p.name!='manifest.json'}
    (OUT/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    evidence=dict(**summary,manifestFiles=len(manifest),localHtmlLinks=count,allPackageHashesVerified=True)
    (BASE/'delivery-audit.json').write_text(json.dumps(evidence,ensure_ascii=False,indent=2)+'\n',encoding='utf-8');print(json.dumps(evidence,indent=2))
if __name__=='__main__':main()

"""Package exact code76 with inspectable vector, platform and phone evidence."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import json,hashlib,zipfile,shutil,re,html
ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/adaptive-location-implementation-20261117';D=BASE/'device';OUT=ROOT/'dist/0.10.3-prototype'
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def copy(src,dst):
    dst.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(src,dst);assert src.read_bytes()==dst.read_bytes()
def main():
    audit=load(BASE/'apk-checks-code76.json');final=load(D/'04-final-state.json');prefs=load(D/'preference-review.json');media=load(D/'media-audit.json');renders=load(BASE/'renders/audit.json');runtime=load(BASE/'runtime-review.json')
    apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk';assert sha(apk)==audit['apkSha256']==final['metadata']['moduleApkSha256']
    assert audit['code']==76 and audit['jvm']==dict(tests=378,failures=0,errors=0,skipped=0) and audit['passed']==276
    assert all(final[k] for k in ['helperAbsent','testPackageAbsent','navigationStopped','recordersStopped','temporaryUiRemoved','preferencesRestored']) and final['powerRestored']=='0'
    assert prefs['allEqual'] and prefs['afterRestart'] and prefs['switches']==26 and prefs['savedSummaries']==43 and prefs['newAdaptiveEnabled']
    assert len(media['videos'])==5 and all(v['fullDecode'] for v in media['videos'])
    assert renders['checks']==335 and renders['parkingOutsidePixels']=={'day':0,'night':0} and renders['rejectedOldSlashOutsidePixels']==92
    assert [r['inputKph'] for r in runtime['cases']]==[40,70,120] and all(all(r[k] for k in ['requested500','requested250','check100','releasedAfterNativeStop','excludedFastNeverQueued']) for r in runtime['cases'])
    stamp=datetime.now(timezone(timedelta(hours=8))).isoformat();OUT.mkdir(exist_ok=True)
    table='\n'.join(f"| {r['inputKph']} | 500→250／100 | {r['mockMedianFixMs']:g}／{r['mockMedianDeliveryMs']:g} | {r['deduplicatedCallbacks']} | 釋放成功 |" for r in runtime['cases'])
    report=f'''# 0.10.3 停車禁止斜槓與動態定位

{stamp}。0.10.3-prototype／code76，已安裝 Nothing A142／Android16／Maps26.46.00.1016872485。
APK SHA-256 `{audit['apkSha256']}`。

## 完成內容

停車／臨停禁止斜槓保持原寬度與斜度，將端點裁在圓框內。圓心(102,83)、外半徑74，四個凸多邊形頂點半徑73.5，整條斜槓都在圓形內。同步修正產生器、彩色／單色SVG、Android向量與模組的地圖／徽章資源，其他圖示、紅色與定位anchor維持。實際Android日夜繪製在外圈74.75以外、alpha≥128的紅色像素均0；舊斜槓負例92。容許0.75像素是繪圖邊緣取樣，幾何本身保留0.5內縮。

原生設定新增「接近執法點時提高定位更新」，預設ON，可關閉，重啟保存；新增唯讀「動態定位狀態」。根據原生路線進度、車速、已篩選的前方執法點及真正GPS fix metadata，接近時額外要求500毫秒、近點250毫秒；有新鮮GPS資訊的近點提醒檢查100毫秒，一般仍250毫秒。停止、目標變更、改道、停用或退出導航釋放／重設；無權限或不可用時保持原Maps定位。

接近門檻≤500公尺或≤30秒，近點≤150公尺或≤10秒。降級需同時跨過較遠距離與時間門檻，穩定2秒；先觀察至少兩個真實fix間隔，既有定位已足夠密集且可信度良好便省略額外要求。額外請求由自己的listener持有，15秒期限、提前2秒續訂。去重依單調fix時間；倒序／無效時間不刷新年齡。只讀時間、accuracy、provider、mock等metadata，沒有保存或用原始GPS座標改寫路線進度。

實作細節與限制見 `docs/adaptive-location-0.10.3.md`。依 [Android LocationManager](https://developer.android.com/reference/android/location/LocationManager) 及 [Location](https://developer.android.com/reference/android/location/Location) 文件，定位要求不保證實際送達頻率，accuracy也是估計。本次沒有修改GNSS硬體靈敏度，也未證明實際4Hz或提高定位精度。

## 本機與手機驗證

378項JVM全過，0失敗／0跳過；其中24項新增，覆蓋真fix去重與送達間隔、過期、接近／近點／降級、重複原生進度輪詢、已足夠快時省略要求、低可信度、停止／跳變／換目標／改道、撤權與provider不可用、註冊／清理失敗及租約／晚到回呼。335項真正Android檢查包括原60張正式Canvas圖、修正斜槓正反例、真正Android LocationRequest的500／250參數及metadata adapter。54張其他圖示的日夜／狀態PNG與75位元完全相同。

276項APK／來源／圖稿核對，lint0錯誤／1項既有OldTargetApi，v2簽章有效且與75同簽章。正式APK未含測試Instrumentation／模擬助手。測試套件及繪圖暫存移除。相對75，main8檔修改、5新類別、108檔位元相同；原RoadAreas、來源資料、HUD／原生速度圈位置、NativePlaceHost、語音原生排程與通過／區間狀態機維持原位元。AlertEngine只更新進度取樣身分與檢查週期，未改語音優先規則。

三組固定公開辛亥路二段路線模擬均保留慢車道點、排除旁側快車道點，排除點未進語音佇列。輸入速度為測試值，非真實道路駕駛或手機精度驗收。

| 模擬時速km/h | 要求毫秒／近點檢查 | mock fix／送達中位毫秒 | 去重回呼數 | 原生X停止後 |
| --- | --- | --- | --- | --- |
{table}

定位模擬器約1Hz，未因250毫秒要求而變成4Hz；這是實際觀察，不以要求參數當成效能。40公里案例等待原生停止的末段模擬輸入到期，metadata出現非mock provider；未存座標，未作真實GPS效能或精度測試。表格僅統計mock=true且GOOD資料。三組停止後都有OFF／requested0／observingfalse，確認自己的額外要求與監聽釋放。權限失效、清理失敗、改道等反例由JVM backend測試覆蓋，未冒充每個反例都已在手機操作。

原生新開關defaultON、OFF重啟、ON重啟均以UI讀回；不是直接改私有偏好。5支H264／AAC原始實際輸出影片完整解碼，含原設定、三組導航及還原設定；無麥克風、合成音或圖層。未新增實際道路／車機／藍牙／人耳驗收。

## 還原及交付

04重啟後26個原控制、43份保存摘要逐項相同，含voiceON、rate2x、1km；新增開關保持ON，唯讀動態列獨立排除。原nightyes、rotation0/0、locationtrue、debugOFF維持，螢幕喚醒15還原原0。模擬GPS／network最後override事件removed、無active mock section；助手／測試套件／NavigationService／錄影程序／自有UI暫存清理，最終APK SHA再讀回相同。

交付含APK、原始碼、60張Android圖稿及日夜禁止標誌正例、手機截圖、全部5支原始影片、來源與執行證據。0.10.2舊APK／source ZIP雜湊保持。原研究6j35G4CxcJJjCCMr保留完成，斜槓6j35cpxjXJw6Fj3J、實作6j35cq2RJQQHRqRJ、自動驗證6j35cq2gJVVcqcqr沿原父6hx2x9Q3VcrCc6Rr追蹤。原[人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)獨立保持user-only OPEN，原父其他HUD範圍仍OPEN。checkpoint `work/tracking-adaptive-location-implementation.json`。沒有Git發布。
'''
    for path in [ROOT/'docs/verification/prototype-0.10.3.md',OUT/'verification-report.md']:path.write_text(report,encoding='utf-8')
    copy(apk,OUT/'CleverMap-0.10.3-prototype-debug.apk');copy(ROOT/'docs/adaptive-location-0.10.3.md',OUT/'implementation.md')
    for name in ['apk-checks-code76.json','apksigner-code76.txt','source-audit.json','parking-geometry.json','runtime-review.json','build-code76-final-checked.log']:copy(BASE/name,OUT/'verification'/name)
    for p in sorted((BASE/'renders').glob('*')):
        if p.is_file():copy(p,OUT/'android-renders'/p.name)
    for p in sorted(D.glob('*.png')):copy(p,OUT/'screenshots'/p.name)
    for p in sorted(D.glob('*.json')):copy(p,OUT/'evidence'/p.name)
    for p in sorted(D.glob('*events.log')):copy(p,OUT/'evidence'/p.name)
    copy(D/'02-android-checks.log',OUT/'evidence/02-android-checks.log')
    style='body{font:17px system-ui;line-height:1.75;color:#182732;background:#edf1f4;max-width:1400px;margin:28px auto;padding:0 22px}a{color:#075b9e}nav{display:flex;gap:18px;flex-wrap:wrap}section,aside{background:white;padding:22px;margin:24px 0;border-radius:12px}video{max-height:82vh;max-width:100%}.photos{display:flex;gap:18px;flex-wrap:wrap}.photos img{max-width:100%;max-height:680px}.render{display:inline-block;background:white;vertical-align:top;text-align:center;padding:18px;margin:8px}.render.night{background:#28323d;color:white}.render img{max-width:180px;max-height:210px}table{border-collapse:collapse}td,th{padding:10px;border:1px solid #bcc7d0}'
    def page(title,body):return '<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>'+title+'</title><style>'+style+'</style><h1>'+title+'</h1>'+body+'</html>'
    videos=[]
    for v in media['videos']:
        p=D/v['file'];assert sha(p)==v['sha256'];copy(p,OUT/'recordings'/p.name)
        videos.append('<section><h2>'+html.escape(p.stem)+'</h2><p>'+f'{v["durationSeconds"]:.1f}秒 · 手機實際音訊 · H264/AAC完整解碼</p><video controls preload="metadata" src="'+p.name+'"></video></section>')
    (OUT/'recordings/watch.html').write_text(page('動態定位實機錄影','<a href="../preview.html">返回交付內容</a><p>固定公開定位模擬，非上路或GNSS精度驗收；01設定基準、03三種速度、04還原。</p>'+''.join(videos)),encoding='utf-8')
    cards=''.join('<div class="render'+(' night' if e['night'] else '')+'"><img src="android-renders/'+e['file']+'"><div>'+html.escape(e['icon']+' '+e['state']+' '+('夜間' if e['night'] else '日間'))+'</div></div>' for e in renders['entries'])
    (OUT/'renders.html').write_text(page('Android正式圖稿','<a href="preview.html">返回交付內容</a><p>最終76直接呼叫正式Canvas；其他54張與75位元相同。停車斜槓已修正，原有底圖與狀態框保持。</p>'+cards),encoding='utf-8')
    caseRows=''.join('<tr><td>'+str(r['inputKph'])+'</td><td>500 → 250</td><td>100</td><td>'+str(r['mockMedianFixMs'])+'</td><td>已釋放</td></tr>' for r in runtime['cases'])
    body='''<p>0.10.3-prototype · code76 · 已安裝 Nothing A142</p><nav><a href="CleverMap-0.10.3-prototype-debug.apk">APK</a><a href="CleverMap-0.10.3-prototype-source.zip">原始碼</a><a href="renders.html">Android圖稿</a><a href="recordings/watch.html">五段實機錄影</a><a href="verification-report.md">完整驗證報告</a><a href="implementation.md">功能說明</a></nav><section><h2>禁止斜槓收在圓框內</h2><p>同步修正彩色／單色SVG、Android向量與產生器。日夜實際繪製的超出紅色像素皆0，舊斜槓負例92。</p><div class="render"><img src="android-renders/day-parking-within.png"><p>日間</p></div><div class="render night"><img src="android-renders/night-parking-within.png"><p>夜間</p></div></section><section><h2>依距離與接近時間調整定位要求</h2><p>接近時額外要求500毫秒更新、近點250毫秒；近點提醒檢查100毫秒。新增原生開關預設開啟，可關閉並保存。真正定位時間去重，停止導航後釋放自己的監聽與請求。</p><table><tr><th>模擬km/h</th><th>額外要求ms</th><th>近點檢查ms</th><th>實際mock fix中位ms</th><th>停止導航</th></tr>'''+caseRows+'''</table><p>測試輸入約1Hz。請求頻率不等於真正GPS送達頻率；尚未驗收GNSS硬體4Hz或精度改善。</p></section><aside>378項JVM、276項APK／來源核對、335項真正Android檢查通過。26個原控制、43份原保存摘要重啟核對相同，新增動態定位開關保持ON；原除錯、主題、喚醒均還原，助手／mock／導航／錄影／暫存已清理。<p>保留原道路區域排除及原生速度圈位置。人工驗收仍由使用者本人進行。</p></aside>'''
    (OUT/'preview.html').write_text(page('停車圖示修正與動態定位',body),encoding='utf-8')
    with zipfile.ZipFile(ROOT/'dist/0.10.2-prototype/CleverMap-0.10.2-prototype-source.zip') as z:names=set(z.namelist())
    names.update(p.relative_to(ROOT).as_posix() for p in (ROOT/'app/src').rglob('*') if p.is_file())
    names.update(['tools/package_v0103.py','tools/verify_adaptive_location.py','docs/adaptive-location-0.10.3.md','docs/verification/prototype-0.10.3.md'])
    names.update(p.relative_to(ROOT).as_posix() for p in BASE.glob('*.py'))
    geometry=load(BASE/'parking-geometry.json');names.update(n.replace('\\','/') for n in geometry['files'])
    files=[ROOT/n for n in sorted(names) if (ROOT/n).is_file()];archive=OUT/'CleverMap-0.10.3-prototype-source.zip'
    with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
        for p in files:z.write(p,p.relative_to(ROOT).as_posix())
    with zipfile.ZipFile(archive) as z:
        for p in files:assert z.read(p.relative_to(ROOT).as_posix())==p.read_bytes()
        assert z.read('app/build.gradle')==(ROOT/'app/build.gradle').read_bytes()
        assert not any(n.endswith(('.apk','.pbf')) for n in z.namelist())
    summary=dict(version='0.10.3-prototype',code=76,generatedAt=stamp,apkSha256=sha(apk),sourceSha256=sha(archive),sourceFileByteChecks=len(files),jvmTests=378,artifactChecks=276,androidChecks=335,actualAndroidRenders=60,unchangedRendererPNGs=54,actualOutputVideos=5,mainChanged=8,mainAdded=5,mainUnchanged=108,originalControls=26,originalSavedSummaries=43,preferencesRestored=True,newAdaptiveDefaultOn=True,requestPeriodsMillis=[500,250],nearCheckMillis=100,publicMockSpeedCases=[40,70,120],physicalGPS4HzProven=False,physicalAccuracyImprovementProven=False,physicalRoadAccepted=False,manualAccepted=False,manualId='6hx2xFQRvW3cHpxr')
    for p in [OUT/'verification-report.json',ROOT/'docs/verification/prototype-0.10.3.json']:p.write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    links=0
    for pagePath in OUT.rglob('*.html'):
        for link in re.findall(r'(?:src|href)="([^"]+)"',pagePath.read_text(encoding='utf-8')):
            if link.startswith(('https://','http://')):continue
            assert (pagePath.parent/link).is_file(),(pagePath,link);links+=1
    manifest={p.relative_to(OUT).as_posix():sha(p) for p in sorted(OUT.rglob('*')) if p.is_file() and p.name!='manifest.json'}
    (OUT/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
    auditOut=dict(**summary,manifestFiles=len(manifest),localHtmlLinks=links,allFileHashesVerified=True)
    (BASE/'delivery-audit.json').write_text(json.dumps(auditOut,indent=2)+'\n',encoding='utf-8');print(json.dumps(auditOut,indent=2))
if __name__=='__main__':main()

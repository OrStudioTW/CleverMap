"""Deliver native marker contrast with actual Android renders and bounded device evidence."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import json,hashlib,zipfile,shutil,re,html
ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/marker-contrast-20261117';D=BASE/'device';OUT=ROOT/'dist/0.10.2-prototype'
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def copy(src,dst):
    dst.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(src,dst);assert src.read_bytes()==dst.read_bytes()
def main():
    audit=load(BASE/'apk-checks-code75.json');final=load(D/'09-final-state.json');prefs=load(D/'preference-review.json');media=load(D/'media-audit.json');renders=load(BASE/'renders75/audit.json');states=load(D/'08-native-state-results.json')
    apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk';assert sha(apk)==audit['apkSha256']==final['metadata']['moduleApkSha256']
    assert audit['code']==75 and audit['jvm']==dict(tests=354,failures=0,errors=0,skipped=0) and audit['passed']==369
    assert all(final[k] for k in ['helperAbsent','testPackageAbsent','navigationStopped','recordersStopped','temporaryUiRemoved','preferencesRestored']) and final['powerRestored']=='0'
    assert prefs['allEqual'] and prefs['afterRestart'] and prefs['switches']==26 and prefs['savedSummaries']==43
    assert len(media['videos'])==6 and all(v['fullDecode'] for v in media['videos'])
    assert len(renders['entries'])==60 and renders['checks']==318 and load(BASE/'renderer-parity-74-75.json')['allByteEqual']
    assert len(states['phases'])==8 and all(not p['navigationActive'] and p['sameProcessAsNavigation'] for p in states['phases'] if p['phase']=='unknown-preview')
    pixels=(D/'native-outline-pixels.txt').read_text(encoding='utf-8-sig');assert len(pixels.splitlines())==6 and all(int(l.split()[-1])>=100 for l in pixels.splitlines())
    stamp=datetime.now(timezone(timedelta(hours=8))).isoformat();OUT.mkdir(exist_ok=True)
    report=f'''# 0.10.2 路線標記底圖與狀態外框

{stamp}，0.10.2-prototype／code75。APK SHA-256 `{audit['apkSha256']}`。

## 完成行為

- 圖示增加不透明圓形底圖，圓直徑36dp、圖稿28dp；日間純黑圖稿／白底，夜間白圖稿／黑底。保留原紅燈、車距紅弧與攝影蒐證紅牌，不整張套單色tint。原圖稿路徑及變換保持，只將六份map向量的灰色前景透明度改為不透明，並將map專用色改為純黑／純白。
- 圓形與文字底圖都有2dp外框，同一點位同步變色：超速紅色、低於或等於速限綠色；未知狀態日間黑框、夜間白框。文字底圖也日白夜黑，字色相反；原公告數字及道路細分類仍保留。
- 使用現有原生車速m/s，與各點公告速限比對。無有效車速、超過3秒、跨路線generation、預覽／比對中／失敗、無速限或不合理值，均為未知。科技執法只有既有來源明確取締超速才適用速度顏色，單有數字不當成超速設備。未另猜道路速限。
- 狀態納入owned-place及style identity；速度跨門檻會更新標記，沒有以每個車速數值建立新圖片。每種圖示／文字只有3種狀態樣式，主題變更清理重建本模組持有的樣式。單次過期回呼在停用／detach時取消；既有16操作／4ms批次保留。
- Maps導航可以在MapViewContainer仍回報日間資源時切換夜圖。本版讀取原生速度文字的實際黑白主題，沒有可見原生速度文字時回到該畫面root資源。圖稿與底圖使用同一份有效主題資源，樣式快取也包含此主題變化。不寫入任何Maps主題欄位或使用版本允許表。

## 手機與繪圖驗證

Nothing A142／Android16／Maps26.46.00.1016872485，最終75已裝並讀回同一APK SHA。固定公開辛亥路二段路線定位模擬，非真實上路或車機驗收。

| 證據 | 結果與範圍 |
| --- | --- |
| 03/code74日間導航 | 原生39／點位50，圓及文字雙綠框；原生79時雙紅框；原生0時回綠。旁邊非測速科技點維持未知黑框。此日間正例來自74，不冒稱為75新日間導航。 |
| 05/code74夜間失敗 | 真正夜間地圖仍白底黑圖，揭露容器資源與導航主題不同；74否決並保留APK及影片。 |
| 08/最終75導航 | 兩組系統主題情境，Maps自動導航均實際呈夜圖；正確白圖黑底、39綠／79紅／回低速綠，科技未知白框。第二組末段原生速度為--時，點位也回白色未知框，不把輸入0當成已觀察原生0。檔名day/night代表系統設定，不代表Maps實際配色。 |
| 08/最終75預覽 | 同程序按原生X停止後，日間預覽黑框白底、夜間預覽白框黑底；沒有NavigationService，沒有沿用剛才的紅綠框。 |
| 正式Android Canvas | 最終75直接執行已安裝的NativeMarkerBitmap，10圖示×日夜×3狀態共60張PNG，318項像素／透明角／圓及文字外框／純色圖稿／紅色細節斷言通過。不是SVG重建或地圖截圖。74及75的60張正式繪圖位元完全相同；75修正的是實際Maps主題選擇及快取整合。 |
| 圖片與影片 | 日間及最終夜間6份導航截圖，在排除左側速度圈及右側控制的地圖範圍內各有2,214–2,926個相符的紅／綠邊框像素。全部6支錄影H264／AAC完整解碼，實際手機輸出，沒有麥克風或合成覆蓋。04因UIAutomator無法取得新結構而中止，不當作設定變更或夜間通過。03的系統night階段Maps仍是日圖，亦不當真夜圖。 |

354項JVM全過、0失敗／0跳過，包含9項新狀態／主題／快取及句柄替換測試；369項APK／來源／圖稿檔核對。lint0錯誤／1項既有OldTargetApi；v2有效、與73相同簽章。main相對73為11修改／2新增／103檔位元相同，build.gradle只增加版本及測試runner配置。測試Instrumentation只在androidTest APK，正式APK未包含；測試套件及本模組自有繪圖暫存已移除。

## 保留與還原

地理座標仍以原圖示中心對應原生world-center anchor。NativePlaceHost、原生速度圈／膠囊、道路排除RoadAreas、來源資料資產及語音排程維持原位元；沒有移動原生速度圈或修改相機座標。保留0.10.1道路分類及高架／快慢排除。原生labeler的避讓與ETA／POI遮擋仍由Maps決定，本版未宣稱所有標記在所有縮放都可見。

09重啟後26個原控制與43份保存摘要完全相同；排除唯讀即時狀態，沒有當成設定遺失。原夜間yes、旋轉0/0、定位true、voiceON／rate2x／距離1km維持；喚醒15還原原0。mock GPS／network最新事件均removed，助手與測試套件不存在、NavigationService／錄影程序停止、自有UI暫存移除。沒有修改Maps原導航配色選項；沒有帳號或歷史存取、Git發布、Android Auto或實車驗收。

交付含APK、原始碼、60張Android正式繪圖、實機截圖、全部6段原始有聲影片與驗證紀錄。舊0.10.1及更早交付保持原件。原父6hx2x9Q3VcrCc6Rr；實作6j35FJ4RVMq5fpCr、實際主題修正6j35MPq35cmH33Wr、自動驗證6j35FJ59cHvc784r。原獨立[人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)保持由使用者本人勾選，父與其他原範圍保持OPEN。checkpoint work/tracking-marker-contrast.json。
'''
    (ROOT/'docs/verification/prototype-0.10.2.md').write_text(report,encoding='utf-8');(OUT/'verification-report.md').write_text(report,encoding='utf-8')
    copy(apk,OUT/'CleverMap-0.10.2-prototype-debug.apk')
    for name in ['apk-checks-code75.json','apksigner-code75.txt','source-audit.json','renderer-parity-74-75.json','build-code75-final.log']:copy(BASE/name,OUT/'verification'/name)
    for p in sorted((BASE/'renders75').glob('*')):
        if p.is_file():copy(p,OUT/'android-renders'/p.name)
    for p in sorted(D.glob('*.png')):copy(p,OUT/'screenshots'/p.name)
    for p in sorted(D.glob('*.json')):copy(p,OUT/'evidence'/p.name)
    copy(D/'native-outline-pixels.txt',OUT/'evidence/native-outline-pixels.txt')
    for name in ['02-render-instrumentation.log','07-render-instrumentation.log']:copy(D/name,OUT/'evidence'/name)
    labels={'01-original-settings-with-audio.mp4':'原設定基準','03-with-audio.mp4':'74日間正例；系統night部分仍是日圖','04-with-audio.mp4':'UI結構讀取失敗，保留中止紀錄','05-with-audio.mp4':'74夜間主題錯誤，否決版本證據','08-with-audio.mp4':'最終75：實際夜圖紅綠／未知框、日夜預覽','09-restored-settings-with-audio.mp4':'最終75：重啟核對設定及清理'}
    style='body{font:17px system-ui;line-height:1.75;color:#182732;background:#edf1f4;max-width:1440px;margin:28px auto;padding:0 22px}a{color:#075b9e}nav{display:flex;gap:18px;flex-wrap:wrap}section,aside{background:white;padding:22px;margin:24px 0;border-radius:12px}video{max-height:82vh;max-width:100%}.photos{display:flex;gap:18px;flex-wrap:wrap}.photos figure{flex:1;min-width:240px;margin:0}.photos img{max-width:100%;max-height:780px}.renders{display:grid;grid-template-columns:repeat(auto-fit,minmax(145px,1fr));gap:12px}.render{text-align:center;background:#ccd5de;border-radius:8px;padding:14px}.render img{max-height:210px;max-width:100%}.render.night{background:#28323d;color:white}'
    videos=[]
    for v in media['videos']:
        p=D/v['file'];assert sha(p)==v['sha256'];copy(p,OUT/'recordings'/p.name)
        videos.append('<section><h2>'+html.escape(labels[p.name])+'</h2><p>'+html.escape(p.name)+f' · {v["durationSeconds"]:.1f} 秒 · 手機實際音訊</p><video controls preload="metadata" src="'+p.name+'"></video></section>')
    (OUT/'recordings/watch.html').write_text('<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>標記對比測試錄影</title><style>'+style+'</style><h1>標記對比測試錄影</h1><a href="../preview.html">返回交付內容</a><p>公開定位模擬；74夜間失敗及04讀取工具中止均明列，不當作最終通過。</p>'+''.join(videos)+'</html>',encoding='utf-8')
    namesZh={'FIXED':'固定式','FREQUENT':'移動／經常出沒','SECTION':'區間','TECHNOLOGY':'一般科技','RED_LIGHT':'闖紅燈','LEFT_TURN':'違規左轉','DISTANCE':'車距','PARKING':'違停／臨停','NOISE':'噪音','VIDEO':'攝影蒐證'}
    cards=[]
    for e in renders['entries']:
        title=namesZh[e['icon']]+' · '+('夜間' if e['night'] else '日間')+' · '+{'OVER':'超速','WITHIN':'未超速','UNKNOWN':'未知'}[e['state']]
        cards.append('<div class="render'+(' night' if e['night'] else '')+'"><img src="android-renders/'+e['file']+'" alt="'+title+'"><div>'+title+'</div></div>')
    (OUT/'renders.html').write_text('<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>60張Android正式繪圖</title><style>'+style+'</style><h1>60張Android正式繪圖</h1><a href="preview.html">返回交付內容</a><p>最終75在手機上直接呼叫正式Canvas繪圖；非地圖截圖或SVG模擬。下方透明留白保留原生world-center定位。</p><section class="renders">'+''.join(cards)+'</section></html>',encoding='utf-8')
    (OUT/'preview.html').write_text('''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>CleverMap 0.10.2 標記對比</title><style>'''+style+'''</style><h1>清楚辨識路線上的執法標記</h1><p>0.10.2-prototype · code75 · 已安裝 Nothing A142／Android16／Maps26.46</p><nav><a href="CleverMap-0.10.2-prototype-debug.apk">APK</a><a href="CleverMap-0.10.2-prototype-source.zip">原始碼</a><a href="renders.html">60張正式繪圖</a><a href="recordings/watch.html">觀看六段實機錄影</a><a href="verification-report.md">完整驗證報告</a></nav><aside>日間黑圖白底、夜間白圖黑底。圖示圓底與文字底圖都有同步外框：超速紅、未超速綠、未知日黑夜白。保留紅燈／車距等紅色細節。<p>目前車速比對各點已確認速限；沒有有效速度或未確認測速的科技點使用未知框。</p></aside><section><h2>日間正例與最終夜間</h2><p>左：74日間39／50綠框；中：最終75夜間39／50綠框；右：最終75夜間79／50紅框。75的60張Android正式繪圖已獨立318項像素檢查，與74相同；75另外修正Maps實際導航主題選擇。不是把74夜間失敗當成通過。</p><div class="photos"><figure><img src="screenshots/03-day-within.png" alt="日間黑圖白底綠框"><figcaption>日間</figcaption></figure><figure><img src="screenshots/08-day-within.png" alt="最終75夜間白圖黑底綠框"><figcaption>最終夜間／未超速</figcaption></figure><figure><img src="screenshots/08-day-over.png" alt="最終75夜間雙紅框"><figcaption>最終夜間／超速</figcaption></figure></div></section><section><h2>預覽回到未知框</h2><div class="photos"><figure><img src="screenshots/08-day-unknown-preview.png" alt="日間預覽未知黑框"><figcaption>最終75日間預覽</figcaption></figure><figure><img src="screenshots/08-night-unknown-preview.png" alt="夜間預覽未知白框"><figcaption>最終75夜間預覽</figcaption></figure></div></section><aside>354項測試、369項APK／來源核對、60張實際Android圖稿／318項像素檢查。26個原控制、43份保存摘要重啟核對相同；原主題與喚醒已還原，助手／測試套件／mock／導航／錄影／暫存已清理。<p>保持原相機座標、道路區域排除、原生速度圈位置。公開定位模擬不代替實際上路、車機或人工驗收；原生標籤仍可能受Maps避讓影響。</p></aside></html>''',encoding='utf-8')
    with zipfile.ZipFile(ROOT/'dist/0.10.1-prototype/CleverMap-0.10.1-prototype-source.zip') as z:sourceNames=set(z.namelist())
    sourceNames.update(p.relative_to(ROOT).as_posix() for p in (ROOT/'app/src').rglob('*') if p.is_file())
    sourceNames.update(['tools/package_v0102.py','tools/verify_marker_contrast.py','docs/verification/prototype-0.10.2.md'])
    for name in ['device_session.py','run_states.py','run_final_states.py','run_night_states.py','restore_final.py','audit_media.py','InspectMarkerPixels.java']:sourceNames.add((BASE/name).relative_to(ROOT).as_posix())
    files=[ROOT/n for n in sorted(sourceNames) if (ROOT/n).is_file()];archive=OUT/'CleverMap-0.10.2-prototype-source.zip'
    with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
        for p in files:z.write(p,p.relative_to(ROOT).as_posix())
    with zipfile.ZipFile(archive) as z:
        for p in files:assert z.read(p.relative_to(ROOT).as_posix())==p.read_bytes()
        assert z.read('app/build.gradle')==(ROOT/'app/build.gradle').read_bytes()
        assert not any(n.endswith(('.apk','.pbf')) for n in z.namelist())
    summary=dict(version='0.10.2-prototype',code=75,generatedAt=stamp,apkSha256=sha(apk),sourceSha256=sha(archive),sourceFileByteChecks=len(files),jvmTests=354,apkSourceChecks=369,actualAndroidRenders=60,androidPixelChecks=318,actualOutputVideos=6,mainChanged=11,mainAdded=2,mainUnchanged=103,originalControls=26,originalSavedSummaries=43,preferencesRestored=True,nightThemeAdapterVerified=True,finalDayPreviewVerified=True,finalNightNavigationAndPreviewVerified=True,dayNavigationEvidenceVersion=74,code74NightRejected=True,physicalRoadAccepted=False,manualAccepted=False,manualId='6hx2xFQRvW3cHpxr')
    for p in [OUT/'verification-report.json',ROOT/'docs/verification/prototype-0.10.2.json']:p.write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    links=0
    for page in OUT.rglob('*.html'):
        for link in re.findall(r'(?:src|href)="([^"]+)"',page.read_text(encoding='utf-8')):
            if link.startswith(('https://','http://')):continue
            assert (page.parent/link).is_file(),(page,link);links+=1
    manifest={p.relative_to(OUT).as_posix():sha(p) for p in sorted(OUT.rglob('*')) if p.is_file() and p.name!='manifest.json'}
    (OUT/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
    auditOut=dict(**summary,manifestFiles=len(manifest),localHtmlLinks=links,allFileHashesVerified=True)
    (BASE/'delivery-audit.json').write_text(json.dumps(auditOut,indent=2)+'\n',encoding='utf-8');print(json.dumps(auditOut,indent=2))
if __name__=='__main__':main()

"""Package the route-detail icon refinement, keeping previous deliveries immutable."""
from pathlib import Path
import json,hashlib,shutil,zipfile,re,html
from datetime import datetime,timezone,timedelta
ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/route-details-icons-20261117';D=BASE/'device';OUT=ROOT/'dist/0.10.6-prototype'
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'));sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def copy(a,b):b.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(a,b);assert a.read_bytes()==b.read_bytes()
def main():
 audit=load(BASE/'artifact-audit.json');final=load(D/'04-final-state.json');runtime=load(D/'06-details-runtime.json');media=load(D/'media-audit.json');apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk';phases=load(D/'06-details-results.json')['phases']
 assert sha(apk)==audit['apkSha256']==final['metadata']['moduleApkSha256']
 assert final['preferencesRestored'] and final['helperAbsent'] and final['navigationStopped'] and final['recordersStopped'] and final['powerRestored']=='0'
 assert len(phases)==runtime['themes']==2 and all(p['backAndReopen'] for p in phases)
 assert len(media['videos'])==4 and all(v['fullDecode'] for v in media['videos'])
 stamp=datetime.now(timezone(timedelta(hours=8))).isoformat();OUT.mkdir(exist_ok=True)
 report=f'''# 0.10.6 路線明細新版分類圖示

{stamp}。code80／0.10.6-prototype，已安裝 Nothing A142／Android16／Maps26.46。
APK SHA-256 `{audit['apkSha256']}`。

「路線明細顯示」的模組執法列改用目前正式向量圖示，依同一個 NavigationHudModel.icon(camera) 分類選擇固定式、移動式／經常出沒、區間、車距、一般／多項科技執法、闖紅燈、違規左轉、停車／臨停、噪音與攝影蒐證。沿用地圖圖稿及分類優先順序，多項／未知保留一般圖示。日間黑色、夜間白色，紅燈／車距／禁止／攝影等原有紅色細節保留。尚未有候選的狀態列使用一般測速圖示。

維持 Maps 原生明細圖示24dp欄位、原生列／文字／距離／步驟順序／捲動及返回。模組向量依該頁實際可見的原生明細文字色判定深淺主題，未知時才依Context的Configuration，並按密度繪製，再交由Maps原生Bitmap圖示提供者使用；10類有界快取於主題／Configuration／密度變更時重建。沒有變更測速資料、道路排除、語音、定位、其他設定或膠囊／地圖圖稿。

只修改Host.java、NativeUi.java、Settings.java與必要host-semantics.dat，其他119個main檔案逐位元相同；版本提高至79。390項既有JVM測試全通過（0失敗／0跳過），lint0錯誤／1項既有OldTargetApi，v2原簽章。三份實際Maps APK的獨立DEX核對為26.44={audit['contracts']['26.44']}、26.45={audit['contracts']['26.45']}、26.46={audit['contracts']['26.46']}；原生Bitmap圖示介面由語意解析取得，沒有版本白名單或固定新版混淆名稱。20張日夜圖示從交付APK的compiled XML重建並確認配色／紅色，這些預覽是資源示意，並非20個實際道路畫面。

本次手機使用固定公開路線、靜止模擬GPS；系統日間／夜間設定下，原生明細均為深色，白色新版執法圖示與執法列可見；未改寫Maps自動配色設定，淺色列的黑色圖示以編譯資源預覽與既有色彩判定測試核對，捲動／收合回導航／重新進入皆通過；日間系統設定流程中，在已收合後額外按返回鍵會結束原生導航，因此重開同一公開導航後確認明細，夜間流程則在同一導航收合後直接重新開啟，保留四支實際輸出H264/AAC完整解碼影片（原設定基準、03中間讀取器部分流程、05配色修正前、06最終公開路線測試）；只有06是最終明細功能正例。沒有宣稱每種圖示都經過實際道路／車機或人工驗收。

測試後重啟逐項核對{final['relatedControlsRestored']}個相關控制與{final['savedSummariesRestored']}份保存摘要相同；暫開的路線明細除錯已還原。原nightyes、rotation0/0、locationtrue／喚醒0還原，助手／mock／導航／錄影／自有UI暫存已清理，設備APK再次讀回相同。冷探索約85秒期間的首次入口讀取逾時保留，探索完成後設定與四項Capabilities正常；這不是設定值消失。既有傳輸測試一次timeout保留，單項重查及最終完整390已通過；曾誤用電腦預設簽章而被手機拒絕更新，隨後使用專案原簽章重新封裝成功，未卸載模組或清除資料。code79首次實錄亦顯示系統nightNO卻深色明細，舊判斷造成黑色圖示；最終code80讀取可見原生明細TextView實際色彩，重測改為白色，快取鍵也依實際主題重建。這些中間記錄保留於work/route-details-icons-20261117。

前版0.10.5保持原件。實作6j36gG5j7MG6wPQJ與驗證6j36gG5Q43MmXWMJ沿原父6hx2x9Q3VcrCc6Rr；原其他HUD範圍與獨立[人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)保持OPEN／user-only。checkpoint work/tracking-route-details-icons.json。無Git發布。
'''
 for p in [ROOT/'docs/verification/prototype-0.10.6.md',OUT/'verification-report.md']:p.write_text(report,encoding='utf-8')
 copy(apk,OUT/'CleverMap-0.10.6-prototype-debug.apk')
 for p in [BASE/'artifact-audit.json',BASE/'source-audit.json',BASE/'apksigner-code80.txt',BASE/'build-code80-final.log',BASE/'build-code79-original-signer.log',*(BASE.glob('contracts-*.txt'))]:copy(p,OUT/'verification'/p.name)
 for name in ['06-details-results.json','06-details-runtime.json','04-final-state.json','media-audit.json','06-theme-regression-pixels.json','06-day-observed.json','06-night-observed.json','06-mock-cleanup-readback.json']:copy(D/name,OUT/'evidence'/name)
 copy(D/'05-day-details-top.png',OUT/'verification/code79-theme-negative.png')
 copy(D/'06-details-events.log',OUT/'logs/06-details-events.log')
 for p in D.glob('06-*.png'):copy(p,OUT/'screenshots'/p.name)
 for p in (BASE/'renders').glob('*.png'):copy(p,OUT/'renders'/p.name)
 style='body{font:17px system-ui;line-height:1.8;max-width:1300px;margin:28px auto;padding:0 22px;background:#eef2f5;color:#163040}section,aside{background:white;padding:22px;margin:24px 0;border-radius:12px}nav{display:flex;gap:18px;flex-wrap:wrap}a{color:#075f9e}video{max-width:100%;max-height:82vh}.photos{display:flex;gap:18px;flex-wrap:wrap}.photos figure{margin:0;flex:1 1 300px;min-width:0}.photos img{max-width:100%;max-height:760px}table{border-collapse:collapse;width:100%}td,th{padding:12px;border-bottom:1px solid #aaa}.day{background:#fff}.night{background:#202124}td img{width:48px;height:48px;image-rendering:auto}'
 def page(title,body):return '<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>'+title+'</title><style>'+style+'</style><h1>'+title+'</h1>'+body+'</html>'
 clips=[]
 for v in media['videos']:
  p=D/v['file'];assert sha(p)==v['sha256'];copy(p,OUT/'recordings'/p.name);label={'01':'原設定基準','03':'中間讀取器未取得導航畫面（部分流程）','05':'code79原生深色誤用黑圖示（修正前）','06':'最終code80：原生明細、捲動、返回與重新開啟'}[p.name[:2]]
  clips.append('<section><h2>'+label+'</h2><p>'+f'{v["durationSeconds"]:.1f}秒 · H264/AAC原始實際輸出</p><video controls preload="metadata" src="'+p.name+'"></video></section>')
 (OUT/'recordings/watch.html').write_text(page('路線明細新版圖示實測','<a href="../preview.html">返回交付內容</a>'+''.join(clips)),encoding='utf-8')
 names={'fixed':'固定式測速','frequent':'移動式／經常出沒','section':'區間測速','distance':'車距蒐證','technology':'一般／多項科技執法','red_light':'闖紅燈','left_turn':'違規左轉','parking':'違規停車／臨停','noise':'噪音取締','video':'攝影蒐證'}
 rows=''.join('<tr><td>'+label+'</td><td class="day"><img src="renders/'+kind+'-day.png"></td><td class="night"><img src="renders/'+kind+'-night.png"></td></tr>' for kind,label in names.items())
 photos=''.join('<figure><img src="screenshots/'+name+'"><figcaption>'+caption+'</figcaption></figure>' for name,caption in [('06-day-details-top.png','系統日間設定／原生深色明細'),('06-night-details-top.png','系統夜間設定／原生深色明細')])
 body='<p>0.10.6-prototype／code80 · 已安裝Nothing A142</p><nav><a href="CleverMap-0.10.6-prototype-debug.apk">APK</a><a href="CleverMap-0.10.6-prototype-source.zip">原始碼</a><a href="recordings/watch.html">實機錄影</a><a href="verification-report.md">驗證報告</a></nav><aside>路線明細中的執法項目已改用新版分類圖示，依明細實際主題採用日間黑色、夜間白色，保留原紅色細節與原生明細操作。</aside><section><h2>實際手機畫面</h2><div class="photos">'+photos+'</div></section><section><h2>分類圖示對照</h2><p>從交付APK編譯向量重建的日夜資源示意，非實機截圖；原生明細欄位維持24dp，下表放大顯示。</p><table><tr><th>類型</th><th>日間</th><th>夜間</th></tr>'+rows+'</table></section><section><p>390項既有測試通過。已測原生明細捲動／返回／重新進入；原相關控制及保存摘要已重啟核對還原。錄影與暫時定位均已清理。</p></section>'
 (OUT/'preview.html').write_text(page('路線明細：新版分類圖示',body),encoding='utf-8')
 with zipfile.ZipFile(ROOT/'dist/0.10.5-prototype/CleverMap-0.10.5-prototype-source.zip') as z:names=set(z.namelist())
 names.update(['tools/package_v0106.py','tools/verify_route_details_icons.py','docs/verification/prototype-0.10.6.md']);names.update(p.relative_to(ROOT).as_posix() for p in BASE.glob('*.py'));names.add('work/route-details-icons-20261117/InspectStepIcon.java')
 files=[ROOT/n for n in sorted(names) if (ROOT/n).is_file()];archive=OUT/'CleverMap-0.10.6-prototype-source.zip'
 with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
  for p in files:z.write(p,p.relative_to(ROOT).as_posix())
 with zipfile.ZipFile(archive) as z:
  for p in files:assert z.read(p.relative_to(ROOT).as_posix())==p.read_bytes()
 summary=dict(version='0.10.6-prototype',code=80,generatedAt=stamp,apkSha256=sha(apk),sourceSha256=sha(archive),sourceFileByteChecks=len(files),jvmTests=390,contracts=audit['contracts'],mainChanged=4,mainUnchanged=119,compiledVectorRenders=20,actualOutputVideos=4,originalRelatedControlsRestored=final['relatedControlsRestored'],savedSummariesRestored=final['savedSummariesRestored'],manualAccepted=False,manualId='6hx2xFQRvW3cHpxr')
 for p in [OUT/'verification-report.json',ROOT/'docs/verification/prototype-0.10.6.json']:p.write_text(json.dumps(summary,indent=2)+'\n',encoding='utf-8')
 links=0
 for p in OUT.rglob('*.html'):
  for n in re.findall(r'(?:src|href)="([^"]+)"',p.read_text(encoding='utf-8')):assert (p.parent/n).is_file(),n;links+=1
 manifest={p.relative_to(OUT).as_posix():sha(p) for p in OUT.rglob('*') if p.is_file() and p.name!='manifest.json'};(OUT/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
 result=dict(**summary,manifestFiles=len(manifest),localHtmlLinks=links,allHashesVerified=True);(BASE/'delivery-audit.json').write_text(json.dumps(result,indent=2)+'\n',encoding='utf-8');print(json.dumps(result,indent=2))
if __name__=='__main__':main()

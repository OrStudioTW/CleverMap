"""Package the conservative height runtime only after exact device restoration and media checks."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import hashlib,html,json,shutil,zipfile
R=Path(__file__).resolve().parents[1];B=R/'work/height-runtime-20261118';D=B/'device';O=R/'dist/0.12.0-prototype'
def load(p):return json.loads(p.read_text(encoding='utf-8-sig'))
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def cp(a,b):b.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(a,b);assert a.read_bytes()==b.read_bytes()
def main():
 assert not (O/'SHA256SUMS.json').exists(),'Completed deliveries are immutable'
 local=load(B/'local-audit.json');final=load(D/'06-final-state.json');restored=load(D/'06-preferences-restored.json');voice=load(D/'voice-audit.json');media=load(D/'media-audit.json');platform=load(D/'03-platform-result.json');export=load(B/'export/audit.json');runtime=load(D/'05-height-runtime-result.json')
 apk=R/'app/build/outputs/apk/debug/app-debug.apk'
 assert local['apkSha256']==sha(apk)==final['metadata']['moduleApkSha256']==load(D/'02-installed.json')['apkSha256']
 assert final['noPendingDeviceRestore'] and final['noActiveMock'] and final['testPackageRemoved'] and not final['metadata']['navigationActive'] and not final['metadata']['helperPresent']
 assert restored['allComparedEqual'] and restored['beforeRestart']==restored['afterRestart'] and runtime['allHeightRemindersRetained']
 assert local['jvm']==dict(tests=444,failures=0,errors=0,skipped=0) and platform['checks']==23
 assert len(voice['completedPairs'])==5 and not voice['observedOwnOverlaps'] and voice['modelAvailableInHost']
 assert len(media['videos'])==3 and all(v['fullDecode'] for v in media['videos'])
 assert export['areas']==484 and export['triangles']==24227 and export['physicalBindings']==0
 assert 'BUILD SUCCESSFUL' in (B/'build-delivery85.log').read_text(encoding='utf-8-sig')
 assert not __import__('re').search(r'height-road|height=\w+ evidence=|reminder=.* STARTED',(D/'06-debug-off-events.log').read_text(encoding='utf-8',errors='replace'))
 stamp=datetime.now(timezone(timedelta(hours=8))).isoformat();counts=restored['afterRestart'];O.mkdir(exist_ok=True)
 report=f'''# 0.12.0：三維道路候選與保守高度判斷接入

{stamp}；code85，已安裝 Nothing A142／Android16／Maps26.46。
APK SHA256 `{sha(apk)}`。

已把484個道路面、24227個可平面查詢三角面及5筆未認證的幾何提示接入APK。同筆GPS座標／高度只留記憶體；導航停止及權限失效清除，診斷遮蔽座標與絕對高度。保留所有同XY可能層級，背景查詢後核對路線generation、定位序號、新鮮度及目前路線。原生高度狀態列呈現資料不足／候選／未知，不把計畫路線當設備所在層。

**目前沒有依高度排除任何提醒。** 實際道路高程轉換、物件誤差、完整候選覆蓋及相機監測車道仍未證實，對應旗標為false；A102未升格為唯一官方綁定。原始24286面中的59個平面投影退化面不作道路高度查詢；局部資料不冒稱全臺或全市覆蓋。核心條件正例的精度／校準是合成測試，不是實體橋上下驗收。

444 JVM全過、0失敗／錯誤／跳過；lint零錯誤、僅既有OldTargetApi；1768 APK、12相容性、9高度資源／DEX檢查與原證書v2通過。新資源使用.dat保留gzip，避免aapt自動解壓改名。既有116個主檔位元相同，AlertEngine、RouteMatcher、RoadAreas、動態定位策略、語音／圖示／膠囊核心及host綁定未修改；沒有重跑無變更的host多版本解析。

手機平台23項合成檢查通過：真實平台高度旗標、同筆座標遮蔽、實際模型載入與同XY多層候選；精度良好的合成讀值仍被模型未知基準擋下。公開建國導航模擬採原有播音設定，實際系統輸出H264/AAC；4候選保留，5 STARTED對5 FINISHED_AUDIO，未觀察自家重疊。Maps程序的模型可用，所有高度結果保留提醒。沒有把mock當物理橋上下真值。

新鮮基線、重啟前後{counts['titleIdentifiedSwitches']}個名稱開關及{counts['savedSummaries']}個保存摘要核對相同。唯讀執行狀態列明確排除。原voice／tone／native sound未更改；暫時ROUTE／VOICE／LOCATION診斷已還原，OFF觀察8秒無新高度／提醒詳細事件；night／rotation／location／power={final['metadata']['power']}依本輪基線保存。助手、測試套件、GPS/network模擬、導航、自有UI／CSV與錄製均已清理。

保留初次缺asset測試、舊副檔名打包、最低API相容性失敗、UI掃描漏底部、助手安裝等候Google上傳詢問等過程證據；後者選擇不要傳送，精確讀回已安裝測試APK後續接，未更動安全設定或上傳程式。這些不列為最終成功測試。

沒有實體橋上下、道路駕駛、Android Auto／BT、使用者聽感或Git發布宣稱。原高度／整體驗證／父任務及使用者專屬人工驗收保持未完成；本次有界實作與驗證分開記錄。
'''
 (R/'docs/verification/prototype-0.12.0.md').write_text(report,encoding='utf-8');(O/'verification-report.md').write_text(report,encoding='utf-8')
 cp(apk,O/'CleverMap-0.12.0-prototype-debug.apk');cp(R/'docs/research/height-runtime-0.12.0.md',O/'research/height-runtime-0.12.0.md')
 for name in ['height-publication-a102-evidence-20261118.md','height-partial-edge-truth-20261118.md']:cp(R/'docs/research'/name,O/'research'/name)
 cp(B/'export/audit.json',O/'research/model-export-audit.json')
 for p in B.iterdir():
  if p.suffix in ['.log','.txt'] or p.name=='local-audit.json':cp(p,O/'verification'/p.name)
 for p in D.iterdir():
  if p.suffix in ['.json','.log','.txt']:cp(p,O/'verification/device'/p.name)
 for p in (R/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):cp(p,O/'verification/jvm'/p.name)
 cp(R/'app/build/reports/lint-results-debug.xml',O/'verification/lint.xml')
 for name in ['04-idle-height-status.png','05-drive84-navigation.png','05-drive84-moving.png','06-restored-height-status.png']:cp(D/name,O/'screenshots'/name)
 videos=[]
 for video in media['videos']:
  cp(D/video['file'],O/'recordings'/video['file']);videos.append(f'<section><h2>{html.escape(video["file"])}</h2><video controls preload="metadata" src="{html.escape(video["file"])}"></video></section>')
 (O/'recordings/watch.html').write_text('<!doctype html><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>0.12.0實際系統輸出</title><style>body{font:17px system-ui;max-width:1000px;margin:30px auto;padding:20px}video{max-width:100%;max-height:80vh}section{margin:30px 0}</style><h1>高度未知仍保留提醒</h1><p>原始設定、公開導航模擬、設定還原與重啟；實際系統輸出，沒有麥克風或合成疊音，不是物理橋上下驗收。</p>'+''.join(videos),encoding='utf-8')
 with zipfile.ZipFile(R/'dist/0.11.2-prototype/CleverMap-0.11.2-prototype-source.zip') as z:names=set(z.namelist())
 names.update(p.relative_to(R).as_posix() for p in (R/'app/src').rglob('*') if p.is_file())
 names.update(['app/build.gradle','tools/prepare_road_height_model.py','tools/road_height_associations.py','tools/verify_i3s_publication.py','tools/VerifyHeightRuntime.java','tools/package_v0120.py','docs/research/height-runtime-0.12.0.md','docs/verification/prototype-0.12.0.md'])
 names.update(p.relative_to(R).as_posix() for p in (R/'work/height-evidence-phase5-20261118/model').iterdir() if p.suffix in ['.json','.bin'])
 names.update(['work/height-evidence-phase5-20261118/provider/aegis-nearby-current.json','work/height-evidence-phase7-20261118/associations-schema4.json','work/height-runtime-20261118/export/audit.json'])
 with zipfile.ZipFile(O/'CleverMap-0.12.0-prototype-source.zip','w',zipfile.ZIP_DEFLATED) as z:
  for name in sorted(names):
   p=R/name
   if p.is_file():z.write(p,name)
 output=dict(local,generatedAt=stamp,devicePlatformChecks=platform['checks'],publicSimulationCandidates=4,completedVoicePairs=5,observedOwnOverlaps=0,deviceRestored=True,settings=counts,videoFiles=len(media['videos']),physicalBridgeAccepted=False,manualAccepted=False)
 (R/'docs/verification/prototype-0.12.0.json').write_text(json.dumps(output,ensure_ascii=False,indent=2),encoding='utf-8');(O/'verification-report.json').write_text(json.dumps(output,ensure_ascii=False,indent=2),encoding='utf-8')
 (O/'preview.html').write_text('''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>CleverMap 0.12.0</title><style>body{font:18px/1.8 system-ui;max-width:900px;margin:40px auto;padding:20px;background:#f5f8fa;color:#17354a}a{color:#12628a}img{max-width:100%;max-height:75vh}li{margin:10px 0}</style><h1>三維道路與保守高度判斷</h1><p>0.12.0 / code85 · 已安裝Nothing A142。已接入實際道路候選查詢；目前證據不足時，仍保留提醒。</p><ul><li><a href="CleverMap-0.12.0-prototype-debug.apk">安裝檔</a> · <a href="CleverMap-0.12.0-prototype-source.zip">原始碼與模型重播來源</a></li><li><a href="verification-report.md">驗證報告</a> · <a href="verification-report.json">驗證結果</a></li><li><a href="research/height-runtime-0.12.0.md">實作內容與使用界線</a></li><li><a href="recordings/watch.html">原始有聲錄影</a></li></ul><p>444項本機測試、23項手機平台檢查；公開模擬5次提醒完成，設定還原後讀回。沒有宣稱實體橋上／橋下真值或啟用高度排除。</p><img src="screenshots/04-idle-height-status.png" alt="原生高度狀態"><img src="screenshots/05-drive84-moving.png" alt="85版本公開導航模擬"></html>''',encoding='utf-8')
 manifest={p.relative_to(O).as_posix():dict(bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(O.rglob('*')) if p.is_file()}
 (O/'SHA256SUMS.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2),encoding='utf-8')
 result=dict(path=str(O),manifestEntries=len(manifest),apkSha256=sha(apk),sourceSha256=sha(O/'CleverMap-0.12.0-prototype-source.zip'))
 (B/'package-result.json').write_text(json.dumps(result,indent=2),encoding='utf-8');print(json.dumps(result))
if __name__=='__main__':main()

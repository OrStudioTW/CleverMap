"""Bounded quiet-navigation speech repair and decoded public road research delivery."""
from pathlib import Path
import json,hashlib,shutil,zipfile,re,html,xml.etree.ElementTree as ET
from datetime import datetime,timezone,timedelta
R=Path(__file__).resolve().parents[1];B=R/'work/voice-height-continuation-20261118';D=B/'device';O=R/'dist/0.11.1-prototype'
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
def cp(a,b):b.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(a,b);assert a.read_bytes()==b.read_bytes()
def main():
 apk=R/'app/build/outputs/apk/debug/app-debug.apk';final=load(D/'08-final-state.json');restored=load(D/'08-preferences-restored.json');voice=load(D/'voice-audit.json');media=load(D/'media-audit.json');walk=load(D/'06-walk83-result.json')
 assert final['metadata']['moduleApkSha256']==sha(apk)==load(D/'02-installed.json')['apkSha256']
 for k in ['preferencesRestored','restartReadback','helperAbsent','heightObserverAbsent','navigationStopped','recordersStopped','uiTemporaryRemoved']:assert final[k],k
 assert restored['allComparedEqual'] and restored['nativeSoundNeverEdited'] and walk['noOwnStarted'] and walk['knownNativeSound']
 assert [len(voice[k]['completedPairs']) for k in ['04-drive83','05-scooter83']]==[6,4]
 assert all(v['fullDecode'] for v in media['videos']) and len(media['videos'])==6
 suites=[ET.parse(p).getroot() for p in (R/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')];counts={k:sum(int(s.get(k,0)) for s in suites) for k in ['tests','failures','errors','skipped']}
 assert counts==dict(tests=403,failures=0,errors=0,skipped=0),counts
 issues=ET.parse(R/'app/build/reports/lint-results-debug.xml').getroot().findall('issue');assert not any(i.get('severity') in ['Error','Fatal'] for i in issues)
 assert 'BUILD SUCCESSFUL' in (B/'build83-retry.log').read_text(encoding='utf-8-sig')
 for v in ['26.44','26.45','26.46']:assert (B/f'research/contract-{v}.log').read_text(encoding='utf-8-sig').startswith('PASS 1124')
 assert 'PASS 1696 APK packaging assertions' in (B/'apk83-final-checks.txt').read_text(encoding='utf-8-sig')
 assert 'PASS 12 compatibility APK assertions' in (B/'compatibility83-final-checks.txt').read_text(encoding='utf-8-sig')
 sig=(B/'signature83-final.txt').read_text(encoding='utf-8-sig');assert 'v2): true' in sig and '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in sig
 prior=R/'dist/0.11.0-prototype';assert sha(prior/'CleverMap-0.11.0-prototype-debug.apk')=='8e93785ea0a0865d00a043931c24155ee3cda8a60c131c0c168fb9e5d9a657e8'
 assert sha(prior/'CleverMap-0.11.0-prototype-source.zip')=='28f623b8904206b48f44ab4dae1249d9a98cb6ac2f9d4efd67b4031264353d08'
 with zipfile.ZipFile(prior/'CleverMap-0.11.0-prototype-source.zip') as z:
  oldnames=z.namelist();mainnames=[n for n in oldnames if n.startswith('app/src/main/')];changed=[n for n in mainnames if z.read(n)!=(R/n).read_bytes()]
 assert set(changed)=={'app/src/main/assets/host-semantics.dat',*[f'app/src/main/java/tw/orstudio/clevermap/{n}.java' for n in ['AlertEngine','ModuleEntry','NativeAlertHost']]},changed
 stamp=datetime.now(timezone(timedelta(hours=8))).isoformat();O.mkdir(parents=True,exist_ok=True)
 report=f'''# 0.11.1 安靜導航語音啟動修正

{stamp}；code83，已安裝Nothing A142 / Android16 / Maps26.46，APK SHA256 `{sha(apk)}`。

修正前0.11.0相同公開建國路段有4個候選，48秒靜止觀察及讀取期間仍UNKNOWN、零原生提交與零提醒啟動。程式只等原生submit/admission取得服務，安靜導航無法啟動。修正從原生聲音控制器已登記的服務監聽器取得受核對的服務；有效聲音狀態仍讀原生c()，沒有用已保存模式代替即時模式，沒有改寫靜音。

修正後兩車種均在零原生語音submit時取得服務並完成自己的播音；開車4候選、6組STARTED→FINISHED_AUDIO，機車初始3候選（移動後重算2）、4組完成。開車第一正例00:58:14.078→00:58:16.290；機車第一完成01:01:28.288。皆為原生MINIMAL下的SINGLE，沒有另啟TTS。開始導航前短暫UNMUTED時active=false；尚未取得時UNKNOWN仍保守OFF。此次沒有實測UNMUTED混合播音或實體車載。

兩車種各32秒靜止及135秒50km/h公開路線模擬；機車重算及既有取消/恢復保留原始日誌，不把嘗試次數等同完成次數。核對到的自身播音事件沒有互相重疊。實際系統輸出錄影非麥克風、無合成疊音；平均音量開車-24.2dB、機車-25.7dB，事件完成與非靜音媒體共同構成工程正例，不代替人耳或物理路測。

步行：原生聲音實際UNMUTED、工具聲音模式MIXED，實際交通modeOTHER，零執法候選及零自身STARTED，排除舊測試因UNKNOWN而安靜的混淆。初次驗證器錯誤要求步行也為MINIMAL，已保留失敗並對原始紀錄重新核對；原生c()在不允許多聲音模式的情境會回傳UNMUTED，不能用已存汽車模式替代。交通/單車預覽沿用82既有證據，本輪沒有重跑。汽車＋重機聯集與機車分類來源維持82實作。

403 JVM（5新增）0fail/0skip，三個實際Maps各1124合約/獨立DEX核對，1696 APK+12相容性檢查，lint0錯誤（既有OldTargetApi警告），v2原簽章。一次既有AegisTransport connectionDelimited本機測試逾時已保留，完整重跑403通過；首次GenerateHostSymbols參數/HashSet別名錯誤亦保留。對82正式main4檔修改、121檔位元相同；圖稿、定位、車種篩選及語音策略未改。

設定還原：{restored['afterRestart']['titleIdentifiedSwitches']}個名稱開關、{restored['afterRestart']['savedSummaries']}個保存摘要，還原前後及重啟讀回完全相同，原生聲音/音量未修改。原night/rotation/location/power及APK核對；GPS/network mock移除，助手/導航/錄製/自有XML/CSV清理。新一輪基線來自當日82，沒有借前日偏好。初次鎖定入口失敗、助手選擇性Play Protect上傳詢問造成安裝逾時、過早啟動安裝斷言及導航UiAutomator讀取失敗保留，未列為功能通過。

三維道路：已解碼24索引節點、5葉、39物件、2376三角面；同XY模型例4.46m/11.90m，差7.44m。另原始GLB16物件按AREAID核對，數值一致，但I3S的EGM96標籤與ECEF反算高度間仍有待查矛盾。ELSOURCE0及缺ELDEF/ELMDATE不能推定模型誤差；PLMDATE不是高程年月。手機此前實測68%垂直精度中位31m，不能據此可靠排除橋上/下。**高度自動判斷尚未接入，原height/整體verification保持OPEN；本人驗收仍待本人。**

研究詳見research/voice-bootstrap-3d-roads-20261118.md；可旋轉模型research/roads.html；錄影recordings/watch.html。本次無physical road/bridge、Android Auto、BT、人耳或Git發佈宣稱。82及以前交付未覆寫。
'''
 (R/'docs/verification/prototype-0.11.1.md').write_text(report,encoding='utf-8');(O/'verification-report.md').write_text(report,encoding='utf-8')
 cp(apk,O/'CleverMap-0.11.1-prototype-debug.apk')
 cp(R/'docs/research/voice-bootstrap-3d-roads-20261118.md',O/'research/voice-bootstrap-3d-roads-20261118.md')
 for n in ['roads.html','decoded-features.json','two-level-examples.json','independent-glb-check.json','official-road-attributes.pdf','download-manifest.json','source-provenance.json','i3s-format-spec.md']:cp(B/'height'/n,O/'research'/n)
 for p in B.glob('*.log'):cp(p,O/'verification'/p.name)
 for n in ['apk83-final-checks.txt','compatibility83-final-checks.txt','signature83-final.txt','manifest83.txt']:cp(B/n,O/'verification'/n)
 for p in (B/'research').glob('contract-*.log'):cp(p,O/'verification'/p.name)
 for p in (R/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):cp(p,O/'verification/jvm'/p.name)
 cp(R/'app/build/reports/lint-results-debug.xml',O/'verification/lint.xml')
 for p in D.glob('*'):
  if p.suffix in ['.json','.log','.txt']:cp(p,O/'verification/device'/p.name)
 for name in ['01-original-root','02-quiet82-navigation','04-drive83-quiet-navigation','04-drive83-moving-navigation','05-scooter83-quiet-navigation','05-scooter83-moving-navigation','06-walk83-quiet-navigation','08-restored-root']:cp(D/(name+'.png'),O/'screenshots'/(name+'.png'))
 videos=[]
 for v in media['videos']:
  cp(D/v['file'],O/'recordings'/v['file']);videos.append(f'<section><h2>{html.escape(v["file"])}</h2><video controls preload="metadata" src="{v["file"]}"></video><p>{v["durationSeconds"]:.1f}秒 · H264/AAC · 實際系統音訊輸出</p></section>')
 (O/'recordings/watch.html').write_text('<!doctype html><meta charset="utf-8"><title>0.11.1 實際輸出錄影</title><style>body{background:#11212f;color:#dbe6ee;font:16px system-ui;max-width:1000px;margin:30px auto;padding:20px}video{max-width:100%;max-height:75vh}section{margin:35px 0}</style><h1>0.11.1 原始錄影</h1><p>02為修正前；04開車、05機車為修正後；06步行停用；01/08為設定基線與還原。無麥克風或合成疊音。</p>'+''.join(videos),encoding='utf-8')
 names=set(oldnames);names.update(p.relative_to(R).as_posix() for p in (R/'app/src').rglob('*') if p.is_file());names.update(['app/build.gradle','tools/ContractRequests.java','tools/package_v0111.py','docs/verification/prototype-0.11.1.md','docs/research/voice-bootstrap-3d-roads-20261118.md'])
 names.update(p.relative_to(R).as_posix() for p in B.rglob('*') if p.suffix in ['.py','.java'] and '__pycache__' not in p.parts)
 files=[R/n for n in sorted(names) if (R/n).is_file()];archive=O/'CleverMap-0.11.1-prototype-source.zip'
 with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
  for p in files:z.write(p,p.relative_to(R).as_posix())
 with zipfile.ZipFile(archive) as z:
  for p in files:assert z.read(p.relative_to(R).as_posix())==p.read_bytes()
 summary=dict(version='0.11.1-prototype',code=83,generatedAt=stamp,apkSha256=sha(apk),sourceSha256=sha(archive),sourceFiles=len(files),jvm=counts,contractsEach=1124,apkChecks=1696,compatibilityChecks=12,mainChanged=changed,mainByteEqual=121,driveCompleted=6,scooterCompleted=4,walkDisabledWithKnownSound=True,realOutputVideos=len(media['videos']),settingsRestored=restored['afterRestart'],heightImplemented=False,heightFeatures=39,heightTriangles=2376,manualAccepted=False)
 (O/'verification-report.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf-8');(R/'docs/verification/prototype-0.11.1.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf-8')
 (O/'preview.html').write_text('''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>CleverMap 0.11.1</title><style>body{font:17px system-ui;background:#eef3f6;color:#183143;max-width:950px;margin:35px auto;padding:20px;line-height:1.8}section{background:white;padding:24px;border-radius:16px;margin:24px 0}a{color:#126395;margin-right:20px}.pending{border-left:5px solid #c68c30}</style><h1>安靜導航，也能啟動提醒</h1><p>CleverMap 0.11.1 · code83 · 已安裝 Nothing A142</p><p><a href="CleverMap-0.11.1-prototype-debug.apk">APK</a><a href="CleverMap-0.11.1-prototype-source.zip">原始碼</a><a href="verification-report.md">驗證報告</a></p><section><h2>已修正並取得播音正例</h2><p>修正前等待原生語音工作，服務未取得而持續未知；修正後從原生監聽器取得服務，保留 Maps 原有聲音模式與優先權。</p><p>開車 6 組、機車 4 組播音開始與完成。步行在聲音已知時仍停用。均為公開路線模擬，實際系統輸出錄影。</p><a href="recordings/watch.html">查看錄影</a></section><section class="pending"><h2>上下道路面已解碼，設備判斷仍待驗證</h2><p>39 個道路物件、2,376 個三角面；同位置可讀到約 7.44 公尺模型高差。高度基準、道路品質及設備精度尚不足以自動排除警報。</p><a href="research/roads.html">旋轉檢視真實模型</a><a href="research/voice-bootstrap-3d-roads-20261118.md">研究與待解問題</a></section><section><h2>檢查與還原</h2><p>403 項測試、三個 Maps 版本相容檢查通過。設定及重啟讀回相同，助手與模擬定位已清理。實體橋上／橋下、車載與本人驗收尚未完成。</p></section></html>''',encoding='utf-8')
 manifest={p.relative_to(O).as_posix():sha(p) for p in O.rglob('*') if p.is_file() and p.name!='SHA256SUMS.json'};(O/'SHA256SUMS.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2),encoding='utf-8')
 print(json.dumps(summary,ensure_ascii=True))
if __name__=='__main__':main()

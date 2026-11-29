"""Bounded height metadata integration delivery. No claim of physical road-level classification."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import hashlib,json,zipfile,shutil,html
R=Path(__file__).resolve().parents[1];B=R/'work/height-integration-20261118';D=B/'device';O=R/'dist/0.11.2-prototype'
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
def cp(a,b):
 b.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(a,b);assert a.read_bytes()==b.read_bytes()
def main():
 assert not (O/'SHA256SUMS.json').exists(),'Completed deliveries are immutable'
 a=load(B/'local-audit.json');f=load(D/'06-final-state.json');settings=load(D/'06-preferences-restored.json');drive=load(D/'05-drive84-result.json');voice=load(D/'voice-audit.json');media=load(D/'media-audit.json');identity=load(B/'research/identity-audit.json');platform=load(D/'03-platform-result.json')
 apk=R/'app/build/outputs/apk/debug/app-debug.apk'
 assert a['apkSha256']==sha(apk)==f['metadata']['moduleApkSha256']==load(D/'02-installed.json')['apkSha256']
 assert f['noPendingDeviceRestore'] and f['noActiveMock'] and f['testPackageRemoved'] and not f['metadata']['navigationActive'] and not f['metadata']['helperPresent']
 assert settings['allComparedEqual'] and settings['nativeSoundNeverEdited'] and settings['beforeRestart']==settings['afterRestart']
 assert a['jvm']==dict(tests=417,failures=0,errors=0,skipped=0) and len(voice['completedPairs'])==drive['ownFinished']==5 and not voice['observedOwnOverlaps']
 assert len(media['videos'])==3 and all(v['fullDecode'] for v in media['videos']) and platform['checks']==16
 assert len(identity['joinedAreas'])==16 and identity['allAttributesEqual'] and identity['externalCameraBindings']==0 and not identity['actualVerticalDatumVerified']
 assert 'BUILD SUCCESSFUL' in (B/'lint-final84.log').read_text(encoding='utf-8-sig')
 O.mkdir(exist_ok=True);stamp=datetime.now(timezone(timedelta(hours=8))).isoformat()
 restored=settings['afterRestart']
 report=f'''# 0.11.2：高度證據第一階段接入

{stamp}；code84，已安裝 Nothing A142／Android16／Maps26.46。
APK SHA-256 `{sha(apk)}`。

已將既有GPS回呼中的橢球高、MSL高及各自68%精度分開接入，新增原生唯讀「高度判斷狀態」。不增加定位請求；重複／舊序／過期／改道回呼不會成為新的高度證據，當前缺高度不沿用上一筆。絕對高度不寫入設定或診斷紀錄。原有動態定位策略、路線候選、道路身分比對、車種、圖示、膠囊、區間及播音演算法位元相同。

417 JVM全過、0失敗／錯誤／跳過；1704 APK與12相容性套件檢查通過；lint0錯誤、1項既有OldTargetApi；v2原簽章相同。正式main相對83為7修改／1新增／118位元相同。原生Maps契約及語意資產未改，沿用83三版各1124證據，本輪沒有重跑並冒稱新證據。

Android16真實平台API的16項檢查通過，使用合成Location物件驗證欄位旗標與分離精度、缺值、負高度、非有限值、遮蔽絕對高度，以及原請求節奏；不發GPS要求、不代表實地高度正例。測試入口首次被建置工具改回預設runner的失敗與修正保留在verification；只重建測試套件，正式APK未改。

公開建國路線32秒起點等待＋110秒50km/h模擬：{drive['heightRecords']}筆高度診斷，狀態{', '.join(drive['heightStates'])}，測試助手未提供高度。4個執法候選保留；5組自有播報STARTED→FINISHED_AUDIO完整配對，觀察到的自有重疊0。實際系統輸出平均{voice['meanDb']}dB、峰值{voice['peakDb']}dB，沒有麥克風或合成疊音。本輪未改Maps聲音／音量／播音偏好；不以錄音能量替代本人聽感。

原生高度狀態列已截圖確認。第一次底部設定掃描未讀到既有狀態列，後續完整讀取及畫面確認通過；原始失敗保留。測試助手首次安裝遇到Play安全防護詢問是否上傳，選擇「不要傳送」；安裝命令逾時後先讀回相同APK雜湊再沿用，沒有停用防護或重複安裝。

已還原{restored['titleIdentifiedSwitches']}個名稱開關、{restored['savedSummaries']}個保存摘要，重啟前後相同。排除僅讀的執行狀態列；新高度狀態不是保存偏好。ROUTE／VOICE／LOCATION原值已還原，debugOFF觀察8秒；原night／rotation／location／power={f['metadata']['power']}保存（本輪新鮮基線，不套用舊power0）。助手、測試套件、GPS/network模擬、導航及自有XML/CSV／錄製已清理。3部H264/AAC原片完整解碼。

三維道路實際基準與相機綁定仍未證實。重新連線官方原始metadata，服務version={identity['serviceVersion']}，內容雜湊與前次相同；格式版本1.8不能代替發布版。新核對工具直接讀GLB二進位：16/16個AREAID與39個I3S面中的對應物件、全部公開屬性一致；39面含106個不同LINEID token、每面1～14個。這是本批模型的對應證據，不是神盾／Maps／OSM身分或跨更新穩定性保證。跨神盾綁定接受0。

I3S宣告EGM96仍不等於物理基準已校準；原GLB/ECEF與I3S數值一致也不是獨立真值。缺ELDEF/ELMDATE/MMDATE與物件誤差，不能套用網格間距、泛稱精度或PLMDATE。本版不依高度排除任何提醒。完整研究見research/height-evidence-integration-20261118.md；原height與整體verification保持OPEN，本人項獨立由本人驗收。

沒有實體橋上下、道路駕駛、Android Auto、BT、本人聽感或Git發布宣稱。83及以前交付未覆寫。
'''
 (R/'docs/verification/prototype-0.11.2.md').write_text(report,encoding='utf-8');(O/'verification-report.md').write_text(report,encoding='utf-8')
 cp(apk,O/'CleverMap-0.11.2-prototype-debug.apk')
 cp(R/'docs/research/height-evidence-integration-20261118.md',O/'research/height-evidence-integration-20261118.md')
 cp(R/'tools/verify_road_height_identity.py',O/'research/verify_road_height_identity.py')
 for n in ['decoded-features.json','independent-road.glb']:cp(R/'work/height-datum-fusion-20261118/inputs/model'/n,O/'research/model'/n)
 for n in ['identity-audit.json','identity-rejections.json','taipei-layer-current.json']:cp(B/'research'/n,O/'research'/n)
 for p in B.glob('*.log'):cp(p,O/'verification'/p.name)
 for n in ['local-audit.json','apk84-checks.txt','compatibility84-checks.txt','signature84.txt','manifest84.txt']:cp(B/n,O/'verification'/n)
 for p in (R/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):cp(p,O/'verification/jvm'/p.name)
 cp(R/'app/build/reports/lint-results-debug.xml',O/'verification/lint.xml')
 for p in D.iterdir():
  if p.suffix in ['.json','.log','.txt']:cp(p,O/'verification/device'/p.name)
 for n in ['04-idle-height-status.png','05-drive84-navigation.png','05-drive84-moving.png','06-restored-height-status.png']:cp(D/n,O/'screenshots'/n)
 videos=[]
 for v in media['videos']:
  cp(D/v['file'],O/'recordings'/v['file']);videos.append(f'<section><h2>{html.escape(v["file"])}</h2><video controls preload="metadata" src="{v["file"]}"></video><p>{v["durationSeconds"]:.1f}秒 · H264/AAC · 實際系統輸出</p></section>')
 (O/'recordings/watch.html').write_text('<!doctype html><meta charset="utf-8"><title>0.11.2 原始錄影</title><style>body{font:17px system-ui;max-width:1000px;margin:30px auto;padding:20px}video{max-width:100%;max-height:80vh}section{margin:35px 0}</style><h1>高度不足仍保留提醒</h1><p>01原設定、05公開路線模擬、06還原與重啟；實際系統輸出，無麥克風或合成疊音。不是實體橋上下驗證。</p>'+''.join(videos),encoding='utf-8')
 with zipfile.ZipFile(R/'dist/0.11.1-prototype/CleverMap-0.11.1-prototype-source.zip') as old:names=set(old.namelist())
 names.update(p.relative_to(R).as_posix() for p in (R/'app/src').rglob('*') if p.is_file())
 names.update(['app/build.gradle','tools/package_v0112.py','tools/verify_road_height_identity.py','docs/research/height-evidence-integration-20261118.md','docs/verification/prototype-0.11.2.md'])
 names.update(p.relative_to(R).as_posix() for p in B.rglob('*.py') if '__pycache__' not in p.parts)
 names.update(['work/height-datum-fusion-20261118/inputs/model/'+n for n in ['decoded-features.json','independent-road.glb']]);names.add('work/height-integration-20261118/research/taipei-layer-current.json')
 files=[R/n for n in sorted(names) if (R/n).is_file()];archive=O/'CleverMap-0.11.2-prototype-source.zip'
 with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
  for p in files:z.write(p,p.relative_to(R).as_posix())
 with zipfile.ZipFile(archive) as z:
  for p in files:assert z.read(p.relative_to(R).as_posix())==p.read_bytes()
 summary=dict(version='0.11.2-prototype',code=84,generatedAt=stamp,apkSha256=sha(apk),sourceSha256=sha(archive),sourceFiles=len(files),local=a,platform=platform,drive=drive,voice=voice,settingsRestored=restored,media=media,heightMetadataIntegrated=True,heightClassifierEnabled=False,actualRoadDatumVerified=False,cameraModelBindingVerified=False,manualAccepted=False)
 (R/'docs/verification/prototype-0.11.2.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf-8');(O/'verification-report.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2),encoding='utf-8')
 (O/'preview.html').write_text('''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>CleverMap 0.11.2</title><style>body{font:17px system-ui;line-height:1.8;background:#eef3f6;color:#183143;max-width:950px;margin:30px auto;padding:20px}section{background:white;border-radius:14px;padding:24px;margin:24px 0}a{color:#126395;margin-right:20px}img{max-width:100%;max-height:650px}.pending{border-left:5px solid #bd8334}</style><h1>高度證據開始接入</h1><p>CleverMap 0.11.2 · code84 · 已安裝 Nothing A142</p><p><a href="CleverMap-0.11.2-prototype-debug.apk">APK</a><a href="CleverMap-0.11.2-prototype-source.zip">原始碼</a><a href="verification-report.md">驗證報告</a></p><section><h2>已接入設備高度與原生狀態</h2><p>沿用現有定位流程，分開處理設備高度與精度。缺資料、過期與模擬定位不當作橋層證據，不依高度排除提醒。</p><img src="screenshots/04-idle-height-status.png" alt="原生高度判斷狀態"></section><section><h2>公開路線保留提醒</h2><p>4 個執法候選保留，5 組播報開始與完成；139 筆高度診斷維持未知／模擬。417 項測試及16項平台檢查通過，設定已還原並重啟核對。</p><a href="recordings/watch.html">實際輸出錄影</a></section><section class="pending"><h2>實際基準與相機道路身分仍待確認</h2><p>16個模型道路面在兩種格式中身分與屬性一致，但沒有跨相機資料來源的綁定。實際道路高程基準、物件誤差與實體橋上下尚未驗證，因此沒有啟用高度分類排除。</p><a href="research/height-evidence-integration-20261118.md">研究與下一階段條件</a></section></html>''',encoding='utf-8')
 (O/'SHA256SUMS.json').write_text(json.dumps({p.relative_to(O).as_posix():sha(p) for p in O.rglob('*') if p.is_file() and p.name!='SHA256SUMS.json'},ensure_ascii=False,indent=2),encoding='utf-8')
 print(json.dumps({k:summary[k] for k in ['version','code','apkSha256','sourceSha256','sourceFiles','heightClassifierEnabled']}))
if __name__=='__main__':main()

"""Package motor-mode/profile implementation; device-height discrimination remains pending."""
from pathlib import Path
from datetime import datetime, timezone, timedelta
import hashlib,json,shutil,zipfile,re,html,xml.etree.ElementTree as ET

ROOT=Path(__file__).resolve().parents[1]
BASE=ROOT/'work/travel-modes-height-20261117'
OUT=ROOT/'dist/0.11.0-prototype'
APK=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def copy(a,b):
    b.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(a,b)
    assert a.read_bytes()==b.read_bytes()
def main():
    load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
    final=load(BASE/'device/08-final-state.json');restored=load(BASE/'device/08-preferences-restored.json')
    tabs=load(BASE/'device/05-mode-tabs-results.json');nav=load(BASE/'device/07-navigation-results.json')
    height=load(BASE/'device/03-real-height.json');media=load(BASE/'device/media-audit.json')
    assert final['preferencesRestored'] and final['restartReadback'] and final['helperAbsent'] and final['heightObserverAbsent']
    assert final['navigationStopped'] and final['recordersStopped'] and final['uiTemporaryRemoved'] and final['powerRestored']=='0'
    assert final['metadata']['moduleApkSha256']==sha(APK)
    assert len(tabs['phases'])==7 and load(BASE/'device/05-mode-tabs-complete.json')['allAssertions']
    assert [p['name'] for p in nav['phases']]==['motorcycle','walk'] and all(p['nativeNavigationService'] and p['modeObserved'] for p in nav['phases'])
    assert len(height['samples'])==66 and height['mocksRejected']==0 and height['released'] and not height['coordinatesReadOrStored']
    assert len(media['videos'])==7 and all(v['fullDecode'] for v in media['videos'])
    assert 'BUILD SUCCESSFUL' in (BASE/'build-code82-delivery.log').read_text(encoding='utf-8-sig')
    sig=(BASE/'apksigner-code82.txt').read_text(encoding='utf-8-sig')
    assert 'v2): true' in sig and '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in sig
    tests=failures=errors=skipped=0
    for p in (ROOT/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):
        suite=ET.parse(p).getroot()
        tests+=int(suite.get('tests',0));failures+=int(suite.get('failures',0));errors+=int(suite.get('errors',0));skipped+=int(suite.get('skipped',0))
    assert tests==398 and failures==errors==skipped==0
    issues=ET.parse(ROOT/'app/build/reports/lint-results-debug.xml').getroot().findall('issue')
    assert not any(i.get('severity') in ['Error','Fatal'] for i in issues)
    assert [i.get('id') for i in issues if i.get('severity')=='Warning']==['OldTargetApi']
    contracts={}
    for version in ['26.44','26.45','26.46']:
        log=(BASE/f'contracts-delivery-{version}.log').read_text(encoding='utf-8-sig')
        match=re.match(r'PASS (\d+) cross-version production/DEX assertions',log)
        assert match,version
        contracts[version]=int(match.group(1))
    for file,expected in [('apk-checks-final.txt','PASS 1692 APK packaging assertions'),('compatibility-apk.txt','PASS 12 compatibility APK assertions')]:
        assert expected in (BASE/file).read_text(encoding='utf-8-sig')
    previous=ROOT/'dist/0.10.7-prototype'
    assert sha(previous/'CleverMap-0.10.7-prototype-debug.apk')=='6aad70cce8d366d3cda0dba1eb1bd9e58836f342dc606d67a6a73507012f0014'
    assert sha(previous/'CleverMap-0.10.7-prototype-source.zip')=='e0157b38b05e83dab2fcb338737836d7fd4a86f6d5b3040de77eebb27e2680e0'
    before=BASE/'source-before';current=ROOT/'app/src/main'
    old={p.relative_to(before).as_posix():p for p in before.rglob('*') if p.is_file()}
    new={p.relative_to(current).as_posix():p for p in current.rglob('*') if p.is_file()}
    changed=[n for n in old if n in new and old[n].read_bytes()!=new[n].read_bytes()]
    added=sorted(set(new)-set(old));removed=sorted(set(old)-set(new))
    assert not removed
    assert set(changed)=={'assets/host-semantics.dat',*[f'java/tw/orstudio/clevermap/{n}.java' for n in ['Host','MapHost','RouteEngine','CameraRepository','NativeUi']]},changed
    assert set(added)=={f'java/tw/orstudio/clevermap/{n}.java' for n in ['TravelMode','VehicleProfiles']},added
    with zipfile.ZipFile(APK) as z:
        for p in (current/'assets').rglob('*'):
            if p.is_file():assert z.read('assets/'+p.relative_to(current/'assets').as_posix())==p.read_bytes()
    stamp=datetime.now(timezone(timedelta(hours=8))).isoformat()
    OUT.mkdir(parents=True,exist_ok=True)
    report=f'''# 0.11.0 交通模式與神盾車種對應

{stamp}。code82／0.11.0-prototype；已實裝Nothing A142／Android16／Maps26.46，裝置APK精確讀回一致。
APK SHA-256 `{sha(APK)}`。

已接入「開車／機車」交通模式判斷；步行、大眾運輸、單車、其他或無可識別模式時停用執法顯示與候選管線。預覽從同一選定trip讀模式，導航核對路線清單與所選路線；模式、表面或幾何切換使舊非同步工作失效。地圖、路線明細、膠囊、語音及區間共用候選，車載另核對實際導航模式。原生交通模式、速度圓、資料與偏好不被寫入。

依使用者本次明確選擇，開車使用神盾汽車＋重機聯集，機車使用神盾機車條件。四種神盾模式由編譯XML、點擊回呼、模式保存及Q1篩選函式逐一確認。c/b/m不與相機類型d／地址p混淆；未知／缺資料／更新交錯保留來源候選，官方資料不套神盾分類。區間起終點繼承同一來源車種條件。

本內建快照6309列／6313映射點：開車聯集保留6313，機車保留5304／排除1009。這是車種規則單獨結果，路線、方向、開關及原道路比對仍接續判斷；沒有刪除原資料。

**第3項依設備高度判斷高架上下尚未完成。** 已實際讀取官方公開三維道路服務、臺北原始道路I3S資料與3D Tiles索引。另在授權後以獨立觀測器量測90秒：66筆非mock真實GPS，垂直精度68%估計25.4～63.2公尺、中位數31.0公尺；MSL轉換後精度並未改善。觀測器不呼叫經緯度getter，已釋放自有1000ms請求並移除。本輪缺實際橋上橋下移動與地面真值；模型面解碼、同位置多層綁定、垂直基準與現場校準尚待完成。官方也指出部分橋下遮蔽路段僅供參考。沒有加入固定海拔門檻或把既有RoadAreas當作設備高度功能；完整來源與下一步在高度研究文件。

驗證：本次398 JVM測試／0失敗／0錯誤／0跳過（390既有＋8新增，含真值表多組斷言）；三份實際Maps樣本獨立DEX／正式解析各{contracts['26.44']}/{contracts['26.45']}/{contracts['26.46']}項；1692 APK封裝＋12相容性斷言；lint0錯誤、1項既有OldTargetApi；v2且原debug簽章相同。正式來源比81：6檔修改、2檔新增、{len(old)-len(changed)}檔不變。全部圖稿、神盾／官方／OSM資料、定位、聲音排程與設定來源保持原位元；僅必要語意資產改動以支援新模式契約。

初次建置受本機程序連線限制，允許後修正Stream.toList對Android32不相容問題；另直接請求原始trip protobuf角色在兩新版未解析，已改採宿主既有selected-trip正式模式getter，最終三版全過。上述失敗／中間證據保留，不作通過宣稱。

實際手機：固定公開建國路線，同PID29993原生分頁七階段：開車4候選/4自有handle，機車3/3，大眾運輸/步行/單車皆0，返回開車4/4→步行0；原生selected狀態、事件與畫面互核。另固定公開座標靜止mock導航：Drive4、TWO_WHEELER3、Walking OTHER無候選，實際導航服務/事件及畫面確認。開車膠囊、50速限及公告圖示保留，所有原始H264/AAC錄影共7支完整解碼，音訊為實際裝置輸出、無麥克風或合成覆蓋。

06初輪在取得開車實錄與候選後，UIAutomator等待idle失敗中止；原件保留，07改用實際導航服務、正式事件及畫面補驗機車/步行，不重複宣稱06三模式全過。首次冷語意解析233216ms、四能力皆true；前兩次入口等待不足保留，之後快取啟動138ms。兩種條件不同，不宣稱固定啟動效能。

還原：{restored['afterRestart']['titleIdentifiedSwitches']}個以名稱辨識的開關、{restored['afterRestart']['savedSummaries']}個可保存摘要在還原前後及重啟後逐項相同；同名警報列原始pages保留且本輪未編輯。排除的唯讀狀態列明列於08-preferences-restored.json。五個暫時除錯開關恢復原false；nightyes/rotation0,0/locationtrue/power0相同；mockGPS/network最後override事件均removed，無active mocksection；助手、量測器、導航、錄影server及自有UI XML清理，裝置留正式82。

限制：這輪靜止導航nativeSound為UNKNOWN，未取得新車種語音實際播出正例，不以沒有聲音當成語音排除通過；候選已共用至原AlertEngine，聲音排程來源未改。宿主頁籤點下到新MapState的短暫畫面未逐幀量測，不宣稱零幀殘留。未做真實道路、實體橋上橋下、車載、BT或人耳/人工驗收；沒有Git發布。

原父6hx2x9Q3VcrCc6Rr與獨立人工6hx2xFQRvW3cHpxr維持OPEN；人工僅使用者可勾。任務與續接checkpoint：work/tracking-travel-modes-height.json。0.10.7及更早交付雜湊核對未變。
'''
    for p in [OUT/'verification-report.md',ROOT/'docs/verification/prototype-0.11.0.md']:p.write_text(report,encoding='utf-8')
    copy(APK,OUT/'CleverMap-0.11.0-prototype-debug.apk')
    for name in ['aegis-vehicle-profiles-20261117.md','maps-travel-mode-contracts-20261117.md','device-height-road-level-20261117.md']:
        copy(ROOT/'docs/research'/name,OUT/'research'/name)
    for file in ['build-code82-delivery.log','semantic-generate.log','apksigner-code82.txt','apk-checks-final.txt','compatibility-apk.txt','profile-audit.txt']:
        copy(BASE/file,OUT/'verification'/file)
    for version in contracts:copy(BASE/f'contracts-delivery-{version}.log',OUT/'verification'/f'contracts-{version}.log')
    for p in (ROOT/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):copy(p,OUT/'verification/jvm'/p.name)
    copy(ROOT/'app/build/reports/lint-results-debug.xml',OUT/'verification/lint.xml')
    for name in ['03-real-height.json','03-height-cleanup.json','05-mode-tabs-results.json','05-mode-tabs-complete.json','06-navigation-cleanup.json','07-navigation-results.json','07-navigation-complete.json','07-navigation-cleanup.json','08-preferences-restored.json','08-final-state.json','media-audit.json']:
        copy(BASE/'device'/name,OUT/'verification/device'/name)
    for name in ['05-mode-tabs-events.log','06-navigation-events.log','07-navigation-events.log']:
        copy(BASE/'device'/name,OUT/'verification/device'/name)
    for name in ['05-drive.png','05-motorcycle.png','05-transit.png','05-walk.png','05-bicycle.png','05-drive-return.png','05-walk-return.png','06-drive.png','07-motorcycle.png','07-walk.png','03-real-height-results.png','08-restored-root.png']:
        copy(BASE/'device'/name,OUT/'screenshots'/name)
    titles={
        '01-original-settings-with-audio.mp4':'原設定基線',
        '03-real-height-with-audio.mp4':'真實高度量測；非mock，無經緯度',
        '04-initial-public-preview-with-audio.mp4':'初始公開預覽；沒有候選的路線',
        '05-five-mode-tab-switches-with-audio.mp4':'五模式及來回切換；七階段',
        '06-driving-motorcycle-walking-navigation-with-audio.mp4':'開車導航正例；初輪UI結構讀取中止，未完成三模式',
        '07-navigation-modes-with-audio.mp4':'補驗機車與步行導航；固定公開位置mock',
        '08-restore-and-restart-with-audio.mp4':'還原設定與重啟讀回'}
    recordings=OUT/'recordings';recordings.mkdir(exist_ok=True)
    watch=[]
    for video in media['videos']:
        name=video['file'];copy(BASE/'device'/name,recordings/name)
        watch.append('<section><h2>'+html.escape(titles[name])+'</h2><video controls preload="metadata" src="'+name+'"></video></section>')
    (recordings/'watch.html').write_text('<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><title>0.11.0 實際裝置錄影</title><style>body{font:17px system-ui;max-width:960px;margin:30px auto;padding:0 20px}video{max-width:100%;max-height:78vh}section{margin:30px 0}</style><h1>0.11.0 實際輸出錄影</h1><p>實際H264/AAC裝置輸出，無麥克風／合成覆蓋；公開mock導航與真實高度量測分開。沒有道路或人耳驗收。</p>'+''.join(watch)+'</html>',encoding='utf-8')
    for name in ['nlsc-card-9.json','nlsc-card-10.json','nlsc-card-2.json','nlsc-tiles-services.txt','taipei-road-i3s.json','taipei-road-tileset.json']:
        copy(BASE/'height'/name,OUT/'verification/height'/name)
    names=set()
    with zipfile.ZipFile(previous/'CleverMap-0.10.7-prototype-source.zip') as z:names.update(z.namelist())
    names.update(p.relative_to(ROOT).as_posix() for p in (ROOT/'app/src').rglob('*') if p.is_file())
    names.update(['app/build.gradle','tools/package_v0110.py','docs/verification/prototype-0.11.0.md'])
    names.update('docs/research/'+n for n in ['aegis-vehicle-profiles-20261117.md','maps-travel-mode-contracts-20261117.md','device-height-road-level-20261117.md'])
    names.update(p.relative_to(ROOT).as_posix() for p in BASE.rglob('*.java'))
    names.add((BASE/'height/read_public_docs.py').relative_to(ROOT).as_posix())
    names.update((BASE/n).relative_to(ROOT).as_posix() for n in ['device_session.py','audit_media.py'])
    names.update(p.relative_to(ROOT).as_posix() for p in (BASE/'height-observer').rglob('*') if p.is_file() and ('/src/' in p.as_posix() or p.suffix=='.gradle' or p.name=='gradle.properties') and '/build/' not in p.relative_to(BASE/'height-observer').as_posix())
    files=[ROOT/n for n in sorted(names) if (ROOT/n).is_file()]
    archive=OUT/'CleverMap-0.11.0-prototype-source.zip'
    with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
        for p in files:z.write(p,p.relative_to(ROOT).as_posix())
    with zipfile.ZipFile(archive) as z:
        for p in files:assert z.read(p.relative_to(ROOT).as_posix())==p.read_bytes()
    preview='''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>CleverMap 0.11.0</title><style>body{font:17px system-ui;line-height:1.8;max-width:960px;margin:40px auto;padding:0 24px;color:#173040;background:#eef2f5}section{padding:22px;background:white;border-radius:14px;margin:20px 0}td,th{padding:10px;text-align:left;border-bottom:1px solid #ddd}a{color:#1253a0}nav{display:flex;gap:24px;flex-wrap:wrap}.pending{border-left:5px solid #ba6c09}</style><h1>CleverMap 0.11.0</h1><p>交通模式與神盾車種對應 · code82 · 尚未實機安裝</p><nav><a href="CleverMap-0.11.0-prototype-debug.apk">下載 APK</a><a href="CleverMap-0.11.0-prototype-source.zip">原始碼</a><a href="verification-report.md">驗證報告</a></nav><section><h2>本次接入</h2><table><tr><th>Maps 模式</th><th>執法候選</th></tr><tr><td>開車</td><td>神盾汽車＋重機聯集</td></tr><tr><td>機車</td><td>神盾機車條件</td></tr><tr><td>大眾運輸／步行／單車／其他或無模式</td><td>停用</td></tr></table><p>共用地圖、明細、膠囊、播報及區間候選。開車聯集在本快照保留全部點，之後仍依路線、方向及既有道路比對判斷。</p></section><section class="pending"><h2>高度判斷尚未完成</h2><p>已實際讀取官方三維道路索引與高度基準；仍需同位置上下道路面的對應、設備高度精度與實測校準。本版未加入依設備高度自動排除。</p></section><section><h2>研究與驗證</h2><p>398 JVM 測試、三份 Maps 契約、APK 封裝、簽章及 lint 通過；本次未操作手機，未進行道路／人工驗收。</p><ul><li><a href="research/maps-travel-mode-contracts-20261117.md">Maps 交通模式來源與切換界線</a></li><li><a href="research/aegis-vehicle-profiles-20261117.md">神盾四種模式的實際規則</a></li><li><a href="research/device-height-road-level-20261117.md">設備高度與官方三維道路研究</a></li></ul></section></html>'''
    preview=preview.replace('尚未實機安裝','已安裝 Nothing A142／Android16')
    preview=preview.replace('仍需同位置上下道路面的對應、設備高度精度與實測校準。','真實GPS已量測66筆，垂直精度中位數31公尺；仍需同位置上下道路面的對應、基準校準與實際橋上橋下驗證。')
    preview=preview.replace('本次未操作手機，未進行道路／人工驗收。','手機五模式七階段與開車／機車／步行導航已核對，原設定重啟後相同；未進行道路／人工驗收，新語音播出正例仍未取得。')
    gallery=''.join('<figure><img style="max-width:100%;max-height:530px" src="screenshots/'+name+'"><figcaption>'+label+'</figcaption></figure>' for name,label in [
        ('05-drive.png','開車：4個候選'),('05-motorcycle.png','機車：3個候選'),('05-transit.png','大眾運輸：0'),('05-walk.png','步行：0'),('05-bicycle.png','單車：0'),('06-drive.png','開車導航：膠囊與速限'),('07-walk.png','步行導航：不加入模組執法資訊')])
    preview=preview.replace('</html>','<section><h2>實際手機畫面</h2><p><a href="recordings/watch.html">觀看7支原始裝置錄影</a></p><div style="display:flex;flex-wrap:wrap;gap:14px">'+gallery+'</div></section></html>')
    (OUT/'preview.html').write_text(preview,encoding='utf-8')
    for link in re.findall(r'href="([^"]+)"',preview):assert (OUT/link).is_file(),link
    summary=dict(version='0.11.0-prototype',code=82,generatedAt=stamp,apkSha256=sha(APK),sourceSha256=sha(archive),sourceFileByteChecks=len(files),jvmTests=tests,failures=failures,skipped=skipped,contracts=contracts,apkChecks=1692,compatibilityChecks=12,lintErrors=0,lintWarnings=['OldTargetApi'],changed=changed,added=added,unchanged=len(old)-len(changed),deviceTested=True,exactApkInstalled=True,previewPhases=7,navigationModes=['DRIVE','TWO_WHEELER','OTHER walking'],freshNonMockHeightFixes=66,verticalAccuracy68MedianMeters=31.0,restoredTitleIdentifiedSwitches=restored['afterRestart']['titleIdentifiedSwitches'],restoredSavedSummaries=restored['afterRestart']['savedSummaries'],preferencesRestartReadback=True,realOutputVideosFullDecode=7,newVehicleSpeechPlaybackPositive=False,heightDiscriminatorImplemented=False,manualAccepted=False)
    for p in [OUT/'verification-report.json',ROOT/'docs/verification/prototype-0.11.0.json',BASE/'delivery-audit.json']:p.write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    manifest={p.relative_to(OUT).as_posix():sha(p) for p in OUT.rglob('*') if p.is_file() and p.name!='manifest.json'}
    (OUT/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(summary,ensure_ascii=True,indent=2))
if __name__=='__main__':main()

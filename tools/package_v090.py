"""Package the exact Android Auto prototype and bounded device evidence."""
from pathlib import Path
from datetime import datetime,timezone
import hashlib,json,shutil,zipfile,xml.etree.ElementTree as E,html
root=Path(__file__).resolve().parents[1];e=root/'work/car-map';d=e/'device';out=root/'dist/0.9.0-prototype';out.mkdir(exist_ok=True)
read=lambda p:Path(p).read_text(encoding='utf-8-sig')
load=lambda p:json.loads(read(p))
sha=lambda p:hashlib.sha256(Path(p).read_bytes()).hexdigest()
def write(p,value):p.write_text(json.dumps(value,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
expected='ea0e30219cd70de250705d8a628094e438bcedcf26d382ce16531eaeb4e27ffc'
apk=root/'app/build/outputs/apk/debug/app-debug.apk';assert sha(apk)==expected
assert 'BUILD SUCCESSFUL' in read(e/'build-code47.log') and 'v2): true' in read(e/'signature-code47.txt')
source=load(e/'source-audit-final.json');assert source['unitTests']==285 and len(source['unchanged'])==78 and len(source['changed'])==6 and len(source['new'])==3
integrity=load(e/'apk-checks-code47.json');assert integrity['apkSha256']==expected and len(integrity['checks'])==42
for version in ['26.44','26.45']:assert 'PASS 295 requested roles/members/car contracts; fresh and warm cache equal' in read(e/f'route-symbols10-{version}.txt')
lint=[dict(id=n.get('id'),severity=n.get('severity')) for n in E.parse(root/'app/build/reports/lint-results-debug.xml').getroot()];assert lint==[dict(id='OldTargetApi',severity='Warning')]
restored=load(d/'settings-restored.json');assert restored['matchesOriginal']
final=load(d/'final-state.json');assert final['helperAbsent'] and final['apkSha256']==expected and final['restoredAfterRestart']
connection=load(d/'connection-cleanup.json');assert connection['serverStopped'] and connection['developerModeOff'] and connection['forwardRemoved'] and connection['dhuClosed']
navigation=load(d/'navigation-cleanup.json');assert not navigation['navigationServicePresent']
media=load(d/'media-audit.json');assert len(media)==8 and all(m['fullDecode'] for m in media)
recordings=out/'recordings';recordings.mkdir(exist_ok=True)
captions={
 '15-route-switch-screen-only.mp4':'路線切換：5 個候選 → 清空 → 確認新路線後272個候選；包含多站行程的確認。',
 '16-tainan-moving-screen-only.mp4':'台南公開路線模擬，70 km/h 定位輸入；圖示、速限、手機背景、通過與抵達。',
 '18-marker-off-on-screen-only.mp4':'關閉標記對照。後段設定助手未完成；不作為即時開啟成功證據。',
 '21-reconnect-marker-on-screen-only.mp4':'開啟標記後重新連線：圖示恢復、縮放貼合、手動停止導航後清理。',
 '23-interval-path-screen-only.mp4':'公開區間路線，60 km/h 定位輸入；端點、藍／橙道路線及抵達後清理。'}
for m in media:
    target=recordings if m['file'] in captions else out/'verification/settings-recordings'
    target.mkdir(parents=True,exist_ok=True);shutil.copy2(d/m['file'],target/m['file']);assert sha(target/m['file'])==m['sha256']
for name in ['16-tainan-contact.jpg','23-interval-contact.jpg']:shutil.copy2(d/name,recordings/name)
cards=''.join(f'<section><h2>{html.escape(name)}</h2><p>{html.escape(caption)}</p><video controls preload="metadata" src="{html.escape(name)}"></video></section>' for name,caption in captions.items())
(recordings/'watch.html').write_text('<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>CleverMap 車載顯示測試</title><style>body{font:18px system-ui;max-width:1000px;margin:30px auto;padding:0 18px;background:#101820;color:#eef3f8}video{width:100%;max-width:800px}section{margin:40px 0}h2{font-size:21px}p{line-height:1.6}</style><h1>CleverMap Android Auto 顯示原型</h1><p>0.9.0／code47。所有車載影片皆為 DHU 實際顯示的純畫面錄影，沒有音軌。路線行進使用公開路線模擬定位，並非實際道路測試。手機設定錄影的實際系統音軌不能證明車機揚聲器。</p>'+cards+'</html>',encoding='utf-8')
apkname='CleverMap-0.9.0-prototype-debug.apk';shutil.copy2(apk,out/apkname)
result=dict(version='0.9.0-prototype',versionCode=47,apk=dict(file=apkname,sha256=expected),generatedAt=datetime.now(timezone.utc).isoformat(),environment=dict(device='Nothing A142',android=16,maps='26.45.00.1011720968',androidAuto='18.0.664264-release',dhu='2.0-windows'),unitTests=285,semanticRolesPerSample=295,semanticSamples=['26.44','26.45'],cacheVersion=10,lint=lint,apkIntegrity=integrity,sourceAudit=source,restoration=final,connectionCleanup=connection,recordings=media,manualTask='6hx2xFQRvW3cHpxr',manualUserOnly=True,gitPublished=False,limits=['DHU display, not physical head unit/road/BT/speaker acceptance','26.44 static contracts only; runtime26.45','Voice stays originalOFF; no new speech/audio claims','Car HUD/details sheet not implemented','No positive night-mode/red-gray color/average-speed-accuracy acceptance','Live ON helper attempt failed; ON validated after reconnect','No native DEX equality claim;78 main source/assets byte-equal'])
report=f'''# CleverMap Android Auto 顯示原型 0.9.0

2026-11-15／code47／API102／v2。APK SHA256 `{expected}`。

在 Nothing A142／Android16、Maps26.45.00.1011720968、Android Auto18.0.664264-release、官方 DHU2.0 實測原生車載地圖顯示。範圍仍為 Maps-only，沒有加入 gearhead scope。車載以獨立 root／controller／自有 handles 共用既有資料與原生繪圖能力，另接入語意解析的車載導航狀態；不使用類名白名單、假點位或第二份語音引擎。

| 測試 | 實際結果與證據 |
| --- | --- |
| 連線 | protocol1.7／TLSv1.2，DHU可顯示實際Maps；重連握手成功。 |
| 路線切換 | 短路線5個候選，待確認的新路線先0，確認328km首段後車載272／手機272。影片15與14-detail-module.log。不能將未確認路線當成已導航。 |
| 模擬行進 | 台南公開路線70km/h定位輸入；原生科技執法圖示與速限可見，通過後自有標記5→4→2→1。影片16；Maps顯示速度自行估算，未鎖定70。 |
| 手機背景 | 手機HOME後車載持續顯示與更新；不是任意手機預覽並行的完整覆蓋。 |
| 開關／重連 | 原生設定關閉時圖示消失；開啟後斷線重接恢復原生圖示，縮放仍貼合道路。影片18為OFF-only；其後ON助手辨識失敗保留，不能作即時ON成功證據。正向ON／重連見影片21。 |
| 停止 | 影片21以車載X停止靜止導航，原路線與自有圖示移除；沒有重啟Maps來製造此結果。 |
| 區間 | 暫時開啟既有區間估算／道路線。公開路線60km/h定位輸入，公告起終點與來源道路線可見，進入後藍→橙；抵達後道路線及端點清除。影片23。未驗收紅／灰色狀態、平均速度準確性或完整車載計時HUD。 |
| 還原 | 重新啟動後讀回原可見設定：語音OFF、除錯OFF、兩模式ON、語速2倍、三提示音4、區間估算／道路線OFF、標記及種類ON；旋轉與定位總開關相同。助手及其模擬providers移除，AA測試伺服器停止、開發模式退出、5277轉送及DHU清除。詳final-state／connection-cleanup。 |

285項JVM通過；兩份保存Maps26.44／26.45 APK各295項語意角色／成員／車載契約，冷暖快取一致。lint0錯誤、1個既有OldTargetApi警告；42項實際APK完整性檢查與v2簽章通過。相對0.8.4，6個既有主程式檔變更，3個車載檔新增，78個其他主程式／資產檔byte-equal。沒有原生DEX完整相等的宣稱。

code45曾因車載root無Maps原生圖示資源而失敗；code46保留Maps資源context、依車載組態建立資源；code47增加車載導航狀態接入。舊候選、失敗設定助手、較早錄影與不支援的DHU啟動參數紀錄均留在work/car-map，未混充最終正向證據。先前供應HTTP失敗仍保留有效快取，本次不宣稱修復資料供應網路。

主要五段車載影片為800×480／H264純畫面，沒有音軌；手機設定影片另含實際AAC，語音設定維持OFF，不能作車機揚聲器或新版播報聽感證據。8個交付影片均完整解碼且核對雜湊，16／23取樣畫面已人工檢視，未使用合成音軌或覆蓋畫面。

保留0.8.4及更早交付。這是DHU原型驗證，不是實車道路、實體車機、藍牙、聲音、人為聽感或完整車載HUD／點擊詳情驗收。26.44只有靜態契約，實機runtime為26.45。原父任務6hx2x9Q3VcrCc6Rr與獨立人工驗收6hx2xFQRvW3cHpxr保持OPEN；人工項目僅使用者勾選。未發布Git。
'''
for p in [out/'verification-report.md',root/'docs/verification/prototype-0.9.0.md']:p.write_text(report,encoding='utf-8')
for p in [out/'verification-report.json',root/'docs/verification/prototype-0.9.0.json']:write(p,result)
(out/'README.md').write_text('# CleverMap 0.9.0 Android Auto 原型\n\nAPK已於本次手機驗證並保留安裝。使用與限制見verification-report.md。主要錄影開啟recordings/watch.html，所有車載影片均為純畫面與公開路線模擬。保留原0.8.4與更早版本；本包不是實車／音訊／完整HUD驗收。\n',encoding='utf-8')
v=out/'verification';v.mkdir(exist_ok=True)
for name in ['build-code47.log','source-audit-final.json','apk-checks-code47.json','signature-code47.txt','manifest-code47.txt','route-symbols10-26.44.txt','route-symbols10-26.45.txt']:shutil.copy2(e/name,v/name)
for name in ['resume-original.json','final-after-restart.json','settings-restored.json','final-state.json','connection-cleanup.json','navigation-cleanup.json','mock-cleanup.json','media-audit.json','14-detail-module.log','15-route-switch-recording.log','21-reconnect-dhu.log','27-aa-server-stopped-menu.xml','27-aa-developer-exited-menu.xml']:
    shutil.copy2(d/name,v/name)
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):shutil.copy2(p,v/p.name)
shutil.copy2(root/'app/build/reports/lint-results-debug.xml',v/'lint-results-debug.xml')
files=[]
for folder in ['app/src','docs','tools','gradle/wrapper']:
    files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts and p.suffix not in ['.apk','.pyc','.class'])
for name in ['AGENTS.md','README.md','build.ps1','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','app/build.gradle']:
    p=root/name
    if p.exists():files.append(p)
files=sorted(set(files));archive=out/'CleverMap-0.9.0-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(apk=result['apk'],source=dict(file=archive.name,sha256=sha(archive),files=len(files)),files=[dict(path=p.relative_to(out).as_posix(),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(out.rglob('*')) if p.is_file() and p.name!='manifest.json'])
write(out/'manifest.json',manifest);print(json.dumps(dict(apk=result['apk'],source=manifest['source'],media=len(media),status='DHU_DISPLAY_VERIFIED_MANUAL_OPEN')))

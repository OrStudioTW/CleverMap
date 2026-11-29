"""Package the verified primary-data prototype without changing earlier deliveries."""
from pathlib import Path
import datetime,hashlib,json,re,shutil,zipfile,xml.etree.ElementTree as E

root=Path(__file__).resolve().parents[1];e=root/'work/aegis-primary-prototype';delivery=root/'dist/0.7.5-prototype'
sha=lambda p:hashlib.sha256(Path(p).read_bytes()).hexdigest()
read=lambda p:Path(p).read_text(encoding='utf-8-sig')
apk=root/'app/build/outputs/apk/debug/app-debug.apk';meta=json.loads(read(apk.parent/'output-metadata.json'))['elements'][0]
assert meta['versionCode']==25 and meta['versionName']=='0.7.5-prototype'
assert sha(apk)=='76a91774fa1c3c3f440669d54e0bc2e409168e2e8643f9437026ca312dabcefd'
assert 'BUILD SUCCESSFUL' in read(e/'build-code25.log')
signature=read(e/'packaging/signature.txt');assert signature.startswith('Verifies') and '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in signature
tests=[]
for f in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):
    t=E.parse(f).getroot();assert all(int(t.get(k))==0 for k in ['failures','errors','skipped']);tests.append(dict(name=t.get('name'),tests=int(t.get('tests'))))
assert sum(t['tests'] for t in tests)==173
lint=[dict(id=i.get('id'),severity=i.get('severity')) for i in E.parse(root/'app/build/reports/lint-results-debug.xml').getroot()]
assert lint==[dict(id='OldTargetApi',severity='Warning')]
proof=json.loads(read(e/'production/production-proof.json'));assert proof['liveSuccess'] and proof['mappedPoints']==6312 and proof['liveCursor']==6654
names=['Host','HostSymbols','NativeUi','MapHost','NativePlaceHost','NativePlaceLayer','ModuleEntry','NativeAlertHost','AlertEngine','SpeechTiming','NativeNavigationHud']
old=root/'dist/0.7.4-prototype'
assert sha(old/'CleverMap-0.7.4-prototype-debug.apk')=='ef19b43493e9718fa2c4419827278980ab10c14dea4f4336b8620489033d20c1'
with zipfile.ZipFile(old/'CleverMap-0.7.4-prototype-source.zip') as z:
    for name in names:
        f=root/f'app/src/main/java/tw/orstudio/clevermap/{name}.java';assert z.read(f.relative_to(root).as_posix())==f.read_bytes(),name
    originals=[root/'app/src/main/assets/cameras.tsv',*(root/'app/src/main/assets/enforcement').glob('*.bin')]
    assert all(z.read(f.relative_to(root).as_posix())==f.read_bytes() for f in originals)
    changes=[f.relative_to(root).as_posix() for f in (root/'app/src').rglob('*') if f.is_file() and
             (f.relative_to(root).as_posix() not in z.namelist() or z.read(f.relative_to(root).as_posix())!=f.read_bytes())]
with zipfile.ZipFile(apk) as z:
    for name in ['aegis-catalog.bin','aegis-source.json']:assert z.read('assets/'+name)==(root/'app/src/main/assets'/name).read_bytes()
checks={}
for name in ['apk','compatibility','renderer']:
    m=list(re.finditer(r'^PASS (\d+) ',read(e/f'packaging/{name}.txt'),re.M));assert m,name;checks[name]=int(m[-1][1])
assert checks==dict(apk=1178,compatibility=12,renderer=11)
record=dict(version=meta['versionName'],versionCode=25,timeAsiaTaipei=datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=8))).isoformat(),
    apkSha256=sha(apk),apkBytes=apk.stat().st_size,tests=tests,testTotal=173,lint=lint,checks=checks,production=proof,
    unchangedNativeSourceClasses=names,officialAssetsByteEqual074=len(originals),appSourceChanges=changes,
    endpointCurrent=json.loads(read(e/'endpoint/probe-http.json')),endpointHistorical=json.loads(read(e/'endpoint-history/probe-http.json')),
    httpsAttempt=json.loads(read(e/'endpoint/probe-https.json')),installedOnDevice=False,deviceRecordingPerformed=False,
    bluetoothTested=False,androidAutoTested=False,providerFormalAuthorizationClaimed=False,nativeStrictBytecodeEquality=False,
    nativeBytecodeDifference='D8 moved String.isBlank backport from CameraData$$ExternalSyntheticBackport1 to AegisData$$ExternalSyntheticBackport0. Source equality is not exact DEX equality.',
    parent='6hx2x9Q3VcrCc6Rr',manual='6hx2xFQRvW3cHpxr')
report=root/'docs/verification/prototype-0.7.5.json';report.write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
text=f'''# CleverMap 0.7.5 神盾主資料原型

{record['timeAsiaTaipei']}。versionCode25；APK SHA256 `{sha(apk)}`。

[APK](../../dist/0.7.5-prototype/CleverMap-0.7.5-prototype-debug.apk) · [來源碼](../../dist/0.7.5-prototype/CleverMap-0.7.5-prototype-source.zip) · [SHA256](../../dist/0.7.5-prototype/SHA256SUMS.txt)。此版本已建置及桌面驗證，尚未安裝至手機，不以本機測試替代Maps實機驗收。

## 本輪完成

使用神盾作為主要資料，17個官方來源保持獨立更新及查漏。Maps原生設定新增「使用神盾作為主要資料」及「包含移動式與經常出沒點」，原型預設開啟；關閉主資料選項可切回官方資料。既有類別、語音總開關、三段距離、提示音與通過提醒設定均保留。未新增外部啟動器或替代設定頁。

依來源ID／更新序號處理新增、修改、刪除與較新版本重新啟用；保留刪除紀錄，避免舊增量復活設備。以嚴格JSON、大小限制、壓縮資料雜湊、完整重讀及AtomicFile保存，錯誤時保留最後有效資料。官方候選不直接加入神盾主庫。

神盾正常自動檢查至少間隔一小時，手動至少一分鐘。官方查漏可以在更新窗口內追加一次神盾檢查；同一官方資料版本＋神盾版本已有嘗試紀錄時不重複觸發。若該輪已正常檢查神盾，不再立即重抓一次。這是原型節流設定，不是供應商承諾的服務額度。

## 真實更新端點與驗證

由已保留的神盾3.8.9／code245 APK啟動資源與DEX字串池追出原App的網址及傳輸方式：

`http://www.ainvest.com.tw/OutpackWeb/GetRenewPCams2.php`

Form POST欄位為uv／pf／id／tm／kv／vf，回應可能是JSON或帶16字元IV的AES編碼內容。原型使用自行產生的隨機識別值，沒有讀取或傳送原神盾Android ID、帳戶、定位、路線或行車歷史；未呼叫上傳、廣告獎勵或訂閱端點。驗證只重現App內部地點下載格式，未宣稱已獲供應商正式授權。

- HTTPS嘗試逾時，失敗證據保留；沒有關閉憑證驗證或改用全域網路安全覆寫。
- 原App的HTTP網址實測：序號6654回HTTP200、15bytes、`{{"ret":"empty"}}`。
- 從內建基準6597實測：HTTP200、38,440bytes，解碼取得55筆真實增量，包含新增、修改及13筆刪除。
- 最終正式Java資料／更新程式另以新原型識別值完成線上檢查、寫入及重讀，版本6654，8,562個來源ID。這是桌面端到端更新結果，不是手機內Maps連線結果。

此服務目前仍使用HTTP，HTTPS可用性未確認。原型沒有修改Maps的網路安全設定；已檢查的宿主Manifest宣告允許明文傳輸，26.44的網路設定為空設定。手機上的實際網路行為仍待驗證。介面變動、拒絕回應或連線失敗會保留有效資料並分開顯示神盾更新失敗。

## 地點映射與查漏

基準與增量合併後8,562個ID，包含1,074筆刪除紀錄，剩7,488筆有效類別紀錄。以已確認的執法類型映射6,203筆來源紀錄，再加入來源明示的109個區間終點，得到 **6,312個導航候選點**。

- 固定式映射4,680個點；移動／出沒類型可獨立關閉，名稱與語音不冒充固定設備。
- 噪音提醒308筆，不以其公告速限推測它也取締超速；中文與英文語音內容均有回歸。
- 區間109個明示起點＋109個明示終點＋1個參考點。只呈現來源提供的點位，未新增區間道路範圍著色、完整平均速度計算或新的實機驗收聲明。
- 主庫CCTV446筆、道路地標733筆、尚未確認映射的無速限提醒106筆仍保留在來源紀錄中，不一律當成測速設備。沒有將舊格式／測試紀錄或獨立CCTV庫混入導航。
- 17個官方原始資產與0.7.4逐byte相同。100公尺同類地理比對有681筆官方未配對候選，25公尺內正速限差異47筆。這是本輪映射與半徑的結果，與先前全原始分類／300公尺研究的統計口徑不同，不是缺漏設備的確定數量。

未配對可能來自方向、車道、來源分類或資料時間；沒有以半徑配對自動合併或復活來源刪除紀錄。使用者需求的「重新更新」已接入一次受控補查，更新後仍缺漏者保留待核對。

## 驗證

173項JVM測試全部通過，包含20項新增的實際增量重建、回放、刪除、重新啟用、最小刪除事件、毀損快取、整批拒絕、空回應、重複鍵順序、方位、噪音、移動點、區間端點及查漏節流測試。Lint零錯誤，只有原有OldTargetApi警告。早期離線缺少Gson註解依賴、測試檔案讀取API編譯失敗及兩項英文數量文字警告均已修正並保留原始失敗紀錄，未被列作通過結果。

APK封裝1,178項、相容性資產12項、原生renderer11項通過。libxposed API102、Maps-only作用域、沒有新增Manifest元件或權限；沿用原debug簽章，v2驗證有效。沒有把桌面掃描器打包進APK。

11個宿主橋接／原生標記／音訊來源類別與0.7.4來源完全一致，Host及HostSymbols的DEX比較也一致；不宣稱所有原生類別DEX逐byte相同。嚴格NativeUi比較找到D8將String.isBlank相容方法的擁有類別由CameraData改為AegisData，相關差異與失敗結果保留，沒有將放寬比較冒稱舊驗收。

使用6,312筆真實來源候選配合40,001頂點／600步驟的合成路線，本機索引、候選比對及步驟錨點共{proof['desktopSyntheticRouteMs']}ms，錨點均有限值；這不是手機效能、實際行車、完整三類地點可見性或人耳聲音驗證。神盾對官方查漏本機{proof['desktopAuditMs']}ms。

## 交付狀態

原型APK與完整來源以獨立0.7.5目錄交付，0.7.4及更早交付保持不變。沒有操作連接設備、安裝新APK或錄影，因此不宣稱新版設定顯示、Maps內下載、導航或聲音已在實機通過。後續實機測試沿用使用者要求的含聲音錄影。

[端點驗證](https://app.todoist.com/app/task/6hxMhcHRWv2hxG9r)、[原型實作](https://app.todoist.com/app/task/6hxMhcQH42Vh2wVr)、[回歸交付](https://app.todoist.com/app/task/6hxMhcR8mMvhCXHr)沿用原父項；[原人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)僅由使用者確認。沒有Android Auto、藍牙、供應商正式授權或Git發布聲明。
'''
report.with_suffix('.md').write_text(text,encoding='utf8');(e/'verification.json').write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
delivery.mkdir(parents=True,exist_ok=True);shutil.copyfile(apk,delivery/'CleverMap-0.7.5-prototype-debug.apk')
shutil.copyfile(report,delivery/'verification.json');shutil.copyfile(report.with_suffix('.md'),delivery/'驗證報告.md')
(delivery/'README.md').write_text('''# CleverMap 0.7.5 神盾主資料原型

安裝 `CleverMap-0.7.5-prototype-debug.apk` 後，原Maps-only LSPosed作用域保留；重開Maps，在「測速照相」原生設定內查看資料來源與更新狀態。

新增「使用神盾作為主要資料」「包含移動式與經常出沒點」兩個開關，預設開啟。神盾為主、官方查漏；官方候選不自動加入。自動神盾檢查一小時一次，手動至少間隔一分鐘。關閉主要資料開關可切回官方資料。既有語音總開關與距離設定不改動。

本版已完成173項JVM測試及桌面真實更新驗證，尚未安裝或驗證手機內Maps。HTTP內部介面屬原型，尚未有供應商正式授權聲明。失敗時保留最後有效資料。請閱讀驗證報告的映射與統計口徑。
''',encoding='utf8')
proofdir=delivery/'evidence';proofdir.mkdir(exist_ok=True)
for src,name in [(e/'production/production-proof.json','production-proof.json'),(e/'endpoint/probe-http.json','current-endpoint.json'),
                 (e/'endpoint-history/probe-http.json','historical-delta.json'),(e/'endpoint/probe-https.json','https-attempt.json'),
                 (e/'packaging/signature.txt','signature.txt')]:shutil.copyfile(src,proofdir/name)
files=[root/n for n in ['.gitignore','AGENTS.md','README.md','settings.gradle','build.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for folder in ['app/src','gradle','tools','docs','data']:
    files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files=sorted(set(files));archive=delivery/'CleverMap-0.7.5-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for f in files:z.write(f,f.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist())==len(files) and z.testzip() is None
    for f in files:assert z.read(f.relative_to(root).as_posix())==f.read_bytes()
delivered=sorted(p for p in delivery.rglob('*') if p.is_file() and p.name!='SHA256SUMS.txt')
(delivery/'SHA256SUMS.txt').write_text('\n'.join(sha(p)+'  '+p.relative_to(delivery).as_posix() for p in delivered)+'\n',encoding='utf8')
result=dict(apkSha256=sha(apk),sourceSha256=sha(archive),sourceFilesVerified=len(files),delivery=str(delivery))
(e/'delivery.json').write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf8');print(json.dumps(result,ensure_ascii=False))

"""Deliver cross-version engineering evidence; this version has NO device-install/UI acceptance claim."""
from pathlib import Path
import hashlib,json,re,shutil,zipfile,gzip,struct
import xml.etree.ElementTree as ET
from datetime import datetime,timezone,timedelta

root=Path(__file__).resolve().parents[1]
read=lambda p:p.read_text(encoding='utf-8-sig')
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
version='0.6.0-prototype';apk=root/'app/build/outputs/apk/debug/app-debug.apk'
expected='f9ae8e2816cd555533ff5283ac048e10bb096621807619f1b357a4e1517402c9'
assert sha(apk)==expected and "versionName '0.6.0-prototype'" in read(root/'app/build.gradle')
assert 'BUILD SUCCESSFUL' in read(root/'work/build-v0.6.log')
tests={}
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):
    suite=ET.parse(p).getroot()
    assert all(int(suite.get(k))==0 for k in ['failures','errors','skipped'])
    tests[suite.get('name')]=int(suite.get('tests'))
assert sum(tests.values())==81
lint=root/'app/build/reports/lint-results-debug.xml'
issues=[dict(id=x.get('id'),severity=x.get('severity')) for x in ET.parse(lint).getroot().findall('issue')]
assert issues==[dict(id='OldTargetApi',severity='Warning')]
analysis=root/'work/cross-version'
checks={'verify-26.44.txt':4629,'verify-26.45.txt':4609,'apk-verification-v0.6.txt':384,
        'compatibility-apk-v0.6.txt':12,'native-renderer-apk-v0.6.txt':11}
for name,count in checks.items():assert f'PASS {count} ' in read(analysis/name)
for name in ['verify-26.44.txt','verify-26.45.txt']:
    assert 'Requested roles=70 members=86;' in read(analysis/name)
signature=read(analysis/'apk-signature-v0.6.txt')
assert signature.startswith('Verifies') and 'v2 scheme (APK Signature Scheme v2): true' in signature
assert '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in signature
asset=root/'app/src/main/assets/host-semantics.dat'
with zipfile.ZipFile(apk) as z:assert z.read('assets/host-semantics.dat')==asset.read_bytes()
assert struct.unpack('>ii',gzip.decompress(asset.read_bytes())[:8])==(0x434d5331,164)
assert len(json.loads(read(analysis/'module-log-extract.json')))==5
samples=[]
for directory,name,code,count in [('maps-26.44.06','26.44.06.1006895251',1068856906,4629),('maps-pixel','26.45.00.1011720968',1068868465,4609)]:
    samples.append(dict(versionName=name,versionCode=code,baseApkSha256=sha(root/'work/samples'/directory/'base.apk'),
                        assertions=count,roles=70,members=86,independentDexParity=True,deviceUiExecuted=False))
record=dict(version=version,timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),apkSha256=expected,
            frameworkApi=102,minSdk=32,targetSdk=36,tests=tests,testTotal=81,lint=dict(errors=0,warnings=1,issues=issues),
            samples=samples,packagingAssertions=384,compatibilityApkAssertions=12,nativeRendererAssertions=11,
            evidenceTypes=164,evidenceBytes=asset.stat().st_size,evidenceSha256=sha(asset),
            versionAllowlist=False,apkAllowlist=False,runtimeInstalledDexDiscovery=True,
            deviceInstallationExecuted=False,deviceUiExecuted=False,navigationStarted=False,androidAutoTested=False,
            userDeviceDecision='Only provide APK; user will test',
            threadId='01a1bb1b-0d24-7290-a13b-6aa93700262e',
            todoist=dict(project='6hGgFXg25p8QJmxr',section='6hx2x86chpwrxj5J',parent='6hx2x9Q3VcrCc6Rr',
                         analysis='6hx4Qwp4CWjwvx9r',resolver='6hx4QwvqffpmCWVJ',verification='6hx4QwrFjvv9c7mr',manual='6hx2xFQRvW3cHpxr'))
report=f'''# CleverMap 0.6 跨版本修正驗證

版本`{version}`，APK SHA256 `{expected}`。使用者選擇「只提供 APK，我自行測試」：本輪沒有安裝0.6、重開Maps或操作Pixel。以下是本機工程／實際APK靜態驗證，不是手機UI或行車通過聲明。

## 問題與結果

提供的LSPosed日誌有5次本模組NoSuchMethodException。入口已載入，但原Host使用上一版混淆名稱一次解析設定與導航等全部契約；26.45中同名類別已代表別的用途，第一個錯誤會讓整個註冊終止。詳細根因及設計見 [跨版本評估](../cross-version-compatibility.md)。

本版依安裝DEX的內容、唯一語意字串、資源名稱、相連型別／成員及抽象覆寫關係尋找功能角色。原名稱僅當角色識別，沒有26.44／26.45分支或APK允許表；沒有以猜測名稱、第一個同型別成員或舊Canvas renderer回退。

完整Maps設定、導航、明細、map state與原生標記分別預檢；部分可選契約失敗不連帶移除有效設定。保留八控制、資料來源、更新及宿主UI；新增「Maps相容性」狀態。protobuf欄位依wire number／type核對並讀取目標presence位元，避免同型別欄位被錯寫。

第一次／安裝程式變動時在背景探索並快取，識別以路徑、大小、時間、DEX CRC、split清單及模組語意資料計算，僅用於失效重查；快取本身不決定版本允許與否。損壞快取回到探索，設定反射檢查失敗時重查一次。沒有網路下載執行碼、額外DEX解析native依賴或新的Android權限。

## 自動驗證

| 未修改的實際宿主 | 斷言數 | 結果 |
| --- | ---: | --- |
| 26.44.06.1006895251 / 1068856906 | 4629 | 同一正式解析器、70角色／86成員、9原生列模型角色與建構子通過 |
| 26.45.00.1011720968 / 1068868465 | 4609 | 同上；含新版本方法／欄位重命名及工具類別拆併 |

兩版皆以獨立smali解碼器核對目標角色的方法指紋、引用及類別關係，並檢查完整原生設定祖先、公開建構子及特殊配置沒有被跳過的instance fields。4629與4609差異包含實際類別方法數差異，並非功能覆蓋率分數。實際base APK雜湊見JSON。這些來源樣本不作為執行允許清單。

81項JVM測試通過，含既有61項路線／資料／所有權測試及20項新測試：任意重新命名且保留舊名誘餌、歧義拒絕、原本重複body不能變成偶然錨點、拆併工具類別、可選能力缺漏、protobuf插入欄位及presence變動、資源ID變更、快取失效／損壞、格式拒絕與UTF資料保存。這些合成回歸不冒稱第三個真實Maps版本或Android UI驗證。

lint零錯誤／1項OldTargetApi（既有targetSdk36），minSdk32維持Android12L。384項APK封裝、12項語意資產及11項原生renderer檢查通過：API102-only、scope僅Maps、原debug憑證及v2簽章有效，沒有legacy入口、打包框架API、外部元件／launcher或新增權限；原執法資料資產與來源歸屬逐byte維持一致。

APK中的`host-semantics.dat`與來源完全一致，gzip資料164類別／{asset.stat().st_size}bytes。封裝時發現aapt會自動展開`.gz`並移除副檔名，已改用`.dat`並新增檢查；不是只確認來源檔存在。來源封裝不含Maps APK、原LSPosed壓縮檔、其他模組日誌、raw UI、截圖、快取或簽章私鑰。

## 安裝及自行驗收

1. 安裝本版APK，在支援API102的框架確認模組作用域為Google Maps；在沒有活動導航時依框架要求重新載入Maps。沿原debug簽章可更新既有原型。
2. 首次安裝／Maps更新後，等候背景探索；再確認「貢獻」右側「測速照相」入口及完整設定頁、八開關與保存。「Maps相容性」會列出導航／路線明細／標記各自狀態。
3. LSPosed日誌應出現`Host Maps`、`Semantic settings resolved; cache=false`、`Capabilities`；第二次重新載入核對`cache=true`。只有lifecycle ready不等於契約完成。失敗日誌應指出具體程式成員，不包含路線／帳戶引數。
4. 公開預覽核對測速／科技／區間參考的三類獨立控制、縮放平移與退出清理。實際導航、161公里明細操作／完整提醒、改道折返、完整區間配對、主題／字級／旋轉及長時間仍沿原人工項。

桌面首次讀取約3–4秒、解析關係約1–2秒；不是Pixel或其他手機的啟動時間／記憶體保證。首次探索的手機負載、晚註冊既有畫面、還原設定頁及暖快取尚未實測。0.5舊手機的預覽／設定成功不能代替本0.6驗收，亦未聲稱CPU較0.4／0.5更低。

未知版本保留可驗證契約時可自動解析，不需事先加入版本表；若原生UI、引擎、命名空間或語意改變，仍可能需要新的規則。這不是任意過去／未來版本永久支援保證。原生labeler仍可能因縮放／碰撞隱藏點，公告與道路歸屬仍有既有資料限制；語音／車機圖層未實作，Android Auto繼續延期。

[原工程父項](https://app.todoist.com/app/task/6hx2x9Q3VcrCc6Rr)及[原獨立人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)維持未完成，人工僅由使用者本人勾選。原0.1–0.5交付與原生研究完成紀錄保留；本輪沒有Git提交或遠端發布。
'''
reports=root/'docs/verification';reports.mkdir(exist_ok=True)
(reports/'prototype-0.6.0.md').write_text(report,encoding='utf-8')
(reports/'prototype-0.6.0.json').write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
delivery=root/'dist'/version;evidence=delivery/'verification';evidence.mkdir(parents=True,exist_ok=True)
for path in [root/'work/build-v0.6.log',lint,root/'app/build/reports/lint-results-debug.txt',
             *[analysis/n for n in checks],analysis/'apk-manifest-v0.6.txt',analysis/'apk-signature-v0.6.txt',
             analysis/'module-log-extract.json',reports/'prototype-0.6.0.md',reports/'prototype-0.6.0.json',root/'docs/cross-version-compatibility.md']:
    shutil.copyfile(path,evidence/path.name)
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):shutil.copyfile(p,evidence/p.name)
target=delivery/f'CleverMap-{version}-debug.apk';shutil.copyfile(apk,target)
files=[root/n for n in ['.gitignore','AGENTS.md','README.md','settings.gradle','build.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for directory in ['app/src','gradle','tools','docs','data']:
    files.extend(p for p in (root/directory).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files=sorted(set(files));archive=delivery/f'CleverMap-{version}-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist())==len(files)
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
(delivery/'SHA256SUMS.txt').write_text('\n'.join(f'{sha(p)}  {p.name}' for p in [target,archive])+'\n',encoding='utf-8')
tracking=root/'work/tracking-cross-version.json';x=json.loads(read(tracking));x.update(stage='delivered-awaiting-user-device-verification',record=record,sourceFilesVerified=len(files),sourceSha256=sha(archive),next='Original user-only manual acceptance; user chose no agent phone installation',pendingExternalWrites=[])
tracking.write_text(json.dumps(x,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(dict(apk=str(target),apkSha256=sha(target),sourceFiles=len(files),sourceSha256=sha(archive)),ensure_ascii=False))

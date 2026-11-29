"""Package the locally verified, opt-in route-alert prototype. Never installs or starts Maps."""
from pathlib import Path
from datetime import datetime, timezone, timedelta
import hashlib
import json
import re
import shutil
import zipfile
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
evidence = root / 'work/route-enhancements/implementation-v1'
version = '0.7.0-prototype'
read = lambda p: p.read_text(encoding='utf-8-sig')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest()
apk = root / 'app/build/outputs/apk/debug/app-debug.apk'
metadata = json.loads(read(apk.parent / 'output-metadata.json'))['elements'][0]
assert metadata['versionName'] == version and metadata['versionCode'] == 9
assert 'BUILD SUCCESSFUL' in read(evidence / 'build-verified.log')
assert '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in read(evidence / 'signature.txt')
assert read(evidence / 'signature.txt').startswith('Verifies')
tests = {}
test_files = sorted((root / 'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'))
for p in test_files:
    x = ET.parse(p).getroot()
    assert all(int(x.get(k)) == 0 for k in ['failures', 'errors', 'skipped'])
    tests[x.get('name')] = int(x.get('tests'))
assert sum(tests.values()) == 105
lint = root / 'app/build/reports/lint-results-debug.xml'
assert [(x.get('id'), x.get('severity')) for x in ET.parse(lint).getroot()] == [('OldTargetApi', 'Warning')]
checks = {}
for name, expected in {'apk.txt':506, 'compatibility-apk.txt':12, 'native-renderer.txt':11,
                       'host-26.44-final2.txt':5341, 'host-26.45-final2.txt':5293,
                       'route-native-26.44-final2.txt':18, 'route-native-26.45-final2.txt':18}.items():
    assert re.search(rf'PASS {expected} ', read(evidence / name))
    checks[name] = expected
assert not re.search(r'MISSING|=> null', read(evidence / 'generate-completion.txt'))
for text in ['語音提醒', '提醒此類執法', '第 %1$d 段提醒', '執法公告詳情', 'Voice reminders']:
    assert text in read(evidence / 'resources.txt')

old_delivery = root / 'dist/0.6.2-prototype'
assert sha(old_delivery / 'CleverMap-0.6.2-prototype-debug.apk') == '53a679a2a3add8b7e7fc2d38f715153f026ffd9404e32bfa6396f3c17f9da12e'
assert sha(old_delivery / 'CleverMap-0.6.2-prototype-source.zip') == 'e9331185a6ec3f0888f1224393534d2e1c1e8899016afec2dd46614421b611f6'
with zipfile.ZipFile(old_delivery / 'CleverMap-0.6.2-prototype-source.zip') as old:
    current = {p.relative_to(root).as_posix():p for p in (root/'app/src').rglob('*') if p.is_file()}
    assert all(n in current for n in old.namelist() if n.startswith('app/src/'))
    changes = sorted(n for n,p in current.items() if n not in old.namelist() or old.read(n) != p.read_bytes())

record = dict(version=version, versionCode=9, timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),
              scope='opt-in native route alerts and labeler-only native announcement pages',
              apkSha256=sha(apk), testTotal=105, tests=tests, checks=checks,
              lint=dict(errors=0, warnings=1, warning='OldTargetApi'),
              voiceDefaultEnabled=False, voiceLanguages=['zh','en'], sourceChanges=changes,
              nativePlayImplementationsPerSample=6, templateSha256=sha(root/'app/src/main/assets/host-semantics.dat'),
              noVersionAllowlist=True, previousDeliveryPreserved=True,
              deviceInstalled=False, deviceTested=False, audioTested=False, navigationStarted=False, androidAutoTested=False,
              remaining=dict(intervalTimerAndColors='not-implemented: verified road corridor unavailable',
                             geoXpPointDetails='not-implemented: native object callback unavailable',
                             phoneAudioAndUi='user-only acceptance pending'),
              todoist=dict(parent='6hx2x9Q3VcrCc6Rr', alerts='6hx54WCPfCgHPmvJ', intervals='6hx54WJ9gpPWJQ3J',
                           details='6hx54WMGMVfW8GFr', verification='6hx54WQ4J5C3HCHr', manual='6hx2xFQRvW3cHpxr'))
report = root/'docs/verification/prototype-0.7.0.json'
report.write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
report.with_suffix('.md').write_text(f'''# CleverMap 0.7.0 原型本機驗證

{record['timeAsiaTaipei']}。本版包含可自行開啟的三段原生語音提醒與部分圖層的原生公告詳情；區間計時／範圍著色和GeoXP點選尚未完成。沒有安裝或操作手機、實際播報、新導航、Auto、帳戶／歷史讀取或Git發布。

APK SHA256：`{record['apkSha256']}`。版本code9，沿用原debug簽章，API102-only。交付[APK](../../dist/{version}/CleverMap-{version}-debug.apk)、[原始碼](../../dist/{version}/CleverMap-{version}-source.zip)、[SHA256](../../dist/{version}/SHA256SUMS.txt)。

## 本機結果

| 驗證 | 結果 |
| --- | --- |
| 離線APK建置 | 通過 |
| JVM測試 | 105，零失敗／錯誤／跳過，含17個新提醒情境 |
| Lint | 零錯誤，1項原有OldTargetApi警告；未改targetSdk／抑制警告 |
| Maps26.44正式解析與獨立DEX | 5341斷言 |
| Maps26.45正式解析與獨立DEX | 5293斷言 |
| 提醒原生契約 | 兩份APK各18斷言；每份解析6個原生播放實作 |
| APK封裝／語意資產／原生renderer | 506／12／11斷言 |
| 原0.6.2交付 | APK與source.zip雜湊不變；既有app/src檔無刪除 |

新增測試涵蓋三段門檻、跨段只留最近提醒、關閉與重複、過期與點位通過、改道、折返和GPS回退、最近點優先、m/s換算與速限邊界、零速／負值／過期／未知、科技項目與超速排除、語音內容控制、語系與區間參考點。這些測試不執行原生聲音或手機UI。

靜態契約使用未修改的Maps26.44.06.1006895251／1068856906、26.45.00.1011720968／1068868465，檢查正式解析索引、原生建構式、承認點與目前／候播槽、m/s寫入及換算、實際播放覆寫與點位callback。沒有用版本允許清單。這不保證任何未來宿主版本，也不能證明真實行車音訊優先權或畫面效果。

## 人工驗收與未完成範圍

提醒預設關閉，須在Maps「測速照相」原生設定中自行開啟。預設三段800／400／150公尺。先驗收原生距離編輯、保存／返回／主題，再驗收目前速度、未知狀態、原生播報中觸發／已有候播／合成延遲、轉彎前後、靜音／只提醒／藍牙、停止與改道。原生取消為非同步，實際切換與是否重疊仍未實機確認。參見[設計與行為界線](../prototype-0.7-design.md)。

點位詳情目前只接有原生物件callback的圖層；使用宿主完整原生設定頁顯示公開公告。仍須手機確認三類點位可點、原生返回與導航保存；GeoXP尚無此接線。沒有以普通圖釘或外部對話框聲稱完整地點詳情。

區間僅保留公告端點／參考點及接近提醒。25組端點不代表完整道路走廊，尚未啟動計時、平均速度或著色。原intervals／details／整體verification任務維持open；人工沿`6hx2xFQRvW3cHpxr`，僅由使用者勾選，原父也維持open。詳[工作檢查點](../../work/tracking-route-enhancements.json)。

## 證據與重現

原始輸出在[本機證據目錄](../../work/route-enhancements/implementation-v1)。交付verification保留最終建置、測試XML、lint、兩APK查核、簽章、資源及封裝輸出。離線建置入口為`build.ps1 -Offline`；語意／原生契約檢查工具為`GenerateHostSymbols`、`VerifyCrossVersion --parity`、`VerifyRouteEnhancements`。需要本機JDK、既有JADX依賴及自行取得的公開Maps APK，樣本APK不隨原始碼散布。歷史失敗與修正前證據留在work，沒有覆寫0.1–0.6.2。
''',encoding='utf-8')

delivery = root/'dist'/version
out = delivery/'verification'
out.mkdir(parents=True,exist_ok=True)
for p in [evidence/'build-verified.log', evidence/'manifest.txt', evidence/'resources.txt', evidence/'signature.txt',
          evidence/'generate-completion.txt', *[evidence/n for n in checks], lint, lint.with_suffix('.txt'),
          report, report.with_suffix('.md'), root/'docs/prototype-0.7-design.md', *test_files]:
    shutil.copyfile(p,out/p.name)
target = delivery/f'CleverMap-{version}-debug.apk'
shutil.copyfile(apk,target)
files=[root/n for n in ['.gitignore','AGENTS.md','README.md','settings.gradle','build.gradle','gradle.properties',
                        'gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for folder in ['app/src','gradle','tools','docs','data']:
    files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files=sorted(set(files))
archive=delivery/f'CleverMap-{version}-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist())==len(files)
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
(delivery/'SHA256SUMS.txt').write_text('\n'.join(f'{sha(p)}  {p.name}' for p in [target,archive])+'\n',encoding='utf-8')
tracking=root/'work/tracking-route-enhancements.json'
state=json.loads(read(tracking))
record.update(sourceFilesVerified=len(files),sourceSha256=sha(archive))
state.update(stage='prototype-0.7-local-delivery-manual-and-remaining-features-open',implementationDelivery=record,
             next='User phone/audio acceptance; continue original intervals/details/verification IDs. No new device permission granted.',
             pendingExternalWrites=[])
tracking.write_text(json.dumps(state,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(dict(apk=str(target),apkSha256=sha(target),sourceFiles=len(files),sourceSha256=sha(archive))))

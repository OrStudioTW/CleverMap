"""Package the verified settings and full-size capsule icon delivery."""
from pathlib import Path
import json,hashlib,shutil,zipfile,html,re
r=Path(__file__).resolve().parents[1];b=r/'work/capsule-enforcement-icons';d=b/'device';out=r/'dist/0.9.7-prototype';out.mkdir(exist_ok=True)
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def copy(p,q):q.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,q);assert sha(p)==sha(q)
a=load(b/'source-audit.json');f=load(d/'final-full-metadata.json');cleanup=load(d/'final-cleanup.json');prefs=load(d/'preference-final-review.json');scenes=load(d/'scene-review.json');media=load(d/'media-audit.json')
apk=r/'app/build/outputs/apk/debug/app-debug.apk';digest=sha(apk)
assert digest==a['apkSha256']==f['apkSha256']==cleanup['metadata']['apkSha256']=='c4a5c2cab37f9b9c29fba23a70bdd17bc115d0e4ec7600ebab386c5a9d39f1d0'
assert a['jvmTests']==307 and len(a['changed'])==4 and len(a['added'])==4 and len(a['unchanged'])==88
assert prefs['unchangedSwitches']==26 and prefs['unchangedSavedSummaries']==43 and scenes['largeIconScale']==1
assert all(cleanup[k] for k in ['temporaryUiRemoved','helperAbsent','rendererAbsent','navigationAbsent','recordingServerAbsent'])
assert all(v['fullDecode'] and v['video']==['h264'] and v['audio']==['aac'] for v in media) and len(media)==5
assert 'BUILD SUCCESSFUL' in (b/'build-code68-full-icons.log').read_text() and 'v2): true' in (b/'signature-code68.txt').read_text()
report=f'''# 0.9.7 設定重整與膠囊執法圖示

最終版本0.9.7-prototype／code68，2026-11-17。已安裝並獨立讀回Nothing A142／Android16／Maps26.46.00.1016872485。APK SHA-256 `{digest}`。

## 最終顯示

五種Blytza原始圖示放在膠囊內、上圈上方。上圈數字依使用者明確選擇，採用與圖示、距離相同的前方執法點公告速限；科技執法等類型有公告數字也會顯示。資料未提供、沒有候選、比對中、失敗或超出顯示距離時為「—」，不留下上一點的速限或圖示。語音對實際測速取締項目的判斷沒有改動。

| 類型 | Blytza 圖示 |
| --- | --- |
| 車距執法 | mipmap/abstandskontrolle |
| 固定式測速照相 | mipmap/festerblitzer |
| 經常出沒點 | mipmap/mobilerblitzer |
| 區間測速 | mipmap/sectioncontrol |
| 科技執法 | mipmap/rotlichtblitzer |

車距採來源明文的肯定執法描述，否定內容與泛稱科技執法不會猜成車距。移動式也使用mobilerblitzer。區間仍依來源分類，不推算新的起終點或道路範圍。

依最後兩次尺寸調整，圖示框由原0.42倍原生圓直徑，先放大至0.64倍，最終放到1.00倍；相較上一個大小再增加56.25%。距離文字與外框頂端向上保留空間，圖示與距離、紅圈均不重疊。兩個圓的中心、直徑與原生下圈文字維持原樣；沒有原生位置寫入。膠囊深色背景上的圖示保持白色。前次設定重整的「執法警報」底列仍依日夜主題顯示。

## 設定介面

本APK包含0.9.6已交付的全部設定調整：測速提醒子頁收納三類全部選項；更新狀態子頁拆列資料總覽、神盾及17個官方來源，並包含資料來源與授權；資料與狀態後新增除錯資訊，放導航狀態、Maps相容性、區間測速狀態；移除原型涵蓋範圍與主頁來源授權列；貢獻右側改為執法警報及Blytza圖示。前次完整證據保留在dist/0.9.6-prototype，沒有覆寫。

## 驗證與實機畫面

- 最終307項JVM測試通過；lint 0錯誤、1項既有OldTargetApi警告；46項APK完整性檢查、v2簽章通過。
- 對照0.9.6只有4個Java及4個新增PNG改動，88個既有main檔案位元相同。資料資產、警報／語音策略、更新排程與設定key/default未更動。五張圖示與Blytza原檔位元相同。
- 最終全尺寸APK實錄：固定式圖示、308公尺、公告60、Maps原生下圈0。主錄影為16-full-icons-with-audio.mp4。
- 同版本的較小圖候選在40km/h公開模擬中實錄固定式174公尺／60／原生39，以及通過第一點後切換下一點。這段03影片證明同點對應與切換，不作為最終圖示尺寸證據。
- 選單展開隱藏已錄得。兩次收合手勢曾未完全收合或拖移地圖，連原生時速圓也隱藏；這些即時斷言失敗不當成產品缺陷或通過。08原始影片108.5秒畫面已確認返回原生導航顯示時膠囊恢復：科技執法圖示、480公尺、未知公告速限「—」、原生0；沒有保留前一固定點的60。13-recovered-ring-frame.png直接擷取原片，未合成內容。
- 以最終正式NativeSpeedBadge／NavigationHudModel等5份完全相同原始碼，在Android Canvas產生五類、無候選與未知速限共7樣本；64568個下圈測試背景像素未被覆畫。範例的下圈39為測試背景，並非Maps實機時速。車距、經常出沒及區間本輪只作來源分類／繪圖驗證，不宣稱實際道路遇到。
- 最終重新啟動後26個不同開關與43項頁面摘要讀回一致（摘要包含狀態列）。原voice OFF、語速2倍、距離1公里、膠囊ON、區間估算ON、夜間模式、旋轉0/0、定位開啟均保留。模擬及繪圖助手已卸除、mock providers已移除、導航和錄影程序已停止、UI暫存已清除。
- 五支原始H264/AAC影片均完整解碼；本交付提供最終主片及相關較小圖候選驗證片。聲音來自真實系統輸出，不以此宣稱人工聽感、藍牙、車載或道路驗收。本輪未重跑DHU／Pixel／實車。

## 任務與原始證據

work/capsule-enforcement-icons及work/tracking-capsule-enforcement-icons.json保留原設定、候選版本、來源稽核、原片與失敗讀取／手勢紀錄。最初原生路段限速的候選已依使用者選擇改成同點公告速限，不作最終結果。助手第一次串流安裝停住，終止後查明未安裝才改非串流；繪圖工具一次同名Camera/Point編譯錯誤已修正；這些測試工具問題沒有改動正式產品行為。

工程實作6j2wGHvRxRRvRrFJ、驗證6j2wGHvppCx6vrrJ沿原父6hx2x9Q3VcrCc6Rr。人工6hx2xFQRvW3cHpxr為獨立任務，保持未完成且只由使用者勾選；原父及其他未完成HUD範圍保持開啟。
'''
(r/'docs/verification/prototype-0.9.7.md').write_text(report,encoding='utf-8');(out/'verification-report.md').write_text(report,encoding='utf-8')
copy(apk,out/'CleverMap-0.9.7-prototype-debug.apk')
images=out/'screenshots';images.mkdir(exist_ok=True)
for name in ['capsule-fixtures.png','capsule-closeup.png','16-full-icons-1.png','03-published-site-limit-1.png','04-after-first-site.png','05-menu-hidden.png','13-recovered-ring-frame.png','17-final-settings.png']:copy(d/name,images/name)
rec=out/'recordings';copy(d/'16-full-icons-with-audio.mp4',rec/'16-full-icons-with-audio.mp4')
for name in ['03-published-site-limit-with-audio.mp4','08-menu-restore-with-audio.mp4']:copy(d/name,out/'verification/recordings'/name)
proof=out/'verification'
for p in [b/'source-audit.json',b/'apk-checks-code68.json',b/'signature-code68.txt',b/'build-code68-full-icons.log',d/'preference-final-review.json',d/'scene-review.json',d/'final-full-metadata.json',d/'final-cleanup.json',d/'media-audit.json',d/'render-instrumentation.txt',d/'recovery-ring-candidate.json']:copy(p,proof/p.name)
(out/'preview.html').write_text('''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>0.9.7 膠囊執法圖示</title><style>body{font:17px system-ui;max-width:1200px;margin:28px auto;padding:0 20px;background:#eef3f5;color:#17252d;line-height:1.75}figure{background:#fff;border-radius:14px;margin:20px 0;padding:20px}img{max-width:100%;max-height:720px}video{max-width:100%;max-height:80vh}a{color:#176d80}.row{display:flex;gap:20px;align-items:flex-start;flex-wrap:wrap}.close{max-width:190px}</style><h1>膠囊執法圖示：最終放大版</h1><p>圖示置於上圈上方，圖示框與上圈直徑相同；數字為同一前方執法點的公告速限。沒有公告值則顯示—。保留Maps原生下圈。</p><p><a href="CleverMap-0.9.7-prototype-debug.apk">下載APK</a> · <a href="verification-report.md">驗證報告</a> · <a href="../0.9.6-prototype/preview.html">前次設定重整</a></p><figure><figcaption>最終五類正式Android繪圖範例；下圈39為測試背景，非實機時速</figcaption><a href="screenshots/capsule-fixtures.png"><img src="screenshots/capsule-fixtures.png"></a></figure><div class="row"><figure><figcaption>最終實機：308公尺／公告60／原生0</figcaption><a href="screenshots/16-full-icons-1.png"><img src="screenshots/capsule-closeup.png" class="close"></a></figure><figure><figcaption>最終全尺寸實機錄影：公開靜止模擬，含真實系統音軌</figcaption><video controls preload="metadata" src="recordings/16-full-icons-with-audio.mp4"></video></figure></div><details><summary>40km/h同點對應與切換（較小圖候選）</summary><p>174公尺／60／Maps原生39；本片不代表最終尺寸。</p><video controls preload="metadata" src="verification/recordings/03-published-site-limit-with-audio.mp4"></video><img src="screenshots/03-published-site-limit-1.png"></details><details><summary>選單、拖移地圖與恢復（較小圖候選）</summary><p>手勢曾拖移地圖，原生圓亦隱藏。原片108.5秒確認恢復科技圖示／480公尺／未知速限—；不留前一點60。</p><video controls preload="metadata" src="verification/recordings/08-menu-restore-with-audio.mp4"></video><img src="screenshots/13-recovered-ring-frame.png"></details><p>307項測試／26開關與43頁面摘要重啟讀回；暫時工具已清理。人工驗收保留待使用者親自確認。</p></html>''',encoding='utf-8')
with zipfile.ZipFile(r/'dist/0.9.6-prototype/CleverMap-0.9.6-prototype-source.zip') as z:names=set(z.namelist())
names.update(p.relative_to(r).as_posix() for p in (r/'app/src').rglob('*') if p.is_file())
names.update(['tools/package_v097.py','docs/verification/prototype-0.9.7.md'])
probe=b/'renderprobe'
names.update(p.relative_to(r).as_posix() for p in (probe/'src').rglob('*') if p.is_file())
names.update((probe/n).relative_to(r).as_posix() for n in ['build.gradle','settings.gradle','gradle.properties'])
files=[r/n for n in sorted(names) if (r/n).is_file()];archive=out/'CleverMap-0.9.7-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
 for p in files:z.write(p,p.relative_to(r).as_posix())
with zipfile.ZipFile(archive) as z:
 for p in files:assert z.read(p.relative_to(r).as_posix())==p.read_bytes()
summary=dict(version='0.9.7-prototype',code=68,apkSha256=digest,sourceSha256=sha(archive),sourceFileByteChecks=len(files),jvmTests=307,lintErrors=0,lintExistingWarnings=1,apkChecks=46,unchangedMainFiles=88,iconScale=1.0,originalIconScale=0.42,previousIconScale=0.64,allFiveIconsSourceExact=True,limitSource='same upcoming enforcement point as icon and distance',unchangedSwitches=26,unchangedPageSummaries=43,finalDeviceClean=True,manualAccepted=False)
for p in [out/'verification-report.json',r/'docs/verification/prototype-0.9.7.json']:p.write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
manifest={p.relative_to(out).as_posix():sha(p) for p in out.rglob('*') if p.is_file() and p.name!='manifest.json'};(out/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
for name,digest in manifest.items():assert sha(out/name)==digest
for ref in re.findall(r'(?:src|href)="([^"]+)"',(out/'preview.html').read_text(encoding='utf-8')):assert (out/ref).is_file(),ref
old=r/'dist/0.9.6-prototype'
for name,digest in load(old/'manifest.json').items():assert sha(old/name)==digest,'Earlier delivery changed '+name
print('PASS packaged',len(files),'source files;',len(manifest),'manifest entries; all preview links and earlier0.9.6 preserved')

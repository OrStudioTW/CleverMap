"""Package the verified road classifications and detailed enforcement vectors."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import hashlib,json,shutil,zipfile,re

ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/road-context-icons';OUT=ROOT/'dist/0.10.0-prototype'
OUT.mkdir(exist_ok=True)
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
checks=load(BASE/'apk-checks-code71.json');parity=load(BASE/'production-parity.json');audit=load(BASE/'source-audit.json')
apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
assert sha(apk)==checks['apkSha256'] and checks['code']==71
assert checks['jvmTests']==326 and checks['jvmFailures']==checks['jvmSkipped']==checks['lintErrors']==0
assert len(checks['checks'])==196 and checks['lintWarnings']==['OldTargetApi']
assert parity['newCameras']==6313 and len(parity['kindChanges'])==46 and parity['explicitEnds']==109

def copy(src,dst):
    dst.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(src,dst);assert src.read_bytes()==dst.read_bytes()

report=f'''# 0.10.0 道路細分類與科技執法圖示

2026-11-17，0.10.0-prototype／code71。APK SHA-256 `{checks['apkSha256']}`。

## 已完成的行為

- 六種來源細分類：AEA高架上方、AEB高架下方、AFW高速公路、AKF平面道路、ALF快車道、ALS慢車道。維度可並列，旗標空白正規化，未知保留；上下或快慢標記同時出現時明示衝突。
- 地圖標籤第二行、原生路線詳情及點位詳情顯示道路分類；速限文字／執法項目繼續顯示。地圖多行標籤保留原圖示世界中心錨點；圖示可見性仍受Maps原生labeler碰撞、縮放及原有開關控制。
- 相近科技執法提醒只有道路分類完全相同、沒有衝突才可依原距離／地址／項目規則合併；已知與未知、高架上下、快慢不同不合併。兩者都未知保留原合併規則，不破壞原路口去重。
- 闖紅燈、違規左轉、車距蒐證、違規停車／臨停、噪音取締統一屬科技執法並由科技開關控制；攝影蒐證同屬科技。區間AVG維持原區間類型。具有數字的科技點仍顯示原公告數字，但不憑此產生超速語音或下圈警告；官方資料明確取締超速者保留原判斷。
- 單一項目選用專圖；多項／AMD使用中性相機圖與完整已知項目文字，地圖短標籤顯示多項取締，避免把通用科技誤畫成只取締闖紅燈。

## 圖稿依使用者最後決定

| 項目 | 處理 |
| --- | --- |
| 闖紅燈 | 沿用原本已完成的科技執法圖稿；原SVG、膠囊XML、地圖XML位元相同，改對應明確闖紅燈分類 |
| 違規左轉、車距蒐證、違規停車／臨停、噪音取締 | 四張新製Blytza風格向量 |
| 攝影蒐證 | 依Blytza `mipmap/polizeikontrolle` 原警員與指揮牌描摹成向量，紅色保留 |

交付各六張SVG深色／白紅稿及Android向量稿；App共12個map／badge向量資源。全部圖稿都是路徑，沒有內嵌點陣或字型；references中的PNG是來源追溯，未作App圖示。日間地圖深色、夜間淺色，膠囊白紅，紅色路徑不整張tint掉。原素材權利不變。

## 道路判斷的明確限制

**目前沒有已核實的路線道路層級／車道來源，尚未實作依目前行駛層級自動排除另一層道路的候選。** 既有宿主契約給RouteMatcher的是經緯度折線，不能僅憑座標、高度、速限或道路名稱猜高架與快慢車道。來源細分類已參與顯示及提醒合併判斷；幾何／方向候選仍保留，詳情明示道路比對未確認。不能將這版宣稱為完整道路／車道識別。

來源證據：神盾留存3.8.9/code245的wl4.java:4457–4481與4548–4553，分別映射六旗標至ext_freeway/ext_flatroad/ext_fastlane/ext_slowlane/ext_elevated_above/ext_elevated_below；實際宿主幾何契約在Host.java與RouteEngine.java:231–239。完整審查見附帶road-review.md。

## 資料與驗證

- 實際production Java parser重跑內建cursor6654資料：原6312點位的ID／座標／道路名稱／方向／公告數字／位置角色／來源逐項不變；40ADT及6ACC從SPEED改為TECHNOLOGY，另外保留1筆零速限明確ACC，共6313。來源資料資產本身未修改，109個明確區間終點保留。不是本次手機或伺服器最新快取全量。
- 已映射點位的道路標記數：高架上47／下118／高速2／平面47／快82／慢39；類別可重疊，未知5978。不代表來源所有有效列都可映射成執法點。
- 326項JVM測試全部通過，0失敗／0跳過；196項APK／來源／簽章／編譯圖稿檢查通過。lint 0錯誤／1項既有OldTargetApi；v2有效且與前版同簽章。
- main相對0.9.9為11檔變更、14新增、4個已取代的production圖稿移除、86檔位元不變。原圖稿在原素材目錄與舊版交付保留。NativeSpeedBadge、RouteEngine、宿主契約、來源更新傳輸、資料資產、語音播放排程與原膠囊尺寸錨點未變；build.gradle只升版本。
- 對實際APK的12份向量核對path／平移／配色引用，分別重建日夜地圖與膠囊預覽；紅色存在、六設計不同。新圖SVG與編譯XML重建最多2/255通道捨入差；重用紅燈以原圖稿／XML位元相同為依據，SVG與aapt文字重建在五個邊緣alpha像素可差14/255，不修改原圖。
- 初次建置因本機daemon連線失敗，授權後離線重試成功；初版相同placeholder候選已否決並保留在work/rejected證據，未交付。驗證器一度把aapt六位有效數字與SVG邊緣alpha當成精確相等，修正讀取精度後通過，原failed logs保留。最終原圖重用／四新圖／來源描摹以本次有效證據為準。
- 本輪未安裝或操作手機、未做新DHU／實車／道路／聽感驗收，未發佈Git。所有預覽是來源或實際APK向量重建，**不是實機截圖**。

## 追蹤

原父6hx2x9Q3VcrCc6Rr／project6hGgFXg25p8QJmxr／section6hx2x86chpwrxj5J／thread01a1e5e5-0c4a-7962-a589-558169a70c8b。
道路實作6j2x6r6V4gJJxVRr、圖稿整合6j2x6r9CcqPVPpHr、自動驗證6j2x6rCrp8wxw7HJ；獨立人工6hx2xFQRvW3cHpxr由使用者親自勾選，父與原其他範圍保持未完成。checkpoint work/tracking-road-context-icons.json。安裝後的原生顯示／道路使用確認仍待人工；自動道路層級排除未完成。
'''
(ROOT/'docs/verification/prototype-0.10.0.md').write_text(report,encoding='utf-8')
(OUT/'verification-report.md').write_text(report,encoding='utf-8')
copy(apk,OUT/'CleverMap-0.10.0-prototype-debug.apk')
for name in ['compiled-icons.png','production-parity.json','source-audit.json','apk-checks-code71.json','signature-code71.txt','manifest-code71.txt','road-review.md','build-code71-final.log']:
    copy(BASE/name,OUT/('verification' if name.endswith(('.json','.txt','.log')) else '')/name)
for name in ['six-icons.png','police-source-comparison.png','asset-audit.json']:
    copy(BASE/'icons-preview'/name,OUT/'artwork'/name)
for p in (ROOT/'assets/icons/enforcement-detailed').rglob('*'):
    if p.is_file():copy(p,OUT/'vectors'/p.relative_to(ROOT/'assets/icons/enforcement-detailed'))
vectorzip=OUT/'CleverMap-enforcement-vectors.zip'
with zipfile.ZipFile(vectorzip,'w',zipfile.ZIP_DEFLATED) as z:
    for p in sorted((OUT/'vectors').rglob('*')):
        if p.is_file():z.write(p,p.relative_to(OUT/'vectors').as_posix())
with zipfile.ZipFile(vectorzip) as z:
    for p in (OUT/'vectors').rglob('*'):
        if p.is_file():assert z.read(p.relative_to(OUT/'vectors').as_posix())==p.read_bytes()

(OUT/'preview.html').write_text('''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>CleverMap 0.10.0 道路分類與執法圖示</title><style>body{font:18px system-ui;line-height:1.8;color:#18252d;background:#edf0f2;max-width:1480px;margin:28px auto;padding:0 20px}a{color:#075bac}figure,aside{margin:24px 0;background:white;padding:22px;border-radius:14px}img{max-width:100%;height:auto}.links{display:flex;gap:18px;flex-wrap:wrap}</style><h1>道路細分類與科技執法圖示</h1><p>0.10.0-prototype · 2026-11-17</p><nav class="links"><a href="CleverMap-0.10.0-prototype-debug.apk">下載 APK</a><a href="CleverMap-enforcement-vectors.zip">下載 SVG／Android 向量素材</a><a href="CleverMap-0.10.0-prototype-source.zip">下載原始碼</a><a href="verification-report.md">完整驗證報告</a></nav><aside><b>道路分類：</b>高架上方／下方、高速公路、平面道路、快車道、慢車道已加入地圖及詳情，並防止不同分類提醒被合併。<p><b>尚未提供自動分辨目前行駛的高架層級與車道：</b>路線沒有已確認的層級／車道資料時保留候選，避免誤刪提醒。</p></aside><figure><figcaption>闖紅燈沿用原科技執法圖稿；違規左轉／車距／停車／噪音為新製圖稿。攝影蒐證由 polizeikontrolle 轉成向量，紅色保留。這些項目均屬科技執法。</figcaption><img src="compiled-icons.png" alt="六種圖示的實際APK重建"><p>上排：日間地圖；中排：夜間地圖；下排：膠囊。各圖附32／48px小圖。這是編譯向量重建，非實機截圖。</p></figure><figure><figcaption>攝影蒐證：左為 Blytza 原圖、右為向量描摹。保留警員與紅色指揮牌。</figcaption><img src="artwork/police-source-comparison.png" alt="polizeikontrolle原圖與向量"></figure><aside>326 項測試、196 項APK／來源／圖稿檢查通過；尚未安裝實機。點位原公告數字保留，但科技項目不會只憑數字被當作超速取締。</aside></html>''',encoding='utf-8')

with zipfile.ZipFile(ROOT/'dist/0.9.9-prototype/CleverMap-0.9.9-prototype-source.zip') as z:names=set(z.namelist())
for folder in ['app/src','assets/icons/enforcement-detailed']:
    names.update(p.relative_to(ROOT).as_posix() for p in (ROOT/folder).rglob('*') if p.is_file())
names.update(['tools/package_v0100.py','tools/create_context_enforcement_vectors.py','tools/verify_road_context_icons.py','tools/ExportRoadContexts.java','docs/verification/prototype-0.10.0.md'])
files=[ROOT/n for n in sorted(names) if (ROOT/n).is_file()]
archive=OUT/'CleverMap-0.10.0-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(ROOT).as_posix())
with zipfile.ZipFile(archive) as z:
    for p in files:assert z.read(p.relative_to(ROOT).as_posix())==p.read_bytes()
summary={'version':'0.10.0-prototype','code':71,'generatedAt':datetime.now(timezone(timedelta(hours=8))).isoformat(),'apkSha256':sha(apk),'sourceSha256':sha(archive),'vectorZipSha256':sha(vectorzip),'sourceFileByteChecks':len(files),'jvmTests':326,'apkChecks':196,'lintErrors':0,'lintWarnings':['OldTargetApi'],'sourceMainUnchanged':86,'sourceMainChanged':11,'sourceMainAdded':14,'sourceMainRemovedSupersededVectors':4,'productionCameras':6313,'originalIdentityCoordinateParity':6312,'technologyKindCorrections':46,'explicitIntervalEnds':109,'automaticRoadLevelFilter':False,'deviceTest':False,'manualAccepted':False,'redLightReusedExactly':True,'parentId':'6hx2x9Q3VcrCc6Rr','manualId':'6hx2xFQRvW3cHpxr'}
for p in [OUT/'verification-report.json',ROOT/'docs/verification/prototype-0.10.0.json']:p.write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
links=re.findall(r'(?:src|href)="([^"]+)"',(OUT/'preview.html').read_text(encoding='utf-8'))
assert all((OUT/link).is_file() for link in links)
manifest={p.relative_to(OUT).as_posix():sha(p) for p in sorted(OUT.rglob('*')) if p.is_file() and p.name!='manifest.json'}
(OUT/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps({**summary,'manifestFiles':len(manifest),'previewLinks':len(links)},ensure_ascii=False,indent=2))

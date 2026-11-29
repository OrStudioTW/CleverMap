"""Package typed map markers, explicit interval ends and bounded taxonomy research."""
from pathlib import Path
from datetime import datetime, timezone, timedelta
import hashlib,json,shutil,zipfile,re

ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/map-enforcement-icons';OUT=ROOT/'dist/0.9.9-prototype'
OUT.mkdir(exist_ok=True)
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
def copy(p,q):
    q.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,q);assert p.read_bytes()==q.read_bytes()
checks=load(BASE/'apk-checks-code70.json');audit=load(BASE/'source-audit.json')
parity=load(ROOT/'work/aegis-enforcement-taxonomy/production-parity.json')
taxonomy=load(ROOT/'work/aegis-enforcement-taxonomy/taxonomy-audit.json')
apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
assert sha(apk)==checks['apkSha256'] and checks['code']==70 and len(checks['checks'])==116
assert checks['jvmTests']==313 and checks['jvmFailures']==checks['lintErrors']==0
assert len(audit['changed'])==7 and len(audit['added'])==5 and len(audit['unchanged'])==89 and not audit['removed']
assert parity['productionCameras']==6312 and parity['sameOriginalFields'] and len(parity['iconChanges'])==46
assert sha(ROOT/'dist/0.9.8-prototype/CleverMap-0.9.8-prototype-debug.apk')=='557f45b4e3ace2e3193f91ac13725179b9193e7a750e80733cecc3db4c288bb5'
new=load(ROOT/'work/aegis-enforcement-taxonomy/production-code70.json')
ends=[r for r in new['rows'] if r['position']=='END']
assert len(ends)==109 and all(r['icon']=='SECTION' and r['kind']=='SECTION' for r in ends)
endpoint_proof={'source':'shipped snapshot cursor6654','explicitProviderEnds':109,
 'allHaveSectionIcon':True,'originalFieldsUnchanged':True,
 'startEndReferenceTextSource':'unchanged Settings.label / type_section_start,end,reference',
 'lifecycleTests':['intervalStartEndAndReferenceKeepTheirOriginalLabelsAndSeparateStyles','passingIntervalStartKeepsItsFutureEndUntilTheEndIsPassed'],
 'routeScope':'selected-route candidates only; original visibility and passed gates retained',
 'noInventedEnds':True,'deviceTest':False}
(BASE/'endpoint-proof.json').write_text(json.dumps(endpoint_proof,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
report=f'''# 0.9.9 地圖執法分類圖示與區間終點

版本0.9.9-prototype／code70，2026-11-17。APK SHA-256 `{checks['apkSha256']}`。

## 顯示變更

手機預覽／導航與車載共用NativePlaceLayer，依點位選用固定、機動／經常出沒、一般科技、區間、車距5種向量。地圖主色日間深色、夜間淺白，科技紅燈與車距紅弧保留。每個視窗使用自己Resources的密度／日夜設定，獨立於其他視窗及全域設定。膠囊圖示尺寸／位置與原生時速圈不變。

樣式快取及Place相等判斷納入icon；相同「60」文字的不同類型不共用錯圖，來源分類更新而文字相同也會釋放舊自有handle再建立。原速限／類型label函數、徽章繪字及world-center配置保留，點位完整詳情程式未改。位置、方向、開關、候選、通過移除、路線與語音策略未改。

## 來源分類研究

沿神盾3.8.9/code245與目前內建cursor6654快照稽核42代碼、7488有效主庫ID。原d類型、m功能碼、n額外參數與p道路名稱分開處理，不由速限猜違規。ADT明確車距40列、ACC攝影蒐證6個現有候選修正顯示；其他未有專圖者保留通用科技及原文字，AOC/ADS/AW1/AS等語意未確定者不臆測。

以0.9.8封存來源與0.9.9正式編譯class各自執行production解析，6312Camera原ID、座標、地址、方向、速限、kind、position、description、source逐欄完全相同。僅46個顯示icon變更，不加入舊解析排除的106列。Camera.kind及既有語音判斷保留，不能宣稱已修正舊語音對車距等點位的分類。

研究、逐點CSV、未知碼與未來新圖示清單在[研究目錄](../aegis-enforcement-taxonomy-2026-11-17/preview.html)與docs/research/aegis-enforcement-taxonomy-20261117.md。噪音／一般多項科技優先，其餘左轉、臨停、車道、攝影、地磅等依證據分級。官方產品宣稱、留存實際樣本與待核推論分開；不是現在服務端或手機最新快取全量。研究本輪不聯絡神盾點位服務或讀手機。

## 區間終點

沿原明確座標與獨立ID保留109個神盾終點，使用區間圖示及原「區間公告終點」文字；起點、終點、參考點文字與快取樣式分開。回歸確認通過起點後未到終點仍保留、通過終點後移除。來源缺少終點者保持參考點，不憑距離或道路推算。顯示仍受原所選路線匹配／方向／可見性控制，不能保證原生labeler在所有縮放與碰撞情況都顯示。

## 驗證與限制

- 313項JVM測試通過，lint 0錯誤／1項既有OldTargetApi警告；116項APK／來源／重建圖示檢查與v2簽章通過，簽章憑證與前版相同。
- 相對0.9.8，main 7Java改、5map向量新增、89main位元相同；資料資產／語音策略／原圖資未更換。build.gradle僅版本升級。
- 實際APK解出的地圖向量核對路徑、配色引用、日夜表及紅色路徑；預覽以compiledXML→SVG/resvg重建，文字／地圖背景是測試示意，非Android runtime或手機截圖。
- 未安裝或操作手機、未做新DHU／車載／真實道路／人工聽感驗收，未發佈Git。自動驗證不能代替使用者安裝後的外觀及原生labeler可見性確認。
- 初期兩次測試對原車距資料有錯誤假設（以為全部經常出沒、未包含ADT;AOC），已修正測試，原failed logs保留。最終313全部通過；一次過早讀取未完成build的驗證失敗也留存，未當產品失敗或最終證據。

工程6j2wv9CcrW3p3MFr、驗證6j2wv9F6W2pm98hJ、研究6j2wvXHrRWWRXP5J、終點6j2x2PwXj29h9QFJ沿原父6hx2x9Q3VcrCc6Rr／section6hx2x86chpwrxj5J／thread01a1e599-8ab4-73d3-86c5-86b2a8423beb。人工6hx2xFQRvW3cHpxr保持獨立user-only，代理不勾選；父與原其他範圍保持開啟。checkpoint work/tracking-map-enforcement-icons.json。
'''
for p in [ROOT/'docs/verification/prototype-0.9.9.md',OUT/'verification-report.md']:p.write_text(report,encoding='utf-8')
copy(apk,OUT/'CleverMap-0.9.9-prototype-debug.apk')
for n in ['map-icons-day-night.png','interval-endpoints-preview.png','compiled-icons-preview.png']:copy(BASE/n,OUT/n)
for n in ['source-audit.json','apk-checks-code70.json','endpoint-proof.json','signature-code70.txt','manifest-code70.txt','badging-code70.txt','build-code70-final-themed-endpoints.log']:
    copy(BASE/n,OUT/'verification'/n)
copy(ROOT/'work/aegis-enforcement-taxonomy/production-parity.json',OUT/'verification/production-parity.json')
(OUT/'preview.html').write_text('''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>0.9.9 地圖執法點分類圖示</title><style>body{font:17px system-ui;max-width:1200px;margin:28px auto;padding:0 18px;line-height:1.8;background:#f1f3f5;color:#17202a}figure{background:white;padding:20px;margin:24px 0;border-radius:12px}img{max-width:100%;height:auto}a{color:#075cb6}</style><h1>0.9.9 地圖執法點分類圖示</h1><p>地圖依5種類型換圖，保留原速限／執法文字及詳情。白色版本保留紅色圖樣，日間深色、夜間淺白；起點、終點與參考點各自顯示原文字。</p><p><a href="CleverMap-0.9.9-prototype-debug.apk">下載APK</a> · <a href="CleverMap-0.9.9-prototype-source.zip">下載來源</a> · <a href="verification-report.md">驗證報告</a> · <a href="../aegis-enforcement-taxonomy-2026-11-17/preview.html">神盾研究與未來圖示清單</a></p><figure><figcaption>地圖日夜樣式示意：圖示從實際APK解出，背景與文字字體為測試示意，非實機截圖。</figcaption><img src="map-icons-day-night.png" alt="五種圖示日夜模式"></figure><figure><figcaption>區間起點／終點／參考點：原文字分別顯示。來源有明確終點才保留終點，通過起點不會提前移除未到終點。</figcaption><img src="interval-endpoints-preview.png" alt="區間起點終點參考點"></figure><p>313項測試／116項APK與資源檢查／6312筆原欄位逐項對照通過；本輪未安裝手機，原生labeler在實機可見性仍待使用者確認。</p></html>''',encoding='utf-8')
with zipfile.ZipFile(ROOT/'dist/0.9.8-prototype/CleverMap-0.9.8-prototype-source.zip') as z:names=set(z.namelist())
names.update(p.relative_to(ROOT).as_posix() for p in (ROOT/'app/src').rglob('*') if p.is_file())
names.update(['tools/package_v099.py','tools/verify_map_enforcement_icons.py','tools/audit_aegis_taxonomy.py','tools/write_aegis_taxonomy_report.py','tools/ExportAegisTaxonomy.java','docs/verification/prototype-0.9.9.md','docs/research/aegis-enforcement-taxonomy-20261117.md'])
files=[ROOT/n for n in sorted(names) if (ROOT/n).is_file()];archive=OUT/'CleverMap-0.9.9-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(ROOT).as_posix())
with zipfile.ZipFile(archive) as z:
    for p in files:assert z.read(p.relative_to(ROOT).as_posix())==p.read_bytes()
summary={'version':'0.9.9-prototype','code':70,'generatedAt':datetime.now(timezone(timedelta(hours=8))).isoformat(),'apkSha256':sha(apk),'sourceSha256':sha(archive),'sourceFileByteChecks':len(files),'jvmTests':313,'apkChecks':116,'lintErrors':0,'lintWarnings':['OldTargetApi'],'unchangedMainFiles':89,'sourceFieldParityCameras':6312,'displayIconChanges':46,'explicitProviderIntervalEnds':109,'deviceTest':False,'manualAccepted':False,'signerUnchanged':True,'old098ApkUnchanged':True}
for p in [OUT/'verification-report.json',ROOT/'docs/verification/prototype-0.9.9.json']:p.write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
links=re.findall(r'(?:src|href)="([^"]+)"',(OUT/'preview.html').read_text(encoding='utf-8'))
assert all((OUT/link).is_file() for link in links)
manifest={p.relative_to(OUT).as_posix():sha(p) for p in sorted(OUT.rglob('*')) if p.is_file() and p.name!='manifest.json'}
(OUT/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps({**summary,'manifestFiles':len(manifest),'previewLinks':len(links)},ensure_ascii=False,indent=2))

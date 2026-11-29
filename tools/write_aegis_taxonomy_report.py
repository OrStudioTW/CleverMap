"""Publish the bounded taxonomy audit and an offline searchable reference."""
from pathlib import Path
import csv, hashlib, html, json, shutil

ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/aegis-enforcement-taxonomy'
OUT=ROOT/'dist/aegis-enforcement-taxonomy-2026-11-17';OUT.mkdir(exist_ok=True)
a=json.loads((BASE/'taxonomy-audit.json').read_text(encoding='utf-8'))
old=json.loads((BASE/'production-code69.json').read_text(encoding='utf-8'))
new=json.loads((BASE/'production-code70.json').read_text(encoding='utf-8'))
old_rows={r['id']:r for r in old['rows']};changes=[]
assert old['cameras']==new['cameras']==6312
for row in new['rows']:
    previous=old_rows[row['id']]
    assert {k:v for k,v in row.items() if k!='icon'}=={k:v for k,v in previous.items() if k!='icon'}
    if row['icon']!=previous['icon']:changes.append({'id':row['id'],'before':previous['icon'],'after':row['icon']})
assert len(changes)==46
parity={'productionCameras':6312,'sameOriginalFields':True,'sameCandidateIds':True,
        'sameLimitsAndDescriptions':True,'sameKindsAndPositions':True,'iconChanges':changes,
        'newIcons':new['icons'],'baselineIcons':old['icons']}
(BASE/'production-parity.json').write_text(json.dumps(parity,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
definitions=a['flags']
def table(items):
    return '\n'.join(f"| {d['code']} | {d['label']} | {d['activeType123Records']} | {d['activeRecords']} | {d['audioResource'] or '待核'} | {d['gap']} |" for d in items)
report=f'''# 神盾執法點類型研究與圖示缺口（2026-11-17）

結論：以原始類型、功能旗標與具體文字分層判斷，不能只靠速限或相機外形。神盾的固定／移動／經常出沒是設備出現方式，和噪音／車距／闖紅燈等取締項目是兩個維度。現有五圖示適合當主圖示，無法完整表達全部項目；新增圖示清單如下，沒有自動新增任何警報或導入其他地點。

## 來源與範圍

- 留存神盾Android 3.8.9/code245，base.apk SHA256 `{a['apkSha256']}`。本次未讀取或操作手機，不能據此聲稱目前手機仍安裝此版本。
- 目前專案內建神盾快照SHA256 `{a['snapshotSha256']}`，base6597/cursor6654；8,562原始ID，1,074刪除，7,488有效紀錄。1/2/3類共6,309列，其中舊解析器映射6,203主列；其餘106列仍排除。區間另產生109個明確終點，實際Camera共6,312。這是留存快照稽核，不是全台唯一設備數、現在服務端全量或手機6666快取的數量。
- 官方產品頁列出多種固定與機動取締項目，Google Play也另列行人優先功能；它們證明產品宣稱的範圍，不能替單筆資料證明實際取締用途。[官方說明](https://inmirai.com/)／[開發者商店頁](https://play.google.com/store/apps/details?hl=zh_TW&id=tw.com.ainvest.outpack)。
- APK原始欄位以`kp4`模型核對；`wl4.U0`解讀旗標、`wl4.j0`將代碼連到提示資源；`ap4.b`與`wn4`顯示優先選擇。反編譯`wl4`部分switch有工具警告，未把破損switch中的數值case當成額外語意；單筆音訊資源名只證明該提示路徑，不是完整法律取締規則。

## 判斷順序與保留原文

1. `d`決定原資料出現方式：1固定、2移動、3經常出沒；0刪除不顯示。5/6/7是路段／地點／CCTV等其他提醒，本輪不當作執法設備自動匯入。
2. `m`是分號功能碼：AVG為區間；ADT為車距蒐證；ABR、ANR、ADL分別對應闖紅燈、噪音、違規左轉；AMD只確定是多項科技取締，不能由這個碼猜出全部違規。ACC只確定有攝影蒐證，具體違規未知。
3. `i`保留來源公告速限；有數值不表示該設備一定取締超速，零值也不能補成道路推測速限。
4. `n`含額外參數，例如`add_voice`、區間起終點及長度；`p`是名稱／道路。自由文字須看肯定／否定及上下文。不得把高速公路、快慢車道、高架、隧道或匝道屬性直接翻成違規項目。
5. 允許多項標籤。這批資料的結構化取締碼沒有複合組合，但AMD本身就可能包含多項；不能因此說一個點只取締一項。原有速限／標籤／完整詳情維持原字串，顯示分類另帶原始功能碼，不覆寫原文字。

直接以0.9.8封存原始碼和0.9.9正式編譯class各自執行AegisData解析：6,312個Camera的原ID、座標、地址、方向、速限、kind、position、描述及source逐欄完全相同。只有46個主點的顯示圖示變更（40車距、6攝影蒐證）。程式資料欄位保留，不把完整描述改寫成圖示名稱。

## 取締碼與現有圖示

以下「1/2/3列數」只計固定／移動／經常出沒；「全部有效」也包含其他提醒。零筆代表這批樣本未出現，不代表神盾不支援。

| 功能碼 | 來源可支持的意思 | 1/2/3列數 | 全部有效 | APK提示資源 | 圖示缺口 |
| --- | --- | ---: | ---: | --- | --- |
{table(d for d in definitions if d['role'].startswith('enforcement'))}

AVG→區間圖示；ADT→車距圖示；ABR→現有紅燈圖示；固定測速與機動／經常出沒沿原兩種相機。一般科技、噪音、違規左轉、攝影蒐證目前暫用科技主圖示，完整項目仍以文字為準，不能把通用紅燈圖樣當作「只取締闖紅燈」。

這批6,203已映射主列按顯示主圖示分配：固定3,160、機動／經常出沒1,540、通用科技1,353、區間110、車距40；另有109個區間終點。ADT40列的舊顯示未取得原始功能碼，因此沒有進入車距圖示。此次圖示整合只把原功能碼帶到顯示層，保留原資料候選、Camera.kind、公告數字、描述、語音判斷；語音對這些項目的舊分類是後續獨立稽核範圍，不能冒稱已一併修正。

## 尚未設計的圖示與未來新增清單

| 項目 | 證據／目前樣本 | 建議與界線 |
| --- | --- | --- |
| 噪音取締 | ANR 308列：固定256、移動1、經常出沒51 | 優先設計獨立噪音圖示；保留機動方式，不把308列全算固定設備 |
| 一般科技／多項違規 | AMD 911列 | 設計中性科技主圖示；闖紅燈專圖只給明確ABR；細項可多標籤 |
| 違規左轉 | ADL，APK提示路徑已確認；目前樣本0列 | 預留禁止左轉圖示，資料出現再採用 |
| 違規停車／臨停 | 官方介紹及APK ANP→ext_no_parking；目前1/2/3樣本0列 | 預留停車取締圖示，不能把未確認BRP逕當固定臨停設備 |
| 違規變換車道／多向監測 | 官方介紹確認；此樣本無可直接證實的專用取締碼 | 預留車道圖示，先補明確資料契約；ALF/ALS只是快慢車道屬性 |
| 攝影蒐證 | ACC 7列，其中6列已在原候選內 | 可新增攝影蒐證圖示；不能擅稱特定違規或測速 |
| 地磅／重量稽查 | APK文案與DEX有地磅站文字；無已證實功能碼映射 | 可列未來圖示候選，不能擅把AW1或ADS翻成地磅 |

### 必須保留待核的代碼

| 功能碼 | 來源可支持的意思 | 1/2/3列數 | 全部有效 | APK提示資源 | 狀態 |
| --- | --- | ---: | ---: | --- | --- |
{table(d for d in definitions if d['role']=='unresolved')}

AOC有360列且指向ext_offcar，但英文資源名不足以確認是否屬取締項目；ADS、AW1及AS系列同理。它們保留原碼及現有顯示，不臆測中文取締名稱，也不把道路／裝置狀態各自都算成應新增的執法類型。
| 地磅／重量稽查 | APK字串「地磅站」與cam_fix_descript；功能碼未建立可靠關聯 | 列待核；不把ADS、AW1或字面ext_siwu強行解釋為地磅 |
| 行人優先 | 官方介紹及BRF 2筆其他提醒 | 可研究獨立提示圖示；目前不把它們稱為未禮讓行人取締設備 |
| 匝道攝影 | 官方介紹；ARM22為匝道屬性 | 預留匝道蒐證圖示，但ARM本身不足以證明執法用途 |
| 臨檢／警車／手持設備／三腳架／機動噪音車 | 官方介紹；2/3只表達機動或經常出沒 | 可在未來細分機動裝置圖示；不能僅用d=2/3猜裝備 |

## 道路屬性與尚未解明代碼

| 功能碼 | 來源可支持的意思 | 1/2/3列數 | 全部有效 | APK提示資源 | 狀態 |
| --- | --- | ---: | ---: | --- | --- |
{table(d for d in definitions if d['role'] in ('road-context','unresolved'))}

ADS、AW1、AS1～AS9、ASA等全部保留原碼和樣本ID，沒有猜成已確認執法類型。AOC→ext_offcar也只能先保留代碼與資源關係，中文用途尚待補證。指向國道編號、裝置狀態或道路形態的碼不等於取締項目。

## 其他地點與未覆蓋列

有效type5=51、type6=682、type7=446，其中BRF=2、BCT=446。它們和原來未映射的106筆type1/2/3都保留在原始快照／稽核表，本輪不自動增加地點或警報。

交付`flag-taxonomy.csv`是完整功能碼對照；`point-classification.csv`逐列列出有效ID、來源type、功能碼、現行kind、顯示圖示、未知碼及額外參數鍵，不包含使用者行程資料。`taxonomy-audit.json`保存hash、計數、來源與適用界線。研究時間以JSON的auditedAt為準。研究task6j2wvXHrRWWRXP5J；工程task6j2wv9CcrW3p3MFr／驗證6j2wv9F6W2pm98hJ；原獨立人工6hx2xFQRvW3cHpxr保持user-only。
'''
for p in [ROOT/'docs/research/aegis-enforcement-taxonomy-20261117.md',OUT/'研究報告.md']:
    p.write_text(report,encoding='utf-8')
for name in ['taxonomy-audit.json','flag-taxonomy.csv','point-classification.csv','production-parity.json']:
    shutil.copy2(BASE/name,OUT/name)
rows=''.join('<tr>'+''.join('<td>'+html.escape(str(d[k] or '—'))+'</td>' for k in ['code','label','role','activeType123Records','activeRecords','gap','audioResource'])+'</tr>' for d in definitions)
page='''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>神盾點位類型研究</title><style>body{font:16px system-ui;max-width:1200px;margin:24px auto;padding:0 16px;line-height:1.8;background:#f3f5f7;color:#17202a}table{border-collapse:collapse;width:100%;background:white}td,th{padding:9px;text-align:left;border-bottom:1px solid #ddd}input{font:inherit;padding:10px;width:90%;margin:16px 0}.wrap{overflow:auto}a{color:#075cb6}</style><h1>神盾執法點類型與圖示缺口</h1><p>留存Android3.8.9/code245、內建快照cursor6654的離線研究，非最新服務端全量。固定／移動／經常出沒、取締內容、道路屬性分開判斷；不由速限猜取締。</p><p><a href="研究報告.md">完整研究與未來新增清單</a> · <a href="flag-taxonomy.csv">功能碼CSV</a> · <a href="point-classification.csv">逐點分類CSV</a> · <a href="taxonomy-audit.json">證據JSON</a></p><p>優先缺圖：噪音、一般多項科技；後續候選：違規左轉、臨停、變換車道、攝影蒐證、地磅／重量、行人優先與匝道蒐證。部分只有官方產品宣稱或其他提醒，須補明確點位證據。未知碼保留，不猜用途。</p><label>搜尋 <input placeholder="輸入 車距、噪音、unresolved 或功能碼" id="q"></label><div class="wrap"><table><thead><tr><th>碼</th><th>來源可支持的意思</th><th>角色</th><th>1/2/3列數</th><th>全部有效</th><th>缺口／狀態</th><th>提示資源</th></tr></thead><tbody>'''+rows+'''</tbody></table></div><script>document.querySelector('#q').oninput=e=>document.querySelectorAll('tbody tr').forEach(r=>r.hidden=!r.textContent.toLowerCase().includes(e.target.value.toLowerCase()));</script></html>'''
(OUT/'preview.html').write_text(page,encoding='utf-8')
manifest={p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in OUT.iterdir() if p.is_file() and p.name!='manifest.json'}
(OUT/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps({'out':str(OUT),'definitions':len(definitions),'activeRows':a['activeRecords'],'manifestFiles':len(manifest)},ensure_ascii=False))

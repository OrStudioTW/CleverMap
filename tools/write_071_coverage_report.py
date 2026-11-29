"""Write the researched inventory with explicit address/coordinate/status gaps."""
import json
from pathlib import Path
root=Path(__file__).resolve().parents[1]
work=root/'work/route-enhancements/research-20261109'
audit=json.loads((work/'coverage-audit.json').read_text(encoding='utf-8'))
sources=json.loads((root/'app/src/main/assets/enforcement-sources.json').read_text(encoding='utf-8'))

# Each entry is a source-discovery result, not a claim that all points are known or active.
noise={
'臺北市':('固定式清單11509，28列地址／部分方向，無座標；未接入','https://epib.dep.gov.taipei/News_Content.aspx?n=CA7A7FD471F55FED&s=AF64DE325C7D41EB&sms=9E4D334B8FECFA64'),
'新北市':('官方說明固定及移動式；本次未取得可驗證完整座標清單','https://www.epd.ntpc.gov.tw/Folder/noicon'),
'桃園市':('官方聲音照相業務／取締說明；未取得完整座標清單','https://www.noise.tydep.gov.tw/Traffic.aspx?gid=82'),
'臺中市':('2026新聞區分固定／移動設備與智慧監錄站；非逐點座標資料','https://www.taichung.gov.tw/3177912/post'),
'臺南市':('常有聲音照相324列，安平路3列，地址無座標；不能當324台固定設備','https://data.gov.tw/dataset/156743'),
'高雄市':('官方固定式歷史部署新聞；未取得完整現況座標清單','https://ksepb.kcg.gov.tw/AuditAnnouncement/news?PageType=1&id=ebb5e698-8e4b-4763-96d4-7a1e58c6d7fd&pageIndex=39'),
'基隆市':('審計機關2026確認固定設備啟用；新聞無完整座標','https://www.audit.gov.tw/p/406-1000-11253%2Cr12.php?Lang=zh-tw'),
'新竹市':('官方有歷史告示牌與移動執法說明；告示牌不等於永久設備','https://www.hccepb.gov.tw/news-detail.php?Nid=2792'),
'嘉義市':('市長施政報告提及固定設備；本次未取得現況逐點座標清單','https://icmp-ws.chiayi.gov.tw/Download.ashx?icon=.pdf&n=5ZiJ576p5biC6K2w5pyD56ysMTHlsYbnrKwz5qyh5a6a5pyf5pyD5biC6ZW35pa95pS%2F5aCx5ZGKLnBkZg%3D%3D&u=LzAwMS9VcGxvYWQvMzk5L3JlbGZpbGUvOTM2OC84MTQzODIvYzcyMzZmNTYtMmYyOC00YmM2LTg0NDUtMDkyYzc0ZGM0N2Q5LnBkZg%3D%3D'),
'新竹縣':('官方區分固定／半固定／移動式，含規劃點；不得把5–7天部署當常駐','https://www.hsinchu.gov.tw/News_Content.aspx?n=2861&s=278230'),
'苗栗縣':('官方列固定／移動／車載式及新增規劃；無現況完整座標','https://www.miaoli.gov.tw/News_Content2.aspx?n=285&s=721044'),
'彰化縣':('固定式聲音照相CSV9列，地址無座標；未接入','https://data.gov.tw/dataset/173697'),
'南投縣':('環保局公告設備擴充；現況逐點座標未取得','https://www.ntepb.gov.tw/news/Details.aspx?Parser=9%2C3%2C19%2C%2C%2C%2C15974'),
'雲林縣':('環保局2026說明類固定式新增；無完整固定座標清單','https://www.ylepb.gov.tw/latestevent/index-1.asp?Parser=9%2C3%2C16%2C%2C%2C%2C2026'),
'嘉義縣':('2026跨縣市聯合稽查有聲音照相，非永久點位表','https://www.epb.taichung.gov.tw/3363884/post'),
'屏東縣':('中央審計歷史設備統計；本次未取得可接入現況點位表','https://auditreport.audit.gov.tw/ServerFile/Get/638573427432636093694aa886235242e4a0b73ea42e65dcce'),
'宜蘭縣':('環保局證實使用聲音照相；噪音管制區地圖不是設備表','https://www.ilepb.gov.tw/Jobs/01004/'),
'花蓮縣':('環保局歷史AI聲音照相說明；未取得完整現況座標','https://www.hlepb.gov.tw/cht/index.php?article_id=2023&code=list&flag=detail&ids=38'),
'臺東縣':('中央歷史報告有部署說明；未取得可接入現況逐點表','https://www.moenv.gov.tw/DisplayFile.aspx?FileID=C041B735B41639EA&P=b4cc7c7f-3820-40b8-9abc-f32b64587969'),
'澎湖縣':('官方2024說明移動式與固定式補助規劃；無現況逐點座標','https://www.penghu.gov.tw/Traffic/home.jsp?act=view&dataserno=11311290001&id=53'),
'金門縣':('官方歷史民權路固定式及移動式說明；需核對現況／精確座標','https://www.kinmen.gov.tw/News_Content2.aspx?n=98E3CA7358C89100&s=954D03AB2DABE3EE&sms=BF7D6D478B935644'),
'連江縣':('已檢索，未確認可用的官方現況清單；不能推論沒有設備',''),
}
technew={
'新北市':'目前僅專門區間來源；[地方固定式取締表](https://www.traffic.police.ntpc.gov.tw/dl-41124-2e617f11-c6ca-4733-b365-a8e4ba62d644.html)待補座標／取締分類',
'臺南市':'沒有專門科技來源；地方警察公告應與NPA分別核對，聲音照相屬另一環保來源',
'新竹市':'[178144](https://data.gov.tw/dataset/178144)：已下載34列座標／取締內容',
'新竹縣':'[地方科學儀器表](https://www.hsinchu.gov.tw/OpenDataDetail.aspx?n=902&s=297)含科技／違停，需補精確座標與現況版本',
'苗栗縣':'[172178](https://data.gov.tw/dataset/172178)：已下載19列，有座標， metadata欄位未完整揭露',
'彰化縣':'[官方科技執法表](https://www.chpb.gov.tw/FileList/C004200?FileIndex=1&ID=d56d8ab2-946b-494c-b515-77540dd064ff&PageIndex=1&PageType=1&SubCategoryID=b41fcf60-8d2b-4a7d-8a58-3e5e7e691e2b)有座標／取締項目；本次未全量比對',
'南投縣':'目前專門來源是區間，科技路口不可由此視為已涵蓋；需核對地方最新表',
'雲林縣':'[178357／1150817](https://data.gov.tw/dataset/178357)：22有效列；欄名經緯度軸反置',
'嘉義縣':'[178140](https://data.gov.tw/dataset/178140)：已下載13列座標及取締項目',
'嘉義市':'[官方轉載科技清單](https://www.traffic.police.ntpc.gov.tw/dl-40081-4ce6b345-0b90-4d4f-a036-b32b4f5ca2a9.html)有更多項目；本次未全量比對',
'宜蘭縣':'[2026新增4處](https://www.ilcpb.gov.tw/News_Content.aspx?n=19608&s=407115&sms=17010)，地方清單須補座標與版本對齊',
'花蓮縣':'[官方115年CSV](https://csa.hl.gov.tw/opendata/News_Content.aspx?n=26003&s=205590&sms=22629)已下載30列，但沒有座標',
'臺東縣':'[2026-10官方轉載](https://www.traffic.police.ntpc.gov.tw/cp-1084-143923-27.html)列科技／區間附件，需與現有3列分類逐點核對',
'金門縣':'[地方官方表](https://kpbcity.kinmen.gov.tw/cp.aspx?n=4D80BEC4E00C973C)可查多功能取締，不可只依NPA數值速限當成測速',
'連江縣':'未確認可接入的官方現況清單，維持未知',
}
rows=[]
for city,counts in audit['byCity'].items():
    state,url=noise[city]
    noise_entry=f'[{state}]({url})' if url else state
    rows.append(f"| {city} | {counts.get('TECHNOLOGY',0)} | {technew.get(city,'已有地方科技來源，仍需版本／內容更新與去重；不能聲稱全收錄')} | {noise_entry} |")

text='''# 科技執法與聲音照相收錄缺口稽核

研究日2026-11-09。對照的是0.7交付內建快照，不是手機下載快取，也不是全臺實體設備總數。研究檔案沒有接入正式資料或改動更新器。

## 安平路：已找到官方缺漏證據

臺南環保局[「常有聲音照相設備設置地點」](https://data.gov.tw/dataset/156743)，metadata更新2026-04-21，政府資料開放授權條款第1版。實際下載CSV324列，以下三列直接對應使用者提供的安平路：

| 原列號 | 地點 |
| --- | --- |
| 158 | 安平區安平路148號前 |
| 159 | 安平區安平路228之2號對面 |
| 160 | 安平區安平路542號（林永泰興蜜餞前） |

原檔SHA256 `db1a7b3701270864442cdb48afc1975b250cfb9a176fa011d0af0f4780265dd7`，[保存檔](../../work/route-enhancements/research-20261109/public-data/tainan-noise.csv)及[稽核](../../work/route-enhancements/research-20261109/public-data/tainan-noise.coverage.json)。沒有經緯度、每點即時啟用狀態或固定／移動式欄位。「常有」不能解讀成324台常駐且啟用的固定設備；地址也不能直接當作攝影機精確座標。部分行政區域代碼欄實際填了地址，adapter應以路段描述與有效行政區代碼解析，不能只信欄名。

市府另有[安平聲音照相上路的歷史公告](https://www.tainan.gov.tw/News_Content.aspx?n=13371&s=7861419)，可支持此路段確有相關執法；不能用歷史新聞保證今天每一個位置都啟用。

## 目前為何完全不顯示噪音取締

目前只有NPA7320＋16個來源項目，涵蓋1811測速、570科技、120區間端點／參考紀錄，共2501筆來源紀錄。16項不是16個不同縣市或16個不同dataset：基隆科技與區間共用dataset。專門科技來源僅臺北、桃園、臺中、基隆、屏東、澎湖及高雄；其他地區可能只有NPA混合公告或區間來源。

原內建2501筆中，地址／描述含「聲音照相／噪音」為0；沒有環保局聲音照相來源，也沒有語音取締項目的噪音分類。即使17項更新全部成功，也不會自動發現並新增未列入來源表的環保資料。因此這個缺漏不能靠重新按更新解決。

[完整來源輸出](../../work/route-enhancements/research-20261109/bundled-records.tsv)、[統計與比較](../../work/route-enhancements/research-20261109/coverage-audit.json)由實際產品解析器讀取，保留原始id／kind／source／座標／描述。市縣分組採公告地址文字：169筆未明列縣市（153測速、16國道五號科技）另外保留；不把0當作該縣市沒有設備。

## 已取得的其他科技來源與具體缺口

| 新官方來源 | 有效座標列 | 30m內沒有任何內建紀錄 | 30m內沒有TECHNOLOGY紀錄 | 解析注意 |
| --- | ---: | ---: | ---: | --- |
| 新竹市178144 | 34 | 33 | 34 | UTF-8；取締項目、座標、固定／移動備註 |
| 苗栗縣172178 | 19 | 15 | 19 | CP950；實際CSV有座標，metadata只列4欄 |
| 嘉義縣178140 | 13 | 1 | 13 | CP950；12列附近已有SPEED紀錄，仍缺科技取締內容 |
| 雲林縣178357（1150817） | 22 | 6 | 22 | UTF-8；23資料列含A00重複表頭，Longitude實填緯度／Latitude實填經度 |
| 花蓮縣官方115年CSV | 0（30地址列） | 未作座標比較 | 未作座標比較 | 無座標，不能直接畫點 |

上述88個有效座標列都是「等待整合核對的來源紀錄」，不能宣稱新增88台設備。30m是搜尋待查候選的門檻，不能證明同一台設備、同車道或相同取締方向；尤其不能把附近既有SPEED紀錄當成科技取締內容已完整收錄。雲林7月檔另外保存作版本比較，不與8月檔相加。軸反置只在本研究中依臺灣合理範圍辨認並記錄，沒有靜默修改原CSV。

官方來源：[新竹市](https://data.gov.tw/dataset/178144)、[苗栗縣](https://data.gov.tw/dataset/172178)、[嘉義縣](https://data.gov.tw/dataset/178140)、[雲林8月](https://data.gov.tw/dataset/178357)、[花蓮](https://csa.hl.gov.tw/opendata/News_Content.aspx?n=26003&s=205590&sms=22629)。原檔、SHA256、編碼與逐列最近點距離皆保存於[public-data](../../work/route-enhancements/research-20261109/public-data/additional-fetch-results.json)及各檔.coverage.json。

## 22縣市來源檢索結果

此表列出已收錄紀錄數、可補來源及資料缺口；不是全臺設備名冊。新聞／計畫／歷史統計只作來源發現線索，不當作可直接投入地圖的現況資料。噪音欄各地均未接入0.7；「未取得」明確表示仍缺資料，不代表沒有執法。

| 縣市 | 內建科技筆數（地址文字） | 科技資料缺口／來源 | 聲音照相來源及能否直接定位 |
| --- | ---: | --- | --- |
'''+ '\n'.join(rows)+'''

## 聲音照相接入優先序與資料限制

臺南324列與彰化9列可先建立「地址已公告、座標待確認」的資料台帳；不能出現在精確點位提醒中。彰化[173697](https://data.gov.tw/dataset/173697)實際CSV9列、metadata更新2026-04-15，SHA256 `29e5d9d583af7caffc8a280c10ec7814355f0402eb9d10a0028b3389924796fd`。臺北應以[官方11509入口](https://epib.dep.gov.taipei/News_Content.aspx?n=CA7A7FD471F55FED&s=AF64DE325C7D41EB&sms=9E4D334B8FECFA64)連出的28列PDF為本次版本，不把搜尋到的較舊20列／其他附件合併當成新增點；該PDF也只有地址與部分方向，沒有座標。

須先補足官方座標／可驗證設備位置、啟用或撤除與更新日期、拍攝方向、固定／移動／半固定性質及執法內容。一般地址地理編碼只能作查核線索；不能拿門牌中心或道路中心當成已確認設備位置。移動或半固定部署需有效期間／範圍資料，沒有現況依據就不能宣稱「前方正在取締」。

資料模型宜保留測速／科技／區間主類，同時新增多值取締內容（例如超速、闖紅燈、停讓行人、違停、車種、噪音），另保存設備性質、來源id／版本、位置證據與有效狀態。同址可能同時有測速與噪音，不能以座標相近就刪掉不同執法內容。

噪音提醒應是「前方聲音照相，請平穩行駛並避免製造噪音」之類的公告提示；手機GPS速度無法判斷車輛噪音是否超標，不得播報「噪音合格／超標」。一般噪音監測站、機車排氣檢驗站、到檢場所與智慧監錄／AI判管設備也不能一概當作會直接取締行車噪音的照相點。

明確排除：[NOS_P_15使用中機動車輛噪音檢驗場所](https://data.moenv.gov.tw/dataset/detail/NOS_P_15)及[GISEPA_P_19環境噪音監測站](https://data.moenv.gov.tw/dataset/detail/GISEPA_P_19)，兩者雖有座標，語意都不是本次所需的道路聲音照相執法點。

## 已完成與仍未完成

已完成內建資料全量讀取、22縣市來源／缺口登錄、安平路正例、8份CSV快照（包含雲林兩版本）、4個新增科技來源的88列座標比較及噪音資料辨別。公開檔下載初次受DNS／Python TLS錯誤影響，後以Windows系統信任的HTTPS成功取得；失敗紀錄保留，沒有關閉TLS驗證。

尚未完成全臺逐台設備現況核認、未取得座標的資料定位、跨來源設備身分去重、資料接入與手機／車機顯示驗收。22縣市表中的未確認欄位保持未知；這是一份可執行的缺口研究，不是全臺收錄完成聲明。
'''
report=root/'docs/research/enforcement-coverage-2026-11-09.md'
report.write_text(text,encoding='utf-8')
registry={'date':'2026-11-09','scope':'source-discovery with explicit unresolved coordinate/current-status gaps; no nationwide completeness claim','cities':[{'city':c,'bundledTechnologyAddressTextCount':audit['byCity'][c].get('TECHNOLOGY',0),'technologyGap':technew.get(c,'existing dedicated source; update and reconcile'),'noiseFinding':noise[c][0],'noiseSource':noise[c][1]} for c in audit['byCity']]}
(work/'county-source-registry.json').write_text(json.dumps(registry,ensure_ascii=False,indent=2),encoding='utf-8')
print('Coverage report and 22-county discovery registry written.')

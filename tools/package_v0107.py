from pathlib import Path
from datetime import datetime,timezone,timedelta
import json,hashlib,shutil,zipfile,re,xml.etree.ElementTree as E
ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/red-light-lenses-20261117';OUT=ROOT/'dist/0.10.7-prototype';APK=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'));sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def copy(a,b):b.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(a,b);assert a.read_bytes()==b.read_bytes()
def main():
 compiled=load(BASE/'compiled-audit.json');android=load(BASE/'android-lens-audit.json');final=load(BASE/'device/final.json');old=ROOT/'dist/0.10.6-prototype'
 assert compiled['compiled'] and compiled['renders']==36 and compiled['mainUnchanged']==121 and android['allLensesMatchBackground']
 assert final['metadata']['apkSha256']==sha(APK) and final['noMapsPreferenceWrites'] and final['testPackageRemoved'] and final['temporaryRenderFilesRemoved']
 assert sha(old/'CleverMap-0.10.6-prototype-debug.apk')=='cc864a8c36e1226db6ca22e2c3c7377a77e08ebb8a32baf403ea7ea0cd51f793'
 assert sha(old/'CleverMap-0.10.6-prototype-source.zip')=='472861fbe47ed0472d90c11ad28f5a2ab7880de9e73032b98d0c585e68d7c349'
 assert 'BUILD SUCCESSFUL' in (BASE/'build-code81.log').read_text(encoding='utf-8-sig');sig=(BASE/'apksigner-code81.txt').read_text(encoding='utf-8-sig');assert 'v2): true' in sig and '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in sig
 issues=E.parse(ROOT/'app/build/reports/lint-results-debug.xml').getroot().findall('issue');assert not any(x.get('severity') in ['Error','Fatal'] for x in issues);assert [x.get('id') for x in issues if x.get('severity')=='Warning']==['OldTargetApi']
 OUT.mkdir(exist_ok=True);stamp=datetime.now(timezone(timedelta(hours=8))).isoformat()
 report=f'''# 0.10.7 闖紅燈下方雙圓修正

{stamp}。code81／0.10.7-prototype，已安裝連線Nothing A142。
APK SHA-256 `{sha(APK)}`。

下方兩個圓的body鏤空路徑原本仍在，底層silhouette卻是整片實心；地圖／路線明細將兩層都設為不透明後，底層填滿了兩個圓。修正是在silhouette補上與原body完全相同、座標對齊的兩個反向子路徑，形成真正透明孔洞。頂部紅燈、body本身、外輪廓與三圓位置保持。沒有畫上依賴固定白色／黑色背景的假圓。

正式map_enforcement_red_light.xml（地圖及路線明細）、enforcement_red_light.xml（膠囊）與詳細圖示的兩份editable Android向量／兩份SVG同步修正。歷史Blytza原件及參考稿保持原件。相較80，只變更兩個main圖稿，其餘121個main檔案完全相同，包括全部Java、host-semantics、資料與語音／GPS／設定邏輯。版本提高81，其餘圖示保持。

日／夜與24、28、36、50、72、84、108、150、200px共36個編譯向量重建樣本，兩孔中心透明、紅燈中心仍紅，舊樣本兩孔有底層像素；小尺寸亦清晰。連線設備執行既有production Android Canvas驗證335項／60張樣本，再獨立核對闖紅燈六張日夜／狀態樣本共12個下圓中心，皆等於圓形底圖顏色，兩側本體與頂部紅色保留。這些是實際Android繪製證據，不是上路／Google Maps畫面或新GPS驗證。

本輪建置、lint0錯誤／1項既有OldTargetApi、v2原簽章通過。沒有為圖稿調整新增JVM鏡像測試或重跑原390項；390項及三Maps契約7703／7134／6373沿用80有效證據，適用依據為相關全部Java／語意資產位元不變。沒有把沿用證據寫成本輪重新執行。

手機更新後精確APK讀回相同，沒有寫入Maps偏好、改動喚醒／主題、模擬定位或啟動導航；nightyes與喚醒0保持。暫時繪製測試程式與自有render暫存已移除。這次沒有新增道路錄影，前版錄影與交付保留。0.10.6 APK／source hash均核對未變。

原父6hx2x9Q3VcrCc6Rr下單一修正任務6j36vFpm3f9wWGvJ／work ID clevermap-red-light-lower-lenses-v1；原其他HUD與獨立[人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)保持OPEN／user-only。work/tracking-red-light-lenses.json。沒有Git發布。
'''
 for p in [ROOT/'docs/verification/prototype-0.10.7.md',OUT/'verification-report.md']:p.write_text(report,encoding='utf-8')
 copy(APK,OUT/'CleverMap-0.10.7-prototype-debug.apk');copy(BASE/'comparison.png',OUT/'comparison.png')
 for name in ['compiled-audit.json','source-audit.json','android-lens-audit.json','repair-audit.json','apksigner-code81.txt','build-code81.log']:copy(BASE/name,OUT/'verification'/name)
 for name in ['original.json','final.json','instrumentation.log']:copy(BASE/'device'/name,OUT/'evidence'/name)
 for p in (BASE/'renders').iterdir():copy(p,OUT/'vectors'/p.name)
 for row in android['checks']:copy(BASE/'android-renders'/row['file'],OUT/'android'/row['file'])
 css='body{font:17px system-ui;line-height:1.8;max-width:1100px;margin:28px auto;padding:0 20px;background:#edf1f4;color:#173040}section,aside{background:white;padding:22px;margin:22px 0;border-radius:12px}nav{display:flex;gap:18px;flex-wrap:wrap}img{max-width:100%}.native{display:flex;gap:16px;flex-wrap:wrap}.native img{max-width:240px;max-height:360px}'
 native=''.join('<figure><img src="android/'+p['file']+'"><figcaption>'+('夜間' if p['night'] else '日間')+'／'+p['state']+'</figcaption></figure>' for p in android['checks'])
 body='<p>0.10.7-prototype／code81 · 已安裝Nothing A142</p><nav><a href="CleverMap-0.10.7-prototype-debug.apk">APK</a><a href="CleverMap-0.10.7-prototype-source.zip">原始碼與向量稿</a><a href="verification-report.md">驗證報告</a></nav><aside>闖紅燈圖示下方兩個圓形已恢復真正鏤空，保留頂部紅燈。地圖、路線明細與膠囊共用對應圖稿都已修正。</aside><section><h2>修正前後</h2><img src="comparison.png"><p>由交付APK編譯向量重建的對照，非實際道路截圖。</p></section><section><h2>Android實際繪製</h2><p>手機production renderer繪製樣本；12個下圓中心都正確露出底圖。</p><div class="native">'+native+'</div></section>'
 (OUT/'preview.html').write_text('<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>闖紅燈雙圓修正</title><style>'+css+'</style><h1>闖紅燈圖示：恢復下方兩個圓</h1>'+body+'</html>',encoding='utf-8')
 with zipfile.ZipFile(old/'CleverMap-0.10.6-prototype-source.zip') as z:names=set(z.namelist())
 names.update(['tools/package_v0107.py','docs/verification/prototype-0.10.7.md']);names.update(p.relative_to(ROOT).as_posix() for p in BASE.glob('*.py'))
 for folder in ['android/color','android/monochrome','svg/color','svg/monochrome']:
  names.add('assets/icons/enforcement-detailed/'+folder+'/enforcement_red_light.'+('svg' if folder.startswith('svg') else 'xml'))
 files=[ROOT/n for n in sorted(names) if (ROOT/n).is_file()];archive=OUT/'CleverMap-0.10.7-prototype-source.zip'
 with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
  for p in files:z.write(p,p.relative_to(ROOT).as_posix())
 with zipfile.ZipFile(archive) as z:
  for p in files:assert z.read(p.relative_to(ROOT).as_posix())==p.read_bytes()
 summary=dict(version='0.10.7-prototype',code=81,generatedAt=stamp,apkSha256=sha(APK),sourceSha256=sha(archive),sourceFileByteChecks=len(files),mainChanged=2,mainUnchanged=121,compiledRenders=36,actualAndroidChecks=335,actualAndroidRenders=60,redLightNativeRenders=6,lowerLensNativeSamples=12,borrowed80JvmTests=390,freshJvmTests=False,exact81Installed=True,manualAccepted=False)
 for p in [OUT/'verification-report.json',ROOT/'docs/verification/prototype-0.10.7.json']:p.write_text(json.dumps(summary,indent=2)+'\n',encoding='utf-8')
 links=0
 for p in OUT.rglob('*.html'):
  for n in re.findall(r'(?:src|href)="([^"]+)"',p.read_text(encoding='utf-8')):assert (p.parent/n).is_file(),n;links+=1
 manifest={p.relative_to(OUT).as_posix():sha(p) for p in OUT.rglob('*') if p.is_file() and p.name!='manifest.json'};(OUT/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
 summary.update(manifestFiles=len(manifest),localHtmlLinks=links,allHashesVerified=True);(BASE/'delivery-audit.json').write_text(json.dumps(summary,indent=2)+'\n',encoding='utf-8');print(json.dumps(summary,indent=2))
if __name__=='__main__':main()

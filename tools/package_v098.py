"""Package the vector-icon APK and source evidence without device operations."""
from pathlib import Path
from datetime import datetime, timezone, timedelta
import hashlib, json, shutil, zipfile, re

ROOT=Path(__file__).resolve().parents[1]
BASE=ROOT/'work/vector-icons-app'
OUT=ROOT/'dist/0.9.8-prototype'
OUT.mkdir(exist_ok=True)
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
def copy(p,q):
    q.parent.mkdir(parents=True,exist_ok=True)
    shutil.copy2(p,q)
    assert p.read_bytes()==q.read_bytes()
audit=load(BASE/'source-audit.json');checks=load(BASE/'apk-checks-code69.json')
apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
assert sha(apk)==checks['apkSha256'] and checks['code']==69 and checks['jvmTests']==307
assert checks['lintErrors']==0 and checks['lintWarnings']==['OldTargetApi']
assert len(audit['changed'])==1 and len(audit['added'])==len(audit['removed'])==5 and len(audit['unchanged'])==90
assert len(checks['checks'])==82 and checks['signingCertificateUnchanged']
assert sha(ROOT/'dist/0.9.7-prototype/CleverMap-0.9.7-prototype-debug.apk')=='c4a5c2cab37f9b9c29fba23a70bdd17bc115d0e4ec7600ebab386c5a9d39f1d0'
assert sha(ROOT/'dist/enforcement-vectors-2026-11-17.zip')=='e9364fcbe4471a9c2505b85d5d9876102a6b1aff620e0da7e5397e8ff346698d'
report=f'''# 0.9.8 向量圖示整合

版本0.9.8-prototype／code69，2026-11-17。將目前5種執法圖示替換為可編輯Android VectorDrawable，移除相同名稱的xxxhdpi PNG，避免Android密度資源選擇仍載入點陣圖。

白色版保留rotlichtblitzer紅燈、abstandskontrolle紅色弧線；sectioncontrol上方兩個小相機保留已精修的視窗、鏡頭圓環與中心孔。5份正式XML與前次交付素材完全相同。原始SVG及可編輯XML保存在assets/icons/enforcement。

Settings.badgeIcon取消整張圖setTint(WHITE)，直接載入各路徑的白色／紅色。底列固定式圖示沒有紅色圖樣，維持原日夜tint。沒有變更膠囊尺寸、位置、距離、速限、分類、設定key/default、資料更新或語音策略。

相較0.9.7：app/build.gradle只升版；main只改Settings、替換5張PNG為5份XML，其他90份main檔案位元完全相同。素材為原圖描圖及平面色近似，不宣稱逐像素完全一致。

## 驗證

- 離線assembleDebug、307項既有JVM測試及lint通過；lint 0錯誤、1個既有OldTargetApi警告。
- 實際APK共82項檢查通過：API102/Maps範圍、原資料資產、編譯類別、版本、5份vector、無同名PNG覆蓋、向量pathData與正式來源一致、紅色路徑與區間雙鏡頭細節、v2簽章及同0.9.7簽章憑證。
- 五種預覽由新APK編譯XML抽出後重建SVG並渲染，含200px／54px樣本；這是編譯資源驗證，並非Android執行期或實機截圖。
- 本輪未安裝／操作手機，也未進行導航、道路、Android Auto或人工驗收。
- 初次建置因Gradle本機daemon連線失敗停止，保留build-code69.log；允許本機建置連線後離線重試成功，未修改專案建置設定。

APK SHA-256：`{checks['apkSha256']}`。

執行6j2wp3MW3qR2Qv9J、驗證6j2wp3RwX9JXPgxJ沿原父6hx2x9Q3VcrCc6Rr與板塊6hx2x86chpwrxj5J；thread01a1e599-8ab4-73d3-86c5-86b2a8423beb。原素材任務6j2wh8xcRpj3hMxJ已完成，獨立人工6hx2xFQRvW3cHpxr只由使用者勾選；原父及其他未完成範圍保持開啟。checkpoint work/tracking-vector-icons-app.json。
'''
for p in (ROOT/'docs/verification/prototype-0.9.8.md',OUT/'verification-report.md'):
    p.write_text(report,encoding='utf-8')
copy(apk,OUT/'CleverMap-0.9.8-prototype-debug.apk')
copy(BASE/'compiled-icons-preview.png',OUT/'compiled-icons-preview.png')
copy(ROOT/'dist/enforcement-vectors-2026-11-17/sectioncontrol-details.png',OUT/'sectioncontrol-details.png')
for name in ['source-audit.json','apk-checks-code69.json','signature-code69.txt','manifest-code69.txt','badging-code69.txt','build-code69-final.log','build-code69.log','verification-summary.txt']:
    copy(BASE/name,OUT/'verification'/name)
for p in (BASE/'compiled-vector-renders').glob('*'):
    copy(p,OUT/'compiled-vector-renders'/p.name)
(OUT/'preview.html').write_text('''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>CleverMap 0.9.8 向量圖示</title><style>body{font:17px system-ui,sans-serif;max-width:1200px;margin:28px auto;padding:0 20px;background:#f1f3f5;color:#17202a;line-height:1.8}img{max-width:100%;height:auto}figure{margin:24px 0;background:white;padding:20px;border-radius:12px}a{color:#075cb6}</style><h1>CleverMap 0.9.8 · 向量圖示</h1><p>五種圖示已套用到App。白色版保留科技執法紅燈與車距執法紅色弧線，區間測速兩個小相機保留精修細節。</p><p><a href="CleverMap-0.9.8-prototype-debug.apk">下載APK</a> · <a href="CleverMap-0.9.8-prototype-source.zip">下載來源</a> · <a href="verification-report.md">驗證報告</a></p><figure><figcaption>從本次APK實際編譯向量資源重建預覽，非實機畫面。上排200px，下排54px。</figcaption><img src="compiled-icons-preview.png" alt="五種已打包向量圖示"></figure><figure><figcaption>區間測速兩個小相機：原圖與向量放大對照；本APK採用相同精修路徑。</figcaption><img src="sectioncontrol-details.png" alt="小相機細節對照"></figure><p>307項既有測試、lint零錯誤、82項APK檢查及v2簽章通過，簽章憑證與前版相同。本輪只建置與打包，未安裝手機；安裝後外觀仍待使用者親自確認。</p></html>''',encoding='utf-8')
with zipfile.ZipFile(ROOT/'dist/0.9.7-prototype/CleverMap-0.9.7-prototype-source.zip') as z:names=set(z.namelist())
names.update(p.relative_to(ROOT).as_posix() for folder in ['app/src','assets/icons/enforcement'] for p in (ROOT/folder).rglob('*') if p.is_file())
names.update(['tools/package_v098.py','tools/verify_vector_icons_apk.py','tools/vectorize_enforcement_icons.py','tools/catalog_aegis_icons.py','docs/verification/prototype-0.9.8.md'])
files=[ROOT/n for n in sorted(names) if (ROOT/n).is_file()]
archive=OUT/'CleverMap-0.9.8-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(ROOT).as_posix())
with zipfile.ZipFile(archive) as z:
    for p in files:assert z.read(p.relative_to(ROOT).as_posix())==p.read_bytes()
result={'version':'0.9.8-prototype','code':69,'generatedAt':datetime.now(timezone(timedelta(hours=8))).isoformat(),'apkSha256':sha(apk),'sourceSha256':sha(archive),'sourceFileByteChecks':len(files),'jvmTests':307,'lintErrors':0,'lintWarnings':['OldTargetApi'],'apkChecks':82,'unchangedMainFiles':90,'fiveVectorResources':True,'whiteVersionRetainsRed':True,'sectioncontrolSmallCameraDetails':True,'deviceTest':False,'manualAccepted':False,'signingCertificateUnchanged':True,'prior097ApkAndVectorArchiveUnchanged':True}
for p in [OUT/'verification-report.json',ROOT/'docs/verification/prototype-0.9.8.json']:
    p.write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
links=re.findall(r'(?:href|src)="([^"]+)"',(OUT/'preview.html').read_text(encoding='utf-8'))
assert all((OUT/link).is_file() for link in links)
manifest={p.relative_to(OUT).as_posix():sha(p) for p in sorted(OUT.rglob('*')) if p.is_file() and p.name!='manifest.json'}
(OUT/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps({**result,'manifestFiles':len(manifest),'previewLinks':len(links)},ensure_ascii=False,indent=2))

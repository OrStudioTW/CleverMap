from pathlib import Path
from datetime import datetime,timezone
import json,hashlib,shutil,zipfile,html
r=Path.cwd();b=r/'work/settings-reorganization';d=b/'device';out=r/'dist/0.9.6-prototype';out.mkdir(exist_ok=True)
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
a=load(b/'source-audit.json');p=load(d/'preference-final-review.json');t=load(d/'theme-review.json');c=load(d/'cleanup.json');f=load(d/'final-metadata.json')
assert p['unchangedSwitches']==26 and p['unchangedSavedSummaries']==41 and t['differentDayNight'] and c['temporaryUiRemoved']
assert f['apkSha256']==a['apkSha256']==sha(r/'app/build/outputs/apk/debug/app-debug.apk')
report=f'''# 0.9.6 設定選單重整

0.9.6-prototype／code67，2026-11-17。Nothing A142／Android16／Maps26.46.00.1016872485 已安裝並核對同一 APK。SHA-256 `{a['apkSha256']}`。

## 變更

- 「測速提醒」原生子頁收納測速照相、科技執法及區間測速的類型開關、三段提醒、提示音，以及移動／經常出沒點與區間估算／路徑選項。
- 「資料與狀態」新增「更新狀態」子頁。資料總覽、神盾版本／點位數／最後檢查、官方查漏，以及17個官方來源的狀態、筆數、檢查時間、來源異動時間、資料集編號皆拆成各自資訊列。「資料來源與授權」移入此頁。
- 「資料與狀態」後新增「除錯資訊」，包含導航狀態、Maps 相容性、區間測速狀態。
- 刪除原型涵蓋範圍列及相關文字資源。主頁不再顯示來源授權列；本基線查無另名「資料來源與原始授權」的獨立列，不另建立。指定保留的「資料來源與授權」仍在更新狀態內。
- 貢獻右側改為「執法警報」，採 Blytza `mipmap/festerblitzer` 原始PNG，日夜資源與原生底列色彩依目前模式顯示。

## 驗證

304項既有JVM測試通過，lint 0錯誤／1項既有OldTargetApi警告，46項APK完整性檢查及v2簽章通過。對照0.9.5，只有4個Java及2個字串檔變更，新增PNG及兩個日夜色彩資源；83個既有main檔案位元相同。所有資料資產、聲音與警報控制、導航膠囊程式維持相同。

手機實際進入／返回兩個子頁、讀回17來源與授權。搬移前後及重新啟動後，26個不同開關與41項設定摘要完全相同，含三類各自的三段距離。新鮮原值voice OFF、語速2倍、膠囊ON、距離1公里、區間估算ON；沒有沿用歷史基線。日／夜底列順序均為探索、個人中心、貢獻、執法警報，圖示清楚且沒有重複入口。

系統原夜間模式、旋轉0/0、定位開啟及助手不存在的狀態均已還原／核對。未啟動導航或安裝助手，讀取暫存已清除，手機留在新設定頁。原人工驗收任務仍未完成，需使用者自行勾選。本次沒有新增車載、道路或聽感驗收。

## 證據與限制

原設定、逐列UI、最終偏好、主題與來源檢查保存在`work/settings-reorganization/`。初次Python別名／本機程序連線限制已繞過；APK檢查器已支援aapt的十六進位版本輸出。日夜測試首次把壓縮UI省略的父容器與文字節點當成不存在，修正為辨識原生按鈕content-desc後兩模式通過；此為讀取器失敗，不是產品缺陷。沒有用這些失敗嘗試代替驗證。

設定工作實作任務：6j2w8vG6fqCwM9HJ；驗證：6j2w8vMVqmFfXFFr。原父6hx2x9Q3VcrCc6Rr與人工6hx2xFQRvW3cHpxr保持未完成。後續膠囊圖示需求另循新必要子項，並未包含在本code67交付。
'''
(r/'docs/verification/prototype-0.9.6.md').write_text(report,encoding='utf-8');(out/'verification-report.md').write_text(report,encoding='utf-8')
shutil.copy2(r/'app/build/outputs/apk/debug/app-debug.apk',out/'CleverMap-0.9.6-prototype-debug.apk')
images=out/'screenshots';images.mkdir(exist_ok=True)
labels={'02-new-root':'設定首頁','03-data-debug':'資料與狀態／除錯資訊','04-speed-alerts':'測速提醒','05-section-options':'區間測速選項','06-update-overview':'拆列的更新資訊','08-attribution':'來源授權','09-bottom-no':'日間底列','09-bottom-yes':'夜間底列','10-final-root':'最終設定首頁'}
for key in labels:shutil.copy2(d/(key+'.png'),images/(key+'.png'))
(out/'preview.html').write_text('<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>0.9.6 設定介面</title><style>body{font:17px system-ui;max-width:1100px;margin:30px auto;padding:0 20px;background:#f4f6f7;color:#17262e;line-height:1.7}img{max-width:100%;max-height:700px}figure{background:white;padding:20px;margin:20px 0;border-radius:12px}a{color:#176d80}</style><h1>0.9.6 設定選單重整</h1><p>Nothing A142／Android16／Maps26.46 實際畫面。26個開關與41項設定摘要重啟後相同；304項測試通過。</p><p><a href="CleverMap-0.9.6-prototype-debug.apk">下載APK</a> · <a href="verification-report.md">驗證報告</a></p>'+''.join(f'<figure><figcaption>{html.escape(label)}</figcaption><a href="screenshots/{key}.png"><img src="screenshots/{key}.png" loading="lazy"></a></figure>' for key,label in labels.items())+'</html>',encoding='utf-8')
proof=out/'verification';proof.mkdir(exist_ok=True)
for path in [b/'source-audit.json',b/'apk-checks-code67.json',b/'signature-code67.txt',b/'build-code67-final.log',d/'preference-final-review.json',d/'theme-review.json',d/'update-review.json',d/'final-metadata.json',d/'cleanup.json']:
 shutil.copy2(path,proof/path.name)
with zipfile.ZipFile(r/'dist/0.9.5-prototype/CleverMap-0.9.5-prototype-source.zip') as old:names=set(old.namelist())
names.update(p.relative_to(r).as_posix() for p in (r/'app/src').rglob('*') if p.is_file())
names.update(['tools/package_v096.py','docs/verification/prototype-0.9.6.md'])
archive=out/'CleverMap-0.9.6-prototype-source.zip';files=[r/n for n in sorted(names) if (r/n).is_file()]
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
 for path in files:z.write(path,path.relative_to(r).as_posix())
with zipfile.ZipFile(archive) as z:
 for path in files:assert z.read(path.relative_to(r).as_posix())==path.read_bytes()
summary=dict(version='0.9.6-prototype',code=67,apkSha256=a['apkSha256'],jvmTests=304,lintErrors=0,lintExistingWarnings=1,apkChecks=46,sourceFileByteChecks=len(files),unchangedMainFiles=83,unchangedSwitches=26,unchangedSummaries=41,manualAcceptance=False,pendingNextScope='capsule enforcement icons / native road limit')
(out/'verification-report.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n',encoding='utf-8');(r/'docs/verification/prototype-0.9.6.json').write_text(json.dumps(summary,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
manifest={p.relative_to(out).as_posix():sha(p) for p in out.rglob('*') if p.is_file() and p.name!='manifest.json'};(out/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print('Packaged',len(files),'source files;',len(manifest),'delivery files; exact installed code67')

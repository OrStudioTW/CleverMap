from pathlib import Path
from datetime import datetime,timezone,timedelta
import json,hashlib,zipfile,shutil,re,html
ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/debug-submenu-20261117';D=BASE/'device';OUT=ROOT/'dist/0.10.5-prototype';load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'));sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def copy(a,b):b.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(a,b);assert a.read_bytes()==b.read_bytes()
def main():
    audit=load(BASE/'apk-checks-code78.json');result=load(D/'03-menu-result.json');final=load(D/'03-final-state.json');media=load(D/'media-audit.json');apk=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
    assert sha(apk)==audit['apkSha256']==final['metadata']['moduleApkSha256'] and audit['jvm']==dict(tests=390,failures=0,errors=0,skipped=0)
    assert result['rootDebugSwitches']==0 and result['childControls']==20 and result['childTitle'] and result['backToRoot'] and result['all20OriginalFlagsRestored']
    assert result['rootAndMovedControlsRestored']==34 and final['preferencesRestored'] and final['recordersStopped'] and final['navigationStopped'] and final['powerRestored']=='0'
    assert len(media['videos'])==2 and all(v['fullDecode'] for v in media['videos'])
    stamp=datetime.now(timezone(timedelta(hours=8))).isoformat();OUT.mkdir(exist_ok=True)
    report=f'''# 0.10.5 功能詳細日誌二級選單

{stamp}，code78／0.10.5-prototype，已安裝Nothing A142／Android16／Maps26.46。
APK SHA-256 `{audit['apkSha256']}`。

主頁「除錯資訊」改為單一可點選的「功能詳細日誌」入口，導航、相容性、區間及動態定位狀態仍留在主頁。進入子頁後顯示原有20組獨立除錯開關，頁面標題為「功能詳細日誌」，使用Maps原生Preference、返回堆疊與日夜主題。原「播報除錯模式」也在此子頁，沿用alert_debug；所有20個保存鍵及預設值保持，LSPosed詳細日誌機制保持。

主程式只修改Settings.java的頁面路由、標題及配置；其餘122個main檔案位元相同，含所有日誌輸出、資料來源、路線／道路篩選、語音、定位及圖稿。build.gradle只提高版本至78／0.10.5。390項既有JVM測試全過，0失敗／0跳過；lint0錯誤／1項既有OldTargetApi；{audit['passed']}項來源／APK核對、v2同簽章。未為單純選單移動新增鏡像測試或重跑前版公開模擬／GPS／語音驗證。

本次手機先新鮮讀取原主頁34個控制（含原20組除錯），未更動無關的測速提醒類型子頁。實機確認主頁沒有攤開除錯開關、入口可點，子頁20項及頁面標題正確；返回一次回主頁，重新進入仍正常。暫時反轉VOICE與LOCATION兩個既有鍵，重啟後只有這兩個值依預期改變，其餘18項維持；再恢復原值並重啟，全20項及原主頁14項合計34項完全相同，保存摘要{result['savedSummariesRestored']}份相同。既有LSPosed VOICE／LOCATION標籤也有實際事件，沒有改寫日誌格式或功能。

原nightyes、rotation0/0、locationtrue與喚醒0保持／還原；沒有安裝助手、操作mock、啟動導航或改變原提示音／語速／距離。自有錄影與UI暫存清除，最終APK再讀回與交付相同。兩支原始手機實際輸出H264/AAC影片完整解碼，含新鮮基準及完整選單／返回／重啟／還原流程。

使用方式：Maps「執法警報」→「除錯資訊」→「功能詳細日誌」，再選要記錄的功能；於LSPosed既有日誌功能匯出。動態定位仍為實驗性，原功能開關值保持，本版不代表實際上路／車機或GPS效能的新驗收。

沿用原父6hx2x9Q3VcrCc6Rr／實作6j365778Wr25v73J／驗證6j365772gwqrRmxr，因使用者調整要求重新開啟後續作，沒有新建重複項。舊0.10.4交付保持原件；完整前父描述保存在work/debug-submenu-20261117/parent-before.json。原[人工驗收](https://app.todoist.com/app/task/6hx2xFQRvW3cHpxr)與父其他原範圍維持OPEN／user-only。checkpoint work/tracking-debug-submenu.json。沒有Git發布。
'''
    for p in [ROOT/'docs/verification/prototype-0.10.5.md',OUT/'verification-report.md']:p.write_text(report,encoding='utf-8')
    copy(apk,OUT/'CleverMap-0.10.5-prototype-debug.apk')
    for name in ['source-audit.json','apk-checks-code78.json','apksigner-code78.txt','build-code78.log','menu-test-console.log']:copy(BASE/name,OUT/'verification'/name)
    for p in D.glob('*.json'):copy(p,OUT/'evidence'/p.name)
    for p in D.glob('*events.log'):copy(p,OUT/'logs'/p.name)
    for p in D.glob('*.png'):copy(p,OUT/'screenshots'/p.name)
    style='body{font:17px system-ui;line-height:1.8;max-width:1350px;margin:28px auto;padding:0 22px;background:#edf2f5;color:#18303e}section,aside{background:white;padding:22px;margin:24px 0;border-radius:12px}nav{display:flex;gap:18px;flex-wrap:wrap}a{color:#075f9e}video{max-width:100%;max-height:82vh}.photos{display:flex;gap:18px;flex-wrap:wrap}.photos figure{margin:0;flex:1 1 300px;min-width:0}.photos img{max-width:100%;max-height:760px}'
    def page(title,body):return '<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>'+title+'</title><style>'+style+'</style><h1>'+title+'</h1>'+body+'</html>'
    clips=[]
    for v in media['videos']:
        p=D/v['file'];assert sha(p)==v['sha256'];copy(p,OUT/'recordings'/p.name);label='原設定基準' if p.name.startswith('01') else '二級選單、返回、重啟保存及還原'
        clips.append('<section><h2>'+label+'</h2><p>'+f'{v["durationSeconds"]:.1f}秒 · H264/AAC原始實際輸出</p><video controls preload="metadata" src="'+p.name+'"></video></section>')
    (OUT/'recordings/watch.html').write_text(page('功能詳細日誌二級選單錄影','<a href="../preview.html">返回交付內容</a>'+''.join(clips)),encoding='utf-8')
    body='<p>0.10.5-prototype／code78 · 已安裝Nothing A142</p><nav><a href="CleverMap-0.10.5-prototype-debug.apk">APK</a><a href="CleverMap-0.10.5-prototype-source.zip">原始碼</a><a href="recordings/watch.html">實機錄影</a><a href="verification-report.md">驗證報告</a></nav><aside>執法警報 → 除錯資訊 → 功能詳細日誌。主頁收起20個除錯開關，進入子頁後再選擇功能；原開關值與LSPosed日誌機制保持。</aside><section><h2>原生二級選單</h2><div class="photos"><figure><img src="screenshots/03-root-entry.png"><figcaption>主頁保留單一入口與狀態資訊</figcaption></figure><figure><img src="screenshots/03-debug-page-top.png"><figcaption>子頁集中原20組獨立開關</figcaption></figure><figure><img src="screenshots/03-back-to-root.png"><figcaption>原生返回回到主頁</figcaption></figure></div></section><section><p>390項既有測試通過。已驗證20項初始值、返回／重新進入、VOICE與LOCATION重啟保存、全部原值還原；本次相關34個控制值與保存摘要完全相同。原喚醒已還原，錄影程序與暫存已清理。</p></section>'
    (OUT/'preview.html').write_text(page('功能詳細日誌：收納為二級選單',body),encoding='utf-8')
    with zipfile.ZipFile(ROOT/'dist/0.10.4-prototype/CleverMap-0.10.4-prototype-source.zip') as z:names=set(z.namelist())
    names.update(['tools/package_v0105.py','tools/verify_debug_submenu.py','docs/verification/prototype-0.10.5.md']);names.update(p.relative_to(ROOT).as_posix() for p in BASE.glob('*.py') if p.is_file())
    files=[ROOT/n for n in sorted(names) if (ROOT/n).is_file()];archive=OUT/'CleverMap-0.10.5-prototype-source.zip'
    with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
        for p in files:z.write(p,p.relative_to(ROOT).as_posix())
    with zipfile.ZipFile(archive) as z:
        for p in files:assert z.read(p.relative_to(ROOT).as_posix())==p.read_bytes()
    summary=dict(version='0.10.5-prototype',code=78,generatedAt=stamp,apkSha256=sha(apk),sourceSha256=sha(archive),sourceFileByteChecks=len(files),jvmTests=390,artifactChecks=audit['passed'],mainChanged=1,mainUnchanged=122,debugControls=20,rootDebugControls=0,nativeBackAndRestart=True,originalRelatedControlsRestored=34,savedSummariesRestored=result['savedSummariesRestored'],actualOutputVideos=2,preferencesRestored=True,manualAccepted=False,manualId='6hx2xFQRvW3cHpxr')
    for p in [OUT/'verification-report.json',ROOT/'docs/verification/prototype-0.10.5.json']:p.write_text(json.dumps(summary,indent=2)+'\n',encoding='utf-8')
    links=0
    for p in OUT.rglob('*.html'):
        for n in re.findall(r'(?:src|href)="([^"]+)"',p.read_text(encoding='utf-8')):assert (p.parent/n).is_file(),n;links+=1
    manifest={p.relative_to(OUT).as_posix():sha(p) for p in OUT.rglob('*') if p.is_file() and p.name!='manifest.json'};(OUT/'manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
    auditOut=dict(**summary,manifestFiles=len(manifest),localHtmlLinks=links,allHashesVerified=True);(BASE/'delivery-audit.json').write_text(json.dumps(auditOut,indent=2)+'\n',encoding='utf-8');print(json.dumps(auditOut,indent=2))
if __name__=='__main__':main()

"""Package always-visible navigation capsule and independently verified provider updates."""
from pathlib import Path
from datetime import datetime,timezone
import json,hashlib,shutil,zipfile,html
root=Path(__file__).resolve().parents[1];base=root/'work/capsule-always-provider-update-20261116';d=base/'device'
out=root/'dist/0.9.5-prototype';out.mkdir(exist_ok=True)
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def write(p,v):p.write_text(json.dumps(v,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
def copy(p,q):q.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,q);assert sha(p)==sha(q)
apk=root/'app/build/outputs/apk/debug/app-debug.apk';digest=sha(apk)
candidate=load(d/'candidate.json');final=load(d/'final-state.json');audit=load(d/'source-audit.json')
scenes=load(d/'scene-review.json');media=load(d/'media-audit.json');cleanup=load(d/'process-cleanup.json');geometry=load(d/'geometry-review.json')
assert digest==candidate['apkSha256']==final['apkSha256']==audit['apkSha256'] and candidate['code']==66
assert final['restoredAfterRestart'] and final['helperAbsent'] and final['newCapsuleSwitchOn'] and final['autoUpdateRestored']
assert final['originalSwitchesCompared']==23 and final['savedSummariesCompared']==32 and final['displayDistanceMeters']==1000
assert len(audit['changed'])==6 and len(audit['added'])==1 and len(audit['unchanged'])==82 and audit['tests']==304
assert scenes['allPassed'] and len(scenes['checks'])==11 and scenes['providerNewDeviceSuccess'] and scenes['providerPersistedAfterRestart']
assert len(media)==9 and all(m['fullDecode'] and m['audio']==['aac'] and m['video']==['h264'] for m in media)
assert geometry['nativeOnTextBounds']==geometry['nativeOffTextBounds'] and geometry['glyphSymmetricDifference']==0
assert cleanup['nothingHelperAbsent'] and cleanup['recordingServerAbsent'] and cleanup['navigationAbsent'] and cleanup['publicMockProvidersRemoved']
assert 'BUILD SUCCESSFUL' in (base/'build-code66.log').read_text() and 'v2): true' in (base/'signature-code66.txt').read_text()
integrity=load(base/'apk-checks-code66.json');assert integrity['apkSha256']==digest and len(integrity['checks'])==46
name='CleverMap-0.9.5-prototype-debug.apk';copy(apk,out/name)
rec=out/'recordings';rec.mkdir(exist_ok=True)
main={'03-old64-manual-update-with-audio.mp4','05-provider-first-with-audio.mp4','05b-provider-readback-with-audio.mp4','06-empty-route-with-audio.mp4','07-switch-range-with-audio.mp4'}
for m in media:copy(root/m['path'],(rec if m['file'] in main else out/'verification/recordings')/m['file'])
labels={'05-default-capsule-on':'原生設定：膠囊預設開啟','05b-provider-readback':'神盾6666／6323點實機讀回',
    '06b-empty-route-nav':'無前方候選：完整膠囊與—','06d-empty-menu':'展開選單：膠囊隱藏','06h-real-camera-info':'有前方候選：308公尺／60',
    '06i-cleared-old-camera':'回到空路線：舊資訊清除','07a-disabled-native-circle':'開關關閉：僅原生速度圓',
    '07b-enabled-empty-after-restart':'重新開啟並重啟：空路線仍顯示','07c-outside-range-capsule':'範圍外仍保留膠囊','07d-restored-distance-info':'恢復原1公里：執法資訊正常'}
figures=[]
for key,label in labels.items():
    copy(d/(key+'.png'),rec/(key+'.png'))
    figures.append(f'<figure><a href="{key}.png"><img loading="lazy" src="{key}.png"></a><figcaption>{html.escape(label)}</figcaption></figure>')
buttons={}
for movie,keys in [('06-empty-route-with-audio.mp4',['06b-empty-route-nav','06d-empty-menu','06h-real-camera-info','06i-cleared-old-camera']),('07-switch-range-with-audio.mp4',['07a-disabled-native-circle','07b-enabled-empty-after-restart','07c-outside-range-capsule','07d-restored-distance-info'])]:
    birth=(d/movie).stat().st_birthtime;duration=next(m['duration'] for m in media if m['file']==movie)
    buttons[movie]=''.join(f'<button onclick="document.getElementById(\'{movie[:2]}\').currentTime={max(0,min(duration-1,(d/(key+".png")).stat().st_mtime-birth-1)):.1f}">{html.escape(labels[key])}</button>' for key in keys)
(rec/'watch.html').write_text('''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>常駐膠囊與神盾更新</title><style>body{font:17px system-ui;max-width:1100px;margin:28px auto;padding:0 20px;background:#111827;color:#f1f5f9;line-height:1.75}video{max-width:100%;max-height:78vh}img{max-width:100%;max-height:570px}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(230px,1fr));gap:18px}figure{margin:0}a{color:#93c5fd}button{font:inherit;margin:5px;padding:8px}</style><h1>0.9.5 常駐膠囊與神盾更新</h1><p>Nothing A142／Android16／Maps26.46。影片均有真實系統音軌；導航為固定公開定位模擬。</p><h2>無前方執法也保留膠囊</h2><p>前段100公尺目標太近，被Maps判定抵達；有效短路線從200公尺目標開始。換目的地時先處理原生確認；06h才是有效執法資訊畫面。快速定位約略。</p><video id="06" controls preload="metadata" src="06-empty-route-with-audio.mp4"></video>'''+buttons['06-empty-route-with-audio.mp4']+'''<h2>開關保存與顯示範圍</h2><video id="07" controls preload="metadata" src="07-switch-range-with-audio.mp4"></video>'''+buttons['07-switch-range-with-audio.mp4']+'''<h2>神盾真實更新與讀回</h2><p>原生手動更新後已取得6666／6323個已映射點。第一段測試曾因官方工作已結束而未滿足預設的忙碌時序斷言；這不是神盾更新失敗，也不拿它宣稱忙碌交錯已實錄。</p><video controls preload="metadata" src="05-provider-first-with-audio.mp4"></video><video controls preload="metadata" src="05b-provider-readback-with-audio.mp4"></video><div class="grid">'''+''.join(figures)+'''</div><details><summary>舊code64失敗對照</summary><p>原生手動更新觸發的CleartextURLFilter拒絕保留於日誌；畫面當時仍可能顯示官方更新中。</p><video controls preload="metadata" src="03-old64-manual-update-with-audio.mp4"></video></details><p>23個原開關及32個設定摘要已核對，新開關ON、原1公里及自動更新ON還原。Nothing臨時工具已清理，Pixel助手保留。本輪未重新測試車載或真實道路。見<a href="../verification-report.md">完整驗證報告</a>。</p></html>''',encoding='utf-8')
report=f'''# 0.9.5 常駐時速膠囊與神盾點位更新修復

已依最新需求完成：正常導航時膠囊預設常駐，不再取決於路線有沒有前方執法點；原生設定新增「顯示時速膠囊」，預設ON，OFF只保留Maps原生速度圓。神盾更新已在目前連線的Nothing內實際成功，版本6666、已映射6323點，並經重新啟動快取讀回。

0.9.5-prototype／code66，APK SHA-256 `{digest}`。實測Nothing A142／Android16／Maps26.46.00.1016872485。開始時裝的是原0.9.3/code64；source差異基線則是已交付0.9.4/code65。測試跨2026-11-16至17，work目錄沿開始日期保留。

## 膠囊行為

原程式遇到無候選、範圍外、比對中或失敗會直接移除膠囊；現在只清除上方內容，以「—」保留未知速限及距離，不留下上一條路線的值。距離單位未知時留空，不虛構0公尺；沒有有效上圓速限時不加下圓超速紅框。

仍須處於正常導航且Maps原生時速元件可見；選單、設定、預覽、明細及停止導航仍不顯示，拖移時Maps隱藏原生速度則跟隨。開關與原1公里資訊範圍獨立保存：範圍只控制執法內容，範圍外仍有膠囊。保留原生下圓字型、單位及位置，沒有translation／尺寸／padding寫入；NativeSpeedBadge與NavigationHudModel原位元組未改。

正式11場景涵蓋：200公尺空候選路線常駐、選單隱藏／收合恢復、有候選308公尺／60、切回空路線清除舊值、OFF只剩原生圓、ON重啟保存後仍常駐、100公尺範圍外仍保留膠囊、恢復原1公里後資訊恢復，以及退出導航清理。新開關第一次原生讀回就是ON；OFF／ON均重新啟動確認。開關前後原生速度文字白色像素邊界同為[74,2031]..[129,2105]，像素差0，原生129px錨點中心[101.5,2066.5]未位移。

## 神盾更新：原因與修復

舊64在實機點擊「立即更新執法資料」重現IOException於com.android.okhttp.HttpHandler$CleartextURLFilter.checkURLPermitted，保留原有效資料。另有一個來源上的排程問題：17個官方來源正在同一worker更新時，beginUpdate直接return，使用者再點手動更新無法安排神盾，神盾完成狀態也要等官方工作結束才刷新。

先用正常TLS驗證檢查同路徑HTTPS，單次20秒沒有可用回應；這不代表HTTPS永遠不可用。HTTP固定端點回200／8080bytes。AegisClient現在使用模組專用、僅www.ainvest.com.tw:80與固定GetRenewPCams2.php的傳輸，不改Maps全域網路政策、URL handler或TLS驗證，不提供任意URL或跳轉。原HTTP端點及AES協定維持，沒有把它宣稱成HTTPS。

請求上限4KiB、回應8MiB、framing64KiB、單行8KiB，15秒connect與20秒整體response期限；DNS仍由平台處理，未涵蓋於Socket.connect期限。支援Content-Length、chunked及關閉連線分段，拒絕不完整／過大／非200／跳轉／歧義framing。13個獨立JVM檢查為10新增transport測試加3既有client測試，並非13新增測試。真實productionJava請求通過6654→6666、AES解碼、8572筆紀錄及cache roundtrip。

Repository改為單一、有限合併的神盾worker，官方來源獨立；保留自動1小時／手動60秒冷卻與連線前保存attempt、loaded保護、失敗留有效資料、游標／刪除紀錄、原子快取。神盾完成後即刷新狀態；gap latch只記實際接受排程，audit計算同步避免舊計算覆蓋新結果。只用原有生成的原型識別，不讀AndroidID、帳戶或私人位置，也沒有其他供應商請求。

手機實際日誌記錄Provider catalog checked; cursor=6666 mapped=6323，原生頁面顯示新時間與6323點，OFF／ON兩次重啟都從快取讀回同版本。首次更新的時序斷言要求讀回時官方仍忙碌，但當時已完成，故該斷言失敗；後續正式讀回成功，**不宣稱原生忙碌交錯已在本輪實錄**，獨立worker由來源審查佐證。桃園科技執法官方來源當次失敗而保留舊資料，與神盾成功分開顯示，沒有把全部官方來源都報成更新成功。6323是已映射點位數，不等於新增實體設備數；APK內原始快照仍保留，最新資料由更新後快取保存。

## 檢查、證據與收尾

全案304項JVM零失敗／跳過；lint零錯誤與一個既有OldTargetApi警告；46項APK檢查及v2簽章通過。相對65：6個main檔修改、1個新transport、82個main檔位元組相同；語音、資料資產、host符號與原生畫法未變。本次沒有重跑舊Maps雙版本解析，也沒有用舊車載影片當66驗證。

九段真實H264／AAC影片完整解碼，沒有麥克風或後製音訊。保留所有前置失敗：02按鈕文字讀取器有誤；05忙碌時序預期未滿足但更新已成功；06a過近100公尺目標讓Maps結束導航；06f是原生更換目的地確認，不當作有效執法資訊正例。正式案例使用06b／06h等後續核對的畫面。

23個原開關重啟後逐項相同，新開關ON；32個設定摘要核對，其中1公里數值單獨確認，說明文字依新行為更新。自動更新ON、語音ON／2倍、區間設定、旋轉0／0與定位原值保留。神盾更新快取留存，不回退新資料。Nothing臨時助手、模擬providers、導航、錄影server與自有UI暫存已清理；Pixel助手依指示保留，沒有對未連線Pixel作操作。新66留在目前Nothing，沒有聲稱Pixel66、車載／DHU、真實道路、藍牙、揚聲器或人工驗收。沒有Git發布，舊交付全部保留。

沿原parent6hx2x9Q3VcrCc6Rr；controls6j2cFgQ8XJ6p4vrr及provider implementation6hxMhcQH42Vh2wVr／verification6hxMhcR8mMvhCXHr，無替代任務。獨立manual6hx2xFQRvW3cHpxr與原其他HUD範圍保持OPEN，只由使用者人工驗收。checkpoint work/tracking-capsule-always-provider-update.json及work/tracking-navigation-hud.json。
'''
result=dict(version='0.9.5-prototype',versionCode=66,apk=dict(file=name,sha256=digest),generatedAt=datetime.now(timezone.utc).isoformat(),
    sourceAudit=audit,apkIntegrity=integrity,sceneReview=scenes,settingsRestored=final,processCleanup=cleanup,geometry=geometry,
    recordings=media,providerVersion=6666,mappedPoints=6323,providerDeviceSuccess=True,providerCachePersisted=True,
    providerBusyInterleavingRuntimeObserved=False,capsuleDefaultOn=True,emptyRouteCapsuleVerified=True,
    manualUserOnly=True,carRuntimeRetested=False,pixel66Tested=False,gitPublished=False)
for p in [out/'verification-report.md',root/'docs/verification/prototype-0.9.5.md']:p.write_text(report,encoding='utf-8')
for p in [out/'verification-report.json',root/'docs/verification/prototype-0.9.5.json']:write(p,result)
(out/'README.md').write_text('# CleverMap 0.9.5\n\n導航膠囊預設常駐，新原生開關可關閉；無候選以—表示。神盾更新修復，Nothing實際6666／6323點並重啟保存。recordings/watch.html有有聲錄影及畫面，完整限制見verification-report.md。\n',encoding='utf-8')
v=out/'verification';v.mkdir(exist_ok=True)
for n in ['build-code66.log','signature-code66.txt','manifest-code66.txt','apk-checks-code66.json','provider-review.md','production-live.txt','jvm-tests-final.txt','endpoint-probe-live.json','ProviderLiveCheck.java','probe-endpoints.ps1']:copy(base/n,v/n)
for n in ['source-audit.json','scene-review.json','media-audit.json','geometry-review.json','resume-original.json','final-after-restart.json','final-state.json','process-cleanup.json','mock-cleanup.json','candidate.json','metadata-original.json','final-device-readback.json','capsule-default.json','capsule-off-persistence.json','capsule-on-persistence.json','capsule-off-provider-cache.json','capsule-on-provider-cache.json','05b-provider-readback.json']:copy(d/n,v/n)
for n in ['03-old64-manual-update.log','05-provider-first.log','06-empty-route.log','07-switch-range.log']:copy(d/n,v/n)
for c in scenes['checks']:copy(d/(c['name']+'.json'),v/'scenes'/(c['name']+'.json'))
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):copy(p,v/p.name)
copy(root/'app/build/reports/lint-results-debug.xml',v/'lint-results-debug.xml')
files=[]
for folder in ['app/src','docs','tools','gradle/wrapper']:files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts and p.suffix not in ['.apk','.pyc','.class'])
files.extend(root/n for n in ['AGENTS.md','README.md','build.ps1','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','app/build.gradle'])
files=sorted(set(files));archive=out/'CleverMap-0.9.5-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(apk=result['apk'],source=dict(file=archive.name,sha256=sha(archive),files=len(files)),files=[dict(path=p.relative_to(out).as_posix(),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(out.rglob('*')) if p.is_file() and p.name!='manifest.json'])
write(out/'manifest.json',manifest)
print(json.dumps(dict(apk=result['apk'],source=manifest['source'],scenes=11,recordings=9,providerVersion=6666,mappedPoints=6323)))

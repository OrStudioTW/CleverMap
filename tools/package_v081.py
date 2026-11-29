"""Bind intersection wording delivery to actual code37, fresh device state and real output recordings."""
from pathlib import Path
from datetime import datetime,timezone
import hashlib,json,shutil,zipfile,xml.etree.ElementTree as E,html,sys
root=Path(__file__).resolve().parents[1];e=root/'work/junction-speech';d=e/'device';out=root/'dist/0.8.1-prototype'
sha=lambda p:hashlib.sha256(Path(p).read_bytes()).hexdigest()
read=lambda p:Path(p).read_text(encoding='utf-8-sig')
load=lambda p:json.loads(read(p))
def write(p,x):p.write_text(json.dumps(x,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
out.mkdir(exist_ok=True);videos=out/'recordings';videos.mkdir(exist_ok=True)
chosen=[('02-single','單一模式：路口提醒、距離回退與第二第三階段'),('03-mixed','混合模式：完整導航與同一組階段文案')]
cards=[]
for prefix,title in chosen:
    source=d/(prefix+'-with-audio.mp4');assert 'Recording complete' in read(source.with_suffix('.log'))
    target=videos/source.name
    if not target.exists() or sha(target)!=sha(source):shutil.copy2(source,target)
    cards.append(f'<article><h2>{html.escape(title)}</h2><video controls preload="metadata" src="recordings/{source.name}"></video><p class="status"></p></article>')
page='''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>CleverMap 0.8.1 有聲驗證</title><style>body{max-width:1100px;margin:30px auto;padding:0 20px;background:#141922;color:#edf3fa;font:17px/1.7 system-ui}article{padding:20px;background:#202936;margin:24px 0;border-radius:15px}video{max-width:100%;height:650px;background:#000}a{color:#93c5fd}h1,h2{line-height:1.4}</style><h1>CleverMap 0.8.1 有聲驗證</h1><p>Nothing A142／Maps 26.45，公開路線定位模擬40公里／小時；Maps自身速度估計可能不同。兩段均為最終code37，錄製實際裝置輸出聲音，沒有麥克風或後加配音。這是模擬，實際道路與人工驗收另行進行。</p><p>路口科技執法使用明確來源地址與路線／方向證據，缺地址的測速點保留距離。一般第二第三階段採共同距離簡句；真正中斷後仍精簡補播，避免讀出過期距離。各類設定距離保留原值。<a href="播報清單.txt">全部中文播報清單</a> · <a href="verification-report.md">完整報告</a></p>'''+''.join(cards)+'''<script>document.querySelectorAll('video').forEach(v=>v.addEventListener('loadedmetadata',()=>v.nextElementSibling.textContent='片長 '+v.duration.toFixed(1)+' 秒；可開啟音量並拖曳播放。'));</script></html>'''
(out/'有聲實測.html').write_text(page,encoding='utf-8')
shutil.copy2(root/'docs/voice-content-0.8.1.md',out/'播報清單.txt')
if '--preview-only' in sys.argv:print(out/'有聲實測.html');sys.exit(0)

tests=[]
for p in sorted((root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')):
    t=E.parse(p).getroot();assert all(int(t.get(k))==0 for k in ['failures','errors','skipped']);tests.append(dict(name=t.get('name'),tests=int(t.get('tests'))))
assert sum(t['tests'] for t in tests)==257
assert 'BUILD SUCCESSFUL' in read(e/'build-code37.log')
assert 'PASS 1308 APK packaging assertions' in read(e/'apk-checks.txt')
assert 'PASS 7 independent junction APK assertions' in read(e/'junction-apk.log')
assert 'classes=221 methods=1175' in read(e/'unchanged-native-controls.log')
assert 'v2): true' in read(e/'signature.txt')
lint=[dict(id=x.get('id'),severity=x.get('severity')) for x in E.parse(root/'app/build/reports/lint-results-debug.xml').getroot()];assert lint==[dict(id='OldTargetApi',severity='Warning')]
apk=root/'app/build/outputs/apk/debug/app-debug.apk';expected='b9465e32fbb7f99f6b29e06642d1b5984f3069ebba0fc6de53ad15ee9e44cc58';assert sha(apk)==expected
final=load(d/'final-state.json');original=load(d/'original.json');assert final['apkSha256']==expected and final['restartReadback'] and final['settings']==original['settings']
assert not final['helperPresent'] and not final['navigationActive']
assert all(load(d/'final-cleanup-live.json')[k] for k in ['mockHelperAbsent','navigationStopped','captureServerAbsent'])
analysis=load(e/'verification.json');runs={r['log'].removesuffix('-module.log'):r for r in analysis['runs']};media={m['file']:m for m in analysis['media']}
for prefix,_ in chosen:
    r=runs[prefix];m=media[prefix+'-with-audio.mp4'];assert load(d/(prefix+'-binding.json'))['apkSha256']==expected
    assert not any(r[k] for k in ['ownEventOverlap','audiblePrefixOverlap','postpassAlarmStarts','completedStageDuplicates','disabledAlarmStarts'])
    assert m['rms']>0 and {s['codec'] for s in m['streams']}=={'aac','h264'} and sha(d/m['file'])==m['sha256']
single=runs['02-single'];assert any(t['stage']==0 and t['kind']=='TECHNOLOGY' for t in single['completedJunctions'])
for kind in ['SPEED','TECHNOLOGY']:
    assert {t['stage'] for t in single['completedNormalLaterStages'] if t['kind']==kind}=={1,2}
apkname='CleverMap-0.8.1-prototype-debug.apk';shutil.copy2(apk,out/apkname)
v=out/'verification';v.mkdir(exist_ok=True)
for name in ['build-code37.log','manifest.txt','signature.txt','apk-checks.txt','junction-apk.log','unchanged-native-controls.log','unchanged-native-controls.txt','product-delta.json','production-source-audit.json','verification.json','browser-check.json']:
    shutil.copy2(e/name,v/name)
for p in d.glob('*.json'):shutil.copy2(p,v/p.name)
for p in d.glob('*-module.log'):shutil.copy2(p,v/p.name)
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):shutil.copy2(p,v/p.name)
shutil.copy2(root/'app/build/reports/lint-results-debug.xml',v/'lint-results-debug.xml')
proof=load(e/'production-source-audit.json')
merged=[c for c in runs['03-mixed']['merged'] if c['tailOutcome']=='FINISHED_AUDIO' and c['mode']!='CHIME']
assert any(c['kind']=='TECHNOLOGY' and c['stage']==2 and c['mode']=='APPROACH' and c['nativeEnd'] is not None for c in merged)
result=dict(version='0.8.1-prototype',versionCode=37,apk=dict(file=apkname,sha256=expected),unitTests=257,tests=tests,lint=lint,apkChecks=1308,junctionDexChecks=7,
    retainedDexProof=dict(baseline='0.8.0/code36',classes=221,existingMethods=1175,exactResourcesHostSemanticsProvider=True,baselineHostAssertions={'26.44':7483,'26.45':6994},newHostResolutionRun=False),
    productDelta=load(e/'product-delta.json'),sourceAudit=proof,device=dict(model='Nothing A142',android=16,maps='26.45.00.1011720968',simulation=True,restored=final),
    recordings=[dict(title=title,binding=load(d/(prefix+'-binding.json')),**media[prefix+'-with-audio.mp4']) for prefix,title in chosen],completedMixedChains=merged,
    limitations=['No road/lane IDs or complete at-grade intersection geometry','Device positive junction example is TECHNOLOGY; SPEED junction wording is local/DEX verified','Source485named/3publicrouteconfirmed are offline bundled catalog counts; current phone provider cache may differ','Native steps govern maneuver priority/timing, not independent intersection identity','Interrupted recovery remains compact without reusing stale distance','No new realroad/BT/Auto/human hearing acceptance'],generatedAt=datetime.now(timezone.utc).isoformat())
text=f'''# CleverMap 0.8.1 路口播報驗證

2026-11-14，code37／API102／v2簽章。APK SHA256 `{expected}`，已安裝Nothing A142／Android16／Maps26.45.00.1011720968。0.8.0與更早交付及影片保留。

路口稱呼要求來源地址明載兩條不同道路交會、所選路線20m內、已知方向再次核對及同一沿線命中。排除附近、前後偏移、單道路路口、未知方向、旁邊道路、移動測速及交流道等描述。原生步驟供轉向優先與時間預算，不把轉彎當路口證據；直行可由明確來源地址確認。沒有完整道路／車道ID，不能宣稱涵蓋所有路口或立體交叉。

測速／科技正常第二第三階段，混合與獨立共用同一文案產生器：一般只說距離；明示測速、速度有效且超速才加整數時速與警語。各自原設定距離未修改。第一段保留類型完整資訊，確認路口才替換開頭。真正中斷後仍以無舊距離精簡補播；導航前段結束時若距離目標已過期，取消該尾段並依既有有限重試處理。三類短音、重要導航優先及完成防重未改。

本機257項JVM全過（13項新回歸），lint0錯誤／既有OldTargetApi警告1項；APK1308項，7項獨立DEX確認路線→路口辨識、混合→階段文案及播放前距離核對在實際APK路徑。相對0.8.0，221個原生／控制／來源／區間／音訊／政策類別的1175既有方法與引用及資源／hostsemantics／來源資產逐一相同，因此保留原兩版Maps7483／6994契約證據，沒有把它們寫成這輪重新執行。

產品實際解析6312個來源點，其中485筆地址符合命名格式；原公開路線5筆原始命中中3筆可確認路口，嚴格科技分組後1筆路口提醒＋2筆無地址測速回退。這是打包資料離線核對，手機目前有效來源快取可能不同，不把離線筆數冒充裝置現況。

02單一模式有聲錄到科技路口第一段、科技第二400m／第三150m與測速第二300m／第三150m完整完成；距離略有宿主更新／音訊時間誤差，不保證精確公尺。03混合模式完成的同原生工作前段／尾段鏈共{len(merged)}組，詳JSON與原始事件紀錄；沒有完成的接續不列成功。兩段均為最終APK、公開GPS模擬40km/h，Maps原生速度估計可不同，實際REMOTE_SUBMIX輸出H264＋AAC完整解碼且非零音訊，無麥克風或後加配音。事件未見自身／完整觀察到的導航前段重疊、完成階段重複、靜音啟動或通過後接近播報。

本輪實機路口正例是科技執法；測速路口分支為本機回歸與實際DEX驗證，不能冒稱已路測。影片是模擬，沒有道路／BT／Auto／人的可聽辨驗收。原人工任務與父任務仍未完成。細節：docs/junction-speech-0.8.1.md；不分類的全部中文句型：docs/voice-content-0.8.1.md及交付目錄「播報清單.txt」。

最終還原錄影為{final['restorationRecording']}；原設定全數重開讀回一致，語音／除錯OFF，兩模式ON，通過ON，三種短音ON／提示4，區間估算／範圍OFF，旋轉0/0、位置ON、Maps原MINIMAL。模擬助手／provider／導航／錄影server已清理，保留最終APK。證據 verification/final-state.json、final-cleanup-live.json。01與最終設定錄影若音軌為零，是未播放測試語音的預期情形，不列語音成功證據。04還原助手誤把路線預覽中的測速標記當成設定頁，未完成；原始失敗影片／日誌保留，修正的是工作區助手，沒有為此更改產品APK或重跑有效播報測試。
'''
for p in [out/'verification-report.md',root/'docs/verification/prototype-0.8.1.md']:p.write_text(text,encoding='utf-8')
for p in [out/'verification-report.json',root/'docs/verification/prototype-0.8.1.json']:write(p,result)
files=[]
for folder in ['app/src','docs','tools','gradle/wrapper']:files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts and p.suffix not in ['.apk','.pyc','.class'])
for n in ['AGENTS.md','README.md','build.ps1','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','app/build.gradle']:
    p=root/n
    if p.exists():files.append(p)
files=sorted(set(files));archive=out/'CleverMap-0.8.1-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
manifest=dict(apk=result['apk'],source=dict(file=archive.name,sha256=sha(archive),files=len(files)),files=[dict(path=p.relative_to(out).as_posix(),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(out.rglob('*')) if p.is_file() and p.name!='manifest.json'])
write(out/'manifest.json',manifest)
print(json.dumps(dict(apk=result['apk'],source=manifest['source'],status='ENGINEERING_AND_RECORDED_SIMULATION_COMPLETE_MANUAL_OPEN'),ensure_ascii=False))

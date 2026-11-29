"""Deliver serial enforcement speech and native rate using final-code recorded evidence."""
from pathlib import Path
from datetime import datetime,timezone
import hashlib,json,shutil,zipfile,xml.etree.ElementTree as E,html,sys
root=Path(__file__).resolve().parents[1];e=root/'work/serial-speech-rate';d=e/'device';out=root/'dist/0.8.2-prototype'
sha=lambda p:hashlib.sha256(Path(p).read_bytes()).hexdigest()
read=lambda p:Path(p).read_text(encoding='utf-8-sig')
load=lambda p:json.loads(read(p))
def write(p,x):p.write_text(json.dumps(x,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
out.mkdir(exist_ok=True);videos=out/'recordings';videos.mkdir(exist_ok=True)
chosen=[('07-calibration-mixed','正常1倍：導航與警報'),('08-fast-mixed','1.5倍：轉彎、科技執法與下一個測速點排程')]
cards=[]
for prefix,title in chosen:
    source=d/(prefix+'-with-audio.mp4');assert 'Recording complete' in read(source.with_suffix('.log'))
    target=videos/source.name
    if not target.exists() or sha(target)!=sha(source):shutil.copy2(source,target)
    cards.append(f'<article><h2>{html.escape(title)}</h2><video controls preload="metadata" src="recordings/{source.name}"></video><p class="status"></p></article>')
(out/'有聲實測.html').write_text('''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>CleverMap 0.8.2 有聲驗證</title><style>body{max-width:1100px;margin:30px auto;padding:0 20px;background:#141922;color:#edf3fa;font:17px/1.7 system-ui}article{padding:20px;background:#202936;margin:24px 0;border-radius:15px}video{max-width:100%;height:650px;background:#000}a{color:#93c5fd}h1,h2{line-height:1.4}</style><h1>CleverMap 0.8.2 有聲驗證</h1><p>同一最終code42，Nothing A142／Maps26.45，公開路線定位模擬40公里／小時；Maps自身速度估計可能不同。實際REMOTE_SUBMIX裝置輸出H264＋AAC，無麥克風或後加配音。</p><p>科技執法依序處理，確認通過後才播報下一個測速點的完整首次提醒。Maps「測速照相」設定新增「播報語速」0.75～2倍，預設1倍；開啟語音總開關後套用支援的導航與警報，提示音維持原速。已還原原設定，重測需自行開啟語音。這是模擬，真實道路、藍牙／Auto與人工聽辨另行驗收。</p><p><a href="播報清單.txt">全部中文播報文字</a> · <a href="verification-report.md">驗證報告</a></p>'''+''.join(cards)+'''<script>document.querySelectorAll('video').forEach(v=>v.addEventListener('loadedmetadata',()=>v.nextElementSibling.textContent='片長 '+v.duration.toFixed(1)+' 秒；可開啟音量並拖曳播放。'));</script></html>''',encoding='utf-8')
shutil.copy2(root/'docs/voice-content-0.8.2.md',out/'播報清單.txt')
if '--preview-only' in sys.argv:print(out/'有聲實測.html');sys.exit(0)

expected='7fc92610f96557269eb34aa0e58aceb200fdf23b7175d9dcd03582d658171c53';apk=root/'app/build/outputs/apk/debug/app-debug.apk';assert sha(apk)==expected
proof=load(e/'production-source-audit.json');assert proof['unitTests']==277
assert 'BUILD SUCCESSFUL' in read(e/'build-code42-final.log')
assert 'PASS 1354 APK packaging assertions' in read(e/'code42-apk-checks.txt')
assert 'PASS 17 independent serial/rate APK assertions' in read(e/'code42-serial-apk.log')
for suffix,count in [('2644',7483),('2645',6994)]:
    assert f'PASS {count} cross-version production/DEX assertions' in read(e/f'code42-contracts-{suffix}.log')
    assert 'PASS 15 independent speech-wrapper APK assertions; paths=3' in read(e/f'code42-wrapper-{suffix}.log')
assert 'v2): true' in read(e/'code42-signature.txt')
lint=[dict(id=x.get('id'),severity=x.get('severity')) for x in E.parse(root/'app/build/reports/lint-results-debug.xml').getroot()];assert lint==[dict(id='OldTargetApi',severity='Warning')]
original=load(d/'original.json');final=load(d/'final-state.json')
assert final['apkSha256']==expected and final['restartReadback'] and final['settings']==original['settings'] and final['speechRate']==original['speechRateOriginal']=='1'
assert not final['helperPresent'] and not final['navigationActive'] and final['debugOffSilence']
assert all(load(d/'final-cleanup-live.json')[k] for k in ['mockHelperAbsent','navigationStopped','captureServerAbsent'])
analysis=load(e/'verification.json');runs={r['log'].removesuffix('-module.log'):r for r in analysis['runs']};media={m['file']:m for m in analysis['media']}
for prefix,_ in chosen:
    r=runs[prefix];m=media[prefix+'-with-audio.mp4'];assert load(d/(prefix+'-binding.json'))['apkSha256']==expected
    assert not any(r[k] for k in ['ownEventOverlap','audiblePrefixOverlap','postpassAlarmStarts','completedStageDuplicates','disabledAlarmStarts'])
    assert m['rms']>0 and {s['codec'] for s in m['streams']}=={'aac','h264'} and sha(d/m['file'])==m['sha256']
normal=runs[chosen[0][0]];fast=runs[chosen[1][0]]
merged=[c for c in fast['merged'] if c['tailOutcome']=='FINISHED_AUDIO' and c['mode']!='CHIME']
assert any(c['prefixEnd']<=c['tailStart'] and c['nativeEnd']>=c['tailEnd'] for c in merged)
for r,rate in [(normal,1),(fast,1.5)]:
    for role in ['GUIDANCE','ALARM']:assert any(x['role']==role and x['applied']==rate and x.get('outcome')=='FINISHED_AUDIO' for x in r['speechRates']),(role,rate)
serial=[x for x in fast['serialFirsts'] if x['kind']=='SPEED' and x['outcome']=='FINISHED_AUDIO' and x['priorRelease'] and x['priorRelease']['kind']=='TECHNOLOGY' and x['priorRelease']['endRemaining']<=-15]
assert serial,'completed next full first after observed technology release required'
assert not fast['serialViolations']
assert any(t['kind']=='TECHNOLOGY' and t['mode']=='PASSED' and t.get('outcome')=='FINISHED_AUDIO' and t['end']<serial[0]['start'] for t in fast['tickets'])
assert fast['chimeCapsMs'] and all(440<=ms<=500 for ms in fast['chimeCapsMs'])
assert not any(x['source']=='CHIME' for x in fast['speechRates'])
rateProof=[x for x in fast['speechRates'] if x['applied']==1.5 and x.get('outcome')=='FINISHED_AUDIO' and 'observedMs' in x and x['expectedMs']-200<=x['observedMs']<=x['expectedMs']+600]
assert {x['role'] for x in rateProof}=={'GUIDANCE','ALARM'}
assert any(x.get('prompt')=='ACT' for x in fast['speechRates'] if x['role']=='GUIDANCE' and x['applied']==1.5),'actual action guidance rate required'
apkname='CleverMap-0.8.2-prototype-debug.apk';shutil.copy2(apk,out/apkname)
result=dict(version='0.8.2-prototype',versionCode=42,apk=dict(file=apkname,sha256=expected),unitTests=277,tests=proof['tests'],lint=lint,apkChecks=1354,ownDexChecks=17,
    realMapsFreshParity={'26.44':7483,'26.45':6994},nativePlayerDexChecks={'26.44':15,'26.45':15},sourceAudit=proof,
    serialFirsts=serial,serialViolations=fast['serialViolations'],completedMixedChains=merged,chimeCapsMs=fast['chimeCapsMs'],rateTimingProof=rateProof,normalRates=normal['speechRates'],fastRates=fast['speechRates'],
    device=dict(model='Nothing A142',android=16,maps='26.45.00.1011720968',simulation=True,restored=final),
    recordings=[dict(title=title,binding=load(d/(prefix+'-binding.json')),**media[prefix+'-with-audio.mp4']) for prefix,title in chosen],
    controls=load(d/'controls-results.json'),controlsAttribution='Six restart-persisted choices recorded on code38; rate preference/settings sources unchanged through code42; finalcode42 selected1/1.5/restart1 readbacks retained',
    limitations=['Public mock GPS40km/h, not realroad/BT/Auto/human hearing acceptance','Unknown/local non-MediaPlayer speech sources retain native speed','Only supported spoken clips are sped up; chimes/non-audio and synthesis latency retained','Fully passed means matched point or farthest grouped source plus15m, not complete enforcement corridor geometry','Voice masterOFF preserves native guidance1x','Priorcode38–41 recordings/build failures retained as attempts, not finalcode42 proof','No prior D8 method-equality counts claimed; source bytes plus fresh independent APK decoding used'],generatedAt=datetime.now(timezone.utc).isoformat())
examples='\n'.join(f"- {x['role']}／{x.get('prompt') or x['kind']}：原始{x['rawMs']}ms，1.5倍預計{x['expectedMs']}ms，實際完成區間{x['observedMs']}ms。" for x in rateProof[:6])
report=f'''# CleverMap 0.8.2 排程與語速驗證

2026-11-14，code42／API102／v2。APK SHA256 `{expected}`，已安裝Nothing A142／Android16／Maps26.45.00.1011720968；0.8.1及更早交付保留。

最近啟用的執法點持續擁有播報順序，科技同路口分組以最遠來源成員再加15m確認通過。後方點位的獨立語音、混合準備／領用及播放前檢查都遵守相同排程。開啟通過後提醒時先處理有效通過語音，下一點再以當下距離播放完整首次提醒；首次完成後已過期的第二／第三階段不連續追補。保留重要原生導航優先、最多三次失敗重試與最後100m提示音。

原生設定「播報語速」提供0.75／1／1.25／1.5／1.75／2倍，預設1。開啟語音總開關時，支援的原生導航（含轉彎）與本工具語音共同套用；關閉時原生導航維持1倍。只在原生MediaPlayer.start生命週期套用、維持音高，不另開播放器或改系統TTS。非零PlaybackParams本身啟動已準備播放器，因此略過同一次原start，避免重複啟動。正常1倍使用原生start。原生包裝、型別片段陣列與播放器葉節點均以播放／時長／唯一欄位關係解析；深度與數量有界，未知來源保留原速。提示音、靜音片段與合成延遲不加速。

最終277項JVM全過，lint0錯誤／既有OldTargetApi警告1；1354項APK與17項獨立DEX檢查。兩個實際Maps APK重新執行完整生產解析＋獨立DEX比對7483／6994項；新包裝／多片段／葉節點各版15項，皆為本輪重新執行。相對0.8.1的主程式／資產逐檔核對，{len(proof['unchanged'])}檔位元相同；來源資料、配對／路線匹配、既有混合生命週期與短音實作保留。沒有沿用先前的DEX方法相等筆數，因D8重新編號合成類別，改以源碼與重新解析核對。

07正常1倍與08快速1.5倍影片均為同一最終code42，實際裝置REMOTE_SUBMIX輸出H264＋AAC，無麥克風／後加配音。完整解碼非零音訊，公開定位模擬40km/h，原生顯示速度可不同。1.5倍的要求與getPlaybackParams實際倍率，以及原生完整完成區間對照如下（含少量開始／回呼延遲，不是精確時長保證）：

{examples}

08完成{len(serial)}筆確認科技執法釋放後的測速完整FIRST，逐筆時間與endRemaining在JSON及原始queue-release紀錄。科技分組最遠成員已通過21m時釋放，先完整播放科技「已通過」，再從固定測速剩餘321m開始完整首次提醒，275m完成；此時原300m第二階段已過，不連續補報。另有完整混合接續：4000ms導航前段後接1598ms科技第三階段，同一原生工作完整結束。此次沒有在前點仍未通過時提前播報下一點；本機回歸另覆蓋分組最遠成員、等待首次、過期階段、不補播已通過點、靜音／停用／改道／有限重試。兩個最終影片事件未見自身／完整觀察到的導航前段重疊、完成階段重複、靜音啟動或通過後接近語音；人工聽感仍需使用者驗收。

原生六倍率保存／重開測試在code38完成，該設定來源到code42位元相同；code42本輪有1倍、1.5倍選擇與最終1倍重開讀回。早期code38–41及失敗／未能變速的錄影與日誌保留，不能當作最終變速成功證據。準備中可能先出現unsupported，後續真正播放成功以applied倍率與完成事件判定。

最終還原錄影{final['restorationRecording']}；原語音／除錯OFF、混合與單一ON、通過ON、三類短音ON／提示4、區間估算／範圍OFF、旋轉0/0、位置ON、Maps原MINIMAL；新倍率回到首次預設1。重開逐項讀回、除錯OFF無新詳細紀錄、助手／provider／導航／錄影server清理及手機最終APK雜湊均已核對。原始證據見verification/final-state.json與final-cleanup-live.json。

實際道路、藍牙／Android Auto、人工可聽辨與所有非MediaPlayer／離線TTS來源尚未驗收。通過判斷指沿線資料點／最遠分組成員，不宣稱完整科技執法或區間道路範圍。原父任務與獨立人工驗收保持未完成。全部中文句型維持39條，見播報清單.txt；設計見docs/serial-speech-rate-0.8.2.md。
'''
for p in [out/'verification-report.md',root/'docs/verification/prototype-0.8.2.md']:p.write_text(report,encoding='utf-8')
for p in [out/'verification-report.json',root/'docs/verification/prototype-0.8.2.json']:write(p,result)
v=out/'verification';v.mkdir(exist_ok=True)
for name in ['build-code42-final.log','code42-manifest.txt','code42-signature.txt','code42-apk-checks.txt','code42-serial-apk.log','code42-wrapper-2644.log','code42-wrapper-2645.log','code42-contracts-2644.log','code42-contracts-2645.log','production-source-audit.json','verification.json','browser-check.json']:
    shutil.copy2(e/name,v/name)
for pattern in ['*.json','*-module.log','*-with-audio.log']:
    for p in d.glob(pattern):shutil.copy2(p,v/p.name)
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):shutil.copy2(p,v/p.name)
shutil.copy2(root/'app/build/reports/lint-results-debug.xml',v/'lint-results-debug.xml')
files=[]
for folder in ['app/src','docs','tools','gradle/wrapper']:files.extend(p for p in (root/folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts and p.suffix not in ['.apk','.pyc','.class'])
for n in ['AGENTS.md','README.md','build.ps1','build.gradle','settings.gradle','gradle.properties','gradlew','gradlew.bat','app/build.gradle']:
    p=root/n
    if p.exists():files.append(p)
files=sorted(set(files));archive=out/'CleverMap-0.8.2-prototype-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert z.testzip() is None
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
write(out/'manifest.json',dict(apk=result['apk'],source=dict(file=archive.name,sha256=sha(archive),files=len(files)),files=[dict(path=p.relative_to(out).as_posix(),bytes=p.stat().st_size,sha256=sha(p)) for p in sorted(out.rglob('*')) if p.is_file() and p.name!='manifest.json']))
print(json.dumps(dict(apk=result['apk'],sourceSha256=sha(archive),status='RECORDED_SIMULATION_COMPLETE_MANUAL_OPEN'),ensure_ascii=False))

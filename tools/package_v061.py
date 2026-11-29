"""Package the measured Pixel startup repair; preserve all historical deliveries."""
from pathlib import Path
from datetime import datetime,timezone,timedelta
import hashlib,json,re,shutil,zipfile
import xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]
read=lambda p:p.read_text(encoding='utf-8-sig')
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
version='0.6.1-prototype'
apk=root/'app/build/outputs/apk/debug/app-debug.apk'
expected='1e95bd896d416991983ea07324bf518938353d46f88ded672a2c7251b3142dc5'
device=root/'work/device-v0.6-debug';analysis=root/'work/cross-version'
assert sha(apk)==expected==sha(device/'installed-module-v0.6.1.apk')
assert "versionName '0.6.1-prototype'" in read(root/'app/build.gradle')
assert 'BUILD SUCCESSFUL' in read(root/'work/build-v0.6.1.log')
tests={}
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):
    x=ET.parse(p).getroot();assert all(int(x.get(k))==0 for k in ['failures','errors','skipped'])
    tests[x.get('name')]=int(x.get('tests'))
assert sum(tests.values())==83
lint=root/'app/build/reports/lint-results-debug.xml'
assert [(x.get('id'),x.get('severity')) for x in ET.parse(lint).getroot()]==[('OldTargetApi','Warning')]
counts={'verify-26.44-v0.6.1.txt':4629,'verify-26.45-v0.6.1.txt':4609,'apk-verification-v0.6.1.txt':390,'compatibility-apk-v0.6.1.txt':12,'native-renderer-apk-v0.6.1.txt':11}
for name,count in counts.items():assert f'PASS {count} ' in read(analysis/name)
signature=read(analysis/'apk-signature-v0.6.1.txt')
assert signature.startswith('Verifies') and 'v2 scheme (APK Signature Scheme v2): true' in signature
assert '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in signature
cold=read(device/'cold-v0.6.1.log');warm=read(device/'persisted-v0.6.1-restored-module.log')
assert 'cache=false; elapsedMs=8314' in cold and 'cache=true; elapsedMs=111' in warm
assert 'cache=false; elapsedMs=62236' in read(device/'initial-module.log')
states=json.loads(read(device/'final-settings-v0.6.1-states.json'));assert len(states)==8 and all(states.values())
persisted=json.loads(read(device/'persisted-v0.6.1-persisted.json'))
assert persisted['persisted']['在地圖顯示執法位置']==False and persisted['persisted']['科技執法']==False
visual=[dict(file=f,sha256=sha(device/f),agentVisualInspection=True,result=r) for f,r in [
    ('technology-v0.6.1.png','native technology icon and badge visible'),
    ('technology-off-v0.6.1.png','technology icon and badge absent; host route retained'),
    ('technology-restored-v0.6.1.png','native technology icon and badge visible again')]]
record=dict(version=version,versionCode=7,timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),apkSha256=expected,
    phoneApkSha256=expected,device=dict(model='Pixel 7 Pro',reportedAndroid='17',reportedSdk=37,maps='26.45.00.1011720968',mapsCode=1068868465),
    tests=tests,testTotal=83,lint=dict(errors=0,warnings=1),staticAssertions=counts,
    startupMs=dict(previousCold=62236,currentCold=8314,dex=6624,graph=8295,previousWarm=66,currentWarm=111),
    startupSampleOnly=True,settingsPassed=True,persistence= persisted,finalControls=states,
    visualEvidence=visual,speed60VisuallyConfirmed=False,sectionDeviceRerun=False,
    sourceOnlineUpdatePassed=False,sourceFailure='DNS/HTTP read; retained data',navigationStarted=False,androidAutoTested=False,
    rotationRestored=dict(accelerometer_rotation=0,user_rotation=0),versionAllowlist=False,apkAllowlist=False,
    todoist=dict(parent='6hx2x9Q3VcrCc6Rr',debug='6hx4p3Vw6CW3HJhJ',verification='6hx4p3Vr5RmG7GRJ',manual='6hx2xFQRvW3cHpxr'))
reports=root/'docs/verification';(reports/'prototype-0.6.1.json').write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
delivery=root/'dist'/version;evidence=delivery/'verification';evidence.mkdir(parents=True,exist_ok=True)
paths=[root/'work/build-v0.6.1.log',lint,root/'app/build/reports/lint-results-debug.txt',*[analysis/n for n in counts],analysis/'manifest-v0.6.1.txt',analysis/'apk-signature-v0.6.1.txt',reports/'prototype-0.6.1.md',reports/'prototype-0.6.1.json']
paths += [device/n for n in ['initial-module.log','warm-original.log','cold-v0.6.1.log','persisted-v0.6.1-restored-module.log','persisted-v0.6.1-persisted.json','final-settings-v0.6.1-states.json','technology-off-v0.6.1-module.log']]
for p in paths:shutil.copyfile(p,evidence/p.name)
for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'):shutil.copyfile(p,evidence/p.name)
target=delivery/f'CleverMap-{version}-debug.apk';shutil.copyfile(apk,target)
files=[root/n for n in ['.gitignore','AGENTS.md','README.md','settings.gradle','build.gradle','gradle.properties','gradlew','gradlew.bat','build.ps1','app/build.gradle']]
for directory in ['app/src','gradle','tools','docs','data']:
    files.extend(p for p in (root/directory).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files=sorted(set(files));archive=delivery/f'CleverMap-{version}-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in files:z.write(p,p.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist())==len(files)
    for p in files:assert z.read(p.relative_to(root).as_posix())==p.read_bytes()
(delivery/'SHA256SUMS.txt').write_text('\n'.join(f'{sha(p)}  {p.name}' for p in [target,archive])+'\n',encoding='utf-8')
tracking=root/'work/tracking-cross-version-device.json';x=json.loads(read(tracking));x.update(stage='packaged-awaiting-final-tracking-readback',record=record,sourceFilesVerified=len(files),sourceSha256=sha(archive),pendingExternalWrites=[],next='Complete original verification child; keep original parent/manual open for moving navigation and remaining acceptance')
tracking.write_text(json.dumps(x,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(dict(apk=str(target),apkSha256=sha(target),sourceFiles=len(files),sourceSha256=sha(archive)),ensure_ascii=False))

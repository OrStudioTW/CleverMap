"""Package only the verified distance revision; other route enhancements remain incomplete."""
from pathlib import Path
from datetime import datetime, timezone, timedelta
import hashlib
import json
import shutil
import zipfile
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[1]
version = '0.6.2-prototype'
read = lambda p: p.read_text(encoding='utf-8-sig')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest()
evidence = root / 'work/route-enhancements'
apk = root / 'app/build/outputs/apk/debug/app-debug.apk'
assert 'BUILD SUCCESSFUL' in read(evidence / 'build-v0.6.2.log')
metadata = json.loads(read(apk.parent / 'output-metadata.json'))['elements'][0]
assert metadata['versionName'] == version and metadata['versionCode'] == 8
assert 'Verifies' in read(evidence / 'signature-v0.6.2.txt')
assert '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in read(evidence / 'signature-v0.6.2.txt')
checks = {'apk-v0.6.2.txt': 396, 'compatibility-apk-v0.6.2.txt': 12, 'native-renderer-v0.6.2.txt': 11}
for name, count in checks.items():
    assert f'PASS {count} ' in read(evidence / name)
resources = read(evidence / 'resources-v0.6.2.txt')
for text in ['About %1$s ahead', '%1$s 公里', '%1$s 公尺', '%1$s km', '%1$s m']:
    assert text in resources

tests = {}
test_files = sorted((root / 'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml'))
for path in test_files:
    x = ET.parse(path).getroot()
    assert all(int(x.get(k)) == 0 for k in ['failures', 'errors', 'skipped'])
    tests[x.get('name')] = int(x.get('tests'))
assert sum(tests.values()) == 88
lint = root / 'app/build/reports/lint-results-debug.xml'
assert [(x.get('id'), x.get('severity')) for x in ET.parse(lint).getroot()] == [('OldTargetApi', 'Warning')]

expected_changes = {
    'app/src/main/java/tw/orstudio/clevermap/DistanceFormat.java',
    'app/src/main/java/tw/orstudio/clevermap/NativeUi.java',
    'app/src/main/java/tw/orstudio/clevermap/Settings.java',
    'app/src/main/res/values/strings.xml',
    'app/src/main/res/values-b+zh+Hant/strings.xml',
    'app/src/test/java/tw/orstudio/clevermap/DistanceFormatTest.java',
}
previous = root / 'dist/0.6.1-prototype/CleverMap-0.6.1-prototype-source.zip'
unchanged = 0
with zipfile.ZipFile(previous) as old:
    changed = set()
    current_names = set()
    for path in (root / 'app/src').rglob('*'):
        if not path.is_file():
            continue
        name = path.relative_to(root).as_posix()
        current_names.add(name)
        if name not in old.namelist() or old.read(name) != path.read_bytes():
            changed.add(name)
        else:
            unchanged += 1
    assert changed == expected_changes
    assert all(name in current_names for name in old.namelist() if name.startswith('app/src/'))

record = dict(version=version, versionCode=8, timeAsiaTaipei=datetime.now(timezone(timedelta(hours=8))).isoformat(),
              scope='distance-formatting-only', apkSha256=sha(apk), tests=tests, testTotal=88,
              lint=dict(errors=0, warnings=1, warning='OldTargetApi'), staticApkChecks=checks,
              sourceChanges=sorted(expected_changes), unchangedAppSourceFiles=unchanged,
              nativeHostContractsChanged=False, deviceInstalled=False, deviceTested=False,
              newNavigationStarted=False, androidAutoTested=False,
              remainingFeatures=dict(voiceAndSpeed='not-implemented', technologyVoice='not-implemented',
                                     intervalTimerAndRouteColor='not-implemented', markerDetails='not-implemented'),
              todoist=dict(parent='6hx2x9Q3VcrCc6Rr', distance='6hx54W7FwJrjp9pJ', manual='6hx2xFQRvW3cHpxr'))
report = root / 'docs/verification/prototype-0.6.2.json'
report.write_text(json.dumps(record, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
delivery = root / 'dist' / version
out = delivery / 'verification'
out.mkdir(parents=True, exist_ok=True)
for path in [evidence / 'build-v0.6.2.log', evidence / 'distance-test.log', evidence / 'distance-test-retry.log',
             evidence / 'manifest-v0.6.2.txt', evidence / 'signature-v0.6.2.txt', evidence / 'resources-v0.6.2.txt',
             evidence / 'semantic-investigation.txt', evidence / 'speed-setter-26.45.txt', lint,
             root / 'app/build/reports/lint-results-debug.txt', report, report.with_suffix('.md'),
             root / 'docs/route-enhancements-investigation.md', *[evidence / n for n in checks], *test_files]:
    shutil.copyfile(path, out / path.name)
target = delivery / f'CleverMap-{version}-debug.apk'
shutil.copyfile(apk, target)
files = [root / n for n in ['.gitignore', 'AGENTS.md', 'README.md', 'settings.gradle', 'build.gradle',
                          'gradle.properties', 'gradlew', 'gradlew.bat', 'build.ps1', 'app/build.gradle']]
for folder in ['app/src', 'gradle', 'tools', 'docs', 'data']:
    files.extend(p for p in (root / folder).rglob('*') if p.is_file() and '__pycache__' not in p.parts)
files = sorted(set(files))
archive = delivery / f'CleverMap-{version}-source.zip'
with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as z:
    for path in files:
        z.write(path, path.relative_to(root).as_posix())
with zipfile.ZipFile(archive) as z:
    assert len(z.namelist()) == len(files)
    for path in files:
        assert z.read(path.relative_to(root).as_posix()) == path.read_bytes()
(delivery / 'SHA256SUMS.txt').write_text('\n'.join(f'{sha(p)}  {p.name}' for p in [target, archive]) + '\n', encoding='utf-8')
tracking = root / 'work/tracking-route-enhancements.json'
state = json.loads(read(tracking))
state.update(stage='distance-delivered-other-features-incomplete', distanceDelivery=record,
             sourceFilesVerified=len(files), sourceSha256=sha(archive), pendingExternalWrites=[],
             next='Continue original contracts/alerts/intervals/details children; full-scope verification stays incomplete.')
tracking.write_text(json.dumps(state, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
print(json.dumps(dict(apk=str(target), apkSha256=sha(target), sourceFiles=len(files), sourceSha256=sha(archive))))

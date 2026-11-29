"""Verify and package the locally tested camera geometry status build."""
from pathlib import Path
import gzip
import hashlib
import json
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
WORK = ROOT / 'work/height-camera-context-20261119'
OLD = ROOT / 'dist/0.12.0-prototype'
DIST = ROOT / 'dist/0.12.1-prototype'
BUILD = ROOT / 'app/build'
MODEL = 'app/src/main/assets/road-height-model.dat'


def sha(data):
    return hashlib.sha256(data).hexdigest()


def main():
    assert not DIST.exists(), 'Preserve the completed delivery'
    apk = BUILD / 'outputs/apk/debug/app-debug.apk'
    old_apk = OLD / 'CleverMap-0.12.0-prototype-debug.apk'
    assert sha(old_apk.read_bytes()) == 'd7396f3f0cc4af23b8aef3c1968354f8e3cad2529f56d10e4cf84cd8471c74c5'
    with zipfile.ZipFile(OLD / 'CleverMap-0.12.0-prototype-source.zip') as old:
        names = set(old.namelist())
        old_code = {n: old.read(n) for n in names if n.startswith('app/src/main/') and not n.endswith('/')}
    current = {p.relative_to(ROOT).as_posix(): p.read_bytes() for p in (ROOT / 'app/src/main').rglob('*') if p.is_file()}
    assert set(current) == set(old_code)
    changes = sorted(n for n in current if current[n] != old_code[n])
    expected = {f'app/src/main/java/tw/orstudio/clevermap/{n}.java' for n in ['CameraRepository', 'RoadHeightModel', 'RoadHeightSession', 'RouteEngine', 'Settings']}
    expected |= {MODEL, 'app/src/main/res/values/strings.xml', 'app/src/main/res/values-b+zh+Hant/strings.xml'}
    assert set(changes) == expected

    subprocess.run([sys.executable, str(ROOT / 'tools/prepare_height_camera_context.py'), str(WORK / 'road-height-replay.dat')], check=True)
    with zipfile.ZipFile(apk) as z:
        packed = z.read('assets/road-height-model.dat')
    assert packed == current[MODEL] == (WORK / 'road-height-replay.dat').read_bytes()
    orig = json.loads(gzip.decompress(old_code[MODEL]))
    model = json.loads(gzip.decompress(packed))
    for h in model['bindings']:
        for field in ['sourceType', 'sourceBearing', 'sourceLevel', 'approachSha256']:
            del h[field]
    assert orig == model
    assert len(model['bindings']) == 5 and all(not b['physicalVerified'] for b in model['bindings'])
    assert not any(model[k] for k in ['actualDatumVerified', 'qualityVerified', 'coverageComplete', 'publicationCoherent'])
    assert all(a['heightError'] is None for a in model['areas'])
    xml = list((BUILD / 'test-results/testDebugUnitTest').glob('TEST-*.xml'))
    suites = [ET.parse(p).getroot() for p in xml]
    counts = {k: sum(int(s.get(k, '0')) for s in suites) for k in ['tests', 'failures', 'errors', 'skipped']}
    assert counts['tests'] >= 447 and not any(counts[k] for k in ['failures', 'errors', 'skipped'])
    lint = BUILD / 'reports/lint-results-debug.xml'
    issues = [(i.get('id'), i.get('severity')) for i in ET.parse(lint).getroot().findall('issue')]
    assert issues == [('OldTargetApi', 'Warning')]
    signature = (WORK / 'signature86.txt').read_text(encoding='utf-8-sig')
    assert 'v2): true' in signature and '3169f0b6b649be2cf78bf6c65e1b41cf243a7e3bafb24cf307694ad1358bc525' in signature
    assert 'versionCode' in (WORK / 'manifest86.txt').read_text(encoding='utf-8-sig')
    assert 'BUILD SUCCESSFUL' in (WORK / 'build-final.log').read_text(encoding='utf-8-sig')
    checks = {}
    for file in ['apk86-checks.txt', 'compatibility86-checks.txt', 'height-runtime86-checks.txt']:
        line = (WORK / file).read_text(encoding='utf-8-sig').splitlines()[-1]
        assert line.startswith('PASS ') and 'assertions' in line
        checks[file] = line

    DIST.mkdir()
    prefix = 'CleverMap-0.12.1-prototype'
    shutil.copyfile(apk, DIST / f'{prefix}-debug.apk')
    report = ROOT / 'docs/verification/prototype-0.12.1.md'
    shutil.copyfile(report, DIST / 'verification-report.md')
    names.update(current)
    names.update(['app/build.gradle', 'app/src/test/java/tw/orstudio/clevermap/RoadHeightModelTest.java',
                  'tools/prepare_height_camera_context.py', 'tools/package_v0121.py',
                  'work/height-runtime-20261118/export/road-height-model.json.gz',
                  'docs/verification/prototype-0.12.1.md', 'docs/research/height-log-provenance-a102-20261119.md'])
    source_zip = DIST / f'{prefix}-source.zip'
    with zipfile.ZipFile(source_zip, 'w', zipfile.ZIP_DEFLATED) as archive:
        for name in sorted(names):
            path = ROOT / name
            if path.is_file():
                archive.write(path, name)
    with zipfile.ZipFile(source_zip) as archive:
        assert all(archive.read(n) == data for n, data in current.items())
        assert archive.read('app/build.gradle') == (ROOT / 'app/build.gradle').read_bytes()
        assert MODEL in archive.namelist() and 'tools/prepare_height_camera_context.py' in archive.namelist()
    result = dict(version='0.12.1-prototype', versionCode=86, jvm=counts, lintWarnings=[i[0] for i in issues], apkChecks=checks,
                  modelReplayExact=True, originalGeometryUnchanged=True, geometricCameraHints=5, verifiedPhysicalBindings=0,
                  heightExclusionEnabled=False, phoneInstallation=False, phoneNavigationTested=False,
                  changedMainFiles=changes, unchangedMainFiles=len(current)-len(changes), v2Signature=True,
                  apkSha256=sha(apk.read_bytes()), sourceSha256=sha(source_zip.read_bytes()))
    (DIST / 'verification-report.json').write_text(json.dumps(result, indent=2), encoding='utf-8')
    for name in ['build-final.log', 'manifest86.txt', 'signature86.txt', *checks]:
        shutil.copyfile(WORK / name, DIST / name)
    shutil.copyfile(lint, DIST / 'lint.xml')
    shutil.copyfile(BUILD / 'test-results/testDebugUnitTest/TEST-tw.orstudio.clevermap.RoadHeightModelTest.xml', DIST / 'height-model-tests.xml')
    manifest = {p.name: sha(p.read_bytes()) for p in sorted(DIST.iterdir()) if p.is_file()}
    (DIST / 'SHA256SUMS.json').write_text(json.dumps(manifest, indent=2), encoding='utf-8')
    assert all(sha((DIST / n).read_bytes()) == h for n, h in manifest.items())
    (WORK / 'local-audit.json').write_text(json.dumps(result, indent=2), encoding='utf-8')
    print(json.dumps({**result, 'deliveryFilesVerified': len(manifest)}))


if __name__ == '__main__':
    main()

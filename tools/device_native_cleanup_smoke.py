"""Authorized public preview lifecycle check; keeps a live, module-only log before rotation."""
from pathlib import Path
import subprocess,sys,threading,json,re,hashlib

adb,serial=sys.argv[1:3]
root=Path(__file__).resolve().parents[1]
out=root/'work/device-v0.5/cleanup';out.mkdir(parents=True,exist_ok=True)
lines=[]
process=subprocess.Popen([adb,'-s',serial,'logcat','-v','brief','-s','LSPosedFramework:I','*:S'],
                         stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,text=True,encoding='utf-8',errors='replace')
def capture():
    for line in process.stdout:
        if '[tw.orstudio.clevermap,' in line:lines.append(line.rstrip())
reader=threading.Thread(target=capture);reader.start()
try:
    source=(root/'tools/device_native_type_preview.py').read_text(encoding='utf-8')
    source=source.replace("'work/device-v0.5'","'work/device-v0.5/cleanup'")
    sys.argv=[sys.argv[0],adb,serial,'speed','--unpinned','--restart']
    exec(compile(source,'device_native_cleanup_public_preview','exec'))
    # The preview driver stores its case under `record`; restore the helper callback.
    def record(name,**data):print(json.dumps(dict(check=name,**data),ensure_ascii=False),flush=True)
    # The existing public preview harness leaves Start available. Return through host navigation.
    time.sleep(2)
    tap(home());assert_page(snap())
    time.sleep(1)
    pid=run('shell','pidof',pkg).decode().strip().split()[0]
    assert 'NavigationService' not in run('shell','dumpsys','activity','services',pkg).decode(errors='replace')
finally:
    process.terminate();reader.join(timeout=5)
    (root/'work/device-v0.5/cleanup/captured-module.log').write_text('\n'.join(lines)+'\n',encoding='utf-8')
scoped=[line for line in lines if re.search(r'\(\s*'+re.escape(pid)+r'\)',line)]
(root/'work/device-v0.5/module-final.log').write_text('\n'.join(scoped)+'\n',encoding='utf-8')
assert any('Native point-label handle created' in line for line in scoped)
assert any('Native point-label handle released' in line for line in scoped)
proof=dict(result='passed',pid=pid,created=True,releasedOnReturn=True,navigationStarted=False,
           androidAutoTested=False,apkSha256=hashlib.sha256((root/'app/build/outputs/apk/debug/app-debug.apk').read_bytes()).hexdigest())
(out/'lifecycle.json').write_text(json.dumps(proof,indent=2)+'\n',encoding='utf-8')
print(json.dumps(proof),flush=True)

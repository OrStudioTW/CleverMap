"""Capture module-only startup evidence for an explicitly authorized connected device.
Usage: python tools/measure_device_startup.py ADB SERIAL NAME [--restart]
"""
import subprocess,sys,time,re,json
from pathlib import Path
adb,serial,name=sys.argv[1:4]
out=Path(__file__).resolve().parents[1]/'work/device-v0.6-debug'
def run(*args):return subprocess.run([adb,'-s',serial,*args],check=True,capture_output=True,timeout=15).stdout.decode(errors='replace')
pkg='com.google.android.apps.maps'
if '--restart' in sys.argv:
    assert 'NavigationService' not in run('shell','dumpsys','activity','services',pkg)
    run('shell','am','force-stop',pkg)
    run('shell','am','start','-n',pkg+'/com.google.android.maps.MapsActivity')
pid=run('shell','pidof',pkg).strip().split()[0]
lines=[];deadline=time.monotonic()+100
while time.monotonic()<deadline:
    raw=run('logcat','-d','-v','brief','-s','LSPosedFramework:I','*:S')
    for line in raw.splitlines():
        if re.search(r'\(\s*'+pid+r'\)',line) and '[tw.orstudio.clevermap,' in line and line not in lines:
            lines.append(line);print(line,flush=True)
    (out/(name+'.log')).write_text('\n'.join(lines)+'\n',encoding='utf-8')
    if any('Capabilities:' in x for x in lines):
        (out/(name+'.json')).write_text(json.dumps({'pid':pid,'lines':lines,'navigationStarted':False},indent=2),encoding='utf-8')
        break
    time.sleep(1)
else:raise AssertionError('Startup did not reach capability registration within 100s; evidence retained')

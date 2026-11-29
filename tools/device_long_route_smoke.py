"""Authorized fixed public route preview only; never starts navigation or opens user places.
Usage: python tools/device_long_route_smoke.py ADB SERIAL baseline|final
"""
from pathlib import Path
from urllib.parse import urlencode
import hashlib, json, re, shlex, subprocess, sys, time
import xml.etree.ElementTree as ET

adb,serial,phase=sys.argv[1:4]
assert phase in ('baseline','final')
root=Path(__file__).resolve().parents[1]
out=root/'work/device-v0.4'/phase
out.mkdir(parents=True,exist_ok=True)
pkg='com.google.android.apps.maps'
def run(*args,timeout=30):
    return subprocess.run([adb,'-s',serial,*args],check=True,capture_output=True,timeout=timeout).stdout
def services():return run('shell','dumpsys','activity','services',pkg).decode(errors='replace')
assert 'NavigationService' not in services(), 'Refusing to replace active navigation'
route=dict(api=1,origin='23.016,120.196',destination='24.1802,120.6499',
           waypoints='23.019335,120.19698',travelmode='driving')
url='https://www.google.com/maps/dir/?'+urlencode(route)
run('shell',shlex.join(['am','start','-a','android.intent.action.VIEW','-d',url,'-p',pkg]))
time.sleep(12)
pid=run('shell','pidof',pkg).decode().strip().split()[0]
assert 'NavigationService' not in services()
run('shell','dumpsys','gfxinfo',pkg,'reset')
top=run('shell','top','-b','-d','2','-n','5','-p',pid,timeout=20).decode(errors='replace')
(out/'idle-top.txt').write_text(top,encoding='utf-8')
gfx=run('shell','dumpsys','gfxinfo',pkg,'framestats').decode(errors='replace')
(out/'idle-gfxinfo.txt').write_text(gfx,encoding='utf-8')
(out/'preview.png').write_bytes(run('exec-out','screencap','-p'))
version=run('shell','dumpsys','package','tw.orstudio.clevermap').decode(errors='replace')
proof=dict(phase=phase,route=route,navigationStarted=False,androidAutoTested=False,pid=pid,
           installedVersion=re.search(r'versionName=(\S+)',version).group(1),
           frames=re.findall(r'Total frames rendered: (\d+)',gfx),
           janky=re.findall(r'Janky frames: ([^\n]+)',gfx),visualInspectionPending=True)
try:
    start=time.monotonic()
    run('shell','uiautomator','dump','/sdcard/clevermap-ui.xml',timeout=25)
    tree=run('shell','cat','/sdcard/clevermap-ui.xml')
    proof['hierarchyDumpSeconds']=round(time.monotonic()-start,3)
    (out/'preview-ui.xml').write_bytes(tree)
    xml=ET.fromstring(tree)
    proof['previewStartAvailable']=any(n.get('text') in ('開始','預覽') or n.get('content-desc') in ('開始','預覽') for n in xml.iter('node'))
    proof['routeSummaries']=[n.get('text') for n in xml.iter('node') if re.search(r'\d.*(?:公里|小時|分鐘)',n.get('text',''))]
except subprocess.TimeoutExpired:
    proof['hierarchyTimedOut']=True
assert 'NavigationService' not in services()
(out/'preview.json').write_text(json.dumps(proof,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(proof,ensure_ascii=False),flush=True)

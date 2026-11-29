"""Authorized preview pan, then return to native settings. No navigation Start."""
from pathlib import Path
import sys
source=Path(__file__).with_name('device_enforcement_smoke.py').read_text(encoding='utf-8').split("\nif '--spotcheck' in sys.argv:")[0]
source=source.replace("root / 'work/device-v0.3'", "root / 'work/device-v0.4'")
exec(compile(source,'device_v04_helpers','exec'))
assert 'NavigationService' not in run('shell','dumpsys','activity','services',pkg).decode(errors='replace')
tree=snap()
surface=tree.find('.//node[@class="android.view.SurfaceView"]')
assert surface is not None
x1,y1,x2,y2=map(int,re.findall(r'\d+',surface.get('bounds')))
x=x1+3*(x2-x1)//4;y=y1+(y2-y1)//2
before=out/'final/preview.png'
start=time.monotonic()
run('shell','input','swipe',str(x),str(y),str(x+(x2-x1)//10),str(y),'400')
time.sleep(1)
(out/'final/panned.png').write_bytes(run('exec-out','screencap','-p'))
tree=snap()
assert any(n.get('content-desc')=='開始' or n.get('text')=='開始' for n in tree.iter('node'))
proof={'result':'interaction-completed-visual-inspection-pending','panAndDumpSeconds':round(time.monotonic()-start,3),
       'navigationStarted':False,'androidAutoTested':False}
(out/'final/interaction.json').write_text(json.dumps(proof,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
tap(home())
assert_page(snap())
(out/'settings-native.png').write_bytes(run('exec-out','screencap','-p'))
print(json.dumps(proof),flush=True)

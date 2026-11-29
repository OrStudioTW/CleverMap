"""Public, fixed-coordinate preview only. Never taps Start or opens saved places.
Reuses the settings harness helpers without executing its test driver.
Usage: python tools/device_preview_types.py ADB SERIAL CASE [--disabled]
"""
from pathlib import Path
import shlex
from urllib.parse import urlencode

helpers=Path(__file__).with_name('device_enforcement_smoke.py').read_text(encoding='utf-8').split("\nif '--spotcheck' in sys.argv:")[0]
exec(compile(helpers,'device_enforcement_helpers','exec'))

def record(name, **data):
    checks.append({'check':name,**data})
    print(json.dumps(checks[-1],ensure_ascii=False),flush=True)

if sys.argv[3]=='restore':
    tap(home())
    expected={title:True for title in titles}
    set_states(expected)
    current=states()
    assert current==expected
    proof={'result':'passed','states':current,'navigationStarted':False,
           'apkSha256':hashlib.sha256((root/'app/build/outputs/apk/debug/app-debug.apk').read_bytes()).hexdigest()}
    (out/'preview-controls-restored.json').write_text(json.dumps(proof,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    widget('區間測速')
    (out/'types-native-restored.png').write_bytes(run('exec-out','screencap','-p'))
    print(json.dumps(proof,ensure_ascii=False))
    sys.exit(0)

cases={
 'technology': {'origin':'22.6834,120.3049','destination':'22.6832,120.3104',
     'officialPoint':{'latitude':22.683281,'longitude':120.307615,'address':'高雄市左營區大中二路/華夏路','source':176561},'setting':'科技執法'},
 'section': {'origin':'22.6702,120.343016','destination':'22.6690,120.343016',
     'officialPoint':{'latitude':22.669723,'longitude':120.343016,'address':'高雄市鳥松區松藝路段(北往南往圓山路方向)','source':176559},'setting':'區間測速'}
}
name=sys.argv[3]
case=cases[name]
disabled='--disabled' in sys.argv
tap(home())
node=widget(case['setting'])
if (node.get('checked')=='true')==disabled:tap(node)
node=widget(case['setting'])
assert (node.get('checked')=='true') != disabled
home()
point=case['officialPoint']
url='https://www.google.com/maps/dir/?'+urlencode(dict(api=1,origin=case['origin'],destination=case['destination'],
    waypoints=f"{point['latitude']},{point['longitude']}",travelmode='driving'))
run('shell',shlex.join(['am','start','-a','android.intent.action.VIEW','-d',url,'-p',pkg]))
deadline=time.monotonic()+40
while time.monotonic()<deadline:
    tree=snap()
    if any(n.get('text') in ['開始','預覽'] or n.get('content-desc') in ['開始','預覽'] for n in tree.iter('node')):break
else:raise AssertionError('Expected route preview with Start still available')
assert 'NavigationService' not in run('shell','dumpsys','activity','services',pkg).decode(errors='replace')
state='disabled' if disabled else 'enabled'
image=out/f'preview-{name}-{state}.png'
image.write_bytes(run('exec-out','screencap','-p'))
record={'case':name,'settingEnabled':not disabled,'route':case,'screenshot':image.name,
        'viaOfficialPoint':True,
        'navigationStarted':False,'androidAutoTested':False,'visualInspectionPending':True,
        'apkSha256':hashlib.sha256((root/'app/build/outputs/apk/debug/app-debug.apk').read_bytes()).hexdigest()}
(out/f'preview-{name}-{state}.json').write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps(record,ensure_ascii=False))

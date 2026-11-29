"""Authorized 0.5 native-label preview comparison. Keeps all historical evidence untouched."""
from pathlib import Path
import sys
mode=sys.argv[3]
if mode in ('baseline','final'):
    code=Path(__file__).with_name('device_long_route_smoke.py').read_text(encoding='utf-8')
    code=code.replace("'work/device-v0.4'","'work/device-v0.5'")
    exec(compile(code,'device_native_place_preview','exec'))
elif mode=='pan':
    code=Path(__file__).with_name('device_long_route_interactions.py').read_text(encoding='utf-8')
    code=code.replace("'work/device-v0.4'","'work/device-v0.5'")
    exec(compile(code,'device_native_place_pan','exec'))
elif mode=='settings':
    code=Path(__file__).with_name('device_enforcement_smoke.py').read_text(encoding='utf-8')
    code=code.replace("'work/device-v0.3'","'work/device-v0.5'")
    sys.argv.append('--spotcheck')
    exec(compile(code,'device_native_place_settings','exec'))
elif mode=='zoom':
    code=Path(__file__).with_name('device_enforcement_smoke.py').read_text(encoding='utf-8').split("\nif '--spotcheck' in sys.argv:")[0]
    code=code.replace("'work/device-v0.3'","'work/device-v0.5'")
    exec(compile(code,'device_native_place_zoom_helpers','exec'))
    assert 'NavigationService' not in run('shell','dumpsys','activity','services',pkg).decode(errors='replace')
    # Observed public-route map point on the 2412x1084 landscape screenshot; safely right of the controls.
    for i in range(6):
        run('shell','input','tap','1340','680');run('shell','input','tap','1340','680')
        time.sleep(.5)
    (out/'final/zoomed.png').write_bytes(run('exec-out','screencap','-p'))
    tree=snap()
    (out/'final/zoomed-ui.xml').write_bytes(ET.tostring(tree,encoding='utf-8'))
    assert any(n.get('content-desc')=='開始' or n.get('text')=='開始' for n in tree.iter('node'))
    print('Public route zoom completed; Start remains available',flush=True)
else:
    raise SystemExit('Unknown bounded test mode')

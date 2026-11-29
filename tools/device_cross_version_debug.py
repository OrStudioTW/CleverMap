"""Authorized Pixel diagnostics. Public preview/settings only; never taps navigation Start.
Usage: python tools/device_cross_version_debug.py ADB SERIAL snapshot|speed|zoom|settings|warm
"""
from pathlib import Path
import sys,shlex
from urllib.parse import urlencode
helpers=Path(__file__).with_name('device_enforcement_smoke.py').read_text(encoding='utf-8').split("\nif '--spotcheck' in sys.argv:")[0]
helpers=helpers.replace("'work/device-v0.3'","'work/device-v0.6-debug'")
exec(compile(helpers,'authorized-settings-helpers','exec'))
run('shell','input','keyevent','224')
run('shell','wm','dismiss-keyguard')

def save(name):
    tree=snap()
    (out/(name+'.xml')).write_bytes(ET.tostring(tree,encoding='utf-8'))
    (out/(name+'.png')).write_bytes(run('exec-out','screencap','-p'))
    pid=run('shell','pidof',pkg).decode().strip().split()[0]
    logs=run('logcat','-d','-v','brief','-s','LSPosedFramework:I','*:S').decode(errors='replace')
    logs='\n'.join(x for x in logs.splitlines() if re.search(r'\(\s*'+pid+r'\)',x) and '[tw.orstudio.clevermap,' in x)
    (out/(name+'-module.log')).write_text(logs+'\n',encoding='utf-8')
    assert 'NavigationService' not in run('shell','dumpsys','activity','services',pkg).decode(errors='replace')
    print(json.dumps({'snapshot':name,'moduleLog':logs,'navigationStarted':False},ensure_ascii=False),flush=True)
    return tree

command=sys.argv[3]
name=sys.argv[4] if len(sys.argv)>4 else command
if command=='warm':
    restart();tap(home());save(name)
elif command=='persistence':
    tap(home());original=states()
    expected=dict(original)
    expected['在地圖顯示執法位置']=not original['在地圖顯示執法位置']
    expected['科技執法']=not original['科技執法']
    try:
        set_states(expected);assert states()==expected
        restart();tap(home());assert states()==expected
        (out/(name+'-persisted.json')).write_text(json.dumps({'original':original,'persisted':expected,'navigationStarted':False},ensure_ascii=False,indent=2),encoding='utf-8')
    finally:
        set_states(original);assert states()==original
        top();save(name+'-restored')
elif command=='settings':
    tap(home());current=states()
    (out/(name+'-states.json')).write_text(json.dumps(current,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps(current,ensure_ascii=False));top();save(name)
elif command in ('speed','technology'):
    entry=home()
    if command=='technology':
        tap(entry);node=widget('科技執法');enabled='--disabled' not in sys.argv
        if (node.get('checked')=='true')!=enabled:tap(node)
        assert (widget('科技執法').get('checked')=='true')==enabled
        home()
    parameters=dict(api=1,origin='23.0188,120.1925',destination='23.0200,120.2000',travelmode='driving')
    if command=='technology':parameters.update(origin='22.6675,120.30340',destination='22.6725,120.30340')
    if '--pinned' in sys.argv:parameters['waypoints']='23.019335,120.19698'
    url='https://www.google.com/maps/dir/?'+urlencode(parameters)
    run('shell',shlex.join(['am','start','-a','android.intent.action.VIEW','-d',url,'-p',pkg]))
    deadline=time.monotonic()+40
    while time.monotonic()<deadline:
        tree=snap()
        if any(n.get('text') in ['開始','預覽'] for n in tree.iter('node')):break
    else:
        save(name+'-unavailable')
        raise AssertionError('Public preview unavailable')
    time.sleep(2);save(name)
elif command=='zoom':
    tree=snap();surface=tree.find('.//node[@class="android.view.SurfaceView"]')
    assert surface is not None
    x,y=center(surface)
    for _ in range(4):
        run('shell',f'input tap {x} {y}; input tap {x} {y}')
        time.sleep(.5)
    save(name)
else:save(name)

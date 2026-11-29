"""Live settings test: requires task authorization; never presses navigation Start.
Usage: python tools/device_enforcement_smoke.py ADB_PATH SERIAL
"""
import hashlib, json, re, subprocess, sys, time
from pathlib import Path
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone

adb, serial = sys.argv[1:3]
root = Path(__file__).resolve().parents[1]
out = root / 'work/device-v0.3'
out.mkdir(parents=True, exist_ok=True)
pkg = 'com.google.android.apps.maps'
titles = ['啟用執法資訊', '在地圖顯示執法位置', '在路線明細顯示', '依公告方向初篩', '測速照相', '科技執法', '區間測速', '自動更新執法資料']
checks = []

def run(*args):
    return subprocess.run([adb, '-s', serial, *args], check=True, capture_output=True).stdout

def snap():
    run('shell', 'uiautomator', 'dump', '/sdcard/clevermap-ui.xml')
    return ET.fromstring(run('shell', 'cat', '/sdcard/clevermap-ui.xml'))

def center(node):
    x1,y1,x2,y2 = map(int,re.findall(r'\d+',node.get('bounds')))
    return ((x1+x2)//2,(y1+y2)//2)

def tap(node):
    x,y=center(node); run('shell','input','tap',str(x),str(y))

def record(name, **data):
    checks.append({'check':name,**data})
    progress_name='spotcheck-progress.json' if '--spotcheck' in sys.argv else 'progress.json'
    (out/progress_name).write_text(json.dumps(checks,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps(checks[-1],ensure_ascii=False),flush=True)

def assert_page(tree):
    assert tree.find(f'.//node[@resource-id="{pkg}:id/title"][@text="測速照相"]') is not None, 'Not on module settings page'

def scroll(direction):
    tree=snap(); assert_page(tree)
    view=tree.find('.//node[@scrollable="true"]')
    assert view is not None, 'Missing native settings scroll view'
    x1,y1,x2,y2=map(int,re.findall(r'\d+',view.get('bounds')))
    x=(x1+x2)//2; top=y1+(y2-y1)//5; bottom=y2-(y2-y1)//5
    a,b=(bottom,top) if direction=='down' else (top,bottom)
    run('shell','input','swipe',str(x),str(a),str(x),str(b),'350')

def top():
    for _ in range(4):
        tree=snap(); assert_page(tree)
        if tree.find('.//node[@text="啟用執法資訊"]') is not None:return
        scroll('up')
    raise AssertionError('Cannot return to settings top')

def find_title(title):
    for _ in range(5):
        tree=snap(); assert_page(tree)
        node=tree.find(f'.//node[@resource-id="android:id/title"][@text="{title}"]')
        if node is not None:return tree,node
        scroll('down')
    raise AssertionError('Missing native setting: '+title)

def widget(title):
    for _ in range(4):
        tree,_=find_title(title)
        controls=visible_controls(tree)
        if title in controls:return controls[title]
        # A row title may be visible while its switch is clipped below the viewport.
        view=tree.find('.//node[@scrollable="true"]')
        x1,y1,x2,y2=map(int,re.findall(r'\d+',view.get('bounds')))
        x=(x1+x2)//2
        run('shell','input','swipe',str(x),str(y1+3*(y2-y1)//4),str(x),str(y1+(y2-y1)//2),'250')
    raise AssertionError('Missing native switch: '+title)

def visible_controls(tree):
    controls={}
    for row in tree.iter('node'):
        labels=row.findall('.//node[@resource-id="android:id/title"]')
        switches=row.findall(f'.//node[@resource-id="{pkg}:id/switchWidget"]')
        if len(labels)==1 and len(switches)==1 and labels[0].get('text') in titles:
            controls[labels[0].get('text')]=switches[0]
    return controls

def states():
    top(); result={}
    for _ in range(8):
        tree=snap();assert_page(tree)
        result.update({key:node.get('checked')=='true' for key,node in visible_controls(tree).items()})
        if len(result)==len(titles):return result
        scroll('down')
    raise AssertionError('Incomplete controls: '+str(result))

def set_states(values):
    top();done=set()
    for _ in range(8):
        tree=snap();assert_page(tree)
        for title,node in visible_controls(tree).items():
            if title in done:continue
            if (node.get('checked')=='true') != values[title]:tap(node)
            done.add(title)
        if len(done)==len(titles):return
        scroll('down')
    raise AssertionError('Could not set all controls')

def home():
    for _ in range(7):
        tree=snap()
        bar=tree.find(f'.//node[@resource-id="{pkg}:id/bottom_nav"]')
        if bar is not None:
            labels=[n.get('text') for n in bar.iter('node') if n.get('class')=='android.widget.TextView' and n.get('text')]
            if labels==['探索','個人中心','貢獻','測速照相']:
                record('bottom-entry-order',labels=labels)
                return bar.find('.//node[@text="測速照相"]')
        assert tree.find(f'.//node[@package="{pkg}"]') is not None, 'Refusing to operate another app'
        run('shell','input','keyevent','4')
    raise AssertionError('Cannot return to Maps home')

def restart():
    run('shell','am','force-stop',pkg)
    run('shell','am','start','-a','android.intent.action.MAIN','-c','android.intent.category.LAUNCHER','-n',f'{pkg}/com.google.android.maps.MapsActivity')
    snap()
    pid=run('shell','pidof',pkg).decode().strip().split()[0]
    raw=run('logcat','-d','-v','brief','-s','LSPosedFramework:I','*:S').decode(errors='replace')
    logs=[line for line in raw.splitlines() if re.search(r'\(\s*'+re.escape(pid)+r'\)',line) and '[tw.orstudio.clevermap,' in line]
    (out/'initialization-log.json').write_text(json.dumps(logs,ensure_ascii=False),encoding='utf-8')

def data_status():
    tree,_=find_title('公告資料與各來源更新狀態')
    texts=[n.get('text','') for n in tree.iter('node')]
    summaries=[t for t in texts if '區間端點／參考點' in t]
    assert summaries, 'Missing data status'
    return summaries[0]

def await_update():
    deadline=time.monotonic()+240
    while time.monotonic()<deadline:
        value=data_status()
        if '正在檢查' not in value:
            assert '已載入 17／17' in value, value
            assert '測速 1811 筆' in value and '科技執法 570 筆' in value and '區間端點／參考點 120 筆' in value, value
            assert '內建快照' not in value and '以下來源更新失敗' not in value, value
            return value
        time.sleep(1)
    raise AssertionError('Update did not finish')

if '--spotcheck' in sys.argv:
    tap(home())
    current=states()
    assert all(current.values()), current
    status=await_update()
    record('final-map-build-settings-spotcheck',states=current,status=status)
    apk=root/'app/build/outputs/apk/debug/app-debug.apk'
    sha=hashlib.sha256(apk.read_bytes()).hexdigest()
    installed=run('shell','pm','path','tw.orstudio.clevermap').decode().strip().removeprefix('package:')
    assert hashlib.sha256(run('exec-out','cat',installed)).hexdigest()==sha
    (out/'final-settings-spotcheck.json').write_text(json.dumps({'result':'passed','apkSha256':sha,
        'installedApkSha256':sha,'states':current,'dataStatus':status},ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    sys.exit(0)
elif '--resume-evidence' in sys.argv:
    checks=json.loads((out/'progress.json').read_text(encoding='utf-8'))
    required={'automatic-online-update','manual-update-works-with-auto-disabled','downloaded-cache-persists-with-auto-disabled',
              'original-control-values-restored','system-back-and-reopen'}
    assert required.issubset({step['check'] for step in checks})
    restart()
    record('initialization-log-refreshed-after-buffer-rotation')
else:
    if '--resume-controls' in sys.argv:
        checks=json.loads((out/'progress.json').read_text(encoding='utf-8'))
        baseline=next(c['states'] for c in checks if c['check']=='eight-native-controls')
        automatic=next(c['status'] for c in checks if c['check']=='automatic-online-update')
        assert hashlib.sha256((root/'app/build/outputs/apk/debug/app-debug.apk').read_bytes()).hexdigest()=='5da343cca880ca3ce2fe715a94fa5f49a2049f2143768709330db13b562dcb18'
        tap(home());set_states(baseline)
    else:
        tap(home())
        baseline=states(); record('eight-native-controls',states=baseline)
        automatic=await_update(); record('automatic-online-update',status=automatic)
    for active in ['測速照相','科技執法','區間測速']:
        expected=dict(baseline)
        for key in ['測速照相','科技執法','區間測速']:expected[key]=key==active
        set_states(expected)
        assert states()==expected
        record('independent-type-switch',only=active,states=expected)
    set_states(baseline)
    off={title:False for title in titles}
    try:
        set_states(off)
        assert states()==off
        record('all-controls-disabled')
        restart(); tap(home())
        assert states()==off
        before=data_status(); assert before==automatic, 'Automatic update ran while disabled'
        record('disabled-controls-persist-and-auto-stays-disabled',status=before)
        _,button=find_title('立即更新執法資料'); tap(button)
        updated=await_update(); assert updated!=before, 'Manual update did not change check time'
        record('manual-update-works-with-auto-disabled',status=updated)
        restart(); tap(home())
        assert states()==off
        assert data_status()==updated, 'Downloaded cache did not survive process restart'
        record('downloaded-cache-persists-with-auto-disabled',status=updated)
    finally:
        set_states(baseline)
    assert states()==baseline; record('original-control-values-restored',states=baseline)
    run('shell','input','keyevent','4'); tap(home()); assert states()==baseline
    record('system-back-and-reopen')
    top()
    (out/'settings-native.png').write_bytes(run('exec-out','screencap','-p'))
    find_title('立即更新執法資料')
    (out/'updates-native.png').write_bytes(run('exec-out','screencap','-p'))
apk=root/'app/build/outputs/apk/debug/app-debug.apk'
sha=hashlib.sha256(apk.read_bytes()).hexdigest()
installed=run('shell','pm','path','tw.orstudio.clevermap').decode().strip().removeprefix('package:')
assert hashlib.sha256(run('exec-out','cat',installed)).hexdigest()==sha
logs=json.loads((out/'initialization-log.json').read_text(encoding='utf-8'))
assert any('Native map projection is available' in line for line in logs),logs
assert not any('W/' in line or 'E/' in line for line in logs),logs
result={'result':'passed','timeAsiaTaipei':datetime.now(timezone(timedelta(hours=8))).isoformat(),
        'apkSha256':sha,'installedApkSha256':sha,'mapsVersion':'26.44.06.1006895251','framework':'LSPosed2.2.1(7912)/API102',
        'device':'Nothing Phone(2a)/Android16','checks':checks,'moduleLogs':logs,
        'navigationStarted':False,'androidAutoTested':False,'mapMarkersPositiveCaseVerified':False}
(out/'settings-updates.json').write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
run('shell','rm','/sdcard/clevermap-ui.xml')
print(json.dumps({'result':'passed','checks':len(checks),'apkSha256':sha},ensure_ascii=False),flush=True)

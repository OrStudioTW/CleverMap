"""Verify the 0.9.8 APK, including its actual compiled vector resources."""
from pathlib import Path
from io import BytesIO
import hashlib, json, re, struct, subprocess, zipfile
import xml.etree.ElementTree as ET
from PIL import Image, ImageDraw, ImageFont, ImageChops
import resvg_py
from catalog_aegis_icons import parse_tree, vector_svg

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT/'work/vector-icons-app'
APK = ROOT/'app/build/outputs/apk/debug/app-debug.apk'
AAPT = Path('C:/Users/OrStudio/AppData/Local/Android/Sdk/build-tools/36.1.0/aapt2.exe')
NAMES = ['festerblitzer','mobilerblitzer','rotlichtblitzer','sectioncontrol','abstandskontrolle']
LABELS = ['固定式測速照相','經常出沒／移動式','科技執法','區間測速','車距執法']
checks = []
def check(value,label):
    assert value,label
    checks.append(label)

with zipfile.ZipFile(APK) as z:
    check(z.read('META-INF/xposed/scope.list').decode().strip()=='com.google.android.apps.maps','Maps-only module scope')
    check(z.read('META-INF/xposed/java_init.list').decode().strip()=='tw.orstudio.clevermap.ModuleEntry','Modern module entry')
    props=dict(line.split('=',1) for line in z.read('META-INF/xposed/module.prop').decode().splitlines() if '=' in line)
    check(props['minApiVersion']=='102' and props['targetApiVersion']=='102','API102 metadata')
    check('assets/xposed_init' not in z.namelist(),'No legacy module entry')
    for p in (ROOT/'app/src/main/assets').rglob('*'):
        if p.is_file():check(z.read('assets/'+p.relative_to(ROOT/'app/src/main/assets').as_posix())==p.read_bytes(),'Exact packaged asset '+p.name)
    classes=set()
    for name in z.namelist():
        if not re.fullmatch(r'classes\d*\.dex',name):continue
        raw=z.read(name)
        u32=lambda offset:struct.unpack_from('<I',raw,offset)[0]
        ns,so=u32(56),u32(60);nt,to=u32(64),u32(68);nc,co=u32(96),u32(100)
        strings=[]
        for i in range(ns):
            offset=u32(so+4*i)
            while raw[offset]&128:offset+=1
            offset+=1;strings.append(raw[offset:raw.index(0,offset)].decode('utf-8',errors='replace'))
        types=[strings[u32(to+4*i)] for i in range(nt)]
        classes.update(types[u32(co+32*i)] for i in range(nc))
    for cls in ['CarContract','CarMapHost','CarRouteContract','ModuleEntry','NativePlaceLayer','NativeIntervalLayer','RouteEngine','NativeSpeedBadge','NavigationHudModel','NativeNavigationHud','AegisTransport']:
        check('Ltw/orstudio/clevermap/'+cls+';' in classes,'Compiled '+cls)
    check(not any(c.startswith(('Lde/robv/android/xposed/','Lio/github/libxposed/')) for c in classes),'No bundled legacy/API definitions')
    for name in NAMES:
        check('res/drawable/'+name+'.xml' in z.namelist(),'Packaged vector '+name)
        check(not any(n.rsplit('/',1)[-1]==name+'.png' for n in z.namelist()),'No density PNG override '+name)

manifest=(BASE/'manifest-code69.txt').read_text(encoding='utf-8-sig')
for node in ['activity','activity-alias','service','receiver','provider','uses-permission']:
    check('E: '+node+' ' not in manifest,'No module manifest '+node)
check('android.intent.category.LAUNCHER' not in manifest,'No external module launcher')
check(re.search(r'android:versionCode\(0x0101021b\)=(?:69|\(type 0x10\)0x45)\s',manifest) is not None,'Manifest code69')
check('0.9.8-prototype' in manifest,'Manifest 0.9.8')
signature=(BASE/'signature-code69.txt').read_text(encoding='utf-8-sig')
previous=(BASE/'signature-code68-baseline.txt').read_text(encoding='utf-8-sig')
check('v2): true' in signature,'APK v2 signature verified')
certificate=lambda t: re.search(r'Signer #1 certificate SHA-256 digest: (\S+)',t).group(1)
check(certificate(signature)==certificate(previous),'Signing certificate unchanged from code68')
settings=(ROOT/'app/src/main/java/tw/orstudio/clevermap/Settings.java').read_text(encoding='utf-8-sig')
badge=settings.split('Drawable badgeIcon(',1)[1].split('String pageTitle',1)[0]
check('setTint' not in badge and 'getDrawable(id,null).mutate()' in badge,'Badge loader preserves path colors')
bottom=settings.split('Drawable enforcementIcon()',1)[1].split('Drawable badgeIcon',1)[0]
check('setTint(text.getColor(R.color.enforcement_icon,null))' in bottom,'Bottom entry retains day/night tint')

renders=BASE/'compiled-vector-renders';renders.mkdir(exist_ok=True)
sheet=Image.new('RGB',(1200,430),'#f1f3f5');draw=ImageDraw.Draw(sheet)
font=ImageFont.truetype('C:/Windows/Fonts/msjh.ttc',19)
icon_details=[]
for i,(name,label) in enumerate(zip(NAMES,LABELS)):
    dump=subprocess.run([str(AAPT),'dump','xmltree',str(APK),'--file','res/drawable/'+name+'.xml'],check=True,capture_output=True,text=True,encoding='utf-8').stdout
    (BASE/f'{name}-compiled.txt').write_text(dump,encoding='utf-8')
    tree=parse_tree(dump)
    check(tree.tag=='vector',name+' compiled XML is vector')
    paths=list(tree.iter('path'))
    source=ET.parse(ROOT/f'app/src/main/res/drawable/{name}.xml').getroot()
    check([n.get('pathData') for n in paths]==[n.get('{http://schemas.android.com/apk/res/android}pathData') for n in source.iter('path')],name+' compiled paths match editable source')
    svg=vector_svg(tree).decode('utf-8')
    (renders/f'{name}.svg').write_text(svg,encoding='utf-8')
    image=Image.open(BytesIO(resvg_py.svg_to_bytes(svg_string=svg,width=200,height=200))).convert('RGBA')
    image.save(renders/f'{name}.png')
    red=sum(1 for r,g,b,a in image.getdata() if a>80 and r>100 and r>g*1.7 and r>b*1.7)
    if name in ('rotlichtblitzer','abstandskontrolle'):check(red>300,name+' red accent survives actual APK export')
    else:check(red==0,name+' remains white')
    if name=='sectioncontrol':
        check(all(image.getpixel((cx,46))[3]>180 and image.getpixel((cx-2,46))[3]<100 for cx in (42,155)),'Compiled sectioncontrol preserves both lens centers and rings')
        check(sum('camera-detail' in n.get('name','') for n in tree.iter('group'))==2,'Both independent small camera paths packaged')
    draw.text((i*240+12,18),label,fill='#17202a',font=font)
    tile=Image.new('RGBA',(220,240),'#303134');tile.alpha_composite(image,(10,20));sheet.paste(tile.convert('RGB'),(i*240+10,55))
    small=Image.open(BytesIO(resvg_py.svg_to_bytes(svg_string=svg,width=54,height=54))).convert('RGBA')
    tile=Image.new('RGBA',(220,90),'#303134');tile.alpha_composite(small,(83,15));sheet.paste(tile.convert('RGB'),(i*240+10,310))
    icon_details.append({'name':name,'compiledPaths':len(paths),'redPixels200px':red,'widthDp':50,'viewport':200})
draw.text((12,407),'由實際 APK 向量資源重建：上排200px／下排54px；非實機截圖。',fill='#17202a',font=font)
sheet.save(BASE/'compiled-icons-preview.png')
tests=[ET.parse(p).getroot() for p in (ROOT/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')]
total=sum(int(t.get('tests',0)) for t in tests);failed=sum(int(t.get('failures',0))+int(t.get('errors',0)) for t in tests)
check(total>=307 and failed==0,'Existing JVM tests pass')
lint=ET.parse(ROOT/'app/build/reports/lint-results-debug.xml').getroot()
errors=[i for i in lint.findall('issue') if i.get('severity') in ('Error','Fatal')]
warnings=[i.get('id') for i in lint.findall('issue') if i.get('severity')=='Warning']
check(not errors,'Lint has no errors')
check(warnings==['OldTargetApi'],'Only existing OldTargetApi lint warning')
check('BUILD SUCCESSFUL' in (BASE/'build-code69-final.log').read_text(encoding='utf-8-sig'),'Final offline build successful')
result={'version':'0.9.8-prototype','code':69,'apkSha256':hashlib.sha256(APK.read_bytes()).hexdigest(),'apkBytes':APK.stat().st_size,'checks':checks,'definedDexClasses':len(classes),'jvmTests':total,'jvmFailures':failed,'lintErrors':len(errors),'lintWarnings':warnings,'icons':icon_details,'signingCertificateUnchanged':True,'deviceTest':False,'renderMethod':'Compiled APK XML reconstructed through SVG/resvg; not Android runtime/device','sourceAudit':'source-audit.json'}
(BASE/'apk-checks-code69.json').write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps({k:len(v) if k=='checks' else v for k,v in result.items() if k not in ('icons',)},ensure_ascii=False,indent=2))

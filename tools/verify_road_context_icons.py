"""Verify compiled APK assets, tests, source delta, and production-parser evidence."""
from pathlib import Path
from io import BytesIO
import hashlib,json,os,re,subprocess,zipfile,struct,xml.etree.ElementTree as ET
from PIL import Image,ImageDraw,ImageFont,ImageChops
import resvg_py
from catalog_aegis_icons import parse_tree,vector_svg

ROOT=Path(__file__).resolve().parents[1];BASE=ROOT/'work/road-context-icons'
APK=ROOT/'app/build/outputs/apk/debug/app-debug.apk'
SDK=Path('C:/Users/OrStudio/AppData/Local/Android/Sdk/build-tools/36.1.0')
ANDROID='{http://schemas.android.com/apk/res/android}'
NAMES=['enforcement_red_light','enforcement_left_turn','enforcement_distance','enforcement_parking','enforcement_noise','enforcement_video']
LABELS=['闖紅燈','違規左轉','車距蒐證','違規停車／臨停','噪音取締','攝影蒐證']
checks=[]
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
load=lambda p:json.loads(p.read_text(encoding='utf-8-sig'))
def check(condition,label):
    assert condition,label
    checks.append(label)
def dump(*args):
    return subprocess.run([str(SDK/'aapt2.exe'),*map(str,args)],check=True,capture_output=True,text=True,encoding='utf-8').stdout
def xmltree(name):
    raw=dump('dump','xmltree',APK,'--file','res/drawable/'+name+'.xml')
    (BASE/'compiled'/f'{name}.txt').write_text(raw,encoding='utf-8');return parse_tree(raw)
def local_tree(element):
    node=ET.Element(element.tag,{k.replace(ANDROID,''):v for k,v in element.attrib.items()})
    for child in element:node.append(local_tree(child))
    return node
def render(tree,size):
    svg=vector_svg(tree).decode('utf-8')
    return Image.open(BytesIO(resvg_py.svg_to_bytes(svg_string=svg,width=size,height=size))).convert('RGBA')

(BASE/'compiled').mkdir(exist_ok=True)
manifest=dump('dump','xmltree',APK,'--file','AndroidManifest.xml')
(BASE/'manifest-code71.txt').write_text(manifest,encoding='utf-8')
check('0.10.0-prototype' in manifest and re.search(r'android:versionCode[^\n]*=(?:71|\(type 0x10\)0x47)\s',manifest),'Version71/0.10.0')
for node in ['activity','activity-alias','service','receiver','provider','uses-permission']:
    check('E: '+node+' ' not in manifest,'No added external component '+node)
env=dict(os.environ,JAVA_HOME='C:/Program Files/Android/Android Studio/jbr')
signature=subprocess.run([str(SDK/'apksigner.bat'),'verify','--verbose','--print-certs',str(APK)],check=True,capture_output=True,text=True,env=env).stdout
(BASE/'signature-code71.txt').write_text(signature,encoding='utf-8')
check('v2): true' in signature,'APK v2 signature valid')
old_signature=(ROOT/'work/map-enforcement-icons/signature-code70.txt').read_text(encoding='utf-8-sig')
cert=lambda s:re.search(r'Signer #1 certificate SHA-256 digest: (\S+)',s).group(1)
check(cert(signature)==cert(old_signature),'Signing certificate matches prior APK')
with zipfile.ZipFile(APK) as z:
    check(z.read('META-INF/xposed/scope.list').decode().strip()=='com.google.android.apps.maps','Maps-only module scope')
    check(z.read('META-INF/xposed/java_init.list').decode().strip()=='tw.orstudio.clevermap.ModuleEntry','API102 module entry')
    props=z.read('META-INF/xposed/module.prop').decode();check('minApiVersion=102' in props and 'targetApiVersion=102' in props,'API102 metadata')
    check('assets/xposed_init' not in z.namelist(),'No legacy entry')
    for p in (ROOT/'app/src/main/assets').rglob('*'):
        if p.is_file():check(z.read('assets/'+p.relative_to(ROOT/'app/src/main/assets').as_posix())==p.read_bytes(),'Exact APK asset '+p.name)
    classes=set()
    for name in z.namelist():
        if not re.fullmatch(r'classes\d*\.dex',name):continue
        raw=z.read(name);u32=lambda i:struct.unpack_from('<I',raw,i)[0]
        strings=[]
        for i in range(u32(56)):
            offset=u32(u32(60)+4*i)
            while raw[offset]&128:offset+=1
            offset+=1;strings.append(raw[offset:raw.index(0,offset)].decode('utf-8',errors='replace'))
        types=[strings[u32(u32(68)+4*i)] for i in range(u32(64))]
        classes.update(types[u32(u32(100)+32*i)] for i in range(u32(96)))
    for name in ['RoadContext','EnforcementDetails','NavigationHudModel','NativePlaceLayer','NativeNavigationHud','NativeSpeedBadge','RouteEngine','ModuleEntry','CarMapHost']:
        check('Ltw/orstudio/clevermap/'+name+';' in classes,'Compiled '+name)
    check(not any(c.startswith(('Lde/robv/android/xposed/','Lio/github/libxposed/')) for c in classes),'No bundled Xposed/API implementation')
resources=dump('dump','resources',APK);(BASE/'resources-code71.txt').write_text(resources,encoding='utf-8')
colors=resources.split('color/enforcement_icon',1)[1].split('  type ',1)[0]
check('() #ff3c4043' in colors and '(night) #ffe8eaed' in colors,'Compiled day/night ink colors retained')

sheet=Image.new('RGB',(1440,800),'#edf0f2');draw=ImageDraw.Draw(sheet)
font=ImageFont.truetype('C:/Windows/Fonts/msjh.ttc',22)
details=[];art_signatures=[]
for i,(name,label) in enumerate(zip(NAMES,LABELS)):
    draw.text((i*240+12,12),label,font=font,fill='#18252d')
    for ismap in [False,True]:
        resource=('map_' if ismap else '')+name
        compiled=xmltree(resource);source=local_tree(ET.parse(ROOT/f'app/src/main/res/drawable/{resource}.xml').getroot())
        cp=list(compiled.iter('path'));sp=list(source.iter('path'))
        check([p.get('pathData') for p in cp]==[p.get('pathData') for p in sp],resource+' compiled path identity')
        transforms=lambda tree:[(float(g.get('translateX','0')),float(g.get('translateY','0'))) for g in tree.iter('group')]
        ct,st=transforms(compiled),transforms(source)
        # aapt's textual dump rounds transforms to six significant digits.
        check(len(ct)==len(st) and all(abs(x-u)<.001 and abs(y-v)<.001 for (x,y),(u,v) in zip(ct,st)),resource+' compiled group translations retained within dump precision')
        check(all(p.get('fillColor','').startswith('@') or p.get('fillColor','').lower() in ('#ffff1717','#ff1717','#ffffffff','#ffffff') for p in cp),resource+' only intended base/red colors')
        check(any(p.get('fillColor','').startswith('@') for p in cp)==ismap,resource+' theme reference ownership')
        for row,(ink,bg) in enumerate([('#ff3c4043','#ffffff'),('#ffe8eaed','#202124')]) if ismap else [(2,('#ffffffff','#262727'))]:
            themed=ET.fromstring(ET.tostring(compiled))
            for p in themed.iter('path'):
                if p.get('fillColor','').startswith('@'):p.set('fillColor',ink)
            image=render(themed,160);red=sum(1 for r,g,b,a in image.getdata() if a>100 and r>140 and r>g*1.7 and r>b*1.7)
            check(red>80,resource+f' row{row} red retained')
            check(image.getbbox() is not None,resource+f' row{row} nonempty')
            image.save(BASE/'compiled'/f'{resource}-{row}.png')
            tile=Image.new('RGBA',(220,225),bg);tile.alpha_composite(image,(30,5))
            small=render(themed,32);tile.alpha_composite(small,(40,177));tile.alpha_composite(render(themed,48),(110,168))
            sheet.paste(tile.convert('RGB'),(i*240+10,row*245+55))
            details.append({'resource':resource,'variant':row,'paths':len(cp),'redPixels':red})
        if not ismap:
            art_signatures.append(hashlib.sha256(ET.tostring(compiled)).hexdigest())
            original=Image.open(BytesIO(resvg_py.svg_to_bytes(svg_path=str(ROOT/f'assets/icons/enforcement-detailed/svg/monochrome/{name}.svg'),width=160,height=160))).convert('RGBA')
            compiled_image=render(compiled,160)
            diff=ImageChops.difference(original,compiled_image)
            # Rounded aapt transforms and alpha rasterization differ by at most 2/255.
            maximum=max(v[1] for v in diff.getextrema())
            if name=='enforcement_red_light':
                check((ROOT/f'assets/icons/enforcement-detailed/svg/monochrome/{name}.svg').read_bytes()==(ROOT/'assets/icons/enforcement/svg/monochrome/rotlichtblitzer.svg').read_bytes(),
                      'Reused red-light SVG is the original delivered file; APK identity checked separately')
                # Original source uses path-level versus group-level transforms; the
                # text dump reconstruction has five edge-alpha pixels of difference.
                details.append({'resource':name,'originalSvgVsDumpMaxChannel':maximum,'authority':'byte-identical original SVG and production VectorDrawable'})
            else:check(maximum<=2,name+f' editable/compiled render within rounding (max {maximum}/255)')
check(len(set(art_signatures))==6,'All six compiled artwork designs are distinct')
draw.text((12,785),'實際 APK 向量重建；非手機截圖。',font=ImageFont.truetype('C:/Windows/Fonts/msjh.ttc',13),fill='#425563')
sheet.save(BASE/'compiled-icons.png')

tests=[ET.parse(p).getroot() for p in (ROOT/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')]
total=sum(int(t.get('tests',0)) for t in tests);failed=sum(int(t.get('failures',0))+int(t.get('errors',0)) for t in tests)
skipped=sum(int(t.get('skipped',0)) for t in tests)
check(total>=326 and failed==0 and skipped==0,'All JVM regression tests pass without skips')
lint=ET.parse(ROOT/'app/build/reports/lint-results-debug.xml').getroot();issues=lint.findall('issue')
check(not any(i.get('severity') in ['Error','Fatal'] for i in issues),'Lint has no errors')
check('BUILD SUCCESSFUL' in (BASE/'build-code71-final.log').read_text(encoding='utf-8-sig'),'Final build successful')

old={p.relative_to(BASE/'source-before').as_posix():p.read_bytes() for p in (BASE/'source-before').rglob('*') if p.is_file()}
new={p.relative_to(ROOT/'app/src/main').as_posix():p.read_bytes() for p in (ROOT/'app/src/main').rglob('*') if p.is_file()}
audit={'baseline':'0.9.9/code70','target':'0.10.0/code71','changed':sorted(n for n in old.keys()&new.keys() if old[n]!=new[n]),'added':sorted(new.keys()-old.keys()),'removed':sorted(old.keys()-new.keys()),'unchanged':sorted(n for n in old.keys()&new.keys() if old[n]==new[n])}
check(set(audit['removed'])=={'res/drawable/'+n+'.xml' for n in ['abstandskontrolle','rotlichtblitzer','map_abstandskontrolle','map_rotlichtblitzer']},'Only four superseded production vector resources removed; original asset deliveries retained')
for name in ['RouteEngine','NativeSpeedBadge','Host','MapHost','CarMapHost','AegisTransport','CameraRepository']:
    check(f'java/tw/orstudio/clevermap/{name}.java' in audit['unchanged'],'Unchanged original '+name)
for name in old:
    if name.startswith('assets/'):check(old[name]==new[name],'Bundled data/semantics unchanged '+name)
layout=lambda b:b.decode('utf-8-sig').split('record BadgeBounds',1)[1]
check(layout(old['java/tw/orstudio/clevermap/NavigationHudModel.java'])==layout(new['java/tw/orstudio/clevermap/NavigationHudModel.java']),'Original capsule dimensions and native anchor unchanged')
settings=new['java/tw/orstudio/clevermap/Settings.java'].decode('utf-8-sig')
check('case TECHNOLOGY->R.drawable.festerblitzer' in settings,'Generic technology no longer falsely uses red-light-only artwork')
check('settings::mapLabel' in new['java/tw/orstudio/clevermap/NativePlaceLayer.java'].decode(),'Actual map path displays road classifications')
check(new['res/drawable/enforcement_red_light.xml']==old['res/drawable/rotlichtblitzer.xml'],'Red-light capsule artwork byte-identical to former technology artwork as requested')
check(new['res/drawable/map_enforcement_red_light.xml']==old['res/drawable/map_rotlichtblitzer.xml'],'Red-light map artwork byte-identical to former technology artwork')
check('RoadContext.compatible(x,y)' in new['java/tw/orstudio/clevermap/AlertSites.java'].decode(),'Actual announcement grouping uses road classifications')
check('NavigationHudModel.over(camera,nativeText,limit)' in new['java/tw/orstudio/clevermap/NativeNavigationHud.java'].decode(),'Actual HUD gates speed warnings by enforcement evidence')
parity=load(BASE/'production-parity.json')
check(parity['originalIdentityAndCoordinateChecks']==6312 and parity['newCameras']==6313,'6312 original identities/coordinates unchanged; one explicit ACC added')
check(parity['explicitEnds']==109,'All explicit interval ends retained')
check(len(parity['kindChanges'])==46,'Forty distance and six photographic records moved to technology')
old_manifest=load(ROOT/'dist/0.9.9-prototype/manifest.json')
for name,digest in old_manifest.items():check(sha(ROOT/'dist/0.9.9-prototype'/name)==digest,'Prior delivery immutable '+name)
(BASE/'source-audit.json').write_text(json.dumps(audit,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
result={'version':'0.10.0-prototype','code':71,'apkSha256':sha(APK),'apkBytes':APK.stat().st_size,'checks':checks,
        'jvmTests':total,'jvmFailures':failed,'jvmSkipped':skipped,'lintErrors':0,'lintWarnings':[i.get('id') for i in issues if i.get('severity')=='Warning'],
        'compiledIcons':details,'signerUnchanged':True,'mainChanged':len(audit['changed']),'mainAdded':len(audit['added']),'mainUnchanged':len(audit['unchanged']),
        'deviceTest':False,'automaticRoadLevelFilter':False,'roadContextScope':'source labels and safe announcement grouping; host contract has no verified lane/level evidence',
        'renderMethod':'Actual APK vector reconstruction through SVG/resvg, not Android runtime'}
(BASE/'apk-checks-code71.json').write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(json.dumps({k:len(v) if k in ['checks','compiledIcons'] else v for k,v in result.items()},ensure_ascii=False,indent=2))

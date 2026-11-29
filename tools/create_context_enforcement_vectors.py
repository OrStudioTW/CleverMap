"""Author six editable, path-only enforcement icons and matching Android vectors.

Four geometric designs follow Blytza's bold silhouettes. Red light reuses the
completed former technology artwork. Photography traces polizeikontrolle.
Run with the existing work/enforcement-vector-assets/python312-packages on PYTHONPATH.
"""
from pathlib import Path
from io import BytesIO
import hashlib, html, json, shutil, xml.etree.ElementTree as ET
from PIL import Image, ImageDraw, ImageFont
import resvg_py, vtracer

ROOT=Path(__file__).resolve().parents[1]
OUT=ROOT/'assets/icons/enforcement-detailed'
PREVIEW=ROOT/'work/road-context-icons/icons-preview'
ORIGINAL=OUT/'references/polizeikontrolle.png'
ANDROID='http://schemas.android.com/apk/res/android'
ET.register_namespace('android',ANDROID)
RED='#ff1717'
LABELS={'enforcement_red_light':'闖紅燈','enforcement_left_turn':'違規左轉',
 'enforcement_distance':'車距蒐證','enforcement_parking':'違規停車／臨停',
 'enforcement_noise':'噪音取締','enforcement_video':'攝影蒐證'}

def circle(x,y,r):
    return f'M{x-r},{y} A{r},{r} 0 1,0 {x+r},{y} A{r},{r} 0 1,0 {x-r},{y} Z'

def rect(x,y,w,h,r):
    return f'M{x+r},{y} H{x+w-r} Q{x+w},{y} {x+w},{y+r} V{y+h-r} Q{x+w},{y+h} {x+w-r},{y+h} H{x+r} Q{x},{y+h} {x},{y+h-r} V{y+r} Q{x},{y} {x+r},{y} Z'

# Each entry is (path, red?, alpha, translateX, translateY, evenOdd).
def path(d,red=False,alpha=1,tx=0,ty=0,even=False):return (d,red,alpha,tx,ty,even)
def designs():
    result={}
    # A broad bent left arrow with the prohibition ring separated by negative space.
    arrow='M113 185 V98 Q113 85 100 85 H63 V105 L20 69 L63 33 V53 H103 Q145 53 145 96 V185 Z'
    ring=circle(142,42,34)+' '+circle(142,42,24)
    slash='M121 18 L166 61 L158 69 L113 26 Z'
    result['enforcement_left_turn']=[path(arrow),path(ring,True,even=True),path(slash,True)]
    back='M24 48 L37 24 Q40 19 47 19 H92 Q98 19 102 24 L116 48 H125 Q132 48 132 56 V65 H117 L103 43 H47 L37 64 H54 L42 82 V114 H29 Q22 114 22 107 V98 H15 Q9 98 9 91 V66 H7 Q2 66 2 60 V55 Q2 48 9 48 Z M48 30 L38 50 H103 L92 30 Z '+circle(24,79,7)
    front='M70 91 L84 67 Q87 62 94 62 H147 Q154 62 158 68 L171 91 H181 Q188 91 188 99 V106 Q188 112 182 112 H179 V149 Q179 155 173 155 H171 V165 Q171 171 165 171 H153 Q147 171 147 165 V155 H91 V165 Q91 171 85 171 H73 Q67 171 67 165 V155 H65 Q59 155 59 149 V112 H57 Q51 112 51 106 V99 Q51 91 58 91 Z M94 74 L83 96 H160 L147 74 Z '+circle(81,126,9)+' '+circle(157,126,9)
    # Keep all geometry inside the 200-unit canvas.
    arcs='M101 165 Q120 175 139 165 L144 174 Q120 187 96 174 Z M93 178 Q120 192 147 178 L151 187 Q120 203 89 187 Z'
    result['enforcement_distance']=[path(back,alpha=.65,even=True),path(front,even=True),path(arcs,True)]
    # Parking restriction: a legible path-built P, no font dependency.
    p='M72 33 H108 Q138 33 138 65 Q138 96 108 96 H91 V131 H72 Z M91 51 V78 H107 Q120 78 120 65 Q120 51 107 51 Z'
    prohibition=circle(102,83,74)+' '+circle(102,83,63)
    slash='M54.827478 26.635090 L158.364910 130.172522 L149.172522 139.364910 L45.635090 35.827478 Z'
    baseline='M43 166 H160 V177 H43 Z M52 177 H69 V190 H52 Z M134 177 H151 V190 H134 Z'
    result['enforcement_parking']=[path(p,even=True),path(baseline),path(prohibition,True,even=True),path(slash,True)]
    # Sound level meter with capsule microphone, display and two red sound bands.
    microphone=rect(55,13,38,70,18)+' M66 22 H82 V29 H66 Z M66 38 H82 V45 H66 Z M66 54 H82 V61 H66 Z'
    bracket='M43 46 H51 V69 Q51 92 74 92 Q97 92 97 69 V46 H105 V69 Q105 98 79 101 V116 H69 V101 Q43 98 43 69 Z'
    meter=rect(39,112,70,77,11)+' '+rect(51,125,46,23,3)+' '+circle(74,168,7)
    waves='M123 40 Q158 70 123 100 L130 108 Q174 70 130 32 Z M144 21 Q202 70 144 119 L151 128 Q220 70 151 12 Z'
    result['enforcement_noise']=[path(microphone,even=True),path(bracket),path(meter,even=True),path(waves,True)]
    return result

def trace_police():
    im=Image.open(ORIGINAL).convert('RGBA');layers=[]
    # Low-alpha texture and pink transparent fringes are excluded from tracing.
    for threshold,alpha in [(100,.75),(210,.25)]:
        mask=im.getchannel('A').point(lambda a:255 if a>=threshold else 0)
        layers.extend(trace(mask,False,alpha))
    mask=Image.new('L',im.size)
    mask.putdata([255 if a>=100 and r>140 and r>g*1.7 and r>b*1.7 else 0 for r,g,b,a in im.getdata()])
    layers.extend(trace(mask,True,1))
    return layers

def reuse_red_light():
    """User refinement: preserve the already delivered red-light artwork exactly."""
    name='enforcement_red_light'
    for variant in ['color','monochrome']:
        for kind,extension in [('svg','svg'),('android','xml')]:
            src=ROOT/f'assets/icons/enforcement/{kind}/{variant}/rotlichtblitzer.{extension}'
            dst=OUT/f'{kind}/{variant}/{name}.{extension}'
            dst.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(src,dst)
    for original,target in [('rotlichtblitzer-badge',name),('rotlichtblitzer-map','map_'+name)]:
        shutil.copy2(OUT/f'references/{original}.xml',ROOT/f'app/src/main/res/drawable/{target}.xml')

def trace(mask,red,alpha):
    rgb=Image.new('RGB',mask.size,'white');rgb.paste('black',mask=mask)
    stream=BytesIO();rgb.save(stream,format='PNG')
    root=ET.fromstring(vtracer.convert_raw_image_to_svg(stream.getvalue(),img_format='png',colormode='binary',
            mode='spline',filter_speckle=8,corner_threshold=60,length_threshold=4,splice_threshold=45,path_precision=2))
    import re
    out=[]
    for p in root:
        x,y=map(float,re.findall(r'[-+]?\d*\.?\d+',p.get('transform','translate(0,0)')))
        out.append(path(p.get('d'),red,alpha,x,y))
    return out

def write(name,layers,white):
    color='#ffffff' if white else '#252d30'
    svg=ET.Element('svg',{'xmlns':'http://www.w3.org/2000/svg','viewBox':'0 0 200 200','width':'200','height':'200'})
    ET.SubElement(svg,'title').text=LABELS[name]
    ET.SubElement(svg,'desc').text='Path-only Blytza-inspired design; police control traces the retained original. Red accents preserved.'
    a=lambda k:'{'+ANDROID+'}'+k
    vector=ET.Element('vector',{a('width'):'50dp',a('height'):'50dp',a('viewportWidth'):'200',a('viewportHeight'):'200'})
    for i,(d,red,alpha,tx,ty,even) in enumerate(layers):
        attrs={'d':d,'fill':RED if red else color,'opacity':str(alpha),'fill-rule':'evenodd' if even else 'nonzero'}
        if tx or ty:attrs['transform']=f'translate({tx},{ty})'
        ET.SubElement(svg,'path',attrs)
        group=ET.SubElement(vector,'group',{a('name'):f'layer_{i}',a('translateX'):str(tx),a('translateY'):str(ty)})
        ET.SubElement(group,'path',{a('pathData'):d,a('fillColor'):RED if red else color,a('fillAlpha'):str(alpha),a('fillType'):'evenOdd' if even else 'nonZero'})
    variant='monochrome' if white else 'color'
    for folder,node,extension in [('svg',svg,'svg'),('android',vector,'xml')]:
        p=OUT/folder/variant/f'{name}.{extension}';p.parent.mkdir(parents=True,exist_ok=True);ET.indent(node);p.write_text(ET.tostring(node,encoding='unicode')+'\n',encoding='utf-8')
    if white:
        dest=ROOT/f'app/src/main/res/drawable/{name}.xml';shutil.copy2(OUT/f'android/{variant}/{name}.xml',dest)
        for node in vector.iter('path'):
            if node.get(a('fillColor'))=='#ffffff':node.set(a('fillColor'),'@color/enforcement_icon')
        (dest.parent/f'map_{name}.xml').write_text(ET.tostring(vector,encoding='unicode')+'\n',encoding='utf-8')

def main():
    PREVIEW.mkdir(parents=True,exist_ok=True)
    icons={'enforcement_red_light':None,**designs()};icons['enforcement_video']=trace_police()
    sheet=Image.new('RGB',(1440,760),'#edf0f2');draw=ImageDraw.Draw(sheet)
    font=ImageFont.truetype('C:/Windows/Fonts/msjh.ttc',24);small=ImageFont.truetype('C:/Windows/Fonts/msjh.ttc',16)
    for i,(name,layers) in enumerate(icons.items()):
        if name=='enforcement_red_light':reuse_red_light()
        else:
            for white in [False,True]:write(name,layers,white)
        x=i*240;draw.text((x+12,12),LABELS[name],font=font,fill='#18252d')
        for row,(white,bg) in enumerate([(False,'#ffffff'),(True,'#262727')]):
            y=60+row*290;draw.rounded_rectangle((x+10,y,x+230,y+270),12,fill=bg)
            source=OUT/f'svg/{"monochrome" if white else "color"}/{name}.svg'
            render=Image.open(BytesIO(resvg_py.svg_to_bytes(svg_path=str(source),width=184,height=184))).convert('RGBA')
            sheet.paste(render,(x+28,y+12),render)
            for j,size in enumerate([24,32,48]):
                icon=Image.open(BytesIO(resvg_py.svg_to_bytes(svg_path=str(source),width=size,height=size))).convert('RGBA')
                sheet.paste(icon,(x+28+j*66,y+212),icon)
        draw.text((x+15,650),'24 / 32 / 48 px',font=small,fill='#4b5965')
    sheet.save(PREVIEW/'six-icons.png')
    original=Image.open(ORIGINAL).convert('RGBA');card=Image.new('RGB',(480,240),'#e6e9ed')
    card.paste(original,(20,20),original)
    traced=Image.open(BytesIO(resvg_py.svg_to_bytes(svg_path=str(OUT/'svg/color/enforcement_video.svg'),width=200,height=200))).convert('RGBA')
    card.paste(traced,(260,20),traced);card.save(PREVIEW/'police-source-comparison.png')
    (PREVIEW/'preview.html').write_text('<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>六種執法向量圖</title><style>body{font:18px system-ui;background:#edf0f2;color:#18252d;padding:24px;max-width:1480px;margin:auto;line-height:1.7}img{max-width:100%}</style><h1>六種執法向量圖</h1><p>五項科技執法分類與攝影蒐證。上排日間、下排膠囊／夜間；紅色保留。每格含24／32／48px預覽。這是向量渲染示意，非手機截圖。</p><img src="six-icons.png" alt="六種圖示"><h2>polizeikontrolle 原圖 → 向量</h2><img src="police-source-comparison.png" alt="原圖與向量比對"></html>',encoding='utf-8')
    counts={k:len(list(ET.parse(ROOT/f'app/src/main/res/drawable/{k}.xml').getroot().iter('path'))) for k in icons}
    audit={'icons':list(icons),'paths':counts,'source':str(ORIGINAL.relative_to(ROOT)),'sourceSha256':hashlib.sha256(ORIGINAL.read_bytes()).hexdigest(),'allPathOnly':True,'dimensions':200,'redRetained':True,'redLightReusedExactly':True,'method':'Four geometric vector drawings; completed red-light artwork reused exactly; source-alpha spline tracing for polizeikontrolle; shared SVG/Android paths','rejectedCandidate':'work/road-context-icons/rejected-vector-candidate; placeholder XML not used'}
    (PREVIEW/'asset-audit.json').write_text(json.dumps(audit,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(audit,ensure_ascii=False,indent=2))

if __name__=='__main__':main()

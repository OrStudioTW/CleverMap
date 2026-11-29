"""Trace the five deployed PNGs into editable SVG/Android vector source assets.

Python 3.12 + Pillow, vtracer==0.6.15, resvg-py==0.5.0.
Writes a separate asset delivery; does not change the app resources or old releases.
"""
from pathlib import Path
from io import BytesIO
from datetime import datetime, timezone, timedelta
import hashlib
import html
import json
import re
import shutil
import xml.etree.ElementTree as ET
import zipfile

from PIL import Image, ImageDraw, ImageFont
import vtracer
import resvg_py

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'dist/enforcement-vectors-2026-11-17'
ASSETS = ROOT / 'assets/icons/enforcement'
SOURCE = ROOT / 'app/src/main/res/drawable-xxxhdpi'
NAMES = {
    'festerblitzer': '固定式測速照相',
    'mobilerblitzer': '經常出沒點／移動式',
    'rotlichtblitzer': '科技執法',
    'sectioncontrol': '區間測速',
    'abstandskontrolle': '車距執法',
}
SVG = 'http://www.w3.org/2000/svg'
ANDROID = 'http://schemas.android.com/apk/res/android'
ET.register_namespace('', SVG)
ET.register_namespace('android', ANDROID)
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest()


def trace(mask):
    rgb = Image.new('RGB', mask.size, 'white')
    rgb.paste('black', mask=mask)
    stream = BytesIO()
    rgb.save(stream, format='PNG')
    result = vtracer.convert_raw_image_to_svg(
        stream.getvalue(), img_format='png', colormode='binary', mode='spline',
        filter_speckle=8, corner_threshold=60, length_threshold=4,
        splice_threshold=45, path_precision=2,
    )
    return list(ET.fromstring(result))


def flat_cubics(path):
    """Replace nearly straight cubic spans with lines; retain curved corners."""
    tokens = re.findall(r'[MLCZ]|[-+]?(?:\d*\.)?\d+(?:[eE][-+]?\d+)?', path)
    result, pos, i = [], (0., 0.), 0
    while i < len(tokens):
        command = tokens[i]
        count = {'M': 2, 'L': 2, 'C': 6, 'Z': 0}[command]
        values = list(map(float, tokens[i+1:i+1+count]))
        if command == 'C':
            end = values[-2:]
            dx, dy = end[0]-pos[0], end[1]-pos[1]
            length = (dx*dx+dy*dy)**.5
            controls = [(values[0], values[1]), (values[2], values[3])]
            flat = length > 0 and all(
                abs(dx*(y-pos[1])-dy*(x-pos[0]))/length < .12
                and 0 <= ((x-pos[0])*dx+(y-pos[1])*dy)/(length*length) <= 1
                for x, y in controls)
            if flat: command, values = 'L', end
        result.append(command + ' '.join(f'{v:.2f}'.rstrip('0').rstrip('.') for v in values))
        if values: pos = tuple(values[-2:])
        i += count+1
    return ' '.join(result)


def build_layers(im, icon_name, base_threshold=92):
    alpha = im.getchannel('A')
    # Three observed alpha modes. Nested masks also preserve the traffic-light
    # lens translucency and the more opaque red/accent areas after Android tint.
    layers = []
    for name, threshold, opacity in [('silhouette', base_threshold, 104/255),
                                      ('body', 170, 109/151),
                                      ('opaque-details', 234, 41/42)]:
        mask = alpha.point(lambda a: 255 if a >= threshold else 0)
        if icon_name == 'sectioncontrol':
            draw = ImageDraw.Draw(mask)
            draw.rectangle((24,28,61,60), fill=0)
            draw.rectangle((137,28,174,60), fill=0)
        paths = trace(mask)
        if paths: layers.append((name, opacity, paths))
    return layers


def write_svg(name, layers, colored, im):
    root = ET.Element(f'{{{SVG}}}svg', {'viewBox': '0 0 200 200', 'width': '200', 'height': '200'})
    ET.SubElement(root, f'{{{SVG}}}title').text = NAMES[name]
    ET.SubElement(root, f'{{{SVG}}}desc').text = (
        'Traced from the deployed Blytza PNG. Editable paths; no embedded raster. '
        'Flat colors approximate raster texture. Source artwork rights unchanged.')
    color = '#363e41' if name == 'abstandskontrolle' else '#00060a'
    for layer, opacity, paths in layers:
        group = ET.SubElement(root, f'{{{SVG}}}g', {'id': layer, 'fill': color if colored else '#ffffff', 'opacity': f'{opacity:.6f}'})
        for p in paths:
            ET.SubElement(group, f'{{{SVG}}}path', {
                'd': flat_cubics(p.attrib['d']),
                'transform': p.attrib.get('transform', 'translate(0,0)'),
                'fill-rule': 'nonzero',
            })
    if name == 'sectioncontrol':
        # Original 200px image: tiny apertures need explicit rings rather than
        # speckle-filtered automatic paths. Preserve the original asymmetry.
        camera = (
            'M29.5 29.8 H56 Q59 29.8 59 32.8 V50.8 Q59 54 56 54 '
            'H47 V56.3 Q47 59 44.5 59 H40 Q37.5 59 37.5 56.3 V54 H29.5 '
            'Q26.5 54 26.5 50.8 V32.8 Q26.5 29.8 29.5 29.8 Z '
            'M34 34.8 H51 V41 H42 V36.7 H35.8 V40.5 H34 Z '
            'M45.4 46.7 A3.1 3.1 0 1 0 39.2 46.7 A3.1 3.1 0 1 0 45.4 46.7 Z '
            'M43.6 46.7 A1.3 1.3 0 1 0 41 46.7 A1.3 1.3 0 1 0 43.6 46.7 Z')
        for side, shift in [('left',0),('right',112.5)]:
            group = ET.SubElement(root, f'{{{SVG}}}g', {
                'id': f'{side}-camera-detail', 'fill': color if colored else '#ffffff', 'opacity': '0.827451'})
            ET.SubElement(group, f'{{{SVG}}}path', {'d':camera,
                'transform':f'translate({shift},0)', 'fill-rule':'evenodd'})
    if name in ('abstandskontrolle', 'rotlichtblitzer'):
        mask = Image.new('L', im.size)
        mask.putdata([255 if a >= 80 and r > 100 and r > g*1.7 and r > b*1.7 else 0
                      for r, g, b, a in im.getdata()])
        group = ET.SubElement(root, f'{{{SVG}}}g', {'id': 'red-accent', 'fill': '#ff1717'})
        for p in trace(mask):
            ET.SubElement(group, f'{{{SVG}}}path', {'d': flat_cubics(p.attrib['d']), 'transform': p.attrib.get('transform', 'translate(0,0)')})
    folder = 'color' if colored else 'monochrome'
    path = ASSETS / 'svg' / folder / f'{name}.svg'
    path.parent.mkdir(parents=True, exist_ok=True)
    ET.indent(root)
    path.write_text(ET.tostring(root, encoding='unicode')+'\n', encoding='utf-8')
    return path


def to_android(svg):
    source = ET.parse(svg).getroot()
    attr = lambda k: f'{{{ANDROID}}}{k}'
    vector = ET.Element('vector', {attr('width'): '50dp', attr('height'): '50dp',
                        attr('viewportWidth'): '200', attr('viewportHeight'): '200'})
    for group in source.findall(f'{{{SVG}}}g'):
        for index, p in enumerate(group):
            tx, ty = re.findall(r'[-+]?[\d.]+', p.attrib['transform'])
            android_group = ET.SubElement(vector, 'group', {
                attr('name'): f"{group.attrib['id']}_{index}",
                attr('translateX'): tx, attr('translateY'): ty})
            ET.SubElement(android_group, 'path', {
                attr('fillColor'): group.attrib['fill'],
                attr('fillAlpha'): group.attrib.get('opacity', '1'),
                attr('pathData'): p.attrib['d'],
                attr('fillType'): 'evenOdd' if p.attrib.get('fill-rule') == 'evenodd' else 'nonZero'})
    path = ASSETS / 'android' / svg.parent.name / (svg.stem+'.xml')
    path.parent.mkdir(parents=True, exist_ok=True)
    ET.indent(vector)
    path.write_text(ET.tostring(vector, encoding='unicode')+'\n', encoding='utf-8')
    return path


def render(svg, size=200):
    return Image.open(BytesIO(resvg_py.svg_to_bytes(svg_path=str(svg), width=size, height=size))).convert('RGBA')


def metrics(original, vector):
    a, b = original.getchannel('A'), vector.getchannel('A')
    pairs = list(zip(a.getdata(), b.getdata()))
    intersection = sum(x >= 52 and y >= 52 for x, y in pairs)
    union = sum(x >= 52 or y >= 52 for x, y in pairs)
    return {'alphaMeanAbsoluteError255': round(sum(abs(x-y) for x,y in pairs)/len(pairs), 4),
            'silhouetteIoUAtAlpha52': round(intersection/union, 6),
            'sourceBoundsAlpha52': a.point(lambda x: 255 if x >= 52 else 0).getbbox(),
            'vectorBoundsAlpha52': b.point(lambda x: 255 if x >= 52 else 0).getbbox()}


def verify_pair(svg, android):
    src, dst = ET.parse(svg).getroot(), ET.parse(android).getroot()
    assert all(e.tag.split('}')[-1] in {'svg','title','desc','g','path'} for e in src.iter())
    paths = src.findall(f'.//{{{SVG}}}path')
    xml_paths = dst.findall('./group/path')
    assert paths and len(paths) == len(xml_paths)
    attr = lambda k: f'{{{ANDROID}}}{k}'
    for p, q in zip(paths, xml_paths): assert p.attrib['d'] == q.attrib[attr('pathData')]
    # Independently reconstruct SVG from Android groups, including alpha/color
    # and translation, to verify export parity with the same rasterizer.
    back = ET.Element(f'{{{SVG}}}svg', {'viewBox': '0 0 200 200', 'width': '200', 'height': '200'})
    for g in dst:
        p = g.find('path')
        ET.SubElement(back, f'{{{SVG}}}path', {'d': p.attrib[attr('pathData')],
            'fill': p.attrib[attr('fillColor')], 'opacity': p.attrib[attr('fillAlpha')],
            'transform': f"translate({g.attrib[attr('translateX')]},{g.attrib[attr('translateY')]})",
            'fill-rule':'evenodd' if p.attrib[attr('fillType')]=='evenOdd' else 'nonzero'})
    png = resvg_py.svg_to_bytes(svg_string=ET.tostring(back, encoding='unicode'), width=200, height=200)
    assert Image.open(BytesIO(png)).convert('RGBA').tobytes() == render(svg).tobytes()
    return len(paths)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    originals = OUT/'originals'
    originals.mkdir(exist_ok=True)
    sheet = Image.new('RGB', (1200, 5*266+65), '#f1f3f5')
    draw = ImageDraw.Draw(sheet)
    font = ImageFont.truetype('C:/Windows/Fonts/msjh.ttc', 21)
    small = ImageFont.truetype('C:/Windows/Fonts/msjh.ttc', 17)
    labels = ['原圖（原色）', '向量（原色近似）', '原圖（白色＋紅色）', '向量（白色＋紅色）', '800px 向量渲染縮覽']
    for i, label in enumerate(labels): draw.text((i*240+10,15), label, fill='#111111', font=small)
    results = []
    cards = []
    for index, (name, label) in enumerate(NAMES.items()):
        p = SOURCE/f'{name}.png'
        original_sha = sha(p)
        im = Image.open(p).convert('RGBA')
        assert im.size == (200, 200)
        shutil.copy2(p, originals/p.name)
        layers = build_layers(im, name, 94 if name == 'sectioncontrol' else 92)
        mono, color = [write_svg(name, layers, colored, im) for colored in (False, True)]
        xml = [to_android(s) for s in (mono, color)]
        counts = [verify_pair(s, a) for s, a in zip((mono,color), xml)]
        tinted = Image.new('RGBA', im.size, 'white')
        tinted.putalpha(im.getchannel('A'))
        if name in ('rotlichtblitzer', 'abstandskontrolle'):
            tinted.putdata([(r,g,b,a) if a>=80 and r>100 and r>g*1.7 and r>b*1.7 else (255,255,255,a)
                            for r,g,b,a in im.getdata()])
        preview_dir = OUT/'reference-white-red'
        preview_dir.mkdir(exist_ok=True)
        tinted.save(preview_dir/f'{name}.png')
        tinted_svg = render(mono)
        m = metrics(tinted, tinted_svg)
        assert m['silhouetteIoUAtAlpha52'] >= .94, (name, m)
        assert m['alphaMeanAbsoluteError255'] <= 10, (name, m)
        assert sha(p) == original_sha == sha(originals/p.name)
        row = {'name': name, 'label': label, 'sourceSha256': original_sha,
               'metrics': m, 'monochromePaths': counts[0], 'colorPaths': counts[1],
               'svgAndroidPathAndRenderParity': True, 'originalUnchanged': True}
        if name in ('rotlichtblitzer', 'abstandskontrolle'):
            red = [1 for r,g,b,a in tinted_svg.getdata() if a>=80 and r>100 and r>g*1.7 and r>b*1.7]
            assert len(red)>300
            row['whiteVariantRedAccentPixels'] = len(red)
        if name == 'sectioncontrol':
            # Lens center remains white; surrounding lens ring is a real hole.
            for cx in (42,155):
                assert tinted_svg.getpixel((cx,46))[3] > 180
                assert tinted_svg.getpixel((cx-2,46))[3] < 100
            row['twoSmallCameraLensCentersAndRings'] = True
            detail = Image.new('RGB',(1040,330),'#f1f3f5')
            detail_draw = ImageDraw.Draw(detail)
            for j,(src,crop,label_text) in enumerate([
                (tinted,(23,26,63,62),'左側原圖'),(tinted_svg,(23,26,63,62),'左側向量'),
                (tinted,(136,26,176,62),'右側原圖'),(tinted_svg,(136,26,176,62),'右側向量')]):
                detail_draw.text((j*260+12,12),label_text,fill='#111111',font=font)
                tile=Image.new('RGBA',(240,260),'#303134')
                enlarged=src.crop(crop).resize((240,216),Image.Resampling.LANCZOS)
                tile.alpha_composite(enlarged,(0,22))
                detail.paste(tile.convert('RGB'),(j*260+10,50))
            detail.save(OUT/'sectioncontrol-details.png')
        results.append(row)
        top = 65+index*266
        draw.text((10,top), f'{label} · {name}', fill='#111111', font=font)
        for j, src in enumerate([im,render(color),tinted,tinted_svg,render(mono,800).resize((220,220),Image.Resampling.LANCZOS)]):
            tile = Image.new('RGBA', (220,220), '#ffffff' if j<2 else '#303134')
            tile.alpha_composite(src, ((220-src.width)//2,(220-src.height)//2))
            sheet.paste(tile.convert('RGB'), (j*240+10,top+35))
        cards.append(f'''<article><h2>{html.escape(label)}</h2><code>{name}</code><div class="samples">
        <figure><img src="originals/{name}.png"><figcaption>原圖</figcaption></figure>
        <figure><img src="svg/color/{name}.svg"><figcaption>原色向量（近似）</figcaption></figure>
        <figure class="dark"><img src="reference-white-red/{name}.png"><figcaption>原圖白色化／保留紅色</figcaption></figure>
        <figure class="dark"><img src="svg/monochrome/{name}.svg"><figcaption>白色向量／保留紅色</figcaption></figure></div>
        <p><a download href="svg/monochrome/{name}.svg">白色 SVG</a> · <a download href="svg/color/{name}.svg">原色 SVG</a> ·
        <a download href="android/monochrome/{name}.xml">Android 白色向量</a> · <a download href="android/color/{name}.xml">Android 原色向量</a></p>
        {('<p>兩個小相機的視窗、鏡頭圓環與中心孔已依原圖獨立重建。</p><img class="detail" src="sectioncontrol-details.png" alt="左右小相機原圖與向量放大對照">' if name=='sectioncontrol' else '')}</article>''')
    for folder in ('svg', 'android'):
        shutil.copytree(ASSETS/folder, OUT/folder, dirs_exist_ok=True)
    sheet.save(OUT/'comparison.png')
    preview = '''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
    <title>CleverMap 五種執法圖示向量對照</title><style>
    *{box-sizing:border-box}body{font-family:system-ui,sans-serif;margin:0;background:#f1f3f5;color:#17202a}main{max-width:1100px;margin:auto;padding:28px}
    h1{font-size:28px}p{line-height:1.7}article{background:white;border-radius:14px;padding:22px;margin:22px 0}h2{margin:0 0 8px;font-size:22px}
    .samples{display:grid;grid-template-columns:repeat(4,1fr);gap:12px;margin-top:20px}figure{margin:0;background:#f7f7f7;border-radius:8px;padding:12px;text-align:center}
    figure img{width:100%;height:200px;object-fit:contain}.detail{max-width:100%;height:auto}figcaption{margin-top:8px;font-size:14px}.dark{background:#303134;color:white}
    a{color:#075cb6}button,input{font:inherit}code{color:#59636e}@media(max-width:700px){main{padding:14px}.samples{grid-template-columns:repeat(2,1fr)}figure img{height:145px}}
    </style><main><h1>五種執法圖示 · 原圖轉向量</h1>
    <p>以目前使用的 200×200 原始 PNG 描圖，保留比例、孔洞與主要透明度。SVG 與 Android XML 都由可編輯路徑組成。
    原色版將原圖細微材質歸納為平面色彩；白色版依最新要求保留科技執法紅燈與車距紅色弧線。原圖保留供比對。</p>
    <p>向量為描圖近似，非逐像素複製。可用向量編輯器調整節點、顏色及比例。本次交付為素材，尚未替換 App 圖示。</p>
    <label>預覽尺寸 <input id="size" type="range" min="40" max="360" value="200"> <output>200</output> px</label>'''+''.join(cards)+'''
    <p><a href="comparison.png">完整前後對照圖</a> · <a href="verification.json">轉換檢查結果</a></p></main>
    <script>document.querySelector('#size').oninput=e=>{document.querySelector('output').value=e.target.value;
    document.querySelectorAll('figure img').forEach(i=>i.style.height=e.target.value+'px')};</script></html>'''
    (OUT/'preview.html').write_text(preview, encoding='utf-8')
    report = {'generatedAt': datetime.now(timezone(timedelta(hours=8))).isoformat(),
              'workId': 'clevermap-enforcement-vector-assets-v1', 'sourceVersion': '0.9.7/code68',
              'method': 'VTracer binary spline tracing of observed alpha bands; original red accents; source-backed tiny camera detail reconstruction; resvg render comparison',
              'tools': {'python': '3.12', 'vtracer': '0.6.15', 'resvg-py': '0.5.0'},
              'sourceCount': 5, 'svgCount': 10, 'androidXmlCount': 10,
              'refinements': ['White variants preserve independent red accents for rotlichtblitzer/abstandskontrolle.',
                  'sectioncontrol tiny camera windows and lens rings reconstructed as editable even-odd paths from original geometry.'],
              'limitations': ['Approximate contours and flat colors; raster texture/noise is excluded.',
                  'Android export validated by XML/path and reconstructed SVG render parity; no Android runtime or device test.',
                  'Separate assets only; production PNG, app, APK and previous releases untouched.',
                  'White-plus-red is the requested new variant; deployed Settings still tints the full PNG white.'],
              'icons': results}
    (OUT/'verification.json').write_text(json.dumps(report, ensure_ascii=False, indent=2)+'\n', encoding='utf-8')
    (OUT/'README.txt').write_text(
        'CleverMap 執法圖示向量素材\n\n開啟 preview.html 檢視前後對照與調整預覽尺寸。\n'
        'svg/monochrome：目前白色效果的 SVG；svg/color：原色平面近似 SVG。\n'
        'android/monochrome 與 android/color：對應 Android VectorDrawable XML。\n'
        '200×200 viewport，Android intrinsic 50dp 對應原 xxxhdpi 200px；透明背景。\n'
        '可直接用向量編輯器修改路徑與各層填色；需保留分層透明度以維持目前效果。\n'
        '白色版保留紅燈/紅弧獨立red-accent路徑，monochrome目錄名稱沿用初版；現在是白＋紅。\n'
        'Android匯入時須保留各路徑填色，對整張圖套白色tint會覆蓋紅色。\n'
        'sectioncontrol左右小相機窗口與圓環鏡頭依原圖獨立重建，放大對照見sectioncontrol-details.png。\n'
        '來源：本專案目前採用的 Blytza 圖示。轉成向量不變更原圖權利歸屬或授權。\n'
        '原圖SHA、輪廓/透明度誤差與匯出檢查見verification.json；向量非像素完全相同。\n'
        '本次未替換正式App資源、建置新APK或安裝手機。\n'
        '可重現工具：vectorize_enforcement_icons.py；Python3.12/Pillow/vtracer0.6.15/resvg-py0.5.0。\n', encoding='utf-8')
    shutil.copy2(Path(__file__), OUT/Path(__file__).name)
    manifest = {p.relative_to(OUT).as_posix():sha(p) for p in sorted(OUT.rglob('*')) if p.is_file() and p.name != 'manifest.json'}
    (OUT/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
    archive = OUT.with_suffix('.zip')
    with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
        for p in sorted(OUT.rglob('*')):
            if p.is_file(): z.write(p, p.relative_to(OUT).as_posix())
    with zipfile.ZipFile(archive) as z:
        for p in OUT.rglob('*'):
            if p.is_file(): assert z.read(p.relative_to(OUT).as_posix()) == p.read_bytes()
    print(json.dumps({'delivery':str(OUT), 'archiveSha256':sha(archive), 'icons':results},ensure_ascii=False,indent=2))


if __name__ == '__main__': main()

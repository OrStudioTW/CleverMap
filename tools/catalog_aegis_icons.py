"""Preserve packaged Aegis artwork and build an offline selection catalog."""
from pathlib import Path
from io import BytesIO
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor
import base64
import hashlib
import html
import json
import re
import subprocess
import zipfile
import xml.etree.ElementTree as ET
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'dist/aegis-icons-2026-11-10'
WORK = ROOT / 'work/aegis-icons'
AAPT = Path('C:/Users/OrStudio/AppData/Local/Android/Sdk/build-tools/36.1.0/aapt2.exe')
APKS = sorted((ROOT / 'work/aegis-location-audit/apks').glob('*.apk'))
IMAGE_EXT = {'.png', '.jpg', '.jpeg', '.webp', '.gif', '.bmp', '.ico', '.svg', '.avif'}


def sha(data):
    return hashlib.sha256(data).hexdigest()


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data if isinstance(data, bytes) else data.encode('utf-8'))


def dump_xml(item):
    apk, name = item
    result = subprocess.run([str(AAPT), 'dump', 'xmltree', str(apk), '--file', name],
                            capture_output=True, encoding='utf-8', check=True)
    return (apk.name, name), result.stdout


def parse_tree(dump):
    stack = []
    root = None
    for line in dump.splitlines():
        indent = len(line) - len(line.lstrip())
        if match := re.match(r'\s*E: (\S+)', line):
            while stack and stack[-1][0] >= indent:
                stack.pop()
            el = ET.Element(match[1])
            if stack:
                stack[-1][1].append(el)
            else:
                root = el
            stack.append((indent, el))
        elif match := re.match(r'\s*A: (?:.*:)?([^:(=]+)(?:\(0x[0-9a-f]+\))?=(.*)', line):
            key, value = match.groups()
            value = value.split(' (Raw: ', 1)[0]
            if value.startswith('"') and value.endswith('"'):
                value = json.loads(value)
            stack[-1][1].set(key, value)
    return root


def color(value):
    if value.startswith('#'):
        value = value[1:]
        if len(value) == 8:
            return '#' + value[2:], str(int(value[:2], 16) / 255)
        return '#' + value, '1'
    # Android color resources and theme tints need a device theme; neutral sample only.
    return '#24344c', '1'


def vector_svg(el):
    width, height = el.get('viewportWidth', '24'), el.get('viewportHeight', '24')
    result = ET.Element('svg', xmlns='http://www.w3.org/2000/svg', viewBox=f'0 0 {width} {height}')
    def visit(source, parent):
        for child in source:
            if child.tag == 'group':
                px, py = child.get('pivotX', '0'), child.get('pivotY', '0')
                transform = (f"translate({child.get('translateX', '0')} {child.get('translateY', '0')}) "
                             f"translate({px} {py}) rotate({child.get('rotation', '0')}) "
                             f"scale({child.get('scaleX', '1')} {child.get('scaleY', '1')}) translate(-{px} -{py})")
                visit(child, ET.SubElement(parent, 'g', transform=transform))
            elif child.tag == 'path':
                attrs = {'d': child.get('pathData', ''), 'fill': 'none'}
                for source_name, target in [('fillColor', 'fill'), ('strokeColor', 'stroke')]:
                    if source_name in child.attrib:
                        attrs[target], attrs[target + '-opacity'] = color(child.get(source_name))
                for src, target in [('strokeWidth', 'stroke-width'), ('fillAlpha', 'fill-opacity'),
                                    ('strokeAlpha', 'stroke-opacity')]:
                    if src in child.attrib:
                        attrs[target] = child.get(src)
                if child.get('fillType') in ('1', 'evenOdd'):
                    attrs['fill-rule'] = 'evenodd'
                ET.SubElement(parent, 'path', attrs)
            elif child.tag == 'clip-path':
                # These require clip scoping; do not silently turn them into ordinary paths.
                raise ValueError('clip-path requires native rendering')
    if any(k.startswith('trimPath') for n in el.iter() for k in n.attrib):
        raise ValueError('trimmed paths require native rendering')
    visit(el, result)
    return ET.tostring(result, encoding='utf-8')


def category(name):
    if re.search(r'(cam|speed|noise|police|limit|radar|avg|enforce)', name):
        return '測速與地圖'
    if name.startswith(('abc_', 'mtrl_', 'common_', 'notification_', 'ic_call_', 'btn_check', 'btn_radio')):
        return '套件與系統介面'
    return '其他介面與圖片'


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    WORK.mkdir(parents=True, exist_ok=True)
    inventory = []
    xml_items = []
    sources = []
    asset_signatures = []
    for apk in APKS:
        sources.append({'apk': apk.name, 'sha256': sha(apk.read_bytes()), 'bytes': apk.stat().st_size})
        with zipfile.ZipFile(apk) as z:
            for name in sorted(z.namelist()):
                if name.endswith('/'):
                    continue
                suffix = Path(name).suffix.lower()
                is_drawable = name.startswith(('res/drawable', 'res/mipmap'))
                raw = z.read(name)
                is_image = suffix in IMAGE_EXT
                if not is_image and name.startswith(('assets/', 'res/raw/')):
                    # Detect recognizable embedded images even when extensions are absent.
                    try:
                        Image.open(BytesIO(raw)).verify()
                        is_image = True
                    except (OSError, ValueError):
                        if name.startswith('assets/'):
                            asset_signatures.append({'apk': apk.name, 'path': name, 'prefix': raw[:8].hex()})
                if not (is_drawable or is_image):
                    continue
                dest = f'original/{apk.stem}/{name}'
                write(OUT / dest, raw)
                record = {'apk': apk.name, 'path': name, 'original': dest, 'bytes': len(raw),
                          'sha256': sha(raw), 'format': suffix[1:] or 'image'}
                if suffix == '.xml':
                    xml_items.append((apk, name))
                else:
                    image = Image.open(BytesIO(raw))
                    image.load()
                    record.update(width=image.width, height=image.height, mode=image.mode)
                    # The PNG copy is for selection only. Original Android PNG/9-patch is untouched.
                    preview = image.convert('RGBA')
                    preview.thumbnail((240, 150), Image.Resampling.LANCZOS)
                    buf = BytesIO()
                    preview.save(buf, 'PNG')
                    record['preview'] = 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()
                    record['previewKind'] = '原圖縮圖'
                inventory.append(record)
    with ThreadPoolExecutor(max_workers=6) as pool:
        dumps = dict(pool.map(dump_xml, xml_items))
    tags = Counter()
    for record in inventory:
        if record['format'] != 'xml':
            continue
        dump = dumps[record['apk'], record['path']]
        dump_path = f"decoded/{Path(record['apk']).stem}/{record['path']}.txt"
        write(OUT / dump_path, dump)
        el = parse_tree(dump)
        if el is None:
            raise ValueError(record['path'])
        record['xmlType'] = el.tag
        tags[el.tag] += 1
        decoded = dump_path[:-4]
        write(OUT / decoded, ET.tostring(el, encoding='unicode'))
        record['decoded'] = decoded
        record['treeDump'] = dump_path
        record['previewKind'] = 'Android 狀態／形狀資源；開啟結構查看'
        if el.tag == 'vector':
            try:
                svg = vector_svg(el)
                svg_path = f"previews/{Path(record['apk']).stem}/{Path(record['path']).name}.svg"
                write(OUT / svg_path, svg)
                record.update(preview='data:image/svg+xml;base64,' + base64.b64encode(svg).decode(),
                              previewKind='向量示意（主題色為中性示例）', derivedPreview=svg_path)
            except ValueError as error:
                record['previewKind'] = '需 Android 呈現：' + str(error)
    groups = defaultdict(list)
    for record in inventory:
        basename = Path(record['path']).name.split('.')[0]
        typ = 'mipmap' if '/mipmap' in record['path'] else 'drawable' if '/drawable' in record['path'] else 'image'
        groups[typ + '/' + basename].append(record)
    catalog = []
    for i, (key, variants) in enumerate(sorted(groups.items(), key=lambda kv: (category(kv[0].split('/')[1]) != '測速與地圖', kv[0])), 1):
        variants.sort(key=lambda v: (v.get('width', 0) * v.get('height', 0)), reverse=True)
        item = {'id': f'A{i:03}', 'name': key, 'category': category(key.split('/')[1]), 'variants': variants}
        catalog.append(item)
    manifest = {'app': '神盾測速照相', 'package': 'tw.com.ainvest.outpack', 'version': '3.8.9', 'versionCode': 245,
                'date': '2026-11-10', 'sources': sources, 'groups': len(catalog), 'files': len(inventory),
                'formats': dict(Counter(x['format'] for x in inventory)), 'xmlTypes': dict(tags),
                'scope': 'All packaged drawable/mipmap files and recognizable standalone images in preserved base/ABI split APKs. Runtime-drawn text/numbers, remote assets, and encrypted unknown payloads are not claimed as extracted images.',
                'assetSignaturesNotImages': asset_signatures,
                'catalog': [{**c, 'variants': [{k: v for k, v in r.items() if k != 'preview'} for r in c['variants']]} for c in catalog]}
    write(OUT / 'manifest.json', json.dumps(manifest, ensure_ascii=False, indent=2))
    template = (ROOT / 'tools/templates/aegis_icons.html').read_text(encoding='utf-8')
    page = template.replace('__CATALOG__', json.dumps(catalog, ensure_ascii=False).replace('</', '<\\/'))
    page = page.replace('__SUMMARY__', f'{len(catalog)} 個資源名稱 · {len(inventory)} 個原始檔案 · 神盾 3.8.9')
    write(OUT / '挑選神盾圖示.html', page)
    # Contact sheets are quick overviews; numbered HTML remains authoritative for variants.
    featured = [x for x in catalog if x['name'].split('/')[-1].startswith(('cam_ico_type_', 'cam_type_'))]
    font = ImageFont.truetype('C:/Windows/Fonts/arial.ttf', 15)
    small = ImageFont.truetype('C:/Windows/Fonts/arial.ttf', 11)
    for offset in range(0, len(featured), 48):
        batch = featured[offset:offset + 48]
        sheet = Image.new('RGB', (1200, ((len(batch) + 7) // 8) * 160 + 50), '#f0f3f7')
        draw = ImageDraw.Draw(sheet)
        draw.text((20, 15), 'Aegis 3.8.9 - camera icons - original assets / catalog IDs', font=font, fill='#183050')
        for index, item in enumerate(batch):
            record = next(r for r in item['variants'] if r['format'] != 'xml')
            im = Image.open(OUT / record['original']).convert('RGBA')
            im.thumbnail((112, 100), Image.Resampling.LANCZOS)
            x, y = (index % 8) * 150, (index // 8) * 160 + 50
            draw.rectangle((x + 4, y + 2, x + 146, y + 157), fill='white')
            sheet.paste(im, (x + (150 - im.width) // 2, y + 6 + (100 - im.height) // 2), im)
            draw.text((x + 8, y + 109), item['id'], font=font, fill='#183050')
            label = item['name'].split('/')[-1]
            draw.text((x + 8, y + 131), label[:23], font=small, fill='#36455b')
        sheet.save(OUT / f'測速圖示總覽-{offset // 48 + 1}.png')
    write(OUT / 'README.txt', f'''神盾圖示挑選目錄（2026-11-10）
開啟「挑選神盾圖示.html」：可離線搜尋、分類、放大、切換解析度、勾選並複製編號。
共 {len(catalog)} 個資源名稱／{len(inventory)} 個原始檔案。測速圖示優先列出；「全部」包含背景、按鈕、套件圖示與圖片。
original/：APK 內原始檔案，未重繪或改色，所有密度／主題版本保留，含 Android 二進位 XML 及 nine-patch PNG。
decoded/：由本機 Android aapt2 讀出的 XML 結構與解析副本（非原始二進位）；動態／狀態／主題效果應在 Android 環境呈現。
previews/：可預覽向量的 SVG 示意，未知主題色使用中性色，不宣稱與裝置外觀完全一致。
manifest.json：編號、原路徑、大小、像素與 SHA256；來源 APK 版本 3.8.9/code245，base SHA256 {sources[0]['sha256']}。
範圍是已保存 APK 中的所有 drawable/mipmap 與可辨識獨立圖片；執行時繪製的數字／文字、未保存遠端圖像及加密未知負載不宣稱已提取。
目前只交付供選擇的圖示，尚未將任何圖示套入 CleverMap。
''')
    # Verify every selected source byte and inventory coverage against APKs, independently.
    verified = 0
    for apk in APKS:
        with zipfile.ZipFile(apk) as z:
            expected = {n for n in z.namelist() if not n.endswith('/') and
                        (n.startswith(('res/drawable', 'res/mipmap')) or Path(n).suffix.lower() in IMAGE_EXT)}
            actual = {r['path'] for r in inventory if r['apk'] == apk.name}
            assert expected <= actual, expected - actual
            for r in inventory:
                if r['apk'] == apk.name:
                    assert z.read(r['path']) == (OUT / r['original']).read_bytes()
                    verified += 1
    archive = ROOT / 'dist/CleverMap-神盾圖示目錄-20261110.zip'
    with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as z:
        for file in sorted(OUT.rglob('*')):
            if file.is_file():
                z.write(file, '神盾圖示目錄/' + file.relative_to(OUT).as_posix())
    with zipfile.ZipFile(archive) as z:
        assert z.testzip() is None
        for file in OUT.rglob('*'):
            if file.is_file():
                assert z.read('神盾圖示目錄/' + file.relative_to(OUT).as_posix()) == file.read_bytes()
    result = {'groups': len(catalog), 'files': len(inventory), 'originalByteChecks': verified,
              'formats': manifest['formats'], 'xmlTypes': dict(tags),
              'vectorPreviews': sum('derivedPreview' in x for x in inventory),
              'sourceCoveragePassed': True, 'zipByteParityPassed': True,
              'archive': str(archive), 'archiveSha256': sha(archive.read_bytes()),
              'archiveBytes': archive.stat().st_size, 'browserVerified': False}
    write(WORK / 'verification.json', json.dumps(result, ensure_ascii=False, indent=2))
    print(json.dumps(result, ensure_ascii=False))


if __name__ == '__main__':
    main()

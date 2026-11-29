"""Read-only Blytza APK artwork inventory and offline selection delivery."""
from pathlib import Path
from io import BytesIO
from collections import Counter, defaultdict
from concurrent.futures import ThreadPoolExecutor
import base64
import csv
import hashlib
import json
import re
import subprocess
import xml.etree.ElementTree as ET
import zipfile
from PIL import Image, ImageDraw, ImageFont
from catalog_aegis_icons import parse_tree, vector_svg

ROOT = Path(__file__).resolve().parents[1]
WORK = ROOT / 'work/blytza-icons'
OUT = ROOT / 'dist/blytza-icons-2026-11-15'
APKS = sorted((WORK / 'apks').glob('*.apk'))
AAPT = 'C:/Users/OrStudio/AppData/Local/Android/Sdk/build-tools/36.1.0/aapt2.exe'
EXTS = {'.png', '.jpg', '.jpeg', '.webp', '.gif', '.bmp', '.ico', '.svg', '.avif'}
LABELS = {
    'festerblitzer': '固定式測速照相', 'mobilerblitzer': '移動式測速照相',
    'blitzeranhanger': '拖車式測速照相', 'rotlichtblitzer': '闖紅燈照相',
    'sectioncontrol': '區間測速', 'abstandskontrolle': '車距執法',
    'polizeikontrolle': '警察臨檢', 'gefahrenstelle': '危險路段',
    'falscherichtung': '方向錯誤', 'warn_on': '警告開啟', 'warn_off': '警告關閉',
    'warnungen': '警告', 'blitz_icon': '閃電圖示', 'blitzerdaten': '測速資料',
    'fahrtmodus': '駕駛模式', 'hud_blue': '藍色方向箭頭',
    'ic_camera_alert': '相機警告', 'ic_no_entry': '禁止進入',
    'ic_heading_puck': '行進方向', 'ic_report_marker': '回報地圖標記',
    'ic_notif_speed': '速度通知', 'ic_overlay_warn': '懸浮警告',
    'ic_map_recenter': '地圖置中', 'ic_map_layers': '地圖圖層',
    'ic_map_download': '地圖下載', 'stealthmode': '隱藏模式',
}
LABELS['blitz_icon'] = 'Blytza 標誌'


def sha(data):
    return hashlib.sha256(data).hexdigest()


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data if isinstance(data, bytes) else data.encode('utf-8'))


def encoded(data, mime):
    return f'data:{mime};base64,' + base64.b64encode(data).decode()


def category(name):
    if name in LABELS or re.search(r'(camera|speed|warn|report|heading|map|mode_)', name):
        return '測速與地圖'
    if name.startswith(('$', 'abc_', 'mtrl_', 'm3_', 'common_', 'notification_',
                        'material_', 'design_', 'btn_', 'compat_', 'tooltip_', 'ic_mtrl_', 'ic_m3_')):
        return '套件與系統介面'
    return '其他介面與圖片'


def xml_dump(job):
    apk, name = job
    result = subprocess.run([AAPT, 'dump', 'xmltree', str(apk), '--file', name],
                            capture_output=True, encoding='utf-8', check=True)
    return (apk.name, name), result.stdout


def main():
    assert len(APKS) == 4, 'Expected base and all three installed splits'
    inventory, sources, unknown, xml_jobs = [], [], [], []
    expected = {}
    for apk in APKS:
        sources.append({'apk': apk.name, 'bytes': apk.stat().st_size, 'sha256': sha(apk.read_bytes())})
        expected[apk.name] = set()
        with zipfile.ZipFile(apk) as z:
            for name in sorted(z.namelist()):
                if name.endswith('/'):
                    continue
                raw, suffix = z.read(name), Path(name).suffix.lower()
                drawable = name.startswith(('res/drawable', 'res/mipmap'))
                image = suffix in EXTS
                animation = False
                if name.startswith(('assets/', 'res/raw/')):
                    if not image:
                        try:
                            Image.open(BytesIO(raw)).verify()
                            image = True
                        except (OSError, ValueError):
                            pass
                    if suffix == '.json':
                        obj = json.loads(raw)
                        animation = isinstance(obj, dict) and all(k in obj for k in ('v', 'layers', 'fr', 'w', 'h'))
                    if not (image or animation):
                        dest = f'supplementary/{apk.stem}/{name}'
                        write(OUT / dest, raw)
                        unknown.append({'apk': apk.name, 'path': name, 'original': dest,
                                        'bytes': len(raw), 'sha256': sha(raw), 'prefix': raw[:8].hex(),
                                        'status': '不明 IAP 封裝，未解碼' if raw.startswith(b'\x00IAP') else '非可辨識獨立圖像'})
                if not (drawable or image or animation):
                    continue
                expected[apk.name].add(name)
                dest = f'original/{apk.stem}/{name}'
                write(OUT / dest, raw)
                record = {'apk': apk.name, 'path': name, 'original': dest,
                          'bytes': len(raw), 'sha256': sha(raw), 'format': suffix[1:] or 'image'}
                if suffix == '.xml':
                    xml_jobs.append((apk, name))
                elif animation:
                    record.update(width=obj['w'], height=obj['h'], xmlType='Lottie 動畫',
                                  previewKind='Lottie 動畫原始 JSON；未轉成靜態圖示')
                else:
                    im = Image.open(BytesIO(raw))
                    im.load()
                    record.update(width=im.width, height=im.height, mode=im.mode)
                    preview = im.convert('RGBA')
                    preview.thumbnail((240, 150), Image.Resampling.LANCZOS)
                    buf = BytesIO()
                    preview.save(buf, 'PNG')
                    record.update(preview=encoded(buf.getvalue(), 'image/png'), previewKind='原圖縮圖')
                inventory.append(record)
    with ThreadPoolExecutor(max_workers=6) as pool:
        dumps = dict(pool.map(xml_dump, xml_jobs))
    types = Counter()
    for record in inventory:
        if record['format'] != 'xml':
            continue
        dump = dumps[record['apk'], record['path']]
        el = parse_tree(dump)
        assert el is not None
        types[el.tag] += 1
        decoded = f"decoded/{Path(record['apk']).stem}/{record['path']}"
        write(OUT / (decoded + '.txt'), dump)
        write(OUT / decoded, ET.tostring(el, encoding='unicode'))
        record.update(xmlType=el.tag, decoded=decoded, treeDump=decoded + '.txt',
                      previewKind='Android 狀態／形狀／動畫資源；查看結構與原檔')
        if el.tag == 'vector':
            try:
                svg = vector_svg(el)
                path = f"previews/{Path(record['apk']).stem}/{record['path']}.svg"
                write(OUT / path, svg)
                record.update(preview=encoded(svg, 'image/svg+xml'), derivedPreview=path,
                              previewKind='向量示意；保留字面顏色，未解析主題色採中性色')
            except ValueError as error:
                record['previewKind'] = '保留原始向量；需 Android 呈現：' + str(error)
    groups = defaultdict(list)
    for r in inventory:
        name = Path(r['path']).stem
        typ = 'mipmap' if r['path'].startswith('res/mipmap') else 'drawable' if r['path'].startswith('res/drawable') else 'animation' if r['format'] == 'json' else 'image'
        groups[typ + '/' + name].append(r)
    ordered = sorted(groups.items(), key=lambda x: (
        category(x[0].split('/')[-1]) != '測速與地圖',
        x[0].split('/')[-1] not in LABELS, x[0]))
    catalog = []
    for i, (name, variants) in enumerate(ordered, 1):
        variants.sort(key=lambda r: (bool(r.get('preview')), r.get('width', 0) * r.get('height', 0)), reverse=True)
        stem = name.split('/')[-1]
        catalog.append({'id': f'B{i:03}', 'name': name, 'label': LABELS.get(stem, ''),
                        'category': category(stem), 'variants': variants})
    manifest = {'app': 'Blytza', 'package': 'com.jamworks.blitzer.speedcamera',
                'version': '1.01', 'versionCode': 427385, 'date': '2026-11-15 Asia/Taipei',
                'device': 'Nothing A142', 'sources': sources, 'groups': len(catalog), 'files': len(inventory),
                'formats': dict(Counter(r['format'] for r in inventory)), 'xmlTypes': dict(types),
                'scope': 'All drawable/mipmap files and recognizable standalone images plus Lottie JSON in all four installed APKs. Runtime-drawn and remote assets are outside this extraction. Unknown IAP blobs are preserved without claiming image decoding. Chinese labels are filename-based selection aids, not enforcement equivalence.',
                'supplementary': unknown,
                'catalog': [{**c, 'variants': [{k: v for k, v in r.items() if k != 'preview'} for r in c['variants']]} for c in catalog]}
    write(OUT / 'manifest.json', json.dumps(manifest, ensure_ascii=False, indent=2))
    write(WORK / 'catalog-with-previews.json', json.dumps(catalog, ensure_ascii=False))
    template = (ROOT / 'tools/templates/aegis_icons.html').read_text(encoding='utf-8')
    template = template.replace('神盾', 'Blytza').replace('aegis-icons-3.8.9-v1', 'blytza-icons-1.01-427385-v1')
    template = template.replace('例如 cam、avg、A001', '例如 固定式、區間、camera、B001')
    template = template.replace("c.id+' '+c.name+' '+", "c.id+' '+c.name+' '+c.label+' '+")
    template = template.replace('${esc(c.name)}</h2>', '${esc(c.label||c.name)}</h2><p class="note">${esc(c.name)}</p>')
    template = template.replace("`${c.id}  ${c.name}`", "`${c.id}  ${c.label}  ${c.name}`")
    template = template.replace('<option value="xml">Android XML 資源</option>', '<option value="xml">Android XML 資源</option><option value="json">Lottie 動畫原檔</option>')
    template = template.replace("v.format==='xml'", "v.format===$('kind').value")
    template = template.replace('向量預覽採中性主題色。', '向量預覽保留字面顏色；未解析主題色採中性色。8 份 Lottie 動畫 JSON 與不明 IAP 封裝另有保存，不宣稱均已轉成圖片。中文名稱依原檔名輔助挑選。')
    page = template.replace('__CATALOG__', json.dumps(catalog, ensure_ascii=False).replace('</', '<\\/'))
    page = page.replace('__SUMMARY__', f'{len(catalog)} 個資源名稱 · {len(inventory)} 個原始檔案 · Blytza 1.01')
    write(OUT / '挑選Blytza圖示.html', page)
    with (OUT / '圖示索引.csv').open('w', encoding='utf-8-sig', newline='') as f:
        w = csv.writer(f)
        w.writerow(['編號', '中文輔助名稱', '資源名稱', '分類', '來源APK', '原始路徑', 'SHA256'])
        for c in catalog:
            for r in c['variants']:
                w.writerow([c['id'], c['label'], c['name'], c['category'], r['apk'], r['path'], r['sha256']])
    # High-resolution original artwork overview, with catalog IDs shared by the gallery.
    featured = [c for c in catalog if c['category'] == '測速與地圖' and any(r['format'] in ('png', 'webp', 'jpg') for r in c['variants'])]
    font = ImageFont.truetype('C:/Windows/Fonts/msjh.ttc', 20)
    small = ImageFont.truetype('C:/Windows/Fonts/arial.ttf', 13)
    for offset in range(0, len(featured), 36):
        batch = featured[offset:offset + 36]
        sheet = Image.new('RGB', (1440, ((len(batch) + 5) // 6) * 210 + 70), '#edf2f7')
        d = ImageDraw.Draw(sheet)
        d.text((24, 20), 'Blytza 1.01｜測速與地圖圖示｜編號對應挑選目錄', font=font, fill='#183050')
        for i, c in enumerate(batch):
            r = next(r for r in c['variants'] if r['format'] in ('png', 'webp', 'jpg'))
            im = Image.open(OUT / r['original']).convert('RGBA')
            im.thumbnail((180, 130), Image.Resampling.LANCZOS)
            x, y = i % 6 * 240, i // 6 * 210 + 65
            d.rounded_rectangle((x + 5, y + 4, x + 235, y + 203), radius=10, fill='white')
            # White artwork is visible against a dark sample background; the asset stays unchanged.
            opaque = [p for p in im.getdata() if p[3] > 128]
            if opaque and sum(sum(p[:3]) / 3 for p in opaque) / len(opaque) > 220:
                d.rounded_rectangle((x + 18, y + 6, x + 222, y + 141), radius=8, fill='#24354a')
            sheet.paste(im, (x + (240 - im.width) // 2, y + 8 + (130 - im.height) // 2), im)
            d.text((x + 12, y + 143), c['id'] + ' ' + c['label'], font=font, fill='#183050')
            d.text((x + 12, y + 177), c['name'].split('/')[-1][:29], font=small, fill='#415974')
        sheet.save(OUT / f'測速圖示總覽-{offset // 36 + 1}.png')
    preview_count = sum(bool(r.get('preview')) for r in inventory)
    write(OUT / 'README.txt', f'''Blytza 圖示挑選目錄（2026-11-15）
開啟「挑選Blytza圖示.html」：離線搜尋、分類、深淺底、放大、切換版本、勾選並複製編號。
Blytza 1.01/code427385，com.jamworks.blitzer.speedcamera，Nothing A142 已安裝 base 與全部三個 split，只讀擷取。
{len(catalog)} 個資源名稱／{len(inventory)} 個原始圖像與 drawable/mipmap/動畫檔；{preview_count} 份具有圖片或向量預覽。
original/ 原始位元組保留；decoded/ Android XML 解析結構；previews/ SVG 示意，未解析主題色採中性色。
supplementary/ 保留其他 assets/raw，包括不明 IAP 封裝，未宣稱已解碼；8 份 Lottie 動畫 JSON 原檔已列入目錄，未轉成靜態圖。
manifest.json 和 CSV 提供編號、原始路徑、尺寸、版本與 SHA256。
中文輔助名稱依檔名翻譯，並不表示可直接對應臺灣的執法分類。
涵蓋這台設備所安裝套件內可辨識圖像；執行時繪製、遠端或未解碼封裝內容不宣稱已提取為圖片。
尚未將圖示套用至 CleverMap。沒有啟動 Blytza 或讀取帳戶、位置歷史、私人資料，沒有安裝或修改設備設定。
''')
    verified = supplementary_verified = 0
    for apk in APKS:
        with zipfile.ZipFile(apk) as z:
            actual = {r['path'] for r in inventory if r['apk'] == apk.name}
            assert actual == expected[apk.name]
            required = {n for n in z.namelist() if not n.endswith('/') and (n.startswith(('res/drawable', 'res/mipmap')) or Path(n).suffix.lower() in EXTS)}
            assert required <= actual
            for r in inventory + unknown:
                if r['apk'] == apk.name:
                    assert z.read(r['path']) == (OUT / r['original']).read_bytes()
                    if r in inventory:
                        verified += 1
                    else:
                        supplementary_verified += 1
    archive = ROOT / 'dist/CleverMap-Blytza圖示目錄-20261115.zip'
    with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as z:
        for f in sorted(OUT.rglob('*')):
            if f.is_file():
                z.write(f, 'Blytza圖示目錄/' + f.relative_to(OUT).as_posix())
    with zipfile.ZipFile(archive) as z:
        assert z.testzip() is None
        for f in OUT.rglob('*'):
            if f.is_file():
                assert z.read('Blytza圖示目錄/' + f.relative_to(OUT).as_posix()) == f.read_bytes()
    result = {'date': '2026-11-15 Asia/Taipei', 'sources': sources, 'groups': len(catalog), 'files': len(inventory),
              'originalByteChecks': verified, 'supplementaryByteChecks': supplementary_verified,
              'previewFiles': preview_count, 'previewGroups': sum(any(r.get('preview') for r in c['variants']) for c in catalog),
              'formats': manifest['formats'], 'xmlTypes': dict(types), 'featuredRasterIcons': len(featured),
              'unknownIapBlobs': sum(x['status'].startswith('不明') for x in unknown),
              'sourceCoveragePassed': True, 'zipByteParityPassed': True,
              'archive': str(archive), 'archiveSha256': sha(archive.read_bytes()), 'archiveBytes': archive.stat().st_size,
              'browserVerified': False}
    write(WORK / 'verification.json', json.dumps(result, ensure_ascii=False, indent=2))
    print(json.dumps(result, ensure_ascii=False))


if __name__ == '__main__':
    main()

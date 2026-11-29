"""Bounded phase6 evidence delivery; never rewrites earlier delivery folders."""
from pathlib import Path
import collections,hashlib,html,json,shutil,zipfile
R=Path(__file__).resolve().parents[1];B=R/'work/height-publication-phase6-20261118';D=R/'dist/height-publication-evidence-20261118';D.mkdir(exist_ok=True)
def load(p):return json.loads(p.read_text(encoding='utf-8-sig'))
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def copy(src,rel):
 p=D/rel;p.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(src,p)
offset=load(B/'associations/offset_robustness.json');ground=load(B/'dtm-reference/ground-comparison-2026.json');cross=load(B/'cross-format/verified-summary.json');assoc=load(B/'associations-raw-checked.json');app=load(B/'app-unchanged.json')
assert assoc['schema']==2 and assoc['modelAttributesComparedToRaw'] and assoc['geometricAssociations']==4 and assoc['physicalBindingsConfirmed']==0
assert len(cross['targets'])==4 and cross['matchingFeatureOccurrences']==20 and cross['downloadedGLBs']==68
assert (B/'associations/road_height_associations_frozen.py').read_bytes()==(R/'dist/height-road-evidence-20261118/tools/road_height_associations.py').read_bytes()
assert load(B/'publication/live-layer.json')==load(R/'work/height-evidence-phase5-20261118/model/layer-before.json')
matrix=[]
for row in offset:
 joint=[v for v in row['variants'] if v['variant'].startswith('source+camera')];camera=[v for v in row['variants'] if v['variant'].startswith('camera-only')]
 assert len(joint)==len(camera)==16
 matrix.append(dict(camera=row['camera'],areaID=row['originalArea'],jointCounts=dict(collections.Counter(v['outcome'] for v in joint)),cameraOnlyEndpointCounts=dict(collections.Counter(v['outcome'] for v in camera))))
facts=dict(schema=1,phase=6,date='2026-11-18',app=app,analysisToolSchema=2,tests=dict(existingGeometry=9,newRawIntegrity=6,total=15),
 currentLayerMatchesPhase5=True,declaredVertical='EPSG:5773 EGM96 height',actualPublishedVerticalDatumVerified=False,
 ground2026Comparison=ground['modelMinusTerrain'],groundComparisonIsAccuracyCertificate=False,
 crossFormat=dict(downloadedGLBs=68,matchingFeatureOccurrences=20,maxAbsoluteHeightExtremaDifferenceMeters=cross['maxAbsoluteHeightExtremaDifferenceMeters'],physicalDatumVerified=False),
 offsetSummary=matrix,physicalBindingsConfirmed=0,heightExclusionEnabled=False,allUncertaintyKeepsReminders=True)
(B/'phase6-summary.json').write_text(json.dumps(facts,ensure_ascii=False,indent=2),encoding='utf-8')
manifest=load(B/'cross-format/download-manifest.json');manifest['replay_commands']=['python work/height-publication-phase6-20261118/download_four_glb.py','python work/height-publication-phase6-20261118/verify_cross_format.py'];manifest['note']='68 public GLBs downloaded by main with verified CA/hostname; receipts include URL, size, SHA. Downloader reuses existing files; verifier checks hashes and rejects unsupported transforms.'
(B/'cross-format/download-manifest.json').write_text(json.dumps(manifest,indent=2),encoding='utf-8')
copy(R/'docs/research/height-publication-validation-20261118.md','report.md')
for rel in ['phase6-summary.json','app-unchanged.json','associations-raw-checked.json','associations/offset_robustness.json','dtm-reference/ground-comparison.json','dtm-reference/ground-comparison-2026.json','cross-format/verified-summary.json','cross-format/download-receipts.json','publication/manifest.json','publication/vendor-manifest.json','phase6-live-manifest.json']:
 copy(B/rel,Path('evidence')/rel)
copy(R/'tools/road_height_associations.py','tools/road_height_associations.py')
status={'RETAINED':'保留唯一對應','LOST':'失去唯一性','CHANGED':'改成其他道路','ENDPOINT_PASS':'僅通過終點距離','INVALID_SOURCE_PATH':'超出路徑防護'}
def table(row,prefix):
 vv=[v for v in row['variants'] if v['variant'].startswith(prefix)];cells=[]
 for v in vv:
  color='#184c40' if v['outcome']=='RETAINED' else ('#593d20' if v['outcome'] in ['LOST','INVALID_SOURCE_PATH'] else '#294155')
  cells.append('<tr><td>'+html.escape(v['variant'].replace(prefix,'').strip())+'</td><td style="background:'+color+'">'+status.get(v['outcome'],v['outcome'])+'</td></tr>')
 return '<table><thead><tr><th>偏移方向與距離</th><th>結果</th></tr></thead><tbody>'+''.join(cells)+'</tbody></table>'
cards=''.join('<article><h2>'+html.escape(r['camera'])+'</h2><p>'+html.escape(r['originalArea'])+'</p><details open><summary>相機與來源路徑共同偏移</summary>'+table(r,'source+camera')+'</details><details><summary>僅移動相機：只檢查終點距離</summary>'+table(r,'camera-only')+'</details></article>' for r in offset)
page='''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>高程發布與四筆相機驗證</title><style>body{margin:0;background:#101b26;color:#e7edf2;font:16px/1.65 system-ui}main{max-width:1400px;margin:auto;padding:28px}a{color:#8bd8ff}h1{font-size:30px}h2{font-size:19px}p{max-width:980px}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(280px,1fr));gap:16px}article{border:1px solid #41566a;border-radius:12px;padding:18px;background:#192838}article p{font-size:12px;overflow-wrap:anywhere}table{width:100%;border-collapse:collapse;font-size:13px}td,th{text-align:left;padding:7px;border-bottom:1px solid #41566a}summary{cursor:pointer;margin:16px 0}.notice{padding:18px;border-left:4px solid #ffc26a;background:#302b23}footer{margin-top:25px}</style><main><h1>高程發布與四筆相機驗證</h1><p>2026-11-18 · 第六階段 · 應用程式維持 0.11.2/code84</p><p class="notice">四筆仍是幾何候選，實體道路綁定為零。高程基準未確認時繼續提醒；沒有啟用橋上／橋下排除。</p><p>68 個公開 GLB 的四個道路身分，20 個出現位置與 I3S 原始屬性及高度極值數值相符。2026 年版 TWVD2001 地形的 75 點對照 RMS 為 0.170m；這不是道路精度保證或設備校正。</p><p>以下偏移是假設情境，不是實際定位誤差分布。共同偏移的 64 種情境中，45 種保留原唯一對應，19 種失去唯一性；其中兩筆在 1m 偏移已失去唯一性。</p><p><a href="report.md">完整研究報告</a> · <a href="evidence/phase6-summary.json">結果 JSON</a> · <a href="source-evidence.zip">可重跑證據包</a> · <a href="README.md">重跑方法</a></p><div class="grid">'''+cards+'''</div><footer>證據邊界：兩種發布格式可能共用來源。數值一致不等於物理高程基準正確；本輪沒有手機或實路驗收。</footer></main></html>'''
(D/'index.html').write_text(page,encoding='utf-8')
readme='''# 第六階段證據包

開啟 index.html 查看四筆偏移矩陣，report.md 為完整結論。此交付更新離線分析工具，手機仍為 code84，未知情況全部保留提醒。

將 source-evidence.zip 解壓到新的資料夾，保持內部相對路徑。分析、測試與數值覆核只需 Python 標準函式庫，不需要下載資料或安裝手機程式。

```text
python work/height-evidence-phase5-20261118/test_associations.py
python work/height-publication-phase6-20261118/test_raw_integrity.py
python tools/road_height_associations.py --model work/height-evidence-phase5-20261118/model --cameras work/height-evidence-phase5-20261118/provider/aegis-nearby-current.json --output replay-associations.json
python work/height-publication-phase6-20261118/verify_cross_format.py
python work/height-publication-phase6-20261118/compare_ground_reference.py --archive work/height-publication-phase6-20261118/dtm-reference/taipei20m-2026.zip --output replay-ground-2026.json
```

verify_app_unchanged.py 是原工作區驗證，另需原 code84 交付 APK/來源包；沒有將 APK 放入本證據包。全部第三方原始來源以 URL＋SHA 保存，未附整份 PDF/供應商程式/研究用依賴。

偏移腳本採第五階段凍結分析器，防止將輸入核對修正混入對應敏感度比較。新分析器以原始屬性逐項核對，仍不負責認證物理高程。
'''
(D/'README.md').write_text(readme,encoding='utf-8')
files={}
def add(p):files[p.relative_to(R).as_posix()]=p
for p in [R/'tools/road_height_associations.py',R/'tools/verify_road_height_identity.py',R/'dist/height-road-evidence-20261118/tools/road_height_associations.py',R/'work/height-evidence-phase5-20261118/test_associations.py',R/'work/height-evidence-phase5-20261118/provider/aegis-nearby-current.json',R/'work/height-datum-fusion-20261118/inputs/model/tileset.json']:add(p)
for p in (R/'work/height-evidence-phase5-20261118/model').iterdir():
 if p.is_file() and p.suffix in ['.json','.bin']:add(p)
for rel in ['test_raw_integrity.py','verify_cross_format.py','compare_ground_reference.py','download_four_glb.py','phase6-summary.json','app-unchanged.json','associations-raw-checked.json','existing-nine-tests.log','raw-integrity-tests.log','phase6-live-manifest.json']:
 add(B/rel)
for folder in ['associations','cross-format','dtm-reference']:
 for p in (B/folder).rglob('*'):
  if p.is_file() and p.suffix in ['.bin','.glb','.zip','.csv','.json','.py','.log'] and p.name not in ['audit_four.py','audit-results.json','audit-precorrection-invalid.json']:add(p)
for rel in ['publication/manifest.json','publication/vendor-manifest.json','publication/live-layer.json','publication/live-layer.json.response.gz']:add(B/rel)
with zipfile.ZipFile(D/'source-evidence.zip','w',zipfile.ZIP_DEFLATED) as z:
 for name,p in sorted(files.items()):z.write(p,name)
with zipfile.ZipFile(D/'source-evidence.zip') as z:assert z.testzip() is None
delivery={p.relative_to(D).as_posix():dict(sha256=sha(p),bytes=p.stat().st_size) for p in D.rglob('*') if p.is_file() and p.name!='SHA256SUMS.json'}
(D/'SHA256SUMS.json').write_text(json.dumps(delivery,indent=2),encoding='utf-8')
summary=dict(delivery=D.relative_to(R).as_posix(),archiveSha256=sha(D/'source-evidence.zip'),archiveBytes=(D/'source-evidence.zip').stat().st_size,archiveEntries=len(files),files=len(delivery))
(B/'package-result.json').write_text(json.dumps(summary,indent=2),encoding='utf-8');print(json.dumps(summary))

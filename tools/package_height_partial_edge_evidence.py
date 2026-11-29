from pathlib import Path
import hashlib,html,json,shutil,zipfile
R=Path(__file__).resolve().parents[1];B=R/'work/height-evidence-phase7-20261118';D=R/'dist/height-partial-edge-evidence-20261118';D.mkdir(exist_ok=True)
def load(p):return json.loads(p.read_text(encoding='utf-8-sig'))
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def cp(p,name):
 q=D/name;q.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(p,q)
fixed=load(B/'repaired-offsets.json');assert fixed['appPreservationVerified'] and fixed['appFilesByteEqual84']==127 and not fixed['heightExclusionEnabled'];assert fixed['toolSha256']==sha(R/'tools/road_height_associations.py')
assert fixed['baselineAssociationsAfter']==5 and fixed['physicalBindingsConfirmed']==0
cp(R/'docs/research/height-partial-edge-truth-20261118.md','report.md')
for rel in ['repaired-offsets.json','associations-schema4.json','partial-edge-audit.json','bottleneck-analysis.json','network-manifest.json','datum/verified-parameters.json','truth/public-source-comparison.json','existing-nine-tests.log','raw-integrity-six-tests.log','diagnostics-tests.log','partial-edge-tests.log']:
 cp(B/rel,Path('evidence')/rel)
for p in (B/'figures').glob('*.svg'):cp(p,Path('figures')/p.name)
cp(R/'tools/road_height_associations.py','tools/road_height_associations.py')
cards=''
for id in ['A10212115856','A30300004800']:
 cards+=f'<article><h2>{id}</h2><p>完整共邊比對漏掉了切分邊；修正後，原本失敗的 1m 偏移仍回到原候選。</p><a href="figures/{id}.svg"><img src="figures/{id}.svg" alt="{id} 原始道路接縫與部分共邊"/></a></article>'
page='''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>道路接縫修正與真值查核</title><style>body{margin:0;background:#111c28;color:#e4edf4;font:16px/1.7 system-ui}main{max-width:1400px;margin:auto;padding:28px}a{color:#8edaff}h1{font-size:30px}.note{border-left:4px solid #ffd18d;padding:16px;background:#332e25}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(340px,1fr));gap:20px}article{padding:16px;background:#1b2b3c;border:1px solid #42617a;border-radius:12px}img{width:100%;height:auto}p{max-width:1000px}h2{font-size:20px}</style><main><h1>道路接縫修正與真值查核</h1><p>第七階段 · 2026-11-18 · 本輪更新離線分析工具，應用程式仍為 0.11.2/code84</p><p class="note">1m 偏移失敗已查明含有分析器漏接原因。這次修正不能證明實際高程基準或相機監測車道；不確定時仍保留提醒，高度排除關閉。</p><p>兩個失敗案例都恢復原幾何候選。64 種共同偏移情境由 45→49 種保留，仍有 15 種不通過；29 項測試通過。未偏移基線由四個幾何候選增為五個，實體綁定仍為零。</p><p>官方資料可佐證 A303 附近的「市民大道三段214號前」東向40點位；A102 尚無唯一官方相機對應。I3S 實際垂直轉換設定及獨立橋上／橋下測量真值仍未取得。</p><p><a href="report.md">完整研究報告</a> · <a href="source-evidence.zip">可重跑證據包</a> · <a href="evidence/repaired-offsets.json">64種偏移前後比較</a> · <a href="README.md">重跑方式</a></p><div class="grid">'''+cards+'</div></main></html>'
(D/'index.html').write_text(page,encoding='utf-8')
(D/'README.md').write_text('''# 部分共邊修正與真值查核

開啟 index.html 查看兩處接縫，report.md 為完整結論。綠線是實際三維重疊的切分邊；紅色是舊圖在窄範圍內不可用的繞行面。這是模型圖，不是實測高度或街景。

解壓 source-evidence.zip 至新資料夾，保留內部相對路徑。以下核心覆核僅需 Python 標準函式庫，無需連線或手機：

```text
python work/height-evidence-phase5-20261118/test_associations.py
python work/height-publication-phase6-20261118/test_raw_integrity.py
python work/height-evidence-phase7-20261118/test_diagnostics.py
python work/height-evidence-phase7-20261118/test_partial_edges.py
python work/height-evidence-phase7-20261118/verify_repaired_offsets.py --geometry-only
python work/height-evidence-phase7-20261118/trace_offsets.py
python work/height-evidence-phase7-20261118/audit_partial_edges.py
```

前四步共 29 項測試。第五步重跑 64 種幾何情境，--geometry-only 明確跳過原工作區 code84 APK/來源保存檢查；不能把該次重跑當作手機或 APK 驗收。正式工作區的127檔來源／APK保存結果另記於 repaired-offsets.json。

保留部分共邊關閉的研究呼叫，可重現先前1m失敗；預設分析器使用修正圖。沒有放寬匹配半徑。公開官方PDF、NPA CSV、發布metadata與URL/SHA隨包保存；OGC標準與供應商完整PDF僅保存來源連結與雜湊。本包不包含帳戶、私有路線、手機偏好設定或APK。
''',encoding='utf-8')
files={}
def add(p):files[p.relative_to(R).as_posix()]=p
for p in [R/'tools/road_height_associations.py',R/'dist/height-road-evidence-20261118/tools/road_height_associations.py',R/'work/height-evidence-phase5-20261118/test_associations.py',R/'work/height-evidence-phase5-20261118/provider/aegis-nearby-current.json',R/'work/height-publication-phase6-20261118/test_raw_integrity.py',R/'work/height-publication-phase6-20261118/associations-raw-checked.json',R/'work/height-publication-phase6-20261118/associations/offset_robustness.json']:add(p)
for p in (R/'work/height-evidence-phase5-20261118/model').iterdir():
 if p.is_file() and p.suffix in ['.json','.bin']:add(p)
for name in ['before-road_height_associations.py','trace_offsets.py','bottleneck_analysis.py','audit_partial_edges.py','render_bottlenecks.py','test_diagnostics.py','test_partial_edges.py','verify_repaired_offsets.py','verify_parameters.py','fetch_public_evidence.py','offset-trace.json','bottleneck-analysis.json','partial-edge-audit.json','repaired-offsets.json','associations-schema3.json','associations-schema4.json','network-manifest.json','partial-edge-task.json','existing-nine-tests.log','raw-integrity-six-tests.log','diagnostics-tests.log','partial-edge-tests.log']:
 add(B/name)
for name in ['datum/verified-parameters.json','datum/live-i3s-layer.json','truth/current-npa.csv','truth/current-speed-list.pdf','truth/public-source-comparison.json']:
 add(B/name)
for p in (B/'figures').glob('*.svg'):add(p)
with zipfile.ZipFile(D/'source-evidence.zip','w',zipfile.ZIP_DEFLATED) as z:
 for name,p in sorted(files.items()):z.write(p,name)
with zipfile.ZipFile(D/'source-evidence.zip') as z:assert z.testzip() is None
manifest={p.relative_to(D).as_posix():dict(bytes=p.stat().st_size,sha256=sha(p)) for p in D.rglob('*') if p.is_file() and p.name!='SHA256SUMS.json'}
(D/'SHA256SUMS.json').write_text(json.dumps(manifest,indent=2),encoding='utf-8')
summary=dict(delivery=D.relative_to(R).as_posix(),archiveSha256=sha(D/'source-evidence.zip'),archiveEntries=len(files),archiveBytes=(D/'source-evidence.zip').stat().st_size,files=len(manifest))
(B/'package-result.json').write_text(json.dumps(summary,indent=2),encoding='utf-8');print(json.dumps(summary))

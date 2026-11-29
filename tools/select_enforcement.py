"""Select reviewed latest distributions, without mixing superseded snapshots."""
import json, re
from pathlib import Path

root = Path('work/sources-v0.3')
selections = {
 'taipei-tech': (135957,0), 'taoyuan-tech': (178168,0),
 'taichung-tech': (170673,0), 'taichung-section': (172725,0),
 'ntpc-section': (126156,0), 'keelung-tech': (178159,0), 'keelung-section': (178159,1),
 'hsinchu-section': (172950,0), 'nantou-section': (171261,3),
 'penghu-tech': (172940,0), 'pingtung-tech': (159972,0),
 'kaohsiung-tech': (176561,2), 'kaohsiung-pedestrian': (176555,1),
 'kaohsiung-parking': (176553,1), 'kaohsiung-vehicle': (176551,1), 'kaohsiung-section': (176559,0)
}
lines, manifest = [], []
for key, (id, index) in selections.items():
    probe = json.loads((root/f'{id}-probe.json').read_text(encoding='utf-8'))
    resource = probe['resources'][index]
    assert 'file' in resource
    lines.append('\t'.join([key,resource['file'],resource['url'],probe['modified']]))
    manifest.append(dict(key=key,dataset=id,title=probe['name'],modified=probe['modified'],**resource))
(root/'selected.tsv').write_text('\n'.join(lines)+'\n',encoding='utf-8')
(root/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print('\n'.join(f"{s['key']}: {s['description']}" for s in manifest))

"""Preserve official metadata and raw resources for adapter review."""
import concurrent.futures, hashlib, json, ssl, urllib.request
from pathlib import Path

OUT = Path('work/sources-v0.3')
OUT.mkdir(parents=True, exist_ok=True)
CTX = ssl.create_default_context()
CTX.verify_flags &= ~ssl.VERIFY_X509_STRICT

def fetch(url):
    req = urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0 (Android; CleverMap/0.3)'})
    with urllib.request.urlopen(req, context=CTX, timeout=30) as response:
        return response.read(8 * 1024 * 1024)

def probe(id):
    try:
        raw = fetch(f'https://data.gov.tw/api/v2/rest/dataset/{id}')
        (OUT / f'{id}-metadata.json').write_bytes(raw)
        result = json.loads(raw)['result']
        report = {'id': id, 'name': result.get('title'), 'modified': result.get('modifiedDate'), 'resources': []}
        for i, d in enumerate(result.get('distribution', [])):
            if d.get('resourceFormat', '').upper() != 'CSV': continue
            url = d['resourceDownloadUrl']
            item = {'url': url, 'description': d.get('resourceDescription')}
            try:
                content = fetch(url)
                (OUT / f'{id}-{i}.csv').write_bytes(content)
                item.update(file=f'{id}-{i}.csv', sha256=hashlib.sha256(content).hexdigest(), preview=content[:1400].decode('utf-8-sig', errors='replace'))
            except Exception as error: item['error'] = str(error)
            report['resources'].append(item)
        (OUT / f'{id}-probe.json').write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding='utf-8')
        return report
    except Exception as error: return {'id': id, 'error': str(error)}

if __name__ == '__main__':
    import sys
    with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
        for result in pool.map(probe, map(int, sys.argv[1:])):
            print(json.dumps(result, ensure_ascii=False))

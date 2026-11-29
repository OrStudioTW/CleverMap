"""Read two official public data sources into research evidence, without touching shipped assets."""
from pathlib import Path
import urllib.request, csv, io, json, hashlib
out=Path(__file__).resolve().parents[1]/'work/route-enhancements/research-20261109/public-data'
out.mkdir(parents=True,exist_ok=True)
sources={
 'tainan-noise.csv':'https://data.tainan.gov.tw/File/ResourceCsvDownload/aee8d509-ede0-40b2-b66f-3dc312bd05f2',
 'changhua-noise.csv':'https://www.chepb.gov.tw/opendata/%E5%BD%B0%E5%8C%96%E7%B8%A3%E5%9B%BA%E5%AE%9A%E5%BC%8F%E8%81%B2%E9%9F%B3%E7%85%A7%E7%9B%B8%E8%A8%AD%E7%BD%AE%E9%BB%9E.csv'}
results=[]
for name,url in sources.items():
    try:
        with urllib.request.urlopen(urllib.request.Request(url,headers={'User-Agent':'Mozilla/5.0'}),timeout=25) as r:
            data=r.read(4000000); content_type=r.headers.get('Content-Type'); final=r.url
        if 'html' in (content_type or ''): raise ValueError('HTML instead of dataset')
        (out/name).write_bytes(data)
        text=None
        for encoding in ['utf-8-sig','cp950']:
            try: text=data.decode(encoding);break
            except UnicodeDecodeError:pass
        rows=list(csv.DictReader(io.StringIO(text or '')))
        result=dict(name=name,url=url,finalUrl=final,contentType=content_type,sha256=hashlib.sha256(data).hexdigest(),bytes=len(data),
                    rows=len(rows),fields=list(rows[0]) if rows else [],anpingMatches=[r for r in rows if '安平路' in str(r)],sample=rows[:2])
    except Exception as error: result=dict(name=name,url=url,error=str(error))
    results.append(result)
    print(json.dumps(result,ensure_ascii=False))
(out/'fetch-results-online.json').write_text(json.dumps(results,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')

"""Audit the preserved official interval CSV without changing any product data."""
from pathlib import Path
import argparse
import csv
import hashlib
import io
import json
import re

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--csv', type=Path, default=Path('data/enforcement/2026-11-08/126156-0.csv'))
parser.add_argument('--output', type=Path, default=Path('work/route-enhancements/feasibility-v1/interval-data-audit.json'))
args = parser.parse_args()
raw = args.csv.read_bytes()
rows = list(csv.DictReader(io.StringIO(raw.decode('utf-8-sig'))))
records = []
for row in rows:
    sizes = [len(row[key].split()) for key in ['start latitude', 'start longitude', 'end latitude', 'end longitude']]
    if len(set(sizes)) != 1:
        raise ValueError(f"Unpaired coordinates in row {row['seqno']}")
    lengths = re.findall(r'([0-9]+(?:\.[0-9]+)?)\s*公尺', row['length'])
    records.append(dict(seqno=row['seqno'], location=row['location'], direction=row['direct'],
                        pairCount=sizes[0], lengthCount=len(lengths), publishedLengthsMeters=list(map(float, lengths)),
                        lengthText=row['length'], item=row['item'], ambiguousWithoutDirectionBinding=sizes[0] > 1))
result = dict(source=args.csv.name, sha256=hashlib.sha256(raw).hexdigest(), rows=len(rows),
              endpointPairs=sum(row['pairCount'] for row in records),
              rowsWithMultiplePairs=sum(row['pairCount'] > 1 for row in records),
              pairAndLengthCountMismatch=[row['seqno'] for row in records if row['pairCount'] != row['lengthCount']],
              records=records, roadGeometryProvided=False, snapshotDate='2026-11-08')
args.output.parent.mkdir(parents=True, exist_ok=True)
args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
print(json.dumps({key: value for key, value in result.items() if key != 'records'}, ensure_ascii=False))

"""Attach source identity checks to the five existing geometry hints."""
import argparse
import gzip
import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / 'work/height-runtime-20261118/export/road-height-model.json.gz'
PROVIDER = ROOT / 'work/height-evidence-phase5-20261118/provider/aegis-nearby-current.json'
ASSOCIATIONS = ROOT / 'work/height-evidence-phase7-20261118/associations-schema4.json'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', type=Path)
    output = parser.parse_args().output
    base = BASE.read_bytes()
    assert hashlib.sha256(base).hexdigest() == '982030e5dd98513fb4ef5e429a0efdbe05b8f6679ba404ce3937eed662d32716'
    model = json.loads(gzip.decompress(base))
    provider = json.loads(PROVIDER.read_bytes())
    associations = json.loads(ASSOCIATIONS.read_bytes())
    assert associations['sourceFileSha256'] == hashlib.sha256(PROVIDER.read_bytes()).hexdigest()
    assert model['modelVersion'] == associations['serviceVersion']
    rows = {row['a']: row for row in provider['rows']}
    records = {row['id']: row for row in associations['records']}
    for hint in model['bindings']:
        source, record = rows[hint['cameraId']], records[hint['cameraId']]
        assert record['association'] == hint['areaId'] and not hint['physicalVerified']
        assert (hint['latitude'], hint['longitude']) == (float(source['g']), float(source['f']))
        fingerprint = json.dumps({key: source.get(key) for key in ['a', 'd', 'f', 'g', 'h', 'j', 'm']},
                                 sort_keys=True, separators=(',', ':')).encode()
        assert hashlib.sha256(fingerprint).hexdigest() == record['sourceFingerprint']
        assert int(source['d']) in (1, 2, 3) and record['sourceLevel'] in ('LOWER', 'UPPER')
        hint['sourceType'] = int(source['d'])
        hint['sourceBearing'] = float(source['h'])
        hint['sourceLevel'] = record['sourceLevel']
        hint['approachSha256'] = hashlib.sha256(source['j'].encode('utf-8')).hexdigest()
    assert len(model['bindings']) == associations['geometricAssociations'] == 5
    raw = json.dumps(model, ensure_ascii=False, separators=(',', ':'), allow_nan=False).encode('utf-8')
    output.write_bytes(gzip.compress(raw, mtime=0))


if __name__ == '__main__':
    main()

"""Normalize the NPA public CSV; preserve source, reject malformed/unknown records explicitly."""
import argparse
import csv
import hashlib
import json
from datetime import datetime, timezone
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("source", type=Path)
parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[1])
args = parser.parse_args()
raw = args.source.read_bytes()
records = list(csv.DictReader(raw.decode("utf-8-sig").splitlines()))
output, rejected, duplicates, seen = [], [], [], set()
for number, record in enumerate(records, 2):
    if record.get("Longitude") == "經度" and record.get("Latitude") == "緯度":
        rejected.append({"line": number, "reason": "Chinese field-description row"})
        continue
    try:
        latitude, longitude = float(record["Latitude"]), float(record["Longitude"])
        if not (20 <= latitude <= 27 and 117 <= longitude <= 123):
            raise ValueError("Coordinate outside Taiwan and offshore-island bounds")
        limit_text = record["limit"].strip()
        limit = int(limit_text) if limit_text.isdecimal() else 0
        if limit < 0 or limit > 130:
            raise ValueError("Invalid speed limit")
        clean = lambda value: " ".join(value.split())
        city = clean(record["CityName"])
        region, address = clean(record["RegionName"]), clean(record["Address"])
        if address.startswith(city):
            address = address[len(city):]
        if region and not address.startswith(region):
            address = region + address
        direction = clean(record["direct"])
        if not city or not address:
            raise ValueError("Missing address")
        signature = (latitude, longitude, city, address, direction, limit)
        if signature in seen:
            duplicates.append(number)
            continue
        seen.add(signature)
        identity = hashlib.sha256(json.dumps(signature, ensure_ascii=False).encode()).hexdigest()[:20]
        output.append("\t".join(map(str, (identity, latitude, longitude, city, address, direction, limit))))
    except (KeyError, ValueError) as error:
        rejected.append({"line": number, "reason": str(error)})
if not output:
    raise SystemExit("No valid records; existing asset was not changed")
asset = args.root / "app/src/main/assets/cameras.tsv"
asset.parent.mkdir(parents=True, exist_ok=True)
asset.write_text("\n".join(output) + "\n", encoding="utf-8")
report = {
    "source": "https://data.gov.tw/dataset/7320",
    "provider": "內政部警政署",
    "license": "https://data.gov.tw/license",
    "retrievedDateAsiaTaipei": "2026-11-08",
    "generatedAt": datetime.now(timezone.utc).isoformat(),
    "sourceSha256": hashlib.sha256(raw).hexdigest(),
    "assetSha256": hashlib.sha256(asset.read_bytes()).hexdigest(),
    "sourceRows": len(records), "included": len(output),
    "exactDuplicateLines": duplicates, "rejected": rejected,
    "coverage": "Single NPA dataset snapshot; not a verified inventory of all Taiwan announcements",
    "type": "Published enforcement location; source does not establish fixed/mobile/active status",
}
(asset.parent / "camera-source.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
print(json.dumps(report, ensure_ascii=False, indent=2))

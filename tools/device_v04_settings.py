"""Reuse the native settings spotcheck with a new evidence directory; no historical writes."""
from pathlib import Path
import sys
assert '--spotcheck' in sys.argv, 'Only the bounded settings spotcheck is authorized here'
source=Path(__file__).with_name('device_enforcement_smoke.py').read_text(encoding='utf-8')
source=source.replace("root / 'work/device-v0.3'", "root / 'work/device-v0.4'")
exec(compile(source,'device_v04_settings_helpers','exec'))

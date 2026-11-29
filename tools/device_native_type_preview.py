"""Authorized three-category native-label on/off previews, using only fixed official coordinates."""
from pathlib import Path
source=Path(__file__).with_name('device_preview_types.py').read_text(encoding='utf-8')
# Keep the historical helpers and all v0.3 outputs untouched.
source=source.replace("exec(compile(helpers,", "helpers=helpers.replace(\"'work/device-v0.3'\",\"'work/device-v0.5'\")\nexec(compile(helpers,",1)
source=source.replace("cases={", "cases={\n 'speed': {'origin':'23.0188,120.19698','destination':'23.0200,120.19698',\n     'officialPoint':{'latitude':23.019335,'longitude':120.19698,'address':'臺南市北區中華北路2段80巷口','source':7320},'setting':'測速照相'},",1)
needle="point=case['officialPoint']\n"
source=source.replace(needle,needle+"geo=f\"geo:{point['latitude']},{point['longitude']}?z=16\"\nrun('shell',shlex.join(['am','start','-a','android.intent.action.VIEW','-d',geo,'-p',pkg]))\ntime.sleep(2)\n",1)
import sys
if '--restart' in sys.argv:
    source=source.replace("point=case['officialPoint']", "restart()\npoint=case['officialPoint']",1)
if '--coastal' in sys.argv:
    source=source.replace("'origin':'22.6702,120.343016','destination':'22.6690,120.343016'", "'origin':'24.2040,120.5160','destination':'24.2300,120.5270'")
    source=source.replace("'latitude':22.669723,'longitude':120.343016,'address':'高雄市鳥松區松藝路段(北往南往圓山路方向)','source':176559", "'latitude':24.218611,'longitude':120.522889,'address':'臺中市台61線157.8K至151.6K南向北區間參考點','source':172725")
    source=source.replace("waypoints=f\"{point['latitude']},{point['longitude']}\",",'')
    source=source.replace("'viaOfficialPoint':True", "'viaOfficialPoint':False")
if '--unpinned' in sys.argv:
    source=source.replace("'origin':'23.0188,120.19698','destination':'23.0200,120.19698'", "'origin':'23.0188,120.1925','destination':'23.0200,120.2000'")
    source=source.replace("'origin':'22.6702,120.343016','destination':'22.6690,120.343016'", "'origin':'24.9575,121.6270','destination':'24.9530,121.5950'")
    source=source.replace("'latitude':22.669723,'longitude':120.343016,'address':'高雄市鳥松區松藝路段(北往南往圓山路方向)','source':176559", "'latitude':24.9569297,'longitude':121.6236371,'address':'新北市臺9線19K至23.1K西向區間起點','source':126156")
    source=source.replace("'origin':'22.6834,120.3049','destination':'22.6832,120.3104'", "'origin':'22.6675,120.30340','destination':'22.6725,120.30340'")
    source=source.replace("'latitude':22.683281,'longitude':120.307615,'address':'高雄市左營區大中二路/華夏路'", "'latitude':22.669986,'longitude':120.303403,'address':'高雄市左營區博愛二路/新庄仔路'")
    source=source.replace("waypoints=f\"{point['latitude']},{point['longitude']}\",",'')
    source=source.replace("'viaOfficialPoint':True", "'viaOfficialPoint':False")
    if '--short' in sys.argv:
        source=source.replace("'origin':'24.9575,121.6270','destination':'24.9530,121.5950'", "'origin':'22.6702,120.343016','destination':'22.6690,120.343016'")
        source=source.replace("'latitude':24.9569297,'longitude':121.6236371,'address':'新北市臺9線19K至23.1K西向區間起點','source':126156", "'latitude':22.669723,'longitude':120.343016,'address':'高雄市鳥松區松藝路段(北往南往圓山路方向)','source':176559")
    if sys.argv[3] in ('technology','section'):
        source=source.replace("state='disabled' if disabled else 'enabled'", "tree=snap()\nsurface=tree.find('.//node[@class=\"android.view.SurfaceView\"]')\nassert surface is not None and center(surface)[0] > 1200\nrun('shell','input','swipe','1750','550','2150','550','400')\ntime.sleep(1)\nstate='disabled' if disabled else 'enabled'")
        source=source.replace("'viaOfficialPoint':False", "'viaOfficialPoint':False,'mapPannedRightPixels':400")
exec(compile(source,'device_native_type_preview','exec'))
pid=run('shell','pidof',pkg).decode().strip().split()[0]
raw=run('logcat','-d','-v','brief','-s','LSPosedFramework:I','*:S').decode(errors='replace')
logs=[line for line in raw.splitlines() if re.search(r'\(\s*'+re.escape(pid)+r'\)',line) and '[tw.orstudio.clevermap,' in line]
(out/f'preview-{name}-{state}-module.log').write_text('\n'.join(logs)+'\n',encoding='utf-8')

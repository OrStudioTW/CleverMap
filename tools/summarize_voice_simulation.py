"""Summarize scoped diagnostic evidence; playback events do not prove audibility."""
import hashlib,json,re,shutil,zipfile,xml.etree.ElementTree as ET
from pathlib import Path
root=Path(__file__).resolve().parents[1]
device=root/'work/route-enhancements/research-20261109/device'
results=[]
for name in ['diagnostic.log','controlled.log']:
    lines=(device/name).read_text(encoding='utf-8').splitlines()
    samples=[]
    for number,line in enumerate(lines,1):
        if 'GATE ' not in line:continue
        fields=dict(re.findall(r'(\w+)=([^ ]+)',line))
        try:
            if (fields.get('active')=='true' and fields.get('notice')=='true' and fields.get('service')=='true'
                and fields.get('idle')=='true' and fields.get('flight')=='false' and fields.get('owned')=='0'
                and float(fields['projectedNext'])>max(120,float(fields['speed'])*15)):
                samples.append({'line':number,'time':line[:18],**fields})
        except (KeyError,ValueError):pass
    results.append({'file':name,'sha256':hashlib.sha256((device/name).read_bytes()).hexdigest(),'nativeAdmissions':sum('NATIVE_ADMISSION' in l for l in lines),'mediaPlayerStarts':sum('MEDIA_PLAYER_START' in l for l in lines),'ownSubmissions':sum('OWN_SUBMIT' in l for l in lines),'ownAdmissionAccepts':sum('OWN_ADMISSION_ACCEPT' in l for l in lines),'ownPlayAccepts':sum('OWN_PLAY_ACCEPT' in l for l in lines),'actualLocaleNullChecks':sum('ACTUAL_LOCALE_GATE result=null' in l for l in lines),'localEngineNullChecks':sum('LOCALE_SOURCE local=null' in l for l in lines),'otherwiseEligibleSamples':samples})
apk=root/'work/diagnostic-v071/app/build/outputs/apk/debug/app-debug.apk'
shutil.copy2(apk,device/'controlled-diagnostic.apk')
with zipfile.ZipFile(device/'controlled-diagnostic-source.zip','w',zipfile.ZIP_DEFLATED) as z:
    clone=root/'work/diagnostic-v071'
    for name in ['settings.gradle','build.gradle','gradle.properties','app/build.gradle','mock/build.gradle']:
        z.write(clone/name,name)
    for base in ['app/src','mock/src']:
        for p in sorted((clone/base).rglob('*')):
            if p.is_file():z.write(p,p.relative_to(clone))
    z.write(root/'tools/prepare_voice_diagnostic.py','prepare_voice_diagnostic.py')
restoration=json.loads((device/'restoration.json').read_text(encoding='utf-8'))
assert restoration['apkSha256']=='a2a1ab72620c1123ed898003bc4f2fb41efbf5c0dc4f3b00ef6a3498142b858e'
assert not restoration['simulationPackage'] and not restoration['navigationServicesPresent']
xml=(device/'restored-settings.xml').read_text(encoding='utf-8')
tree=ET.fromstring(xml[xml.index('<?xml'):])
# Select the nearest preference-row ancestor, not the whole screen.
rows=[n for n in tree.iter('node') if any(c.get('text')=='使用 Maps 語音提醒（原型）' for c in n.iter('node')) and any(c.get('checkable')=='true' for c in n.iter('node'))]
voice_row=min(rows,key=lambda n:len(list(n.iter('node'))))
assert all(n.get('checked')=='false' for n in voice_row.iter('node') if n.get('checkable')=='true')
restoration['voiceAlertsRestoredFalse']=True
result={'date':'2026-11-09 Asia/Taipei','environment':{'device':'Nothing A142','sdk':36,'maps':'26.44.06.1006895251','originalModule':'0.7.0-prototype','diagnosticModule':'0.7.0-diagnostic','mockSpeedMetersPerSecond':15},'scope':'User-authorized public route near published Tainan camera; no account/history access, no Auto test','runs':results,'controlledDiagnosticSha256':hashlib.sha256(apk.read_bytes()).hexdigest(),'restoration':restoration,'limitations':['Audio start/focus events are not a recording or human confirmation of speaker audibility.','First diagnostic sampled locale eagerly; controlled repeat only observes original locale call site and confirms local engine null.','Connected Maps26.44 differs from supplied26.45 log; source contract comparison cannot prove identical runtime cause on Pixel.','No product fix, overspeed case, guidance collision acceptance, long duration or Android Auto acceptance is claimed.']}
(device/'result.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({'runs':[{k:v for k,v in r.items() if k!='otherwiseEligibleSamples'}|{'otherwiseEligibleCount':len(r['otherwiseEligibleSamples'])} for r in results],'restored':True},ensure_ascii=False,indent=2))

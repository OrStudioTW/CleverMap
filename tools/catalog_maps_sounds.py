"""Extract every packaged audio clip from the inspected Maps APKs; retain exact source bytes."""
from pathlib import Path
import re,json,hashlib,base64,zipfile,struct,html
root=Path(__file__).resolve().parents[1];work=root/'work/native-alert-sounds';out=root/'dist/maps-native-alert-sounds'
audio=out/'audio';audio.mkdir(parents=True,exist_ok=True)
versions=[('26.44','work/samples/maps-26.44.06/base.apk','work/navigation-hud-v073/resource-dump.txt'),('26.45','work/samples/maps-pixel/base.apk','work/native-alert-sounds/resources-26.45.txt')]
rx=re.compile(r'resource (0x[0-9a-f]+) raw/(\S+)\s+\(\) \(file\) (\S+)')
labels={
'da_act':('導航動作提示','導航'), 'da_error':('導航錯誤提示','導航'),
'da_navigation_chimes_pah_dee':('導航音 PAH DEE','導航'), 'da_navigation_chimes_pah_dum':('導航音 PAH DUM','導航'),
'da_prepare':('導航準備提示','導航'),
'da_traffic_report_ding_dah':('交通事件 DING DAH','交通事件'), 'da_traffic_report_ding_dee':('交通事件 DING DEE','交通事件'),
'da_traffic_report_ding_dong':('交通事件 DING DONG','交通事件'), 'da_traffic_report_dring_dring':('交通事件 DRING DRING','交通事件'),
'da_traffic_report_tah_lah_lah':('交通事件 TAH LAH LAH','交通事件'), 'da_traffic_report_too_loo':('交通事件 TOO LOO','交通事件'),
'maps_on_glasses_exit':('眼鏡版 Maps 離開提示','其他'), 'silence':('靜音片段（無聲）','其他'), 'test_sound':('Maps 測試音','其他')}
def sha(b):return hashlib.sha256(b).hexdigest()
def metadata(b):
    assert b.startswith(b'OggS');pages=[];pos=0
    while pos<len(b):
        assert b[pos:pos+4]==b'OggS';segments=b[pos+26];header=27+segments;size=sum(b[pos+27:pos+header]);
        pages.append((struct.unpack_from('<Q',b,pos+6)[0],b[pos+header:pos+header+size]));pos+=header+size
    body=b''.join(p[1] for p in pages)
    if body.startswith(b'\x01vorbis'):
        channels=body[11];rate=struct.unpack_from('<I',body,12)[0];codec='Vorbis';skip=0
    elif body.startswith(b'OpusHead'):
        channels=body[9];rate=48000;skip=struct.unpack_from('<H',body,10)[0];codec='Opus'
    else:raise ValueError('unknown Ogg codec')
    return dict(codec=codec,sampleRate=rate,channels=channels,durationSeconds=round((pages[-1][0]-skip)/rate,3))
catalogs={};inventories={}
for version,apk,resource in versions:
    text=(root/resource).read_text(encoding='utf-8-sig');z=zipfile.ZipFile(root/apk)
    mapped={name:dict(resourceId=rid,apkPath=path) for rid,name,path in rx.findall(text) if path.lower().endswith(('.ogg','.wav','.mp3','.aac','.m4a','.opus','.flac','.mid','.midi'))}
    found=[]
    for entry in z.infolist():
        if entry.is_dir() or not entry.filename.startswith(('res/','assets/')):continue
        with z.open(entry) as f:h=f.read(32)
        if h.startswith((b'OggS',b'fLaC',b'MThd',b'ID3')) or h[:4]==b'RIFF' and h[8:12]==b'WAVE' or h[4:8]==b'ftyp' and h[8:12] in (b'M4A ',b'M4B '):found.append(entry.filename)
    assert set(found)=={r['apkPath'] for r in mapped.values()},(version,found,mapped)
    assert set(mapped)==set(labels),(version,mapped.keys())
    for name,row in mapped.items():
        b=z.read(row['apkPath']);row.update(sha256=sha(b),bytes=len(b),**metadata(b))
        if version=='26.44':(audio/(f'{list(labels).index(name)+1:02d}_{name}.ogg')).write_bytes(b)
    catalogs[version]=mapped;inventories[version]=dict(apkSha256=sha((root/apk).read_bytes()),packagedAudioCount=len(found),allAudioPaths=found)
same=all(catalogs['26.44'][n]['sha256']==catalogs['26.45'][n]['sha256'] for n in labels)
clips=[]
for i,(name,(title,category)) in enumerate(labels.items(),1):
    clips.append(dict(number=f'{i:02d}',name=name,title=title,category=category,file=f'audio/{i:02d}_{name}.ogg',
                      versions={v:c[name] for v,c in catalogs.items()},**{k:catalogs['26.44'][name][k] for k in ['durationSeconds','codec','channels','sampleRate','sha256','bytes']}))
manifest=dict(source='Public Maps APK packaged resources; no private account, history, voice caches or downloaded TTS',versions=inventories,
              all14ByteIdenticalAcrossVersions=same,clips=clips,notIncluded='Android system click/notification sounds and dynamically synthesized/network voice; these are not fixed bundled Maps clips',newCadenceImplemented=False)
(out/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
cards=[]
for c in clips:
    data=base64.b64encode((out/c['file']).read_bytes()).decode()
    cards.append(f'''<article data-category="{c['category']}"><div class="title"><label><input type="checkbox" value="{c['number']} {c['name']}"><b>{c['number']}</b> {c['title']}</label><span>{c['category']}</span></div><p class="meta">{c['durationSeconds']:.2f} 秒 · <code>{c['name']}</code></p><audio controls preload="none" src="data:audio/ogg;base64,{data}"></audio></article>''')
page='''<!doctype html><html lang="zh-Hant"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Google Maps 內建提示音試聽</title><style>
:root{color-scheme:light dark;font:16px/1.6 system-ui,sans-serif;background:#101820;color:#e9f1f5}body{max-width:1000px;margin:0 auto;padding:32px 20px 130px}h1{font-size:30px;line-height:1.3;margin:10px 0}header p{color:#b9cbd4}a{color:#88d4e2}.pill{display:inline-block;color:#99e4d3;background:#173d3a;padding:4px 12px;border-radius:20px;font-size:13px}nav{display:flex;gap:8px;flex-wrap:wrap;margin:24px 0}button{font:inherit;border:1px solid #49616d;background:#203540;color:inherit;border-radius:9px;padding:8px 14px;cursor:pointer}button.active{background:#106d66;border-color:#75cfc4}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(300px,1fr));gap:14px}article{background:#182a34;border:1px solid #2d4654;padding:20px;border-radius:14px}article[hidden]{display:none}.title{display:flex;justify-content:space-between;gap:8px;align-items:start}.title span{white-space:nowrap;font-size:12px;color:#a2d7d7}.title b{margin:0 6px;color:#99e4d3}input{accent-color:#75cfc4;width:18px;height:18px;vertical-align:middle}.meta{color:#acbdc8;font-size:13px;word-break:break-word}audio{width:100%;height:42px}footer{position:fixed;bottom:0;left:0;right:0;background:#10232ef2;border-top:1px solid #49616d;padding:12px max(20px,calc((100vw - 1000px)/2));display:flex;gap:10px;align-items:center;flex-wrap:wrap}#selected{flex:1;min-width:200px;font-size:14px}details{margin:24px 0;color:#acbdc8}textarea{width:100%;box-sizing:border-box;background:#182a34;color:#e9f1f5;border:1px solid #49616d;border-radius:8px;padding:10px;font:inherit}
</style><header><span class="pill">離線試聽 · 原始音檔</span><h1>Google Maps 內建提示音</h1><p>逐一試聽，勾選想採用的聲音，再把編號回覆到對話中。選擇不會更改手機或導航設定。</p><p>共 14 個內建音檔；06–11 是交通事件提示音。13 是靜音片段，14 是 Maps 測試音。音量及音長保留原檔。</p></header><nav><button class="active" data-filter="全部">全部 14</button><button data-filter="導航">導航 5</button><button data-filter="交通事件">交通事件 6</button><button data-filter="其他">其他 3</button><button id="stop">停止播放</button></nav><main class="grid">'''+''.join(cards)+'''</main><details><summary>來源與完整性</summary><p>取自目前測試使用的 Maps 26.44 APK，並比對公開 Maps 26.45 APK；兩版全部 14 個音檔的 SHA256 完全一致。本頁已內嵌所有聲音，可直接離線開啟。名稱用途依 APK 資源及原生程式接線，未依聽感猜測用途。</p><p>Android 系統按鍵音、通知鈴聲與即時合成的導航語音，並不是這 14 個固定音檔。此處沒有讀取帳戶、位置歷史或私人語音快取，也尚未實作最後 100 公尺的提示節奏。</p></details><textarea id="result" readonly aria-label="已選音檔編號" placeholder="勾選音檔後，這裡會列出可複製的選擇"></textarea><footer><span id="selected">尚未選擇</span><button id="copy">複製已選編號</button></footer><script>
const audios=[...document.querySelectorAll('audio')];audios.forEach(a=>a.addEventListener('play',()=>audios.forEach(b=>{if(a!==b)b.pause()})));
document.querySelector('#stop').onclick=()=>audios.forEach(a=>{a.pause();a.currentTime=0});
document.querySelectorAll('[data-filter]').forEach(b=>b.onclick=()=>{document.querySelectorAll('[data-filter]').forEach(x=>x.classList.toggle('active',x===b));document.querySelectorAll('article').forEach(x=>x.hidden=b.dataset.filter!=='全部'&&x.dataset.category!==b.dataset.filter)});
function selected(){const values=[...document.querySelectorAll('input:checked')].map(x=>x.value);document.querySelector('#selected').textContent=values.length?'已選 '+values.map(x=>x.split(' ')[0]).join('、'):'尚未選擇';document.querySelector('#result').value=values.length?'我選擇 '+values.join('、'):''}document.querySelectorAll('input').forEach(x=>x.onchange=selected);
document.querySelector('#copy').onclick=async()=>{const t=document.querySelector('#result');if(!t.value)return;t.focus();t.select();try{await navigator.clipboard.writeText(t.value);document.querySelector('#copy').textContent='已複製'}catch{document.execCommand('copy');document.querySelector('#copy').textContent='已選取，可複製'}};
</script></html>'''
assert same,'Versions differ; update UI source statement before delivery'
(out/'試聽所有提示音.html').write_text(page,encoding='utf-8')
listing=['Google Maps 內建提示音（目前26.44及26.45版本）','14個固定音檔；兩版逐檔SHA256完全一致；保持原檔，不調音量。','06–11為交通事件；13靜音；14測試。選擇後再回覆編號。','']
listing.extend(f'{c["number"]} | {c["title"]} | {c["durationSeconds"]:.3f}s | {c["name"]}' for c in clips)
(out/'完整清單.txt').write_text('\n'.join(listing)+'\n',encoding='utf-8')
(out/'SHA256SUMS.txt').write_text('\n'.join(f'{sha((out/c["file"]).read_bytes())}  {c["file"]}' for c in clips)+'\n',encoding='utf-8')
archive=out/'GoogleMaps-全部14個內建提示音.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for p in [*audio.glob('*.ogg'),out/'試聽所有提示音.html',out/'完整清單.txt',out/'manifest.json',out/'SHA256SUMS.txt']:z.write(p,p.relative_to(out))
with zipfile.ZipFile(archive) as z:
    assert len([n for n in z.namelist() if n.endswith('.ogg')])==14
    for c in clips:assert sha(z.read(c['file']))==c['sha256']
print(json.dumps(dict(count=len(clips),all14Identical=same,page=str(out/'試聽所有提示音.html'),archive=str(archive),clips=[{k:c[k] for k in ['number','name','durationSeconds','codec']} for c in clips]),ensure_ascii=False,indent=2))

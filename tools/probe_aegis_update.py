"""Bounded read-only update probe for the explicitly requested local prototype.

Uses a new prototype client ID, never a device/account ID. No uploads or other
provider endpoints. Public APK certificate material is supplied locally.
"""
import argparse, base64, datetime, hashlib, json, re, ssl, urllib.error, urllib.parse, urllib.request, uuid
from pathlib import Path
from cryptography.hazmat.primitives.ciphers import Cipher, algorithms, modes
from cryptography.hazmat.primitives.padding import PKCS7

def main():
    p=argparse.ArgumentParser();p.add_argument('--certificate',type=Path,required=True);p.add_argument('--output',type=Path,required=True)
    p.add_argument('--scheme',choices=['https','http'],default='https');p.add_argument('--sequence',type=int,default=6654);a=p.parse_args()
    a.output.mkdir(parents=True,exist_ok=True)
    cert=a.certificate.read_text(encoding='utf-8-sig');der=base64.b64decode(re.search(r'BEGIN CERTIFICATE-----(.*?)-----END CERTIFICATE',cert,re.S)[1])
    key=hashlib.md5((der.hex()+'tw.com.ainvest.outpackUTF8').encode()).hexdigest()[:16]
    client=a.output/'prototype-client-id.txt'
    if not client.exists():client.write_text(uuid.uuid4().hex[:16],encoding='ascii')
    cid=client.read_text(encoding='ascii');stamp=datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=8))).strftime('%Y/%m/%d %H:%M:%S')
    form=dict(uv=str(a.sequence),pf='1',id=cid,tm=stamp,kv='1',vf=hashlib.md5((key+cid+stamp+str(a.sequence)).encode()).hexdigest())
    url=a.scheme+'://www.ainvest.com.tw/OutpackWeb/GetRenewPCams2.php'
    record=dict(url=url,sequence=a.sequence,method='POST',clientIdentity='new prototype-only identifier, not AndroidID',time=stamp)
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self,*args,**kwargs):return None
    opener=urllib.request.build_opener(NoRedirect)
    req=urllib.request.Request(url,urllib.parse.urlencode(form).encode(),headers={'Content-Type':'application/x-www-form-urlencoded; charset=UTF-8','User-Agent':'CleverMap/0.7.5-prototype update probe'})
    try:
        with opener.open(req,timeout=20) as response:
            raw=response.read(8*1024*1024+1);assert len(raw)<=8*1024*1024
            record.update(status=response.status,contentType=response.headers.get('Content-Type'),bytes=len(raw),sha256=hashlib.sha256(raw).hexdigest())
        (a.output/('response-'+a.scheme+'.raw')).write_bytes(raw)
        value=raw.decode('utf-8-sig').strip()
        if not value.startswith(('[','{')):
            iv,payload=value[:16].encode(),base64.b64decode(value[16:]);d=Cipher(algorithms.AES(key.encode()),modes.CBC(iv)).decryptor();plain=d.update(payload)+d.finalize();u=PKCS7(128).unpadder();value=(u.update(plain)+u.finalize()).decode('utf8')
        parsed=json.loads(value);(a.output/('response-'+a.scheme+'.json')).write_text(json.dumps(parsed,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
        record.update(decodedType=type(parsed).__name__,decodedCount=len(parsed),decodedKeys=list(parsed)[:10] if isinstance(parsed,dict) else [])
    except Exception as error:
        record.update(errorType=type(error).__name__,error=str(error))
    (a.output/('probe-'+a.scheme+'.json')).write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n',encoding='utf8');print(json.dumps(record,ensure_ascii=False))

if __name__=='__main__':main()

"""Exercise the token-protected web editor on a dedicated test emulator."""
import base64, io, json, math, struct, time, urllib.parse, urllib.request, urllib.error, wave, zlib
from pathlib import Path
url=Path('/private/tmp/xyu-upload-url').read_text();parts=urllib.parse.urlsplit(url);base=f'{parts.scheme}://{parts.netloc}';prefix=parts.path.rstrip('/')

def request(path,method='GET',data=None,headers=None,auth=True):
    req=urllib.request.Request(base+(prefix if auth else '/wrong')+path,data=data,headers=headers or {},method=method)
    try:
        with urllib.request.urlopen(req,timeout=15) as r:return r.status,r.read()
    except urllib.error.HTTPError as e:return e.code,e.read()

def edit(payload,**kwargs):return request('/tracks/'+song['id'],'PUT',json.dumps(payload).encode(),{'Content-Type':'application/json',**kwargs})

assert request('/library',auth=False)[0]==403
wav=io.BytesIO()
with wave.open(wav,'wb') as w:
    w.setparams((1,2,22050,0,'NONE','not compressed'));w.writeframes(b''.join(struct.pack('<h',int(500*math.sin(i*.1))) for i in range(22050)))
filename='web-editor-'+str(int(time.time()))+'.wav'
assert request('/upload','PUT',wav.getvalue(),{'X-File-Name':filename})[0]==201
song=next(s for s in json.loads(request('/library')[1]) if s['title']==filename)
# Real large PNG; the server must resize and persist it.
def chunk(kind,data):return struct.pack('>I',len(data))+kind+data+struct.pack('>I',zlib.crc32(kind+data)&0xffffffff)
png=b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',1200,900,8,2,0,0,0))+chunk(b'IDAT',zlib.compress((b'\0'+b'\x25\xbb\xaa'*1200)*900))+chunk(b'IEND',b'')
Path('/private/tmp/web-editor-cover.png').write_bytes(png)
payload={'title':'网页编辑测试','artist':'网页歌手','album':'网页专辑','coverBase64':base64.b64encode(png).decode()}
assert edit(payload,Origin='https://untrusted.example')[0]==403
assert request('/tracks/'+song['id'],'PUT',json.dumps(payload).encode(),auth=False)[0]==403
assert edit({**payload,'title':'   '})[0]==400
assert edit({**payload,'coverBase64':'not an image'})[0]==400
assert json.loads(request('/library')[1])[0]['title']==filename
code,body=edit(payload);assert code==200,(code,body)
updated=json.loads(body);assert updated['title']==payload['title'] and updated['artist']==payload['artist']
code,cover=request('/tracks/'+song['id']+'/cover');assert code==200
assert struct.unpack('>II',cover[16:24])==(800,600)
assert request('/tracks/'+song['id']+'/cover',auth=False)[0]==403
bad=base64.urlsafe_b64encode(b'../shared_prefs/music.xml').decode().rstrip('=')
assert request('/tracks/'+bad+'/cover')[0]==404
assert edit({'title':payload['title'],'artist':payload['artist'],'album':payload['album'],'removeCover':True})[0]==200
assert request('/tracks/'+song['id']+'/cover')[0]==404
Path('/private/tmp/xyu-web-edit-test.json').write_text(json.dumps({'url':url,'id':song['id']}))
print('PASS: web edit metadata/cover, resize, original-cover reset, token/origin checks, invalid image/title rejection and path containment')

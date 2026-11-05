"""Exercise a running receiver via adb forward tcp:18080 tcp:8080.
Usage: python3 scripts/smoke_upload.py 'http://127.0.0.1:18080/12345'
"""
import io
import math
import struct
import sys
import urllib.error
import urllib.parse
import urllib.request
import wave

url = sys.argv[1] if len(sys.argv) > 1 else open('/private/tmp/xyu-upload-url').read()
parts = urllib.parse.urlsplit(url)
base = f'{parts.scheme}://{parts.netloc}'
prefix = parts.path.rstrip('/')

def request(path, data=None, headers=None):
    req = urllib.request.Request(base + path, data=data, headers=headers or {}, method='PUT' if data is not None else 'GET')
    try:
        with urllib.request.urlopen(req, timeout=10) as response:
            return response.status, response.read()
    except urllib.error.HTTPError as error:
        return error.code, error.read()

assert request('/')[0] == 403
assert request('/wrong')[0] == 403
assert request(prefix+'9/library')[0] == 403
assert request('/?token='+prefix[1:])[0] == 403
assert request(prefix+'/')[0] == 200
status, html = request(prefix)
assert status == 200 and '选择音乐文件'.encode() in html
assert request(prefix+'/upload', b'not audio', {'X-File-Name':'bad.exe'})[0] == 415
assert request(prefix+'/upload', b'not audio', {'X-File-Name':'bad.mp3'})[0] == 415
assert request(prefix+'/upload', b'bad', {'X-File-Name':'bad.wav','Origin':'https://untrusted.example'})[0] == 403
output = io.BytesIO()
with wave.open(output, 'wb') as wav:
    wav.setparams((1,2,22050,0,'NONE','not compressed'))
    wav.writeframes(b''.join(struct.pack('<h', int(800*math.sin(2*math.pi*220*i/22050))) for i in range(22050*30)))
status, body = request(prefix+'/upload', output.getvalue(), {'X-File-Name':urllib.parse.quote('测试音频.wav')})
assert status == 201, (status, body)
print('PASS: authentication, receiver page, unsupported extension, invalid audio, cross-origin rejection, valid WAV upload')

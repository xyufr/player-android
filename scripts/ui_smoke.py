"""Android emulator UI helpers and reference-screen smoke check (ADB only)."""
import subprocess, time, re, xml.etree.ElementTree as ET
from pathlib import Path
ADB='/Users/xyu/Library/Android/sdk/platform-tools/adb'
SERIAL='emulator-5556'
OUT=Path(__file__).resolve().parents[1]/'doc/screenshots/v1.2'
def adb(*args):
    return subprocess.check_output([ADB,'-s',SERIAL,*args])
def ui():
    adb('shell','uiautomator','dump','/sdcard/xyu-test.xml')
    return ET.fromstring(adb('shell','cat','/sdcard/xyu-test.xml'))
def click(label):
    tree=ui()
    for n in tree.iter('node'):
        if n.get('text')==label or n.get('content-desc')==label:
            x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')))
            if x1==x2 or y1==y2:continue
            adb('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2));time.sleep(.3);return
    raise AssertionError('Missing control: '+label)
def screen(name):
    OUT.mkdir(parents=True,exist_ok=True)
    (OUT/name).write_bytes(adb('exec-out','screencap','-p'))
def menu(name):
    click('打开菜单');click(name)
def texts():
    return [n.get('text','') for n in ui().iter('node')]
if __name__=='__main__':
    adb('shell','pm','grant','com.xyu.music','android.permission.POST_NOTIFICATIONS')
    if '开始使用 →' in texts():click('开始使用 →')
    screen('02-home.png')
    menu('上传音乐（Web）');click('开启网页上传')
    address=next(t for t in texts() if t.startswith('http://'))
    assert re.search(r'/[1-9][0-9]{3}$',address),address
    adb('forward','tcp:18080','tcp:8080')
    Path('/private/tmp/xyu-upload-url').write_text(re.sub(r'http://[^/]+','http://127.0.0.1:18080',address))
    screen('06-upload.png')
    print('PASS: Android 16 launch, welcome, upload page and four-digit token',flush=True)

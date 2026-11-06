"""Compare fixed bottom controls before/after scrolling on the dedicated emulator."""
import re, struct, time, zlib
from pathlib import Path
import ui_smoke as u

def pixels(png):
    offset=8; chunks=[]
    while offset<len(png):
        length=struct.unpack('>I',png[offset:offset+4])[0];kind=png[offset+4:offset+8];data=png[offset+8:offset+8+length];offset+=length+12
        if kind==b'IHDR':width,height,depth,color,_,_,interlace=struct.unpack('>IIBBBBB',data)
        if kind==b'IDAT':chunks.append(data)
    assert depth==8 and color in (2,6) and not interlace
    channels=3 if color==2 else 4;stride=width*channels;raw=zlib.decompress(b''.join(chunks));previous=bytearray(stride);rows=[]
    for y in range(height):
        start=y*(stride+1);mode=raw[start];row=bytearray(raw[start+1:start+1+stride])
        for x in range(stride):
            a=row[x-channels] if x>=channels else 0;b=previous[x];c=previous[x-channels] if x>=channels else 0
            if mode==1:row[x]=(row[x]+a)&255
            elif mode==2:row[x]=(row[x]+b)&255
            elif mode==3:row[x]=(row[x]+((a+b)//2))&255
            elif mode==4:
                p=a+b-c;pa,pb,pc=abs(p-a),abs(p-b),abs(p-c);row[x]=(row[x]+(a if pa<=pb and pa<=pc else b if pb<=pc else c))&255
            else:assert mode==0
        rows.append(bytes(row));previous=row
    return rows

u.adb('shell','am','start','-n','com.xyu.music/.MainActivity');time.sleep(1)
labels=u.texts()
names=['Accueil','Bibliothèque','Playlists','Réglages'] if 'Accueil' in labels else ['Home','Library','Playlists','Settings'] if 'Home' in labels else ['首页','音乐库','播放列表','设置']
for name in names:
    u.click(name)
    if name in ('Bibliothèque','Library','音乐库'):
        u.click('Titres' if name=='Bibliothèque' else 'Songs' if name=='Library' else '歌曲')
    time.sleep(.5)
    scroll=next(n for n in u.ui().iter('node') if n.get('class')=='android.widget.ScrollView')
    x1,y1,x2,y2=map(int,re.findall(r'\d+',scroll.get('bounds')))
    before=pixels(u.adb('exec-out','screencap','-p'))
    u.adb('shell','input','swipe',str((x1+x2)//2),str(y2-50),str((x1+x2)//2),str(y1+50),'350');time.sleep(.7)
    data=u.adb('exec-out','screencap','-p');after=pixels(data)
    assert before[y2+12:]==after[y2+12:],f'Content overlaps fixed bottom controls: {name}'
    if name==names[0]:
        assert before[y1:y2]!=after[y1:y2], 'Home did not scroll'
        (u.OUT.parent/'bottom-clipping-fixed-0.1.png').write_bytes(data)
    print('PASS: fixed bottom region unchanged while swiping '+name,flush=True)

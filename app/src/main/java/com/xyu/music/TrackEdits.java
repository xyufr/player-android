package com.xyu.music;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Build;
import java.io.*;
import java.util.UUID;

/** App-local metadata overrides. Audio files and playlist URI identities stay intact. */
public final class TrackEdits {
    public static File directory(Context c){File f=new File(c.getFilesDir(),"covers");f.mkdirs();return f;}
    public static String coverName(Context c,String uri){return new MusicStore(c).value("cover:"+uri,"");}
    public static File cover(Context c,String uri){String name=coverName(c,uri);return name.matches("[a-f0-9-]+\\.png")?new File(directory(c),name):null;}
    public static Track apply(Context c,Track t){MusicStore s=new MusicStore(c);return new Track(s.value("title:"+t.uri,t.title),s.value("artist:"+t.uri,t.artist),s.value("album:"+t.uri,t.album),t.folder,t.uri,t.duration);}
    public static synchronized void save(Context c,Track track,String title,String artist,String album,File draft,boolean removeCover)throws IOException{
        if(title.trim().isEmpty())throw new IOException(I18n.t("请输入歌曲名称"));
        File dest=null;
        if(draft!=null){dest=new File(directory(c),UUID.randomUUID()+".png");try(InputStream in=new FileInputStream(draft);OutputStream out=new FileOutputStream(dest)){byte[] buf=new byte[8192];for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);}catch(IOException e){dest.delete();throw e;}}
        File old=cover(c,track.uri);
        SharedPreferences.Editor edit=new MusicStore(c).prefs.edit().putString("title:"+track.uri,title.trim()).putString("artist:"+track.uri,artist.trim()).putString("album:"+track.uri,album.trim());
        if(dest!=null)edit.putString("cover:"+track.uri,dest.getName());else if(removeCover)edit.remove("cover:"+track.uri);
        if(!edit.commit()){if(dest!=null)dest.delete();throw new IOException(I18n.t("保存失败，请检查存储空间"));}
        if((dest!=null||removeCover)&&old!=null)old.delete();
    }
    public static Bitmap decodeImage(Context c,Uri uri)throws IOException{
        if(Build.VERSION.SDK_INT>=28)return ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),uri),(decoder,info,source)->{
            int w=info.getSize().getWidth(),h=info.getSize().getHeight();float scale=Math.min(1,800f/Math.max(w,h));decoder.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
        BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
        try(InputStream in=c.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,options);}
        if(options.outWidth<=0||options.outHeight<=0)throw new IOException(I18n.t("请选择有效图片"));
        options.inSampleSize=1;while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>800)options.inSampleSize*=2;
        options.inJustDecodeBounds=false;Bitmap bitmap;
        try(InputStream in=c.getContentResolver().openInputStream(uri)){bitmap=BitmapFactory.decodeStream(in,null,options);}
        if(bitmap==null)throw new IOException(I18n.t("无法读取图片"));
        try(InputStream in=c.getContentResolver().openInputStream(uri)){
            int orientation=new android.media.ExifInterface(in).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);Matrix m=new Matrix();
            switch(orientation){case 2:m.setScale(-1,1);break;case 3:m.setRotate(180);break;case 4:m.setScale(1,-1);break;case 5:m.setRotate(90);m.postScale(-1,1);break;case 6:m.setRotate(90);break;case 7:m.setRotate(-90);m.postScale(-1,1);break;case 8:m.setRotate(-90);break;}
            if(!m.isIdentity()){Bitmap rotated=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),m,true);if(rotated!=bitmap)bitmap.recycle();bitmap=rotated;}
        }catch(IOException ignored){}return bitmap;
    }
}

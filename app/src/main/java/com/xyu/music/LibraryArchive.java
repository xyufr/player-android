package com.xyu.music;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.net.Uri;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.zip.*;

final class LibraryArchive {
    private static void copy(InputStream in,OutputStream out)throws IOException{byte[] buf=new byte[65536];for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);}
    static void write(Context c,Uri uri,String preferences)throws IOException{
        try(OutputStream destination=c.getContentResolver().openOutputStream(uri,"wt")){write(c,destination,preferences);}
    }
    static void write(Context c,OutputStream destination,String preferences)throws IOException{
        try(ZipOutputStream zip=new ZipOutputStream(new FilterOutputStream(destination){@Override public void write(byte[] b,int offset,int length)throws IOException{out.write(b,offset,length);}@Override public void close()throws IOException{flush();}})){
            zip.setLevel(Deflater.NO_COMPRESSION);
            zip.putNextEntry(new ZipEntry("settings.json"));zip.write(preferences.getBytes(StandardCharsets.UTF_8));zip.closeEntry();
            for(File directory:new File[]{Track.directory(c),TrackEdits.directory(c)}){File[] files=directory.listFiles();if(files!=null)for(File file:files)if(file.isFile()&&!file.getName().endsWith(".part")){zip.putNextEntry(new ZipEntry(directory.getName()+"/"+file.getName()));try(InputStream in=new FileInputStream(file)){copy(in,zip);}zip.closeEntry();}}
        }
    }
    static void read(Context c,Uri uri)throws Exception{
        try(InputStream source=c.getContentResolver().openInputStream(uri)){read(c,source);}
    }
    static void read(Context c,InputStream source)throws Exception{
        File stage=new File(c.getCacheDir(),"restore-"+UUID.randomUUID());stage.mkdirs();
        try{
            String config=null;long total=0;int count=0;java.util.Set<String> names=new java.util.HashSet<>();
            try(ZipInputStream zip=new ZipInputStream(source)){
                for(ZipEntry entry;(entry=zip.getNextEntry())!=null;){
                    if(++count>100000)throw new IOException(I18n.t("备份文件过多"));if(entry.isDirectory())continue;
                    String name=entry.getName();if(!names.add(name))throw new IOException(I18n.t("备份包含无效路径"));boolean music=name.startsWith("music/"),cover=name.startsWith("covers/");
                    if(!name.equals("settings.json")&&(!music&&!cover||name.substring(name.indexOf('/')+1).contains("/")||name.contains("..")||name.contains("\\")))throw new IOException(I18n.t("备份包含无效路径"));
                    if(cover&&!name.substring(7).matches("[a-f0-9-]+\\.png"))throw new IOException(I18n.t("封面名称无效"));
                    File dest=new File(stage,name);if(!dest.getCanonicalPath().startsWith(stage.getCanonicalPath()+File.separator))throw new IOException(I18n.t("路径无效"));dest.getParentFile().mkdirs();long size=0;
                    long limit=music?300L*1024*1024:cover?4L*1024*1024:64L*1024*1024;
                    try(OutputStream out=new FileOutputStream(dest)){byte[] buf=new byte[65536];for(int n;(n=zip.read(buf))!=-1;){size+=n;total+=n;if(size>limit||total>1024L*1024*1024*1024)throw new IOException(I18n.t("备份文件超过大小限制"));if(stage.getUsableSpace()<n+10L*1024*1024)throw new IOException(I18n.t("手机存储空间不足"));out.write(buf,0,n);}}
                    if(music)Track.fromFile(dest);
                    else if(cover){BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(dest.getAbsolutePath(),o);if(o.outWidth<=0||o.outHeight<=0||o.outWidth>800||o.outHeight>800)throw new IOException(I18n.t("封面图片无效"));}
                    else{try(InputStream in=new FileInputStream(dest);ByteArrayOutputStream out=new ByteArrayOutputStream()){copy(in,out);config=new String(out.toByteArray(),StandardCharsets.UTF_8);new JSONObject(config);}}
                    // Existing files are preserved, so do not retain duplicate staged copies.
                    if((music||cover)&&new File(c.getFilesDir(),name).isFile())dest.delete();
                }
                // Consume the full HTTP body before applying files or preferences.
                byte[] tail=new byte[65536];while(source.read(tail)!=-1){}
            }
            if(config==null)throw new IOException(I18n.t("不是 Local Music 备份"));
            for(File directory:new File[]{Track.directory(c),TrackEdits.directory(c)}){File[] files=new File(stage,directory.getName()).listFiles();if(files!=null)for(File file:files){File dest=new File(directory,file.getName());if(!dest.exists()&&!file.renameTo(dest))throw new IOException(I18n.t("恢复失败，请检查存储空间"));}}
            MusicStore store=new MusicStore(c);store.restore(config);store.flag("welcomed",true,true);
        }finally{delete(stage);}
    }
    private static void delete(File file){File[] children=file.listFiles();if(children!=null)for(File child:children)delete(child);file.delete();}
}

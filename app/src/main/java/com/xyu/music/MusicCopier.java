package com.xyu.music;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

/** Streaming copies; content-identical music is skipped even when filenames differ. */
public final class MusicCopier {
    public static final class Result { public int copied, skipped, failed; }
    private static String digest(File file)throws Exception {
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(file)){byte[] buffer=new byte[65536];for(int n;(n=in.read(buffer))!=-1;)hash.update(buffer,0,n);}
        return android.util.Base64.encodeToString(hash.digest(),android.util.Base64.NO_WRAP);
    }
    public static synchronized Result copy(Context context,List<Track> sources) {
        Result result=new Result();File directory=Track.directory(context);
        Map<Long,List<File>> existing=new HashMap<>();Map<File,String> hashes=new HashMap<>();
        File[] files=directory.listFiles();if(files!=null)for(File f:files)if(f.isFile()&&!f.getName().endsWith(".part"))existing.computeIfAbsent(f.length(),k->new ArrayList<>()).add(f);
        for(Track source:sources){
            if(source.isAppMusic(context)){result.skipped++;continue;}
            File partial=new File(directory,UUID.randomUUID()+".part"),dest=null;
            try {
                try(InputStream in=context.getContentResolver().openInputStream(Uri.parse(source.uri));OutputStream out=new FileOutputStream(partial)){
                    if(in==null)throw new IOException(I18n.t("无法读取音乐"));byte[] buffer=new byte[65536];
                    for(int n;(n=in.read(buffer))!=-1;){if(directory.getUsableSpace()<n+1048576L)throw new IOException(I18n.t("存储空间不足"));out.write(buffer,0,n);}
                }
                String hash=digest(partial);boolean duplicate=false;
                for(File f:existing.getOrDefault(partial.length(),Collections.emptyList())){
                    String other=hashes.get(f);if(other==null){other=digest(f);hashes.put(f,other);}if(hash.equals(other)){duplicate=true;break;}
                }
                if(duplicate){result.skipped++;continue;}
                Track.fromFile(partial); // Validate before publishing the copy.
                Uri sourceUri=Uri.parse(source.uri);String name=sourceUri.getLastPathSegment();
                if("content".equals(sourceUri.getScheme()))try(android.database.Cursor cursor=context.getContentResolver().query(sourceUri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(cursor!=null&&cursor.moveToFirst())name=cursor.getString(0);}
                if(name==null)name="music";else name=Track.fileName(new File(name));
                name=name.replaceAll("[^\\p{L}\\p{N}._ -]","_");if(name.length()>80)name=name.substring(name.length()-80);
                dest=new File(directory,UUID.randomUUID()+"_"+name);
                if(!partial.renameTo(dest))throw new IOException(I18n.t("无法保存音乐"));
                Track target=Track.fromFile(dest);File cover=TrackEdits.cover(context,source.uri);
                TrackEdits.save(context,target,source.title,source.artist,source.album,cover!=null&&cover.isFile()?cover:null,false);
                existing.computeIfAbsent(dest.length(),k->new ArrayList<>()).add(dest);hashes.put(dest,hash);result.copied++;dest=null;
            }catch(Exception e){result.failed++;}finally{partial.delete();if(dest!=null)dest.delete();}
        }
        return result;
    }
}

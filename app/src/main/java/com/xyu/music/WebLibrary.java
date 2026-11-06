package com.xyu.music;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Web edits are restricted to songs in the app's own music directory. */
final class WebLibrary {
    static String id(File file){return Base64.encodeToString(file.getName().getBytes(StandardCharsets.UTF_8),Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING);}
    static File file(Context c,String id)throws IOException{
        try{String name=new String(Base64.decode(id,Base64.URL_SAFE|Base64.NO_WRAP),StandardCharsets.UTF_8);File f=new File(Track.directory(c),name);
            if(name.contains("/")||name.contains("\\")||name.endsWith(".part")||!f.isFile()||!f.getCanonicalFile().getParentFile().equals(Track.directory(c).getCanonicalFile()))throw new IOException(I18n.t("歌曲不存在"));return f;
        }catch(IllegalArgumentException e){throw new IOException(I18n.t("歌曲不存在"));}
    }
    static JSONObject describe(Context c,File file)throws Exception{
        Track t=TrackEdits.apply(c,Track.fromFile(file));return new JSONObject().put("id",id(file)).put("title",t.title).put("artist",t.artist).put("album",t.album).put("duration",Track.time(t.duration)).put("hasLyrics",!new MusicStore(c).value("lyrics:"+t.uri,"").trim().isEmpty());
    }
    static JSONArray list(Context c)throws Exception{
        JSONArray out=new JSONArray();java.util.ArrayList<Track> tracks=new java.util.ArrayList<>();File[] files=Track.directory(c).listFiles();
        if(files!=null)for(File f:files)if(f.isFile()&&!f.getName().endsWith(".part"))try{tracks.add(TrackEdits.apply(c,Track.fromFile(f)));}catch(Exception ignored){}
        tracks.sort(Track.NAME_ORDER);for(Track t:tracks)out.put(new JSONObject().put("id",id(new File(Uri.parse(t.uri).getPath()))).put("title",t.title).put("artist",t.artist).put("album",t.album).put("duration",Track.time(t.duration)).put("hasLyrics",!new MusicStore(c).value("lyrics:"+t.uri,"").trim().isEmpty()));return out;
    }
    static JSONObject edit(Context c,File file,JSONObject data)throws Exception{
        String title=data.getString("title").trim(),artist=data.getString("artist").trim(),album=data.getString("album").trim();
        if(title.isEmpty()||title.length()>200||artist.length()>200||album.length()>200)throw new IllegalArgumentException(I18n.t("名称不能为空，文字最多 200 字"));
        String lyrics=null;
        if(data.has("lyricsBase64")){
            String name=data.getString("lyricsName").toLowerCase(java.util.Locale.ROOT);
            if(!name.endsWith(".lrc")&&!name.endsWith(".txt"))throw new IllegalArgumentException(I18n.t("无法读取歌词，请选择 UTF-8 LRC/TXT，最大 1 MB"));
            String encoded=data.getString("lyricsBase64");
            if(encoded.length()>1400000)throw new IllegalArgumentException(I18n.t("无法读取歌词，请选择 UTF-8 LRC/TXT，最大 1 MB"));
            byte[] bytes=Base64.decode(encoded,Base64.DEFAULT);
            if(bytes.length==0||bytes.length>1024*1024)throw new IllegalArgumentException(I18n.t("无法读取歌词，请选择 UTF-8 LRC/TXT，最大 1 MB"));
            try{lyrics=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();}
            catch(java.nio.charset.CharacterCodingException e){throw new IllegalArgumentException(I18n.t("无法读取歌词，请选择 UTF-8 LRC/TXT，最大 1 MB"));}
            if(lyrics.startsWith("\uFEFF"))lyrics=lyrics.substring(1);
            if(lyrics.trim().isEmpty()||lyrics.indexOf('\0')>=0)throw new IllegalArgumentException(I18n.t("无法读取歌词，请选择 UTF-8 LRC/TXT，最大 1 MB"));
        }
        File input=null,draft=null;Bitmap bitmap=null;
        try{
            String encoded=data.optString("coverBase64","");boolean remove=data.optBoolean("removeCover",false);
            if(!encoded.isEmpty()){
                if(remove||encoded.length()>5600000)throw new IllegalArgumentException(I18n.t("封面图片最大 4 MB"));
                byte[] bytes=Base64.decode(encoded,Base64.DEFAULT);if(bytes.length==0||bytes.length>4*1024*1024)throw new IllegalArgumentException(I18n.t("封面图片最大 4 MB"));
                input=File.createTempFile("web-image-",".tmp",c.getCacheDir());try(OutputStream out=new FileOutputStream(input)){out.write(bytes);}
                try{bitmap=TrackEdits.decodeImage(c,Uri.fromFile(input));}catch(Exception e){throw new IllegalArgumentException(I18n.t("无法读取封面图片，请选择 JPG、PNG 或 WebP"));}
                draft=File.createTempFile("web-cover-",".png",c.getCacheDir());try(OutputStream out=new FileOutputStream(draft)){if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException(I18n.t("封面保存失败"));}
            }
            Track track=TrackEdits.apply(c,Track.fromFile(file));TrackEdits.save(c,track,title,artist,album,draft,remove);if(lyrics!=null)new MusicStore(c).put("lyrics:"+track.uri,lyrics);return describe(c,file);
        }finally{if(bitmap!=null)bitmap.recycle();if(input!=null)input.delete();if(draft!=null)draft.delete();}
    }
}

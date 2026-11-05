package com.xyu.music;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.File;
import java.util.*;

public class Track {
    public final String title, artist, album, folder, uri;
    public final long duration;
    public Track(String title,String artist,String album,String folder,String uri,long duration){this.title=clean(title,I18n.t("未命名歌曲"));this.artist=clean(artist,I18n.t("未知歌手"));this.album=clean(album,I18n.t("未知专辑"));this.folder=folder;this.uri=uri;this.duration=duration;}
    private static String clean(String text,String fallback){return text==null||text.isEmpty()||text.equals("<unknown>")?fallback:text;}
    public static File directory(Context c){File f=new File(c.getFilesDir(),"music");f.mkdirs();return f;}
    public boolean isAppMusic(Context c){try{Uri u=Uri.parse(uri);return "file".equals(u.getScheme())&&u.getPath()!=null&&directory(c).getCanonicalFile().equals(new File(u.getPath()).getCanonicalFile().getParentFile());}catch(Exception e){return false;}}
    /** Ignore the storage UUID prefix and sort by the original filename, case-insensitively. */
    public static String fileName(File file){return file.getName().replaceFirst("^(?:[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}_)+","");}
    public static final Comparator<File> FILE_NAME_ORDER=(a,b)->{int order=fileName(a).compareToIgnoreCase(fileName(b));if(order==0)order=fileName(a).compareTo(fileName(b));return order==0?a.getName().compareTo(b.getName()):order;};
    private static final ThreadLocal<java.text.Collator> NAME_COLLATOR=ThreadLocal.withInitial(()->{java.text.Collator c=java.text.Collator.getInstance(Locale.ROOT);c.setStrength(java.text.Collator.PRIMARY);return c;});
    public static final Comparator<Track> NAME_ORDER=(a,b)->{int order=NAME_COLLATOR.get().compare(a.title.trim(),b.title.trim());return order==0?a.uri.compareTo(b.uri):order;};
    public static Track fromFile(File f)throws Exception{
        MediaMetadataRetriever m=new MediaMetadataRetriever();try{m.setDataSource(f.getAbsolutePath());String d=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);if(d==null||m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)==null)throw new Exception(I18n.t("不是有效的音频文件"));
            String title=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            return new Track(title==null?fileName(f):title,m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),"App 音乐",Uri.fromFile(f).toString(),Long.parseLong(d));
        }finally{m.release();}}
    public static ArrayList<Track> scan(Context c){ArrayList<Track> out=new ArrayList<>();File[] files=directory(c).listFiles();if(files!=null){Arrays.sort(files,FILE_NAME_ORDER);for(File f:files)if(!f.getName().endsWith(".part"))try{out.add(fromFile(f));}catch(Exception ignored){}}
        int appCount=out.size();
        String folderColumn=android.os.Build.VERSION.SDK_INT>=29?MediaStore.Audio.Media.RELATIVE_PATH:MediaStore.Audio.Media.DATA;
        try(Cursor cur=c.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,new String[]{"_id","title","artist","duration","album",folderColumn},MediaStore.Audio.Media.IS_MUSIC+" != 0",null,"date_added DESC")){
            if(cur!=null)while(cur.moveToNext()){String folder=cur.getString(5);if(android.os.Build.VERSION.SDK_INT<29&&folder!=null)folder=new File(folder).getParent();out.add(new Track(cur.getString(1),cur.getString(2),cur.getString(4),folder==null?"手机音乐":folder,ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,cur.getLong(0)).toString(),cur.getLong(3)));}
        }catch(SecurityException ignored){}for(int i=0;i<out.size();i++)out.set(i,TrackEdits.apply(c,out.get(i)));out.subList(0,appCount).sort(NAME_ORDER);return out;}
    public Bitmap artwork(Context c){File custom=TrackEdits.cover(c,uri);if(custom!=null&&custom.isFile()){Bitmap b=BitmapFactory.decodeFile(custom.getAbsolutePath());if(b!=null)return b;}return embeddedArtwork(c);}
    public Bitmap embeddedArtwork(Context c){MediaMetadataRetriever m=new MediaMetadataRetriever();try{m.setDataSource(c,Uri.parse(uri));byte[] data=m.getEmbeddedPicture();if(data==null)return null;BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,o);o.inSampleSize=Math.max(1,Math.max(o.outWidth,o.outHeight)/600);o.inJustDecodeBounds=false;return BitmapFactory.decodeByteArray(data,0,data.length,o);}catch(Exception e){return null;}finally{try{m.release();}catch(Exception ignored){}}}
    public static String time(long ms){return String.format(Locale.ROOT,"%d:%02d",ms/60000,(ms/1000)%60);}
}

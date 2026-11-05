package com.xyu.music;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.util.ArrayList;

/** Only App-owned audio can be removed; external originals remain untouched. */
public final class MusicFiles {
    public static void delete(Context context,Track track)throws IOException {
        if(!track.isAppMusic(context))throw new IOException(I18n.t("只能删除 App 音乐文件夹中的音乐"));
        File file=new File(Uri.parse(track.uri).getPath());
        if(file.exists()&&(!file.isFile()||!file.delete()))throw new IOException(I18n.t("无法删除文件，请重试"));
        MusicStore store=new MusicStore(context);
        for(String key:new String[]{"favorites","recent"}){ArrayList<String> items=store.list(key);items.removeIf(track.uri::equals);store.list(key,items);}
        for(String name:store.playlistNames()){ArrayList<String> items=store.playlist(name);items.removeIf(track.uri::equals);store.playlist(name,items);}
        File cover=TrackEdits.cover(context,track.uri);if(cover!=null)cover.delete();
        android.content.SharedPreferences.Editor edit=store.prefs.edit();
        for(String prefix:new String[]{"title:","artist:","album:","cover:","lyrics:"})edit.remove(prefix+track.uri);
        edit.apply();
    }
}

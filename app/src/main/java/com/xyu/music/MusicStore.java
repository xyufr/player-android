package com.xyu.music;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

/** Persistent user library and preferences, shared by screens and playback service. */
public final class MusicStore {
    public final SharedPreferences prefs;
    public MusicStore(Context context) { prefs=context.getSharedPreferences("music",Context.MODE_PRIVATE); }
    public boolean flag(String key,boolean fallback){return prefs.getBoolean(key,fallback);}
    public void flag(String key,boolean value,boolean ignored){prefs.edit().putBoolean(key,value).apply();}
    public String value(String key,String fallback){return prefs.getString(key,fallback);}
    public void put(String key,String value){prefs.edit().putString(key,value).apply();}
    public ArrayList<String> list(String key){ArrayList<String> result=new ArrayList<>();try{JSONArray a=new JSONArray(value(key,"[]"));for(int i=0;i<a.length();i++)result.add(a.getString(i));}catch(JSONException ignored){}return result;}
    public void list(String key,List<String> items){put(key,new JSONArray(items).toString());}
    public void remember(String key,String value,int limit){ArrayList<String> a=list(key);a.remove(value);a.add(0,value);while(a.size()>limit)a.remove(a.size()-1);list(key,a);}
    public boolean liked(String uri){return list("favorites").contains(uri);}
    public void like(String uri){ArrayList<String> a=list("favorites");if(!a.remove(uri))a.add(uri);list("favorites",a);}
    public JSONObject playlists(){try{return new JSONObject(value("playlists","{}"));}catch(JSONException e){return new JSONObject();}}
    public ArrayList<String> playlistEntries(){
        ArrayList<String> available=new ArrayList<>();available.add("favorites");
        playlists().keys().forEachRemaining(name->available.add("playlist:"+name));
        ArrayList<String> ordered=new ArrayList<>();
        for(String id:list("playlistOrder"))if(available.remove(id))ordered.add(id);
        ordered.addAll(available);return ordered;
    }
    public ArrayList<String> playlistNames(){ArrayList<String> names=new ArrayList<>();for(String id:playlistEntries())if(id.startsWith("playlist:"))names.add(id.substring(9));return names;}
    public void movePlaylist(String id,int direction){
        ArrayList<String> order=playlistEntries();int from=order.indexOf(id),to=from+direction;
        if(from<0||to<0||to>=order.size())return;
        Collections.swap(order,from,to);list("playlistOrder",order);
    }
    public void movePlaylistTo(String id,String target){
        ArrayList<String> order=playlistEntries();int from=order.indexOf(id),to=order.indexOf(target);
        if(from<0||to<0||from==to)return;
        order.remove(from);order.add(to,id);list("playlistOrder",order);
    }
    public void movePlaylistTrack(String name,String source,String target){
        ArrayList<String> songs=name==null?list("favorites"):playlist(name);
        int from=songs.indexOf(source),to=songs.indexOf(target);
        if(from<0||to<0||from==to)return;
        songs.remove(from);songs.add(to,source);
        if(name==null)list("favorites",songs);else playlist(name,songs);
    }
    public ArrayList<String> playlist(String name){ArrayList<String> out=new ArrayList<>();JSONArray a=playlists().optJSONArray(name);if(a!=null)for(int i=0;i<a.length();i++)out.add(a.optString(i));return out;}
    public void playlist(String name,List<String> uris){try{JSONObject all=playlists();all.put(name,new JSONArray(uris));put("playlists",all.toString());}catch(JSONException ignored){}}
    public String playlistKind(String name){
        if(name==null)return "favorite";
        String saved=value("playlistKind:"+name,"");if(!saved.isEmpty())return saved;
        switch(name){case "工作专注":return "focus";case "放松睡眠":return "sleep";case "跑步音乐":return "run";case "旅行":return "travel";default:return "custom";}
    }
    public String playlistIcon(String name){String kind=playlistKind(name);return kind.equals("custom")?value("playlistIcon:"+name,"music"):kind;}
    public void playlistIcon(String name,String icon){if(playlistKind(name).equals("custom"))put("playlistIcon:"+name,icon);}
    public void deletePlaylist(String name){prefs.edit().remove("playlistKind:"+name).remove("playlistIcon:"+name).apply();JSONObject all=playlists();all.remove(name);put("playlists",all.toString());list("playlistOrder",playlistEntries());}
    public void renamePlaylist(String oldName,String newName){String kind=playlistKind(oldName),icon=playlistIcon(oldName);ArrayList<String> order=playlistEntries();int index=order.indexOf("playlist:"+oldName);ArrayList<String> items=playlist(oldName);deletePlaylist(oldName);playlist(newName,items);put("playlistKind:"+newName,kind);playlistIcon(newName,icon);if(index>=0)order.set(index,"playlist:"+newName);list("playlistOrder",order);}
    public void initialize(Context c){if(!flag("initialized",false)){
        Set<String> old=c.getSharedPreferences("MainActivity",0).getStringSet("favorites",Collections.emptySet());list("favorites",new ArrayList<>(old));
        for(String name:new String[]{"跑步音乐","工作专注","放松睡眠","旅行"})playlist(name,new ArrayList<>());
        flag("initialized",true,true);
    }}
    public String backup(){JSONObject out=new JSONObject();for(Map.Entry<String,?> entry:prefs.getAll().entrySet())try{out.put(entry.getKey(),entry.getValue());}catch(JSONException ignored){}return out.toString();}
    public void restore(String json)throws JSONException{JSONObject in=new JSONObject(json);SharedPreferences.Editor edit=prefs.edit();Iterator<String> keys=in.keys();while(keys.hasNext()){String key=keys.next();Object val=in.get(key);if(val instanceof Boolean)edit.putBoolean(key,(Boolean)val);else if(val instanceof String)edit.putString(key,(String)val);}edit.apply();}
}

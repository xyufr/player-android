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
    public ArrayList<String> playlistNames(){ArrayList<String> names=new ArrayList<>();playlists().keys().forEachRemaining(names::add);return names;}
    public ArrayList<String> playlist(String name){ArrayList<String> out=new ArrayList<>();JSONArray a=playlists().optJSONArray(name);if(a!=null)for(int i=0;i<a.length();i++)out.add(a.optString(i));return out;}
    public void playlist(String name,List<String> uris){try{JSONObject all=playlists();all.put(name,new JSONArray(uris));put("playlists",all.toString());}catch(JSONException ignored){}}
    public void deletePlaylist(String name){JSONObject all=playlists();all.remove(name);put("playlists",all.toString());}
    public void renamePlaylist(String oldName,String newName){ArrayList<String> items=playlist(oldName);deletePlaylist(oldName);playlist(newName,items);}
    public void initialize(Context c){if(!flag("initialized",false)){
        Set<String> old=c.getSharedPreferences("MainActivity",0).getStringSet("favorites",Collections.emptySet());list("favorites",new ArrayList<>(old));
        for(String name:new String[]{"跑步音乐","工作专注","放松睡眠","旅行"})playlist(name,new ArrayList<>());
        flag("initialized",true,true);
    }}
    public String backup(){JSONObject out=new JSONObject();for(Map.Entry<String,?> entry:prefs.getAll().entrySet())try{out.put(entry.getKey(),entry.getValue());}catch(JSONException ignored){}return out.toString();}
    public void restore(String json)throws JSONException{JSONObject in=new JSONObject(json);SharedPreferences.Editor edit=prefs.edit();Iterator<String> keys=in.keys();while(keys.hasNext()){String key=keys.next();Object val=in.get(key);if(val instanceof Boolean)edit.putBoolean(key,(Boolean)val);else if(val instanceof String)edit.putString(key,(String)val);}edit.apply();}
}

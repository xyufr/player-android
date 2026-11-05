package com.xyu.music;

import android.app.Application;
import android.content.Context;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** UI translations only. Stored navigation, theme and playback keys remain stable. */
public final class I18n extends Application {
    private static Context context;
    private static JSONObject messages=new JSONObject();
    @Override public void onCreate(){super.onCreate();context=getApplicationContext();try(InputStream in=getAssets().open("translations.json")){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];for(int n;(n=in.read(buffer))!=-1;)out.write(buffer,0,n);messages=new JSONObject(out.toString(StandardCharsets.UTF_8.name()));}catch(Exception e){throw new IllegalStateException("Missing translations",e);}}
    public static String language(){String value=context==null?"en":new MusicStore(context).value("language","en");return value.equals("fr")||value.equals("zh")?value:"en";}
    public static void language(String value){if(!value.equals("en")&&!value.equals("fr")&&!value.equals("zh"))throw new IllegalArgumentException("Unsupported language");if(!new MusicStore(context).prefs.edit().putString("language",value).commit())throw new IllegalStateException("Could not save language");}
    public static String t(String key){if(key==null)return "";if(language().equals("zh"))return key;JSONObject entry=messages.optJSONObject(key);return entry==null?key:entry.optString(language(),entry.optString("en",key));}
    public static String[] labels(String[] keys){String[] out=new String[keys.length];for(int i=0;i<keys.length;i++)out[i]=t(keys[i]);return out;}
    public static String playlist(String name){return java.util.Arrays.asList("跑步音乐","工作专注","放松睡眠","旅行").contains(name)?t(name):name;}
    public static String webAsset(){String lang=language();return lang.equals("zh")?"upload.html":"upload-"+lang+".html";}
}

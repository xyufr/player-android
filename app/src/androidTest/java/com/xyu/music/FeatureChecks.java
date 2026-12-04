package com.xyu.music;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.media.audiofx.Equalizer;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.zip.*;

/** On-device integration checks; run only on the dedicated test emulator. */
public class FeatureChecks extends Instrumentation {
    private MainActivity activity;
    private MusicStore store;
    private boolean copyOnly,deleteOnly,sortOnly,heroOnly,languageOnly,lyricsOnly;
    private boolean playlistOrderOnly,webBackupOnly,notificationReturnOnly;
    private boolean waveformOnly, artworkOnly, editorOnly, uploadOnly;
    private interface Check {boolean run()throws Exception;}
    private void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private void await(Check check,long ms)throws Exception{long end=SystemClock.elapsedRealtime()+ms;while(!check.run()){if(SystemClock.elapsedRealtime()>end)throw new AssertionError("Timed out");Thread.sleep(100);}}
    private Object field(Object target,String name)throws Exception{Class<?> type=target.getClass();while(type!=null){try{Field f=type.getDeclaredField(name);f.setAccessible(true);return f.get(target);}catch(NoSuchFieldException e){type=type.getSuperclass();}}throw new NoSuchFieldException(name);}
    private void invoke(Object target,String name,Class<?>[] types,Object... args){runOnMainSync(()->{try{Method m=target.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(target,args);}catch(Exception e){throw new RuntimeException(e);}});}
    private void report(String message){Bundle b=new Bundle();b.putString("stream","PASS: "+message+"\n");sendStatus(0,b);}
    @Override public void onCreate(Bundle args){super.onCreate(args);notificationReturnOnly=args!=null&&"true".equals(args.getString("notificationReturn"));webBackupOnly=args!=null&&"true".equals(args.getString("webBackup"));playlistOrderOnly=args!=null&&"true".equals(args.getString("playlistOrder"));lyricsOnly=args!=null&&"true".equals(args.getString("lyrics"));languageOnly=args!=null&&"true".equals(args.getString("language"));heroOnly=args!=null&&"true".equals(args.getString("hero"));sortOnly=args!=null&&"true".equals(args.getString("sort"));deleteOnly=args!=null&&"true".equals(args.getString("delete"));copyOnly=args!=null&&"true".equals(args.getString("copy"));uploadOnly=args!=null&&"true".equals(args.getString("uploadName"));editorOnly=args!=null&&"true".equals(args.getString("editor"));artworkOnly=args!=null&&"true".equals(args.getString("artwork"));waveformOnly=args!=null&&"true".equals(args.getString("waveform"));start();}
    @Override public void onStart(){Bundle result=new Bundle();try{
        Intent launch=new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK);if(notificationReturnOnly)launch.setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        activity=(MainActivity)startActivitySync(launch);store=new MusicStore(getTargetContext());
        if(webBackupOnly){WebBackupChecks.run(getTargetContext());result.putString("stream","PASS: streamed ZIP download, restore, repeat restore, token/origin checks, invalid paths, truncated uploads and staging cleanup.\n");finish(Activity.RESULT_OK,result);return;}
        if(playlistOrderOnly){playlistOrderChecks();result.putString("stream","PASS: playlist ordering, favorites, bounds, persistence, rename, deletion and new playlists.\n");finish(Activity.RESULT_OK,result);return;}
        await(()->PlaybackService.instance!=null,5000);PlaybackService service=PlaybackService.instance;
        ArrayList<Track> tracks=Track.scan(getTargetContext());check(!tracks.isEmpty(),"Upload a test WAV before running these checks");Track track=tracks.get(0);
        if(notificationReturnOnly){notificationReturnChecks(service,track);result.putString("stream","PASS: notification returns to the existing page and preserves the open editor.\n");finish(Activity.RESULT_OK,result);return;}
        if(lyricsOnly){lyricsChecks(service);result.putString("stream","PASS: timed lyrics parse, auto-scroll, current-line highlight, paused stability, forward/backward seek and untimed text.\n");finish(Activity.RESULT_OK,result);return;}
        if(languageOnly){languageChecks(service,track);result.putString("stream","PASS: English default; English/French screens and web assets; settings preserved; language persistence; notification actions; user titles unchanged.\n");finish(Activity.RESULT_OK,result);return;}
        if(heroOnly){heroChecks();result.putString("stream","PASS: featured card only selects App music with artwork, rotates without immediate repeats, plays selected song, and stops outside home.\n");finish(Activity.RESULT_OK,result);return;}
        if(sortOnly){
            sortChecks(track);result.putString("stream","PASS: visible song names sorted A-Z consistently in App and web, including renamed songs and legacy numeric filenames.\n");finish(Activity.RESULT_OK,result);return;
        }
        if(deleteOnly){deleteChecks(service,track);result.putString("stream","All deletion checks passed.\n");finish(Activity.RESULT_OK,result);return;}
        if(copyOnly){copyChecks();result.putString("stream","All folder copy checks passed.\n");finish(Activity.RESULT_OK,result);return;}
        if(uploadOnly){uploadNameChecks();result.putString("stream","All upload hostname checks passed.\n");finish(Activity.RESULT_OK,result);return;}
        if(editorOnly){editorChecks(service,track);result.putString("stream","All editor checks passed.\n");finish(Activity.RESULT_OK,result);return;}
        if(artworkOnly){
            store.flag("fade",false,true);store.flag("lockscreen",true,true);
            runOnMainSync(()->service.play(tracks,0));await(()->service.ready&&service.playing(),5000);
            android.media.session.MediaSession session=(android.media.session.MediaSession)field(service,"session");
            android.graphics.Bitmap cover=session.getController().getMetadata().getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART);
            check(cover!=null&&cover.getWidth()==512,"MediaSession artwork missing");
            check(cover.getPixel(256,350)!=cover.getPixel(0,0),"Flame artwork is blank");
            android.service.notification.StatusBarNotification[] notifications=getTargetContext().getSystemService(NotificationManager.class).getActiveNotifications();
            check(notifications.length>0&&notifications[0].getNotification().getLargeIcon()!=null,"Notification artwork missing");
            runOnMainSync(service::pause);check(!service.playing(),"Pause failed");
            check(cover.sameAs(session.getController().getMetadata().getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART)),"Static artwork changed on pause");
            runOnMainSync(()->{service.mode("单曲循环");service.resume();});await(service::playing,5000);
            check(track.title.equals(session.getController().getMetadata().getString(android.media.MediaMetadata.METADATA_KEY_TITLE)),"Song metadata changed");
            getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
            report("static flame artwork in MediaSession and notification; pause/resume and song metadata preserved");
            check(session.getController().getPlaybackState().getCustomActions().stream().anyMatch(a->PlaybackService.ACTION_CLOSE.equals(a.getAction())),"Close action missing");
            runOnMainSync(()->session.setPlaybackState(service.notificationPlaybackState(true)));
            java.util.List<android.media.session.PlaybackState.CustomAction> samsungActions=session.getController().getPlaybackState().getCustomActions();
            check(samsungActions.size()==2&&PlaybackService.ACTION_REPEAT.equals(samsungActions.get(0).getAction())&&PlaybackService.ACTION_CLOSE.equals(samsungActions.get(1).getAction()),"Samsung custom-action order incorrect");
            check(service.notificationPlaybackState(false).getCustomActions().size()==1,"Other devices gained extra actions");
            session.getController().getTransportControls().sendCustomAction(PlaybackService.ACTION_REPEAT,null);
            await(()->service.mode().equals("列表循环"),2000);
            session.getController().getTransportControls().sendCustomAction(PlaybackService.ACTION_REPEAT,null);
            await(()->service.mode().equals("单曲循环"),2000);
            check(service.playing(),"Repeat action interrupted music");
            runOnMainSync(()->session.setPlaybackState(service.notificationPlaybackState(true)));
            report("Samsung action configuration: repeat first, close second; repeat callback toggles mode without stopping playback (One UI not emulated)");
            session.getController().getTransportControls().sendCustomAction(PlaybackService.ACTION_CLOSE,null);
            await(()->PlaybackService.instance==null,5000);
            check(getTargetContext().getSystemService(NotificationManager.class).getActiveNotifications().length==0,"Close left notification behind");
            check(Track.scan(getTargetContext()).size()==tracks.size(),"Close changed music files");
            report("system close action destroys playback service and removes notification without deleting music");
            result.putString("stream","All artwork checks passed.\n");finish(Activity.RESULT_OK,result);return;
        }
        if(waveformOnly){waveformChecks(service,tracks);result.putString("stream","All waveform checks passed.\n");finish(Activity.RESULT_OK,result);return;}

        store.playlist("Integration",Collections.singletonList(track.uri));check(new MusicStore(getTargetContext()).playlist("Integration").contains(track.uri),"Playlist not persistent");store.renamePlaylist("Integration","Integration renamed");check(store.playlist("Integration renamed").contains(track.uri),"Rename lost songs");store.deletePlaylist("Integration renamed");check(!store.playlistNames().contains("Integration renamed"),"Delete failed");
        store.remember("searchHistory","Test",20);store.remember("searchHistory","Test",20);check(Collections.frequency(store.list("searchHistory"),"Test")==1,"History duplicate");report("playlist persistence/rename/delete and search-history deduplication");
        store.put("mode","列表循环");store.flag("fade",true,true);store.put("fadeSeconds","1");
        runOnMainSync(()->service.play(tracks,0));await(()->service.ready&&service.playing(),5000);Thread.sleep(1300);check((float)field(service,"gain")>.95,"Fade-in incomplete");
        runOnMainSync(service::toggle);Thread.sleep(1400);check(!service.playing(),"Fade-out did not pause");store.flag("fade",false,true);
        store.flag("eq",true,true);runOnMainSync(()->service.preset("摇滚"));check(service.bands()>0,"No equalizer on test emulator");Equalizer eq=(Equalizer)field(service,"equalizer");check(eq.getEnabled(),"Equalizer not enabled");check(eq.getBandLevel((short)0)!=0,"Preset not applied");runOnMainSync(()->service.bandLevel(0,200));check(eq.getBandLevel((short)0)==200,"Custom level not applied");report("actual fade-in/fade-out and audio-engine equalizer preset/custom gain");
        store.put("lyrics:"+track.uri,"[00:00.00]第一行\n[00:01.50]第二行");invoke(activity,"loadLyrics",new Class[]{Track.class},track);check(((ArrayList<?>)field(activity,"lyrics")).size()==2,"LRC timestamps not parsed");report("timestamped LRC parsing");
        File archive=new File(getTargetContext().getCacheDir(),"integration-backup.zip");if(archive.exists())archive.delete();LibraryArchive.write(getTargetContext(),Uri.fromFile(archive),store.backup());
        await(()->{try(ZipFile zip=new ZipFile(archive)){return zip.getEntry("settings.json")!=null&&zip.size()>=2;}catch(IOException e){return false;}},10000);
        store.put("theme","极夜黑");LibraryArchive.read(getTargetContext(),Uri.fromFile(archive));
        await(()->!store.value("theme","").equals("极夜黑"),10000);check(Track.scan(getTargetContext()).size()==tracks.size(),"Restore duplicated music");report("ZIP backup and restore preserve preferences and music without duplicates");
        runOnMainSync(()->{service.mode("列表循环");service.resume();service.sleep(1);});check(service.sleepAt>0,"Timer not set");report("one-minute sleep timer started; waiting for actual stop");
        await(()->service.sleepAt==0&&!service.playing(),65000);report("sleep timer stops actual playback");
        result.putString("stream","All feature integration checks passed.\n");finish(Activity.RESULT_OK,result);
    }catch(Throwable e){result.putString("stream","FAIL: "+e+"\n");finish(Activity.RESULT_CANCELED,result);}}
    private void notificationReturnChecks(PlaybackService service,Track track)throws Exception{
        runOnMainSync(()->service.play(Collections.singletonList(track),0));await(service::playing,5000);
        invoke(activity,"tab",new Class[]{String.class},"设置");
        NotificationManager manager=getTargetContext().getSystemService(NotificationManager.class);
        await(()->manager.getActiveNotifications().length>0,5000);
        PendingIntent open=manager.getActiveNotifications()[0].getNotification().contentIntent;
        getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
        await(()->!(boolean)field(activity,"activityVisible"),5000);open.send();
        await(()->(boolean)field(activity,"activityVisible"),5000);check("设置".equals(field(activity,"page")),"Notification reset the page");
        android.media.session.MediaSession session=(android.media.session.MediaSession)field(service,"session");
        PendingIntent miniOpen=session.getController().getSessionActivity();
        check(miniOpen!=null&&miniOpen.equals(open),"Mini player and notification must share the return intent");
        String playlist="Notification return check";store.playlist(playlist,Collections.singletonList(track.uri));
        try{
            invoke(activity,"tab",new Class[]{String.class},"播放列表");
            runOnMainSync(()->{try{Field f=MainActivity.class.getDeclaredField("playlistName");f.setAccessible(true);f.set(activity,playlist);}catch(Exception e){throw new RuntimeException(e);}});
            invoke(activity,"go",new Class[]{String.class},"歌单详情");
            getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);
            await(()->!(boolean)field(activity,"activityVisible"),5000);miniOpen.send();
            await(()->(boolean)field(activity,"activityVisible"),5000);
            check("歌单详情".equals(field(activity,"page"))&&playlist.equals(field(activity,"playlistName")),"Mini player lost playlist detail");
            ActivityMonitor recreated=addMonitor(MainActivity.class.getName(),null,false);
            runOnMainSync(()->activity.recreate());
            MainActivity restored=(MainActivity)waitForMonitorWithTimeout(recreated,5000);removeMonitor(recreated);
            check(restored!=null,"Activity recreation missing");activity=restored;waitForIdleSync();
            check("歌单详情".equals(field(activity,"page"))&&playlist.equals(field(activity,"playlistName")),"Recreation lost playlist detail");
            invoke(activity,"back",new Class[]{});check("播放列表".equals(field(activity,"page")),"Recreation lost back navigation");
        }finally{store.deletePlaylist(playlist);}
        ActivityMonitor monitor=addMonitor(TrackEditorActivity.class.getName(),null,false);
        invoke(activity,"editTrack",new Class[]{Track.class},track);
        TrackEditorActivity editor=(TrackEditorActivity)waitForMonitorWithTimeout(monitor,5000);removeMonitor(monitor);check(editor!=null,"Editor missing");
        android.widget.EditText input=(android.widget.EditText)field(editor,"name");runOnMainSync(()->input.setText("Unsaved notification return check"));
        getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);waitForIdleSync();open.send();
        await(()->editor.hasWindowFocus(),5000);check("Unsaved notification return check".contentEquals(input.getText()),"Editor draft lost");
        runOnMainSync(()->{editor.finish();service.pause();});
    }
    private void playlistOrderChecks()throws Exception{
        String original=store.value("playlists","{}"),savedOrder=store.value("playlistOrder",null),savedFavorites=store.value("favorites",null);
        try{
            store.put("playlists","{}");store.list("playlistOrder",Collections.emptyList());
            store.playlist("A",Arrays.asList("song-a","song-b"));store.playlist("B",Collections.emptyList());
            check(store.playlistEntries().equals(Arrays.asList("favorites","playlist:A","playlist:B")),"Legacy order changed");
            store.movePlaylistTo("playlist:B","playlist:A");store.movePlaylistTo("favorites","playlist:B");
            check(new MusicStore(getTargetContext()).playlistEntries().equals(Arrays.asList("playlist:B","favorites","playlist:A")),"Order not persisted");
            store.movePlaylist("playlist:B",-1);store.movePlaylist("playlist:A",1);store.movePlaylist("missing",1);
            check(store.playlistNames().equals(Arrays.asList("B","A")),"Boundary move changed order");
            store.renamePlaylist("B","Renamed");check(store.playlistEntries().get(0).equals("playlist:Renamed"),"Rename lost position");
            check(store.playlist("A").equals(Arrays.asList("song-a","song-b")),"Reorder changed songs");
            store.playlist("A",Arrays.asList("song-a","song-b","song-c"));
            store.movePlaylistTrack("A","song-a","song-c");
            check(new MusicStore(getTargetContext()).playlist("A").equals(Arrays.asList("song-b","song-c","song-a")),"Song order not persisted");
            store.movePlaylistTrack("A","song-a","song-b");
            store.movePlaylistTrack("A","missing","song-b");store.movePlaylistTrack("A","song-b","song-b");
            check(store.playlist("A").equals(Arrays.asList("song-a","song-b","song-c")),"Upward or invalid song move failed");
            store.list("favorites",Arrays.asList("song-a","song-b"));store.movePlaylistTrack(null,"song-b","song-a");
            check(store.list("favorites").equals(Arrays.asList("song-b","song-a")),"Favorites reorder failed");
            store.deletePlaylist("Renamed");store.playlist("C",Collections.emptyList());
            check(store.playlistEntries().equals(Arrays.asList("favorites","playlist:A","playlist:C")),"Delete or append order incorrect");
            store.list("playlistOrder",Arrays.asList("missing","playlist:A","playlist:A"));
            check(store.playlistEntries().equals(Arrays.asList("playlist:A","favorites","playlist:C")),"Stale or duplicate order entries not reconciled");
        }finally{if(savedFavorites==null)store.prefs.edit().remove("favorites").apply();else store.put("favorites",savedFavorites);store.put("playlists",original);if(savedOrder==null)store.prefs.edit().remove("playlistOrder").apply();else store.put("playlistOrder",savedOrder);}
    }
    private void lyricsChecks(PlaybackService service)throws Exception{
        runOnMainSync(()->{
            for(float fontScale:new float[]{1f,1.6f}){
                android.content.res.Configuration config=new android.content.res.Configuration(getTargetContext().getResources().getConfiguration());config.fontScale=fontScale;
                Context context=getTargetContext().createConfigurationContext(config);
                for(int widthDp:new int[]{220,320}){
                    String sentence="I remember date and time September twenty second Sunday twenty five after nine";
                    LyricsView sample=new LyricsView(context,LrcLyrics.parse("[00:00.00]"+sentence),"",0xFF00FF00,0xFFAAAAAA);sample.position(1000,false);
                    float density=context.getResources().getDisplayMetrics().density;int width=Math.round(widthDp*density),height=Math.round(260*density);
                    for(int pass=0;pass<2;pass++){sample.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(height,android.view.View.MeasureSpec.EXACTLY));sample.layout(0,0,width,height);}
                    android.widget.LinearLayout content=(android.widget.LinearLayout)sample.getChildAt(0);android.widget.TextView row=(android.widget.TextView)content.getChildAt(0);android.text.Layout layout=row.getLayout();
                    check(layout.getLineCount()>1,"Long active lyric did not wrap");check(layout.getLineEnd(layout.getLineCount()-1)==sentence.length(),"Lyric ending truncated");
                    check(row.getScaleX()==1f&&row.getScaleY()==1f,"Lyric transformed outside layout");
                    check(Math.abs(row.getTextSize()-android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,23,context.getResources().getDisplayMetrics()))<1,"Active lyric size lost");
                    for(int line=0;line<layout.getLineCount();line++){
                        check(layout.getLineLeft(line)>=-1&&layout.getLineRight(line)<=layout.getWidth()+1,"Lyric clipped horizontally");
                        check(Math.abs(layout.getLineLeft(line)+layout.getLineRight(line)-layout.getWidth())<2,"Lyric not centered");
                    }
                }
            }
        });
        ArrayList<LrcLyrics.Line> parsed=LrcLyrics.parse("[offset:500]\n[00:03.00]Third\n[00:01.00][00:02.00]Repeat\n[00:02.00]Translation");
        check(parsed.size()==3&&parsed.get(0).at==500&&parsed.get(1).at==1500&&parsed.get(1).text.equals("Repeat\nTranslation"),"LRC timestamps/offset/repeated tags not parsed");
        check(LrcLyrics.active(parsed,0)==-1&&LrcLyrics.active(parsed,1600)==1,"Active line lookup incorrect");check(LrcLyrics.parse("plain text\nwithout timestamps").isEmpty(),"TXT marked as timed");
        File fixture=new File(getTargetContext().getCacheDir(),"lyrics-check.wav");int samples=8000*20;
        java.nio.ByteBuffer wav=java.nio.ByteBuffer.allocate(44+samples*2).order(java.nio.ByteOrder.LITTLE_ENDIAN);wav.put("RIFF".getBytes("US-ASCII")).putInt(36+samples*2).put("WAVEfmt ".getBytes("US-ASCII")).putInt(16).putShort((short)1).putShort((short)1).putInt(8000).putInt(16000).putShort((short)2).putShort((short)16).put("data".getBytes("US-ASCII")).putInt(samples*2);java.nio.file.Files.write(fixture.toPath(),wav.array());
        Track track=Track.fromFile(fixture);boolean oldLyrics=store.flag("lyrics",true),oldFade=store.flag("fade",false);String oldMode=service.mode();
        try{
            StringBuilder lrc=new StringBuilder();for(int i=0;i<20;i++)lrc.append(String.format(Locale.ROOT,"[00:%02d.00]Line %d\n",i,i));store.put("lyrics:"+track.uri,lrc.toString());store.flag("lyrics",true,true);store.flag("fade",false,true);
            runOnMainSync(()->{service.mode("顺序播放");service.play(Collections.singletonList(track),0);});await(()->service.ready&&service.playing(),5000);invoke(activity,"tab",new Class[]{String.class},"正在播放");
            LyricsView view=(LyricsView)field(activity,"lyricsView");check(view!=null,"Lyrics viewport missing");check(view.getBackground()==null,"Lyrics still have a card background");await(()->(int)field(view,"activeIndex")>=2,4000);check(view.getScrollY()>0,"Playback did not scroll lyrics");check(new android.graphics.Rect(0,0,view.getWidth(),view.getHeight()).equals(view.getClipBounds()),"Lyrics viewport must clip overflowing text");
            runOnMainSync(()->{service.pause();service.seek(12000);});await(()->(int)field(view,"activeIndex")==12,3000);Thread.sleep(400);int position=view.getScrollY();check(position>200,"Seek did not center later lyrics");
            ArrayList<?> rows=(ArrayList<?>)field(view,"rows");android.view.View currentLine=(android.view.View)rows.get(12);int target=view.getHeight()/2-Math.round(52*view.getResources().getDisplayMetrics().density);check(Math.abs(currentLine.getTop()+currentLine.getHeight()/2-view.getScrollY()-target)<=2,"Current lyric was not lifted by one row");check(((android.widget.TextView)rows.get(12)).isSelected()&&!((android.widget.TextView)rows.get(2)).isSelected(),"Highlight not moved");check(Math.abs(((android.widget.TextView)rows.get(12)).getScaleX()-1f)<.01f&&Math.abs(((android.widget.TextView)rows.get(2)).getScaleX()-1f)<.01f,"Lyrics must not scale beyond measured bounds");Thread.sleep(800);check(view.getScrollY()==position,"Paused lyrics moved");
            runOnMainSync(()->service.seek(1000));await(()->(int)field(view,"activeIndex")==1&&view.getScrollY()<position,3000);
            store.put("lyrics:"+track.uri,"Plain lyrics\nSecond line");runOnMainSync(()->{try{Field f=MainActivity.class.getDeclaredField("lyricsTrack");f.setAccessible(true);f.set(activity,"");}catch(Exception e){throw new RuntimeException(e);}});invoke(activity,"render",new Class[]{});
            LyricsView plain=(LyricsView)field(activity,"lyricsView");check(((ArrayList<?>)field(plain,"rows")).isEmpty(),"Plain text got timed rows");
            store.put("lyrics:"+track.uri,"");runOnMainSync(()->{try{Field f=MainActivity.class.getDeclaredField("lyricsTrack");f.setAccessible(true);f.set(activity,"");}catch(Exception e){throw new RuntimeException(e);}});invoke(activity,"render",new Class[]{});check(field(activity,"lyricsView")==null,"Clearing lyrics left stale viewport");
        }finally{runOnMainSync(()->{service.removeTrack(track.uri);service.mode(oldMode);});store.prefs.edit().remove("lyrics:"+track.uri).apply();store.flag("lyrics",oldLyrics,true);store.flag("fade",oldFade,true);fixture.delete();}
    }
    private void gatherText(android.view.View view,List<String> out){if(view instanceof android.widget.TextView)out.add(((android.widget.TextView)view).getText().toString());if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;for(int i=0;i<group.getChildCount();i++)gatherText(group.getChildAt(i),out);}}
    private ArrayList<String> visibleTexts()throws Exception{ArrayList<String> out=new ArrayList<>();runOnMainSync(()->{try{gatherText((android.view.View)field(activity,"root"),out);}catch(Exception e){throw new RuntimeException(e);}});return out;}
    private void languageChecks(PlaybackService service,Track track)throws Exception{
        String old=store.value("language","en"),theme=store.value("theme",""),mode=store.value("mode",""),playlists=store.value("playlists","");
        try{
            store.prefs.edit().remove("language").commit();check(I18n.language().equals("en")&&I18n.t("首页").equals("Home"),"English not default");
            for(String language:new String[]{"en","fr"}){
                I18n.language(language);check(new MusicStore(getTargetContext()).value("language","").equals(language),"Language not persisted");
                for(String page:new String[]{"首页","设置","主题","播放列表","播放设置","均衡器","上传音乐（Web）"}){
                    invoke(activity,"tab",new Class[]{String.class},page);ArrayList<String> texts=visibleTexts();check(texts.contains(I18n.t(page)),"Localized screen title missing: "+page);
                    for(String value:texts)if(value.matches(".*[\u4e00-\u9fff].*")){
                        boolean userData=Track.scan(getTargetContext()).stream().anyMatch(t->value.contains(t.title)||value.contains(t.artist)||value.contains(t.album));
                        check(userData,"Untranslated UI: "+page+" / "+value);
                    }
                }
                for(String category:new String[]{"歌曲","歌手","专辑","文件夹"}){
                    runOnMainSync(()->{try{Field f=MainActivity.class.getDeclaredField("category");f.setAccessible(true);f.set(activity,category);}catch(Exception e){throw new RuntimeException(e);}});
                    invoke(activity,"tab",new Class[]{String.class},"音乐库");check(visibleTexts().contains(I18n.t(category)),"Library tab not translated");
                }
                try(InputStream in=getTargetContext().getAssets().open(I18n.webAsset())){String html=new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);check(html.contains("lang=\""+language+"\""),"Web language mismatch");check(!java.util.regex.Pattern.compile("[\u4e00-\u9fff]").matcher(html).find(),"Untranslated web text");}
                android.media.session.PlaybackState state=service.notificationPlaybackState(true);check(state.getCustomActions().get(1).getName().equals(I18n.t("关闭")),"Notification action not translated");
                Track userSong=new Track("设置","歌手","专辑","App 音乐",track.uri,track.duration);
                check(userSong.title.equals("设置")&&I18n.t("not a UI key").equals("not a UI key"),"User metadata translated");
            }
            check(theme.equals(store.value("theme",""))&&mode.equals(store.value("mode",""))&&playlists.equals(store.value("playlists","")),"Language changed stored preferences");
        }finally{I18n.language(old);invoke(activity,"tab",new Class[]{String.class},"首页");}
    }
    private void heroChecks()throws Exception{
        Context c=getTargetContext();ArrayList<Track> fixtures=new ArrayList<>();File cover=new File(c.getCacheDir(),"hero-cover.png"),external=new File(c.getCacheDir(),"hero-external.wav");
        try{
            android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(80,80,android.graphics.Bitmap.Config.ARGB_8888);bitmap.eraseColor(android.graphics.Color.CYAN);try(OutputStream out=new FileOutputStream(cover)){bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
            java.nio.ByteBuffer wav=java.nio.ByteBuffer.allocate(16044).order(java.nio.ByteOrder.LITTLE_ENDIAN);wav.put("RIFF".getBytes("US-ASCII")).putInt(16036).put("WAVEfmt ".getBytes("US-ASCII")).putInt(16).putShort((short)1).putShort((short)1).putInt(8000).putInt(16000).putShort((short)2).putShort((short)16).put("data".getBytes("US-ASCII")).putInt(16000);
            for(int i=0;i<3;i++){File f=new File(Track.directory(c),UUID.randomUUID()+"_hero.wav");java.nio.file.Files.write(f.toPath(),wav.array());Track t=Track.fromFile(f);fixtures.add(t);if(i<2)TrackEdits.save(c,t,"Hero "+i,"Artist","Album",cover,false);}
            java.nio.file.Files.write(external.toPath(),wav.array());Track outside=Track.fromFile(external);TrackEdits.save(c,outside,"External","Artist","Album",cover,false);
            check(FeaturedMusic.choose(c,Arrays.asList(outside,fixtures.get(2)),"")==null,"External or no-art song selected");
            FeaturedMusic first=FeaturedMusic.choose(c,fixtures,"");check(first!=null&&!first.track.uri.equals(fixtures.get(2).uri),"Missing real cover");FeaturedMusic next=FeaturedMusic.choose(c,fixtures,first.track.uri);check(next!=null&&!next.track.uri.equals(first.track.uri),"Repeated featured track");first.artwork.recycle();next.artwork.recycle();
            await(()->!(boolean)field(activity,"scanning"),10000);
            runOnMainSync(()->{try{Field f=MainActivity.class.getDeclaredField("tracks");f.setAccessible(true);f.set(activity,new ArrayList<>(fixtures));}catch(Exception e){throw new RuntimeException(e);}});
            invoke(activity,"tab",new Class[]{String.class},"首页");await(()->fixtures.stream().anyMatch(t->{try{return t.uri.equals(field(activity,"featuredUri"));}catch(Exception e){return false;}}),5000);
            String firstUri=(String)field(activity,"featuredUri");await(()->!firstUri.equals(field(activity,"featuredUri")),11000);
            String selected=(String)field(activity,"featuredUri");android.view.View hero=(android.view.View)field(activity,"homeHero");runOnMainSync(hero::performClick);await(()->PlaybackService.instance.current()!=null&&selected.equals(PlaybackService.instance.current().uri),3000);
            check(field(activity,"homeHero")==null,"Card retained outside home");runOnMainSync(()->{for(Track t:fixtures)PlaybackService.instance.removeTrack(t.uri);});
        }finally{
            for(Track t:fixtures)MusicFiles.delete(c,t);
            String uri=Uri.fromFile(external).toString();File custom=TrackEdits.cover(c,uri);if(custom!=null)custom.delete();store.prefs.edit().remove("title:"+uri).remove("artist:"+uri).remove("album:"+uri).remove("cover:"+uri).apply();cover.delete();external.delete();
        }
    }
    private void sortChecks(Track original)throws Exception{
        Context c=getTargetContext();ArrayList<Track> fixtures=new ArrayList<>();
        String[] titles={"Cavalleria rusticana", "The day you went away", "facile", "Abi Bernadoth - Regardez-Moi", "Always Remember Us This", "Ava Max - Kings Queens", "Chandelier", "Close To The Sun", "Come Alive", "Encore un soir"};
        try{
            for(int i=0;i<titles.length;i++){
                File f=new File(Track.directory(c),UUID.randomUUID()+"_"+i);
                try(InputStream in=c.getContentResolver().openInputStream(Uri.parse(original.uri))){java.nio.file.Files.copy(in,f.toPath());}
                Track t=Track.fromFile(f);fixtures.add(t);TrackEdits.save(c,t,titles[i],"Test","Test",null,false);
            }
            assertSortedLibraries(c,fixtures,Arrays.asList(titles[3],titles[4],titles[5],titles[0],titles[6],titles[7],titles[8],titles[9],titles[2],titles[1]));
            TrackEdits.save(c,fixtures.get(1),"aardvark","Test","Test",null,false);
            assertSortedLibraries(c,fixtures,Arrays.asList("aardvark",titles[3],titles[4],titles[5],titles[0],titles[6],titles[7],titles[8],titles[9],titles[2]));
        }finally{for(Track t:fixtures)MusicFiles.delete(c,t);}
    }
    private void assertSortedLibraries(Context c,List<Track> fixtures,List<String> expected)throws Exception{
        Set<String> fixtureUris=new HashSet<>();for(Track t:fixtures)fixtureUris.add(t.uri);
        ArrayList<String> actual=new ArrayList<>(),ids=new ArrayList<>();Track previous=null;
        for(Track t:Track.scan(c))if(t.isAppMusic(c)){
            if(previous!=null)check(Track.NAME_ORDER.compare(previous,t)<=0,"Native title order incorrect");previous=t;
            ids.add(WebLibrary.id(new File(Uri.parse(t.uri).getPath())));if(fixtureUris.contains(t.uri))actual.add(t.title);
        }
        check(actual.equals(expected),"Screenshot title sequence incorrect: "+actual);
        org.json.JSONArray web=WebLibrary.list(c);check(web.length()==ids.size(),"Web count mismatch");
        for(int i=0;i<web.length();i++)check(web.getJSONObject(i).getString("id").equals(ids.get(i)),"Web order differs from App");
    }
    private void deleteChecks(PlaybackService service,Track original)throws Exception{
        Context c=getTargetContext();File file=new File(Track.directory(c),UUID.randomUUID()+"_delete-check.wav");
        File external=new File(c.getCacheDir(),"delete-external-check.wav");String name="Delete check "+UUID.randomUUID();
        try{
            try(InputStream in=c.getContentResolver().openInputStream(Uri.parse(original.uri))){java.nio.file.Files.copy(in,file.toPath());}
            java.nio.file.Files.copy(file.toPath(),external.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Track target=Track.fromFile(file);Track outside=Track.fromFile(external);
            boolean rejected=false;try{MusicFiles.delete(c,outside);}catch(IOException e){rejected=true;}check(rejected&&external.isFile(),"External music deletion allowed");
            TrackEdits.save(c,target,"Delete fixture","Artist","Album",null,false);
            store.playlist(name,Arrays.asList(original.uri,target.uri,target.uri));store.like(target.uri);store.remember("recent",target.uri,100);store.put("lyrics:"+target.uri,"fixture");
            runOnMainSync(()->service.play(Arrays.asList(target,original,target),1));await(()->service.ready,5000);
            runOnMainSync(()->service.removeTrack(target.uri));check(service.queue.size()==1&&service.current().uri.equals(original.uri),"Removing noncurrent duplicates disturbed current");
            runOnMainSync(()->service.play(Arrays.asList(target,original),0));await(()->service.ready,5000);
            invoke(activity,"deleteTrack",new Class[]{Track.class},target);await(()->service.ready&&service.current().uri.equals(original.uri),5000);
            check(!file.exists()&&external.isFile(),"Deleted wrong file");check(store.playlist(name).equals(Collections.singletonList(original.uri)),"Playlist references not cleaned");
            check(!store.liked(target.uri)&&!store.list("recent").contains(target.uri)&&!store.prefs.contains("lyrics:"+target.uri)&&!store.prefs.contains("title:"+target.uri),"Associated data not cleaned");
            runOnMainSync(()->service.play(Collections.singletonList(outside),0));await(()->service.ready,5000);runOnMainSync(()->service.removeTrack(outside.uri));
            check(service.current()==null&&!service.ready&&!service.playing()&&service.queue.isEmpty(),"Empty queue did not stop");
            check(c.getSystemService(NotificationManager.class).getActiveNotifications().length==0,"Empty queue left notification");
            report("external files protected; deletion removes audio, metadata, favorites, history and playlist references; current/noncurrent/duplicate/last queue entries handled");
        }finally{file.delete();external.delete();store.deletePlaylist(name);}
    }
    private void copyChecks()throws Exception{
        Context c=getTargetContext();File fixture=new File(c.getCacheDir(),"copy-check.wav");
        Set<String> before=new HashSet<>();for(Track t:Track.scan(c))before.add(t.uri);
        try{
            int rate=8000,count=8000;java.nio.ByteBuffer data=java.nio.ByteBuffer.allocate(44+count*2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            data.put("RIFF".getBytes("US-ASCII")).putInt(36+count*2).put("WAVEfmt ".getBytes("US-ASCII")).putInt(16).putShort((short)1).putShort((short)1).putInt(rate).putInt(rate*2).putShort((short)2).putShort((short)16).put("data".getBytes("US-ASCII")).putInt(count*2);
            Random random=new Random();while(data.hasRemaining())data.putShort((short)random.nextInt());
            java.nio.file.Files.write(fixture.toPath(),data.array());Track source=Track.fromFile(fixture);
            check(!source.isAppMusic(c),"Folder label incorrectly accepted as App membership");
            MusicCopier.Result r=MusicCopier.copy(c,Arrays.asList(source,source));check(r.copied==1&&r.skipped==1&&r.failed==0,"Batch duplicate failed");
            r=MusicCopier.copy(c,Collections.singletonList(source));check(r.skipped==1&&r.copied==0,"Repeat copy not skipped");
            check(Arrays.equals(data.array(),java.nio.file.Files.readAllBytes(fixture.toPath())),"Source changed");
            ArrayList<Track> added=new ArrayList<>();for(Track t:Track.scan(c))if(!before.contains(t.uri))added.add(t);
            check(added.size()==1&&added.get(0).isAppMusic(c)&&added.get(0).title.equals(source.title),"Copy metadata or location incorrect");
            Method filter=MainActivity.class.getDeclaredMethod("appTracks",List.class);filter.setAccessible(true);
            ArrayList<?> filtered=(ArrayList<?>)filter.invoke(activity,Arrays.asList(source,added.get(0)));check(filtered.size()==1&&filtered.get(0)==added.get(0),"Playlist admits external file");
            data.putShort(44,(short)(data.getShort(44)+1));java.nio.file.Files.write(fixture.toPath(),data.array());
            r=MusicCopier.copy(c,Collections.singletonList(source));check(r.copied==1&&r.skipped==0,"Different content with same name was skipped");
            java.nio.file.Files.write(fixture.toPath(),new byte[]{1,2,3});r=MusicCopier.copy(c,Collections.singletonList(source));check(r.failed==1,"Invalid audio published");
            for(File f:Track.directory(c).listFiles())check(!f.getName().endsWith(".part"),"Partial file leaked");
            report("copy preserves source and title; batch/repeat duplicates skipped; same-name different-content retained; invalid audio cleaned; playlists exclude external files");
        }finally{
            fixture.delete();for(Track t:Track.scan(c))if(!before.contains(t.uri)&&t.isAppMusic(c)){new File(Uri.parse(t.uri).getPath()).delete();store.prefs.edit().remove("title:"+t.uri).remove("artist:"+t.uri).remove("album:"+t.uri).commit();}
        }
    }
    private long screenshotHash(android.view.View view)throws Exception{
        int[] rect=new int[4];runOnMainSync(()->{int[] location=new int[2];view.getLocationOnScreen(location);rect[0]=location[0];rect[1]=location[1];rect[2]=view.getWidth();rect[3]=view.getHeight();});
        android.graphics.Bitmap image=getUiAutomation().takeScreenshot();check(image!=null,"Screenshot unavailable");
        int[] pixels=new int[rect[2]*rect[3]];image.getPixels(pixels,0,rect[2],rect[0],rect[1],rect[2],rect[3]);image.recycle();return Arrays.hashCode(pixels);
    }
    private String uploadRequest(String ip,String host,String token)throws Exception{
        try(java.net.Socket socket=new java.net.Socket(ip,8080)){
            socket.setSoTimeout(3000);socket.getOutputStream().write(("GET /"+token+" HTTP/1.1\r\nHost: "+host+":8080\r\nConnection: close\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return new BufferedReader(new InputStreamReader(socket.getInputStream())).readLine();
        }
    }
    private void uploadNameChecks()throws Exception{
        invoke(activity,"startUpload",new Class[]{});UploadServer server=(UploadServer)field(activity,"upload");check(server!=null,"Upload server did not start");
        try{
            await(()->server.url().contains(".local:"),15000);
            javax.jmdns.impl.JmDNSImpl responder=(javax.jmdns.impl.JmDNSImpl)field(field(server,"localName"),"dns");
            check(responder.isAnnounced(),"URL exposed before mDNS announcement");
            java.net.URI url=java.net.URI.create(server.url());String host=url.getHost();
            check(host.startsWith("localmusic")&&host.endsWith(".local"),"Invalid local hostname");check(server.token.matches("[1-9][0-9]{3}"),"Token format changed");
            java.net.InetAddress ip=java.net.InetAddress.getByName(UploadServer.address());
            ByteArrayOutputStream query=new ByteArrayOutputStream();DataOutputStream dns=new DataOutputStream(query);
            dns.writeShort(1234);dns.writeShort(0);dns.writeShort(1);dns.writeShort(0);dns.writeShort(0);dns.writeShort(0);
            for(String label:host.split("\\.")){byte[] bytes=label.getBytes("UTF-8");dns.writeByte(bytes.length);dns.write(bytes);}dns.writeByte(0);dns.writeShort(1);dns.writeShort(0x8001);
            boolean resolved=false;
            try(java.net.MulticastSocket socket=new java.net.MulticastSocket(new java.net.InetSocketAddress(ip,0))){
                socket.setNetworkInterface(java.net.NetworkInterface.getByInetAddress(ip));socket.setLoopbackMode(false);socket.setTimeToLive(255);socket.setSoTimeout(4000);
                byte[] q=query.toByteArray();socket.send(new java.net.DatagramPacket(q,q.length,java.net.InetAddress.getByName("224.0.0.251"),5353));
                long deadline=SystemClock.elapsedRealtime()+6000;
                while(!resolved&&SystemClock.elapsedRealtime()<deadline){byte[] bytes=new byte[9000];java.net.DatagramPacket answer=new java.net.DatagramPacket(bytes,bytes.length);socket.receive(answer);
                    // Legacy unicast reply must echo the ID and contain an A/IN record for our IP.
                    if(answer.getLength()<12||(bytes[2]&128)==0)continue;
                    byte[] address=ip.getAddress();for(int at=12;at+14<=answer.getLength();at++)if(bytes[at]==0&&bytes[at+1]==1&&(bytes[at+2]&127)==0&&bytes[at+3]==1&&bytes[at+8]==0&&bytes[at+9]==4){boolean matches=true;for(int k=0;k<4;k++)matches&=bytes[at+10+k]==address[k];if(matches){resolved=true;break;}}
                }
            }
            check(resolved,"mDNS A record did not resolve");
            check(uploadRequest(ip.getHostAddress(),host,server.token).contains("200"),"Named HTTP host failed");
            check(uploadRequest(ip.getHostAddress(),host,"wrong").contains("403"),"Token protection failed");
            report("real multicast DNS query resolves local hostname to device address; named Host header works and four-digit token remains enforced");
        }finally{
            Object name=field(server,"localName");invoke(activity,"stopUpload",new Class[]{});
            await(()->field(name,"dns")==null&&field(name,"lock")==null,15000);
            boolean closed=false;try(java.net.Socket ignored=new java.net.Socket("127.0.0.1",8080)){}catch(IOException expected){closed=true;}check(closed,"HTTP receiver still running");report("stop closes HTTP receiver, mDNS responder and multicast lock");
        }
    }
    private void editorChecks(PlaybackService service,Track original)throws Exception{
        File song=new File(Track.directory(getTargetContext()),UUID.randomUUID()+"_edit-test.wav");
        try(InputStream in=getTargetContext().getContentResolver().openInputStream(Uri.parse(original.uri));OutputStream out=new FileOutputStream(song)){byte[] buf=new byte[8192];for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);}
        Track track=Track.fromFile(song);long originalSize=song.length();File image=new File(getTargetContext().getCacheDir(),"editor-test.png"),archive=new File(getTargetContext().getCacheDir(),"editor-backup.zip");
        android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(1600,1200,android.graphics.Bitmap.Config.ARGB_8888);bitmap.eraseColor(0xFF20BFA0);try(OutputStream out=new FileOutputStream(image)){bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
        try{
            runOnMainSync(()->{service.mode("单曲循环");service.play(Collections.singletonList(track),0);});await(service::playing,5000);
            ActivityMonitor monitor=addMonitor(TrackEditorActivity.class.getName(),null,false);
            invoke(activity,"editTrack",new Class[]{Track.class},track);
            TrackEditorActivity editor=(TrackEditorActivity)waitForMonitorWithTimeout(monitor,5000);removeMonitor(monitor);check(editor!=null,"Editor did not open");
            android.widget.EditText name=(android.widget.EditText)field(editor,"name");
            runOnMainSync(()->name.setText("   "));invoke(editor,"save",new Class[]{});check(name.getError()!=null&&!editor.isFinishing(),"Empty title accepted");
            runOnMainSync(()->{try{name.setText("编辑后的歌曲");((android.widget.EditText)field(editor,"artist")).setText("测试歌手");((android.widget.EditText)field(editor,"album")).setText("测试专辑");}catch(Exception e){throw new RuntimeException(e);}});
            invoke(editor,"onActivityResult",new Class[]{int.class,int.class,Intent.class},1,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(image)));
            await(()->field(editor,"draft")!=null&&!(boolean)field(editor,"busy"),5000);
            invoke(editor,"save",new Class[]{});await(editor::isFinishing,5000);
            Track edited=Track.scan(getTargetContext()).stream().filter(t->t.uri.equals(track.uri)).findFirst().get();
            check(edited.title.equals("编辑后的歌曲")&&edited.artist.equals("测试歌手")&&edited.album.equals("测试专辑"),"Metadata not persisted across rescan");
            android.graphics.Bitmap cover=edited.artwork(getTargetContext());check(cover!=null&&cover.getWidth()==800&&cover.getHeight()==600,"Cover import not resized/persisted");check(cover.getPixel(400,300)==0xFF20BFA0,"Wrong cover pixels");cover.recycle();
            check(service.current().title.equals(edited.title)&&service.playing(),"Editing interrupted playback or left stale title");
            android.media.session.MediaSession session=(android.media.session.MediaSession)field(service,"session");check(edited.title.equals(session.getController().getMetadata().getString(android.media.MediaMetadata.METADATA_KEY_TITLE)),"Notification title stale");check(song.length()==originalSize,"Original audio changed");report("editor validates title; image selection decodes/resizes; saved title/artist/album/cover persist and current playback metadata updates");
            monitor=addMonitor(TrackEditorActivity.class.getName(),null,false);invoke(activity,"editTrack",new Class[]{Track.class},edited);TrackEditorActivity cancelled=(TrackEditorActivity)waitForMonitorWithTimeout(monitor,5000);removeMonitor(monitor);
            runOnMainSync(()->{try{((android.widget.EditText)field(cancelled,"name")).setText("不保存");cancelled.finish();}catch(Exception e){throw new RuntimeException(e);}});
            check(TrackEdits.apply(getTargetContext(),track).title.equals(edited.title),"Cancel saved changes");
            LibraryArchive.write(getTargetContext(),Uri.fromFile(archive),store.backup());File savedCover=TrackEdits.cover(getTargetContext(),track.uri);check(savedCover!=null&&savedCover.delete(),"Cannot prepare restore test");
            LibraryArchive.read(getTargetContext(),Uri.fromFile(archive));check(edited.artwork(getTargetContext())!=null,"Backup omitted custom cover");
            TrackEdits.save(getTargetContext(),edited,edited.title,edited.artist,edited.album,null,true);check(TrackEdits.cover(getTargetContext(),track.uri)==null,"Restore original cover failed");report("cancel leaves data unchanged; backup restores custom covers; original-cover reset works");
        }finally{
            runOnMainSync(service::pause);File saved=TrackEdits.cover(getTargetContext(),track.uri);if(saved!=null)saved.delete();
            store.prefs.edit().remove("title:"+track.uri).remove("artist:"+track.uri).remove("album:"+track.uri).remove("cover:"+track.uri).commit();song.delete();image.delete();archive.delete();
        }
    }
    private float waveLevel(PlaybackWaveView wave){
        float[] result={0};runOnMainSync(()->{try{for(float level:(float[])field(wave,"levels"))result[0]=Math.max(result[0],level);}catch(Exception e){throw new RuntimeException(e);}});return result[0];
    }
    private void waveformChecks(PlaybackService service,ArrayList<Track> tracks)throws Exception{
        // A real PCM fixture: tone, digital silence, tone. Tests correlate bars with audio content.
        File fixture=new File(getTargetContext().getCacheDir(),"rhythm-check.wav");
        int rate=44100,count=rate*8;
        java.nio.ByteBuffer data=java.nio.ByteBuffer.allocate(44+count*2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        data.put("RIFF".getBytes("US-ASCII")).putInt(36+count*2).put("WAVEfmt ".getBytes("US-ASCII")).putInt(16).putShort((short)1).putShort((short)1).putInt(rate).putInt(rate*2).putShort((short)2).putShort((short)16).put("data".getBytes("US-ASCII")).putInt(count*2);
        for(int i=0;i<count;i++)data.putShort((short)((i>=rate*2&&i<rate*4)?0:Math.sin(2*Math.PI*440*i/rate)*24000));
        try(FileOutputStream out=new FileOutputStream(fixture)){out.write(data.array());}
        Track tone=Track.fromFile(fixture);
        android.media.AudioManager manager=getTargetContext().getSystemService(android.media.AudioManager.class);
        int oldVolume=manager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC);
        manager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,manager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC),0);
        try{
            store.flag("fade",false,true);store.flag("background",true,true);
            runOnMainSync(()->{service.mode("列表循环");service.play(Arrays.asList(tone,tone),0);});await(()->service.ready&&service.playing(),5000);
            invoke(activity,"go",new Class[]{String.class},"正在播放");Thread.sleep(300);
            PlaybackWaveView wave=(PlaybackWaveView)field(activity,"wave");
            await(()->waveLevel(wave)>.1f,3000);report("actual tone produces nonzero waveform amplitude");
            runOnMainSync(()->service.seek(2500));Thread.sleep(500);await(()->waveLevel(wave)<.02f,1500);report("digital silence flattens waveform");
            runOnMainSync(()->service.seek(4500));await(()->waveLevel(wave)>.1f,2000);report("seeking back to audible music restores amplitude");
            runOnMainSync(service::pause);Thread.sleep(700);long first=screenshotHash(wave);Thread.sleep(200);check(first==screenshotHash(wave),"Paused waveform moved");check(field(wave,"visualizer")==null,"Paused capture not released");
            runOnMainSync(service::resume);await(()->waveLevel(wave)>.1f&&field(wave,"visualizer")!=null,3000);
            int oldSession=service.audioSessionId();runOnMainSync(()->service.next(1));await(()->service.ready&&service.audioSessionId()!=oldSession,5000);await(()->(int)field(wave,"sessionId")==service.audioSessionId(),3000);report("pause releases capture; resume and track changes attach the correct audio session");
            invoke(activity,"go",new Class[]{String.class},"音乐库");check(field(wave,"visualizer")==null,"Detached view retains capture");check(!(boolean)field(wave,"scheduled"),"Detached callback remains");
            invoke(activity,"go",new Class[]{String.class},"正在播放");Thread.sleep(800);PlaybackWaveView returned=(PlaybackWaveView)field(activity,"wave");check(field(returned,"visualizer")!=null,"Returning did not restore capture");
            getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME);Thread.sleep(800);check(field(returned,"visualizer")==null,"Background capture remains");check(!(boolean)field(returned,"scheduled"),"Hidden callbacks remain");check(service.playing(),"Background music stopped");report("navigation/background release visualizer without stopping background playback");
        }finally{runOnMainSync(service::pause);manager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC,oldVolume,0);fixture.delete();}
    }
}

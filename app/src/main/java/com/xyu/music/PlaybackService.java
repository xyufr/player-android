package com.xyu.music;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.audiofx.*;
import android.media.session.*;
import android.net.Uri;
import android.graphics.*;
import android.os.*;
import java.util.*;
import org.json.*;

public class PlaybackService extends Service {
    public static PlaybackService instance;
    public static final String ACTION_CLOSE="com.xyu.music.CLOSE_PLAYBACK";
    public static final String ACTION_REPEAT="com.xyu.music.TOGGLE_REPEAT";
    public final ArrayList<Track> queue=new ArrayList<>();
    public int index=-1; public boolean ready=false;
    private MediaPlayer player;
    private MediaSession session;
    private Bitmap notificationArtwork;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private MusicStore store;
    private Equalizer equalizer;
    private LoudnessEnhancer enhancer;
    private final Handler handler=new Handler();
    private Runnable fade;
    private boolean resumeOnFocus=false;
    private float gain=1;
    public long sleepAt=0;
    private final Runnable sleep=()->{sleepAt=0;pause();};
    private final BroadcastReceiver noisy=new BroadcastReceiver(){public void onReceive(Context c,Intent i){pause();}};
    public Track current(){return index>=0&&index<queue.size()?queue.get(index):null;}
    public boolean playing(){return ready&&player!=null&&player.isPlaying();}
    public int audioSessionId(){return ready&&player!=null?player.getAudioSessionId():0;}
    public int position(){return ready?player.getCurrentPosition():0;}
    public void seek(int p){if(ready){player.seekTo(p);update();}}
    public String mode(){return store.value("mode","顺序播放");}
    public void mode(String mode){store.put("mode",mode);update();}
    private void toggleRepeat(){mode(mode().equals("单曲循环")?"列表循环":"单曲循环");}
    @Override public void onCreate(){super.onCreate();instance=this;store=new MusicStore(this);restorePlayback();audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).setOnAudioFocusChangeListener(f->{
            if(f==AudioManager.AUDIOFOCUS_GAIN){volume(1);if(resumeOnFocus){resumeOnFocus=false;resume();}}
            else if(f==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)volume(.2f);
            else{boolean was=playing();pause();resumeOnFocus=was&&f==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT;}
        }).build();
        session=new MediaSession(this,"Local Music");session.setSessionActivity(openAppIntent());session.setCallback(new MediaSession.Callback(){public void onStop(){closePlayback();}public void onCustomAction(String action,Bundle extras){if(ACTION_CLOSE.equals(action))closePlayback();else if(ACTION_REPEAT.equals(action))toggleRepeat();}public void onPlay(){resume();}public void onPause(){pause();}public void onSkipToNext(){next(1);}public void onSkipToPrevious(){next(-1);}public void onSeekTo(long p){seek((int)p);}});
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("playback",I18n.t("音乐播放"),NotificationManager.IMPORTANCE_LOW));
        if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),Context.RECEIVER_NOT_EXPORTED);else registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
    }
    @Override public int onStartCommand(Intent i,int flags,int id){if(i!=null&&i.getAction()!=null){if(current()==null){stopSelf();return START_NOT_STICKY;}update(true);switch(i.getAction()){case ACTION_CLOSE:closePlayback();break;case ACTION_REPEAT:toggleRepeat();break;case "toggle":toggle();break;case "next":next(1);break;case "previous":next(-1);break;}}return START_NOT_STICKY;}
    public void play(List<Track> tracks,int at){if(tracks.isEmpty()||at<0||at>=tracks.size())return;queue.clear();queue.addAll(tracks);index=at;load();}
    // Save when the selection changes: Android may kill the process without onDestroy.
    private void savePlayback(){
        if(current()==null){store.put("lastPlayback","{}");return;}
        try{
            JSONArray tracks=new JSONArray();
            for(Track t:queue)tracks.put(new JSONObject().put("title",t.title).put("artist",t.artist).put("album",t.album).put("folder",t.folder).put("uri",t.uri).put("duration",t.duration));
            store.put("lastPlayback",new JSONObject().put("queue",tracks).put("index",index).toString());
        }catch(JSONException ignored){}
    }
    private void restorePlayback(){
        try{
            JSONObject saved=new JSONObject(store.value("lastPlayback","{}"));JSONArray tracks=saved.optJSONArray("queue");
            int selected=saved.optInt("index",-1);
            if(tracks==null||selected<0||selected>=tracks.length())return;
            ArrayList<Track> restored=new ArrayList<>();
            for(int i=0;i<tracks.length();i++){
                JSONObject t=tracks.getJSONObject(i);String uri=t.getString("uri");
                if(uri.isEmpty())return;
                restored.add(TrackEdits.apply(this,new Track(t.optString("title"),t.optString("artist"),t.optString("album"),t.optString("folder"),uri,Math.max(0,t.optLong("duration")))));
            }
            queue.addAll(restored);index=selected;
            // Restore the display only; open the audio file when the user presses play.
        }catch(JSONException ignored){}
    }
    public void refreshLanguage(){getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("playback",I18n.t("音乐播放"),NotificationManager.IMPORTANCE_LOW));update();}
    public void refreshMetadata(){for(int i=0;i<queue.size();i++)queue.set(i,TrackEdits.apply(this,queue.get(i)));savePlayback();update();}
    public void enqueue(Track track){queue.add(track);savePlayback();}
    public void removeTrack(String uri){
        Track active=current();boolean removingCurrent=active!=null&&active.uri.equals(uri),wasPlaying=playing();int nextIndex=0;
        for(int i=0;i<index;i++)if(!queue.get(i).uri.equals(uri))nextIndex++;
        queue.removeIf(t->t.uri.equals(uri));
        if(!removingCurrent){index=active==null?-1:queue.indexOf(active);savePlayback();update();return;}
        if(!queue.isEmpty()){index=Math.min(nextIndex,queue.size()-1);load(wasPlaying);return;}
        index=-1;savePlayback();ready=false;cancelFade();resumeOnFocus=false;sleep(0);releaseEffects();if(player!=null){player.release();player=null;}
        session.setMetadata(null);session.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED,0,0).build());session.setActive(false);
        stopForeground(true);getSystemService(NotificationManager.class).cancel(1);audio.abandonAudioFocusRequest(focus);
    }
    private void load(){load(true);}
    private void load(boolean autoplay){Track t=current();if(t==null)return;savePlayback();cancelFade();ready=false;releaseEffects();if(player!=null)player.release();player=new MediaPlayer();
        try{player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());player.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);player.setDataSource(this,Uri.parse(t.uri));
            player.setOnPreparedListener(p->{ready=true;setupEffects();store.remember("recent",t.uri,100);if(autoplay)resume();else update();});
            player.setOnCompletionListener(p->{if(mode().equals("单曲循环")){seek(0);resume();}else if(mode().equals("顺序播放")&&index==queue.size()-1){pause();seek(0);}else next(1);});
            player.setOnErrorListener((p,w,e)->{failed();return true;});player.prepareAsync();update();
        }catch(Exception e){failed();}}
    private void failed(){ready=false;update();stopForeground(true);android.widget.Toast.makeText(this,I18n.t("无法播放此文件，请检查音频是否完整"),android.widget.Toast.LENGTH_LONG).show();}
    public void next(int step){if(queue.isEmpty())return;index=mode().equals("随机播放")&&queue.size()>1?(index+1+new Random().nextInt(queue.size()-1))%queue.size():(index+step+queue.size())%queue.size();load();}
    public void toggle(){if(playing()){int seconds=fadeSeconds();if(seconds>0)fadeTo(0,seconds,this::pause);else pause();}else resume();}
    public void pause(){resumeOnFocus=false;cancelFade();if(playing())player.pause();update();stopForeground(false);audio.abandonAudioFocusRequest(focus);}
    void closePlayback(){
        handler.removeCallbacksAndMessages(null);fade=null;sleepAt=0;resumeOnFocus=false;
        if(playing())player.pause();
        ready=false;
        session.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED,0,0).build());
        session.setActive(false);
        stopForeground(true);getSystemService(NotificationManager.class).cancel(1);stopSelf();
    }
    public void resume(){if(!ready){if(player==null&&current()!=null)load();return;}cancelFade();update(true);if(audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED){int seconds=fadeSeconds();volume(seconds>0?0:1);player.start();if(seconds>0)fadeTo(1,seconds,null);update();}else{update();stopForeground(false);}}
    private int fadeSeconds(){return store.flag("fade",false)?Integer.parseInt(store.value("fadeSeconds","3")):0;}
    private void volume(float v){gain=v;if(player!=null)player.setVolume(v,v);}
    private void cancelFade(){if(fade!=null)handler.removeCallbacks(fade);fade=null;}
    private void fadeTo(float target,int seconds,Runnable done){cancelFade();float start=gain;long began=SystemClock.elapsedRealtime();fade=new Runnable(){public void run(){if(!ready)return;float fraction=Math.min(1,(SystemClock.elapsedRealtime()-began)/(seconds*1000f));volume(start+(target-start)*fraction);if(fraction<1)handler.postDelayed(this,40);else{fade=null;if(done!=null)done.run();}}};handler.post(fade);}
    public void sleep(int minutes){handler.removeCallbacks(sleep);sleepAt=minutes>0?SystemClock.elapsedRealtime()+minutes*60000L:0;if(minutes>0)handler.postDelayed(sleep,minutes*60000L);}
    private void setupEffects(){try{equalizer=new Equalizer(0,player.getAudioSessionId());}catch(RuntimeException ignored){}try{enhancer=new LoudnessEnhancer(player.getAudioSessionId());}catch(RuntimeException ignored){}applySettings();}
    private void releaseEffects(){if(equalizer!=null){equalizer.release();equalizer=null;}if(enhancer!=null){enhancer.release();enhancer=null;}}
    public int bands(){return equalizer==null?0:equalizer.getNumberOfBands();}
    public int frequency(int band){return equalizer==null?0:equalizer.getCenterFreq((short)band)/1000;}
    public int bandLevel(int band){return Integer.parseInt(store.value("band"+band,"0"));}
    public int minLevel(){return equalizer==null?-1500:equalizer.getBandLevelRange()[0];}
    public int maxLevel(){return equalizer==null?1500:equalizer.getBandLevelRange()[1];}
    public void bandLevel(int band,int level){store.put("band"+band,Integer.toString(level));store.put("eqPreset","自定义");applySettings();}
    public void preset(String name){store.put("eqPreset",name);applySettings();}
    public void applySettings(){
        if(equalizer!=null)try{String preset=store.value("eqPreset","默认");for(short i=0;i<equalizer.getNumberOfBands();i++){int hz=frequency(i);int level=0;if(preset.equals("自定义"))level=bandLevel(i);else if(preset.equals("流行"))level=hz<250?300:hz>4000?200:-100;else if(preset.equals("摇滚"))level=hz<250?500:hz>3000?400:-200;else if(preset.equals("古典"))level=hz<200?200:hz>3000?300:0;else if(preset.equals("爵士"))level=hz<250?300:hz>2500?200:100;else if(preset.equals("人声"))level=hz>=250&&hz<=4000?400:-200;level=Math.max(minLevel(),Math.min(maxLevel(),level));equalizer.setBandLevel(i,(short)level);if(!preset.equals("自定义"))store.put("band"+i,Integer.toString(level));}equalizer.setEnabled(store.flag("eq",false));}catch(RuntimeException ignored){}
        if(enhancer!=null)try{enhancer.setTargetGain(250);enhancer.setEnabled(store.flag("enhance",false));}catch(RuntimeException ignored){}
        session.setActive(store.flag("lockscreen",true));update();
    }
    public boolean hasEnhancer(){return enhancer!=null;}
    public AudioDeviceInfo preferredOutput(){return Build.VERSION.SDK_INT<28||player==null?null:player.getPreferredDevice();}
    public AudioDeviceInfo routedOutput(){return Build.VERSION.SDK_INT<28||player==null?null:player.getRoutedDevice();}
    public AudioDeviceInfo[] outputs(){return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS);}
    public boolean output(AudioDeviceInfo device){return Build.VERSION.SDK_INT>=28&&player!=null&&player.setPreferredDevice(device);}
    // Render once per service lifetime. SystemUI receives static artwork, never animation frames.
    private Bitmap notificationArtwork(){
        if(notificationArtwork==null){
            notificationArtwork=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(notificationArtwork);
            Paint background=new Paint(Paint.ANTI_ALIAS_FLAG);
            background.setShader(new LinearGradient(0,0,512,512,new int[]{0xFF29204F,0xFF0C0923},null,Shader.TileMode.CLAMP));
            canvas.drawRect(0,0,512,512,background);
            FlameView flame=new FlameView(this,0xFFCC54FF,0xFF4D42EA);
            flame.setPlaybackState(false,0);
            flame.layout(0,0,384,416);
            canvas.save();canvas.translate(64,48);flame.draw(canvas);canvas.restore();
        }
        return notificationArtwork;
    }
    private PendingIntent openAppIntent(){
        return PendingIntent.getActivity(this,0,Intent.makeMainActivity(new ComponentName(this,MainActivity.class)).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private PendingIntent action(String a){return PendingIntent.getForegroundService(this,a.hashCode(),new Intent(this,PlaybackService.class).setAction(a),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
    private boolean samsungActionLayout(){return Build.VERSION.SDK_INT>=33&&"samsung".equalsIgnoreCase(Build.MANUFACTURER);}
    // One UI puts overflow #1 on the far left and #2 on the far right.
    // A useful repeat control occupies #1, leaving close in the right-hand slot.
    PlaybackState notificationPlaybackState(boolean samsung){
        PlaybackState.Builder state=new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SEEK_TO);
        if(samsung)state.addCustomAction(ACTION_REPEAT,mode().equals("单曲循环")?I18n.t("关闭单曲循环"):I18n.t("开启单曲循环"),R.drawable.ic_repeat);
        return state.addCustomAction(ACTION_CLOSE,I18n.t("关闭"),R.drawable.ic_close).setState(playing()?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,position(),playing()?1:0).build();
    }
    private void update(){update(false);}
    private void update(boolean promote){Track t=current();if(t==null)return;boolean lock=store.flag("lockscreen",true);session.setActive(lock);
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,t.title).putString(MediaMetadata.METADATA_KEY_ARTIST,t.artist).putLong(MediaMetadata.METADATA_KEY_DURATION,t.duration).putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,notificationArtwork()).putBitmap(MediaMetadata.METADATA_KEY_ART,notificationArtwork()).putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON,notificationArtwork()).build());
        session.setPlaybackState(notificationPlaybackState(samsungActionLayout()));
        // Launcher semantics bring the existing task (including an open editor) to the front.
        Notification.Builder b=new Notification.Builder(this,"playback").setSmallIcon(R.drawable.ic_notification_music).setLargeIcon(notificationArtwork()).setContentTitle(t.title).setContentText(t.artist).setContentIntent(openAppIntent()).setOnlyAlertOnce(true);
        if(lock)b.addAction(android.R.drawable.ic_media_previous,I18n.t("上一首"),action("previous")).addAction(playing()?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,playing()?I18n.t("暂停"):I18n.t("播放"),action("toggle")).addAction(android.R.drawable.ic_media_next,I18n.t("下一首"),action("next")).addAction(R.drawable.ic_close,I18n.t("关闭"),action(ACTION_CLOSE)).setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(1,2,3));
        if(promote||playing())startForeground(1,b.build());else getSystemService(NotificationManager.class).notify(1,b.build());
    }
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onDestroy(){handler.removeCallbacksAndMessages(null);releaseEffects();if(player!=null)player.release();session.release();audio.abandonAudioFocusRequest(focus);unregisterReceiver(noisy);stopForeground(true);getSystemService(NotificationManager.class).cancel(1);instance=null;super.onDestroy();}
}

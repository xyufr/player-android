package com.xyu.music;

import android.content.Context;
import android.Manifest;
import android.content.pm.PackageManager;
import android.media.audiofx.Visualizer;
import java.util.Arrays;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** Live amplitude bars from this app's MediaPlayer audio session; never the microphone. */
public class PlaybackWaveView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Visualizer visualizer;
    private int sessionId=-1, attemptedSession=-1;
    private byte[] samples;
    private final float[] levels=new float[54];
    private String captureStatus="";
    private boolean playing;
    private boolean visible;
    private boolean scheduled;
    private long positionMs;
    private long sampledAt;
    private final Runnable frame = new Runnable() {
        @Override public void run() {
            scheduled = false;
            if (canAnimate()) {
                capture();
                invalidate();
                schedule();
            }
        }
    };

    public PlaybackWaveView(Context context, int color) {
        super(context);
        paint.setColor(color);
        paint.setStrokeWidth(2 * getResources().getDisplayMetrics().density);
        paint.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Position comes from the player; elapsed time fills the gaps between UI samples. */
    public void setPlaybackState(boolean isPlaying, long position) {
        boolean changed = playing != isPlaying;
        playing = isPlaying;
        positionMs = position;
        sampledAt = SystemClock.uptimeMillis();
        if (changed) invalidate();
        if (canAnimate()) schedule(); else cancel();
    }

    private boolean canAnimate() {
        return playing && visible && isAttachedToWindow()
                && getContext().checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
    }

    private void schedule() {
        if (!scheduled && canAnimate()) {
            scheduled = true;
            postOnAnimationDelayed(frame, 32);
        }
    }

    private void cancel() {
        removeCallbacks(frame);
        scheduled = false;
        releaseCapture();
        attemptedSession=-1;
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        visible = isShown() && getWindowVisibility() == VISIBLE;
        schedule();
    }

    @Override public void onVisibilityAggregated(boolean isVisible) {
        super.onVisibilityAggregated(isVisible);
        visible = isVisible;
        if (canAnimate()) schedule(); else cancel();
    }

    @Override protected void onDetachedFromWindow() {
        cancel();
        visible = false;
        super.onDetachedFromWindow();
    }

    protected final long animationTimeMs() {
        return positionMs + (playing ? SystemClock.uptimeMillis() - sampledAt : 0);
    }

    public String captureStatus(){return captureStatus;}

    private void releaseCapture(){
        if(visualizer!=null){try{visualizer.release();}catch(RuntimeException ignored){}visualizer=null;}
        sessionId=-1;samples=null;
    }

    private void clearLevels(){Arrays.fill(levels,0);}

    private void capture(){
        PlaybackService service=PlaybackService.instance;
        int id=service==null?0:service.audioSessionId();
        if(service==null||!service.playing()||id<=0){releaseCapture();attemptedSession=-1;clearLevels();return;}
        if(getContext().checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            releaseCapture();clearLevels();captureStatus=I18n.t("授权后，波形将跟随音乐节奏");return;
        }
        if(sessionId!=id){
            releaseCapture();clearLevels();
            if(attemptedSession==id)return;
            attemptedSession=id;
            try{
                visualizer=new Visualizer(id);
                int[] range=Visualizer.getCaptureSizeRange();
                int size=Math.max(range[0],Math.min(1024,range[1]));
                if(visualizer.setCaptureSize(size)!=Visualizer.SUCCESS
                        ||visualizer.setScalingMode(Visualizer.SCALING_MODE_AS_PLAYED)!=Visualizer.SUCCESS
                        ||visualizer.setEnabled(true)!=Visualizer.SUCCESS)throw new IllegalStateException("Capture unavailable");
                samples=new byte[size];sessionId=id;captureStatus="";
            }catch(RuntimeException e){releaseCapture();captureStatus=I18n.t("此设备暂不支持节奏波形，音乐仍可正常播放");return;}
        }
        try{
            if(visualizer.getWaveForm(samples)!=Visualizer.SUCCESS){clearLevels();return;}
            for(int i=0;i<levels.length;i++){
                int start=i*samples.length/levels.length,end=(i+1)*samples.length/levels.length;
                float sum=0;
                for(int j=start;j<end;j++){float value=((samples[j]&255)-128)/128f;sum+=value*value;}
                float target=Math.min(1,(float)Math.sqrt(sum/(end-start))*3f);
                // Fast attack and short decay retain musical transients without random movement.
                levels[i]+=(target-levels[i])*(target>levels[i]?.8f:.45f);
                if(levels[i]<.005f)levels[i]=0;
            }
        }catch(RuntimeException e){releaseCapture();clearLevels();captureStatus=I18n.t("节奏波形暂不可用，暂停后重试");}
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float mid=getHeight()/2f;
        for(int i=0;i<levels.length;i++){
            float x=getWidth()*(i+1)/(levels.length+1f);
            float height=Math.max(getResources().getDisplayMetrics().density,levels[i]*mid*.95f);
            canvas.drawLine(x,mid-height,x,mid+height,paint);
        }
    }
}

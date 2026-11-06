package com.xyu.music;

import android.content.Context;
import android.Manifest;
import android.content.pm.PackageManager;
import android.media.audiofx.Visualizer;
import java.util.Arrays;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;

/** Live amplitude bars from this app's MediaPlayer audio session; never the microphone. */
public class PlaybackWaveView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    public static final String[] STYLE_IDS={"bars","columns","curve","dots"};
    public static final String[] STYLE_LABELS={"经典竖条","跳动柱形","柔和曲线","点阵节奏"};
    private final Path curve=new Path();
    private final String style;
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
        style=STYLE_IDS[styleIndex(new MusicStore(context).value("waveStyle","bars"))];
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

    public static int styleIndex(String id) {
        for(int i=0;i<STYLE_IDS.length;i++)if(STYLE_IDS[i].equals(id))return i;
        return 0;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density=getResources().getDisplayMetrics().density;
        float mid=getHeight()/2f, amplitude=Math.max(0,mid-2*density);
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeWidth(2*density);
        if(style.equals("curve")) {
            paint.setStyle(Paint.Style.STROKE);
            // Two smoothed envelopes retain the symmetry of the captured amplitude.
            for(int side:new int[]{-1,1}) {
                curve.reset();
                float previousX=0,previousY=mid;
                curve.moveTo(previousX,previousY);
                for(int i=0;i<levels.length;i++) {
                    float x=getWidth()*(i+1)/(levels.length+1f);
                    float y=mid+side*levels[i]*amplitude;
                    float controlX=(previousX+x)/2;
                    curve.cubicTo(controlX,previousY,controlX,y,x,y);
                    previousX=x;previousY=y;
                }
                curve.lineTo(getWidth(),mid);
                canvas.drawPath(curve,paint);
            }
            paint.setStyle(Paint.Style.FILL);
            return;
        }
        int count=style.equals("bars")?levels.length:27;
        float step=getWidth()/(count+1f);
        for(int i=0;i<count;i++) {
            float level=levels[i*levels.length/count];
            if(count<levels.length)level=(level+levels[i*levels.length/count+1])/2;
            float x=step*(i+1),height=Math.max(density,level*amplitude);
            if(style.equals("columns")) {
                float half=Math.min(3*density,step*.3f),bottom=getHeight()-2*density;
                canvas.drawRoundRect(x-half,bottom-height*2,x+half,bottom,half,half,paint);
            } else if(style.equals("dots")) {
                float radius=Math.min(1.5f*density,step*.22f),gap=4*density;
                int pairs=(int)(height/gap);
                canvas.drawCircle(x,mid,radius,paint);
                for(int j=1;j<=pairs;j++) {
                    canvas.drawCircle(x,mid-j*gap,radius,paint);
                    canvas.drawCircle(x,mid+j*gap,radius,paint);
                }
            } else canvas.drawLine(x,mid-height,x,mid+height,paint);
        }
    }
}

package com.xyu.music;

import android.content.Context;
import android.animation.ValueAnimator;
import android.view.animation.DecelerateInterpolator;
import android.graphics.Typeface;
import android.graphics.Rect;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Fixed-height lyrics viewport; playback position, rather than a timer, drives highlighting. */
final class LyricsView extends ScrollView {
    private final List<LrcLyrics.Line> lines;
    private final ArrayList<TextView> rows=new ArrayList<>();
    private final LinearLayout content;
    private final int accent,muted;
    private int activeIndex=-1,centeredIndex=-2;
    private long manualUntil;
    private boolean touching;
    private boolean playing,effectVisible;
    private ValueAnimator glow;
    private final Runnable center=()->centerActive(false);
    LyricsView(Context context,List<LrcLyrics.Line> lines,String plain,int accent,int muted){
        super(context);this.lines=new ArrayList<>(lines);this.accent=accent;this.muted=muted;
        setClipChildren(true);setClipToPadding(true);
        setVerticalScrollBarEnabled(false);setFillViewport(true);setContentDescription(I18n.t("歌词"));
        content=new LinearLayout(context);content.setOrientation(LinearLayout.VERTICAL);addView(content,new LayoutParams(-1,-2));
        if(lines.isEmpty()){TextView text=row(plain);text.setPadding(dp(12),dp(18),dp(12),dp(18));content.addView(text,new LinearLayout.LayoutParams(-1,-2));}
        else for(LrcLyrics.Line line:lines){TextView text=row(line.text.isEmpty()?"♪":line.text);text.setAlpha(.65f);rows.add(text);content.addView(text,new LinearLayout.LayoutParams(-1,-2));}
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView row(String value){TextView text=new TextView(getContext());text.setText(value);text.setTextSize(17);text.setTypeface(Typeface.SERIF);text.setTextColor(muted);text.setGravity(Gravity.CENTER);text.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);text.setHorizontallyScrolling(false);text.setMinHeight(dp(52));text.setPadding(dp(14),dp(12),dp(14),dp(12));return text;}
    void position(long millis,boolean playing){
        this.playing=playing;
        if(lines.isEmpty())return;
        int next=LrcLyrics.active(lines,millis);boolean changed=next!=activeIndex;
        if(changed){stopGlow();if(activeIndex>=0)highlight(activeIndex,false);activeIndex=next;if(next>=0)highlight(next,true);}
        updateGlow();
        if(!touching&&SystemClock.uptimeMillis()>=manualUntil&&(changed||playing||centeredIndex==-2)&&centeredIndex!=activeIndex){removeCallbacks(center);post(center);}
    }
    private void updateGlow(){
        if(!playing||!effectVisible||activeIndex<0||!ValueAnimator.areAnimatorsEnabled()){stopGlow();return;}
        if(glow!=null)return;
        TextView row=rows.get(activeIndex);
        // Animate only the shadow: glyphs stay sharp and wrapped lines never change size.
        glow=ValueAnimator.ofFloat(0f,1f);glow.setDuration(1500);
        glow.setRepeatCount(ValueAnimator.INFINITE);glow.setRepeatMode(ValueAnimator.REVERSE);
        glow.addUpdateListener(animation->{
            float amount=(float)animation.getAnimatedValue();
            int color=Color.argb(Math.round(35+65*amount),Color.red(accent),Color.green(accent),Color.blue(accent));
            row.setShadowLayer(dp(2)+dp(5)*amount,0,0,color);
        });
        glow.start();
    }
    private void stopGlow(){
        if(glow!=null){glow.cancel();glow=null;}
        if(activeIndex>=0)rows.get(activeIndex).setShadowLayer(0,0,0,Color.TRANSPARENT);
    }
    @Override public void onVisibilityAggregated(boolean visible){
        super.onVisibilityAggregated(visible);effectVisible=visible;updateGlow();
    }
    private void highlight(int index,boolean active){
        TextView row=rows.get(index);row.animate().cancel();if(row.getTag() instanceof ValueAnimator)((ValueAnimator)row.getTag()).cancel();
        row.setTypeface(Typeface.SERIF,active?Typeface.BOLD:Typeface.NORMAL);row.setSelected(active);
        row.setTextSize(active?23:17);row.setScaleX(1f);row.setScaleY(1f);
        row.animate().alpha(active?1f:.65f).setDuration(320).setInterpolator(new DecelerateInterpolator()).start();
        ValueAnimator color=ValueAnimator.ofArgb(row.getCurrentTextColor(),active?accent:muted);color.setDuration(320);color.addUpdateListener(animation->row.setTextColor((int)animation.getAnimatedValue()));row.setTag(color);color.start();
    }
    private void centerActive(boolean immediate){
        if(touching||SystemClock.uptimeMillis()<manualUntil)return;
        int target=Math.max(0,getHeight()/2-dp(52));
        // Keep wrapped current lyrics visible while lifting a normal line by one row.
        if(activeIndex>=0)target=Math.max(target,Math.min(getHeight()/2,rows.get(activeIndex).getHeight()/2+dp(8)));
        int y=activeIndex<0?0:Math.max(0,rows.get(activeIndex).getTop()+rows.get(activeIndex).getHeight()/2-target);
        if(immediate||centeredIndex==-2)scrollTo(0,y);else smoothScrollTo(0,y);centeredIndex=activeIndex;
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);
        // Parent columns allow overflow; keep scrolled and animated lyrics inside this viewport.
        setClipBounds(new Rect(0,0,w,h));
        if(!lines.isEmpty()){int inset=dp(8),target=Math.max(0,h/2-dp(52));content.setPadding(inset,target,inset,h-target);centeredIndex=-2;removeCallbacks(center);post(center);}}
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        super.onLayout(changed,left,top,right,bottom);
        // Text size changes can wrap the active line and move every following row.
        // Center only after those new row heights have been laid out.
        removeCallbacks(center);post(center);
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){touching=true;removeCallbacks(center);getParent().requestDisallowInterceptTouchEvent(true);}
        if(event.getActionMasked()==MotionEvent.ACTION_UP||event.getActionMasked()==MotionEvent.ACTION_CANCEL){touching=false;manualUntil=SystemClock.uptimeMillis()+3500;centeredIndex=-2;getParent().requestDisallowInterceptTouchEvent(false);}
        return super.onTouchEvent(event);
    }
    @Override protected void onDetachedFromWindow(){effectVisible=false;stopGlow();removeCallbacks(center);for(TextView row:rows){row.animate().cancel();if(row.getTag() instanceof ValueAnimator)((ValueAnimator)row.getTag()).cancel();}super.onDetachedFromWindow();}
}

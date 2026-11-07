package com.xyu.music;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;

public class TrackEditorActivity extends Activity {
    private Track track;
    private EditText name,artist,album;
    private ImageView cover;
    private TextView status;
    private Button save,choose,remove;
    private File draft;
    private boolean removed,busy,saving;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private int[] colors;
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView label(String value,int size){TextView t=new TextView(this);t.setText(I18n.t(value));t.setTextColor(MainActivity.primaryText(this));t.setTextSize(size);t.setPadding(0,dp(10),0,dp(6));return t;}
    private Button button(LinearLayout root,String text,Runnable action){Button b=new Button(this);b.setText(text);b.setTextColor(0xFFF8F3FF);b.setAllCaps(false);GradientDrawable bg=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{colors[1],colors[2]});bg.setCornerRadius(dp(14));b.setBackground(bg);b.setElevation(dp(2));if(text.equals(I18n.t("取消"))||text.equals(I18n.t("恢复原始封面"))){CardStyle.apply(b,colors[3],colors[1],14);b.setTextColor(MainActivity.primaryText(this));}LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48));lp.topMargin=dp(10);root.addView(b,lp);b.setOnClickListener(v->action.run());return b;}
    private EditText input(LinearLayout root,String title,String value,int id){root.addView(label(title,14));EditText e=new EditText(this);e.setId(id);e.setText(value);e.setSingleLine();e.setBackground(CardStyle.background(colors[0],dp(12)));e.setPadding(dp(12),dp(8),dp(12),dp(8));e.setTextColor(MainActivity.primaryText(this));e.setContentDescription(I18n.t(title));e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(200)});root.addView(e,new LinearLayout.LayoutParams(-1,dp(50)));return e;}
    @Override public void onCreate(Bundle state){super.onCreate(state);
        Intent i=getIntent();track=new Track(i.getStringExtra("title"),i.getStringExtra("artist"),i.getStringExtra("album"),i.getStringExtra("folder"),i.getStringExtra("uri"),i.getLongExtra("duration",0));
        if(track.uri==null){finish();return;}
        if(state!=null){String path=state.getString("draft");if(path!=null)draft=new File(path);removed=state.getBoolean("removed");}
        colors=MainActivity.themeColors(this);MainActivity.themeSystemBars(getWindow(),colors);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(colors[0]);root.setPadding(dp(20),dp(12),dp(20),dp(12));setContentView(root);
        if(Build.VERSION.SDK_INT>=35){root.setOnApplyWindowInsetsListener((v,in)->{Insets b=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(dp(20)+b.left,dp(12)+b.top,dp(20)+b.right,dp(12)+b.bottom);return in;});root.requestApplyInsets();}
        root.addView(label(I18n.t("编辑歌曲信息"),23));ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(16),dp(16),dp(18));CardStyle.apply(body,colors[3],colors[1],20);scroll.setClipChildren(true);scroll.setClipToPadding(true);scroll.addOnLayoutChangeListener((view,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom)->view.setClipBounds(new Rect(0,0,right-left,bottom-top)));scroll.setPadding(0,dp(2),0,dp(6));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        cover=new ImageView(this);cover.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.setBackground(CardStyle.background(colors[0],dp(16)));cover.setClipToOutline(true);cover.setContentDescription(I18n.t("歌曲封面预览"));body.addView(cover,new LinearLayout.LayoutParams(-1,dp(210)));
        choose=button(body,I18n.t("选择封面图片"),()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),1));
        remove=button(body,I18n.t("恢复原始封面"),()->{if(draft!=null)draft.delete();draft=null;removed=true;preview();});
        name=input(body,I18n.t("歌曲名称"),track.title,1001);artist=input(body,"歌手",track.artist,1002);album=input(body,"专辑",track.album,1003);
        body.addView(label(I18n.t("时长：")+Track.time(track.duration)+I18n.t("  ·  文件夹：")+I18n.t(track.folder),12));body.addView(label(I18n.t("修改保存在 App 中，不改动原音频文件。"),12));
        status=label("",12);body.addView(status);save=button(root,I18n.t("保存修改"),this::save);button(root,I18n.t("取消"),this::finish);preview();
    }
    private void busy(boolean value){busy=value;save.setEnabled(!value);choose.setEnabled(!value);remove.setEnabled(!value);}
    private void preview(){File selected=draft;boolean original=removed;io.execute(()->{Bitmap b=selected!=null?BitmapFactory.decodeFile(selected.getAbsolutePath()):original?track.embeddedArtwork(this):track.artwork(this);runOnUiThread(()->{if(!isDestroyed())cover.setImageBitmap(b);});});}
    @Override protected void onActivityResult(int code,int result,Intent data){super.onActivityResult(code,result,data);if(code!=1||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();busy(true);status.setText(I18n.t("正在处理封面…"));io.execute(()->{File temp=null;try{Bitmap bitmap=TrackEdits.decodeImage(this,uri);temp=File.createTempFile("cover-draft-",".png",getCacheDir());try(OutputStream out=new FileOutputStream(temp)){if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException(I18n.t("图片保存失败"));}File ready=temp;runOnUiThread(()->{if(isDestroyed()||isFinishing()){ready.delete();return;}if(draft!=null)draft.delete();draft=ready;removed=false;cover.setImageBitmap(bitmap);busy(false);status.setText(I18n.t("封面已选好，点击保存后生效"));});}catch(Exception e){if(temp!=null)temp.delete();runOnUiThread(()->{if(!isDestroyed()){busy(false);status.setText(I18n.t("无法读取图片，请重新选择"));}});}});
    }
    private void save(){if(busy)return;if(name.getText().toString().trim().isEmpty()){name.setError(I18n.t("请输入歌曲名称"));name.requestFocus();return;}String n=name.getText().toString(),a=artist.getText().toString(),al=album.getText().toString();File image=draft;boolean reset=removed;saving=true;busy(true);io.execute(()->{try{TrackEdits.save(this,track,n,a,al,image,reset);runOnUiThread(()->{if(PlaybackService.instance!=null)PlaybackService.instance.refreshMetadata();setResult(RESULT_OK,new Intent().putExtra("uri",track.uri));saving=false;finish();});}catch(Exception e){runOnUiThread(()->{if(!isDestroyed()){saving=false;busy(false);status.setText(I18n.t("保存失败，请重试"));}});}});}
    @Override public void finish(){if(!saving)super.finish();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);if(draft!=null)out.putString("draft",draft.getAbsolutePath());out.putBoolean("removed",removed);}
    @Override protected void onDestroy(){super.onDestroy();io.shutdown();if(isFinishing()&&draft!=null)draft.delete();}
}

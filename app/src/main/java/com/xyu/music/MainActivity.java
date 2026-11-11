package com.xyu.music;

import android.Manifest;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioDeviceInfo;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import android.text.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

public class MainActivity extends Activity {
    private int BG=0xFF522887,ACCENT=0xFFCC54FF,SECOND=0xFF4D42EA,PANEL=0xFF633798;
    private int WHITE=0xFFF8F3FF,MUTED=0xFFBCAED6;
    private static final int DEFAULT_THEME_INDEX=2;
    private static final int DEFAULT_ROW_HEIGHT_DP=52;
    private static final String[] THEMES={"紫色炫影","深蓝湖光","青绿渐变","玫瑰粉","日落橙","极夜黑","Light"};
    // Background, accent, secondary accent, panel. Colored themes keep a visible hue across surfaces.
    private static final int[][] PALETTES={
        {0xFF522887,0xFFCC54FF,0xFF4D42EA,0xFF633798},
        {0xFF174777,0xFF529CFF,0xFF124BD5,0xFF285887},
        {0xFF10594F,0xFF4AE3BD,0xFF168893,0xFF22695F},
        {0xFF792D59,0xFFFF7DC7,0xFFA83A98,0xFF8A3D69},
        {0xFF803D1C,0xFFFFAB55,0xFFDD4B58,0xFF904D2C},
        {0xFF0C0D14,0xFFBBBDE0,0xFF51556E,0xFF22232F},
        {0xFFF5F7F8,0xFF006B57,0xFF175C75,0xFFFFFFFF}
    };
    private LinearLayout root,body;private TextView elapsed,playButton;
    private final Map<String,Integer> listScrollPositions=new HashMap<>();
    private ScrollView pageScroll;
    private String renderedListKey;
    private boolean restoringListScroll;
    private LyricsView lyricsView;
    private SeekBar seek;private MusicStore store;
    private PlaybackWaveView wave;
    private TextView waveStatus;
    private boolean activityVisible;
    private final Handler handler=new Handler();private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final android.util.LruCache<String,Bitmap> artCache=new android.util.LruCache<String,Bitmap>(12*1024*1024){protected int sizeOf(String k,Bitmap b){return b.getByteCount();}};
    private final Set<String> noArt=new HashSet<>();private final ArrayDeque<String> back=new ArrayDeque<>();
    private boolean detailIsFolder=false,copying=false;
    private String detailCategory="文件夹";
    private ArrayList<Track> tracks=new ArrayList<>(),detailTracks=new ArrayList<>();
    private String page="首页",category="歌曲",detailTitle="",playlistName="",query="",observed="",lyricsTrack="";
    private boolean dragging=false,scanning=false,lyricsVisible=false;private UploadServer upload;
    private ArrayList<LrcLyrics.Line> lyrics=new ArrayList<>();private String plainLyrics="";
    private FrameLayout homeHero;
    private CoverFrame cover;
    private LinearLayout heroDots;
    private final ArrayList<FeaturedMusic> heroSlides=new ArrayList<>();
    private String featuredUri="";
    private int heroGeneration=0,heroIndex=0;
    private float heroDownX,heroDownY;
    private boolean heroHorizontal;
    private final Runnable heroRotation=()->rotateHomeHero();
    private void stopHomeHero(){heroGeneration++;handler.removeCallbacks(heroRotation);homeHero=null;heroDots=null;heroSlides.clear();}
    private void scheduleHero(){handler.removeCallbacks(heroRotation);if(activityVisible&&homeHero!=null&&!heroSlides.isEmpty())handler.postDelayed(heroRotation,4000);}
    private void loadHomeHero(){
        if(!activityVisible||homeHero==null||io.isShutdown())return;
        FrameLayout hero=homeHero;int generation=++heroGeneration;ArrayList<Track> library=new ArrayList<>(tracks);
        io.execute(()->{ArrayList<FeaturedMusic> slides=FeaturedMusic.carousel(getApplicationContext(),library);runOnUiThread(()->{
            if(generation!=heroGeneration||homeHero!=hero||!activityVisible||isDestroyed()){for(FeaturedMusic slide:slides)if(slide.artwork!=null)slide.artwork.recycle();return;}
            heroSlides.addAll(slides);heroIndex=0;showHeroSlide(0,0);
        });});
    }
    private void rotateHomeHero(){if(activityVisible&&page.equals("首页")&&homeHero!=null&&!heroSlides.isEmpty())showHeroSlide((heroIndex+1)%5,1);}
    private void showHeroSlide(int index,int direction){
        if(homeHero==null||heroSlides.isEmpty())return;
        heroIndex=(index+5)%5;FeaturedMusic selected=heroSlides.get(heroIndex%heroSlides.size());featuredUri=selected.track.uri;
        FrameLayout hero=homeHero;FrameLayout content=new FrameLayout(this);
        if(selected.artwork!=null){ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setImageBitmap(selected.artwork);content.addView(image,new FrameLayout.LayoutParams(-1,-1));}
        else content.addView(new Art(selected.track.title.hashCode(),false),new FrameLayout.LayoutParams(-1,-1));
        View shade=new View(this);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xD9000000,0x8C000000,0x26000000}));content.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout copy=column();copy.setPadding(dp(20),dp(20),dp(20),0);
        TextView name=rawTitle(selected.track.title,23);name.setTextColor(0xFFF8F3FF);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);copy.addView(name);gap(copy,4);
        TextView artist=rawText(selected.track.artist+I18n.t("   ·   ▶ 播放"),13,0xFFF8F3FF);artist.setSingleLine();artist.setEllipsize(TextUtils.TruncateAt.END);copy.addView(artist);content.addView(copy,new FrameLayout.LayoutParams(-1,-1));content.addView(new Corners(),new FrameLayout.LayoutParams(-1,-1));
        for(int i=hero.getChildCount()-1;i>=0;i--)if(hero.getChildAt(i)!=heroDots)hero.removeViewAt(i);hero.addView(content,0,new FrameLayout.LayoutParams(-1,-1));content.setAlpha(.65f);content.setTranslationX(dp(24)*direction);content.animate().alpha(1).translationX(0).setDuration(220).start();
        hero.setContentDescription(I18n.t("我的音乐，播放：")+selected.track.title);
        hero.setOnClickListener(v->{ArrayList<Track> songs=appTracks(tracks);songs.sort(Track.NAME_ORDER);for(int i=0;i<songs.size();i++)if(songs.get(i).uri.equals(selected.track.uri)){play(songs,i);return;}scan();});
        updateHeroDots();scheduleHero();
    }
    private void updateHeroDots(){if(heroDots==null)return;for(int i=0;i<5;i++){
        FrameLayout target=(FrameLayout)heroDots.getChildAt(i);View dot=target.getChildAt(0);boolean active=i==heroIndex;
        GradientDrawable fill=new GradientDrawable();fill.setCornerRadius(dp(2));fill.setColor(active?ACCENT:0x80FFFFFF);dot.setBackground(fill);dot.setScaleX(active?1f:.5f);target.setSelected(active);
    }}
    private void addHeroControls(FrameLayout hero){
        hero.setOnTouchListener((v,event)->{
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:heroDownX=event.getX();heroDownY=event.getY();heroHorizontal=false;handler.removeCallbacks(heroRotation);v.getParent().requestDisallowInterceptTouchEvent(true);return true;
                case MotionEvent.ACTION_MOVE:float dx=event.getX()-heroDownX,dy=event.getY()-heroDownY;if(Math.abs(dx)>dp(10)&&Math.abs(dx)>Math.abs(dy))heroHorizontal=true;if(!heroHorizontal&&Math.abs(dy)>dp(10))v.getParent().requestDisallowInterceptTouchEvent(false);return true;
                case MotionEvent.ACTION_UP:float distance=event.getX()-heroDownX;v.getParent().requestDisallowInterceptTouchEvent(false);if(heroHorizontal){if(Math.abs(distance)>dp(36))showHeroSlide(heroIndex+(distance<0?1:-1),distance<0?1:-1);}else if(Math.abs(event.getY()-heroDownY)<dp(10))v.performClick();scheduleHero();return true;
                case MotionEvent.ACTION_CANCEL:v.getParent().requestDisallowInterceptTouchEvent(false);scheduleHero();return true;
                default:return true;
            }
        });
        heroDots=row();heroDots.setGravity(Gravity.CENTER);
        for(int i=0;i<5;i++){final int index=i;FrameLayout target=new FrameLayout(this);View dot=new View(this);target.addView(dot,new FrameLayout.LayoutParams(dp(18),dp(3),Gravity.CENTER));target.setContentDescription(I18n.t("我的音乐")+" "+(i+1)+" / 5");target.setFocusable(true);target.setOnClickListener(v->showHeroSlide(index,Integer.compare(index,heroIndex)));heroDots.addView(target,new LinearLayout.LayoutParams(dp(28),dp(32)));}
        FrameLayout.LayoutParams dotsParams=new FrameLayout.LayoutParams(-2,dp(32),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);dotsParams.bottomMargin=dp(4);hero.addView(heroDots,dotsParams);updateHeroDots();
    }
    private final Runnable pulse=new Runnable(){public void run(){PlaybackService p=PlaybackService.instance;if(p!=null){Track t=p.current();if(wave!=null&&activityVisible){wave.setPlaybackState(p.playing(),p.position());if(waveStatus!=null&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){setText(waveStatus,wave.captureStatus());waveStatus.setVisibility(wave.captureStatus().isEmpty()?View.GONE:View.VISIBLE);}}setText(playButton,p.playing()?"Ⅱ":"▶");if(cover!=null&&t!=null&&p.ready&&t.duration>0&&!dragging)cover.setProgress(p.position()/(float)t.duration);if(seek!=null&&p.ready&&!dragging){seek.setMax((int)t.duration);seek.setProgress(p.position());setText(elapsed,Track.time(p.position()));}if(page.equals("正在播放")&&t!=null&&!observed.equals(t.uri)){render();}if(lyricsView!=null&&t!=null&&activityVisible)lyricsView.position(p.position(),p.playing());}handler.postDelayed(this,250);}};
    @Override public void onCreate(Bundle saved){super.onCreate(saved);store=new MusicStore(this);store.initialize(this);page=store.flag("welcomed",false)?"首页":"欢迎";restoreNavigation(saved);startService(new Intent(this,PlaybackService.class));render();scan();handler.post(pulse);if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);}
    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private void setText(TextView v,String text){if(v!=null&&!text.contentEquals(v.getText()))v.setText(text);}
    private PlaybackService playerService(){return PlaybackService.instance;}
    static int[] themeColors(Context context){int i=Arrays.asList(THEMES).indexOf(new MusicStore(context).value("theme",THEMES[DEFAULT_THEME_INDEX]));return PALETTES[i<0?DEFAULT_THEME_INDEX:i];}
    static boolean lightTheme(Context context){return new MusicStore(context).value("theme",THEMES[DEFAULT_THEME_INDEX]).equals("Light");}
    static int primaryText(Context context){return lightTheme(context)?0xFF172C32:0xFFF8F3FF;}
    static int secondaryText(Context context){return lightTheme(context)?0xFF53656C:0xFFBCAED6;}
    static void themeSystemBars(Window window,int[] colors){
        window.setStatusBarColor(colors[0]);window.setNavigationBarColor(colors[0]);
        int flags=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        View decor=window.getDecorView();decor.setSystemUiVisibility((decor.getSystemUiVisibility()&~flags)|(Color.red(colors[0])>200?flags:0));
    }
    private void applyTheme(){int i=Arrays.asList(THEMES).indexOf(store.value("theme",THEMES[DEFAULT_THEME_INDEX]));if(i<0)i=DEFAULT_THEME_INDEX;int[] p=PALETTES[i];BG=p[0];ACCENT=p[1];SECOND=p[2];PANEL=p[3];WHITE=primaryText(this);MUTED=secondaryText(this);themeSystemBars(getWindow(),p);}
    private GradientDrawable shape(int color,int stroke,int radius){return CardStyle.background(color,dp(radius));}
    private void balancedSurface(View view,int radius){CardStyle.applyBalanced(view,BG,PANEL,ACCENT,radius);if(view instanceof TextView)((TextView)view).setTextColor(WHITE);}
    private void surface(View view,int radius){CardStyle.apply(view,PANEL,ACCENT,radius);if(view instanceof TextView)((TextView)view).setTextColor(WHITE);}
    private GradientDrawable gradient(int a,int b,int radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});d.setCornerRadius(dp(radius));return d;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setClipChildren(false);l.setClipToPadding(false);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setClipChildren(false);l.setClipToPadding(false);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void gap(LinearLayout l,int h){l.addView(new Space(this),new LinearLayout.LayoutParams(1,dp(h)));}
    private TextView text(String s,int size,int color){return rawText(I18n.t(s),size,color);}
    private TextView rawText(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    private TextView rawTitle(String s,int size){TextView t=rawText(s,size,WHITE);t.setTypeface(null,Typeface.BOLD);return t;}
    private TextView title(String s,int size){TextView t=text(s,size,WHITE);t.setTypeface(null,Typeface.BOLD);return t;}
    private int onAccent(){return Color.luminance(ACCENT)>.4f?CardStyle.mix(BG,Color.BLACK,.62f):0xFFFFFFFF;}
    private int well(){return CardStyle.mix(BG,Color.BLACK,lightTheme(this)?.07f:.26f);}
    private TextView lit(TextView view,boolean on){if(on)view.setTextColor(ACCENT);return view;}
    private TextView tabular(TextView view){view.setFontFeatureSettings("tnum");return view;}
    private TextView button(String s,Runnable action){TextView t=text(s,14,onAccent());t.setTypeface(null,Typeface.BOLD);t.setGravity(Gravity.CENTER);t.setPadding(dp(12),dp(10),dp(12),dp(10));t.setMinHeight(dp(48));t.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x30FFFFFF),shape(ACCENT,0,12),null));t.setOnClickListener(v->action.run());return t;}
    private TextView icon(String label,String glyph,Runnable action){TextView t=text(glyph,24,WHITE);t.setGravity(Gravity.CENTER);t.setMinWidth(dp(46));t.setMinHeight(dp(46));t.setContentDescription(I18n.t(label));t.setOnClickListener(v->action.run());return t;}
    @Override protected void onSaveInstanceState(Bundle out){
        rememberListScroll();
        out.putString("page",page);out.putString("category",category);out.putString("detailTitle",detailTitle);
        out.putString("detailCategory",detailCategory);out.putBoolean("detailIsFolder",detailIsFolder);
        out.putString("playlistName",playlistName);out.putString("query",query);out.putBoolean("lyricsVisible",lyricsVisible);
        out.putStringArrayList("navigationBack",new ArrayList<>(back));
        Bundle scroll=new Bundle();for(Map.Entry<String,Integer> entry:listScrollPositions.entrySet())scroll.putInt(entry.getKey(),entry.getValue());
        out.putBundle("listScrollPositions",scroll);super.onSaveInstanceState(out);
    }
    private void restoreNavigation(Bundle saved){
        if(saved==null)return;
        page=saved.getString("page",page);category=saved.getString("category",category);
        detailTitle=saved.getString("detailTitle",detailTitle);detailCategory=saved.getString("detailCategory",detailCategory);
        detailIsFolder=saved.getBoolean("detailIsFolder");playlistName=saved.getString("playlistName",playlistName);
        query=saved.getString("query",query);lyricsVisible=saved.getBoolean("lyricsVisible");
        ArrayList<String> history=saved.getStringArrayList("navigationBack");if(history!=null)back.addAll(history);
        Bundle scroll=saved.getBundle("listScrollPositions");if(scroll!=null)for(String key:scroll.keySet())listScrollPositions.put(key,scroll.getInt(key));
    }
    private void go(String next){if(!page.equals(next))back.push(page);page=next;render();}
    private void tab(String next){back.clear();page=next;query="";render();}
    private void back(){if(!back.isEmpty()){page=back.pop();render();}else if(!page.equals("首页")&&!page.equals("欢迎"))tab("首页");else finish();}
    private boolean mainPage(){return Arrays.asList("首页","音乐库","正在播放","播放列表","上传音乐（Web）","设置").contains(page);}
    private void updateScreenAwake(){
        if(activityVisible&&(page.equals("正在播放")||upload!=null))getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    private String listScrollKey(){
        switch(page){
            case "音乐库":return page+":"+category;
            case "歌曲列表":return page+":"+detailCategory+":"+detailTitle;
            case "歌单详情":return page+":"+playlistName;
            case "搜索":return page+":"+query;
            default:return page;
        }
    }
    private void rememberListScroll(){
        if(pageScroll!=null&&renderedListKey!=null&&!restoringListScroll&&pageScroll.getHeight()>0)
            listScrollPositions.put(renderedListKey,pageScroll.getScrollY());
    }
    private void restoreListScroll(ScrollView scroll){
        pageScroll=scroll;renderedListKey=listScrollKey();
        int position=renderedListKey==null?0:listScrollPositions.getOrDefault(renderedListKey,0);
        restoringListScroll=true;
        scroll.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener(){
            @Override public void onGlobalLayout(){
                scroll.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                if(pageScroll!=scroll)return;
                scroll.scrollTo(0,position);restoringListScroll=false;
            }
        });
    }
    void restoreDialogScroll(ScrollView scroll,String key,int initialPosition){
        String savedKey="dialog:"+key;
        int position=listScrollPositions.getOrDefault(savedKey,initialPosition);
        boolean[] restoring={true};
        scroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->{if(!restoring[0])listScrollPositions.put(savedKey,y);});
        scroll.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener(){
            @Override public void onGlobalLayout(){
                scroll.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                scroll.scrollTo(0,position);restoring[0]=false;
            }
        });
    }
    private void render(){rememberListScroll();pageScroll=null;renderedListKey=null;updateScreenAwake();stopPlaylistDrag();stopHomeHero();applyTheme();wave=null;waveStatus=null;cover=null;seek=null;elapsed=null;playButton=null;lyricsView=null;
        root=column();root.setClipChildren(true);root.setClipToPadding(true);root.setPadding(dp(20),dp(6),dp(20),0);root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{BG,CardStyle.mix(BG,PANEL,.35f),BG}));setContentView(root);
        if(Build.VERSION.SDK_INT>=35){root.setOnApplyWindowInsetsListener((v,in)->{Insets b=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(dp(20)+b.left,dp(6)+b.top,dp(20)+b.right,b.bottom);return in;});root.requestApplyInsets();}
        if(page.equals("欢迎")){welcome();return;}
        LinearLayout head=row();head.addView(icon(mainPage()?I18n.t("打开菜单"):I18n.t("返回"),mainPage()?"☰":"‹",mainPage()?this::menu:this::back));String label=page.equals("歌曲列表")?detailTitle:page.equals("歌单详情")?playlistName:page;
        TextView heading=rawTitle(page.equals("歌曲列表")?(detailIsFolder&&detailTitle.equals("App 音乐")?I18n.t(label):label):page.equals("歌单详情")?I18n.playlist(label):I18n.t(label),24);heading.setLetterSpacing(-.01f);heading.setSingleLine();heading.setEllipsize(TextUtils.TruncateAt.END);head.addView(heading,new LinearLayout.LayoutParams(0,dp(48),1));
        if(page.equals("播放列表"))head.addView(icon(I18n.t("新建播放列表"),"＋",()->editPlaylist(null)));
        else if(page.equals("歌单详情"))head.addView(icon(I18n.t("歌单菜单"),"⋮",this::playlistMenu));
        else if(page.equals("正在播放"))head.addView(icon(I18n.t("歌曲菜单"),"⋮",()->{if(playerService()!=null&&playerService().current()!=null)trackMenu(playerService().current());}));
        else if(mainPage())head.addView(icon(I18n.t("搜索音乐"),"⌕",()->go("搜索")));root.addView(head);
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(true);scroll.setFocusableInTouchMode(true);scroll.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);scroll.setClipChildren(true);scroll.setClipToPadding(true);scroll.addOnLayoutChangeListener((view,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom)->view.setClipBounds(new Rect(0,0,right-left,bottom-top)));body=column();body.setPadding(0,dp(2),0,dp(18));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        switch(page){case "首页":home();break;case "音乐库":library();break;case "播放列表":playlists();break;case "我喜欢":showTracks(appTracks(resolve(store.list("favorites"))),I18n.t("还没有收藏，点击歌曲旁的爱心收藏。"));break;case "最近播放":showTracks(resolve(store.list("recent")),I18n.t("播放过的歌曲会出现在这里。"));break;case "歌曲列表":folderDetail();break;case "歌单详情":playlistDetail();break;case "正在播放":player();break;case "搜索":searchPage();break;case "上传音乐（Web）":uploadPage();break;case "均衡器":equalizer();break;case "播放设置":playbackSettings();break;case "设置":settings();break;case "主题":themes();break;}
        if(mainPage())navigation();
        restoreListScroll(scroll);
    }
    private void menu(){String[] items={"首页","音乐库","播放列表","最近播放","我喜欢","上传音乐（Web）","均衡器","播放设置","主题","设置","退出应用"};int[] icons={R.drawable.ic_nav_home,R.drawable.ic_library,R.drawable.ic_nav_playlists,R.drawable.ic_menu_recent,R.drawable.ic_playlist_favorite,R.drawable.ic_menu_upload,R.drawable.ic_menu_equalizer,R.drawable.ic_menu_playback,R.drawable.ic_menu_theme,R.drawable.ic_nav_settings,R.drawable.ic_menu_exit};new BottomSheetDialog.Builder(this).setTitle("XYU Music").setItemIcons(icons).setItems(I18n.labels(items),(d,i)->{if(items[i].equals("退出应用"))exitApp();else go(items[i]);}).show();}
    private void exitApp(){
        activityVisible=false;handler.removeCallbacks(pulse);stopHomeHero();stopUpload();
        PlaybackService service=playerService();if(service!=null)service.closePlayback();
        else stopService(new Intent(this,PlaybackService.class));
        finishAndRemoveTask();
    }
    private void welcome(){LinearLayout content=column();content.setGravity(Gravity.CENTER);root.addView(content,new LinearLayout.LayoutParams(-1,0,1));Art art=new Art(7,true);content.addView(art,new LinearLayout.LayoutParams(dp(264),dp(150)));gap(content,24);TextView brand=title("XYU Music",34);brand.setLetterSpacing(-.02f);brand.setGravity(Gravity.CENTER);content.addView(brand);gap(content,12);TextView tagline=text(I18n.t("你的专属音乐播放器"),16,MUTED);tagline.setGravity(Gravity.CENTER);content.addView(tagline);gap(content,50);root.addView(button(I18n.t("开始使用 →"),()->{store.flag("welcomed",true,true);tab("首页");}));gap(root,12);TextView restore=button(I18n.t("已有数据恢复"),this::webBackup);surface(restore,18);root.addView(restore);gap(root,30);}
    private void home(){FrameLayout hero=new FrameLayout(this);hero.setBackground(shape(PANEL,0,16));hero.setClipToOutline(true);hero.addView(new Art(2,false),new FrameLayout.LayoutParams(-1,-1));View veil=new View(this);veil.setBackgroundColor(0x99000000);hero.addView(veil,new FrameLayout.LayoutParams(-1,-1));LinearLayout copy=column();copy.setPadding(dp(20),dp(20),dp(20),0);TextView heroTitle=title(I18n.t("我的音乐"),23);heroTitle.setTextColor(0xFFF8F3FF);copy.addView(heroTitle);gap(copy,4);copy.addView(text(I18n.t("播放本地音乐"),13,0xFFF8F3FF));hero.addView(copy);hero.addView(new Corners(),new FrameLayout.LayoutParams(-1,-1));hero.setOnClickListener(v->go("音乐库"));homeHero=hero;body.addView(hero,new LinearLayout.LayoutParams(-1,dp(176)));addHeroControls(hero);loadHomeHero();gap(body,14);
        LinearLayout keys=row();shortcut(keys,"▶","最近播放",()->go("最近播放"));shortcut(keys,"♡","我喜欢",()->go("我喜欢"));shortcut(keys,"▤","播放列表",()->go("播放列表"));shortcut(keys,"⇧",I18n.t("上传音乐\n(Web)"),()->go("上传音乐（Web）"));body.addView(keys);gap(body,10);
        LinearLayout heading=row();heading.addView(title(I18n.t("最近添加"),18),new LinearLayout.LayoutParams(0,dp(42),1));heading.addView(icon(I18n.t("导入音乐"),"⊕",this::importMusic));body.addView(heading);if(tracks.isEmpty())empty();else list(body,new ArrayList<>(tracks.subList(0,Math.min(6,tracks.size()))));}
    private void shortcut(LinearLayout parent,String glyph,String label,Runnable action){LinearLayout card=column();card.setGravity(Gravity.CENTER);card.setPadding(dp(3),dp(8),dp(3),dp(8));balancedSurface(card,12);TextView i=text(glyph,19,ACCENT);i.setGravity(Gravity.CENTER);card.addView(i,new LinearLayout.LayoutParams(-1,dp(28)));TextView caption=text(label,11,WHITE);caption.setGravity(Gravity.CENTER);caption.setMaxLines(2);caption.setEllipsize(TextUtils.TruncateAt.END);caption.setLineSpacing(0,.92f);card.addView(caption,new LinearLayout.LayoutParams(-1,-2));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(74),1);lp.setMarginStart(parent.getChildCount()==0?0:dp(8));parent.addView(card,lp);card.setOnClickListener(v->action.run());}
    private void empty(){gap(body,16);body.addView(title(I18n.t("把喜欢的音乐装进手机"),20));gap(body,8);body.addView(text(I18n.t("从手机导入，或通过浏览器上传。\n音乐将保存在 App 音乐文件夹。"),14,MUTED));gap(body,20);body.addView(button(I18n.t("＋ 导入音乐"),this::importMusic));if(!page.equals("首页")){gap(body,10);body.addView(button(I18n.t("⇧ 网页上传"),()->go("上传音乐（Web）")));}}
    private void scan(){if(scanning)return;scanning=true;io.execute(()->{ArrayList<Track> found=Track.scan(this);runOnUiThread(()->{scanning=false;found.removeIf(t->t.isAppMusic(this)&&!new File(Uri.parse(t.uri).getPath()).isFile());for(int i=0;i<found.size();i++)found.set(i,TrackEdits.apply(this,found.get(i)));tracks=found;if(!isFinishing())render();});});}
    private void permission(){String p=Build.VERSION.SDK_INT>=33?Manifest.permission.READ_MEDIA_AUDIO:Manifest.permission.READ_EXTERNAL_STORAGE;if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{p},10);else scan();}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==12){render();return;}if(r==10){scan();if(g.length>0&&g[0]!=PackageManager.PERMISSION_GRANTED)toast(I18n.t("未获扫描权限，仍可导入或通过网页上传音乐"));}}
    private ArrayList<Track> resolve(List<String> uris){ArrayList<Track> result=new ArrayList<>();Map<String,Track> map=new HashMap<>();for(Track t:tracks)map.put(t.uri,t);for(String uri:uris)if(map.containsKey(uri))result.add(map.get(uri));return result;}
    private void library(){LinearLayout tabs=row();tabs.setPadding(dp(3),dp(3),dp(3),dp(3));tabs.setBackground(shape(well(),0,14));for(String name:new String[]{"歌曲","歌手","专辑","文件夹"}){TextView t=text(name,14,category.equals(name)?onAccent():MUTED);t.setGravity(Gravity.CENTER);if(category.equals(name)){t.setBackground(shape(ACCENT,0,11));t.setTypeface(null,Typeface.BOLD);}tabs.addView(t,new LinearLayout.LayoutParams(0,dp(38),1));t.setOnClickListener(v->{category=name;render();});}body.addView(tabs);gap(body,12);
        ArrayList<Track> songs=appTracks(tracks);songs.sort(Track.NAME_ORDER);
        List<Track> libraryTracks=category.equals("文件夹")?tracks:songs;
        LinearLayout tools=row();tools.addView(text(libraryTracks.size()+I18n.t(" 首歌曲"),12,MUTED),new LinearLayout.LayoutParams(0,dp(40),1));tools.addView(icon(I18n.t("扫描手机"),"↻",this::permission));tools.addView(icon(I18n.t("导入音乐"),"＋",this::importMusic));body.addView(tools);
        if(category.equals("歌曲")){if(songs.isEmpty())showTracks(songs,I18n.t("App 音乐文件夹还没有歌曲，可导入音乐或从其他文件夹复制。"));else list(body,songs);return;}
        LinkedHashMap<String,ArrayList<Track>> groups=new LinkedHashMap<>();if(category.equals("文件夹"))groups.put("App 音乐",new ArrayList<>());
        for(Track t:libraryTracks){String key=category.equals("歌手")?t.artist:category.equals("专辑")?t.album:t.folder;groups.computeIfAbsent(key,k->new ArrayList<>()).add(t);}
        LinearLayout gridRow=null;int position=0;String groupCategory=category;boolean folders=groupCategory.equals("文件夹");
        for(Map.Entry<String,ArrayList<Track>> e:groups.entrySet()){
            if(position%2==0){gridRow=row();gridRow.setGravity(Gravity.TOP);body.addView(gridRow,new LinearLayout.LayoutParams(-1,-2));}
            String label=folders&&e.getKey().equals("App 音乐")?I18n.t(e.getKey()):e.getKey();
            LinearLayout item=column();item.addView(libraryGroupArtwork(e.getValue(),folders),new LinearLayout.LayoutParams(-1,-2));
            TextView name=rawTitle(label,15);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);name.setPadding(dp(2),dp(8),dp(2),0);
            item.addView(name,new LinearLayout.LayoutParams(-1,-2));
            item.setContentDescription(label);item.setFocusable(true);
            item.setOnClickListener(v->{detailIsFolder=folders;detailCategory=groupCategory;detailTitle=e.getKey();detailTracks=e.getValue();go("歌曲列表");});
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
            if(position%2==0)params.setMarginEnd(dp(7));else params.setMarginStart(dp(7));
            params.bottomMargin=dp(20);gridRow.addView(item,params);position++;
        }
        if(position%2!=0){Space spacer=new Space(this);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,0,1);params.setMarginStart(dp(7));gridRow.addView(spacer,params);}
        if(groups.isEmpty())showTracks(songs,I18n.t("App 音乐文件夹还没有歌曲，可导入音乐或从其他文件夹复制。"));}
    private void showTracks(ArrayList<Track> list,String emptyText){if(list.isEmpty()){body.addView(text(emptyText,15,MUTED));gap(body,20);body.addView(button(I18n.t("＋ 导入音乐"),this::importMusic));return;}body.addView(button(I18n.t("▶ 播放全部 · ")+list.size()+I18n.t(" 首"),()->play(list,0)));gap(body,12);list(body,list);}
    private void list(LinearLayout parent,List<Track> data){PlaybackService service=playerService();String nowUri=service!=null&&service.current()!=null?service.current().uri:"";for(int i=0;i<data.size();i++){Track t=data.get(i);final int at=i;LinearLayout cell=row();cell.setPadding(0,dp(8),0,dp(8));boolean playlistRows=page.equals("歌单详情");if(playlistRows){TextView number=rawText(String.valueOf(i+1),11,MUTED);number.setGravity(Gravity.CENTER);cell.addView(number,new LinearLayout.LayoutParams(dp(24),dp(40)));}cell.addView(art(t),new LinearLayout.LayoutParams(dp(playlistRows?40:48),dp(playlistRows?40:48)));LinearLayout info=column();info.setPadding(dp(12),0,dp(4),0);TextView name=rawText(t.title,15,nowUri.equals(t.uri)?ACCENT:WHITE);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);info.addView(name);TextView artist=rawText(t.artist,12,MUTED);artist.setSingleLine();artist.setEllipsize(TextUtils.TruncateAt.END);info.addView(artist);cell.addView(info,new LinearLayout.LayoutParams(0,dp(48),1));cell.addView(tabular(text(Track.time(t.duration),11,MUTED)));cell.addView(icon(I18n.t("更多：")+t.title,"⋮",()->trackMenu(t)));cell.setOnClickListener(v->play(new ArrayList<>(data),at));parent.addView(cell);if(page.equals("歌单详情")||page.equals("我喜欢")){String listName=page.equals("我喜欢")?null:playlistName;draggableItem(cell,t.uri,()->listName==null?store.list("favorites"):store.playlist(listName),(source,target)->store.movePlaylistTrack(listName,source,target));}}if(page.equals("歌单详情")||page.equals("我喜欢"))enableDragScrolling();}
    private void play(List<Track> songs,int index){if(playerService()==null){toast(I18n.t("播放器正在准备，请稍后重试"));return;}rememberSearch();playerService().play(songs,index);if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED&&!store.flag("askedNotification",false)){store.flag("askedNotification",true,true);requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},11);}go("正在播放");}
    private boolean canDeleteMusicFile(Track t){return (page.equals("音乐库")||page.equals("歌曲列表"))&&t.isAppMusic(this);}
    private void trackMenu(Track t){
        Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=column();sheet.setClipChildren(true);sheet.setClipToPadding(true);sheet.setPadding(dp(12),dp(16),dp(12),dp(12));
        balancedSurface(sheet,24);sheet.setClipToOutline(true);
        LinearLayout heading=row();heading.setPadding(dp(8),0,0,dp(16));heading.addView(art(t),new LinearLayout.LayoutParams(dp(56),dp(56)));
        LinearLayout info=column();info.setPadding(dp(14),0,dp(4),0);
        TextView title=rawTitle(t.title,18);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);info.addView(title);
        TextView artist=rawText(t.artist,13,MUTED);artist.setSingleLine();artist.setEllipsize(TextUtils.TruncateAt.END);info.addView(artist);
        info.addView(rawText(Track.time(t.duration),12,MUTED));heading.addView(info,new LinearLayout.LayoutParams(0,-2,1));
        heading.addView(icon(I18n.t("关闭"),"×",dialog::dismiss));sheet.addView(heading);
        menuAction(sheet,dialog,store.liked(t.uri)?"♥":"♡",store.liked(t.uri)?"取消喜欢":"我喜欢",ACCENT,()->{store.like(t.uri);render();});
        menuAction(sheet,dialog,"＋","添加到播放列表",ACCENT,()->addToPlaylist(t));
        menuAction(sheet,dialog,"≡","加入播放队列",ACCENT,()->{if(playerService()!=null){playerService().enqueue(t);toast(I18n.t("已加入播放队列"));}});
        menuAction(sheet,dialog,"✎","歌曲信息",ACCENT,()->editTrack(t));
        if(page.equals("歌单详情")){
            menuDivider(sheet);String name=playlistName;
            menuAction(sheet,dialog,"−","从此歌单移除",MUTED,()->{ArrayList<String> songs=store.playlist(name);songs.remove(t.uri);store.playlist(name,songs);render();});
        }
        if(canDeleteMusicFile(t)){menuDivider(sheet);menuAction(sheet,dialog,"×","删除音乐文件",0xFFFF969B,()->confirmDelete(t));}
        showMenuSheet(dialog,sheet);
    }
    private void showMenuSheet(Dialog dialog,LinearLayout sheet){
        ScrollView viewport=new ScrollView(this){@Override protected void onMeasure(int width,int height){super.onMeasure(width,View.MeasureSpec.makeMeasureSpec((int)(getResources().getDisplayMetrics().heightPixels*.75f),View.MeasureSpec.AT_MOST));}};
        viewport.setVerticalScrollBarEnabled(false);viewport.addView(sheet);viewport.setBackground(CardStyle.background(PANEL,dp(24)));viewport.setClipToOutline(true);
        dialog.setContentView(viewport);dialog.setCanceledOnTouchOutside(true);
        BottomSheetDialog.configureWindow(dialog);dialog.show();BottomSheetDialog.sizeWindow(dialog);
    }
    private void menuDivider(LinearLayout sheet){View line=new View(this);line.setBackgroundColor(CardStyle.mix(PANEL,MUTED,.18f));LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,dp(1));params.setMargins(dp(12),dp(8),dp(12),dp(8));sheet.addView(line,params);}
    private void menuAction(LinearLayout sheet,Dialog dialog,String glyph,String label,int color,Runnable action){
        LinearLayout item=row();item.setMinimumHeight(dp(DEFAULT_ROW_HEIGHT_DP));item.setPadding(dp(12),dp(8),dp(12),dp(8));
        GradientDrawable mask=new GradientDrawable();mask.setColor(Color.WHITE);mask.setCornerRadius(dp(12));
        item.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf((ACCENT&0x00FFFFFF)|0x26000000),null,mask));
        int actionColor=color==0xFFFF969B&&lightTheme(this)?0xFFB42335:color;
        TextView symbol=rawText(glyph,24,actionColor);symbol.setGravity(Gravity.CENTER);symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);item.addView(symbol,new LinearLayout.LayoutParams(dp(32),dp(32)));
        TextView caption=text(label,15,color==0xFFFF969B?actionColor:WHITE);caption.setPadding(dp(14),0,0,0);caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);item.addView(caption,new LinearLayout.LayoutParams(0,-2,1));
        item.setContentDescription(I18n.t(label));item.setFocusable(true);item.setOnClickListener(v->{dialog.dismiss();action.run();});sheet.addView(item,new LinearLayout.LayoutParams(-1,-2));
    }
    private void confirmDelete(Track t){if(!canDeleteMusicFile(t))return;new BottomSheetDialog.Builder(this).setTitle(I18n.t("删除“")+t.title+"”？").setMessage(I18n.t("将永久删除 App 音乐文件夹中的此歌曲，并从播放列表、收藏及最近播放中移除。其他文件夹中的原文件不受影响。")).setNegativeButton(I18n.t("取消"),null).setPositiveButton(I18n.t("删除"),(d,w)->deleteTrack(t)).show();}
    private void deleteTrack(Track t){
        try{MusicFiles.delete(this,t);}catch(IOException e){toast(I18n.t("删除失败：")+e.getMessage());return;}
        if(playerService()!=null)playerService().removeTrack(t.uri);
        tracks.removeIf(song->song.uri.equals(t.uri));detailTracks.removeIf(song->song.uri.equals(t.uri));
        artCache.evictAll();noArt.clear();render();toast(I18n.t("已删除音乐文件"));
    }
    private void editTrack(Track t){startActivityForResult(new Intent(this,TrackEditorActivity.class).putExtra("uri",t.uri).putExtra("title",t.title).putExtra("artist",t.artist).putExtra("album",t.album).putExtra("folder",t.folder).putExtra("duration",t.duration),40);}
    private void refreshTrackEdits(){lyricsTrack="";artCache.evictAll();noArt.clear();for(int i=0;i<tracks.size();i++)tracks.set(i,TrackEdits.apply(this,tracks.get(i)));if(playerService()!=null)playerService().refreshMetadata();render();scan();}
    private void navigation(){LinearLayout nav=row();View rule=new View(this);rule.setBackgroundColor(CardStyle.mix(BG,MUTED,.16f));LinearLayout.LayoutParams ruleParams=new LinearLayout.LayoutParams(-1,Math.max(1,dp(.5f)));ruleParams.setMargins(-dp(20),0,-dp(20),0);root.addView(rule,ruleParams);String[] names={"首页","播放列表","正在播放","音乐库","设置"};int[] icons={R.drawable.ic_nav_home,R.drawable.ic_nav_playlists,R.drawable.ic_nav_play,R.drawable.ic_library,R.drawable.ic_nav_settings};for(int i=0;i<names.length;i++){String name=names[i];boolean active=page.equals(name);int color=active?ACCENT:CardStyle.mix(BG,MUTED,.72f);LinearLayout item=column();item.setGravity(Gravity.CENTER);ImageView glyph=new ImageView(this);glyph.setImageResource(icons[i]);glyph.setImageTintList(ColorStateList.valueOf(color));glyph.setScaleType(ImageView.ScaleType.CENTER_INSIDE);glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);item.addView(glyph,new LinearLayout.LayoutParams(-1,dp(22)));TextView label=text(I18n.t(name),10,color);label.setGravity(Gravity.CENTER);label.setMaxLines(1);label.setAutoSizeTextTypeUniformWithConfiguration(8,10,1,android.util.TypedValue.COMPLEX_UNIT_SP);item.addView(label,new LinearLayout.LayoutParams(-1,dp(18)));item.setContentDescription(I18n.t(name));item.setSelected(active);item.setOnClickListener(v->tab(name));nav.addView(item,new LinearLayout.LayoutParams(0,dp(50),1));}LinearLayout.LayoutParams navParams=new LinearLayout.LayoutParams(-1,-2);navParams.setMargins(-dp(12),dp(2),-dp(12),dp(2));root.setClipToPadding(false);root.addView(nav,navParams);}
    private LinearLayout card(String name,String sub,int seed,Runnable action,Runnable more){boolean libraryGroup=page.equals("音乐库"),compact=page.equals("播放列表")||libraryGroup;LinearLayout c=row();c.setMinimumHeight(dp(DEFAULT_ROW_HEIGHT_DP));c.setPadding(dp(libraryGroup?14:8),dp(libraryGroup?5:compact?3:8),dp(libraryGroup?12:4),dp(libraryGroup?5:compact?3:8));if(compact)balancedSurface(c,12);else surface(c,14);Art a=new Art(seed,false);a.setBackground(shape(PANEL,0,10));a.setClipToOutline(true);c.addView(a,new LinearLayout.LayoutParams(dp(compact?40:64),dp(compact?40:64)));LinearLayout info=column();info.setPadding(dp(14),0,0,0);TextView title=rawTitle(name,15);title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.END);info.addView(title);info.addView(text(sub,12,MUTED));c.addView(info,new LinearLayout.LayoutParams(0,-2,1));if(more!=null)c.addView(icon(I18n.t("管理 ")+name,"⋮",more));c.setOnClickListener(v->action.run());body.addView(c);gap(body,libraryGroup?8:10);return c;}
    private int playlistDragScroll;
    private final Runnable scrollPlaylistDrag=new Runnable(){public void run(){
        if(playlistDragScroll==0||!(page.equals("播放列表")||page.equals("歌单详情")||page.equals("我喜欢"))||!(body.getParent() instanceof ScrollView))return;
        ((ScrollView)body.getParent()).scrollBy(0,playlistDragScroll);handler.postDelayed(this,16);
    }};
    private void stopPlaylistDrag(){playlistDragScroll=0;handler.removeCallbacks(scrollPlaylistDrag);}
    private void updatePlaylistDrag(View view,DragEvent event){
        if(!(body.getParent() instanceof ScrollView))return;
        ScrollView scroll=(ScrollView)body.getParent();int[] location=new int[2];view.getLocationOnScreen(location);
        float y=location[1]+event.getY();Rect bounds=new Rect();scroll.getGlobalVisibleRect(bounds);
        int delta=y<bounds.top+dp(48)?-dp(6):y>bounds.bottom-dp(48)?dp(6):0;
        if(delta!=playlistDragScroll){stopPlaylistDrag();playlistDragScroll=delta;if(delta!=0)handler.post(scrollPlaylistDrag);}
    }
    private void draggableItem(View card,String id,java.util.function.Supplier<ArrayList<String>> items,java.util.function.BiConsumer<String,String> move){
        card.setOnLongClickListener(v->v.startDragAndDrop(ClipData.newPlainText("playlist",id),new View.DragShadowBuilder(v),id,0));
        card.setOnDragListener((v,event)->{
            if(!(event.getLocalState() instanceof String))return false;
            String source=(String)event.getLocalState();
            switch(event.getAction()){
                case DragEvent.ACTION_DRAG_STARTED:return items.get().contains(source);
                case DragEvent.ACTION_DRAG_ENTERED:if(!source.equals(id))v.setAlpha(.55f);return true;
                case DragEvent.ACTION_DRAG_LOCATION:updatePlaylistDrag(v,event);return true;
                case DragEvent.ACTION_DRAG_EXITED:v.setAlpha(1f);return true;
                case DragEvent.ACTION_DROP:stopPlaylistDrag();v.setAlpha(1f);int scrollY=((View)body.getParent()).getScrollY();move.accept(source,id);render();ScrollView scroll=(ScrollView)body.getParent();scroll.post(()->scroll.scrollTo(0,scrollY));return true;
                case DragEvent.ACTION_DRAG_ENDED:stopPlaylistDrag();v.setAlpha(1f);return true;
                default:return true;
            }
        });
    }
    private View folderArtwork(String folder){
        int icon=R.drawable.ic_folder_plain,color=0xFFD8BB86;
        // Match whole path components so a parent Music folder can contain specialized folders.
        Set<String> parts=new HashSet<>(Arrays.asList(folder.toLowerCase(Locale.ROOT).split("[/\\\\]+")));
        if(folder.equals("App 音乐")){icon=R.drawable.ic_folder_app;color=0xFF79D7C6;}
        else if(!Collections.disjoint(parts,Arrays.asList("recordings","recording","recorder","录音"))){icon=R.drawable.ic_folder_recording;color=0xFFE9A4BE;}
        else if(!Collections.disjoint(parts,Arrays.asList("ringtones","notifications","alarms","铃声"))){icon=R.drawable.ic_folder_ringtone;color=0xFFBCACE8;}
        else if(!Collections.disjoint(parts,Arrays.asList("download","downloads","下载"))){icon=R.drawable.ic_folder_download;color=0xFF8BCDDD;}
        else if(!Collections.disjoint(parts,Arrays.asList("music","audio","音乐","手机音乐"))){icon=R.drawable.ic_folder_music;color=0xFF9EBCE8;}
        FrameLayout tile=new FrameLayout(this);tile.setBackground(shape(CardStyle.mix(BG,color,.10f),0,10));tile.setClipToOutline(true);
        ImageView glyph=new ImageView(this);glyph.setImageResource(icon);glyph.setImageTintList(ColorStateList.valueOf(color));glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-1);lp.setMargins(dp(5),dp(5),dp(5),dp(5));tile.addView(glyph,lp);
        tile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return tile;
    }
    private View playlistArtwork(String name){return playlistIconView(store.playlistIcon(name));}
    private View playlistIconView(String choice){return playlistIconView(choice,false);}
    private View playlistIconView(String choice,boolean flat){
        int icon=R.drawable.ic_playlist_music,color=0xFF9EBCE8;
        if(choice.equals("favorite")){icon=R.drawable.ic_playlist_favorite;color=0xFFE9A4BE;}
        else switch(choice){
            case "focus":icon=R.drawable.ic_playlist_focus;color=0xFFE4C18D;break;
            case "sleep":icon=R.drawable.ic_playlist_sleep;color=0xFFBCACE8;break;
            case "run":icon=R.drawable.ic_playlist_run;color=0xFF91D4B4;break;
            case "travel":icon=R.drawable.ic_playlist_travel;color=0xFF8BCDDD;break;
        }
        FrameLayout tile=new FrameLayout(this);
        if(flat)tile.setBackgroundColor(CardStyle.mix(CardStyle.mix(BG,PANEL,.45f),ACCENT,.14f));
        else{tile.setBackground(shape(CardStyle.mix(PANEL,color,.14f),0,10));tile.setClipToOutline(true);}
        if(choice.startsWith("image:"))try{byte[] bytes=android.util.Base64.decode(choice.substring(6),android.util.Base64.DEFAULT);Bitmap bitmap=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(bitmap!=null){ImageView photo=new ImageView(this);photo.setScaleType(ImageView.ScaleType.CENTER_CROP);photo.setImageBitmap(bitmap);tile.addView(photo,new FrameLayout.LayoutParams(-1,-1));return tile;}}catch(IllegalArgumentException ignored){}

        ImageView glyph=new ImageView(this);glyph.setImageResource(icon);glyph.setImageTintList(ColorStateList.valueOf(flat?CardStyle.mix(BG,MUTED,.35f):color));glyph.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams lp=flat?new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER):new FrameLayout.LayoutParams(-1,-1);if(!flat)lp.setMargins(dp(9),dp(9),dp(9),dp(9));tile.addView(glyph,lp);tile.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return tile;
    }
    private void playlists(){
        LinearLayout gridRow=null;int position=0;
        for(String id:store.playlistEntries()){
            if(position%2==0){gridRow=row();gridRow.setGravity(Gravity.TOP);body.addView(gridRow,new LinearLayout.LayoutParams(-1,-2));}
            String name=id.equals("favorites")?null:id.substring(9);
            String label=name==null?I18n.t("我喜欢"):I18n.playlist(name);
            ArrayList<Track> songs=appTracks(resolve(name==null?store.list("favorites"):store.playlist(name)));
            LinearLayout item=column();
            item.addView(playlistCollage(name,songs),new LinearLayout.LayoutParams(-1,-2));
            LinearLayout caption=row();caption.setPadding(dp(2),dp(4),0,0);
            TextView title=rawTitle(label,15);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
            caption.addView(title,new LinearLayout.LayoutParams(0,-2,1));
            caption.addView(icon(I18n.t("管理 ")+label,"⋮",()->playlistMenu(name)),new LinearLayout.LayoutParams(dp(40),dp(48)));
            item.addView(caption);
            item.setOnClickListener(v->{if(name==null)go("我喜欢");else{playlistName=name;go("歌单详情");}});
            item.setFocusable(true);
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
            if(position%2==0)params.setMarginEnd(dp(7));else params.setMarginStart(dp(7));
            params.bottomMargin=dp(16);gridRow.addView(item,params);
            draggableItem(item,id,store::playlistEntries,store::movePlaylistTo);position++;
        }
        if(position%2!=0){Space spacer=new Space(this);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,0,1);params.setMarginStart(dp(7));gridRow.addView(spacer,params);}
        enableDragScrolling();
    }
    private FrameLayout flatSquare(){
        FrameLayout square=new FrameLayout(this){
            @Override protected void onMeasure(int widthSpec,int heightSpec){int side=View.MeasureSpec.getSize(widthSpec);super.onMeasure(widthSpec,View.MeasureSpec.makeMeasureSpec(side,View.MeasureSpec.EXACTLY));}
        };
        GradientDrawable fill=new GradientDrawable();fill.setColor(CardStyle.mix(BG,PANEL,.45f));fill.setCornerRadius(dp(12));
        square.setBackground(fill);square.setClipToOutline(true);
        return square;
    }
    private View libraryGroupArtwork(List<Track> songs,boolean folder){
        FrameLayout square=flatSquare();
        ImageView fallback=new ImageView(this);fallback.setImageResource(folder?R.drawable.ic_folder_plain:R.drawable.ic_playlist_music);
        fallback.setImageTintList(ColorStateList.valueOf(CardStyle.mix(BG,MUTED,.35f)));
        fallback.setScaleType(ImageView.ScaleType.FIT_CENTER);fallback.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        square.addView(fallback,new FrameLayout.LayoutParams(dp(32),dp(32),Gravity.CENTER));
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        square.addView(image,new FrameLayout.LayoutParams(-1,-1));
        loadArtwork(image,new ArrayList<>(songs),0);return square;
    }
    private View playlistCollage(String name,List<Track> songs){
        FrameLayout square=flatSquare();
        LinearLayout mosaic=column();square.addView(mosaic,new FrameLayout.LayoutParams(-1,-1));
        ImageView[] images=new ImageView[4];
        for(int rowIndex=0;rowIndex<2;rowIndex++){
            LinearLayout strip=row();mosaic.addView(strip,new LinearLayout.LayoutParams(-1,0,1));
            for(int col=0;col<2;col++){
                FrameLayout tile=new FrameLayout(this);tile.addView(playlistIconView(store.playlistIcon(name),true),new FrameLayout.LayoutParams(-1,-1));
                ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                tile.addView(image,new FrameLayout.LayoutParams(-1,-1));images[rowIndex*2+col]=image;
                LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-1,1);
                if(col==0)params.setMarginEnd(dp(1));if(rowIndex==0)params.bottomMargin=dp(1);strip.addView(tile,params);
            }
        }
        loadArtwork(images,new ArrayList<>(songs),0,0);return square;
    }
    private void enableDragScrolling(){
        ((View)body.getParent()).setOnDragListener((v,event)->{
            if(!(event.getLocalState() instanceof String))return false;
            if(event.getAction()==DragEvent.ACTION_DRAG_LOCATION)updatePlaylistDrag(v,event);
            if(event.getAction()==DragEvent.ACTION_DRAG_ENDED||event.getAction()==DragEvent.ACTION_DRAG_EXITED||event.getAction()==DragEvent.ACTION_DROP)stopPlaylistDrag();
            return event.getAction()!=DragEvent.ACTION_DROP;
        });
    }
    private java.util.function.Consumer<String> playlistImageResult;
    private void editPlaylist(String old){
        EditText input=new EditText(this);input.setHint(I18n.t("播放列表名称"));input.setSingleLine();input.setTextColor(WHITE);input.setHintTextColor(MUTED);input.setBackgroundTintList(ColorStateList.valueOf(ACCENT));input.setMinHeight(dp(52));if(old!=null)input.setText(old);
        LinearLayout content=column();content.addView(input);String[] chosen={old==null?"music":store.playlistIcon(old)};
        boolean editable=old==null||store.playlistKind(old).equals("custom");
        if(editable){
            gap(content,12);content.addView(text(I18n.t("播放列表图标"),14,MUTED));LinearLayout options=row();content.addView(options);
            String[] choices={"music","favorite","focus","sleep","run","travel"};String[] labels={"音符","爱心","专注","睡眠","跑步","旅行"};
            FrameLayout preview=new FrameLayout(this);LinearLayout.LayoutParams previewParams=new LinearLayout.LayoutParams(dp(56),dp(56));previewParams.topMargin=dp(12);content.addView(preview,previewParams);
            Runnable update=()->{preview.removeAllViews();preview.addView(playlistIconView(chosen[0]),new FrameLayout.LayoutParams(-1,-1));for(int i=0;i<options.getChildCount();i++){View option=options.getChildAt(i);option.setSelected(choices[i].equals(chosen[0]));GradientDrawable border=new GradientDrawable();border.setColor(android.graphics.Color.TRANSPARENT);border.setCornerRadius(dp(12));border.setStroke(dp(2),choices[i].equals(chosen[0])?ACCENT:android.graphics.Color.TRANSPARENT);option.setBackground(border);}};
            for(int i=0;i<choices.length;i++){String value=choices[i];FrameLayout option=new FrameLayout(this);option.setPadding(dp(3),dp(3),dp(3),dp(3));option.addView(playlistIconView(value),new FrameLayout.LayoutParams(-1,-1));option.setContentDescription(I18n.t(labels[i]));option.setOnClickListener(v->{chosen[0]=value;update.run();});options.addView(option,new LinearLayout.LayoutParams(0,dp(48),1));}
            update.run();gap(content,8);TextView choose=text(I18n.t("选择图标图片"),14,ACCENT);choose.setGravity(Gravity.CENTER);balancedSurface(choose,12);choose.setOnClickListener(v->{playlistImageResult=value->{chosen[0]=value;update.run();};startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),41);});content.addView(choose,new LinearLayout.LayoutParams(-1,dp(48)));
        }else{gap(content,12);content.addView(text(I18n.t("系统播放列表图标不可修改"),13,MUTED));}
        BottomSheetDialog dialog=new BottomSheetDialog.Builder(this).setTitle(old==null?I18n.t("新建播放列表"):I18n.t("编辑播放列表")).setView(content).setNegativeButton(I18n.t("取消"),null).setPositiveButton(I18n.t("保存"),null).create();
        dialog.setOnDismissListener(d->playlistImageResult=null);
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{String name=input.getText().toString().trim();if(name.isEmpty()||name.length()>30){input.setError(I18n.t("请输入 1–30 个字符"));return;}if(!name.equals(old)&&store.playlistNames().contains(name)){input.setError(I18n.t("名称已存在"));return;}if(old==null){store.playlist(name,new ArrayList<>());store.put("playlistKind:"+name,"custom");}else store.renamePlaylist(old,name);if(editable)store.playlistIcon(name,chosen[0]);playlistName=name;dialog.dismiss();render();}));dialog.show();
    }
    private void playlistMenu(){playlistMenu(playlistName);}
    private void playlistMenu(String name){
        Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet=column();sheet.setClipChildren(true);sheet.setClipToPadding(true);sheet.setPadding(dp(12),dp(16),dp(12),dp(12));balancedSurface(sheet,24);
        String title=name==null?I18n.t("我喜欢"):I18n.playlist(name);
        ArrayList<Track> songs=appTracks(resolve(name==null?store.list("favorites"):store.playlist(name)));
        LinearLayout heading=row();heading.setPadding(dp(8),0,0,dp(16));
        View cover=playlistArtwork(name);cover.setClipToOutline(true);heading.addView(cover,new LinearLayout.LayoutParams(dp(56),dp(56)));
        LinearLayout info=column();info.setPadding(dp(14),0,dp(4),0);TextView caption=rawTitle(title,18);caption.setMaxLines(2);caption.setEllipsize(TextUtils.TruncateAt.END);info.addView(caption);gap(info,4);info.addView(text(songs.size()+I18n.t(" 首歌曲"),13,MUTED));heading.addView(info,new LinearLayout.LayoutParams(0,-2,1));heading.addView(icon(I18n.t("关闭"),"×",dialog::dismiss));sheet.addView(heading);
        if(name!=null){menuAction(sheet,dialog,"＋","添加歌曲",ACCENT,()->chooseTracks(name));menuAction(sheet,dialog,"✎",store.playlistKind(name).equals("custom")?"编辑播放列表":"重命名",ACCENT,()->editPlaylist(name));}
        String id=name==null?"favorites":"playlist:"+name;ArrayList<String> order=store.playlistEntries();int index=order.indexOf(id);
        if(index>0)menuAction(sheet,dialog,"↑","上移",ACCENT,()->{store.movePlaylist(id,-1);render();});
        if(index>=0&&index<order.size()-1)menuAction(sheet,dialog,"↓","下移",ACCENT,()->{store.movePlaylist(id,1);render();});
        if(name!=null){menuDivider(sheet);menuAction(sheet,dialog,"×","删除播放列表",0xFFFF969B,()->new BottomSheetDialog.Builder(this).setTitle(I18n.t("删除“")+name+"”？").setMessage(I18n.t("只删除播放列表，音乐文件会保留。")).setNegativeButton(I18n.t("取消"),null).setPositiveButton(I18n.t("删除"),(a,b)->{store.deletePlaylist(name);tab("播放列表");}).show());}
        showMenuSheet(dialog,sheet);
    }
    private ArrayList<Track> appTracks(List<Track> source){ArrayList<Track> out=new ArrayList<>();for(Track t:source)if(t.isAppMusic(this))out.add(t);return out;}
    private void folderDetail(){
        // Derive membership from current metadata instead of retaining the pre-edit group.
        detailTracks=new ArrayList<>();
        for(Track t:tracks){
            String group=detailIsFolder?t.folder:detailCategory.equals("歌手")?t.artist:t.album;
            if(group.equals(detailTitle)&&(detailIsFolder||t.isAppMusic(this)))detailTracks.add(t);
        }
        if(!detailIsFolder)detailTracks.sort(Track.NAME_ORDER);
        if(detailIsFolder&&detailTitle.equals("App 音乐"))detailTracks.sort(Track.NAME_ORDER);
        if(detailIsFolder&&detailTracks.stream().anyMatch(t->!t.isAppMusic(this))){body.addView(button(copying?I18n.t("正在复制…"):I18n.t("复制到 App 音乐文件夹"),this::chooseCopies));gap(body,12);}
        showTracks(detailTracks,I18n.t("这个文件夹还没有音乐。"));
    }
    private void chooseCopies(){
        if(copying){toast(I18n.t("正在复制，请稍候"));return;}
        ArrayList<Track> candidates=new ArrayList<>();for(Track t:detailTracks)if(!t.isAppMusic(this))candidates.add(t);
        String[] titles=new String[candidates.size()];boolean[] selected=new boolean[titles.length];Arrays.fill(selected,true);for(int i=0;i<titles.length;i++)titles[i]=candidates.get(i).title;
        new BottomSheetDialog.Builder(this).setTitle(I18n.t("复制音乐（已存在会跳过）")).setMultiChoiceItems(titles,selected,(d,i,on)->selected[i]=on).setNegativeButton(I18n.t("取消"),null).setPositiveButton(I18n.t("复制"),(d,w)->{
            ArrayList<Track> chosen=new ArrayList<>();for(int i=0;i<selected.length;i++)if(selected[i])chosen.add(candidates.get(i));if(chosen.isEmpty())return;
            copying=true;render();io.execute(()->{MusicCopier.Result result=MusicCopier.copy(getApplicationContext(),chosen);runOnUiThread(()->{copying=false;if(isFinishing()||isDestroyed())return;toast(I18n.t("已复制 ")+result.copied+I18n.t(" 首，跳过 ")+result.skipped+I18n.t(" 首")+(result.failed>0?I18n.t("，失败 ")+result.failed+I18n.t(" 首（请检查权限或存储空间）"):""));scan();render();});});
        }).show();
    }
    private void chooseTracks(String name){ArrayList<Track> candidates=appTracks(tracks);if(candidates.isEmpty()){toast(I18n.t("请先将音乐复制或导入 App 音乐文件夹"));return;}String[] titles=new String[candidates.size()];boolean[] checked=new boolean[candidates.size()];ArrayList<String> selected=store.playlist(name);for(int i=0;i<titles.length;i++){titles[i]=candidates.get(i).title;checked[i]=selected.contains(candidates.get(i).uri);}new BottomSheetDialog.Builder(this).setTitle(I18n.t("添加歌曲 · App 音乐")).setMultiChoiceItems(titles,checked,(d,i,on)->checked[i]=on).setNegativeButton(I18n.t("取消"),null).setPositiveButton(I18n.t("保存"),(d,w)->{ArrayList<String> uris=new ArrayList<>(selected);for(int i=0;i<checked.length;i++){String uri=candidates.get(i).uri;if(!checked[i])uris.remove(uri);else if(!uris.contains(uri))uris.add(uri);}store.playlist(name,uris);render();}).show();}
    private void addToPlaylist(Track t){if(!t.isAppMusic(this)){toast(I18n.t("请先在音乐库的文件夹中复制到 App 音乐文件夹"));return;}ArrayList<String> names=store.playlistNames();if(names.isEmpty()){editPlaylist(null);return;}new BottomSheetDialog.Builder(this).setTitle(I18n.t("添加到播放列表")).setItems(names.stream().map(I18n::playlist).toArray(String[]::new),(d,i)->{ArrayList<String> list=store.playlist(names.get(i));if(!list.contains(t.uri))list.add(t.uri);store.playlist(names.get(i),list);toast(I18n.t("已添加到“")+names.get(i)+"”");}).setNeutralButton(I18n.t("新建"),(d,w)->editPlaylist(null)).show();}
    private void playlistDetail(){
        ArrayList<Track> selected=appTracks(resolve(store.playlist(playlistName)));
        long duration=0;for(Track song:selected)duration+=song.duration;
        LinearLayout summary=row();summary.setPadding(dp(14),dp(14),dp(14),dp(14));balancedSurface(summary,16);
        View cover=playlistArtwork(playlistName);cover.setClipToOutline(true);summary.addView(cover,new LinearLayout.LayoutParams(dp(64),dp(64)));
        LinearLayout info=column();info.setPadding(dp(16),0,0,0);info.addView(title(selected.size()+I18n.t(" 首歌曲"),21));gap(info,4);info.addView(text(I18n.t("总时长")+"  "+Track.time(duration),12,MUTED));summary.addView(info,new LinearLayout.LayoutParams(0,-2,1));body.addView(summary);gap(body,12);
        LinearLayout actions=row();TextView playAll=button(I18n.t("▶ 播放全部"),()->{if(!selected.isEmpty())play(selected,0);});balancedSurface(playAll,12);playAll.setTextColor(ACCENT);playAll.setEnabled(!selected.isEmpty());playAll.setAlpha(selected.isEmpty()?.4f:1f);
        LinearLayout.LayoutParams playParams=new LinearLayout.LayoutParams(0,dp(DEFAULT_ROW_HEIGHT_DP),1);playParams.setMarginEnd(dp(8));actions.addView(playAll,playParams);
        TextView add=button(I18n.t("＋ 添加歌曲"),()->chooseTracks(playlistName));balancedSurface(add,12);actions.addView(add,new LinearLayout.LayoutParams(0,dp(DEFAULT_ROW_HEIGHT_DP),1));body.addView(actions);gap(body,14);
        if(selected.isEmpty()){TextView empty=text(I18n.t("这个播放列表还没有歌曲。"),14,MUTED);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(12),dp(30),dp(12),dp(30));body.addView(empty);return;}
        LinearLayout heading=row();heading.addView(title(I18n.t("歌曲"),15),new LinearLayout.LayoutParams(0,dp(36),1));heading.addView(text(I18n.t("长按歌曲拖动排序"),11,MUTED));body.addView(heading);
        list(body,selected);
    }
    private void player(){PlaybackService p=playerService();Track t=p==null?null:p.current();if(t==null){observed="";gap(body,24);body.addView(title(I18n.t("还没有正在播放的歌曲"),20));gap(body,12);body.addView(text(I18n.t("从音乐库选择歌曲，开始聆听。"),14,MUTED));gap(body,20);body.addView(button(I18n.t("♫ 前往音乐库"),()->tab("音乐库")));return;}observed=t.uri;
        int side=Math.min(getResources().getDisplayMetrics().widthPixels-dp(72),dp(296));cover=new CoverFrame();View picture=art(t);picture.setBackground(shape(PANEL,0,18));FrameLayout.LayoutParams pictureParams=new FrameLayout.LayoutParams(-1,-1);pictureParams.setMargins(dp(13),dp(13),dp(13),dp(13));cover.addView(picture,pictureParams);if(t.duration>0)cover.setProgress(p.position()/(float)t.duration);LinearLayout.LayoutParams artParams=new LinearLayout.LayoutParams(side,side);artParams.gravity=Gravity.CENTER_HORIZONTAL;artParams.setMargins(0,dp(2),0,dp(16));body.addView(cover,artParams);
        LinearLayout heading=row();LinearLayout info=column();TextView name=rawTitle(t.title,23);name.setMaxLines(2);info.addView(name);info.addView(rawText(t.artist,14,MUTED));heading.addView(info,new LinearLayout.LayoutParams(0,-2,1));heading.addView(icon(I18n.t("喜欢"),store.liked(t.uri)?"♥":"♡",()->{store.like(t.uri);render();}));heading.addView(icon(I18n.t("更多"),"⋮",()->trackMenu(t)));body.addView(heading);gap(body,12);
        wave=new PlaybackWaveView(this,ACCENT);wave.setPlaybackState(p.playing(),p.position());body.addView(wave,new LinearLayout.LayoutParams(-1,dp(40)));
        boolean audioAllowed=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
        waveStatus=text(audioAllowed?"":I18n.t("启用节奏波形"),12,MUTED);waveStatus.setMinHeight(dp(40));waveStatus.setGravity(Gravity.CENTER);waveStatus.setVisibility(audioAllowed?View.GONE:View.VISIBLE);
        waveStatus.setOnClickListener(v->{if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)new BottomSheetDialog.Builder(this).setTitle(I18n.t("启用节奏波形")).setMessage(I18n.t("Android 需要录音权限才能读取当前歌曲的播放波形。本功能只分析 App 正在播放的音乐，不使用麦克风，也不保存或上传音频。拒绝授权仍可正常播放音乐。")).setNegativeButton(I18n.t("暂不开启"),null).setPositiveButton(I18n.t("继续"),(d,w)->{if(store.flag("askedWavePermission",false)&&!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO))startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));else{store.flag("askedWavePermission",true,true);requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},12);}}).show();});body.addView(waveStatus);

        seek=new SeekBar(this);seek.setMax((int)t.duration);seek.setProgress(p.position());seek.setProgressTintList(ColorStateList.valueOf(ACCENT));seek.setThumbTintList(ColorStateList.valueOf(ACCENT));seek.setProgressBackgroundTintList(ColorStateList.valueOf(MUTED));seek.setContentDescription(I18n.t("播放进度"));seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int pos,boolean user){if(user){setText(elapsed,Track.time(pos));if(cover!=null&&s.getMax()>0)cover.setProgress(pos/(float)s.getMax());}}public void onStartTrackingTouch(SeekBar s){dragging=true;}public void onStopTrackingTouch(SeekBar s){p.seek(s.getProgress());dragging=false;}});body.addView(seek);LinearLayout times=row();elapsed=tabular(text(Track.time(p.position()),12,MUTED));times.addView(elapsed,new LinearLayout.LayoutParams(0,-2,1));times.addView(tabular(text(Track.time(t.duration),12,MUTED)));body.addView(times);gap(body,16);
        LinearLayout controls=row();controls.addView(lit(icon(I18n.t("播放模式"),p.mode().equals("随机播放")?"⤨":"⇄",this::chooseMode),p.mode().equals("随机播放")),new LinearLayout.LayoutParams(0,dp(54),1));controls.addView(lit(icon(I18n.t("上一首"),"|◀",()->p.next(-1)),false),new LinearLayout.LayoutParams(0,dp(54),1));playButton=button(p.playing()?"Ⅱ":"▶",p::toggle);playButton.setTextSize(27);playButton.setPadding(0,0,0,0);playButton.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x30FFFFFF),shape(ACCENT,0,26),null));playButton.setContentDescription(I18n.t("播放或暂停"));LinearLayout.LayoutParams playParams=new LinearLayout.LayoutParams(dp(72),dp(72));playParams.setMargins(dp(10),0,dp(10),0);controls.addView(playButton,playParams);controls.addView(lit(icon(I18n.t("下一首"),"▶|",()->p.next(1)),false),new LinearLayout.LayoutParams(0,dp(54),1));controls.addView(lit(icon("单曲循环",p.mode().equals("单曲循环")?"↻¹":"↻",()->{p.mode(p.mode().equals("单曲循环")?"列表循环":"单曲循环");render();}),p.mode().equals("单曲循环")),new LinearLayout.LayoutParams(0,dp(54),1));body.addView(controls);gap(body,16);
        LinearLayout more=row();more.addView(icon(I18n.t("播放队列"),"≡",this::queue),new LinearLayout.LayoutParams(0,dp(48),1));more.addView(icon("均衡器","☷",()->go("均衡器")),new LinearLayout.LayoutParams(0,dp(48),1));more.addView(icon(I18n.t("歌词"),I18n.t("词"),()->{lyricsVisible=!lyricsVisible;render();}),new LinearLayout.LayoutParams(0,dp(48),1));more.addView(icon(I18n.t("音频输出"),"▣",this::output),new LinearLayout.LayoutParams(0,dp(48),1));body.addView(more);
        if(store.flag("lyrics",true)||lyricsVisible){loadLyrics(t);LinearLayout lyricHeader=row();lyricHeader.addView(title(I18n.t("歌词"),17),new LinearLayout.LayoutParams(0,dp(44),1));lyricHeader.addView(icon(I18n.t("导入 LRC / TXT 歌词"),"＋",()->importLyrics(t)));body.addView(lyricHeader);
            if(lyrics.isEmpty()&&plainLyrics.trim().isEmpty())body.addView(button(I18n.t("暂无歌词 · 点击导入 LRC 或 TXT"),()->importLyrics(t)));
            else{lyricsView=new LyricsView(this,lyrics,plainLyrics,ACCENT,MUTED);body.addView(lyricsView,new LinearLayout.LayoutParams(-1,dp(260)));lyricsView.position(p.position(),p.playing());}
        }}

    private LinearLayout actionSheet(Dialog dialog,String title,String subtitle){
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout sheet=column();sheet.setPadding(dp(12),dp(16),dp(12),dp(12));balancedSurface(sheet,24);
        LinearLayout header=row();header.setPadding(dp(8),0,0,dp(12));LinearLayout info=column();info.addView(text(title,20,WHITE));if(!subtitle.isEmpty()){gap(info,4);info.addView(text(subtitle,12,MUTED));}header.addView(info,new LinearLayout.LayoutParams(0,-2,1));header.addView(icon(I18n.t("关闭"),"×",dialog::dismiss));sheet.addView(header);return sheet;
    }
    private void queue(){
        PlaybackService p=playerService();ArrayList<Track> songs=p==null?new ArrayList<>():new ArrayList<>(p.queue);
        Dialog dialog=new Dialog(this);LinearLayout sheet=actionSheet(dialog,I18n.t("播放队列"),songs.size()+I18n.t(" 首歌曲"));
        if(songs.isEmpty()){TextView empty=text(I18n.t("播放队列为空"),14,MUTED);empty.setPadding(dp(12),dp(24),dp(12),dp(24));sheet.addView(empty);showMenuSheet(dialog,sheet);return;}
        ArrayList<LinearLayout> cells=new ArrayList<>();ArrayList<TextView> names=new ArrayList<>(),markers=new ArrayList<>();
        for(int i=0;i<songs.size();i++){
            Track song=songs.get(i);final int index=i;LinearLayout cell=row();cell.setPadding(dp(8),dp(8),dp(8),dp(8));
            TextView marker=rawText(String.valueOf(i+1),11,MUTED);marker.setGravity(Gravity.CENTER);cell.addView(marker,new LinearLayout.LayoutParams(dp(24),dp(40)));markers.add(marker);
            cell.addView(art(song),new LinearLayout.LayoutParams(dp(40),dp(40)));LinearLayout info=column();info.setPadding(dp(12),0,dp(8),0);TextView name=rawTitle(song.title,14);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);info.addView(name);names.add(name);TextView artist=rawText(song.artist,12,MUTED);artist.setSingleLine();artist.setEllipsize(TextUtils.TruncateAt.END);info.addView(artist);cell.addView(info,new LinearLayout.LayoutParams(0,-2,1));cell.addView(rawText(Track.time(song.duration),11,MUTED));
            cell.setFocusable(true);cell.setOnClickListener(v->{dialog.dismiss();play(songs,index);});sheet.addView(cell,new LinearLayout.LayoutParams(-1,-2));cells.add(cell);
        }
        Runnable refresh=new Runnable(){int shownIndex=-2;public void run(){if(!dialog.isShowing())return;int active=p.index>=0&&p.index<songs.size()&&p.current()!=null&&p.current().uri.equals(songs.get(p.index).uri)?p.index:-1;if(active!=shownIndex){shownIndex=active;for(int i=0;i<cells.size();i++){boolean current=active==i;cells.get(i).setSelected(current);names.get(i).setTextColor(current?ACCENT:WHITE);markers.get(i).setText(current?"▶":String.valueOf(i+1));markers.get(i).setTextColor(current?ACCENT:MUTED);GradientDrawable fill=new GradientDrawable();fill.setColor(current?CardStyle.mix(BG,ACCENT,.12f):Color.TRANSPARENT);fill.setCornerRadius(dp(12));cells.get(i).setBackground(fill);}}handler.postDelayed(this,500);}};
        dialog.setOnDismissListener(d->handler.removeCallbacks(refresh));showMenuSheet(dialog,sheet);refresh.run();
        ScrollView viewport=(ScrollView)sheet.getParent();
        String queueKey="queue:"+new JSONArray(songs.stream().map(t->t.uri).collect(java.util.stream.Collectors.toList())).toString();
        viewport.post(()->{int initial=p.index>=0&&p.index<cells.size()?Math.max(0,cells.get(p.index).getTop()-viewport.getHeight()/3):0;restoreDialogScroll(viewport,queueKey,initial);viewport.requestLayout();});
    }
    private void chooseMode(){String[] modes={"顺序播放","列表循环","单曲循环","随机播放"};new BottomSheetDialog.Builder(this).setTitle(I18n.t("播放模式")).setSingleChoiceItems(I18n.labels(modes),Arrays.asList(modes).indexOf(store.value("mode",modes[0])),(d,i)->{if(playerService()!=null)playerService().mode(modes[i]);else store.put("mode",modes[i]);d.dismiss();render();}).show();}
    private void searchPage(){EditText input=new EditText(this);input.setTextColor(WHITE);input.setHintTextColor(MUTED);input.setTextSize(14);input.setHint(I18n.t("搜索歌曲、歌手或专辑"));input.setSingleLine();input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);input.setPadding(dp(14),dp(10),dp(14),dp(10));surface(input,20);body.addView(input);gap(body,22);LinearLayout result=column();body.addView(result);
        Runnable refresh=()->{ArrayList<Track> searchable=appTracks(tracks);result.removeAllViews();if(query.isEmpty()){
            result.addView(title(I18n.t("热门搜索"),17));gap(result,12);LinkedHashSet<String> suggested=new LinkedHashSet<>();for(Track t:appTracks(resolve(store.list("recent")))){suggested.add(t.artist);if(suggested.size()>=9)break;}for(Track t:searchable){if(suggested.size()>=9)break;suggested.add(t.title);}
            if(suggested.isEmpty())result.addView(text(I18n.t("导入音乐后，显示你的本地音乐推荐"),13,MUTED));LinearLayout chips=null;int n=0;for(String s:suggested){if(n++%3==0){chips=row();result.addView(chips);gap(result,8);}TextView chip=rawText(s,13,CardStyle.mix(WHITE,MUTED,.35f));chip.setGravity(Gravity.CENTER);chip.setPadding(dp(8),0,dp(8),0);
                GradientDrawable fill=new GradientDrawable();fill.setColor(CardStyle.mix(BG,PANEL,.55f));fill.setCornerRadius(dp(10));
                chip.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf((ACCENT&0x00FFFFFF)|0x22000000),fill,null));
                chip.setOnClickListener(v->{input.setText(s);rememberSearch();});chip.setSingleLine();chip.setEllipsize(TextUtils.TruncateAt.END);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(40),1);lp.setMargins(0,0,dp(6),0);chips.addView(chip,lp);}gap(result,20);
            LinearLayout history=row();history.addView(title(I18n.t("搜索历史"),17),new LinearLayout.LayoutParams(0,dp(46),1));history.addView(icon(I18n.t("清空搜索历史"),"⌫",()->{store.list("searchHistory",new ArrayList<>());render();}));result.addView(history);for(String term:store.list("searchHistory")){LinearLayout r=row();TextView label=text("◷   "+term,15,WHITE);label.setOnClickListener(v->input.setText(term));r.addView(label,new LinearLayout.LayoutParams(0,dp(52),1));r.addView(icon(I18n.t("删除搜索 ")+term,"×",()->{ArrayList<String> h=store.list("searchHistory");h.remove(term);store.list("searchHistory",h);render();}));result.addView(r);}
        }else{ArrayList<Track> found=new ArrayList<>();String searchKey=SearchText.normalize(query);for(Track t:searchable)if(SearchText.normalize(t.title+" "+t.artist+" "+t.album).contains(searchKey))found.add(t);result.addView(text(found.size()+I18n.t(" 首歌曲"),13,MUTED));if(found.isEmpty())result.addView(text(I18n.t("没有找到，试试其他关键词。"),14,MUTED));list(result,found);}};
        input.setText(query);input.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){rememberListScroll();query=s.toString();refresh.run();if(pageScroll!=null)restoreListScroll(pageScroll);}public void afterTextChanged(Editable e){}});input.setOnEditorActionListener((v,action,event)->{rememberSearch();return false;});refresh.run();}
    private void rememberSearch(){if(page.equals("搜索")&&!query.trim().isEmpty())store.remember("searchHistory",query.trim(),20);}
    private void uploadPage(){TextView cloud=text("♧\n⇧",54,ACCENT);cloud.setGravity(Gravity.CENTER);body.addView(cloud,new LinearLayout.LayoutParams(-1,dp(150)));TextView intro=title(I18n.t("通过浏览器上传音乐到手机"),18);intro.setGravity(Gravity.CENTER);body.addView(intro);gap(body,24);LinearLayout card=column();card.setPadding(dp(18),dp(18),dp(18),dp(18));surface(card,16);card.addView(text(I18n.t("❶  在电脑浏览器中打开以下地址"),14,WHITE));gap(card,14);
        if(upload==null)card.addView(button(I18n.t("开启网页上传"),this::startUpload));else{String address=upload.url();card.addView(text(upload.nameStatus(),12,MUTED));gap(card,8);TextView url=text(address,14,WHITE);url.setTextIsSelectable(true);url.setPadding(dp(10),dp(12),dp(10),dp(12));url.setBackground(shape(BG,ACCENT,12));card.addView(url);gap(card,12);card.addView(button(I18n.t("复制地址"),()->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(I18n.t("音乐上传"),address));toast(I18n.t("已复制上传地址"));}));gap(card,8);card.addView(text(I18n.t("备用 IP 地址"),12,MUTED));TextView backupAddress=text(upload.ipUrl(),14,WHITE);backupAddress.setPadding(dp(10),dp(10),dp(10),dp(10));backupAddress.setBackground(shape(BG,SECOND,12));card.addView(backupAddress);}body.addView(card);gap(body,20);body.addView(text(I18n.t("❷  选择音乐文件并上传"),15,WHITE));gap(body,22);body.addView(text(I18n.t("❸  上传完成后即可在本机播放"),15,WHITE));gap(body,25);body.addView(text(I18n.t("手机与电脑连接同一 Wi-Fi，保持 App 在前台。\n保存位置：App 音乐文件夹。\n仅在可信网络使用，连接码每次开启随机生成。"),12,MUTED));if(upload!=null){gap(body,20);TextView stop=button(I18n.t("停止接收"),()->{stopUpload();render();});surface(stop,14);body.addView(stop);}}
    private void startUpload(){if(upload!=null)return;if(UploadServer.address()==null){toast(I18n.t("请先连接 Wi-Fi"));return;}try{upload=new UploadServer(this,()->runOnUiThread(()->{toast(I18n.t("音乐已保存到 App 音乐文件夹"));scan();}),()->runOnUiThread(()->{if(upload!=null&&activityVisible&&(page.equals("上传音乐（Web）")||page.equals("设置")))render();}),()->runOnUiThread(()->{refreshTrackEdits();toast(I18n.t("网页已更新歌曲信息"));}));render();}catch(IOException e){toast(I18n.t("无法开启接收，请检查端口或稍后重试"));}}
    private void stopUpload(){if(upload!=null){upload.close();upload=null;}updateScreenAwake();}
    private void setting(String label,String description,Runnable action){LinearLayout cell=row();cell.setMinimumHeight(dp(DEFAULT_ROW_HEIGHT_DP));cell.setPadding(dp(14),dp(5),dp(12),dp(5));balancedSurface(cell,12);LinearLayout info=column();TextView name=text(label,15,WHITE);name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.END);info.addView(name);if(!description.isEmpty()){TextView detail=text(description,12,MUTED);detail.setSingleLine();detail.setEllipsize(TextUtils.TruncateAt.END);info.addView(detail);}cell.addView(info,new LinearLayout.LayoutParams(0,-2,1));cell.addView(text("›",22,MUTED));cell.setOnClickListener(v->action.run());body.addView(cell);gap(body,8);}
    private void toggle(String name,String key,boolean fallback,Runnable changed){LinearLayout row=row();row.setMinimumHeight(dp(DEFAULT_ROW_HEIGHT_DP));row.setPadding(dp(14),dp(6),dp(12),dp(6));balancedSurface(row,12);row.addView(text(name,15,WHITE),new LinearLayout.LayoutParams(0,-2,1));Switch control=new Switch(this);control.setContentDescription(I18n.t(name));control.setChecked(store.flag(key,fallback));control.setTrackTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{CardStyle.mix(BG,ACCENT,.5f),CardStyle.mix(BG,PANEL,.8f)}));control.setThumbTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{ACCENT,MUTED}));control.setOnCheckedChangeListener((v,on)->{store.flag(key,on,true);if(changed!=null)changed.run();});row.addView(control);body.addView(row);gap(body,8);}
    private void playbackSettings(){setting(I18n.t("播放模式"),store.value("mode","顺序播放"),this::chooseMode);toggle(I18n.t("淡入淡出"),"fade",false,null);setting(I18n.t("淡入淡出时长"),store.value("fadeSeconds","3")+I18n.t(" 秒"),()->new BottomSheetDialog.Builder(this).setTitle(I18n.t("淡入淡出时长")).setItems(new String[]{I18n.t("1 秒"),I18n.t("3 秒"),I18n.t("5 秒")},(d,i)->{store.put("fadeSeconds",new String[]{"1","3","5"}[i]);render();}).show());toggle(I18n.t("后台播放"),"background",true,null);toggle(I18n.t("锁屏控制"),"lockscreen",true,()->{if(playerService()!=null)playerService().applySettings();});toggle(I18n.t("音效增强"),"enhance",false,()->{if(playerService()!=null){playerService().applySettings();if(!playerService().hasEnhancer())toast(I18n.t("请先播放歌曲；部分设备不支持音效增强"));}});toggle(I18n.t("歌词显示"),"lyrics",true,null);gap(body,12);setting("均衡器",store.value("eqPreset","默认"),()->go("均衡器"));setting(I18n.t("定时停止"),sleepLabel(),this::sleepTimer);}
    private void equalizer(){PlaybackService p=playerService();toggle("均衡器","eq",false,()->{if(p!=null)p.applySettings();});gap(body,12);String[] names={"默认","流行","摇滚","古典","爵士","人声"},symbols={"▥","♪","ϟ","♜","♩","♬"};for(int row=0;row<2;row++){LinearLayout grid=row();for(int col=0;col<3;col++){int at=row*3+col;String name=names[at];TextView preset=button(symbols[at]+"\n"+I18n.t(name),()->{store.put("eqPreset",name);if(p!=null)p.applySettings();render();});preset.setTextSize(18);surface(preset,16);if(name.equals(store.value("eqPreset","默认"))){preset.setBackground(shape(ACCENT,0,16));preset.setTextColor(onAccent());}LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(86),1);lp.setMargins(0,0,dp(8),0);grid.addView(preset,lp);}body.addView(grid);gap(body,10);}gap(body,18);
        if(p==null||p.bands()==0){body.addView(text(I18n.t("播放歌曲后可调节设备支持的频段。\n预设已保存；若设备不提供均衡器，将显示此提示。"),14,MUTED));body.addView(button(I18n.t("选择歌曲"),()->go("音乐库")));return;}
        body.addView(text(I18n.t("当前设备 · ")+p.bands()+I18n.t(" 段均衡器"),13,MUTED));gap(body,16);LinearLayout bands=row();surface(bands,18);bands.setPadding(dp(12),dp(16),dp(12),dp(16));for(int i=0;i<p.bands();i++){final int band=i;LinearLayout lane=column();lane.setGravity(Gravity.CENTER);TextView level=text(String.format(Locale.ROOT,"%+.1f",p.bandLevel(i)/100f),11,WHITE);lane.addView(level);VerticalSlider slider=new VerticalSlider(p.minLevel(),p.maxLevel(),p.bandLevel(i),v->{p.bandLevel(band,v);level.setText(String.format(Locale.ROOT,"%+.1f",v/100f));});slider.setContentDescription(I18n.t("均衡器 ")+p.frequency(i)+" Hz");lane.addView(slider,new LinearLayout.LayoutParams(-1,dp(190)));int hz=p.frequency(i);lane.addView(text(hz>=1000?String.format(Locale.ROOT,"%.1fk",hz/1000f):String.valueOf(hz),11,WHITE));bands.addView(lane,new LinearLayout.LayoutParams(0,-2,1));}body.addView(bands);gap(body,12);body.addView(text(I18n.t("增益单位 dB · 频段数量由设备音频引擎决定"),12,MUTED));}
    private String sleepLabel(){PlaybackService p=playerService();return p==null||p.sleepAt==0?I18n.t("未开启"):I18n.t("剩余 ")+Math.max(1,(p.sleepAt-SystemClock.elapsedRealtime()+59999)/60000)+I18n.t(" 分钟");}
    private void sleepTimer(){new BottomSheetDialog.Builder(this).setTitle(I18n.t("定时停止")).setItems(new String[]{I18n.t("15 分钟"),I18n.t("30 分钟"),I18n.t("45 分钟"),I18n.t("60 分钟"),I18n.t("自定义分钟"),I18n.t("关闭定时")},(d,i)->{if(playerService()==null)return;if(i==4){EditText input=new EditText(this);input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);input.setHint(I18n.t("1–180 分钟"));BottomSheetDialog dialog=new BottomSheetDialog.Builder(this).setTitle(I18n.t("自定义定时")).setView(input).setPositiveButton(I18n.t("开始"),null).setNegativeButton(I18n.t("取消"),null).create();dialog.setOnShowListener(x->dialog.getButton(-1).setOnClickListener(v->{try{int minutes=Integer.parseInt(input.getText().toString());if(minutes<1||minutes>180)throw new NumberFormatException();playerService().sleep(minutes);dialog.dismiss();render();}catch(NumberFormatException e){input.setError(I18n.t("请输入 1–180"));}}));dialog.show();}else{playerService().sleep(new int[]{15,30,45,60,0,0}[i]);render();}}).show();}
    private String outputType(AudioDeviceInfo device){
        switch(device.getType()){
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:return I18n.t("扬声器");
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:return I18n.t("有线耳机");
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:return I18n.t("蓝牙音频");
            case AudioDeviceInfo.TYPE_USB_DEVICE:case AudioDeviceInfo.TYPE_USB_HEADSET:case AudioDeviceInfo.TYPE_USB_ACCESSORY:return "USB";
            case AudioDeviceInfo.TYPE_HDMI:case AudioDeviceInfo.TYPE_HDMI_ARC:return "HDMI";
            default:return I18n.t("音频设备");
        }
    }
    private void output(){
        PlaybackService p=playerService();if(p==null||p.current()==null){toast(I18n.t("请先选择一首歌曲"));return;}
        AudioDeviceInfo routed=p.routedOutput(),preferred=p.preferredOutput();Dialog dialog=new Dialog(this);
        LinearLayout sheet=actionSheet(dialog,I18n.t("音频输出"),routed==null?"":I18n.t("当前输出")+"  "+routed.getProductName()+" · "+outputType(routed));
        ArrayList<AudioDeviceInfo> devices=new ArrayList<>();devices.add(null);for(AudioDeviceInfo device:p.outputs())if(device.getType()!=AudioDeviceInfo.TYPE_BUILTIN_EARPIECE&&device.getType()!=AudioDeviceInfo.TYPE_TELEPHONY)devices.add(device);
        for(AudioDeviceInfo device:devices){
            boolean selected=device==null?preferred==null:preferred!=null&&preferred.getId()==device.getId();
            String name=device==null?I18n.t("系统默认"):device.getProductName().toString();String description=device==null?I18n.t("跟随系统选择输出设备"):outputType(device);
            LinearLayout cell=row();cell.setMinimumHeight(dp(64));cell.setPadding(dp(12),dp(8),dp(12),dp(8));TextView symbol=rawText(device==null?"▣":"♫",23,selected?ACCENT:MUTED);symbol.setGravity(Gravity.CENTER);cell.addView(symbol,new LinearLayout.LayoutParams(dp(32),dp(36)));
            LinearLayout info=column();info.setPadding(dp(12),0,dp(8),0);TextView title=rawText(name,15,selected?ACCENT:WHITE);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);info.addView(title);info.addView(text(description,12,MUTED));cell.addView(info,new LinearLayout.LayoutParams(0,-2,1));cell.addView(rawText(selected?"✓":"○",20,selected?ACCENT:MUTED));cell.setSelected(selected);cell.setFocusable(true);
            if(selected)balancedSurface(cell,12);cell.setOnClickListener(v->{if(p.output(device)){store.put("output",device==null?"系统默认":name+" · "+description);dialog.dismiss();render();toast(I18n.t("已请求切换输出，实际路由由系统决定"));}else toast(I18n.t("当前设备暂不支持切换此输出"));});sheet.addView(cell,new LinearLayout.LayoutParams(-1,-2));gap(sheet,4);
        }
        menuDivider(sheet);TextView note=text(I18n.t("实际输出由系统决定"),12,MUTED);note.setPadding(dp(12),dp(4),dp(12),dp(8));sheet.addView(note);showMenuSheet(dialog,sheet);
    }
    private void settings(){setting("主题",store.value("theme",THEMES[DEFAULT_THEME_INDEX]),()->go("主题"));setting(I18n.t("语言"),new String[]{"English","Français","简体中文"}[Arrays.asList("en","fr","zh").indexOf(I18n.language())],this::chooseLanguage);setting(I18n.t("上传与备份（Web）"),upload==null?I18n.t("上传音乐、备份到电脑或恢复"):upload.url(),()->{go("上传音乐（Web）");startUpload();});setting(I18n.t("音频输出"),store.value("output","系统默认"),this::output);setting(I18n.t("播放波形图"),I18n.t(PlaybackWaveView.STYLE_LABELS[PlaybackWaveView.styleIndex(store.value("waveStyle","bars"))]),this::chooseWaveStyle);setting(I18n.t("定时停止"),sleepLabel(),this::sleepTimer);setting("播放设置",I18n.t("播放模式、音效与歌词"),()->go("播放设置"));setting(I18n.t("关于"),"XYU Music v0.1",()->new BottomSheetDialog.Builder(this).setTitle("XYU Music 0.1").setMessage(I18n.t("你的专属音乐播放器\nAndroid 16 / API 36\n\nApp 音乐文件夹：\n")+Track.directory(this)+I18n.t("\n\n卸载应用会删除专用文件夹，请先导出备份。网页上传无需云端。\n\n歌词可导入 LRC/TXT，专辑封面支持自选图片或音频内嵌图片。")).setPositiveButton(I18n.t("知道了"),null).show());}
    private void chooseWaveStyle(){
        new BottomSheetDialog.Builder(this).setTitle(I18n.t("播放波形图"))
            .setSingleChoiceItems(I18n.labels(PlaybackWaveView.STYLE_LABELS),PlaybackWaveView.styleIndex(store.value("waveStyle","bars")),(dialog,index)->{
                store.put("waveStyle",PlaybackWaveView.STYLE_IDS[index]);dialog.dismiss();render();
            }).setNegativeButton(I18n.t("取消"),null).show();
    }
    private void chooseLanguage(){String[] codes={"en","fr","zh"};new BottomSheetDialog.Builder(this).setTitle(I18n.t("语言")).setSingleChoiceItems(new String[]{"English","Français","简体中文"},Arrays.asList(codes).indexOf(I18n.language()),(dialog,index)->{I18n.language(codes[index]);dialog.dismiss();if(playerService()!=null)playerService().refreshLanguage();render();scan();}).setNegativeButton(I18n.t("取消"),null).show();}
    private void themes(){for(int r=0;r<(THEMES.length+2)/3;r++){LinearLayout grid=row();grid.setGravity(Gravity.TOP);for(int col=0;col<3;col++){int i=r*3+col;if(i>=THEMES.length){Space empty=new Space(this);LinearLayout.LayoutParams space=new LinearLayout.LayoutParams(0,0,1);space.setMargins(dp(4),0,dp(4),0);grid.addView(empty,space);continue;}int[] c=PALETTES[i];boolean chosen=store.value("theme",THEMES[DEFAULT_THEME_INDEX]).equals(THEMES[i]);LinearLayout item=column();item.setGravity(Gravity.CENTER);FrameLayout tile=new FrameLayout(this);GradientDrawable fill=new GradientDrawable();fill.setColor(c[0]);fill.setCornerRadius(dp(16));fill.setStroke(dp(2),chosen?WHITE:CardStyle.mix(c[0],c[1],.3f));tile.setBackground(fill);tile.setPadding(dp(12),dp(14),dp(12),dp(14));tile.addView(new ThemePreview(c),new FrameLayout.LayoutParams(-1,dp(58)));item.addView(tile,new LinearLayout.LayoutParams(-1,-2));TextView label=text(I18n.t(THEMES[i])+(chosen?" ✓":""),13,chosen?ACCENT:WHITE);label.setGravity(Gravity.CENTER);item.addView(label,new LinearLayout.LayoutParams(-1,dp(40)));item.setOnClickListener(v->{store.put("theme",THEMES[i]);render();});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(4),dp(6),dp(4),dp(6));grid.addView(item,lp);}body.addView(grid);}}
    private void loadLyrics(Track t){if(lyricsTrack.equals(t.uri))return;lyricsTrack=t.uri;plainLyrics=store.value("lyrics:"+t.uri,"");lyrics=LrcLyrics.parse(plainLyrics);}
    private String importingLyrics="";
    private void importLyrics(Track t){importingLyrics=t.uri;new BottomSheetDialog.Builder(this).setTitle(I18n.t("歌词")).setItems(new String[]{I18n.t("导入 LRC / TXT 歌词"),I18n.t("清除这首歌的歌词")},(d,i)->{if(i==0){Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(intent,21);}else{store.put("lyrics:"+t.uri,"");lyricsTrack="";render();}}).show();}
    private void webBackup(){go("上传音乐（Web）");startUpload();toast(I18n.t("备份与恢复已移至网页。请在电脑打开下方地址，选择“备份与恢复”。"));}
    private byte[] readLimited(InputStream input,int maximum)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int size=0;for(int n;(n=input.read(buffer))!=-1;){size+=n;if(size>maximum)throw new IOException(I18n.t("文件过大"));out.write(buffer,0,n);}return out.toByteArray();}
    private void importMusic(){Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);startActivityForResult(intent,20);}
    @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);if(result!=RESULT_OK||data==null)return;
        if(r==41){java.util.function.Consumer<String> callback=playlistImageResult;Uri image=data.getData();if(callback==null||image==null)return;io.execute(()->{try{Bitmap original=TrackEdits.decodeImage(this,image);Bitmap small=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);int side=Math.min(original.getWidth(),original.getHeight()),left=(original.getWidth()-side)/2,top=(original.getHeight()-side)/2;new Canvas(small).drawBitmap(original,new android.graphics.Rect(left,top,left+side,top+side),new android.graphics.Rect(0,0,256,256),new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG));ByteArrayOutputStream bytes=new ByteArrayOutputStream();small.compress(Bitmap.CompressFormat.PNG,100,bytes);if(small!=original)small.recycle();original.recycle();String value="image:"+android.util.Base64.encodeToString(bytes.toByteArray(),android.util.Base64.NO_WRAP);runOnUiThread(()->{if(playlistImageResult==callback)callback.accept(value);});}catch(Exception e){runOnUiThread(()->toast(I18n.t("请选择有效图片")));}});return;}

        if(r==40){refreshTrackEdits();toast(I18n.t("歌曲信息已保存"));return;}
        if(r==21){Uri uri=data.getData();String track=importingLyrics;if(uri==null||track.isEmpty())return;io.execute(()->{try(InputStream input=getContentResolver().openInputStream(uri)){String content=new String(readLimited(input,1024*1024),StandardCharsets.UTF_8);store.put("lyrics:"+track,content);runOnUiThread(()->{lyricsTrack="";render();toast(I18n.t("歌词已导入"));});}catch(Exception e){runOnUiThread(()->toast(I18n.t("无法读取歌词，请选择 UTF-8 LRC/TXT，最大 1 MB")));}});return;}
        if(r!=20)return;ArrayList<Uri> uris=new ArrayList<>();if(data.getClipData()!=null){for(int i=0;i<data.getClipData().getItemCount();i++)uris.add(data.getClipData().getItemAt(i).getUri());}else if(data.getData()!=null)uris.add(data.getData());toast(I18n.t("正在导入音乐…"));io.execute(()->{int count=0;for(Uri uri:uris){File temp=null;try{String name="music";try(android.database.Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}name=name.replaceAll("[\\\\/]","_");if(name.length()>150)name=name.substring(name.length()-150);temp=new File(Track.directory(this),UUID.randomUUID()+".part");try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(temp)){if(in==null)throw new IOException();byte[] buf=new byte[65536];long total=0;for(int n;(n=in.read(buf))!=-1;){total+=n;if(total>300L*1024*1024)throw new IOException();out.write(buf,0,n);}}Track.fromFile(temp);if(!temp.renameTo(new File(Track.directory(this),UUID.randomUUID()+"_"+name)))throw new IOException();count++;}catch(Exception ignored){}finally{if(temp!=null)temp.delete();}}int success=count;runOnUiThread(()->{toast(I18n.t("已导入 ")+success+I18n.t(" 首")+(success<uris.size()?I18n.t("；部分文件无效或超过 300 MB"):I18n.t("，保存在 App 音乐文件夹")));scan();});});}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    @Override protected void onStop(){rememberListScroll();stopPlaylistDrag();stopHomeHero();activityVisible=false;if(wave!=null)wave.setPlaybackState(false,playerService()==null?0:playerService().position());super.onStop();stopUpload();if(!isFinishing()&&store!=null&&!store.flag("background",true)&&playerService()!=null)playerService().pause();}
    @Override protected void onResume(){super.onResume();if(PlaybackService.instance==null)startService(new Intent(this,PlaybackService.class));activityVisible=true;if(root!=null)render();}
    @Override protected void onDestroy(){stopPlaylistDrag();stopHomeHero();handler.removeCallbacks(pulse);stopUpload();io.shutdown();super.onDestroy();}
    // Modern devices use OnBackInvokedCallback; this override only supports Android 8–12.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed(){back();}
    private View art(Track t){return art(Collections.singletonList(t));}
    private View art(List<Track> candidates){
        FrameLayout frame=new FrameLayout(this);frame.setBackground(shape(PANEL,0,8));frame.setClipToOutline(true);
        frame.addView(new Art(candidates.get(0).title.hashCode(),false),new FrameLayout.LayoutParams(-1,-1));
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);frame.addView(image,new FrameLayout.LayoutParams(-1,-1));
        loadArtwork(image,new ArrayList<>(candidates),0);return frame;
    }
    private void loadArtwork(ImageView image,List<Track> candidates,int start){
        loadArtwork(new ImageView[]{image},candidates,start,0);
    }
    private void loadArtwork(ImageView[] images,List<Track> candidates,int start,int slot){
        // Skip songs without artwork; only a real cover consumes a collage slot.
        for(int i=start;i<candidates.size()&&slot<images.length;i++){
            Track t=candidates.get(i);String artKey=t.uri+"|"+TrackEdits.coverName(this,t.uri);
            Bitmap cached=artCache.get(artKey);
            if(cached!=null){images[slot++].setImageBitmap(cached);continue;}
            if(noArt.contains(artKey))continue;
            if(io.isShutdown())return;
            final int next=i+1,target=slot;
            io.execute(()->{Bitmap bitmap=t.artwork(this);runOnUiThread(()->{
                if(bitmap==null){noArt.add(artKey);loadArtwork(images,candidates,next,target);}
                else{artCache.put(artKey,bitmap);images[target].setImageBitmap(bitmap);loadArtwork(images,candidates,next,target+1);}
            });});
            return;
        }
    }

    /** Cover for songs without artwork: a spectrum whose shape is fixed by the song. */
    private class Art extends View {
        private final Paint p=new Paint(3);private final boolean bare;private final float[] levels;
        Art(int seed,boolean bare){super(MainActivity.this);this.bare=bare;levels=new float[bare?23:9];Random random=new Random(seed);
            for(int i=0;i<levels.length;i++){float edge=Math.abs(i-(levels.length-1)/2f)/((levels.length-1)/2f);levels[i]=(.22f+.78f*random.nextFloat())*(1-.6f*edge);}
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();p.setShader(null);p.setStyle(Paint.Style.FILL);
            if(!bare){p.setColor(CardStyle.mix(PANEL,Color.BLACK,lightTheme(MainActivity.this)?.06f:.28f));c.drawRect(0,0,w,h,p);}
            float slot=w*(bare?1f:.72f)/levels.length,bar=slot*.5f,left=(w-slot*levels.length)/2+(slot-bar)/2;
            for(int i=0;i<levels.length;i++){float half=h*(bare?.48f:.3f)*levels[i],x=left+i*slot;p.setColor(i%2==0?ACCENT:CardStyle.mix(ACCENT,SECOND,.6f));c.drawRoundRect(x,h/2-half,x+bar,h/2+half,bar/2,bar/2,p);}
        }
    }
    /** Thin corner marks that frame the featured song. */
    private class Corners extends View {
        private final Paint p=new Paint(1);
        Corners(){super(MainActivity.this);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){
            float in=dp(9),len=dp(12),w=getWidth(),h=getHeight();p.setColor(ACCENT);p.setStrokeWidth(dp(1.5f));p.setStrokeCap(Paint.Cap.SQUARE);
            for(int i=0;i<4;i++){float x=i%2==0?in:w-in,y=i<2?in:h-in,dx=i%2==0?len:-len,dy=i<2?len:-len;c.drawLine(x,y,x+dx,y,p);c.drawLine(x,y,x,y+dy,p);}
        }
    }
    /** The player's cover; playback progress runs once around its edge. */
    private class CoverFrame extends FrameLayout {
        private final Paint p=new Paint(1);private final Path track=new Path(),done=new Path();private final PathMeasure measure=new PathMeasure();private final float[] head=new float[2];private float progress;
        CoverFrame(){super(MainActivity.this);setWillNotDraw(false);}
        void setProgress(float value){value=Math.max(0,Math.min(1,value));if(Math.abs(value-progress)>.0008f){progress=value;invalidate();}}
        @Override protected void onSizeChanged(int width,int height,int oldWidth,int oldHeight){
            float in=dp(4),r=dp(27),d=r*2,w=width,h=height;track.rewind();track.moveTo(w/2,in);track.lineTo(w-in-r,in);track.arcTo(w-in-d,in,w-in,in+d,-90,90,false);track.lineTo(w-in,h-in-r);track.arcTo(w-in-d,h-in-d,w-in,h-in,0,90,false);track.lineTo(in+r,h-in);track.arcTo(in,h-in-d,in+d,h-in,90,90,false);track.lineTo(in,in+r);track.arcTo(in,in,in+d,in+d,180,90,false);track.close();measure.setPath(track,false);
        }
        @Override protected void onDraw(Canvas c){
            p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(dp(1.5f));p.setColor(CardStyle.mix(BG,MUTED,.32f));c.drawPath(track,p);
            float length=measure.getLength()*progress;done.rewind();measure.getSegment(0,length,done,true);p.setStrokeWidth(dp(3));p.setColor(ACCENT);c.drawPath(done,p);
            measure.getPosTan(length,head,null);p.setStyle(Paint.Style.FILL);c.drawCircle(head[0],head[1],dp(4.5f),p);
        }
    }
    private class ThemePreview extends View {
        private final Paint p=new Paint(1);private final int[] colors;private final float[] levels={.35f,.6f,.45f,.85f,1f,.7f,.9f,.5f,.65f,.3f,.4f};
        ThemePreview(int[] colors){super(MainActivity.this);this.colors=colors;}
        @Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight(),slot=w/levels.length,bar=slot*.5f;for(int i=0;i<levels.length;i++){float half=h*.5f*levels[i],x=i*slot+(slot-bar)/2;p.setColor(i%2==0?colors[1]:CardStyle.mix(colors[1],colors[2],.6f));c.drawRoundRect(x,h/2-half,x+bar,h/2+half,bar/2,bar/2,p);}}
    }
    private interface LevelChanged {void accept(int value);}
    private class VerticalSlider extends View {final Paint p=new Paint(3);final int min,max;int value;final LevelChanged changed;VerticalSlider(int min,int max,int value,LevelChanged changed){super(MainActivity.this);this.min=min;this.max=max;this.value=value;this.changed=changed;setFocusable(true);}protected void onDraw(Canvas c){float x=getWidth()/2f,top=dp(12),bottom=getHeight()-dp(12),y=bottom-(value-min)/(float)(max-min)*(bottom-top);p.setStrokeWidth(dp(3));p.setColor(SECOND);c.drawLine(x,top,x,bottom,p);p.setColor(ACCENT);c.drawLine(x,y,x,bottom,p);p.setColor(WHITE);c.drawCircle(x,y,dp(6),p);}public boolean onTouchEvent(android.view.MotionEvent event){getParent().requestDisallowInterceptTouchEvent(true);float fraction=1-(event.getY()-dp(12))/(getHeight()-dp(24));value=min+Math.round(Math.max(0,Math.min(1,fraction))*(max-min));changed.accept(value);invalidate();if(event.getAction()==MotionEvent.ACTION_UP){performClick();getParent().requestDisallowInterceptTouchEvent(false);}return true;}public boolean performClick(){super.performClick();return true;}public boolean onKeyDown(int key,android.view.KeyEvent e){if(key==KeyEvent.KEYCODE_DPAD_UP||key==KeyEvent.KEYCODE_DPAD_DOWN){value=Math.max(min,Math.min(max,value+(key==KeyEvent.KEYCODE_DPAD_UP?100:-100)));changed.accept(value);invalidate();return true;}return super.onKeyDown(key,e);}}
}

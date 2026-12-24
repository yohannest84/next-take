package studio.nexttake;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.camera2.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.util.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import static android.hardware.camera2.CameraMetadata.*;

public class Studio extends Widgets implements TextureView.SurfaceTextureListener {
    private static final int OPEN_SCRIPT=10, OPEN_LOOK=11, SAVE_SCRIPT=12;
    private SharedPreferences prefs;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final HandlerThread thread=new HandlerThread("Next Take camera");
    private final ExecutorService files=Executors.newSingleThreadExecutor();
    private Handler io;
    private final ArrayList<Lens> lenses=new ArrayList<>();
    private Lens lens;
    private Lens.Settings config=new Lens.Settings();
    private Size size;
    private Look grade=Look.preset(0), custom;
    private int intensity=100;
    private Camera camera;
    private TextureView preview;
    private boolean live,ready,gridOn,compact;
    private FrameLayout root,stage,frame;
    private Monitor grid;
    private TextView format,assistButton,lensButton,takeCount;
    private int autoIso,autoSpeed;
    private DialDisplay display;
    private LinearLayout badges,stopsBar;
    private HorizontalScrollView strip;
    private Lens builtLens;
    private int assist,threshold=95;
    private boolean previewOnly,mirror;
    private LinearLayout card,zoomRow,empty;
    private TextView reviewButton;
    private ScrollView reader;
    private TextView title,clock,lines,scene,indicator,feedback,back,next,notice,mini,changeType;
    private Icon record,flip,guide;
    private final TextView[] values=new TextView[6];
    private final String[] labels={"ISO","SHUTTER","EV","WB","FOCUS","LUT"};
    private Script script;
    private String raw,project,export;
    private int index,font,shade,rows,delay;
    private boolean center;
    private enum State {IDLE, COUNT, START, LIVE, HOLD, WAIT, END}
    private State state=State.IDLE;
    private long start,elapsed;
    private int generation;
    private final Runnable tick=new Runnable() {
        public void run(){
            if(state!=State.LIVE)return;
            updateClock(elapsed+SystemClock.elapsedRealtime()-start);main.postDelayed(this,180);
        }
    };
    private void updateClock(long ms) {
        long t=ms/1000;
        clock.setText(String.format(Locale.US,"%02d:%02d",t/60,t%60));
    }
    private boolean granted(String name){ return checkSelfPermission(name)==PackageManager.PERMISSION_GRANTED; }
    private boolean mic(){return granted(Manifest.permission.RECORD_AUDIO);}
    protected void onCreate(Bundle stateBundle) {
        super.onCreate(stateBundle);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        prefs=getSharedPreferences("studio",MODE_PRIVATE);
        thread.start();io=new Handler(thread.getLooper());
        font=prefs.getInt("font",24);shade=prefs.getInt("shade",64);rows=prefs.getInt("rows",5);
        center=prefs.getBoolean("center",false);delay=prefs.getInt("delay",0);
        gridOn=prefs.getBoolean("grid",false);
        threshold=prefs.getInt("threshold",95);previewOnly=prefs.getBoolean("previewOnly",false);
        mirror=prefs.getBoolean("mirror",false);
        config.hevc=prefs.getBoolean("hevc",false);config.bitrate=prefs.getInt("mbps",0);
        config.lockWbOnRecord=prefs.getBoolean("lockWb",false);
        restoreProject();
        compact=getResources().getConfiguration().screenHeightDp<700;
        layout();
        showScene();
        if(stateBundle==null && Intent.ACTION_SEND.equals(getIntent().getAction())) {
            CharSequence share=getIntent().getCharSequenceExtra(Intent.EXTRA_TEXT);
            if(share!=null) edit(share.toString(),true);
        }
        if(!granted(Manifest.permission.CAMERA)||!mic()) {
            if(!prefs.getBoolean("asked",false)) ask();
        }
    }
    private void ask(){
        prefs.edit().putBoolean("asked",true).apply();
        requestPermissions(new String[]{Manifest.permission.CAMERA,Manifest.permission.RECORD_AUDIO},1);
    }
    public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        if(live && camera==null) connect();
    }
    protected void onResume(){
        super.onResume();
        // Returning from a shared script can resume an older Studio activity.
        if(!project.equals(Projects.active(prefs)) || !Objects.equals(raw,Projects.text(prefs,project))
                || script!=null && index!=Projects.position(prefs,project,script))reloadProject();
        live=true;connect();
    }
    protected void onPause(){live=false;disconnect();super.onPause();}
    protected void onDestroy(){
        main.removeCallbacksAndMessages(null);
        thread.quitSafely();files.shutdown();super.onDestroy();
    }
    public void onSurfaceTextureAvailable(SurfaceTexture st,int w,int h){connect();}
    public void onSurfaceTextureSizeChanged(SurfaceTexture st,int w,int h){}
    public void onSurfaceTextureUpdated(SurfaceTexture st){}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture st){
        disconnect();
        if(!io.post(st::release)) return true;
        return false;
    }
    private void disconnect(){
        generation++;autoIso=autoSpeed=0;
        main.removeCallbacksAndMessages(countToken);hide.run();main.removeCallbacks(tick);
        if(camera!=null)camera.close();
        camera=null;ready=false;state=State.IDLE;elapsed=0;refresh();
    }
    private void fail(String s){ready=false;notice.setVisibility(View.VISIBLE);notice.setText(s);refresh();}
    private void connect(){
        if(!live || camera!=null)return;
        if(!granted(Manifest.permission.CAMERA)) {fail("Allow camera access");return;}
        if(!preview.isAvailable())return;
        if(lenses.isEmpty()) {
            CameraManager manager=getSystemService(CameraManager.class);
            try {
                for(String id:manager.getCameraIdList()){
                    try {
                        Lens l=new Lens(manager,id,null);if(!l.sizes.isEmpty())lenses.add(l);
                        for(String physical:l.info.getPhysicalCameraIds()){
                            try{
                                Lens component=new Lens(manager,id,physical);
                                if(!component.sizes.isEmpty())lenses.add(component);
                            }catch(Exception unavailable){Log.d("Next Take","Hidden camera "+physical);}
                        }
                    } catch(Exception e){Log.w("Next Take","Lens "+id,e);}
                }
            } catch(Exception e){Log.e("Next Take","Listing cameras",e);}
        }
        if(lenses.isEmpty()){fail("No 16:9 camera found · Retry");return;}
        if(lens==null) {
            lens=lenses.get(0);
            String id=prefs.getString("lens",null);
            for(Lens l:lenses)if(l.id.equals(id) || id==null && l.front && l.physical==null){lens=l;break;}
        }
        if(size==null) selectSize();
        final int token=++generation;
        Take meta=pending=new Take();
        camera=new Camera(this,io,lens,size,callbacks(token,meta));
        notice.setVisibility(View.VISIBLE);notice.setText("Opening camera…");refresh();
        camera.open(new Surface(preview.getSurfaceTexture()),config.copy(),grade,intensity/100f);
        monitor();
    }
    Camera.Events callbacks(int token,Take meta){
        return new Camera.Events(){
            boolean valid(){return generation==token && !isDestroyed();}
            public void ready(){
                if(!valid())return;
                Studio.this.ready=true;notice.setVisibility(View.GONE);refresh();
            }
            public void failed(String s){
                if(valid()){disconnect();fail(s);}
            }
            public void warning(String s){if(valid())toast(s);}
            public void meter(int iso,int shutter){
                if(valid() && !config.manual){
                    autoIso=iso;autoSpeed=shutter;
                    values[0].setText("A "+iso);
                    values[1].setText("A 1/"+shutter);
                }
            }
            public void started(){
                if(!valid())return;
                state=State.LIVE;start=SystemClock.elapsedRealtime();elapsed=0;tick.run();refresh();
            }
            public void paused(boolean pause){
                if(!valid())return;
                if(pause){elapsed+=SystemClock.elapsedRealtime()-start;state=State.HOLD;main.removeCallbacks(tick);updateClock(elapsed);}
                else {state=State.LIVE;start=SystemClock.elapsedRealtime();tick.run();}
                refresh();
            }
            public void finished(Uri uri,String error){
                if(uri!=null)Takes.save(prefs,meta.project,meta.index,uri);
                if(valid()){
                    main.removeCallbacks(tick);state=State.IDLE;elapsed=0;refresh();
                    if(uri!=null) {reader.scrollTo(0,0);flash("Saved   ·   Scene "+(meta.index+1)+"   /   Take "+(Takes.next(prefs,meta.project,meta.index)-1));}
                }
                if(!isDestroyed() && error!=null)toast(error);
            }
        };
    }
    private void selectSize(){
        size=lens.sizes.get(0);
        int width=prefs.getInt("width."+lens.id,1920);
        for(Size s:lens.sizes)if(s.getWidth()==width)size=s;
        int preferred=prefs.getInt("fps",30);
        config.fps=lens.supports(size,preferred)?preferred:30;
    }
    private void changeLens(Lens l) {
        if(state!=State.IDLE)return;
        disconnect();lens=l;
        Lens.Settings old=config;config=new Lens.Settings();
        if(old.wb==CONTROL_AWB_MODE_OFF){
            config.wb=old.wb;config.temp=l.balance.kelvin(l.balance.index(old.temp));config.tint=old.tint;
        }
        config.hevc=old.hevc;config.bitrate=old.bitrate;config.audioSource=old.audioSource;
        config.silent=old.silent;config.lockWbOnRecord=old.lockWbOnRecord;selectSize();
        prefs.edit().putString("lens",l.id).apply();connect();
    }
    private void flip(){
        if(state!=State.IDLE)return;
        for(Lens l:lenses) if(l.front!=lens.front){changeLens(l);return;}
        toast("No opposite camera available.");
    }
    private void apply(){
        if(camera!=null)camera.apply(config.copy());
        readouts();
    }
    private void layout(){
        root=new FrameLayout(this);root.setBackgroundColor(INK);setContentView(root);
        if(Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,i)->{
            Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(b.left,b.top,b.right,b.bottom);return i;
        });
        LinearLayout stack=column();root.addView(stack,new FrameLayout.LayoutParams(FULL,FULL));
        LinearLayout header=row();pad(header,8,0);add(stack,header,FULL,compact?46:52,0);
        add(header,new Icon(Glyph.SCRIPT,"Scripts",this::scripts),42,44,0);
        title=text("",16,WHITE,true);single(title);title.setOnClickListener(v->scripts());add(header,title,0,44,1);
        clock=text("00:00",14,MUTED,true);clock.setTypeface(Typeface.MONOSPACE);
        clock.setTextSize(12);clock.setGravity(CENTER);clock.setCompoundDrawablePadding(dp(4));
        clock.setCompoundDrawables(Glyph.TIMER.drawable(clock,dp(15)),null,null,null);
        add(header,clock,66,44,0);
        TextView review=reviewButton=inline(button("Review",this::review),Glyph.REVIEW,18);
        surface(review,0,8);review.setTextSize(13);add(header,review,84,44,0);
        add(header,new Icon(Glyph.SETTINGS,"Camera settings",this::settings),42,44,0);
        stage=new FrameLayout(this);stage.setBackgroundColor(0xff050505);add(stack,stage,FULL,0,1);
        frame=new FrameLayout(this);stage.addView(frame,new FrameLayout.LayoutParams(FULL,FULL,CENTER));
        preview=new TextureView(this);preview.setSurfaceTextureListener(this);frame.addView(preview);
        grid=new Monitor(preview);grid.thirds=gridOn;
        grid.histogram=prefs.getBoolean("histogram",false);grid.safe=prefs.getBoolean("safe",false);
        frame.addView(grid);
        View target=new View(this);
        GradientDrawable circle=shape(0,30);circle.setStroke(dp(2),ZINC);
        target.setBackground(circle);target.setVisibility(View.GONE);
        frame.addView(target,new FrameLayout.LayoutParams(dp(50),dp(50)));
        grid.setContentDescription("Tap subject to focus");
        grid.setOnTouchListener((v,e)->{
            if(e.getActionMasked()!=MotionEvent.ACTION_UP)return true;
            v.performClick();
            if(!ready)return true;
            Integer regions=lens.info.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF);
            if(regions==null||regions<1){flash("Focus regions unavailable");return true;}
            if(config.focus>=0){flash("Choose autofocus first");return true;}
            camera.spot(e.getX()/v.getWidth(),e.getY()/v.getHeight());
            target.setX(e.getX()-dp(25));target.setY(e.getY()-dp(25));target.setVisibility(View.VISIBLE);
            target.animate().cancel();target.setAlpha(1);
            target.animate().alpha(0).setStartDelay(1100).setDuration(350).start();
            return true;
        });
        stage.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
            int w=Math.min(r-l,(b-t)*9/16),h=w*16/9;
            if(w>0 && (frame.getLayoutParams().width!=w || frame.getLayoutParams().height!=h)){
                frame.setLayoutParams(new FrameLayout.LayoutParams(w,h,CENTER));
                style();
            }
        });
        notice=button("Opening camera…",()->{
            if(!granted(Manifest.permission.CAMERA)){
                if(shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))ask();else permissions();
            } else if(!ready){disconnect();connect();}
        });
        notice.setMaxWidth(dp(290));notice.setSingleLine(false);
        stage.addView(notice,new FrameLayout.LayoutParams(FIT,FIT,CENTER));
        card=column();
        FrameLayout.LayoutParams cardPos=new FrameLayout.LayoutParams(FULL,FIT,Gravity.TOP);
        cardPos.setMargins(dp(12),dp(10),dp(12),0);stage.addView(card,cardPos);
        LinearLayout info=row();info.setPadding(dp(16),0,dp(4),0);
        indicator=text("",12,ZINC,true);indicator.setLetterSpacing(.05f);add(info,indicator,FIT,40,0);gap(info,10);
        scene=text("",13,WHITE,true);single(scene);add(info,scene,0,40,1);
        takeCount=text("",12,MUTED,true);
        takeCount.setCompoundDrawables(Glyph.TAKES.drawable(takeCount,dp(15)),null,null,null);
        takeCount.setCompoundDrawablePadding(dp(4));pad(takeCount,5,0);add(info,takeCount,FIT,40,0);
        info.setOnClickListener(v->scenes());
        changeType=button("Aa",this::type);changeType.setTextSize(16);pad(changeType,0,0);surface(changeType,0,12);
        add(info,changeType,42,40,0);add(info,new Icon(Glyph.EDIT,"Edit script",()->{if(idle())edit(raw,false);}),40,40,0);
        add(card,info,FULL,40,0);
        reader=new ScrollView(this);reader.setVerticalScrollBarEnabled(true);reader.setScrollbarFadingEnabled(false);
        lines=text("",24,WHITE,true);lines.setLineSpacing(dp(2),1.04f);lines.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        lines.setPadding(dp(16),0,dp(16),dp(4));reader.addView(lines);
        add(card,reader,FULL,FIT,0);
        strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);
        badges=row();strip.addView(badges);
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(FULL,dp(34));pp.setMargins(dp(12),dp(5),dp(12),dp(8));card.addView(strip,pp);
        mini=inline(button("Cue",()->{card.setVisibility(View.VISIBLE);mini.setVisibility(View.GONE);}),Glyph.SCRIPT,18);
        FrameLayout.LayoutParams mp=new FrameLayout.LayoutParams(FIT,dp(44),Gravity.TOP|Gravity.START);
        mp.setMargins(dp(12),dp(12),0,0);stage.addView(mini,mp);mini.setVisibility(View.GONE);
        empty=column();empty.setBackground(shape(0xdc1d222c,14));pad(empty,16,14);
        add(empty,text("Start a new project",19,WHITE,true),FULL,34,0);gap(empty,8);
        add(empty,inline(primary("New script or paste",()->edit("",true)),Glyph.PLUS,18),FULL,48,0);gap(empty,7);
        LinearLayout choicesRow=row();
        add(choicesRow,inline(button("Import from files",()->pick(OPEN_SCRIPT)),Glyph.FOLDER,17),0,46,1.1f);
        gap(choicesRow,6);add(choicesRow,inline(button("Projects",this::scripts),Glyph.SCRIPT,17),0,46,1);
        empty.addView(choicesRow);stage.addView(empty,new FrameLayout.LayoutParams(cardPos));
        LinearLayout tools=row();pad(tools,13,0);
        FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(FULL,dp(46),Gravity.BOTTOM);tp.bottomMargin=dp(10);stage.addView(tools,tp);
        guide=new Icon(Glyph.GRID,"Toggle thirds grid",()->{
            gridOn=!gridOn;grid.thirds=gridOn;grid.invalidate();prefs.edit().putBoolean("grid",gridOn).apply();
            guide.setSelected(gridOn);
        });
        guide.setSelected(gridOn);surface(guide,0xc40f1115,24);add(tools,guide,44,44,0);
        zoomRow=row();zoomRow.setGravity(CENTER);add(tools,zoomRow,0,44,1);
        flip=new Icon(Glyph.FLIP,"Switch front and rear camera",this::flip);surface(flip,0xc40f1115,24);add(tools,flip,44,44,0);
        LinearLayout pro=row();pro.setGravity(CENTER);pad(pro,13,0);
        lensButton=button("Lens",this::lenses);format=button("Format",this::formatOptions);
        assistButton=button("Assist",this::assists);
        inline(lensButton,Glyph.LENS,17);inline(format,Glyph.VIDEO,17);inline(assistButton,Glyph.EYE,17);
        for(TextView b:new TextView[]{lensButton,format,assistButton}){
            b.setTextSize(12);b.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,TypedValue.COMPLEX_UNIT_SP);
            surface(b,0xda0f1115,8);
            if(b!=lensButton)gap(pro,6);
            add(pro,b,0,40,b==format?1.65f:1);
        }
        FrameLayout.LayoutParams pr=new FrameLayout.LayoutParams(FULL,dp(40),Gravity.BOTTOM);
        pr.bottomMargin=dp(64);stage.addView(pro,pr);
        feedback=text("",14,INK,true);pad(feedback,16,9);feedback.setBackground(shape(ZINC,20));feedback.setVisibility(View.GONE);
        FrameLayout.LayoutParams fp=new FrameLayout.LayoutParams(FIT,FIT,Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM);
        fp.bottomMargin=dp(110);stage.addView(feedback,fp);
        attachDials();
        LinearLayout controls=row();pad(controls,5,0);controls.setBackgroundColor(PANEL);
        add(stack,controls,FULL,compact?58:70,0);
        Glyph[] dials={Glyph.ISO,Glyph.SHUTTER,Glyph.EV,Glyph.WB,Glyph.FOCUS,Glyph.LUT};
        for(int i=0;i<6;i++) {
            int tab=i;LinearLayout cell=column();cell.setGravity(CENTER);surface(cell,0,10);
            TextView n=text(labels[i],9,MUTED,true);n.setLetterSpacing(.07f);n.setGravity(CENTER);
            n.setCompoundDrawables(null,dials[i].drawable(n,dp(compact?15:18)),null,null);
            n.setCompoundDrawablePadding(dp(3));cell.addView(n);gap(cell,1);
            values[i]=text("Auto",13,WHITE,true);single(values[i]);values[i].setGravity(CENTER);
            values[i].setAutoSizeTextTypeUniformWithConfiguration(9,13,1,TypedValue.COMPLEX_UNIT_SP);
            add(cell,values[i],FULL,19,0);cell.setOnClickListener(v->control(tab));
            cell.setContentDescription(labels[i]+", swipe up or down to adjust, hold to reset");
            new Scrub(cell,side->dial(tab,side),display,()->auto(tab));
            add(controls,cell,0,FULL,1);
        }
        LinearLayout deck=row();pad(deck,16,0);add(stack,deck,FULL,compact?80:100,0);
        back=button("Previous",this::previous);add(deck,back,0,52,1);gap(deck,15);
        record=new Icon(Glyph.RECORD,"Record",this::record);add(deck,record,compact?76:84,compact?76:84,0);
        gap(deck,15);next=button("Next",this::next);add(deck,next,0,52,1);
    }

    private void style(){
        card.setBackground(shape((shade*255/100<<24)|0x0f1115,12));
        lines.setTextSize(font);lines.setGravity(center?CENTER:Gravity.START);
        int height=stage.getHeight();
        int max=Math.max(dp(42),height-dp(214));
        if(!ready && height>0)max=Math.max(dp(38),height/2-dp(132));
        int h=Math.max(1,Math.min(rows,max/lines.getLineHeight()));
        int w=stage.getWidth()-dp(56);
        if(w<=0)return;
        lines.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        ViewGroup.LayoutParams lp=reader.getLayoutParams();
        int target=Math.min(h*lines.getLineHeight()+dp(5),lines.getMeasuredHeight());
        if(lp.height!=target){lp.height=target;reader.setLayoutParams(lp);}
    }
    private void showScene(){
        boolean blank=script==null;
        empty.setVisibility(blank?View.VISIBLE:View.GONE);
        enabled(reviewButton,!blank);
        if(blank){
            card.setVisibility(View.GONE);mini.setVisibility(View.GONE);
            title.setText("Projects");lines.setText("");badges.removeAllViews();refresh();return;
        }
        title.setText(script.title);
        lines.setText(script.scenes.get(index).words);
        indicator.setText(String.format(Locale.US,"%02d / %02d",index+1,script.scenes.size()));
        scene.setText(script.scenes.get(index).label);
        prefs.edit().putInt("at."+project,index).apply();
        reader.scrollTo(0,0);refresh();
    }
    private void refresh(){
        boolean busy=state!=State.IDLE, recording=state==State.LIVE||state==State.HOLD;
        record.stopping=busy;record.invalidate();record.setTooltipText(null);
        record.setContentDescription(state==State.COUNT?"Cancel countdown":busy?"Stop":"Record");
        enabled(record,script!=null && ready && (recording||!busy||state==State.COUNT));
        back.setText(recording?(state==State.HOLD?"Resume":"Pause"):"Previous");
        stacked(back,recording?(state==State.HOLD?Glyph.PLAY:Glyph.PAUSE):Glyph.PREVIOUS,23);
        enabled(back,recording || (!busy && index>0));
        boolean last=script!=null && index==script.scenes.size()-1;
        next.setText(script==null?"New script":last?busy?"Scenes":"Review":"Next");next.setTextColor(WHITE);
        stacked(next,script==null?Glyph.PLUS:last?(busy?Glyph.SCENES:Glyph.REVIEW):Glyph.FORWARD,23);
        enabled(next,!busy || state==State.HOLD || state==State.LIVE);
        enabled(flip,!busy && lenses.size()>1);
        clock.setTextColor(busy?RED:MUTED);
        if(!busy)clock.setText(mic() && !config.silent?"00:00":"MUTE");
        grid.audio=state==State.LIVE && mic() && !config.silent?camera:null;grid.invalidate();
        if(state==State.HOLD)clock.setTextColor(ZINC);
        if(script!=null)updateCounts();
        style();readouts();
    }
    private void updateCounts(){
        int current=count(project,index);
        takeCount.setTextColor(current>0?ZINC:MUTED);
        takeCount.setText(current==1?"1 take":current+" takes");
        badges.removeAllViews();
        for(int i=0;i<script.scenes.size();i++){
            int pos=i,n=count(project,i);
            TextView badge=button(String.format(Locale.US,"%02d  %s",i+1,n==0?"–":"✓"+n),()->{
                if(state==State.IDLE||state==State.LIVE||state==State.HOLD){index=pos;showScene();}
            });
            badge.setSingleLine(false);badge.setMaxLines(1);badge.setTextSize(12);pad(badge,10,0);
            badge.setContentDescription("Scene "+(i+1)+", "+n+(n==1?" take":" takes"));
            surface(badge,i==index?ZINC:n>0?0xff2b3340:0x991d222c,6);
            badge.setTextColor(i==index?INK:n>0?ZINC:MUTED);
            add(badges,badge,FIT,33,0);gap(badges,5);
        }
        strip.post(()->{
            View active=badges.getChildAt(2*index);
            if(active!=null)strip.scrollTo(Math.max(0,active.getLeft()-(strip.getWidth()-active.getWidth())/2),0);
        });
    }
    private void readouts(){
        if(size!=null)format.setText((size.getHeight()==2160?"4K":size.getHeight()+"p")+" · "+config.fps+" · "+(config.hevc?"HEVC":"AVC"));
        lensButton.setText(lens!=null && lens.physical!=null?"Lens · fixed":"Lens");
        assistButton.setText(new String[]{"Assist","Zebra","False color","Peaking"}[assist]);
        assistButton.setTextColor(assist==0?WHITE:ZINC);
        String[] info={config.manual?""+config.iso:autoIso==0?"Auto":"A "+autoIso,config.manual?(config.angle>0?Math.round(config.angle)+"°":"1/"+config.shutter):autoSpeed==0?"Auto":"A 1/"+autoSpeed,
            config.manual?"—":config.locked?"Lock":String.format(Locale.US,"%+.1f",lens==null?0f:config.ev*lens.step),
            wbName(config.wb),config.focus<0?(lens!=null && lens.near==0 && lens.af!=null && lens.af.length==1?"Fixed":"Auto"):diopter(config.focus),grade.name};
        for(int i=0;i<6;i++){
            values[i].setText(info[i]);
            values[i].setTextColor(info[i].matches("Auto|Clean|Fixed|—|[+]0.0|A .*")?WHITE:ZINC);
        }
        if(stopsBar!=null && builtLens==lens){
            for(int i=0;i<stopsBar.getChildCount();i++){
                TextView stop=(TextView)stopsBar.getChildAt(i);
                if(!(stop.getTag() instanceof Float ratio))continue;
                boolean on=Math.abs(ratio-config.zoom)<.01;
                if(on!=stop.isSelected()){
                    stop.setSelected(on);surface(stop,on?ZINC:0,24);stop.setTextColor(on?INK:WHITE);
                }
            }
            return;
        }
        builtLens=lens;
        zoomRow.removeAllViews();
        LinearLayout choices=stopsBar=row();choices.setBackground(shape(0xc40f1115,23));pad(choices,3,2);
        if(lens!=null){
            ArrayList<Float> stops=new ArrayList<>(lens.stops);
            if(stops.size()>4)stops.removeIf(f->f==3f);
            while(stops.size()>4)stops.remove(stops.size()-2);
            for(float f:stops) {
                TextView v=button(Lens.ratio(f),()->{config.zoom=f;apply();});
                v.setTag(f);new Scrub(v,side->zoomDial(),display,this::lenses);
                pad(v,0,0);v.setTextSize(12);boolean on=Math.abs(f-config.zoom)<.01;
                v.setSelected(on);surface(v,on?ZINC:0,24);v.setTextColor(on?INK:WHITE);add(choices,v,42,38,0);
            }
        }
        zoomRow.addView(choices);
        if(lens==null || lens.stops.size()==1) {
            TextView v=button("Lens",this::lenses);v.setTextSize(12);add(choices,v,58,38,0);
        }
    }
    private final Runnable hide=()->feedback.setVisibility(View.GONE);
    private void flash(String s){
        feedback.setText(s);feedback.setVisibility(View.VISIBLE);main.removeCallbacks(hide);main.postDelayed(hide,2000);
    }
    private boolean idle(){if(state==State.IDLE)return true;toast("Stop this take first.");return false;}
    private void previous(){
        if(state==State.LIVE||state==State.HOLD){
            boolean hold=state==State.LIVE;state=State.WAIT;refresh();camera.pause(hold);
        } else if(state==State.IDLE && index>0){index--;showScene();}
    }
    private void next(){
        if(script==null){edit("",true);return;}
        if(index+1<script.scenes.size()){index++;showScene();}
        else if(state==State.IDLE)review();else scenes();
    }
    static class Take {String project;int index;}
    private Take pending;
    private void record(){
        if(!ready || script==null)return;
        if(state==State.COUNT){state=State.IDLE;main.removeCallbacksAndMessages(countToken);hide.run();refresh();}
        else if(state==State.IDLE) {
            if(!mic() && !config.silent) {
                new AlertDialog.Builder(this).setTitle("Microphone off").setMessage("This take will have no sound.")
                    .setPositiveButton("Record silently",(d,w)->begin()).setNegativeButton("Permissions",(d,w)->permissions()).show();
            } else begin();
        } else if(state==State.LIVE||state==State.HOLD){state=State.END;refresh();camera.stop();}
    }
    private final Object countToken=new Object();
    private void begin(){
        if(!ready || state!=State.IDLE)return;
        state=State.COUNT;refresh();main.removeCallbacks(hide);countdown(delay);
    }
    private void countdown(int left){
        if(state!=State.COUNT || !ready)return;
        if(left>0){
            feedback.setText("Recording in "+left);feedback.setVisibility(View.VISIBLE);
            main.postDelayed(()->countdown(left-1),countToken,1000);return;
        }
        hide.run();
        pending.project=project;pending.index=index;
        String stamp=new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(new Date());
        String file=String.format(Locale.US,"%s_S%02d_T%02d_%s",script.slug(),index+1,Takes.next(prefs,project,index),stamp);
        state=State.START;refresh();camera.start(file,mic() && !config.silent);
    }
    public boolean onKeyDown(int code,KeyEvent e){
        if(code==KeyEvent.KEYCODE_VOLUME_DOWN||code==KeyEvent.KEYCODE_VOLUME_UP) {
            if(e.getRepeatCount()==0){
                if(code==KeyEvent.KEYCODE_VOLUME_DOWN && next.isEnabled())next();
                if(code==KeyEvent.KEYCODE_VOLUME_UP && record.isEnabled())record();
            }
            return true;
        }
        return super.onKeyDown(code,e);
    }
    public boolean onKeyUp(int code,KeyEvent e) {
        if(code==KeyEvent.KEYCODE_VOLUME_UP||code==KeyEvent.KEYCODE_VOLUME_DOWN)return true;
        return super.onKeyUp(code,e);
    }
    private void permissions(){
        startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
    }
    private void type(){
        Sheet s=new Sheet("Teleprompter");
        s.slider("Text size",28,font-16,n->""+(16+n),n->{font=16+n;style();});
        s.slider("Background",95,shade,n->n+"%",n->{shade=n;style();});
        s.slider("Visible lines",7,rows-1,n->""+(n+1),n->{rows=n+1;style();});
        s.action(center?Glyph.ALIGN:Glyph.CENTER,center?"Align left":"Center text",false,()->{center=!center;style();s.close();});
        s.action(Glyph.HIDE,"Hide prompt",false,()->{card.setVisibility(View.GONE);mini.setVisibility(View.VISIBLE);s.close();});
        s.dialog.setOnDismissListener(d->prefs.edit().putInt("font",font).putInt("shade",shade).putInt("rows",rows).putBoolean("center",center).apply());
        s.show();
    }
    private void scenes(){
        Sheet s=new Sheet("Scenes");
        for(int i=0;i<script.scenes.size();i++){
            int pos=i;Script.Scene sc=script.scenes.get(i);
            int total=count(project,i);
            s.action(String.format(Locale.US,"%02d   %s   ·   %s",i+1,total>0?total+" takes":"Unshot",sc.label+"   "+sc.words),i==index,()->{
                index=pos;showScene();s.close();
            });
        }
        if(state==State.IDLE)s.action(Glyph.REVIEW,"Review scenes",true,()->{s.close();review();});
        if(state==State.IDLE)s.action(Glyph.SCRIPT,"Open scripts",false,()->{s.close();scripts();});
        s.show();
    }
    private void scripts(){
        if(!idle())return;
        Sheet s=new Sheet("Scripts");
        TextView addScript=inline(primary("New script or paste",()->{s.close();edit("",true);}),Glyph.PLUS,19);
        add(s.box,addScript,FULL,48,0);gap(s.box,6);
        s.action(Glyph.FOLDER,"Import from files",false,()->{s.close();pick(OPEN_SCRIPT);});
        if(script!=null){
            s.label("Current project");
            LinearLayout tools=row();
            add(tools,inline(button("View scenes",()->{s.close();scenes();}),Glyph.SCENES,17),0,46,1);
            gap(tools,6);
            add(tools,inline(button("Edit script",()->{s.close();edit(raw,false);}),Glyph.EDIT,17),0,46,1);
            s.box.addView(tools);gap(s.box,5);
            String source=prefs.getString("source."+project,null);
            if(source!=null)s.action(Glyph.RESET,"Refresh from linked file",false,()->{
                s.close();readDocument(OPEN_SCRIPT,Uri.parse(source),true);
            });
            s.action(Glyph.EXPORT,"Export script",false,()->{
                s.close();export=raw;
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("text/plain").putExtra(Intent.EXTRA_TITLE,script.slug()+".txt"),SAVE_SCRIPT);
            });
            s.action(Glyph.RESET,"Clear all takes",false,()->resetProject(s,project,false)).setTextColor(ProjectActions.WARNING);
        }
        List<String> ids=Projects.list(prefs);
        s.label("Saved projects   ·   "+ids.size());
        for(String id:ids)projectRow(s,id);
        if(ids.isEmpty())s.label("Save or import a script to get started.");
        s.show();
    }
    private void projectRow(Sheet s,String id){
        Script other=new Script(Projects.text(prefs,id));
        boolean current=id.equals(project);
        int count=prefs.getInt("total."+id,0);
        int at=Projects.position(prefs,id,other)+1;
        LinearLayout row=row();surface(row,current?0xff35435a:DIM,11);pad(row,4,0);
        LinearLayout open=column();pad(open,10,10);
        TextView name=text(other.title,16,WHITE,true);single(name);
        if(current){
            name.setCompoundDrawables(Glyph.CHECK.drawable(name,dp(16)),null,null,null);
            name.setCompoundDrawablePadding(dp(6));
        }
        add(open,name,FULL,24,0);
        long created=Projects.created(prefs,id);
        String date=created>0?new SimpleDateFormat("MMM d, HH:mm",Locale.getDefault()).format(new Date(created)):"Sample";
        String summary="Scene "+at+"/"+other.scenes.size()+"   ·   "+count+(count==1?" take":" takes")+"   ·   "+date;
        TextView details=text(summary,12,MUTED,false);single(details);add(open,details,FULL,22,0);
        open.setContentDescription("Open "+other.title+", "+summary);
        open.setOnClickListener(v->{
            if(!idle() || Projects.text(prefs,id)==null)return;
            prefs.edit().putString("active",id).apply();reloadProject();s.close();
        });
        add(row,open,0,FIT,1);
        Icon remove=new Icon(Glyph.DELETE,"Delete project "+other.title,()->resetProject(s,id,true));
        remove.tint=ProjectActions.WARNING;add(row,remove,48,52,0);
        s.box.addView(row);gap(s.box,7);
    }
    private void resetProject(Sheet s,String id,boolean delete){
        if(!idle())return;
        ProjectActions.confirm(this,prefs,id,delete,()->{
            s.close();reloadProject();
            if(delete && script!=null)scripts();
        });
    }
    private void restoreProject(){
        project=Projects.active(prefs);
        raw=Projects.text(prefs,project);
        script=raw==null?null:new Script(raw);
        index=script==null?0:Projects.position(prefs,project,script);
    }
    private void reloadProject(){
        restoreProject();
        card.setVisibility(View.VISIBLE);mini.setVisibility(View.GONE);
        hide.run();showScene();
    }
    private void saveScript(String value,boolean fresh,Uri source){
        boolean split=!fresh && !Objects.equals(value,raw) && Projects.hasHistory(prefs,project);
        String link=source!=null?source.toString():split?prefs.getString("source."+project,null):null;
        String id=project;
        if(fresh || split || script==null)id=Projects.create(prefs,value);
        else{
            new Script(value);
            SharedPreferences.Editor e=prefs.edit().putString("script."+id,value);
            if(!Objects.equals(value,raw))e.putInt("at."+id,0);
            e.apply();
        }
        if(link!=null){
            try {
                getContentResolver().takePersistableUriPermission(Uri.parse(link),Intent.FLAG_GRANT_READ_URI_PERMISSION);
                prefs.edit().putString("source."+id,link).apply();
            }catch(SecurityException unavailable){toast("Saved locally. This provider does not support a lasting link.");}
        }
        reloadProject();
        if(split)toast("Saved a new version. Earlier takes stay with the original.");
        else if(fresh)flash("New project   ·   Scene 1");
    }
    private void edit(String data,boolean fresh){
        edit(data,fresh,null);
    }
    private void edit(String data,boolean fresh,Uri source){
        Sheet s=new Sheet(fresh?"New script":"Edit script");
        s.label("Leave a blank line between scenes, or add ## headings for named scenes.");
        EditText field=new EditText(this);field.setTextColor(WHITE);field.setTextSize(17);
        field.setHint("# My video\n\n## Hook\nMy first line…\n\n## Story\nMy second line…");
        field.setMinLines(6);field.setMaxLines(12);field.setGravity(Gravity.START|Gravity.TOP);field.setText(data);
        field.setBackground(shape(INK,14));pad(field,14,12);field.setHorizontallyScrolling(false);
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        s.box.addView(field);gap(s.box,12);
        TextView save=primary("Save script",()->{
            try {
                saveScript(field.getText().toString(),fresh,source);
                s.close();
            }catch(IllegalArgumentException e){field.setError(e.getMessage());}
        });
        inline(save,Glyph.CHECK,19);add(s.wrap,save,FULL,48,0);s.show();
    }

    private void pick(int code){
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),code);
    }
    protected void onActivityResult(int code,int result,Intent intent){
        super.onActivityResult(code,result,intent);
        if(code==13){
            if(!project.equals(Projects.active(prefs)) || script==null){reloadProject();return;}
            if(result==RESULT_OK && intent!=null){
                index=intent.getIntExtra("scene",index);card.setVisibility(View.VISIBLE);mini.setVisibility(View.GONE);
            }
            showScene();return;
        }
        if(result!=RESULT_OK||intent==null||intent.getData()==null)return;
        readDocument(code,intent.getData(),false);
    }
    private void readDocument(int code,Uri uri,boolean linked){
        String startingProject=project;
        files.execute(()->{
            try{
                if(code==SAVE_SCRIPT){
                    try(OutputStream stream=getContentResolver().openOutputStream(uri,"wt")){
                        stream.write((export==null?raw:export).getBytes(StandardCharsets.UTF_8));
                    }
                    main.post(()->toast("Script exported"));return;
                }
                try(InputStream input=getContentResolver().openInputStream(uri)){
                    int limit=code==OPEN_SCRIPT?800000:16000000;
                    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                    byte[] buf=new byte[8192];int n;
                    while((n=input.read(buf))!=-1){
                        if(bytes.size()+n>limit)throw new IOException("File too large.");
                        bytes.write(buf,0,n);
                    }
                    String data=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes.toByteArray())).toString();
                    if(code==OPEN_SCRIPT) {
                        new Script(data);
                        main.post(()->{
                            if(isDestroyed() || !idle() || !project.equals(startingProject))return;
                            if(linked && data.equals(raw)){toast("Script is already up to date.");return;}
                            if(linked)edit(data,false,uri);
                            else saveScript(data,true,uri);
                        });
                    } else {
                        Look parsed=Look.parse(new StringReader(data),"Custom");
                        main.post(()->{if(!isDestroyed()){custom=parsed;setGrade(parsed);toast("Custom LUT loaded");}});
                    }
                }
            }catch(Exception e){
                main.post(()->toast(linked?"Can't refresh this file. Try importing it again.":code==OPEN_LOOK?"Choose a valid 3D .cube LUT, size 2–64.":code==SAVE_SCRIPT?"Can't write script.":"Choose a UTF-8 .txt or .md file with scenes."));
            }
        });
    }
    private int count(String id,int num){return prefs.getInt("count."+id+"."+num,0);}
    private void review(){
        if(script!=null && idle())startActivityForResult(new Intent(this,Review.class).putExtra("project",project).putExtra("scene",index),13);
    }
    private void monitor(){
        if(camera!=null)camera.monitor(assist,threshold,previewOnly,mirror);
        grid.invalidate();readouts();
    }
    private void assists(){
        Sheet s=new Sheet("Monitor assists");
        s.label("Guides and meters stay out of your video.");
        String[] names=DialStops.ASSIST;
        for(int i=0;i<names.length;i++){
            int mode=i;
            s.action(names[i],assist==mode,()->{assist=mode;monitor();s.close();});
        }
        s.slider("Zebra threshold",40,threshold-60,n->(n+60)+"%",n->{
            threshold=n+60;prefs.edit().putInt("threshold",threshold).apply();monitor();
        });
        s.label("False color marks deep shadows purple, midtones green and pink, and bright highlights yellow and red.");
        s.action(Glyph.ISO,"Luma histogram",grid.histogram,()->{
            grid.histogram=!grid.histogram;prefs.edit().putBoolean("histogram",grid.histogram).apply();grid.invalidate();s.close();
        });
        s.action(Glyph.CROP,"Vertical social safe area",grid.safe,()->{
            grid.safe=!grid.safe;prefs.edit().putBoolean("safe",grid.safe).apply();grid.invalidate();s.close();
        });
        s.action(Glyph.GRID,"Rule of thirds",grid.thirds,()->{
            grid.thirds=gridOn=!gridOn;guide.setSelected(gridOn);prefs.edit().putBoolean("grid",gridOn).apply();grid.invalidate();s.close();
        });
        s.show();
    }
    private void formatOptions(){
        if(!idle()||lens==null)return;
        Sheet s=new Sheet("Recording format");
        s.label("Resolution   ·   Vertical 9:16");
        LinearLayout sizes=row();
        for(Size choice:lens.sizes) {
            String label=choice.getWidth()==3840?"4K":choice.getHeight()+"p";
            Runnable choose=()->{
                s.close();sizeChoice(choice);
            };
            add(sizes,size.equals(choice)?primary(label,choose):button(label,choose),0,46,1);gap(sizes,5);
        }
        s.box.addView(sizes);
        s.label("Frame rate   ·   fps target");
        LinearLayout rates=row();
        for(int fps:DialStops.RATES){
            if(!lens.supports(size,fps))continue;
            Runnable change=()->{
                rateChoice(fps);apply();s.close();
            };
            add(rates,config.fps==fps?primary(""+fps,change):button(""+fps,change),0,46,1);gap(rates,5);
        }
        s.box.addView(rates);
        s.label("Codec   ·   Original takes");
        s.action("H.264   /   AVC",!config.hevc,()->codec(false,s));
        s.action("H.265   /   HEVC",config.hevc,()->codec(true,s));
        s.slider("Target bitrate",40,config.bitrate/5,n->n==0?"Auto":n*5+" Mb/s",n->{
            config.bitrate=n*5;prefs.edit().putInt("mbps",config.bitrate).apply();
        });
        s.label("Microphone   ·   48 kHz AAC");
        String[] sources={"Camera microphone","Default microphone","Voice recognition","Silent video"};
        int[] inputs={android.media.MediaRecorder.AudioSource.CAMCORDER,android.media.MediaRecorder.AudioSource.MIC,
            android.media.MediaRecorder.AudioSource.VOICE_RECOGNITION,-1};
        for(int j=0;j<inputs.length;j++){
            int source=inputs[j];
            s.action(sources[j],config.silent?source<0:source==config.audioSource,()->{
                config.silent=source<0;if(!config.silent)config.audioSource=source;
                s.close();refresh();
            });
        }
        if(lens.wbLock)s.action(Glyph.LOCK,"Lock auto WB when recording",config.lockWbOnRecord,()->{
            config.lockWbOnRecord=!config.lockWbOnRecord;
            prefs.edit().putBoolean("lockWb",config.lockWbOnRecord).apply();s.close();
        });
        s.action(Glyph.FLIP,"Mirror front camera in saved video",mirror,()->{
            mirror=!mirror;prefs.edit().putBoolean("mirror",mirror).apply();monitor();s.close();
        });
        s.label("Anti-flicker   ·   Auto exposure");
        int[] options=lens.info.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_ANTIBANDING_MODES);
        for(int n=0;n<=3;n++)if(Lens.has(options,n)){
            int value=n;
            s.action(new String[]{"Off","50 Hz","60 Hz","Auto"}[n],config.flicker==n,()->{
                config.flicker=value;apply();s.close();
            });
        }
        s.label("Available rates depend on the camera. Reduce frame rate, resolution or bitrate if the encoder rejects a combination.");
        s.show();
    }
    private void codec(boolean hevc,Sheet sheet){
        config.hevc=hevc;prefs.edit().putBoolean("hevc",hevc).apply();readouts();sheet.close();
    }
    private void settings(){
        Sheet s=new Sheet("Camera settings");
        if(lens!=null) {
            s.action(Glyph.LENS,lens.name+"    ·    "+Lens.ratio(config.zoom),false,()->{s.close();lenses();});
            s.action(Glyph.VIDEO,"Recording format & audio",false,()->{s.close();formatOptions();});
            s.action(Glyph.EYE,"Monitor & exposure guides",false,()->{s.close();assists();});
            if(lens.torch)s.action(Glyph.BOLT,"Torch    "+(config.light?"On":"Off"),config.light,()->{config.light=!config.light;apply();s.close();});
            if(lens.stabilized)s.action(Glyph.FOCUS,"Video stabilization    "+(config.steady?"On":"Off"),config.steady,()->{config.steady=!config.steady;apply();s.close();});
            s.action(Glyph.RESET,"Reset camera and color",false,()->{config=new Lens.Settings();prefs.edit().remove("fps").remove("hevc").remove("mbps").remove("lockWb").apply();intensity=100;setGrade(Look.preset(0));apply();s.close();});
        }
        s.slider("Countdown",10,delay,n->n==0?"Off":n+" s",n->{delay=n;prefs.edit().putInt("delay",delay).apply();});
        s.action(Glyph.TEXT,"Teleprompter",false,()->{s.close();type();});
        s.label("Swipe up or down on a value to adjust it. Hold to reset. Swipe sideways on WB for tint, LUT for strength or Aa for opacity.");
        s.label("Volume up starts or stops a take. Volume down advances the cue. Pause and Next keep scenes in one file under the starting scene.");
        if(!mic() || !granted(Manifest.permission.CAMERA))s.action(Glyph.LOCK,"Manage permissions",false,()->{s.close();permissions();});
        s.label("Next Take   /   1.2");
        s.show();
    }
    private void lenses(){
        if(lens==null)return;
        Sheet s=new Sheet("Lens & zoom");
        s.label("Auto lens allows optical switching. A fixed lens requests a specific camera module.");
        for(Lens l:lenses)s.action(Glyph.LENS,l.name,l==lens,()->{if(idle()){s.close();changeLens(l);}});
        if(lens.minZoom<lens.maxZoom) {
            s.label("Zoom can be digital. Android controls optical switching on multi-lens cameras.");
            double base=Math.log(lens.maxZoom/lens.minZoom);
            s.slider("Zoom",300,(int)(300*Math.log(config.zoom/lens.minZoom)/base),
                n->Lens.ratio((float)(lens.minZoom*Math.exp(n*base/300))),
                n->{config.zoom=Math.min(lens.maxZoom,(float)(lens.minZoom*Math.exp(n*base/300)));apply();});
        }
        s.show();
    }
    private String wbName(int mode){
        return mode==CONTROL_AWB_MODE_OFF?config.temp+"K":config.freeze?"Lock":"Auto";
    }
    private void setBalance(int kelvin,int tint){
        config.temp=kelvin;config.tint=tint;config.wb=CONTROL_AWB_MODE_OFF;config.freeze=false;
        if(camera!=null)camera.apply(config.copy(),true);
        values[3].setText(wbName(config.wb));values[3].setTextColor(ZINC);
    }
    Scrub.Scale balanceDial(WhiteBalance range,boolean side){
        int at=range.index(config.temp);
        if(side)return new Scrub.Scale("Tint",-50,50,config.tint,3,n->String.format(Locale.US,"%+d",n),
            n->setBalance(range.kelvin(at),n));
        return new Scrub.Scale("White balance",0,range.steps,at,.7f,n->range.kelvin(n)+" K",
            n->setBalance(range.kelvin(n),config.tint));
    }
    void balanceSheet(Sheet s,WhiteBalance range,boolean canLock){
        Scrub.Scale temp=balanceDial(range,false);
        TextView lock=canLock && config.wb==CONTROL_AWB_MODE_AUTO?
            s.action(Glyph.LOCK,config.freeze?"Unlock auto white balance":"Lock auto white balance",false,()->{
                config.freeze=!config.freeze;apply();s.close();
            }):null;
        s.slider("Temperature",temp.max,temp.value,temp.format,n->{if(lock!=null && lock.isEnabled())enabled(lock,false);temp.update.accept(n);});
        s.slider("Tint",100,config.tint+50,n->String.format(Locale.US,"%+d",n-50),
            n->{if(lock!=null && lock.isEnabled())enabled(lock,false);setBalance(range.kelvin(range.index(config.temp)),n-50);});
        s.label(range.nativeCct()?"Camera Kelvin control":"Approximate Kelvin · applied to preview and recording");
        s.action(Glyph.RESET,"Auto white balance",false,()->{
            resetBalance();apply();s.close();
        });
    }
    private void resetBalance(){
        config.wb=CONTROL_AWB_MODE_AUTO;config.freeze=false;config.temp=5500;config.tint=0;
    }
    private String diopter(float f){return f==0?"∞":String.format(Locale.US,"%.1f D",f);}
    private Scrub.Scale options(String title,List<Integer> steps,int current,java.util.function.IntFunction<String> format,
                                java.util.function.IntConsumer set){
        if(steps.isEmpty())return Scrub.Scale.message(title+" unavailable");
        return new Scrub.Scale(title,0,steps.size()-1,steps.indexOf(current),14,
            i->format.apply(steps.get(i)),i->{set.accept(steps.get(i));apply();});
    }
    private Scrub.Scale dial(int tab,boolean side){
        if(tab==5){
            if(side)return new Scrub.Scale("Look strength",0,100,intensity,2,n->n+"%",n->{
                intensity=n;if(camera!=null)camera.look(null,n/100f);
            });
            List<String> names=new ArrayList<>(Arrays.asList(Look.NAMES));
            if(custom!=null)names.add(custom.name);
            return new Scrub.Scale("LUT",0,names.size()-1,names.indexOf(grade.name),25,names::get,
                i->setGrade(i==Look.NAMES.length?custom:Look.preset(i)));
        }
        if(lens==null || !ready)return Scrub.Scale.message("Waiting for camera");
        if(tab==0 || tab==1){
            if(!lens.manual)return Scrub.Scale.message("Manual exposure unavailable");
            int iso=lens.iso.clamp(!config.manual && autoIso>0?autoIso:config.iso);
            int slow=Math.max(config.fps,(int)Math.ceil(1e9/lens.time.getUpper()));
            int fast=(int)Math.min(1000000L,1_000_000_000L/lens.time.getLower());
            int speed=Math.max(slow,Math.min(fast,!config.manual && autoSpeed>0?autoSpeed:config.shutter));
            if(tab==0){
                List<Integer> stops=DialStops.supported(DialStops.ISO,lens.iso.getLower(),lens.iso.getUpper(),iso);
                return options("ISO",stops,iso,String::valueOf,n->{
                    if(!config.manual){config.shutter=speed;config.angle=0;}
                    config.iso=n;config.manual=true;config.locked=false;
                });
            }
            if(side || (config.manual && config.angle>0)){
                int angle=config.manual && config.angle>0?(int)config.angle:Math.round(360f*config.fps/speed);
                int min=Math.max(1,(int)Math.ceil(lens.time.getLower()*360.0*config.fps/1e9));
                int max=(int)Math.min(360,lens.time.getUpper()*360.0*config.fps/1e9);
                List<Integer> angles=DialStops.supported(new int[]{11,22,30,45,60,72,90,120,144,150,172,180,216,240,270,300,324,360},min,max,angle);
                return options("Shutter angle",angles,angle,n->n+"°",n->{
                    config.iso=iso;config.angle=n;config.manual=true;config.locked=false;
                });
            }
            return options("Shutter",DialStops.supported(DialStops.SPEED,slow,fast,speed),speed,n->"1/"+n+" s",n->{
                config.iso=iso;config.shutter=n;config.angle=0;config.manual=true;config.locked=false;
            });
        }
        if(tab==2){
            if(lens.ev==null || lens.ev.getLower().equals(lens.ev.getUpper()))return Scrub.Scale.message("EV unavailable");
            return new Scrub.Scale("Exposure",lens.ev.getLower(),lens.ev.getUpper(),config.ev,12,
                n->String.format(Locale.US,"%+.2f EV",n*lens.step),n->{
                    config.manual=false;config.locked=false;config.ev=n;apply();
                });
        }
        if(tab==3)return balanceDial(lens.balance,side);
        if(lens.near<=0)return Scrub.Scale.message("Fixed focus");
        if(focusMove!=null)focusMove.cancel();
        float start=config.focus>=0?config.focus:Math.max(0,camera.measuredFocus);
        return new Scrub.Scale("Focus",0,200,Math.round(start/lens.near*200),1.6f,n->diopter(n*lens.near/200),
            n->{config.focus=n*lens.near/200;apply();});
    }
    private void auto(int tab){
        if(tab==5){intensity=100;setGrade(Look.preset(0));flash("Clean   ·   100%");return;}
        if(lens==null)return;
        switch(tab){
            case 0,1,2 -> {
                config.manual=false;config.ev=0;config.locked=false;config.angle=0;flash("Auto exposure");
            }
            case 3 -> {resetBalance();flash("Auto white balance");}
            case 4 -> {if(focusMove!=null)focusMove.cancel();config.focus=-1;flash("Camera focus");}
        }
        apply();
    }
    private Scrub.Scale zoomDial(){
        if(lens==null || lens.minZoom==lens.maxZoom)return Scrub.Scale.message("Fixed zoom");
        double span=Math.log(lens.maxZoom/lens.minZoom);
        java.util.function.IntFunction<Float> ratio=n->Math.min(lens.maxZoom,(float)(lens.minZoom*Math.exp(span*n/200)));
        return new Scrub.Scale("Zoom",0,200,(int)Math.round(200*Math.log(config.zoom/lens.minZoom)/span),1.6f,
            n->Lens.ratio(ratio.apply(n)),n->{config.zoom=ratio.apply(n);apply();});
    }
    private void sizeChoice(Size choice){
        if(state!=State.IDLE || size.equals(choice))return;
        prefs.edit().putInt("width."+lens.id,choice.getWidth()).apply();
        size=choice;
        if(!lens.supports(choice,config.fps))config.fps=30;
        config.shutter=Math.max(config.shutter,config.fps);
        disconnect();connect();
    }
    private void rateChoice(int fps){
        config.fps=fps;config.shutter=Math.max(config.shutter,fps);
        prefs.edit().putInt("fps",fps).apply();
    }
    private Scrub.Scale formatDial(boolean side){
        if(lens==null || size==null)return Scrub.Scale.message("Waiting for camera");
        if(state!=State.IDLE)return Scrub.Scale.message("Stop before changing format");
        if(side)return new Scrub.Scale("Resolution",0,lens.sizes.size()-1,lens.sizes.indexOf(size),34,
            n->lens.sizes.get(n).getHeight()+"p",n->{},n->sizeChoice(lens.sizes.get(n)));
        List<Integer> rates=new ArrayList<>();
        for(int n:DialStops.RATES)if(lens.supports(size,n))rates.add(n);
        return options("Frame rate",rates,config.fps,n->n+" fps",this::rateChoice);
    }
    private void attachDials(){
        display=new DialDisplay(this,stage);
        new Scrub(format,this::formatDial,display,null);
        new Scrub(lensButton,side->{
            if(state!=State.IDLE)return Scrub.Scale.message("Stop before changing lenses");
            if(lens==null)return Scrub.Scale.message("Waiting for camera");
            return new Scrub.Scale("Lens",0,lenses.size()-1,lenses.indexOf(lens),26,
                n->lenses.get(n).name,n->{},n->{if(lenses.get(n)!=lens)changeLens(lenses.get(n));});
        },display,null);
        new Scrub(assistButton,side->side?
            new Scrub.Scale("Zebra",60,100,threshold,5,n->n+"%",n->{
                assist=1;threshold=n;prefs.edit().putInt("threshold",n).apply();monitor();
            }):new Scrub.Scale("Assist",0,3,assist,24,n->DialStops.ASSIST[n],n->{assist=n;monitor();}),
            display,()->{assist=0;monitor();flash("Clean preview");});
        new Scrub(changeType,side->side?
            new Scrub.Scale("Background",0,95,shade,2,n->n+"%",n->{shade=n;style();prefs.edit().putInt("shade",n).apply();}):
            new Scrub.Scale("Text size",16,44,font,6,String::valueOf,n->{font=n;style();prefs.edit().putInt("font",n).apply();}),
            display,null);
        new Scrub(clock,side->state!=State.IDLE?Scrub.Scale.message("Recording timer"):
            new Scrub.Scale("Countdown",0,10,delay,14,n->n==0?"Off":n+" s",n->{
                delay=n;prefs.edit().putInt("delay",delay).apply();
            }),display,null);
    }
    private void control(int tab){
        if(tab==5){looks();return;}
        if(lens==null){toast("Connect the camera first.");return;}
        Sheet s=new Sheet(new String[]{"ISO","Shutter speed","Exposure","White balance","Focus"}[tab]);
        if(tab==0||tab==1){
            s.action("Auto exposure",!config.manual,()->{config.manual=false;config.locked=false;apply();s.close();});
            if(!lens.manual)s.label("This camera does not expose manual sensor controls.");
            else {
                s.label("Choosing ISO or shutter switches both to manual.");
                if(tab==0) {
                    int min=lens.iso.getLower(),max=lens.iso.getUpper();
                    List<Integer> options=DialStops.supported(DialStops.ISO,min,max,config.iso);
                    for(int v:options)s.action("ISO  "+v,config.manual&&config.iso==v,()->{
                        config.iso=v;manual();s.close();
                    });
                } else {
                    s.label("Shutter angle   ·   Follows frame rate");
                    for(int degrees:new int[]{360,270,180,144,90,45}){
                        if(lens.time.contains((long)(1_000_000_000.0*degrees/360/config.fps)))
                            s.action(degrees+"°    ·    1/"+Math.round(config.fps*360f/degrees)+" s",config.manual&&config.angle==degrees,()->{
                                config.angle=degrees;manual();s.close();
                            });
                    }
                    s.label("Fixed shutter speed");
                    for(int v:DialStops.SPEED)
                        if(v>=config.fps && lens.time.contains(1_000_000_000L/v))s.action("1/"+v+" s",config.manual&&config.angle==0&&config.shutter==v,()->{
                            config.shutter=v;config.angle=0;manual();s.close();
                        });
                }
            }
        }else if(tab==2){
            s.label("Exposure compensation uses automatic ISO and shutter.");
            s.action("Auto   ·   Reset EV",false,()->{config.ev=0;config.manual=false;config.locked=false;apply();s.close();});
            if(lens.lockable && !config.manual)s.action(config.locked?"Unlock exposure":"Lock exposure",config.locked,()->{
                config.locked=!config.locked;apply();s.close();
            });
            if(lens.ev!=null && !lens.ev.getLower().equals(lens.ev.getUpper())){
                int low=lens.ev.getLower();
                s.slider("EV",lens.ev.getUpper()-low,config.ev-low,n->String.format(Locale.US,"%+.2f",(low+n)*lens.step),
                    n->{config.manual=false;config.locked=false;config.ev=low+n;apply();});
            }else s.label("Exposure compensation unavailable.");
        } else if(tab==3){
            balanceSheet(s,lens.balance,lens.wbLock);
        }else{
            boolean continuous=Lens.has(lens.af,CONTROL_AF_MODE_CONTINUOUS_VIDEO)||Lens.has(lens.af,CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            s.action(continuous?"Continuous autofocus":"Camera default",config.focus<0,()->{config.focus=-1;apply();s.close();});
            if(lens.near>0) {
                s.label("Manual focus   ·   Infinity to nearest");
                s.slider("Focus",200,(int)(Math.max(0,config.focus)/lens.near*200),
                    n->diopter(n*lens.near/200),n->{config.focus=n*lens.near/200;apply();});
                s.action("Infinity",config.focus==0,()->{config.focus=0;apply();s.close();});
                s.label("Focus presets   ·   Set a distance, then save A or B");
                for(String mark:new String[]{"A","B"}){
                    String key="focus."+lens.id+"."+mark;
                    float distance=prefs.getFloat(key,-1);
                    LinearLayout presets=row();
                    TextView go=button(distance<0?"Empty "+mark:"Pull to "+mark+"   "+diopter(distance),()->{
                        s.close();pull(distance);
                    });
                    enabled(go,distance>=0);add(presets,go,0,46,1);gap(presets,8);
                    add(presets,button("Save "+mark,()->{
                        float here=config.focus>=0?config.focus:camera==null?-1:camera.measuredFocus;
                        if(here<0){toast("Set a manual distance first.");return;}
                        prefs.edit().putFloat(key,Math.min(here,lens.near)).apply();
                        s.close();control(4);
                    }),96,46,0);
                    s.box.addView(presets);gap(s.box,6);
                }
            } else s.label("Manual focus unavailable on this camera.");
        }
        s.show();
    }
    private android.animation.ValueAnimator focusMove;
    private void pull(float destination){
        if(camera==null || !ready)return;
        if(focusMove!=null)focusMove.cancel();
        float here=config.focus<0?Math.max(0,camera.measuredFocus):config.focus;
        focusMove=android.animation.ValueAnimator.ofFloat(here,destination);
        focusMove.setDuration(800);
        Camera source=camera;
        focusMove.addUpdateListener(a->{
            if(source!=camera){a.cancel();return;}
            config.focus=(float)a.getAnimatedValue();
            camera.apply(config.copy());values[4].setText(diopter(config.focus));
        });
        focusMove.start();
    }
    private void manual(){
        config.iso=lens.iso.clamp(config.iso);config.manual=true;config.locked=false;apply();
    }
    private void setGrade(Look look){
        grade=look;if(camera!=null)camera.look(grade,intensity/100f);readouts();
    }
    private void looks(){
        Sheet s=new Sheet("LUT   /   "+grade.name);
        s.label("105 looks   ·   Hold to favorite   ·   Samples at 100%");
        new LookBrowser(this,s.box,prefs,grade.name,i->{setGrade(Look.preset(i));s.close();});
        s.slider("Strength",100,intensity,n->n+"%",n->{intensity=n;if(camera!=null)camera.look(null,n/100f);});
        s.action(previewOnly?Glyph.EYE:Glyph.VIDEO,
            previewOnly?"Preview only   ·   Tap to record look":"Record look   ·   Tap for preview only",false,()->{
            previewOnly=!previewOnly;prefs.edit().putBoolean("previewOnly",previewOnly).apply();monitor();s.close();looks();
        });
        if(custom!=null)s.action("Custom",grade==custom,()->{setGrade(custom);s.close();});
        s.action(Glyph.IMPORT,"Import 3D .cube file",false,()->{if(idle()){s.close();pick(OPEN_LOOK);}});
        s.show();
    }
}

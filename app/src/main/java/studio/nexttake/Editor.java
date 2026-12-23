package studio.nexttake;

import android.app.AlertDialog;
import android.content.*;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.util.Log;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.transformer.CompositionPlayer;
import androidx.media3.ui.PlayerView;
import java.util.*;
import java.util.concurrent.*;

@androidx.annotation.OptIn(markerClass = {androidx.media3.common.util.UnstableApi.class,androidx.media3.common.util.ExperimentalApi.class})
public final class Editor extends ExportScreen {
    private final ExecutorService files=Executors.newSingleThreadExecutor();
    private final ExecutorService analyzer=Executors.newSingleThreadExecutor();
    private final Set<Uri> requested=new HashSet<>();
    private final ArrayDeque<State> undo=new ArrayDeque<>(),redo=new ArrayDeque<>();
    private static final int VIDEO=40,MUSIC=41;
    private static final class State {
        final Cut cut;
        final long position;
        State(Cut c,long t){cut=c;position=t;}
    }
    private CompositionPlayer player;
    private PlayerView screen;
    private Timeline timeline;
    private TextView clock,hint,mark,export;
    private Icon playButton,back,forward;
    private LinearLayout tools,status;
    private String key;
    private boolean whole,rendering,started;
    private Cut cut,base;
    private int missing;
    private long pos;

    protected void onCreate(Bundle saved){
        super.onCreate(saved);
        Uri uri=getIntent().getData();
        whole=uri==null;
        if(whole){
            Takes takes=new Takes(prefs,project,script.scenes.size());
            base=Cut.scenes(prefs,takes.cut());key=Cut.movieKey(project,base);
            missing=takes.missing();
        }else{
            base=Cut.original(Collections.singletonList(uri));key=Cut.takeKey(uri);
        }
        if(base.parts.isEmpty()){toast("Record a take first");finish();return;}
        layout();
        Cut draft=Cut.load(prefs,key,base.copy());
        files.execute(()->{
            try{
                base.resolve(this);draft.resolve(this);
                runOnUiThread(()->{
                    if(closed())return;
                    cut=draft;
                    if(saved!=null)pos=saved.getLong("position");
                    refresh(saved==null && getIntent().getBooleanExtra("autoplay",false));
                });
            }catch(Exception e){
                Log.e("Editor","Open",e);
                runOnUiThread(()->{
                    if(closed())return;
                    AlertDialog.Builder alert=new AlertDialog.Builder(this).setTitle("Video unavailable")
                        .setMessage("A source may have moved. Check your selected takes and imported clips.")
                        .setNegativeButton("Back",(d,w)->finish()).setOnCancelListener(d->finish());
                    if(prefs.contains(key))alert.setPositiveButton("Reset saved edit",(d,w)->{
                        prefs.edit().remove(key).apply();recreate();
                    });
                    alert.show();
                });
            }
        });
    }
    private boolean closed(){return isDestroyed()||isFinishing();}
    private void layout(){
        LinearLayout root=column();root.setBackgroundColor(INK);setContentView(root);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                Insets b=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(b.left,b.top,b.right,b.bottom);return insets;
            });
        }
        LinearLayout top=row();pad(top,10,7);
        TextView done=inline(button("Done",this::finish),Glyph.BACK,18);
        surface(done,0,9);add(top,done,85,44,0);
        TextView name=text(getIntent().getStringExtra("label"),16,WHITE,true);
        single(name);name.setGravity(CENTER);add(top,name,0,46,1);
        export=primary("Export",()->{pause();exportOptions(cut,missing,whole?"Export full video":"Export clip");});
        inline(export,Glyph.EXPORT,17);enabled(export,false);add(top,export,94,40,0);root.addView(top);
        screen=new PlayerView(this);screen.setUseController(false);screen.setBackgroundColor(Color.BLACK);
        screen.setOnClickListener(v->toggle());add(root,screen,FULL,0,1);
        LinearLayout transport=row();pad(transport,12,4);
        clock=text("Loading…",12,WHITE,true);clock.setTypeface(Typeface.MONOSPACE);
        add(transport,clock,0,46,1);
        Icon expand=small(Glyph.EXPAND,"Expand preview",()->{});
        expand.setOnClickListener(v->{
            if(cut==null)return;
            boolean large=tools.getVisibility()==View.VISIBLE;
            int display=large?View.GONE:View.VISIBLE;
            timeline.setVisibility(display);tools.setVisibility(display);status.setVisibility(display);
            expand.change(large?Glyph.COLLAPSE:Glyph.EXPAND,large?"Show timeline":"Expand preview");
        });
        add(transport,expand,40,44,0);gap(transport,4);
        playButton=small(Glyph.PLAY,"Play",this::toggle);surface(playButton,WHITE,24);playButton.tint=INK;add(transport,playButton,44,44,0);gap(transport,4);
        back=small(Glyph.UNDO,"Undo",()->history(undo,redo));forward=small(Glyph.REDO,"Redo",()->history(redo,undo));
        add(transport,back,42,44,0);gap(transport,4);add(transport,forward,42,44,0);root.addView(transport);
        enabled(playButton,false);enabled(back,false);enabled(forward,false);
        timeline=new Timeline(this,this::seek);add(root,timeline,FULL,116,0);
        timeline.trim=(i,left,point)->{
            Cut next=cut.copy();Cut.Part p=next.parts.get(i);
            if(left)p.in=point;else p.out=point;
            apply(next,left?next.time(i):Math.max(next.time(i),next.time(i+1)-34));
        };
        status=row();pad(status,8,0);
        add(status,small(Glyph.MINUS,"Zoom timeline out",()->timeline.zoom(.5f)),40,40,0);
        hint=text("Reading clips…",12,MUTED,true);hint.setGravity(CENTER);add(status,hint,0,41,1);
        add(status,small(Glyph.PLUS,"Zoom timeline in",()->timeline.zoom(2)),40,40,0);root.addView(status);
        tools=column();tools.setBackgroundColor(PANEL);pad(tools,0,3);
        LinearLayout strip=row();pad(strip,8,2);
        add(strip,tool(Glyph.SPLIT,"Split",this::split),0,54,1);gap(strip,5);
        mark=tool(Glyph.MARK,"Mark start",this::range);add(strip,mark,0,54,1.15f);gap(strip,5);
        add(strip,tool(Glyph.TRIM,"Trim",this::trim),0,54,1);gap(strip,5);
        TextView delete=tool(Glyph.DELETE,"Delete",this::delete);delete.setTextColor(0xffff918d);
        add(strip,delete,0,54,1);tools.addView(strip);rule(tools);
        HorizontalScrollView scroll=new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout options=row();pad(options,5,0);
        option(options,Glyph.SILENCE,"Silence",this::silence);
        option(options,Glyph.VOLUME,"Volume",this::volume);
        option(options,Glyph.TEXT,"Text",this::caption);
        option(options,Glyph.SPEED,"Speed",this::speed);
        option(options,Glyph.ADDCLIP,"Add clip",()->pick(VIDEO));
        if(whole)option(options,Glyph.MUSIC,"Music",this::music);
        option(options,Glyph.SETTINGS,"Adjust",this::color);
        option(options,Glyph.CROP,"Frame",this::transform);
        option(options,Glyph.DUPLICATE,"Duplicate",this::duplicate);
        option(options,Glyph.BACK,"Move left",()->move(-1));
        option(options,Glyph.NEXT,"Move right",()->move(1));
        option(options,Glyph.PREVIOUS,"− 0.05s",()->seek(pos-50));
        option(options,Glyph.FORWARD,"+ 0.05s",()->seek(pos+50));
        if(whole)option(options,Glyph.DRAFTS,"Drafts",this::drafts);
        option(options,Glyph.RESET,"Reset",this::reset);
        scroll.addView(options);tools.addView(scroll);root.addView(tools);
        tools.setVisibility(View.INVISIBLE);
    }
    private Icon small(Glyph icon,String desc,Runnable action){
        return new Icon(icon,desc,action);
    }
    private TextView tool(Glyph glyph,String label,Runnable action){
        TextView b=stacked(button(label,()->{pause();action.run();}),glyph,20);
        b.setTextColor(WHITE);return b;
    }
    private void option(LinearLayout bar,Glyph glyph,String label,Runnable action){
        TextView b=tool(glyph,label,action);b.setTextColor(0xffd3d1cb);
        b.setMinWidth(dp(66));b.setPadding(dp(9),dp(8),dp(9),dp(4));add(bar,b,FIT,58,0);
    }
    private void refresh(boolean autoplay){
        if(tools.getVisibility()==View.INVISIBLE)tools.setVisibility(View.VISIBLE);
        enabled(export,true);enabled(playButton,true);
        enabled(back,!undo.isEmpty());enabled(forward,!redo.isEmpty());
        timeline.cut=cut;timeline.mark=-1;mark.setText("Mark start");stacked(mark,Glyph.MARK,20);mark.setTextColor(WHITE);
        timeline.getLayoutParams().height=dp(cut.music==null?116:145);timeline.requestLayout();
        for(Cut.Part p:cut.parts)analyze(p.uri,p.duration,true);
        if(cut.music!=null)analyze(cut.music,cut.musicDuration,false);
        position(pos);prepare(autoplay);
    }
    private void analyze(Uri uri,long duration,boolean video){
        if(!requested.add(uri))return;
        analyzer.execute(()->{
            byte[] bins;
            try{bins=AudioPeaks.read(this,uri,duration);}
            catch(Exception e){Log.w("Editor","Waveform",e);bins=new byte[0];}
            byte[] data=bins;
            runOnUiThread(()->{if(!closed()){timeline.peaks.put(uri,data);timeline.invalidate();}});
            if(!video||Thread.currentThread().isInterrupted())return;
            try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
                r.setDataSource(this,uri);
                int count=(int)Math.min(12,Math.max(1,duration/700));
                Bitmap[] frames=new Bitmap[count];
                for(int i=0;i<count&&!Thread.currentThread().isInterrupted();i++)
                    frames[i]=r.getScaledFrameAtTime((i*2L+1)*duration*500/count,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,90,160);
                runOnUiThread(()->{if(!closed()){timeline.frames.put(uri,frames);timeline.invalidate();}});
            }catch(Exception e){Log.w("Editor","Thumbnail",e);}
        });
    }
    private void prepare(boolean autoplay){
        release();
        if(!started||rendering||cut==null)return;
        try{
            player=new CompositionPlayer.Builder(this).build();
            player.addListener(new Player.Listener(){
                public void onPlayerError(PlaybackException e){Log.e("Editor","Preview",e);toast("Can’t preview this edit. Check your source files or undo the last change.");}
                public void onPlaybackStateChanged(int state){
                    if(state==Player.STATE_ENDED)position(cut.duration());
                    transport();
                }
                public void onPlayWhenReadyChanged(boolean ready,int reason){transport();}
            });
            screen.setPlayer(player);
            player.setComposition(CutMedia.compose(cut,720),Math.min(pos,Math.max(0,cut.duration()-34)));
            player.prepare();if(autoplay)player.play();
        }catch(RuntimeException e){Log.e("Editor","Preview setup",e);release();toast("Preview unavailable for this edit");}
        transport();
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            if(player==null||!player.getPlayWhenReady()||player.getPlaybackState()==Player.STATE_ENDED)return;
            if(player.isPlaying())position(player.getCurrentPosition());
            screen.postDelayed(this,45);
        }
    };
    private void transport(){
        boolean live=player!=null&&player.getPlayWhenReady()&&player.getPlaybackState()!=Player.STATE_ENDED;
        playButton.change(live?Glyph.PAUSE:Glyph.PLAY,live?"Pause":"Play");
        screen.removeCallbacks(tick);if(live)screen.post(tick);
        screen.setKeepScreenOn(live);
    }
    private void pause(){if(player!=null)player.pause();}
    private void toggle(){
        if(cut==null)return;
        if(player==null){prepare(true);return;}
        if(pos>=cut.duration()||player.getPlaybackState()==Player.STATE_ENDED)seek(0);
        if(player.getPlayWhenReady())pause();else player.play();
    }
    private static String stamp(long ms){
        return String.format(Locale.US,"%02d:%02d.%02d",ms/60000,(ms/1000)%60,(ms/10)%100);
    }
    private int index(){return cut.at(pos);}
    private Cut.Part part(){return cut.parts.get(index());}
    private void position(long at){
        pos=Math.min(cut.duration(),Math.max(0,at));
        timeline.position=pos;timeline.invalidate();
        clock.setText(stamp(pos)+"\n"+stamp(cut.duration()));
        hint.setText(timeline.mark<0?"Clip "+(index()+1)+" / "+cut.parts.size()+"   ·   Drag to seek, pinch to zoom":
            "Cut "+stamp(Math.abs(pos-timeline.mark))+"   ·   Tap here to cancel");
    }
    private void seek(long at){
        pause();position(at);
        if(player!=null)player.seekTo(Math.min(pos,Math.max(0,cut.duration()-34)));
    }
    private void release(){
        if(player!=null){
            CompositionPlayer old=player;player=null;screen.setPlayer(null);old.release();screen.removeCallbacks(tick);
        }
    }
    protected void onStart(){super.onStart();started=true;if(cut!=null)prepare(false);}
    protected void onPause(){pause();super.onPause();}
    protected void onStop(){started=false;release();super.onStop();}
    protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putLong("position",pos);}
    protected void onDestroy(){files.shutdownNow();analyzer.shutdownNow();release();super.onDestroy();}
    void exportStarting(){rendering=true;release();}
    void exportFinished(){rendering=false;prepare(false);}
    private void apply(Cut next,long time){
        if(next.encode().equals(cut.encode()))return;
        undo.push(new State(cut,pos));if(undo.size()>50)undo.removeLast();
        redo.clear();save(new State(next,time));
    }
    private void history(Deque<State> from,Deque<State> to){
        if(from.isEmpty())return;
        pause();to.push(new State(cut,pos));save(from.pop());
    }
    private void save(State state){
        cut=state.cut;pos=state.position;
        String data=cut.encode();
        SharedPreferences.Editor store=prefs.edit();
        if(data.equals(base.encode()))store.remove(key).remove("modified."+key);
        else{
            store.putString(key,data);
            if(whole)store.putLong("modified."+key,System.currentTimeMillis());
        }
        store.apply();
        refresh(false);
    }
    private void split(){
        Cut next=cut.copy();
        if(next.split(pos))apply(next,pos);
        else toast("Move at least 0.1 seconds inside a clip");
    }
    private void clearMark(){
        timeline.mark=-1;mark.setText("Mark start");stacked(mark,Glyph.MARK,20);mark.setTextColor(WHITE);position(pos);
    }
    private void range(){
        if(timeline.mark<0){
            timeline.mark=pos;mark.setText("Cut range");stacked(mark,Glyph.CUT,20);mark.setTextColor(0xffff918d);
            hint.setOnClickListener(v->clearMark());position(pos);return;
        }
        Cut next=cut.copy();
        if(next.remove(timeline.mark,pos))apply(next,Math.min(timeline.mark,pos));
        else toast("Mark at least 0.1 seconds and keep some video");
    }
    private void trim(){
        int i=index();long start=cut.time(i),end=cut.time(i+1);
        Sheet s=new Sheet("Trim clip "+(i+1));
        s.label("Drag the timeline to the frame you want to keep. Choose which side to remove.");
        s.action(Glyph.PREVIOUS,"Remove before cursor    "+stamp(pos-start),false,()->{
            if(pos>=end||part().out-part().source(pos-start)<Cut.MIN_MS){toast("Keep at least 0.1 seconds");return;}
            s.close();Cut next=cut.copy();
            next.parts.get(i).in=part().source(pos-start);apply(next,start);
        });
        s.action(Glyph.FORWARD,"Remove after cursor    "+stamp(end-pos),false,()->{
            if(part().source(pos-start)-part().in<Cut.MIN_MS){toast("Keep at least 0.1 seconds");return;}
            s.close();Cut next=cut.copy();
            next.parts.get(i).out=part().source(pos-start);apply(next,Math.max(start,pos-1));
        });
        s.label("To shorten the entire timeline, remove all clips and frames on one side.");
        s.action(Glyph.TRIM,"Trim video start to cursor",false,()->trimMovie(s,0,pos,0));
        s.action(Glyph.TRIM,"Trim video end to cursor",false,()->trimMovie(s,pos,cut.duration(),Math.max(0,pos-1)));
        s.show();
    }
    private void trimMovie(Sheet s,long a,long b,long to){
        Cut next=cut.copy();
        if(next.remove(a,b)){s.close();apply(next,to);}
        else toast("Move the cursor away from the edge");
    }
    private void delete(){
        if(cut.parts.size()==1){toast("Keep one clip. Use Mark start to cut a section.");return;}
        Cut next=cut.copy();next.parts.remove(index());apply(next,cut.time(index()));
    }
    private void duplicate(){
        Cut next=cut.copy();next.parts.add(index()+1,part().copy());apply(next,next.time(index()+1));
    }
    private void move(int direction){
        int i=index(),dest=i+direction;
        if(dest<0||dest>=cut.parts.size()){toast("Already at the edge");return;}
        Cut next=cut.copy();Collections.swap(next.parts,i,dest);apply(next,next.time(dest));
    }
    private void silence(){
        for(Cut.Part part:cut.parts)if(!timeline.peaks.containsKey(part.uri)){
            toast("Waveforms are still loading");return;
        }
        Sheet s=new Sheet("Remove silence");
        s.label("Find quiet gaps across the timeline. Each cut leaves a short pause beside speech. Clips without readable audio stay intact.");
        int[] values={3,500};
        s.slider("Threshold",19,2,n->Math.round(20*Math.log10((n+1)/255.0))+" dBFS",n->values[0]=n+1);
        s.slider("Minimum gap",17,2,n->(300+100*n)+" ms",n->values[1]=300+100*n);
        s.action(Glyph.SILENCE,"Find gaps",true,()->{
            Cut next=cut.copy();int count=next.silence(timeline.peaks,values[0],values[1]);
            if(count==0){toast("No removable gaps found");return;}
            s.close();
            new AlertDialog.Builder(this).setTitle("Remove "+count+" quiet gaps?")
                .setMessage("This shortens your video by "+stamp(cut.duration()-next.duration())+". You can undo it.")
                .setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->apply(next,0)).show();
        });
        s.show();
    }
    private void change(String title,java.util.function.BiConsumer<Sheet,Cut.Part> panel){
        int i=index();Cut next=cut.copy();Cut.Part p=next.parts.get(i);
        Sheet s=new Sheet(title+"   ·   Clip "+(i+1));panel.accept(s,p);
        s.action("Apply to clip",true,()->{
            s.close();long start=cut.time(i);
            apply(next,start+Math.round((pos-start)*part().speed/(double)p.speed));
        });
        s.show();
    }
    private void volume(){
        change("Volume",(s,p)->{
            s.slider("Original sound",200,p.volume,n->n==0?"Muted":n+"%",n->p.volume=n);
            int max=(int)Math.min(40,(p.out-p.in)/100);
            if(max>0){
                s.slider("Fade in",max,Math.min(max,p.fadeIn/50),n->n*50+" ms",n->p.fadeIn=n*50);
                s.slider("Fade out",max,Math.min(max,p.fadeOut/50),n->n*50+" ms",n->p.fadeOut=n*50);
            }
        });
    }
    private void speed(){
        change("Speed",(s,p)->s.slider("Playback",35,(p.speed-25)/5,n->(25+5*n)/100f+"×",n->p.speed=25+5*n));
    }
    private void color(){
        change("Adjust",(s,p)->{
            s.slider("Brightness",100,50+p.brightness,n->""+(n-50),n->p.brightness=n-50);
            s.slider("Contrast",160,80+p.contrast,n->""+(n-80),n->p.contrast=n-80);
            s.slider("Saturation",200,100+p.saturation,n->""+(n-100),n->p.saturation=n-100);
        });
    }
    private void transform(){
        change("Frame",(s,p)->{
            s.slider("Center crop",200,p.zoom-100,n->(100+n)+"%",n->p.zoom=100+n);
            s.slider("Rotate",3,p.rotation/90,n->(90*n)+"°",n->p.rotation=90*n);
            CheckBox flip=new CheckBox(this);flip.setText("Mirror horizontally");flip.setTextColor(WHITE);
            flip.setChecked(p.mirror);flip.setOnCheckedChangeListener((v,b)->p.mirror=b);s.box.addView(flip);gap(s.box,8);
        });
    }
    private void caption(){
        int i=index();Cut next=cut.copy();Cut.Part p=next.parts.get(i);
        Sheet s=new Sheet("Text   ·   Clip "+(i+1));
        s.label("Split a clip to time the text. Clear the field to remove it.");
        EditText input=new EditText(this);input.setTextColor(WHITE);input.setHintTextColor(MUTED);input.setHint("Add a caption");
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(88)});
        input.setText(p.caption);s.box.addView(input);
        Takes takes=new Takes(prefs,project,script.scenes.size());
        for(int scene=0;scene<script.scenes.size();scene++){
            if(takes.all(scene).stream().noneMatch(clip->clip.uri.equals(p.uri)))continue;
            String words=script.scenes.get(scene).words;
            if(words.length()<=88)s.action(Glyph.SCRIPT,"Use scene "+(scene+1)+" script",false,()->input.setText(words));
            else{
                s.label("Choose a phrase from scene "+(scene+1));
                for(String phrase:phrases(words))s.action(phrase,false,()->input.setText(phrase));
            }
            break;
        }
        s.slider("Position",150,p.captionY+75,n->n==75?"Center":n>75?"Up "+(n-75):"Down "+(75-n),n->p.captionY=n-75);
        s.slider("Type size",36,p.captionSize-22,n->String.valueOf(n+22),n->p.captionSize=n+22);
        CheckBox yellow=new CheckBox(this);yellow.setText("Yellow text");yellow.setTextColor(WHITE);
        yellow.setChecked(p.yellow);yellow.setOnCheckedChangeListener((v,b)->p.yellow=b);s.box.addView(yellow);gap(s.box,6);
        s.action("Apply text",true,()->{p.caption=input.getText().toString().trim();s.close();apply(next,pos);});
        s.show();
    }
    static List<String> phrases(String words){
        List<String> options=new ArrayList<>();
        StringBuilder line=new StringBuilder();
        for(String word:words.trim().split("\\s+")){
            if(line.length()>0 && line.length()+word.length()>=44){
                options.add(line.toString());line.setLength(0);
                if(options.size()==10)break;
            }
            if(line.length()>0)line.append(' ');
            line.append(word);
        }
        if(line.length()>0)options.add(line.toString());
        return options;
    }
    private void music(){
        if(cut.music==null){pick(MUSIC);return;}
        Cut next=cut.copy();Sheet s=new Sheet("Music");
        s.label("Background audio loops from the beginning to the end of the video.");
        s.slider("Music volume",100,next.musicVolume,n->n+"%",n->next.musicVolume=n);
        s.action("Apply volume",true,()->{s.close();apply(next,pos);});
        s.action(Glyph.MUSIC,"Replace audio",false,()->{s.close();pick(MUSIC);});
        s.action(Glyph.DELETE,"Remove audio",false,()->{s.close();next.music=null;next.musicDuration=0;next.musicVolume=20;apply(next,pos);});
        s.show();
    }
    private void pick(int request){
        try{
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(request==VIDEO?"video/*":"audio/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),request);
        }catch(ActivityNotFoundException e){toast("No file picker available");}
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(SecurityException e){toast("Choose a file that allows saved access");return;}
        toast("Reading file…");
        files.execute(()->{
            try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
                r.setDataSource(this,uri);
                long duration=Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                if(duration<100||!"yes".equals(r.extractMetadata(request==VIDEO?MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO:
                    MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)))throw new IllegalArgumentException();
                runOnUiThread(()->{
                    if(closed()||cut==null||rendering)return;
                    Cut next=cut.copy();
                    if(request==VIDEO){
                        Cut.Part p=new Cut.Part(uri);p.duration=p.out=duration;
                        int dest=index()+1;next.parts.add(dest,p);apply(next,next.time(dest));
                    }else{
                        next.music=uri;next.musicDuration=duration;apply(next,pos);
                    }
                });
            }catch(Exception e){runOnUiThread(()->toast("Couldn’t open that file. Try another."));}
        });
    }
    private void drafts(){
        List<String> earlier=new ArrayList<>();
        for(String name:prefs.getAll().keySet())
            if(name.startsWith("edit.full."+project+".") && !name.equals(key))earlier.add(name);
        if(earlier.isEmpty()){toast("No other drafts for this script yet");return;}
        earlier.sort((a,b)->Long.compare(prefs.getLong("modified."+b,0),prefs.getLong("modified."+a,0)));
        Sheet s=new Sheet("Other drafts");
        s.label("Each take selection and scene edit has its own timeline. Load a copy to bring back the clips and effects from another version. Undo returns to this edit.");
        java.text.SimpleDateFormat date=new java.text.SimpleDateFormat("MMM d, HH:mm",Locale.getDefault());
        for(String name:earlier){
            Cut draft=Cut.load(prefs,name,null);
            if(draft==null)continue;
            String title=date.format(new Date(prefs.getLong("modified."+name,0)))+"   ·   "+draft.parts.size()+" clips   ·   "+stamp(draft.duration());
            s.action(title,false,()->new AlertDialog.Builder(this).setTitle("Use this timeline?")
                .setMessage("This replaces the current edit, including any changes to your selected clips. Your original recordings are unchanged.")
                .setNegativeButton("Cancel",null).setPositiveButton("Load copy",(dialog,w)->{
                    s.close();Cut previous=cut;
                    files.execute(()->{
                        try{
                            draft.resolve(this);
                            runOnUiThread(()->{if(!closed()&&cut==previous&&!rendering)apply(draft,0);});
                        }catch(Exception e){runOnUiThread(()->toast("This draft needs a file that’s no longer available"));}
                    });
                }).show());
        }
        s.show();
    }
    private void reset(){
        new AlertDialog.Builder(this).setTitle("Reset this edit?")
            .setMessage(whole?"Return to the selected scenes and their scene edits.":"Restore the full original recording.")
            .setNegativeButton("Cancel",null).setPositiveButton("Reset",(d,w)->apply(base.copy(),0)).show();
    }
}

package studio.nexttake;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.util.Size;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import java.util.*;
import java.util.concurrent.*;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class Review extends ExportScreen {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final android.util.LruCache<String,Bitmap> images=new android.util.LruCache<>(20);
    Takes takes;
    private TextView summary,preview,export,history,editAll;
    private ListView list;
    private LinearLayout footer;

    protected void onCreate(Bundle saved){
        super.onCreate(saved);
        takes=new Takes(prefs,project,script.scenes.size());
        LinearLayout root=column();root.setBackgroundColor(INK);setContentView(root);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                Insets b=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(b.left,b.top,b.right,b.bottom);return insets;
            });
        }
        LinearLayout head=row();pad(head,16,10);
        TextView camera=inline(button("Camera",this::finish),Glyph.BACK,19);
        surface(camera,0,8);add(head,camera,92,44,0);gap(head,14);
        TextView name=text(script.title,14,MUTED,true);single(name);name.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        add(head,name,0,44,1);
        root.addView(head);
        LinearLayout heading=column();pad(heading,18,5);
        TextView headingText=text("Review scenes",26,WHITE,true);
        headingText.setLetterSpacing(-.025f);single(headingText);
        headingText.setAutoSizeTextTypeUniformWithConfiguration(16,26,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        LinearLayout actions=row();add(actions,headingText,0,46,1);
        TextView clear=inline(button("Clear all takes",()->ProjectActions.confirm(this,prefs,project,false,()->retake(0))),Glyph.RESET,16);
        clear.setTextSize(12);clear.setTextColor(ProjectActions.WARNING);surface(clear,0,9);
        add(actions,clear,120,46,0);heading.addView(actions);gap(heading,6);
        summary=text("",14,MUTED,false);heading.addView(summary);gap(heading,9);
        root.addView(heading);
        list=new ListView(this);
        list.setVerticalScrollBarEnabled(false);list.setDivider(null);list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return script.scenes.size();}
            public Object getItem(int i){return script.scenes.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup parent){return card(i);}
        });
        add(root,list,FULL,0,1);
        footer=column();pad(footer,16,12);footer.setBackgroundColor(PANEL);
        preview=inline(button("Preview all",()->preview(null,"Full video")),Glyph.PLAY,17);surface(preview,0,7);
        LinearLayout tools=row();
        add(tools,preview,0,46,1);gap(tools,8);
        history=inline(button("Exports",this::exports),Glyph.FOLDER,18);surface(history,0,7);add(tools,history,0,46,1);
        footer.addView(tools);gap(footer,9);
        LinearLayout finish=row();
        editAll=button("Edit full video",()->edit(null,"Full video",false));
        inline(editAll,Glyph.TRIM,18);editAll.setTextColor(WHITE);add(finish,editAll,0,52,1);gap(finish,8);
        export=primary("Export full video",()->exportOptions(Cut.movie(prefs,project,takes.cut()),takes.missing(),"Export full video"));
        inline(export,Glyph.EXPORT,18);
        for(TextView b:new TextView[]{editAll,export})b.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        add(finish,export,0,52,1.15f);footer.addView(finish);
        root.addView(footer);
        update();
        int pos=getIntent().getIntExtra("scene",0);
        if(pos>1)list.setSelection(pos-1);
    }
    protected void onResume(){super.onResume();update();}
    void exportFinished(){update();}
    private void edit(Uri source,String label,boolean autoplay){
        startActivity(new Intent(this,Editor.class).setData(source).putExtra("project",project)
            .putExtra("label",label).putExtra("autoplay",autoplay));
    }
    private void preview(Uri source,String label){
        List<Uri> uris=source==null?takes.cut():Collections.singletonList(source);
        if((source==null && prefs.contains(Cut.movieKey(project,Cut.scenes(prefs,uris)))) ||
            uris.stream().anyMatch(u->prefs.contains(Cut.takeKey(u))))edit(source,label,true);
        else play(uris,label);
    }
    private void update(){
        int n=takes.cut().size(),missing=takes.missing(),skipped=script.scenes.size()-n-missing;
        summary.setText(n+" selected    ·    "+missing+" unrecorded"+(skipped>0?"    ·    "+skipped+" skipped":""));
        enabled(preview,n>0);enabled(editAll,n>0);
        editAll.setText(prefs.contains(Cut.movieKey(project,Cut.scenes(prefs,takes.cut())))?"Resume edit":"Edit full video");
        enabled(export,n>0);
        enabled(history,!savedKeys().isEmpty());
        ((BaseAdapter)list.getAdapter()).notifyDataSetChanged();
    }
    private View card(int i){
        Script.Scene sc=script.scenes.get(i);
        Takes.Clip clip=takes.pick(i);
        boolean skip=takes.skipped(i);
        LinearLayout outer=column();pad(outer,14,5);
        LinearLayout box=column();box.setPadding(dp(13),dp(10),dp(13),dp(3));box.setBackground(shape(PANEL,12));
        LinearLayout top=row();
        TextView n=text(String.format(Locale.US,"%02d   ",i+1),15,ZINC,true);top.addView(n);
        TextView name=text(sc.label,17,WHITE,true);single(name);add(top,name,0,28,1);
        TextView state=text(skip?"Skipped":clip==null?"Not recorded":"Take "+clip.number,12,skip||clip==null?MUTED:ZINC,true);
        if(clip!=null){
            state.setCompoundDrawablePadding(dp(4));
            state.setCompoundDrawables((skip?Glyph.SKIP:Glyph.CHECK).drawable(state,dp(15)),null,null,null);
        }
        top.addView(state);
        box.addView(top);gap(box,7);
        LinearLayout body=row();
        FrameLayout thumb=new FrameLayout(this);thumb.setBackground(shape(INK,9));thumb.setClipToOutline(true);
        if(clip!=null) {
            ImageView pic=new ImageView(this);pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.addView(pic,new FrameLayout.LayoutParams(FULL,FULL));
            thumbnail(pic,clip);
            TextView play=inline(button("",()->{}),Glyph.PLAY,22);play.setClickable(false);play.setFocusable(false);
            play.setBackgroundColor(0x42000000);
            thumb.addView(play,new FrameLayout.LayoutParams(FULL,FULL));
            thumb.setContentDescription("Play scene "+(i+1));
            thumb.setOnClickListener(v->preview(clip.uri,sc.label+"   ·   Take "+clip.number));
        } else {
            TextView empty=inline(button("",()->{}),Glyph.VIDEO,23);empty.setTextColor(MUTED);
            empty.setBackgroundColor(0);empty.setClickable(false);empty.setFocusable(false);thumb.addView(empty);
            thumb.setContentDescription("Record scene "+(i+1));
            thumb.setOnClickListener(v->retake(i));
        }
        add(body,thumb,62,100,0);gap(body,12);
        TextView words=text(sc.words,15,WHITE,false);words.setLineSpacing(dp(2),1);
        words.setMaxLines(5);words.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(sc.label).setMessage(sc.words)
            .setPositiveButton("Done",null).show());
        add(body,words,0,FIT,1);box.addView(body);gap(box,12);
        rule(box);
        LinearLayout actions=row();
        if(clip!=null){
            TextView edit=button(prefs.contains(Cut.takeKey(clip.uri))?"Edited":"Edit",
                ()->edit(clip.uri,"Scene "+(i+1)+"  ·  Take "+clip.number,false));
            stacked(edit,Glyph.TRIM,19);edit.setTextColor(ZINC);add(actions,edit,0,54,1);gap(actions,6);
            int total=takes.all(i).size();
            TextView choose=button(total==1?"1 take":total+" takes",()->choose(i));
            stacked(choose,Glyph.TAKES,19);choose.setTextColor(WHITE);add(actions,choose,0,54,1);gap(actions,6);
        }
        add(actions,stacked(button(clip==null?"Record":"Retake",()->retake(i)),clip==null?Glyph.RECORD:Glyph.RESET,19),0,54,1);gap(actions,6);
        add(actions,stacked(button(skip?"Include":"Skip",()->{takes.skip(i,!skip);update();}),skip?Glyph.INCLUDE:Glyph.SKIP,19),0,54,1);
        if(clip!=null){
            gap(actions,6);
            TextView del=button("Delete",()->confirmDelete(clip,null));del.setTextColor(0xffff8d88);
            stacked(del,Glyph.DELETE,19);add(actions,del,0,54,1);
        }
        box.addView(actions);outer.addView(box);return outer;
    }
    private void thumbnail(ImageView pic,Takes.Clip clip){
        Bitmap cached=images.get(clip.key);
        if(cached!=null){pic.setImageBitmap(cached);return;}
        worker.execute(()->{
            try{
                Bitmap b=images.get(clip.key);
                if(b==null){b=getContentResolver().loadThumbnail(clip.uri,new Size(180,320),null);images.put(clip.key,b);}
                Bitmap image=b;
                runOnUiThread(()->{if(!isDestroyed())pic.setImageBitmap(image);});
            }catch(Exception ignored){ /* A removed file remains identifiable and removable. */ }
        });
    }
    private void retake(int i){
        setResult(RESULT_OK,new Intent().putExtra("scene",i));finish();
    }
    private void choose(int i){
        Sheet s=new Sheet("Scene "+(i+1)+"   /   Takes");
        s.label("Select one take for the final video. Changing takes starts a separate timeline. Find older versions under Drafts in the full editor.");
        for(Takes.Clip c:takes.all(i)){
            LinearLayout line=row();
            boolean active=c==takes.pick(i) && !takes.skipped(i);
            Runnable use=()->{takes.select(c);s.close();update();};
            add(line,active?primary("✓  Take "+c.number,use):button("Use take "+c.number,use),0,48,1);
            gap(line,6);add(line,new Icon(Glyph.PLAY,"Play",()->preview(c.uri,"Take "+c.number)),46,48,0);
            gap(line,6);add(line,new Icon(Glyph.SHARE,"Share",()->share(c.uri)),46,48,0);
            gap(line,6);Icon del=new Icon(Glyph.DELETE,"Delete",()->confirmDelete(c,s));
            del.tint=0xffff8d88;
            add(line,del,46,48,0);s.box.addView(line);gap(s.box,8);
        }
        s.show();
    }
    private void confirmDelete(Takes.Clip clip,Sheet sheet){
        new AlertDialog.Builder(this).setTitle("Delete take "+clip.number+" from scene "+(clip.scene+1)+"?")
            .setMessage("This removes the original video from your phone. Existing exports will stay intact. You can’t undo this.")
            .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
                try{
                    int removed=getContentResolver().delete(clip.uri,null,null);
                    if(removed==0){
                        try(android.os.ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(clip.uri,"r")){
                            if(fd!=null){toast("Could not delete this video.");return;}
                        }catch(java.io.FileNotFoundException gone){ /* Already removed from Gallery. */ }
                    }
                    takes.forget(clip);prefs.edit().remove(Cut.takeKey(clip.uri)).apply();images.remove(clip.key);
                    if(sheet!=null)sheet.close();
                    update();toast("Take removed");
                }catch(Exception e){toast("Couldn’t delete this video. Check the file in Gallery.");}
            }).show();
    }
    private List<String> savedKeys(){
        ArrayList<String> keys=new ArrayList<>();
        for(String k:prefs.getAll().keySet())if(k.startsWith("movie."+project+"."))keys.add(k);
        keys.sort(Collections.reverseOrder());return keys;
    }
    private void exports(){
        Sheet s=new Sheet("Exported videos");
        s.label("Movies / NextTake / Exports");
        for(String key:savedKeys()){
            Uri uri=Uri.parse(prefs.getString(key,""));
            String stamp=key.substring(key.lastIndexOf('.')+1);
            LinearLayout line=row();
            add(line,inline(button(stamp,()->play(Collections.singletonList(uri),script.title)),Glyph.PLAY,16),0,48,1);
            gap(line,6);add(line,new Icon(Glyph.EDIT,"Edit",()->{s.close();edit(uri,"Exported video",false);}),46,48,0);
            gap(line,6);add(line,new Icon(Glyph.SHARE,"Share",()->share(uri)),46,48,0);
            s.box.addView(line);gap(s.box,7);
        }
        s.show();
    }
    protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}

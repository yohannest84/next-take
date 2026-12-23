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
        add(head,button("‹  Camera",this::finish),96,46,0);gap(head,12);
        TextView name=text(script.title,17,WHITE,true);single(name);add(head,name,0,46,1);
        root.addView(head);
        LinearLayout heading=column();pad(heading,18,5);
        heading.addView(text("Review scenes",27,WHITE,true));gap(heading,6);
        summary=text("",14,MUTED,false);heading.addView(summary);gap(heading,9);
        root.addView(heading);
        list=new ListView(this);
        list.setDivider(null);list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return script.scenes.size();}
            public Object getItem(int i){return script.scenes.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup parent){return card(i);}
        });
        add(root,list,FULL,0,1);
        footer=column();pad(footer,16,12);footer.setBackgroundColor(PANEL);
        preview=button("▶   Preview all",()->preview(null,"Full video"));
        LinearLayout tools=row();
        add(tools,preview,0,46,1);gap(tools,8);
        history=button("Exports",this::exports);add(tools,history,0,46,1);
        footer.addView(tools);gap(footer,9);
        LinearLayout finish=row();
        editAll=button("Edit full video",()->edit(null,"Full video",false));
        editAll.setTextColor(MINT);add(finish,editAll,0,52,1);gap(finish,8);
        export=primary("Export full video",()->exportOptions(Cut.movie(prefs,project,takes.cut()),takes.missing(),"Export full video"));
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
        LinearLayout box=column();pad(box,13,13);box.setBackground(shape(PANEL,17));
        LinearLayout top=row();
        TextView n=text(String.format(Locale.US,"%02d   ",i+1),15,MINT,true);top.addView(n);
        TextView name=text(sc.label,17,WHITE,true);single(name);add(top,name,0,28,1);
        top.addView(text(skip?"Skipped":clip==null?"Not recorded":"✓  Take "+clip.number,13,skip||clip==null?MUTED:MINT,true));
        box.addView(top);gap(box,7);
        LinearLayout body=row();
        FrameLayout thumb=new FrameLayout(this);thumb.setBackground(shape(INK,9));thumb.setClipToOutline(true);
        if(clip!=null) {
            ImageView pic=new ImageView(this);pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.addView(pic,new FrameLayout.LayoutParams(FULL,FULL));
            thumbnail(pic,clip);
            TextView play=text("▶",20,WHITE,true);play.setGravity(CENTER);play.setBackgroundColor(0x42000000);
            thumb.addView(play,new FrameLayout.LayoutParams(FULL,FULL));
            thumb.setContentDescription("Play scene "+(i+1));
            thumb.setOnClickListener(v->preview(clip.uri,sc.label+"   ·   Take "+clip.number));
        } else {
            TextView empty=text("＋",25,MUTED,false);empty.setGravity(CENTER);thumb.addView(empty);
            thumb.setOnClickListener(v->retake(i));
        }
        add(body,thumb,62,100,0);gap(body,12);
        TextView words=text(sc.words,15,WHITE,false);words.setLineSpacing(dp(2),1);
        words.setMaxLines(5);words.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(sc.label).setMessage(sc.words)
            .setPositiveButton("Done",null).show());
        add(body,words,0,FIT,1);box.addView(body);gap(box,12);
        LinearLayout actions=row();
        if(clip!=null){
            TextView edit=button(prefs.contains(Cut.takeKey(clip.uri))?"Edited":"Edit",
                ()->edit(clip.uri,"Scene "+(i+1)+"  ·  Take "+clip.number,false));
            edit.setTextColor(MINT);add(actions,edit,0,45,1);gap(actions,6);
            int total=takes.all(i).size();
            TextView choose=button(total==1?"1 take":total+" takes",()->choose(i));
            choose.setTextColor(MINT);add(actions,choose,0,45,1);gap(actions,6);
        }
        add(actions,button(clip==null?"Record":"Retake",()->retake(i)),0,45,1);gap(actions,6);
        add(actions,button(skip?"Include":"Skip",()->{takes.skip(i,!skip);update();}),0,45,1);
        if(clip!=null){
            gap(actions,6);
            TextView del=button("Delete",()->confirmDelete(clip,null));del.setTextColor(0xffff8d88);
            pad(del,2,0);add(actions,del,0,45,1);
        }
        for(int j=0;j<actions.getChildCount();j++){
            if(actions.getChildAt(j) instanceof TextView b){
                b.setSingleLine(false);b.setMaxLines(1);b.setTextSize(13);pad(b,3,0);
            }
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
            gap(line,6);add(line,button("Play",()->preview(c.uri,"Take "+c.number)),60,48,0);
            gap(line,6);add(line,button("Share",()->share(c.uri)),65,48,0);
            gap(line,6);TextView del=button("Delete",()->confirmDelete(c,s));del.setTextColor(0xffff8d88);pad(del,3,0);
            add(line,del,60,48,0);s.box.addView(line);gap(s.box,8);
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
            add(line,button("▶  "+stamp,()->play(Collections.singletonList(uri),script.title)),0,48,1);
            gap(line,6);add(line,button("Edit",()->{s.close();edit(uri,"Exported video",false);}),65,48,0);
            gap(line,6);add(line,button("Share",()->share(uri)),72,48,0);
            s.box.addView(line);gap(s.box,7);
        }
        s.show();
    }
    protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}

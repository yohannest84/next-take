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

public final class Review extends Widgets {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final android.util.LruCache<String,Bitmap> images=new android.util.LruCache<>(20);
    SharedPreferences prefs;
    String project;
    Script script;
    Takes takes;
    private TextView summary,preview;
    private ListView list;
    private ExoPlayer player;
    private Dialog playback;
    private LinearLayout footer;

    protected void onCreate(Bundle saved){
        super.onCreate(saved);
        prefs=getSharedPreferences("studio",MODE_PRIVATE);
        project=getIntent().getStringExtra("project");
        if(project==null)project=prefs.getString("active","demo");
        script=new Script(prefs.getString("script."+project,Script.SAMPLE));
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
        preview=button("▶   Preview all",()->play(takes.cut(),"Preview selected takes"));
        add(footer,preview,FULL,50,0);
        root.addView(footer);
        update();
        int pos=getIntent().getIntExtra("scene",0);
        if(pos>1)list.setSelection(pos-1);
    }
    private void update(){
        int n=takes.cut().size(),missing=takes.missing(),skipped=script.scenes.size()-n-missing;
        summary.setText(n+" selected    ·    "+missing+" unrecorded"+(skipped>0?"    ·    "+skipped+" skipped":""));
        enabled(preview,n>0);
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
            thumb.setOnClickListener(v->play(Collections.singletonList(clip.uri),sc.label+"   ·   Take "+clip.number));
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
        s.label("Select one take for the final video.");
        for(Takes.Clip c:takes.all(i)){
            LinearLayout line=row();
            boolean active=c==takes.pick(i) && !takes.skipped(i);
            Runnable use=()->{takes.select(c);s.close();update();};
            add(line,active?primary("✓  Take "+c.number,use):button("Use take "+c.number,use),0,48,1);
            gap(line,6);add(line,button("Play",()->play(Collections.singletonList(c.uri),"Take "+c.number)),60,48,0);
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
                    takes.forget(clip);images.remove(clip.key);
                    if(sheet!=null)sheet.close();
                    update();toast("Take removed");
                }catch(Exception e){toast("Couldn’t delete this video. Check the file in Gallery.");}
            }).show();
    }
    void share(Uri uri){
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("video/mp4")
            .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),"Share video"));
    }
    void play(List<Uri> clips,String label){
        if(clips.isEmpty())return;
        playback=new Dialog(this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        LinearLayout box=column();box.setBackgroundColor(Color.BLACK);pad(box,8,28);
        LinearLayout bar=row();TextView h=text(label,16,WHITE,true);single(h);add(bar,h,0,48,1);
        add(bar,button("Done",playback::dismiss),78,46,0);box.addView(bar);
        PlayerView view=new PlayerView(this);add(box,view,FULL,0,1);
        player=new ExoPlayer.Builder(this).build();
        player.setAudioAttributes(AudioAttributes.DEFAULT,true);
        view.setPlayer(player);
        for(Uri uri:clips)player.addMediaItem(MediaItem.fromUri(uri));
        player.addListener(new Player.Listener(){
            public void onPlayerError(PlaybackException error){toast("Can’t play this take. It may have been moved or deleted.");playback.dismiss();}
            public void onMediaItemTransition(MediaItem item,int reason){
                if(player!=null && clips.size()>1)h.setText("Clip "+(player.getCurrentMediaItemIndex()+1)+" of "+clips.size());
            }
        });
        playback.setContentView(box);
        playback.setOnDismissListener(d->{view.setPlayer(null);releasePlayer();});
        playback.show();player.prepare();player.play();
    }
    private void releasePlayer(){if(player!=null){player.release();player=null;}}
    protected void onPause(){if(player!=null)player.pause();super.onPause();}
    protected void onDestroy(){releasePlayer();worker.shutdownNow();super.onDestroy();}
}

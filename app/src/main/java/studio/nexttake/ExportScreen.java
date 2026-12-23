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
abstract class ExportScreen extends Widgets {
    SharedPreferences prefs;
    String project;
    Script script;
    private MovieExport job;
    private ExoPlayer player;
    private Dialog playback;
    protected void onCreate(Bundle saved){
        super.onCreate(saved);
        prefs=getSharedPreferences("studio",MODE_PRIVATE);
        project=getIntent().getStringExtra("project");
        if(project==null)project=prefs.getString("active","demo");
        script=new Script(prefs.getString("script."+project,Script.SAMPLE));
    }
    void exportStarting(){}
    void exportFinished(){}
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
    void exportOptions(Cut clips,int missing,String label){
        if(job!=null)return;
        Sheet s=new Sheet(label);
        s.label(clips.parts.size()+" timeline clips   ·   MP4   ·   9:16");
        if(missing>0){
            TextView warn=text(missing+" unrecorded scenes will be left out. Record them first or export the selected clips below.",15,0xffffca87,true);
            s.box.addView(warn);
        }
        s.label("Your original takes stay on your phone. Keep this screen open until saving finishes.");
        for(int width:new int[]{1080,720,2160}){
            String title=width==1080?"1080p   ·   Full HD":width==720?"720p   ·   Smaller file":"4K   ·   Ultra HD";
            s.action(Glyph.EXPORT,"Export   "+title,width==1080,()->{s.close();exportStarting();render(clips,width);});
        }
        s.show();
    }
    private void render(Cut clips,int width){
        String stamp=new java.text.SimpleDateFormat("yyyy-MM-dd HH-mm-ss",Locale.US).format(new Date());
        TextView state=text("Preparing "+clips.parts.size()+" clips…",16,WHITE,true);
        LinearLayout box=column();pad(box,24,15);box.addView(state);gap(box,12);
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);add(box,bar,FULL,16,0);
        AlertDialog progress=new AlertDialog.Builder(this).setTitle("Exporting video").setView(box)
            .setCancelable(false).setNegativeButton("Cancel",null).show();
        progress.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{if(job!=null)job.cancel();});
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        job=new MovieExport(this,new MovieExport.Listener(){
            public void progress(int n){
                bar.setIndeterminate(false);bar.setProgress(n);state.setText(n==99?"Saving to Gallery…":n+"% complete");
            }
            public void complete(Uri video,String error){
                job=null;
                if(video!=null)prefs.edit().putString("movie."+project+"."+stamp,video.toString()).apply();
                if(isDestroyed()||isFinishing())return;
                progress.dismiss();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                exportFinished();
                if(video!=null)new AlertDialog.Builder(ExportScreen.this).setTitle("Video saved")
                    .setMessage("Your video is in Movies/NextTake/Exports.")
                    .setPositiveButton("Play",(d,w)->play(Collections.singletonList(video),script.title))
                    .setNeutralButton("Share",(d,w)->share(video)).setNegativeButton("Done",null).show();
                else if(error!=null)new AlertDialog.Builder(ExportScreen.this).setTitle("Export failed").setMessage(error)
                    .setPositiveButton("OK",null).show();
                else toast("Export cancelled");
            }
        });
        job.start(clips,width,script.slug()+"_Edit_"+stamp);
    }
    private void releasePlayer(){if(player!=null){player.release();player=null;}}
    protected void onPause(){if(player!=null)player.pause();super.onPause();}
    protected void onDestroy(){
        releasePlayer();super.onDestroy();if(job!=null)job.cancel();
    }
}

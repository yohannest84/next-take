package studio.nexttake;

import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Log;
import androidx.media3.common.*;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** One job, invoked on the main looper. Only publish the complete file to Gallery. */
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
final class MovieExport {
    interface Listener {
        void progress(int percent);
        void complete(Uri video,String error);
    }
    private final Context context;
    private final Listener callback;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final AtomicBoolean cancelled=new AtomicBoolean();
    private Transformer transformer;
    private File temp;
    private boolean ended,publishing;
    private final ProgressHolder progress=new ProgressHolder();
    private final Runnable poll=new Runnable(){
        public void run(){
            if(ended || publishing)return;
            if(transformer.getProgress(progress)==Transformer.PROGRESS_STATE_AVAILABLE)
                callback.progress(Math.min(98,progress.progress));
            main.postDelayed(this,350);
        }
    };
    MovieExport(Context context,Listener callback){
        this.context=context.getApplicationContext();this.callback=callback;
    }
    void start(List<Uri> clips,int width,String name){
        try{
            if(clips.isEmpty())throw new IllegalArgumentException("No clips");
            temp=File.createTempFile("nexttake-",".mp4",context.getCacheDir());
            EditedMediaItemSequence.Builder sequence=new EditedMediaItemSequence.Builder(
                new HashSet<>(Arrays.asList(C.TRACK_TYPE_AUDIO,C.TRACK_TYPE_VIDEO)));
            Effects resize=new Effects(Collections.emptyList(),Collections.singletonList(
                Presentation.createForWidthAndHeight(width,width*16/9,Presentation.LAYOUT_SCALE_TO_FIT)));
            for(Uri uri:clips)sequence.addItem(new EditedMediaItem.Builder(MediaItem.fromUri(uri)).setEffects(resize).build());
            Composition composition=new Composition.Builder(sequence.build()).build();
            transformer=new Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC).setPortraitEncodingEnabled(true)
                .addListener(new Transformer.Listener(){
                    public void onCompleted(Composition c,ExportResult result){
                        if(ended)return;
                        if(result.videoFrameCount<=0 || temp.length()==0){finish(null,"No video frames were encoded.");return;}
                        publishing=true;main.removeCallbacks(poll);callback.progress(99);
                        new Thread(()->publish(name),"Save Next Take movie").start();
                    }
                    public void onError(Composition c,ExportResult result,ExportException ex){
                        Log.e("MovieExport","Encoding",ex);
                        finish(null,"Export failed. Check that all selected takes play and try a lower resolution. "+ex.getErrorCodeName());
                    }
                }).build();
            transformer.start(composition,temp.getAbsolutePath());
            main.post(poll);
        }catch(Exception e){Log.e("MovieExport","Starting",e);finish(null,"Couldn’t start export. Check free space and try again.");}
    }
    void cancel(){
        if(ended)return;
        cancelled.set(true);
        if(!publishing){
            if(transformer!=null)transformer.cancel();
            finish(null,null);
        }
    }
    private void publish(String name){
        Uri pending=null;
        ContentResolver cr=context.getContentResolver();
        try{
            ContentValues v=new ContentValues();
            v.put(MediaStore.Video.Media.DISPLAY_NAME,name+".mp4");
            v.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
            v.put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_MOVIES+"/NextTake/Exports");
            v.put(MediaStore.Video.Media.IS_PENDING,1);
            pending=Objects.requireNonNull(cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,v));
            try(InputStream in=new FileInputStream(temp);OutputStream out=Objects.requireNonNull(cr.openOutputStream(pending,"w"))){
                byte[] chunk=new byte[262144];int length;
                while((length=in.read(chunk))!=-1){
                    if(cancelled.get())throw new InterruptedIOException();
                    out.write(chunk,0,length);
                }
            }
            if(cancelled.get())throw new InterruptedIOException();
            v.clear();v.put(MediaStore.Video.Media.IS_PENDING,0);
            if(cr.update(pending,v,null,null)!=1)throw new IOException("Gallery did not publish");
            Uri saved=pending;
            main.post(()->finish(saved,null));
        }catch(Exception e){
            if(pending!=null)try{cr.delete(pending,null,null);}catch(Exception cleanup){Log.w("MovieExport","Pending file",cleanup);}
            if(!cancelled.get())Log.e("MovieExport","Publishing",e);
            main.post(()->finish(null,cancelled.get()?null:"Couldn’t save the movie. Check available storage."));
        }
    }
    private void finish(Uri video,String error){
        if(ended)return;
        ended=true;main.removeCallbacks(poll);
        if(temp!=null && temp.exists() && !temp.delete())Log.w("MovieExport","Could not remove temporary output");
        callback.complete(video,error);
    }
}

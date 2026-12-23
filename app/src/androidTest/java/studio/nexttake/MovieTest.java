package studio.nexttake;

import android.content.*;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.Assert.*;

/** Uses app-owned synthetic fixtures only. Runs in the isolated .dev package. */
public class MovieTest {
    @Test public void renderPortraitWithSoundAndASilentScene() throws Exception{render(false);}
    @Test public void renderTrimmedMixedSequence() throws Exception{render(true);}
    private void render(boolean edited) throws Exception{
        var device=InstrumentationRegistry.getInstrumentation();
        Context app=device.getTargetContext();
        assertTrue(app.getPackageName().endsWith(".dev"));
        List<Uri> clips=new ArrayList<>();
        for(String name:new String[]{"first.mp4","last.mp4"}){
            File file=new File(app.getCacheDir(),name);
            try(InputStream input=device.getContext().getAssets().open(name);
                FileOutputStream output=new FileOutputStream(file)){
                byte[] buf=new byte[8192];int n;
                while((n=input.read(buf))!=-1)output.write(buf,0,n);
            }
            clips.add(Uri.fromFile(file));
        }
        Cut cut=Cut.original(clips);
        if(edited){
            cut.resolve(app);
            byte[] wave=AudioPeaks.read(app,clips.get(0),cut.parts.get(0).duration);
            assertTrue(wave.length>=45);
            int peak=0;
            for(byte level:wave)peak=Math.max(peak,level&255);
            assertTrue(peak>4);
            assertEquals(0,AudioPeaks.read(app,clips.get(1),cut.parts.get(1).duration).length);
            assertTrue(cut.remove(550,1250));
            cut.parts.get(0).caption="Synthetic";
            cut.parts.get(0).volume=60;
            cut.parts.get(1).speed=125;
            cut.parts.get(1).mirror=true;
            cut.music=clips.get(0);cut.musicDuration=cut.parts.get(0).duration;
        }
        CountDownLatch done=new CountDownLatch(1);
        AtomicReference<Uri> movie=new AtomicReference<>();
        AtomicReference<String> failure=new AtomicReference<>();
        device.runOnMainSync(()->new MovieExport(app,new MovieExport.Listener(){
            public void progress(int n){}
            public void complete(Uri uri,String error){movie.set(uri);failure.set(error);done.countDown();}
        }).start(cut,1080,"NT_synthetic_export_test"));
        assertTrue("Timed out",done.await(90,TimeUnit.SECONDS));
        assertNotNull(failure.get(),movie.get());
        try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
            r.setDataSource(app,movie.get());
            int length=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            long expected=edited?cut.duration():2000;
            assertTrue("length "+length,Math.abs(expected-length)<190);
            assertEquals("yes",r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO));
            assertEquals("1080",r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            assertEquals("1920",r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            Bitmap one=r.getFrameAtTime(350000,MediaMetadataRetriever.OPTION_CLOSEST);
            Bitmap two=r.getFrameAtTime(edited?850000:1550000,MediaMetadataRetriever.OPTION_CLOSEST);
            assertTrue(Color.red(one.getPixel(200,200))>180);
            assertTrue(Color.blue(two.getPixel(200,200))>180);
        }finally{app.getContentResolver().delete(movie.get(),null,null);}
    }
}
